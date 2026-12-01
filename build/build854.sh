#!/bin/bash
# v854: 手动识别文字链付费腿 15 秒上限——
# wei 定「转付费之后再 15 秒没识别成功就直
# 接返回未识别」：新增 aiChatOnceTimed（手
# 动文字链专用，aiChatOnce 挪工作线程跑、
# 只等 15 秒，超时摘槽回 null、结果定
# none，迟到回包写已摘除的槽无人读、不二
# 次落卡），调用点记「Manual recog paid
# timeout15s -> none」。借道腿 15 秒
# （v846）、摘要/打标 90 秒、图片链、OCR
# 链一律不动。附带 wei 同批纠正：未识别便
# 签按钮改与概括便签一致（关闭/收进面板，
# 删复制原文）再加「再试一次」（关卡+识
# 别中药丸+原文重发 MANUAL_RECOGNIZE
# 整链重跑）；识别忙碌药丸改形象制（头像
# +名字+「正在识别」，没名只头像、没头像
# 只名字、都没设 Ai 气泡图标，各链起手五
# 处共用 showManualBusyPill）。未 commit
# /push（wei 先测）。versionCode 854。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v854-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb854-classes /tmp/bb854-dex /tmp/bb854-stubs && mkdir -p /tmp/bb854-classes /tmp/bb854-dex /tmp/bb854-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb854-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb854-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb854-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb854-classes && $JDK/bin/jar --create --file /tmp/bb854-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb854-dex /tmp/bb854-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb854-apktool && cp -r $APKTOOL_DIR /tmp/bb854-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 854/' /tmp/bb854-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb854-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb854-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb854-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb854-base.apk")
zo = zipfile.ZipFile("/tmp/bb854-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb854-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb854-unsigned.apk /tmp/bb854-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb854-signed.apk /tmp/bb854-aligned.apk
$BT/apksigner verify --verbose /tmp/bb854-signed.apk
cp /tmp/bb854-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


