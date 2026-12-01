#!/bin/bash
# v905: 三件一起（wei 2026-12-01 深夜连报）：
# ① 摘要刷新时下方普通卡连弹几下——根因（日志
# BubbleNotify_81/82 对账）：(a) 一份 AI 结果分
# tags/summary 两份回递，putSummaryIntoTodayLine
# 绕过 v798 防抖同步直调全量重建，加上两份各自的
# 防抖，一次刷新连发三轮重建（23:24:53.955 /
# 54.330 / 54.599 三次 geom open）；(b) 每轮重建的
# 新 ScrollView 以 WRAP_CONTENT 先过一帧过渡高
# （geom open 恒 lpH=-2、SCROLL=758），cap 的
# post 落终值 995 才定型，下方整片每轮被推下又
# 弹回。修：putSummary 改走同一条防抖通道（三轮
# 合一）；拆表前记旧滚动层落定高、新层建层先按
# 它占位（seedLightScrollLpH），终值仍只有 cap
# 的 post 一个写手（v894 纪律不变）。
# ② 「通知卡透明度」滑杆没效果——传播链全通（日
# 志 82：[8]=0/32/0 都到了 SystemUI），断点在视
# 觉端：大卡模式开着时 [8] 两端（0 与 100）按
# v900 规矩都是满面、唯一中间值 32 在面板关着的
# 0.9 秒里被覆盖、从未上屏；普通行卡面色与面板
# 底同色系、中间值辨识度低。本版不改 wei 的规
# 矩，只给 buildLightRow 加探针日志（Light row
# alpha raw/eff/big，变化才打）供下次对账。
# ③ 光幕豁免「音乐卡透明度」（wei 改口径，取代
# v896 的光幕整卡 alpha）：摘 BubbleWindow 光幕
# 卡的 setAlpha 联动、光幕恒满 alpha；经典音乐
# 卡卡面照旧跟滑杆。设置页置灰收正为明确联动
# refreshMusicAlphaLinkage（此前无任何联动碰这
# 根滑杆）：光幕开→只灰这一根，关→恢复可调。
# versionCode 905。

set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v905-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb905-classes /tmp/bb905-dex /tmp/bb905-stubs && mkdir -p /tmp/bb905-classes /tmp/bb905-dex /tmp/bb905-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb905-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb905-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb905-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb905-classes && $JDK/bin/jar --create --file /tmp/bb905-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb905-dex /tmp/bb905-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb905-apktool && cp -r $APKTOOL_DIR /tmp/bb905-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 905/' /tmp/bb905-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb905-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb905-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb905-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb905-base.apk")
zo = zipfile.ZipFile("/tmp/bb905-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb905-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb905-unsigned.apk /tmp/bb905-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb905-signed.apk /tmp/bb905-aligned.apk
$BT/apksigner verify --verbose /tmp/bb905-signed.apk
cp /tmp/bb905-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


