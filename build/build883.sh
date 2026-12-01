#!/bin/bash
# v883: 两件事（wei 验 v878/v876 后的追加）：
#  1) 隐藏通知栏音乐卡的留白回收（ShadeMediaHook）：
#     v878 藏卡只置卡 GONE，宿主仍占卡高、控制中心
#     留大片空白。applyTo 藏卡时沿祖先链把「只装着
#     这张卡」的专属容器一并 GONE 并存档（逐个打
#     ShadeMedia collapse host 日志），行层另把行
#     高压到 0；关开关/行换绑时原样恢复。
#  2) 呼吸灯光效开关（FeatureFlags/BubbleWindow/
#     XposedEntry/MainActivity）：新布尔键
#     lightTabGlow（默认开）只管小签形态的径向光
#     晕——syncLightGlow 非细边分支加总闸，关了签
#     只剩本体；细边恒无光晕（v828 不变）。设置行
#     在呼吸灯与面板卡形态 chips 下方，仅小签形态
#     整行出现、细边时 GONE 不占位；落盘/镜像/广播
#     走通用开关通道，FEATURE_TOGGLE 当场重判。
# 未 commit/push（wei 先测）。
# versionCode 883。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v883-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb883-classes /tmp/bb883-dex /tmp/bb883-stubs && mkdir -p /tmp/bb883-classes /tmp/bb883-dex /tmp/bb883-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb883-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb883-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb883-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb883-classes && $JDK/bin/jar --create --file /tmp/bb883-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb883-dex /tmp/bb883-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb883-apktool && cp -r $APKTOOL_DIR /tmp/bb883-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 883/' /tmp/bb883-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb883-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb883-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb883-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb883-base.apk")
zo = zipfile.ZipFile("/tmp/bb883-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb883-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb883-unsigned.apk /tmp/bb883-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb883-signed.apk /tmp/bb883-aligned.apk
$BT/apksigner verify --verbose /tmp/bb883-signed.apk
cp /tmp/bb883-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


