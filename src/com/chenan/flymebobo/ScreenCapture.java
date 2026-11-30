package com.chenan.flymebobo;

import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.IBinder;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;

/**
 * v728: SystemUI 进程内截屏（识屏探针喂图用）。
 * 本类只在 SystemUI 进程跑（特权进程，反射隐藏
 * API 可用）。两条路依次试：
 * 1) ScreenCapture.captureDisplay（A14 的
 *    android.window.ScreenCapture，或旧位置
 *    android.view.SurfaceControl 的同名 API）；
 * 2) SurfaceControl.screenshot(Rect,...) 老接口。
 * 哪条通了记进 lastPath，失败原因记进 lastError，
 * 调用方打日志定位。
 */
public class ScreenCapture {

    public static volatile String lastPath = "";
    public static volatile String lastError = "";

    public static Bitmap capture() {
        Bitmap b = captureModern();
        if (b != null) {
            return b;
        }
        b = captureLegacy();
        if (b != null) {
            return b;
        }
        return null;
    }

    private static Bitmap captureModern() {
        String[] holders = {
                "android.window.ScreenCapture",
                "android.view.SurfaceControl"};
        for (String holderName : holders) {
            try {
                Class<?> sc = Class.forName(holderName);
                Class<?> argsCls = Class.forName(
                        holderName + "$DisplayCaptureArgs");
                Class<?> builderCls = Class.forName(
                        holderName + "$DisplayCaptureArgs$Builder");
                Class<?> surfaceControl = Class.forName(
                        "android.view.SurfaceControl");
                Method tokenM = surfaceControl.getMethod(
                        "getInternalDisplayToken");
                IBinder token = (IBinder) tokenM.invoke(null);
                if (token == null) {
                    lastError = holderName + ": token null";
                    continue;
                }
                Object builder = builderCls
                        .getConstructor(IBinder.class)
                        .newInstance(token);
                // 关掉安全内容保护没有公开姿势，保持默认；
                // 只请求像素格式转换到可读 buffer。
                try {
                    Method sp = builderCls.getMethod(
                            "setPixelFormat", int.class);
                    sp.invoke(builder, 1); // RGBA_8888
                } catch (Throwable ignored) {
                }
                Object args = builderCls.getMethod("build")
                        .invoke(builder);
                Method cap = sc.getMethod("captureDisplay",
                        argsCls);
                Object buffer = cap.invoke(null, args);
                if (buffer == null) {
                    lastError = holderName + ": buffer null";
                    continue;
                }
                Method ghb = buffer.getClass().getMethod(
                        "getHardwareBuffer");
                Object hb = ghb.invoke(buffer);
                if (hb == null) {
                    lastError = holderName + ": hwbuffer null";
                    closeQuietly(buffer);
                    continue;
                }
                Bitmap wrapped = Bitmap.wrapHardwareBuffer(
                        (android.hardware.HardwareBuffer) hb,
                        null);
                Bitmap copy = null;
                if (wrapped != null) {
                    copy = wrapped.copy(
                            Bitmap.Config.ARGB_8888, false);
                    wrapped.recycle();
                }
                try {
                    ((android.hardware.HardwareBuffer) hb)
                            .close();
                } catch (Throwable ignored) {
                }
                closeQuietly(buffer);
                if (copy != null) {
                    lastPath = holderName + ".captureDisplay";
                    lastError = "";
                    return copy;
                }
                lastError = holderName + ": wrap/copy null";
            } catch (Throwable t) {
                lastError = holderName + ": " + t;
            }
        }
        return null;
    }

    private static void closeQuietly(Object buffer) {
        try {
            Method c = buffer.getClass().getMethod("close");
            c.invoke(buffer);
        } catch (Throwable ignored) {
        }
    }

    private static Bitmap captureLegacy() {
        try {
            Class<?> sc = Class.forName(
                    "android.view.SurfaceControl");
            Method m = sc.getMethod("screenshot",
                    Rect.class, int.class, int.class,
                    int.class);
            Bitmap b = (Bitmap) m.invoke(null,
                    new Rect(), 0, 0, 0);
            if (b != null) {
                lastPath = "SurfaceControl.screenshot";
                lastError = "";
                return b;
            }
            lastError = "legacy screenshot null";
        } catch (Throwable t) {
            lastError = "legacy: " + t;
        }
        return null;
    }

    /** 存 PNG 到共享目录，Aicy 进程按路径来取。 */
    public static File savePng(Bitmap b, File file) {
        FileOutputStream fos = null;
        try {
            File dir = file.getParentFile();
            if (dir != null && !dir.exists()) {
                dir.mkdirs();
            }
            fos = new FileOutputStream(file);
            if (!b.compress(Bitmap.CompressFormat.PNG, 100,
                    fos)) {
                lastError = "png compress false";
                return null;
            }
            fos.flush();
            return file;
        } catch (Throwable t) {
            lastError = "save: " + t;
            return null;
        } finally {
            if (fos != null) {
                try {
                    fos.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }
}
