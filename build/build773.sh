#!/bin/bash
# v773: 修长按菜单展开时把上面内容顶开（wei
# 03:12 录屏实测：「长按展开的时候他会把上面
# 顶开」）。病根：toggleLightInlineMenu 插入内
# 嵌菜单后另有一句 requestRectangleOnScreen，
# 它赶在 applyLightScrollCap 的 180ms 撑高动画
# 之前就把滚动区瞬间卷到菜单整块可见——被长按
# 行连同它上面的行被卷上去（录屏过渡帧实锤：
# 盒顶不动、列表内容整段上窜），随后撑高动画
# 又随布局钳位把 scrollY 一路放回，一窜一落；
# 撑高被屏高 72% 上限截断时卷上去的量还回不
# 全。改法：删掉 requestRectangleOnScreen；展
# 开/收起改动菜单前把 scrollY 钉进新字段
# lightMenuPinScrollY，applyLightScrollCap 消
# 费钉位并在动画每帧、动画结束及无动画路径各
# 断言一次 scrollTo 回钉位——菜单只向下展开挤
# 下面的行，被长按行与其上方（今日卡/音乐卡/
# 之上的行）纹丝不动，收起同理。菜单条目/样式/
# 内嵌形态不变；回复框那条改高路没钉位、行为
# 照旧。累积 v564-v772。未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v773-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb773-classes /tmp/bb773-dex && mkdir -p /tmp/bb773-classes /tmp/bb773-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb773-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb773-classes && $JDK/bin/jar --create --file /tmp/bb773-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb773-dex /tmp/bb773-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb773-apktool && cp -r $APKTOOL_DIR /tmp/bb773-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 773/' /tmp/bb773-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb773-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb773-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb773-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb773-base.apk")
zo = zipfile.ZipFile("/tmp/bb773-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb773-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb773-unsigned.apk /tmp/bb773-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb773-signed.apk /tmp/bb773-aligned.apk
$BT/apksigner verify --verbose /tmp/bb773-signed.apk
cp /tmp/bb773-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"

