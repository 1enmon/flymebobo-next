#!/bin/bash
# v824: 细贴边辉光改预渲 alpha 位图光云——v823 的
# 纯矩形光层被 wei 截图判「不好看」（上下硬边像在
# 壁纸上贴了块灰蓝盒子；豆包 demo 的矩形是通高无
# 端头、深底藏得住，我们的有限长条两端硬切藏不
# 住）。新法：位图只存 alpha——椭圆径向渐变（中
# 心钉贴边一侧竖直中点，x 半径 = 窗宽 72dp、y 半
# 径 = 位图高一半），宽 72dp、高 = 条长 + 48dp
# （上下各漫出 24dp 收尾，窗顶 = 条顶 - 24dp，细
# 条居光云正中），只在条长/贴边变化时重渲。颜色
# 走 SRC_IN 色调（预设/RGB 换色与放歌流转只换色
# 调、零重渲）；浓度折进呼吸监听的透明度乘子
# （呼吸值 x 强度峰值，峰值 = α89 基准 x 发光强
# 度%，100% ≈ 0.349）。lightGlowBg 的细贴边路径
# （applyLightGlowGradientColors）退休，非细贴边
# 死分支不动。其余全从 v823（豆包源码对齐的白芯
# 灯条/统一呼吸、v820 位置即时、v818 窗口类型）。
# 累积 v564-v823。未 commit/push。
# versionName 仍 2.5.5（versionCode 824）。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v824-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb824-classes /tmp/bb824-dex /tmp/bb824-stubs && mkdir -p /tmp/bb824-classes /tmp/bb824-dex /tmp/bb824-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb824-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb824-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb824-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb824-classes && $JDK/bin/jar --create --file /tmp/bb824-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb824-dex /tmp/bb824-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb824-apktool && cp -r $APKTOOL_DIR /tmp/bb824-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 824/' /tmp/bb824-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb824-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb824-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb824-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb824-base.apk")
zo = zipfile.ZipFile("/tmp/bb824-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb824-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb824-unsigned.apk /tmp/bb824-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb824-signed.apk /tmp/bb824-aligned.apk
$BT/apksigner verify --verbose /tmp/bb824-signed.apk
cp /tmp/bb824-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


