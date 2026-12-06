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
 * 调试：FeatureFlags.festSkinOverride（键
 * "festSkinOverride"，值=皮肤 id 或 "auto"）由设置
 * 页「数据与关于」卡的临时调试行写入（跟随日期=
 * auto），SystemUI 侧经 FEATURE_TOGGLE 的 pos 通道
 * 同步（同 lightDotPos 口径）。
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
 * 日锚日不同、照常自动上身。调试 override 强制指
 * 定的皮肤不带锚（实例键 null），不受标记影响。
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
                SHED_DOT, 0xFFF5C15C, "灯笼高挂，爆竹迎春"),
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

    static {
        // v1073: 旗舰节日景手工定值（深底单一规格；
        // 其余节日/节气走构造缺省的按主色压景）。
        for (Skin s : FESTIVALS) {
            switch (s.id) {
                case "laba":
                    // v1076 样板重做：深暖陶土景底
                    // （drawLabaScene 专属画法 + 药
                    // 丸微缩景同读这两值）。
                    s.sceneTop = c(0x2A170B);
                    s.sceneBottom = c(0x6E3F1C);
                    break;
                case "spring":
                    s.sceneTop = c(0x3D0B08);
                    s.sceneBottom = c(0x7A2415);
                    break;
                case "zhongqiu":
                    s.sceneTop = c(0x131B33);
                    s.sceneBottom = c(0x3E4A6B);
                    break;
                case "christmas":
                    s.sceneTop = c(0x0C2115);
                    s.sceneBottom = c(0x2F6B4F);
                    break;
                case "yuanxiao":
                    s.sceneTop = c(0x2A1503);
                    s.sceneBottom = c(0x8A4A20);
                    break;
                case "qixi":
                    s.sceneTop = c(0x10122E);
                    s.sceneBottom = c(0x35306E);
                    break;
                case "national":
                    s.sceneTop = c(0x38090C);
                    s.sceneBottom = c(0x8A1F24);
                    break;
                // v1078 精修补定值（专属景各自的
                // 深底，色对齐预览设计表）。
                case "qingming":
                    s.sceneTop = c(0x1C2B1E);
                    s.sceneBottom = c(0x42543C);
                    break;
                case "duanwu":
                    s.sceneTop = c(0x0C2A1E);
                    s.sceneBottom = c(0x2E6B4E);
                    break;
                case "chongyang":
                    s.sceneTop = c(0x2E1A08);
                    s.sceneBottom = c(0x7A4A1E);
                    break;
                case "labour":
                    s.sceneTop = c(0x33200F);
                    s.sceneBottom = c(0x8A5A28);
                    break;
                case "children":
                    s.sceneTop = c(0x173A55);
                    s.sceneBottom = c(0x3E74A6);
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

    /** 全部皮肤 id（调试选择器与 override 校验共用）。 */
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

    public static boolean isKnownId(String id) {
        return "auto".equals(id) || byId(id) != null;
    }

    /** 调试选择器条目：{id, 显示名}，首项恒为跟随日期。 */
    public static String[][] pickerItems() {
        String[][] out = new String[1 + FESTIVALS.length
                + TERMS.length][2];
        out[0] = new String[]{"auto", "跟随日期（自动）"};
        int i = 1;
        for (Skin s : FESTIVALS) {
            out[i++] = new String[]{s.id, s.name + "（节日）"};
        }
        for (Skin s : TERMS) {
            out[i++] = new String[]{s.id, s.name + "（节气）"};
        }
        return out;
    }

    public static String nameOf(String id) {
        if (id == null || "auto".equals(id)) {
            return "跟随日期";
        }
        Skin s = byId(id);
        return s != null ? s.name : "跟随日期";
    }

    // ================= 日期引擎 =================

    private static Skin cached;
    private static String cacheKey;
    /** 当前日期驱动实例的锚键（"皮肤id@锚日dayNum"）：
     * 窗口身份——同一节的同一窗口恒同键、下个节锚日
     * 不同键不同。override 强制指定时为 null（调试皮
     * 不带锚、不受撤下标记影响）。 */
    private static String cachedInstanceKey;

    /** 当前生效皮肤（无则 null）。按「override|日期」
     * 缓存，跨日/改 override 自动重算。无 Context 依
     * 赖：农历换算走 ICU、override 读 FeatureFlags
     * 静态字段（双进程各自 load/广播维护）。
     * v1073 撤下标记：日期驱动实例的锚键命中
     * FeatureFlags.festSkinDismissed 时返回 null——
     * 本窗口内不再自动盖回（wei 08:03 退出法定版）。 */
    public static synchronized Skin current() {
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
     * 切换幂等），override/无皮肤返回 null。 */
    public static synchronized String currentInstanceKey() {
        ensureComputed();
        return cached == null ? null
                : cachedInstanceKey;
    }

    private static void ensureComputed() {
        String ov = FeatureFlags.festSkinOverride;
        Calendar now = Calendar.getInstance();
        String key = (ov == null ? "auto" : ov) + "|"
                + now.get(Calendar.YEAR) + "-"
                + (now.get(Calendar.MONTH) + 1) + "-"
                + now.get(Calendar.DAY_OF_MONTH);
        if (!key.equals(cacheKey)) {
            cacheKey = key;
            cached = compute(ov, now);
        }
    }

    /** 强制清缓存（调试切换 override 后调用；其实
     * key 含 override、下次 current() 也会自动重算，
     * 这里只是让落点显式）。 */
    public static synchronized void invalidate() {
        cacheKey = null;
        cached = null;
    }

    public static boolean activeNow() {
        return current() != null;
    }

    /** 呼吸灯接管色：皮肤在场返回其 dot 色，否则 -1
     * （FeatureFlags.lightDotColorInt 的最优先一层；
     * 窗口一过自动回落用户自选色，存量值从不改动）。 */
    public static int dotColorOrMinus1() {
        Skin s = current();
        return s == null ? -1 : s.dot;
    }

    private static Skin compute(String ov, Calendar now) {
        cachedInstanceKey = null;
        if (ov != null && !"auto".equals(ov)) {
            Skin forced = byId(ov);
            if (forced != null) {
                return forced;
            }
        }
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
            default:
                break;
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** 印章：圆角方底 + 白字（排字非 emoji，图鉴同款）。 */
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
        private final Path shapePath = new Path();
        private Rect lastBounds;
        private Handler handler;
        private long startMs;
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
            this.alpha = skin.panelAlpha;
            this.radiusPx = skin.panelRadiusDp * density;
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
                int saveA = cv.saveLayerAlpha(
                        new RectF(b), alpha);
                if (isDaxue(skin)) {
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
                cv.restoreToCount(saveA);
                if (skin.dynamic != DYN_NONE) {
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

    /** 腊八整幅景（v1076 样板重做，wei 真机点名
     * 通用景「是平带子」）：与 drawSnowScene 同级
     * 的一气呵成画法——陶土暖天（深暖渐变 + 右上
     * 一团灶火般的暖晕）/ 远山暖影（带琥珀色亮
     * 线）/ 近岭深暖剪影 / 暖土地面带 / 前景一碗
     * 腊八粥立于地面（碗体红棕漆面 + 粥面 + 红
     * 枣/桂圆/莲子/花生/枸杞料点 + 热气三缕随时间
     * 轻摆、热气微光点缓缓上浮）/ 右侧一碗小剪
     * 影。文字区（中段）保持平滑暖深底、细节只在
     * 上下两头，守总纲②。单一规格、无深浅变体
     * （覆盖机制①）；动态相位由 tMs 驱动，调用
     * 方负责节律 invalidate（dynamic=DYN_GLOW 只
     * 借 PanelBg 的动画节律，本函数不走
     * drawDynamic）。 */
    static void drawLabaScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int top = skin.sceneTop;
        int bot = skin.sceneBottom;
        int amber = skin.accent2 != 0 ? skin.accent2
                : 0xFFD9A05B;
        int save = cv.save();
        Path clip = new Path();
        clip.addRoundRect(new RectF(b), radiusPx,
                radiusPx, Path.Direction.CW);
        cv.clipPath(clip);
        // 1) 天空：深暖三段渐变（顶深棕 → 中陶土
        // → 近地暖亮，地平线留气口）。
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(b.left, b.top,
                b.left, b.bottom,
                new int[]{top, mix(top, bot, 0.55f),
                        mix(bot, amber, 0.30f)},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawRect(b, p);
        p.setShader(null);
        // 2) 暖晕（右上）：灶火/冬晨的暖光团——两
        // 层晕 + 亮芯（同雪景月位的构图位）。
        float mx = b.left + w * 0.76f;
        float my = b.top + h * 0.19f;
        float mr = Math.max(5f * density,
                Math.min(w, h) * 0.070f);
        p.setColor(withAlpha(amber, 30));
        cv.drawCircle(mx, my, mr * 2.3f, p);
        p.setColor(withAlpha(amber, 52));
        cv.drawCircle(mx, my, mr * 1.55f, p);
        p.setColor(withAlpha(mix(amber, Color.WHITE,
                0.45f), 215));
        cv.drawCircle(mx, my, mr, p);
        // 3) 远山（暖影、淡，带琥珀亮线）。
        Path far = ridgePath(b, 0.50f, 0.050f, 2.9f);
        p.setColor(withAlpha(mix(bot, amber, 0.22f),
                110));
        cv.drawPath(far, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.1f * density);
        p.setColor(withAlpha(amber, 64));
        cv.drawPath(far, p);
        p.setStyle(Paint.Style.FILL);
        // 4) 近岭（深暖剪影、起伏大）。
        Path near = ridgePath(b, 0.65f, 0.065f,
                5.1f);
        p.setColor(withAlpha(mix(top, 0xFF180B02,
                0.35f), 175));
        cv.drawPath(near, p);
        // 5) 地面带：暖土缓丘 + 向下渐变 + 一处软
        // 影（碗的落影区）。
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
                mix(bot, amber, 0.38f),
                mix(bot, 0xFF20100A, 0.30f),
                Shader.TileMode.CLAMP));
        cv.drawPath(ground, p);
        p.setShader(null);
        p.setColor(withAlpha(0xFF1A0C04, 52));
        cv.drawOval(new RectF(b.left + w * 0.06f,
                gy + h * 0.055f, b.left + w * 0.52f,
                gy + h * 0.115f), p);
        // 6) 前景：一碗腊八粥（左，精画）+ 一碗小
        // 剪影（右，呼应雪景双松的构图）。
        float bowlW = Math.min(w * 0.46f,
                h * 0.60f);
        drawLabaBowl(cv, b.left + w * 0.27f,
                gy + h * 0.062f, bowlW, density, p,
                tMs, true);
        float bowl2W = bowlW * 0.52f;
        drawLabaBowl(cv, b.left + w * 0.885f,
                gy + h * 0.045f, bowl2W, density, p,
                tMs, false);
        // 7) 热气微光：暖点自粥面上方缓缓上浮 +
        // 正弦呼吸（慢、淡，定籽分布）。
        for (int i = 0; i < 10; i++) {
            float seed = (i * 0.61803f) % 1f;
            float speed = 0.010f
                    + (i % 4) * 0.0026f;
            float yy = 1f - ((seed + tMs * speed
                    / 1000f) % 1f);
            float xx = 0.10f + ((i * 0.75488f) % 1f)
                    * 0.34f
                    + (float) Math.sin(tMs / 2900f
                            + i * 1.7f) * 0.014f;
            double ph = tMs / 2100.0 + i * 1.31;
            int a = (int) (30 + 26 * (0.5 + 0.5
                    * Math.sin(ph)));
            float r = (1.3f + (i % 3) * 0.6f)
                    * density;
            float px = b.left + xx * w;
            float py = b.top + (0.16f + yy * 0.52f)
                    * h;
            p.setColor(withAlpha(amber, a / 3));
            cv.drawCircle(px, py, r * 2.6f, p);
            p.setColor(withAlpha(mix(amber,
                    Color.WHITE, 0.35f), a));
            cv.drawCircle(px, py, r, p);
        }
        cv.restoreToCount(save);
        p.setStyle(Paint.Style.FILL);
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
    static void drawRefinedScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs) {
        switch (skin.id) {
            case "spring":
                drawSpringScene(cv, b, radiusPx, skin,
                        density, p, tMs);
                return;
            case "yuanxiao":
                drawYuanxiaoScene(cv, b, radiusPx,
                        skin, density, p, tMs);
                return;
            case "qingming":
                drawQingmingScene(cv, b, radiusPx,
                        skin, density, p, tMs);
                return;
            case "duanwu":
                drawDuanwuScene(cv, b, radiusPx, skin,
                        density, p, tMs);
                return;
            case "qixi":
                drawQixiScene(cv, b, radiusPx, skin,
                        density, p, tMs);
                return;
            case "zhongqiu":
                drawZhongqiuScene(cv, b, radiusPx,
                        skin, density, p, tMs);
                return;
            case "chongyang":
                drawChongyangScene(cv, b, radiusPx,
                        skin, density, p, tMs);
                return;
            case "christmas":
                drawChristmasScene(cv, b, radiusPx,
                        skin, density, p, tMs);
                return;
            case "newyear":
                drawNewyearScene(cv, b, radiusPx,
                        skin, density, p, tMs);
                return;
            case "labour":
                drawLabourScene(cv, b, radiusPx, skin,
                        density, p, tMs);
                return;
            case "children":
                drawChildrenScene(cv, b, radiusPx,
                        skin, density, p, tMs);
                return;
            case "national":
                drawNationalScene(cv, b, radiusPx,
                        skin, density, p, tMs);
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

    /** 春节：深红夜空 + 两朵礼花 + 屋脊般远山 +
     * 大小两盏灯笼自顶垂挂（左大右小）+ 深红地
     * 面。短句「灯笼高挂，爆竹迎春」。 */
    static void drawSpringScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int save = refClip(cv, b, radiusPx);
        refSky(cv, b, p, skin.sceneTop,
                mix(skin.sceneTop, skin.sceneBottom,
                        0.55f),
                mix(skin.sceneBottom, skin.accent2,
                        0.25f));
        float wu = Math.min(w, h);
        // 礼花两朵（静态精画，动态光晕由规格粒子补）。
        drawFireworkFine(cv, b.left + w * 0.68f,
                b.top + h * 0.16f, wu * 0.085f, p,
                skin.accent2, 120, 12, 0.3f);
        drawFireworkFine(cv, b.left + w * 0.88f,
                b.top + h * 0.30f, wu * 0.055f, p,
                0xFFF2E6C8, 96, 10, 0.9f);
        // 远山（深红、带金线）+ 近岭。
        refRidges(cv, b, p, density, 2.2f,
                mix(skin.sceneBottom, skin.accent2,
                        0.15f), 105,
                mix(skin.sceneTop, 0xFF140202, 0.3f),
                175, true);
        // 地面带（深红渐变）。
        refGround(cv, b, p, 0.80f,
                mix(skin.sceneBottom, skin.accent,
                        0.30f),
                mix(skin.sceneTop, 0xFF140202, 0.35f),
                0.27f);
        // 灯笼：左大右小自顶垂挂。
        drawLanternFine(cv, b.left + w * 0.20f, b.top,
                w * 0.21f, p, density, skin.accent,
                skin.accent2, tMs, 0f, 1.04f);
        drawLanternFine(cv, b.left + w * 0.86f, b.top,
                w * 0.125f, p, density, skin.accent,
                skin.accent2, tMs, 1.7f, 1.04f);
        refDyn(cv, b, skin, density, p);
        cv.restoreToCount(save);
        p.setStyle(Paint.Style.FILL);
    }

    /** 元宵：暖琥珀夜 + 远山一线灯海（花灯如昼）
     * + 左大圆灯垂挂 + 右汤圆碗落地面。 */
    static void drawYuanxiaoScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int save = refClip(cv, b, radiusPx);
        refSky(cv, b, p, skin.sceneTop,
                mix(skin.sceneTop, skin.sceneBottom,
                        0.55f),
                mix(skin.sceneBottom, skin.accent2,
                        0.30f));
        float wu = Math.min(w, h);
        // 月（淡、右上）。
        refGlowDisc(cv, b.left + w * 0.80f,
                b.top + h * 0.15f, wu * 0.045f,
                0xFFF7E3B0, p, 150);
        // 远山 + 山线灯海（两排定籽暖点）。
        Path far = ridgePath(b, 0.50f, 0.050f, 4.6f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(mix(skin.sceneBottom,
                Color.WHITE, 0.22f), 105));
        cv.drawPath(far, p);
        for (int row = 0; row < 2; row++) {
            float ly = 0.545f + row * 0.045f;
            for (int i = 0; i < 16; i++) {
                float fx = (i * 0.61803f + row * 0.31f)
                        % 1f;
                float fy = ly + ((i * 0.38197f) % 1f)
                        * 0.016f;
                int dc = i % 3 == 0 ? 0xFFF2B879
                        : (i % 3 == 1 ? 0xFFF7CE8B
                                : 0xFFE88A5C);
                p.setColor(withAlpha(dc, 52));
                cv.drawCircle(b.left + fx * w,
                        b.top + fy * h,
                        wu * 0.016f, p);
                p.setColor(withAlpha(dc, 170));
                cv.drawCircle(b.left + fx * w,
                        b.top + fy * h,
                        wu * 0.0062f, p);
            }
        }
        Path near = ridgePath(b, 0.65f, 0.065f, 7.2f);
        p.setColor(withAlpha(mix(skin.sceneTop,
                0xFF180B02, 0.3f), 172));
        cv.drawPath(near, p);
        refGround(cv, b, p, 0.80f,
                mix(skin.sceneBottom, skin.accent2,
                        0.30f),
                mix(skin.sceneTop, 0xFF180B02, 0.3f),
                0.80f);
        // 大圆灯（左、垂挂）+ 汤圆碗（右、地面）。
        drawLanternFine(cv, b.left + w * 0.21f, b.top,
                w * 0.20f, p, density, 0xFFE07840,
                skin.accent2, tMs, 0.6f, 0.94f);
        drawTangyuanBowl(cv, b.left + w * 0.80f,
                b.top + h * 0.865f, w * 0.30f, p, tMs);
        refDyn(cv, b, skin, density, p);
        cv.restoreToCount(save);
        p.setStyle(Paint.Style.FILL);
    }

    /** 清明：青绿雨幕天 + 雾远山 + 双柳（左大右
     * 小）+ 湿地面涟漪 + 青团小盘。 */
    static void drawQingmingScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int save = refClip(cv, b, radiusPx);
        refSky(cv, b, p, skin.sceneTop,
                mix(skin.sceneTop, skin.sceneBottom,
                        0.55f),
                mix(skin.sceneBottom, Color.WHITE,
                        0.20f));
        refRidges(cv, b, p, density, 6.1f,
                mix(skin.sceneBottom, Color.WHITE,
                        0.30f), 84,
                mix(skin.sceneTop, 0xFF0A140A, 0.25f),
                160, false);
        // 湿地面（青绿带）+ 涟漪三组。
        refGround(cv, b, p, 0.80f,
                mix(skin.sceneBottom, Color.WHITE,
                        0.18f),
                mix(skin.sceneTop, 0xFF0A140A, 0.2f),
                0f);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1f * density);
        float[][] rip = {{0.30f, 0.90f}, {0.58f, 0.945f},
                {0.82f, 0.885f}};
        for (float[] rp : rip) {
            for (int k = 0; k < 3; k++) {
                float rx = (0.020f + k * 0.016f) * w;
                p.setColor(withAlpha(0xFFDCEBD8,
                        66 - k * 16));
                cv.drawOval(new RectF(
                        b.left + rp[0] * w - rx,
                        b.top + rp[1] * h - rx * 0.30f,
                        b.left + rp[0] * w + rx,
                        b.top + rp[1] * h + rx * 0.30f),
                        p);
            }
        }
        p.setStyle(Paint.Style.FILL);
        float gy = b.top + h * 0.855f;
        // 双柳 + 青团。
        drawWillowFine(cv, b.left + w * 0.17f, gy,
                h * 0.52f, p, tMs,
                mix(skin.sceneTop, 0xFF2A1A0C, 0.35f),
                mix(skin.accent, Color.WHITE, 0.18f));
        drawWillowFine(cv, b.left + w * 0.90f, gy,
                h * 0.34f, p, tMs + 700,
                mix(skin.sceneTop, 0xFF2A1A0C, 0.35f),
                mix(skin.accent, Color.WHITE, 0.12f));
        drawQingtuanFine(cv, b.left + w * 0.62f,
                b.top + h * 0.895f, w * 0.17f, p,
                skin.accent);
        refDyn(cv, b, skin, density, p);
        cv.restoreToCount(save);
        p.setStyle(Paint.Style.FILL);
    }

    /** 端午：青绿天 + 水面地面（波纹）+ 龙舟剪影
     * 横贯中下 + 粽簇前景（左大右小，落在近岸）。 */
    static void drawDuanwuScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int save = refClip(cv, b, radiusPx);
        refSky(cv, b, p, skin.sceneTop,
                mix(skin.sceneTop, skin.sceneBottom,
                        0.55f),
                mix(skin.sceneBottom, Color.WHITE,
                        0.14f));
        // 日光晕（右上、青白）。
        float wu = Math.min(w, h);
        refGlowDisc(cv, b.left + w * 0.78f,
                b.top + h * 0.16f, wu * 0.05f,
                0xFFEAF6E8, p, 130);
        refRidges(cv, b, p, density, 3.4f,
                mix(skin.sceneBottom, Color.WHITE,
                        0.26f), 100,
                mix(skin.sceneTop, 0xFF06120C, 0.25f),
                165, true);
        // 水面：自 0.68 起的渐变 + 三排波纹短线。
        float wy = b.top + h * 0.68f;
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(b.left, wy,
                b.left, b.bottom,
                mix(skin.sceneBottom, 0xFF3E7CB1, 0.25f),
                mix(skin.sceneTop, 0xFF0A2A3A, 0.30f),
                Shader.TileMode.CLAMP));
        Path water = new Path();
        water.moveTo(b.left, b.bottom);
        water.lineTo(b.left, wy + h * 0.015f);
        water.quadTo(b.left + w * 0.3f, wy - h * 0.02f,
                b.left + w * 0.55f, wy + h * 0.008f);
        water.quadTo(b.left + w * 0.8f, wy + h * 0.03f,
                b.right, wy - h * 0.006f);
        water.lineTo(b.right, b.bottom);
        water.close();
        cv.drawPath(water, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1f * density);
        for (int row = 0; row < 3; row++) {
            float ly = wy + h * (0.075f + row * 0.075f);
            for (int i = 0; i < 7; i++) {
                float fx = ((i * 0.75488f + row * 0.37f)
                        % 1f);
                float sx = b.left + fx * w;
                p.setColor(withAlpha(0xFFCFEAD8,
                        58 - row * 10));
                cv.drawLine(sx, ly, sx + w * 0.045f, ly,
                        p);
            }
        }
        p.setStyle(Paint.Style.FILL);
        // 龙舟剪影（中下横贯）。
        drawBoatFine(cv, b.left + w * 0.52f,
                b.top + h * 0.775f, w * 0.62f, p,
                mix(skin.sceneTop, 0xFF04140C, 0.35f),
                215);
        // 近岸（底缘深带）+ 粽簇。
        p.setColor(withAlpha(mix(skin.sceneTop,
                0xFF04140C, 0.45f), 235));
        cv.drawRect(b.left, b.bottom - h * 0.055f,
                b.right, b.bottom, p);
        float by = b.bottom - h * 0.048f;
        drawZongziFine(cv, b.left + w * 0.155f, by,
                w * 0.15f, p, skin.accent);
        drawZongziFine(cv, b.left + w * 0.245f,
                by + h * 0.004f, w * 0.105f, p,
                mix(skin.accent, Color.WHITE, 0.10f));
        drawZongziFine(cv, b.left + w * 0.885f, by,
                w * 0.115f, p, skin.accent);
        refDyn(cv, b, skin, density, p);
        cv.restoreToCount(save);
        p.setStyle(Paint.Style.FILL);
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

    /** 七夕：靛蓝星空 + 斜贯银河（软带 + 密星）
     * + 牛郎织女两亮星 + 鹊桥弧点 + 远山 + 左下枝
     * 头双鹊。 */
    static void drawQixiScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int save = refClip(cv, b, radiusPx);
        refSky(cv, b, p, skin.sceneTop,
                mix(skin.sceneTop, skin.sceneBottom,
                        0.55f),
                mix(skin.sceneBottom, 0xFF9A97D4,
                        0.18f));
        float wu = Math.min(w, h);
        refStars(cv, b, p, density, 46, 150, tMs, 3);
        // 银河：斜带（旋转坐标内画软渐变带 + 密星）。
        cv.save();
        cv.translate(b.left + w * 0.5f, b.top + h * 0.30f);
        cv.rotate(-24f);
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(0, -h * 0.13f,
                0, h * 0.13f,
                new int[]{withAlpha(0xFFB9C4F0, 0),
                        withAlpha(0xFFB9C4F0, 52),
                        withAlpha(0xFFB9C4F0, 0)},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawRect(-w * 0.75f, -h * 0.13f, w * 0.75f,
                h * 0.13f, p);
        p.setShader(null);
        for (int i = 0; i < 60; i++) {
            float fx = ((i * 0.75488f) % 1f) * 1.4f
                    - 0.7f;
            float fy = (((i * 0.61803f) % 1f) - 0.5f)
                    * 0.20f * (1f - Math.abs(fx) * 0.6f);
            int a = 40 + (i % 4) * 26;
            p.setColor(Color.argb(a, 235, 238, 255));
            cv.drawCircle(fx * w, fy * h,
                    (0.7f + (i % 3) * 0.45f) * density,
                    p);
        }
        cv.restore();
        // 牛郎/织女：两颗亮星 + 鹊桥虚弧（小鹊点列）。
        float ax = b.left + w * 0.30f;
        float ay = b.top + h * 0.20f;
        float vx = b.left + w * 0.70f;
        float vy = b.top + h * 0.36f;
        refGlowDisc(cv, ax, ay, wu * 0.016f,
                0xFFE8ECFF, p, 235);
        refGlowDisc(cv, vx, vy, wu * 0.016f,
                0xFFFFE3EC, p, 235);
        for (int i = 1; i < 7; i++) {
            float t = i / 7f;
            float qx = ax + (vx - ax) * t;
            float qy = ay + (vy - ay) * t
                    - (float) Math.sin(t * Math.PI)
                            * h * 0.045f;
            drawMagpieFine(cv, qx, qy, wu * 0.030f, p,
                    0xFF0E1030, 200, (i % 2) * 0.5f);
        }
        refRidges(cv, b, p, density, 8.4f,
                mix(skin.sceneBottom, Color.WHITE,
                        0.16f), 92,
                mix(skin.sceneTop, 0xFF05060F, 0.3f),
                175, false);
        refGround(cv, b, p, 0.80f,
                mix(skin.sceneBottom, 0xFF9A97D4, 0.14f),
                mix(skin.sceneTop, 0xFF05060F, 0.35f),
                0f);
        // 左下枝头双鹊。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(h * 0.008f);
        p.setColor(withAlpha(0xFF0A0C22, 220));
        Path br = new Path();
        br.moveTo(b.left, b.top + h * 0.90f);
        br.quadTo(b.left + w * 0.14f, b.top + h * 0.845f,
                b.left + w * 0.30f, b.top + h * 0.855f);
        cv.drawPath(br, p);
        p.setStrokeCap(Paint.Cap.BUTT);
        drawMagpieFine(cv, b.left + w * 0.13f,
                b.top + h * 0.845f, wu * 0.075f, p,
                0xFF14163A, 235, 0.2f);
        drawMagpieFine(cv, b.left + w * 0.235f,
                b.top + h * 0.838f, wu * 0.062f, p,
                0xFF14163A, 235, 0.7f);
        refDyn(cv, b, skin, density, p);
        cv.restoreToCount(save);
        p.setStyle(Paint.Style.FILL);
    }

    /** 中秋：深蓝夜 + 巨月（右上、带影斑）+ 左上
     * 桂枝垂入 + 月饼落左下地面 + 金瓣飘（规格动
     * 态）。 */
    static void drawZhongqiuScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int save = refClip(cv, b, radiusPx);
        refSky(cv, b, p, skin.sceneTop,
                mix(skin.sceneTop, skin.sceneBottom,
                        0.55f),
                mix(skin.sceneBottom, skin.accent2,
                        0.16f));
        float wu = Math.min(w, h);
        refStars(cv, b, p, density, 22, 110, tMs, 7);
        // 巨月：三层晕 + 月盘 + 影斑。
        float mx = b.left + w * 0.74f;
        float my = b.top + h * 0.235f;
        float mr = wu * 0.115f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(0xFFF0C96B, 22));
        cv.drawCircle(mx, my, mr * 2.5f, p);
        p.setColor(withAlpha(0xFFF0C96B, 42));
        cv.drawCircle(mx, my, mr * 1.6f, p);
        p.setShader(new LinearGradient(mx - mr,
                my - mr, mx + mr, my + mr,
                new int[]{0xFFFBEFC4, 0xFFF0C96B,
                        0xFFD9A83E},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawCircle(mx, my, mr, p);
        p.setShader(null);
        p.setColor(withAlpha(0xFFD9A83E, 52));
        cv.drawCircle(mx - mr * 0.34f, my - mr * 0.18f,
                mr * 0.20f, p);
        cv.drawCircle(mx + mr * 0.24f, my + mr * 0.32f,
                mr * 0.13f, p);
        cv.drawCircle(mx + mr * 0.05f, my - mr * 0.48f,
                mr * 0.09f, p);
        refRidges(cv, b, p, density, 5.3f,
                mix(skin.sceneBottom, Color.WHITE,
                        0.20f), 96,
                mix(skin.sceneTop, 0xFF050914, 0.3f),
                172, false);
        refGround(cv, b, p, 0.80f,
                mix(skin.sceneBottom, skin.accent2,
                        0.20f),
                mix(skin.sceneTop, 0xFF050914, 0.35f),
                0.24f);
        // 桂枝（左上垂入）+ 月饼（左下地面）。
        drawOsmanthusFine(cv, b.left + w * 0.015f,
                b.top + h * 0.055f, w * 0.30f, p,
                mix(skin.sceneTop, 0xFF241A08, 0.3f),
                0xFFF0C96B,
                mix(skin.accent, 0xFF2E4A1E, 0.4f));
        drawMooncakeFine(cv, b.left + w * 0.24f,
                b.top + h * 0.885f, w * 0.145f, p);
        refDyn(cv, b, skin, density, p);
        cv.restoreToCount(save);
        p.setStyle(Paint.Style.FILL);
    }

    /** 重阳：暖金天 + 低日 + 三叠远山（登高）+
     * 菊丛前景（左）+ 茱萸枝（右）。 */
    static void drawChongyangScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int save = refClip(cv, b, radiusPx);
        refSky(cv, b, p, skin.sceneTop,
                mix(skin.sceneTop, skin.sceneBottom,
                        0.55f),
                mix(skin.sceneBottom, skin.accent2,
                        0.30f));
        float wu = Math.min(w, h);
        refGlowDisc(cv, b.left + w * 0.80f,
                b.top + h * 0.17f, wu * 0.055f,
                0xFFF5C15C, p, 205);
        // 三叠山：远（淡）/ 中 / 近。
        Path far = ridgePath(b, 0.44f, 0.045f, 3.9f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(mix(skin.sceneBottom,
                Color.WHITE, 0.30f), 88));
        cv.drawPath(far, p);
        Path mid = ridgePath(b, 0.56f, 0.055f, 6.4f);
        p.setColor(withAlpha(mix(skin.sceneBottom,
                Color.WHITE, 0.10f), 128));
        cv.drawPath(mid, p);
        Path near = ridgePath(b, 0.68f, 0.06f, 9.0f);
        p.setColor(withAlpha(mix(skin.sceneTop,
                0xFF180B02, 0.28f), 172));
        cv.drawPath(near, p);
        refGround(cv, b, p, 0.80f,
                mix(skin.sceneBottom, skin.accent2,
                        0.28f),
                mix(skin.sceneTop, 0xFF180B02, 0.32f),
                0.22f);
        // 菊丛（左，三朵错落）+ 茱萸（右）。
        float gy = b.top + h * 0.875f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(wu * 0.006f);
        p.setColor(withAlpha(0xFF4A6428, 220));
        cv.drawLine(b.left + w * 0.13f, gy,
                b.left + w * 0.145f, gy - wu * 0.075f,
                p);
        cv.drawLine(b.left + w * 0.20f, gy,
                b.left + w * 0.195f, gy - wu * 0.055f,
                p);
        cv.drawLine(b.left + w * 0.075f, gy,
                b.left + w * 0.07f, gy - wu * 0.048f,
                p);
        p.setStyle(Paint.Style.FILL);
        drawChrysFine(cv, b.left + w * 0.145f,
                gy - wu * 0.085f, wu * 0.052f, p,
                0xFFF0B95E, 0xFFC4761B, 0.4f);
        drawChrysFine(cv, b.left + w * 0.20f,
                gy - wu * 0.062f, wu * 0.038f, p,
                0xFFF7CE8B, 0xFFC4761B, 1.3f);
        drawChrysFine(cv, b.left + w * 0.072f,
                gy - wu * 0.054f, wu * 0.032f, p,
                0xFFE88A3E, 0xFFB85C14, 2.2f);
        drawDogwoodFine(cv, b.left + w * 0.885f, gy,
                h * 0.16f, p,
                mix(skin.sceneTop, 0xFF2A1608, 0.3f));
        refDyn(cv, b, skin, density, p);
        cv.restoreToCount(save);
        p.setStyle(Paint.Style.FILL);
    }

    /** 圣诞：深绿夜空 + 星 + 雪原 + 圣诞树（左大
     * 右小）+ 礼物，落雪走规格动态。 */
    static void drawChristmasScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int save = refClip(cv, b, radiusPx);
        refSky(cv, b, p, skin.sceneTop,
                mix(skin.sceneTop, skin.sceneBottom,
                        0.55f),
                mix(skin.sceneBottom, Color.WHITE,
                        0.16f));
        float wu = Math.min(w, h);
        refStars(cv, b, p, density, 30, 130, tMs, 11);
        refGlowDisc(cv, b.left + w * 0.82f,
                b.top + h * 0.15f, wu * 0.038f,
                0xFFF2F7FB, p, 190);
        refRidges(cv, b, p, density, 4.1f,
                mix(skin.sceneBottom, Color.WHITE,
                        0.30f), 100,
                mix(skin.sceneTop, 0xFF04120A, 0.3f),
                168, true);
        // 雪原（浅带）。
        refGround(cv, b, p, 0.79f,
                mix(skin.sceneBottom, Color.WHITE,
                        0.55f),
                mix(skin.sceneBottom, Color.WHITE,
                        0.30f), 0.20f);
        float gy = b.top + h * 0.885f;
        drawChristmasTree(cv, b.left + w * 0.21f, gy,
                h * 0.44f, p,
                mix(skin.accent, 0xFF1E5638, 0.35f),
                tMs);
        drawChristmasTree(cv, b.left + w * 0.87f,
                b.top + h * 0.865f, h * 0.26f, p,
                mix(skin.accent, 0xFF1E5638, 0.35f),
                tMs + 900);
        refDyn(cv, b, skin, density, p);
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

    /** 元旦：黎明天 + 大旭日（半出山脊、带光芒）
     * + 飞鸟 + 枯枝挂小灯（右）。 */
    static void drawNewyearScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int save = refClip(cv, b, radiusPx);
        int top = skin.sceneTop;
        int bot = skin.sceneBottom;
        refSky(cv, b, p, top, mix(top, bot, 0.5f),
                mix(bot, 0xFFF2B879, 0.45f));
        float wu = Math.min(w, h);
        // 旭日：光芒（先）+ 晕 + 盘（半出于 0.66 线）。
        float sx = b.left + w * 0.60f;
        float sy = b.top + h * 0.665f;
        float sr = wu * 0.115f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(wu * 0.007f);
        p.setColor(withAlpha(0xFFF2B879, 110));
        for (int i = 0; i < 9; i++) {
            double a = Math.PI * (1.08 + i * 0.105);
            float x1 = sx + (float) Math.cos(a)
                    * sr * 1.25f;
            float y1 = sy + (float) Math.sin(a)
                    * sr * 1.25f;
            float x2 = sx + (float) Math.cos(a)
                    * sr * (1.65f + (i % 2) * 0.22f);
            float y2 = sy + (float) Math.sin(a)
                    * sr * (1.65f + (i % 2) * 0.22f);
            if (y2 < sy) {
                cv.drawLine(x1, y1, x2, y2, p);
            }
        }
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(0xFFF2B879, 34));
        cv.drawCircle(sx, sy, sr * 2.2f, p);
        p.setShader(new LinearGradient(sx, sy - sr, sx,
                sy + sr,
                new int[]{0xFFFBD9A0, 0xFFF2A65C,
                        0xFFE07840},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawCircle(sx, sy, sr, p);
        p.setShader(null);
        // 飞鸟三只（剪影小弧）。
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(wu * 0.005f);
        p.setColor(withAlpha(0xFF2A1408, 190));
        float[][] birds = {{0.24f, 0.20f, 1f},
                {0.34f, 0.26f, 0.7f}, {0.16f, 0.30f,
                        0.55f}};
        for (float[] bd : birds) {
            float bx = b.left + bd[0] * w;
            float by = b.top + bd[1] * h;
            float bs = wu * 0.020f * bd[2];
            Path bp = new Path();
            bp.moveTo(bx - bs, by);
            bp.quadTo(bx - bs * 0.4f, by - bs * 0.7f,
                    bx, by);
            bp.quadTo(bx + bs * 0.4f, by - bs * 0.7f,
                    bx + bs, by);
            cv.drawPath(bp, p);
        }
        p.setStyle(Paint.Style.FILL);
        refRidges(cv, b, p, density, 1.6f,
                mix(bot, Color.WHITE, 0.20f), 96,
                mix(top, 0xFF140802, 0.35f), 185, false);
        refGround(cv, b, p, 0.80f,
                mix(bot, 0xFFF2B879, 0.18f),
                mix(top, 0xFF140802, 0.4f), 0f);
        // 枯枝（右）+ 枝头小红灯。
        float gy = b.top + h * 0.875f;
        drawBareTreeFine(cv, b.left + w * 0.885f, gy,
                h * 0.30f, p,
                mix(top, 0xFF140802, 0.45f));
        drawLanternFine(cv, b.left + w * 0.795f,
                b.top + h * 0.615f, w * 0.055f, p,
                density, 0xFFC8362B, 0xFFF5C15C, tMs,
                0.8f, 1.0f);
        refDyn(cv, b, skin, density, p);
        cv.restoreToCount(save);
        p.setStyle(Paint.Style.FILL);
    }

    /** 劳动节：暖天 + 齿轮日（左上、缓转）+ 麦田
     * 地面（成排麦穗）+ 右侧三穗精画麦。 */
    static void drawLabourScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int save = refClip(cv, b, radiusPx);
        refSky(cv, b, p, skin.sceneTop,
                mix(skin.sceneTop, skin.sceneBottom,
                        0.55f),
                mix(skin.sceneBottom, skin.accent2,
                        0.30f));
        float wu = Math.min(w, h);
        float rot = (tMs % 240000L) / 240000f * 360f;
        drawGearSunFine(cv, b.left + w * 0.185f,
                b.top + h * 0.175f, wu * 0.062f, p,
                0xFFF0CE7E, rot);
        refRidges(cv, b, p, density, 7.7f,
                mix(skin.sceneBottom, Color.WHITE,
                        0.22f), 96,
                mix(skin.sceneTop, 0xFF180B02, 0.3f),
                168, true);
        // 麦田地面：金带 + 两排小麦穗（定籽）。
        refGround(cv, b, p, 0.78f,
                mix(skin.sceneBottom, 0xFFF0CE7E, 0.30f),
                mix(skin.sceneTop, 0xFF201004, 0.30f),
                0f);
        for (int row = 0; row < 2; row++) {
            float baseY = b.top + h * (0.885f
                    + row * 0.065f);
            int cnt = 12 - row * 2;
            for (int i = 0; i < cnt; i++) {
                float fx = ((i * 0.75488f + row * 0.29f)
                        % 1f);
                drawWheatFine(cv, b.left + fx * w,
                        baseY, h * (0.075f - row * 0.014f),
                        p, mix(0xFFF0CE7E,
                                skin.accent, 0.25f),
                        (fx - 0.5f) * 0.14f);
            }
        }
        // 右侧精画三穗。
        float gy = b.top + h * 0.90f;
        drawWheatFine(cv, b.left + w * 0.845f, gy,
                h * 0.21f, p, 0xFFF0CE7E, -0.05f);
        drawWheatFine(cv, b.left + w * 0.895f, gy,
                h * 0.24f, p, 0xFFF5DC7E, 0.03f);
        drawWheatFine(cv, b.left + w * 0.945f, gy,
                h * 0.19f, p, 0xFFE8C86A, 0.10f);
        refDyn(cv, b, skin, density, p);
        cv.restoreToCount(save);
        p.setStyle(Paint.Style.FILL);
    }

    /** 儿童节：亮蓝天 + 软云 + 气球簇（左、三色）
     * + 纸飞机绕环虚线（右）+ 绿丘地面。 */
    static void drawChildrenScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int save = refClip(cv, b, radiusPx);
        refSky(cv, b, p, skin.sceneTop,
                mix(skin.sceneTop, skin.sceneBottom,
                        0.5f),
                mix(skin.sceneBottom, Color.WHITE,
                        0.30f));
        float wu = Math.min(w, h);
        // 软云三团（白、半透）。
        float[][] clouds = {{0.30f, 0.15f, 1f},
                {0.68f, 0.10f, 0.75f}, {0.86f, 0.24f,
                        0.55f}};
        p.setStyle(Paint.Style.FILL);
        for (float[] cl : clouds) {
            float ccx = b.left + cl[0] * w;
            float ccy = b.top + cl[1] * h;
            float cr = wu * 0.045f * cl[2];
            p.setColor(withAlpha(0xFFF4F9FC, 105));
            cv.drawCircle(ccx - cr * 0.9f, ccy + cr * 0.2f,
                    cr * 0.72f, p);
            cv.drawCircle(ccx, ccy, cr, p);
            cv.drawCircle(ccx + cr * 0.95f,
                    ccy + cr * 0.22f, cr * 0.66f, p);
            cv.drawRect(ccx - cr * 0.9f, ccy,
                    ccx + cr * 0.95f, ccy + cr * 0.42f,
                    p);
        }
        // 纸飞机虚线轨迹（右上一圈点线）+ 飞机。
        p.setColor(withAlpha(0xFFF4F9FC, 120));
        for (int i = 0; i < 14; i++) {
            double a = Math.PI * 2 * i / 14;
            float px = b.left + w * 0.74f
                    + (float) Math.cos(a) * w * 0.085f;
            float py = b.top + h * 0.30f
                    + (float) Math.sin(a) * h * 0.045f;
            cv.drawCircle(px, py, wu * 0.0045f, p);
        }
        drawPaperPlaneFine(cv, b.left + w * 0.845f,
                b.top + h * 0.255f, wu * 0.075f, p,
                0xFFF4F9FC);
        // 绿丘地面（双丘叠）。
        float gy = b.top + h * 0.82f;
        p.setShader(new LinearGradient(b.left, gy,
                b.left, b.bottom,
                mix(skin.accent, 0xFF7FB069, 0.35f),
                mix(skin.accent, 0xFF1E4A2E, 0.45f),
                Shader.TileMode.CLAMP));
        Path hills = new Path();
        hills.moveTo(b.left, b.bottom);
        hills.lineTo(b.left, gy + h * 0.03f);
        hills.quadTo(b.left + w * 0.25f, gy - h * 0.045f,
                b.left + w * 0.52f, gy + h * 0.015f);
        hills.quadTo(b.left + w * 0.78f, gy + h * 0.06f,
                b.right, gy);
        hills.lineTo(b.right, b.bottom);
        hills.close();
        cv.drawPath(hills, p);
        p.setShader(null);
        // 气球簇（左）：绳汇于地面一点。
        float handX = b.left + w * 0.17f;
        float handY = b.top + h * 0.845f;
        drawBalloonFine(cv, b.left + w * 0.13f,
                b.top + h * 0.335f, wu * 0.052f, p,
                0xFFF28BB4, handY, tMs, 0f);
        drawBalloonFine(cv, b.left + w * 0.225f,
                b.top + h * 0.275f, wu * 0.062f, p,
                0xFFF2C14E, handY, tMs, 1.4f);
        drawBalloonFine(cv, b.left + w * 0.295f,
                b.top + h * 0.375f, wu * 0.044f, p,
                0xFF7AB2D4, handY, tMs, 2.6f);
        refDyn(cv, b, skin, density, p);
        cv.restoreToCount(save);
        p.setStyle(Paint.Style.FILL);
    }

    /** 国庆：深红天 + 三朵礼花 + 城楼剪影（底中）
     * + 红旗（左前景飘扬）。 */
    static void drawNationalScene(Canvas cv, Rect b,
            float radiusPx, Skin skin, float density,
            Paint p, long tMs) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        int save = refClip(cv, b, radiusPx);
        refSky(cv, b, p, skin.sceneTop,
                mix(skin.sceneTop, skin.sceneBottom,
                        0.55f),
                mix(skin.sceneBottom, skin.accent2,
                        0.28f));
        float wu = Math.min(w, h);
        drawFireworkFine(cv, b.left + w * 0.62f,
                b.top + h * 0.15f, wu * 0.080f, p,
                skin.accent2, 125, 12, 0.2f);
        drawFireworkFine(cv, b.left + w * 0.85f,
                b.top + h * 0.28f, wu * 0.052f, p,
                0xFFF2E6C8, 100, 10, 1.1f);
        drawFireworkFine(cv, b.left + w * 0.42f,
                b.top + h * 0.26f, wu * 0.042f, p,
                0xFFF28B6B, 92, 10, 0.6f);
        refRidges(cv, b, p, density, 9.6f,
                mix(skin.sceneBottom, skin.accent2,
                        0.14f), 100,
                mix(skin.sceneTop, 0xFF140202, 0.3f),
                175, true);
        refGround(cv, b, p, 0.80f,
                mix(skin.sceneBottom, skin.accent,
                        0.28f),
                mix(skin.sceneTop, 0xFF140202, 0.35f),
                0f);
        // 城楼（底中）+ 红旗（左）。
        drawGateFine(cv, b.left + w * 0.60f,
                b.bottom - h * 0.012f, w * 0.52f, p,
                mix(skin.sceneTop, 0xFF0D0101, 0.30f));
        drawFlagFine(cv, b.left + w * 0.115f,
                b.top + h * 0.895f, h * 0.34f, p, tMs);
        refDyn(cv, b, skin, density, p);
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
            p.setColor(withAlpha(mix(bot, Color.WHITE,
                    white ? 0.20f : 0.50f), 235));
            cv.drawRect(b.left, b.bottom - dp(5),
                    b.right, b.bottom, p);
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
            drawElement(cv, brX, brY - dp(1), brS,
                    skin.element,
                    withAlpha(0xFFF4F8FC, 150),
                    withAlpha(0xFFF4F8FC, 150), p);
            drawElement(cv, brX, brY, brS,
                    skin.element, withAlpha(pineC, 235),
                    withAlpha(pineC, 200), p);
            if (skin.dynamic != DYN_NONE) {
                startAnimIfNeeded();
            }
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
                if ("daxue".equals(skin.id)) {
                    // 大雪精做：雾蓝双线边（内线收
                    // 3dp、更淡）。
                    drawNoteBorder(cv, b, dp(3.4f),
                            withAlpha(skin.noteEdge,
                                    110));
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
            if (skin.festival && skin.seal != null) {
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
     * 侧的飘程受呼吸灯窗 12dp 钉宽所限（v688 不
     * 挡点击口径优先），向内飘约 8dp；小签侧借
     * 光晕窗口（84dp 宽、不可触摸）作舞台，飘程
     * 约 18dp。 */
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

        public void setStyle(int kind, int color) {
            shedKind = kind;
            shedColor = color;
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

    /** 药丸文首徽：节日=印章、节气=元素（自绘）。 */
    public static class BadgeView extends View {
        private final Skin skin;
        private final Paint p = new Paint(
                Paint.ANTI_ALIAS_FLAG);

        public BadgeView(Context ctx, Skin skin) {
            super(ctx);
            this.skin = skin;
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
     * 挂在面板盒角外侧，不进内容区。 */
    public static class OrnamentView extends View {
        private final Skin skin;
        private final Paint p = new Paint(
                Paint.ANTI_ALIAS_FLAG);

        public OrnamentView(Context ctx, Skin skin) {
            super(ctx);
            this.skin = skin;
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

    /** v1073 全量：飘音符当节形态——雪系（掉落形态
     * =雪花）生雪花、其余节生当节元素（与雪花同律
     * 自上而下飘落），无皮肤回音符字形。 */
    public static int floatForm(Skin s) {
        if (s == null) {
            return FORM_NOTE;
        }
        return s.shedKind == SHED_FLAKE
                ? FORM_FLAKE : FORM_ELEMENT;
    }
}
