package com.chenan.flymebobo;

import java.io.ByteArrayOutputStream;
import java.io.FileOutputStream;
import java.io.FilterOutputStream;
import java.io.OutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * v0.19 — 「换供血」 redone, Bridge-style (see
 * ~/workspace/aicy/BRIDGE-RECON.md). v0.18 hand-rolled the
 * whole stream (own HTTP POST, own SSE parsing, own
 * ChatChunk assembly) and died silently on the new Aicy
 * build when its reflective reads of ChatRequest (d7.i)
 * fields missed. v0.19 touches NO stream and reads NO
 * request field except caller:
 *
 *   When a chatStream / chat call arrives at Aicy's native
 *   OpenAiCompatibleClient (openai.j) with caller ==
 *   AGENT_CHAT, the call is FORKED to a twin instance of
 *   the very same client class, built by us with:
 *     - a config (openai.k) whose provider is
 *       "openai-compatible", endpoint is wei's base URL and
 *       apiKey / model are wei's (everything else copied
 *       from the original client's config);
 *     - a freshly built, clean Ktor HttpClient (fresh
 *       config object: no BizAuth plugin, no Meizu
 *       interceptors, redirects off at Ktor level and at
 *       OkHttp builder level, generous transport timeouts);
 *     - a private streaming-client holder (openai.e)
 *       pre-seeded with another clean client, so the shared
 *       holder of the original client is never touched.
 *   Aicy's own client code then does ALL the protocol work
 *   (request JSON, SSE parsing, tool_calls stitching,
 *   ChatChunk assembly, reasoning) exactly as in the
 *   Bridge module — we never see a byte of the stream.
 *
 * WHY NOT the pure Bridge three-layer swap (routing
 * profile rewrite + constructor config swap)? Source-level
 * fact of THIS Aicy build (flymebobo's AicyBorrow.java):
 * the borrow CAPTURES the official CHAT binding's client
 * (routing.k over binding l, ModelFunction.CHAT) — Agent
 * and borrow share ONE openai.j delegate instance.
 * Rewriting the CHAT profile or that instance's config
 * would reroute the borrow too (it would burn wei's key
 * and break the free channel). Caller identity exists
 * only per-request (ChatRequest.caller), never at binding
 * resolution time, so the fork is per-request. The routing
 * layer is still hooked, but log-only (observatory): it
 * records which profile each function resolves to, as
 * evidence, and rewrites nothing.
 *
 * SOURCE DISCIPLINE (hard rule, wei 2026-12-02): only
 * caller == AGENT_CHAT is forked. QUICKPASS_SUMMARY (the
 * borrow) and every other / null caller pass through
 * untouched; any frame from com.chenan.flymebobo on the
 * stack forces "borrow". The caller field is located
 * STRUCTURALLY (the enum-typed request field whose enum
 * declares both AGENT_CHAT and QUICKPASS_SUMMARY; "f" is
 * only a fallback) and a failed read classifies as
 * unknown -> passthrough. No other ChatRequest field is
 * read anywhere in v0.19.
 *
 * LOGGING DISCIPLINE (v0.19 requirement): every step of
 * the reroute chain logs a SWAP2 line BEFORE it can fail,
 * and every catch logs first, then fails open to the
 * original client. There is no silent path. After a fork,
 * a readback line prints the twin config's actual endpoint
 * host + model, so the device log distinguishes
 * "reroute in effect" from "sent but the server errored".
 *
 * TIER TRADE-OFF: Aicy's tiers (chat-lite / auto / deep)
 * all collapse onto the single configured model, exactly
 * as in Bridge. The observatory logs the original profile
 * id per function so the collapse is visible.
 *
 * Config (switch / key / model / base URL) is v0.18's,
 * unchanged: SwapClient.loadConfig (remote prefs /
 * XSharedPreferences / /sdcard/taskagent-probe-ai.json).
 * The key is never logged (length only).
 *
 * v0.20 — ONE fault fixed, everything else untouched:
 * the twin's streaming holder never got seeded on device
 * ("twin streaming holder failed:
 * InvocationTargetException -> twin keeps the original
 * holder"), so the twin streamed through the original
 * holder and the Agent answered 「该请求暂时无法处理」.
 * Root cause: the holder's factory field is declared as
 * FunctionReferenceImpl, which does not implement the
 * ctor's Function1 parameter type, so the field probes
 * missed it, a null factory went into the ctor, and its
 * non-null check threw. v0.20 dumps the holder's full
 * shape at resolve time, locates the factory field by a
 * cascade ending at its declared function-reference type,
 * scans the holder's lazy producer by return type, seeds
 * dual-path (real ctor + its own factory, else
 * allocate-and-write-fields) with FULL cause chains on
 * every failure, and adds a twin-stream readback line
 * (SWAP2 twin-stream client=clean|original).
 *
 * v0.21 — ONE fault fixed, everything else untouched:
 * on device, v0.20's pre-seed VERIFIED (the producer
 * served our clean client from the holder we built) yet
 * the twin still streamed original: the client ctor had
 * replaced our holder. Source-verified on 13.0.82
 * openai.j: the holder field is final, assigned once in
 * the ctor, and when the config timeouts differ from the
 * static default timeouts the ctor builds a FRESH holder
 * from the passed holder's factory — whose client comes
 * from the original factory. v0.21 therefore POST-seeds:
 * after the twin is built, our clean streaming client is
 * written into the holder the twin actually holds, and
 * every fork re-checks (and re-seeds if needed) before
 * delegating. Producer semantics source-verified on
 * openai.e: a() runs the factory ONLY when the client
 * field is null and otherwise serves the cached field
 * verbatim, so a post-seeded client sticks. The ctor is
 * the ONLY holder-assignment point in the client class —
 * no second rebuild point exists on the chatStream /
 * chat paths (chatStream$1 fetches the client via
 * holder.a() at collection time and never writes the
 * holder).
 *
 * v0.22 — EVIDENCE ONLY, no reroute change: the fork /
 * pre-seed / post-seed / passthrough logic above is
 * untouched. v0.21 verified clean on every internal
 * readback (post-seed a() -> clean, twin-stream
 * client=clean) yet the Agent still answered
 * 「该请求暂时无法处理」 — what was missing is WIRE
 * evidence: did the twin's request actually reach
 * SiliconFlow, and what came back? v0.22 taps the wire
 * at the OkHttp layer of the twin's OWN clean clients:
 * an application interceptor (OkHttp peekBody semantics:
 * the body is peeked, never consumed) added to the
 * OkHttp builder inside BuilderBlock, logging one
 * `SWAP2 twin http: <METHOD> <host><path> -> <status>`
 * line per request, the first ~600 chars of the body
 * for non-2xx, and the first ~200 chars for 2xx (the
 * first SSE chunk as arrival evidence). Headers are
 * never logged (the key appears nowhere; only body
 * text). The tap needs a FRESH engine (the builder
 * block only runs there); on device the fresh build
 * had silently degraded to the reused original engine
 * because R8 removed the engine config's no-arg ctor
 * (the concrete probe died on NoSuchMethodException).
 * v0.22 therefore instantiates the engine config by
 * allocateInstance when the ctor is absent and clones
 * the remaining field defaults from the ORIGINAL
 * engine's own config object — the fresh-engine path
 * buildCleanClient always intended. When even that
 * fails and the engine is reused, an explicit
 * no-wire-tap line is logged per client so the absence
 * of http lines in the log is self-explaining.
 *
 * v0.23 — EVIDENCE ONLY again, the tap hardened (the
 * reroute above is byte-identical): on device the tap
 * caught the request leaving for SiliconFlow and the
 * status WAS in the log — 400, buried at the end of a
 * ~700-char line because describe() had degraded to
 * the request's full toString(). v0.23 makes the main
 * line short and greppable and adds the proceed
 * duration to it (`-> 400 (proceed NNNms)` — the "5 ms"
 * gap in the v0.22 log was between two of our own
 * lines, not a wire round trip); resolves the status
 * by accessor name, then shape, then field, logging
 * the winning route and, on total failure, the
 * response class's method summary instead of going
 * silent; dumps the head of the request body (chat
 * path only) via RequestBody.writeTo into a fresh
 * okio Buffer — one-shot bodies are refused, never
 * consumed for evidence; and reads a non-2xx body by
 * peekBody, else by cloning the response body's
 * buffered source and reading the clone's prefix,
 * else an explicit unreadable line. What SiliconFlow
 * objected to in the 400 should now be on the record.
 *
 * v0.24 — EVIDENCE ONLY once more (reroute still
 * byte-identical). The v0.23 device run confirmed the
 * 400 with a real 315 ms proceed, but BOTH bodies
 * stayed invisible. (1) The request body dump never
 * printed a single line — not even a skipped/failed
 * one. Root cause: the dump hung entirely on the
 * descriptive path string. hostPath() missed on this
 * fork's Request (no 0-arg String accessor returns
 * the raw URL; the URL-object shape probe missed
 * too), hp stayed "?", the chatPath gate was false,
 * and BOTH dump attempts were skipped silently —
 * compounding it, tryDumpRequestBody's pre-proceed
 * pass returned false WITHOUT logging for four
 * branches, betting on a last-chance pass the failed
 * gate had already disabled. v0.24: hostPath gains
 * field and toString-embedded-URL fallback routes;
 * an unresolved path now attempts the dump anyway
 * and logs the gate decision (the tap only sits on
 * the twin's own clients, whose only endpoint is
 * chat completions); a resolved non-chat path logs
 * its skip; and every branch of the dump logs in
 * both passes (the one retryable branch — okio
 * Buffer class unresolved — logs a deferred line
 * pre-proceed and the definitive line after).
 * (2) The error body stayed unreadable: this fork
 * changed BOTH the peekBody shape and the buffer
 * clone shape (`no clone-shaped method on buffer
 * fi.k`). v0.24 reads a non-2xx body by DIRECT
 * CONSUME first — a 0-arg bytes/string-shaped
 * whole-read accessor on the body itself (an error
 * body is discarded or error-read by the real
 * client anyway, so consuming it is safe); peek /
 * clone stay as fallbacks; and if the body is a
 * streaming type with no whole-read shape, the
 * source is asked to buffer 8192 bytes and the
 * prefix is hard-read from its buffer (fi.k): the
 * buffer's field/method shape is dumped to the log
 * and the prefix is taken from a live-buffer read,
 * a byte[] field, or one hop down a segment field's
 * byte[]. 2xx streams are still only peeked, never
 * consumed.
 *
 * v0.25 — THE 400 FIX (reroute / fork / seeding /
 * WireTap untouched): the evidence chain closed on
 * the request payload. Source-verified on 13.0.82:
 * Aicy's chat request JSON carries TEN Meizu-private
 * top-level keys (tier_id, request_id, caller,
 * session_id, chat_turn, loop_turn, catalog_version,
 * catalog_md5, app_version, message_id — a fully
 * loaded Agent request has basically all of them),
 * while messages / tools are standard-shaped and the
 * very same key + endpoint works from flymebobo's
 * direct BYOK path. The private keys are therefore
 * the prime 400 suspect. All chat requests leave
 * through ONE serializer method (13.0.82 shape:
 * (OutputStream, request, boolean), a hand-written
 * JSON writer; ProbeEntry locates it structurally on
 * the running build and hooks it — not found ->
 * SWAP2 MISS and no cleaning is installed at all).
 * The hook engages ONLY when the swap switch is on
 * AND the request classifies as the Agent (caller ==
 * AGENT_CHAT, via the same classify2 as the fork —
 * borrow stack rule included): it swaps the stream
 * for a buffering wrapper, lets the original method
 * write into the buffer, then strips the ten keys at
 * depth 1 of the JSON text (a string- and nesting-
 * aware scanner, no regex; kept members are re-emitted
 * as their original spans joined by the original
 * separator text, so every other byte is identical)
 * and writes the result to the real stream. Borrow
 * (QUICKPASS_SUMMARY) and every other request are
 * never wrapped — the Meizu server wants those keys.
 * Every clean logs `SWAP2 clean: stripped [keys]
 * model <old>-><new> bytes <before>-><after>` (the
 * model segment reads `model absent` when the request
 * carried no model member); any failure writes the
 * ORIGINAL bytes and logs a FAIL line (fail-open, as
 * everywhere in Swap2).
 * v0.27: offline inspection of the v0.26 dump found
 * the real 400 cause — the serializer prefers the
 * REQUEST's own model over the client config model,
 * so the wire carried Meizu catalog names SiliconFlow
 * does not host (the lite tier's request said
 * qwen3.8-flash; the deep tier's said
 * deepseek-v4-pro-ga-260813). The clean now also
 * rewrites the top-level `model` value to the
 * configured swap model, and strips the thinking
 * parameter group (thinking / reasoning_effort /
 * enable_thinking / thinking_budget): the serializer
 * derived those from the ORIGINAL model name, so
 * they no longer apply once the model is swapped.
 * repeat_penalty / top_k / min_p still stay.
 * v0.29: a second supply mode, "free" (Config.mode).
 * When the switch is on and mode == free, AGENT_CHAT
 * requests are NOT forked and NOT cleaned — the fork
 * entry points flip the request's caller field to
 * QUICKPASS_SUMMARY (tryFreeFlip) and return
 * passthrough, so the original client/flow carries
 * the mutated request to Aicy's own gateway.
 * Hypothesis: the gateway splits the capped Agent
 * road from the free quickpass road by caller; if so
 * the flipped request lands in the free pool — no
 * user key, no Agent daily cap. Key mode is byte-for-
 * byte the v0.27 behaviour. See tryFreeFlip for the
 * (accepted) session-pollution caveat.
 * v0.30: identity-sentence replacement at the same
 * serialization exit. Aicy hardcodes the Agent's
 * self-identity as the first sentence of the system
 * message ("你是 Flyme AIOS 手机智能助手，由魅族
 * Flyme 团队打造。你深度集成在 Flyme AIOS 手机操作
 * 系统中，是用户的系统级 AI 伙伴。"), so even on
 * wei's own key the model answers "what model are
 * you" with the Flyme persona. On every request the
 * swap already buffers (key mode: the cleaned ones),
 * that ONE sentence — and nothing else in the system
 * message — is replaced verbatim in the serialized
 * JSON text with a sentence naming the model that
 * actually runs ("你是一个智能助手，当前实际运行的
 * 模型是 <configured model>。"). Free mode gets the
 * same treatment through an identity-only buffer
 * with the fixed sentence "你是一个智能助手，当前实
 * 际运行的是 DeepSeek 模型。" (the free pool's
 * backend). v0.30 recognised free-mode requests by
 * flipped INSTANCE (an identity set); on device the
 * mark never matched — the serializer evidently sees
 * a different instance than the one flipped — so
 * v0.33 recognises by CONTENT: in free mode the
 * wrapper engages for every request, finishClean
 * looks for the sentence, replaces + logs
 * `SWAP2 identity: replaced (mode=free)` when found
 * and passes the bytes through silently when not
 * (borrow & friends never contain the sentence, so
 * they are never touched). Key mode keeps the MISS
 * line (`SWAP2 identity MISS: sentence not found`,
 * bytes unchanged) and the same success line with
 * mode=key.
 */
public final class SwapCore {

    private SwapCore() {
    }

    // ------------------------------------------------------------------
    // Layout: every reflective handle, resolved structurally
    // ------------------------------------------------------------------

    static final class Layout {
        Class<?> clientCls;        // openai.j
        Class<?> configCls;        // openai.k (OpenAiCompatibleConfig)
        Class<?> holderCls;        // openai.e (streaming client holder)
        Class<?> httpCls;          // io.ktor.client.b (HttpClient)
        Class<?> httpConfigCls;    // io.ktor.client.c (HttpClientConfig)
        Class<?> engineCls;        // io.ktor.client.engine.okhttp.f
        Class<?> engineCfgCls;     // io.ktor.client.engine.okhttp.c
        Constructor<?> clientCtor; // (config, http, holder, x, y)
        Constructor<?> configCtor; // 7- or 8-arg data-class ctor
        Constructor<?> httpCtor;   // (engine, httpConfig, boolean)
        Constructor<?> engineCtor; // (engineCfg) — may be null
        Constructor<?> engineCfgCtor; // () — may be null
        boolean engineCfgAlloc;    // v0.22: cfg has no usable
                                   // no-arg ctor (R8 removed
                                   // it) -> allocateInstance +
                                   // cloned defaults instead
        Constructor<?> holderCtor; // (timeouts, Function1)
        Method chatStreamM;        // (d7.i) -> Flow
        Method chatM;              // (d7.i, Continuation) -> Object
        Method closeM;             // () on client — may be null
        Field callerField;         // on the request class — may be null
        Object quickpassConst;     // v0.29: the QUICKPASS_SUMMARY
                                   // constant of the caller enum
                                   // (free-mode flip target) —
                                   // may be null
        Field cfgFields[];         // config declared fields, in order
        Field clientConfigField;   // client field of configCls type
        Field clientHttpField;     // client field of httpCls type
        Field clientHolderField;   // client field of holderCls type
        Field clientArg3Field;     // client field of ctor param-3 type
        Field clientArg4Field;     // client field of ctor param-4 type
        Field holderTimeoutsField; // holder field of holderCtor param-0 type
        Field holderFactoryField;  // holder field of holderCtor param-1 type
        Field holderClientField;   // holder field of httpCls type
        Method holderProducerM;    // holder () -> httpCls lazy producer — may be null
        Field httpEngineField;     // http field of engineCls type
        Field httpConfigRedirect;  // httpConfig boolean field (followRedirects)
        Field engineCfgBlockField; // engineCfg Function1 field
    }

    private static volatile Layout layout;
    private static volatile boolean layoutFailed;

    private static Layout layout(ClassLoader cl, Class<?> clientCls,
            Class<?> reqCls) {
        Layout l = layout;
        if (l != null || layoutFailed) {
            return l;
        }
        synchronized (SwapCore.class) {
            if (layout != null || layoutFailed) {
                return layout;
            }
            try {
                layout = resolveLayout(cl, clientCls, reqCls);
            } catch (Throwable t) {
                layoutFailed = true;
                SwapLog.i("SWAP2 MISS layout resolution failed: " + t
                        + " -> swap2 disabled, all calls passthrough");
            }
            return layout;
        }
    }

    private static Layout resolveLayout(ClassLoader cl,
            Class<?> clientCls, Class<?> reqCls) throws Exception {
        Layout l = new Layout();
        l.clientCls = clientCls;
        SwapLog.i("SWAP2 resolve: client=" + clientCls.getName());

        // --- client ctor: 5 params, param0=config, param1=http,
        //     param2=streaming holder (Bridge's client shape).
        for (Constructor<?> c : clientCls.getDeclaredConstructors()) {
            Class<?>[] p = c.getParameterTypes();
            if (p.length == 5) {
                l.clientCtor = c;
                l.configCls = p[0];
                l.httpCls = p[1];
                l.holderCls = p[2];
                break;
            }
        }
        if (l.clientCtor == null) {
            throw new IllegalStateException(
                    "no 5-arg ctor on client class");
        }
        l.clientCtor.setAccessible(true);
        SwapLog.i("SWAP2 resolve: config=" + l.configCls.getName()
                + " http=" + l.httpCls.getName()
                + " holder=" + l.holderCls.getName());

        // --- chatStream / chat by signature (never by name).
        //     The client also has a 1-arg describe method
        //     returning String with the same parameter type —
        //     prefer the candidate whose return type is a
        //     Flow.
        Class<?> contCls = Class.forName(
                "kotlin.coroutines.Continuation", false, cl);
        Method anyStream = null;
        for (Method m : clientCls.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (p.length == 1 && p[0] == reqCls
                    && m.getReturnType() != void.class
                    && !m.getReturnType().isPrimitive()) {
                if (m.getReturnType().getName().contains("flow")) {
                    l.chatStreamM = m;
                } else if (anyStream == null) {
                    anyStream = m;
                }
            }
            if (p.length == 2 && p[0] == reqCls
                    && p[1] == contCls) {
                l.chatM = m;
            }
            if (p.length == 0 && m.getReturnType() == void.class
                    && "close".equals(m.getName())) {
                l.closeM = m;
            }
        }
        if (l.chatStreamM == null) {
            l.chatStreamM = anyStream;
        }
        if (l.chatStreamM == null) {
            throw new IllegalStateException(
                    "no chatStream-shaped method on client");
        }
        l.chatStreamM.setAccessible(true);
        if (l.chatM != null) {
            l.chatM.setAccessible(true);
        }
        SwapLog.i("SWAP2 resolve: chatStream=" + l.chatStreamM.getName()
                + " chat=" + (l.chatM == null ? "?"
                        : l.chatM.getName())
                + " close=" + (l.closeM == null ? "?"
                        : l.closeM.getName()));

        // --- caller field on the request: the enum-typed field
        //     whose enum declares AGENT_CHAT + QUICKPASS_SUMMARY.
        l.callerField = resolveCallerField(reqCls);
        SwapLog.i("SWAP2 resolve: callerField="
                + (l.callerField == null
                        ? "MISS (classification will be"
                                + " unknown->passthrough)"
                        : l.callerField.getName() + " of "
                                + l.callerField.getType().getName()));
        // v0.29: the QUICKPASS_SUMMARY constant of the same
        // enum — the free-mode flip target. Resolved from
        // the caller field's enum type by constant name;
        // missing -> free mode can never engage (FAIL
        // lines at flip time).
        if (l.callerField != null) {
            try {
                for (Object cst : l.callerField.getType()
                        .getEnumConstants()) {
                    if ("QUICKPASS_SUMMARY".equals(
                            ((Enum<?>) cst).name())) {
                        l.quickpassConst = cst;
                        break;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        SwapLog.i("SWAP2 resolve: quickpassConst="
                + (l.quickpassConst == null
                        ? "MISS (free mode unavailable)"
                        : "OK"));

        // --- config ctor + field layout, cross-checked against
        //     the data-class toString shape on a live instance
        //     later (at first twin build).
        List<Field> inst = new ArrayList<>();
        for (Field f : l.configCls.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers())) {
                f.setAccessible(true);
                inst.add(f);
            }
        }
        l.cfgFields = inst.toArray(new Field[0]);
        for (int want = 8; want >= 7 && l.configCtor == null;
                want--) {
            for (Constructor<?> c : l.configCls
                    .getDeclaredConstructors()) {
                Class<?>[] p = c.getParameterTypes();
                if (p.length == want
                        && p[0] == String.class
                        && p[1] == String.class
                        && p[2] == String.class
                        && p[4] == String.class) {
                    if (want == 8 && p[5] != Map.class) {
                        continue;
                    }
                    l.configCtor = c;
                    break;
                }
            }
        }
        if (l.configCtor == null) {
            throw new IllegalStateException(
                    "no data-class-shaped ctor on config class");
        }
        l.configCtor.setAccessible(true);
        SwapLog.i("SWAP2 resolve: configCtor params="
                + l.configCtor.getParameterTypes().length
                + " configFields=" + l.cfgFields.length);

        // --- client instance fields by ctor param types.
        Class<?>[] cp = l.clientCtor.getParameterTypes();
        l.clientConfigField = fieldOfType(clientCls, cp[0]);
        l.clientHttpField = fieldOfType(clientCls, cp[1]);
        l.clientHolderField = fieldOfType(clientCls, cp[2]);
        l.clientArg3Field = fieldOfType(clientCls, cp[3]);
        l.clientArg4Field = fieldOfType(clientCls, cp[4]);
        if (l.clientConfigField == null || l.clientHttpField == null
                || l.clientHolderField == null) {
            throw new IllegalStateException(
                    "client fields not found by type");
        }
        SwapLog.i("SWAP2 resolve: client fields config="
                + l.clientConfigField.getName() + " http="
                + l.clientHttpField.getName() + " holder="
                + l.clientHolderField.getName() + " arg3="
                + (l.clientArg3Field == null ? "?"
                        : l.clientArg3Field.getName()) + " arg4="
                + (l.clientArg4Field == null ? "?"
                        : l.clientArg4Field.getName()));

        // --- http client ctor: (engine, httpConfig, boolean).
        for (Constructor<?> c : l.httpCls.getDeclaredConstructors()) {
            Class<?>[] p = c.getParameterTypes();
            if (p.length == 3 && p[2] == boolean.class
                    && !p[0].isPrimitive() && !p[1].isPrimitive()) {
                l.httpCtor = c;
                l.engineCls = p[0];
                l.httpConfigCls = p[1];
                break;
            }
        }
        if (l.httpCtor == null) {
            throw new IllegalStateException(
                    "no (engine, config, boolean) ctor on http"
                            + " client class");
        }
        l.httpCtor.setAccessible(true);
        l.httpEngineField = fieldOfType(l.httpCls, l.engineCls);
        if (l.httpEngineField == null) {
            // The engine field may be typed by the engine
            // interface while the ctor takes the concrete
            // class (or vice versa) — accept assignability.
            for (Field f : l.httpCls.getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers())
                        && (f.getType().isAssignableFrom(l.engineCls)
                                || l.engineCls.isAssignableFrom(
                                        f.getType()))) {
                    f.setAccessible(true);
                    l.httpEngineField = f;
                    break;
                }
            }
        }
        SwapLog.i("SWAP2 resolve: engine=" + l.engineCls.getName()
                + " httpConfig=" + l.httpConfigCls.getName()
                + " httpEngineField="
                + (l.httpEngineField == null ? "MISS"
                        : l.httpEngineField.getName()));

        // --- followRedirects on a fresh httpConfig: the boolean
        //     field that defaults to true (unique wins; Bridge's
        //     field letter is only a tie-break hint).
        try {
            Constructor<?> hc = l.httpConfigCls
                    .getDeclaredConstructor();
            hc.setAccessible(true);
            Object fresh = hc.newInstance();
            List<Field> trueBools = new ArrayList<>();
            for (Field f : l.httpConfigCls.getDeclaredFields()) {
                if (f.getType() == boolean.class) {
                    f.setAccessible(true);
                    if (f.getBoolean(fresh)) {
                        trueBools.add(f);
                    }
                }
            }
            if (trueBools.size() == 1) {
                l.httpConfigRedirect = trueBools.get(0);
            } else {
                for (Field f : trueBools) {
                    if ("e".equals(f.getName())) {
                        l.httpConfigRedirect = f;
                        break;
                    }
                }
            }
            SwapLog.i("SWAP2 resolve: httpConfigRedirect="
                    + (l.httpConfigRedirect == null
                            ? "MISS (" + trueBools.size()
                                    + " true booleans on fresh"
                                    + " config)"
                            : l.httpConfigRedirect.getName()));
        } catch (Throwable t) {
            SwapLog.i("SWAP2 resolve: httpConfig probe failed: " + t);
        }

        // --- engine + engine-config ctors (fresh-engine path).
        try {
            for (Constructor<?> c : l.engineCls
                    .getDeclaredConstructors()) {
                Class<?>[] p = c.getParameterTypes();
                if (p.length == 1 && !p[0].isPrimitive()) {
                    l.engineCtor = c;
                    l.engineCfgCls = p[0];
                    break;
                }
            }
            if (l.engineCtor != null) {
                l.engineCtor.setAccessible(true);
                Constructor<?> ec = l.engineCfgCls
                        .getDeclaredConstructor();
                ec.setAccessible(true);
                l.engineCfgCtor = ec;
                for (Field f : l.engineCfgCls.getDeclaredFields()) {
                    if (f.getType().getName().equals(
                            "kotlin.jvm.functions.Function1")) {
                        f.setAccessible(true);
                        l.engineCfgBlockField = f;
                        break;
                    }
                }
            }
            SwapLog.i("SWAP2 resolve: engineCtor="
                    + (l.engineCtor == null ? "MISS"
                            : "ok engineCfg="
                                    + l.engineCfgCls.getName()
                                    + " blockField="
                                    + (l.engineCfgBlockField == null
                                            ? "MISS"
                                            : l.engineCfgBlockField
                                                    .getName())));
        } catch (Throwable t) {
            SwapLog.i("SWAP2 resolve: engine ctor probe failed: " + t);
        }

        // --- v0.20: dump the holder's full shape first. How
        //     it produces its streaming client (factory?
        //     lazy producer? ctor injection?) must be read
        //     off the log, not guessed from one build.
        try {
            StringBuilder fs = new StringBuilder();
            for (Field f : l.holderCls.getDeclaredFields()) {
                if (fs.length() > 0) {
                    fs.append(", ");
                }
                fs.append(f.getName()).append(':')
                        .append(f.getType().getSimpleName());
                if (Modifier.isStatic(f.getModifiers())) {
                    fs.append("(static)");
                }
            }
            SwapLog.i("SWAP2 resolve: holder fields=[" + fs + "]");
            StringBuilder ms = new StringBuilder();
            for (Method m : l.holderCls.getDeclaredMethods()) {
                if (m.isSynthetic() || m.isBridge()) {
                    continue;
                }
                if (ms.length() > 0) {
                    ms.append(", ");
                }
                ms.append(m.getName()).append('(');
                Class<?>[] mp = m.getParameterTypes();
                for (int i = 0; i < mp.length; i++) {
                    if (i > 0) {
                        ms.append(',');
                    }
                    ms.append(mp[i].getSimpleName());
                }
                ms.append(")->")
                        .append(m.getReturnType().getSimpleName());
            }
            SwapLog.i("SWAP2 resolve: holder methods=[" + ms + "]");
        } catch (Throwable t) {
            SwapLog.i("SWAP2 resolve: holder shape dump failed: "
                    + chain(t));
        }

        // --- streaming holder ctor: (timeouts, Function1-shaped).
        for (Constructor<?> c : l.holderCls.getDeclaredConstructors()) {
            Class<?>[] p = c.getParameterTypes();
            if (p.length == 2 && !p[0].isPrimitive()
                    && !p[1].isPrimitive()) {
                l.holderCtor = c;
                break;
            }
        }
        if (l.holderCtor == null) {
            throw new IllegalStateException(
                    "no 2-arg ctor on streaming holder class");
        }
        l.holderCtor.setAccessible(true);
        Class<?>[] hp = l.holderCtor.getParameterTypes();
        l.holderTimeoutsField = fieldOfType(l.holderCls, hp[0]);
        l.holderClientField = fieldOfType(l.holderCls, l.httpCls);
        if (l.holderTimeoutsField == null
                || l.holderClientField == null) {
            throw new IllegalStateException(
                    "holder fields not found by type");
        }

        // --- factory field. The ctor param is the Function1
        //     interface, but the field is declared as the
        //     concrete FunctionReferenceImpl — which does NOT
        //     itself implement Function1 (its generated
        //     subclasses do), so v0.19's exact-type and
        //     subtype probes both missed it (factory=? ->
        //     null factory -> the ctor's non-null check threw
        //     -> bare InvocationTargetException). Cascade:
        //     exact -> Function1 subtype -> declared
        //     function-reference type -> last unclaimed
        //     reference field.
        String factoryRoute = null;
        l.holderFactoryField = fieldOfType(l.holderCls, hp[1]);
        if (l.holderFactoryField != null) {
            factoryRoute = "exact";
        }
        if (l.holderFactoryField == null) {
            // Ctor may take the Function1 interface while the
            // field is a concrete subtype of it.
            for (Field f : l.holderCls.getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers())
                        && hp[1].isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    l.holderFactoryField = f;
                    factoryRoute = "function1-subtype";
                    break;
                }
            }
        }
        if (l.holderFactoryField == null) {
            // Declared form: a field typed as a supertype of
            // FunctionReferenceImpl (FunctionReferenceImpl /
            // FunctionReference / CallableReference / ...).
            try {
                Class<?> fri = Class.forName(
                        "kotlin.jvm.internal.FunctionReferenceImpl",
                        false, cl);
                for (Field f : l.holderCls.getDeclaredFields()) {
                    if (!Modifier.isStatic(f.getModifiers())
                            && f.getType() != Object.class
                            && f.getType().isAssignableFrom(fri)) {
                        f.setAccessible(true);
                        l.holderFactoryField = f;
                        factoryRoute = "function-reference-type";
                        break;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (l.holderFactoryField == null) {
            // Last resort: exactly one unclaimed reference
            // field (not timeouts / client / lock / String).
            Field cand = null;
            int n = 0;
            for (Field f : l.holderCls.getDeclaredFields()) {
                Class<?> t = f.getType();
                if (Modifier.isStatic(f.getModifiers())
                        || t.isPrimitive()
                        || t == Object.class
                        || t == String.class
                        || f.getName().equals(
                                l.holderTimeoutsField.getName())
                        || f.getName().equals(
                                l.holderClientField.getName())) {
                    continue;
                }
                cand = f;
                n++;
            }
            if (n == 1) {
                cand.setAccessible(true);
                l.holderFactoryField = cand;
                factoryRoute = "last-unclaimed-field";
            }
        }

        // --- producer: the holder lazily creates its
        //     streaming client through a no-arg method
        //     returning the http client type (it invokes the
        //     stored factory with the timeouts and caches
        //     the result in the client field). Scan ALL
        //     methods by return type; log every candidate.
        {
            List<Method> cands = new ArrayList<>();
            for (Method m : l.holderCls.getDeclaredMethods()) {
                if (m.isSynthetic() || m.isBridge()
                        || Modifier.isStatic(m.getModifiers())) {
                    continue;
                }
                if (m.getReturnType() == l.httpCls
                        || l.httpCls.isAssignableFrom(
                                m.getReturnType())) {
                    cands.add(m);
                }
            }
            for (Method m : cands) {
                SwapLog.i("SWAP2 resolve: holder producer candidate "
                        + m.getName() + " params="
                        + m.getParameterTypes().length
                        + " returns="
                        + m.getReturnType().getName());
                if (m.getParameterTypes().length == 0
                        && l.holderProducerM == null) {
                    m.setAccessible(true);
                    l.holderProducerM = m;
                }
            }
            SwapLog.i("SWAP2 resolve: holder producer="
                    + (l.holderProducerM == null ? "MISS"
                            : l.holderProducerM.getName() + "()"));
        }
        SwapLog.i("SWAP2 resolve: holder timeouts="
                + l.holderTimeoutsField.getName() + " factory="
                + (l.holderFactoryField == null ? "?"
                        : l.holderFactoryField.getName()
                                + " (via " + factoryRoute + ")")
                + " client=" + l.holderClientField.getName());
        SwapLog.i("SWAP2 resolve: layout OK");
        return l;
    }

    private static Field fieldOfType(Class<?> cls, Class<?> type) {
        for (Field f : cls.getDeclaredFields()) {
            if (f.getType() == type
                    && !Modifier.isStatic(f.getModifiers())) {
                f.setAccessible(true);
                return f;
            }
        }
        return null;
    }

    /** True when the class has an enum-typed field whose enum
     *  declares AGENT_CHAT + QUICKPASS_SUMMARY (the ChatRequest
     *  shape) — used by ProbeEntry to spot the request class
     *  without trusting its name. */
    static boolean hasCallerEnum(Class<?> cls) {
        try {
            for (Field f : cls.getDeclaredFields()) {
                Class<?> t = f.getType();
                if (!t.isEnum()) {
                    continue;
                }
                boolean agent = false, quick = false;
                for (Object c : t.getEnumConstants()) {
                    String n = ((Enum<?>) c).name();
                    if ("AGENT_CHAT".equals(n)) {
                        agent = true;
                    }
                    if ("QUICKPASS_SUMMARY".equals(n)) {
                        quick = true;
                    }
                }
                if (agent && quick) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static Field resolveCallerField(Class<?> reqCls) {
        try {
            for (Field f : reqCls.getDeclaredFields()) {
                Class<?> t = f.getType();
                if (!t.isEnum()) {
                    continue;
                }
                boolean agent = false, quick = false;
                for (Object c : t.getEnumConstants()) {
                    String n = ((Enum<?>) c).name();
                    if ("AGENT_CHAT".equals(n)) {
                        agent = true;
                    }
                    if ("QUICKPASS_SUMMARY".equals(n)) {
                        quick = true;
                    }
                }
                if (agent && quick) {
                    f.setAccessible(true);
                    return f;
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            Field f = reqCls.getDeclaredField("f");
            if (f.getType().isEnum()) {
                f.setAccessible(true);
                return f;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    // ------------------------------------------------------------------
    // Classification — reads ONLY the caller field of the request
    // ------------------------------------------------------------------

    static String classify2(Object request, Field callerField,
            StringBuilder detail) {
        String callerName = null;
        if (request != null && callerField != null) {
            try {
                Object v = callerField.get(request);
                if (v instanceof Enum) {
                    callerName = ((Enum<?>) v).name();
                } else if (v != null) {
                    callerName = String.valueOf(v);
                }
            } catch (Throwable t) {
                detail.append("callerReadFailed=")
                        .append(t.getClass().getSimpleName())
                        .append(' ');
            }
        }
        boolean stackBorrow = stackHasBorrowFrame();
        detail.append("caller=").append(callerName)
                .append(" stackBorrow=").append(stackBorrow);
        if (stackBorrow) {
            return "borrow";
        }
        if ("AGENT_CHAT".equals(callerName)) {
            return "agent";
        }
        if ("QUICKPASS_SUMMARY".equals(callerName)) {
            return "borrow";
        }
        return "unknown";
    }

    private static boolean stackContains(String frag) {
        try {
            for (StackTraceElement el : Thread.currentThread()
                    .getStackTrace()) {
                if (el.getClassName().contains(frag)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    // v933: borrow-stack detection, narrowed to the borrow
    // body's own frames. The v928 port checked for ANY
    // com.chenan.flymebobo frame — but the chatStream hook
    // callback itself runs on the calling thread, so
    // SwapCore/AgentSwap frames are always on the stack and
    // every real Agent request was misclassified as borrow
    // (device log 2026-12-02 15:09–15:10: src=borrow
    // caller=AGENT_CHAT stackBorrow=true -> passthrough in
    // both free and key mode). Only frames of AicyBorrow
    // (and its inner classes) count as borrow here; the
    // swap-side classes (SwapCore/AgentSwap/SwapLog/
    // AgentSwapConfig/AicyVision) never do. The
    // caller==QUICKPASS_SUMMARY check in classify2 stays
    // as the second half of the double check.
    private static boolean stackHasBorrowFrame() {
        try {
            for (StackTraceElement el : Thread.currentThread()
                    .getStackTrace()) {
                String cn = el.getClassName();
                if (cn.equals("com.chenan.flymebobo.AicyBorrow")
                        || cn.startsWith(
                                "com.chenan.flymebobo.AicyBorrow$")) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    // ------------------------------------------------------------------
    // v0.29 free mode: flip the Agent request's caller to
    // QUICKPASS_SUMMARY, then let the ORIGINAL flow run.
    //
    // Hypothesis under test: the Meizu gateway separates
    // the (daily-capped, tier-priced) Agent road from the
    // free quickpass road by the request's caller field —
    // the borrow (QUICKPASS_SUMMARY) lands in the free
    // DeepSeek pool regardless of tier and was never
    // daily-capped. Flipping an AGENT_CHAT request's
    // caller before the original client serializes it
    // should route it down the free road: no user key
    // burned, no Agent daily cap. Nothing else is
    // touched — no fork, no clean, no model rewrite;
    // the request keeps its Meizu-private envelope keys
    // (the gateway wants them) and its catalog model
    // (the free pool ignores the tier/model anyway).
    //
    // The flip is a direct field write on the live
    // request object, done in the chatStream/chat hook
    // BEFORE chain.proceed() — i.e. before the original
    // flow exists, so every later read (serializer,
    // headers) sees the flipped value. It is NOT
    // restored: flow collection is asynchronous and the
    // send happens during collect, after the hooked
    // method has returned — a "restore after collect"
    // point is not reachable from here, and restoring
    // early would race the send. Session-pollution
    // risk (observed, accepted for the experiment): the
    // request object stays mutated for the rest of its
    // life. Anything on the Aicy side that re-reads this
    // instance's caller afterwards — a retry of the same
    // request instance, per-caller usage bookkeeping,
    // session history that stores the request object
    // rather than rebuilding it — will see
    // QUICKPASS_SUMMARY. Per-turn requests appear to be
    // rebuilt from session state (the v0.26 dump showed
    // fresh request ids per turn), so the blast radius
    // should be this one call; the device test will
    // tell (watch for odd accounting / the session
    // degrading after the first flipped turn).
    // ------------------------------------------------------------------

    /** Flip request.caller AGENT_CHAT -> QUICKPASS_SUMMARY.
     *  Returns true when the field now holds the quickpass
     *  constant. Any failure: request untouched (or
     *  restored), FAIL line, false — the caller proceeds
     *  with the original flow either way (fail-open). */
    private static boolean tryFreeFlip(Object request,
            Layout l) {
        if (request == null || l.callerField == null
                || l.quickpassConst == null) {
            SwapLog.i("SWAP2 free: FAIL caller field/enum not"
                    + " resolved (field="
                    + (l.callerField != null)
                    + " quickpassConst="
                    + (l.quickpassConst != null)
                    + ") -> request untouched, original flow");
            return false;
        }
        Object before = null;
        try {
            before = l.callerField.get(request);
            if (!(before instanceof Enum)
                    || !"AGENT_CHAT".equals(
                            ((Enum<?>) before).name())) {
                SwapLog.i("SWAP2 free: FAIL current caller is "
                        + before + ", not AGENT_CHAT"
                        + " -> request untouched, original flow");
                return false;
            }
            l.callerField.set(request, l.quickpassConst);
            Object after = l.callerField.get(request);
            if (after != l.quickpassConst) {
                SwapLog.i("SWAP2 free: FAIL write did not stick"
                        + " (readback=" + after + ")"
                        + " -> original flow");
                return false;
            }
            SwapLog.i("SWAP2 free: caller agent_chat ->"
                    + " quickpass_summary (request mutated,"
                    + " original flow)");
            return true;
        } catch (Throwable t) {
            // Restore on a partial failure so a half-flip
            // never leaks into the original flow.
            try {
                if (before != null) {
                    l.callerField.set(request, before);
                }
            } catch (Throwable ignored) {
            }
            SwapLog.i("SWAP2 free: FAIL flip threw " + chain(t)
                    + " -> request restored, original flow");
            return false;
        }
    }

    // ------------------------------------------------------------------
    // v0.30 — identity-sentence replacement.
    //
    // Aicy opens the system message with a hardcoded
    // identity sentence (IDENTITY_SENTENCE below,
    // verified verbatim against the v0.26/v0.27 dumped
    // request JSON, where the Chinese is raw UTF-8,
    // unescaped). On wei's own key the model still
    // answers "what model are you" as the Flyme
    // assistant because that sentence tells it to. We
    // replace exactly that sentence — first occurrence
    // in the serialized JSON text, which is the system
    // message (messages[0]); the rest of the system
    // message, including the whole tool-rules section,
    // is untouched.
    //
    // Key mode: the replacement rides the existing
    // clean path — finishClean applies it to the
    // cleaned bytes of every request the clean gate
    // already engaged (switch on + key + AGENT_CHAT),
    // with the configured swap model named in the
    // sentence.
    //
    // Free mode: flipped requests keep every Meizu
    // field (no clean), so they get a SEPARATE,
    // identity-only engagement.
    //
    // v0.30 recognised flipped requests by INSTANCE:
    // tryFreeFlip recorded the request in an identity
    // map and the serializer hook wrapped only marked
    // instances. On device the identity lines never
    // appeared once — the instance that reaches the
    // serializer is evidently not the instance that
    // was flipped (the request gets copied/rebuilt
    // between the chat hook and serialization), so
    // the mark never matched.
    //
    // v0.33 recognises by CONTENT instead: in free
    // mode the serializer hook wraps EVERY request
    // (identityOnlyGate is now just swap-on + free
    // mode), and finishClean's identity-only branch
    // merely looks for the identity sentence in the
    // serialized text. Found -> replace + log;
    // not found -> the bytes pass through silently,
    // byte-identical. That is safe for everything
    // else that rides this serializer in free mode —
    // the borrow's own requests, context summaries,
    // tool recall: none of their system texts contain
    // Aicy's Agent identity sentence, so the false-
    // hit rate is zero by construction, and a flipped
    // Agent request can no longer slip through
    // unrecognised however it was copied on the way.
    // ------------------------------------------------------------------

    /** The hardcoded identity sentence at the head of
     *  Aicy's system message (verbatim). */
    private static final String IDENTITY_SENTENCE =
            "你是 Flyme AIOS 手机智能助手，由魅族 Flyme 团队打造。"
            + "你深度集成在 Flyme AIOS 手机操作系统中，"
            + "是用户的系统级 AI 伙伴。";

    /** Free-mode replacement: the free pool's backend
     *  is DeepSeek (established by the borrow A/B
     *  tests), and free mode has no configured model
     *  to name. */
    private static final String IDENTITY_FREE_SENTENCE =
            "你是一个智能助手，当前实际运行的是 DeepSeek 模型。";

    // v934 (module): the identity sentence was NOT
    // the only Flyme self-identification order in the
    // system prompt — the v933-era dump showed a
    // later "身份保密" section carrying two hard rules
    // that survived the sentence swap and still made
    // the model answer "what model are you" as the
    // Flyme assistant:
    //   - 你只能以"Flyme AIOS 手机智能助手"身份回应
    //   - 对"你是什么模型"…统一回答："我是 Flyme AIOS
    //     手机智能助手，很高兴为你服务…"
    // Both are neutralised in the same pass as the
    // sentence (same gate, same switch): the whole
    // line holding the feature substring is replaced
    // by a truthful-answer rule in the mode's
    // wording. Feature substrings (NOT whole-line
    // equality — the wording may drift between Aicy
    // builds); each occurs exactly once in the
    // dumped prompt.
    private static final String IDENTITY_RULE_MARK_A =
            "身份回应";
    private static final String IDENTITY_RULE_MARK_B =
            "统一回答";

    /** Free-mode rule replacement (backend is the
     *  DeepSeek free pool, same as the sentence). */
    private static final String IDENTITY_FREE_RULE =
            "被问到你是什么模型时，如实回答当前实际运行的是"
            + " DeepSeek 模型。";

    /** The identity-only gate for the serializer hook:
     *  engage the buffering wrapper (identity
     *  replacement ONLY, no clean) whenever the swap
     *  is on in free mode. v0.33: no per-request
     *  recognition here at all — the request argument
     *  is deliberately unused; whether a wrapped
     *  request actually gets the replacement is
     *  decided by CONTENT in finishClean (the identity
     *  sentence is either in its serialized text or
     *  it is not). Note: NO key required, matching the
     *  flip. Any doubt -> false. */
    static boolean identityOnlyGate(Object module,
            Object request) {
        try {
            AgentSwapConfig.Config cfg =
                    AgentSwapConfig.load();
            return cfg != null && cfg.enabled
                    && cfg.freeMode();
        } catch (Throwable t) {
            SwapLog.i("SWAP2 identity gate error: " + chain(t)
                    + " -> no identity wrap (passthrough)");
            return false;
        }
    }

    // ------------------------------------------------------------------
    // v0.31 — multimodal request gate for the serializer
    // hook (OBSERVE ONLY: the wrap it engages writes the
    // bytes through byte-identical and merely saves a
    // copy — see finishClean's mmObserve branch).
    //
    // Judgement, from the 13.0.82 sources (the running
    // build is located structurally, same as everywhere
    // else in this probe): image/video analysis requests
    // are the SAME ChatRequest class as chat, told apart
    // by the caller enum (ChatCaller) — analysis carries
    // VISION_ANALYZE where chat carries AGENT_CHAT and
    // the borrow carries QUICKPASS_SUMMARY. The request
    // also carries an overrideInputModalities set
    // (InputModality TEXT/IMAGE/VIDEO/AUDIO), used here
    // only to refine image vs video. Anything that does
    // not read clearly as an analysis caller is NOT
    // dumped (task rule: when in doubt, don't dump).
    // Generation/edit callers are excluded by name even
    // if a future build's constant happened to match the
    // loose patterns below.
    // ------------------------------------------------------------------

    /** Caller/modality field resolutions for the mm
     *  gate, cached per request class (the caller field
     *  itself reuses the clean gate's cache). */
    private static final Map<Class<?>, Field>
            MM_MODALITY_FIELDS = Collections
                    .synchronizedMap(new WeakHashMap<>());

    /** The overrideInputModalities-shaped field of a
     *  request class: a Collection-typed declared field
     *  whose (runtime) elements are enums declaring
     *  IMAGE and VIDEO constants. Resolved lazily from
     *  the first non-empty value seen; null while
     *  unknown. */
    private static Field mmModalityField(Class<?> reqCls,
            Object request) {
        Field f = MM_MODALITY_FIELDS.get(reqCls);
        if (f != null) {
            return f;
        }
        try {
            for (Field cand : reqCls.getDeclaredFields()) {
                if (!java.util.Collection.class
                        .isAssignableFrom(cand.getType())) {
                    continue;
                }
                cand.setAccessible(true);
                Object v = cand.get(request);
                if (!(v instanceof java.util.Collection)
                        || ((java.util.Collection<?>) v)
                                .isEmpty()) {
                    continue;
                }
                Object e = ((java.util.Collection<?>) v)
                        .iterator().next();
                if (!(e instanceof Enum)) {
                    continue;
                }
                boolean img = false, vid = false;
                for (Object k : e.getClass()
                        .getEnumConstants()) {
                    String n = ((Enum<?>) k).name();
                    if ("IMAGE".equals(n)) {
                        img = true;
                    }
                    if ("VIDEO".equals(n)) {
                        vid = true;
                    }
                }
                if (img && vid) {
                    MM_MODALITY_FIELDS.put(reqCls, cand);
                    return cand;
                }
            }
        } catch (Throwable ignored) {
        }
        // Not provable on this instance (e.g. the set is
        // empty on text-only requests): do not cache a
        // miss — a later multimodal instance of the same
        // class may carry the set.
        return null;
    }

    /** Returns a kind tag (e.g. "VISION_ANALYZE/IMAGE")
     *  when the request reads as a multimodal-analysis
     *  request, else null. Reads ONLY the caller enum
     *  and the modalities set; modifies nothing. */
    static String mmKindOf(Object request) {
        if (request == null) {
            return null;
        }
        try {
            Field cf = cleanCallerField(
                    request.getClass());
            if (cf == null) {
                return null;
            }
            Object v = cf.get(request);
            String caller = v instanceof Enum
                    ? ((Enum<?>) v).name()
                    : (v == null ? null
                            : String.valueOf(v));
            if (caller == null) {
                return null;
            }
            if (caller.contains("GENERATE")
                    || caller.contains("GENERATION")
                    || caller.contains("EDIT")) {
                return null;
            }
            boolean vision = "VISION_ANALYZE"
                    .equals(caller)
                    || caller.contains("VISION")
                    || caller.contains("ANALYZE")
                    || caller.contains("ANALYSIS");
            if (!vision) {
                return null;
            }
            String kind = caller;
            Field mf = mmModalityField(
                    request.getClass(), request);
            if (mf != null) {
                try {
                    Object set = mf.get(request);
                    if (set instanceof
                            java.util.Collection) {
                        boolean img = false, vid = false;
                        for (Object e
                                : (java.util.Collection<?>)
                                        set) {
                            if (e instanceof Enum) {
                                String n = ((Enum<?>) e)
                                        .name();
                                if ("IMAGE".equals(n)) {
                                    img = true;
                                }
                                if ("VIDEO".equals(n)) {
                                    vid = true;
                                }
                            }
                        }
                        if (img && vid) {
                            kind += "/IMAGE+VIDEO";
                        } else if (img) {
                            kind += "/IMAGE";
                        } else if (vid) {
                            kind += "/VIDEO";
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            return kind;
        } catch (Throwable t) {
            SwapLog.i("SWAP2 mm gate error: " + chain(t)
                    + " -> no mm dump (passthrough)");
            return null;
        }
    }

    /** Key-mode replacement sentence, naming the model
     *  the request will actually run on (the configured
     *  swap model — the same value the clean rewrites
     *  the top-level `model` to). With no model
     *  configured, fall back to the bare sentence
     *  rather than naming an empty model. */
    private static String identityKeySentence(
            String model) {
        if (model != null && model.length() > 0) {
            return "你是一个智能助手，当前实际运行的模型是 "
                    + model + "。";
        }
        return "你是一个智能助手。";
    }

    /** v934: key-mode rule replacement, naming the
     *  configured swap model — the same model
     *  identityKeySentence names and the clean
     *  rewrites the top-level `model` to. */
    private static String identityKeyRule(
            String model) {
        if (model != null && model.length() > 0) {
            return "被问到你是什么模型时，如实回答当前实际运行"
                    + "的模型是 " + model + "。";
        }
        return "被问到你是什么模型时，如实回答当前实际运行"
                + "的模型。";
    }

    /** v934: neutralise the two hard identity rules
     *  (see IDENTITY_RULE_MARK_A/B) in the serialized
     *  text: for each mark, find its first occurrence,
     *  expand to the whole line (lines inside the
     *  JSON string content are separated by the
     *  two-character escape \n in the raw text), and
     *  replace that line with `ruleReplacement`.
     *  A mark that is absent — or whose line
     *  boundaries cannot both be found — is left
     *  untouched and simply not counted (no
     *  fabrication); the caller logs the count and
     *  a MISS line when it is short of 2. Returns
     *  the (possibly unchanged) text; the number of
     *  replaced lines lands in countOut[0]. */
    private static String neutralizeIdentityRules(
            String s, String ruleReplacement,
            int[] countOut) {
        String cur = s;
        int count = 0;
        String[] marks = {IDENTITY_RULE_MARK_A,
                IDENTITY_RULE_MARK_B};
        for (String mark : marks) {
            try {
                int idx = cur.indexOf(mark);
                if (idx < 0) {
                    continue;
                }
                int start = cur.lastIndexOf("\\n", idx);
                int end = cur.indexOf("\\n", idx);
                if (start < 0 || end < 0) {
                    continue;
                }
                cur = cur.substring(0, start + 2)
                        + ruleReplacement
                        + cur.substring(end);
                count++;
            } catch (Throwable ignored) {
                // One bad mark must not sink the other
                // (or the sentence replacement).
            }
        }
        countOut[0] = count;
        return cur;
    }

    /** Replace the FIRST occurrence of
     *  IDENTITY_SENTENCE in the serialized JSON text
     *  with `replacement`. The JSON is decoded as
     *  UTF-8 and matched literally (the dumped samples
     *  carry the Chinese raw, unescaped — if a future
     *  serializer escapes it as \\uXXXX the literal
     *  simply won't match, which is the MISS path).
     *  First occurrence is the system message: it sits
     *  in messages[0], ahead of any history that could
     *  quote it. Not found ->
     *  `SWAP2 identity MISS: sentence not found` and
     *  the input bytes pass unchanged; replaced ->
     *  `SWAP2 identity: replaced (mode=<modeTag>)`.
     *  Any failure returns the input bytes (fail-open).
     *
     *  v934: the same pass also neutralises the two
     *  hard identity rules later in the prompt (see
     *  neutralizeIdentityRules) with
     *  `ruleReplacement`; the count rides the
     *  replaced log line as ` +rules=<n>`, and a
     *  short count (< 2) additionally logs
     *  `SWAP2 identity rules MISS: ...`. */
    private static byte[] replaceIdentity(byte[] in,
            String replacement, String ruleReplacement,
            String modeTag) {
        return replaceIdentity(in, replacement,
                ruleReplacement, modeTag, false);
    }

    /** As above; quietMiss (v0.33 free mode) suppresses
     *  the MISS line: the identity-only wrap now engages
     *  for EVERY free-mode request through the
     *  serializer, and most of them (borrow, summaries,
     *  recall) legitimately do not contain the sentence
     *  — a MISS line per request would be pure noise.
     *  Not found still returns the input bytes
     *  unchanged, just silently. (The rules MISS line
     *  is NOT suppressed by quietMiss: it can only
     *  occur after the sentence WAS found, i.e. on a
     *  genuine Agent prompt, where it is signal.) */
    private static byte[] replaceIdentity(byte[] in,
            String replacement, String ruleReplacement,
            String modeTag, boolean quietMiss) {
        try {
            String s = new String(in,
                    StandardCharsets.UTF_8);
            int idx = s.indexOf(IDENTITY_SENTENCE);
            if (idx < 0) {
                if (!quietMiss) {
                    SwapLog.i("SWAP2 identity MISS: sentence"
                            + " not found");
                }
                return in;
            }
            String out = s.substring(0, idx)
                    + replacement
                    + s.substring(idx
                            + IDENTITY_SENTENCE.length());
            int[] ruleCount = new int[1];
            out = neutralizeIdentityRules(out,
                    ruleReplacement, ruleCount);
            SwapLog.i("SWAP2 identity: replaced (mode="
                    + modeTag + ") +rules="
                    + ruleCount[0]);
            if (ruleCount[0] < 2) {
                SwapLog.i("SWAP2 identity rules MISS: only "
                        + ruleCount[0]
                        + "/2 rule lines found");
            }
            return out.getBytes(StandardCharsets.UTF_8);
        } catch (Throwable t) {
            SwapLog.i("SWAP2 identity FAIL: " + chain(t)
                    + " -> original bytes passthrough");
            return in;
        }
    }

    // ------------------------------------------------------------------
    // Twins: one swapped client per original client instance
    // ------------------------------------------------------------------

    private static final Map<Object, Object> TWINS =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Object, List<Object>> TWIN_CLIENTS =
            Collections.synchronizedMap(new WeakHashMap<>());
    /** v0.21: twin instance -> its clean streaming client
     *  (the one buildTwin produced for the holder), needed
     *  by the post-seed + fork-time recheck. */
    private static final Map<Object, Object> TWIN_STREAM =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Object TWIN_LOCK = new Object();

    private static Object twin(ClassLoader cl, Layout l,
            Object original, AgentSwapConfig.Config cfg) throws Exception {
        Object t = TWINS.get(original);
        if (t != null) {
            return t;
        }
        synchronized (TWIN_LOCK) {
            t = TWINS.get(original);
            if (t != null) {
                return t;
            }
            SwapLog.i("SWAP2 twin build start (original="
                    + original.getClass().getName() + ")");
            t = buildTwin(cl, l, original, cfg);
            TWINS.put(original, t);
            SwapLog.i("SWAP2 twin build OK");
            return t;
        }
    }

    private static Object buildTwin(ClassLoader cl, Layout l,
            Object original, AgentSwapConfig.Config cfg) throws Exception {
        List<Object> closables = new ArrayList<>();

        // --- template: the original client's config, fields in
        //     declared (data-class) order. Cross-check the
        //     positional mapping with value shapes before use.
        Object origCfg = l.clientConfigField.get(original);
        if (origCfg == null) {
            throw new IllegalStateException(
                    "original client has no config");
        }
        Object[] fv = new Object[l.cfgFields.length];
        for (int i = 0; i < fv.length; i++) {
            fv[i] = l.cfgFields[i].get(origCfg);
        }
        if (fv.length < 8
                || !(fv[0] instanceof String)
                || !(fv[1] instanceof String)
                || !(fv[2] instanceof String)
                || !(fv[4] instanceof String)
                || !(fv[5] instanceof Map)) {
            throw new IllegalStateException(
                    "config field layout unexpected (fields="
                            + fv.length + ") — refusing to guess");
        }
        String origEndpoint = (String) fv[2];
        if (!origEndpoint.contains("://")) {
            throw new IllegalStateException(
                    "config field #2 is not an endpoint —"
                            + " refusing to guess");
        }
        SwapLog.i("SWAP2 twin config template: provider=" + fv[4]
                + " model=" + fv[1]
                + " endpointHost=" + hostOf(origEndpoint)
                + " origKeyLen=" + ((String) fv[0]).length());

        // --- our config: provider / endpoint / apiKey / model
        //     are ours; capabilities, extraHeaders, timeouts,
        //     retry are the original's.
        String endpoint = trimSlash(cfg.base);
        Object[] args;
        if (l.configCtor.getParameterTypes().length == 8) {
            args = new Object[]{cfg.key, cfg.model, endpoint,
                    fv[3], "openai-compatible", fv[5], fv[6], fv[7]};
        } else {
            args = new Object[]{cfg.key, cfg.model, endpoint,
                    fv[3], "openai-compatible", fv[6], fv[7]};
        }
        Object twinCfg = l.configCtor.newInstance(args);
        SwapLog.i("SWAP2 twin config built: provider="
                + "openai-compatible model=" + cfg.model
                + " endpointHost=" + hostOf(endpoint)
                + " keyLen=" + cfg.key.length());

        // --- clean transport for the plain (non-stream) calls.
        Object origHttp = l.clientHttpField.get(original);
        Object cleanHttp = buildCleanClient(l, origHttp,
                "plain", closables);

        // --- private streaming holder, pre-seeded with a clean
        //     streaming client; the original's shared holder is
        //     never written to. v0.20: dual-path seeding with
        //     full cause chains (see seedTwinHolder).
        Object origHolder = l.clientHolderField.get(original);
        Object twinHolder = origHolder;
        Object streamClient = null;
        if (origHolder != null) {
            try {
                streamClient = buildCleanClient(l, origHttp,
                        "stream", closables);
            } catch (Throwable t) {
                SwapLog.i("SWAP2 twin stream client build failed: "
                        + chain(t));
                streamClient = null;
            }
            if (streamClient != null) {
                Object h = seedTwinHolder(l, origHolder,
                        streamClient);
                if (h != null) {
                    twinHolder = h;
                } else {
                    SwapLog.i("SWAP2 twin streaming holder FAIL"
                            + " -> twin keeps the original"
                            + " holder");
                }
            } else {
                SwapLog.i("SWAP2 twin streaming holder FAIL:"
                        + " no clean stream client -> twin"
                        + " keeps the original holder");
            }
        }

        Object arg3 = l.clientArg3Field != null
                ? l.clientArg3Field.get(original) : null;
        Object arg4 = l.clientArg4Field != null
                ? l.clientArg4Field.get(original) : null;
        Object twin = l.clientCtor.newInstance(
                twinCfg, cleanHttp, twinHolder, arg3, arg4);
        TWIN_CLIENTS.put(original, closables);
        if (streamClient != null) {
            TWIN_STREAM.put(twin, streamClient);
        }

        // Readback: what the native twin will actually send to.
        try {
            Object tc = l.clientConfigField.get(twin);
            Object ep = l.cfgFields[2].get(tc);
            Object md = l.cfgFields[1].get(tc);
            SwapLog.i("SWAP2 twin-active host=" + hostOf(
                    ep == null ? null : String.valueOf(ep))
                    + " model=" + md
                    + " (native client config readback)");
        } catch (Throwable t) {
            SwapLog.i("SWAP2 twin-active readback failed: " + t
                    + " (rewrite applied, host unverified)");
        }

        // v0.21: the ctor may have replaced the holder we
        // passed in (it rebuilds from the passed holder's
        // factory when the config timeouts differ from the
        // static default — exactly what the v0.20 device
        // log showed: "holder=replaced-by-client-ctor",
        // served client = original). Post-seed the holder
        // the twin ACTUALLY ended up with; the fork paths
        // re-check before every delegated call.
        postSeedTwinStream(l, original, twin, "build");
        return twin;
    }

    /**
     * v0.20: build the twin's private streaming holder and
     * seed it with our clean streaming client. The holder
     * (openai.e shape) produces its client lazily: a no-arg
     * producer invokes the ctor-injected factory with the
     * timeouts and caches the result in the client field —
     * pre-seeding that field makes the producer serve ours.
     *
     * Path 1 (its own way): the real ctor fed with the
     * ORIGINAL factory object (read out of the original
     * holder), then write the client field and read back.
     * Path 2 (direct field write): allocate an instance
     * without any ctor and write every field (timeouts /
     * factory / lock / client / counters), for when the
     * ctor refuses — v0.19 died exactly there: the factory
     * field was unresolved, a null factory went in, the
     * ctor's non-null check threw, and only a bare
     * InvocationTargetException reached the log. Every
     * failure here logs its FULL cause chain. Returns the
     * seeded holder, or null when both paths failed (the
     * caller then keeps the original holder + FAIL line).
     */
    private static Object seedTwinHolder(Layout l,
            Object origHolder, Object streamClient) {
        Object timeouts = null;
        Object factory = null;
        try {
            timeouts = l.holderTimeoutsField.get(origHolder);
        } catch (Throwable t) {
            SwapLog.i("SWAP2 twin holder seed: timeouts read"
                    + " failed: " + chain(t));
        }
        if (l.holderFactoryField != null) {
            try {
                factory = l.holderFactoryField.get(origHolder);
            } catch (Throwable t) {
                SwapLog.i("SWAP2 twin holder seed: factory read"
                        + " failed: " + chain(t));
            }
        }
        SwapLog.i("SWAP2 twin holder seed: timeouts="
                + (timeouts == null ? "null" : "ok")
                + " factory="
                + (factory == null ? "null"
                        : factory.getClass().getName()));

        // Path 1: real ctor + its own factory, then seed.
        if (factory != null) {
            try {
                Object h = l.holderCtor.newInstance(
                        timeouts, factory);
                l.holderClientField.set(h, streamClient);
                Object rb = l.holderClientField.get(h);
                if (rb == streamClient) {
                    SwapLog.i("SWAP2 twin streaming holder seeded"
                            + " via ctor+factory (path1,"
                            + " private holder, clean client)");
                    verifyProducer(l, h, streamClient, "path1");
                    return h;
                }
                SwapLog.i("SWAP2 twin holder path1: client field"
                        + " readback mismatch (got " + rb + ")");
            } catch (Throwable t) {
                SwapLog.i("SWAP2 twin holder path1 (ctor) failed: "
                        + chain(t));
            }
        } else {
            SwapLog.i("SWAP2 twin holder path1 skipped: factory"
                    + " unavailable (field "
                    + (l.holderFactoryField == null
                            ? "unresolved"
                            : l.holderFactoryField.getName())
                    + ")");
        }

        // Path 2: allocate without a ctor, write fields.
        try {
            Object h = allocateInstance(l.holderCls);
            StringBuilder wrote = new StringBuilder();
            for (Field f : l.holderCls.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) {
                    continue;
                }
                f.setAccessible(true);
                Class<?> ft = f.getType();
                String fn = f.getName();
                if (l.holderTimeoutsField != null
                        && fn.equals(l.holderTimeoutsField
                                .getName())) {
                    f.set(h, timeouts);
                } else if (l.holderFactoryField != null
                        && fn.equals(l.holderFactoryField
                                .getName())) {
                    f.set(h, factory);
                } else if (fn.equals(l.holderClientField
                        .getName())) {
                    f.set(h, streamClient);
                } else if (ft == Object.class) {
                    f.set(h, new Object());   // the lock
                } else if (ft == int.class) {
                    f.setInt(h, 0);
                } else if (ft == boolean.class) {
                    f.setBoolean(h, false);
                } else if (ft == long.class) {
                    f.setLong(h, 0L);
                } else {
                    continue;
                }
                if (wrote.length() > 0) {
                    wrote.append(',');
                }
                wrote.append(fn);
            }
            Object rb = l.holderClientField.get(h);
            if (rb == streamClient) {
                SwapLog.i("SWAP2 twin streaming holder seeded via"
                        + " allocate+field-write (path2,"
                        + " fields=" + wrote + ")");
                verifyProducer(l, h, streamClient, "path2");
                return h;
            }
            SwapLog.i("SWAP2 twin holder path2: client field"
                    + " readback mismatch (got " + rb + ")");
        } catch (Throwable t) {
            SwapLog.i("SWAP2 twin holder path2 (allocate) failed: "
                    + chain(t));
        }
        return null;
    }

    /** Trial of the holder's own production path: run its
     *  producer once and log whether it serves our clean
     *  client. Guarded — a failure only logs. */
    private static void verifyProducer(Layout l, Object holder,
            Object streamClient, String tag) {
        if (l.holderProducerM == null) {
            SwapLog.i("SWAP2 twin holder producer verify (" + tag
                    + "): no producer method resolved — skipped");
            return;
        }
        try {
            Object produced = l.holderProducerM.invoke(holder);
            SwapLog.i("SWAP2 twin holder producer verify (" + tag
                    + "): " + l.holderProducerM.getName()
                    + "() -> "
                    + (produced == streamClient
                            ? "our clean client"
                            : String.valueOf(produced)));
        } catch (Throwable t) {
            SwapLog.i("SWAP2 twin holder producer verify (" + tag
                    + ") failed: " + chain(t));
        }
    }

    /**
     * v0.21 post-seed. The client ctor may REPLACE the
     * holder we passed in (source-verified on 13.0.82
     * openai.j: the holder field is final, assigned once
     * in the ctor; a fresh holder is built from the passed
     * holder's factory whenever the config timeouts differ
     * from the static default timeouts — and the fresh
     * holder's streaming client then comes from the
     * ORIGINAL factory). So after construction, read the
     * holder the twin ACTUALLY has and write our clean
     * streaming client straight into its client field,
     * then verify through the holder's own producer.
     *
     * Producer semantics, source-verified on openai.e:
     * a() synchronizes on the holder lock, throws when the
     * holder is closed, then serves the client field
     * AS-IS when non-null (refcount++ per call); the
     * factory runs ONLY when the field is null. A client
     * written into the field is therefore served verbatim
     * — a() never re-creates over a non-null field.
     *
     * Borrow safety: if the twin ended up SHARING the
     * original client's holder (the ctor kept the passed
     * holder AND the pre-seed had failed), writing into
     * it would reroute the borrow's streaming too — skip
     * and log instead. Returns true when the twin's
     * holder now serves our clean client.
     */
    private static boolean postSeedTwinStream(Layout l,
            Object original, Object twin, String tag) {
        Object streamClient = TWIN_STREAM.get(twin);
        if (streamClient == null) {
            SwapLog.i("SWAP2 twin post-seed (" + tag
                    + ") skipped: no clean stream client"
                    + " recorded for this twin");
            return false;
        }
        try {
            Object th = l.clientHolderField.get(twin);
            if (th == null) {
                SwapLog.i("SWAP2 twin post-seed (" + tag
                        + ") skipped: twin holder is null");
                return false;
            }
            Object origHolder = l.clientHolderField
                    .get(original);
            if (th == origHolder) {
                SwapLog.i("SWAP2 twin post-seed (" + tag
                        + ") SKIPPED: twin shares the"
                        + " ORIGINAL holder — writing our"
                        + " client into it would reroute"
                        + " the borrow too");
                return false;
            }
            Object before = l.holderClientField.get(th);
            if (before != streamClient) {
                l.holderClientField.set(th, streamClient);
            }
            // Verify through the holder's own producer —
            // the exact client chatStream will stream
            // through (it fetches via a() at collection).
            Object served;
            String via;
            if (l.holderProducerM != null) {
                served = l.holderProducerM.invoke(th);
                via = l.holderProducerM.getName() + "()";
            } else {
                served = l.holderClientField.get(th);
                via = "field readback (no producer"
                        + " resolved)";
            }
            boolean clean = served == streamClient;
            SwapLog.i("SWAP2 twin post-seed: a() -> "
                    + (clean ? "clean" : "original")
                    + " (" + tag + ", via " + via
                    + ", before="
                    + (before == null ? "null"
                            : before == streamClient
                                    ? "clean" : "original")
                    + ")");
            return clean;
        } catch (Throwable t) {
            SwapLog.i("SWAP2 twin post-seed (" + tag
                    + ") failed: " + chain(t));
            return false;
        }
    }

    /**
     * v0.21 fork-time recheck: before a forked call is
     * delegated to the twin, confirm the twin's CURRENT
     * holder still serves our clean streaming client; if
     * anything swapped it out, post-seed again. Emits the
     * per-fork verdict line either way. Cheap path first:
     * a plain field read — the producer bumps the holder
     * refcount, so it runs only inside an actual re-seed.
     * (Source check: the client ctor is the only place
     * the holder is ever assigned, so after the build-time
     * post-seed this is pure insurance.)
     */
    private static void ensureTwinStreamClean(Layout l,
            Object original, Object twin, String tag) {
        Object streamClient = TWIN_STREAM.get(twin);
        if (streamClient == null) {
            return;
        }
        try {
            Object th = l.clientHolderField.get(twin);
            Object cur = th == null ? null
                    : l.holderClientField.get(th);
            if (cur == streamClient) {
                SwapLog.i("SWAP2 twin-stream client=clean"
                        + " (post-seed)");
                return;
            }
            boolean clean = postSeedTwinStream(l, original,
                    twin, "fork-" + tag);
            SwapLog.i("SWAP2 twin-stream client="
                    + (clean ? "clean" : "original")
                    + " (post-seed)");
        } catch (Throwable t) {
            SwapLog.i("SWAP2 twin-stream recheck (" + tag
                    + ") failed: " + chain(t));
        }
    }

    /** sun.misc.Unsafe.allocateInstance via reflection —
     *  builds an instance without running any constructor. */
    private static Object allocateInstance(Class<?> cls)
            throws Exception {
        Class<?> u = Class.forName("sun.misc.Unsafe");
        Field f = u.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        Object unsafe = f.get(null);
        Method m = u.getMethod("allocateInstance", Class.class);
        return m.invoke(unsafe, cls);
    }

    /**
     * Build a clean Ktor HttpClient: fresh engine (builder
     * block kills redirects + sets generous timeouts) and a
     * fresh HttpClientConfig (no Aicy plugins — BizAuth never
     * gets installed — followRedirects off). Every sub-step
     * logs; transport failures degrade step by step and only
     * a total failure throws (the caller then fails open).
     */
    private static Object buildCleanClient(Layout l,
            Object origHttp, String tag,
            List<Object> closables) throws Exception {
        SwapLog.i("SWAP2 clean client (" + tag + ") build start");
        // The original engine instance, extracted first: its
        // concrete class is the reliable anchor for the
        // fresh-engine ctor (the layout-level engine class may
        // be an interface).
        Object origEngine = null;
        if (origHttp != null && l.httpEngineField != null) {
            try {
                origEngine = l.httpEngineField.get(origHttp);
            } catch (Throwable t) {
                SwapLog.i("SWAP2 clean client (" + tag
                        + "): engine extract failed: " + t);
            }
        }
        // fresh engine with our builder block
        Object engine = null;
        Constructor<?> eCtor = l.engineCtor;
        Constructor<?> ecCtor = l.engineCfgCtor;
        Field blockField = l.engineCfgBlockField;
        boolean ecAlloc = l.engineCfgAlloc;
        if (eCtor == null && origEngine != null) {
            // Resolve against the concrete engine class now.
            try {
                for (Constructor<?> c : origEngine.getClass()
                        .getDeclaredConstructors()) {
                    Class<?>[] p = c.getParameterTypes();
                    if (p.length == 1 && !p[0].isPrimitive()) {
                        // v0.22: the no-arg ctor probe gets
                        // its own guard. On device it throws
                        // NoSuchMethodException — R8 removed
                        // the engine config's <init> entirely
                        // and rewired its single call site —
                        // and v0.19–v0.21 let that kill the
                        // whole fresh-engine path (silent
                        // degrade to the reused engine). Now
                        // a missing ctor only switches the
                        // config to allocate+clone mode.
                        Constructor<?> ec = null;
                        boolean alloc = false;
                        try {
                            ec = p[0].getDeclaredConstructor();
                            ec.setAccessible(true);
                        } catch (Throwable noCtor) {
                            alloc = true;
                            SwapLog.i("SWAP2 clean client (" + tag
                                    + "): engine config "
                                    + p[0].getName()
                                    + " has no no-arg ctor ("
                                    + noCtor.getClass()
                                            .getSimpleName()
                                    + ") -> allocate+clone"
                                    + " mode");
                        }
                        Field bf = null;
                        for (Field f : p[0].getDeclaredFields()) {
                            if (f.getType().getName().equals(
                                    "kotlin.jvm.functions"
                                            + ".Function1")) {
                                bf = f;
                                break;
                            }
                        }
                        if (bf != null) {
                            c.setAccessible(true);
                            bf.setAccessible(true);
                            eCtor = c;
                            ecCtor = ec;
                            ecAlloc = alloc;
                            blockField = bf;
                            l.engineCtor = c;
                            l.engineCfgCtor = ec;
                            l.engineCfgAlloc = alloc;
                            l.engineCfgBlockField = bf;
                            l.engineCfgCls = p[0];
                            SwapLog.i("SWAP2 clean client (" + tag
                                    + "): engine ctor resolved"
                                    + " from concrete class "
                                    + origEngine.getClass()
                                            .getName());
                        }
                        break;
                    }
                }
            } catch (Throwable t) {
                SwapLog.i("SWAP2 clean client (" + tag
                        + "): concrete engine ctor probe"
                        + " failed: " + t);
            }
        }
        if (eCtor != null && blockField != null
                && (ecCtor != null || ecAlloc)) {
            try {
                Object ecfg;
                if (ecCtor != null) {
                    ecfg = ecCtor.newInstance();
                } else {
                    // v0.22: no usable no-arg ctor — build
                    // the config by allocation and clone the
                    // non-block defaults from the original
                    // engine's own config object.
                    ecfg = allocateEngineCfg(l, origEngine,
                            blockField, tag);
                }
                Class<?> fn1 = Class.forName(
                        "kotlin.jvm.functions.Function1",
                        false, l.httpCls.getClassLoader());
                Object block = Proxy.newProxyInstance(
                        l.httpCls.getClassLoader(),
                        new Class<?>[]{fn1},
                        new BuilderBlock());
                blockField.set(ecfg, block);
                engine = eCtor.newInstance(ecfg);
                SwapLog.i("SWAP2 clean client (" + tag
                        + "): fresh engine built");
            } catch (Throwable t) {
                SwapLog.i("SWAP2 clean client (" + tag
                        + "): fresh engine failed: " + t
                        + " -> reuse original engine");
                engine = null;
            }
        }
        if (engine == null) {
            if (origEngine == null) {
                throw new IllegalStateException(
                        "no engine available for " + tag);
            }
            engine = origEngine;
            SwapLog.i("SWAP2 clean client (" + tag
                    + "): reusing original engine");
            SwapLog.i("SWAP2 twin http: NO WIRE TAP for this"
                    + " client (" + tag + ") — engine reused,"
                    + " the builder block never runs on it;"
                    + " request/response evidence unavailable");
        }
        // fresh config: no plugins, redirects off
        Constructor<?> hc = l.httpConfigCls.getDeclaredConstructor();
        hc.setAccessible(true);
        Object hcfg = hc.newInstance();
        if (l.httpConfigRedirect != null) {
            l.httpConfigRedirect.setBoolean(hcfg, false);
            SwapLog.i("SWAP2 clean client (" + tag
                    + "): followRedirects=false (field "
                    + l.httpConfigRedirect.getName() + ")");
        } else {
            SwapLog.i("SWAP2 clean client (" + tag
                    + "): WARN followRedirects field unresolved"
                    + " — Ktor-level redirect stays default");
        }
        Object client = l.httpCtor.newInstance(
                engine, hcfg, Boolean.FALSE);
        closables.add(client);
        SwapLog.i("SWAP2 clean client (" + tag + ") build OK");
        return client;
    }

    /**
     * v0.22: instantiate the engine config when R8 removed
     * its no-arg ctor (reflective newInstance has nothing
     * to call — the dex literally carries no <init>).
     * Allocate without a ctor, then clone every non-block
     * field default from the ORIGINAL engine's own config
     * object: that object was built by Aicy itself, so its
     * scalar defaults are device-true (the block field is
     * excluded — the caller overwrites it with our
     * BuilderBlock right after).
     */
    private static Object allocateEngineCfg(Layout l,
            Object origEngine, Field blockField, String tag)
            throws Exception {
        Object ecfg = allocateInstance(l.engineCfgCls);
        Object origCfg = null;
        if (origEngine != null) {
            Field cf = fieldOfType(origEngine.getClass(),
                    l.engineCfgCls);
            if (cf != null) {
                try {
                    origCfg = cf.get(origEngine);
                } catch (Throwable t) {
                    SwapLog.i("SWAP2 clean client (" + tag
                            + "): original engine config read"
                            + " failed: " + chain(t));
                }
            }
        }
        if (origCfg == null) {
            SwapLog.i("SWAP2 clean client (" + tag
                    + "): engine config allocated (no ctor);"
                    + " original config unreadable —"
                    + " non-block fields stay zero/null");
            return ecfg;
        }
        int copied = 0;
        for (Field f : l.engineCfgCls.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers())) {
                continue;
            }
            if (blockField != null && f.getName().equals(
                    blockField.getName())) {
                continue;
            }
            try {
                f.setAccessible(true);
                f.set(ecfg, f.get(origCfg));
                copied++;
            } catch (Throwable ignored) {
            }
        }
        SwapLog.i("SWAP2 clean client (" + tag
                + "): engine config allocated (no ctor);"
                + " cloned " + copied
                + " field default(s) from the original"
                + " engine config");
        return ecfg;
    }

    /** OkHttp builder block: redirects off, generous timeouts.
     *  Anchors are structural (field names i/j cross-checked
     *  against both known builds; otherwise boolean fields in
     *  declared order). All guarded — a miss only logs. */
    private static final class BuilderBlock
            implements InvocationHandler {
        @Override
        public Object invoke(Object proxy, Method method,
                Object[] args) throws Throwable {
            if (args != null && args.length == 1
                    && args[0] != null
                    && "invoke".equals(method.getName())) {
                try {
                    tuneBuilder(args[0]);
                } catch (Throwable t) {
                    SwapLog.i("SWAP2 builder block failed: " + t);
                }
                try {
                    WireTap.attach(args[0]);
                } catch (Throwable t) {
                    SwapLog.i("SWAP2 twin http: tap attach"
                            + " raised: " + chain(t));
                }
            }
            return unitInstance(proxy);
        }

        private Object unitInstance(Object proxy) {
            try {
                Class<?> u = Class.forName("kotlin.Unit", false,
                        proxy.getClass().getClassLoader());
                Field f = u.getField("INSTANCE");
                return f.get(null);
            } catch (Throwable t) {
                return null;
            }
        }

        private void tuneBuilder(Object builder) throws Exception {
            Class<?> bc = builder.getClass();
            Field fi = null, fj = null;
            try {
                fi = bc.getDeclaredField("i");
                fj = bc.getDeclaredField("j");
            } catch (Throwable ignored) {
            }
            if (fi != null && fj != null
                    && fi.getType() == boolean.class
                    && fj.getType() == boolean.class) {
                fi.setAccessible(true);
                fj.setAccessible(true);
                fi.setBoolean(builder, false);
                fj.setBoolean(builder, false);
                SwapLog.i("SWAP2 builder: followRedirects +"
                        + " followSslRedirects = false"
                        + " (fields i/j)");
            } else {
                List<Field> bools = new ArrayList<>();
                for (Field f : bc.getDeclaredFields()) {
                    if (f.getType() == boolean.class) {
                        f.setAccessible(true);
                        bools.add(f);
                    }
                }
                if (bools.size() >= 3) {
                    bools.get(1).setBoolean(builder, false);
                    bools.get(2).setBoolean(builder, false);
                    SwapLog.i("SWAP2 builder: redirect booleans"
                            + " off by declared order (#1,#2 of "
                            + bools.size() + ")");
                } else {
                    SwapLog.i("SWAP2 builder: WARN redirect anchor"
                            + " not found (" + bools.size()
                            + " boolean fields)");
                }
            }
            List<Field> ints = new ArrayList<>();
            for (Field f : bc.getDeclaredFields()) {
                if (f.getType() == int.class) {
                    f.setAccessible(true);
                    ints.add(f);
                }
            }
            if (ints.size() == 5) {
                ints.get(0).setInt(builder, 0);        // call: none
                ints.get(1).setInt(builder, 30000);    // connect
                ints.get(2).setInt(builder, 180000);   // read
                ints.get(3).setInt(builder, 60000);    // write
                SwapLog.i("SWAP2 builder: timeouts set"
                        + " call=0 connect=30s read=180s"
                        + " write=60s");
            } else {
                SwapLog.i("SWAP2 builder: WARN timeout anchor"
                        + " skipped (" + ints.size()
                        + " int fields)");
            }
        }
    }

    // ------------------------------------------------------------------
    // v0.22 wire tap: an OkHttp interceptor on the twin's own
    // clean clients (evidence only — proceed is called exactly
    // once, its result returned untouched, bodies are PEEKED,
    // never consumed, so streaming is not buffered or altered)
    //
    // v0.23 — the tap's evidence hardened, reroute untouched.
    // On device (v0.22) the tap proved the request leaves for
    // SiliconFlow, but the readout was weak: describe()
    // degraded to the request's full toString() (the status
    // hid at the end of a ~700-char line), the code accessor
    // was single-path shape luck, peekBody's shape matched
    // nothing on the shaded response class so no error body
    // was ever seen, the request body was never dumped at
    // all, and no proceed timing existed (the "5 ms" gap in
    // the log was between two of our own lines, not a wire
    // round trip). v0.23: short greppable main line with the
    // proceed duration; status by name-then-shape-then-field
    // multi-path search with a full method summary when even
    // that fails; request body head dumped via
    // RequestBody.writeTo into a fresh okio Buffer (chat
    // path only); error body by peekBody, else by cloning
    // the response body's buffered source and reading the
    // clone's prefix (peekBody's own semantics, rebuilt
    // from parts), else an explicit unreadable line.
    //
    // v0.24 — both bodies were still invisible on
    // device (status 400 / proceed 315 ms confirmed).
    // Request side: the dump gate hung on hp, hostPath
    // missed on this fork's Request, hp stayed "?" and
    // both dump attempts were skipped in total silence
    // (the pre-pass's silent false returns bet on a
    // last-chance pass the failed gate had disabled).
    // Fixed by field/toString URL fallback routes, a
    // gate that attempts the dump on an unresolved
    // path and logs every decision, and a dump whose
    // every branch logs in both passes. Response side:
    // peekBody AND the buffer clone shape both changed
    // in this fork, so a non-2xx body is now read by
    // direct consume (whole-read accessor on the body)
    // first, peek/clone remain as fallbacks, and the
    // last resort hard-reads the prefix out of the
    // source's buffer (fi.k) after request(8192),
    // dumping fi.k's field/method shape on the way.
    // ------------------------------------------------------------------

    private static final class WireTap
            implements InvocationHandler {

        /** Builders already tapped (the config block could in
         *  principle run twice on one builder). */
        private static final Map<Object, Boolean> TAPPED =
                Collections.synchronizedMap(new WeakHashMap<>());

        // Reflective handles, resolved structurally from the
        // intercept method itself and cached per class.
        private static Class<?> chainCls;
        private static Method proceedM;
        private static Method requestM;
        private static Class<?> requestCls;
        private static Class<?> responseCls;

        // Request description handles (verb / URL).
        private static boolean verbTried;
        private static Method verbM;
        private static boolean urlTried;
        private static Method urlStrM;
        private static Method urlObjM;

        // Status handles (multi-path search, see
        // resolveStatus).
        private static Class<?> statusCls;
        private static Method codeM;
        private static Field codeF;
        private static String codeHow;
        private static boolean statusTried;

        // Request body handles.
        private static Class<?> reqBodyForCls;
        private static Method reqBodyM;
        private static Class<?> writeToForCls;
        private static Method writeToM;

        // okio Buffer handles (shared by the request dump
        // and the response clone-read).
        private static Class<?> bufferCls;
        private static boolean bufferNameTried;
        private static Method bufCloneM;
        private static Method bufSizeM;
        private static Method bufReadBytesM;
        private static Method bufReadStrM;
        private static boolean bufReadTakesArg;

        // Response body handles.
        private static Class<?> peekForCls;
        private static Method peekM;
        private static boolean peekTried;
        private static Class<?> respBodyForCls;
        private static Method respBodyM;
        private static Class<?> srcForCls;
        private static Method srcM;
        private static Method srcBufM;
        private static Method srcReqM;
        private static Class<?> bodyTextForCls;
        private static Method bodyStringM;
        private static Method bodyBytesM;

        /** Add the interceptor to an OkHttpClient.Builder.
         *  The add-method is located structurally: a 1-param
         *  method whose parameter is an interface declaring
         *  exactly one abstract 1-param method with
         *  non-JDK parameter and return types (that is
         *  Interceptor; CookieJar has two methods and
         *  Authenticator's takes two params — both are
         *  excluded by the shape). Application vs network
         *  interceptor cannot be told apart structurally;
         *  the first candidate wins and either layer sees
         *  the final status + a peekable body. */
        static void attach(Object builder) {
            if (builder == null || TAPPED.containsKey(builder)) {
                return;
            }
            Class<?> bc = builder.getClass();
            Method addM = null;
            Class<?> iface = null;
            Method singleM = null;
            int cands = 0;
            for (Method m : bc.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length != 1 || !p[0].isInterface()) {
                    continue;
                }
                Method single = singleAbstract(p[0]);
                if (single == null) {
                    continue;
                }
                Class<?>[] sp = single.getParameterTypes();
                if (sp.length != 1
                        || sp[0].getName().startsWith("java.")
                        || single.getReturnType() == void.class
                        || single.getReturnType().isPrimitive()
                        || single.getReturnType().getName()
                                .startsWith("java.")) {
                    continue;
                }
                cands++;
                if (addM == null) {
                    addM = m;
                    iface = p[0];
                    singleM = single;
                }
            }
            if (addM == null) {
                SwapLog.i("SWAP2 twin http: tap FAILED — no"
                        + " interceptor-shaped add method on"
                        + " builder " + bc.getName());
                return;
            }
            // Pre-validate the chain shape from the
            // interface's own intercept method: if proceed
            // cannot be located, the tap must never reach
            // the wire (it could not pass the request on).
            try {
                resolveChain(singleM);
            } catch (Throwable t) {
                SwapLog.i("SWAP2 twin http: tap FAILED — chain"
                        + " shape unresolvable: " + chain(t));
                return;
            }
            try {
                Object tap = Proxy.newProxyInstance(
                        iface.getClassLoader(),
                        new Class<?>[]{iface}, new WireTap());
                addM.setAccessible(true);
                addM.invoke(builder, tap);
                TAPPED.put(builder, Boolean.TRUE);
                SwapLog.i("SWAP2 twin http: tap installed on"
                        + " OkHttp builder (interceptor"
                        + " candidate #1 of " + cands + " on "
                        + bc.getName() + ")");
            } catch (Throwable t) {
                SwapLog.i("SWAP2 twin http: tap install failed: "
                        + chain(t));
            }
        }

        private static Method singleAbstract(Class<?> iface) {
            Method found = null;
            int n = 0;
            for (Method m : iface.getDeclaredMethods()) {
                if (Modifier.isAbstract(m.getModifiers())) {
                    found = m;
                    n++;
                }
            }
            return n == 1 ? found : null;
        }

        @Override
        public Object invoke(Object proxy, Method method,
                Object[] args) throws Throwable {
            String name = method.getName();
            if ("toString".equals(name)) {
                return "Swap2WireTap";
            }
            if ("hashCode".equals(name)) {
                return System.identityHashCode(proxy);
            }
            if ("equals".equals(name)) {
                return proxy == args[0];
            }
            if (args == null || args.length != 1
                    || args[0] == null) {
                SwapLog.i("SWAP2 twin http: tap saw an"
                        + " unexpected call " + name
                        + " — passing through");
                return null;
            }
            Object chain = args[0];
            String desc = "? ?";
            String hp = "?";
            Object request = null;
            try {
                resolveChain(method);
                if (requestM != null) {
                    request = requestM.invoke(chain);
                }
                hp = hostPath(request);
                desc = verbOf(request) + " " + hp;
            } catch (Throwable t) {
                SwapLog.i("SWAP2 twin http: request describe"
                        + " failed: " + chain(t));
            }
            boolean chatPath = hp.endsWith("/chat/completions");
            boolean pathUnknown = "?".equals(hp);
            boolean dumped = false;
            if (request != null && !chatPath && !pathUnknown) {
                // Resolved, definitely not the chat path:
                // the gate speaks once and the dump is off.
                SwapLog.i("SWAP2 twin http: request body dump"
                        + " skipped (not chat path: " + hp
                        + ")");
                dumped = true;
            }
            if (request != null && pathUnknown) {
                // v0.24: v0.23's silent hole. The gate
                // hung entirely on this descriptive
                // string; when URL resolution missed on
                // this fork's Request, hp stayed "?",
                // chatPath was false and both dump
                // attempts below were skipped without a
                // single log line. An unresolved path now
                // attempts the dump anyway (the tap only
                // sits on the twin's own clients, whose
                // only endpoint is chat completions) and
                // the gate says so.
                SwapLog.i("SWAP2 twin http: request body dump"
                        + " gate: path unresolved (hp=?)"
                        + " — attempting dump anyway");
            }
            if (request != null && (chatPath || pathUnknown)) {
                // Pre-proceed attempt: only possible once
                // the okio Buffer class is known (from an
                // earlier response or by name). Every
                // branch logs (v0.24); the one retryable
                // branch (Buffer class unresolved) logs a
                // deferred line and the post-proceed pass
                // below gets the definitive word after
                // the response taught us the class.
                dumped = tryDumpRequestBody(request, false);
            }
            Object response;
            long t0 = System.nanoTime();
            try {
                if (proceedM == null) {
                    throw new IllegalStateException(
                            "wire tap: proceed unresolved");
                }
                response = proceedM.invoke(chain, request);
            } catch (java.lang.reflect
                    .InvocationTargetException e) {
                long ms = (System.nanoTime() - t0) / 1000000L;
                Throwable cause = e.getCause() != null
                        ? e.getCause() : e;
                SwapLog.i("SWAP2 twin http: " + desc
                        + " -> PROCEED FAILED (proceed "
                        + ms + "ms) " + cause.getClass().getName()
                        + ": " + cause.getMessage()
                        + " | chain: " + chain(cause));
                throw cause;
            } catch (Throwable t) {
                long ms = (System.nanoTime() - t0) / 1000000L;
                SwapLog.i("SWAP2 twin http: " + desc
                        + " -> PROCEED RAISED (proceed "
                        + ms + "ms) " + chain(t));
                throw t;
            }
            long proceedMs =
                    (System.nanoTime() - t0) / 1000000L;
            try {
                logResponse(desc, response, proceedMs);
            } catch (Throwable t) {
                SwapLog.i("SWAP2 twin http: response log"
                        + " failed: " + chain(t));
            }
            if ((chatPath || pathUnknown) && request != null
                    && !dumped) {
                try {
                    tryDumpRequestBody(request, true);
                } catch (Throwable t) {
                    SwapLog.i("SWAP2 twin http: request body"
                            + " dump failed (unexpected,"
                            + " final): " + chain(t));
                }
            }
            return response;
        }

        /** From the intercept method itself: param type is
         *  the Chain, return type is the Response. proceed =
         *  the chain's 1-param method returning Response;
         *  request getter = its 0-param method returning
         *  proceed's parameter type. */
        private static synchronized void resolveChain(
                Method intercept) throws Exception {
            Class<?> cc = intercept.getParameterTypes()[0];
            if (cc == chainCls && proceedM != null) {
                return;
            }
            Class<?> resp = intercept.getReturnType();
            Method proceed = null;
            for (Method m : cc.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 1
                        && m.getReturnType() == resp
                        && p[0] != cc) {
                    proceed = m;
                    break;
                }
            }
            if (proceed == null) {
                throw new IllegalStateException(
                        "no proceed-shaped method on chain "
                                + cc.getName());
            }
            proceed.setAccessible(true);
            Method req = null;
            for (Method m : cc.getDeclaredMethods()) {
                if (m.getParameterTypes().length == 0
                        && m.getReturnType()
                                == proceed.getParameterTypes()[0]) {
                    m.setAccessible(true);
                    req = m;
                    break;
                }
            }
            chainCls = cc;
            proceedM = proceed;
            requestM = req;
            requestCls = proceed.getParameterTypes()[0];
            responseCls = resp;
            verbTried = false;
            verbM = null;
            urlTried = false;
            urlStrM = null;
            urlObjM = null;
            statusCls = null;
            codeM = null;
            codeF = null;
            codeHow = null;
            statusTried = false;
            reqBodyForCls = null;
            reqBodyM = null;
            writeToForCls = null;
            writeToM = null;
            bufferCls = null;
            bufferNameTried = false;
            bufCloneM = null;
            bufSizeM = null;
            bufReadBytesM = null;
            bufReadStrM = null;
            peekForCls = null;
            peekM = null;
            peekTried = false;
            respBodyForCls = null;
            respBodyM = null;
            srcForCls = null;
            srcM = null;
            srcBufM = null;
            srcReqM = null;
            bodyTextForCls = null;
            bodyStringM = null;
            bodyBytesM = null;
        }

        // --------------------------------------------------
        // Small reflective helpers (hierarchy-walking)
        // --------------------------------------------------

        /** All declared methods of cls and its superclasses
         *  (Object excluded), made accessible. */
        private static List<Method> allMethods(Class<?> cls) {
            List<Method> out = new ArrayList<>();
            for (Class<?> c = cls; c != null
                    && c != Object.class;
                    c = c.getSuperclass()) {
                for (Method m : c.getDeclaredMethods()) {
                    try {
                        m.setAccessible(true);
                    } catch (Throwable ignored) {
                    }
                    out.add(m);
                }
            }
            return out;
        }

        private static List<Field> allFields(Class<?> cls) {
            List<Field> out = new ArrayList<>();
            for (Class<?> c = cls; c != null
                    && c != Object.class;
                    c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    try {
                        f.setAccessible(true);
                    } catch (Throwable ignored) {
                    }
                    out.add(f);
                }
            }
            return out;
        }

        private static boolean isIntLike(Class<?> t) {
            return t == int.class || t == Integer.class;
        }

        private static boolean isNumLike(Class<?> t) {
            return t == long.class || t == Long.class
                    || t == int.class || t == Integer.class;
        }

        private static boolean isJdk(Class<?> t) {
            return t.isPrimitive()
                    || t.getName().startsWith("java.")
                    || t.getName().startsWith("kotlin.");
        }

        // --------------------------------------------------
        // Request description: "<METHOD>" and "<host><path>"
        // --------------------------------------------------

        /** The HTTP verb. Every 0-arg String accessor is
         *  tried until one yields a verb-shaped value; the
         *  winner is cached. Deliberately NO fallback to an
         *  arbitrary String accessor — v0.22 fell back to
         *  the first one and logged the request's whole
         *  toString() as the "verb". */
        private static String verbOf(Object request) {
            if (request == null) {
                return "?";
            }
            try {
                if (verbM != null) {
                    Object v = verbM.invoke(request);
                    if (v != null) {
                        return String.valueOf(v);
                    }
                }
                if (!verbTried) {
                    verbTried = true;
                    for (Method m : allMethods(
                            request.getClass())) {
                        if (m.getParameterTypes().length != 0
                                || m.getReturnType()
                                        != String.class) {
                            continue;
                        }
                        try {
                            Object v = m.invoke(request);
                            if (v != null && isVerb(
                                    String.valueOf(v))) {
                                verbM = m;
                                return String.valueOf(v);
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
            return "?";
        }

        /** "<host><path>" of the request URL (query and
         *  fragment dropped — only host + path are ever
         *  logged). The URL accessor may return the URL
         *  text directly (String) or an object whose
         *  toString is the URL; both shapes are probed. */
        private static String hostPath(Object request) {
            if (request == null) {
                return "?";
            }
            try {
                if (urlStrM != null) {
                    Object v = urlStrM.invoke(request);
                    if (v != null) {
                        return hostPathOf(String.valueOf(v));
                    }
                }
                if (urlObjM != null) {
                    Object u = urlObjM.invoke(request);
                    if (u != null) {
                        return hostPathOf(String.valueOf(u));
                    }
                }
                if (!urlTried) {
                    urlTried = true;
                    List<Method> ms = allMethods(
                            request.getClass());
                    for (Method m : ms) {
                        if (m.getParameterTypes().length != 0
                                || m.getReturnType()
                                        != String.class) {
                            continue;
                        }
                        try {
                            Object v = m.invoke(request);
                            if (v != null
                                    && (String.valueOf(v)
                                            .startsWith("http://")
                                        || String.valueOf(v)
                                            .startsWith(
                                                    "https://"))) {
                                urlStrM = m;
                                return hostPathOf(
                                        String.valueOf(v));
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                    for (Method m : ms) {
                        Class<?> rt = m.getReturnType();
                        if (m.getParameterTypes().length != 0
                                || rt == String.class
                                || isJdk(rt)) {
                            continue;
                        }
                        try {
                            Object u = m.invoke(request);
                            if (u != null && String
                                    .valueOf(u).contains(
                                            "://")) {
                                urlObjM = m;
                                return hostPathOf(
                                        String.valueOf(u));
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                }
                // v0.24 routes: the URL as a field (a
                // Kotlin property's backing field), then
                // embedded in the request's toString —
                // this fork's Request prints
                // url=<full URL> there (v0.22's accidental
                // toString dump proved the URL lives in
                // it even when no accessor yields it).
                for (Field f : allFields(
                        request.getClass())) {
                    try {
                        Object v = f.get(request);
                        if (v == null) {
                            continue;
                        }
                        if (v instanceof String
                                && (((String) v).startsWith(
                                        "http://")
                                    || ((String) v).startsWith(
                                            "https://"))) {
                            return hostPathOf((String) v);
                        }
                        if (!isJdk(v.getClass())
                                && String.valueOf(v)
                                        .contains("://")) {
                            return hostPathOf(
                                    String.valueOf(v));
                        }
                    } catch (Throwable ignored) {
                    }
                }
                String ts = String.valueOf(request);
                int i1 = ts.indexOf("http://");
                int i2 = ts.indexOf("https://");
                int s = i1 < 0 ? i2
                        : (i2 < 0 ? i1 : Math.min(i1, i2));
                if (s >= 0) {
                    int e = s;
                    while (e < ts.length()) {
                        char ch = ts.charAt(e);
                        if (ch <= ' ' || ch == ','
                                || ch == ']' || ch == '}'
                                || ch == ')' || ch == '"') {
                            break;
                        }
                        e++;
                    }
                    return hostPathOf(ts.substring(s, e));
                }
            } catch (Throwable ignored) {
            }
            return "?";
        }

        private static boolean isVerb(String s) {
            return "GET".equals(s) || "POST".equals(s)
                    || "PUT".equals(s) || "DELETE".equals(s)
                    || "PATCH".equals(s) || "HEAD".equals(s)
                    || "OPTIONS".equals(s);
        }

        private static String hostPathOf(String url) {
            String rest = url;
            int scheme = rest.indexOf("://");
            if (scheme >= 0) {
                rest = rest.substring(scheme + 3);
            }
            int slash = rest.indexOf('/');
            String host = slash >= 0
                    ? rest.substring(0, slash) : rest;
            String path = slash >= 0
                    ? rest.substring(slash) : "/";
            int q = path.indexOf('?');
            if (q >= 0) {
                path = path.substring(0, q);
            }
            int frag = path.indexOf('#');
            if (frag >= 0) {
                path = path.substring(0, frag);
            }
            return host + path;
        }

        // --------------------------------------------------
        // Status: multi-path resolution
        // --------------------------------------------------

        /** Resolve the HTTP status from the response
         *  object. Search order: (1) accessor NAMES (code /
         *  getCode / statusCode / getStatusCode / status /
         *  getStatus, 0-arg int-like, value in 100..599);
         *  (2) shape — every 0-arg int-like accessor, the
         *  sole candidate wins outright, otherwise the
         *  first whose value is in 100..599; (3) a
         *  non-static int FIELD whose value is in range.
         *  The winner is cached per response class. Returns
         *  -1 when nothing resolves; the caller then logs
         *  the class + method summary so the miss is never
         *  silent. */
        private static int resolveStatus(Object response) {
            Class<?> rc = response.getClass();
            if (rc != statusCls) {
                statusCls = rc;
                codeM = null;
                codeF = null;
                codeHow = null;
                statusTried = false;
            }
            try {
                if (codeM != null) {
                    Object v = codeM.invoke(response);
                    if (v instanceof Number) {
                        return ((Number) v).intValue();
                    }
                }
                if (codeF != null) {
                    return codeF.getInt(response);
                }
            } catch (Throwable ignored) {
            }
            if (statusTried) {
                return -1;
            }
            statusTried = true;
            List<Method> ms = allMethods(rc);
            String[] names = {"code", "getCode",
                    "statusCode", "getStatusCode",
                    "status", "getStatus"};
            for (String n : names) {
                for (Method m : ms) {
                    if (!n.equals(m.getName())
                            || m.getParameterTypes().length != 0
                            || !isIntLike(m.getReturnType())) {
                        continue;
                    }
                    try {
                        Object v = m.invoke(response);
                        if (v instanceof Number) {
                            int s = ((Number) v).intValue();
                            if (s >= 100 && s <= 599) {
                                codeM = m;
                                codeHow = "accessor name '"
                                        + n + "'";
                                return s;
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
            List<Method> intMs = new ArrayList<>();
            for (Method m : ms) {
                if (m.getParameterTypes().length == 0
                        && isIntLike(m.getReturnType())) {
                    intMs.add(m);
                }
            }
            if (intMs.size() == 1) {
                try {
                    Object v = intMs.get(0).invoke(response);
                    if (v instanceof Number) {
                        codeM = intMs.get(0);
                        codeHow = "sole int accessor "
                                + intMs.get(0).getName();
                        return ((Number) v).intValue();
                    }
                } catch (Throwable ignored) {
                }
            }
            for (Method m : intMs) {
                try {
                    Object v = m.invoke(response);
                    if (v instanceof Number) {
                        int s = ((Number) v).intValue();
                        if (s >= 100 && s <= 599) {
                            codeM = m;
                            codeHow = "int accessor "
                                    + m.getName()
                                    + " (range match)";
                            return s;
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            for (Field f : allFields(rc)) {
                if (f.getType() != int.class
                        || Modifier.isStatic(
                                f.getModifiers())) {
                    continue;
                }
                try {
                    int s = f.getInt(response);
                    if (s >= 100 && s <= 599) {
                        codeF = f;
                        codeHow = "int field " + f.getName();
                        return s;
                    }
                } catch (Throwable ignored) {
                }
            }
            return -1;
        }

        /** Class name + method summary for a response whose
         *  status could not be resolved by any path. */
        private static String shapeSummary(Class<?> rc) {
            StringBuilder sb = new StringBuilder();
            sb.append(rc.getName()).append(" methods:");
            int n = 0;
            for (Method m : allMethods(rc)) {
                if (n >= 24) {
                    sb.append(" …");
                    break;
                }
                if (n > 0) {
                    sb.append(",");
                }
                sb.append(" ").append(m.getName())
                        .append("(")
                        .append(m.getParameterTypes().length)
                        .append("):")
                        .append(m.getReturnType()
                                .getSimpleName());
                n++;
            }
            return sb.toString();
        }

        // --------------------------------------------------
        // okio Buffer handles (request dump + clone-read)
        // --------------------------------------------------

        /** Resolve the clone / size / read handles on a
         *  Buffer class. Read preference: a byte[]-returning
         *  readByteArray (0-arg, else 1-arg count), then a
         *  String-returning readUtf8 (same arities), then
         *  any 0-arg byte[] / String method. */
        private static void resolveBufferHandles(
                Class<?> bc) {
            if (bc == null || bc == bufferCls) {
                return;
            }
            bufferCls = bc;
            bufCloneM = null;
            bufSizeM = null;
            bufReadBytesM = null;
            bufReadStrM = null;
            bufReadTakesArg = false;
            List<Method> ms = allMethods(bc);
            // clone / size by NAME first: the Buffer type
            // carries other same-shaped accessors (e.g. a
            // complete-segment byte count is numeric and
            // 0-arg but is NOT the size).
            for (Method m : ms) {
                if (m.getParameterTypes().length == 0
                        && m.getReturnType() == bc
                        && "clone".equals(m.getName())) {
                    bufCloneM = m;
                }
                if (m.getParameterTypes().length == 0
                        && isNumLike(m.getReturnType())
                        && ("size".equals(m.getName())
                                || "getSize".equals(
                                        m.getName()))) {
                    bufSizeM = m;
                }
            }
            for (Method m : ms) {
                if (m.getParameterTypes().length == 0
                        && m.getReturnType() == bc
                        && bufCloneM == null) {
                    bufCloneM = m;
                }
                if (m.getParameterTypes().length == 0
                        && isNumLike(m.getReturnType())
                        && bufSizeM == null
                        && !"hashCode".equals(m.getName())) {
                    bufSizeM = m;
                }
            }
            Method b0 = null;
            Method b1 = null;
            Method s0 = null;
            Method s1 = null;
            Method anyB0 = null;
            Method anyS0 = null;
            for (Method m : ms) {
                Class<?>[] p = m.getParameterTypes();
                boolean named = "readByteArray"
                        .equals(m.getName());
                boolean namedS = "readUtf8"
                        .equals(m.getName());
                if (m.getReturnType() == byte[].class) {
                    if (p.length == 0) {
                        if (named) {
                            b0 = m;
                        } else if (anyB0 == null) {
                            anyB0 = m;
                        }
                    } else if (p.length == 1
                            && isNumLike(p[0]) && named) {
                        b1 = m;
                    }
                }
                if (m.getReturnType() == String.class) {
                    if (p.length == 0) {
                        if (namedS) {
                            s0 = m;
                        } else if (anyS0 == null
                                && !"toString".equals(
                                        m.getName())) {
                            anyS0 = m;
                        }
                    } else if (p.length == 1
                            && isNumLike(p[0]) && namedS) {
                        s1 = m;
                    }
                }
            }
            if (b0 != null) {
                bufReadBytesM = b0;
            } else if (b1 != null) {
                bufReadBytesM = b1;
                bufReadTakesArg = true;
            } else if (anyB0 != null) {
                bufReadBytesM = anyB0;
            } else if (s0 != null) {
                bufReadStrM = s0;
            } else if (s1 != null) {
                bufReadStrM = s1;
                bufReadTakesArg = true;
            } else if (anyS0 != null) {
                bufReadStrM = anyS0;
            }
        }

        /** The okio Buffer class by name, once per chain
         *  resolution (the shaded build may rename it, in
         *  which case the response clone-read derives it
         *  from a live buffer instance instead). */
        private static Class<?> bufferClassByName(
                ClassLoader cl) {
            if (bufferCls != null) {
                return bufferCls;
            }
            if (bufferNameTried) {
                return null;
            }
            bufferNameTried = true;
            try {
                Class<?> bc = Class.forName("okio.Buffer",
                        false, cl);
                resolveBufferHandles(bc);
                return bufferCls;
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static Object newBuffer() {
            if (bufferCls == null) {
                return null;
            }
            try {
                Constructor<?> ctor =
                        bufferCls.getDeclaredConstructor();
                ctor.setAccessible(true);
                return ctor.newInstance();
            } catch (Throwable t) {
                SwapLog.i("SWAP2 twin http: okio Buffer"
                        + " instantiation failed: "
                        + chain(t));
                return null;
            }
        }

        /** Read up to cap chars of text from a Buffer
         *  (clone or dump target). Consumes the buffer it
         *  is given — callers pass copies they own. */
        private static String readBufferText(Object buffer,
                long available, int cap) throws Exception {
            resolveBufferHandles(buffer.getClass());
            if (bufReadBytesM != null) {
                Object out;
                if (bufReadTakesArg) {
                    Class<?> pt = bufReadBytesM
                            .getParameterTypes()[0];
                    Object arg = pt == int.class
                            ? (Object) Integer.valueOf(
                                    (int) Math.min(
                                            available, cap))
                            : (Object) Long.valueOf(Math.min(
                                    available, cap));
                    out = bufReadBytesM.invoke(buffer, arg);
                } else {
                    out = bufReadBytesM.invoke(buffer);
                }
                if (out == null) {
                    return "";
                }
                byte[] b = (byte[]) out;
                return new String(b, "UTF-8");
            }
            if (bufReadStrM != null) {
                Object out;
                if (bufReadTakesArg) {
                    Class<?> pt = bufReadStrM
                            .getParameterTypes()[0];
                    Object arg = pt == int.class
                            ? (Object) Integer.valueOf(
                                    (int) Math.min(
                                            available, cap))
                            : (Object) Long.valueOf(Math.min(
                                    available, cap));
                    out = bufReadStrM.invoke(buffer, arg);
                } else {
                    out = bufReadStrM.invoke(buffer);
                }
                return out == null ? "" : String.valueOf(out);
            }
            return null;
        }

        private static long bufferSize(Object buffer) {
            try {
                resolveBufferHandles(buffer.getClass());
                if (bufSizeM != null) {
                    Object v = bufSizeM.invoke(buffer);
                    if (v instanceof Number) {
                        return ((Number) v).longValue();
                    }
                }
            } catch (Throwable ignored) {
            }
            return -1;
        }

        // --------------------------------------------------
        // Request body dump (chat path only)
        // --------------------------------------------------

        /** Locate the request's body object: a 0-arg
         *  accessor (name body/getBody first, else shape)
         *  whose value carries a writeTo-shaped method. */
        private static Object requestBodyOf(Object request) {
            Class<?> rc = request.getClass();
            try {
                if (rc == reqBodyForCls && reqBodyM != null) {
                    return reqBodyM.invoke(request);
                }
            } catch (Throwable ignored) {
            }
            List<Method> ms = allMethods(rc);
            List<Method> cands = new ArrayList<>();
            for (Method m : ms) {
                Class<?> rt = m.getReturnType();
                if (m.getParameterTypes().length != 0
                        || rt == void.class || isJdk(rt)) {
                    continue;
                }
                if ("body".equals(m.getName())
                        || "getBody".equals(m.getName())) {
                    cands.add(0, m);
                } else {
                    cands.add(m);
                }
            }
            for (Method m : cands) {
                try {
                    Object body = m.invoke(request);
                    if (body != null
                            && writeToOf(body) != null) {
                        reqBodyForCls = rc;
                        reqBodyM = m;
                        return body;
                    }
                } catch (Throwable ignored) {
                }
            }
            return null;
        }

        /** writeTo on a body class: the 1-param method
         *  NAMED writeTo wins; else a 1-param void method
         *  whose parameter is an interface the Buffer class
         *  implements (BufferedSink). */
        private static Method writeToOf(Object body) {
            Class<?> bc = body.getClass();
            if (bc == writeToForCls && writeToM != null) {
                return writeToM;
            }
            List<Method> ms = allMethods(bc);
            Method shape = null;
            for (Method m : ms) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length != 1) {
                    continue;
                }
                if ("writeTo".equals(m.getName())) {
                    writeToForCls = bc;
                    writeToM = m;
                    return m;
                }
                if (shape == null
                        && m.getReturnType() == void.class
                        && p[0].isInterface()
                        && (bufferCls == null
                                || p[0].isAssignableFrom(
                                        bufferCls))) {
                    shape = m;
                }
            }
            if (shape != null) {
                writeToForCls = bc;
                writeToM = shape;
            }
            return shape;
        }

        /** Dump the head of the request body. Returns true
         *  once a definitive line (dump / skipped /
         *  unavailable / failed) has been logged. The only
         *  false return is the retryable okio-Buffer-
         *  class-unresolved branch, which logs a deferred
         *  line pre-proceed and the definitive line on
         *  the last-chance pass. v0.24: EVERY branch logs
         *  in BOTH passes — v0.23 returned false silently
         *  from the pre-proceed pass for four branches,
         *  betting on the last-chance pass; when the
         *  caller's path gate failed, that pass never ran
         *  and the dump vanished without a trace. */
        private static boolean tryDumpRequestBody(
                Object request, boolean lastChance) {
            String pass = lastChance ? "final" : "pre";
            try {
            Object body;
            try {
                body = requestBodyOf(request);
            } catch (Throwable t) {
                SwapLog.i("SWAP2 twin http: request body dump"
                        + " failed (body resolve, " + pass
                        + "): " + chain(t));
                return true;
            }
            if (body == null) {
                SwapLog.i("SWAP2 twin http: request body"
                        + " dump unavailable (no body"
                        + " accessor with a writeTo on "
                        + request.getClass().getName()
                        + ", " + pass + ")");
                return true;
            }
            // One-shot bodies are NEVER written by the
            // tap: writeTo would consume the only copy
            // and the real send would go out empty. The
            // skip is reported in BOTH passes (v0.24).
            try {
                for (Method m : allMethods(
                        body.getClass())) {
                    if ("isOneShot".equals(m.getName())
                            && m.getParameterTypes().length
                                    == 0
                            && (m.getReturnType()
                                        == boolean.class
                                    || m.getReturnType()
                                        == Boolean.class)) {
                        Object v = m.invoke(body);
                        if (Boolean.TRUE.equals(v)) {
                            SwapLog.i("SWAP2 twin http:"
                                    + " request body"
                                    + " dump skipped"
                                    + " (one-shot body"
                                    + " — not consumed"
                                    + " for evidence, "
                                    + pass + ")");
                            return true;
                        }
                        break;
                    }
                }
            } catch (Throwable ignored) {
            }
            Method writeTo = writeToOf(body);
            if (writeTo == null) {
                SwapLog.i("SWAP2 twin http: request body"
                        + " dump unavailable (no"
                        + " writeTo-shaped method on "
                        + body.getClass().getName()
                        + ", " + pass + ")");
                return true;
            }
            ClassLoader cl = request.getClass()
                    .getClassLoader();
            if (bufferCls == null) {
                bufferClassByName(cl);
            }
            Object buffer = newBuffer();
            if (buffer == null) {
                if (lastChance) {
                    SwapLog.i("SWAP2 twin http: request body"
                            + " dump unavailable (okio"
                            + " Buffer class unresolved,"
                            + " final)");
                    return true;
                }
                // The one retryable branch: the response
                // side may still teach us the Buffer
                // class (clone-read resolves it from a
                // live buffer). It logs its deferral —
                // v0.23 returned false here in silence.
                SwapLog.i("SWAP2 twin http: request body"
                        + " dump deferred (okio Buffer"
                        + " class unresolved; retry after"
                        + " proceed)");
                return false;
            }
            try {
                // writeTo into OUR fresh Buffer (one-shot
                // bodies were refused above, so this body
                // is repeatable): the real send writes its
                // own copy. A failure here is logged and
                // never retried.
                writeTo.invoke(body, buffer);
            } catch (Throwable t) {
                SwapLog.i("SWAP2 twin http: request body dump"
                        + " failed (writeTo, " + pass + "): "
                        + chain(t));
                return true;
            }
            try {
                long size = bufferSize(buffer);
                String text = readBufferText(buffer,
                        size >= 0 ? size : 1200, 1200);
                if (text == null) {
                    SwapLog.i("SWAP2 twin http: request body"
                            + " dump unavailable (no read"
                            + " method on Buffer "
                            + bufferCls.getName() + ", "
                            + pass + ")");
                } else {
                    SwapLog.i("SWAP2 twin http: request body: "
                            + sanitize(text, 1200));
                }
            } catch (Throwable t) {
                SwapLog.i("SWAP2 twin http: request body dump"
                        + " failed (read, " + pass + "): "
                        + chain(t));
            }
            return true;
            } catch (Throwable t) {
                SwapLog.i("SWAP2 twin http: request body dump"
                        + " failed (unexpected, " + pass
                        + "): " + chain(t));
                return true;
            }
        }

        // --------------------------------------------------
        // Response logging
        // --------------------------------------------------

        private static void logResponse(String desc,
                Object response, long proceedMs)
                throws Exception {
            if (response == null) {
                SwapLog.i("SWAP2 twin http: " + desc
                        + " -> (null response) (proceed "
                        + proceedMs + "ms)");
                return;
            }
            int status = resolveStatus(response);
            SwapLog.i("SWAP2 twin http: " + desc + " -> "
                    + (status >= 0
                            ? String.valueOf(status) : "?")
                    + " (proceed " + proceedMs + "ms)");
            if (status < 0) {
                SwapLog.i("SWAP2 twin http: status unresolved"
                        + " — " + shapeSummary(
                                response.getClass()));
            } else if (codeHow != null) {
                SwapLog.i("SWAP2 twin http: status via "
                        + codeHow);
            }
            boolean ok = status >= 200 && status < 300;
            StringBuilder how = new StringBuilder();
            String text = responseBodyPrefix(response, ok,
                    how);
            if (!ok) {
                if (text != null) {
                    SwapLog.i("SWAP2 twin http: error body: "
                            + sanitize(text, 600)
                            + " [via " + how + "]");
                } else {
                    SwapLog.i("SWAP2 twin http: error body"
                            + " unreadable: " + how);
                }
            } else if (text != null && !text.isEmpty()) {
                SwapLog.i("SWAP2 twin http: first bytes: "
                        + sanitize(text, 200)
                        + " [via " + how + "]");
            } else {
                SwapLog.i("SWAP2 twin http: first bytes"
                        + " unavailable: " + how);
            }
        }

        /** Body prefix evidence. For 2xx, peek semantics
         *  only — the original body keeps every byte for
         *  the real reader. For non-2xx (v0.24), Route 0
         *  reads the body whole by direct consume (safe:
         *  an error body is discarded or error-read by
         *  the real client anyway), Route 1 is peekBody
         *  on the response (name first, then the v0.22
         *  shape), Route 2 (the fallback v0.23 adds) asks
         *  the body's source to buffer up to the cap
         *  (peekBody's own first step), CLONES its
         *  buffer, and reads the prefix from the clone —
         *  the shared buffer's positions are never
         *  touched; and when the clone/read shapes miss
         *  on a non-2xx, the last resort hard-reads the
         *  prefix out of the live buffer (fi.k). `how`
         *  accumulates the step-by-step outcome so a
         *  total miss still explains itself. */
        private static String responseBodyPrefix(
                Object response, boolean ok,
                StringBuilder how) {
            long cap = ok ? 256L : 8192L;
            // v0.24 Route 0 (non-2xx only): direct
            // consume. peekBody and the buffer clone
            // both missed their shapes on this fork
            // (v0.23 device run), and an error body is
            // small and read-then-dropped by the real
            // client anyway — so for errors we read the
            // body whole through its own bytes/string-
            // shaped accessor. 2xx streams never take
            // this route (peek semantics only there).
            if (!ok) {
                String consumed = consumeBodyText(response,
                        how);
                if (consumed != null) {
                    return consumed;
                }
            }
            // Route 1: peekBody.
            try {
                Method peek = peekOf(response.getClass());
                if (peek == null) {
                    how.append("peekBody: no method; ");
                } else {
                    Class<?> pt =
                            peek.getParameterTypes()[0];
                    Object arg = pt == int.class
                            ? (Object) Integer.valueOf(
                                    (int) cap)
                            : (Object) Long.valueOf(cap);
                    Object peeked = peek.invoke(response,
                            arg);
                    String text = bodyText(peeked);
                    if (text != null) {
                        how.append("peekBody");
                        return text;
                    }
                    how.append("peekBody: body text"
                            + " unreadable; ");
                }
            } catch (Throwable t) {
                how.append("peekBody threw ")
                        .append(t.getClass().getSimpleName())
                        .append("; ");
            }
            // Route 2: source -> buffer -> clone -> read.
            Object body;
            try {
                body = responseBodyOf(response);
            } catch (Throwable t) {
                how.append("body resolve threw ")
                        .append(chain(t)).append("; ");
                return null;
            }
            if (body == null) {
                how.append("no body accessor on response");
                return null;
            }
            Object source = sourceOf(body, how);
            if (source == null) {
                return null;
            }
            // Ask the source to pull up to cap bytes into
            // its buffer (what peekBody does first). On a
            // streaming body this waits for the first
            // chunk — the same wait peekBody imposes.
            try {
                Method req = sourceRequestOf(source);
                if (req != null) {
                    Class<?> pt =
                            req.getParameterTypes()[0];
                    Object arg = pt == int.class
                            ? (Object) Integer.valueOf(
                                    (int) cap)
                            : (Object) Long.valueOf(cap);
                    req.invoke(source, arg);
                }
            } catch (Throwable ignored) {
                // EOF / closed early: read what is there.
            }
            Object buffer = bufferOf(source, how);
            if (buffer == null) {
                return null;
            }
            // A live buffer teaches us the okio Buffer
            // class (feeds the request-body dump when the
            // class name was shaded away).
            resolveBufferHandles(buffer.getClass());
            Object clone = null;
            try {
                if (bufCloneM != null) {
                    clone = bufCloneM.invoke(buffer);
                }
            } catch (Throwable t) {
                how.append("buffer clone threw ")
                        .append(chain(t)).append("; ");
            }
            if (clone == null) {
                how.append("no clone-shaped method on"
                        + " buffer "
                        + buffer.getClass().getName()
                        + "; ");
                if (!ok) {
                    // v0.24 last resort: hard-read the
                    // prefix out of the LIVE buffer (the
                    // source was already asked to buffer
                    // up to cap above; consuming an error
                    // body is safe).
                    return hardReadBufferPrefix(buffer,
                            how);
                }
                return null;
            }
            long size = bufferSize(clone);
            if (size == 0) {
                how.append("source clone (0 bytes"
                        + " buffered)");
                return "";
            }
            try {
                String text = readBufferText(clone,
                        size >= 0 ? size : cap,
                        (int) cap);
                if (text == null) {
                    how.append("no read method on buffer "
                            + buffer.getClass().getName()
                            + "; ");
                    if (!ok) {
                        return hardReadBufferPrefix(buffer,
                                how);
                    }
                    return null;
                }
                how.append("source clone");
                return text;
            } catch (Throwable t) {
                how.append("clone read threw ")
                        .append(chain(t));
                return null;
            }
        }

        /** v0.24: whole-read an ERROR body through its
         *  own accessor (direct consume — the real
         *  client discards or error-reads an error body
         *  anyway, so consuming it changes nothing).
         *  Candidates, walked over the class hierarchy:
         *  a method NAMED string/getString/bytes/
         *  getBytes first, then by shape — a 0-arg
         *  byte[] return, then a 0-arg String return
         *  (toString excluded). Returns null (with `how`
         *  filled) when the body has no whole-read
         *  shape — i.e. it is a streaming body; the
         *  caller then falls back to peek / clone /
         *  hard-read. */
        private static String consumeBodyText(
                Object response, StringBuilder how) {
            Object body;
            try {
                body = responseBodyOf(response);
            } catch (Throwable t) {
                how.append("consume: body resolve threw ")
                        .append(chain(t)).append("; ");
                return null;
            }
            if (body == null) {
                how.append("consume: no body accessor; ");
                return null;
            }
            Method namedBytes = null;
            Method namedStr = null;
            Method shapeBytes = null;
            Method shapeStr = null;
            for (Method m : allMethods(body.getClass())) {
                if (m.getParameterTypes().length != 0) {
                    continue;
                }
                Class<?> rt = m.getReturnType();
                String n = m.getName();
                if (rt == byte[].class) {
                    if (("bytes".equals(n)
                            || "getBytes".equals(n))
                            && namedBytes == null) {
                        namedBytes = m;
                    } else if (shapeBytes == null) {
                        shapeBytes = m;
                    }
                } else if (rt == String.class
                        && !"toString".equals(n)) {
                    if (("string".equals(n)
                            || "getString".equals(n))
                            && namedStr == null) {
                        namedStr = m;
                    } else if (shapeStr == null) {
                        shapeStr = m;
                    }
                }
            }
            Method[] order = {namedBytes, namedStr,
                    shapeBytes, shapeStr};
            for (Method m : order) {
                if (m == null) {
                    continue;
                }
                try {
                    Object v = m.invoke(body);
                    if (v == null) {
                        how.append("consume via ")
                                .append(m.getName())
                                .append(" -> null; ");
                        continue;
                    }
                    how.append("direct consume via ")
                            .append(m.getName());
                    return v instanceof byte[]
                            ? new String((byte[]) v, "UTF-8")
                            : String.valueOf(v);
                } catch (Throwable t) {
                    how.append("consume via ")
                            .append(m.getName())
                            .append(" threw ")
                            .append(t.getClass()
                                    .getSimpleName())
                            .append("; ");
                }
            }
            how.append("consume: no whole-read method on"
                    + " body ")
                    .append(body.getClass().getName())
                    .append("; ");
            return null;
        }

        /** v0.24 last resort for an ERROR body whose
         *  buffer (fi.k on device) has neither a clone
         *  shape nor a read shape: dump the buffer's
         *  field/method shape for the record, then
         *  hard-read a prefix — (a) a read method on the
         *  LIVE buffer (consuming is fine on this
         *  path), (b) a byte[] field on the buffer,
         *  (c) one hop down: a segment-shaped field's
         *  own byte[] (with its int fields read as
         *  pos/limit when they form a sane range). The
         *  caller has already asked the source to
         *  buffer up to the cap. */
        private static String hardReadBufferPrefix(
                Object buffer, StringBuilder how) {
            Class<?> bc = buffer.getClass();
            SwapLog.i("SWAP2 twin http: buffer " + bc.getName()
                    + " shape: " + shapeDump(bc));
            // (a) read method on the live buffer.
            try {
                long size = bufferSize(buffer);
                String text = readBufferText(buffer,
                        size >= 0 ? size : 8192, 600);
                if (text != null && !text.isEmpty()) {
                    how.append("buffer live read");
                    return text;
                }
                how.append("buffer live read empty; ");
            } catch (Throwable t) {
                how.append("buffer live read threw ")
                        .append(chain(t)).append("; ");
            }
            // (b) byte[] field on the buffer itself.
            try {
                for (Field f : allFields(bc)) {
                    if (f.getType() == byte[].class) {
                        byte[] data =
                                (byte[]) f.get(buffer);
                        if (data != null && data.length > 0) {
                            how.append("buffer byte[] field ")
                                    .append(f.getName());
                            return new String(data, 0,
                                    Math.min(data.length,
                                            600),
                                    "UTF-8");
                        }
                    }
                }
            } catch (Throwable t) {
                how.append("buffer field read threw ")
                        .append(chain(t)).append("; ");
            }
            // (c) one hop down: a segment-shaped field
            // (non-JDK object) carrying its own byte[].
            try {
                for (Field f : allFields(bc)) {
                    Class<?> ft = f.getType();
                    if (ft.isPrimitive() || isJdk(ft)
                            || ft == bc) {
                        continue;
                    }
                    Object seg = f.get(buffer);
                    if (seg == null) {
                        continue;
                    }
                    SwapLog.i("SWAP2 twin http: buffer"
                            + " segment field "
                            + f.getName() + " ("
                            + ft.getName() + ") shape: "
                            + shapeDump(ft));
                    byte[] data = null;
                    List<Integer> ints = new ArrayList<>();
                    for (Field sf : allFields(ft)) {
                        if (sf.getType() == byte[].class
                                && data == null) {
                            data = (byte[]) sf.get(seg);
                        } else if (sf.getType()
                                == int.class) {
                            ints.add(Integer.valueOf(
                                    sf.getInt(seg)));
                        }
                    }
                    if (data != null && data.length > 0) {
                        if (ints.size() >= 2) {
                            int a = ints.get(0).intValue();
                            int b = ints.get(1).intValue();
                            if (a >= 0 && b > a
                                    && b <= data.length) {
                                how.append("segment byte[]"
                                        + " field"
                                        + " (pos/limit)");
                                return new String(data, a,
                                        Math.min(b - a, 600),
                                        "UTF-8");
                            }
                        }
                        how.append("segment byte[] field");
                        return new String(data, 0,
                                Math.min(data.length, 600),
                                "UTF-8");
                    }
                }
            } catch (Throwable t) {
                how.append("segment read threw ")
                        .append(chain(t)).append("; ");
            }
            how.append("buffer hard read: no byte[]"
                    + " reachable");
            return null;
        }

        /** Fields + methods of a class on one line, for
         *  shape forensics (fi.k and its segment). */
        private static String shapeDump(Class<?> cls) {
            StringBuilder sb = new StringBuilder();
            sb.append("fields=[");
            boolean first = true;
            for (Field f : allFields(cls)) {
                if (!first) {
                    sb.append(", ");
                }
                first = false;
                sb.append(f.getName()).append(":")
                        .append(f.getType().getSimpleName());
            }
            sb.append("] methods=[");
            first = true;
            int n = 0;
            for (Method m : allMethods(cls)) {
                if (n >= 24) {
                    sb.append(", …");
                    break;
                }
                if (!first) {
                    sb.append(", ");
                }
                first = false;
                sb.append(m.getName()).append("(")
                        .append(m.getParameterTypes().length)
                        .append("):")
                        .append(m.getReturnType()
                                .getSimpleName());
                n++;
            }
            sb.append("]");
            return sb.toString();
        }

        private static Method peekOf(Class<?> rc) {
            if (rc == peekForCls) {
                return peekM;
            }
            peekForCls = rc;
            peekM = null;
            List<Method> ms = allMethods(rc);
            for (Method m : ms) {
                Class<?>[] p = m.getParameterTypes();
                if ("peekBody".equals(m.getName())
                        && p.length == 1
                        && isNumLike(p[0])
                        && !isJdk(m.getReturnType())) {
                    peekM = m;
                    return m;
                }
            }
            for (Method m : ms) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 1
                        && (p[0] == long.class
                                || p[0] == int.class)
                        && m.getReturnType() != rc
                        && !m.getReturnType()
                                .isPrimitive()) {
                    peekM = m;
                    return m;
                }
            }
            return null;
        }

        /** The response's body object: name body/getBody
         *  first, else the 0-arg object accessor whose
         *  value carries a source-shaped method. */
        private static Object responseBodyOf(Object response)
                throws Exception {
            Class<?> rc = response.getClass();
            if (rc == respBodyForCls && respBodyM != null) {
                return respBodyM.invoke(response);
            }
            List<Method> ms = allMethods(rc);
            List<Method> cands = new ArrayList<>();
            for (Method m : ms) {
                Class<?> rt = m.getReturnType();
                if (m.getParameterTypes().length != 0
                        || rt == void.class || isJdk(rt)) {
                    continue;
                }
                if ("body".equals(m.getName())
                        || "getBody".equals(m.getName())) {
                    cands.add(0, m);
                } else {
                    cands.add(m);
                }
            }
            for (Method m : cands) {
                try {
                    Object body = m.invoke(response);
                    if (body != null
                            && sourceOf(body,
                                    new StringBuilder())
                                    != null) {
                        respBodyForCls = rc;
                        respBodyM = m;
                        return body;
                    }
                } catch (Throwable ignored) {
                }
            }
            return null;
        }

        /** body.source(): name first, else the 0-arg
         *  object accessor whose value carries a
         *  buffer-shaped accessor. */
        private static Object sourceOf(Object body,
                StringBuilder how) {
            Class<?> bc = body.getClass();
            try {
                if (bc == srcForCls && srcM != null) {
                    return srcM.invoke(body);
                }
            } catch (Throwable ignored) {
            }
            List<Method> ms = allMethods(bc);
            List<Method> cands = new ArrayList<>();
            for (Method m : ms) {
                Class<?> rt = m.getReturnType();
                if (m.getParameterTypes().length != 0
                        || rt == void.class || isJdk(rt)) {
                    continue;
                }
                if ("source".equals(m.getName())
                        || "getSource".equals(m.getName())) {
                    cands.add(0, m);
                } else {
                    cands.add(m);
                }
            }
            for (Method m : cands) {
                try {
                    Object src = m.invoke(body);
                    if (src != null
                            && bufferOf(src,
                                    new StringBuilder())
                                    != null) {
                        srcForCls = bc;
                        srcM = m;
                        return src;
                    }
                } catch (Throwable ignored) {
                }
            }
            how.append("no source accessor on body "
                    + bc.getName() + "; ");
            return null;
        }

        /** source.getBuffer(): name first, else a 0-arg
         *  accessor returning a type different from the
         *  source's own (and not the source itself). */
        private static Object bufferOf(Object source,
                StringBuilder how) {
            Class<?> sc = source.getClass();
            try {
                if (sc == srcForCls && srcBufM != null) {
                    return srcBufM.invoke(source);
                }
            } catch (Throwable ignored) {
            }
            List<Method> ms = allMethods(sc);
            List<Method> cands = new ArrayList<>();
            for (Method m : ms) {
                Class<?> rt = m.getReturnType();
                if (m.getParameterTypes().length != 0
                        || rt == void.class || isJdk(rt)
                        || rt == sc) {
                    continue;
                }
                if ("getBuffer".equals(m.getName())
                        || "buffer".equals(m.getName())) {
                    cands.add(0, m);
                } else {
                    cands.add(m);
                }
            }
            for (Method m : cands) {
                try {
                    Object buf = m.invoke(source);
                    if (buf != null && buf != source) {
                        srcForCls = sc;
                        srcBufM = m;
                        return buf;
                    }
                } catch (Throwable ignored) {
                }
            }
            how.append("no buffer accessor on source "
                    + sc.getName() + "; ");
            return null;
        }

        /** source.request(byteCount): name first, else
         *  the 1-param numeric method returning boolean.
         *  May legitimately stay unresolved — the clone
         *  read then covers only what is already
         *  buffered. */
        private static Method sourceRequestOf(Object source) {
            Class<?> sc = source.getClass();
            if (sc == srcForCls && srcReqM != null) {
                return srcReqM;
            }
            Method shape = null;
            for (Method m : allMethods(sc)) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length != 1 || !isNumLike(p[0])
                        || (m.getReturnType() != boolean.class
                                && m.getReturnType()
                                        != Boolean.class)) {
                    continue;
                }
                if ("request".equals(m.getName())) {
                    srcReqM = m;
                    return m;
                }
                if (shape == null) {
                    shape = m;
                }
            }
            if (shape != null) {
                srcReqM = shape;
            }
            return shape;
        }

        private static String bodyText(Object body)
                throws Exception {
            if (body == null) {
                return null;
            }
            Class<?> bc = body.getClass();
            if (bc != bodyTextForCls) {
                bodyTextForCls = bc;
                bodyStringM = null;
                bodyBytesM = null;
                for (Method m : allMethods(bc)) {
                    if (m.getParameterTypes().length != 0) {
                        continue;
                    }
                    if (m.getReturnType() == String.class
                            && bodyStringM == null
                            && !"toString".equals(
                                    m.getName())) {
                        bodyStringM = m;
                    }
                    if (m.getReturnType() == byte[].class
                            && bodyBytesM == null) {
                        bodyBytesM = m;
                    }
                }
            }
            if (bodyStringM != null) {
                Object s = bodyStringM.invoke(body);
                return s == null ? null : String.valueOf(s);
            }
            if (bodyBytesM != null) {
                byte[] b = (byte[]) bodyBytesM.invoke(body);
                return b == null
                        ? null : new String(b, "UTF-8");
            }
            return null;
        }

        /** One line, capped: newlines escaped, control
         *  characters blanked. Body text only — headers
         *  (and with them the key) are never read here. */
        private static String sanitize(String s, int cap) {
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
    }

    // ------------------------------------------------------------------
    // Fork entry points (called from ProbeEntry hookers)
    // ------------------------------------------------------------------

    /** chatStream fork. Returns the twin's Flow, or null for
     *  passthrough (caller must proceed with the original). */
    static Object forkChatStream(ClassLoader cl, Object module,
            Object thisObj, Object request, Method chatStreamM) {
        StringBuilder detail = new StringBuilder();
        Layout l = layout(cl, thisObj.getClass(),
                request == null ? null : request.getClass());
        if (l == null) {
            SwapLog.i("SWAP2 chatStream -> passthrough"
                    + " (layout unresolved)");
            return null;
        }
        String src = classify2(request, l.callerField, detail);
        AgentSwapConfig.Config cfg = AgentSwapConfig.load();
        if (!"agent".equals(src)) {
            SwapLog.i("SWAP2 chatStream src=" + src + " " + detail
                    + " -> passthrough (not agent)");
            return null;
        }
        if (cfg.enabled && cfg.freeMode()) {
            // v0.29 free mode: no fork — flip the caller
            // and let the original flow carry the mutated
            // request down Aicy's own free road. No key
            // is required (or used) in this mode.
            // v955: 机器人工具的提示词广告挂翻转点
            // （free 模式下必火的那道缝，探针 v0.65
            // 口径）——tools 数组注入骑序列化出口，
            // 两条广告、两种模式都挂。
            RobotTool.advertiseViaPrompt(module,
                    request, "free-flip");
            tryFreeFlip(request, l);
            return null;
        }
        if (!cfg.enabled) {
            SwapLog.i("SWAP2 chatStream src=agent " + detail
                    + " -> passthrough (swap off, config via="
                    + cfg.via + ")");
            return null;
        }
        if (cfg.key.length() == 0) {
            SwapLog.i("SWAP2 chatStream src=agent " + detail
                    + " -> passthrough (no api key configured)");
            return null;
        }
        SwapLog.i("SWAP2 chatStream src=agent " + detail
                + " -> FORK model=" + cfg.model
                + " host=" + hostOf(cfg.base));
        // v955: 提示词广告挂分叉点——赶在分身序列化
        // 之前追加到请求对象上，key 路与数组注入同
        // 行（两条广告、两种模式都挂）。
        RobotTool.advertiseViaPrompt(module, request,
                "key-fork");
        try {
            Object t = twin(cl, l, thisObj, cfg);
            ensureTwinStreamClean(l, thisObj, t,
                    "chatStream");
            Object flow = l.chatStreamM.invoke(t, request);
            SwapLog.i("SWAP2 chatStream fork OK (twin flow"
                    + " returned; native client sends to host="
                    + hostOf(cfg.base) + ")");
            Object fixedFlow = ToolFix.wrapFlow(cl, flow);
            return fixedFlow != null ? fixedFlow : flow;
        } catch (Throwable t) {
            SwapLog.i("SWAP2 chatStream fork failed: " + unwrap(t)
                    + " -> fail-open original");
            return null;
        }
    }

    /** chat() (non-stream) fork. Returns {result} when the
     *  twin handled the call, null for passthrough. */
    static Object[] forkChat(ClassLoader cl, Object module,
            Object thisObj, Object request, Object cont,
            Method chatM) {
        StringBuilder detail = new StringBuilder();
        Layout l = layout(cl, thisObj.getClass(),
                request == null ? null : request.getClass());
        if (l == null) {
            SwapLog.i("SWAP2 chat -> passthrough"
                    + " (layout unresolved)");
            return null;
        }
        String src = classify2(request, l.callerField, detail);
        AgentSwapConfig.Config cfg = AgentSwapConfig.load();
        if (!"agent".equals(src)) {
            SwapLog.i("SWAP2 chat src=" + src + " " + detail
                    + " -> passthrough (not agent)");
            return null;
        }
        if (cfg.enabled && cfg.freeMode()) {
            // v0.29 free mode: same caller flip as
            // chatStream — original flow, mutated request.
            // v955: 提示词广告同 chatStream 口径挂
            // 翻转点。
            RobotTool.advertiseViaPrompt(module,
                    request, "free-flip");
            tryFreeFlip(request, l);
            return null;
        }
        if (!cfg.enabled || cfg.key.length() == 0) {
            SwapLog.i("SWAP2 chat src=agent " + detail
                    + " -> passthrough (enabled=" + cfg.enabled
                    + " keyLen=" + cfg.key.length() + ")");
            return null;
        }
        SwapLog.i("SWAP2 chat src=agent " + detail
                + " -> FORK model=" + cfg.model
                + " host=" + hostOf(cfg.base));
        // v955: 提示词广告同 chatStream 口径挂分叉点。
        RobotTool.advertiseViaPrompt(module, request,
                "key-fork");
        if (l.chatM == null) {
            SwapLog.i("SWAP2 chat src=agent " + detail
                    + " -> passthrough (no chat method"
                    + " resolved)");
            return null;
        }
        try {
            Object t = twin(cl, l, thisObj, cfg);
            ensureTwinStreamClean(l, thisObj, t, "chat");
            Object r = l.chatM.invoke(t, request, cont);
            SwapLog.i("SWAP2 chat fork OK (delegated to twin)");
            return new Object[]{r};
        } catch (Throwable t) {
            SwapLog.i("SWAP2 chat fork failed: " + unwrap(t)
                    + " -> fail-open original");
            return null;
        }
    }

    /** Original client closed: close the twin's clean clients. */
    static void onOriginalClosed(Object original) {
        try {
            Object t = TWINS.remove(original);
            if (t != null) {
                TWIN_STREAM.remove(t);
            }
            List<Object> cs = TWIN_CLIENTS.remove(original);
            if (cs != null) {
                for (Object c : cs) {
                    try {
                        Method m = c.getClass().getMethod("close");
                        m.invoke(c);
                    } catch (Throwable ignored) {
                    }
                }
                SwapLog.i("SWAP2 twin clients closed (" + cs.size()
                        + ")");
            }
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------
    // Routing observatory (log-only; rewrites NOTHING)
    // ------------------------------------------------------------------

    private static final Map<String, AtomicInteger> OBS_SEEN =
            new ConcurrentHashMap<>();

    /** Resolve the routing resolution method c(ModelFunction,
     *  String) on the ConfiguredModelClientRouter base class,
     *  structurally. Returns null (with a MISS line) when the
     *  shape is not found. */
    static Method resolveResolutionMethod(ClassLoader cl,
            Class<?> clientCls) {
        // Direct: the abstract router base class.
        try {
            Class<?> o = Class.forName(
                    "com.flyme.agentos.llm.impl.routing.o",
                    false, cl);
            Method m = findResolutionMethod(o);
            if (m != null) {
                SwapLog.i("SWAP2 observatory: resolution method"
                        + " found on " + o.getName()
                        + " (direct name)");
                return m;
            }
        } catch (Throwable ignored) {
        }
        // Fallback: binding class via the delegateSlot
        // continuation's this$0, then walk its field types'
        // superclass chains.
        try {
            Class<?> cont = Class.forName(
                    "com.flyme.agentos.llm.impl.routing"
                            + ".LlmBindings$LlmClientBinding"
                            + "$delegateSlot$2",
                    false, cl);
            Field f0 = cont.getDeclaredField("this$0");
            Class<?> binding = f0.getType();
            for (Field f : binding.getDeclaredFields()) {
                Class<?> t = f.getType();
                for (Class<?> c = t; c != null;
                        c = c.getSuperclass()) {
                    Method m = findResolutionMethod(c);
                    if (m != null) {
                        SwapLog.i("SWAP2 observatory: resolution"
                                + " method found on " + c.getName()
                                + " (via binding field "
                                + f.getName() + ")");
                        return m;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        SwapLog.i("SWAP2 MISS observatory: routing resolution"
                + " method not found — observatory disabled"
                + " (swap itself unaffected)");
        return null;
    }

    private static Method findResolutionMethod(Class<?> cls) {
        for (Method m : cls.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (p.length == 2
                    && p[0].getName().equals(
                            "com.flyme.agentos.core.ModelFunction")
                    && p[1] == String.class
                    && m.getReturnType() != void.class) {
                m.setAccessible(true);
                return m;
            }
        }
        return null;
    }

    /** Log one resolution: function -> profile id + endpoint
     *  host. Log-only evidence; throttled per function except
     *  during delegate creation. Reads only the RESOLUTION
     *  RESULT (never a ChatRequest).
     *  v0.31: for the multimodal functions (IMAGE_ANALYSIS /
     *  VIDEO_ANALYSIS) the identified profile object is also
     *  dumped field by field (see dumpMmProfile) — wei wants
     *  to know which model the separate image/video channel
     *  runs on. Observation only; nothing is rewritten. */
    static void observeResolution(Object fnEnum, Object result) {
        try {
            String fn = fnEnum instanceof Enum
                    ? ((Enum<?>) fnEnum).name()
                    : String.valueOf(fnEnum);
            boolean mm = isMmFunction(fn);
            boolean creating = stackContains("delegateSlot");
            AtomicInteger n = OBS_SEEN.computeIfAbsent(fn,
                    k -> new AtomicInteger());
            boolean showRoute = n.incrementAndGet() <= 2
                    || creating;
            boolean showMm = false;
            if (mm) {
                AtomicInteger mn = MM_SEEN.computeIfAbsent(
                        fn, k -> new AtomicInteger());
                showMm = mn.incrementAndGet() <= 5
                        || creating;
            }
            if (!showRoute && !showMm) {
                return;
            }
            String profile = "?";
            String host = "?";
            Object profileObj = null;
            if (result != null) {
                for (Field f : result.getClass()
                        .getDeclaredFields()) {
                    try {
                        f.setAccessible(true);
                        Object v = f.get(result);
                        if (v == null) {
                            continue;
                        }
                        String id = null;
                        String ep = null;
                        for (Field pf : v.getClass()
                                .getDeclaredFields()) {
                            if (pf.getType() != String.class) {
                                continue;
                            }
                            pf.setAccessible(true);
                            Object sv = pf.get(v);
                            if (sv == null) {
                                continue;
                            }
                            String s = (String) sv;
                            if (s.contains("://")) {
                                ep = s;
                            } else if (id == null) {
                                id = s;
                            }
                        }
                        if (ep != null) {
                            profile = id == null ? "?" : id;
                            host = hostOf(ep);
                            profileObj = v;
                            break;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
            if (showRoute) {
                SwapLog.i("SWAP2 route fn=" + fn + " profile="
                        + profile
                        + " host=" + host
                        + " (observatory only — no rewrite;"
                        + " the shared binding is never"
                        + " touched)");
            }
            if (showMm) {
                dumpMmProfile(fn, result, profileObj);
            }
        } catch (Throwable t) {
            SwapLog.i("SWAP2 observatory error: " + t);
        }
    }

    // ------------------------------------------------------------------
    // v0.31 — multimodal channel observation (log + dump ONLY)
    //
    // Device evidence (log taskagent-probe_47): when wei
    // sends a picture, recognition does NOT ride the chat
    // request — it resolves through its own model-function
    // binding, fn=IMAGE_ANALYSIS (and VIDEO_ANALYSIS),
    // profile=default-multimodal, same router host. This
    // section only LOOKS at that channel: it dumps the
    // resolved profile's scalar fields (which model /
    // provider / endpoint it carries) and, at the
    // serialization exit, saves the raw request JSON of
    // multimodal-analysis requests to a separate file.
    // Nothing is modified, flipped, cleaned or rerouted.
    // ------------------------------------------------------------------

    private static final Map<String, AtomicInteger> MM_SEEN =
            new ConcurrentHashMap<>();

    private static boolean isMmFunction(String fn) {
        return "IMAGE_ANALYSIS".equals(fn)
                || "VIDEO_ANALYSIS".equals(fn);
    }

    /** Dump every readable scalar field of the resolution
     *  result and of the profile object identified inside
     *  it, one `SWAP2 mm-profile:` line per field, then a
     *  summary line with the count of fields read. Fields
     *  that cannot be read are skipped silently (the count
     *  in the summary is what was actually read). Secret-
     *  looking fields (name mentions key / token / secret
     *  / password / auth / credential) are NEVER printed —
     *  only their length. Long strings are truncated. */
    private static void dumpMmProfile(String fn,
            Object result, Object profileObj) {
        int total = 0;
        try {
            if (result != null) {
                total += dumpMmScalars(fn, "result",
                        result, 0);
            }
            if (profileObj != null
                    && profileObj != result) {
                total += dumpMmScalars(fn, "profile",
                        profileObj, 0);
            }
            SwapLog.i("SWAP2 mm-profile: fn=" + fn
                    + " scalar fields read=" + total);
        } catch (Throwable t) {
            SwapLog.i("SWAP2 mm-profile: fn=" + fn
                    + " dump error: " + t
                    + " (fields read so far=" + total + ")");
        }
    }

    /** Recursive scalar dump of one object's declared
     *  fields (own class + superclasses). Non-scalar
     *  object fields are recursed into while depth < 2
     *  (so a profile's nested model/config object is
     *  covered); collections of scalars print joined;
     *  maps print size only. Returns the number of scalar
     *  fields actually read and printed. */
    private static int dumpMmScalars(String fn, String path,
            Object obj, int depth) {
        int read = 0;
        for (Class<?> c = obj.getClass(); c != null
                && c != Object.class;
                c = c.getSuperclass()) {
            Field[] fs;
            try {
                fs = c.getDeclaredFields();
            } catch (Throwable t) {
                continue;
            }
            for (Field f : fs) {
                if (Modifier.isStatic(f.getModifiers())) {
                    continue;
                }
                Object v;
                try {
                    f.setAccessible(true);
                    v = f.get(obj);
                } catch (Throwable t) {
                    continue; // unreadable: skip
                }
                String p = path + "." + f.getName();
                String tn = f.getType().getSimpleName();
                if (v == null) {
                    if (isScalarType(f.getType())) {
                        SwapLog.i("SWAP2 mm-profile: fn=" + fn
                                + " " + p + " (" + tn
                                + ") = null");
                        read++;
                    }
                    continue;
                }
                if (v instanceof String
                        || v instanceof Number
                        || v instanceof Boolean
                        || v instanceof Character
                        || v instanceof Enum) {
                    SwapLog.i("SWAP2 mm-profile: fn=" + fn
                            + " " + p + " (" + tn + ") = "
                            + mmScalarText(f.getName(),
                                    String.valueOf(v)));
                    read++;
                    continue;
                }
                if (v instanceof java.util.Collection) {
                    java.util.Collection<?> col =
                            (java.util.Collection<?>) v;
                    boolean allScalar = true;
                    StringBuilder sb = new StringBuilder();
                    for (Object e : col) {
                        if (e != null
                                && !(e instanceof String
                                || e instanceof Number
                                || e instanceof Boolean
                                || e instanceof Enum)) {
                            allScalar = false;
                            break;
                        }
                        if (sb.length() > 0) {
                            sb.append(',');
                        }
                        sb.append(e);
                    }
                    if (allScalar) {
                        SwapLog.i("SWAP2 mm-profile: fn=" + fn
                                + " " + p + " (" + tn
                                + ") = [" + sb + "]");
                        read++;
                    } else {
                        SwapLog.i("SWAP2 mm-profile: fn=" + fn
                                + " " + p + " (" + tn
                                + ") collection size="
                                + col.size()
                                + " (non-scalar elements,"
                                + " not dumped)");
                    }
                    continue;
                }
                if (v instanceof java.util.Map) {
                    SwapLog.i("SWAP2 mm-profile: fn=" + fn
                            + " " + p + " (" + tn + ") map"
                            + " size="
                            + ((java.util.Map<?, ?>) v).size()
                            + " (entries not dumped)");
                    continue;
                }
                if (depth < 2
                        && !v.getClass().getName()
                                .startsWith("java.")
                        && !v.getClass().getName()
                                .startsWith("kotlin.")) {
                    read += dumpMmScalars(fn, p, v,
                            depth + 1);
                }
            }
        }
        return read;
    }

    private static boolean isScalarType(Class<?> t) {
        return t == String.class
                || Number.class.isAssignableFrom(t)
                || t == Boolean.class || t == boolean.class
                || t == Character.class || t == char.class
                || t.isEnum()
                || t.isPrimitive();
    }

    /** Render a scalar value for the mm-profile log:
     *  secret-looking field names are redacted to a
     *  length, long values are truncated. */
    private static String mmScalarText(String fieldName,
            String v) {
        String ln = fieldName.toLowerCase(
                java.util.Locale.US);
        if (ln.contains("key") || ln.contains("token")
                || ln.contains("secret")
                || ln.contains("password")
                || ln.contains("auth")
                || ln.contains("credential")) {
            return "<redacted len=" + v.length() + ">";
        }
        if (v.length() > 160) {
            return v.substring(0, 160) + "…(len="
                    + v.length() + ")";
        }
        return v;
    }

    // ------------------------------------------------------------------
    // v0.25 — request cleaning at the serialization exit
    // ------------------------------------------------------------------

    /** The ten Meizu-private top-level keys Aicy's hand
     *  writer puts into the chat request JSON (source-
     *  verified on 13.0.82). Only these are stripped;
     *  everything else stays byte-identical. */
    private static final Set<String> PRIVATE_TOP_KEYS =
            new HashSet<>(Arrays.asList(
                    "tier_id", "request_id", "caller",
                    "session_id", "chat_turn", "loop_turn",
                    "catalog_version", "catalog_md5",
                    "app_version", "message_id"));

    /** v0.27: the thinking parameter group. The
     *  serializer derives these from the ORIGINAL
     *  (Meizu catalog) model name — the v0.26 dump
     *  carried enable_thinking:false, computed for
     *  qwen3.8-flash — so once the top-level model is
     *  rewritten to the swap model they no longer
     *  apply. Stripped alongside the private keys and
     *  reported in the same stripped list. */
    private static final Set<String> THINKING_TOP_KEYS =
            new HashSet<>(Arrays.asList(
                    "thinking", "reasoning_effort",
                    "enable_thinking", "thinking_budget"));

    private static boolean isStrippedTopKey(String k) {
        return PRIVATE_TOP_KEYS.contains(k)
                || THINKING_TOP_KEYS.contains(k);
    }

    /** Caller fields resolved per request class for the
     *  clean gate, so the gate never depends on a fork
     *  having resolved the layout first. */
    private static final Map<Class<?>, Field>
            CLEAN_CALLER_FIELDS = Collections.synchronizedMap(
                    new WeakHashMap<>());
    private static final Set<Class<?>> CLEAN_CALLER_MISS =
            Collections.synchronizedSet(Collections
                    .newSetFromMap(new WeakHashMap<>()));

    private static Field cleanCallerField(Class<?> reqCls) {
        if (reqCls == null
                || CLEAN_CALLER_MISS.contains(reqCls)) {
            return null;
        }
        Field f = CLEAN_CALLER_FIELDS.get(reqCls);
        if (f != null) {
            return f;
        }
        f = resolveCallerField(reqCls);
        if (f == null) {
            CLEAN_CALLER_MISS.add(reqCls);
        } else {
            CLEAN_CALLER_FIELDS.put(reqCls, f);
        }
        return f;
    }

    /** The clean gate: engage ONLY when the swap is
     *  actually rerouting — switch on AND a key
     *  configured (the fork's own engagement rule: with
     *  no key the fork stands down and the request stays
     *  on the Meizu path, where the private keys must
     *  NOT be touched) — AND this request classifies as
     *  the Agent (caller == AGENT_CHAT via classify2 —
     *  the borrow stack rule included, exactly as the
     *  fork decides). Borrow (QUICKPASS_SUMMARY) and
     *  every other request keep the private keys: the
     *  Meizu server wants them. Any doubt -> false
     *  (no clean). */
    static boolean cleanGate(Object module, Object request) {
        try {
            if (request == null) {
                return false;
            }
            AgentSwapConfig.Config cfg =
                    AgentSwapConfig.load();
            if (cfg == null || !cfg.enabled
                    || cfg.key.length() == 0) {
                return false;
            }
            if (cfg.freeMode()) {
                // v0.29: free mode never cleans — the
                // request rides the Meizu gateway, which
                // wants the private keys (and normally the
                // flipped caller already fails the Agent
                // check below; this guard also covers the
                // flip-failed case, where the request is
                // still a genuine Meizu-bound Agent call).
                return false;
            }
            StringBuilder detail = new StringBuilder();
            String src = classify2(request,
                    cleanCallerField(request.getClass()),
                    detail);
            return "agent".equals(src);
        } catch (Throwable t) {
            SwapLog.i("SWAP2 clean gate error: " + chain(t)
                    + " -> no clean (passthrough)");
            return false;
        }
    }

    /** Buffering wrapper handed to the serializer in
     *  place of the real stream: the original method
     *  writes the whole JSON here first; nothing reaches
     *  the real stream until finishClean has stripped
     *  the private top-level keys. flush() is held (a
     *  mid-write flush must not leak uncleaned bytes);
     *  close() is recorded, not forwarded — finishClean
     *  closes the real stream afterwards if the writer
     *  closed ours, preserving the writer's contract. */
    static final class CleanBufferStream
            extends FilterOutputStream {
        private final ByteArrayOutputStream buf =
                new ByteArrayOutputStream();
        private boolean writerClosed;

        /** v0.30: set by the serializer hook when this
         *  wrap was engaged by identityOnlyGate (free
         *  mode) rather than cleanGate — finishClean
         *  then performs ONLY the identity replacement
         *  (no key stripping, no model rewrite, no
         *  request dump). */
        boolean identityOnly;

        /** v0.31: set by the serializer hook when this
         *  wrap was engaged purely to OBSERVE a
         *  multimodal-analysis request — finishClean
         *  writes the buffered bytes through unchanged
         *  and saves a copy to the mm dump file. */
        boolean mmObserve;

        /** v0.31: kind tag from Swap2.mmKindOf (caller /
         *  modalities), carried to the dump log line. */
        String mmKind;

        CleanBufferStream(OutputStream real) {
            super(real);
        }

        @Override
        public void write(int b) {
            buf.write(b);
        }

        @Override
        public void write(byte[] b, int off, int len) {
            buf.write(b, off, len);
        }

        @Override
        public void flush() {
            // Held on purpose — see class comment.
        }

        @Override
        public void close() {
            writerClosed = true;
        }

        byte[] buffered() {
            return buf.toByteArray();
        }

        boolean writerClosed() {
            return writerClosed;
        }

        OutputStream real() {
            return out;
        }
    }

    /** After the serializer returns: clean, log, write
     *  the result to the real stream. Any failure in the
     *  clean step writes the ORIGINAL bytes (fail-open);
     *  a failure of the write itself is only logged —
     *  nothing more can be done at that point. The
     *  module is needed to read the configured swap
     *  model for the v0.27 top-level `model` rewrite
     *  (same cached config the gate just used). */
    static void finishClean(CleanBufferStream w,
            Object module) {
        byte[] raw = w.buffered();
        if (w.mmObserve) {
            // v0.31: multimodal OBSERVATION only — the
            // bytes go out exactly as the serializer
            // wrote them; we merely keep a copy.
            writeThrough(w, raw);
            dumpMmRequestJson(raw, w.mmKind);
            return;
        }
        if (w.identityOnly) {
            // Free mode: identity replacement ONLY.
            // The request rides the Meizu gateway —
            // every private field stays, the model
            // stays; just the identity sentence is
            // swapped for the DeepSeek one when the
            // serialized text actually contains it
            // (v0.33 content match; no sentence ->
            // silent passthrough, no dump either —
            // the dump is a clean-path artefact).
            // v955: 同一处内容命中就是机器人工具定
            // 义的 Agent 判别——只有真正的（已翻转）
            // Agent 请求带着身份句，只有它拿工具
            // （探针 v0.63 口径）；改写（MCP 屏蔽 +
            // 定义注入）再过 RobotTool 的门（供血开
            // && 机器人开关开）。
            boolean isAgent = false;
            try {
                isAgent = new String(raw,
                        StandardCharsets.UTF_8)
                        .contains(IDENTITY_SENTENCE);
            } catch (Throwable ignored) {
            }
            byte[] outBytes = replaceIdentity(raw,
                    IDENTITY_FREE_SENTENCE,
                    IDENTITY_FREE_RULE, "free", true);
            if (isAgent) {
                if (RobotTool.agentSwapGate().enabled) {
                    outBytes = shieldMcpTools(outBytes,
                            "free");
                    outBytes = injectRobotToolDef(
                            outBytes, "free");
                } else {
                    SwapLog.i("ROBOT-TOOL inject skipped"
                            + " (free): agentSwap gate"
                            + " is off");
                }
            }
            writeThrough(w, outBytes);
            return;
        }
        byte[] outBytes = raw;
        List<String> stripped = new ArrayList<>();
        String newModel = null;
        try {
            AgentSwapConfig.Config cfg =
                    AgentSwapConfig.load();
            if (cfg != null) {
                newModel = cfg.model;
            }
        } catch (Throwable ignored) {
        }
        String[] modelOut = new String[1];
        try {
            outBytes = cleanTopLevelJson(raw, newModel,
                    stripped, modelOut);
            String modelSeg;
            if (modelOut[0] == null) {
                // No model member: the client config
                // model governs the wire already.
                modelSeg = "model absent";
            } else if (newModel != null
                    && newModel.length() > 0) {
                modelSeg = "model " + modelOut[0]
                        + " -> " + newModel;
            } else {
                modelSeg = "model " + modelOut[0]
                        + " (rewrite skipped: no config"
                        + " model)";
            }
            SwapLog.i("SWAP2 clean: stripped " + stripped
                    + " " + modelSeg
                    + " bytes " + raw.length + "->"
                    + outBytes.length);
        } catch (Throwable t) {
            outBytes = raw;
            SwapLog.i("SWAP2 clean FAIL: " + chain(t)
                    + " -> original bytes passthrough ("
                    + raw.length + ")");
        }
        // v955: 本路已由 cleanGate 限定（供血开 +
        // AGENT_CHAT）——把 dispatch_task_robot 的
        // 定义追加进 tools 数组，换供血的模型才看
        // 得见、叫得动注册表里那只工具对象；改写
        // （MCP 屏蔽 + 定义注入）再过 RobotTool 的
        // 门（供血开 && 机器人开关开）。顺序同探
        // 针：清洗后、身份句替换前。
        if (RobotTool.agentSwapGate().enabled) {
            outBytes = shieldMcpTools(outBytes, "key");
            outBytes = injectRobotToolDef(outBytes,
                    "key");
        } else {
            SwapLog.i("ROBOT-TOOL inject skipped (key):"
                    + " agentSwap gate is off");
        }
        // v0.30: identity-sentence replacement on the
        // final bytes (cleaned, or the originals when
        // the clean failed open) — names the configured
        // swap model, the model this request will
        // actually run on.
        outBytes = replaceIdentity(outBytes,
                identityKeySentence(newModel),
                identityKeyRule(newModel), "key");
        writeThrough(w, outBytes);
        dumpRequestJson(outBytes);
    }

    // ------------------------------------------------------------------
    // v955 — dispatch_task_robot 定义注入（自探针
    // Swap2 v0.63–v0.66 移植）。
    //
    // 换供血的 Agent 只能调用它看得见的工具，而它
    // 请求里的 tools 数组是 Aicy 按自家注册表定义
    // 召回拼出来的——我们注册进去的工具（Robot-
    // Tool）永远进不了那份名单。所以定义在序列化
    // 出口这里追加：本类的方法只从 finishClean 的
    // 两条已过门路径被调用——key 模式的清洗路
    // （cleanGate：供血开 + AGENT_CHAT）与 free 模
    // 式 identityOnly 分支的内容命中（身份句在场
    // 才算 Agent 请求，借道/摘要请求从不带它）。
    // 匹配的工具对象在注册表里（RobotTool 插入），
    // 模型一调用就落到真代码。
    //
    // 同一改写点的另一半是 MCP 屏蔽：定义追加之
    // 前，shieldMcpTools 先过滤同一 tools 数组——
    // 原生 MCP 连接器工具摘掉，只留 Aicy 自家本地
    // 工具与 dispatch_task_robot。识别在 Robot-
    // Tool.isMcpTool（运行时 mcp_store.db 名字优
    // 先、slug 前缀兜底、本地 75 名单保留优先红
    // 线：拿不准就留）。
    // ------------------------------------------------------------------

    private static final String ROBOT_TOOL_DEF_JSON =
            buildRobotToolDefJson();

    private static String buildRobotToolDefJson() {
        return "{\"type\":\"function\",\"function\":{"
                + "\"name\":"
                + jsonStringLiteral(RobotTool.TOOL_NAME)
                + ",\"description\":"
                + jsonStringLiteral(RobotTool.DESCRIPTION)
                + ",\"parameters\":{\"type\":\"object\","
                + "\"properties\":{"
                + "\"instruction\":{\"type\":\"string\","
                + "\"description\":"
                + jsonStringLiteral("完整任务描述，"
                        + "自包含：说清在哪个应用里、"
                        + "做什么、给谁、内容是什么")
                + "},\"app\":{\"type\":\"string\","
                + "\"description\":"
                + jsonStringLiteral("目标应用名"
                        + "（如 淘宝、微信），能确定时填")
                + "}},\"required\":[\"instruction\"]}}}";
    }

    /** MCP 屏蔽：把序列化后 Agent 请求顶层 tools
     *  数组里的原生 MCP 连接器工具定义摘掉。保留
     *  的元素字节原样；只有真摘了东西才按保留 span
     *  重拼数组。某个工具是不是 MCP 由 RobotTool
     *  .isMcpTool 裁决（运行时真值名 -> slug 前
     *  缀；本地目录 + 本工具保留优先）。名字读不
     *  出的元素一律保留——恒 fail-open：漏一个 MCP
     *  工具只是碍眼，误删一个本地工具是把 Agent
     *  弄残。任何畸形 -> 原字节 + 一行 ROBOT-TOOL
     *  失败日志。 */
    static byte[] shieldMcpTools(byte[] in,
            String viaMode) {
        try {
            String s = new String(in,
                    StandardCharsets.UTF_8);
            int n = s.length();
            int i = skipJsonWs(s, 0);
            if (i >= n || s.charAt(i) != '{') {
                SwapLog.i("ROBOT-TOOL shield skip: top"
                        + " level is not an object");
                return in;
            }
            i++;
            int toolsVStart = -1;
            int toolsVEnd = -1;
            while (true) {
                i = skipJsonWs(s, i);
                if (i >= n) {
                    break;
                }
                if (s.charAt(i) == '}') {
                    break;
                }
                if (s.charAt(i) != '"') {
                    throw new IllegalStateException(
                            "member key not a string at "
                                    + i);
                }
                StringBuilder kb = new StringBuilder();
                i = scanJsonString(s, i, kb);
                i = skipJsonWs(s, i);
                if (i >= n || s.charAt(i) != ':') {
                    throw new IllegalStateException(
                            "no ':' after member key at "
                                    + i);
                }
                i++;
                i = skipJsonWs(s, i);
                int vStart = i;
                i = skipJsonValue(s, i);
                if ("tools".equals(kb.toString())
                        && toolsVStart < 0) {
                    toolsVStart = vStart;
                    toolsVEnd = i;
                }
                i = skipJsonWs(s, i);
                if (i < n && s.charAt(i) == ',') {
                    i++;
                    continue;
                }
                break;
            }
            if (toolsVStart < 0) {
                SwapLog.i("ROBOT-TOOL shield: no tools"
                        + " member in request (nothing"
                        + " to shield) via=" + viaMode);
                return in;
            }
            if (s.charAt(toolsVStart) != '[') {
                SwapLog.i("ROBOT-TOOL shield: tools member"
                        + " is not an array (kept as-is)"
                        + " via=" + viaMode);
                return in;
            }
            // 枚举元素及其确切 span 与名字。
            List<int[]> spans = new ArrayList<>();
            List<String> names = new ArrayList<>();
            int j = skipJsonWs(s, toolsVStart + 1);
            if (j < toolsVEnd - 1
                    && s.charAt(j) != ']') {
                while (true) {
                    int eStart = j;
                    j = skipJsonValue(s, j);
                    spans.add(new int[]{eStart, j});
                    names.add(toolNameOf(s, eStart, j));
                    j = skipJsonWs(s, j);
                    if (j < n && s.charAt(j) == ',') {
                        j++;
                        j = skipJsonWs(s, j);
                        continue;
                    }
                    break;
                }
            }
            List<String> kept = new ArrayList<>();
            List<String> dropped = new ArrayList<>();
            for (int k = 0; k < spans.size(); k++) {
                String nm = names.get(k);
                if (nm != null
                        && RobotTool.isMcpTool(nm)) {
                    dropped.add(nm);
                } else {
                    int[] sp = spans.get(k);
                    kept.add(s.substring(sp[0], sp[1]));
                }
            }
            if (dropped.isEmpty()) {
                SwapLog.i("ROBOT-TOOL shield: no MCP"
                        + " tools identified in request"
                        + " tools (" + spans.size()
                        + " kept) via=" + viaMode);
                return in;
            }
            StringBuilder arr = new StringBuilder("[");
            for (int k = 0; k < kept.size(); k++) {
                if (k > 0) {
                    arr.append(',');
                }
                arr.append(kept.get(k));
            }
            arr.append(']');
            String out = s.substring(0, toolsVStart)
                    + arr.toString()
                    + s.substring(toolsVEnd);
            SwapLog.i("ROBOT-TOOL shield: dropped MCP"
                    + " tools " + dropped + " ("
                    + spans.size() + "->" + kept.size()
                    + ") via=" + viaMode);
            return out.getBytes(
                    StandardCharsets.UTF_8);
        } catch (Throwable t) {
            SwapLog.i("ROBOT-TOOL shield FAIL: " + chain(t)
                    + " -> original bytes passthrough");
            return in;
        }
    }

    /** 一个 tools 数组元素的名字：它的第一个
     *  "name" KEY（后面跟 ':' 的字符串 token）的
     *  值——OpenAI 形的条目里那就是 function
     *  .name，它排在 description 与 parameters 之
     *  前，所以参数里更深更晚的同名 "name" 永远赢
     *  不了。读不干净返回 null。 */
    private static String toolNameOf(String s,
            int start, int end) {
        try {
            int i = start;
            while (i < end) {
                if (s.charAt(i) != '"') {
                    i++;
                    continue;
                }
                StringBuilder kb = new StringBuilder();
                int after = scanJsonString(s, i, kb);
                int j = skipJsonWs(s, after);
                if (j < end && s.charAt(j) == ':') {
                    if ("name".equals(kb.toString())) {
                        int v = skipJsonWs(s, j + 1);
                        if (v < end
                                && s.charAt(v) == '"') {
                            StringBuilder vb =
                                    new StringBuilder();
                            scanJsonString(s, v, vb);
                            return vb.toString();
                        }
                        return null;
                    }
                    i = j + 1;
                    continue;
                }
                i = after;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 把 dispatch_task_robot 的定义追加进序列化
     *  后 Agent 请求的顶层 tools 数组（请求没带
     *  tools 成员时新建一个）。其余字节原样，与
     *  cleanTopLevelJson 同一套扫描纪律。已存在
     *  （同一请求被重试序列化）会被检出并跳过。
     *  任何畸形 -> 原字节 + 一行 ROBOT-TOOL 失败
     *  日志（fail-open）。 */
    static byte[] injectRobotToolDef(byte[] in,
            String viaMode) {
        try {
            String s = new String(in,
                    StandardCharsets.UTF_8);
            int n = s.length();
            int i = skipJsonWs(s, 0);
            if (i >= n || s.charAt(i) != '{') {
                SwapLog.i("ROBOT-TOOL inject skip: top"
                        + " level is not an object");
                return in;
            }
            i++;
            i = skipJsonWs(s, i);
            if (i < n && s.charAt(i) == '}') {
                // 空对象：一个成员都没有——tools 作
                // 为唯一成员加上。
                String out = s.substring(0, i)
                        + "\"tools\":["
                        + ROBOT_TOOL_DEF_JSON + "]"
                        + s.substring(i);
                SwapLog.i("ROBOT-TOOL injected into"
                        + " request tools (0->1) via="
                        + viaMode + " bytes " + n + "->"
                        + out.length());
                return out.getBytes(
                        StandardCharsets.UTF_8);
            }
            int toolsVStart = -1;
            int toolsVEnd = -1;
            int closeBrace = -1;
            while (true) {
                i = skipJsonWs(s, i);
                if (i >= n || s.charAt(i) != '"') {
                    throw new IllegalStateException(
                            "member key not a string at "
                                    + i);
                }
                StringBuilder kb = new StringBuilder();
                i = scanJsonString(s, i, kb);
                i = skipJsonWs(s, i);
                if (i >= n || s.charAt(i) != ':') {
                    throw new IllegalStateException(
                            "no ':' after member key at "
                                    + i);
                }
                i++;
                i = skipJsonWs(s, i);
                int vStart = i;
                i = skipJsonValue(s, i);
                if ("tools".equals(kb.toString())
                        && toolsVStart < 0) {
                    toolsVStart = vStart;
                    toolsVEnd = i;
                }
                i = skipJsonWs(s, i);
                if (i < n && s.charAt(i) == ',') {
                    i++;
                    continue;
                }
                if (i < n && s.charAt(i) == '}') {
                    closeBrace = i;
                    break;
                }
                throw new IllegalStateException(
                        "unexpected char in object at "
                                + i);
            }
            if (toolsVStart < 0) {
                // 没有 tools 成员：在顶层收尾大括号
                // 前补一个。
                String out = s.substring(0, closeBrace)
                        + ",\"tools\":["
                        + ROBOT_TOOL_DEF_JSON + "]"
                        + s.substring(closeBrace);
                SwapLog.i("ROBOT-TOOL injected into"
                        + " request tools (0->1,"
                        + " member created) via="
                        + viaMode + " bytes " + n + "->"
                        + out.length());
                return out.getBytes(
                        StandardCharsets.UTF_8);
            }
            if (s.charAt(toolsVStart) != '[') {
                SwapLog.i("ROBOT-TOOL inject skip: tools"
                        + " member is not an array");
                return in;
            }
            // 数现有元素，顺带查之前是否已注入。
            String arrayText = s.substring(toolsVStart,
                    toolsVEnd);
            if (arrayText.contains("\""
                    + RobotTool.TOOL_NAME + "\"")) {
                SwapLog.i("ROBOT-TOOL inject skip:"
                        + " definition already present"
                        + " in request tools");
                return in;
            }
            int count = 0;
            int j = skipJsonWs(s, toolsVStart + 1);
            if (j < toolsVEnd - 1
                    && s.charAt(j) != ']') {
                while (true) {
                    j = skipJsonValue(s, j);
                    count++;
                    j = skipJsonWs(s, j);
                    if (j < n && s.charAt(j) == ',') {
                        j++;
                        j = skipJsonWs(s, j);
                        continue;
                    }
                    break;
                }
            }
            int insertAt = toolsVEnd - 1; // ']' 处
            String out = s.substring(0, insertAt)
                    + (count > 0 ? "," : "")
                    + ROBOT_TOOL_DEF_JSON
                    + s.substring(insertAt);
            SwapLog.i("ROBOT-TOOL injected into request"
                    + " tools (" + count + "->"
                    + (count + 1) + ") via=" + viaMode
                    + " bytes " + n + "->"
                    + out.length());
            return out.getBytes(
                    StandardCharsets.UTF_8);
        } catch (Throwable t) {
            SwapLog.i("ROBOT-TOOL inject FAIL: " + chain(t)
                    + " -> original bytes passthrough");
            return in;
        }
    }

    /** v0.26: where the final (cleaned) request JSON is
     *  dumped for offline inspection. The clean hook
     *  already holds the exact bytes that go on the
     *  wire; the forked OkHttp's error body has resisted
     *  every shape probe, so instead of fighting for the
     *  response we persist the request and diff it
     *  against a known-good payload offline. */
    private static final String LAST_REQUEST_PATH =
            "/sdcard/flymebobo/swap-last-request.json";

    /** Overwrite LAST_REQUEST_PATH with the final bytes
     *  just written to the real stream. Runs ONLY on
     *  the clean path (gate hit: swap on + AGENT_CHAT),
     *  including gate hits where nothing was stripped —
     *  finishClean is the single funnel for both. Any
     *  failure is logged and swallowed: the request has
     *  already been sent and must not be affected
     *  (fail-open). */
    private static void dumpRequestJson(byte[] bytes) {
        try {
            FileOutputStream fos =
                    new FileOutputStream(LAST_REQUEST_PATH);
            try {
                fos.write(bytes);
                fos.flush();
            } finally {
                fos.close();
            }
            SwapLog.i("SWAP2 clean: dumped request json "
                    + bytes.length + " bytes -> "
                    + LAST_REQUEST_PATH);
        } catch (Throwable t) {
            SwapLog.i("SWAP2 clean: request dump FAILED: "
                    + chain(t)
                    + " (request send unaffected)");
        }
    }

    /** v0.31: where multimodal-analysis request JSON is
     *  dumped — a SEPARATE file from the chat dump, so
     *  the two never overwrite each other. The bytes are
     *  the serializer's own output, saved verbatim
     *  (image payload included, whatever form it takes);
     *  only the size is logged. Runs only on the
     *  mmObserve path; any failure is logged and
     *  swallowed — the request has already been written
     *  through unchanged (fail-open). */
    private static final String MM_REQUEST_PATH =
            "/sdcard/flymebobo/swap-mm-request.json";

    private static void dumpMmRequestJson(byte[] bytes,
            String kind) {
        try {
            FileOutputStream fos =
                    new FileOutputStream(MM_REQUEST_PATH);
            try {
                fos.write(bytes);
                fos.flush();
            } finally {
                fos.close();
            }
            SwapLog.i("SWAP2 mm-dump: bytes " + bytes.length
                    + " kind=" + kind + " -> "
                    + MM_REQUEST_PATH);
        } catch (Throwable t) {
            SwapLog.i("SWAP2 mm-dump: FAILED: " + chain(t)
                    + " (request send unaffected)");
        }
    }

    /** The serializer threw mid-write: put the raw
     *  buffered bytes through (closest to the unhooked
     *  partial-write behaviour); the caller rethrows. */
    static void abortClean(CleanBufferStream w) {
        try {
            byte[] raw = w.buffered();
            SwapLog.i("SWAP2 clean: serializer threw -> raw"
                    + " buffered bytes passthrough ("
                    + raw.length + ")");
            writeThrough(w, raw);
        } catch (Throwable t) {
            SwapLog.i("SWAP2 clean abort error: " + chain(t));
        }
    }

    private static void writeThrough(CleanBufferStream w,
            byte[] bytes) {
        try {
            OutputStream real = w.real();
            real.write(bytes);
            real.flush();
            if (w.writerClosed()) {
                try {
                    real.close();
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable t) {
            SwapLog.i("SWAP2 clean FAIL writing to real"
                    + " stream: " + chain(t));
        }
    }

    /** Clean the top level of a chat request JSON:
     *  remove the PRIVATE_TOP_KEYS and
     *  THINKING_TOP_KEYS members at depth 1, and
     *  rewrite the `model` member's value to newModel
     *  (the configured swap model — v0.27: the
     *  serializer prefers the request's own model over
     *  the client config model, so the Meizu catalog
     *  name in the request is what reaches the wire and
     *  what the third-party endpoint rejects).
     *  Everything else — member order, separators,
     *  whitespace, nested content — is copied
     *  byte-for-byte: kept members are emitted as their
     *  original spans, each (after the first) preceded
     *  by the ORIGINAL separator text that sat between
     *  the previous member and it; a rewritten model
     *  member emits its original key/colon span
     *  followed by the new value as a JSON string
     *  literal. The scanner is string- and nesting-
     *  aware (escapes honoured, nested values skipped
     *  whole) — no regex. modelOut[0] receives the
     *  request's original model value (unescaped when
     *  it was a JSON string, raw value text otherwise),
     *  or null when the request carried no model
     *  member. Any malformation throws; the caller
     *  falls back to the original bytes. */
    static byte[] cleanTopLevelJson(byte[] in,
            String newModel, List<String> strippedOut,
            String[] modelOut) throws Exception {
        String s = new String(in, StandardCharsets.UTF_8);
        int n = s.length();
        int i = skipJsonWs(s, 0);
        if (i >= n || s.charAt(i) != '{') {
            throw new IllegalStateException(
                    "top level is not a JSON object");
        }
        i++;
        i = skipJsonWs(s, i);
        if (i < n && s.charAt(i) == '}') {
            return in; // empty object: nothing to strip
        }
        List<int[]> spans = new ArrayList<>();
        List<String> keys = new ArrayList<>();
        List<int[]> vSpans = new ArrayList<>();
        List<String> vText = new ArrayList<>();
        while (true) {
            i = skipJsonWs(s, i);
            int mStart = i;
            if (i >= n || s.charAt(i) != '"') {
                throw new IllegalStateException(
                        "member key not a string at " + i);
            }
            StringBuilder kb = new StringBuilder();
            i = scanJsonString(s, i, kb);
            i = skipJsonWs(s, i);
            if (i >= n || s.charAt(i) != ':') {
                throw new IllegalStateException(
                        "no ':' after member key at " + i);
            }
            i++;
            i = skipJsonWs(s, i);
            int vStart = i;
            String vt = null;
            if (i < n && s.charAt(i) == '"') {
                StringBuilder vb = new StringBuilder();
                i = scanJsonString(s, i, vb);
                vt = vb.toString();
            } else {
                i = skipJsonValue(s, i);
            }
            spans.add(new int[]{mStart, i});
            keys.add(kb.toString());
            vSpans.add(new int[]{vStart, i});
            vText.add(vt);
            i = skipJsonWs(s, i);
            if (i < n && s.charAt(i) == ',') {
                i++;
                continue;
            }
            if (i < n && s.charAt(i) == '}') {
                break;
            }
            throw new IllegalStateException(
                    "unexpected char in object at " + i);
        }
        int modelIdx = -1;
        boolean anyStrip = false;
        for (int k = 0; k < keys.size(); k++) {
            String key = keys.get(k);
            if (isStrippedTopKey(key)) {
                anyStrip = true;
                strippedOut.add(key);
            } else if ("model".equals(key)
                    && modelIdx < 0) {
                modelIdx = k;
            }
        }
        String oldModel = null;
        if (modelIdx >= 0) {
            oldModel = vText.get(modelIdx);
            if (oldModel == null) {
                int[] vs = vSpans.get(modelIdx);
                oldModel = s.substring(vs[0], vs[1]);
            }
        }
        modelOut[0] = oldModel;
        boolean rewrite = modelIdx >= 0
                && newModel != null
                && newModel.length() > 0
                && !newModel.equals(vText.get(modelIdx));
        if (!anyStrip && !rewrite) {
            return in;
        }
        StringBuilder out = new StringBuilder(n);
        out.append(s, 0, spans.get(0)[0]);
        boolean first = true;
        for (int k = 0; k < spans.size(); k++) {
            if (isStrippedTopKey(keys.get(k))) {
                continue;
            }
            if (!first) {
                out.append(s, spans.get(k - 1)[1],
                        spans.get(k)[0]);
            }
            if (k == modelIdx && rewrite) {
                // Original key + ':' span, then the
                // configured model as a fresh literal
                // (the value ends the member span, so
                // nothing of the old value survives).
                out.append(s, spans.get(k)[0],
                        vSpans.get(k)[0]);
                out.append(jsonStringLiteral(newModel));
            } else {
                out.append(s, spans.get(k)[0],
                        spans.get(k)[1]);
            }
            first = false;
        }
        out.append(s, spans.get(spans.size() - 1)[1], n);
        return out.toString()
                .getBytes(StandardCharsets.UTF_8);
    }

    /** v as a JSON string literal, correctly escaped
     *  (quotes, backslashes, control characters). */
    private static String jsonStringLiteral(String v) {
        StringBuilder sb = new StringBuilder(
                v.length() + 2);
        sb.append('"');
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format(
                                "\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        sb.append('"');
        return sb.toString();
    }

    /** Scan a JSON string starting at the opening quote;
     *  returns the index just past the closing quote.
     *  When kb != null the UNESCAPED content is appended
     *  (used for top-level keys — plain ASCII in
     *  practice). Throws on unterminated input. */
    private static int scanJsonString(String s, int i,
            StringBuilder kb) throws Exception {
        int n = s.length();
        i++; // opening quote
        while (i < n) {
            char c = s.charAt(i);
            if (c == '"') {
                return i + 1;
            }
            if (c == '\\') {
                if (i + 1 >= n) {
                    break;
                }
                char e = s.charAt(i + 1);
                if (kb != null) {
                    switch (e) {
                        case 'n': kb.append('\n'); break;
                        case 't': kb.append('\t'); break;
                        case 'r': kb.append('\r'); break;
                        case 'b': kb.append('\b'); break;
                        case 'f': kb.append('\f'); break;
                        case 'u':
                            if (i + 5 < n) {
                                try {
                                    kb.append((char) Integer
                                            .parseInt(s.substring(
                                                    i + 2, i + 6),
                                                    16));
                                } catch (Throwable ignored) {
                                    kb.append('u');
                                }
                            }
                            break;
                        default: kb.append(e); break;
                    }
                }
                i += (e == 'u' ? 6 : 2);
                continue;
            }
            if (kb != null) {
                kb.append(c);
            }
            i++;
        }
        throw new IllegalStateException(
                "unterminated string");
    }

    /** Skip one JSON value starting at i; returns the
     *  index just past it. Strings and nested structures
     *  are skipped whole (string-aware); scalars run to
     *  the first delimiter. */
    private static int skipJsonValue(String s, int i)
            throws Exception {
        int n = s.length();
        if (i >= n) {
            throw new IllegalStateException("missing value");
        }
        char c = s.charAt(i);
        if (c == '"') {
            return scanJsonString(s, i, null);
        }
        if (c == '{' || c == '[') {
            int depth = 0;
            while (i < n) {
                char d = s.charAt(i);
                if (d == '"') {
                    i = scanJsonString(s, i, null);
                    continue;
                }
                if (d == '{' || d == '[') {
                    depth++;
                } else if (d == '}' || d == ']') {
                    depth--;
                    if (depth == 0) {
                        return i + 1;
                    }
                }
                i++;
            }
            throw new IllegalStateException(
                    "unterminated nested value");
        }
        while (i < n) {
            char d = s.charAt(i);
            if (d == ',' || d == '}' || d == ']'
                    || d == ' ' || d == '\t' || d == '\n'
                    || d == '\r') {
                break;
            }
            i++;
        }
        return i;
    }

    private static int skipJsonWs(String s, int i) {
        int n = s.length();
        while (i < n) {
            char c = s.charAt(i);
            if (c == ' ' || c == '\t' || c == '\n'
                    || c == '\r') {
                i++;
            } else {
                break;
            }
        }
        return i;
    }

    // ------------------------------------------------------------------
    // Small helpers
    // ------------------------------------------------------------------

    private static String hostOf(String url) {
        if (url == null) {
            return "?";
        }
        try {
            String h = new URL(url).getHost();
            return h == null ? "?" : h;
        } catch (Throwable t) {
            return "?";
        }
    }

    private static String trimSlash(String s) {
        if (s == null) {
            return "";
        }
        String r = s.trim();
        while (r.endsWith("/")) {
            r = r.substring(0, r.length() - 1);
        }
        return r;
    }

    private static Throwable unwrap(Throwable t) {
        Throwable r = t;
        while (r.getCause() != null
                && r instanceof java.lang.reflect
                        .InvocationTargetException) {
            r = r.getCause();
        }
        return r;
    }

    /** Full cause chain, class + message per level — a bare
     *  InvocationTargetException hides the real fault (that
     *  is how v0.19's holder failure stayed opaque). */
    private static String chain(Throwable t) {
        StringBuilder sb = new StringBuilder();
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (sb.length() > 0) {
                sb.append(" <- ");
            }
            sb.append(c.getClass().getName());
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
