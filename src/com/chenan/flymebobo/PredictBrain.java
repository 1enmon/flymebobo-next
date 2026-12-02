package com.chenan.flymebobo;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * v956: 任务机器人换供血——taskagent 进程侧（自探
 * 针 PredictRec 的 v0.57 状态移植；探针 v0.58–
 * v0.62 的换手 TypeFix / 提速短路 predict / 活等
 * 待 / 诚实回执一律不搬，wei 已定不再全盘接手执
 * 行器）。
 *
 * 换脑 seam 与探针同款：钩住执行器把 predict 数据
 * 体解析成动作对象的那一口 Gson.n(String, D0.K)，
 * 两段式——
 *   段一（解析前，beginPredictParse）：截下当前步
 *   的截图与指令上下文，换供血开着时经 BRAIN_ASK
 *   广播问 Aicy 主进程的决策层（RobotBrain）要一个
 *   动作；执行器自己的解析随后用原装 body 照常进
 *   行（不替换 body——探针 v0.53 实锤参数替换到不
 *   了执行器真正消费的那份解析）。
 *   段二（解析后，finishPredictParse）：把解析出
 *   的 D0.K 对象按 Gson 序列化名逐字段原地改写成
 *   我们的动作，并回读 action_type 校验
 *   （VERIFY-OK / VERIFY-FAIL）。任何一环失败
 *   （没截到图、决策层没回、超时 80s、改写落空）
 *   都 fail-open 原样放行原装 predict——换供血只
 *   能锦上添花，杀不死任务。
 *
 * 截步来源与探针同款：okhttp3.z.create 的字节体
 * （截图上行 upload/gui 的原字节，JPEG/PNG 魔数
 * 门）/ D0.J 首参 Bitmap 方法（兜底图源）/
 * okhttp3.z.create(String) 带 image_path（predict
 * 请求，开步）/ JSONObject(String) 带 cus_time +
 * action_type（predict 回包信封）。
 *
 * 步图落盘走 BrainStoreProvider（本进程写不了
 * sdcard）：content://com.chenan.flymebobo.brain/
 * stepNN.png，Aicy 决策层按 /sdcard/flymebobo
 * -brain/stepNN.png 直读。
 *
 * 录像（stepNN.json 逐步记录）：可选、默认关
 * （镜像键 robotBrainRec / BRAIN_CFG 的 rec
 * 位）——关时不落任何记录文件；步图仅在换供血
 * 开或录像开时才写（决策层要读图、录像要存图）。
 *
 * 配置：BRAIN_CFG 广播（NS 整包推送时同发本进
 * 程一份：enabled/mode/rec，易失、进程重启即失，
 * NS 在服务连接与设置变更时都会重推）+ 镜像文
 * 件兜底（装机时读 robotBrainSwap/robotBrainMode
 * 两键，广播未达前闸门不认错）。
 *
 * 日志走 SwapLog 同路（ACTION_AICY_LOG 广播回
 * NS 落 FileLog + module.log 一份），前缀
 * PREDICT-BRAIN / PREDICT-SWAP。
 */
public class PredictBrain {

    public static final String AUTHORITY =
            BrainStoreProvider.AUTHORITY;
    public static final String DIR_PATH =
            "/sdcard/" + BrainStoreProvider.DIR_NAME;
    private static final String PKG_AICY =
            "com.meizu.voiceassistant";
    private static final long BRAIN_TIMEOUT_SEC = 80;

    private final XposedModule module;
    private final Application app;
    private final ClassLoader cl;

    static volatile boolean swapEnabled;
    static volatile String brainMode = "free";
    static volatile boolean recEnabled;
    private static volatile Context hostCtx;
    private static volatile boolean receiverRegistered;
    private static volatile boolean byteStringFailLogged;

    // ---- step state (guarded by STEP_LOCK) ----
    private static final Object STEP_LOCK = new Object();
    private static int stepNo;
    private static String taskSession;
    private static String lastImagePath;
    private static byte[] pendingImage;
    private static String pendingImageSource;
    private static boolean stepOpen;
    private static byte[] stepImage;
    private static String stepImageSource;
    private static String stepRequest;
    private static String stepEnvelope;
    private static String stepAltResponse;
    private static String stepSession;
    private static String stepInstruction;
    private static String stepTaskTitle;
    private static String stepAppName;
    private static String stepPkgName;
    private static CountDownLatch stepImageLatch;
    private static volatile boolean stepImageSaved;

    // ---- pending brain ask (single slot: steps are serial) ----
    private static final Object BRAIN_LOCK = new Object();
    private static CountDownLatch brainLatch;
    private static int brainStep = -1;
    private static long brainToken;
    private static String brainResult;
    private static String brainError;

    public PredictBrain(XposedModule module,
            Application app, ClassLoader cl) {
        this.module = module;
        this.app = app;
        this.cl = cl;
    }

    public void install() {
        SwapLog.init(module, app);
        hostCtx = app;
        loadMirrorFallback();
        SwapLog.i("PREDICT-BRAIN install (taskagent"
                + " side): brain swap "
                + (swapEnabled ? "ON" : "OFF")
                + " mode=" + brainMode
                + " rec=" + recEnabled
                + "; step store dir=" + DIR_PATH
                + " via provider " + AUTHORITY);
        hookContext();
        hookBodies();
        hookBitmap();
        hookEnvelope();
        hookParse();
    }

    /** 镜像兜底：广播未达前以镜像文件的两键打底
     *  （与 Aicy 侧 AgentSwapConfig.load 同路）。 */
    private static void loadMirrorFallback() {
        try {
            Boolean en = SettingsStore.fileFeature(
                    "robotBrainSwap");
            if (en != null) {
                swapEnabled = en.booleanValue();
            }
        } catch (Throwable ignored) {
        }
        try {
            String mode = SettingsStore
                    .fileFeatureString("robotBrainMode");
            if (mode != null) {
                brainMode = "paid".equals(mode)
                        ? "paid" : "free";
            }
        } catch (Throwable ignored) {
        }
        try {
            Boolean rec = SettingsStore.fileFeature(
                    "robotBrainRec");
            if (rec != null) {
                recEnabled = rec.booleanValue();
            }
        } catch (Throwable ignored) {
        }
    }

    private Class<?> find(String name, String what) {
        try {
            return Class.forName(name, false, cl);
        } catch (Throwable t) {
            SwapLog.i("PREDICT-BRAIN MISS " + what
                    + " (" + name + ": " + t + ")");
            return null;
        }
    }

    // ------------------------------------------------------------------
    // Hooks (self-contained ports of the probe's
    // ProbeEntry.installPredictRec hook set)
    // ------------------------------------------------------------------

    /** Application.onCreate capture so the BRAIN_CFG
     *  / BRAIN_REPLY receiver gets registered, plus a
     *  lazy attempt in case the Application exists. */
    private void hookContext() {
        try {
            Class<?> appCls = Class.forName(
                    "android.app.Application", false, cl);
            Method target = null;
            for (Method m : appCls.getDeclaredMethods()) {
                if ("onCreate".equals(m.getName())
                        && m.getParameterTypes().length == 0) {
                    target = m;
                    break;
                }
            }
            if (target == null) {
                SwapLog.i("PREDICT-BRAIN MISS context"
                        + " capture (Application.onCreate"
                        + " not found)");
                return;
            }
            module.hook(target).intercept(
                    new XposedInterface.Hooker() {
                @Override
                public Object intercept(
                        XposedInterface.Chain chain)
                        throws Throwable {
                    Object r = chain.proceed();
                    try {
                        Object self = chain.getThisObject();
                        if (self instanceof Context) {
                            ensureRegistered(
                                    (Context) self);
                        }
                    } catch (Throwable ignored) {
                    }
                    return r;
                }
            });
            SwapLog.i("INSTALL predict-brain context"
                    + " capture: OK");
        } catch (Throwable t) {
            SwapLog.i("PREDICT-BRAIN MISS context"
                    + " capture (failed: " + t + ")");
        }
        try {
            Class<?> atCls = Class.forName(
                    "android.app.ActivityThread", false, cl);
            Method curApp = atCls.getDeclaredMethod(
                    "currentApplication");
            curApp.setAccessible(true);
            Object appNow = curApp.invoke(null);
            if (appNow instanceof Context) {
                ensureRegistered((Context) appNow);
            }
        } catch (Throwable ignored) {
        }
    }

    /** RequestBody.create: byte[]/ByteString bodies
     *  -> the screenshot on its way to upload/gui;
     *  String bodies carrying "image_path" -> the
     *  predict request (opens the step). */
    private void hookBodies() {
        Class<?> bodyCls = find("okhttp3.z",
                "predict-brain RequestBody");
        if (bodyCls == null) {
            return;
        }
        int n = 0;
        for (final Method m : bodyCls.getDeclaredMethods()) {
            if (!"create".equals(m.getName())) {
                continue;
            }
            Class<?>[] pt = m.getParameterTypes();
            boolean hasString = false;
            boolean hasBytes = false;
            boolean hasByteString = false;
            for (Class<?> p : pt) {
                if (p == String.class) {
                    hasString = true;
                }
                if (p == byte[].class) {
                    hasBytes = true;
                }
                if (p.getName().equals("okio.ByteString")) {
                    hasByteString = true;
                }
            }
            if (!hasString && !hasBytes && !hasByteString) {
                continue;
            }
            final boolean fStr = hasString;
            final boolean fBytes = hasBytes;
            final boolean fBs = hasByteString;
            try {
                module.hook(m).intercept(
                        new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(
                            XposedInterface.Chain chain)
                            throws Throwable {
                        Object r = chain.proceed();
                        try {
                            Class<?>[] ptt =
                                    m.getParameterTypes();
                            for (int idx = 0;
                                    idx < ptt.length;
                                    idx++) {
                                Object a = chain.getArg(idx);
                                if (fStr
                                        && a instanceof String) {
                                    String s = (String) a;
                                    if (s.contains(
                                            "\"image_path\"")) {
                                        notePredictRequest(s);
                                    }
                                } else if (fBytes
                                        && a instanceof byte[]) {
                                    noteUploadBytes(
                                            (byte[]) a,
                                            "RequestBody.create"
                                                    + " byte[]");
                                } else if (fBs && a != null
                                        && a.getClass()
                                                .getName()
                                                .equals("okio"
                                                        + ".ByteString")) {
                                    noteByteString(a);
                                }
                            }
                        } catch (Throwable t) {
                            SwapLog.i("PREDICT-BRAIN body"
                                    + " capture failed: " + t);
                        }
                        return r;
                    }
                });
                n++;
            } catch (Throwable t) {
                SwapLog.i("PREDICT-BRAIN MISS"
                        + " RequestBody.create " + m
                        + " (hook failed: " + t + ")");
            }
        }
        if (n == 0) {
            SwapLog.i("PREDICT-BRAIN MISS"
                    + " RequestBody.create (no String/"
                    + "byte[]/ByteString overloads)");
        } else {
            SwapLog.i("INSTALL predict-brain"
                    + " RequestBody.create: OK(" + n + ")");
        }
    }

    /** D0.J methods whose first parameter is a Bitmap:
     *  the screenshot one step before its upload —
     *  the fallback image source. Noted BEFORE
     *  proceed, so the upload-body capture (which
     *  fires during the call) still wins. */
    private void hookBitmap() {
        Class<?> jCls = find("D0.J", "predict-brain D0.J");
        if (jCls == null) {
            return;
        }
        int n = 0;
        for (final Method m : jCls.getDeclaredMethods()) {
            Class<?>[] pt = m.getParameterTypes();
            if (pt.length == 0
                    || !"android.graphics.Bitmap".equals(
                            pt[0].getName())) {
                continue;
            }
            try {
                module.hook(m).intercept(
                        new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(
                            XposedInterface.Chain chain)
                            throws Throwable {
                        try {
                            noteBitmap(chain.getArg(0));
                        } catch (Throwable ignored) {
                        }
                        return chain.proceed();
                    }
                });
                n++;
            } catch (Throwable t) {
                SwapLog.i("PREDICT-BRAIN MISS D0.J"
                        + " bitmap method " + m.getName()
                        + " (hook failed: " + t + ")");
            }
        }
        if (n == 0) {
            SwapLog.i("PREDICT-BRAIN MISS D0.J bitmap"
                    + " method (none found)");
        } else {
            SwapLog.i("INSTALL predict-brain D0.J"
                    + " bitmap: OK(" + n + ")");
        }
    }

    /** The predict response envelope reaches a
     *  JSONObject(String) inside D0.J before the Gson
     *  parse; cus_time + action_type identifies it. */
    private void hookEnvelope() {
        Class<?> jsonCls = find("org.json.JSONObject",
                "predict-brain JSONObject");
        if (jsonCls == null) {
            return;
        }
        int n = 0;
        for (Constructor<?> ctor
                : jsonCls.getDeclaredConstructors()) {
            Class<?>[] pt = ctor.getParameterTypes();
            if (pt.length != 1 || pt[0] != String.class) {
                continue;
            }
            try {
                module.hook(ctor).intercept(
                        new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(
                            XposedInterface.Chain chain)
                            throws Throwable {
                        Object r = chain.proceed();
                        try {
                            Object a = chain.getArg(0);
                            if (a instanceof String) {
                                String s = (String) a;
                                if (s.contains("\"cus_time\"")
                                        && s.contains(
                                                "\"action_type\"")) {
                                    notePredictEnvelope(s);
                                }
                            }
                        } catch (Throwable ignored) {
                        }
                        return r;
                    }
                });
                n++;
            } catch (Throwable t) {
                SwapLog.i("PREDICT-BRAIN MISS"
                        + " JSONObject(String) (hook failed:"
                        + " " + t + ")");
            }
        }
        if (n == 0) {
            SwapLog.i("PREDICT-BRAIN MISS"
                    + " JSONObject(String) (ctor not"
                    + " found)");
        } else {
            SwapLog.i("INSTALL predict-brain"
                    + " JSONObject: OK(" + n + ")");
        }
    }

    /** The swap point: Gson.n(String, D0.K) — the
     *  executor turns the predict data body into the
     *  action object here. Two-phase (see class
     *  comment). Other D0.* parse targets are kept as
     *  alternate response records only. */
    private void hookParse() {
        Class<?> gsonCls = find("com.google.gson.Gson",
                "predict-brain Gson");
        if (gsonCls == null) {
            return;
        }
        int n = 0;
        for (Method m : gsonCls.getDeclaredMethods()) {
            Class<?>[] pt = m.getParameterTypes();
            // v963: 方法名 n 是混淆名、会漂移；定位
            // 只靠签名 (String, Class)——Gson 上同签
            // 名只有 fromJson 这一族，拦截体内还有
            // D0. 前缀 + action_type 内容双门，误挂
            // 不会误改。名字不是 n 时留一行自报。
            if (pt.length != 2
                    || pt[0] != String.class
                    || pt[1] != Class.class) {
                continue;
            }
            if (!"n".equals(m.getName())) {
                SwapLog.i("PREDICT-BRAIN parse: hooked"
                        + " (String,Class) method named "
                        + m.getName() + " (not n —"
                        + " signature route)");
            }
            try {
                module.hook(m).intercept(
                        new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(
                            XposedInterface.Chain chain)
                            throws Throwable {
                        Object clsArg = chain.getArg(1);
                        Object bodyArg = chain.getArg(0);
                        if (clsArg instanceof Class
                                && bodyArg instanceof String
                                && ((Class<?>) clsArg)
                                        .getName()
                                        .startsWith("D0.")
                                && ((String) bodyArg)
                                        .contains(
                                                "\"action_type\"")) {
                            String name = ((Class<?>) clsArg)
                                    .getName();
                            if ("D0.K".equals(name)) {
                                try {
                                    beginPredictParse(
                                            (String) bodyArg);
                                } catch (Throwable t) {
                                    SwapLog.i("PREDICT-BRAIN"
                                            + " parse begin"
                                            + " failed: "
                                            + t);
                                }
                                Object parsed =
                                        chain.proceed();
                                try {
                                    finishPredictParse(
                                            parsed);
                                } catch (Throwable t) {
                                    SwapLog.i("PREDICT-BRAIN"
                                            + " parse finish"
                                            + " failed: "
                                            + t);
                                }
                                return parsed;
                            } else {
                                try {
                                    noteAltResponse(
                                            (String) bodyArg);
                                } catch (Throwable ignored) {
                                }
                            }
                        }
                        return chain.proceed();
                    }
                });
                n++;
            } catch (Throwable t) {
                SwapLog.i("PREDICT-BRAIN MISS Gson.n"
                        + " (hook failed: " + t + ")");
            }
        }
        if (n == 0) {
            SwapLog.i("PREDICT-BRAIN MISS Gson.n(String,"
                    + " Class) (method not found)");
        } else {
            SwapLog.i("INSTALL predict-brain Gson.n:"
                    + " OK(" + n + ")");
        }
    }

    // ------------------------------------------------------------------
    // Context + receiver (BRAIN_CFG / BRAIN_REPLY)
    // ------------------------------------------------------------------

    static void ensureRegistered(Context ctx) {
        if (ctx != null) {
            try {
                Context app = ctx.getApplicationContext();
                hostCtx = app != null ? app : ctx;
            } catch (Throwable ignored) {
                hostCtx = ctx;
            }
        }
        if (receiverRegistered) {
            return;
        }
        Context c = hostContext();
        if (c == null) {
            return;
        }
        try {
            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context,
                        Intent intent) {
                    if (intent == null) {
                        return;
                    }
                    String action = intent.getAction();
                    if (AicyBorrow.ACTION_BRAIN_CFG
                            .equals(action)) {
                        swapEnabled = intent
                                .getBooleanExtra(
                                        "enabled", false);
                        String mode = intent
                                .getStringExtra("mode");
                        brainMode = "paid".equals(mode)
                                ? "paid" : "free";
                        recEnabled = intent
                                .getBooleanExtra(
                                        "rec", false);
                        SwapLog.i("PREDICT-BRAIN cfg"
                                + " applied: swap="
                                + (swapEnabled ? "ON"
                                        : "OFF")
                                + " mode=" + brainMode
                                + " rec=" + recEnabled
                                + " (cfg broadcast)");
                    } else if (AicyBorrow.ACTION_BRAIN_REPLY
                            .equals(action)) {
                        int step = intent.getIntExtra(
                                "step", -1);
                        long token = intent.getLongExtra(
                                "token", 0L);
                        boolean ok = intent.getBooleanExtra(
                                "ok", false);
                        String result = intent
                                .getStringExtra("result");
                        String error = intent
                                .getStringExtra("error");
                        synchronized (BRAIN_LOCK) {
                            if (brainLatch != null
                                    && step == brainStep
                                    && token == brainToken) {
                                brainResult = ok ? result
                                        : null;
                                brainError = ok ? null
                                        : (error != null
                                                ? error
                                                : "reply not ok");
                                brainLatch.countDown();
                            } else {
                                SwapLog.i("PREDICT-BRAIN"
                                        + " reply ignored"
                                        + " (step=" + step
                                        + " token=" + token
                                        + ", no matching"
                                        + " waiter)");
                            }
                        }
                    }
                }
            };
            IntentFilter filter = new IntentFilter();
            filter.addAction(AicyBorrow.ACTION_BRAIN_CFG);
            filter.addAction(
                    AicyBorrow.ACTION_BRAIN_REPLY);
            try {
                c.registerReceiver(receiver, filter,
                        Context.RECEIVER_EXPORTED);
            } catch (Throwable t) {
                c.registerReceiver(receiver, filter);
            }
            receiverRegistered = true;
            SwapLog.i("PREDICT-BRAIN receiver registered"
                    + " (BRAIN_CFG + BRAIN_REPLY)");
        } catch (Throwable t) {
            SwapLog.i("PREDICT-BRAIN receiver"
                    + " registration failed: " + t);
        }
    }

    private static Context hostContext() {
        Context c = hostCtx;
        if (c != null) {
            return c;
        }
        try {
            Class<?> at = Class.forName(
                    "android.app.ActivityThread");
            Method m = at.getDeclaredMethod(
                    "currentApplication");
            m.setAccessible(true);
            Object app = m.invoke(null);
            if (app instanceof Context) {
                Context ac = ((Context) app)
                        .getApplicationContext();
                hostCtx = ac != null ? ac : (Context) app;
                return hostCtx;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    // ------------------------------------------------------------------
    // Capture feeds (called from the hooks above)
    // ------------------------------------------------------------------

    /** The screenshot body on its way to upload/gui.
     *  JPEG/PNG magic gate: only real images are
     *  stashed. */
    static void noteUploadBytes(byte[] b, String via) {
        try {
            if (b == null || b.length < 4096) {
                return;
            }
            if (!isJpeg(b) && !isPng(b)) {
                return;
            }
            synchronized (STEP_LOCK) {
                pendingImage = b.clone();
                pendingImageSource = "upload";
            }
            SwapLog.i("PREDICT-BRAIN image captured via="
                    + via + " bytes=" + b.length
                    + " (actual upload body)");
        } catch (Throwable ignored) {
        }
    }

    /** okio.ByteString bodies: extract reflectively. */
    static void noteByteString(Object byteString) {
        try {
            Method m = byteString.getClass()
                    .getMethod("toByteArray");
            Object v = m.invoke(byteString);
            if (v instanceof byte[]) {
                noteUploadBytes((byte[]) v,
                        "RequestBody.create ByteString");
                return;
            }
        } catch (Throwable ignored) {
        }
        if (!byteStringFailLogged) {
            byteStringFailLogged = true;
            SwapLog.i("PREDICT-BRAIN ByteString"
                    + " extraction failed (bitmap"
                    + " fallback remains)");
        }
    }

    /** The screenshot Bitmap inside D0.J — fallback
     *  if the upload-body capture missed. Compressed
     *  to JPEG; never overwrites a fresher upload
     *  capture. */
    static void noteBitmap(Object bmp) {
        try {
            if (!(bmp instanceof Bitmap)) {
                return;
            }
            Bitmap bitmap = (Bitmap) bmp;
            if (bitmap.isRecycled()) {
                return;
            }
            ByteArrayOutputStream bos =
                    new ByteArrayOutputStream();
            if (!bitmap.compress(
                    Bitmap.CompressFormat.JPEG, 92, bos)) {
                return;
            }
            byte[] bytes = bos.toByteArray();
            synchronized (STEP_LOCK) {
                if (pendingImage == null
                        || "bitmap".equals(
                                pendingImageSource)) {
                    pendingImage = bytes;
                    pendingImageSource = "bitmap";
                }
            }
            SwapLog.i("PREDICT-BRAIN image captured"
                    + " via=bitmap " + bitmap.getWidth()
                    + "x" + bitmap.getHeight()
                    + " jpegBytes=" + bytes.length
                    + " (fallback source)");
        } catch (Throwable ignored) {
        }
    }

    /** A predict request body opens the step. The
     *  step image is persisted only when the brain
     *  swap or the recording needs it on disk. */
    static void notePredictRequest(String body) {
        try {
            JSONObject req = new JSONObject(body);
            String imagePath = req.optString(
                    "image_path", "");
            if (imagePath.isEmpty()) {
                return;
            }
            String session = req.optString(
                    "session_id", "");
            final byte[] img;
            final String imgSource;
            final int n;
            final boolean persist;
            synchronized (STEP_LOCK) {
                if (imagePath.equals(lastImagePath)
                        && stepOpen) {
                    return; // retry of the same step
                }
                if (!session.isEmpty()
                        && !session.equals(taskSession)) {
                    taskSession = session;
                    stepNo = 0;
                    SwapLog.i("PREDICT-BRAIN new session "
                            + session
                            + " — step counter reset");
                }
                stepNo++;
                n = stepNo;
                lastImagePath = imagePath;
                stepImage = pendingImage;
                stepImageSource = pendingImageSource;
                pendingImage = null;
                pendingImageSource = null;
                stepRequest = body;
                stepEnvelope = null;
                stepAltResponse = null;
                stepSession = session;
                stepInstruction = req.optString(
                        "instruction", "");
                stepTaskTitle = req.optString(
                        "task_title", "");
                stepAppName = req.optString(
                        "app_name", "");
                stepPkgName = req.optString(
                        "package_name", "");
                stepOpen = true;
                stepImageSaved = false;
                stepImageLatch = new CountDownLatch(1);
                img = stepImage;
                imgSource = stepImageSource;
                persist = swapEnabled || recEnabled;
            }
            SwapLog.i("PREDICT-BRAIN step" + pad(n)
                    + " open: session=" + session
                    + " instruction=\""
                    + stepInstruction + "\" app="
                    + stepAppName + " image="
                    + (img == null ? "MISSING"
                            : img.length + "B via "
                                    + imgSource));
            if (img != null && persist) {
                final CountDownLatch latch = stepImageLatch;
                Thread t = new Thread(new Runnable() {
                    @Override
                    public void run() {
                        boolean ok = writeRemote(
                                fileName(n, ".png"), img);
                        stepImageSaved = ok;
                        SwapLog.i("PREDICT-BRAIN step"
                                + pad(n) + " image save "
                                + (ok ? "OK" : "FAILED")
                                + " (" + img.length + "B)");
                        if (latch != null) {
                            latch.countDown();
                        }
                    }
                }, "brain-pred-save");
                t.setDaemon(true);
                t.start();
            } else {
                stepImageLatch.countDown();
                if (img == null) {
                    SwapLog.i("PREDICT-BRAIN step" + pad(n)
                            + ": NO screenshot captured"
                            + " this step (neither upload"
                            + " body nor bitmap seen)");
                }
            }
        } catch (Throwable t) {
            SwapLog.i("PREDICT-BRAIN request capture"
                    + " failed: " + t);
        }
    }

    /** The predict response envelope (JSONObject
     *  ctor). */
    static void notePredictEnvelope(String body) {
        synchronized (STEP_LOCK) {
            if (stepOpen && stepEnvelope == null) {
                stepEnvelope = body;
            }
        }
    }

    /** Non-K D0 parse bodies (collaboration line) are
     *  kept as an alternate response record only. */
    static void noteAltResponse(String body) {
        synchronized (STEP_LOCK) {
            if (stepOpen && stepAltResponse == null) {
                stepAltResponse = body;
            }
        }
    }

    // ---- pending step record (begin -> finish) ----
    private static boolean pendValid;
    private static int pendStep;
    private static String pendSession;
    private static byte[] pendImg;
    private static String pendImgSource;
    private static String pendRequest;
    private static String pendEnvelope;
    private static String pendBody;
    private static JSONObject pendSwapInfo;
    private static JSONObject pendAction;

    // ------------------------------------------------------------------
    // Step close + optional brain swap, phase 1
    // (begin). Called from the Gson.n(String, D0.K)
    // hook BEFORE the executor's parse proceeds.
    // Snapshots the open step and, when the swap is
    // armed, asks the brain for its action. The
    // validated canonical action (or null) travels to
    // phase 2 via pendAction; the executor's own parse
    // then proceeds with the ORIGINAL body. Never
    // throws.
    // ------------------------------------------------------------------

    static void beginPredictParse(String body) {
        pendValid = false;
        pendAction = null;
        pendSwapInfo = null;
        try {
            final int n;
            final String session;
            final String instruction;
            final String taskTitle;
            final String appName;
            final String pkgName;
            final byte[] img;
            final CountDownLatch imgLatch;
            synchronized (STEP_LOCK) {
                if (!stepOpen) {
                    SwapLog.i("PREDICT-BRAIN parse seen"
                            + " with no open step (not"
                            + " recorded)");
                    return;
                }
                n = stepNo;
                session = stepSession;
                instruction = stepInstruction;
                taskTitle = stepTaskTitle;
                appName = stepAppName;
                pkgName = stepPkgName;
                img = stepImage;
                imgLatch = stepImageLatch;
                pendStep = n;
                pendSession = session;
                pendImg = stepImage;
                pendImgSource = stepImageSource;
                pendRequest = stepRequest;
                pendEnvelope = stepEnvelope;
                pendBody = body;
                stepOpen = false;
            }
            pendValid = true;

            if (!swapEnabled) {
                return;
            }
            JSONObject swapInfo = new JSONObject();
            pendSwapInfo = swapInfo;
            if (img == null || instruction == null
                    || instruction.isEmpty()) {
                swapInfo.put("ok", false);
                swapInfo.put("error",
                        "no screenshot or instruction"
                                + " captured");
                SwapLog.i("PREDICT-SWAP step" + pad(n)
                        + " fail-open: no screenshot"
                        + "/instruction captured");
                return;
            }
            boolean saved = stepImageSaved;
            if (!saved && imgLatch != null) {
                try {
                    imgLatch.await(15, TimeUnit.SECONDS);
                } catch (Throwable ignored) {
                }
                saved = stepImageSaved;
            }
            if (!saved) {
                swapInfo.put("ok", false);
                swapInfo.put("error",
                        "step image not saved");
                SwapLog.i("PREDICT-SWAP step" + pad(n)
                        + " fail-open: step image"
                        + " file not saved");
                return;
            }
            String[] err = new String[1];
            JSONObject action = askBrain(n, session,
                    instruction, taskTitle, appName,
                    pkgName, err);
            if (action != null) {
                pendAction = action;
                swapInfo.put("ok", true);
                swapInfo.put("action", action);
                SwapLog.i("PREDICT-SWAP step" + pad(n)
                        + " brain action ready: " + action
                        + " (parsed K will be rewritten"
                        + " in place)");
            } else {
                swapInfo.put("ok", false);
                swapInfo.put("error",
                        err[0] != null ? err[0]
                                : "brain failed");
                SwapLog.i("PREDICT-SWAP step" + pad(n)
                        + " fail-open: "
                        + swapInfo.optString("error"));
            }
        } catch (Throwable t) {
            SwapLog.i("PREDICT-BRAIN parse begin failed"
                    + " (fail-open): " + t);
        }
    }

    // ------------------------------------------------------------------
    // Phase 2 (finish). Called from the same hook
    // AFTER the executor's parse returns. If a brain
    // action is pending, the parsed D0.K object's
    // fields are rewritten in place and action_type
    // is read back: match -> VERIFY-OK; mismatch ->
    // VERIFY-FAIL with the consumed fields dumped.
    // The step record (recording on only) reports the
    // CONSUMED action_type, never the pre-swap body.
    // Never throws.
    // ------------------------------------------------------------------

    static void finishPredictParse(Object parsed) {
        if (!pendValid) {
            return;
        }
        pendValid = false;
        final int n = pendStep;
        final String body = pendBody;
        final JSONObject act = pendAction;
        final JSONObject swapInfo = pendSwapInfo;
        String consumedType = null;
        boolean swapped = false;
        try {
            if (parsed != null) {
                Object v = getKeyedField(parsed,
                        "action_type");
                consumedType = v != null
                        ? String.valueOf(v) : null;
            }
            if (act != null) {
                String wanted = act.optString(
                        "action_type", "");
                if (parsed == null) {
                    SwapLog.i("PREDICT-SWAP VERIFY-FAIL"
                            + " step" + pad(n)
                            + " wanted=" + wanted
                            + " consumed=null (executor"
                            + " parse returned null)"
                            + " origBody=" + head(body, 400));
                } else {
                    boolean applied = applyActionToK(
                            parsed, act);
                    Object back = getKeyedField(parsed,
                            "action_type");
                    consumedType = back != null
                            ? String.valueOf(back) : null;
                    if (applied
                            && wanted.equals(consumedType)) {
                        swapped = true;
                        SwapLog.i("PREDICT-SWAP step"
                                + pad(n)
                                + " VERIFY-OK consumed"
                                + " action_type="
                                + consumedType
                                + " (parsed K rewritten"
                                + " in place)");
                    } else {
                        SwapLog.i("PREDICT-SWAP VERIFY-FAIL"
                                + " step" + pad(n)
                                + " wanted=" + wanted
                                + " consumed=" + consumedType
                                + " applied=" + applied
                                + " consumedFields="
                                + dumpK(parsed)
                                + " origBody="
                                + head(body, 400));
                    }
                    if (swapInfo != null) {
                        swapInfo.put("verified", swapped);
                        swapInfo.put("consumed_action_type",
                                consumedType != null
                                        ? consumedType
                                        : JSONObject.NULL);
                    }
                }
            }
        } catch (Throwable t) {
            SwapLog.i("PREDICT-SWAP step" + pad(n)
                    + " verify/rewrite failed"
                    + " (fail-open): " + t);
        }

        // ---- persist the step record (recording only) ----
        if (recEnabled) {
            try {
                JSONObject rec = new JSONObject();
                rec.put("step", n);
                rec.put("ts", new SimpleDateFormat(
                        "yyyy-MM-dd HH:mm:ss.SSS",
                        Locale.US).format(new Date()));
                rec.put("session_id", pendSession);
                rec.put("image", fileName(n, ".png"));
                rec.put("image_bytes",
                        pendImg == null ? 0
                                : pendImg.length);
                rec.put("image_source",
                        pendImgSource == null
                                ? JSONObject.NULL
                                : pendImgSource);
                rec.put("request", pendRequest != null
                        ? new JSONObject(pendRequest)
                        : JSONObject.NULL);
                rec.put("response_envelope",
                        pendEnvelope != null
                                ? new JSONObject(pendEnvelope)
                                : JSONObject.NULL);
                rec.put("response", body != null
                        ? new JSONObject(body)
                        : JSONObject.NULL);
                rec.put("consumed_action_type",
                        consumedType != null ? consumedType
                                : JSONObject.NULL);
                rec.put("swapped", swapped);
                if (swapInfo != null) {
                    rec.put("swap", swapInfo);
                }
                boolean ok = writeRemote(
                        fileName(n, ".json"),
                        rec.toString(2).getBytes("UTF-8"));
                SwapLog.i("PREDICT-BRAIN step" + pad(n)
                        + " record saved "
                        + (ok ? "OK" : "FAILED")
                        + " action="
                        + (consumedType != null
                                ? consumedType : "?")
                        + " swapped=" + swapped);
            } catch (Throwable t) {
                SwapLog.i("PREDICT-BRAIN step" + pad(n)
                        + " record write failed: " + t);
            }
        }
        pendAction = null;
        pendSwapInfo = null;
        pendBody = null;
        pendImg = null;
    }

    /** The inner "output" JSON string for a canonical
     *  action, in the shape the stock responses carry:
     *  thought + POINT (0-1000) for pointed actions,
     *  "to" for directional swipes, duration for
     *  wait. */
    private static String buildOutputString(JSONObject act) {
        try {
            String type = act.optString("action_type", "");
            JSONObject inner = new JSONObject();
            inner.put("thought",
                    act.optString("thought", ""));
            JSONArray point = act.optJSONArray("point");
            if (point != null && point.length() == 2) {
                inner.put("POINT", point);
            }
            if (type.startsWith("swipe_")) {
                inner.put("to",
                        type.substring("swipe_".length()));
            }
            if ("wait".equals(type)) {
                inner.put("duration", String.valueOf(
                        act.optLong("wait_ms", 1500)));
            }
            return inner.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    // ------------------------------------------------------------------
    // D0.K field access by Gson serialized name. The
    // executor's model class carries @SerializedName-
    // style annotations (obfuscated as o1.c in this
    // build); the helpers match fields by the
    // annotation's value() string, never by obfuscated
    // field names, and walk superclasses. Used to
    // rewrite the parsed object in place and to read
    // the consumed action back.
    // ------------------------------------------------------------------

    private static Field findKeyedField(Class<?> cls,
            String key) {
        try {
            for (Class<?> c = cls; c != null
                    && c != Object.class;
                    c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    for (java.lang.annotation.Annotation a
                            : f.getDeclaredAnnotations()) {
                        try {
                            Method vm = a.annotationType()
                                    .getMethod("value");
                            Object v = vm.invoke(a);
                            if (key.equals(v)) {
                                return f;
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Object getKeyedField(Object target,
            String key) {
        try {
            Field f = findKeyedField(target.getClass(),
                    key);
            if (f == null) {
                return null;
            }
            f.setAccessible(true);
            return f.get(target);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean setKeyedField(Object target,
            String key, Object v) {
        try {
            Field f = findKeyedField(target.getClass(),
                    key);
            if (f == null) {
                return false;
            }
            f.setAccessible(true);
            Class<?> t = f.getType();
            if (t == float.class) {
                f.setFloat(target,
                        ((Number) v).floatValue());
            } else if (t == double.class) {
                f.setDouble(target,
                        ((Number) v).doubleValue());
            } else if (t == long.class) {
                f.setLong(target,
                        ((Number) v).longValue());
            } else if (t == int.class) {
                f.setInt(target,
                        ((Number) v).intValue());
            } else if (t == boolean.class) {
                f.setBoolean(target, (Boolean) v);
            } else {
                f.set(target, v);
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Allocate a Gson-model nested object (click /
     *  swipe point) without depending on a declared
     *  constructor existing. */
    private static Object allocate(Class<?> cls) {
        try {
            Constructor<?> c =
                    cls.getDeclaredConstructor();
            c.setAccessible(true);
            return c.newInstance();
        } catch (Throwable ignored) {
        }
        try {
            Class<?> u = Class.forName("sun.misc.Unsafe");
            Field f = u.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            Object unsafe = f.get(null);
            Method m = u.getMethod("allocateInstance",
                    Class.class);
            return m.invoke(unsafe, cls);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Compact dump of the fields the executor reads,
     *  for VERIFY-FAIL lines: what was actually
     *  consumed. */
    private static String dumpK(Object k) {
        try {
            StringBuilder sb = new StringBuilder("{");
            sb.append("action_type=")
                    .append(getKeyedField(k, "action_type"));
            sb.append(" typed_text=")
                    .append(getKeyedField(k, "typed_text"));
            sb.append(" wait_duration=")
                    .append(getKeyedField(k,
                            "wait_duration"));
            Object cp = getKeyedField(k, "click_point");
            if (cp != null) {
                sb.append(" click_point=[")
                        .append(getKeyedField(cp, "x"))
                        .append(",")
                        .append(getKeyedField(cp, "y"))
                        .append("]");
            } else {
                sb.append(" click_point=null");
            }
            sb.append(" output=")
                    .append(head(String.valueOf(
                            getKeyedField(k, "output")),
                            120));
            sb.append("}");
            return sb.toString();
        } catch (Throwable t) {
            return "(dump failed: " + t + ")";
        }
    }

    private static String head(String s, int cap) {
        if (s == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder();
        int n = Math.min(s.length(), cap);
        for (int i = 0; i < n; i++) {
            char ch = s.charAt(i);
            if (ch == '\n' || ch == '\r' || ch < 0x20) {
                sb.append(' ');
            } else {
                sb.append(ch);
            }
        }
        if (s.length() > cap) {
            sb.append("…");
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------
    // Brain ask: broadcast to the Aicy-process side
    // and wait for its reply. Returns the validated
    // canonical action JSON, or null with err[0] set.
    // ------------------------------------------------------------------

    private static JSONObject askBrain(int step,
            String session, String instruction,
            String taskTitle, String appName,
            String pkgName, String[] err) {
        Context ctx = hostContext();
        if (ctx == null) {
            err[0] = "no host context for broadcast";
            return null;
        }
        long token = System.currentTimeMillis();
        CountDownLatch latch = new CountDownLatch(1);
        synchronized (BRAIN_LOCK) {
            brainLatch = latch;
            brainStep = step;
            brainToken = token;
            brainResult = null;
            brainError = null;
        }
        try {
            Intent it = new Intent(
                    AicyBorrow.ACTION_BRAIN_ASK);
            it.setPackage(PKG_AICY);
            it.putExtra("step", step);
            it.putExtra("token", token);
            it.putExtra("session_id", session);
            it.putExtra("image_path",
                    DIR_PATH + "/" + fileName(step, ".png"));
            it.putExtra("instruction", instruction);
            it.putExtra("task_title", taskTitle);
            it.putExtra("app_name", appName);
            it.putExtra("package_name", pkgName);
            ctx.sendBroadcast(it);
            SwapLog.i("PREDICT-SWAP step" + pad(step)
                    + " ask sent to Aicy side (image="
                    + fileName(step, ".png")
                    + "), waiting up to "
                    + BRAIN_TIMEOUT_SEC + "s ...");
        } catch (Throwable t) {
            err[0] = "ask broadcast failed: " + t;
            return null;
        }
        try {
            if (!latch.await(BRAIN_TIMEOUT_SEC,
                    TimeUnit.SECONDS)) {
                err[0] = "brain reply timeout ("
                        + BRAIN_TIMEOUT_SEC + "s)";
                return null;
            }
        } catch (Throwable t) {
            err[0] = "interrupted while waiting: " + t;
            return null;
        }
        synchronized (BRAIN_LOCK) {
            if (brainResult != null) {
                try {
                    return new JSONObject(brainResult);
                } catch (Throwable t) {
                    err[0] = "brain result unparsable: "
                            + t;
                    return null;
                }
            }
            err[0] = brainError != null ? brainError
                    : "brain replied not-ok";
            return null;
        }
    }

    // ------------------------------------------------------------------
    // In-place rewrite of a parsed D0.K from a
    // canonical action (RobotBrain): the same
    // per-action field shapes the stock responses
    // carry (click: point as 0-1 floats; type:
    // typed_text, point when given; swipe_*: points
    // stay null, direction rides in output's "to";
    // swipe: start/end 0-1 floats; wait: wait_duration
    // as a long; finish: action_type only, D0.J
    // rewrites it to task_completed itself).
    // session_id is the executor's own and is left
    // untouched. Returns true when action_type landed.
    // Canonical action (from RobotBrain):
    //   {thought, action_type, point:[x,y]|null,
    //    text, swipe_from:[x,y]|null, swipe_to:[x,y]|null,
    //    wait_ms}
    // ------------------------------------------------------------------

    private static boolean applyActionToK(Object k,
            JSONObject act) {
        try {
            String type = act.optString("action_type", "");
            if (type.isEmpty()) {
                return false;
            }
            JSONArray point = act.optJSONArray("point");
            setKeyedField(k, "output",
                    buildOutputString(act));
            if (!setKeyedField(k, "action_type", type)) {
                return false;
            }
            setKeyedField(k, "action_desc", "");
            setKeyedField(k, "sensitive", Boolean.FALSE);
            setKeyedField(k, "repeat_check_finish",
                    Boolean.FALSE);
            boolean pointed = "click".equals(type)
                    || "long_click".equals(type)
                    || "type".equals(type);
            if (pointed && point != null
                    && point.length() == 2) {
                Field cpf = findKeyedField(
                        k.getClass(), "click_point");
                if (cpf != null) {
                    Object cp = allocate(cpf.getType());
                    if (cp != null) {
                        setKeyedField(cp, "x",
                                point.getDouble(0)
                                        / 1000.0);
                        setKeyedField(cp, "y",
                                point.getDouble(1)
                                        / 1000.0);
                        cpf.setAccessible(true);
                        cpf.set(k, cp);
                    }
                }
            }
            if ("type".equals(type)) {
                String text = act.optString("text", "");
                if (!text.isEmpty()) {
                    setKeyedField(k, "typed_text", text);
                }
            } else if ("swipe".equals(type)) {
                JSONArray from = act.optJSONArray(
                        "swipe_from");
                JSONArray to = act.optJSONArray(
                        "swipe_to");
                if (from != null && to != null
                        && from.length() == 2
                        && to.length() == 2) {
                    Field spf = findKeyedField(
                            k.getClass(), "swipe_point");
                    if (spf != null) {
                        Object sp = allocate(
                                spf.getType());
                        if (sp != null) {
                            setKeyedField(sp, "start_x",
                                    from.getDouble(0)
                                            / 1000.0);
                            setKeyedField(sp, "start_y",
                                    from.getDouble(1)
                                            / 1000.0);
                            setKeyedField(sp, "end_x",
                                    to.getDouble(0)
                                            / 1000.0);
                            setKeyedField(sp, "end_y",
                                    to.getDouble(1)
                                            / 1000.0);
                            spf.setAccessible(true);
                            spf.set(k, sp);
                        }
                    }
                }
            } else if ("wait".equals(type)) {
                setKeyedField(k, "wait_duration",
                        act.optLong("wait_ms", 1500));
            }
            // "finish": no extra fields.
            return true;
        } catch (Throwable t) {
            SwapLog.i("PREDICT-SWAP K rewrite failed: "
                    + t);
            return false;
        }
    }

    // ------------------------------------------------------------------
    // Provider write (the module app owns the directory)
    // ------------------------------------------------------------------

    private static boolean writeRemote(String name,
            byte[] data) {
        Context ctx = hostContext();
        if (ctx == null) {
            SwapLog.i("PREDICT-BRAIN write " + name
                    + " failed: no host context");
            return false;
        }
        OutputStream os = null;
        try {
            ContentResolver cr = ctx.getContentResolver();
            Uri uri = Uri.parse("content://" + AUTHORITY
                    + "/" + name);
            os = cr.openOutputStream(uri, "w");
            if (os == null) {
                SwapLog.i("PREDICT-BRAIN write " + name
                        + " failed: provider returned"
                        + " no stream");
                return false;
            }
            os.write(data);
            os.flush();
            return true;
        } catch (Throwable t) {
            SwapLog.i("PREDICT-BRAIN write " + name
                    + " failed: " + t);
            return false;
        } finally {
            if (os != null) {
                try {
                    os.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static String fileName(int step, String ext) {
        return String.format(Locale.US, "step%02d%s",
                step, ext);
    }

    private static String pad(int step) {
        return String.format(Locale.US, "%02d", step);
    }

    private static boolean isJpeg(byte[] b) {
        return b.length > 3
                && (b[0] & 0xFF) == 0xFF
                && (b[1] & 0xFF) == 0xD8
                && (b[2] & 0xFF) == 0xFF;
    }

    private static boolean isPng(byte[] b) {
        return b.length > 4
                && (b[0] & 0xFF) == 0x89
                && b[1] == 0x50 && b[2] == 0x4E
                && b[3] == 0x47;
    }
}
