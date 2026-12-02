#!/bin/bash
# v957 / 2.5.6（只出测试包、不上线）：基线=
# v956 工作树。改动：修「多任务（最近任务）界
# 面左右滑切卡被呼出带抢手势」回归（wei 录像
# 实锤，v956 装后约 01:19 发现、重启恢复）。
# 审计定根因=概览让位两个洞（非窗口残留，与
# 2026-11-26 那次同症状事故区分）：洞 A 让位
# 看门狗 5 秒到期无条件 restoreOverviewDown
# 把呼出带/呼吸灯挂回，本机启动器只报 shown
# 从不报 hidden，wei 在多任务停留超 5 秒后滑
# 动，细边 BandSwipeMonitor 在判定区内 pilfer
# 抢走整串手势（卡片露一条缝弹回），summon
# 又被 lightShellDown 挡下画面无反应；洞 B
# showLightSwipeZone 守卫不查 lightShellDown，
# 面板开着进多任务时 dismissLightPanel 结尾
# 无条件调它、把刚撤的带又武装/挂回，宿主门
# gateOpen 同样不查。修法（全在
# BubbleWindow.java）：①showLightSwipeZone
# 守卫加 lightShellDown（让位期间不挂带不武
# 装，面板尾巴同被挡）；②看门狗到期改「保持
# 让位+打 Light overview watchdog hold 日志
# +重新武装」，恢复全走信号路（hidden/
# shelltop/reload 已有 + 新增新通知到达
# reason=notif、息屏亮屏切换 reason=screenoff/
# screenon/present，均经 restoreOverviewDown
# 统一出口并打 Light overview up 日志）；
# ③gateOpen 加 !lightShellDown 双保险；
# ④四处旧式「catch 吞异常后无条件扔句柄/翻标
# 志」摘窗改 removeOverlayView 纪律（成功才
# 清、失败打 Overlay remove FAIL 并保留待重
# 试）：hideLightDot / hideLightSwipeZone /
# dismissLightCodeStage / dismissManualCard。
# 红线未动：让位设计本身、呼出带判定几何
# （40dp/18dp 定版）、其余功能。不 commit/
# push。其下为 v956 沿革说明（见 build956.sh）——
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v957-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb957-classes /tmp/bb957-dex /tmp/bb957-stubs /tmp/bb957-driver-classes /tmp/bb957-driver-dex && mkdir -p /tmp/bb957-classes /tmp/bb957-dex /tmp/bb957-stubs /tmp/bb957-driver-classes /tmp/bb957-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb957-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb957-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb957-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb957-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb957-driver-classes && $JDK/bin/jar --create --file /tmp/bb957-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb957-driver-dex /tmp/bb957-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb957-classes && $JDK/bin/jar --create --file /tmp/bb957-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb957-dex /tmp/bb957-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb957-apktool && cp -r $APKTOOL_DIR /tmp/bb957-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 957/' /tmp/bb957-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb957-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb957-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb957-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb957-base.apk")
zo = zipfile.ZipFile("/tmp/bb957-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb957-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb957-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb957-unsigned.apk /tmp/bb957-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb957-signed.apk /tmp/bb957-aligned.apk
$BT/apksigner verify --verbose /tmp/bb957-signed.apk
cp /tmp/bb957-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
