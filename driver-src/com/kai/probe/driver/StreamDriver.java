package com.kai.probe.driver;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import kotlin.ResultKt;
import kotlin.Unit;
import kotlin.coroutines.Continuation;
import kotlin.coroutines.intrinsics.IntrinsicsKt;
import kotlin.coroutines.jvm.internal.ContinuationImpl;
import kotlin.jvm.functions.Function2;

/**
 * Hand-written suspend-lambda state machine that drives
 * ONE Flow collection to completion (v0.35).
 *
 * This class is compiled against a compile-time-only
 * kotlin-stdlib and dexed ALONE — it is never part of
 * the module dex. At runtime its dex bytes (bundled in
 * the probe APK as assets/stream_driver.bin) are
 * defined through an InMemoryDexClassLoader whose
 * parent is the HOST (super Aicy) classloader, so every
 * kotlin type referenced here — ContinuationImpl,
 * Function2, ResultKt, IntrinsicsKt, Unit — resolves
 * to the host's own stdlib copy and this machine is
 * type-identical to a state machine the host itself
 * would generate. (v0.33's lesson: the same class
 * loaded by the MODULE's InMemoryDex loader cannot
 * even resolve its ContinuationImpl superclass.)
 *
 * Shape: a suspend lambda (Function2) with exactly one
 * suspension point.
 *   label 0: throwOnFailure(start value), then
 *            collectMethod.invoke(flow, collector,
 *            this). COROUTINE_SUSPENDED -> return it
 *            (the flow's own machinery resumes this
 *            machine when the collection finishes);
 *            any other result -> collection completed
 *            synchronously, return Unit.
 *   label 1: resumed after the suspension —
 *            throwOnFailure(result) rethrows a failed
 *            collection into BaseContinuationImpl,
 *            which delivers it to the completion;
 *            success -> return Unit.
 * The completion (supplied by the caller through
 * create()/the constructor) is a plain Continuation
 * interface proxy owned by module code; it records the
 * final outcome. This class never touches kotlinx.
 *
 * Fields are set reflectively by module code on a
 * template instance; create() copies them into the
 * machine instance that actually runs (the standard
 * generated-lambda pattern).
 */
public final class StreamDriver extends ContinuationImpl
        implements Function2 {

    /** The Flow instance to collect (host object). */
    public Object flow;

    /** FlowCollector proxy (defined in the host loader
     *  domain by module code); emit feeds the sink
     *  synchronously and never suspends. */
    public Object collector;

    /** The flow's collect(collector, continuation)
     *  method, resolved on the flow instance by module
     *  code. */
    public Method collectMethod;

    /** State-machine label: 0 = not started,
     *  1 = suspended inside collect, 2 = done. */
    public int label;

    public StreamDriver(Continuation<Object> completion) {
        super(completion);
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public Continuation create(Object value,
            Continuation completion) {
        StreamDriver d = new StreamDriver(
                (Continuation<Object>) completion);
        d.flow = flow;
        d.collector = collector;
        d.collectMethod = collectMethod;
        return d;
    }

    @Override
    @SuppressWarnings("rawtypes")
    public Continuation create(Continuation completion) {
        return create(null, completion);
    }

    @Override
    @SuppressWarnings("rawtypes")
    public Object invoke(Object receiver,
            Object continuation) {
        return ((StreamDriver) create(receiver,
                (Continuation) continuation))
                .invokeSuspend(Unit.INSTANCE);
    }

    @Override
    protected Object invokeSuspend(Object result) {
        Object suspended =
                IntrinsicsKt.getCOROUTINE_SUSPENDED();
        switch (label) {
            case 0: {
                ResultKt.throwOnFailure(result);
                label = 1;
                Object r;
                try {
                    r = collectMethod.invoke(flow,
                            collector, this);
                } catch (InvocationTargetException e) {
                    throw sneaky(e.getCause());
                } catch (Exception e) {
                    throw sneaky(e);
                }
                if (r == suspended) {
                    return suspended;
                }
                label = 2;
                return Unit.INSTANCE;
            }
            case 1: {
                label = 2;
                ResultKt.throwOnFailure(result);
                return Unit.INSTANCE;
            }
            default:
                throw new IllegalStateException(
                        "call to 'resume' before 'invoke'"
                                + " with coroutine");
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable>
            RuntimeException sneaky(Throwable t) throws T {
        throw (T) t;
    }
}
