package com.chenan.flymebobo;

import android.animation.Animator;
import android.animation.AnimatorSet;
import android.animation.Keyframe;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * flymebobo v529/v531 — the fullscreen "it really turned on"
 * receipt animation, one builder for every trigger:
 *  - APP settings page (MainActivity decorView): the in-app
 *    silence button, and (v531) flipping the 场景模式 switch
 *    on — wei picked the fullscreen "B" design for the switch;
 *  - SystemUI (BubbleWindow fullscreen overlay window): the
 *    silence pulled up by the DND linkage (v529), and (v531)
 *    entering a game/video scene — wei: the scene entry plays
 *    the SAME fullscreen animation as the switch, so both
 *    scene triggers look identical.
 * v531 design (wei approved previews/anim-v2-preview.html):
 * the veil is a VERTICAL GRADIENT — transparent at the top,
 * darkest (~92% deep indigo) in the middle, transparent at
 * the bottom, no hard edges; the centre is a circular
 * ILLUSTRATION (assets, round frame + thin white ring + a
 * white halo ring) rebounding in, then title + subtitle.
 * Whole timeline ~2.8 s.
 * v533 (wei): the animation is NOT tappable and must play
 * to completion — there is no dismiss path at all. The
 * veil never consumes touches (the SystemUI window is
 * FLAG_NOT_TOUCHABLE, the in-app veil is not clickable),
 * so the user keeps operating whatever is underneath while
 * it plays. The caller attaches Handle.veil wherever it
 * lives and calls Handle.play(); the detach Runnable
 * (run exactly once, on animation end) is the caller's
 * removal hook (decorView.removeView /
 * WindowManager.removeView).
 */
public final class SilenceAnim {

    public static final String TAG = "silence_anim";

    /** What to show in the middle + which title to print. */
    public static final class Style {
        public final String asset;
        public final String title;
        /** v1059: 点缀色（ARGB）；0 = 无点缀（旧款：白色
         * 光晕、无标题下划线，视觉与从前一字不变）。游戏
         * 款薄荷青 #3EE6C4、影视款琥珀金 #FFB454——用于
         * 光晕环与标题下划线（预览 scene-anim-split 定稿）。 */
        public final int accent;

        private Style(String asset, String title) {
            this(asset, title, 0);
        }

        private Style(String asset, String title, int accent) {
            this.asset = asset;
            this.title = title;
            this.accent = accent;
        }
    }

    // v1059: 临时静默改名「免打扰模式」（wei 定）——只改
    // 用户可见文案，内部类名/prefs 键一律不动。
    public static final Style SILENCE =
            new Style("anim_silence.webp", "免打扰模式已开启");
    public static final Style SCENE =
            new Style("anim_scene.webp", "场景模式已开启");

    /** v532: scene EXIT receipt — same illustration as the
     * entry, only the title differs (wei: exit gets the same
     * fullscreen treatment, copy swapped). */
    public static final Style SCENE_EXIT =
            new Style("anim_scene.webp", "场景模式已退出");

    /** v1059: 场景进/出动画按实际触发的模式分支（wei
     * 逐字：「现在的场景模式动画改名游戏模式」+ 分开设
     * 计预览定稿）——游戏场景写「游戏模式」、影视场景
     * 写「影视模式」，不再笼统写「场景模式」；且两款
     * 各用专属插图（手柄+准星+像素方块 / 宽银幕+播放
     * 键+胶片齿孔+观众席剪影，出场款带完成勾）与点缀
     * 色（游戏薄荷青 #3EE6C4 / 影视琥珀金 #FFB454，
     * 落在光晕环与标题下划线）。SCENE / SCENE_EXIT 两
     * 款通用文案保留给无具体场景上下文的旧调用点兜底，
     * 骨架（渐变罩/圆图白环光晕/2.8s/不挡操作/冷却）
     * 一律不变。 */
    public static final Style SCENE_GAME =
            new Style("anim_scene_game.webp", "游戏模式已开启",
                    Color.rgb(62, 230, 196));
    public static final Style SCENE_VIDEO =
            new Style("anim_scene_video.webp", "影视模式已开启",
                    Color.rgb(255, 180, 84));
    public static final Style SCENE_GAME_EXIT =
            new Style("anim_scene_game_exit.webp",
                    "游戏模式已退出", Color.rgb(62, 230, 196));
    public static final Style SCENE_VIDEO_EXIT =
            new Style("anim_scene_video_exit.webp",
                    "影视模式已退出", Color.rgb(255, 180, 84));

    /** v533: silence EXIT receipt — the moon illustration
     * again, exit copy (wei: silence gets the same exit
     * treatment the scene exit got in v532). */
    public static final Style SILENCE_EXIT =
            new Style("anim_silence.webp", "免打扰模式已结束");

    /** v1060: 中间圆盘的静止尺寸（dp）与光晕扩散的峰值
     * 倍率。承载区（discWrap）的边长由这两者算出
     * （静止尺寸 × 峰值倍率），不再只按静止尺寸给——
     * v1059 及之前 discWrap 只有 150dp，光晕在可见度
     * 最高时直径已约 187dp、峰值 285dp，每一级父容
     * 器又都默认 clipChildren=true，圆环被 150dp 的
     * 方框截断（wei 真机：「动画中间窗口设置太小了，
     * 动画会被截取」）。倍率常量同时供关键帧与承载
     * 区尺寸计算引用，两边永远同值、不会漂移。 */
    private static final int DISC_BASE_DP = 150;
    private static final float HALO_PEAK_SCALE = 1.9f;

    private SilenceAnim() {
    }

    public static final class Handle {
        public final View veil;
        private final AnimatorSet set;

        private Handle(View veil, AnimatorSet set) {
            this.veil = veil;
            this.set = set;
        }

        public void play() {
            set.start();
        }
    }

    private static int dp(Context ctx, int v) {
        return Math.round(v * ctx.getResources()
                .getDisplayMetrics().density);
    }

    /** Subtitle for a timed silence: the real end time. */
    public static String subtitleTimed(long untilMs) {
        String endAt = new SimpleDateFormat("HH:mm",
                Locale.CHINA).format(new Date(untilMs));
        return "到 " + endAt
                + " 自动恢复 · 期间消息先排队，结束时补弹";
    }

    /** Subtitle for a DND-linkage silence: it has no fixed end
     * — it lasts while the system DND lasts. */
    public static String subtitleDnd() {
        return "勿扰关闭后自动恢复 · 期间消息先排队，结束时补弹";
    }

    /** Subtitle for the scene-mode animation (both triggers). */
    public static String subtitleScene() {
        return "游戏、视频中 · 通知先排队，退出后补弹";
    }

    /** v1059: 游戏场景进场动画的副文案（与 SCENE_GAME
     * 标题同分支）。 */
    public static String subtitleSceneGame() {
        return "游戏中 · 通知先排队，退出后补弹";
    }

    /** v1059: 影视场景进场动画的副文案（与 SCENE_VIDEO
     * 标题同分支；预览定稿作「观影中」）。 */
    public static String subtitleSceneVideo() {
        return "观影中 · 通知先排队，退出后补弹";
    }

    /** v532: scene-exit subtitle when the exit flush actually
     * re-delivered queued notifications — the real count.
     * v1194: 场景扣留改走收纳栈后出场不再逐条补弹——
     * 文案换代为「已收进面板」，n 是本场扣留计数，与
     * 出场汇总药丸同数。免打扰侧的同名文案（subtitle-
     * SilenceExitFlushed）仍是真补弹，不动。 */
    public static String subtitleSceneExitFlushed(int n) {
        return n + " 条消息已收进面板";
    }

    /** v532: scene-exit subtitle when nothing was queued. */
    public static String subtitleSceneExitEmpty() {
        return "通知恢复正常";
    }

    /** v533: silence-exit subtitle when the end flush
     * actually re-delivered queued notifications — the
     * real count, same wording as the scene exit. */
    public static String subtitleSilenceExitFlushed(int n) {
        return n + " 条消息已补弹";
    }

    /** v533: silence-exit subtitle when nothing was queued. */
    public static String subtitleSilenceExitEmpty() {
        return "通知恢复正常";
    }

    // ---- 插画加载（圆形裁切，进程内缓存） ----

    private static final Map<String, Bitmap> ART_CACHE =
            new HashMap<>();

    /** Load an assets/ illustration as a circle-cropped
     * bitmap. In the APP process the assets are our own; in
     * SystemUI the module's classes run under SystemUI's
     * context, so fall back to createPackageContext (the
     * GamePackages / TempSilence pattern). Null on failure —
     * the caller draws a plain disc instead. */
    private static Bitmap loadArt(Context ctx, String asset) {
        synchronized (ART_CACHE) {
            Bitmap hit = ART_CACHE.get(asset);
            if (hit != null) {
                return hit;
            }
        }
        Bitmap raw = null;
        try {
            InputStream in = ctx.getAssets().open(asset);
            raw = BitmapFactory.decodeStream(in);
            in.close();
        } catch (Throwable ignored) {
        }
        if (raw == null) {
            try {
                Context appCtx = ctx.createPackageContext(
                        "com.chenan.flymebobo",
                        Context.CONTEXT_IGNORE_SECURITY);
                InputStream in = appCtx.getAssets().open(asset);
                raw = BitmapFactory.decodeStream(in);
                in.close();
            } catch (Throwable ignored) {
            }
        }
        if (raw == null) {
            return null;
        }
        Bitmap circ = circleCrop(raw);
        synchronized (ART_CACHE) {
            ART_CACHE.put(asset, circ);
        }
        return circ;
    }

    private static Bitmap circleCrop(Bitmap src) {
        int size = Math.min(src.getWidth(), src.getHeight());
        int x = (src.getWidth() - size) / 2;
        int y = (src.getHeight() - size) / 2;
        Bitmap squared = Bitmap.createBitmap(src, x, y, size, size);
        Bitmap out = Bitmap.createBitmap(size, size,
                Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new BitmapShader(squared,
                Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint);
        return out;
    }

    /** The v2 veil: vertical gradient, transparent at both
     * ends, ~92% deep indigo (13,15,32) in the middle — the
     * stops are wei's approved preview values. The window /
     * decor behind it must be truly full-height (v531
     * edge-to-edge fix) or the gradient never reaches the
     * screen edges. */
    private static final class VeilDrawable extends Drawable {
        private final Paint paint = new Paint();

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            LinearGradient g = new LinearGradient(
                    0, b.top, 0, b.bottom,
                    new int[]{
                            Color.argb(0, 13, 15, 32),
                            Color.argb(140, 13, 15, 32),
                            Color.argb(235, 13, 15, 32),
                            Color.argb(140, 13, 15, 32),
                            Color.argb(0, 13, 15, 32)},
                    new float[]{0f, 0.22f, 0.5f, 0.78f, 1f},
                    Shader.TileMode.CLAMP);
            paint.setShader(g);
            canvas.drawRect(b, paint);
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(
                android.graphics.ColorFilter filter) {
        }

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }

    public static Handle create(Context ctx, String subtitle,
            Runnable detach) {
        return create(ctx, SILENCE, subtitle, detach);
    }

    public static Handle create(Context ctx, Style style,
            String subtitle, final Runnable detach) {
        final boolean[] detached = new boolean[]{false};
        final Runnable fireDetach = new Runnable() {
            @Override
            public void run() {
                if (detached[0]) {
                    return;
                }
                detached[0] = true;
                if (detach != null) {
                    detach.run();
                }
            }
        };

        final FrameLayout veil = new FrameLayout(ctx);
        veil.setTag(TAG);
        veil.setBackground(new VeilDrawable());
        veil.setAlpha(0f);
        // v533: never consume touches — the animation must
        // play to completion and the user keeps operating
        // whatever is underneath (the SystemUI window also
        // carries FLAG_NOT_TOUCHABLE).
        veil.setClickable(false);
        veil.setFocusable(false);
        // v1060: 承载链不裁剪——光晕/圆图在动画峰值要
        // 画出静止框外，由 discWrap 的峰值尺寸兜住，
        // center 与 veil 这两级只放行、不许再截。
        veil.setClipChildren(false);
        veil.setClipToPadding(false);

        LinearLayout center = new LinearLayout(ctx);
        center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER_HORIZONTAL);
        center.setClipChildren(false);
        center.setClipToPadding(false);
        FrameLayout.LayoutParams clp = new FrameLayout
                .LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.gravity = Gravity.CENTER;
        center.setLayoutParams(clp);

        // 光晕（白环）+ 插画圆图（细白边）
        // v1060: 承载区按动画峰值占位给足——边长 =
        // 静止尺寸 × 光晕峰值倍率（150dp × 1.9 =
        // 285dp，随密度换算、构造时算出，不写死像素）。
        // 多出的一圈用等量负 margin 抵回，圆盘在纵向
        // 布局里仍只占静止尺寸的位，标题/副标题位置
        // 与从前一字不变（放大的只是容纳范围，不是图
        // 本身，图与光晕仍居中于承载区正中）。
        FrameLayout discWrap = new FrameLayout(ctx);
        final int discBasePx = dp(ctx, DISC_BASE_DP);
        final int discBoxPx = Math.round(
                discBasePx * HALO_PEAK_SCALE);
        LinearLayout.LayoutParams dwLp = new LinearLayout
                .LayoutParams(discBoxPx, discBoxPx);
        dwLp.gravity = Gravity.CENTER_HORIZONTAL;
        int discExtra = discBoxPx - discBasePx;
        dwLp.topMargin = -(discExtra / 2);
        dwLp.bottomMargin = -(discExtra - discExtra / 2);
        discWrap.setLayoutParams(dwLp);
        discWrap.setClipChildren(false);
        discWrap.setClipToPadding(false);
        final View halo = new View(ctx);
        GradientDrawable haloBg = new GradientDrawable();
        haloBg.setShape(GradientDrawable.OVAL);
        // v1059: 光晕环按点缀色走（游戏薄荷青/影视琥珀
        // 金）；无点缀的旧款仍是白环，视觉不变。
        haloBg.setStroke(dp(ctx, 2), style.accent != 0
                ? style.accent : Color.WHITE);
        haloBg.setColor(Color.TRANSPARENT);
        halo.setBackground(haloBg);
        // v1060: 承载区放大后必须显式居中（此前盒子与
        // 光晕同为 150dp、贴满即居中，无需 gravity；
        // 盒子变大后不写 gravity 会贴左上、扩散中心
        // 跟着偏掉）。尺寸仍是静止尺寸，不放大图本身。
        FrameLayout.LayoutParams haloLp = new FrameLayout
                .LayoutParams(discBasePx, discBasePx);
        haloLp.gravity = Gravity.CENTER;
        halo.setLayoutParams(haloLp);
        discWrap.addView(halo);

        final FrameLayout artWrap = new FrameLayout(ctx);
        FrameLayout.LayoutParams awLp = new FrameLayout
                .LayoutParams(dp(ctx, 148), dp(ctx, 148));
        awLp.gravity = Gravity.CENTER;
        artWrap.setLayoutParams(awLp);
        View ring = new View(ctx);
        GradientDrawable ringBg = new GradientDrawable();
        ringBg.setShape(GradientDrawable.OVAL);
        ringBg.setStroke(dp(ctx, 3), Color.argb(56, 255, 255, 255));
        ringBg.setColor(Color.TRANSPARENT);
        ring.setBackground(ringBg);
        ring.setLayoutParams(new FrameLayout.LayoutParams(
                dp(ctx, 148), dp(ctx, 148)));
        artWrap.addView(ring);
        ImageView art = new ImageView(ctx);
        Bitmap artBmp = loadArt(ctx, style.asset);
        if (artBmp != null) {
            art.setImageBitmap(artBmp);
        } else {
            // 素材没读到时的兜底：一块深靛圆盘，不开天窗。
            GradientDrawable fb = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    new int[]{Color.rgb(56, 58, 96),
                            Color.rgb(24, 26, 48)});
            fb.setShape(GradientDrawable.OVAL);
            art.setBackground(fb);
        }
        art.setLayoutParams(new FrameLayout.LayoutParams(
                dp(ctx, 148), dp(ctx, 148)));
        artWrap.addView(art);
        discWrap.addView(artWrap);
        center.addView(discWrap);

        final TextView big = new TextView(ctx);
        big.setText(style.title);
        big.setTextSize(21);
        big.setTextColor(Color.WHITE);
        big.setTypeface(big.getTypeface(),
                android.graphics.Typeface.BOLD);
        big.setShadowLayer(dp(ctx, 6), 0, dp(ctx, 2),
                Color.argb(115, 0, 0, 0));
        try {
            big.setLetterSpacing(0.08f);
        } catch (Throwable ignored) {
        }
        LinearLayout.LayoutParams bigLp = new LinearLayout
                .LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        bigLp.topMargin = dp(ctx, 26);
        bigLp.gravity = Gravity.CENTER_HORIZONTAL;
        big.setLayoutParams(bigLp);
        center.addView(big);

        // v1059: 标题下划线（预览定稿：42dp × 3dp 点缀色
        // 小横条）——只有点缀款（游戏/影视）有，旧款不加、
        // 版式一字不变。
        final View underline;
        if (style.accent != 0) {
            underline = new View(ctx);
            GradientDrawable uBg = new GradientDrawable();
            uBg.setColor(style.accent);
            uBg.setCornerRadius(dp(ctx, 99));
            underline.setBackground(uBg);
            LinearLayout.LayoutParams uLp = new LinearLayout
                    .LayoutParams(dp(ctx, 42), dp(ctx, 3));
            uLp.topMargin = dp(ctx, 9);
            uLp.gravity = Gravity.CENTER_HORIZONTAL;
            underline.setLayoutParams(uLp);
            center.addView(underline);
        } else {
            underline = null;
        }

        final TextView small = new TextView(ctx);
        small.setText(subtitle);
        small.setTextSize(13);
        small.setTextColor(Color.argb(217, 255, 255, 255));
        small.setShadowLayer(dp(ctx, 4), 0, dp(ctx, 1),
                Color.argb(115, 0, 0, 0));
        LinearLayout.LayoutParams smLp = new LinearLayout
                .LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        smLp.topMargin = dp(ctx, 9);
        smLp.gravity = Gravity.CENTER_HORIZONTAL;
        small.setLayoutParams(smLp);
        center.addView(small);

        veil.addView(center);

        // ---- 时间线（毫秒，对齐 v2 预览 2.8s） ----
        AnimatorSet set = new AnimatorSet();
        // 幕布（整层 alpha）：280ms 淡入，2.35s 起 448ms 淡出。
        ObjectAnimator veilIn = ObjectAnimator.ofFloat(
                veil, "alpha", 0f, 1f);
        veilIn.setDuration(280);
        ObjectAnimator veilOut = ObjectAnimator.ofFloat(
                veil, "alpha", 1f, 0f);
        veilOut.setStartDelay(2352);
        veilOut.setDuration(448);
        // 插画：回弹放大（0.4→1.05→1.0）+ 淡入 + 上浮，
        // 84% 后随幕布一起收（自身再叠一层淡出，对齐预览）。
        PropertyValuesHolder aScaleX = PropertyValuesHolder
                .ofKeyframe("scaleX",
                        Keyframe.ofFloat(0f, 0.4f),
                        Keyframe.ofFloat(0.16f, 1.05f),
                        Keyframe.ofFloat(0.22f, 1.0f),
                        Keyframe.ofFloat(0.84f, 1.0f),
                        Keyframe.ofFloat(1f, 0.97f));
        PropertyValuesHolder aScaleY = PropertyValuesHolder
                .ofKeyframe("scaleY",
                        Keyframe.ofFloat(0f, 0.4f),
                        Keyframe.ofFloat(0.16f, 1.05f),
                        Keyframe.ofFloat(0.22f, 1.0f),
                        Keyframe.ofFloat(0.84f, 1.0f),
                        Keyframe.ofFloat(1f, 0.97f));
        PropertyValuesHolder aAlpha = PropertyValuesHolder
                .ofKeyframe("alpha",
                        Keyframe.ofFloat(0f, 0f),
                        Keyframe.ofFloat(0.16f, 1f),
                        Keyframe.ofFloat(0.84f, 1f),
                        Keyframe.ofFloat(1f, 0f));
        PropertyValuesHolder aTrans = PropertyValuesHolder
                .ofKeyframe("translationY",
                        Keyframe.ofFloat(0f, dp(ctx, 14)),
                        Keyframe.ofFloat(0.16f, 0f),
                        Keyframe.ofFloat(1f, 0f));
        ObjectAnimator artAnim = ObjectAnimator
                .ofPropertyValuesHolder(artWrap, aScaleX, aScaleY,
                        aAlpha, aTrans);
        artAnim.setDuration(2800);
        // 光晕：白环扩散（0.6→1.9），透明度 0→0.55→0（64% 走完）。
        PropertyValuesHolder hScaleX = PropertyValuesHolder
                .ofKeyframe("scaleX",
                        Keyframe.ofFloat(0f, 0.6f),
                        Keyframe.ofFloat(0.64f, HALO_PEAK_SCALE),
                        Keyframe.ofFloat(1f, HALO_PEAK_SCALE));
        PropertyValuesHolder hScaleY = PropertyValuesHolder
                .ofKeyframe("scaleY",
                        Keyframe.ofFloat(0f, 0.6f),
                        Keyframe.ofFloat(0.64f, HALO_PEAK_SCALE),
                        Keyframe.ofFloat(1f, HALO_PEAK_SCALE));
        PropertyValuesHolder hAlpha = PropertyValuesHolder
                .ofKeyframe("alpha",
                        Keyframe.ofFloat(0f, 0f),
                        Keyframe.ofFloat(0.18f, 0f),
                        Keyframe.ofFloat(0.32f, 0.55f),
                        Keyframe.ofFloat(0.64f, 0f),
                        Keyframe.ofFloat(1f, 0f));
        ObjectAnimator haloAnim = ObjectAnimator
                .ofPropertyValuesHolder(halo, hScaleX, hScaleY,
                        hAlpha);
        haloAnim.setDuration(2800);
        // 主/副文案：依次上浮淡入（淡出交给整层幕布）。
        ObjectAnimator bigAnim = ObjectAnimator
                .ofPropertyValuesHolder(big,
                        PropertyValuesHolder.ofFloat(
                                "alpha", 0f, 1f),
                        PropertyValuesHolder.ofFloat(
                                "translationY", dp(ctx, 8), 0f));
        bigAnim.setStartDelay(336);
        bigAnim.setDuration(340);
        // v1059: 下划线跟标题同一拍入场（预览里它就是标
        // 题的一部分）。
        ObjectAnimator underlineAnim = null;
        if (underline != null) {
            underlineAnim = ObjectAnimator
                    .ofPropertyValuesHolder(underline,
                            PropertyValuesHolder.ofFloat(
                                    "alpha", 0f, 1f),
                            PropertyValuesHolder.ofFloat(
                                    "translationY", dp(ctx, 8), 0f));
            underlineAnim.setStartDelay(336);
            underlineAnim.setDuration(340);
            underline.setAlpha(0f);
            underline.setTranslationY(dp(ctx, 8));
        }
        ObjectAnimator smallAnim = ObjectAnimator
                .ofPropertyValuesHolder(small,
                        PropertyValuesHolder.ofFloat(
                                "alpha", 0f, 1f),
                        PropertyValuesHolder.ofFloat(
                                "translationY", dp(ctx, 8), 0f));
        smallAnim.setStartDelay(616);
        smallAnim.setDuration(340);

        big.setAlpha(0f);
        big.setTranslationY(dp(ctx, 8));
        small.setAlpha(0f);
        small.setTranslationY(dp(ctx, 8));
        artWrap.setAlpha(0f);
        artWrap.setScaleX(0.4f);
        artWrap.setScaleY(0.4f);
        artWrap.setTranslationY(dp(ctx, 14));
        halo.setAlpha(0f);
        halo.setScaleX(0.6f);
        halo.setScaleY(0.6f);

        if (underlineAnim != null) {
            set.playTogether(veilIn, veilOut, artAnim, haloAnim,
                    bigAnim, underlineAnim, smallAnim);
        } else {
            set.playTogether(veilIn, veilOut, artAnim, haloAnim,
                    bigAnim, smallAnim);
        }
        set.addListener(new Animator.AnimatorListener() {
            @Override
            public void onAnimationStart(Animator a) {
            }

            @Override
            public void onAnimationEnd(Animator a) {
                fireDetach.run();
            }

            @Override
            public void onAnimationCancel(Animator a) {
            }

            @Override
            public void onAnimationRepeat(Animator a) {
            }
        });
        // v533: no click-to-dismiss any more (wei: 不可点击、
        // 必须播完) — the set runs its full ~2.8 s and the
        // end listener above is the only removal path.
        return new Handle(veil, set);
    }
}
