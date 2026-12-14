package com.chenan.flymebobo;

import java.io.File;
import java.io.FileOutputStream;

/**
 * v1193: 场景状态跨进程账——游戏/影视模式（沉浸
 * 场景压制）当前结论的落盘镜像，供 VoiceAnnoun-
 * cer 的场景门（sceneGatePass）在任意进程现读。
 *
 * 为什么要落盘：守卫（ImmersiveSceneGuard）跑在
 * SystemUI 进程，结论只活在它的实例字段里；播报
 * 漏斗（VoiceAnnouncer）被多个进程加载（SystemUI
 * 的到达播报、App 进程的心语/早报/到家提醒），
 * 静态字段够不着守卫。口径与本项目其他跨进程小
 * 账一致（TestFlagsFile / GreetCacheFile 同族）：
 * 写点唯一、读侧带 (lastModified, length) 缓存、
 * 任何异常整体回落「不在场景」（放行）——守播报
 * 链 fail-open 老规矩，绝不因读不到状态把播报
 * 拖崩。
 *
 * 写点只有两处，都在 BubbleWindow（SystemUI）：
 * ① 守卫翻转回调 onSceneChanged —— 每次进/出场
 * 写一行现值；② 守卫启动时写一次「不在场景」，
 * 清掉上一进程生命周期残留（防 SystemUI 重启后
 * 读到上一场的 1）。文件格式三行：压制中 0/1、
 * 种类（game/video/-）、翻转时刻 epoch 毫秒
 * （仅供对账，判定只看第一行）。
 */
public final class SceneStateFile {

    private static final File FILE = new File(
            "/sdcard/flymebobo/scene_state.txt");

    private static long cacheMtime = -1L;
    private static long cacheLen = -1L;
    private static boolean cacheVal = false;

    private SceneStateFile() {
    }

    /** 写侧（SystemUI / BubbleWindow）：翻转点与
     * 守卫启动点调用。写失败安静跳过——状态账只
     * 是播报门的眼，丢一次写不丢功能（下一次翻转
     * 会再写）。 */
    public static void write(boolean suppressed, int kind) {
        try {
            File parent = FILE.getParentFile();
            if (parent != null) {
                parent.mkdirs();
            }
            String body = (suppressed ? "1" : "0") + "\n"
                    + (kind == ImmersiveSceneGuard.KIND_GAME
                            ? "game"
                            : kind == ImmersiveSceneGuard.KIND_VIDEO
                                    ? "video" : "-")
                    + "\n" + System.currentTimeMillis() + "\n";
            FileOutputStream fos = new FileOutputStream(FILE);
            try {
                fos.write(body.getBytes("UTF-8"));
            } finally {
                fos.close();
            }
        } catch (Throwable ignored) {
        }
    }

    /** 读侧（任意进程 / VoiceAnnouncer）：当前是否
     * 处于场景压制中。文件不存在、解析失败、任何
     * 异常一律 false（不在场景 = 放行）。 */
    public static synchronized boolean sceneSuppressed() {
        try {
            if (!FILE.exists()) {
                return false;
            }
            long mt = FILE.lastModified();
            long len = FILE.length();
            if (mt == cacheMtime && len == cacheLen) {
                return cacheVal;
            }
            byte[] buf = new byte[(int) Math.min(len, 256)];
            java.io.FileInputStream fis =
                    new java.io.FileInputStream(FILE);
            int n;
            try {
                n = fis.read(buf);
            } finally {
                fis.close();
            }
            boolean v = false;
            if (n > 0) {
                String s = new String(buf, 0, n, "UTF-8");
                int nl = s.indexOf('\n');
                String first = (nl >= 0
                        ? s.substring(0, nl) : s).trim();
                v = "1".equals(first);
            }
            cacheMtime = mt;
            cacheLen = len;
            cacheVal = v;
            return v;
        } catch (Throwable t) {
            return false;
        }
    }
}
