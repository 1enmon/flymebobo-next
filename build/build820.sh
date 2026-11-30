#!/bin/bash
# v820: 两件事。①位置即时刷新（wei 实测「不是实时
# 刷新，要有通知来了才刷新位置」+「返回桌面再进去
# 又到了之前固定的位置」）：新直达路 BubbleWindow
# .applyLightDotPosLive(reason)——主线程当场 apply
# LightDotPos 重算落位并打日志（Light dot pos live
# reason=… land=… frac=… y=…）；接入点 = Xposed
# Entry 四个滑杆 handler（lightDotPos / lightDot
# YLand / lightStripLen / lightGlowLevel 在 refresh
# LightDot 之后补一发）、场景进/出（scene-in /
# scene-out，进场是「再进去」那条路）、旋转广播
# ACTION_CONFIGURATION_CHANGED（config / +350 /
# +900 三拍，v711 的 ComponentCallbacks 真机没稳
# 定兑现故补此路，原回调保留）。②细边渲染按预览
# 特写纠偏（wei 判 v819「与预览不符」：胖蓝条淹
# 白芯）：芯 3dp → 2dp 且整根近纯白（向白混合
# 88/50/28、贴边端纯白，圆角半径改 1dp 整圆头，
# 药丸 14dp 落位口径不变）；辉光带快衰减（内缩
# 0/2/4/5、圆角 6/4/2/1、浓度 70/130/185/225 →
# 22/45/85/150，内两层向白提亮 22%/45%，饱和只
# 贴芯 2–3dp）；软晕放大（窗宽 46 → 68dp、高
# 长+32 → 长+48、中心重钉 0.147/0.853、停点
# 119/39@55%/0@78% → 128/74@32%/30@62%/0，峰
# 值仍 ~120 一带）。发光强度滑杆对新衰减等比缩
# 放不变。累积 v564-v819。未 commit/push。
# v819: 细边呼吸灯按预览 A 款「霓虹自发光」重绘
# （wei 点准 xi-bian-hu-xi-deng-zhong-hui-yu-lan，
# 「整得像预览版一样」；预览标尺 168px = 96dp，
# 1dp = 1.75px）。三层全圆头：①亮芯 = 签身横向渐
# 变（贴边白 α242→α140@34%，向内本色 α242@78%→
# 全色，停点照预览 CSS，API29+ setColors 带停点）；
# ②辉光 = 绑定窄带四层同心胶囊（内缩 0/1/2/3dp、
# 圆角 6/5/4/3、浓度 70/130/185/225，译预览 9dp 宽
# α.8 胶囊 + 4dp 模糊的衰减曲线）；③软晕 = 独立光
# 晕窗复活（推翻 v681 撤窗）：46dp 宽 ×（长+32）高
# 椭圆径向渐变，停点 0→α119（.55×.85 层透明度，
# 预览自注峰值约 120）、55%→α39、78%→0，中心钉细
# 条（横 0.228/0.772、纵 0.5），拖动跟随走 v671 既
# 有同步。呼吸照预览定版：整轮 3.6 秒、透明度
# 0.42↔1（旧 3.2 秒/0.25 底作废）。预览三滑杆落
# 设置（位置滑杆行下方、颜色行之前）：发光强度
# lightGlowLevel 40–160% 默认 100（乘辉光带与软
# 晕浓度，芯不乘）、呼吸快慢 lightBreathSpeed
# 50–200% 默认 100（100%=3.6 秒/轮，显示成秒/轮）、
# 细边长度换新键 lightStripLen 64–140 默认 96（旧
# 键 lightSlimLen 只作存量回落，生效值仍喂
# lightSlimLen 字段）；三键全走字符串镜像通道 +
# FEATURE_TOGGLE 即时同步（拖动节流广播、松手落
# 盘，照位置滑杆口径）。RGB 自定义色：颜色行尾加
# 「自定义」色点，点开原生取色弹窗（预览块 + HSV
# 三滑杆 + RGB 三滑杆互同步，确定才落盘）；键
# lightDotColor 改存 ARGB 十进制串（预设点也写色
# 值），FeatureFlags.lightDotColorInt 成唯一解析
# 口（数字串直用、预设名走旧映射，老用户颜色不
# 变），芯/辉光/软晕/药丸点缀/停歌回落全走它；放
# 歌流转行为不变（流转色同样过三层上色口）。累积
# v564-v818。未 commit/push。
# versionName 仍 2.5.5（versionCode 820）。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v820-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb820-classes /tmp/bb820-dex /tmp/bb820-stubs && mkdir -p /tmp/bb820-classes /tmp/bb820-dex /tmp/bb820-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb820-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb820-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb820-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb820-classes && $JDK/bin/jar --create --file /tmp/bb820-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb820-dex /tmp/bb820-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb820-apktool && cp -r $APKTOOL_DIR /tmp/bb820-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 820/' /tmp/bb820-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb820-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb820-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb820-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb820-base.apk")
zo = zipfile.ZipFile("/tmp/bb820-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb820-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb820-unsigned.apk /tmp/bb820-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb820-signed.apk /tmp/bb820-aligned.apk
$BT/apksigner verify --verbose /tmp/bb820-signed.apk
cp /tmp/bb820-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


