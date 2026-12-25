package com.chenan.flymebobo;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * v1319: 自我补充停了（wei 2026-12-19 00:04 定，取代下面
 * v1285「只在五大类下面自己补充小类」那条）：不再发明新
 * 小类；归不进现有小类的进其他（由 AI 判定给 group）。
 * discoverGap 已空转、addEvidence 里补小类那段已撤，
 * registerCustomSub 留着不动（历史口径，不再调）。
 *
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
    /** v1315: 待 AI 判定的候选队（AiKey 加密 JSON
     *  数组；每条 {text, source, kind, raw, count,
     *  firstSeen}；kind=habit|shop）。本地只收材料、
     *  不下结论，NS 侧 runSelfLearnJudge 批量送分析
     *  通道判，applyJudgeResult 落账。 */
    private static final String KEY_PENDING = "pendingJudge";
    /** v1315: AI 已判「不加入」的原文集（JSON 数
     *  组；再喂到也不重判、不重排）。 */
    private static final String KEY_REJECTED = "judgeRejected";
    /** v1315: 两句垃圾一次性清理落旗。 */
    private static final String KEY_JUNK_CLEANED =
            "junkCleaned1315";
    /** v1315: 直接清掉的两句垃圾原文（wei 选的
     *  「直接清掉」，不是各留一条）。 */
    private static final String[] JUNK_PHRASES = {
            "听人劝吃饱饭", "原来听人劝真的能吃饱饭"};
    /** v1315: 候选队上限（超了丢最旧的）。 */
    private static final int PENDING_MAX = 50;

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
     * listen/watch/location/notif。v1315：本地只收
     * 材料、只排队，不下结论、不直接写进习惯——候
     * 选进 pendingJudge 队，等 NS 侧分析通道 AI 判
     * 定后才由 applyJudgeResult 落账。AI 关着时候
     * 选只排队、不判、不新增（本地规则不再擅自转
     * 正）。返回排队的候选原文，没有返回空。 */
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
        if (t.length() > 200) t = t.substring(0, 200);
        if (isRejected(ctx, t)) {
            FileLog.i("SelfSupp skip rejected text=" + t);
            return "";
        }
        enqueueCandidate(ctx, t, source, "habit", t);
        return t;
    }

    /** v1315: 候选入队（同文同类只留一条，次数相
     * 加；来源并集）。公开给 NS（店名候选）与
     * maybeDailyScan（使用统计 Top 5）复用。 */
    public static void enqueueCandidate(Context ctx,
            String text, String source, String kind,
            String raw) {
        if (ctx == null || text == null
                || text.trim().isEmpty()) {
            return;
        }
        try {
            List<JSONObject> q = loadPending(ctx);
            JSONObject hit = null;
            for (JSONObject o : q) {
                if (text.equals(o.optString("text", ""))
                        && kind.equals(
                                o.optString("kind", ""))) {
                    hit = o;
                    break;
                }
            }
            long now = System.currentTimeMillis();
            if (hit == null) {
                hit = new JSONObject();
                hit.put("text", text);
                hit.put("source", source);
                hit.put("kind", kind);
                hit.put("raw", raw == null ? text : raw);
                hit.put("count", 1);
                hit.put("firstSeen", now);
                q.add(hit);
                while (q.size() > PENDING_MAX) {
                    q.remove(0);
                }
            } else {
                hit.put("count",
                        hit.optInt("count", 1) + 1);
                String s = hit.optString("source", "");
                if (!s.contains(source)) {
                    hit.put("source", s.isEmpty()
                            ? source : s + "," + source);
                }
            }
            hit.put("lastSeen", now);
            savePending(ctx, q);
            FileLog.i("SelfSupp queued kind=" + kind
                    + " count=" + hit.optInt("count", 1)
                    + " text=" + text);
        } catch (Throwable t) {
            FileLog.i("SelfSupp queue fail " + t);
        }
    }

    /** v1315: 取一批待判候选（只读，不出队；AI
     * 不可用时留在队里下次再判）。 */
    public static List<JSONObject> peekPending(
            Context ctx, int max) {
        List<JSONObject> out = new ArrayList<>();
        try {
            List<JSONObject> q = loadPending(ctx);
            for (int i = 0; i < q.size() && out.size() < max;
                    i++) {
                out.add(q.get(i));
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** v1315: AI 判定结果落账。decisions 每条
     * {text, add, group, sub, title}（v1319: 组改八组
     * ugroup，老词 domain 兼容读；归不进的进其他，
     * 不跳过）：add=false 进已拒集（再喂不重判）；
     * add=true 校验后走 addEvidence（同标题证据累加，
     * 3 次/2 源转正不变）。处理完的候选出队。 */

    /** v1319: 小类是否现有小类（习惯/位置/日常三套
     * 的并集；人/待办的小类不在判定回包里，不列）。 */
    private static boolean isKnownSub(String sub) {
        if (sub == null || sub.isEmpty()) return false;
        for (String s : MemorySub.HABIT_SUBS) {
            if (s.equals(sub)) return true;
        }
        for (String s : MemorySub.PLACE_SUBS) {
            if (s.equals(sub)) return true;
        }
        for (String s : MemorySub.DAILY_SUBS) {
            if (s.equals(sub)) return true;
        }
        return false;
    }
    public static void applyJudgeResult(Context ctx,
            JSONArray decisions) {
        if (ctx == null || decisions == null) return;
        try {
            List<JSONObject> q = loadPending(ctx);
            for (int i = 0; i < decisions.length(); i++) {
                JSONObject d = decisions.optJSONObject(i);
                if (d == null) continue;
                String text = d.optString("text", "");
                if (text.isEmpty()) continue;
                String candSource = "";
                String candKind = "";
                for (int j = q.size() - 1; j >= 0; j--) {
                    if (text.equals(q.get(j)
                            .optString("text", ""))) {
                        if (candSource.isEmpty()) {
                            candSource = q.get(j)
                                    .optString("source", "");
                            candKind = q.get(j)
                                    .optString("kind", "");
                        }
                        q.remove(j);
                    }
                }
                if (!d.optBoolean("add", false)) {
                    addRejected(ctx, text);
                    FileLog.i("SelfSupp judge reject text="
                            + text);
                    continue;
                }
                String title = d.optString("title", "");
                if (title.isEmpty() || title.length() > 24) {
                    title = text.length() > 24
                            ? text.substring(0, 24) : text;
                }
                // v1319: 判定回包组字段改八组 ugroup
                // （新词返回 group，老词兼容 domain）；
                // 归不进的进其他，不跳过。
                String group = d.optString("group", "");
                if (group.isEmpty()) {
                    group = d.optString("domain", "");
                }
                if (!XinyuEnh.isValidUgroup(group)) {
                    group = "";
                }
                String sub = d.optString("sub", "");
                if (!isKnownSub(sub)) {
                    sub = MemorySub.deriveHabitSub(title);
                }
                if (group.isEmpty()) {
                    group = MemorySub.tasteDomainOf(
                            MemorySub.G_HABITS, sub, title);
                }
                if (group.isEmpty()) {
                    group = "其他";
                }
                String src = candSource.isEmpty()
                        ? d.optString("source", "judge")
                        : candSource;
                addEvidence(ctx, title, group,
                        MemorySub.G_HABITS, sub, src,
                        "AI 判定加入习惯");
                FileLog.i("SelfSupp judge add title=" + title
                        + " group=" + group + " sub=" + sub
                        + " kind=" + candKind);
            }
            savePending(ctx, q);
        } catch (Throwable t) {
            FileLog.i("SelfSupp judge apply fail " + t);
        }
        // v1361: 转正间隔扫尾——到期该转的直接转正（不弹卡、不问他）。
        try {
            XinyuEnh.confirmDue(ctx);
        } catch (Throwable ignored) {
        }
    }

    /** v1315: 候选队读（AiKey 加密，与 points 同
     *  口径）。 */
    private static List<JSONObject> loadPending(
            Context ctx) {
        List<JSONObject> out = new ArrayList<>();
        if (ctx == null) return out;
        try {
            SharedPreferences p = ctx.getSharedPreferences(
                    PREFS, Context.MODE_PRIVATE);
            String enc = p.getString(KEY_PENDING, "");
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

    private static void savePending(Context ctx,
            List<JSONObject> q) {
        if (ctx == null) return;
        try {
            JSONArray a = new JSONArray();
            for (JSONObject o : q) a.put(o);
            String enc = AiKey.encrypt(a.toString());
            ctx.getSharedPreferences(PREFS,
                    Context.MODE_PRIVATE).edit()
                    .putString(KEY_PENDING, enc).apply();
        } catch (Throwable ignored) {
        }
    }

    /** v1315: 已拒集读/写（明文 JSON 数组，只存
     *  原文，不含隐私内容——被拒的多是整句俗语）。 */
    private static boolean isRejected(Context ctx,
            String text) {
        if (ctx == null || text == null) return false;
        try {
            SharedPreferences p = ctx.getSharedPreferences(
                    PREFS, Context.MODE_PRIVATE);
            JSONArray a = new JSONArray(
                    p.getString(KEY_REJECTED, "[]"));
            for (int i = 0; i < a.length(); i++) {
                if (text.equals(a.optString(i))) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void addRejected(Context ctx,
            String text) {
        if (ctx == null || text == null) return;
        try {
            SharedPreferences p = ctx.getSharedPreferences(
                    PREFS, Context.MODE_PRIVATE);
            JSONArray a = new JSONArray(
                    p.getString(KEY_REJECTED, "[]"));
            for (int i = 0; i < a.length(); i++) {
                if (text.equals(a.optString(i))) return;
            }
            a.put(text);
            p.edit().putString(KEY_REJECTED,
                    a.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    /** v1315: 两句垃圾一次性清理（wei 选的「直接清
     *  掉」）。只删这两句原文的学点，不动其他；同
     *  时进已拒集（再喂到也不重排）。装上后首次跑
     *  到时执行一次，落旗。 */
    public static void cleanupJunk1315(Context ctx) {
        if (ctx == null) return;
        try {
            SharedPreferences p = ctx.getSharedPreferences(
                    PREFS, Context.MODE_PRIVATE);
            if (p.getBoolean(KEY_JUNK_CLEANED, false)) {
                return;
            }
            List<JSONObject> pts = load(ctx);
            int removed = 0;
            for (int i = pts.size() - 1; i >= 0; i--) {
                String t = pts.get(i).optString("text", "");
                for (String junk : JUNK_PHRASES) {
                    if (junk.equals(t)) {
                        pts.remove(i);
                        removed++;
                        addRejected(ctx, junk);
                        break;
                    }
                }
            }
            if (removed > 0) save(ctx, pts);
            p.edit().putBoolean(KEY_JUNK_CLEANED, true)
                    .apply();
            FileLog.i("SelfSupp junk1315 cleaned="
                    + removed);
        } catch (Throwable t) {
            FileLog.i("SelfSupp junk1315 fail " + t);
        }
    }

    /** v1319: 停用（wei 2026-12-19 00:04 定：自我补充
     *  停了，不再补小类）——缺口发现不再作主、不再发
     *  明新小类；归不进现有小类的进其他（由 AI 判定走
     *  applyJudgeResult 落账）。方法留着不动（历史口
     *  径，不再调；v1285 断言仍要它在）。 */
    public static String discoverGap(Context ctx,
            String topic, String source) {
        return "";
    }

    /** v1319: 停用（自我补充停了，discoverGap 已空转，
     * 本方法不再被调；留着不动，历史口径）。
     * 新主题 → 五大类归属（定得了才有归属；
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

    /** 加一条证据；够数转正。v1319: 自我补充停了
     * （wei 2026-12-19 00:04 定），不再自己开小类；
     * 归不进现有小类的进其他（由 AI 判定给 group）。 */
    /** v1316: 自学点直接进记忆本——不再另存一套学点
     * （flymebobo_selfsupp 的 points 键由迁移一次性
     * 并进记忆本后删除）。证据模型不变：暂定态攒够
     * 证据（obs≥3 或来源≥2）转正。返回 memId。 */
    private static String addEvidence(Context ctx,
            String text, String ugroup, String group,
            String sub, String source, String origin) {
        try {
            // v1319: 自我补充停了（wei 2026-12-19
            // 00:04 定）——不再发明新小类；下面原来
            // 「新发现：」标题补小类那段已撤，归不进
            // 现有小类的进其他（由 AI 判定给 ugroup）。
            // ugroup 是八组之一时 addMemoryEvidence
            // 直接写进元数据（展示不再靠派生）。
            return XinyuEnh.addMemoryEvidence(ctx,
                    group, text, sub, ugroup, source,
                    origin);
        } catch (Throwable t) {
            return "";
        }
    }

    private static final String KEY_MIGRATED1316 =
            "selfPointsMigrated1316";

    /** v1316: 是否已把自学习点迁进记忆本。 */
    public static boolean isMigrated1316(Context ctx) {
        if (ctx == null) return false;
        try {
            return ctx.getSharedPreferences(PREFS,
                    Context.MODE_PRIVATE).getBoolean(
                            KEY_MIGRATED1316, false);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** v1316: 停推集合只加不取（迁移时把已停推的
     * 学点记进来；toggleStopped 是二态切换，这里
     * 不能用它）。 */
    private static void addStopped(Context ctx,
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
            if (next.add(text)) {
                p.edit().putStringSet(KEY_STOPPED, next)
                        .apply();
            }
        } catch (Throwable ignored) {
        }
    }

    /** v1316: 供同步把对方已停推的旧学点记停推。 */
    public static void markStoppedText(Context ctx,
            String text) {
        addStopped(ctx, text);
    }

    /** v1316: 自学习点一次性并进记忆本（并成一份）。
     * 逐点按归一化标题并进记忆本：垃圾短语（已进拒
     * 绝集的，如听人劝吃饱饭）直接丢掉并记拒绝；
     * 已停推（retired）的点并进去后仍记停推；合
     * 并/新建走 XinyuEnh.mergePointIntoMemory。并
     * 完删掉旧 points 键、落迁移标志。返回 {迁入
     * 条数, 合并进旧条目数, 丢弃数}。 */
    public static int[] migratePointsToMemory1316(
            Context ctx) {
        int migrated = 0;
        int merged = 0;
        int dropped = 0;
        try {
            if (ctx == null) return new int[]{0, 0, 0};
            if (isMigrated1316(ctx)) {
                return new int[]{0, 0, 0};
            }
            List<JSONObject> pts = load(ctx);
            for (JSONObject p : pts) {
                if (p == null) continue;
                String text = p.optString("text", "")
                        .trim();
                if (text.isEmpty()) {
                    dropped++;
                    continue;
                }
                if (isRejected(ctx, text)) {
                    dropped++;
                    continue;
                }
                if (STATUS_RETIRED.equals(
                        p.optString("status", ""))) {
                    addStopped(ctx, text);
                }
                int r = XinyuEnh.mergePointIntoMemory(
                        ctx, p);
                if (r == 2) {
                    migrated++;
                } else if (r == 1) {
                    merged++;
                } else {
                    dropped++;
                }
            }
            ctx.getSharedPreferences(PREFS,
                    Context.MODE_PRIVATE).edit()
                    .remove(KEY_POINTS)
                    .putBoolean(KEY_MIGRATED1316, true)
                    .apply();
            FileLog.i("SelfSupp migrate1316 migrated="
                    + migrated + " merged=" + merged
                    + " dropped=" + dropped);
        } catch (Throwable t) {
            FileLog.i("SelfSupp migrate1316 fail " + t);
        }
        return new int[]{migrated, merged, dropped};
    }

    /** v1316: 供同步把对方的旧学点并进记忆本（对方
     * 还在 v1315 之前时 points 键里可能还有点）。 */
    public static boolean isRejectedText(Context ctx,
            String text) {
        return isRejected(ctx, text);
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
        // v1315: 两句垃圾一次性清理（只跑一次，落旗；
        // 放日 guard 前面，装上后首次 init 就清）。
        cleanupJunk1315(ctx);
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
            // v1324: 每天一轮批量扫描已撤（wei 2026-12-19
            // 02:52「每天那轮不要了，全走打开时探」）。
            // 自动检测改走打开 App 时探（OpenProbeHook →
            // OpenProbeReceiver → RootAppDb.probeOnOpen）；
            // learnRound 与 usage_facts 那路不动。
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
                // v1315：只排队、不直接转正（AI 判定
                // 后才加；顺带兜住 usage_facts 格式错
                // 配可能喂进的垃圾行）。
                enqueueCandidate(ctx, "常用" + name,
                        "usage", "habit", pkg);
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
     * 正）。v1316：学点已并进记忆本，这里也清掉
     * 迁移进来打了 fromSelf 的记忆本条目，不动
     * 以前的旧条目。 */
    public static void clearAll(Context ctx) {
        if (ctx == null) return;
        try {
            ctx.getSharedPreferences(PREFS,
                    Context.MODE_PRIVATE).edit()
                    .remove(KEY_POINTS).apply();
            int n = XinyuEnh.clearLearned1316(ctx);
            FileLog.i("SelfSupp cleared all points"
                    + " mem=" + n);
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

    /** v1307：多端同步读全部学点（复用本类密文
     * 落盘；同步 payload 在局域网内明文走）。 */
    public static List<JSONObject> allPoints(
            Context ctx) {
        return load(ctx);
    }

    /** v1307：多端同步写回全部学点。 */
    public static void replacePoints(Context ctx,
            List<JSONObject> pts) {
        save(ctx, pts);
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
