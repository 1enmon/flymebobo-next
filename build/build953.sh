#!/bin/bash
# v953 / 2.5.6（只出测试包、不上线）：基线=
# v952 工作树（内容=v952 全部 + 本条）。唯一
# 改动：修 agentSwap 镜像与设置 UI 不一致
# （真机 2026-12-02 23:49 起镜像 f.agentSwap
# 被翻成 off 长期不回，探针以镜像为门控事实
# 源，机器人工具被摘、广告全跳过；而 UI 显
# 示开）。病因：镜像只由 SettingsStore.saveAll
# 全量重写，值取写者进程的 prefs 内存快照
# （缺键快照恒写 false），且拨开关的链路里
# 没有任何一环回写镜像；UI 侧 agentSwap 又
# 不在 FEATURES 表/defaultFor 特判里，缺键
# 时落默认 true 假开——两边默认值不对齐。
# 修法四件：① SettingsStore 新增
# syncAgentSwapMirror 外科同步（只改镜像的
# f.agentSwap/f.agentSwapMode 两行，其余行
# 原样，走 saveAll 同一单线程执行器串行、
# temp+rename 原子写、主位置 su 兜底）；
# ② App 拨 agentSwap/agentSwapMode 后以刚
# commit 的活值同步（src=app）；③ NS 收到
# FEATURE_TOGGLE 后以广播活值同步（两份接
# 收器同口径，src=ns-toggle），紧挨既有
# pushAgentSwapConfig（v932 活值路径不动）；
# ④ buildContent 保底段硬化：写者 prefs 缺
# 两键时保留镜像现值而非钉死默认（agentSwap
# Mode 改由保底段统一写、泛写循环跳过），
# MainActivity.defaultFor 给 agentSwap 补默
# 认关特判（对齐 v928 定版）。v923 的
# saveAll 异步化只抽了执行器获取函数、语义
# 不变。不 commit/push。其下为 v952 沿革
# 说明——
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v953-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb953-classes /tmp/bb953-dex /tmp/bb953-stubs /tmp/bb953-driver-classes /tmp/bb953-driver-dex && mkdir -p /tmp/bb953-classes /tmp/bb953-dex /tmp/bb953-stubs /tmp/bb953-driver-classes /tmp/bb953-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb953-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb953-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb953-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb953-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb953-driver-classes && $JDK/bin/jar --create --file /tmp/bb953-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb953-driver-dex /tmp/bb953-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb953-classes && $JDK/bin/jar --create --file /tmp/bb953-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb953-dex /tmp/bb953-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb953-apktool && cp -r $APKTOOL_DIR /tmp/bb953-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 953/' /tmp/bb953-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb953-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb953-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb953-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb953-base.apk")
zo = zipfile.ZipFile("/tmp/bb953-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb953-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb953-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb953-unsigned.apk /tmp/bb953-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb953-signed.apk /tmp/bb953-aligned.apk
$BT/apksigner verify --verbose /tmp/bb953-signed.apk
cp /tmp/bb953-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
