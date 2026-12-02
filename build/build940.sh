#!/bin/bash
# v940 / 2.5.6（只出测试包、不上线）：基线=
# v939 工作树。只修一处：ToolBridge 的 suspend
# 驱动调用约定写错——v939 按不存在的静态工厂
# create(Object, Method, Object[], Object) +
# resume(Object) 找 CallDriver 的方法，真机
# 回执「工具执行方法未命中: NoSuchMethod
# Exception: com.kai.probe.driver.CallDriver
# .create[...]」，派「打开手电筒」执行落败。
# 实查 driver-src：CallDriver 是 Function2 挂
# 起 lambda，只有实例 create(Object,
# Continuation)，靠构造器 (Continuation) 建模
# 板、反射写字段 target/method/args、
# IntrinsicsKt.createCoroutineUnintercepted
# 造机、resumeWith(Unit) 启动（探针 AgentBg
# .callSuspend 与模块内 AicyVision 驱动
# StreamDriver 均为此约定）。
# 本版：callSuspend 按真实约定重写（模板实例
# + 字段 + createCoroutineUnintercepted +
# 守护线程 resumeWith + ToolCompletion 代理
# 收口，失败提取走 AgentSwapConfig
# .resultException）；loadCallDriverClass 主
# 路线仍用 bin 里真实类名 com.kai.probe
# .driver.CallDriver 并加形状校验（构造器
# (Continuation) + 公有字段 target/method/
# args），按名找不到时解析 dex 类表按简单名
# CallDriver + 形状扫描兜底，命中打行写明实
# 际类名。其余逻辑（分诊/匹配/ToolBridge 注
# 册表与执行面）一字未动。不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v940-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb940-classes /tmp/bb940-dex /tmp/bb940-stubs /tmp/bb940-driver-classes /tmp/bb940-driver-dex && mkdir -p /tmp/bb940-classes /tmp/bb940-dex /tmp/bb940-stubs /tmp/bb940-driver-classes /tmp/bb940-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb940-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb940-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb940-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb940-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb940-driver-classes && $JDK/bin/jar --create --file /tmp/bb940-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb940-driver-dex /tmp/bb940-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb940-classes && $JDK/bin/jar --create --file /tmp/bb940-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb940-dex /tmp/bb940-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb940-apktool && cp -r $APKTOOL_DIR /tmp/bb940-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 940/' /tmp/bb940-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb940-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb940-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb940-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb940-base.apk")
zo = zipfile.ZipFile("/tmp/bb940-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb940-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb940-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb940-unsigned.apk /tmp/bb940-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb940-signed.apk /tmp/bb940-aligned.apk
$BT/apksigner verify --verbose /tmp/bb940-signed.apk
cp /tmp/bb940-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
