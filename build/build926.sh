#!/bin/bash
# v926 / 2.5.6（wei 2026-12-02 定，先不上线、只出测
# 试包）：叠在 v925 之上，按预览 ji-yi-ben-ke-shi-
# hua-yu-lan 实现「记忆本可视化」——MemoryActivity
# 页头下加总览卡「它眼里的你」：五组分布横条（读
# ai_memory.json 真条数）、作息时间带（usage_facts
# 昨日 span/night，推不出整段隐藏）、常去地点 chips
# （places 组）、记住的人物（people 组，首字圆圈头
# 像）。「新学」口径：本地基线快照（flymebobo_
# memview/baseline_v1 = 上次打开时的条目集合），首
# 次只建基线徽标显「共 N 条」，之后与基线比对出的
# 新增计「新学 N 条」且条目行带「新」小标。现有页
# 面结构与行为一字不动。不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v926-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb926-classes /tmp/bb926-dex /tmp/bb926-stubs && mkdir -p /tmp/bb926-classes /tmp/bb926-dex /tmp/bb926-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb926-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb926-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb926-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb926-classes && $JDK/bin/jar --create --file /tmp/bb926-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb926-dex /tmp/bb926-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb926-apktool && cp -r $APKTOOL_DIR /tmp/bb926-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 926/' /tmp/bb926-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb926-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb926-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb926-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb926-base.apk")
zo = zipfile.ZipFile("/tmp/bb926-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb926-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb926-unsigned.apk /tmp/bb926-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb926-signed.apk /tmp/bb926-aligned.apk
$BT/apksigner verify --verbose /tmp/bb926-signed.apk
cp /tmp/bb926-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
