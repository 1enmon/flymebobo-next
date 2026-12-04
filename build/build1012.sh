# v1012 / 2.5.6（只出测试包、不上线）：基线=v1011。
# 本版一件（wei 2026-12-04 19:35 定）：「早报
# 与消息提醒」卡内「语音播报」小节十四行摊开
# 太长，改点击展开组（纯 UI 结构调整，播报行
# 为零变化）。改动只在 MainActivity：
# ① v1007 的小节标题行（13sp 灰字组标）退役，
# 改同页折叠组口径的定制组头一行：左「语音播
# 报」标题（14sp 粗，同 buildFoldGroupHead）
# + 总开关 + 中心旋转箭头（buildExpandChev-
# ron）。总开关本体改走 buildSwitch(voiceFea-
# ture, head) 同一构建——键 voiceAnnounce 的
# 落盘/广播/拨动后 refreshVoiceLinkage 与原
# buildSubSwitch 开关行一字不差（原行除开关
# 本体外只有标题/副文案，标题进组头、副文案
# 随组头形态退役）；开关挂组头、收起状态照样
# 可拨（开关自理点击、不冒泡到组头），点组头
# 其余区域切换展开。
# ② 其余十三行（借道优先/锁屏播报/范围七档/
# 详细程度 chips/试听/音色/语速/音调，连各自
# 分隔线、含原总开关行下那条）原位原序全收
# 进 voiceFoldBlock（buildFoldGroupBlock，
# 默认 GONE）；字段 voiceFoldBlock/voiceFold-
# Chev/voiceFoldOpen 同其余折叠组存法（内存
# boolean[]、默认收起、不落盘），setter
# setVoiceFoldExpanded 与组头点按、搜索跳转
# （expandCard 新增 "voicefold"：先 expand-
# Card "remind" 再展开本组）共用。块容器不
# 登记置灰（块内各行照旧各自登记 refresh-
# VoiceLinkage/voiceChildRows，防双重压暗）；
# searchTargets 登记不变（remindVoice 改指组
# 头，其余仍指各行本体）。父卡其余行（早报/
# 昨日回顾/消息提醒等）一律未动。
# ---- 以下沿革见 build1011.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v1012-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1012-classes /tmp/bb1012-dex /tmp/bb1012-stubs /tmp/bb1012-driver-classes /tmp/bb1012-driver-dex && mkdir -p /tmp/bb1012-classes /tmp/bb1012-dex /tmp/bb1012-stubs /tmp/bb1012-driver-classes /tmp/bb1012-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1012-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1012-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1012-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1012-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1012-driver-classes && $JDK/bin/jar --create --file /tmp/bb1012-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1012-driver-dex /tmp/bb1012-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1012-classes && $JDK/bin/jar --create --file /tmp/bb1012-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1012-dex /tmp/bb1012-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1012-apktool && cp -r $APKTOOL_DIR /tmp/bb1012-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 1012/' /tmp/bb1012-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1012-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1012-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1012-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1012-base.apk")
zo = zipfile.ZipFile("/tmp/bb1012-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1012-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1012-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1012-unsigned.apk /tmp/bb1012-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1012-signed.apk /tmp/bb1012-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1012-signed.apk
cp /tmp/bb1012-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
