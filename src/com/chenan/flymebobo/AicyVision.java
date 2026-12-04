package com.chenan.flymebobo;


import java.io.ByteArrayOutputStream;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * v0.32 — 「试借识图」 experiment (Aicy main process only).
 *
 * Question under test: can WE borrow Aicy's multimodal
 * channel — fire a VISION_ANALYZE request from inside
 * Aicy's process, built the way its own 「图像内容理解」
 * tool (image_analyze) builds it, without going through
 * the Agent conversation — and get an image description
 * back?
 *
 * The tool's road, source-verified on 13.0.82
 * (ImageAnalyzeTool -> FlymeImageAnalyzeProvider
 * .analyzeByCloudVlm):
 *   - image bytes -> data URL inline:
 *     "data:" + mimeType + ";base64," + base64(bytes)
 *   - system message: Z.d("你是一个图片分析助手。请详细
 *     描述图片内容。") (d7.Z = Message companion factories)
 *   - user message: Z.g("请描述这张图片的内容",
 *     [ MediaInput.Image(source = MediaSource.DataUrl(
 *       dataUrl) (d7.M, @SerialName "data_url"),
 *       mimeType, origin = USER_UPLOAD) ]) (d7.C)
 *   - request: ChatRequest(messages, tools = empty,
 *     caller = null (!), temperature = 0.3,
 *     thinking = OFF, overrideInputModalities = null,
 *     everything else default). The provider leaves the
 *     caller null in the object; the VISION_ANALYZE
 *     identity is stamped downstream of the object (the
 *     binding/client layer) — which is also why v0.31's
 *     serializer-exit caller check never recognised the
 *     tool's requests.
 *   - client: llmClientRouter.a(ImageAnalysis key)
 *     (a7.i.a(a7.n.c)) -> a7.f. The tool sends with the
 *     NON-streaming chat call f.c(request, continuation)
 *     -> ChatResponse (d7.l); v0.34 sends with the same
 *     client's STREAMING chatStream instead — see the
 *     send-history note below for why the non-streaming
 *     call cannot be originated from module code.
 *   - (The provider optionally re-pins the client via
 *     MultimodalAnalysisModelResolver when DI provides
 *     one; the experiment skips the pin and uses the
 *     IMAGE_ANALYSIS binding's own client — the binding
 *     already resolves to profile default-multimodal.)
 *
 * This experiment's one deliberate deviation, per the
 * brief: the request object carries caller =
 * VISION_ANALYZE directly (the value the wire carries
 * anyway), so the send does not depend on wherever the
 * downstream stamp lives.
 *
 * Send routes, tried in order (the route used is
 * logged):
 *   1. captured a7.f client for IMAGE_ANALYSIS
 *      (hooked off the binding's client materialisation
 *      / the a7.f impl's own chat methods);
 *   2. captured IMAGE_ANALYSIS binding (routing.l) ->
 *      binding.b() materialises the a7.f client;
 *   3. captured router (routing.b) -> a(ImageAnalysis
 *      key) -> a7.f client;
 *   4. FALLBACK (per brief): the shared raw client
 *      (openai.j, last instance seen on the chat hook)
 *      + caller set directly on the request (it is),
 *      plus overrideInputModalities = {IMAGE} since the
 *      shared client's chat profile does not declare
 *      image support. The raw client uses ITS config
 *      model, so this leg can legitimately fail at the
 *      server — that failure is evidence too.
 *
 * Everything is logged with the VISION-BORROW prefix;
 * the final line is `VISION-BORROW result: OK|FAIL ...`.
 * One shot per button press; no existing behaviour is
 * touched (all captures are passive hook readbacks).
 *
 * Send history (why v0.34 streams):
 *   v0.32 handed the non-streaming chat call a
 *   java.lang.reflect.Proxy implementing only the
 *   Continuation interface — rejected by the reflective
 *   argument check ("argument 2 has type
 *   kotlin.coroutines.jvm.internal.ContinuationImpl,
 *   got $Proxy3"). v0.33 answered with SuspendGate, a
 *   real ContinuationImpl subclass compiled against a
 *   compile-time-only kotlin-stdlib — dead on device
 *   (log taskagent-probe_51): the gate class is loaded
 *   by the module's own InMemoryDex classloader, whose
 *   parent delegation never reaches the host's
 *   kotlin-stdlib (NoClassDefFoundError:
 *   ContinuationImpl), and bundling stdlib would only
 *   produce a SECOND, type-incompatible copy.
 *   Conclusion: module code must never create a
 *   Continuation; only host state machines may.
 *
 * v0.34: the send calls the binding client's
 * chatStream (the same (request) -> Flow method the
 * chat path uses, located structurally) and collects
 * the returned Flow with a FlowCollector proxy — the
 * ToolFix pattern: every continuation in play is
 * created by host machinery. Collection is driven by
 * kotlinx' own BuildersKt.runBlocking (resolved in
 * the HOST classloader); its block is a Function2
 * proxy that forwards runBlocking's continuation
 * straight into flow.collect(collector, continuation)
 * and returns collect's result verbatim, while the
 * stdlib coroutine-from-suspend-function wrapper
 * supplies the state machine around the proxy. The
 * collector appends each chunk's String fields into
 * per-field buffers (the first chunk's field shape is
 * logged verbatim); at the end the content field is
 * picked by behaviour — a buffer mentioning the test
 * text wins, then field "a" (SwapClient's readback-
 * verified ChatChunk content field), then the longest
 * varying buffer, then the longest buffer.
 * SuspendGate is deleted.
 *
 * v0.35: runBlocking died on device anyway (log
 * taskagent-probe_54): the host's kotlinx.coroutines
 * is R8-renamed/shrunk, BuildersKt is not findable by
 * name in the host classloader. The collection is now
 * driven by StreamDriver (driver-src/com/kai/probe/
 * driver/StreamDriver.java) — a hand-written
 * suspend-lambda state machine (ContinuationImpl +
 * Function2, exactly one suspension point, at
 * flow.collect) written against pure kotlin-stdlib
 * intrinsics; no kotlinx type is touched. Its dex
 * bytes ride in the APK as assets/stream_driver.bin
 * and are defined at runtime through an
 * InMemoryDexClassLoader whose parent is the HOST
 * classloader, making the driver type-identical to a
 * host-generated state machine. (The desktop route —
 * raw .class bytes via ClassLoader.defineClass —
 * does not exist on Android: libcore throws
 * UnsupportedOperationException; dex bytes through
 * InMemoryDexClassLoader are the same route in
 * Android form.) Module code creates the running
 * machine with IntrinsicsKt
 * .createCoroutineUnintercepted(template, Unit,
 * completion) — stdlib calls the driver's own
 * create() for a BaseContinuationImpl receiver — and
 * starts it with resumeWith(Unit); the completion is
 * a Continuation-interface proxy recording the
 * outcome (an interface may be proxied; v0.32 died on
 * a method whose parameter type was the IMPL class).
 * The runBlocking block handler is deleted.
 *
 * v962 (module line): the Aicy update after v961 moved
 * the model classes from the d7 package to c7 — every
 * name-hardcoded resolve in this file died at once
 * (device log: VISION-BORROW FAIL stage=resolve
 * classes, ClassNotFoundException: d7.b0, twice, then
 * BYOK fallback tagged paid). Resolution is now
 * structural-first, mirroring v958's AicyBorrow: the
 * request class via captured/raw client shape
 * (caller-enum parameter), the message and media
 * classes via a dex package-scan of the request
 * class's package (constructor shapes; MediaOrigin is
 * an unobfuscated api anchor), the DataUrl source via
 * its @SerialName "data_url" dead-string anchor, the
 * message factories by signature on a companion found
 * by shape, and the router route via the router's
 * bindings-map field / method shapes with the
 * ImageAnalysis key recognised by its ModelFunction
 * field. The old obfuscated names survive only as
 * last-resort hint legs, and every resolution point
 * logs a VISION-BORROW anchor ok/miss line. Vision
 * semantics are unchanged: caller=VISION_ANALYZE,
 * the IMAGE_ANALYSIS binding (profile
 * default-multimodal), data_url inline base64, and
 * fail-open fallback to the BYOK vision chain.
 */
public final class AicyVision {

    private AicyVision() {
    }

    /** v928: 结果回调（AgentSwap 的广播回执层实现）：
     *  onOk 带回拼接好的回复正文；onFail 带回失败
     *  阶段与原因链，NS 侧据此回退 BYOK 视觉链。 */
    interface Callback {
        void onOk(String content);

        void onFail(String stage, String why);
    }

    // Captures, written by ProbeEntry's passive hooks.
    static volatile Object router;        // routing.b
    static volatile Object mmBinding;     // routing.l (IMAGE_ANALYSIS)
    static volatile Object mmClient;      // routing.k (a7.f, IMAGE_ANALYSIS)
    static volatile Object sharedClient;  // openai.j (last seen)
    private static volatile boolean routerLogged;
    private static volatile boolean bindingLogged;
    private static volatile boolean clientLogged;
    private static volatile boolean sharedLogged;

    static void noteRouter(Object r) {
        if (r != null && router == null) {
            router = r;
            if (!routerLogged) {
                routerLogged = true;
                SwapLog.i("VISION-BORROW capture: router="
                        + r.getClass().getName());
            }
        }
    }

    static void noteBinding(Object b) {
        if (b != null && mmBinding == null) {
            mmBinding = b;
            if (!bindingLogged) {
                bindingLogged = true;
                SwapLog.i("VISION-BORROW capture: IMAGE_ANALYSIS"
                        + " binding=" + b.getClass().getName());
            }
        }
    }

    static void noteClient(Object c) {
        if (c != null && mmClient == null) {
            mmClient = c;
            if (!clientLogged) {
                clientLogged = true;
                SwapLog.i("VISION-BORROW capture: IMAGE_ANALYSIS"
                        + " client (a7.f)=" + c.getClass().getName());
            }
        }
    }

    static void noteSharedClient(Object c) {
        if (c != null) {
            sharedClient = c;
            if (!sharedLogged) {
                sharedLogged = true;
                SwapLog.i("VISION-BORROW capture: shared raw"
                        + " client=" + c.getClass().getName()
                        + " (fallback leg)");
            }
        }
    }

    // ------------------------------------------------------------------
    // Experiment entry (worker thread, Aicy main process)
    // ------------------------------------------------------------------

    static void run(ClassLoader cl, String system,
            String user, String dataUrl,
            final Callback cb) {
        SwapLog.i("VISION-BORROW start (captures: router="
                + (router != null) + " binding="
                + (mmBinding != null) + " client="
                + (mmClient != null) + " shared="
                + (sharedClient != null) + ")");
        String stage = "image";
        try {
            // ---- 1. Image (v928: NS 侧组好的 data_url
            // 直达——与 BYOK 链同一张图、同一套提示词，
            // system/user 由调用方按模块口径传入) ----
            if (dataUrl == null || dataUrl.length() == 0) {
                fail(cb, stage, "empty data_url");
                return;
            }
            String mime = "image/jpeg";
            int comma = dataUrl.indexOf(',');
            if (dataUrl.startsWith("data:")
                    && comma > 5) {
                String headPart = dataUrl.substring(5,
                        comma);
                int semi = headPart.indexOf(';');
                if (semi > 0) {
                    mime = headPart.substring(0, semi);
                }
            }
            SwapLog.i("VISION-BORROW image: form=data_url"
                    + " inline base64 dataUrlLen="
                    + dataUrl.length() + " mime=" + mime
                    + " promptLen="
                    + (user == null ? 0 : user.length()));

            // ---- 2. Classes -----------------------------------
            stage = "resolve classes";
            Class<?> reqCls = resolveRequestClass(cl);
            Class<?> callerCls = Class.forName(
                    "com.flyme.agentos.llm.api.model.ChatCaller",
                    false, cl);
            Class<?> originCls = Class.forName(
                    "com.flyme.agentos.llm.api.model.MediaOrigin",
                    false, cl);
            // v962: 消息/媒体/DataUrl 类全走结构解析
            // （旧混淆名只作末位提示腿）——Aicy 本次
            // 更新把模型类包前缀 d7 换成 c7，写死即断
            // （真机 FAIL stage=resolve classes:
            // ClassNotFoundException: d7.b0）。
            Class<?> msgCls = resolveMessageClass(cl, reqCls);
            Class<?> mediaCls = resolveMediaClass(cl,
                    reqCls, originCls);
            Class<?> dataUrlCls = mediaCls == null ? null
                    : resolveDataUrlClass(cl, reqCls,
                            mediaCls);
            if (msgCls == null || mediaCls == null
                    || dataUrlCls == null) {
                fail(cb, stage, "class resolution"
                        + " incomplete (msg=" + msgCls
                        + " media=" + mediaCls
                        + " dataUrl=" + dataUrlCls
                        + ") — anchor lines above");
                return;
            }
            Class<?> thinkingCls = Class.forName(
                    "com.flyme.agentos.llm.api.model.ThinkingMode",
                    false, cl);
            Object visionCaller = enumConst(callerCls,
                    "VISION_ANALYZE");
            Object userUpload = enumConst(originCls,
                    "USER_UPLOAD");
            Object thinkingOff = enumConst(thinkingCls, "OFF");
            if (visionCaller == null || userUpload == null
                    || thinkingOff == null) {
                fail(cb, stage, "enum constant missing"
                        + " (VISION_ANALYZE=" + visionCaller
                        + " USER_UPLOAD=" + userUpload
                        + " ThinkingMode.OFF=" + thinkingOff
                        + ")");
                return;
            }

            // ---- 3. Messages (tool's own factories) -----------
            stage = "build messages";
            Object systemMsg = callMsgFactory(cl, msgCls, "d",
                    new Class<?>[]{String.class},
                    new Object[]{system});
            Object src = construct(dataUrlCls,
                    new Class<?>[]{String.class},
                    new Object[]{dataUrl});
            Object media = construct(mediaCls,
                    new Class<?>[]{src.getClass(),
                            String.class, originCls},
                    new Object[]{src, mime, userUpload});
            List<Object> mediaList = new ArrayList<>();
            mediaList.add(media);
            Object userMsg = callMsgFactory(cl, msgCls, "g",
                    new Class<?>[]{String.class, List.class},
                    new Object[]{user, mediaList});
            List<Object> messages = new ArrayList<>();
            messages.add(systemMsg);
            messages.add(userMsg);
            SwapLog.i("VISION-BORROW build: messages via "
                    + msgCls.getName() + " companion"
                    + " factories (system + user with 1"
                    + " image part, source="
                    + dataUrlCls.getName() + " data_url,"
                    + " origin=USER_UPLOAD)");

            // ---- 4. Client + route ----------------------------
            stage = "resolve client";
            Object client = null;
            String route = null;
            boolean rawFallback = false;
            if (mmClient != null) {
                client = mmClient;
                route = "tool-client (captured a7.f for"
                        + " IMAGE_ANALYSIS)";
            } else if (mmBinding != null) {
                client = materialiseClient(mmBinding);
                if (client != null) {
                    route = "binding.b() (IMAGE_ANALYSIS"
                            + " binding materialised)";
                }
            }
            if (client == null && router != null) {
                client = clientViaRouter(cl, router);
                if (client != null) {
                    route = "router.a(ImageAnalysis key)";
                }
            }
            if (client == null && sharedClient != null) {
                client = sharedClient;
                route = "shared raw client + caller direct"
                        + " (FALLBACK)";
                rawFallback = true;
            }
            if (client == null) {
                fail(cb, stage, "no client captured (router/"
                        + "binding/client/shared all missing)"
                        + " — open the Agent once so the"
                        + " bindings exist, then retry");
                return;
            }
            SwapLog.i("VISION-BORROW route: " + route
                    + " clientClass="
                    + client.getClass().getName());

            // ---- 5. Request -----------------------------------
            stage = "build request";
            Set<Object> modalities = null;
            if (rawFallback) {
                try {
                    Class<?> imCls = Class.forName(
                            "com.flyme.agentos.core"
                                    + ".InputModality",
                            false, cl);
                    Object image = enumConst(imCls, "IMAGE");
                    if (image != null) {
                        modalities = new HashSet<>();
                        modalities.add(image);
                    }
                } catch (Throwable ignored) {
                }
            }
            Object request = buildRequest(reqCls, messages,
                    visionCaller, thinkingOff, modalities);
            // Readback: caller + message count, structurally.
            Field callerField = callerFieldOf(reqCls);
            Object callerBack = callerField != null
                    ? callerField.get(request) : null;
            SwapLog.i("VISION-BORROW build: caller="
                    + nameOf(callerBack)
                    + " messages=2 promptLen="
                    + (user == null ? 0 : user.length())
                    + " temperature=0.3"
                    + " thinking=OFF modalities="
                    + (modalities == null ? "null (tool"
                            + " shape)" : modalities)
                    + " pin=skipped (binding client used"
                    + " directly)");

            // ---- 6. Send (streaming chatStream) ---------------
            stage = "send";
            Method streamM = findStreamMethod(
                    client.getClass(), reqCls);
            if (streamM == null) {
                SwapLog.i("VISION-BORROW stream: MISS no"
                        + " Flow-returning (request) method"
                        + " on " + client.getClass().getName()
                        + " — not guessed");
                fail(cb, stage, "chatStream-shaped method not"
                        + " located on the binding client");
                return;
            }
            SwapLog.i("VISION-BORROW send: invoking "
                    + client.getClass().getSimpleName()
                    + "." + streamM.getName()
                    + "(request) -> Flow, collecting with"
                    + " own collector ...");
            long t0 = System.currentTimeMillis();
            Object flow;
            try {
                flow = streamM.invoke(client, request);
            } catch (Throwable t) {
                fail(cb, stage, "chatStream invoke threw "
                        + chain(t));
                return;
            }
            if (flow == null) {
                fail(cb, stage, "chatStream returned a null"
                        + " flow");
                return;
            }
            StreamSink sink = new StreamSink();
            String sendError = streamCollect(cl, flow, sink);
            long ms = System.currentTimeMillis() - t0;
            if (sendError != null) {
                fail(cb, stage, sendError);
                return;
            }
            SwapLog.i("VISION-BORROW stream: collected "
                    + sink.chunks + " chunk(s) in " + ms
                    + "ms");

            // ---- 7. Assemble the content ----------------------
            stage = "read response";
            String content = sink.assemble();
            if (content == null || content.length() == 0) {
                fail(cb, stage, "no content assembled from "
                        + sink.chunks + " chunk(s) — field"
                        + " shape logged above");
                return;
            }
            SwapLog.i("VISION-BORROW content[0..300]: "
                    + head(content, 300));
            SwapLog.i("VISION-BORROW result: OK route=" + route
                    + " contentLen=" + content.length());
            if (cb != null) {
                cb.onOk(content);
            }
        } catch (Throwable t) {
            fail(cb, stage, chain(t));
        }
    }

    private static void fail(Callback cb, String stage,
            String why) {
        SwapLog.i("VISION-BORROW result: FAIL stage=" + stage
                + " — " + why);
        if (cb != null) {
            cb.onFail(stage, why);
        }
    }

    // ------------------------------------------------------------------
    // Construction helpers
    // ------------------------------------------------------------------

    // ------------------------------------------------------------------
    // v962: 类解析（结构优先，旧混淆名降为末位提示腿）。
    // Aicy 本次更新把模型类包前缀 d7->c7，写死类名全断
    // （真机 VISION-BORROW FAIL stage=resolve classes:
    // ClassNotFoundException: d7.b0）。方针照 v958 的
    // AicyBorrow：从已捕获对象 / 非混淆 api 类出发按形
    // 状认，每个解析点一行 VISION-BORROW anchor 自报。
    // 解析结果按进程缓存，dex 包扫描只走一次。
    // ------------------------------------------------------------------

    private static volatile Class<?> reqClsCache;
    private static volatile Class<?> msgClsCache;
    private static volatile Class<?> mediaClsCache;
    private static volatile Class<?> dataUrlClsCache;
    private static volatile Object visionKeyCache;
    private static volatile String scanPkgCache;
    private static volatile List<Class<?>> scanClassesCache;

    /** ChatRequest：结构主路——(1) 已捕获客户端
     *  （mmClient/sharedClient）方法参数里带 caller
     *  枚举的类型（client-shape，照 AicyBorrow）；
     *  (2) 原始客户端类方法的同形状参数；(3) 旧名
     *  d7.i 只作末位提示腿。 */
    private static Class<?> resolveRequestClass(
            ClassLoader cl) throws Exception {
        Class<?> cached = reqClsCache;
        if (cached != null) {
            return cached;
        }
        Class<?> found = requestViaClientShape(mmClient);
        if (found == null) {
            found = requestViaClientShape(sharedClient);
        }
        if (found != null) {
            SwapLog.i("VISION-BORROW anchor ok: request"
                    + " class = " + found.getName()
                    + " via captured-client-shape");
        }
        if (found == null) {
            Class<?> raw = resolveRawClientClass(cl);
            if (raw != null) {
                found = requestViaClientShape(raw);
                if (found != null) {
                    SwapLog.i("VISION-BORROW anchor ok:"
                            + " request class = "
                            + found.getName()
                            + " via raw-client-shape");
                }
            }
        }
        if (found == null) {
            try {
                found = Class.forName("d7.i", false, cl);
                SwapLog.i("VISION-BORROW anchor ok:"
                        + " request class = "
                        + found.getName()
                        + " via name-hint (legacy)");
            } catch (Throwable ignored) {
            }
        }
        if (found == null) {
            SwapLog.i("VISION-BORROW anchor miss: request"
                    + " class (client-shape + raw shape"
                    + " + name-hint all failed)");
            throw new IllegalStateException(
                    "request class not resolvable");
        }
        reqClsCache = found;
        return found;
    }

    /** 客户端形状认请求类：实例方法（走类层级）的
     *  参数中带 caller 枚举（AGENT_CHAT +
     *  QUICKPASS_SUMMARY）的那个类型。参数个数
     *  1（chatStream）或 2（chat + Continuation）
     *  都认，请求参数恒在首位。 */
    private static Class<?> requestViaClientShape(
            Object client) {
        if (client == null) {
            return null;
        }
        return requestViaClientShape(client.getClass());
    }

    private static Class<?> requestViaClientShape(
            Class<?> clientCls) {
        if (clientCls == null) {
            return null;
        }
        for (Class<?> c = clientCls; c != null;
                c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if ((p.length == 1 || p.length == 2)
                        && SwapCore.hasCallerEnum(p[0])) {
                    return p[0];
                }
            }
        }
        return null;
    }

    /** 原始客户端类：api/impl 包名是非混淆死名
     *  （openai.j，与 AicyBorrow 同口径）；漂移时退
     *  回 chat/chatStream 续体类的 this$0 类型。 */
    private static Class<?> resolveRawClientClass(
            ClassLoader cl) {
        try {
            return Class.forName(
                    "com.flyme.agentos.llm.impl.openai.j",
                    false, cl);
        } catch (Throwable ignored) {
        }
        String[] contNames = {
                "com.flyme.agentos.llm.impl.openai"
                        + ".OpenAiCompatibleClient$chatStream$1",
                "com.flyme.agentos.llm.impl.openai"
                        + ".OpenAiCompatibleClient$chat$1",
        };
        for (String cn : contNames) {
            try {
                Class<?> cont = Class.forName(cn, false,
                        cl);
                Field f0 = cont.getDeclaredField("this$0");
                return f0.getType();
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    /** 消息类：结构主路——请求类同包 dex 扫描，按
     *  构造形状（首参枚举含 SYSTEM/USER、次参
     *  String）认（照 AicyBorrow package-scan）；
     *  旧名 d7.b0 末位提示腿。 */
    private static Class<?> resolveMessageClass(
            ClassLoader cl, Class<?> reqCls) {
        Class<?> cached = msgClsCache;
        if (cached != null) {
            return cached;
        }
        Class<?> found = null;
        for (Class<?> c : packageClasses(cl, reqCls)) {
            if (hasMessageShape(c)) {
                found = c;
                SwapLog.i("VISION-BORROW anchor ok:"
                        + " message class = " + c.getName()
                        + " via package-scan");
                break;
            }
        }
        if (found == null) {
            try {
                found = Class.forName("d7.b0", false, cl);
                SwapLog.i("VISION-BORROW anchor ok:"
                        + " message class = "
                        + found.getName()
                        + " via name-hint (legacy)");
            } catch (Throwable ignored) {
            }
        }
        if (found == null) {
            SwapLog.i("VISION-BORROW anchor miss: message"
                    + " class (package-scan + name-hint"
                    + " both failed)");
            return null;
        }
        msgClsCache = found;
        return found;
    }

    /** 消息类构造形状（照 AicyBorrow.hasMessageShape）：
     *  任一构造首参为含 SYSTEM/USER 常量的枚举、
     *  次参为 String。 */
    private static boolean hasMessageShape(Class<?> c) {
        try {
            for (Constructor<?> ctor
                    : c.getDeclaredConstructors()) {
                Class<?>[] pt = ctor.getParameterTypes();
                if (pt.length >= 2 && pt[0].isEnum()
                        && pt[1] == String.class) {
                    boolean sys = false, usr = false;
                    for (Object e : pt[0]
                            .getEnumConstants()) {
                        String n = ((Enum<?>) e).name();
                        if ("SYSTEM".equals(n)) {
                            sys = true;
                        }
                        if ("USER".equals(n)) {
                            usr = true;
                        }
                    }
                    if (sys && usr) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** 媒体 part 类：结构主路——请求类同包里构造
     *  形状为 (源类型, String, MediaOrigin) 的类
     *  （MediaOrigin 是非混淆 api 类、死锚点）；
     *  旧名 d7.C 末位提示腿。 */
    private static Class<?> resolveMediaClass(
            ClassLoader cl, Class<?> reqCls,
            Class<?> originCls) {
        Class<?> cached = mediaClsCache;
        if (cached != null) {
            return cached;
        }
        Class<?> found = null;
        for (Class<?> c : packageClasses(cl, reqCls)) {
            if (mediaSourceType(c, originCls) != null) {
                found = c;
                SwapLog.i("VISION-BORROW anchor ok: media"
                        + " class = " + c.getName()
                        + " via package-scan (ctor source,"
                        + " String, MediaOrigin)");
                break;
            }
        }
        if (found == null) {
            try {
                found = Class.forName("d7.C", false, cl);
                SwapLog.i("VISION-BORROW anchor ok: media"
                        + " class = " + found.getName()
                        + " via name-hint (legacy)");
            } catch (Throwable ignored) {
            }
        }
        if (found == null) {
            SwapLog.i("VISION-BORROW anchor miss: media"
                    + " class (package-scan ctor shape +"
                    + " name-hint both failed)");
            return null;
        }
        mediaClsCache = found;
        return found;
    }

    /** 媒体类的源参数类型：构造 (X, String,
     *  MediaOrigin) 里的 X；无此构造返回 null。 */
    private static Class<?> mediaSourceType(
            Class<?> mediaCls, Class<?> originCls) {
        if (mediaCls == null || originCls == null) {
            return null;
        }
        try {
            for (Constructor<?> ctor
                    : mediaCls.getDeclaredConstructors()) {
                Class<?>[] pt = ctor.getParameterTypes();
                if (pt.length == 3 && pt[1] == String.class
                        && pt[2] == originCls
                        && pt[0] != String.class) {
                    return pt[0];
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** DataUrl 源类：结构主路——媒体构造源类型在
     *  请求类同包里的实现中，带 @SerialName
     *  ("data_url") 死字符串锚点的那个；注解读不到
     *  时退回「(String) 单参构造 + 源类型可赋值 +
     *  恰好一个候选」的形状认；旧名 d7.M 末位提示
     *  腿。 */
    private static Class<?> resolveDataUrlClass(
            ClassLoader cl, Class<?> reqCls,
            Class<?> mediaCls) {
        Class<?> cached = dataUrlClsCache;
        if (cached != null) {
            return cached;
        }
        Class<?> originCls = null;
        try {
            originCls = Class.forName(
                    "com.flyme.agentos.llm.api.model"
                            + ".MediaOrigin",
                    false, cl);
        } catch (Throwable ignored) {
        }
        Class<?> srcType = mediaSourceType(mediaCls,
                originCls);
        Class<?> found = null;
        String via = null;
        if (srcType != null) {
            List<Class<?>> cands = new ArrayList<>();
            for (Class<?> c : packageClasses(cl, reqCls)) {
                if (c == mediaCls
                        || !srcType.isAssignableFrom(c)
                        || !hasStringCtor(c)) {
                    continue;
                }
                if ("data_url".equals(serialNameOf(c))) {
                    found = c;
                    via = "package-scan (@SerialName"
                            + " data_url)";
                    break;
                }
                cands.add(c);
            }
            if (found == null && cands.size() == 1) {
                found = cands.get(0);
                via = "package-scan (sole String-ctor"
                        + " source impl)";
            } else if (found == null && cands.size() > 1) {
                SwapLog.i("VISION-BORROW anchor miss:"
                        + " data_url class ambiguous — "
                        + cands.size() + " String-ctor"
                        + " source impls, none carrying"
                        + " @SerialName data_url");
            }
        } else {
            SwapLog.i("VISION-BORROW anchor miss:"
                    + " data_url source type (media ctor"
                    + " shape unreadable)");
        }
        if (found == null) {
            try {
                Class<?> hint = Class.forName("d7.M",
                        false, cl);
                if (srcType == null
                        || srcType.isAssignableFrom(hint)) {
                    found = hint;
                    via = "name-hint (legacy)";
                }
            } catch (Throwable ignored) {
            }
        }
        if (found == null) {
            SwapLog.i("VISION-BORROW anchor miss:"
                    + " data_url class (package-scan +"
                    + " name-hint both failed)");
            return null;
        }
        SwapLog.i("VISION-BORROW anchor ok: data_url"
                + " class = " + found.getName() + " via "
                + via);
        dataUrlClsCache = found;
        return found;
    }

    private static boolean hasStringCtor(Class<?> c) {
        try {
            for (Constructor<?> ctor
                    : c.getDeclaredConstructors()) {
                Class<?>[] pt = ctor.getParameterTypes();
                if (pt.length == 1
                        && pt[0] == String.class) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** 类上的 @SerialName 值（kotlinx 序列化死锚
     *  点）：注解类型名以 .SerialName 结尾、value()
     *  读字符串；读不到返回 null。 */
    private static String serialNameOf(Class<?> c) {
        try {
            for (java.lang.annotation.Annotation a
                    : c.getAnnotations()) {
                if (a.annotationType().getName()
                        .endsWith(".SerialName")) {
                    Object v = a.annotationType()
                            .getMethod("value").invoke(a);
                    if (v instanceof String) {
                        return (String) v;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 请求类同包的全部可加载类（dex 枚举 + 前缀
     *  过滤，照 AicyBorrow 的 enumerateClassNames /
     *  package-scan 口径）；按包名缓存一进程一份。
     *  枚举失败返回空表，各解析点自然落到提示腿 /
     *  miss 行。 */
    private static List<Class<?>> packageClasses(
            ClassLoader cl, Class<?> reqCls) {
        String pkg = reqCls == null
                || reqCls.getPackage() == null ? null
                : reqCls.getPackage().getName();
        if (pkg == null) {
            SwapLog.i("VISION-BORROW anchor miss:"
                    + " package-scan (request class has"
                    + " no package)");
            return new ArrayList<>();
        }
        List<Class<?>> cachedList = scanClassesCache;
        if (cachedList != null && pkg.equals(
                scanPkgCache)) {
            return cachedList;
        }
        List<Class<?>> out = new ArrayList<>();
        try {
            for (String name : enumerateClassNames(cl)) {
                if (!name.startsWith(pkg + ".")) {
                    continue;
                }
                try {
                    out.add(Class.forName(name, false,
                            cl));
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable t) {
            SwapLog.i("VISION-BORROW anchor miss:"
                    + " package-scan enumerate failed: "
                    + chain(t));
            return out;
        }
        scanPkgCache = pkg;
        scanClassesCache = out;
        SwapLog.i("VISION-BORROW package-scan: pkg="
                + pkg + " classes=" + out.size());
        return out;
    }

    /** 枚举宿主 dex 里的全部类名（pathList 反射，
     *  照 AicyBorrow.enumerateClassNames）。 */
    private static List<String> enumerateClassNames(
            ClassLoader cl) throws Exception {
        List<String> out = new ArrayList<>();
        Class<?> bdl = Class.forName(
                "dalvik.system.BaseDexClassLoader",
                false, cl);
        Field pathListF = bdl.getDeclaredField(
                "pathList");
        pathListF.setAccessible(true);
        Object pathList = pathListF.get(cl);
        Field elementsF = pathList.getClass()
                .getDeclaredField("dexElements");
        elementsF.setAccessible(true);
        Object[] elements = (Object[]) elementsF
                .get(pathList);
        for (Object el : elements) {
            if (el == null) {
                continue;
            }
            Field dfF = el.getClass().getDeclaredField(
                    "dexFile");
            dfF.setAccessible(true);
            Object df = dfF.get(el);
            if (df == null) {
                continue;
            }
            Method entriesM = df.getClass().getMethod(
                    "entries");
            @SuppressWarnings("unchecked")
            java.util.Enumeration<String> en =
                    (java.util.Enumeration<String>)
                            entriesM.invoke(df);
            while (en.hasMoreElements()) {
                out.add(en.nextElement());
            }
        }
        return out;
    }

    /** Message factories live on the message class's
     *  companion: try the static forwarders on the
     *  message class first, then the companion
     *  instance's own methods. v962: methods are
     *  located BY SIGNATURE (return = message class,
     *  params = sig), the legacy factory names
     *  ("d"/"g") only break ties; the companion field
     *  is located by shape — a static field whose
     *  type declares both factory signatures (the
     *  old type-name check is kept as a tie-break
     *  hint only). */
    private static Object callMsgFactory(ClassLoader cl,
            Class<?> msgCls, String name, Class<?>[] sig,
            Object[] args) throws Exception {
        Method sm = findFactoryMethod(msgCls, msgCls,
                name, sig, true);
        if (sm != null) {
            SwapLog.i("VISION-BORROW anchor ok: message"
                    + " factory " + sm.getName()
                    + " via static forwarder on "
                    + msgCls.getName());
            return sm.invoke(null, args);
        }
        Object companion = findCompanion(msgCls);
        if (companion == null) {
            SwapLog.i("VISION-BORROW anchor miss:"
                    + " message companion on "
                    + msgCls.getName());
            throw new IllegalStateException(
                    "message companion not found on "
                            + msgCls);
        }
        Method m = findFactoryMethod(
                companion.getClass(), msgCls, name, sig,
                false);
        if (m == null) {
            SwapLog.i("VISION-BORROW anchor miss:"
                    + " message factory sig on companion "
                    + companion.getClass().getName());
            throw new NoSuchMethodException(
                    "factory sig on companion "
                            + companion.getClass()
                                    .getName());
        }
        SwapLog.i("VISION-BORROW anchor ok: message"
                + " factory " + m.getName()
                + " via companion "
                + companion.getClass().getName());
        return m.invoke(companion, args);
    }

    /** Factory-shaped method on owner: return type =
     *  message class, params exactly sig. A method
     *  carrying the legacy name wins; otherwise the
     *  unique shape match. Static-ness filtered by
     *  the caller via wantStatic on the static pass
     *  (companion pass accepts any). */
    private static Method findFactoryMethod(
            Class<?> owner, Class<?> msgCls, String name,
            Class<?>[] sig, boolean wantStatic) {
        Method shapeMatch = null;
        for (Method m : owner.getMethods()) {
            if (m.getReturnType() != msgCls) {
                continue;
            }
            Class<?>[] p = m.getParameterTypes();
            if (p.length != sig.length) {
                continue;
            }
            boolean ok = true;
            for (int i = 0; i < p.length; i++) {
                if (p[i] != sig[i]) {
                    ok = false;
                    break;
                }
            }
            if (!ok) {
                continue;
            }
            if (wantStatic
                    && !Modifier.isStatic(
                            m.getModifiers())) {
                continue;
            }
            if (name.equals(m.getName())) {
                m.setAccessible(true);
                return m;
            }
            if (shapeMatch == null) {
                shapeMatch = m;
            }
        }
        if (shapeMatch != null) {
            shapeMatch.setAccessible(true);
        }
        return shapeMatch;
    }

    /** The companion instance: a static field of the
     *  message class whose type declares BOTH
     *  factory shapes ((String) and (String, List),
     *  both returning the message class). The old
     *  type-name shape (simple name "Z" / nested
     *  Companion) only orders candidates. */
    private static Object findCompanion(Class<?> msgCls) {
        Field best = null;
        int bestScore = -1;
        for (Field f : msgCls.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers())) {
                continue;
            }
            Class<?> t = f.getType();
            if (findFactoryMethod(t, msgCls, "d",
                    new Class<?>[]{String.class},
                    false) == null
                    || findFactoryMethod(t, msgCls, "g",
                            new Class<?>[]{String.class,
                                    List.class},
                            false) == null) {
                continue;
            }
            int score = 0;
            String tn = t.getName();
            if (tn.endsWith(".Z")
                    || tn.contains("$Companion")) {
                score = 2;
            } else if (tn.startsWith(
                    msgCls.getName() + "$")) {
                score = 1;
            }
            if (score > bestScore) {
                bestScore = score;
                best = f;
            }
        }
        if (best == null) {
            return null;
        }
        try {
            best.setAccessible(true);
            return best.get(null);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Object construct(Class<?> cls,
            Class<?>[] sig, Object[] args) throws Exception {
        // Exact signature first.
        try {
            Constructor<?> c = cls.getDeclaredConstructor(sig);
            c.setAccessible(true);
            return c.newInstance(args);
        } catch (NoSuchMethodException ignored) {
        }
        // Assignable match (the media source is passed as
        // its interface type in the real ctor).
        for (Constructor<?> c : cls.getDeclaredConstructors()) {
            Class<?>[] p = c.getParameterTypes();
            if (p.length != sig.length) {
                continue;
            }
            boolean ok = true;
            for (int i = 0; i < p.length; i++) {
                if (!p[i].isAssignableFrom(sig[i])) {
                    ok = false;
                    break;
                }
            }
            if (ok) {
                c.setAccessible(true);
                return c.newInstance(args);
            }
        }
        throw new NoSuchMethodException(
                cls.getName() + " ctor " + sig.length + " args");
    }

    /** ChatRequest via its primary ctor. v992: 槽位
     *  改按参数类型定位（旧版写死 23 参 + 下标 5/13/
     *  15/21/22，类一漂移就全断）：caller = 与传入
     *  caller 常量同型的枚举槽；messages/tools =
     *  第一/二个 List 槽；thinking = ThinkingMode
     *  槽；modalities = Set 槽；stream = boolean
     *  槽；temperature = (Float, Integer,
     *  ThinkingMode) 连续三元组里的 Float（两版布
     *  局实证），认不出退回第一个 Float 槽。候选排
     *  除以 int 开头的 mask 合成构造，优先参数最
     *  多者。Values mirror the tool's own
     *  construction (temperature 0.3, thinking OFF)
     *  except caller = VISION_ANALYZE. */
    private static Object buildRequest(Class<?> reqCls,
            List<Object> messages, Object caller,
            Object thinkingOff, Set<Object> modalities)
            throws Exception {
        Class<?> callerCls = caller == null ? null
                : caller.getClass();
        Constructor<?> best = null;
        Class<?>[] bestP = null;
        int bCaller = -1, bMsg = -1, bTools = -1,
                bThink = -1, bTemp = -1, bMod = -1,
                bBool = -1;
        for (Constructor<?> c : reqCls
                .getDeclaredConstructors()) {
            Class<?>[] p = c.getParameterTypes();
            if (p.length < 2 || p[0] == int.class) {
                continue;
            }
            int callerIdx = -1, msgIdx = -1, toolsIdx = -1,
                    thinkIdx = -1, tempIdx = -1, modIdx = -1,
                    boolIdx = -1;
            int listSeen = 0;
            for (int i = 0; i < p.length; i++) {
                if (callerCls != null
                        && (p[i] == callerCls
                                || (p[i].isEnum()
                                        && enumHasConst(
                                                p[i],
                                                "VISION_ANALYZE")
                                        && enumHasConst(
                                                p[i],
                                                "AGENT_CHAT")))) {
                    callerIdx = i;
                } else if (p[i].getName()
                        .contains("ThinkingMode")) {
                    thinkIdx = i;
                } else if (List.class
                        .isAssignableFrom(p[i])) {
                    if (listSeen == 0) {
                        msgIdx = i;
                    } else if (listSeen == 1) {
                        toolsIdx = i;
                    }
                    listSeen++;
                } else if (Set.class
                        .isAssignableFrom(p[i])) {
                    modIdx = i;
                } else if (p[i] == boolean.class
                        || p[i] == Boolean.class) {
                    boolIdx = i;
                }
            }
            // temperature: (Float, Integer,
            // ThinkingMode) 连续三元组优先。
            for (int i = 0; i + 2 < p.length; i++) {
                if ((p[i] == float.class
                        || p[i] == Float.class)
                        && (p[i + 1] == Integer.class
                                || p[i + 1] == int.class)
                        && p[i + 2].getName()
                                .contains("ThinkingMode")) {
                    tempIdx = i;
                    break;
                }
            }
            if (tempIdx < 0) {
                for (int i = 0; i < p.length; i++) {
                    if (p[i] == float.class
                            || p[i] == Float.class) {
                        tempIdx = i;
                        break;
                    }
                }
            }
            if (callerIdx < 0 || msgIdx < 0
                    || thinkIdx < 0) {
                continue;
            }
            if (best == null || p.length > bestP.length) {
                best = c;
                bestP = p;
                bCaller = callerIdx;
                bMsg = msgIdx;
                bTools = toolsIdx;
                bThink = thinkIdx;
                bTemp = tempIdx;
                bMod = modIdx;
                bBool = boolIdx;
            }
        }
        if (best == null) {
            throw new IllegalStateException(
                    "no primary-shaped ctor on " + reqCls);
        }
        best.setAccessible(true);
        Object[] a = new Object[bestP.length];
        a[bMsg] = messages;
        if (bTools >= 0) {
            a[bTools] = Collections.emptyList();
        }
        a[bCaller] = caller;
        if (bTemp >= 0) {
            a[bTemp] = Float.valueOf(0.3f);
        }
        a[bThink] = thinkingOff;
        if (bMod >= 0) {
            a[bMod] = modalities;
        }
        if (bBool >= 0) {
            a[bBool] = Boolean.FALSE;
        }
        SwapLog.i("VISION-BORROW build request via"
                + " primary-shape ctor params="
                + bestP.length + " on "
                + reqCls.getName());
        return best.newInstance(a);
    }

    private static Field callerFieldOf(Class<?> reqCls) {
        try {
            for (Field f : reqCls.getDeclaredFields()) {
                Class<?> t = f.getType();
                if (!t.isEnum()) {
                    continue;
                }
                boolean agent = false, vision = false;
                for (Object cst : t.getEnumConstants()) {
                    String n = ((Enum<?>) cst).name();
                    if ("AGENT_CHAT".equals(n)) {
                        agent = true;
                    }
                    if ("VISION_ANALYZE".equals(n)) {
                        vision = true;
                    }
                }
                if (agent && vision) {
                    f.setAccessible(true);
                    return f;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    // ------------------------------------------------------------------
    // Client resolution legs
    // ------------------------------------------------------------------

    /** binding.b(): the 0-arg method whose result can
     *  serve a (request, Continuation) chat call. */
    private static Object materialiseClient(Object binding) {
        try {
            for (Method m : binding.getClass()
                    .getDeclaredMethods()) {
                if (m.getParameterTypes().length != 0
                        || m.getReturnType() == void.class) {
                    continue;
                }
                Object v = null;
                try {
                    m.setAccessible(true);
                    v = m.invoke(binding);
                } catch (Throwable ignored) {
                }
                if (v != null && findChatMethod(v.getClass(),
                        null, null) != null) {
                    return v;
                }
            }
        } catch (Throwable t) {
            SwapLog.i("VISION-BORROW binding.b() failed: "
                    + chain(t));
        }
        return null;
    }

    /** router -> client. v962 结构化腿序：(1) 路由
     *  器实例字段里的绑定 Map——按 key 形状（枚举名
     *  IMAGE_ANALYSIS / 持有 ModelFunction=
     *  IMAGE_ANALYSIS 字段）认条目，值是 binding 就
     *  物化、是 client 就直用；(2) key + 路由器全部
     *  单参方法（类层级 + 接口）按参数可赋值形状试
     *  调，结果是 binding 物化 / 是 client 直用；
     *  (3) 旧 a7.i.a(a7.j) 接口默认法只作末位提示
     *  腿。 */
    private static Object clientViaRouter(ClassLoader cl,
            Object router) {
        try {
            Object viaMap = clientViaRouterMap(cl, router);
            if (viaMap != null) {
                SwapLog.i("VISION-BORROW anchor ok:"
                        + " router route via bindings map"
                        + " field");
                return viaMap;
            }
            Object key = imageAnalysisKey(cl, router);
            if (key == null) {
                SwapLog.i("VISION-BORROW anchor miss:"
                        + " router key (map field + key"
                        + " shape both failed)");
                return null;
            }
            for (Method m : routerMethods(router)) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length != 1
                        || !p[0].isAssignableFrom(
                                key.getClass())
                        || m.getReturnType() == void.class) {
                    continue;
                }
                try {
                    m.setAccessible(true);
                    Object out = m.invoke(router, key);
                    Object client = asClient(out);
                    if (client != null) {
                        SwapLog.i("VISION-BORROW anchor"
                                + " ok: router route via"
                                + " method "
                                + m.getName() + "("
                                + p[0].getSimpleName()
                                + ") on "
                                + m.getDeclaringClass()
                                        .getName());
                        return client;
                    }
                } catch (Throwable ignored) {
                }
            }
            // Hint leg (legacy): interface default
            // a7.i.a(a7.j key) -> client.
            try {
                Class<?> iCls = Class.forName("a7.i",
                        false, cl);
                Method a = iCls.getMethod("a",
                        Class.forName("a7.j", false, cl));
                Object client = a.invoke(router, key);
                if (client != null) {
                    SwapLog.i("VISION-BORROW anchor ok:"
                            + " router route via a7.i.a"
                            + " name-hint (legacy)");
                    return client;
                }
            } catch (Throwable t) {
                SwapLog.i("VISION-BORROW router.a(key)"
                        + " hint leg failed: " + chain(t));
            }
            SwapLog.i("VISION-BORROW anchor miss: router"
                    + " route (map + method shape +"
                    + " name-hint all failed)");
        } catch (Throwable t) {
            SwapLog.i("VISION-BORROW router leg failed: "
                    + chain(t));
        }
        return null;
    }

    /** 路由器绑定 Map 腿：扫路由器实例字段（类层
     *  级）找 Map，按 isImageAnalysisKey 认条目。 */
    private static Object clientViaRouterMap(
            ClassLoader cl, Object router) {
        for (Class<?> c = router.getClass(); c != null;
                c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())
                        || !Map.class.isAssignableFrom(
                                f.getType())) {
                    continue;
                }
                Object mapObj;
                try {
                    f.setAccessible(true);
                    mapObj = f.get(router);
                } catch (Throwable t) {
                    continue;
                }
                if (!(mapObj instanceof Map)) {
                    continue;
                }
                for (Map.Entry<?, ?> e
                        : ((Map<?, ?>) mapObj)
                                .entrySet()) {
                    if (!isImageAnalysisKey(cl,
                            e.getKey())) {
                        continue;
                    }
                    Object client = asClient(e.getValue());
                    if (client != null) {
                        if (visionKeyCache == null) {
                            visionKeyCache = e.getKey();
                        }
                        return client;
                    }
                }
            }
        }
        return null;
    }

    /** 路由结果归一：本身能当 client（有 chat /
     *  chatStream 形状）就直用；否则试 binding
     *  物化。 */
    private static Object asClient(Object out) {
        if (out == null) {
            return null;
        }
        if (findStreamMethod(out.getClass(), null) != null
                || findChatMethod(out.getClass(), null,
                        null) != null) {
            return out;
        }
        return materialiseClient(out);
    }

    /** 路由器的全部方法：类层级声明方法 + 接口方
     *  法（去重靠调用侧幂等试调）。 */
    private static List<Method> routerMethods(
            Object router) {
        List<Method> out = new ArrayList<>();
        for (Class<?> c = router.getClass(); c != null;
                c = c.getSuperclass()) {
            Collections.addAll(out,
                    c.getDeclaredMethods());
        }
        for (Class<?> i : allInterfaces(
                router.getClass())) {
            Collections.addAll(out, i.getMethods());
        }
        return out;
    }

    /** key 形状认：枚举常量名 IMAGE_ANALYSIS，或
     *  实例字段里持有 ModelFunction.IMAGE_ANALYSIS
     *  （core 包非混淆死锚点）。 */
    private static boolean isImageAnalysisKey(
            ClassLoader cl, Object key) {
        if (key == null) {
            return false;
        }
        if (key instanceof Enum
                && "IMAGE_ANALYSIS".equals(
                        ((Enum<?>) key).name())) {
            return true;
        }
        Object fn = modelFunctionImageAnalysis(cl);
        if (fn == null) {
            return false;
        }
        for (Class<?> c = key.getClass(); c != null;
                c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) {
                    continue;
                }
                try {
                    f.setAccessible(true);
                    if (f.get(key) == fn) {
                        return true;
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        return false;
    }

    private static Object modelFunctionImageAnalysis(
            ClassLoader cl) {
        try {
            Class<?> mfCls = Class.forName(
                    "com.flyme.agentos.core.ModelFunction",
                    false, cl);
            return enumConst(mfCls, "IMAGE_ANALYSIS");
        } catch (Throwable t) {
            return null;
        }
    }

    /** The ImageAnalysis binding key. v962 结构化
     *  腿序：(1) 路由器方法单参类型即 key 基型——扫
     *  dex 找其实现/子类中「静态自类型字段单例且
     *  过 isImageAnalysisKey 形状」的实例；(2) 同批
     *  候选类按 (ModelFunction, ModelClientKind)
     *  构造现造；(3) 旧名 a7.n 只作末位提示腿（静
     *  态自字段单例 / 同构造）。结果缓存。 */
    private static Object imageAnalysisKey(
            ClassLoader cl, Object router) {
        Object cached = visionKeyCache;
        if (cached != null) {
            return cached;
        }
        Object found = null;
        String via = null;
        try {
            // Candidate key classes: parameter types
            // of the router's 1-arg methods, plus the
            // classes assignable to them found in dex.
            Set<Class<?>> bases = new HashSet<>();
            if (router != null) {
                for (Method m : routerMethods(router)) {
                    Class<?>[] p = m.getParameterTypes();
                    if (p.length == 1
                            && !p[0].isPrimitive()
                            && p[0] != String.class
                            && !SwapCore.hasCallerEnum(
                                    p[0])) {
                        bases.add(p[0]);
                    }
                }
            }
            List<Class<?>> candClasses = new ArrayList<>();
            for (Class<?> b : bases) {
                candClasses.add(b);
            }
            if (!bases.isEmpty()) {
                try {
                    List<String> names =
                            enumerateClassNames(cl);
                    for (String name : names) {
                        Class<?> c;
                        try {
                            c = Class.forName(name,
                                    false, cl);
                        } catch (Throwable ignored) {
                            continue;
                        }
                        for (Class<?> b : bases) {
                            if (b.isAssignableFrom(c)
                                    && c != b) {
                                candClasses.add(c);
                                break;
                            }
                        }
                    }
                } catch (Throwable t) {
                    SwapLog.i("VISION-BORROW key dex"
                            + " scan failed: " + chain(t));
                }
            }
            // Leg 1: singleton instance of a candidate
            // class passing the key shape.
            for (Class<?> c : candClasses) {
                Object inst = staticSelfInstance(c);
                if (inst != null
                        && isImageAnalysisKey(cl, inst)) {
                    found = inst;
                    via = "dex-scan singleton "
                            + c.getName();
                    break;
                }
            }
            // Leg 2: construct via (ModelFunction,
            // ModelClientKind).
            if (found == null) {
                Class<?> kindCls = null;
                try {
                    kindCls = Class.forName(
                            "com.flyme.agentos.core"
                                    + ".ModelClientKind",
                            false, cl);
                } catch (Throwable ignored) {
                }
                Object fn = modelFunctionImageAnalysis(
                        cl);
                Object kind = kindCls == null ? null
                        : enumConst(kindCls, "LLM");
                if (fn != null && kind != null) {
                    for (Class<?> c : candClasses) {
                        try {
                            Constructor<?> ctor = c
                                    .getDeclaredConstructor(
                                            fn.getClass(),
                                            kindCls);
                            ctor.setAccessible(true);
                            found = ctor.newInstance(fn,
                                    kind);
                            via = "ctor (ModelFunction,"
                                    + " ModelClientKind) "
                                    + c.getName();
                            break;
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
        } catch (Throwable t) {
            SwapLog.i("VISION-BORROW key shape legs"
                    + " failed: " + chain(t));
        }
        if (found == null) {
            // Hint leg (legacy): a7.n by name.
            try {
                Class<?> nCls = Class.forName("a7.n",
                        false, cl);
                Object inst = staticSelfInstance(nCls);
                if (inst != null) {
                    found = inst;
                    via = "name-hint a7.n singleton";
                } else {
                    Class<?> mfCls = Class.forName(
                            "com.flyme.agentos.core"
                                    + ".ModelFunction",
                            false, cl);
                    Class<?> kindCls = Class.forName(
                            "com.flyme.agentos.core"
                                    + ".ModelClientKind",
                            false, cl);
                    Object fn = enumConst(mfCls,
                            "IMAGE_ANALYSIS");
                    Object kind = enumConst(kindCls,
                            "LLM");
                    if (fn != null && kind != null) {
                        Constructor<?> c = nCls
                                .getDeclaredConstructor(
                                        mfCls, kindCls);
                        c.setAccessible(true);
                        found = c.newInstance(fn, kind);
                        via = "name-hint a7.n ctor";
                    }
                }
            } catch (Throwable t) {
                SwapLog.i("VISION-BORROW key name-hint"
                        + " leg failed: " + chain(t));
            }
        }
        if (found == null) {
            SwapLog.i("VISION-BORROW anchor miss:"
                    + " ImageAnalysis key (singleton"
                    + " shape + ctor shape + name-hint"
                    + " all failed)");
            return null;
        }
        SwapLog.i("VISION-BORROW anchor ok:"
                + " ImageAnalysis key via " + via);
        visionKeyCache = found;
        return found;
    }

    /** 静态自类型字段单例（Kotlin object / 键单
     *  例的 INSTANCE 形态）：字段类型 == 类本身、
     *  静态、值非空。 */
    private static Object staticSelfInstance(
            Class<?> cls) {
        try {
            for (Field f : cls.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())
                        && f.getType() == cls) {
                    f.setAccessible(true);
                    Object v = f.get(null);
                    if (v != null) {
                        return v;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** The (request, Continuation) chat method on a
     *  client class — searched by shape, never by name.
     *  reqCls may be null (then any first param whose
     *  type carries the caller enum qualifies). */
    private static Method findChatMethod(Class<?> cls,
            Class<?> reqCls, ClassLoader cl) {
        Class<?> contCls = null;
        try {
            contCls = Class.forName(
                    "kotlin.coroutines.Continuation",
                    false, cl != null ? cl
                            : cls.getClassLoader());
        } catch (Throwable ignored) {
        }
        for (Class<?> c = cls; c != null;
                c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length != 2 || contCls == null
                        || !contCls.isAssignableFrom(p[1])) {
                    continue;
                }
                if (reqCls != null) {
                    if (p[0] == reqCls) {
                        m.setAccessible(true);
                        return m;
                    }
                } else if (SwapCore.hasCallerEnum(p[0])) {
                    m.setAccessible(true);
                    return m;
                }
            }
        }
        return null;
    }

    // ------------------------------------------------------------------
    // Streaming send (v0.34): chatStream + own collector.
    // Every continuation involved is created by HOST
    // machinery — module code never creates one
    // (v0.32/v0.33 evidence, see the class javadoc).
    // ------------------------------------------------------------------

    /** The Flow / FlowCollector pair, resolved
     *  structurally off a live flow instance (same
     *  discipline as ToolFix.resolveFlowShape). */
    private static final class FlowShape {
        Class<?> flowIface;
        Method collectM;
        Class<?> collectorIface;
        Method emitM;
    }

    private static FlowShape resolveFlowShape(
            Class<?> flowCls) {
        for (Class<?> iface : allInterfaces(flowCls)) {
            Method[] methods;
            try {
                methods = iface.getMethods();
            } catch (Throwable t) {
                continue;
            }
            for (Method m : methods) {
                Class<?>[] pt = m.getParameterTypes();
                if (pt.length != 2
                        || m.getReturnType() != Object.class
                        || !pt[0].isInterface()
                        || !pt[1].isInterface()) {
                    continue;
                }
                Method emit = findEmit(pt[0], pt[1]);
                if (emit == null) {
                    continue;
                }
                FlowShape s = new FlowShape();
                s.flowIface = iface;
                s.collectM = m;
                s.collectorIface = pt[0];
                s.emitM = emit;
                return s;
            }
        }
        return null;
    }

    private static Method findEmit(Class<?> collectorIface,
            Class<?> contType) {
        Method[] methods;
        try {
            methods = collectorIface.getMethods();
        } catch (Throwable t) {
            return null;
        }
        for (Method m : methods) {
            Class<?>[] pt = m.getParameterTypes();
            if (pt.length == 2 && pt[1] == contType
                    && m.getReturnType() == Object.class) {
                return m;
            }
        }
        return null;
    }

    private static Set<Class<?>> allInterfaces(
            Class<?> cls) {
        Set<Class<?>> out = new HashSet<>();
        Class<?> c = cls;
        while (c != null) {
            collectInterfaces(c, out);
            c = c.getSuperclass();
        }
        return out;
    }

    private static void collectInterfaces(Class<?> cls,
            Set<Class<?>> out) {
        for (Class<?> i : cls.getInterfaces()) {
            if (out.add(i)) {
                collectInterfaces(i, out);
            }
        }
    }

    private static Method findInstanceMethod(Object obj,
            Method ifaceM) {
        String name = ifaceM.getName();
        Class<?>[] pt = ifaceM.getParameterTypes();
        Class<?> c = obj.getClass();
        while (c != null) {
            try {
                Method m = c.getDeclaredMethod(name, pt);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
            }
            c = c.getSuperclass();
        }
        for (Class<?> i : allInterfaces(obj.getClass())) {
            try {
                Method m = i.getMethod(name, pt);
                m.setAccessible(true);
                return m;
            } catch (Throwable ignored) {
            }
        }
        try {
            ifaceM.setAccessible(true);
        } catch (Throwable ignored) {
        }
        return ifaceM;
    }

    /** The streaming (request) -> Flow method on a
     *  client class — by shape, mirroring Swap2's
     *  chatStream resolution: one parameter (the
     *  request class, or a type carrying the caller
     *  enum), interface-typed non-void return,
     *  "flow"-named return type preferred (the same
     *  class also carries a 1-arg describe method
     *  returning String — a class, not an interface —
     *  which the interface requirement excludes).
     *  Null when nothing qualifies. */
    private static Method findStreamMethod(Class<?> cls,
            Class<?> reqCls) {
        Method flowPref = null;
        Method anyCand = null;
        for (Class<?> c = cls; c != null;
                c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length != 1) {
                    continue;
                }
                if (reqCls != null ? p[0] != reqCls
                        : !SwapCore.hasCallerEnum(p[0])) {
                    continue;
                }
                Class<?> r = m.getReturnType();
                if (r == void.class || r.isPrimitive()
                        || !r.isInterface()) {
                    continue;
                }
                if (r.getName().contains("flow")) {
                    if (flowPref == null) {
                        flowPref = m;
                    }
                } else if (anyCand == null) {
                    anyCand = m;
                }
            }
        }
        Method m = flowPref != null ? flowPref : anyCand;
        if (m != null) {
            m.setAccessible(true);
        }
        return m;
    }

    /** Collects streamed chunks: the first chunk's
     *  field shape is dumped verbatim; every String
     *  field's values are appended into a per-field
     *  buffer so the content field can be picked by
     *  behaviour at the end (the multimodal stream's
     *  chunk class is the chat ChatChunk on every build
     *  seen, but no field letter is trusted). */
    private static final class StreamSink {
        int chunks;
        private boolean shapeLogged;
        private final Map<Field, StringBuilder> buffers =
                new LinkedHashMap<>();
        private final Map<Field, String> firstValues =
                new HashMap<>();
        private final Set<Field> varied = new HashSet<>();

        synchronized void onChunk(Object chunk) {
            chunks++;
            List<Field> fields = instanceFields(
                    chunk.getClass());
            if (!shapeLogged) {
                shapeLogged = true;
                SwapLog.i("VISION-BORROW chunk shape: "
                        + shapeOf(chunk, fields));
            }
            for (Field f : fields) {
                if (f.getType() != String.class) {
                    continue;
                }
                String v;
                try {
                    f.setAccessible(true);
                    v = (String) f.get(chunk);
                } catch (Throwable t) {
                    continue;
                }
                if (v == null || v.length() == 0) {
                    continue;
                }
                StringBuilder sb = buffers.get(f);
                if (sb == null) {
                    sb = new StringBuilder();
                    buffers.put(f, sb);
                }
                sb.append(v);
                if (!firstValues.containsKey(f)) {
                    firstValues.put(f, v);
                } else if (!firstValues.get(f).equals(v)) {
                    varied.add(f);
                }
            }
        }

        /** Pick the content buffer: (1) one mentioning
         *  the test text; (2) field "a" — SwapClient's
         *  probe-verified ChatChunk content field;
         *  (3) the longest buffer whose values varied
         *  across chunks (content streams deltas,
         *  metadata repeats verbatim); (4) the longest
         *  buffer. The pick and every candidate's length
         *  are logged. */
        synchronized String assemble() {
            if (buffers.isEmpty()) {
                SwapLog.i("VISION-BORROW content pick: no"
                        + " String field carried text in "
                        + chunks + " chunk(s)");
                return null;
            }
            StringBuilder cand = new StringBuilder();
            Field chosen = null;
            String text = null;
            for (Map.Entry<Field, StringBuilder> e
                    : buffers.entrySet()) {
                if (cand.length() > 0) {
                    cand.append(", ");
                }
                cand.append(e.getKey().getName()).append('=')
                        .append(e.getValue().length());
                String s = e.getValue().toString();
                if (text == null && (s.contains("测试")
                        || s.contains("123"))) {
                    chosen = e.getKey();
                    text = s;
                }
            }
            if (chosen == null) {
                for (Map.Entry<Field, StringBuilder> e
                        : buffers.entrySet()) {
                    if ("a".equals(e.getKey().getName())) {
                        chosen = e.getKey();
                        text = e.getValue().toString();
                        break;
                    }
                }
            }
            if (chosen == null) {
                int best = -1;
                for (Map.Entry<Field, StringBuilder> e
                        : buffers.entrySet()) {
                    if (varied.contains(e.getKey())
                            && e.getValue().length() > best) {
                        best = e.getValue().length();
                        chosen = e.getKey();
                        text = e.getValue().toString();
                    }
                }
            }
            if (chosen == null) {
                int best = -1;
                for (Map.Entry<Field, StringBuilder> e
                        : buffers.entrySet()) {
                    if (e.getValue().length() > best) {
                        best = e.getValue().length();
                        chosen = e.getKey();
                        text = e.getValue().toString();
                    }
                }
            }
            SwapLog.i("VISION-BORROW content pick: field="
                    + (chosen == null ? "none"
                            : chosen.getName())
                    + " len=" + (text == null ? 0
                            : text.length())
                    + " chunks=" + chunks
                    + " candidates=[" + cand + "]");
            return text;
        }
    }

    private static List<Field> instanceFields(
            Class<?> cls) {
        List<Field> out = new ArrayList<>();
        Class<?> c = cls;
        while (c != null && c != Object.class) {
            for (Field f : c.getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers())) {
                    out.add(f);
                }
            }
            c = c.getSuperclass();
        }
        return out;
    }

    /** One-line field shape of a chunk:
     *  name:type(summary) per instance field. */
    private static String shapeOf(Object chunk,
            List<Field> fields) {
        StringBuilder sb = new StringBuilder();
        sb.append("class=")
                .append(chunk.getClass().getName())
                .append(" fields=[");
        boolean firstF = true;
        for (Field f : fields) {
            if (!firstF) {
                sb.append(", ");
            }
            firstF = false;
            sb.append(f.getName()).append(':')
                    .append(f.getType().getSimpleName());
            try {
                f.setAccessible(true);
                Object v = f.get(chunk);
                if (v == null) {
                    sb.append("(null)");
                } else if (v instanceof String) {
                    String s = (String) v;
                    sb.append("(len=").append(s.length())
                            .append(" \"")
                            .append(head(s, 24))
                            .append("\")");
                } else if (v instanceof List) {
                    sb.append("(size=")
                            .append(((List<?>) v).size())
                            .append(')');
                } else if (v instanceof Boolean
                        || v instanceof Number) {
                    sb.append('(').append(v).append(')');
                } else {
                    sb.append('(')
                            .append(v.getClass()
                                    .getSimpleName())
                            .append(')');
                }
            } catch (Throwable t) {
                sb.append("(unreadable)");
            }
            if (sb.length() > 700) {
                sb.append(", …");
                break;
            }
        }
        sb.append(']');
        return sb.toString();
    }

    /** FlowCollector proxy: emit() feeds the sink and
     *  completes synchronously with the host's Unit —
     *  the continuation handed in by host machinery is
     *  never touched (we never suspend). */
    private static final class CollectorHandler
            implements InvocationHandler {
        private final StreamSink sink;
        private final FlowShape shape;
        private final Object unit;

        CollectorHandler(StreamSink sink, FlowShape shape,
                Object unit) {
            this.sink = sink;
            this.shape = shape;
            this.unit = unit;
        }

        @Override
        public Object invoke(Object proxy, Method method,
                Object[] args) throws Throwable {
            if (isEmit(method)) {
                sink.onChunk(args[0]);
                return unit;
            }
            if ("toString".equals(method.getName())) {
                return "VisionCollector";
            }
            if ("hashCode".equals(method.getName())) {
                return System.identityHashCode(proxy);
            }
            if ("equals".equals(method.getName())) {
                return proxy == (args == null ? null
                        : args[0]);
            }
            return null;
        }

        private boolean isEmit(Method method) {
            Class<?>[] a = method.getParameterTypes();
            Class<?>[] b = shape.emitM.getParameterTypes();
            return a.length == 2 && b.length == 2
                    && a[1] == b[1]
                    && method.getName()
                            .equals(shape.emitM.getName());
        }
    }

    /** The completion handed to the stream driver: a
     *  plain kotlin.coroutines.Continuation PROXY (the
     *  interface may be proxied; only a method whose
     *  parameter TYPE is ContinuationImpl rejects
     *  proxies — v0.32). getContext returns the host's
     *  EmptyCoroutineContext; the first resumeWith
     *  records the raw outcome (the value itself on
     *  success, a Result$Failure on failure) and drops
     *  the latch the experiment thread waits on. */
    private static final class CompletionHandler
            implements InvocationHandler {
        private final Object emptyCtx;
        private final CountDownLatch done;
        final Object[] outcome = new Object[1];
        private boolean fired;

        CompletionHandler(Object emptyCtx,
                CountDownLatch done) {
            this.emptyCtx = emptyCtx;
            this.done = done;
        }

        @Override
        public Object invoke(Object proxy, Method method,
                Object[] args) {
            String name = method.getName();
            if ("getContext".equals(name)) {
                return emptyCtx;
            }
            if ("resumeWith".equals(name)) {
                synchronized (this) {
                    if (!fired) {
                        fired = true;
                        outcome[0] = args == null ? null
                                : args[0];
                    }
                }
                done.countDown();
                return null;
            }
            if ("toString".equals(name)) {
                return "VisionStreamCompletion";
            }
            if ("hashCode".equals(name)) {
                return System.identityHashCode(proxy);
            }
            if ("equals".equals(name)) {
                return proxy == (args == null ? null
                        : args[0]);
            }
            return null;
        }
    }

    // ------------------------------------------------------------------
    // StreamDriver loading (v0.35). The driver class is
    // dexed ALONE at build time and bundled in our own
    // APK as assets/stream_driver.bin; at runtime the
    // bytes are defined through an
    // InMemoryDexClassLoader whose parent is the HOST
    // classloader, so the driver's kotlin supertypes
    // resolve to the host's stdlib copies — never
    // through the module's own loader (v0.33's
    // NoClassDefFoundError). The defined class is
    // cached per process; defining twice would yield a
    // second, distinct Class and is never attempted.
    // ------------------------------------------------------------------

    private static final String DRIVER_CLASS_NAME =
            "com.kai.probe.driver.StreamDriver";
    private static final String DRIVER_ASSET =
            "assets/stream_driver.bin";
    private static volatile Class<?> driverClass;

    private static Class<?> loadDriverClass(
            ClassLoader hostCl) {
        Class<?> cached = driverClass;
        if (cached != null) {
            return cached;
        }
        synchronized (AicyVision.class) {
            if (driverClass != null) {
                return driverClass;
            }
            byte[] bytes = readDriverBytes();
            if (bytes == null) {
                return null;
            }
            try {
                Class<?> idclCls = Class.forName(
                        "dalvik.system"
                                + ".InMemoryDexClassLoader");
                Constructor<?> ctor = idclCls
                        .getConstructor(
                                java.nio.ByteBuffer.class,
                                ClassLoader.class);
                Object loader = ctor.newInstance(
                        java.nio.ByteBuffer.wrap(bytes),
                        hostCl);
                Class<?> cls = (Class<?>) idclCls
                        .getMethod("loadClass",
                                String.class)
                        .invoke(loader, DRIVER_CLASS_NAME);
                driverClass = cls;
                SwapLog.i("VISION-BORROW stream: driver"
                        + " defined in host loader: "
                        + cls.getName()
                        + " (InMemoryDexClassLoader,"
                        + " parent=host)");
                return cls;
            } catch (Throwable t) {
                SwapLog.i("VISION-BORROW stream: driver"
                        + " define failed: " + chain(t));
                return null;
            }
        }
    }

    /** The driver bytes out of our own installed APK.
     *  Route 1: PackageManager (via the current
     *  application) -> our sourceDir -> zip entry.
     *  Route 2: this class's CodeSource location, when
     *  it names a readable file. Every failed route is
     *  logged with its reason; null means both failed
     *  (already logged). */
    private static byte[] readDriverBytes() {
        try {
            Object app = Class.forName(
                    "android.app.ActivityThread")
                    .getMethod("currentApplication")
                    .invoke(null);
            if (app == null) {
                SwapLog.i("VISION-BORROW stream: driver"
                        + " bytes route=PackageManager"
                        + " failed: no current"
                        + " application");
            } else {
                Object pm = app.getClass()
                        .getMethod("getPackageManager")
                        .invoke(app);
                Object ai = pm.getClass().getMethod(
                        "getApplicationInfo",
                        String.class, int.class)
                        .invoke(pm,
                                "com.chenan.flymebobo",
                                0);
                String apk = (String) ai.getClass()
                        .getField("sourceDir").get(ai);
                byte[] b = readZipEntry(apk,
                        DRIVER_ASSET);
                if (b != null) {
                    SwapLog.i("VISION-BORROW stream: driver"
                            + " bytes=" + b.length
                            + " via own-APK assets"
                            + " (route=PackageManager "
                            + apk + ")");
                    return b;
                }
                SwapLog.i("VISION-BORROW stream: driver"
                        + " bytes route=PackageManager"
                        + " failed: entry " + DRIVER_ASSET
                        + " missing in " + apk);
            }
        } catch (Throwable t) {
            SwapLog.i("VISION-BORROW stream: driver bytes"
                    + " route=PackageManager failed: "
                    + chain(t));
        }
        try {
            java.security.CodeSource cs = AicyVision
                    .class.getProtectionDomain()
                    .getCodeSource();
            java.net.URL loc = cs == null ? null
                    : cs.getLocation();
            String path = loc == null ? null
                    : loc.getPath();
            if (path != null
                    && new File(path).isFile()) {
                byte[] b = readZipEntry(path,
                        DRIVER_ASSET);
                if (b != null) {
                    SwapLog.i("VISION-BORROW stream: driver"
                            + " bytes=" + b.length
                            + " via own-APK assets"
                            + " (route=CodeSource "
                            + path + ")");
                    return b;
                }
            }
            SwapLog.i("VISION-BORROW stream: driver bytes"
                    + " route=CodeSource failed:"
                    + " location=" + path);
        } catch (Throwable t) {
            SwapLog.i("VISION-BORROW stream: driver bytes"
                    + " route=CodeSource failed: "
                    + chain(t));
        }
        return null;
    }

    private static byte[] readZipEntry(String zipPath,
            String entryName) {
        java.util.zip.ZipFile zf = null;
        try {
            zf = new java.util.zip.ZipFile(
                    new File(zipPath));
            java.util.zip.ZipEntry e =
                    zf.getEntry(entryName);
            if (e == null) {
                return null;
            }
            java.io.InputStream in =
                    zf.getInputStream(e);
            ByteArrayOutputStream bos =
                    new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            in.close();
            return bos.toByteArray();
        } catch (Throwable t) {
            return null;
        } finally {
            if (zf != null) {
                try {
                    zf.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /**
     * Collect the flow to completion. Returns null on
     * success, or an error string for the FAIL line.
     * v0.35 drive: StreamDriver — a hand-written
     * suspend-lambda state machine defined into the
     * HOST loader domain from bundled dex bytes (see
     * loadDriverClass) — runs the single suspension
     * point at flow.collect. Module code creates the
     * running machine via IntrinsicsKt
     * .createCoroutineUnintercepted(driverTemplate,
     * Unit, completionProxy) and starts it with
     * resumeWith(Unit) on a daemon thread, then waits
     * on the completion proxy's latch (150s cap, as
     * before; the HTTP layer's own timeouts sit well
     * below it). No kotlinx type is touched anywhere.
     */
    private static String streamCollect(
            final ClassLoader cl, final Object flow,
            StreamSink sink) {
        FlowShape shape = resolveFlowShape(flow.getClass());
        if (shape == null) {
            return "MISS: no collect-shaped Flow interface"
                    + " on " + flow.getClass().getName();
        }
        final Object unit;
        final Object emptyCtx;
        final Class<?> contIface;
        final Class<?> fn2Cls;
        try {
            unit = Class.forName("kotlin.Unit", false, cl)
                    .getField("INSTANCE").get(null);
            emptyCtx = Class.forName(
                    "kotlin.coroutines"
                            + ".EmptyCoroutineContext",
                    false, cl).getField("INSTANCE")
                    .get(null);
            contIface = Class.forName(
                    "kotlin.coroutines.Continuation",
                    false, cl);
            fn2Cls = Class.forName(
                    "kotlin.jvm.functions.Function2",
                    false, cl);
        } catch (Throwable t) {
            return "MISS: host kotlin types unresolved: "
                    + chain(t);
        }
        final Object collector;
        try {
            collector = Proxy.newProxyInstance(cl,
                    new Class<?>[]{shape.collectorIface},
                    new CollectorHandler(sink, shape,
                            unit));
        } catch (Throwable t) {
            return "MISS: collector proxy creation"
                    + " failed: " + chain(t);
        }
        Class<?> driverCls = loadDriverClass(cl);
        if (driverCls == null) {
            return "MISS: stream driver unavailable"
                    + " (bytes/define failure logged"
                    + " above)";
        }
        final CountDownLatch done = new CountDownLatch(1);
        final CompletionHandler completion =
                new CompletionHandler(emptyCtx, done);
        final Object machine;
        final Method resumeWithM;
        try {
            Object completionProxy =
                    Proxy.newProxyInstance(cl,
                            new Class<?>[]{contIface},
                            completion);
            Object template = driverCls
                    .getConstructor(contIface)
                    .newInstance(completionProxy);
            driverCls.getField("flow")
                    .set(template, flow);
            driverCls.getField("collector")
                    .set(template, collector);
            driverCls.getField("collectMethod")
                    .set(template,
                            findInstanceMethod(flow,
                                    shape.collectM));
            Class<?> intrCls = Class.forName(
                    "kotlin.coroutines.intrinsics"
                            + ".IntrinsicsKt",
                    false, cl);
            Method createM = intrCls.getMethod(
                    "createCoroutineUnintercepted",
                    fn2Cls, Object.class, contIface);
            machine = createM.invoke(null, template, unit,
                    completionProxy);
            if (machine == null) {
                return "MISS:"
                        + " createCoroutineUnintercepted"
                        + " returned null";
            }
            resumeWithM = machine.getClass()
                    .getMethod("resumeWith", Object.class);
        } catch (Throwable t) {
            return "MISS: stream driver setup failed: "
                    + chain(t);
        }
        SwapLog.i("VISION-BORROW stream: flow="
                + shape.flowIface.getName()
                + " collector="
                + shape.collectorIface.getName()
                + " — collecting via StreamDriver in"
                + " host loader"
                + " (createCoroutineUnintercepted)");
        final Throwable[] driveError = new Throwable[1];
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    resumeWithM.invoke(machine, unit);
                } catch (Throwable e) {
                    Throwable cause = e instanceof
                            InvocationTargetException
                            ? ((InvocationTargetException) e)
                                    .getCause()
                            : null;
                    driveError[0] = cause != null ? cause
                            : e;
                    done.countDown();
                }
            }
        }, "probe-vision-drive");
        t.setDaemon(true);
        t.start();
        try {
            if (!done.await(150, TimeUnit.SECONDS)) {
                return "stream did not complete within"
                        + " 150s (chunks so far: "
                        + sink.chunks + ")";
            }
        } catch (InterruptedException e) {
            return "interrupted while collecting";
        }
        if (driveError[0] != null) {
            return "stream failed: "
                    + chain(driveError[0]);
        }
        Throwable ex = AgentSwapConfig.resultException(cl,
                completion.outcome[0]);
        if (ex != null) {
            return "stream failed: " + chain(ex);
        }
        return null;
    }

    // ------------------------------------------------------------------
    // Small utilities
    // ------------------------------------------------------------------

    private static Object enumConst(Class<?> enumCls,
            String name) {
        try {
            for (Object c : enumCls.getEnumConstants()) {
                if (name.equals(((Enum<?>) c).name())) {
                    return c;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean enumHasConst(Class<?> enumCls,
            String name) {
        return enumConst(enumCls, name) != null;
    }

    private static String nameOf(Object enumVal) {
        return enumVal instanceof Enum
                ? ((Enum<?>) enumVal).name()
                : String.valueOf(enumVal);
    }

    private static String head(String s, int cap) {
        if (s == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder();
        int n = Math.min(s.length(), cap);
        for (int i = 0; i < n; i++) {
            char ch = s.charAt(i);
            if (ch == '\n') {
                sb.append("\\n");
            } else if (ch == '\r') {
                sb.append("\\r");
            } else if (ch < 0x20) {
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

    private static String chain(Throwable t) {
        StringBuilder sb = new StringBuilder();
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (sb.length() > 0) {
                sb.append(" <- ");
            }
            sb.append(c.getClass().getSimpleName());
            String m = c.getMessage();
            if (m != null) {
                sb.append(": ").append(m);
            }
            if (c.getCause() == c) {
                break;
            }
        }
        return sb.toString();
    }
}
