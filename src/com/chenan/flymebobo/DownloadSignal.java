package com.chenan.flymebobo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

/**
* v986(P1): 下载「判定」唯一实现——纯静态函数类，NS
* 与 SystemUI 钩子共用一份。此前判定有两份复制且已
* 分裂（NS 一份、NotifCollectionHook 一份：包名名单
* 不一致、hook 版多了包名兜底），且语义偏宽（文案含
* 「下载」二字即成立），普通通知误入 KeepDecision
* 的下载豁免（2026-12-03 晚浏览器普通通知 keep=true
* 即此）。本类把判定收成一个函数 + 一份规则数据：
*
* （wei 定）
* 一级（结构化）：extras 的 EXTRA_PROGRESS /
* EXTRA_PROGRESS_MAX / EXTRA_PROGRESS_INDETERMINATE
* 与 CATEGORY_PROGRESS——发帖方明示的进度，最可靠。
* 二级（RemoteViews）：反射读自定义视图的
* setProgress/setMax——系统标准进度条的实际取值。
* 三级（文案启发式）：百分号 / 大小对 / 速度 / 剩余
* 时间——只作兜底：单独不得触发下载结论，须与一、
* 二级任一叠加，或文案信号成组出现（命中 >=2 类，
* 大小对自带两个量计 2）且带下载语境（下载词 /
* download 渠道 / 兜底名单包名任一）。
*
* 全部关键词组与名单集中在 DEFAULT_RULES_JSON
* 一份 JSON 里，经 rules() 单一入口加载内置默认值。
* 将来线上可更新只替换这份 JSON（fromJson 喂入）即
* 生效，不改判定代码；本期不写任何网络拉取。
*
* NO=不是下载 / PROGRESS=进行中 /
* PAUSED=已暂停 / DONE=已完成。完成判定带进度守卫：
* 完成词命中且（无任何进度值 或 融合进度 >=100）才
* 算 DONE——「已下载 73.92M，共 318.35M」这类进行中
* 文案带「已下载」二字、融合进度在 [0,100) 时判
* PROGRESS，不被完成词误触。
*
* 只是兜底腿（提供「下载语境」），
* 单独永远不成立下载结论——主判定必须靠信号本身，
* 换一个没进名单的下载器，靠一/二级信号照样认得出。
*
* 本类不得引用 DownloadParse 之外的业务类（调用方
* 用 DownloadParse 算好原始信号再喂进来），更不得
* 引用 Tracker / UI（重构规矩：依赖单向）。
*/
public final class DownloadSignal {

private DownloadSignal() {
}

public static final int NO = 0;
public static final int PROGRESS = 1;
public static final int PAUSED = 2;
public static final int DONE = 3;

// ================= 规则数据（可序列化，单一入口） =================

public static final class Rules {
/** 规则版本号（线上层靠它判新旧，内置默认 = 1）。 */
public int version;
/** 命中即否决（上传/备份/同步类不是下载）。 */
public String[] vetoWords;
/** 下载语境词（标题/正文命中算语境之一）。 */
public String[] contextWords;
/** 完成词（命中 + 进度守卫 + 语境 → DONE）。 */
public String[] doneWords;
/** 暂停词（进行中 + 命中 → PAUSED，口径同面板 v814）。 */
public String[] pauseWords;
/** 兜底包名名单（精确匹配，只提供语境）。 */
public String[] downloaderPkgs;
/** 包名兜底的子串匹配（只提供语境）。 */
public String[] pkgContains;
/** 渠道 id 里的下载关键词（小写比较）。 */
public String channelKeyword;
}

/** 内置默认规则（JSON）。线上更新将来替换此串即可。 */
private static final String DEFAULT_RULES_JSON = "{"
+ "\"version\":1,"
+ "\"vetoWords\":[\"上传\",\"备份\",\"同步\"],"
+ "\"contextWords\":[\"下载\"],"
+ "\"doneWords\":[\"下载完成\",\"安装完成\",\"已完成\","
+ "\"下载完毕\",\"已下载\",\"下载成功\",\"download complete\"],"
+ "\"pauseWords\":[\"已暂停\",\"暂停\",\"Paused\"],"
+ "\"downloaderPkgs\":["
+ "\"com.meizu.mstore\",\"com.xiaomi.market\","
+ "\"com.huawei.appmarket\",\"com.oppo.market\","
+ "\"com.vivo.appstore\",\"com.bbk.appstore\","
+ "\"com.tencent.android.qqdownloader\","
+ "\"com.android.vending\",\"com.android.browser\","
+ "\"com.UCMobile\",\"com.tencent.mtt\","
+ "\"com.baidu.searchbox\",\"org.mozilla.firefox\","
+ "\"com.microsoft.emmx\",\"com.quark.browser\","
+ "\"com.qihoo.browser\",\"com.opera.browser\","
+ "\"com.android.providers.downloads\",\"com.dv.adm\"],"
+ "\"pkgContains\":[\"download\",\"downloader\"],"
+ "\"channelKeyword\":\"download\""
+ "}";

private static volatile Rules activeRules;

/** 规则单一入口：本期加载内置默认值（懒加载一次）。 */
public static Rules rules() {
Rules r = activeRules;
if (r == null) {
synchronized (DownloadSignal.class) {
r = activeRules;
if (r == null) {
r = fromJson(DEFAULT_RULES_JSON);
activeRules = r;
}
}
}
// v990(P5): 首次取规则时顺手应用一次线上缓存
// （NS 拉取落盘的那份；版本不低于内置才生效，
// 见 applyRulesJson）。只试一次，失败静默。
if (!externalTried) {
externalTried = true;
applyRulesFile(RULES_CACHE_PATH);
r = activeRules;
}
return r;
}

/** v990(P5): 线上规则缓存文件（外部专属目录）——
* NS 拉到新规则后落这里，任何进程（NS / SystemUI）
* 首次取规则时顺手读一次应用（版本不低于现行才
* 生效），两边判定保持同一份规则。文件不存在/
* 损坏时静默用内置默认，判定永不因线上层缺位。 */
public static final String RULES_CACHE_PATH =
"/sdcard/Android/data/com.chenan.flymebobo"
+ "/files/download_rules.json";

private static volatile boolean externalTried;

/** 现行规则版本号（验收/日志用）。 */
public static int rulesVersion() {
return rules().version;
}

/**
* 应用一份线上/缓存规则 JSON：解析成功、三组关键
* 词（否决/语境/完成）都非空、且版本不低于现行才
* 换上；任一不满足拒绝并保留现行规则。返回是否
* 已应用。
*/
public static synchronized boolean applyRulesJson(
String json) {
if (json == null || json.isEmpty()) {
return false;
}
Rules next;
try {
next = fromJson(json);
} catch (Throwable th) {
return false;
}
if (next.vetoWords.length == 0
|| next.contextWords.length == 0
|| next.doneWords.length == 0) {
return false;
}
Rules cur = activeRules;
int curVersion = cur != null ? cur.version : 1;
if (next.version < curVersion) {
return false;
}
activeRules = next;
return true;
}

/** 从文件读一份规则 JSON 并尝试应用（缓存路径用）。 */
public static boolean applyRulesFile(String path) {
try {
java.io.File f = new java.io.File(path);
if (!f.isFile() || f.length() == 0
|| f.length() > 256 * 1024) {
return false;
}
java.io.FileInputStream in =
new java.io.FileInputStream(f);
try {
java.io.ByteArrayOutputStream bos =
new java.io.ByteArrayOutputStream();
byte[] buf = new byte[4096];
int n;
while ((n = in.read(buf)) > 0) {
bos.write(buf, 0, n);
}
return applyRulesJson(
new String(bos.toByteArray(), "UTF-8"));
} finally {
in.close();
}
} catch (Throwable th) {
return false;
}
}

/** 把一份规则 JSON 解析成 Rules（线上层走 fromJson / applyRulesJson）。 */
public static Rules fromJson(String json) {
Rules r = new Rules();
try {
JSONObject o = new JSONObject(json);
r.version = o.optInt("version", 0);
r.vetoWords = strArr(o, "vetoWords");
r.contextWords = strArr(o, "contextWords");
r.doneWords = strArr(o, "doneWords");
r.pauseWords = strArr(o, "pauseWords");
r.downloaderPkgs = strArr(o, "downloaderPkgs");
r.pkgContains = strArr(o, "pkgContains");
r.channelKeyword = o.optString("channelKeyword", "download");
} catch (Throwable th) {
// 规则数据损坏时退到最小安全集：只保留否决词，
// 其余为空（判定从严，宁漏判不误判豁免）。
r.vetoWords = new String[]{"上传", "备份", "同步"};
r.contextWords = new String[0];
r.doneWords = new String[0];
r.pauseWords = new String[0];
r.downloaderPkgs = new String[0];
r.pkgContains = new String[0];
r.channelKeyword = "download";
}
if (r.vetoWords == null) {
r.vetoWords = new String[0];
}
if (r.contextWords == null) {
r.contextWords = new String[0];
}
if (r.doneWords == null) {
r.doneWords = new String[0];
}
if (r.pauseWords == null) {
r.pauseWords = new String[0];
}
if (r.downloaderPkgs == null) {
r.downloaderPkgs = new String[0];
}
if (r.pkgContains == null) {
r.pkgContains = new String[0];
}
return r;
}

/** 把 Rules 序列化回 JSON（线上层下发/缓存的形态）。 */
public static String toJson(Rules r) {
try {
JSONObject o = new JSONObject();
o.put("version", r.version);
o.put("vetoWords", new JSONArray(java.util.Arrays.asList(r.vetoWords)));
o.put("contextWords", new JSONArray(java.util.Arrays.asList(r.contextWords)));
o.put("doneWords", new JSONArray(java.util.Arrays.asList(r.doneWords)));
o.put("pauseWords", new JSONArray(java.util.Arrays.asList(r.pauseWords)));
o.put("downloaderPkgs", new JSONArray(java.util.Arrays.asList(r.downloaderPkgs)));
o.put("pkgContains", new JSONArray(java.util.Arrays.asList(r.pkgContains)));
o.put("channelKeyword", r.channelKeyword);
return o.toString();
} catch (Throwable th) {
return DEFAULT_RULES_JSON;
}
}

private static String[] strArr(JSONObject o, String key) {
try {
JSONArray a = o.optJSONArray(key);
if (a == null) {
return new String[0];
}
String[] out = new String[a.length()];
for (int i = 0; i < a.length(); i++) {
out[i] = a.optString(i, "");
}
return out;
} catch (Throwable th) {
return new String[0];
}
}

// ================= 判定 =================

/**
* 统一判定。原始信号由调用方用 DownloadParse 算好：
*
* @param structuredLevel 一级结构化信号强度：2 =
* extras 有真进度值（progressMax>0）或
* CATEGORY_PROGRESS；1 = 只有不确定进度
* （EXTRA_PROGRESS_INDETERMINATE，无值）；0 = 无
* @param remoteViewsProgress 二级：RemoteViews 读到进度
* @param fusedPct 融合百分比（DownloadParse.readPct），-1 无
* @param textPct 三级：只由文案得出的百分比，-1 无
* @param textHits 三级：文案信号命中计数（大小对计 2）
*/
public static int judge(String pkg, String channelId,
String title, String text,
int structuredLevel, boolean remoteViewsProgress,
int fusedPct, int textPct, int textHits) {
Rules r = rules();
// 0) 否决：上传/备份/同步永远不是下载（旧口径保留）。
if (containsAny(title, r.vetoWords)
|| containsAny(text, r.vetoWords)) {
return NO;
}
boolean context = hasContext(r, pkg, channelId, title, text);
// 1) 完成：完成词 + 进度守卫 + 语境（或一/二级
// 信号在场）。进度守卫挡住「已下载 X，共 Y」
// 这类进行中文本被完成词误触。
if (doneHit(title, text)
&& (fusedPct < 0 || fusedPct >= 100)
&& (context || structuredLevel > 0
|| remoteViewsProgress)) {
return DONE;
}
// 2) 进行中：一级（有值）或二级信号在场即成立
// （最可靠的证据，不要求文案——纯进度条、
// 无文案的下载靠这一条认出来）。只有不确定
// 进度（无值）时降一档：须再叠加下载语境，
// 防任意应用的「加载中」转圈通知误入豁免。
if (structuredLevel >= 2 || remoteViewsProgress
|| (structuredLevel == 1 && context)) {
return pausedOverlay(r, title, text)
? PAUSED: PROGRESS;
}
// 3) 三级文案：必须成组（>=2）且带下载语境。
// 单独一个百分号/一句「下载」永远不成立——
// 浏览器那种只有文案、无任何进度的普通通知
// 从这里被挡在豁免之外。
if (textHits >= 2 && context) {
return pausedOverlay(r, title, text)
? PAUSED: PROGRESS;
}
return NO;
}

/** 下载语境：下载词 / download 渠道 / 兜底名单包名，任一即可（只作语境，不单独成立）。 */
private static boolean hasContext(Rules r, String pkg,
String channelId, String title, String text) {
if (containsAny(title, r.contextWords)
|| containsAny(text, r.contextWords)) {
return true;
}
if (channelId!= null && r.channelKeyword!= null
&&!r.channelKeyword.isEmpty()
&& channelId.toLowerCase(Locale.US)
.contains(r.channelKeyword)) {
return true;
}
return pkg!= null && isDownloaderPkg(r, pkg);
}

/** 兜底腿：包名在名单内（精确）或含兜底子串。只提供语境。 */
public static boolean isDownloaderPkg(String pkg) {
return pkg!= null && isDownloaderPkg(rules(), pkg);
}

private static boolean isDownloaderPkg(Rules r, String pkg) {
for (String p: r.downloaderPkgs) {
if (pkg.equals(p)) {
return true;
}
}
String lower = pkg.toLowerCase(Locale.US);
for (String sub: r.pkgContains) {
if (sub!= null &&!sub.isEmpty() && lower.contains(sub)) {
return true;
}
}
return false;
}

private static boolean pausedOverlay(Rules r, String title,
String text) {
return containsAny(title, r.pauseWords)
|| containsAny(text, r.pauseWords);
}

/** 完成词是否命中（英文词大小写不敏感，口径同旧 isDownloadComplete）。 */
public static boolean doneHit(String title, String text) {
return doneHitIn(title) || doneHitIn(text);
}

private static boolean doneHitIn(String s) {
if (s == null) {
return false;
}
String lower = null;
for (String w: rules().doneWords) {
if (w == null || w.isEmpty()) {
continue;
}
if (isAscii(w)) {
if (lower == null) {
lower = s.toLowerCase(Locale.ROOT);
}
if (lower.contains(w.toLowerCase(Locale.ROOT))) {
return true;
}
} else if (s.contains(w)) {
return true;
}
}
return false;
}

private static boolean isAscii(String s) {
for (int i = 0; i < s.length(); i++) {
if (s.charAt(i) > 127) {
return false;
}
}
return true;
}

private static boolean containsAny(String s, String... words) {
if (s == null || words == null) {
return false;
}
for (String w: words) {
if (w!= null &&!w.isEmpty() && s.contains(w)) {
return true;
}
}
return false;
}
}
