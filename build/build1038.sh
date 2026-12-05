# v1038 / 2.5.8 测试版（只出测试包、不上线）：
# 修抽屉明细行右端标签被裁一半（wei 真机截
# 图实证）：标签位置=右端（tail）时，v1036
# 抽屉里的明细行尾列 chip 被面板右缘裁掉约
# 半枚；正文前（body）档标题行尾时间同病
# （顶到抽屉右缘外）。根因是抽屉侧宽度账：
# buildLightRow 的普通行不设 LayoutParams，
# 裸 addView 进抽屉落 WRAP_CONTENT、按
# AT_MOST 量——行内 mid（宽 0、权重 1）首
# 量按近全宽取数、AT_MOST 下权重列不回缩，
# 尾列被顶出右界；主列表宽帽宽松往往兜住，
# 抽屉比面板内宽再窄 24dp（左 margin 14 +
# 右 margin 2 + 自身内距 4+4）便兜不住。
# 修法只收抽屉侧：buildLightBurstDrawer 给
# 明细行显式定宽 MATCH_PARENT（与头行/大
# 卡同款），按抽屉内容宽 EXACTLY 量，mid
# 吃精确余宽，两档元素全数落回抽屉内宽；
# 普通（非抽屉）行几何一字不动，chip/字
# 号不缩。行自带 LayoutParams（大卡行）不
# 覆盖。versionName 2.5.8，versionCode 1038。
# ---- v1037 沿革见 build1037.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1038-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1038-classes /tmp/bb1038-dex /tmp/bb1038-stubs /tmp/bb1038-driver-classes /tmp/bb1038-driver-dex && mkdir -p /tmp/bb1038-classes /tmp/bb1038-dex /tmp/bb1038-stubs /tmp/bb1038-driver-classes /tmp/bb1038-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1038-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1038-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1038-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1038-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1038-driver-classes && $JDK/bin/jar --create --file /tmp/bb1038-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1038-driver-dex /tmp/bb1038-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1038-classes && $JDK/bin/jar --create --file /tmp/bb1038-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1038-dex /tmp/bb1038-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1038-apktool && cp -r $APKTOOL_DIR /tmp/bb1038-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1038/' /tmp/bb1038-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1038-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1038-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1038-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1038-base.apk")
zo = zipfile.ZipFile("/tmp/bb1038-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1038-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1038-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1038-unsigned.apk /tmp/bb1038-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1038-signed.apk /tmp/bb1038-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1038-signed.apk
cp /tmp/bb1038-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
