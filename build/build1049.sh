# v1049 / 2.5.9 测试版（只出测试包、不上线）：
# 横屏面板自适应（v1045）真机不生效修复，只动
# BubbleWindow.java，竖屏路径一字未动。
#
# 根因（wei 在 2.5.8 正式版实测「好像不行」，
# 日志 BubbleNotify_54 对照代码坐实）：
# v1045 的可用高账（lightLandAvailScrollH）读
# 的是布局落定后的根/盒实测高，未落定时返回
# -1；而它唯一的执行点是 capLightScrollHeight
# / applyLightScrollCap 的 post——post 的执行
# 时机与首帧布局无序，赶在布局前跑时根高为 0、
# avail=-1 被当成「不夹」的终局落了公式全高，
# 且 -1 不在既有重试条件内（只重试公式 h<0）、
# 全场没有任何布局落定后的第二次重算——首次
# 横屏开面板与面板开着旋转（走配置变化重建、
# 新滚动层同理）都中招，面板照旧溢出、底条被
# 顶出屏外。代码自身的 v889 注也承认「open 帧
# 赶在 cap 的 post 落值之前时滚动层高还是过渡
# 值」，即 post 与布局无序是已知事实，v1045 偏
# 偏把终局押在这一次 post 上。
# 另注：导出日志在 wei 手机上结构性缺 SystemUI
# 进程行（FileLog 四路对 SystemUI 全堵，v1022
# 已实锤；日志 54 共 1126 行全是 app 进程行、
# Light panel open / Light rows budget /
# Light land fit 均 0 条），故 v1045 从未能从
# 导出日志验证过，本次以代码证据定根因。
#
# 修法（全在横屏门控内）：
# 1) capLightScrollHeight 的 post：横屏且根/盒
#    高为 0（未落定）时并入既有有界重试（≤5 次
#    ×50ms）等落定再落值；用尽仍未落定照旧落
#    公式值（不劣于旧行为）。
# 2) applyLightScrollCap 的 post 同治（其菜单
#    可用高钳同病），守卫放在钉位消费之前。
# 3) 新增 armLightLandRecap：与几何对账同挂
#    法的一次性 OnGlobalLayoutListener，在两处
#    重建落点（早退分支与主建路）挂上——布局落
#    定后仍横屏且盒/滚动层未换，就以 cap 本函
#    数补夹一次（仍是 v894 唯一写手，不另开写
#    口；先摘监听后跑，不自激）。
# 平板口径注记：v1045 判据只有窗口边界宽>高、
# 不分平板/非平板，平板横屏走同一账——本版不
# 动平板行为（wei 定：修法范围以非平板横屏为
# 准）。
# versionName 2.5.9，versionCode 1049。
# ---- v1048 沿革见 build1048.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1049-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1049-classes /tmp/bb1049-dex /tmp/bb1049-stubs /tmp/bb1049-driver-classes /tmp/bb1049-driver-dex && mkdir -p /tmp/bb1049-classes /tmp/bb1049-dex /tmp/bb1049-stubs /tmp/bb1049-driver-classes /tmp/bb1049-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1049-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1049-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1049-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1049-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1049-driver-classes && $JDK/bin/jar --create --file /tmp/bb1049-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1049-driver-dex /tmp/bb1049-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1049-classes && $JDK/bin/jar --create --file /tmp/bb1049-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1049-dex /tmp/bb1049-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1049-apktool && cp -r $APKTOOL_DIR /tmp/bb1049-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1049/' /tmp/bb1049-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1049-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1049-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1049-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1049-base.apk")
zo = zipfile.ZipFile("/tmp/bb1049-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1049-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1049-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1049-unsigned.apk /tmp/bb1049-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1049-signed.apk /tmp/bb1049-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1049-signed.apk
cp /tmp/bb1049-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
