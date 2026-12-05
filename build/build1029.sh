# v1029 / 2.5.8 测试版（只出测试包、不上线）：
# 语音播报加耳机门（wei 定版）：「早报与消息提醒」
# 卡「语音播报」折叠组里、锁屏播报下方加开关
# 「只在戴耳机时播报」（voiceHeadphoneOnly，默认
# 关）+ 其下「指定耳机」导航行。
# 口径：关 = 现行行为照常播；开 = 自动播报只在
# 耳机连着时才出声，没连耳机一律不播。指定耳机
# 存名字+地址两字符串键（voiceHeadphoneAddr /
# voiceHeadphoneName，镜像/FEATURE_TOGGLE 同音
# 色口径，广播带 addr/name extra）：选了指定耳
# 机只有连上这一副蓝牙耳机才算数（连别的耳机
# 也不播）；addr 空 = 任何耳机（有线/蓝牙/USB
# 任一耳机连着都算）。选择页新增
# VoiceHeadphoneActivity（音色页同款自家风格：
# 「任何耳机」+ 已配对蓝牙音频设备名单；Android
# 12+ 需 BLUETOOTH_CONNECT 运行时权限，Manifest
# 已加 BLUETOOTH(maxSdk30)/BLUETOOTH_CONNECT）。
# 判定在 VoiceAnnouncer 出口漏斗（headphone-
# GatePass，与锁屏门同层、去重之前；speak 与
# speakArrivalMerged 两入口同过）：出声前现查
# AudioManager 输出设备（耳机类 = 有线耳机/耳
# 麦、USB 音频耳机、蓝牙 A2DP/LE/SCO），队列条
# 目在 workerLoop 真正交付前再查一次（排队期间
# 拔了耳机就别播了）。日志锚点：Voice gate
# headphone skip (none) / skip (not designated) /
# ok <name>。试听（NODE_TEST）是用户主动点的，
# 不受耳机门限制（GatePass 对它恒放行），照常出
# 声验音色；验证码红线与范围七档口径不动。设置
# 搜索登记「耳机」两条指向新行（展开键
# voicefold）。FeatureFlags 加三字段 + set/load
# 分支；SettingsStore 声明字符串键表加两键；
# XposedEntry 加 voiceHeadphoneDevice 广播分支。
# versionName 2.5.8，versionCode 1029。
# ---- v1028 沿革见 build1028.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1029-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1029-classes /tmp/bb1029-dex /tmp/bb1029-stubs /tmp/bb1029-driver-classes /tmp/bb1029-driver-dex && mkdir -p /tmp/bb1029-classes /tmp/bb1029-dex /tmp/bb1029-stubs /tmp/bb1029-driver-classes /tmp/bb1029-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1029-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1029-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1029-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1029-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1029-driver-classes && $JDK/bin/jar --create --file /tmp/bb1029-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1029-driver-dex /tmp/bb1029-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1029-classes && $JDK/bin/jar --create --file /tmp/bb1029-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1029-dex /tmp/bb1029-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1029-apktool && cp -r $APKTOOL_DIR /tmp/bb1029-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1029/' /tmp/bb1029-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1029-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1029-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1029-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1029-base.apk")
zo = zipfile.ZipFile("/tmp/bb1029-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1029-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1029-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1029-unsigned.apk /tmp/bb1029-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1029-signed.apk /tmp/bb1029-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1029-signed.apk
cp /tmp/bb1029-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
