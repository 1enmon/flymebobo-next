# v1010 / 2.5.6（只出测试包、不上线）：基线=v1009。
# 本版一件（wei 2026-12-04 19:20 定）：新增
# 「锁屏摘要」开关（键 lockSummary，默认关），
# Ai 卡「摘要与打标」组、紧跟「跟随场景模式」行
# 之后；置灰随 lightAiSubViews 走 AI 总开关。
# 背景实锤：摘要/打标生成请求由 BubbleWindow.
# maybeRequestAi 发 ACTION_AI_ANALYZE，日常唯
# 一发起点在 refreshLightDot 末尾，而该函数在
# isScreenInteractive()==false 时提前 return，
# 息屏期间永远走不到请求、锁屏零生成；亮屏/
# 解锁接收器也不补发。NS handleAiAnalyze 本身
# 无屏幕门。
# 改动三处：① FeatureFlags 加 lockSummary 字
# 段（默认关）+ FEATURE_TOGGLE 分支 + 加载
# （fileOrPrefsBool 默认 false，镜像布尔通道）。
# ② BubbleWindow.refreshLightDot 息屏早退分
# 支：开关开时 return 前补调一次 maybeReq-
# uestAi（新面孔/签名/在途三重去重兜底，多调
# 无害；打标同请求顺带）。③ BubbleWindow.
# onAiResult 采用块：开关开且采用时仍息屏/锁
# 屏（!isScreenInteractive || isKeyguard-
# Locked）→ 只压闪——不设 lightAiFlashText、
# 不调 maybeFlashLightSummary，打日志
# "Light ai summary held (lockscreen, no
# flash)"；摘要存槽（lightAiSummary 赋值与
# putSummaryIntoTodayLine）在采用块之前/之后
# 本就无条件执行，存槽必达；解锁后不补闪同一
# 份（没留待闪文本）。
# 出声核实（未另加逻辑）：采用块内 Voice-
# Announcer.speak(NODE_SUMMARY) 在压闪之外照
# 常调用，VoiceAnnouncer 自带锁屏门
# （!voiceLockScreen && PrivacyMask.isLocked
# → "Voice drop locked" 不念不补；voiceLock-
# Screen 开 → 照常入队念）——锁屏播报关则不
# 念、开则念，正是既有口径。
# 开关关时：lockSummary 恒 false，补调不发生、
# lockHold 恒 false，行为与 v1009 一字不差。
# 不动：场景跟随等既有门、采用侧 adoptedQuiet/
# 签名去重、心语通道、其余全部功能。
# ---- 以下沿革见 build1009.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v1010-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1010-classes /tmp/bb1010-dex /tmp/bb1010-stubs /tmp/bb1010-driver-classes /tmp/bb1010-driver-dex && mkdir -p /tmp/bb1010-classes /tmp/bb1010-dex /tmp/bb1010-stubs /tmp/bb1010-driver-classes /tmp/bb1010-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1010-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1010-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1010-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1010-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1010-driver-classes && $JDK/bin/jar --create --file /tmp/bb1010-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1010-driver-dex /tmp/bb1010-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1010-classes && $JDK/bin/jar --create --file /tmp/bb1010-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1010-dex /tmp/bb1010-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1010-apktool && cp -r $APKTOOL_DIR /tmp/bb1010-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 1010/' /tmp/bb1010-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1010-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1010-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1010-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1010-base.apk")
zo = zipfile.ZipFile("/tmp/bb1010-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1010-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1010-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1010-unsigned.apk /tmp/bb1010-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1010-signed.apk /tmp/bb1010-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1010-signed.apk
cp /tmp/bb1010-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
