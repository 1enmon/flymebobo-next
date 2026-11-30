package com.chenan.flymebobo;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;

import java.lang.reflect.Method;

/**
 * v733: 识屏现成结果缓存（跑在
 * com.meizu.voiceassistant 进程里）。
 *
 * wei 点破的事实：识屏栏能弹「分词」，说明栏
 * 出现时 Aicy 已经把当前屏文字识别完了——识别
 * 结果在进程里有现成的，没必要再截屏重跑一遍
 * OCR。侦察结论（jadx 全量核对）：这份结果在
 * 进程里的共用送达点就是 capture 管线的结果
 * 广播 ACTION_SEND_CAPTURE_CURRENT_SCREEN
 * （extras: KEY_OCR_DATA 全文 / KEY_APP_NAME
 * 来源包名）——CurrentScreenContentAbilityImpl
 * 在本进程注册接收它、咱们的 B 中继
 * （ScreenOcrRelay）也靠它回字，发送方是
 * AIBarEntryService 的截屏 OCR 管线，栏与中
 * 继共用同一份送达。文本结构：整段纯文本字
 * 符串（非分块 JSON）。
 *
 * 本类在同一送达点常驻截获：每次 capture 出
 * 结果就刷新缓存 {文本, 来源包名, 时间戳}。
 * AiBarButtonHook 点「识别」时先看缓存：新鲜
 * （120 秒内）且非空就直接用，不再走截屏+中
 * 继；缺失/过期才回落老链路。全程 fail-open：
 * 本类装不上/收不到，行为退回 v732。
 *
 * v758 会话门（wei 实测抓的病：只存不清——
 * 上一屏的旧字在 120 秒新鲜窗内被反复喂
 * AI）：每次 store 打自增序号 seq；识屏栏
 * 会话开始（AiBarButtonHook 注入成功）时
 * markSessionStart() 记下当时的 seq 与时
 * 间戳作基线。点「识别」只认 seq 大于基线
 * 的结果——那必然是本会话开始后系统对当
 * 前屏的识别；会话开始前的缓存一律不认，
 * freshText() 的 120 秒新鲜口径就此退役
 * （方法保留，不再有调用方走它取字）。
 */
public class OcrTextCache {

    /** 缓存新鲜度阈值：120 秒内算新鲜。 */
    public static final long FRESH_MS = 120000L;

    private static final String OCR_ACTION =
            "com.meizu.voiceassistant"
                    + ".ACTION_SEND_CAPTURE_CURRENT_SCREEN";

    private static volatile String cacheText = "";
    private static volatile String cacheApp = "";
    private static volatile long cacheTs = 0L;
    private static volatile boolean installed = false;

    // v758: capture 自增序号与会话基线。
    private static volatile long cacheSeq = 0L;
    private static volatile long sessionStartTs = 0L;
    private static volatile long sessionBaseSeq = 0L;

    private final Application app;

    public OcrTextCache(Application app) {
        this.app = app;
    }

    private void log(String msg) {
        try {
            Intent it = new Intent(AicyBorrow.ACTION_AICY_LOG);
            it.putExtra("msg", "AibarCache " + msg);
            app.sendBroadcast(it);
        } catch (Throwable ignored) {
        }
    }

    private void register(BroadcastReceiver receiver,
            IntentFilter filter) {
        try {
            Method m = Context.class.getMethod(
                    "registerReceiver",
                    BroadcastReceiver.class,
                    IntentFilter.class, int.class);
            m.invoke(app, receiver, filter, 2);
        } catch (Throwable t) {
            app.registerReceiver(receiver, filter);
        }
    }

    public void install() {
        if (installed) {
            return;
        }
        installed = true;
        register(new BroadcastReceiver() {
            @Override
            public void onReceive(Context context,
                    Intent intent) {
                if (intent == null
                        || !OCR_ACTION.equals(
                                intent.getAction())) {
                    return;
                }
                try {
                    String t = intent.getStringExtra(
                            "KEY_OCR_DATA");
                    String a = intent.getStringExtra(
                            "KEY_APP_NAME");
                    if (t == null
                            || t.trim().isEmpty()) {
                        return;
                    }
                    cacheText = t;
                    cacheApp = a == null ? "" : a;
                    cacheTs = System.currentTimeMillis();
                    cacheSeq++;
                    log("store len=" + t.length()
                            + " seq=" + cacheSeq);
                } catch (Throwable ignored) {
                }
            }
        }, new IntentFilter(OCR_ACTION));
        log("installed");
    }

    /** 新鲜（120 秒内）且非空的缓存文本；没有
     * 或过期返回 null。 */
    public static String freshText() {
        String t = cacheText;
        if (t == null || t.isEmpty()) {
            return null;
        }
        if (System.currentTimeMillis() - cacheTs
                > FRESH_MS) {
            return null;
        }
        return t;
    }

    public static String cachedApp() {
        return cacheApp == null ? "" : cacheApp;
    }

    public static long ageMs() {
        return cacheTs == 0L ? -1L
                : System.currentTimeMillis() - cacheTs;
    }

    // ---- v758 会话门 ----

    /** 识屏栏会话开始（注入成功）时打基线：
     * 记下当前 seq 与时间戳。此后只有 seq
     * 大于基线的 capture 才算「本会话的当
     * 前屏结果」。 */
    public static void markSessionStart() {
        sessionBaseSeq = cacheSeq;
        sessionStartTs = System.currentTimeMillis();
    }

    public static long sessionBaseSeq() {
        return sessionBaseSeq;
    }

    public static long sessionStartTs() {
        return sessionStartTs;
    }

    /** 最新一份 capture 的序号（0 = 还没存
     * 过任何一份）。 */
    public static long latestSeq() {
        return cacheSeq;
    }

    /** 最新一份 capture 的全文（不判新鲜——
     * 会话门由序号把关）；从没存过返回 ""。 */
    public static String latestText() {
        String t = cacheText;
        return t == null ? "" : t;
    }

    public static String latestApp() {
        return cacheApp == null ? "" : cacheApp;
    }

    public static long latestTs() {
        return cacheTs;
    }
}
