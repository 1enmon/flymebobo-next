#!/bin/bash
# v970 / 2.5.6（只出测试包、不上线）：基线=v969 工作树
# （含 v960 供血灯 + v961 自用 99h + v962 识图结构定位
# + v963 审计修复 + v964 识图失败便签 + v965 类路线 +
# v966 克隆供体换芯 + v967 RobotTool 形状解析 U +
# v968 识字取字多腿 + v969 流转/呼吸周期/歌词渐变，
# 全部原样保留）。
# ⚠ 本包仍含 v961 自用 99h（QQFreeMode TARGET 99h /
# MAX_ATTEMPTS 350 只进 wei 自用线，正式提交/发版前须按
# build/qqfree-99h-selfuse.patch 剥离）。
# 本版两件事（wei 连点）：
# ① 歌词胶囊流光边框——「音乐卡片」组新增开关「歌词
# 胶囊流光边框」（键 lyricBorderFlow，默认关，随音乐
# 总开关置灰，紧挨「歌词渐变流转」）：词跟随歌词药
# 丸的边框改吃六色渐变流光（与 lyricFlow 同调色板/
# 同相位口径，明暗吃呼吸动画当前值、流转+呼吸双叠
# 加）。实现 = LayerDrawable（外层渐变描边 + 内层本
# 底填充向内缩 1.5dp），边框画在药丸现有边界内侧、
# 尺寸布局不变；呼吸动画逐帧驱动，关开关/切非歌词
# 模式/药丸收尾时换回本底（逐帧自检 + 模式入口双收
# 口）。与歌词渐变流转（染文字）互相独立、可同开；
# 只动歌词药丸边框，面板/光幕歌词行与呼吸灯本体不
# 动。
# ② 呼吸灯颜色加「变色」模式——色点组新增「变色」
# chip（与六色/流转/自定义并列，键 lightDotColor 存
# 字面 "shift"，FeatureFlags.parseLightDotColor 认
# 值）：整条呼吸灯同一时刻只有一个颜色、跟着呼吸
# 节奏变——以呼吸周期为步长在六色调色板上连续采样
# （lightShiftColorNow：一周期平滑过渡到下一色，呼
# 吸慢变色也慢；采样口与流转共用 lightFlowColorAt）。
# lightDotColorInt 在变色下改走呼吸相位采样（全模
# 块共用取值口），细边/小签两形态同吃；逐帧推进由
# 呼吸动画回调写签底/光晕（非放歌时），放歌仍走原
# 放歌流转、停歌回变色继续轮换。设置卡头摘要对
# shift 显示「变色」；色点共九颗，收口再紧一档
# （padding 7 / margin 4）。默认与存量行为不变。
# driver-dex 清单未变。不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v970-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb970-classes /tmp/bb970-dex /tmp/bb970-stubs /tmp/bb970-driver-classes /tmp/bb970-driver-dex && mkdir -p /tmp/bb970-classes /tmp/bb970-dex /tmp/bb970-stubs /tmp/bb970-driver-classes /tmp/bb970-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb970-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb970-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb970-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb970-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb970-driver-classes && $JDK/bin/jar --create --file /tmp/bb970-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb970-driver-dex /tmp/bb970-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb970-classes && $JDK/bin/jar --create --file /tmp/bb970-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb970-dex /tmp/bb970-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb970-apktool && cp -r $APKTOOL_DIR /tmp/bb970-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 970/' /tmp/bb970-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb970-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb970-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb970-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb970-base.apk")
zo = zipfile.ZipFile("/tmp/bb970-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb970-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb970-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb970-unsigned.apk /tmp/bb970-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb970-signed.apk /tmp/bb970-aligned.apk
$BT/apksigner verify --verbose /tmp/bb970-signed.apk
cp /tmp/bb970-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
