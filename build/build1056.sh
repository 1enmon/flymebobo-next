# v1056 / 2.5.9 测试版（只出测试包、不上线）：
# 三项挂钩加回去——撤销 v1053 的三处脱钩
# 切断，只动 BubbleWindow.java，叠在
# v1055 树上。
#
# wei 口径（逐字）：「三项挂钩」「加回去」
# 「横屏比例这些」——改主意了：横屏的比例
# 这些重新跟竖屏设置挂钩，v1053 脱钩作废。
#
# 还原清单（逐处对 build1053 切断清单反向）：
# 还 1a) 比例·入场动画：showLightPanel 的
#    styleScale 原 v1053 改手机横屏恒 1f——
#    恢复无条件读 FeatureFlags.lightPanel-
#    ScalePct()（横竖同口径）。
# 还 1b) 比例·旋转残留：assertLightPanel-
#    BoxTopMargin 内的比例脱钩断言整段摘
#    除——横屏支的「钉 1f」段与 else 支的
#    「离开恢复设定值」段一并摘；盒缩放横
#    竖一致、由开面板动画终点管，本断言只
#    余边距接管（v1051 整高框边距不变）。
# 还 2) 行数·时光机残留：lightNotifCard-
#    Height 与 applyLightScrollCap 两处恢
#    复 !lightPanelRecallMode 门控——时光
#    机在手机横屏回到公式行数口径（light-
#    NotifCardHeight 回落下方公式段、apply-
#    LightScrollCap 回 else 公式路），与竖
#    屏同规、读行数滑杆定高；非时光机横屏
#    仍走 v1052 实测总高不变。
# 其余全不动：v1054 高度行为（有几条展开
# 几条/最高到屏底/少时收缩）、v1055 今日
# 卡两态、整高框边距公式、整条取整/半条
# 不露/零行、圆角/透明度/宽度共享，全保
# 留。守界：竖屏/平板横屏一字不动。验收
# 以视觉为准（导出日志看不到 SystemUI
# 行，同前）。
# versionName 2.5.9，versionCode 1056。
# ---- v1055 沿革见 build1055.sh 脚本头 ----
# ---- v1054 沿革见 build1054.sh 脚本头 ----
# ---- v1053 沿革见 build1053.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1056-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1056-classes /tmp/bb1056-dex /tmp/bb1056-stubs /tmp/bb1056-driver-classes /tmp/bb1056-driver-dex && mkdir -p /tmp/bb1056-classes /tmp/bb1056-dex /tmp/bb1056-stubs /tmp/bb1056-driver-classes /tmp/bb1056-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1056-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1056-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1056-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1056-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1056-driver-classes && $JDK/bin/jar --create --file /tmp/bb1056-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1056-driver-dex /tmp/bb1056-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1056-classes && $JDK/bin/jar --create --file /tmp/bb1056-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1056-dex /tmp/bb1056-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1056-apktool && cp -r $APKTOOL_DIR /tmp/bb1056-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1056/' /tmp/bb1056-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1056-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1056-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1056-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1056-base.apk")
zo = zipfile.ZipFile("/tmp/bb1056-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1056-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1056-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1056-unsigned.apk /tmp/bb1056-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1056-signed.apk /tmp/bb1056-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1056-signed.apk
cp /tmp/bb1056-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
