# v1033 / 2.5.8 测试版（只出测试包、不上线）：
# 标签布局落 D2 左脊款（预览定稿
# tag-layout-preview.html 的 D2 节，wei
# 21:35 点定「加个 d2」）。
# 面板普通通知行 + 时光机行（共用建行处
# buildLightRow）：右端尾栈（v750 的 chip+
# 时间上下叠）退役；有标行改为标签色底板
# 从行左侧探出 11dp 全高竖脊、标名横排在
# 脊顶探出的同色小耳上（骑卡顶边缘的书签
# 头，上圆下直），时间回到标题行尾。脊/小
# 耳配色用 v1032 lightTagColors 浅/深对
# （跟随黑白双模式、与原 chip 同一套取色），
# 且脊色按通知卡透明度滑杆同比例压 alpha
# ——脊是行卡底板层、随行背景与透明度走，
# 不引入新的不透明整卡背景；普通灰脊照常
# 垫。大卡：左脊 + 小耳同款，meta 只留应
# 用名与时间（内嵌 chip 退役），容器高 =
# 卡高 + 小耳让位 8dp、卡内纵向账不变。
# 手势改挂脊容器整体（滑动时脊随行走），
# 内行 clickable 关、判定一字未动；探针行
# 不套脊（量单位高保持纯普通行规格）。
# 未套脊的行型（保持原样）：连发折叠头行
# （代表整簇、无单一标签可挂，且自有展开/
# 整组清手势）、折叠展开明细行（本身无标
# 签元素、缩进对齐簇头正文列，加耳会与簇
# 头重叠）、收纳建议行（浅绿操作行、无标
# 签语义）、便签行（独立行型、不带标）。
# versionName 2.5.8，versionCode 1033。
# ---- v1032 沿革见 build1032.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1033-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1033-classes /tmp/bb1033-dex /tmp/bb1033-stubs /tmp/bb1033-driver-classes /tmp/bb1033-driver-dex && mkdir -p /tmp/bb1033-classes /tmp/bb1033-dex /tmp/bb1033-stubs /tmp/bb1033-driver-classes /tmp/bb1033-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1033-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1033-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1033-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1033-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1033-driver-classes && $JDK/bin/jar --create --file /tmp/bb1033-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1033-driver-dex /tmp/bb1033-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1033-classes && $JDK/bin/jar --create --file /tmp/bb1033-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1033-dex /tmp/bb1033-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1033-apktool && cp -r $APKTOOL_DIR /tmp/bb1033-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1033/' /tmp/bb1033-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1033-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1033-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1033-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1033-base.apk")
zo = zipfile.ZipFile("/tmp/bb1033-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1033-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1033-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1033-unsigned.apk /tmp/bb1033-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1033-signed.apk /tmp/bb1033-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1033-signed.apk
cp /tmp/bb1033-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
