package com.chenan.flymebobo;

import android.content.Context;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** v1034: 标签类型开关（wei 点定：打标加个开关、
 * 是「类型开关」——每个标签类型一个开关）。关掉
 * 的类型：AI 打标的可选集里剔除（NS 提示词代码拼
 * 接段按本表组装枚举与边界句，用户提示词文本不
 * 动；解析端收到被关类型一律归普通）、本地词表命
 * 中被关类型视为未命中、且不再往该类型沉淀；本该
 * 打被关类型的通知归「普通」。普通是兜底、不可关
 * （parse 时强制剔除，页面上也不给开关）。
 *
 * 存储与同步走既有 Ai 设置同路：flymebobo_features
 * 的字符串键 aiTagsDisabled（逗号拼被关 key 集，
 * 空 = 全开）+ SettingsStore 镜像 + FEATURE_TOGGLE
 * 广播（key=aiTagsDisabled、show extra 带整串）；
 * 两端活值在 FeatureFlags.aiTagsDisabled（load 载
 * 入 + 广播即时更新，进程不重启即生效）。
 *
 * 本类是标签总表的第二份名单（key 顺序/中文名/
 * 色点）——顺序与中文名跟 BubbleWindow.
 * lightTagLabel、NS 的 isKnownAiTag 保持一致
 * （新体系顺序：钱/路/人/事/乐五域 + 风险置顶 +
 * 促销/普通垫底的提示词序，页面按此序逐行列）。 */
public final class TagSwitches {

    /** prefs 键（flymebobo_features，字符串）。 */
    public static final String PREF_KEY = "aiTagsDisabled";

    /** 19 个标签 key（新体系顺序，与 AiPrompts.
     * TAGS_DEFAULT 的定义序一致）。 */
    public static final String[] KEYS = {
            "risk", "social", "work", "takeout",
            "express", "ticket", "travel", "money",
            "bill", "shop", "promo", "life", "health",
            "study", "media", "game", "news", "system",
            "normal",
    };

    /** 中文名（与 BubbleWindow.lightTagLabel 同
     * 表，页面行与停用清单共用）。 */
    public static final String[] LABELS = {
            "风险", "社交", "工作", "外卖",
            "快递", "票务", "出行", "财务",
            "账单", "购物", "促销", "生活", "健康",
            "学习", "娱乐", "游戏", "资讯", "系统",
            "普通",
    };

    /** 色点色（lightTagColors 的浅版字色——深色
     * 字色在白卡上做圆点最辨认；普通用正灰字色）。 */
    public static final int[] INKS = {
            0xB91C1C, 0x15803D, 0x4338CA, 0xBE123C,
            0xC2410C, 0x92400E, 0x0E7490, 0x6D28D9,
            0x1D4ED8, 0xBE185D, 0x64748B, 0x0F766E,
            0x3F6212, 0x0369A1, 0xA21CAF, 0x4D7C0F,
            0x57534E, 0x334155, 0x6B7280,
    };

    private TagSwitches() {
    }

    public static boolean isTagKey(String key) {
        if (key == null) {
            return false;
        }
        for (String k : KEYS) {
            if (k.equals(key)) {
                return true;
            }
        }
        return false;
    }

    public static String labelOf(String key) {
        for (int i = 0; i < KEYS.length; i++) {
            if (KEYS[i].equals(key)) {
                return LABELS[i];
            }
        }
        return key;
    }

    /** 解析被关集：只收表内 key、去重；normal 强
     * 制剔除——普通是兜底，任何来源（手改 prefs/
     * 坏镜像）都不许把它关掉。 */
    public static Set<String> parse(String raw) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        if (raw == null) {
            return out;
        }
        for (String part : raw.split(",")) {
            String k = part.trim();
            if (isTagKey(k) && !"normal".equals(k)) {
                out.add(k);
            }
        }
        return out;
    }

    /** 规范拼串（按总表顺序，空集 = 空串）。落盘
     * 与广播都用规范形，两端比对/日志都稳定。 */
    public static String join(Set<String> disabled) {
        StringBuilder sb = new StringBuilder();
        if (disabled != null) {
            for (String k : KEYS) {
                if (disabled.contains(k)) {
                    if (sb.length() > 0) {
                        sb.append(',');
                    }
                    sb.append(k);
                }
            }
        }
        return sb.toString();
    }

    /** 任意来源的原始串 → 规范串（FeatureFlags
     * load/广播入口统一过这里）。 */
    public static String normalize(String raw) {
        return join(parse(raw));
    }

    /** 活值判定（raw = FeatureFlags.aiTagsDisabled
     * 规范串）。 */
    public static boolean isDisabled(String rawJoined,
            String tag) {
        if (tag == null || rawJoined == null
                || rawJoined.isEmpty()) {
            return false;
        }
        return parse(rawJoined).contains(tag);
    }

    /** App 进程侧现读 prefs（设置页/选择页用；
     * NS 与 SystemUI 走 FeatureFlags 活值）。 */
    public static Set<String> readDisabled(Context ctx) {
        try {
            return parse(ctx.getSharedPreferences(
                    "flymebobo_features",
                    Context.MODE_PRIVATE)
                    .getString(PREF_KEY, ""));
        } catch (Throwable t) {
            return new LinkedHashSet<>();
        }
    }

    /** 还开着的 key 列表（总表顺序，normal 恒在）
     * ——NS 提示词输出格式的枚举段按它拼。 */
    public static List<String> enabledKeys(
            Set<String> disabled) {
        List<String> out = new ArrayList<>();
        for (String k : KEYS) {
            if (disabled == null
                    || !disabled.contains(k)) {
                out.add(k);
            }
        }
        return out;
    }

    /** NS 提示词代码拼接段的边界句（v1034 起按开
     * 关组装）：只写还开着的类型的分界句，被关类
     * 型一句不提（免得把 AI 往关掉的类上引）；末
     * 尾再钉停用清单——被关类型不要使用、本该打
     * 的归 normal（解析端还有同口径兜底，AI 不听
     * 话也落不了关掉的类）。全开时与 v1032 的固
     * 定边界段等义。 */
    public static String boundarySpec(
            Set<String> disabled) {
        StringBuilder b = new StringBuilder("边界：");
        if (!disabled.contains("takeout")) {
            b.append("餐饮外卖（美团、饿了么点餐，骑手"
                    + "取餐、送餐，订单送达）一律打 "
                    + "takeout，不要打 express；");
        }
        if (!disabled.contains("express")) {
            b.append("express 只给包裹物流（快递包裹、"
                    + "派送、签收、运单号、待取件）。");
        }
        if (!disabled.contains("risk")) {
            b.append("带诈骗、异常登录、冻结警告等风险"
                    + "信号的一律打 risk，可与其它类并列"
                    + "多打（如 social+risk），不要因打了"
                    + "risk 就丢掉其它类。");
        }
        if (!disabled.contains("ticket")) {
            b.append("出票、改签、退票确认打 ticket；");
        }
        if (!disabled.contains("travel")) {
            b.append("晚点、登机、检票、司机到达等行程"
                    + "动态打 travel。");
        }
        if (!disabled.contains("money")) {
            b.append("钱已经动了（到账、扣款、退款）打 "
                    + "money；");
        }
        if (!disabled.contains("bill")) {
            b.append("该交钱了（应还、缴费通知、带截止"
                    + "日）打 bill。");
        }
        b.append("哪类都不沾就打 normal，不要硬塞进"
                + "别的类。");
        if (!disabled.isEmpty()) {
            b.append("已停用的类型不要使用：");
            boolean first = true;
            for (String k : KEYS) {
                if (disabled.contains(k)) {
                    if (!first) {
                        b.append("、");
                    }
                    first = false;
                    b.append(k).append(' ')
                            .append(labelOf(k));
                }
            }
            b.append("；本该打这些类型的通知打 "
                    + "normal。");
        }
        return b.toString();
    }
}
