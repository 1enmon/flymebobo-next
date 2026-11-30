#!/bin/bash
# v740: 两件，其余全同 v739——
# ① 玻璃效果整体去除（wei 原话「玻璃效果去除」）：删
# v738/v739 的 glassColor/glassPlateColor 半透明压色与面
# 板底板磨砂压色，全部卡面（下载/码/信息/音乐/今日/早报）
# 与底板恢复 v737 的实底原色与原不透明度逻辑（不透明度
# 滑杆回到只管面板底板 panelAlpha）；「面板外观」里
# 「玻璃效果」开关（lightPanelGlass）一并撤掉，FeatureFlags
# 的字段/切换分支/加载行全删，pref 残留无害不清。
# ② 今日卡下方计数行再减一项（wei 看截图点）：「收纳
# N 条」紧挨面板自己的收纳标题行（同样带收纳条数）、同
# 屏重复，拿掉——那行只留「今日已处理 N 条」。
# 累积 v564-v740。未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v740-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb740-classes /tmp/bb740-dex && mkdir -p /tmp/bb740-classes /tmp/bb740-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb740-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb740-classes && $JDK/bin/jar --create --file /tmp/bb740-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb740-dex /tmp/bb740-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb740-apktool && cp -r $APKTOOL_DIR /tmp/bb740-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 740/' /tmp/bb740-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb740-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb740-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb740-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb740-base.apk")
zo = zipfile.ZipFile("/tmp/bb740-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb740-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb740-unsigned.apk /tmp/bb740-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb740-signed.apk /tmp/bb740-aligned.apk
$BT/apksigner verify --verbose /tmp/bb740-signed.apk
cp /tmp/bb740-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
