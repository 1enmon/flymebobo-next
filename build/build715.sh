#!/bin/bash
# v715: 设置镜像持久化加固（用户反馈“重启手机后轻气泡会变成经典模式，
# 但 App 里开关还显示轻气泡开”）。审计结论：readAll 的候选位置已覆盖
# saveAll 全部写出位置（主 /sdcard/flymebobo + ALT 别名、App 专属外部
# 目录 + ALT 别名、/data/local/tmp），读侧不用改。这版加的是可诊断性
# 与开机收敛：① saveAll 逐位置记成败并打一行 FileLog（writeFileViaSu
# 改回 boolean 按退出码判成败）；② FeatureFlags.load 在 Light load 后
# 多打一行 SettingsStore read src=<实际读到的路径|none>；③ 开机自愈
# SettingsStore.bootHeal：用当前 prefs 真值重写镜像 + 按 FEATURE_TOGGLE
# 通道重广播 lightMode，MainActivity.onCreate（每进程一次）与
# MorningReceiver 的 BOOT_COMPLETED（后台线程）各调一处。
# 累积 v564-v714 全部内容。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.0-v715-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb715-classes /tmp/bb715-dex && mkdir -p /tmp/bb715-classes /tmp/bb715-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb715-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb715-classes && $JDK/bin/jar --create --file /tmp/bb715-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb715-dex /tmp/bb715-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb715-apktool && cp -r $APKTOOL_DIR /tmp/bb715-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.0/' -e 's/versionCode: 538/versionCode: 715/' /tmp/bb715-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb715-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb715-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb715-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb715-base.apk")
zo = zipfile.ZipFile("/tmp/bb715-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb715-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb715-unsigned.apk /tmp/bb715-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb715-signed.apk /tmp/bb715-aligned.apk
$BT/apksigner verify --verbose /tmp/bb715-signed.apk
cp /tmp/bb715-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
