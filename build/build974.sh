#!/bin/bash
# v974 / 2.5.6（只出测试包、不上线）：基线=v973 工作树
# （含 v960 供血灯 + v961 自用 99h + v962 识图结构定位
# + v963 审计修复 + v964 识图失败便签 + v965 类路线 +
# v966 克隆供体换芯 + v967 RobotTool 形状解析 U +
# v968 识字取字多腿 + v969 流转/呼吸周期/歌词渐变 +
# v970 歌词流光边框/呼吸灯变色 + v971 天气链逐腿兜底 +
# v972 小节标题改「超级Aicy供血」+ v973 首开关改名
# 「超级Aicy换供血」，全部原样保留）。
# ⚠ 本包仍含 v961 自用 99h（QQFreeMode TARGET 99h /
# MAX_ATTEMPTS 350 只进 wei 自用线，正式提交/发版前须按
# build/qqfree-99h-selfuse.patch 剥离）。
# 本版只改结构一处（wei 定层级）：Ai 卡「AI 通道」组
# 内、「超级Aicy供血」小节之上加一层可点击展开的大类
# 头「超级Aicy」（大类 › 子类小节 › 三开关及供血模式
# 行）——大类头沿用折叠组头同款（buildFoldGroupHead，
# 标题+旋转箭头），只展开/收起、不带开关不带副文案，
# 默认收起，展开态存法同其余折叠组（内存 boolean[]
# aiSuperFoldOpen，setAiSuperFoldExpanded 与组头点
# 按、搜索跳转共用）；大类头登记 lightAiSubViews 整
# 卡置灰、块不登记；小节以下各行（小节题/三开关/两
# hairline/两供血模式盒）改装进 aiSuperFoldBlock；搜
# 索跳入小节内 5 条（agentSwap/agentSwapMode/
# aicyRobotTool/robotBrainSwap/robotBrainMode）展
# 开键改 "aisuperfold"（expandCard 三层：父卡→通道
# 组→大类，同 "cardalpha" 口径），来源标签条仍走
# "aichannelfold"；展开大类顺手 maybeRefreshSupply
# Lamps（v960 被动见证口径）。其余内容/顺序/命名/
# 键名/日志一概不动。
# driver-dex 清单未变。不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v974-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb974-classes /tmp/bb974-dex /tmp/bb974-stubs /tmp/bb974-driver-classes /tmp/bb974-driver-dex && mkdir -p /tmp/bb974-classes /tmp/bb974-dex /tmp/bb974-stubs /tmp/bb974-driver-classes /tmp/bb974-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb974-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb974-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb974-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb974-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb974-driver-classes && $JDK/bin/jar --create --file /tmp/bb974-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb974-driver-dex /tmp/bb974-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb974-classes && $JDK/bin/jar --create --file /tmp/bb974-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb974-dex /tmp/bb974-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb974-apktool && cp -r $APKTOOL_DIR /tmp/bb974-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 974/' /tmp/bb974-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb974-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb974-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb974-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb974-base.apk")
zo = zipfile.ZipFile("/tmp/bb974-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb974-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb974-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb974-unsigned.apk /tmp/bb974-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb974-signed.apk /tmp/bb974-aligned.apk
$BT/apksigner verify --verbose /tmp/bb974-signed.apk
cp /tmp/bb974-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
