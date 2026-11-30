#!/bin/bash
# v746: 修面板异常拉长（wei 23:02 截图：栈里有条
# 目时今日卡下面拖出大片空白、计数行掉到屏底）。
# 列表可视高改口径：前 min(cap, 实际条数) 行的显
# 式 measure 实测高之和（lightRowsVisibleHeight，
# capLightScrollHeight 与 applyLightScrollCap 共
# 用），1 条就 1 行高、不留空；不再读布局后的
# getHeight()（开面板后打标/今日一句连发重建时读
# 数不可靠）。计数行沉底实现不动。另带一行临时诊
# 断日志（Light panel kids：盒内各子 View 高度），
# 根因确认后删。累积 v564-v746。
# 未 commit/push。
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
OUT=$HOME/workspace/flymebobo-2.5.2-v746-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb746-classes /tmp/bb746-dex && mkdir -p /tmp/bb746-classes /tmp/bb746-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb746-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb746-classes && $JDK/bin/jar --create --file /tmp/bb746-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb746-dex /tmp/bb746-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb746-apktool && cp -r $APKTOOL_DIR /tmp/bb746-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 746/' /tmp/bb746-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb746-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb746-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb746-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb746-base.apk")
zo = zipfile.ZipFile("/tmp/bb746-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb746-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb746-unsigned.apk /tmp/bb746-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb746-signed.apk /tmp/bb746-aligned.apk
$BT/apksigner verify --verbose /tmp/bb746-signed.apk
cp /tmp/bb746-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
