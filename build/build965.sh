#!/bin/bash
# v965 / 2.5.6（只出测试包、不上线）：基线=v964 工作树
# （含 v960 供血灯 + v962 识图结构定位 + v963 审计修复
# + v964 识图失败便签，全部原样保留）。
# ⚠ 本包仍含 v961 自用 99h（QQFreeMode TARGET 99h /
# MAX_ATTEMPTS 350 只进 wei 自用线，正式提交/发版前须按
# build/qqfree-99h-selfuse.patch 剥离）。
# 本版只修一件事：新版 Aicy 下 RobotTool 工具实例创建
# 断裂。真机证据（v964 场 BubbleNotify_39）：注册表结构
# 定位已通（located via candidate ctor capture on f0），
# 但创建全程失败刷屏 58 次——IllegalArgumentException:
# com.flyme.agentos.agent.core.tool.U is not an interface。
# 新版 U 已由接口变成类，Proxy.newProxyInstance 路线死。
# 改法（只改 RobotTool.java）：proxy() 先自报 U 形态
# （ROBOT-TOOL anchor: U form = …），按形态分路——接口
# 走旧 Proxy；具体类按构造（参数少优先、defaultForParam
# 造参）直造、失败退 Unsafe.allocateInstance；抽象类借
# 注册表现成子类实例当供体类（Unsafe 分配、不跑供体构
# 造）。实例化后给目标类层级每个可钩实例方法装身份钩：
# this 是我们的实例才分发到既有 ToolHandler（名字分发
# + v963 签名形状分发，语义未改），供体本尊原样放行。
# 顺带：noteZInstance 留 lastZInstance，poll 里静默重试
# 读 b（新版 Z 懒填 b 时捕获瞬间读不到）。创建连败退
# 避：前 3 次逐条报、第 4 次一条汇总后降频 30s 一试、
# 不再刷屏，成功清零。工具定义/广告/注入/派发/ack 全
# 不动，fail-open 保持。driver-dex 清单未变（未用子类
# 路线——供体路线不需要编译期知道 U 的抽象方法签名）。
# 不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v965-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb965-classes /tmp/bb965-dex /tmp/bb965-stubs /tmp/bb965-driver-classes /tmp/bb965-driver-dex && mkdir -p /tmp/bb965-classes /tmp/bb965-dex /tmp/bb965-stubs /tmp/bb965-driver-classes /tmp/bb965-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb965-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb965-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb965-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb965-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb965-driver-classes && $JDK/bin/jar --create --file /tmp/bb965-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb965-driver-dex /tmp/bb965-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb965-classes && $JDK/bin/jar --create --file /tmp/bb965-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb965-dex /tmp/bb965-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb965-apktool && cp -r $APKTOOL_DIR /tmp/bb965-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 965/' /tmp/bb965-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb965-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb965-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb965-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb965-base.apk")
zo = zipfile.ZipFile("/tmp/bb965-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb965-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb965-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb965-unsigned.apk /tmp/bb965-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb965-signed.apk /tmp/bb965-aligned.apk
$BT/apksigner verify --verbose /tmp/bb965-signed.apk
cp /tmp/bb965-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
