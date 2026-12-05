package com.chenan.flymebobo;

import android.os.Handler;
import android.os.SystemClock;

import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * v987(P2): 下载「状态层」——NS 内唯一的状态持有者，
 * 按通知 key 一下载一格。此前 NS 侧下载状态是一把
 * 单槽全局量（downloadKey/downloadPkg/last* 一组），
 * 多下载并发时后投的包直接顶掉先前的跟踪槽：被顶
 * 掉的下载再无进度广播、卡只能靠 hook 路续命，跨
 * 包顶槽是 v957（同包换 key）没覆盖的残留病根。
 * 250ms 的全量重扫 tick（refreshDownloadProgress）
 * 与投递节奏脱钩空转，也随本类落地一并删除。
 *
 * 职责四件（方案 §2.2）：
 * ①帧去重——成品帧与上一帧已发签名全等则不广播；
 * ②节流合并——同 key 300ms 内的多帧只发最新一帧
 * （完成帧例外：直发、不等窗口、发完即撤格）；
 * ③速度计算——旧 trackDownloadSpeed 的字节差速逻
 * 辑按 key 化（文案自带速度时优先用文案的）；
 * ④完成翻卡——v957 两条规则原样搬入：同包换 key
 * 先撤旧卡（retireOtherKeysForPkg）、完成通知另起
 * 新 key 时以旧 key 原地翻 100%（flipComplete）。
 *
 * 更新纯投递驱动；只保留一个 5 秒安全扫：仅在本表
 * 非空时跑，问 Out.activeKeys() 要一次活通知 key
 * 集（不再每 250ms 全量扫），源消失的判定以
 * onNotificationRemoved → onRemoved 为主导，安全
 * 扫只兜「移除事件丢失」：条目不在活集里且最近一
 * 帧已静默 >30 秒（入场时间护栏：firstSeenAt /
 * lastPostAt 逐格记）首扫即撤，其余连缺两扫才撤。
 *
 * 跨进程出口只有 Out 三个回调（NS 实现：成品帧走
 * ACTION_DOWNLOAD、撤卡走 ACTION_DOWNLOAD_REMOVE，
 * 协议与 payload 与旧 tick 完全一致，SystemUI 零
 * 改动）。本类不引用任何 UI 类，不反调 NS 业务
 * 方法（依赖单向，方案 §2.3）。
 */
public final class DownloadTracker {

    /** NS 侧实现的出口：广播发送 + 活通知 key 集。 */
    public interface Out {
        void sendFrame(String key, String title, String text,
                int pct, boolean completed);

        void sendRemove(String key);

        /** 当前活通知的 key 集；取不到（binder 异常）返回 null，本轮安全扫跳过。 */
        Set<String> activeKeys();
    }

    /** 合并窗口：同 key 两帧广播至少间隔这么久。 */
    private static final long MERGE_MS = 300;
    /** 安全扫周期（仅本表非空时跑）。 */
    private static final long SWEEP_MS = 5000;
    /** 条目不在活集里时，连缺几扫才撤（移除事件丢失的兜底）。 */
    private static final int GONE_SWEEPS = 2;
    /** 入场护栏：条目最近一帧静默超过此值又不在活集，首扫即撤。 */
    private static final long SILENT_GONE_MS = 30000;

    private static final class Frame {
        String key;
        String pkg;
        String title;
        String text;
        int pct = -1;
        /** 已发帧签名（title/text/pct 拼串）；null = 还没发过任何帧。 */
        String sentSig;
        /** v1022: 已收到过真帧（onFrame）。速度路
         *  trackSpeed 会先于首帧把条目建出来，功耗
         *  「新下载」判定不能再看条目在不在，只能
         *  看这个标记。 */
        boolean framed;
        long sentAt;
        /** 合并窗口内攒着一帧待发。 */
        boolean pending;
        /** 入场时间（本格建立时刻，护栏锚点）。 */
        long firstSeenAt;
        /** 最近一次投递到达时刻。 */
        long lastPostAt;
        /** 速度计算的字节基线（按 key，旧单槽 trackDownloadSpeed 迁入）。 */
        long lastBytes = -1;
        long lastBytesAt;
        /** 安全扫里连续不在活集的次数。 */
        int goneSweeps;
    }

    private final Handler handler;
    private final Out out;
    private final LinkedHashMap<String, Frame> frames =
            new LinkedHashMap<String, Frame>();

    // 计数（安全扫日志一行汇总，供验收比对广播降幅）。
    private long statIn;
    private long statSent;
    private long statDup;
    private long statMerged;

    private final Runnable flushRunnable = new Runnable() {
        @Override
        public void run() {
            flushPending();
        }
    };

    private final Runnable sweepRunnable = new Runnable() {
        @Override
        public void run() {
            sweep();
        }
    };

    private boolean sweepArmed;

    public DownloadTracker(Handler handler, Out out) {
        this.handler = handler;
        this.out = out;
    }

    // ================= 速度（按 key） =================

    /**
     * 有效速度：文案自带速度（textSpeed >= 0）优先；
     * 否则按本 key 的字节差速算（旧 trackDownloadSpeed
     * 口径：字节增量 * 1000 / 间隔毫秒）。字节基线每
     * 次调用都按 key 更新。返回 -1 表示无速度可报。
     */
    public synchronized long trackSpeed(String key,
            long downloaded, long textSpeed) {
        if (key == null) {
            return textSpeed;
        }
        Frame f = getOrCreate(key, null);
        long now = SystemClock.uptimeMillis();
        long speed = textSpeed;
        if (speed < 0 && downloaded >= 0 && f.lastBytes >= 0
                && downloaded >= f.lastBytes
                && now > f.lastBytesAt) {
            long dt = now - f.lastBytesAt;
            if (dt > 0) {
                speed = ((downloaded - f.lastBytes) * 1000L) / dt;
            }
        }
        if (downloaded >= 0) {
            f.lastBytes = downloaded;
            f.lastBytesAt = now;
        }
        return speed;
    }

    // ================= 帧入口 =================

    /**
     * 一帧成品到达（NS 的 onNotificationPosted 解析完
     * 归一化后喂进来）。首帧只立基线不广播——同一帖
     * 的内容已随 ACTION_NOTIFY 到卡（广播路与旧 tick
     * 的分工不变）；其后变化帧走去重 + 300ms 合并出
     * 口；完成帧（completed 或 pct>=100）直发并撤格。
     */
    public synchronized void onFrame(String key, String pkg,
            String title, String text, int pct,
            boolean completed) {
        if (key == null) {
            return;
        }
        statIn++;
        // v1019: 功耗统计——新 key 首帧 = 受理一条
        // 新下载，在此记一次（同 key 后续帧不重记）。
        // v1022: 「新」改看 framed 标记——NS 对同一
        // 帖先调 trackSpeed（getOrCreate 已建条目）
        // 后调 onFrame，原 !containsKey 判定恒假、
        // noteDownload 永不触发（真机今日有下载、
        // dl 恒 0 实锤）。首个真帧才记，条目是谁建
        // 的不论。
        Frame f = getOrCreate(key, pkg);
        if (!f.framed) {
            f.framed = true;
            PowerStats.noteDownload();
        }
        f.pkg = pkg;
        f.title = title;
        f.text = text;
        f.pct = pct;
        f.lastPostAt = SystemClock.uptimeMillis();
        f.goneSweeps = 0;
        if (completed || pct >= 100) {
            sendNow(f, true);
            frames.remove(key);
            disarmSweepIfEmpty();
            return;
        }
        String sig = signature(title, text, pct);
        if (sig.equals(f.sentSig)) {
            // 最新帧与已发全等：待发帧若有也一并作废
            // （窗口内进度涨上去又落回已发值，不必再发）。
            if (f.pending) {
                f.pending = false;
            }
            statDup++;
            return;
        }
        if (f.sentSig == null) {
            // 首帧立基线：内容已随 ACTION_NOTIFY 到卡。
            f.sentSig = sig;
            f.sentAt = f.lastPostAt;
            return;
        }
        long now = f.lastPostAt;
        if (now - f.sentAt >= MERGE_MS) {
            sendNow(f, false);
        } else {
            if (f.pending) {
                statMerged++;
            }
            f.pending = true;
            handler.removeCallbacks(flushRunnable);
            handler.postDelayed(flushRunnable,
                    f.sentAt + MERGE_MS - now);
        }
    }

    /** v957 规则一：同包换了新 key——同包其余格先撤卡（旧单槽口径的按 key 化）。 */
    public synchronized void retireOtherKeysForPkg(
            String pkg, String keepKey) {
        if (pkg == null) {
            return;
        }
        Iterator<Map.Entry<String, Frame>> it =
                frames.entrySet().iterator();
        while (it.hasNext()) {
            Frame f = it.next().getValue();
            if (pkg.equals(f.pkg)
                    && !f.key.equals(keepKey)) {
                out.sendRemove(f.key);
                it.remove();
            }
        }
        disarmSweepIfEmpty();
    }

    /**
     * v957 规则二：完成通知另起新 key、同包旧进度格还
     * 在跟踪时——以旧 key 原地翻 100% 完成帧（标题/
     * 文案由 NS 按 tick 完成口径备好），旧格撤除、
     * 不采用新 key。无同包旧格时返回 false，调用方
     * 改走 onFrame(completed) 直发新 key 完成帧。
     */
    public synchronized boolean flipComplete(String pkg,
            String newKey, String title, String text) {
        if (pkg == null || newKey == null) {
            return false;
        }
        Iterator<Map.Entry<String, Frame>> it =
                frames.entrySet().iterator();
        while (it.hasNext()) {
            Frame f = it.next().getValue();
            if (pkg.equals(f.pkg)
                    && !f.key.equals(newKey)) {
                out.sendFrame(f.key, title, text, 100, true);
                statSent++;
                it.remove();
                disarmSweepIfEmpty();
                FileLog.i("Download complete flip oldKey="
                        + f.key + " newKey=" + newKey
                        + " pkg=" + pkg);
                return true;
            }
        }
        return false;
    }

    /** 源通知被移除：本格在册就撤卡并除名（移除事件主导口径）。 */
    public synchronized void onRemoved(String key) {
        if (key == null) {
            return;
        }
        if (frames.remove(key) != null) {
            out.sendRemove(key);
            disarmSweepIfEmpty();
        }
    }

    public synchronized boolean isEmpty() {
        return frames.isEmpty();
    }

    // ================= 内部 =================

    private Frame getOrCreate(String key, String pkg) {
        Frame f = frames.get(key);
        if (f == null) {
            f = new Frame();
            f.key = key;
            f.pkg = pkg;
            f.firstSeenAt = SystemClock.uptimeMillis();
            f.lastPostAt = f.firstSeenAt;
            frames.put(key, f);
            armSweep();
        }
        return f;
    }

    private static String signature(String title, String text,
            int pct) {
        return pct + "\u0001" + (title == null ? "" : title)
                + "\u0001" + (text == null ? "" : text);
    }

    private void sendNow(Frame f, boolean completed) {
        out.sendFrame(f.key, f.title, f.text,
                completed ? 100 : f.pct, completed);
        f.sentSig = signature(f.title, f.text,
                completed ? 100 : f.pct);
        f.sentAt = SystemClock.uptimeMillis();
        f.pending = false;
        statSent++;
    }

    private synchronized void flushPending() {
        long now = SystemClock.uptimeMillis();
        long nextDelay = -1;
        for (Frame f : frames.values()) {
            if (!f.pending) {
                continue;
            }
            long wait = f.sentAt + MERGE_MS - now;
            if (wait <= 0) {
                statMerged++;
                sendNow(f, false);
            } else if (nextDelay < 0 || wait < nextDelay) {
                nextDelay = wait;
            }
        }
        if (nextDelay > 0) {
            handler.postDelayed(flushRunnable, nextDelay);
        }
    }

    private void armSweep() {
        if (!sweepArmed) {
            sweepArmed = true;
            handler.postDelayed(sweepRunnable, SWEEP_MS);
        }
    }

    private void disarmSweepIfEmpty() {
        if (sweepArmed && frames.isEmpty()) {
            sweepArmed = false;
            handler.removeCallbacks(sweepRunnable);
            handler.removeCallbacks(flushRunnable);
        }
    }

    /** 5 秒安全扫：只兜移除事件丢失，不做进度重读（进度纯投递驱动）。 */
    private synchronized void sweep() {
        if (frames.isEmpty()) {
            sweepArmed = false;
            return;
        }
        Set<String> active = null;
        try {
            active = out.activeKeys();
        } catch (Throwable ignored) {
        }
        long now = SystemClock.uptimeMillis();
        if (active != null) {
            Iterator<Map.Entry<String, Frame>> it =
                    frames.entrySet().iterator();
            while (it.hasNext()) {
                Frame f = it.next().getValue();
                if (active.contains(f.key)) {
                    f.goneSweeps = 0;
                    continue;
                }
                boolean silentLong =
                        now - f.lastPostAt > SILENT_GONE_MS;
                if (silentLong || ++f.goneSweeps >= GONE_SWEEPS) {
                    out.sendRemove(f.key);
                    it.remove();
                    FileLog.i("DownloadTracker sweep retire"
                            + " key=" + f.key + " pkg=" + f.pkg
                            + " silent=" + (now - f.lastPostAt)
                            + "ms");
                }
            }
        }
        FileLog.i("DownloadTracker sweep active="
                + frames.size() + " in=" + statIn
                + " sent=" + statSent + " dup=" + statDup
                + " merged=" + statMerged);
        if (frames.isEmpty()) {
            sweepArmed = false;
            return;
        }
        handler.postDelayed(sweepRunnable, SWEEP_MS);
    }

    /** 测试/诊断用：当前在册 key 集快照。 */
    public synchronized Set<String> keys() {
        return new HashSet<String>(frames.keySet());
    }
}
