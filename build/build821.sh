#!/bin/bash
# v821: 细边辉光改照 wei 给的边缘光配方（豆包 demo：
# 横向渐变 + 线性光层）重做，撤 v819/v820 的叠层
# 胶囊辉光带 + 径向软晕。①灯条（芯宽仍 2dp、整圆
# 头）底纹改配方 bar_bg 的对称三停横向渐变：近白
# 色（本色向白混合 90%，demo 原色 #EAF7FF 对
# #29B6FF 即约九成）→ 本色 → 近白色，等距、全不
# 透明。②辉光只剩光晕窗里一层 glow_bg 式线性渐
# 变：窗宽 74dp、高 = 细条长、贴边 x=0、窗顶对齐
# 细条顶（点窗 y+12），贴边侧本色 α102（0x66）向
# 内渐隐到 0、方向按左右镜像；轮廓圆角名义半高
# （74 宽下实际钳到半宽 37dp，上下端整圆收头如
# 胶囊）。③呼吸照配方驱动：动画器改 0→1 相位 +
# FastOutSlowIn，单程 1800ms REVERSE（整轮 3.6 秒
# 不变，快慢滑杆口径不变），监听按层映射——灯条
# 透明度 0.35↔1、光层 0.40↔1（两底不同、同钟同
# 拍；灯条 alpha 落 lightDotBody，药丸待机脉动底
# 随之 0.42→0.35，既有同体耦合）。发光强度仍只
# 缩放光层起始浓度（102 起，160% 钳 163）；细边
# 长度同定灯条与光层高；放歌流转改走芯 + 线性光
# 层两上色口。删 ensureLightBand / applyLight
# BandColors / applyLightBandColorInt / sync
# LightBand 与全部 lightBand* 字段及三处调用点。
# 小签形态的径向光晕分支原样保留（已非现行形
# 态）。累积 v564-v820。未 commit/push。
# versionName 仍 2.5.5（versionCode 821）。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v821-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb821-classes /tmp/bb821-dex /tmp/bb821-stubs && mkdir -p /tmp/bb821-classes /tmp/bb821-dex /tmp/bb821-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb821-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb821-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb821-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb821-classes && $JDK/bin/jar --create --file /tmp/bb821-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb821-dex /tmp/bb821-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb821-apktool && cp -r $APKTOOL_DIR /tmp/bb821-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 821/' /tmp/bb821-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb821-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb821-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb821-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb821-base.apk")
zo = zipfile.ZipFile("/tmp/bb821-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb821-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb821-unsigned.apk /tmp/bb821-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb821-signed.apk /tmp/bb821-aligned.apk
$BT/apksigner verify --verbose /tmp/bb821-signed.apk
cp /tmp/bb821-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


