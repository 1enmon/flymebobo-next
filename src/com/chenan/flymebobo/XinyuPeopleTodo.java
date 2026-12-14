package com.chenan.flymebobo;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** v1207 心语再进一层：按人记事 + 待办跟进的派生与
* 结构化账。记忆本体仍是 AiMemory 一本账；本类只在
* flymebobo_xinyu_enh 独立册里存关系订正、待办结构、
* 拒绝静默与充电阈值/边沿，不新开记忆账。 */
public class XinyuPeopleTodo {

public static final class Fact {
public String group;
public String text;
public String source;
public boolean tentative;
public String since;
}

public static final class Person {
public String name;
public String relation = "";
public String entryText = "";
public String source = "";
public boolean tentative = true;
public boolean relationTentative = true;
public int count;
public long lastTs;
// v1226 关系主动询问：观察次数/条目日期/同名多
// 条目推断出的不同关系（矛盾信号）。
public int obs;
public String since = "";
public final List<String> altRelations = new ArrayList<>();
public final List<Fact> facts = new ArrayList<>();
}

public static final class PeopleView {
public final List<Person> people = new ArrayList<>();
public int unknownCount;
public int entryCount;
public int tentativeCount;
}

public static final class Todo {
public String id;
public String title;
public String pendingText;
public long dueAt;
public long remindAt;
public long createdAt;
public long doneAt;
public long snoozeUntil;
public long lastRemindAt;
public int remindCount;
public String sourceKind = "";
public String sourceText = "";
public String person = "";
public String status = "tentative"; // tentative/open/done/rejected/deleted
public String lead = "";
}

private static SharedPreferences prefs(Context ctx) {
return XinyuEnh.prefs(ctx);
}

public static boolean sensitive(String s) {
if (s == null) return false;
String t = s.replaceAll("\\s+", "");
String[] words = {"验证码", "校验码", "取件码", "取餐码",
"票号", "检票口", "座位号", "身份证", "银行卡",
"密码", "支付密码", "动态口令"};
for (String w: words) if (t.contains(w)) return true;
// 长数字串（码/卡号/票号形态）不进按人记忆。
return Pattern.compile("\\d{8,}").matcher(t).find();
}

private static String cleanName(String s) {
if (s == null) return "";
String t = s.trim().replaceAll("[：:，,。；;、\\s]+$", "");
if (t.length() > 16) t = t.substring(0, 16);
return t;
}

public static String personNameOf(String entry) {
if (entry == null) return "";
String t = entry.trim();
String[] seps = {" · ", "·", "•", "：", ":", "，", ",", " - "};
for (String sep: seps) {
int i = t.indexOf(sep);
if (i >= 2 && i <= 16) return cleanName(t.substring(0, i));
}
if (t.length() >= 2 && t.length() <= 12) return cleanName(t);
Matcher m = Pattern.compile("^([^\\s，。；：:]{2,12})").matcher(t);
return m.find()? cleanName(m.group(1)): "";
}

private static String inferRelation(String name, String entry) {
String t = entry == null? "": entry;
String[][] rules = {
{"妈妈", "妈妈"}, {"母亲", "妈妈"}, {"爸爸", "爸爸"},
{"父亲", "爸爸"}, {"老婆", "老婆"}, {"妻子", "老婆"},
{"老公", "老公"}, {"丈夫", "老公"}, {"女儿", "女儿"},
{"儿子", "儿子"}, {"姐姐", "姐姐"}, {"哥哥", "哥哥"},
{"妹妹", "妹妹"}, {"弟弟", "弟弟"}, {"奶奶", "奶奶"},
{"爷爷", "爷爷"}, {"外婆", "外婆"}, {"外公", "外公"},
{"同事", "同事"}, {"领导", "领导"}, {"老板", "老板"},
{"客户", "客户"}, {"朋友", "朋友"}, {"球友", "球友"},
{"同学", "同学"}, {"老师", "老师"}, {"邻居", "邻居"},
{"房东", "房东"}, {"快递员", "快递员"}};
for (String[] r: rules) {
if (name.equals(r[0]) || t.contains(r[0])) return r[1];
}
return "";
}

private static JSONObject overrides(Context ctx) {
try {
return new JSONObject(prefs(ctx).getString(
"peopleOverrides", "{}"));
} catch (Throwable t) {
return new JSONObject();
}
}

private static Set<String> blockedPeople(Context ctx) {
Set<String> out = new HashSet<>();
try {
JSONArray a = new JSONArray(prefs(ctx).getString(
"peopleBlocked", "[]"));
for (int i = 0; i < a.length(); i++) out.add(a.optString(i));
} catch (Throwable ignored) {
}
return out;
}

public static PeopleView people(Context ctx) {
PeopleView view = new PeopleView();
JSONObject mem = AiMemory.load(ctx);
JSONObject ov = overrides(ctx);
Set<String> blocked = blockedPeople(ctx);
Map<String, Person> map = new HashMap<>();
for (String k: AiMemory.KEYS) {
JSONArray a = mem.optJSONArray(k);
if (a!= null) view.entryCount += a.length();
}
JSONArray pe = mem.optJSONArray("people");
if (pe!= null) {
for (int i = 0; i < pe.length(); i++) {
JSONObject e = pe.optJSONObject(i);
if (e == null) continue;
String text = e.optString("text", "").trim();
if (text.isEmpty() || sensitive(text)) continue;
String name = personNameOf(text);
if (name.length() < 2 || blocked.contains(name)) continue;
Person p = map.get(name);
if (p == null) {
p = new Person();
p.name = name;
map.put(name, p);
}
p.entryText = text;
p.source = XinyuEnh.sourceOf(ctx, "people", text);
p.tentative = XinyuEnh.isTentative(ctx, "people", text);
JSONObject meta = XinyuEnh.metaOf(ctx, "people", text);
p.obs = meta == null? 3: meta.optInt("obs", 1);
String since = e.optString("since", "");
if (!since.isEmpty()
&& (p.since.isEmpty() || since.compareTo(p.since) < 0)) {
p.since = since;
}
String alt = inferRelation(name, text);
if (!alt.isEmpty() && !p.altRelations.contains(alt)) {
p.altRelations.add(alt);
}
JSONObject o = ov.optJSONObject(name);
if (o!= null &&!o.optString("relation").isEmpty()) {
p.relation = o.optString("relation");
p.relationTentative = false;
p.tentative = false;
p.source = "你亲手教的";
} else {
p.relation = inferRelation(name, text);
p.relationTentative = p.tentative || p.relation.isEmpty();
}
}
}
// 常联系人台账只提供频次/最近出现；出现太少且
// 没进记忆本的人只聚合为「还不认识的人」。
try {
SharedPreferences places = ctx.getSharedPreferences(
"flymebobo_places", Context.MODE_PRIVATE);
JSONArray ledger = new JSONArray(places.getString(
"peopleLedger", "[]"));
for (int i = 0; i < ledger.length(); i++) {
JSONObject o = ledger.optJSONObject(i);
if (o == null) continue;
String name = cleanName(o.optString("name", ""));
if (name.length() < 2 || blocked.contains(name)) continue;
int count = o.optInt("count", 0);
long last = o.optLong("lastTs", 0);
Person p = map.get(name);
if (p == null) {
if (count < 3) {
view.unknownCount++;
continue;
}
p = new Person();
p.name = name;
p.source = "常联系人台账 · 出现 " + count + " 次";
p.tentative = true;
p.relationTentative = true;
JSONObject oo = ov.optJSONObject(name);
if (oo!= null &&!oo.optString("relation").isEmpty()) {
p.relation = oo.optString("relation");
p.relationTentative = false;
p.tentative = false;
p.source = "你亲手教的";
} else {
p.relation = inferRelation(name, name);
}
map.put(name, p);
}
p.count = Math.max(p.count, count);
p.lastTs = Math.max(p.lastTs, last);
}
} catch (Throwable ignored) {
}
// 散在 pending/daily/habits/places 里、明确带
// 名字且不敏感的事，挂到这个人名下。
for (Person p: map.values()) {
for (String group: AiMemory.KEYS) {
if ("people".equals(group)) continue;
JSONArray a = mem.optJSONArray(group);
if (a == null) continue;
for (int i = 0; i < a.length(); i++) {
JSONObject e = a.optJSONObject(i);
if (e == null) continue;
String text = e.optString("text", "").trim();
if (text.isEmpty() || sensitive(text)
||!text.contains(p.name)) continue;
Fact f = new Fact();
f.group = group;
f.text = text;
f.since = e.optString("since", "");
f.source = XinyuEnh.sourceOf(ctx, group, text);
f.tentative = XinyuEnh.isTentative(ctx, group, text);
p.facts.add(f);
}
}
try {
JSONArray notes = new JSONArray(prefs(ctx).getString(
"peopleDoneNotes", "[]"));
for (int i = 0; i < notes.length(); i++) {
JSONObject o = notes.optJSONObject(i);
if (o != null && p.name.equals(o.optString("name"))) {
Fact f = new Fact();
f.group = "daily";
f.text = o.optString("text");
f.source = "待办销账留痕";
f.tentative = false;
p.facts.add(f);
}
}
} catch (Throwable ignored) {
}
if (p.tentative || p.relationTentative) view.tentativeCount++;
view.people.add(p);
}
Collections.sort(view.people, new Comparator<Person>() {
@Override
public int compare(Person a, Person b) {
if (a.tentative!= b.tentative) return a.tentative? 1: -1;
if (a.lastTs!= b.lastTs) return a.lastTs > b.lastTs? -1: 1;
return b.count - a.count;
}
});
return view;
}

public static void teachPerson(Context ctx, String name,
String relation) {
name = cleanName(name);
relation = relation == null? "": relation.trim();
if (name.length() < 2 || sensitive(name + relation)) return;
try {
JSONObject ov = overrides(ctx);
JSONObject o = new JSONObject();
o.put("relation", relation);
o.put("ts", System.currentTimeMillis());
ov.put(name, o);
// 教了就解除「不记他」。
JSONArray blocked = new JSONArray(prefs(ctx).getString(
"peopleBlocked", "[]"));
JSONArray kept = new JSONArray();
for (int i = 0; i < blocked.length(); i++) {
if (!name.equals(blocked.optString(i))) {
kept.put(blocked.optString(i));
}
}
prefs(ctx).edit()
.putString("peopleOverrides", ov.toString())
.putString("peopleBlocked", kept.toString())
.apply();

JSONObject mem = AiMemory.load(ctx);
JSONArray a = mem.optJSONArray("people");
if (a == null) {
a = new JSONArray();
mem.put("people", a);
}
String next = relation.isEmpty()? name
: name + " · " + relation;
String old = "";
int idx = -1;
for (int i = 0; i < a.length(); i++) {
JSONObject e = a.optJSONObject(i);
if (e!= null && name.equals(personNameOf(
e.optString("text", "")))) {
idx = i;
old = e.optString("text", "");
break;
}
}
JSONObject entry = idx >= 0? a.optJSONObject(idx)
: new JSONObject();
if (entry == null) entry = new JSONObject();
entry.put("text", next);
if (entry.optString("since").isEmpty()) {
entry.put("since", new SimpleDateFormat(
"yyyy-MM-dd", Locale.CHINA).format(new Date()));
}
if (idx >= 0) a.put(idx, entry);
else a.put(entry);
AiMemory.save(ctx, mem);
XinyuEnh.markTaught(ctx, "people", next);
if (!old.isEmpty() &&!old.equals(next)) {
XinyuEnh.noteCorrection(ctx, "people", old, next,
"你亲手订正关系");
XinyuEnh.deleteMemMark(ctx, "people", old);
}
FileLog.i("XinyuPeople taught");
} catch (Throwable ignored) {
}
}

public static void confirmPerson(Context ctx, Person p) {
if (p == null) return;
if (!p.entryText.isEmpty()) {
XinyuEnh.markTaught(ctx, "people", p.entryText);
}
if (!p.relation.isEmpty()) teachPerson(ctx, p.name, p.relation);
}

public static void blockPerson(Context ctx, String name) {
name = cleanName(name);
if (name.isEmpty()) return;
try {
JSONArray blocked = new JSONArray(prefs(ctx).getString(
"peopleBlocked", "[]"));
boolean has = false;
for (int i = 0; i < blocked.length(); i++) {
if (name.equals(blocked.optString(i))) has = true;
}
if (!has) blocked.put(name);
JSONObject ov = overrides(ctx);
ov.remove(name);
prefs(ctx).edit()
.putString("peopleBlocked", blocked.toString())
.putString("peopleOverrides", ov.toString())
.apply();
JSONObject mem = AiMemory.load(ctx);
JSONArray a = mem.optJSONArray("people");
if (a!= null) {
JSONArray kept = new JSONArray();
for (int i = 0; i < a.length(); i++) {
JSONObject e = a.optJSONObject(i);
if (e == null) continue;
String text = e.optString("text", "");
if (name.equals(personNameOf(text))) {
XinyuEnh.deleteMemMark(ctx, "people", text);
} else {
kept.put(e);
}
}
mem.put("people", kept);
AiMemory.save(ctx, mem);
}
MorningReceiver.xinyuBlock(ctx, "people", name);
FileLog.i("XinyuPeople blocked");
} catch (Throwable ignored) {
}
}


/** v1246 按人记事深化：改资料（改名/改关系）。
 * 待办 person、关系订正、记忆组 people 条目一并
 * 搬；旧 people 条目走矫正留痕 + 删过不学回，
 * 新名走 teachPerson 转正。只改关系时名不动，
 * 同样走 teachPerson。 */
public static void renamePerson(Context ctx,
String oldName, String newName, String newRelation) {
oldName = cleanName(oldName);
newName = cleanName(newName);
newRelation = newRelation == null? "": newRelation.trim();
if (oldName.isEmpty() || newName.isEmpty()
|| sensitive(newName)) return;
if (!oldName.equals(newName)) {
try {
JSONArray arr = todoArray(ctx);
boolean changed = false;
for (int i = 0; i < arr.length(); i++) {
JSONObject o = arr.optJSONObject(i);
if (o!= null && oldName.equals(
o.optString("person"))) {
o.put("person", newName);
changed = true;
}
}
if (changed) saveTodos(ctx, arr);
} catch (Throwable ignored) {
}
// 亲手教的条目与销账留痕按人名归属，一并搬
// 名（不搬就成孤儿：新名页上看不到、旧名
// 页已不存在）。
try {
JSONArray arr = taughtArray(ctx);
boolean changed = false;
for (int i = 0; i < arr.length(); i++) {
JSONObject o = arr.optJSONObject(i);
if (o!= null && oldName.equals(
o.optString("name"))) {
o.put("name", newName);
changed = true;
}
}
if (changed) saveTaught(ctx, arr);
} catch (Throwable ignored) {
}
try {
JSONArray notes = new JSONArray(prefs(ctx)
.getString("peopleDoneNotes", "[]"));
boolean changed = false;
for (int i = 0; i < notes.length(); i++) {
JSONObject o = notes.optJSONObject(i);
if (o!= null && oldName.equals(
o.optString("name"))) {
o.put("name", newName);
changed = true;
}
}
if (changed) prefs(ctx).edit().putString(
"peopleDoneNotes", notes.toString()).apply();
} catch (Throwable ignored) {
}
try {
JSONObject ov = overrides(ctx);
ov.remove(oldName);
prefs(ctx).edit().putString("peopleOverrides",
ov.toString()).apply();
} catch (Throwable ignored) {
}
try {
JSONObject mem = AiMemory.load(ctx);
JSONArray a = mem.optJSONArray("people");
if (a!= null) {
for (int i = 0; i < a.length(); i++) {
JSONObject e = a.optJSONObject(i);
if (e == null) continue;
String oldText = e.optString("text", "");
if (!oldName.equals(personNameOf(oldText))) continue;
String next = newRelation.isEmpty()? newName
: newName + " · " + newRelation;
e.put("text", next);
XinyuEnh.markTaught(ctx, "people", next);
XinyuEnh.deleteMemMark(ctx, "people", oldText);
XinyuEnh.noteCorrection(ctx, "people", oldText,
next, "按人记事里改资料");
}
AiMemory.save(ctx, mem);
}
} catch (Throwable ignored) {
}
}
teachPerson(ctx, newName, newRelation);
}

// ---------- v1226 关系主动询问（wei 定） ----------
// 不明白可以主动询问：关系判不准时在面板里问，
// 不瞎猜装熟。候选三类：A 同名多条目关系矛盾、
// B 暂定久未转正、C 常联系但关系为空。答完走
// teachPerson 转正/纠正；晚点再问冷却 7→30 天，
// 同一人累计问满 3 次不再主动问，答完隔 1 天
// 才问下一个人。账 peopleAsk 与 overrides 同册。

public static final String[] RELATION_OPTS = {
"同事", "朋友", "家人", "同学", "客户", "邻居",
"球友", "领导", "老师"};

public static final class AskCandidate {
public String name;
public String relation = "";
public final List<String> altRelations = new ArrayList<>();
public int count;
public String kind = ""; // conflict/tentative/unknown
}

private static JSONObject peopleAsk(Context ctx) {
try {
return new JSONObject(prefs(ctx).getString(
"peopleAsk", "{}"));
} catch (Throwable t) {
return new JSONObject();
}
}

private static long daysSince(String yyyyMmDd) {
try {
long t = new SimpleDateFormat("yyyy-MM-dd",
Locale.US).parse(yyyyMmDd).getTime();
return (System.currentTimeMillis() - t) / 86400000L;
} catch (Throwable t) {
return -1;
}
}

public static AskCandidate relationAskCandidate(
Context ctx) {
try {
SharedPreferences feats = ctx.getSharedPreferences(
"flymebobo_features", Context.MODE_PRIVATE);
if (!feats.getBoolean("aiTodayLine", true)) {
return null;
}
JSONObject ask = peopleAsk(ctx);
long now = System.currentTimeMillis();
// v1227 wei 定：问题排队一张张问，答完下一张；
// 旧「答完隔 1 天」全局闸撤销，每日上限与冷却
// 归 PanelAsk 通用账管。
PeopleView view = people(ctx);
AskCandidate best = null;
int bestPri = 99;
for (Person p: view.people) {
if (p == null || p.name == null
|| p.name.length() < 2 || sensitive(p.name)) {
continue;
}
if (!p.relationTentative && !p.tentative) {
continue; // 已转正不问
}
JSONObject a = ask.optJSONObject(p.name);
if (a != null) {
if (a.optInt("askCount", 0) >= 3) continue;
if (now < a.optLong("snoozeUntil", 0)) continue;
}
String kind = null;
int pri = 99;
if (p.altRelations.size() >= 2) {
kind = "conflict"; pri = 0;
} else if (!p.relation.isEmpty()
&& p.relationTentative) {
long days = daysSince(p.since);
if ((p.obs == 2 && days >= 7)
|| (p.obs == 1 && days >= 14)) {
kind = "tentative"; pri = 1;
}
} else if (p.relation.isEmpty()
&& p.count >= 12
&& now - p.lastTs < 30L * 86400000L) {
kind = "unknown"; pri = 2;
}
if (kind == null || pri >= bestPri) continue;
AskCandidate c = new AskCandidate();
c.name = p.name;
c.relation = p.relation;
c.altRelations.addAll(p.altRelations);
c.count = p.count;
c.kind = kind;
best = c;
bestPri = pri;
}
return best;
} catch (Throwable t) {
return null;
}
}

/** 面板询问答复落账：act=teach（relation 为选定
 * 关系词）/ block（不记他）/ snooze（晚点再问）。 */
public static void relationAskAnswer(Context ctx,
String name, String act, String relation) {
name = cleanName(name);
if (name.length() < 2) return;
try {
JSONObject ask = peopleAsk(ctx);
JSONObject a = ask.optJSONObject(name);
if (a == null) a = new JSONObject();
int n = a.optInt("askCount", 0) + 1;
a.put("askCount", n);
a.put("lastAskTs", System.currentTimeMillis());
if ("snooze".equals(act)) {
a.put("snoozeUntil", System.currentTimeMillis()
+ (n <= 1? 7L: 30L) * 86400000L);
}
ask.put(name, a);
JSONObject global = new JSONObject();
global.put("lastAnsweredTs",
System.currentTimeMillis());
ask.put("_global", global);
prefs(ctx).edit().putString("peopleAsk",
ask.toString()).apply();
if ("teach".equals(act) && relation != null
&& !relation.trim().isEmpty()) {
teachPerson(ctx, name, relation.trim());
} else if ("block".equals(act)) {
blockPerson(ctx, name);
}
FileLog.i("XinyuPeople ask answer act=" + act);
} catch (Throwable ignored) {
}
}

/** 关系素材：只带本轮文本里明确出现的人。返回
* [提示段, 素材账文本]；没对上人返回空提示 + 明说。 */
public static String[] relationMaterial(Context ctx, String text,
boolean summary) {
String hay = text == null? "": text;
PeopleView view = people(ctx);
List<Person> hit = new ArrayList<>();
for (Person p: view.people) {
if (p.name.length() >= 2 && hay.contains(p.name)) hit.add(p);
if (hit.size() >= 3) break;
}
if (hit.isEmpty()) {
return new String[]{"", "没用上：这轮没对上记忆本里的人"};
}
StringBuilder used = new StringBuilder();
StringBuilder unused = new StringBuilder();
StringBuilder prompt = new StringBuilder();
prompt.append("\n关系参考（只帮你把转告/提醒说得明白，")
.append("不许据此编新事；通知/素材本体优先，")
.append("关系从句可舍）：\n");
for (Person p: hit) {
String rel = p.relation.isEmpty()? "关系还没确认": p.relation;
String state = p.relationTentative? "暂定": "已转正";
prompt.append("- ").append(p.name).append("＝").append(rel)
.append("（").append(state).append("）");
if (used.length() > 0) used.append("；");
used.append(p.name).append("＝").append(rel)
.append("（").append(state).append("）");
int usedFacts = 0;
for (Fact f: p.facts) {
if (usedFacts < 1) {
prompt.append("；相关事：").append(f.text)
.append(f.tentative? "（暂定）": "（已转正）");
used.append(" · ").append(f.text)
.append(f.tentative? "（暂定）": "");
usedFacts++;
} else if (unused.length() < 120) {
if (unused.length() > 0) unused.append("；");
unused.append(f.text);
}
}
prompt.append("\n");
}
prompt.append("分寸：已转正关系可直说（如「你同事")
.append("陈工」）；暂定关系只用名字、不说关系，")
.append("或用「好像是……还没确认」带分寸，绝不装熟；")
.append("暂定的事可提但带「上次提过/可能」，不说死。");
if (summary) {
prompt.append("摘要仍守字数，本体信息优先。");
}
String account = "用了：" + used
+ (unused.length() > 0
? "；没用上：" + unused
: "；没用上：其余记忆条目");
return new String[]{prompt.toString(), account};
}

// ---------- 待办 ----------

private static JSONArray todoArray(Context ctx) {
try {
return new JSONArray(prefs(ctx).getString("todos", "[]"));
} catch (Throwable t) {
return new JSONArray();
}
}

private static void saveTodos(Context ctx, JSONArray a) {
prefs(ctx).edit().putString("todos", a.toString()).apply();
}

private static Todo fromJson(JSONObject o) {
Todo t = new Todo();
t.id = o.optString("id");
t.title = o.optString("title");
t.pendingText = o.optString("pendingText", t.title);
t.dueAt = o.optLong("dueAt");
t.remindAt = o.optLong("remindAt");
t.createdAt = o.optLong("createdAt");
t.doneAt = o.optLong("doneAt");
t.snoozeUntil = o.optLong("snoozeUntil");
t.lastRemindAt = o.optLong("lastRemindAt");
t.remindCount = o.optInt("remindCount");
t.sourceKind = o.optString("sourceKind");
t.sourceText = o.optString("sourceText");
t.person = o.optString("person");
t.status = o.optString("status", "tentative");
t.lead = o.optString("lead");
return t;
}

private static JSONObject toJson(Todo t) throws Exception {
JSONObject o = new JSONObject();
o.put("id", t.id);
o.put("title", t.title);
o.put("pendingText", t.pendingText);
o.put("dueAt", t.dueAt);
o.put("remindAt", t.remindAt);
o.put("createdAt", t.createdAt);
o.put("doneAt", t.doneAt);
o.put("snoozeUntil", t.snoozeUntil);
o.put("lastRemindAt", t.lastRemindAt);
o.put("remindCount", t.remindCount);
o.put("sourceKind", t.sourceKind);
o.put("sourceText", t.sourceText);
o.put("person", t.person);
o.put("status", t.status);
o.put("lead", t.lead);
return o;
}

public static List<Todo> todos(Context ctx) {
syncPending(ctx);
List<Todo> out = new ArrayList<>();
JSONArray a = todoArray(ctx);
for (int i = 0; i < a.length(); i++) {
JSONObject o = a.optJSONObject(i);
if (o!= null) out.add(fromJson(o));
}
Collections.sort(out, new Comparator<Todo>() {
@Override
public int compare(Todo x, Todo y) {
boolean xd = "done".equals(x.status);
boolean yd = "done".equals(y.status);
if (xd!= yd) return xd? 1: -1;
long xa = x.dueAt > 0? x.dueAt: Long.MAX_VALUE;
long ya = y.dueAt > 0? y.dueAt: Long.MAX_VALUE;
if (xa!= ya) return xa < ya? -1: 1;
return x.createdAt < y.createdAt? -1: 1;
}
});
return out;
}

/** v1246: 面板展示位取数——只取一条：已进账的
* 取最急的一条（due 最早），没有已进账的取最
* 新的一条暂定（面板上标“待确认”先挂着）；已
* 销账/已拒绝/已删的不上。返回 null = 卡位不
* 留白、不占位。 */
public static Todo panelTodo(Context ctx) {
try {
Todo bestOpen = null;
Todo bestTent = null;
for (Todo t: todos(ctx)) {
if (t == null || t.title == null
|| t.title.isEmpty()
|| "done".equals(t.status)
|| "rejected".equals(t.status)
|| "deleted".equals(t.status)) continue;
if ("open".equals(t.status)) {
if (bestOpen == null) bestOpen = t;
} else if ("tentative".equals(t.status)) {
if (bestTent == null
|| t.createdAt > bestTent.createdAt) {
bestTent = t;
}
}
}
return bestOpen != null? bestOpen: bestTent;
} catch (Throwable ignored) {
return null;
}
}

/** v1246 一次性迁移：清两条过期待办，走正常
* 销账路子留痕（done()），不直删、不动其他
* 条目；跑过一次即落旗，不再重复。 */
public static synchronized void migrateStale1246(
Context ctx) {
try {
if (XinyuEnh.prefs(ctx).getBoolean(
"todo1246StaleDone", false)) return;
for (Todo t: todos(ctx)) {
if (t == null || t.title == null
|| "done".equals(t.status)
|| "deleted".equals(t.status)
|| "rejected".equals(t.status)) continue;
String hay = t.title + " "
+ (t.sourceText == null? "": t.sourceText);
if (hay.contains("2.6.2 已正式发布")
&& hay.contains("v1229")) {
done(ctx, t.id, "过期 · 随正式版销账");
} else if (hay.contains("早报新闻")
&& hay.contains("超时")) {
done(ctx, t.id, "口径已变 · 早报新闻已取消");
}
}
XinyuEnh.prefs(ctx).edit().putBoolean(
"todo1246StaleDone", true).apply();
} catch (Throwable ignored) {
}
}

public static Todo todoById(Context ctx, String id) {
if (id == null) return null;
JSONArray a = todoArray(ctx);
for (int i = 0; i < a.length(); i++) {
JSONObject o = a.optJSONObject(i);
if (o!= null && id.equals(o.optString("id"))) return fromJson(o);
}
return null;
}

private static void upsert(Context ctx, Todo todo) {
try {
JSONArray a = todoArray(ctx);
boolean found = false;
for (int i = 0; i < a.length(); i++) {
JSONObject o = a.optJSONObject(i);
if (o!= null && todo.id.equals(o.optString("id"))) {
a.put(i, toJson(todo));
found = true;
break;
}
}
if (!found) a.put(toJson(todo));
saveTodos(ctx, a);
} catch (Throwable ignored) {
}
}

private static String norm(String s) {
return s == null? "": s.replaceAll("[\\s，。；：:、·•\\-—_()（）\\[\\]]+", "")
.toLowerCase(Locale.CHINA);
}

private static boolean similar(String a, String b) {
String x = norm(a), y = norm(b);
if (x.isEmpty() || y.isEmpty()) return false;
if (x.equals(y) || x.contains(y) || y.contains(x)) return true;
int hit = 0;
for (int i = 0; i + 1 < x.length(); i++) {
if (y.contains(x.substring(i, i + 2))) hit++;
}
return hit >= Math.max(3, Math.min(x.length(), y.length()) / 3);
}

public static boolean todoRejected(Context ctx, String title) {
try {
JSONArray a = new JSONArray(prefs(ctx).getString(
"todoRejected", "[]"));
for (int i = 0; i < a.length(); i++) {
JSONObject o = a.optJSONObject(i);
if (o!= null && similar(title, o.optString("title"))) {
return true;
}
}
} catch (Throwable ignored) {
}
return false;
}

public static JSONArray rejectedTodos(Context ctx) {
try {
return new JSONArray(prefs(ctx).getString(
"todoRejected", "[]"));
} catch (Throwable t) {
return new JSONArray();
}
}

public static void restoreRejected(Context ctx, String title) {
try {
JSONArray a = rejectedTodos(ctx);
JSONArray b = new JSONArray();
for (int i = 0; i < a.length(); i++) {
JSONObject o = a.optJSONObject(i);
if (o!= null &&!title.equals(o.optString("title"))) b.put(o);
}
prefs(ctx).edit().putString("todoRejected", b.toString()).apply();
} catch (Throwable ignored) {
}
}

private static boolean looksAdOrChat(String s) {
if (s == null) return true;
String[] bad = {"广告", "促销", "优惠券", "限时抢", "直播间",
"群聊", "哈哈", "表情包", "点赞", "关注我们"};
for (String b: bad) if (s.contains(b)) return true;
return false;
}

private static boolean hasAction(String s) {
String[] acts = {"取", "拿", "回", "交", "付", "缴", "开会",
"会议", "预约", "确认", "回复", "带", "买", "办",
"签", "寄", "还", "续", "检查", "参加", "出发"};
for (String a: acts) if (s.contains(a)) return true;
return false;
}

public static long parseDue(String text, long now) {
if (text == null) return 0;
Calendar c = Calendar.getInstance();
c.setTimeInMillis(now);
boolean dateSet = false;
Matcher md = Pattern.compile("(\\d{1,2})月(\\d{1,2})日").matcher(text);
Matcher ymd = Pattern.compile("(20\\d{2})[-/](\\d{1,2})[-/](\\d{1,2})")
.matcher(text);
if (ymd.find()) {
c.set(Calendar.YEAR, Integer.parseInt(ymd.group(1)));
c.set(Calendar.MONTH, Integer.parseInt(ymd.group(2)) - 1);
c.set(Calendar.DAY_OF_MONTH, Integer.parseInt(ymd.group(3)));
dateSet = true;
} else if (md.find()) {
c.set(Calendar.MONTH, Integer.parseInt(md.group(1)) - 1);
c.set(Calendar.DAY_OF_MONTH, Integer.parseInt(md.group(2)));
dateSet = true;
if (c.getTimeInMillis() < now - 86400000L) {
c.add(Calendar.YEAR, 1);
}
} else if (text.contains("后天")) {
c.add(Calendar.DAY_OF_YEAR, 2);
dateSet = true;
} else if (text.contains("明天") || text.contains("明早")
|| text.contains("明晚")) {
c.add(Calendar.DAY_OF_YEAR, 1);
dateSet = true;
} else if (text.contains("今天") || text.contains("今晚")
|| text.contains("今早")) {
dateSet = true;
} else if (text.contains("周末")) {
int dow = c.get(Calendar.DAY_OF_WEEK);
int add = (Calendar.SATURDAY - dow + 7) % 7;
if (add == 0) add = 7;
c.add(Calendar.DAY_OF_YEAR, add);
dateSet = true;
}
Matcher hm = Pattern.compile("(\\d{1,2})[:：](\\d{2})").matcher(text);
Matcher hOnly = Pattern.compile("(上午|下午|晚上|中午|早上|今晚|明早)?\\s*(\\d{1,2})点(半)?")
.matcher(text);
boolean timeSet = false;
if (hm.find()) {
int h = Integer.parseInt(hm.group(1));
if ((text.contains("下午") || text.contains("晚上")
|| text.contains("今晚")) && h < 12) h += 12;
c.set(Calendar.HOUR_OF_DAY, Math.min(23, h));
c.set(Calendar.MINUTE, Integer.parseInt(hm.group(2)));
timeSet = true;
} else if (hOnly.find()) {
int h = Integer.parseInt(hOnly.group(2));
String ap = hOnly.group(1) == null? "": hOnly.group(1);
if ((ap.contains("下午") || ap.contains("晚上")
|| ap.contains("今晚")) && h < 12) h += 12;
if (ap.contains("中午") && h < 12) h += 12;
c.set(Calendar.HOUR_OF_DAY, Math.min(23, h));
c.set(Calendar.MINUTE, hOnly.group(3)!= null? 30: 0);
timeSet = true;
} else if (text.contains("今晚") || text.contains("明晚")
|| text.contains("晚上")) {
c.set(Calendar.HOUR_OF_DAY, 20);
c.set(Calendar.MINUTE, 0);
timeSet = true;
} else if (text.contains("明早") || text.contains("早上")
|| text.contains("上午")) {
c.set(Calendar.HOUR_OF_DAY, 9);
c.set(Calendar.MINUTE, 0);
timeSet = true;
} else if (text.contains("下午")) {
c.set(Calendar.HOUR_OF_DAY, 15);
c.set(Calendar.MINUTE, 0);
timeSet = true;
} else if (dateSet) {
c.set(Calendar.HOUR_OF_DAY, 9);
c.set(Calendar.MINUTE, 0);
}
c.set(Calendar.SECOND, 0);
c.set(Calendar.MILLISECOND, 0);
if (!dateSet &&!timeSet) return 0;
if (!dateSet && c.getTimeInMillis() <= now) {
c.add(Calendar.DAY_OF_YEAR, 1);
}
return c.getTimeInMillis();
}

public static long remindFor(String title, long dueAt, long now) {
if (dueAt <= 0) return 0;
String t = title == null? "": title;
long lead;
if (t.contains("回电") || t.contains("回复")
|| t.contains("回消息")) {
Calendar c = Calendar.getInstance();
c.setTimeInMillis(dueAt);
c.set(Calendar.HOUR_OF_DAY, 20);
c.set(Calendar.MINUTE, 0);
c.set(Calendar.SECOND, 0);
long evening = c.getTimeInMillis();
return evening > now? Math.min(evening, dueAt): now;
}
lead = 3600000L; // 取件/会议/其余有时刻：提前 1 小时
long r = dueAt - lead;
return r < now? now: r;
}

private static String leadText(String title, long dueAt) {
if (dueAt <= 0) return "没定时间，确认后才催";
String t = title == null? "": title;
if (t.contains("回电") || t.contains("回复")
|| t.contains("回消息")) return "当晚提醒";
return "提前 1 小时提醒";
}

private static void ensurePending(Context ctx, String text) {
if (text == null || text.trim().isEmpty() || sensitive(text)) return;
JSONObject mem = AiMemory.load(ctx);
JSONArray a = mem.optJSONArray("pending");
if (a == null) {
a = new JSONArray();
try { mem.put("pending", a); } catch (Throwable ignored) {}
}
for (int i = 0; i < a.length(); i++) {
JSONObject e = a.optJSONObject(i);
if (e!= null && similar(text, e.optString("text", ""))) return;
}
try {
JSONObject e = new JSONObject();
e.put("text", text.trim());
e.put("since", new SimpleDateFormat("yyyy-MM-dd",
Locale.CHINA).format(new Date()));
a.put(e);
AiMemory.save(ctx, mem);
} catch (Throwable ignored) {
}
}

private static void removePending(Context ctx, String text,
boolean blockRelearn) {
JSONObject mem = AiMemory.load(ctx);
JSONArray a = mem.optJSONArray("pending");
if (a == null) return;
JSONArray kept = new JSONArray();
boolean changed = false;
for (int i = 0; i < a.length(); i++) {
JSONObject e = a.optJSONObject(i);
if (e == null) continue;
String t = e.optString("text", "");
if (similar(text, t)) {
changed = true;
if (blockRelearn) {
XinyuEnh.deleteMemMark(ctx, "pending", t);
}
} else {
kept.put(e);
}
}
if (changed) {
try { mem.put("pending", kept); } catch (Throwable ignored) {}
AiMemory.save(ctx, mem);
}
}

/** pending 存量同步成结构化待办；已删/已拒绝/已
* 销账的不复活。无时间者暂定，不催。 */
public static synchronized void syncPending(Context ctx) {
try {
JSONObject mem = AiMemory.load(ctx);
JSONArray pending = mem.optJSONArray("pending");
if (pending == null) return;
JSONArray arr = todoArray(ctx);
boolean changed = false;
for (int i = 0; i < pending.length(); i++) {
JSONObject e = pending.optJSONObject(i);
if (e == null) continue;
String text = e.optString("text", "").trim();
if (text.isEmpty() || sensitive(text)
|| todoRejected(ctx, text)) continue;
boolean exists = false;
for (int j = 0; j < arr.length(); j++) {
JSONObject o = arr.optJSONObject(j);
if (o!= null && similar(text,
o.optString("pendingText",
o.optString("title")))) {
exists = true;
break;
}
}
if (exists) continue;
Todo t = new Todo();
t.id = "t" + System.currentTimeMillis() + "_" + i
+ "_" + Math.abs(norm(text).hashCode());
t.title = text;
t.pendingText = text;
t.createdAt = System.currentTimeMillis();
t.dueAt = parseDue(text, t.createdAt);
t.remindAt = remindFor(text, t.dueAt, t.createdAt);
t.lead = leadText(text, t.dueAt);
t.sourceKind = XinyuEnh.sourceOf(ctx, "pending", text);
if (t.sourceKind.contains("早先")) {
t.sourceKind = "记忆本 · 还没了结的事";
}
t.sourceText = text;
// v1246: 本地先识别、AI 确认后才进账——记忆本
// pending 转待办一律先暂定，有时间也不直接
// open；等 AI 确认（或你点确认）才转正。
t.status = "tentative";
arr.put(toJson(t));
changed = true;
}
if (changed) saveTodos(ctx, arr);
} catch (Throwable ignored) {
}
}

public static Todo addTodo(Context ctx, String title, long dueAt,
String sourceKind, String sourceText, String person,
boolean confirmed) {
title = title == null? "": title.trim();
if (title.isEmpty() || sensitive(title) || looksAdOrChat(title)
|| todoRejected(ctx, title)) return null;
syncPending(ctx);
JSONArray arr = todoArray(ctx);
for (int i = 0; i < arr.length(); i++) {
JSONObject o = arr.optJSONObject(i);
if (o == null) continue;
Todo old = fromJson(o);
if (similar(title, old.title)
&&!"done".equals(old.status)
&&!"deleted".equals(old.status)
&&!"rejected".equals(old.status)) {
boolean changed = false;
if (dueAt > 0 && old.dueAt!= dueAt) {
old.dueAt = dueAt;
old.remindAt = remindFor(old.title, dueAt,
System.currentTimeMillis());
old.lead = leadText(old.title, dueAt);
changed = true;
}
if (confirmed && "tentative".equals(old.status)) {
old.status = "open";
changed = true;
}
if (person!= null &&!person.isEmpty()
&& old.person.isEmpty()) {
old.person = person;
changed = true;
}
if (changed) upsert(ctx, old);
return old;
}
}
Todo t = new Todo();
t.id = "t" + System.currentTimeMillis() + "_"
+ Math.abs(norm(title).hashCode());
t.title = title;
t.pendingText = title;
t.createdAt = System.currentTimeMillis();
t.dueAt = dueAt > 0? dueAt: parseDue(
title + " " + (sourceText == null? "": sourceText),
t.createdAt);
t.remindAt = remindFor(title, t.dueAt, t.createdAt);
t.lead = leadText(title, t.dueAt);
t.sourceKind = sourceKind == null || sourceKind.isEmpty()
? "手动添加": sourceKind;
t.sourceText = sourceText == null? title: sourceText;
if (sensitive(t.sourceText)) t.sourceText = title;
t.person = person == null? "": person;
// v1246: 进账只认 confirmed（AI 确认或你亲手
// 确认/手动添加）；有时间不再自动 open——
// confirmed=false 一律暂定，sourceKind 是否含
// “提取”不再单独压回（已统一）。
t.status = confirmed? "open": "tentative";
ensurePending(ctx, title);
if (confirmed) XinyuEnh.markTaught(ctx, "pending", title);
upsert(ctx, t);
FileLog.i("XinyuTodo added status=" + t.status
+ " due=" + (t.dueAt > 0));
return t;
}

/** v1247: 记忆本待办卡点「改」改标题——只改
* 标题与 pending 镜像，不动状态与到期时间。 */
public static void renameTodo(Context ctx, String id,
String title) {
Todo t = todoById(ctx, id);
if (t == null) return;
title = title == null? "": title.trim();
if (title.isEmpty()) return;
String old = t.pendingText;
t.title = title;
t.pendingText = title;
removePending(ctx, old, false);
ensurePending(ctx, title);
upsert(ctx, t);
}

public static void confirmTodo(Context ctx, String id) {
Todo t = todoById(ctx, id);
if (t == null) return;
t.status = "open";
if (t.dueAt <= 0) {
t.dueAt = parseDue(t.title, System.currentTimeMillis());
t.remindAt = remindFor(t.title, t.dueAt,
System.currentTimeMillis());
t.lead = leadText(t.title, t.dueAt);
}
ensurePending(ctx, t.pendingText);
XinyuEnh.markTaught(ctx, "pending", t.pendingText);
upsert(ctx, t);
}

public static void reschedule(Context ctx, String id, long dueAt) {
Todo t = todoById(ctx, id);
if (t == null || dueAt <= 0) return;
t.dueAt = dueAt;
t.remindAt = remindFor(t.title, dueAt, System.currentTimeMillis());
t.snoozeUntil = 0;
t.status = "open";
t.lead = leadText(t.title, dueAt);
ensurePending(ctx, t.pendingText);
upsert(ctx, t);
}

public static void snooze(Context ctx, String id) {
Todo t = todoById(ctx, id);
if (t == null) return;
long now = System.currentTimeMillis();
long back = now + 2L * 3600000L;
if (t.dueAt > now && t.dueAt - now < 2L * 3600000L) {
back = now + Math.max(15L * 60000L,
(t.dueAt - now) / 2);
}
t.snoozeUntil = back;
upsert(ctx, t);
FileLog.i("XinyuTodo snoozed");
}

public static void done(Context ctx, String id, String why) {
Todo t = todoById(ctx, id);
if (t == null || "done".equals(t.status)) return;
t.status = "done";
t.doneAt = System.currentTimeMillis();
t.sourceText = (t.sourceText == null? "": t.sourceText)
+ "\n销账：" + why + " · "
+ new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
.format(new Date(t.doneAt));
removePending(ctx, t.pendingText, false);
upsert(ctx, t);
if (t.person != null && !t.person.isEmpty()) {
try {
JSONArray notes = new JSONArray(prefs(ctx).getString(
"peopleDoneNotes", "[]"));
JSONObject o = new JSONObject();
o.put("name", t.person);
o.put("text", t.title + " · 已办完");
o.put("ts", t.doneAt);
notes.put(o);
prefs(ctx).edit().putString("peopleDoneNotes",
notes.toString()).apply();
} catch (Throwable ignored) {
}
}
FileLog.i("XinyuTodo done why=" + why);
}

public static void undoDone(Context ctx, String id) {
Todo t = todoById(ctx, id);
if (t == null) return;
t.status = t.dueAt > 0? "open": "tentative";
t.doneAt = 0;
ensurePending(ctx, t.pendingText);
upsert(ctx, t);
}

public static void reject(Context ctx, String id) {
Todo t = todoById(ctx, id);
if (t == null) return;
t.status = "rejected";
removePending(ctx, t.pendingText, true);
upsert(ctx, t);
try {
JSONArray a = rejectedTodos(ctx);
JSONObject o = new JSONObject();
o.put("title", t.title);
o.put("ts", System.currentTimeMillis());
a.put(o);
prefs(ctx).edit().putString("todoRejected", a.toString()).apply();
} catch (Throwable ignored) {
}
FileLog.i("XinyuTodo rejected");
}

public static void delete(Context ctx, String id) {
Todo t = todoById(ctx, id);
if (t == null) return;
t.status = "deleted";
removePending(ctx, t.pendingText, true);
upsert(ctx, t);
}

public static Todo dueTodo(Context ctx) {
long now = System.currentTimeMillis();
Todo best = null;
for (Todo t: todos(ctx)) {
if (!"open".equals(t.status)) continue;
if (t.remindAt <= 0 || t.remindAt > now) continue;
if (t.snoozeUntil > now) continue;
// 同一件催过后至少隔 2 小时，避免节拍反复催；
// 这是单件退避，不是心语冷却/次数上限。
if (t.lastRemindAt > 0
&& now - t.lastRemindAt < 2L * 3600000L) continue;
if (best == null || t.remindAt < best.remindAt) best = t;
}
return best;
}

public static void markReminded(Context ctx, String id) {
Todo t = todoById(ctx, id);
if (t == null) return;
t.lastRemindAt = System.currentTimeMillis();
t.remindCount++;
upsert(ctx, t);
}

/** 完成通知保守销账：必须有明确完成词，且与待办
* 标题/取件/缴费等关键词对得上；绝不猜。 */
public static Todo completeFromNotification(Context ctx,
String title, String text) {
String all = (title == null? "": title) + " "
+ (text == null? "": text);
String[] doneWords = {"已取件", "取件成功", "已签收", "签收成功",
"缴费成功", "支付成功", "已支付", "还款成功",
"预约成功", "办理成功", "已完成", "订单完成"};
boolean done = false;
for (String w: doneWords) if (all.contains(w)) done = true;
if (!done) return null;
for (Todo t: todos(ctx)) {
if ("done".equals(t.status) || "deleted".equals(t.status)
|| "rejected".equals(t.status)) continue;
boolean match = similar(t.title, all);
if (!match && (all.contains("取件") || all.contains("签收"))
&& (t.title.contains("取") || t.title.contains("快递")
|| t.title.contains("包裹"))) match = true;
if (!match && (all.contains("缴费") || all.contains("支付")
|| all.contains("还款"))
&& (t.title.contains("缴") || t.title.contains("付")
|| t.title.contains("账单")
|| t.title.contains("还款"))) match = true;
if (match) {
done(ctx, t.id, "完成通知");
return todoById(ctx, t.id);
}
}
return null;
}

public static int openTodoCount(Context ctx) {
int n = 0;
for (Todo t: todos(ctx)) {
if ("open".equals(t.status) || "tentative".equals(t.status)) n++;
}
return n;
}

public static String dueLabel(long dueAt) {
if (dueAt <= 0) return "没定时间";
Calendar now = Calendar.getInstance();
Calendar c = Calendar.getInstance();
c.setTimeInMillis(dueAt);
String hm = new SimpleDateFormat("HH:mm", Locale.CHINA)
.format(new Date(dueAt));
if (sameDay(now, c)) return "今天 " + hm;
now.add(Calendar.DAY_OF_YEAR, 1);
if (sameDay(now, c)) return "明天 " + hm;
return new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
.format(new Date(dueAt));
}

public static boolean sameDay(Calendar a, Calendar b) {
return a.get(Calendar.YEAR) == b.get(Calendar.YEAR)
&& a.get(Calendar.DAY_OF_YEAR)
== b.get(Calendar.DAY_OF_YEAR);
}

// ---------- 充电提醒（无开关，随心语总开关） ----------

public static int batteryLowPct(Context ctx) {
int v = prefs(ctx).getInt("batteryLowPct", 20);
return v >= 5 && v <= 50? v: 20;
}

public static int batteryFullPct(Context ctx) {
int v = prefs(ctx).getInt("batteryFullPct", 100);
return v >= 50 && v <= 100? v: 100;
}

public static void setBatteryThresholds(Context ctx, int low, int full) {
prefs(ctx).edit().putInt("batteryLowPct", low)
.putInt("batteryFullPct", full).apply();
FileLog.i("XinyuBattery thresholds low=" + low + " full=" + full);
}

// ---------- v1246 按人记事深化 ----------
// 时间线一条记录的统一视图，来源有三：记忆本
// 事实（AiMemory 各组里带人名的条目）、结构化
// 待办（todos 里归属该人）、亲手教的条目（本
// 册 peopleTaught 键，另有记忆本镜像供心语当
// 素材）。不另开账本，不动记忆本删除口径。

public static final class PersonEntry {
public String id;
public String kind; // note/todo/place/shop
public String text; // 展示正文（常去/常点店为
// 提取出的地点/店名）
public String rawText; // 记忆本原文（事实类）
public String group; // 记忆本组（事实类）
public String todoId; // 待办类
public long ts;
public boolean taught; // 你教的
public boolean done; // 待办已办
}

public static final class PersonRow {
public String name;
public String relation;
public boolean relationTentative;
public long lastTs;
public String lastText;
public int total;
public int openTodos;
public String searchText;
}

private static JSONArray taughtArray(Context ctx) {
try {
return new JSONArray(prefs(ctx).getString(
"peopleTaught", "[]"));
} catch (Throwable t) {
return new JSONArray();
}
}

private static void saveTaught(Context ctx, JSONArray a) {
prefs(ctx).edit().putString("peopleTaught",
a.toString()).apply();
}

private static JSONObject typeOverrides(Context ctx) {
try {
return new JSONObject(prefs(ctx).getString(
"peopleTypeOv", "{}"));
} catch (Throwable t) {
return new JSONObject();
}
}

private static void saveTypeOverrides(Context ctx,
JSONObject o) {
prefs(ctx).edit().putString("peopleTypeOv",
o.toString()).apply();
}

/** 记忆本事实分进四类：places 组带「常去」为常
* 去、habits 组带「常点」为常点店，其余为事。
* 人工在编辑里改过的类型走 peopleTypeOv 覆盖。 */
public static String classifyFact(String group,
String text) {
if (group == null || text == null) return "note";
if ("places".equals(group)
&& text.contains("常去")) return "place";
if ("habits".equals(group)
&& text.contains("常点")) return "shop";
return "note";
}

public static String factKind(Context ctx, String group,
String text) {
String ov = typeOverrides(ctx).optString(
XinyuEnh.memId(group, text), "");
if ("note".equals(ov) || "todo".equals(ov)
|| "place".equals(ov) || "shop".equals(ov)) {
return ov;
}
return classifyFact(group, text);
}

public static String placeName(String text,
String person) {
String t = text == null? "": text.trim();
t = t.replaceFirst("^常去地[:：]", "");
t = t.replaceFirst("^常去[:：]", "");
t = t.replaceFirst("^常去的", "");
if (person!= null &&!person.isEmpty()) {
t = t.replace(person, "");
}
t = t.replaceFirst("^[和跟与陪同]+", "");
int p = t.indexOf('（');
if (p > 0) t = t.substring(0, p);
t = t.replaceAll("^[，。；：、\\s]+", "").trim();
return t.isEmpty()? text.trim(): t;
}

public static String shopName(String text,
String person) {
String t = text == null? "": text.trim();
t = t.replaceFirst("^常点", "");
if (person!= null &&!person.isEmpty()) {
t = t.replace(person, "");
}
int p = t.indexOf('（');
if (p > 0) t = t.substring(0, p);
t = t.trim();
return t.isEmpty()? text.trim(): t;
}

private static long parseDayMs(String yyyyMmDd) {
try {
return new SimpleDateFormat("yyyy-MM-dd",
Locale.US).parse(yyyyMmDd).getTime();
} catch (Throwable t) {
return 0;
}
}

/** 事实的时间：memMeta 的 ts（最近一次学到/教
* 到的时间）优先；没有元数据的老条目退到 since
* 当天 00:00。 */
public static long factTs(Context ctx, String group,
String text, String since) {
JSONObject m = XinyuEnh.metaOf(ctx, group, text);
long ts = m == null? 0: m.optLong("ts", 0);
if (ts > 0) return ts;
return parseDayMs(since);
}

/** 改一条记忆后把元数据时间搬回旧值：改只是改
* 措辞，不算新记一次，时间线位置不动。 */
private static void setMetaTs(Context ctx, String group,
String text, long ts) {
try {
SharedPreferences p = XinyuEnh.prefs(ctx);
JSONObject meta = new JSONObject(
p.getString("memMeta", "{}"));
String id = XinyuEnh.memId(group, text);
JSONObject m = meta.optJSONObject(id);
if (m == null) m = new JSONObject();
m.put("ts", ts);
meta.put(id, m);
p.edit().putString("memMeta",
meta.toString()).apply();
} catch (Throwable ignored) {
}
}

private static String mirrorGroup(String kind) {
if ("place".equals(kind)) return "places";
if ("shop".equals(kind)) return "habits";
return "daily";
}

private static String mirrorText(String kind,
String text) {
if ("place".equals(kind)) return "常去：" + text;
if ("shop".equals(kind)) return "常点" + text;
return text;
}

private static void putMemMirror(Context ctx,
String group, String text) {
if (text == null || text.isEmpty()) return;
try {
JSONObject mem = AiMemory.load(ctx);
JSONArray a = mem.optJSONArray(group);
if (a == null) {
a = new JSONArray();
mem.put(group, a);
}
for (int i = 0; i < a.length(); i++) {
JSONObject e = a.optJSONObject(i);
if (e!= null && text.equals(
e.optString("text", ""))) return;
}
JSONObject e = new JSONObject();
e.put("text", text);
e.put("since", new SimpleDateFormat(
"yyyy-MM-dd", Locale.CHINA)
.format(new Date()));
a.put(e);
AiMemory.save(ctx, mem);
XinyuEnh.markTaught(ctx, group, text);
} catch (Throwable ignored) {
}
}

private static void removeMemMirror(Context ctx,
String group, String text) {
if (group == null || text == null
|| text.isEmpty()) return;
try {
JSONObject mem = AiMemory.load(ctx);
JSONArray a = mem.optJSONArray(group);
if (a!= null) {
JSONArray kept = new JSONArray();
boolean changed = false;
for (int i = 0; i < a.length(); i++) {
JSONObject e = a.optJSONObject(i);
if (e!= null && text.equals(
e.optString("text", ""))) {
changed = true;
} else if (e!= null) {
kept.put(e);
}
}
if (changed) {
mem.put(group, kept);
AiMemory.save(ctx, mem);
}
}
XinyuEnh.deleteMemMark(ctx, group, text);
} catch (Throwable ignored) {
}
}

private static boolean todoBelongsTo(Todo t,
String name) {
if (t == null || name == null
|| name.isEmpty()) return false;
if (name.equals(t.person)) return true;
return (t.person == null || t.person.isEmpty())
&& t.title!= null && t.title.contains(name);
}

public static List<PersonEntry> timeline(Context ctx,
String name) {
PeopleView view = people(ctx);
Person person = null;
for (Person p: view.people) {
if (name.equals(p.name)) {
person = p;
break;
}
}
return timelineFor(ctx, name, person);
}

private static List<PersonEntry> timelineFor(Context ctx,
String name, Person person) {
List<PersonEntry> out = new ArrayList<>();
if (name == null || name.isEmpty()) return out;
// 1) 亲手教的条目。
JSONArray taught = taughtArray(ctx);
Set<String> mirrorKeys = new HashSet<>();
for (int i = 0; i < taught.length(); i++) {
JSONObject o = taught.optJSONObject(i);
if (o == null
||!name.equals(o.optString("name"))) continue;
mirrorKeys.add(o.optString("refGroup")
+ "\u0001" + o.optString("refText"));
PersonEntry pe = new PersonEntry();
pe.id = "taught:" + o.optString("id");
pe.kind = o.optString("type", "note");
pe.text = o.optString("text");
pe.ts = o.optLong("ts", 0);
pe.taught = true;
out.add(pe);
}
// 2) 结构化待办（归属该人，或没归属但标题里
// 带人名）。
List<Todo> personTodos = new ArrayList<>();
for (Todo t: todos(ctx)) {
if ("deleted".equals(t.status)
|| "rejected".equals(t.status)) continue;
if (!todoBelongsTo(t, name)) continue;
personTodos.add(t);
PersonEntry pe = new PersonEntry();
pe.id = "todo:" + t.id;
pe.kind = "todo";
pe.text = t.title;
pe.todoId = t.id;
pe.ts = t.createdAt;
pe.done = "done".equals(t.status);
pe.taught = t.sourceKind!= null
&& (t.sourceKind.contains("手动")
|| t.sourceKind.contains("你亲手教的"));
out.add(pe);
}
// 3) 记忆本事实（去重：教的条目镜像、待办的
// pending 镜像、待办销账留痕都不再单列）。
if (person!= null) {
for (Fact f: person.facts) {
if (f.text == null || f.text.isEmpty()) continue;
if (f.text.endsWith(" · 已办完")) continue;
if (mirrorKeys.contains(f.group + "\u0001"
+ f.text)) continue;
boolean dupTodo = false;
for (Todo t: personTodos) {
if (similar(f.text, t.title)) {
dupTodo = true;
break;
}
}
if (dupTodo) continue;
String kind = factKind(ctx, f.group, f.text);
PersonEntry pe = new PersonEntry();
pe.id = "mem:" + f.group + "\u0001" + f.text;
pe.kind = kind;
pe.rawText = f.text;
pe.group = f.group;
pe.text = "place".equals(kind)
? placeName(f.text, name)
: "shop".equals(kind)
? shopName(f.text, name)
: f.text;
pe.ts = factTs(ctx, f.group, f.text, f.since);
pe.taught = "你亲手教的".equals(f.source);
out.add(pe);
}
}
Collections.sort(out, new Comparator<PersonEntry>() {
@Override
public int compare(PersonEntry a, PersonEntry b) {
if (a.ts!= b.ts) return a.ts > b.ts? -1: 1;
return a.id.compareTo(b.id);
}
});
return out;
}

/** 列表行：按每人最新一条记录时间倒序。 */
public static List<PersonRow> rows(Context ctx) {
List<PersonRow> out = new ArrayList<>();
PeopleView view = people(ctx);
for (Person p: view.people) {
List<PersonEntry> tl = timelineFor(ctx, p.name, p);
PersonRow r = new PersonRow();
r.name = p.name;
r.relation = p.relation;
r.relationTentative = p.relationTentative;
r.total = tl.size();
StringBuilder hay = new StringBuilder();
hay.append(p.name).append(' ')
.append(p.relation).append(' ');
for (PersonEntry e: tl) {
if ("todo".equals(e.kind) &&!e.done) {
r.openTodos++;
}
hay.append(e.text).append(' ');
}
if (!tl.isEmpty()) {
r.lastText = tl.get(0).text;
r.lastTs = tl.get(0).ts > 0
? tl.get(0).ts: p.lastTs;
} else {
r.lastText = "";
r.lastTs = p.lastTs;
}
r.searchText = hay.toString();
out.add(r);
}
Collections.sort(out, new Comparator<PersonRow>() {
@Override
public int compare(PersonRow a, PersonRow b) {
if (a.lastTs!= b.lastTs) {
return a.lastTs > b.lastTs? -1: 1;
}
return a.name.compareTo(b.name);
}
});
return out;
}

public static int openTodoCountFor(Context ctx,
String name) {
int n = 0;
for (Todo t: todos(ctx)) {
if ("done".equals(t.status)
|| "deleted".equals(t.status)
|| "rejected".equals(t.status)) continue;
if (todoBelongsTo(t, name)) n++;
}
return n;
}

public static PersonEntry addTaughtEntry(Context ctx,
String name, String kind, String text) {
name = cleanName(name);
text = text == null? "": text.trim();
if (name.length() < 2 || text.isEmpty()
|| sensitive(text)) return null;
if (!"note".equals(kind) &&!"todo".equals(kind)
&&!"place".equals(kind) &&!"shop".equals(kind)) {
kind = "note";
}
if ("todo".equals(kind)) {
Todo t = addTodo(ctx, text, 0, "你亲手教的",
text, name, true);
if (t == null) return null;
PersonEntry pe = new PersonEntry();
pe.id = "todo:" + t.id;
pe.kind = "todo";
pe.text = t.title;
pe.todoId = t.id;
pe.ts = t.createdAt;
pe.taught = true;
return pe;
}
try {
JSONArray arr = taughtArray(ctx);
JSONObject o = new JSONObject();
String id = "pe" + System.currentTimeMillis()
+ "_" + Math.abs((name + "\u0001" + text)
.hashCode());
o.put("id", id);
o.put("name", name);
o.put("type", kind);
o.put("text", text);
o.put("ts", System.currentTimeMillis());
o.put("refGroup", mirrorGroup(kind));
o.put("refText", mirrorText(kind, text));
arr.put(o);
saveTaught(ctx, arr);
putMemMirror(ctx, mirrorGroup(kind),
mirrorText(kind, text));
PersonEntry pe = new PersonEntry();
pe.id = "taught:" + id;
pe.kind = kind;
pe.text = text;
pe.ts = o.optLong("ts");
pe.taught = true;
return pe;
} catch (Throwable ignored) {
return null;
}
}

/** 改一条亲手教的：改文字/改类型都走这里。改
* 成待办时转结构化待办。 */
public static PersonEntry updateTaughtEntry(Context ctx,
String id, String kind, String text) {
text = text == null? "": text.trim();
if (id == null || text.isEmpty()
|| sensitive(text)) return null;
if (!"note".equals(kind) &&!"todo".equals(kind)
&&!"place".equals(kind) &&!"shop".equals(kind)) {
kind = "note";
}
try {
JSONArray arr = taughtArray(ctx);
for (int i = 0; i < arr.length(); i++) {
JSONObject o = arr.optJSONObject(i);
if (o == null
||!id.equals(o.optString("id"))) continue;
String name = o.optString("name");
String oldGroup = o.optString("refGroup");
String oldRef = o.optString("refText");
if ("todo".equals(kind)) {
arr.remove(i);
saveTaught(ctx, arr);
removeMemMirror(ctx, oldGroup, oldRef);
return addTaughtEntry(ctx, name, "todo",
text);
}
o.put("type", kind);
o.put("text", text);
o.put("refGroup", mirrorGroup(kind));
o.put("refText", mirrorText(kind, text));
arr.put(i, o);
saveTaught(ctx, arr);
removeMemMirror(ctx, oldGroup, oldRef);
putMemMirror(ctx, mirrorGroup(kind),
mirrorText(kind, text));
PersonEntry pe = new PersonEntry();
pe.id = "taught:" + id;
pe.kind = kind;
pe.text = text;
pe.ts = o.optLong("ts");
pe.taught = true;
return pe;
}
} catch (Throwable ignored) {
}
return null;
}

public static void deleteTaughtEntry(Context ctx,
String id) {
if (id == null) return;
try {
JSONArray arr = taughtArray(ctx);
for (int i = 0; i < arr.length(); i++) {
JSONObject o = arr.optJSONObject(i);
if (o == null
||!id.equals(o.optString("id"))) continue;
removeMemMirror(ctx, o.optString("refGroup"),
o.optString("refText"));
arr.remove(i);
saveTaught(ctx, arr);
return;
}
} catch (Throwable ignored) {
}
}

/** 改一条记忆本事实：改文字（走既有矫正留痕，
* 时间不动）与改类型（记 peopleTypeOv 覆盖）
* 可分开。改成待办时转结构化待办。 */
public static PersonEntry editMemEntry(Context ctx,
String name, String group, String oldText,
String newText, String newKind) {
newText = newText == null? "": newText.trim();
if (group == null || oldText == null
|| newText.isEmpty() || sensitive(newText)) {
return null;
}
if (!"note".equals(newKind) &&!"todo".equals(newKind)
&&!"place".equals(newKind)
&&!"shop".equals(newKind)) newKind = "note";
if ("todo".equals(newKind)) {
deleteMemEntry(ctx, group, oldText);
Todo t = addTodo(ctx, newText, 0, "你亲手教的",
newText, name, true);
if (t == null) return null;
PersonEntry pe = new PersonEntry();
pe.id = "todo:" + t.id;
pe.kind = "todo";
pe.text = t.title;
pe.todoId = t.id;
pe.ts = t.createdAt;
pe.taught = true;
return pe;
}
try {
long oldTs = factTs(ctx, group, oldText, "");
JSONObject mem = AiMemory.load(ctx);
JSONArray a = mem.optJSONArray(group);
if (a == null) return null;
boolean found = false;
for (int i = 0; i < a.length(); i++) {
JSONObject e = a.optJSONObject(i);
if (e!= null && oldText.equals(
e.optString("text", ""))) {
e.put("text", newText);
found = true;
break;
}
}
if (!found) return null;
AiMemory.save(ctx, mem);
XinyuEnh.markTaught(ctx, group, newText);
XinyuEnh.markCorrected(ctx, group, newText);
XinyuEnh.deleteMemMark(ctx, group, oldText);
XinyuEnh.noteCorrection(ctx, group, oldText,
newText, "你亲手改的");
if (oldTs > 0) setMetaTs(ctx, group, newText,
oldTs);
JSONObject ov = typeOverrides(ctx);
String oldId = XinyuEnh.memId(group, oldText);
String newId = XinyuEnh.memId(group, newText);
ov.remove(oldId);
if (newKind.equals(
classifyFact(group, newText))) {
ov.remove(newId);
} else {
ov.put(newId, newKind);
}
saveTypeOverrides(ctx, ov);
PersonEntry pe = new PersonEntry();
pe.id = "mem:" + group + "\u0001" + newText;
pe.kind = newKind;
pe.text = "place".equals(newKind)
? placeName(newText, name)
: "shop".equals(newKind)
? shopName(newText, name)
: newText;
pe.rawText = newText;
pe.group = group;
pe.ts = oldTs > 0? oldTs
: factTs(ctx, group, newText, "");
pe.taught = true;
return pe;
} catch (Throwable ignored) {
return null;
}
}

public static void deleteMemEntry(Context ctx,
String group, String text) {
if (group == null || text == null) return;
try {
JSONObject mem = AiMemory.load(ctx);
JSONArray a = mem.optJSONArray(group);
if (a!= null) {
JSONArray kept = new JSONArray();
boolean changed = false;
for (int i = 0; i < a.length(); i++) {
JSONObject e = a.optJSONObject(i);
if (e!= null && text.equals(
e.optString("text", ""))) {
changed = true;
} else if (e!= null) {
kept.put(e);
}
}
if (changed) {
mem.put(group, kept);
AiMemory.save(ctx, mem);
}
}
XinyuEnh.deleteMemMark(ctx, group, text);
JSONObject ov = typeOverrides(ctx);
ov.remove(XinyuEnh.memId(group, text));
saveTypeOverrides(ctx, ov);
} catch (Throwable ignored) {
}
}

/** 改待办标题（教记表单里把待办改文字时调
* 用；标题换了，pending 镜像跟着换）。 */
public static void setTodoTitle(Context ctx, String id,
String title) {
Todo t = todoById(ctx, id);
if (t == null) return;
title = title == null? "": title.trim();
if (title.isEmpty() || sensitive(title)) return;
String old = t.pendingText;
t.title = title;
t.pendingText = title;
removePending(ctx, old, false);
ensurePending(ctx, title);
XinyuEnh.markTaught(ctx, "pending", title);
upsert(ctx, t);
}

/** 待办改成别的类型：销掉待办、转成亲手教的条目。 */
public static PersonEntry todoToTaught(Context ctx,
String todoId, String kind, String text) {
Todo t = todoById(ctx, todoId);
if (t == null) return null;
String person = t.person;
delete(ctx, todoId);
return addTaughtEntry(ctx, person, kind, text);
}

public static void toggleTodo(Context ctx, String id) {
Todo t = todoById(ctx, id);
if (t == null) return;
if ("done".equals(t.status)) {
undoDone(ctx, id);
} else {
done(ctx, id, "你勾的");
}
}

/** 删掉这个人：身份条目、这一页的全部记录
* （事实/待办/教的条目/销账留痕）、台账与询问
* 账一并清掉，并拦住以后再学回来。返回删掉的
* 记录条数（确认框里的人名后那句用）。 */
public static int deletePerson(Context ctx,
String name) {
name = cleanName(name);
if (name.isEmpty()) return 0;
int removed = timeline(ctx, name).size();
try {
JSONObject mem = AiMemory.load(ctx);
for (String group: AiMemory.KEYS) {
JSONArray a = mem.optJSONArray(group);
if (a == null) continue;
JSONArray kept = new JSONArray();
for (int i = 0; i < a.length(); i++) {
JSONObject e = a.optJSONObject(i);
if (e == null) continue;
String text = e.optString("text", "");
boolean hit = "people".equals(group)
? name.equals(personNameOf(text))
: text.contains(name);
if (hit) {
XinyuEnh.deleteMemMark(ctx, group, text);
} else {
kept.put(e);
}
}
mem.put(group, kept);
}
AiMemory.save(ctx, mem);
for (Todo t: todos(ctx)) {
if (todoBelongsTo(t, name)) delete(ctx, t.id);
}
JSONArray taught = taughtArray(ctx);
JSONArray keptT = new JSONArray();
for (int i = 0; i < taught.length(); i++) {
JSONObject e = taught.optJSONObject(i);
if (e == null) continue;
if (name.equals(e.optString("name"))) {
removeMemMirror(ctx, e.optString("refGroup"),
e.optString("refText"));
} else {
keptT.put(e);
}
}
saveTaught(ctx, keptT);
try {
JSONArray notes = new JSONArray(prefs(ctx)
.getString("peopleDoneNotes", "[]"));
JSONArray keptN = new JSONArray();
for (int i = 0; i < notes.length(); i++) {
JSONObject e = notes.optJSONObject(i);
if (e!= null
&&!name.equals(e.optString("name"))) {
keptN.put(e);
}
}
prefs(ctx).edit().putString("peopleDoneNotes",
keptN.toString()).apply();
} catch (Throwable ignored) {
}
JSONObject ov = typeOverrides(ctx);
JSONArray keys = ov.names();
if (keys!= null) {
List<String> drop = new ArrayList<>();
for (int i = 0; i < keys.length(); i++) {
String k = keys.optString(i);
if (k.contains(name)) drop.add(k);
}
for (String k: drop) ov.remove(k);
saveTypeOverrides(ctx, ov);
}
try {
SharedPreferences places = ctx
.getSharedPreferences("flymebobo_places",
Context.MODE_PRIVATE);
JSONArray ledger = new JSONArray(places
.getString("peopleLedger", "[]"));
JSONArray keptL = new JSONArray();
for (int i = 0; i < ledger.length(); i++) {
JSONObject e = ledger.optJSONObject(i);
if (e!= null
&&!name.equals(e.optString("name"))) {
keptL.put(e);
}
}
places.edit().putString("peopleLedger",
keptL.toString()).apply();
} catch (Throwable ignored) {
}
try {
JSONObject ask = peopleAsk(ctx);
ask.remove(name);
prefs(ctx).edit().putString("peopleAsk",
ask.toString()).apply();
JSONObject ovr = overrides(ctx);
ovr.remove(name);
JSONArray blocked = new JSONArray(prefs(ctx)
.getString("peopleBlocked", "[]"));
boolean has = false;
for (int i = 0; i < blocked.length(); i++) {
if (name.equals(blocked.optString(i))) {
has = true;
}
}
if (!has) blocked.put(name);
prefs(ctx).edit()
.putString("peopleOverrides", ovr.toString())
.putString("peopleBlocked", blocked.toString())
.apply();
} catch (Throwable ignored) {
}
MorningReceiver.xinyuBlock(ctx, "people", name);
FileLog.i("XinyuPeople deleted");
} catch (Throwable ignored) {
}
return removed;
}
}
