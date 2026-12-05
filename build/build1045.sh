# v1045 / 2.5.8 测试版（只出测试包、不上线）：
# 修横屏面板高度溢出（wei 2026-12-06 00:37 横屏
# 截图 + 口径「一条正常显示，多条就会异常」）。
# 全部改动只在 BubbleWindow。
#
# 根因（审计钉死）：面板总高从没跟屏高对过账——
# 通知列表视口高由 lightNotifCardHeight 纯计数公
# 式定（行数预算 base 5 − 每卡 2 行、夹 1..5，×
# 单行实测高），全程没有屏高项；唯一有过的可用
# 高钳（v875 lightPanelScrollAvail）已在 v894 退
# 役（当年死因：把固定件按 UNSPECIFIED 重测、量
# 不准致视口忽高忽矮），退役注释留的假设是「总
# 高不溢屏靠行数预算本身」——只在竖屏高屏成立。
# 横屏屏高减半、今日卡（信息卡）又占去近半屏，
# 固定件 + 最高 5 行视口远超盒的可用高（盒高被
# 根 FrameLayout 按屏高 AT_MOST 夹住、顶 margin
# 再吃一截）：纵向 LinearLayout 顺序排，沉底计
# 数行（底条）被排到盒底之外不可见，滚动层保
# 持显式公式高、其末行在屏边被切一半。一条通
# 知时总高恰够，故「一条正常、多条异常」。
#
# 修法（wei 口径终版：横屏自动取大小、不写死
# 条数；他给的「普通 2 条 / 大卡 1 张」只是他手
# 机上的预期值、作验收对照不作常量）：
# 1) lightLandAvailScrollH：横屏可用高运行时现
#    算——根实测高 − 导航栏 inset − 盒顶偏移 −
#    盒上下 padding − 盒内全部固定件（今日卡/
#    音乐/便签/全部清除行/提示行/时光机入口行/
#    沉底计数行）的布局后实测高（getHeight+mar-
#    gin，不重测，避 v875 病根）。底条在账里先
#    扣先留：其空间先天保留，通知区只用剩下的。
#    非横屏/未落定返回 -1 不夹。
# 2) clampLightScrollHLand：公式高超可用高时按
#    单位高整条向下取整（fit=(avail+尾间隔)/单
#    位高；普通尾间隔 0、大卡单位高含一份间隔
#    整卡取整），半条不露、多出卡内滚；连一整
#    条都装不下时退可用高本身（底条保留优先于
#    整条，首行半露可滚）。挂进两个视口写手：
#    capLightScrollHeight 的 post（主路）与
#    applyLightScrollCap（菜单路，撑高目标再过
#    一遍 avail——长按菜单等展开物同样不得占用
#    底条）。日志锚 Light land fit。
# 3) 旋转：onConfigurationChanged 面板开着时整
#    表重建，按新方向重算（旧方向视口高不带过
#    来）。
# 竖屏：clamp 首行横屏门控、avail 恒 -1，公式与
# 落值一字不动；大卡竖屏同理不动。
# versionName 2.5.8，versionCode 1045。
# ---- v1044 沿革见 build1044.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1045-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1045-classes /tmp/bb1045-dex /tmp/bb1045-stubs /tmp/bb1045-driver-classes /tmp/bb1045-driver-dex && mkdir -p /tmp/bb1045-classes /tmp/bb1045-dex /tmp/bb1045-stubs /tmp/bb1045-driver-classes /tmp/bb1045-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1045-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1045-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1045-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1045-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1045-driver-classes && $JDK/bin/jar --create --file /tmp/bb1045-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1045-driver-dex /tmp/bb1045-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1045-classes && $JDK/bin/jar --create --file /tmp/bb1045-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1045-dex /tmp/bb1045-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1045-apktool && cp -r $APKTOOL_DIR /tmp/bb1045-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1045/' /tmp/bb1045-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1045-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1045-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1045-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1045-base.apk")
zo = zipfile.ZipFile("/tmp/bb1045-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1045-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1045-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1045-unsigned.apk /tmp/bb1045-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1045-signed.apk /tmp/bb1045-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1045-signed.apk
cp /tmp/bb1045-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
