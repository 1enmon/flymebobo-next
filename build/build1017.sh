# v1017 / 2.5.7 修复包（正式版版本号，发布包）：基线=
# 已提交 2.5.7（v1012，4048d42）+ v1013 + v1015 工作
# 树。wei 2026-12-04 23:02 定：2.5.7 修复包上传——
# ① v1013 机器人回话修复（RobotTool 结果类形状验
# 收+克隆真结果+绝不回 null+3 秒重复派发保险丝，
# 沿革见 build1013.sh 脚本头）；
# ② v1015 手动识别三刀+忙碌药丸贴边（全链 25s 总
# 闸/直连腿 15s->7s/残缺 JSON 抢救/药丸边缘 solo，
# 沿革见 build1015.sh 脚本头）；
# ③ **去掉功耗统计**（wei 23:02 追加令）：v1014 全
# 套整体移除——PowerStats.java/PowerStatsActivity
# .java 删除、Manifest .PowerStatsActivity 声明摘
# 除、MainActivity 设置入口行与设置搜索登记摘除、
# 五文件（NotificationService/BubbleWindow/Voice-
# Announcer/AicyWakeGate/DownloadTracker）全部计数
# 埋点与 VoiceAnnouncer 的 lastPlayedMs 回填一并摘
# 净（grep PowerStats/powerstats 零残留）；中途被叫
# 停的 v1016（功耗统计修复）半成品随之清干净——摘
# 除后 git diff 相对 4048d42 只剩 RobotTool/Notifi-
# cationService/BubbleWindow 三文件。运行时已生成
# 的 /sdcard/flymebobo/power-*.txt 不处理。
# versionName 保持 2.5.7，versionCode 1017。
# ---- 以下沿革见 build1012.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.7-v1017.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1017-classes /tmp/bb1017-dex /tmp/bb1017-stubs /tmp/bb1017-driver-classes /tmp/bb1017-driver-dex && mkdir -p /tmp/bb1017-classes /tmp/bb1017-dex /tmp/bb1017-stubs /tmp/bb1017-driver-classes /tmp/bb1017-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1017-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1017-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1017-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1017-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1017-driver-classes && $JDK/bin/jar --create --file /tmp/bb1017-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1017-driver-dex /tmp/bb1017-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1017-classes && $JDK/bin/jar --create --file /tmp/bb1017-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1017-dex /tmp/bb1017-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1017-apktool && cp -r $APKTOOL_DIR /tmp/bb1017-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.7/' -e 's/versionCode: 538/versionCode: 1017/' /tmp/bb1017-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1017-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1017-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1017-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1017-base.apk")
zo = zipfile.ZipFile("/tmp/bb1017-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1017-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1017-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1017-unsigned.apk /tmp/bb1017-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1017-signed.apk /tmp/bb1017-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1017-signed.apk
cp /tmp/bb1017-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
