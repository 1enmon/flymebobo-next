#!/bin/bash
# v716: 昨日回顾读流水改稳健读法（用户 2026-11-29 “昨日回顾没出来”）。
# 根因：流水 journal-*.txt 由 SystemUI 写在 /sdcard/flymebobo（文件
# 在、284 行完好），但 MorningReceiver.buildDigest 在 App 进程用裸
# FileInputStream 读同一路径，被分区存储拦截、异常被 catch 吞掉，
# 回顾静默消失且日志无痕。修法：① SettingsStore 新增
# readTextRobust（普通读失败自动落 su -c cat，10 秒超时，带
# OK/MISSING/FAIL 分类）；② buildDigest 改走它，三种结果都打
# FileLog（Morning digest ok n= / skip: journal missing /
# skip: read fail）；③ NotificationService 傍晚巡检读当天流水
# 同步改走稳健读；④ BubbleWindow 流水写失败一天打一行
# Journal write fail（保险）。审计追加同类点：⑤ buildWeekly 读
# 过去 7 天流水同坑，改走稳健读并打 Morning weekly ok days=/skip
# 日志（2026-11-30 周一是 2.5.1 后第一次真周回顾，不修必挂）；
# ⑥ 傍晚巡检 butlerCheck 无待办时补一行 Butler check: nothing
# pending（触发已有 prep sent 行）。待办提取的 blob 源头就是
# buildDigest 的 aiBlob，本版已覆盖。累积 v564-v715 全部内容。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.0-v716-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb716-classes /tmp/bb716-dex && mkdir -p /tmp/bb716-classes /tmp/bb716-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb716-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb716-classes && $JDK/bin/jar --create --file /tmp/bb716-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb716-dex /tmp/bb716-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb716-apktool && cp -r $APKTOOL_DIR /tmp/bb716-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.0/' -e 's/versionCode: 538/versionCode: 716/' /tmp/bb716-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb716-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb716-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb716-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb716-base.apk")
zo = zipfile.ZipFile("/tmp/bb716-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb716-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb716-unsigned.apk /tmp/bb716-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb716-signed.apk /tmp/bb716-aligned.apk
$BT/apksigner verify --verbose /tmp/bb716-signed.apk
cp /tmp/bb716-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
