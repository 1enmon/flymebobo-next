#!/bin/bash
# v975 / 2.5.6（只出测试包、不上线）：基线=v974 工作树
# （含 v960 供血灯 + v961 自用 99h + v962 识图结构定位
# + v963 审计修复 + v964 识图失败便签 + v965 类路线 +
# v966 克隆供体换芯 + v967 RobotTool 形状解析 U +
# v968 识字取字多腿 + v969 流转/呼吸周期/歌词渐变 +
# v970 歌词流光边框/呼吸灯变色 + v971 天气链逐腿兜底 +
# v972 小节改名「超级Aicy供血」+ v973 首开关改名
# 「超级Aicy换供血」+ v974 大类头「超级Aicy」折叠层，
# 全部原样保留）。
# ⚠ 本包仍含 v961 自用 99h（QQFreeMode TARGET 99h /
# MAX_ATTEMPTS 350 只进 wei 自用线，正式提交/发版前须按
# build/qqfree-99h-selfuse.patch 剥离）。
# 本版新功能（wei 定）：更新后自动收尾，用户什么都不
# 用做——新类 AutoSetup，唯一触发点 NS onListener-
# Connected（开机绑定/更新重绑都走），按 files 目录
# 标记 autosetup_state.txt 比对 versionCode：① 版本
# 变化才跑序列且先写标记防循环：先 SWAPREQ nudging
# 推一次配置（现成推送器整包推 + ack 刷新见证，即
# 「打开一次超级Aicy」那套动作的后台版），再 su 按
# pid 逐个杀 Aicy/任务机器人/sceneengine 三宿主（不
# force-stop），等 5 秒补推一次，最后照 restart-
# SystemUI 的 v354 先例 pkill 重启 SystemUI（失败退
# killall）；同版本（开机口径）只补推一次、不重启宿
# 主。② 全程日志前缀 AutoSetup、逐步 fail-open。
# ③ 作用域提示：SupplyWitness 新增 brainAliveAt（摘
# PredictBrain install/receiver 行）+ brainAlive 判；
# MainActivity 在「任务机器人换供血」行下加红字提示
# 行 robotBrainScopeHint（唯一新增 UI），开关开 + 本
# 会话检测过 + 4 秒窗口过仍无活信号才显示，只提示
# 不拦截。其余文案/层级/键名一概不动。
# driver-dex 清单未变。不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v975-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb975-classes /tmp/bb975-dex /tmp/bb975-stubs /tmp/bb975-driver-classes /tmp/bb975-driver-dex && mkdir -p /tmp/bb975-classes /tmp/bb975-dex /tmp/bb975-stubs /tmp/bb975-driver-classes /tmp/bb975-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb975-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb975-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb975-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb975-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb975-driver-classes && $JDK/bin/jar --create --file /tmp/bb975-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb975-driver-dex /tmp/bb975-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb975-classes && $JDK/bin/jar --create --file /tmp/bb975-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb975-dex /tmp/bb975-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb975-apktool && cp -r $APKTOOL_DIR /tmp/bb975-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 975/' /tmp/bb975-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb975-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb975-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb975-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb975-base.apk")
zo = zipfile.ZipFile("/tmp/bb975-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb975-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb975-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb975-unsigned.apk /tmp/bb975-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb975-signed.apk /tmp/bb975-aligned.apk
$BT/apksigner verify --verbose /tmp/bb975-signed.apk
cp /tmp/bb975-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
