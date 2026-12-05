# v1035 / 2.5.8 测试版（只出测试包、不上线）：
# 标签布局加设置切换（wei 点定：「原来那种标
# 签形式加进来」澄清为设置里加切换——C 案和
# 原来那种可换）：Ai 卡「摘要与打标」组、紧
# 挨「标签类型开关」行下方加一行分段选择
# 「标签位置」，两档——「正文前」（v1034 的
# C 案）/「右端」（v1032 的原尾栈：chip 在
# 上、时间在下、右对齐）。默认「正文前」保
# 持 v1034 现状，老用户升级不跳变。存储走
# 既有 Ai 设置同路：字符串键 aiTagPos
# （body/tail）+ SettingsStore 声明字符串键
# 登记 + FEATURE_TOGGLE 广播（show extra 带
# 档位），FeatureFlags.aiTagPos 两端活值、
# 即时生效不重启（SystemUI 侧 XposedEntry 收
# 广播换值并喊 BubbleWindow.onTagPosChanged，
# 面板开着当场重建行；NS 两接收器同口径记活
# 值）。搜索注册（Ai › 摘要与打标 › 标签位
# 置，关键词含标签/位置/布局/尾栈）。
# 建行分流在 BubbleWindow.buildLightRow 一
# 处：按档走两套既有全规格、不混搭——正文前
# = v1034 C 案（正文首 chip、无正文回落标题
# 行、大卡 chip 正文首、meta 只留应用名+时
# 间）；右端 = v1032（尾列上下叠、大卡 meta
# 内嵌 chip、时光机同款尾列）。标签判定/配
# 色一处共用未动。
# 边界：连发折叠簇头行/明细行不走 buildLight
# Row、不在本档范围（折叠重设计未定案，维持
# v1034 现行；右端档下明细行如何，等折叠案
# 定了再说）。
# versionName 2.5.8，versionCode 1035。
# ---- v1034 沿革见 build1034.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1035-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1035-classes /tmp/bb1035-dex /tmp/bb1035-stubs /tmp/bb1035-driver-classes /tmp/bb1035-driver-dex && mkdir -p /tmp/bb1035-classes /tmp/bb1035-dex /tmp/bb1035-stubs /tmp/bb1035-driver-classes /tmp/bb1035-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1035-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1035-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1035-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1035-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1035-driver-classes && $JDK/bin/jar --create --file /tmp/bb1035-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1035-driver-dex /tmp/bb1035-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1035-classes && $JDK/bin/jar --create --file /tmp/bb1035-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1035-dex /tmp/bb1035-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1035-apktool && cp -r $APKTOOL_DIR /tmp/bb1035-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1035/' /tmp/bb1035-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1035-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1035-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1035-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1035-base.apk")
zo = zipfile.ZipFile("/tmp/bb1035-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1035-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1035-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1035-unsigned.apk /tmp/bb1035-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1035-signed.apk /tmp/bb1035-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1035-signed.apk
cp /tmp/bb1035-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
