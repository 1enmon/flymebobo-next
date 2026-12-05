# v1058 / 2.5.8 测试版（只出测试包、不上线）：
# 语音播报接临时静默闸，叠在 2.5.8 修复包
# v1057（build1057fix.sh）树上。改动三文件：
# VoiceAnnouncer.java / BubbleWindow.java /
# NotifData.java。
#
# 背景（已查实）：TempSilence 只管画面侧
# （BubbleWindow.onNotification 闸门处
# shouldQueue 排队、suppressionOn 管 flush），
# VoiceAnnouncer 全文无 TempSilence 引用——
# 临时静默期间摘要/心语/主动提醒/早报等播报
# 照常出声，wei 指出并令「补上」。
#
# 做法（对齐 v1029 耳机门）：
# 1) VoiceAnnouncer 出口漏斗与耳机门同层
#    （锁屏门之后、去重之前）接入新门
#    tempSilenceGatePass，workerLoop 交付前
#    （耳机门复查之后）再复查一次——静默中途
#    开启则丢弃待播；丢弃不占去重名额，日志
#    锚「Voice gate temp-silence drop」（交付
#    复查带 (at delivery) 后缀）。
# 2) 判定借画面侧同一本账、不另立一套：
#    带源通知的条目（到达/消息节点，Bubble-
#    Window 调用点把 NotifData 递进 speak 四
#    参版 / speakArrivalMerged）问 TempSilence
#    .shouldQueue 对该通知的结论——普通通知
#    静默期被排队 → 不播；来电突破与音乐/下
#    载/实况豁免都在 shouldQueue 内部 → 照常
#    播；无源条目（摘要/心语/主动提醒/早报）
#    问全局压制结论 suppressionOn。
# 3) 连发/@我突破在画面侧是闸门层放行、不在
#    shouldQueue 内部——NotifData 新增标记
#    gateBrokeThrough：临时静默闸门 brk 分支
#    给触发条目置位、onGateBreakThrough 给顺
#    带补弹的同发送者已排队条目置位，播报门见
#    标记即与画面侧同口径放行。
# 4) 试听豁免（NODE_TEST，用户主动点，与耳
#    机门同口径）；NODE_DOWNLOAD 不走本门
#    （其源恒为 shouldQueue 豁免的下载类、画
#    面侧照常弹）。
# 5) 判定异常按放行处理（播报链全程 fail-
#    open 老规矩）；临时静默关着时两道判定恒
#    放行、Item 仅多带一个 src 引用，行为与
#    v1057 一致。验证码红线等既有漏斗顺序不
#    动（本门紧贴耳机门之后）。
# versionName 2.5.8，versionCode 1058。
# ---- v1057 沿革见 build1057fix.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1058-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1058-classes /tmp/bb1058-dex /tmp/bb1058-stubs /tmp/bb1058-driver-classes /tmp/bb1058-driver-dex && mkdir -p /tmp/bb1058-classes /tmp/bb1058-dex /tmp/bb1058-stubs /tmp/bb1058-driver-classes /tmp/bb1058-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1058-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1058-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1058-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1058-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1058-driver-classes && $JDK/bin/jar --create --file /tmp/bb1058-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1058-driver-dex /tmp/bb1058-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1058-classes && $JDK/bin/jar --create --file /tmp/bb1058-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1058-dex /tmp/bb1058-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1058-apktool && cp -r $APKTOOL_DIR /tmp/bb1058-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1058/' /tmp/bb1058-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1058-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1058-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1058-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1058-base.apk")
zo = zipfile.ZipFile("/tmp/bb1058-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1058-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1058-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1058-unsigned.apk /tmp/bb1058-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1058-signed.apk /tmp/bb1058-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1058-signed.apk
cp /tmp/bb1058-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
