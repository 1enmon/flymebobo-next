package com.chenan.flymebobo;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * v728: 识屏取字探针（跑在 com.meizu.voiceassistant
 * 进程里）。回答一个问题：借 Aicy 的 OCR 取字
 * 通不通。只取字 + 回传 + 日志。v733 起 SystemUI
 * 侧收到全文后直喂 AI 识别（NS 的 OCR 专线），
 * 本类职责不变，仍只管取字这一段。
 *
 * 链路：SystemUI 截屏存 PNG 到共享目录 → 广播
 * ACTION_OCR_REQUEST（带 src=tile/aibar 与图片
 * 路径）→ 本类接单：
 *   方案 B（v729 起默认主路）：ScreenOcrRelay
 *   广播中继——触发 AIBarEntryService 截屏 OCR，
 *   它自己回传结果（v728 真机已实证可用）。
 *   方案 A（机会主义）：进程内直调
 *   com.flyme.agentos.vision.PlatformOcrEngine
 *   .recognizeTextFromBitmap(Bitmap, Language,
 *   Continuation)（jadx 实证：无参构造、结果
 *   OcrResult 的 text 字段），Proxy 续体接结果
 *   （与 AicyBorrow 同套路）。只有先探到截屏
 *   文件可读、非空、够新鲜才试 A——本进程读
 *   /sdcard 共享目录常被分区存储拦（v728 实证
 *   no-shot），不可读直接走 B，不再等 A 失败。
 * A 挂死（8 秒无回音）不连 B、直接回空，免得
 * 两条路拖过 SystemUI 的等待窗口。
 *
 * 结果统一经 ACTION_OCR_TEXT 回 SystemUI
 * （extras: app/text/src），每步都经
 * ACTION_AICY_LOG 落日志。
 */
public class OcrDirectProbe {

    private final Application app;
    private final ClassLoader cl;
    private final ScreenOcrRelay relay;
    private final AtomicBoolean busy = new AtomicBoolean();
    private volatile boolean installed;

    public OcrDirectProbe(Application app, ClassLoader cl) {
        this.app = app;
        this.cl = cl;
        this.relay = new ScreenOcrRelay(app);
    }

    private void log(String msg) {
        try {
            Intent it = new Intent(AicyBorrow.ACTION_AICY_LOG);
            it.putExtra("msg", "OcrDirect " + msg);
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
        // 方案 B 的结果接收先装好（不注册请求接收，
        // 请求统一由本类接单分发）。
        try {
            relay.installResultOnly();
        } catch (Throwable t) {
            log("relay result listener fail " + t);
        }
        register(new BroadcastReceiver() {
            @Override
            public void onReceive(Context context,
                    Intent intent) {
                if (intent == null
                        || !ScreenOcrRelay.ACTION_OCR_REQUEST
                                .equals(intent.getAction())) {
                    return;
                }
                final String src = intent.getStringExtra("src");
                final String shot =
                        intent.getStringExtra("shot");
                if (!busy.compareAndSet(false, true)) {
                    log("request dropped (busy) src=" + src);
                    return;
                }
                log("request src=" + src + " shot=" + shot);
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            handle(src, shot);
                        } finally {
                            busy.set(false);
                        }
                    }
                }, "ocr-direct").start();
            }
        }, new IntentFilter(ScreenOcrRelay.ACTION_OCR_REQUEST));
        log("installed");
    }

    private void handle(String src, String shot) {
        long t0 = System.currentTimeMillis();
        // ---- v729：先探截屏文件 ----
        // 本进程读 /sdcard 共享目录常被分区存储
        // 拦（v728 实证 shot 传进来也读不到）。
        // 探的结果先落日志；可读、非空、够新鲜
        // 才有机会走 A，不可读直接走 B 主路，
        // 不再先等 A 失败一轮。
        boolean readable = false;
        boolean fresh = false;
        long flen = -1;
        if (shot != null && !shot.isEmpty()) {
            try {
                File f = new File(shot);
                flen = f.length();
                readable = f.exists() && f.canRead()
                        && flen > 0;
                fresh = readable
                        && System.currentTimeMillis()
                                - f.lastModified() <= 30000;
            } catch (Throwable ignored) {
            }
        }
        log("shot probe readable=" + readable
                + " len=" + flen + " fresh=" + fresh
                + " src=" + src);
        // ---- 方案 A（机会主义）：直调引擎 ----
        if (readable && fresh) {
            Bitmap bmp = null;
            try {
                bmp = BitmapFactory.decodeFile(shot);
            } catch (Throwable ignored) {
            }
            if (bmp != null) {
                try {
                    String text = callEngine(bmp);
                    long ms = System.currentTimeMillis()
                            - t0;
                    log("A ok len=" + text.length()
                            + " ms=" + ms);
                    forward(src, "", text);
                    return;
                } catch (HangException h) {
                    log("A hang (no fallback): "
                            + h.getMessage());
                    forward(src, "", "");
                    return;
                } catch (Throwable t) {
                    log("A fail (" + t + ") -> B relay");
                } finally {
                    try {
                        bmp.recycle();
                    } catch (Throwable ignored) {
                    }
                }
            } else {
                log("A skip decode-null -> B relay");
            }
        } else {
            log("A skip shot-probe -> B relay");
        }
        // ---- 方案 B（默认主路）：广播中继 ----
        log("B relay primary src=" + src);
        try {
            relay.armAndTrigger();
        } catch (Throwable t) {
            log("B trigger fail " + t);
            forward(src, "", "");
        }
    }

    private static class HangException extends Exception {
        HangException(String msg) {
            super(msg);
        }
    }

    /** 直调 PlatformOcrEngine.recognizeTextFromBitmap。
     * 快速失败抛普通异常（调用方转 B），挂死抛
     * HangException（调用方直接回空）。 */
    private String callEngine(Bitmap bmp) throws Exception {
        Class<?> engineCls = Class.forName(
                "com.flyme.agentos.vision.PlatformOcrEngine",
                false, cl);
        Object engine = engineCls.getDeclaredConstructor()
                .newInstance();
        Class<?> langCls = Class.forName(
                "com.flyme.agentos.vision"
                        + ".PlatformOcrEngine$Language",
                false, cl);
        Object lang = enumValue(langCls, "CHINESE");
        if (lang == null) {
            lang = enumValue(langCls, "LATIN");
        }
        if (lang == null) {
            throw new IllegalStateException("no Language");
        }
        Method m = null;
        for (Method cand : engineCls.getDeclaredMethods()) {
            if (!"recognizeTextFromBitmap"
                    .equals(cand.getName())) {
                continue;
            }
            Class<?>[] pt = cand.getParameterTypes();
            if (pt.length == 3
                    && pt[0] == Bitmap.class
                    && pt[1] == langCls) {
                m = cand;
                break;
            }
        }
        if (m == null) {
            throw new NoSuchMethodException(
                    "recognizeTextFromBitmap");
        }
        m.setAccessible(true);
        final CountDownLatch done = new CountDownLatch(1);
        final Object[] result = new Object[1];
        final String[] error = new String[1];
        Object cont = makeContinuation(done, result, error);
        Object ret = m.invoke(engine, bmp, lang, cont);
        Object suspended = coroutineSuspended();
        if (ret != null && ret != suspended) {
            // 没挂起、同步出结果。
            return extractText(ret);
        }
        if (!done.await(8, TimeUnit.SECONDS)) {
            throw new HangException("resume timeout 8s");
        }
        if (error[0] != null) {
            throw new IllegalStateException(error[0]);
        }
        return extractText(result[0]);
    }

    private Object enumValue(Class<?> enumCls, String name) {
        try {
            for (Object e : enumCls.getEnumConstants()) {
                if (((Enum<?>) e).name().equals(name)) {
                    return e;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** OcrResult(text=a, blocks=b, confidence=c)：
     * 先按 jadx 实证读字段 a，再退 toString 解析。 */
    private String extractText(Object result) {
        if (result == null) {
            return "";
        }
        if (result instanceof String) {
            return (String) result;
        }
        try {
            Field fa = result.getClass()
                    .getDeclaredField("a");
            fa.setAccessible(true);
            Object v = fa.get(result);
            if (v instanceof String) {
                return (String) v;
            }
        } catch (Throwable ignored) {
        }
        try {
            String s = String.valueOf(result);
            String head = "OcrResult(text=";
            int i = s.indexOf(head);
            if (i >= 0) {
                int j = s.indexOf(", blocks=", i);
                if (j > i) {
                    return s.substring(i + head.length(), j);
                }
            }
            return "";
        } catch (Throwable t) {
            return "";
        }
    }

    private Object makeContinuation(final CountDownLatch done,
            final Object[] result, final String[] error)
            throws Exception {
        Class<?> contClass = Class.forName(
                "kotlin.coroutines.Continuation", false, cl);
        Class<?> emptyClass = Class.forName(
                "kotlin.coroutines.EmptyCoroutineContext",
                false, cl);
        final Object emptyContext =
                emptyClass.getField("INSTANCE").get(null);
        InvocationHandler handler = new InvocationHandler() {
            @Override
            public Object invoke(Object proxy, Method method,
                    Object[] args) {
                String name = method.getName();
                if ("getContext".equals(name)) {
                    return emptyContext;
                }
                if ("resumeWith".equals(name)) {
                    Object r = args == null || args.length == 0
                            ? null : args[0];
                    if (r != null && r.getClass().getName()
                            .equals("kotlin.Result$Failure")) {
                        try {
                            Field fe = r.getClass()
                                    .getDeclaredField(
                                            "exception");
                            fe.setAccessible(true);
                            error[0] = String.valueOf(fe.get(r));
                        } catch (Throwable t) {
                            error[0] = "failure-dump-err";
                        }
                    } else {
                        result[0] = r;
                    }
                    done.countDown();
                    return null;
                }
                return null;
            }
        };
        return Proxy.newProxyInstance(cl,
                new Class<?>[]{contClass}, handler);
    }

    private Object coroutineSuspended() {
        try {
            Class<?> kt = Class.forName(
                    "kotlin.coroutines.intrinsics.IntrinsicsKt",
                    false, cl);
            Method m = kt.getMethod("getCOROUTINE_SUSPENDED");
            return m.invoke(null);
        } catch (Throwable t) {
            return null;
        }
    }

    private void forward(String src, String appName,
            String text) {
        try {
            Intent it = new Intent(
                    ScreenOcrRelay.ACTION_OCR_TEXT);
            it.putExtra("app", appName == null ? "" : appName);
            it.putExtra("text", text == null ? "" : text);
            it.putExtra("src", src == null ? "" : src);
            app.sendBroadcast(it);
            log("forwarded len="
                    + (text == null ? -1 : text.length())
                    + " src=" + src);
        } catch (Throwable t) {
            log("forward fail " + t);
        }
    }
}
