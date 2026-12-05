# v1041 / 2.5.8 测试版（只出测试包、不上线）：
# 一件：修右端档尾列 chip 在面板右缘被裁
# （wei 三张截图实证：普通行与抽屉行同病、
# 浅底/饱和/描边三档同量约半个字、与字号无
# 关——wei 先判「字大了」不成立；头行并列
# chip 完整、尾列时间完整、正文前档完全正
# 常）。根因在量测规格链：面板盒是定宽
# （lightPanelWidthDp），但盒→列表区→滚动
# 层→行容器层层 WRAP_CONTENT，EXACTLY 被
# 逐层降成 AT_MOST；行按 AT_MOST 量时 mid
# （宽 0 权重 1、内含 MATCH_PARENT 跑马灯
# 标题/正文）首量按近全宽取数且不回缩，尾
# 列（WRAP_CONTENT）被顶出行右界、被行自
# 身 clip 裁掉右半截——chip 是尾列最宽件先
# 吃溢出，时间窄故幸免；头行 chip 在横排里
# 直接拿实宽故无恙。v1038 只在抽屉入列处
# 给明细行补 MATCH_PARENT，AT_MOST 父下
# 仍是 AT_MOST，未根治。修法：一处根治整
# 条链——列表区/滚动层（两分支）/行容器
# （两分支）/buildLightRow 普通行本体全部
# 钉 MATCH_PARENT 宽，行恒按 EXACTLY 量
# （先扣图标与尾列、mid 吃精确余宽），普
# 通行与抽屉行同愈；正文前档路径一字未动
# （仅共享同一行宽规格、其内部构造不变）；
# chip/字号一字不缩。大卡行自设 bigLp 不
# 受影响，抽屉 v1038 补丁同值留作兜底。
# versionName 2.5.8，versionCode 1041。
# ---- v1040 沿革见 build1040.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1041-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1041-classes /tmp/bb1041-dex /tmp/bb1041-stubs /tmp/bb1041-driver-classes /tmp/bb1041-driver-dex && mkdir -p /tmp/bb1041-classes /tmp/bb1041-dex /tmp/bb1041-stubs /tmp/bb1041-driver-classes /tmp/bb1041-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1041-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1041-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1041-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1041-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1041-driver-classes && $JDK/bin/jar --create --file /tmp/bb1041-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1041-driver-dex /tmp/bb1041-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1041-classes && $JDK/bin/jar --create --file /tmp/bb1041-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1041-dex /tmp/bb1041-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1041-apktool && cp -r $APKTOOL_DIR /tmp/bb1041-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1041/' /tmp/bb1041-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1041-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1041-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1041-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1041-base.apk")
zo = zipfile.ZipFile("/tmp/bb1041-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1041-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1041-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1041-unsigned.apk /tmp/bb1041-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1041-signed.apk /tmp/bb1041-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1041-signed.apk
cp /tmp/bb1041-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
