# v1028 / 2.5.8 测试版第十包（只出测试包、不上线）：
# 只修静默规则合并页（QuietRulesActivity）的页头，
# 其余一律不动（wei 真机验 v1027 后确认：只有页头
# 一处不对，页面其他部分——含「已单独设置 · 0」与
# 全部应用卡下的说明文字——都没有问题，保持原样）。
# 问题（wei 截图实锤）：页头压在一块黑色条上、且
# 没有返回箭头，与预览定稿（浅底 + ‹ + 19sp）不符。
# 根因：Manifest 的 application 未设 android:theme、
# 本页也没 requestWindowFeature(FEATURE_NO_TITLE)，
# 落到 Flyme 设备默认主题自带的深色 ActionBar（标
# 题取 Manifest 里本页的 android:label「静默规则」）；
# 再叠上 v1027 的 applyEdgeToEdge（透明状态栏 +
# LAYOUT_FULLSCREEN），状态栏区域露出窗口深色底，
# 与 ActionBar 连成一整片黑条，自建页头行被挤到黑
# 条之下。PowerStatsActivity 没这毛病：它 onCreate
# 里去了标题栏、窗口/状态栏/导航栏底色全设页底色。
# 修法（与 PowerStatsActivity 完全同款）：新增
# applyWindowStyle()——requestWindowFeature
# (FEATURE_NO_TITLE) + 窗口背景 ColorDrawable(BG)
# + 状态栏/导航栏底色 BG + LIGHT_STATUS_BAR |
# LIGHT_NAVIGATION_BAR，替掉 applyEdgeToEdge()；
# rootBox 顶部 padding 改 statusBarHeight()+dp(14)
# （功耗页同值）；页头返回箭头颜色 TEAL 改 INK（功
# 耗页同款），标题 19sp 粗体与副行文案原样。两页
# 都是写死浅色调色板、不跟随系统深色模式，深色模
# 式下页头表现与功耗页一致。卡片/名单/开关等页面
# 其余部分零改动。
# versionName 2.5.8，versionCode 1028。
# ---- v1027 沿革见 build1027.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1028-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1028-classes /tmp/bb1028-dex /tmp/bb1028-stubs /tmp/bb1028-driver-classes /tmp/bb1028-driver-dex && mkdir -p /tmp/bb1028-classes /tmp/bb1028-dex /tmp/bb1028-stubs /tmp/bb1028-driver-classes /tmp/bb1028-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1028-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1028-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1028-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1028-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1028-driver-classes && $JDK/bin/jar --create --file /tmp/bb1028-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1028-driver-dex /tmp/bb1028-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1028-classes && $JDK/bin/jar --create --file /tmp/bb1028-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1028-dex /tmp/bb1028-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1028-apktool && cp -r $APKTOOL_DIR /tmp/bb1028-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1028/' /tmp/bb1028-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1028-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1028-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1028-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1028-base.apk")
zo = zipfile.ZipFile("/tmp/bb1028-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1028-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1028-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1028-unsigned.apk /tmp/bb1028-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1028-signed.apk /tmp/bb1028-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1028-signed.apk
cp /tmp/bb1028-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
