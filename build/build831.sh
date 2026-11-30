#!/bin/bash
# v831: 取消经典模式——彻底删掉，只剩轻气泡；产品改名「轻气泡」。
# - FeatureFlags.lightMode 硬编码恒 true（同 lightSlimDot 口径），
#   设置页模式卡/模式切换删除，App 恒轻气泡 UI。
# - 删除经典胶囊管线：经典根/堆窗口、胶囊栈与展开卡、DockedPile/
#   CapsuleView、消散粒子、导航/公交/步行胶囊、经典菜单窗、回看把手窗。
# - 来电 100% 系统原生：InCallUiHide / CallNotifSuppress /
#   CallBannerSuppress 删除，NS 对来电通知只剩裸 return 守卫，
#   scope 摘除 com.android.incallui 与 com.autonavi.minimap。
# - 经典专用开关与文件批量删除（live/card/musicCard/callRight/
#   simCall/simMusic/fanAutoDim/autoTint/keywordFilter/filterWords/
#   recallCapsule/qqFree 标志等）；保留原通知、时光机（TTL）、长按
#   菜单、应用规则/场景例外、AI 管线、OrigSound 等轻气泡功能不动。
# - 改名：应用 label、LSPosed 模块名、App 标题、更新提示文案与
#   启动图标（无字泡泡）换「轻气泡」；包名与更新通道不变。
# - 备份分支 backup/v830-before-classic-removal (a0177da)。
# 未 commit/push。versionName 仍 2.5.5（versionCode 831）。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v831-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb831-classes /tmp/bb831-dex /tmp/bb831-stubs && mkdir -p /tmp/bb831-classes /tmp/bb831-dex /tmp/bb831-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb831-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb831-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb831-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb831-classes && $JDK/bin/jar --create --file /tmp/bb831-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb831-dex /tmp/bb831-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb831-apktool && cp -r $APKTOOL_DIR /tmp/bb831-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 831/' /tmp/bb831-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb831-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb831-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb831-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb831-base.apk")
zo = zipfile.ZipFile("/tmp/bb831-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb831-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb831-unsigned.apk /tmp/bb831-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb831-signed.apk /tmp/bb831-aligned.apk
$BT/apksigner verify --verbose /tmp/bb831-signed.apk
cp /tmp/bb831-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


