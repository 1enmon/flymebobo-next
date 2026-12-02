package com.chenan.flymebobo;

import android.content.Context;
import android.content.Intent;
import io.github.libxposed.api.XposedModule;

/**
 * v928: Agent 换供血 / 借识图（SwapCore / ToolFix /
 * AicyVision，均自 TaskAgentProbe v0.35 移植）的统
 * 一日志口——与 AicyBorrow.log 同路：ACTION_AICY_LOG
 * 广播回 App/SystemUI 落 FileLog（Aicy 进程里 FileLog
 * 不落盘），外加 module.log 一份。安装时由 AgentSwap
 * 注入 module 与宿主 Application；未注入时静默丢弃
 * （钩子可能先于注入跑，日志丢了也不能影响 fail-open）。
 */
public final class SwapLog {
    private static volatile XposedModule module;
    private static volatile Context app;

    private SwapLog() {
    }

    static void init(XposedModule m, Context ctx) {
        module = m;
        app = ctx;
    }

    public static void i(String msg) {
        try {
            Context ctx = app;
            if (ctx != null) {
                Intent it = new Intent(AicyBorrow.ACTION_AICY_LOG);
                it.setPackage("com.chenan.flymebobo");
                it.putExtra("msg", msg);
                ctx.sendBroadcast(it);
            }
        } catch (Throwable ignored) {
        }
        try {
            XposedModule m = module;
            if (m != null) {
                m.log(4, "flymebobo", msg);
            }
        } catch (Throwable ignored) {
        }
    }
}
