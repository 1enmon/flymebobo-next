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
case "battery-full":
case "battery-plug": return "充电提醒";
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

// ---------- v1361: 转正间隔门 ----------

/** v1361: 转正间隔门——通知来的条目从暂定转已转正，不能同一个时间点连转多条，两次转正之间起码隔 1 小时，到了时间直接转正、不用他点。单独成册 flymebobo_confirm_gate，不混进别的 prefs：只存 lastConfirmTs（上次转正时间）与 pendingConfirms（待转正队列，每条 {id, due}）。 */
private static final String GATE_PREFS =
"flymebobo_confirm_gate";
private static final long CONFIRM_GATE_MS = 3600000L;
private static final String GATE_KEY_LAST =
"lastConfirmTs";
private static final String GATE_KEY_QUEUE =
"pendingConfirms";
private static final String GATE_KEY_DEDUPE =
"dedupeDone1361";

private static android.content.SharedPreferences
gatePrefs(Context ctx) {
return ctx.getSharedPreferences(GATE_PREFS,
android.content.Context.MODE_PRIVATE);
}

/** v1361: 上次转正时间（从没转过返回 0）。 */
public static long lastConfirmTs(Context ctx) {
if (ctx == null) return 0;
try {
return gatePrefs(ctx).getLong(GATE_KEY_LAST, 0);
} catch (Throwable ignored) {
return 0;
}
}

private static void setLastConfirmTs(Context ctx,
long ts) {
if (ctx == null) return;
try {
gatePrefs(ctx).edit().putLong(GATE_KEY_LAST,
ts).apply();
} catch (Throwable ignored) {
}
}

/** v1361: 读待转正队列（[{id, due}]，按入队顺序，
* due 本来就是上次转正＋1 小时、只往后走）。 */
private static JSONArray loadConfirmQueue(
Context ctx) {
if (ctx == null) return new JSONArray();
try {
String s = gatePrefs(ctx).getString(
GATE_KEY_QUEUE, "[]");
if (s == null || s.isEmpty()) return new JSONArray();
return new JSONArray(s);
} catch (Throwable ignored) {
return new JSONArray();
}
}

private static void saveConfirmQueue(Context ctx,
JSONArray q) {
if (ctx == null) return;
try {
gatePrefs(ctx).edit().putString(GATE_KEY_QUEUE,
q == null ? "[]" : q.toString()).apply();
} catch (Throwable ignored) {
}
}

/** v1361: 转正放行——距上次转正≥1 小时就放行并更新上次时间；不足就留在暂定、进队等上次转正＋1 小时。返回 true=当场转。 */
public static boolean tryConfirmNow(Context ctx,
String memId) {
if (ctx == null || memId == null
|| memId.isEmpty()) return true;
try {
long now = System.currentTimeMillis();
long last = lastConfirmTs(ctx);
if (now - last >= CONFIRM_GATE_MS) {
setLastConfirmTs(ctx, now);
FileLog.i("XinyuEnh confirm gate allow id="
+ memId);
return true;
}
JSONArray q = loadConfirmQueue(ctx);
boolean has = false;
for (int i = 0; i < q.length(); i++) {
JSONObject e = q.optJSONObject(i);
if (e != null && memId.equals(
e.optString("id", ""))) {
has = true;
break;
}
}
if (!has) {
JSONObject e = new JSONObject();
e.put("id", memId);
e.put("due", last + CONFIRM_GATE_MS);
q.put(e);
saveConfirmQueue(ctx, q);
}
FileLog.i("XinyuEnh confirm gate queued id="
+ memId + " due=" + (last + CONFIRM_GATE_MS));
return false;
} catch (Throwable ignored) {
return true;
}
}

/** v1361: 补转扫尾——按到期的先后翻，每翻一条上次时间前进 1 小时，下一条接着等；一次只翻一条（翻完即停）。在 applyJudgeResult 批尾与 NS 初始化时跑。 */
public static void confirmDue(Context ctx) {
if (ctx == null) return;
try {
long now = System.currentTimeMillis();
long last = lastConfirmTs(ctx);
while (true) {
JSONArray q = loadConfirmQueue(ctx);
if (q.length() == 0) return;
// 取 due 最早的一条（队列按入队顺序，due 只往后走，一般就是队首）。
int pick = -1;
long pickDue = Long.MAX_VALUE;
for (int i = 0; i < q.length(); i++) {
JSONObject e = q.optJSONObject(i);
if (e == null) continue;
String id = e.optString("id", "");
if (id.isEmpty()) continue;
long due = e.optLong("due", 0);
if (due < pickDue) {
pickDue = due;
pick = i;
}
}
if (pick < 0) return;
JSONObject e = q.optJSONObject(pick);
String id = e.optString("id", "");
JSONObject meta = memMeta(ctx);
JSONObject m = meta.optJSONObject(id);
if (m == null
|| !"tentative".equals(m.optString("status"))) {
// 已转正 / 已删：出队，不翻，接着看下一条。
q.remove(pick);
saveConfirmQueue(ctx, q);
continue;
}
if (now < pickDue
|| now - last < CONFIRM_GATE_MS) {
// 还没到时间，或离上次转正不足 1 小时：接着等。
return;
}
m.put("status", "confirmed");
m.put("ts", now);
meta.put(id, m);
saveMemMeta(ctx, meta);
q.remove(pick);
saveConfirmQueue(ctx, q);
setLastConfirmTs(ctx, now);
FileLog.i("XinyuEnh memory confirmed due id=" + id);
return;
}
} catch (Throwable ignored) {
}
}

// ---------- v1361: 来源日期账 ----------

/** v1361: 来源日期账——并过条目的每个来源记它那条的 since 日期，存在元数据 srcDates（[{src, date, ts}]，按 ts 升序）。src 为空也记（展示时按「早先记下的」）。 */
private static void noteSrcDate(JSONObject m,
String src, String date, long tsMs) {
if (m == null) return;
try {
JSONArray sd = m.optJSONArray("srcDates");
if (sd == null) sd = new JSONArray();
String s = src == null ? "" : src;
for (int i = 0; i < sd.length(); i++) {
JSONObject e = sd.optJSONObject(i);
if (e != null && s.equals(e.optString("src", ""))) {
return;
}
}
JSONObject e = new JSONObject();
e.put("src", s);
e.put("date", date == null ? "" : date);
e.put("ts", tsMs);
sd.put(e);
m.put("srcDates", sd);
} catch (Throwable ignored) {
}
}

/** v1361: 来源显示名（与 XinyuEnhActivity.displaySrc1247 同口径：空或「来源未标注」都显示「早先记下的」）。 */
private static String displaySrc(String src) {
if (src == null || src.isEmpty()) return "早先记下的";
if (src.contains("来源未标注")) return "早先记下的";
return src;
}

/** v1361: yyyy-MM-dd → M月d日（转不出来原样返回）。 */
private static String fmtDateCn(String date) {
if (date == null || date.isEmpty()) return "";
try {
java.util.Date d =
new java.text.SimpleDateFormat("yyyy-MM-dd",
java.util.Locale.US).parse(date);
if (d == null) return date;
return new java.text.SimpleDateFormat("M月d日",
java.util.Locale.CHINA).format(d);
} catch (Throwable ignored) {
return date;
}
}

/** v1361: 并过条目的来源行——多来源各带日期（「早先记下的·12月16日 ＋ 美团外卖通知·12月18日」），没并过（来源不足两条）返回空串，调用方走老样子。 */
public static String mergedSourceLine(Context ctx,
String group, String text) {
if (ctx == null || group == null || text == null) {
return "";
}
try {
JSONObject m = metaOf(ctx, group, text);
if (m == null) return "";
JSONArray sd = m.optJSONArray("srcDates");
if (sd == null || sd.length() < 2) return "";
java.util.List<JSONObject> list =
new java.util.ArrayList<>();
for (int i = 0; i < sd.length(); i++) {
JSONObject e = sd.optJSONObject(i);
if (e != null) list.add(e);
}
if (list.size() < 2) return "";
java.util.Collections.sort(list,
new java.util.Comparator<JSONObject>() {
@Override public int compare(JSONObject a,
JSONObject b) {
long x = a.optLong("ts", 0);
long y = b.optLong("ts", 0);
return x < y ? -1 : (x > y ? 1 : 0);
}
});
StringBuilder sb = new StringBuilder();
for (int i = 0; i < list.size(); i++) {
JSONObject e = list.get(i);
if (i > 0) sb.append(" ＋ ");
sb.append(displaySrc(e.optString("src", "")));
String d = fmtDateCn(e.optString("date", ""));
if (!d.isEmpty()) sb.append("·").append(d);
}
return sb.toString();
} catch (Throwable ignored) {
return "";
}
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
// v1361: 转正间隔门——不足 1 小时不翻，留暂定等扫尾补转。
if (tryConfirmNow(ctx, id)) {
m.put("status", "confirmed");
FileLog.i("XinyuEnh memory"
+ " confirmed group="
+ group);
} else {
FileLog.i("XinyuEnh memory"
+ " confirm queued group="
+ group);
}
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

// ---------- v1316: 记忆统一 ----------

/** v1316: 记忆统一——只留八个组，顺序固定：衣、食、
* 住、行、娱乐、待办、人、其他（其他放最后，人放
* 其他前面）。存储分组不变（habits/places/daily/
* people/pending），展示分组由元数据 ugroup 定，
* 没存的按内容派生。支出、收入仍归账本，不进组。 */
public static final String[] UNIFIED_GROUPS = {
"衣", "食", "住", "行", "娱乐", "待办", "人", "其他"};

public static boolean isValidUgroup(String g) {
if (g == null) return false;
for (String u : UNIFIED_GROUPS) {
if (u.equals(g)) return true;
}
return false;
}

/** v1316: 标题去「（已出现 N 次…）」后缀——v1316
* 起次数与日期不再嵌进标题，改存元数据 obs/ts。 */
public static String stripCountSuffix(String text) {
if (text == null) return "";
int cut = text.indexOf("（已出现");
if (cut >= 0) return text.substring(0, cut).trim();
return text.trim();
}

/** v1316: 归一化标题（去后缀＋去空白），去重键用它。 */
public static String normTitle(String text) {
return stripCountSuffix(text);
}

/** v1316: 习惯标题去小类前缀，只留干净名字。
* 「常去…」是位置型标题，不动。 */
public static String habitBareName(String title) {
if (title == null) return "";
String t = title.trim();
if (t.startsWith("常去")) return t;
String[] prefs = {"常用APP：", "常用APP", "常买：",
"常点：", "常听：", "常看：", "常玩：", "常用",
"常买", "常点", "常听", "常看", "常玩"};
for (String p : prefs) {
if (t.startsWith(p)) {
return t.substring(p.length()).trim();
}
}
return t;
}

/** v1361: 同类别名表——不同叫法、同一东西（美团外卖就是美团），归一到同一个名字，以后同类并法也走这张表。{小类，别名，归一后}。 */
private static final String[][] HABIT_ALIASES = {
{"常用APP", "美团外卖", "美团"},
};

/** v1361: 别名归一（只在对应小类里生效）。 */
public static String aliasBareName(String bare, String sub) {
if (bare == null) return "";
String b = bare.trim();
if (b.isEmpty()) return b;
for (String[] a : HABIT_ALIASES) {
if (a.length < 3) continue;
if (a[0].equals(sub) && a[1].equals(b)) return a[2];
}
return b;
}

/** v1361: 歌名去尾巴歌手——「歌名 - 歌手」「歌名（歌手）」都只留歌名，同一首歌只留一条。 */
public static String stripSongSinger(String bare) {
if (bare == null) return "";
String t = bare.trim();
int cut = t.indexOf(" - ");
if (cut > 0) t = t.substring(0, cut).trim();
if (t.endsWith("）") || t.endsWith(")")) {
int open = Math.max(t.lastIndexOf("（"),
t.lastIndexOf("("));
if (open > 0) t = t.substring(0, open).trim();
}
return t;
}

/** v1316: 习惯标题规范形——小类前缀＋干净名字。
* 常用APP 用「常用APP：」，其余小类用「小类：」。
* 没小类、派生不出小类的原样返回。
* v1361: 规范时先走别名归一（美团外卖→美团），
* 常听的歌名再去尾巴歌手（同一首歌只留一条）。 */
public static String canonicalHabitTitle(String title,
String sub) {
if (title == null) return "";
String t = title.trim();
if (t.isEmpty() || t.startsWith("常去")) return t;
String s = sub == null ? "" : sub.trim();
if (s.isEmpty()) {
s = MemorySub.subOfText("habits", t);
}
if (s.isEmpty()) return t;
String bare = habitBareName(t);
if (bare.isEmpty()) return t;
bare = aliasBareName(bare, s);
if ("常听".equals(s)) bare = stripSongSinger(bare);
if (bare.isEmpty()) return t;
if ("常用APP".equals(s)) return "常用APP：" + bare;
return s + "：" + bare;
}

/** v1316: 条目的统一组。存储组 people→人、
* pending→待办；habits/places/daily 先看元数据
* ugroup（重分 AI 写进去的），没存的按内容派
* 生（tasteDomainOf），派生不出进其他。支出、
* 收入归账本，返回空。 */
public static String unifiedGroupOf(Context ctx,
String group, String text) {
return unifiedGroupOf(ctx, group, text, null);
}

public static String unifiedGroupOf(Context ctx,
String group, String text, JSONObject entry) {
if ("people".equals(group)) return "人";
if ("pending".equals(group)) return "待办";
if ("expense".equals(group)
|| "income".equals(group)) return "";
if (!"habits".equals(group)
&& !"places".equals(group)
&& !"daily".equals(group)) return "其他";
JSONObject m = metaOf(ctx, group, text);
if (m != null) {
String ug = m.optString("ugroup", "");
if (isValidUgroup(ug)) return ug;
}
String sub = "";
if (entry != null) sub = entry.optString("sub", "");
if (sub.isEmpty()) {
sub = MemorySub.subOfText(group, text);
}
String d = MemorySub.tasteDomainOf(group, sub, text);
if (!d.isEmpty()) return d;
return "其他";
}

/** v1316: 给条目记统一组（只写元数据，不动条目）。 */
public static void setUgroup(Context ctx, String group,
String text, String ugroup) {
if (!isValidUgroup(ugroup)) return;
try {
JSONObject meta = memMeta(ctx);
String id = memId(group, text);
JSONObject m = meta.optJSONObject(id);
if (m == null) {
m = new JSONObject();
m.put("status", "confirmed");
m.put("obs", 1);
m.put("ts", System.currentTimeMillis());
}
m.put("ugroup", ugroup);
meta.put(id, m);
saveMemMeta(ctx, meta);
} catch (Throwable ignored) {
}
}

/** v1329: 风格结论记进元数据（style/styleKind/
* styleShare/styleBasis），结论即已转正、obs
* 写证据数（不是攒出来的次数）。 */
public static void setStyleMeta(Context ctx,
String group, String text, String style,
String styleKind, int share, String basis,
int evidenceCount) {
if (style == null || style.isEmpty()) return;
try {
JSONObject meta = memMeta(ctx);
String id = memId(group, text);
JSONObject m = meta.optJSONObject(id);
if (m == null) {
m = new JSONObject();
}
m.put("style", style);
m.put("styleKind", styleKind == null ? "" : styleKind);
m.put("styleShare", share);
m.put("styleBasis", basis == null ? "" : basis);
m.put("status", "confirmed");
m.put("obs", evidenceCount);
m.put("ts", System.currentTimeMillis());
if (m.optString("src", "").isEmpty()) {
m.put("src", "风格归纳");
}
if (m.optString("ugroup", "").isEmpty()) {
m.put("ugroup", "娱乐");
}
meta.put(id, m);
saveMemMeta(ctx, meta);
} catch (Throwable ignored) {
}
}

/** v1329: 该条目是不是风格结论（元数据带
* style 标记——喜好页学点列表跳过它，证据收
* 集也不拿它当证据）。 */
public static boolean isStyleEntry(Context ctx,
String group, String text) {
try {
JSONObject m = metaOf(ctx, group, text);
return m != null && m.has("style")
&& !m.optString("style", "").isEmpty();
} catch (Throwable ignored) {
return false;
}
}

/** v1329: 公开的元数据整表回写（StyleReco 删
* 旧结论时用——与 saveMemMeta 同一本账）。 */
public static void saveMemMetaPublic(Context ctx,
JSONObject meta) {
try {
saveMemMeta(ctx, meta);
} catch (Throwable ignored) {
}
}

/** v1316: 台账类条目记次数/最近时间/购买周期
* 进元数据（obs/ts/intervalDays），标题不再嵌
* 后缀。obs 是累计次数，直接写不累加。 */
public static void updateShopMeta(Context ctx,
String group, String text, int obs, long ts,
int intervalDays) {
try {
JSONObject meta = memMeta(ctx);
String id = memId(group, text);
JSONObject m = meta.optJSONObject(id);
if (m == null) {
m = new JSONObject();
m.put("status", "confirmed");
m.put("obs", 0);
}
if (obs > 0) m.put("obs", obs);
if (ts > 0) m.put("ts", ts);
if (intervalDays > 0) m.put("intervalDays",
intervalDays);
meta.put(id, m);
saveMemMeta(ctx, meta);
} catch (Throwable ignored) {
}
}

/** v1316: 自学新候选的落库口——直接进记忆本，
* 不再另存学点。同一条（归一化标题）只留一条，
* 后面只更新最近日期与次数：obs+1、来源并集、
* ts=现在；暂定态攒够证据（obs≥3 或来源≥2）
* 转正。domain 只在元数据没有 ugroup 时写入。
* 返回 memId，失败返回空。 */
public static String addMemoryEvidence(Context ctx,
String group, String text, String sub, String domain,
String source, String origin) {
try {
if (ctx == null || group == null || text == null) {
return "";
}
String g = group;
if (!"habits".equals(g) && !"places".equals(g)
&& !"daily".equals(g) && !"people".equals(g)
&& !"pending".equals(g)) {
g = "habits";
}
String t = text.trim();
if (t.isEmpty()) return "";
if ("habits".equals(g)) {
t = canonicalHabitTitle(t, sub);
}
if (t.isEmpty()) return "";
org.json.JSONObject mem = AiMemory.load(ctx);
org.json.JSONArray arr = mem.optJSONArray(g);
if (arr == null) {
arr = new org.json.JSONArray();
mem.put(g, arr);
}
String norm = normTitle(t);
JSONObject meta = memMeta(ctx);
boolean memChanged = false;
for (int i = 0; i < arr.length(); i++) {
JSONObject e = arr.optJSONObject(i);
if (e == null) continue;
// v1361: 合并比较先按归一化标题比（常听去歌手、常用APP 走别名，脏标题的老条目也能对上干净名）。
String eNorm = "habits".equals(g)
? normTitle(canonicalHabitTitle(
e.optString("text", ""), e.optString("sub", "")))
: normTitle(e.optString("text", ""));
if (!norm.equals(eNorm)) continue;
String oldText = e.optString("text", "");
String oldId = memId(g, oldText);
String newId = memId(g, t);
JSONObject m = meta.optJSONObject(oldId);
if (m == null) m = meta.optJSONObject(newId);
boolean hadMeta = m != null;
if (m == null) {
m = new JSONObject();
m.put("src", origin == null ? "" : origin);
m.put("status", "confirmed");
m.put("obs", 0);
}
int obs = m.optInt("obs", 0) + 1;
m.put("obs", obs);
m.put("ts", System.currentTimeMillis());
JSONArray srcs = m.optJSONArray("srcs");
if (srcs == null) srcs = new JSONArray();
if (source != null && !source.isEmpty()) {
boolean has = false;
for (int j = 0; j < srcs.length(); j++) {
if (source.equals(srcs.optString(j))) {
has = true;
}
}
if (!has) srcs.put(source);
}
m.put("srcs", srcs);
// v1361: 来源日期账——并条后来源行同时保留各来源与日期（先记老条目自己的来源与 since，再记这次新来的来源）。
noteSrcDate(m, m.optString("src", ""),
e.optString("since", ""),
sinceMs(e.optString("since", "")));
if (source != null && !source.isEmpty()
&& !"judge".equals(source)
&& !source.equals(m.optString("src", ""))) {
noteSrcDate(m, source, todayOf(0),
System.currentTimeMillis());
}
if ("tentative".equals(m.optString("status"))
&& (obs >= 3 || srcs.length() >= 2)) {
// v1361: 转正间隔门——不足 1 小时不翻，留暂定等扫尾补转；风格结论（origin=style）不受门限制，直接转、不占间隔。
if ("style".equals(origin)
|| tryConfirmNow(ctx, newId)) {
m.put("status", "confirmed");
FileLog.i("XinyuEnh memory confirmed"
+ " group=" + g);
} else {
FileLog.i("XinyuEnh memory confirm queued"
+ " group=" + g);
}
}
if (m.optString("ugroup", "").isEmpty()
&& isValidUgroup(domain)) {
m.put("ugroup", domain);
}
if (!oldId.equals(newId)) {
meta.remove(oldId);
}
meta.put(newId, m);
saveMemMeta(ctx, meta);
if (!t.equals(oldText)) {
e.put("text", t);
AiMemory.save(ctx, mem);
}
return newId;
}
JSONObject e = new JSONObject();
e.put("text", t);
e.put("since", todayOf(0));
if (sub != null && !sub.isEmpty()) {
e.put("sub", sub);
}
arr.put(e);
AiMemory.save(ctx, mem);
JSONObject m = new JSONObject();
m.put("src", origin == null ? "" : origin);
m.put("status", "tentative");
m.put("obs", 1);
m.put("ts", System.currentTimeMillis());
if (isValidUgroup(domain)) m.put("ugroup", domain);
JSONArray srcs = new JSONArray();
if (source != null && !source.isEmpty()) {
srcs.put(source);
}
m.put("srcs", srcs);
meta.put(memId(g, t), m);
saveMemMeta(ctx, meta);
return memId(g, t);
} catch (Throwable th) {
return "";
}
}

/** v1316: 自学习点并进记忆本（迁移与同步共用）。
* 同一条（归一化标题）合并：obs 累加、来源并集、
* ts 取最新、有一方已转正即转正；没有才新建条目
* （新建的打 fromSelf，清除学到的记忆点时只清
* 这些、不动以前的旧条目）。返回 2=新建、1=合
* 并、0=丢弃（空标题）。 */
public static int mergePointIntoMemory(Context ctx,
JSONObject p) {
try {
if (ctx == null || p == null) return 0;
String text = p.optString("text", "").trim();
if (text.isEmpty()) return 0;
String group = p.optString("group", "");
if (!"habits".equals(group)
&& !"daily".equals(group)) {
group = "habits";
}
String t = text;
if ("habits".equals(group)) {
t = canonicalHabitTitle(text,
p.optString("sub", ""));
}
if (t.isEmpty()) return 0;
int evidence = p.optInt("evidence", 1);
if (evidence < 1) evidence = 1;
long lastSeen = p.optLong("lastSeen", 0);
String domain = p.optString("domain", "");
String sub = p.optString("sub", "");
String origin = p.optString("origin", "");
JSONArray srcs = p.optJSONArray("sources");
org.json.JSONObject mem = AiMemory.load(ctx);
org.json.JSONArray arr = mem.optJSONArray(group);
if (arr == null) {
arr = new org.json.JSONArray();
mem.put(group, arr);
}
String norm = normTitle(t);
JSONObject meta = memMeta(ctx);
for (int i = 0; i < arr.length(); i++) {
JSONObject e = arr.optJSONObject(i);
if (e == null) continue;
// v1361: 合并比较先按归一化标题比（常听去歌手、常用APP 走别名，脏标题的老条目也能对上干净名）。
String eNorm = "habits".equals(group)
? normTitle(canonicalHabitTitle(
e.optString("text", ""), e.optString("sub", "")))
: normTitle(e.optString("text", ""));
if (!norm.equals(eNorm)) continue;
String oldText = e.optString("text", "");
String oldId = memId(group, oldText);
String newId = memId(group, t);
JSONObject m = meta.optJSONObject(oldId);
if (m == null) m = meta.optJSONObject(newId);
if (m == null) {
m = new JSONObject();
m.put("src", origin);
m.put("status", "confirmed");
m.put("obs", 0);
}
int obs = m.optInt("obs", 0) + evidence;
m.put("obs", obs);
long ts = m.optLong("ts", 0);
if (lastSeen > ts) m.put("ts", lastSeen);
JSONArray ms = m.optJSONArray("srcs");
if (ms == null) ms = new JSONArray();
if (srcs != null) {
for (int j = 0; j < srcs.length(); j++) {
String s = srcs.optString(j, "");
if (s.isEmpty()) continue;
boolean has = false;
for (int k = 0; k < ms.length(); k++) {
if (s.equals(ms.optString(k))) has = true;
}
if (!has) ms.put(s);
}
}
m.put("srcs", ms);
// v1361: 来源日期账——并条后来源行同时保留各来源与日期。
noteSrcDate(m, m.optString("src", ""),
e.optString("since", ""),
sinceMs(e.optString("since", "")));
if (origin != null && !origin.isEmpty()
&& !origin.equals(m.optString("src", ""))) {
noteSrcDate(m, origin, todayOf(lastSeen),
lastSeen > 0 ? lastSeen
: System.currentTimeMillis());
}
boolean wasConfirmed = "confirmed".equals(
m.optString("status"));
boolean confirmed = wasConfirmed
|| "confirmed".equals(p.optString("status"))
|| obs >= 3 || ms.length() >= 2;
// v1361: 转正间隔门——本来已转正的不动，新翻的才过门；不足 1 小时留暂定等扫尾补转。
if (confirmed && !wasConfirmed
&& !tryConfirmNow(ctx, newId)) {
confirmed = false;
}
m.put("status", confirmed ? "confirmed"
: "tentative");
if (m.optString("ugroup", "").isEmpty()
&& isValidUgroup(domain)) {
m.put("ugroup", domain);
}
if (m.optString("src", "").isEmpty()
&& origin != null && !origin.isEmpty()) {
m.put("src", origin);
}
if (!oldId.equals(newId)) {
meta.remove(oldId);
}
meta.put(newId, m);
saveMemMeta(ctx, meta);
if (!t.equals(oldText)) {
e.put("text", t);
AiMemory.save(ctx, mem);
}
return 1;
}
JSONObject e = new JSONObject();
e.put("text", t);
e.put("since", todayOf(lastSeen));
if (!sub.isEmpty()) e.put("sub", sub);
arr.put(e);
AiMemory.save(ctx, mem);
JSONObject m = new JSONObject();
m.put("src", origin);
m.put("obs", evidence);
m.put("ts", lastSeen > 0 ? lastSeen
: System.currentTimeMillis());
if (isValidUgroup(domain)) m.put("ugroup", domain);
JSONArray ms = new JSONArray();
if (srcs != null) {
for (int j = 0; j < srcs.length(); j++) {
String s = srcs.optString(j, "");
if (!s.isEmpty()) ms.put(s);
}
}
// v1361: 转正间隔门——新条目生来就够格转正的也过门；不足 1 小时先生暂定、进队等扫尾补转。
boolean wouldConfirm = "confirmed".equals(
p.optString("status")) || evidence >= 3
|| ms.length() >= 2;
boolean confirmed = wouldConfirm
&& tryConfirmNow(ctx, memId(group, t));
m.put("status", confirmed ? "confirmed"
: "tentative");
m.put("srcs", ms);
m.put("fromSelf", true);
meta.put(memId(group, t), m);
saveMemMeta(ctx, meta);
return 2;
} catch (Throwable th) {
return 0;
}
}

/** v1361: 一次性并掉记忆本里已有的重复条目（美团/美团外卖、同一首歌两条）：同归一化标题只留一条，obs 相加、来源并集（含各来源日期）、留较早的 since、有一方已转正即转正；被并掉的条目与元数据删掉。只跑一次（旗在 flymebobo_confirm_gate），跑完才落旗。 */
public static void dedupeExistingOnce(Context ctx) {
if (ctx == null) return;
try {
android.content.SharedPreferences gp = gatePrefs(ctx);
if (gp.getBoolean(GATE_KEY_DEDUPE, false)) return;
JSONObject mem = AiMemory.load(ctx);
JSONArray arr = mem.optJSONArray("habits");
if (arr == null) {
gp.edit().putBoolean(GATE_KEY_DEDUPE,
true).apply();
return;
}
JSONObject meta = memMeta(ctx);
java.util.Map<String, java.util.List<Integer>> groups =
new java.util.LinkedHashMap<>();
for (int i = 0; i < arr.length(); i++) {
JSONObject e = arr.optJSONObject(i);
if (e == null) continue;
String t = e.optString("text", "");
if (t.isEmpty()) continue;
String key = normTitle(canonicalHabitTitle(t,
e.optString("sub", "")));
java.util.List<Integer> g = groups.get(key);
if (g == null) {
g = new java.util.ArrayList<>();
groups.put(key, g);
}
g.add(i);
}
int merged = 0;
java.util.Set<Integer> removeIdx =
new java.util.HashSet<>();
for (java.util.Map.Entry<String,
java.util.List<Integer>> en : groups.entrySet()) {
java.util.List<Integer> idxs = en.getValue();
if (idxs.size() < 2) continue;
String key = en.getKey();
int keep = idxs.get(0);
for (int idx : idxs) {
JSONObject e = arr.optJSONObject(idx);
if (e != null && key.equals(normTitle(
e.optString("text", "")))) {
keep = idx;
break;
}
}
JSONObject ke = arr.optJSONObject(keep);
if (ke == null) continue;
String keepText = ke.optString("text", "");
String keepSince = ke.optString("since", "");
JSONObject km = meta.optJSONObject(
memId("habits", keepText));
if (km == null) {
km = new JSONObject();
km.put("status", "confirmed");
km.put("obs", 0);
}
// 目标 id 下若另有元数据（条目已删剩的），先并进来。
JSONObject kmFinal = meta.optJSONObject(
memId("habits", key));
if (kmFinal != null && kmFinal != km) {
km.put("obs", km.optInt("obs", 0)
+ kmFinal.optInt("obs", 0));
if ("confirmed".equals(
kmFinal.optString("status"))) {
km.put("status", "confirmed");
}
JSONArray fs = kmFinal.optJSONArray("srcs");
if (fs != null) {
JSONArray cs = km.optJSONArray("srcs");
if (cs == null) cs = new JSONArray();
for (int j = 0; j < fs.length(); j++) {
String s = fs.optString(j, "");
if (s.isEmpty()) continue;
boolean has = false;
for (int k = 0; k < cs.length(); k++) {
if (s.equals(cs.optString(k))) {
has = true;
break;
}
}
if (!has) cs.put(s);
}
km.put("srcs", cs);
}
}
int obs = km.optInt("obs", 0);
boolean confirmed = "confirmed".equals(
km.optString("status"));
JSONArray srcs = km.optJSONArray("srcs");
if (srcs == null) srcs = new JSONArray();
long keepTs = km.optLong("ts", 0);
noteSrcDate(km, km.optString("src", ""),
keepSince, sinceMs(keepSince));
for (int idx : idxs) {
if (idx == keep) continue;
JSONObject e = arr.optJSONObject(idx);
if (e == null) continue;
String ot = e.optString("text", "");
JSONObject om = meta.optJSONObject(
memId("habits", ot));
if (om != null) {
obs += om.optInt("obs", 0);
if ("confirmed".equals(om.optString("status"))) {
confirmed = true;
}
JSONArray os = om.optJSONArray("srcs");
if (os != null) {
for (int j = 0; j < os.length(); j++) {
String s = os.optString(j, "");
if (s.isEmpty()) continue;
boolean has = false;
for (int k = 0; k < srcs.length(); k++) {
if (s.equals(srcs.optString(k))) {
has = true;
break;
}
}
if (!has) srcs.put(s);
}
}
noteSrcDate(km, om.optString("src", ""),
e.optString("since", ""),
sinceMs(e.optString("since", "")));
long ots = om.optLong("ts", 0);
if (ots > keepTs) keepTs = ots;
meta.remove(memId("habits", ot));
}
String osince = e.optString("since", "");
if (!osince.isEmpty() && (keepSince.isEmpty()
|| osince.compareTo(keepSince) < 0)) {
keepSince = osince;
}
removeIdx.add(idx);
merged++;
}
km.put("obs", obs);
km.put("srcs", srcs);
km.put("status", confirmed ? "confirmed"
: "tentative");
if (keepTs > 0) km.put("ts", keepTs);
if (!keepText.equals(key)) {
ke.put("text", key);
meta.remove(memId("habits", keepText));
}
meta.put(memId("habits", key), km);
ke.put("since", keepSince);
}
if (!removeIdx.isEmpty()) {
JSONArray next = new JSONArray();
for (int i = 0; i < arr.length(); i++) {
if (removeIdx.contains(i)) continue;
JSONObject e = arr.optJSONObject(i);
if (e == null) continue;
next.put(e);
}
mem.put("habits", next);
AiMemory.save(ctx, mem);
}
saveMemMeta(ctx, meta);
gp.edit().putBoolean(GATE_KEY_DEDUPE, true).apply();
FileLog.i("XinyuEnh dedupe1361 merged=" + merged);
} catch (Throwable th) {
FileLog.i("XinyuEnh dedupe1361 fail " + th);
}
}

private static String todayOf(long ms) {
if (ms <= 0) ms = System.currentTimeMillis();
return new java.text.SimpleDateFormat("yyyy-MM-dd",
java.util.Locale.US).format(new java.util.Date(ms));
}

private static long sinceMs(String since) {
try {
if (since == null || since.isEmpty()) return 0;
java.util.Date d = new java.text.SimpleDateFormat(
"yyyy-MM-dd", java.util.Locale.US).parse(since);
return d == null ? 0 : d.getTime();
} catch (Throwable ignored) {
return 0;
}
}

private static int parseHabitCount(String text) {
try {
java.util.regex.Matcher m = java.util.regex.Pattern
.compile("已出现\\s*(\\d+)\\s*次")
.matcher(text == null ? "" : text);
if (m.find()) return Integer.parseInt(m.group(1));
} catch (Throwable ignored) {
}
return 0;
}

private static long parseHabitDateMs(String text) {
try {
java.util.regex.Matcher m = java.util.regex.Pattern
.compile("最近\\s*(\\d+)月(\\d+)日")
.matcher(text == null ? "" : text);
if (!m.find()) return 0;
int mo = Integer.parseInt(m.group(1));
int da = Integer.parseInt(m.group(2));
java.util.Calendar c =
java.util.Calendar.getInstance();
int year = c.get(java.util.Calendar.YEAR);
int curMo = c.get(java.util.Calendar.MONTH) + 1;
if (mo > curMo) year--;
c.set(year, mo - 1, da, 0, 0, 0);
c.set(java.util.Calendar.MILLISECOND, 0);
return c.getTimeInMillis();
} catch (Throwable ignored) {
}
return 0;
}

private static int parseHabitInterval(String text) {
try {
java.util.regex.Matcher m = java.util.regex.Pattern
.compile("约\\s*(\\d+)\\s*天一买")
.matcher(text == null ? "" : text);
if (m.find()) return Integer.parseInt(m.group(1));
} catch (Throwable ignored) {
}
return 0;
}

/** v1316: 一次性去后缀＋合重——标题里的「（已出
* 现 N 次，最近…）」去掉，次数与日期进元数据；
* 同一条（归一化标题）合成一条（次数相加、日期
* 取最新、来源留第一个非空的、有一方已转正即转
* 正、无元数据的旧条目按已转正）。幂等，可重复
* 跑。返回 {去后缀条数, 合并掉条数}。 */
public static int[] stripSuffixes1316(Context ctx) {
int stripped = 0;
int merged = 0;
try {
if (ctx == null) return new int[]{0, 0};
org.json.JSONObject mem = AiMemory.load(ctx);
JSONObject meta = memMeta(ctx);
String[] groups = {"habits", "places", "daily"};
boolean memChanged = false;
boolean metaChanged = false;
for (String g : groups) {
JSONArray arr = mem.optJSONArray(g);
if (arr == null) continue;
java.util.Map<String, java.util.List<Integer>>
byTitle = new java.util.LinkedHashMap<>();
for (int i = 0; i < arr.length(); i++) {
JSONObject e = arr.optJSONObject(i);
if (e == null) continue;
String t = e.optString("text", "");
if (t.isEmpty()) continue;
String k = normTitle(t);
java.util.List<Integer> l = byTitle.get(k);
if (l == null) {
l = new java.util.ArrayList<>();
byTitle.put(k, l);
}
l.add(i);
}
java.util.List<Integer> removeIdx =
new java.util.ArrayList<>();
for (java.util.Map.Entry<String,
java.util.List<Integer>> en : byTitle.entrySet()) {
java.util.List<Integer> idx = en.getValue();
String norm = en.getKey();
int totalObs = 0;
long maxTs = 0;
String src = "";
boolean confirmed = false;
boolean corrected = false;
String ugroup = "";
boolean fromSelf = false;
int intervalDays = 0;
int keptPos = -1;
long keptTs = -1;
boolean anyNoMeta = false;
boolean anySuffix = false;
for (int pos : idx) {
JSONObject e = arr.optJSONObject(pos);
if (e == null) continue;
String full = e.optString("text", "");
int embCount = parseHabitCount(full);
long embDate = parseHabitDateMs(full);
int embIv = parseHabitInterval(full);
JSONObject m = meta.optJSONObject(
memId(g, full));
int mObs = m == null ? 0
: m.optInt("obs", 0);
long mTs = m == null ? 0
: m.optLong("ts", 0);
long sMs = sinceMs(e.optString("since", ""));
totalObs += embCount > 0 ? embCount
: (mObs > 0 ? mObs : 1);
long ts = Math.max(mTs,
Math.max(embDate, sMs));
if (ts > maxTs) maxTs = ts;
if (m == null) {
anyNoMeta = true;
} else {
String s = m.optString("src", "");
if (src.isEmpty() && s != null
&& !s.isEmpty()
&& !"早先记下的（来源未标注）"
.equals(s)) {
src = s;
}
if ("confirmed".equals(
m.optString("status"))) {
confirmed = true;
}
if (m.optBoolean("corrected", false)) {
corrected = true;
}
String ug = m.optString("ugroup", "");
if (ugroup.isEmpty()
&& isValidUgroup(ug)) {
ugroup = ug;
}
if (m.optBoolean("fromSelf", false)) {
fromSelf = true;
}
int iv = m.optInt("intervalDays", 0);
if (iv > intervalDays) intervalDays = iv;
}
if (embIv > intervalDays) {
intervalDays = embIv;
}
if (ts > keptTs) {
keptTs = ts;
keptPos = pos;
}
if (full.indexOf("（已出现") >= 0) {
anySuffix = true;
stripped++;
}
}
if (keptPos < 0) continue;
boolean needWrite = anySuffix
|| idx.size() > 1 || anyNoMeta;
if (!needWrite) continue;
JSONObject kept = arr.optJSONObject(keptPos);
if (kept == null) continue;
String keptText = kept.optString("text", "");
if (!norm.equals(keptText)) {
kept.put("text", norm);
memChanged = true;
}
kept.put("since", maxTs > 0 ? todayOf(maxTs)
: kept.optString("since", todayOf(0)));
memChanged = true;
String newId = memId(g, norm);
JSONObject nm = new JSONObject();
nm.put("src", src);
nm.put("status", (confirmed || anyNoMeta)
? "confirmed" : "tentative");
nm.put("obs", totalObs);
if (maxTs > 0) nm.put("ts", maxTs);
if (!ugroup.isEmpty()) nm.put("ugroup", ugroup);
if (corrected) nm.put("corrected", true);
if (fromSelf) nm.put("fromSelf", true);
if (intervalDays > 0) {
nm.put("intervalDays", intervalDays);
}
for (int pos : idx) {
JSONObject e = arr.optJSONObject(pos);
if (e == null) continue;
String full = e.optString("text", "");
meta.remove(memId(g, full));
if (pos != keptPos) {
removeIdx.add(pos);
noteCorrection(ctx, g, full, norm,
"v1316 记忆统一：去后缀合并");
merged++;
}
}
meta.put(newId, nm);
metaChanged = true;
}
java.util.Collections.sort(removeIdx,
java.util.Collections.reverseOrder());
for (int pos : removeIdx) {
arr.remove(pos);
memChanged = true;
}
}
if (memChanged) AiMemory.save(ctx, mem);
if (metaChanged) saveMemMeta(ctx, meta);
FileLog.i("Unify1316 strip stripped=" + stripped
+ " merged=" + merged);
} catch (Throwable th) {
FileLog.i("Unify1316 strip fail " + th);
}
return new int[]{stripped, merged};
}

/** v1316: 清除学到的记忆点（我的喜好页「清除学
* 到的记忆点」）——删掉迁移进来打了 fromSelf 的
* 记忆本条目及元数据，不动以前的旧条目。返回清
* 掉的条数。 */
public static int clearLearned1316(Context ctx) {
int n = 0;
try {
if (ctx == null) return 0;
org.json.JSONObject mem = AiMemory.load(ctx);
JSONObject meta = memMeta(ctx);
String[] groups = {"habits", "places", "daily"};
boolean memChanged = false;
boolean metaChanged = false;
for (String g : groups) {
JSONArray arr = mem.optJSONArray(g);
if (arr == null) continue;
for (int i = arr.length() - 1; i >= 0; i--) {
JSONObject e = arr.optJSONObject(i);
if (e == null) continue;
String t = e.optString("text", "");
JSONObject m = meta.optJSONObject(memId(g, t));
if (m != null && m.optBoolean("fromSelf", false)) {
arr.remove(i);
meta.remove(memId(g, t));
n++;
memChanged = true;
metaChanged = true;
}
}
}
if (memChanged) AiMemory.save(ctx, mem);
if (metaChanged) saveMemMeta(ctx, meta);
} catch (Throwable ignored) {
}
return n;
}

/** v1316: 重分写元数据——条目改名时元数据键跟
* 着搬（旧键删掉），再记 ugroup；没元数据的旧
* 条目按已转正建一条。 */
public static void applyUnifyMeta(Context ctx,
String group, String oldText, String newText,
String ugroup) {
try {
if (!isValidUgroup(ugroup)) return;
JSONObject meta = memMeta(ctx);
String oldId = memId(group, oldText);
String newId = memId(group, newText);
JSONObject m = meta.optJSONObject(oldId);
if (m == null) m = meta.optJSONObject(newId);
if (m == null) {
m = new JSONObject();
m.put("status", "confirmed");
m.put("obs", 1);
m.put("ts", System.currentTimeMillis());
}
m.put("ugroup", ugroup);
if (!oldId.equals(newId)) {
meta.remove(oldId);
}
meta.put(newId, m);
saveMemMeta(ctx, meta);
} catch (Throwable ignored) {
}
}

/** v1316: 删一条元数据（条目摘掉时跟进）。 */
public static void removeMeta(Context ctx, String group,
String text) {
try {
JSONObject meta = memMeta(ctx);
meta.remove(memId(group, text));
saveMemMeta(ctx, meta);
} catch (Throwable ignored) {
}
}

/** v1316: 元数据键跟条目标题搬家（同步归一化
* 标题时用；字段原样保留）。 */
public static void moveMeta(Context ctx, String group,
String oldText, String newText) {
try {
if (oldText == null || newText == null
|| oldText.equals(newText)) return;
JSONObject meta = memMeta(ctx);
String oldId = memId(group, oldText);
String newId = memId(group, newText);
JSONObject m = meta.optJSONObject(oldId);
if (m == null) return;
meta.remove(oldId);
meta.put(newId, m);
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
