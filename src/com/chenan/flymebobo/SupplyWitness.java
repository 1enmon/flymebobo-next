package com.chenan.flymebobo;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;

/**
 * v960: 两个供血检测灯的被动见证簿。
 *
 * 事实源全是现成管线：Aicy 主进程的 AgentSwap 与
 * taskagent 进程的 PredictBrain 本来就经 SwapLog
 * （ACTION_AICY_LOG 广播）把装配/配置应用日志行
 * 中继回 NS；NS 在中继处（ensureAgentSwapPusher
 * 的接收器）顺手把关键行摘出来，落成这份小状态
 * 文件（本类 noteLine）；App 进程（MainActivity）
 * 读文件给两盏供血灯上色（read + swapGreen /
 * brainGreen）。全程只读对端现成回执，不真发模
 * 型请求、不烧任何额度。
 *
 * 见证有效期 VALID_MS = 10 分钟：见证在每次配置
 * 整包推送时刷新（拨开关、改设置、灯检测自己发
 * SWAPREQ  nudging NS 重推都会带来新见证，活着
 * 的对端在灯检测的 4.5 秒重估窗口内必然回新见
 * 证）；对端进程一旦死掉就不再有新见证，10 分
 * 钟后自动按未报活处理——短到不长期误绿、长到
 * 不会把上次推送较久的健康进程误红（且每次灯
 * 检测都会主动重推刷新，不靠旧见证撑场）。
 *
 * 文件放应用 files 目录（NS 与 App 同包同路径，
 * 直读文件绕开跨进程 SharedPreferences 缓存不
 * 刷新的老坑，v931 教训）。
 */
public final class SupplyWitness {
    static final long VALID_MS = 10L * 60L * 1000L;
    private static final String FILE_NAME =
            "supply_witness.txt";

    // Aicy 侧：最近一次配置已应用见证（ack 行每次
    // 推送都回；via=push/mirror 行只在变化/首读时
    // 回，同等对待）+ 当时应用的开关结论。
    long swapCfgAt;
    boolean swapCfgEnabled;
    boolean swapCfgBrain;
    // Aicy 侧：最近一次 ack 行携带的钩子装配结论
    // （fork hook + clean hook 都装好才算 ok）。
    long swapAckAt;
    boolean swapAckHooks;
    // Aicy 侧：最近一次装配成功见证（安装期日志）。
    long swapInstallAt;
    // taskagent 侧：最近一次 BRAIN_CFG 已应用见证
    // 与当时开关结论（PredictBrain 的 cfg applied
    // 行，每次推送都回）。
    long brainCfgAt;
    boolean brainCfgOn;
    // v975: taskagent 侧钩子装配见证（PredictBrain
    // 的 install / receiver registered 行，进程每
    // 起一次必回）——「任务机器人换供血」的作用
    // 域活信号：钩子在（作用域已勾）才会有这行，
    // 设置页据此提示没勾作用域的用户（见
    // brainAlive）。
    long brainAliveAt;

    private SupplyWitness() {
    }

    /** Agent 换供血灯的绿判：配置见证新鲜且应用的
     *  是「开」，并且装配在（ack 带的 hooks=ok 新鲜，
     *  或安装期装配见证新鲜，二者居其一）。 */
    boolean swapGreen(long now) {
        if (!swapCfgEnabled
                || now - swapCfgAt > VALID_MS) {
            return false;
        }
        return (swapAckHooks
                && now - swapAckAt <= VALID_MS)
                || now - swapInstallAt <= VALID_MS;
    }

    /** 机器人换供血灯的绿判：两半都报活——Aicy 半
     *  （配置见证新鲜且 brainSwap 已应用为开；BRAIN
     *  _ASK 接收器在同进程安装期已注册，配置管线活
     *  即决策层在）+ taskagent 半（BRAIN_CFG 见证
     *  新鲜且应用为开）。 */
    boolean brainGreen(long now) {
        if (!swapCfgBrain
                || now - swapCfgAt > VALID_MS) {
            return false;
        }
        return brainCfgOn
                && now - brainCfgAt <= VALID_MS;
    }

    /** v975: taskagent 侧钩子活信号判：装配见证
     *  （install/receiver 行）或配置应用见证任一
     *  新鲜，即认为钩子活着（作用域已勾且进程跑
     *  过）。设置页「任务机器人换供血」行的作用
     *  域提示只认这个判据，不新鲜才提示。 */
    boolean brainAlive(long now) {
        return (brainAliveAt > 0
                && now - brainAliveAt <= VALID_MS)
                || (brainCfgAt > 0
                        && now - brainCfgAt <= VALID_MS);
    }

    // ------------------------------------------------
    // NS 侧：日志行摘录（ensureAgentSwapPusher 的
    // ACTION_AICY_LOG 接收器逐行喂进来）。
    // ------------------------------------------------

    private static SupplyWitness nsState;

    static synchronized void noteLine(Context ctx,
            String msg) {
        if (ctx == null || msg == null) {
            return;
        }
        try {
            if (nsState == null) {
                nsState = readFile(ctx);
            }
            long now = System.currentTimeMillis();
            boolean dirty = false;
            if (msg.startsWith("SWAP2 config ack ")) {
                nsState.swapCfgAt = now;
                nsState.swapAckAt = now;
                nsState.swapCfgEnabled =
                        msg.contains("enabled=true");
                nsState.swapCfgBrain =
                        msg.contains("brainSwap=true");
                nsState.swapAckHooks =
                        msg.contains("hooks=ok");
                dirty = true;
            } else if (msg.startsWith(
                    "SWAP2 config via=push ")
                    || msg.startsWith(
                            "SWAP2 config via=mirror ")) {
                nsState.swapCfgAt = now;
                nsState.swapCfgEnabled =
                        msg.contains("enabled=true");
                nsState.swapCfgBrain =
                        msg.contains("brainSwap=true");
                dirty = true;
            } else if (msg.contains(
                    "SWAP2 INSTALL chatStream fork"
                            + " hook: OK")
                    || msg.startsWith(
                            "SWAP2 resolve: layout OK")) {
                nsState.swapInstallAt = now;
                dirty = true;
            } else if (msg.startsWith(
                    "PREDICT-BRAIN install (taskagent")
                    || msg.startsWith(
                            "PREDICT-BRAIN receiver"
                                    + " registered")) {
                // v975: 钩子装配活信号（作用域提
                // 示用）。install 行进程每起必回，
                // receiver 行在上下文就绪时回。
                nsState.brainAliveAt = now;
                dirty = true;
            } else if (msg.startsWith(
                    "PREDICT-BRAIN cfg applied:"
                            + " swap=ON")) {
                nsState.brainCfgAt = now;
                nsState.brainCfgOn = true;
                dirty = true;
            } else if (msg.startsWith(
                    "PREDICT-BRAIN cfg applied:"
                            + " swap=OFF")) {
                nsState.brainCfgAt = now;
                nsState.brainCfgOn = false;
                dirty = true;
            }
            if (dirty) {
                writeFile(ctx, nsState);
            }
        } catch (Throwable ignored) {
            // 见证摘录失败绝不影响日志中继本体。
        }
    }

    // ------------------------------------------------
    // App 侧：读见证文件（每次现读，不缓存）。
    // ------------------------------------------------

    static SupplyWitness read(Context ctx) {
        try {
            return readFile(ctx);
        } catch (Throwable t) {
            return new SupplyWitness();
        }
    }

    private static SupplyWitness readFile(Context ctx) {
        SupplyWitness w = new SupplyWitness();
        File f = new File(ctx.getFilesDir(), FILE_NAME);
        if (!f.isFile()) {
            return w;
        }
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader(f));
            String line;
            while ((line = r.readLine()) != null) {
                int eq = line.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String k = line.substring(0, eq).trim();
                String v = line.substring(eq + 1).trim();
                try {
                    if ("swapCfgAt".equals(k)) {
                        w.swapCfgAt = Long.parseLong(v);
                    } else if ("swapCfgEnabled".equals(k)) {
                        w.swapCfgEnabled = "1".equals(v);
                    } else if ("swapCfgBrain".equals(k)) {
                        w.swapCfgBrain = "1".equals(v);
                    } else if ("swapAckAt".equals(k)) {
                        w.swapAckAt = Long.parseLong(v);
                    } else if ("swapAckHooks".equals(k)) {
                        w.swapAckHooks = "1".equals(v);
                    } else if ("swapInstallAt".equals(k)) {
                        w.swapInstallAt = Long.parseLong(v);
                    } else if ("brainCfgAt".equals(k)) {
                        w.brainCfgAt = Long.parseLong(v);
                    } else if ("brainCfgOn".equals(k)) {
                        w.brainCfgOn = "1".equals(v);
                    } else if ("brainAliveAt".equals(k)) {
                        w.brainAliveAt =
                                Long.parseLong(v);
                    }
                } catch (NumberFormatException ignored) {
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
        return w;
    }

    private static void writeFile(Context ctx,
            SupplyWitness w) {
        File dir = ctx.getFilesDir();
        File tmp = new File(dir, FILE_NAME + ".tmp");
        File dst = new File(dir, FILE_NAME);
        FileWriter fw = null;
        try {
            fw = new FileWriter(tmp);
            fw.write("swapCfgAt=" + w.swapCfgAt + "\n");
            fw.write("swapCfgEnabled="
                    + (w.swapCfgEnabled ? 1 : 0) + "\n");
            fw.write("swapCfgBrain="
                    + (w.swapCfgBrain ? 1 : 0) + "\n");
            fw.write("swapAckAt=" + w.swapAckAt + "\n");
            fw.write("swapAckHooks="
                    + (w.swapAckHooks ? 1 : 0) + "\n");
            fw.write("swapInstallAt=" + w.swapInstallAt
                    + "\n");
            fw.write("brainCfgAt=" + w.brainCfgAt + "\n");
            fw.write("brainCfgOn="
                    + (w.brainCfgOn ? 1 : 0) + "\n");
            fw.write("brainAliveAt=" + w.brainAliveAt
                    + "\n");
            fw.flush();
            fw.close();
            fw = null;
            // 同目录改名覆盖，读端不会读到半截文件。
            if (!tmp.renameTo(dst)) {
                // 极少数文件系统改名失败时直写兜底。
                FileWriter dw = null;
                try {
                    dw = new FileWriter(dst);
                    dw.write("swapCfgAt=" + w.swapCfgAt
                            + "\n");
                    dw.write("swapCfgEnabled="
                            + (w.swapCfgEnabled ? 1 : 0)
                            + "\n");
                    dw.write("swapCfgBrain="
                            + (w.swapCfgBrain ? 1 : 0)
                            + "\n");
                    dw.write("swapAckAt=" + w.swapAckAt
                            + "\n");
                    dw.write("swapAckHooks="
                            + (w.swapAckHooks ? 1 : 0)
                            + "\n");
                    dw.write("swapInstallAt="
                            + w.swapInstallAt + "\n");
                    dw.write("brainCfgAt=" + w.brainCfgAt
                            + "\n");
                    dw.write("brainCfgOn="
                            + (w.brainCfgOn ? 1 : 0)
                            + "\n");
                    dw.write("brainAliveAt="
                            + w.brainAliveAt + "\n");
                } finally {
                    if (dw != null) {
                        dw.close();
                    }
                }
            }
        } catch (Throwable ignored) {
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
