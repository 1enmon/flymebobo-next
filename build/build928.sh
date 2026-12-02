#!/bin/bash
# v928 / 2.5.6（wei 2026-12-02 定，探针 v0.35 验通
# 后移植，只出测试包、不上线）：两件——
# ① Agent 换供血：探针 Swap2 移植进 Aicy 侧
# （AgentSwap/SwapCore/ToolFix/AgentSwapConfig/
# SwapLog）——AGENT_CHAT 按模式分叉（自带 Key：
# 分身客户端+序列化清洗+ToolFix+身份句；免费：
# caller 翻 QUICKPASS_SUMMARY 原路直发+身份句
# 认内容替换），借道与未知来源透传、与模块自家
# 借道共存互不干扰；设置在 Ai 卡「AI 通道」组内
# 新增「Agent 供血」小节（开关 agentSwap 默认关
# + 模式 agentSwapMode 默认 free，Key/接口/模型
# 复用自带 Key 卡字段），配置由 NS 经 SWAPCFG
# 广播整包推送、Aicy 装好发 SWAPREQ 索取。
# ② 借识图：手动图片识别链双通道化——先借
# Aicy 多模态（VISION_ANALYZE，AicyVision +
# StreamDriver dex 字节 asset 收流），25 秒硬
# 超时，失败/超时回退现行 BYOK 视觉链（v927
# 行为原样）；提问词沿用模块图片链同一套
# （system 只输出 JSON + imagePromptSkeleton
# + 手动识别提示词）。不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v928-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb928-classes /tmp/bb928-dex /tmp/bb928-stubs /tmp/bb928-driver-classes /tmp/bb928-driver-dex && mkdir -p /tmp/bb928-classes /tmp/bb928-dex /tmp/bb928-stubs /tmp/bb928-driver-classes /tmp/bb928-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb928-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb928-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb928-classes $SRC/com/chenan/flymebobo/*.java

# 1b. StreamDriver（借识图收流驱动）：照探针
# driver-src 做法——单独编译+单独 dex，运行期
# 以 dex 字节定义进 Aicy 宿主 classloader（其
# 父加载器解析宿主的 kotlin 运行时）。kotlin-
# stdlib 只作编译期符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb928-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java
cd /tmp/bb928-driver-classes && $JDK/bin/jar --create --file /tmp/bb928-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb928-driver-dex /tmp/bb928-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb928-classes && $JDK/bin/jar --create --file /tmp/bb928-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb928-dex /tmp/bb928-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb928-apktool && cp -r $APKTOOL_DIR /tmp/bb928-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 928/' /tmp/bb928-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb928-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb928-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb928-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb928-base.apk")
zo = zipfile.ZipFile("/tmp/bb928-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb928-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb928-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb928-unsigned.apk /tmp/bb928-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb928-signed.apk /tmp/bb928-aligned.apk
$BT/apksigner verify --verbose /tmp/bb928-signed.apk
cp /tmp/bb928-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
