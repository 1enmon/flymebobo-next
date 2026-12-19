package com.chenan.flymebobo;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** v1327: 充电全屏动画——右上角樱花树（wei 2026-12-19 04:09
 * 「做吧」点头，预览 chong-dian-ying-hua-shu-yu-lan）。
 * 插上充电器时播一次，全程约 4.25 秒，三段：
 * ① 0–0.95s：樱花树从右上角长出来（树干+树枝往左往下
 * 展开，花簇在枝头一团团开出来）；
 * ② 0.6–3.35s：花瓣一片片从花簇上脱落，摆着、转着
 * 往下飘，到底部附近慢慢淡掉（跟原来花瓣一个感觉，
 * 只是出发点换成了树）；
 * ③ 3.35–4.25s：整体炸开消散——树和所有花瓣一起向
 * 四周炸开、散开淡掉（带一圈冲击波环），然后撤窗。
 * 只在插上那一刻播（ACTION_POWER_CONNECTED 触发，
 * 播的时候有锁，充着电的电量广播不重播）。横屏不用
 * 另写代码：坐标全是归一化的，画的时候读当前宽高，
 * 树照样在右上角（下落短一点、炸开展得宽一点）。
 * 本 View 不可点、不抢焦点，窗口本身还挂 FLAG_NOT_
 * TOUCHABLE，盖在最上层也不影响点击。
 * 几何（分支/花簇/花瓣/炸开）全是纯静态方法，离线
 * 可单测（见 v1327 离线测试 C 段）。 */
public class ChargingAnimView extends View {

    /** 三段的时间点（毫秒）：树长完 / 炸开开始 / 撤窗。 */
    public static final long T_GROW_MS = 950L;
    public static final long T_BURST_MS = 3350L;
    public static final long T_END_MS = 4250L;

    /** 每轮花瓣数（预览值）。 */
    public static final int PETAL_COUNT = 38;

    /** 花瓣粉（预览值 #FDA4C0）。 */
    public static final int PETAL_COLOR = 0xFFFDA4C0;
    private static final int VEIN_COLOR = 0xFFE87FA5;
    private static final int TRUNK_COLOR = 0xFF43302A;
    private static final int BRANCH_COLOR = 0xFF523B30;
    private static final int BRANCH_OVERLAY_COLOR = 0xFF3D2A22;
    private static final int DASH_COLOR = 0xFF4A3228;

    /** 花簇粉色（预览值，六色轮着点）。 */
    public static final int[] BLOSSOM_COLORS = {
        0xFFFDA4C0, 0xFFFBC2D9, 0xFFF9A8D4,
        0xFFFCE0EC, 0xFFF78FB8, 0xFFFFF0F6
    };

    /** 树骨架：归一化坐标（x/W, y/H）——树干从右上角
     * 伸进来，树枝往左往下展开（预览值，一字未动）。 */
    static final float[][][] BRANCH_PTS = {
        {{1.08f, -0.03f}, {0.96f, 0.04f}, {0.86f, 0.105f},
                {0.77f, 0.155f}},
        {{0.86f, 0.105f}, {0.70f, 0.095f}, {0.54f, 0.115f},
                {0.39f, 0.155f}},
        {{0.80f, 0.13f}, {0.67f, 0.175f}, {0.55f, 0.225f},
                {0.45f, 0.285f}},
        {{0.77f, 0.155f}, {0.71f, 0.235f}, {0.67f, 0.315f}},
        {{0.92f, 0.07f}, {0.81f, 0.04f}, {0.67f, 0.03f},
                {0.54f, 0.045f}},
        {{0.96f, 0.04f}, {0.975f, 0.13f}, {0.95f, 0.225f}},
        {{0.70f, 0.095f}, {0.615f, 0.155f}, {0.53f, 0.175f}},
        {{0.67f, 0.175f}, {0.60f, 0.12f}, {0.50f, 0.095f}},
        {{0.71f, 0.235f}, {0.615f, 0.275f}, {0.545f, 0.335f}},
        {{0.54f, 0.115f}, {0.475f, 0.07f}, {0.41f, 0.055f}},
        {{0.81f, 0.04f}, {0.77f, 0.105f}, {0.75f, 0.17f}},
    };
    /** 每根枝的起笔粗细（dp，预览值）。 */
    static final float[] BRANCH_W0 = {
        17f, 8f, 7f, 6f, 6.5f, 7f, 4f, 3.6f, 3.6f, 3.2f, 3.4f
    };
    /** 每根枝的收笔粗细（dp，预览值）。 */
    static final float[] BRANCH_W1 = {
        7f, 2.6f, 2.4f, 2.2f, 2.2f, 2.6f, 1.8f, 1.6f, 1.6f,
        1.4f, 1.5f
    };
    /** 每根枝开始生长的延迟（秒，预览值）。 */
    static final float[] BRANCH_DELAY = {
        0.00f, 0.22f, 0.30f, 0.36f, 0.26f, 0.28f, 0.45f, 0.50f,
        0.52f, 0.55f, 0.48f
    };
    /** 每根枝长完的时长（秒，预览值）。 */
    static final float[] BRANCH_DUR = {
        0.55f, 0.55f, 0.55f, 0.5f, 0.5f, 0.5f, 0.45f, 0.4f,
        0.4f, 0.38f, 0.42f
    };

    /** 炸开心（归一化，预览值）。 */
    static final float BURST_CX_FRAC = 0.63f;
    static final float BURST_CY_FRAC = 0.30f;

    // ---------- 纯几何（静态，可离线单测） ----------

    public static float clamp(float v, float a, float b) {
        return v < a ? a : v > b ? b : v;
    }

    public static float easeOutCubic(float x) {
        return 1f - (float) Math.pow(1f - x, 3);
    }

    public static float easeOutBack(float x) {
        float c = 1.70158f;
        return 1f + (c + 1f) * (float) Math.pow(x - 1f, 3)
                + c * (float) Math.pow(x - 1f, 2);
    }

    /** 矮屏缩放（预览值：横屏按高缩放，下限 0.45）。 */
    public static float scaleForHeight(float hDp) {
        return clamp(hDp / 690f, 0.45f, 1f);
    }

    /** 炸开心（像素坐标）。 */
    public static float[] burstCenter(float w, float h) {
        return new float[]{BURST_CX_FRAC * w, BURST_CY_FRAC * h};
    }

    static float rand(Random rnd, float a, float b) {
        return a + rnd.nextFloat() * (b - a);
    }

    /** 一根枝的像素几何（预计算，供逐段画与取点用）。 */
    public static class BranchGeom {
        public float[] xs;
        public float[] ys;
        public float[] segLen;
        public float[] segStart;
        public float total;
    }

    public static BranchGeom branchGeom(float[][] pts,
            float w, float h) {
        BranchGeom g = new BranchGeom();
        int n = pts.length;
        g.xs = new float[n];
        g.ys = new float[n];
        for (int i = 0; i < n; i++) {
            g.xs[i] = pts[i][0] * w;
            g.ys[i] = pts[i][1] * h;
        }
        g.segLen = new float[n - 1];
        g.segStart = new float[n - 1];
        float total = 0f;
        for (int i = 1; i < n; i++) {
            float dx = g.xs[i] - g.xs[i - 1];
            float dy = g.ys[i] - g.ys[i - 1];
            float len = (float) Math.hypot(dx, dy);
            g.segLen[i - 1] = len;
            g.segStart[i - 1] = total;
            total += len;
        }
        g.total = total;
        return g;
    }

    /** 沿枝取点：返回 {x, y, 切线角}。 */
    public static float[] pointAt(BranchGeom g, float frac) {
        float d = clamp(frac, 0f, 1f) * g.total;
        for (int i = 0; i < g.segLen.length; i++) {
            if (d <= g.segStart[i] + g.segLen[i]
                    || i == g.segLen.length - 1) {
                float f = g.segLen[i] == 0f ? 0f
                        : clamp((d - g.segStart[i])
                                / g.segLen[i], 0f, 1f);
                float x = g.xs[i] + (g.xs[i + 1] - g.xs[i]) * f;
                float y = g.ys[i] + (g.ys[i + 1] - g.ys[i]) * f;
                float ang = (float) Math.atan2(
                        g.ys[i + 1] - g.ys[i],
                        g.xs[i + 1] - g.xs[i]);
                return new float[]{x, y, ang};
            }
        }
        int last = g.xs.length - 1;
        return new float[]{g.xs[last], g.ys[last], 0f};
    }

    /** 一团花簇：中心（像素）+ 圆点偏移/半径/颜色。 */
    public static class Cluster {
        public float x;
        public float y;
        public float r;
        public float delay;
        public float[] dx;
        public float[] dy;
        public float[] dr;
        public int[] col;
    }

    /** 一片花瓣：出发点（花簇上）+ 下落参数 + 炸开参数。 */
    public static class Petal {
        public float ox;
        public float oy;
        public float spawn;
        public float size;
        public float vy;
        public float vx;
        public float swayAmp;
        public float swayFreq;
        public float phase;
        public float rot0;
        public float rotV;
        public float alpha;
        /** 炸开那一刻的位置/速度（buildScene 里算好）。 */
        public float bx;
        public float by;
        public float brot;
        public float bvx;
        public float bvy;
        public float bspin;
        public boolean aliveAtBurst;
    }

    /** 花瓣在 t 秒时的位置：返回 {x, y, 旋转角, 透明度}。 */
    public static float[] petalPos(Petal p, float t, float h) {
        float age = t - p.spawn;
        if (age < 0f) {
            return new float[]{p.ox, p.oy, p.rot0, 0f};
        }
        float x = p.ox + p.vx * age
                + (float) Math.sin(age * p.swayFreq
                        * (float) Math.PI + p.phase) * p.swayAmp;
        float y = p.oy + p.vy * age;
        float fadeIn = clamp(age / 0.18f, 0f, 1f);
        float fadeBottom = clamp(
                (h * 0.97f - y) / (h * 0.16f), 0f, 1f);
        float rot = p.rot0 + p.rotV * age
                + (float) Math.sin(age * p.swayFreq
                        * (float) Math.PI + p.phase) * 0.45f;
        return new float[]{x, y, rot,
                p.alpha * fadeIn * fadeBottom};
    }

    /** 炸开碎片：花簇圆点（dot）或树枝短划（dash）。 */
    public static class Bit {
        public float x;
        public float y;
        public float r;
        public int color;
        public float vx;
        public float vy;
        public boolean dash;
        public float ang;
        public float len;
        public float spin;
    }

    /** 从 (x,y) 出发、背离炸开心飞的速度（预览值：速
     * 度随离心距离加大，带一点切向抖动）。 */
    public static float[] radialVel(float x, float y,
            float cx, float cy, float w, Random rnd,
            float lo, float hi) {
        float dx = x - cx;
        float dy = y - cy;
        float d = (float) Math.hypot(dx, dy);
        if (d < 1f) {
            d = 1f;
        }
        float sp = rand(rnd, lo, hi)
                * (0.55f + Math.min(1f, d / (w * 0.7f)) * 0.75f);
        float tang = rand(rnd, -0.35f, 0.35f);
        float ux = dx / d;
        float uy = dy / d;
        return new float[]{
            (ux - uy * tang) * sp, (uy + ux * tang) * sp};
    }

    /** 一轮动画的完整场景（树+花簇+花瓣+炸开碎片）。 */
    public static class Scene {
        public float w;
        public float h;
        public float density;
        public float sc;
        public BranchGeom[] geoms;
        public Cluster[] clusters;
        public Petal[] petals;
        public Bit[] bits;
    }

    static Cluster makeCluster(float x, float y, float r,
            float delay, float dpScale, Random rnd) {
        Cluster cl = new Cluster();
        cl.x = x;
        cl.y = y;
        cl.r = r;
        cl.delay = delay;
        int n = Math.round(r / dpScale * 0.52f);
        if (n < 1) {
            n = 1;
        }
        cl.dx = new float[n];
        cl.dy = new float[n];
        cl.dr = new float[n];
        cl.col = new int[n];
        for (int i = 0; i < n; i++) {
            float a = rand(rnd, 0f, (float) Math.PI * 2f);
            float d = (float) Math.sqrt(rnd.nextFloat()) * r;
            cl.dx[i] = (float) Math.cos(a) * d;
            cl.dy[i] = (float) Math.sin(a) * d * 0.82f;
            cl.dr[i] = rand(rnd, 2.4f, 5.0f) * dpScale;
            cl.col[i] = BLOSSOM_COLORS[
                    rnd.nextInt(BLOSSOM_COLORS.length)];
        }
        return cl;
    }

    /** 按当前宽高/密度建一轮场景（预览值，一字未动；
     * w/h 是像素，密度是 getDisplayMetrics().density）。 */
    public static Scene buildScene(float w, float h,
            float density, Random rnd) {
        Scene s = new Scene();
        s.w = w;
        s.h = h;
        s.density = density;
        float hDp = h / density;
        s.sc = scaleForHeight(hDp);
        float fallScale = Math.max(0.45f, hDp / 690f);
        float dp = density * s.sc;
        s.geoms = new BranchGeom[BRANCH_PTS.length];
        for (int i = 0; i < BRANCH_PTS.length; i++) {
            s.geoms[i] = branchGeom(BRANCH_PTS[i], w, h);
        }
        List<Cluster> cls = new ArrayList<Cluster>();
        for (int bi = 0; bi < BRANCH_PTS.length; bi++) {
            BranchGeom g = s.geoms[bi];
            int n = bi == 0 ? 3 : 5;
            for (int i = 0; i < n; i++) {
                float frac = 0.3f + 0.7f
                        * (i / (float) Math.max(1, n - 1))
                        + rand(rnd, -0.05f, 0.05f);
                frac = clamp(frac, 0.12f, 1f);
                float[] p = pointAt(g, frac);
                boolean big = frac > 0.85f;
                float r = (big ? rand(rnd, 15f, 21f)
                        : rand(rnd, 9f, 15f)) * dp;
                cls.add(makeCluster(
                        p[0] + rand(rnd, -13f, 13f) * dp,
                        p[1] + rand(rnd, -11f, 11f) * dp,
                        r,
                        BRANCH_DELAY[bi]
                                + BRANCH_DUR[bi] * frac
                                + rand(rnd, -0.04f, 0.08f),
                        dp, rnd));
            }
        }
        // 树冠角落再补几团（预览值）。
        for (int k = 0; k < 4; k++) {
            cls.add(makeCluster(
                    w * rand(rnd, 0.80f, 0.99f),
                    h * rand(rnd, 0.015f, 0.14f),
                    rand(rnd, 11f, 17f) * dp,
                    rand(rnd, 0.25f, 0.7f), dp, rnd));
        }
        s.clusters = cls.toArray(new Cluster[cls.size()]);

        s.petals = new Petal[PETAL_COUNT];
        for (int j = 0; j < PETAL_COUNT; j++) {
            Cluster c = s.clusters[
                    rnd.nextInt(s.clusters.length)];
            Petal p = new Petal();
            p.ox = c.x + rand(rnd, -c.r, c.r) * 0.7f;
            p.oy = c.y + rand(rnd, -c.r, c.r) * 0.7f;
            p.spawn = 0.6f + (j / (float) PETAL_COUNT) * 1.9f
                    + rand(rnd, 0f, 0.25f);
            p.size = rand(rnd, 9.5f, 17f) * dp;
            p.vy = rand(rnd, 88f, 148f) * fallScale * density;
            p.vx = rand(rnd, -20f, 4f) * density;
            p.swayAmp = rand(rnd, 13f, 30f) * density;
            p.swayFreq = rand(rnd, 1.1f, 2.0f);
            p.phase = rand(rnd, 0f, (float) Math.PI * 2f);
            p.rot0 = rand(rnd, 0f, (float) Math.PI * 2f);
            p.rotV = rand(rnd, -1.6f, 1.6f);
            p.alpha = rand(rnd, 0.75f, 1f);
            s.petals[j] = p;
        }

        // 炸开碎片：每个花簇圆点 + 沿枝的短划。
        List<Bit> bits = new ArrayList<Bit>();
        float[] c = burstCenter(w, h);
        for (int i = 0; i < s.clusters.length; i++) {
            Cluster cl = s.clusters[i];
            for (int d = 0; d < cl.dx.length; d++) {
                float[] v = radialVel(cl.x + cl.dx[d],
                        cl.y + cl.dy[d], c[0], c[1], w, rnd,
                        130f * density, 330f * density);
                Bit bit = new Bit();
                bit.x = cl.x + cl.dx[d];
                bit.y = cl.y + cl.dy[d];
                bit.r = cl.dr[d];
                bit.color = cl.col[d];
                bit.vx = v[0];
                bit.vy = v[1];
                bit.dash = false;
                bits.add(bit);
            }
        }
        for (int bi = 0; bi < BRANCH_PTS.length; bi++) {
            BranchGeom g = s.geoms[bi];
            int steps = Math.max(3,
                    (int) (g.total / (11f * density)));
            for (int k = 0; k <= steps; k++) {
                float frac = k / (float) steps;
                float[] p = pointAt(g, frac);
                float wdt = (BRANCH_W0[bi]
                        + (BRANCH_W1[bi] - BRANCH_W0[bi])
                                * frac) * dp;
                float[] v = radialVel(p[0], p[1], c[0], c[1],
                        w, rnd, 90f * density, 240f * density);
                Bit bit = new Bit();
                bit.x = p[0];
                bit.y = p[1];
                bit.r = Math.max(1.6f * density, wdt * 0.42f);
                bit.color = DASH_COLOR;
                bit.vx = v[0];
                bit.vy = v[1];
                bit.dash = true;
                bit.ang = p[2];
                bit.len = rand(rnd, 8f, 15f) * density;
                bit.spin = rand(rnd, -3.2f, 3.2f);
                bits.add(bit);
            }
        }
        s.bits = bits.toArray(new Bit[bits.size()]);

        // 花瓣在炸开那一刻的位置/速度（预览值）。
        float tb = T_BURST_MS / 1000f;
        for (int j = 0; j < s.petals.length; j++) {
            Petal p = s.petals[j];
            float[] pos = petalPos(p, tb, h);
            p.bx = pos[0];
            p.by = pos[1];
            p.brot = pos[2];
            float[] v = radialVel(pos[0], pos[1], c[0], c[1],
                    w, rnd, 150f * density, 340f * density);
            p.bvx = v[0];
            p.bvy = v[1];
            p.bspin = p.rotV + rand(rnd, -2.4f, 2.4f);
            p.aliveAtBurst = pos[3] > 0.03f && pos[1] < h * 0.99f;
        }
        return s;
    }

    // ---------- 实例：画 ----------

    private final Paint petalPaint = new Paint(
            Paint.ANTI_ALIAS_FLAG);
    private final Paint veinPaint = new Paint(
            Paint.ANTI_ALIAS_FLAG);
    private final Paint branchPaint = new Paint(
            Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(
            Paint.ANTI_ALIAS_FLAG);
    private final Path petalPath = new Path();
    private final Path veinPath = new Path();
    private final Random random = new Random();

    private Scene scene;
    private ValueAnimator animator;
    private boolean playing;
    private float progress;

    /** 动画跑完后的回调（BubbleWindow 用来撤窗）。 */
    private Runnable onDone;

    public ChargingAnimView(Context context) {
        super(context);
        setClickable(false);
        setFocusable(false);
        petalPaint.setStyle(Paint.Style.FILL);
        veinPaint.setStyle(Paint.Style.STROKE);
        veinPaint.setColor(VEIN_COLOR);
        branchPaint.setStyle(Paint.Style.STROKE);
        branchPaint.setStrokeCap(Paint.Cap.ROUND);
        branchPaint.setStrokeJoin(Paint.Join.ROUND);
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setColor(PETAL_COLOR);
        // 花瓣形：水滴状（预览值），画在以原点为中心、
        // 边长为 size 的框里，绘制时再平移旋转。
        petalPath.reset();
        petalPath.moveTo(0, -0.62f);
        petalPath.cubicTo(0.55f, -0.34f, 0.5f, 0.34f,
                0, 0.62f);
        petalPath.cubicTo(-0.5f, 0.34f, -0.55f, -0.34f,
                0, -0.62f);
        petalPath.close();
        // 花瓣中脉（预览值）：从顶到底的一道弧。
        veinPath.reset();
        veinPath.moveTo(0, -0.5f);
        veinPath.quadTo(0.08f, 0f, 0, 0.5f);
    }

    public void setOnDone(Runnable r) {
        onDone = r;
    }

    public void start() {
        if (animator != null) {
            animator.cancel();
        }
        if (getWidth() > 0 && getHeight() > 0) {
            scene = buildScene(getWidth(), getHeight(),
                    getResources().getDisplayMetrics().density,
                    random);
        } else {
            scene = null;
        }
        playing = true;
        progress = 0f;
        ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(T_END_MS);
        animator = anim;
        anim.addUpdateListener(
                new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                progress = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        anim.addListener(
                new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(
                    android.animation.Animator animation) {
                playing = false;
                if (onDone != null) {
                    onDone.run();
                }
            }
        });
        anim.start();
    }

    @Override
    protected void onSizeChanged(int w, int h,
            int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        // 没播的时候尺寸变了，下轮重建场景；播着的
        // 不动（预览同口径）。
        if (!playing) {
            scene = null;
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
        if (scene == null || scene.w != w || scene.h != h) {
            scene = buildScene(w, h,
                    getResources().getDisplayMetrics().density,
                    random);
        }
        float t = progress * (T_END_MS / 1000f);
        if (t >= T_END_MS / 1000f) {
            return;
        }
        if (t < T_BURST_MS / 1000f) {
            drawTree(canvas, scene, t);
            for (int i = 0; i < scene.petals.length; i++) {
                float[] pos = petalPos(scene.petals[i], t, h);
                drawPetal(canvas, pos[0], pos[1],
                        scene.petals[i].size, pos[2], pos[3],
                        scene.density);
            }
        } else {
            drawBurst(canvas, scene, t);
        }
    }

    private void drawTree(Canvas canvas, Scene s, float t) {
        float dp = s.density * s.sc;
        branchPaint.setStrokeCap(Paint.Cap.ROUND);
        branchPaint.setStrokeJoin(Paint.Join.ROUND);
        for (int bi = 0; bi < BRANCH_PTS.length; bi++) {
            BranchGeom g = s.geoms[bi];
            float prog = easeOutCubic(clamp(
                    (t - BRANCH_DELAY[bi]) / BRANCH_DUR[bi],
                    0f, 1f));
            if (prog <= 0f) {
                continue;
            }
            int steps = 26;
            for (int i = 1; i <= steps; i++) {
                float f1 = (i - 1) / (float) steps * prog;
                float f2 = i / (float) steps * prog;
                float[] p1 = pointAt(g, f1);
                float[] p2 = pointAt(g, f2);
                branchPaint.setColor(
                        bi == 0 ? TRUNK_COLOR : BRANCH_COLOR);
                branchPaint.setStrokeWidth(Math.max(1.2f * dp,
                        (BRANCH_W0[bi] + (BRANCH_W1[bi]
                                - BRANCH_W0[bi]) * f2) * dp));
                canvas.drawLine(p1[0], p1[1], p2[0], p2[1],
                        branchPaint);
            }
        }
        for (int i = 0; i < s.clusters.length; i++) {
            Cluster cl = s.clusters[i];
            float cs = clamp((t - cl.delay) / 0.34f, 0f, 1f);
            if (cs <= 0f) {
                continue;
            }
            float scale = Math.max(0f, easeOutBack(cs));
            canvas.save();
            canvas.translate(cl.x, cl.y);
            canvas.scale(scale, scale);
            for (int d = 0; d < cl.dx.length; d++) {
                petalPaint.setColor(cl.col[d]);
                petalPaint.setAlpha(
                        (int) (255 * clamp(cs * 1.6f, 0f, 1f)));
                canvas.drawCircle(cl.dx[d], cl.dy[d], cl.dr[d],
                        petalPaint);
            }
            canvas.restore();
        }
        // 枝线淡淡盖回一层，树形才看得清（预览值）。
        for (int bi = 0; bi < BRANCH_PTS.length; bi++) {
            BranchGeom g = s.geoms[bi];
            float prog = easeOutCubic(clamp(
                    (t - BRANCH_DELAY[bi]) / BRANCH_DUR[bi],
                    0f, 1f));
            if (prog <= 0f) {
                continue;
            }
            int steps = 26;
            for (int i = 1; i <= steps; i++) {
                float f1 = (i - 1) / (float) steps * prog;
                float f2 = i / (float) steps * prog;
                float[] p1 = pointAt(g, f1);
                float[] p2 = pointAt(g, f2);
                branchPaint.setColor(BRANCH_OVERLAY_COLOR);
                branchPaint.setAlpha(128);
                branchPaint.setStrokeWidth(Math.max(1f * dp,
                        (BRANCH_W0[bi] + (BRANCH_W1[bi]
                                - BRANCH_W0[bi]) * f2)
                                * 0.42f * dp));
                canvas.drawLine(p1[0], p1[1], p2[0], p2[1],
                        branchPaint);
            }
        }
        branchPaint.setAlpha(255);
    }

    private void drawPetal(Canvas canvas, float x, float y,
            float size, float rot, float alpha, float density) {
        if (alpha <= 0.01f) {
            return;
        }
        canvas.save();
        canvas.translate(x, y);
        canvas.rotate((float) Math.toDegrees(rot));
        canvas.scale(size, size);
        petalPaint.setColor(PETAL_COLOR);
        petalPaint.setAlpha((int) (255 * clamp(alpha, 0f, 1f)));
        canvas.drawPath(petalPath, petalPaint);
        veinPaint.setAlpha((int) (255 * clamp(alpha, 0f, 1f)
                * 0.35f));
        veinPaint.setStrokeWidth(density / size);
        canvas.drawPath(veinPath, veinPaint);
        canvas.restore();
    }

    private void drawBurst(Canvas canvas, Scene s, float t) {
        float bt = t - T_BURST_MS / 1000f;
        float dur = (T_END_MS - T_BURST_MS) / 1000f;
        float f = clamp(bt / dur, 0f, 1f);
        float travel = bt * (1f - 0.38f * f);
        float fade = 1f - easeOutCubic(f);
        float[] c = burstCenter(s.w, s.h);

        // 冲击波环，让炸开一眼能认出来（预览值）。
        ringPaint.setAlpha((int) (255 * 0.30f * (1f - f)));
        ringPaint.setStrokeWidth(2.5f * s.density);
        canvas.drawCircle(c[0], c[1],
                24f * s.density
                        + easeOutCubic(f) * s.w * 0.85f,
                ringPaint);

        for (int i = 0; i < s.bits.length; i++) {
            Bit bit = s.bits[i];
            float x = bit.x + bit.vx * travel;
            float y = bit.y + bit.vy * travel
                    + 26f * s.density * bt * bt;
            if (bit.dash) {
                branchPaint.setColor(bit.color);
                branchPaint.setAlpha(
                        (int) (255 * clamp(fade, 0f, 1f)));
                branchPaint.setStrokeWidth(
                        bit.r * 2f * (1f - 0.4f * f));
                float half = bit.len / 2f;
                float dx = (float) Math.cos(bit.ang
                        + bit.spin * bt) * half;
                float dy = (float) Math.sin(bit.ang
                        + bit.spin * bt) * half;
                canvas.drawLine(x - dx, y - dy, x + dx, y + dy,
                        branchPaint);
            } else {
                petalPaint.setColor(bit.color);
                petalPaint.setAlpha(
                        (int) (255 * clamp(fade, 0f, 1f)));
                canvas.drawCircle(x, y,
                        Math.max(0.6f * s.density,
                                bit.r * (1f - 0.45f * f)),
                        petalPaint);
            }
        }
        for (int i = 0; i < s.petals.length; i++) {
            Petal p = s.petals[i];
            if (!p.aliveAtBurst) {
                continue;
            }
            float x = p.bx + p.bvx * travel;
            float y = p.by + p.bvy * travel
                    + 26f * s.density * bt * bt;
            drawPetal(canvas, x, y, p.size * (1f - 0.25f * f),
                    p.brot + p.bspin * bt, p.alpha * fade,
                    s.density);
        }
        branchPaint.setAlpha(255);
        petalPaint.setAlpha(255);
    }

    private static int argb(int a, int r, int g, int b) {
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
