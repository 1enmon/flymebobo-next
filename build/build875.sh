#!/bin/bash
# v875: 一件事——面板底部固定件被通知列表遮挡的
# 修复（wei 截图：「时光机和收纳被遮挡了」）。根
# 因两条叠加：① v860 为便签出边放开的列表 clip
# （rows/ScrollView 的 clipChildren/clipToPadding
# =false）在 v862 便签搬出列表后成遗留——滚动层
# 不裁剪，视口外的第 4 行直接画出边界、盖住底部
# 计数行（今日已处理/时光机）。② capLightScroll-
# Height 只按 v868 行数预算给视口高，完全不给面
# 板固定件（今日卡/音乐卡/便签区/全部清除行/计
# 数行）和屏幕剩余空间留账，面板总高溢出屏幕、
# 计数行被挤到屏边。修：① 普通列表的 rows 与
# ScrollView clip 恢复 true（便签在盒层独立成
# 卡、出边靠盒层放行，不受影响；时光机列表未
# 动）。② 新增 lightPanelScrollAvail：屏高 − 面
# 板顶锚 − 底部安全边 − 盒 padding − 盒内除滚动
# 层外全部固定件实测高 = 列表可用高；
# capLightScrollHeight 与 applyLightScrollCap
# （菜单撑高路）在行数预算之外再按可用高钳一
# 刀，钳时打账「Light panel fit clamp」。v868
# 预算口径（设定行数 − 每卡 2 行）不变。只动
# BubbleWindow。未 commit/push（wei 先测）。
# versionCode 875。
# （以下为 v874 头注，存档）
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v875-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb875-classes /tmp/bb875-dex /tmp/bb875-stubs && mkdir -p /tmp/bb875-classes /tmp/bb875-dex /tmp/bb875-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb875-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb875-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb875-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb875-classes && $JDK/bin/jar --create --file /tmp/bb875-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb875-dex /tmp/bb875-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb875-apktool && cp -r $APKTOOL_DIR /tmp/bb875-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 875/' /tmp/bb875-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb875-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb875-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb875-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb875-base.apk")
zo = zipfile.ZipFile("/tmp/bb875-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb875-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb875-unsigned.apk /tmp/bb875-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb875-signed.apk /tmp/bb875-aligned.apk
$BT/apksigner verify --verbose /tmp/bb875-signed.apk
cp /tmp/bb875-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


