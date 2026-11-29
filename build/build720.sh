#!/bin/bash
# v720: 重启后变经典（wei 2026-11-29 两复现：重启后
# 通知走经典胶囊，镜像里 lightMode=true、载入行也打
# mode=true；开一次 App 就恢复，他猜「启动处理不及
# 时」）。代码核查结论：入口裁决只看 FeatureFlags
# .lightMode（popCapsule 直读），写它只有 load 与
# FEATURE_TOGGLE 两路、都留日志；但两路不等价——
# onLightModeChanged 这步「激活」只有开关通道会跑，
# init 与 ACTION_RELOAD_SETTINGS 的纯 load 从来不跑，
# 开机后要等 App 打开（bootHeal 重广播）才补上。此
# 外开机早期 load 走 fileOrPrefsBool：镜像文件没就
# 绪时回落到跨进程 prefs 快照，可能读到旧值（v545
# 同款坑）。修法三件：① XposedEntry 抽出
# reloadSettingsFull（全量 load + 应用 + 读到轻气泡
# 开时补 onLightModeChanged 激活），重载广播与 init
# 收敛都走它；② 开机自同步：tryInit 后 20 秒、60 秒
# 各补一遍同款全量重载，日志 “Boot self-sync
# reload”，不开 App 也能自己收敛；③ BubbleWindow
# 入口裁决日志 “Intake light=<bool> collected=
# <bool> pkg=<pkg>”——本进程前 20 条普通通知必打、
# 之后只在裁决变化时打，复现时自证旗子与去向。
# v718/v719 行为（概览让位恢复、药丸看门狗）全不变。
# 累积 v564-v719 全部内容。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v720-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb720-classes /tmp/bb720-dex && mkdir -p /tmp/bb720-classes /tmp/bb720-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb720-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb720-classes && $JDK/bin/jar --create --file /tmp/bb720-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb720-dex /tmp/bb720-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb720-apktool && cp -r $APKTOOL_DIR /tmp/bb720-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 720/' /tmp/bb720-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb720-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb720-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb720-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb720-base.apk")
zo = zipfile.ZipFile("/tmp/bb720-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb720-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb720-unsigned.apk /tmp/bb720-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb720-signed.apk /tmp/bb720-aligned.apk
$BT/apksigner verify --verbose /tmp/bb720-signed.apk
cp /tmp/bb720-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
