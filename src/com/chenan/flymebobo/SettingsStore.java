package com.chenan.flymebobo;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

/**
 * flymebobo 2.0 — 设置本地备份（v464 建，v469 修）。
 *
 * 用户 2026-11-23 “保证每次更新都不需要再重新设置一次” /
 * “能不能写入本地”：开关在 App 里显示记住了（prefs 还在），
 * 但实际功能没记住——SystemUI 那边的静态状态没跟上，或者
 * 卸载重装把 prefs 清掉了。所以设置除了写 SharedPreferences，
 * 再另外写一份到本地文件，两边都记。
 *
 * v469 根因（用户 2026-11-23 “写入本地配置没有生效”“更新安装
 * 还是要重新设置”）：v464 只写了 /data/local/tmp/，但这条路在
 * 用户手机上是 SELinux-blocked 的——FileLog 的注释早就记着：
 * “/data/local/tmp is SELinux-blocked”，日志文件在那条路就从来
 * 没出现过。SettingsStore 写过去静默失败（catch 吃掉），文件
 * 根本没建起来，恢复当然没生效。修法跟 FileLog 一个路子：多
 * 位置写、按顺序读。主位置改成 App 专属外部文件目录
 * （/sdcard/Android/data/com.chenan.flymebobo/files/）。
 * v473 再换位置（用户 2026-11-23 “覆盖安装”“你换个位置写文件”
 * “/sdcard/flymebobo”“自动创建这个文件夹保存配置”）：用户是
 * 覆盖安装（不卸载），文件没被删，但 SystemUI 读不到 App 专属
 * 目录（分区存储限制，别的进程进不去），所以“写了但不生效、
 * 每次安装都重置”。主位置改成 /sdcard/flymebobo/（公开目录，
 * 卸载不删，SystemUI 也能读；App 自动建文件夹）。
 * v475 su 兜底（用户 2026-11-23 “已经没有效果”“没有文件”）：
 * 普通 FileWriter 写 /sdcard/flymebobo/ 被 Android 11+ 分区存储
 * 拦住，文件根本没建起来。普通写失败就走 su（用户是 root 机，
 * App 里已有 su）：先写缓存里的临时文件，再 su 拷过去并 chmod
 * 644，SystemUI 和文件管理器都能读。
 *
 * 文件格式：一行一个 `f.<key>=<true|false>`（功能开关）等。
 * 解析时跳过坏行，不炸。
 */
public class SettingsStore {
    /** v464 的旧位置（SELinux-blocked，大概率写不进去，仍顺手写一份）。 */
    public static final String FILE_TMP =
            "/data/local/tmp/flymebobo_settings.txt";
    /** 备份文件名。 */
    public static final String FILE_NAME = "flymebobo_settings.txt";
    /** v473: 主位置改成 /sdcard/flymebobo/（用户 2026-11-23
     * “/sdcard/flymebobo”“自动创建这个文件夹保存配置”）。
     * 之前放在 App 专属外部目录（/sdcard/Android/data/…）不行：
     * 用户是覆盖安装（不卸载），文件没被删，但 SystemUI 读不到
     * 那个目录（分区存储限制，别的进程进不去 App 专属目录），
     * 所以“写了但不生效、每次安装都重置”。/sdcard/flymebobo/
     * 是公开目录，卸载不删，SystemUI 也能读；App 启动时自动
     * 建这个文件夹（mkdirs），不用用户手动建。 */
    public static final String DIR_PUBLIC = "/sdcard/flymebobo";
    public static final String DIR_PUBLIC_ALT =
            "/storage/emulated/0/flymebobo";
    /** App 专属外部文件目录（兜底位置，v469）。 */
    public static final String EXT_DIR =
            "/sdcard/Android/data/com.chenan.flymebobo/files";
    public static final String EXT_DIR_ALT =
            "/storage/emulated/0/Android/data/com.chenan.flymebobo/files";

    /** 功能开关在文件里的前缀。 */
    public static final String PREFIX_FEATURE = "f.";
    /** v504 (2.4.2): 按应用气泡规则在文件里的前缀
     * （r.<包名>=never|edge，见 AppRules）。 */
    public static final String PREFIX_RULE = "r.";
    /** v508: 场景例外在文件里的前缀
     * （x.<包名>=break|follow，见 SceneExceptions）。 */
    public static final String PREFIX_SCENE_EXC = "x.";
    /** v511: 线上游戏名单在文件里的前缀
     * （g.<包名>=1，见 GamePackages）。 */
    public static final String PREFIX_GAME = "g.";
    /** v525: 临时静默状态/设置在文件里的前缀
     * （t.until=<ms> 等，见 TempSilence）。 */
    public static final String PREFIX_TEMPSILENCE = "t.";
    /** v535: 按应用提示音规则在文件里的前缀
     * （s.<包名>=mute|<音效id>，见 SoundRules）。 */
    public static final String PREFIX_SOUND = "s.";

    /** 读的候选位置（按顺序，第一个有内容的胜出）。 */
    private static String[] readPaths() {
        return new String[]{
                DIR_PUBLIC + "/" + FILE_NAME,
                DIR_PUBLIC_ALT + "/" + FILE_NAME,
                EXT_DIR + "/" + FILE_NAME,
                EXT_DIR_ALT + "/" + FILE_NAME,
                FILE_TMP,
        };
    }

    // v923: saveAll 后台化（全盘审计卡死候选 3）——此前
    // saveAll 在调用线程同步跑全量序列化 + 三处文件写，
    // 普通写失败还落 su 路（waitFor 10 秒）；调用点约半
    // 数在主线程（MainActivity 每个开关一发、onCreate 的
    // bootHeal、NS 接收器），单次近秒级占用、极端 10 秒，
    // 与冷启动主页 alpha=0 叠加就是「打开白屏」。现
    // saveAll 只登记请求（序号 +1、记下 application
    // context）立刻返回，内部单线程执行器串行落盘：执行
    // 时才 buildContent 快照 prefs 全量，所以排队期间的
    // 多次请求天然合并（执行一轮后序号若又涨了再补一
    // 轮），后写覆盖先写。执行器任务不可取消、不关停，
    // 队列实际至多一个待执行任务；进程被强杀时尚未执
    // 行的最后一轮可能丢，但 prefs 本体已由调用方
    // commit/apply 落盘，镜像只是备份，自愈在 bootHeal。
    private static final Object SAVE_LOCK = new Object();
    private static ExecutorService saveExecutor;
    private static Context saveCtx;
    private static long saveSeq = 0L;
    private static boolean saveTaskActive = false;

    /** 把两份 prefs 的全部内容写进本地文件（App 侧调用）。
     * v923 起改为异步登记：本方法只记请求立刻返回，实际
     * 落盘在 SettingsStoreSave 线程串行执行（见上）。 */
    public static void saveAll(Context appCtx) {
        if (appCtx == null) {
            return;
        }
        try {
            Context app = appCtx.getApplicationContext();
            final Context use = app != null ? app : appCtx;
            synchronized (SAVE_LOCK) {
                saveCtx = use;
                saveSeq++;
                saveExecutorLocked();
                if (saveTaskActive) {
                    // 已有任务在排队/执行：它执行时会快照
                    // 最新 prefs，若执行期间序号又涨，任务
                    // 自己会再补一轮，不必再排新任务。
                    return;
                }
                saveTaskActive = true;
            }
            saveExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    while (true) {
                        long target;
                        Context c;
                        synchronized (SAVE_LOCK) {
                            target = saveSeq;
                            c = saveCtx;
                        }
                        try {
                            saveAllSync(c);
                        } catch (Throwable ignored) {
                            // 落盘失败不许带死保存线程。
                        }
                        synchronized (SAVE_LOCK) {
                            if (saveSeq == target) {
                                saveTaskActive = false;
                                return;
                            }
                        }
                    }
                }
            });
        } catch (Throwable ignored) {
            // 登记失败不影响主流程，prefs 本身还在。
        }
    }

    /** 保存执行器（懒建，须在 SAVE_LOCK 内调用）。
     * saveAll 与 v953 的 syncAgentSwapMirror 共用同一
     * 条单线程队列——本进程内的镜像写全部串行，不会
     * 出现全量重写与外科补行互相踩踏。 */
    private static ExecutorService saveExecutorLocked() {
        if (saveExecutor == null) {
            saveExecutor = Executors
                    .newSingleThreadExecutor(
                            new ThreadFactory() {
                                @Override
                                public Thread newThread(
                                        Runnable r) {
                                    Thread t = new Thread(
                                            r,
                                            "SettingsStoreSave");
                                    t.setDaemon(true);
                                    return t;
                                }
                            });
        }
        return saveExecutor;
    }

    /** v953: Agent 供血两键的外科式镜像同步——只改
     * 镜像文件里的 f.agentSwap / f.agentSwapMode 两
     * 行，其余行原样保留，不整文件重写。
     *
     * 病因（真机 2026-12-02 23:49 起）：镜像值此前只
     * 由 saveAll 全量重写决定，值取写者进程的 prefs
     * 内存快照——快照缺 agentSwap 键的进程（SystemUI
     * 侧 createPackageContext 快照冻结、从不跨进程刷
     * 新）一写就是 f.agentSwap=false，且拨开关的链路
     * 里没有任何一环回写镜像，于是 UI 开、镜像关能
     * 长期共存（探针按 wei 口径以镜像为门控事实源，
     * 机器人工具被摘、广告全跳过）。本方法由两个活
     * 值源调用：App 拨动时（src=app，值刚 commit）、
     * NS 收到 FEATURE_TOGGLE 时（src=ns-toggle，值
     * 是广播 extra 本人），都不经任何 prefs 快照。
     * 异步走保存执行器串行落盘，调用线程不阻塞。 */
    public static void syncAgentSwapMirror(Context appCtx,
            boolean enabled, String mode, String src) {
        if (appCtx == null) {
            return;
        }
        try {
            Context app = appCtx.getApplicationContext();
            final Context use = app != null ? app : appCtx;
            final boolean en = enabled;
            final String md = "key".equals(mode)
                    ? "key" : "free";
            final String tag = src == null ? "?" : src;
            ExecutorService ex;
            synchronized (SAVE_LOCK) {
                ex = saveExecutorLocked();
            }
            ex.execute(new Runnable() {
                @Override
                public void run() {
                    syncAgentSwapMirrorSync(use, en, md, tag);
                }
            });
        } catch (Throwable ignored) {
            // 同步失败不影响主流程，下次拨动会再同步。
        }
    }

    private static void syncAgentSwapMirrorSync(Context appCtx,
            boolean enabled, String mode, String src) {
        boolean any = false;
        // 主位置（/sdcard/flymebobo，探针与各文件侧
        // 读者读的就是这份；DIR_PUBLIC_ALT 是同一文
        // 件的另一路径，不重复处理）。
        try {
            File dir = new File(DIR_PUBLIC);
            dir.mkdirs();
            any |= patchAgentSwapLines(
                    new File(dir, FILE_NAME), appCtx,
                    enabled, mode, true);
        } catch (Throwable ignored) {
        }
        // 兜底位置 1：App 专属外部文件目录（与
        // saveAllSync 的落点对齐）。
        try {
            File extDir = appCtx.getExternalFilesDir(null);
            if (extDir != null) {
                extDir.mkdirs();
                any |= patchAgentSwapLines(
                        new File(extDir, FILE_NAME), appCtx,
                        enabled, mode, false);
            }
        } catch (Throwable ignored) {
        }
        // 兜底位置 2：/data/local/tmp。
        try {
            any |= patchAgentSwapLines(
                    new File(FILE_TMP), appCtx,
                    enabled, mode, false);
        } catch (Throwable ignored) {
        }
        if (any) {
            try {
                FileLog.i("Mirror agentSwap -> "
                        + (enabled ? "on" : "off")
                        + " (src=" + src + ")");
                FileLog.i("Mirror agentSwapMode -> "
                        + mode + " (src=" + src + ")");
            } catch (Throwable ignored) {
            }
        } else {
            try {
                FileLog.i("Mirror agentSwap sync: "
                        + "no mirror file patched (src="
                        + src + ")");
            } catch (Throwable ignored) {
            }
        }
    }

    /** 把一个已存在的镜像文件里的 f.agentSwap /
     * f.agentSwapMode 两行改成给定值（重复行只留第
     * 一行、缺失则补到文件尾），其余行逐行原样保留。
     * 文件不存在/读不到返回 false（不凭空建文件——
     * 镜像的建立仍归 saveAll 全量写）。写回走
     * writeFile 的 temp+rename 原子落盘；主位置普通
     * 写失败时走 su 兜底（与 saveAllSync 同口径）。 */
    private static boolean patchAgentSwapLines(File file,
            Context appCtx, boolean enabled, String mode,
            boolean suFallback) {
        try {
            if (file == null || !file.exists()) {
                return false;
            }
            String content = readTextRobust(
                    file.getAbsolutePath());
            if (content == null) {
                return false;
            }
            String boolLine = PREFIX_FEATURE + "agentSwap="
                    + enabled;
            String modeLine = PREFIX_FEATURE
                    + "agentSwapMode=" + mode;
            StringBuilder out = new StringBuilder();
            boolean seenBool = false;
            boolean seenMode = false;
            BufferedReader r = new BufferedReader(
                    new java.io.StringReader(content));
            try {
                String line;
                while ((line = r.readLine()) != null) {
                    String t = line.trim();
                    if (t.startsWith(PREFIX_FEATURE
                            + "agentSwap=")) {
                        if (!seenBool) {
                            out.append(boolLine)
                                    .append('\n');
                            seenBool = true;
                        }
                        continue;
                    }
                    if (t.startsWith(PREFIX_FEATURE
                            + "agentSwapMode=")) {
                        if (!seenMode) {
                            out.append(modeLine)
                                    .append('\n');
                            seenMode = true;
                        }
                        continue;
                    }
                    out.append(line).append('\n');
                }
            } finally {
                r.close();
            }
            if (!seenBool) {
                out.append(boolLine).append('\n');
            }
            if (!seenMode) {
                out.append(modeLine).append('\n');
            }
            String next = out.toString();
            if (next.equals(content)) {
                // 已一致：文件存在且值正确，算同步成功。
                return true;
            }
            boolean ok = writeFile(file, next);
            if (!ok && suFallback && appCtx != null) {
                ok = writeFileViaSu(appCtx, file, next);
            }
            return ok;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** v955: 「Aicy 任务机器人」开关（aicyRobotTool）
     * 的外科式镜像同步——与 v953 的 syncAgentSwap-
     * Mirror 同法：只改镜像文件里的 f.aicyRobotTool
     * 一行，其余行原样，不整文件重写；共用同一条保
     * 存执行器串行落盘。调用方同两处活值源：App 拨
     * 动时（src=app）、NS 收到 FEATURE_TOGGLE 时
     * （src=ns-toggle）。镜像是 Aicy 侧 AgentSwap-
     * Config 推送未达时的兜底事实源，不能让它停在
     * 别的进程快照的旧值上。 */
    public static void syncRobotToolMirror(Context appCtx,
            boolean enabled, String src) {
        if (appCtx == null) {
            return;
        }
        try {
            Context app = appCtx.getApplicationContext();
            final Context use = app != null ? app : appCtx;
            final boolean en = enabled;
            final String tag = src == null ? "?" : src;
            ExecutorService ex;
            synchronized (SAVE_LOCK) {
                ex = saveExecutorLocked();
            }
            ex.execute(new Runnable() {
                @Override
                public void run() {
                    syncRobotToolMirrorSync(use, en, tag);
                }
            });
        } catch (Throwable ignored) {
            // 同步失败不影响主流程，下次拨动会再同步。
        }
    }

    private static void syncRobotToolMirrorSync(
            Context appCtx, boolean enabled, String src) {
        boolean any = false;
        try {
            File dir = new File(DIR_PUBLIC);
            dir.mkdirs();
            any |= patchRobotToolLine(
                    new File(dir, FILE_NAME), appCtx,
                    enabled, true);
        } catch (Throwable ignored) {
        }
        try {
            File extDir = appCtx.getExternalFilesDir(null);
            if (extDir != null) {
                extDir.mkdirs();
                any |= patchRobotToolLine(
                        new File(extDir, FILE_NAME), appCtx,
                        enabled, false);
            }
        } catch (Throwable ignored) {
        }
        try {
            any |= patchRobotToolLine(
                    new File(FILE_TMP), appCtx,
                    enabled, false);
        } catch (Throwable ignored) {
        }
        try {
            if (any) {
                FileLog.i("Mirror aicyRobotTool -> "
                        + (enabled ? "on" : "off")
                        + " (src=" + src + ")");
            } else {
                FileLog.i("Mirror aicyRobotTool sync: "
                        + "no mirror file patched (src="
                        + src + ")");
            }
        } catch (Throwable ignored) {
        }
    }

    /** 把一个已存在的镜像文件里的 f.aicyRobotTool
     * 行改成给定值（重复行只留第一行、缺失补到文件
     * 尾），其余行逐行原样保留。文件不存在/读不到
     * 返回 false（不凭空建文件）。写回走 writeFile
     * 的 temp+rename 原子落盘；主位置普通写失败时
     * 走 su 兜底（与 patchAgentSwapLines 同口径）。 */
    private static boolean patchRobotToolLine(File file,
            Context appCtx, boolean enabled,
            boolean suFallback) {
        try {
            if (file == null || !file.exists()) {
                return false;
            }
            String content = readTextRobust(
                    file.getAbsolutePath());
            if (content == null) {
                return false;
            }
            String boolLine = PREFIX_FEATURE
                    + "aicyRobotTool=" + enabled;
            StringBuilder out = new StringBuilder();
            boolean seen = false;
            BufferedReader r = new BufferedReader(
                    new java.io.StringReader(content));
            try {
                String line;
                while ((line = r.readLine()) != null) {
                    String t = line.trim();
                    if (t.startsWith(PREFIX_FEATURE
                            + "aicyRobotTool=")) {
                        if (!seen) {
                            out.append(boolLine)
                                    .append('\n');
                            seen = true;
                        }
                        continue;
                    }
                    out.append(line).append('\n');
                }
            } finally {
                r.close();
            }
            if (!seen) {
                out.append(boolLine).append('\n');
            }
            String next = out.toString();
            if (next.equals(content)) {
                return true;
            }
            boolean ok = writeFile(file, next);
            if (!ok && suFallback && appCtx != null) {
                ok = writeFileViaSu(appCtx, file, next);
            }
            return ok;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** v1076: 节日皮肤键（festSkinDismissed /
     * festSkinManual；v1081 起调试键 festSkin-
     * Override 已撤除）的**同步**外科镜像——与
     * syncRobotToolMirror 同法只改镜像文件里对应
     * 一行，但**不排队、调用线程当场落盘**：这两
     * 键的写方（切黑白撤下 / 收藏页启用）写完紧接
     * 着就可能有 Activity 重建（onCreate 的
     * restoreToPrefs 读镜像文件）或广播触发的全
     * 量重载（FeatureFlags.load 文件优先）——
     * v1073 真机实测竞态：saveAll 自 v923 起是异
     * 步登记，文件还没落新值，restore 就拿旧文件
     * 值把 prefs 盖回、RELOAD 再把 SystemUI 侧
     * load 回旧皮肤（首切因文件里还没这个键而幸
     * 免、次切起必被打回）。故这两键写值后先同步
     * 补行再发广播；异步 saveAll 照常登记作全量
     * 兜底（执行时快照的 prefs 已是新值，两路不
     * 冲突）。 */
    public static void syncFestSkinMirrorNow(
            Context appCtx, String key, String value,
            String src) {
        if (appCtx == null || key == null) {
            return;
        }
        try {
            Context app = appCtx.getApplicationContext();
            Context use = app != null ? app : appCtx;
            String val = value == null ? "" : value;
            boolean any = false;
            try {
                File dir = new File(DIR_PUBLIC);
                dir.mkdirs();
                any |= patchFestSkinLine(
                        new File(dir, FILE_NAME), use,
                        key, val, true);
            } catch (Throwable ignored) {
            }
            try {
                File extDir = use.getExternalFilesDir(
                        null);
                if (extDir != null) {
                    extDir.mkdirs();
                    any |= patchFestSkinLine(
                            new File(extDir, FILE_NAME),
                            use, key, val, false);
                }
            } catch (Throwable ignored) {
            }
            try {
                any |= patchFestSkinLine(
                        new File(FILE_TMP), use, key,
                        val, false);
            } catch (Throwable ignored) {
            }
            try {
                FileLog.i("Mirror " + key + " -> "
                        + val + " (sync, src=" + src
                        + ", any=" + any + ")");
            } catch (Throwable ignored) {
            }
        } catch (Throwable ignored) {
            // 同步失败不影响主流程：prefs 本体已由
            // 调用方落盘，异步 saveAll 与 bootHeal
            // 会自愈镜像。
        }
    }

    /** 把一个已存在的镜像文件里的 f.<key> 行改
     * 成给定值（重复行只留第一行、缺失补到文件
     * 尾），其余行逐行原样保留。与
     * patchRobotToolLine 同法；文件不存在/读不到
     * 返回 false（不凭空建文件——镜像的建立仍归
     * saveAll 全量写）。写回走 writeFile 的
     * temp+rename 原子落盘；主位置普通写失败时走
     * su 兜底（与 saveAllSync 同口径）。 */
    private static boolean patchFestSkinLine(File file,
            Context appCtx, String key, String value,
            boolean suFallback) {
        try {
            if (file == null || !file.exists()) {
                return false;
            }
            String content = readTextRobust(
                    file.getAbsolutePath());
            if (content == null) {
                return false;
            }
            String head = PREFIX_FEATURE + key + "=";
            String want = head + value;
            StringBuilder out = new StringBuilder();
            boolean seen = false;
            BufferedReader r = new BufferedReader(
                    new java.io.StringReader(content));
            try {
                String line;
                while ((line = r.readLine()) != null) {
                    String t = line.trim();
                    if (t.startsWith(head)) {
                        if (!seen) {
                            out.append(want)
                                    .append('\n');
                            seen = true;
                        }
                        continue;
                    }
                    out.append(line).append('\n');
                }
            } finally {
                r.close();
            }
            if (!seen) {
                out.append(want).append('\n');
            }
            String next = out.toString();
            if (next.equals(content)) {
                // 已一致：文件存在且值正确，算同步
                // 成功。
                return true;
            }
            boolean ok = writeFile(file, next);
            if (!ok && suFallback && appCtx != null) {
                ok = writeFileViaSu(appCtx, file,
                        next);
            }
            return ok;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** v977: 天气接口（wxSrc=openmeteo/custom）的
     * 外科式镜像同步——与 syncRobotToolMirror 同
     * 法：只改镜像文件里的 f.wxSrc 一行，其余行原
     * 样。镜像只带接口选择本身（无秘密）；自定义
     * 地址（含用户 Token）绝不进镜像——它加密存
     * 在 flymebobo_morning prefs 里、拉取在 App 进
     * 程内完成，SystemUI 侧只需要知道当前选的是
     * 哪个源，好核对 weather_live.txt 的源标记。 */
    /** v1265: 源切换须与立即重拉原子化——镜像异
     * 步写会让面板先读到旧源、刚拉回来的新源又
     * 被当成旧源作废；调用方只有两处选源保存，
     * 镜像文件极小，改同步写。值直通 custom /
     * selfuse / openmeteo 三档，不再坍缩。 */
    public static void syncWxSrcMirror(Context appCtx,
            String src, String tag) {
        if (appCtx == null) {
            return;
        }
        try {
            Context app = appCtx.getApplicationContext();
            final Context use = app != null ? app : appCtx;
            final String val;
            if (MorningReceiver.WX_SRC_CUSTOM
                    .equals(src)) {
                val = MorningReceiver.WX_SRC_CUSTOM;
            } else if (MorningReceiver.WX_SRC_SELFUSE
                    .equals(src)) {
                val = MorningReceiver.WX_SRC_SELFUSE;
            } else {
                val = MorningReceiver.WX_SRC_OPENMETEO;
            }
            final String from = tag == null ? "?" : tag;
            syncWxSrcMirrorSync(use, val, from);
        } catch (Throwable ignored) {
            // 同步失败不影响主流程，下次拨动会再同步。
        }
    }

    private static void syncWxSrcMirrorSync(
            Context appCtx, String src, String tag) {
        boolean any = false;
        try {
            File dir = new File(DIR_PUBLIC);
            dir.mkdirs();
            any |= patchWxSrcLine(
                    new File(dir, FILE_NAME), appCtx,
                    src, true);
        } catch (Throwable ignored) {
        }
        try {
            File extDir = appCtx.getExternalFilesDir(null);
            if (extDir != null) {
                extDir.mkdirs();
                any |= patchWxSrcLine(
                        new File(extDir, FILE_NAME),
                        appCtx, src, false);
            }
        } catch (Throwable ignored) {
        }
        try {
            any |= patchWxSrcLine(new File(FILE_TMP),
                    appCtx, src, false);
        } catch (Throwable ignored) {
        }
        try {
            if (any) {
                FileLog.i("Mirror wxSrc -> " + src
                        + " (src=" + tag + ")");
            } else {
                FileLog.i("Mirror wxSrc sync: no mirror "
                        + "file patched (src=" + tag + ")");
            }
        } catch (Throwable ignored) {
        }
    }

    /** 把一个已存在的镜像文件里的 f.wxSrc 行改成
     * 给定值（重复行只留第一行、缺失补到文件尾），
     * 其余行逐行原样保留。与 patchRobotToolLine 同
     * 口径：文件不存在/读不到返回 false（不凭空建
     * 文件），写回走 temp+rename，主位置失败 su 兜
     * 底。 */
    private static boolean patchWxSrcLine(File file,
            Context appCtx, String src,
            boolean suFallback) {
        try {
            if (file == null || !file.exists()) {
                return false;
            }
            String content = readTextRobust(
                    file.getAbsolutePath());
            if (content == null) {
                return false;
            }
            String want = PREFIX_FEATURE + "wxSrc="
                    + src;
            StringBuilder out = new StringBuilder();
            boolean seen = false;
            BufferedReader r = new BufferedReader(
                    new java.io.StringReader(content));
            try {
                String line;
                while ((line = r.readLine()) != null) {
                    String t = line.trim();
                    if (t.startsWith(PREFIX_FEATURE
                            + "wxSrc=")) {
                        if (!seen) {
                            out.append(want).append('\n');
                            seen = true;
                        }
                        continue;
                    }
                    out.append(line).append('\n');
                }
            } finally {
                r.close();
            }
            if (!seen) {
                out.append(want).append('\n');
            }
            String next = out.toString();
            if (next.equals(content)) {
                return true;
            }
            boolean ok = writeFile(file, next);
            if (!ok && suFallback && appCtx != null) {
                ok = writeFileViaSu(appCtx, file, next);
            }
            return ok;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** v1154: 自带 Key 语音四行的外科式镜像同步
     * ——只改镜像文件里的 f.aiTtsBase / f.aiTtsModel
     * / f.aiTtsVoice / f.aiTtsReady 四行，其余行原
     * 样保留。病因与 wxSrc 同：SystemUI 的 Voice-
     * Announcer 要判「自带 Key 语音可不可用」并知
     * 道模型/音色，但 Key 本体只存 App 进程私有
     * prefs、SystemUI 不碰 Key（v600 口径）——非
     * 密四值（接口地址/语音模型/音色/就绪位）走镜
     * 像递过去，合成动作本身回 App 进程做（OwnKey-
     * TtsBridge）。就绪位由 App 进程按「Key 非空 +
     * 地址非空」算好递来，SystemUI 不猜。调用方：
     * App 保存 AI 设置/选通道音色/克隆增删时与 NS
     * 连接时（src 分别 app/pick/ns）。 */
    public static void syncAiTtsMirror(Context appCtx,
            String base, String model, String voice,
            boolean ready, String src) {
        if (appCtx == null) {
            return;
        }
        try {
            Context app = appCtx.getApplicationContext();
            final Context use = app != null ? app : appCtx;
            final String b = base == null ? ""
                    : base.trim();
            final String m = OwnKeyTts.parseModel(model);
            // v1155: 音色归一按模型口径（非 Cosy-
            // Voice2 的手填 ID/克隆 uri 不许被
            // Cosy 的 parseVoice 压成 claire）。
            final String v = OwnKeyTts
                    .parseVoiceForModel(m, voice);
            final boolean r = ready;
            final String from = src == null ? "?" : src;
            ExecutorService ex;
            synchronized (SAVE_LOCK) {
                ex = saveExecutorLocked();
            }
            ex.execute(new Runnable() {
                @Override
                public void run() {
                    syncAiTtsMirrorSync(use, b, m, v, r,
                            from);
                }
            });
        } catch (Throwable ignored) {
            // 同步失败不影响主流程，下次拨动会再同步。
        }
    }

    private static void syncAiTtsMirrorSync(
            Context appCtx, String base, String model,
            String voice, boolean ready, String tag) {
        boolean any = false;
        try {
            File dir = new File(DIR_PUBLIC);
            dir.mkdirs();
            any |= patchAiTtsLines(
                    new File(dir, FILE_NAME), appCtx,
                    base, model, voice, ready, true);
        } catch (Throwable ignored) {
        }
        try {
            File extDir = appCtx.getExternalFilesDir(null);
            if (extDir != null) {
                extDir.mkdirs();
                any |= patchAiTtsLines(
                        new File(extDir, FILE_NAME),
                        appCtx, base, model, voice,
                        ready, false);
            }
        } catch (Throwable ignored) {
        }
        try {
            any |= patchAiTtsLines(new File(FILE_TMP),
                    appCtx, base, model, voice, ready,
                    false);
        } catch (Throwable ignored) {
        }
        try {
            FileLog.i("Mirror aiTts -> ready=" + ready
                    + " model=" + model
                    + " (src=" + tag + ", patched="
                    + any + ")");
        } catch (Throwable ignored) {
        }
    }

    /** 把一个已存在的镜像文件里的 aiTts 四行改成
     * 给定值（重复行只留第一行、缺失补到文件尾），
     * 其余行逐行原样保留。与 patchRobotBrainLines
     * 同口径：文件不存在/读不到返回 false（不凭空
     * 建文件），写回走 temp+rename，主位置失败 su
     * 兜底。值里不许带换行（调用方已 parse 夹过，
     * 这里再兜一刀防串行）。 */
    /** v1156: 「数据走主设备」启用态（ttsVia-
     *  Primary 一键）的镜像同步——与 syncAiTts-
     *  Mirror 同法：只改镜像文件里的这一行，其余
     *  行原样。用途：VoiceAnnouncer 在 SystemUI
     *  进程凭 FeatureFlags.ttsViaPrimary 决定播报
     *  先走主设备委托腿；启用态由 App 进程的
     *  CfgShare 算好（从设备＋安全关）递来，
     *  SystemUI 不猜。调用方：CfgShare attach 与
     *  watcher 变化沿（src=attach/watch）、
     *  PrimaryTts 注册时（src=ns）。 */
    public static void syncCfgShareMirror(
            Context appCtx, boolean via, String src) {
        if (appCtx == null) {
            return;
        }
        try {
            Context app = appCtx.getApplicationContext();
            final Context use = app != null ? app
                    : appCtx;
            final boolean v = via;
            final String from = src == null ? "?"
                    : src;
            ExecutorService ex;
            synchronized (SAVE_LOCK) {
                ex = saveExecutorLocked();
            }
            ex.execute(new Runnable() {
                @Override
                public void run() {
                    boolean any = false;
                    try {
                        File dir = new File(DIR_PUBLIC);
                        dir.mkdirs();
                        any |= patchOneFeatureLine(
                                new File(dir, FILE_NAME),
                                use, "ttsViaPrimary",
                                v ? "true" : "false",
                                true);
                    } catch (Throwable ignored) {
                    }
                    try {
                        File extDir = use
                                .getExternalFilesDir(
                                        null);
                        if (extDir != null) {
                            extDir.mkdirs();
                            any |= patchOneFeatureLine(
                                    new File(extDir,
                                            FILE_NAME),
                                    use, "ttsViaPrimary",
                                    v ? "true" : "false",
                                    false);
                        }
                    } catch (Throwable ignored) {
                    }
                    try {
                        any |= patchOneFeatureLine(
                                new File(FILE_TMP), use,
                                "ttsViaPrimary",
                                v ? "true" : "false",
                                false);
                    } catch (Throwable ignored) {
                    }
                    try {
                        FileLog.i("Mirror cfgShare ->"
                                + " ttsViaPrimary=" + v
                                + " (src=" + from
                                + ", patched=" + any
                                + ")");
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
            // 同步失败不影响主流程，下次变化会再同步。
        }
    }

    /** 单键外科补丁：把镜像文件里 PREFIX_FEATURE
     *  +key 那一行改成给定值（重复行只留第一行、
     *  缺失补到文件尾），其余行逐行原样保留。与
     *  patchAiTtsLines 同口径：文件不存在返回
     *  false（不凭空建文件），写回走 writeFile，
     *  主位置失败 su 兜底（仅 suFallback 时）。 */
    private static boolean patchOneFeatureLine(
            File file, Context appCtx, String key,
            String val, boolean suFallback) {
        try {
            if (file == null || !file.exists()) {
                return false;
            }
            String content = readTextRobust(
                    file.getAbsolutePath());
            if (content == null) {
                return false;
            }
            String prefix = PREFIX_FEATURE + key + "=";
            StringBuilder out = new StringBuilder();
            boolean seen = false;
            BufferedReader r = new BufferedReader(
                    new java.io.StringReader(content));
            try {
                String line;
                while ((line = r.readLine()) != null) {
                    String t = line.trim();
                    if (t.startsWith(prefix)) {
                        if (!seen) {
                            out.append(prefix)
                                    .append(val)
                                    .append('\n');
                            seen = true;
                        }
                        continue;
                    }
                    out.append(line).append('\n');
                }
            } finally {
                r.close();
            }
            if (!seen) {
                out.append(prefix).append(val)
                        .append('\n');
            }
            String next = out.toString();
            if (next.equals(content)) {
                return true;
            }
            boolean ok = writeFile(file, next);
            if (!ok && suFallback && appCtx != null) {
                ok = writeFileViaSu(appCtx, file, next);
            }
            return ok;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean patchAiTtsLines(File file,
            Context appCtx, String base, String model,
            String voice, boolean ready,
            boolean suFallback) {
        try {
            if (file == null || !file.exists()) {
                return false;
            }
            String content = readTextRobust(
                    file.getAbsolutePath());
            if (content == null) {
                return false;
            }
            String[] keys = {"aiTtsBase", "aiTtsModel",
                    "aiTtsVoice", "aiTtsReady"};
            String[] vals = {
                    base.replace('\n', ' ').trim(),
                    model.replace('\n', ' ').trim(),
                    voice.replace('\n', ' ').trim(),
                    ready ? "true" : "false"};
            boolean[] seen = new boolean[keys.length];
            StringBuilder out = new StringBuilder();
            BufferedReader r = new BufferedReader(
                    new java.io.StringReader(content));
            try {
                String line;
                while ((line = r.readLine()) != null) {
                    String t = line.trim();
                    int hit = -1;
                    for (int i = 0; i < keys.length;
                            i++) {
                        if (t.startsWith(PREFIX_FEATURE
                                + keys[i] + "=")) {
                            hit = i;
                            break;
                        }
                    }
                    if (hit >= 0) {
                        if (!seen[hit]) {
                            out.append(PREFIX_FEATURE)
                                    .append(keys[hit])
                                    .append('=')
                                    .append(vals[hit])
                                    .append('\n');
                            seen[hit] = true;
                        }
                        continue;
                    }
                    out.append(line).append('\n');
                }
            } finally {
                r.close();
            }
            for (int i = 0; i < keys.length; i++) {
                if (!seen[i]) {
                    out.append(PREFIX_FEATURE)
                            .append(keys[i]).append('=')
                            .append(vals[i]).append('\n');
                }
            }
            String next = out.toString();
            if (next.equals(content)) {
                return true;
            }
            boolean ok = writeFile(file, next);
            if (!ok && suFallback && appCtx != null) {
                ok = writeFileViaSu(appCtx, file, next);
            }
            return ok;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** v956: 「任务机器人换供血」两键（robotBrainSwap
     * + robotBrainMode）的外科式镜像同步——与 v953
     * 的 syncAgentSwapMirror 同法：只改镜像文件里的
     * 这两行，其余行原样，不整文件重写；共用同一条
     * 保存执行器串行落盘。调用方同两处活值源：App 拨
     * 动/切模式时（src=app）、NS 收到 FEATURE_TOGGLE
     * 时（src=ns-toggle）。镜像是 taskagent 侧
     * PredictBrain.install 的兜底事实源，也是 Aicy
     * 侧 AgentSwapConfig 推送未达时的兜底，不能让它
     * 停在别的进程快照的旧值上。 */
    public static void syncRobotBrainMirror(Context appCtx,
            boolean enabled, String mode, String src) {
        if (appCtx == null) {
            return;
        }
        try {
            Context app = appCtx.getApplicationContext();
            final Context use = app != null ? app : appCtx;
            final boolean en = enabled;
            final String md = "paid".equals(mode)
                    ? "paid" : "free";
            final String tag = src == null ? "?" : src;
            ExecutorService ex;
            synchronized (SAVE_LOCK) {
                ex = saveExecutorLocked();
            }
            ex.execute(new Runnable() {
                @Override
                public void run() {
                    syncRobotBrainMirrorSync(use, en, md,
                            tag);
                }
            });
        } catch (Throwable ignored) {
            // 同步失败不影响主流程，下次拨动会再同步。
        }
    }

    private static void syncRobotBrainMirrorSync(
            Context appCtx, boolean enabled, String mode,
            String src) {
        boolean any = false;
        try {
            File dir = new File(DIR_PUBLIC);
            dir.mkdirs();
            any |= patchRobotBrainLines(
                    new File(dir, FILE_NAME), appCtx,
                    enabled, mode, true);
        } catch (Throwable ignored) {
        }
        try {
            File extDir = appCtx.getExternalFilesDir(null);
            if (extDir != null) {
                extDir.mkdirs();
                any |= patchRobotBrainLines(
                        new File(extDir, FILE_NAME), appCtx,
                        enabled, mode, false);
            }
        } catch (Throwable ignored) {
        }
        try {
            any |= patchRobotBrainLines(
                    new File(FILE_TMP), appCtx,
                    enabled, mode, false);
        } catch (Throwable ignored) {
        }
        try {
            if (any) {
                FileLog.i("Mirror robotBrainSwap -> "
                        + (enabled ? "on" : "off")
                        + " (src=" + src + ")");
                FileLog.i("Mirror robotBrainMode -> "
                        + mode + " (src=" + src + ")");
            } else {
                FileLog.i("Mirror robotBrain sync: "
                        + "no mirror file patched (src="
                        + src + ")");
            }
        } catch (Throwable ignored) {
        }
    }

    /** 把一个已存在的镜像文件里的 f.robotBrainSwap
     * 与 f.robotBrainMode 两行改成给定值（每键重复行
     * 只留第一行、缺失补到文件尾），其余行逐行原样
     * 保留。文件不存在/读不到返回 false（不凭空建文
     * 件）。写回走 writeFile 的 temp+rename 原子落
     * 盘；主位置普通写失败时走 su 兜底（与
     * patchAgentSwapLines 同口径）。 */
    private static boolean patchRobotBrainLines(File file,
            Context appCtx, boolean enabled, String mode,
            boolean suFallback) {
        try {
            if (file == null || !file.exists()) {
                return false;
            }
            String content = readTextRobust(
                    file.getAbsolutePath());
            if (content == null) {
                return false;
            }
            String boolLine = PREFIX_FEATURE
                    + "robotBrainSwap=" + enabled;
            String modeLine = PREFIX_FEATURE
                    + "robotBrainMode="
                    + ("paid".equals(mode)
                            ? "paid" : "free");
            StringBuilder out = new StringBuilder();
            boolean seenBool = false;
            boolean seenMode = false;
            BufferedReader r = new BufferedReader(
                    new java.io.StringReader(content));
            try {
                String line;
                while ((line = r.readLine()) != null) {
                    String t = line.trim();
                    if (t.startsWith(PREFIX_FEATURE
                            + "robotBrainSwap=")) {
                        if (!seenBool) {
                            out.append(boolLine)
                                    .append('\n');
                            seenBool = true;
                        }
                        continue;
                    }
                    if (t.startsWith(PREFIX_FEATURE
                            + "robotBrainMode=")) {
                        if (!seenMode) {
                            out.append(modeLine)
                                    .append('\n');
                            seenMode = true;
                        }
                        continue;
                    }
                    out.append(line).append('\n');
                }
            } finally {
                r.close();
            }
            if (!seenBool) {
                out.append(boolLine).append('\n');
            }
            if (!seenMode) {
                out.append(modeLine).append('\n');
            }
            String next = out.toString();
            if (next.equals(content)) {
                return true;
            }
            boolean ok = writeFile(file, next);
            if (!ok && suFallback && appCtx != null) {
                ok = writeFileViaSu(appCtx, file, next);
            }
            return ok;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** v923: 原 saveAll 本体（同步全量落盘），现只由保存
     * 线程调用。主位置是 /sdcard/flymebobo/（v473，用户
     * 指定；自动建文件夹，公开目录，卸载不删，SystemUI
     * 也能读）。App 专属外部目录和 /data/local/tmp 顺手
     * 也写一份（能写就写，写不上拉倒，不报错）。 */
    private static void saveAllSync(Context appCtx) {
        if (appCtx == null) {
            return;
        }
        String content = buildContent(appCtx);
        if (content == null) {
            return;
        }
        // 主位置：/sdcard/flymebobo/（自动建文件夹）。
        // v475: 普通写失败就走 su（用户 2026-11-23 “已经没有效果”——
        // v473 的 /sdcard/flymebobo/ 写不进去，Android 11+ 分区存储
        // 拦住了 App 直接写 /sdcard/ 下的自定义目录；用户是 root
        // 机，App 里已有 su（重启 SystemUI 按钮就走 su），用 su
        // 建文件夹+拷文件一定能写进去）。
        // v715: 三个位置逐个记成败，最后打一行日志——用户反馈
        // “重启后轻气泡变经典、开关还显示开着”时，能从日志直接
        // 看出镜像文件到底写没写进去、写的哪。
        StringBuilder okList = new StringBuilder();
        StringBuilder failList = new StringBuilder();
        boolean pubOk = false;
        try {
            File dir = new File(DIR_PUBLIC);
            dir.mkdirs();
            File dest = new File(dir, FILE_NAME);
            pubOk = writeFile(dest, content);
            if (!pubOk) {
                pubOk = writeFileViaSu(appCtx, dest, content);
            }
        } catch (Throwable ignored) {
        }
        noteSave(okList, failList,
                DIR_PUBLIC + "/" + FILE_NAME, pubOk);
        // 兜底位置 1：App 专属外部文件目录。
        String extPath = null;
        boolean extOk = false;
        try {
            File extDir = appCtx.getExternalFilesDir(null);
            if (extDir != null) {
                extDir.mkdirs();
                File extFile = new File(extDir, FILE_NAME);
                extPath = extFile.getAbsolutePath();
                extOk = writeFile(extFile, content);
            }
        } catch (Throwable ignored) {
        }
        if (extPath != null) {
            noteSave(okList, failList, extPath, extOk);
        }
        // 兜底位置 2：/data/local/tmp（能写就写，写不上拉倒）。
        boolean tmpOk = false;
        try {
            File tmp = new File(FILE_TMP);
            File parent = tmp.getParentFile();
            if (parent != null) {
                parent.mkdirs();
            }
            tmpOk = writeFile(tmp, content);
        } catch (Throwable ignored) {
        }
        noteSave(okList, failList, FILE_TMP, tmpOk);
        try {
            FileLog.i("SettingsStore save ok="
                    + (okList.length() == 0 ? "-" : okList.toString())
                    + " fail="
                    + (failList.length() == 0
                            ? "-" : failList.toString()));
        } catch (Throwable ignored) {
        }
    }

    /** v715: 把一个位置的写入结果记进 ok/fail 列表（逗号分隔）。 */
    private static void noteSave(StringBuilder okList,
            StringBuilder failList, String path, boolean success) {
        StringBuilder list = success ? okList : failList;
        if (list.length() > 0) {
            list.append(',');
        }
        list.append(path);
    }

    private static String buildContent(Context appCtx) {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("# flymebobo settings backup (v469)\n");
            SharedPreferences fPrefs = appCtx.getSharedPreferences(
                    "flymebobo_features", Context.MODE_PRIVATE);
            for (Map.Entry<String, ?> e : fPrefs.getAll().entrySet()) {
                if (e.getKey() == null || e.getValue() == null) {
                    continue;
                }
                // v482: musicLed_taps 是 int 计数器（反方向的钟点了
                // 几下），不是布尔开关——不能跟开关一起备成 f.*。
                // 不然下次 restoreToPrefs 会把它当布尔读回来
                // （putBoolean），再 getInt 就 ClassCastException，
                // App 一打开就闪退（用户 2026-11-23 “打开了之后
                // 关上，然后 APP 就会进不去”就是这个：开关开→关，
                // saveAll 把 f.musicLed_taps=10 写进备份，下次打开
                // restore 把它写成布尔，计数器一读就崩）。
                if ("musicLed_taps".equals(e.getKey())) {
                    continue;
                }
                // v827: keepOriginal 不在循环里泛写——循环
                // 后有显式保底行（理由见彼处注释）。
                if ("keepOriginal".equals(e.getKey())) {
                    continue;
                }
                // v932: agentSwap 同款——循环后有显式保
                // 底行（理由见彼处注释）。
                if ("agentSwap".equals(e.getKey())) {
                    continue;
                }
                // v953: agentSwapMode 同款——改由保底段
                // 统一写（缺键时保镜像现值，见彼处）。
                if ("agentSwapMode".equals(e.getKey())) {
                    continue;
                }
                // v955: aicyRobotTool 同款——保底段统一
                // 写（缺键时保镜像现值，见彼处）。
                if ("aicyRobotTool".equals(e.getKey())) {
                    continue;
                }
                // v956: robotBrainSwap / robotBrainMode
                // 同款——保底段统一写（缺键时保镜像现
                // 值，见彼处）。
                if ("robotBrainSwap".equals(e.getKey())
                        || "robotBrainMode".equals(
                                e.getKey())) {
                    continue;
                }
                sb.append(PREFIX_FEATURE).append(e.getKey()).append('=')
                        .append(e.getValue().toString()).append('\n');
            }
            // v827: keepOriginal 显式保底——镜像文件里必须
            // 恒有 f.keepOriginal 一行：文件侧读者
            // （FeatureFlags.load 的 fileOrPrefsBool）靠它
            // 跟 App 的开关保持一致；泛写只在 prefs 里有
            // 这个键时才带得出来，键缺失时文件侧会读空
            // 回退到各自进程的 prefs（SystemUI 读不到 App
            // 的 prefs，等于恒关）。值以 prefs 落盘为准，
            // prefs 也没有就写默认 false（开关默认关）。
            sb.append(PREFIX_FEATURE).append("keepOriginal")
                    .append('=')
                    .append(fPrefs.getBoolean(
                            "keepOriginal", false))
                    .append('\n');
            // v932: agentSwap 显式保底（v827 keepOriginal
            // 同款）——真机实锤：它只靠上面的泛写时，写
            // 镜像进程的 prefs 快照里若缺这个键（NS 进程
            // 的旧快照根本没载过它），镜像里就恒无
            // f.agentSwap 一行，文件侧读者（Aicy 侧
            // AgentSwapConfig.load、FeatureFlags.load 的
            // fileOrPrefsBool）读到的就是 null/回退。恒
            // 写一行，文件侧永远有值可读；恢复走
            // restoreFeatureTyped 按现值分型（无现值时
            // 非字符串声明键落布尔支），布尔无毒值风险。
            // v953 硬化：值只在写者 prefs 里真有这个键
            // 时才以 prefs 为准；缺键（陈旧/未载入快照）
            // 时保留镜像现值，镜像也没有才落默认
            // false——此前缺键恒写 false，正是「UI 开、
            // 镜像关」长期共存的毒源（真机 2026-12-02
            // 23:49 起镜像被翻成 off 再没回来）。两键
            // 的活值正道是拨动时的 syncAgentSwapMirror
            // 外科同步，这里只负责不把现值写坏。
            boolean swapOn;
            boolean swapFromPrefs = false;
            try {
                if (fPrefs.contains("agentSwap")) {
                    swapOn = fPrefs.getBoolean(
                            "agentSwap", false);
                    swapFromPrefs = true;
                } else {
                    swapOn = false;
                }
            } catch (Throwable poison) {
                // 异型毒值：不当真值用，落保现值分支。
                swapOn = false;
            }
            if (!swapFromPrefs) {
                Boolean kept = fileFeature("agentSwap");
                if (kept != null) {
                    swapOn = kept.booleanValue();
                }
            }
            sb.append(PREFIX_FEATURE).append("agentSwap")
                    .append('=')
                    .append(swapOn)
                    .append('\n');
            // v953: agentSwapMode 显式保底（同上口径：
            // prefs 有键以 prefs 为准、缺键保镜像现
            // 值、再缺落默认 free；值只认 key/free）。
            String swapMode = null;
            try {
                Object mo = fPrefs.getAll()
                        .get("agentSwapMode");
                if (mo instanceof String) {
                    swapMode = "key".equals(mo)
                            ? "key" : "free";
                }
            } catch (Throwable ignored) {
                swapMode = null;
            }
            if (swapMode == null) {
                String keptMode = fileFeatureString(
                        "agentSwapMode");
                swapMode = "key".equals(keptMode)
                        ? "key" : "free";
            }
            sb.append(PREFIX_FEATURE).append("agentSwapMode")
                    .append('=')
                    .append(swapMode)
                    .append('\n');
            // v955: aicyRobotTool 显式保底（同 agentSwap
            // 口径：写者 prefs 有键以 prefs 为准、缺键
            // 保镜像现值、再缺落默认 false）——文件侧
            // 读者（Aicy 侧 AgentSwapConfig.load 的镜
            // 像兜底）恒有值可读；活值正道是拨动时的
            // syncRobotToolMirror 外科同步。
            boolean robotOn;
            boolean robotFromPrefs = false;
            try {
                if (fPrefs.contains("aicyRobotTool")) {
                    robotOn = fPrefs.getBoolean(
                            "aicyRobotTool", false);
                    robotFromPrefs = true;
                } else {
                    robotOn = false;
                }
            } catch (Throwable poison) {
                robotOn = false;
            }
            if (!robotFromPrefs) {
                Boolean keptRobot = fileFeature(
                        "aicyRobotTool");
                if (keptRobot != null) {
                    robotOn = keptRobot.booleanValue();
                }
            }
            sb.append(PREFIX_FEATURE).append("aicyRobotTool")
                    .append('=')
                    .append(robotOn)
                    .append('\n');
            // v956: robotBrainSwap 显式保底（同
            // agentSwap 口径：写者 prefs 有键以 prefs
            // 为准、缺键保镜像现值、再缺落默认
            // false）——文件侧读者（taskagent 侧
            // PredictBrain.install 的镜像兜底、Aicy 侧
            // AgentSwapConfig.load）恒有值可读；活值
            // 正道是拨动时的 syncRobotBrainMirror 外
            // 科同步。
            boolean brainOn;
            boolean brainFromPrefs = false;
            try {
                if (fPrefs.contains("robotBrainSwap")) {
                    brainOn = fPrefs.getBoolean(
                            "robotBrainSwap", false);
                    brainFromPrefs = true;
                } else {
                    brainOn = false;
                }
            } catch (Throwable poison) {
                brainOn = false;
            }
            if (!brainFromPrefs) {
                Boolean keptBrain = fileFeature(
                        "robotBrainSwap");
                if (keptBrain != null) {
                    brainOn = keptBrain.booleanValue();
                }
            }
            sb.append(PREFIX_FEATURE).append("robotBrainSwap")
                    .append('=')
                    .append(brainOn)
                    .append('\n');
            // v956: robotBrainMode 显式保底（同
            // agentSwapMode 口径：prefs 有键以 prefs
            // 为准、缺键保镜像现值、再缺落默认
            // free；值只认 paid/free）。
            String brainMode = null;
            try {
                Object bm = fPrefs.getAll()
                        .get("robotBrainMode");
                if (bm instanceof String) {
                    brainMode = "paid".equals(bm)
                            ? "paid" : "free";
                }
            } catch (Throwable ignored) {
                brainMode = null;
            }
            if (brainMode == null) {
                String keptBm = fileFeatureString(
                        "robotBrainMode");
                brainMode = "paid".equals(keptBm)
                        ? "paid" : "free";
            }
            sb.append(PREFIX_FEATURE).append("robotBrainMode")
                    .append('=')
                    .append(brainMode)
                    .append('\n');
            // v977: wxSrc 显式保底（同 robotBrainMode
            // 口径：morning prefs 有键以 prefs 为准、
            // 缺键保镜像现值、再缺落出厂默认）——
            // SystemUI 侧 BubbleWindow 靠 f.wxSrc 核
            // 对 weather_live 的源标记，全量重写不能
            // 把这行冲没；活值正道是设置页拨动时的
            // syncWxSrcMirror 外科同步。镜像只带接口
            // 选择，自定义地址（含 Token）永不进镜像。
            String wxSrcVal = null;
            try {
                String raw = MorningReceiver.prefs(appCtx)
                        .getString(
                                MorningReceiver.PREF_WX_SRC,
                                null);
                if (MorningReceiver.WX_SRC_CUSTOM
                        .equals(raw)
                        || MorningReceiver
                                .WX_SRC_OPENMETEO
                                .equals(raw)) {
                    wxSrcVal = raw;
                }
            } catch (Throwable ignored) {
                wxSrcVal = null;
            }
            if (wxSrcVal == null) {
                String keptWx = fileFeatureString("wxSrc");
                if (MorningReceiver.WX_SRC_CUSTOM
                        .equals(keptWx)
                        || MorningReceiver
                                .WX_SRC_OPENMETEO
                                .equals(keptWx)) {
                    wxSrcVal = keptWx;
                }
            }
            if (wxSrcVal == null) {
                wxSrcVal =
                        MorningReceiver.WX_SRC_BUILTIN;
            }
            sb.append(PREFIX_FEATURE).append("wxSrc")
                    .append('=')
                    .append(wxSrcVal)
                    .append('\n');
            // v504 (2.4.2): 按应用规则一并备份（r.<包名>=never|edge）。
            SharedPreferences rPrefs = appCtx.getSharedPreferences(
                    AppRules.PREFS, Context.MODE_PRIVATE);
            for (Map.Entry<String, ?> e : rPrefs.getAll().entrySet()) {
                if (e.getKey() == null || e.getValue() == null) {
                    continue;
                }
                sb.append(PREFIX_RULE).append(e.getKey()).append('=')
                        .append(e.getValue().toString()).append('\n');
            }
            // v508: 场景例外一并备份（x.<包名>=break|follow）。
            SharedPreferences xPrefs = appCtx.getSharedPreferences(
                    SceneExceptions.PREFS, Context.MODE_PRIVATE);
            for (Map.Entry<String, ?> e : xPrefs.getAll().entrySet()) {
                if (e.getKey() == null || e.getValue() == null) {
                    continue;
                }
                sb.append(PREFIX_SCENE_EXC).append(e.getKey())
                        .append('=')
                        .append(e.getValue().toString()).append('\n');
            }
            // v511: 线上游戏名单一并备份（g.<包名>=1）。
            SharedPreferences gPrefs = appCtx.getSharedPreferences(
                    GamePackages.PREFS, Context.MODE_PRIVATE);
            for (Map.Entry<String, ?> e : gPrefs.getAll().entrySet()) {
                if (e.getKey() == null || e.getValue() == null) {
                    continue;
                }
                sb.append(PREFIX_GAME).append(e.getKey())
                        .append('=')
                        .append(e.getValue().toString()).append('\n');
            }
            // v525: 临时静默一并备份（t.until=<ms>、t.minutes=60、
            // t.linkDnd=true…，见 TempSilence）。
            SharedPreferences tPrefs = appCtx.getSharedPreferences(
                    TempSilence.PREFS, Context.MODE_PRIVATE);
            for (Map.Entry<String, ?> e : tPrefs.getAll().entrySet()) {
                if (e.getKey() == null || e.getValue() == null) {
                    continue;
                }
                sb.append(PREFIX_TEMPSILENCE).append(e.getKey())
                        .append('=')
                        .append(e.getValue().toString()).append('\n');
            }
            // v535: 按应用提示音规则一并备份。prefs 键是
            // "soundrule_<包名>"，落盘剥掉前缀写成 s.<包名>=<值>
            // （同 r./x. 的口径：前缀后面就是包名）。
            SharedPreferences sPrefs = appCtx.getSharedPreferences(
                    SoundRules.PREFS, Context.MODE_PRIVATE);
            for (Map.Entry<String, ?> e : sPrefs.getAll().entrySet()) {
                if (e.getKey() == null || e.getValue() == null) {
                    continue;
                }
                if (!e.getKey().startsWith(
                        SoundRules.KEY_PREFIX)) {
                    continue;
                }
                String pkg = e.getKey().substring(
                        SoundRules.KEY_PREFIX.length());
                if (pkg.isEmpty()) {
                    continue;
                }
                sb.append(PREFIX_SOUND).append(pkg).append('=')
                        .append(e.getValue().toString()).append('\n');
            }
            return sb.toString();
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** v840: 改 temp+rename 原子落盘（全盘审计高
     * -10）——此前直接截断写：写一半进程被杀 = 半
     * 截镜像，读者会读到「一半新一半旧」的设置。
     * 先写同目录临时文件（名字带线程 id，多方并发
     * 写不互踩），写完 rename 覆盖目标，rename 是
     * 原子操作，读者只会看到完整的旧版或新版。
     * rename 失败（个别文件系统）才回退直接写。 */
    private static boolean writeFile(File file, String content) {
        File tmp = null;
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            tmp = new File(parent, file.getName()
                    + ".tmp-" + Thread.currentThread().getId());
            if (!writeFileDirect(tmp, content)) {
                return false;
            }
            if (tmp.renameTo(file)) {
                return file.exists() && file.length() > 0;
            }
        } catch (Throwable ignored) {
        } finally {
            if (tmp != null && tmp.exists()) {
                try {
                    tmp.delete();
                } catch (Throwable ignored) {
                }
            }
        }
        return writeFileDirect(file, content);
    }

    private static boolean writeFileDirect(File file, String content) {
        FileWriter w = null;
        try {
            w = new FileWriter(file, false);
            w.write(content);
            w.close();
            w = null;
            return file.exists() && file.length() > 0;
        } catch (Throwable ignored) {
            // 写不上拉倒，不影响主流程，prefs 本身还在。
            return false;
        } finally {
            if (w != null) {
                try {
                    w.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /** v475: 用 su 把备份写到 /sdcard/flymebobo/（用户 2026-11-23
     * “没有文件”——普通 FileWriter 写不进去，Android 11+ 分区存储
     * 拦住了 App 直接写 /sdcard/ 下的自定义目录；用户是 root 机，
     * App 里已有 su（重启 SystemUI 按钮就走 su）。先把内容写到
     * App 缓存里的临时文件，再 su 拷过去并改成 644（SystemUI 和
     * 文件管理器都能读）。 */
    /** v715: 改回 boolean——命令是 && 串起来的，退出码 0 就是
     * mkdir+cp+chmod 全成了；saveAll 要拿这个结果打日志。 */
    /** v1204: 公共目录稳健写（普通写 + su 兜底，
     * 与镜像同口径）——词表/规则等小账文件统一走
     * 这里，不再裸 FileOutputStream 写 /sdcard/
     * flymebobo（分区存储拦、静默失败，本地打标
     * 词表一直 0 条的病根）。 */
    public static boolean writeTextRobust(Context ctx,
            File dest, String content) {
        if (writeFile(dest, content)) {
            return true;
        }
        return ctx != null
                && writeFileViaSu(ctx, dest, content);
    }

    private static boolean writeFileViaSu(Context appCtx, File dest,
            String content) {
        try {
            File tmp = new File(appCtx.getCacheDir(),
                    "flymebobo_" + dest.getName() + ".tmp");
            if (!writeFile(tmp, content)) {
                return false;
            }
            String destPath = dest.getAbsolutePath();
            String tmpPath = tmp.getAbsolutePath();
            // v840: su 路同样原子化 + 等待超时（高-10/
            // 高-12）——先 cp 到目标旁的 .tmp、改好权
            // 限再 mv 覆盖，读者不会读到半截镜像；
            // waitFor 此前无超时，su 授权弹窗没人理
            // 时调用线程（常在主线程）无限等，现对齐
            // readTextRobust 的 10 秒口径，超时杀进程
            // 按失败处理。
            String cmd = "mkdir -p /sdcard/flymebobo && cp "
                    + tmpPath + " " + destPath
                    + ".tmp && chmod 644 " + destPath
                    + ".tmp && mv " + destPath + ".tmp "
                    + destPath;
            Process p = Runtime.getRuntime().exec(
                    new String[]{"su", "-c", cmd});
            boolean done = p.waitFor(10, TimeUnit.SECONDS);
            if (!done) {
                try {
                    p.destroy();
                } catch (Throwable ignored) {
                }
                try {
                    tmp.delete();
                } catch (Throwable ignored) {
                }
                return false;
            }
            int rc = p.exitValue();
            try {
                tmp.delete();
            } catch (Throwable ignored) {
            }
            return rc == 0;
        } catch (Throwable ignored) {
            // su 也写不上就拉倒，prefs 本身还在。
            return false;
        }
    }

    /** v716: readTextRobust 的结果分类（供调用方打日志区分
     * “文件根本不在”和“在但读不出来”）。 */
    public static final int TEXT_READ_OK = 0;
    public static final int TEXT_READ_MISSING = 1;
    public static final int TEXT_READ_FAIL = 2;

    private static volatile int lastTextStatus = TEXT_READ_MISSING;

    /** v716: 最近一次 readTextRobust 的结果分类。 */
    public static int lastTextReadStatus() {
        return lastTextStatus;
    }

    /** v716: 稳健读整个文本文件（UTF-8）。先普通读；被分区
     * 存储拦住/读失败时，再走 App 已有的 su 通道
     * `su -c cat`（和 writeFileViaSu 同一条路，10 秒超时）。
     * 两条路都拿不到才返回 null，并把分类记在
     * lastTextReadStatus（OK / MISSING / FAIL）。
     *
     * 背景（用户 2026-11-29 “昨日回顾没出来”）：流水文件
     * journal-*.txt 由 SystemUI 进程写在 /sdcard/flymebobo/
     * （普通写没问题，文件 43KB、284 行都在），但早报在
     * App 进程用普通 FileInputStream 读同一路径，被分区
     * 存储拦截，异常又被 catch 吞掉——回顾静默消失，
     * 日志里一行都没有。读文件统一走这里，不再裸读。 */
    public static String readTextRobust(String path) {
        // 第一条路：普通读。
        boolean plainMissing = false;
        try {
            FileInputStream in = new FileInputStream(path);
            try {
                ByteArrayOutputStream bos =
                        new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    bos.write(buf, 0, n);
                }
                lastTextStatus = TEXT_READ_OK;
                return new String(bos.toByteArray(), "UTF-8");
            } finally {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        } catch (java.io.FileNotFoundException e) {
            plainMissing = true;
        } catch (Throwable ignored) {
            // 权限被拦等：落到 su 路。
        }
        // 第二条路：su -c cat（root 机上 App 已有 su 通道）。
        try {
            Process p = Runtime.getRuntime().exec(
                    new String[]{"su", "-c", "cat " + path});
            final ByteArrayOutputStream bos =
                    new ByteArrayOutputStream();
            final InputStream stdout = p.getInputStream();
            Thread drainer = new Thread(() -> {
                try {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = stdout.read(buf)) > 0) {
                        bos.write(buf, 0, n);
                    }
                } catch (Throwable ignored) {
                }
            });
            drainer.setDaemon(true);
            drainer.start();
            // stderr 不排空可能堵住子进程，一并吞掉。
            final InputStream stderr = p.getErrorStream();
            Thread errDrainer = new Thread(() -> {
                try {
                    byte[] buf = new byte[4096];
                    while (stderr.read(buf) > 0) {
                        // 丢弃。
                    }
                } catch (Throwable ignored) {
                }
            });
            errDrainer.setDaemon(true);
            errDrainer.start();
            boolean done = p.waitFor(10, TimeUnit.SECONDS);
            if (!done) {
                try {
                    p.destroy();
                } catch (Throwable ignored) {
                }
                lastTextStatus = plainMissing
                        ? TEXT_READ_MISSING : TEXT_READ_FAIL;
                return null;
            }
            try {
                drainer.join(2000);
            } catch (Throwable ignored) {
            }
            if (p.exitValue() == 0) {
                lastTextStatus = TEXT_READ_OK;
                return new String(bos.toByteArray(), "UTF-8");
            }
            lastTextStatus = plainMissing
                    ? TEXT_READ_MISSING : TEXT_READ_FAIL;
            return null;
        } catch (Throwable ignored) {
            lastTextStatus = plainMissing
                    ? TEXT_READ_MISSING : TEXT_READ_FAIL;
            return null;
        }
    }

    /** v715: 最近一次 readAll 实际命中的路径（哪个位置都没读到
     * 为 null）。供 FeatureFlags 载入时打日志——用户反馈“重启
     * 后变经典”时，能直接看出 SystemUI 读的是哪份镜像、还是
     * 压根没读到文件（走 prefs 旧快照）。 */
    private static volatile String lastReadPath = null;

    /** v715: 最近一次 readAll 命中的路径，没命中返回 null。 */
    public static String lastReadPath() {
        return lastReadPath;
    }

    /** 读本地文件，返回全部 `key=value`（App 和 SystemUI 都能调）。
     * 按顺序试三个位置，第一个有内容的胜出。 */
    public static Map<String, String> readAll() {
        for (String path : readPaths()) {
            Map<String, String> map = readOne(path);
            if (!map.isEmpty()) {
                lastReadPath = path;
                return map;
            }
        }
        lastReadPath = null;
        return new HashMap<>();
    }

    /** v715: 开机自愈（App 进程调用：MainActivity.onCreate 和
     * MorningReceiver 的 BOOT_COMPLETED 各一处）。用户反馈
     * “重启手机后设置没跟上”——SystemUI 在开机时先于镜像文件
     * 就绪就把设置载完了，读到默认值/旧快照，之后也没人再推
     * 它。这里用当前 prefs 真值重写一份镜像即可。（轻气泡是
     * 唯一模式、FeatureFlags 恒真，不再需要旧的模式重广播。） */
    public static void bootHeal(Context ctx) {
        if (ctx == null) {
            return;
        }
        try {
            saveAll(ctx);
            FileLog.i("SettingsStore bootHeal saved");
        } catch (Throwable ignored) {
            // 自愈失败不影响主流程。
        }
    }

    private static Map<String, String> readOne(String path) {
        Map<String, String> map = new HashMap<>();
        try {
            File file = new File(path);
            if (!file.exists()) {
                return map;
            }
            BufferedReader r = new BufferedReader(new FileReader(file));
            try {
                String line;
                while ((line = r.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty() || line.startsWith("#")) {
                        continue;
                    }
                    int eq = line.indexOf('=');
                    if (eq <= 0) {
                        continue;
                    }
                    String k = line.substring(0, eq).trim();
                    String v = line.substring(eq + 1).trim();
                    if (!k.isEmpty()) {
                        map.put(k, v);
                    }
                }
            } finally {
                r.close();
            }
        } catch (Throwable ignored) {
            // 读不到就当没有文件，走 prefs。
        }
        return map;
    }

    /** v923: f.* 声明为字符串类型的键（原 v543/v920 白
     * 名单的 11 键）。v923 起它只是「声明类型表」的一部
     * 分——仅当键在 prefs 里尚不存在、无现值类型可依时
     * 才查它；键已有值时一律按现值类型恢复。 */
    private static boolean isDeclaredStringFeatureKey(
            String key) {
        return "recallTtlMin".equals(key)
                || "lightDotPos".equals(key)
                || "lightDotY".equals(key)
                || "lightDotYLand".equals(key)
                || "lightPillY".equals(key)
                || "pillShow".equals(key)
                || "aiSummaryShow".equals(key)
                || "agentSwapMode".equals(key)
                || "robotBrainMode".equals(key)
                || "badgeStyle".equals(key)
                || "lightSlimLen".equals(key)
                || "lightBreathPeriodMs".equals(key)
                || "lightDotColor".equals(key)
                || "voiceHeadphoneAddr".equals(key)
                || "voiceHeadphoneName".equals(key)
                // v1091: 播报出口手动选择（""=自动 /
                // headphone / speaker 三态字符串）。
                || "voiceOutletManual".equals(key)
                // v1034: 标签类型开关被关集（逗号串）。
                || "aiTagsDisabled".equals(key)
                // v1035: 标签位置两档（body/tail）。
                || "aiTagPos".equals(key)
                // v1039: 标签样式三档（sat/light/outline）。
                || "aiTagStyle".equals(key)
                || "lightPanelStyle".equals(key);
    }

    /** v923: f.* 单键类型感知恢复。规则：
     * ① 键在 prefs 已有值 → 按现值类型解析镜像字符串
     * 写回（String 原样、Integer/Long/Float 解析、Boolean
     * 按 true 字面；Set 等无法从字符串重建的类型跳过保
     * 现状；数字解析失败跳过不写）。
     * ② 键不在 prefs → 查声明类型表：字符串 11 键按
     * String、infoLeadMin 按 int（f.* 镜像范围内已知的
     * 唯一 int 键；musicLed_taps 在调用方已跳过），其余
     * 未知键维持旧口径按 Boolean。
     * 注意 ① 的推论：已被毒化的键（如 infoLeadMin 被旧
     * 版写成 Boolean）现值类型就是 Boolean，这里会照
     * Boolean 写回同值、不放大伤害；治愈靠读侧自愈
     * （MainActivity.infoLeadMinPref 读到异型即 remove），
     * remove 后下次恢复走 ② 的 int 表写回正型。
     * 返回 true = 实际写了值。 */
    private static boolean restoreFeatureTyped(
            Map<String, ?> current,
            SharedPreferences.Editor ed, String key, String v) {
        Object existing = current.get(key);
        if (existing instanceof String) {
            ed.putString(key, v);
            return true;
        }
        if (existing instanceof Integer) {
            try {
                ed.putInt(key, Integer.parseInt(v.trim()));
                return true;
            } catch (NumberFormatException ignored) {
                return false;
            }
        }
        if (existing instanceof Long) {
            try {
                ed.putLong(key, Long.parseLong(v.trim()));
                return true;
            } catch (NumberFormatException ignored) {
                return false;
            }
        }
        if (existing instanceof Float) {
            try {
                ed.putFloat(key, Float.parseFloat(v.trim()));
                return true;
            } catch (NumberFormatException ignored) {
                return false;
            }
        }
        if (existing instanceof Boolean) {
            ed.putBoolean(key, "true".equalsIgnoreCase(v));
            return true;
        }
        if (existing != null) {
            // Set<String> 等无法从镜像字符串重建，保现状。
            return false;
        }
        if (isDeclaredStringFeatureKey(key)) {
            ed.putString(key, v);
            return true;
        }
        if ("infoLeadMin".equals(key)) {
            try {
                ed.putInt(key, Integer.parseInt(v.trim()));
                return true;
            } catch (NumberFormatException ignored) {
                return false;
            }
        }
        ed.putBoolean(key, "true".equalsIgnoreCase(v));
        return true;
    }

    /** 把本地文件的内容恢复进两份 prefs（App 打开时调用）。
     * 文件没有就不做事；文件里有的键才写，没的键不动。
     * 返回 true = 恢复了至少一个值（调用方据此给 SystemUI 发
     * 一次重载广播，让恢复的值立刻生效——v471 用户定：
     * “改成打开自动加载一次”。文件写了但重启后不生效，就是
     * 因为 SystemUI 在 App 打开之前已经按旧 prefs 载完了，
     * App 只恢复了 prefs 没推给 SystemUI；打开 App 时推一次
     * 重载，SystemUI 重新读一遍，开关和功能就对上了）。 */
    public static boolean restoreToPrefs(Context appCtx) {
        if (appCtx == null) {
            return false;
        }
        try {
            Map<String, String> map = readAll();
            if (map.isEmpty()) {
                return false;
            }
            SharedPreferences fPrefs = appCtx.getSharedPreferences(
                    "flymebobo_features", Context.MODE_PRIVATE);
            SharedPreferences.Editor fEd = fPrefs.edit();
            // v923: 恢复前的 prefs 现值快照——f.* 分型恢复
            // 按现值类型决定写回类型（见 restoreFeatureTyped）。
            Map<String, ?> fCurrent = fPrefs.getAll();
            SharedPreferences.Editor rEd = appCtx.getSharedPreferences(
                    AppRules.PREFS, Context.MODE_PRIVATE).edit();
            SharedPreferences.Editor xEd = appCtx.getSharedPreferences(
                    SceneExceptions.PREFS, Context.MODE_PRIVATE).edit();
            SharedPreferences.Editor gEd = appCtx.getSharedPreferences(
                    GamePackages.PREFS, Context.MODE_PRIVATE).edit();
            SharedPreferences.Editor tEd = appCtx.getSharedPreferences(
                    TempSilence.PREFS, Context.MODE_PRIVATE).edit();
            SharedPreferences.Editor sEd = appCtx.getSharedPreferences(
                    SoundRules.PREFS, Context.MODE_PRIVATE).edit();
            boolean fChanged = false;
            boolean rChanged = false;
            boolean xChanged = false;
            boolean gChanged = false;
            boolean tChanged = false;
            boolean sChanged = false;
            for (Map.Entry<String, String> e : map.entrySet()) {
                String k = e.getKey();
                String v = e.getValue();
                if (k.startsWith(PREFIX_FEATURE)) {
                    String key = k.substring(PREFIX_FEATURE.length());
                    // v482: musicLed_taps 是 int 计数器，不是布尔开关。
                    // 旧备份文件里可能已经有 f.musicLed_taps=10，
                    // 不能把它当布尔恢复（会把 int 写成布尔，下次
                    // getInt 就 ClassCastException 闪退）。直接跳过。
                    if ("musicLed_taps".equals(key)) {
                        continue;
                    }
                    // v923: 类型感知恢复（取代 v543/v920 的白
                    // 名单制——白名单每加一个非布尔键必漏一
                    // 次：v482 musicLed_taps、v543 recallTtlMin、
                    // v920 badgeStyle、v923 infoLeadMin，四次
                    // 同族毒值必崩）。分型规则见
                    // restoreFeatureTyped。
                    if (restoreFeatureTyped(fCurrent, fEd,
                            key, v)) {
                        fChanged = true;
                    }
                } else if (k.startsWith(PREFIX_RULE)) {
                    // v504 (2.4.2): 按应用规则是字符串，必须按
                    // 字符串恢复，不能混进 f.* 的布尔恢复里
                    // （v482 musicLed_taps 同款坑）。
                    String key = k.substring(PREFIX_RULE.length());
                    if (!key.isEmpty()
                            && AppRules.parse(v) != AppRules.DEFAULT) {
                        rEd.putString(key, v);
                        rChanged = true;
                    }
                } else if (k.startsWith(PREFIX_SCENE_EXC)) {
                    // v508: 场景例外也是字符串；break / follow
                    // 都是有效存值（follow 是用户对默认突破应用
                    // 的明确改判，不能丢）。
                    String key = k.substring(
                            PREFIX_SCENE_EXC.length());
                    if (!key.isEmpty()
                            && SceneExceptions.parse(v) >= 0) {
                        xEd.putString(key, v);
                        xChanged = true;
                    }
                } else if (k.startsWith(PREFIX_GAME)) {
                    // v511: 线上游戏名单，值恒为 "1"。
                    String key = k.substring(
                            PREFIX_GAME.length());
                    if (!key.isEmpty()) {
                        gEd.putString(key, "1");
                        gChanged = true;
                    }
                } else if (k.startsWith(PREFIX_TEMPSILENCE)) {
                    // v525: 临时静默——混合类型（until 是 long、
                    // minutes/dndFilter 是 int、其余是 boolean），
                    // 必须按 key 分型恢复，不能混进 f.* 的布尔
                    // 恢复里（v482 同款坑）。
                    String key = k.substring(
                            PREFIX_TEMPSILENCE.length());
                    try {
                        if (TempSilence.KEY_UNTIL.equals(key)) {
                            tEd.putLong(key, Long.parseLong(v));
                            tChanged = true;
                        } else if (TempSilence.KEY_MINUTES
                                .equals(key)
                                || TempSilence.KEY_DND_FILTER
                                        .equals(key)) {
                            tEd.putInt(key, Integer.parseInt(v));
                            tChanged = true;
                        } else if (TempSilence.KEY_LINK_DND
                                .equals(key)
                                || TempSilence.KEY_CALL_BREAK
                                        .equals(key)
                                || TempSilence.KEY_DND_BY_US
                                        .equals(key)) {
                            tEd.putBoolean(key,
                                    "true".equalsIgnoreCase(v));
                            tChanged = true;
                        }
                    } catch (NumberFormatException ignored) {
                        // 坏行跳过。
                    }
                } else if (k.startsWith(PREFIX_SOUND)) {
                    // v535: 按应用提示音规则是字符串（v538:
                    // follow / none / mute（旧）或音效 id），
                    // 按字符串恢复进专用 prefs，键补回
                    // "soundrule_" 前缀；值不合法就跳过。
                    String pkg = k.substring(
                            PREFIX_SOUND.length());
                    String sv = SoundRules.parseValue(v);
                    if (!pkg.isEmpty() && sv != null) {
                        sEd.putString(
                                SoundRules.KEY_PREFIX + pkg, sv);
                        sChanged = true;
                    }
                }
            }
            if (fChanged) {
                fEd.commit();
            }
            if (rChanged) {
                rEd.commit();
            }
            if (xChanged) {
                xEd.commit();
            }
            if (gChanged) {
                gEd.commit();
            }
            if (tChanged) {
                tEd.commit();
            }
            if (sChanged) {
                sEd.commit();
            }
            return fChanged || rChanged || xChanged
                    || gChanged || tChanged || sChanged;
        } catch (Throwable ignored) {
            // 恢复失败不影响主流程。
            return false;
        }
    }

    /** 从文件里取一个功能开关（SystemUI 的 load() 用）。
     * 文件里没有返回 null（调用方再读 prefs）。 */
    public static Boolean fileFeature(String key) {
        try {
            String v = readAll().get(PREFIX_FEATURE + key);
            if (v == null) {
                return null;
            }
            return "true".equalsIgnoreCase(v);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** v545: 从文件里取一个功能字符串的原始值（SystemUI 的
     * load() 用）——回看时长这类字符串开关跟布尔开关同路：
     * 文件里没有返回 null（调用方再读 prefs）。 */
    public static String fileFeatureString(String key) {
        try {
            return readAll().get(PREFIX_FEATURE + key);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
