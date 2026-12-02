#!/bin/bash
# v962 / 2.5.6（只出测试包、不上线）：
# 基线=v961 工作树（v960 供血灯 + v961 自用 99h 原样保留，
# 脚本头沿革见 build961.sh；⚠ 本包仍含 v961 自用 99h——
# QQFreeMode TARGET 99h/MAX_ATTEMPTS 350 只进 wei 自用线，
# 正式提交/发版前须按 build/qqfree-99h-selfuse.patch 剥离）。
# 改动一件：Aicy 更新后借识图（AicyVision）断裂修复。
# 真机证据（wei 2026-12-03 更新 Aicy 后 NS 日志
# BubbleNotify_32）：文字借道完好（多次 ask ok，新类名
# c7.i / c7.b0 / c7.f、client=routing.k），借识图断在
# resolve 第一步——VISION-BORROW FAIL stage=resolve
# classes: ClassNotFoundException: d7.b0（两次），回退
# BYOK 识图、面板标「付费」。根因：AicyVision 写死旧混
# 淆名（d7.b0/d7.C/d7.M/d7.i/d7.Z companion、a7.i/a7.j/
# a7.n），本次更新把模型类包前缀 d7 换 c7，写死即断，
# 与 v958 修 AicyBorrow 前同一病根。
# 修法（照 v958/AicyBorrow 方针，只动 AicyVision.java）：
# 写死名全降末位提示腿，主路改结构解析——请求类走已捕
# 获客户端/raw 客户端的 caller 枚举参数形状（client-
# shape）；消息类走请求类同包 dex package-scan（构造首
# 参枚举含 SYSTEM/USER、次参 String）；媒体 part 类走
# 同包构造形状 (源, String, MediaOrigin)；DataUrl 源类
# 走 @SerialName "data_url" 死字符串锚点（退路：源接口
# 唯一 String 构造实现）；消息工厂改按签名形状在形状认
# 出的 companion 上定位（旧名 d/g 只作并列优先）；路由
# 腿改走路由器 bindings Map 字段（key 按 ModelFunction
# =IMAGE_ANALYSIS 形状认）+ 全部单参方法形状试调，key
# 本身走 dex 扫单例形状 / (ModelFunction, ModelClient-
# Kind) 构造。每个解析点加 VISION-BORROW anchor ok/
# miss 自报行。识图语义一字不动：caller=VISION_
# ANALYZE、binding profile=default-multimodal、data_
# url 内联 base64、25s 超时回退 BYOK、来源标逻辑不动，
# fail-open 保持。不动 AicyBorrow/AgentSwap/QQFreeMode。
# 不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v962-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb962-classes /tmp/bb962-dex /tmp/bb962-stubs /tmp/bb962-driver-classes /tmp/bb962-driver-dex && mkdir -p /tmp/bb962-classes /tmp/bb962-dex /tmp/bb962-stubs /tmp/bb962-driver-classes /tmp/bb962-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb962-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb962-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb962-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb962-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb962-driver-classes && $JDK/bin/jar --create --file /tmp/bb962-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb962-driver-dex /tmp/bb962-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb962-classes && $JDK/bin/jar --create --file /tmp/bb962-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb962-dex /tmp/bb962-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb962-apktool && cp -r $APKTOOL_DIR /tmp/bb962-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 962/' /tmp/bb962-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb962-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb962-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb962-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb962-base.apk")
zo = zipfile.ZipFile("/tmp/bb962-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb962-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb962-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb962-unsigned.apk /tmp/bb962-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb962-signed.apk /tmp/bb962-aligned.apk
$BT/apksigner verify --verbose /tmp/bb962-signed.apk
cp /tmp/bb962-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
