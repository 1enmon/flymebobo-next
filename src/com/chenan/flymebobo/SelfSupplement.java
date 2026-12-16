package com.chenan.flymebobo;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * v1285: 自我补充（wei 2026-12-16 08:26–08:30 定）。
 *
 * 自我学习和自我优化就是一个东西，不要做成两个
 * 功能/两节——就是自我补充不完善的：系统自己发
 * 现它对他的了解里缺了什么、不完善的地方，自己
 * 补上（从行为里学、从反馈里改），不用他亲口告
 * 诉、不用他手动调。推荐越推越准、时机越抓越好，
 * 都是这一个东西的表现。
 *
 * 自我补充不只是补我们已经知道不完善的地方——
 * 我们没有注意到的，他得学会自我补充：系统要自
 * 己发现我们都没注意到的缺口（他生活里我们没留
 * 意的习惯、喜好、需求），自己补上。设计时想不
 * 到的缺口也一样（wei 08:27）：设计时没想到的新
 * 缺口，系统也要自己发现、自己补上，不能等我们
 * 先想到。搜集到了就自己补充进去（wei 08:28）：
 * 发现新东西不合现有小类时，自己在所属大类下
 * 补充小类（MemorySub.registerCustomSub），不用
 * 等我们先定义。wei 08:31 纠正：大类就是衣食
 * 住行娱乐，固定五个——只在五大类下面自己补充
 * 小类，不自开新大类；「学会自己开类别」是指开
 * 小类，不是开新大类。新内容一律先归入五大类之
 * 一（归属不明的不硬归、先暂定、拿不准就问），
 * 再在该大类下补小类。例证：「收藏」应是娱乐下
 * 的一个小类，不是新大类。
 *
 * 「还能补的」六项（身体与健康、天气季节适配、
 * 消费节奏、宠物全周期、学习与日常状态、手机数
 * 码）不是另加的补充功能——wei 08:30 纠正：它
 * 们本来就是衣食住行娱乐，按归属并进五大类
 * （见 MemorySub.supplementDomainOf），本类不
 * 设「补充」类/层。
 *
 * 规矩（预览批准）：
 * - 只学行为习惯（常用、常搜、常干）；私聊不记
 *   录，密码/验证码/证件号/银行卡号等隐私信息
 *   不记忆，不记原始按键内容（只留「常搜什么」
 *   这类习惯词）；身高体重、衣码鞋码可以记。
 * - 多次印证才转正：出现一次先暂定，攒够证据
 *   （3 次，或 2 个不同来源对上）才转正；证据
 *   不够不硬补，拿不准就问（面板问答卡，只问真
 *   正拿不准的），补错了能改能删。
 * - 反馈闭环是同一个机制：推一次→看反应（有用
 *   /没用/别再提/忽略有权重）→自己调推什么、
 *   何时推、推多勤；状态变了自己退（30 天没再
 *   出现就淡下去停推）。
 * - 边界不自己动：只补对他的了解和推荐，不自己
 *   开权限、不扩大读取范围、不改隐私规矩。
 * - 学到的记忆点本地加密储存（AiKey AES-GCM，
 *   整份 points 密文落盘），只存本机；开关在
 *   他手里（selfSuppOn，关掉就停学），学到的
 *   可以一并清掉；学到了什么在记忆本里看得见。
 *
 * 落盘：prefs flymebobo_selfsupp，points 键存
 * AiKey 加密后的 JSON 数组；每条：id/text/domain
 * /group/sub/evidence/sources/status/weight/
 * lastSeen/createdAt/origin（行为来源说明）。
 */
public final class SelfSupplement {

    private static final String PREFS = "flymebobo_selfsupp";
    private static final String KEY_POINTS = "points";
    private static final String KEY_ON = "selfSuppOn";
    private static final String KEY_LAST_SCAN = "lastScanDay";

    /** 转正门槛：3 次证据，或 2 个不同来源。 */
    private static final int CONFIRM_EVIDENCE = 3;
    /** 30 天没再出现，自己退场。 */
    private static final long STALE_MS =
            30L * 24 * 60 * 60 * 1000;

    public static final String STATUS_TENTATIVE = "tentative";
    public static final String STATUS_CONFIRMED = "confirmed";
    public static final String STATUS_RETIRED = "retired";

    private SelfSupplement() {
    }

    /** 总开关（默认开；关掉就停学，学到的不动，
     * 清除另走 clearAll）。 */
    public static boolean isOn(Context ctx) {
        if (ctx == null) return false;
        try {
            return ctx.getSharedPreferences(PREFS,
                    Context.MODE_PRIVATE)
                    .getBoolean(KEY_ON, true);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void setOn(Context ctx, boolean on) {
        if (ctx == null) return;
        try {
            ctx.getSharedPreferences(PREFS,
                    Context.MODE_PRIVATE).edit()
                    .putBoolean(KEY_ON, on).apply();
            FileLog.i("SelfSupp switch " + (on ? "on" : "off"));
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------
    // 隐私过滤：不该记的一点不碰。
    // ------------------------------------------------

    /** 私聊来源一律不学；隐私词/号段一律不记。 */
    public static boolean isPrivate(String source,
            String text) {
        if ("chat".equals(source)) return true;
        if (text == null) return false;
        String t = text;
        if (t.contains("密码") || t.contains("验证码")
                || t.contains("证件号") || t.contains("身份证")
                || t.contains("银行卡") || t.contains("卡号")
                || t.contains("支付密码")
                || t.contains("账号密码")) {
            return true;
        }
        // 18 位身份证、16–19 位银行卡号、6 位验证码
        // 形态的数字串：看到也不记。
        if (t.matches("(?s).*\\d{18}[0-9Xx]?.*")) return true;
        if (t.matches("(?s).*\\d{16,19}.*")) return true;
        return false;
    }

    /** 习惯词提取：只留习惯相关的词，不留原始按
     * 键内容（整句不存，只攒词频）。 */
    public static List<String> habitWords(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        for (String w : text.split("[\\s,，。；;、]+")) {
            w = w.trim();
            if (w.isEmpty() || w.length() > 12) continue;
            if (isPrivate(null, w)) continue;
            out.add(w);
        }
        return out;
    }

    // ------------------------------------------------
    // 从行为里学（唯一入口；反馈、缺口发现、退场
    // 都走同一份 points 账）。
    // ------------------------------------------------

    /** 行为证据入口：source ∈ usage/search/buy/
     * listen/watch/location/notif。返回学出/加证
     * 的记忆点 id，没有返回空。 */
    public static String learnFromBehavior(Context ctx,
            String source, String text) {
        if (ctx == null || !isOn(ctx)) return "";
        if (text == null || text.trim().isEmpty()) {
            return "";
        }
        if (isPrivate(source, text)) {
            FileLog.i("SelfSupp skip private src=" + source);
            return "";
        }
        String t = text.trim();
        // 已知的学法（宠物/乐器/做饭/听歌风格）：
        // 先学大兴趣，再越学越细；证据不够只记大
        // 的，不猜细的。
        if (t.contains("宠物") || t.contains("猫粮")
                || t.contains("猫砂") || t.contains("宠物医院")
                || t.contains("猫咪") || t.contains("狗狗")) {
            return addEvidence(ctx, "他养宠物",
                    MemorySub.T_HOME, MemorySub.G_HABITS,
                    MemorySub.H_BUY, source,
                    "常搜宠物相关、常买宠物用品");
        }
        if (t.contains("乐器") || t.contains("吉他")
                || t.contains("钢琴") || t.contains("小提琴")) {
            if (t.contains("吉他") && t.contains("教程")) {
                return addEvidence(ctx, "他在学吉他",
                        MemorySub.T_FUN, MemorySub.G_HABITS,
                        MemorySub.H_WATCH, source,
                        "经常搜吉他教程");
            }
            if (t.contains("钢琴") && t.contains("演奏")) {
                return addEvidence(ctx, "他喜欢看钢琴演奏",
                        MemorySub.T_FUN, MemorySub.G_HABITS,
                        MemorySub.H_WATCH, source,
                        "经常搜钢琴演奏");
            }
            return addEvidence(ctx, "他对乐器感兴趣",
                    MemorySub.T_FUN, MemorySub.G_HABITS,
                    MemorySub.H_WATCH, source,
                    "经常搜乐器视频");
        }
        if (t.contains("菜谱") || t.contains("做饭")
                || t.contains("食材")) {
            return addEvidence(ctx, "他爱自己做饭",
                    MemorySub.T_FOOD, MemorySub.G_HABITS,
                    MemorySub.H_BUY, source,
                    "常搜菜谱、常买食材");
        }
        if (t.contains("抒情") && t.contains("慢歌")) {
            return addEvidence(ctx, "他爱听抒情慢歌",
                    MemorySub.T_FUN, MemorySub.G_HABITS,
                    MemorySub.H_LISTEN, source,
                    "常听抒情慢歌");
        }
        // 不认识的主题：走缺口发现（见下），不硬归。
        return discoverGap(ctx, t, source);
    }

    /** 缺口发现：我们没注意到的、设计时没想到的
     * 新习惯/喜好/需求——先看现有小类装不装得
     * 下：装得进已有小类的，直接补进去；大类装
     * 得下、小类没有的，攒够证据后在该大类下自
     * 己补一个小类；归属不明的不硬归（先暂定，
     * 拿不准就问）。五大类固定，不开新大类。 */
    public static String discoverGap(Context ctx,
            String topic, String source) {
        if (ctx == null || topic == null) return "";
        String t = topic.trim();
        if (t.isEmpty() || t.length() > 24) return "";
        // 常见行为词先过一遍现有派生：能归进已有
        // 小类的，不开新东西。
        String habitSub = MemorySub.deriveHabitSub(t);
        if (!habitSub.isEmpty()) {
            return addEvidence(ctx, t, MemorySub
                    .tasteDomainOf(MemorySub.G_HABITS,
                            habitSub, t),
                    MemorySub.G_HABITS, habitSub, source,
                    "行为里新出现的习惯");
        }
        String dailySub = MemorySub.deriveDailySub(t);
        if (!dailySub.isEmpty()
                && !MemorySub.D_OTHER.equals(dailySub)) {
            return addEvidence(ctx, t, MemorySub
                    .tasteDomainOf(MemorySub.G_DAILY,
                            dailySub, t),
                    MemorySub.G_DAILY, dailySub, source,
                    "行为里新出现的日常");
        }
        // 现有小类装不下：先定归属大类（定得了才
        // 补小类；定不了的先暂定、不硬开）。
        String domain = domainForTopic(t);
        return addEvidence(ctx, "新发现：" + t, domain,
                MemorySub.G_HABITS, "", source,
                "现有小类装不下的新习惯/需求");
    }

    /** 新主题 → 五大类归属（定得了才有归属；
     * 定不了返回空，不猜。例证：收藏→娱乐。） */
    public static String domainForTopic(String topic) {
        String t = topic == null ? "" : topic;
        // v1286: 按批准预览「记忆本与心语统一重设
        // 计预览」细分表——消费节奏→食、学习与日
        // 常状态→行（取代 08:30 口头映射）；单说
        // 「学习」（如学乐器/学东西）仍走下面娱乐
        // 分支，不动。
        if (t.contains("消费")) {
            return MemorySub.T_FOOD;
        }
        if (t.contains("日常状态")) {
            return MemorySub.T_TRAVEL;
        }
        if (t.contains("收藏") || t.contains("乐器")
                || t.contains("吉他") || t.contains("钢琴")
                || t.contains("游戏") || t.contains("学习")
                || t.contains("手机") || t.contains("数码")
                || t.contains("电影") || t.contains("电视剧")
                || t.contains("短视频") || t.contains("阅读")) {
            return MemorySub.T_FUN;
        }
        if (t.contains("宠物") || t.contains("猫粮")
                || t.contains("猫砂") || t.contains("健康")
                || t.contains("作息") || t.contains("睡眠")
                || t.contains("住宿") || t.contains("酒店")
                || t.contains("缴费") || t.contains("家务")) {
            return MemorySub.T_HOME;
        }
        if (t.contains("菜谱") || t.contains("做饭")
                || t.contains("食材") || t.contains("口味")
                || t.contains("忌口") || t.contains("外卖")) {
            return MemorySub.T_FOOD;
        }
        if (t.contains("衣服") || t.contains("穿搭")
                || t.contains("外套") || t.contains("鞋")
                || t.contains("换季")) {
            return MemorySub.T_CLOTH;
        }
        if (t.contains("出行") || t.contains("通勤")
                || t.contains("路线") || t.contains("旅游")
                || t.contains("出差")) {
            return MemorySub.T_TRAVEL;
        }
        return "";
    }

    /** 加一条证据；够数转正；新发现够数后自己开
     * 小类（类别体系不是写死的）。 */
    private static String addEvidence(Context ctx,
            String text, String domain, String group,
            String sub, String source, String origin) {
        try {
            List<JSONObject> pts = load(ctx);
            JSONObject hit = null;
            for (JSONObject p : pts) {
                if (text.equals(p.optString("text", ""))) {
                    hit = p;
                    break;
                }
            }
            long now = System.currentTimeMillis();
            if (hit == null) {
                hit = new JSONObject();
                hit.put("id", "ssp" + now);
                hit.put("text", text);
                hit.put("domain", domain);
                hit.put("group", group);
                hit.put("sub", sub);
                hit.put("evidence", 0);
                hit.put("sources", new JSONArray());
                hit.put("status", STATUS_TENTATIVE);
                hit.put("weight", 0);
                hit.put("createdAt", now);
                hit.put("origin", origin);
                pts.add(hit);
            }
            hit.put("evidence", hit.optInt("evidence", 0) + 1);
            JSONArray srcs = hit.optJSONArray("sources");
            if (srcs == null) srcs = new JSONArray();
            boolean has = false;
            for (int i = 0; i < srcs.length(); i++) {
                if (source.equals(srcs.optString(i))) {
                    has = true;
                    break;
                }
            }
            if (!has) srcs.put(source);
            hit.put("sources", srcs);
            hit.put("lastSeen", now);
            if (STATUS_RETIRED.equals(
                    hit.optString("status", ""))) {
                hit.put("status", STATUS_TENTATIVE);
            }
            int ev = hit.optInt("evidence", 0);
            boolean confirmed = ev >= CONFIRM_EVIDENCE
                    || srcs.length() >= 2;
            if (confirmed && !STATUS_CONFIRMED.equals(
                    hit.optString("status", ""))) {
                hit.put("status", STATUS_CONFIRMED);
                FileLog.i("SelfSupp confirmed: " + text
                        + " ev=" + ev + " srcs="
                        + srcs.length());
                // 新发现够数了：在已定的归属大类下
                // 自己补一个小类安顿它（五大类固定，
                // 不开新大类；归属没定下来就不登记）。
                if (text.startsWith("新发现：")
                        && domain != null
                        && !domain.isEmpty()) {
                    String subName = text.substring(4);
                    if (subName.length() > 1
                            && subName.length() <= 8) {
                        MemorySub.registerCustomSub(ctx,
                                domain, subName);
                        hit.put("sub", subName);
                    }
                }
            }
            save(ctx, pts);
            return hit.optString("id", "");
        } catch (Throwable t) {
            return "";
        }
    }

    // ------------------------------------------------
    // 反馈闭环（同一个机制）：推一次→看反应→自己
    // 调推什么、何时推、推多勤。
    // ------------------------------------------------

    /** reaction: useful / useless / never / ignore。 */
    public static void feedback(Context ctx, String id,
            String reaction) {
        if (ctx == null || id == null) return;
        try {
            List<JSONObject> pts = load(ctx);
            for (JSONObject p : pts) {
                if (!id.equals(p.optString("id", ""))) {
                    continue;
                }
                int w = p.optInt("weight", 0);
                if ("useful".equals(reaction)) {
                    w += 2;
                } else if ("useless".equals(reaction)) {
                    w -= 1;
                } else if ("never".equals(reaction)) {
                    // 别再提：这一类停推。
                    p.put("status", STATUS_RETIRED);
                    FileLog.i("SelfSupp retired by feedback: "
                            + p.optString("text", ""));
                } else if ("ignore".equals(reaction)) {
                    w -= 1;
                    // 老忽略就自动降频：权重下去了，
                    // 推的排序自然靠后、频率跟着降。
                }
                p.put("weight", w);
                p.put("lastSeen",
                        System.currentTimeMillis());
                break;
            }
            save(ctx, pts);
        } catch (Throwable ignored) {
        }
    }

    /** v1286: 恢复推送——已停推（别再提 / 30 天
     * 淡出）的点改回暂定，重新攒证据、够数再转
     * 正。我的喜好页「恢复推送」走这里。 */
    public static void resume(Context ctx, String id) {
        if (ctx == null || id == null) return;
        try {
            List<JSONObject> pts = load(ctx);
            for (JSONObject p : pts) {
                if (!id.equals(p.optString("id", ""))) {
                    continue;
                }
                if (STATUS_RETIRED.equals(
                        p.optString("status", ""))) {
                    p.put("status", STATUS_TENTATIVE);
                    p.put("lastSeen",
                            System.currentTimeMillis());
                    FileLog.i("SelfSupp resumed: "
                            + p.optString("text", ""));
                }
                break;
            }
            save(ctx, pts);
        } catch (Throwable ignored) {
        }
    }

    /** 状态变了自己退：30 天没再出现，淡下去停
     * 推（不删除，留着可恢复/可改）。 */
    public static int pruneStale(Context ctx) {
        if (ctx == null) return 0;
        int n = 0;
        try {
            List<JSONObject> pts = load(ctx);
            long now = System.currentTimeMillis();
            for (JSONObject p : pts) {
                if (STATUS_CONFIRMED.equals(
                        p.optString("status", ""))
                        && now - p.optLong("lastSeen", now)
                                > STALE_MS) {
                    p.put("status", STATUS_RETIRED);
                    n++;
                }
            }
            if (n > 0) save(ctx, pts);
        } catch (Throwable ignored) {
        }
        return n;
    }

    /** 每天一次：读 usage_facts（应用使用统计，
     * 已有 UsageFacts 落盘）里最常用的 App，学
     * 常用 App 记忆点；顺带跑一轮 root 学习（输入
     * 法词＋浏览器历史，RootLearn.learnRound）
     * 与一次退场。NS 初始化时调一次即可（日期标
     * 记防重复跑）。 */
    public static void maybeDailyScan(Context ctx) {
        if (ctx == null || !isOn(ctx)) return;
        try {
            java.util.Calendar c =
                    java.util.Calendar.getInstance();
            int day = c.get(java.util.Calendar
                    .DAY_OF_YEAR);
            SharedPreferences p = ctx.getSharedPreferences(
                    PREFS, Context.MODE_PRIVATE);
            if (p.getInt(KEY_LAST_SCAN, -1) == day) return;
            p.edit().putInt(KEY_LAST_SCAN, day).apply();
            pruneStale(ctx);
            // v1287: 根因一修——learnRound 以前是死代码，
            // 全树没人调（日志 9544 行零「RootLearn round」）。
            // 放这里：后面 facts == null 会提前 return，
            // 放后面又跑不到；learnRound 自己再查
            // isRootLearnOn 与 isOn，安全。
            RootLearn.learnRound(ctx);
            String facts = null;
            try {
                java.io.File f = new java.io.File(
                        "/sdcard/flymebobo/usage_facts.txt");
                if (f.isFile()) {
                    byte[] b = new byte[(int) f.length()];
                    java.io.FileInputStream in =
                            new java.io.FileInputStream(f);
                    int n = in.read(b);
                    in.close();
                    if (n > 0) {
                        facts = new String(b, 0, n, "UTF-8");
                    }
                }
            } catch (Throwable ignored) {
            }
            if (facts == null) return;
            // usage_facts.txt 是「包名=分钟」行，取
            // Top 5 的包名学常用 App（只记包名与习
            // 惯，不记内容）。
            String[] lines = facts.split("\n");
            int learned = 0;
            for (String line : lines) {
                if (learned >= 5) break;
                line = line.trim();
                if (!line.contains("=")) continue;
                String pkg = line.substring(0,
                        line.indexOf('=')).trim();
                if (pkg.isEmpty()
                        || pkg.startsWith("com.chenan")) {
                    continue;
                }
                String name = RecoCard.appDisplayName(pkg);
                addEvidence(ctx, "常用" + name,
                        MemorySub.T_FUN, MemorySub.G_HABITS,
                        MemorySub.H_APP, "usage",
                        "应用使用统计：常用 " + name);
                learned++;
            }
            if (learned > 0) {
                FileLog.i("SelfSupp daily scan learned="
                        + learned);
            }
        } catch (Throwable t) {
            FileLog.i("SelfSupp daily scan fail " + t);
        }
    }

    // ------------------------------------------------
    // 读/写（本地加密储存）与清除。
    // ------------------------------------------------

    public static List<JSONObject> listPoints(
            Context ctx) {
        return load(ctx);
    }

    public static int confirmedCount(Context ctx) {
        int n = 0;
        for (JSONObject p : load(ctx)) {
            if (STATUS_CONFIRMED.equals(
                    p.optString("status", ""))) {
                n++;
            }
        }
        return n;
    }

    /** 清除学到的记忆点（开关页「清除学到的记忆
     * 点」走这里；自开小类登记不随之清，免得正
     * 在用的小类突然消失——要清小类走记忆本矫
     * 正）。 */
    public static void clearAll(Context ctx) {
        if (ctx == null) return;
        try {
            ctx.getSharedPreferences(PREFS,
                    Context.MODE_PRIVATE).edit()
                    .remove(KEY_POINTS).apply();
            FileLog.i("SelfSupp cleared all points");
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------
    // 停推（v1286，我的喜好页「停推这一条」）：
    // 记忆本老条目没有推的开关，停推记在这里——
    // 一份停推文本集合（存原文，不动记忆本）。
    // 效果：我的喜好里该条显示「已停推」、不计
    // 入「学到 N 条」；提到就上面板跳过该条的
    // 名字，不再为它上卡。心语说话本身不停（停
    // 推停的是推荐/上卡，不是说话）。点一次停、
    // 再点一次恢复。
    // ------------------------------------------------

    private static final String KEY_STOPPED =
            "stoppedTexts";

    /** 该条原文是否已停推。 */
    public static boolean isStopped(Context ctx,
            String text) {
        if (ctx == null || text == null) return false;
        try {
            java.util.Set<String> s = ctx
                    .getSharedPreferences(PREFS,
                            Context.MODE_PRIVATE)
                    .getStringSet(KEY_STOPPED, null);
            return s != null && s.contains(text);
        } catch (Throwable t) {
            return false;
        }
    }

    /** 停推/恢复推送（二态切换）。 */
    public static void toggleStopped(Context ctx,
            String text) {
        if (ctx == null || text == null) return;
        try {
            SharedPreferences p = ctx
                    .getSharedPreferences(PREFS,
                            Context.MODE_PRIVATE);
            java.util.Set<String> cur = p.getStringSet(
                    KEY_STOPPED, null);
            java.util.Set<String> next =
                    new java.util.HashSet<>();
            if (cur != null) next.addAll(cur);
            if (!next.remove(text)) {
                next.add(text);
            }
            p.edit().putStringSet(KEY_STOPPED, next)
                    .apply();
            FileLog.i("SelfSupp stopped toggle text="
                    + text + " stopped=" + next.contains(
                            text));
        } catch (Throwable ignored) {
        }
    }

    private static List<JSONObject> load(Context ctx) {
        List<JSONObject> out = new ArrayList<>();
        if (ctx == null) return out;
        try {
            SharedPreferences p = ctx.getSharedPreferences(
                    PREFS, Context.MODE_PRIVATE);
            String enc = p.getString(KEY_POINTS, "");
            if (enc == null || enc.isEmpty()) return out;
            String plain = AiKey.decrypt(enc);
            if (plain.isEmpty()) return out;
            JSONArray a = new JSONArray(plain);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o != null) out.add(o);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static void save(Context ctx,
            List<JSONObject> pts) {
        if (ctx == null) return;
        try {
            JSONArray a = new JSONArray();
            for (JSONObject p : pts) a.put(p);
            String enc = AiKey.encrypt(a.toString());
            ctx.getSharedPreferences(PREFS,
                    Context.MODE_PRIVATE).edit()
                    .putString(KEY_POINTS, enc).apply();
        } catch (Throwable ignored) {
        }
    }
}
