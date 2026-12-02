#!/bin/bash
# v959 / 2.5.6（只出测试包、不上线）：基线=
# v958 工作树。改动两件：① 修 v958 借道最后
# 一处断点（只动 AicyBorrow.java）：真机日志
# 28 实锤 v958 锚点全命中（route/请求类/
# caller/主构造/stream method/flow shape 全
# ok），只断收流 setup——新写的收流代码向驱
# 动类反射找无参 getEmit，与驱动真实 API 对
# 不上（NoSuchMethodException；同日志借识图
# 用同一 stream_driver.bin 收流正常）。本版
# 把收流整段（FlowShape/resolveFlowShape/
# findEmit/CollectorHandler/CompletionHandler
# /streamCollect）换成与 AicyVision 逐字同款
# 的驱动交互：驱动=单参构造 StreamDriver
# (Continuation)+公开字段 flow/collector/
# collectMethod，emit 长在 FlowCollector 接
# 口上由 collector 代理按 emitM 认口喂 sink
# 并回 Unit；setup 失败自报行写明所查类名+
# 方法名+签名（BORROW 前缀）。v958 其余部分
# 一字未动。② MainActivity「Agent 供血」小
# 节文案统一（只改字符串不动逻辑）：两组模
# 式 chips 一律「免费/自带 Key」（机器人换
# 供血 paid chip 原显示「自费」，内部 mode
# 值 free/paid 不动）；两条模式说明统一句式
# 「免费：……。自带 Key：……。」；两行开关
# 说明尾句统一「需先开启上面的换供血。」，
# 任务机器人换供血行删通道描述只留「让任务
# 机器人逐步决策改走下方选的通道。」；两个
# 模式行标题统一为「供血模式」（机器人那行
# 原「换供血模式」，搜索索引条目同步改名，
# 索引是 List 追加、同名无碍、各自指向本节
# 对应盒）；MainActivity 内「自费」清零（面
# 板来源标的「付费」是另一概念，不动）。不
# commit/push。其下为 v958 沿革说明（见
# build958.sh）——
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v959-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb959-classes /tmp/bb959-dex /tmp/bb959-stubs /tmp/bb959-driver-classes /tmp/bb959-driver-dex && mkdir -p /tmp/bb959-classes /tmp/bb959-dex /tmp/bb959-stubs /tmp/bb959-driver-classes /tmp/bb959-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb959-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb959-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb959-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb959-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb959-driver-classes && $JDK/bin/jar --create --file /tmp/bb959-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb959-driver-dex /tmp/bb959-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb959-classes && $JDK/bin/jar --create --file /tmp/bb959-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb959-dex /tmp/bb959-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb959-apktool && cp -r $APKTOOL_DIR /tmp/bb959-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 959/' /tmp/bb959-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb959-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb959-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb959-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb959-base.apk")
zo = zipfile.ZipFile("/tmp/bb959-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb959-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb959-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb959-unsigned.apk /tmp/bb959-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb959-signed.apk /tmp/bb959-aligned.apk
$BT/apksigner verify --verbose /tmp/bb959-signed.apk
cp /tmp/bb959-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
