#!/bin/bash
# v969 / 2.5.6（只出测试包、不上线）：基线=v968 工作树
# （含 v960 供血灯 + v961 自用 99h + v962 识图结构定位
# + v963 审计修复 + v964 识图失败便签 + v965 类路线 +
# v966 克隆供体换芯 + v967 RobotTool 形状解析 U +
# v968 识字取字多腿，全部原样保留）。
# ⚠ 本包仍含 v961 自用 99h（QQFreeMode TARGET 99h /
# MAX_ATTEMPTS 350 只进 wei 自用线，正式提交/发版前须按
# build/qqfree-99h-selfuse.patch 剥离）。
# 本版三件事（wei 连点）：
# ① 呼吸灯颜色加「流转」——色点组新增「流转」chip（键
# lightDotColor 存字面 "flow"，FeatureFlags.parseLight
# DotColor 认值；lightDotFlowColors/lightFlowColorAt 给
# 六色调色板与相位采样）。细边形态：签底换挂专用渐变
# 纹 lightFlowBg（六色沿条长竖直铺开、呼吸动画逐帧平
# 移相位），呼吸明暗照旧（body 透明度同拍、双叠加）；
# 放歌时渐变继续流（放歌单色流转写的是未挂载的
# lightTabBg、互不打架），停歌不回落单色、继续流转；
# 切回单色/切小签经 applyLightDotPos 换回单色底（flow
# 在小签下经 lightDotColorInt 回落蓝）。小签形态不扩
# 围：无渐变、光晕照旧；细边仍恒无径向光晕（v828/
# v883 口径不动）。颜色行本就在呼吸灯组常显（两形态
# 都选得到流转）；色点行因加一颗点收口再紧一档
# （padding 8 / margin 5）。
# ② 呼吸周期可调——颜色行下新增「呼吸周期」滑杆行：
# 全程周期 1200–6000ms（步进 200、显 x.x 秒），新键
# lightBreathPeriodMs（字符串存毫秒，SettingsStore 声
# 明类型表已登记），默认 3200 = 现行周期（动画半程
# 1600 + REVERSE），老用户无感。落盘走镜像 +
# FEATURE_TOGGLE period extra，SystemUI 当场改呼吸动
# 画半程时长；细边/小签共用同一台呼吸动画、同吃。流
# 转一圈时长 = 周期 × 45/16（默认 9000ms，与放歌色
# 相流转同节奏），周期慢流转也慢。
# ③ 歌词渐变流转——「音乐卡片」组新增开关「歌词渐变
# 流转」（键 lyricFlow，默认关，随音乐总开关置灰）：
# 词跟随歌词药丸的文字挂横向六色渐变（同调色板/同相
# 位口径），由呼吸动画逐帧驱动，明暗直接吃呼吸动画
# 当前值（同周期同相位，流转+呼吸双叠加）；只染歌词
# 药丸文字，面板歌词行与光幕卡歌词行不动；药丸收尾/
# 切非歌词模式时渐变 paint 摘干净（呼吸回调逐帧自检
# + setLightPillLyricMode 入口双收口）。
# driver-dex 清单未变。不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v969-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb969-classes /tmp/bb969-dex /tmp/bb969-stubs /tmp/bb969-driver-classes /tmp/bb969-driver-dex && mkdir -p /tmp/bb969-classes /tmp/bb969-dex /tmp/bb969-stubs /tmp/bb969-driver-classes /tmp/bb969-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb969-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb969-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb969-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb969-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb969-driver-classes && $JDK/bin/jar --create --file /tmp/bb969-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb969-driver-dex /tmp/bb969-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb969-classes && $JDK/bin/jar --create --file /tmp/bb969-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb969-dex /tmp/bb969-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb969-apktool && cp -r $APKTOOL_DIR /tmp/bb969-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 969/' /tmp/bb969-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb969-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb969-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb969-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb969-base.apk")
zo = zipfile.ZipFile("/tmp/bb969-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb969-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb969-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb969-unsigned.apk /tmp/bb969-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb969-signed.apk /tmp/bb969-aligned.apk
$BT/apksigner verify --verbose /tmp/bb969-signed.apk
cp /tmp/bb969-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
