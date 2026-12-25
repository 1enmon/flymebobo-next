package com.chenan.flymebobo;

import java.util.Calendar;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** v1364: 通知记账本地识别（纯逻辑，不依赖
* Android 框架，可进单测 harness）。
*
* 口径（预览 zhang-ben-tong-zhi-he-yan-yu-lan，
* wei 2026-12-24 22:13 点头）：付款按通知来，
* 不按平台分路——任何 App 的付款 / 收款 / 退款
* 通知都进同一条管线；本地先提五项（商家名称、
* 金额、付款平台、付款时间、方向）再给消费分类
* 初判，然后发 AI 校验；去重交给 AI 校验来判
* （金额、商家、付款时间三项全部一样才叫重合），
* 本地不做机械比对、没有 5 分钟窗口；不勾账单、
* 不读库；抓不到通知就不记，不硬凑。
*
* v1363 的三渠道识别类已整件撤掉：5 分钟窗口去重
* 、账单 JSON 解析、微信支付聊天记录解析、账单/
* 聊天记录准源，全部随勾账单那条线一起走（wei
* 2026-12-24 18:55 定不勾账单了）。金额正则与店
* 名清洗从旧实现原样搬过来，只扩了状态词。 */
public final class LedgerNotify {

public static final String WECHAT_PKG = "com.tencent.mm";
public static final String ALIPAY_PKG =
"com.eg.android.AlipayGphone";

// 付款平台（本地判 + AI 核）：发通知的 App
// 不等于付款平台——美团发的通知，钱可能是
// 微信付的（预览例 2）。
public static final String PAY_WECHAT = "wechat";
public static final String PAY_ALIPAY = "alipay";
public static final String PAY_BANK = "bank";
public static final String PAY_OTHER = "other";
public static final String PAY_UNKNOWN = "";

public static final int KIND_SKIP = 0;
public static final int KIND_EXPENSE = 1;
public static final int KIND_INCOME = 2;

// 本地识别结论：OK 全提得出；FIX 店名不合
// 格（状态词/按钮字/半句话），其余提得出，
// 等 AI 按原文纠正；SUSPECT 有金额、没付款
// 动作（券提醒/活动推送），等 AI 判是不是
// 交易；NO_AMOUNT 有付款样子、没完整金额，
// 不硬记；SKIP 内部转账，不进收支账。
public static final int LOCAL_OK = 0;
public static final int LOCAL_FIX = 1;
public static final int LOCAL_SUSPECT = 2;
public static final int LOCAL_NO_AMOUNT = 3;
public static final int LOCAL_SKIP = 4;

public static String statusName(int status) {
if (status == LOCAL_OK) return "ok";
if (status == LOCAL_FIX) return "fix";
if (status == LOCAL_SUSPECT) return "suspect";
if (status == LOCAL_NO_AMOUNT) return "no-amount";
return "skip";
}

/** 本地识别结果。shop 为空 = 提不出有效店名
* （shopBad 留着被拦掉的那个坏值，供日志与
* AI 对照）；payTimeMs = -1 = 通知里没写付
* 款时间（记账用通知到的时间，但三项凑不齐，
* AI 没法判重合，见预览第五处先定）。
* v1366: shopPlaceholder = shop 栏是平台名占
* 位（通知里没店名、按发通知的平台填的，不
* 是真店名），只在平台名兜底时为 true。 */
public static final class Local {
public int status = LOCAL_SKIP;
public int kind = KIND_SKIP;
public boolean refund = false;
public double amount;
public String amountText = "";
public String shop = "";
public String shopBad = "";
public boolean shopPlaceholder = false;
public String pay = PAY_UNKNOWN;
public long payTimeMs = -1;
public String payTimeText = "";
public boolean payTimeMissing = true;
public String category = "其他";
public String src = "";
public String reason = "";
}

private LedgerNotify() {
}

/** 本机默认短信 App 包名（运行时取，MorningReceiver
* 每轮扫描开始时刷新；空时短信那路不认）。 */
public static volatile String smsPackage = "";

public static void setSmsPackage(String pkg) {
smsPackage = pkg == null? "": pkg;
}

// ---- 金额（v1363 原样） ----

private static final Pattern AMOUNT_PAT = Pattern.compile(
"(?:¥|￥)\\s*\\d+(?:\\.\\d+)?|\\d+(?:\\.\\d+)?\\s*元");

public static String amountOf(String text) {
if (text == null) return "";
Matcher m = AMOUNT_PAT.matcher(text);
return m.find()? m.group(0): "";
}

public static double amountVal(String amountText) {
try {
if (amountText == null) return 0;
Matcher m = Pattern.compile(
"\\d+(?:\\.\\d+)?").matcher(amountText);
return m.find()
? Double.parseDouble(m.group(0)): 0;
} catch (Throwable t) {
return 0;
}
}

// ---- 店名 ----

/** 永远不当店名的词（v1363 清单 + v1364 补：
* “已扣费”“点击领取”是 2026-12-24 真机坏
* 掉的那两条；“将退还至”“订单”是半句话/
* 通知套话）。 */
private static final String[] PAY_STATUS_WORDS = {
"您已成功付款", "付款成功", "支付成功",
"已付款", "商家已接单", "已接单",
"商品已送达", "已送达", "正在配送",
"配送中", "骑手正在", "骑手已", "订单已",
"取餐", "送餐", "外卖", "美团",
"微信支付", "支付宝", "交易提醒",
"已收款", "收款成功", "到账", "入账",
"转账成功", "退款成功", "已退款",
"扣款", "消费", "支出", "尾号",
"银行卡", "储蓄卡", "信用卡", "借记卡",
"余额", "零钱", "通知", "消息", "提醒",
"交易", "付款", "支付", "收款", "转账",
"退款", "提现",
"你有一笔", "有一笔",
// v1366: “您的/你的”也是通知套话（“您的美团订
// 单…”剥剩的“您的”不能当店名，run 4 实证）。
"您的", "你的",
"工商银行", "建设银行", "农业银行",
"中国银行", "招商银行", "交通银行",
"邮政储蓄", "邮储银行", "浦发银行",
"中信银行", "光大银行", "民生银行",
"平安银行", "兴业银行", "重庆银行",
"农商银行", "农村商业银行", "银行",
// v1364: 真机坏掉的那几条 + 通知套话。
// v1366: “详情”也是按钮字（“点击查看详情>”
// 剥掉“点击查看”剩下的“详情>”不能当店名）。
"已扣费", "点击领取", "点击使用",
"点击查看", "详情", "支付凭证", "付款凭证",
"收款凭证", "交易成功", "扣费成功",
"消费成功", "已到账", "已入账",
"已消费", "已支出", "付款金额",
"支付金额", "订单号", "流水号",
"交易单号", "备注", "附言",
"将退还至", "即将到期", "通兑券",
"订单", "商品",
};

/** 再怎么也不当店名的裸词（“将退还至中国”
* 剥掉“将退还至”剩下的“中国”也在内——
* 预览例 7：半句话直接判不合格）。 */
private static final String[] NON_MERCHANT_WORDS = {
"中国", "账户", "余额", "零钱", "储蓄卡",
"信用卡", "借记卡", "银行卡", "尾号",
"卡号", "人民币", "元", "点击", "领取",
};

/** 从通知标题/正文里抠店名：去金额、去状态词，
* 取最长的一段（2–12 字）。抠不到返回空串。 */
public static String cleanPayShop(String title,
String text) {
try {
String hay = (title == null? "": title)
+ " " + (text == null? "": text);
hay = hay.replaceAll(
"(?:¥|￥)\\s*\\d+(?:\\.\\d+)?|\\d+"
+ "(?:\\.\\d+)?\\s*元", " ");
hay = hay.replaceAll("（[^）]*）", " ");
hay = hay.replaceAll("\\([^)]*\\)", " ");
for (String w: PAY_STATUS_WORDS) {
hay = hay.replace(w, " ");
}
hay = hay.replaceAll(
"[\\[\\]：:，,！!。·\\-\\d\\s「」『』《》〈〉【】…]+",
" ");
String best = "";
for (String part: hay.split(" ")) {
String p = part.trim();
if (p.length() >= 2 && p.length() <= 12
&& p.length() > best.length()) {
best = p;
}
}
return best;
} catch (Throwable ignored) {
return "";
}
}

/** 抠出来的店名能不能当店名：空、裸词、含状
* 态词/按钮字/“即将到期”这类半句话的，都不
* 行（等 AI 按原文纠正，原文里没有就待确认）。 */
public static boolean isValidShop(String shop) {
if (shop == null) return false;
String s = shop.trim();
if (s.isEmpty()) return false;
for (String w: NON_MERCHANT_WORDS) {
if (s.equals(w)) return false;
}
for (String w: PAY_STATUS_WORDS) {
if (s.contains(w)) return false;
}
if (s.contains("点击") || s.contains("即将到期")
|| s.contains("通兑券")) return false;
return true;
}

/** 账本里已有的旧条目是不是垃圾店名（预览第
* 四处先定：不自动动，列出来等他确认了再改）。 */
public static boolean isGarbageShop(String shop) {
return!isValidShop(shop);
}

// ---- 消费分类（预览六类，本地先分、AI 再核，
// 拿不准进“其他”不拦账） ----

/** 只认六类：餐饮 / 出行 / 购物 / 生活 / 住房 /
* 其他。注意水电、话费、物业归生活，房租、房贷
* 归住房（预览例表；别沿用旧 deriveExpense-
* Purpose 把水电划进住房那套）。 */
public static String categoryOf(String shop,
String text) {
String t = (shop == null? "": shop)
+ " " + (text == null? "": text);
if (t.contains("房租") || t.contains("房贷")) {
return "住房";
}
if (t.contains("外卖") || t.contains("火锅")
|| t.contains("奶茶") || t.contains("餐馆")
|| t.contains("饭店") || t.contains("食堂")
|| t.contains("面馆") || t.contains("烧烤")
|| t.contains("快餐") || t.contains("小吃")
|| t.contains("咖啡") || t.contains("茶饮")
|| t.contains("面包") || t.contains("蛋糕")
|| t.contains("餐厅") || t.contains("美食")
|| t.contains("点餐")) {
return "餐饮";
}
if (t.contains("打车") || t.contains("地铁")
|| t.contains("公交") || t.contains("机票")
|| t.contains("火车票") || t.contains("加油")
|| t.contains("停车") || t.contains("高速")
|| t.contains("滴滴") || t.contains("出租车")
|| t.contains("网约车")) {
return "出行";
}
if (t.contains("拼多多") || t.contains("淘宝")
|| t.contains("京东") || t.contains("便利店")
|| t.contains("超市") || t.contains("商场")
|| t.contains("购物") || t.contains("服装")
|| t.contains("美妆") || t.contains("电器")
|| t.contains("数码")) {
return "购物";
}
if (t.contains("水电") || t.contains("话费")
|| t.contains("物业") || t.contains("宽带")
|| t.contains("日用") || t.contains("燃气")
|| t.contains("取暖") || t.contains("理发")
|| t.contains("洗衣") || t.contains("家政")
|| t.contains("快递")) {
return "生活";
}
return "其他";
}

/** 预览六类之一才算合法分类（AI 回的分类只认
* 这六类；医疗/娱乐这些预览没有的类不认，
* 用本地分类兜底）。 */
public static boolean isLedgerCategory(String cat) {
return "餐饮".equals(cat) || "出行".equals(cat)
|| "购物".equals(cat) || "生活".equals(cat)
|| "住房".equals(cat) || "其他".equals(cat);
}

// ---- 付款时间 ----

/** 从通知正文里提这笔的付款时间（毫秒）。依次
* 认：yyyy-MM-dd HH:mm、M月d日 HH:mm、昨天
* HH:mm、今天 HH:mm、单独 HH:mm（当天）。提
* 不出返回 -1（记账用通知到的时间，但三项凑
* 不齐，AI 没法判重合）。单独 HH:mm 解出来
* 比通知到时晚 5 分钟以上时往前挪一天（跨夜
* 的通知）。 */
public static long payTimeOf(String text,
long notifyTs) {
try {
if (text == null) return -1;
Calendar base = Calendar.getInstance();
base.setTimeInMillis(notifyTs);
int year = base.get(Calendar.YEAR);
int month = base.get(Calendar.MONTH);
int day = base.get(Calendar.DAY_OF_MONTH);
Matcher m = Pattern.compile(
"(\\d{4})[-/](\\d{1,2})[-/](\\d{1,2})"
+ "\\s+(\\d{1,2})[:：](\\d{2})")
.matcher(text);
if (m.find()) {
Calendar c = Calendar.getInstance();
c.set(Integer.parseInt(m.group(1)),
Integer.parseInt(m.group(2)) - 1,
Integer.parseInt(m.group(3)),
Integer.parseInt(m.group(4)),
Integer.parseInt(m.group(5)), 0);
c.set(Calendar.MILLISECOND, 0);
return c.getTimeInMillis();
}
m = Pattern.compile(
"(\\d{1,2})月(\\d{1,2})日\\s*"
+ "(\\d{1,2})[:：](\\d{2})")
.matcher(text);
if (m.find()) {
Calendar c = Calendar.getInstance();
c.set(year, Integer.parseInt(m.group(1)) - 1,
Integer.parseInt(m.group(2)),
Integer.parseInt(m.group(3)),
Integer.parseInt(m.group(4)), 0);
c.set(Calendar.MILLISECOND, 0);
return c.getTimeInMillis();
}
m = Pattern.compile(
"昨天\\s*(\\d{1,2})[:：](\\d{2})")
.matcher(text);
if (m.find()) {
Calendar c = Calendar.getInstance();
c.set(year, month, day,
Integer.parseInt(m.group(1)),
Integer.parseInt(m.group(2)), 0);
c.set(Calendar.MILLISECOND, 0);
c.add(Calendar.DAY_OF_MONTH, -1);
return c.getTimeInMillis();
}
m = Pattern.compile(
"今天\\s*(\\d{1,2})[:：](\\d{2})")
.matcher(text);
if (m.find()) {
Calendar c = Calendar.getInstance();
c.set(year, month, day,
Integer.parseInt(m.group(1)),
Integer.parseInt(m.group(2)), 0);
c.set(Calendar.MILLISECOND, 0);
return c.getTimeInMillis();
}
m = Pattern.compile(
"(\\d{1,2})[:：](\\d{2})").matcher(text);
if (m.find()) {
Calendar c = Calendar.getInstance();
c.set(year, month, day,
Integer.parseInt(m.group(1)),
Integer.parseInt(m.group(2)), 0);
c.set(Calendar.MILLISECOND, 0);
long t = c.getTimeInMillis();
if (t > notifyTs + 5L * 60L * 1000L) {
c.add(Calendar.DAY_OF_MONTH, -1);
t = c.getTimeInMillis();
}
return t;
}
return -1;
} catch (Throwable ignored) {
return -1;
}
}

// ---- 付款平台 ----

private static final String[] BANK_WORDS = {
"银行", "储蓄卡", "信用卡", "借记卡",
"尾号", "卡号", "工商", "建设", "农业",
"招商", "交通", "邮储", "浦发", "中信",
"光大", "民生", "平安", "兴业",
"重庆银行", "农商",
};

private static final String[] OTHER_PAY_WORDS = {
"京东支付", "云闪付", "翼支付",
"苏宁支付", "美团支付", "抖音支付",
};

/** 判这笔到底是谁付的——先看正文关键词（发
* 通知的 App 不等于付款平台），再看发通知的
* 包；v1366: 最后还认不出就按发通知的平台记
* （other 兜底，不拦账），不再返回 "" 等 AI
* 核——原文里没写付款方式不进待确认。 */
public static String payPlatformOf(String pkg,
String both, String smsPkg) {
try {
if (both.contains("微信支付")
|| both.contains("微信")) {
return PAY_WECHAT;
}
if (both.contains("支付宝")) {
return PAY_ALIPAY;
}
for (String w: BANK_WORDS) {
if (both.contains(w)) return PAY_BANK;
}
for (String w: OTHER_PAY_WORDS) {
if (both.contains(w)) return PAY_OTHER;
}
if (WECHAT_PKG.equals(pkg)) return PAY_WECHAT;
if (ALIPAY_PKG.equals(pkg)) return PAY_ALIPAY;
if (smsPkg!= null &&!smsPkg.isEmpty()
&& smsPkg.equals(pkg)) return PAY_BANK;
// v1366: 正文里没写用什么付的，先按发通知
// 的平台记（美团/京东等 App 自身就是付款渠
// 道，other 兜底），不拦账；后面对上微信/
// 支付宝那条，AI 判重合时再改成真付款平台。
return PAY_OTHER;
} catch (Throwable ignored) {
return PAY_UNKNOWN;
}
}

/** 付款平台展示名（账本渠道字段与页筛用）：
* wechat=微信，alipay=支付宝，bank=银行卡，
* 其他/未知=其他。 */
public static String payDisplay(String pay) {
if (PAY_WECHAT.equals(pay)) return "微信";
if (PAY_ALIPAY.equals(pay)) return "支付宝";
if (PAY_BANK.equals(pay)) return "银行卡";
return "其他";
}

// ---- 平台名占位（v1366） ----

/** 美团包名（外卖 App 同前缀，见
* platformNameOf 的 startsWith；label 以
* “美团”开头的也算同一家）。 */
public static final String MEITUAN_PKG =
"com.sankuai.meituan";

/** 银行短信按发通知的平台填店名时，优先写
* 具体银行名（正文里找得到就写），找不到写
* “银行卡”。 */
private static final String[] BANK_NAMES = {
"工商银行", "建设银行", "农业银行",
"中国银行", "招商银行", "交通银行",
"邮政储蓄银行", "邮储银行", "浦发银行",
"中信银行", "光大银行", "民生银行",
"平安银行", "兴业银行", "重庆银行",
"农商银行", "农村商业银行",
};

/** v1366: 发通知的平台名——通知里没有店名
* 时，店名就写这个（预览：美团通知写“美
* 团”）。微信支付通知写“微信支付”，支付
* 宝通知写“支付宝”，银行短信写具体银行名
* （找不到写“银行卡”），别的 App 写它的
* 展示名（label），都拿不到写“其他”。 */
public static String platformNameOf(String pkg,
String label, String text, String smsPkg) {
try {
if (WECHAT_PKG.equals(pkg)) return "微信支付";
if (ALIPAY_PKG.equals(pkg)) return "支付宝";
if (pkg != null
&& pkg.startsWith(MEITUAN_PKG)) return "美团";
if (label != null && label.startsWith("美团")) {
return "美团";
}
if (smsPkg != null && !smsPkg.isEmpty()
&& smsPkg.equals(pkg)) {
String t = text == null ? "" : text;
for (String b : BANK_NAMES) {
if (t.contains(b)) return b;
}
return "银行卡";
}
if (label != null && !label.isEmpty()) {
return label;
}
return "其他";
} catch (Throwable ignored) {
return "其他";
}
}

/** v1366: 正文里有没有明确的付款动作（只看
* 正文、不看标题——标题里的“微信支付”是发
* 通知的服务号名，不算付款动作；例 6“¥9.63
* 点击领取”正文里没有付款动词，不算确认付
* 款，店名不写平台名，等 AI 判）。 */
private static boolean hasTextPayAction(String text) {
if (text == null) return false;
return hasAny(text,
"付款", "支付", "扣款", "扣费", "支出",
"消费", "入账", "到账", "收款", "退款",
"转账", "转出", "转入");
}

/** v1366: 有效店名——AI 定的优先，其次本地
* 提的，再没有就按发通知的平台名填（没店名
* 写平台名，不留空）。 */
public static String effectiveShop(String aiShop,
String localShop, String pkg, String label,
String text, String smsPkg) {
if (aiShop != null && !aiShop.isEmpty()) {
return aiShop;
}
if (localShop != null && !localShop.isEmpty()) {
return localShop;
}
return platformNameOf(pkg, label, text, smsPkg);
}

/** v1366: 这个店名是不是平台名占位（通知里
* 没店名、按发通知平台填的，不是真店名）。
* 空店名不算占位。 */
public static boolean isPlaceholderShop(String shop,
String pkg, String label, String text,
String smsPkg) {
if (shop == null || shop.isEmpty()) return false;
String pn = platformNameOf(pkg, label, text,
smsPkg);
return !pn.isEmpty() && pn.equals(shop);
}

// ---- 本地识别 ----

private static boolean hasAny(String s,
String... words) {
if (s == null) return false;
for (String w: words) {
if (s.contains(w)) return true;
}
return false;
}

private static boolean isInternalTransfer(String both) {
return both.contains("提现")
|| both.contains("零钱提现")
|| both.contains("提现到")
|| both.contains("余额宝转入")
|| both.contains("余额宝转出");
}

private static Local local(int status, int kind,
boolean refund, double amount,
String amountText, String shop,
String shopBad, String pay, long payTimeMs,
String category, String src, String reason,
boolean shopPlaceholder) {
Local l = new Local();
l.status = status;
l.kind = kind;
l.refund = refund;
l.amount = amount;
l.amountText = amountText == null? "": amountText;
l.shop = shop == null? "": shop;
l.shopBad = shopBad == null? "": shopBad;
l.shopPlaceholder = shopPlaceholder;
l.pay = pay == null? PAY_UNKNOWN: pay;
l.payTimeMs = payTimeMs;
l.payTimeMissing = payTimeMs <= 0;
l.category = category == null? "其他": category;
l.src = src == null? "": src;
l.reason = reason == null? "": reason;
return l;
}

/** journal 一行（pkg/label/title/text/通知到
* 时）本地识别成一笔账的候选。返回 null = 不
* 是付款/收款/退款通知那路（普通聊天、公众号、
* 验证码短信等）；其余都返回 Local，由调用方
* 按 status 分流：OK/FIX/SUSPECT 进核验队，
* NO_AMOUNT 记一行日志不硬记，SKIP 是内部转
* 账不进收支。smsPkg 是本机默认短信 App 包
* 名（运行时取，传空时短信那路不认）。 */
public static Local recognize(String pkg,
String label, String title, String text,
long notifyTs, String smsPkg) {
try {
if (pkg == null) return null;
String both = (title == null? "": title)
+ " " + (text == null? "": text);
// 微信只认微信支付服务号的通知，不认
// 普通聊天（标题或正文带“微信支付”才算）。
if (WECHAT_PKG.equals(pkg)
&&!both.contains("微信支付")) {
return null;
}
// 验证码短信永远不是账。
if (both.contains("验证码")) return null;
boolean payAction = hasAny(both,
"付款", "支付", "扣款", "支出", "消费",
"入账", "到账", "收款", "退款", "转账",
"转出", "转入");
boolean coupon = hasAny(both,
"券", "即将到期", "点击使用",
"优惠券", "活动提醒");
if (!payAction &&!coupon) return null;
// 短信那路：银行扣款/入账短信才认（金额
// + 卡词，三者齐了才认；验证码上面已拦）。
boolean isSms = smsPkg!= null
&&!smsPkg.isEmpty()
&& smsPkg.equals(pkg);
if (isSms &&!hasAny(both, BANK_WORDS)
&&!both.contains("微信支付")
&&!both.contains("支付宝")) {
return null;
}
String amt = amountOf(both);
double val = amountVal(amt);
if (val <= 0) {
if (!payAction) return null;
Local l = new Local();
l.status = LOCAL_NO_AMOUNT;
l.reason = "no-amount";
return l;
}
// 内部转账（零钱提现到银行卡、余额宝
// 转入转出）不进收支账。
if (isInternalTransfer(both)) {
Local l = new Local();
l.status = LOCAL_SKIP;
l.amount = val;
l.amountText = amt;
l.src = "internal-transfer";
l.reason = "internal-transfer";
return l;
}
// 有金额、没付款动作 = 券提醒/活动推送，
// 先标可疑，等 AI 判是不是交易。
if (!payAction) {
Local l = new Local();
l.status = LOCAL_SUSPECT;
l.amount = val;
l.amountText = amt;
l.src = "coupon-reminder";
l.reason = "suspect";
l.category = categoryOf("", both);
return l;
}
boolean refund = both.contains("退款");
int kind;
if (refund) {
kind = KIND_INCOME;
} else if (hasAny(both, "入账", "到账", "收款",
"工资", "补贴", "奖金", "报销")) {
kind = KIND_INCOME;
} else {
kind = KIND_EXPENSE;
}
String shopRaw = cleanPayShop(title, text);
boolean shopOk = isValidShop(shopRaw);
String pay = payPlatformOf(pkg, both, smsPkg);
long payTimeMs = payTimeOf(text, notifyTs);
String cat = categoryOf(
shopOk? shopRaw: "", both);
String appLabel = (label == null
|| label.isEmpty())? pkg: label;
String src;
if (refund) {
src = appLabel + "退款提醒";
} else if (kind == KIND_INCOME) {
src = appLabel + "收款提醒";
} else {
src = appLabel + "付款通知";
}
// 三渠道老口径的 src 展示名保留（账本
// 页“来源”行沿用）：微信/支付宝/短信
// 各自的叫法不变。
if (WECHAT_PKG.equals(pkg)) {
src = refund? "微信支付退款提醒"
: kind == KIND_INCOME
? "微信收款提醒"
: "微信支付通知";
} else if (ALIPAY_PKG.equals(pkg)) {
src = refund? "支付宝退款提醒"
: kind == KIND_INCOME
? "支付宝收款提醒"
: "支付宝付款通知";
} else if (isSms) {
src = refund? "银行卡退款提醒"
: kind == KIND_INCOME
? "银行卡入账提醒"
: "银行卡扣款短信";
}
int status = shopOk? LOCAL_OK: LOCAL_FIX;
// v1366: 没店名写平台名——正文里有明确付款
// 动作、又不是退款时，店名提不出就写发通知
// 的平台名（美团通知写“美团”），直接记、不
// 进待确认；退款不填（退款要挂回原支出，没
// 真店名挂不上，先待确认，见预览例 8）；正
// 文里没付款动作的也不填（是不是真付款都没
// 确认，等 AI 判，见预览例 6）。
String effShop = shopOk? shopRaw: "";
String effShopBad = shopOk? "": shopRaw;
boolean placeholder = false;
String fillReason = shopOk? "": "shop-invalid";
if (!shopOk && !refund
&& hasTextPayAction(text)) {
String pn = platformNameOf(pkg, label, text,
smsPkg);
if (pn != null && !pn.isEmpty()) {
effShop = pn;
placeholder = true;
status = LOCAL_OK;
fillReason = "shop-platform";
}
}
// v1366: 店名是“美团”占位、又是美团外卖通知
// 的支出，先按餐饮分（预览例 2）。
if (placeholder && kind == KIND_EXPENSE
&& "美团".equals(effShop)
&& "其他".equals(cat)) {
cat = "餐饮";
}
return local(status, kind, refund, val, amt,
effShop, effShopBad, pay, payTimeMs, cat, src,
fillReason, placeholder);
} catch (Throwable ignored) {
return null;
}
}
}
