#!/bin/bash
# v939 / 2.5.6（只出测试包、不上线）：基线=
# v938 工作树。派活 AI 腿换真执行（wei 定版
# 架构）：探针 v0.49–v0.52 实锤的「工具直调」
# 接进模块，替掉 v930 的剪贴板递送。
# ① Aicy 进程侧新类 ToolBridge（与 AgentSwap
# 并列装）：移植探针注册表自定位四路线 +
# population watch；收广播 AICY_TOOL_CALL
# {taskId, tool, argsJson} -> 注册表取对象 ->
# 工具接口 U.b(null, argsMap)（suspend 走
# CallDriver，本版起 stream_driver.bin 同时
# 编 StreamDriver+CallDriver 两个驱动类）->
# 回广播 AICY_TOOL_RESULT {taskId, ok=c0.a,
# text=c0.b}；注册表未灌满回「工具未就绪」；
# 执行受 agentDispatch 开关约束（镜像文件通
# 道，SettingsStore 加显式保底行）。
# ② 脑只干分诊（wei 定版）：模型不选工具、
# 不填参数。分诊判 ai 后，工具与参数由 NS 侧
# 本地匹配器按工具目录确定性组装：asset
# tool_catalog.txt（75 条，build/
# gen_tool_catalog.py 从 TOOL-CATALOG.md 生
# 成）+ 参数模板（枚举词表/数值正则/字符串
# 片段）+ 描述关键词打分兜底；匹配不到按指
# 令形态分 chat（纯聊天回落剪贴板）/ nomatch
# （如实落「本地匹配不到工具」）。
# ③ 分诊模型段改 borrow-only：借道不通回
# ok=false 走 App 侧本地兜底，不回退自带
# Key（只限派活线）。
# ④ DispatchActivity：确认卡明示将调用的工
# 具+args（[本地] 来源标；归属标注用摘要形
# 象名 aiPersonaName，没设名不加名头）；AI
# 直调队列与 UI 腿同款状态流转（queued->
# running->done/failed，30 秒无回执 timeout
# 新状态）；UI 腿队列/对账限定 agent=ui，防
# 两腿互相误收。v1 单工具/任务，确认卡注
# 「仅执行首要工具」。不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v939-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb939-classes /tmp/bb939-dex /tmp/bb939-stubs /tmp/bb939-driver-classes /tmp/bb939-driver-dex && mkdir -p /tmp/bb939-classes /tmp/bb939-dex /tmp/bb939-stubs /tmp/bb939-driver-classes /tmp/bb939-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb939-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb939-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb939-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb939-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb939-driver-classes && $JDK/bin/jar --create --file /tmp/bb939-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb939-driver-dex /tmp/bb939-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb939-classes && $JDK/bin/jar --create --file /tmp/bb939-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb939-dex /tmp/bb939-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb939-apktool && cp -r $APKTOOL_DIR /tmp/bb939-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 939/' /tmp/bb939-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb939-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb939-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb939-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb939-base.apk")
zo = zipfile.ZipFile("/tmp/bb939-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb939-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb939-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb939-unsigned.apk /tmp/bb939-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb939-signed.apk /tmp/bb939-aligned.apk
$BT/apksigner verify --verbose /tmp/bb939-signed.apk
cp /tmp/bb939-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
