package com.chenan.flymebobo;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

/** v1248: 记忆本小类（v1316：七大类已并成八个组，存储分组不变，只拆小类）——
 * 小类是条目上的 sub 字段，不另开账本、不动底层
 * 存储（AiMemory 五组 + 待办账 + 支出/收入两本
 * 独立账）。派生规则：标题前缀、来源应用、已有
 * 元数据先行派生，派生不出的由 AI 整理补（见
 * AiPrompts.MEMORY_DEFAULT），人工改走记忆本矫
 * 正留痕；条目不自动删除。
 *
 * 待定点落地（wei 2026-12-14 定）：
 * ① 常去只留位置那边——习惯留常买/常点/常听/
 * 常玩/常用 APP，习惯里不再有常去档；
 * ② 日常出行、健康两档都留；
 * ③ 支出列表默认按渠道筛、用途作二级筛；
 * ④ 待办按人与按人记事页共用同一份人清单（只
 * 读共用，见 sharedPeople，不改按人记事深化
 * 代码）；
 * ⑤ 待办取件、提醒两档留；⑥ 收入类型七值留；
 * ⑦ 心语/早报不读支出合计。
 *
 * 取用口径（与发声类分析 §十、细化方案「各功
 * 能取用口径」§1 同步）：每个语音小类按记忆小
 * 类取数，只认已转正条目；金额不进语音；位置
 * 只读地名、不读坐标；待办·暂定只进面板即时
 * 挂，不进心语生成；联网新鲜事只在闲话线，
 * webOn 默认关。 */
public final class MemorySub {

    // ---- 大类键 ----
    public static final String G_PEOPLE = "people";
    public static final String G_HABITS = "habits";
    public static final String G_PLACES = "places";
    public static final String G_DAILY = "daily";
    public static final String G_TODO = "todo";
    public static final String G_EXPENSE = "expense";
    public static final String G_INCOME = "income";

    // ---- 按人六档 ----
    public static final String P_FAMILY = "家人";
    public static final String P_FRIEND = "朋友";
    public static final String P_CLASSMATE = "同学";
    public static final String P_COWORKER = "同事";
    public static final String P_SERVICE = "商家服务";
    public static final String P_ONCE = "仅出现过一次的人";
    public static final String[] PEOPLE_SUBS = {
            P_FAMILY, P_FRIEND, P_CLASSMATE, P_COWORKER,
            P_SERVICE, P_ONCE};

    // ---- 习惯六档（常去归位置，不占习惯档；
    // v1285: 预览批准新加「常看」，不是 v1248
    // 待裁定那四点——习惯小类只加一项，不动常去
    // 归属、不动位置/日常/待办的争议划分） ----
    public static final String H_BUY = "常买";
    public static final String H_ORDER = "常点";
    public static final String H_LISTEN = "常听";
    public static final String H_PLAY = "常玩";
    public static final String H_APP = "常用APP";
    public static final String H_WATCH = "常看";
    public static final String[] HABIT_SUBS = {
            H_BUY, H_ORDER, H_LISTEN, H_PLAY, H_APP,
            H_WATCH};

    // ---- 位置六档 ----
    public static final String L_HOME = "家";
    public static final String L_WORK = "公司";
    public static final String L_SHOP = "常去的店";
    public static final String L_SERVICE = "常去的服务点";
    public static final String L_LEISURE = "常去的休闲地";
    public static final String L_OTHER = "其他地点";
    public static final String[] PLACE_SUBS = {
            L_HOME, L_WORK, L_SHOP, L_SERVICE, L_LEISURE,
            L_OTHER};

    // ---- 日常六档 ----
    public static final String D_SLEEP = "作息";
    public static final String D_FOOD = "饮食";
    public static final String D_SPORT = "运动";
    public static final String D_TRIP = "出行";
    public static final String D_HEALTH = "健康";
    public static final String D_OTHER = "其他日常";
    public static final String[] DAILY_SUBS = {
            D_SLEEP, D_FOOD, D_SPORT, D_TRIP, D_HEALTH,
            D_OTHER};

    // ---- 待办六档（+ 有定时间子值） ----
    public static final String T_PERSON = "按人";
    public static final String T_TIMED = "有定时间";
    public static final String T_UNTIMED = "没定时间";
    public static final String T_TENTATIVE = "暂定";
    public static final String T_PICKUP = "取件";
    public static final String T_REMIND = "提醒";
    public static final String[] TODO_SUBS = {
            T_PERSON, T_TIMED, T_UNTIMED, T_TENTATIVE,
            T_PICKUP, T_REMIND};
    // 有定时间子值：今天 / 本周 / 更晚。
    public static final String T_TODAY = "今天";
    public static final String T_WEEK = "本周";
    public static final String T_LATER = "更晚";

    // ---- 支出：渠道六值 + 用途八值 + 周期字段 ----
    public static final String[] EXPENSE_CHANNELS = {
            "美团", "微信", "支付宝", "银行卡", "现金",
            "线下扫码"};
    public static final String[] EXPENSE_PURPOSES = {
            "餐饮", "出行", "购物", "生活", "住房", "医疗",
            "娱乐", "其他"};
    public static final String EXP_PERIOD_FIXED = "每月固定";
    public static final String EXP_PERIOD_ONCE = "一次性";

    // ---- 收入：类型七值 + 渠道四值 ----
    public static final String[] INCOME_TYPES = {
            "工资", "奖金", "补贴", "报销", "退款",
            "转账进账", "其他收入"};
    public static final String[] INCOME_CHANNELS = {
            "银行卡", "微信", "支付宝", "现金"};

    private MemorySub() {
    }

    // ---- 喜好层：衣食住行娱乐五大类（v1285，
    // 预览批准）。这只是记忆本上的「看法」，不
    // 动存储、不另开账本：一条记录只存一
    // 处（原有小类），喜好层按归属引
    // 用它。wei 2026-12-16 08:30 纠正：「还能补
    // 的」六项不是另加的补充功能/补充类——它们
    // 本来就是衣食住行娱乐，按归属并进五大类：
    // 身体与健康→住（居家作息/健康，睡点起床/
    // 步数久坐/吃药喝水；饮食喝水那半引用食）；
    // 天气季节适配→衣（穿衣跟天气）为主，行
    // （出行）引用；宠物全周期→住（宠物用品/能
    // 带宠物的住处）为主，食（宠物粮补货）/行引
    // 用；手机数码→娱乐（常用设备/配件）为主，
    // 住（家居家电）引用。
    // v1286: 下面两项按批准预览「记忆本与心语
    // 统一重设计预览」的细分表（wei 2026-12-16
    // 08:56 认了 ok）改归属，取代上面
    // 08:30 的口头映射：消费节奏→食（原住；补
    // 货周期/发薪日仍归住，见住表）；学习与日常
    // 状态→行（原娱乐；单说「学习」本身，如学
    // 乐器/学东西，仍走娱乐口径，见 domainFor-
    // Topic）。如 wei 要改回 08:30 映射，这两
    // 处与 TASTE_FOOD/TRAVEL_SUBS 一起改回即
    // 可。代码里不设「补充」类/层。 ----
    public static final String T_CLOTH = "衣";
    public static final String T_FOOD = "食";
    public static final String T_HOME = "住";
    public static final String T_TRAVEL = "行";
    public static final String T_FUN = "娱乐";
    public static final String[] TASTE_DOMAINS = {
            T_CLOTH, T_FOOD, T_HOME, T_TRAVEL, T_FUN};

    /** 记忆条目 → 喜好层大类（只读映射，存
     * 储不动；归不进去的返回空——不猜）。 */
    public static String tasteDomainOf(String group,
            String sub, String text) {
        String t = text == null ? "" : text;
        if (G_HABITS.equals(group)) {
            if (H_ORDER.equals(sub)) return T_FOOD;
            if (H_LISTEN.equals(sub)
                    || H_PLAY.equals(sub)
                    || H_APP.equals(sub)
                    || H_WATCH.equals(sub)) {
                return T_FUN;
            }
            if (H_BUY.equals(sub)) {
                return tasteDomainOfBuy(t);
            }
            return "";
        }
        if (G_PLACES.equals(group)) {
            if (L_HOME.equals(sub)) return T_HOME;
            if (L_WORK.equals(sub)
                    || L_SHOP.equals(sub)
                    || L_SERVICE.equals(sub)
                    || L_LEISURE.equals(sub)) {
                return T_TRAVEL;
            }
            return "";
        }
        if (G_DAILY.equals(group)) {
            if (D_FOOD.equals(sub)) return T_FOOD;
            if (D_TRIP.equals(sub)) return T_TRAVEL;
            if (D_SLEEP.equals(sub)
                    || D_HEALTH.equals(sub)) {
                return T_HOME;
            }
            if (D_SPORT.equals(sub)) return T_FUN;
            return "";
        }
        return "";
    }

    /** 常买按买的什么分家：外套→衣、食材→食、
     * 抽纸→住；分不出的返回空，不硬归。 */
    public static String tasteDomainOfBuy(String text) {
        String t = text == null ? "" : text;
        if (t.contains("外套") || t.contains("衣服")
                || t.contains("裤") || t.contains("裙")
                || t.contains("鞋") || t.contains("帽")
                || t.contains("包") || t.contains("内衣")
                || t.contains("袜子")) {
            return T_CLOTH;
        }
        if (t.contains("食材") || t.contains("零食")
                || t.contains("菜") || t.contains("水果")
                || t.contains("牛奶") || t.contains("咖啡")
                || t.contains("奶茶") || t.contains("茶")) {
            return T_FOOD;
        }
        if (t.contains("抽纸") || t.contains("洗护")
                || t.contains("清洁") || t.contains("纸巾")
                || t.contains("洗衣") || t.contains("日用")) {
            return T_HOME;
        }
        return "";
    }

    /** 「还能补的」六项 → 喜好层主归属（wei
     * 2026-12-16 08:30 定：按归属并进五大类，
     * 不另立补充类；跨域的只引用，不另存。
     * v1286: 消费节奏与学习与日常状态两项按批
     * 准预览细分表改归属（消费节奏→食，学习与
     * 日常状态→行），取代 08:30 口头映射；补货
     * /发薪仍归住，单说「学习」仍走娱乐。 */
    public static String supplementDomainOf(
            String item) {
        String t = item == null ? "" : item;
        if (t.contains("身体") || t.contains("健康")) {
            return T_HOME;
        }
        if (t.contains("天气") || t.contains("季节")) {
            return T_CLOTH;
        }
        if (t.contains("消费")) {
            return T_FOOD;
        }
        if (t.contains("补货") || t.contains("发薪")) {
            return T_HOME;
        }
        if (t.contains("宠物")) return T_HOME;
        if (t.contains("日常状态")) {
            return T_TRAVEL;
        }
        if (t.contains("手机") || t.contains("数码")) {
            return T_FUN;
        }
        return "";
    }

    // ---- 自补小类（v1285，wei 2026-12-16 08:28
    // 定「学会自己开类别、补充小类」，08:31 纠正：
    // 大类就是衣食住行娱乐，固定五个；小类就自我
    // 学习补充——系统只在五大类下面自己补充小类，
    // 不自开新大类。早先「学会自己开类别」是指开
    // 小类，不是开新大类。新内容一律归入五大类之
    // 一，再在该大类下自我学习补充小类。例证：
    // 「收藏」应是娱乐下的一个小类，不是新大类。
    // 因此登记只按五大类：键 "taste:DOMAIN:小类"，
    // domain 必须是五大类之一，否则拒绝登记。 ----
    // v1319: 自我补充停了（wei 2026-12-19 00:04 定，取代上面
    // v1285 这条）：不再自己补充小类；归不进现有小类的进
    // 其他。registerCustomSub 留着不动（历史口径，不再调）。
    // v1286: 五大类内置小类改按批准预览
    // 「记忆本与心语统一重设计预览」的细分表
    // （wei 2026-12-16 08:56 认了 ok）：每类六
    // 小项，「还能补的」六项按下表加粗归属并进
    // 五大类。注意两处与 v1285 的 08:30 映射
    // 不同（按下表为准，见 supplementDomainOf
    // 注释）：消费节奏→食（原住）、学习与日常
    // 状态→行（原娱乐）。
    public static final String[] TASTE_CLOTH_SUBS = {
            "常买品牌", "价位", "穿衣风格", "尺码身材",
            "天气季节适配", "洗护偏好"};
    public static final String[] TASTE_FOOD_SUBS = {
            "常点店", "爱吃的菜与口味", "常买食材零食",
            "菜系", "消费节奏", "健康饮食"};
    public static final String[] TASTE_HOME_SUBS = {
            "常住区域", "住宿价位与类型", "家居用品",
            "补货周期", "宠物全周期", "身体与健康"};
    public static final String[] TASTE_TRAVEL_SUBS = {
            "常去的地方", "出行方式", "常走路线", "通勤时间",
            "票务偏好", "学习与日常状态"};
    public static final String[] TASTE_FUN_SUBS = {
            "常听", "常玩", "常看", "常用 App",
            "收藏", "手机数码"};

    /** 五大类内置小类（预览细分表）。 */
    public static String[] tasteSubsOf(String domain) {
        if (T_CLOTH.equals(domain)) return TASTE_CLOTH_SUBS;
        if (T_FOOD.equals(domain)) return TASTE_FOOD_SUBS;
        if (T_HOME.equals(domain)) return TASTE_HOME_SUBS;
        if (T_TRAVEL.equals(domain)) {
            return TASTE_TRAVEL_SUBS;
        }
        if (T_FUN.equals(domain)) return TASTE_FUN_SUBS;
        return new String[0];
    }

    private static final String PREFS_CUSTOM_SUBS =
            "flymebobo_custom_subs";
    private static final String KEY_CUSTOM_SUBS = "subs";

    /** 在五大类之下登记一个自补小类；domain 不
     * 是五大类之一、或与内置/已登记小类重复，返
     * 回 false（不开新大类）。 */
    public static boolean registerCustomSub(
            Context ctx, String domain, String sub) {
        if (ctx == null || domain == null || sub == null) {
            return false;
        }
        domain = domain.trim();
        sub = sub.trim();
        if (domain.isEmpty() || sub.isEmpty()) {
            return false;
        }
        boolean okDomain = false;
        for (String d : TASTE_DOMAINS) {
            if (d.equals(domain)) {
                okDomain = true;
                break;
            }
        }
        if (!okDomain) return false;
        for (String s : tasteSubsOf(domain)) {
            if (s.equals(sub)) return false;
        }
        String cur = customSubsRaw(ctx);
        String entry = "taste:" + domain + ":" + sub;
        if ((";" + cur + ";").contains(";" + entry + ";")) {
            return false;
        }
        try {
            android.content.SharedPreferences p =
                    ctx.getSharedPreferences(
                            PREFS_CUSTOM_SUBS,
                            Context.MODE_PRIVATE);
            p.edit().putString(KEY_CUSTOM_SUBS,
                    cur.isEmpty() ? entry
                            : cur + ";" + entry).apply();
            FileLog.i("MemorySub custom sub + " + entry);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 某大类下登记的自补小类（无登记返回空）。 */
    public static String[] customSubsOf(Context ctx,
            String domain) {
        java.util.ArrayList<String> out =
                new java.util.ArrayList<>();
        String raw = customSubsRaw(ctx);
        if (raw.isEmpty()) return new String[0];
        for (String e : raw.split(";")) {
            if (!e.startsWith("taste:")) continue;
            String rest = e.substring(6);
            int i = rest.indexOf(':');
            if (i > 0 && rest.substring(0, i)
                    .equals(domain)) {
                out.add(rest.substring(i + 1));
            }
        }
        return out.toArray(new String[0]);
    }

    /** 五大类内置小类 + 自补小类（展示/记忆本页
     * 用；自补的只追加在所属大类下，绝不另立大
     * 类）。 */
    public static String[] subsOfTaste(Context ctx,
            String domain) {
        String[] base = tasteSubsOf(domain);
        String[] custom = customSubsOf(ctx, domain);
        if (custom.length == 0) return base;
        String[] all = new String[base.length
                + custom.length];
        System.arraycopy(base, 0, all, 0, base.length);
        System.arraycopy(custom, 0, all, base.length,
                custom.length);
        return all;
    }

    private static String customSubsRaw(Context ctx) {
        if (ctx == null) return "";
        try {
            android.content.SharedPreferences p =
                    ctx.getSharedPreferences(
                            PREFS_CUSTOM_SUBS,
                            Context.MODE_PRIVATE);
            String v = p.getString(KEY_CUSTOM_SUBS, "");
            return v == null ? "" : v;
        } catch (Throwable t) {
            return "";
        }
    }

    public static String[] subsOf(String group) {
        if (G_PEOPLE.equals(group)) return PEOPLE_SUBS;
        if (G_HABITS.equals(group)) return HABIT_SUBS;
        if (G_PLACES.equals(group)) return PLACE_SUBS;
        if (G_DAILY.equals(group)) return DAILY_SUBS;
        if (G_TODO.equals(group)) return TODO_SUBS;
        if (G_EXPENSE.equals(group)) return EXPENSE_CHANNELS;
        if (G_INCOME.equals(group)) return INCOME_TYPES;
        return new String[0];
    }

    /** 条目已转正才可被各功能取用（暂定只进面板
     * 即时挂与面板问答卡）。 */
    public static boolean isConfirmed(JSONObject e) {
        if (e == null) return false;
        return !"tentative".equals(e.optString("status", ""));
    }

    /** 文本直接派生（展示侧用：只有标题文本、
     * 没有条目 JSON 时）。 */
    public static String subOfText(String group,
            String text) {
        if (G_PEOPLE.equals(group)) {
            return derivePeopleSub(text, null);
        }
        if (G_HABITS.equals(group)) {
            return deriveHabitSub(text);
        }
        if (G_PLACES.equals(group)) {
            return derivePlaceSub(text, null, null);
        }
        if (G_DAILY.equals(group)) {
            return deriveDailySub(text);
        }
        return "";
    }

    /** 待办标题直接派生（展示侧用）。 */
    public static String todoSubOfText(String title) {
        String hay = title == null ? "" : title;
        if (hay.contains("取件") || hay.contains("快递")
                || hay.contains("驿站")
                || hay.contains("取件码")) {
            return T_PICKUP;
        }
        if (hay.contains("提醒")) return T_REMIND;
        return "";
    }

    /** 待办对象派生（与 todoSubOf(JSONObject) 同
     * 口径，字段版）。 */
    public static String todoSubOfTodo(
            XinyuPeopleTodo.Todo t) {
        if (t == null) return T_UNTIMED;
        if ("tentative".equals(t.status)) {
            return T_TENTATIVE;
        }
        String hay = (t.title == null ? "" : t.title)
                + " "
                + (t.pendingText == null ? ""
                        : t.pendingText);
        if (hay.contains("取件") || hay.contains("快递")
                || hay.contains("驿站")
                || hay.contains("取件码")) {
            return T_PICKUP;
        }
        if (t.title != null && t.title.contains("提醒")
                && t.person != null
                && !t.person.isEmpty()) {
            return T_REMIND;
        }
        if (t.person != null && !t.person.isEmpty()) {
            return T_PERSON;
        }
        if (t.dueAt > 0 || t.remindAt > 0) {
            return T_TIMED;
        }
        return T_UNTIMED;
    }

    /** 条目小类：已存 sub 字段优先（人工改过 / AI
     * 整理补过的值），否则按派生规则现算。 */
    public static String subOf(String group, JSONObject e,
            String homeText, String workText) {
        if (e == null) return "";
        String stored = e.optString("sub", "");
        if (stored != null && !stored.isEmpty()) {
            return stored;
        }
        String text = e.optString("text", "");
        if (G_PEOPLE.equals(group)) {
            return derivePeopleSub(text, e);
        }
        if (G_HABITS.equals(group)) {
            return deriveHabitSub(text);
        }
        if (G_PLACES.equals(group)) {
            return derivePlaceSub(text, homeText, workText);
        }
        if (G_DAILY.equals(group)) {
            return deriveDailySub(text);
        }
        return "";
    }

    // ---- 派生：按人（关系字段 + 来源 + 频次） ----
    public static String derivePeopleSub(String text,
            JSONObject e) {
        String t = text == null ? "" : text;
        String rel = e == null ? ""
                : e.optString("relation", "");
        String src = e == null ? "" : e.optString("src", "");
        int freq = e == null ? 0 : e.optInt("obs", 0);
        if (freq <= 0 && e != null) {
            freq = e.optInt("freq", 0);
        }
        String hay = rel + " " + t + " " + src;
        if (hay.contains("家人") || hay.contains("妈妈")
                || hay.contains("爸爸") || hay.contains("老婆")
                || hay.contains("老公") || hay.contains("父母")
                || hay.contains("孩子") || hay.contains("儿子")
                || hay.contains("女儿")) {
            return P_FAMILY;
        }
        if (hay.contains("同学") || hay.contains("校友")) {
            return P_CLASSMATE;
        }
        if (hay.contains("同事") || hay.contains("合作")
                || hay.contains("客户") || hay.contains("老板")) {
            return P_COWORKER;
        }
        if (hay.contains("外卖") || hay.contains("快递")
                || hay.contains("客服") || hay.contains("房东")
                || hay.contains("物业") || hay.contains("中介")
                || hay.contains("商家") || hay.contains("骑手")) {
            return P_SERVICE;
        }
        if (hay.contains("朋友")) {
            return P_FRIEND;
        }
        // 频次 1 次且无关系标注 → 仅出现过一次的人。
        if (freq <= 1) {
            return P_ONCE;
        }
        return P_FRIEND;
    }

    // ---- 派生：习惯（标题前缀直接定档） ----
    public static String deriveHabitSub(String text) {
        String t = text == null ? "" : text.trim();
        if (t.startsWith("常买")) return H_BUY;
        if (t.startsWith("常点")) return H_ORDER;
        if (t.startsWith("常听")) return H_LISTEN;
        if (t.startsWith("常玩")) return H_PLAY;
        // v1288: 五域替老分类——裸「常用」也算常
        // 用 APP（学习那头写「常用」+名字、不带
        // APP；旧条目不认就进不了五域）。
        if (t.startsWith("常用APP")
                || t.startsWith("常用 App")
                || t.startsWith("常用app")
                || t.startsWith("常用")) return H_APP;
        // v1285: 常看新加（预览批准）。
        if (t.startsWith("常看")) return H_WATCH;
        if (t.contains("电影") || t.contains("电视剧")
                || t.contains("追剧") || t.contains("看剧")) {
            return H_WATCH;
        }
        // 「常去」只记位置那边，不占习惯档。
        if (t.startsWith("常去")) return "";
        if (t.contains("外卖") || t.contains("点餐")) {
            return H_ORDER;
        }
        return "";
    }

    // ---- 派生：位置（地名类型；家/公司只认手动点） ----
    public static String derivePlaceSub(String text,
            String homeText, String workText) {
        String t = text == null ? "" : text.trim();
        if (homeText != null && !homeText.isEmpty()
                && t.contains(homeText)) {
            return L_HOME;
        }
        if (workText != null && !workText.isEmpty()
                && t.contains(workText)) {
            return L_WORK;
        }
        if (t.equals("家") || t.startsWith("家 ·")
                || t.startsWith("家·")) {
            return L_HOME;
        }
        if (t.equals("公司") || t.startsWith("公司 ·")
                || t.startsWith("公司·")) {
            return L_WORK;
        }
        if (t.contains("医院") || t.contains("银行")
                || t.contains("驿站") || t.contains("代收")
                || t.contains("维修") || t.contains("政务")
                || t.contains("快递柜") || t.contains("诊所")) {
            return L_SERVICE;
        }
        if (t.contains("公园") || t.contains("商场")
                || t.contains("健身房") || t.contains("电影院")
                || t.contains("广场") || t.contains("游乐")) {
            return L_LEISURE;
        }
        if (t.contains("餐馆") || t.contains("超市")
                || t.contains("便利店") || t.contains("饭店")
                || t.contains("餐厅") || t.contains("店")) {
            return L_SHOP;
        }
        return L_OTHER;
    }

    // ---- 派生：日常（AI 整理时按内容定；这里是规则先行） ----
    public static String deriveDailySub(String text) {
        String t = text == null ? "" : text;
        if (t.contains("起床") || t.contains("睡觉")
                || t.contains("午休") || t.contains("几点起")
                || t.contains("几点睡") || t.contains("熬夜")
                || t.contains("早睡") || t.contains("晚睡")) {
            return D_SLEEP;
        }
        if (t.contains("吃药") || t.contains("体检")
                || t.contains("喝水") || t.contains("看病")
                || t.contains("挂号") || t.contains("复诊")
                // v1285: 身高体重、衣码鞋码记健康档
                // （日常与身体；衣引用尺码，不另存）。
                || t.contains("身高") || t.contains("体重")
                || t.contains("衣码") || t.contains("鞋码")
                || t.contains("尺码")) {
            return D_HEALTH;
        }
        if (t.contains("通勤") || t.contains("地铁")
                || t.contains("公交") || t.contains("打车")
                || t.contains("开车") || t.contains("坐车")
                || t.contains("路线")) {
            return D_TRIP;
        }
        if (t.contains("跑步") || t.contains("健身")
                || t.contains("运动") || t.contains("瑜伽")
                || t.contains("游泳") || t.contains("散步")) {
            return D_SPORT;
        }
        if (t.contains("吃") || t.contains("饭")
                || t.contains("忌口") || t.contains("口味")
                || t.contains("早餐") || t.contains("午餐")
                || t.contains("晚餐") || t.contains("喝")) {
            return D_FOOD;
        }
        return D_OTHER;
    }

    // ---- 待办小类与优先级 ----
    // 暂定优先；确认后按 取件 > 按人 > 有定时间 >
    // 没定时间；提醒类（标题含「提醒某某」）进提醒档。
    public static String todoSubOf(JSONObject t) {
        if (t == null) return T_UNTIMED;
        if ("tentative".equals(t.optString("status", ""))) {
            return T_TENTATIVE;
        }
        String title = t.optString("title", "");
        String pending = t.optString("pendingText", "");
        String hay = title + " " + pending;
        if (hay.contains("取件") || hay.contains("快递")
                || hay.contains("驿站")
                || hay.contains("取件码")) {
            return T_PICKUP;
        }
        if (title.contains("提醒") && !t.optString("person", "")
                .isEmpty()) {
            return T_REMIND;
        }
        if (title.matches(".*提醒.+做.*")
                || title.matches(".*提醒.+去.*")) {
            return T_REMIND;
        }
        if (!t.optString("person", "").isEmpty()) {
            return T_PERSON;
        }
        if (t.optLong("dueAt", 0) > 0
                || t.optLong("remindAt", 0) > 0) {
            return T_TIMED;
        }
        return T_UNTIMED;
    }

    /** 有定时间的子值：今天 / 本周 / 更晚。 */
    public static String todoTimeSub(long dueAt) {
        if (dueAt <= 0) return "";
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.set(java.util.Calendar.HOUR_OF_DAY, 0);
        c.set(java.util.Calendar.MINUTE, 0);
        c.set(java.util.Calendar.SECOND, 0);
        c.set(java.util.Calendar.MILLISECOND, 0);
        long today0 = c.getTimeInMillis();
        long weekEnd = today0 + 7L * 24 * 3600 * 1000;
        if (dueAt < today0 + 24L * 3600 * 1000) {
            return T_TODAY;
        }
        if (dueAt < weekEnd) return T_WEEK;
        return T_LATER;
    }

    /** 派生优先级（数字越小越先）：暂定 0，取件 1，
     * 按人 2，有定时间 3，没定时间 4，提醒 5。 */
    public static int todoRank(String sub) {
        if (T_TENTATIVE.equals(sub)) return 0;
        if (T_PICKUP.equals(sub)) return 1;
        if (T_PERSON.equals(sub)) return 2;
        if (T_TIMED.equals(sub)) return 3;
        if (T_UNTIMED.equals(sub)) return 4;
        return 5;
    }

    // ---- 支出 / 收入两维派生 ----
    public static String deriveExpenseChannel(String src,
            String shop) {
        String hay = (src == null ? "" : src)
                + " " + (shop == null ? "" : shop);
        if (hay.contains("美团")) return "美团";
        if (hay.contains("微信")) return "微信";
        if (hay.contains("支付宝")) return "支付宝";
        if (hay.contains("银行") || hay.contains("储蓄卡")
                || hay.contains("信用卡")) return "银行卡";
        if (hay.contains("现金")) return "现金";
        if (hay.contains("扫码")) return "线下扫码";
        return "线下扫码";
    }

    public static String deriveExpensePurpose(String text) {
        String t = text == null ? "" : text;
        if (t.contains("房租") || t.contains("水电")
                || t.contains("物业") || t.contains("房贷")) {
            return "住房";
        }
        if (t.contains("外卖") || t.contains("餐")
                || t.contains("饭") || t.contains("奶茶")
                || t.contains("超市") && t.contains("吃")) {
            return "餐饮";
        }
        if (t.contains("打车") || t.contains("地铁")
                || t.contains("公交") || t.contains("机票")
                || t.contains("火车票") || t.contains("加油")) {
            return "出行";
        }
        if (t.contains("医院") || t.contains("药")
                || t.contains("体检") || t.contains("挂号")) {
            return "医疗";
        }
        if (t.contains("电影") || t.contains("游戏")
                || t.contains("演出") || t.contains("会员")
                && t.contains("视频")) {
            return "娱乐";
        }
        if (t.contains("购物") || t.contains("淘宝")
                || t.contains("京东") || t.contains("拼多多")
                || t.contains("买")) {
            return "购物";
        }
        if (t.contains("话费") || t.contains("宽带")
                || t.contains("日用") || t.contains("生活")) {
            return "生活";
        }
        return "其他";
    }

    /** 支出周期字段：每月固定（房租/水电/会员订阅）
     * 还是一次性。 */
    public static String deriveExpensePeriod(String text) {
        String t = text == null ? "" : text;
        if (t.contains("房租") || t.contains("水电")
                || t.contains("物业费") || t.contains("会员")
                || t.contains("订阅") || t.contains("话费")) {
            return EXP_PERIOD_FIXED;
        }
        return EXP_PERIOD_ONCE;
    }

    public static String deriveIncomeType(String text) {
        String t = text == null ? "" : text;
        if (t.contains("工资") || t.contains("薪资")) {
            return "工资";
        }
        if (t.contains("奖金")) return "奖金";
        if (t.contains("补贴")) return "补贴";
        if (t.contains("报销")) return "报销";
        if (t.contains("退款")) return "退款";
        if (t.contains("转账")) return "转账进账";
        return "其他收入";
    }

    public static String deriveIncomeChannel(String src) {
        String s = src == null ? "" : src;
        if (s.contains("微信")) return "微信";
        if (s.contains("支付宝")) return "支付宝";
        if (s.contains("现金")) return "现金";
        return "银行卡";
    }

    // ---- 取用口径：语音小类读哪些记忆小类 ----
    // 与发声类分析 §十、细化方案「各功能取用口径」
    // §1 同步。只认已转正条目由调用方先筛（见
    // promptTextFor）；这里只判小类归属。
    public static boolean readsSub(String clsId,
            String group, String sub) {
        if (clsId == null || group == null || sub == null) {
            return false;
        }
        if ("scene".equals(clsId)) {
            if (G_PEOPLE.equals(group)) {
                return P_FAMILY.equals(sub);
            }
            if (G_DAILY.equals(group)) {
                return D_SLEEP.equals(sub) || D_FOOD.equals(sub)
                        || D_SPORT.equals(sub)
                        || D_TRIP.equals(sub);
            }
            if (G_HABITS.equals(group)) {
                return H_ORDER.equals(sub)
                        || H_LISTEN.equals(sub)
                        || H_PLAY.equals(sub);
            }
            if (G_PLACES.equals(group)) {
                return L_HOME.equals(sub) || L_WORK.equals(sub)
                        || L_SHOP.equals(sub)
                        || L_LEISURE.equals(sub);
            }
            return false;
        }
        if ("chat".equals(clsId)) {
            if (G_PEOPLE.equals(group)) {
                return !P_ONCE.equals(sub)
                        && !P_SERVICE.equals(sub);
            }
            if (G_DAILY.equals(group)) {
                return !D_OTHER.equals(sub);
            }
            if (G_HABITS.equals(group)) return true;
            if (G_PLACES.equals(group)) {
                return L_SHOP.equals(sub)
                        || L_LEISURE.equals(sub);
            }
            return false;
        }
        if ("morning".equals(clsId)) {
            if (G_DAILY.equals(group)) {
                return !D_OTHER.equals(sub);
            }
            if (G_TODO.equals(group)) {
                return T_TIMED.equals(sub)
                        || T_PICKUP.equals(sub);
            }
            if (G_PLACES.equals(group)) {
                return L_WORK.equals(sub);
            }
            if (G_PEOPLE.equals(group)) {
                return P_FAMILY.equals(sub);
            }
            if (G_HABITS.equals(group)) {
                return H_ORDER.equals(sub);
            }
            return false;
        }
        if ("home".equals(clsId)) {
            if (G_PLACES.equals(group)) {
                return L_HOME.equals(sub);
            }
            if (G_PEOPLE.equals(group)) {
                return P_FAMILY.equals(sub);
            }
            if (G_DAILY.equals(group)) {
                return D_SLEEP.equals(sub)
                        || D_FOOD.equals(sub);
            }
            if (G_HABITS.equals(group)) {
                return H_ORDER.equals(sub)
                        || H_LISTEN.equals(sub);
            }
            return false;
        }
        if ("patrol".equals(clsId)) {
            if (G_DAILY.equals(group)) {
                return D_SLEEP.equals(sub);
            }
            if (G_HABITS.equals(group)) {
                return H_ORDER.equals(sub)
                        || H_LISTEN.equals(sub);
            }
            if (G_PLACES.equals(group)) {
                return L_HOME.equals(sub);
            }
            return false;
        }
        if ("offwork".equals(clsId)) {
            if (G_PLACES.equals(group)) {
                return L_WORK.equals(sub);
            }
            if (G_DAILY.equals(group)) {
                return D_TRIP.equals(sub)
                        || D_FOOD.equals(sub);
            }
            if (G_HABITS.equals(group)) {
                return H_ORDER.equals(sub)
                        || H_LISTEN.equals(sub);
            }
            if (G_PEOPLE.equals(group)) {
                return P_FAMILY.equals(sub);
            }
            return false;
        }
        if ("weather".equals(clsId)) {
            if (G_PLACES.equals(group)) {
                return L_HOME.equals(sub) || L_WORK.equals(sub)
                        || L_SHOP.equals(sub);
            }
            if (G_DAILY.equals(group)) {
                return D_TRIP.equals(sub);
            }
            return false;
        }
        if ("summary".equals(clsId)) {
            if (G_PEOPLE.equals(group)) return true;
            if (G_PLACES.equals(group)) {
                return L_HOME.equals(sub) || L_WORK.equals(sub);
            }
            if (G_TODO.equals(group)) {
                return T_PICKUP.equals(sub);
            }
            return false;
        }
        if ("todoai".equals(clsId)) {
            if (G_TODO.equals(group)) return true;
            if (G_PLACES.equals(group)) {
                return L_SERVICE.equals(sub);
            }
            if (G_PEOPLE.equals(group)) return true;
            return false;
        }
        // v1254: 10 条新功能场景读口径（方案 §四.2／
        // §四.3，只判小类归属，只认已转正由调用方
        // 先筛）。「位置·常去的地方」在现行六档
        // 树里是三档并集：常去的店／常去的服务点／
        // 常去的休闲地（四点分类口径冲突待 wei 裁
        // 定，见交付说明；若裁成四档，这里收成
        // 一档）。支出／收入组按组放行（subOf 不
        // 派生这两组，渠道／日期在条目文本里，金额
        // 靠 stripMoney 在 promptTextFor 再剥一遍）。
        if ("listen".equals(clsId)) {
            if (G_HABITS.equals(group)) {
                return H_LISTEN.equals(sub);
            }
            return false;
        }
        // v1329: 追剧推荐读习惯·常看（与 listen
        // 听歌同形）。
        if ("watch".equals(clsId)) {
            if (G_HABITS.equals(group)) {
                return H_WATCH.equals(sub);
            }
            return false;
        }
        if ("restock".equals(clsId)) {
            if (G_HABITS.equals(group)) {
                return H_BUY.equals(sub);
            }
            if (G_EXPENSE.equals(group)) return true;
            return false;
        }
        if ("go-work".equals(clsId)) {
            if (G_DAILY.equals(group)) {
                return D_TRIP.equals(sub);
            }
            if (G_PLACES.equals(group)) {
                return L_WORK.equals(sub);
            }
            return false;
        }
        if ("meds".equals(clsId)) {
            if (G_DAILY.equals(group)) {
                return D_HEALTH.equals(sub);
            }
            return false;
        }
        if ("weekend".equals(clsId)) {
            if (G_HABITS.equals(group)) {
                return H_PLAY.equals(sub);
            }
            if (G_PLACES.equals(group)) {
                return L_SHOP.equals(sub)
                        || L_SERVICE.equals(sub)
                        || L_LEISURE.equals(sub);
            }
            return false;
        }
        if ("payday".equals(clsId)) {
            if (G_INCOME.equals(group)) return true;
            return false;
        }
        if ("shop-arrive".equals(clsId)) {
            if (G_PEOPLE.equals(group)) {
                return P_SERVICE.equals(sub);
            }
            if (G_PLACES.equals(group)) {
                return L_SHOP.equals(sub)
                        || L_SERVICE.equals(sub)
                        || L_LEISURE.equals(sub);
            }
            return false;
        }
        if ("sit-long".equals(clsId)) {
            if (G_DAILY.equals(group)) {
                return D_SLEEP.equals(sub);
            }
            if (G_HABITS.equals(group)) {
                return H_PLAY.equals(sub);
            }
            return false;
        }
        if ("shop-visit".equals(clsId)) {
            if (G_PLACES.equals(group)) {
                return L_SHOP.equals(sub)
                        || L_SERVICE.equals(sub)
                        || L_LEISURE.equals(sub);
            }
            if (G_HABITS.equals(group)) {
                return H_BUY.equals(sub)
                        || H_ORDER.equals(sub);
            }
            return false;
        }
        if ("relay".equals(clsId)) {
            if (G_PEOPLE.equals(group)) return true;
            if (G_TODO.equals(group)) {
                return T_REMIND.equals(sub);
            }
            return false;
        }
        return false;
    }

    /** 给某语音小类拼素材文本：只认已转正条目，
     * 只取该小类读的记忆小类；金额不进语音（条目
     * 本来就不带金额，这里再剥一遍 ¥/元数字）；
     * 位置只读地名（条目文本本身就是地名，不读
     * 坐标）。空记忆返回空串。
     * v1254: 遍历组扩为七组（加 todo／expense／
     * income，标签「记住的待办」「记住的支出」
     * 「记住的收入」）——② 补货（支出）、⑥ 发薪
     * （收入）、⑩ 复述（待办）的素材才能进来；
     * 一律走 readsSub 过滤，支出／收入条目先过
     * stripMoney（金额从取数口拦住）。附带影响
     * （方案已明示）：摘要开始读到待办·取件条
     * 目，todoai 读全部待办组——均为 readsSub
     * 既有设计口径。 */
    public static String promptTextFor(JSONObject mem,
            String clsId, String homeText, String workText) {
        if (mem == null || clsId == null) return "";
        StringBuilder sb = new StringBuilder();
        String[] groups = {G_PEOPLE, G_HABITS, G_PLACES,
                G_DAILY, G_TODO, G_EXPENSE, G_INCOME};
        String[] labels = {"记住的人", "记住的习惯",
                "记住的位置", "记住的日常", "记住的待办",
                "记住的支出", "记住的收入"};
        for (int g = 0; g < groups.length; g++) {
            JSONArray a = mem.optJSONArray(groups[g]);
            if (a == null || a.length() == 0) continue;
            StringBuilder part = new StringBuilder();
            for (int i = 0; i < a.length(); i++) {
                JSONObject e = a.optJSONObject(i);
                if (e == null || !isConfirmed(e)) continue;
                String sub = subOf(groups[g], e, homeText,
                        workText);
                if (!readsSub(clsId, groups[g], sub)) {
                    continue;
                }
                String text = stripMoney(e.optString("text", ""));
                if (text.isEmpty()) continue;
                part.append("- ").append(text);
                // v1254: 支出／收入／待办组 subOf 不
                // 派生（无存量 sub 时返回 ""），不
                // 贴空括号。
                if (!sub.isEmpty()) {
                    part.append("（").append(sub)
                            .append("）");
                }
                part.append("\n");
            }
            if (part.length() > 0) {
                sb.append(labels[g]).append("：\n")
                        .append(part);
            }
        }
        return sb.toString().trim();
    }

    /** 剥金额写法（防万一有金额混进语音素材）。 */
    public static String stripMoney(String s) {
        if (s == null) return "";
        return s.replaceAll(
                "[¥￥]\\s*[0-9][0-9,.]*|[0-9][0-9,.]*\\s*元",
                "").trim();
    }

    /** 待办按人与按人记事页共用同一份人清单——只
     * 读共用，不改按人记事深化代码：唯一来源就是
     * XinyuPeopleTodo.people()，这里只做转发。 */
    public static XinyuPeopleTodo.PeopleView sharedPeople(
            Context ctx) {
        return XinyuPeopleTodo.people(ctx);
    }
}
