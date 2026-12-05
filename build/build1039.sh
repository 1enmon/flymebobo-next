# v1039 / 2.5.8 测试版（只出测试包、不上线）：
# 两件（wei 连点）：① 标签样式做成设置可切换
# ——Ai 卡「摘要与打标」组、紧挨「标签位置」行
# 加分段选择「标签样式」三档：浅底 light（现行
# 款，chip 样式预览款 1）/ 饱和 sat（款 2：饱和
# 底 + 白字）/ 描边 outline（款 3：透明底 + 标
# 签色边与字），默认饱和（wei 点定款 2）。存
# 储/同步/即时生效与「标签位置」同路同口径：
# 字符串键 aiTagStyle + SettingsStore 声明字
# 符串键登记 + FEATURE_TOGGLE 广播（show
# extra 带档位），FeatureFlags.aiTagStyle 两
# 端活值，SystemUI 侧 XposedEntry 收广播换值
# 并喊 BubbleWindow.onTagStyleChanged 面板开
# 着当场重建；NS 两接收器只记活值。搜索注册
# （Ai › 摘要与打标 › 标签样式，关键词含标
# 签/样式/饱和/描边）。三档共用同一枚
# buildTagChip 的位置逻辑（正文前/右端两档位
# 置不动），只换 chip 本体的底/边/字画法，规
# 格照预览定稿（浅底 10sp 内距 5/1、饱和
# 10.5sp 内距 6/2、描边 10sp 内距 5/1 + 1dp
# 边；饱和底 = 各标饱和色即浅对字色、白字；
# 描边配色新表 lightTagOutlineColors——白面边
# 字同取饱和色，黑面字取深对字色、边取同色相
# 亮一档；普通三档都体面：饱和中灰底白字、描
# 边灰边 #9AA1A9 够亮）。头行并列标、抽屉明
# 细、大卡凡走 buildTagChip 处全跟随。
# ② 汇总药丸角标改纯数字（wei 点定：「大红
# 角标太丑了」）——边缘汇总药丸右端的红色角
# 标底片去掉，只留白字数字直接落在药丸上，
# 字号/字重/几何位置（右端内侧、高 19dp、
# 左距 6dp）与红筹时代不变；文案「应用名 ·
# N 条新消息」不变。
# versionName 2.5.8，versionCode 1039。
# ---- v1038 沿革见 build1038.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1039-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1039-classes /tmp/bb1039-dex /tmp/bb1039-stubs /tmp/bb1039-driver-classes /tmp/bb1039-driver-dex && mkdir -p /tmp/bb1039-classes /tmp/bb1039-dex /tmp/bb1039-stubs /tmp/bb1039-driver-classes /tmp/bb1039-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1039-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1039-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1039-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1039-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1039-driver-classes && $JDK/bin/jar --create --file /tmp/bb1039-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1039-driver-dex /tmp/bb1039-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1039-classes && $JDK/bin/jar --create --file /tmp/bb1039-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1039-dex /tmp/bb1039-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1039-apktool && cp -r $APKTOOL_DIR /tmp/bb1039-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1039/' /tmp/bb1039-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1039-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1039-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1039-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1039-base.apk")
zo = zipfile.ZipFile("/tmp/bb1039-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1039-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1039-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1039-unsigned.apk /tmp/bb1039-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1039-signed.apk /tmp/bb1039-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1039-signed.apk
cp /tmp/bb1039-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
