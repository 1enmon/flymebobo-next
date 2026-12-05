# v1019 / 2.5.8 测试版首条（只出测试包、不上线）：
# 恢复并修好「功耗统计」。v1014 首版真机全行 0 的
# 账本版查清（wei 日志 BubbleNotify_16 v1015 段）：
# 合格事件齐全（22:42:58 Posted、22:43:00 与
# 22:56:10 两条语音 stage=done、22:56 打标）而页
# 面全 0、全日志零 PowerStats 痕迹——v1014 落盘走
# 「FileLock 跨进程串行 + 读-改-写」，/sdcard 的
# FUSE 不支持文件锁，tryLock 必抛错被静默吞，每
# 次落盘必败、增量永远加回内存、文件从未生成；
# 且 v1014 全程无一条日志，坏了也看不见。后按
# wei 令整套摘除（v1017），本版按 wei 改令恢复：
# ① PowerStats/PowerStatsActivity 自回收站恢复
# （v1016 未入库的落盘重做稿：只追加 journal 流
# 水、不加锁不读改写，页面聚合读；8 天折 base）；
# ② 九处埋点按单一漏斗重埋并逐一对位运行路径：
# NS Posted 行后 noteNotif、aicyAskInternal 与
# aicyVisionBorrowTimed 的 sendBroadcast 前
# noteAiBorrow、aiChatOnce/aiChatOnceVision 的
# HTTP 发送段 attempt==0 noteAiKey、BubbleWindow
# 面板 addView 成功后 notePanel、VoiceAnnouncer
# workerLoop 在 deliver 后 via 非 none 且非试听
# noteVoice（毫秒由两腿回填 lastPlayedMs：直连
# 按 PCM 字节/48000、系统按 speak→闩间隔）、
# AicyWakeGate.stampShared noteWake、
# DownloadTracker.onFrame 新 key 首帧
# noteDownload；③ 补静默尾巴：首个未落盘增量武
# 装一发一次性延迟落盘（到间隔边界自触发，非轮
# 询），页面打开必读到真数；④ 可观测三锚点：
# armed（每进程首次记账）/flush（每次落盘）/
# page read（页面每次读取，目录+今日/累计八
# 项），失败 err 节流留痕；⑤ Manifest 声明、
# 「数据与关于」卡入口行（检查更新与关于轻气泡
# 之间）、设置搜索登记（功耗/电量/耗电/电池）恢
# 复。页面版式与系数口径照 v1014 定稿不动。
# versionName 2.5.8，versionCode 1019。
# ---- 以下沿革见 build1012.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1019-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1019-classes /tmp/bb1019-dex /tmp/bb1019-stubs /tmp/bb1019-driver-classes /tmp/bb1019-driver-dex && mkdir -p /tmp/bb1019-classes /tmp/bb1019-dex /tmp/bb1019-stubs /tmp/bb1019-driver-classes /tmp/bb1019-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1019-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1019-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1019-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1019-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1019-driver-classes && $JDK/bin/jar --create --file /tmp/bb1019-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1019-driver-dex /tmp/bb1019-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1019-classes && $JDK/bin/jar --create --file /tmp/bb1019-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1019-dex /tmp/bb1019-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1019-apktool && cp -r $APKTOOL_DIR /tmp/bb1019-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1019/' /tmp/bb1019-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1019-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1019-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1019-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1019-base.apk")
zo = zipfile.ZipFile("/tmp/bb1019-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1019-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1019-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1019-unsigned.apk /tmp/bb1019-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1019-signed.apk /tmp/bb1019-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1019-signed.apk
cp /tmp/bb1019-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
