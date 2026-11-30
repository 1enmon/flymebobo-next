#!/bin/bash
# v770: 给「今日一句」加自定义刷新时间（wei
# 02:54 定：在他的开关下面加上自定义刷新时
# 间）。AI 卡里今日一句开关（aiTodayLine）正下
# 方加一行「自动刷新间隔」四档 chips——随机
# （25–100 分钟，v735 原行为、默认）/ 30 分
# 钟 / 60 分钟 / 100 分钟。新键 aiTodayLineRefresh
# 存 flymebobo_features 字符串 prefs，走既有设
# 置存储通道：SettingsStore.saveAll 镜像文件
# （f.aiTodayLineRefresh）+ restoreToPrefs 字
# 符串白名单 + FeatureFlags.fileOrPrefsString
# 载入 + FEATURE_TOGGLE 的 refresh extra 即时
# 换档（全套同 aiSummaryShow 口径）。
# MorningReceiver.scheduleTodayLine（闹钟
# 7719）排下一次时读设置：固定档按固定分钟数
# 排、不再掷随机数，并打日志 "TodayLine next
# in N min mode=…"；设置页点档当场重排闹钟。
# 不变的规矩：深夜 0–6 点顺延到 6 点后、新摘
# 要生成立即跟刷（handleTodayLinePrep 同链）
# 不受间隔设置影响。整盒挂 lightAiSubViews，
# 随 AI 总开关置灰。累积 v564-v769。
# 未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v770-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb770-classes /tmp/bb770-dex && mkdir -p /tmp/bb770-classes /tmp/bb770-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb770-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb770-classes && $JDK/bin/jar --create --file /tmp/bb770-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb770-dex /tmp/bb770-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb770-apktool && cp -r $APKTOOL_DIR /tmp/bb770-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 770/' /tmp/bb770-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb770-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb770-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb770-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb770-base.apk")
zo = zipfile.ZipFile("/tmp/bb770-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb770-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb770-unsigned.apk /tmp/bb770-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb770-signed.apk /tmp/bb770-aligned.apk
$BT/apksigner verify --verbose /tmp/bb770-signed.apk
cp /tmp/bb770-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"

