package android.view;

import android.os.Looper;

/**
 * 编译期桩（v816）：android.view.InputEventReceiver
 * 是 @hide 框架类、不在 SDK 的 android.jar 里。本
 * 文件只供 javac 在类路径上对上类型与方法签名，绝
 * 不打包进 APK（build816.sh 单独编译到临时目录、
 * 只进 -cp）；运行时由 SystemUI 进程的引导类路径
 * 提供真类，签名与 AOSP API 34 的真类一致。
 */
public abstract class InputEventReceiver {

    public InputEventReceiver(InputChannel inputChannel,
            Looper looper) {
        throw new RuntimeException("compile-time stub");
    }

    public void onInputEvent(InputEvent event) {
    }

    public void onBatchedInputEventPending() {
    }

    public final void finishInputEvent(InputEvent event,
            boolean handled) {
    }

    public void dispose() {
    }
}
