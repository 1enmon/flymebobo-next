#!/bin/bash
# v982 / 2.5.6（只出测试包、不上线）：基线=v981 工作树。
# 本版只动 InfoWxBgView + 状态映射（BubbleWindow
# .wxBgStateOf / MorningReceiver.skyconCode 归一），
# wei 逐项看预览点版，规格锁死：
# ① 四季层（本地月份自动判 3–5 春 / 6–8 夏 / 9–11 秋 /
#    12–2 冬，叠在全部天气态上）：渐变色调按季调（春
#    向嫩绿微调、夏向深蓝加深 + 晴昼阳光晕更大更亮 +
#    晴夜星更密、秋向琥珀暖橙、冬去饱和 + 微染冷蓝、
#    阳光晕减弱）；春（晴/多云，昼夜）粉花瓣、秋（晴/
#    多云，昼夜）橙黄落叶缓飘（慢落 + 摆动 + 自转）。
# ② 雨丝重画：每根独立——长度 12–38dp、alpha
#    0.10–0.40、速度各异（种子定值）、约 1/3 更宽更
#    淡模拟虚化、倾斜约 11°、圆头线帽；密度 30 根
#    （略密于 v980 的 26），昼夜雨共用。
# ③ 新增三态 SLEET/HAIL/THUNDER：雨夹雪 = 新雨丝
#    18 根 + 稀疏雪 12 片同屏、底色介于雨雪之间；冰
#    雹 = 白冰粒（径 3.2–4.6dp 带高光）近垂直快落、
#    底部轻弹；雷阵雨 = 密雨 38 根 + 约 6s 一道闪电
#    （整卡双闪提亮峰值约 95 + 右上折线电光）。
#    映射优先级（代码/文字一致）：冰雹 > 雷阵雨 >
#    雨夹雪 > 雨/雪——WMO 96/99→HAIL、95→THUNDER、
#    冻雨组 56/57/66/67→SLEET；彩云 SLEET/
#    RAIN_SNOW 经 skyconCode 改归内部码 100（原
#    61）→SLEET，rainLikely 补 100 保持带伞判断；
#    彩云 THUNDER_SHOWER→95、HAIL→96 沿用。
# v981 其余行为（背景零参与测量、动画 attach 启
# detach 停、开关 infoWxBg、透明度跟随、文字白色
# 系、星星独立闪烁）一律不动。
# ---- 以下为 v981 脚本头原文（基线沿革） ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v982-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb982-classes /tmp/bb982-dex /tmp/bb982-stubs /tmp/bb982-driver-classes /tmp/bb982-driver-dex && mkdir -p /tmp/bb982-classes /tmp/bb982-dex /tmp/bb982-stubs /tmp/bb982-driver-classes /tmp/bb982-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb982-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb982-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb982-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb982-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb982-driver-classes && $JDK/bin/jar --create --file /tmp/bb982-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb982-driver-dex /tmp/bb982-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb982-classes && $JDK/bin/jar --create --file /tmp/bb982-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb982-dex /tmp/bb982-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb982-apktool && cp -r $APKTOOL_DIR /tmp/bb982-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 982/' /tmp/bb982-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb982-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb982-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb982-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb982-base.apk")
zo = zipfile.ZipFile("/tmp/bb982-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb982-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb982-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb982-unsigned.apk /tmp/bb982-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb982-signed.apk /tmp/bb982-aligned.apk
$BT/apksigner verify --verbose /tmp/bb982-signed.apk
cp /tmp/bb982-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
