package com.chenan.flymebobo;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import java.util.Calendar;
import java.util.GregorianCalendar;

/**
 * v1064: 节日/节气自动换肤（wei 定版，图鉴
 * festival-skin-preview.html 为规格）。
 *
 * 宪法（压倒一切）：① 内容显示区域不改变——皮肤只动
 * 八个面（面板/药丸/信息卡/音乐卡/光幕音乐卡/便签/
 * 普通通知/呼吸灯）+ 时光机的边框、背景、元素与
 * （图鉴允许的）外轮廓，布局/尺寸/排布与原皮逐像素
 * 一致；② 内容区里的装饰（水印/动态）不得影响内容
 * 显示——慢、淡、浓度按规格定值。
 *
 * v1065 总接管原则（wei 收口「全部不跟随」）：皮肤
 * 生效期间，外观类用户设置【全部不跟随】——面板/
 * 各卡的透明度与圆角、呼吸灯的颜色与光效，一律由
 * 本类规格表说了算；用户设置只存不用（存量一字不
 * 改），窗口一过逐项原样恢复。各消费点在皮肤在场
 * 时禁止再读 FeatureFlags 的外观滑杆/呼吸灯颜色设
 * 置，改读 Skin 规格字段。
 *
 * 全自动、没有开关：本地日期表判窗口（节气走天文
 * 公式本地算），不联网；窗口内自动上、过期自动收、
 * 无残留。日期表全部收在本类的数据表里（TERMS 表
 * + 窗口规则）；v1065 wei 定不做在线下发，规格保持
 * 内置（数据表结构口子保留，不接网络）。
 *
 * v1066 大雪专版（wei 定「去掉其他的，只给我大雪
 * 版本，用 2.5.8」）：名单只剩大雪一条——其余 13
 * 节日 + 23 节气的规格表项、公历/农历节日日期逻辑、
 * 桌面图标别名与图标资源全部整表摘除（不是隐藏），
 * 日期引擎与规格表里都只剩大雪；全套名单留待
 * 2.5.9 再做上。大雪日期：寿星公式 C=7.18（21 世
 * 纪），2026 年大雪 = 12/7，窗口 ±1 天 = 12/6–12/8。
 *
 * v1081: 临时调试 override（festSkinOverride）已
 * 按 wei 令正式撤除——本类不再有任何强制指定入
 * 口，当前皮肤只由日期引擎（窗口自动皮）与收藏
 * 手动皮（festSkinManual）两路决定。
 *
 * v1083: 两路优先级翻转（wei 点明）——手动皮 ＞
 * 窗口自动皮：收藏里点「使用」即刻上身、节日窗
 * 口不盖；手动皮只被切黑白清键与收藏换穿两个动
 * 作撤下，撤下后本窗口自动皮不补盖（dismiss 照
 * 旧连本窗口实例锚一并标记）、下个节日窗口照常
 * 自动上身。详见 current() 与 manualSkin() 注释。
 *
 * v1073（2.5.9 全量）：名单恢复全量——13 节日 +
 * 24 节气全表 + 完整日期引擎（公历固定日 + 农历
 * ICU 换算 + 节气寿星公式全 24 常数）；结构仍走
 * v1067–v1072 定版（设计面=面板整幅景+皮边/便签
 * 纸面/飘音符，其余面全复原 + 透明度定值），节气
 * 共用整幅景骨架换色换元素、节日各自独立景。
 * 覆盖机制（wei 08:02–08:03 定）：① 单一规格——
 * 皮肤只有一套固定样子、强制覆盖黑/白两种普通皮
 * 肤：本类全部 Drawable 的 white 入参自此忽略、
 * 恒走皮肤自己的单一规格（深底定版画法），用户
 * 深浅设置原值不动、窗口过后恢复；② 退出法——
 * 用户手动切一次黑/白（lightPanelWhite 翻动）即
 * 撤下当前这节皮肤：MainActivity 在主题切换点把
 * 当前实例键（皮肤 id@锚日）写进 festSkinDismissed
 * 标记（prefs + 镜像 + pos 广播），current() 命中
 * 标记即返回 null，本窗口内不再自动盖回；下个节
 * 日锚日不同、照常自动上身。
 */
public class FestSkin {

    // ---------- 元素（全部自绘矢量，不用 emoji） ----------
    public static final int EL_NONE = 0;
    public static final int EL_LANTERN = 1;
    public static final int EL_BOWL = 2;
    public static final int EL_WILLOW = 3;
    public static final int EL_ZONGZI = 4;
    public static final int EL_STAR = 5;
    public static final int EL_MOON = 6;
    public static final int EL_CHRYS = 7;
    public static final int EL_GEAR = 8;
    public static final int EL_BALLOON = 9;
    public static final int EL_WINDMILL = 10;
    public static final int EL_FIREWORK = 11;
    public static final int EL_BELL = 12;
    public static final int EL_FLAKE = 13;
    public static final int EL_TREE = 14;
    public static final int EL_SPROUT = 15;
    public static final int EL_DROP = 16;
    public static final int EL_BOLT = 17;
    public static final int EL_BIRD = 18;
    public static final int EL_LEAF = 19;
    public static final int EL_WHEAT = 20;
    public static final int EL_LOTUS = 21;
    public static final int EL_CICADA = 22;
    public static final int EL_SUN = 23;
    public static final int EL_CLOUD = 24;
    public static final int EL_FLOWER = 25;
    public static final int EL_REED = 26;
    public static final int EL_PERSIMMON = 27;
    public static final int EL_PINE = 28;
    public static final int EL_PLUM = 29;
    public static final int EL_ICE = 30;
    public static final int EL_NOTE = 31;
    /** 菱形片（削成菱形的深色片、金色反光边；
     * v1111 通用皮肤回退后无表项引用，元素库保留）。 */
    public static final int EL_DIAMOND = 32;
    /** v1159: 新四款通用皮元素——竹节/孤舟/
     * 水母/虹弧（竹林听雨/水墨远山/荧光海湾/
     * 彩虹山峦）。 */
    public static final int EL_BAMBOO = 33;
    public static final int EL_BOAT = 34;
    public static final int EL_JELLY = 35;
    public static final int EL_RAINBOW = 36;

    // ---------- 面板水印纹 ----------
    public static final int WM_NONE = 0;
    public static final int WM_FU = 1;
    public static final int WM_SNOW = 2;
    public static final int WM_RAIN = 3;
    public static final int WM_TRI = 4;
    public static final int WM_STARS = 5;
    public static final int WM_MOON = 6;
    public static final int WM_PETAL = 7;
    public static final int WM_GRID = 8;
    public static final int WM_DOTS = 9;
    public static final int WM_CAL = 10;
    public static final int WM_BURST = 11;
    public static final int WM_WAVE = 12;
    public static final int WM_TERM = 13;

    // ---------- 面板动态背景 ----------
    public static final int DYN_NONE = 0;
    public static final int DYN_SNOW = 1;
    public static final int DYN_RAIN = 2;
    public static final int DYN_PETAL = 3;
    public static final int DYN_BURST = 4;
    /** v1073: 萤光点（大暑萤火：慢漂 + 呼吸式明暗）。 */
    public static final int DYN_GLOW = 5;

    // ---------- 呼吸掉落形态（v1073 全量：ShedView
    // 按当节形态画，不再只有雪花） ----------
    public static final int SHED_FLAKE = 0;
    public static final int SHED_PETAL = 1;
    public static final int SHED_DOT = 2;
    public static final int SHED_RAIN = 3;
    public static final int SHED_LEAF = 4;
    public static final int SHED_GLOW = 5;

    // ---------- 飘音符形态（v1073 全量） ----------
    public static final int FORM_NOTE = 0;
    public static final int FORM_FLAKE = 1;
    public static final int FORM_ELEMENT = 2;
    /** 元素形态但上飘（随音符同律升起，与节日元素
     * 的自上而下飘落分开；绘制走 drawElement 同路。
     * v1111 通用皮肤回退后 floatForm 不再产出本形，
     * 绘制支保留）。 */
    public static final int FORM_ELEMENT_UP = 3;

    // ---------- 小签造型（v1067 已作废：小签不变
    // 形，signShape 不再驱动造型；常量与字段仅作
    // 规格数据保留，待 2.5.9 定夺） ----------
    public static final int SIGN_PLAQUE = 0;
    public static final int SIGN_LANTERN = 1;
    public static final int SIGN_MOON = 2;
    public static final int SIGN_BELL = 3;
    public static final int SIGN_ROUND = 4;

    /** 一套皮肤的全部参数（只描述边框/背景/元素，
     * 永不描述布局）。 */
    public static final class Skin {
        public final String id;
        public final String name;
        public final boolean festival;
        // v1121 字色声明（wei 定「皮自己声明字
        // 色」）：皮在场时字色只认本声明，黑白模
        // 式（lightPanelWhite）对字色零话语权——
        // 机制⑯皮只有一套固定样子。值经离线亮
        // 度审计定死：37 套景骨架最亮带相对亮度
        // ≤0.24（全深底）→ 面板五脸 + 药丸字用
        // 白字系（与 v1111 定版表逐值一致）；便
        // 签纸面全浅（L≥0.78）→ 便签字用深墨系
        // （与原 NOTE_INK 逐值一致）。消费端只读
        // 这里：BubbleWindow 的 lp 五漏斗、
        // noteInkC / noteFaintC、药丸字、长按菜
        // 单、横屏信息条。FontShade 不读本声明
        // （维持 v1120 现状）。
        // v1122 定版（全量重设计预览 skins-
        // redesign-preview.html 逐套审定）：声明
        // 值与预览定色表逐值对齐——景上 标题
        // 100% / 正文 95% / 次级 90% / 时间
        // 85%；光幕音乐卡 歌名=inkTitle、歌手=
        // inkSub、歌词=inkBody、进度=inkTime；
        // 识别胶囊主字=pillInk；便签次级由
        // 55% 加深一档定死 85%（预览点名修正：
        // 原 55% 对比不足）；标签 chip 底走
        // tagInkBase()（accent 加深 25%）。
        // v1124: 九值改非 final——通用皮肤（COMMON
        // 表）在 common() 工厂里逐款覆写自己的声
        // 明（浅景黑字系/深纸浅墨等，离线对比度审
        // 计逐款定死，见 COMMON 表注）；节日/节气
        // 表项从不覆写、恒本缺省值，行为逐值不变。
        public int inkTitle = 0xFFFFFFFF;
        public int inkBody = 0xF2FFFFFF;
        public int inkSub = 0xE6FFFFFF;
        public int inkTime = 0xD9FFFFFF;
        public int inkLink = 0xFF93C5FD;
        public int pillInk = 0xFFFFFFFF;
        public int pillInkSub = 0xE6FFFFFF;
        public int noteInk = 0xFF3A3226;
        public int noteInkSub = 0xD93A3226;
        // ---- v1124 通用皮肤专用（节日/节气恒缺省） ----
        /** 通用皮肤标记（六款常驻皮；与节日皮的区
         * 别全靠它分流：不锁数值、不换图标、不进
         * 收藏、深浅由 lightSide 同步模式）。 */
        public boolean common;
        /** v1127: 离屏层绕行标记——真机差分实证
         * 只有曜石/深海/睡莲三款在滑杆 0%（alpha
         * 255）时面板仍透，其余 40 款同链全实；三
         * 款景画家基底经逐行核均为全矩形 FF 实色
         * （证据见 v1127 交付报告逐款表），静态链
         * 无差异环，唯一可摘的是 saveLayerAlpha
         * 离屏层合成环：本标记为 true 且 alpha=
         * 255 时 PanelBg 直绘不走离屏层（255 下
         * 层合成本应为恒等，直绘结果由画家实色
         * 基底直接保证全实）；alpha<255 仍走层
         * 路径（均匀淡出需要它）。其余 40 款恒
         * false、绘制路径逐字不变。 */
        public boolean layerBypass;
        /** v1128: 史诗皮氛围覆盖层标记（wei 定：
         * 动画效果要覆盖到卡片上面）——true 的皮
         * 在面板内容（信息卡/音乐卡/通知行/底条）
         * 之上再挂一层纯视觉的 PanelFxView：氛围
         * 粒子/光晕盖过卡面、与背景景共用同一相
         * 位源与同一 tick 驱动；本层不接手势（触
         * 摸穿透）、不改卡本身任何颜色/底。本轮
         * 只实装春节一款，其余皮恒 false、零变化。
         * 覆盖画家分派见 drawPanelFxOverlay。 */
        public boolean fxOverlay;
        /** 通用皮深浅归属（曜石/深海/星夜=false 深、
         * 月白/青岚/睡莲=true 浅）：选中时同步
         * lightPanelWhite（v1104 口径）。 */
        public boolean lightSide;
        /** 通用皮边内线色（ARGB 带 alpha，draw-
         * CommonRim 用；节日皮恒 0 不走该画家）。 */
        public int frameIn;
        /** 通用药丸底本色（CommonPillBg 渐变终点
         * + 填充/副药丸底；节日皮走 pillTint）。 */
        public int pillBg;
        /** 通用飘浮元素色（面板/药丸飘层在通用皮
         * 在场时取此色；节日皮走 accent/accent2）。 */
        public int floatInk;
        /** 通用飘浮形态（FORM_*；-1 = 不接管、走
         * floatForm 节日口径）。 */
        public int floatKind = -1;
        /** 便签纸面高端提亮混合比（缺省 0.38 与节
         * 日纸面公式一致；通用深纸三款定 0.12——
         * 深纸按 0.38 提亮会把纸面顶端抬进中灰死
         * 区、任何墨色对比都过不了 4.5，离线审计
         * 定版，见 COMMON 表注）。 */
        public float noteHiMix = 0.38f;
        /** 标签 chip 底加深系数（缺省 0.75 与
         * v1122 全表一致；通用三款金/青/蓝 accent
         * 偏亮、×0.75 白字对比不足，定 0.5，离线
         * 审计逐款验过 ≥6.8）。 */
        public float tagBaseMul = 0.75f;

        /** v1122: 标签 chip 底（皮在场时）——皮
         * accent 加深 25%（×0.75），白字压其上。
         * 取整走半偶入（Math.rint），与重设计预
         * 览逐套标签底表逐值一致（37 套全表在预
         * 览里印死）。消费端只有标签 chip 工厂
         * （buildTagChipSized 皮下饱和档）。 */
        public int tagInkBase() {
            // v1124: 系数走 tagBaseMul 字段（缺省
            // 0.75 与 v1122 逐值一致；通用亮 accent
            // 三款覆写 0.5）。
            int r = (int) Math.rint(
                    Color.red(accent) * tagBaseMul);
            int g = (int) Math.rint(
                    Color.green(accent) * tagBaseMul);
            int b = (int) Math.rint(
                    Color.blue(accent) * tagBaseMul);
            return Color.rgb(r, g, b);
        }
        /** 主色（边框/签底/元素）。 */
        public final int accent;
        /** 副色（金/红等点缀）。 */
        public final int accent2;
        /** 卡片/面板描边色。 */
        public final int border;
        /** 药丸底染色（与原底混合的目标色）。 */
        public final int pillTint;
        /** 呼吸灯接管色（dot2 非 0 时签体走渐变）。 */
        public final int dot;
        public final int dot2;
        /** 印章字（节日），节气为 null（挂元素/节气签）。 */
        public final String seal;
        public final int element;
        public final int watermark;
        /** 动态背景（v1065 起非 final：大雪覆写为落雪）。 */
        public int dynamic;
        public final int signShape;
        /** 节气话/节日短句（信息卡节气签下的一行）。 */
        public final String line;
        // ---- v1065 规格自定外观值（总接管：皮肤期
        // 间不读用户滑杆/呼吸灯设置，全走这里） ----
        /** 面板底 alpha（0-255，规格定值；非
         * final：大雪 v1070 定版覆写为 255）。 */
        public int panelAlpha;
        /** 面板圆角 dp（规格定值）。 */
        public final float panelRadiusDp;
        /** 信息卡/音乐卡/便签底 alpha 百分比（规格）。 */
        public final int cardAlphaPct;
        /** 普通通知行底/描边 alpha 百分比（规格）。 */
        public final int rowAlphaPct;
        /** 面板水印绘制 alpha 定值（不随滑杆联动）。 */
        public final int wmAlpha;
        /** 便签纸面色（规格；构造时按主色染纸，可再
         * 被单节覆盖——大雪冷白纸见表后覆写）。 */
        public int notePaper;
        /** 便签边框/压纹色（规格；可单节覆盖）。 */
        public int noteEdge;
        /** 面板整幅场景底渐变（上/下色，0=不换景、
         * 走原底+水印）。v1065：节气模板全员换景
         * （构造时按主色推深色当季景），大雪手工
         * 定值（青灰蓝雪夜）；节日本版不换景。 */
        public int sceneTop;
        public int sceneBottom;
        // ---- v1073 全量追加（表项 helper 在构造后
        // 覆写，缺省=规整边 + 光点掉落） ----
        /** 皮边轮廓：true=不规则皮边、false=规整边
         * （预览逐节定，两种都合法——反正是套皮）。 */
        public boolean rimIrregular;
        /** 呼吸掉落形态（SHED_*）与掉落色（0=缺省
         * 取 accent2/accent，见 shedColorEff）。 */
        public int shedKind = SHED_DOT;
        public int shedColor;

        /** 掉落生效色（规格色优先，缺省回落副/主色）。 */
        public int shedColorEff() {
            if (shedColor != 0) {
                return shedColor;
            }
            return accent2 != 0 ? accent2 : accent;
        }

        Skin(String id, String name, boolean festival,
                int accent, int accent2, int border,
                int pillTint, int dot, int dot2, String seal,
                int element, int watermark, int dynamic,
                int signShape, String line) {
            this.id = id;
            this.name = name;
            this.festival = festival;
            this.accent = accent;
            this.accent2 = accent2;
            this.border = border;
            this.pillTint = pillTint;
            this.dot = dot;
            this.dot2 = dot2;
            this.seal = seal;
            this.element = element;
            this.watermark = watermark;
            this.dynamic = dynamic;
            this.signShape = signShape;
            this.line = line;
            // v1065: 外观定值按类给缺省（节日浓一档、
            // 节气淡一档），单节要改直接覆写字段/表项。
            // v1073 定版：面板全不透明（255）全节通
            // 用（wei 07:02 终值口径自大雪推广全表）。
            this.panelAlpha = 255;
            this.panelRadiusDp = festival ? 26f : 24f;
            this.cardAlphaPct = 100;
            this.rowAlphaPct = 100;
            this.wmAlpha = festival ? 30 : 24;
            this.notePaper = mix(0xFFFBF6EC, accent,
                    festival ? 0.10f : 0.08f);
            this.noteEdge = accent;
            // v1073: 整幅景全节通用（定版「设计面=
            // 面板整幅景」）——缺省按主色压成深色景
            // 渐变，旗舰节（春节/中秋/圣诞等）在表后
            // 覆写块里手工定值。v1073 单一规格：景
            // 不再有白模式提亮变体（white 入参已废，
            // 见类注覆盖机制①）。
            this.sceneTop = mix(accent,
                    0xFF0D1420, 0.52f);
            this.sceneBottom = mix(accent,
                    0xFF16202F, 0.30f);
        }
    }

    private static int c(int rgb) {
        return 0xFF000000 | rgb;
    }

    // ---------- 节日表（13 节，各自独立设计） ----------
    // v1073 全量恢复（规格=完整版预览 solar-terms-
    // skin-preview.html 逐节落：主/次/边框色、核心元
    // 素、粒子、短语、呼吸掉落、皮边规则/不规则）。
    private static final Skin[] FESTIVALS = {
        fest("laba", "腊八", 0x9C6642, 0xD9A05B, 0xC89B72,
                "腊", EL_BOWL, WM_DOTS, DYN_GLOW, true,
                SHED_DOT, 0xFFD23B2E, "过了腊八，就是年"),
        fest("spring", "春节", 0xC8362B, 0xF5C15C, 0xE8A13C,
                "福", EL_LANTERN, WM_FU, DYN_BURST, true,
                SHED_DOT, 0xFFF5C15C, "灯映万家，福满人间"),
        fest("yuanxiao", "元宵", 0xD96C33, 0xF7CE8B, 0xF0B26B,
                "元", EL_LANTERN, WM_DOTS, DYN_NONE, false,
                SHED_DOT, 0xFFF7B955, "汤圆滚滚，花灯如昼"),
        fest("qingming", "清明", 0x5F7D5A, 0x9DB894, 0x9DB894,
                "清", EL_WILLOW, WM_RAIN, DYN_RAIN, true,
                SHED_RAIN, 0xFF9DB894, "柳丝轻拂，青团寄思"),
        fest("duanwu", "端午", 0x2E7D5B, 0x7FB069, 0x7FB069,
                "午", EL_ZONGZI, WM_WAVE, DYN_NONE, false,
                SHED_LEAF, 0xFF7FB069, "粽叶飘香，龙舟竞渡"),
        fest("qixi", "七夕", 0x5B5EA6, 0x9A97D4, 0x9A97D4,
                "夕", EL_STAR, WM_STARS, DYN_NONE, true,
                SHED_DOT, 0xFFC9C6FF, "鹊桥相会，银河迢迢"),
        fest("zhongqiu", "中秋", 0xC98A2D, 0xEAC26E, 0xEAC26E,
                "秋", EL_MOON, WM_MOON, DYN_PETAL, false,
                SHED_PETAL, 0xFFF0C96B, "满月桂香，玉兔捣药"),
        fest("chongyang", "重阳", 0xA85B2A, 0xD99A55, 0xD99A55,
                "重", EL_CHRYS, WM_PETAL, DYN_PETAL, true,
                SHED_PETAL, 0xFFF0B95E, "菊黄登高，茱萸寄情"),
        fest("christmas", "圣诞", 0x2F6B4F, 0xC8A24A, 0xC8A24A,
                null, EL_TREE, WM_SNOW, DYN_SNOW, true,
                SHED_FLAKE, 0xFFEAF3FA, "松枝雪铃，平安夜话"),
        fest("newyear", "元旦", 0xE07840, 0xF2B879, 0xF2B879,
                "元", EL_SUN, WM_BURST, DYN_NONE, false,
                SHED_DOT, 0xFFFFC98A, "旭日初升，新元肇启"),
        fest("labour", "劳动节", 0xB85C33, 0xDCA76B, 0xDCA76B,
                "劳", EL_WHEAT, WM_GRID, DYN_NONE, true,
                SHED_DOT, 0xFFF0CE7E, "麦穗齿轮，劳动光荣"),
        fest("children", "儿童节", 0x4E9AC4, 0xF2C14E, 0xF2C14E,
                "童", EL_BALLOON, WM_DOTS, DYN_NONE, false,
                SHED_DOT, 0xFFF28BB4, "纸飞机，彩球飞"),
        fest("national", "国庆节", 0xC0272D, 0xE8B84B, 0xE8B84B,
                "庆", EL_FIREWORK, WM_BURST, DYN_BURST, false,
                SHED_DOT, 0xFFF5C15C, "红旗漫卷，华诞同庆"),
    };

    private static Skin fest(String id, String name,
            int accent, int accent2, int border, String seal,
            int element, int watermark, int dyn, boolean irr,
            int shedKind, int shedColor, String line) {
        int a = c(accent);
        Skin s = new Skin(id, name, true, a, c(accent2),
                c(border), mix(a, 0xFF141826, 0.35f), a,
                c(accent2), seal, element, watermark, dyn,
                SIGN_PLAQUE, line);
        s.rimIrregular = irr;
        s.shedKind = shedKind;
        s.shedColor = shedColor;
        return s;
    }

    // ---------- 节气表（24 节气共用模板骨架：当季
    // 色 + 小元素，逐节换色换元素） ----------
    private static final Skin[] TERMS = {
        term("lichun", "立春", 0x6FA287, 0xA8C3A0, EL_SPROUT,
                DYN_NONE, true, SHED_DOT, 0xFFBEE8D2,
                "冰河初融，东风解冻"),
        term("yushui", "雨水", 0x4E7FA0, 0x8FB4CC, EL_DROP,
                DYN_RAIN, false, SHED_RAIN, 0xFF9DC0D8,
                "春雨如酥，池塘生漪"),
        term("jingzhe", "惊蛰", 0xD96C5F, 0xE8A798, EL_FLOWER,
                DYN_PETAL, true, SHED_PETAL, 0xFFF3B8A6,
                "桃红初绽，春雷惊蛰"),
        term("chunfen", "春分", 0x5E8C61, 0xA9C08A, EL_BIRD,
                DYN_NONE, false, SHED_DOT, 0xFFD8EAC8,
                "燕子归来，纸鸢趁风"),
        term("qingmingt", "清明", 0x6E8B67, 0xA7BFA0, EL_WILLOW,
                DYN_RAIN, false, SHED_RAIN, 0xFFA9BFA2,
                "雨丝如织，柳芽新青"),
        term("guyu", "谷雨", 0xA05B7A, 0xC99BB2, EL_FLOWER,
                DYN_PETAL, true, SHED_PETAL, 0xFFE3A9C6,
                "牡丹盛放，布谷声声"),
        term("lixia", "立夏", 0x4E9A51, 0x8FC48F, EL_LOTUS,
                DYN_NONE, false, SHED_DOT, 0xFFB9E6C0,
                "荷影初展，蛙鸣池塘"),
        term("xiaoman", "小满", 0xC9A227, 0xE3C565, EL_WHEAT,
                DYN_NONE, true, SHED_DOT, 0xFFF5DC7E,
                "麦浪渐黄，小得盈满"),
        term("mangzhong", "芒种", 0xA87B1F, 0xD9B45B, EL_WHEAT,
                DYN_RAIN, false, SHED_DOT, 0xFFF0CE7E,
                "麦熟梅雨，芒种忙种"),
        term("xiazhi", "夏至", 0x2E8B6E, 0x6FBF9F, EL_CICADA,
                DYN_NONE, true, SHED_DOT, 0xFFA8E6C8,
                "荷盛蝉鸣，日长之至"),
        term("xiaoshu", "小暑", 0x3E7CB1, 0x7FA8C9, EL_CLOUD,
                DYN_NONE, false, SHED_DOT, 0xFFB9D9F2,
                "竹席凉风，暑气初蒸"),
        term("dashu", "大暑", 0xD97B3F, 0xE8A76F, EL_SUN,
                DYN_GLOW, true, SHED_GLOW, 0xFFD8F76A,
                "晚霞满天，萤火流光"),
        term("liqiu", "立秋", 0xB5762C, 0xD9A75E, EL_LEAF,
                DYN_PETAL, false, SHED_LEAF, 0xFFE8B45E,
                "梧叶初黄，一叶知秋"),
        term("chushu", "处暑", 0x7C8DA6, 0xA9B8CC, EL_CLOUD,
                DYN_NONE, false, SHED_DOT, 0xFFD3DEEB,
                "秋云渐高，暑气至此"),
        term("bailu", "白露", 0x8AA899, 0xBCCFC2, EL_REED,
                DYN_NONE, true, SHED_DOT, 0xFFE4F2E8,
                "白露凝珠，芦苇摇秋"),
        term("qiufen", "秋分", 0xC08A2D, 0xE0B45E, EL_WHEAT,
                DYN_NONE, false, SHED_DOT, 0xFFF5DC7E,
                "稻浪千重，月色平分"),
        term("hanlu", "寒露", 0xB3543F, 0xD98A6B, EL_CHRYS,
                DYN_NONE, true, SHED_DOT, 0xFFF2D8C8,
                "枫红菊黄，寒露凝霜"),
        term("shuangjiang", "霜降", 0xC4502E, 0xE08A5F,
                EL_PERSIMMON, DYN_NONE, false, SHED_DOT,
                0xFFF2D8C8, "红柿挂枝，霜林尽染"),
        term("lidong", "立冬", 0x7A5C48, 0xB08D6B, EL_FLAKE,
                DYN_SNOW, true, SHED_FLAKE, 0xFFEAF3FA,
                "初雪围炉，冬日可爱"),
        term("xiaoxue", "小雪", 0x5B7A99, 0x93ACC4, EL_FLAKE,
                DYN_SNOW, false, SHED_FLAKE, 0xFFEAF3FA,
                "雪压枝头，小雪至矣"),
        term("daxue", "大雪", 0x33506E, 0x33506E, EL_PINE,
                DYN_SNOW, true, SHED_FLAKE, 0xFFEAF3FA,
                "雪压松枝，围炉夜话"),
        term("dongzhi", "冬至", 0xB3543C, 0xD98A6B, EL_BOWL,
                DYN_NONE, false, SHED_DOT, 0xFFFFC98A,
                "饺子暖光，冬至阳生"),
        term("xiaohan", "小寒", 0x6E7FA6, 0xA3B1CC, EL_PLUM,
                DYN_NONE, true, SHED_DOT, 0xFFD8E2F5,
                "蜡梅凌寒，小寒料峭"),
        term("dahan", "大寒", 0x9C4A3C, 0xC97E63, EL_LANTERN,
                DYN_NONE, true, SHED_DOT, 0xFFFFC98A,
                "大寒迎年，岁末将至"),
    };

    private static Skin term(String id, String name, int rgb,
            int borderRgb, int element, int dyn, boolean irr,
            int shedKind, int shedColor, String line) {
        int col = c(rgb);
        Skin s = new Skin(id, name, false, col, col,
                c(borderRgb), col, col, 0, null, element,
                WM_TERM, dyn, SIGN_PLAQUE, line);
        s.rimIrregular = irr;
        s.shedKind = shedKind;
        s.shedColor = shedColor;
        return s;
    }

    // ---------- 通用皮肤表（v1124 移植 v1104 定版
    // 六款，wei 2026-12-07 点定；v1111 整线回退后
    // 按 wei 令以现行口径重新加回） ----------
    // 曜石（原黑换新设计：深黑 + 金银矿脉 + 抛光微
    // 光、炭黑便签）/ 月白（原白换新设计：月光皎白
    // + 银灰薄云）/ 青岚（层叠青山雾带）/ 深海（光
    // 柱气泡水母）/ 睡莲（莫奈池塘莲叶）/ 星夜（银
    // 河弯月）。色板/元素/景值逐款照 v1104 已交付
    // 规格（自 v1104 包反编译核回，逐值一致）。
    // 通用 ≠ 节日（v1104 定版口径）：常驻可选、不
    // 锁数值（面板/卡片透明度、圆角等用户滑杆照常
    // 生效——PanelBg 对 common 项改读用户值）、不
    // 按日期自动上身、不进节日收藏、不换桌面图标；
    // 选中时 lightPanelWhite 由该款 lightSide 同步。
    // 字色声明（v1124 离线审计定死，脚本口径同
    // v1121/v1122：景渐变三停靠点/药丸底渐变/便签
    // 纸面两端逐面 WCAG 实算，全部 ≥4.5）：
    // · 深景三款（曜石/深海/星夜）景上五脸 + 药丸
    //   字 = 白字系（与节日声明逐值同），inkLink
    //   #93C5FD（最弱深海 6.00）；
    // · 浅景三款（月白/青岚/睡莲）景上五脸 = 黑字
    //   系（FF/F2/E6/D9 四档黑），inkLink 深蓝：
    //   月白/青岚 #1E40AF（6.89/6.24）、睡莲景底
    //   带绿 #7CA78F 压深、定 #172554（5.44）；
    // · 药丸字认药丸底不认景：青岚/睡莲景浅而药丸
    //   底深（#274435/#2F5D50），pillInk 仍白字系
    //   （5.11–7.90）；只有月白药丸底浅、走黑字系；
    // · 便签字认纸面：墨取各款 v1104 memoInk 本色
    //   （深纸三款浅墨、浅纸三款深墨），次级同色
    //   85%；深纸三款纸面提亮比定 0.12（见
    //   noteHiMix 字段注），修正后便签最弱 6.26
    //   （深海次级）；
    // · 标签 chip 底：金（曜石）/青（深海）/蓝
    //   （星夜）accent 偏亮，tagBaseMul 定 0.5
    //   （白字 6.87/7.15/7.51），余三款 0.75。
    // 景上最弱面：睡莲 inkTime 6.62、深海 inkTime
    // 8.33，其余 ≥11——全表无勉强格。
    private static final Skin[] COMMON = {
            common("yaoshi", "曜石", false,
                    0xD4AF69, 0xE7C987, 0x3A3A46,
                    0x47FFFFFF, 0x101016, 0xE7C987,
                    EL_DIAMOND, 0x17171D, 0xC9CDD6,
                    0xD8DBE3, 0xE7C987, 0,
                    0x17171F, 0x131019,
                    "黑曜石的深黑里，藏着金银矿脉"),
            common("yuebai", "月白", true,
                    0x5A6B82, 0x8FA1B8, 0xB9C2D0,
                    0xE6FFFFFF, 0xF4F6FA, 0xDDE6F2,
                    EL_MOON, 0xFBFCFE, 0x5A6B82,
                    0x333D4D, 0x8FA1B8, 0,
                    0xFAFBFD, 0xDFE5EE,
                    "月光是皎白的，云是很薄的银灰"),
            common("qinglan", "青岚", false,
                    0x2E7D5F, 0x7FD1AE, 0x3E6B57,
                    0x80FFFFFF, 0x274435, 0x7FD1AE,
                    EL_CLOUD, 0x2C4A3A, 0x3E6B57,
                    0x2C4638, 0x2E7D5F, 0,
                    0x41604E, 0x223A2E,
                    "一层山，一层雾"),
            common("shenhai", "深海", false,
                    0x35C4B5, 0x7FD8E8, 0x155E7A,
                    0x669ADFE8, 0x062540, 0x35C4B5,
                    EL_DROP, 0x0A2E47, 0x9ADFE8,
                    0xD9EEF5, 0x7FD8E8, 0,
                    0x0C4066, 0x03182B,
                    "光沉下去的地方，气泡升起来"),
            common("shuilian", "睡莲", false,
                    0xC95F8C, 0xF2A7C3, 0x4E8570,
                    0x8CFFFFFF, 0x2F5D50, 0xF2A7C3,
                    EL_LOTUS, 0x2E4F43, 0x5A8CA0,
                    0x274A3E, 0xE58BB0, 0,
                    0x425E73, 0x24453A,
                    "下午的池塘，光落在莲叶上"),
            common("xingye", "星夜", false,
                    0x8FA8E8, 0xC9D6F5, 0x3D4E8A,
                    0x66C9D6F5, 0x101736, 0x8FA8E8,
                    EL_STAR, 0x141C42, 0xC9D6F5,
                    0xDCE4F8, 0xC9D6F5, 0,
                    0x131D52, 0x080D2A,
                    "银河斜着淌过，月亮弯在角上"),
            // v1159: 抽选新增四款（二级×2 静态/
            // 三级×1 动态/四级×1 全特效，档位只
            // 定做法、皮面四件套全齐；档位不写
            // 进皮肤页）。
            common("zhulin", "竹林听雨", false,
                    0x7FBF8E, 0xBFE3C8, 0x2E5C40,
                    0x66BFE3C8, 0x1F613F, 0x7FBF8E,
                    EL_BAMBOO, 0xEAF1DE, 0x2E5C40,
                    0x1E4630, 0xBFE3C8, 3,
                    0x2A5A3E, 0x12291B,
                    "竹影深深，细雨斜织"),
            common("shuimo", "水墨远山", true,
                    0x3E4A56, 0x7A8CA0, 0x5A6672,
                    0xE6FFFFFF, 0xE0D9C2, 0x5A6B7A,
                    EL_BOAT, 0xF5F0E4, 0x8A94A0,
                    0x2A343C, 0x5A6B7A, 3,
                    0xF2EEE2, 0xDAD2BC,
                    "远山五重，一叶孤舟"),
            common("yingguang", "荧光海湾", false,
                    0x3FE0D8, 0x8AF2FF, 0x1D5F74,
                    0x663FE0D8, 0x0A3550, 0x3FE0D8,
                    EL_JELLY, 0x0E2A3E, 0x3FE0D8,
                    0xD9F4FA, 0x8AF2FF, 3,
                    0x0B3A56, 0x04182A,
                    "深蓝海湾里，水母提着灯"),
            common("caihong", "彩虹山峦", false,
                    0xF2A65A, 0x9B7FE0, 0x7A5FA0,
                    0x66F2A65A, 0x5E3B7F, 0xF2A65A,
                    EL_RAINBOW, 0xE9E2F2, 0x8A6FBF,
                    0x3A2A52, 0xFFD9A0, 3,
                    0x4A3A6E, 0x241A3E,
                    "暮山五重，虹光淌过山脊"),
    };

    /** 通用皮肤工厂（入参顺序与 v1104 定版表一
     * 致：主/副/边框/框内线/药丸底/呼吸色/元素/
     * 纸面/纸边/便签墨/飘色/飘形态/景上/景下）。
     * 构造走 Skin 通用口径（watermark 0、dynamic
     * =DYN_GLOW 驱动景内微光动画、signShape 0），
     * 再覆写通用专用字段与本款字色声明（审计口径
     * 见 COMMON 表注）。pillTint 与 pillBg 同值
     * （v1104 口径：填充与套皮底同色）。 */
    private static Skin common(String id, String name,
            boolean lightSide, int accent, int accent2,
            int border, int frameIn, int pillBg,
            int dot, int element, int notePaper,
            int noteEdge, int memoInk, int floatInk,
            int floatKind, int sceneTop, int sceneBottom,
            String line) {
        Skin s = new Skin(id, name, false, c(accent),
                c(accent2), c(border), c(pillBg), c(dot),
                0, null, element, 0, DYN_GLOW, 0, line);
        s.common = true;
        // v1127: 真机差分坏集三款（其余三款与全
        // 部节日/节气同链已验全实），见 layerBy-
        // pass 字段注。
        s.layerBypass = "yaoshi".equals(id)
                || "shenhai".equals(id)
                || "shuilian".equals(id);
        s.lightSide = lightSide;
        s.frameIn = frameIn;
        s.pillBg = c(pillBg);
        s.floatInk = c(floatInk);
        s.floatKind = floatKind;
        s.notePaper = c(notePaper);
        s.noteEdge = c(noteEdge);
        s.sceneTop = c(sceneTop);
        s.sceneBottom = c(sceneBottom);
        // 字色声明逐款定死（离线审计，见表注）：
        // 便签墨全款取 memoInk 本色（不透明）+ 同
        // 色 85% 次级——纸面深浅两向都验过。
        s.noteInk = c(memoInk);
        s.noteInkSub = 0xD9000000 | memoInk;
        if (lightSide) {
            // 浅景三款：景上五脸黑字系（药丸/便签
            // 另按各自底/纸定，见下）。
            s.inkTitle = 0xFF000000;
            s.inkBody = 0xF2000000;
            s.inkSub = 0xE6000000;
            s.inkTime = 0xD9000000;
            s.inkLink = "shuilian".equals(id)
                    ? 0xFF172554 : 0xFF1E40AF;
        }
        if ("yuebai".equals(id)) {
            // 唯一药丸底浅的款：药丸字黑字系。其
            // 余五款药丸底全深、pillInk 恒缺省白
            // 字系（青岚/睡莲景浅底深是审计要点）。
            s.pillInk = 0xFF000000;
            s.pillInkSub = 0xE6000000;
        }
        if ("shuimo".equals(id)) {
            // v1159: 水墨远山药丸底同为浅色（宣
            // 纸面 #E3DCC8），药丸字走预览声明
            // 的墨色 #22303A（对最浅面 9.88:1、
            // 离线复算留证）。
            s.pillInk = 0xFF22303A;
            s.pillInkSub = 0xE622303A;
        }
        if ("qinglan".equals(id)
                || "shuilian".equals(id)) {
            // v1126（wei 定版，覆盖 v1124 黑字系）：
            // 两款全白字——lightSide 已在表内改
            // false（景上五脸回缺省白字系、不再进
            // 上方黑字块），链接与便签墨在此点名
            // 覆写白字系；景/纸已在表内压深托底
            // （逐面离线实算 ≥4.5）。连带：标签
            // 底乘子与便签高光混比走下方 !light-
            // Side 支（tagBaseMul 0.5、noteHiMix
            // 0.12），白字对深标签底仍 ≥10。
            s.inkLink = 0xFFFFFFFF;
            s.noteInk = 0xFFFFFFFF;
            s.noteInkSub = 0xD9FFFFFF;
        }
        if (!lightSide) {
            // 深纸三款（曜石/深海/星夜与深景同
            // 捆）：纸面提亮比 0.12 + 标签底加深
            // 0.5（见字段注与表注）。
            s.noteHiMix = 0.12f;
            s.tagBaseMul = 0.5f;
        }
        return s;
    }

    /** 通用皮肤全表（通用页枚举用，顺序即页内
     * 行序：曜石/月白/青岚/深海/睡莲/星夜）。 */
    public static Skin[] commonSkins() {
        return COMMON;
    }

    /** 通用皮肤按 id 查（认不得返回 null）。 */
    public static Skin commonById(String id) {
        if (id == null) {
            return null;
        }
        for (Skin s : COMMON) {
            if (s.id.equals(id)) {
                return s;
            }
        }
        return null;
    }

    static {
        // v1159: 新四款通用皮逐款定值（工厂通用
        // 口径之外）：动态档位（二级两款钉死静
        // 态、三级荧光海湾走工厂 DYN_GLOW 场景
        // 自身动、四级彩虹山峦开 FX 覆盖层）、
        // 呼吸掉落形态/色、药丸字色声明（与预
        // 览声明逐值一致，离线对比度复算留证：
        // 竹林 #F2F8EE/#357052=5.41、荧光
        // #EAFBFF/#16425E=10.00、彩虹
        // #FFF7E8/#6E4F8C=6.24；水墨远山在工
        // 厂内定 #22303A/#E3DCC8=9.88）。
        for (Skin s : COMMON) {
            switch (s.id) {
                case "zhulin":
                    s.dynamic = DYN_NONE;
                    s.shedKind = SHED_LEAF;
                    s.shedColor = c(0x9CCB8E);
                    s.pillInk = 0xFFF2F8EE;
                    s.pillInkSub = 0xE6F2F8EE;
                    break;
                case "shuimo":
                    s.dynamic = DYN_NONE;
                    s.shedKind = SHED_DOT;
                    s.shedColor = c(0x5A6B7A);
                    break;
                case "yingguang":
                    s.shedKind = SHED_GLOW;
                    s.shedColor = c(0x7FE8E0);
                    s.pillInk = 0xFFEAFBFF;
                    s.pillInkSub = 0xE6EAFBFF;
                    break;
                case "caihong":
                    s.fxOverlay = true;
                    s.shedKind = SHED_DOT;
                    s.shedColor = c(0xFFE3B3);
                    s.pillInk = 0xFFFFF7E8;
                    s.pillInkSub = 0xE6FFF7E8;
                    break;
                default:
                    break;
            }
        }
    }

    /** 当前选中的通用皮肤（FeatureFlags.common-
     * Skin；没选/认不得返回 null——普通黑/白基线
     * 与 v1123 逐值一致，不像 v1104 那样缺省回落
     * 曜石/月白：那时选择行取代了黑白分段，本版
     * 分段保留、通用皮是分段之外的显式一选）。 */
    public static Skin commonCurrent() {
        return commonById(FeatureFlags.commonSkin);
    }

    /** 生效皮肤（渲染/字色通道的统一入口）：节
     * 日皮（手动收藏 ＞ 窗口自动，current() 原口
     * 径）在场走节日皮，否则走选中的通用皮，都
     * 没有返回 null。优先级（wei 定版）：手动皮
     * （收藏/通用）＞ 窗口自动皮 ＞ 普通皮肤——
     * 通用选中后遇节日窗口，窗口皮照⑯覆盖（皮
     * 还在、窗口过后通用皮原样回来）；在窗口内
     * 打开通用页点选任一款，则当场写撤下标记退
     * 出节日皮（CommonSkinActivity 落地），与
     * 「节日窗口内切任一通用即退出节日皮」的
     * v1104 定版一致。只许视觉/字色消费点走本
     * 入口；节日专属机制（透明度定值接管/桌面
     * 图标/收藏/角挂件/呼吸掉落）恒走 current()。 */
    public static synchronized Skin effective() {
        Skin cur = current();
        return cur != null ? cur : commonCurrent();
    }

    static {
        // v1073: 旗舰节日景手工定值（深底单一规格；
        // 其余节日/节气走构造缺省的按主色压景）。
        for (Skin s : FESTIVALS) {
            switch (s.id) {
                case "laba":
                    // v1076 样板重做：深暖陶土景底
                    // （drawLabaScene 专属画法 + 药
                    // 丸微缩景同读这两值）。
                    s.sceneTop = c(0x221209);
                    s.sceneBottom = c(0x3A2010);
                    break;
                case "spring":
                    // v1132（wei 定）：春节回退
                    // v1125–v1129「灯映万家」——景
                    // 底值恢复 v1128 交付原值（draw-
                    // SpringScene 五段渐变直读），
                    // v1130「万巷灯河」景值退役（画
                    // 家代码留树、不再被分派命中）。
                    s.sceneTop = c(0x0D1530);
                    s.sceneBottom = c(0x22335E);
                    // v1128: 春节实装氛围覆盖层
                    // （金尘/火星/暖光盖过卡面）。
                    s.fxOverlay = true;
                    // v1148: 春节特效升档 J 甲版药
                    // 丸字色声明——面 #3A0F18→
                    // #5C1010 渐变（按最亮端复
                    // 算）、字 #FFF3D6，对比度
                    // ≥12.39:1（预览合同 J 节）。
                    s.pillInk = 0xFFFFF3D6;
                    s.pillInkSub = 0xE6FFF3D6;
                    break;
                case "newyear":
                    // v1147 史诗皮定版（五大现代节
                    // 日预览合同）：跨年烟火深蓝夜
                    // 景 #0B1026→#1B2A52，画家
                    // drawNewyearScene 直读这两值
                    // （supersede v1122 旭日景值）。
                    s.sceneTop = c(0x0B1026);
                    s.sceneBottom = c(0x1B2A52);
                    break;
                case "zhongqiu":
                    s.sceneTop = c(0x0E1626);
                    s.sceneBottom = c(0x1D2C4C);
                    break;
                case "christmas":
                    // v1147 史诗皮定版：雪夜松林
                    // 深松绿夜景 #0C231A→#173D2A。
                    s.sceneTop = c(0x0C231A);
                    s.sceneBottom = c(0x173D2A);
                    break;
                case "yuanxiao":
                    s.sceneTop = c(0x1D0F2E);
                    s.sceneBottom = c(0x38143E);
                    break;
                case "qixi":
                    s.sceneTop = c(0x12122E);
                    s.sceneBottom = c(0x232052);
                    break;
                case "national":
                    // v1147 史诗皮定版：华诞灯火
                    // 深红夜景 #33090B→#5C1214。
                    s.sceneTop = c(0x33090B);
                    s.sceneBottom = c(0x5C1214);
                    break;
                // v1078 精修补定值（专属景各自的
                // 深底，色对齐预览设计表）。
                case "qingming":
                    s.sceneTop = c(0xD9E6D8);
                    s.sceneBottom = c(0xB4CBAF);
                    break;
                case "duanwu":
                    s.sceneTop = c(0x0A2E2C);
                    s.sceneBottom = c(0x0C4A42);
                    break;
                case "chongyang":
                    s.sceneTop = c(0x2C1C10);
                    s.sceneBottom = c(0x553418);
                    break;
                case "labour":
                    // v1147 史诗皮定版：晨光麦田
                    // 暖金褐景 #2E1C0C→#5C3A16。
                    s.sceneTop = c(0x2E1C0C);
                    s.sceneBottom = c(0x5C3A16);
                    break;
                case "children":
                    // v1147 史诗皮定版：纸飞机天
                    // 空浅晴空景 #BFE6F7→#E8F7FF
                    // （五款唯一浅底、字色走深墨
                    // 声明，见 v1130 史诗块儿童节
                    // 条目）。
                    s.sceneTop = c(0xBFE6F7);
                    s.sceneBottom = c(0xE8F7FF);
                    break;
                default:
                    break;
            }
        }
    }

    static {
        // v1130: 八大传统节日史诗皮重设（预览
        // ba-da-chuan-tong-jie-ri-shi-shi-pi-
        // zhong-xin-she-ji-yu-lan 定版）——字色声
        // 明/便签纸面/覆盖层标记逐款按预览自查表
        // 落值：主字=inkTitle（FF）、正文=主字
        // F2、次字=inkSub（E6；清明浅底例外走
        // FF，见该款注）、时间=次字 D9（清明走
        // 主字 D9）；药丸字 pillInk/pillInkSub 与
        // 各款药丸皮面配对（清明青团/中秋月盘/
        // 重阳菊心三款浅面走深字）；便签字
        // noteInk/noteInkSub 对各款纸面（七夕为
        // 唯一深色便签、走浅字）。对比度按预览表
        // 逐款 ≥4.5（交付清单附离线复算）。
        for (Skin s : FESTIVALS) {
            switch (s.id) {
                // v1132: 春节不在本表覆写——回退
                // 「灯映万家」后字色/便签全走字段
                // 默认 + 构造派生（v1128 交付口
                // 径），fxOverlay 由上方 v1073 景
                // 值块置 true。
                case "laba":
                    s.fxOverlay = true;
                    s.inkTitle = 0xFFFFE9C4;
                    s.inkBody = 0xF2FFE9C4;
                    s.inkSub = 0xE6F2A65E;
                    s.inkTime = 0xD9F2A65E;
                    s.pillInk = 0xFFFFE9C4;
                    s.pillInkSub = 0xE6F2A65E;
                    s.noteInk = 0xFF452A12;
                    s.noteInkSub = 0xD9452A12;
                    s.notePaper = c(0xE8CCA3);
                    s.noteEdge = c(0x8A5A2E);
                    break;
                case "yuanxiao":
                    s.fxOverlay = true;
                    s.inkTitle = 0xFFFFF2D8;
                    s.inkBody = 0xF2FFF2D8;
                    s.inkSub = 0xE6FFD98A;
                    s.inkTime = 0xD9FFD98A;
                    s.pillInk = 0xFFFFF2D8;
                    s.pillInkSub = 0xE6FFD98A;
                    s.noteInk = 0xFF4A1F2E;
                    s.noteInkSub = 0xD94A1F2E;
                    s.notePaper = c(0xF6D9D7);
                    s.noteEdge = c(0xBE7A84);
                    break;
                case "qingming":
                    s.fxOverlay = true;
                    // 唯一浅底皮：深字系。次字走
                    // FF——E6 混浅底后复算跌破
                    // 4.5（预览表 5.6 为 FF 值）；
                    // 时间走主字 D9（复算 6.4）。
                    s.inkTitle = 0xFF21392A;
                    s.inkBody = 0xF221392A;
                    s.inkSub = 0xFF46684E;
                    s.inkTime = 0xD921392A;
                    s.inkLink = 0xFF1F4E79;
                    // v1158 J: 药丸改抽象深绿
                    // 面 #2F4A38（预览 J 定版），
                    // 字随面改浅色 #EDF5E4（预
                    // 览配对、复算见交付清单）；
                    // 景上字色仍走上方浅底深字
                    // 系、逐值不变。
                    s.pillInk = 0xFFEDF5E4;
                    s.pillInkSub = 0xE6EDF5E4;
                    s.noteInk = 0xFF1E3325;
                    s.noteInkSub = 0xD91E3325;
                    s.notePaper = c(0xCFE0D2);
                    s.noteEdge = c(0x7FA383);
                    break;
                case "duanwu":
                    s.fxOverlay = true;
                    s.inkTitle = 0xFFF0FFF2;
                    s.inkBody = 0xF2F0FFF2;
                    s.inkSub = 0xE6FFD166;
                    s.inkTime = 0xD9FFD166;
                    s.pillInk = 0xFFF0FFF2;
                    s.pillInkSub = 0xE6FFD166;
                    s.noteInk = 0xFF14333B;
                    s.noteInkSub = 0xD914333B;
                    s.notePaper = c(0xD8E8D2);
                    s.noteEdge = c(0x2E7D5B);
                    break;
                case "qixi":
                    s.fxOverlay = true;
                    s.inkTitle = 0xFFF4F1FF;
                    s.inkBody = 0xF2F4F1FF;
                    s.inkSub = 0xE6BDB4F2;
                    s.inkTime = 0xD9BDB4F2;
                    s.pillInk = 0xFFF4F1FF;
                    s.pillInkSub = 0xE6BDB4F2;
                    // 唯一深色便签：纸面深靛、字
                    // 走浅银白（预览自查 11.8）。
                    s.noteInk = 0xFFEDEAFF;
                    s.noteInkSub = 0xD9EDEAFF;
                    s.notePaper = c(0x232052);
                    s.noteEdge = c(0x9A97D4);
                    break;
                case "zhongqiu":
                    s.fxOverlay = true;
                    s.inkTitle = 0xFFFFF6DE;
                    s.inkBody = 0xF2FFF6DE;
                    s.inkSub = 0xE6E8C87E;
                    s.inkTime = 0xD9E8C87E;
                    // 药丸=满月盘浅面，深字压月面
                    // （预览自查 8.9）。
                    s.pillInk = 0xFF4A3410;
                    s.pillInkSub = 0xE64A3410;
                    s.noteInk = 0xFF33302A;
                    s.noteInkSub = 0xD933302A;
                    s.notePaper = c(0xF7F1DE);
                    s.noteEdge = c(0xC98A2D);
                    break;
                case "chongyang":
                    s.fxOverlay = true;
                    s.inkTitle = 0xFFFFEDCB;
                    s.inkBody = 0xF2FFEDCB;
                    s.inkSub = 0xE6F5B942;
                    s.inkTime = 0xD9F5B942;
                    // v1158 J: 药丸改抽象深褐
                    // 面 #553418（预览 J 定版），
                    // 字随面改浅色 #FFEDCB（预
                    // 览配对）；便签字仍深墨。
                    s.pillInk = 0xFFFFEDCB;
                    s.pillInkSub = 0xE6FFEDCB;
                    s.noteInk = 0xFF472A10;
                    s.noteInkSub = 0xD9472A10;
                    s.notePaper = c(0xF0DFC0);
                    s.noteEdge = c(0xA85B2A);
                    break;
                // ---- v1147: 五大现代节日升史诗皮
                // （预览 wu-da-xian-dai-jie-ri-
                // shi-shi-pi-she-ji-yu-lan 定版）：
                // 字色声明/便签纸面/覆盖层标记逐
                // 款按预览字色表落值（主字 FF/正
                // 文 F2、次字 E6/时间 D9；药丸字
                // 与各款药丸面配对、离线复算对比
                // 度见交付清单：药丸面 元旦 11.2/
                // 劳动 7.7/儿童 9.5/国庆 5.8/圣
                // 诞 8.9，全 ≥4.5）。便签纸面 hex
                // 预览未印明，按纸名定值并复算
                // 便签字对比（全 ≥8.8）。
                case "newyear":
                    s.fxOverlay = true;
                    s.inkTitle = 0xFFF5F8FF;
                    s.inkBody = 0xF2F5F8FF;
                    s.inkSub = 0xE6FFD98A;
                    s.inkTime = 0xD9FFD98A;
                    s.pillInk = 0xFFF5F8FF;
                    s.pillInkSub = 0xE6F5F8FF;
                    s.noteInk = 0xFF22304F;
                    s.noteInkSub = 0xD922304F;
                    // 银白贺卡纸 + 深蓝边。
                    s.notePaper = c(0xEDF1F7);
                    s.noteEdge = c(0x3A4E7E);
                    break;
                case "labour":
                    s.fxOverlay = true;
                    s.inkTitle = 0xFFFFF6E3;
                    s.inkBody = 0xF2FFF6E3;
                    s.inkSub = 0xE6FFC46B;
                    s.inkTime = 0xD9FFC46B;
                    s.pillInk = 0xFFFFF6E3;
                    s.pillInkSub = 0xE6FFF6E3;
                    s.noteInk = 0xFF452A12;
                    s.noteInkSub = 0xD9452A12;
                    // 麦秆牛皮纸 + 麦秆边。
                    s.notePaper = c(0xECD09C);
                    s.noteEdge = c(0x8A5A2E);
                    break;
                case "children":
                    s.fxOverlay = true;
                    // 唯一浅底史诗皮：深字系（同
                    // 清明浅底口径：次字走 FF 防
                    // 混底跌破 4.5、时间走主字
                    // D9、链接走深蓝）。
                    s.inkTitle = 0xFF1C3D5A;
                    s.inkBody = 0xF21C3D5A;
                    s.inkSub = 0xFF9C4416;
                    s.inkTime = 0xD91C3D5A;
                    s.inkLink = 0xFF1F5E8E;
                    s.pillInk = 0xFF1C3D5A;
                    s.pillInkSub = 0xE61C3D5A;
                    s.noteInk = 0xFF57293E;
                    s.noteInkSub = 0xD957293E;
                    // 糖果粉纸 + 深莓边。
                    s.notePaper = c(0xF9DCE6);
                    s.noteEdge = c(0xB85C7E);
                    break;
                case "national":
                    s.fxOverlay = true;
                    s.inkTitle = 0xFFFFF3D6;
                    s.inkBody = 0xF2FFF3D6;
                    s.inkSub = 0xE6FFC86B;
                    s.inkTime = 0xD9FFC86B;
                    // 药丸字走金（压压深红绸面）。
                    s.pillInk = 0xFFFFD98A;
                    s.pillInkSub = 0xE6FFD98A;
                    s.noteInk = 0xFF57150F;
                    s.noteInkSub = 0xD957150F;
                    // 洒金米纸 + 华诞红边。
                    s.notePaper = c(0xF3E5C8);
                    s.noteEdge = c(0xC0272D);
                    break;
                case "christmas":
                    s.fxOverlay = true;
                    s.inkTitle = 0xFFF2F7EE;
                    s.inkBody = 0xF2F2F7EE;
                    s.inkSub = 0xE6F2C979;
                    s.inkTime = 0xD9F2C979;
                    s.pillInk = 0xFFF2F7EE;
                    s.pillInkSub = 0xE6F2F7EE;
                    s.noteInk = 0xFF1E4030;
                    s.noteInkSub = 0xD91E4030;
                    // 奶油白纸 + 松绿边。
                    s.notePaper = c(0xF7F1E3);
                    s.noteEdge = c(0x2F6B4F);
                    break;
                default:
                    break;
            }
        }
    }

    static {
        // v1078 精修：24 节气景色逐节手工定值（深
        // 底单一规格，按季节与当节主色定，色对齐
        // 预览设计表）——drawTermScene 的天空/远
        // 近岭/地面全从这两值派生，逐节不同。
        for (Skin s : TERMS) {
            switch (s.id) {
                case "lichun":
                    s.sceneTop = c(0x1E3328);
                    s.sceneBottom = c(0x40604C);
                    break;
                case "yushui":
                    s.sceneTop = c(0x16283A);
                    s.sceneBottom = c(0x3A5E7E);
                    break;
                case "jingzhe":
                    s.sceneTop = c(0x331D1A);
                    s.sceneBottom = c(0x7A4438);
                    break;
                case "chunfen":
                    s.sceneTop = c(0x1E3320);
                    s.sceneBottom = c(0x4A7040);
                    break;
                case "qingmingt":
                    s.sceneTop = c(0x20301F);
                    s.sceneBottom = c(0x4C6647);
                    break;
                case "guyu":
                    s.sceneTop = c(0x2E1E2A);
                    s.sceneBottom = c(0x6E4458);
                    break;
                case "lixia":
                    s.sceneTop = c(0x14301C);
                    s.sceneBottom = c(0x356B3A);
                    break;
                case "xiaoman":
                    s.sceneTop = c(0x2E2410);
                    s.sceneBottom = c(0x77622A);
                    break;
                case "mangzhong":
                    s.sceneTop = c(0x2A2008);
                    s.sceneBottom = c(0x6E5516);
                    break;
                case "xiazhi":
                    s.sceneTop = c(0x0E2E24);
                    s.sceneBottom = c(0x2F6B50);
                    break;
                case "xiaoshu":
                    s.sceneTop = c(0x16304A);
                    s.sceneBottom = c(0x3E6E9E);
                    break;
                case "dashu":
                    s.sceneTop = c(0x38180A);
                    s.sceneBottom = c(0xA85A28);
                    break;
                case "liqiu":
                    s.sceneTop = c(0x2E1E0C);
                    s.sceneBottom = c(0x7A521C);
                    break;
                case "chushu":
                    s.sceneTop = c(0x232C3E);
                    s.sceneBottom = c(0x55688A);
                    break;
                case "bailu":
                    s.sceneTop = c(0x1E2E28);
                    s.sceneBottom = c(0x4E6E5E);
                    break;
                case "qiufen":
                    s.sceneTop = c(0x241A06);
                    s.sceneBottom = c(0x8A6A24);
                    break;
                case "hanlu":
                    s.sceneTop = c(0x2C1710);
                    s.sceneBottom = c(0x74402C);
                    break;
                case "shuangjiang":
                    s.sceneTop = c(0x2E1408);
                    s.sceneBottom = c(0x7E3E1C);
                    break;
                case "lidong":
                    s.sceneTop = c(0x2A2622);
                    s.sceneBottom = c(0x5C5044);
                    break;
                case "xiaoxue":
                    s.sceneTop = c(0x1E2E42);
                    s.sceneBottom = c(0x44607E);
                    break;
                case "dongzhi":
                    s.sceneTop = c(0x2C130C);
                    s.sceneBottom = c(0x743C26);
                    break;
                case "xiaohan":
                    s.sceneTop = c(0x1C2438);
                    s.sceneBottom = c(0x47587C);
                    break;
                case "dahan":
                    s.sceneTop = c(0x2A1A12);
                    s.sceneBottom = c(0x6E4230);
                    break;
                default:
                    break;
            }
        }
    }

    static {
        // v1065: 大雪便签精做（wei 点名本版先精做大
        // 雪）——冷白纸 + 雾蓝边，与大雪预览「雪压松
        // 枝」口径对齐：纸面走冷白、边框/压纹走雾蓝，
        // 压纹元素即表内 EL_PINE（松枝）。其余节气
        // 便签走模板缺省（主色染纸 + 主色边）。
        for (Skin s : TERMS) {
            if ("daxue".equals(s.id)) {
                s.notePaper = c(0xF2F6FA);
                s.noteEdge = c(0x7FA3C8);
                // 面板整幅换景（wei 点名）：青灰蓝雪
                // 夜整幅画（drawSnowScene：天/月/山/
                // 雪原/松一气呵成）+ 动态落雪。底色
                // 对比守总纲：深底配面板深色模式的
                // 浅字，白模式走提亮变体。
                s.sceneTop = c(0x1E3247);
                s.sceneBottom = c(0x33506E);
                s.dynamic = DYN_SNOW;
                // v1068（wei 看截图点「背景现在过于
                // 透明」）：面板底改实——panelAlpha
                // 由节气缺省 232 提到 250（近实底）。
                // v1069 数值定版（wei 点「背景改成不
                // 透明度80%」）：panelAlpha 改 204
                // （255×0.8），覆盖 v1068 的 250 口
                // 径；面板式识别结果卡同读此值、一
                // 并生效。其余面固定值不动。
                // v1070 定版（wei 点「那面板也不透
                // 明」）：panelAlpha 改 255 全不透
                // 实底，supersede v1069 的 80% 口
                // 径；面板式识别结果卡同读此值、一
                // 并实底。其余面固定值不动。
                s.panelAlpha = 255;
            }
        }
    }

    /** 全部皮肤 id（收藏页/手动皮解析共用）。 */
    public static Skin byId(String id) {
        if (id == null) {
            return null;
        }
        for (Skin s : FESTIVALS) {
            if (s.id.equals(id)) {
                return s;
            }
        }
        for (Skin s : TERMS) {
            if (s.id.equals(id)) {
                return s;
            }
        }
        return null;
    }

    static {
        // v1158 乙批：节气抽签 8 款升三级（预
        // 览 24-jie-qi-shi-shi-pi 定版）——景
        // 色/字色声明/便签纸面逐款按预览字色表
        // 落值：景渐变走预览构图语言色；主字=
        // inkTitle(FF)、正文=主字 F2、次字=
        // inkSub(E6)/inkTime(D9) 走当节次色；
        // 药丸字 pillInk 与预览药丸面配对（面
        // 色在 drawTermPill3 内按预览 J 值画，
        // 对比度离线复算：立春 7.3/雨水 6.7/
        // 芒种 6.8/小暑 6.6/立秋 5.2/寒露 6.6/
        // 冬至 10.5/小寒 7.6，全 ≥4.5）；便签
        // 纸面按预览纸名定值、便签墨走预览声明
        // （离线复算全 ≥9）。fxOverlay 恒 false
        // ——三级不带覆盖层（wei 分档定义收口）。
        for (Skin s : TERMS) {
            switch (s.id) {
                case "lichun":
                    s.sceneTop = c(0x0C2B26);
                    s.sceneBottom = c(0x17473A);
                    s.inkTitle = 0xFFF2F7EC;
                    s.inkBody = 0xF2F2F7EC;
                    s.inkSub = 0xE6A8D8A0;
                    s.inkTime = 0xD9A8D8A0;
                    s.pillInk = 0xFFF2F7EC;
                    s.pillInkSub = 0xE6F2F7EC;
                    s.noteInk = 0xFF24402E;
                    s.noteInkSub = 0xD924402E;
                    s.notePaper = c(0xDCE9C4);
                    s.noteEdge = c(0x4E7A52);
                    break;
                case "yushui":
                    s.sceneTop = c(0x16283C);
                    s.sceneBottom = c(0x274B66);
                    s.inkTitle = 0xFFEFF6FC;
                    s.inkBody = 0xF2EFF6FC;
                    s.inkSub = 0xE6A9CFE8;
                    s.inkTime = 0xD9A9CFE8;
                    s.pillInk = 0xFFEFF6FC;
                    s.pillInkSub = 0xE6EFF6FC;
                    s.noteInk = 0xFF22384C;
                    s.noteInkSub = 0xD922384C;
                    s.notePaper = c(0xCFE0EA);
                    s.noteEdge = c(0x4E7FA0);
                    break;
                case "mangzhong":
                    s.sceneTop = c(0x3A2A0E);
                    s.sceneBottom = c(0x123B2A);
                    s.inkTitle = 0xFFFFF6E0;
                    s.inkBody = 0xF2FFF6E0;
                    s.inkSub = 0xE6F2CE84;
                    s.inkTime = 0xD9F2CE84;
                    s.pillInk = 0xFFFFF6E0;
                    s.pillInkSub = 0xE6FFF6E0;
                    s.noteInk = 0xFF453210;
                    s.noteInkSub = 0xD9453210;
                    s.notePaper = c(0xEBD9A0);
                    s.noteEdge = c(0xA87B1F);
                    break;
                case "xiaoshu":
                    s.sceneTop = c(0x3D2430);
                    s.sceneBottom = c(0x6E3A44);
                    s.inkTitle = 0xFFFFF2EC;
                    s.inkBody = 0xF2FFF2EC;
                    s.inkSub = 0xE6F6C0AE;
                    s.inkTime = 0xD9F6C0AE;
                    s.pillInk = 0xFFFFF2EC;
                    s.pillInkSub = 0xE6FFF2EC;
                    s.noteInk = 0xFF4A2A30;
                    s.noteInkSub = 0xD94A2A30;
                    s.notePaper = c(0xF2D7D3);
                    s.noteEdge = c(0xA85A68);
                    break;
                case "liqiu":
                    s.sceneTop = c(0x24344E);
                    s.sceneBottom = c(0x4A5A78);
                    s.inkTitle = 0xFFF4F6FC;
                    s.inkBody = 0xF2F4F6FC;
                    s.inkSub = 0xE6F6D29A;
                    s.inkTime = 0xD9F6D29A;
                    s.pillInk = 0xFFF4F6FC;
                    s.pillInkSub = 0xE6F4F6FC;
                    s.noteInk = 0xFF333A2E;
                    s.noteInkSub = 0xD9333A2E;
                    s.notePaper = c(0xEFE6CC);
                    s.noteEdge = c(0xB5762C);
                    break;
                case "hanlu":
                    s.sceneTop = c(0x14263E);
                    s.sceneBottom = c(0x274B66);
                    s.inkTitle = 0xFFEFF4FC;
                    s.inkBody = 0xF2EFF4FC;
                    s.inkSub = 0xE6F2A88A;
                    s.inkTime = 0xD9F2A88A;
                    s.pillInk = 0xFFEFF4FC;
                    s.pillInkSub = 0xE6EFF4FC;
                    s.noteInk = 0xFF26384C;
                    s.noteInkSub = 0xD926384C;
                    s.notePaper = c(0xEDF1F2);
                    s.noteEdge = c(0x7A9AB0);
                    break;
                case "dongzhi":
                    s.sceneTop = c(0x141233);
                    s.sceneBottom = c(0x2A2456);
                    s.inkTitle = 0xFFF2F0FF;
                    s.inkBody = 0xF2F2F0FF;
                    s.inkSub = 0xE6F2B8C6;
                    s.inkTime = 0xD9F2B8C6;
                    s.pillInk = 0xFFF2F0FF;
                    s.pillInkSub = 0xE6F2F0FF;
                    s.noteInk = 0xFF2E2A4A;
                    s.noteInkSub = 0xD92E2A4A;
                    s.notePaper = c(0xCFC9E8);
                    s.noteEdge = c(0x5E548C);
                    break;
                case "xiaohan":
                    s.sceneTop = c(0x0F2438);
                    s.sceneBottom = c(0x1E4258);
                    s.inkTitle = 0xFFEEF6FC;
                    s.inkBody = 0xF2EEF6FC;
                    s.inkSub = 0xE6F2A8B8;
                    s.inkTime = 0xD9F2A8B8;
                    s.pillInk = 0xFFEEF6FC;
                    s.pillInkSub = 0xE6EEF6FC;
                    s.noteInk = 0xFF223A4A;
                    s.noteInkSub = 0xD9223A4A;
                    s.notePaper = c(0xEAF1F4);
                    s.noteEdge = c(0x4E6E8A);
                    break;
                default:
                    break;
            }
        }
    }

    private static Skin festById(String id) {
        for (Skin s : FESTIVALS) {
            if (s.id.equals(id)) {
                return s;
            }
        }
        return null;
    }

    private static Skin termById(String id) {
        for (Skin s : TERMS) {
            if (s.id.equals(id)) {
                return s;
            }
        }
        return null;
    }

    // ================= 日期引擎 =================

    private static Skin cached;
    private static String cacheKey;
    /** 当前日期驱动实例的锚键（"皮肤id@锚日dayNum"）：
     * 窗口身份——同一节的同一窗口恒同键、下个节锚日
     * 不同键不同。无窗口皮时为 null。 */
    private static String cachedInstanceKey;

    /** 当前生效皮肤（无则 null）。按日期缓存，跨日
     * 自动重算。无 Context 依赖：农历换算走 ICU、
     * 撤下/手动两键读 FeatureFlags 静态字段（双进
     * 程各自 load/广播维护）。
     * v1073 撤下标记：日期驱动实例的锚键命中
     * FeatureFlags.festSkinDismissed 时返回 null——
     * 本窗口内不再自动盖回（wei 08:03 退出法定版）。
     * v1083 优先级翻转（wei 点明）：手动皮（收藏点
     * 选）＞ 窗口自动皮 ＞ 普通皮肤——用户在收藏里
     * 点「使用」即刻上身、哪怕正处节日窗口（与定
     * 版⑯「用户一切换、皮肤就让位」的精神一致）；
     * 节日窗口在手动皮在场时不盖，手动皮撤下后本
     * 窗口自动皮不补盖（撤下走 dismiss 时锚标记照
     * 旧写本窗口实例键），下个节日窗口照常自动。 */
    public static synchronized Skin current() {
        Skin manual = manualSkin();
        if (manual != null) {
            return manual;
        }
        ensureComputed();
        if (cached != null && cachedInstanceKey != null
                && cachedInstanceKey.equals(
                        FeatureFlags.festSkinDismissed)) {
            return null;
        }
        return cached;
    }

    /** 当前窗口的实例键（切黑白时写撤下标记用）：日期
     * 驱动实例在场返回其锚键（已被撤下也返回——重复
     * 切换幂等），无窗口皮时返回 null。 */
    public static synchronized String currentInstanceKey() {
        ensureComputed();
        return cached == null ? null
                : cachedInstanceKey;
    }

    private static void ensureComputed() {
        Calendar now = Calendar.getInstance();
        String key = now.get(Calendar.YEAR) + "-"
                + (now.get(Calendar.MONTH) + 1) + "-"
                + now.get(Calendar.DAY_OF_MONTH);
        if (!key.equals(cacheKey)) {
            cacheKey = key;
            cached = compute(now);
        }
    }

    /** 强制清缓存（皮肤相关键变化后调用；其实缓存
     * key 含日期、跨日自动重算，这里只是让落点显
     * 式）。 */
    public static synchronized void invalidate() {
        cacheKey = null;
        cached = null;
        manualCacheKey = null;
    }

    public static boolean activeNow() {
        return current() != null;
    }

    /** 呼吸灯接管色：皮肤在场返回其 dot 色，否则 -1
     * （FeatureFlags.lightDotColorInt 的最优先一层；
     * 窗口一过自动回落用户自选色，存量值从不改动）。
     * v1111 回退期曾收窄为只有节日皮接管；v1124 通
     * 用皮回归后恢复 v1104 口径（见函数内注）。 */
    public static int dotColorOrMinus1() {
        // v1124: 通用皮同节日皮接管呼吸灯色（
        // v1104 定版口径：节日优先、其次通用、
        // 都没有回落用户自选色——即 effective()
        // 的 dot）；v1111 的「只有节日皮接管」
        // 是通用整线回退期的临时口径，随通用皮
        // 回归作废。
        // v1168: wei 定版——呼吸灯自定义颜色只
        // 在 1 级皮下生效：有效皮是 1 级（COMMON
        // 原六款，isTier1Common）时皮肤 dot 不
        // 接管、回 -1，由 lightDotColorInt 回落
        // 用户自选色（含变色 shift 与流转等既有
        // 口径）；有效皮是 2/3/4 级（节日/节气，
        // 及 v1159 新四款——虽在通用组展示、档
        // 位 2/3/4）维持接管不变。
        Skin s = effective();
        if (s == null || isTier1Common(s)) {
            return -1;
        }
        return s.dot;
    }

    private static Skin compute(Calendar now) {
        cachedInstanceKey = null;
        int y = now.get(Calendar.YEAR);
        int m = now.get(Calendar.MONTH) + 1;
        int d = now.get(Calendar.DAY_OF_MONTH);
        long today = dayNum(y, m, d);
        // 节日优先于节气（同日命中节日版，如清明）。
        Skin f = festivalFor(y, today);
        if (f != null) {
            return f;
        }
        return termFor(y, today);
    }

    private static Skin anchor(Skin s, long anchorDay) {
        if (s != null) {
            cachedInstanceKey = s.id + "@" + anchorDay;
        }
        return s;
    }

    private static long dayNum(int y, int m, int d) {
        // v1073: 改走 LocalDate 纪元日（与时区无关的
        // 绝对日序，差值与旧实现逐日一致），农历换
        // 算按它反推公历年月日、任何时区不差日。
        return java.time.LocalDate.of(y, m, d)
                .toEpochDay();
    }

    // ---------- 节日命中（窗口：单日节 ±1 天；春节
    // 窗口单列——除夕至正月十四春节、正月十五/十六
    // 元宵（正月十五本日与次日归元宵：春节窗口以元
    // 宵收尾、元宵 ±1 的尾巴落在十六） ----------

    private static Skin festivalFor(int y, long today) {
        // 1) 春节 / 元宵（农历锚：正月初一）。
        for (int yr = y - 1; yr <= y + 1; yr++) {
            long cny = cnyDayNum(yr);
            if (cny < 0) {
                continue;
            }
            if (today == cny + 14 || today == cny + 15) {
                return anchor(festById("yuanxiao"),
                        cny + 14);
            }
            if (today >= cny - 1 && today <= cny + 13) {
                return anchor(festById("spring"), cny);
            }
        }
        // 2) 农历单日节日 ±1 天。
        int[][] lunarFests = {{12, 8}, {5, 5}, {7, 7},
                {8, 15}, {9, 9}};
        String[] lunarIds = {"laba", "duanwu", "qixi",
                "zhongqiu", "chongyang"};
        for (int i = 0; i < lunarFests.length; i++) {
            long hit = lunarHitDay(today,
                    lunarFests[i][0], lunarFests[i][1]);
            if (hit >= 0) {
                return anchor(festById(lunarIds[i]), hit);
            }
        }
        // 3) 清明（节日版，与节气清明同日、节日优先）。
        for (int yr = y - 1; yr <= y + 1; yr++) {
            long qd = termDayNum("qingmingt", yr);
            if (qd >= 0 && Math.abs(today - qd) <= 1) {
                return anchor(festById("qingming"), qd);
            }
        }
        // 4) 公历固定日 ±1 天。
        int[][] fixed = {{1, 1}, {5, 1}, {6, 1}, {10, 1},
                {12, 25}};
        String[] fixedIds = {"newyear", "labour",
                "children", "national", "christmas"};
        for (int i = 0; i < fixed.length; i++) {
            for (int yr = y - 1; yr <= y + 1; yr++) {
                long fd = dayNum(yr, fixed[i][0],
                        fixed[i][1]);
                if (Math.abs(today - fd) <= 1) {
                    return anchor(festById(fixedIds[i]),
                            fd);
                }
            }
        }
        return null;
    }

    // ---------- 节气命中（寿星天文历简化式：
    // [Y×0.2422+C]−[Y/4]，21 世纪常数表；2024–2026
    // 三年逐节自查：72 项 66 项分毫不差、6 项差 1 天
    // （小寒/大寒/立春/雨水 2024 −1、雨水/冬至 2026
    // +1），全在 ±1 天窗口覆盖内） ----------

    private static final Object[][] TERM_CAL = {
        {"xiaohan", 1, 5.4055}, {"dahan", 1, 20.12},
        {"lichun", 2, 3.87}, {"yushui", 2, 18.73},
        {"jingzhe", 3, 5.63}, {"chunfen", 3, 20.646},
        {"qingmingt", 4, 4.81}, {"guyu", 4, 20.1},
        {"lixia", 5, 5.52}, {"xiaoman", 5, 21.04},
        {"mangzhong", 6, 5.678}, {"xiazhi", 6, 21.37},
        {"xiaoshu", 7, 7.108}, {"dashu", 7, 22.83},
        {"liqiu", 8, 7.5}, {"chushu", 8, 23.13},
        {"bailu", 9, 7.646}, {"qiufen", 9, 23.042},
        {"hanlu", 10, 8.318}, {"shuangjiang", 10, 23.438},
        {"lidong", 11, 7.438}, {"xiaoxue", 11, 22.36},
        {"daxue", 12, 7.18}, {"dongzhi", 12, 21.94},
    };

    private static long termDayNum(String id, int year) {
        for (Object[] def : TERM_CAL) {
            if (def[0].equals(id)) {
                int yy = year % 100;
                int day = (int) (yy * 0.2422
                        + (Double) def[2]) - (int) (yy / 4);
                return dayNum(year, (Integer) def[1],
                        day);
            }
        }
        return -1;
    }

    private static Skin termFor(int y, long today) {
        for (Object[] def : TERM_CAL) {
            String id = (String) def[0];
            for (int yr = y - 1; yr <= y + 1; yr++) {
                long td = termDayNum(id, yr);
                if (td >= 0
                        && Math.abs(today - td) <= 1) {
                    return anchor(termById(id), td);
                }
            }
        }
        return null;
    }

    // ---------- 农历换算（ICU ChineseCalendar） ----------

    /** 某公历日的农历 {月(0-based、正月=0), 日,
     * 闰(1/0)}；本地换算、不联网，失败返回 null。 */
    private static int[] lunarOf(long dayNumVal) {
        try {
            java.time.LocalDate ld = java.time.LocalDate
                    .ofEpochDay(dayNumVal);
            GregorianCalendar gc = new GregorianCalendar(
                    ld.getYear(), ld.getMonthValue() - 1,
                    ld.getDayOfMonth(), 12, 0, 0);
            android.icu.util.ChineseCalendar cc =
                    new android.icu.util.ChineseCalendar();
            cc.setTimeInMillis(gc.getTimeInMillis());
            return new int[]{
                    cc.get(android.icu.util.ChineseCalendar
                            .MONTH),
                    cc.get(android.icu.util.ChineseCalendar
                            .DAY_OF_MONTH),
                    cc.get(android.icu.util.ChineseCalendar
                            .IS_LEAP_MONTH)};
        } catch (Throwable t) {
            return null;
        }
    }

    /** 命中农历 (month1, day) 的锚日：today±1 三天里
     * 农历正好等于目标（非闰月）的那天，返回其
     * dayNum；不命中返回 -1。 */
    private static long lunarHitDay(long today, int month1,
            int day) {
        for (long dn = today - 1; dn <= today + 1; dn++) {
            int[] lu = lunarOf(dn);
            if (lu != null && lu[2] == 0
                    && lu[0] == month1 - 1 && lu[1] == day) {
                return dn;
            }
        }
        return -1;
    }

    private static final java.util.HashMap<Integer, Long>
            CNY_CACHE = new java.util.HashMap<>();

    /** 某公历年正月初一的 dayNum（扫 1/15–2/26 找农
     * 历正月初一、非闰）；找不到返回 -1。结果缓存。 */
    private static long cnyDayNum(int gregYear) {
        Long hit = CNY_CACHE.get(gregYear);
        if (hit != null) {
            return hit;
        }
        long found = -1;
        long from = dayNum(gregYear, 1, 15);
        long to = dayNum(gregYear, 2, 26);
        for (long dn = from; dn <= to; dn++) {
            int[] lu = lunarOf(dn);
            if (lu != null && lu[2] == 0 && lu[0] == 0
                    && lu[1] == 1) {
                found = dn;
                break;
            }
        }
        CNY_CACHE.put(gregYear, found);
        return found;
    }

    // ================= 收藏（v1080，定版⑮落地） =================

    /** 正式口径：收藏全解锁总闸——false = 按窗口
     * 逐套解锁（正式版写死此值）；wei 自用测试包在
     * 构建期副本里翻成 true（37 套直接全解锁），
     * 仓库源码恒 false、单点收口在本行。 */
    public static final boolean COLLECTION_ALL_UNLOCKED = false;

    /** 全部皮肤（节日 13 + 节气 24，收藏页枚举用）。 */
    public static Skin[] allSkins() {
        Skin[] out = new Skin[FESTIVALS.length
                + TERMS.length];
        System.arraycopy(FESTIVALS, 0, out, 0,
                FESTIVALS.length);
        System.arraycopy(TERMS, 0, out, FESTIVALS.length,
                TERMS.length);
        return out;
    }

    /** 今天（本地日期的 epoch day，与 dayNum 同口径）。 */
    public static long todayDayNum() {
        return java.time.LocalDate.now().toEpochDay();
    }

    private static long parseDayText(String s, long dflt) {
        if (s == null) {
            return dflt;
        }
        try {
            return Long.parseLong(s.trim());
        } catch (Throwable t) {
            return dflt;
        }
    }

    /** 收藏解锁纪元日：本机第一次跑到收藏口径的那
     * 天（epoch day，存 flymebobo_features 的
     * festCollectionEpoch 字符串键）。解锁只认纪元
     * 日之后结束的窗口——新装/新升级用户从空收藏
     * 开始，过的节逐套点亮（预览状态三口径）。纯
     * 本地按内置日期引擎算、无联网、无在线表。 */
    public static long collectionEpochDay(Context ctx) {
        try {
            android.content.SharedPreferences sp = ctx
                    .getSharedPreferences(
                            "flymebobo_features",
                            Context.MODE_PRIVATE);
            long v = parseDayText(sp.getString(
                    "festCollectionEpoch", ""), -1);
            if (v < 0) {
                v = todayDayNum();
                sp.edit().putString("festCollectionEpoch",
                        Long.toString(v)).commit();
            }
            return v;
        } catch (Throwable t) {
            return todayDayNum();
        }
    }

    // ---- 每套皮的窗口枚举（与命中引擎同公式：
    // 春节 [cny-1, cny+13]、元宵 [cny+14, cny+15]、
    // 余皆锚日 ±1；锚日来源与 festivalFor/termFor
    // 逐一对齐：农历单日节扫农历、清明（节）用节
    // 气清明锚、公历节用固定日、节气用寿星式） ----

    private static long[] fixedWindow(int year, int m,
            int d) {
        long a = dayNum(year, m, d);
        return new long[]{a - 1, a + 1, a};
    }

    private static long[] windowOfYear(Skin s, int year) {
        switch (s.id) {
            case "spring": {
                long cny = cnyDayNum(year);
                if (cny < 0) {
                    return null;
                }
                return new long[]{cny - 1, cny + 13, cny};
            }
            case "yuanxiao": {
                long cny = cnyDayNum(year);
                if (cny < 0) {
                    return null;
                }
                return new long[]{cny + 14, cny + 15,
                        cny + 14};
            }
            case "qingming": {
                long qd = termDayNum("qingmingt", year);
                if (qd < 0) {
                    return null;
                }
                return new long[]{qd - 1, qd + 1, qd};
            }
            case "newyear":
                return fixedWindow(year, 1, 1);
            case "labour":
                return fixedWindow(year, 5, 1);
            case "children":
                return fixedWindow(year, 6, 1);
            case "national":
                return fixedWindow(year, 10, 1);
            case "christmas":
                return fixedWindow(year, 12, 25);
            default: {
                long td = termDayNum(s.id, year);
                if (td < 0) {
                    return null;
                }
                return new long[]{td - 1, td + 1, td};
            }
        }
    }

    /** 农历单日节日的 {农历月, 农历日}（其余皮肤
     * 返回 null）：腊八/端午/七夕/中秋/重阳。 */
    private static int[] lunarFestMonthDay(String id) {
        switch (id) {
            case "laba":
                return new int[]{12, 8};
            case "duanwu":
                return new int[]{5, 5};
            case "qixi":
                return new int[]{7, 7};
            case "zhongqiu":
                return new int[]{8, 15};
            case "chongyang":
                return new int[]{9, 9};
            default:
                return null;
        }
    }

    /** 某套皮在 [fromDay, toDay] 附近的全部窗口
     * {start, end, anchor}（epoch day）。农历节日
     * 靠逐日扫农历找锚（ICU 本地换算、非闰月，
     * 与 lunarHitDay 同口径）；其余按年枚举公式
     * 窗口（年前后各放宽一年兜边界）。 */
    private static java.util.List<long[]> windowsNear(
            Skin s, long fromDay, long toDay) {
        java.util.List<long[]> out =
                new java.util.ArrayList<>();
        int[] md = lunarFestMonthDay(s.id);
        if (md != null) {
            for (long dn = fromDay - 2; dn <= toDay + 2;
                    dn++) {
                int[] lu = lunarOf(dn);
                if (lu != null && lu[2] == 0
                        && lu[0] == md[0] - 1
                        && lu[1] == md[1]) {
                    out.add(new long[]{dn - 1, dn + 1, dn});
                }
            }
            return out;
        }
        int y0 = java.time.LocalDate.ofEpochDay(fromDay)
                .getYear() - 1;
        int y1 = java.time.LocalDate.ofEpochDay(toDay)
                .getYear() + 1;
        for (int yr = y0; yr <= y1; yr++) {
            long[] w = windowOfYear(s, yr);
            if (w != null) {
                out.add(w);
            }
        }
        return out;
    }

    /** 收藏口径的单套窗口状态（相对 today）。 */
    public static final class CollectInfo {
        /** today 正落在本套窗口内。 */
        public boolean inWindow;
        /** 当前窗口起止（inWindow 时有效）。 */
        public long curStart = -1;
        public long curEnd = -1;
        /** 最近一次已结束窗口的结束日（无则 -1）。 */
        public long lastEnd = -1;
        /** 下一次解锁日 = 下一窗口结束日 + 1。 */
        public long nextUnlockDay = -1;
    }

    public static CollectInfo collectInfo(Skin s,
            long today) {
        CollectInfo ci = new CollectInfo();
        for (long[] w : windowsNear(s, today - 400,
                today + 400)) {
            if (today >= w[0] && today <= w[1]) {
                ci.inWindow = true;
                ci.curStart = w[0];
                ci.curEnd = w[1];
            } else if (w[1] < today && w[1] > ci.lastEnd) {
                ci.lastEnd = w[1];
            }
            if (w[1] >= today) {
                long u = w[1] + 1;
                if (ci.nextUnlockDay < 0
                        || u < ci.nextUnlockDay) {
                    ci.nextUnlockDay = u;
                }
            }
        }
        return ci;
    }

    /** 已解锁？（定版⑮：某套皮最近一次窗口结束、
     * 次日起解锁进收藏；正处窗口的算「进行中」、
     * 不算已解锁——预览状态一口径。正式口径还要
     * 那次窗口在收藏纪元日之后结束；自用全解锁走
     * COLLECTION_ALL_UNLOCKED 总闸。） */
    public static boolean isUnlocked(Skin s, long today,
            long epochDay) {
        if (COLLECTION_ALL_UNLOCKED) {
            return true;
        }
        CollectInfo ci = collectInfo(s, today);
        if (ci.inWindow) {
            return false;
        }
        return ci.lastEnd >= epochDay;
    }

    /** 已解锁套数（设置页收藏入口行计数用）。 */
    public static int unlockedCount(Context ctx) {
        long epoch = collectionEpochDay(ctx);
        long today = todayDayNum();
        int n = 0;
        for (Skin s : allSkins()) {
            if (isUnlocked(s, today, epoch)) {
                n++;
            }
        }
        return n;
    }

    /** 当前日期驱动窗口皮（收藏页「进行中」横幅
     * 用）：已被切黑白撤下的不算（没在身上）。无
     * 则 null。 */
    public static synchronized Skin windowSkin() {
        ensureComputed();
        if (cached == null || cachedInstanceKey == null) {
            return null;
        }
        if (cachedInstanceKey.equals(
                FeatureFlags.festSkinDismissed)) {
            return null;
        }
        return cached;
    }

    // ---- 手动皮（收藏里点「使用」启用的那套） ----

    private static String manualCacheKey;
    private static Skin manualCached;

    /** 当前生效的手动皮（无则 null）：读
     * FeatureFlags.festSkinManual/Day（收藏页写
     * 入、镜像 + 广播同步，皮肤键写入同口径）。
     * 死亡判定（v1083 收窄，wei 点明）：手动皮只
     * 被两个动作撤下——① 切一次黑/白（dismiss
     * 一并清这两键）；② 在收藏里点别的皮换穿
     * （键被新值覆盖）。v1080 的「启用日之后有节
     * 日窗口开过即已被盖掉」推导就此作废：节日
     * 窗口不再盖死手动皮。结果按（id|启用日|今
     * 天）缓存、跨日自动重算。 */
    public static synchronized Skin manualSkin() {
        String id = FeatureFlags.festSkinManual;
        if (id == null || id.length() == 0) {
            return null;
        }
        long today = todayDayNum();
        String key = id + "|"
                + FeatureFlags.festSkinManualDay + "|"
                + today;
        if (key.equals(manualCacheKey)) {
            return manualCached;
        }
        manualCacheKey = key;
        manualCached = computeManualSkin(id, today);
        return manualCached;
    }

    private static Skin computeManualSkin(String id,
            long today) {
        // v1083: 死亡判定已收窄到「清键」一件事（见
        // manualSkin 注释）——键还在、id 还认得，手
        // 动皮就活着，不再做任何日期推导。
        return byId(id);
    }

    /** 收藏页缩略：用皮肤本体整幅景画一帧静态图
     * （与 PanelBg 面板景同一分派：大雪雪夜景 /
     * 腊八粥景 / 其余精修景 + 当节皮边）。 */
    public static void drawSceneThumb(Canvas cv, Rect b,
            Skin skin, float density, Paint p) {
        if (skin == null || b.width() <= 0
                || b.height() <= 0) {
            return;
        }
        float radiusPx = 12f * density;
        int save = cv.save();
        Path clip = new Path();
        clip.addRoundRect(new RectF(b), radiusPx,
                radiusPx, Path.Direction.CW);
        cv.clipPath(clip);
        if (skin.common) {
            // v1124: 通用皮缩略走自己的景 + 边
            // （通用页列表用；与 PanelBg 同分派）。
            drawCommonScene(cv, b, radiusPx, skin,
                    density, p, 0L);
            drawCommonRim(cv, b, skin, radiusPx,
                    density, p);
        } else if (isDaxue(skin)) {
            drawSnowScene(cv, b, radiusPx, skin, false,
                    density, p, 0L, 1.0f);
            drawSnowRim(cv, b, skin, false, density, p,
                    true, true, radiusPx);
        } else if (isLaba(skin)) {
            drawLabaScene(cv, b, radiusPx, skin,
                    density, p, 0L);
            drawSkinRim(cv, b, skin, radiusPx, density,
                    p, true);
        } else {
            drawRefinedScene(cv, b, radiusPx, skin,
                    density, p, 0L);
            drawSkinRim(cv, b, skin, radiusPx, density,
                    p, true);
        }
        cv.restoreToCount(save);
    }

    // ================= 通用皮肤画家（v1124 自
    // v1104 定版逐值移植：340×620 设计坐标系，
    // cmX/cmY 按盒宽高映射、cmUs 取两轴小者；
    // 画法/色值/坐标与 v1104 交付版逐一一致，
    // 只做反编译变量名还原，不改一笔） =========

    private static float cmX(Rect b, float x) {
        return b.left + b.width() * x / 340f;
    }

    private static float cmY(Rect b, float y) {
        return b.top + b.height() * y / 620f;
    }

    private static float cmUs(Rect b) {
        return Math.min(b.width() / 340f,
                b.height() / 620f);
    }

    private static void cmGradient(Canvas cv, Rect b,
            Paint p, int top, int mid, int bottom,
            boolean diagonal) {
        p.setStyle(Paint.Style.FILL);
        if (mid != 0) {
            p.setShader(new LinearGradient(b.left,
                    b.top, diagonal ? b.right : b.left,
                    b.bottom, new int[]{top, mid,
                            bottom},
                    new float[]{0f, 0.55f, 1f},
                    Shader.TileMode.CLAMP));
        } else {
            p.setShader(new LinearGradient(b.left,
                    b.top, diagonal ? b.right : b.left,
                    b.bottom, top, bottom,
                    Shader.TileMode.CLAMP));
        }
        cv.drawRect(b, p);
        p.setShader(null);
    }

    private static void cmEllipse(Canvas cv, Rect b,
            Paint p, float cx, float cy, float rx,
            float ry, int color) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        cv.drawOval(new RectF(cmX(b, cx - rx),
                cmY(b, cy - ry), cmX(b, cx + rx),
                cmY(b, cy + ry)), p);
    }

    static void drawCommonScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long nowMs) {
        if (b.width() <= 0 || b.height() <= 0) {
            return;
        }
        int save = cv.save();
        Path clip = new Path();
        clip.addRoundRect(new RectF(b), radiusPx,
                radiusPx, Path.Direction.CW);
        cv.clipPath(clip);
        switch (skin.id) {
            case "yaoshi":
                drawObsidianScene(cv, b, skin, p,
                        nowMs);
                break;
            case "yuebai":
                drawMoonwhiteScene(cv, b, skin, p);
                break;
            case "qinglan":
                drawMistScene(cv, b, skin, p);
                break;
            case "shenhai":
                drawDeepseaScene(cv, b, skin, p,
                        nowMs);
                break;
            case "shuilian":
                drawLotusScene(cv, b, skin, p);
                break;
            case "zhulin":
                drawBambooScene(cv, b, skin, p);
                break;
            case "shuimo":
                drawInkScene(cv, b, skin, p);
                break;
            case "yingguang":
                drawGlowbayScene(cv, b, skin, p,
                        nowMs);
                break;
            case "caihong":
                drawRainbowScene(cv, b, skin, p,
                        nowMs);
                break;
            default:
                drawStarryScene(cv, b, skin, p,
                        nowMs);
                break;
        }
        cv.restoreToCount(save);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
    }

    /** 通用皮边（v1104 定版）：外线 = border 压
     * 235、内线 = frameIn 本色——皮自己的双线边，
     * 与景一起设计；原边框不另画（PanelBg 景支
     * 本就不描原边）。 */
    static void drawCommonRim(Canvas cv, Rect b,
            Skin skin, float radiusPx, float density,
            Paint p) {
        p.setStyle(Paint.Style.STROKE);
        float inset = 0.8f * density;
        p.setStrokeWidth(1.6f * density);
        p.setColor(withAlpha(skin.border, 235));
        RectF rf = new RectF(b.left + inset,
                b.top + inset, b.right - inset,
                b.bottom - inset);
        float r = Math.max(0f, radiusPx - inset);
        cv.drawRoundRect(rf, r, r, p);
        float inset2 = 2.6f * density;
        p.setStrokeWidth(1.0f * density);
        p.setColor(skin.frameIn);
        float r2 = Math.max(0f, radiusPx - inset2);
        cv.drawRoundRect(new RectF(b.left + inset2,
                b.top + inset2, b.right - inset2,
                b.bottom - inset2), r2, r2, p);
        p.setStyle(Paint.Style.FILL);
        // v1159: 竹林/彩虹两款自有边（竹节双线/
        // 虹彩流光环）在通用双线之上再叠一层皮
        // 味，水墨/荧光走上方通用双线（墨线/荧
        // 光描边由表内 border/frameIn 定色）。
        if ("zhulin".equals(skin.id)) {
            drawBambooRimAccent(cv, b, radiusPx,
                    density, p);
        } else if ("caihong".equals(skin.id)) {
            drawRainbowRim(cv, b, radiusPx, density,
                    p, System.currentTimeMillis());
        }
    }

    /** v1159 竹林听雨边饰：沿外线等距打竹节
     * 短横（节环意象、静态）+ 右上/左下两簇
     * 竹叶角饰。 */
    private static void drawBambooRimAccent(Canvas cv,
            Rect b, float radiusPx, float density,
            Paint p) {
        float inset = 0.8f * density;
        RectF rf = new RectF(b.left + inset,
                b.top + inset, b.right - inset,
                b.bottom - inset);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(2.4f * density);
        p.setColor(withAlpha(0xFFBFE3C8, 200));
        float tick = 5.5f * density;
        float stepX = Math.max(26f * density,
                rf.width() / 9f);
        for (float x = rf.left + stepX; x < rf.right
                - 4f * density; x += stepX) {
            cv.drawLine(x, rf.top - tick / 2, x,
                    rf.top + tick / 2, p);
            cv.drawLine(x, rf.bottom - tick / 2, x,
                    rf.bottom + tick / 2, p);
        }
        float stepY = Math.max(26f * density,
                rf.height() / 14f);
        for (float y = rf.top + stepY; y < rf.bottom
                - 4f * density; y += stepY) {
            cv.drawLine(rf.left - tick / 2, y,
                    rf.left + tick / 2, y, p);
            cv.drawLine(rf.right - tick / 2, y,
                    rf.right + tick / 2, y, p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
        float us = Math.min(b.width() / 340f,
                b.height() / 620f);
        drawElement(cv, b.right - 16f * us,
                b.top + 15f * us, 17f * us, EL_LEAF,
                withAlpha(0xFF9CCB8E, 220),
                withAlpha(0xFF5E9C6E, 220), p);
        drawElement(cv, b.left + 16f * us,
                b.bottom - 15f * us, 17f * us,
                EL_LEAF, withAlpha(0xFF9CCB8E, 200),
                withAlpha(0xFF5E9C6E, 200), p);
    }

    /** v1159 彩虹山峦边框特效：全周虹彩流光
     * 环——六段色相沿周长流动（时间相位驱动、
     * 与景内虹带同谱）+ 一层柔光宽描。 */
    private static void drawRainbowRim(Canvas cv,
            Rect b, float radiusPx, float density,
            Paint p, long nowMs) {
        float inset = 0.8f * density;
        RectF rf = new RectF(b.left + inset,
                b.top + inset, b.right - inset,
                b.bottom - inset);
        float r = Math.max(0f, radiusPx - inset);
        int[] hues = {0xFFE86A5E, 0xFFF2A65A,
                0xFFFFD166, 0xFF7FCB7F, 0xFF5EA8E8,
                0xFF9B7FE0};
        float per = 2f * (rf.width() + rf.height());
        if (per <= 0) {
            return;
        }
        float shift = (nowMs % 9000L) / 9000f * per;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        // 柔光宽描打底。
        p.setStrokeWidth(3.6f * density);
        for (int sgm = 0; sgm < 12; sgm++) {
            int col = hues[(sgm + (int) (shift
                    / (per / 12f))) % hues.length];
            drawRimSeg(cv, rf, r, per, p, col, 46,
                    sgm * per / 12f, per / 12f);
        }
        // 主环细描。
        p.setStrokeWidth(1.7f * density);
        for (int sgm = 0; sgm < 24; sgm++) {
            int col = hues[(sgm / 4 + (int) (shift
                    / (per / 24f))) % hues.length];
            drawRimSeg(cv, rf, r, per, p, col, 215,
                    sgm * per / 24f, per / 24f);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
    }

    /** 沿圆角矩形周长画一段弧线（s0 起、len
     * 长，单位 px）：四边直线 + 四角圆弧按周
     * 长分段近似（段界跨角时拆两笔）。 */
    private static void drawRimSeg(Canvas cv,
            RectF rf, float r, float per, Paint p,
            int color, int alpha, float s0,
            float len) {
        p.setColor(withAlpha(color, alpha));
        float w = rf.width();
        float h = rf.height();
        float straightX = Math.max(0f, w - 2 * r);
        float straightY = Math.max(0f, h - 2 * r);
        float arc = (float) (Math.PI / 2 * r);
        // 周长分段表：上边/右角/右边/下角/下边/
        // 左角/左边/上角。
        float[] segLen = {straightX, arc, straightY,
                arc, straightX, arc, straightY, arc};
        float acc = 0f;
        float end = s0 + len;
        for (int i = 0; i < 8 && acc < end; i++) {
            float segEnd = acc + segLen[i];
            float a = Math.max(s0, acc);
            float bq = Math.min(end, segEnd);
            if (bq > a) {
                drawRimSegPart(cv, rf, r, p, i,
                        a - acc, bq - acc, segLen[i],
                        straightX, straightY);
            }
            acc = segEnd;
        }
    }

    private static void drawRimSegPart(Canvas cv,
            RectF rf, float r, Paint p, int seg,
            float d0, float d1, float segLen,
            float straightX, float straightY) {
        switch (seg) {
            case 0: // 上边 →
                cv.drawLine(rf.left + r + d0, rf.top,
                        rf.left + r + d1, rf.top, p);
                break;
            case 2: // 右边 ↓
                cv.drawLine(rf.right, rf.top + r + d0,
                        rf.right, rf.top + r + d1, p);
                break;
            case 4: // 下边 ←
                cv.drawLine(rf.right - r - d0,
                        rf.bottom, rf.right - r - d1,
                        rf.bottom, p);
                break;
            case 6: // 左边 ↑
                cv.drawLine(rf.left,
                        rf.bottom - r - d0, rf.left,
                        rf.bottom - r - d1, p);
                break;
            default: {
                // 圆角：角度按弧长比例。
                float a0;
                float cxp;
                float cyp;
                if (seg == 1) {
                    cxp = rf.right - r;
                    cyp = rf.top + r;
                    a0 = -90f;
                } else if (seg == 3) {
                    cxp = rf.right - r;
                    cyp = rf.bottom - r;
                    a0 = 0f;
                } else if (seg == 5) {
                    cxp = rf.left + r;
                    cyp = rf.bottom - r;
                    a0 = 90f;
                } else {
                    cxp = rf.left + r;
                    cyp = rf.top + r;
                    a0 = 180f;
                }
                float sweep = segLen > 0
                        ? 90f * (d1 - d0) / segLen : 0f;
                float start = a0 + (segLen > 0
                        ? 90f * d0 / segLen : 0f);
                cv.drawArc(new RectF(cxp - r, cyp - r,
                        cxp + r, cyp + r), start,
                        sweep, false, p);
                break;
            }
        }
    }

    /** v1159 竹林听雨（二级·静态）：远竹 7 株
     * 雾里 + 近竹 5 株压边 + 雾层 2 + 叶簇 10 +
     * 斜雨 16（定格）+ 悬叶 4（定格半空）；上
     * 下压暗护字。全静态、无任何时间项。 */
    private static void drawBambooScene(Canvas cv,
            Rect b, Skin skin, Paint p) {
        float us = cmUs(b);
        cmGradient(cv, b, p, skin.sceneTop,
                0xFF1E4630, skin.sceneBottom, false);
        p.setStyle(Paint.Style.FILL);
        // 远竹 7 株（雾青、半透）。
        float[] farX = {34f, 82f, 128f, 172f, 216f,
                262f, 306f};
        for (float fx : farX) {
            p.setColor(withAlpha(0xFF8FC7A0, 62));
            cv.drawRoundRect(new RectF(cmX(b, fx - 3f),
                    cmY(b, -10f), cmX(b, fx + 3f),
                    cmY(b, 630f)), 3f * us, 3f * us, p);
            p.setColor(withAlpha(0xFF8FC7A0, 84));
            for (int j = 0; j < 4; j++) {
                float jy = 78f + j * 148f;
                cv.drawRect(cmX(b, fx - 3.8f),
                        cmY(b, jy), cmX(b, fx + 3.8f),
                        cmY(b, jy + 5f), p);
            }
        }
        // 雾层 2。
        cmEllipse(cv, b, p, 150f, 210f, 185f, 15f,
                withAlpha(0xFFDFF2E2, 20));
        cmEllipse(cv, b, p, 195f, 430f, 180f, 13f,
                withAlpha(0xFFDFF2E2, 16));
        // 近竹 5 株（两侧压边、深色实竿 + 节环）。
        float[] nearX = {10f, 44f, 296f, 330f, 168f};
        for (int i = 0; i < nearX.length; i++) {
            float fx = nearX[i];
            float alphaMul = i == 4 ? 0.45f : 1f;
            p.setColor(withAlpha(0xFF0D2A1A,
                    Math.round(235 * alphaMul)));
            cv.drawRoundRect(new RectF(cmX(b, fx - 5f),
                    cmY(b, -10f), cmX(b, fx + 5f),
                    cmY(b, 630f)), 5f * us, 5f * us, p);
            p.setColor(withAlpha(0xFF7FBF8E,
                    Math.round(150 * alphaMul)));
            for (int j = 0; j < 4; j++) {
                float jy = 92f + j * 140f
                        + (i % 2) * 34f;
                cv.drawRect(cmX(b, fx - 6f),
                        cmY(b, jy), cmX(b, fx + 6f),
                        cmY(b, jy + 6.5f), p);
            }
        }
        // 叶簇 10（竿侧小叶团、两档绿）。
        float[][] clusters = {{58f, 96f}, {282f, 130f},
                {36f, 300f}, {308f, 330f}, {66f, 470f},
                {272f, 500f}, {150f, 74f}, {196f, 560f},
                {96f, 580f}, {238f, 250f}};
        for (int i = 0; i < clusters.length; i++) {
            drawElement(cv, cmX(b, clusters[i][0]),
                    cmY(b, clusters[i][1]), 15f * us,
                    EL_LEAF, withAlpha(i % 2 == 0
                            ? 0xFF9CCB8E : 0xFF5E9C6E,
                            205), withAlpha(0xFF3E7C52,
                            205), p);
        }
        // 斜雨 16（定格斜丝、与竹向呼应）。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(1.15f * us);
        p.setColor(withAlpha(0xFFCFE8D8, 88));
        for (int i = 0; i < 16; i++) {
            float rx = 22f + (i * 83f) % 300f;
            float ry = 30f + (i * 137f) % 540f;
            cv.drawLine(cmX(b, rx + 4f), cmY(b, ry),
                    cmX(b, rx - 4f), cmY(b, ry + 17f),
                    p);
        }
        // 悬叶 4（定格半空）。
        float[][] floats = {{120f, 190f, 24f},
                {228f, 300f, -18f}, {88f, 390f, 40f},
                {262f, 428f, 12f}};
        for (float[] f : floats) {
            drawPetalShape(cv, cmX(b, f[0]),
                    cmY(b, f[1]), 13f * us, 7.5f * us,
                    f[2], 0xFF9CCB8E, 165, p);
        }
        // 上下压暗护字（渐变带）。
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(b.left,
                b.top, b.left, cmY(b, 96f),
                withAlpha(0xFF06130B, 105),
                withAlpha(0xFF06130B, 0),
                Shader.TileMode.CLAMP));
        cv.drawRect(b.left, b.top, b.right,
                cmY(b, 96f), p);
        p.setShader(new LinearGradient(b.left,
                cmY(b, 500f), b.left, b.bottom,
                withAlpha(0xFF06130B, 0),
                withAlpha(0xFF06130B, 120),
                Shader.TileMode.CLAMP));
        cv.drawRect(b.left, cmY(b, 500f), b.right,
                b.bottom, p);
        p.setShader(null);
    }

    /** v1159 水墨远山（二级·静态、浅底）：五
     * 重墨山 + 雾带 3 + 水纹 7 + 孤舟 1 + 归
     * 鸟 3 + 皴笔 9；大量留白。全静态。 */
    private static void drawInkScene(Canvas cv,
            Rect b, Skin skin, Paint p) {
        float us = cmUs(b);
        cmGradient(cv, b, p, skin.sceneTop,
                0xFFE9E2CF, skin.sceneBottom, false);
        p.setStyle(Paint.Style.FILL);
        // 五重远山（远淡近浓）。
        mistRidge(cv, b, p, 0xFFB4BCAF,
                new float[][]{{-20f, 268f},
                        {50f, 218f}, {110f, 252f},
                        {175f, 205f}, {240f, 246f},
                        {300f, 222f}, {360f, 254f}});
        mistRidge(cv, b, p, 0xFF9AA294,
                new float[][]{{-20f, 338f},
                        {55f, 284f}, {120f, 322f},
                        {185f, 276f}, {250f, 316f},
                        {310f, 290f}, {360f, 326f}});
        cmEllipse(cv, b, p, 170f, 352f, 180f, 11f,
                withAlpha(0xFFFFFFFF, 66));
        mistRidge(cv, b, p, 0xFF77816F,
                new float[][]{{-20f, 408f},
                        {60f, 352f}, {125f, 392f},
                        {190f, 344f}, {255f, 386f},
                        {315f, 358f}, {360f, 394f}});
        cmEllipse(cv, b, p, 150f, 424f, 170f, 10f,
                withAlpha(0xFFFFFFFF, 56));
        mistRidge(cv, b, p, 0xFF59624F,
                new float[][]{{-20f, 478f},
                        {65f, 424f}, {130f, 462f},
                        {195f, 416f}, {260f, 456f},
                        {318f, 430f}, {360f, 464f}});
        mistRidge(cv, b, p, 0xFF3E4638,
                new float[][]{{-20f, 548f},
                        {70f, 500f}, {140f, 534f},
                        {205f, 492f}, {270f, 530f},
                        {325f, 506f}, {360f, 538f}});
        cmEllipse(cv, b, p, 185f, 500f, 175f, 10f,
                withAlpha(0xFFFFFFFF, 44));
        // 皴笔 9（近山短斜笔）。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(1.3f * us);
        p.setColor(withAlpha(0xFF2E362A, 105));
        float[][] cun = {{86f, 522f}, {118f, 540f},
                {152f, 516f}, {222f, 512f},
                {252f, 544f}, {292f, 524f},
                {102f, 452f}, {238f, 442f},
                {306f, 462f}};
        for (float[] cq : cun) {
            cv.drawLine(cmX(b, cq[0]), cmY(b, cq[1]),
                    cmX(b, cq[0] + 9f),
                    cmY(b, cq[1] + 13f), p);
        }
        // 水纹 7（山下留白处短横）。
        p.setStrokeWidth(1.2f * us);
        p.setColor(withAlpha(0xFF7A8CA0, 130));
        float[][] water = {{52f, 566f, 26f},
                {104f, 584f, 34f}, {196f, 570f, 28f},
                {258f, 588f, 36f}, {150f, 600f, 24f},
                {292f, 556f, 22f}, {70f, 606f, 30f}};
        for (float[] wq : water) {
            cv.drawLine(cmX(b, wq[0]), cmY(b, wq[1]),
                    cmX(b, wq[0] + wq[2]),
                    cmY(b, wq[1]), p);
        }
        p.setStyle(Paint.Style.FILL);
        // 孤舟 1（近山脚下、墨色）。
        drawElement(cv, cmX(b, 108f), cmY(b, 548f),
                40f * us, EL_BOAT, 0xFF2E3A42,
                0xFF5A6B7A, p);
        // 归鸟 3（右上淡墨）。
        float[][] birds = {{252f, 92f, 13f},
                {282f, 116f, 10f}, {226f, 122f, 9f}};
        for (float[] bd : birds) {
            drawElement(cv, cmX(b, bd[0]),
                    cmY(b, bd[1]), bd[2] * us, EL_BIRD,
                    withAlpha(0xFF3E4A56, 165),
                    withAlpha(0xFF3E4A56, 165), p);
        }
    }

    /** v1159 荧光海湾（三级·动态）：湾体剪影
     * 2 + 水母 4 群（伞脉动/触须摆/浮沉）+ 浮
     * 游光点 30（闪烁上浮）+ 潮汐光纹 6（扩散
     * 环）+ 水面反光 10；约 65 图元/帧。动只
     * 走景自身——无覆盖层、无点击特效、边框
     * 静态（drawCommonRim 通用双线、荧光色）。 */
    private static void drawGlowbayScene(Canvas cv,
            Rect b, Skin skin, Paint p, long nowMs) {
        float us = cmUs(b);
        cmGradient(cv, b, p, skin.sceneTop,
                0xFF062A44, skin.sceneBottom, false);
        p.setStyle(Paint.Style.FILL);
        // 水面反光 10（顶部中央碎光、呼吸闪烁）。
        for (int i = 0; i < 10; i++) {
            float rx = 96f + fxSeed(i, 0.31f) * 148f;
            float ry = 26f + fxSeed(i, 0.77f) * 120f;
            float tw = 0.5f + 0.5f * (float) Math.sin(
                    nowMs / 1300.0 + i * 1.7f);
            p.setColor(withAlpha(0xFFBFF2FF,
                    Math.round(26f + 52f * tw)));
            cv.drawRect(cmX(b, rx), cmY(b, ry),
                    cmX(b, rx + 9f + fxSeed(i, 0.5f)
                            * 10f), cmY(b, ry + 1.6f), p);
        }
        // 浮游光点 30（闪烁 + 缓升回绕）。
        for (int i = 0; i < 30; i++) {
            float fx0 = fxSeed(i, 0.13f);
            float fy0 = fxSeed(i, 0.57f);
            float rise = ((nowMs / (26000f
                    + fxSeed(i, 0.9f) * 20000f)
                    + fy0) % 1f);
            float px = 14f + fx0 * 312f
                    + (float) Math.sin(nowMs / 2400.0
                            + i * 2.3f) * 5f;
            float py = 560f - rise * 520f;
            float tw = 0.5f + 0.5f * (float) Math.sin(
                    nowMs / (700.0 + (i % 5) * 160.0)
                            + i * 2.9f);
            int col = i % 3 == 0 ? 0xFF8AF2FF
                    : 0xFF3FE0D8;
            p.setColor(withAlpha(col,
                    Math.round(30f + 90f * tw)));
            cv.drawCircle(cmX(b, px), cmY(b, py),
                    (1.1f + fxSeed(i, 0.42f) * 1.3f)
                            * us, p);
        }
        // 潮汐光纹 6（底部扩散环、相位错开）。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.2f * us);
        for (int i = 0; i < 6; i++) {
            float ph = ((nowMs / 5200f + i / 6f)
                    % 1f);
            float cxp = 70f + (i % 3) * 100f;
            float cyp = 556f + (i / 3) * 34f;
            float rr = 8f + ph * 44f;
            p.setColor(withAlpha(0xFF3FE0D8,
                    Math.round(64f * (1f - ph))));
            cv.drawOval(new RectF(cmX(b, cxp - rr),
                    cmY(b, cyp - rr * 0.36f),
                    cmX(b, cxp + rr),
                    cmY(b, cyp + rr * 0.36f)), p);
        }
        p.setStyle(Paint.Style.FILL);
        // 水母 4 群（光晕 + drawJelly 本体：伞
        // 盖呼吸缩放近似脉动、触须自带摆）。
        float[][] jell = {{86f, 210f, 30f},
                {238f, 168f, 24f}, {168f, 330f, 34f},
                {276f, 400f, 22f}};
        int[] jcol = {0xFF8AF2FF, 0xFFFFB7E2,
                0xFF3FE0D8, 0xFFB7C8FF};
        for (int i = 0; i < jell.length; i++) {
            float bob = (float) Math.sin(
                    nowMs / (1700.0 + i * 260.0)
                            + i * 1.9f) * 9f;
            float pulse = 1f + 0.10f * (float) Math
                    .sin(nowMs / 950.0 + i * 2.4f);
            float jx = jell[i][0];
            float jy = jell[i][1] + bob;
            float jr = jell[i][2] * pulse;
            drawFxGlow(cv, cmX(b, jx), cmY(b, jy),
                    jr * 1.5f * us, jcol[i], 30, p);
            drawJelly(cv, b, p, jx, jy, jr, jr * 0.62f,
                    jcol[i], us, nowMs + i * 370L);
        }
        // 湾体剪影 2（左右礁石压边框景）。
        p.setColor(0xFF03121F);
        Path left = new Path();
        left.moveTo(cmX(b, -20f), cmY(b, 620f));
        left.lineTo(cmX(b, -20f), cmY(b, 452f));
        left.quadTo(cmX(b, 52f), cmY(b, 428f),
                cmX(b, 96f), cmY(b, 500f));
        left.quadTo(cmX(b, 118f), cmY(b, 560f),
                cmX(b, 92f), cmY(b, 620f));
        left.close();
        cv.drawPath(left, p);
        Path right = new Path();
        right.moveTo(cmX(b, 360f), cmY(b, 620f));
        right.lineTo(cmX(b, 360f), cmY(b, 470f));
        right.quadTo(cmX(b, 292f), cmY(b, 440f),
                cmX(b, 250f), cmY(b, 512f));
        right.quadTo(cmX(b, 228f), cmY(b, 566f),
                cmX(b, 252f), cmY(b, 620f));
        right.close();
        cv.drawPath(right, p);
        // 文字区压暗（顶/底渐变带、光源避字）。
        p.setShader(new LinearGradient(b.left,
                b.top, b.left, cmY(b, 88f),
                withAlpha(0xFF020D18, 96),
                withAlpha(0xFF020D18, 0),
                Shader.TileMode.CLAMP));
        cv.drawRect(b.left, b.top, b.right,
                cmY(b, 88f), p);
        p.setShader(new LinearGradient(b.left,
                cmY(b, 512f), b.left, b.bottom,
                withAlpha(0xFF020D18, 0),
                withAlpha(0xFF020D18, 110),
                Shader.TileMode.CLAMP));
        cv.drawRect(b.left, cmY(b, 512f), b.right,
                b.bottom, p);
        p.setShader(null);
    }

    // v1159 彩虹山峦入场锚（画家侧推断、同药
    // 丸绽放口径：两帧间隔 >1200ms 视为新一
    // 次出场，不改宿主任何时序）。
    private static long rainbowLastDrawMs;
    private static long rainbowShownAtMs;

    /** v1159 彩虹山峦（四级·全特效）：暮山 5
     * 层（入场逐层升起）+ 脊线高光 5 + 虹带 4
     * （沿脊流动、入场后段点亮）+ 云 7 + 光瀑
     * 12 + 瀑底雾 6 + 棱镜粒 24 + 星尘 18 +
     * 主光晕 1；景内约 88 图元/帧（覆盖层另
     * 账、合计约 102）。 */
    private static void drawRainbowScene(Canvas cv,
            Rect b, Skin skin, Paint p, long nowMs) {
        float us = cmUs(b);
        if (nowMs - rainbowLastDrawMs > 1200) {
            rainbowShownAtMs = nowMs;
        }
        rainbowLastDrawMs = nowMs;
        float enter = Math.min(1f,
                (nowMs - rainbowShownAtMs) / 1500f);
        cmGradient(cv, b, p, skin.sceneTop,
                0xFF3A2A5E, skin.sceneBottom, false);
        p.setStyle(Paint.Style.FILL);
        // 主光晕（中央垭口后）。
        drawFxGlow(cv, cmX(b, 176f), cmY(b, 300f),
                120f * us, 0xFFF2A65A,
                Math.round(40f * (0.4f + 0.6f
                        * enter)), p);
        // 云 7（暮色软云、缓漂）。
        float[][] clouds = {{70f, 110f, 66f, 13f},
                {238f, 84f, 78f, 15f}, {150f, 168f,
                        58f, 11f}, {292f, 196f, 52f,
                        10f}, {52f, 238f, 48f, 10f},
                {196f, 250f, 62f, 11f}, {110f, 300f,
                        44f, 9f}};
        for (int i = 0; i < clouds.length; i++) {
            float drift = (float) Math.sin(
                    nowMs / (6000.0 + i * 700.0)
                            + i * 1.3f) * 6f;
            cmEllipse(cv, b, p, clouds[i][0] + drift,
                    clouds[i][1], clouds[i][2],
                    clouds[i][3], withAlpha(i % 2 == 0
                            ? 0xFFFFD9C2 : 0xFFD9C2F2,
                            34));
        }
        // 暮山 5 层（入场远→近逐层升起）+ 脊
        // 线高光。
        int[] ridgeCol = {0xFF6E5A9E, 0xFF5E4A8C,
                0xFF4E3A78, 0xFF3E2C60, 0xFF2E2148};
        float[][][] ridges = {
                {{-20f, 330f}, {50f, 282f},
                        {115f, 318f}, {180f, 272f},
                        {245f, 310f}, {305f, 286f},
                        {360f, 322f}},
                {{-20f, 388f}, {55f, 336f},
                        {120f, 374f}, {185f, 330f},
                        {250f, 368f}, {310f, 342f},
                        {360f, 380f}},
                {{-20f, 446f}, {60f, 396f},
                        {125f, 432f}, {190f, 388f},
                        {255f, 426f}, {315f, 400f},
                        {360f, 438f}},
                {{-20f, 504f}, {65f, 456f},
                        {130f, 490f}, {195f, 448f},
                        {260f, 484f}, {318f, 460f},
                        {360f, 496f}},
                {{-20f, 562f}, {70f, 518f},
                        {135f, 548f}, {200f, 510f},
                        {265f, 544f}, {320f, 522f},
                        {360f, 554f}}};
        for (int li = 0; li < ridges.length; li++) {
            float lp = Math.min(1f, Math.max(0f,
                    enter * 1.5f - li * 0.13f));
            float ease = 1f - (1f - lp) * (1f - lp)
                    * (1f - lp);
            float offY = (1f - ease) * 46f;
            float[][] pts = new float[ridges[li]
                    .length][2];
            for (int pi = 0; pi < pts.length; pi++) {
                pts[pi][0] = ridges[li][pi][0];
                pts[pi][1] = ridges[li][pi][1] + offY;
            }
            mistRidge(cv, b, p, ridgeCol[li], pts);
            // 脊线高光（沿脊顶一线暖光）。
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(1.4f * us);
            p.setColor(withAlpha(0xFFFFD9A0,
                    Math.round(120f * ease)));
            Path hl = new Path();
            hl.moveTo(cmX(b, pts[0][0]),
                    cmY(b, pts[0][1]));
            for (int pi = 1; pi < pts.length; pi++) {
                hl.lineTo(cmX(b, pts[pi][0]),
                        cmY(b, pts[pi][1]));
            }
            cv.drawPath(hl, p);
            p.setStyle(Paint.Style.FILL);
        }
        // 虹带 4（沿脊流动的虹彩弧带、入场后
        // 段点亮）。
        float bandOn = Math.min(1f, Math.max(0f,
                enter * 1.7f - 0.55f));
        if (bandOn > 0f) {
            int[] hues = {0xFFE86A5E, 0xFFF2A65A,
                    0xFFFFD166, 0xFF7FCB7F,
                    0xFF5EA8E8, 0xFF9B7FE0};
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            for (int band = 0; band < 4; band++) {
                float by = 356f + band * 52f;
                float flow = (float) ((nowMs / (3400.0
                        + band * 500.0) + band * 0.37)
                        % 1.0);
                p.setStrokeWidth(3.2f * us);
                for (int sgm = 0; sgm < 5; sgm++) {
                    float sx = -20f + ((flow + sgm
                            / 5f) % 1f) * 400f;
                    int col = hues[(sgm + band * 2)
                            % hues.length];
                    p.setColor(withAlpha(col,
                            Math.round(120f * bandOn)));
                    cv.drawLine(cmX(b, sx),
                            cmY(b, by + (float) Math.sin(
                                    sx / 58f + band) * 7f),
                            cmX(b, sx + 62f),
                            cmY(b, by + (float) Math.sin(
                                    (sx + 62f) / 58f
                                            + band) * 7f),
                            p);
                }
            }
            p.setStyle(Paint.Style.FILL);
        }
        // 光瀑 12（中央垭口垂落的光丝）。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(1.1f * us);
        for (int i = 0; i < 12; i++) {
            float sx = 148f + i * 5.2f;
            float len = 60f + fxSeed(i, 0.61f) * 90f;
            float sway = (float) Math.sin(
                    nowMs / 1800.0 + i * 0.9f) * 3f;
            int col = i % 3 == 0 ? 0xFFFFD166
                    : (i % 3 == 1 ? 0xFFF2A65A
                            : 0xFF9B7FE0);
            p.setColor(withAlpha(col, Math.round(
                    66f * bandOn + 14f)));
            cv.drawLine(cmX(b, sx), cmY(b, 402f),
                    cmX(b, sx + sway),
                    cmY(b, 402f + len), p);
        }
        p.setStyle(Paint.Style.FILL);
        // 瀑底雾 6。
        for (int i = 0; i < 6; i++) {
            cmEllipse(cv, b, p, 118f + i * 24f,
                    520f + (i % 2) * 16f, 30f, 8f,
                    withAlpha(0xFFE8DFF5, 26));
        }
        // 棱镜粒 24 + 星尘 18（种子定籽、闪烁）。
        int[] hues2 = {0xFFE86A5E, 0xFFF2A65A,
                0xFFFFD166, 0xFF7FCB7F, 0xFF5EA8E8,
                0xFF9B7FE0};
        for (int i = 0; i < 24; i++) {
            float px = 16f + fxSeed(i, 0.23f) * 308f;
            float py = 30f + fxSeed(i, 0.71f) * 520f;
            float tw = 0.5f + 0.5f * (float) Math.sin(
                    nowMs / (800.0 + (i % 4) * 190.0)
                            + i * 2.7f);
            p.setColor(withAlpha(hues2[i % 6],
                    Math.round(36f + 100f * tw)));
            cv.drawCircle(cmX(b, px), cmY(b, py),
                    (1.2f + fxSeed(i, 0.37f) * 1.4f)
                            * us, p);
        }
        for (int i = 0; i < 18; i++) {
            float px = 12f + fxSeed(i, 0.83f) * 316f;
            float py = 20f + fxSeed(i, 0.29f) * 380f;
            float tw = 0.5f + 0.5f * (float) Math.sin(
                    nowMs / (1000.0 + (i % 3) * 240.0)
                            + i * 3.9f);
            p.setColor(withAlpha(0xFFFFF3D6,
                    Math.round(30f + 80f * tw)));
            cv.drawCircle(cmX(b, px), cmY(b, py),
                    0.95f * us, p);
        }
    }

    /** 曜石：深黑矿脉——对角深底 + 两团抛光微光
     * + 金/银矿脉斜线 + 呼吸微光的菱形矿晶。 */
    private static void drawObsidianScene(Canvas cv,
            Rect b, Skin skin, Paint p, long nowMs) {
        float us = cmUs(b);
        cmGradient(cv, b, p, skin.sceneTop,
                0xFF0B0B10, skin.sceneBottom, true);
        cmEllipse(cv, b, p, 70f, 60f, 190f, 120f,
                withAlpha(0xFFFFFFFF, 14));
        cmEllipse(cv, b, p, 300f, 560f, 170f, 110f,
                withAlpha(0xFF8E7CC3, 13));
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(withAlpha(0xFFD4AF69, 191));
        p.setStrokeWidth(2.5f * us);
        cv.drawLine(cmX(b, -20f), cmY(b, 470f),
                cmX(b, 360f), cmY(b, 300f), p);
        p.setColor(withAlpha(0xFFC9CDD6, 89));
        p.setStrokeWidth(1.0f * us);
        cv.drawLine(cmX(b, -20f), cmY(b, 500f),
                cmX(b, 360f), cmY(b, 336f), p);
        p.setColor(withAlpha(0xFFC9CDD6, 36));
        cv.drawLine(cmX(b, 40f), cmY(b, 620f),
                cmX(b, 300f), cmY(b, -20f), p);
        p.setColor(withAlpha(0xFFD4AF69, 102));
        p.setStrokeWidth(1.2f * us);
        cv.drawLine(cmX(b, 96f), cmY(b, 620f),
                cmX(b, 330f), cmY(b, 60f), p);
        int pulse = Math.round((float) (
                Math.sin(nowMs / 1400.0) * 0.22f
                        + 0.78f) * 235f);
        drawElement(cv, cmX(b, 258f), cmY(b, 128f),
                us * 15f, EL_STAR,
                withAlpha(0xFFE7C987, pulse),
                withAlpha(0xFFE7C987, pulse), p);
        drawElement(cv, cmX(b, 70f), cmY(b, 300f),
                us * 11f, EL_STAR,
                withAlpha(0xFFE7C987, pulse * 3 / 4),
                withAlpha(0xFFE7C987, pulse * 3 / 4),
                p);
        drawElement(cv, cmX(b, 292f), cmY(b, 442f),
                us * 12.5f, EL_STAR,
                withAlpha(0xFFE7C987, pulse * 5 / 6),
                withAlpha(0xFFE7C987, pulse * 5 / 6),
                p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(0xFFC9CDD6, 128));
        float[][] dots = {{130f, 180f}, {205f, 90f},
                {52f, 420f}, {238f, 540f}};
        for (float[] d : dots) {
            cv.drawCircle(cmX(b, d[0]), cmY(b, d[1]),
                    1.8f * us, p);
        }
    }

    /** 月白：皎白月 + 银灰薄云层。 */
    private static void drawMoonwhiteScene(Canvas cv,
            Rect b, Skin skin, Paint p) {
        float us = cmUs(b);
        cmGradient(cv, b, p, skin.sceneTop,
                0xFFEDF0F5, skin.sceneBottom, false);
        float mx = cmX(b, 272f);
        float my = cmY(b, 86f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(0xFFFFFFFF, 140));
        cv.drawCircle(mx, my, b.width() * 66f / 340f,
                p);
        p.setColor(0xFFFDFEFF);
        cv.drawCircle(mx, my, b.width() * 46f / 340f,
                p);
        p.setColor(0xFFE3E9F1);
        cv.drawCircle(cmX(b, 258f), cmY(b, 74f),
                7f * us, p);
        cv.drawCircle(cmX(b, 286f), cmY(b, 98f),
                5f * us, p);
        p.setColor(0xFFE8EDF4);
        cv.drawCircle(cmX(b, 278f), cmY(b, 66f),
                3.5f * us, p);
        cmEllipse(cv, b, p, 80f, 170f, 130f, 17f,
                withAlpha(0xFFFFFFFF, 166));
        cmEllipse(cv, b, p, 230f, 212f, 150f, 15f,
                withAlpha(0xFFFFFFFF, 128));
        cmEllipse(cv, b, p, 120f, 330f, 160f, 12f,
                withAlpha(0xFFD8DFEA, 128));
        cmEllipse(cv, b, p, 60f, 420f, 140f, 16f,
                withAlpha(0xFFFFFFFF, 115));
        cmEllipse(cv, b, p, 250f, 470f, 130f, 14f,
                withAlpha(0xFFFFFFFF, 102));
        cmEllipse(cv, b, p, 220f, 560f, 170f, 16f,
                withAlpha(0xFFD8DFEA, 140));
        p.setColor(withAlpha(0xFFAEB9C9, 200));
        float[][] dots = {{52f, 70f}, {140f, 120f},
                {36f, 250f}, {310f, 300f}, {90f, 520f}};
        for (float[] d : dots) {
            cv.drawCircle(cmX(b, d[0]), cmY(b, d[1]),
                    1.8f * us, p);
        }
        drawElement(cv, cmX(b, 196f), cmY(b, 40f),
                us * 12f, EL_STAR, 0xFFC3CEDD,
                0xFFC3CEDD, p);
    }

    /** 青岚：四层青山 + 雾带 + 远山孤阳 + 归鸟。 */
    private static void drawMistScene(Canvas cv,
            Rect b, Skin skin, Paint p) {
        float us = cmUs(b);
        cmGradient(cv, b, p, skin.sceneTop, 0,
                skin.sceneBottom, false);
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(0xFFFFF6DC, 89));
        cv.drawCircle(cmX(b, 66f), cmY(b, 84f),
                46f * us, p);
        p.setColor(withAlpha(0xFFFFF6DC, 230));
        cv.drawCircle(cmX(b, 66f), cmY(b, 84f),
                30f * us, p);
        mistRidge(cv, b, p, 0xFF4E6858,
                new float[][]{{-20f, 215f},
                        {40f, 150f}, {95f, 188f},
                        {150f, 122f}, {205f, 172f},
                        {260f, 136f}, {315f, 182f},
                        {360f, 150f}});
        mistRidge(cv, b, p, 0xFF3E5C48,
                new float[][]{{-20f, 300f},
                        {50f, 238f}, {110f, 278f},
                        {170f, 218f}, {230f, 268f},
                        {290f, 228f}, {360f, 272f}});
        cmEllipse(cv, b, p, 170f, 300f, 175f, 13f,
                withAlpha(0xFFFFFFFF, 24));
        mistRidge(cv, b, p, 0xFF2F4C3B,
                new float[][]{{-20f, 402f},
                        {60f, 332f}, {120f, 378f},
                        {185f, 322f}, {245f, 368f},
                        {305f, 338f}, {360f, 382f}});
        cmEllipse(cv, b, p, 150f, 408f, 165f, 12f,
                withAlpha(0xFFFFFFFF, 22));
        mistRidge(cv, b, p, 0xFF2A4434,
                new float[][]{{-20f, 508f},
                        {55f, 448f}, {115f, 488f},
                        {175f, 438f}, {240f, 482f},
                        {300f, 452f}, {360f, 492f}});
        cmEllipse(cv, b, p, 180f, 512f, 170f, 11f,
                withAlpha(0xFFFFFFFF, 20));
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(1.6f * us);
        p.setColor(0xFF274435);
        mistBird(cv, b, p, 238f, 96f, us);
        mistBird(cv, b, p, 262f, 116f, us * 0.8f);
        p.setStyle(Paint.Style.FILL);
    }

    private static void mistRidge(Canvas cv, Rect b,
            Paint p, int color, float[][] pts) {
        Path path = new Path();
        path.moveTo(cmX(b, pts[0][0]),
                cmY(b, pts[0][1]));
        for (int i = 1; i < pts.length; i++) {
            path.lineTo(cmX(b, pts[i][0]),
                    cmY(b, pts[i][1]));
        }
        path.lineTo(cmX(b, 360f), cmY(b, 620f));
        path.lineTo(cmX(b, -20f), cmY(b, 620f));
        path.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        cv.drawPath(path, p);
    }

    private static void mistBird(Canvas cv, Rect b,
            Paint p, float x, float y, float us) {
        Path path = new Path();
        float cx = cmX(b, x);
        float cy = cmY(b, y);
        float w = us * 8f;
        path.moveTo(cx - w, cy);
        float half = w / 2f;
        float top = cy - 0.62f * w;
        path.quadTo(cx - half, top, cx, cy);
        path.quadTo(cx + half, top, cx + w, cy);
        cv.drawPath(path, p);
    }

    /** 深海：三道光柱 + 浮游点 + 上升气泡 + 两只
     * 水母（触手随时间轻摆）。 */
    private static void drawDeepseaScene(Canvas cv,
            Rect b, Skin skin, Paint p, long nowMs) {
        float us = cmUs(b);
        cmGradient(cv, b, p, skin.sceneTop,
                0xFF072A47, skin.sceneBottom, false);
        p.setStyle(Paint.Style.FILL);
        int[] shaftA = {10, 13, 10};
        float[][][] shafts = {
                {{55f, 0f}, {105f, 0f}, {185f, 620f},
                        {95f, 620f}},
                {{150f, 0f}, {182f, 0f}, {295f, 620f},
                        {228f, 620f}},
                {{238f, 0f}, {264f, 0f}, {352f, 430f},
                        {322f, 430f}}};
        for (int i = 0; i < 3; i++) {
            Path path = new Path();
            path.moveTo(cmX(b, shafts[i][0][0]),
                    cmY(b, shafts[i][0][1]));
            for (int k = 1; k < shafts[i].length;
                    k++) {
                path.lineTo(cmX(b, shafts[i][k][0]),
                        cmY(b, shafts[i][k][1]));
            }
            path.close();
            p.setColor(withAlpha(0xFF9ADFE8,
                    shaftA[i]));
            cv.drawPath(path, p);
        }
        p.setColor(withAlpha(0xFF9ADFE8, 128));
        float[][] dots = {{40f, 120f}, {150f, 80f},
                {300f, 150f}, {220f, 420f},
                {120f, 300f}, {316f, 520f}};
        for (float[] d : dots) {
            cv.drawCircle(cmX(b, d[0]), cmY(b, d[1]),
                    1.7f * us, p);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.2f * us);
        p.setColor(withAlpha(0xFFBFEAF2, 200));
        float[][] bubbles = {{70f, 470f, 5f},
                {88f, 420f, 3.4f}, {60f, 380f, 2.4f},
                {262f, 330f, 4.4f}, {278f, 285f, 2.8f},
                {180f, 180f, 3f}, {196f, 140f, 2f}};
        for (int i = 0; i < bubbles.length; i++) {
            float rise = ((nowMs / 100f + i * 47f)
                    % 120f) * us * 0.45f;
            cv.drawCircle(cmX(b, bubbles[i][0]),
                    cmY(b, bubbles[i][1]) - rise,
                    bubbles[i][2] * us, p);
        }
        drawJelly(cv, b, p, 122f, 528f, 26f, 16f,
                0xFF7FD8E8, us, nowMs);
        drawJelly(cv, b, p, 255f, 566f, 17f, 11f,
                0xFFF2A7C3, us, nowMs + 700);
        p.setStyle(Paint.Style.FILL);
    }

    private static void drawJelly(Canvas cv, Rect b,
            Paint p, float x, float y, float rw,
            float rh, int color, float us,
            long nowMs) {
        float cx = cmX(b, x);
        float cy = cmY(b, y);
        float w = b.width() * rw / 340f;
        float h = b.height() * rh / 620f;
        RectF rf = new RectF(cx - w, cy - h,
                cx + w, cy + h);
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(color, 110));
        Path path = new Path();
        path.moveTo(cx - w, cy);
        path.arcTo(rf, 180f, 180f, false);
        path.close();
        cv.drawPath(path, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.3f * us);
        p.setColor(withAlpha(color, 170));
        cv.drawArc(rf, 180f, 180f, false, p);
        float sway = (float) Math.sin(nowMs / 900.0)
                * 2.2f * us;
        for (int i = -1; i <= 1; i++) {
            float tx = cx + i * w * 0.55f;
            Path t = new Path();
            t.moveTo(tx, cy + 0.15f * h);
            t.quadTo(tx + sway, cy + 1.5f * h,
                    tx + 0.4f * sway, cy + 2.7f * h);
            cv.drawPath(t, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** 睡莲：莫奈池塘——对角水光 + 波光短线 +
     * 莲叶层 + 三朵莲。 */
    private static void drawLotusScene(Canvas cv,
            Rect b, Skin skin, Paint p) {
        float us = cmUs(b);
        cmGradient(cv, b, p, skin.sceneTop,
                0xFF38604F, skin.sceneBottom, true);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(3f * us);
        p.setColor(withAlpha(0xFFFFFFFF, 89));
        float[][] ripples = {{30f, 120f, 80f, 120f},
                {140f, 120f, 205f, 120f},
                {250f, 120f, 300f, 120f},
                {60f, 300f, 120f, 300f},
                {190f, 300f, 250f, 300f}};
        for (float[] r : ripples) {
            cv.drawLine(cmX(b, r[0]), cmY(b, r[1]),
                    cmX(b, r[2]), cmY(b, r[3]), p);
        }
        float[][] leaves = {{70f, 220f, 42f, 15f},
                {238f, 262f, 52f, 18f},
                {140f, 392f, 46f, 16f},
                {282f, 452f, 40f, 14f},
                {66f, 520f, 50f, 17f},
                {196f, 566f, 36f, 12f}};
        for (float[] lf : leaves) {
            cmEllipse(cv, b, p, lf[0], lf[1], lf[2],
                    lf[3], withAlpha(0xFF4E7D5F, 235));
        }
        float[][] leaves2 = {{176f, 196f, 34f, 11f},
                {96f, 316f, 34f, 11f},
                {252f, 356f, 34f, 11f}};
        for (float[] lf : leaves2) {
            cmEllipse(cv, b, p, lf[0], lf[1], lf[2],
                    lf[3], withAlpha(0xFF63936F, 235));
        }
        lotusFlower(cv, b, p, 120f, 243f, us,
                0xFFF6C6D8, 0xFFFDF3F6);
        lotusFlower(cv, b, p, 262f, 420f, us,
                0xFFF6C6D8, 0xFFFDF3F6);
        lotusFlower(cv, b, p, 52f, 432f, us * 0.85f,
                0xFFFDF3F6, 0xFFF6C6D8);
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(0xFFFFFFFF, 128));
        float[][] dots = {{300f, 90f}, {40f, 80f},
                {180f, 60f}};
        for (float[] d : dots) {
            cv.drawCircle(cmX(b, d[0]), cmY(b, d[1]),
                    1.8f * us, p);
        }
    }

    private static void lotusFlower(Canvas cv,
            Rect b, Paint p, float x, float y,
            float us, int c1, int c2) {
        drawElement(cv, cmX(b, x), cmY(b, y),
                us * 38f, EL_LOTUS, c1, c2, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFF5C95E);
        cv.drawCircle(cmX(b, x), cmY(b, y) + 3f * us,
                us * 2.6f, p);
    }

    /** 星夜：斜淌银河 + 闪星 + 弯月 + 远山剪影。 */
    private static void drawStarryScene(Canvas cv,
            Rect b, Skin skin, Paint p, long nowMs) {
        float us = cmUs(b);
        cmGradient(cv, b, p, skin.sceneTop,
                0xFF0D1440, skin.sceneBottom, false);
        int save = cv.save();
        cv.translate(cmX(b, 170f), cmY(b, 260f));
        cv.rotate(24f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(0xFFC9D6F5, 18));
        cv.drawOval(new RectF(-b.width() * 0.88f,
                -b.height() * 0.084f, b.width() * 0.88f,
                b.height() * 0.084f), p);
        p.setColor(withAlpha(0xFFC9D6F5, 20));
        cv.drawOval(new RectF(-b.width() * 0.88f,
                -b.height() * 0.042f, b.width() * 0.88f,
                b.height() * 0.042f), p);
        cv.restoreToCount(save);
        float[][] stars = {{40f, 60f, 0.9f, 1.6f},
                {120f, 140f, 0.6f, 1.2f},
                {210f, 80f, 1f, 1.8f},
                {300f, 180f, 0.7f, 1.3f},
                {70f, 240f, 0.5f, 1.1f},
                {160f, 300f, 0.8f, 1.4f},
                {330f, 320f, 0.6f, 1.2f},
                {90f, 420f, 0.7f, 1.3f},
                {230f, 470f, 0.5f, 1.1f},
                {300f, 540f, 0.8f, 1.4f},
                {150f, 520f, 0.6f, 1.2f},
                {30f, 560f, 0.7f, 1.3f},
                {260f, 120f, 0.55f, 1.1f},
                {190f, 200f, 0.65f, 1.2f}};
        for (int i = 0; i < stars.length; i++) {
            float tw = (float) (Math.sin(
                    nowMs / 1100.0 + i * 1.7) * 0.3f
                    + 0.7f);
            p.setColor(withAlpha(0xFFE8EEFC,
                    Math.round(stars[i][2] * 255f
                            * tw)));
            cv.drawCircle(cmX(b, stars[i][0]),
                    cmY(b, stars[i][1]),
                    stars[i][3] * us, p);
        }
        drawElement(cv, cmX(b, 96f), cmY(b, 176f),
                us * 17f, EL_STAR, 0xFFFFFFFF,
                0xFFFFFFFF, p);
        drawElement(cv, cmX(b, 252f), cmY(b, 268f),
                us * 14f, EL_STAR, 0xFFF2F5FF,
                0xFFF2F5FF, p);
        drawElement(cv, cmX(b, 180f), cmY(b, 372f),
                us * 15f, EL_STAR, 0xFFFFFFFF,
                0xFFFFFFFF, p);
        float mx = cmX(b, 296f);
        float my = cmY(b, 52f);
        p.setColor(0xFFF5C95E);
        cv.drawCircle(mx, my, 20f * us, p);
        p.setColor(0xFF111C4C);
        cv.drawCircle(mx + 8f * us, my - 6f * us,
                us * 17f, p);
        mistRidge(cv, b, p, 0xFF060A22,
                new float[][]{{-20f, 540f},
                        {50f, 495f}, {110f, 528f},
                        {175f, 488f}, {240f, 525f},
                        {300f, 500f}, {360f, 532f}});
        mistRidge(cv, b, p, 0xFF04061A,
                new float[][]{{-20f, 576f},
                        {60f, 540f}, {130f, 568f},
                        {200f, 538f}, {270f, 570f},
                        {360f, 548f}});
    }

    /** 通用药丸套皮（v1104 定版）：pillBg 竖渐
     * 变（顶端提亮 10%）胶囊 + border 压 235 的
     * 内描边；几何只认 bounds、与无皮药丸同盒。 */
    public static class CommonPillBg
            extends Drawable {
        private final Skin skin;
        private final float density;
        private final Paint p = new Paint(
                Paint.ANTI_ALIAS_FLAG);
        // v1159: 荧光海湾/彩虹山峦药丸动态（同
        // PillSceneBg 的 110ms 自驱 tick 口径，
        // 回调不在即停；其余通用款恒静态、不
        // 起 tick）。
        private Handler handler;
        private boolean animating;
        private long pillLastDrawMs;
        private long pillShownAtMs;
        private final Runnable tick = new Runnable() {
            @Override
            public void run() {
                if (getCallback() == null) {
                    animating = false;
                    return;
                }
                invalidateSelf();
                if (handler != null) {
                    handler.postDelayed(this, 110);
                }
            }
        };

        public CommonPillBg(Skin skin, float density) {
            this.skin = skin;
            this.density = density;
        }

        private void startAnimIfNeeded() {
            if (animating || getCallback() == null) {
                return;
            }
            animating = true;
            if (handler == null) {
                handler = new Handler(
                        Looper.getMainLooper());
            }
            handler.postDelayed(tick, 110);
        }

        private float dp(float v) {
            return v * density;
        }

        @Override
        public void draw(Canvas cv) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) {
                return;
            }
            long now = System.currentTimeMillis();
            if (now - pillLastDrawMs > 900) {
                pillShownAtMs = now;
            }
            pillLastDrawMs = now;
            if ("yingguang".equals(skin.id)) {
                drawGlowbayPill(cv, b, now);
                startAnimIfNeeded();
                return;
            }
            if ("caihong".equals(skin.id)) {
                drawRainbowPill(cv, b, now);
                startAnimIfNeeded();
                return;
            }
            float r = b.height() / 2f;
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(b.left,
                    b.top, b.left, b.bottom,
                    mix(skin.pillBg, 0xFFFFFFFF, 0.1f),
                    skin.pillBg, Shader.TileMode.CLAMP));
            cv.drawRoundRect(new RectF(b), r, r, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(density * 1f);
            p.setColor(withAlpha(skin.border, 235));
            float inset = density * 0.5f;
            float r2 = Math.max(0f, r - inset);
            cv.drawRoundRect(new RectF(b.left + inset,
                    b.top + inset, b.right - inset,
                    b.bottom - inset), r2, r2, p);
            p.setStyle(Paint.Style.FILL);
        }

        /** v1159 荧光海湾药丸（三级）：深海抽象
         * 面（最浅面 = 预览声明 #16425E、与声
         * 明墨 #EAFBFF 成 10.00:1）+ 基础呼吸
         * 光晕（伞盖意象的光团、不画水母剪影，
         * 守药丸通则）。 */
        private void drawGlowbayPill(Canvas cv, Rect b,
                long now) {
            float r = b.height() / 2f;
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(b.left,
                    b.top, b.left, b.bottom,
                    0xFF16425E, 0xFF0A3550,
                    Shader.TileMode.CLAMP));
            cv.drawRoundRect(new RectF(b), r, r, p);
            p.setShader(null);
            float pulse = 0.5f + 0.5f * (float) Math
                    .sin(now * 2 * Math.PI / 2400.0);
            drawFxGlow(cv, b.centerX(), b.top
                            + b.height() * 0.30f,
                    b.height() * (0.52f + 0.10f * pulse),
                    0xFF3FE0D8,
                    Math.round(26f + 30f * pulse), p);
            // 浮游微点 3（药丸内小景意象）。
            for (int i = 0; i < 3; i++) {
                float tw = 0.5f + 0.5f * (float) Math
                        .sin(now / 900.0 + i * 2.2f);
                p.setColor(withAlpha(0xFF8AF2FF,
                        Math.round(60f + 90f * tw)));
                cv.drawCircle(b.left + b.width()
                                * (0.22f + i * 0.27f),
                        b.top + b.height() * (0.30f
                                + (i % 2) * 0.36f),
                        dp(1.1f), p);
            }
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(density * 1f);
            p.setColor(withAlpha(skin.border, 235));
            float inset = density * 0.5f;
            float r2 = Math.max(0f, r - inset);
            cv.drawRoundRect(new RectF(b.left + inset,
                    b.top + inset, b.right - inset,
                    b.bottom - inset), r2, r2, p);
            p.setStyle(Paint.Style.FILL);
        }

        /** v1159 彩虹山峦药丸（四级）：云浪垂边
         * 轮廓（抽象云海边、非山形剪影）+ 暮紫
         * 面（最浅面 = 预览声明 #6E4F8C、与声
         * 明墨 #FFF7E8 成 6.24:1）+ 顶缘虹带流
         * 光 + 入场绽放 + 点击棱镜微闪（TAP_
         * PILL 相位）。轮廓恒在药丸盒内、不撑
         * 窗口。 */
        private void drawRainbowPill(Canvas cv, Rect b,
                long now) {
            float w = b.width();
            float h = b.height();
            float r = h / 2f;
            float wave = dp(2.6f);
            // 云浪垂边轮廓：顶/侧走圆角矩形、下
            // 缘改四朵云浪弧垂边。
            Path shape = new Path();
            shape.moveTo(b.left + r, b.top);
            shape.lineTo(b.right - r, b.top);
            shape.arcTo(new RectF(b.right - 2 * r,
                    b.top, b.right, b.top + 2 * r),
                    -90f, 90f, false);
            shape.lineTo(b.right, b.bottom - wave);
            int bumps = 4;
            float bw = w / bumps;
            for (int i = 0; i < bumps; i++) {
                float x1 = b.right - i * bw;
                float x0 = x1 - bw;
                shape.quadTo(x1 - bw * 0.28f,
                        b.bottom + wave * 0.4f,
                        x1 - bw * 0.5f, b.bottom
                                - wave * 0.55f);
                shape.quadTo(x1 - bw * 0.74f,
                        b.bottom - wave * 1.35f, x0,
                        b.bottom - wave);
            }
            shape.lineTo(b.left, b.top + r);
            shape.arcTo(new RectF(b.left, b.top,
                    b.left + 2 * r, b.top + 2 * r),
                    180f, 90f, false);
            shape.close();
            float bloom = Math.min(1f,
                    (now - pillShownAtMs) / 550f);
            float bloomEase = 1f - (1f - bloom)
                    * (1f - bloom) * (1f - bloom);
            int save = cv.save();
            cv.clipPath(shape);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(b.left,
                    b.top, b.left, b.bottom,
                    0xFF6E4F8C, 0xFF4A3068,
                    Shader.TileMode.CLAMP));
            cv.drawRect(b, p);
            p.setShader(null);
            // 入场绽放光（550ms 淡出、一次性）。
            if (bloom < 1f) {
                drawFxGlow(cv, b.centerX(),
                        b.centerY(), w * 0.36f,
                        0xFFF2A65A,
                        Math.round(80f * (1f
                                - bloomEase)), p);
            }
            // 顶缘虹带流光（六色沿顶流动）。
            int[] hues = {0xFFE86A5E, 0xFFF2A65A,
                    0xFFFFD166, 0xFF7FCB7F,
                    0xFF5EA8E8, 0xFF9B7FE0};
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(dp(1.7f));
            int segs = 12;
            float phase = (now % 3600L) / 3600f
                    * segs;
            for (int sgm = 0; sgm < segs; sgm++) {
                float x0 = b.left + w * sgm / segs;
                float x1 = b.left + w * (sgm + 1)
                        / segs;
                int col = hues[(sgm + (int) phase)
                        % hues.length];
                p.setColor(withAlpha(col,
                        Math.round(90f + 120f
                                * bloomEase)));
                cv.drawLine(x0 + dp(1f), b.top
                        + dp(2.2f), x1 - dp(1f),
                        b.top + dp(2.2f), p);
            }
            // 点击棱镜微闪（TAP_PILL）。
            float tapAge = skinTapAge("caihong",
                    now, TAP_PILL);
            if (tapAge >= 0f) {
                float env = (float) Math.sin(Math.PI
                        * Math.min(1f, tapAge));
                for (int i = 0; i < 5; i++) {
                    drawStar4(cv, b.left + w
                                    * (0.16f + i * 0.17f),
                            b.top + h * (0.30f
                                    + (i % 2) * 0.34f),
                            dp(3.6f), hues[i % 6],
                            Math.round(170f * env), p);
                }
            }
            cv.restoreToCount(save);
            // 轮廓描边（皮自有边、虹紫）。
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.BUTT);
            p.setStrokeWidth(density * 1f);
            p.setColor(withAlpha(skin.border, 235));
            cv.drawPath(shape, p);
            p.setStyle(Paint.Style.FILL);
        }

        @Override
        public void setAlpha(int a) {
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
        }

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat
                    .TRANSLUCENT;
        }
    }

    // ================= 通用小工具 =================

    static float dp(Context ctx, float v) {
        return v * ctx.getResources().getDisplayMetrics()
                .density;
    }

    static int mix(int base, int target, float frac) {
        int r = (int) (Color.red(base)
                + (Color.red(target) - Color.red(base)) * frac);
        int g = (int) (Color.green(base)
                + (Color.green(target) - Color.green(base))
                        * frac);
        int b = (int) (Color.blue(base)
                + (Color.blue(target) - Color.blue(base))
                        * frac);
        return Color.argb(Color.alpha(base), r, g, b);
    }

    static int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color),
                Color.green(color), Color.blue(color));
    }

    /** v1068: 大雪专属判定（飘雪花等大雪专属口径
     * 的统一入口）。 */
    static boolean isDaxue(Skin s) {
        return s != null && "daxue".equals(s.id);
    }

    /** v1076: 腊八专属判定（专属整幅景
     * drawLabaScene 的统一入口，同 isDaxue 口
     * 径）。 */
    static boolean isLaba(Skin s) {
        return s != null && "laba".equals(s.id);
    }

    /** v1125: 春节专属判定（史诗级主案「灯映万
     * 家」专属画家/皮边的统一入口，同 isDaxue
     * 口径）。 */
    static boolean isSpring(Skin s) {
        return s != null && "spring".equals(s.id);
    }

    /** v1068: 自绘矢量雪花（六臂 + 分叉 + 中心
     * 点）：以 (cx,cy) 为心、sizePx 为直径画一
     * 朵；描边画法，画完把 Paint 样式还原 FILL
     * （调用方的 paint 还要继续画字形）。 */
    static void drawSnowflake(Canvas cv, float cx,
            float cy, float sizePx, int color,
            int alpha, Paint p) {
        if (sizePx <= 0 || alpha <= 0) {
            return;
        }
        float r = sizePx / 2f;
        p.setAntiAlias(true);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f,
                sizePx * 0.075f));
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(withAlpha(color, alpha));
        for (int i = 0; i < 6; i++) {
            double a = Math.PI / 3 * i + Math.PI / 6;
            float dx = (float) Math.cos(a);
            float dy = (float) Math.sin(a);
            cv.drawLine(cx, cy, cx + dx * r,
                    cy + dy * r, p);
            float bx = cx + dx * r * 0.60f;
            float by = cy + dy * r * 0.60f;
            float bl = r * 0.36f;
            cv.drawLine(bx, by, bx
                    + (float) Math.cos(a + 0.6) * bl,
                    by + (float) Math.sin(a + 0.6)
                            * bl, p);
            cv.drawLine(bx, by, bx
                    + (float) Math.cos(a - 0.6) * bl,
                    by + (float) Math.sin(a - 0.6)
                            * bl, p);
        }
        p.setStyle(Paint.Style.FILL);
        cv.drawCircle(cx, cy, Math.max(1f,
                sizePx * 0.07f), p);
    }

    // ================= 元素自绘（24 网格矢量） =================

    /** 在 (cx,cy) 为中心、size 为边长的框内画元素。
     * color=主色，color2=副色（0 时退主色浅版）。 */
    static void drawElement(Canvas cv, float cx, float cy,
            float size, int kind, int color, int color2,
            Paint p) {
        if (kind == EL_NONE || size <= 0) {
            return;
        }
        float u = size / 24f;
        float x0 = cx - size / 2f;
        float y0 = cy - size / 2f;
        int c2 = color2 != 0 ? color2
                : withAlpha(color, 150);
        p.setAntiAlias(true);
        switch (kind) {
            case EL_LANTERN: {
                p.setStyle(Paint.Style.FILL);
                p.setColor(c2);
                cv.drawRect(x0 + 8 * u, y0 + 1.5f * u,
                        x0 + 16 * u, y0 + 4 * u, p);
                cv.drawRect(x0 + 8 * u, y0 + 20 * u,
                        x0 + 16 * u, y0 + 22.5f * u, p);
                p.setColor(color);
                RectF body = new RectF(x0 + 4.5f * u,
                        y0 + 4 * u, x0 + 19.5f * u,
                        y0 + 20 * u);
                cv.drawOval(body, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.1f * u);
                p.setColor(c2);
                cv.drawLine(cx, y0 + 4 * u, cx,
                        y0 + 20 * u, p);
                cv.drawArc(body, -70, 40, false, p);
                cv.drawArc(body, 110, 40, false, p);
                cv.drawLine(cx - 2 * u, y0 + 22.5f * u,
                        cx - 2 * u, y0 + 24 * u, p);
                cv.drawLine(cx + 2 * u, y0 + 22.5f * u,
                        cx + 2 * u, y0 + 24 * u, p);
                break;
            }
            case EL_BOWL: {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.4f * u);
                p.setColor(c2);
                Path steam = new Path();
                steam.moveTo(x0 + 8 * u, y0 + 9 * u);
                steam.cubicTo(x0 + 7 * u, y0 + 6 * u,
                        x0 + 9 * u, y0 + 5 * u,
                        x0 + 8 * u, y0 + 2 * u);
                steam.moveTo(x0 + 13 * u, y0 + 9 * u);
                steam.cubicTo(x0 + 12 * u, y0 + 6 * u,
                        x0 + 14 * u, y0 + 5 * u,
                        x0 + 13 * u, y0 + 2 * u);
                cv.drawPath(steam, p);
                p.setStyle(Paint.Style.FILL);
                p.setColor(color);
                Path bowl = new Path();
                bowl.moveTo(x0 + 3 * u, y0 + 12 * u);
                bowl.lineTo(x0 + 21 * u, y0 + 12 * u);
                bowl.cubicTo(x0 + 20 * u, y0 + 19 * u,
                        x0 + 16 * u, y0 + 21.5f * u,
                        x0 + 12 * u, y0 + 21.5f * u);
                bowl.cubicTo(x0 + 8 * u, y0 + 21.5f * u,
                        x0 + 4 * u, y0 + 19 * u,
                        x0 + 3 * u, y0 + 12 * u);
                bowl.close();
                cv.drawPath(bowl, p);
                break;
            }
            case EL_WILLOW: {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.5f * u);
                p.setColor(color);
                Path br = new Path();
                br.moveTo(x0 + 3 * u, y0 + 3 * u);
                br.cubicTo(x0 + 10 * u, y0 + 1 * u,
                        x0 + 18 * u, y0 + 3 * u,
                        x0 + 21 * u, y0 + 8 * u);
                cv.drawPath(br, p);
                p.setStrokeWidth(1.1f * u);
                p.setColor(c2);
                for (int i = 0; i < 4; i++) {
                    float bx = x0 + (7 + i * 4) * u;
                    Path leaf = new Path();
                    leaf.moveTo(bx, y0 + (3 + i) * u);
                    leaf.cubicTo(bx - 1.5f * u,
                            y0 + (9 + i) * u,
                            bx - 1 * u, y0 + (14 + i) * u,
                            bx + 0.5f * u, y0 + (19 + i) * u);
                    cv.drawPath(leaf, p);
                }
                break;
            }
            case EL_ZONGZI: {
                p.setStyle(Paint.Style.FILL);
                p.setColor(color);
                Path tri = new Path();
                tri.moveTo(cx, y0 + 3 * u);
                tri.lineTo(x0 + 20 * u, y0 + 19 * u);
                tri.lineTo(x0 + 4 * u, y0 + 19 * u);
                tri.close();
                cv.drawPath(tri, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.2f * u);
                p.setColor(c2);
                cv.drawLine(x0 + 6 * u, y0 + 13 * u,
                        x0 + 18 * u, y0 + 13 * u, p);
                cv.drawLine(x0 + 8.5f * u, y0 + 8 * u,
                        x0 + 15 * u, y0 + 18.5f * u, p);
                break;
            }
            case EL_DIAMOND: {
                // 菱形片：削成菱形的深色片——深底
                // （副色）+ 主色亮边 + 一道切面高光。
                Path dia = new Path();
                dia.moveTo(cx, y0 + 2.5f * u);
                dia.lineTo(x0 + 21.5f * u, cy);
                dia.lineTo(cx, y0 + 21.5f * u);
                dia.lineTo(x0 + 2.5f * u, cy);
                dia.close();
                p.setStyle(Paint.Style.FILL);
                p.setColor(c2);
                cv.drawPath(dia, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.3f * u);
                p.setColor(color);
                cv.drawPath(dia, p);
                p.setStrokeWidth(0.8f * u);
                p.setColor(withAlpha(color, 130));
                cv.drawLine(cx - 4.5f * u, cy - 4.5f * u,
                        cx + 1f * u, cy + 1f * u, p);
                break;
            }
            case EL_STAR: {
                p.setStyle(Paint.Style.FILL);
                p.setColor(color);
                Path star = new Path();
                star.moveTo(cx, y0 + 2 * u);
                star.quadTo(cx, cy, x0 + 22 * u, cy);
                star.quadTo(cx, cy, cx, y0 + 22 * u);
                star.quadTo(cx, cy, x0 + 2 * u, cy);
                star.quadTo(cx, cy, cx, y0 + 2 * u);
                cv.drawPath(star, p);
                p.setColor(c2);
                cv.drawCircle(x0 + 18 * u, y0 + 6 * u,
                        1.3f * u, p);
                cv.drawCircle(x0 + 5 * u, y0 + 17 * u,
                        1.1f * u, p);
                break;
            }
            case EL_MOON: {
                p.setStyle(Paint.Style.FILL);
                p.setColor(withAlpha(c2, 70));
                cv.drawCircle(cx, cy, 10.5f * u, p);
                p.setColor(color);
                cv.drawCircle(cx, cy, 8.6f * u, p);
                p.setColor(withAlpha(c2, 120));
                cv.drawCircle(cx - 2.5f * u, cy - 2 * u,
                        1.4f * u, p);
                cv.drawCircle(cx + 2 * u, cy + 3 * u,
                        1.1f * u, p);
                break;
            }
            case EL_CHRYS: {
                p.setStyle(Paint.Style.FILL);
                p.setColor(color);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    float px = cx + (float) Math.cos(a)
                            * 5.6f * u;
                    float py = cy + (float) Math.sin(a)
                            * 5.6f * u;
                    cv.drawOval(new RectF(px - 3.4f * u,
                            py - 2.1f * u, px + 3.4f * u,
                            py + 2.1f * u), p);
                }
                p.setColor(c2);
                cv.drawCircle(cx, cy, 2.6f * u, p);
                break;
            }
            case EL_GEAR: {
                p.setStyle(Paint.Style.FILL);
                p.setColor(color);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    float px = cx + (float) Math.cos(a)
                            * 8.2f * u;
                    float py = cy + (float) Math.sin(a)
                            * 8.2f * u;
                    cv.drawRect(px - 1.9f * u, py - 1.9f * u,
                            px + 1.9f * u, py + 1.9f * u, p);
                }
                cv.drawCircle(cx, cy, 7.6f * u, p);
                p.setColor(c2);
                cv.drawCircle(cx, cy, 3.1f * u, p);
                break;
            }
            case EL_BALLOON: {
                p.setStyle(Paint.Style.FILL);
                p.setColor(color);
                cv.drawOval(new RectF(x0 + 6 * u, y0 + 2 * u,
                        x0 + 18 * u, y0 + 15 * u), p);
                Path knot = new Path();
                knot.moveTo(cx - 1.6f * u, y0 + 15 * u);
                knot.lineTo(cx + 1.6f * u, y0 + 15 * u);
                knot.lineTo(cx, y0 + 17.4f * u);
                knot.close();
                cv.drawPath(knot, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.1f * u);
                p.setColor(c2);
                Path str = new Path();
                str.moveTo(cx, y0 + 17.4f * u);
                str.cubicTo(cx - 2.4f * u, y0 + 20 * u,
                        cx + 2.4f * u, y0 + 21 * u,
                        cx, y0 + 23.4f * u);
                cv.drawPath(str, p);
                break;
            }
            case EL_WINDMILL: {
                p.setStyle(Paint.Style.FILL);
                p.setColor(color);
                for (int i = 0; i < 4; i++) {
                    double a = i * Math.PI / 2 + 0.5;
                    float tx = cx + (float) Math.cos(a)
                            * 8.6f * u;
                    float ty = (cy - 2 * u)
                            + (float) Math.sin(a) * 8.6f * u;
                    Path blade = new Path();
                    blade.moveTo(cx, cy - 2 * u);
                    blade.lineTo(tx, ty);
                    blade.lineTo(cx + (float) Math.cos(
                            a + 0.62) * 4.4f * u,
                            (cy - 2 * u) + (float) Math.sin(
                                    a + 0.62) * 4.4f * u);
                    blade.close();
                    cv.drawPath(blade, p);
                }
                p.setColor(c2);
                cv.drawCircle(cx, cy - 2 * u, 1.9f * u, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.6f * u);
                cv.drawLine(cx, cy - 0.5f * u, cx,
                        y0 + 23 * u, p);
                break;
            }
            case EL_FIREWORK: {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.4f * u);
                p.setColor(color);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    float sx = cx + (float) Math.cos(a)
                            * 3.6f * u;
                    float sy = cy + (float) Math.sin(a)
                            * 3.6f * u;
                    float ex = cx + (float) Math.cos(a)
                            * 8.8f * u;
                    float ey = cy + (float) Math.sin(a)
                            * 8.8f * u;
                    cv.drawLine(sx, sy, ex, ey, p);
                }
                p.setStyle(Paint.Style.FILL);
                p.setColor(c2);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4 + 0.39;
                    cv.drawCircle(cx + (float) Math.cos(a)
                            * 10.6f * u,
                            cy + (float) Math.sin(a)
                                    * 10.6f * u,
                            1.2f * u, p);
                }
                cv.drawCircle(cx, cy, 1.7f * u, p);
                break;
            }
            case EL_BELL: {
                p.setStyle(Paint.Style.FILL);
                p.setColor(color);
                Path bell = new Path();
                bell.moveTo(cx, y0 + 3 * u);
                bell.cubicTo(x0 + 17 * u, y0 + 5 * u,
                        x0 + 17.5f * u, y0 + 12 * u,
                        x0 + 19 * u, y0 + 17 * u);
                bell.lineTo(x0 + 5 * u, y0 + 17 * u);
                bell.cubicTo(x0 + 6.5f * u, y0 + 12 * u,
                        x0 + 7 * u, y0 + 5 * u,
                        cx, y0 + 3 * u);
                bell.close();
                cv.drawPath(bell, p);
                p.setColor(c2);
                cv.drawRect(x0 + 4 * u, y0 + 17 * u,
                        x0 + 20 * u, y0 + 19 * u, p);
                cv.drawCircle(cx, y0 + 21.6f * u,
                        1.9f * u, p);
                break;
            }
            case EL_FLAKE: {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.3f * u);
                p.setColor(color);
                for (int i = 0; i < 6; i++) {
                    double a = i * Math.PI / 3;
                    float ex = cx + (float) Math.cos(a)
                            * 9.4f * u;
                    float ey = cy + (float) Math.sin(a)
                            * 9.4f * u;
                    cv.drawLine(cx, cy, ex, ey, p);
                    float mx = cx + (float) Math.cos(a)
                            * 6 * u;
                    float my = cy + (float) Math.sin(a)
                            * 6 * u;
                    double a1 = a + 0.6, a2 = a - 0.6;
                    cv.drawLine(mx, my,
                            mx + (float) Math.cos(a1) * 3 * u,
                            my + (float) Math.sin(a1) * 3 * u,
                            p);
                    cv.drawLine(mx, my,
                            mx + (float) Math.cos(a2) * 3 * u,
                            my + (float) Math.sin(a2) * 3 * u,
                            p);
                }
                break;
            }
            case EL_TREE: {
                p.setStyle(Paint.Style.FILL);
                p.setColor(color);
                Path t1 = new Path();
                t1.moveTo(cx, y0 + 5 * u);
                t1.lineTo(x0 + 17 * u, y0 + 12 * u);
                t1.lineTo(x0 + 7 * u, y0 + 12 * u);
                t1.close();
                Path t2 = new Path();
                t2.moveTo(cx, y0 + 9 * u);
                t2.lineTo(x0 + 18.5f * u, y0 + 17 * u);
                t2.lineTo(x0 + 5.5f * u, y0 + 17 * u);
                t2.close();
                cv.drawPath(t1, p);
                cv.drawPath(t2, p);
                p.setColor(c2);
                cv.drawRect(cx - 1.2f * u, y0 + 17 * u,
                        cx + 1.2f * u, y0 + 20.5f * u, p);
                drawElement(cv, cx, y0 + 3.4f * u, 6 * u,
                        EL_STAR, c2, 0, p);
                break;
            }
            case EL_SPROUT: {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.5f * u);
                p.setColor(color);
                cv.drawLine(cx, y0 + 22 * u, cx,
                        y0 + 12 * u, p);
                p.setStyle(Paint.Style.FILL);
                p.setColor(c2);
                Path l1 = new Path();
                l1.moveTo(cx, y0 + 13 * u);
                l1.cubicTo(x0 + 4 * u, y0 + 12 * u,
                        x0 + 3.4f * u, y0 + 5 * u,
                        x0 + 4.4f * u, y0 + 3.4f * u);
                l1.cubicTo(x0 + 10 * u, y0 + 4 * u,
                        x0 + 11.4f * u, y0 + 8 * u,
                        cx, y0 + 13 * u);
                l1.close();
                Path l2 = new Path();
                l2.moveTo(cx, y0 + 11 * u);
                l2.cubicTo(x0 + 20 * u, y0 + 10 * u,
                        x0 + 20.6f * u, y0 + 3 * u,
                        x0 + 19.6f * u, y0 + 1.6f * u);
                l2.cubicTo(x0 + 14 * u, y0 + 2 * u,
                        x0 + 12.6f * u, y0 + 6 * u,
                        cx, y0 + 11 * u);
                l2.close();
                cv.drawPath(l1, p);
                cv.drawPath(l2, p);
                break;
            }
            case EL_DROP: {
                p.setStyle(Paint.Style.FILL);
                p.setColor(color);
                Path dr = new Path();
                dr.moveTo(cx, y0 + 2.6f * u);
                dr.cubicTo(x0 + 18 * u, y0 + 13 * u,
                        x0 + 19 * u, y0 + 15 * u,
                        cx, y0 + 21.4f * u);
                dr.cubicTo(x0 + 5 * u, y0 + 15 * u,
                        x0 + 6 * u, y0 + 13 * u,
                        cx, y0 + 2.6f * u);
                dr.close();
                cv.drawPath(dr, p);
                break;
            }
            case EL_BOLT: {
                p.setStyle(Paint.Style.FILL);
                p.setColor(color);
                Path b = new Path();
                b.moveTo(x0 + 13.4f * u, y0 + 2 * u);
                b.lineTo(x0 + 6 * u, y0 + 13.4f * u);
                b.lineTo(x0 + 10.6f * u, y0 + 13.4f * u);
                b.lineTo(x0 + 8.6f * u, y0 + 22 * u);
                b.lineTo(x0 + 18 * u, y0 + 10 * u);
                b.lineTo(x0 + 13.2f * u, y0 + 10 * u);
                b.close();
                cv.drawPath(b, p);
                break;
            }
            case EL_BIRD: {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.6f * u);
                p.setColor(color);
                Path w = new Path();
                w.moveTo(x0 + 2.6f * u, y0 + 13 * u);
                w.quadTo(x0 + 7.4f * u, y0 + 6.4f * u,
                        cx, y0 + 12 * u);
                w.quadTo(x0 + 16.6f * u, y0 + 6.4f * u,
                        x0 + 21.4f * u, y0 + 13 * u);
                cv.drawPath(w, p);
                break;
            }
            case EL_LEAF: {
                p.setStyle(Paint.Style.FILL);
                p.setColor(color);
                Path lf = new Path();
                lf.moveTo(x0 + 5 * u, y0 + 19 * u);
                lf.cubicTo(x0 + 4 * u, y0 + 8 * u,
                        x0 + 11 * u, y0 + 3.4f * u,
                        x0 + 20 * u, y0 + 3.6f * u);
                lf.cubicTo(x0 + 20.4f * u, y0 + 13 * u,
                        x0 + 14 * u, y0 + 19.6f * u,
                        x0 + 5 * u, y0 + 19 * u);
                lf.close();
                cv.drawPath(lf, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.1f * u);
                p.setColor(c2);
                cv.drawLine(x0 + 6.4f * u, y0 + 17.6f * u,
                        x0 + 17.6f * u, y0 + 6.4f * u, p);
                break;
            }
            case EL_WHEAT: {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.4f * u);
                p.setColor(color);
                cv.drawLine(cx, y0 + 22 * u, cx,
                        y0 + 4 * u, p);
                p.setStyle(Paint.Style.FILL);
                p.setColor(c2);
                for (int i = 0; i < 3; i++) {
                    float gy = y0 + (6 + i * 4.4f) * u;
                    cv.drawOval(new RectF(cx - 4.6f * u,
                            gy - 2 * u, cx - 0.4f * u,
                            gy + 2 * u), p);
                    cv.drawOval(new RectF(cx + 0.4f * u,
                            gy - 2 * u, cx + 4.6f * u,
                            gy + 2 * u), p);
                }
                break;
            }
            case EL_LOTUS: {
                p.setStyle(Paint.Style.FILL);
                p.setColor(color);
                Path mid = new Path();
                mid.moveTo(cx, y0 + 4 * u);
                mid.cubicTo(x0 + 8.6f * u, y0 + 10 * u,
                        x0 + 8.6f * u, y0 + 15 * u,
                        cx, y0 + 19 * u);
                mid.cubicTo(x0 + 15.4f * u, y0 + 15 * u,
                        x0 + 15.4f * u, y0 + 10 * u,
                        cx, y0 + 4 * u);
                mid.close();
                cv.drawPath(mid, p);
                p.setColor(c2);
                Path side = new Path();
                side.moveTo(x0 + 3.4f * u, y0 + 10 * u);
                side.cubicTo(x0 + 6 * u, y0 + 16 * u,
                        x0 + 9 * u, y0 + 18.4f * u,
                        x0 + 12 * u, y0 + 19 * u);
                side.cubicTo(x0 + 7 * u, y0 + 19 * u,
                        x0 + 4 * u, y0 + 15 * u,
                        x0 + 3.4f * u, y0 + 10 * u);
                side.close();
                Path side2 = new Path();
                side2.moveTo(x0 + 20.6f * u, y0 + 10 * u);
                side2.cubicTo(x0 + 18 * u, y0 + 16 * u,
                        x0 + 15 * u, y0 + 18.4f * u,
                        x0 + 12 * u, y0 + 19 * u);
                side2.cubicTo(x0 + 17 * u, y0 + 19 * u,
                        x0 + 20 * u, y0 + 15 * u,
                        x0 + 20.6f * u, y0 + 10 * u);
                side2.close();
                cv.drawPath(side, p);
                cv.drawPath(side2, p);
                break;
            }
            case EL_CICADA: {
                p.setStyle(Paint.Style.FILL);
                p.setColor(withAlpha(color, 120));
                cv.drawOval(new RectF(x0 + 2.6f * u,
                        y0 + 6 * u, cx, y0 + 17 * u), p);
                cv.drawOval(new RectF(cx, y0 + 6 * u,
                        x0 + 21.4f * u, y0 + 17 * u), p);
                p.setColor(color);
                cv.drawOval(new RectF(cx - 3.4f * u,
                        y0 + 5 * u, cx + 3.4f * u,
                        y0 + 20 * u), p);
                cv.drawCircle(cx - 2.2f * u, y0 + 5.6f * u,
                        1.2f * u, p);
                cv.drawCircle(cx + 2.2f * u, y0 + 5.6f * u,
                        1.2f * u, p);
                break;
            }
            case EL_SUN: {
                p.setStyle(Paint.Style.FILL);
                p.setColor(color);
                cv.drawCircle(cx, cy, 5.6f * u, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.5f * u);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    cv.drawLine(cx + (float) Math.cos(a)
                            * 7.6f * u,
                            cy + (float) Math.sin(a)
                                    * 7.6f * u,
                            cx + (float) Math.cos(a)
                                    * 10.4f * u,
                            cy + (float) Math.sin(a)
                                    * 10.4f * u, p);
                }
                break;
            }
            case EL_CLOUD: {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.6f * u);
                p.setColor(color);
                Path cl = new Path();
                cl.moveTo(x0 + 5 * u, y0 + 17 * u);
                cl.lineTo(x0 + 19 * u, y0 + 17 * u);
                cl.arcTo(new RectF(x0 + 12.4f * u,
                        y0 + 8 * u, x0 + 20.4f * u,
                        y0 + 17 * u), 0, -150);
                cl.arcTo(new RectF(x0 + 6.4f * u,
                        y0 + 4.6f * u, x0 + 15.4f * u,
                        y0 + 15 * u), -60, -130);
                cl.arcTo(new RectF(x0 + 2.6f * u,
                        y0 + 10 * u, x0 + 9.6f * u,
                        y0 + 17 * u), -190, -110);
                cl.close();
                cv.drawPath(cl, p);
                break;
            }
            case EL_FLOWER:
            case EL_PLUM: {
                p.setStyle(Paint.Style.FILL);
                p.setColor(color);
                for (int i = 0; i < 5; i++) {
                    double a = -Math.PI / 2 + i * 2
                            * Math.PI / 5;
                    cv.drawCircle(cx + (float) Math.cos(a)
                            * 4.6f * u,
                            cy + (float) Math.sin(a)
                                    * 4.6f * u,
                            3.6f * u, p);
                }
                p.setColor(c2);
                cv.drawCircle(cx, cy, 2 * u, p);
                if (kind == EL_PLUM) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(1.3f * u);
                    p.setColor(c2);
                    cv.drawLine(x0 + 3 * u, y0 + 21 * u,
                            cx - 3 * u, cy + 3.4f * u, p);
                }
                break;
            }
            case EL_REED: {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.4f * u);
                p.setColor(color);
                cv.drawLine(cx, y0 + 22 * u, cx,
                        y0 + 3 * u, p);
                p.setStrokeWidth(1.1f * u);
                p.setColor(c2);
                for (int i = 0; i < 4; i++) {
                    float yy = y0 + (5 + i * 2.6f) * u;
                    cv.drawLine(cx, yy, cx - 3.4f * u,
                            yy - 2.4f * u, p);
                    cv.drawLine(cx, yy, cx + 3.4f * u,
                            yy - 2.4f * u, p);
                }
                break;
            }
            case EL_PERSIMMON: {
                p.setStyle(Paint.Style.FILL);
                p.setColor(color);
                cv.drawOval(new RectF(x0 + 4.4f * u,
                        y0 + 7 * u, x0 + 19.6f * u,
                        y0 + 21 * u), p);
                p.setColor(c2);
                cv.drawRect(x0 + 8 * u, y0 + 4.6f * u,
                        x0 + 16 * u, y0 + 8 * u, p);
                cv.drawRect(cx - 0.8f * u, y0 + 2.4f * u,
                        cx + 0.8f * u, y0 + 5 * u, p);
                break;
            }
            case EL_PINE: {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.5f * u);
                p.setColor(color);
                for (int tier = 0; tier < 3; tier++) {
                    float ty = y0 + (6 + tier * 5) * u;
                    float hw = (5 + tier * 2.4f) * u;
                    Path arc = new Path();
                    arc.moveTo(cx - hw, ty + 2.6f * u);
                    arc.quadTo(cx, ty - 3 * u, cx + hw,
                            ty + 2.6f * u);
                    cv.drawPath(arc, p);
                }
                p.setColor(c2);
                cv.drawLine(cx, y0 + 18 * u, cx,
                        y0 + 22 * u, p);
                break;
            }
            case EL_ICE: {
                p.setStyle(Paint.Style.FILL);
                p.setColor(color);
                cv.drawRect(x0 + 2.6f * u, y0 + 3 * u,
                        x0 + 21.4f * u, y0 + 5.4f * u, p);
                Path i1 = new Path();
                i1.moveTo(x0 + 6 * u, y0 + 5.4f * u);
                i1.lineTo(x0 + 9 * u, y0 + 5.4f * u);
                i1.lineTo(x0 + 7.5f * u, y0 + 15 * u);
                i1.close();
                Path i2 = new Path();
                i2.moveTo(x0 + 12 * u, y0 + 5.4f * u);
                i2.lineTo(x0 + 15.4f * u, y0 + 5.4f * u);
                i2.lineTo(x0 + 13.7f * u, y0 + 20 * u);
                i2.close();
                Path i3 = new Path();
                i3.moveTo(x0 + 17.4f * u, y0 + 5.4f * u);
                i3.lineTo(x0 + 20 * u, y0 + 5.4f * u);
                i3.lineTo(x0 + 18.7f * u, y0 + 12.4f * u);
                i3.close();
                cv.drawPath(i1, p);
                cv.drawPath(i2, p);
                cv.drawPath(i3, p);
                break;
            }
            case EL_NOTE: {
                p.setStyle(Paint.Style.FILL);
                p.setColor(color);
                cv.drawOval(new RectF(x0 + 4 * u,
                        y0 + 15 * u, x0 + 11 * u,
                        y0 + 20.4f * u), p);
                cv.drawRect(x0 + 10 * u, y0 + 4 * u,
                        x0 + 11.6f * u, y0 + 17 * u, p);
                Path flag = new Path();
                flag.moveTo(x0 + 10 * u, y0 + 4 * u);
                flag.cubicTo(x0 + 15 * u, y0 + 2.4f * u,
                        x0 + 18 * u, y0 + 4.4f * u,
                        x0 + 19.4f * u, y0 + 8 * u);
                flag.cubicTo(x0 + 16 * u, y0 + 6.4f * u,
                        x0 + 13 * u, y0 + 6.4f * u,
                        x0 + 11.6f * u, y0 + 8.4f * u);
                flag.lineTo(x0 + 11.6f * u, y0 + 4.8f * u);
                flag.close();
                cv.drawPath(flag, p);
                break;
            }
            case EL_BAMBOO: {
                // 竹节：一段竹竿（两节 + 节环）+
                // 两片斜出竹叶。
                p.setStyle(Paint.Style.FILL);
                p.setColor(color);
                cv.drawRoundRect(new RectF(x0 + 9.6f * u,
                        y0 + 2 * u, x0 + 14.4f * u,
                        y0 + 22 * u), 2.2f * u, 2.2f * u,
                        p);
                p.setColor(c2);
                cv.drawRect(x0 + 9.2f * u, y0 + 8.6f * u,
                        x0 + 14.8f * u, y0 + 10.2f * u,
                        p);
                cv.drawRect(x0 + 9.2f * u, y0 + 15.4f * u,
                        x0 + 14.8f * u, y0 + 17 * u, p);
                Path leaf1 = new Path();
                leaf1.moveTo(x0 + 13.5f * u,
                        y0 + 8.8f * u);
                leaf1.quadTo(x0 + 20 * u, y0 + 4 * u,
                        x0 + 22.6f * u, y0 + 9.6f * u);
                leaf1.quadTo(x0 + 17 * u, y0 + 10.6f * u,
                        x0 + 13.5f * u, y0 + 8.8f * u);
                cv.drawPath(leaf1, p);
                p.setColor(color);
                Path leaf2 = new Path();
                leaf2.moveTo(x0 + 10.5f * u,
                        y0 + 15.6f * u);
                leaf2.quadTo(x0 + 4 * u, y0 + 11 * u,
                        x0 + 1.6f * u, y0 + 16.4f * u);
                leaf2.quadTo(x0 + 7 * u, y0 + 17.4f * u,
                        x0 + 10.5f * u, y0 + 15.6f * u);
                cv.drawPath(leaf2, p);
                break;
            }
            case EL_BOAT: {
                // 孤舟：船身弧 + 一篙 + 远山一点。
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeWidth(1.6f * u);
                p.setColor(color);
                Path hull = new Path();
                hull.moveTo(x0 + 3 * u, y0 + 14.5f * u);
                hull.quadTo(cx, y0 + 20.5f * u,
                        x0 + 21 * u, y0 + 14.5f * u);
                cv.drawPath(hull, p);
                p.setStrokeWidth(1.3f * u);
                cv.drawLine(x0 + 13.5f * u, y0 + 6 * u,
                        x0 + 16.5f * u, y0 + 15 * u, p);
                p.setStyle(Paint.Style.FILL);
                p.setColor(c2);
                cv.drawCircle(x0 + 13.2f * u,
                        y0 + 5.2f * u, 1.7f * u, p);
                p.setColor(color);
                cv.drawLine(x0 + 5 * u, y0 + 21.6f * u,
                        x0 + 19 * u, y0 + 21.6f * u, p);
                break;
            }
            case EL_JELLY: {
                // 水母：伞盖半圆 + 三缕触手波线。
                p.setStyle(Paint.Style.FILL);
                p.setColor(color);
                RectF cap = new RectF(x0 + 5 * u,
                        y0 + 3.5f * u, x0 + 19 * u,
                        y0 + 15.5f * u);
                cv.drawArc(cap, 180f, 180f, true, p);
                p.setColor(c2);
                cv.drawCircle(cx, y0 + 8.6f * u,
                        2.1f * u, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeWidth(1.25f * u);
                p.setColor(color);
                for (int tix = 0; tix < 3; tix++) {
                    float tx = x0 + (8 + tix * 4) * u;
                    Path tent = new Path();
                    tent.moveTo(tx, y0 + 13 * u);
                    tent.cubicTo(tx - 1.6f * u,
                            y0 + 16 * u, tx + 1.6f * u,
                            y0 + 18.4f * u, tx,
                            y0 + 21.4f * u);
                    cv.drawPath(tent, p);
                }
                p.setStyle(Paint.Style.FILL);
                break;
            }
            case EL_RAINBOW: {
                // 虹弧：三道同心弧（外/中/内走主
                // 色三档近似、由外向内渐亮）。
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                int[] rc = {0xFFE86A5E, 0xFFF2A65A,
                        0xFFFFD166, 0xFF7FCB7F,
                        0xFF5EA8E8, 0xFF9B7FE0};
                float rr0 = 9.6f * u;
                for (int band = 0; band < 3; band++) {
                    int src = rc[Math.min(rc.length - 1,
                            band * 2 + 1)];
                    p.setColor(withAlpha(src,
                            Color.alpha(color)));
                    p.setStrokeWidth(1.7f * u);
                    RectF arc = new RectF(cx - rr0
                            + band * 1.9f * u,
                            cy - rr0 + band * 1.9f * u
                                    + 2.2f * u,
                            cx + rr0 - band * 1.9f * u,
                            cy + rr0 - band * 1.9f * u
                                    + 2.2f * u);
                    cv.drawArc(arc, 195f, 150f, false,
                            p);
                }
                p.setColor(c2);
                cv.drawCircle(x0 + 4.4f * u,
                        y0 + 16.8f * u, 1.5f * u, p);
                cv.drawCircle(x0 + 19.6f * u,
                        y0 + 16.8f * u, 1.5f * u, p);
                p.setStyle(Paint.Style.FILL);
                break;
            }
            default:
                break;
        }
        p.setStyle(Paint.Style.FILL);
    }
    static void drawSeal(Canvas cv, RectF box, String ch,
            int bg, Paint p) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(bg);
        float r = box.height() * 0.22f;
        cv.drawRoundRect(box, r, r, p);
        p.setColor(Color.WHITE);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(android.graphics.Typeface
                .DEFAULT_BOLD);
        p.setTextSize(box.height() * 0.62f);
        Paint.FontMetrics fm = p.getFontMetrics();
        float ty = box.centerY()
                - (fm.ascent + fm.descent) / 2f;
        cv.drawText(ch, box.centerX(), ty, p);
        p.setTextAlign(Paint.Align.LEFT);
        p.setTypeface(android.graphics.Typeface.DEFAULT);
    }

    // ================= 面板背景（水印+氛围+动态） =================

    /** 面板盒背景：与原 boxBg 同色同 alpha 同圆角（内
     * 容几何零改动），叠氛围光、水印纹、限定描边与
     * （图鉴指定时）动态粒子。水印浓度随面板 alpha
     * 联动变淡；白色模式描边沿用原黑边。动态只在
     * drawable 还挂在视图上时跑（面板关即停）。 */
    public static class PanelBg extends Drawable {
        private final Skin skin;
        private final boolean white;
        private final int alpha;
        private final float radiusPx;
        private final float density;
        private final Paint fillP = new Paint(
                Paint.ANTI_ALIAS_FLAG);
        private final Paint strokeP = new Paint(
                Paint.ANTI_ALIAS_FLAG);
        private final Paint wmP = new Paint(
                Paint.ANTI_ALIAS_FLAG);
        private final Paint ambP = new Paint(
                Paint.ANTI_ALIAS_FLAG);
        private final Paint dynP = new Paint(
                Paint.ANTI_ALIAS_FLAG);
        // v1131: 史诗皮位图面（见 drawEpicSur-
        // face）：实例持有的景位图与它的画布、贴
        // 出用 Paint（alpha 每帧按构造实锁值重
        // 置）。尺寸随 bounds 变才重建。
        private android.graphics.Bitmap sceneBmp;
        private Canvas sceneCanvas;
        private final Paint bmpP = new Paint();
        // v1132: 位图重建取证 + 延迟回收——退役
        // 位图不在重建当帧 recycle（屏上画布的
        // 显示列表可能仍引用它，立即回收有单帧
        // 撕裂/闪空之嫌，正对 wei 报的「长开后
        // 偶发闪一下」：盒高随内容涨缩触发尺寸
        // 变→重建是长开期间唯一会动到位图的
        // 事件），退到下一帧 draw 入口才回收；
        // 重建次数/原因/最近尺寸与景渲染耗时峰
        // 值一并计数，经 rebuildSink 即时外送 +
        // tick 回执带出，下次导日志可指认。
        private android.graphics.Bitmap retiredBmp;
        private int bmpRebuilds;
        private String lastRebuildWhy = "";
        private long surfaceRenderMaxMs;
        private long surfaceRenderLastMs;
        // v1133: 静态基底缓存（见 drawEpicSur-
        // face）：SEG_A / SEG_B 两段静态层各渲
        // 进一张实例位图，尺寸变才重建（退役图
        // 同 sceneBmp 口径延迟回收）；每帧只贴
        // 基底 + 活画动态段。segP 为基底贴出专
        // 用 Paint（alpha 恒 255、不改像素）。
        private android.graphics.Bitmap baseABmp;
        private Canvas baseACanvas;
        private android.graphics.Bitmap baseBBmp;
        private Canvas baseBCanvas;
        private android.graphics.Bitmap retiredABmp;
        private android.graphics.Bitmap retiredBBmp;
        private final Paint segP = new Paint();
        private int baseRebuilds;

        /** v1132: 位图重建外送口（宿主安装；为
         * 空零动作）。reason: create / resize。 */
        public interface RebuildSink {
            void onRebuild(String skinId, int n,
                    String reason, int w, int h,
                    long openMs);
        }

        public static volatile RebuildSink rebuildSink;

        /** v1132: tick 回执取数（重建计数）。 */
        public int bmpRebuilds() {
            return bmpRebuilds;
        }

        /** v1132: tick 回执取数（景渲染耗时峰
         * 值 ms，位图面路径）。 */
        public long surfaceRenderMaxMs() {
            return surfaceRenderMaxMs;
        }
        private final Path shapePath = new Path();
        private Rect lastBounds;
        private Handler handler;
        private long startMs;
        private boolean animating;
        private int tickRetries;
        // v1127: 动画可证伪回执计数——tick 成功次
        // 数 / draw() 实际进入次数 / 最近一次 draw
        // 的时间戳；每 40 tick（约 2s）经 phase-
        // Sink 外送一行（BubbleWindow 接中继广
        // 播），wei 导日志即可判：ticks 涨 draws
        // 不涨 = invalidate 环断；draws 涨 lastMs
        // 不涨 = 时间源冻；都涨 = 景确在重绘。
        private int tickCount;
        private int drawCount;
        private long lastDrawMs;

        /** v1127: 相位回执外送口（宿主安装；为空
         * 时零动作、零开销）。 */
        public interface PhaseSink {
            // v1132: 尾加位图重建计数与景渲染耗
            // 时峰值（非位图面皮恒 0）。
            void onPhase(String skinId, int ticks,
                    int draws, long lastMs,
                    int rebuilds, long renderMaxMs);
        }

        public static volatile PhaseSink phaseSink;

        /** v1128: 氛围覆盖层的同驱对偶——面板挂
         * 载时由宿主（BubbleWindow）装入当前面板
         * 的 PanelFxView、关面板时清回 null。本
         * tick 每跳在 invalidateSelf 之后顺带叫醒
         * 它：覆盖层不自备驱动、不新增高频源，与
         * 背景景严格同 tick、同相位（两侧 draw 都
         * 取当刻 currentTimeMillis）。 */
        public static volatile PanelFxView fxPeer;

        /** v1188: 面板滑动静默旗（宿主 BubbleWin-
         * dow 在面板滑入/滑出期间置真）：tick 照常
         * 续跑但不叫醒重绘——滑动中整景与覆盖层停
         * 在当前姿势、只随面板根做合成平移，不再
         * 逐帧重录重绘；滑定清旗，下一 tick 按当
         * 刻时间恢复（绘制是 currentTimeMillis
         * 的纯函数，终态无损）。 */
        public static volatile boolean fxSlideHold;

        /** v1127: 本实例构造时锁定的面板 alpha
         * （挂载回执对账用）。 */
        public int appliedAlpha() {
            return alpha;
        }

        private final Runnable tick = new Runnable() {
            @Override
            public void run() {
                if (getCallback() == null) {
                    // v1126: 回调瞬时为空（面板重建/
                    // 换宿主的交接帧）不再永久停摆
                    // ——重试上限 40 次（约 2s）内续
                    // 跑，宿主真撤了才停（春节景真机
                    // 静止的防线：v1125 的 tick 一次
                    // 空回调即死、无看门狗，只能等偶
                    // 然重绘换相位）。
                    if (tickRetries < 40) {
                        tickRetries++;
                        if (handler != null) {
                            handler.postDelayed(this,
                                    50);
                        } else {
                            animating = false;
                        }
                    } else {
                        animating = false;
                    }
                    return;
                }
                if (fxSlideHold) {
                    // v1188: 面板滑动中——本 tick 只
                    // 续跑不叫醒（不计数、不 invali-
                    // date 本景与覆盖层），滑动落定
                    // 清旗后自然恢复。
                    if (handler != null) {
                        handler.postDelayed(this, 50);
                    } else {
                        animating = false;
                    }
                    return;
                }
                tickRetries = 0;
                tickCount++;
                invalidateSelf();
                // v1128: 同 tick 叫醒覆盖层（见
                // fxPeer 注）——覆盖层在场才有动作，
                // 不在场零开销。
                PanelFxView peer = fxPeer;
                if (peer != null) {
                    try {
                        // v1131: 改 invalidate（本 tick
                        // 本就跑在主线程）——与盒背景的
                        // invalidateSelf 同一 traversal
                        // 内一起重绘、同帧同相位；
                        // postInvalidate 是异步投递、落
                        // 到另一轮 traversal，双层跨帧
                        // 交替合成是史诗皮闪烁的共用环
                        // 嫌疑之一，就此摘除。
                        peer.invalidate();
                    } catch (Throwable ignored) {
                    }
                }
                // v1127: 每 40 tick（约 2s）外送一
                // 次相位回执（帧率口径不变，仅采样
                // 计数；sink 为空零动作）。
                if (tickCount % 40 == 0) {
                    PhaseSink sink = phaseSink;
                    if (sink != null) {
                        try {
                            sink.onPhase(skin.id,
                                    tickCount, drawCount,
                                    lastDrawMs,
                                    bmpRebuilds,
                                    surfaceRenderMaxMs);
                        } catch (Throwable ignored) {
                        }
                    }
                }
                if (handler != null) {
                    handler.postDelayed(this, 50);
                }
            }
        };

        public PanelBg(Skin skin, boolean white,
                float density) {
            this.skin = skin;
            // v1073 单一规格（覆盖机制①）：white 入
            // 参自此忽略——皮肤只有一套固定样子、强
            // 制覆盖黑/白两版普通皮肤，恒走皮肤自己
            // 的定版画法；用户深浅设置不读不写、窗
            // 口过后原样恢复。
            this.white = false;
            // v1065 总接管：alpha/圆角走规格定值
            // （skin.panelAlpha / panelRadiusDp），
            // 不再读用户的面板透明度/圆角滑杆。
            // v1124 例外（v1104 定版）：通用皮肤不
            // 锁数值——alpha/圆角改读用户滑杆现值
            // （面板透明度/圆角），与无皮 boxBg 同
            // 源；节日皮恒走规格定值不变。
            // v1126（wei 定版）：透明度两层分开
            // ——颜料实色是底（各景画家基底全矩形
            // 实色渐变、已逐款核）、滑杆是用户整
            // 体透明度层：全部皮肤（通用/节日/节
            // 气）在场时面板 alpha 一律读用户面板
            // 透明度滑杆，节日皮原 panelAlpha 定
            // 值接管退役；透明度 0% → alpha 255，
            // 配实色颜料面板全实。圆角维持原口
            // 径（通用读用户滑杆、节日读规格）。
            this.alpha = Math.round(
                    FeatureFlags.lightPanelAlphaPct()
                            * 255f / 100f);
            if (skin.common) {
                this.radiusPx = FeatureFlags
                        .lightPanelRadiusDp() * density;
            } else {
                this.radiusPx = skin.panelRadiusDp
                        * density;
            }
            this.density = density;
            fillP.setStyle(Paint.Style.FILL);
            strokeP.setStyle(Paint.Style.STROKE);
        }

        private float dp(float v) {
            return v * density;
        }

        @Override
        public void draw(Canvas cv) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) {
                return;
            }
            // v1127: 相位回执计数（见 tickCount 注）。
            drawCount++;
            lastDrawMs = System.currentTimeMillis();
            if (!b.equals(lastBounds)) {
                lastBounds = new Rect(b);
                shapePath.reset();
                shapePath.addRoundRect(new RectF(b),
                        radiusPx, radiusPx,
                        Path.Direction.CW);
            }
            // 底：v1067——规格带整幅景（sceneTop 非
            // 0，本版只有大雪）时整幅一幅画铺满：
            // drawSnowScene 一气呵成（天/月/远山/
            // 近岭/雪原/松/动态落雪），代 v1065 的
            // 「渐变 + 水印平铺 + 角压纹 + 粒子」拼
            // 贴分工——整幅画只作背景、小元素只落
            // 边框：景画完再压 drawSnowRim 的边框
            // 雪皮（雪冠/冰挂/角枝都在边框带里）。
            // 无景皮肤走原底 + 氛围光 + 水印旧路。
            // alpha/圆角走规格定值（总接管），白模
            // 式景走提亮变体守对比。
            boolean scene = skin.sceneTop != 0;
            if (scene) {
                // 景的浓度由规格 alpha 压（离屏层合
                // 成，画法本身不透明口径作画）。
                // v1127: layerBypass 三款（真机差分
                // 坏集）在 alpha=255 时直绘不走离屏
                // 层——255 下层合成应为恒等，摘掉这
                // 一环后全实由画家 FF 实色基底直接
                // 保证；alpha<255 仍走层路径。其余
                // 40 款逐字不变（见 layerBypass 注）。
                // v1131: 史诗皮（fxOverlay 八款）改
                // 走自有位图面合成（drawEpicSur-
                // face：景+边先渲进实例持有的位
                // 图，再以恒定 alpha 的 drawBitmap
                // 一次贴出）——摘掉 saveLayerAlpha
                // 离屏层这一共用合成环：wei 真机
                // 录屏逐帧实测（v1130 腊八）证闪
                // 烁是整幅景的有效 alpha 在面板全
                // 域同相位波动（平滑波 + 周期性全
                // 实跳变）、文字/卡片/壁纸均不参
                // 与，病灶只在景的层合成一环；位
                // 图面下每帧合成只剩一次 drawBit-
                // map、alpha 为构造实锁常数，无层
                // 可波动。位图面失败（尺寸异常/
                // OOM 等）回落下方原层路径，面板
                // 照常。其余 35 款（layerBypass
                // 三款含在内）逐字走原路径。
                boolean viaSurface = skin.fxOverlay
                        && drawEpicSurface(cv, b);
                if (!viaSurface) {
                    int saveA = (alpha >= 255
                            && skin.layerBypass)
                            ? cv.save()
                            : cv.saveLayerAlpha(
                                    new RectF(b), alpha);
                    drawSceneDispatch(cv, b);
                    cv.restoreToCount(saveA);
                }
                if (skin.dynamic != DYN_NONE
                        || skin.fxOverlay) {
                    // v1130: 史诗皮（fxOverlay）景/
                    // 覆盖层恒需节律——元宵/端午/七
                    // 夕规格 dynamic 为 NONE 也不许
                    // 冻景，闸门并上覆盖标记（帧率
                    // 仍是既有 50ms tick，不新增）。
                    startAnimIfNeeded();
                }
            } else {
                fillP.setColor(white
                        ? Color.argb(alpha, 255, 255, 255)
                        : Color.argb(alpha, 20, 24, 38));
                cv.drawPath(shapePath, fillP);
                int save = cv.save();
                cv.clipPath(shapePath);
                int ambA = white ? alpha / 10
                        : alpha / 7;
                ambP.setShader(new LinearGradient(
                        b.left, b.top, b.left,
                        b.top + b.height() * 0.55f,
                        withAlpha(skin.accent, ambA),
                        withAlpha(skin.accent, 0),
                        Shader.TileMode.CLAMP));
                cv.drawRect(b, ambP);
                ambP.setShader(null);
                // 水印纹：规格定值（skin.wmAlpha），
                // 不随面板透明度滑杆联动。
                drawWatermark(cv, b, skin, skin.wmAlpha,
                        density, wmP);
                // 动态粒子（慢、淡；面板关着
                // callback 断即停）。
                if (skin.dynamic != DYN_NONE) {
                    drawDynamic(cv, b, skin, density,
                            dynP);
                    startAnimIfNeeded();
                }
                // 春节云纹收边（底缘装饰，内容区不
                // 碰）。
                if ("spring".equals(skin.id)) {
                    drawCloudTrim(cv, b, density);
                }
                cv.restoreToCount(save);
            }
            // 描边：v1069 审计定根（wei 装 v1068 浅
            // 色模式截图质问「为什么还有边框」）——
            // 截图里雪壳之内那圈全周规整深线就是这
            // 段：PanelBg 在景画完后又沿盒轮廓描了
            // 一圈 skin.border（大雪=0xFF33506E 深
            // 石板蓝）；浅色分支还加粗加重（1.5dp/
            // alpha215），压在提亮的浅景上对比极
            // 强，看着就是一条原皮风格的规整边框；
            // 深色分支 1dp/alpha210 同色压深景、融
            // 进景里不显眼，故此前深色验过没露。
            // wei 定版「皮在场原边框不显示、用皮肤
            // 自己的边框」：带整幅景的皮肤（scene
            // Top 非 0）面板边框只剩 drawSnowRim
            // 的整圈雪壳，这圈规整描边整段停画；
            // 无景皮肤（本版无此表项）保留旧描边
            // 路。皮肤不在场时 PanelBg 根本不挂，
            // 原 boxBg（含白模式 2dp 黑边）逐值原
            // 样，不受影响。
            if (!scene) {
                // v1073 单一规格：无景皮肤（本版无此
                // 表项）描边也只走一套定值，不再按
                // 深浅分线宽/浓度两支。
                strokeP.setColor(withAlpha(
                        skin.border, 212));
                strokeP.setStrokeWidth(dp(1.2f));
                cv.drawPath(shapePath, strokeP);
            }
        }

        /** v1131: 景+边分派（自 PanelBg.draw 原
         * 内联链逐字抽出，层路径与位图面共用同一
         * 份分派，保证两路画家/参数/时序完全一
         * 致）。cv 为目标画布、b 为该画布内的局
         * 部坐标矩形。 */
        private void drawSceneDispatch(Canvas cv,
                Rect b) {
            if (skin.common) {
                // v1124: 通用皮整幅景 + 自有双
                // 线边（v1104 画法逐值移植）；浓
                // 度由调用方的合成 alpha 压（不
                // 锁数值）。
                drawCommonScene(cv, b, radiusPx,
                        skin, density, fillP,
                        System.currentTimeMillis());
                drawCommonRim(cv, b, skin,
                        radiusPx, density, wmP);
            } else if (isDaxue(skin)) {
                // 大雪专属整幅雪夜景 + 整圈雪壳
                // （v1067/v1068 定版画法不动）。
                drawSnowScene(cv, b, radiusPx, skin,
                        white, density, fillP,
                        System.currentTimeMillis(),
                        1.0f);
                drawSnowRim(cv, b, skin, white,
                        density, wmP, true, true,
                        radiusPx);
            } else if (isLaba(skin)) {
                // v1076 样板重做：腊八专属整幅
                // 景（陶土暖天 + 粥碗前景 + 热
                // 气，同 drawSnowScene 级的专
                // 属画法）+ 当节皮边。
                drawLabaScene(cv, b, radiusPx,
                        skin, density, fillP,
                        System.currentTimeMillis());
                drawSkinRim(cv, b, skin, radiusPx,
                        density, wmP, true);
            } else {
                // v1078 全量精修：其余 36 节走精
                // 修分派（节日逐套独立构图专属
                // 景、节气季节模板 + 逐节标志前
                // 景精画；分派未命中回落通用景）
                // + 当节皮边。
                drawRefinedScene(cv, b, radiusPx,
                        skin, density, fillP,
                        System.currentTimeMillis());
                drawSkinRim(cv, b, skin, radiusPx,
                        density, wmP, true);
            }
        }

        /** v1131: 史诗皮位图面合成——景+边先渲
         * 进实例持有的位图（每帧重渲、尺寸变才
         * 重建），再以 alpha=构造实锁值的 Paint
         * 一次 drawBitmap 贴到宿主画布。合成只
         * 剩一层位图贴出：没有 saveLayerAlpha
         * 离屏层的记录/重放，层 alpha 无从波动
         * （闪烁共用环摘除，实证见 draw 内注）。
         * 圆角由画家在位图内 refClip 自裁、位图
         * 角外天然透明，与层路径外观一致。任
         * 何失败回 false，调用方回落原层路径。 */
        private boolean drawEpicSurface(Canvas cv,
                Rect b) {
            try {
                int w = b.width();
                int h = b.height();
                if (w <= 0 || h <= 0) {
                    return false;
                }
                // v1132: 上一帧退役的位图到本帧入
                // 口才回收（显示列表引用已过帧，
                // 见 retiredBmp 注）。v1133: 基底
                // 位图同口径。
                if (retiredBmp != null) {
                    retiredBmp.recycle();
                    retiredBmp = null;
                }
                if (retiredABmp != null) {
                    retiredABmp.recycle();
                    retiredABmp = null;
                }
                if (retiredBBmp != null) {
                    retiredBBmp.recycle();
                    retiredBBmp = null;
                }
                if (sceneBmp == null
                        || sceneBmp.getWidth() != w
                        || sceneBmp.getHeight() != h) {
                    String why = sceneBmp == null
                            ? "create" : "resize "
                            + sceneBmp.getWidth()
                            + "x"
                            + sceneBmp.getHeight()
                            + "->" + w + "x" + h;
                    // 旧图先退役、不当帧回收；新图
                    // 建好并在本帧内完整渲完才贴出
                    // （双缓冲兜底：重建帧无空图）。
                    if (sceneBmp != null) {
                        retiredBmp = sceneBmp;
                    }
                    sceneBmp = android.graphics.Bitmap
                            .createBitmap(w, h,
                                    android.graphics
                                            .Bitmap.Config
                                            .ARGB_8888);
                    sceneCanvas = new Canvas(sceneBmp);
                    bmpRebuilds++;
                    lastRebuildWhy = why;
                    RebuildSink rs = rebuildSink;
                    if (rs != null) {
                        try {
                            rs.onRebuild(skin.id,
                                    bmpRebuilds, why,
                                    w, h,
                                    startMs > 0
                                            ? System
                                                    .currentTimeMillis()
                                                    - startMs
                                            : -1);
                        } catch (Throwable ignored) {
                        }
                    }
                }
                // v1133: 静态基底（尺寸变才重建、
                // 不计入逐帧渲染耗时统计——统计口
                // 径是稳态每帧成本）。
                Rect local = new Rect(0, 0, w, h);
                long tMs = System
                        .currentTimeMillis();
                if (baseABmp == null
                        || baseABmp.getWidth() != w
                        || baseABmp.getHeight() != h) {
                    String why = baseABmp == null
                            ? "baseA create"
                            : "baseA resize "
                            + baseABmp.getWidth()
                            + "x"
                            + baseABmp.getHeight()
                            + "->" + w + "x" + h;
                    if (baseABmp != null) {
                        retiredABmp = baseABmp;
                    }
                    baseABmp = android.graphics
                            .Bitmap.createBitmap(w, h,
                                    android.graphics
                                            .Bitmap.Config
                                            .ARGB_8888);
                    baseACanvas = new Canvas(
                            baseABmp);
                    baseABmp.eraseColor(0);
                    drawEpicSegment(baseACanvas,
                            local, radiusPx, skin,
                            density, fillP, tMs,
                            SEG_A);
                    baseRebuilds++;
                    fireRebuild(why, w, h);
                }
                boolean hasB = epicHasBaseB(skin);
                Rect cropB = hasB
                        ? epicBaseBCrop(skin, w, h)
                        : null;
                int bwB = hasB ? (cropB != null
                        ? cropB.width() : w) : 0;
                int bhB = hasB ? (cropB != null
                        ? cropB.height() : h) : 0;
                if (hasB && (baseBBmp == null
                        || baseBBmp.getWidth() != bwB
                        || baseBBmp.getHeight()
                                != bhB)) {
                    String why = baseBBmp == null
                            ? "baseB create"
                            : "baseB resize "
                            + baseBBmp.getWidth()
                            + "x"
                            + baseBBmp.getHeight()
                            + "->" + bwB + "x" + bhB;
                    if (baseBBmp != null) {
                        retiredBBmp = baseBBmp;
                    }
                    baseBBmp = android.graphics
                            .Bitmap.createBitmap(bwB,
                                    bhB,
                                    android.graphics
                                            .Bitmap.Config
                                            .ARGB_8888);
                    baseBCanvas = new Canvas(
                            baseBBmp);
                    if (cropB != null) {
                        baseBCanvas.translate(
                                -cropB.left,
                                -cropB.top);
                    }
                    baseBBmp.eraseColor(0);
                    drawEpicSegment(baseBCanvas,
                            local, radiusPx, skin,
                            density, fillP, tMs,
                            SEG_B);
                    baseRebuilds++;
                    fireRebuild(why, w, h);
                }
                if (!hasB && baseBBmp != null) {
                    retiredBBmp = baseBBmp;
                    baseBBmp = null;
                    baseBCanvas = null;
                }
                // 每帧合成：基底贴入 + 动态段活画
                // + 边框活画（边框原在分派尾、次
                // 序不变）。
                sceneBmp.eraseColor(0);
                long r0 = System.nanoTime();
                sceneCanvas.drawBitmap(baseABmp, 0,
                        0, segP);
                drawEpicSegment(sceneCanvas, local,
                        radiusPx, skin, density,
                        fillP, tMs, SEG_D1);
                if (hasB && baseBBmp != null) {
                    sceneCanvas.drawBitmap(baseBBmp,
                            cropB != null
                                    ? cropB.left : 0,
                            cropB != null
                                    ? cropB.top : 0,
                            segP);
                }
                drawEpicSegment(sceneCanvas, local,
                        radiusPx, skin, density,
                        fillP, tMs, SEG_D2);
                drawSkinRim(sceneCanvas, local,
                        skin, radiusPx, density,
                        wmP, true);
                surfaceRenderLastMs =
                        (System.nanoTime() - r0)
                                / 1000000L;
                if (surfaceRenderLastMs
                        > surfaceRenderMaxMs) {
                    surfaceRenderMaxMs =
                            surfaceRenderLastMs;
                }
                bmpP.setAlpha(alpha);
                cv.drawBitmap(sceneBmp, b.left,
                        b.top, bmpP);
                return true;
            } catch (Throwable t) {
                // v1132: 退役图已回收而 sceneBmp
                // 还指着它时（建新图失败的边角），
                // 摘掉死引用，下帧走 create 重建，
                // 不让 eraseColor 在回收图上连环抛。
                // v1133: 基底位图同摘。
                if (sceneBmp != null
                        && sceneBmp.isRecycled()) {
                    sceneBmp = null;
                    sceneCanvas = null;
                }
                if (baseABmp != null
                        && baseABmp.isRecycled()) {
                    baseABmp = null;
                    baseACanvas = null;
                }
                if (baseBBmp != null
                        && baseBBmp.isRecycled()) {
                    baseBBmp = null;
                    baseBCanvas = null;
                }
                return false;
            }
        }

        /** v1133: 基底重建外送（与 sceneBmp 重
         * 建同走 RebuildSink，reason 带 baseA/
         * baseB 前缀、n 为基底计数）。 */
        private void fireRebuild(String why, int w,
                int h) {
            RebuildSink rs = rebuildSink;
            if (rs != null) {
                try {
                    rs.onRebuild(skin.id,
                            baseRebuilds, why, w, h,
                            startMs > 0
                                    ? System
                                            .currentTimeMillis()
                                            - startMs
                                    : -1);
                } catch (Throwable ignored) {
                }
            }
        }

        private void drawCloudTrim(Canvas cv, Rect b,
                float density) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setStyle(Paint.Style.FILL);
            p.setColor(withAlpha(skin.accent2, 66));
            float base = b.bottom - dp(2);
            float[] centers = {b.left + b.width() * 0.16f,
                    b.left + b.width() * 0.5f,
                    b.left + b.width() * 0.84f};
            for (float cx : centers) {
                cv.drawCircle(cx - dp(9), base - dp(3),
                        dp(7), p);
                cv.drawCircle(cx, base - dp(6), dp(10), p);
                cv.drawCircle(cx + dp(9), base - dp(3),
                        dp(7), p);
            }
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1));
            p.setColor(withAlpha(skin.accent2, 120));
            cv.drawLine(b.left + dp(6), base,
                    b.right - dp(6), base, p);
        }

        private void startAnimIfNeeded() {
            if (animating || getCallback() == null) {
                return;
            }
            animating = true;
            startMs = System.currentTimeMillis();
            if (handler == null) {
                handler = new Handler(Looper.getMainLooper());
            }
            handler.postDelayed(tick, 50);
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            super.onBoundsChange(bounds);
            // v1126: 面板换尺寸/重挂宿主时若 tick
            // 已停摆而皮仍是动态款，在此复活驱动
            // （startAnimIfNeeded 自带闸门：在跑则
            // 空转返回）。v1130: 闸门并 fxOverlay
            // （同 draw 内景分支口径）。
            if (skin.dynamic != DYN_NONE
                    || skin.fxOverlay) {
                startAnimIfNeeded();
            }
        }

        @Override
        public void setAlpha(int a) {
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /** v1128: 覆盖层标识（回执用）：该皮有覆盖
     * 特效时回其 id，否则回 "none"。 */
    public static String fxOverlayTag(Skin s) {
        return (s != null && s.fxOverlay) ? s.id
                : "none";
    }

    /** v1131: 景合成面标识（回执用）：史诗皮
     * （fxOverlay）走位图面回 "bitmap"，其余回
     * "layer"（saveLayerAlpha 原路径）。 */
    public static String surfaceTag(Skin s) {
        return (s != null && s.fxOverlay)
                ? "bitmap" : "layer";
    }

    // ---------- v1148 春节特效升档：点击状态与共用小件 ----------

    /** v1148 F/G: 点击特效目标（面板/药丸/呼吸
     * 灯本体）。状态只存最近一次点击的时刻与归
     * 一化坐标，各画家在自己的 draw 里按相位自
     * 行求值——只叠视觉、不进任何触摸判定。 */
    public static final int TAP_PANEL = 1;
    public static final int TAP_PILL = 2;
    public static final int TAP_DOT = 3;
    private static volatile long springTapAtMs;
    private static volatile int springTapKind;
    private static volatile float springTapFx;
    private static volatile float springTapFy;

    /** v1148: 宿主在既有触摸回执里观察到一次点
     * 击时打点（纯记录、零拦截）。fx/fy 为目标面
     * 内的归一化坐标（药丸/呼吸灯不用、传 0）。 */
    public static void fireSpringTap(int kind,
            float fx, float fy) {
        springTapKind = kind;
        springTapFx = fx;
        springTapFy = fy;
        springTapAtMs = System.currentTimeMillis();
    }

    /** 点击后相位（0..1，窗口 900ms 对齐 F 节
     * 一次性动画时长）；无有效点击回 -1。 */
    static float springTapAge(long now, int kind) {
        if (springTapAtMs <= 0
                || springTapKind != kind) {
            return -1f;
        }
        long d = now - springTapAtMs;
        if (d < 0 || d > 900) {
            return -1f;
        }
        return d / 900f;
    }

    static float springTapFx() {
        return springTapFx;
    }

    static float springTapFy() {
        return springTapFy;
    }

    // ---------- v1158: 七节升四级 + 节气抽签 8 款升三级 ----------

    /** v1158 甲批：升四级的七大传统节日（春节
     * 已在四级、不在本表）。 */
    static boolean isFx4Fest(Skin s) {
        if (s == null) {
            return false;
        }
        switch (s.id) {
            case "laba":
            case "yuanxiao":
            case "qingming":
            case "duanwu":
            case "qixi":
            case "zhongqiu":
            case "chongyang":
                return true;
            default:
                return false;
        }
    }

    /** v1158 乙批：节气抽签中签升三级的 8 款
     * （立春/雨水/芒种/小暑/立秋/寒露/冬至/小
     * 寒；清明属节日四级线、不入本表）。 */
    static boolean isTerm3(Skin s) {
        if (s == null) {
            return false;
        }
        switch (s.id) {
            case "lichun":
            case "yushui":
            case "mangzhong":
            case "xiaoshu":
            case "liqiu":
            case "hanlu":
            case "dongzhi":
            case "xiaohan":
                return true;
            default:
                return false;
        }
    }

    // ---------- v1159: 新四款通用皮分档判定 ----------

    /** v1159 二级（静态全皮）：竹林听雨/水墨
     * 远山——四件套全齐、画面与套皮全静态。 */
    static boolean isCommon2(Skin s) {
        if (s == null) {
            return false;
        }
        switch (s.id) {
            case "zhulin":
            case "shuimo":
                return true;
            default:
                return false;
        }
    }

    /** v1159 三级（动态套皮）：荧光海湾——动
     * 只走场景/套皮自身，无 FX 覆盖层与点击
     * 特效。 */
    static boolean isCommon3(Skin s) {
        return s != null && "yingguang".equals(s.id);
    }

    /** v1159 四级（全特效皮）：彩虹山峦——
     * FX 覆盖层/边框跑光/点击棱镜迸溅/入场
     * 编排，对齐春节标杆。 */
    static boolean isCommon4(Skin s) {
        return s != null && "caihong".equals(s.id);
    }

    /** v1168: 1 级皮判据——COMMON 组原六款通用
     * 皮（曜石/月白/青岚/深海/睡莲/星夜）。依据
     * 是皮肤定义自身的归属：COMMON 表成员
     * （common 标记）且不属 v1159 新四款分档
     * （isCommon2/3/4）；不按名字清单判。呼吸
     * 灯色接管分流专用（见 dotColorOrMinus1）：
     * 注意 v1159 四款虽在通用组展示，档位是
     * 2/3/4、不进本判据（维持接管）。 */
    static boolean isTier1Common(Skin s) {
        return s != null && s.common
                && !isNewCommon(s);
    }

    /** v1159: 四款新通用皮总判据（宿主呼吸灯
     * 套皮接管口专用：老六款通用皮维持 v1104
     * 口径、不进本判据）。 */
    public static boolean isNewCommon(Skin s) {
        return isCommon2(s) || isCommon3(s)
                || isCommon4(s);
    }

    /** v1158 F: 通用点击状态（七节四级专用，
     * 与春节 springTap 同构：只存最近一次点击
     * 的皮 id/时刻/归一化坐标，画家按相位自求
     * 值——只叠视觉、不进任何触摸判定；三级节
     * 气不带点击特效、不走本状态）。 */
    private static volatile String skinTapId;
    private static volatile long skinTapAtMs;
    private static volatile int skinTapKind;
    private static volatile float skinTapFxV;
    private static volatile float skinTapFyV;

    public static void fireSkinTap(String skinId,
            int kind, float fx, float fy) {
        skinTapId = skinId;
        skinTapKind = kind;
        skinTapFxV = fx;
        skinTapFyV = fy;
        skinTapAtMs = System.currentTimeMillis();
    }

    /** 点击后相位（0..1，窗口 900ms）；无有效
     * 点击回 -1。 */
    static float skinTapAge(String skinId,
            long now, int kind) {
        if (skinTapAtMs <= 0
                || skinTapKind != kind
                || skinId == null
                || !skinId.equals(skinTapId)) {
            return -1f;
        }
        long d = now - skinTapAtMs;
        if (d < 0 || d > 900) {
            return -1f;
        }
        return d / 900f;
    }

    static float skinTapFx() {
        return skinTapFxV;
    }

    static float skinTapFy() {
        return skinTapFyV;
    }

    /** v1158 共用：正弦包络（0→1→0，x 截断
     * 0..1）。 */
    static float sinEnv(float x) {
        if (x <= 0f || x >= 1f) {
            return 0f;
        }
        return (float) Math.sin(Math.PI * x);
    }

    /** v1158 种子伪随机（与覆盖层同惯例：黄金
     * 分割错相、无状态）。 */
    private static float fxSeed(int i, float salt) {
        float v = (i * 0.61803f + salt) % 1f;
        return v < 0 ? v + 1f : v;
    }

    /** v1158 甲批 A–C+E+H: 七节四级场景特效层
     * ——挂在既有景本体之上（分段路 D2/FULL
     * 尾、整幅路 FULL 尾各一次），构图与景本
     * 体一字不动、只叠特效。逐款图元账按预览
     * A+B+C+E：腊八 80 / 元宵 84 / 清明 76 /
     * 端午 80 / 七夕 82 / 中秋 82 / 重阳 78
     * （D 覆盖层与 F 点击在 PanelFxView 侧、
     * I/J 在药丸侧、G 在呼吸灯侧，合计与预览
     * 常驻账对齐：100/104/98/100/102/102/98）。
     * 全部相位函数、无状态累积（H 编排同）。 */
    static void drawFest4SceneFx(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs) {
        if (skin == null || b.width() <= 0
                || b.height() <= 0) {
            return;
        }
        switch (skin.id) {
            case "laba":
                fxLaba(cv, b, density, p, tMs);
                break;
            case "yuanxiao":
                fxYuanxiao(cv, b, density, p, tMs);
                break;
            case "qingming":
                fxQingming(cv, b, density, p, tMs);
                break;
            case "duanwu":
                fxDuanwu(cv, b, density, p, tMs);
                break;
            case "qixi":
                fxQixi(cv, b, density, p, tMs);
                break;
            case "zhongqiu":
                fxZhongqiu(cv, b, density, p, tMs);
                break;
            case "chongyang":
                fxChongyang(cv, b, density, p, tMs);
                break;
            default:
                break;
        }
    }

    /** 腊八 A32+B26+C8+E14=80: 三层火舌 12 +
     * 粥泡 10 + 蒸汽柱 8（+泡破涟漪随泡计）；
     * 火星远 8 + 近 5×2 + 蒸汽团 4×2；灶口光
     * 晕三级 3 + 锅沿流光 1 + 蒸汽顶晕 2 + 面
     * 板暖扫 1 + 灶口芯光 1；竹编逐格 10 + 四
     * 角火点 4。H: 每 8s 风箱激励（焰高/汽速
     * 同冲后衰减）。热自下而上、无绽放。 */
    private static void fxLaba(Canvas cv, Rect b,
            float density, Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        int save = refClip(cv, b, Math.min(w, h)
                * 0.05f);
        float u = density;
        // H 风箱：8s 周期、冲程 1.1s 正弦包络。
        long bellPh = tMs % 8000L;
        float bellows = bellPh < 1100L
                ? sinEnv(bellPh / 1100f) : 0f;
        float mouthY = b.bottom - h * 0.115f;
        float mouthCx = b.left + w * 0.5f;
        // C 灶口光晕三级（3.2s 呼吸、近亮远暗）。
        float br = 0.5f + 0.5f * (float) Math.sin(
                tMs * 2 * Math.PI / 3200.0);
        for (int i = 0; i < 3; i++) {
            drawFxGlow(cv, mouthCx, mouthY,
                    w * (0.16f + i * 0.10f),
                    0xFFFF8A3C, Math.round((46f
                            - i * 13f) * (0.7f
                            + 0.5f * br)), p);
        }
        // A 火舌 12 条：三层分相位（周期 1.1–
        // 1.7s 种子定），泪滴 path 内亮外透。
        for (int i = 0; i < 12; i++) {
            float sd = fxSeed(i, 0.13f);
            float fx = b.left + w * (0.335f
                    + 0.33f * fxSeed(i, 0.47f));
            float layer = i % 3;
            float per = 1100f + sd * 600f;
            float ph = 0.5f + 0.5f * (float) Math
                    .sin(tMs * 2 * Math.PI / per
                            + sd * 6.28f);
            float fh = h * (0.045f + layer * 0.016f)
                    * (0.75f + 0.55f * ph)
                    * (1f + 0.6f * bellows);
            float fw = w * 0.016f * (1f
                    - layer * 0.18f);
            int col = layer == 0 ? 0xFFFFD98A
                    : layer == 1 ? 0xFFFF9A4A
                            : 0xFFF0762A;
            Path fl = new Path();
            fl.moveTo(fx - fw, mouthY);
            fl.quadTo(fx - fw * 0.9f,
                    mouthY - fh * 0.55f,
                    fx + (ph - 0.5f) * fw * 0.8f,
                    mouthY - fh);
            fl.quadTo(fx + fw * 0.9f,
                    mouthY - fh * 0.55f,
                    fx + fw, mouthY);
            fl.close();
            p.setStyle(Paint.Style.FILL);
            p.setColor(withAlpha(col, Math.round(
                    150f + 80f * ph - layer * 22f)));
            cv.drawPath(fl, p);
        }
        // C 灶口芯光 1。
        drawFxGlow(cv, mouthCx, mouthY, w * 0.07f,
                0xFFFFE9B0, Math.round(90f
                        + 60f * br), p);
        // A 粥泡 10: 粥面带（灶口上方薄带）涨—
        // 破 0.9s 错峰、破时一圈涟漪。
        float surfY = mouthY - h * 0.045f;
        for (int i = 0; i < 10; i++) {
            float sd = fxSeed(i, 0.71f);
            float ph = ((tMs + (long) (sd * 900f))
                    % 900L) / 900f;
            float bx = b.left + w * (0.36f
                    + 0.28f * fxSeed(i, 0.29f));
            float brad = u * (1.2f + 2.6f * ph);
            if (ph < 0.78f) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(withAlpha(0xFFFFE9C4,
                        Math.round(120f * (0.4f
                                + 0.6f * ph))));
                cv.drawCircle(bx, surfY
                        - brad * 0.4f, brad, p);
            } else {
                float rp = (ph - 0.78f) / 0.22f;
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(u * 0.8f);
                p.setColor(withAlpha(0xFFFFE9C4,
                        Math.round(110f * (1f - rp))));
                cv.drawCircle(bx, surfY,
                        brad * (1f + rp * 1.6f), p);
                p.setStyle(Paint.Style.FILL);
            }
        }
        // B 蒸汽团远层 4×2（大而透、升顶淡出）
        // + A 蒸汽柱芯 8 团中轴盘旋（6s/程）。
        for (int i = 0; i < 4; i++) {
            float sd = fxSeed(i, 0.91f);
            float ph = ((tMs + (long) (sd * 9000f))
                    % 9000L) / 9000f;
            float cy = b.bottom - h * 0.16f
                    - ph * h * 0.62f;
            float cx = b.left + w * (0.30f
                    + 0.4f * fxSeed(i, 0.53f))
                    + (float) Math.sin(ph * 5f
                            + sd * 6.28f) * w * 0.03f;
            float rr = w * (0.05f + ph * 0.075f);
            drawFxGlow(cv, cx, cy, rr, 0xFFFFEED2,
                    Math.round(30f * sinEnv(ph)), p);
            drawFxGlow(cv, cx - rr * 0.3f,
                    cy - rr * 0.2f, rr * 0.55f,
                    0xFFFFF6E4, Math.round(22f
                            * sinEnv(ph)), p);
        }
        for (int i = 0; i < 8; i++) {
            float sd = fxSeed(i, 0.37f);
            float ph = ((tMs + (long) (sd * 6000f))
                    % 6000L) / 6000f;
            float cy = b.bottom - h * 0.17f
                    - ph * h * 0.66f;
            float cx = mouthCx + (float) Math.sin(
                    ph * 6.28f * 1.5f + sd * 6.28f)
                    * u * 8f * (0.4f + ph);
            drawFxGlow(cv, cx, cy, w * (0.028f
                    + ph * 0.03f), 0xFFFFF1DC,
                    Math.round(52f * sinEnv(ph)), p);
        }
        // C 蒸汽顶光晕 2 盘。
        drawFxGlow(cv, b.left + w * 0.42f,
                b.top + h * 0.13f, w * 0.09f,
                0xFFFFEED2, Math.round(20f
                        + 12f * br), p);
        drawFxGlow(cv, b.left + w * 0.60f,
                b.top + h * 0.10f, w * 0.07f,
                0xFFFFEED2, Math.round(16f
                        + 10f * br), p);
        // B 火星：远 8 缓升 + 近 5×2（晕+芯、
        // 升速 1.8 倍），全上升向。
        for (int i = 0; i < 8; i++) {
            float sd = fxSeed(i, 0.61f);
            float ph = ((tMs + (long) (sd * 7000f))
                    % 7000L) / 7000f;
            float px = b.left + w * (0.28f
                    + 0.44f * fxSeed(i, 0.83f))
                    + (float) Math.sin(ph * 4f
                            + sd * 6.28f) * u * 3f;
            float py = b.bottom - h * 0.13f
                    - ph * h * 0.55f;
            p.setColor(withAlpha(0xFFFFB35E,
                    Math.round(120f * sinEnv(ph))));
            cv.drawCircle(px, py, u * 1.1f, p);
        }
        for (int i = 0; i < 5; i++) {
            float sd = fxSeed(i, 0.23f);
            float ph = ((tMs + (long) (sd * 3900f))
                    % 3900L) / 3900f;
            float px = b.left + w * (0.34f
                    + 0.32f * fxSeed(i, 0.67f));
            float py = b.bottom - h * 0.13f
                    - ph * h * 0.5f;
            int a = Math.round(150f * sinEnv(ph));
            drawFxGlow(cv, px, py, u * 3.4f,
                    0xFFFF9A4A, a / 2, p);
            p.setColor(withAlpha(0xFFFFD98A, a));
            cv.drawCircle(px, py, u * 1.3f, p);
        }
        // C 锅沿暖光流 1（弧段绕灶口）+ 面板暖
        // 流光 9s 一扫（静默 6s、峰值 30）。
        float rimPh = (tMs % 5200L) / 5200f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(u * 1.4f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(withAlpha(0xFFFFC98A, 120));
        float rimA = rimPh * 360f;
        cv.drawArc(new RectF(mouthCx - w * 0.185f,
                mouthY - h * 0.035f,
                mouthCx + w * 0.185f,
                mouthY + h * 0.035f), rimA, 42f,
                false, p);
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
        long swPh = tMs % 9000L;
        if (swPh >= 6000L) {
            float prog = (swPh - 6000L) / 3000f;
            int sA = Math.round(30f * sinEnv(prog));
            if (sA > 2) {
                float cx = b.left - w * 0.2f
                        + cubicBezier(prog, 0.45f,
                                0f, 0.25f, 1f)
                                * w * 1.4f;
                int sv = cv.save();
                cv.translate(cx, b.top + h / 2f);
                cv.rotate(16f);
                float bw2 = w * 0.22f;
                p.setShader(new LinearGradient(
                        -bw2 / 2f, 0, bw2 / 2f, 0,
                        new int[]{withAlpha(
                                        0xFFFFD9A0, 0),
                                withAlpha(
                                        0xFFFFD9A0, sA),
                                withAlpha(
                                        0xFFFFD9A0, 0)},
                        new float[]{0f, 0.5f, 1f},
                        Shader.TileMode.CLAMP));
                cv.drawRect(-bw2 / 2f, -h, bw2 / 2f,
                        h, p);
                p.setShader(null);
                cv.restoreToCount(sv);
            }
        }
        // E 竹编逐格 10（下缘格点轮替通暖光）
        // + 四角火点 4。
        int lit = (int) ((tMs / 700L) % 10L);
        for (int i = 0; i < 10; i++) {
            float gx = b.left + w * (0.08f
                    + i * 0.0933f);
            boolean on = i == lit
                    || i == (lit + 9) % 10;
            int a = on ? 165 : 46;
            p.setColor(withAlpha(0xFFFFB35E, a));
            cv.drawCircle(gx, b.bottom - u * 3.2f,
                    u * 1.5f, p);
        }
        float[][] corners = {{0.035f, 0.05f},
                {0.965f, 0.05f}, {0.035f, 0.95f},
                {0.965f, 0.95f}};
        for (int i = 0; i < 4; i++) {
            float tw = 0.5f + 0.5f * (float) Math
                    .sin(tMs * 2 * Math.PI / 2400.0
                            + i * 1.7f);
            drawFxGlow(cv, b.left + w * corners[i][0],
                    b.top + h * corners[i][1],
                    u * 5f, 0xFFFF9A4A,
                    Math.round(40f + 40f * tw), p);
        }
        cv.restoreToCount(save);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
    }

    /** 元宵 A34+B26+C9+E15=84: 灯浪 18 点三
     * 波横扫（波周期 3.6s、逐波差 0.9s）+ 走
     * 马灯投影 10 片在底部剪影上缓转（14s/
     * 圈）+ 中央大灯光晕芯 6；光尘远 10 + 近
     * 5×2 + 彩屑 6；华盖晕 4 + 扫光 2 + 面板
     * 流光 1 + 剪影 rim 2；垂穗 5×2 + 跑边 2
     * + 瓦当 3。H: 每 11s 人潮风轻摇激励。
     * 多彩灯色、不加烟花（春节签名）。 */
    private static void fxYuanxiao(Canvas cv,
            Rect b, float density, Paint p,
            long tMs) {
        float w = b.width();
        float h = b.height();
        int save = refClip(cv, b, Math.min(w, h)
                * 0.05f);
        float u = density;
        int[] lampPal = {0xFFFF6B5E, 0xFFFFD166,
                0xFF5ED6C4, 0xFFFF9EC7, 0xFFFFB35E};
        // H 人潮风：11s 周期、冲程 1.6s。
        long windPh = tMs % 11000L;
        float wind = windPh < 1600L
                ? sinEnv(windPh / 1600f) : 0f;
        float sway = (float) Math.sin(tMs
                * 2 * Math.PI / 3600.0) * 0.5f
                + wind * (float) Math.sin(tMs
                        * 2 * Math.PI / 900.0);
        // A 灯浪 18 点：三排华盖灯点、亮度 =
        // 横向波（三波相位差 0.9s）。
        for (int i = 0; i < 18; i++) {
            int row = i / 6;
            int colI = i % 6;
            float lx = b.left + w * (0.10f
                    + colI * 0.16f) + sway * u * 2f
                    * (row + 1) * 0.4f;
            float ly = b.top + h * (0.055f
                    + row * 0.052f);
            float wave = 0.5f + 0.5f * (float) Math
                    .sin(tMs * 2 * Math.PI / 3600.0
                            - colI * 0.9f
                            - row * (0.9f / 3.6f)
                                    * 6.28f * 0.25f);
            int col = lampPal[(i + row) % 5];
            // 灯点以径向晕盘单图元呈现（盘心自
            // 亮、读作灯芯），账归 A 的 18 点。
            drawFxGlow(cv, lx, ly, u * (5.5f
                    + 2.5f * wave), col,
                    Math.round(88f + 120f * wave), p);
        }
        // A 中央大灯光晕芯 6（分级同心）。
        float ccx = b.left + w * 0.5f
                + sway * u * 1.5f;
        float ccy = b.top + h * 0.115f;
        float cbr = 0.5f + 0.5f * (float) Math.sin(
                tMs * 2 * Math.PI / 2800.0);
        for (int i = 0; i < 6; i++) {
            drawFxGlow(cv, ccx, ccy, u * (4f
                    + i * 3.1f), i % 2 == 0
                            ? 0xFFFFD166 : 0xFFFF9EC7,
                    Math.round((64f - i * 9f)
                            * (0.7f + 0.5f * cbr)),
                    p);
        }
        // A 走马灯投影 10 片：底部剪影带上缓
        // 转的光影椭圆（14s/圈、横移回绕）。
        for (int i = 0; i < 10; i++) {
            float ph = ((tMs + i * 1400L) % 14000L)
                    / 14000f;
            float px = b.left + w * (1.06f
                    - ph * 1.12f);
            float py = b.bottom - h * (0.075f
                    + (i % 3) * 0.018f);
            int col = lampPal[i % 5];
            int sv = cv.save();
            cv.translate(px, py);
            cv.scale(1.7f, 0.62f);
            drawFxGlow(cv, 0, 0, u * 6.4f, col,
                    Math.round(66f * sinEnv(ph)), p);
            cv.restoreToCount(sv);
        }
        // C 华盖光晕 4 团分级呼吸。
        for (int i = 0; i < 4; i++) {
            float gx = b.left + w * (0.16f
                    + i * 0.225f);
            float gb = 0.5f + 0.5f * (float) Math
                    .sin(tMs * 2 * Math.PI / 3400.0
                            + i * 1.9f);
            drawFxGlow(cv, gx, b.top + h * 0.10f,
                    w * 0.085f, lampPal[i % 5],
                    Math.round(22f + 20f * gb), p);
        }
        // B 光尘远 10 缓降 + 近 5×2 + 彩屑 6
        // 翻转飘落（红/青/粉）。
        for (int i = 0; i < 10; i++) {
            float sd = fxSeed(i, 0.17f);
            float ph = ((tMs + (long) (sd * 12000f))
                    % 12000L) / 12000f;
            float px = b.left + w * fxSeed(i, 0.31f)
                    + (float) Math.sin(ph * 5f
                            + sd * 6.28f) * u * 4f;
            float py = b.top + ph * h * 0.94f;
            p.setColor(withAlpha(0xFFFFE9C4,
                    Math.round(80f * sinEnv(ph))));
            cv.drawCircle(px, py, u * 1.0f, p);
        }
        for (int i = 0; i < 5; i++) {
            float sd = fxSeed(i, 0.57f);
            float ph = ((tMs + (long) (sd * 9000f))
                    % 9000L) / 9000f;
            float px = b.left + w * fxSeed(i, 0.73f);
            float py = b.top + ph * h * 0.92f;
            int a = Math.round(120f * sinEnv(ph));
            drawFxGlow(cv, px, py, u * 3.6f,
                    lampPal[i % 5], a / 2, p);
            p.setColor(withAlpha(0xFFFFF2D8, a));
            cv.drawCircle(px, py, u * 1.25f, p);
        }
        int[] confPal = {0xFFFF6B5E, 0xFF5ED6C4,
                0xFFFF9EC7};
        for (int i = 0; i < 6; i++) {
            float sd = fxSeed(i, 0.41f);
            float ph = ((tMs + (long) (sd * 10000f))
                    % 10000L) / 10000f;
            float px = b.left + w * fxSeed(i, 0.89f)
                    + (float) Math.sin(ph * 6f
                            + sd * 6.28f) * u * 5f;
            float py = b.top + ph * h * 0.9f;
            int sv = cv.save();
            cv.translate(px, py);
            cv.rotate(ph * 300f + sd * 180f);
            float sq = (float) Math.abs(Math.cos(
                    ph * 9f + sd * 6.28f));
            p.setColor(withAlpha(confPal[i % 3],
                    Math.round(130f * sinEnv(ph))));
            cv.drawRect(-u * 1.5f, -u * 1.5f * sq
                    - u * 0.3f, u * 1.5f, u * 1.5f
                    * sq + u * 0.3f, p);
            cv.restoreToCount(sv);
        }
        // C 走马灯扫光 2 道（斜带缓移）。
        for (int i = 0; i < 2; i++) {
            float ph = ((tMs + i * 3500L) % 7000L)
                    / 7000f;
            int sA = Math.round(26f * sinEnv(ph));
            if (sA > 2) {
                float cx = b.left - w * 0.15f
                        + cubicBezier(ph, 0.45f, 0f,
                                0.25f, 1f) * w * 1.3f;
                int sv = cv.save();
                cv.translate(cx, b.top + h / 2f);
                cv.rotate(18f);
                float bw2 = w * 0.16f;
                p.setShader(new LinearGradient(
                        -bw2 / 2f, 0, bw2 / 2f, 0,
                        new int[]{withAlpha(
                                        0xFFFFD9E8, 0),
                                withAlpha(
                                        0xFFFFD9E8, sA),
                                withAlpha(
                                        0xFFFFD9E8, 0)},
                        new float[]{0f, 0.5f, 1f},
                        Shader.TileMode.CLAMP));
                cv.drawRect(-bw2 / 2f, -h, bw2 / 2f,
                        h, p);
                p.setShader(null);
                cv.restoreToCount(sv);
            }
        }
        // C 剪影 rim 光 2（底带两道横光）。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(u * 1.1f);
        p.setColor(withAlpha(0xFFFFC4D6, 66));
        cv.drawLine(b.left + w * 0.06f,
                b.bottom - h * 0.115f,
                b.right - w * 0.06f,
                b.bottom - h * 0.115f, p);
        p.setColor(withAlpha(0xFFBFE8FF, 44));
        cv.drawLine(b.left + w * 0.10f,
                b.bottom - h * 0.028f,
                b.right - w * 0.10f,
                b.bottom - h * 0.028f, p);
        p.setStyle(Paint.Style.FILL);
        // E 垂穗 5 组×2（上缘轮替明灭）+ 彩光
        // 跑边 2 段 + 瓦当微光 3。
        int litG = (int) ((tMs / 620L) % 5L);
        for (int i = 0; i < 5; i++) {
            float gx = b.left + w * (0.14f
                    + i * 0.18f);
            float gy = b.top + u * 4.4f;
            boolean on = i == litG
                    || i == (litG + 4) % 5;
            int col = lampPal[i % 5];
            drawFxGlow(cv, gx, gy, u * 4.6f, col,
                    on ? 130 : 44, p);
            p.setColor(withAlpha(col, on ? 235
                    : 130));
            cv.drawCircle(gx, gy, u * 1.5f, p);
        }
        float runPh = (tMs % 6000L) / 6000f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(u * 1.5f);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int s = 0; s < 2; s++) {
            float cx = b.left + ((runPh + s * 0.5f)
                    % 1f) * w;
            p.setColor(withAlpha(lampPal[(s * 2
                    + (int) (runPh * 5f)) % 5], 130));
            cv.drawLine(cx - w * 0.045f, b.top
                    + u * 1.6f, cx + w * 0.045f,
                    b.top + u * 1.6f, p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 3; i++) {
            float tw = 0.5f + 0.5f * (float) Math
                    .sin(tMs * 2 * Math.PI / 2600.0
                            + i * 2.2f);
            p.setColor(withAlpha(0xFFFFD166,
                    Math.round(60f + 70f * tw)));
            cv.drawCircle(b.left + w * (0.30f
                    + i * 0.20f), b.bottom - u * 3f,
                    u * 1.4f, p);
        }
        cv.restoreToCount(save);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
    }

    /** 清明 A32+B26+C7+E11=76: 近雨 16 斜落
     * + 涟漪 8 扩散 + 雾团 8 横移；远雨 14 +
     * 近雨 8 + 雾丝 4；水光 2 + 雾晕 3 + 柳叶
     * 光 1 + 雾扫 1（峰值 alpha 22、全场最
     * 低）；柳线流光 2 + 嫩芽 4×2 + 水纹 1。
     * 唯一浅底：深青雨丝、无发光粒子、靠密
     * 度层次。H: 每 9s 一阵稍密的雨（相位调
     * 制雨速/亮度、不增图元）。 */
    private static void fxQingming(Canvas cv,
            Rect b, float density, Paint p,
            long tMs) {
        float w = b.width();
        float h = b.height();
        int save = refClip(cv, b, Math.min(w, h)
                * 0.05f);
        float u = density;
        // H 雨阵疏密：9s 相位调制。
        float dense = 0.75f + 0.45f * (0.5f
                + 0.5f * (float) Math.sin(tMs
                        * 2 * Math.PI / 9000.0));
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        // B 远雨 14（细淡）+ 近雨 8（稍粗稍快）。
        for (int i = 0; i < 14; i++) {
            float sd = fxSeed(i, 0.19f);
            float ph = ((tMs + (long) (sd * 2600f))
                    % 2600L) / 2600f;
            float px = b.left + w * fxSeed(i, 0.43f)
                    + ph * w * 0.05f;
            float py = b.top - h * 0.05f
                    + ph * h * 1.05f;
            p.setStrokeWidth(u * 0.7f);
            p.setColor(withAlpha(0xFF3E5C46,
                    Math.round(52f * dense)));
            cv.drawLine(px + u * 1.6f, py - u * 5f,
                    px - u * 1.6f, py + u * 5f, p);
        }
        for (int i = 0; i < 8; i++) {
            float sd = fxSeed(i, 0.67f);
            float ph = ((tMs + (long) (sd * 1900f))
                    % 1900L) / 1900f;
            float px = b.left + w * fxSeed(i, 0.79f)
                    + ph * w * 0.06f;
            float py = b.top - h * 0.05f
                    + ph * h * 1.05f;
            p.setStrokeWidth(u * 1.1f);
            p.setColor(withAlpha(0xFF33503C,
                    Math.round(76f * dense)));
            cv.drawLine(px + u * 2.2f, py - u * 7f,
                    px - u * 2.2f, py + u * 7f, p);
        }
        // A 近雨 16（主层、长短错落）。
        for (int i = 0; i < 16; i++) {
            float sd = fxSeed(i, 0.33f);
            float ph = ((tMs + (long) (sd * 1500f))
                    % 1500L) / 1500f;
            float px = b.left + w * fxSeed(i, 0.59f)
                    + ph * w * 0.055f;
            float py = b.top - h * 0.06f
                    + ph * h * 1.06f;
            float len = u * (8f + sd * 7f);
            p.setStrokeWidth(u * 1.2f);
            p.setColor(withAlpha(0xFF2E4A38,
                    Math.round(96f * dense
                            * sinEnv(ph * 0.9f
                                    + 0.05f))));
            cv.drawLine(px + len * 0.22f,
                    py - len * 0.62f,
                    px - len * 0.22f,
                    py + len * 0.62f, p);
        }
        // A 涟漪 8: 与雨线同籽对齐落点、1.4s
        // easeOutCubic 扩散淡出（底带水面）。
        p.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < 8; i++) {
            float sd = fxSeed(i, 0.33f);
            float ph = ((tMs + (long) (sd * 1400f))
                    % 1400L) / 1400f;
            float ease = 1f - (1f - ph) * (1f - ph)
                    * (1f - ph);
            float cx = b.left + w * fxSeed(i, 0.59f)
                    + w * 0.028f;
            float cy = b.bottom - h * (0.05f
                    + fxSeed(i, 0.87f) * 0.09f);
            p.setStrokeWidth(u * 0.9f);
            p.setColor(withAlpha(0xFF46684E,
                    Math.round(88f * (1f - ph))));
            int sv = cv.save();
            cv.translate(cx, cy);
            cv.scale(1f, 0.36f);
            cv.drawCircle(0, 0, u * (2f
                    + ease * 9f), p);
            cv.restoreToCount(sv);
        }
        // A 雾团 8 山脚成阵横移（18s/程）+ B
        // 雾丝 4 缕 + C 雾晕 3 团极慢呼吸。
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 8; i++) {
            float sd = fxSeed(i, 0.51f);
            float ph = ((tMs + (long) (sd * 18000f))
                    % 18000L) / 18000f;
            float cx = b.left - w * 0.08f
                    + ph * w * 1.16f;
            float cy = b.bottom - h * (0.16f
                    + (i % 3) * 0.035f);
            drawFxGlow(cv, cx, cy, w * (0.07f
                    + (i % 3) * 0.02f), 0xFFEAF2E4,
                    Math.round(26f * sinEnv(ph)), p);
        }
        for (int i = 0; i < 4; i++) {
            float sd = fxSeed(i, 0.97f);
            float ph = ((tMs + (long) (sd * 14000f))
                    % 14000L) / 14000f;
            float cx = b.left - w * 0.05f
                    + ph * w * 1.1f;
            float cy = b.top + h * (0.30f
                    + (i % 2) * 0.22f);
            int sv = cv.save();
            cv.translate(cx, cy);
            cv.scale(2.6f, 0.5f);
            drawFxGlow(cv, 0, 0, w * 0.045f,
                    0xFFF2F7EA, Math.round(20f
                            * sinEnv(ph)), p);
            cv.restoreToCount(sv);
        }
        for (int i = 0; i < 3; i++) {
            float gb = 0.5f + 0.5f * (float) Math
                    .sin(tMs * 2 * Math.PI / 11000.0
                            + i * 2.4f);
            drawFxGlow(cv, b.left + w * (0.22f
                    + i * 0.28f), b.bottom - h * 0.20f,
                    w * 0.10f, 0xFFEAF2E4,
                    Math.round(12f + 10f * gb), p);
        }
        // C 水面微光流 2 + 柳叶微光 1 + 雾光
        // 横移 1（12s、峰值 22）。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(u * 1f);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 2; i++) {
            float ph = ((tMs + i * 4000L) % 8000L)
                    / 8000f;
            float cx = b.left + w * (0.15f
                    + ph * 0.6f);
            p.setColor(withAlpha(0xFF5E7A5C,
                    Math.round(50f * sinEnv(ph))));
            cv.drawLine(cx - w * 0.05f,
                    b.bottom - h * (0.045f
                            + i * 0.03f),
                    cx + w * 0.05f,
                    b.bottom - h * (0.045f
                            + i * 0.03f), p);
        }
        p.setStyle(Paint.Style.FILL);
        float leafTw = 0.5f + 0.5f * (float) Math
                .sin(tMs * 2 * Math.PI / 3000.0);
        drawFxGlow(cv, b.left + w * 0.10f,
                b.top + h * 0.16f, u * 6f,
                0xFF7FA86B, Math.round(26f
                        + 22f * leafTw), p);
        long fogPh = tMs % 12000L;
        int fA = Math.round(22f * sinEnv(fogPh
                / 12000f));
        if (fA > 2) {
            float cx = b.left - w * 0.1f
                    + (fogPh / 12000f) * w * 1.2f;
            int sv = cv.save();
            cv.translate(cx, b.top + h * 0.42f);
            cv.scale(3.2f, 0.55f);
            drawFxGlow(cv, 0, 0, w * 0.09f,
                    0xFFF4F8EE, fA, p);
            cv.restoreToCount(sv);
        }
        // E 柳线流光 2 段（左上边沿）+ 嫩芽
        // 4×2（四角、晕+芯）+ 底缘水纹 1。
        float flowPh = (tMs % 7000L) / 7000f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(u * 1.3f);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int s = 0; s < 2; s++) {
            float fy = b.top + ((flowPh + s * 0.5f)
                    % 1f) * h * 0.30f;
            p.setColor(withAlpha(0xFF5F9E6E, 96));
            cv.drawLine(b.left + u * 1.8f,
                    fy - h * 0.035f,
                    b.left + u * 1.8f, fy, p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
        float[][] cnr = {{0.03f, 0.045f},
                {0.97f, 0.045f}, {0.03f, 0.955f},
                {0.97f, 0.955f}};
        for (int i = 0; i < 4; i++) {
            float tw = 0.5f + 0.5f * (float) Math
                    .sin(tMs * 2 * Math.PI / 2600.0
                            + i * 1.6f);
            float gx = b.left + w * cnr[i][0];
            float gy = b.top + h * cnr[i][1];
            drawFxGlow(cv, gx, gy, u * 4.4f,
                    0xFF7FA86B, Math.round(30f
                            + 30f * tw), p);
            p.setColor(withAlpha(0xFF4E7A44,
                    Math.round(120f + 60f * tw)));
            cv.drawCircle(gx, gy, u * 1.25f, p);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(u * 0.9f);
        float wvPh = (tMs % 6000L) / 6000f;
        p.setColor(withAlpha(0xFF5E7A5C,
                Math.round(60f * sinEnv(wvPh))));
        float wvY = b.bottom - u * 2.6f;
        float wvX = b.left + wvPh * w;
        cv.drawLine(wvX - w * 0.06f, wvY,
                wvX + w * 0.06f, wvY, p);
        p.setStyle(Paint.Style.FILL);
        cv.restoreToCount(save);
        p.setShader(null);
    }

    /** 端午 A36+B24+C8+E12=80: 船头水花 18
     * 珠抛物线（1.1s/程、重力曲线）+ 浪头卷
     * 光 12 段 + 龙须鳞光 6；水珠远 8 + 近
     * 5×2 + 艾叶 6 横飘；鳞光碎闪 4 + 水面流
     * 光 2 + 终点金线 1 + 龙睛 1；浪卷边 8 段
     * + 金线跑光 2 + 角浪点 2。H: 每 10s 鼓
     * 点激励（浪速/水花同冲后衰减）。全场横
     * 向推进、粒子走抛物线。 */
    private static void fxDuanwu(Canvas cv,
            Rect b, float density, Paint p,
            long tMs) {
        float w = b.width();
        float h = b.height();
        int save = refClip(cv, b, Math.min(w, h)
                * 0.05f);
        float u = density;
        // H 鼓点：10s 周期、冲程 1.4s。
        long drumPh = tMs % 10000L;
        float drum = drumPh < 1400L
                ? sinEnv(drumPh / 1400f) : 0f;
        float headX = b.left + w * 0.845f;
        float headY = b.top + h * 0.60f;
        // A 水花 18 珠：自船头抛物线溅起落回。
        for (int i = 0; i < 18; i++) {
            float sd = fxSeed(i, 0.23f);
            float cyc = 1100f * (0.85f
                    + 0.3f * fxSeed(i, 0.71f));
            float ph = ((tMs + (long) (sd * cyc))
                    % (long) cyc) / cyc;
            float vx = (fxSeed(i, 0.47f) - 0.72f)
                    * w * 0.16f * (1f + 0.35f * drum);
            float vy0 = h * (0.16f
                    + fxSeed(i, 0.83f) * 0.15f)
                    * (1f + 0.3f * drum);
            float px = headX + vx * ph;
            float py = headY - vy0 * ph
                    + vy0 * 1.15f * ph * ph;
            int a = Math.round(190f
                    * (float) Math.sin(Math.PI
                            * Math.min(1f, ph * 1.15f)));
            if (a <= 2) {
                continue;
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(withAlpha(i % 3 == 0
                    ? 0xFFBFF2DF : 0xFFEAFBF2, a));
            cv.drawCircle(px, py, u * (1.1f
                    + fxSeed(i, 0.59f) * 0.9f), p);
        }
        // A 浪头卷光 12 段：三层浪带顶沿弧段
        // 随浪推进亮起。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 12; i++) {
            int band = i / 4;
            int k = i % 4;
            float ph = ((tMs * (1L + band) / 1L
                    + (long) (k * 1600f
                            + band * 700f)) % 6400L)
                    / 6400f;
            float cx = b.left - w * 0.06f
                    + ph * w * 1.12f;
            float cy = b.bottom - h * (0.30f
                    - band * 0.085f);
            p.setStrokeWidth(u * (1.5f
                    - band * 0.3f));
            p.setColor(withAlpha(0xFFBFF2DF,
                    Math.round((110f - band * 24f)
                            * sinEnv(ph))));
            cv.drawArc(new RectF(cx - w * 0.035f,
                    cy - h * 0.016f,
                    cx + w * 0.035f,
                    cy + h * 0.016f), 200f, 130f,
                    false, p);
        }
        // A 龙须鳞光 6: 船头附近短闪。
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 6; i++) {
            float tw = 0.5f + 0.5f * (float) Math
                    .sin(tMs * 2 * Math.PI
                            / (1300.0 + i * 170.0)
                            + i * 2.3f);
            float gx = headX + (fxSeed(i, 0.91f)
                    - 0.5f) * w * 0.13f;
            float gy = headY + (fxSeed(i, 0.37f)
                    - 0.6f) * h * 0.10f;
            drawFxGlow(cv, gx, gy, u * 3.6f,
                    0xFFD8FFF0, Math.round(36f
                            + 66f * tw * tw), p);
        }
        // B 水珠远 8 + 近 5×2 横吹 + 艾叶 6
        // 翻转横飘。
        for (int i = 0; i < 8; i++) {
            float sd = fxSeed(i, 0.53f);
            float ph = ((tMs + (long) (sd * 8000f))
                    % 8000L) / 8000f;
            float px = b.left - w * 0.03f
                    + ph * w * 1.06f;
            float py = b.top + h * (0.30f
                    + fxSeed(i, 0.77f) * 0.45f)
                    + (float) Math.sin(ph * 7f
                            + sd * 6.28f) * u * 3f;
            p.setColor(withAlpha(0xFFBFF2DF,
                    Math.round(90f * sinEnv(ph))));
            cv.drawCircle(px, py, u * 1.0f, p);
        }
        for (int i = 0; i < 5; i++) {
            float sd = fxSeed(i, 0.29f);
            float ph = ((tMs + (long) (sd * 6500f))
                    % 6500L) / 6500f;
            float px = b.left - w * 0.03f
                    + ph * w * 1.06f;
            float py = b.top + h * (0.36f
                    + fxSeed(i, 0.63f) * 0.4f);
            int a = Math.round(130f * sinEnv(ph));
            drawFxGlow(cv, px, py, u * 3.2f,
                    0xFF7FE8C8, a / 2, p);
            p.setColor(withAlpha(0xFFEAFBF2, a));
            cv.drawCircle(px, py, u * 1.2f, p);
        }
        for (int i = 0; i < 6; i++) {
            float sd = fxSeed(i, 0.87f);
            float ph = ((tMs + (long) (sd * 11000f))
                    % 11000L) / 11000f;
            float px = b.left - w * 0.04f
                    + ph * w * 1.08f;
            float py = b.top + h * (0.22f
                    + fxSeed(i, 0.43f) * 0.4f)
                    + (float) Math.sin(ph * 5f
                            + sd * 6.28f) * u * 5f;
            int sv = cv.save();
            cv.translate(px, py);
            cv.rotate((float) Math.sin(ph * 8f
                    + sd * 6.28f) * 34f);
            p.setColor(withAlpha(0xFF69C98A,
                    Math.round(120f * sinEnv(ph))));
            cv.drawOval(new RectF(-u * 2.6f,
                    -u * 1.1f, u * 2.6f, u * 1.1f),
                    p);
            cv.restoreToCount(sv);
        }
        // C 鳞光碎闪 4（短促正弦）+ 水面流光
        // 2 横扫 + 终点金线 1 + 龙睛 1 呼吸。
        for (int i = 0; i < 4; i++) {
            float tw = (float) Math.pow(0.5f
                    + 0.5f * (float) Math.sin(tMs
                            * 2 * Math.PI
                            / (900.0 + i * 260.0)
                            + i * 2.9f), 3.0);
            float gx = b.left + w * (0.14f
                    + fxSeed(i, 0.67f) * 0.6f);
            float gy = b.bottom - h * (0.10f
                    + (i % 2) * 0.09f);
            p.setColor(withAlpha(0xFFEAFBF2,
                    Math.round(120f * tw)));
            cv.drawCircle(gx, gy, u * (0.9f
                    + tw * 0.8f), p);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 2; i++) {
            float ph = ((tMs + i * 4500L) % 9000L)
                    / 9000f;
            float cx = b.left + ph * w * 1.05f;
            p.setStrokeWidth(u * 1.1f);
            p.setColor(withAlpha(0xFFBFF2DF,
                    Math.round(64f * sinEnv(ph))));
            cv.drawLine(cx - w * 0.05f,
                    b.bottom - h * (0.055f
                            + i * 0.05f),
                    cx + w * 0.05f,
                    b.bottom - h * (0.055f
                            + i * 0.05f), p);
        }
        // 终点金线：右缘竖金线 + 跑光点。
        p.setStrokeWidth(u * 1.6f);
        p.setColor(withAlpha(0xFFF2CE84, 150));
        cv.drawLine(b.right - u * 3.4f,
                b.top + h * 0.30f,
                b.right - u * 3.4f,
                b.top + h * 0.78f, p);
        float gp = (tMs % 5000L) / 5000f;
        drawFxGlow(cv, b.right - u * 3.4f,
                b.top + h * (0.30f + gp * 0.48f),
                u * 4.4f, 0xFFF2CE84, Math.round(
                        90f * sinEnv(gp)), p);
        p.setStyle(Paint.Style.FILL);
        float eyeBr = 0.5f + 0.5f * (float) Math
                .sin(tMs * 2 * Math.PI / 2400.0);
        drawFxGlow(cv, headX + w * 0.018f,
                headY - h * 0.045f, u * 4.2f,
                0xFFFFD98A, Math.round(60f
                        + 70f * eyeBr), p);
        // E 浪卷边 8 段逐段流动亮起（下缘）+
        // 两角浪点 2。
        int litS = (int) ((tMs / 480L) % 8L);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(u * 1.5f);
        for (int i = 0; i < 8; i++) {
            boolean on = i == litS
                    || i == (litS + 7) % 8;
            float cx = b.left + w * (0.07f
                    + i * 0.123f);
            p.setColor(withAlpha(0xFF7FE8C8,
                    on ? 170 : 52));
            cv.drawArc(new RectF(cx - w * 0.028f,
                    b.bottom - u * 6.4f,
                    cx + w * 0.028f,
                    b.bottom + u * 1.4f), 195f,
                    150f, false, p);
        }
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 2; i++) {
            float tw = 0.5f + 0.5f * (float) Math
                    .sin(tMs * 2 * Math.PI / 2200.0
                            + i * 2.6f);
            drawFxGlow(cv, i == 0 ? b.left
                    + u * 5f : b.right - u * 5f,
                    b.bottom - u * 5f, u * 4.6f,
                    0xFF7FE8C8, Math.round(40f
                            + 44f * tw), p);
        }
        cv.restoreToCount(save);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
    }

    /** 七夕 A34+B28+C9+E11=82: 鹊影 14 成队
     * 沿桥弧掠过 + 双星脉冲 6（两星各晕+芯+
     * 外晕、4.4s 反相）+ 流星尾 14 点（约
     * 12s 一颗、峰值计）；星尘远 12 + 近
     * 6×2 + 银河尘 4；银河流光 3 + 双星晕盘
     * 4（与 A 同相）+ 桥弧光 1 + 星辉扫 1
     * （alpha 26）；星点跑光 6 + 角星芒 4 +
     * 桥光引 1。H: 鹊队与流星错开、双星脉
     * 冲为全场节拍器。 */
    private static void fxQixi(Canvas cv, Rect b,
            float density, Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        int save = refClip(cv, b, Math.min(w, h)
                * 0.05f);
        float u = density;
        // 双星脉冲（4.4s 反相、全场节拍）。
        float pulseA = 0.5f + 0.5f * (float) Math
                .sin(tMs * 2 * Math.PI / 4400.0);
        float pulseB = 1f - pulseA;
        float starAx = b.left + w * 0.16f;
        float starAy = b.top + h * 0.17f;
        float starBx = b.left + w * 0.84f;
        float starBy = b.top + h * 0.30f;
        // B 星尘远 12 微闪 + 银河尘 4 缕斜流。
        for (int i = 0; i < 12; i++) {
            float tw = 0.5f + 0.5f * (float) Math
                    .sin(tMs * 2 * Math.PI
                            / (1700.0 + i * 130.0)
                            + i * 1.37f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(withAlpha(0xFFDCD6FF,
                    Math.round(40f + 80f * tw)));
            cv.drawCircle(b.left + w * fxSeed(i,
                    0.21f), b.top + h * fxSeed(i,
                    0.49f) * 0.8f, u * 0.9f, p);
        }
        for (int i = 0; i < 4; i++) {
            float sd = fxSeed(i, 0.63f);
            float ph = ((tMs + (long) (sd * 16000f))
                    % 16000L) / 16000f;
            float cx = b.left - w * 0.05f
                    + ph * w * 1.1f;
            float cy = b.top + h * (0.06f
                    + ph * 0.34f) + (float) Math
                            .sin(ph * 5f + sd * 6.28f)
                            * u * 4f;
            int sv = cv.save();
            cv.translate(cx, cy);
            cv.rotate(24f);
            cv.scale(2.8f, 0.5f);
            drawFxGlow(cv, 0, 0, w * 0.035f,
                    0xFFBDB4F2, Math.round(30f
                            * sinEnv(ph)), p);
            cv.restoreToCount(sv);
        }
        // B 近星尘 6×2（晕 + 星芒）。
        for (int i = 0; i < 6; i++) {
            float tw = 0.5f + 0.5f * (float) Math
                    .sin(tMs * 2 * Math.PI
                            / (2100.0 + i * 190.0)
                            + i * 2.05f);
            float gx = b.left + w * fxSeed(i, 0.77f);
            float gy = b.top + h * fxSeed(i, 0.15f)
                    * 0.75f;
            drawFxGlow(cv, gx, gy, u * 4.2f,
                    0xFF9D8CFF, Math.round(30f
                            + 40f * tw), p);
            drawStar4(cv, gx, gy, u * (2.2f
                    + 1.2f * tw), 0xFFEDEAFF,
                    Math.round(90f + 110f * tw), p);
        }
        // C 银河流光 3 段沿斜带缓移。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 3; i++) {
            float ph = ((tMs + i * 3000L) % 9000L)
                    / 9000f;
            float cx = b.left + ph * w * 1.02f;
            float cy = b.top + h * (0.05f
                    + ph * 0.36f);
            p.setStrokeWidth(u * 2.2f);
            p.setColor(withAlpha(0xFFBDB4F2,
                    Math.round(40f * sinEnv(ph))));
            cv.drawLine(cx - w * 0.05f,
                    cy - h * 0.018f,
                    cx + w * 0.05f,
                    cy + h * 0.018f, p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
        // A+C 双星：晕盘各 2 级 + 芯（A 账 6 =
        // 两星 ×（外晕+晕+芯），C 账晕盘 4 与
        // 此同相叠加、不重复计帧）。
        float[][] stars = {{starAx, starAy,
                pulseA}, {starBx, starBy, pulseB}};
        for (float[] st : stars) {
            drawFxGlow(cv, st[0], st[1],
                    u * (10f + 4f * st[2]),
                    0xFF9D8CFF, Math.round(30f
                            + 30f * st[2]), p);
            drawFxGlow(cv, st[0], st[1],
                    u * (5.6f + 2.2f * st[2]),
                    0xFFDCD6FF, Math.round(50f
                            + 46f * st[2]), p);
            drawStar4(cv, st[0], st[1],
                    u * (3.2f + 1.6f * st[2]),
                    0xFFF4F1FF, Math.round(170f
                            + 80f * st[2]), p);
        }
        // C 鹊桥弧光 1（桥弧一道微光）。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(u * 1.2f);
        p.setColor(withAlpha(0xFFBDB4F2, 70));
        cv.drawArc(new RectF(b.left + w * 0.18f,
                b.top + h * 0.06f,
                b.left + w * 0.86f,
                b.top + h * 0.52f), 195f, 150f,
                false, p);
        p.setStyle(Paint.Style.FILL);
        // A 鹊影 14 只成队沿桥弧掠过（队形相
        // 位错开、翅影明灭；周期 16s、与流星
        // 窗口错开半程）。
        float flockPh = (tMs % 16000L) / 16000f;
        if (flockPh < 0.62f) {
            float fp = flockPh / 0.62f;
            for (int i = 0; i < 14; i++) {
                float off = i * 0.021f;
                float bp = fp - off;
                if (bp < 0f || bp > 1f) {
                    continue;
                }
                float bx = b.left + w * (0.10f
                        + bp * 0.80f);
                float by = b.top + h * (0.335f
                        - (float) Math.sin(bp
                                * Math.PI) * 0.115f)
                        + (i % 3 - 1) * u * 2.4f;
                float flap = (float) Math.sin(
                        tMs * 2 * Math.PI / 420.0
                                + i * 1.1f);
                int sv = cv.save();
                cv.translate(bx, by);
                cv.scale(1f, 0.72f + 0.28f
                        * Math.abs(flap));
                p.setColor(withAlpha(0xFF14102E,
                        205));
                cv.drawOval(new RectF(-u * 2.7f,
                        -u * 1.15f, u * 2.7f,
                        u * 1.15f), p);
                cv.restoreToCount(sv);
            }
        }
        // A 流星尾 14 点：12s 一颗、拖尾渐隐
        // （窗口与鹊队错开）。
        long metPh = tMs % 12000L;
        if (metPh >= 7000L && metPh < 7900L) {
            float mp = (metPh - 7000L) / 900f;
            float mx = b.left + w * (0.18f
                    + mp * 0.55f);
            float my = b.top + h * (0.07f
                    + mp * 0.20f);
            for (int i = 0; i < 14; i++) {
                float back = i / 14f;
                float tx = mx - back * w * 0.11f;
                float ty = my - back * h * 0.045f;
                int a = Math.round(190f * (1f - back)
                        * sinEnv(mp));
                if (a <= 2) {
                    continue;
                }
                p.setColor(withAlpha(0xFFEDEAFF, a));
                cv.drawCircle(tx, ty, u * (1.5f
                        - back * 0.9f), p);
            }
        }
        // C 星辉扫过 1（9s、alpha 26）。
        long swPh = tMs % 9000L;
        if (swPh < 2600L) {
            float prog = swPh / 2600f;
            int sA = Math.round(26f * sinEnv(prog));
            if (sA > 2) {
                float cx = b.left - w * 0.15f
                        + cubicBezier(prog, 0.45f,
                                0f, 0.25f, 1f)
                                * w * 1.3f;
                int sv = cv.save();
                cv.translate(cx, b.top + h / 2f);
                cv.rotate(24f);
                float bw2 = w * 0.18f;
                p.setShader(new LinearGradient(
                        -bw2 / 2f, 0, bw2 / 2f, 0,
                        new int[]{withAlpha(
                                        0xFFDCD6FF, 0),
                                withAlpha(
                                        0xFFDCD6FF, sA),
                                withAlpha(
                                        0xFFDCD6FF, 0)},
                        new float[]{0f, 0.5f, 1f},
                        Shader.TileMode.CLAMP));
                cv.drawRect(-bw2 / 2f, -h, bw2 / 2f,
                        h, p);
                p.setShader(null);
                cv.restoreToCount(sv);
            }
        }
        // E 星点虚线跑光 6 段（上缘）+ 四角星
        // 芒 4 呼吸 + 桥光引 1（右缘一处）。
        int litS = (int) ((tMs / 540L) % 6L);
        for (int i = 0; i < 6; i++) {
            boolean on = i == litS;
            p.setColor(withAlpha(0xFFDCD6FF,
                    on ? 210 : 74));
            cv.drawCircle(b.left + w * (0.10f
                    + i * 0.16f), b.top + u * 2.8f,
                    u * (on ? 1.5f : 1.05f), p);
        }
        float[][] cnr = {{0.035f, 0.05f},
                {0.965f, 0.05f}, {0.035f, 0.95f},
                {0.965f, 0.95f}};
        for (int i = 0; i < 4; i++) {
            float tw = 0.5f + 0.5f * (float) Math
                    .sin(tMs * 2 * Math.PI / 3000.0
                            + i * 1.8f);
            drawStar4(cv, b.left + w * cnr[i][0],
                    b.top + h * cnr[i][1],
                    u * (2.6f + 1.1f * tw),
                    0xFFEDEAFF, Math.round(90f
                            + 90f * tw), p);
        }
        float leadPh = (tMs % 5000L) / 5000f;
        drawFxGlow(cv, b.right - u * 3f,
                b.top + h * (0.2f + leadPh * 0.3f),
                u * 4f, 0xFF9D8CFF, Math.round(
                        80f * sinEnv(leadPh)), p);
        cv.restoreToCount(save);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
    }

    /** 中秋 A32+B26+C10+E14=82: 月晕三级 6
     * 盘涨缩（7s、半径 ±5%、alpha 反相）+
     * 桂瓣阵 14 瓣慢飘（10–16s/程）+ 月面桂
     * 影光斑 12 点缓移；桂瓣远 8 + 近 5×2 +
     * 月尘 8；月光池 4 + 桂枝 rim 2 + 银辉扫
     * 1（alpha 28）+ 月晕叠加 3（与 A 同
     * 相）；月相点列 10 + 银跑边 2 + 月溢 2。
     * 全场最慢：静中见动、银辉非金光。 */
    private static void fxZhongqiu(Canvas cv,
            Rect b, float density, Paint p,
            long tMs) {
        float w = b.width();
        float h = b.height();
        int save = refClip(cv, b, Math.min(w, h)
                * 0.05f);
        float u = density;
        float moonCx = b.left + w * 0.845f;
        float moonCy = b.top + h * 0.155f;
        float moonR = w * 0.148f;
        float haloPh = 0.5f + 0.5f * (float) Math
                .sin(tMs * 2 * Math.PI / 7000.0);
        // A 月晕三级 6 盘（两组三级、alpha 反
        // 相叠化）+ C 月晕叠加 3（同相、不重
        // 复计帧口径见节头注）。
        for (int i = 0; i < 6; i++) {
            float rr = moonR * (1.25f + i * 0.34f)
                    * (1f + 0.05f * (haloPh - 0.5f)
                            * 2f * (i % 2 == 0
                                    ? 1f : -1f));
            int a = Math.round((40f - i * 5f)
                    * (i % 2 == 0 ? 0.65f
                            + 0.5f * haloPh
                            : 1.15f - 0.5f * haloPh));
            drawFxGlow(cv, moonCx, moonCy, rr,
                    0xFFF7E7BE, Math.max(4, a), p);
        }
        // A 月面桂影光斑 12 点：月盘内缓移的
        // 淡影（裁在月盘内）。
        int mSave = cv.save();
        Path moonClip = new Path();
        moonClip.addCircle(moonCx, moonCy, moonR,
                Path.Direction.CW);
        cv.clipPath(moonClip);
        for (int i = 0; i < 12; i++) {
            float sd = fxSeed(i, 0.31f);
            float drift = (float) Math.sin(tMs
                    * 2 * Math.PI / (26000.0
                            + i * 2100.0)
                    + sd * 6.28f);
            float gx = moonCx + (fxSeed(i, 0.57f)
                    - 0.5f) * moonR * 1.5f
                    + drift * moonR * 0.05f;
            float gy = moonCy + (fxSeed(i, 0.83f)
                    - 0.5f) * moonR * 1.5f;
            drawFxGlow(cv, gx, gy, moonR * (0.10f
                    + sd * 0.09f), 0xFFE3C98F,
                    Math.round(26f + 14f * drift),
                    p);
        }
        cv.restoreToCount(mSave);
        // B 桂瓣远 8 + 月尘 8 银白微粒缓沉。
        for (int i = 0; i < 8; i++) {
            float sd = fxSeed(i, 0.43f);
            float cyc = 13000f + sd * 5000f;
            float ph = ((tMs + (long) (sd * cyc))
                    % (long) cyc) / cyc;
            float px = b.left + w * fxSeed(i, 0.69f)
                    + (float) Math.sin(ph * 4f
                            + sd * 6.28f) * u * 6f;
            float py = b.top - h * 0.03f
                    + ph * h * 1.02f;
            drawPetalShape(cv, px, py, u * 3.4f,
                    u * 2.0f, ph * 130f + sd * 90f,
                    0xFFF2D98C, Math.round(105f
                            * sinEnv(ph)), p);
        }
        for (int i = 0; i < 8; i++) {
            float sd = fxSeed(i, 0.91f);
            float ph = ((tMs + (long) (sd * 15000f))
                    % 15000L) / 15000f;
            float px = b.left + w * fxSeed(i, 0.27f)
                    + (float) Math.sin(ph * 3f
                            + sd * 6.28f) * u * 4f;
            float py = b.top + ph * h * 0.96f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(withAlpha(0xFFF4EFDC,
                    Math.round(80f * sinEnv(ph))));
            cv.drawCircle(px, py, u * 0.95f, p);
        }
        // A 桂瓣阵 14 瓣成阵慢飘（阵列种子成
        // 排、大瓣）+ B 近层 5×2（瓣 + 晕）。
        for (int i = 0; i < 14; i++) {
            float sd = fxSeed(i, 0.61f);
            float cyc = 10000f + (i % 5) * 1500f;
            float ph = ((tMs + (long) (sd * cyc))
                    % (long) cyc) / cyc;
            float px = b.left + w * (0.06f
                    + fxSeed(i, 0.17f) * 0.88f)
                    + (float) Math.sin(ph * 5f
                            + sd * 6.28f) * u * 8f;
            float py = b.top - h * 0.04f
                    + ph * h * 1.04f;
            drawPetalShape(cv, px, py, u * 4.6f,
                    u * 2.7f, ph * 160f + sd * 120f,
                    i % 3 == 0 ? 0xFFE8B34B
                            : 0xFFF2D98C,
                    Math.round(140f * sinEnv(ph)),
                    p);
        }
        for (int i = 0; i < 5; i++) {
            float sd = fxSeed(i, 0.79f);
            float cyc = 11000f + sd * 4000f;
            float ph = ((tMs + (long) (sd * cyc))
                    % (long) cyc) / cyc;
            float px = b.left + w * fxSeed(i, 0.37f)
                    + (float) Math.sin(ph * 4.4f
                            + sd * 6.28f) * u * 7f;
            float py = b.top + ph * h * 0.98f;
            drawFxGlow(cv, px, py, u * 5f,
                    0xFFF7E7BE, Math.round(40f
                            * sinEnv(ph)), p);
            drawPetalShape(cv, px, py, u * 5.2f,
                    u * 3.0f, ph * 150f + sd * 80f,
                    0xFFF5DFA8, Math.round(165f
                            * sinEnv(ph)), p);
        }
        // C 月光池 4 团底部缓涨 + 桂枝 rim 2。
        for (int i = 0; i < 4; i++) {
            float gb = 0.5f + 0.5f * (float) Math
                    .sin(tMs * 2 * Math.PI / 8000.0
                            + i * 1.8f);
            drawFxGlow(cv, b.left + w * (0.14f
                    + i * 0.24f), b.bottom - h * 0.05f,
                    w * (0.07f + 0.02f * gb),
                    0xFFF7E7BE, Math.round(18f
                            + 16f * gb), p);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 2; i++) {
            float tw = 0.5f + 0.5f * (float) Math
                    .sin(tMs * 2 * Math.PI / 6000.0
                            + i * 2.4f);
            p.setStrokeWidth(u * 1.1f);
            p.setColor(withAlpha(0xFFF7E7BE,
                    Math.round(40f + 40f * tw)));
            cv.drawLine(b.left + w * (0.52f
                    + i * 0.13f), b.top + h * (0.045f
                            + i * 0.03f),
                    b.left + w * (0.60f + i * 0.13f),
                    b.top + h * (0.075f
                            + i * 0.03f), p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
        // C 银辉扫过 1（9s、alpha 28）。
        long swPh = tMs % 9000L;
        if (swPh < 3000L) {
            float prog = swPh / 3000f;
            int sA = Math.round(28f * sinEnv(prog));
            if (sA > 2) {
                float cx = b.left - w * 0.15f
                        + cubicBezier(prog, 0.45f,
                                0f, 0.25f, 1f)
                                * w * 1.3f;
                int sv = cv.save();
                cv.translate(cx, b.top + h / 2f);
                cv.rotate(14f);
                float bw2 = w * 0.2f;
                p.setShader(new LinearGradient(
                        -bw2 / 2f, 0, bw2 / 2f, 0,
                        new int[]{withAlpha(
                                        0xFFF7E7BE, 0),
                                withAlpha(
                                        0xFFF7E7BE, sA),
                                withAlpha(
                                        0xFFF7E7BE, 0)},
                        new float[]{0f, 0.5f, 1f},
                        Shader.TileMode.CLAMP));
                cv.drawRect(-bw2 / 2f, -h, bw2 / 2f,
                        h, p);
                p.setShader(null);
                cv.restoreToCount(sv);
            }
        }
        // E 月相点列 10（下缘轮替盈亏：亮盘 +
        // 影盘偏移模拟月相）+ 银跑边 2（7s）
        // + 月溢 2（右上角月光溢出）。
        for (int i = 0; i < 10; i++) {
            float phCyc = ((tMs / 900L) + i) % 10L
                    / 10f;
            float gx = b.left + w * (0.07f
                    + i * 0.0955f);
            float gy = b.bottom - u * 3.4f;
            float rr = u * 1.9f;
            p.setColor(withAlpha(0xFFF7E7BE,
                    Math.round(70f + 130f
                            * (float) Math.sin(
                                    Math.PI * phCyc))));
            cv.drawCircle(gx, gy, rr, p);
            p.setColor(withAlpha(0xFF8A744A,
                    Math.round(120f * (1f
                            - (float) Math.sin(
                                    Math.PI * phCyc)))));
            cv.drawCircle(gx + rr * (0.4f
                    + 0.5f * phCyc), gy, rr * 0.82f,
                    p);
        }
        float runPh = (tMs % 7000L) / 7000f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(u * 1.4f);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int s = 0; s < 2; s++) {
            float cx = b.left + ((runPh + s * 0.5f)
                    % 1f) * w;
            p.setColor(withAlpha(0xFFF7E7BE, 110));
            cv.drawLine(cx - w * 0.04f,
                    b.top + u * 1.6f,
                    cx + w * 0.04f,
                    b.top + u * 1.6f, p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
        drawFxGlow(cv, b.right - u * 2f, b.top
                + u * 2f, u * 7f, 0xFFF7E7BE,
                Math.round(50f + 40f * haloPh), p);
        drawFxGlow(cv, b.right - u * 8f, b.top
                + u * 8f, u * 4.6f, 0xFFF7E7BE,
                Math.round(36f + 30f * haloPh), p);
        cv.restoreToCount(save);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
    }

    /** 重阳 A30+B26+C8+E14=78: 风阵菊瓣 18
     * （阵发：吹 3s 停 2.5s、瓣速三档）+ 雁
     * 影 6 人字横掠 + 茱萸果光 6；菊瓣远 8 +
     * 近 5×2 + 落叶 8；秋阳晕 3 + 山脊 rim 3
     * + 暖尘流 1 + 菊丛光 1；scallop 瓣边 10
     * 轮替 + 暖跑边 2 + 角茱萸 2。H: 风阵为
     * 全场节拍（5.5s 吹—停），雁影 16s 一行
     * 与风阵错开。 */
    private static void fxChongyang(Canvas cv,
            Rect b, float density, Paint p,
            long tMs) {
        float w = b.width();
        float h = b.height();
        int save = refClip(cv, b, Math.min(w, h)
                * 0.05f);
        float u = density;
        // H 风阵包络：5.5s 周期、吹 3s（起伏）
        // 停 2.5s。
        long gustPh = tMs % 5500L;
        float gust = gustPh < 3000L
                ? (0.35f + 0.65f * sinEnv(gustPh
                        / 3000f)) : 0.10f;
        // C 秋阳晕 3 团慢呼吸（左上）。
        for (int i = 0; i < 3; i++) {
            float gb = 0.5f + 0.5f * (float) Math
                    .sin(tMs * 2 * Math.PI / 7500.0
                            + i * 2.1f);
            drawFxGlow(cv, b.left + w * (0.10f
                    + i * 0.05f), b.top + h * (0.09f
                            + i * 0.03f),
                    w * (0.10f - i * 0.025f),
                    0xFFF5B942, Math.round((34f
                            - i * 9f) * (0.7f
                            + 0.5f * gb)), p);
        }
        // C 山脊 rim 3 道（近亮远暗拉纵深）。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 3; i++) {
            float tw = 0.5f + 0.5f * (float) Math
                    .sin(tMs * 2 * Math.PI / 6500.0
                            + i * 1.5f);
            p.setStrokeWidth(u * (1.3f - i * 0.25f));
            p.setColor(withAlpha(0xFFF2CE84,
                    Math.round((96f - i * 26f)
                            * (0.6f + 0.5f * tw))));
            float ry = b.top + h * (0.52f
                    + i * 0.115f);
            cv.drawLine(b.left + w * (0.04f
                    + i * 0.05f), ry,
                    b.left + w * (0.44f + i * 0.10f),
                    ry - h * 0.028f, p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
        // A 雁影 6 人字横掠（16s 一行、高空）。
        float geesePh = (tMs % 16000L) / 16000f;
        if (geesePh < 0.55f) {
            float gp = geesePh / 0.55f;
            float leadX = b.left - w * 0.08f
                    + gp * w * 1.2f;
            float leadY = b.top + h * 0.135f;
            for (int i = 0; i < 6; i++) {
                int side = i == 0 ? 0
                        : (i % 2 == 1 ? -1 : 1);
                int rank = (i + 1) / 2;
                float gx = leadX - rank * w * 0.045f;
                float gy = leadY + Math.abs(side)
                        * rank * h * 0.016f
                        + (side == 0 ? 0
                                : side * h * 0.004f);
                float flap = (float) Math.sin(tMs
                        * 2 * Math.PI / 520.0
                        + i * 0.9f);
                int sv = cv.save();
                cv.translate(gx, gy);
                cv.scale(1f, 0.7f + 0.3f
                        * Math.abs(flap));
                p.setColor(withAlpha(0xFF2A1A0C,
                        190));
                cv.drawOval(new RectF(-u * 2.5f,
                        -u * 1.05f, u * 2.5f,
                        u * 1.05f), p);
                cv.restoreToCount(sv);
            }
        }
        // A 风阵菊瓣 18: 横吹、三档速、跟风阵
        // 包络（停顿时只缓漂）。
        for (int i = 0; i < 18; i++) {
            float sd = fxSeed(i, 0.39f);
            int tier = i % 3;
            float cyc = (15000f - tier * 3200f)
                    / (0.55f + 0.75f * gust);
            float ph = ((tMs + (long) (sd * cyc))
                    % (long) cyc) / cyc;
            float px = b.left - w * 0.04f
                    + ph * w * 1.08f;
            float py = b.top + h * (0.14f
                    + fxSeed(i, 0.71f) * 0.62f)
                    + (float) Math.sin(ph * 6f
                            + sd * 6.28f) * u * (3f
                                    + 5f * gust);
            drawPetalShape(cv, px, py, u * (3.6f
                    - tier * 0.5f), u * 2.1f,
                    ph * 200f + sd * 100f,
                    i % 4 == 0 ? 0xFFE8A33D
                            : 0xFFF5B942,
                    Math.round((120f - tier * 18f)
                            * sinEnv(ph)), p);
        }
        // B 菊瓣远 8 + 落叶 8（赭黄翻转横飘、
        // 与菊瓣形色分开）。
        for (int i = 0; i < 8; i++) {
            float sd = fxSeed(i, 0.57f);
            float ph = ((tMs + (long) (sd * 14000f))
                    % 14000L) / 14000f;
            float px = b.left - w * 0.03f
                    + ph * w * 1.06f;
            float py = b.top + h * (0.2f
                    + fxSeed(i, 0.23f) * 0.55f)
                    + (float) Math.sin(ph * 5f
                            + sd * 6.28f) * u * 4f;
            drawPetalShape(cv, px, py, u * 3.0f,
                    u * 1.8f, ph * 170f + sd * 90f,
                    0xFFF5B942, Math.round(95f
                            * sinEnv(ph)), p);
        }
        for (int i = 0; i < 8; i++) {
            float sd = fxSeed(i, 0.81f);
            float ph = ((tMs + (long) (sd * 12500f))
                    % 12500L) / 12500f;
            float px = b.left - w * 0.03f
                    + ph * w * 1.06f;
            float py = b.top + h * (0.26f
                    + fxSeed(i, 0.49f) * 0.5f)
                    + (float) Math.sin(ph * 4.4f
                            + sd * 6.28f) * u * 5f;
            int sv = cv.save();
            cv.translate(px, py);
            cv.rotate(ph * 260f + sd * 140f);
            float sq = (float) Math.abs(Math.cos(
                    ph * 7f + sd * 6.28f));
            p.setColor(withAlpha(0xFFC98A3D,
                    Math.round(110f * sinEnv(ph))));
            cv.drawOval(new RectF(-u * 2.5f,
                    -u * (0.5f + sq * 1.1f),
                    u * 2.5f, u * (0.5f + sq * 1.1f)),
                    p);
            cv.restoreToCount(sv);
        }
        // B 近层菊瓣 5×2（瓣 + 晕、跟风阵）。
        for (int i = 0; i < 5; i++) {
            float sd = fxSeed(i, 0.67f);
            float cyc = 10500f / (0.55f
                    + 0.75f * gust);
            float ph = ((tMs + (long) (sd * cyc))
                    % (long) cyc) / cyc;
            float px = b.left - w * 0.03f
                    + ph * w * 1.06f;
            float py = b.top + h * (0.3f
                    + fxSeed(i, 0.93f) * 0.45f)
                    + (float) Math.sin(ph * 5.4f
                            + sd * 6.28f) * u * 5f;
            int a = Math.round(140f * sinEnv(ph));
            drawFxGlow(cv, px, py, u * 4.6f,
                    0xFFF5B942, a / 3, p);
            drawPetalShape(cv, px, py, u * 4.4f,
                    u * 2.6f, ph * 190f + sd * 70f,
                    0xFFF7C65C, a, p);
        }
        // A 茱萸果光 6 明灭（前景菊丛位）+ C
        // 菊丛光 1 + 暖尘流 1。
        for (int i = 0; i < 6; i++) {
            float tw = 0.5f + 0.5f * (float) Math
                    .sin(tMs * 2 * Math.PI
                            / (2300.0 + i * 210.0)
                            + i * 1.9f);
            float gx = b.left + w * (0.06f
                    + fxSeed(i, 0.29f) * 0.24f);
            float gy = b.bottom - h * (0.05f
                    + fxSeed(i, 0.53f) * 0.07f);
            drawFxGlow(cv, gx, gy, u * 3.8f,
                    0xFFE85D5D, Math.round(34f
                            + 50f * tw), p);
            p.setColor(withAlpha(0xFFD63A2E,
                    Math.round(130f + 90f * tw)));
            cv.drawCircle(gx, gy, u * 1.25f, p);
        }
        drawFxGlow(cv, b.left + w * 0.13f,
                b.bottom - h * 0.07f, w * 0.075f,
                0xFFF5B942, 30, p);
        float dustPh = (tMs % 8000L) / 8000f;
        drawFxGlow(cv, b.left + dustPh * w,
                b.top + h * 0.42f, w * 0.05f,
                0xFFF2CE84, Math.round(24f
                        * sinEnv(dustPh) * gust
                        + 6f), p);
        // E scallop 瓣边 10 逐瓣轮替亮起（下
        // 缘、跟风阵加速）+ 暖跑边 2 + 角茱萸
        // 2。
        int litN = (int) ((tMs / (long) (520f
                / (0.6f + 0.6f * gust))) % 10L);
        for (int i = 0; i < 10; i++) {
            boolean on = i == litN
                    || i == (litN + 9) % 10;
            float cx = b.left + w * (0.055f
                    + i * 0.0988f);
            drawPetalShape(cv, cx, b.bottom
                    - u * 2.2f, u * 4.6f, u * 2.8f,
                    90f, on ? 0xFFF7C65C
                            : 0xFFD89A3D,
                    on ? 215 : 96, p);
        }
        float runPh = (tMs % 5500L) / 5500f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(u * 1.4f);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int s = 0; s < 2; s++) {
            float cx = b.left + ((runPh + s * 0.5f)
                    % 1f) * w;
            p.setColor(withAlpha(0xFFF2CE84, 120));
            cv.drawLine(cx - w * 0.04f,
                    b.top + u * 1.6f,
                    cx + w * 0.04f,
                    b.top + u * 1.6f, p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 2; i++) {
            float tw = 0.5f + 0.5f * (float) Math
                    .sin(tMs * 2 * Math.PI / 2500.0
                            + i * 2.8f);
            float gx = i == 0 ? b.left + u * 5f
                    : b.right - u * 5f;
            drawFxGlow(cv, gx, b.top + u * 5f,
                    u * 4.6f, 0xFFE85D5D,
                    Math.round(90f + 80f * tw), p);
        }
        cv.restoreToCount(save);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
    }

    /** cubic-bezier(x1,y1,x2,y2) 在 x 处的 y
     * （牛顿迭代求 t，光带/微光缓动共用）。 */
    static float cubicBezier(float x, float x1,
            float y1, float x2, float y2) {
        if (x <= 0) {
            return 0f;
        }
        if (x >= 1) {
            return 1f;
        }
        float t = x;
        for (int i = 0; i < 5; i++) {
            float mt = 1f - t;
            float bx = 3f * mt * mt * t * x1
                    + 3f * mt * t * t * x2 + t * t * t;
            float dx = 3f * mt * mt * x1
                    + 6f * mt * t * (x2 - x1)
                    + 3f * t * t * (1f - x2);
            if (Math.abs(dx) < 1e-4f) {
                break;
            }
            t -= (bx - x) / dx;
            if (t < 0f) {
                t = 0f;
            } else if (t > 1f) {
                t = 1f;
            }
        }
        float mt = 1f - t;
        return 3f * mt * mt * t * y1
                + 3f * mt * t * t * y2 + t * t * t;
    }

    /** v1128: 氛围覆盖画家分派（史诗皮通用位）：
     * 与景画家同构——按 skin.id 分派，本轮只实
     * 装春节；未实装的 id 一律空画（标记先行、
     * 画家后补时只动本分派）。tMs 与背景景同一
     * 相位源（当刻 currentTimeMillis）。 */
    static void drawPanelFxOverlay(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs) {
        if (skin == null || b.width() <= 0
                || b.height() <= 0) {
            return;
        }
        switch (skin.id) {
            case "spring":
                drawSpringOverlay(cv, b, radiusPx,
                        skin, density, p, tMs);
                break;
            case "laba":
                drawLabaOverlay(cv, b, radiusPx,
                        skin, density, p, tMs);
                break;
            case "yuanxiao":
                drawYuanxiaoOverlay(cv, b, radiusPx,
                        skin, density, p, tMs);
                break;
            case "qingming":
                drawQingmingOverlay(cv, b, radiusPx,
                        skin, density, p, tMs);
                break;
            case "duanwu":
                drawDuanwuOverlay(cv, b, radiusPx,
                        skin, density, p, tMs);
                break;
            case "qixi":
                drawQixiOverlay(cv, b, radiusPx,
                        skin, density, p, tMs);
                break;
            case "zhongqiu":
                drawZhongqiuOverlay(cv, b, radiusPx,
                        skin, density, p, tMs);
                break;
            case "chongyang":
                drawChongyangOverlay(cv, b, radiusPx,
                        skin, density, p, tMs);
                break;
            // v1147: 五大现代节日升史诗皮覆盖层。
            case "newyear":
                drawNewyearOverlay(cv, b, radiusPx,
                        skin, density, p, tMs);
                break;
            case "labour":
                drawLabourOverlay(cv, b, radiusPx,
                        skin, density, p, tMs);
                break;
            case "children":
                drawChildrenOverlay(cv, b, radiusPx,
                        skin, density, p, tMs);
                break;
            case "national":
                drawNationalOverlay(cv, b, radiusPx,
                        skin, density, p, tMs);
                break;
            case "christmas":
                drawChristmasOverlay(cv, b, radiusPx,
                        skin, density, p, tMs);
                break;
            case "caihong":
                // v1159: 彩虹山峦（四级通用）覆盖层。
                drawRainbowOverlay(cv, b, radiusPx,
                        skin, density, p, tMs);
                break;
            default:
                break;
        }
    }

    /** v1159 彩虹山峦覆盖层（四级）：彩雾 8
     * 团缓漂（景前一层、虹色低 alpha）+ 棱镜
     * 微粒 11 闪 + 点击棱镜迸溅（skinTap 观察
     * 状态：点击点棱镜水滴四溅 + 光圈扩散、包
     * 络随共享 900ms 窗消散、一次性不进常驻
     * 账）。常驻约 19 图元/帧，与景内约 88 合
     * 计约 102（瞬时点击另加约 12）。 */
    private static void drawRainbowOverlay(Canvas cv,
            Rect b, float radiusPx, Skin skin,
            float density, Paint p, long tMs) {
        int save = cv.save();
        Path clip = new Path();
        clip.addRoundRect(new RectF(b), radiusPx,
                radiusPx, Path.Direction.CW);
        cv.clipPath(clip);
        float us = Math.min(b.width() / 340f,
                b.height() / 620f);
        int[] hues = {0xFFE86A5E, 0xFFF2A65A,
                0xFFFFD166, 0xFF7FCB7F, 0xFF5EA8E8,
                0xFF9B7FE0};
        p.setStyle(Paint.Style.FILL);
        // 彩雾 8（缓漂软团）。
        for (int i = 0; i < 8; i++) {
            float mx = b.left + (0.12f + fxSeed(i,
                    0.47f) * 0.76f) * b.width()
                    + (float) Math.sin(tMs / (7000.0
                            + i * 900.0) + i * 2.1f)
                            * b.width() * 0.03f;
            float my = b.top + (0.14f + fxSeed(i,
                    0.91f) * 0.68f) * b.height();
            drawFxGlow(cv, mx, my, (30f + fxSeed(i,
                    0.63f) * 26f) * us,
                    hues[i % hues.length], 20, p);
        }
        // 棱镜微粒 11（四角星闪、错相）。
        for (int i = 0; i < 11; i++) {
            float px = b.left + (0.06f + fxSeed(i,
                    0.19f) * 0.88f) * b.width();
            float py = b.top + (0.05f + fxSeed(i,
                    0.53f) * 0.86f) * b.height();
            float tw = 0.5f + 0.5f * (float) Math.sin(
                    tMs / (760.0 + (i % 4) * 170.0)
                            + i * 3.3f);
            drawStar4(cv, px, py, (5f + fxSeed(i,
                    0.79f) * 4f) * us,
                    hues[(i + 2) % hues.length],
                    Math.round(30f + 110f * tw), p);
        }
        // 点击棱镜迸溅（一次性）。
        float age = skinTapAge("caihong", tMs,
                TAP_PANEL);
        if (age >= 0f) {
            float cxp = b.left + skinTapFx()
                    * b.width();
            float cyp = b.top + skinTapFy()
                    * b.height();
            float env = (float) Math.sin(Math.PI
                    * Math.min(1f, age));
            // 光圈扩散。
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.6f * density);
            p.setColor(withAlpha(0xFFFFD166,
                    Math.round(170f * (1f - age))));
            cv.drawCircle(cxp, cyp, (6f + age * 54f)
                    * density, p);
            // 棱镜水滴 10（放射飞溅 + 重力垂落）。
            p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < 10; i++) {
                double ang = i * (Math.PI * 2 / 10)
                        + 0.35f;
                float dist = age * (26f + (i % 4)
                        * 9f) * density;
                float dx = cxp + (float) Math.cos(ang)
                        * dist;
                float dy = cyp + (float) Math.sin(ang)
                        * dist + age * age * 16f
                        * density;
                p.setColor(withAlpha(hues[i % 6],
                        Math.round(200f * env)));
                cv.drawCircle(dx, dy, (1.6f - age
                        * 0.7f) * density + 0.6f, p);
            }
            p.setStyle(Paint.Style.FILL);
        }
        cv.restoreToCount(save);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
    }

    /** v1148: 春节覆盖层升档（supersede v1128
     * 版三团光晕+金尘 0.55+火星 14 的旧账）：
     * C 流光扫过面板（7.0s 周期=静默 3.9s+扫
     * 过 3.1s、cubic-bezier(.45,0,.25,1)、峰
     * 值 alpha 34、1 图元）+ D 金粉红屑双料
     * （金粉 ≤12 粒 alpha ≤64/粒径 ≤2.5dp、
     * 红屑 ≤8 片 alpha ≤52/边长 ≤3dp、合计
     * 密度上限 20/帧；卡顶 28% 标题带内 alpha
     * 再减半、粒径取下限，不糊字）+ F 点击案
     * 三（最近灯笼串应声亮+金尘迸溅，一次性、
     * 不进常驻账）。旧三团光晕呼吸职能移交景
     * 内 C 节灯笼光晕分级。 */
    private static void drawSpringOverlay(Canvas cv,
            Rect b, float radiusPx, Skin skin,
            float density, Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        int save = refClip(cv, b, radiusPx);
        p.setStyle(Paint.Style.FILL);
        // C) 流光扫过：斜向金带，静默期不画。
        long sweepPh = tMs % 7000L;
        if (sweepPh >= 3900L) {
            float prog = (sweepPh - 3900L) / 3100f;
            float eased = cubicBezier(prog, 0.45f,
                    0f, 0.25f, 1f);
            int bandA = Math.round(34f
                    * (float) Math.sin(Math.PI
                            * prog));
            if (bandA > 2) {
                float cx = b.left - w * 0.25f
                        + eased * w * 1.5f;
                int saveS = cv.save();
                cv.translate(cx, b.top + h / 2f);
                cv.rotate(18f);
                float bw = w * 0.22f;
                p.setShader(new LinearGradient(
                        -bw / 2f, 0, bw / 2f, 0,
                        new int[]{withAlpha(0xFFFFD98A,
                                        0),
                                withAlpha(0xFFFFD98A,
                                        bandA),
                                withAlpha(0xFFFFD98A,
                                        0)},
                        new float[]{0f, 0.5f, 1f},
                        Shader.TileMode.CLAMP));
                cv.drawRect(-bw / 2f, -h, bw / 2f, h,
                        p);
                p.setShader(null);
                cv.restoreToCount(saveS);
            }
        }
        // D) 金粉 12 粒（缓飘 12–16s/程）。
        for (int i = 0; i < 12; i++) {
            float seed = (i * 0.61803f + 0.11f) % 1f;
            float dur = 12000f + (i % 4) * 1000f;
            float yy = (seed + tMs / dur) % 1f;
            float xx = ((i * 0.75488f + 0.05f) % 1f)
                    + (float) Math.sin(tMs / 3600.0
                            + i * 1.9f) * 0.012f;
            float px = b.left + xx * w;
            float py = b.top + yy * h;
            float twk = 0.55f + 0.45f
                    * (float) Math.sin(tMs / 700.0
                            + i * 1.71f);
            int a = Math.round(64f * twk);
            float r = (1.2f + (i % 3) * 0.6f)
                    * density;
            if (yy < 0.28f) {
                // 标题带：alpha 减半、粒径下限。
                a /= 2;
                r = 1.2f * density;
            }
            if (a > 2) {
                p.setColor(withAlpha(0xFFFFE9B0, a));
                cv.drawCircle(px, py, r, p);
            }
        }
        // D) 红屑 8 片（翻转飘落 10–14s/程）。
        for (int i = 0; i < 8; i++) {
            float seed = (i * 0.75488f + 0.31f) % 1f;
            float dur = 10000f + (i % 4) * 1000f;
            float yy = (seed + tMs / dur) % 1f;
            float xx = ((i * 0.61803f + 0.17f) % 1f)
                    + (float) Math.sin(tMs / 2900.0
                            + i * 2.6f) * 0.014f;
            float px = b.left + xx * w;
            float py = b.top + yy * h;
            int a = Math.round(52f * (0.6f + 0.4f
                    * (float) Math.sin(tMs / 810.0
                            + i * 2.2f)));
            float sz = (2.2f + (i % 2) * 0.8f)
                    * density;
            if (yy < 0.28f) {
                a /= 2;
                sz = 2.2f * density;
            }
            if (a > 2) {
                int saveS = cv.save();
                cv.translate(px, py);
                cv.rotate((float) (tMs / 9.0
                        * (i % 2 == 0 ? 1 : -1)
                        + i * 47f) % 360f);
                p.setColor(withAlpha(i % 2 == 0
                        ? 0xFFE85D5D : 0xFFD93A2B,
                        a));
                cv.drawRect(-sz / 2f, -sz / 3f,
                        sz / 2f, sz / 3f, p);
                cv.restoreToCount(saveS);
            }
        }
        // F) 点击案三：最近灯笼串应声亮（光晕
        // 0.6s 正弦冲至 1.6 倍后回落）+ 触点金
        // 尘迸溅 10 粒（0.9s 一次性）。
        float tapAge = springTapAge(tMs, TAP_PANEL);
        if (tapAge >= 0f) {
            float fx = springTapFx();
            float fy = springTapFy();
            float[] strX = {0.135f, 0.238f, 0.445f,
                    0.865f};
            float best = strX[0];
            float bd = Float.MAX_VALUE;
            for (float sx : strX) {
                float d = Math.abs(fx - sx);
                if (d < bd) {
                    bd = d;
                    best = sx;
                }
            }
            float env = tapAge < (0.6f / 0.9f)
                    ? (float) Math.sin(Math.PI
                            * tapAge / (0.6f / 0.9f))
                    : 0f;
            if (env > 0.02f) {
                float lx = b.left + best * w;
                float ly = b.top + h * 0.13f;
                drawFxGlow(cv, lx, ly, w * 0.085f,
                        0xFFFFB45E,
                        Math.round(105f * env), p);
                drawFxGlow(cv, lx, ly, w * 0.042f,
                        0xFFFFD98A,
                        Math.round(150f * env), p);
            }
            float px = b.left + fx * w;
            float py = b.top + fy * h;
            float ease = 1f - (1f - tapAge)
                    * (1f - tapAge) * (1f - tapAge);
            int da = Math.round(170f * (1f - tapAge));
            if (da > 2) {
                p.setColor(withAlpha(0xFFFFD98A,
                        da));
                for (int i = 0; i < 10; i++) {
                    double ang = Math.toRadians(
                            i * 36f + 15f);
                    float dist = ease * (26f
                            + (i % 3) * 10f) * density;
                    float dx = (float) Math.cos(ang)
                            * dist;
                    float dy = (float) Math.sin(ang)
                            * dist + ease * ease
                                    * 14f * density;
                    cv.drawCircle(px + dx, py + dy,
                            1.6f * density, p);
                }
            }
        }
        cv.restoreToCount(save);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
    }


    /** v1147: 元旦覆盖层——金火星自上斜落漫过
     * 卡面（与景内 D2 同题、覆盖层浓度略高）：
     * 14 点定籽斜落 + 轻摆 + 闪烁，金色细疏，
     * 只添跨年气不抢字。 */
    private static void drawNewyearOverlay(Canvas cv,
            Rect b, float radiusPx, Skin skin,
            float density, Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        int save = refClip(cv, b, radiusPx);
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 14; i++) {
            float seed = (i * 0.75488f + 0.13f) % 1f;
            float fall = (seed + tMs * 0.000013f
                    * (1 + i % 3)) % 1f;
            float xx = ((i * 0.61803f + 0.05f) % 1f)
                    - fall * 0.12f;
            float twk = 0.6f + 0.4f
                    * (float) Math.sin(tMs / 800.0
                            + i * 1.71f);
            p.setColor(withAlpha(0xFFFFC46B,
                    Math.round(105 * twk)));
            cv.drawCircle(b.left + xx * w,
                    b.top + fall * h,
                    (1.2f + (i % 3) * 0.45f) * density,
                    p);
        }
        cv.restoreToCount(save);
        p.setStyle(Paint.Style.FILL);
    }

    /** v1147: 劳动覆盖层——晨光金尘上浮漫过卡
     * 面：12 点定籽缓升 + 横摆，粒径小密度
     * 疏，像清晨田里的浮尘。 */
    private static void drawLabourOverlay(Canvas cv,
            Rect b, float radiusPx, Skin skin,
            float density, Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        int save = refClip(cv, b, radiusPx);
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 12; i++) {
            float seed = (i * 0.61803f + 0.07f) % 1f;
            float up = (seed + tMs * 0.000009f
                    * (1 + i % 2)) % 1f;
            float xx = ((i * 0.75488f + 0.09f) % 1f)
                    + (float) Math.sin(tMs / 3400.0
                            + i * 1.3f) * 0.01f;
            p.setColor(withAlpha(0xFFFFD98A,
                    Math.round(95 * (float) Math.sin(
                            Math.PI * up))));
            cv.drawCircle(b.left + xx * w,
                    b.top + (1f - up) * h,
                    (1.1f + (i % 3) * 0.4f) * density,
                    p);
        }
        cv.restoreToCount(save);
        p.setStyle(Paint.Style.FILL);
    }

    /** v1147: 儿童覆盖层——透明泡泡升空漫过卡
     * 面：10 枚定籽泡泡缓升，只描边 + 一点高
     * 光，不糊深色字（本皮浅底深字，泡影走白
     * 边 + 极淡蓝芯）。 */
    private static void drawChildrenOverlay(Canvas cv,
            Rect b, float radiusPx, Skin skin,
            float density, Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        int save = refClip(cv, b, radiusPx);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f,
                density * 0.9f));
        for (int i = 0; i < 10; i++) {
            float up = ((i * 0.61803f + 0.03f)
                    + tMs * 0.000011f * (1 + i % 3))
                    % 1f;
            float bx = b.left
                    + ((i * 0.75488f + 0.11f) % 1f) * w
                    + (float) Math.sin(tMs / 2600.0
                            + i * 2.0f) * w * 0.008f;
            float by = b.top + (1f - up) * h;
            float br = (2.6f + (i % 4) * 1.1f)
                    * density;
            int a = Math.round(120
                    * (float) Math.sin(Math.PI * up));
            p.setColor(withAlpha(0xFFFFFFFF, a));
            cv.drawCircle(bx, by, br, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(withAlpha(0xFFFFFFFF,
                    Math.min(200, a + 60)));
            cv.drawCircle(bx - br * 0.35f,
                    by - br * 0.35f, br * 0.26f, p);
            p.setStyle(Paint.Style.STROKE);
        }
        cv.restoreToCount(save);
        p.setStyle(Paint.Style.FILL);
    }

    /** v1147: 国庆覆盖层——金粉自烟花处飘落漫
     * 过卡面：14 点定籽细粉缓落 + 轻摆闪烁，
     * 疏落不抢字。 */
    private static void drawNationalOverlay(Canvas cv,
            Rect b, float radiusPx, Skin skin,
            float density, Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        int save = refClip(cv, b, radiusPx);
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 14; i++) {
            float seed = (i * 0.75488f + 0.17f) % 1f;
            float fall = (seed + tMs * 0.000010f
                    * (1 + i % 3)) % 1f;
            float xx = ((i * 0.61803f + 0.08f) % 1f)
                    + (float) Math.sin(tMs / 3000.0
                            + i * 1.9f) * 0.012f;
            float twk = 0.6f + 0.4f
                    * (float) Math.sin(tMs / 1000.0
                            + i * 2.3f);
            p.setColor(withAlpha(0xFFFFD98A,
                    Math.round(100 * twk)));
            cv.drawCircle(b.left + xx * w,
                    b.top + fall * h,
                    (1.0f + (i % 3) * 0.4f) * density,
                    p);
        }
        cv.restoreToCount(save);
        p.setStyle(Paint.Style.FILL);
    }

    /** v1147: 圣诞覆盖层——六角星形西洋雪片飘
     * 落漫过卡面（与大雪中式雪点区分）：10 枚
     * 定籽雪片（六辐 + 枝杈）缓落轻摆，伴天
     * 顶极光微光一团。 */
    private static void drawChristmasOverlay(Canvas cv,
            Rect b, float radiusPx, Skin skin,
            float density, Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        int save = refClip(cv, b, radiusPx);
        drawFxGlow(cv, b.left + w * 0.5f, b.top,
                w * 0.55f, 0xFF5EEAD4, 13, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 10; i++) {
            float seed = (i * 0.75488f + 0.05f) % 1f;
            float fall = (seed + tMs * 0.000008f
                    * (1 + i % 2)) % 1f;
            float cx = b.left
                    + ((i * 0.61803f + 0.04f) % 1f) * w
                    + (float) Math.sin(tMs / 3200.0
                            + i * 1.5f) * w * 0.01f;
            float cy = b.top + fall * h;
            float r = (3.0f + (i % 3) * 0.9f)
                    * density;
            int a = Math.round(150
                    * (float) Math.sin(Math.PI * fall)
                    + 40);
            p.setColor(withAlpha(0xFFF2F7EE,
                    Math.min(190, a)));
            p.setStrokeWidth(Math.max(1f,
                    density * 0.8f));
            for (int k = 0; k < 6; k++) {
                double ang = Math.PI / 3 * k
                        + i * 0.4f;
                float ex = cx + (float) Math.cos(ang)
                        * r;
                float ey = cy + (float) Math.sin(ang)
                        * r;
                cv.drawLine(cx, cy, ex, ey, p);
                float mx = cx + (float) Math.cos(ang)
                        * r * 0.55f;
                float my = cy + (float) Math.sin(ang)
                        * r * 0.55f;
                double a1 = ang + 0.6f;
                double a2 = ang - 0.6f;
                cv.drawLine(mx, my, mx
                        + (float) Math.cos(a1) * r * 0.3f,
                        my + (float) Math.sin(a1)
                                * r * 0.3f, p);
                cv.drawLine(mx, my, mx
                        + (float) Math.cos(a2) * r * 0.3f,
                        my + (float) Math.sin(a2)
                                * r * 0.3f, p);
            }
        }
        p.setStrokeCap(Paint.Cap.BUTT);
        cv.restoreToCount(save);
        p.setStyle(Paint.Style.FILL);
    }

    /** 覆盖层光晕一团：径向渐变（芯色带 alpha →
     * 边缘全透），以整圆绘制、靠上层圆角裁形收
     * 边。 */
    private static void drawFxGlow(Canvas cv,
            float cx, float cy, float r, int color,
            int alpha, Paint p) {
        if (r <= 0 || alpha <= 0) {
            return;
        }
        p.setShader(new android.graphics
                .RadialGradient(cx, cy, r,
                new int[]{withAlpha(color, alpha),
                        withAlpha(color, 0)},
                new float[]{0f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy, r, p);
        p.setShader(null);
    }

    /** v1128: 烟花火星——14 点定籽疏星：慢速下
     * 飘 + 轻摆 + 正弦闪烁，金白两色，芯 alpha
     * 上限 80、晕 alpha 上限 26，盖卡面不压字。 */
    private static void drawSpringEmbers(Canvas cv,
            Rect b, Paint p, float density,
            long tMs) {
        float w = b.width();
        float h = b.height();
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 14; i++) {
            float seed = (i * 0.75488f + 0.13f) % 1f;
            float speed = 0.020f + (i % 5) * 0.006f;
            float yy = (seed + tMs * speed / 1000f)
                    % 1f;
            float xx = ((i * 0.61803f + 0.07f) % 1f)
                    + (float) Math.sin(tMs / 3900f
                            + i * 2.3f) * 0.012f;
            float tw = 0.55f + 0.45f
                    * (float) Math.sin(tMs / 640f
                            + i * 1.71f);
            if (tw <= 0.08f) {
                continue;
            }
            float r = (0.9f + (i % 3) * 0.4f)
                    * density;
            float px = b.left + xx * w;
            float py = b.top + yy * h;
            int col = (i % 3 == 0) ? 0xFFFFF3D6
                    : 0xFFFFC46B;
            p.setColor(withAlpha(col,
                    Math.round(26 * tw)));
            cv.drawCircle(px, py, r * 2.6f, p);
            p.setColor(withAlpha(col,
                    Math.round(80 * tw)));
            cv.drawCircle(px, py, r, p);
        }
    }
    /** v1130: 腊八覆盖层（预览定版）：极细热气
     * 丝漫过卡面下 2/3 + 零星火星上飘——八款中
     * 强度最克制，顶部信息卡保持清净。 */
    /** v1158 D20+F: 腊八覆盖层升档——热气丝
     * 12 + 火星 8、只在下 2/3 活动（沿现行口
     * 径、顶部信息卡清净），单粒 alpha ≤56、
     * 标题带（顶 28%）内再减半（本款活动区
     * 本在带外、规则同挂）。F: 点面板蒸汽
     * puff 6 团 + 火星迸溅 8 粒 + 晕 2（峰值
     * 16、900ms 窗内、不进常驻账）。 */
    private static void drawLabaOverlay(Canvas cv,
            Rect b, float radiusPx, Skin skin,
            float density, Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        int save = refClip(cv, b, radiusPx);
        float u = density;
        float zoneTop = b.top + h * 0.34f;
        p.setStyle(Paint.Style.FILL);
        // 热气丝 12: 下 2/3 内盘旋上升的淡丝。
        for (int i = 0; i < 12; i++) {
            float sd = fxSeed(i, 0.41f);
            float ph = ((tMs + (long) (sd * 8000f))
                    % 8000L) / 8000f;
            float cx = b.left + w * fxSeed(i, 0.63f)
                    + (float) Math.sin(ph * 5.2f
                            + sd * 6.28f) * u * 6f;
            float cy = b.bottom - h * 0.04f
                    - ph * (h * 0.60f);
            if (cy < zoneTop) {
                continue;
            }
            int sv = cv.save();
            cv.translate(cx, cy);
            cv.scale(0.62f, 2.1f);
            drawFxGlow(cv, 0, 0, u * 9f,
                    0xFFFFEED2, Math.round(40f
                            * sinEnv(ph)), p);
            cv.restoreToCount(sv);
        }
        // 火星 8: 下 2/3 内缓升。
        for (int i = 0; i < 8; i++) {
            float sd = fxSeed(i, 0.77f);
            float ph = ((tMs + (long) (sd * 6000f))
                    % 6000L) / 6000f;
            float px = b.left + w * fxSeed(i, 0.29f);
            float py = b.bottom - h * 0.05f
                    - ph * h * 0.55f;
            if (py < zoneTop) {
                continue;
            }
            p.setColor(withAlpha(i % 3 == 0
                    ? 0xFFFFD98A : 0xFFFF9A4A,
                    Math.round(56f * sinEnv(ph))));
            cv.drawCircle(px, py, u * 1.15f, p);
        }
        // F 点击：蒸汽 puff 6 + 火星 8 + 晕 2。
        float tapAge = skinTapAge(skin.id, tMs,
                TAP_PANEL);
        if (tapAge >= 0f) {
            float tx = b.left + skinTapFx() * w;
            float ty = b.top + skinTapFy() * h;
            float ease = 1f - (1f - tapAge)
                    * (1f - tapAge);
            int baseA = Math.round(56f
                    * (1f - tapAge));
            for (int i = 0; i < 6; i++) {
                double ang = Math.toRadians(
                        i * 60f + 20f);
                float dist = ease * u * (10f
                        + (i % 3) * 5f);
                drawFxGlow(cv, tx + (float) Math
                                .cos(ang) * dist,
                        ty + (float) Math.sin(ang)
                                * dist * 0.6f
                                - ease * u * 6f,
                        u * (5f + ease * 6f),
                        0xFFFFEED2, baseA, p);
            }
            for (int i = 0; i < 8; i++) {
                double ang = Math.toRadians(
                        15f + i * 42f);
                float dist = ease * u * (13f
                        + (i % 4) * 4f);
                p.setColor(withAlpha(i % 2 == 0
                        ? 0xFFFFD98A : 0xFFFF9A4A,
                        Math.round(170f
                                * (1f - tapAge))));
                cv.drawCircle(tx + (float) Math
                                .cos(ang) * dist,
                        ty + (float) Math.sin(ang)
                                * dist - ease * ease
                                * u * 5f,
                        u * 1.2f, p);
            }
            drawFxGlow(cv, tx, ty, u * 8f,
                    0xFFFFB35E, baseA, p);
            drawFxGlow(cv, tx, ty, u * 4f,
                    0xFFFFE9B0, baseA, p);
        }
        cv.restoreToCount(save);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
    }

    /** v1158 D20+F: 元宵覆盖层升档——光尘
     * 12 + 彩屑 8 沉降漫卡面，单粒 alpha
     * ≤60、粒径 ≤2.5dp、标题带减半、恒速不
     * 停驻。F: 点面板彩屑迸溅 10 片 + 光晕
     * 闪 4（峰值 14）。 */
    private static void drawYuanxiaoOverlay(
            Canvas cv, Rect b, float radiusPx,
            Skin skin, float density, Paint p,
            long tMs) {
        float w = b.width();
        float h = b.height();
        int save = refClip(cv, b, radiusPx);
        float u = density;
        int[] pal = {0xFFFF6B5E, 0xFFFFD166,
                0xFF5ED6C4, 0xFFFF9EC7};
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 12; i++) {
            float sd = fxSeed(i, 0.31f);
            float ph = ((tMs + (long) (sd * 11000f))
                    % 11000L) / 11000f;
            float px = b.left + w * fxSeed(i, 0.53f)
                    + (float) Math.sin(ph * 4.4f
                            + sd * 6.28f) * u * 4f;
            float py = b.top - h * 0.02f
                    + ph * h * 1.02f;
            float band = py < b.top + h * 0.28f
                    ? 0.5f : 1f;
            p.setColor(withAlpha(pal[i % 4],
                    Math.round(56f * sinEnv(ph)
                            * band)));
            cv.drawCircle(px, py, u * (0.9f
                    + (i % 3) * 0.35f), p);
        }
        for (int i = 0; i < 8; i++) {
            float sd = fxSeed(i, 0.71f);
            float ph = ((tMs + (long) (sd * 9500f))
                    % 9500L) / 9500f;
            float px = b.left + w * fxSeed(i, 0.87f)
                    + (float) Math.sin(ph * 5.6f
                            + sd * 6.28f) * u * 5f;
            float py = b.top + ph * h * 0.98f;
            float band = py < b.top + h * 0.28f
                    ? 0.5f : 1f;
            int sv = cv.save();
            cv.translate(px, py);
            cv.rotate(ph * 280f + sd * 160f);
            float sq = (float) Math.abs(Math.cos(
                    ph * 8f + sd * 6.28f));
            p.setColor(withAlpha(pal[(i + 1) % 4],
                    Math.round(60f * sinEnv(ph)
                            * band)));
            cv.drawRect(-u * 1.25f, -u * 1.25f * sq
                    - u * 0.25f, u * 1.25f,
                    u * 1.25f * sq + u * 0.25f, p);
            cv.restoreToCount(sv);
        }
        float tapAge = skinTapAge(skin.id, tMs,
                TAP_PANEL);
        if (tapAge >= 0f) {
            float tx = b.left + skinTapFx() * w;
            float ty = b.top + skinTapFy() * h;
            float ease = 1f - (1f - tapAge)
                    * (1f - tapAge);
            for (int i = 0; i < 10; i++) {
                double ang = Math.toRadians(
                        i * 36f + 12f);
                float dist = ease * u * (11f
                        + (i % 4) * 4.5f);
                int sv = cv.save();
                cv.translate(tx + (float) Math
                                .cos(ang) * dist,
                        ty + (float) Math.sin(ang)
                                * dist + ease * ease
                                * u * 7f);
                cv.rotate(i * 47f + ease * 160f);
                p.setColor(withAlpha(pal[i % 4],
                        Math.round(190f
                                * (1f - tapAge))));
                cv.drawRect(-u * 1.4f, -u * 0.8f,
                        u * 1.4f, u * 0.8f, p);
                cv.restoreToCount(sv);
            }
            for (int i = 0; i < 4; i++) {
                drawFxGlow(cv, tx, ty, u * (4f
                        + i * 2.6f + ease * 5f),
                        pal[i % 4], Math.round(60f
                                * (1f - tapAge)), p);
            }
        }
        cv.restoreToCount(save);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
    }

    /** v1158 D22+F: 清明覆盖层升档——雨丝
     * 16 + 水滴滑落 6 织过卡面（卡面段更细
     * 更淡、深青雨丝、单粒 alpha ≤44），偶
     * 有一滴沿卡面滑下留痕淡出。F: 点面板
     * 两圈涟漪应声扩散（1s easeOutCubic 压
     * 进 900ms 点击窗）+ 雨滴迸溅 8 粒 + 晕
     * 2（峰值 12）。 */
    private static void drawQingmingOverlay(
            Canvas cv, Rect b, float radiusPx,
            Skin skin, float density, Paint p,
            long tMs) {
        float w = b.width();
        float h = b.height();
        int save = refClip(cv, b, radiusPx);
        float u = density;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 16; i++) {
            float sd = fxSeed(i, 0.47f);
            float ph = ((tMs + (long) (sd * 1700f))
                    % 1700L) / 1700f;
            float px = b.left + w * fxSeed(i, 0.61f)
                    + ph * w * 0.05f;
            float py = b.top - h * 0.04f
                    + ph * h * 1.04f;
            float band = py < b.top + h * 0.28f
                    ? 0.5f : 1f;
            p.setStrokeWidth(u * 0.8f);
            p.setColor(withAlpha(0xFF3E5C46,
                    Math.round(44f * band
                            * sinEnv(ph * 0.92f
                                    + 0.04f))));
            float len = u * (6f + sd * 4f);
            cv.drawLine(px + len * 0.22f,
                    py - len * 0.62f,
                    px - len * 0.22f,
                    py + len * 0.62f, p);
        }
        // 水滴滑落 6: 沿卡面缓滑、留痕淡出。
        for (int i = 0; i < 6; i++) {
            float sd = fxSeed(i, 0.83f);
            float ph = ((tMs + (long) (sd * 9000f))
                    % 9000L) / 9000f;
            float px = b.left + w * fxSeed(i, 0.19f)
                    + ph * w * 0.012f;
            float py = b.top + h * (0.06f
                    + ph * 0.8f);
            float band = py < b.top + h * 0.28f
                    ? 0.5f : 1f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(withAlpha(0xFF33503C,
                    Math.round(44f * band
                            * sinEnv(ph))));
            cv.drawCircle(px, py, u * 1.15f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(u * 0.7f);
            p.setColor(withAlpha(0xFF33503C,
                    Math.round(26f * band
                            * sinEnv(ph))));
            cv.drawLine(px - ph * w * 0.012f,
                    py - u * 9f * (0.3f + ph), px,
                    py - u * 1.6f, p);
        }
        p.setStyle(Paint.Style.FILL);
        float tapAge = skinTapAge(skin.id, tMs,
                TAP_PANEL);
        if (tapAge >= 0f) {
            float tx = b.left + skinTapFx() * w;
            float ty = b.top + skinTapFy() * h;
            float ease = 1f - (1f - tapAge)
                    * (1f - tapAge) * (1f - tapAge);
            for (int r = 0; r < 2; r++) {
                float rp = Math.max(0f, Math.min(1f,
                        tapAge * 1.15f - r * 0.22f));
                float re = 1f - (1f - rp) * (1f - rp)
                        * (1f - rp);
                int sv = cv.save();
                cv.translate(tx, ty);
                cv.scale(1f, 0.38f);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(u * 1f);
                p.setColor(withAlpha(0xFF46684E,
                        Math.round(130f * (1f - rp))));
                cv.drawCircle(0, 0, u * (3f
                        + re * 17f), p);
                cv.restoreToCount(sv);
            }
            p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < 8; i++) {
                double ang = Math.toRadians(
                        20f + i * 40f);
                float dist = ease * u * (9f
                        + (i % 3) * 4f);
                p.setColor(withAlpha(0xFF3E5C46,
                        Math.round(150f
                                * (1f - tapAge))));
                cv.drawCircle(tx + (float) Math
                                .cos(ang) * dist,
                        ty + (float) Math.sin(ang)
                                * dist * 0.55f,
                        u * 1.05f, p);
            }
            drawFxGlow(cv, tx, ty, u * 6f,
                    0xFF7FA86B, Math.round(40f
                            * (1f - tapAge)), p);
            drawFxGlow(cv, tx, ty, u * 3f,
                    0xFFA9CFA0, Math.round(40f
                            * (1f - tapAge)), p);
        }
        cv.restoreToCount(save);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
    }

    /** v1158 D20+F: 端午覆盖层升档——水雾
     * 12 + 水珠 8 漫过卡面、下半部偏重（沿
     * 现行口径），粒子圆润、单粒 alpha
     * ≤56、标题带减半。F: 点面板水花迸溅
     * 12 珠抛物线散开 + 喷雾 4（峰值 16）。 */
    private static void drawDuanwuOverlay(Canvas cv,
            Rect b, float radiusPx, Skin skin,
            float density, Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        int save = refClip(cv, b, radiusPx);
        float u = density;
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 12; i++) {
            float sd = fxSeed(i, 0.37f);
            float ph = ((tMs + (long) (sd * 10000f))
                    % 10000L) / 10000f;
            float px = b.left + w * fxSeed(i, 0.51f)
                    + (float) Math.sin(ph * 4.6f
                            + sd * 6.28f) * u * 6f;
            float py = b.top + h * (0.30f
                    + fxSeed(i, 0.67f) * 0.64f)
                    + (float) Math.sin(ph * 6.28f)
                            * u * 3f;
            int sv = cv.save();
            cv.translate(px, py);
            cv.scale(1.8f, 0.7f);
            drawFxGlow(cv, 0, 0, u * 7.5f,
                    0xFFD8FFF0, Math.round(34f
                            * sinEnv(ph)), p);
            cv.restoreToCount(sv);
        }
        for (int i = 0; i < 8; i++) {
            float sd = fxSeed(i, 0.79f);
            float ph = ((tMs + (long) (sd * 7500f))
                    % 7500L) / 7500f;
            float px = b.left - w * 0.02f
                    + ph * w * 1.04f;
            float py = b.top + h * (0.42f
                    + fxSeed(i, 0.23f) * 0.5f)
                    + (float) Math.sin(ph * 6f
                            + sd * 6.28f) * u * 3.4f;
            p.setColor(withAlpha(0xFFBFF2DF,
                    Math.round(56f * sinEnv(ph))));
            cv.drawCircle(px, py, u * (1f
                    + (i % 3) * 0.3f), p);
        }
        float tapAge = skinTapAge(skin.id, tMs,
                TAP_PANEL);
        if (tapAge >= 0f) {
            float tx = b.left + skinTapFx() * w;
            float ty = b.top + skinTapFy() * h;
            for (int i = 0; i < 12; i++) {
                float sd = fxSeed(i, 0.57f);
                float vx = (fxSeed(i, 0.31f) - 0.5f)
                        * w * 0.30f;
                float vy0 = h * (0.13f
                        + sd * 0.13f);
                float px = tx + vx * tapAge;
                float py = ty - vy0 * tapAge
                        + vy0 * 1.2f * tapAge
                                * tapAge;
                p.setColor(withAlpha(i % 3 == 0
                        ? 0xFFBFF2DF : 0xFFEAFBF2,
                        Math.round(180f
                                * (1f - tapAge))));
                cv.drawCircle(px, py, u * (1f
                        + sd * 0.7f), p);
            }
            for (int i = 0; i < 4; i++) {
                double ang = Math.toRadians(
                        i * 90f + 30f);
                float dist = tapAge * u * 12f;
                drawFxGlow(cv, tx + (float) Math
                                .cos(ang) * dist,
                        ty + (float) Math.sin(ang)
                                * dist * 0.6f,
                        u * 5f, 0xFFD8FFF0,
                        Math.round(46f
                                * (1f - tapAge)), p);
            }
        }
        cv.restoreToCount(save);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
    }

    /** v1158 D20+F: 七夕覆盖层升档——星尘
     * 14 + 星芒 6 漫过卡面，单粒 alpha
     * ≤58、近透明，标题带减半；银河光晕斜
     * 扫与景内同相位。F: 点面板小流星自触
     * 点划出（拖尾 6 点）+ 星尘迸溅 8 粒 +
     * 星点闪 1（峰值 15）。 */
    private static void drawQixiOverlay(Canvas cv,
            Rect b, float radiusPx, Skin skin,
            float density, Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        int save = refClip(cv, b, radiusPx);
        float u = density;
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 14; i++) {
            float tw = 0.5f + 0.5f * (float) Math
                    .sin(tMs * 2 * Math.PI
                            / (1800.0 + i * 140.0)
                            + i * 1.53f);
            float px = b.left + w * fxSeed(i, 0.27f);
            float py = b.top + h * fxSeed(i, 0.43f);
            float band = py < b.top + h * 0.28f
                    ? 0.5f : 1f;
            p.setColor(withAlpha(0xFFDCD6FF,
                    Math.round(58f * band
                            * (0.35f + 0.65f * tw))));
            cv.drawCircle(px, py, u * 0.95f, p);
        }
        for (int i = 0; i < 6; i++) {
            float tw = 0.5f + 0.5f * (float) Math
                    .sin(tMs * 2 * Math.PI
                            / (2300.0 + i * 170.0)
                            + i * 2.31f);
            float px = b.left + w * fxSeed(i, 0.69f);
            float py = b.top + h * fxSeed(i, 0.13f);
            float band = py < b.top + h * 0.28f
                    ? 0.5f : 1f;
            drawStar4(cv, px, py, u * (1.9f
                    + 1.1f * tw), 0xFFEDEAFF,
                    Math.round(58f * band
                            * (0.4f + 0.6f * tw)), p);
        }
        // 银河光晕斜扫（与景内流光同相位）。
        float swPh = ((tMs % 9000L)) / 9000f;
        int sv = cv.save();
        cv.translate(b.left + swPh * w,
                b.top + h * (0.05f + swPh * 0.36f));
        cv.rotate(24f);
        cv.scale(3f, 0.5f);
        drawFxGlow(cv, 0, 0, w * 0.05f,
                0xFFBDB4F2, Math.round(22f
                        * sinEnv(swPh)), p);
        cv.restoreToCount(sv);
        float tapAge = skinTapAge(skin.id, tMs,
                TAP_PANEL);
        if (tapAge >= 0f) {
            float tx = b.left + skinTapFx() * w;
            float ty = b.top + skinTapFy() * h;
            float ease = 1f - (1f - tapAge)
                    * (1f - tapAge);
            // 小流星：头 + 拖尾 6 点。
            float hx = tx + ease * w * 0.14f;
            float hy = ty + ease * h * 0.05f;
            for (int i = 0; i < 6; i++) {
                float back = i / 6f;
                p.setColor(withAlpha(0xFFEDEAFF,
                        Math.round(170f * (1f - back)
                                * (1f - tapAge))));
                cv.drawCircle(hx - back * w * 0.05f,
                        hy - back * h * 0.018f,
                        u * (1.4f - back * 0.8f), p);
            }
            drawStar4(cv, hx, hy, u * 3.4f,
                    0xFFF4F1FF, Math.round(220f
                            * (1f - tapAge)), p);
            for (int i = 0; i < 8; i++) {
                double ang = Math.toRadians(
                        i * 45f + 8f);
                float dist = ease * u * (10f
                        + (i % 3) * 4f);
                p.setColor(withAlpha(0xFFDCD6FF,
                        Math.round(160f
                                * (1f - tapAge))));
                cv.drawCircle(tx + (float) Math
                                .cos(ang) * dist,
                        ty + (float) Math.sin(ang)
                                * dist, u * 1f, p);
            }
        }
        cv.restoreToCount(save);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
    }

    /** v1158 D20+F: 中秋覆盖层升档——桂瓣
     * 12 + 银尘 8 飘过卡面，数量少、瓣大而
     * 慢，单粒 alpha ≤52、标题带减半；顶部
     * 一层极淡银辉沿现行口径。F: 点面板桂
     * 瓣迸落 6 瓣（点击窗内飘落）+ 银尘 6
     * 粒 + 月晕环 2（峰值 14）。 */
    private static void drawZhongqiuOverlay(
            Canvas cv, Rect b, float radiusPx,
            Skin skin, float density, Paint p,
            long tMs) {
        float w = b.width();
        float h = b.height();
        int save = refClip(cv, b, radiusPx);
        float u = density;
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 12; i++) {
            float sd = fxSeed(i, 0.39f);
            float cyc = 12000f + sd * 5000f;
            float ph = ((tMs + (long) (sd * cyc))
                    % (long) cyc) / cyc;
            float px = b.left + w * fxSeed(i, 0.57f)
                    + (float) Math.sin(ph * 4.2f
                            + sd * 6.28f) * u * 7f;
            float py = b.top - h * 0.03f
                    + ph * h * 1.03f;
            float band = py < b.top + h * 0.28f
                    ? 0.5f : 1f;
            drawPetalShape(cv, px, py, u * 4.2f,
                    u * 2.5f, ph * 140f + sd * 110f,
                    i % 3 == 0 ? 0xFFE8B34B
                            : 0xFFF2D98C,
                    Math.round(52f * band
                            * sinEnv(ph)), p);
        }
        for (int i = 0; i < 8; i++) {
            float sd = fxSeed(i, 0.73f);
            float ph = ((tMs + (long) (sd * 14000f))
                    % 14000L) / 14000f;
            float px = b.left + w * fxSeed(i, 0.21f)
                    + (float) Math.sin(ph * 3.2f
                            + sd * 6.28f) * u * 4f;
            float py = b.top + ph * h * 0.97f;
            float band = py < b.top + h * 0.28f
                    ? 0.5f : 1f;
            p.setColor(withAlpha(0xFFF4EFDC,
                    Math.round(52f * band
                            * sinEnv(ph))));
            cv.drawCircle(px, py, u * 0.9f, p);
        }
        // 顶部极淡银辉一层。
        drawFxGlow(cv, b.left + w * 0.72f,
                b.top - h * 0.02f, w * 0.30f,
                0xFFF7E7BE, 16, p);
        float tapAge = skinTapAge(skin.id, tMs,
                TAP_PANEL);
        if (tapAge >= 0f) {
            float tx = b.left + skinTapFx() * w;
            float ty = b.top + skinTapFy() * h;
            float ease = 1f - (1f - tapAge)
                    * (1f - tapAge);
            for (int i = 0; i < 6; i++) {
                float sd = fxSeed(i, 0.47f);
                float px = tx + (fxSeed(i, 0.83f)
                        - 0.5f) * u * 26f * ease;
                float py = ty + ease * ease
                        * u * (16f + sd * 14f);
                drawPetalShape(cv, px, py, u * 4f,
                        u * 2.4f, ease * 120f
                                + sd * 90f,
                        0xFFF2D98C, Math.round(170f
                                * (1f - tapAge)), p);
            }
            for (int i = 0; i < 6; i++) {
                double ang = Math.toRadians(
                        i * 60f + 24f);
                float dist = ease * u * (9f
                        + (i % 3) * 3.6f);
                p.setColor(withAlpha(0xFFF4EFDC,
                        Math.round(150f
                                * (1f - tapAge))));
                cv.drawCircle(tx + (float) Math
                                .cos(ang) * dist,
                        ty + (float) Math.sin(ang)
                                * dist, u * 0.95f, p);
            }
            for (int r = 0; r < 2; r++) {
                drawFxGlow(cv, tx, ty, u * (5f
                        + r * 4f + ease * 7f),
                        0xFFF7E7BE, Math.round(44f
                                * (1f - tapAge)), p);
            }
        }
        cv.restoreToCount(save);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
    }

    /** v1158 D20+F: 重阳覆盖层升档——菊瓣
     * 12 + 秋阳暖尘 8 漫过卡面，与景内同源
     * 同向、卡面段瓣影更淡，单粒 alpha
     * ≤56、标题带减半；风阵停顿时覆盖层同
     * 步停（同风阵包络）。F: 点面板菊瓣迸
     * 溅 10 瓣被风线带走（横向散开）+ 暖尘
     * 5（峰值 15）。 */
    private static void drawChongyangOverlay(
            Canvas cv, Rect b, float radiusPx,
            Skin skin, float density, Paint p,
            long tMs) {
        float w = b.width();
        float h = b.height();
        int save = refClip(cv, b, radiusPx);
        float u = density;
        long gustPh = tMs % 5500L;
        float gust = gustPh < 3000L
                ? (0.35f + 0.65f * sinEnv(gustPh
                        / 3000f)) : 0.10f;
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 12; i++) {
            float sd = fxSeed(i, 0.43f);
            float cyc = 13000f / (0.55f
                    + 0.75f * gust);
            float ph = ((tMs + (long) (sd * cyc))
                    % (long) cyc) / cyc;
            float px = b.left - w * 0.03f
                    + ph * w * 1.06f;
            float py = b.top + h * (0.12f
                    + fxSeed(i, 0.61f) * 0.7f)
                    + (float) Math.sin(ph * 5f
                            + sd * 6.28f) * u * 4.4f;
            float band = py < b.top + h * 0.28f
                    ? 0.5f : 1f;
            drawPetalShape(cv, px, py, u * 3.6f,
                    u * 2.1f, ph * 180f + sd * 90f,
                    i % 4 == 0 ? 0xFFE8A33D
                            : 0xFFF5B942,
                    Math.round(56f * band
                            * sinEnv(ph)), p);
        }
        for (int i = 0; i < 8; i++) {
            float sd = fxSeed(i, 0.79f);
            float ph = ((tMs + (long) (sd * 9000f))
                    % 9000L) / 9000f;
            float px = b.left - w * 0.02f
                    + ph * w * 1.04f;
            float py = b.top + h * fxSeed(i, 0.29f)
                    * 0.9f;
            float band = py < b.top + h * 0.28f
                    ? 0.5f : 1f;
            drawFxGlow(cv, px, py, u * 3.6f,
                    0xFFF2CE84, Math.round(30f
                            * band * sinEnv(ph)), p);
        }
        float tapAge = skinTapAge(skin.id, tMs,
                TAP_PANEL);
        if (tapAge >= 0f) {
            float tx = b.left + skinTapFx() * w;
            float ty = b.top + skinTapFy() * h;
            float ease = 1f - (1f - tapAge)
                    * (1f - tapAge);
            for (int i = 0; i < 10; i++) {
                float sd = fxSeed(i, 0.53f);
                float px = tx + ease * u * (14f
                        + sd * 22f);
                float py = ty + (fxSeed(i, 0.87f)
                        - 0.5f) * u * 15f * ease
                        + ease * ease * u * 5f;
                drawPetalShape(cv, px, py, u * 3.8f,
                        u * 2.2f, ease * 150f
                                + sd * 80f,
                        i % 3 == 0 ? 0xFFE8A33D
                                : 0xFFF5B942,
                        Math.round(175f
                                * (1f - tapAge)), p);
            }
            for (int i = 0; i < 5; i++) {
                float px = tx + ease * u * (10f
                        + i * 5f);
                float py = ty + (fxSeed(i, 0.35f)
                        - 0.5f) * u * 10f;
                drawFxGlow(cv, px, py, u * 3.4f,
                        0xFFF2CE84, Math.round(50f
                                * (1f - tapAge)), p);
            }
        }
        cv.restoreToCount(save);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
    }

    public static class PanelFxView
            extends android.view.View {
        private final Skin skin;
        private final float density;
        private final float radiusPx;
        private final Paint fxP = new Paint(
                Paint.ANTI_ALIAS_FLAG);
        private boolean suppressed;
        private int drawCount;

        public PanelFxView(
                android.content.Context ctx, Skin skin,
                float density) {
            super(ctx);
            this.skin = skin;
            this.density = density;
            // 圆角与 PanelBg 构造同口径（通用读用
            // 户滑杆、其余读规格；春节走规格值）。
            this.radiusPx = skin.common
                    ? FeatureFlags.lightPanelRadiusDp()
                            * density
                    : skin.panelRadiusDp * density;
            setClickable(false);
            setFocusable(false);
            setFocusableInTouchMode(false);
        }

        /** 覆盖画家标识（回执对账用）。 */
        public String overlayTag() {
            return fxOverlayTag(skin);
        }

        /** 本层实际 draw 次数（tick 回执对账用：
         * 与 PanelBg draws 并行涨 = 同驱在跑）。 */
        public int fxDrawCount() {
            return drawCount;
        }

        /** 菜单等交互浮层在场时让位（宿主调用）。 */
        public void setSuppressed(boolean on) {
            if (suppressed == on) {
                return;
            }
            suppressed = on;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas cv) {
            super.onDraw(cv);
            drawCount++;
            if (suppressed || skin == null) {
                return;
            }
            Rect b = new Rect(0, 0, getWidth(),
                    getHeight());
            if (b.width() <= 0 || b.height() <= 0) {
                return;
            }
            drawPanelFxOverlay(cv, b, radiusPx, skin,
                    density, fxP,
                    System.currentTimeMillis());
        }
    }

    /** 水印纹样平铺（浓度已由调用方按面板 alpha 算
     * 好）：只浮在底上，不挡内容。 */
    private static void drawWatermark(Canvas cv, Rect b,
            Skin skin, int wmA, float density, Paint p) {
        if (skin.watermark == WM_NONE || wmA <= 2) {
            return;
        }
        float tile = 46 * density;
        p.setColor(withAlpha(skin.festival
                ? skin.accent : skin.accent, wmA));
        int cols = (int) (b.width() / tile) + 2;
        int rows = (int) (b.height() / tile) + 2;
        for (int r = 0; r < rows; r++) {
            for (int col = 0; col < cols; col++) {
                float cx = b.left + col * tile
                        + (r % 2 == 0 ? 0 : tile / 2f);
                float cy = b.top + r * tile + tile / 2f;
                drawWmCell(cv, cx, cy, tile * 0.62f, skin,
                        p);
            }
        }
    }

    private static void drawWmCell(Canvas cv, float cx,
            float cy, float size, Skin skin, Paint p) {
        float u = size / 24f;
        switch (skin.watermark) {
            case WM_FU: {
                p.setStyle(Paint.Style.FILL);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTypeface(android.graphics.Typeface
                        .DEFAULT_BOLD);
                p.setTextSize(size * 0.8f);
                Paint.FontMetrics fm = p.getFontMetrics();
                cv.drawText("福", cx, cy
                        - (fm.ascent + fm.descent) / 2f, p);
                p.setTextAlign(Paint.Align.LEFT);
                p.setTypeface(android.graphics.Typeface
                        .DEFAULT);
                break;
            }
            case WM_SNOW:
                drawElement(cv, cx, cy, size, EL_FLAKE,
                        p.getColor(), 0, p);
                break;
            case WM_TERM:
                drawElement(cv, cx, cy, size,
                        skin.element, p.getColor(), 0, p);
                break;
            case WM_RAIN: {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.2f * u);
                for (int i = -1; i <= 1; i++) {
                    cv.drawLine(cx + i * 6 * u - 2 * u,
                            cy - 6 * u,
                            cx + i * 6 * u - 5 * u,
                            cy + 6 * u, p);
                }
                break;
            }
            case WM_TRI: {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.2f * u);
                Path t = new Path();
                t.moveTo(cx, cy - 8 * u);
                t.lineTo(cx + 8 * u, cy + 7 * u);
                t.lineTo(cx - 8 * u, cy + 7 * u);
                t.close();
                cv.drawPath(t, p);
                break;
            }
            case WM_STARS:
                drawElement(cv, cx, cy, size * 0.8f,
                        EL_STAR, p.getColor(), 0, p);
                break;
            case WM_MOON: {
                p.setStyle(Paint.Style.FILL);
                cv.drawCircle(cx, cy, 6.4f * u, p);
                break;
            }
            case WM_PETAL: {
                p.setStyle(Paint.Style.FILL);
                cv.drawOval(new RectF(cx - 5 * u,
                        cy - 3 * u, cx + 5 * u,
                        cy + 3 * u), p);
                break;
            }
            case WM_GRID: {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1f * u);
                cv.drawLine(cx - 9 * u, cy + 9 * u,
                        cx + 9 * u, cy - 9 * u, p);
                cv.drawLine(cx - 9 * u, cy - 3 * u,
                        cx + 3 * u, cy - 9 * u, p);
                cv.drawLine(cx - 3 * u, cy + 9 * u,
                        cx + 9 * u, cy + 3 * u, p);
                break;
            }
            case WM_DOTS: {
                p.setStyle(Paint.Style.FILL);
                cv.drawCircle(cx, cy, 2.6f * u, p);
                break;
            }
            case WM_CAL: {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.1f * u);
                cv.drawRect(cx - 8 * u, cy - 8 * u,
                        cx + 8 * u, cy + 8 * u, p);
                cv.drawLine(cx - 8 * u, cy - 2.4f * u,
                        cx + 8 * u, cy - 2.4f * u, p);
                cv.drawLine(cx - 2.4f * u, cy - 2.4f * u,
                        cx - 2.4f * u, cy + 8 * u, p);
                cv.drawLine(cx + 2.4f * u, cy - 2.4f * u,
                        cx + 2.4f * u, cy + 8 * u, p);
                break;
            }
            case WM_BURST:
                drawElement(cv, cx, cy, size * 0.9f,
                        EL_FIREWORK, p.getColor(), 0, p);
                break;
            case WM_WAVE: {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.2f * u);
                Path w = new Path();
                w.moveTo(cx - 9 * u, cy);
                w.cubicTo(cx - 5 * u, cy - 5 * u,
                        cx - 2 * u, cy + 5 * u,
                        cx + 1 * u, cy);
                w.cubicTo(cx + 4 * u, cy - 5 * u,
                        cx + 6 * u, cy + 5 * u,
                        cx + 9 * u, cy);
                cv.drawPath(w, p);
                break;
            }
            default:
                break;
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** 动态背景粒子：雪/雨/菊瓣/烟花微光——慢、淡、
     * 不闪烁（总纲②）。相位由挂载时长驱动。 */
    private static void drawDynamic(Canvas cv, Rect b,
            Skin skin, float density, Paint p) {
        long t = System.currentTimeMillis();
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        p.setStyle(Paint.Style.FILL);
        switch (skin.dynamic) {
            case DYN_SNOW: {
                p.setColor(Color.argb(120, 255, 255, 255));
                for (int i = 0; i < 26; i++) {
                    float seed = (i * 0.61803f) % 1f;
                    float speed = 0.008f
                            + (i % 5) * 0.0022f;
                    float yy = (seed + t * speed / 1000f)
                            % 1f;
                    float xx = ((i * 0.75488f) % 1f)
                            + (float) Math.sin(
                                    t / 2600f + i) * 0.012f;
                    float r = (1.1f + (i % 3) * 0.7f)
                            * density;
                    cv.drawCircle(b.left + xx * w,
                            b.top + yy * h, r, p);
                }
                break;
            }
            case DYN_RAIN: {
                p.setColor(withAlpha(skin.accent, 66));
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.1f * density);
                for (int i = 0; i < 22; i++) {
                    float seed = (i * 0.61803f) % 1f;
                    float speed = 0.05f
                            + (i % 4) * 0.012f;
                    float yy = (seed + t * speed / 1000f)
                            % 1f;
                    float xx = (i * 0.38197f) % 1f;
                    float sx = b.left + xx * w;
                    float sy = b.top + yy * h;
                    cv.drawLine(sx, sy, sx - 3.4f * density,
                            sy + 11 * density, p);
                }
                break;
            }
            case DYN_PETAL: {
                p.setColor(withAlpha(skin.accent, 74));
                for (int i = 0; i < 14; i++) {
                    float seed = (i * 0.61803f) % 1f;
                    float speed = 0.006f
                            + (i % 3) * 0.0016f;
                    float yy = (seed + t * speed / 1000f)
                            % 1f;
                    float xx = ((i * 0.75488f) % 1f)
                            + (float) Math.sin(
                                    t / 3400f + i * 1.7f)
                                    * 0.02f;
                    float s = (4.4f + (i % 3)) * density;
                    cv.drawOval(new RectF(
                            b.left + xx * w - s,
                            b.top + yy * h - s * 0.55f,
                            b.left + xx * w + s,
                            b.top + yy * h + s * 0.55f),
                            p);
                }
                break;
            }
            case DYN_BURST: {
                for (int i = 0; i < 3; i++) {
                    float fx = 0.22f + i * 0.28f;
                    float fy = 0.16f + (i % 2) * 0.1f;
                    double ph = t / 2400.0 + i * 2.1;
                    int a = (int) (26 + 20
                            * (0.5 + 0.5 * Math.sin(ph)));
                    p.setColor(withAlpha(
                            i == 1 ? skin.accent
                                    : skin.accent2, a));
                    cv.drawCircle(b.left + fx * w,
                            b.top + fy * h,
                            (26 + i * 7) * density, p);
                }
                break;
            }
            case DYN_GLOW: {
                // v1073 萤火（大暑）：慢漂光点，alpha
                // 正弦呼吸——慢、淡、不闪烁（总纲②）。
                int gc = skin.accent2 != 0 ? skin.accent2
                        : 0xFFD8F76A;
                for (int i = 0; i < 12; i++) {
                    float seed = (i * 0.61803f) % 1f;
                    float xx = ((i * 0.75488f) % 1f)
                            + (float) Math.sin(
                                    t / 3100f + i * 1.9f)
                                    * 0.03f;
                    float yy = (seed + 0.55f
                            + (float) Math.sin(
                                    t / 4700f + i * 2.7f)
                                    * 0.05f) % 1f;
                    double ph = t / 1900.0 + i * 1.37;
                    int a = (int) (34 + 30 * (0.5 + 0.5
                            * Math.sin(ph)));
                    float r = (1.6f + (i % 3) * 0.7f)
                            * density;
                    p.setColor(withAlpha(gc, a / 3));
                    cv.drawCircle(b.left + xx * w,
                            b.top + yy * h, r * 2.6f, p);
                    p.setColor(withAlpha(gc, a));
                    cv.drawCircle(b.left + xx * w,
                            b.top + yy * h, r, p);
                }
                break;
            }
            default:
                break;
        }
        p.setStyle(Paint.Style.FILL);
    }

    // ================= 整幅雪夜景（v1067） =================

    /** 整幅一幅画（wei 定版「大雪背景·整张设计」）：
     * 一幅构图完整的雪夜景在一处画完——天空渐变 /
     * 月与月晕 / 远山雪脊 / 近岭 / 雪原 / 立于雪地
     * 的松 / 动态落雪，层层咬合，不再是「渐变 + 定
     * 籽雪点 + 角压纹」的拼贴。构图分工（wei 定
     * 版）：整幅画只作背景/卡面；小元素只落在边框
     * 与呼吸灯上——边框语言由 drawSnowRim 承接
     * （雪冠/冰挂/角枝都在边框带里），画面内部不
     * 撒零散小徽。文字区（中段）保持平滑深底、细
     * 节集中在上（天/山）下（雪原）两头，守总纲
     * ②不影响看字。动态：落雪按时间相位飘移（慢、
     * 淡），调用方负责节律 invalidate；snowAmp 缩
     * 放雪量与浓度（面板 1 / 卡面 0.8 / 药丸另走
     * PillSceneBg 微幅）。白模式整套提亮变体。 */
    static void drawSnowScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, boolean white,
            float density, Paint p, long tMs,
            float snowAmp) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int top = white ? mix(skin.sceneTop,
                Color.WHITE, 0.80f) : skin.sceneTop;
        int bot = white ? mix(skin.sceneBottom,
                Color.WHITE, 0.62f) : skin.sceneBottom;
        int save = cv.save();
        Path clip = new Path();
        clip.addRoundRect(new RectF(b), radiusPx,
                radiusPx, Path.Direction.CW);
        cv.clipPath(clip);
        // 1) 天空：三段渐变（顶深 → 中景色 → 近地
        // 亮一档，留出地平线气口）。
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(b.left, b.top,
                b.left, b.bottom,
                new int[]{top, mix(top, bot, 0.55f),
                        mix(bot, Color.WHITE,
                                white ? 0.10f : 0.16f)},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawRect(b, p);
        p.setShader(null);
        // 2) 月与月晕（右上）：两层晕 + 月盘 + 淡
        // 影斑。
        float mx = b.left + w * 0.76f;
        float my = b.top + h * 0.19f;
        float mr = Math.max(5f * density,
                Math.min(w, h) * 0.070f);
        p.setColor(withAlpha(0xFFE9F1F8,
                white ? 22 : 30));
        cv.drawCircle(mx, my, mr * 2.3f, p);
        p.setColor(withAlpha(0xFFE9F1F8,
                white ? 52 : 46));
        cv.drawCircle(mx, my, mr * 1.55f, p);
        p.setColor(withAlpha(white ? 0xFFDCE7F0
                : 0xFFF2F7FB, 225));
        cv.drawCircle(mx, my, mr, p);
        p.setColor(withAlpha(mix(bot, Color.WHITE,
                0.30f), 64));
        cv.drawCircle(mx - mr * 0.34f, my - mr * 0.16f,
                mr * 0.20f, p);
        cv.drawCircle(mx + mr * 0.22f, my + mr * 0.30f,
                mr * 0.13f, p);
        // 3) 远山雪脊（雾蓝、淡，带雪线）。
        Path far = ridgePath(b, 0.50f, 0.050f, 1.7f);
        p.setColor(withAlpha(mix(bot, Color.WHITE,
                0.30f), white ? 96 : 108));
        cv.drawPath(far, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.1f * density);
        p.setColor(withAlpha(Color.WHITE,
                white ? 60 : 52));
        cv.drawPath(far, p);
        p.setStyle(Paint.Style.FILL);
        // 4) 近岭（深一档、起伏大）。
        Path near = ridgePath(b, 0.65f, 0.065f, 4.3f);
        p.setColor(withAlpha(white
                ? mix(top, bot, 0.42f)
                : mix(top, 0xFF0A121E, 0.22f),
                white ? 118 : 168));
        cv.drawPath(near, p);
        // 5) 雪原：底带缓丘 + 向下渐亮，原上两三
        // 处软影（丘的背光面）。
        float gy = b.top + h * 0.80f;
        Path ground = new Path();
        ground.moveTo(b.left, b.bottom);
        ground.lineTo(b.left, gy + h * 0.02f);
        ground.quadTo(b.left + w * 0.28f,
                gy - h * 0.035f, b.left + w * 0.52f,
                gy + h * 0.012f);
        ground.quadTo(b.left + w * 0.78f,
                gy + h * 0.05f, b.right,
                gy - h * 0.01f);
        ground.lineTo(b.right, b.bottom);
        ground.close();
        p.setShader(new LinearGradient(b.left, gy,
                b.left, b.bottom,
                mix(bot, Color.WHITE,
                        white ? 0.20f : 0.52f),
                mix(bot, Color.WHITE,
                        white ? 0.06f : 0.34f),
                Shader.TileMode.CLAMP));
        cv.drawPath(ground, p);
        p.setShader(null);
        p.setColor(withAlpha(mix(bot, Color.WHITE,
                0.10f), white ? 40 : 46));
        cv.drawOval(new RectF(b.left + w * 0.56f,
                gy + h * 0.055f, b.left + w * 0.94f,
                gy + h * 0.115f), p);
        // 6) 松（构图前景，立于雪原）：左一株大、
        // 右一株小，雪压枝——先以雪色同形垫一层
        // （上偏 1.6dp），再压松色本体。
        int pineC = white ? mix(0xFF1E4634,
                skin.noteEdge, 0.45f)
                : mix(0xFF1E4634, bot, 0.30f);
        int pineSnow = white ? withAlpha(
                mix(skin.noteEdge, Color.WHITE, 0.35f),
                150) : withAlpha(0xFFE6EEF5, 132);
        float treeH = Math.min(w * 0.34f, h * 0.46f);
        float t1x = b.left + w * 0.155f;
        float t1Base = gy + h * 0.055f;
        drawElement(cv, t1x, t1Base - treeH / 2f
                        - 1.6f * density, treeH,
                EL_PINE, pineSnow, pineSnow, p);
        drawElement(cv, t1x, t1Base - treeH / 2f,
                treeH, EL_PINE, withAlpha(pineC, 235),
                withAlpha(pineC, 200), p);
        float tree2H = treeH * 0.58f;
        float t2x = b.left + w * 0.885f;
        float t2Base = gy + h * 0.035f;
        drawElement(cv, t2x, t2Base - tree2H / 2f
                        - 1.2f * density, tree2H,
                EL_PINE, pineSnow, pineSnow, p);
        drawElement(cv, t2x, t2Base - tree2H / 2f,
                tree2H, EL_PINE, withAlpha(pineC, 205),
                withAlpha(pineC, 175), p);
        // 7) 落雪（动态层）：相位由 tMs 驱动、定
        // 籽分布，慢落 + 微摆；浓度/数量由
        // snowAmp 缩放。
        if (snowAmp > 0f) {
            int n = (int) (w * h / 24000f
                    * snowAmp * 1.7f);
            if (n < 5) {
                n = 5;
            }
            if (n > 30) {
                n = 30;
            }
            for (int i = 0; i < n; i++) {
                float seed = (i * 0.61803f) % 1f;
                float speed = 0.008f
                        + (i % 5) * 0.0022f;
                float yy = (seed + tMs * speed
                        / 1000f) % 1f;
                float xx = ((i * 0.75488f) % 1f)
                        + (float) Math.sin(
                                tMs / 2600f + i)
                                * 0.012f;
                float r = (1.1f + (i % 3) * 0.7f)
                        * density;
                int a = (int) ((white ? 130 : 118)
                        * snowAmp);
                p.setColor(Color.argb(Math.min(160, a),
                        255, 255, 255));
                if (white) {
                    p.setColor(withAlpha(
                            skin.noteEdge, Math.min(150,
                                    (int) (140
                                            * snowAmp))));
                }
                cv.drawCircle(b.left + xx * w,
                        b.top + yy * h, r, p);
            }
        }
        cv.restoreToCount(save);
        p.setStyle(Paint.Style.FILL);
    }

    // ================= v1130 史诗皮重设共用件
    // （八大传统节日史诗皮重新设计预览定版：构图/
    // 动态/覆盖/边框/药丸/便签/字色逐项对表落地）
    // =================

    /** v1130: 史诗皮判定（八大传统节日）。
     * v1147: 五大现代节日升格并入（十三节全史
     * 诗，预览合同定版）。 */
    static boolean isEpicSkin(Skin s) {
        if (s == null || !s.festival) {
            return false;
        }
        switch (s.id) {
            case "spring":
            case "laba":
            case "yuanxiao":
            case "qingming":
            case "duanwu":
            case "qixi":
            case "zhongqiu":
            case "chongyang":
            case "newyear":
            case "labour":
            case "children":
            case "national":
            case "christmas":
                return true;
            default:
                return false;
        }
    }

    /** 花瓣形（桂瓣/菊瓣/嫩芽共用）：以 (cx, cy)
     * 为心、len 长、wid 宽、rotDeg 旋转的尖瓣。 */
    private static void drawPetalShape(Canvas cv,
            float cx, float cy, float len, float wid,
            float rotDeg, int color, int alpha,
            Paint p) {
        if (len <= 0 || alpha <= 0) {
            return;
        }
        int save = cv.save();
        cv.translate(cx, cy);
        cv.rotate(rotDeg);
        Path petal = new Path();
        petal.moveTo(0, -len / 2f);
        petal.quadTo(wid / 2f, 0, 0, len / 2f);
        petal.quadTo(-wid / 2f, 0, 0, -len / 2f);
        petal.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(color, alpha));
        cv.drawPath(petal, p);
        cv.restoreToCount(save);
    }

    /** 四角星芒（七夕星/边框角星共用）：(cx, cy)
     * 心、r 外径的四角星。 */
    private static void drawStar4(Canvas cv,
            float cx, float cy, float r, int color,
            int alpha, Paint p) {
        if (r <= 0 || alpha <= 0) {
            return;
        }
        float k = r * 0.16f;
        Path star = new Path();
        star.moveTo(cx, cy - r);
        star.quadTo(cx + k, cy - k, cx + r, cy);
        star.quadTo(cx + k, cy + k, cx, cy + r);
        star.quadTo(cx - k, cy + k, cx - r, cy);
        star.quadTo(cx - k, cy - k, cx, cy - r);
        star.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(color, alpha));
        cv.drawPath(star, p);
    }

    /** 河灯一盏（春节灯河）：自由漂浮的小灯笼——
     * 暖光晕 + 径向渐变灯身（芯亮边深）+ 金盖 +
     * 竖棱。s=灯身半高，flick=明灭系数（0.7~1）。 */
    private static void drawRiverLantern(Canvas cv,
            float cx, float cy, float s, Paint p,
            float flick) {
        if (s <= 0) {
            return;
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(0xFFFF9A3C,
                Math.round(52 * flick)));
        cv.drawCircle(cx, cy, s * 1.65f, p);
        p.setShader(new android.graphics.RadialGradient(cx,
                cy - s * 0.10f, s * 1.05f,
                new int[]{0xFFFFE9B0, 0xFFFF9A3C,
                        0xFFD94F1E},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawOval(new RectF(cx - s * 0.80f,
                cy - s, cx + s * 0.80f, cy + s), p);
        p.setShader(null);
        p.setColor(0xFF8A5A1E);
        cv.drawRect(cx - s * 0.30f, cy - s * 1.14f,
                cx + s * 0.30f, cy - s * 0.95f, p);
        cv.drawRect(cx - s * 0.24f, cy + s * 0.95f,
                cx + s * 0.24f, cy + s * 1.10f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, s * 0.05f));
        p.setColor(withAlpha(0xFF8C320A, 130));
        cv.drawOval(new RectF(cx - s * 0.38f,
                cy - s, cx + s * 0.38f, cy + s), p);
        cv.drawOval(new RectF(cx - s * 0.66f,
                cy - s, cx + s * 0.66f, cy + s), p);
        p.setStyle(Paint.Style.FILL);
    }

    /** 灶火一舌（腊八）：(cx, baseY) 落点、h 高
     * 的泪滴火苗，tipSway=焰尖横摆（px）。 */
    private static void drawFlameTongue(Canvas cv,
            float cx, float baseY, float h,
            float tipSway, Paint p) {
        if (h <= 0) {
            return;
        }
        Path flame = new Path();
        flame.moveTo(cx + tipSway, baseY - h);
        flame.cubicTo(cx + h * 0.44f,
                baseY - h * 0.46f, cx + h * 0.30f,
                baseY - h * 0.06f, cx, baseY);
        flame.cubicTo(cx - h * 0.30f,
                baseY - h * 0.06f, cx - h * 0.44f,
                baseY - h * 0.46f, cx + tipSway,
                baseY - h);
        flame.close();
        p.setStyle(Paint.Style.FILL);
        p.setShader(new android.graphics.RadialGradient(cx,
                baseY - h * 0.22f, h * 0.78f,
                new int[]{0xFFFFE9B0, 0xFFF0762A,
                        0xFFB83A10},
                new float[]{0f, 0.45f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawPath(flame, p);
        p.setShader(null);
    }

    /** 菊花一朵（重阳）：(cx, cy) 心、r 半径——
     * 16 瓣放射（金/橙交替）+ 双层花心。rotDeg=
     * 整朵旋转（轻晃用）。 */
    private static void drawMumHead(Canvas cv,
            float cx, float cy, float r, Paint p,
            float rotDeg) {
        if (r <= 0) {
            return;
        }
        for (int k = 0; k < 16; k++) {
            double ang = Math.toRadians(rotDeg
                    + k * 22.5f);
            float px = cx + (float) Math.cos(ang)
                    * r * 0.52f;
            float py = cy + (float) Math.sin(ang)
                    * r * 0.52f;
            drawPetalShape(cv, px, py, r * 0.95f,
                    r * 0.34f,
                    (float) Math.toDegrees(ang) + 90f,
                    (k % 2 == 0) ? 0xFFF5B942
                            : 0xFFD98A2B,
                    255, p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFF7D98A);
        cv.drawCircle(cx, cy, r * 0.34f, p);
        p.setColor(0xFF8A4A16);
        cv.drawCircle(cx, cy, r * 0.19f, p);
    }

    /** 斜雨一层（清明景/覆盖共用）：旋转坐标系里
     * 画竖直短线段阵列——线段沿落向滑动、列间错
     * 行，spacingDp=列距、periodMs=滑完一行距的
     * 周期、leanDeg=斜度（负=向左倾）。 */
    private static void drawQingRain(Canvas cv,
            Rect b, Paint p, float density,
            long tMs, float spacingDp,
            float periodMs, int alpha,
            float leanDeg, float widthDp) {
        float w = b.width();
        float h = b.height();
        float diag = (float) Math.sqrt(w * w
                + h * h);
        float gapX = spacingDp * density;
        float gapY = 46f * density;
        float len = 14f * density;
        float shift = ((tMs % (long) periodMs)
                / periodMs) * gapY;
        int save = cv.save();
        cv.translate(b.left + w / 2f,
                b.top + h / 2f);
        cv.rotate(leanDeg);
        cv.translate(-diag / 2f, -diag / 2f);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(widthDp * density);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(withAlpha(0xFF46684E, alpha));
        int col = 0;
        for (float gx = 0; gx <= diag + gapX;
                gx += gapX, col++) {
            float stag = (col % 2 == 0) ? 0
                    : gapY / 2f;
            for (float gy = -gapY + shift + stag;
                    gy <= diag + gapY; gy += gapY) {
                cv.drawLine(gx, gy, gx, gy + len, p);
            }
        }
        cv.restoreToCount(save);
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
    }

    /** 腊八史诗皮「灶火粥香」（v1130 重设，预览
     * 定版）：暖褐夜厨房底，底部大灶坐镇（灶身
     * 剪影 + 锅面 + 灶门拱），热气三柱自锅面盘
     * 旋上升扩散、灶火三舌在锅底跳动、粥泡偶在
     * 锅面破开。全场唯一自下而上的构图。 */
    static void drawLabaScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs) {
        drawLabaSceneSeg(cv, b, radiusPx, skin,
                density, p, tMs, SEG_FULL);
    }

    /** 腊八分段（v1133）：A=步1 暖褐底；D1=步2
     * 热气三柱；B=步3 灶剪影；D2=步4 灶火 + 步
     * 5 粥泡。步序与整幅一致（热气在灶身之后
     * 画、被灶剪影压住下段，分段不得调序）。 */
    static void drawLabaSceneSeg(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs, int seg) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int save = refClip(cv, b, radiusPx);
        // 1) 暖褐底（顶深 → 底暖）。[SEG_A]
        if (seg == SEG_FULL || seg == SEG_A) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(b.left,
                b.top, b.left, b.bottom,
                skin.sceneTop, skin.sceneBottom,
                Shader.TileMode.CLAMP));
        cv.drawRect(b, p);
        p.setShader(null);
        }
        // 2) 热气三柱：自锅面（底上 0.23h）盘旋
        // 上升——相位错开、升程扩散、淡入淡出。
        // [SEG_D1]
        if (seg == SEG_FULL || seg == SEG_D1) {
        p.setStyle(Paint.Style.FILL);
        float potY = b.bottom - h * 0.135f;
        float[] colX = {0.316f, 0.434f, 0.533f};
        float[] colDx = {-24f, 14f, 20f};
        long[] colOff = {0L, 2200L, 4400L};
        for (int i = 0; i < 3; i++) {
            float ph = ((tMs + colOff[i]) % 6500L)
                    / 6500f;
            float fade = ph < 0.28f ? ph / 0.28f
                    : 1f - (ph - 0.28f) / 0.72f;
            if (fade <= 0.02f) {
                continue;
            }
            float sc = 0.72f + 0.73f * ph;
            float cx = b.left + w * colX[i]
                    + (float) Math.sin(ph * 5.2f
                            + i * 2.1f) * 6f * density
                    + colDx[i] * density * ph;
            float cy = potY - ph * h * 0.40f;
            float rx = 36f * density * sc;
            float ry = 85f * density * sc;
            int saveS = cv.save();
            cv.translate(cx, cy);
            cv.scale(1f, ry / rx);
            p.setShader(new android.graphics.RadialGradient(0, 0,
                    rx, new int[]{withAlpha(
                            0xFFFFEED2,
                            Math.round(128 * fade)),
                            withAlpha(0xFFFFEED2, 0)},
                    new float[]{0f, 1f},
                    Shader.TileMode.CLAMP));
            cv.drawCircle(0, 0, rx, p);
            p.setShader(null);
            cv.restoreToCount(saveS);
        }
        }
        // 3) 大灶剪影：灶身 + 灶沿 + 锅 + 灶门。
        // [SEG_B]
        if (seg == SEG_FULL || seg == SEG_B) {
        float bodyTop = b.bottom - h * 0.105f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF170B04);
        cv.drawRect(b.left + w * 0.17f, bodyTop,
                b.left + w * 0.83f, b.bottom, p);
        Path rim = new Path();
        rim.moveTo(b.left + w * 0.13f, bodyTop);
        rim.lineTo(b.left + w * 0.87f, bodyTop);
        rim.lineTo(b.left + w * 0.83f,
                bodyTop - h * 0.027f);
        rim.lineTo(b.left + w * 0.17f,
                bodyTop - h * 0.027f);
        rim.close();
        p.setColor(0xFF241105);
        cv.drawPath(rim, p);
        p.setColor(0xFF0F0602);
        cv.drawOval(new RectF(b.left + w * 0.217f,
                bodyTop - h * 0.064f,
                b.left + w * 0.783f,
                bodyTop + h * 0.002f), p);
        p.setColor(0xFF8A5A2E);
        cv.drawOval(new RectF(b.left + w * 0.243f,
                bodyTop - h * 0.062f,
                b.left + w * 0.757f,
                bodyTop - h * 0.004f), p);
        p.setColor(0xFFA8743C);
        cv.drawOval(new RectF(b.left + w * 0.375f,
                bodyTop - h * 0.052f,
                b.left + w * 0.48f,
                bodyTop - h * 0.034f), p);
        p.setColor(0xFF9C6A34);
        cv.drawOval(new RectF(b.left + w * 0.53f,
                bodyTop - h * 0.045f,
                b.left + w * 0.665f,
                bodyTop - h * 0.026f), p);
        Path door = new Path();
        door.moveTo(b.left + w * 0.355f, b.bottom);
        door.lineTo(b.left + w * 0.355f,
                b.bottom - h * 0.036f);
        door.quadTo(b.left + w * 0.5f,
                b.bottom - h * 0.128f,
                b.left + w * 0.645f,
                b.bottom - h * 0.036f);
        door.lineTo(b.left + w * 0.645f, b.bottom);
        door.close();
        p.setColor(0xFF2E1505);
        cv.drawPath(door, p);
        }
        // 4) 灶火三舌：锅底跳动（缩放呼吸 + 摆）。
        // [SEG_D2，与步 5 同段]
        if (seg == SEG_FULL || seg == SEG_D2) {
        float flameBase = b.bottom - h * 0.101f;
        float[] fx = {0.414f, 0.480f, 0.546f};
        float[] fh = {0.062f, 0.078f, 0.062f};
        for (int i = 0; i < 3; i++) {
            float sy = 0.98f + 0.20f
                    * (float) Math.sin(tMs / 286.0
                            + i * 2.0f);
            float sway = (float) Math.sin(
                    tMs / 340.0 + i * 1.7f)
                    * 2.4f * density;
            drawFlameTongue(cv, b.left + w * fx[i],
                    flameBase, h * fh[i] * sy, sway,
                    p);
        }
        // 5) 粥泡：锅面两泡，周期性鼓起破开。
        float[][] bub = {{0.39f, 0.155f, 6.5f, 0L},
                {0.57f, 0.163f, 5f, 1800L}};
        p.setStyle(Paint.Style.STROKE);
        for (float[] bb : bub) {
            float ph = ((tMs + (long) bb[3])
                    % 3600L) / 3600f;
            if (ph <= 0.55f) {
                continue;
            }
            float q = (ph - 0.55f) / 0.45f;
            float fade = q < 0.38f ? q / 0.38f
                    : 1f - (q - 0.38f) / 0.62f;
            if (fade <= 0.02f) {
                continue;
            }
            p.setStrokeWidth(1.5f * density);
            p.setColor(withAlpha(0xFFFFE9C4,
                    Math.round(200 * fade)));
            cv.drawCircle(b.left + w * bb[0],
                    b.bottom - h * bb[1],
                    bb[2] * density
                            * (0.4f + 0.85f * q), p);
        }
        }
        p.setStyle(Paint.Style.FILL);
        cv.restoreToCount(save);
    }


    /** 一碗腊八粥（drawLabaScene 前景）：sizeW=
     * 碗口宽，(cx, baseY)=碗底中心落点。精画版
     * （detailed）：红棕漆碗体（竖向渐变）+ 粥面
     * （暖粥色 + 红枣/桂圆/莲子/花生/枸杞料点，
     * 定籽落在粥面椭圆内）+ 三缕热气（随 tMs 轻
     * 摆、明暗呼吸）；剪影版只留深暖碗形 + 淡粥
     * 面 + 一缕气。碗高 ≈ 0.42×碗宽。 */
    private static void drawLabaBowl(Canvas cv,
            float cx, float baseY, float sizeW,
            float density, Paint p, long tMs,
            boolean detailed) {
        if (sizeW <= 0) {
            return;
        }
        float bowlH = sizeW * 0.42f;
        float rimY = baseY - bowlH;
        float rimRx = sizeW / 2f;
        float rimRy = sizeW * 0.115f;
        // 落影。
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(0xFF140802, 70));
        cv.drawOval(new RectF(cx - rimRx * 0.92f,
                baseY - sizeW * 0.018f,
                cx + rimRx * 0.92f,
                baseY + sizeW * 0.045f), p);
        // 碗体：口沿 → 两侧内收 → 碗底的闭合形。
        Path body = new Path();
        body.moveTo(cx - rimRx, rimY);
        body.cubicTo(cx - rimRx * 0.98f,
                rimY + bowlH * 0.52f,
                cx - rimRx * 0.52f,
                baseY - sizeW * 0.055f,
                cx - rimRx * 0.30f,
                baseY - sizeW * 0.028f);
        body.lineTo(cx + rimRx * 0.30f,
                baseY - sizeW * 0.028f);
        body.cubicTo(cx + rimRx * 0.52f,
                baseY - sizeW * 0.055f,
                cx + rimRx * 0.98f,
                rimY + bowlH * 0.52f,
                cx + rimRx, rimY);
        body.close();
        if (detailed) {
            p.setShader(new LinearGradient(cx,
                    rimY, cx, baseY,
                    new int[]{0xFF9A4526, 0xFF6E2A16,
                            0xFF43190D},
                    new float[]{0f, 0.45f, 1f},
                    Shader.TileMode.CLAMP));
        } else {
            p.setColor(withAlpha(0xFF241105, 225));
        }
        cv.drawPath(body, p);
        p.setShader(null);
        // 碗足：一道小梯形（精画版）。
        if (detailed) {
            Path foot = new Path();
            foot.moveTo(cx - rimRx * 0.30f,
                    baseY - sizeW * 0.030f);
            foot.lineTo(cx + rimRx * 0.30f,
                    baseY - sizeW * 0.030f);
            foot.lineTo(cx + rimRx * 0.24f, baseY);
            foot.lineTo(cx - rimRx * 0.24f, baseY);
            foot.close();
            p.setColor(0xFF331708);
            cv.drawPath(foot, p);
            // 碗身高光：左侧一道软弧光。
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(sizeW * 0.020f);
            p.setColor(withAlpha(0xFFE8B96F, 46));
            Path hl = new Path();
            hl.moveTo(cx - rimRx * 0.80f,
                    rimY + bowlH * 0.30f);
            hl.quadTo(cx - rimRx * 0.72f,
                    rimY + bowlH * 0.62f,
                    cx - rimRx * 0.44f,
                    baseY - sizeW * 0.10f);
            cv.drawPath(hl, p);
            p.setStyle(Paint.Style.FILL);
        }
        // 粥面：口沿内椭圆。
        RectF surf = new RectF(cx - rimRx * 0.94f,
                rimY - rimRy * 0.92f,
                cx + rimRx * 0.94f,
                rimY + rimRy * 0.92f);
        if (detailed) {
            p.setShader(new LinearGradient(cx,
                    surf.top, cx, surf.bottom,
                    0xFFDFA75E, 0xFFB06E33,
                    Shader.TileMode.CLAMP));
            cv.drawOval(surf, p);
            p.setShader(null);
        } else {
            p.setColor(withAlpha(0xFFD9A05B, 110));
            cv.drawOval(surf, p);
        }
        // 口沿环：压住碗体与粥面的接缝（精画版）。
        if (detailed) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(sizeW * 0.016f);
            p.setColor(withAlpha(0xFFC98542, 200));
            cv.drawOval(new RectF(cx - rimRx,
                    rimY - rimRy, cx + rimRx,
                    rimY + rimRy), p);
            p.setStyle(Paint.Style.FILL);
            // 粥面料点（定籽落在椭圆内）：红枣 3
            // （深红长卵 + 高光点）/ 桂圆 2（深棕
            // 圆 + 芯点）/ 莲子 3（奶白卵）/ 花生
            // 2（陶土卵）/ 枸杞 5（小红点）。
            float srx = rimRx * 0.80f;
            float sry = rimRy * 0.62f;
            int[] ingC = {0xFFA8231A, 0xFFA8231A,
                    0xFFA8231A, 0xFF4A2A12,
                    0xFF4A2A12, 0xFFF0DCAE,
                    0xFFF0DCAE, 0xFFF0DCAE,
                    0xFFD9A05B, 0xFFD9A05B};
            for (int i = 0; i < ingC.length; i++) {
                float fx = ((i * 0.61803f) % 1f)
                        * 2f - 1f;
                float fy = ((i * 0.75488f + 0.31f)
                        % 1f) * 2f - 1f;
                if (fx * fx + fy * fy > 0.92f) {
                    fx *= 0.7f;
                    fy *= 0.7f;
                }
                float ix = cx + fx * srx;
                float iy = rimY + fy * sry;
                float ir = sizeW * (i < 5
                        ? 0.034f : 0.027f);
                p.setColor(ingC[i]);
                cv.drawOval(new RectF(ix - ir,
                        iy - ir * 0.72f, ix + ir,
                        iy + ir * 0.72f), p);
                if (i < 3) {
                    p.setColor(withAlpha(
                            0xFFE86A4E, 150));
                    cv.drawCircle(ix - ir * 0.3f,
                            iy - ir * 0.25f,
                            ir * 0.30f, p);
                } else if (i < 5) {
                    p.setColor(withAlpha(
                            0xFF8A5A28, 170));
                    cv.drawCircle(ix, iy,
                            ir * 0.34f, p);
                }
            }
            p.setColor(0xFFD8402E);
            for (int i = 0; i < 5; i++) {
                float fx = ((i * 0.38197f + 0.17f)
                        % 1f) * 2f - 1f;
                float fy = ((i * 0.61803f + 0.53f)
                        % 1f) * 2f - 1f;
                if (fx * fx + fy * fy > 0.92f) {
                    fx *= 0.7f;
                    fy *= 0.7f;
                }
                cv.drawCircle(cx + fx * srx,
                        rimY + fy * sry,
                        sizeW * 0.011f, p);
            }
        }
        // 热气：精画三缕 / 剪影一缕——自粥面升起
        // 的波线，摆幅与明暗随 tMs 相位（慢）。
        int wisps = detailed ? 3 : 1;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < wisps; i++) {
            float wx = cx + (i - (wisps - 1) / 2f)
                    * rimRx * 0.42f;
            float sway = (float) Math.sin(
                    tMs / 1500.0 + i * 1.9)
                    * sizeW * 0.030f;
            double ph = tMs / 1900.0 + i * 1.37;
            int a = detailed
                    ? (int) (52 + 34 * (0.5 + 0.5
                            * Math.sin(ph)))
                    : 40;
            p.setStrokeWidth(sizeW * 0.020f);
            p.setColor(withAlpha(0xFFF6E3C2, a));
            float topY = rimY - sizeW * 0.34f;
            Path steam = new Path();
            steam.moveTo(wx, rimY - rimRy * 0.4f);
            steam.cubicTo(wx + sway,
                    rimY - sizeW * 0.13f,
                    wx - sway,
                    rimY - sizeW * 0.24f,
                    wx + sway * 0.6f, topY);
            cv.drawPath(steam, p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
    }

    // ================= 精修整幅景（v1078 全量） =================
    // wei 令「都精加工一遍」：剩下 36 套按腊八样板
    // （drawLabaScene）的工艺过一遍——每套有层次构
    // 图（自家色天空渐变 / 天象主体 / 远景轮廓 / 近
    // 景剪影 / 地面带 / 该节标志前景精画：形状 + 渐
    // 变 + 高光画出实物感），不是通用景换色。12 节
    // 日逐套独立构图；24 节气在季节模板（drawTerm-
    // Scene）内逐个把标志元素精画到位。立冬/小雪复
    // 用 drawSnowScene（各自景色定值）。大雪、腊八
    // 不走本分派（PanelBg 前置专属路）。

    /** 精修景分派：命中专属/模板画法，未命中回落
     * 通用景（保险）。 */
    // v1133: 史诗皮分段绘制（性能层，设计零改）
    // ——真机日志实证端午/七夕景单帧渲染峰值
    // 36–37ms 逼近 50ms tick 预算、叠加贴出/覆
    // 盖/行重绘后掉帧成闪（ticks 120 draws 102
    // 之比）。八款景按原绘制次序切四段：SEG_A
    // 静态前段（渐变底等）→ SEG_D1 动态段 →
    // SEG_B 静态后段 → SEG_D2 动态尾段；Panel-
    // Bg 位图面把 A/B 两段渲进基底位图（尺寸变
    // 才重建），每帧只贴基底 + 活画 D1/D2 + 边
    // 框。分段边界逐款按步序划（见各画家内注），
    // 段内步序/构图/色值/节律与整幅画法逐值一
    // 致，FULL 为四段顺序合成、与旧整幅等价。
    static final int SEG_FULL = 0;
    static final int SEG_A = 1;
    static final int SEG_D1 = 2;
    static final int SEG_B = 3;
    static final int SEG_D2 = 4;

    /** 该款是否有静态后段（SEG_B）。 */
    static boolean epicHasBaseB(Skin s) {
        if (s == null) {
            return false;
        }
        switch (s.id) {
            case "spring":
            case "laba":
            case "yuanxiao":
            case "qixi":
            case "zhongqiu":
            case "chongyang":
            // v1147: 劳动 B=麦田带（下三分之一
            // 静态麦浪）、圣诞 B=近松层+木屋
            // （下半静态剪影）。
            case "labour":
            case "christmas":
                return true;
            default:
                return false;
        }
    }

    /** SEG_B 基底位图的裁剪区（局部坐标，内
     * 容包围盒+边距）；回 null = 全幅。腊八 B=
     * 灶剪影（底部带）、元宵 B=底部剪影、中秋
     * B=月盘+光晕（右上块）。 */
    static Rect epicBaseBCrop(Skin s, int w,
            int h) {
        if (s == null) {
            return null;
        }
        switch (s.id) {
            case "laba":
                // 灶体顶沿在 bottom-0.169h，留边
                // 距自 0.80h 起裁。
                return new Rect(0, (int) (h * 0.80f),
                        w, h);
            case "labour":
                // 麦田带顶沿在 0.66h（远田基底
                // 在 SEG_A 已全幅打底，B 只含静
                // 态麦浪本体），自 0.58h 起裁留
                // 穗尖余量。
                return new Rect(0, (int) (h * 0.58f),
                        w, h);
            case "christmas":
                // 近松层顶沿约 0.52h、木屋在右
                // 下，自 0.45h 起裁（含松尖与烟
                // 囱基座；烟/窗光走动态段不在
                // B 内）。
                return new Rect(0, (int) (h * 0.45f),
                        w, h);
            case "yuanxiao":
                // 剪影顶沿在 bottom-0.113h、人影
                // 头顶略高，自 0.84h 起裁。
                return new Rect(0, (int) (h * 0.84f),
                        w, h);
            case "zhongqiu": {
                // 月心 (0.885w, 0.08h)、光晕半径
                // 1.55×月径（月径=0.3125w），四边
                // 各留 0.03w/h 边距后钳进画幅。
                float mr = w * 0.3125f;
                float gr = mr * 1.55f;
                int l = Math.max(0, (int) (w * 0.885f
                        - gr - w * 0.03f));
                int t = Math.max(0, (int) (h * 0.08f
                        - gr - h * 0.03f));
                int r = Math.min(w, (int) (w * 0.885f
                        + gr + w * 0.03f));
                int bt = Math.min(h, (int) (h * 0.08f
                        + gr + h * 0.03f));
                return new Rect(l, t, r, bt);
            }
            default:
                return null;
        }
    }

    /** 史诗皮分段分派（PanelBg 位图面专用）：
     * 腊八走专属画家分段、其余七款走精修分段；
     * 非史诗 id 只认 SEG_FULL。 */
    static void drawEpicSegment(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs, int seg) {
        if (skin == null) {
            return;
        }
        if (isLaba(skin)) {
            drawLabaSceneSeg(cv, b, radiusPx, skin,
                    density, p, tMs, seg);
            // v1158 甲批：腊八四级特效层（A/B/
            // C/E）挂 D2 尾（FULL 同）。
            if (seg == SEG_FULL || seg == SEG_D2) {
                drawFest4SceneFx(cv, b, radiusPx,
                        skin, density, p, tMs);
            }
            return;
        }
        drawRefinedSceneSeg(cv, b, radiusPx, skin,
                density, p, tMs, seg);
        // v1158 甲批：其余六节四级特效层同挂
        // D2 尾（FULL 同）；分段路径下只在 D2
        // 段执行一次，基底段不带。
        if ((seg == SEG_FULL || seg == SEG_D2)
                && isFx4Fest(skin)) {
            drawFest4SceneFx(cv, b, radiusPx, skin,
                    density, p, tMs);
        }
    }

    static void drawRefinedScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs) {
        // v1158 乙批：节气 8 款升三级走专属动
        // 态景（代 drawTermScene 模板）。
        if (isTerm3(skin)) {
            drawTermEpicScene(cv, b, radiusPx, skin,
                    density, p, tMs);
            return;
        }
        drawRefinedSceneSeg(cv, b, radiusPx, skin,
                density, p, tMs, SEG_FULL);
        // v1158 甲批：FULL 整幅路（层路径/缩略
        // 图）的四级特效层尾挂（分段路在
        // drawEpicSegment 内挂、两路不叠）。
        if (isFx4Fest(skin) || isLaba(skin)) {
            drawFest4SceneFx(cv, b, radiusPx, skin,
                    density, p, tMs);
        }
    }

    /** 精修景分段分派：七款史诗画家带 seg，其
     * 余 id 仅 SEG_FULL 走原画家（分段调用只对
     * 史诗八款发生，此为保险）。 */
    static void drawRefinedSceneSeg(Canvas cv,
            Rect b, float radiusPx, Skin skin,
            float density, Paint p, long tMs,
            int seg) {
        switch (skin.id) {
            case "spring":
                drawSpringScene(cv, b, radiusPx, skin,
                        density, p, tMs, seg);
                return;
            case "yuanxiao":
                drawYuanxiaoScene(cv, b, radiusPx,
                        skin, density, p, tMs, seg);
                return;
            case "qingming":
                drawQingmingScene(cv, b, radiusPx,
                        skin, density, p, tMs, seg);
                return;
            case "duanwu":
                drawDuanwuScene(cv, b, radiusPx, skin,
                        density, p, tMs, seg);
                return;
            case "qixi":
                drawQixiScene(cv, b, radiusPx, skin,
                        density, p, tMs, seg);
                return;
            case "zhongqiu":
                drawZhongqiuScene(cv, b, radiusPx,
                        skin, density, p, tMs, seg);
                return;
            case "chongyang":
                drawChongyangScene(cv, b, radiusPx,
                        skin, density, p, tMs, seg);
                return;
            case "christmas":
                drawChristmasScene(cv, b, radiusPx,
                        skin, density, p, tMs, seg);
                return;
            case "newyear":
                drawNewyearScene(cv, b, radiusPx,
                        skin, density, p, tMs, seg);
                return;
            case "labour":
                drawLabourScene(cv, b, radiusPx, skin,
                        density, p, tMs, seg);
                return;
            case "children":
                drawChildrenScene(cv, b, radiusPx,
                        skin, density, p, tMs, seg);
                return;
            case "national":
                drawNationalScene(cv, b, radiusPx,
                        skin, density, p, tMs, seg);
                return;
            case "dongzhi":
                drawDongzhiScene(cv, b, radiusPx,
                        skin, density, p, tMs);
                return;
            case "lidong":
            case "xiaoxue":
                // 初雪/小雪：复用精修雪景本体（景
                // 色走各自定值），雪量略收。
                drawSnowScene(cv, b, radiusPx, skin,
                        false, density, p, tMs, 0.75f);
                drawSkinRimlessDyn(cv, b, skin,
                        density, p);
                return;
            default:
                if (!skin.festival) {
                    drawTermScene(cv, b, radiusPx,
                            skin, density, p, tMs);
                    return;
                }
                drawGenericScene(cv, b, radiusPx, skin,
                        density, p, tMs);
        }
    }

    /** 立冬/小雪走 drawSnowScene 时其内部已画落雪
     * （snowAmp 路），动态规格无需再叠 drawDynamic
     * ——本方法仅为分派表可读性留名（无操作）。 */
    private static void drawSkinRimlessDyn(Canvas cv,
            Rect b, Skin skin, float density, Paint p) {
        // no-op: drawSnowScene 自带动态落雪。
    }

    // ---------- 精修景共用小件 ----------

    /** 圆角裁剪入栈，返回 save 计数（调用方负责
     * restoreToCount）。 */
    private static int refClip(Canvas cv, Rect b,
            float radiusPx) {
        int save = cv.save();
        Path clip = new Path();
        clip.addRoundRect(new RectF(b), radiusPx,
                radiusPx, Path.Direction.CW);
        cv.clipPath(clip);
        return save;
    }

    /** 三段天空渐变（顶 → 中 → 地平线色）。 */
    private static void refSky(Canvas cv, Rect b,
            Paint p, int top, int mid, int horizon) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(b.left, b.top,
                b.left, b.bottom,
                new int[]{top, mid, horizon},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawRect(b, p);
        p.setShader(null);
    }

    /** 光晕盘：两层晕 + 亮芯（日/月/灯光共用）。 */
    private static void refGlowDisc(Canvas cv,
            float cx, float cy, float r, int color,
            Paint p, int coreAlpha) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(color, 26));
        cv.drawCircle(cx, cy, r * 2.3f, p);
        p.setColor(withAlpha(color, 48));
        cv.drawCircle(cx, cy, r * 1.55f, p);
        p.setColor(withAlpha(mix(color, Color.WHITE,
                0.35f), coreAlpha));
        cv.drawCircle(cx, cy, r, p);
    }

    /** 定籽星野（上 62% 区域，慢闪烁由 alpha 正弦
     * 调制，幅度小）。 */
    private static void refStars(Canvas cv, Rect b,
            Paint p, float density, int n, int maxA,
            long tMs, int salt) {
        float w = b.width();
        float h = b.height();
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < n; i++) {
            float fx = ((i * 0.75488f + salt * 0.13f)
                    % 1f);
            float fy = ((i * 0.61803f + salt * 0.07f)
                    % 1f) * 0.62f;
            double ph = tMs / 2600.0 + i * 1.71;
            int a = (int) (maxA * (0.55f + 0.45f
                    * (0.5 + 0.5 * Math.sin(ph))));
            float r = (0.8f + (i % 3) * 0.5f)
                    * density;
            p.setColor(Color.argb(a, 255, 255, 255));
            cv.drawCircle(b.left + fx * w,
                    b.top + fy * h, r, p);
        }
    }

    /** 地面带：缓丘轮廓 + 纵向渐变 + 可选软影
     * （雪景/腊八地面带的共用形，色由调用方给）。 */
    private static void refGround(Canvas cv, Rect b,
            Paint p, float gyFrac, int cTop, int cBot,
            float shadowCx) {
        float w = b.width();
        float h = b.height();
        float gy = b.top + h * gyFrac;
        Path ground = new Path();
        ground.moveTo(b.left, b.bottom);
        ground.lineTo(b.left, gy + h * 0.02f);
        ground.quadTo(b.left + w * 0.28f,
                gy - h * 0.035f, b.left + w * 0.52f,
                gy + h * 0.012f);
        ground.quadTo(b.left + w * 0.78f,
                gy + h * 0.05f, b.right,
                gy - h * 0.01f);
        ground.lineTo(b.right, b.bottom);
        ground.close();
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(b.left, gy,
                b.left, b.bottom, cTop, cBot,
                Shader.TileMode.CLAMP));
        cv.drawPath(ground, p);
        p.setShader(null);
        if (shadowCx > 0f) {
            p.setColor(withAlpha(0xFF0A0602, 46));
            cv.drawOval(new RectF(
                    b.left + w * (shadowCx - 0.19f),
                    gy + h * 0.055f,
                    b.left + w * (shadowCx + 0.19f),
                    gy + h * 0.115f), p);
        }
    }

    /** 远/近两道脊（色与浓度由调用方给，seed 错开
     * 峰谷）。 */
    private static void refRidges(Canvas cv, Rect b,
            Paint p, float density, float seed,
            int farC, int farA, int nearC, int nearA,
            boolean farLine) {
        Path far = ridgePath(b, 0.50f, 0.050f, seed);
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(farC, farA));
        cv.drawPath(far, p);
        if (farLine) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.1f * density);
            p.setColor(withAlpha(Color.WHITE, 46));
            cv.drawPath(far, p);
            p.setStyle(Paint.Style.FILL);
        }
        Path near = ridgePath(b, 0.65f, 0.065f,
                seed + 2.6f);
        p.setColor(withAlpha(nearC, nearA));
        cv.drawPath(near, p);
    }

    /** 动态粒子收尾（规格 dynamic 非 NONE 才画，
     * 与通用景同口径）。 */
    private static void refDyn(Canvas cv, Rect b,
            Skin skin, float density, Paint p) {
        if (skin.dynamic != DYN_NONE) {
            drawDynamic(cv, b, skin, density, p);
        }
    }

    // ---------- 标志前景精画件 ----------

    /** 精画灯笼：自 (cx, topY) 垂线悬挂——光晕 /
     * 挂线 / 金盖 / 渐变灯身（内亮外暗如点亮）+ 竖
     * 棱线 / 底盖 / 流苏。bodyC=灯身主色，trimC=金
     * 色件。随 tMs 轻摆。 */
    private static void drawLanternFine(Canvas cv,
            float cx, float topY, float w, Paint p,
            float density, int bodyC, int trimC,
            long tMs, float phase, float squish) {
        if (w <= 0) {
            return;
        }
        float sway = (float) Math.sin(
                tMs / 1800.0 + phase) * w * 0.022f;
        float bx = cx + sway;
        float cord = w * 0.14f;
        float bodyH = w * squish;
        float bodyTop = topY + cord;
        float bodyCy = bodyTop + bodyH / 2f;
        // 光晕（点亮感）。
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(trimC, 34));
        cv.drawCircle(bx, bodyCy, w * 0.88f, p);
        p.setColor(withAlpha(trimC, 52));
        cv.drawCircle(bx, bodyCy, w * 0.62f, p);
        // 挂线。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, w * 0.018f));
        p.setColor(withAlpha(mix(trimC, 0xFF20100A,
                0.3f), 210));
        cv.drawLine(cx, topY, bx, bodyTop, p);
        // 灯身：横向渐变（两缘暗、中央亮=内灯）。
        RectF body = new RectF(bx - w / 2f, bodyTop,
                bx + w / 2f, bodyTop + bodyH);
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(body.left, 0,
                body.right, 0,
                new int[]{mix(bodyC, 0xFF180402, 0.42f),
                        mix(bodyC, Color.WHITE, 0.30f),
                        mix(bodyC, 0xFF180402, 0.42f)},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawOval(body, p);
        p.setShader(null);
        // 竖棱：内缩椭圆描边三道 + 中线。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(0.8f, w * 0.012f));
        p.setColor(withAlpha(mix(bodyC, 0xFF180402,
                0.45f), 110));
        float[] fr = {0.30f, 0.58f, 0.82f};
        for (float f : fr) {
            float rx = w / 2f * f;
            cv.drawOval(new RectF(bx - rx, bodyTop,
                    bx + rx, bodyTop + bodyH), p);
        }
        cv.drawLine(bx, bodyTop, bx,
                bodyTop + bodyH, p);
        // 上下金盖（梯形）。
        p.setStyle(Paint.Style.FILL);
        p.setColor(mix(trimC, 0xFF7A4A10, 0.25f));
        Path cap = new Path();
        float capW = w * 0.36f;
        float capH = w * 0.085f;
        cap.moveTo(bx - capW / 2f, bodyTop + capH);
        cap.lineTo(bx - capW * 0.36f, bodyTop);
        cap.lineTo(bx + capW * 0.36f, bodyTop);
        cap.lineTo(bx + capW / 2f, bodyTop + capH);
        cap.close();
        cv.drawPath(cap, p);
        float botY = bodyTop + bodyH;
        Path cap2 = new Path();
        cap2.moveTo(bx - capW / 2f, botY - capH);
        cap2.lineTo(bx - capW * 0.36f, botY);
        cap2.lineTo(bx + capW * 0.36f, botY);
        cap2.lineTo(bx + capW / 2f, botY - capH);
        cap2.close();
        cv.drawPath(cap2, p);
        // 流苏：珠 + 五缕线。
        p.setColor(withAlpha(trimC, 220));
        cv.drawCircle(bx, botY + w * 0.045f,
                w * 0.030f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(0.8f, w * 0.014f));
        p.setColor(withAlpha(mix(bodyC, trimC, 0.4f),
                190));
        for (int i = -2; i <= 2; i++) {
            float tx = bx + i * w * 0.045f;
            cv.drawLine(tx, botY + w * 0.06f,
                    tx + sway * 0.4f,
                    botY + w * 0.20f, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** 精画垂柳：(x, baseY) 立干、高 h——干身渐宽
     * 曲线 + 五至七缕垂丝（随 tMs 轻摆）+ 丝上叶
     * 点。 */
    private static void drawWillowFine(Canvas cv,
            float x, float baseY, float h, Paint p,
            long tMs, int trunkC, int leafC) {
        if (h <= 0) {
            return;
        }
        float topY = baseY - h;
        // 干身：自底向上的收分曲线带。
        Path trunk = new Path();
        float tw = h * 0.045f;
        trunk.moveTo(x - tw, baseY);
        trunk.quadTo(x - tw * 0.7f, baseY - h * 0.4f,
                x - tw * 0.25f, baseY - h * 0.62f);
        trunk.lineTo(x + tw * 0.55f, baseY - h * 0.62f);
        trunk.quadTo(x + tw * 0.9f, baseY - h * 0.35f,
                x + tw, baseY);
        trunk.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(trunkC, 225));
        cv.drawPath(trunk, p);
        // 主枝两杈。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(h * 0.016f);
        p.setColor(withAlpha(trunkC, 210));
        float crownY = baseY - h * 0.62f;
        cv.drawLine(x, crownY, x - h * 0.16f,
                crownY - h * 0.13f, p);
        cv.drawLine(x + h * 0.02f, crownY,
                x + h * 0.17f, crownY - h * 0.12f, p);
        // 垂丝：起点沿冠弧分布、长度错落。
        int strands = 7;
        for (int i = 0; i < strands; i++) {
            float f = i / (float) (strands - 1);
            float sx = x + (f - 0.5f) * h * 0.42f;
            float sy = crownY - h * (0.10f
                    + 0.06f * (1f - Math.abs(f - 0.5f)
                            * 2f));
            float len = h * (0.52f
                    + 0.22f * (1f - Math.abs(f - 0.5f)
                            * 1.6f));
            float sway = (float) Math.sin(
                    tMs / 2100.0 + i * 1.13)
                    * h * 0.018f;
            Path s = new Path();
            s.moveTo(sx, sy);
            s.quadTo(sx + sway + h * 0.03f,
                    sy + len * 0.55f,
                    sx + sway * 1.6f + h * 0.045f,
                    sy + len);
            p.setStrokeWidth(h * 0.011f);
            p.setColor(withAlpha(leafC, 165));
            cv.drawPath(s, p);
            // 叶点：沿丝三枚小叶（短斜线）。
            p.setStrokeWidth(h * 0.013f);
            for (int k = 1; k <= 3; k++) {
                float t = k / 4f;
                float lx = sx + (sway * 1.6f
                        + h * 0.045f) * t * t
                        + h * 0.03f * t;
                float ly = sy + len * t;
                cv.drawLine(lx, ly, lx + h * 0.020f,
                        ly + h * 0.012f, p);
            }
        }
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
    }

    /** 精画粽子：(cx, baseY) 落点、s=宽——苇叶包
     * 成的鼓身三角（竖向渐变 + 包叶斜线 + 棉线缠
     * 绕 + 左侧高光）。 */
    private static void drawZongziFine(Canvas cv,
            float cx, float baseY, float s, Paint p,
            int leafC) {
        if (s <= 0) {
            return;
        }
        float topY = baseY - s * 0.94f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(0xFF061008, 60));
        cv.drawOval(new RectF(cx - s * 0.46f,
                baseY - s * 0.03f, cx + s * 0.46f,
                baseY + s * 0.05f), p);
        Path body = new Path();
        body.moveTo(cx, topY);
        body.quadTo(cx + s * 0.52f, topY + s * 0.34f,
                cx + s * 0.47f, baseY - s * 0.04f);
        body.quadTo(cx, baseY + s * 0.05f,
                cx - s * 0.47f, baseY - s * 0.04f);
        body.quadTo(cx - s * 0.52f, topY + s * 0.34f,
                cx, topY);
        body.close();
        p.setShader(new LinearGradient(cx, topY, cx,
                baseY,
                new int[]{mix(leafC, Color.WHITE, 0.22f),
                        leafC,
                        mix(leafC, 0xFF0A1A0C, 0.35f)},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawPath(body, p);
        p.setShader(null);
        // 包叶斜线（两道，自顶向两侧）。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(s * 0.016f);
        p.setColor(withAlpha(mix(leafC, 0xFF0A1A0C,
                0.4f), 130));
        cv.drawLine(cx, topY + s * 0.04f,
                cx - s * 0.40f, baseY - s * 0.10f, p);
        cv.drawLine(cx, topY + s * 0.04f,
                cx + s * 0.40f, baseY - s * 0.10f, p);
        // 棉线缠绕：竖一道 + 横两道（米白）。
        p.setColor(withAlpha(0xFFF2E6C8, 205));
        p.setStrokeWidth(s * 0.020f);
        cv.drawLine(cx, topY + s * 0.02f, cx,
                baseY - s * 0.02f, p);
        cv.drawLine(cx - s * 0.44f, baseY - s * 0.26f,
                cx + s * 0.44f, baseY - s * 0.26f, p);
        cv.drawLine(cx - s * 0.36f, baseY - s * 0.52f,
                cx + s * 0.36f, baseY - s * 0.52f, p);
        // 高光弧（左上）。
        p.setStrokeWidth(s * 0.026f);
        p.setColor(withAlpha(0xFFFFFFFF, 42));
        Path hl = new Path();
        hl.moveTo(cx - s * 0.28f, topY + s * 0.22f);
        hl.quadTo(cx - s * 0.36f, topY + s * 0.48f,
                cx - s * 0.28f, baseY - s * 0.24f);
        cv.drawPath(hl, p);
        p.setStyle(Paint.Style.FILL);
    }

    /** 龙舟剪影：(cx, waterY) 水线、w=船长——船身
     * 弧 + 龙头（右）翘尾（左）+ 桨列 + 鼓位，全剪
     * 影单色。 */
    private static void drawBoatFine(Canvas cv,
            float cx, float waterY, float w, Paint p,
            int color, int alpha) {
        if (w <= 0) {
            return;
        }
        float x0 = cx - w / 2f;
        float hullH = w * 0.055f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(color, alpha));
        Path hull = new Path();
        hull.moveTo(x0, waterY - hullH * 0.4f);
        hull.quadTo(x0 + w * 0.06f, waterY + hullH,
                x0 + w * 0.22f, waterY + hullH * 1.05f);
        hull.lineTo(x0 + w * 0.78f,
                waterY + hullH * 1.05f);
        hull.quadTo(x0 + w * 0.94f, waterY + hullH,
                x0 + w, waterY - hullH * 0.4f);
        hull.lineTo(x0 + w * 0.965f, waterY - hullH);
        hull.lineTo(x0 + w * 0.86f, waterY - hullH * 0.5f);
        hull.lineTo(x0 + w * 0.14f, waterY - hullH * 0.5f);
        hull.lineTo(x0 + w * 0.035f, waterY - hullH);
        hull.close();
        cv.drawPath(hull, p);
        // 龙头：颈斜上 + 头块 + 角。
        Path head = new Path();
        float hx = x0 + w * 0.94f;
        head.moveTo(hx, waterY - hullH * 0.5f);
        head.lineTo(hx + w * 0.045f, waterY - hullH * 2.2f);
        head.lineTo(hx + w * 0.085f, waterY - hullH * 2.1f);
        head.lineTo(hx + w * 0.075f, waterY - hullH * 1.4f);
        head.lineTo(hx + w * 0.10f, waterY - hullH * 1.5f);
        head.lineTo(hx + w * 0.095f, waterY - hullH * 0.9f);
        head.lineTo(hx + w * 0.03f, waterY - hullH * 0.4f);
        head.close();
        cv.drawPath(head, p);
        // 尾翘。
        Path tail = new Path();
        float tx = x0 + w * 0.06f;
        tail.moveTo(tx + w * 0.03f, waterY - hullH * 0.5f);
        tail.lineTo(tx - w * 0.01f, waterY - hullH * 1.9f);
        tail.lineTo(tx + w * 0.035f, waterY - hullH * 1.75f);
        tail.lineTo(tx + w * 0.055f, waterY - hullH * 0.6f);
        tail.close();
        cv.drawPath(tail, p);
        // 鼓 + 桨列。
        cv.drawCircle(x0 + w * 0.80f,
                waterY - hullH * 1.15f, hullH * 0.52f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(w * 0.006f);
        p.setColor(withAlpha(color, alpha));
        for (int i = 0; i < 5; i++) {
            float px = x0 + w * (0.28f + i * 0.10f);
            cv.drawLine(px, waterY + hullH * 0.7f,
                    px - w * 0.018f,
                    waterY + hullH * 1.9f, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** 青团小盘：(cx, baseY) 落点、s=宽——盘 + 三
     * 枚青团（圆体 + 高光）。 */
    private static void drawQingtuanFine(Canvas cv,
            float cx, float baseY, float s, Paint p,
            int greenC) {
        if (s <= 0) {
            return;
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(0xFF2A2018, 220));
        cv.drawOval(new RectF(cx - s / 2f,
                baseY - s * 0.10f, cx + s / 2f,
                baseY + s * 0.06f), p);
        float r = s * 0.17f;
        float[] ox = {-0.24f, 0.22f, 0f};
        float[] oy = {0f, -0.02f, -0.15f};
        for (int i = 0; i < 3; i++) {
            float bx = cx + ox[i] * s;
            float by = baseY - s * 0.10f + oy[i] * s;
            p.setColor(mix(greenC, 0xFF0E2410, 0.18f));
            cv.drawCircle(bx, by, r, p);
            p.setColor(withAlpha(mix(greenC,
                    Color.WHITE, 0.35f), 200));
            cv.drawCircle(bx - r * 0.32f, by - r * 0.34f,
                    r * 0.38f, p);
        }
    }

    /** 礼花绽放：(cx, cy) 心、r 半径——放射线 +
     * 末端亮点 + 芯光。 */
    private static void drawFireworkFine(Canvas cv,
            float cx, float cy, float r, Paint p,
            int color, int alpha, int rays, float rot) {
        if (r <= 0) {
            return;
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(Math.max(1f, r * 0.045f));
        p.setColor(withAlpha(color, alpha));
        for (int i = 0; i < rays; i++) {
            double a = rot + Math.PI * 2 * i / rays;
            float x1 = cx + (float) Math.cos(a)
                    * r * 0.30f;
            float y1 = cy + (float) Math.sin(a)
                    * r * 0.30f;
            float x2 = cx + (float) Math.cos(a) * r;
            float y2 = cy + (float) Math.sin(a) * r;
            cv.drawLine(x1, y1, x2, y2, p);
        }
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < rays; i++) {
            double a = rot + Math.PI * 2 * i / rays;
            cv.drawCircle(cx + (float) Math.cos(a) * r,
                    cy + (float) Math.sin(a) * r,
                    Math.max(1f, r * 0.05f), p);
        }
        p.setColor(withAlpha(mix(color, Color.WHITE,
                0.5f), alpha));
        cv.drawCircle(cx, cy, r * 0.10f, p);
        p.setStrokeCap(Paint.Cap.BUTT);
    }

    /** 汤圆碗（元宵前景）：瓷碗（浅色渐变 + 口沿
     * 线）+ 五枚汤圆（白圆 + 高光）+ 一缕热气。 */
    private static void drawTangyuanBowl(Canvas cv,
            float cx, float baseY, float sizeW,
            Paint p, long tMs) {
        if (sizeW <= 0) {
            return;
        }
        float bowlH = sizeW * 0.40f;
        float rimY = baseY - bowlH;
        float rimRx = sizeW / 2f;
        float rimRy = sizeW * 0.11f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(0xFF140802, 70));
        cv.drawOval(new RectF(cx - rimRx * 0.92f,
                baseY - sizeW * 0.018f,
                cx + rimRx * 0.92f,
                baseY + sizeW * 0.045f), p);
        Path body = new Path();
        body.moveTo(cx - rimRx, rimY);
        body.cubicTo(cx - rimRx * 0.98f,
                rimY + bowlH * 0.52f,
                cx - rimRx * 0.52f,
                baseY - sizeW * 0.05f,
                cx - rimRx * 0.28f,
                baseY - sizeW * 0.026f);
        body.lineTo(cx + rimRx * 0.28f,
                baseY - sizeW * 0.026f);
        body.cubicTo(cx + rimRx * 0.52f,
                baseY - sizeW * 0.05f,
                cx + rimRx * 0.98f,
                rimY + bowlH * 0.52f,
                cx + rimRx, rimY);
        body.close();
        p.setShader(new LinearGradient(cx, rimY, cx,
                baseY,
                new int[]{0xFFF4E8D2, 0xFFD9BE96,
                        0xFF9A7448},
                new float[]{0f, 0.45f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawPath(body, p);
        p.setShader(null);
        // 汤面 + 汤圆。
        RectF surf = new RectF(cx - rimRx * 0.94f,
                rimY - rimRy * 0.92f,
                cx + rimRx * 0.94f,
                rimY + rimRy * 0.92f);
        p.setColor(0xFFEFC9A0);
        cv.drawOval(surf, p);
        float br = sizeW * 0.075f;
        float[][] balls = {{-0.52f, 0.1f}, {-0.18f,
                -0.3f}, {0.2f, 0.18f}, {0.52f, -0.22f},
                {0.02f, -0.02f}};
        for (float[] bl : balls) {
            float bx = cx + bl[0] * rimRx * 0.8f;
            float by = rimY + bl[1] * rimRy * 0.8f;
            p.setColor(0xFFFFF6E6);
            cv.drawCircle(bx, by, br, p);
            p.setColor(withAlpha(0xFFFFFFFF, 190));
            cv.drawCircle(bx - br * 0.3f, by - br * 0.32f,
                    br * 0.36f, p);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(sizeW * 0.016f);
        p.setColor(withAlpha(0xFFB98A54, 200));
        cv.drawOval(new RectF(cx - rimRx, rimY - rimRy,
                cx + rimRx, rimY + rimRy), p);
        // 热气一缕。
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(sizeW * 0.018f);
        double ph = tMs / 1900.0;
        int a = (int) (46 + 26 * (0.5 + 0.5
                * Math.sin(ph)));
        p.setColor(withAlpha(0xFFF6E3C2, a));
        float sway = (float) Math.sin(tMs / 1500.0)
                * sizeW * 0.03f;
        Path steam = new Path();
        steam.moveTo(cx, rimY - rimRy * 0.4f);
        steam.cubicTo(cx + sway, rimY - sizeW * 0.12f,
                cx - sway, rimY - sizeW * 0.22f,
                cx + sway * 0.6f, rimY - sizeW * 0.32f);
        cv.drawPath(steam, p);
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
    }

    // ---------- 节日专属景（逐套独立构图） ----------

    /** 春节史诗皮「灯映万家」（v1125 定版、
     * v1132 按 wei 口径自 v1128 交付源码据实恢
     * 复，supersede v1130「万巷灯河」）：五层
     * 景——五段夜空渐变 / 星野 / 月与光晕 / 双
     * 脊远山与地面带 / 村庄灯火 + 双檐角 + 四串
     * 灯笼 + 三组烟花 + 雪梅 + 剪纸羊 + 鞭炮 +
     * 福牌 + 金尘。各帮手（Village/Eave/Lan-
     * ternString/Firework/Plum/Lamb/Crack-
     * ers/Fu/Dust）均为 v1128 原体，未动。 */
    /** 春节分段（v1133）：A=步1 夜空；D1=步2
     * 星野（闪烁）；B=步2 月 + 步3 山地 + 步4
     * 村庄檐角；D2=步5 灯笼串 + 步6 烟花/梅/
     * 羊/爆竹/福牌/金尘。步序与整幅一致。 */
    static void drawSpringScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs, int seg) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int save = refClip(cv, b, radiusPx);
        float min = Math.min(w, h);
        // 1) 夜空：五段渐变（景顶 → 中 → 景底
        // → 暖紫 → 暖红收底）。[SEG_A]
        if (seg == SEG_FULL || seg == SEG_A) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(b.left,
                b.top, b.left, b.bottom,
                new int[]{skin.sceneTop,
                        mix(skin.sceneTop,
                                skin.sceneBottom, 0.55f),
                        skin.sceneBottom,
                        mix(0xFF4A2C46, skin.accent,
                                0.22f),
                        mix(0xFF5E2A2E, skin.accent,
                                0.3f)},
                new float[]{0f, 0.4f, 0.66f, 0.84f,
                        1f},
                Shader.TileMode.CLAMP));
        cv.drawRect(b, p);
        p.setShader(null);
        }
        // 2) 星野（闪烁，[SEG_D1]）+ 月（左上，
        // 光晕盘 + 径向月面，[SEG_B]）。
        if (seg == SEG_FULL || seg == SEG_D1) {
        refStars(cv, b, p, density, 30, 120, tMs,
                7);
        // v1148 C: 月晕微动——月盘本体在 SEG_B
        // 基底里不动，动态段叠两层晕盘、半径正
        // 弦呼吸微缩放 ±4%（周期 6.0s、alpha 随
        // 半径反相微调），2 图元。
        float mHx = b.left + w * 0.135f;
        float mHy = b.top + h * 0.145f;
        float mHr = min * 0.082f;
        float mPh = (float) Math.sin(
                tMs * 2 * Math.PI / 6000.0);
        float mScale = 1f + 0.04f * mPh;
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(0xFFF6DFA0,
                Math.round(20f - 6f * mPh)));
        cv.drawCircle(mHx, mHy,
                mHr * 2.3f * mScale, p);
        p.setColor(withAlpha(0xFFF6DFA0,
                Math.round(30f - 8f * mPh)));
        cv.drawCircle(mHx, mHy,
                mHr * 1.55f * mScale, p);
        }
        if (seg == SEG_FULL || seg == SEG_B) {
        float moonX = b.left + w * 0.135f;
        float moonY = b.top + h * 0.145f;
        float moonR = min * 0.082f;
        refGlowDisc(cv, moonX, moonY, moonR,
                0xFFF6DFA0, p, 0);
        p.setShader(new android.graphics
                .RadialGradient(
                moonX - moonR * 0.18f,
                moonY - moonR * 0.22f,
                moonR * 1.08f,
                new int[]{0xFFFFF6DC, 0xFFF6DFA0,
                        0xFFEBC87E},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));
        p.setColor(Color.WHITE);
        cv.drawCircle(moonX, moonY, moonR, p);
        p.setShader(null);
        // 3) 双脊远山 + 地面带。
        Path ridge1 = ridgePath(b, 0.6f, 0.055f,
                3.1f);
        p.setColor(withAlpha(mix(skin.sceneBottom,
                0xFF0C1226, 0.3f), 205));
        cv.drawPath(ridge1, p);
        Path ridge2 = ridgePath(b, 0.73f, 0.06f,
                5.7f);
        p.setColor(withAlpha(0xFF141F3E, 238));
        cv.drawPath(ridge2, p);
        p.setColor(withAlpha(0xFF0A0E22, 225));
        cv.drawRect(b.left, b.top + h * 0.905f,
                b.right, b.bottom, p);
        // 4) 村庄灯火 + 双檐角（左右镜像）。
        // v1148 H: 基底段只画屋身/屋顶/窗晕，窗
        // 芯改由 SEG_D2 动态段逐窗错峰明灭（见
        // drawSpringWindows），此处 drawWin-
        // dows=false。
        drawSpringVillage(cv, b, p, density, false);
        drawSpringEave(cv, b, p, density, false);
        drawSpringEave(cv, b, p, density, true);
        }
        // 5) 灯笼串四串（自檐下垂、逐盏收分）+
        // 步 6。[SEG_D2]
        if (seg == SEG_FULL || seg == SEG_D2) {
        // 步 6 烟花半径借月径（与步 2 同值重算）。
        float moonR = min * 0.082f;
        // v1148 C: 灯笼光晕分级——4 串各一团晕
        // 盘（径向渐变、一盘一图元），近串（大
        // 盏两串）alpha 46–72、远串 26–44，逐
        // 串相位差 0.9s、正弦呼吸周期 3.6s。
        float[][] haloCfg = {
                {0.135f, 0.048f, 0.058f, 1f},
                {0.238f, 0.032f, 0.046f, 0f},
                {0.865f, 0.048f, 0.058f, 1f},
                {0.445f, 0.105f, 0.034f, 0f}};
        for (int hi = 0; hi < haloCfg.length;
                hi++) {
            float[] hc = haloCfg[hi];
            float hS = 0.5f + 0.5f * (float) Math
                    .sin(2 * Math.PI * (tMs
                            - hi * 900L) / 3600.0);
            int hA = hc[3] > 0.5f
                    ? Math.round(46f + 26f * hS)
                    : Math.round(26f + 18f * hS);
            drawFxGlow(cv, b.left + w * hc[0],
                    b.top + h * hc[1]
                            + w * hc[2] * 0.62f,
                    w * hc[2] * 1.9f, 0xFFFFB45E,
                    hA, p);
        }
        drawSpringLanternString(cv,
                b.left + w * 0.135f,
                b.top + h * 0.048f, w * 0.058f, p,
                density, skin, tMs, 0f, 3);
        drawSpringLanternString(cv,
                b.left + w * 0.238f,
                b.top + h * 0.032f, w * 0.046f, p,
                density, skin, tMs, 1.4f, 2);
        drawSpringLanternString(cv,
                b.left + w * 0.865f,
                b.top + h * 0.048f, w * 0.058f, p,
                density, skin, tMs, 0.8f, 3);
        drawSpringLanternString(cv,
                b.left + w * 0.445f,
                b.top + h * 0.105f, w * 0.034f, p,
                density, skin, tMs, 2.2f, 2);
        // v1148 H: 村庄窗芯逐窗错峰明灭（窗晕
        // 已在基底段）。
        drawSpringWindows(cv, b, p, density, tMs);
        // 6) v1148 A: 烟花升主角级——5 朵错峰
        // （7.0s 全周期、相位差 1.4s），四段序
        // 列升空拖尾→主绽放→二次碎星→金雨，
        // 调度硬上限 32 图元/帧（两遍绘制：先
        // 升空/绽放、后碎星/金雨，超限先削金
        // 雨再削碎星）。+ B 粒子氛围 + 雪梅 +
        // 剪纸羊 + 鞭炮 + 福牌 + E 福牌扫光。
        float lambS = min * 0.125f;
        float[][] fwCfg = {
                {0.56f, 0.175f, 1.00f},
                {0.77f, 0.315f, 0.66f},
                {0.35f, 0.375f, 0.46f},
                {0.66f, 0.235f, 0.72f},
                {0.45f, 0.265f, 0.60f}};
        int[] fwCol = {skin.accent2,
                mix(skin.accent, 0xFFFF8A6B, 0.45f),
                0xFFF2E6C8,
                mix(skin.accent2, Color.WHITE, 0.25f),
                0xFFFF9E7A};
        springFxLeft = 32;
        for (int pass = 0; pass < 2; pass++) {
            for (int fi = 0; fi < fwCfg.length;
                    fi++) {
                drawSpringFirework2(cv,
                        b.left + w * fwCfg[fi][0],
                        b.top + h * fwCfg[fi][1],
                        lambS * fwCfg[fi][2], p,
                        fwCol[fi], tMs, fi * 1400L,
                        pass == 0);
            }
        }
        drawSpringParticles(cv, b, p, density,
                tMs);
        drawSpringPlum(cv, b, p, density);
        drawSpringLamb(cv, b.left + w * 0.088f,
                b.bottom - h * 0.255f, lambS, p);
        drawSpringCrackers(cv, b, p, density);
        drawSpringFu(cv, b.right - w * 0.115f,
                b.bottom - h * 0.115f, min * 0.135f,
                p, density);
        // v1148 E: 福牌金光扫过——与面板流光同
        // 相位（7.0s 周期、扫过 0.9s、easeIn-
        // OutSine），1 图元。
        long fuPh = tMs % 7000L;
        if (fuPh < 900L) {
            float fp = fuPh / 900f;
            float fEnv = (float) Math.sin(
                    Math.PI * fp);
            if (fEnv > 0.02f) {
                float fuS = min * 0.135f;
                int saveF = cv.save();
                cv.translate(b.right - w * 0.115f,
                        b.bottom - h * 0.115f);
                cv.rotate(45f);
                float bx = -fuS + 2f * fuS * fp;
                p.setStyle(Paint.Style.FILL);
                p.setColor(withAlpha(0xFFFFF3D6,
                        Math.round(110f * fEnv)));
                cv.drawRect(bx - fuS * 0.16f,
                        -fuS * 0.72f, bx + fuS * 0.16f,
                        fuS * 0.72f, p);
                cv.restoreToCount(saveF);
            }
        }
        }
        cv.restoreToCount(save);
        p.setStyle(Paint.Style.FILL);
    }


    /** 灯笼串：自 (cx, topY) 起逐盏下挂（盏宽逐
     * 盏收分 0.84），盏间以 drawLanternFine 自带
     * 挂线衔接；squish 1.16（预览盏形高大于宽）。 */
    private static void drawSpringLanternString(
            Canvas cv, float cx, float topY,
            float firstW, Paint p, float density,
            Skin skin, long tMs, float phase,
            int count) {
        // v1148 H: 灯笼串摇曳——绕挂点钟摆曲线
        // θ(t)=θ₀·e^(−λt)·sin(2πt/T)：T=3.4s、
        // θ₀=3.2°、λ=0.06/s；每 11s 一阵微风把
        // 摆幅重新激励至 θ₀ 后自然衰减，逐串相
        // 位差随 phase 错开。只改绘制变换，串
        // 位/触摸不动、不增图元。
        float gustT = ((tMs % 11000L) / 1000f
                + phase * 0.8f) % 11f;
        float amp = 3.2f * (float) Math.exp(
                -0.06f * gustT);
        float ang = amp * (float) Math.sin(
                2 * Math.PI * tMs / 3400.0 + phase);
        int saveS = cv.save();
        cv.translate(cx, topY);
        cv.rotate(ang);
        cv.translate(-cx, -topY);
        float lw = firstW;
        float ty = topY;
        for (int i = 0; i < count; i++) {
            drawLanternFine(cv, cx, ty, lw, p, density,
                    skin.accent, skin.accent2, tMs,
                    phase + i * 0.7f, 1.16f);
            // 下一盏挂点：挂线 0.14 + 灯身 1.16 +
            // 流苏约 0.22（均以盏宽计）。
            ty += lw * 1.52f;
            lw *= 0.84f;
        }
        cv.restoreToCount(saveS);
    }

    /** 烟花一组：5.6s 一轮——前 30% 升空尾迹
     * （金点自爆心下方升起），其后绽放：半径以
     * easeOut 扩、alpha 后段淡出（余烬）。 */
    private static void drawSpringFirework(Canvas cv,
            float cx, float cy, float r, Paint p,
            int color, long tMs, long offsetMs) {
        if (r <= 0) {
            return;
        }
        long cycle = 5600L;
        float ph = ((tMs + offsetMs) % cycle)
                / (float) cycle;
        if (ph < 0.30f) {
            float f = ph / 0.30f;
            float ty = cy + r * 2.3f * (1f - f);
            int a = (int) (70 + 130 * f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(withAlpha(0xFFFFE9B8, a / 3));
            cv.drawCircle(cx, ty, r * 0.16f, p);
            p.setColor(withAlpha(0xFFFFE9B8, a));
            cv.drawCircle(cx, ty, r * 0.055f, p);
            return;
        }
        float bp = (ph - 0.30f) / 0.70f;
        float ease = 1f - (1f - bp) * (1f - bp)
                * (1f - bp);
        float rr = r * (0.25f + 0.75f * ease);
        int alpha = bp < 0.55f ? 165
                : (int) (165 * (1f - (bp - 0.55f)
                        / 0.45f));
        if (alpha <= 4) {
            return;
        }
        drawFireworkFine(cv, cx, cy, rr, p, color,
                alpha, 12, 0.3f);
        drawFireworkFine(cv, cx, cy, rr * 0.58f, p,
                mix(color, Color.WHITE, 0.35f),
                alpha * 3 / 4, 8, 0.85f);
    }

    /** 春节村庄屋表（基底屋身与动态窗芯共用，
     * 逐值同 v1128 定版）：{x 起点分数, 屋宽分
     * 数, 屋高分数, 窗数}。 */
    private static final float[][] SPRING_HOUSES = {
            {0.055f, 0.052f, 0.052f, 1f},
            {0.150f, 0.042f, 0.040f, 1f},
            {0.255f, 0.048f, 0.048f, 2f},
            {0.640f, 0.045f, 0.044f, 1f},
            {0.745f, 0.054f, 0.056f, 2f},
            {0.865f, 0.042f, 0.040f, 1f}};

    /** v1148 A: 烟花调度硬上限（图元/帧，跨 5
     * 朵共享）：每帧 D2 烟花段开始前由 draw-
     * SpringScene 置 32，各段经 fxTake 领取，
     * 超限先削金雨、再削碎星（两遍绘制顺序保
     * 证主绽放优先）。 */
    private static int springFxLeft;

    private static int fxTake(int n) {
        int k = Math.min(n, Math.max(0,
                springFxLeft));
        springFxLeft -= k;
        return k;
    }

    /** v1148 A: 主角级烟花一朵——7.0s 全周期
     * （offsetMs 逐朵错峰 1.4s），本地时序四
     * 段：升空+拖尾 0.8s（easeOutQuad、拖尾 5
     * 点逐点 alpha/粒径递减、6 图元）→ 主绽
     * 放 1.1s（半径 easeOutCubic、16 射线+内
     * 圈 8 点、尾端重力下垂、24 图元）→ 二次
     * 碎星 0.7s（12 子点自射线端点再迸、ease-
     * OutCubic+正弦明灭、12 图元）→ 金雨下落
     * 1.2s（10 条短线 easeInQuad 微加速、
     * alpha 线性淡出、10 图元）；3.8s 后本轮
     * 熄火待下一周期。early=true 只画升空/绽
     * 放、false 只画碎星/金雨（预算两遍）。 */
    private static void drawSpringFirework2(
            Canvas cv, float cx, float cy, float r,
            Paint p, int color, long tMs,
            long offsetMs, boolean early) {
        if (r <= 0) {
            return;
        }
        long lt = (tMs + offsetMs) % 7000L;
        if (early) {
            if (lt < 800L) {
                // 升空+拖尾。
                float f = lt / 800f;
                float ease = 1f - (1f - f) * (1f - f);
                float y = cy + r * 2.3f * (1f - ease);
                int head = fxTake(6);
                p.setStyle(Paint.Style.FILL);
                for (int j = head - 1; j >= 1; j--) {
                    int ta = Math.round((120f
                            - j * 20f) * (0.4f
                                    + 0.6f * f));
                    if (ta <= 2) {
                        continue;
                    }
                    p.setColor(withAlpha(0xFFFFE9B8,
                            ta));
                    cv.drawCircle(cx, y + j * r * 0.18f,
                            r * (0.075f - j * 0.009f),
                            p);
                }
                if (head >= 1) {
                    p.setColor(withAlpha(0xFFFFF3D6,
                            Math.round(120f + 120f
                                    * f)));
                    cv.drawCircle(cx, y, r * 0.075f,
                            p);
                }
                return;
            }
            if (lt >= 1900L) {
                return;
            }
            // 主绽放。
            float bt = (lt - 800L) / 1100f;
            float ease = 1f - (1f - bt) * (1f - bt)
                    * (1f - bt);
            float rr = r * (0.25f + 0.75f * ease);
            int alpha = bt < 0.5f ? 190
                    : Math.round(190f * (1f
                            - (bt - 0.5f) / 0.5f));
            if (alpha <= 4) {
                return;
            }
            int rays = fxTake(16);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(Math.max(1f,
                    r * 0.045f));
            p.setColor(withAlpha(color, alpha));
            for (int i = 0; i < rays; i++) {
                double a = 0.3f + Math.PI * 2 * i
                        / 16.0;
                float cos = (float) Math.cos(a);
                float sin = (float) Math.sin(a);
                float droop = rr * 0.15f * bt * bt
                        * Math.max(0f, sin);
                cv.drawLine(cx + cos * rr * 0.30f,
                        cy + sin * rr * 0.30f,
                        cx + cos * rr,
                        cy + sin * rr + droop, p);
            }
            int pts = fxTake(8);
            p.setStyle(Paint.Style.FILL);
            p.setColor(withAlpha(mix(color,
                    Color.WHITE, 0.35f),
                    alpha * 3 / 4));
            for (int i = 0; i < pts; i++) {
                double a = 0.85f + Math.PI * 2 * i
                        / 8.0;
                cv.drawCircle(cx + (float) Math
                                .cos(a) * rr * 0.58f,
                        cy + (float) Math.sin(a)
                                * rr * 0.58f,
                        Math.max(1f, r * 0.05f), p);
            }
            p.setStrokeCap(Paint.Cap.BUTT);
            return;
        }
        if (lt >= 1900L && lt < 2600L) {
            // 二次碎星。
            float st = (lt - 1900L) / 700f;
            float ease = 1f - (1f - st) * (1f - st)
                    * (1f - st);
            int n = fxTake(12);
            p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < n; i++) {
                double a = 0.3f + Math.PI * 2 * i
                        / 12.0;
                float dist = r + ease * r * 0.22f;
                float flick = 0.5f + 0.5f
                        * (float) Math.sin(tMs / 90.0
                                + i * 1.3f);
                int a2 = Math.round(160f * flick
                        * (1f - st * 0.5f));
                if (a2 <= 2) {
                    continue;
                }
                p.setColor(withAlpha(mix(color,
                        Color.WHITE, 0.3f), a2));
                cv.drawCircle(cx + (float) Math
                                .cos(a) * dist,
                        cy + (float) Math.sin(a)
                                * dist,
                        Math.max(1f, r * 0.045f), p);
            }
            return;
        }
        if (lt >= 2600L && lt < 3800L) {
            // 金雨下落。
            float rt = (lt - 2600L) / 1200f;
            int n = fxTake(10);
            int a = Math.round(150f * (1f - rt));
            if (a <= 2) {
                return;
            }
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(Math.max(1f,
                    r * 0.035f));
            p.setColor(withAlpha(0xFFFFD98A, a));
            float fall = rt * rt * r * 1.1f;
            for (int i = 0; i < n; i++) {
                float x = cx + (i - 4.5f) * r * 0.16f
                        + (float) Math.sin(tMs / 700.0
                                + i * 1.7f) * r * 0.03f;
                float y0 = cy + (i % 4) * r * 0.10f
                        + fall;
                cv.drawLine(x, y0, x,
                        y0 + r * 0.12f, p);
            }
            p.setStrokeCap(Paint.Cap.BUTT);
        }
    }

    /** v1148 B: 粒子氛围——全部参数化（位置=
     * 种子+相位函数、无粒子池）：金火星远层 8
     * 粒（1.5–2.5dp、缓落 14–20s/程、正弦横
     * 漂 ±6dp、alpha 40–90、8 图元）+ 近层 5
     * 粒（3–4.5dp、光晕+亮芯 2 图元/粒、落速
     * 约远层 1.8 倍、alpha 70–140、10 图元）
     * + 碎金纸屑 6 片（小矩形翻转+正弦摆动、
     * 落程 10–14s、金/红两色、6 图元）+ 孔明
     * 灯（27s 大循环内 3 盏错峰 9s、同屏 ≤2
     * 盏；单盏升程 18s 线性、横摇 x=A·sin
     * (2πt/5.2s+φ) A=10dp、微倾 ±4°、近顶淡
     * 出底端淡入、3 图元/盏、6 图元）。合计
     * 30 图元/帧。 */
    private static void drawSpringParticles(
            Canvas cv, Rect b, Paint p,
            float density, long tMs) {
        float w = b.width();
        float h = b.height();
        p.setStyle(Paint.Style.FILL);
        // 金火星·远层。
        for (int i = 0; i < 8; i++) {
            float seed = (i * 0.61803f + 0.07f) % 1f;
            float dur = 14000f + (i % 4) * 1500f;
            float yy = (seed + tMs / dur) % 1f;
            float xx = ((i * 0.75488f + 0.03f) % 1f)
                    + (float) Math.sin(tMs / 4100.0
                            + i * 2.1f) * 6f * density
                            / Math.max(1f, w);
            int a = Math.round(40f + 50f * (0.5f
                    + 0.5f * (float) Math.sin(
                            tMs / 900.0 + i * 1.9f)));
            p.setColor(withAlpha(0xFFFFD98A, a));
            cv.drawCircle(b.left + xx * w,
                    b.top + yy * h,
                    (1.5f + (i % 3) * 0.5f) * density,
                    p);
        }
        // 金火星·近层。
        for (int i = 0; i < 5; i++) {
            float seed = (i * 0.75488f + 0.23f) % 1f;
            float dur = 8200f + (i % 3) * 700f;
            float yy = (seed + tMs / dur) % 1f;
            float xx = ((i * 0.61803f + 0.13f) % 1f)
                    + (float) Math.sin(tMs / 3300.0
                            + i * 2.7f) * 8f * density
                            / Math.max(1f, w);
            int a = Math.round(70f + 70f * (0.5f
                    + 0.5f * (float) Math.sin(
                            tMs / 760.0 + i * 2.3f)));
            float r = (3f + (i % 2) * 1.5f)
                    * density;
            float px = b.left + xx * w;
            float py = b.top + yy * h;
            p.setColor(withAlpha(0xFFFFC46B,
                    Math.round(a * 0.35f)));
            cv.drawCircle(px, py, r * 2.2f, p);
            p.setColor(withAlpha(0xFFFFE9B0, a));
            cv.drawCircle(px, py, r * 0.42f, p);
        }
        // 碎金纸屑。
        for (int i = 0; i < 6; i++) {
            float seed = (i * 0.61803f + 0.41f) % 1f;
            float dur = 10000f + (i % 3) * 1300f;
            float yy = (seed + tMs / dur) % 1f;
            float xx = ((i * 0.75488f + 0.29f) % 1f)
                    + (float) Math.sin(tMs / 2700.0
                            + i * 2.2f) * 0.016f;
            float px = b.left + xx * w;
            float py = b.top + yy * h;
            int saveS = cv.save();
            cv.translate(px, py);
            cv.rotate((float) (tMs / 11.0
                    * (i % 2 == 0 ? 1 : -1)
                    + i * 61f) % 360f);
            p.setColor(withAlpha(i % 2 == 0
                    ? 0xFFF5C15C : 0xFFE85D5D, 150));
            float sz = 2.6f * density;
            cv.drawRect(-sz / 2f, -sz / 3f, sz / 2f,
                    sz / 3f, p);
            cv.restoreToCount(saveS);
        }
        // 孔明灯。
        for (int k = 0; k < 3; k++) {
            float lt = (tMs / 1000f + k * 9f) % 27f;
            if (lt > 18f) {
                continue;
            }
            float prog = lt / 18f;
            float baseX = 0.30f + k * 0.22f;
            float sway = (float) Math.sin(
                    2 * Math.PI * lt / 5.2f
                            + k * 1.9f);
            float px = b.left + baseX * w
                    + sway * 10f * density;
            float py = b.bottom - prog * h * 0.80f;
            float fade = Math.min(1f, Math.min(
                    prog * 4f, (1f - prog) * 3f));
            if (fade <= 0.03f) {
                continue;
            }
            int saveS = cv.save();
            cv.translate(px, py);
            cv.rotate(sway * 4f);
            float ls = Math.min(w, h) * 0.052f;
            drawFxGlow(cv, 0, 0, ls * 1.5f,
                    0xFFFFB45E,
                    Math.round(60f * fade), p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(withAlpha(0xFFF0762A,
                    Math.round(215f * fade)));
            cv.drawRoundRect(new RectF(-ls * 0.42f,
                    -ls * 0.55f, ls * 0.42f,
                    ls * 0.45f), ls * 0.2f,
                    ls * 0.2f, p);
            float fl = 0.6f + 0.4f * (float) Math
                    .sin(tMs * 2 * Math.PI / 1300.0
                            + k * 2.4f);
            p.setColor(withAlpha(0xFFFFE9B0,
                    Math.round(230f * fade * fl)));
            cv.drawCircle(0, ls * 0.18f,
                    ls * 0.13f, p);
            cv.restoreToCount(saveS);
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** 村落剪影：地面带上错落屋身（压底深靛）+
     * 窗晕。v1148 H: 窗芯（亮矩形）改走动态段
     * 逐窗明灭，基底段 drawWindows=false 时只
     * 画屋身/屋顶/窗晕盘，窗芯由 drawSpring-
     * Windows 补画（几何逐值同旧）。 */
    private static void drawSpringVillage(Canvas cv,
            Rect b, Paint p, float density,
            boolean drawWindows) {
        float w = b.width();
        float h = b.height();
        float base = b.bottom - h * 0.012f;
        p.setStyle(Paint.Style.FILL);
        for (float[] hs : SPRING_HOUSES) {
            float x0 = b.left + w * hs[0];
            float hw = w * hs[1];
            float hh = h * hs[2];
            float topY = base - hh;
            p.setColor(withAlpha(0xFF0C1226, 242));
            cv.drawRect(x0, topY + hh * 0.22f,
                    x0 + hw, base, p);
            Path roof = new Path();
            roof.moveTo(x0 - hw * 0.10f,
                    topY + hh * 0.26f);
            roof.lineTo(x0 + hw * 0.5f, topY);
            roof.lineTo(x0 + hw * 1.10f,
                    topY + hh * 0.26f);
            roof.close();
            cv.drawPath(roof, p);
            int wins = (int) hs[3];
            for (int k = 0; k < wins; k++) {
                float wx = x0 + hw * (wins == 1
                        ? 0.5f : (0.32f + k * 0.36f));
                float wy = topY + hh * 0.55f;
                float wr = Math.max(1.1f * density,
                        hw * 0.055f);
                p.setColor(withAlpha(0xFFFFC46B, 60));
                cv.drawCircle(wx, wy, wr * 2.6f, p);
                if (drawWindows) {
                    p.setColor(withAlpha(0xFFFFC46B,
                            235));
                    cv.drawRect(wx - wr, wy - wr * 1.2f,
                            wx + wr, wy + wr * 1.2f, p);
                }
            }
        }
    }

    /** v1148 H: 村庄窗芯动态段——逐窗正弦呼吸
     * （周期 2.6–4.2s 按窗序定、相位差=窗序×
     * 0.37s、alpha 150–255），偶有「添灯」事
     * 件：一窗 alpha 冲顶后回落（9s 一轮、轮
     * 值窗序、冲顶段 1.2s 并补一团光晕）。窗
     * 位几何与基底窗晕逐值对齐（同 SPRING_
     * HOUSES 表）。 */
    private static void drawSpringWindows(Canvas cv,
            Rect b, Paint p, float density, long tMs) {
        float w = b.width();
        float h = b.height();
        float base = b.bottom - h * 0.012f;
        p.setStyle(Paint.Style.FILL);
        int idx = 0;
        int surgeIdx = (int) ((tMs / 9000L) % 8L);
        float surgePh = (tMs % 9000L) / 9000f;
        for (float[] hs : SPRING_HOUSES) {
            float x0 = b.left + w * hs[0];
            float hw = w * hs[1];
            float hh = h * hs[2];
            float topY = base - hh;
            int wins = (int) hs[3];
            for (int k = 0; k < wins; k++) {
                float wx = x0 + hw * (wins == 1
                        ? 0.5f : (0.32f + k * 0.36f));
                float wy = topY + hh * 0.55f;
                float wr = Math.max(1.1f * density,
                        hw * 0.055f);
                float period = 2600f
                        + (idx % 5) * 400f;
                float s = 0.5f + 0.5f * (float) Math
                        .sin(2 * Math.PI
                                * (tMs - idx * 370L)
                                / period);
                int a = Math.round(150f + 105f * s);
                if (idx == surgeIdx
                        && surgePh < 0.135f) {
                    float env = (float) Math.sin(
                            Math.PI * surgePh / 0.135f);
                    a = Math.round(a + (255 - a)
                            * env);
                    p.setColor(withAlpha(0xFFFFC46B,
                            Math.round(90f * env)));
                    cv.drawCircle(wx, wy, wr * 3.4f,
                            p);
                }
                p.setColor(withAlpha(0xFFFFC46B, a));
                cv.drawRect(wx - wr, wy - wr * 1.2f,
                        wx + wr, wy + wr * 1.2f, p);
                idx++;
            }
        }
    }

    /** 屋檐压角：自顶角垂下的檐面剪影（深靛近
     * 黑）+ 檐口金线。mirror=true 画右檐（水平
     * 镜像）。 */
    private static void drawSpringEave(Canvas cv,
            Rect b, Paint p, float density,
            boolean mirror) {
        float w = b.width();
        float h = b.height();
        float sx = mirror ? -1f : 1f;
        float ox = mirror ? b.right : b.left;
        Path eave = new Path();
        eave.moveTo(ox, b.top);
        eave.lineTo(ox + sx * w * 0.365f, b.top);
        eave.quadTo(ox + sx * w * 0.295f,
                b.top + h * 0.052f,
                ox + sx * w * 0.135f,
                b.top + h * 0.072f);
        eave.quadTo(ox + sx * w * 0.045f,
                b.top + h * 0.082f, ox,
                b.top + h * 0.128f);
        eave.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(0xFF0A0F24, 246));
        cv.drawPath(eave, p);
        Path edge = new Path();
        edge.moveTo(ox + sx * w * 0.365f, b.top);
        edge.quadTo(ox + sx * w * 0.295f,
                b.top + h * 0.052f,
                ox + sx * w * 0.135f,
                b.top + h * 0.072f);
        edge.quadTo(ox + sx * w * 0.045f,
                b.top + h * 0.082f, ox,
                b.top + h * 0.128f);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, 1.5f * density));
        p.setColor(withAlpha(0xFFE8B34B, 115));
        cv.drawPath(edge, p);
        p.setStyle(Paint.Style.FILL);
    }

    /** 雪梅：左下斜枝（深褐双线）+ 粉梅簇（五瓣
     * 点）+ 枝上雪点。构图取预览左下枝形，缩放
     * 到面板左下约 26%×27% 区域。 */
    private static void drawSpringPlum(Canvas cv,
            Rect b, Paint p, float density) {
        float w = b.width();
        float h = b.height();
        float x0 = b.left;
        float yBot = b.bottom;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(Math.max(1.6f,
                Math.min(w, h) * 0.011f));
        p.setColor(withAlpha(0xFF241016, 235));
        Path br1 = new Path();
        br1.moveTo(x0 - w * 0.006f, yBot - h * 0.004f);
        br1.cubicTo(x0 + w * 0.058f, yBot - h * 0.045f,
                x0 + w * 0.095f, yBot - h * 0.095f,
                x0 + w * 0.140f, yBot - h * 0.175f);
        cv.drawPath(br1, p);
        Path br2 = new Path();
        br2.moveTo(x0 + w * 0.082f, yBot - h * 0.082f);
        br2.cubicTo(x0 + w * 0.118f, yBot - h * 0.105f,
                x0 + w * 0.148f, yBot - h * 0.135f,
                x0 + w * 0.188f, yBot - h * 0.205f);
        cv.drawPath(br2, p);
        p.setStrokeWidth(Math.max(1f,
                Math.min(w, h) * 0.005f));
        p.setColor(withAlpha(0xFF47202B, 220));
        cv.drawPath(br1, p);
        p.setStrokeCap(Paint.Cap.BUTT);
        // 花簇：{x 分数, y 自底分数, 半径分数, 色}
        float[][] clusters = {
                {0.140f, 0.182f, 0.0135f, 0f},
                {0.188f, 0.212f, 0.0120f, 1f},
                {0.098f, 0.118f, 0.0110f, 0f},
                {0.215f, 0.232f, 0.0085f, 1f},
                {0.165f, 0.148f, 0.0075f, 0f}};
        p.setStyle(Paint.Style.FILL);
        for (float[] cl : clusters) {
            int col = cl[3] == 0f ? 0xFFE85D75
                    : 0xFFD93A5C;
            float cx = x0 + w * cl[0];
            float cy = yBot - h * cl[1];
            float r = Math.min(w, h) * cl[2];
            p.setColor(withAlpha(col, 235));
            cv.drawCircle(cx, cy, r, p);
            cv.drawCircle(cx - r * 0.95f, cy - r * 0.55f,
                    r * 0.78f, p);
            cv.drawCircle(cx + r * 0.95f, cy - r * 0.55f,
                    r * 0.78f, p);
            cv.drawCircle(cx - r * 0.85f, cy + r * 0.62f,
                    r * 0.72f, p);
            cv.drawCircle(cx + r * 0.85f, cy + r * 0.62f,
                    r * 0.72f, p);
        }
        // 枝上雪点。
        p.setColor(withAlpha(Color.WHITE, 200));
        float[][] snows = {{0.062f, 0.052f}, {0.122f,
                0.118f}, {0.175f, 0.185f}};
        for (float[] sn : snows) {
            cv.drawCircle(x0 + w * sn[0],
                    yBot - h * sn[1],
                    Math.max(1f, 1.5f * density), p);
        }
    }

    /** 剪纸小羊（丁未羊年暗号）：红纸剪影 + 金线
     * 描（螺旋角/眼/口线），小尺寸含蓄处理——看
     * 得出是讲究、看不出也不抢戏。以 (cx, cy)
     * 为心、s 为通高。 */
    private static void drawSpringLamb(Canvas cv,
            float cx, float cy, float s, Paint p) {
        if (s <= 0) {
            return;
        }
        float u = s / 48f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(0xFFC0272D, 232));
        // 身体（剪纸团块：背弧 + 腹 + 四腿合形）。
        Path body = new Path();
        body.moveTo(cx - 9.5f * u, cy - 14f * u);
        body.cubicTo(cx - 6f * u, cy - 17.5f * u,
                cx - 2f * u, cy - 16f * u, cx, cy - 14f * u);
        body.cubicTo(cx + 2f * u, cy - 16f * u,
                cx + 6f * u, cy - 17.5f * u,
                cx + 9.5f * u, cy - 14f * u);
        body.cubicTo(cx + 12.5f * u, cy - 10f * u,
                cx + 13.5f * u, cy - 4f * u,
                cx + 13.2f * u, cy + 2f * u);
        body.lineTo(cx + 12.6f * u, cy + 14f * u);
        body.cubicTo(cx + 12.4f * u, cy + 17.5f * u,
                cx + 10f * u, cy + 18.6f * u,
                cx + 7.8f * u, cy + 17.8f * u);
        body.cubicTo(cx + 7f * u, cy + 16.6f * u,
                cx + 6.2f * u, cy + 15.8f * u,
                cx + 3.8f * u, cy + 16.4f * u);
        body.cubicTo(cx + 2.6f * u, cy + 17.8f * u,
                cx + 1.2f * u, cy + 18.6f * u, cx,
                cy + 18.6f * u);
        body.cubicTo(cx - 1.2f * u, cy + 18.6f * u,
                cx - 2.6f * u, cy + 17.8f * u,
                cx - 3.8f * u, cy + 16.4f * u);
        body.cubicTo(cx - 6.2f * u, cy + 15.8f * u,
                cx - 7f * u, cy + 16.6f * u,
                cx - 7.8f * u, cy + 17.8f * u);
        body.cubicTo(cx - 10f * u, cy + 18.6f * u,
                cx - 12.4f * u, cy + 17.5f * u,
                cx - 12.6f * u, cy + 14f * u);
        body.lineTo(cx - 13.2f * u, cy + 2f * u);
        body.cubicTo(cx - 13.5f * u, cy - 4f * u,
                cx - 12.5f * u, cy - 10f * u,
                cx - 9.5f * u, cy - 14f * u);
        body.close();
        cv.drawPath(body, p);
        // 金线：双角螺旋 + 眼 + 口鼻。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(0.9f, 1.9f * u));
        p.setColor(withAlpha(0xFFF6DFA0, 225));
        cv.drawArc(new RectF(cx - 10.4f * u,
                cy - 13.4f * u, cx - 3.6f * u,
                cy - 6.6f * u), 90f, 300f, false, p);
        cv.drawArc(new RectF(cx + 3.6f * u,
                cy - 13.4f * u, cx + 10.4f * u,
                cy - 6.6f * u), 150f, 300f, false, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(0xFFF6DFA0, 230));
        cv.drawCircle(cx - 3.8f * u, cy + 2f * u,
                Math.max(0.8f, 1.5f * u), p);
        cv.drawCircle(cx + 3.8f * u, cy + 2f * u,
                Math.max(0.8f, 1.5f * u), p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(0.8f, 1.5f * u));
        Path nose = new Path();
        nose.moveTo(cx, cy + 8.6f * u);
        nose.lineTo(cx, cy + 11.6f * u);
        nose.moveTo(cx - 2.4f * u, cy + 13.6f * u);
        nose.cubicTo(cx - 1.2f * u, cy + 14.8f * u,
                cx + 1.2f * u, cy + 14.8f * u,
                cx + 2.4f * u, cy + 13.6f * u);
        cv.drawPath(nose, p);
        p.setStyle(Paint.Style.FILL);
    }

    /** 爆竹串：右缘骑边一列小爆竹（红身金边）+
     * 中段火星点，只压边线、不进内容区。 */
    private static void drawSpringCrackers(Canvas cv,
            Rect b, Paint p, float density) {
        float wu = Math.min(b.width(), b.height());
        float bw = wu * 0.021f;
        float bh = wu * 0.031f;
        float gap = wu * 0.007f;
        float cx = b.right - wu * 0.016f;
        float y = b.top + b.height() * 0.295f;
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 8; i++) {
            int col = i % 2 == 0 ? 0xFFD93A2B
                    : 0xFFA81F16;
            p.setColor(withAlpha(col, 240));
            RectF cell = new RectF(cx - bw / 2f, y,
                    cx + bw / 2f, y + bh);
            cv.drawRoundRect(cell, bw * 0.28f,
                    bw * 0.28f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(0.7f,
                    0.9f * density));
            p.setColor(withAlpha(0xFFE8B34B, 190));
            cv.drawRoundRect(cell, bw * 0.28f,
                    bw * 0.28f, p);
            p.setStyle(Paint.Style.FILL);
            if (i == 4) {
                p.setColor(withAlpha(0xFFFFD98A, 230));
                cv.drawCircle(cx - bw * 1.5f,
                        y + bh / 2f, Math.max(1f,
                                1.6f * density), p);
                p.setColor(withAlpha(0xFFFFD98A, 120));
                cv.drawCircle(cx - bw * 1.5f,
                        y + bh / 2f, Math.max(1.8f,
                                3.2f * density), p);
            }
            y += bh + gap;
        }
    }

    private static android.graphics.Typeface
            springSerifBold;

    /** 金福牌：右下菱形牌（红渐变 + 金边）+ 金
     * 「福」字（衬线粗体）。以 (cx, cy) 为心、s
     * 为牌通高（旋转前边长）。 */
    private static void drawSpringFu(Canvas cv,
            float cx, float cy, float s, Paint p,
            float density) {
        if (s <= 0) {
            return;
        }
        int save = cv.save();
        cv.translate(cx, cy);
        cv.rotate(45f);
        float half = s / 2f;
        RectF box = new RectF(-half, -half, half, half);
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(-half, -half,
                half, half, 0xFFD93A2B, 0xFFA81F16,
                Shader.TileMode.CLAMP));
        cv.drawRoundRect(box, s * 0.13f, s * 0.13f, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1.2f, s * 0.035f));
        p.setColor(withAlpha(0xFFE8B34B, 240));
        RectF rim = new RectF(box);
        rim.inset(s * 0.018f, s * 0.018f);
        cv.drawRoundRect(rim, s * 0.12f, s * 0.12f, p);
        cv.rotate(-45f);
        if (springSerifBold == null) {
            springSerifBold = android.graphics.Typeface
                    .create(android.graphics.Typeface
                            .SERIF,
                            android.graphics.Typeface.BOLD);
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFF6DFA0);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(springSerifBold);
        p.setTextSize(s * 0.60f);
        Paint.FontMetrics fm = p.getFontMetrics();
        cv.drawText("福", 0f,
                -(fm.ascent + fm.descent) / 2f, p);
        p.setTextAlign(Paint.Align.LEFT);
        p.setTypeface(android.graphics.Typeface
                .DEFAULT);
        cv.restoreToCount(save);
    }

    /** 金粉缓落：9 粒定籽金尘（光晕 + 亮芯），
     * 慢速自上而下 + 轻摆，罩景层。 */
    private static void drawSpringDust(Canvas cv,
            Rect b, Paint p, float density, long tMs) {
        drawSpringDust(cv, b, p, density, tMs, 1f);
    }

    /** v1128: 金尘浓度可调版——覆盖层（盖卡面）
     * 以 alphaMul 压淡复用同一批定籽粒子，相位
     * 与景内金尘严格一致（同一 tMs、同一公式）。 */
    private static void drawSpringDust(Canvas cv,
            Rect b, Paint p, float density, long tMs,
            float alphaMul) {
        float w = b.width();
        float h = b.height();
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 9; i++) {
            float seed = (i * 0.61803f) % 1f;
            float speed = 0.045f + (i % 4) * 0.012f;
            float yy = (seed + tMs * speed / 1000f)
                    % 1f;
            float xx = ((i * 0.75488f) % 1f)
                    + (float) Math.sin(tMs / 3400f
                            + i * 1.9f) * 0.014f;
            float r = (1.5f + (i % 3) * 0.65f)
                    * density;
            float px = b.left + xx * w;
            float py = b.top + yy * h;
            p.setColor(withAlpha(0xFFFFE9B0,
                    Math.round(26 * alphaMul)));
            cv.drawCircle(px, py, r * 2.7f, p);
            p.setColor(withAlpha(0xFFFFE9B0,
                    Math.round(105 * alphaMul)));
            cv.drawCircle(px, py, r, p);
        }
    }

    /** 春节史诗皮边（v1125 定版、v1132 自
     * v1128 交付源码据实恢复，supersede v1130
     * 「灯河岸线」）：金双线框（三道内缩描边：
     * 粗金/深红/亮金）+ 上下回纹齿带 + 顶部双
     * 角灯笼 + 底部双角如意云。矮面板（<56dp)
     * 或非整圈时只画三道线框、齿带与角件退场。 */
    static void drawSpringRim(Canvas cv, Rect b,
            Skin skin, float radiusPx, float density,
            Paint p, boolean fullRim) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        boolean plain = !fullRim
                || h < 56f * density;
        p.setStyle(Paint.Style.STROKE);
        RectF rf = new RectF(b);
        float in1 = 1.1f * density;
        rf.inset(in1, in1);
        float rr1 = Math.max(0f, radiusPx - in1);
        p.setStrokeWidth(2.1f * density);
        p.setColor(withAlpha(0xFFC9962E, 242));
        cv.drawRoundRect(rf, rr1, rr1, p);
        RectF rf2 = new RectF(b);
        float in2 = 2.6f * density;
        rf2.inset(in2, in2);
        float rr2 = Math.max(0f, radiusPx - in2);
        p.setStrokeWidth(1.0f * density);
        p.setColor(withAlpha(0xFF5E1410, 165));
        cv.drawRoundRect(rf2, rr2, rr2, p);
        RectF rf3 = new RectF(b);
        float in3 = 3.6f * density;
        rf3.inset(in3, in3);
        float rr3 = Math.max(0f, radiusPx - in3);
        p.setStrokeWidth(in1);
        p.setColor(withAlpha(0xFFF2CE84, 205));
        cv.drawRoundRect(rf3, rr3, rr3, p);
        p.setStyle(Paint.Style.FILL);
        if (plain) {
            return;
        }
        // 回纹齿带：上下两道短齿横贯（内缩
        // 26dp 起止、7dp 步进）。
        p.setColor(withAlpha(0xFFF2CE84, 120));
        float topY = b.top + 6.4f * density;
        float botY = b.bottom - 11.4f * density;
        float segH = 5f * density;
        for (float x = b.left + 26f * density;
                x < b.right - 26f * density;
                x += 7f * density) {
            cv.drawRect(x, topY,
                    x + 1.8f * density,
                    topY + segH, p);
            cv.drawRect(x, botY,
                    x + 1.8f * density,
                    botY + segH, p);
        }
        // v1148 E: 边框特效（静态造型一字不动、
        // 只给它通电；tMs 取当刻，与角灯笼同
        // 源）：①回纹齿带灯点逐盏轮替明灭——上
        // 带 4 盏错相（正弦 2.8s、相位差 0.35s、
        // 同刻亮起段 ≤4 盏、光晕+芯 2 图元/盏、
        // 8 图元）；②金光跑边——流光沿边框绕
        // 行一周 6.0s 匀速、尾迹 12% 周长渐隐
        // （PathMeasure 取段、2 图元）；③四角
        // 云纹/回纹微光——底角双如意轮流微光
        // （alpha 正弦 18–40、周期 4.4s、2 图
        // 元）。福牌扫光在景内 D2（同 E 节账）。
        long rimT = System.currentTimeMillis();
        for (int k = 0; k < 4; k++) {
            float la = 0.5f + 0.5f * (float) Math
                    .sin(2 * Math.PI * (rimT
                            - k * 350L) / 2800.0);
            if (la < 0.55f) {
                continue;
            }
            float lx = b.left + w * (0.22f
                    + k * 0.185f);
            float ly = topY + segH / 2f;
            int lA = Math.round(120f * la);
            p.setStyle(Paint.Style.FILL);
            p.setColor(withAlpha(0xFFFFB45E,
                    lA / 3));
            cv.drawCircle(lx, ly, 4.6f * density,
                    p);
            p.setColor(withAlpha(0xFFFFE9B0, lA));
            cv.drawCircle(lx, ly, 1.7f * density,
                    p);
        }
        Path rimPath = new Path();
        RectF rimRf = new RectF(b);
        rimRf.inset(1.1f * density, 1.1f * density);
        rimPath.addRoundRect(rimRf,
                Math.max(0f, radiusPx - 1.1f
                        * density),
                Math.max(0f, radiusPx - 1.1f
                        * density),
                Path.Direction.CW);
        android.graphics.PathMeasure rimPm =
                new android.graphics.PathMeasure(
                        rimPath, false);
        float rimLen = rimPm.getLength();
        if (rimLen > 0) {
            float head = (rimT % 6000L) / 6000f
                    * rimLen;
            Path segRun = new Path();
            float segFrom = head - rimLen * 0.12f;
            if (segFrom < 0) {
                segFrom += rimLen;
            }
            rimPm.getSegment(segFrom,
                    segFrom + rimLen * 0.12f,
                    segRun, true);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.4f * density);
            p.setColor(withAlpha(0xFFF2CE84, 80));
            cv.drawPath(segRun, p);
            Path segHead = new Path();
            rimPm.getSegment(head,
                    head + rimLen * 0.03f, segHead,
                    true);
            p.setColor(withAlpha(0xFFFFF3D6, 210));
            cv.drawPath(segHead, p);
            p.setStyle(Paint.Style.FILL);
        }
        float corPh = 0.5f + 0.5f * (float) Math
                .sin(2 * Math.PI * rimT / 4400.0);
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(0xFFE8B34B,
                Math.round(18f + 22f * corPh)));
        cv.drawCircle(b.left + 15f * density,
                b.bottom - 10f * density,
                9f * density, p);
        p.setColor(withAlpha(0xFFE8B34B,
                Math.round(40f - 22f * corPh)));
        cv.drawCircle(b.right - 15f * density,
                b.bottom - 10f * density,
                9f * density, p);
        // 角件：顶部双灯笼（骑上缘）+ 底部双
        // 如意云（左右镜像）。
        drawLanternFine(cv, b.left + 12.5f
                        * density,
                b.top - 2f * density,
                14.5f * density, p, density,
                skin.accent, skin.accent2,
                System.currentTimeMillis(), 0.4f,
                1.16f);
        drawLanternFine(cv, b.right - 12.5f
                        * density,
                b.top - 2f * density,
                14.5f * density, p, density,
                skin.accent, skin.accent2,
                System.currentTimeMillis(), 1.9f,
                1.16f);
        drawSpringRuyi(cv, b.left + 15f * density,
                b.bottom - 10f * density,
                15f * density, false, p);
        drawSpringRuyi(cv, b.right - 15f * density,
                b.bottom - 10f * density,
                15f * density, true, p);
        p.setStyle(Paint.Style.FILL);
    }


    /** 如意云纹一朵：金线卷云（外弧 + 内卷螺
     * 旋），以 (cx, cy) 为心、s 为通宽。 */
    private static void drawSpringRuyi(Canvas cv,
            float cx, float cy, float s, boolean flip,
            Paint p) {
        float fx = flip ? -1f : 1f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(Math.max(1.1f, s * 0.11f));
        p.setColor(withAlpha(0xFFE8B34B, 215));
        Path cloud = new Path();
        cloud.moveTo(cx - fx * s * 0.48f,
                cy + s * 0.26f);
        cloud.cubicTo(cx - fx * s * 0.55f,
                cy - s * 0.10f, cx - fx * s * 0.30f,
                cy - s * 0.34f, cx - fx * s * 0.05f,
                cy - s * 0.30f);
        cloud.cubicTo(cx + fx * s * 0.05f,
                cy - s * 0.52f, cx + fx * s * 0.34f,
                cy - s * 0.50f, cx + fx * s * 0.42f,
                cy - s * 0.28f);
        cloud.cubicTo(cx + fx * s * 0.55f,
                cy - s * 0.02f, cx + fx * s * 0.40f,
                cy + s * 0.24f, cx + fx * s * 0.18f,
                cy + s * 0.26f);
        cv.drawPath(cloud, p);
        cv.drawArc(new RectF(cx - s * 0.16f,
                cy - s * 0.20f, cx + s * 0.16f,
                cy + s * 0.12f), flip ? 200f : -20f,
                250f, false, p);
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
    }

    /** 元宵史诗皮「灯市花千树」（v1130 重设，预
     * 览定版）：紫夜底，上 57% 是彩灯华盖压顶
     * （17 盏主灯 + 小灯点阵，整体轻曳、灯浪按
     * 波次扫过），中央一盏走马灯慢转投影，底部
     * 屋檐与看灯人影剪影。 */
    /** 元宵分段（v1133）：A=步1 紫夜底；D1=
     * 步2 华盖 + 步3 灯浪光带 + 步4 走马灯；
     * B=步5 底部剪影（与 D1 构图上下不交叠，
     * 段序调换无像素差）。 */
    static void drawYuanxiaoScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs, int seg) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int save = refClip(cv, b, radiusPx);
        // 1) 紫夜底（三段：顶 → 72% → 底）。[SEG_A]
        if (seg == SEG_FULL || seg == SEG_A) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(b.left,
                b.top, b.left, b.bottom,
                new int[]{skin.sceneTop,
                        skin.sceneBottom, 0xFF2A0F30},
                new float[]{0f, 0.72f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawRect(b, p);
        p.setShader(null);
        }
        // 2) 华盖：绕顶心轻曳（±1.6°、9 秒）。
        // [SEG_D1，与步 3/4 同段]
        if (seg == SEG_FULL || seg == SEG_D1) {
        int saveC = cv.save();
        cv.translate(b.left + w / 2f, b.top);
        cv.rotate(1.6f * (float) Math.sin(
                tMs * 2 * Math.PI / 9000.0));
        cv.translate(-(b.left + w / 2f), -b.top);
        int[] pal = {0xFFFF6B5E, 0xFFFFD166,
                0xFF5ED6C4, 0xFFFF9EC7, 0xFFFF8A4A,
                0xFFFFD98A};
        // 主灯 17 盏（预览点阵：x/w、y/h、r 占
        // 宽比、色序）。
        float[][] lamps = {
                {0.086f, 0.058f, 0.043f, 0},
                {0.250f, 0.039f, 0.036f, 1},
                {0.414f, 0.066f, 0.039f, 2},
                {0.579f, 0.043f, 0.036f, 3},
                {0.743f, 0.062f, 0.043f, 4},
                {0.908f, 0.039f, 0.036f, 5},
                {0.164f, 0.160f, 0.049f, 1},
                {0.342f, 0.144f, 0.046f, 0},
                {0.513f, 0.167f, 0.049f, 3},
                {0.691f, 0.148f, 0.046f, 2},
                {0.862f, 0.163f, 0.049f, 5},
                {0.099f, 0.272f, 0.056f, 3},
                {0.289f, 0.257f, 0.059f, 4},
                {0.651f, 0.265f, 0.056f, 1},
                {0.836f, 0.249f, 0.059f, 0},
                {0.191f, 0.381f, 0.049f, 2},
                {0.783f, 0.385f, 0.053f, 3}};
        p.setStyle(Paint.Style.FILL);
        for (float[] lm : lamps) {
            float cx = b.left + w * lm[0];
            float cy = b.top + h * lm[1];
            float r = w * lm[2];
            int col = pal[(int) lm[3]];
            // 灯浪：亮度按横向波次行进。
            float bri = 0.74f + 0.26f
                    * (float) Math.sin(tMs / 1100.0
                            - lm[0] * 4.6f);
            p.setColor(withAlpha(col,
                    Math.round(64 * bri)));
            cv.drawCircle(cx, cy, r * 1.85f, p);
            p.setColor(withAlpha(col,
                    Math.round(255 * bri)));
            cv.drawCircle(cx, cy, r, p);
            p.setColor(withAlpha(0xFFFFFFFF,
                    Math.round(95 * bri)));
            cv.drawCircle(cx - r * 0.22f,
                    cy - r * 0.22f, r * 0.5f, p);
        }
        // 小灯点阵（华盖第二层，定籽散布）。
        for (int i = 0; i < 14; i++) {
            float fx = ((i * 0.61803f + 0.045f)
                    % 1f);
            float fy = ((i * 0.75488f + 0.02f)
                    % 1f) * 0.52f;
            float r = w * 0.016f
                    + (i % 3) * w * 0.003f;
            int col = pal[(i + 2) % pal.length];
            float bri = 0.7f + 0.3f
                    * (float) Math.sin(tMs / 1300.0
                            + i * 1.93f);
            p.setColor(withAlpha(col,
                    Math.round(235 * bri)));
            cv.drawCircle(b.left + fx * w,
                    b.top + fy * h, r, p);
        }
        cv.restoreToCount(saveC);
        // 3) 灯浪光带：7 秒一波，斜扫华盖区。
        float ph7 = (tMs % 7000L) / 7000f;
        if (ph7 < 0.62f) {
            float q = ph7 / 0.62f;
            float bandCx = b.left + w
                    * (1.25f - 1.85f * q);
            int saveW = cv.save();
            cv.clipRect(b.left, b.top, b.right,
                    b.top + h * 0.57f);
            cv.translate(bandCx, b.top);
            cv.rotate(14f);
            p.setShader(new LinearGradient(
                    -w * 0.42f, 0, w * 0.42f, 0,
                    new int[]{0x00FFF0C8, 0x33FFF0C8,
                            0x00FFF0C8},
                    new float[]{0f, 0.5f, 1f},
                    Shader.TileMode.CLAMP));
            cv.drawRect(-w * 0.42f, -h * 0.2f,
                    w * 0.42f, h * 0.8f, p);
            p.setShader(null);
            cv.restoreToCount(saveW);
        }
        // 4) 走马灯：中央慢转（26 秒一圈）——30
        // 瓣色扇 + 白芯，投影光晕垫底。
        float zx = b.left + w * 0.5f;
        float zy = b.top + h * 0.202f;
        float zr = w * 0.108f;
        p.setColor(withAlpha(0xFFFFC86E, 42));
        cv.drawCircle(zx, zy, zr * 1.55f, p);
        float rot = (tMs % 26000L) / 26000f * 360f;
        int[] zc = {0xFFFFD98A, 0xFFFF6B5E,
                0xFF5ED6C4, 0xFFFF9EC7};
        RectF zoval = new RectF(zx - zr, zy - zr,
                zx + zr, zy + zr);
        for (int k = 0; k < 30; k++) {
            p.setColor(withAlpha(zc[k % 4],
                    (k % 4 == 0) ? 217 : 191));
            cv.drawArc(zoval, rot + k * 12f, 11f,
                    true, p);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3f * density);
        p.setColor(withAlpha(0xFF5A2814, 140));
        cv.drawCircle(zx, zy, zr, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(0xFFFFF2D8, 235));
        cv.drawCircle(zx, zy, zr * 0.36f, p);
        }
        // 5) 底部剪影：屋檐一线 + 看灯人影。
        // [SEG_B]
        if (seg == SEG_FULL || seg == SEG_B) {
        p.setStyle(Paint.Style.FILL);
        Path sil = new Path();
        sil.moveTo(b.left, b.bottom);
        sil.lineTo(b.left, b.bottom - h * 0.070f);
        sil.lineTo(b.left + w * 0.13f,
                b.bottom - h * 0.105f);
        sil.lineTo(b.left + w * 0.25f,
                b.bottom - h * 0.078f);
        sil.lineTo(b.left + w * 0.35f,
                b.bottom - h * 0.113f);
        sil.lineTo(b.left + w * 0.48f,
                b.bottom - h * 0.082f);
        sil.lineTo(b.left + w * 0.59f,
                b.bottom - h * 0.099f);
        sil.lineTo(b.left + w * 0.72f,
                b.bottom - h * 0.078f);
        sil.lineTo(b.left + w * 0.83f,
                b.bottom - h * 0.103f);
        sil.lineTo(b.right, b.bottom - h * 0.072f);
        sil.lineTo(b.right, b.bottom);
        sil.close();
        p.setColor(0xFF140722);
        cv.drawPath(sil, p);
        float[] folk = {0.17f, 0.39f, 0.64f, 0.83f};
        p.setColor(0xFF0C0416);
        for (float fxp : folk) {
            float px = b.left + w * fxp;
            float headR = 6.5f * density;
            float headY = b.bottom - h * 0.043f;
            cv.drawCircle(px, headY, headR, p);
            Path body = new Path();
            body.moveTo(px - headR * 1.35f,
                    b.bottom);
            body.lineTo(px - headR * 1.35f,
                    headY + headR * 1.15f);
            body.quadTo(px, headY + headR * 0.35f,
                    px + headR * 1.35f,
                    headY + headR * 1.15f);
            body.lineTo(px + headR * 1.35f,
                    b.bottom);
            body.close();
            cv.drawPath(body, p);
        }
        }
        cv.restoreToCount(save);
    }


    /** 清明史诗皮「烟雨青团」（v1130 重设，预览
     * 定版）：八款中唯一的浅底皮——浅雾青底，细
     * 雨斜织满幅（双层、向恒定、密度匀），柳梢
     * 自左上扫入轻摆，远山淡影在底、雾气在山脚
     * 缓慢横移。动是匀的，不闹。 */
    /** 清明分段（v1133）：A=步1 浅底 + 步2
     * 远山；D1=步3 雾 + 步4 柳 + 步5 雨（原步
     * 序里静态本就全在动态之前，无调序）。 */
    static void drawQingmingScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs, int seg) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int save = refClip(cv, b, radiusPx);
        // 1) 浅雾青底（顶浅 → 底深一档）。[SEG_A]
        if (seg == SEG_FULL || seg == SEG_A) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(b.left,
                b.top, b.left, b.bottom,
                skin.sceneTop, skin.sceneBottom,
                Shader.TileMode.CLAMP));
        cv.drawRect(b, p);
        p.setShader(null);
        // 2) 远山两层淡影（底部）。
        Path hill1 = new Path();
        hill1.moveTo(b.left, b.bottom);
        hill1.lineTo(b.left, b.bottom - h * 0.082f);
        hill1.quadTo(b.left + w * 0.23f,
                b.bottom - h * 0.163f,
                b.left + w * 0.46f,
                b.bottom - h * 0.109f);
        hill1.quadTo(b.left + w * 0.72f,
                b.bottom - h * 0.058f, b.right,
                b.bottom - h * 0.128f);
        hill1.lineTo(b.right, b.bottom);
        hill1.close();
        p.setColor(withAlpha(0xFF93B48C, 166));
        cv.drawPath(hill1, p);
        Path hill2 = new Path();
        hill2.moveTo(b.left, b.bottom);
        hill2.lineTo(b.left, b.bottom - h * 0.051f);
        hill2.quadTo(b.left + w * 0.28f,
                b.bottom - h * 0.124f,
                b.left + w * 0.55f,
                b.bottom - h * 0.070f);
        hill2.quadTo(b.left + w * 0.82f,
                b.bottom - h * 0.027f, b.right,
                b.bottom - h * 0.078f);
        hill2.lineTo(b.right, b.bottom);
        hill2.close();
        p.setColor(withAlpha(0xFF6E9468, 204));
        cv.drawPath(hill2, p);
        }
        // 3) 雾气：山脚两团软雾反相横移（16 秒
        // 往复的慢呼吸式漂移）。[SEG_D1，与步
        // 4/5 同段]
        if (seg == SEG_FULL || seg == SEG_D1) {
        p.setStyle(Paint.Style.FILL);
        float fogPh = (float) Math.sin(
                tMs * 2 * Math.PI / 32000.0);
        float fogPh2 = (float) Math.sin(
                tMs * 2 * Math.PI / 32000.0 + 2.4f);
        drawFxGlow(cv, b.left + w * 0.32f
                        + fogPh * w * 0.17f,
                b.bottom - h * 0.10f, w * 0.38f,
                0xFFF6FAF4, 150, p);
        drawFxGlow(cv, b.left + w * 0.78f
                        + fogPh2 * w * 0.15f,
                b.bottom - h * 0.055f, w * 0.34f,
                0xFFF6FAF4, 128, p);
        // 4) 垂柳：左上主枝斜扫 + 五条柳丝垂落
        // + 柳叶，整枝随风轻摆（7 秒、±1.6°）。
        int saveW = cv.save();
        cv.translate(b.left + w * 0.03f, b.top);
        cv.rotate(1.6f * (float) Math.sin(
                tMs * 2 * Math.PI / 7000.0));
        cv.translate(-(b.left + w * 0.03f), -b.top);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(2.4f * density);
        p.setColor(0xFF5E8A52);
        Path branch = new Path();
        branch.moveTo(b.left + w * 0.02f,
                b.top + h * 0.008f);
        branch.quadTo(b.left + w * 0.24f,
                b.top + h * 0.052f, b.left + w * 0.46f,
                b.top + h * 0.044f);
        cv.drawPath(branch, p);
        float[] strandX = {0.07f, 0.17f, 0.28f,
                0.38f, 0.48f};
        float[] strandL = {0.36f, 0.40f, 0.39f,
                0.36f, 0.31f};
        float[] strandT = {0.030f, 0.044f, 0.050f,
                0.050f, 0.044f};
        for (int i = 0; i < strandX.length; i++) {
            Path st = new Path();
            float sxp = b.left + w * strandX[i];
            float syp = b.top + h * strandT[i];
            st.moveTo(sxp, syp);
            st.quadTo(sxp - w * 0.035f,
                    syp + h * strandL[i] * 0.55f,
                    sxp - w * 0.018f,
                    syp + h * strandL[i]);
            cv.drawPath(st, p);
        }
        p.setStyle(Paint.Style.FILL);
        float[][] leaves = {{0.055f, 0.245f, 8f},
                {0.155f, 0.305f, -6f},
                {0.272f, 0.282f, 6f},
                {0.375f, 0.255f, -8f},
                {0.105f, 0.160f, 0f},
                {0.218f, 0.180f, 0f},
                {0.330f, 0.170f, 0f}};
        for (float[] lf : leaves) {
            int saveL = cv.save();
            cv.translate(b.left + w * lf[0],
                    b.top + h * lf[1]);
            cv.rotate(lf[2]);
            p.setColor(0xFF7FAE6E);
            cv.drawOval(new RectF(-3.8f * density,
                    -11f * density, 3.8f * density,
                    11f * density), p);
            cv.restoreToCount(saveL);
        }
        cv.restoreToCount(saveW);
        // 5) 细雨双层斜落（景层：粗层 1.15 秒、
        // 细层 1.5 秒，方向恒定）。
        drawQingRain(cv, b, p, density, tMs, 25f,
                1150f, 34, -14f, 1.15f);
        drawQingRain(cv, b, p, density, tMs, 23f,
                1500f, 26, -16f, 0.9f);
        }
        cv.restoreToCount(save);
    }


    /** 端午史诗皮「龙舟破浪」（v1130 重设，预览
     * 定版）：深青江底，三层鳞浪带以不同速度横
     * 向滚动成视差，龙头船首自右缘破浪切入、随
     * 浪浮沉，船头水花周期溅起。 */
    /** 端午分段（v1133）：A=步1 江底；D1=步
     * 2 浪带 + 步3 龙舟 + 步4 水花（全动态段，
     * 静态只有底）。D1 内再降本：浪带改条带位
     * 图缓存平移贴出、龙舟本体改位图缓存随浮
     * 沉变换贴出（见 drawWaveBandCached /
     * drawDuanwuBoatCached），矢量原路只留在
     * FULL（缩略/药丸/层回落）。 */
    static void drawDuanwuScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs, int seg) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int save = refClip(cv, b, radiusPx);
        // 1) 深青江底。[SEG_A]
        if (seg == SEG_FULL || seg == SEG_A) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(b.left,
                b.top, b.left, b.bottom,
                skin.sceneTop, skin.sceneBottom,
                Shader.TileMode.CLAMP));
        cv.drawRect(b, p);
        p.setShader(null);
        }
        // 2) 三层浪带（上中下、速 7/4.6/3 秒、
        // 浓度递增，横向滚动）。[SEG_D1，与步
        // 3/4 同段]
        if (seg == SEG_FULL || seg == SEG_D1) {
        boolean cached = seg == SEG_D1;
        drawWaveBand(cv, b, 0.125f, 76, 7000L,
                density, p, tMs, cached);
        drawWaveBand(cv, b, 0.40f, 107, 4600L,
                density, p, tMs, cached);
        drawWaveBand(cv, b, 0.69f, 140, 3000L,
                density, p, tMs, cached);
        // 3) 龙舟船首：右缘切入，随浪浮沉（4.6
        // 秒、±7px + 微旋）。画布变换到预览矢量
        // 坐标系（132 宽）作画。
        if (cached) {
            // v1133: 本体走位图缓存（变换公式与
            // 矢量路逐值一致，见 drawDuanwu-
            // BoatCached）。
            drawDuanwuBoatCached(cv, b, density,
                    p, tMs);
        } else {
        float sc = (w * 0.50f) / 132f;
        float bobY = (float) Math.sin(
                tMs * 2 * Math.PI / 4600.0)
                * 7f * density;
        int saveD = cv.save();
        cv.translate(b.right - 126f * sc
                        + 4f * density,
                b.top + h * 0.576f - 6f * sc + bobY);
        cv.rotate(-3f + 1.1f * (float) Math.sin(
                tMs * 2 * Math.PI / 4600.0 + 0.7f),
                66f, 64f);
        cv.scale(sc, sc);
        drawDuanwuBoatArt(cv, p);
        cv.restoreToCount(saveD);
        }
        // 4) 船头水花：三点周期溅起（2.8 秒错峰）。
        float[][] spl = {{0.66f, 0.786f, 6f, 0L},
                {0.73f, 0.802f, 4.5f, 1200L},
                {0.59f, 0.805f, 4f, 2000L}};
        p.setStyle(Paint.Style.FILL);
        for (float[] sp : spl) {
            float ph = ((tMs + (long) sp[3])
                    % 2800L) / 2800f;
            if (ph <= 0.62f) {
                continue;
            }
            float q = (ph - 0.62f) / 0.38f;
            int a = Math.round(242
                    * (float) Math.sin(Math.PI * q));
            if (a <= 4) {
                continue;
            }
            p.setColor(withAlpha(0xFFDCFFF0, a));
            cv.drawCircle(b.left + w * sp[0],
                    b.top + h * sp[1]
                            - q * h * 0.066f,
                    sp[2] * density
                            * (w / (304f * density)),
                    p);
        }
        }
        cv.restoreToCount(save);
    }

    /** 鳞浪带一行（端午）：yFrac 处的半圆鳞弧
     * 链，周期 36dp 横向滚动（durMs 一圈）。
     * v1133: cached=true（面板分段 D1 专用）时
     * 改走条带位图——整行弧链按 (幅宽, 密度)
     * 渲进一条宽 w+2 周期、高一周期+描边边距
     * 的条带（键不符整表重建），每帧只按原 off
     * 公式平移贴出：弧相位/色值/线宽与矢量路逐
     * 值一致，每帧省下整行 drawArc 与 RectF 分
     * 配。FULL（缩略/药丸/层回落）仍走矢量。 */
    private static void drawWaveBand(Canvas cv,
            Rect b, float yFrac, int alpha,
            long durMs, float density, Paint p,
            long tMs, boolean cached) {
        float w = b.width();
        float period = 36f * density;
        float off = -(((tMs % durMs) / (float) durMs)
                * period);
        float cy = b.top + b.height() * yFrac;
        if (cached) {
            android.graphics.Bitmap strip =
                    waveStrip(alpha, w, density);
            if (strip != null) {
                cv.drawBitmap(strip,
                        b.left - period + off,
                        cy - period / 2f - 3f * density,
                        cacheBlitP);
                p.setStyle(Paint.Style.FILL);
                return;
            }
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3f * density);
        p.setColor(withAlpha(0xFF78DCC3, alpha));
        float r = period / 2f;
        for (float x = b.left - period + off;
                x < b.right + period; x += period) {
            cv.drawArc(new RectF(x, cy - r, x + period,
                    cy + r), 180f, 180f, false, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** v1133: 位图贴出专用 Paint（无旗标、alpha
     * 恒 255，贴出不改像素）。 */
    private static final Paint cacheBlitP =
            new Paint();

    /** v1133: 浪带条带缓存（单键：幅宽 px +
     * 密度；键变整表回收重建）。按 alpha 分条
     * （三带浓度不同）。建失败回 null、调用方
     * 回落矢量。 */
    private static final java.util.HashMap<Integer,
            android.graphics.Bitmap> waveStripCache =
            new java.util.HashMap<>();
    private static int waveStripKeyW = -1;
    private static int waveStripKeyDm = -1;

    private static android.graphics.Bitmap waveStrip(
            int alpha, float w, float density) {
        try {
            int wi = (int) Math.ceil(w);
            int dm = Math.round(density * 1000f);
            if (waveStripKeyW != wi
                    || waveStripKeyDm != dm) {
                for (android.graphics.Bitmap old
                        : waveStripCache.values()) {
                    old.recycle();
                }
                waveStripCache.clear();
                waveStripKeyW = wi;
                waveStripKeyDm = dm;
            }
            android.graphics.Bitmap strip =
                    waveStripCache.get(alpha);
            if (strip != null) {
                return strip;
            }
            float period = 36f * density;
            float margin = 3f * density;
            int sw = (int) Math.ceil(
                    w + 2f * period);
            int sh = (int) Math.ceil(
                    period + 2f * margin);
            strip = android.graphics.Bitmap
                    .createBitmap(sw, sh,
                            android.graphics.Bitmap
                                    .Config.ARGB_8888);
            Canvas sc = new Canvas(strip);
            Paint sp = new Paint(
                    Paint.ANTI_ALIAS_FLAG);
            sp.setStyle(Paint.Style.STROKE);
            sp.setStrokeWidth(3f * density);
            sp.setColor(withAlpha(0xFF78DCC3,
                    alpha));
            for (float x = 0; x < sw;
                    x += period) {
                sc.drawArc(new RectF(x, margin,
                        x + period, margin + period),
                        180f, 180f, false, sp);
            }
            waveStripCache.put(alpha, strip);
            return strip;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 龙舟本体原画（132 宽局部坐标系，矢量
     * 路与位图缓存共用同一份，逐值不变）。 */
    private static void drawDuanwuBoatArt(
            Canvas cv, Paint p) {
        p.setStyle(Paint.Style.FILL);
        Path hull = new Path();
        hull.moveTo(118, 108);
        hull.quadTo(70, 122, 26, 104);
        hull.lineTo(40, 88);
        hull.quadTo(80, 100, 118, 90);
        hull.close();
        p.setColor(0xFF8A4A22);
        cv.drawPath(hull, p);
        Path neck = new Path();
        neck.moveTo(96, 96);
        neck.quadTo(104, 52, 78, 30);
        neck.quadTo(104, 34, 112, 62);
        neck.quadTo(118, 84, 108, 100);
        neck.close();
        p.setColor(0xFFC23E2A);
        cv.drawPath(neck, p);
        Path horns = new Path();
        horns.moveTo(84, 34);
        horns.quadTo(66, 12, 44, 8);
        horns.quadTo(60, 20, 66, 38);
        horns.close();
        horns.moveTo(98, 40);
        horns.quadTo(92, 16, 74, 6);
        horns.quadTo(94, 8, 106, 26);
        horns.close();
        p.setColor(0xFFFFD166);
        cv.drawPath(horns, p);
        Path fins = new Path();
        fins.moveTo(74, 44);
        fins.lineTo(58, 36);
        fins.lineTo(64, 52);
        fins.close();
        fins.moveTo(70, 66);
        fins.lineTo(52, 64);
        fins.lineTo(62, 79);
        fins.close();
        p.setColor(0xFF2E8A6E);
        cv.drawPath(fins, p);
        Path mouth = new Path();
        mouth.moveTo(104, 78);
        mouth.quadTo(120, 80, 126, 90);
        mouth.quadTo(112, 96, 100, 90);
        mouth.close();
        p.setColor(0xFFF0762A);
        cv.drawPath(mouth, p);
        p.setColor(0xFFFFF6DE);
        cv.drawCircle(92, 58, 9, p);
        p.setColor(0xFF14202A);
        cv.drawCircle(95, 58, 4.6f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3.4f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(0xFFFFE9B0);
        Path whisk = new Path();
        whisk.moveTo(108, 88);
        whisk.quadTo(122, 98, 120, 112);
        whisk.moveTo(98, 92);
        whisk.quadTo(106, 104, 102, 116);
        cv.drawPath(whisk, p);
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
    }

    /** v1133: 龙舟位图缓存（键 = 幅宽派生的缩
     * 放 sc；键变重渲）。贴出变换与矢量路逐值
     * 一致：同 translate、同 rotate 支点（支点
     * 在 translate 后、scale 前的坐标系里，位
     * 图已按 sc 预缩放，故贴出不再叠 scale、
     * 支点数值原样）。建失败回落矢量原路。 */
    private static android.graphics.Bitmap
            duanwuBoatBmp;
    private static int duanwuBoatKey =
            Integer.MIN_VALUE;

    private static void drawDuanwuBoatCached(
            Canvas cv, Rect b, float density,
            Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        float sc = (w * 0.50f) / 132f;
        int key = Math.round(sc * 1000f);
        if (duanwuBoatBmp == null
                || duanwuBoatKey != key) {
            try {
                int bw = Math.max(1, Math.round(
                        136f * sc));
                int bh = Math.max(1, Math.round(
                        132f * sc));
                android.graphics.Bitmap nb =
                        android.graphics.Bitmap
                                .createBitmap(bw, bh,
                                        android.graphics
                                                .Bitmap
                                                .Config
                                                .ARGB_8888);
                Canvas bc = new Canvas(nb);
                bc.scale(sc, sc);
                Paint bp = new Paint(
                        Paint.ANTI_ALIAS_FLAG);
                drawDuanwuBoatArt(bc, bp);
                if (duanwuBoatBmp != null) {
                    duanwuBoatBmp.recycle();
                }
                duanwuBoatBmp = nb;
                duanwuBoatKey = key;
            } catch (Throwable t) {
                duanwuBoatBmp = null;
            }
        }
        float bobY = (float) Math.sin(
                tMs * 2 * Math.PI / 4600.0)
                * 7f * density;
        int saveD = cv.save();
        cv.translate(b.right - 126f * sc
                        + 4f * density,
                b.top + h * 0.576f - 6f * sc + bobY);
        cv.rotate(-3f + 1.1f * (float) Math.sin(
                tMs * 2 * Math.PI / 4600.0 + 0.7f),
                66f, 64f);
        if (duanwuBoatBmp != null) {
            cv.drawBitmap(duanwuBoatBmp, 0, 0,
                    cacheBlitP);
        } else {
            cv.scale(sc, sc);
            drawDuanwuBoatArt(cv, p);
        }
        cv.restoreToCount(saveD);
    }


    /** 喜鹊小影：(cx, cy) 心、s=翼展——身弧 + 双
     * 翼 + 长尾，全剪影。 */
    private static void drawMagpieFine(Canvas cv,
            float cx, float cy, float s, Paint p,
            int color, int alpha, float flap) {
        if (s <= 0) {
            return;
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(color, alpha));
        // 身：斜置卵。
        cv.save();
        cv.rotate(-18f, cx, cy);
        cv.drawOval(new RectF(cx - s * 0.20f,
                cy - s * 0.085f, cx + s * 0.20f,
                cy + s * 0.085f), p);
        cv.restore();
        // 翼：两道弧面（flap 控开合）。
        Path wing = new Path();
        wing.moveTo(cx - s * 0.05f, cy - s * 0.03f);
        wing.quadTo(cx - s * 0.30f,
                cy - s * (0.28f + flap * 0.12f),
                cx - s * 0.52f, cy - s * 0.10f);
        wing.quadTo(cx - s * 0.28f, cy + s * 0.02f,
                cx - s * 0.02f, cy + s * 0.04f);
        wing.close();
        cv.drawPath(wing, p);
        Path wing2 = new Path();
        wing2.moveTo(cx + s * 0.05f, cy - s * 0.03f);
        wing2.quadTo(cx + s * 0.28f,
                cy - s * (0.24f + flap * 0.10f),
                cx + s * 0.46f, cy - s * 0.06f);
        wing2.quadTo(cx + s * 0.24f, cy + s * 0.03f,
                cx + s * 0.02f, cy + s * 0.04f);
        wing2.close();
        cv.drawPath(wing2, p);
        // 长尾：两缕下垂线带。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, s * 0.045f));
        p.setColor(withAlpha(color, alpha));
        cv.drawLine(cx - s * 0.16f, cy + s * 0.05f,
                cx - s * 0.30f, cy + s * 0.34f, p);
        cv.drawLine(cx - s * 0.10f, cy + s * 0.06f,
                cx - s * 0.18f, cy + s * 0.36f, p);
        p.setStyle(Paint.Style.FILL);
    }

    /** 桂枝：自 (x, y) 向右下伸展的枝 + 金桂簇
     * （小四瓣点团）+ 两三枚叶。 */
    private static void drawOsmanthusFine(Canvas cv,
            float x, float y, float len, Paint p,
            int branchC, int flowerC, int leafC) {
        if (len <= 0) {
            return;
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(len * 0.030f);
        p.setColor(withAlpha(branchC, 220));
        Path br = new Path();
        br.moveTo(x, y);
        br.quadTo(x + len * 0.5f, y + len * 0.10f,
                x + len, y + len * 0.30f);
        cv.drawPath(br, p);
        Path br2 = new Path();
        br2.moveTo(x + len * 0.42f, y + len * 0.075f);
        br2.quadTo(x + len * 0.62f, y + len * 0.20f,
                x + len * 0.80f, y + len * 0.36f);
        cv.drawPath(br2, p);
        p.setStrokeCap(Paint.Cap.BUTT);
        // 叶：三枚斜卵。
        p.setStyle(Paint.Style.FILL);
        float[][] lv = {{0.30f, 0.02f}, {0.58f, 0.16f},
                {0.86f, 0.30f}};
        for (float[] l : lv) {
            float lx = x + l[0] * len;
            float ly = y + l[1] * len;
            cv.save();
            cv.rotate(38f, lx, ly);
            p.setColor(withAlpha(leafC, 200));
            cv.drawOval(new RectF(lx - len * 0.055f,
                    ly - len * 0.020f, lx + len * 0.055f,
                    ly + len * 0.020f), p);
            cv.restore();
        }
        // 金桂簇：沿枝五团（每团 4-5 小点 + 芯）。
        float[][] cl = {{0.18f, 0.05f}, {0.40f, 0.10f},
                {0.55f, 0.22f}, {0.74f, 0.26f},
                {0.95f, 0.33f}};
        for (int ci = 0; ci < cl.length; ci++) {
            float ccx = x + cl[ci][0] * len;
            float ccy = y + cl[ci][1] * len
                    + len * 0.03f;
            float cr = len * 0.020f;
            p.setColor(withAlpha(flowerC, 235));
            for (int k = 0; k < 4; k++) {
                double a = Math.PI / 2 * k + ci;
                cv.drawCircle(ccx + (float) Math.cos(a)
                                * cr * 0.9f,
                        ccy + (float) Math.sin(a)
                                * cr * 0.9f, cr * 0.72f,
                        p);
            }
            p.setColor(withAlpha(mix(flowerC,
                    Color.WHITE, 0.4f), 235));
            cv.drawCircle(ccx, ccy, cr * 0.5f, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** 月饼：(cx, baseY) 落盘、s=径——盘 + 饼体
     * （金棕渐变）+ 沿环模印（外环线 + 内圈点纹 +
     * 中心方印）。 */
    private static void drawMooncakeFine(Canvas cv,
            float cx, float baseY, float s, Paint p) {
        if (s <= 0) {
            return;
        }
        float cy = baseY - s * 0.16f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(0xFF1A0E04, 200));
        cv.drawOval(new RectF(cx - s * 0.62f,
                baseY - s * 0.10f, cx + s * 0.62f,
                baseY + s * 0.05f), p);
        p.setShader(new LinearGradient(cx, cy - s / 2f,
                cx, cy + s / 2f,
                new int[]{0xFFE0AA58, 0xFFB57A30,
                        0xFF8A5518},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy, s / 2f, p);
        p.setShader(null);
        // 模印：外环 + 点纹圈 + 中心方印。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(s * 0.022f);
        p.setColor(withAlpha(0xFF7A4A12, 170));
        cv.drawCircle(cx, cy, s * 0.40f, p);
        cv.drawCircle(cx, cy, s * 0.30f, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(0xFF7A4A12, 150));
        for (int i = 0; i < 12; i++) {
            double a = Math.PI * 2 * i / 12;
            cv.drawCircle(cx + (float) Math.cos(a)
                            * s * 0.35f,
                    cy + (float) Math.sin(a) * s * 0.35f,
                    s * 0.016f, p);
        }
        p.setColor(withAlpha(0xFF8A5518, 190));
        cv.drawRect(cx - s * 0.11f, cy - s * 0.11f,
                cx + s * 0.11f, cy + s * 0.11f, p);
        // 顶光。
        p.setColor(withAlpha(0xFFFFFFFF, 36));
        cv.drawOval(new RectF(cx - s * 0.30f,
                cy - s * 0.42f, cx + s * 0.05f,
                cy - s * 0.18f), p);
        p.setStyle(Paint.Style.FILL);
    }

    /** 菊花：(cx, cy) 心、r 半径——两层细瓣（外
     * 层长瓣、内层短瓣）+ 花芯点团。petalC/centerC
     * 由调用方给。 */
    private static void drawChrysFine(Canvas cv,
            float cx, float cy, float r, Paint p,
            int petalC, int centerC, float rot) {
        if (r <= 0) {
            return;
        }
        p.setStyle(Paint.Style.FILL);
        int petals = 14;
        for (int ring = 0; ring < 2; ring++) {
            float rr = ring == 0 ? r : r * 0.62f;
            int n = ring == 0 ? petals : petals - 3;
            for (int i = 0; i < n; i++) {
                double a = rot + Math.PI * 2 * i / n
                        + ring * 0.22;
                float px = cx + (float) Math.cos(a)
                        * rr * 0.55f;
                float py = cy + (float) Math.sin(a)
                        * rr * 0.55f;
                cv.save();
                cv.translate(px, py);
                cv.rotate((float) Math.toDegrees(a),
                        0, 0);
                p.setColor(withAlpha(ring == 0
                        ? petalC : mix(petalC,
                                Color.WHITE, 0.22f),
                        225));
                cv.drawOval(new RectF(-rr * 0.52f,
                        -rr * 0.13f, rr * 0.52f,
                        rr * 0.13f), p);
                cv.restore();
            }
        }
        p.setColor(centerC);
        cv.drawCircle(cx, cy, r * 0.20f, p);
        p.setColor(withAlpha(mix(centerC, Color.WHITE,
                0.35f), 200));
        for (int i = 0; i < 5; i++) {
            double a = Math.PI * 2 * i / 5 + rot;
            cv.drawCircle(cx + (float) Math.cos(a)
                            * r * 0.10f,
                    cy + (float) Math.sin(a) * r * 0.10f,
                    r * 0.045f, p);
        }
    }

    /** 茱萸枝：(x, baseY) 立枝、高 h——枝干 + 红
     * 果簇（圆果 + 高光）+ 两叶。 */
    private static void drawDogwoodFine(Canvas cv,
            float x, float baseY, float h, Paint p,
            int branchC) {
        if (h <= 0) {
            return;
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(h * 0.020f);
        p.setColor(withAlpha(branchC, 215));
        Path stem = new Path();
        stem.moveTo(x, baseY);
        stem.quadTo(x + h * 0.05f, baseY - h * 0.5f,
                x + h * 0.02f, baseY - h);
        cv.drawPath(stem, p);
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
        // 叶两枚。
        float[][] lv = {{-0.10f, 0.42f}, {0.13f, 0.62f}};
        for (float[] l : lv) {
            float lx = x + l[0] * h;
            float ly = baseY - l[1] * h;
            cv.save();
            cv.rotate(l[0] < 0 ? -32f : 32f, lx, ly);
            p.setColor(withAlpha(0xFF5E7A3A, 205));
            cv.drawOval(new RectF(lx - h * 0.075f,
                    ly - h * 0.026f, lx + h * 0.075f,
                    ly + h * 0.026f), p);
            cv.restore();
        }
        // 果簇：枝顶与中段两团。
        float[][] cl = {{0.03f, 0.97f}, {0.10f, 0.78f},
                {-0.05f, 0.85f}};
        for (float[] c0 : cl) {
            float ccx = x + c0[0] * h;
            float ccy = baseY - c0[1] * h;
            float fr = h * 0.052f;
            p.setColor(0xFFC03028);
            cv.drawCircle(ccx, ccy, fr, p);
            p.setColor(withAlpha(0xFFFFFFFF, 170));
            cv.drawCircle(ccx - fr * 0.3f,
                    ccy - fr * 0.32f, fr * 0.34f, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** 圣诞树：(cx, baseY) 落地、高 h——三层波边
     * 枝层（深绿渐变 + 雪盖白边）+ 树干 + 彩球
     * （多色圆 + 高光）+ 顶星 + 树下礼物盒两只。 */
    private static void drawChristmasTree(Canvas cv,
            float cx, float baseY, float h, Paint p,
            int greenC, long tMs) {
        if (h <= 0) {
            return;
        }
        float wMax = h * 0.62f;
        // 礼物盒（先画、压在树脚后）。
        p.setStyle(Paint.Style.FILL);
        float gw = h * 0.11f;
        p.setColor(0xFFB03030);
        cv.drawRect(cx - wMax * 0.52f, baseY - gw * 0.8f,
                cx - wMax * 0.52f + gw, baseY, p);
        p.setColor(0xFF3E6EA5);
        cv.drawRect(cx + wMax * 0.30f,
                baseY - gw * 0.62f,
                cx + wMax * 0.30f + gw * 0.78f, baseY, p);
        p.setColor(withAlpha(0xFFF5C15C, 230));
        cv.drawRect(cx - wMax * 0.52f + gw * 0.42f,
                baseY - gw * 0.8f,
                cx - wMax * 0.52f + gw * 0.58f, baseY, p);
        cv.drawRect(cx + wMax * 0.30f + gw * 0.30f,
                baseY - gw * 0.62f,
                cx + wMax * 0.30f + gw * 0.44f, baseY, p);
        // 树干。
        p.setColor(0xFF4A2E18);
        cv.drawRect(cx - h * 0.022f, baseY - h * 0.09f,
                cx + h * 0.022f, baseY, p);
        // 三层枝：波边下摆的三角层。
        float[] tierBase = {0.06f, 0.34f, 0.60f};
        float[] tierTop = {0.44f, 0.68f, 0.90f};
        float[] tierW = {1.0f, 0.74f, 0.46f};
        for (int t = 0; t < 3; t++) {
            float yB = baseY - h * tierBase[t];
            float yT = baseY - h * tierTop[t];
            float halfW = wMax / 2f * tierW[t];
            Path tier = new Path();
            tier.moveTo(cx, yT);
            int seg = 7;
            for (int i = 1; i <= seg; i++) {
                float f = i / (float) seg;
                float px = cx - halfW
                        + 2 * halfW * f;
                float py = yT + (yB - yT) * f
                        + (i % 2 == 0 ? h * 0.018f
                                : -h * 0.006f);
                tier.lineTo(px, py);
            }
            tier.lineTo(cx + halfW, yB);
            tier.lineTo(cx - halfW, yB);
            tier.close();
            p.setShader(new LinearGradient(cx, yT, cx,
                    yB,
                    mix(greenC, Color.WHITE, 0.10f),
                    mix(greenC, 0xFF06160C, 0.30f),
                    Shader.TileMode.CLAMP));
            cv.drawPath(tier, p);
            p.setShader(null);
            // 雪盖：沿层底一道白波。
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(h * 0.016f);
            p.setColor(withAlpha(0xFFF2F7FB, 150));
            Path snow = new Path();
            snow.moveTo(cx - halfW * 0.94f,
                    yB - h * 0.012f);
            for (int i = 1; i <= 6; i++) {
                float f = i / 6f;
                snow.lineTo(cx - halfW * 0.94f
                                + 2 * halfW * 0.94f * f,
                        yB - h * 0.012f
                                + (i % 2 == 0
                                        ? h * 0.012f
                                        : -h * 0.004f));
            }
            cv.drawPath(snow, p);
            p.setStyle(Paint.Style.FILL);
        }
        // 彩球（定籽落在树冠内）+ 微光闪。
        int[] ornC = {0xFFE0402E, 0xFFF5C15C,
                0xFF5C9AE0, 0xFFF2F2F2, 0xFFE88AC0};
        for (int i = 0; i < 11; i++) {
            float f = (i * 0.61803f) % 1f;
            float fy = 0.16f + ((i * 0.75488f) % 1f)
                    * 0.66f;
            float maxHalf = wMax / 2f
                    * (fy < 0.40f ? 0.94f
                            : fy < 0.66f ? 0.68f : 0.40f);
            float ox = (f * 2f - 1f) * maxHalf * 0.82f;
            float ocx = cx + ox;
            float ocy = baseY - h * fy;
            float or2 = h * 0.020f;
            double ph = tMs / 1700.0 + i * 1.93;
            int glow = (int) (26 + 22 * (0.5 + 0.5
                    * Math.sin(ph)));
            p.setColor(withAlpha(ornC[i % ornC.length],
                    glow));
            cv.drawCircle(ocx, ocy, or2 * 2.1f, p);
            p.setColor(ornC[i % ornC.length]);
            cv.drawCircle(ocx, ocy, or2, p);
            p.setColor(withAlpha(0xFFFFFFFF, 180));
            cv.drawCircle(ocx - or2 * 0.3f,
                    ocy - or2 * 0.32f, or2 * 0.34f, p);
        }
        // 顶星：四角星光形。
        float sx = cx;
        float sy = baseY - h * 0.955f;
        float sr = h * 0.045f;
        p.setColor(0xFFF5C15C);
        Path star = new Path();
        star.moveTo(sx, sy - sr);
        star.lineTo(sx + sr * 0.26f, sy - sr * 0.26f);
        star.lineTo(sx + sr, sy);
        star.lineTo(sx + sr * 0.26f, sy + sr * 0.26f);
        star.lineTo(sx, sy + sr);
        star.lineTo(sx - sr * 0.26f, sy + sr * 0.26f);
        star.lineTo(sx - sr, sy);
        star.lineTo(sx - sr * 0.26f, sy - sr * 0.26f);
        star.close();
        cv.drawPath(star, p);
        p.setStyle(Paint.Style.FILL);
    }

    /** 七夕史诗皮「鹊桥星渡」（v1130 重设，预览
     * 定版）：深靛星空底，银河自左下向右上斜成
     * 光带、星尘在带内缓流，鹊桥弧居中（虚点弧
     * + 鹊影），牛郎织女两颗亮星隔河相望；每约
     * 12 秒一颗流星划过、一只鹊影掠过桥弧。 */
    /** 七夕分段（v1133）：A=步1 星空底；D1=
     * 步2 星野闪烁；B=步3 银河光带本体（静态
     * 大幅渐变，原逐帧重建是本款渲染峰值的主
     * 项，进基底后每帧只贴图）；D2=步3 带内星
     * 尘 + 步4 鹊桥 + 步5 双亮星 + 步6 流星/
     * 鹊影。步序与整幅一致。 */
    static void drawQixiScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs, int seg) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int save = refClip(cv, b, radiusPx);
        // 1) 深靛星空底。[SEG_A]
        if (seg == SEG_FULL || seg == SEG_A) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(b.left,
                b.top, b.left, b.bottom,
                skin.sceneTop, skin.sceneBottom,
                Shader.TileMode.CLAMP));
        cv.drawRect(b, p);
        p.setShader(null);
        }
        // 2) 星野（全幅定籽、白/淡紫两色、分层
        // 闪烁）。[SEG_D1]
        if (seg == SEG_FULL || seg == SEG_D1) {
        int[] starC = {0xFFFFFFFF, 0xFFDCD6FF,
                0xFFBDB4F2};
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 26; i++) {
            float fx = ((i * 0.75488f + 0.031f)
                    % 1f);
            float fy = ((i * 0.61803f + 0.017f)
                    % 1f);
            float tw = 0.55f + 0.45f
                    * (float) Math.sin(tMs / 2300.0
                            + i * 1.71f);
            float r = (1.1f + (i % 3) * 0.35f)
                    * density;
            p.setColor(withAlpha(starC[i % 3],
                    Math.round(200 * tw)));
            cv.drawCircle(b.left + fx * w,
                    b.top + fy * h, r, p);
        }
        }
        // 3) 银河光带：绕带心旋 -31°（带本体
        // [SEG_B]），带内星尘沿带缓流（9 秒往
        // 复，[SEG_D2]，与步 4/5/6 同段、段内
        // 步序不变）。
        if (seg == SEG_FULL || seg == SEG_B) {
        int saveM = cv.save();
        cv.translate(b.left + w * 0.5f,
                b.top + h * 0.42f);
        cv.rotate(-31f);
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(0,
                -h * 0.145f, 0, h * 0.145f,
                new int[]{0x00A096F0, 0x57A096F0,
                        0x85EBE6FF, 0x57A096F0,
                        0x00A096F0},
                new float[]{0f, 0.32f, 0.5f, 0.68f,
                        1f},
                Shader.TileMode.CLAMP));
        cv.drawRect(-w, -h * 0.145f, w,
                h * 0.145f, p);
        p.setShader(null);
        cv.restoreToCount(saveM);
        }
        if (seg == SEG_FULL || seg == SEG_D2) {
        int saveM = cv.save();
        cv.translate(b.left + w * 0.5f,
                b.top + h * 0.42f);
        cv.rotate(-31f);
        p.setStyle(Paint.Style.FILL);
        float drift = (float) Math.sin(
                tMs * 2 * Math.PI / 18000.0)
                * 12f * density;
        for (int i = 0; i < 9; i++) {
            float fx = -w * 0.85f
                    + (i * 0.61803f % 1f) * w * 1.7f
                    + drift;
            float fy = ((i * 0.75488f % 1f) - 0.5f)
                    * h * 0.17f;
            float r = (1.2f + (i % 3) * 0.3f)
                    * density;
            p.setColor(withAlpha(0xFFFFFFFF,
                    140 + (i % 4) * 26));
            cv.drawCircle(fx, fy, r, p);
        }
        cv.restoreToCount(saveM);
        // 4) 鹊桥弧：虚点弧 + 四只鹊影沿弧栖立。
        Path bridge = new Path();
        bridge.moveTo(b.left + w * 0.099f,
                b.top + h * 0.568f);
        bridge.quadTo(b.left + w * 0.50f,
                b.top + h * 0.393f, b.left + w * 0.90f,
                b.top + h * 0.533f);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3f * density);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(withAlpha(0xFFEDEAFF, 225));
        p.setPathEffect(new android.graphics
                .DashPathEffect(new float[]{0.5f,
                        8f * density}, 0));
        cv.drawPath(bridge, p);
        p.setPathEffect(null);
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
        float[] bt = {0.20f, 0.42f, 0.65f, 0.85f};
        for (float t : bt) {
            float[] pt = quadPoint(w * 0.099f,
                    h * 0.568f, w * 0.50f, h * 0.393f,
                    w * 0.90f, h * 0.533f, t);
            drawMagpieFine(cv, b.left + pt[0],
                    b.top + pt[1] - 4f * density,
                    13f * density, p, 0xFFEDEAFF, 235,
                    0f);
        }
        // 5) 两颗亮星隔河相望（四角星芒 + 光晕、
        // 3.6 秒错峰闪烁）。
        float tw1 = 0.7f + 0.3f * (float) Math.sin(
                tMs / 1800.0);
        float tw2 = 0.7f + 0.3f * (float) Math.sin(
                tMs / 1800.0 + 1.8f);
        drawFxGlow(cv, b.left + w * 0.118f,
                b.top + h * 0.77f, 26f * density,
                0xFFFFF0C8, Math.round(70 * tw1), p);
        drawStar4(cv, b.left + w * 0.118f,
                b.top + h * 0.77f, 8f * density,
                0xFFFFF6DE, Math.round(255 * tw1),
                p);
        drawFxGlow(cv, b.left + w * 0.868f,
                b.top + h * 0.202f, 26f * density,
                0xFFFFF0C8, Math.round(70 * tw2), p);
        drawStar4(cv, b.left + w * 0.868f,
                b.top + h * 0.202f, 8f * density,
                0xFFFFF6DE, Math.round(255 * tw2),
                p);
        // 6) 12 秒节律：流星划过（相位 .84 起）+
        // 鹊影掠桥（相位 .40–.82）。
        float ph = (tMs % 12000L) / 12000f;
        if (ph > 0.84f) {
            float q = (ph - 0.84f) / 0.16f;
            float hx = b.left + w * (0.93f
                    - 0.55f * q);
            float hy = b.top + h * (0.10f
                    + 0.20f * q);
            int a = Math.round(255
                    * (float) Math.sin(Math.PI * q));
            if (a > 4) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2f * density);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setShader(new LinearGradient(hx,
                        hy, hx + w * 0.19f,
                        hy - h * 0.118f,
                        withAlpha(0xFFFFFFFF, a),
                        withAlpha(0xFFFFFFFF, 0),
                        Shader.TileMode.CLAMP));
                cv.drawLine(hx, hy, hx + w * 0.19f,
                        hy - h * 0.118f, p);
                p.setShader(null);
                p.setStrokeCap(Paint.Cap.BUTT);
                p.setStyle(Paint.Style.FILL);
            }
        }
        if (ph > 0.40f && ph < 0.82f) {
            float q = (ph - 0.40f) / 0.42f;
            float mx = b.left + w * (0.11f
                    + 0.64f * q);
            float my = b.top + h * (0.55f
                    - 0.15f * q);
            int a = Math.round(242
                    * (float) Math.sin(Math.PI
                            * Math.min(q * 1.15f,
                                    1f)));
            if (a > 4) {
                drawMagpieFine(cv, mx, my,
                        30f * density, p, 0xFF0E0E28,
                        a, (float) Math.sin(
                                tMs / 90.0));
            }
        }
        }
        cv.restoreToCount(save);
    }

    /** 二次贝塞尔点（七夕鹊桥栖鹊定位用）。 */
    private static float[] quadPoint(float x0,
            float y0, float cx, float cy, float x1,
            float y1, float t) {
        float u = 1f - t;
        return new float[]{
                u * u * x0 + 2 * u * t * cx
                        + t * t * x1,
                u * u * y0 + 2 * u * t * cy
                        + t * t * y1};
    }


    /** 中秋史诗皮「月宫桂影」（v1130 重设，预览
     * 定版）：深蓝夜底，一轮巨月独占右上三分之
     * 一（月晕以 11 秒极慢周期呼吸涨缩、月面淡
     * 环形山纹），月中玉兔影偶尔动一下耳朵，桂
     * 枝自左缘横斜、桂瓣零星飘落，月光在底部成
     * 池。构图只服从这一轮月亮。 */
    /** 中秋分段（v1133）：A=步1 夜底；D1=
     * 步2 月晕呼吸环；B=步2 月盘光晕+月盘+
     * 环形山（静态大渐变盘，进基底）；D2=步
     * 3 玉兔 + 步4 桂枝 + 步5 桂瓣 + 步6 月
     * 光池。步序与整幅一致。 */
    static void drawZhongqiuScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs, int seg) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int save = refClip(cv, b, radiusPx);
        // 1) 深蓝夜底。[SEG_A]
        if (seg == SEG_FULL || seg == SEG_A) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(b.left,
                b.top, b.left, b.bottom,
                skin.sceneTop, skin.sceneBottom,
                Shader.TileMode.CLAMP));
        cv.drawRect(b, p);
        p.setShader(null);
        }
        // 2) 月晕呼吸环（11 秒、涨缩 .94–1.07，
        // [SEG_D1]）+ 巨月盘（右上、径向偏芯渐
        // 变 + 环形山，[SEG_B]）。
        float mx = b.left + w * 0.885f;
        float my = b.top + h * 0.08f;
        float mr = w * 0.3125f;
        if (seg == SEG_FULL || seg == SEG_D1) {
        p.setStyle(Paint.Style.FILL);
        float breath = 0.5f + 0.5f
                * (float) Math.sin(
                        tMs * 2 * Math.PI / 11000.0);
        float haloR = mr * 1.39f
                * (0.94f + 0.13f * breath);
        p.setShader(new android.graphics.RadialGradient(mx, my,
                haloR, new int[]{0x00F7E7BE,
                        0x00F7E7BE, withAlpha(
                                0xFFF7E7BE,
                                Math.round(23
                                        + 18 * breath)),
                        0x00F7E7BE, 0x00F7E7BE},
                new float[]{0f, 0.52f, 0.66f, 0.78f,
                        1f},
                Shader.TileMode.CLAMP));
        cv.drawCircle(mx, my, haloR, p);
        p.setShader(null);
        }
        if (seg == SEG_FULL || seg == SEG_B) {
        p.setStyle(Paint.Style.FILL);
        drawFxGlow(cv, mx, my, mr * 1.55f,
                0xFFF7E7BE, 46, p);
        p.setShader(new android.graphics.RadialGradient(
                mx - mr * 0.24f, my - mr * 0.28f,
                mr * 1.18f,
                new int[]{0xFFFFF9E4, 0xFFF7E7BE,
                        0xFFE4CD96},
                new float[]{0f, 0.58f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawCircle(mx, my, mr, p);
        p.setShader(null);
        float[][] craters = {{0.34f, 0.58f, 0.18f},
                {0.56f, 0.34f, 0.12f},
                {0.24f, 0.30f, 0.09f},
                {0.64f, 0.66f, 0.14f}};
        p.setStyle(Paint.Style.FILL);
        for (float[] cr : craters) {
            p.setColor(withAlpha(0xFFC4A86E, 82));
            cv.drawCircle(mx + (cr[0] - 0.5f)
                            * 2f * mr * 0.82f,
                    my + (cr[1] - 0.5f) * 2f * mr
                            * 0.82f,
                    mr * cr[2], p);
        }
        }
        // 3) 玉兔影：月下剪影（ alpha 半），一耳
        // 以 7 秒周期偶尔抖动。[SEG_D2，与步
        // 4/5/6 同段]
        if (seg == SEG_FULL || seg == SEG_D2) {
        p.setStyle(Paint.Style.FILL);
        float rs = (w * 0.184f) / 56f;
        int saveR = cv.save();
        cv.translate(b.left + w * 0.704f,
                b.top + h * 0.125f);
        cv.scale(rs, rs);
        p.setColor(withAlpha(0xFF8A6F3E, 128));
        float rph = (tMs % 7000L) / 7000f;
        float earAng = 0f;
        if (rph > 0.78f && rph < 0.84f) {
            earAng = -13f * (float) Math.sin(
                    (rph - 0.78f) / 0.06f * Math.PI);
        } else if (rph >= 0.84f && rph < 0.90f) {
            earAng = 5f * (float) Math.sin(
                    (rph - 0.84f) / 0.06f * Math.PI);
        }
        int saveE = cv.save();
        cv.translate(41, 27);
        cv.rotate(earAng);
        cv.translate(-41, -27);
        Path ear1 = new Path();
        ear1.moveTo(36, 26);
        ear1.quadTo(42, 4, 50, 2);
        ear1.quadTo(53, 16, 44, 28);
        ear1.close();
        cv.drawPath(ear1, p);
        cv.restoreToCount(saveE);
        Path ear2 = new Path();
        ear2.moveTo(30, 28);
        ear2.quadTo(30, 8, 36, 4);
        ear2.quadTo(41, 17, 35, 30);
        ear2.close();
        cv.drawPath(ear2, p);
        cv.drawOval(new RectF(7, 31, 45, 61), p);
        cv.drawCircle(38, 32, 10, p);
        cv.drawOval(new RectF(1, 53, 23, 63), p);
        cv.restoreToCount(saveR);
        // 4) 桂枝：左缘横斜入画（枝 + 叶 + 金花）。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(0xFF3A2C1A);
        p.setStrokeWidth(6f * density);
        Path br1 = new Path();
        br1.moveTo(b.left - w * 0.02f,
                b.top + h * 0.28f);
        br1.quadTo(b.left + w * 0.23f,
                b.top + h * 0.21f, b.left + w * 0.49f,
                b.top + h * 0.32f);
        cv.drawPath(br1, p);
        p.setStrokeWidth(3.6f * density);
        Path br2 = new Path();
        br2.moveTo(b.left + w * 0.17f,
                b.top + h * 0.245f);
        br2.quadTo(b.left + w * 0.25f,
                b.top + h * 0.29f, b.left + w * 0.34f,
                b.top + h * 0.305f);
        cv.drawPath(br2, p);
        Path br3 = new Path();
        br3.moveTo(b.left + w * 0.32f,
                b.top + h * 0.255f);
        br3.quadTo(b.left + w * 0.38f,
                b.top + h * 0.30f, b.left + w * 0.46f,
                b.top + h * 0.315f);
        cv.drawPath(br3, p);
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
        float[][] gleaf = {{0.158f, 0.225f, -24f},
                {0.303f, 0.24f, -12f},
                {0.434f, 0.295f, 10f},
                {0.23f, 0.275f, 18f}};
        for (float[] gl : gleaf) {
            drawPetalShape(cv, b.left + w * gl[0],
                    b.top + h * gl[1], 26f * density,
                    12f * density, gl[2] + 90f,
                    0xFF4A5E3A, 255, p);
        }
        float[][] gfl = {{0.19f, 0.245f},
                {0.276f, 0.265f}, {0.368f, 0.30f},
                {0.46f, 0.325f}, {0.13f, 0.265f}};
        p.setColor(0xFFF2D98C);
        for (float[] gf : gfl) {
            cv.drawCircle(b.left + w * gf[0],
                    b.top + h * gf[1],
                    3.2f * density, p);
        }
        // 5) 桂瓣零星飘落（景内两瓣、慢）。
        float[][] pet = {{0.23f, 0.29f, 13f, -56f,
                13000f, 0f}, {0.43f, 0.23f, 16f,
                -38f, 16000f, 7000f}};
        for (float[] pt : pet) {
            float ph = ((tMs + (long) pt[5])
                    % (long) pt[4]) / pt[4];
            float a = ph < 0.12f ? ph / 0.12f
                    : (ph > 0.9f ? (1f - ph) / 0.1f
                            : 1f);
            if (a <= 0.02f) {
                continue;
            }
            float px = b.left + w * pt[0]
                    + pt[3] * density * ph;
            float py = b.top + h * pt[1]
                    + ph * h * 0.64f;
            drawPetalShape(cv, px, py,
                    pt[2] * density * 0.8f,
                    pt[2] * density * 0.55f,
                    ph * 300f, 0xFFF2D98C,
                    Math.round(217 * a), p);
        }
        // 6) 月光池：底部中央一汪软光。
        drawFxGlow(cv, b.left + w * 0.5f,
                b.bottom - h * 0.03f, w * 0.36f,
                0xFFF7E7BE, 64, p);
        }
        cv.restoreToCount(save);
    }


    /** 重阳史诗皮「菊篱登高」（v1130 重设，预览
     * 定版）：暮秋暖褐底，三层山脊剪影由近及远
     * 退向深处，雁影横掠远山上方，菊丛压住下两
     * 角、茱萸红果点缀，菊瓣被秋风成阵吹过（阵
     * 发、阵间有停顿）。纵深是骨架。 */
    /** 重阳分段（v1133）：A=步1 暖褐底；D1=
     * 步2 雁阵；B=步3 三层山脊；D2=步4 菊瓣
     * 风阵 + 步5 菊丛茱萸。步序与整幅一致。 */
    static void drawChongyangScene(Canvas cv,
            Rect b, float radiusPx, Skin skin,
            float density, Paint p, long tMs,
            int seg) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int save = refClip(cv, b, radiusPx);
        // 1) 暮秋暖褐底。[SEG_A]
        if (seg == SEG_FULL || seg == SEG_A) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(b.left,
                b.top, b.left, b.bottom,
                skin.sceneTop, skin.sceneBottom,
                Shader.TileMode.CLAMP));
        cv.drawRect(b, p);
        p.setShader(null);
        }
        // 2) 雁阵横掠：26 秒一趟，自右向左。
        // [SEG_D1]
        if (seg == SEG_FULL || seg == SEG_D1) {
        float gph = (tMs % 26000L) / 26000f;
        float gx = b.left + w * (1.08f
                - 1.64f * gph);
        float gy = b.top + h * 0.125f;
        float gs = (w * 0.49f) / 150f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.6f * density);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(withAlpha(0xFF1E1208, 217));
        float[][] geese = {{4, 22, 30}, {46, 10, 26},
                {84, 26, 26}, {116, 12, 24}};
        for (float[] g : geese) {
            float x0 = gx + g[0] * gs;
            float y0 = gy + (g[1] - 22) * gs;
            float s = g[2] * gs;
            Path gp = new Path();
            gp.moveTo(x0, y0);
            gp.quadTo(x0 + s * 0.27f,
                    y0 - s * 0.30f, x0 + s * 0.5f, y0);
            gp.quadTo(x0 + s * 0.73f,
                    y0 - s * 0.30f, x0 + s, y0);
            cv.drawPath(gp, p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
        }
        // 3) 三层山脊（远 → 近、色渐深）。[SEG_B]
        if (seg == SEG_FULL || seg == SEG_B) {
        p.setStyle(Paint.Style.FILL);
        Path far = new Path();
        far.moveTo(b.left, b.bottom);
        far.lineTo(b.left, b.bottom - h * 0.272f);
        far.quadTo(b.left + w * 0.197f,
                b.bottom - h * 0.409f,
                b.left + w * 0.395f,
                b.bottom - h * 0.350f);
        far.quadTo(b.left + w * 0.605f,
                b.bottom - h * 0.291f, b.right,
                b.bottom - h * 0.455f);
        far.lineTo(b.right, b.bottom);
        far.close();
        p.setColor(withAlpha(0xFF4A2E16, 184));
        cv.drawPath(far, p);
        Path mid = new Path();
        mid.moveTo(b.left, b.bottom);
        mid.lineTo(b.left, b.bottom - h * 0.179f);
        mid.quadTo(b.left + w * 0.25f,
                b.bottom - h * 0.315f,
                b.left + w * 0.493f,
                b.bottom - h * 0.249f);
        mid.quadTo(b.left + w * 0.74f,
                b.bottom - h * 0.183f, b.right,
                b.bottom - h * 0.339f);
        mid.lineTo(b.right, b.bottom);
        mid.close();
        p.setColor(withAlpha(0xFF38200E, 224));
        cv.drawPath(mid, p);
        Path near = new Path();
        near.moveTo(b.left, b.bottom);
        near.lineTo(b.left, b.bottom - h * 0.074f);
        near.quadTo(b.left + w * 0.296f,
                b.bottom - h * 0.191f,
                b.left + w * 0.592f,
                b.bottom - h * 0.132f);
        near.quadTo(b.left + w * 0.888f,
                b.bottom - h * 0.074f, b.right,
                b.bottom - h * 0.198f);
        near.lineTo(b.right, b.bottom);
        near.close();
        p.setColor(0xFF241305);
        cv.drawPath(near, p);
        }
        // 4) 菊瓣风阵（景内三瓣）：9 秒一阵，阵
        // 前 1/3 静默，瓣自右向左下斜飞。[SEG_D2，
        // 与步 5 同段]
        if (seg == SEG_FULL || seg == SEG_D2) {
        float[][] gusts = {{0.29f, 0f, 0xFFF5B942},
                {0.38f, 1400f, 0xFFE8833A},
                {0.47f, 2600f, 0xFFF5B942}};
        for (float[] gu : gusts) {
            float ph = ((tMs + (long) gu[1])
                    % 9000L) / 9000f;
            if (ph <= 0.34f) {
                continue;
            }
            float q = (ph - 0.34f) / 0.66f;
            float a = q < 0.19f ? q / 0.19f
                    : (q > 0.67f
                            ? 1f - (q - 0.67f) / 0.33f
                            : 1f);
            if (a <= 0.02f) {
                continue;
            }
            float px = b.right - 8f * density
                    - q * w * 0.88f;
            float py = b.top + h * gu[0]
                    + q * h * 0.23f;
            drawPetalShape(cv, px, py,
                    12.5f * density, 9f * density,
                    q * 340f, (int) gu[2],
                    Math.round(230 * a), p);
        }
        // 5) 菊丛压角（下两角各大小两朵、轻晃）
        // + 茱萸红果点缀。
        float sway = 1.6f * (float) Math.sin(
                tMs * 2 * Math.PI / 6000.0);
        drawMumHead(cv, b.left + 34f * density,
                b.bottom - 52f * density,
                26f * density, p, sway);
        drawMumHead(cv, b.left + 74f * density,
                b.bottom - 32f * density,
                18f * density, p, -sway * 0.8f);
        drawMumHead(cv, b.right - 36f * density,
                b.bottom - 60f * density,
                26f * density, p, -sway);
        drawMumHead(cv, b.right - 78f * density,
                b.bottom - 34f * density,
                18f * density, p, sway * 0.8f);
        p.setStyle(Paint.Style.FILL);
        float[][] dog = {{38f, 96f, 0xFFC23E2A},
                {52f, 86f, 0xFFD94F30}};
        for (float[] d : dog) {
            p.setColor((int) d[2]);
            cv.drawCircle(b.left + d[0] * density,
                    b.bottom - d[1] * density,
                    6.5f * density, p);
            cv.drawCircle(b.right - (d[0] + 6f)
                            * density,
                    b.bottom - (d[1] + 8f) * density,
                    6.5f * density, p);
        }
        }
        cv.restoreToCount(save);
    }


    /** 松树剪影（圣诞近松层）：三层三角冠 +
     * 短干，(cx, baseY) 落地、高 hgt、宽 wid。 */
    private static void drawPineSilhouette(Canvas cv,
            float cx, float baseY, float hgt,
            float wid, Paint p) {
        if (hgt <= 0) {
            return;
        }
        p.setStyle(Paint.Style.FILL);
        cv.drawRect(cx - wid * 0.03f,
                baseY - hgt * 0.10f, cx + wid * 0.03f,
                baseY, p);
        float[][] tiers = {{0.06f, 0.55f, 0.50f},
                {0.34f, 0.78f, 0.38f},
                {0.60f, 1.00f, 0.26f}};
        for (float[] t : tiers) {
            Path tri = new Path();
            tri.moveTo(cx, baseY - hgt * t[1]);
            tri.lineTo(cx - wid * t[2],
                    baseY - hgt * t[0]);
            tri.lineTo(cx + wid * t[2],
                    baseY - hgt * t[0]);
            tri.close();
            cv.drawPath(tri, p);
        }
    }

    /** 圣诞史诗皮「雪夜松林」（v1147 升格，预
     * 览合同定版）：深松绿夜底（#0C231A→
     * #173D2A），层叠松林剪影、松枝积雪，右
     * 下小木屋暖光窗 + 烟囱飘烟，彩球灯串只
     * 点缀边框与枝梢，天顶极光微光缓动。与节
     * 气「大雪」中式雪景区分：西洋松塔 + 彩
     * 球挂饰 + 极光。分段：A=夜底+疏星+远
     * 松层；D1=极光缓移明灭；B=近松层+木
     * 屋（基底位图）；D2=窗光呼吸+灯串轮
     * 替+炊烟+景内落雪。 */
    static void drawChristmasScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs, int seg) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int save = refClip(cv, b, radiusPx);
        // 1) 松绿夜底 + 疏星 + 远松层。[SEG_A]
        if (seg == SEG_FULL || seg == SEG_A) {
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(b.left,
                    b.top, b.left, b.bottom,
                    skin.sceneTop, skin.sceneBottom,
                    Shader.TileMode.CLAMP));
            cv.drawRect(b, p);
            p.setShader(null);
            p.setColor(withAlpha(0xFFF2F7EE, 150));
            for (int i = 0; i < 16; i++) {
                float fx = ((i * 0.75488f + 0.021f)
                        % 1f);
                float fy = ((i * 0.61803f + 0.017f)
                        % 1f) * 0.4f;
                cv.drawCircle(b.left + fx * w,
                        b.top + fy * h,
                        (0.9f + (i % 3) * 0.3f)
                                * density, p);
            }
            // 远松层：齿状松冠线。
            Path far = new Path();
            far.moveTo(b.left, b.bottom);
            far.lineTo(b.left, b.top + h * 0.60f);
            for (int i = 0; i < 18; i++) {
                float fx = i / 18f;
                float peak = b.top + h * (0.545f
                        + ((i * 0.61803f) % 1f)
                                * 0.05f);
                far.lineTo(b.left + (fx + 0.5f / 18f)
                        * w, peak);
                far.lineTo(b.left + (fx + 1f / 18f)
                        * w, b.top + h * 0.615f);
            }
            far.lineTo(b.right, b.bottom);
            far.close();
            p.setColor(0xFF0A1F16);
            cv.drawPath(far, p);
        }
        // 2) 极光带：天顶两道微光（横移+明灭）。
        // [SEG_D1]
        if (seg == SEG_FULL || seg == SEG_D1) {
            p.setStyle(Paint.Style.FILL);
            for (int band = 0; band < 2; band++) {
                float shift = (float) Math.sin(
                        tMs / (9000.0 + band * 3500.0)
                                + band * 2f) * w * 0.05f;
                float cy = b.top + h * (0.06f
                        + band * 0.055f);
                int a = Math.round(26 + 14
                        * (float) Math.sin(
                                tMs / 5200.0
                                        + band * 1.7f));
                Path aur = new Path();
                aur.moveTo(b.left - w * 0.05f,
                        cy + h * 0.03f);
                aur.quadTo(b.left + w * 0.30f + shift,
                        cy - h * 0.035f,
                        b.left + w * 0.62f + shift,
                        cy + h * 0.01f);
                aur.quadTo(b.left + w * 0.85f + shift,
                        cy + h * 0.045f,
                        b.right + w * 0.05f,
                        cy - h * 0.01f);
                aur.lineTo(b.right + w * 0.05f,
                        cy + h * 0.075f);
                aur.quadTo(b.left + w * 0.60f + shift,
                        cy + h * 0.10f,
                        b.left + w * 0.28f + shift,
                        cy + h * 0.075f);
                aur.quadTo(b.left + w * 0.05f + shift,
                        cy + h * 0.06f,
                        b.left - w * 0.05f,
                        cy + h * 0.03f);
                aur.close();
                p.setColor(withAlpha(band == 0
                        ? 0xFF5EEAD4 : 0xFF86EFAC, a));
                cv.drawPath(aur, p);
            }
        }
        // 3) 近松层 + 雪原 + 木屋（静态）。[SEG_B]
        if (seg == SEG_FULL || seg == SEG_B) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF06170F);
            drawPineSilhouette(cv, b.left + w * 0.10f,
                    b.bottom, h * 0.52f, w * 0.30f, p);
            drawPineSilhouette(cv, b.left + w * 0.32f,
                    b.bottom, h * 0.40f, w * 0.24f, p);
            p.setColor(0xFF06170F);
            drawPineSilhouette(cv, b.right - w * 0.03f,
                    b.bottom, h * 0.34f, w * 0.20f, p);
            // 雪原地带（底缘浅带）。
            p.setColor(mix(skin.sceneBottom,
                    Color.WHITE, 0.42f));
            Path snow = new Path();
            snow.moveTo(b.left, b.bottom);
            snow.lineTo(b.left, b.top + h * 0.93f);
            snow.quadTo(b.left + w * 0.3f,
                    b.top + h * 0.905f, b.left + w * 0.6f,
                    b.top + h * 0.935f);
            snow.quadTo(b.left + w * 0.85f,
                    b.top + h * 0.955f, b.right,
                    b.top + h * 0.925f);
            snow.lineTo(b.right, b.bottom);
            snow.close();
            cv.drawPath(snow, p);
            // 木屋（右下）：墙 + 雪顶 + 烟囱。
            float cw = w * 0.20f;
            float ch = h * 0.15f;
            float cx0 = b.right - w * 0.31f;
            float cy0 = b.bottom - h * 0.055f - ch;
            p.setColor(0xFF2A1A0E);
            cv.drawRect(cx0, cy0, cx0 + cw,
                    cy0 + ch, p);
            Path roof = new Path();
            roof.moveTo(cx0 - cw * 0.10f, cy0);
            roof.lineTo(cx0 + cw * 0.5f,
                    cy0 - ch * 0.52f);
            roof.lineTo(cx0 + cw * 1.10f, cy0);
            roof.close();
            p.setColor(0xFF1A0E06);
            cv.drawPath(roof, p);
            p.setColor(withAlpha(0xFFF7F1E3, 235));
            Path cap = new Path();
            cap.moveTo(cx0 - cw * 0.10f, cy0);
            cap.lineTo(cx0 + cw * 0.5f,
                    cy0 - ch * 0.52f);
            cap.lineTo(cx0 + cw * 1.10f, cy0);
            cap.lineTo(cx0 + cw * 1.02f,
                    cy0 - ch * 0.10f);
            cap.lineTo(cx0 + cw * 0.5f,
                    cy0 - ch * 0.40f);
            cap.lineTo(cx0 - cw * 0.02f,
                    cy0 - ch * 0.10f);
            cap.close();
            cv.drawPath(cap, p);
            p.setColor(0xFF1A0E06);
            cv.drawRect(cx0 + cw * 0.72f,
                    cy0 - ch * 0.62f, cx0 + cw * 0.86f,
                    cy0 - ch * 0.18f, p);
        }
        // 4) 窗光呼吸 + 灯串轮替 + 炊烟 + 落雪。
        // [SEG_D2]
        if (seg == SEG_FULL || seg == SEG_D2) {
            float cw = w * 0.20f;
            float ch = h * 0.15f;
            float cx0 = b.right - w * 0.31f;
            float cy0 = b.bottom - h * 0.055f - ch;
            float brt = 0.72f + 0.28f
                    * (float) Math.sin(tMs / 2400.0);
            drawFxGlow(cv, cx0 + cw * 0.34f,
                    cy0 + ch * 0.52f, cw * 0.42f,
                    0xFFFFB45E, Math.round(52 * brt), p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(withAlpha(0xFFFFC46B,
                    Math.round(200 + 55 * brt)));
            cv.drawRect(cx0 + cw * 0.22f,
                    cy0 + ch * 0.34f, cx0 + cw * 0.46f,
                    cy0 + ch * 0.70f, p);
            p.setColor(withAlpha(0xFF2A1A0E, 220));
            cv.drawRect(cx0 + cw * 0.325f,
                    cy0 + ch * 0.34f, cx0 + cw * 0.345f,
                    cy0 + ch * 0.70f, p);
            cv.drawRect(cx0 + cw * 0.22f,
                    cy0 + ch * 0.505f, cx0 + cw * 0.46f,
                    cy0 + ch * 0.525f, p);
            // 灯串：左松冠沿点光轮替明灭。
            int[] lc = {0xFFF28B6B, 0xFFFFD98A,
                    0xFF9AD4FF, 0xFFB4F0A0};
            p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < 9; i++) {
                float fx = 0.03f + i * 0.045f;
                float fy = 0.60f + (i % 3) * 0.075f
                        + (float) Math.sin(i * 1.7f)
                                * 0.012f;
                float on = 0.5f + 0.5f
                        * (float) Math.sin(
                                tMs / 1100.0 + i * 1.93f);
                p.setColor(withAlpha(lc[i % 4],
                        Math.round(90 + 150 * on)));
                cv.drawCircle(b.left + fx * w,
                        b.top + fy * h, 1.7f * density,
                        p);
            }
            // 炊烟：两团软圆缓升淡出。
            for (int i = 0; i < 2; i++) {
                float ph = ((tMs + i * 2600L)
                        % 5200L) / 5200f;
                float sx = cx0 + cw * 0.79f
                        + ph * w * 0.03f;
                float sy = cy0 - ch * 0.62f
                        - ph * h * 0.09f;
                drawFxGlow(cv, sx, sy,
                        cw * (0.10f + ph * 0.16f),
                        0xFFF2F7EE,
                        Math.round(46 * (1f - ph)), p);
            }
            // 景内落雪（细点层；覆盖层另有六角
            // 雪片漫卡面）。
            p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < 14; i++) {
                float seed = (i * 0.75488f + 0.09f)
                        % 1f;
                float fall = (seed + tMs * 0.000009f
                        * (1 + i % 3)) % 1f;
                float xx = ((i * 0.61803f + 0.02f)
                        % 1f) + (float) Math.sin(
                                tMs / 2800.0 + i * 1.3f)
                                        * 0.01f;
                p.setColor(withAlpha(0xFFF2F7EE,
                        Math.round(110 + 70
                                * (float) Math.sin(
                                        Math.PI * fall))));
                cv.drawCircle(b.left + xx * w,
                        b.top + fall * h,
                        (1.0f + (i % 3) * 0.4f)
                                * density, p);
            }
        }
        cv.restoreToCount(save);
        p.setStyle(Paint.Style.FILL);
    }

    /** 齿轮日：(cx, cy) 心、r 外径——齿环（旋转
     * rot）+ 盘面渐变 + 内圈。 */
    private static void drawGearSunFine(Canvas cv,
            float cx, float cy, float r, Paint p,
            int color, float rot) {
        if (r <= 0) {
            return;
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(color, 44));
        cv.drawCircle(cx, cy, r * 1.9f, p);
        p.setColor(withAlpha(color, 66));
        cv.drawCircle(cx, cy, r * 1.4f, p);
        cv.save();
        cv.translate(cx, cy);
        cv.rotate(rot);
        p.setColor(mix(color, 0xFF7A4A10, 0.20f));
        int teeth = 12;
        for (int i = 0; i < teeth; i++) {
            cv.save();
            cv.rotate(360f * i / teeth);
            cv.drawRect(-r * 0.13f, -r * 1.12f,
                    r * 0.13f, -r * 0.78f, p);
            cv.restore();
        }
        cv.restore();
        p.setShader(new LinearGradient(cx, cy - r, cx,
                cy + r,
                new int[]{mix(color, Color.WHITE, 0.30f),
                        color,
                        mix(color, 0xFF7A4A10, 0.25f)},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy, r * 0.86f, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(r * 0.07f);
        p.setColor(withAlpha(mix(color, 0xFF7A4A10,
                0.35f), 190));
        cv.drawCircle(cx, cy, r * 0.52f, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(mix(color, Color.WHITE,
                0.45f), 200));
        cv.drawCircle(cx, cy, r * 0.16f, p);
    }

    /** 麦穗：(x, baseY) 立秆、高 h——秆弧 + 两列
     * 麦粒（斜置卵、渐变）+ 芒丝。gold=粒色。 */
    private static void drawWheatFine(Canvas cv,
            float x, float baseY, float h, Paint p,
            int gold, float lean) {
        if (h <= 0) {
            return;
        }
        float topX = x + lean * h;
        float topY = baseY - h;
        float earTop = baseY - h * 0.98f;
        float earBot = baseY - h * 0.52f;
        // 芒丝（先画、在粒后）。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(0.7f, h * 0.004f));
        p.setColor(withAlpha(mix(gold, Color.WHITE,
                0.25f), 130));
        for (int i = 0; i < 5; i++) {
            float f = i / 4f;
            float sx = x + (topX - x) * (0.55f
                    + f * 0.4f);
            float sy = baseY - h * (0.55f + f * 0.38f);
            cv.drawLine(sx, sy, sx + (f - 0.5f)
                            * h * 0.05f + lean * h * 0.3f,
                    sy - h * 0.20f, p);
        }
        // 秆。
        p.setStrokeWidth(h * 0.014f);
        p.setColor(withAlpha(mix(gold, 0xFF6E4E10,
                0.35f), 220));
        Path stem = new Path();
        stem.moveTo(x, baseY);
        stem.quadTo(x + lean * h * 0.3f,
                baseY - h * 0.5f, topX, topY);
        cv.drawPath(stem, p);
        // 麦粒：沿穗轴两列斜卵。
        p.setStyle(Paint.Style.FILL);
        int grains = 7;
        for (int i = 0; i < grains; i++) {
            float f = i / (float) (grains - 1);
            float gy2 = earBot + (earTop - earBot) * f;
            float gx = x + lean * h
                    * (0.52f + f * 0.46f);
            float gr = h * (0.052f - f * 0.012f);
            for (int side = -1; side <= 1; side += 2) {
                cv.save();
                cv.translate(gx + side * gr * 0.55f,
                        gy2);
                cv.rotate(side * 32f);
                p.setColor(mix(gold, Color.WHITE,
                        0.10f + f * 0.12f));
                cv.drawOval(new RectF(-gr * 0.42f,
                        -gr, gr * 0.42f, gr), p);
                cv.restore();
            }
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** 气球：(cx, cy) 心、r 半径——纵向渐变球体
     * + 高光 + 结 + 波线绳（垂到 by）。 */
    private static void drawBalloonFine(Canvas cv,
            float cx, float cy, float r, Paint p,
            int color, float by, long tMs, float phase) {
        if (r <= 0) {
            return;
        }
        float sway = (float) Math.sin(
                tMs / 1600.0 + phase) * r * 0.08f;
        float bx = cx + sway;
        // 绳（先画）。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(0.8f, r * 0.03f));
        p.setColor(withAlpha(0xFFEAF2F8, 150));
        Path str = new Path();
        str.moveTo(bx, cy + r * 1.12f);
        str.cubicTo(bx + r * 0.2f, cy + r * 1.7f,
                cx - r * 0.15f, by - r * 0.6f, cx, by);
        cv.drawPath(str, p);
        // 球体。
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(bx - r,
                cy - r * 1.15f, bx + r, cy + r * 1.15f,
                new int[]{mix(color, Color.WHITE, 0.38f),
                        color,
                        mix(color, 0xFF0A1A2A, 0.25f)},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawOval(new RectF(bx - r, cy - r * 1.12f,
                bx + r, cy + r * 1.12f), p);
        p.setShader(null);
        // 结 + 高光。
        p.setColor(mix(color, 0xFF0A1A2A, 0.25f));
        Path knot = new Path();
        knot.moveTo(bx - r * 0.14f, cy + r * 1.10f);
        knot.lineTo(bx + r * 0.14f, cy + r * 1.10f);
        knot.lineTo(bx, cy + r * 1.26f);
        knot.close();
        cv.drawPath(knot, p);
        p.setColor(withAlpha(0xFFFFFFFF, 150));
        cv.drawOval(new RectF(bx - r * 0.52f,
                cy - r * 0.78f, bx - r * 0.14f,
                cy - r * 0.30f), p);
        p.setStyle(Paint.Style.FILL);
    }

    /** 纸飞机：(cx, cy) 心、s=长——双三角面（明
     * 暗两面）+ 机脊线。 */
    private static void drawPaperPlaneFine(Canvas cv,
            float cx, float cy, float s, Paint p,
            int color) {
        if (s <= 0) {
            return;
        }
        p.setStyle(Paint.Style.FILL);
        Path top = new Path();
        top.moveTo(cx + s * 0.55f, cy - s * 0.05f);
        top.lineTo(cx - s * 0.5f, cy - s * 0.30f);
        top.lineTo(cx - s * 0.18f, cy + s * 0.02f);
        top.close();
        p.setColor(mix(color, Color.WHITE, 0.30f));
        cv.drawPath(top, p);
        Path bot = new Path();
        bot.moveTo(cx + s * 0.55f, cy - s * 0.05f);
        bot.lineTo(cx - s * 0.18f, cy + s * 0.02f);
        bot.lineTo(cx - s * 0.34f, cy + s * 0.30f);
        bot.close();
        p.setColor(mix(color, 0xFF3A5A78, 0.25f));
        cv.drawPath(bot, p);
        p.setStyle(Paint.Style.FILL);
    }

    /** 红旗：(poleX, baseY) 立杆、高 h——杆 + 飘
     * 旗（波形旗面、随 tMs 摆）+ 金星点。 */
    private static void drawFlagFine(Canvas cv,
            float poleX, float baseY, float h, Paint p,
            long tMs) {
        if (h <= 0) {
            return;
        }
        float topY = baseY - h;
        // 旗面：上/下边波形闭合。
        float fw = h * 0.52f;
        float fh = h * 0.30f;
        float wave = (float) Math.sin(tMs / 900.0)
                * fh * 0.08f;
        Path flag = new Path();
        int seg = 8;
        flag.moveTo(poleX, topY);
        for (int i = 1; i <= seg; i++) {
            float f = i / (float) seg;
            flag.lineTo(poleX + fw * f,
                    topY + (float) Math.sin(
                            f * 4.2 + tMs / 900.0)
                            * fh * 0.10f * f);
        }
        for (int i = seg; i >= 0; i--) {
            float f = i / (float) seg;
            flag.lineTo(poleX + fw * f,
                    topY + fh + (float) Math.sin(
                            f * 4.2 + tMs / 900.0 + 0.7)
                            * fh * 0.10f * f);
        }
        flag.close();
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(poleX, topY,
                poleX + fw, topY,
                new int[]{0xFFD92B2B, 0xFFC0272D,
                        0xFF9E1B20},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawPath(flag, p);
        p.setShader(null);
        // 金星：一大四小（点式）。
        p.setColor(0xFFF5C15C);
        cv.drawCircle(poleX + fw * 0.14f,
                topY + fh * 0.30f + wave * 0.3f,
                fh * 0.075f, p);
        float[][] sm = {{0.30f, 0.16f}, {0.34f, 0.30f},
                {0.33f, 0.45f}, {0.28f, 0.58f}};
        for (float[] s0 : sm) {
            cv.drawCircle(poleX + fw * s0[0],
                    topY + fh * s0[1], fh * 0.038f, p);
        }
        // 杆（后画压旗根）+ 杆头球。
        p.setColor(0xFFD8D2C4);
        cv.drawRect(poleX - h * 0.008f, topY - h * 0.02f,
                poleX + h * 0.008f, baseY, p);
        p.setColor(0xFFF5C15C);
        cv.drawCircle(poleX, topY - h * 0.028f,
                h * 0.018f, p);
        p.setStyle(Paint.Style.FILL);
    }

    /** 城楼剪影：(cx, baseY) 底心、w=宽——台基 +
     * 双层檐（梯形）+ 柱洞微光，全剪影。 */
    private static void drawGateFine(Canvas cv,
            float cx, float baseY, float w, Paint p,
            int color) {
        if (w <= 0) {
            return;
        }
        float x0 = cx - w / 2f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(color, 225));
        // 台基。
        cv.drawRect(x0 + w * 0.06f, baseY - w * 0.16f,
                x0 + w * 0.94f, baseY, p);
        // 楼身。
        cv.drawRect(x0 + w * 0.22f, baseY - w * 0.30f,
                x0 + w * 0.78f, baseY - w * 0.16f, p);
        // 双层檐（梯形、上小下大）。
        Path roof1 = new Path();
        roof1.moveTo(x0 + w * 0.16f, baseY - w * 0.30f);
        roof1.lineTo(x0 + w * 0.84f, baseY - w * 0.30f);
        roof1.lineTo(x0 + w * 0.74f, baseY - w * 0.375f);
        roof1.lineTo(x0 + w * 0.26f, baseY - w * 0.375f);
        roof1.close();
        cv.drawPath(roof1, p);
        cv.drawRect(x0 + w * 0.32f, baseY - w * 0.44f,
                x0 + w * 0.68f, baseY - w * 0.375f, p);
        Path roof2 = new Path();
        roof2.moveTo(x0 + w * 0.27f, baseY - w * 0.44f);
        roof2.lineTo(x0 + w * 0.73f, baseY - w * 0.44f);
        roof2.lineTo(x0 + w * 0.65f, baseY - w * 0.50f);
        roof2.lineTo(x0 + w * 0.35f, baseY - w * 0.50f);
        roof2.close();
        cv.drawPath(roof2, p);
        // 门洞微光（台基三洞）。
        p.setColor(withAlpha(0xFFF5C15C, 120));
        for (int i = -1; i <= 1; i++) {
            cv.drawOval(new RectF(cx + i * w * 0.20f
                            - w * 0.045f,
                    baseY - w * 0.115f,
                    cx + i * w * 0.20f + w * 0.045f,
                    baseY), p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** 枯枝剪影：(x, baseY) 立干、高 h——干 + 三
     * 四杈枝，全剪影（元旦前景）。 */
    private static void drawBareTreeFine(Canvas cv,
            float x, float baseY, float h, Paint p,
            int color) {
        if (h <= 0) {
            return;
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(withAlpha(color, 225));
        p.setStrokeWidth(h * 0.030f);
        cv.drawLine(x, baseY, x + h * 0.03f,
                baseY - h * 0.55f, p);
        p.setStrokeWidth(h * 0.018f);
        float midY = baseY - h * 0.55f;
        cv.drawLine(x + h * 0.03f, midY,
                x - h * 0.20f, baseY - h * 0.82f, p);
        cv.drawLine(x + h * 0.03f, midY,
                x + h * 0.24f, baseY - h * 0.86f, p);
        cv.drawLine(x + h * 0.03f, midY,
                x + h * 0.06f, baseY - h * 0.95f, p);
        p.setStrokeWidth(h * 0.010f);
        cv.drawLine(x - h * 0.20f, baseY - h * 0.82f,
                x - h * 0.30f, baseY - h * 0.97f, p);
        cv.drawLine(x + h * 0.24f, baseY - h * 0.86f,
                x + h * 0.36f, baseY - h * 0.94f, p);
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
    }

    /** 饺子碗（冬至前景）：青花瓷碗（白底渐变 +
     * 蓝口沿 + 碗身蓝纹弧）+ 饺子五只（白月牙 +
     * 褶边）+ 热气两缕。detailed=false 时剪影版
     * （深碗 + 淡面 + 一缕气）。 */
    private static void drawDumplingBowl(Canvas cv,
            float cx, float baseY, float sizeW,
            Paint p, long tMs, boolean detailed) {
        if (sizeW <= 0) {
            return;
        }
        float bowlH = sizeW * 0.42f;
        float rimY = baseY - bowlH;
        float rimRx = sizeW / 2f;
        float rimRy = sizeW * 0.115f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(0xFF140802, 70));
        cv.drawOval(new RectF(cx - rimRx * 0.92f,
                baseY - sizeW * 0.018f,
                cx + rimRx * 0.92f,
                baseY + sizeW * 0.045f), p);
        Path body = new Path();
        body.moveTo(cx - rimRx, rimY);
        body.cubicTo(cx - rimRx * 0.98f,
                rimY + bowlH * 0.52f,
                cx - rimRx * 0.52f,
                baseY - sizeW * 0.055f,
                cx - rimRx * 0.30f,
                baseY - sizeW * 0.028f);
        body.lineTo(cx + rimRx * 0.30f,
                baseY - sizeW * 0.028f);
        body.cubicTo(cx + rimRx * 0.52f,
                baseY - sizeW * 0.055f,
                cx + rimRx * 0.98f,
                rimY + bowlH * 0.52f,
                cx + rimRx, rimY);
        body.close();
        if (detailed) {
            p.setShader(new LinearGradient(cx, rimY,
                    cx, baseY,
                    new int[]{0xFFF6F1E6, 0xFFDCD4C2,
                            0xFFA89C84},
                    new float[]{0f, 0.45f, 1f},
                    Shader.TileMode.CLAMP));
        } else {
            p.setColor(withAlpha(0xFF2A1408, 225));
        }
        cv.drawPath(body, p);
        p.setShader(null);
        if (detailed) {
            // 青花纹：碗身两道蓝弧 + 口沿蓝线。
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(sizeW * 0.014f);
            p.setColor(withAlpha(0xFF3E6EA5, 200));
            cv.drawOval(new RectF(cx - rimRx,
                    rimY - rimRy, cx + rimRx,
                    rimY + rimRy), p);
            p.setStrokeWidth(sizeW * 0.011f);
            p.setColor(withAlpha(0xFF3E6EA5, 130));
            Path wave = new Path();
            wave.moveTo(cx - rimRx * 0.78f,
                    rimY + bowlH * 0.52f);
            for (int i = 1; i <= 6; i++) {
                float f = i / 6f;
                wave.lineTo(cx - rimRx * 0.78f
                                + rimRx * 1.56f * f,
                        rimY + bowlH * 0.52f
                                + (i % 2 == 0
                                        ? sizeW * 0.016f
                                        : -sizeW * 0.016f));
            }
            cv.drawPath(wave, p);
            p.setStyle(Paint.Style.FILL);
            // 饺子：五只白月牙（半卵 + 顶褶点线）。
            float[][] dm = {{-0.55f, 0.05f}, {-0.20f,
                    -0.25f}, {0.18f, -0.28f}, {0.52f,
                    0.02f}, {0.0f, 0.10f}};
            for (float[] d : dm) {
                float dx = cx + d[0] * rimRx * 0.82f;
                float dy = rimY + d[1] * rimRy;
                float dr = sizeW * 0.085f;
                p.setColor(0xFFFFF8EA);
                cv.drawOval(new RectF(dx - dr,
                        dy - dr * 0.52f, dx + dr,
                        dy + dr * 0.52f), p);
                p.setColor(withAlpha(0xFFD9C8A8, 200));
                for (int k = -2; k <= 2; k++) {
                    cv.drawCircle(dx + k * dr * 0.30f,
                            dy - dr * 0.40f,
                            dr * 0.10f, p);
                }
            }
        } else {
            p.setColor(withAlpha(0xFFF2D8B8, 110));
            cv.drawOval(new RectF(cx - rimRx * 0.94f,
                    rimY - rimRy * 0.92f,
                    cx + rimRx * 0.94f,
                    rimY + rimRy * 0.92f), p);
        }
        // 热气。
        int wisps = detailed ? 2 : 1;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < wisps; i++) {
            float wx = cx + (i - (wisps - 1) / 2f)
                    * rimRx * 0.42f;
            float sway = (float) Math.sin(
                    tMs / 1500.0 + i * 1.9)
                    * sizeW * 0.03f;
            double ph = tMs / 1900.0 + i * 1.37;
            int a = detailed
                    ? (int) (50 + 30 * (0.5 + 0.5
                            * Math.sin(ph)))
                    : 38;
            p.setStrokeWidth(sizeW * 0.019f);
            p.setColor(withAlpha(0xFFF6E3C2, a));
            Path steam = new Path();
            steam.moveTo(wx, rimY - rimRy * 0.4f);
            steam.cubicTo(wx + sway,
                    rimY - sizeW * 0.13f,
                    wx - sway, rimY - sizeW * 0.24f,
                    wx + sway * 0.6f,
                    rimY - sizeW * 0.34f);
            cv.drawPath(steam, p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
    }

    /** 元旦史诗皮「跨年烟火」（v1147 升格，预
     * 览合同定版）：深蓝夜空（#0B1026→
     * #1B2A52），多层烟花次第绽放（约 9 秒一
     * 朵、三朵错峰，缩放+明灭），下缘城市天际
     * 线剪影灯火明灭，左侧钟楼剪影指针近子
     * 夜，金火星斜落。分段：A=夜底+天际线+
     * 钟楼；D1=窗灯明灭+烟花绽放；D2=金火
     * 星斜落（与覆盖层同题、景内浓度收一档）。 */
    static void drawNewyearScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs, int seg) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int save = refClip(cv, b, radiusPx);
        // 1) 深蓝夜底 + 天际线/钟楼剪影。[SEG_A]
        if (seg == SEG_FULL || seg == SEG_A) {
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(b.left,
                    b.top, b.left, b.bottom,
                    skin.sceneTop, skin.sceneBottom,
                    Shader.TileMode.CLAMP));
            cv.drawRect(b, p);
            p.setShader(null);
            // 天际线：定籽楼块列（底边齐平、高
            // 度参差），钟楼位（左二）跳过另画。
            p.setColor(0xFF070C1D);
            float base = b.bottom;
            for (int i = 0; i < 14; i++) {
                if (i == 2) {
                    continue;
                }
                float fx = i / 14f;
                float bw = w / 14f;
                float bh = h * (0.10f
                        + ((i * 0.61803f) % 1f) * 0.13f);
                cv.drawRect(b.left + fx * w, base - bh,
                        b.left + fx * w + bw * 0.86f,
                        base, p);
            }
            // 钟楼：塔身 + 三角尖顶 + 钟面盘 +
            // 近子夜指针。
            float tw = w / 14f;
            float tx = b.left + 2f * tw;
            float tTop = base - h * 0.34f;
            cv.drawRect(tx, tTop + h * 0.05f,
                    tx + tw * 0.92f, base, p);
            Path spire = new Path();
            spire.moveTo(tx - tw * 0.06f,
                    tTop + h * 0.05f);
            spire.lineTo(tx + tw * 0.46f, tTop);
            spire.lineTo(tx + tw * 0.98f,
                    tTop + h * 0.05f);
            spire.close();
            cv.drawPath(spire, p);
            float ccx = tx + tw * 0.46f;
            float ccy = tTop + h * 0.115f;
            float cr = tw * 0.30f;
            p.setColor(0xFF24365F);
            cv.drawCircle(ccx, ccy, cr, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f,
                    density * 1.2f));
            p.setColor(0xFFF5C15C);
            cv.drawLine(ccx, ccy, ccx - cr * 0.28f,
                    ccy - cr * 0.72f, p);
            cv.drawLine(ccx, ccy, ccx + cr * 0.10f,
                    ccy - cr * 0.88f, p);
            p.setStyle(Paint.Style.FILL);
        }
        // 2) 窗灯明灭 + 烟花轮替绽放。[SEG_D1]
        if (seg == SEG_FULL || seg == SEG_D1) {
            p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < 34; i++) {
                float fx = ((i * 0.75488f + 0.041f)
                        % 1f);
                float fy = 0.80f
                        + ((i * 0.61803f + 0.013f)
                                % 1f) * 0.17f;
                float twk = 0.5f + 0.5f
                        * (float) Math.sin(
                                tMs / 1700.0 + i * 1.93f);
                if (twk < 0.35f) {
                    continue;
                }
                p.setColor(withAlpha(0xFFFFD98A,
                        Math.round(90 + 130 * twk)));
                float s = 1.6f * density;
                cv.drawRect(b.left + fx * w,
                        b.top + fy * h,
                        b.left + fx * w + s,
                        b.top + fy * h + s * 1.3f, p);
            }
            // 三朵烟花：9 秒周期、三分相位错
            // 峰；半径随相位长、alpha 随相位落。
            int[] fwC = {0xFFFFD98A, 0xFFF28B6B,
                    0xFF9AD4FF};
            float[][] fwP = {{0.66f, 0.16f},
                    {0.86f, 0.30f}, {0.38f, 0.24f}};
            for (int i = 0; i < 3; i++) {
                float ph = ((tMs + i * 3000L)
                        % 9000L) / 9000f;
                if (ph > 0.62f) {
                    continue;
                }
                float q = ph / 0.62f;
                float r = (0.25f + 0.75f * q)
                        * w * 0.085f;
                int a = Math.round(225 * (1f - q * q));
                drawFireworkFine(cv,
                        b.left + fwP[i][0] * w,
                        b.top + fwP[i][1] * h, r, p,
                        fwC[i], a, 12, i * 0.35f);
            }
            p.setStyle(Paint.Style.FILL);
        }
        // 3) 金火星斜落。[SEG_D2]
        if (seg == SEG_FULL || seg == SEG_D2) {
            p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < 12; i++) {
                float seed = (i * 0.75488f + 0.07f)
                        % 1f;
                float fall = (seed + tMs * 0.000011f
                        * (1 + i % 3)) % 1f;
                float xx = ((i * 0.61803f + 0.03f)
                        % 1f) - fall * 0.10f;
                float twk = 0.6f + 0.4f
                        * (float) Math.sin(
                                tMs / 900.0 + i * 2.1f);
                p.setColor(withAlpha(0xFFFFC46B,
                        Math.round(120 * twk)));
                cv.drawCircle(b.left + xx * w,
                        b.top + fall * h,
                        (1.1f + (i % 3) * 0.4f)
                                * density, p);
            }
        }
        cv.restoreToCount(save);
        p.setStyle(Paint.Style.FILL);
    }

    /** 劳动史诗皮「晨光麦田」（v1147 升格，预
     * 览合同定版）：暖金褐底（#2E1C0C→
     * #5C3A16），齿轮齿光朝阳自面板下三分之
     * 一的金色麦浪后缓升、光晕呼吸，麦穗成排
     * 摇曳，晨光尘粒上浮。分段：A=暖底+远田
     * 基底；D1=齿轮朝阳缓升+光晕；B=静态麦
     * 浪带（基底位图）；D2=前景麦穗摇曳+金
     * 尘上浮。 */
    static void drawLabourScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs, int seg) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int save = refClip(cv, b, radiusPx);
        float wu = Math.min(w, h);
        // 1) 暖金褐天 + 远田基底带。[SEG_A]
        if (seg == SEG_FULL || seg == SEG_A) {
            refSky(cv, b, p, skin.sceneTop,
                    mix(skin.sceneTop, skin.sceneBottom,
                            0.55f),
                    mix(skin.sceneBottom, 0xFFF0CE7E,
                            0.25f));
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(b.left,
                    b.top + h * 0.66f, b.left,
                    b.bottom,
                    new int[]{0xFF8A5A28, 0xFF5C3A16,
                            0xFF38200A},
                    new float[]{0f, 0.45f, 1f},
                    Shader.TileMode.CLAMP));
            cv.drawRect(b.left, b.top + h * 0.66f,
                    b.right, b.bottom, p);
            p.setShader(null);
        }
        // 2) 齿轮朝阳：60 秒极慢涨落（只在田线
        // 附近浮动）+ 光晕呼吸 + 齿环极慢转。
        // [SEG_D1]
        if (seg == SEG_FULL || seg == SEG_D1) {
            float rise = 0.5f + 0.5f
                    * (float) Math.sin(tMs / 60000.0
                            * Math.PI * 2 - Math.PI / 2);
            float sx = b.left + w * 0.30f;
            float sy = b.top + h * (0.80f
                    - rise * 0.13f);
            float glowA = 26f + 10f
                    * (float) Math.sin(tMs / 2600.0);
            drawFxGlow(cv, sx, sy, wu * 0.34f,
                    0xFFF0CE7E, Math.round(glowA), p);
            float rot = (tMs % 240000L) / 240000f
                    * 360f;
            drawGearSunFine(cv, sx, sy, wu * 0.105f,
                    p, 0xFFF0CE7E, rot);
        }
        // 3) 静态麦浪带：两排定籽麦穗（本体不
        // 动，摇曳交给 D2 前景穗）。[SEG_B]
        if (seg == SEG_FULL || seg == SEG_B) {
            for (int row = 0; row < 2; row++) {
                float baseY = b.top + h * (0.90f
                        + row * 0.055f);
                int cnt = 13 - row * 3;
                for (int i = 0; i < cnt; i++) {
                    float fx = ((i * 0.75488f
                            + row * 0.31f) % 1f);
                    drawWheatFine(cv, b.left + fx * w,
                            baseY,
                            h * (0.115f - row * 0.02f),
                            p, mix(0xFFF0CE7E,
                                    skin.accent, 0.30f),
                            (fx - 0.5f) * 0.12f);
                }
            }
        }
        // 4) 前景三穗摇曳 + 晨光金尘上浮。[SEG_D2]
        if (seg == SEG_FULL || seg == SEG_D2) {
            float gy = b.top + h * 0.985f;
            float sway = (float) Math.sin(
                    tMs / 2100.0) * 0.05f;
            drawWheatFine(cv, b.left + w * 0.80f, gy,
                    h * 0.20f, p, 0xFFF0CE7E,
                    -0.04f + sway);
            drawWheatFine(cv, b.left + w * 0.865f,
                    gy, h * 0.235f, p, 0xFFF5DC7E,
                    0.02f + sway * 1.3f);
            drawWheatFine(cv, b.left + w * 0.93f, gy,
                    h * 0.185f, p, 0xFFE8C86A,
                    0.09f + sway * 0.8f);
            p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < 10; i++) {
                float seed = (i * 0.61803f + 0.11f)
                        % 1f;
                float up = (seed + tMs * 0.000008f
                        * (1 + i % 2)) % 1f;
                float xx = ((i * 0.75488f + 0.05f)
                        % 1f) + (float) Math.sin(
                                tMs / 3000.0 + i) * 0.008f;
                p.setColor(withAlpha(0xFFFFD98A,
                        Math.round(70 + 60
                                * (float) Math.sin(
                                        Math.PI * up))));
                cv.drawCircle(b.left + xx * w,
                        b.top + (1f - up) * h,
                        (1.0f + (i % 3) * 0.35f)
                                * density, p);
            }
        }
        cv.restoreToCount(save);
        p.setStyle(Paint.Style.FILL);
    }

    /** 儿童史诗皮「纸飞机天空」（v1147 升格，
     * 预览合同定版）：浅晴空（#BFE6F7→
     * #E8F7FF，五款唯一浅底、深字声明），彩
     * 云漂移，纸飞机拖虚线航线绕飞，气球与泡
     * 泡升空，左上彩虹弧收角；糖果色只作点
     * 缀、文字区保持晴空净面。分段：A=晴空
     * 底+彩虹弧+虚线航线；D1=彩云漂移+气
     * 球升空；D2=纸飞机绕航线+泡泡升腾。 */
    static void drawChildrenScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs, int seg) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int save = refClip(cv, b, radiusPx);
        float wu = Math.min(w, h);
        // 1) 晴空底 + 左上彩虹弧 + 虚线航线。
        // [SEG_A]
        if (seg == SEG_FULL || seg == SEG_A) {
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(b.left,
                    b.top, b.left, b.bottom,
                    skin.sceneTop, skin.sceneBottom,
                    Shader.TileMode.CLAMP));
            cv.drawRect(b, p);
            p.setShader(null);
            // 彩虹弧：左上角同心弧带（六色收角）。
            float rx = b.left + w * 0.02f;
            float ry = b.top + h * 0.02f;
            int[] rb = {0xFFF28B8B, 0xFFF5A65B,
                    0xFFF2C14E, 0xFF7FB069,
                    0xFF7AB2D4, 0xFF9A97D4};
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(wu * 0.016f);
            for (int i = 0; i < rb.length; i++) {
                float r = wu * (0.30f - i * 0.017f);
                p.setColor(withAlpha(rb[i], 165));
                cv.drawArc(new RectF(rx - r, ry - r,
                        rx + r, ry + r), 0f, 90f,
                        false, p);
            }
            // 虚线航线：右上椭圆点线（飞机轨道）。
            p.setStyle(Paint.Style.FILL);
            p.setColor(withAlpha(0xFFFFFFFF, 170));
            for (int i = 0; i < 16; i++) {
                double a = Math.PI * 2 * i / 16;
                float px = b.left + w * 0.72f
                        + (float) Math.cos(a)
                                * w * 0.16f;
                float py = b.top + h * 0.30f
                        + (float) Math.sin(a)
                                * h * 0.085f;
                cv.drawCircle(px, py, wu * 0.005f, p);
            }
        }
        // 2) 彩云漂移 + 气球升空。[SEG_D1]
        if (seg == SEG_FULL || seg == SEG_D1) {
            float[][] clouds = {{0.30f, 0.14f, 1f},
                    {0.62f, 0.08f, 0.7f},
                    {0.88f, 0.20f, 0.55f}};
            p.setStyle(Paint.Style.FILL);
            for (int ci = 0; ci < clouds.length;
                    ci++) {
                float drift = ((tMs * 0.000004f
                        * (1 + ci % 2) + ci * 0.37f)
                        % 1.3f) - 0.15f;
                float ccx = b.left + drift * w;
                float ccy = b.top + clouds[ci][1] * h;
                float cr = wu * 0.05f * clouds[ci][2];
                p.setColor(withAlpha(0xFFFFFFFF,
                        215));
                cv.drawCircle(ccx - cr * 0.9f,
                        ccy + cr * 0.2f, cr * 0.72f, p);
                cv.drawCircle(ccx, ccy, cr, p);
                cv.drawCircle(ccx + cr * 0.95f,
                        ccy + cr * 0.22f, cr * 0.66f, p);
                cv.drawRect(ccx - cr * 0.9f, ccy,
                        ccx + cr * 0.95f,
                        ccy + cr * 0.42f, p);
            }
            // 气球三只：自底边升起、错峰循环。
            int[] bc = {0xFFF28BB4, 0xFFF2C14E,
                    0xFF7AB2D4};
            for (int i = 0; i < 3; i++) {
                float up = ((i * 0.37f
                        + tMs * 0.000006f * (1 + i % 2))
                        % 1f);
                float bx = b.left + w * (0.14f
                        + i * 0.09f);
                float by = b.top + h * (1.06f
                        - up * 0.78f);
                drawBalloonFine(cv, bx, by,
                        wu * 0.045f, p, bc[i],
                        by + h * 0.30f, tMs, i * 1.4f);
            }
            p.setStyle(Paint.Style.FILL);
        }
        // 3) 纸飞机沿航线绕飞 + 泡泡升腾。[SEG_D2]
        if (seg == SEG_FULL || seg == SEG_D2) {
            double a = (tMs % 24000L) / 24000.0
                    * Math.PI * 2;
            float px = b.left + w * 0.72f
                    + (float) Math.cos(a) * w * 0.16f;
            float py = b.top + h * 0.30f
                    + (float) Math.sin(a) * h * 0.085f;
            drawPaperPlaneFine(cv, px, py,
                    wu * 0.085f, p, 0xFFFFFFFF);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f,
                    density * 0.8f));
            for (int i = 0; i < 8; i++) {
                float up = ((i * 0.61803f
                        + tMs * 0.000010f * (1 + i % 3))
                        % 1f);
                float bx = b.left
                        + ((i * 0.75488f + 0.06f) % 1f)
                                * w;
                float by = b.top + (1f - up) * h;
                float br = (2.2f + (i % 4) * 0.9f)
                        * density;
                p.setColor(withAlpha(0xFFFFFFFF,
                        Math.round(90 + 70
                                * (float) Math.sin(
                                        Math.PI * up))));
                cv.drawCircle(bx, by, br, p);
                p.setStyle(Paint.Style.FILL);
                p.setColor(withAlpha(0xFFFFFFFF,
                        200));
                cv.drawCircle(bx - br * 0.35f,
                        by - br * 0.35f, br * 0.28f, p);
                p.setStyle(Paint.Style.STROKE);
            }
            p.setStyle(Paint.Style.FILL);
        }
        cv.restoreToCount(save);
        p.setStyle(Paint.Style.FILL);
    }

    /** 国庆史诗皮「华诞灯火」（v1147 升格，预
     * 览合同定版）：深红夜底（#33090B→
     * #5C1214），长安街式灯火长廊自下缘向远
     * 方透视收束、两侧灯柱成列明灭，中央华表
     * 剪影立于中轴，高空烟花绽放，红绸光带横
     * 贯面板中段缓缓流动。与春节村庄灯火区
     * 分：城市中轴长廊、无月无灯笼串。分段：
     * A=红夜底+长廊透视+灯柱+华表；D1=灯
     * 火明灭+高空烟花；D2=红绸光带流动。 */
    static void drawNationalScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs, int seg) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int save = refClip(cv, b, radiusPx);
        float wu = Math.min(w, h);
        // 长廊灯位表（A 画柱、D1 画光共用）：
        // {近端序号 t 的 x 左/x 右、灯头 y、基
        // 座 y、灯头半径 dp}——自下缘向 0.56h
        // 消失带透视收束（手定五档）。
        float[] lx = {0.085f, 0.20f, 0.30f, 0.385f,
                0.445f};
        float[] rx = {0.915f, 0.80f, 0.70f, 0.615f,
                0.555f};
        float[] hy = {0.60f, 0.575f, 0.565f, 0.562f,
                0.560f};
        float[] by = {1.00f, 0.86f, 0.74f, 0.66f,
                0.615f};
        float[] hr = {3.6f, 2.8f, 2.2f, 1.7f, 1.3f};
        // 1) 红夜底 + 长廊 + 华表。[SEG_A]
        if (seg == SEG_FULL || seg == SEG_A) {
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(b.left,
                    b.top, b.left, b.bottom,
                    skin.sceneTop, skin.sceneBottom,
                    Shader.TileMode.CLAMP));
            cv.drawRect(b, p);
            p.setShader(null);
            // 广场地面（下段压暗红）。
            p.setColor(0xFF24060A);
            cv.drawRect(b.left, b.top + h * 0.80f,
                    b.right, b.bottom, p);
            // 长廊大道：梯形路面（近宽远窄）。
            Path road = new Path();
            road.moveTo(b.left + w * 0.06f, b.bottom);
            road.lineTo(b.left + w * 0.44f,
                    b.top + h * 0.58f);
            road.lineTo(b.left + w * 0.56f,
                    b.top + h * 0.58f);
            road.lineTo(b.right - w * 0.06f,
                    b.bottom);
            road.close();
            p.setColor(0xFF3D0A10);
            cv.drawPath(road, p);
            // 灯柱列：两侧各五柱（柱身为细矩形）。
            p.setColor(0xFF1A0305);
            for (int i = 0; i < 5; i++) {
                float pw = (2.6f - i * 0.36f)
                        * density;
                cv.drawRect(b.left + lx[i] * w - pw,
                        b.top + hy[i] * h,
                        b.left + lx[i] * w + pw,
                        b.top + by[i] * h, p);
                cv.drawRect(b.left + rx[i] * w - pw,
                        b.top + hy[i] * h,
                        b.left + rx[i] * w + pw,
                        b.top + by[i] * h, p);
            }
            // 华表（中轴剪影）：基座 + 下柱 +
            // 云带 + 上柱 + 承露盘。
            float cx = b.left + w * 0.5f;
            p.setColor(0xFF1A0305);
            cv.drawRect(cx - w * 0.055f,
                    b.top + h * 0.80f, cx + w * 0.055f,
                    b.top + h * 0.86f, p);
            cv.drawRect(cx - w * 0.032f,
                    b.top + h * 0.68f, cx + w * 0.032f,
                    b.top + h * 0.80f, p);
            cv.drawRect(cx - w * 0.046f,
                    b.top + h * 0.635f, cx + w * 0.046f,
                    b.top + h * 0.68f, p);
            Path shaft = new Path();
            shaft.moveTo(cx - w * 0.020f,
                    b.top + h * 0.42f);
            shaft.lineTo(cx + w * 0.020f,
                    b.top + h * 0.42f);
            shaft.lineTo(cx + w * 0.028f,
                    b.top + h * 0.635f);
            shaft.lineTo(cx - w * 0.028f,
                    b.top + h * 0.635f);
            shaft.close();
            cv.drawPath(shaft, p);
            cv.drawRect(cx - w * 0.030f,
                    b.top + h * 0.395f, cx + w * 0.030f,
                    b.top + h * 0.42f, p);
            cv.drawCircle(cx, b.top + h * 0.375f,
                    w * 0.011f, p);
        }
        // 2) 灯火明灭 + 高空烟花。[SEG_D1]
        if (seg == SEG_FULL || seg == SEG_D1) {
            for (int i = 0; i < 5; i++) {
                for (int side = 0; side < 2;
                        side++) {
                    float x = b.left
                            + (side == 0 ? lx[i] : rx[i])
                                    * w;
                    float y = b.top + hy[i] * h;
                    float on = 0.6f + 0.4f
                            * (float) Math.sin(
                                    tMs / 1500.0
                                            + (i * 2 + side)
                                                    * 1.37f);
                    drawFxGlow(cv, x, y,
                            hr[i] * density * 3.4f,
                            0xFFFFC46B,
                            Math.round(46 * on), p);
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(withAlpha(0xFFFFD98A,
                            Math.round(150 + 100 * on)));
                    cv.drawCircle(x, y,
                            hr[i] * density, p);
                }
            }
            int[] fwC = {0xFFFFD98A, 0xFFF28B6B,
                    0xFFF2E6C8};
            float[][] fwP = {{0.30f, 0.14f},
                    {0.72f, 0.10f}, {0.55f, 0.26f}};
            for (int i = 0; i < 3; i++) {
                float ph = ((tMs + i * 3000L)
                        % 9000L) / 9000f;
                if (ph > 0.62f) {
                    continue;
                }
                float q = ph / 0.62f;
                float r = (0.25f + 0.75f * q)
                        * w * 0.075f;
                int a = Math.round(215 * (1f - q * q));
                drawFireworkFine(cv,
                        b.left + fwP[i][0] * w,
                        b.top + fwP[i][1] * h, r, p,
                        fwC[i], a, 12, i * 0.5f);
            }
            p.setStyle(Paint.Style.FILL);
        }
        // 3) 红绸光带：横贯中段、光泽缓流。[SEG_D2]
        if (seg == SEG_FULL || seg == SEG_D2) {
            float cy = b.top + h * 0.50f;
            float amp = h * 0.016f;
            float th = h * 0.030f;
            Path band = new Path();
            band.moveTo(b.left, cy
                    + (float) Math.sin(0.0) * amp);
            for (int i = 1; i <= 12; i++) {
                float fx = i / 12f;
                band.lineTo(b.left + fx * w, cy
                        + (float) Math.sin(fx * 5.2f)
                                * amp);
            }
            for (int i = 12; i >= 0; i--) {
                float fx = i / 12f;
                band.lineTo(b.left + fx * w, cy + th
                        + (float) Math.sin(fx * 5.2f
                                + 0.6f) * amp);
            }
            band.close();
            int save2 = cv.save();
            cv.clipPath(band);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(b.left,
                    cy - amp - th, b.left,
                    cy + amp + th * 2,
                    new int[]{0xFFC22430, 0xFFA3161B,
                            0xFF7E1015},
                    new float[]{0f, 0.45f, 1f},
                    Shader.TileMode.CLAMP));
            cv.drawRect(b, p);
            p.setShader(null);
            // 流光：两团暖金光泽沿带横移。
            for (int k = 0; k < 2; k++) {
                float gx = ((tMs * 0.000016f
                        + k * 0.5f) % 1f);
                drawFxGlow(cv, b.left + gx * w, cy
                        + (float) Math.sin(gx * 5.2f)
                                * amp + th / 2f,
                        w * 0.16f, 0xFFFFC46B, 42, p);
            }
            cv.restoreToCount(save2);
        }
        cv.restoreToCount(save);
        p.setStyle(Paint.Style.FILL);
    }

    /** 冬至：暖红棕天 + 灶火暖晕 + 远近暖岭 +
     * 饺子碗（左大右小剪影，同腊八构图语法、换
     * 青花瓷与饺子）。 */
    static void drawDongzhiScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int save = refClip(cv, b, radiusPx);
        int amber = skin.accent2 != 0 ? skin.accent2
                : 0xFFD98A6B;
        refSky(cv, b, p, skin.sceneTop,
                mix(skin.sceneTop, skin.sceneBottom,
                        0.55f),
                mix(skin.sceneBottom, amber, 0.28f));
        float wu = Math.min(w, h);
        refGlowDisc(cv, b.left + w * 0.76f,
                b.top + h * 0.19f,
                Math.max(5f * density, wu * 0.070f),
                amber, p, 205);
        refRidges(cv, b, p, density, 2.9f,
                mix(skin.sceneBottom, amber, 0.22f),
                108,
                mix(skin.sceneTop, 0xFF180B02, 0.35f),
                175, true);
        refGround(cv, b, p, 0.80f,
                mix(skin.sceneBottom, amber, 0.36f),
                mix(skin.sceneBottom, 0xFF20100A,
                        0.30f), 0.27f);
        float bowlW = Math.min(w * 0.46f, h * 0.60f);
        drawDumplingBowl(cv, b.left + w * 0.27f,
                b.top + h * 0.862f, bowlW, p, tMs,
                true);
        drawDumplingBowl(cv, b.left + w * 0.885f,
                b.top + h * 0.845f, bowlW * 0.52f, p,
                tMs, false);
        refDyn(cv, b, skin, density, p);
        cv.restoreToCount(save);
        p.setStyle(Paint.Style.FILL);
    }

    // ---------- 节气标志精画件 ----------

    /** 嫩芽：(cx, baseY) 落点、s=高——秆弧 + 双叶
     * （渐变叶面 + 叶脉）+ 可选根下冰碴（立春）。 */
    private static void drawSproutFine(Canvas cv,
            float cx, float baseY, float s, Paint p,
            int greenC, boolean ice) {
        if (s <= 0) {
            return;
        }
        if (ice) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(withAlpha(0xFFDCEBF2, 150));
            float[][] sh = {{-0.30f, 0.10f}, {-0.08f,
                    0.16f}, {0.16f, 0.09f}, {0.34f,
                    0.13f}};
            for (float[] sd : sh) {
                float sx = cx + sd[0] * s;
                float sw = s * sd[1];
                Path tri = new Path();
                tri.moveTo(sx - sw / 2f, baseY);
                tri.lineTo(sx, baseY - sw * 0.7f);
                tri.lineTo(sx + sw / 2f, baseY);
                tri.close();
                cv.drawPath(tri, p);
            }
        }
        // 秆。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(s * 0.045f);
        p.setColor(mix(greenC, 0xFF1E4A24, 0.3f));
        Path stem = new Path();
        stem.moveTo(cx, baseY);
        stem.quadTo(cx + s * 0.03f, baseY - s * 0.4f,
                cx, baseY - s * 0.62f);
        cv.drawPath(stem, p);
        p.setStrokeCap(Paint.Cap.BUTT);
        // 双叶：左右开展的叶面（渐变 + 叶脉）。
        for (int side = -1; side <= 1; side += 2) {
            float lx = cx + side * s * 0.26f;
            float ly = baseY - s * 0.80f;
            cv.save();
            cv.translate(cx, baseY - s * 0.60f);
            cv.rotate(side * 38f);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0, 0,
                    side * s * 0.52f, 0,
                    mix(greenC, 0xFF1E4A24, 0.25f),
                    mix(greenC, Color.WHITE, 0.30f),
                    Shader.TileMode.CLAMP));
            cv.drawOval(new RectF(Math.min(0,
                            side * s * 0.52f),
                    -s * 0.13f, Math.max(0,
                            side * s * 0.52f),
                    s * 0.13f), p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(s * 0.018f);
            p.setColor(withAlpha(mix(greenC,
                    0xFF1E4A24, 0.45f), 160));
            cv.drawLine(0, 0, side * s * 0.48f, 0, p);
            cv.restore();
        }
        p.setStyle(Paint.Style.FILL);
        // 芽尖小叶。
        p.setColor(mix(greenC, Color.WHITE, 0.22f));
        cv.drawOval(new RectF(cx - s * 0.07f,
                baseY - s * 0.98f, cx + s * 0.07f,
                baseY - s * 0.60f), p);
    }

    /** 单朵五瓣花：(cx, cy) 心、r 半径。 */
    private static void drawBlossomFlower(Canvas cv,
            float cx, float cy, float r, Paint p,
            int petalC, int centerC) {
        if (r <= 0) {
            return;
        }
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 5; i++) {
            double a = -Math.PI / 2 + Math.PI * 2 * i / 5;
            float px = cx + (float) Math.cos(a)
                    * r * 0.52f;
            float py = cy + (float) Math.sin(a)
                    * r * 0.52f;
            p.setColor(petalC);
            cv.drawCircle(px, py, r * 0.52f, p);
        }
        p.setColor(mix(petalC, Color.WHITE, 0.25f));
        cv.drawCircle(cx, cy, r * 0.42f, p);
        p.setColor(centerC);
        cv.drawCircle(cx, cy, r * 0.20f, p);
        p.setColor(withAlpha(0xFFFFFFFF, 170));
        for (int i = 0; i < 5; i++) {
            double a = Math.PI * 2 * i / 5 + 0.5;
            cv.drawCircle(cx + (float) Math.cos(a)
                            * r * 0.13f,
                    cy + (float) Math.sin(a) * r * 0.13f,
                    r * 0.045f, p);
        }
    }

    /** 花枝：自 (x, y) 向右伸展的曲枝 + 沿枝花朵
     * （桃花/梅花/牡丹枝共用，花色与朵径由调用方
     * 给）。 */
    private static void drawBlossomBranchFine(
            Canvas cv, float x, float y, float len,
            Paint p, int branchC, int petalC,
            int centerC, float flowerR, int flowers) {
        if (len <= 0) {
            return;
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(len * 0.026f);
        p.setColor(withAlpha(branchC, 225));
        Path br = new Path();
        br.moveTo(x, y);
        br.quadTo(x + len * 0.45f, y - len * 0.06f,
                x + len * 0.78f, y + len * 0.10f);
        cv.drawPath(br, p);
        p.setStrokeWidth(len * 0.016f);
        Path br2 = new Path();
        br2.moveTo(x + len * 0.36f, y - len * 0.02f);
        br2.quadTo(x + len * 0.55f, y - len * 0.16f,
                x + len * 0.74f, y - len * 0.20f);
        cv.drawPath(br2, p);
        p.setStrokeCap(Paint.Cap.BUTT);
        float[][] pos = {{0.16f, -0.015f}, {0.34f,
                0.03f}, {0.52f, -0.10f}, {0.66f,
                -0.165f}, {0.80f, 0.085f}, {0.95f,
                0.10f}};
        int n = Math.min(flowers, pos.length);
        for (int i = 0; i < n; i++) {
            drawBlossomFlower(cv, x + pos[i][0] * len,
                    y + pos[i][1] * len,
                    flowerR * (0.8f + (i % 3) * 0.22f),
                    p, petalC, centerC);
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** 牡丹：(cx, cy) 心、r 半径——三层叠瓣（外
     * 大瓣、中瓣、内卷瓣）+ 金芯。 */
    private static void drawPeonyFine(Canvas cv,
            float cx, float cy, float r, Paint p,
            int petalC) {
        if (r <= 0) {
            return;
        }
        p.setStyle(Paint.Style.FILL);
        int[] cnt = {7, 6, 5};
        for (int ring = 0; ring < 3; ring++) {
            float rr = r * (1f - ring * 0.26f);
            for (int i = 0; i < cnt[ring]; i++) {
                double a = Math.PI * 2 * i / cnt[ring]
                        + ring * 0.45;
                float px = cx + (float) Math.cos(a)
                        * rr * 0.42f;
                float py = cy + (float) Math.sin(a)
                        * rr * 0.42f;
                cv.save();
                cv.translate(px, py);
                cv.rotate((float) Math.toDegrees(a), 0,
                        0);
                p.setColor(mix(petalC, Color.WHITE,
                        ring * 0.16f));
                cv.drawOval(new RectF(-rr * 0.44f,
                        -rr * 0.26f, rr * 0.44f,
                        rr * 0.26f), p);
                cv.restore();
            }
        }
        p.setColor(0xFFF2C14E);
        cv.drawCircle(cx, cy, r * 0.13f, p);
        p.setStyle(Paint.Style.FILL);
    }

    /** 燕子：(cx, cy) 心、s=翼展——剪影：流线身 +
     * 长翼 + 燕尾（深 V）。 */
    private static void drawSwallowFine(Canvas cv,
            float cx, float cy, float s, Paint p,
            int color, int alpha) {
        if (s <= 0) {
            return;
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(color, alpha));
        Path body = new Path();
        body.moveTo(cx + s * 0.30f, cy - s * 0.02f);
        body.quadTo(cx + s * 0.05f, cy - s * 0.14f,
                cx - s * 0.18f, cy - s * 0.04f);
        // 左翼（长、后掠）。
        body.quadTo(cx - s * 0.44f, cy - s * 0.30f,
                cx - s * 0.52f, cy - s * 0.34f);
        body.quadTo(cx - s * 0.38f, cy - s * 0.06f,
                cx - s * 0.20f, cy + s * 0.03f);
        // 燕尾双叉。
        body.lineTo(cx - s * 0.34f, cy + s * 0.20f);
        body.lineTo(cx - s * 0.16f, cy + s * 0.07f);
        body.lineTo(cx - s * 0.10f, cy + s * 0.22f);
        body.quadTo(cx + s * 0.10f, cy + s * 0.10f,
                cx + s * 0.30f, cy - s * 0.02f);
        body.close();
        cv.drawPath(body, p);
        p.setStyle(Paint.Style.FILL);
    }

    /** 纸鸢：(cx, cy) 心、s=宽——菱面（双色对角）
     * + 尾飘两缕 + 斜线下垂至 (gx, gy)。 */
    private static void drawKiteFine(Canvas cv,
            float cx, float cy, float s, Paint p,
            int color, float gx, float gy, long tMs) {
        if (s <= 0) {
            return;
        }
        float sway = (float) Math.sin(tMs / 1700.0)
                * s * 0.05f;
        float kx = cx + sway;
        // 线。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(0.7f, s * 0.014f));
        p.setColor(withAlpha(0xFFF4F9FC, 130));
        Path line = new Path();
        line.moveTo(gx, gy);
        line.quadTo(gx + (kx - gx) * 0.4f,
                gy + (cy - gy) * 0.55f, kx,
                cy + s * 0.34f);
        cv.drawPath(line, p);
        // 尾飘。
        p.setColor(withAlpha(color, 170));
        for (int i = 0; i < 3; i++) {
            float ty = cy + s * (0.36f + i * 0.13f);
            float tx = kx + (float) Math.sin(
                    tMs / 900.0 + i * 1.4) * s * 0.05f;
            cv.drawLine(kx, cy + s * 0.30f
                            + i * s * 0.12f,
                    tx + s * 0.10f, ty, p);
            cv.drawLine(kx, cy + s * 0.30f
                            + i * s * 0.12f,
                    tx - s * 0.10f, ty, p);
        }
        // 菱面。
        p.setStyle(Paint.Style.FILL);
        Path left = new Path();
        left.moveTo(kx, cy - s * 0.36f);
        left.lineTo(kx - s * 0.34f, cy);
        left.lineTo(kx, cy + s * 0.36f);
        left.close();
        p.setColor(mix(color, Color.WHITE, 0.18f));
        cv.drawPath(left, p);
        Path right = new Path();
        right.moveTo(kx, cy - s * 0.36f);
        right.lineTo(kx + s * 0.34f, cy);
        right.lineTo(kx, cy + s * 0.36f);
        right.close();
        p.setColor(mix(color, 0xFF40260A, 0.15f));
        cv.drawPath(right, p);
        p.setStyle(Paint.Style.FILL);
    }

    /** 荷花：(cx, waterY) 水线、s=花宽——荷叶
     * （圆盘缺口 + 叶脉）+ 花（中瓣 + 侧瓣 + 外
     * 瓣，粉渐变两调）+ 莲芯。bud=true 时只画花
     * 苞 + 小叶。 */
    private static void drawLotusFine(Canvas cv,
            float cx, float waterY, float s, Paint p,
            int petalC, int leafC, boolean bud) {
        if (s <= 0) {
            return;
        }
        // 荷叶（花后、水线处）。
        p.setStyle(Paint.Style.FILL);
        p.setColor(mix(leafC, 0xFF0E2E16, 0.15f));
        Path pad = new Path();
        pad.moveTo(cx, waterY);
        pad.arcTo(new RectF(cx - s * 0.62f,
                waterY - s * 0.30f, cx + s * 0.62f,
                waterY + s * 0.30f), -200f, 235f);
        pad.close();
        cv.drawPath(pad, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(s * 0.012f);
        p.setColor(withAlpha(mix(leafC, Color.WHITE,
                0.3f), 110));
        for (int i = -2; i <= 2; i++) {
            cv.drawLine(cx, waterY, cx + i * s * 0.24f,
                    waterY - s * 0.20f, p);
        }
        p.setStyle(Paint.Style.FILL);
        if (bud) {
            // 花苞：闭合尖卵（两调）。
            Path b1 = new Path();
            b1.moveTo(cx, waterY - s * 0.62f);
            b1.quadTo(cx + s * 0.20f, waterY - s * 0.30f,
                    cx + s * 0.13f, waterY - s * 0.02f);
            b1.quadTo(cx, waterY + s * 0.06f,
                    cx - s * 0.13f, waterY - s * 0.02f);
            b1.quadTo(cx - s * 0.20f, waterY - s * 0.30f,
                    cx, waterY - s * 0.62f);
            b1.close();
            p.setColor(mix(petalC, Color.WHITE, 0.15f));
            cv.drawPath(b1, p);
            p.setColor(withAlpha(mix(petalC,
                    0xFF7A2A4A, 0.3f), 160));
            Path b2 = new Path();
            b2.moveTo(cx, waterY - s * 0.62f);
            b2.quadTo(cx + s * 0.07f, waterY - s * 0.30f,
                    cx + s * 0.045f, waterY - s * 0.04f);
            b2.quadTo(cx, waterY + s * 0.02f,
                    cx - s * 0.045f, waterY - s * 0.04f);
            b2.quadTo(cx - s * 0.07f, waterY - s * 0.30f,
                    cx, waterY - s * 0.62f);
            b2.close();
            cv.drawPath(b2, p);
            return;
        }
        // 花瓣：外两瓣、中两瓣、中瓣（尖卵路径）。
        float[][] petals = {{-0.34f, 0.34f, -24f},
                {0.34f, 0.34f, 24f}, {-0.18f, 0.46f,
                        -12f}, {0.18f, 0.46f, 12f},
                {0f, 0.56f, 0f}};
        for (float[] pt : petals) {
            float px = cx + pt[0] * s;
            float pTop = waterY - pt[1] * s;
            float pw = s * 0.17f;
            cv.save();
            cv.translate(px, waterY);
            cv.rotate(pt[2]);
            Path petal = new Path();
            petal.moveTo(0, pTop - waterY);
            petal.quadTo(pw, (pTop - waterY) * 0.45f,
                    pw * 0.55f, 0);
            petal.quadTo(0, -s * 0.05f, -pw * 0.55f, 0);
            petal.quadTo(-pw, (pTop - waterY) * 0.45f,
                    0, pTop - waterY);
            petal.close();
            p.setColor(pt[2] == 0f
                    ? mix(petalC, Color.WHITE, 0.28f)
                    : mix(petalC, Color.WHITE, 0.08f));
            cv.drawPath(petal, p);
            cv.restore();
        }
        // 莲芯。
        p.setColor(0xFFF2C14E);
        cv.drawOval(new RectF(cx - s * 0.075f,
                waterY - s * 0.20f, cx + s * 0.075f,
                waterY - s * 0.10f), p);
        p.setStyle(Paint.Style.FILL);
    }

    /** 竹丛：(x, baseY) 立、三秆错落——秆（节
     * 线）+ 节上斜叶。 */
    private static void drawBambooFine(Canvas cv,
            float x, float baseY, float h, Paint p,
            int greenC) {
        if (h <= 0) {
            return;
        }
        p.setStyle(Paint.Style.FILL);
        float[] off = {0f, 0.16f, -0.13f};
        float[] hh = {1f, 0.78f, 0.62f};
        for (int i = 0; i < 3; i++) {
            float sx = x + off[i] * h;
            float sh = h * hh[i];
            float sw = h * 0.020f;
            p.setColor(withAlpha(mix(greenC,
                    0xFF0E2E16, 0.12f), 225));
            cv.drawRect(sx - sw / 2f, baseY - sh,
                    sx + sw / 2f, baseY, p);
            // 节线 + 叶。
            p.setColor(withAlpha(mix(greenC,
                    Color.WHITE, 0.25f), 160));
            for (int k = 1; k <= 3; k++) {
                float ny = baseY - sh * k / 3.4f;
                cv.drawRect(sx - sw * 0.62f, ny,
                        sx + sw * 0.62f, ny + h * 0.008f,
                        p);
                // 叶：节上斜出细卵。
                cv.save();
                cv.translate(sx, ny);
                cv.rotate(i % 2 == 0 ? -38f : 38f);
                p.setColor(withAlpha(mix(greenC,
                        Color.WHITE, 0.12f), 205));
                cv.drawOval(new RectF(0, -h * 0.011f,
                        h * 0.085f, h * 0.011f), p);
                cv.restore();
            }
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** 雁阵：(cx, cy) 阵心、s=单雁翼展——五只小
     * 雁人字排（剪影弧线）。 */
    private static void drawGeeseFine(Canvas cv,
            float cx, float cy, float s, Paint p,
            int color, int alpha) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(Math.max(1f, s * 0.07f));
        p.setColor(withAlpha(color, alpha));
        float[][] pos = {{0f, 0f}, {-0.9f, 0.42f},
                {0.9f, 0.42f}, {-1.8f, 0.84f},
                {1.8f, 0.84f}};
        for (int i = 0; i < pos.length; i++) {
            float gx = cx + pos[i][0] * s;
            float gy = cy + pos[i][1] * s;
            float gs = s * (1f - i * 0.09f);
            Path g = new Path();
            g.moveTo(gx - gs / 2f, gy + gs * 0.16f);
            g.quadTo(gx - gs * 0.18f, gy - gs * 0.14f,
                    gx, gy);
            g.quadTo(gx + gs * 0.18f, gy - gs * 0.14f,
                    gx + gs / 2f, gy + gs * 0.16f);
            cv.drawPath(g, p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
    }

    /** 芦苇：(x, baseY) 立、高 h——秆 + 穗（沿轴
     * 细丝扇）+ 两叶。 */
    private static void drawReedFine(Canvas cv,
            float x, float baseY, float h, Paint p,
            int stemC, int plumeC) {
        if (h <= 0) {
            return;
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(h * 0.012f);
        p.setColor(withAlpha(stemC, 215));
        float topX = x + h * 0.05f;
        Path stem = new Path();
        stem.moveTo(x, baseY);
        stem.quadTo(x - h * 0.02f, baseY - h * 0.5f,
                topX, baseY - h);
        cv.drawPath(stem, p);
        // 穗：自顶段向下 0.42h 的细丝（两侧扇出）。
        p.setStrokeWidth(h * 0.006f);
        p.setColor(withAlpha(plumeC, 165));
        for (int i = 0; i < 9; i++) {
            float f = i / 8f;
            float sy = baseY - h * (1f - f * 0.40f);
            float sx = topX - h * 0.05f * f * 0.4f;
            float len = h * (0.10f - f * 0.045f);
            cv.drawLine(sx, sy, sx - len, sy - len
                    * 0.35f, p);
            cv.drawLine(sx, sy, sx + len, sy - len
                    * 0.35f, p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
    }

    /** 露珠：(cx, cy) 珠心、r 半径——叶脉弧托珠
     * （水滴形、纵向渐变 + 高光 + 底反光）。 */
    private static void drawDewFine(Canvas cv,
            float cx, float cy, float r, Paint p) {
        if (r <= 0) {
            return;
        }
        // 托叶弧。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(r * 0.14f);
        p.setColor(withAlpha(0xFF5E7A52, 220));
        Path blade = new Path();
        blade.moveTo(cx - r * 2.1f, cy + r * 1.15f);
        blade.quadTo(cx, cy + r * 0.55f,
                cx + r * 2.1f, cy + r * 1.05f);
        cv.drawPath(blade, p);
        // 珠体。
        p.setStyle(Paint.Style.FILL);
        Path drop = new Path();
        drop.moveTo(cx, cy - r * 1.25f);
        drop.quadTo(cx + r * 0.95f, cy + r * 0.1f,
                cx + r * 0.72f, cy + r * 0.62f);
        drop.quadTo(cx, cy + r * 1.05f,
                cx - r * 0.72f, cy + r * 0.62f);
        drop.quadTo(cx - r * 0.95f, cy + r * 0.1f,
                cx, cy - r * 1.25f);
        drop.close();
        p.setShader(new LinearGradient(cx, cy - r,
                cx, cy + r,
                new int[]{0xFFF2F8FA, 0xFFBFD8E2,
                        0xFF7FA0B4},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawPath(drop, p);
        p.setShader(null);
        p.setColor(withAlpha(0xFFFFFFFF, 200));
        cv.drawCircle(cx - r * 0.30f, cy - r * 0.30f,
                r * 0.20f, p);
        p.setColor(withAlpha(0xFFFFFFFF, 90));
        cv.drawCircle(cx + r * 0.26f, cy + r * 0.42f,
                r * 0.13f, p);
        p.setStyle(Paint.Style.FILL);
    }

    /** 枫叶：(cx, cy) 心、s=宽——五裂叶面（多边
     * 尖瓣轮廓）+ 叶脉 + 柄。 */
    private static void drawMapleFine(Canvas cv,
            float cx, float cy, float s, Paint p,
            int color) {
        if (s <= 0) {
            return;
        }
        // 五裂轮廓：尖/谷交替的 15 点星形叶（手工
        // 点列，相对坐标）。
        float[][] pts = {
                {0f, -0.52f}, {0.10f, -0.30f},
                {0.26f, -0.42f}, {0.28f, -0.20f},
                {0.50f, -0.22f}, {0.38f, -0.02f},
                {0.52f, 0.10f}, {0.30f, 0.14f},
                {0.34f, 0.34f}, {0.14f, 0.24f},
                {0.05f, 0.40f}, {-0.05f, 0.40f},
                {-0.14f, 0.24f}, {-0.34f, 0.34f},
                {-0.30f, 0.14f}, {-0.52f, 0.10f},
                {-0.38f, -0.02f}, {-0.50f, -0.22f},
                {-0.28f, -0.20f}, {-0.26f, -0.42f},
                {-0.10f, -0.30f}};
        Path leaf = new Path();
        for (int i = 0; i < pts.length; i++) {
            float px = cx + pts[i][0] * s;
            float py = cy + pts[i][1] * s;
            if (i == 0) {
                leaf.moveTo(px, py);
            } else {
                leaf.lineTo(px, py);
            }
        }
        leaf.close();
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(cx, cy - s / 2f,
                cx, cy + s / 2f,
                mix(color, Color.WHITE, 0.16f),
                mix(color, 0xFF3A1408, 0.22f),
                Shader.TileMode.CLAMP));
        cv.drawPath(leaf, p);
        p.setShader(null);
        // 叶脉 + 柄。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(0.8f, s * 0.016f));
        p.setColor(withAlpha(mix(color, 0xFF3A1408,
                0.4f), 150));
        float[][] veins = {{0f, -0.48f}, {0.46f,
                -0.18f}, {-0.46f, -0.18f}, {0.30f,
                0.30f}, {-0.30f, 0.30f}};
        for (float[] v : veins) {
            cv.drawLine(cx, cy + s * 0.30f,
                    cx + v[0] * s, cy + v[1] * s, p);
        }
        cv.drawLine(cx, cy + s * 0.36f, cx - s * 0.05f,
                cy + s * 0.56f, p);
        p.setStyle(Paint.Style.FILL);
    }

    /** 柿枝：自 (x, y) 向右下垂枝 + 三枚柿子
     * （橙圆 + 顶萼十字 + 高光）。 */
    private static void drawPersimmonFine(Canvas cv,
            float x, float y, float len, Paint p,
            int branchC) {
        if (len <= 0) {
            return;
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(len * 0.024f);
        p.setColor(withAlpha(branchC, 225));
        Path br = new Path();
        br.moveTo(x, y);
        br.quadTo(x + len * 0.5f, y + len * 0.05f,
                x + len, y + len * 0.22f);
        cv.drawPath(br, p);
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
        float[][] fr = {{0.26f, 0.10f, 1f}, {0.55f,
                0.16f, 0.82f}, {0.86f, 0.26f, 0.92f}};
        for (float[] f : fr) {
            float fx = x + f[0] * len;
            float fy = y + f[1] * len + len * 0.09f
                    * f[2];
            float fr2 = len * 0.085f * f[2];
            p.setShader(new LinearGradient(fx,
                    fy - fr2, fx, fy + fr2,
                    new int[]{0xFFF08A3E, 0xFFE06818,
                            0xFFB84A0C},
                    new float[]{0f, 0.55f, 1f},
                    Shader.TileMode.CLAMP));
            cv.drawCircle(fx, fy, fr2, p);
            p.setShader(null);
            // 萼：顶上四瓣小星（深绿）。
            p.setColor(0xFF4A6428);
            for (int k = 0; k < 4; k++) {
                double a = Math.PI / 2 * k + 0.4;
                cv.drawCircle(fx + (float) Math.cos(a)
                                * fr2 * 0.30f,
                        fy - fr2 * 0.88f
                                + (float) Math.sin(a)
                                        * fr2 * 0.16f,
                        fr2 * 0.20f, p);
            }
            p.setColor(withAlpha(0xFFFFFFFF, 120));
            cv.drawCircle(fx - fr2 * 0.34f,
                    fy - fr2 * 0.36f, fr2 * 0.22f, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** 水滴：(cx, topY) 尖、h=高——滴形（渐变蓝
     * 白 + 高光）。 */
    private static void drawDropFine(Canvas cv,
            float cx, float topY, float h, Paint p) {
        if (h <= 0) {
            return;
        }
        Path drop = new Path();
        drop.moveTo(cx, topY);
        drop.quadTo(cx + h * 0.42f, topY + h * 0.62f,
                cx + h * 0.30f, topY + h * 0.82f);
        drop.quadTo(cx, topY + h * 1.02f,
                cx - h * 0.30f, topY + h * 0.82f);
        drop.quadTo(cx - h * 0.42f, topY + h * 0.62f,
                cx, topY);
        drop.close();
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(cx, topY, cx,
                topY + h,
                new int[]{0xFFDCEBF5, 0xFF8FB4CC,
                        0xFF4E7FA0},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawPath(drop, p);
        p.setShader(null);
        p.setColor(withAlpha(0xFFFFFFFF, 170));
        cv.drawCircle(cx - h * 0.13f, topY + h * 0.62f,
                h * 0.075f, p);
        p.setStyle(Paint.Style.FILL);
    }

    /** 蝉：(cx, cy) 心、s=长——身（深褐卵）+ 头
     * 眼点 + 翅（半透大卵斜覆）。栖枝由调用方画。 */
    private static void drawCicadaFine(Canvas cv,
            float cx, float cy, float s, Paint p) {
        if (s <= 0) {
            return;
        }
        p.setStyle(Paint.Style.FILL);
        cv.save();
        cv.rotate(24f, cx, cy);
        // 翅（先、半透）。
        p.setColor(withAlpha(0xFFEAF2E8, 105));
        cv.drawOval(new RectF(cx - s * 0.10f,
                cy - s * 0.62f, cx + s * 0.30f,
                cy + s * 0.30f), p);
        // 身。
        p.setColor(0xFF4A3418);
        cv.drawOval(new RectF(cx - s * 0.20f,
                cy - s * 0.34f, cx + s * 0.20f,
                cy + s * 0.36f), p);
        // 头 + 眼。
        p.setColor(0xFF33240E);
        cv.drawOval(new RectF(cx - s * 0.21f,
                cy - s * 0.46f, cx + s * 0.21f,
                cy - s * 0.24f), p);
        p.setColor(0xFF8A2A1A);
        cv.drawCircle(cx - s * 0.13f, cy - s * 0.36f,
                s * 0.045f, p);
        cv.drawCircle(cx + s * 0.13f, cy - s * 0.36f,
                s * 0.045f, p);
        cv.restore();
        p.setStyle(Paint.Style.FILL);
    }

    // ---------- 节气季节模板 + 逐节前景 ----------

    /** 节气季节号：0 春 / 1 夏 / 2 秋 / 3 冬。 */
    private static int termSeason(String id) {
        switch (id) {
            case "lichun":
            case "yushui":
            case "jingzhe":
            case "chunfen":
            case "qingmingt":
            case "guyu":
                return 0;
            case "lixia":
            case "xiaoman":
            case "mangzhong":
            case "xiazhi":
            case "xiaoshu":
            case "dashu":
                return 1;
            case "liqiu":
            case "chushu":
            case "bailu":
            case "qiufen":
            case "hanlu":
            case "shuangjiang":
                return 2;
            default:
                return 3;
        }
    }

    /** v1158 乙批边框（14/帧）：四角当节边饰
     * 元素 + 上下缘主色点列 10 轮替明灭——皮
     * 边框在场、原边框退场（宿主口径），四
     * 角全包。 */
    private static void drawTermBorder(Canvas cv,
            Rect b, Skin skin, float density,
            Paint p, long tMs, int decoElem) {
        float w = b.width();
        float h = b.height();
        float u = density;
        float[][] cnr = {{0.028f, 0.04f},
                {0.972f, 0.04f}, {0.028f, 0.96f},
                {0.972f, 0.96f}};
        for (int i = 0; i < 4; i++) {
            float tw = 0.5f + 0.5f * (float) Math
                    .sin(tMs * 2 * Math.PI / 2800.0
                            + i * 1.7f);
            int sv = cv.save();
            cv.translate(b.left + w * cnr[i][0],
                    b.top + h * cnr[i][1]);
            cv.rotate((float) Math.sin(tMs / 1300.0
                    + i * 1.9f) * 8f);
            drawElement(cv, 0, 0, u * 6.4f,
                    decoElem,
                    withAlpha(skin.accent2 != 0
                            ? skin.accent2
                            : skin.accent,
                            Math.round(150f
                                    + 80f * tw)),
                    withAlpha(skin.accent,
                            Math.round(100f
                                    + 60f * tw)), p);
            cv.restoreToCount(sv);
        }
        int lit = (int) ((tMs / 560L) % 10L);
        for (int i = 0; i < 10; i++) {
            boolean on = i == lit
                    || i == (lit + 9) % 10;
            float gx = b.left + w * (0.09f
                    + i * 0.0911f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(withAlpha(skin.accent,
                    on ? 190 : 64));
            cv.drawCircle(gx, b.top + u * 2.6f,
                    u * 1.3f, p);
            p.setColor(withAlpha(skin.accent2 != 0
                    ? skin.accent2 : skin.accent,
                    on ? 150 : 50));
            cv.drawCircle(gx, b.bottom - u * 2.6f,
                    u * 1.3f, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** v1158 乙批：节气抽签 8 款升三级动态景
     * ——整幅多层动态景（构图/动态按预览逐款
     * 定版），动只走景自身：本路不带 FX 覆
     * 盖层、不带点击特效（三级口径，覆盖层
     * 画家表里本就没有节气）。图元账（景+
     * 飘+边框 14、药丸另计）：立春 64 / 雨
     * 水 62 / 芒种 68 / 小暑 68 / 立秋 58 /
     * 寒露 66 / 冬至 62 / 小寒 66（预览总账
     * 88/88/94/94/84/94/84/94 减去不施工的
     * 覆盖层 12/14/12/12/12/14/12/14 与药丸
     * 边饰后的景侧口径）。 */
    static void drawTermEpicScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        float u = density;
        int save = refClip(cv, b, radiusPx);
        refSky(cv, b, p, skin.sceneTop,
                mix(skin.sceneTop, skin.sceneBottom,
                        0.55f),
                skin.sceneBottom);
        p.setStyle(Paint.Style.FILL);
        switch (skin.id) {
            case "lichun": {
                // 下 1/3 冻河冰面 + 裂纹 8（静底）。
                p.setColor(withAlpha(0xFFDCE9E2,
                        46));
                cv.drawRect(b.left, b.bottom - h
                        * 0.32f, b.right, b.bottom, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(u * 0.8f);
                p.setColor(withAlpha(0xFFBFD8CC,
                        90));
                for (int i = 0; i < 8; i++) {
                    float cx = b.left + w * (0.08f
                            + fxSeed(i, 0.31f) * 0.84f);
                    float cy = b.bottom - h * (0.06f
                            + fxSeed(i, 0.57f) * 0.22f);
                    cv.drawLine(cx, cy, cx + (fxSeed(
                            i, 0.83f) - 0.5f) * w
                            * 0.16f, cy + h * 0.05f,
                            p);
                    cv.drawLine(cx, cy, cx + (fxSeed(
                            i, 0.19f) - 0.5f) * w
                            * 0.10f, cy - h * 0.04f,
                            p);
                }
                p.setStyle(Paint.Style.FILL);
                // 东风气流带 3 道横贯中景缓漂。
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                for (int i = 0; i < 3; i++) {
                    float ph = ((tMs + i * 2600L)
                            % 7800L) / 7800f;
                    float cx = b.left - w * 0.06f
                            + ph * w * 1.12f;
                    float cy = b.top + h * (0.30f
                            + i * 0.13f);
                    p.setStrokeWidth(u * 1.6f);
                    p.setColor(withAlpha(0xFFA8D8A0,
                            Math.round(64f
                                    * sinEnv(ph))));
                    cv.drawLine(cx - w * 0.07f, cy,
                            cx + w * 0.07f, cy
                                    - h * 0.012f, p);
                }
                p.setStrokeCap(Paint.Cap.BUTT);
                p.setStyle(Paint.Style.FILL);
                // 右上梅枝（枝 1 + 花 5）轻摆。
                float swayB = (float) Math.sin(tMs
                        * 2 * Math.PI / 3400.0)
                        * u * 1.6f;
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(u * 1.8f);
                p.setColor(withAlpha(0xFF4A3423,
                        220));
                cv.drawLine(b.right - w * 0.02f,
                        b.top + h * 0.03f,
                        b.right - w * 0.20f + swayB,
                        b.top + h * 0.13f, p);
                p.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 5; i++) {
                    float fx = b.right - w * (0.07f
                            + i * 0.032f) + swayB
                            * (1f - i * 0.12f);
                    float fy = b.top + h * (0.055f
                            + i * 0.021f);
                    drawElement(cv, fx, fy, u * 5f,
                            EL_PLUM,
                            withAlpha(0xFFF2C4CE,
                                    210),
                            withAlpha(0xFFD98AA6,
                                    170), p);
                }
                // 嫩芽 8 自裂缝探出、随风摇曳。
                for (int i = 0; i < 8; i++) {
                    float gx = b.left + w * (0.10f
                            + fxSeed(i, 0.43f) * 0.8f);
                    float gy = b.bottom - h * (0.05f
                            + fxSeed(i, 0.71f) * 0.2f);
                    int sv = cv.save();
                    cv.translate(gx, gy);
                    cv.rotate((float) Math.sin(tMs
                            / 1200.0 + i * 1.4f)
                            * 10f);
                    drawElement(cv, 0, 0, u * 6.4f,
                            EL_SPROUT,
                            withAlpha(0xFFA8D8A0, 225),
                            withAlpha(0xFF6FA287, 190),
                            p);
                    cv.restoreToCount(sv);
                }
                // 飘：嫩绿光尘 16 顺风横飘。
                for (int i = 0; i < 16; i++) {
                    float sd = fxSeed(i, 0.61f);
                    float ph = ((tMs + (long) (sd
                            * 9000f)) % 9000L)
                            / 9000f;
                    float px = b.left - w * 0.03f
                            + ph * w * 1.06f;
                    float py = b.top + h * (0.12f
                            + fxSeed(i, 0.89f) * 0.6f)
                            + (float) Math.sin(ph
                                    * 5f + sd * 6.28f)
                                    * u * 4f;
                    p.setColor(withAlpha(0xFFA8D8A0,
                            Math.round(80f
                                    * sinEnv(ph))));
                    cv.drawCircle(px, py, u * (0.9f
                            + (i % 3) * 0.3f), p);
                }
                drawTermBorder(cv, b, skin, density,
                        p, tMs, EL_SPROUT);
                break;
            }
            case "yushui": {
                // 下部湿土带 + 幼苗成行 8 轻晃。
                p.setColor(withAlpha(0xFF0E1E30,
                        120));
                cv.drawRect(b.left, b.bottom - h
                        * 0.26f, b.right, b.bottom, p);
                for (int i = 0; i < 8; i++) {
                    float gx = b.left + w * (0.08f
                            + i * 0.115f);
                    float gy = b.bottom - h * (0.10f
                            + (i % 3) * 0.045f);
                    int sv = cv.save();
                    cv.translate(gx, gy);
                    cv.rotate((float) Math.sin(tMs
                            / 1000.0 + i * 1.2f)
                            * 7f);
                    drawElement(cv, 0, 0, u * 6f,
                            EL_SPROUT,
                            withAlpha(0xFFA9CFE8, 200),
                            withAlpha(0xFF7FA86B, 190),
                            p);
                    cv.restoreToCount(sv);
                }
                // 涟漪 8 层层扩散（底带水面）。
                p.setStyle(Paint.Style.STROKE);
                for (int i = 0; i < 8; i++) {
                    float sd = fxSeed(i, 0.37f);
                    float ph = ((tMs + (long) (sd
                            * 2100f)) % 2100L)
                            / 2100f;
                    float ease = 1f - (1f - ph)
                            * (1f - ph);
                    float cx = b.left + w * fxSeed(i,
                            0.67f);
                    float cy = b.bottom - h * (0.04f
                            + fxSeed(i, 0.91f) * 0.16f);
                    p.setStrokeWidth(u * 0.9f);
                    p.setColor(withAlpha(0xFFA9CFE8,
                            Math.round(80f
                                    * (1f - ph))));
                    int sv = cv.save();
                    cv.translate(cx, cy);
                    cv.scale(1f, 0.36f);
                    cv.drawCircle(0, 0, u * (2f
                            + ease * 10f), p);
                    cv.restoreToCount(sv);
                }
                p.setStyle(Paint.Style.FILL);
                // 雨丝主层 12 + 细层 18 斜落。
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                for (int i = 0; i < 12; i++) {
                    float sd = fxSeed(i, 0.23f);
                    float ph = ((tMs + (long) (sd
                            * 1500f)) % 1500L)
                            / 1500f;
                    float px = b.left + w * fxSeed(i,
                            0.53f) + ph * w * 0.05f;
                    float py = b.top - h * 0.05f
                            + ph * h * 1.05f;
                    p.setStrokeWidth(u * 1.1f);
                    p.setColor(withAlpha(0xFFA9CFE8,
                            Math.round(96f
                                    * sinEnv(ph * 0.9f
                                            + 0.05f))));
                    cv.drawLine(px + u * 2f,
                            py - u * 6.4f,
                            px - u * 2f,
                            py + u * 6.4f, p);
                }
                for (int i = 0; i < 18; i++) {
                    float sd = fxSeed(i, 0.77f);
                    float ph = ((tMs + (long) (sd
                            * 1900f)) % 1900L)
                            / 1900f;
                    float px = b.left + w * fxSeed(i,
                            0.29f) + ph * w * 0.045f;
                    float py = b.top - h * 0.04f
                            + ph * h * 1.04f;
                    p.setStrokeWidth(u * 0.7f);
                    p.setColor(withAlpha(0xFF8FB4CC,
                            Math.round(60f
                                    * sinEnv(ph * 0.9f
                                            + 0.05f))));
                    cv.drawLine(px + u * 1.5f,
                            py - u * 4.6f,
                            px - u * 1.5f,
                            py + u * 4.6f, p);
                }
                p.setStrokeCap(Paint.Cap.BUTT);
                p.setStyle(Paint.Style.FILL);
                drawTermBorder(cv, b, skin, density,
                        p, tMs, EL_DROP);
                break;
            }
            case "mangzhong": {
                // 斜切双色：上麦金、下秧绿（斜
                // 分光线 1 段沿界）。
                Path wheatZone = new Path();
                wheatZone.moveTo(b.left, b.top);
                wheatZone.lineTo(b.right, b.top);
                wheatZone.lineTo(b.right,
                        b.top + h * 0.30f);
                wheatZone.lineTo(b.left,
                        b.top + h * 0.52f);
                wheatZone.close();
                p.setColor(withAlpha(0xFFD9B45B,
                        40));
                cv.drawPath(wheatZone, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(u * 1.4f);
                p.setColor(withAlpha(0xFFF2CE84,
                        130));
                cv.drawLine(b.left, b.top + h * 0.52f,
                        b.right, b.top + h * 0.30f,
                        p);
                p.setStyle(Paint.Style.FILL);
                // 麦穗成行 12（上半、轻摇）。
                for (int i = 0; i < 12; i++) {
                    float gx = b.left + w * (0.07f
                            + (i % 6) * 0.165f);
                    float gy = b.top + h * (0.16f
                            + (i / 6) * 0.17f)
                            - (gx - b.left) / w
                                    * h * 0.10f;
                    int sv = cv.save();
                    cv.translate(gx, gy);
                    cv.rotate((float) Math.sin(tMs
                            / 1300.0 + i * 1.1f)
                            * 6f);
                    drawElement(cv, 0, 0, u * 7.6f,
                            EL_WHEAT,
                            withAlpha(0xFFF2CE84, 225),
                            withAlpha(0xFFD9B45B, 190),
                            p);
                    cv.restoreToCount(sv);
                }
                // 秧苗成行 12（下半、轻摇）+ 涟
                // 漪 6（秧田水面）。
                for (int i = 0; i < 12; i++) {
                    float gx = b.left + w * (0.07f
                            + (i % 6) * 0.165f);
                    float gy = b.bottom - h * (0.10f
                            + (i / 6) * 0.13f);
                    int sv = cv.save();
                    cv.translate(gx, gy);
                    cv.rotate((float) Math.sin(tMs
                            / 1100.0 + i * 1.3f)
                            * 6f);
                    drawElement(cv, 0, 0, u * 6.6f,
                            EL_SPROUT,
                            withAlpha(0xFFBFE8C8, 220),
                            withAlpha(0xFF7FBF8F, 185),
                            p);
                    cv.restoreToCount(sv);
                }
                p.setStyle(Paint.Style.STROKE);
                for (int i = 0; i < 6; i++) {
                    float sd = fxSeed(i, 0.47f);
                    float ph = ((tMs + (long) (sd
                            * 2400f)) % 2400L)
                            / 2400f;
                    float ease = 1f - (1f - ph)
                            * (1f - ph);
                    float cx = b.left + w * fxSeed(i,
                            0.73f);
                    float cy = b.bottom - h * (0.05f
                            + fxSeed(i, 0.17f) * 0.2f);
                    p.setStrokeWidth(u * 0.9f);
                    p.setColor(withAlpha(0xFFBFE8C8,
                            Math.round(70f
                                    * (1f - ph))));
                    int sv = cv.save();
                    cv.translate(cx, cy);
                    cv.scale(1f, 0.36f);
                    cv.drawCircle(0, 0, u * (2f
                            + ease * 9f), p);
                    cv.restoreToCount(sv);
                }
                p.setStyle(Paint.Style.FILL);
                // 飘：金色麦尘 16 斜落。
                for (int i = 0; i < 16; i++) {
                    float sd = fxSeed(i, 0.59f);
                    float ph = ((tMs + (long) (sd
                            * 8000f)) % 8000L)
                            / 8000f;
                    float px = b.left + w * fxSeed(i,
                            0.81f) + ph * w * 0.05f;
                    float py = b.top + ph * h * 0.94f;
                    p.setColor(withAlpha(0xFFF2CE84,
                            Math.round(85f
                                    * sinEnv(ph))));
                    cv.drawCircle(px, py, u * (0.9f
                            + (i % 3) * 0.3f), p);
                }
                drawTermBorder(cv, b, skin, density,
                        p, tMs, EL_WHEAT);
                break;
            }
            case "xiaoshu": {
                // 右上落日（晕 3 级）。
                float sunX = b.left + w * 0.80f;
                float sunY = b.top + h * 0.16f;
                for (int i = 0; i < 3; i++) {
                    drawFxGlow(cv, sunX, sunY,
                            w * (0.05f + i * 0.045f),
                            0xFFF2A65C, Math.round(
                                    60f - i * 16f), p);
                }
                p.setColor(0xFFF6C98A);
                cv.drawCircle(sunX, sunY, w * 0.036f,
                        p);
                // 下半荷叶铺满：两层叶 8+8（缓
                // 浮）+ 粉荷 3 + 花苞 3。
                for (int layer = 0; layer < 2;
                        layer++) {
                    for (int i = 0; i < 8; i++) {
                        float gx = b.left + w * (0.06f
                                + i * 0.125f);
                        float gy = b.bottom - h
                                * (0.05f + layer * 0.10f)
                                + (float) Math.sin(
                                        tMs / 1600.0
                                                + i * 1.2f
                                                + layer)
                                        * u * 1.2f;
                        p.setColor(withAlpha(
                                layer == 0
                                        ? 0xFF2E5C43
                                        : 0xFF3E7A56,
                                235));
                        cv.drawOval(new RectF(
                                gx - u * 8.6f,
                                gy - u * 3.4f,
                                gx + u * 8.6f,
                                gy + u * 3.4f), p);
                    }
                }
                for (int i = 0; i < 3; i++) {
                    float gx = b.left + w * (0.22f
                            + i * 0.27f);
                    float gy = b.bottom - h * 0.235f
                            + (float) Math.sin(tMs
                                    / 1500.0 + i * 2f)
                                    * u * 1.1f;
                    drawElement(cv, gx, gy, u * 9f,
                            EL_LOTUS,
                            withAlpha(0xFFF6C0AE, 230),
                            withAlpha(0xFFE88AA4, 190),
                            p);
                }
                for (int i = 0; i < 3; i++) {
                    float gx = b.left + w * (0.36f
                            + i * 0.24f);
                    float gy = b.bottom - h * 0.19f;
                    drawElement(cv, gx, gy, u * 5.6f,
                            EL_FLOWER,
                            withAlpha(0xFFF6C0AE, 200),
                            withAlpha(0xFFE88AA4, 160),
                            p);
                }
                // 蜻蜓悬停微移 1（双翅 + 身）。
                float dfX = b.left + w * 0.60f
                        + (float) Math.sin(tMs
                                / 900.0) * w * 0.012f;
                float dfY = b.top + h * 0.40f
                        + (float) Math.sin(tMs
                                / 700.0) * u * 2f;
                p.setColor(withAlpha(0xFFBFE0F2,
                        130));
                cv.drawOval(new RectF(dfX - u * 4.6f,
                        dfY - u * 1.5f, dfX - u * 0.4f,
                        dfY + u * 0.8f), p);
                cv.drawOval(new RectF(dfX + u * 0.4f,
                        dfY - u * 1.5f, dfX + u * 4.6f,
                        dfY + u * 0.8f), p);
                p.setColor(withAlpha(0xFF7A4A5C,
                        230));
                cv.drawOval(new RectF(dfX - u * 0.8f,
                        dfY - u * 0.7f, dfX + u * 2.8f,
                        dfY + u * 0.7f), p);
                // 热气波纹 6 上涌明灭 + 水面涟
                // 漪 6。
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                for (int i = 0; i < 6; i++) {
                    float sd = fxSeed(i, 0.41f);
                    float ph = ((tMs + (long) (sd
                            * 5000f)) % 5000L)
                            / 5000f;
                    float cx = b.left + w * (0.14f
                            + fxSeed(i, 0.69f) * 0.7f);
                    float cy = b.bottom - h * 0.16f
                            - ph * h * 0.34f;
                    p.setStrokeWidth(u * 1f);
                    p.setColor(withAlpha(0xFFF6C0AE,
                            Math.round(50f
                                    * sinEnv(ph))));
                    cv.drawLine(cx - u * 3f, cy,
                            cx + u * 3f, cy, p);
                }
                for (int i = 0; i < 6; i++) {
                    float sd = fxSeed(i, 0.87f);
                    float ph = ((tMs + (long) (sd
                            * 2300f)) % 2300L)
                            / 2300f;
                    float ease = 1f - (1f - ph)
                            * (1f - ph);
                    float cx = b.left + w * fxSeed(i,
                            0.31f);
                    float cy = b.bottom - h * (0.035f
                            + fxSeed(i, 0.55f) * 0.1f);
                    p.setStrokeWidth(u * 0.9f);
                    p.setColor(withAlpha(0xFFF6C0AE,
                            Math.round(64f
                                    * (1f - ph))));
                    int sv = cv.save();
                    cv.translate(cx, cy);
                    cv.scale(1f, 0.36f);
                    cv.drawCircle(0, 0, u * (2f
                            + ease * 8.6f), p);
                    cv.restoreToCount(sv);
                }
                p.setStrokeCap(Paint.Cap.BUTT);
                p.setStyle(Paint.Style.FILL);
                // 飘：暖色光尘 16 自下而上。
                for (int i = 0; i < 16; i++) {
                    float sd = fxSeed(i, 0.63f);
                    float ph = ((tMs + (long) (sd
                            * 8500f)) % 8500L)
                            / 8500f;
                    float px = b.left + w * fxSeed(i,
                            0.27f) + (float) Math
                                    .sin(ph * 5f
                                            + sd * 6.28f)
                                    * u * 4f;
                    float py = b.bottom - ph
                            * h * 0.96f;
                    p.setColor(withAlpha(0xFFF2C4A0,
                            Math.round(78f
                                    * sinEnv(ph))));
                    cv.drawCircle(px, py, u * (0.9f
                            + (i % 3) * 0.3f), p);
                }
                drawTermBorder(cv, b, skin, density,
                        p, tMs, EL_LOTUS);
                break;
            }
            case "liqiu": {
                // 右上淡月（盘 + 晕、呼吸）。
                float mBr = 0.5f + 0.5f
                        * (float) Math.sin(tMs
                                * 2 * Math.PI / 6000.0);
                drawFxGlow(cv, b.left + w * 0.84f,
                        b.top + h * 0.15f, w * 0.075f,
                        0xFFF6D29A, Math.round(30f
                                + 22f * mBr), p);
                p.setColor(withAlpha(0xFFF4E8CC,
                        235));
                cv.drawCircle(b.left + w * 0.84f,
                        b.top + h * 0.15f, w * 0.030f,
                        p);
                // 下部草色转黄带 + 草茎 12。
                p.setColor(withAlpha(0xFF8A6A2E,
                        52));
                cv.drawRect(b.left, b.bottom - h
                        * 0.20f, b.right, b.bottom, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                for (int i = 0; i < 12; i++) {
                    float gx = b.left + w * (0.05f
                            + i * 0.082f);
                    float sway = (float) Math.sin(
                            tMs / 1400.0 + i * 1.1f)
                            * u * 1.6f;
                    p.setStrokeWidth(u * 1f);
                    p.setColor(withAlpha(
                            i % 3 == 0 ? 0xFFF6D29A
                                    : 0xFFB98A4A, 130));
                    cv.drawLine(gx, b.bottom - h
                            * 0.02f, gx + sway,
                            b.bottom - h * (0.10f
                                    + (i % 3) * 0.025f),
                            p);
                }
                p.setStrokeCap(Paint.Cap.BUTT);
                p.setStyle(Paint.Style.FILL);
                // 大梧桐叶中景缓摇（将落未落）+
                // 左下呼应小叶。
                int sv = cv.save();
                cv.translate(b.left + w * 0.46f,
                        b.top + h * 0.44f);
                cv.rotate(-18f + (float) Math.sin(
                        tMs * 2 * Math.PI / 5200.0)
                        * 5f);
                drawElement(cv, 0, 0, u * 30f,
                        EL_LEAF, withAlpha(0xFFF6D29A,
                                235),
                        withAlpha(0xFFD9A75E, 200),
                        p);
                cv.restoreToCount(sv);
                int sv2 = cv.save();
                cv.translate(b.left + w * 0.16f,
                        b.bottom - h * 0.30f);
                cv.rotate(24f + (float) Math.sin(
                        tMs * 2 * Math.PI / 4600.0)
                        * 6f);
                drawElement(cv, 0, 0, u * 15f,
                        EL_LEAF, withAlpha(0xFFE8B96A,
                                220),
                        withAlpha(0xFFC98A3D, 185),
                        p);
                cv.restoreToCount(sv2);
                // 飘：小叶 12 打旋飘落 + 金尘 14
                // （飘账 14 取金尘、小叶计景层）。
                for (int i = 0; i < 12; i++) {
                    float sd = fxSeed(i, 0.49f);
                    float ph = ((tMs + (long) (sd
                            * 11000f)) % 11000L)
                            / 11000f;
                    float px = b.left + w * fxSeed(i,
                            0.71f) + (float) Math
                                    .sin(ph * 6f
                                            + sd * 6.28f)
                                    * u * 7f;
                    float py = b.top - h * 0.03f
                            + ph * h * 1.0f;
                    int svv = cv.save();
                    cv.translate(px, py);
                    cv.rotate(ph * 240f + sd * 120f);
                    drawElement(cv, 0, 0, u * 5.4f,
                            EL_LEAF,
                            withAlpha(0xFFF6D29A,
                                    Math.round(170f
                                            * sinEnv(
                                                    ph))),
                            withAlpha(0xFFD9A75E,
                                    Math.round(130f
                                            * sinEnv(
                                                    ph))),
                            p);
                    cv.restoreToCount(svv);
                }
                for (int i = 0; i < 14; i++) {
                    float sd = fxSeed(i, 0.93f);
                    float ph = ((tMs + (long) (sd
                            * 9500f)) % 9500L)
                            / 9500f;
                    float px = b.left + w * fxSeed(i,
                            0.37f);
                    float py = b.top + ph * h * 0.95f;
                    p.setColor(withAlpha(0xFFF6D29A,
                            Math.round(66f
                                    * sinEnv(ph))));
                    cv.drawCircle(px, py, u * 0.9f,
                            p);
                }
                drawTermBorder(cv, b, skin, density,
                        p, tMs, EL_LEAF);
                break;
            }
            case "hanlu": {
                // 下部霜白地面 + 草尖霜 8。
                p.setColor(withAlpha(0xFFEDF1F2,
                        54));
                cv.drawRect(b.left, b.bottom - h
                        * 0.24f, b.right, b.bottom, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                for (int i = 0; i < 8; i++) {
                    float gx = b.left + w * (0.07f
                            + i * 0.12f);
                    p.setStrokeWidth(u * 1f);
                    p.setColor(withAlpha(0xFFF2F7FA,
                            150));
                    cv.drawLine(gx, b.bottom - h
                            * 0.03f, gx + u * 1.2f,
                            b.bottom - h * (0.10f
                                    + (i % 3) * 0.02f),
                            p);
                }
                p.setStrokeCap(Paint.Cap.BUTT);
                p.setStyle(Paint.Style.FILL);
                // 左上红枫枝（枝 1 + 枫叶 10 轻
                // 摆）。
                float swayB = (float) Math.sin(tMs
                        * 2 * Math.PI / 3600.0)
                        * u * 1.5f;
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(u * 2f);
                p.setColor(withAlpha(0xFF3A2418,
                        225));
                cv.drawLine(b.left - w * 0.02f,
                        b.top + h * 0.02f,
                        b.left + w * 0.24f + swayB,
                        b.top + h * 0.15f, p);
                p.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 10; i++) {
                    float gx = b.left + w * (0.03f
                            + fxSeed(i, 0.43f) * 0.24f)
                            + swayB * (0.4f
                                    + fxSeed(i, 0.67f)
                                            * 0.6f);
                    float gy = b.top + h * (0.04f
                            + fxSeed(i, 0.79f) * 0.15f);
                    int sv = cv.save();
                    cv.translate(gx, gy);
                    cv.rotate((float) Math.sin(tMs
                            / 1200.0 + i * 1.5f)
                            * 9f);
                    drawElement(cv, 0, 0, u * 6.6f,
                            EL_LEAF,
                            withAlpha(i % 3 == 0
                                    ? 0xFFE87A4A
                                    : 0xFFD95F36, 225),
                            withAlpha(0xFFB3543F, 190),
                            p);
                    cv.restoreToCount(sv);
                }
                // 雁阵 5 横空缓漂。
                float geesePh = (tMs % 18000L)
                        / 18000f;
                if (geesePh < 0.6f) {
                    float gp = geesePh / 0.6f;
                    float leadX = b.left - w * 0.06f
                            + gp * w * 1.16f;
                    float leadY = b.top + h * 0.24f;
                    for (int i = 0; i < 5; i++) {
                        int rank = (i + 1) / 2;
                        float gx = leadX - rank
                                * w * 0.05f;
                        float gy = leadY + (i == 0
                                ? 0 : rank * h * 0.018f);
                        float flap = (float) Math
                                .sin(tMs * 2 * Math.PI
                                        / 540.0
                                        + i * 0.9f);
                        int sv = cv.save();
                        cv.translate(gx, gy);
                        cv.scale(1f, 0.7f + 0.3f
                                * Math.abs(flap));
                        p.setColor(withAlpha(
                                0xFF101E30, 185));
                        cv.drawOval(new RectF(
                                -u * 2.4f, -u * 1f,
                                u * 2.4f, u * 1f), p);
                        cv.restoreToCount(sv);
                    }
                }
                // 霜晶 8 明灭（地面/草尖）。
                for (int i = 0; i < 8; i++) {
                    float tw = 0.5f + 0.5f
                            * (float) Math.sin(tMs
                                    * 2 * Math.PI
                                    / (2400.0 + i * 160.0)
                                    + i * 1.8f);
                    float gx = b.left + w * fxSeed(i,
                            0.57f);
                    float gy = b.bottom - h * (0.04f
                            + fxSeed(i, 0.23f) * 0.17f);
                    drawStar4(cv, gx, gy, u * (1.8f
                            + 1f * tw), 0xFFF2F7FA,
                            Math.round(70f
                                    + 100f * tw), p);
                }
                // 飘：红叶 8 + 霜尘 8 同落。
                for (int i = 0; i < 8; i++) {
                    float sd = fxSeed(i, 0.71f);
                    float ph = ((tMs + (long) (sd
                            * 10500f)) % 10500L)
                            / 10500f;
                    float px = b.left + w * fxSeed(i,
                            0.33f) + (float) Math
                                    .sin(ph * 5f
                                            + sd * 6.28f)
                                    * u * 6f;
                    float py = b.top - h * 0.03f
                            + ph * h * 1.0f;
                    int sv = cv.save();
                    cv.translate(px, py);
                    cv.rotate(ph * 200f + sd * 100f);
                    drawElement(cv, 0, 0, u * 5.6f,
                            EL_LEAF,
                            withAlpha(0xFFE87A4A,
                                    Math.round(160f
                                            * sinEnv(
                                                    ph))),
                            withAlpha(0xFFB3543F,
                                    Math.round(120f
                                            * sinEnv(
                                                    ph))),
                            p);
                    cv.restoreToCount(sv);
                }
                for (int i = 0; i < 8; i++) {
                    float sd = fxSeed(i, 0.97f);
                    float ph = ((tMs + (long) (sd
                            * 9000f)) % 9000L)
                            / 9000f;
                    float px = b.left + w * fxSeed(i,
                            0.61f);
                    float py = b.top + ph * h * 0.96f;
                    p.setColor(withAlpha(0xFFF2F7FA,
                            Math.round(80f
                                    * sinEnv(ph))));
                    cv.drawCircle(px, py, u * 0.9f,
                            p);
                }
                drawTermBorder(cv, b, skin, density,
                        p, tMs, EL_ICE);
                break;
            }
            case "dongzhi": {
                // 虚线日轨低弧（虚线 1 + 刻度 9）
                // + 太阳贴地平线（盘 + 晕 2、缓
                // 呼吸）。
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(u * 1.1f);
                p.setColor(withAlpha(0xFFF2B8C6,
                        120));
                RectF arcR = new RectF(b.left
                        + w * 0.06f, b.top + h * 0.16f,
                        b.left + w * 0.94f,
                        b.top + h * 0.86f);
                for (int i = 0; i < 12; i++) {
                    cv.drawArc(arcR, 180f + i * 15f,
                            8f, false, p);
                }
                for (int i = 0; i < 9; i++) {
                    double ang = Math.toRadians(
                            180f + i * 22.5f);
                    float cx = arcR.centerX()
                            + (float) Math.cos(ang)
                                    * arcR.width() / 2f;
                    float cy = arcR.centerY()
                            + (float) Math.sin(ang)
                                    * arcR.height() / 2f;
                    p.setColor(withAlpha(0xFFF2B8C6,
                            150));
                    cv.drawLine(cx, cy, cx, cy
                            + u * 3.4f, p);
                }
                p.setStyle(Paint.Style.FILL);
                float sBr = 0.5f + 0.5f
                        * (float) Math.sin(tMs
                                * 2 * Math.PI / 6500.0);
                float sunX = b.left + w * 0.5f;
                float sunY = b.top + h * 0.51f;
                drawFxGlow(cv, sunX, sunY, w * 0.085f,
                        0xFFF2A65C, Math.round(40f
                                + 26f * sBr), p);
                drawFxGlow(cv, sunX, sunY, w * 0.05f,
                        0xFFF6C98A, Math.round(56f
                                + 30f * sBr), p);
                p.setColor(0xFFF6D9A0);
                cv.drawCircle(sunX, sunY, w * 0.026f,
                        p);
                // 星子 12 稀疏明灭。
                for (int i = 0; i < 12; i++) {
                    float tw = 0.5f + 0.5f
                            * (float) Math.sin(tMs
                                    * 2 * Math.PI
                                    / (2000.0 + i * 150.0)
                                    + i * 1.61f);
                    p.setColor(withAlpha(0xFFF2F0FF,
                            Math.round(36f
                                    + 70f * tw)));
                    cv.drawCircle(b.left + w
                            * fxSeed(i, 0.29f),
                            b.top + h * fxSeed(i,
                                    0.53f) * 0.4f,
                            u * 0.85f, p);
                }
                // 右上初梅枝（枝 1 + 梅 6）。
                float swayB = (float) Math.sin(tMs
                        * 2 * Math.PI / 3800.0)
                        * u * 1.3f;
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(u * 1.8f);
                p.setColor(withAlpha(0xFF2A2038,
                        230));
                cv.drawLine(b.right - w * 0.01f,
                        b.top + h * 0.02f,
                        b.right - w * 0.19f + swayB,
                        b.top + h * 0.12f, p);
                p.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 6; i++) {
                    float fx = b.right - w * (0.06f
                            + i * 0.026f) + swayB
                            * (1f - i * 0.1f);
                    float fy = b.top + h * (0.045f
                            + i * 0.017f);
                    drawElement(cv, fx, fy, u * 5.2f,
                            EL_PLUM,
                            withAlpha(0xFFF2B8C6, 215),
                            withAlpha(0xFFD98AA6, 175),
                            p);
                }
                // 飘：梅瓣 8 + 细金尘 6 缓落。
                for (int i = 0; i < 8; i++) {
                    float sd = fxSeed(i, 0.67f);
                    float ph = ((tMs + (long) (sd
                            * 11500f)) % 11500L)
                            / 11500f;
                    float px = b.left + w * fxSeed(i,
                            0.41f) + (float) Math
                                    .sin(ph * 4.6f
                                            + sd * 6.28f)
                                    * u * 5f;
                    float py = b.top - h * 0.03f
                            + ph * h * 1.0f;
                    drawPetalShape(cv, px, py,
                            u * 3.4f, u * 2f,
                            ph * 150f + sd * 90f,
                            0xFFF2B8C6, Math.round(
                                    130f * sinEnv(ph)),
                            p);
                }
                for (int i = 0; i < 6; i++) {
                    float sd = fxSeed(i, 0.19f);
                    float ph = ((tMs + (long) (sd
                            * 10000f)) % 10000L)
                            / 10000f;
                    float px = b.left + w * fxSeed(i,
                            0.83f);
                    float py = b.top + ph * h * 0.95f;
                    p.setColor(withAlpha(0xFFF2CE84,
                            Math.round(70f
                                    * sinEnv(ph))));
                    cv.drawCircle(px, py, u * 0.85f,
                            p);
                }
                drawTermBorder(cv, b, skin, density,
                        p, tMs, EL_SUN);
                break;
            }
            case "xiaohan":
            default: {
                // 左上梅枝盛放（枝 1 + 梅 8 轻
                // 摆）。
                float swayB = (float) Math.sin(tMs
                        * 2 * Math.PI / 3500.0)
                        * u * 1.5f;
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(u * 2f);
                p.setColor(withAlpha(0xFF2A1E28,
                        230));
                cv.drawLine(b.left - w * 0.02f,
                        b.top + h * 0.02f,
                        b.left + w * 0.22f + swayB,
                        b.top + h * 0.14f, p);
                p.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 8; i++) {
                    float gx = b.left + w * (0.03f
                            + fxSeed(i, 0.39f) * 0.20f)
                            + swayB * (0.4f
                                    + fxSeed(i, 0.63f)
                                            * 0.6f);
                    float gy = b.top + h * (0.035f
                            + fxSeed(i, 0.77f) * 0.13f);
                    drawElement(cv, gx, gy, u * 5.8f,
                            EL_PLUM,
                            withAlpha(0xFFF2A8B8, 225),
                            withAlpha(0xFFD97E94, 185),
                            p);
                }
                // 雁阵 5 北归横空。
                float geesePh = (tMs % 17000L)
                        / 17000f;
                if (geesePh < 0.6f) {
                    float gp = geesePh / 0.6f;
                    float leadX = b.right + w * 0.06f
                            - gp * w * 1.16f;
                    float leadY = b.top + h * 0.22f;
                    for (int i = 0; i < 5; i++) {
                        int rank = (i + 1) / 2;
                        float gx = leadX + rank
                                * w * 0.05f;
                        float gy = leadY + (i == 0
                                ? 0 : rank * h * 0.018f);
                        float flap = (float) Math
                                .sin(tMs * 2 * Math.PI
                                        / 540.0
                                        + i * 0.9f);
                        int sv = cv.save();
                        cv.translate(gx, gy);
                        cv.scale(1f, 0.7f + 0.3f
                                * Math.abs(flap));
                        p.setColor(withAlpha(
                                0xFF0C1A28, 190));
                        cv.drawOval(new RectF(
                                -u * 2.4f, -u * 1f,
                                u * 2.4f, u * 1f), p);
                        cv.restoreToCount(sv);
                    }
                }
                // 下半冰面 + 裂纹 10（静底）。
                p.setColor(withAlpha(0xFFDCE9F2,
                        50));
                cv.drawRect(b.left, b.bottom - h
                        * 0.46f, b.right, b.bottom, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(u * 0.8f);
                p.setColor(withAlpha(0xFFBFD4E4,
                        95));
                for (int i = 0; i < 10; i++) {
                    float cx = b.left + w * (0.06f
                            + fxSeed(i, 0.51f) * 0.88f);
                    float cy = b.bottom - h * (0.05f
                            + fxSeed(i, 0.29f) * 0.36f);
                    cv.drawLine(cx, cy, cx + (fxSeed(
                            i, 0.73f) - 0.5f) * w
                            * 0.15f, cy + h * 0.045f,
                            p);
                    cv.drawLine(cx, cy, cx + (fxSeed(
                            i, 0.15f) - 0.5f) * w
                            * 0.09f, cy - h * 0.035f,
                            p);
                }
                p.setStyle(Paint.Style.FILL);
                // 冰晶 8 闪烁（冰面）。
                for (int i = 0; i < 8; i++) {
                    float tw = 0.5f + 0.5f
                            * (float) Math.sin(tMs
                                    * 2 * Math.PI
                                    / (2300.0 + i * 170.0)
                                    + i * 1.9f);
                    float gx = b.left + w * fxSeed(i,
                            0.87f);
                    float gy = b.bottom - h * (0.05f
                            + fxSeed(i, 0.45f) * 0.34f);
                    drawStar4(cv, gx, gy, u * (1.7f
                            + 1f * tw), 0xFFEEF6FC,
                            Math.round(66f
                                    + 96f * tw), p);
                }
                // 飘：梅瓣 8 + 细雪 8 同落。
                for (int i = 0; i < 8; i++) {
                    float sd = fxSeed(i, 0.69f);
                    float ph = ((tMs + (long) (sd
                            * 11000f)) % 11000L)
                            / 11000f;
                    float px = b.left + w * fxSeed(i,
                            0.35f) + (float) Math
                                    .sin(ph * 4.8f
                                            + sd * 6.28f)
                                    * u * 5.4f;
                    float py = b.top - h * 0.03f
                            + ph * h * 1.0f;
                    drawPetalShape(cv, px, py,
                            u * 3.6f, u * 2.1f,
                            ph * 160f + sd * 100f,
                            0xFFF2A8B8, Math.round(
                                    140f * sinEnv(ph)),
                            p);
                }
                for (int i = 0; i < 8; i++) {
                    float sd = fxSeed(i, 0.25f);
                    float ph = ((tMs + (long) (sd
                            * 9500f)) % 9500L)
                            / 9500f;
                    float px = b.left + w * fxSeed(i,
                            0.59f) + (float) Math
                                    .sin(ph * 4f
                                            + sd * 6.28f)
                                    * u * 3.4f;
                    float py = b.top + ph * h * 0.97f;
                    drawSnowflake(cv, px, py,
                            u * 3.6f, 0xFFEEF6FC,
                            Math.round(90f
                                    * sinEnv(ph)), p);
                }
                drawTermBorder(cv, b, skin, density,
                        p, tMs, EL_PLUM);
                break;
            }
        }
        cv.restoreToCount(save);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
    }

    /** 节气整幅景（v1078 精修）：季节模板骨架
     * （自家色天空 / 当季天象 / 远近岭 / 当季地面
     * 或水面）+ 逐节标志前景精画——模板只管骨架，
     * 前景逐节独立（芽/涟漪/桃枝/燕鸢/柳/牡丹/
     * 荷/麦/蝉/竹/晚霞草/桐叶/雁/芦苇露/稻田/
     * 枫菊/柿/梅/灯）。 */
    static void drawTermScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        String id = skin.id;
        int season = termSeason(id);
        int top = skin.sceneTop;
        int bot = skin.sceneBottom;
        float wu = Math.min(w, h);
        boolean water = "yushui".equals(id)
                || "lixia".equals(id)
                || "xiazhi".equals(id);
        boolean snowGround = "xiaohan".equals(id)
                || "dahan".equals(id);
        int save = refClip(cv, b, radiusPx);
        // 天空（大暑走晚霞：地平线橙重）。
        refSky(cv, b, p, top, mix(top, bot, 0.55f),
                "dashu".equals(id)
                        ? mix(bot, 0xFFF2A65C, 0.55f)
                        : mix(bot, skin.accent, 0.16f));
        // 天象（按季）。
        float gx = b.left + w * 0.78f;
        float gyTop = b.top + h * 0.17f;
        if (season == 0) {
            refGlowDisc(cv, gx, gyTop, wu * 0.048f,
                    mix(skin.accent2, Color.WHITE,
                            0.2f), p, 150);
        } else if (season == 1) {
            if ("dashu".equals(id)) {
                // 大暑低日：近地平线的大日 + 晕。
                refGlowDisc(cv, b.left + w * 0.60f,
                        b.top + h * 0.60f, wu * 0.085f,
                        0xFFF2A65C, p, 225);
            } else {
                refGlowDisc(cv, gx, gyTop, wu * 0.055f,
                        mix(skin.accent2, Color.WHITE,
                                0.25f), p, 200);
            }
        } else if (season == 2) {
            if ("qiufen".equals(id)) {
                // 秋分月色平分：清月。
                refGlowDisc(cv, gx, gyTop, wu * 0.058f,
                        0xFFF7E8C4, p, 215);
            } else {
                refGlowDisc(cv, gx, gyTop, wu * 0.046f,
                        mix(skin.accent2, Color.WHITE,
                                0.2f), p, 160);
            }
        } else {
            refStars(cv, b, p, density, 18, 105, tMs,
                    5);
            refGlowDisc(cv, gx, gyTop, wu * 0.042f,
                    0xFFE8EEF8, p, 175);
        }
        // 远近岭（seed 按节错开）。
        float seed = (Math.abs(id.hashCode()) % 40)
                / 10f + 1.3f;
        refRidges(cv, b, p, density, seed,
                mix(bot, Color.WHITE, 0.26f), 100,
                mix(top, 0xFF0A121E, 0.24f), 165,
                season == 0 || season == 1);
        // 地面 / 水面。
        float gy = b.top + h * 0.855f;
        if (water) {
            float wy = b.top + h * 0.70f;
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(b.left, wy,
                    b.left, b.bottom,
                    mix(bot, 0xFF3E7CB1, 0.22f),
                    mix(top, 0xFF0A2432, 0.30f),
                    Shader.TileMode.CLAMP));
            Path wpath = new Path();
            wpath.moveTo(b.left, b.bottom);
            wpath.lineTo(b.left, wy + h * 0.012f);
            wpath.quadTo(b.left + w * 0.3f,
                    wy - h * 0.018f, b.left + w * 0.55f,
                    wy + h * 0.006f);
            wpath.quadTo(b.left + w * 0.8f,
                    wy + h * 0.026f, b.right,
                    wy - h * 0.005f);
            wpath.lineTo(b.right, b.bottom);
            wpath.close();
            cv.drawPath(wpath, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1f * density);
            for (int row = 0; row < 3; row++) {
                float ly = wy + h * (0.07f
                        + row * 0.07f);
                for (int i = 0; i < 7; i++) {
                    float fx = ((i * 0.75488f
                            + row * 0.37f) % 1f);
                    p.setColor(withAlpha(0xFFDCEBF2,
                            54 - row * 10));
                    float sx = b.left + fx * w;
                    cv.drawLine(sx, ly, sx + w * 0.042f,
                            ly, p);
                }
            }
            p.setStyle(Paint.Style.FILL);
        } else if (snowGround) {
            refGround(cv, b, p, 0.79f,
                    mix(bot, Color.WHITE, 0.52f),
                    mix(bot, Color.WHITE, 0.28f), 0f);
        } else {
            refGround(cv, b, p, 0.80f,
                    mix(bot, skin.accent, 0.22f),
                    mix(top, 0xFF0A0E06, 0.32f), 0f);
        }
        // 逐节前景。
        int trunk = mix(top, 0xFF241608, 0.35f);
        switch (id) {
            case "lichun":
                drawSproutFine(cv, b.left + w * 0.18f,
                        gy, h * 0.17f, p, skin.accent,
                        true);
                drawSproutFine(cv, b.left + w * 0.87f,
                        gy, h * 0.11f, p, skin.accent,
                        true);
                break;
            case "yushui": {
                // 涟漪三组 + 一滴将落 + 芦芽。
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1f * density);
                float[][] rip = {{0.24f, 0.885f},
                        {0.55f, 0.93f}, {0.80f,
                                0.875f}};
                for (float[] rp : rip) {
                    for (int k = 0; k < 3; k++) {
                        float rx = (0.018f + k * 0.015f)
                                * w;
                        p.setColor(withAlpha(
                                0xFFDCEBF2, 70 - k * 17));
                        cv.drawOval(new RectF(
                                b.left + rp[0] * w - rx,
                                b.top + rp[1] * h
                                        - rx * 0.30f,
                                b.left + rp[0] * w + rx,
                                b.top + rp[1] * h
                                        + rx * 0.30f), p);
                    }
                }
                p.setStyle(Paint.Style.FILL);
                drawDropFine(cv, b.left + w * 0.24f,
                        b.top + h * 0.70f, h * 0.055f,
                        p);
                drawReedFine(cv, b.left + w * 0.90f,
                        b.top + h * 0.90f, h * 0.20f, p,
                        mix(skin.accent, 0xFF1E3A24,
                                0.3f),
                        mix(skin.accent2, Color.WHITE,
                                0.2f));
                break;
            }
            case "jingzhe":
                drawBlossomBranchFine(cv,
                        b.left + w * 0.02f,
                        b.top + h * 0.115f, w * 0.36f,
                        p, trunk, 0xFFF3B8A6, 0xFFD96C5F,
                        wu * 0.020f, 6);
                drawBlossomBranchFine(cv,
                        b.left + w * 0.70f,
                        b.top + h * 0.075f, w * 0.24f,
                        p, trunk, 0xFFF3B8A6, 0xFFD96C5F,
                        wu * 0.016f, 4);
                break;
            case "chunfen":
                drawSwallowFine(cv, b.left + w * 0.34f,
                        b.top + h * 0.30f, wu * 0.085f,
                        p, mix(top, 0xFF0A1408, 0.3f),
                        225);
                drawSwallowFine(cv, b.left + w * 0.47f,
                        b.top + h * 0.365f, wu * 0.058f,
                        p, mix(top, 0xFF0A1408, 0.3f),
                        205);
                drawKiteFine(cv, b.left + w * 0.76f,
                        b.top + h * 0.24f, wu * 0.085f,
                        p, 0xFFE88A5C, b.left + w * 0.62f,
                        gy, tMs);
                drawSproutFine(cv, b.left + w * 0.15f,
                        gy, h * 0.10f, p, skin.accent,
                        false);
                break;
            case "qingmingt":
                drawWillowFine(cv, b.left + w * 0.17f,
                        gy, h * 0.50f, p, tMs, trunk,
                        mix(skin.accent, Color.WHITE,
                                0.16f));
                drawWillowFine(cv, b.left + w * 0.90f,
                        gy, h * 0.32f, p, tMs + 700,
                        trunk,
                        mix(skin.accent, Color.WHITE,
                                0.10f));
                break;
            case "guyu":
                drawPeonyFine(cv, b.left + w * 0.17f,
                        gy - h * 0.045f, wu * 0.075f,
                        p, 0xFFE3A9C6);
                drawPeonyFine(cv, b.left + w * 0.27f,
                        gy - h * 0.028f, wu * 0.050f,
                        p, 0xFFC99BB2);
                drawBlossomBranchFine(cv,
                        b.left + w * 0.66f,
                        b.top + h * 0.09f, w * 0.26f,
                        p, trunk, 0xFFE3A9C6, 0xFFA05B7A,
                        wu * 0.016f, 4);
                break;
            case "lixia":
                drawLotusFine(cv, b.left + w * 0.30f,
                        b.top + h * 0.845f, w * 0.20f,
                        p, 0xFFF2A8C0, skin.accent,
                        false);
                drawLotusFine(cv, b.left + w * 0.78f,
                        b.top + h * 0.885f, w * 0.13f,
                        p, 0xFFF2A8C0, skin.accent,
                        true);
                break;
            case "xiaoman":
                for (int i = 0; i < 9; i++) {
                    float fx = 0.06f + i * 0.075f;
                    drawWheatFine(cv, b.left + fx * w,
                            b.top + h * 0.905f,
                            h * 0.085f, p,
                            mix(0xFFE3C565, skin.accent,
                                    0.3f),
                            (fx - 0.4f) * 0.12f);
                }
                drawWheatFine(cv, b.left + w * 0.86f,
                        b.top + h * 0.90f, h * 0.19f,
                        p, 0xFFE3C565, 0.05f);
                drawWheatFine(cv, b.left + w * 0.915f,
                        b.top + h * 0.90f, h * 0.16f,
                        p, 0xFFF5DC7E, 0.10f);
                break;
            case "mangzhong":
                drawWheatFine(cv, b.left + w * 0.13f,
                        b.top + h * 0.90f, h * 0.22f,
                        p, 0xFFF0CE7E, -0.04f);
                drawWheatFine(cv, b.left + w * 0.185f,
                        b.top + h * 0.90f, h * 0.19f,
                        p, 0xFFD9B45B, 0.06f);
                drawWheatFine(cv, b.left + w * 0.885f,
                        b.top + h * 0.90f, h * 0.20f,
                        p, 0xFFF0CE7E, 0.08f);
                break;
            case "xiazhi": {
                drawLotusFine(cv, b.left + w * 0.32f,
                        b.top + h * 0.85f, w * 0.23f,
                        p, 0xFFF2A8C0, skin.accent,
                        false);
                // 枝头蝉（右上）。
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeWidth(wu * 0.006f);
                p.setColor(withAlpha(trunk, 220));
                Path tw = new Path();
                tw.moveTo(b.right, b.top + h * 0.10f);
                tw.quadTo(b.left + w * 0.86f,
                        b.top + h * 0.15f,
                        b.left + w * 0.76f,
                        b.top + h * 0.135f);
                cv.drawPath(tw, p);
                p.setStrokeCap(Paint.Cap.BUTT);
                p.setStyle(Paint.Style.FILL);
                drawCicadaFine(cv, b.left + w * 0.815f,
                        b.top + h * 0.155f, wu * 0.045f,
                        p);
                break;
            }
            case "xiaoshu":
                drawBambooFine(cv, b.left + w * 0.13f,
                        gy, h * 0.42f, p, skin.accent);
                drawBambooFine(cv, b.left + w * 0.90f,
                        gy, h * 0.28f, p, skin.accent);
                break;
            case "dashu": {
                // 草坡剪影（底缘草叶）+ 荷塘小荷。
                p.setStyle(Paint.Style.FILL);
                p.setColor(withAlpha(mix(top,
                        0xFF140A02, 0.4f), 235));
                for (int i = 0; i < 26; i++) {
                    float fx = (i * 0.75488f) % 1f;
                    float bx = b.left + fx * w;
                    float bh = h * (0.03f
                            + ((i * 0.61803f) % 1f)
                                    * 0.035f);
                    Path blade = new Path();
                    blade.moveTo(bx - w * 0.006f,
                            b.bottom);
                    blade.quadTo(bx + w * 0.004f,
                            b.bottom - bh * 0.6f,
                            bx + w * 0.012f
                                    * (i % 2 == 0 ? 1 : -1),
                            b.bottom - bh);
                    blade.quadTo(bx + w * 0.002f,
                            b.bottom - bh * 0.5f,
                            bx + w * 0.006f, b.bottom);
                    blade.close();
                    cv.drawPath(blade, p);
                }
                drawLotusFine(cv, b.left + w * 0.80f,
                        b.top + h * 0.905f, w * 0.12f,
                        p, 0xFFF2A8C0,
                        mix(skin.accent, 0xFF1E4A2E,
                                0.3f), true);
                break;
            }
            case "liqiu":
                drawMapleFine(cv, b.left + w * 0.20f,
                        gy - h * 0.075f, wu * 0.13f,
                        p, 0xFFD9A75E);
                drawMapleFine(cv, b.left + w * 0.63f,
                        b.top + h * 0.30f, wu * 0.055f,
                        p, 0xFFE8B45E);
                drawMapleFine(cv, b.left + w * 0.86f,
                        gy - h * 0.05f, wu * 0.09f, p,
                        0xFFC98A3E);
                break;
            case "chushu":
                drawGeeseFine(cv, b.left + w * 0.42f,
                        b.top + h * 0.22f, wu * 0.045f,
                        p, mix(top, 0xFF0A0E18, 0.35f),
                        200);
                drawReedFine(cv, b.left + w * 0.88f,
                        gy, h * 0.24f, p,
                        mix(skin.accent, 0xFF2A3444,
                                0.3f),
                        mix(skin.accent2, Color.WHITE,
                                0.25f));
                break;
            case "bailu":
                drawReedFine(cv, b.left + w * 0.16f,
                        gy, h * 0.30f, p,
                        mix(skin.accent, 0xFF1E3A2A,
                                0.3f),
                        mix(skin.accent2, Color.WHITE,
                                0.3f));
                drawReedFine(cv, b.left + w * 0.24f,
                        gy, h * 0.23f, p,
                        mix(skin.accent, 0xFF1E3A2A,
                                0.3f),
                        mix(skin.accent2, Color.WHITE,
                                0.3f));
                drawDewFine(cv, b.left + w * 0.72f,
                        gy - h * 0.035f, wu * 0.038f,
                        p);
                break;
            case "qiufen":
                for (int i = 0; i < 10; i++) {
                    float fx = 0.05f + i * 0.068f;
                    drawWheatFine(cv, b.left + fx * w,
                            b.top + h * 0.905f,
                            h * 0.09f, p,
                            mix(0xFFF5DC7E, skin.accent,
                                    0.25f),
                            (fx - 0.4f) * 0.12f);
                }
                drawWheatFine(cv, b.left + w * 0.88f,
                        b.top + h * 0.90f, h * 0.20f,
                        p, 0xFFF5DC7E, 0.04f);
                break;
            case "hanlu":
                // 枫枝（左上垂入）+ 小菊（右下）。
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeWidth(wu * 0.007f);
                p.setColor(withAlpha(trunk, 220));
                Path mb = new Path();
                mb.moveTo(b.left, b.top + h * 0.06f);
                mb.quadTo(b.left + w * 0.16f,
                        b.top + h * 0.10f,
                        b.left + w * 0.30f,
                        b.top + h * 0.16f);
                cv.drawPath(mb, p);
                p.setStrokeCap(Paint.Cap.BUTT);
                p.setStyle(Paint.Style.FILL);
                drawMapleFine(cv, b.left + w * 0.13f,
                        b.top + h * 0.135f, wu * 0.075f,
                        p, 0xFFD96A3E);
                drawMapleFine(cv, b.left + w * 0.26f,
                        b.top + h * 0.185f, wu * 0.058f,
                        p, 0xFFC4502E);
                drawChrysFine(cv, b.left + w * 0.85f,
                        gy - h * 0.04f, wu * 0.048f,
                        p, 0xFFF2D8C8, 0xFFD98A3E,
                        0.7f);
                break;
            case "shuangjiang": {
                drawPersimmonFine(cv,
                        b.left + w * 0.58f,
                        b.top + h * 0.045f, w * 0.34f,
                        p, trunk);
                // 霜花：地面细星点。
                p.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 16; i++) {
                    float fx = (i * 0.75488f) % 1f;
                    float fy = 0.86f
                            + ((i * 0.61803f) % 1f)
                                    * 0.11f;
                    float px = b.left + fx * w;
                    float py = b.top + fy * h;
                    float pr = wu * 0.006f;
                    p.setColor(withAlpha(0xFFF7EFE2,
                            130));
                    cv.drawLine(px - pr, py, px + pr,
                            py, p);
                    cv.drawLine(px, py - pr, px,
                            py + pr, p);
                    cv.drawCircle(px, py, pr * 0.36f,
                            p);
                }
                break;
            }
            case "xiaohan":
                drawBlossomBranchFine(cv,
                        b.left + w * 0.02f,
                        b.top + h * 0.10f, w * 0.34f,
                        p, trunk, 0xFFF4F0F6, 0xFFD98AA6,
                        wu * 0.018f, 6);
                drawBlossomBranchFine(cv,
                        b.left + w * 0.72f,
                        b.top + h * 0.065f, w * 0.22f,
                        p, trunk, 0xFFF4F0F6, 0xFFD98AA6,
                        wu * 0.014f, 4);
                break;
            case "dahan":
                drawLanternFine(cv, b.left + w * 0.20f,
                        b.top, w * 0.155f, p, density,
                        0xFFC8362B, 0xFFF5C15C, tMs, 0.3f,
                        1.02f);
                drawLanternFine(cv, b.left + w * 0.85f,
                        b.top, w * 0.105f, p, density,
                        0xFFC8362B, 0xFFF5C15C, tMs, 1.9f,
                        1.02f);
                break;
            default:
                // 保险：当节元素剪影（左大右小）。
                float eH = Math.min(w * 0.30f,
                        h * 0.40f);
                drawElement(cv, b.left + w * 0.16f,
                        gy - eH / 2f, eH, skin.element,
                        withAlpha(mix(skin.accent,
                                Color.WHITE, 0.2f), 200),
                        withAlpha(mix(skin.accent,
                                Color.WHITE, 0.2f), 200),
                        p);
                break;
        }
        refDyn(cv, b, skin, density, p);
        cv.restoreToCount(save);
        p.setStyle(Paint.Style.FILL);
    }

    /** 山脊线：base 线位 + 正弦叠出的峰谷，闭合
     * 到底边成剪影。 */
    private static Path ridgePath(Rect b,
            float baseFrac, float ampFrac, float seed) {
        float w = b.width();
        float h = b.height();
        float base = b.top + h * baseFrac;
        float amp = h * ampFrac;
        Path path = new Path();
        path.moveTo(b.left, b.bottom);
        int seg = 5;
        float prevX = b.left;
        float prevY = base - amp * (0.45f
                + 0.35f * (float) Math.sin(seed));
        path.lineTo(prevX, prevY);
        for (int i = 1; i <= seg; i++) {
            float x = b.left + w * i / seg;
            float y = base - amp * (0.45f
                    + 0.35f * (float) Math.sin(
                            seed + i * 1.7f)
                    + 0.22f * (float) Math.sin(
                            seed * 2.3f + i * 0.9f));
            path.quadTo(prevX + (x - prevX) * 0.5f,
                    Math.min(prevY, y) - amp * 0.35f,
                    x, y);
            prevX = x;
            prevY = y;
        }
        path.lineTo(b.right, b.bottom);
        path.close();
        return path;
    }

    /** 边框雪皮（构图分工的边框语言 + 收官口径
     * 的「不规则外皮」）：只在边框带里做文章——
     * 顶缘一层厚薄不匀的积雪冠（正弦叠出鼓包、
     * 天然不规则）、冠下两根冰挂、右上角一枝松
     * 骑在边框线上。内部一律不进。capFull=false
     * 时雪冠中段留空（识别浮卡顶部有胶带，避开
     * 中段）。fullRim=true（面板专用，v1068 口径
     * 「面板边框也可以套皮」）时整圈套皮：左右
     * 底三边再沿框走一层厚薄不匀的雪壳、左框缀
     * 一枝小松；卡面/识别面传 false、只保留顶冠
     * 口径。 */
    static void drawSnowRim(Canvas cv, Rect b,
            Skin skin, boolean white, float density,
            Paint p, boolean capFull, boolean fullRim,
            float radiusPx) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int snowC = white ? withAlpha(
                mix(skin.noteEdge, Color.WHITE, 0.45f),
                205) : withAlpha(0xFFF4F8FC, 218);
        float rimT = 6.5f * density;
        // 雪冠：顶缘波形带（鼓包厚薄不匀）。
        Path cap = new Path();
        float x0 = b.left + density;
        float x1 = b.right - density;
        int seg = 24;
        cap.moveTo(x0, b.top);
        for (int i = 0; i <= seg; i++) {
            float fx = i / (float) seg;
            float x = x0 + (x1 - x0) * fx;
            float th = rimT * (0.55f
                    + 0.30f * (float) Math.sin(
                            fx * 9.4f + 0.8f)
                    + 0.22f * (float) Math.sin(
                            fx * 23.7f + 2.1f));
            float y = b.top + Math.max(1.6f * density,
                    th);
            if (!capFull && fx > 0.36f && fx < 0.64f) {
                y = b.top + 1.2f * density;
            }
            if (i == 0) {
                cap.lineTo(x, y);
            } else {
                cap.lineTo(x, y);
            }
        }
        cap.lineTo(x1, b.top);
        cap.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(snowC);
        cv.drawPath(cap, p);
        // 冰挂：冠下两根小锥（左 1/4、右 2/3）。
        p.setColor(withAlpha(snowC, 170));
        float[][] ices = {{0.24f, 5.2f}, {0.66f, 4.0f}};
        for (float[] ic : ices) {
            float ix = b.left + w * ic[0];
            float il = ic[1] * density;
            Path tri = new Path();
            tri.moveTo(ix - 1.5f * density,
                    b.top + rimT * 0.55f);
            tri.lineTo(ix + 1.5f * density,
                    b.top + rimT * 0.55f);
            tri.lineTo(ix, b.top + rimT * 0.55f + il);
            tri.close();
            cv.drawPath(tri, p);
        }
        // 角枝：右上角一枝松骑在边框线上（雪垫 +
        // 松色两层）。v1077：锚点改走 rimCorner-
        // Center（弧 45° 点 + 钳回 b 内）——旧方角
        // 锚点在大圆角下中心落进弧外透明三角、字
        // 形还探出顶边 3dp（见 rimCornerCenter 注）。
        float brS = 15f * density;
        float[] brC = rimCornerCenter(b.left, b.top,
                b.right, b.bottom, radiusPx, brS,
                false, true);
        float brX = brC[0];
        float brY = brC[1];
        int pineC = white ? mix(0xFF1E4634,
                skin.noteEdge, 0.45f)
                : mix(0xFF1E4634, skin.accent, 0.30f);
        drawElement(cv, brX, brY - 1.2f * density,
                brS, EL_PINE,
                withAlpha(0xFFF4F8FC, white ? 130 : 150),
                withAlpha(0xFFF4F8FC, white ? 130 : 150),
                p);
        drawElement(cv, brX, brY, brS, EL_PINE,
                withAlpha(pineC, 235),
                withAlpha(pineC, 200), p);
        p.setStyle(Paint.Style.FILL);
        if (fullRim) {
            // v1068 整圈套皮（面板专用）：左右底
            // 三边沿框再走一层厚薄不匀的雪壳（与
            // 顶冠同技法、正弦叠鼓包），厚度只占
            // 边框带（≤ rimT），不进内容区；左框
            // 中段再缀一枝小松骑线。
            p.setColor(snowC);
            float sideT = rimT * 0.82f;
            int segY = 24;
            Path lsh = new Path();
            lsh.moveTo(b.left, b.top);
            for (int i = 0; i <= segY; i++) {
                float fy = i / (float) segY;
                float y = b.top + h * fy;
                float th = sideT * (0.55f
                        + 0.30f * (float) Math.sin(
                                fy * 8.6f + 1.9f)
                        + 0.22f * (float) Math.sin(
                                fy * 21.3f + 0.4f));
                lsh.lineTo(b.left + Math.max(
                        1.4f * density, th), y);
            }
            lsh.lineTo(b.left, b.bottom);
            lsh.close();
            cv.drawPath(lsh, p);
            Path rsh = new Path();
            rsh.moveTo(b.right, b.top);
            for (int i = 0; i <= segY; i++) {
                float fy = i / (float) segY;
                float y = b.top + h * fy;
                float th = sideT * (0.55f
                        + 0.30f * (float) Math.sin(
                                fy * 7.9f + 4.2f)
                        + 0.22f * (float) Math.sin(
                                fy * 19.1f + 2.8f));
                rsh.lineTo(b.right - Math.max(
                        1.4f * density, th), y);
            }
            rsh.lineTo(b.right, b.bottom);
            rsh.close();
            cv.drawPath(rsh, p);
            Path bsh = new Path();
            bsh.moveTo(b.left, b.bottom);
            for (int i = 0; i <= seg; i++) {
                float fx = i / (float) seg;
                float x = x0 + (x1 - x0) * fx;
                float th = rimT * (0.50f
                        + 0.30f * (float) Math.sin(
                                fx * 10.6f + 3.3f)
                        + 0.22f * (float) Math.sin(
                                fx * 25.9f + 1.2f));
                bsh.lineTo(x, b.bottom - Math.max(
                        1.6f * density, th));
            }
            bsh.lineTo(b.right, b.bottom);
            bsh.close();
            p.setColor(withAlpha(snowC, 235));
            cv.drawPath(bsh, p);
            p.setColor(snowC);
            float sS = 11f * density;
            // v1077：左框中段松原中心距左边仅
            // 0.30·sS、字形半宽 0.5·sS，探出 b 左
            // 缘约 2.2dp——钳回界内（仍压在侧带上）。
            float sX = Math.max(b.left + sS / 2f,
                    b.left + sS * 0.30f);
            float sY = b.top + h * 0.38f;
            drawElement(cv, sX, sY, sS, EL_PINE,
                    withAlpha(0xFFF4F8FC,
                            white ? 130 : 150),
                    withAlpha(0xFFF4F8FC,
                            white ? 130 : 150), p);
            drawElement(cv, sX, sY + 1.2f * density,
                    sS, EL_PINE,
                    withAlpha(pineC, 235),
                    withAlpha(pineC, 200), p);
            // v1076 四角口径（wei 定「加上面板的
            // 四个角、覆盖一下原面板」）：右上角枝
            // 之外，其余三角（左上/左下/右下）各补
            // 一枝小松骑角收尾——雪垫 + 松色两层、
            // 与右上角枝同技法略小一号；四角都有
            // 雪壳皮形收尾，原面板的角一律不露头。
            // 只在 fullRim（面板）走，卡面/识别面
            // 的顶冠口径不变。
            float cS = 12.5f * density;
            // v1077：三角锚点同改 rimCornerCenter
            // （弧 45° 点 + 钳回 b 内）——旧方角锚
            // 点下底角两枝中心落进弧外透明三角、
            // 只剩雪垫发虚（wei 点「下面两个角没
            // 有覆盖上」），且字形探出底边 2.6dp。
            float[][] cnrs = {
                rimCornerCenter(b.left, b.top,
                        b.right, b.bottom, radiusPx,
                        cS, true, true),
                rimCornerCenter(b.left, b.top,
                        b.right, b.bottom, radiusPx,
                        cS, true, false),
                rimCornerCenter(b.left, b.top,
                        b.right, b.bottom, radiusPx,
                        cS, false, false)};
            for (float[] cnr : cnrs) {
                drawElement(cv, cnr[0],
                        cnr[1] - 1.2f * density, cS,
                        EL_PINE,
                        withAlpha(0xFFF4F8FC,
                                white ? 130 : 150),
                        withAlpha(0xFFF4F8FC,
                                white ? 130 : 150), p);
                drawElement(cv, cnr[0], cnr[1], cS,
                        EL_PINE,
                        withAlpha(pineC, 235),
                        withAlpha(pineC, 200), p);
            }
            p.setStyle(Paint.Style.FILL);
        }
    }

    /** 整幅场景卡面（v1067：整幅雪夜景 + 边框雪
     * 皮，代 v1065 拼贴口径）。只画背景层，内容
     * 排布/可读性不动（总纲）。v1068 起信息卡不
     * 再调用（面板上只留一幅景、卡全透明），本
     * 方法保留备 2.5.9 逐节定夺。 */
    static void drawSceneFace(Canvas cv, Rect b,
            float radiusPx, Skin skin, boolean white,
            float density, Paint p) {
        drawSnowScene(cv, b, radiusPx, skin, white,
                density, p,
                System.currentTimeMillis(), 0.8f);
        drawSnowRim(cv, b, skin, white, density, p,
                true, false, radiusPx);
    }

    // ================= 通用整幅景（v1073 全量） =================

    /** 通用整幅景（节气模板骨架 + 节日各自景共用）：
     * 与大雪雪夜景同一副五层构图——天空三段渐变 /
     * 天体（副色晕盘，右上） / 远景脊 / 近岭 / 地面
     * 带 / 前景当节元素（左大右小、亮边垫 + 深色本
     * 体） / 动态粒子；换的是 sceneTop/sceneBottom
     * 景色、当节元素与粒子种类。文字区（中段）保
     * 持平滑深底、细节只在上下两头，守总纲②。单
     * 一规格：无深浅变体（覆盖机制①）。 */
    static void drawGenericScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int top = skin.sceneTop;
        int bot = skin.sceneBottom;
        int glow = skin.accent2 != 0 ? skin.accent2
                : skin.accent;
        int save = cv.save();
        Path clip = new Path();
        clip.addRoundRect(new RectF(b), radiusPx,
                radiusPx, Path.Direction.CW);
        cv.clipPath(clip);
        // 1) 天空：三段渐变。
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(b.left, b.top,
                b.left, b.bottom,
                new int[]{top, mix(top, bot, 0.55f),
                        mix(bot, Color.WHITE, 0.16f)},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawRect(b, p);
        p.setShader(null);
        // 2) 天体（右上）：两层晕 + 盘。
        float mx = b.left + w * 0.76f;
        float my = b.top + h * 0.19f;
        float mr = Math.max(5f * density,
                Math.min(w, h) * 0.070f);
        p.setColor(withAlpha(glow, 26));
        cv.drawCircle(mx, my, mr * 2.3f, p);
        p.setColor(withAlpha(glow, 48));
        cv.drawCircle(mx, my, mr * 1.55f, p);
        p.setColor(withAlpha(mix(glow, Color.WHITE,
                0.35f), 225));
        cv.drawCircle(mx, my, mr, p);
        // 3) 远景脊（淡、带亮线）。
        float seed = (Math.abs(skin.id.hashCode()) % 40)
                / 10f + 1.1f;
        Path far = ridgePath(b, 0.50f, 0.050f, seed);
        p.setColor(withAlpha(mix(bot, Color.WHITE,
                0.30f), 108));
        cv.drawPath(far, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.1f * density);
        p.setColor(withAlpha(Color.WHITE, 52));
        cv.drawPath(far, p);
        p.setStyle(Paint.Style.FILL);
        // 4) 近岭（深一档）。
        Path near = ridgePath(b, 0.65f, 0.065f,
                seed + 2.6f);
        p.setColor(withAlpha(mix(top, 0xFF0A121E,
                0.22f), 168));
        cv.drawPath(near, p);
        // 5) 地面带：底带缓丘 + 向下渐亮 + 一处软影。
        float gy = b.top + h * 0.80f;
        Path ground = new Path();
        ground.moveTo(b.left, b.bottom);
        ground.lineTo(b.left, gy + h * 0.02f);
        ground.quadTo(b.left + w * 0.28f,
                gy - h * 0.035f, b.left + w * 0.52f,
                gy + h * 0.012f);
        ground.quadTo(b.left + w * 0.78f,
                gy + h * 0.05f, b.right,
                gy - h * 0.01f);
        ground.lineTo(b.right, b.bottom);
        ground.close();
        p.setShader(new LinearGradient(b.left, gy,
                b.left, b.bottom,
                mix(bot, Color.WHITE, 0.52f),
                mix(bot, Color.WHITE, 0.34f),
                Shader.TileMode.CLAMP));
        cv.drawPath(ground, p);
        p.setShader(null);
        p.setColor(withAlpha(mix(bot, Color.WHITE,
                0.10f), 46));
        cv.drawOval(new RectF(b.left + w * 0.56f,
                gy + h * 0.055f, b.left + w * 0.94f,
                gy + h * 0.115f), p);
        // 6) 前景元素（左一株大、右一株小）：亮边垫
        // 一层（上偏）+ 深色本体——大雪「雪压松」
        // 的同款技法推广为当节元素的轮廓光。
        int fgDeep = mix(bot, 0xFF060A10, 0.30f);
        int fgLight = withAlpha(mix(glow, Color.WHITE,
                0.25f), 130);
        float eH = Math.min(w * 0.34f, h * 0.46f);
        float e1x = b.left + w * 0.155f;
        float e1Base = gy + h * 0.055f;
        drawElement(cv, e1x, e1Base - eH / 2f
                        - 1.6f * density, eH,
                skin.element, fgLight, fgLight, p);
        drawElement(cv, e1x, e1Base - eH / 2f, eH,
                skin.element, withAlpha(fgDeep, 235),
                withAlpha(fgDeep, 200), p);
        float e2H = eH * 0.58f;
        float e2x = b.left + w * 0.885f;
        float e2Base = gy + h * 0.035f;
        drawElement(cv, e2x, e2Base - e2H / 2f
                        - 1.2f * density, e2H,
                skin.element, fgLight, fgLight, p);
        drawElement(cv, e2x, e2Base - e2H / 2f, e2H,
                skin.element, withAlpha(fgDeep, 205),
                withAlpha(fgDeep, 175), p);
        // 7) 动态粒子（规格定值、慢淡；面板关即停
        // 由 PanelBg 的 callback 节律守门）。
        if (skin.dynamic != DYN_NONE) {
            drawDynamic(cv, b, skin, density, p);
        }
        cv.restoreToCount(save);
        p.setStyle(Paint.Style.FILL);
    }

    /** 骑角元素中心（v1077）：落在圆角弧 45° 点
     * 上（骑皮轮廓线），再按字形边长把中心钳回
     * 轮廓矩形内——字形整框不越出矩形。弧半径取
     * radiusPx（上限短边之半）；无弧（r≤0）时退
     * 化为角内 s/2 内收。v1076 的方角锚点（入
     * 0.42·s / 上 0.30·s）在大圆角（面板 24–26dp）
     * 下中心落进弧外未上漆的透明三角——底角尤甚
     * （边带波形相位在底角最薄），只剩白色亮垫层
     * 发虚、角等于没盖（wei 截图点名）；且字形探
     * 出矩形顶/底边 3dp/2.6dp。drawSkinRim 两款与
     * drawSnowRim 共用本口径，一处修全皮受益。
     * 返回 {cx, cy}。 */
    private static float[] rimCornerCenter(float bl,
            float bt, float br, float bb,
            float radiusPx, float s, boolean left,
            boolean top) {
        float r = Math.min(radiusPx,
                Math.min(br - bl, bb - bt) / 2f);
        float ia = r > 0 ? r * 0.2929f : 0f;
        float cx = left ? bl + ia : br - ia;
        float cy = top ? bt + ia : bb - ia;
        float hw = s / 2f;
        cx = Math.max(bl + hw, Math.min(br - hw, cx));
        cy = Math.max(bt + hw, Math.min(bb - hw, cy));
        return new float[]{cx, cy};
    }

    /** v1130: 史诗皮边框分派（春节走 drawSpring-
     * Rim 专属；其余七款各有自带边——边框是皮的
     * 一部分、与景一起设计，原边框退场）。 */
    static void drawEpicRim(Canvas cv, Rect b,
            Skin skin, float radiusPx, float density,
            Paint p) {
        switch (skin.id) {
            case "laba":
                drawLabaRim(cv, b, radiusPx, density,
                        p);
                break;
            case "yuanxiao":
                drawYuanxiaoRim(cv, b, radiusPx,
                        density, p);
                break;
            case "qingming":
                drawQingmingRim(cv, b, radiusPx,
                        density, p);
                break;
            case "duanwu":
                drawDuanwuRim(cv, b, radiusPx,
                        density, p);
                break;
            case "qixi":
                drawQixiRim(cv, b, radiusPx, density,
                        p);
                break;
            case "zhongqiu":
                drawZhongqiuRim(cv, b, radiusPx,
                        density, p);
                break;
            case "chongyang":
                drawChongyangRim(cv, b, radiusPx,
                        density, p);
                break;
            // v1147: 五大现代节日升史诗皮边。
            case "newyear":
                drawNewyearRim(cv, b, radiusPx,
                        density, p);
                break;
            case "labour":
                drawLabourRim(cv, b, radiusPx,
                        density, p);
                break;
            case "children":
                drawChildrenRim(cv, b, radiusPx,
                        density, p);
                break;
            case "national":
                drawNationalRim(cv, b, radiusPx,
                        density, p);
                break;
            case "christmas":
                drawChristmasRim(cv, b, radiusPx,
                        density, p);
                break;
            default:
                break;
        }
    }

    /** 腊八边「竹编席纹」：深棕厚环 + 金线内环
     * + 边带内横竖交错的暖棕线格（像灶边竹席）。 */
    private static void drawLabaRim(Canvas cv,
            Rect b, float radiusPx, float density,
            Paint p) {
        int save = refClip(cv, b, radiusPx);
        float band = 9f * density;
        // 边带线格：环带裁剪内画全幅网格。
        Path ring = new Path();
        ring.addRoundRect(new RectF(b), radiusPx,
                radiusPx, Path.Direction.CW);
        RectF inner = new RectF(b);
        inner.inset(band, band);
        float ir = Math.max(0f, radiusPx - band);
        ring.addRoundRect(inner, ir, ir,
                Path.Direction.CCW);
        int save2 = cv.save();
        cv.clipPath(ring);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2f * density);
        p.setColor(withAlpha(0xFFD8A460, 77));
        float step = 13f * density;
        for (float x = b.left + step; x < b.right;
                x += step) {
            cv.drawLine(x, b.top, x, b.bottom, p);
        }
        for (float y = b.top + step; y < b.bottom;
                y += step) {
            cv.drawLine(b.left, y, b.right, y, p);
        }
        cv.restoreToCount(save2);
        // 厚环本体 + 金线。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(7f * density);
        p.setColor(0xFF4A2E16);
        RectF ringR = new RectF(b);
        ringR.inset(3.5f * density, 3.5f * density);
        cv.drawRoundRect(ringR,
                Math.max(0f, radiusPx - 3.5f
                        * density),
                Math.max(0f, radiusPx - 3.5f
                        * density), p);
        p.setStrokeWidth(2f * density);
        p.setColor(withAlpha(0xFFD8A460, 140));
        RectF goldR = new RectF(b);
        goldR.inset(8f * density, 8f * density);
        cv.drawRoundRect(goldR,
                Math.max(0f, radiusPx - 8f * density),
                Math.max(0f, radiusPx - 8f * density),
                p);
        p.setStyle(Paint.Style.FILL);
        cv.restoreToCount(save);
    }

    /** 元宵边：上缘垂灯穗（金点短线两排渐隐）+
     * 下缘瓦当 scallop 弧列。 */
    private static void drawYuanxiaoRim(Canvas cv,
            Rect b, float radiusPx, float density,
            Paint p) {
        int save = refClip(cv, b, radiusPx);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        float step = 28f * density;
        for (float x = b.left + 14f * density;
                x < b.right; x += step) {
            p.setStrokeWidth(2f * density);
            p.setColor(withAlpha(0xFFFFD98A, 217));
            cv.drawLine(x, b.top + 2f * density, x,
                    b.top + 8f * density, p);
            p.setColor(withAlpha(0xFFFFD98A, 150));
            cv.drawLine(x, b.top + 13f * density, x,
                    b.top + 19f * density, p);
        }
        p.setColor(withAlpha(0xFF8A6A9E, 204));
        p.setStrokeWidth(2f * density);
        for (float x = b.left; x < b.right;
                x += step) {
            cv.drawArc(new RectF(x,
                    b.bottom - 9f * density,
                    x + step, b.bottom + 9f * density),
                    0f, 180f, false, p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
        cv.restoreToCount(save);
    }

    /** 清明边「柳条细线」：双线细框（外 2dp 柳
     * 绿、内收 7dp 1dp 淡线）+ 四角嫩芽点。 */
    private static void drawQingmingRim(Canvas cv,
            Rect b, float radiusPx, float density,
            Paint p) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2f * density);
        p.setColor(0xFF7FA383);
        RectF outer = new RectF(b);
        outer.inset(1f * density, 1f * density);
        cv.drawRoundRect(outer,
                Math.max(0f, radiusPx - density),
                Math.max(0f, radiusPx - density), p);
        p.setStrokeWidth(1f * density);
        p.setColor(withAlpha(0xFF7FA383, 166));
        RectF inner = new RectF(b);
        inner.inset(7f * density, 7f * density);
        cv.drawRoundRect(inner,
                Math.max(0f, radiusPx - 7f * density),
                Math.max(0f, radiusPx - 7f * density),
                p);
        p.setStyle(Paint.Style.FILL);
        float in = 13f * density;
        drawPetalShape(cv, b.left + in, b.top + in,
                11f * density, 11f * density, 45f,
                0xFF8FBC7A, 255, p);
        drawPetalShape(cv, b.right - in, b.top + in,
                11f * density, 11f * density, 135f,
                0xFF8FBC7A, 255, p);
        drawPetalShape(cv, b.left + in,
                b.bottom - in, 11f * density,
                11f * density, -45f, 0xFF8FBC7A, 255,
                p);
        drawPetalShape(cv, b.right - in,
                b.bottom - in, 11f * density,
                11f * density, -135f, 0xFF8FBC7A,
                255, p);
    }

    /** 端午边：上缘一道细金线（终点线意象，两
     * 端渐隐）+ 下缘浪花卷纹宽边（鳞弧列）。 */
    private static void drawDuanwuRim(Canvas cv,
            Rect b, float radiusPx, float density,
            Paint p) {
        int save = refClip(cv, b, radiusPx);
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(b.left, 0,
                b.right, 0, new int[]{0x00FFD166,
                        0xFFFFD166, 0x00FFD166},
                new float[]{0f, 0.18f, 0.82f},
                Shader.TileMode.CLAMP));
        cv.drawRect(b.left, b.top, b.right,
                b.top + 3f * density, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.5f * density);
        p.setColor(withAlpha(0xFFA0E6D2, 191));
        float step = 36f * density;
        for (float x = b.left - step; x < b.right;
                x += step) {
            cv.drawArc(new RectF(x,
                    b.bottom - 19f * density,
                    x + step, b.bottom + 15f
                            * density),
                    180f, 180f, false, p);
        }
        p.setStyle(Paint.Style.FILL);
        cv.restoreToCount(save);
    }

    /** 七夕边：星点虚线框（内收 8dp 点线）+ 两
     * 角四角星芒（左上/右下）+ 淡紫光晕描边。 */
    private static void drawQixiRim(Canvas cv,
            Rect b, float radiusPx, float density,
            Paint p) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2f * density);
        p.setColor(withAlpha(0xFFBDB4F2, 102));
        RectF glow = new RectF(b);
        glow.inset(1f * density, 1f * density);
        cv.drawRoundRect(glow,
                Math.max(0f, radiusPx - density),
                Math.max(0f, radiusPx - density), p);
        p.setColor(withAlpha(0xFFDCD6FF, 166));
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setPathEffect(new android.graphics
                .DashPathEffect(new float[]{0.5f,
                        7f * density}, 0));
        RectF dots = new RectF(b);
        dots.inset(8f * density, 8f * density);
        cv.drawRoundRect(dots,
                Math.max(0f, radiusPx - 8f * density),
                Math.max(0f, radiusPx - 8f * density),
                p);
        p.setPathEffect(null);
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
        drawFxGlow(cv, b.left + 20f * density,
                b.top + 20f * density, 20f * density,
                0xFFFFF0C8, 60, p);
        drawStar4(cv, b.left + 20f * density,
                b.top + 20f * density, 9.5f * density,
                0xFFFFF6DE, 255, p);
        drawFxGlow(cv, b.right - 20f * density,
                b.bottom - 20f * density,
                20f * density, 0xFFFFF0C8, 60, p);
        drawStar4(cv, b.right - 20f * density,
                b.bottom - 20f * density,
                9.5f * density, 0xFFFFF6DE, 255, p);
    }

    /** 中秋边「月相点列」：内收细金环 + 沿内框
     * 一圈盈亏月点（实点/环点交替）；右上角留空
     * ——月盘在景里咬住那一角。 */
    private static void drawZhongqiuRim(Canvas cv,
            Rect b, float radiusPx, float density,
            Paint p) {
        float w = b.width();
        float h = b.height();
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2f * density);
        p.setColor(withAlpha(0xFFE8C87E, 89));
        RectF ring = new RectF(b);
        ring.inset(1f * density, 1f * density);
        cv.drawRoundRect(ring,
                Math.max(0f, radiusPx - density),
                Math.max(0f, radiusPx - density), p);
        float in = 8f * density;
        float r = 4f * density;
        // {x 参, y 参, 实点=1/环点=0}（参为相对
        // 内框的分数坐标：上/下边用 x 分数、左/
        // 右边用 y 分数，另一轴固定在内框上）。
        float[][] top = {{0.10f, 1}, {0.30f, 0}};
        float[][] bot = {{0.90f, 1}, {0.70f, 0}};
        float[][] lft = {{0.30f, 1}, {0.62f, 0}};
        float[][] rgt = {{0.66f, 1}};
        p.setStyle(Paint.Style.FILL);
        for (float[] d : top) {
            drawMoonPhaseDot(cv, b.left + w * d[0],
                    b.top + in, r, d[1] > 0.5f, p);
        }
        for (float[] d : bot) {
            drawMoonPhaseDot(cv, b.left + w * d[0],
                    b.bottom - in, r, d[1] > 0.5f, p);
        }
        for (float[] d : lft) {
            drawMoonPhaseDot(cv, b.left + in,
                    b.top + h * d[0], r,
                    d[1] > 0.5f, p);
        }
        for (float[] d : rgt) {
            drawMoonPhaseDot(cv, b.right - in,
                    b.top + h * d[0], r,
                    d[1] > 0.5f, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** 月相点一枚：实点=满月、环点=亏月。 */
    private static void drawMoonPhaseDot(Canvas cv,
            float cx, float cy, float r,
            boolean full, Paint p) {
        if (full) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(withAlpha(0xFFE8C87E, 217));
            cv.drawCircle(cx, cy, r, p);
        } else {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(r * 0.42f);
            p.setColor(withAlpha(0xFFE8C87E, 217));
            cv.drawCircle(cx, cy, r * 0.79f, p);
            p.setStyle(Paint.Style.FILL);
        }
    }

    /** 重阳边「菊瓣鳞边」：上下两缘半圆瓣连续
     * 排布（scallop），金线勾勒。 */
    private static void drawChongyangRim(Canvas cv,
            Rect b, float radiusPx, float density,
            Paint p) {
        int save = refClip(cv, b, radiusPx);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2f * density);
        p.setColor(withAlpha(0xFFF5B942, 166));
        float step = 32f * density;
        float r = 13f * density;
        for (float x = b.left + 16f * density;
                x < b.right + step; x += step) {
            cv.drawArc(new RectF(x - r, b.top - r,
                    x + r, b.top + r), 0f, 180f,
                    false, p);
            cv.drawArc(new RectF(x - r,
                    b.bottom - r, x + r,
                    b.bottom + r), 180f, 180f, false,
                    p);
        }
        p.setStyle(Paint.Style.FILL);
        cv.restoreToCount(save);
    }

    /** v1147 元旦边：下缘天际线齿状剪影边（小
     * 楼块参差 + 金窗点）+ 上两角金色四角星
     * 芒，四角全包。 */
    private static void drawNewyearRim(Canvas cv,
            Rect b, float radiusPx, float density,
            Paint p) {
        int save = refClip(cv, b, radiusPx);
        float w = b.width();
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF070C1D);
        float step = 22f * density;
        int n = 0;
        for (float x = b.left; x < b.right;
                x += step, n++) {
            float bh = (6f + ((n * 0.61803f) % 1f)
                    * 7f) * density;
            cv.drawRect(x, b.bottom - bh,
                    x + step * 0.82f, b.bottom, p);
        }
        p.setColor(withAlpha(0xFFFFD98A, 170));
        for (int i = 0; i < 12; i++) {
            float fx = ((i * 0.75488f + 0.03f) % 1f);
            float fy = 1f - ((i * 0.61803f) % 1f)
                    * 0.018f;
            float s = 1.3f * density;
            cv.drawRect(b.left + fx * w,
                    b.top + fy * b.height() - s * 2.2f,
                    b.left + fx * w + s,
                    b.top + fy * b.height() - s, p);
        }
        drawFxGlow(cv, b.left + 18f * density,
                b.top + 18f * density, 18f * density,
                0xFFFFD98A, 55, p);
        drawStar4(cv, b.left + 18f * density,
                b.top + 18f * density, 8.5f * density,
                0xFFFFD98A, 255, p);
        drawFxGlow(cv, b.right - 18f * density,
                b.top + 18f * density, 18f * density,
                0xFFFFD98A, 55, p);
        drawStar4(cv, b.right - 18f * density,
                b.top + 18f * density, 8.5f * density,
                0xFFFFD98A, 255, p);
        p.setStyle(Paint.Style.FILL);
        cv.restoreToCount(save);
    }

    /** v1147 劳动边：上缘齿轮齿光弧边（金齿列
     * 与景内朝阳齿环同体）+ 下缘麦穗穗粒点
     * 列边，四角全包。 */
    private static void drawLabourRim(Canvas cv,
            Rect b, float radiusPx, float density,
            Paint p) {
        int save = refClip(cv, b, radiusPx);
        float w = b.width();
        // 上缘齿列：金齿（矩形齿 + 齿间弧光）。
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(0xFFF0CE7E, 205));
        float step = 17f * density;
        float th = 6.5f * density;
        for (float x = b.left + step * 0.2f;
                x < b.right; x += step) {
            cv.drawRect(x, b.top, x + step * 0.52f,
                    b.top + th, p);
        }
        p.setColor(withAlpha(0xFFF0CE7E, 90));
        cv.drawRect(b.left, b.top, b.right,
                b.top + 2f * density, p);
        // 下缘穗粒点列：金色小卵两排错位。
        for (int row = 0; row < 2; row++) {
            float cy = b.bottom - (5f + row * 6.5f)
                    * density;
            for (float x = b.left + 10f * density
                    + row * step * 0.5f; x < b.right;
                    x += step) {
                p.setColor(withAlpha(0xFFF0CE7E,
                        row == 0 ? 215 : 150));
                cv.drawOval(new RectF(x - 2.2f
                        * density, cy - 3.2f * density,
                        x + 2.2f * density,
                        cy + 3.2f * density), p);
            }
        }
        p.setStyle(Paint.Style.FILL);
        cv.restoreToCount(save);
    }

    /** v1147 儿童边：四周云朵 scallop 泡边 +
     * 左上角彩虹弧收角，四角全包（浅底白边、
     * 内衬一线晴空蓝防与浅景糊边）。 */
    private static void drawChildrenRim(Canvas cv,
            Rect b, float radiusPx, float density,
            Paint p) {
        int save = refClip(cv, b, radiusPx);
        float w = b.width();
        float h = b.height();
        float r = 7f * density;
        float step = 12.5f * density;
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(0xFFFFFFFF, 235));
        for (float x = b.left + r; x < b.right;
                x += step) {
            cv.drawCircle(x, b.top + r * 0.45f, r,
                    p);
            cv.drawCircle(x, b.bottom - r * 0.45f,
                    r, p);
        }
        for (float y = b.top + r * 2; y < b.bottom
                - r; y += step) {
            cv.drawCircle(b.left + r * 0.45f, y, r,
                    p);
            cv.drawCircle(b.right - r * 0.45f, y,
                    r, p);
        }
        // 彩虹弧收左上角（同心弧带、角内）。
        float rx = b.left + 3f * density;
        float ry = b.top + 3f * density;
        int[] rb = {0xFFF28B8B, 0xFFF5A65B,
                0xFFF2C14E, 0xFF7FB069, 0xFF7AB2D4,
                0xFF9A97D4};
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3.4f * density);
        for (int i = 0; i < rb.length; i++) {
            float rr = (30f - i * 3.6f) * density;
            p.setColor(withAlpha(rb[i], 220));
            cv.drawArc(new RectF(rx - rr, ry - rr,
                    rx + rr, ry + rr), 0f, 90f,
                    false, p);
        }
        p.setStyle(Paint.Style.FILL);
        cv.restoreToCount(save);
    }

    /** v1147 国庆边：两侧华表柱纹竖边（柱身
     * 竖带 + 云纹弧列）+ 下缘灯笼点列边（单
     * 排小红灯点、非灯笼串），四角全包。 */
    private static void drawNationalRim(Canvas cv,
            Rect b, float radiusPx, float density,
            Paint p) {
        int save = refClip(cv, b, radiusPx);
        float h = b.height();
        // 两侧柱纹竖带：深红柱身 + 金云纹弧。
        for (int side = 0; side < 2; side++) {
            float x0 = side == 0 ? b.left
                    : b.right - 9f * density;
            p.setStyle(Paint.Style.FILL);
            p.setColor(withAlpha(0xFF7E1015, 235));
            cv.drawRect(x0, b.top, x0 + 9f * density,
                    b.bottom, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.6f * density);
            p.setColor(withAlpha(0xFFFFC46B, 190));
            float cx = x0 + 4.5f * density;
            for (float y = b.top + 16f * density;
                    y < b.bottom - 10f * density;
                    y += 30f * density) {
                cv.drawArc(new RectF(cx - 3.4f
                        * density, y - 6f * density,
                        cx + 3.4f * density,
                        y + 6f * density), side == 0
                                ? -80f : 260f, 160f,
                        false, p);
            }
        }
        // 下缘灯点列：红点金芯、单排。
        p.setStyle(Paint.Style.FILL);
        float step = 26f * density;
        for (float x = b.left + 16f * density;
                x < b.right - 8f * density;
                x += step) {
            float cy = b.bottom - 6.5f * density;
            p.setColor(withAlpha(0xFFD92B26, 235));
            cv.drawCircle(x, cy, 3.6f * density, p);
            p.setColor(withAlpha(0xFFFFD98A, 235));
            cv.drawCircle(x, cy, 1.5f * density, p);
        }
        p.setStyle(Paint.Style.FILL);
        cv.restoreToCount(save);
    }

    /** v1147 圣诞边：上缘松枝垂边缀彩球点列 +
     * 下缘积雪波边，四角全包。 */
    private static void drawChristmasRim(Canvas cv,
            Rect b, float radiusPx, float density,
            Paint p) {
        int save = refClip(cv, b, radiusPx);
        float w = b.width();
        // 上缘松枝垂边：深绿三角垂列。
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF0E2A1D);
        float step = 15f * density;
        int n = 0;
        for (float x = b.left; x < b.right;
                x += step, n++) {
            float dl = (8f + ((n * 0.61803f) % 1f)
                    * 6f) * density;
            Path tri = new Path();
            tri.moveTo(x, b.top);
            tri.lineTo(x + step, b.top);
            tri.lineTo(x + step * 0.5f, b.top + dl);
            tri.close();
            cv.drawPath(tri, p);
        }
        // 彩球点列：垂边下沿三色小球。
        int[] bc = {0xFFF28B6B, 0xFFFFD98A,
                0xFF9AD4FF, 0xFFB4F0A0};
        int i = 0;
        for (float x = b.left + 12f * density;
                x < b.right - 6f * density;
                x += 24f * density, i++) {
            float dl = (10f + ((i * 0.75488f) % 1f)
                    * 5f) * density;
            p.setColor(withAlpha(bc[i % 4], 240));
            cv.drawCircle(x, b.top + dl,
                    2.8f * density, p);
            p.setColor(withAlpha(0xFFFFFFFF, 200));
            cv.drawCircle(x - density, b.top + dl
                    - density, 0.9f * density, p);
        }
        // 下缘积雪波边：白波带 + 亮线。
        Path snow = new Path();
        snow.moveTo(b.left, b.bottom);
        snow.lineTo(b.left, b.bottom - 5f * density);
        for (int k = 1; k <= 12; k++) {
            float fx = k / 12f;
            snow.lineTo(b.left + fx * w, b.bottom
                    - (5f + (float) Math.sin(
                            fx * 9.4f) * 2.2f) * density);
        }
        snow.lineTo(b.right, b.bottom);
        snow.close();
        p.setColor(withAlpha(0xFFF7F1E3, 242));
        cv.drawPath(snow, p);
        p.setStyle(Paint.Style.FILL);
        cv.restoreToCount(save);
    }

    /** 通用皮边（v1073）：跟景一起设计的皮肤自有
     * 边框——不规则款走波形带（顶冠 + fullRim 时左
     * 右底三边续带）；规整款走一圈干净的限定色描
     * 边。两种都合法（wei 定「可以规则也可以不规
     * 则，反正是套皮」）。v1076 四角口径（wei 定
     * 「加上面板的四个角、覆盖一下原面板」）：两
     * 款的四个角都各有一枚当节元素骑角收尾（见
     * rimCornerElem），原面板的角与框一律不露
     * 头；大雪雪壳同口径（drawSnowRim fullRim 补
     * 三角骑角松枝）。v1077：角元素锚点改走
     * rimCornerCenter（弧 45° 点 + 钳回矩形内）。 */
    static void drawSkinRim(Canvas cv, Rect b,
            Skin skin, float radiusPx, float density,
            Paint p, boolean fullRim) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        if (isEpicSkin(skin) && !isSpring(skin)) {
            // v1130: 史诗皮边框自带设计（七款分
            // 派：竹编/灯穗瓦当/柳线/金线浪边/星
            // 点框/月相点列/菊瓣鳞边），原边框退
            // 场；春节走下方专属路。
            drawEpicRim(cv, b, skin, radiusPx,
                    density, p);
            return;
        }
        if (isSpring(skin)) {
            // 春节史诗皮边（v1125 定版、v1132 恢
            // 复）：金双线框 + 回纹齿带 + 角灯笼
            // 如意云，专属画家整圈接管。
            drawSpringRim(cv, b, skin, radiusPx,
                    density, p, fullRim);
            return;
        }
        if (!skin.rimIrregular) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.6f * density);
            p.setColor(withAlpha(skin.border, 235));
            RectF inset = new RectF(b);
            inset.inset(0.8f * density, 0.8f * density);
            float r = Math.max(0f,
                    radiusPx - 0.8f * density);
            cv.drawRoundRect(inset, r, r, p);
            p.setStyle(Paint.Style.FILL);
            // v1076 四角口径（规则款同样适用）：
            // 四个圆角弧的 45° 点上各骑一枚小一号
            // 的当节元素收尾——描边盖角之外再加
            // 皮形收尾，四角不露原框。v1077：中心
            // 改由 rimCornerCenter 统一算（弧点 +
            // 钳回内缩矩形内，与旧手算逐值等价、
            // 仅多小半径时的防越界钳制）。
            float cS = 11f * density;
            float[] c1 = rimCornerCenter(inset.left,
                    inset.top, inset.right,
                    inset.bottom, r, cS, true, true);
            float[] c2 = rimCornerCenter(inset.left,
                    inset.top, inset.right,
                    inset.bottom, r, cS, false, true);
            float[] c3 = rimCornerCenter(inset.left,
                    inset.top, inset.right,
                    inset.bottom, r, cS, true, false);
            float[] c4 = rimCornerCenter(inset.left,
                    inset.top, inset.right,
                    inset.bottom, r, cS, false, false);
            rimCornerElem(cv, c1[0], c1[1], cS, skin,
                    density, p);
            rimCornerElem(cv, c2[0], c2[1], cS, skin,
                    density, p);
            rimCornerElem(cv, c3[0], c3[1], cS, skin,
                    density, p);
            rimCornerElem(cv, c4[0], c4[1], cS, skin,
                    density, p);
            p.setStyle(Paint.Style.FILL);
            return;
        }
        int bandC = withAlpha(mix(skin.border,
                skin.sceneBottom, 0.25f), 215);
        float rimT = 6.5f * density;
        float x0 = b.left + density;
        float x1 = b.right - density;
        int seg = 24;
        p.setStyle(Paint.Style.FILL);
        p.setColor(bandC);
        // 顶冠：波形带（鼓包厚薄不匀）。
        Path cap = new Path();
        cap.moveTo(x0, b.top);
        for (int i = 0; i <= seg; i++) {
            float fx = i / (float) seg;
            float x = x0 + (x1 - x0) * fx;
            float th = rimT * (0.55f
                    + 0.30f * (float) Math.sin(
                            fx * 9.4f + 0.8f)
                    + 0.22f * (float) Math.sin(
                            fx * 23.7f + 2.1f));
            cap.lineTo(x, b.top + Math.max(
                    1.6f * density, th));
        }
        cap.lineTo(x1, b.top);
        cap.close();
        cv.drawPath(cap, p);
        if (fullRim) {
            float sideT = rimT * 0.82f;
            int segY = 24;
            Path lsh = new Path();
            lsh.moveTo(b.left, b.top);
            for (int i = 0; i <= segY; i++) {
                float fy = i / (float) segY;
                float y = b.top + h * fy;
                float th = sideT * (0.55f
                        + 0.30f * (float) Math.sin(
                                fy * 8.6f + 1.9f)
                        + 0.22f * (float) Math.sin(
                                fy * 21.3f + 0.4f));
                lsh.lineTo(b.left + Math.max(
                        1.4f * density, th), y);
            }
            lsh.lineTo(b.left, b.bottom);
            lsh.close();
            cv.drawPath(lsh, p);
            Path rsh = new Path();
            rsh.moveTo(b.right, b.top);
            for (int i = 0; i <= segY; i++) {
                float fy = i / (float) segY;
                float y = b.top + h * fy;
                float th = sideT * (0.55f
                        + 0.30f * (float) Math.sin(
                                fy * 7.9f + 4.2f)
                        + 0.22f * (float) Math.sin(
                                fy * 19.1f + 2.8f));
                rsh.lineTo(b.right - Math.max(
                        1.4f * density, th), y);
            }
            rsh.lineTo(b.right, b.bottom);
            rsh.close();
            cv.drawPath(rsh, p);
            Path bsh = new Path();
            bsh.moveTo(b.left, b.bottom);
            for (int i = 0; i <= seg; i++) {
                float fx = i / (float) seg;
                float x = x0 + (x1 - x0) * fx;
                float th = rimT * (0.50f
                        + 0.30f * (float) Math.sin(
                                fx * 10.6f + 3.3f)
                        + 0.22f * (float) Math.sin(
                                fx * 25.9f + 1.2f));
                bsh.lineTo(x, b.bottom - Math.max(
                        1.6f * density, th));
            }
            bsh.lineTo(b.right, b.bottom);
            bsh.close();
            cv.drawPath(bsh, p);
        }
        // 角元素（v1076 四角口径，wei 定「加上面
        // 板的四个角、覆盖一下原面板」）：四个角各
        // 有一枚当节元素骑在边框角上收尾（亮垫 +
        // 本体两层），皮把原面板的角盖严、四角不
        // 露原框。此前只有右上角一枚，其余三角只
        // 有波形带擦过、无收尾。v1077：锚点改走
        // rimCornerCenter——旧方角锚点（入 0.42·s、
        // 上/下 0.30·s）在面板大圆角下中心落进弧
        // 外透明三角（底角只剩亮垫发虚、等于没
        // 盖）且字形探出顶/底边；改骑弧 45° 点并
        // 按字形边长钳回 b 内。
        float brS = 15f * density;
        float[] k1 = rimCornerCenter(b.left, b.top,
                b.right, b.bottom, radiusPx, brS,
                false, true);
        rimCornerElem(cv, k1[0], k1[1], brS, skin,
                density, p);
        float[] k2 = rimCornerCenter(b.left, b.top,
                b.right, b.bottom, radiusPx, brS,
                true, true);
        rimCornerElem(cv, k2[0], k2[1], brS, skin,
                density, p);
        float bS2 = brS * 0.88f;
        float[] k3 = rimCornerCenter(b.left, b.top,
                b.right, b.bottom, radiusPx, bS2,
                true, false);
        rimCornerElem(cv, k3[0], k3[1], bS2, skin,
                density, p);
        float[] k4 = rimCornerCenter(b.left, b.top,
                b.right, b.bottom, radiusPx, bS2,
                false, false);
        rimCornerElem(cv, k4[0], k4[1], bS2, skin,
                density, p);
        p.setStyle(Paint.Style.FILL);
    }

    /** 皮边角元素（v1076）：一枚当节元素骑在指
     * 定角点上——亮垫（上偏 1.2dp）+ 本体（主色
     * 面 + 副色芯）两层，与顶冠角枝同技法；只落
     * 角点/边框带，不进内容区。drawSkinRim 规则/
     * 不规则两路共用。 */
    private static void rimCornerElem(Canvas cv,
            float x, float y, float s, Skin skin,
            float density, Paint p) {
        int glow = skin.accent2 != 0 ? skin.accent2
                : skin.accent;
        drawElement(cv, x, y - 1.2f * density, s,
                skin.element,
                withAlpha(0xFFF4F8FC, 130),
                withAlpha(0xFFF4F8FC, 130), p);
        drawElement(cv, x, y, s, skin.element,
                withAlpha(skin.accent, 235),
                withAlpha(glow, 200), p);
        p.setStyle(Paint.Style.FILL);
    }

    // ================= 药丸整幅景底（v1067） =================

    /** 药丸的外皮（wei 收官口径：皮套在药丸外面、
     * 可以不规则、小元素只在皮上不进内部）：整个
     * Drawable 画的是一层雪夜皮——外轮廓不规整
     * （顶上积雪厚薄不匀、右侧探出一枝松骑在边
     * 线上、底缘微微起伏），皮面是微缩雪夜景
     * （三段渐变夜空 + 月点 + 雪原带 + 冠上微幅
     * 飘雪）。v1068 定版（wei 看截图连点「药丸不
     * 要显示」「就显示后面的套皮」）：v1067 的原
     * 色内胶囊整颗撤掉——可视面就是皮本身，整幅
     * 景填满全颗药丸，文字直接压在景上；景的中
     * 段（文字区）走平滑深底、细节只在上下两
     * 头，守总纲保可读。调用方的 padding 加厚逐
     * 值保留（内容排布/尺寸与 v1067 一字不
     * 变）。动态只在皮上（冠雪微飘），幅度小于
     * 面板/卡面；不在场停跑。 */
    public static class PillSceneBg extends Drawable {
        private final Skin skin;
        private final float density;
        private final boolean white;
        private final Paint p = new Paint(
                Paint.ANTI_ALIAS_FLAG);
        private Handler handler;
        private boolean animating;
        // v1148 I: 春节药丸出入场绽放的推断锚：
        // 本 Drawable 只在药丸在场时被 draw，
        // 两帧间隔 >900ms 即视为一次新出场（宿
        // 主无预显钩、不改任何出入场时序）。
        private long pillLastDrawMs;
        private long pillShownAtMs;
        private final Runnable tick = new Runnable() {
            @Override
            public void run() {
                if (getCallback() == null) {
                    animating = false;
                    return;
                }
                invalidateSelf();
                if (handler != null) {
                    handler.postDelayed(this, 110);
                }
            }
        };

        public PillSceneBg(Skin skin, float density,
                boolean white) {
            this.skin = skin;
            this.density = density;
            // v1073 单一规格（覆盖机制①）：white 入
            // 参忽略，恒走皮肤定版画法（见 PanelBg 注）。
            this.white = false;
        }

        private float dp(float v) {
            return v * density;
        }

        @Override
        public void draw(Canvas cv) {
            Rect b = getBounds();
            float w = b.width();
            float h = b.height();
            if (w <= 0 || h <= 0) {
                return;
            }
            if (isTerm3(skin)) {
                // v1158 乙批: 节气 8 款升三级药
                // 丸（抽象本体 + 预览面色 + 渐变
                // 光带边 + 当节边饰动态），代下
                // 方通用微缩景路。
                drawTermPill3(cv, b,
                        System.currentTimeMillis());
                startAnimIfNeeded();
                return;
            }
            if (isEpicSkin(skin) && !isSpring(skin)) {
                // v1130: 史诗皮药丸逐款定形（预览
                // 定版：灯笼/粥碗/圆灯/青团/三角粽/
                // 双星链/满月盘/菊花），字由调用方
                // 压在皮面上（pillInk 声明配对）。
                // v1132: 春节除外——回退「灯映万
                // 家」后药丸走下方 v1128 原路（微
                // 缩夜景 + 灯笼排 + 福牌签），其
                // isSpring 分支在本方法后段现成。
                drawEpicPill(cv, b,
                        System.currentTimeMillis());
                if (skin.dynamic != DYN_NONE
                        || skin.fxOverlay) {
                    startAnimIfNeeded();
                }
                return;
            }
            if (isSpring(skin)) {
                // v1148 J+I+F: 春节药丸升档专属路
                // （甲版轮廓 + 药丸动态 + 点击回
                // 应），supersede 下方 v1128 微缩
                // 夜景路（其余皮逐字不变）。
                drawSpringPill1148(cv, b,
                        System.currentTimeMillis());
                startAnimIfNeeded();
                return;
            }
            int top = white ? mix(skin.sceneTop,
                    Color.WHITE, 0.80f) : skin.sceneTop;
            int bot = white ? mix(skin.sceneBottom,
                    Color.WHITE, 0.62f)
                    : skin.sceneBottom;
            // 外皮轮廓：胶囊大形 + 顶缘积雪波形
            // （厚薄不匀）+ 右侧探枝鼓包。
            Path skinPath = new Path();
            float r = h / 2f;
            float x0 = b.left + dp(0.5f);
            float x1 = b.right - dp(0.5f);
            skinPath.moveTo(x0 + r * 0.6f, b.top
                    + dp(0.4f));
            int seg = 16;
            for (int i = 1; i <= seg; i++) {
                float fx = i / (float) seg;
                float x = x0 + (x1 - x0) * fx;
                float bulge = dp(1.8f)
                        * (0.5f + 0.5f * (float) Math
                                .sin(fx * 8.2f + 0.6f));
                skinPath.lineTo(x, b.top + dp(0.4f)
                        + bulge * (fx < 0.12f
                                || fx > 0.92f
                                ? 0.3f : 1f));
            }
            skinPath.quadTo(b.right + dp(1.5f),
                    b.top + h * 0.30f, b.right
                            - dp(0.2f), b.top + h * 0.52f);
            skinPath.quadTo(b.right + dp(0.8f),
                    b.bottom - h * 0.22f, x1 - r * 0.5f,
                    b.bottom - dp(0.4f));
            skinPath.lineTo(x0 + r * 0.6f,
                    b.bottom - dp(0.4f));
            skinPath.quadTo(b.left - dp(0.6f),
                    b.top + h * 0.5f, x0 + r * 0.6f,
                    b.top + dp(0.4f));
            skinPath.close();
            int save = cv.save();
            cv.clipPath(skinPath);
            // 皮面：微缩雪夜景填满整颗药丸（v1068：
            // 无内胶囊，景就是可视面）——三段渐变
            // 夜空（顶 → 中段平滑深底 → 底，文字区
            // 落在中段深底上保可读）+ 右上月点 +
            // 底带雪原 + 冠下雪原亮带。
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(b.left,
                    b.top, b.left, b.bottom,
                    new int[]{top, mix(top, bot, 0.55f),
                            bot},
                    new float[]{0f, 0.55f, 1f},
                    Shader.TileMode.CLAMP));
            cv.drawRect(b, p);
            p.setShader(null);
            // 天体点（右上）：v1073 全量化——大雪仍是
            // 月点雪白，其余节走当节副色光点。
            int glow = skin.accent2 != 0 ? skin.accent2
                    : skin.accent;
            p.setColor(withAlpha(isDaxue(skin)
                    ? 0xFFF2F7FB : glow, 200));
            cv.drawCircle(b.right - dp(13),
                    b.top + dp(6.5f), dp(2.6f), p);
            if (isSpring(skin)) {
                // v1125 春节史诗药丸：底带走暖红地
                // 光（代雪原亮带）+ 顶缘一排小灯笼
                // 骑边（只在皮上、不进内部文字区）。
                p.setColor(withAlpha(mix(bot,
                        skin.accent, 0.38f), 205));
                cv.drawRect(b.left, b.bottom - dp(5),
                        b.right, b.bottom, p);
                drawSpringPillLanterns(cv, b,
                        System.currentTimeMillis());
            } else {
                p.setColor(withAlpha(mix(bot,
                        Color.WHITE,
                        white ? 0.20f : 0.50f), 235));
                cv.drawRect(b.left, b.bottom - dp(5),
                        b.right, b.bottom, p);
            }
            // 冠上微飘粒（只在皮的上带，幅度小；大雪
            // 是雪点、其余节是副色微光点）。
            long t = System.currentTimeMillis();
            for (int i = 0; i < 6; i++) {
                float seed = (i * 0.61803f) % 1f;
                float yy = (seed + t * 0.006f / 1000f
                        * (1 + i % 3)) % 1f;
                float xx = (i * 0.75488f) % 1f;
                p.setColor(isDaxue(skin)
                        ? Color.argb(96, 255, 255, 255)
                        : withAlpha(glow, 96));
                cv.drawCircle(b.left + xx * w,
                        b.top + yy * dp(9),
                        dp(0.9f) + (i % 2) * dp(0.5f),
                        p);
            }
            cv.restoreToCount(save);
            // 皮的外缘描边（限定色，沿不规则轮廓）。
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1));
            p.setColor(withAlpha(skin.border, 200));
            cv.drawPath(skinPath, p);
            p.setStyle(Paint.Style.FILL);
            // v1068：内胶囊已整颗撤掉（见类注）——
            // 这里不再画任何原色底/原描边，景面之
            // 上只剩皮的外缘描边（上方已画）与边框
            // 小元素。
            // 边框小元素：右侧当节元素骑在药丸右边
            // 线上（皮的外缘处，不进内部；锚点由
            // v1067 的内胶囊右缘改到外皮右缘）。
            // v1073 全量化：大雪仍是松枝，其余节换
            // 当节元素、本体色走当节主色压深。
            float brS = dp(13);
            float brX = b.right - dp(2);
            float brY = b.top + h / 2f;
            int pineC = isDaxue(skin)
                    ? mix(0xFF1E4634, skin.accent, 0.30f)
                    : mix(skin.accent, 0xFF0A121E, 0.25f);
            if (isSpring(skin)) {
                // v1125: 春节不用右缘通用元素——改
                // 右上骑边的圆形福字挂牌（预览药丸
                // 小样：金环红牌 + 金「福」）。
                drawSpringPillTag(cv, b);
            } else {
                drawElement(cv, brX, brY - dp(1), brS,
                        skin.element,
                        withAlpha(0xFFF4F8FC, 150),
                        withAlpha(0xFFF4F8FC, 150), p);
                drawElement(cv, brX, brY, brS,
                        skin.element, withAlpha(pineC, 235),
                        withAlpha(pineC, 200), p);
            }
            if (skin.dynamic != DYN_NONE) {
                startAnimIfNeeded();
            }
        }

        /** v1148 J 甲版轮廓 + I 药丸动态 + F 药
         * 丸点击回应（春节药丸升档专属）：
         * 本体=四角半径各异的抽象不规则圆角（本
         * 体抽象、具象不作本体）、面 #3A0F18→
         * #5C1010 纵向渐变（字 #FFF3D6 声明、
         * 按最亮端复算 ≥12.39:1）；下缘边框垂
         * 一串 4 盏小灯笼（只蹲边框）；边框流光
         * 绕行 5.0s linear（2 图元）+ 灯点正弦
         * 明灭 2.4s 逐枚相位差 0.6s（同刻亮起
         * ≤4 盏、光晕+芯 8 图元）+ 皮面微光扫
         * 过 4.6s 周期（静默 2.9s+扫过 1.7s、
         * cubic-bezier(.45,0,.25,1)、峰值
         * alpha 30、1 图元）= 常驻 11 图元/帧
         * （110ms tick 单列）；出场绽放=流光自
         * 左端绽开绕满一圈 0.55s easeOutCubic+
         * 灯点依次亮起（一次性）；F 点药丸时灯
         * 笼应声亮+6 粒金尘迸溅（一次性）。全
         * 部装饰收在药丸盒内、窗口/触摸零变化，
         * 出入场行为时序逐毫秒不变。 */
        private void drawSpringPill1148(Canvas cv,
                Rect b, long tMs) {
            float w = b.width();
            float h = b.height();
            if (pillShownAtMs == 0
                    || tMs - pillLastDrawMs > 900L) {
                pillShownAtMs = tMs;
            }
            pillLastDrawMs = tMs;
            float bloomRaw = Math.min(1f,
                    (tMs - pillShownAtMs) / 550f);
            float bloom = 1f - (1f - bloomRaw)
                    * (1f - bloomRaw)
                    * (1f - bloomRaw);
            boolean blooming = bloomRaw < 1f;
            // 本体（甲版不规则圆角，四角半径各异）。
            RectF bodyR = new RectF(b.left + dp(0.5f),
                    b.top + dp(0.5f),
                    b.right - dp(0.5f),
                    b.bottom - dp(0.5f));
            Path body = new Path();
            body.addRoundRect(bodyR,
                    new float[]{h * 0.50f, h * 0.50f,
                            h * 0.38f, h * 0.38f,
                            h * 0.52f, h * 0.52f,
                            h * 0.40f, h * 0.40f},
                    Path.Direction.CW);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(b.left,
                    b.top, b.left, b.bottom,
                    0xFF3A0F18, 0xFF5C1010,
                    Shader.TileMode.CLAMP));
            cv.drawPath(body, p);
            p.setShader(null);
            int save = cv.save();
            cv.clipPath(body);
            // I) 皮面微光扫过。
            long sheenPh = tMs % 4600L;
            if (sheenPh >= 2900L) {
                float prog = (sheenPh - 2900L)
                        / 1700f;
                float eased = cubicBezier(prog,
                        0.45f, 0f, 0.25f, 1f);
                int sA = Math.round(30f
                        * (float) Math.sin(Math.PI
                                * prog));
                if (sA > 2) {
                    float cx = b.left - w * 0.2f
                            + eased * w * 1.4f;
                    int saveS = cv.save();
                    cv.translate(cx,
                            b.top + h / 2f);
                    cv.rotate(16f);
                    float bw = w * 0.20f;
                    p.setShader(new LinearGradient(
                            -bw / 2f, 0, bw / 2f, 0,
                            new int[]{withAlpha(
                                            0xFFFFF3D6,
                                            0),
                                    withAlpha(
                                            0xFFFFF3D6,
                                            sA),
                                    withAlpha(
                                            0xFFFFF3D6,
                                            0)},
                            new float[]{0f, 0.5f, 1f},
                            Shader.TileMode.CLAMP));
                    cv.drawRect(-bw / 2f, -h,
                            bw / 2f, h, p);
                    p.setShader(null);
                    cv.restoreToCount(saveS);
                }
            }
            // 下缘灯笼串（4 盏，只蹲边框）+ I 灯
            // 点明灭 + F 应声亮。
            float tapAge = springTapAge(tMs,
                    TAP_PILL);
            float tapEnv = tapAge >= 0f
                    ? (float) Math.sin(Math.PI
                            * Math.min(1f,
                                    tapAge / 0.67f))
                    : 0f;
            float[] lampFx = {0.38f, 0.46f, 0.54f,
                    0.62f};
            for (int k = 0; k < lampFx.length;
                    k++) {
                float lx = b.left + w * lampFx[k];
                float ly = b.bottom - dp(4.6f);
                float tw = 0.5f + 0.5f
                        * (float) Math.sin(
                                2 * Math.PI * (tMs
                                        - k * 600L)
                                        / 2400.0);
                if (blooming) {
                    // 出场：灯点依次亮起。
                    float on = Math.min(1f,
                            Math.max(0f, bloomRaw
                                    * 1.6f - k * 0.2f));
                    tw = on * (0.4f + 0.6f * tw);
                }
                int gA = Math.round(40f + 46f * tw
                        + 80f * tapEnv);
                p.setColor(withAlpha(0xFFFFB45E,
                        Math.min(200, gA)));
                cv.drawCircle(lx, ly, dp(4.8f), p);
                p.setColor(withAlpha(0xFFF0762A,
                        225));
                cv.drawOval(new RectF(lx - dp(2.5f),
                        ly - dp(3.2f), lx + dp(2.5f),
                        ly + dp(3.2f)), p);
                p.setColor(0xFFFFE9B0);
                cv.drawCircle(lx, ly, dp(1.1f), p);
            }
            // F) 金尘迸溅 6 粒（点药丸一次性）。
            if (tapAge >= 0f) {
                float ease = 1f - (1f - tapAge)
                        * (1f - tapAge)
                        * (1f - tapAge);
                int dA = Math.round(160f
                        * (1f - tapAge));
                if (dA > 2) {
                    float px = b.left + w / 2f;
                    float py = b.top + dp(7);
                    p.setColor(withAlpha(0xFFFFD98A,
                            dA));
                    for (int i = 0; i < 6; i++) {
                        double ang = Math.toRadians(
                                25f + i * 26f);
                        float dist = ease * (15f
                                + (i % 3) * 6f)
                                * density;
                        cv.drawCircle(px
                                        + (float) Math
                                                .cos(ang)
                                                * dist,
                                py + (float) Math
                                                .sin(ang)
                                                * dist
                                        + ease * ease
                                                * 8f
                                                * density,
                                1.5f * density, p);
                    }
                }
            }
            cv.restoreToCount(save);
            // I) 边框流光绕行（PathMeasure 取段：
            // 头亮段+尾迹段 2 图元；出场期改走绽
            // 开——自左端起随 bloom 展开）。
            android.graphics.PathMeasure pm =
                    new android.graphics.PathMeasure(
                            body, false);
            float len = pm.getLength();
            if (len > 0) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                if (blooming) {
                    Path segB = new Path();
                    pm.getSegment(0, bloom * len,
                            segB, true);
                    p.setStrokeWidth(dp(1.8f));
                    p.setColor(withAlpha(0xFFFFF3D6,
                            210));
                    cv.drawPath(segB, p);
                } else {
                    float head = (tMs % 5000L)
                            / 5000f * len;
                    Path segT = new Path();
                    float from = head - len * 0.10f;
                    if (from < 0) {
                        from += len;
                    }
                    pm.getSegment(from,
                            from + len * 0.10f,
                            segT, true);
                    p.setStrokeWidth(dp(1.6f));
                    p.setColor(withAlpha(0xFFF2CE84,
                            70));
                    cv.drawPath(segT, p);
                    Path segH = new Path();
                    pm.getSegment(head,
                            head + len * 0.025f,
                            segH, true);
                    p.setColor(withAlpha(0xFFFFF3D6,
                            190));
                    cv.drawPath(segH, p);
                }
                p.setStrokeCap(Paint.Cap.BUTT);
            }
            // 本体金边（甲版边框基线，限定色）。
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1));
            p.setColor(withAlpha(0xFFE8B34B, 150));
            cv.drawPath(body, p);
            p.setStyle(Paint.Style.FILL);
            // 福字挂牌（现行春节药丸元素，骑右上
            // 边、只在皮上）。
            drawSpringPillTag(cv, b);
        }

        /** v1125 春节药丸顶缘小灯笼排：左五右三、
         * 骑在皮的上边带里（微缩灯形：金盖 + 红
         * 身 + 暖光晕），不进内部文字区。 */
        private void drawSpringPillLanterns(Canvas cv,
                Rect b, long tMs) {
            // v1126: 接时间相位——v1125 的药丸灯笼
            // 是无时间参的死画（景在药丸上恒静
            // 止）；现与面板灯笼同节拍（1800ms
            // 摆幅周期）逐盏错相轻晃、暖晕同拍呼
            // 吸（1300ms）。驱动走 PillSceneBg 既
            // 有 110ms tick（春节 dynamic!=NONE
            // 本就在跑，帧率口径不变）。
            float[] leftX = {10f, 21f, 32f, 43f, 54f};
            int i = 0;
            for (float dx : leftX) {
                drawSpringPillLantern(cv,
                        b.left + dp(dx),
                        b.top + dp(4.6f), tMs,
                        i++ * 0.9f);
            }
            float[] rightX = {64f, 53f, 42f};
            for (float dx : rightX) {
                drawSpringPillLantern(cv,
                        b.right - dp(dx),
                        b.top + dp(4.6f), tMs,
                        i++ * 0.9f);
            }
        }

        private void drawSpringPillLantern(Canvas cv,
                float cx, float cy, long tMs,
                float phase) {
            // v1126: 相位驱动——横向轻晃（与面板灯
            // 笼同 1800ms 周期、幅 0.55dp）+ 暖晕
            // 呼吸（1300ms、alpha 46±14）。
            cx += (float) Math.sin(tMs / 1800.0
                    + phase) * dp(0.55f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(withAlpha(skin.accent2,
                    46 + (int) (14 * Math.sin(
                            tMs / 1300.0 + phase))));
            cv.drawCircle(cx, cy, dp(5.4f), p);
            p.setColor(mix(skin.accent, Color.WHITE,
                    0.16f));
            cv.drawOval(new RectF(cx - dp(2.9f),
                    cy - dp(3.6f), cx + dp(2.9f),
                    cy + dp(3.6f)), p);
            p.setColor(0xFFC9962E);
            cv.drawRect(cx - dp(1.7f), cy - dp(4.3f),
                    cx + dp(1.7f), cy - dp(3.2f), p);
            cv.drawRect(cx - dp(1.4f), cy + dp(3.2f),
                    cx + dp(1.4f), cy + dp(4.2f), p);
        }

        /** v1125 春节药丸福字挂牌：右上骑边圆牌
         * （红牌金环 + 金「福」字），代通用右缘
         * 元素。 */
        private void drawSpringPillTag(Canvas cv,
                Rect b) {
            float cx = b.right - dp(15);
            float cy = b.top + dp(2.5f);
            float r = dp(9.5f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(mix(skin.accent, 0xFF180402,
                    0.14f));
            cv.drawCircle(cx, cy, r, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1.4f));
            p.setColor(withAlpha(0xFFE8B34B, 235));
            cv.drawCircle(cx, cy, r - dp(0.7f), p);
            p.setStyle(Paint.Style.FILL);
            if (springSerifBold == null) {
                springSerifBold = android.graphics
                        .Typeface.create(
                                android.graphics.Typeface
                                        .SERIF,
                                android.graphics.Typeface
                                        .BOLD);
            }
            p.setColor(0xFFF6DFA0);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(springSerifBold);
            p.setTextSize(dp(10));
            Paint.FontMetrics fm = p.getFontMetrics();
            cv.drawText("福", cx, cy
                    - (fm.ascent + fm.descent) / 2f, p);
            p.setTextAlign(Paint.Align.LEFT);
            p.setTypeface(android.graphics.Typeface
                    .DEFAULT);
        }

        /** v1130: 史诗皮药丸分派（预览逐款定形：
         * 药丸本体不显示，字直接压在皮面上）。 */
        /** v1158 甲批药丸（I 11/帧 + J + F）:
         * 本体 = epicPillBody 抽象不规则轮廓、
         * 面色按预览 J（竖向三段渐变自面色派
         * 生），边框 = 主副色渐变光带 + 绕行流
         * 光头尾 2 + 当节边饰点 8 明灭 + 皮面
         * 微光扫过 1 = 常驻 11/帧；入场边饰依
         * 次亮起（shown-at 推断、同春节口径、
         * 不改出入场时序）；F 点药丸按各款预
         * 览回应（边饰应声亮 + 专属迸溅）。 */
        private void drawFest4Pill(Canvas cv,
                Rect b, long tMs) {
            float w = b.width();
            float h = b.height();
            if (pillShownAtMs == 0
                    || tMs - pillLastDrawMs > 900L) {
                pillShownAtMs = tMs;
            }
            pillLastDrawMs = tMs;
            float bloomRaw = Math.min(1f,
                    (tMs - pillShownAtMs) / 550f);
            float bloom = 1f - (1f - bloomRaw)
                    * (1f - bloomRaw)
                    * (1f - bloomRaw);
            boolean blooming = bloomRaw < 1f;
            int face;
            float seed;
            long orbitMs;
            switch (skin.id) {
                case "laba":
                    face = 0xFF3A2010; seed = 0.9f;
                    orbitMs = 5500L; break;
                case "yuanxiao":
                    face = 0xFF38143E; seed = 1.7f;
                    orbitMs = 5000L; break;
                case "qingming":
                    face = 0xFF2F4A38; seed = 2.9f;
                    orbitMs = 6000L; break;
                case "duanwu":
                    face = 0xFF0C4A42; seed = 3.7f;
                    orbitMs = 5000L; break;
                case "qixi":
                    face = 0xFF232052; seed = 4.9f;
                    orbitMs = 5500L; break;
                case "zhongqiu":
                    face = 0xFFF7E7BE; seed = 5.7f;
                    orbitMs = 6000L; break;
                case "chongyang":
                default:
                    face = 0xFF553418; seed = 6.3f;
                    orbitMs = 5500L; break;
            }
            Path body = epicPillBody(b, seed);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(b.left,
                    b.top, b.left, b.bottom,
                    new int[]{mix(face, Color.WHITE,
                                    0.14f), face,
                            mix(face, Color.BLACK,
                                    0.22f)},
                    new float[]{0f, 0.45f, 1f},
                    Shader.TileMode.CLAMP));
            cv.drawPath(body, p);
            p.setShader(null);
            int save = cv.save();
            cv.clipPath(body);
            // I 皮面微光扫过 1（5s 级、各款同
            // 律、色走副色）。
            long sheenPh = tMs % 5000L;
            if (sheenPh >= 3300L) {
                float prog = (sheenPh - 3300L)
                        / 1700f;
                int sA = Math.round(26f
                        * (float) Math.sin(Math.PI
                                * prog));
                if (sA > 2) {
                    float cx = b.left - w * 0.2f
                            + cubicBezier(prog,
                                    0.45f, 0f, 0.25f,
                                    1f) * w * 1.4f;
                    int sv = cv.save();
                    cv.translate(cx, b.top + h / 2f);
                    cv.rotate(16f);
                    float bw2 = w * 0.2f;
                    int sheenCol = skin.accent2 != 0
                            ? skin.accent2
                            : 0xFFFFF3D6;
                    p.setShader(new LinearGradient(
                            -bw2 / 2f, 0, bw2 / 2f, 0,
                            new int[]{withAlpha(
                                            sheenCol, 0),
                                    withAlpha(
                                            sheenCol,
                                            sA),
                                    withAlpha(
                                            sheenCol,
                                            0)},
                            new float[]{0f, 0.5f, 1f},
                            Shader.TileMode.CLAMP));
                    cv.drawRect(-bw2 / 2f, -h,
                            bw2 / 2f, h, p);
                    p.setShader(null);
                    cv.restoreToCount(sv);
                }
            }
            // F 药丸点击相位（边饰应声亮 + 迸
            // 溅在 clip 外层画，见尾段）。
            float tapAge = skinTapAge(skin.id, tMs,
                    TAP_PILL);
            float tapEnv = tapAge >= 0f
                    ? (float) Math.sin(Math.PI
                            * Math.min(1f,
                                    tapAge / 0.67f))
                    : 0f;
            // 边饰点 8: 逐款形态（只蹲边框）。
            drawFest4PillDeco(cv, b, tMs, bloomRaw,
                    blooming, tapEnv);
            cv.restoreToCount(save);
            // 边框渐变光带（主副色）+ I 绕行流
            // 光 2（头 + 尾迹；入场期改绽开）。
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1.8f));
            p.setShader(new LinearGradient(b.left,
                    b.top, b.right, b.top,
                    new int[]{skin.accent,
                            skin.accent2 != 0
                                    ? skin.accent2
                                    : skin.accent,
                            skin.accent},
                    new float[]{0f, 0.5f, 1f},
                    Shader.TileMode.CLAMP));
            cv.drawPath(body, p);
            p.setShader(null);
            android.graphics.PathMeasure pm =
                    new android.graphics.PathMeasure(
                            body, false);
            float len = pm.getLength();
            if (len > 0) {
                p.setStrokeCap(Paint.Cap.ROUND);
                if (blooming) {
                    Path segB = new Path();
                    pm.getSegment(0, bloom * len,
                            segB, true);
                    p.setStrokeWidth(dp(1.9f));
                    p.setColor(withAlpha(
                            skin.accent2 != 0
                                    ? skin.accent2
                                    : skin.accent,
                            215));
                    cv.drawPath(segB, p);
                } else {
                    float head = (tMs % orbitMs)
                            / (float) orbitMs * len;
                    float span = len * 0.10f;
                    Path segH = new Path();
                    float fromH = head - span;
                    if (fromH < 0) {
                        fromH += len;
                    }
                    pm.getSegment(fromH,
                            fromH + span, segH, true);
                    p.setStrokeWidth(dp(1.9f));
                    p.setColor(withAlpha(
                            skin.accent2 != 0
                                    ? skin.accent2
                                    : skin.accent,
                            190));
                    cv.drawPath(segH, p);
                    Path segT = new Path();
                    float fromT = head - span * 2.1f;
                    if (fromT < 0) {
                        fromT += len;
                    }
                    pm.getSegment(fromT,
                            fromT + span, segT, true);
                    p.setStrokeWidth(dp(1.6f));
                    p.setColor(withAlpha(
                            skin.accent, 80));
                    cv.drawPath(segT, p);
                }
                p.setStrokeCap(Paint.Cap.BUTT);
            }
            p.setStyle(Paint.Style.FILL);
            // F 迸溅（逐款专属、一次性）。
            if (tapAge >= 0f) {
                drawFest4PillBurst(cv, b, tapAge);
            }
        }

        /** 甲批药丸边饰点 8 逐款形态。 */
        private void drawFest4PillDeco(Canvas cv,
                Rect b, long tMs, float bloomRaw,
                boolean blooming, float tapEnv) {
            float w = b.width();
            float h = b.height();
            boolean topEdge = "yuanxiao".equals(
                    skin.id) || "qixi".equals(skin.id);
            float ey = topEdge ? b.top + dp(4.2f)
                    : b.bottom - dp(4.2f);
            for (int k = 0; k < 8; k++) {
                float fx = 0.16f + k * 0.0971f;
                float dx = b.left + w * fx;
                float tw = 0.5f + 0.5f
                        * (float) Math.sin(2
                                * Math.PI * (tMs
                                        - k * 300L)
                                        / 2400.0);
                if (blooming) {
                    float on = Math.min(1f,
                            Math.max(0f, bloomRaw
                                    * 1.7f - k * 0.1f));
                    tw = on * (0.35f + 0.65f * tw);
                }
                float boost = 1f + 0.9f * tapEnv;
                switch (skin.id) {
                    case "laba": {
                        // 五谷豆点：暖色小椭圆交替。
                        int[] bean = {0xFFF2CE84,
                                0xFFE85D5D,
                                0xFFB98A4A,
                                0xFF7FA86B};
                        p.setColor(withAlpha(
                                bean[k % 4],
                                Math.round(120f
                                        + 110f * tw
                                        * boost)));
                        int sv = cv.save();
                        cv.translate(dx, ey);
                        cv.rotate(k % 2 == 0
                                ? -18f : 14f);
                        cv.drawOval(new RectF(
                                -dp(2.3f) * boost,
                                -dp(1.6f) * boost,
                                dp(2.3f) * boost,
                                dp(1.6f) * boost), p);
                        cv.restoreToCount(sv);
                        break;
                    }
                    case "yuanxiao": {
                        // 垂穗灯点：彩光晕点。
                        int[] pal = {0xFFFF6B5E,
                                0xFFFFD166,
                                0xFF5ED6C4,
                                0xFFFF9EC7};
                        drawFxGlow(cv, dx, ey,
                                dp(4.4f) * boost,
                                pal[k % 4],
                                Math.round(60f
                                        + 80f * tw
                                        * boost), p);
                        break;
                    }
                    case "qingming": {
                        // 柳叶点：青绿小叶斜置。
                        int sv = cv.save();
                        cv.translate(dx, ey);
                        cv.rotate(-24f + 10f * tw);
                        p.setColor(withAlpha(
                                0xFF7FA86B,
                                Math.round(130f
                                        + 90f * tw
                                        * boost)));
                        cv.drawOval(new RectF(
                                -dp(2.6f), -dp(1.2f),
                                dp(2.6f), dp(1.2f)),
                                p);
                        cv.restoreToCount(sv);
                        break;
                    }
                    case "duanwu": {
                        // 浪卷点：小弧卷。
                        p.setStyle(Paint.Style.STROKE);
                        p.setStrokeWidth(dp(1.3f));
                        p.setStrokeCap(
                                Paint.Cap.ROUND);
                        p.setColor(withAlpha(
                                0xFF7FE8C8,
                                Math.round(120f
                                        + 100f * tw
                                        * boost)));
                        cv.drawArc(new RectF(
                                dx - dp(3f), ey
                                        - dp(2.6f),
                                dx + dp(3f), ey
                                        + dp(2.6f)),
                                180f, 300f, false, p);
                        p.setStrokeCap(
                                Paint.Cap.BUTT);
                        p.setStyle(Paint.Style.FILL);
                        break;
                    }
                    case "qixi": {
                        // 星点：四角星 + 微点交替。
                        if (k % 2 == 0) {
                            drawStar4(cv, dx, ey,
                                    dp(2.9f) * boost,
                                    0xFFEDEAFF,
                                    Math.round(120f
                                            + 110f * tw
                                            * boost),
                                    p);
                        } else {
                            p.setColor(withAlpha(
                                    0xFFBDB4F2,
                                    Math.round(120f
                                            + 100f
                                            * tw)));
                            cv.drawCircle(dx, ey,
                                    dp(1.15f), p);
                        }
                        break;
                    }
                    case "zhongqiu": {
                        // 月相点：亮盘 + 影盘偏移。
                        float rr = dp(2.2f) * boost;
                        float phCyc = (k % 4) / 4f
                                + 0.12f * tw;
                        p.setColor(withAlpha(
                                0xFF8A6A20,
                                Math.round(150f
                                        + 80f * tw)));
                        cv.drawCircle(dx, ey, rr, p);
                        p.setColor(withAlpha(
                                0xFF553418,
                                Math.round(110f
                                        * (1f - phCyc
                                                * 0.6f))));
                        cv.drawCircle(dx + rr
                                * (0.3f + 0.5f
                                        * phCyc),
                                ey, rr * 0.8f, p);
                        break;
                    }
                    case "chongyang":
                    default: {
                        // scallop 菊瓣鳞。
                        drawPetalShape(cv, dx, ey,
                                dp(4.2f) * boost,
                                dp(2.5f),
                                90f + (k % 2 == 0
                                        ? -8f : 8f),
                                k % 3 == 0
                                        ? 0xFFE8A33D
                                        : 0xFFF5B942,
                                Math.round(130f
                                        + 95f * tw
                                        * boost), p);
                        break;
                    }
                }
            }
        }

        /** 甲批药丸 F 迸溅逐款专属（一次性、
         * 900ms 窗内）。 */
        private void drawFest4PillBurst(Canvas cv,
                Rect b, float tapAge) {
            float w = b.width();
            float h = b.height();
            float ease = 1f - (1f - tapAge)
                    * (1f - tapAge);
            float cx = b.left + w / 2f;
            int a = Math.round(175f * (1f - tapAge));
            if (a <= 2) {
                return;
            }
            switch (skin.id) {
                case "laba": {
                    float py = b.top + dp(6);
                    for (int i = 0; i < 5; i++) {
                        double ang = Math.toRadians(
                                30f + i * 30f);
                        float dist = ease * (12f
                                + (i % 3) * 5f)
                                * density;
                        p.setColor(withAlpha(
                                i % 2 == 0
                                        ? 0xFFFFD98A
                                        : 0xFFFF9A4A,
                                a));
                        cv.drawCircle(cx
                                        + (float) Math
                                                .cos(ang)
                                                * dist,
                                py + (float) Math
                                                .sin(ang)
                                                * dist
                                        + ease * ease
                                                * 6f
                                                * density,
                                1.4f * density, p);
                    }
                    break;
                }
                case "yuanxiao": {
                    int[] pal = {0xFFFF6B5E,
                            0xFFFFD166, 0xFF5ED6C4,
                            0xFFFF9EC7};
                    float py = b.top + dp(6);
                    for (int i = 0; i < 6; i++) {
                        double ang = Math.toRadians(
                                15f + i * 34f);
                        float dist = ease * (11f
                                + (i % 3) * 5f)
                                * density;
                        int sv = cv.save();
                        cv.translate(cx
                                        + (float) Math
                                                .cos(ang)
                                                * dist,
                                py + (float) Math
                                                .sin(ang)
                                                * dist
                                        + ease * ease
                                                * 6f
                                                * density);
                        cv.rotate(i * 43f
                                + ease * 130f);
                        p.setColor(withAlpha(
                                pal[i % 4], a));
                        cv.drawRect(-dp(1.5f),
                                -dp(0.9f), dp(1.5f),
                                dp(0.9f), p);
                        cv.restoreToCount(sv);
                    }
                    break;
                }
                case "qingming": {
                    // 小涟漪一圈（底缘中点扩散）。
                    int sv = cv.save();
                    cv.translate(cx, b.bottom
                            - dp(5));
                    cv.scale(1f, 0.38f);
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(dp(1f));
                    p.setColor(withAlpha(0xFFA9CFA0,
                            a));
                    cv.drawCircle(0, 0, dp(3f)
                            + ease * dp(13f), p);
                    cv.restoreToCount(sv);
                    p.setStyle(Paint.Style.FILL);
                    break;
                }
                case "duanwu": {
                    float py = b.bottom - dp(7);
                    for (int i = 0; i < 6; i++) {
                        float vx = (i - 2.5f)
                                * w * 0.055f;
                        float vy0 = h * (0.20f
                                + (i % 3) * 0.07f);
                        p.setColor(withAlpha(
                                i % 2 == 0
                                        ? 0xFFBFF2DF
                                        : 0xFFEAFBF2,
                                a));
                        cv.drawCircle(cx + vx
                                        * tapAge,
                                py - vy0 * tapAge
                                        + vy0 * 1.25f
                                                * tapAge
                                                * tapAge,
                                dp(1.15f), p);
                    }
                    break;
                }
                case "qixi": {
                    float py = b.top + dp(6);
                    for (int i = 0; i < 5; i++) {
                        double ang = Math.toRadians(
                                25f + i * 32f);
                        float dist = ease * (11f
                                + (i % 3) * 4.6f)
                                * density;
                        p.setColor(withAlpha(
                                0xFFDCD6FF, a));
                        cv.drawCircle(cx
                                        + (float) Math
                                                .cos(ang)
                                                * dist,
                                py + (float) Math
                                                .sin(ang)
                                                * dist,
                                1.25f * density, p);
                    }
                    drawStar4(cv, cx, py, dp(3.6f),
                            0xFFF4F1FF, a, p);
                    break;
                }
                case "zhongqiu": {
                    float py = b.top + dp(5);
                    for (int i = 0; i < 3; i++) {
                        float px = cx + (i - 1)
                                * w * 0.10f * ease;
                        float py2 = py + ease * ease
                                * (h * 0.5f
                                        + i * dp(2f));
                        drawPetalShape(cv, px, py2,
                                dp(3.8f), dp(2.2f),
                                ease * 110f + i * 40f,
                                0xFF8A6A20, a, p);
                    }
                    break;
                }
                case "chongyang":
                default: {
                    float py = b.bottom - dp(6);
                    for (int i = 0; i < 5; i++) {
                        float px = cx + ease
                                * (10f + i * 6f)
                                * density;
                        float py2 = py - ease
                                * (i % 3) * dp(2.4f)
                                + ease * ease * dp(3f);
                        drawPetalShape(cv, px, py2,
                                dp(3.6f), dp(2.1f),
                                ease * 140f + i * 36f,
                                i % 2 == 0
                                        ? 0xFFF5B942
                                        : 0xFFE8A33D,
                                a, p);
                    }
                    break;
                }
            }
        }

        /** v1158 乙批药丸（三级）：抽象本体 +
         * 预览面色 + 渐变光带边 + 当节边饰上
         * 下交替列（动态轻摆/明灭）+ 绕行光 2
         * ——图元 ≈ 光带 1 + 边饰 10 + 绕行 2
         * + 面微光 1 ≈ 14 以内（冬至 10 口径
         * 边饰减为 8）。无覆盖层、无点击特效
         * （三级口径）。 */
        private void drawTermPill3(Canvas cv,
                Rect b, long tMs) {
            float w = b.width();
            float h = b.height();
            int faceTop;
            int faceBot;
            float seed;
            switch (skin.id) {
                case "lichun":
                    faceTop = 0xFF1E5B47;
                    faceBot = 0xFF0F3529;
                    seed = 0.9f; break;
                case "yushui":
                    faceTop = 0xFF2E5A7A;
                    faceBot = 0xFF1B3A54;
                    seed = 1.9f; break;
                case "mangzhong":
                    faceTop = 0xFF6E521C;
                    faceBot = 0xFF2A6B47;
                    seed = 2.7f; break;
                case "xiaoshu":
                    faceTop = 0xFF7E4652;
                    faceBot = 0xFF4E2A33;
                    seed = 3.9f; break;
                case "liqiu":
                    faceTop = 0xFF54688C;
                    faceBot = 0xFF2E3E5C;
                    seed = 4.7f; break;
                case "hanlu":
                    faceTop = 0xFF2E5A7A;
                    faceBot = 0xFF18334C;
                    seed = 5.5f; break;
                case "dongzhi":
                    faceTop = 0xFF36306A;
                    faceBot = 0xFF1D1A42;
                    seed = 6.1f; break;
                case "xiaohan":
                default:
                    faceTop = 0xFF26526E;
                    faceBot = 0xFF14334A;
                    seed = 6.9f; break;
            }
            Path body = epicPillBody(b, seed);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(b.left,
                    b.top, b.left, b.bottom,
                    faceTop, faceBot,
                    Shader.TileMode.CLAMP));
            cv.drawPath(body, p);
            p.setShader(null);
            // 边饰：当节边饰小件上下交替列（轻
            // 摆 + 明灭、只蹲边框；形态按预览
            // 逐款边饰取：芽/珠/芒/荷瓣/叶/霜
            // 晶/日轮/梅）。
            int decoElem;
            switch (skin.id) {
                case "lichun":
                    decoElem = EL_SPROUT; break;
                case "yushui":
                    decoElem = EL_DROP; break;
                case "mangzhong":
                    decoElem = EL_WHEAT; break;
                case "xiaoshu":
                    decoElem = EL_LOTUS; break;
                case "liqiu":
                    decoElem = EL_LEAF; break;
                case "hanlu":
                    decoElem = EL_ICE; break;
                case "dongzhi":
                    decoElem = EL_SUN; break;
                case "xiaohan":
                default:
                    decoElem = EL_PLUM; break;
            }
            int decoN = "dongzhi".equals(skin.id)
                    ? 8 : 10;
            for (int k = 0; k < decoN; k++) {
                boolean topRow = k % 2 == 0;
                float dx = b.left + w * (0.10f
                        + k * (0.80f
                                / Math.max(1,
                                        decoN - 1)));
                float dy = topRow ? b.top + dp(4.4f)
                        : b.bottom - dp(4.4f);
                float tw = 0.5f + 0.5f
                        * (float) Math.sin(2
                                * Math.PI * (tMs
                                        - k * 260L)
                                        / 2600.0);
                int sv = cv.save();
                cv.translate(dx, dy);
                cv.rotate((float) Math.sin(tMs
                        / 1100.0 + k * 1.3f) * 9f);
                drawElement(cv, 0, 0, dp(4.6f),
                        decoElem,
                        withAlpha(skin.accent2 != 0
                                ? skin.accent2
                                : skin.accent,
                                Math.round(140f
                                        + 90f * tw)),
                        withAlpha(skin.accent,
                                Math.round(90f
                                        + 60f * tw)),
                        p);
                cv.restoreToCount(sv);
            }
            // 渐变光带边 + 绕行流光 2。
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1.8f));
            p.setShader(new LinearGradient(b.left,
                    b.top, b.right, b.top,
                    new int[]{skin.accent,
                            skin.accent2 != 0
                                    ? skin.accent2
                                    : skin.accent,
                            skin.accent},
                    new float[]{0f, 0.5f, 1f},
                    Shader.TileMode.CLAMP));
            cv.drawPath(body, p);
            p.setShader(null);
            android.graphics.PathMeasure pm =
                    new android.graphics.PathMeasure(
                            body, false);
            float len = pm.getLength();
            if (len > 0) {
                p.setStrokeCap(Paint.Cap.ROUND);
                float head = (tMs % 6000L) / 6000f
                        * len;
                float span = len * 0.09f;
                Path segH = new Path();
                float fromH = head - span;
                if (fromH < 0) {
                    fromH += len;
                }
                pm.getSegment(fromH, fromH + span,
                        segH, true);
                p.setStrokeWidth(dp(1.8f));
                p.setColor(withAlpha(
                        skin.accent2 != 0
                                ? skin.accent2
                                : skin.accent, 170));
                cv.drawPath(segH, p);
                Path segT = new Path();
                float fromT = head - span * 2.1f;
                if (fromT < 0) {
                    fromT += len;
                }
                pm.getSegment(fromT, fromT + span,
                        segT, true);
                p.setStrokeWidth(dp(1.5f));
                p.setColor(withAlpha(skin.accent,
                        70));
                cv.drawPath(segT, p);
                p.setStrokeCap(Paint.Cap.BUTT);
            }
            p.setStyle(Paint.Style.FILL);
        }

        private void drawEpicPill(Canvas cv, Rect b,
                long tMs) {
            // v1158 甲批: 七节升四级药丸走升档
            // 专属路（J 抽象本体 + 预览面色、I
            // 动态 11/帧、F 药丸点击回应），
            // supersede 下方 v1130 具象本体路
            // （守药丸通则：具象只作边框点缀）。
            if (isFx4Fest(skin)) {
                drawFest4Pill(cv, b, tMs);
                return;
            }
            switch (skin.id) {
                case "spring":
                    drawPillSpring(cv, b, tMs);
                    break;
                case "laba":
                    drawPillLaba(cv, b, tMs);
                    break;
                case "yuanxiao":
                    drawPillYuanxiao(cv, b, tMs);
                    break;
                case "qingming":
                    drawPillQingming(cv, b, tMs);
                    break;
                case "duanwu":
                    drawPillDuanwu(cv, b, tMs);
                    break;
                case "qixi":
                    drawPillQixi(cv, b, tMs);
                    break;
                case "zhongqiu":
                    drawPillZhongqiu(cv, b, tMs);
                    break;
                case "chongyang":
                    drawPillChongyang(cv, b, tMs);
                    break;
                // v1147: 五大现代节日升史诗皮药
                // 丸（抽象本体 + 自由边框、具象
                // 只作边框点缀，见 epicPillBody）。
                case "newyear":
                    drawPillNewyear(cv, b, tMs);
                    break;
                case "labour":
                    drawPillLabour(cv, b, tMs);
                    break;
                case "children":
                    drawPillChildren(cv, b, tMs);
                    break;
                case "national":
                    drawPillNational(cv, b, tMs);
                    break;
                case "christmas":
                    drawPillChristmas(cv, b, tMs);
                    break;
                default:
                    break;
            }
        }

        /** 春节药丸：横挂小灯笼——径向灯面（芯
         * 亮边深）+ 竖棱 + 顶金盖 + 内金环。 */
        private void drawPillSpring(Canvas cv,
                Rect b, long tMs) {
            float w = b.width();
            float h = b.height();
            float cx = b.left + w / 2f;
            float cy = b.top + h / 2f;
            p.setStyle(Paint.Style.FILL);
            RectF body = new RectF(b.left + dp(1),
                    b.top + dp(1), b.right - dp(1),
                    b.bottom - dp(1));
            p.setShader(new android.graphics.RadialGradient(cx,
                    b.top + h * 0.40f, w * 0.60f,
                    new int[]{0xFFFFD98A, 0xFFF0762A,
                            0xFFC23E14},
                    new float[]{0f, 0.58f, 1f},
                    Shader.TileMode.CLAMP));
            cv.drawRoundRect(body, h / 2f, h / 2f, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1));
            p.setColor(withAlpha(0xFF8C320A, 110));
            cv.drawOval(new RectF(cx - w * 0.30f,
                    b.top + dp(3), cx + w * 0.30f,
                    b.bottom - dp(3)), p);
            cv.drawOval(new RectF(cx - w * 0.14f,
                    b.top + dp(3), cx + w * 0.14f,
                    b.bottom - dp(3)), p);
            p.setStrokeWidth(dp(2));
            p.setColor(withAlpha(0xFFFFDC96, 128));
            RectF ring = new RectF(b.left + dp(2),
                    b.top + dp(2), b.right - dp(2),
                    b.bottom - dp(2));
            cv.drawRoundRect(ring, h / 2f, h / 2f, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF8A5A1E);
            cv.drawRoundRect(new RectF(cx - dp(17),
                    b.top - dp(1), cx + dp(17),
                    b.top + dp(8)), dp(3), dp(3), p);
        }

        /** 腊八药丸：冒热气的小粥碗——棕身 + 顶
         * 沿粥面金带 + 碗内热气两缕轻升。 */
        private void drawPillLaba(Canvas cv, Rect b,
                long tMs) {
            float w = b.width();
            float h = b.height();
            float cx = b.left + w / 2f;
            Path bowl = new Path();
            bowl.addRoundRect(new RectF(b.left
                            + dp(1), b.top + dp(1),
                            b.right - dp(1),
                            b.bottom - dp(1)),
                    new float[]{dp(14), dp(14),
                            dp(14), dp(14), h * 0.48f,
                            h * 0.48f, h * 0.48f,
                            h * 0.48f},
                    Path.Direction.CW);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(b.left,
                    b.top, b.left, b.bottom,
                    0xFF7A4A22, 0xFF4A2A12,
                    Shader.TileMode.CLAMP));
            cv.drawPath(bowl, p);
            p.setShader(null);
            int save = cv.save();
            cv.clipPath(bowl);
            p.setColor(0xFFE8C98F);
            cv.drawRect(b.left, b.top, b.right,
                    b.top + dp(9), p);
            // 热气两缕（碗面上半，轻升淡循环）。
            for (int i = 0; i < 2; i++) {
                float ph = ((tMs + i * 1700L)
                        % 3400L) / 3400f;
                float a = (float) Math.sin(
                        Math.PI * ph);
                if (a <= 0.03f) {
                    continue;
                }
                float sx = cx + (i == 0 ? -w * 0.13f
                        : w * 0.13f);
                float sy = b.top + h * 0.42f
                        - ph * h * 0.20f;
                drawFxGlow(cv, sx, sy, dp(11),
                        0xFFFFEED2,
                        Math.round(80 * a), p);
            }
            cv.restoreToCount(save);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2));
            p.setColor(withAlpha(0xFFFFDCA0, 89));
            RectF inner = new RectF(b.left + dp(2),
                    b.top + dp(2), b.right - dp(2),
                    b.bottom - dp(2));
            cv.drawRoundRect(inner, h / 2f, h / 2f,
                    p);
            p.setStyle(Paint.Style.FILL);
        }

        /** 元宵药丸：一盏圆灯笼——径向灯面 + 顶
         * 金盖 + 底垂灯穗（穗线自底缘垂出）。 */
        private void drawPillYuanxiao(Canvas cv,
                Rect b, long tMs) {
            float w = b.width();
            float h = b.height();
            float cx = b.left + w / 2f;
            p.setStyle(Paint.Style.FILL);
            p.setShader(new android.graphics.RadialGradient(cx,
                    b.top + h * 0.42f, w * 0.58f,
                    new int[]{0xFFFFE9B0, 0xFFF0762A,
                            0xFFC23E3E},
                    new float[]{0f, 0.55f, 1f},
                    Shader.TileMode.CLAMP));
            cv.drawRoundRect(new RectF(b.left
                            + dp(1), b.top + dp(1),
                            b.right - dp(1),
                            b.bottom - dp(1)),
                    h / 2f, h / 2f, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2));
            p.setColor(withAlpha(0xFFFFDC96, 140));
            cv.drawRoundRect(new RectF(b.left
                            + dp(2), b.top + dp(2),
                            b.right - dp(2),
                            b.bottom - dp(2)),
                    h / 2f, h / 2f, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF8A5A1E);
            cv.drawRoundRect(new RectF(cx - dp(15),
                    b.top - dp(1), cx + dp(15),
                    b.top + dp(8)), dp(3), dp(3), p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1.6f));
            p.setColor(0xFFFFD98A);
            float[] tassel = {-dp(5), 0, dp(5)};
            for (float tx : tassel) {
                cv.drawLine(cx + tx, b.bottom - dp(1),
                        cx + tx, b.bottom + dp(9), p);
            }
            p.setStyle(Paint.Style.FILL);
        }

        /** 清明药丸：一枚青团——柔绿径向团面 +
         * 顶上一片小叶 + 底部浅影。 */
        private void drawPillQingming(Canvas cv,
                Rect b, long tMs) {
            float w = b.width();
            float h = b.height();
            float cx = b.left + w / 2f;
            RectF body = new RectF(b.left + dp(1),
                    b.top + dp(1), b.right - dp(1),
                    b.bottom - dp(1));
            p.setStyle(Paint.Style.FILL);
            p.setShader(new android.graphics.RadialGradient(
                    b.left + w * 0.42f,
                    b.top + h * 0.34f, w * 0.55f,
                    new int[]{0xFFB9D9A8, 0xFF7FAE6E,
                            0xFF557F4A},
                    new float[]{0f, 0.58f, 1f},
                    Shader.TileMode.CLAMP));
            cv.drawRoundRect(body, h / 2f, h / 2f,
                    p);
            p.setShader(null);
            int save = cv.save();
            Path clip = new Path();
            clip.addRoundRect(body, h / 2f, h / 2f,
                    Path.Direction.CW);
            cv.clipPath(clip);
            p.setColor(withAlpha(0xFF3C5F37, 89));
            cv.drawRect(b.left, b.bottom - dp(7),
                    b.right, b.bottom, p);
            cv.restoreToCount(save);
            drawPetalShape(cv, cx, b.top + dp(3),
                    dp(13), dp(9), -14f, 0xFF8FBC7A,
                    255, p);
        }

        /** 端午药丸：一枚三角粽——箬叶绿三角
         * （圆角）+ 叶脉一线。 */
        private void drawPillDuanwu(Canvas cv,
                Rect b, long tMs) {
            float w = b.width();
            float h = b.height();
            float cx = b.left + w / 2f;
            Path tri = new Path();
            tri.moveTo(cx, b.top + dp(3));
            tri.quadTo(cx + dp(3), b.top + dp(3),
                    cx + w * 0.30f, b.bottom - dp(8));
            tri.quadTo(cx + w * 0.36f, b.bottom
                    - dp(2), cx + w * 0.28f,
                    b.bottom - dp(2));
            tri.lineTo(cx - w * 0.28f,
                    b.bottom - dp(2));
            tri.quadTo(cx - w * 0.36f,
                    b.bottom - dp(2),
                    cx - w * 0.30f, b.bottom - dp(8));
            tri.quadTo(cx - dp(3), b.top + dp(3),
                    cx, b.top + dp(3));
            tri.close();
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(b.left,
                    b.top, b.right, b.bottom,
                    new int[]{0xFF6FA860, 0xFF3E6E3A,
                            0xFF2C5228},
                    new float[]{0f, 0.6f, 1f},
                    Shader.TileMode.CLAMP));
            cv.drawPath(tri, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1.2f));
            p.setColor(withAlpha(0xFF14331B, 89));
            cv.drawLine(cx, b.top + dp(8), cx,
                    b.bottom - dp(5), p);
            p.setStyle(Paint.Style.FILL);
        }

        /** 七夕药丸：双星链——深靛链带 + 两端四
         * 角星芒 + 淡紫内环。 */
        private void drawPillQixi(Canvas cv, Rect b,
                long tMs) {
            float w = b.width();
            float h = b.height();
            float cy = b.top + h / 2f;
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(b.left,
                    0, b.right, 0,
                    new int[]{0xFF1B1B44, 0xFF2E2A6E,
                            0xFF1B1B44},
                    new float[]{0f, 0.55f, 1f},
                    Shader.TileMode.CLAMP));
            cv.drawRoundRect(new RectF(b.left
                            + dp(1), b.top + dp(1),
                            b.right - dp(1),
                            b.bottom - dp(1)),
                    h / 2f, h / 2f, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1.5f));
            p.setColor(withAlpha(0xFFBDB4F2, 153));
            cv.drawRoundRect(new RectF(b.left
                            + dp(2), b.top + dp(2),
                            b.right - dp(2),
                            b.bottom - dp(2)),
                    h / 2f, h / 2f, p);
            p.setStyle(Paint.Style.FILL);
            drawFxGlow(cv, b.left + dp(21), cy,
                    dp(15), 0xFFFFF0C8, 66, p);
            drawStar4(cv, b.left + dp(21), cy,
                    dp(8.5f), 0xFFFFF6DE, 255, p);
            drawFxGlow(cv, b.right - dp(21), cy,
                    dp(15), 0xFFFFF0C8, 66, p);
            drawStar4(cv, b.right - dp(21), cy,
                    dp(8.5f), 0xFFFFF6DE, 255, p);
        }

        /** 中秋药丸：一轮满月盘——月面径向渐变
         * + 淡环形山 + 月晕。 */
        private void drawPillZhongqiu(Canvas cv,
                Rect b, long tMs) {
            float w = b.width();
            float h = b.height();
            float cx = b.left + w / 2f;
            float cy = b.top + h / 2f;
            drawFxGlow(cv, cx, cy, h * 0.72f,
                    0xFFF7E7BE, 56, p);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new android.graphics.RadialGradient(
                    b.left + w * 0.38f,
                    b.top + h * 0.36f, w * 0.52f,
                    new int[]{0xFFFFF9E4, 0xFFF7E7BE,
                            0xFFE4CD96},
                    new float[]{0f, 0.6f, 1f},
                    Shader.TileMode.CLAMP));
            cv.drawRoundRect(new RectF(b.left
                            + dp(1), b.top + dp(1),
                            b.right - dp(1),
                            b.bottom - dp(1)),
                    h / 2f, h / 2f, p);
            p.setShader(null);
            p.setColor(withAlpha(0xFFC4A86E, 70));
            cv.drawCircle(b.left + w * 0.36f,
                    b.top + h * 0.60f, dp(4.5f), p);
            cv.drawCircle(b.left + w * 0.60f,
                    b.top + h * 0.32f, dp(3.2f), p);
        }

        /** 重阳药丸：一朵盛放菊花——金瓣环绕 +
         * 花心盘（字压花心）。 */
        private void drawPillChongyang(Canvas cv,
                Rect b, long tMs) {
            float w = b.width();
            float h = b.height();
            float cx = b.left + w / 2f;
            float cy = b.top + h / 2f;
            p.setStyle(Paint.Style.FILL);
            p.setShader(new android.graphics.RadialGradient(cx, cy,
                    w * 0.52f,
                    new int[]{0xFFF5B942, 0xFFD98A2B},
                    new float[]{0f, 1f},
                    Shader.TileMode.CLAMP));
            cv.drawRoundRect(new RectF(b.left
                            + dp(1), b.top + dp(1),
                            b.right - dp(1),
                            b.bottom - dp(1)),
                    h / 2f, h / 2f, p);
            p.setShader(null);
            float rot = 3f * (float) Math.sin(
                    tMs / 2000.0);
            for (int k = 0; k < 12; k++) {
                double ang = Math.toRadians(rot
                        + k * 30f);
                float px = cx + (float) Math.cos(ang)
                        * h * 0.31f;
                float py = cy + (float) Math.sin(ang)
                        * h * 0.31f;
                drawPetalShape(cv, px, py,
                        h * 0.44f, h * 0.20f,
                        (float) Math.toDegrees(ang)
                                + 90f,
                        (k % 2 == 0) ? 0xFFF5B942
                                : 0xFFD98A2B,
                        235, p);
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFF7D98A);
            cv.drawCircle(cx, cy, h * 0.30f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2));
            p.setColor(withAlpha(0xFF8A4A16, 115));
            cv.drawCircle(cx, cy, h * 0.30f, p);
            p.setStyle(Paint.Style.FILL);
        }

        /** v1147: 史诗皮药丸抽象本体轮廓（五大现
         * 代节日共用）：胶囊大形 + 顶缘一道缓波
         * （抽象不规则），整体收在药丸盒内（不
         * 溢出、不改窗口几何/触摸），seed 错开
         * 各款波相。具象元素只许落在边框带上
         * （各 drawPill* 的边框点缀），本体零
         * 具象——预览合同药丸通则。 */
        private Path epicPillBody(Rect b, float seed) {
            float w = b.width();
            float h = b.height();
            float r = h / 2f - dp(1);
            float x0 = b.left + dp(1);
            float x1 = b.right - dp(1);
            float top = b.top + dp(1);
            float bot = b.bottom - dp(1);
            Path path = new Path();
            path.moveTo(x0 + r, top + dp(0.6f));
            int segN = 14;
            for (int i = 1; i <= segN; i++) {
                float fx = i / (float) segN;
                float x = x0 + (x1 - x0) * fx;
                float wave = dp(1.1f)
                        * (float) Math.sin(fx * 6.4f
                                + seed);
                float amp = (fx < 0.14f || fx > 0.86f)
                        ? 0.35f : 1f;
                path.lineTo(x, top + dp(0.6f)
                        + wave * amp);
            }
            path.quadTo(x1 + dp(0.4f),
                    b.top + h * 0.5f, x1 - r * 0.55f,
                    bot - dp(0.4f));
            path.lineTo(x0 + r * 0.9f, bot - dp(0.4f));
            path.quadTo(x0 - dp(0.4f),
                    b.top + h * 0.5f, x0 + r,
                    top + dp(0.6f));
            path.close();
            return path;
        }

        /** v1147 元旦药丸：抽象本体深蓝夜面（最
         * 亮带 #24365F 与 pillInk #F5F8FF 配对
         * ≈11.2）+ 金蓝渐变光带边 + 四角星芒
         * 在盒内边沿舒展、烟花星点缀边沿。 */
        private void drawPillNewyear(Canvas cv,
                Rect b, long tMs) {
            float w = b.width();
            float h = b.height();
            Path body = epicPillBody(b, 0.7f);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(b.left,
                    b.top, b.left, b.bottom,
                    new int[]{0xFF2C4470, 0xFF24365F,
                            0xFF16233F},
                    new float[]{0f, 0.45f, 1f},
                    Shader.TileMode.CLAMP));
            cv.drawPath(body, p);
            p.setShader(null);
            int save = cv.save();
            cv.clipPath(body);
            p.setColor(withAlpha(0xFFFFFFFF, 120));
            for (int i = 0; i < 6; i++) {
                float fx = ((i * 0.75488f + 0.05f)
                        % 1f);
                cv.drawCircle(b.left + fx * w,
                        b.top + dp(4) + (i % 3)
                                * dp(1.6f), dp(0.8f),
                        p);
            }
            cv.restoreToCount(save);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1.8f));
            p.setShader(new LinearGradient(b.left,
                    b.top, b.right, b.top,
                    new int[]{0xFFF5C15C, 0xFF7AB2D4,
                            0xFFF5C15C},
                    new float[]{0f, 0.5f, 1f},
                    Shader.TileMode.CLAMP));
            cv.drawPath(body, p);
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            float twk = 0.75f + 0.25f
                    * (float) Math.sin(tMs / 1600.0);
            drawStar4(cv, b.left + dp(11),
                    b.top + h / 2f, dp(5.2f),
                    0xFFFFD98A, Math.round(235 * twk),
                    p);
            drawStar4(cv, b.right - dp(11),
                    b.top + h / 2f, dp(5.2f),
                    0xFFFFD98A, Math.round(235
                            * (1.05f - twk * 0.3f)), p);
            drawStar4(cv, b.left + w * 0.30f,
                    b.top + dp(4.6f), dp(3.2f),
                    0xFFF5F8FF, 200, p);
            drawStar4(cv, b.left + w * 0.72f,
                    b.top + dp(4.6f), dp(2.6f),
                    0xFFF5F8FF, 170, p);
            p.setStyle(Paint.Style.FILL);
        }

        /** v1147 劳动药丸：抽象本体压深渐变
         * #6E4513→#38200A（无条纹；最亮处与
         * pillInk #FFF6E3 配对 ≈7.7）+ 金色
         * 光带边 + 麦穗穗须边（细麦芒自边框两
         * 端在盒内舒展、一穗小麦穗栖上边框）。 */
        private void drawPillLabour(Canvas cv,
                Rect b, long tMs) {
            float w = b.width();
            float h = b.height();
            Path body = epicPillBody(b, 2.1f);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(b.left,
                    b.top, b.left, b.bottom,
                    0xFF6E4513, 0xFF38200A,
                    Shader.TileMode.CLAMP));
            cv.drawPath(body, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1.8f));
            p.setColor(withAlpha(0xFFF0CE7E, 225));
            cv.drawPath(body, p);
            p.setStrokeWidth(dp(0.8f));
            p.setColor(withAlpha(0xFFF0CE7E, 110));
            RectF inner = new RectF(b.left + dp(3.4f),
                    b.top + dp(3.4f), b.right - dp(3.4f),
                    b.bottom - dp(3.4f));
            cv.drawRoundRect(inner, h / 2f, h / 2f,
                    p);
            // 穗须：两端各三根细麦芒沿边框舒展。
            p.setStrokeWidth(dp(0.9f));
            p.setColor(withAlpha(0xFFF5DC7E, 200));
            for (int side = 0; side < 2; side++) {
                float ex = side == 0 ? b.left + dp(6)
                        : b.right - dp(6);
                float dir = side == 0 ? 1f : -1f;
                for (int k = 0; k < 3; k++) {
                    float yy = b.top + h * (0.30f
                            + k * 0.20f);
                    cv.drawLine(ex, yy, ex + dir
                            * dp(9 - k * 1.6f),
                            yy - dp(3.4f - k * 0.7f),
                            p);
                }
            }
            p.setStyle(Paint.Style.FILL);
            // 一穗小麦穗栖上边框（穗体收在盒内）。
            drawWheatFine(cv, b.left + w * 0.26f,
                    b.top + dp(10), dp(8.5f), p,
                    0xFFF0CE7E, 1.15f);
        }

        /** v1147 儿童药丸：抽象不规则本体、晴空
         * 白面（最深带 #DCEEF8 与 pillInk
         * #1C3D5A 配对 ≈9.5）+ 糖果色光带边
         * + 小气球只作边框点缀（本体零具象）。 */
        private void drawPillChildren(Canvas cv,
                Rect b, long tMs) {
            float w = b.width();
            float h = b.height();
            Path body = epicPillBody(b, 4.0f);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(b.left,
                    b.top, b.left, b.bottom,
                    new int[]{0xFFFFFFFF, 0xFFEFF8FE,
                            0xFFDCEEF8},
                    new float[]{0f, 0.55f, 1f},
                    Shader.TileMode.CLAMP));
            cv.drawPath(body, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1.8f));
            p.setShader(new LinearGradient(b.left,
                    b.top, b.right, b.top,
                    new int[]{0xFFF28BB4, 0xFFF2C14E,
                            0xFF7AB2D4},
                    new float[]{0f, 0.5f, 1f},
                    Shader.TileMode.CLAMP));
            cv.drawPath(body, p);
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            drawPillBalloonDot(cv, b.left + dp(10),
                    b.top + dp(5), dp(4.6f),
                    0xFFF28BB4);
            drawPillBalloonDot(cv, b.right - dp(10),
                    b.top + dp(5), dp(4.6f),
                    0xFFF2C14E);
            p.setColor(withAlpha(0xFF7AB2D4, 150));
            cv.drawCircle(b.left + w * 0.34f,
                    b.top + dp(4), dp(1.7f), p);
            cv.drawCircle(b.left + w * 0.68f,
                    b.top + dp(4), dp(1.4f), p);
        }

        /** 药丸边框点缀小气球（圆体 + 高光 +
         * 结，无绳、只栖边框）。 */
        private void drawPillBalloonDot(Canvas cv,
                float cx, float cy, float r,
                int color) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(color);
            cv.drawOval(new RectF(cx - r * 0.82f,
                    cy - r, cx + r * 0.82f, cy + r),
                    p);
            p.setColor(withAlpha(0xFFFFFFFF, 170));
            cv.drawCircle(cx - r * 0.3f,
                    cy - r * 0.38f, r * 0.26f, p);
            p.setColor(mix(color, 0xFF3A2A33, 0.3f));
            Path knot = new Path();
            knot.moveTo(cx - r * 0.16f,
                    cy + r * 0.96f);
            knot.lineTo(cx + r * 0.16f,
                    cy + r * 0.96f);
            knot.lineTo(cx, cy + r * 1.22f);
            knot.close();
            cv.drawPath(knot, p);
        }

        /** v1147 国庆药丸：抽象本体压深红绸面
         * （最亮处 #A3161B 与金字 pillInk 配
         * 对 ≈5.8）+ 红金渐变光带边 + 红绸飘
         * 带尾（自边框两端在盒内舒展成自由曲
         * 线尾）+ 金色内细线 + 小灯点栖边框。 */
        private void drawPillNational(Canvas cv,
                Rect b, long tMs) {
            float w = b.width();
            float h = b.height();
            float cy = b.top + h / 2f;
            Path body = epicPillBody(b, 1.3f);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(b.left,
                    b.top, b.left, b.bottom,
                    new int[]{0xFFA3161B, 0xFF7E1015,
                            0xFF5C0B0F},
                    new float[]{0f, 0.5f, 1f},
                    Shader.TileMode.CLAMP));
            cv.drawPath(body, p);
            p.setShader(null);
            int save = cv.save();
            cv.clipPath(body);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            for (int side = 0; side < 2; side++) {
                float x0 = side == 0 ? b.left + dp(3)
                        : b.right - dp(3);
                float dir = side == 0 ? 1f : -1f;
                Path tail = new Path();
                tail.moveTo(x0, cy + dp(5.5f));
                tail.cubicTo(x0 + dir * dp(10),
                        cy - dp(4.5f),
                        x0 + dir * dp(17),
                        cy + dp(6.5f),
                        x0 + dir * dp(26),
                        cy - dp(1.5f));
                p.setStrokeWidth(dp(3.2f));
                p.setColor(withAlpha(0xFFD94F3D,
                        190));
                cv.drawPath(tail, p);
                p.setStrokeWidth(dp(1.0f));
                p.setColor(withAlpha(0xFFFFC46B,
                        200));
                cv.drawPath(tail, p);
            }
            p.setStrokeCap(Paint.Cap.BUTT);
            cv.restoreToCount(save);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1.8f));
            p.setShader(new LinearGradient(b.left,
                    b.top, b.right, b.top,
                    new int[]{0xFFD92B26, 0xFFF5C15C,
                            0xFFD92B26},
                    new float[]{0f, 0.5f, 1f},
                    Shader.TileMode.CLAMP));
            cv.drawPath(body, p);
            p.setShader(null);
            p.setStrokeWidth(dp(0.8f));
            p.setColor(withAlpha(0xFFFFC46B, 130));
            RectF inner = new RectF(b.left + dp(3.6f),
                    b.top + dp(3.6f), b.right - dp(3.6f),
                    b.bottom - dp(3.6f));
            cv.drawRoundRect(inner, h / 2f, h / 2f,
                    p);
            p.setStyle(Paint.Style.FILL);
            for (float fx : new float[]{0.36f,
                    0.64f}) {
                float lx = b.left + w * fx;
                float ly = b.top + dp(3.6f);
                p.setColor(0xFFD92B26);
                cv.drawCircle(lx, ly, dp(2.5f), p);
                p.setColor(0xFFFFD98A);
                cv.drawCircle(lx, ly, dp(1.1f), p);
            }
        }

        /** v1147 圣诞药丸：抽象本体深松绿面
         * #1E4D34→#123526（最亮处与 pillInk
         * #F2F7EE 配对 ≈8.9）+ 绿金渐变光带
         * 边 + 雪枝边（白雪沿沿上边框在盒内起
         * 伏、针叶点缀其下）+ 彩球小点栖边框
         * 两端。 */
        private void drawPillChristmas(Canvas cv,
                Rect b, long tMs) {
            float w = b.width();
            float h = b.height();
            Path body = epicPillBody(b, 5.3f);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(b.left,
                    b.top, b.left, b.bottom,
                    0xFF1E4D34, 0xFF123526,
                    Shader.TileMode.CLAMP));
            cv.drawPath(body, p);
            p.setShader(null);
            int save = cv.save();
            cv.clipPath(body);
            Path snow = new Path();
            snow.moveTo(b.left, b.top);
            snow.lineTo(b.right, b.top);
            snow.lineTo(b.right, b.top + dp(4.6f));
            for (int k = 10; k >= 0; k--) {
                float fx = k / 10f;
                snow.lineTo(b.left + fx * w,
                        b.top + dp(4.6f)
                                + (float) Math.sin(
                                        fx * 11f)
                                        * dp(1.3f));
            }
            snow.close();
            p.setStyle(Paint.Style.FILL);
            p.setColor(withAlpha(0xFFF7F1E3, 225));
            cv.drawPath(snow, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(0.9f));
            p.setColor(withAlpha(0xFF2F6B4F, 200));
            for (float fx : new float[]{0.22f, 0.5f,
                    0.78f}) {
                float nx = b.left + w * fx;
                for (int k = -1; k <= 1; k++) {
                    cv.drawLine(nx + k * dp(2.2f),
                            b.top + dp(5.2f),
                            nx + k * dp(3.4f),
                            b.top + dp(8.6f), p);
                }
            }
            cv.restoreToCount(save);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1.8f));
            p.setShader(new LinearGradient(b.left,
                    b.top, b.right, b.top,
                    new int[]{0xFF2F6B4F, 0xFFF2C979,
                            0xFF2F6B4F},
                    new float[]{0f, 0.5f, 1f},
                    Shader.TileMode.CLAMP));
            cv.drawPath(body, p);
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            drawPillBauble(cv, b.left + dp(10),
                    b.bottom - dp(8), dp(3.1f),
                    0xFFF28B6B);
            drawPillBauble(cv, b.right - dp(10),
                    b.bottom - dp(8), dp(3.1f),
                    0xFFFFD98A);
        }

        /** 药丸边框点缀小彩球（球体 + 高光 +
         * 金盖，只栖边框）。 */
        private void drawPillBauble(Canvas cv,
                float cx, float cy, float r,
                int color) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(color);
            cv.drawCircle(cx, cy, r, p);
            p.setColor(withAlpha(0xFFFFFFFF, 190));
            cv.drawCircle(cx - r * 0.32f,
                    cy - r * 0.32f, r * 0.3f, p);
            p.setColor(0xFFC8A24A);
            cv.drawRect(cx - r * 0.34f,
                    cy - r * 1.28f, cx + r * 0.34f,
                    cy - r * 0.92f, p);
        }

        private void startAnimIfNeeded() {
            if (animating || getCallback() == null) {
                return;
            }
            animating = true;
            if (handler == null) {
                handler = new Handler(
                        Looper.getMainLooper());
            }
            handler.postDelayed(tick, 110);
        }

        @Override
        public void setAlpha(int a) {
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    // ================= 外皮包装（识别两面，v1067） =================

    /** 外皮包装：给既有表面（识别忙碌药丸）套
     * 一层当节外皮——base 原样画在下
     * 层（内容与本底不动），皮只占边框带（雪冠 +
     * 冰挂 + 角枝，drawSnowRim），不进内部。浮卡
     * 顶部有胶带时 capFull=false、雪冠避中段。
     * v1068 边框二选一：rim 之下先压一圈皮的整圈
     * 规格描边，把 base 本底的原描边整圈盖掉
     * （原边框不露）。 */
    public static class OuterSkinBg extends Drawable {
        private final Drawable base;
        private final Skin skin;
        private final float density;
        private final float radiusPx;
        private final boolean white;
        private final boolean capFull;
        private final Paint p = new Paint(
                Paint.ANTI_ALIAS_FLAG);

        public OuterSkinBg(Drawable base, Skin skin,
                float density, float radiusDp,
                boolean white, boolean capFull) {
            this.base = base;
            this.skin = skin;
            this.density = density;
            this.radiusPx = radiusDp * density;
            // v1073 单一规格（覆盖机制①）：white 入
            // 参忽略（见 PanelBg 注）。
            this.white = false;
            this.capFull = capFull;
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            super.onBoundsChange(bounds);
            base.setBounds(bounds);
        }

        @Override
        public void draw(Canvas cv) {
            base.draw(cv);
            Rect b = getBounds();
            if (b.width() <= 0 || skin.sceneTop == 0) {
                return;
            }
            float r = Math.min(radiusPx,
                    b.height() / 2f);
            int save = cv.save();
            Path clip = new Path();
            clip.addRoundRect(new RectF(b), r, r,
                    Path.Direction.CW);
            cv.clipPath(clip);
            // v1068 边框二选一（wei 点「这个时候就
            // 不要显示原来边框了」）：base 本底的原
            // 描边先被皮的整圈规格描边压掉（内缩
            // 半线宽、限定色，同信息卡口径），再压
            // 边框雪皮——原边框整圈不露。
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(density);
            p.setColor(withAlpha(skin.border, 215));
            RectF insetF = new RectF(b);
            insetF.inset(0.5f * density,
                    0.5f * density);
            float rIn = Math.max(0f,
                    r - 0.5f * density);
            cv.drawRoundRect(insetF, rIn, rIn, p);
            p.setStyle(Paint.Style.FILL);
            if (isDaxue(skin)) {
                drawSnowRim(cv, b, skin, white, density,
                        p, capFull, false, r);
            } else if (skin.rimIrregular) {
                // v1073 全量：不规则节走通用皮边（顶
                // 冠波形带 + 角元素）；规整节的皮边就
                // 是上方那圈规格描边本身，不再叠画。
                drawSkinRim(cv, b, skin, r, density, p,
                        false);
            }
            cv.restoreToCount(save);
        }

        @Override
        public void setAlpha(int a) {
            base.setAlpha(a);
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
            base.setColorFilter(cf);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    // ================= 卡片背景（印章/节气签） =================

    /** 卡片背景包装：右上角挂节气印章（节日）/节
     * 气签（节气）/元素（音乐卡）。只画背景层，
     * 内容几何零改动。v1071 复原（wei 连点「信
     * 息卡普通通知这些全部复原」）：信息卡退出
     * 本包装——BubbleWindow 已摘除 MODE_INFO 的
     * 唯一调用点，信息卡皮肤期恒挂原 bg 本体逐
     * 值复原；本类信息模式分支里的 v1070 75% 底
     * 衬、rim 雪皮、规格描边一并摘除（分支仅余
     * base+节气签的历史画法、无调用方）。音乐
     * 卡随后亦经 wei 点第 4 条全部复原——MODE_
     * MUSIC 的唯一调用点（BubbleWindow 音乐
     * 卡）一并摘除，本类现仅便签（MODE_NOTE）
     * 在用；便签 base 是纸面本体（保持 v1067
     * 纸面设计），照旧画。 */
    public static class CardBg extends Drawable {
        public static final int MODE_INFO = 0;
        public static final int MODE_MUSIC = 1;
        public static final int MODE_NOTE = 2;
        private final Drawable base;
        private final Skin skin;
        private final int mode;
        private final float density;
        /** 白模式（场景提亮变体/描边取值用）。 */
        private final boolean white;
        private final Paint p = new Paint(
                Paint.ANTI_ALIAS_FLAG);
        private final Path borderPath = new Path();
        // v1067: 整幅景动态节律（信息卡落雪）——
        // callback 守门，不在场即停。
        private Handler handler;
        private boolean animating;
        private final Runnable tick = new Runnable() {
            @Override
            public void run() {
                if (getCallback() == null) {
                    animating = false;
                    return;
                }
                invalidateSelf();
                if (handler != null) {
                    handler.postDelayed(this, 90);
                }
            }
        };

        public CardBg(Drawable base, Skin skin, int mode,
                float density) {
            this(base, skin, mode, density, false);
        }

        public CardBg(Drawable base, Skin skin, int mode,
                float density, boolean white) {
            this.base = base;
            this.skin = skin;
            this.mode = mode;
            this.density = density;
            this.white = white;
        }

        private void startAnimIfNeeded() {
            if (animating || getCallback() == null) {
                return;
            }
            animating = true;
            if (handler == null) {
                handler = new Handler(
                        Looper.getMainLooper());
            }
            handler.postDelayed(tick, 90);
        }

        private float dp(float v) {
            return v * density;
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            super.onBoundsChange(bounds);
            base.setBounds(bounds);
        }

        @Override
        public void draw(Canvas cv) {
            // v1071 复原：全模式统一先画 base（信息
            // 模式 v1068 起的「不画 base」随调用点
            // 摘除一并作废，见类注）。
            base.draw(cv);
            Rect b = getBounds();
            if (b.width() <= 0) {
                return;
            }
            if (mode == MODE_NOTE) {
                // v1065 便签重设计（代 v1064 罩染）：
                // 纸色由纸面 Drawable 本体按规格染
                // （manualNoteBg 传色），这里只落
                // 压纹与描边——右下角元素压纹（淡、
                // 不压字）+ 沿纸轮廓的规格描边（折
                // 角缺口处断线绕行，不描假边）。
                drawElement(cv, b.right - dp(27),
                        b.bottom - dp(25), dp(54),
                        skin.element,
                        withAlpha(skin.noteEdge, 30),
                        withAlpha(skin.noteEdge, 17), p);
                drawNoteBorder(cv, b, dp(0.7f),
                        withAlpha(skin.noteEdge, 205));
                if (isSpring(skin)) {
                    // v1125 春节便签「洒金红笺」的浅
                    // 纸落法：纸面本体与字色声明（深
                    // 墨）维持 v1122 定版不破（深纸
                    // + 深墨不可读，字色硬线优先），
                    // 洒金落在纸面装饰——金粉点定籽
                    // 散布（淡、不压字）+ 金线内框一
                    // 重 + 右下压纹换福牌小印（下方
                    // 节日印章路已有，此处只加纸面
                    // 两件）。
                    p.setStyle(Paint.Style.FILL);
                    float pw = b.width();
                    float ph = b.height();
                    for (int i = 0; i < 26; i++) {
                        float fx = (i * 0.75488f) % 1f;
                        float fy = (i * 0.61803f) % 1f;
                        float fr = (0.7f + (i % 3)
                                * 0.35f) * density;
                        p.setColor(withAlpha(
                                0xFFE8B34B,
                                70 + (i % 4) * 22));
                        cv.drawCircle(b.left + fx * pw,
                                b.top + fy * ph, fr, p);
                    }
                    drawNoteBorder(cv, b, dp(3.2f),
                            withAlpha(0xFFC9962E, 120));
                }
                if ("daxue".equals(skin.id)) {
                    // 大雪精做：雾蓝双线边（内线收
                    // 3dp、更淡）。
                    drawNoteBorder(cv, b, dp(3.4f),
                            withAlpha(skin.noteEdge,
                                    110));
                }
                if ("shuimo".equals(skin.id)) {
                    // v1159 水墨远山便签：左下角一
                    // 枚朱砂「山」印（全皮唯一的暖
                    // 色、只落便签角）。
                    int saveS = cv.save();
                    float sBox = dp(14);
                    float sx = b.left + dp(10);
                    float sy = b.bottom - dp(10) - sBox;
                    cv.rotate(-6, sx + sBox / 2f,
                            sy + sBox / 2f);
                    drawSeal(cv, new RectF(sx, sy,
                            sx + sBox, sy + sBox),
                            "山", 0xFFC8452C, p);
                    cv.restoreToCount(saveS);
                }
                if ("caihong".equals(skin.id)) {
                    // v1159 彩虹山峦便签：顶边一道
                    // 虹彩条（六色横贯、静态）。
                    p.setStyle(Paint.Style.FILL);
                    p.setShader(new LinearGradient(
                            b.left, 0, b.right, 0,
                            new int[]{0xFFE86A5E,
                                    0xFFF2A65A,
                                    0xFFFFD166,
                                    0xFF7FCB7F,
                                    0xFF5EA8E8,
                                    0xFF9B7FE0},
                            null,
                            Shader.TileMode.CLAMP));
                    cv.drawRoundRect(new RectF(
                            b.left + dp(7), b.top
                                    + dp(3.4f),
                            b.right - dp(7), b.top
                                    + dp(5.6f)),
                            dp(1.1f), dp(1.1f), p);
                    p.setShader(null);
                }
            }
            // v1071 复原：信息模式原有的 v1070 75%
            // 底衬、rim 雪皮、整圈规格描边整段摘除
            // （见类注）——本分支不再画任何东西，
            // 信息卡面只剩 base 本体（且已无调用
            // 方，BubbleWindow 信息卡恒挂原 bg）。
            float size = dp(mode == MODE_MUSIC ? 16 : 19);
            float right = b.right - dp(10);
            float top = b.top + dp(9);
            if (mode == MODE_MUSIC) {
                // 音乐卡：音符符号换节日造型（限定色
                // 描绘 + 节日副色点缀），位置与原卡
                // 右上角装饰位一致，不动内容。
                drawElement(cv, right - size / 2f,
                        top + size / 2f, size, EL_NOTE,
                        skin.accent, skin.accent2, p);
                return;
            }
            if (skin.festival) {
                if (skin.seal != null) {
                    int save = cv.save();
                    cv.rotate(-6, right - size / 2f,
                            top + size / 2f);
                    drawSeal(cv, new RectF(right - size,
                            top, right, top + size),
                            skin.seal, skin.accent, p);
                    cv.restoreToCount(save);
                }
            } else if (mode == MODE_INFO) {
                // 节气签：当季色底 + 白字节气名。
                float w = dp(36);
                float h = dp(17);
                p.setStyle(Paint.Style.FILL);
                p.setColor(skin.accent);
                RectF chip = new RectF(right - w, top,
                        right, top + h);
                cv.drawRoundRect(chip, h / 2f, h / 2f, p);
                p.setColor(Color.WHITE);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTypeface(android.graphics.Typeface
                        .DEFAULT_BOLD);
                p.setTextSize(dp(10.5f));
                Paint.FontMetrics fm = p.getFontMetrics();
                cv.drawText(skin.name, chip.centerX(),
                        chip.centerY()
                                - (fm.ascent + fm.descent)
                                        / 2f,
                        p);
                p.setTextAlign(Paint.Align.LEFT);
                p.setTypeface(android.graphics.Typeface
                        .DEFAULT);
            } else {
                drawElement(cv, right - size / 2f,
                        top + size / 2f, size,
                        skin.element, skin.accent,
                        skin.accent2, p);
            }
        }

        /** 便签描边：沿纸面轮廓走（圆角 5dp、左下
         * 折腿 27dp 与 NotePaperDrawable 的纸形常
         * 量同值）——上/右/下边连画到折线下端，左
         * 边单独一段到折线上端，折角缺口不描假边。
         * insetExtra 为双线边的内线内收量。 */
        private void drawNoteBorder(Canvas cv, Rect b,
                float insetExtra, int color) {
            float l = b.left + insetExtra;
            float t = b.top + insetExtra;
            float r = b.right - insetExtra;
            float bt = b.bottom - insetExtra;
            float rad = dp(5);
            float leg = dp(27);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1));
            p.setColor(color);
            borderPath.reset();
            borderPath.moveTo(l + rad, t);
            borderPath.lineTo(r - rad, t);
            borderPath.arcTo(new RectF(r - 2 * rad, t,
                    r, t + 2 * rad), -90, 90);
            borderPath.lineTo(r, bt - rad);
            borderPath.arcTo(new RectF(r - 2 * rad,
                    bt - 2 * rad, r, bt), 0, 90);
            borderPath.lineTo(l + leg, bt);
            cv.drawPath(borderPath, p);
            borderPath.reset();
            borderPath.moveTo(l, bt - leg);
            borderPath.lineTo(l, t + rad);
            borderPath.arcTo(new RectF(l, t,
                    l + 2 * rad, t + 2 * rad), 180, 90);
            cv.drawPath(borderPath, p);
            p.setStyle(Paint.Style.FILL);
        }

        @Override
        public void setAlpha(int a) {
            base.setAlpha(a);
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
            base.setColorFilter(cf);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    // ================= 小签（呼吸灯签体） =================

    /** 小签签面元素（v1067 翻案，wei 点「小签加元素
     * 就可以了」「不改变形状了」）：小签节日期间
     * 【不变形】——v1064/v1065 的变形签（SignBg：
     * 灯笼/满月/金铃/圆灯造型）整套已撤。本类只做
     * 一件事：把调用方的原签体底（lightTabBg，填
     * 充色由呼吸动画与限定色接管照旧调制）原样画
     * 在下层，再在【签面上】居中压一枚当节小元素
     * （节气=元素 glyph、节日=印字，白半透随签一
     * 起呼吸）。签体轮廓/尺寸/圆角与原皮逐值一
     * 致；限定色与小签光晕强制开走既有接管口，与
     * 本类无关。Skin.signShape 规格字段自此不再
     * 驱动任何造型（数据保留，待 2.5.9 定夺）。 */
    public static class SignElemBg extends Drawable {
        private final Drawable base;
        private final Skin skin;
        private final float density;
        private final Paint p = new Paint(
                Paint.ANTI_ALIAS_FLAG);

        public SignElemBg(Drawable base, Skin skin,
                float density) {
            this.base = base;
            this.skin = skin;
            this.density = density;
        }

        private float dp(float v) {
            return v * density;
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            super.onBoundsChange(bounds);
            base.setBounds(bounds);
        }

        @Override
        public void draw(Canvas cv) {
            base.draw(cv);
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) {
                return;
            }
            float cx = b.centerX();
            float cy = b.centerY();
            if (isSpring(skin)) {
                // v1125: 春节小签签面走预览定版的
                // 灯笼字形（奶金灯身 + 金盖，压在
                // 签体呼吸底色上如一盏亮灯）；签体
                // 形状/尺寸逐值不动（宪法⑥签不变
                // 形、只加签面元素）。
                // v1148 G: 小签套皮升档——小灯笼
                // 光晕正弦呼吸（2.1s）+ 签缘金线
                // 微光流动 + 灯下竖排福纹 + 点击
                // 时灯笼应声亮（TAP_DOT 相位加成）。
                // 签面底色仍归宿主呼吸底（本 Draw-
                // able 只叠签面元素、不夺底）。
                long now = System
                        .currentTimeMillis();
                float pulse = 0.5f + 0.5f
                        * (float) Math.sin(now
                                * 2 * Math.PI / 2100.0);
                float tapAge = springTapAge(now,
                        TAP_DOT);
                float tapEnv = tapAge >= 0f
                        ? (float) Math.sin(Math.PI
                                * Math.min(1f,
                                        tapAge / 0.78f))
                        : 0f;
                p.setStyle(Paint.Style.FILL);
                p.setColor(withAlpha(0xFFF5C15C,
                        Math.round(36f + 30f * pulse
                                + 80f * tapEnv)));
                cv.drawCircle(cx, cy, dp(10.5f), p);
                drawElement(cv, cx, cy, dp(11.5f),
                        EL_LANTERN,
                        Color.argb(238, 246, 223, 160),
                        Color.argb(215, 232, 179, 75),
                        p);
                // 福纹：灯下一枚小「福」（金、淡）。
                p.setColor(withAlpha(0xFFF6DFA0,
                        110));
                p.setTextAlign(Paint.Align.CENTER);
                if (springSerifBold == null) {
                    springSerifBold = android
                            .graphics.Typeface.create(
                                    android.graphics
                                            .Typeface
                                                    .SERIF,
                                    android.graphics
                                            .Typeface
                                                    .BOLD);
                }
                p.setTypeface(springSerifBold);
                p.setTextSize(dp(5.5f));
                Paint.FontMetrics fm2 = p
                        .getFontMetrics();
                cv.drawText("福", cx, cy + dp(11f)
                        - (fm2.ascent + fm2.descent)
                                / 2f, p);
                p.setTextAlign(Paint.Align.LEFT);
                p.setTypeface(android.graphics
                        .Typeface.DEFAULT);
                // 签缘金线微光（底缘一道、alpha 流
                // 动）。
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(1));
                p.setColor(withAlpha(0xFFE8B34B,
                        Math.round(50f + 45f
                                * (0.5f + 0.5f
                                        * (float) Math
                                                .sin(now
                                                        * 2
                                                        * Math.PI
                                                        / 2600.0)))));
                cv.drawLine(b.left + dp(3),
                        b.bottom - dp(2.5f),
                        b.right - dp(3),
                        b.bottom - dp(2.5f), p);
                p.setStyle(Paint.Style.FILL);
            } else if (isFx4Fest(skin)
                    || isTerm3(skin)) {
                // v1158 G: 升档十五款小签套皮
                // ——当节光晕呼吸 + 元素纹 + 签
                // 缘流光线 + 角点（5 图元口径）；
                // 四级七节另带点击应声亮（TAP_
                // DOT 相位加成、三级不带）。签
                // 体底色仍归宿主呼吸底、只叠元
                // 素（同春节口径）。
                long now = System
                        .currentTimeMillis();
                float pulse = 0.5f + 0.5f
                        * (float) Math.sin(now
                                * 2 * Math.PI / 2100.0);
                float tapEnv = 0f;
                if (isFx4Fest(skin)) {
                    float tapAge = skinTapAge(
                            skin.id, now, TAP_DOT);
                    tapEnv = tapAge >= 0f
                            ? (float) Math.sin(
                                    Math.PI * Math.min(
                                            1f, tapAge
                                                    / 0.78f))
                            : 0f;
                }
                int glowCol = skin.accent2 != 0
                        ? skin.accent2 : skin.accent;
                p.setStyle(Paint.Style.FILL);
                p.setColor(withAlpha(glowCol,
                        Math.round(34f + 30f * pulse
                                + 80f * tapEnv)));
                cv.drawCircle(cx, cy, dp(10.5f), p);
                drawElement(cv, cx, cy - dp(1f),
                        dp(11f), skin.element,
                        withAlpha(mix(glowCol,
                                        Color.WHITE, 0.45f),
                                Math.round(215f
                                        + 30f * tapEnv)),
                        withAlpha(skin.accent,
                                Math.round(175f
                                        + 40f * tapEnv)),
                        p);
                if (skin.festival
                        && skin.seal != null) {
                    p.setColor(withAlpha(glowCol,
                            105));
                    p.setTextAlign(
                            Paint.Align.CENTER);
                    p.setTypeface(android.graphics
                            .Typeface.DEFAULT_BOLD);
                    p.setTextSize(dp(5.2f));
                    Paint.FontMetrics fm3 = p
                            .getFontMetrics();
                    cv.drawText(skin.seal, cx,
                            cy + dp(10.6f)
                                    - (fm3.ascent
                                            + fm3.descent)
                                            / 2f, p);
                    p.setTextAlign(Paint.Align.LEFT);
                    p.setTypeface(android.graphics
                            .Typeface.DEFAULT);
                }
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(1));
                p.setColor(withAlpha(skin.accent,
                        Math.round(48f + 44f
                                * (0.5f + 0.5f
                                        * (float) Math
                                                .sin(now
                                                        * 2
                                                        * Math.PI
                                                        / 2600.0))
                                + 60f * tapEnv)));
                cv.drawLine(b.left + dp(3),
                        b.bottom - dp(2.5f),
                        b.right - dp(3),
                        b.bottom - dp(2.5f), p);
                p.setStyle(Paint.Style.FILL);
                p.setColor(withAlpha(glowCol,
                        Math.round(60f + 50f * pulse
                                + 60f * tapEnv)));
                cv.drawCircle(b.left + dp(3.4f),
                        b.top + dp(3.4f), dp(1.15f),
                        p);
            } else if (skin.festival
                    && skin.seal != null) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb(225, 255, 255,
                        255));
                p.setTextAlign(Paint.Align.CENTER);
                p.setTypeface(android.graphics.Typeface
                        .DEFAULT_BOLD);
                p.setTextSize(dp(9));
                Paint.FontMetrics fm = p.getFontMetrics();
                cv.drawText(skin.seal, cx, cy
                        - (fm.ascent + fm.descent) / 2f,
                        p);
                p.setTextAlign(Paint.Align.LEFT);
                p.setTypeface(android.graphics.Typeface
                        .DEFAULT);
            } else if (isNewCommon(skin)) {
                // v1159: 新四款通用皮小签套皮（签
                // 体底仍归宿主呼吸底、只叠元素，
                // 同春节口径）——二级静态（竹节/
                // 墨舟 + 朱点，全无时间项）、三级
                // 动态（水母光晕呼吸）、四级全特
                // 效（虹弧 + 流光线 + 点击应声亮
                // TAP_DOT 相位加成）。
                if (isCommon2(skin)) {
                    p.setStyle(Paint.Style.FILL);
                    if ("zhulin".equals(skin.id)) {
                        drawElement(cv, cx, cy,
                                dp(11f), skin.element,
                                withAlpha(mix(skin.accent,
                                        Color.WHITE, 0.35f),
                                        225),
                                withAlpha(skin.accent,
                                        190), p);
                        p.setStyle(Paint.Style.STROKE);
                        p.setStrokeWidth(dp(1));
                        p.setColor(withAlpha(
                                skin.accent, 130));
                        cv.drawLine(b.left + dp(3),
                                b.bottom - dp(2.5f),
                                b.right - dp(3),
                                b.bottom - dp(2.5f), p);
                        p.setStyle(Paint.Style.FILL);
                    } else {
                        // 水墨远山：墨舟 + 签底朱点。
                        drawElement(cv, cx, cy,
                                dp(11f), skin.element,
                                withAlpha(0xFF2E3A42, 225),
                                withAlpha(0xFF5A6B7A, 190),
                                p);
                        p.setColor(withAlpha(0xFFC8452C,
                                235));
                        cv.drawCircle(cx, b.bottom
                                - dp(2.6f), dp(1.5f), p);
                    }
                } else {
                    long now = System
                            .currentTimeMillis();
                    float pulse = 0.5f + 0.5f
                            * (float) Math.sin(now
                                    * 2 * Math.PI
                                    / 2100.0);
                    float tapEnv = 0f;
                    if (isCommon4(skin)) {
                        float tapAge = skinTapAge(
                                skin.id, now, TAP_DOT);
                        tapEnv = tapAge >= 0f
                                ? (float) Math.sin(
                                        Math.PI * Math
                                                .min(1f,
                                                        tapAge
                                                                / 0.78f))
                                : 0f;
                    }
                    int glowCol = skin.accent2 != 0
                            ? skin.accent2 : skin.accent;
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(withAlpha(glowCol,
                            Math.round(34f + 30f * pulse
                                    + 80f * tapEnv)));
                    cv.drawCircle(cx, cy, dp(10.5f),
                            p);
                    drawElement(cv, cx, cy - dp(1f),
                            dp(11f), skin.element,
                            withAlpha(mix(glowCol,
                                            Color.WHITE,
                                            0.45f),
                                    Math.round(215f
                                            + 30f * tapEnv)),
                            withAlpha(skin.accent,
                                    Math.round(175f
                                            + 40f * tapEnv)),
                            p);
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(dp(1));
                    if (isCommon4(skin)) {
                        // 虹彩底线（三段分色）。
                        float y = b.bottom - dp(2.5f);
                        float x0 = b.left + dp(3);
                        float x1 = b.right - dp(3);
                        int[] hues = {0xFFE86A5E,
                                0xFFFFD166, 0xFF5EA8E8};
                        for (int sgm = 0; sgm < 3;
                                sgm++) {
                            p.setColor(withAlpha(
                                    hues[sgm],
                                    Math.round(70f
                                            + 60f * pulse
                                            + 60f
                                                    * tapEnv)));
                            cv.drawLine(x0 + (x1 - x0)
                                            * sgm / 3f, y,
                                    x0 + (x1 - x0)
                                            * (sgm + 1)
                                            / 3f, y, p);
                        }
                    } else {
                        p.setColor(withAlpha(
                                skin.accent,
                                Math.round(48f + 44f
                                        * pulse)));
                        cv.drawLine(b.left + dp(3),
                                b.bottom - dp(2.5f),
                                b.right - dp(3),
                                b.bottom - dp(2.5f), p);
                    }
                    p.setStyle(Paint.Style.FILL);
                }
            } else {
                drawElement(cv, cx, cy, dp(10.4f),
                        skin.element,
                        Color.argb(225, 255, 255, 255),
                        Color.argb(160, 255, 255, 255),
                        p);
            }
        }

        @Override
        public void setAlpha(int a) {
            base.setAlpha(a);
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
            base.setColorFilter(cf);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /** 呼吸掉雪层（v1071 定版，wei 连点「细边呼吸
     * 的时候掉点雪花」「包括小签呼吸」）：透明覆盖
     * 层，只做一件事——被 shed() 撒种后，把几粒小
     * 雪花从源矩形（线身/签身在本层局部坐标里的位
     * 置）里脱落出来，向内侧缓漂 + 缓降、淡入淡
     * 出（寿命约 2.8 秒、alpha 峰值 140，慢/疏/
     * 淡）。撒种节律不在本类：由调用方挂在呼吸动
     * 画峰值上（一轮呼吸一簇、3 粒），本类无持续
     * 撒雪。雪花全灭后不再重绘（onDraw 自检停
     * 摆），不耗电；本层不可点、触摸穿透。细边
     * 侧的飘程受自家 12dp 带宽所限，向内飘约
     * 8dp；v1092 起细边侧改挂独立的不可触摸窗
     * 口作舞台（原先住呼吸灯根窗、会把根窗从细
     * 条芯 3dp 撑宽到 12dp 多吃点击，见
     * BubbleWindow 的 syncFestSlimShedWin）；
     * 小签侧借光晕窗口（84dp 宽、不可触摸）作
     * 舞台，飘程约 18dp。 */
    public static class ShedView extends android.view.View {
        private static class Flake {
            float x;
            float y;
            float size;
            float sway;
            float drift;
            long born;
        }

        private static final long LIFE_MS = 2800;
        private final java.util.ArrayList<Flake> flakes =
                new java.util.ArrayList<>();
        private final java.util.Random rnd =
                new java.util.Random();
        private final Paint p = new Paint(
                Paint.ANTI_ALIAS_FLAG);
        private final float density;
        // v1073 全量：掉落形态与颜色由调用方按当前
        // 皮肤 setStyle 注入（缺省 = 大雪口径：雪花 +
        // 雪白色，与 v1071 定版逐值一致）。
        private int shedKind = SHED_FLAKE;
        private int shedColor = 0xFFEAF3FA;
        // v1148 G: 春节细边套皮开关（宿主按当前
        // 皮置位）+ 点击金圈扩散的起点时刻。
        private boolean springFx;
        private long ringStartMs;
        // v1158 G: 升档十五款细边套皮（宿主按
        // 当前皮置位：皮 id + 主副色 + 元素）；
        // 点击圈色随皮走（缺省春节金）。
        private String skinFxId;
        private int skinFxAccent;
        private int skinFxAccent2;
        private int skinFxElem;
        private int ringColor = 0xFFF5C15C;

        public void setStyle(int kind, int color) {
            shedKind = kind;
            shedColor = color;
        }

        /** v1158 G: 升档十五款细边本体套皮开
         * 关（流光段 + 3 枚当节光点）；id 为
         * null 即关、圈色复位春节金。 */
        public void setSkinFx(String id, int accent,
                int accent2, int elem) {
            boolean changed = (id == null
                    ? skinFxId != null
                    : !id.equals(skinFxId))
                    || skinFxAccent != accent;
            skinFxId = id;
            skinFxAccent = accent;
            skinFxAccent2 = accent2;
            skinFxElem = elem;
            ringColor = id != null ? accent
                    : 0xFFF5C15C;
            if (changed) {
                invalidate();
            }
        }

        /** v1148 G: 春节细边本体套皮（红金流光
         * 段 + 3 枚灯笼光点）开关；置位即起绘。 */
        public void setSpringFx(boolean on) {
            if (springFx == on) {
                return;
            }
            springFx = on;
            invalidate();
        }

        /** v1148 G: 点击应声——自本体扩散一圈金
         * 光（0.7s、一次性）。 */
        public void flashRing() {
            ringStartMs = System
                    .currentTimeMillis();
            invalidate();
        }

        public ShedView(android.content.Context ctx) {
            super(ctx);
            density = ctx.getResources()
                    .getDisplayMetrics().density;
            setClickable(false);
            setFocusable(false);
        }

        private float dp(float v) {
            return v * density;
        }

        /** 撒一簇：n 粒从 src（本层局部坐标的线身/
         * 签身矩形）随机位置脱落，inward 为向内侧
         * 的 x 方向（+1/-1），driftDp 为整程向内
         * 飘距。 */
        public void shed(int n, Rect src, int inward,
                float driftDp) {
            if (src == null || n <= 0) {
                return;
            }
            long now = System.currentTimeMillis();
            for (int i = 0; i < n; i++) {
                if (flakes.size() >= 14) {
                    flakes.remove(0);
                }
                Flake f = new Flake();
                f.x = src.centerX()
                        + (rnd.nextFloat() - 0.5f)
                                * src.width() * 0.7f;
                f.y = src.top + rnd.nextFloat()
                        * src.height();
                f.size = dp(3.2f
                        + rnd.nextFloat() * 1.6f);
                f.sway = rnd.nextFloat() * 6.28f;
                f.drift = inward * dp(driftDp)
                        * (0.7f + rnd.nextFloat() * 0.6f);
                f.born = now + i * 130L;
                flakes.add(f);
            }
            invalidate();
        }

        @Override
        protected void onDraw(Canvas cv) {
            super.onDraw(cv);
            // v1148 G: 春节细边本体套皮（常驻）+
            // 点击金圈（一次性）——与掉落粒互不
            // 干扰，本段先行、掉落粒照旧走下方。
            boolean fxAlive = false;
            if (springFx && getWidth() > 0
                    && getHeight() > 0) {
                drawSpringDotFx(cv);
                fxAlive = true;
            }
            if (skinFxId != null && getWidth() > 0
                    && getHeight() > 0) {
                // v1159: 二级新通用皮（竹林/水墨）
                // 细边走静态套皮——画完不续帧（不
                // 置 fxAlive）；三/四级与其余升档
                // 款走下方动态流光。
                if ("zhulin".equals(skinFxId)
                        || "shuimo".equals(skinFxId)) {
                    drawSkinDotStatic(cv);
                } else {
                    drawSkinDotFx(cv);
                    fxAlive = true;
                }
            }
            if (ringStartMs > 0) {
                float rp = (System
                        .currentTimeMillis()
                        - ringStartMs) / 700f;
                if (rp >= 1f) {
                    ringStartMs = 0;
                } else if (getWidth() > 0
                        && getHeight() > 0) {
                    float cxp = getWidth() / 2f;
                    float cyp = getHeight() / 2f;
                    float ease = 1f - (1f - rp)
                            * (1f - rp);
                    float rr = dp(4) + ease
                            * Math.min(getWidth(),
                                    getHeight())
                                    * 0.46f;
                    int ra = Math.round(200f
                            * (1f - rp));
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(withAlpha(ringColor,
                            ra / 4));
                    cv.drawCircle(cxp, cyp, rr, p);
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(dp(1.4f));
                    p.setColor(withAlpha(ringColor,
                            ra));
                    cv.drawCircle(cxp, cyp, rr, p);
                    p.setStyle(Paint.Style.FILL);
                    fxAlive = true;
                }
            }
            if (fxAlive && isAttachedToWindow()) {
                postInvalidateDelayed(70);
            }
            if (flakes.isEmpty()) {
                return;
            }
            long now = System.currentTimeMillis();
            boolean alive = false;
            for (int i = flakes.size() - 1; i >= 0;
                    i--) {
                Flake f = flakes.get(i);
                float age = (now - f.born)
                        / (float) LIFE_MS;
                if (age < 0) {
                    alive = true;
                    continue;
                }
                if (age >= 1f) {
                    flakes.remove(i);
                    continue;
                }
                alive = true;
                float x = f.x + f.drift * age
                        + (float) Math.sin(now / 500.0
                                + f.sway) * dp(1.1f)
                                * age;
                float y = f.y + dp(13f) * age * age
                        + dp(3f) * age;
                int a = (int) (Math.sin(Math.PI * age)
                        * 140);
                if (a > 0) {
                    drawShedParticle(cv, x, y, f, a);
                }
            }
            if (alive) {
                postInvalidateDelayed(80);
            }
        }

        /** v1148 G: 春节细边本体套皮——线身走
         * 红金流光段（2.6s 循环、3 段渐隐）+ 3
         * 枚灯笼光点（径向光晕、正弦呼吸 1.7s、
         * 逐枚相位差 0.55s、亮起峰值一闪星芒），
         * 单帧 6 图元。线身本体/落位/触摸由宿主
         * 呼吸灯自管，本层只在其 12dp 带内叠皮，
         * 光点横向居带中（距线身 ≤6dp）。 */
        private void drawSpringDotFx(Canvas cv) {
            long now = System.currentTimeMillis();
            float vw = getWidth();
            float vh = getHeight();
            float cxp = vw / 2f;
            float headY = (now % 2600L) / 2600f
                    * vh;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(dp(2));
            for (int s = 0; s < 3; s++) {
                float y1 = headY - s * vh * 0.055f;
                float y0 = y1 - vh * 0.05f;
                if (y1 < 0 || y0 > vh) {
                    continue;
                }
                int col = s == 0 ? 0xFFF5C15C
                        : 0xFFE85D5D;
                p.setColor(withAlpha(col,
                        175 - s * 55));
                cv.drawLine(cxp, Math.max(0, y0),
                        cxp, Math.min(vh, y1), p);
            }
            p.setStrokeCap(Paint.Cap.BUTT);
            p.setStyle(Paint.Style.FILL);
            float[] dotFrac = {0.28f, 0.5f, 0.72f};
            for (int k = 0; k < dotFrac.length;
                    k++) {
                float a = 0.5f + 0.5f
                        * (float) Math.sin(
                                2 * Math.PI * (now
                                        - k * 550L)
                                        / 1700.0);
                float dx = cxp;
                float dy = vh * dotFrac[k];
                int gA = Math.round(50f + 70f * a);
                p.setColor(withAlpha(0xFFF5C15C,
                        gA));
                cv.drawCircle(dx, dy, dp(3.4f), p);
                if (a > 0.93f) {
                    // 峰值一闪星芒（替当帧光点核）。
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(dp(0.9f));
                    p.setColor(withAlpha(0xFFFFF3D6,
                            130));
                    cv.drawLine(dx - dp(4.5f), dy,
                            dx + dp(4.5f), dy, p);
                    cv.drawLine(dx, dy - dp(4.5f),
                            dx, dy + dp(4.5f), p);
                    p.setStyle(Paint.Style.FILL);
                } else {
                    p.setColor(withAlpha(0xFFFFE9B0,
                            Math.round(120f + 80f
                                    * a)));
                    cv.drawCircle(dx, dy,
                            dp(1.3f), p);
                }
            }
        }

        /** v1158 G: 升档十五款细边本体套皮
         * ——主副色流光段沿带流动（2.6s 循环、
         * 3 段渐隐、色随皮）+ 3 枚当节光点
         * （光晕 + 元素芯、正弦呼吸 1.7s、逐
         * 枚相位差），与春节专属路同构、逐皮
         * 换色换元素。线身本体/落位/触摸由宿
         * 主自管，本层只在 12dp 带内叠皮。 */
        /** v1159: 二级新通用皮细边静态套皮——
         * 竹林 = 竹节横环 6 段 + 中线淡贯 + 一
         * 枚竹叶；水墨 = 墨段 3 竖 + 底端朱点。
         * 全静态、无时间项（宿主呼吸调制照旧
         * 在线身本体上、本层只叠皮纹）。 */
        private void drawSkinDotStatic(Canvas cv) {
            float vw = getWidth();
            float vh = getHeight();
            float cxp = vw / 2f;
            if ("zhulin".equals(skinFxId)) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeWidth(dp(1.1f));
                p.setColor(withAlpha(skinFxAccent,
                        56));
                cv.drawLine(cxp, dp(2), cxp,
                        vh - dp(2), p);
                p.setStrokeWidth(dp(1.7f));
                p.setColor(withAlpha(skinFxAccent,
                        165));
                for (int k = 0; k < 6; k++) {
                    float y = vh * (k + 0.5f) / 6f;
                    cv.drawLine(cxp - dp(3.6f), y,
                            cxp + dp(3.6f), y, p);
                }
                p.setStrokeCap(Paint.Cap.BUTT);
                p.setStyle(Paint.Style.FILL);
                drawElement(cv, cxp, vh * 0.5f,
                        dp(6.4f), skinFxElem,
                        withAlpha(mix(skinFxAccent,
                                        Color.WHITE, 0.35f),
                                190),
                        withAlpha(skinFxAccent, 140),
                        p);
            } else {
                // 水墨远山：墨段 + 朱点。
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeWidth(dp(1.7f));
                p.setColor(withAlpha(0xFF3E4A56,
                        130));
                float[] fy = {0.22f, 0.5f, 0.76f};
                for (float f : fy) {
                    cv.drawLine(cxp, vh * f - dp(5),
                            cxp, vh * f + dp(5), p);
                }
                p.setStrokeCap(Paint.Cap.BUTT);
                p.setStyle(Paint.Style.FILL);
                p.setColor(withAlpha(0xFFC8452C,
                        220));
                cv.drawCircle(cxp, vh - dp(4),
                        dp(1.7f), p);
            }
        }

        private void drawSkinDotFx(Canvas cv) {
            long now = System.currentTimeMillis();
            float vw = getWidth();
            float vh = getHeight();
            float cxp = vw / 2f;
            int colA = skinFxAccent;
            int colB = skinFxAccent2 != 0
                    ? skinFxAccent2 : skinFxAccent;
            float headY = (now % 2600L) / 2600f
                    * vh;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(dp(2));
            for (int s = 0; s < 3; s++) {
                float y1 = headY - s * vh * 0.055f;
                float y0 = y1 - vh * 0.05f;
                if (y1 < 0 || y0 > vh) {
                    continue;
                }
                if ("caihong".equals(skinFxId)) {
                    // v1159: 彩虹山峦细边走虹彩流
                    // 光段（六色随时间相位轮转）。
                    int[] hues = {0xFFE86A5E,
                            0xFFF2A65A, 0xFFFFD166,
                            0xFF7FCB7F, 0xFF5EA8E8,
                            0xFF9B7FE0};
                    int ph = (int) ((now / 420L + s)
                            % hues.length);
                    p.setColor(withAlpha(hues[ph],
                            175 - s * 55));
                } else {
                    p.setColor(withAlpha(s % 2 == 0
                            ? colB : colA,
                            175 - s * 55));
                }
                cv.drawLine(cxp, Math.max(0, y0),
                        cxp, Math.min(vh, y1), p);
            }
            p.setStrokeCap(Paint.Cap.BUTT);
            p.setStyle(Paint.Style.FILL);
            float[] dotFrac = {0.28f, 0.5f, 0.72f};
            for (int k = 0; k < dotFrac.length;
                    k++) {
                float a = 0.5f + 0.5f
                        * (float) Math.sin(
                                2 * Math.PI * (now
                                        - k * 550L)
                                        / 1700.0);
                float dx = cxp;
                float dy = vh * dotFrac[k];
                drawFxGlow(cv, dx, dy, dp(3.6f),
                        colB, Math.round(46f
                                + 62f * a), p);
                drawElement(cv, dx, dy, dp(4.8f),
                        skinFxElem,
                        withAlpha(mix(colB,
                                        Color.WHITE, 0.4f),
                                Math.round(150f
                                        + 80f * a)),
                        withAlpha(colA,
                                Math.round(120f
                                        + 70f * a)), p);
            }
        }

        /** 按当节形态画一粒（v1073 全量）：雪花走自
         * 绘矢量、瓣/叶走小椭圆（随摆相位微转）、雨
         * 丝走斜短线、萤火走晕 + 芯、其余走光点；
         * 颜色 = 当前皮肤的规格掉落色。 */
        private void drawShedParticle(Canvas cv, float x,
                float y, Flake f, int a) {
            switch (shedKind) {
                case SHED_FLAKE:
                    drawSnowflake(cv, x, y, f.size,
                            shedColor, a, p);
                    break;
                case SHED_RAIN:
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(Math.max(1f,
                            f.size * 0.22f));
                    p.setStrokeCap(Paint.Cap.ROUND);
                    p.setColor(withAlpha(shedColor, a));
                    cv.drawLine(x + f.size * 0.18f,
                            y - f.size * 0.55f,
                            x - f.size * 0.18f,
                            y + f.size * 0.55f, p);
                    p.setStyle(Paint.Style.FILL);
                    break;
                case SHED_GLOW:
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(withAlpha(shedColor,
                            a / 3));
                    cv.drawCircle(x, y, f.size * 0.95f,
                            p);
                    p.setColor(withAlpha(shedColor, a));
                    cv.drawCircle(x, y, f.size * 0.32f,
                            p);
                    break;
                case SHED_PETAL:
                case SHED_LEAF:
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(withAlpha(shedColor, a));
                    cv.save();
                    cv.rotate(f.sway * 40f, x, y);
                    cv.drawOval(new android.graphics
                            .RectF(x - f.size * 0.62f,
                                    y - f.size * 0.36f,
                                    x + f.size * 0.62f,
                                    y + f.size * 0.36f), p);
                    cv.restore();
                    break;
                case SHED_DOT:
                default:
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(withAlpha(shedColor, a));
                    cv.drawCircle(x, y, f.size * 0.34f,
                            p);
                    break;
            }
        }
    }

    // ================= 小视图 =================

    /** 药丸文首徽：节日=印章、节气=元素（自绘）。
     * v1092: 纯装饰——构造里显式钉死不可点/不抢
     * 焦点（原先只靠 View 默认值，口径落字防误
     * 改）。 */
    public static class BadgeView extends View {
        private final Skin skin;
        private final Paint p = new Paint(
                Paint.ANTI_ALIAS_FLAG);

        public BadgeView(Context ctx, Skin skin) {
            super(ctx);
            this.skin = skin;
            setClickable(false);
            setFocusable(false);
        }

        @Override
        protected void onDraw(Canvas cv) {
            super.onDraw(cv);
            float s = Math.min(getWidth(), getHeight());
            if (s <= 0) {
                return;
            }
            if (skin.festival && skin.seal != null) {
                int save = cv.save();
                cv.rotate(-6, getWidth() / 2f,
                        getHeight() / 2f);
                drawSeal(cv, new RectF(
                        (getWidth() - s) / 2f,
                        (getHeight() - s) / 2f,
                        (getWidth() + s) / 2f,
                        (getHeight() + s) / 2f),
                        skin.seal, skin.accent, p);
                cv.restoreToCount(save);
            } else {
                drawElement(cv, getWidth() / 2f,
                        getHeight() / 2f, s, skin.element,
                        skin.accent, skin.accent2, p);
            }
        }
    }

    /** 面板角挂件（春节灯笼/圣诞吊球/元宵灯串等）：
     * 挂在面板盒角外侧，不进内容区。v1092: 纯装
     * 饰——构造里显式钉死不可点/不抢焦点（原先
     * 只靠 View 默认值，口径落字防误改）。 */
    public static class OrnamentView extends View {
        private final Skin skin;
        private final Paint p = new Paint(
                Paint.ANTI_ALIAS_FLAG);

        public OrnamentView(Context ctx, Skin skin) {
            super(ctx);
            this.skin = skin;
            setClickable(false);
            setFocusable(false);
        }

        @Override
        protected void onDraw(Canvas cv) {
            super.onDraw(cv);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            float cx = w / 2f;
            // 挂绳。
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, w * 0.045f));
            p.setColor(withAlpha(skin.accent2, 170));
            cv.drawLine(cx, 0, cx, h * 0.16f, p);
            drawElement(cv, cx, h * 0.55f, w * 0.92f,
                    skin.element, skin.accent,
                    skin.accent2, p);
        }
    }

    /** 当前皮肤的面板角挂件（无元素节日返回 null）。 */
    public static View makeOrnament(Context ctx, Skin skin,
            int sizePx) {
        if (skin == null || skin.element == EL_NONE
                || !skin.festival) {
            return null;
        }
        OrnamentView v = new OrnamentView(ctx, skin);
        v.setLayoutParams(new android.view.ViewGroup
                .LayoutParams(sizePx,
                        (int) (sizePx * 1.25f)));
        return v;
    }

    /** v1127: 该皮面板景的实际画家名（与 PanelBg
     * .draw 的分派逐字同构；挂载回执对账用，让
     * 日志能指认每款皮真正走的画家）。 */
    public static String scenePainterTag(Skin s) {
        if (s == null) {
            return "none";
        }
        if (s.common) {
            switch (s.id) {
                case "yaoshi":
                    return "drawObsidianScene";
                case "yuebai":
                    return "drawMoonwhiteScene";
                case "qinglan":
                    return "drawMistScene";
                case "shenhai":
                    return "drawDeepseaScene";
                case "shuilian":
                    return "drawLotusScene";
                default:
                    return "drawStarryScene";
            }
        }
        if (isDaxue(s)) {
            return "drawSnowScene";
        }
        if (isLaba(s)) {
            return "drawLabaScene";
        }
        if (!s.festival) {
            if ("dongzhi".equals(s.id)) {
                return "drawDongzhiScene";
            }
            if ("lidong".equals(s.id)
                    || "xiaoxue".equals(s.id)) {
                return "drawSnowScene";
            }
            return "drawTermScene";
        }
        switch (s.id) {
            case "spring":
                return "drawSpringScene";
            case "yuanxiao":
                return "drawYuanxiaoScene";
            case "qingming":
                return "drawQingmingScene";
            case "duanwu":
                return "drawDuanwuScene";
            case "qixi":
                return "drawQixiScene";
            case "zhongqiu":
                return "drawZhongqiuScene";
            case "chongyang":
                return "drawChongyangScene";
            case "christmas":
                return "drawChristmasScene";
            case "newyear":
                return "drawNewyearScene";
            case "labour":
                return "drawLabourScene";
            case "children":
                return "drawChildrenScene";
            case "national":
                return "drawNationalScene";
            default:
                return "drawGenericScene";
        }
    }

    /** 面板盒背景（皮肤在场时替代原 boxBg；v1065：
     * alpha/圆角全走 Skin 规格定值，不读用户滑杆）。 */
    public static Drawable panelBackground(Context ctx,
            Skin skin, boolean white) {
        float density = ctx.getResources()
                .getDisplayMetrics().density;
        return new PanelBg(skin, white, density);
    }

    /** 光幕卡光色接管：皮肤在场时返回限定光色，否
     * 则返回原色。v1073 单一规格：不再按白模式压深
     * 分支（覆盖机制①），恒走限定色本体。 */
    public static int screenGlow(int orig, boolean white) {
        Skin s = current();
        if (s == null) {
            return orig;
        }
        return s.accent;
    }

    /** v1158: 升档十五款专属飘音符形态（wei
     * 点「记得音乐符号」：每款有自己的飘浮音
     * 符形态、不许全场共用默认音符）——以
     * EL_NOTE 自绘音符为本体、按各款题材配伴
     * 随小件：四级（七节）带特效（光晕/火星/
     * 星芒/月晕等，逐款不同），三级（节气 8
     * 款）带动态伴随元素（当节元素小件随符轻
     * 摆）。运动律（升降/摆幅/包络）由飘层宿
     * 主自管、本画家只管一颗的长相。命中十五
     * 款返回 true，未命中回 false 走旧路。 */
    public static boolean drawFloatNoteSkin(
            Canvas cv, String skinId, float cx,
            float cy, float size, int alpha,
            long tMs, float phase, Paint p) {
        if (skinId == null || alpha <= 2
                || size <= 0) {
            return false;
        }
        Skin s = festById(skinId);
        if (s == null) {
            s = termById(skinId);
        }
        if (s == null) {
            // v1159: 新四款通用皮专属飘音符形态。
            s = commonById(skinId);
        }
        if (s == null || (!isFx4Fest(s)
                && !isTerm3(s) && !isNewCommon(s))) {
            return false;
        }
        float tw = 0.5f + 0.5f * (float) Math.sin(
                tMs / 620.0 + phase * 3.1f);
        int a = alpha;
        p.setStyle(Paint.Style.FILL);
        if (isFx4Fest(s) || isCommon4(s)) {
            // 四级：光晕打底（当节副色、呼吸）。
            drawFxGlow(cv, cx, cy, size * 1.15f,
                    s.accent2 != 0 ? s.accent2
                            : s.accent,
                    Math.round(a * (0.20f
                            + 0.12f * tw)), p);
        }
        // 音符本体：芯走副色亮面、边走主色。
        drawElement(cv, cx, cy, size * 0.92f,
                EL_NOTE,
                withAlpha(s.accent2 != 0
                        ? s.accent2 : s.accent, a),
                withAlpha(s.accent,
                        a * 2 / 3), p);
        float r = size * 0.5f;
        switch (skinId) {
            case "laba": {
                // 火星三点：符右上腾起的金橙火星。
                for (int i = 0; i < 3; i++) {
                    float fx = cx + r * (0.7f
                            + i * 0.34f);
                    float fy = cy - r * (0.5f
                            + i * 0.42f)
                            - (float) Math.sin(
                                    tMs / 500.0 + i * 2.1f
                                            + phase)
                                    * size * 0.08f;
                    p.setColor(withAlpha(i == 1
                            ? 0xFFFFD98A : 0xFFFF9A4A,
                            Math.round(a * (0.55f
                                    + 0.4f * tw))));
                    cv.drawCircle(fx, fy,
                            size * 0.075f, p);
                }
                break;
            }
            case "yuanxiao": {
                // 彩灯两点：符侧两枚轮换灯色小灯。
                int[] pal = {0xFFFF6B5E, 0xFFFFD166,
                        0xFF5ED6C4, 0xFFFF9EC7};
                int ci = (int) ((tMs / 1400L
                        + (int) (phase * 2f)) % 4);
                for (int i = 0; i < 2; i++) {
                    float fx = cx + (i == 0
                            ? -r * 0.95f : r * 0.95f);
                    p.setColor(withAlpha(
                            pal[(ci + i) % 4],
                            Math.round(a * 0.85f)));
                    cv.drawCircle(fx, cy - r * 0.3f,
                            size * 0.11f, p);
                    p.setColor(withAlpha(0xFFFFF2D8,
                            Math.round(a * 0.7f)));
                    cv.drawCircle(fx, cy - r * 0.3f,
                            size * 0.045f, p);
                }
                break;
            }
            case "qingming": {
                // 雨丝三线：符左斜织的细雨（浅底
                // 皮走深青丝、与景内雨向一致）。
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(1f,
                        size * 0.05f));
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setColor(withAlpha(0xFF46684E,
                        Math.round(a * 0.75f)));
                for (int i = 0; i < 3; i++) {
                    float fx = cx - r * (0.9f
                            - i * 0.36f);
                    cv.drawLine(fx + size * 0.06f,
                            cy - r * 0.85f,
                            fx - size * 0.06f,
                            cy - r * 0.15f, p);
                }
                p.setStyle(Paint.Style.FILL);
                break;
            }
            case "duanwu": {
                // 水花三点：符下溅起的水珠弧。
                for (int i = 0; i < 3; i++) {
                    float fx = cx + (i - 1) * r * 0.5f;
                    float fy = cy + r * (0.72f
                            - Math.abs(i - 1) * 0.18f);
                    p.setColor(withAlpha(0xFFBFF2DF,
                            Math.round(a * (0.6f
                                    + 0.35f * tw))));
                    cv.drawCircle(fx, fy,
                            size * (0.09f
                                    - Math.abs(i - 1)
                                            * 0.02f), p);
                }
                break;
            }
            case "qixi": {
                // 星芒两闪：符角四角星（银紫）。
                drawStar4(cv, cx + r * 0.95f,
                        cy - r * 0.8f, size * 0.20f,
                        0xFFDCD6FF,
                        Math.round(a * (0.5f
                                + 0.5f * tw)), p);
                drawStar4(cv, cx - r * 0.85f,
                        cy + r * 0.55f, size * 0.13f,
                        0xFFBDB4F2,
                        Math.round(a * (0.4f
                                + 0.4f * (1f - tw))), p);
                break;
            }
            case "zhongqiu": {
                // 月晕一环 + 桂瓣一枚。
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(1f,
                        size * 0.045f));
                p.setColor(withAlpha(0xFFF7E7BE,
                        Math.round(a * (0.35f
                                + 0.25f * tw))));
                cv.drawCircle(cx, cy, size * 0.72f,
                        p);
                p.setStyle(Paint.Style.FILL);
                drawPetalShape(cv, cx + r * 0.9f,
                        cy + r * 0.5f, size * 0.34f,
                        size * 0.2f, 40f, 0xFFF2D98C,
                        Math.round(a * 0.85f), p);
                break;
            }
            case "chongyang": {
                // 菊瓣两枚：符侧金瓣轻旋。
                drawPetalShape(cv, cx - r * 0.95f,
                        cy - r * 0.45f, size * 0.36f,
                        size * 0.21f, -30f
                                + 14f * tw, 0xFFF5B942,
                        Math.round(a * 0.9f), p);
                drawPetalShape(cv, cx + r * 0.85f,
                        cy + r * 0.6f, size * 0.28f,
                        size * 0.17f, 55f - 12f * tw,
                        0xFFE8A33D,
                        Math.round(a * 0.75f), p);
                break;
            }
            case "zhulin": {
                // v1159 二级静态形态：符右一枚定
                // 格竹叶（位置/浓度全静态、无时
                // 间项；飘动本身由宿主粒子承担）。
                drawElement(cv, cx + r * 0.92f,
                        cy + r * 0.55f, size * 0.46f,
                        EL_BAMBOO,
                        withAlpha(0xFF9CCB8E,
                                Math.round(a * 0.9f)),
                        withAlpha(0xFF5E9C6E,
                                Math.round(a * 0.65f)),
                        p);
                p.setColor(withAlpha(0xFFCFE8D8,
                        Math.round(a * 0.5f)));
                cv.drawCircle(cx - r * 0.82f,
                        cy - r * 0.66f, size * 0.05f,
                        p);
                break;
            }
            case "shuimo": {
                // v1159 二级静态形态：符下一笔定
                // 格墨痕 + 一点朱（与便签印同源、
                // 静态）。
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeWidth(Math.max(1f,
                        size * 0.07f));
                p.setColor(withAlpha(0xFF2E3A42,
                        Math.round(a * 0.8f)));
                cv.drawLine(cx - r * 0.55f,
                        cy + r * 0.92f, cx + r * 0.5f,
                        cy + r * 0.80f, p);
                p.setStyle(Paint.Style.FILL);
                p.setColor(withAlpha(0xFFC8452C,
                        Math.round(a * 0.9f)));
                cv.drawCircle(cx + r * 0.88f,
                        cy + r * 0.62f, size * 0.075f,
                        p);
                break;
            }
            case "yingguang": {
                // v1159 三级动态形态：符侧一只小
                // 水母随符轻摆 + 荧光点呼吸（动
                // 态伴随、无特效层）。
                float sway = (float) Math.sin(
                        tMs / 900.0 + phase) * 0.16f;
                int saveR = cv.save();
                cv.translate(cx + r * 0.90f,
                        cy + r * 0.60f);
                cv.rotate(sway * 57.3f);
                drawElement(cv, 0, 0, size * 0.48f,
                        EL_JELLY,
                        withAlpha(0xFF8AF2FF,
                                Math.round(a * 0.95f)),
                        withAlpha(0xFF3FE0D8,
                                Math.round(a * 0.65f)),
                        p);
                cv.restoreToCount(saveR);
                drawFxGlow(cv, cx - r * 0.8f,
                        cy - r * 0.7f, size * 0.30f,
                        0xFF3FE0D8,
                        Math.round(a * (0.20f
                                + 0.30f * tw)), p);
                break;
            }
            case "caihong": {
                // v1159 四级形态：符顶一道小虹弧
                // + 棱镜星芒两闪（带特效）。
                drawElement(cv, cx, cy - r * 0.88f,
                        size * 0.52f, EL_RAINBOW,
                        withAlpha(0xFFF2A65A,
                                Math.round(a * 0.95f)),
                        withAlpha(0xFF9B7FE0,
                                Math.round(a * 0.8f)),
                        p);
                drawStar4(cv, cx + r * 0.95f,
                        cy - r * 0.55f, size * 0.20f,
                        0xFFFFD166,
                        Math.round(a * (0.5f
                                + 0.5f * tw)), p);
                drawStar4(cv, cx - r * 0.9f,
                        cy + r * 0.6f, size * 0.14f,
                        0xFF5EA8E8,
                        Math.round(a * (0.4f
                                + 0.4f * (1f - tw))), p);
                break;
            }
            default: {
                // 三级（节气 8 款）：当节边饰小
                // 件随符轻摆（动态伴随、无特效
                // 层）+ 一枚同色微光点。伴随件按
                // 预览题材取（芽/珠/芒/荷瓣/叶/
                // 霜晶/日轮/梅，同药丸边饰口径）。
                int noteElem;
                switch (skinId) {
                    case "lichun":
                        noteElem = EL_SPROUT; break;
                    case "yushui":
                        noteElem = EL_DROP; break;
                    case "mangzhong":
                        noteElem = EL_WHEAT; break;
                    case "xiaoshu":
                        noteElem = EL_LOTUS; break;
                    case "liqiu":
                        noteElem = EL_LEAF; break;
                    case "hanlu":
                        noteElem = EL_ICE; break;
                    case "dongzhi":
                        noteElem = EL_SUN; break;
                    case "xiaohan":
                    default:
                        noteElem = EL_PLUM; break;
                }
                float sway = (float) Math.sin(
                        tMs / 900.0 + phase) * 0.16f;
                int saveR = cv.save();
                cv.translate(cx + r * 0.88f,
                        cy + r * 0.62f);
                cv.rotate(sway * 57.3f);
                drawElement(cv, 0, 0, size * 0.44f,
                        noteElem,
                        withAlpha(s.accent2 != 0
                                ? s.accent2
                                : s.accent,
                                Math.round(a * 0.95f)),
                        withAlpha(s.accent,
                                Math.round(a * 0.6f)),
                        p);
                cv.restoreToCount(saveR);
                p.setColor(withAlpha(0xFFFFFFFF,
                        Math.round(a * (0.25f
                                + 0.3f * tw))));
                cv.drawCircle(cx - r * 0.8f,
                        cy - r * 0.7f, size * 0.05f,
                        p);
                break;
            }
        }
        p.setStyle(Paint.Style.FILL);
        return true;
    }

    /** v1073 全量：飘音符当节形态——雪系（掉落形态
     * =雪花）生雪花、其余节生当节元素（与雪花同律
     * 自上而下飘落），无皮肤回音符字形。 */
    public static int floatForm(Skin s) {
        if (s == null) {
            return FORM_NOTE;
        }
        // v1124: 通用皮走自己的飘形态（v1104 定
        // 版：曜石/睡莲/星夜=元素上飘、余三款=音
        // 符本形）；v1212 wei 定一级六款全回原音
        // 符字形（floatKind 全 0），新四款与节日/
        // 节气当节形态不动；floatKind<0 时回落节
        // 日口径。
        if (s.common && s.floatKind >= 0) {
            return s.floatKind;
        }
        return s.shedKind == SHED_FLAKE
                ? FORM_FLAKE : FORM_ELEMENT;
    }
}
