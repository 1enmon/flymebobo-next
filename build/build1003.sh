# v1003 / 2.5.6（只出测试包、不上线）：基线=v1002。
# 本版一件事：音色选择页「变成我们的风格」（wei
# 定）——v1002 的系统 AlertDialog 单选弹窗退役，
# 新增 VoiceSpeakerActivity 整页：浅蓝灰底
# #EDF2F8、白卡大圆角、青绿 #0D9F8A 点缀，与设
# 置页/记忆本页同套视觉与沉浸口径（去标题栏、
# 页头返回箭头 + 一句说明）。名单 22 款不变，按
# ID 前缀分女声/男声两组（组标题 + 白卡列表行）；
# 每行音色名 + 当前选中青绿打勾，微微/云舟两款
# 行尾带「已验证」小标（真机验通）。点任意一行
# = 选中落盘（voiceSpeaker 键/备份/FEATURE_
# TOGGLE 广播口径与 v1002 一字不动）+ 立刻走既
# 有试听广播（ACTION_VOICE_TEST，与设置页试听
# 行同一串行队列）。设置页音色行入口不变、点开
# 改拉本页，回来 onResume 刷新行上当前值；
# MainActivity 原 setVoiceSpeaker 随弹窗一并退
# 役（落盘逻辑由选择页按同口径承接）。
# 不动：语速/音调滑杆、播报队列、speaker 存储
# 键与消费侧、其余一切。
# ---- 以下沿革见 build1002.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v1003-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1003-classes /tmp/bb1003-dex /tmp/bb1003-stubs /tmp/bb1003-driver-classes /tmp/bb1003-driver-dex && mkdir -p /tmp/bb1003-classes /tmp/bb1003-dex /tmp/bb1003-stubs /tmp/bb1003-driver-classes /tmp/bb1003-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1003-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1003-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1003-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1003-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1003-driver-classes && $JDK/bin/jar --create --file /tmp/bb1003-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1003-driver-dex /tmp/bb1003-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1003-classes && $JDK/bin/jar --create --file /tmp/bb1003-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1003-dex /tmp/bb1003-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1003-apktool && cp -r $APKTOOL_DIR /tmp/bb1003-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 1003/' /tmp/bb1003-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1003-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1003-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1003-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1003-base.apk")
zo = zipfile.ZipFile("/tmp/bb1003-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1003-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1003-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1003-unsigned.apk /tmp/bb1003-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1003-signed.apk /tmp/bb1003-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1003-signed.apk
cp /tmp/bb1003-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
