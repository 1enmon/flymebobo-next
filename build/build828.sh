#!/bin/bash
# v828: 取消呼吸灯边缘发光(wei 令)——细贴边只剩
# 3dp 细条本体在呼吸,周围什么都不发光。撤掉的:
# (1) 绑定窄带整套(ensureLightBand/applyLight
# BandColors/applyLightBandColorInt/syncLightBand
# 与三层发光层字段)——细贴边下真机实际在亮的那
# 层就是它;(2) syncLightGlow 细贴边分支只剩撤
# 独立光晕窗,不再 sync 窄带;(3) applyLightGlowPos
# 的细贴边线性窄带分支删除(只剩小签径向光晕的
# 死分支原样保留);(4) applyLightDotPos 里窄带高
# 同步/颜色对齐两块、呼吸动画里窄带同拍 alpha 与
# 放歌流转写窄带色两处,一并删除——放歌流转现在
# 只写细条本体颜色,停歌回落所选色不变;(5) 设置
# 页「呼吸灯边缘发光」开关行整行删除(lightDotGlow
# 的 FeatureFlags/XposedEntry 管道保留,仅剩小签
# 死分支的门在引用)。细条本体渲染(3dp 纯色签身、
# 呼吸 0.25→1/1600ms REVERSE、lightDotColorInt
# 预设+RGB、自由拖动/横屏规则/常亮/角标/呼出)与
# v827 一字未动;v827 的保留原通知+OrigSound 两修
# 及之前全部改进照旧。未 commit/push。
# versionName 仍 2.5.5(versionCode 828)。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v828-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb828-classes /tmp/bb828-dex /tmp/bb828-stubs && mkdir -p /tmp/bb828-classes /tmp/bb828-dex /tmp/bb828-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb828-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb828-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb828-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb828-classes && $JDK/bin/jar --create --file /tmp/bb828-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb828-dex /tmp/bb828-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb828-apktool && cp -r $APKTOOL_DIR /tmp/bb828-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 828/' /tmp/bb828-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb828-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb828-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb828-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb828-base.apk")
zo = zipfile.ZipFile("/tmp/bb828-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb828-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb828-unsigned.apk /tmp/bb828-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb828-signed.apk /tmp/bb828-aligned.apk
$BT/apksigner verify --verbose /tmp/bb828-signed.apk
cp /tmp/bb828-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


