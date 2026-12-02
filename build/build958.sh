#!/bin/bash
# v958 / 2.5.6（只出测试包、不上线）：基线=
# v957 工作树。改动：修生产借道（AicyBorrow
# 文本链）在超级 Aicy 更新后断链——根因是
# Aicy 侧三处定位全认旧混淆类名（routing.k
# 构造钩截客户端 / d7.b0 合成构造拼消息 /
# 客户端方法 a + Flow 方法 b 直调收流），类名
# 重洗后全落空、clients 恒空、NS 每次 15 秒
# 超时回退付费（症状：摘要来源标翻付费、系统
# AI 通道灯红）。修法（只动 AicyBorrow.java
# 一个文件）：Aicy 侧定位/构造/收流整体迁到
# 已在现行超级 Aicy 上验通的机器上——客户端
# 捕获走绑定物化钩+绑定表+路由器三条结构腿
# （fn 按 ModelFunction 字段类型认，旧 k 钩降
# 兜底）；请求/消息构造走 AicyVision 同款主
# 构造路径（槽位按参数类型定位，温度显式
# 0.1）+ d7.Z 工厂消息，旧合成 mask 构造降兜
# 底（槽位同样按类型定位，不再写死 6/16）；
# 收流走 AicyVision 同款 StreamDriver 路径
# （同 assets/stream_driver.bin），chunk 读
# 法保留老口径（a 正文/b 思考/h·i·j 模型信
# 息，字段名漂移时退行为挑选）。每个关键锚
# 点 miss 打 BORROW anchor miss 自报行并回
# err 走既有付费回退，绝不崩 Aicy 进程。借
# 道语义一字未动：广播协议、温度 0.1、v809
# direct ask、NS 侧 15 秒腿与回退逻辑全不
# 碰；换供血/借识图/机器人工具/换大脑零改
# 动（git diff 可验）。不 commit/push。其下
# 为 v957 沿革说明（见 build957.sh）——
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v958-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb958-classes /tmp/bb958-dex /tmp/bb958-stubs /tmp/bb958-driver-classes /tmp/bb958-driver-dex && mkdir -p /tmp/bb958-classes /tmp/bb958-dex /tmp/bb958-stubs /tmp/bb958-driver-classes /tmp/bb958-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb958-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb958-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb958-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb958-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb958-driver-classes && $JDK/bin/jar --create --file /tmp/bb958-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb958-driver-dex /tmp/bb958-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb958-classes && $JDK/bin/jar --create --file /tmp/bb958-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb958-dex /tmp/bb958-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb958-apktool && cp -r $APKTOOL_DIR /tmp/bb958-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 958/' /tmp/bb958-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb958-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb958-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb958-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb958-base.apk")
zo = zipfile.ZipFile("/tmp/bb958-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb958-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb958-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb958-unsigned.apk /tmp/bb958-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb958-signed.apk /tmp/bb958-aligned.apk
$BT/apksigner verify --verbose /tmp/bb958-signed.apk
cp /tmp/bb958-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
