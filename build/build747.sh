#!/bin/bash
# v747: 定点修「全部清除」独立行吸高（BubbleNotify
# _62 日志 Light panel kids 坐实：栈非空开面板时
# 盒子被顶到 2686px，其中 1 号子 View——v744 的
# buildLightClearAllRow——实测 1563–1654px，把
# 列表 ScrollView 与沉底计数行都压成 0 高，wei
# 截图里卡下大片空白即此）。根因：该行横向
# spacer 是裸 View 且高度写 WRAP_CONTENT，裸
# View 的 onMeasure 走 View.getDefaultSize，
# AT_MOST 下直接回 spec 全长；盒子按剩余可用高
# AT_MOST 逐个量子 View，spacer 把剩余高全吞，
# 横向行高随之爆掉。改法：spacer 高度给死值
# 1px（同 lightCtrlSpacer 既有写法），行高只由
# 红字 TextView + 内边距决定（~100px 量级），靠
# 右排版与点击行为不变。同类隐患自查：盒内其余
# 裸 View（分隔线/间隙）高度全是 dp 死值、音乐
# 卡 lightCtrlSpacer 本就是 1px、其余权重子
# View 皆 TextView/LinearLayout 按内容测高——
# 本行是唯一一处，未再动其他。v746 的临时诊断
# 日志 Light panel kids 本版保留（wei 验完下版
# 再删）。累积 v564-v747。
# 未 commit/push。
# ---- 以下为 v746 头注（存档）----
# ---- 以下为 v745 头注（存档）----
# v745: 今日卡内部版式三调整 + 音乐卡单独（wei
# 碎片定版）：① 摘要与行程换位——今日卡内今日一
# 句（摘要框）移到分页区之上（头部→今日一句→分
# 页区）。② 分页区不钉死高度——取消 v742 的
# 114dp 固定高，LightPagerView 按当前页实际条数
# 自适应：可视高 = min(条数, 2) 行（列表页累前两
# 条行高，长文页标题+正文前两行），不够两条就一
# 条高、不留白，多的页内纵向滚；0 条不建页（原
# 口径）。③ 音乐退出分页区恢复独立卡——collect
# PagerPages 不再建音乐页，rebuildLightPanelRows
# 两种摆法都在今日卡正下方挂 buildLightMusic
# Card（普通通知列表之上），内容行为沿用、不受
# 「最多两条」影响；分页区只剩行程/下载/早报/昨
# 日回顾/周总结五类页。其余（最新页排序、计数沉
# 底、全部清除贴卡下、常驻完整形态、总开关）全
# 部不动。累积 v564-v745。
# 未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v747-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb747-classes /tmp/bb747-dex && mkdir -p /tmp/bb747-classes /tmp/bb747-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb747-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb747-classes && $JDK/bin/jar --create --file /tmp/bb747-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb747-dex /tmp/bb747-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb747-apktool && cp -r $APKTOOL_DIR /tmp/bb747-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 747/' /tmp/bb747-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb747-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb747-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb747-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb747-base.apk")
zo = zipfile.ZipFile("/tmp/bb747-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb747-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb747-unsigned.apk /tmp/bb747-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb747-signed.apk /tmp/bb747-aligned.apk
$BT/apksigner verify --verbose /tmp/bb747-signed.apk
cp /tmp/bb747-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
