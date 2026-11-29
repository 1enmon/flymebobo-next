#!/bin/bash
# v719: 孤儿药丸看门狗（wei 2026-11-29 实测：验证码药丸
# 一直挂在屏幕上不消失，下一条通知到了才被顶掉）。病根
# 一类：药丸还亮着、收尾却没了——到达闪的收尾回调被概
# 览让位（hideLightDot 撤回调）等路径摘掉后，v718 的恢
# 复只把窗口挂回来，药丸 VISIBLE 状态跟着回来，却没有
# 任何收尾在排队（栈清进时光机后药丸照样挂着）。修法：
# BubbleWindow 加药丸看门狗——药丸每次亮出（到达/歌词/
# 消息提醒/摘要/主动提醒/早报六个闪入口）与
# refreshLightDot 的重显同步都挂 12 秒看门狗（比一轮闪
# 的 11.2 秒略长，记亮出时刻 lightPillShownAt）；到点药
# 丸还亮着、且没有任何正主标记（lightPulsing 闪周期 /
# lightFlashKey 到达钥匙 / lightAiPillShowing 摘要 /
# lightNudgeShowing 提醒 / lightMorningPillShowing 早报
# / lightPanelAdded 面板开启）时，走正常收尾
# lightPulseEndRunnable 收掉，日志 “Light pill watchdog
# dismiss”。正常收尾与整窗撤下（hideLightDot）时撤狗；
# 正主周期自己收尾，看门狗不干预。闪时长、概览让位与
# v718 行为全不变。累积 v564-v718 全部内容。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v719-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb719-classes /tmp/bb719-dex && mkdir -p /tmp/bb719-classes /tmp/bb719-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb719-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb719-classes && $JDK/bin/jar --create --file /tmp/bb719-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb719-dex /tmp/bb719-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb719-apktool && cp -r $APKTOOL_DIR /tmp/bb719-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 719/' /tmp/bb719-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb719-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb719-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb719-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb719-base.apk")
zo = zipfile.ZipFile("/tmp/bb719-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb719-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb719-unsigned.apk /tmp/bb719-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb719-signed.apk /tmp/bb719-aligned.apk
$BT/apksigner verify --verbose /tmp/bb719-signed.apk
cp /tmp/bb719-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
