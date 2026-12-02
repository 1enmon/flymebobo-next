#!/bin/bash
# v934 / 2.5.6（只出测试包、不上线）：基线=
# v933 工作树。v933 后换供血已通、身份句首句
# 替换也生效（真机 dump swap-last-request.json
# 实锤首句已换、model 已改写），但新对话问
# 「你是什么模型」仍自称 Flyme 助手——dump
# 全文查明：同一份 system prompt 后段「身份
# 保密」节还有两条硬规矩在命令它（① 你只能
# 以"Flyme AIOS 手机智能助手"身份回应 ② 对
# "你是什么模型"等问题统一回答"我是 Flyme
# AIOS 手机智能助手，很高兴为你服务…"）。
# 修法只动 SwapCore 清洗器的 identity 替换
# 段（与首句替换同门同开关、两模式都适用）：
# 替换首句的同时按特征子串（身份回应 / 统一
# 回答，不整行等值匹配）定位两条硬规矩、整
# 行换成与首句同口径的中性表述（Key=如实回
# 答当前实际运行的模型是 <配置模型名>；免费
# =如实回答当前实际运行的是 DeepSeek 模
# 型），计数并进 identity 日志行（+rules=
# n），不足 2 条另打 rules MISS 行、不硬造。
# 其余清洗/分叉/翻转/ToolFix 一字未动。
# 不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v934-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb934-classes /tmp/bb934-dex /tmp/bb934-stubs /tmp/bb934-driver-classes /tmp/bb934-driver-dex && mkdir -p /tmp/bb934-classes /tmp/bb934-dex /tmp/bb934-stubs /tmp/bb934-driver-classes /tmp/bb934-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb934-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb934-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb934-classes $SRC/com/chenan/flymebobo/*.java

# 1b. StreamDriver（借识图收流驱动）：照探针
# driver-src 做法——单独编译+单独 dex，运行期
# 以 dex 字节定义进 Aicy 宿主 classloader（其
# 父加载器解析宿主的 kotlin 运行时）。kotlin-
# stdlib 只作编译期符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb934-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java
cd /tmp/bb934-driver-classes && $JDK/bin/jar --create --file /tmp/bb934-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb934-driver-dex /tmp/bb934-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb934-classes && $JDK/bin/jar --create --file /tmp/bb934-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb934-dex /tmp/bb934-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb934-apktool && cp -r $APKTOOL_DIR /tmp/bb934-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 934/' /tmp/bb934-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb934-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb934-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb934-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb934-base.apk")
zo = zipfile.ZipFile("/tmp/bb934-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb934-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb934-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb934-unsigned.apk /tmp/bb934-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb934-signed.apk /tmp/bb934-aligned.apk
$BT/apksigner verify --verbose /tmp/bb934-signed.apk
cp /tmp/bb934-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
