#!/bin/bash
# v977 / 2.5.6（只出测试包、不上线）：基线=v976 工作树
# （含 v960 供血灯 + v961 自用 99h + v962 识图结构定位
# + v963 审计修复 + v964 识图失败便签 + v965 类路线 +
# v966 克隆供体换芯 + v967 RobotTool 形状解析 U +
# v968 识字取字多腿 + v969 流转/呼吸周期/歌词渐变 +
# v970 歌词流光边框/呼吸灯变色 + v971 天气链逐腿兜底 +
# v972 小节改名「超级Aicy供血」+ v973 首开关改名
# 「超级Aicy换供血」+ v974 大类头「超级Aicy」折叠层 +
# v975 更新后自动收尾 AutoSetup + v976 天气名字解析
# 链/街区级标签，全部原样保留）。
# ⚠ 本包仍含 v961 自用 99h（QQFreeMode TARGET 99h /
# MAX_ATTEMPTS 350 只进 wei 自用线，正式提交/发版前须按
# build/qqfree-99h-selfuse.patch 剥离）。
# 本版新功能（wei 定）：天气加「自定义接口」——正式包
# 默认天气接口恒为 Open-Meteo（免费无 Key），自定义是
# 用户自己在设置里选了才生效：设置页早报卡天气位置同
# 组新增「天气接口」二选 chips（Open-Meteo（默认）/
# 自定义），选自定义展开完整接口地址输入框（可带用户
# 自己的 Token、可用 {lat}/{lon} 占位符、顺序用户自
# 己排，示例给彩云形态）。地址整串走 AiKey 加密存
# flymebobo_morning 的 wxApiUrl（不进日志——只打长
# 度；不进 ConfigBackup 导出——组装剥键+自检键名/密
# 文双扫+导入剥键）；接口选择 wxSrc 外科同步镜像
# f.wxSrc（地址本身绝不进镜像）。拉取侧坐标链复用
# v976：定完坐标先走自定义（响应按形状认格式——
# result.realtime 走彩云解析 skycon 全表映射、
# current/daily 走 Open-Meteo 解析），自定义任何失
# 败打 Weather custom fail 后回退内置 Open-Meteo，
# 用户无感。weather_live.txt 尾字段（下标 7）加数据
# 源标记，SystemUI 侧核对标记与当前设置，切源后不吃
# 旧源缓存（下标 0..6 不动）。出厂默认常量
# WX_SRC_BUILTIN/WX_URL_BUILTIN 正式包恒为
# openmeteo/空串；wei 自用包另走 build977-selfuse.sh
# （构建时对源码副本打 build/caiyun-selfuse.patch
# 填他自己的彩云地址，主树与正式包永不带真值）。
# driver-dex 清单未变。不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v977-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb977-classes /tmp/bb977-dex /tmp/bb977-stubs /tmp/bb977-driver-classes /tmp/bb977-driver-dex && mkdir -p /tmp/bb977-classes /tmp/bb977-dex /tmp/bb977-stubs /tmp/bb977-driver-classes /tmp/bb977-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb977-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb977-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb977-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb977-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb977-driver-classes && $JDK/bin/jar --create --file /tmp/bb977-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb977-driver-dex /tmp/bb977-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb977-classes && $JDK/bin/jar --create --file /tmp/bb977-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb977-dex /tmp/bb977-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb977-apktool && cp -r $APKTOOL_DIR /tmp/bb977-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 977/' /tmp/bb977-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb977-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb977-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb977-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb977-base.apk")
zo = zipfile.ZipFile("/tmp/bb977-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb977-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb977-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb977-unsigned.apk /tmp/bb977-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb977-signed.apk /tmp/bb977-aligned.apk
$BT/apksigner verify --verbose /tmp/bb977-signed.apk
cp /tmp/bb977-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
