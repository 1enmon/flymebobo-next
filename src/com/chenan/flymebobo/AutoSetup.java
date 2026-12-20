package com.chenan.flymebobo;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.concurrent.TimeUnit;

/**
 * v975: 更新后自动收尾——把以前要用户手动做的
 * 三步（重启手机、打开一次超级Aicy、检查作用
 * 域）尽量自动化，目标是用户更新后什么都不用
 * 做。本类只做前两件（第三件的作用域检测提示
 * 在 MainActivity + SupplyWitness，代勾不了、
 * 只能提示）：
 *
 * 触发点只有一个：NotificationService 的
 * onListenerConnected（开机后监听被绑定、更新
 * 装包后监听被重绑都会走到，比 BOOT_COMPLETED
 * 更贴近「新代码已在跑」这个时刻）。每次触发
 * 先比对落盘标记里的版本号：
 *
 * - 版本没变：本进程只补发一次配置整包推送
 *   （开机口径——进程本就是新起的，不需要重
 *   启宿主；推送走现成的 SWAPREQ → NS 推送器
 *   → pushAgentSwapConfig，与设置页展开大类时
 *   maybeRefreshSupplyLamps 的 nudging 同路，
 *    ack 回来自动刷新 SupplyWitness 见证）。
 * - 版本变了：先把新版本号写进标记（防进程中
 *   途被杀后重入循环），再在后台线程里依次：
 *   ① 先推一次配置（老宿主还在跑老代码，配置
 *   协议兼容，先把设置同步过去）；② 逐个杀掉
 *   Aicy / 任务机器人 / sceneengine 三个宿主
 *   进程（su 按 pid 杀，不用 force-stop——不
 *   进 stopped 态，系统或下一次调用拉起时自
 *   然加载新代码）；③ 等宿主回来再补推一次
 *   （刚起的宿主装配时本来也会发 SWAPREQ 索
 *   取，这次是双保险）；④ 最后照 MainActivity
 *   .restartSystemUI 的 v354 先例重启 SystemUI
 *   （pkill，失败退 killall），让住在 SystemUI
 *   里的面板代码也换新。
 *
 * 全部步骤 fail-open：任何一步失败只打日志
 * （前缀 AutoSetup），不影响其他步与主功能；
 * 日常（版本没变、非首次连接）零打扰。
 */
public final class AutoSetup {
    private static final String FILE_NAME =
            "autosetup_state.txt";
    private static final String PKG_AICY =
            "com.meizu.voiceassistant";
    private static final String PKG_TASKAGENT =
            "com.flyme.ai.taskagent";
    private static final String PKG_SCENEENGINE =
            "com.flyme.sceneengine";

    private static volatile boolean sequenceRunning;
    private static volatile boolean bootPushDone;

    private AutoSetup() {
    }

    /** NS onListenerConnected 每次调用；内部按
     *  标记/静态守卫决定是否真的有事做。 */
    static void check(Context ctx) {
        if (ctx == null) {
            return;
        }
        final Context app =
                ctx.getApplicationContext() != null
                        ? ctx.getApplicationContext()
                        : ctx;
        int vc = currentVersionCode(app);
        if (vc <= 0) {
            FileLog.i("AutoSetup check skip:"
                    + " version unknown");
            return;
        }
        // v1146: 权限自批（首次启动与每次开机
        // 后各跑一次，本进程守卫；与下方版本变
        // 化/开机补推两条路径无关、都覆盖）。
        autoGrantAsync(app);
        int marker = readMarkerVersion(app);
        if (marker == vc) {
            // 同版本：开机口径，本进程只补推一次。
            if (!bootPushDone) {
                bootPushDone = true;
                if (requestSwapPush(app)) {
                    FileLog.i("AutoSetup boot push"
                            + " vc=" + vc);
                } else {
                    FileLog.i("AutoSetup boot push"
                            + " fail vc=" + vc);
                }
            }
            return;
        }
        // 版本变化：先写标记防循环，再跑序列。
        writeMarker(app, vc);
        FileLog.i("AutoSetup version change "
                + marker + " -> " + vc);
        // v1347: 毒 ID 缓存一次性清账（升版第一次跑；
        // MediaPlay 里 flag 守卫，重复调是 no-op；
        // 管线入口也调一次，双保险）。
        MediaPlay.purgeMediaIdsOnce(app);
        if (sequenceRunning) {
            FileLog.i("AutoSetup sequence already"
                    + " running, skip");
            return;
        }
        sequenceRunning = true;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    runSequence(app, vc);
                } catch (Throwable t) {
                    FileLog.i("AutoSetup sequence"
                            + " fail " + t);
                } finally {
                    sequenceRunning = false;
                }
            }
        }, "flymebobo-autosetup").start();
    }

    private static volatile boolean permGrantDone;

    /** v1146（wei 定）：运行时权限特权侧静默
     *  自批——NS 每次连上（首次启动/每次开机
     *  后）由 root 通道（runSu + pm grant）把
     *  本 App 已声明的危险级运行时权限一次批
     *  齐，不弹系统授权框。自批清单不写死：运
     *  行时从 PackageInfo.requestedPermissions
     *  派生、只取 protectionLevel 为 dangerous
     *  的——manifest 声明什么批什么，没声明的
     *  不批、非运行时类（签名/应用商店类）自
     *  动跳过。每次自批后复核并打一行回执
     *  （Perm autogrant granted=<n> missing=
     *  <…>）。su 不可用/批不动时只记 missing
     *  并回落原有向用户申请的老路（各页面的
     *  requestPermissions 路径原样保留），功
     *  能不许静默死掉。 */
    private static void autoGrantAsync(
            final Context app) {
        if (permGrantDone) {
            return;
        }
        permGrantDone = true;
        new Thread(new Runnable() {
            @Override
            public void run() {
                autoGrant(app);
            }
        }, "flymebobo-permgrant").start();
    }

    private static void autoGrant(Context app) {
        final String pkg = "com.chenan.flymebobo";
        try {
            android.content.pm.PackageManager pm =
                    app.getPackageManager();
            android.content.pm.PackageInfo pi =
                    pm.getPackageInfo(pkg,
                            android.content.pm
                                    .PackageManager
                                    .GET_PERMISSIONS);
            java.util.List<String> dangerous =
                    new java.util.ArrayList<>();
            if (pi.requestedPermissions != null) {
                for (String perm
                        : pi.requestedPermissions) {
                    try {
                        android.content.pm
                                .PermissionInfo inf =
                                pm.getPermissionInfo(
                                        perm, 0);
                        if ((inf.protectionLevel
                                & android.content.pm
                                        .PermissionInfo
                                        .PROTECTION_MASK_BASE)
                                == android.content.pm
                                        .PermissionInfo
                                        .PROTECTION_DANGEROUS) {
                            dangerous.add(perm);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
            StringBuilder cmd = new StringBuilder();
            for (String perm : dangerous) {
                if (pm.checkPermission(perm, pkg)
                        != android.content.pm
                                .PackageManager
                                .PERMISSION_GRANTED) {
                    cmd.append("pm grant --user 0 ")
                            .append(pkg).append(' ')
                            .append(perm).append("; ");
                }
            }
            boolean suOk = true;
            if (cmd.length() > 0) {
                suOk = runSu(cmd.toString()) != null;
            }
            int granted = 0;
            StringBuilder missing =
                    new StringBuilder();
            for (String perm : dangerous) {
                if (pm.checkPermission(perm, pkg)
                        == android.content.pm
                                .PackageManager
                                .PERMISSION_GRANTED) {
                    granted++;
                } else {
                    if (missing.length() > 0) {
                        missing.append(',');
                    }
                    missing.append(perm.replace(
                            "android.permission.",
                            ""));
                }
            }
            FileLog.i("Perm autogrant granted="
                    + granted + " missing="
                    + (missing.length() == 0
                            ? "-" : missing.toString())
                    + (suOk ? "" : " (su-unavailable,"
                            + " fallback=user-request)"));
        } catch (Throwable t) {
            FileLog.i("Perm autogrant fail " + t
                    + " (fallback=user-request)");
        }
    }

    private static void runSequence(Context app,
            int vc) {
        FileLog.i("AutoSetup sequence start vc="
                + vc);
        // ② 先推一次：老宿主先把现行配置吃下。
        FileLog.i("AutoSetup pre-restart push -> "
                + requestSwapPush(app));
        sleep(1500);
        // ① 逐个重启宿主（SystemUI 留到最后）。
        restartHost(PKG_AICY);
        sleep(1000);
        restartHost(PKG_TASKAGENT);
        sleep(1000);
        restartHost(PKG_SCENEENGINE);
        sleep(5000);
        // ② 补推一次：新起的宿主装配时会自己发
        // SWAPREQ，这次推送给已就位的那批。
        FileLog.i("AutoSetup post-restart push -> "
                + requestSwapPush(app));
        sleep(3000);
        // ① 最后一步：SystemUI（v354 先例同法）。
        restartSystemUi();
        FileLog.i("AutoSetup sequence done vc="
                + vc);
    }

    /** 按 pid 杀宿主进程（不 force-stop：不进
     *  stopped 态，下次被拉起即加载新代码）。
     *  进程没在跑也是正常结论（下次启动就是新
     *  代码），照样打日志。 */
    private static void restartHost(String pkg) {
        try {
            String cmd = "pids=$(pidof " + pkg
                    + "); if [ -n \"$pids\" ]; then"
                    + " kill -9 $pids;"
                    + " echo killed:$pids;"
                    + " else echo not-running; fi";
            String out = runSu(cmd);
            FileLog.i("AutoSetup restart " + pkg
                    + " -> "
                    + (out == null ? "su-fail" : out));
        } catch (Throwable t) {
            FileLog.i("AutoSetup restart " + pkg
                    + " fail " + t);
        }
    }

    /** 照 MainActivity.restartSystemUI 的 v354
     *  先例：pkill -f，失败退 killall；SystemUI
     *  被杀后由系统自动拉起、重新注入模块。 */
    private static void restartSystemUi() {
        try {
            int rc = runSuExit(
                    "pkill -f com.android.systemui");
            if (rc != 0) {
                int rc2 = runSuExit(
                        "killall com.android.systemui");
                FileLog.i("AutoSetup restart"
                        + " systemui pkill rc=" + rc
                        + " killall rc=" + rc2);
            } else {
                FileLog.i("AutoSetup restart"
                        + " systemui pkill rc=0");
            }
        } catch (Throwable t) {
            FileLog.i("AutoSetup restart systemui"
                    + " fail " + t);
        }
    }

    /** 发一次 SWAPREQ 给自家 NS 推送器（与设置
     *  页 maybeRefreshSupplyLamps 的 nudging 完
     *  全同路），推送器随即整包推送 + 对端 ack
     *  刷新见证。 */
    private static boolean requestSwapPush(
            Context app) {
        try {
            Intent req = new Intent(
                    AicyBorrow.ACTION_AICY_SWAPREQ);
            req.setPackage(app.getPackageName());
            app.sendBroadcast(req);
            return true;
        } catch (Throwable t) {
            FileLog.i("AutoSetup swap push fail "
                    + t);
            return false;
        }
    }

    // ------------------------------------------------
    // su 小帮手（口径对齐 SettingsStore 的 su 路：
    // 10 秒超时，超时杀进程按失败处理）。
    // ------------------------------------------------

    /** 跑命令取合并输出（截断到一行日志友好）。 */
    private static String runSu(String cmd) {
        Process p = null;
        try {
            p = Runtime.getRuntime().exec(
                    new String[]{"su", "-c", cmd});
            java.io.ByteArrayOutputStream bos =
                    new java.io.ByteArrayOutputStream();
            java.io.InputStream in =
                    p.getInputStream();
            byte[] buf = new byte[512];
            // 先读干输出再等退出，避免管道塞满。
            Thread reader = new Thread(
                    new Runnable() {
                        @Override
                        public void run() {
                            try {
                                int n;
                                while ((n = in.read(
                                        buf)) > 0) {
                                    synchronized (bos) {
                                        bos.write(buf,
                                                0, n);
                                    }
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            reader.setDaemon(true);
            reader.start();
            boolean done = p.waitFor(10,
                    TimeUnit.SECONDS);
            if (!done) {
                try {
                    p.destroy();
                } catch (Throwable ignored) {
                }
                return null;
            }
            reader.join(1000);
            String s;
            synchronized (bos) {
                s = bos.toString("UTF-8").trim()
                        .replace('\n', ' ');
            }
            return s.isEmpty() ? "(no output)" : s;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 跑命令只取退出码（输出任其丢弃前先读干，
     *  避免 pkill 这类无输出命令之外的堵塞）。 */
    private static int runSuExit(String cmd) {
        Process p = null;
        try {
            p = Runtime.getRuntime().exec(
                    new String[]{"su", "-c", cmd});
            final java.io.InputStream in =
                    p.getInputStream();
            Thread drain = new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        byte[] buf = new byte[512];
                        while (in.read(buf) > 0) {
                            // 丢弃，只为读干管道。
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
            drain.setDaemon(true);
            drain.start();
            boolean done = p.waitFor(10,
                    TimeUnit.SECONDS);
            if (!done) {
                try {
                    p.destroy();
                } catch (Throwable ignored) {
                }
                return -1;
            }
            return p.exitValue();
        } catch (Throwable t) {
            return -1;
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
        }
    }

    // ------------------------------------------------
    // 版本标记（files 目录小文件，tmp+改名覆盖，
    // 与 SupplyWitness 同法，读端不会读到半截）。
    // ------------------------------------------------

    private static int currentVersionCode(
            Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager()
                    .getPackageInfo(
                            ctx.getPackageName(), 0);
            return pi == null ? -1 : pi.versionCode;
        } catch (Throwable t) {
            return -1;
        }
    }

    private static int readMarkerVersion(
            Context ctx) {
        File f = new File(ctx.getFilesDir(),
                FILE_NAME);
        if (!f.isFile()) {
            return 0;
        }
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader(f));
            String line;
            while ((line = r.readLine()) != null) {
                if (line.startsWith("version=")) {
                    try {
                        return Integer.parseInt(
                                line.substring(8)
                                        .trim());
                    } catch (NumberFormatException e) {
                        return 0;
                    }
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (r != null) {
                try {
                    r.close();
                } catch (Throwable ignored) {
                }
            }
        }
        return 0;
    }

    private static void writeMarker(Context ctx,
            int vc) {
        File dir = ctx.getFilesDir();
        File tmp = new File(dir, FILE_NAME + ".tmp");
        File dst = new File(dir, FILE_NAME);
        FileWriter fw = null;
        try {
            fw = new FileWriter(tmp);
            fw.write("version=" + vc + "\n");
            fw.write("at="
                    + System.currentTimeMillis()
                    + "\n");
            fw.flush();
            fw.close();
            fw = null;
            if (!tmp.renameTo(dst)) {
                FileWriter dw = null;
                try {
                    dw = new FileWriter(dst);
                    dw.write("version=" + vc + "\n");
                    dw.write("at="
                            + System.currentTimeMillis()
                            + "\n");
                } finally {
                    if (dw != null) {
                        dw.close();
                    }
                }
            }
        } catch (Throwable t) {
            FileLog.i("AutoSetup marker write fail "
                    + t);
        } finally {
            if (fw != null) {
                try {
                    fw.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }
}
