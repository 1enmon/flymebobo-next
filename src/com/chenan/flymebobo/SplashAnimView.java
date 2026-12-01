package com.chenan.flymebobo;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.LinearInterpolator;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** v916: 启动动画方案 A「气泡上浮·呼吸汇聚」
 * （wei 2026-12-02 选定，预览 qing-qi-pao-qi-
 * dong-dong-hua-yu-lan）：小气泡自屏幕下方升起、
 * 向中间的 App 图标（浅蓝渐变底 + 白气泡）汇聚
 * 消失；图标随之呼吸两次；左侧细边（呼吸灯的形
 * 象）同步亮起。全程约 2.2 秒，由宿主
 * （MainActivity 的全屏遮罩）驱动：点任意处跳
 * 过、播完回调衔接主页入场动画。系统减弱动态时
 * 宿主走静态模式（setStaticMode：只画终态一帧，
 * 靠遮罩淡入淡出降级）。
 * 时序（t 秒，总 2.2）：气泡升起汇聚 0–1.5（单
 * 颗行程 0.85、起步错开 0–0.5）；图标 0–0.25 淡
 * 入、0–1.0 涨到满尺寸，1.0–2.2 呼吸两轮（每轮
 * 0.6 秒、幅度 5%）；细边 1.05–1.65 淡亮。 */
public class SplashAnimView extends View {

    private static final long DURATION_MS = 2200;
    private static final int TEAL = Color.rgb(13, 159, 138);

    private static class Bubble {
        float startXFrac;
        float radiusPx;
        float delay;
        float phase;
        int color;
    }

    private final List<Bubble> bubbles = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private ValueAnimator anim;
    private float progress;
    private boolean staticMode;
    private Runnable onDone;
    private boolean doneFired;

    public SplashAnimView(Context context) {
        super(context);
        Random rnd = new Random(916);
        int[] colors = new int[]{
                Color.WHITE,
                Color.rgb(186, 230, 253),
                Color.rgb(153, 246, 228)};
        for (int i = 0; i < 14; i++) {
            Bubble b = new Bubble();
            b.startXFrac = 0.12f + rnd.nextFloat() * 0.76f;
            b.radiusPx = dp(3.5f) + rnd.nextFloat() * dp(4.5f);
            b.delay = rnd.nextFloat() * 0.5f;
            b.phase = rnd.nextFloat() * (float) (Math.PI * 2);
            b.color = colors[i % colors.length];
            bubbles.add(b);
        }
    }

    /** 静态模式（减弱动态降级）：只画终态一帧。 */
    public void setStaticMode() {
        staticMode = true;
        progress = 1f;
        invalidate();
    }

    public void start(Runnable onDone) {
        this.onDone = onDone;
        doneFired = false;
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(DURATION_MS);
        anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(
                new ValueAnimator.AnimatorUpdateListener() {
                    @Override
                    public void onAnimationUpdate(
                            ValueAnimator a) {
                        progress = (Float) a.getAnimatedValue();
                        invalidate();
                    }
                });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator a) {
                fireDone();
            }

            @Override
            public void onAnimationCancel(Animator a) {
                // 取消不算播完：宿主跳过时走自己的收尾，
                // 这里不回调，防双重衔接。
            }
        });
        anim.start();
    }

    public void cancel() {
        if (anim != null) {
            anim.cancel();
            anim = null;
        }
    }

    private void fireDone() {
        if (!doneFired) {
            doneFired = true;
            if (onDone != null) {
                onDone.run();
            }
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        float t = staticMode ? 2.2f : progress * 2.2f;
        float cx = w / 2f;
        float iconCy = h * 0.42f;

        // 左侧细边（呼吸灯形象）：1.05s 起淡亮，
        // 外发光 + 芯线两层。
        float stripA = clamp01((t - 1.05f) / 0.6f);
        if (stripA > 0) {
            float sh = dp(96);
            float top = h / 2f - sh / 2f;
            paint.setColor(TEAL);
            paint.setAlpha((int) (64 * stripA));
            canvas.drawRect(0, top, dp(11), top + sh, paint);
            paint.setAlpha((int) (235 * stripA));
            canvas.drawRect(0, top, dp(3), top + sh, paint);
        }

        // 小气泡：自底部升起、汇向图标中心，末段
        // 淡出（汇进去了）。
        if (!staticMode) {
            for (Bubble b : bubbles) {
                float q = clamp01((t - b.delay) / 0.85f);
                if (q <= 0f || q >= 1f) {
                    continue;
                }
                float e = easeOutCubic(q);
                float x = b.startXFrac * w
                        + (cx - b.startXFrac * w) * e
                        + (float) Math.sin(q * Math.PI * 2
                                + b.phase) * dp(10) * (1 - q);
                float y = (h + b.radiusPx)
                        + (iconCy - (h + b.radiusPx)) * e;
                float a = q < 0.7f ? 0.95f
                        : 0.95f * (1 - (q - 0.7f) / 0.3f);
                paint.setColor(b.color);
                paint.setAlpha((int) (255 * a));
                canvas.drawCircle(x, y,
                        b.radiusPx * (1 - 0.25f * q), paint);
            }
        }

        // App 图标：浅蓝渐变圆角底 + 白气泡（带尾
        // 巴与三颗蓝点）。
        float sz = dp(92);
        int iconAlpha = (int) (255 * clamp01(t / 0.25f));
        float grow = easeOutCubic(clamp01(t / 1.0f));
        float s = 0.90f + 0.10f * grow;
        if (t > 1.0f) {
            double ph = (t - 1.0) / 0.6 * 2 * Math.PI;
            s *= 1f + 0.05f * (0.5f
                    - 0.5f * (float) Math.cos(ph));
        }
        canvas.save();
        canvas.translate(cx, iconCy);
        canvas.scale(s, s);
        Paint ip = new Paint(Paint.ANTI_ALIAS_FLAG);
        ip.setShader(new LinearGradient(0, -sz / 2, 0, sz / 2,
                Color.rgb(125, 211, 252),
                Color.rgb(56, 189, 248),
                Shader.TileMode.CLAMP));
        ip.setAlpha(iconAlpha);
        canvas.drawRoundRect(
                new RectF(-sz / 2, -sz / 2, sz / 2, sz / 2),
                sz * 0.26f, sz * 0.26f, ip);
        ip.setShader(null);
        float bw = sz * 0.60f;
        float bh = sz * 0.44f;
        RectF br = new RectF(-bw / 2, -bh / 2 - sz * 0.03f,
                bw / 2, bh / 2 - sz * 0.03f);
        Paint wp = new Paint(Paint.ANTI_ALIAS_FLAG);
        wp.setColor(Color.WHITE);
        wp.setAlpha(iconAlpha);
        canvas.drawRoundRect(br, sz * 0.15f, sz * 0.15f, wp);
        Path tail = new Path();
        tail.moveTo(-bw * 0.30f, br.bottom - 1);
        tail.lineTo(-bw * 0.02f, br.bottom - 1);
        tail.lineTo(-bw * 0.32f, br.bottom + sz * 0.13f);
        tail.close();
        canvas.drawPath(tail, wp);
        Paint dp2 = new Paint(Paint.ANTI_ALIAS_FLAG);
        dp2.setColor(Color.rgb(56, 189, 248));
        dp2.setAlpha(iconAlpha);
        for (int i = -1; i <= 1; i++) {
            canvas.drawCircle(i * bw * 0.20f, br.centerY(),
                    sz * 0.045f, dp2);
        }
        canvas.restore();
        paint.setAlpha(255);
    }

    private float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    private float easeOutCubic(float q) {
        float u = 1 - q;
        return 1 - u * u * u;
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}
