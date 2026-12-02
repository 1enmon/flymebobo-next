package com.chenan.flymebobo;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;

/** v980: 信息卡实时天气背景（wei 预览定版）——垫在
 * 信息卡整个框最底层的一层自绘背景：按当前天气状况
 * + 昼夜切状态（晴/多云/阴/雨/雪/雾霾 × 昼/夜），渐变
 * 底 + 装饰元素（阳光晕/月亮/星点/云/雨丝/雪）带轻动
 * 画。动画只在 View attach（面板显示且卡在场）时跑，
 * detach 即停、不留后台空转；帧率装饰级（40ms 一
 * 帧）。不透明度跟随信息卡透明度设置（构造时传入百
 * 分比，与卡面底色同一口径）。圆角自裁（与卡 radius
 * 同为 16dp），不依赖父容器裁剪。
 * v981: 本层零参与测量（见 onMeasure）——卡高恒由
 * 内容层按内容定，背景只被父容器二次测量拉到同尺寸
 * 铺满；夜空星点各自独立相位 + 独立周期闪烁（亮度
 * 0.25–1.0 呼吸式明暗，不同步整片闪）。
 * v982: wei 逐项看预览点版——① 四季层（本地月份自
 * 动判）：色调按季调（春嫩绿微调/夏饱和加深、晴昼
 * 阳光晕更大更亮、晴夜星更密/秋整卡暖橙/冬冷蓝去饱
 * 和、阳光晕减弱），春（晴/多云）花瓣、秋（晴/多云）
 * 落叶缓飘（昼夜都有）；② 雨丝重画——每根独立（长
 * 度 12–38dp、alpha 0.10–0.40、速度各异、约 1/3 更
 * 宽更淡模拟虚化、倾斜约 11°），告别 v980 的整齐斜
 * 线；③ 新增三态：雨夹雪 SLEET（雨丝 + 稀疏雪同
 * 屏）、冰雹 HAIL（白冰粒近垂直砸落、底部轻弹）、
 * 雷阵雨 THUNDER（密雨 + 约 6s 一道闪电：整卡双闪
 * 提亮 + 右上折线电光）。 */
public class InfoWxBgView extends View {

    public static final int ST_CLEAR = 0;
    public static final int ST_PARTLY = 1;
    public static final int ST_CLOUDY = 2;
    public static final int ST_RAIN = 3;
    public static final int ST_SNOW = 4;
    public static final int ST_FOG = 5;
    public static final int ST_SLEET = 6;
    public static final int ST_HAIL = 7;
    public static final int ST_THUNDER = 8;

    private static final int SEASON_SPRING = 0;
    private static final int SEASON_SUMMER = 1;
    private static final int SEASON_AUTUMN = 2;
    private static final int SEASON_WINTER = 3;

    private final int state;
    private final boolean night;
    private final int season;
    private final float alphaF;
    private final float density;
    private final float radiusPx;

    private final Paint gradPaint = new Paint();
    private final Paint decoPaint = new Paint(
            Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final Path bolt = new Path();
    private final RectF oval = new RectF();
    private LinearGradient grad;
    private RadialGradient sunGlow;
    private float sunGlowR;
    private int vw;
    private int vh;

    private final Handler animHandler =
            new Handler(Looper.getMainLooper());
    private boolean animRunning;
    private final Runnable animTick = new Runnable() {
        @Override
        public void run() {
            if (!animRunning) {
                return;
            }
            if (isShown()) {
                invalidate();
            }
            animHandler.postDelayed(this, 40);
        }
    };

    public InfoWxBgView(Context ctx, int state,
            boolean night, int alphaPct) {
        super(ctx);
        this.state = state;
        this.night = night;
        this.season = seasonNow();
        this.alphaF = Math.max(0,
                Math.min(100, alphaPct)) / 100f;
        this.density = ctx.getResources()
                .getDisplayMetrics().density;
        this.radiusPx = 16 * density;
    }

    /** v982: 季节按本地月份——3–5 春、6–8 夏、
     * 9–11 秋、12–2 冬。 */
    private static int seasonNow() {
        int m = java.util.Calendar.getInstance()
                .get(java.util.Calendar.MONTH) + 1;
        if (m >= 3 && m <= 5) {
            return SEASON_SPRING;
        }
        if (m >= 6 && m <= 8) {
            return SEASON_SUMMER;
        }
        if (m >= 9 && m <= 11) {
            return SEASON_AUTUMN;
        }
        return SEASON_WINTER;
    }

    private float dp(float v) {
        return v * density;
    }

    /** v981: 背景层零参与测量。普通 View 默认
     * onMeasure 在 AT_MOST 下返回可用空间全尺寸，
     * v980 把本层以 MATCH_PARENT 高放进 WRAP_CONTENT
     * 的根 FrameLayout，第一遍测量就按面板可用全高
     * 把根容器（连同卡）顶满。这里非 EXACTLY 一律报
     * 0，父高只由内容层决定；FrameLayout 定高后的二
     * 次测量会以 EXACTLY 把 MATCH_PARENT 子层拉到父
     * 的实际尺寸，那时如实接下——背景恰好铺满卡的
     * 自然高度，一像素不多。 */
    @Override
    protected void onMeasure(int widthMeasureSpec,
            int heightMeasureSpec) {
        int w = MeasureSpec.getMode(widthMeasureSpec)
                == MeasureSpec.EXACTLY
                        ? MeasureSpec.getSize(
                                widthMeasureSpec)
                        : 0;
        int h = MeasureSpec.getMode(heightMeasureSpec)
                == MeasureSpec.EXACTLY
                        ? MeasureSpec.getSize(
                                heightMeasureSpec)
                        : 0;
        setMeasuredDimension(w, h);
    }

    private int withAlpha(int rgb, int a) {
        int use = Math.round(a * alphaF);
        if (use < 0) {
            use = 0;
        }
        if (use > 255) {
            use = 255;
        }
        return Color.argb(use, Color.red(rgb),
                Color.green(rgb), Color.blue(rgb));
    }

    private static int blend(int c, int tint, float f) {
        int r = Math.round(Color.red(c)
                + (Color.red(tint) - Color.red(c)) * f);
        int g = Math.round(Color.green(c)
                + (Color.green(tint) - Color.green(c))
                        * f);
        int b = Math.round(Color.blue(c)
                + (Color.blue(tint) - Color.blue(c))
                        * f);
        return Color.rgb(r, g, b);
    }

    private static int desat(int c, float f) {
        int lum = Math.round(0.299f * Color.red(c)
                + 0.587f * Color.green(c)
                + 0.114f * Color.blue(c));
        return blend(c, Color.rgb(lum, lum, lum), f);
    }

    /** v982: 季节色调——在状态基础渐变上按季调：
     * 春向嫩绿、夏加深饱和（向深蓝压）、秋向琥珀暖
     * 橙、冬先去饱和再微染冷蓝。昼夜各一套强度。 */
    private void seasonAdjust(int[] pal) {
        switch (season) {
            case SEASON_SPRING: {
                int tint = night ? 0x2E6B4F : 0x8FD0A0;
                float[] f = night
                        ? new float[]{0.10f, 0.14f, 0.18f}
                        : new float[]{0.10f, 0.16f, 0.26f};
                for (int i = 0; i < 3; i++) {
                    pal[i] = blend(pal[i], tint, f[i]);
                }
                break;
            }
            case SEASON_SUMMER: {
                int tint = night ? 0x10234A : 0x1665C4;
                float[] f = night
                        ? new float[]{0.16f, 0.13f, 0.10f}
                        : new float[]{0.22f, 0.15f, 0.08f};
                for (int i = 0; i < 3; i++) {
                    pal[i] = blend(pal[i], tint, f[i]);
                }
                break;
            }
            case SEASON_AUTUMN: {
                int tint = night ? 0x8A5A28 : 0xC97E3F;
                float[] f = night
                        ? new float[]{0.15f, 0.19f, 0.23f}
                        : new float[]{0.22f, 0.32f, 0.42f};
                for (int i = 0; i < 3; i++) {
                    pal[i] = blend(pal[i], tint, f[i]);
                }
                break;
            }
            case SEASON_WINTER: {
                float d = night ? 0.20f : 0.30f;
                for (int i = 0; i < 3; i++) {
                    pal[i] = blend(desat(pal[i], d),
                            0x8AA8C4, 0.08f);
                }
                break;
            }
            default:
                break;
        }
    }

    /** 状态 × 昼夜的渐变三段色（顶/中/底），再过
     * 一遍季节色调。 */
    private int[] palette() {
        int[] pal;
        if (night) {
            switch (state) {
                case ST_RAIN:
                    pal = new int[]{0x0A1428, 0x16283F,
                            0x22344E};
                    break;
                case ST_SNOW:
                    pal = new int[]{0x101C30, 0x1D2F47,
                            0x2C4258};
                    break;
                case ST_FOG:
                    pal = new int[]{0x14161F, 0x23252E,
                            0x33343C};
                    break;
                case ST_SLEET:
                    pal = new int[]{0x0A1220, 0x1A2A3E,
                            0x28394E};
                    break;
                case ST_HAIL:
                    pal = new int[]{0x070B12, 0x141C28,
                            0x202C3C};
                    break;
                case ST_THUNDER:
                    pal = new int[]{0x04060C, 0x0B1120,
                            0x141F36};
                    break;
                default:
                    pal = new int[]{0x070D1F, 0x12203F,
                            0x1D3358};
                    break;
            }
        } else {
            switch (state) {
                case ST_CLEAR:
                    pal = new int[]{0x2F7FD0, 0x5EA9E6,
                            0xA8D4F5};
                    break;
                case ST_PARTLY:
                    pal = new int[]{0x4A7FB5, 0x86AECD,
                            0xB9CFE4};
                    break;
                case ST_CLOUDY:
                    pal = new int[]{0x5B6B80, 0x7E8EA3,
                            0xA7B3C2};
                    break;
                case ST_RAIN:
                    pal = new int[]{0x24344D, 0x3A506E,
                            0x57708F};
                    break;
                case ST_SNOW:
                    pal = new int[]{0x5E7186, 0x8CA0B5,
                            0xC3D2E0};
                    break;
                case ST_FOG:
                    pal = new int[]{0x7A7563, 0x9A927B,
                            0xB8B09A};
                    break;
                case ST_SLEET:
                    pal = new int[]{0x31435F, 0x4A6076,
                            0x6D8296};
                    break;
                case ST_HAIL:
                    pal = new int[]{0x2C3644, 0x46525F,
                            0x5F7080};
                    break;
                case ST_THUNDER:
                    pal = new int[]{0x1D2739, 0x2F3C55,
                            0x46587A};
                    break;
                default:
                    pal = new int[]{0x4A7FB5, 0x86AECD,
                            0xB9CFE4};
                    break;
            }
        }
        seasonAdjust(pal);
        return pal;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow,
            int oh) {
        super.onSizeChanged(w, h, ow, oh);
        vw = w;
        vh = h;
        int[] pal = palette();
        grad = new LinearGradient(0, 0, 0,
                Math.max(1, h),
                new int[]{withAlpha(pal[0], 255),
                        withAlpha(pal[1], 255),
                        withAlpha(pal[2], 255)},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP);
        gradPaint.setShader(grad);
        // v982: 阳光晕随季——夏更大更亮、冬更小更弱。
        float gr = dp(season == SEASON_SUMMER ? 118
                : season == SEASON_WINTER ? 80 : 95);
        sunGlowR = gr;
        int gA = season == SEASON_WINTER ? 150 : 235;
        int gB = season == SEASON_WINTER ? 55 : 90;
        sunGlow = new RadialGradient(0, 0, gr,
                new int[]{withAlpha(0xFFECAA, gA),
                        withAlpha(0xFFECAA, gB),
                        withAlpha(0xFFECAA, 0)},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP);
        clip.reset();
        clip.addRoundRect(0, 0, w, h, radiusPx,
                radiusPx, Path.Direction.CW);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        animRunning = true;
        animHandler.removeCallbacks(animTick);
        animHandler.post(animTick);
    }

    @Override
    protected void onDetachedFromWindow() {
        animRunning = false;
        animHandler.removeCallbacks(animTick);
        super.onDetachedFromWindow();
    }

    /** 确定性伪随机（按序号取 [0,1)），星位/雪位每帧
     * 同一布局、不逐帧重摇。 */
    private static float rnd(int seed) {
        int x = seed * 1103515245 + 12345;
        x = (x >> 8) & 0x7FFF;
        return (x % 1000) / 1000f;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (vw <= 0 || vh <= 0) {
            return;
        }
        long t = SystemClock.uptimeMillis();
        canvas.save();
        canvas.clipPath(clip);
        gradPaint.setShader(grad);
        canvas.drawRect(0, 0, vw, vh, gradPaint);
        if (night) {
            drawNight(canvas, t);
        }
        switch (state) {
            case ST_CLEAR:
            case ST_PARTLY:
                if (!night) {
                    drawSun(canvas, t);
                }
                drawClouds(canvas, t,
                        state == ST_CLEAR ? 2 : 3);
                if (season == SEASON_SPRING) {
                    drawFallLeaves(canvas, t, true);
                } else if (season == SEASON_AUTUMN) {
                    drawFallLeaves(canvas, t, false);
                }
                break;
            case ST_CLOUDY:
                drawClouds(canvas, t, 4);
                break;
            case ST_RAIN:
                drawClouds(canvas, t, 2);
                drawRain(canvas, t, 30);
                break;
            case ST_SLEET:
                drawClouds(canvas, t, 2);
                drawRain(canvas, t, 18);
                drawSnow(canvas, t, 12, 170);
                break;
            case ST_HAIL:
                drawClouds(canvas, t, 2);
                drawHail(canvas, t);
                break;
            case ST_THUNDER:
                drawClouds(canvas, t, 3);
                drawRain(canvas, t, 38);
                drawLightning(canvas, t);
                break;
            case ST_SNOW:
                drawClouds(canvas, t, 2);
                drawSnow(canvas, t, 22, 185);
                break;
            case ST_FOG:
                drawFog(canvas, t);
                break;
            default:
                break;
        }
        canvas.restore();
    }

    private void drawSun(Canvas canvas, long t) {
        float cx = vw * 0.84f;
        float cy = vh * 0.10f;
        // 光晕呼吸：半径随时间 ±6% 缓动。
        float breathe = 1f + 0.06f * (float) Math.sin(
                t / 1400.0);
        canvas.save();
        canvas.translate(cx, cy);
        canvas.scale(breathe, breathe);
        decoPaint.setShader(sunGlow);
        canvas.drawCircle(0, 0, sunGlowR, decoPaint);
        canvas.restore();
        decoPaint.setShader(null);
        int coreA = season == SEASON_WINTER ? 190 : 235;
        decoPaint.setColor(withAlpha(0xFFEFA8, coreA));
        float coreR = dp(season == SEASON_SUMMER
                ? 19 : 17);
        canvas.drawCircle(cx, cy, coreR, decoPaint);
    }

    private void drawNight(Canvas canvas, long t) {
        boolean starry = state == ST_CLEAR
                || state == ST_PARTLY
                || state == ST_CLOUDY;
        if (starry) {
            int n = state == ST_CLOUDY ? 16 : 34;
            if (season == SEASON_SUMMER) {
                // v982: 夏夜星更密。
                n = state == ST_CLOUDY ? 20 : 46;
            }
            for (int i = 0; i < n; i++) {
                float x = rnd(i * 3 + 1) * vw;
                float y = rnd(i * 3 + 2) * vh * 0.62f;
                // v981: 每颗星独立相位 + 独立周期
                // （1.5–4.7s，种子定值、逐帧稳定），
                // 亮度在 0.25–1.0 间正弦呼吸——各自
                // 明暗、互不同步，幅度克制不刺眼。
                double phase = rnd(i * 7 + 51)
                        * Math.PI * 2;
                double period = 1500
                        + rnd(i * 7 + 52) * 3200;
                float tw = 0.5f + 0.5f * (float) Math
                        .sin(t * Math.PI * 2 / period
                                + phase);
                int a = Math.round(255
                        * (0.25f + 0.75f * tw));
                decoPaint.setColor(
                        withAlpha(0xFFFFFF, a));
                float r = dp(0.8f)
                        + rnd(i * 3 + 3) * dp(1.1f);
                canvas.drawCircle(x, y, r, decoPaint);
            }
        }
        if (state == ST_CLEAR || state == ST_PARTLY) {
            float cx = vw * 0.84f;
            float cy = vh * 0.16f;
            decoPaint.setColor(withAlpha(0xFDF6D8,
                    235));
            canvas.drawCircle(cx, cy, dp(15),
                    decoPaint);
            decoPaint.setColor(withAlpha(0xE8D894,
                    120));
            canvas.drawCircle(cx - dp(5), cy - dp(3),
                    dp(3.2f), decoPaint);
            canvas.drawCircle(cx + dp(4), cy + dp(5),
                    dp(2.4f), decoPaint);
        }
    }

    /** 云：每朵 = 三个交叠圆角团，横向缓飘、绕回。 */
    private void drawClouds(Canvas canvas, long t,
            int count) {
        int rgb = night ? 0xFFFFFF : 0xFFFFFF;
        int baseA = night ? 16
                : (state == ST_CLOUDY ? 52 : 40);
        for (int i = 0; i < count; i++) {
            float wDp = 74 + rnd(i * 5 + 11) * 60;
            float wPx = dp(wDp);
            float range = vw + wPx * 2;
            float speed = dp(3.2f)
                    + rnd(i * 5 + 12) * dp(2.6f);
            float x = ((rnd(i * 5 + 13) * range
                    + t / 1000f * speed) % range) - wPx;
            float y = dp(4) + rnd(i * 5 + 14)
                    * Math.max(dp(10), vh * 0.34f);
            float hPx = dp(15) + rnd(i * 5 + 15)
                    * dp(7);
            decoPaint.setColor(withAlpha(rgb, baseA));
            canvas.drawRoundRect(x, y, x + wPx,
                    y + hPx, hPx / 2, hPx / 2,
                    decoPaint);
            canvas.drawRoundRect(x + wPx * 0.18f,
                    y - hPx * 0.42f, x + wPx * 0.72f,
                    y + hPx * 0.5f, hPx / 2, hPx / 2,
                    decoPaint);
        }
    }

    /** v982: 雨丝重画——每根独立：长度 12–38dp、
     * alpha 0.10–0.40、下落速度各异（种子定值）；
     * 约 1/3 的根更宽（2.1dp）且 alpha 减半，模拟
     * 远处虚化；倾斜约 11°（dx = -len·tan11°≈
     * 0.194·len）；圆头线帽收尾柔和。 */
    private void drawRain(Canvas canvas, long t,
            int n) {
        decoPaint.setStyle(Paint.Style.STROKE);
        decoPaint.setStrokeCap(Paint.Cap.ROUND);
        float range = vh + dp(46);
        for (int i = 0; i < n; i++) {
            float len = dp(12 + rnd(i * 11 + 41) * 26);
            boolean soft = rnd(i * 11 + 42) < 0.34f;
            float width = soft ? dp(2.1f)
                    : dp(0.9f + rnd(i * 11 + 43) * 0.5f);
            decoPaint.setStrokeWidth(width);
            int a = Math.round(255 * (0.10f
                    + rnd(i * 11 + 44) * 0.30f)
                    * (soft ? 0.5f : 1f));
            float speed = dp(430
                    + rnd(i * 11 + 45) * 330);
            float x = rnd(i * 11 + 46) * (vw + dp(36));
            float y = (rnd(i * 11 + 47) * range
                    + t / 1000f * speed) % range - dp(40);
            decoPaint.setColor(withAlpha(0xCDE8FF, a));
            canvas.drawLine(x, y, x - len * 0.194f,
                    y + len, decoPaint);
        }
        decoPaint.setStrokeWidth(0);
        decoPaint.setStrokeCap(Paint.Cap.BUTT);
        decoPaint.setStyle(Paint.Style.FILL);
    }

    private void drawSnow(Canvas canvas, long t,
            int n, int alpha) {
        for (int i = 0; i < n; i++) {
            float fall = dp(24) + rnd(i * 7 + 31)
                    * dp(20);
            float y = (rnd(i * 7 + 32) * vh
                    + t / 1000f * fall)
                    % (vh + dp(8)) - dp(4);
            float sway = (float) Math.sin(
                    t / 1600.0 + i * 2.1) * dp(9);
            float x = rnd(i * 7 + 33) * vw + sway;
            float r = dp(1.3f) + rnd(i * 7 + 34)
                    * dp(1.6f);
            decoPaint.setColor(withAlpha(0xFFFFFF,
                    alpha));
            canvas.drawCircle(x, y, r, decoPaint);
        }
    }

    /** v982: 冰雹——白色小冰粒（径约 3.2–4.6dp，
     * 带高光点）近垂直快速砸落，到各自的「地面」
     * （卡底上方随机浅位）轻弹一下再循环。 */
    private void drawHail(Canvas canvas, long t) {
        int n = 16;
        for (int i = 0; i < n; i++) {
            float r = dp(1.6f + rnd(i * 13 + 61)
                    * 0.7f);
            float floor = vh - dp(4)
                    - rnd(i * 13 + 62) * dp(16);
            float cycle = floor + dp(26);
            float speed = dp(600 + rnd(i * 13 + 63)
                    * 280);
            float pos = (rnd(i * 13 + 64) * cycle
                    + t / 1000f * speed) % cycle;
            float y;
            if (pos < floor) {
                y = pos;
            } else {
                float bp = (pos - floor) / dp(26);
                y = floor - (float) Math.sin(
                        bp * Math.PI) * dp(4.5f);
            }
            float x = rnd(i * 13 + 65) * vw
                    - pos * 0.03f;
            decoPaint.setColor(withAlpha(0xDCEEFF,
                    215));
            canvas.drawCircle(x, y, r, decoPaint);
            decoPaint.setColor(withAlpha(0xFFFFFF,
                    235));
            canvas.drawCircle(x - r * 0.3f,
                    y - r * 0.3f, r * 0.38f,
                    decoPaint);
        }
    }

    /** v982: 闪电——约 6s 一个周期：整卡提亮双闪
     * （主峰 + 0.75 倍次峰的三角包络）+ 右上折线电
     * 光同包络显形，alpha 克制（提亮峰值约 95）。 */
    private void drawLightning(Canvas canvas, long t) {
        long lt = t % 6000;
        float env = Math.max(tri(lt, 70, 80),
                0.75f * tri(lt, 300, 100));
        if (env <= 0.01f) {
            return;
        }
        decoPaint.setColor(withAlpha(0xE8ECFF,
                Math.round(95 * env)));
        canvas.drawRect(0, 0, vw, vh, decoPaint);
        float bx = vw * 0.76f;
        float by = vh * 0.03f;
        float s = dp(0.9f);
        bolt.reset();
        bolt.moveTo(bx + 11 * s, by);
        bolt.lineTo(bx + 3 * s, by + 22 * s);
        bolt.lineTo(bx + 9 * s, by + 22 * s);
        bolt.lineTo(bx + 6 * s, by + 40 * s);
        bolt.lineTo(bx + 18 * s, by + 15 * s);
        bolt.lineTo(bx + 11 * s, by + 15 * s);
        bolt.close();
        decoPaint.setColor(withAlpha(0xFFE98A,
                Math.round(235 * env)));
        canvas.drawPath(bolt, decoPaint);
    }

    private static float tri(long lt, long center,
            long half) {
        long d = Math.abs(lt - center);
        if (d >= half) {
            return 0f;
        }
        return 1f - (float) d / half;
    }

    /** v982: 季节粒子——春花瓣（粉椭圆瓣）/ 秋落叶
     * （橙黄椭圆叶），只在晴/多云出：慢落 + 横向摆
     * 动 + 自转，昼夜同款。 */
    private void drawFallLeaves(Canvas canvas, long t,
            boolean petal) {
        int n = petal ? 7 : 6;
        int[] leafRgb = {0xE89034, 0xC45428,
                0xF0B254};
        float wDp = petal ? 7.5f : 8.5f;
        float hDp = petal ? 4.6f : 5.6f;
        float range = vh + dp(24);
        for (int i = 0; i < n; i++) {
            float fall = dp(17 + rnd(i * 9 + 71) * 9);
            float y = (rnd(i * 9 + 72) * range
                    + t / 1000f * fall) % range - dp(12);
            float sway = (float) Math.sin(
                    t / 1500.0 + i * 1.9) * dp(13);
            float x = rnd(i * 9 + 73) * vw + sway;
            float rot = (float) (t / 22.0
                    * (0.6 + rnd(i * 9 + 74) * 0.7)
                    + i * 47) % 360f;
            canvas.save();
            canvas.translate(x, y);
            canvas.rotate(rot);
            decoPaint.setColor(withAlpha(petal
                    ? 0xFFB7CD : leafRgb[i % 3],
                    petal ? 205 : 215));
            oval.set(-dp(wDp) / 2, -dp(hDp) / 2,
                    dp(wDp) / 2, dp(hDp) / 2);
            canvas.drawOval(oval, decoPaint);
            canvas.restore();
        }
    }

    /** 雾/霾：三道横向软带，极缓漂移（近乎静态）。 */
    private void drawFog(Canvas canvas, long t) {
        for (int i = 0; i < 3; i++) {
            float y = vh * (0.22f + i * 0.26f);
            float hPx = dp(20 + i * 5);
            float drift = (float) Math.sin(
                    t / 5200.0 + i * 2.0) * dp(12);
            decoPaint.setColor(withAlpha(0xE8E2CE,
                    night ? 14 : 30));
            canvas.drawRoundRect(-dp(20) + drift,
                    y, vw + dp(20) + drift, y + hPx,
                    hPx / 2, hPx / 2, decoPaint);
        }
    }
}
