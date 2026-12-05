# v1043 / 2.5.8 测试版（只出测试包、不上线）：
# 一件：面板标签改定宽双字色块（wei 点定方向、
# tag-icon-preview 预览定稿已点头）。
#
# 改法（BubbleWindow.buildTagChip 一处工厂 +
# 七处调用点只补 margin）：
# - 先定宽再放字：普通块 38x19dp 写死、大卡块
#   42x21dp（buildTagChipSized 的 big 版）；
#   工厂直接给精确 LP + min/max 宽双保险，布局
#   先预留全宽、块只在预留位内活动——与此前
#   「内容撑宽」chip 的全部区别在此，算法上没
#   有可裁的余量（续 v1042 尾列裁字根治：尾列
#   运行时实测钉宽机制照旧走，chip 的
#   UNSPECIFIED 实测现在恒读出 38dp 定值）。
# - 三档样式全做、共用同一几何（宽高/字号/
#   粗体/居中一致）：浅底=浅底深字、饱和=饱和
#   底白字、描边=透明底+1dp 彩边彩字；字号照
#   预览普通 10.5sp 粗体、字距 0.1em（≈预览
#   1px），大卡 11.5sp、圆角 7（普通 6）；配
#   色仍走 lightTagColors/lightTagOutline-
#   Colors 两表，aiTagStyle 切换链一字不动。
# - 落点全覆盖：正文前行首（预留=块宽 38+间
#   距 6，照预览）、无正文回落标题行、右端尾
#   列、大卡 meta/正文首（放大版）、折叠头行
#   并列标（<=3 枚、枚间距改预览口径 4dp）；
#   头行「+」块按 wei 口径改同尺寸灰块（同走
#   工厂 tag=normal、三档皆灰、38x19），不再
#   是内容撑宽的小片。时光机行无标签，不动；
#   正文前档标题行尾时间等其余几何照 v1042。
# versionName 2.5.8，versionCode 1043。
# ---- v1042 沿革见 build1042.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1043-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1043-classes /tmp/bb1043-dex /tmp/bb1043-stubs /tmp/bb1043-driver-classes /tmp/bb1043-driver-dex && mkdir -p /tmp/bb1043-classes /tmp/bb1043-dex /tmp/bb1043-stubs /tmp/bb1043-driver-classes /tmp/bb1043-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1043-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1043-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1043-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1043-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1043-driver-classes && $JDK/bin/jar --create --file /tmp/bb1043-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1043-driver-dex /tmp/bb1043-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1043-classes && $JDK/bin/jar --create --file /tmp/bb1043-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1043-dex /tmp/bb1043-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1043-apktool && cp -r $APKTOOL_DIR /tmp/bb1043-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1043/' /tmp/bb1043-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1043-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1043-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1043-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1043-base.apk")
zo = zipfile.ZipFile("/tmp/bb1043-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1043-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1043-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1043-unsigned.apk /tmp/bb1043-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1043-signed.apk /tmp/bb1043-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1043-signed.apk
cp /tmp/bb1043-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
