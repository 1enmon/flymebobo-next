#!/bin/bash
# v914: 2.5.5 正式版收尾包（wei 2026-12-02 定）。
# 1) 来源标签（预览 zhai-yao-lai-yuan-biao-qian-
#    yu-lan 已点准）：开关「来源标签」入 Ai 卡 ›
#    AI 通道组（键 aiSrcTag、默认开）。面板信息卡
#    共享槽右上角按本句实际生成通道挂标（借道=
#    免费 / 自带 Key=付费，provenance 由 NS 在
#    aiChatOnce 出口落账、随 ACTION_AI_RESULT /
#    ACTION_TODAY_LINE 回程带到 SystemUI，随句落
#    盘 today_line.txt 第 4 段）；识别忙碌药丸在
#    「正在识别」后跟同款标，NS 每条腿开跑前广播
#    MANUAL_LEG（借道=free / 付费腿=paid），转腿
#    即时换标。通知/早报分页/识别结果便签不打标。
# 2) 剥 v863 自用种子：删 seedKaiPersona847 方
#    法与调用点、删 assets/kai_persona.png；用户
#    自设形象机制（v628）与已落盘的形象文件不动。
# 3) 「飘音符 · 全卡」（musicFloatAll）出厂默认
#    改开（Feature def / FeatureFlags 初值与 load
#    默认三处，已存值不覆盖）；另两颗飘类不变。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v914-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb914-classes /tmp/bb914-dex /tmp/bb914-stubs && mkdir -p /tmp/bb914-classes /tmp/bb914-dex /tmp/bb914-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb914-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb914-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb914-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb914-classes && $JDK/bin/jar --create --file /tmp/bb914-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb914-dex /tmp/bb914-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb914-apktool && cp -r $APKTOOL_DIR /tmp/bb914-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 914/' /tmp/bb914-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb914-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb914-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb914-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb914-base.apk")
zo = zipfile.ZipFile("/tmp/bb914-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb914-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb914-unsigned.apk /tmp/bb914-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb914-signed.apk /tmp/bb914-aligned.apk
$BT/apksigner verify --verbose /tmp/bb914-signed.apk
cp /tmp/bb914-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
