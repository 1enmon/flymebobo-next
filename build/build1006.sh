# v1006 / 2.5.6（只出测试包、不上线）：基线=v1005。
# 本版两件：① 借道通用唤醒（wei 点齐清单：摘
# 要/打标/识字/识图/心语/早报富化/信息核对）——
# v1004/v1005 的无脸唤醒只管语音证，本版推广到
# 借道全家。现状实锤（代码为准）：文字借道
# aicyAskInternal 带 ping 门（PONG ok=客户端已
# 建），Aicy 缺席/未就绪时 ≤3 秒判死回退 BYOK；
# 识图 aicyVisionBorrowTimed 同款 ping 门；手动
# 识别文字腿是 v809 定的无 ping 直问（15 秒摘槽
# 口径不动）。改法：新类 AicyWakeGate——跨进程
# 共用无脸唤醒闸（App 进程与 SystemUI 进程静态
# 字段不通气，靠 /sdcard/flymebobo/aicy_wake_
# stamp.txt 落盘戳对表，10 分钟节律与语音侧同
# 值；唤醒两路与 VoiceAnnouncer 同源：导出
# Provider 查询 + VoiceService 拉活）；语音侧只
# 在 wakeAicyFaceless 末尾补落一枚共用戳（原节
# 律/日志/证生命周期一字不动），借道侧敲门前查
# 戳不叠敲。NS 侧：ping 判不通 → borrowWake
# AndReady（单飞、唤醒只试一次、两路全灭立即回
# 退、10 秒有界窗口轮询 ping 等就绪、整段失败
# 后 3 分钟抑制防缺席时反复白等），就绪照常借、
# 不就绪按原口径回退（Key/本地规则）；活着时零
# 新增开销。直问腿不设门：存活戳（PONG ok/真
# 回包时落）过期时后台顺手敲一次门，本问 15 秒
# 口径不变，收益在回退摘要路线再问与后续请求。
# 日志锚点：Borrow wake why/fired/ready/not-
# ready/routes dead/suppress/join、AicyWakeGate
# wake via/skip (rate)。② 清欠账：音色页摘掉
# 微微/云舟「已验证」徽章（22 款已全验、徽章无
# 意义），VERIFIED_IDS/isVerified/TINT 一并退
# 役，其余样式不动。不动：面板/场景/光晕/播报
# 队列/证生命周期/其余一切。全程 FAIL-OPEN。
# ---- 以下沿革见 build1005.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v1006-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1006-classes /tmp/bb1006-dex /tmp/bb1006-stubs /tmp/bb1006-driver-classes /tmp/bb1006-driver-dex && mkdir -p /tmp/bb1006-classes /tmp/bb1006-dex /tmp/bb1006-stubs /tmp/bb1006-driver-classes /tmp/bb1006-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1006-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1006-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1006-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1006-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1006-driver-classes && $JDK/bin/jar --create --file /tmp/bb1006-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1006-driver-dex /tmp/bb1006-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1006-classes && $JDK/bin/jar --create --file /tmp/bb1006-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1006-dex /tmp/bb1006-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1006-apktool && cp -r $APKTOOL_DIR /tmp/bb1006-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 1006/' /tmp/bb1006-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1006-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1006-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1006-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1006-base.apk")
zo = zipfile.ZipFile("/tmp/bb1006-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1006-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1006-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1006-unsigned.apk /tmp/bb1006-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1006-signed.apk /tmp/bb1006-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1006-signed.apk
cp /tmp/bb1006-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
