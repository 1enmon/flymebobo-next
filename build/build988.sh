# v988 / 2.5.6（只出测试包、不上线）：基线=v987
# （下载链重设计 P2 已交付）。本版主体 = 下载链重
# 设计 P3（双路收口 + 保活瘦身）：①hook 侧下载只
# 剩藏栏判定——藏栏分支不再 onPosted 喂卡、
# onPosted 不再算下载百分比（data.downloadPct 恒
# -1）、轻气泡下下载不从 hook 路交付 BubbleWindow；
# 下载卡只吃 NS 成品帧（ACTION_NOTIFY intake +
# DownloadTracker 的 ACTION_DOWNLOAD 帧）。判定本
# 身（DownloadSignal）保留：KeepDecision / ongoing
# 豁免 / 推送撤除豁免照常用。②KeepAlive 诊断探
# 针整套下线（调用点 + scheduleKeepAliveProbe 删
# 净；RemoveReason 行保留）。③藏栏日志按 key 每
# 分钟聚合一行（suppressed=N），不再每帧一行。
# 藏栏条件与 KeepDecision 公式不动。不做 P4/P5
# （韧性/规则线上层）。
# ---- 以下沿革见 build987.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v988-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb988-classes /tmp/bb988-dex /tmp/bb988-stubs /tmp/bb988-driver-classes /tmp/bb988-driver-dex && mkdir -p /tmp/bb988-classes /tmp/bb988-dex /tmp/bb988-stubs /tmp/bb988-driver-classes /tmp/bb988-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb988-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb988-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb988-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb988-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb988-driver-classes && $JDK/bin/jar --create --file /tmp/bb988-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb988-driver-dex /tmp/bb988-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb988-classes && $JDK/bin/jar --create --file /tmp/bb988-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb988-dex /tmp/bb988-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb988-apktool && cp -r $APKTOOL_DIR /tmp/bb988-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 988/' /tmp/bb988-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb988-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb988-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb988-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb988-base.apk")
zo = zipfile.ZipFile("/tmp/bb988-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb988-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb988-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb988-unsigned.apk /tmp/bb988-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb988-signed.apk /tmp/bb988-aligned.apk
$BT/apksigner verify --verbose /tmp/bb988-signed.apk
cp /tmp/bb988-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
