# v1002 / 2.5.6（只出测试包、不上线）：基线=v1002。
# 本版一件事：语音播报加「音色」选择（wei 令：把
# 字节公开音色库列进设置挨个试听，试 Aicy 网关
# 认不认）。设置页「早报与消息提醒」卡语音区、
# 音调行下方加「音色」行：点开单选列表 22 款
# （微微/云舟是 Aicy 自家在用的两款，其余为字
# 节豆包 2.0 公开名单 uranus 代 + 云舟2.0 等），
# 存 FeatureFlags 新键 voiceSpeaker（字符串，
# 镜像/FEATURE_TOGGLE 带 speaker extra 同语
# 速口径），默认微微 zh_female_vv_uranus_bigtts；
# 候选表外的值在 parseVoiceSpeaker 处回默认。
# AicyDirectTts 每次发声现读所选 speaker 拼请
# 求（试听同样吃），改完下一条即生效；Result
# 带 speaker 字段，直连成功/无音频/失败/401 各
# 日志都带 speaker + 结果（+v999 的 raw 头），
# 真机一轮试听后可按款清点网关认账。系统 TTS
# 回退不分音色（回退了即没认，一听便知），行
# 为不动。
# 不动：语速/音调滑杆、完整播报队列、其余一切。
# ---- 以下沿革见 build1002.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v1002-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1002-classes /tmp/bb1002-dex /tmp/bb1002-stubs /tmp/bb1002-driver-classes /tmp/bb1002-driver-dex && mkdir -p /tmp/bb1002-classes /tmp/bb1002-dex /tmp/bb1002-stubs /tmp/bb1002-driver-classes /tmp/bb1002-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1002-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1002-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1002-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1002-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1002-driver-classes && $JDK/bin/jar --create --file /tmp/bb1002-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1002-driver-dex /tmp/bb1002-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1002-classes && $JDK/bin/jar --create --file /tmp/bb1002-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1002-dex /tmp/bb1002-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1002-apktool && cp -r $APKTOOL_DIR /tmp/bb1002-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 1002/' /tmp/bb1002-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1002-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1002-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1002-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1002-base.apk")
zo = zipfile.ZipFile("/tmp/bb1002-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1002-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1002-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1002-unsigned.apk /tmp/bb1002-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1002-signed.apk /tmp/bb1002-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1002-signed.apk
cp /tmp/bb1002-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
