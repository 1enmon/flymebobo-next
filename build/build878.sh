#!/bin/bash
# v878: 两件。
# ① 「隐藏通知栏音乐卡」改渲染层（v871 通知路被
# 真机证伪：前台服务媒体通知撤完回帖 stillActive
# =true、控制中心卡是 SystemUI 按会话渲染的不是
# 通知行）：新 ShadeMediaHook 在 SystemUI 里分四
# 层——AOSP 媒体管线候选类（含 A12 遗留 media.*
# 包名，v870 只试了 media.controls.*）、Layout
# Inflater 按候选 layout 名监视 inflate 命中登记
# 置 GONE（attach/layout 监听防 bind 改回）、通知
# 栏行 setEntry 按媒体条目置 GONE、会话监听/回调
# 类名发现打点；开关现读镜像、翻动经 FEATURE_
# TOGGLE 当场 reapplyAll 恢复。NS 自撤保留不动，
# 面板自家音乐卡不受影响。
# ② 「气泡显示」三档（pillShow）自面板卡片卡迁入
# 「呼吸灯与面板」卡且排卡内第一位（wei 令），键/
# 选项/默认不变，搜索条目路径与展开键随改。
# 动 ShadeMediaHook（新）/ NotifCollectionHook /
# XposedEntry / MainActivity。未 commit/push
# （wei 先测）。versionCode 878。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v878-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb878-classes /tmp/bb878-dex /tmp/bb878-stubs && mkdir -p /tmp/bb878-classes /tmp/bb878-dex /tmp/bb878-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb878-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb878-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb878-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb878-classes && $JDK/bin/jar --create --file /tmp/bb878-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb878-dex /tmp/bb878-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb878-apktool && cp -r $APKTOOL_DIR /tmp/bb878-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 878/' /tmp/bb878-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb878-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb878-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb878-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb878-base.apk")
zo = zipfile.ZipFile("/tmp/bb878-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb878-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb878-unsigned.apk /tmp/bb878-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb878-signed.apk /tmp/bb878-aligned.apk
$BT/apksigner verify --verbose /tmp/bb878-signed.apk
cp /tmp/bb878-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


