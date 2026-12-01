#!/bin/bash
# v856: 五件事——⓪ 付费腿提速补全：
# handleOcrAiRecognize（识屏/选字链）的
# 摘要路线付费腿此前是裸 aiChatOnce、
# v854 的 15 秒上限没盖住（真机实测一
# 单 96 秒），改走 aiChatOnceTimed 15
# 秒封顶；两条手动链付费腿统一认
# manualTextFast（aiFastOverride 置位、
# Timed 版把覆盖带进工作线程）。通知
# 管线摘要/打标不动。⓪′ 便签时间改手
# 写落款：从卡头行挪到右下（墨色 55%、
# 11.5sp、-2°、字下 1dp 手绘线），悬
# 浮与面板行同款。① wei 定「给识别框也
# 加上闪烁」：手动识别忙碌药丸在时轻轻
# 呼吸（alpha 1→0.55、550ms 一程往返），
# 收掉时在 hideManualPill 停干净。② 识
# 别看门狗：文字链药丸升起时快照原文条
# 目，35 秒（借道 15+付费 15+余量）无结
# 果/无收尾就本地收药丸、落未识别便签
# （log「Manual busy watchdog -> none
# note」）；图片链无原文不设防。③ 便签
# 卡头改显式 LayoutParams 入列（悬浮 +
# 面板行同修）——v854 探针实锤默认参数
# 时 headH 吃满整签、正文/按钮挤成 0；
# 「Manual note laid」探针保留待验。其
# 余一律不动。未 commit/push（wei 先
# 测）。versionCode 856。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v856-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb856-classes /tmp/bb856-dex /tmp/bb856-stubs && mkdir -p /tmp/bb856-classes /tmp/bb856-dex /tmp/bb856-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb856-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb856-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb856-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb856-classes && $JDK/bin/jar --create --file /tmp/bb856-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb856-dex /tmp/bb856-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb856-apktool && cp -r $APKTOOL_DIR /tmp/bb856-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 856/' /tmp/bb856-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb856-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb856-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb856-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb856-base.apk")
zo = zipfile.ZipFile("/tmp/bb856-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb856-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb856-unsigned.apk /tmp/bb856-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb856-signed.apk /tmp/bb856-aligned.apk
$BT/apksigner verify --verbose /tmp/bb856-signed.apk
cp /tmp/bb856-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


