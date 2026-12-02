#!/bin/bash
# v981 / 2.5.6（只出测试包、不上线）：基线=v980 工作树。
# 本版两修（只动 InfoWxBgView + BubbleWindow 组装注释）：
# ① 高度回归修复——v980 背景层是普通 View、未重写
#    onMeasure，AT_MOST 默认返回可用空间全高，以
#    MATCH_PARENT 高进 WRAP_CONTENT 根 FrameLayout
#    后首遍测量就把根容器（连卡）顶到面板全高，摘要
#    槽下留一大片空背景。v981 给 InfoWxBgView 加
#    onMeasure：非 EXACTLY 一律报 0（零参与测量，卡
#    高恒由内容层按 v979 口径定），FrameLayout 定高
#    后二次测量以 EXACTLY 把背景拉到内容实际尺寸铺
#    满整框、一像素不多。开关关时路径与 v979 一致。
# ② 夜空星星真闪——每颗星独立相位（种子 rnd）+ 独立
#    周期（1.5–4.7s），亮度 0.25–1.0 正弦呼吸、各自
#    明暗不同步（v980 是同周期仅错相位、幅度窄，看
#    着不闪）。动画起停/帧率口径不变，白天无星不受
#    影响。v980 其余行为（状态映射、文字白色系、开关
#    infoWxBg）一律不动。
# ---- 以下为 v980 脚本头原文（基线沿革） ----
# v980 / 2.5.6（只出测试包、不上线）：基线=v979 工作树
# （含 v960 供血灯 + v961 自用 99h + v962 识图结构定位
# + v963 审计修复 + v964 识图失败便签 + v965 类路线 +
# v966 克隆供体换芯 + v967 RobotTool 形状解析 U +
# v968 识字取字多腿 + v969 流转/呼吸周期/歌词渐变 +
# v970 歌词流光边框/呼吸灯变色 + v971 天气链逐腿兜底 +
# v972 小节改名「超级Aicy供血」+ v973 首开关改名
# 「超级Aicy换供血」+ v974 大类头「超级Aicy」折叠层 +
# v975 更新后自动收尾 AutoSetup + v976 天气名字解析
# 链/街区级标签 + v977 天气自定义接口 + v978 天气地名
# 行单行跑马灯 + v979 天气列定界修时钟折行，全部保留）。
# ⚠ 本包仍含 v961 自用 99h（QQFreeMode TARGET 99h /
# MAX_ATTEMPTS 350 只进 wei 自用线，正式提交/发版前须按
# build/qqfree-99h-selfuse.patch 剥离）；v977 彩云预置只
# 进自用包（build980-selfuse.sh），本正式包不带。
# 本版改动（wei 预览定版）：信息卡整框实时天气背景——
# 新增 InfoWxBgView 自绘层垫在信息卡整个框底层（含摘
# 要槽），按天气状况（晴/多云/阴/雨/雪/雾霾，WMO 代码
# 映射、彩云经 skyconCode 归一，缺代码按状况文字兜底、
# 再缺归多云）+ 昼夜（天气自带日出日落优先、无则
# 6:00–18:30 粗判）自动切状态，渐变底 + 阳光晕/云/雨
# 丝/雪/星月轻动画（40ms 一帧、attach 启 detach 停）；
# 背景不透明度跟随信息卡透明度滑杆；开启时卡内文字
# 切白色系 + 淡阴影、温度亮琥珀、槽衬白微透。布局维持
# A 款（v979 钉死的列宽关系一字未动）。开关「实时天气
# 背景」键 infoWxBg 默认开（设置 › 面板卡片 › 信息卡
# 组），走 SettingsStore 镜像 + FEATURE_TOGGLE 通道，
# 渲染侧 FeatureFlags.infoWxBg。天气代码/日出日落经
# NS 广播 extras（code/sr/ss）与 weather_live 尾字段
# 8/9/10 送达 SystemUI；Open-Meteo 请求补 sunrise,
# sunset，彩云 daily.sunrise/sunset 一并解析。
# driver-dex 清单未变。不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v981-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb981-classes /tmp/bb981-dex /tmp/bb981-stubs /tmp/bb981-driver-classes /tmp/bb981-driver-dex && mkdir -p /tmp/bb981-classes /tmp/bb981-dex /tmp/bb981-stubs /tmp/bb981-driver-classes /tmp/bb981-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb981-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb981-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb981-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb981-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb981-driver-classes && $JDK/bin/jar --create --file /tmp/bb981-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb981-driver-dex /tmp/bb981-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb981-classes && $JDK/bin/jar --create --file /tmp/bb981-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb981-dex /tmp/bb981-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb981-apktool && cp -r $APKTOOL_DIR /tmp/bb981-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 981/' /tmp/bb981-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb981-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb981-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb981-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb981-base.apk")
zo = zipfile.ZipFile("/tmp/bb981-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb981-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb981-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb981-unsigned.apk /tmp/bb981-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb981-signed.apk /tmp/bb981-aligned.apk
$BT/apksigner verify --verbose /tmp/bb981-signed.apk
cp /tmp/bb981-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
