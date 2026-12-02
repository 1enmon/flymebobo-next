#!/bin/bash
# v947 / 2.5.6（只出测试包、不上线）：基线=
# v946 工作树（内容=v946 全部 + 本条）。wei
# 最终定版（原话：「先把命令交给 ai 分析，
# 然后下达；ai 分析不出来就交还给用户——这
# 才是最终效果」）：选应用/翻译两段提示词的
# 候选口径收紧并写明——能拿主意就必须拿主
# 意，能判断出最合适的一个（给了标准、表示
# 随便、或常理明显最优）就只回单个直接执
# 行；只有确实分析不出来、真分不出高下时才
# 回多候选交还用户待选，多候选是「分析不出
# 来」的出口、不是默认形态。其余不变。其下
# 为 v946/v945 沿革说明——
# v946：基线 v945 工作树（内容=v945+本条）。真机
# 案例追加：用户给了挑选标准（「哪个便宜下
# 那个」）仍落待选——NS 侧选应用/翻译两段提
# 示词与「表示随便只回单个」并列再扩一条：
# 给出挑选标准（更便宜/更快/评分高/最近等）
# 时也只回最符合标准的一个候选；组装段要求
# 把标准写进给机器人的任务文本、让标准在应
# 用内执行。其下为 v945 原说明——
# 去掉 v944 的本地「随意」词表
# （wei 指出：那又是本地识别，与「两边都过
# AI」定版相拧）。DispatchActivity 删除
# CASUAL_WORDS/casualFirstCandidate 与两个
# 候选分流点的本地触发；「用户是否不在乎」
# 改由模型在产出候选的那次调用里自判——NS
# 侧 dispatchModelTranslate 与
# dispatchModelPickApp 两段提示词各加口
# 径：用户明确表示随便/都行/无所谓时只回
# 最合适的一个候选并标 userCasual=true，
# 没表示才可回多个。候选数=1 自动走、≥2
# 待选的既有分流不变；userCasual 随分诊回
# 复（extra→pending→任务 autoPick 字段）
# 带回，仅在单候选自动执行时出注记行「已
# 自动选了 X」。其余一律不动。不
# commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v947-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb947-classes /tmp/bb947-dex /tmp/bb947-stubs /tmp/bb947-driver-classes /tmp/bb947-driver-dex && mkdir -p /tmp/bb947-classes /tmp/bb947-dex /tmp/bb947-stubs /tmp/bb947-driver-classes /tmp/bb947-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb947-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb947-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb947-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb947-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb947-driver-classes && $JDK/bin/jar --create --file /tmp/bb947-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb947-driver-dex /tmp/bb947-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb947-classes && $JDK/bin/jar --create --file /tmp/bb947-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb947-dex /tmp/bb947-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb947-apktool && cp -r $APKTOOL_DIR /tmp/bb947-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 947/' /tmp/bb947-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb947-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb947-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb947-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb947-base.apk")
zo = zipfile.ZipFile("/tmp/bb947-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb947-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb947-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb947-unsigned.apk /tmp/bb947-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb947-signed.apk /tmp/bb947-aligned.apk
$BT/apksigner verify --verbose /tmp/bb947-signed.apk
cp /tmp/bb947-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
