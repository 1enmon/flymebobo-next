# v1009 / 2.5.6（只出测试包、不上线）：基线=v1008。
# 本版一件（wei 2026-12-04 18:51 定）：语音播
# 报出声改走「通知」音频通道。
# 改前：两腿音频属性全是 USAGE_ASSISTANCE_
# ACCESSIBILITY + CONTENT_TYPE_SPEECH——直连
# 腿 AicyDirectTts 的 AudioTrack（newTrack）
# 与它的焦点请求各一份写死属性，系统 TTS 腿
# VoiceAnnouncer.speechAttrs() 一处共用（TTS
# setAudioAttributes 与焦点请求）。
# 改后：三处 usage 全改 USAGE_NOTIFICATION，
# CONTENT_TYPE_SPEECH 不变；音量从此跟系统通
# 知音量走（媒体音量拉最低也不影响播报响度）。
# 焦点口径不动：仍 AUDIOFOCUS_GAIN_TRANSIENT_
# MAY_DUCK 瞬时焦点、WillPauseWhenDucked=false、
# 念完释放；直连腿焦点请求与它的 AudioTrack 同
# usage、系统腿焦点与 TTS 属性同出 speechAttrs
# 一处，天然对齐。v1000 的排队/排空（drainTrack
# 等播放头追平）/截断（180 字、45 秒改版闩锁）
# 口径一字未动。
# 不动：播报触发与串行队列、音色/语速/音调、
# BizToken 证生命周期（自存/每日一查/唤醒）、
# 借道、提示词、其余全部功能。
# ---- 以下沿革见 build1008.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v1009-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1009-classes /tmp/bb1009-dex /tmp/bb1009-stubs /tmp/bb1009-driver-classes /tmp/bb1009-driver-dex && mkdir -p /tmp/bb1009-classes /tmp/bb1009-dex /tmp/bb1009-stubs /tmp/bb1009-driver-classes /tmp/bb1009-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1009-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1009-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1009-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1009-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1009-driver-classes && $JDK/bin/jar --create --file /tmp/bb1009-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1009-driver-dex /tmp/bb1009-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1009-classes && $JDK/bin/jar --create --file /tmp/bb1009-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1009-dex /tmp/bb1009-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1009-apktool && cp -r $APKTOOL_DIR /tmp/bb1009-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 1009/' /tmp/bb1009-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1009-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1009-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1009-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1009-base.apk")
zo = zipfile.ZipFile("/tmp/bb1009-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1009-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1009-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1009-unsigned.apk /tmp/bb1009-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1009-signed.apk /tmp/bb1009-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1009-signed.apk
cp /tmp/bb1009-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
