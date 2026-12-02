package com.chenan.flymebobo;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.json.JSONObject;

/**
 * v0.28 — tool-argument correction on the FORKED stream
 * (the twin's Flow only; nothing else in the swap changes).
 *
 * Device-proven fault: with the swap on, the Agent chats
 * fine but tool calls loop forever. DeepSeek-V3.2 emits
 * invoke_tool with arguments
 *   {"tool_name":"brightness","arguments":""}
 * — the INNER "arguments" member is an empty STRING, while
 * Aicy's executor requires it to be a JSON OBJECT ({} when
 * the target tool takes no arguments). Every attempt comes
 * back [INVALID_ARGUMENT_TYPE] and the model retries the
 * identical call (14 rounds in the captured session,
 * ~/workspace/user/files/
 * taskagent-probe-last-request_44_rxva.json messages 5..32).
 * The native Meizu models are tuned to this meta-tool and
 * never make the mistake; a third-party brain does.
 *
 * Fix point (chosen over patching the executor): wrap the
 * Flow the twin returns, on the collect side. The wrapper
 * is a java.lang.reflect.Proxy over the Flow interface
 * resolved STRUCTURALLY from the twin flow instance (an
 * interface declaring collect(collector, continuation));
 * its collect() hands the twin a proxy FlowCollector whose
 * emit() runs each chunk through fixChunk() and then calls
 * the real collector's emit with the caller's own
 * Continuation passed straight through — suspension
 * semantics are bit-identical to an unwrapped collect, no
 * threads, no stream re-assembly, the native client still
 * owns SSE / ChatChunk assembly end to end.
 *
 * fixChunk(): locate the toolCalls list on the chunk by
 * structure (a List-typed instance field whose elements
 * carry several String fields), then per tool call find,
 * by VALUE, the name field (=="invoke_tool") and the
 * arguments field (a String that parses as a JSON object
 * containing "tool_name"). If the parsed object's
 * "arguments" member is a String: empty -> replaced by
 * {}; non-empty and itself parses as a JSON object ->
 * replaced by that object; unparseable -> left untouched.
 * The corrected arguments string is installed by
 * rebuilding the tool call through its (String,String,
 * String) constructor after a probe construction has
 * verified which constructor parameter feeds which field
 * (readback calibration, same discipline as SwapClient's
 * factories); fallback is a direct reflective write of
 * the arguments field. Every other tool, field and chunk
 * passes through untouched.
 *
 * Fail-open throughout: any resolution miss logs a
 * SWAP2 MISS toolfix line and the fork flow is returned
 * unwrapped; any per-chunk failure logs a FAIL line and
 * the original chunk is emitted unchanged.
 */
public final class ToolFix {

    private ToolFix() {
    }

    // ------------------------------------------------------------------
    // Flow wrapping (structural resolution off the twin instance)
    // ------------------------------------------------------------------

    private static final class FlowShape {
        Class<?> flowIface;
        Method collectM;       // as declared on flowIface
        Class<?> collectorIface;
        Method emitM;          // as declared on collectorIface
    }

    private static final Map<Class<?>, FlowShape> FLOW_SHAPES =
            new ConcurrentHashMap<>();
    private static final Set<Class<?>> FLOW_MISS =
            ConcurrentHashMap.newKeySet();

    /**
     * Wrap the twin's Flow with the correcting collector
     * layer. Returns the proxy, or null when the flow shape
     * cannot be resolved / the proxy cannot be built (MISS
     * logged; caller keeps the original flow).
     */
    static Object wrapFlow(ClassLoader cl, Object twinFlow) {
        if (twinFlow == null) {
            return null;
        }
        Class<?> fc = twinFlow.getClass();
        if (FLOW_MISS.contains(fc)) {
            return null;
        }
        FlowShape shape = FLOW_SHAPES.get(fc);
        if (shape == null) {
            shape = resolveFlowShape(fc);
            if (shape == null) {
                FLOW_MISS.add(fc);
                SwapLog.i("SWAP2 MISS toolfix: no collect-shaped"
                        + " Flow interface on " + fc.getName()
                        + " — fork flow passes unwrapped");
                return null;
            }
            FLOW_SHAPES.put(fc, shape);
            SwapLog.i("SWAP2 toolfix: flow shape resolved"
                    + " (flow=" + shape.flowIface.getName()
                    + " collector="
                    + shape.collectorIface.getName() + ")");
        }
        try {
            return Proxy.newProxyInstance(cl,
                    new Class<?>[]{shape.flowIface},
                    new FlowHandler(cl, twinFlow, shape));
        } catch (Throwable t) {
            SwapLog.i("SWAP2 MISS toolfix: flow proxy creation"
                    + " failed: " + t
                    + " — fork flow passes unwrapped");
            return null;
        }
    }

    /**
     * Find, among every interface the flow class implements
     * (directly or by inheritance), one declaring a
     * 2-parameter method collect(collector, continuation)
     * whose first parameter type is itself an interface
     * declaring a 2-parameter emit(value, continuation)
     * with the SAME continuation type. That cross-match is
     * the Flow / FlowCollector pair; no class or method
     * name is trusted.
     */
    private static FlowShape resolveFlowShape(Class<?> flowCls) {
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

    /** Proxy over the twin Flow: intercepts collect, hands
     *  the twin a correcting collector proxy, delegates
     *  everything else to the twin flow itself. */
    private static final class FlowHandler
            implements InvocationHandler {
        private final ClassLoader cl;
        private final Object twinFlow;
        private final FlowShape shape;

        FlowHandler(ClassLoader cl, Object twinFlow,
                FlowShape shape) {
            this.cl = cl;
            this.twinFlow = twinFlow;
            this.shape = shape;
        }

        @Override
        public Object invoke(Object proxy, Method method,
                Object[] args) throws Throwable {
            if (isCollect(method)) {
                Object realCollector = args[0];
                Object collectorProxy;
                try {
                    collectorProxy = Proxy.newProxyInstance(
                            cl,
                            new Class<?>[]{shape.collectorIface},
                            new CollectorHandler(realCollector,
                                    shape));
                } catch (Throwable t) {
                    SwapLog.i("SWAP2 toolfix FAIL: collector"
                            + " proxy creation failed: " + t
                            + " — collecting uncorrected");
                    collectorProxy = realCollector;
                }
                Method cm = findInstanceMethod(twinFlow,
                        shape.collectM);
                try {
                    return cm.invoke(twinFlow, collectorProxy,
                            args[1]);
                } catch (InvocationTargetException e) {
                    throw e.getCause();
                }
            }
            if ("toString".equals(method.getName())) {
                return "ToolFixFlow(" + twinFlow + ")";
            }
            if ("hashCode".equals(method.getName())) {
                return System.identityHashCode(proxy);
            }
            if ("equals".equals(method.getName())) {
                return proxy == (args == null ? null : args[0]);
            }
            Method dm = findInstanceMethod(twinFlow, method);
            try {
                return dm.invoke(twinFlow, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }

        private boolean isCollect(Method method) {
            Class<?>[] a = method.getParameterTypes();
            Class<?>[] b = shape.collectM.getParameterTypes();
            return a.length == 2 && b.length == 2
                    && a[0] == b[0] && a[1] == b[1]
                    && method.getName()
                            .equals(shape.collectM.getName());
        }
    }

    /** Proxy over the caller's real FlowCollector: emit()
     *  fixes the chunk, then calls the real emit with the
     *  fixed value and the ORIGINAL continuation, returning
     *  the real emit's result verbatim (Unit when it
     *  completed synchronously, COROUTINE_SUSPENDED when it
     *  parked — the twin flow cannot tell the difference). */
    private static final class CollectorHandler
            implements InvocationHandler {
        private final Object realCollector;
        private final FlowShape shape;

        CollectorHandler(Object realCollector, FlowShape shape) {
            this.realCollector = realCollector;
            this.shape = shape;
        }

        @Override
        public Object invoke(Object proxy, Method method,
                Object[] args) throws Throwable {
            if (isEmit(method)) {
                Object fixed = fixChunk(args[0]);
                Method em = findInstanceMethod(realCollector,
                        shape.emitM);
                try {
                    return em.invoke(realCollector, fixed,
                            args[1]);
                } catch (InvocationTargetException e) {
                    throw e.getCause();
                }
            }
            if ("toString".equals(method.getName())) {
                return "ToolFixCollector(" + realCollector + ")";
            }
            if ("hashCode".equals(method.getName())) {
                return System.identityHashCode(proxy);
            }
            if ("equals".equals(method.getName())) {
                return proxy == (args == null ? null : args[0]);
            }
            Method dm = findInstanceMethod(realCollector,
                    method);
            try {
                return dm.invoke(realCollector, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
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

    // ------------------------------------------------------------------
    // Chunk correction
    // ------------------------------------------------------------------

    private static final Map<Class<?>, Field> CHUNK_LIST_FIELD =
            new ConcurrentHashMap<>();
    private static final Map<Class<?>, TcShape> TC_SHAPES =
            new ConcurrentHashMap<>();

    /** Per-tool-call-class reflective shape. */
    private static final class TcShape {
        List<Field> stringFields;  // every String instance field
        Constructor<?> ctor;       // (String,String,String), nullable
        Field[] paramField;        // ctor param j -> field it feeds
                                   // (probe-verified); null if ctor unusable
    }

    /**
     * Correct one emitted chunk in place / by element swap.
     * Never throws; on any failure the chunk is returned
     * exactly as received.
     */
    static Object fixChunk(Object chunk) {
        if (chunk == null) {
            return null;
        }
        try {
            return fixChunkInner(chunk);
        } catch (Throwable t) {
            SwapLog.i("SWAP2 toolfix FAIL: " + t
                    + " — chunk passed through uncorrected");
            return chunk;
        }
    }

    private static Object fixChunkInner(Object chunk)
            throws Exception {
        Field listField = chunkListField(chunk);
        if (listField == null) {
            return chunk;
        }
        Object lv = listField.get(chunk);
        if (!(lv instanceof List)) {
            return chunk;
        }
        List<?> list = (List<?>) lv;
        if (list.isEmpty()) {
            return chunk;
        }
        List<Object> newList = null;
        boolean changed = false;
        for (int i = 0; i < list.size(); i++) {
            Object tc = list.get(i);
            if (tc == null) {
                continue;
            }
            Object replacement = fixToolCall(tc);
            if (replacement == tc) {
                continue;          // unchanged, or fixed in place
            }
            if (replacement == null) {
                continue;          // not fixable; FAIL already logged
            }
            changed = true;
            if (newList == null) {
                newList = new ArrayList<>(list);
            }
            newList.set(i, replacement);
        }
        if (!changed || newList == null) {
            return chunk;
        }
        // Install the corrected list: reflective field write
        // first, in-place list mutation as the fallback.
        try {
            listField.set(chunk, newList);
            return chunk;
        } catch (Throwable ignored) {
        }
        try {
            @SuppressWarnings("unchecked")
            List<Object> mutable = (List<Object>) list;
            for (int i = 0; i < newList.size(); i++) {
                if (mutable.get(i) != newList.get(i)) {
                    mutable.set(i, newList.get(i));
                }
            }
            return chunk;
        } catch (Throwable t) {
            SwapLog.i("SWAP2 toolfix FAIL: cannot install"
                    + " corrected tool call list on "
                    + chunk.getClass().getName() + ": " + t
                    + " — chunk passed through uncorrected");
            return chunk;
        }
    }

    /**
     * Locate the chunk's toolCalls field structurally: a
     * List-typed instance field whose current value is a
     * non-empty list of tool-call-shaped elements. Resolved
     * lazily off the first chunk that actually carries
     * calls, then cached per chunk class; chunks with empty
     * lists simply re-probe (cheap field reads) until then.
     */
    private static Field chunkListField(Object chunk) {
        Class<?> cc = chunk.getClass();
        Field cached = CHUNK_LIST_FIELD.get(cc);
        if (cached != null) {
            return cached;
        }
        for (Field f : allFields(cc)) {
            if (Modifier.isStatic(f.getModifiers())
                    || !List.class.isAssignableFrom(
                            f.getType())) {
                continue;
            }
            try {
                f.setAccessible(true);
                Object v = f.get(chunk);
                if (v instanceof List
                        && !((List<?>) v).isEmpty()) {
                    Object el = ((List<?>) v).get(0);
                    if (el != null && looksLikeToolCall(
                            el.getClass())) {
                        CHUNK_LIST_FIELD.put(cc, f);
                        return f;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static boolean looksLikeToolCall(Class<?> cls) {
        int strings = 0;
        for (Field f : allFields(cls)) {
            if (!Modifier.isStatic(f.getModifiers())
                    && f.getType() == String.class) {
                strings++;
            }
        }
        return strings >= 2;
    }

    /**
     * Fix one tool call. Returns the SAME instance when no
     * correction was needed or the correction was applied
     * in place (arguments field written directly), a NEW
     * instance when the call was rebuilt through its
     * constructor, and null when a needed correction could
     * not be installed (FAIL logged by the caller path —
     * here we log at the point of failure).
     */
    private static Object fixToolCall(Object tc) {
        TcShape shape = tcShape(tc.getClass());
        Field nameF = null;
        Field argsF = null;
        String argsVal = null;
        JSONObject inner = null;
        try {
            for (Field f : shape.stringFields) {
                Object v = f.get(tc);
                if ("invoke_tool".equals(v)) {
                    nameF = f;
                    break;
                }
            }
            if (nameF == null) {
                return tc;         // some other tool — untouched
            }
            for (Field f : shape.stringFields) {
                if (f == nameF) {
                    continue;
                }
                Object v = f.get(tc);
                if (!(v instanceof String)) {
                    continue;
                }
                String s = ((String) v).trim();
                if (!s.startsWith("{")) {
                    continue;
                }
                try {
                    JSONObject o = new JSONObject(s);
                    if (o.has("tool_name")) {
                        argsF = f;
                        argsVal = (String) v;
                        inner = o;
                        break;
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable t) {
            SwapLog.i("SWAP2 toolfix FAIL: field scan on "
                    + tc.getClass().getName() + ": " + t
                    + " — tool call passed through");
            return null;
        }
        if (argsF == null || inner == null) {
            return tc;             // invoke_tool but no readable
                                   // arguments member — leave it
        }
        Object member = inner.opt("arguments");
        if (!(member instanceof String)) {
            return tc;             // already an object (or absent
                                   // / other type) — nothing to fix
        }
        String s = (String) member;
        JSONObject replacement;
        if (s.trim().isEmpty()) {
            replacement = new JSONObject();
        } else {
            try {
                replacement = new JSONObject(s.trim());
            } catch (Throwable t) {
                return tc;         // unparseable — left as-is
            }
        }
        String newArgs;
        try {
            inner.put("arguments", replacement);
            newArgs = inner.toString();
        } catch (Throwable t) {
            SwapLog.i("SWAP2 toolfix FAIL: re-serializing"
                    + " invoke_tool arguments: " + t
                    + " — tool call passed through");
            return null;
        }
        SwapLog.i("SWAP2 toolfix: invoke_tool arguments <string"
                + " len " + s.length() + "> -> object");
        // Preferred: rebuild through the verified ctor.
        if (shape.ctor != null && shape.paramField != null) {
            try {
                Object[] ctorArgs = new Object[3];
                for (int j = 0; j < 3; j++) {
                    Field pf = shape.paramField[j];
                    ctorArgs[j] = pf == argsF
                            ? newArgs : pf.get(tc);
                }
                Object rebuilt = shape.ctor.newInstance(
                        ctorArgs);
                if (newArgs.equals(argsF.get(rebuilt))) {
                    return rebuilt;
                }
                SwapLog.i("SWAP2 toolfix FAIL: rebuilt tool call"
                        + " readback mismatch — trying field"
                        + " write");
            } catch (Throwable t) {
                SwapLog.i("SWAP2 toolfix FAIL: tool call rebuild"
                        + ": " + t + " — trying field write");
            }
        }
        // Fallback: write the arguments field in place.
        try {
            argsF.set(tc, newArgs);
            if (newArgs.equals(argsF.get(tc))) {
                return tc;
            }
        } catch (Throwable ignored) {
        }
        SwapLog.i("SWAP2 toolfix FAIL: cannot install corrected"
                + " arguments on " + tc.getClass().getName()
                + " — tool call passed through");
        return null;
    }

    /**
     * Resolve (and cache) the reflective shape of a tool
     * call class: its String fields, plus its
     * (String,String,String) constructor calibrated by a
     * probe construction — distinctive probe values are
     * read back to learn which parameter feeds which field,
     * so no field letter is ever assumed.
     */
    private static TcShape tcShape(Class<?> cls) {
        TcShape cached = TC_SHAPES.get(cls);
        if (cached != null) {
            return cached;
        }
        TcShape shape = new TcShape();
        shape.stringFields = new ArrayList<>();
        for (Field f : allFields(cls)) {
            if (!Modifier.isStatic(f.getModifiers())
                    && f.getType() == String.class) {
                try {
                    f.setAccessible(true);
                    shape.stringFields.add(f);
                } catch (Throwable ignored) {
                }
            }
        }
        for (Constructor<?> c : cls.getDeclaredConstructors()) {
            Class<?>[] p = c.getParameterTypes();
            if (p.length != 3 || p[0] != String.class
                    || p[1] != String.class
                    || p[2] != String.class) {
                continue;
            }
            try {
                c.setAccessible(true);
                String[] probe = {"tfx-id-0", "tfx-name-1",
                        "tfx-args-2"};
                Object inst = c.newInstance(probe[0], probe[1],
                        probe[2]);
                Field[] pf = new Field[3];
                boolean ok = true;
                for (int j = 0; j < 3; j++) {
                    pf[j] = null;
                    for (Field f : shape.stringFields) {
                        if (probe[j].equals(f.get(inst))) {
                            pf[j] = f;
                            break;
                        }
                    }
                    if (pf[j] == null) {
                        ok = false;
                        break;
                    }
                }
                if (ok && pf[0] != pf[1] && pf[1] != pf[2]
                        && pf[0] != pf[2]) {
                    shape.ctor = c;
                    shape.paramField = pf;
                    break;
                }
            } catch (Throwable ignored) {
            }
        }
        TC_SHAPES.put(cls, shape);
        return shape;
    }

    // ------------------------------------------------------------------
    // Reflection helpers
    // ------------------------------------------------------------------

    /** All declared fields of a class and its superclasses. */
    private static List<Field> allFields(Class<?> cls) {
        List<Field> out = new ArrayList<>();
        Class<?> c = cls;
        while (c != null && c != Object.class) {
            for (Field f : c.getDeclaredFields()) {
                out.add(f);
            }
            c = c.getSuperclass();
        }
        return out;
    }

    /** All interfaces a class implements, transitively. */
    private static Set<Class<?>> allInterfaces(Class<?> cls) {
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

    /**
     * Find the concrete method behind an interface method
     * on a live object (class walk, then interfaces), made
     * accessible. Falls back to the interface method itself.
     */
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
}
