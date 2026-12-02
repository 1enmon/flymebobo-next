#!/bin/bash
# v963 / 2.5.6（只出测试包、不上线）：基线=v962 工作树。
# ⚠ 本包仍含 v961 自用 99h（QQFreeMode TARGET 99h /
# MAX_ATTEMPTS 350 只进 wei 自用线，正式提交/发版前须按
# build/qqfree-99h-selfuse.patch 剥离）。
# 本版 = 混淆名全树审计（wei：「再看看还有其他地方没有」）
# 的修复包。真机证据（BubbleNotify_35，更新 Aicy 后
# 03:05-03:07）：RobotTool 注册表 routes 1-3 全程 miss、
# Z 构造捕获整场未触发。定性：Z 没改名（本名照常加载、
# 构造钩装上）、注册表没挪位——变的是生命周期：旧版宿主
# 启动后 ~0.5s 即建 Z 实例（每场 watch armed -> registered
# 75->76），新版纯对话会话宿主懒建 Z、全程不建；且 routes
# 1-3 依赖的静态字段 Z 从来没有（静态表转储零字段行），
# 三路在所有版本恒 miss，route 4 一直是唯一活路。
# 修复（全部加性、fail-open、语义不变；旧名一律保留为
# 提示腿）：(1) RobotTool 注册表：readB 加 Map 字段扫描
# 兜底（防字段 b 漂移）；dex 扫 tool 包 Map 字段类作结构
# 候选、钩构造按注册表形验收（防 Z 改名）；Z 加载失败时
# 候选类上跑静态结构路线；routes 全 miss 时补装结构捕获
# + 一次性懒建说明自报。(2) RobotTool U/c0：U 改注册表
# 值接口形状兜底解析；c0 改执行返回类型/U 的 Map 参方法
# 返回类型兜底；ToolHandler 加签名形状分发兜底（防 U 方
# 法名 b/c/i 漂移）；verifyC0/unsafeC0 加字段类型形状兜
# 底。(3) AiBarButtonHook：菜单点击栈发现放宽到
# onCreateActionMode 栈帧（真回调 K0.a 不在 picker 包
# 下、旧前缀门漏掉）；图片菜单 j 类加 (int,
# ImageMenuLayout) 构造形状 dex 扫兜底；识屏 Fragment
# A0 认人加形状验收（picker 包 + Fragment 子类 + 无参
# Bitmap 方法）、取图方法 y 加形状兜底。(4) PredictBrain：
# Gson 解析钩去掉方法名 n 过滤、只靠 (String,Class) 签
# 名 + D0./action_type 内容双门（自报非 n 命中）。
# 审计判定安全的未动：AicyBorrow/AicyVision（v958/v962
# 已结构化、自报齐、真机验通）、AgentSwap/SwapCore（名
# 字腿均有 this$0/形状兜底）、RobotDispatch（可读源码
# 名 + 五路形状）、OcrDirectProbe（可读名 + toString 兜
# 底）、driver-src（无宿主名字面量）。不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v963-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb963-classes /tmp/bb963-dex /tmp/bb963-stubs /tmp/bb963-driver-classes /tmp/bb963-driver-dex && mkdir -p /tmp/bb963-classes /tmp/bb963-dex /tmp/bb963-stubs /tmp/bb963-driver-classes /tmp/bb963-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb963-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb963-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb963-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb963-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb963-driver-classes && $JDK/bin/jar --create --file /tmp/bb963-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb963-driver-dex /tmp/bb963-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb963-classes && $JDK/bin/jar --create --file /tmp/bb963-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb963-dex /tmp/bb963-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb963-apktool && cp -r $APKTOOL_DIR /tmp/bb963-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 963/' /tmp/bb963-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb963-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb963-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb963-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb963-base.apk")
zo = zipfile.ZipFile("/tmp/bb963-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb963-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb963-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb963-unsigned.apk /tmp/bb963-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb963-signed.apk /tmp/bb963-aligned.apk
$BT/apksigner verify --verbose /tmp/bb963-signed.apk
cp /tmp/bb963-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
