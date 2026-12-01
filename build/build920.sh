#!/bin/bash
# v920（wei 2026-12-02 定）：修打开 App 必闪退——真机堆栈
# 实锤 MainActivity.refreshBadgeStyleChips 里
# prefs.getString("badgeStyle") 抛 ClassCastException
# （Boolean cannot be cast to String）。根因：v911 新增的
# 字符串键 badgeStyle 漏进 SettingsStore.restoreToPrefs 的
# 字符串白名单，恢复时 f.badgeStyle=num 被 putBoolean 写成
# 布尔毒值（v482/v543 同款坑）。修三处：① restoreToPrefs
# 白名单补 badgeStyle 走 putString；② MainActivity 读
# badgeStyle 改类型安全读（badgeStylePref：getAll 看类型，
# String 才用、异类 remove 按默认 num 走），存量毒值自愈；
# ③ FeatureFlags 侧经核查走 stringPref 已有兜底不抛、无需
# 改。v919 的 AppCrashGuard 哨兵保留不动。其余沿用 v919
# （咖啡二维码图修复/许可声明/角标 11dp/标题行双丸/入场动
# 画/冷启动链/风险整页/启动动画 A 等），无任何其他改动。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v920-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb920-classes /tmp/bb920-dex /tmp/bb920-stubs && mkdir -p /tmp/bb920-classes /tmp/bb920-dex /tmp/bb920-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb920-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb920-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb920-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb920-classes && $JDK/bin/jar --create --file /tmp/bb920-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb920-dex /tmp/bb920-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb920-apktool && cp -r $APKTOOL_DIR /tmp/bb920-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 920/' /tmp/bb920-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb920-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb920-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb920-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb920-base.apk")
zo = zipfile.ZipFile("/tmp/bb920-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb920-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb920-unsigned.apk /tmp/bb920-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb920-signed.apk /tmp/bb920-aligned.apk
$BT/apksigner verify --verbose /tmp/bb920-signed.apk
cp /tmp/bb920-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
