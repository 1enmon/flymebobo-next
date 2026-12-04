# v994 / 2.5.6（只出测试包、不上线）：基线=v993。
# 本版只修语音播报（v991）的三件事：
# 1) 借道腿广播包名双向纠正（恒断实锤）：ASK 此前
#    发往 com.chenan.flymebobo、接收器却在 Aicy 进
#    程 → 永远无回包；REPLY 同理发错（接收器在
#    SystemUI）。改按接收方进程包名显式投递。
# 2) VoiceAnnouncer 日志双通道：本类只在 SystemUI
#    跑、其 FileLog 在 wei 机器上落不进导出文件，
#    改 FileLog + ACTION_AICY_LOG 中继（NS 落盘）；
#    总开关/范围关的静默出口补一次性门日志。
# 3) 设置页语音组加「试听」行：广播 VOICE_TEST →
#    SystemUI 侧 speakTest 用当前通道念固定测试
#    句，全程 Voice test 打头落日志（含 via/结果）。
# ---- 以下沿革为 v993 脚本头 ----
# v993 / 2.5.6（只出测试包、不上线）：基线=v992
# （Aicy 13.0.87 锚点修复）。本版只修一处：ROBOT-
# TOOL 注册最后一环——v992 真机复盘三叠断点
# （tool.U 本名被 ToolArguments 参数记录类占
# 位、克隆腿永卡等待；接口包外漂移使值形状解
# 析落空；无第二腿无总超时）。改判：参数记录形
# 拒绝本名 + 接口方法面形状兜底解析；直造直插
# 第二腿（按形状造实现类实例 + 身份钩绑定 +
# 回读自检）；registered 改 put 后回读验证才
# 打；等待态 10 分钟总超时 + 轮询降频。
# ---- 以下沿革为 v992 脚本头（TTS） ----
# v992 / 2.5.6（只出测试包、不上线）：基线=v990
# （下载链 P1–P5 已交付）。本版主体 = 语音播报
# （TTS，wei 定版）：新类 VoiceAnnouncer
# （SystemUI 侧播报中枢：总开关/节点范围/锁屏门/
# 验证码红线/同文去重 + 借道优先、失败回退系统
# TextToSpeech 双腿）与 AicyTts（Aicy 主进程借道
# 腿：形状锚点定位 TtsPlaybackManager.enqueue、
# 截获真实例与真配置、CallDriver 驱动挂起调用）。
# BubbleWindow 七节点在事件入口接入（到达/消息提
# 醒/摘要/心语/主动提醒/早报/下载完成），设置组
# 挂「早报与消息提醒」卡（总开关默认关 + 借道/
# 锁屏 + 范围七档，FeatureFlags 十键）。
# ---- 以下沿革见 build989.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v994-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb994-classes /tmp/bb994-dex /tmp/bb994-stubs /tmp/bb994-driver-classes /tmp/bb994-driver-dex && mkdir -p /tmp/bb994-classes /tmp/bb994-dex /tmp/bb994-stubs /tmp/bb994-driver-classes /tmp/bb994-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb994-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb994-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb994-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb994-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb994-driver-classes && $JDK/bin/jar --create --file /tmp/bb994-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb994-driver-dex /tmp/bb994-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb994-classes && $JDK/bin/jar --create --file /tmp/bb994-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb994-dex /tmp/bb994-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb994-apktool && cp -r $APKTOOL_DIR /tmp/bb994-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 994/' /tmp/bb994-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb994-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb994-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb994-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb994-base.apk")
zo = zipfile.ZipFile("/tmp/bb994-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb994-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb994-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb994-unsigned.apk /tmp/bb994-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb994-signed.apk /tmp/bb994-aligned.apk
$BT/apksigner verify --verbose /tmp/bb994-signed.apk
cp /tmp/bb994-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
