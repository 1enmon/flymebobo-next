package com.chenan.flymebobo;

import android.content.Context;
import android.content.Intent;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
* v956: 任务机器人换供血——Aicy 主进程决策层（自
* 探针 BrainSwap 的 v0.57 状态移植；探针 v0.62
* 的截图瘦身与执行层诚实回执不搬）。
*
* 对端是 taskagent 进程的 PredictBrain：它经
* BRAIN_ASK 广播把每步的步图路径（/sdcard/
* flymebobo-brain/stepNN.png，本进程可直读）与指
* 令上下文递过来，本类按当前通道问一个决策模型
* 要恰好一个动作 JSON（自家规范协议：thought /
* action_type / point / text / swipe_from /
* swipe_to / wait_ms），挖出首个 JSON 对象并校验
* （动作在已知集合内、坐标钳到 0..1000、各动作必
* 填字段齐）后经 BRAIN_REPLY 回包。读不到图、通
* 道失败、模型输出不合法——一律回 ok=false 带原
* 因，taskagent 侧 fail-open 回原装 predict。
*
* 通道（wei 定免费/自费两档，键 robotBrainMode，
* 随供血整包推送到达、读 AgentSwapConfig）：
* - free（默认，免费）：走模块现成的借识图通道
* （AicyVision / VISION_ANALYZE，doubao-seed
* -2-0-lite）。
* - paid（自费）：先问用户自带 Key 的视觉模型
* （RobotKeyVision，模型 = aiManualModel 口径
* ——与手动识图同一个视觉模型字段，不新开第二
* 个）；自费腿任何失败（无 Key / HTTP 错误 /
* 超时 / 空）记明原因后借道重试一次（探针
* v0.57 口径），两腿皆空才回失败。
*
* 会话记忆 / 无变化检测 / 改道规则与探针 v0.54–
* v0.56 同款：原装协议每步只有一张截图、没有历
* 史，模型会在不变的页面上打转（wait/type/wait）
* ——按 session_id 分桶存已发出的动作，喂进下一
* 步提示词（「你已经做过：…」）；步图与上一步字
* 节相同（或同尺寸）判页面无变化、计连续撞墙数，
* 同一控件按粗签名（类型 + 100px 桶 + 文本）计
* 累计尝试数；撞墙 >= 3 或同控件尝试 >= 3 时改
* 道规则武装，其提示块置于提示词最顶部：放弃当
* 前入口、回主导航走原生路径（微信例子写明）。
* 连续无变化 >= 2 时额外禁 wait。
*
* 门控：AgentSwapConfig.brainSwap 关时不答（回
* ok=false）——taskagent 侧关时根本不会问，这里
* 是双保险。日志走 SwapLog，前缀 PREDICT-BRAIN。
*/
public final class RobotBrain {

private RobotBrain() {
}

private static final String PKG_TASKAGENT =
"com.flyme.ai.taskagent";

static final String MODE_FREE = "free";
static final String MODE_PAID = "paid";
/** Model name logged for the borrow leg — the
* IMAGE_ANALYSIS binding's resolved profile
* model (device-captured in the probe's v0.31
* observatory run). */
private static final String BORROW_MODEL_NAME =
"doubao-seed-2-0-lite-260428";
/** Borrow-leg wait: the taskagent side waits at
* most 80s for BRAIN_REPLY; the vision binding's
* own timeouts sit below that, and a paid-first
* ask still needs room for the borrow retry. */
private static final long BORROW_WAIT_SEC = 60;

// ------------------------------------------------------------------
// Session memory (this class only). One bucket per
// session_id (fallback: the instruction string,
// which is constant across a task's steps). A
// bucket holds the canonical actions already sent
// for that session, the previous step's screenshot
// bytes (for no-change detection) and the
// consecutive-unchanged streak. Reset when the
// step counter restarts under the same key; the
// map is capped at a few buckets.
// ------------------------------------------------------------------

private static final class SessionMem {
final List<String> actions = new ArrayList<>();
// Coarse signature per action (type + point
// bucketed to the nearest 100 + text), kept
// alongside the readable summaries so the
// prompt can count repeated attempts on the
// SAME control even when the model jitters the
// point a little.
final List<String> signatures = new ArrayList<>();
byte[] lastImage;
int lastStep;
int noChangeStreak;

void reset() {
actions.clear();
signatures.clear();
lastImage = null;
lastStep = 0;
noChangeStreak = 0;
}
}

/** Coarse identity of an action for repeat
* counting: same type + same text + point in the
* same 100px bucket counts as another attempt on
* the same control. */
private static String signatureOf(JSONObject act) {
StringBuilder sb = new StringBuilder(
act.optString("action_type", "?"));
JSONArray p = act.optJSONArray("point");
if (p!= null && p.length() == 2) {
sb.append("@")
.append(Math.round(p.optInt(0) / 100f))
.append(",")
.append(Math.round(p.optInt(1) / 100f));
}
if ("type".equals(act.optString("action_type",
""))) {
sb.append(":").append(
act.optString("text", ""));
}
return sb.toString();
}

/** Highest repeat count of any one signature. */
private static int maxRepeatOf(List<String> sigs) {
int best = 0;
Map<String, Integer> counts = new HashMap<>();
for (String s: sigs) {
Integer c = counts.get(s);
int n = c == null? 1: c + 1;
counts.put(s, n);
if (n > best) {
best = n;
}
}
return best;
}

private static final Object MEM_LOCK = new Object();
private static final Map<String, SessionMem> MEM =
new HashMap<>();

private static SessionMem bucketFor(String sessionId,
String instruction, int step, String tag) {
String key = sessionId!= null
&&!sessionId.isEmpty()
? "s:" + sessionId
: "i:" + (instruction!= null
? instruction: "");
synchronized (MEM_LOCK) {
SessionMem mem = MEM.get(key);
if (mem == null) {
mem = new SessionMem();
MEM.put(key, mem);
if (MEM.size() > 4) {
MEM.clear();
MEM.put(key, mem);
}
}
if (step > 0 && step <= mem.lastStep) {
SwapLog.i(tag + " memory reset (step "
+ step + " <= last step "
+ mem.lastStep
+ " under same session key —"
+ " new run)");
mem.reset();
}
return mem;
}
}

/** One-line rendering of a canonical action for
* the memory list: type + point + text
* (+ thought). */
private static String actionSummary(JSONObject act) {
String type = act.optString("action_type", "?");
StringBuilder sb = new StringBuilder(type);
JSONArray p = act.optJSONArray("point");
if (p!= null && p.length() == 2) {
sb.append(" [").append(p.optInt(0))
.append(",").append(p.optInt(1))
.append("]");
}
if ("type".equals(type)) {
sb.append(" \"")
.append(act.optString("text", ""))
.append("\"");
}
if ("wait".equals(type)) {
sb.append(" ")
.append(act.optLong("wait_ms", 0))
.append("ms");
}
if ("swipe".equals(type)) {
sb.append(" ")
.append(act.optJSONArray("swipe_from"))
.append("->")
.append(act.optJSONArray("swipe_to"));
}
String th = act.optString("thought", "");
if (!th.isEmpty()) {
sb.append("（").append(th).append("）");
}
return sb.toString();
}

private static final String SYS_PROMPT =
"你是一个手机 GUI 操作 agent。你只依据给定的"
+ "手机截图决定下一步操作。只输出一个 JSON "
+ "对象，不要输出任何解释文字，不要用代码块"
+ "包裹。";

// One-shot per process: the log must be able to
// prove which build the Aicy process is actually
// running (the probe's v0.54-was-mistaken-for-v0.55
// lesson).
private static volatile boolean sBuildLogged;

static void handleAsk(ClassLoader cl, Context ctx,
int step, long token, String imagePath,
String instruction, String taskTitle,
String appName, String pkgName,
String sessionId) {
String tag = "PREDICT-BRAIN step" + step;
if (!sBuildLogged) {
sBuildLogged = true;
SwapLog.i("PREDICT-BRAIN build=v956");
}
try {
AgentSwapConfig.Config cfg =
AgentSwapConfig.load();
if (cfg == null ||!cfg.brainSwap) {
reply(ctx, step, token, false, null,
"brain swap off (module gate)");
return;
}
SwapLog.i(tag + " start: image=" + imagePath
+ " instruction=\"" + instruction
+ "\" mode=" + cfg.brainMode);
SessionMem mem = bucketFor(sessionId,
instruction, step, tag);
if (imagePath == null
|| imagePath.isEmpty()) {
reply(ctx, step, token, false, null,
"no image path");
return;
}
byte[] img;
try {
img = readAll(new File(imagePath));
} catch (Throwable t) {
reply(ctx, step, token, false, null,
"image read failed: " + t);
return;
}
if (img == null || img.length == 0) {
reply(ctx, step, token, false, null,
"image file empty");
return;
}
// No-change detection against the previous
// step of this session: identical bytes, or
// exactly the same size, both mean the page
// did not move and our last action (if any)
// had no effect.
final boolean noChange;
final int streak;
final List<String> history;
final int maxRepeat;
synchronized (MEM_LOCK) {
noChange = mem.lastImage!= null
&& (Arrays.equals(mem.lastImage,
img)
|| mem.lastImage.length
== img.length);
if (noChange) {
mem.noChangeStreak++;
} else {
mem.noChangeStreak = 0;
}
streak = mem.noChangeStreak;
mem.lastImage = img;
mem.lastStep = step;
history = new ArrayList<>(mem.actions);
maxRepeat = maxRepeatOf(mem.signatures);
}
if (noChange) {
SwapLog.i(tag + " page unchanged vs"
+ " previous step (streak="
+ streak + ", bytes="
+ img.length + ")");
}
final boolean routeArmed = (noChange
&& streak >= 3) || maxRepeat >= 3;
// Per-ask trigger state, so the log can be
// read at a glance — armed or not, and how
// close it was.
SwapLog.i(tag + " trigger-state streak="
+ streak + " maxRepeat=" + maxRepeat
+ " armed=" + routeArmed);
if (routeArmed) {
SwapLog.i(tag + " route-change rule"
+ " armed (streak=" + streak
+ ", maxRepeat=" + maxRepeat
+ ")");
}
final boolean waitBanned = noChange
&& streak >= 2;
String user = buildUserPrompt(instruction,
taskTitle, appName, pkgName, history,
noChange, streak, maxRepeat,
routeArmed);
// Channel dispatch (probe v0.57 shape):
// paid first when selected; ANY paid failure
// logs its reason (inside RobotKeyVision)
// and retries this step once via borrow.
// Free is borrow only. Only both legs empty
// fails the ask open to the stock predict.
String content = null;
if (MODE_PAID.equals(cfg.brainMode)) {
String vmodel = cfg.visionModel;
long t0 = System.currentTimeMillis();
content = RobotKeyVision.ask(img,
SYS_PROMPT, user, vmodel, tag);
long ms = System.currentTimeMillis()
- t0;
if (content!= null
&&!content.trim().isEmpty()) {
SwapLog.i(tag + " via=keyvision"
+ " model=" + vmodel
+ " replied in " + ms
+ "ms: " + head(content, 300));
} else {
SwapLog.i(tag + " via=keyvision"
+ " model=" + vmodel
+ " failed (" + ms
+ "ms) -> retry via borrow");
content = null;
}
}
if (content == null) {
long t0 = System.currentTimeMillis();
content = askBorrow(cl, img, SYS_PROMPT,
user, tag);
long ms = System.currentTimeMillis()
- t0;
if (content!= null
&&!content.trim().isEmpty()) {
SwapLog.i(tag + " via=borrow model="
+ BORROW_MODEL_NAME
+ " replied in " + ms
+ "ms: "
+ head(content, 300));
} else {
reply(ctx, step, token, false, null,
"no brain channel returned"
+ " content (borrow "
+ ms + "ms)");
return;
}
}
JSONObject action = validate(content);
if (action == null) {
reply(ctx, step, token, false, null,
"model output is not a valid"
+ " action JSON: "
+ head(content, 200));
return;
}
SwapLog.i(tag + " validated action: "
+ action);
if (waitBanned && "wait".equals(
action.optString("action_type", ""))) {
SwapLog.i(tag + " NOTE: model returned"
+ " wait despite the no-change"
+ " ban (streak=" + streak + ")");
}
synchronized (MEM_LOCK) {
mem.actions.add(actionSummary(action));
mem.signatures.add(signatureOf(action));
}
SwapLog.i(tag + " memory: "
+ mem.actions.size()
+ " action(s) on record for this"
+ " session");
reply(ctx, step, token, true,
action.toString(), null);
} catch (Throwable t) {
SwapLog.i(tag + " failed: " + t);
try {
reply(ctx, step, token, false, null,
"handler exception: " + t);
} catch (Throwable ignored) {
}
}
}

/** Free leg: the module's borrowed multimodal
* channel (AicyVision, VISION_ANALYZE) asked
* synchronously — AicyVision.run is callback
* shaped, so wrap it in a latch on this worker
* thread. Returns the reply text or null (reason
* logged by AicyVision / here). */
private static String askBorrow(ClassLoader cl,
byte[] img, String sysPrompt, String user,
String tag) {
final String[] out = new String[1];
final String[] err = new String[1];
final CountDownLatch latch =
new CountDownLatch(1);
try {
String dataUrl = "data:" + sniffMime(img)
+ ";base64,"
+ Base64.encodeToString(img,
Base64.NO_WRAP);
AicyVision.run(cl, sysPrompt, user, dataUrl,
new AicyVision.Callback() {
@Override
public void onOk(String content) {
out[0] = content;
latch.countDown();
}

@Override
public void onFail(String stage,
String why) {
err[0] = stage + ": " + why;
latch.countDown();
}
});
} catch (Throwable t) {
SwapLog.i(tag + " borrow ask failed to"
+ " start: " + t);
return null;
}
try {
if (!latch.await(BORROW_WAIT_SEC,
TimeUnit.SECONDS)) {
SwapLog.i(tag + " borrow ask timeout ("
+ BORROW_WAIT_SEC + "s)");
return null;
}
} catch (Throwable t) {
SwapLog.i(tag + " borrow ask interrupted: "
+ t);
return null;
}
if (out[0] == null) {
SwapLog.i(tag + " borrow ask failed: "
+ err[0]);
}
return out[0];
}

private static String buildUserPrompt(
String instruction, String taskTitle,
String appName, String pkgName,
List<String> history, boolean noChange,
int noChangeStreak, int maxRepeat,
boolean routeArmed) {
StringBuilder sb = new StringBuilder();
// When the route-change rule is armed its block
// goes FIRST — ahead of the task instruction
// itself — with hardened wording (probe v0.56:
// mid-prompt placement let a skimming model
// miss that the current entry is declared dead).
if (routeArmed) {
int fails = Math.max(maxRepeat,
noChangeStreak);
sb.append("前面的做法已经失败 ")
.append(fails)
.append(" 次（同一控件重复尝试 ")
.append(maxRepeat)
.append(" 次、页面连续无变化 ")
.append(noChangeStreak)
.append(" 步）：当前入口已经走不通"
+ "。本步禁止再点击、填写当"
+ "前页面的输入框，禁止再走"
+ "搜索入口——这类网页（H5）"
+ "输入框在当前环境下可能根"
+ "本不响应注入的点击和打字"
+ "，页面不会有任何反应。必"
+ "须先返回，并改走这个应用"
+ "主导航的原生路径完成同一"
+ "目标：回到应用主界面，用"
+ "底部主标签页和原生列表逐"
+ "级进入。例如在微信里给某"
+ "人发消息：返回后点底部「"
+ "通讯录」，在联系人原生列"
+ "表里滑动找到对方，点进聊"
+ "天窗口，再点输入框输入并"
+ "发送。一般原则：优先选原"
+ "生列表 / 主标签页路径，"
+ "别死磕网页输入框与搜索入"
+ "口。\n");
}
sb.append("任务指令：")
.append(instruction == null? ""
: instruction)
.append("\n");
sb.append("任务标题：")
.append(taskTitle == null? "": taskTitle)
.append("；应用：")
.append(appName == null? "": appName)
.append("（")
.append(pkgName == null? "": pkgName)
.append("）\n");
// Session memory: what we already did, in
// order — the stock protocol has no such memory
// and loops on unchanged pages.
sb.append("你已经做过：");
if (history == null || history.isEmpty()) {
sb.append("（还没有，这是第一步）\n");
} else {
sb.append("\n");
for (int i = 0; i < history.size(); i++) {
sb.append(i + 1).append(". ")
.append(history.get(i))
.append("\n");
}
}
if (noChange) {
sb.append("注意：这一步的页面与上一步完全相同"
+ "，你上一步的动作没有生效。必须换一"
+ "种做法，不许重复同一动作。计数：到"
+ "目前为止，页面已经连续 ")
.append(noChangeStreak)
.append(" 步没有变化（你已经在同一页"
+ "面撞墙 ")
.append(noChangeStreak)
.append(" 次）；你对同一个控件的尝试"
+ "最多已经累计 ")
.append(maxRepeat)
.append(" 次。\n");
if (noChangeStreak >= 2) {
sb.append("页面已经连续 ")
.append(noChangeStreak)
.append(" 步没有变化：禁止再回 "
+ "wait，必须做实际操作"
+ "（点击、输入或滑动）推进"
+ "任务。\n");
}
}
sb.append("上面是任务当前这一步的手机截图。请决定"
+ "下一步动作，只输出如下格式的一个 JSON"
+ " 对象：\n");
sb.append("{\"thought\":\"一句话说明你看到了什么、"
+ "为什么这么做\",\"action_type\":\"click\","
+ "\"point\":[x,y]}\n");
sb.append("action_type 可选值与附加字段：\n");
sb.append("- click：点击，必填 point\n");
sb.append("- long_click：长按，必填 point\n");
sb.append("- type：向输入框输入文字，必填 "
+ "text（要输入的文字），point 为输入框位置"
+ "（可选）。注意：若不能确定输入框已被点"
+ "中聚焦（刚进入页面、截图里看不到光标或"
+ "已输入内容时尤其如此），这一步先回 "
+ "click 点那个输入框，下一步再 type，不"
+ "要默认输入框已激活\n");
sb.append("- swipe_up / swipe_down / swipe_left / "
+ "swipe_right：滑动，point 为滑动锚点"
+ "（可选）\n");
sb.append("- swipe：任意方向滑动，必填 swipe_from "
+ "与 swipe_to\n");
sb.append("- wait：页面还在加载，等待，wait_ms 为"
+ "毫秒数\n");
sb.append("- finish：任务已经完成\n");
sb.append("再次提醒：需要输入文字时，不确定输入"
+ "框已聚焦就先 click 输入框、再 type，分"
+ "两步走。\n");
sb.append("所有坐标都是 0-1000 的整数（相对整屏宽"
+ "高的千分比）。只输出 JSON，不要输出其他"
+ "任何文字。");
return sb.toString();
}

/** Mine the first JSON object out of the model
* text and validate it into the canonical action
* shape. Null when anything is off. */
private static JSONObject validate(String content) {
try {
int start = content.indexOf('{');
int end = content.lastIndexOf('}');
if (start < 0 || end <= start) {
SwapLog.i("PREDICT-BRAIN validate: no"
+ " JSON object in model output,"
+ " raw=" + head(content, 300));
return null;
}
JSONObject o;
try {
o = new JSONObject(repairLooseJson(
content.substring(start, end + 1)));
} catch (Throwable t) {
SwapLog.i("PREDICT-BRAIN validate"
+ " failed: " + t + " raw="
+ head(content, 300));
return null;
}
String type = o.optString("action_type", "");
if (!isKnownType(type)) {
SwapLog.i("PREDICT-BRAIN validate:"
+ " unknown action_type=\""
+ type + "\" raw="
+ head(content, 300));
return null;
}
JSONObject out = new JSONObject();
out.put("action_type", type);
out.put("thought",
o.optString("thought", ""));
JSONArray point = validPoint(
o.optJSONArray("point"));
if (point!= null) {
out.put("point", point);
}
if ("click".equals(type)
|| "long_click".equals(type)) {
if (point == null) {
SwapLog.i("PREDICT-BRAIN validate: "
+ type + " without a valid"
+ " point, raw="
+ head(content, 300));
return null;
}
} else if ("type".equals(type)) {
String text = o.optString("text", "");
if (text.isEmpty()) {
text = o.optString("typed_text", "");
}
if (text.isEmpty()) {
SwapLog.i("PREDICT-BRAIN validate:"
+ " type without text, raw="
+ head(content, 300));
return null;
}
out.put("text", text);
} else if ("swipe".equals(type)) {
JSONArray from = validPoint(
o.optJSONArray("swipe_from"));
JSONArray to = validPoint(
o.optJSONArray("swipe_to"));
if (from == null || to == null) {
SwapLog.i("PREDICT-BRAIN validate:"
+ " swipe without"
+ " swipe_from/to, raw="
+ head(content, 300));
return null;
}
out.put("swipe_from", from);
out.put("swipe_to", to);
} else if ("wait".equals(type)) {
long ms = o.optLong("wait_ms", -1);
if (ms < 0) {
ms = o.optLong("duration", 1500);
}
if (ms < 200) {
ms = 200;
}
if (ms > 10000) {
ms = 10000;
}
out.put("wait_ms", ms);
}
return out;
} catch (Throwable t) {
SwapLog.i("PREDICT-BRAIN validate failed: "
+ t + " raw=" + head(content, 300));
return null;
}
}

/** Loosen one notch (probe v0.54): models
* occasionally emit a coordinate pair with a
* space instead of a comma — "point":[827 73] is
* the exact shape the probe's first device run
* died on. Rewrite "[<num> <num>]" to
* "[<num>,<num>]" before parsing. */
private static String repairLooseJson(String s) {
try {
return s.replaceAll(
"\\[\\s*(-?\\d+(?:\\.\\d+)?)\\s+"
+ "(-?\\d+(?:\\.\\d+)?)"
+ "\\s*\\]",
"[$1,$2]");
} catch (Throwable t) {
return s;
}
}

private static boolean isKnownType(String type) {
return "click".equals(type)
|| "long_click".equals(type)
|| "type".equals(type)
|| "swipe_up".equals(type)
|| "swipe_down".equals(type)
|| "swipe_left".equals(type)
|| "swipe_right".equals(type)
|| "swipe".equals(type)
|| "wait".equals(type)
|| "finish".equals(type);
}

/** [x, y] with both coordinates clamped to
* 0..1000 and rounded to ints; null when the
* shape is wrong. */
private static JSONArray validPoint(JSONArray a) {
try {
if (a == null || a.length()!= 2) {
return null;
}
JSONArray out = new JSONArray();
out.put(clampCoord(a.getDouble(0)));
out.put(clampCoord(a.getDouble(1)));
return out;
} catch (Throwable t) {
return null;
}
}

private static int clampCoord(double v) {
long r = Math.round(v);
if (r < 0) {
r = 0;
}
if (r > 1000) {
r = 1000;
}
return (int) r;
}

private static void reply(Context ctx, int step,
long token, boolean ok, String result,
String error) {
try {
Intent it = new Intent(
AicyBorrow.ACTION_BRAIN_REPLY);
it.setPackage(PKG_TASKAGENT);
it.putExtra("step", step);
it.putExtra("token", token);
it.putExtra("ok", ok);
if (result!= null) {
it.putExtra("result", result);
}
if (error!= null) {
it.putExtra("error", error);
}
ctx.sendBroadcast(it);
SwapLog.i("PREDICT-BRAIN step" + step
+ " reply sent ok=" + ok
+ (ok? "": " error=" + error));
} catch (Throwable t) {
SwapLog.i("PREDICT-BRAIN step" + step
+ " reply send failed: " + t);
}
}

private static String sniffMime(byte[] img) {
if (img!= null && img.length >= 3
&& (img[0] & 0xff) == 0xff
&& (img[1] & 0xff) == 0xd8
&& (img[2] & 0xff) == 0xff) {
return "image/jpeg";
}
return "image/png";
}

private static byte[] readAll(File f) throws Exception {
FileInputStream in = new FileInputStream(f);
try {
ByteArrayOutputStream bos =
new ByteArrayOutputStream();
byte[] buf = new byte[8192];
int n;
while ((n = in.read(buf)) > 0) {
bos.write(buf, 0, n);
}
return bos.toByteArray();
} finally {
in.close();
}
}

private static String head(String s, int cap) {
if (s == null) {
return "null";
}
StringBuilder sb = new StringBuilder();
int n = Math.min(s.length(), cap);
for (int i = 0; i < n; i++) {
char ch = s.charAt(i);
if (ch == '\n' || ch == '\r') {
sb.append(' ');
} else if (ch < 0x20) {
sb.append(' ');
} else {
sb.append(ch);
}
}
if (s.length() > cap) {
sb.append("…");
}
return sb.toString();
}
}
