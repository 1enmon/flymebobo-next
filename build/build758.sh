#!/bin/bash
# v758: 识屏栏「识别」取字改会话门（wei 定版
# 「跳过识别直接用系统识别好了的内容」；日志
# BubbleNotify_76 实锤旧病：OcrTextCache 只
# 存不清，00:13–00:14 四次点识别全吃同一份
# 22→87 秒的旧缓存，会话内从不重新取字）：
# ① OcrTextCache：每次 store 打自增序号
# seq；会话开始（AiBar 注入成功、按
# Activity 实例只标一次）记基线 seq+时间
# 戳。freshText 的 120 秒新鲜口径退役。
# ② AiBarButtonHook 点「识别」：只认基线
# 之后到达的 capture——有就直送 SystemUI
# （当前屏、秒出）；没有后台等最多 2.5
# 秒；等不到广播 TILE_RECOGNIZE 转既有中
# 继链（SystemUI 截屏+OcrDirectProbe/
# Relay 强制系统重认当前屏）。旧缓存无论
# 多新鲜都不喂；等字期间连点忽略；关栏改
# 到取字落定之后。
# ③ BubbleWindow.onScreenOcrDeliver 去
# 重：与上一次已送 AI 的全文 SHA-256 相
# 同 → 不重复送 AI/落卡，药丸提示「这一
# 屏已经识别过了」（磁贴路同走此漏斗，一
# 并生效）。识屏失败药丸文案改「没拿到当
# 前屏的文字，再试一次」（超时与空回执两
# 处）。验证码双闸/落卡/通知/经典悬浮卡
# 等下游与其余功能一律不动。
# 累积 v564-v757。未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v758-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb758-classes /tmp/bb758-dex && mkdir -p /tmp/bb758-classes /tmp/bb758-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb758-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb758-classes && $JDK/bin/jar --create --file /tmp/bb758-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb758-dex /tmp/bb758-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb758-apktool && cp -r $APKTOOL_DIR /tmp/bb758-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 758/' /tmp/bb758-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb758-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb758-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb758-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb758-base.apk")
zo = zipfile.ZipFile("/tmp/bb758-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb758-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb758-unsigned.apk /tmp/bb758-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb758-signed.apk /tmp/bb758-aligned.apk
$BT/apksigner verify --verbose /tmp/bb758-signed.apk
cp /tmp/bb758-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"

