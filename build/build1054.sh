# v1054 / 2.5.9 测试版（只出测试包、不上线）：
# 退回 v1053 的恒整高，只动 BubbleWindow.java，
# 叠在 v1053 树上。
#
# wei 口径（逐字）：「1053退回」「太大了」——
# 恒整高在真机上太大（通知少时整屏高的空面
# 板），不要了。
#
# 退回范围（逐处对 build1053 清单核）：
# 退 1) clampLightScrollHPhoneLand 的 h <=
#    avail 分支：v1053 改落 avail 填满中段
#    （含 Light land fit(phone) fill 日志锚）
#    ——恢复 v1051/v1052 口径：原样返回实测
#    总高 h，盒按自然高收尾、面板随内容长
#    高/收缩、底条随内容走。h > avail 的整
#    条取整/区内滚/半条不露/零行不变。
# 退 2) clampLightLandMenuScroll 手机横屏
#    分支：条目不超 avail 时 v1053 改落
#    avail 填满——恢复 v1052 自然高（out =
#    itemsH），手机/平板同账；超高整条取整
#    不变。
# 净效果 = 面板高度行为回到 v1052（有几条
# 展开几条、最高到屏底、少时收缩）。
# 不退（wei 另行定的脱钩规矩、与恒高无关）：
# v1053 脱钩切断 3 处全保留——切 1) 比例：
# showLightPanel 入场 scale 手机横屏恒 1f +
# assertLightPanelBoxTopMargin 比例断言（进
# 横屏钉 1f、离开恢复）；切 2) 行数：light-
# NotifCardHeight 与 applyLightScrollCap 两
# 处 !lightPanelRecallMode 门控已摘、时光机
# 横屏走实测总高。圆角/透明度/宽度共享不变。
# 守界：仅非平板手机横屏受影响；竖屏/平板
# 横屏一字不动；v1050-v1052 其余口径（整高
# 框边距、摘要横屏 2 行、整条取整、零行）
# 全保留。验收以视觉为准（导出日志看不到
# SystemUI 行，同前）。
# versionName 2.5.9，versionCode 1054。
# ---- v1053 沿革见 build1053.sh 脚本头 ----
# ---- v1052 沿革见 build1052.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1054-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1054-classes /tmp/bb1054-dex /tmp/bb1054-stubs /tmp/bb1054-driver-classes /tmp/bb1054-driver-dex && mkdir -p /tmp/bb1054-classes /tmp/bb1054-dex /tmp/bb1054-stubs /tmp/bb1054-driver-classes /tmp/bb1054-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1054-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1054-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1054-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1054-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1054-driver-classes && $JDK/bin/jar --create --file /tmp/bb1054-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1054-driver-dex /tmp/bb1054-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1054-classes && $JDK/bin/jar --create --file /tmp/bb1054-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1054-dex /tmp/bb1054-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1054-apktool && cp -r $APKTOOL_DIR /tmp/bb1054-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1054/' /tmp/bb1054-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1054-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1054-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1054-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1054-base.apk")
zo = zipfile.ZipFile("/tmp/bb1054-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1054-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1054-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1054-unsigned.apk /tmp/bb1054-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1054-signed.apk /tmp/bb1054-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1054-signed.apk
cp /tmp/bb1054-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
