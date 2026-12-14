package com.chenan.flymebobo.shade;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
* 字体判定模块（模块化分区 · 字体区）——独立模块，本类是唯一公开入口。
*
* 职责：采样一个面背后的真实像素，按所在带的明暗给面上的文字/矢量
* 图标定色。行为基准 = v1111 的 NotifShade（wei 真机验证过的版本），
* 本文件由其 smali 逐条语义移植。v1117 采样修正（判定公式/阈值/
* 时序未动）：① 采样源改面板已合成快照（Params.bgBitmap，见
* snapshot）；② bandDark 左/上钳位极性改回正常（见 bandDark 注
* 记——原极性使采样带恒从面板左上起算，是 v1116 深红景行字判反
* 的根因之一）。v1118 修复：bandLums 的样本数组改按网格实算大小
* ——此前是定长 1240，而步进用整除截断、实际采样点数系统性超出
* （真机行带约 1250–1450 点），数组越界抛错被 compute 的
* Throwable 兜底静默吞掉，模块在真机上实际从未落过色（v1116/
* v1117 两版皆然，离线复算见 v1118 交付报告）。同版新增回执数
* 据出口 computeEx（Result：配色表 + 逐行判定 RowVerdict + 采
* 样来源），供面板侧适配器拼中继行落日志对账；本模块仍不发广
* 播、不碰日志。
* v1120 全面扩展（wei 2026-12-07 点单「把字体模块扩到全部面」
* + 定版总规则「字体只有纯黑白两色」）：① 配色口径改纯黑白
* ——暗带纯白 0xFFFFFFFF、亮带纯黑 0xFF000000（取代 v1111 实
* 测语义的亮带藏青 0xFF0F172A），层级只靠字号/粗细，mapColor
* 是唯一改点；② 新增单面入口 computeUnit（一个面 = 一个单
* 位：信息卡/音乐卡/底条/长按菜单/时光机页头/药丸各形态/忙
* 碌药丸/识别浮卡），采样三式（面板快照带 / 自身背景 / 自身
* 背景压快照带）；③ collect 升级：带自身不透明背景的
* TextView 一律对自己的底判定（标签 chip、便签 chip、徽章、
* 按钮字同此一路，不再另设 chip 专用路），半透/全透背景回
* 落带判定；被打 ICON_TAG 的 ImageView 出图标配色（矢量图
* 标随面翻色；位图图标不打标、永不碰）；④ walk 认
* NOTE_TAG：便签列对自己的纸面采样判定（面板便签行与悬浮
* 识别浮卡共用同一列工厂，判定路一致）。判定公式/阈值/步
* 进自 v1111 至今一字未动，历版变的只是采样来源与配色表。
*
* 分区规矩（本模块的硬边界）：
* - 只依赖 Android framework 与入参，不引用 com.chenan.flymebobo
* 其他模块的任何类（编译期可查：本包的引用清单为零跨区引用）。
* - 入参（Params / UnitParams）：视图、快照、黑白模式、透明度%、
* 当前皮肤 id——全部由调用方（面板/各面适配器）备齐递入；本
* 模块不读 FeatureFlags、不调 FestSkin、不发不收广播、不碰文件。
* - 出参：「TextView → 目标色」配色表（Assignment）+「ImageView
* → 目标色」图标配色表（IconAssignment），由调用方负责落色；
* 本模块对视图只有读权限（采样/几何/现色），唯一内部状态是
* 面板背景快照缓存（sBmp/sKey，模块内政）。
* - 调用方向只能是调用方 → 本模块；本模块永不反向调用调用方。
* - 全程 fail-open：任何失败返回 null，调用方按原色显示即可。
*/
public final class FontShade {

/** 行标记：面板侧给通知行根视图打的 tag（与 v1111 同字符串）。 */
public static final String ROW_TAG = "fb-notifrow";

/** 便签列标记：便签列（manualNoteColumn 工厂产物）打的 tag
* ——命中时对列自身的纸面背景采样判定，不走面板带。 */
public static final String NOTE_TAG = "fb-shadenote";

/** 矢量图标标记：构建侧给「可翻色的矢量图标」ImageView 打
* 的 tag——命中时出图标配色（调用方以 tint 落色）。位图图
* 标（应用图标/头像/专辑图）永不打此标、永不被碰。 */
public static final String ICON_TAG = "fb-shadeicon";

/** computeUnit 采样式：面板快照里单位所在带。 */
public static final int SAMPLE_SNAPSHOT = 0;
/** computeUnit 采样式：单位根自身的背景（药丸皮/便签纸面/
* 浮卡纸面——背景即整个面的底）。 */
public static final int SAMPLE_OWN_BG = 1;
/** computeUnit 采样式：单位根自身背景压在面板快照带之上
* 合成（半透底的面：长按菜单——底色半透、底下还透着景）。 */
public static final int SAMPLE_OWN_OVER_SNAPSHOT = 2;

/** 入参包（行走查）：调用方（面板）在调用前备齐。 */
public static final class Params {
/** 面板根视图（取背景 Drawable、窗口令牌、缩放与屏幕坐标）。 */
public View panelBox;
/** 行容器视图（在其子树里找打了 ROW_TAG 的行）。 */
public View rowsRoot;
/** 黑白模式：true = 白模式（浅底假设），false = 黑模式。 */
public boolean whiteMode;
/** 面板透明度 %（只进缓存键，与 v1111 同口径）。 */
public int alphaPct;
/** 当前皮肤 id；无皮肤时传 null（缓存键里记 "-"）。 */
public String skinId;
/** 面板已合成背景快照（盒像素空间）：面板侧把行容器
* 隐藏后整盒绘制的结果——行所在区域背后的真实合成
* 画面（景、卡、各层都在内），v1117 起的主采样源。
* 为 null 或尺寸与面板不合时，模块回落旧法（单渲盒
* 背景 Drawable，见 capture）。 */
public Bitmap bgBitmap;
}

/** 入参包（单面判定）：一个面 = 一个单位。 */
public static final class UnitParams {
/** 坐标空间视图：单位矩形按它与本视图的屏幕坐标差 ÷
* 本视图缩放映射到快照上。面板内的面传面板盒；面板
* 外的独立面（药丸/浮卡）传单位根自己（此时采样式只
* 用 SAMPLE_OWN_BG，快照可为 null）。 */
public View spaceView;
/** 单位根视图：判定带 = 它在空间里的矩形；配色收集
* 范围 = 它的整个子树（含它自己）。 */
public View unitRoot;
/** 面板已合成背景快照（空间像素空间）；采样式为
* SAMPLE_OWN_BG 时可为 null。缺失/尺寸不合时快照带
* 采样回落 capture 旧法（单渲空间背景 Drawable）。 */
public Bitmap snapshot;
/** 黑白模式（回退判定与采样合成底色用）。 */
public boolean whiteMode;
/** 采样式：SAMPLE_* 三值之一。 */
public int sampleMode;
}

/** 配色表的一项：把这个 TextView 的字色设为 color。 */
public static final class Assignment {
public TextView view;
public int color;
}

/** 图标配色表的一项：把这个 ImageView 的 tint 设为
* color（调用方以 setColorFilter/PorterDuff 落色）。 */
public static final class IconAssignment {
public ImageView view;
public int color;
}

/** 一行的判定回执（v1118 数据出口）：供调用方拼中继/日志
* 对账。sampled=false 表示没采到像素、走了模式回退
* （dark = !whiteMode），此时 l25/l75 为 -1、无意义。
* kind：0 = 通知行（快照带），1 = 便签单位（自身纸面），
* 2 = 单面单位（computeUnit）。 */
public static final class RowVerdict {
public boolean dark;
public boolean sampled;
public float l25;
public float l75;
public int kind;
}

/** computeEx / computeUnit 的完整结果：配色表 + 图标配
* 色表 + 逐行判定回执（与配色表同序、按 walk 遍历顺
* 序）+ 本次采样来源（usedComposite = 用了调用方递入
* 的已合成快照；单面 OWN_BG 式恒 false，来源记 selfbg
* 由调用方按采样式拼行）。 */
public static final class Result {
public List<Assignment> assignments;
public List<IconAssignment> iconAssignments;
public List<RowVerdict> verdicts;
public boolean usedComposite;
}

// 背景快照缓存（模块内政，与 v1111 的 sBmp/sKey 同语义）。
private static Bitmap sBmp;
private static String sKey;

private FontShade() {
}

/**
* 同步判定（行走查）：算出配色表。失败或无事可做时返回 null；
* 返回空列表 = 判过了但没有需要改色的字。
* 调用方应在视图已布局后调用（与 v1111 的 post 时机等价）。
*/
public static List<Assignment> compute(Params p) {
Result r = computeEx(p);
return r == null? null: r.assignments;
}

/** 同步判定（行走查，带回执）：在 compute 之外多给出逐行判定
* （L25/L75/判暗）与本次采样来源，供调用方对账。失败
* 语义与 compute 一致（返回 null）。 */
public static Result computeEx(Params p) {
try {
if (p == null || p.panelBox == null || p.rowsRoot == null) {
return null;
}
View box = p.panelBox;
if (box.getWindowToken() == null) {
return null;
}
int w = box.getWidth();
int h = box.getHeight();
if (w <= 0 || h <= 0) {
return null;
}
Bitmap bmp = snapshot(p, w, h);
Result r = new Result();
r.usedComposite = p.bgBitmap!= null
&&!p.bgBitmap.isRecycled()
&& p.bgBitmap.getWidth() == w
&& p.bgBitmap.getHeight() == h;
r.assignments = new ArrayList<Assignment>();
r.iconAssignments = new ArrayList<IconAssignment>();
r.verdicts = new ArrayList<RowVerdict>();
walk(p.rowsRoot, box, bmp, p.whiteMode, 0,
r.assignments, r.iconAssignments, r.verdicts);
return r;
} catch (Throwable t) {
return null;
}
}

/**
* 同步判定（单面）：把一个面当一个单位判定——带 = 单位根
* 在空间里的矩形（或其自身背景，依采样式），子树内全部
* TextView 按带判定收配色（带自身背景者对自己的底判，
* 见 collect），ICON_TAG 图标按带色出图标配色。结果的
* verdicts 恒一项（kind=2）。失败返回 null（fail-open）。
*/
public static Result computeUnit(UnitParams p) {
try {
if (p == null || p.unitRoot == null || p.spaceView == null) {
return null;
}
View unit = p.unitRoot;
if (unit.getWidth() <= 0 || unit.getHeight() <= 0) {
return null;
}
Result r = new Result();
r.assignments = new ArrayList<Assignment>();
r.iconAssignments = new ArrayList<IconAssignment>();
r.verdicts = new ArrayList<RowVerdict>();
RowVerdict v = new RowVerdict();
v.kind = 2;
float[] lums = null;
if (p.sampleMode == SAMPLE_OWN_BG) {
Bitmap own = renderOwnBg(unit);
lums = ownBgLums(own, p.whiteMode);
r.usedComposite = false;
} else if (p.sampleMode == SAMPLE_OWN_OVER_SNAPSHOT) {
Bitmap comp = compositeOverSnapshot(p);
lums = ownBgLums(comp, p.whiteMode);
r.usedComposite = p.snapshot!= null
&&!p.snapshot.isRecycled();
} else {
Bitmap bmp = unitSnapshot(p);
r.usedComposite = p.snapshot!= null
&&!p.snapshot.isRecycled()
&& bmp == p.snapshot;
int[] rect = unitRectInSpace(p.spaceView, unit);
if (rect!= null) {
lums = bandLums(bmp, rect[0], rect[1], rect[2],
rect[3], p.whiteMode);
}
}
boolean dark;
if (lums == null) {
dark =!p.whiteMode;
v.sampled = false;
v.l25 = -1f;
v.l75 = -1f;
} else {
dark = (lums[0] + 0.05f) * 20.0f
<= 1.05f / (lums[1] + 0.05f);
v.sampled = true;
v.l25 = lums[0];
v.l75 = lums[1];
}
v.dark = dark;
r.verdicts.add(v);
collect(unit, dark, p.whiteMode, 0, r.assignments,
r.iconAssignments);
return r;
} catch (Throwable t) {
return null;
}
}

/**
* 只判定不收色：把一个视图自身的背景渲成位图整幅采样，
* 返回判定（kind=2）。给「构建期先定色、之后由特效逐帧
* 接管」的面用（歌词流光字：特效开启时 paint shader 压
* 过 textColor，setTextColor 无效——构建期先按皮判明
* 暗，帧循环按判定调流光的明暗侧）。视图没尺寸/无背景/
* 采样落空时返回 null。
*/
public static RowVerdict judgeOwnBackground(View v,
boolean whiteMode) {
try {
if (v == null || v.getWidth() <= 0
|| v.getHeight() <= 0) {
return null;
}
Bitmap own = renderOwnBg(v);
float[] lums = ownBgLums(own, whiteMode);
if (lums == null) {
return null;
}
RowVerdict r = new RowVerdict();
r.kind = 2;
r.sampled = true;
r.l25 = lums[0];
r.l75 = lums[1];
r.dark = (lums[0] + 0.05f) * 20.0f
<= 1.05f / (lums[1] + 0.05f);
return r;
} catch (Throwable t) {
return null;
}
}

// ---- 背景快照来源（v1117）：优先用面板侧递入的已合成
// 快照（bgBitmap，整盒绘制、行已隐藏——行背后的真实合
// 成画面）；缺失或尺寸不合才回落 capture() 的旧法（单
// 渲盒背景 Drawable）。回落路径只作 fail-open 兜底：旧
// 法看不见盒内子层与窗口合成，采样可能与眼见不符（见
// v1117 根因报告）。
private static Bitmap snapshot(Params p, int w, int h) {
Bitmap supplied = p.bgBitmap;
if (supplied!= null &&!supplied.isRecycled()
&& supplied.getWidth() == w
&& supplied.getHeight() == h) {
return supplied;
}
return capture(p, w, h);
}

// ---- 单面快照来源：递入快照尺寸与空间合用则用之，否则
// 回落单渲空间根背景（无缓存——单面判定频次低，不值当
// 再养一份缓存）。
private static Bitmap unitSnapshot(UnitParams p) {
View space = p.spaceView;
int w = space.getWidth();
int h = space.getHeight();
if (w <= 0 || h <= 0) {
return null;
}
Bitmap supplied = p.snapshot;
if (supplied!= null &&!supplied.isRecycled()
&& supplied.getWidth() == w
&& supplied.getHeight() == h) {
return supplied;
}
Drawable bg = space.getBackground();
if (bg == null) {
return null;
}
try {
Bitmap bmp = Bitmap.createBitmap(w, h,
Bitmap.Config.ARGB_8888);
Canvas canvas = new Canvas(bmp);
canvas.drawColor(p.whiteMode? 0xFFFFFFFF: 0xFF000000);
android.graphics.Rect old = bg.getBounds();
int l = old.left, t = old.top, r = old.right, b = old.bottom;
bg.setBounds(0, 0, w, h);
bg.draw(canvas);
bg.setBounds(l, t, r, b);
return bmp;
} catch (Throwable t) {
return null;
}
}

// ---- 背景快照（旧法/兜底）：把面板根视图的背景 Drawable 离屏画成面板尺寸的
// Bitmap，先以模式底色打底（白模式纯白、黑模式纯黑），与 v1111
// capture() 逐条等价；缓存键构成一字不差（宽x高|背景对象身份|
// 皮肤 id|黑白(0/1)|透明度%）。
private static Bitmap capture(Params p, int w, int h) {
Drawable bg = p.panelBox.getBackground();
if (bg == null) {
return null;
}
String key = w + "x" + h + "|"
+ System.identityHashCode(bg) + "|"
+ (p.skinId!= null? p.skinId: "-") + "|"
+ (p.whiteMode? 1: 0) + "|"
+ p.alphaPct;
Bitmap cached = sBmp;
if (cached!= null && key.equals(sKey)
&& cached.getWidth() == w && cached.getHeight() == h) {
return cached;
}
try {
Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
Canvas canvas = new Canvas(bmp);
canvas.drawColor(p.whiteMode? 0xFFFFFFFF: 0xFF000000);
android.graphics.Rect old = bg.getBounds();
int l = old.left, t = old.top, r = old.right, b = old.bottom;
bg.setBounds(0, 0, w, h);
bg.draw(canvas);
bg.setBounds(l, t, r, b);
sBmp = bmp;
sKey = key;
return bmp;
} catch (Throwable t) {
return null;
}
}

// ---- 单位根在空间里的矩形（空间像素坐标）：屏幕坐标差 ÷
// 空间缩放，与 shadeRow 同一映射。
private static int[] unitRectInSpace(View space, View unit) {
int[] sLoc = new int[2];
int[] uLoc = new int[2];
space.getLocationOnScreen(sLoc);
unit.getLocationOnScreen(uLoc);
float sx = space.getScaleX();
if (sx == 0f) {
sx = 1f;
}
float sy = space.getScaleY();
if (sy == 0f) {
sy = 1f;
}
int x0 = (int) ((uLoc[0] - sLoc[0]) / sx);
int y0 = (int) ((uLoc[1] - sLoc[1]) / sy);
return new int[]{x0, y0, x0 + unit.getWidth(),
y0 + unit.getHeight()};
}

// ---- 把一个视图的背景 Drawable 按视图尺寸渲成位图（保
// 留原 bounds、画完恢复）。无背景/零尺寸/失败返回 null。
private static Bitmap renderOwnBg(View v) {
Drawable bg = v.getBackground();
if (bg == null) {
return null;
}
int w = v.getWidth();
int h = v.getHeight();
if (w <= 0 || h <= 0) {
return null;
}
try {
Bitmap bmp = Bitmap.createBitmap(w, h,
Bitmap.Config.ARGB_8888);
Canvas canvas = new Canvas(bmp);
android.graphics.Rect old = bg.getBounds();
int l = old.left, t = old.top, r = old.right, b = old.bottom;
bg.setBounds(0, 0, w, h);
bg.draw(canvas);
bg.setBounds(l, t, r, b);
return bmp;
} catch (Throwable t) {
return null;
}
}

// ---- 自身背景压快照带合成（半透底的面）：先把快照里单
// 位所在带画进单位尺寸的位图，再把单位自身背景叠画在
// 上面——合成结果就是眼睛看到的面底。任一腿落空返回
// 另一腿（都落空返回 null）。
private static Bitmap compositeOverSnapshot(UnitParams p) {
View unit = p.unitRoot;
int w = unit.getWidth();
int h = unit.getHeight();
if (w <= 0 || h <= 0) {
return null;
}
Bitmap out = null;
try {
out = Bitmap.createBitmap(w, h,
Bitmap.Config.ARGB_8888);
Canvas canvas = new Canvas(out);
Bitmap snap = unitSnapshot(p);
if (snap!= null) {
int[] rect = unitRectInSpace(p.spaceView, unit);
if (rect!= null) {
canvas.save();
canvas.translate(-rect[0], -rect[1]);
canvas.drawBitmap(snap, 0, 0, null);
canvas.restore();
}
}
Drawable bg = unit.getBackground();
if (bg!= null) {
android.graphics.Rect old = bg.getBounds();
int l = old.left, t = old.top, r = old.right,
b = old.bottom;
bg.setBounds(0, 0, w, h);
bg.draw(canvas);
bg.setBounds(l, t, r, b);
}
return out;
} catch (Throwable t) {
return out;
}
}

// ---- 遍历行容器子树（深度上限 10，与 v1111 walk() 等价）：命中
// ROW_TAG 的子视图按行处理，命中 NOTE_TAG 的按便签单位
// 处理，其余继续下钻。
private static void walk(View node, View box, Bitmap bmp,
boolean whiteMode, int depth,
List<Assignment> out,
List<IconAssignment> icons,
List<RowVerdict> verdicts) {
if (depth > 10) {
return;
}
if (!(node instanceof ViewGroup)) {
return;
}
ViewGroup vg = (ViewGroup) node;
int n = vg.getChildCount();
for (int i = 0; i < n; i++) {
View child = vg.getChildAt(i);
if (isRow(child)) {
shadeRow(child, box, bmp, whiteMode, out, icons,
verdicts);
} else if (isNote(child)) {
shadeNoteUnit(child, whiteMode, out, icons,
verdicts);
} else {
walk(child, box, bmp, whiteMode, depth + 1, out,
icons, verdicts);
}
}
}

private static boolean isRow(View v) {
Object tag = v.getTag();
return tag instanceof String && ROW_TAG.equals(tag);
}

private static boolean isNote(View v) {
Object tag = v.getTag();
return tag instanceof String && NOTE_TAG.equals(tag);
}

// ---- 便签单位：对便签列自身的纸面背景整幅采样判定，
// 再收列内全部文字（带自身背景的字仍走 collect 的自底
// 判定，如便签 chip）。纸面采不到（无背景/全透）时回
// 退模式判定。回执 kind=1。
private static void shadeNoteUnit(View note, boolean whiteMode,
List<Assignment> out,
List<IconAssignment> icons,
List<RowVerdict> verdicts) {
Bitmap own = renderOwnBg(note);
float[] lums = ownBgLums(own, whiteMode);
boolean dark;
RowVerdict v = new RowVerdict();
v.kind = 1;
if (lums == null) {
dark =!whiteMode;
v.sampled = false;
v.l25 = -1f;
v.l75 = -1f;
} else {
dark = (lums[0] + 0.05f) * 20.0f
<= 1.05f / (lums[1] + 0.05f);
v.sampled = true;
v.l25 = lums[0];
v.l75 = lums[1];
}
v.dark = dark;
if (verdicts!= null) {
verdicts.add(v);
}
collect(note, dark, whiteMode, 0, out, icons);
}

// ---- 单行：把行在面板内的矩形（屏幕坐标差 ÷ 面板缩放）映射到
// 快照位图上，判带明暗，再收集行内全部 TextView 的目标色
// （收集深度上限 12，与 v1111 recolor() 等价；只收与现色不同的）。
private static void shadeRow(View row, View box, Bitmap bmp,
boolean whiteMode,
List<Assignment> out,
List<IconAssignment> icons,
List<RowVerdict> verdicts) {
int[] boxLoc = new int[2];
int[] rowLoc = new int[2];
box.getLocationOnScreen(boxLoc);
row.getLocationOnScreen(rowLoc);
float sx = box.getScaleX();
if (sx == 0f) {
sx = 1f;
}
float sy = box.getScaleY();
if (sy == 0f) {
sy = 1f;
}
int x0 = (int) ((rowLoc[0] - boxLoc[0]) / sx);
int y0 = (int) ((rowLoc[1] - boxLoc[1]) / sy);
int x1 = x0 + row.getWidth();
int y1 = y0 + row.getHeight();
float[] lums = bandLums(bmp, x0, y0, x1, y1, whiteMode);
boolean dark;
RowVerdict v = new RowVerdict();
v.kind = 0;
if (lums == null) {
dark =!whiteMode;
v.sampled = false;
v.l25 = -1f;
v.l75 = -1f;
} else {
dark = (lums[0] + 0.05f) * 20.0f
<= 1.05f / (lums[1] + 0.05f);
v.sampled = true;
v.l25 = lums[0];
v.l75 = lums[1];
}
v.dark = dark;
if (verdicts!= null) {
verdicts.add(v);
}
collect(row, dark, whiteMode, 0, out, icons);
}

// ---- 收集配色（深度上限 12，与 v1111 recolor() 等价）：
// · 普通 TextView：目标色 = 带判定色（mapColor），只收
// 与现色不同的（与 v1111 同口径，落色幂等）。
// · 带背景的 TextView（v1120）：先对自己的底判定——把
// 背景按自身尺寸渲成位图整幅采样；底近不透明（平均
// alpha ≥ 200）且采到样本时用自底判定，否则回落带判
// 定（半透 chip 的底透着下层，单渲底会失真）。标签
// chip、便签 chip、带底徽章、按钮字全走这一路。
// · ICON_TAG 的 ImageView：出图标配色（带判定色），
// 由调用方 tint 落色；其余 ImageView（位图）永不碰。
private static void collect(View v, boolean dark,
boolean whiteMode, int depth,
List<Assignment> out,
List<IconAssignment> icons) {
if (depth > 12) {
return;
}
if (v instanceof TextView) {
TextView tv = (TextView) v;
boolean useDark = dark;
if (tv.getBackground()!= null) {
Boolean self = selfJudge(tv, whiteMode);
if (self!= null) {
useDark = self.booleanValue();
}
}
int cur = tv.getCurrentTextColor();
int mapped = mapColor(cur, useDark);
if (mapped!= cur) {
Assignment a = new Assignment();
a.view = tv;
a.color = mapped;
out.add(a);
}
} else if (v instanceof ImageView
&& icons!= null && isIcon(v)) {
ImageView iv = (ImageView) v;
IconAssignment ia = new IconAssignment();
ia.view = iv;
ia.color = mapColor(0, dark);
icons.add(ia);
}
if (v instanceof ViewGroup) {
ViewGroup vg = (ViewGroup) v;
int n = vg.getChildCount();
for (int i = 0; i < n; i++) {
collect(vg.getChildAt(i), dark, whiteMode,
depth + 1, out, icons);
}
}
}

private static boolean isIcon(View v) {
Object tag = v.getTag();
return tag instanceof String && ICON_TAG.equals(tag);
}

// ---- 自底判定：把 TextView 的背景渲成位图、整幅采样，
// 返回 TRUE=底判暗（字给白）/ FALSE=底判亮（字给黑）/
// null=不适用（无背景、采不到、底太透——回落带判定）。
// 「底太透」的门：采样点平均 alpha < 200 视为半透底
// （便签 chip 那种 alpha 30–90 的 tint 底，眼睛看到的
// 是它压着的纸面，不是它自己）。
private static Boolean selfJudge(TextView tv,
boolean whiteMode) {
try {
if (tv.getWidth() <= 0 || tv.getHeight() <= 0) {
return null;
}
Bitmap own = renderOwnBg(tv);
if (own == null) {
return null;
}
float[] lums = ownBgLums(own, whiteMode);
if (lums == null) {
return null;
}
if (lums.length > 2 && lums[2] < 200f) {
return null;
}
boolean dark = (lums[0] + 0.05f) * 20.0f
<= 1.05f / (lums[1] + 0.05f);
return Boolean.valueOf(dark);
} catch (Throwable t) {
return null;
}
}

// ---- 带明暗判定（与 v1111 bandDark() 逐条等价）：
// 步进采样（横向约 48 点、纵向约 24 点），像素先按自身
// alpha 与模式底色合成，再算相对亮度，排序后取 P25/P75 不利
// 分位：dark ⟺ (L25+0.05)*20 <= 1.05/(L75+0.05)（交叉点 L*≈0.179）。
// 快照缺失或带退化时回退模式判定：dark =!whiteMode。
//
// 采样带 = 行自身矩形与快照的交（v1117 采样几何修正）：
// v1111 smali 的左/上钳位极性是反的（x0>0 反而钳到
// 0、y0>0 反而钳到 0），效果是每行的带恒从面板左上
// 角起算——面板上半有浅色区时，浅色像素灌进每一行
// 的带里，下方暗带上的行被误判成亮带（v1116 真机：
// 深红景上行字全黑）。与 mapColor 的极性反转同种。
// v1117 改回正常钳位（负值钳 0、右/下 min 钳位原样）；
// 判定公式、阈值、步进、alpha 合成口径与回退语义一字
// 未动——均匀背景下两种带法等价，历史已验场景（黑/白
// 模式、大雪均匀景）判定不变。
//
// v1118 数组修复：样本数组原为定长 1240，但步进是整
// 除截断（stepX=w/48 向下取整），实际点数 = ceil(w/
// stepX) × ceil(h/stepY)，系统性大于 48×24=1152：真
// 机行带（宽 ~500–700、高 ~80–150）实测 1250–1450
// 点，恒越界抛 ArrayIndexOutOfBoundsException，又被
// compute 的 Throwable 兜底静默吞掉——模块在真机上
// 从未成功落过色（v1116/v1117 真机行字一直是 builder
// 的 lp 原色，即 wei 截图的「标题黑、正文灰、时间浅」
// 三色 lp 白模式调色板）。v1118 改按网格实算点数开
// 数组，采样点与分位口径一字不变，只去掉越界。
private static boolean bandDark(Bitmap bmp, int x0, int y0,
int x1, int y1, boolean whiteMode) {
float[] lums = bandLums(bmp, x0, y0, x1, y1, whiteMode);
if (lums == null) {
return!whiteMode;
}
return (lums[0] + 0.05f) * 20.0f <= 1.05f / (lums[1] + 0.05f);
}

// 带的 P25/P75 相对亮度；快照缺失、带退化或零样本时
// 返回 null（调用方走模式回退）。采样与合成口径同
// bandDark 历史实现，唯一差别是数组按实算点数开。
private static float[] bandLums(Bitmap bmp, int x0, int y0,
int x1, int y1, boolean whiteMode) {
if (bmp == null) {
return null;
}
int bw = bmp.getWidth();
int bh = bmp.getHeight();
if (x0 < 0) {
x0 = 0;
}
if (y0 < 0) {
y0 = 0;
}
if (x1 - bw >= 0) {
x1 = bw;
}
if (y1 - bh >= 0) {
y1 = bh;
}
int w = x1 - x0;
int h = y1 - y0;
if (w <= 0 || h <= 0) {
return null;
}
int stepX = w / 48;
if (stepX <= 0) {
stepX = 1;
}
int stepY = h / 24;
if (stepY <= 0) {
stepY = 1;
}
int nx = (w + stepX - 1) / stepX;
int ny = (h + stepY - 1) / stepY;
float[] samples = new float[nx * ny];
int n = 0;
int base = whiteMode? 0xff: 0;
for (int y = y0; y - y1 < 0; y += stepY) {
for (int x = x0; x - x1 < 0; x += stepX) {
int px = bmp.getPixel(x, y);
int a = px >>> 24;
int inv = 255 - a;
float r = (((px >> 16) & 0xff) * a + base * inv) / 255.0f;
float g = (((px >> 8) & 0xff) * a + base * inv) / 255.0f;
float b = ((px & 0xff) * a + base * inv) / 255.0f;
samples[n++] = lum(r, g, b);
}
}
if (n <= 0) {
return null;
}
Arrays.sort(samples, 0, n);
return new float[]{samples[n / 4], samples[(3 * n) / 4]};
}

// ---- 自身背景整幅采样：与 bandLums 同一步进口径（约
// 48×24 网格、alpha 按模式底色合成、P25/P75），多带
// 一项平均 alpha（下标 2）供自底判定的「近不透明」门
// 用。位图为 null 或零样本返回 null；全透位图照样给
// 值（合成后 = 模式底色），由调用方的 alpha 门决定是
// 否采用。
private static float[] ownBgLums(Bitmap bmp,
boolean whiteMode) {
if (bmp == null) {
return null;
}
int w = bmp.getWidth();
int h = bmp.getHeight();
if (w <= 0 || h <= 0) {
return null;
}
int stepX = w / 48;
if (stepX <= 0) {
stepX = 1;
}
int stepY = h / 24;
if (stepY <= 0) {
stepY = 1;
}
int nx = (w + stepX - 1) / stepX;
int ny = (h + stepY - 1) / stepY;
float[] samples = new float[nx * ny];
int n = 0;
long alphaSum = 0;
int base = whiteMode? 0xff: 0;
for (int y = 0; y - h < 0; y += stepY) {
for (int x = 0; x - w < 0; x += stepX) {
int px = bmp.getPixel(x, y);
int a = px >>> 24;
alphaSum += a;
int inv = 255 - a;
float r = (((px >> 16) & 0xff) * a + base * inv) / 255.0f;
float g = (((px >> 8) & 0xff) * a + base * inv) / 255.0f;
float b = ((px & 0xff) * a + base * inv) / 255.0f;
samples[n++] = lum(r, g, b);
}
}
if (n <= 0) {
return null;
}
Arrays.sort(samples, 0, n);
return new float[]{samples[n / 4], samples[(3 * n) / 4],
(float) alphaSum / (float) n};
}

// sRGB 相对亮度（与 v1111 lum()/lin() 逐条等价；线性化阈值取
// smali 原常量的位模式 0x3d20e411 ≈ 0.03928，不是常见的 0.04045）。
private static float lum(float r, float g, float b) {
return lin(r) * 0.2126f + lin(g) * 0.7152f + lin(b) * 0.0722f;
}

private static float lin(float c) {
c = c / 255.0f;
if (c <= Float.intBitsToFloat(0x3d20e411)) {
return c / 12.92f;
}
return (float) Math.pow((c + 0.055f) / 1.055f, 2.4);
}

// ---- 配色口径（wei 2026-12-07 定版总规则，v1120 落
// 地）：字体只有两种颜色——暗带纯白 0xFFFFFFFF、亮带
// 纯黑 0xFF000000，层级只靠字号/粗细，不再有分层灰/
// 蓝链/红色强调字。取代 v1111 实测语义（整行统一标题
// 色：暗带 0xFFFFFFFF / 亮带藏青 0xFF0F172A）——那套
// 语义是 v1111 smali 里 mapColor 角色表极性反转后的实
// 测行为（五组色表分支全是死代码），v1116–v1119 按实
// 测 1:1 保留；本版经 wei 点单改定纯黑白，改点只在本
// 函数一处，全模块（行/单位/chip 自底/图标）共用。
private static int mapColor(int cur, boolean dark) {
return dark? 0xFFFFFFFF: 0xFF000000;
}
}
