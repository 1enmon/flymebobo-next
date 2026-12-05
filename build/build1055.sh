# v1055 / 2.5.9 测试版（只出测试包、不上线）：
# 横屏今日卡（信息卡）两态落地，只动
# BubbleWindow.java，叠在 v1054 树上。
#
# wei 定案（预览 landscape-infocard-
# redesign-preview.html 已过目、亲点）：
# 缩小态取乙案·两行条，落点定顶部（先说
# 底栏上方、后改定顶部，以顶部为准）。
# 1) 无通知态：横屏今日卡保持现行完整卡
#    （顶部、全形态），一字不改——本版分支
#    只在 lightLandNotifRowCount()>0 时进。
# 2) 有通知态（缩小态）：今日卡切两行透
#    明条，仍在面板顶部。第一行 时间（收
#    小一档加粗）+日期·农历同排、天气靠
#    右（温度加粗琥珀+天气词+空气数字，
#    wxAqiText 现行口径）；第二行 头像+
#    摘要（今日一句共享槽、横屏 2 行封顶
#    同 v1050）。去卡底/描边/分隔线/大字
#    号：容器不设背景、文字直贴面板底色。
#    通知区在条下方按 v1054 高度口径展开。
# 3) 切换时机：随面板重建（栈变化/旋转）
#    ——首条通知到达切条、全部清空恢复全
#    卡、只剩 1 条保持条（有行即条无行即
#    卡）；只换布局、无折叠动画（折叠案
#    已取消）。
# 4) 信息保全：时间/日期/温度/摘要两态都
#    在；砍序落法——城市区间不进条（序
#    1）、天气尾空气数字先于天气词被省略
#    （序 2 先于 5）、日期弹性宽尾部农历
#    先被省略（序 3）、摘要 2 行封顶挤压
#    时尾部截断（序 4）。
# 5) 实现点：复用现卡容器与同一出口（新
#    增 buildLightTodayStripLand 另建条内
#    容、非缩放现卡）；lightTodayFullForm
#    仍记真（沉底计数行/全部清除行等面板
#    脚手架与全卡同口径、只换卡本体）；
#    todayWxBgActive 记假（条无背景层）；
#    信息卡分页区不进条；今日卡按当态实
#    测高入面板高度账（固定件实测口径不
#    变）；音乐/便签相对顺序不变、条仍居
#    最上（lightTodayCardView 同一引用）。
# 守界：仅非平板手机横屏（lightLand-
# PhoneNow 门）；竖屏今日卡与面板一字不
# 动；平板横屏不动。验收以视觉为准（导
# 出日志看不到 SystemUI 行，同前）。
# versionName 2.5.9，versionCode 1055。
# ---- v1054 沿革见 build1054.sh 脚本头 ----
# ---- v1053 沿革见 build1053.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1055-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1055-classes /tmp/bb1055-dex /tmp/bb1055-stubs /tmp/bb1055-driver-classes /tmp/bb1055-driver-dex && mkdir -p /tmp/bb1055-classes /tmp/bb1055-dex /tmp/bb1055-stubs /tmp/bb1055-driver-classes /tmp/bb1055-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1055-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1055-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1055-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1055-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1055-driver-classes && $JDK/bin/jar --create --file /tmp/bb1055-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1055-driver-dex /tmp/bb1055-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1055-classes && $JDK/bin/jar --create --file /tmp/bb1055-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1055-dex /tmp/bb1055-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1055-apktool && cp -r $APKTOOL_DIR /tmp/bb1055-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1055/' /tmp/bb1055-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1055-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1055-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1055-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1055-base.apk")
zo = zipfile.ZipFile("/tmp/bb1055-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1055-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1055-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1055-unsigned.apk /tmp/bb1055-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1055-signed.apk /tmp/bb1055-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1055-signed.apk
cp /tmp/bb1055-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
