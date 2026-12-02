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
 * ONE arbitrary suspend-function call to completion
 * (v0.36) — the generalisation of StreamDriver (which
 * drives exactly one Flow.collect). AgentBg uses it to
 * call the host's session factory and the session's
 * submit method reflectively, from module code, without
 * ever creating a host continuation by hand (the
 * v0.32/v0.33 lesson).
 *
 * Like StreamDriver, this class is compiled against a
 * compile-time-only kotlin-stdlib and dexed ALONE (with
 * StreamDriver, into assets/stream_driver.bin) — never
 * part of the module dex. At runtime its bytes are
 * defined through an InMemoryDexClassLoader whose
 * parent is the HOST (super Aicy) classloader, so every
 * kotlin type referenced here resolves to the host's
 * own stdlib copy.
 *
 * Shape: a suspend lambda (Function2) with exactly one
 * suspension point.
 *   label 0: throwOnFailure(start value), then
 *            method.invoke(target, args + this).
 *            COROUTINE_SUSPENDED -> return it (the
 *            callee's machinery resumes this machine
 *            with the call's return value); any other
 *            result -> the call completed synchronously
 *            and that result IS the return value, hand
 *            it straight back (BaseContinuationImpl
 *            delivers it to the completion).
 *   label 1: resumed after the suspension —
 *            throwOnFailure(result) rethrows a failed
 *            call into BaseContinuationImpl (which
 *            delivers it to the completion); success ->
 *            result is the call's return value, return
 *            it.
 * The completion is a plain Continuation interface
 * proxy owned by module code; it records the final
 * outcome (the value itself on success, a
 * Result$Failure on failure). This class never touches
 * kotlinx.
 *
 * Fields are set reflectively by module code on a
 * template instance; create() copies them into the
 * machine instance that actually runs (the standard
 * generated-lambda pattern).
 */
public final class CallDriver extends ContinuationImpl
        implements Function2 {

    /** Reflective target: the object to invoke on, or
     *  null for a static method. */
    public Object target;

    /** The suspend method to invoke. Its last declared
     *  parameter must be a Continuation; it is NOT part
     *  of args — this machine appends itself. The method
     *  must already be setAccessible by module code. */
    public Method method;

    /** Arguments WITHOUT the trailing continuation. */
    public Object[] args;

    /** State-machine label: 0 = not started,
     *  1 = suspended inside the call, 2 = done. */
    public int label;

    public CallDriver(Continuation<Object> completion) {
        super(completion);
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public Continuation create(Object value,
            Continuation completion) {
        CallDriver d = new CallDriver(
                (Continuation<Object>) completion);
        d.target = target;
        d.method = method;
        d.args = args;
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
        return ((CallDriver) create(receiver,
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
                Object[] full =
                        new Object[args.length + 1];
                System.arraycopy(args, 0, full, 0,
                        args.length);
                full[args.length] = this;
                Object r;
                try {
                    r = method.invoke(target, full);
                } catch (InvocationTargetException e) {
                    throw sneaky(e.getCause());
                } catch (Exception e) {
                    throw sneaky(e);
                }
                if (r == suspended) {
                    return suspended;
                }
                label = 2;
                return r;
            }
            case 1: {
                label = 2;
                ResultKt.throwOnFailure(result);
                return result;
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
