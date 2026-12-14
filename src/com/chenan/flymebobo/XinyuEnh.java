package com.chenan.flymebobo;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;

/** v1202: 心语增强四块的新账（存储分册：独立 prefs
* flymebobo_xinyu_enh，不混 flymebobo_places /
* flymebobo_features 等整表回写账；本账只由本类
* 读写）。装四件事：
* 1) 记忆本元数据（来源/转正状态/观察次数/矫正标）
* + 手动删除拦截账（删过不学回）+ 手动/AI 矫正
* 留痕（与 MorningReceiver 既有 xinyuCorrections
* 并列展示，不动旧账）；
* 2) 开口时机（安静时段开关；v1207 wei 定每日次数
* 与冷却整项取消，只剩时机拦截）；
* 3) 心语历史（正文/来源标/题材/生成时真素材）；
* 4) 反馈（有用/没用计数、别再提这类静默名单）。
* 联网新鲜事开关也住本账（默认关，用户亲手开才搜；
* 此前 v788 起无开关恒搜，v1202 按数据总纲改默认
* 不送）。Key 不进本账、不进日志。 */
public class XinyuEnh {

public static final String PREFS =
"flymebobo_xinyu_enh";

/** 每日上限「不限」档（wei 2026-12-11 定：
* 「主动提醒不限次数吧」——选不限时预算抑制永
* 不触发，限的是时机不是次数）。 */
public static final int CAP_UNLIMITED = -1;
public static final int CAP_DEFAULT = CAP_UNLIMITED;

public static SharedPreferences prefs(Context ctx) {
return ctx.getSharedPreferences(PREFS,
Context.MODE_PRIVATE);
}

// ---------- 开口时机 ----------

/** v1207 wei 定「次数取消」：每日次数上限整项取消，
* 今日计数只展示、不拦开口。保留方法名给旧调用点，
* 恒为不限。 */
public static int dailyCap(Context ctx) {
return CAP_UNLIMITED;
}

public static void setDailyCap(Context ctx, int cap) {
// 频次档已撤销，不再落盘。
}

public static boolean budgetExhausted(Context ctx,
SharedPreferences places) {
return false;
}

public static boolean quietOn(Context ctx) {
try {
return prefs(ctx).getBoolean("quietOn",
true);
} catch (Throwable t) {
return true;
}
}

public static void setQuietOn(Context ctx,
boolean on) {
prefs(ctx).edit().putBoolean("quietOn", on)
.apply();
FileLog.i("XinyuEnh quietOn=" + on);
}

/** v1263: 安静时段（wei 2026-12-15 04:46 定改成
* 自定义加学习，和睡点一个路子）——起止读生效
* 值（手动优先、否则自动学习开着且学到跟睡点/
* 起床时间、否则 23:00/07:00 暂设）；开始大于
* 结束表示跨夜窗口；起止相等视作无安静时段。
* quietOn 开关照常是总闸（关了整段停）。本方
* 法是唯一闸口，BubbleWindow、InfoRemind-
* Receiver、NotificationService、MorningReceiver
* 各处都调它，改一处全线生效。读数失败回落
* 旧写死窗口 23:00–07:00。 */
public static boolean inQuietHours(Context ctx) {
if (!quietOn(ctx)) {
return false;
}
try {
SharedPreferences places = ctx.getSharedPreferences(
"flymebobo_places", Context.MODE_PRIVATE);
int start = MorningReceiver.effectiveQuietStartMin(
ctx, places);
int end = MorningReceiver.effectiveQuietEndMin(
ctx, places);
if (start == end) {
return false;
}
java.util.Calendar c = java.util.Calendar
.getInstance();
int now = c.get(java.util.Calendar.HOUR_OF_DAY) * 60
+ c.get(java.util.Calendar.MINUTE);
if (start < end) {
return now >= start && now < end;
}
return now >= start || now < end;
} catch (Throwable t) {
int h = Calendar.getInstance()
.get(Calendar.HOUR_OF_DAY);
return h >= 23 || h < 7;
}
}

// ---------- 联网新鲜事 ----------

public static boolean webOn(Context ctx) {
try {
return prefs(ctx).getBoolean("webOn",
false);
} catch (Throwable t) {
return false;
}
}

public static void setWebOn(Context ctx,
boolean on) {
prefs(ctx).edit().putBoolean("webOn", on)
.apply();
FileLog.i("XinyuEnh webOn=" + on);
}

// ---------- 新闻类型（早上播报） ----------

/** v1262: 早上播报新闻段的类型多选（wei
* 2026-12-15 04:21 定）——国内热点、科技、体育、
* 娱乐、财经五类，默认全选。只管早上播报里的新
* 闻段；闲话线的新鲜事（新闻/新歌/影视三方向）
* 不动。存本账 "webNewsTypes"（逗号拼串，空 =
* 全不选）；顺序恒按本表（取数按选中类型顺序）。 */
public static final String[] NEWS_TYPES = {
"国内热点", "科技", "体育", "娱乐", "财经"};

public static java.util.List<String> newsTypes(
Context ctx) {
java.util.List<String> out =
new java.util.ArrayList<>();
try {
String saved = prefs(ctx).getString(
"webNewsTypes", null);
if (saved == null) {
for (String t : NEWS_TYPES) {
out.add(t);
}
return out;
}
java.util.HashSet<String> sel =
new java.util.HashSet<>();
for (String p : saved.split(",")) {
String t = p.trim();
if (!t.isEmpty()) {
sel.add(t);
}
}
for (String t : NEWS_TYPES) {
if (sel.contains(t)) {
out.add(t);
}
}
} catch (Throwable t) {
for (String t2 : NEWS_TYPES) {
out.add(t2);
}
}
return out;
}

public static void setNewsTypes(Context ctx,
java.util.Set<String> sel) {
try {
StringBuilder sb = new StringBuilder();
for (String t : NEWS_TYPES) {
if (sel != null && sel.contains(t)) {
if (sb.length() > 0) {
sb.append(",");
}
sb.append(t);
}
}
prefs(ctx).edit().putString("webNewsTypes",
sb.toString()).apply();
FileLog.i("XinyuEnh webNewsTypes="
+ sb.toString());
} catch (Throwable ignored) {
}
}

// ---------- 题材 ----------

/** 场景/种类 → 题材名（反馈与静默名单的粒度）。
* 恶劣天气/验证码等突破级不在此表、不静默。 */
public static String topicOf(String kind) {
if (kind == null) {
return "闲话家常";
}
// v1260: 10 条新功能各有自己的题材（功能名）
// ——「别再提这类」只静默该条，不连坐整个闲话家
// 常。10 条此前无分支、默认全落「闲话家常」，
// 静默任一条会连整个闲话家常一起静默；10 条此
// 前从未触发过，改动不影响既有行为。
if (XinyuCls.isNewFeature(kind)) {
return XinyuCls.newNameOf(kind);
}
switch (kind) {
case "depart": return "出门提醒";
case "meal": return "饮食起居";
case "care": return "健康关怀";
case "bedtime": return "睡前提醒";
case "stayup": return "熬夜提醒";
case "commute": return "通勤路上";
case "travel": return "出行提醒";
case "rush": return "赶场提醒";
case "patrol":
case "todo": return "待办提醒";
case "battery-low":
case "battery-full": return "充电提醒";
case "workoff": return "下班提醒";
case "pickup": return "取件提醒";
case "bill":
case "subs":
case "sub": return "账单订阅";
case "festival": return "节日问候";
case "localwx": return "天气提醒";
case "watch": return "关注动态";
case "leisure":
case "idle": return "闲话家常";
default: return "闲话家常";
}
}

public static JSONArray silentTopics(Context ctx) {
try {
return new JSONArray(prefs(ctx).getString(
"silentTopics", "[]"));
} catch (Throwable t) {
return new JSONArray();
}
}

public static boolean isTopicSilent(Context ctx,
String topic) {
JSONArray a = silentTopics(ctx);
for (int i = 0; i < a.length(); i++) {
JSONObject o = a.optJSONObject(i);
if (o!= null && topic.equals(
o.optString("topic"))) {
return true;
}
}
return false;
}

public static void silenceTopic(Context ctx,
String topic) {
if (topic == null || topic.isEmpty()
|| isTopicSilent(ctx, topic)) {
return;
}
try {
JSONArray a = silentTopics(ctx);
JSONObject o = new JSONObject();
o.put("topic", topic);
o.put("ts", System.currentTimeMillis());
a.put(o);
prefs(ctx).edit().putString(
"silentTopics", a.toString())
.apply();
FileLog.i("XinyuEnh topic silenced topic="
+ topic);
} catch (Throwable ignored) {
}
}

public static void unsilenceTopic(Context ctx,
String topic) {
try {
JSONArray a = silentTopics(ctx);
JSONArray b = new JSONArray();
for (int i = 0; i < a.length(); i++) {
JSONObject o = a.optJSONObject(i);
if (o!= null &&!topic.equals(
o.optString("topic"))) {
b.put(o);
}
}
prefs(ctx).edit().putString(
"silentTopics", b.toString())
.apply();
FileLog.i("XinyuEnh topic restored topic="
+ topic);
} catch (Throwable ignored) {
}
}

// ---------- 反馈 ----------

/** 反馈落账：good/bad 按题材计数（没用降权、
* 有用加分，喂生成提示与闲话挑时）；别再提走
* silenceTopic。不删记忆、不改闸门。 */
public static void noteFeedback(Context ctx,
String topic, boolean good) {
try {
SharedPreferences p = prefs(ctx);
JSONObject st = new JSONObject(
p.getString("fbStats", "{}"));
JSONObject o = st.optJSONObject(topic);
if (o == null) {
o = new JSONObject();
st.put(topic, o);
}
String k = good? "good": "bad";
o.put(k, o.optInt(k, 0) + 1);
o.put("ts", System.currentTimeMillis());
p.edit().putString("fbStats",
st.toString()).apply();
FileLog.i("XinyuEnh feedback topic="
+ topic + " kind=" + k);
} catch (Throwable ignored) {
}
}

public static JSONObject fbStats(Context ctx) {
try {
return new JSONObject(prefs(ctx).getString(
"fbStats", "{}"));
} catch (Throwable t) {
return new JSONObject();
}
}

/** 喂生成提示的反馈约束段：静默题材明令不提、
* 没用多的题材少说、有用多的可多说。无反馈
* 返回空串（提示词原样）。 */
public static String feedbackPrompt(Context ctx) {
try {
StringBuilder sb = new StringBuilder();
JSONArray sil = silentTopics(ctx);
if (sil.length() > 0) {
sb.append("\n用户明确说过"
+ "别再提这些题材，这次不要"
+ "围绕它们开口：");
for (int i = 0; i < sil.length(); i++) {
JSONObject o =
sil.optJSONObject(i);
if (o!= null) {
sb.append(o.optString("topic"))
.append("；");
}
}
}
JSONObject st = fbStats(ctx);
JSONArray names = st.names();
if (names!= null) {
for (int i = 0; i < names.length();
i++) {
String topic = names.optString(i);
JSONObject o =
st.optJSONObject(topic);
if (o == null) {
continue;
}
int good = o.optInt("good", 0);
int bad = o.optInt("bad", 0);
if (bad - good >= 2) {
sb.append("\n「")
.append(topic)
.append("」用户多次"
+ "觉得没用，"
+ "非必要不要"
+ "提这类。");
} else if (good - bad >= 2) {
sb.append("\n「")
.append(topic)
.append("」用户觉得"
+ "有用，类似"
+ "情形可以"
+ "主动提。");
}
}
}
return sb.toString();
} catch (Throwable t) {
return "";
}
}

// ---------- 心语历史 + 素材 ----------

/** 生成成功落一条历史（最近 50 条滚动；这是
* 历史不是记忆本，不受不自动删除口径管）。
* materials: {weather,schedule,notif,web,memory}
* 真素材原文（截断），没用到的键缺席/空，展示
* 侧明说未用。src: free/paid/shared。 */
public static void recordHistory(Context ctx,
String kind, String text, String src,
JSONObject materials) {
try {
SharedPreferences p = prefs(ctx);
JSONArray a = new JSONArray(p.getString(
"history", "[]"));
JSONObject o = new JSONObject();
o.put("ts", System.currentTimeMillis());
o.put("kind", kind == null? "": kind);
o.put("topic", topicOf(kind));
o.put("text", text == null? "": text);
o.put("src", src == null? "": src);
o.put("materials", materials == null
? new JSONObject(): materials);
o.put("feedback", "");
a.put(o);
while (a.length() > 50) {
a.remove(0);
}
p.edit().putString("history",
a.toString()).apply();
} catch (Throwable ignored) {
}
}

public static void recordSummaryMaterial(Context ctx,
String text, String relation, String notif) {
try {
JSONObject o = new JSONObject();
o.put("ts", System.currentTimeMillis());
o.put("text", text == null ? "" : text);
o.put("relation", relation == null ? "" : relation);
String n = notif == null ? "" : notif.trim();
if (n.length() > 600) n = n.substring(0, 600) + "…";
o.put("notif", n);
prefs(ctx).edit().putString("summaryMaterial",
o.toString()).apply();
} catch (Throwable ignored) {
}
}

public static JSONObject summaryMaterial(Context ctx) {
try {
return new JSONObject(prefs(ctx).getString(
"summaryMaterial", "{}"));
} catch (Throwable t) {
return new JSONObject();
}
}

public static JSONArray history(Context ctx) {
try {
return new JSONArray(prefs(ctx).getString(
"history", "[]"));
} catch (Throwable t) {
return new JSONArray();
}
}

/** 给某条历史标反馈（good/bad/silence），与
* fbStats/静默名单同落。 */
public static void markHistoryFeedback(Context ctx,
long ts, String fb) {
try {
SharedPreferences p = prefs(ctx);
JSONArray a = new JSONArray(p.getString(
"history", "[]"));
for (int i = 0; i < a.length(); i++) {
JSONObject o = a.optJSONObject(i);
if (o!= null
&& o.optLong("ts") == ts) {
o.put("feedback", fb);
}
}
p.edit().putString("history",
a.toString()).apply();
} catch (Throwable ignored) {
}
}

public static JSONObject materialsOf(
String weather, String schedule,
String notif, String web, String memory) {
JSONObject m = new JSONObject();
try {
putMat(m, "weather", weather);
putMat(m, "schedule", schedule);
putMat(m, "notif", notif);
putMat(m, "web", web);
putMat(m, "memory", memory);
} catch (Throwable ignored) {
}
return m;
}

public static JSONObject materialsOf(
String weather, String schedule,
String notif, String web, String memory,
String relation) {
JSONObject m = materialsOf(weather, schedule,
notif, web, memory);
try {
putMat(m, "relation", relation);
} catch (Throwable ignored) {
}
return m;
}

private static void putMat(JSONObject m, String k,
String v) throws Exception {
if (v!= null &&!v.trim().isEmpty()) {
String t = v.trim();
int cap = "relation".equals(k) ? 600 : 300;
if (t.length() > cap) {
t = t.substring(0, cap) + "…";
}
m.put(k, t);
}
}

// ---------- 记忆本元数据 ----------

public static String memId(String group,
String text) {
return group + "\u0001"
+ (text == null? "": text.trim());
}

public static JSONObject memMeta(Context ctx) {
try {
return new JSONObject(prefs(ctx).getString(
"memMeta", "{}"));
} catch (Throwable t) {
return new JSONObject();
}
}

private static void saveMemMeta(Context ctx,
JSONObject meta) {
prefs(ctx).edit().putString("memMeta",
meta.toString()).apply();
}

/** 条目状态：confirmed 已转正 / tentative 暂定
* 观察中。无元数据的存量条目按已转正（早先记
* 下的，不追溯降级）。 */
public static JSONObject metaOf(Context ctx,
String group, String text) {
return memMeta(ctx).optJSONObject(
memId(group, text));
}

public static boolean isTentative(Context ctx,
String group, String text) {
JSONObject m = metaOf(ctx, group, text);
return m!= null && "tentative".equals(
m.optString("status"));
}

public static boolean isCorrected(Context ctx,
String group, String text) {
JSONObject m = metaOf(ctx, group, text);
return m!= null && m.optBoolean(
"corrected", false);
}

public static String sourceOf(Context ctx,
String group, String text) {
JSONObject m = metaOf(ctx, group, text);
if (m!= null
&&!m.optString("src").isEmpty()) {
return m.optString("src");
}
return "早先记下的（来源未标注）";
}

/** 教它一条/手动改：立刻转正、来源标你亲手教的。 */
public static void markTaught(Context ctx,
String group, String text) {
try {
JSONObject meta = memMeta(ctx);
JSONObject m = new JSONObject();
m.put("src", "你亲手教的");
m.put("status", "confirmed");
m.put("obs", 3);
m.put("ts", System.currentTimeMillis());
meta.put(memId(group, text), m);
saveMemMeta(ctx, meta);
undeleteMem(ctx, group, text);
} catch (Throwable ignored) {
}
}

/** AI 新学条目：暂定·观察中 1/3；已存在则观察
* +1，攒满 3 次转正。手动教过的恒转正不降。 */
public static void noteLearned(Context ctx,
String group, String text, String src) {
try {
JSONObject meta = memMeta(ctx);
String id = memId(group, text);
JSONObject m = meta.optJSONObject(id);
if (m == null) {
m = new JSONObject();
m.put("src", src);
m.put("status", "tentative");
m.put("obs", 1);
} else if ("tentative".equals(
m.optString("status"))) {
int obs = m.optInt("obs", 1) + 1;
m.put("obs", obs);
if (obs >= 3) {
m.put("status", "confirmed");
FileLog.i("XinyuEnh memory"
+ " confirmed group="
+ group);
}
}
m.put("ts", System.currentTimeMillis());
meta.put(id, m);
saveMemMeta(ctx, meta);
} catch (Throwable ignored) {
}
}

/** v1246: 只补来源、不改转正状态——供台账类学习
* （常买习惯）用：这类条目历来无元数据即按已转
* 正，补来源不能把它降回暂定；无元数据时按已转
* 正建一条只带来源的元数据。 */
public static void noteSource(Context ctx,
String group, String text, String src) {
try {
if (src == null || src.isEmpty()) return;
JSONObject meta = memMeta(ctx);
String id = memId(group, text);
JSONObject m = meta.optJSONObject(id);
if (m == null) {
m = new JSONObject();
m.put("status", "confirmed");
m.put("obs", 3);
}
m.put("src", src);
m.put("ts", System.currentTimeMillis());
meta.put(id, m);
saveMemMeta(ctx, meta);
} catch (Throwable ignored) {
}
}

// ---------- v1246: 记忆本通用字段结构 ----------

/** 七类共用一条字段结构——心语/摘要/待办/早报/
* 面板问答卡取记忆本都走这里，不再各抠各的。
* group: pending/people/habits/places/daily/
* expense/income；money 条目 amount>0，text 为
* “店名 · 付款xx元”短句，不带整句原文。 */
public static final class CommonEntry {
public String group = "";
public String text = "";
public String since = "";
public String src = "";
public String status = "confirmed";
public boolean corrected;
public double amount;
}

public static final String[] COMMON_GROUPS = {
"pending", "people", "habits", "places", "daily",
"expense", "income"};

public static String groupLabel(String group) {
if ("pending".equals(group)) return "还没了结的事";
if ("people".equals(group)) return "人物";
if ("habits".equals(group)) return "习惯";
if ("places".equals(group)) return "位置";
if ("daily".equals(group)) return "日常";
if ("expense".equals(group)) return "支出";
if ("income".equals(group)) return "收入";
return group;
}

/** 七类逐类口径（一行写在各分区头上）。 */
public static String groupRule(String group) {
if ("pending".equals(group)) {
return "本地+AI 记，暂定观察，确认后才催；转待办走待办账。";
}
if ("people".equals(group)) {
return "按人记事，手动教/改优先；AI 整理只补关系与常去常点。";
}
if ("habits".equals(group)) {
return "常买/常点只记店名与事，不带金额；美团外卖例外保留习惯、金额拆去支出账；来源必标。";
}
if ("places".equals(group)) {
return "常去地只认位置采样与手动登记；家/公司常驻两项，判定以手动为准。";
}
if ("daily".equals(group)) {
return "手动教的立刻转正；AI 新学先暂定观察 3 次转正。";
}
if ("expense".equals(group)) {
return "只记金额与店/事，不进习惯；与收入分账。";
}
if ("income".equals(group)) {
return "与支出分账；v1246 未接自动信号，先建账。";
}
return "";
}

public static java.util.List<CommonEntry>
commonEntries(Context ctx) {
java.util.List<CommonEntry> out =
new java.util.ArrayList<>();
try {
org.json.JSONObject mem = AiMemory.load(ctx);
org.json.JSONObject meta = memMeta(ctx);
String[] groups = {"pending", "people", "habits",
"places", "daily"};
for (String g: groups) {
org.json.JSONArray arr = mem.optJSONArray(g);
if (arr == null) continue;
for (int i = 0; i < arr.length(); i++) {
org.json.JSONObject o = arr.optJSONObject(i);
if (o == null) continue;
String text = o.optString("text", "");
if (text.isEmpty()) continue;
CommonEntry e = new CommonEntry();
e.group = g;
e.text = text;
e.since = o.optString("since", "");
org.json.JSONObject m =
meta.optJSONObject(memId(g, text));
e.src = (m != null
&& !m.optString("src").isEmpty())
? m.optString("src")
: "早先记下的（来源未标注）";
e.status = (m != null && "tentative".equals(
m.optString("status")))
? "tentative" : "confirmed";
e.corrected = m != null
&& m.optBoolean("corrected", false);
out.add(e);
}
}
for (MoneyLedger.Entry en
: MoneyLedger.expenses(ctx)) {
CommonEntry e = new CommonEntry();
e.group = "expense";
e.text = en.shop + " · 付款" + en.amountText;
e.since = en.date;
e.src = en.src != null && !en.src.isEmpty()
? en.src : "美团外卖付款通知";
e.status = "confirmed";
e.amount = en.amount;
out.add(e);
}
for (MoneyLedger.Entry en
: MoneyLedger.incomes(ctx)) {
CommonEntry e = new CommonEntry();
e.group = "income";
e.text = en.shop + " · 入账" + en.amountText;
e.since = en.date;
e.src = en.src != null && !en.src.isEmpty()
? en.src : "手动记账";
e.status = "confirmed";
e.amount = en.amount;
out.add(e);
}
} catch (Throwable ignored) {
}
return out;
}

// ---------- v1246: 家/公司常驻锚点 ----------

/** 位置类下的常驻锚点——读的正是判定/问候/早报
* 取用的同一本账（flymebobo_places 的
* homeKey/homeText/workKey/workText），不另抄
* 一份进记忆本，显示与取用永不对不上。 */
public static final class PlaceAnchor {
public String label = "";
public String text = "";
public String key = "";
public boolean manual;
public String wifiSsid = "";
public String learnedText = "";
public boolean has;
public String use = "";
}

public static PlaceAnchor homePlace(Context ctx) {
return placeAnchor(ctx, "home", "家");
}

public static PlaceAnchor workPlace(Context ctx) {
return placeAnchor(ctx, "work", "公司");
}

private static PlaceAnchor placeAnchor(Context ctx,
String prefix, String label) {
PlaceAnchor a = new PlaceAnchor();
a.label = label;
try {
android.content.SharedPreferences p =
ctx.getSharedPreferences("flymebobo_places",
android.content.Context.MODE_PRIVATE);
a.text = p.getString(prefix + "Text", "");
a.key = p.getString(prefix + "Key", "");
a.manual = a.key != null && !a.key.isEmpty()
&& a.key.equals(
p.getString(prefix + "ManualKey", ""));
a.wifiSsid = p.getString(prefix + "WifiSsid", "");
a.learnedText = p.getString(
"home".equals(prefix)
? "learnedHomeText" : "learnedWorkText", "");
a.has = a.key != null && !a.key.isEmpty();
if ("home".equals(prefix)) {
a.use = "取用：到家判定（位置指纹/WiFi）· "
+ "到家问候（家名）· 心语/早报（家在…）";
} else {
a.use = "取用：工作判定（位置指纹/WiFi）· "
+ "早报（上班/通勤素材）· 心语";
}
} catch (Throwable ignored) {
}
return a;
}

/** v1247: 暂定条目点「是这样」转正——只翻状
* 态，不改来源（与 markTaught 不同，后者把来
* 源写成「你亲手教的」）。 */
public static void confirmMem(Context ctx,
String group, String text) {
try {
JSONObject meta = memMeta(ctx);
String id = memId(group, text);
JSONObject m = meta.optJSONObject(id);
if (m == null) {
m = new JSONObject();
}
m.put("status", "confirmed");
m.put("obs", 3);
meta.put(id, m);
saveMemMeta(ctx, meta);
undeleteMem(ctx, group, text);
} catch (Throwable ignored) {
}
}

/** v1247: 改标题时把元数据（来源/状态/观察
* 次数）原样搬到新标题上，来源保留、不改出
* 处，并记一笔矫正。 */
public static void renameMem(Context ctx,
String group, String oldText, String newText) {
try {
JSONObject meta = memMeta(ctx);
String oldId = memId(group, oldText);
String newId = memId(group, newText);
JSONObject m = meta.optJSONObject(oldId);
if (m == null) {
m = new JSONObject();
m.put("status", "confirmed");
}
m.put("corrected", true);
meta.put(newId, m);
meta.remove(oldId);
saveMemMeta(ctx, meta);
undeleteMem(ctx, group, newText);
} catch (Throwable ignored) {
}
}

public static void markCorrected(Context ctx,
String group, String text) {
try {
JSONObject meta = memMeta(ctx);
String id = memId(group, text);
JSONObject m = meta.optJSONObject(id);
if (m == null) {
m = new JSONObject();
m.put("status", "confirmed");
}
m.put("corrected", true);
meta.put(id, m);
saveMemMeta(ctx, meta);
} catch (Throwable ignored) {
}
}

// 删除拦截账：删过不学回（ai_memory 条目粒度；
// 台账类结论走既有 MorningReceiver.xinyuBlock）。
public static boolean isDeletedMem(Context ctx,
String group, String text) {
try {
JSONArray a = new JSONArray(prefs(ctx)
.getString("memDeleted", "[]"));
String id = memId(group, text);
for (int i = 0; i < a.length(); i++) {
if (id.equals(a.optString(i))) {
return true;
}
}
} catch (Throwable ignored) {
}
return false;
}

public static void deleteMemMark(Context ctx,
String group, String text) {
try {
SharedPreferences p = prefs(ctx);
JSONArray a = new JSONArray(p.getString(
"memDeleted", "[]"));
String id = memId(group, text);
for (int i = 0; i < a.length(); i++) {
if (id.equals(a.optString(i))) {
return;
}
}
a.put(id);
p.edit().putString("memDeleted",
a.toString()).apply();
FileLog.i("XinyuEnh memory deleted-mark"
+ " group=" + group);
} catch (Throwable ignored) {
}
}

public static void undeleteMem(Context ctx,
String group, String text) {
try {
SharedPreferences p = prefs(ctx);
JSONArray a = new JSONArray(p.getString(
"memDeleted", "[]"));
JSONArray b = new JSONArray();
String id = memId(group, text);
for (int i = 0; i < a.length(); i++) {
if (!id.equals(a.optString(i))) {
b.put(a.optString(i));
}
}
p.edit().putString("memDeleted",
b.toString()).apply();
} catch (Throwable ignored) {
}
}

// ---------- 矫正留痕 ----------

public static void noteCorrection(Context ctx,
String group, String from, String to,
String why) {
try {
SharedPreferences p = prefs(ctx);
JSONArray a = new JSONArray(p.getString(
"memCorrections", "[]"));
JSONObject o = new JSONObject();
o.put("ts", System.currentTimeMillis());
o.put("group", group);
o.put("from", from);
o.put("to", to);
o.put("why", why);
a.put(o);
p.edit().putString("memCorrections",
a.toString()).apply();
FileLog.i("XinyuEnh memory corrected"
+ " group=" + group + " why="
+ why);
} catch (Throwable ignored) {
}
}

public static JSONArray corrections(Context ctx) {
try {
return new JSONArray(prefs(ctx).getString(
"memCorrections", "[]"));
} catch (Throwable t) {
return new JSONArray();
}
}

/** v1248: 按语音小类取数版——只取该小类读的记
* 忆小类（见 MemorySub.readsSub），只认已转正
* 条目；金额不进语音，位置只读地名。 */
public static String promptTextForXinyu(Context ctx,
JSONObject mem, String clsId) {
try {
if (mem == null || clsId == null) {
return promptTextForXinyu(ctx, mem);
}
return MemorySub.promptTextFor(mem, clsId,
null, null);
} catch (Throwable t) {
return promptTextForXinyu(ctx, mem);
}
}

/** 心语开口用的记忆文本：暂定观察中的条目不拿
* 来主动开口（预览口径），其余同 AiMemory 原
* 文。早报/回顾仍走原 promptText 不受影响。 */
public static String promptTextForXinyu(Context ctx,
JSONObject mem) {
try {
if (mem == null) {
return "";
}
JSONObject copy = new JSONObject(
mem.toString());
for (String k: AiMemory.KEYS) {
JSONArray a = copy.optJSONArray(k);
if (a == null) {
continue;
}
JSONArray b = new JSONArray();
for (int i = 0; i < a.length(); i++) {
JSONObject e = a.optJSONObject(i);
if (e == null) {
continue;
}
if (isTentative(ctx, k,
e.optString("text", ""))) {
continue;
}
b.put(e);
}
copy.put(k, b);
}
return AiMemory.promptText(copy);
} catch (Throwable t) {
return AiMemory.promptText(mem);
}
}
}
