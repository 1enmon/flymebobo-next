# v1014 / 2.5.8 第二条（只出测试包、不上线）：基线=
# v1013 工作树。本版一件（wei 2026-12-04 22:13 提、
# 22:16 点头，预览 power-stats-preview.html 定稿）：
# 新增「功耗统计」。口径 wei 定死：系统按宿主记账、
# 模块无独立电量户头——主数是活动量（模块自记真
# 数），毫安时是经验系数换算的估算且带「估算」标。
# 新增 PowerStats（记账+落盘+系数表：通知 0.009/
# 面板 0.030/AI 0.100/播报秒 0.025/唤醒 0.050/下
# 载 0.080 mAh，经验值）与 PowerStatsActivity
# （照预览版式：头卡估算+口径小字/今日·累计切换/
# 六行活动量/近 7 天柱图/清零带确认/底部口径）。
# 记账点全在单一漏斗：NS onNotificationPosted 到
# 达口、BubbleWindow 面板 addView 成功处、NS
# aicyAskInternal 与 aicyVisionBorrowTimed 的
# ASK 真发送前（借道）、aiChatOnce/aiChatOnce
# Vision 的 HTTP 发送段（Key）、VoiceAnnouncer
# 工作线程真出声后（次数+实际播放毫秒：直连腿按
# PCM 字节折算、系统腿按 utterance 起止量，试听
# 不记）、AicyWakeGate.stampShared 落戳点（两腿
# 真敲门共用）、DownloadTracker.onFrame 新 key
# 首帧（受理）。存储与昨日回顾同路 /sdcard/
# flymebobo 按日文件 power-day-*.txt + power-
# total.txt 累计，内存增量节流落盘（30 件或 15
# 秒，文件锁跨进程串行），无定时器/无 wakelock。
# 入口在设置页「数据与关于」卡（检查更新与关于轻
# 气泡之间）+ 设置搜索登记。Manifest 加
# PowerStatsActivity。其余一律未动。
# ---- 以下沿革见 build1013.sh 脚本头 ----
# v1013 / 2.5.8 首条（只出测试包、不上线）：基线=已提交的
# 2.5.7（v1012，4048d42）。本版一件（wei 2026-12-04 22:05
# 截图 + BubbleNotify_11 日志实锤）：修机器人工具的回话腿。
# 病根：c0 本名在 Aicy 13.0.87 被 ToolSelectionFunnel 顶名
# （首字段 int、无 boolean 字段），RobotTool.resolveC0Class
# 照名直取从不过形状验收 -> 旧三路构造（写死 14 参尾 mask /
# 15 参前 mask / Unsafe）对着冒名类全灭 -> 回 null -> Aicy
# 按工具调用失败处理：重复调用一次（任务派两遍）再念假失败
# 话术「任务机器人这次没能启动」。改动只在 RobotTool：
# ① 结果类解析改形状验收制（isResultClassShape：首字段
# boolean + 次字段 String 的位置形状 + 构造器头验收）：
# 本名只作提示（不过形状打 impostor 自报跳过）、
# noteResultClass 加形状门（防 Object 毒化）、真类靠
# tool 包 dex 形状扫描定（13.0.87 实锤 a0：14 属性，
# {a 布尔, b 正文, c Map 元数据, ...}），候选列逐个试构造；
# ② 构造路线重排：克隆真结果（注册成功后在原生工具执行
# 方法上挂捕获钩，偷第一个真结果对象逐字段照抄换芯）->
# 前导 mask 序列化构造 -> 尾随 mask 默认值构造（参数数与
# mask 按签名现算，含 DefaultConstructorMarker 变体）->
# 主构造智能默认（枚举首常量/同型单例/空集合）-> Unsafe
# 直写（垫空集合/枚举/单例）；每条过回读验收，命中锁定
# 缓存构造器；
# ③ 红线：形状类在手时验收不过也交 Unsafe 裸实例，绝不
# 再回 null（日志打 DEGRADED 明示）；
# ④ 保险丝（次生灾害防复发，非根因）：同 pkg+instruction
# 3 秒内重复调用且上次已受理成功 -> 不二次派发，回同一份
# 成功结果，日志打 fuse 明示；上次失败不拦。
# 注册/注入/派发/ACK 口径一律未动。
# ---- 以下沿革见 build1012.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.7-v1014-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1014-classes /tmp/bb1014-dex /tmp/bb1014-stubs /tmp/bb1014-driver-classes /tmp/bb1014-driver-dex && mkdir -p /tmp/bb1014-classes /tmp/bb1014-dex /tmp/bb1014-stubs /tmp/bb1014-driver-classes /tmp/bb1014-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1014-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1014-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1014-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1014-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1014-driver-classes && $JDK/bin/jar --create --file /tmp/bb1014-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1014-driver-dex /tmp/bb1014-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1014-classes && $JDK/bin/jar --create --file /tmp/bb1014-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1014-dex /tmp/bb1014-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1014-apktool && cp -r $APKTOOL_DIR /tmp/bb1014-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.7/' -e 's/versionCode: 538/versionCode: 1014/' /tmp/bb1014-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1014-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1014-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1014-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1014-base.apk")
zo = zipfile.ZipFile("/tmp/bb1014-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1014-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1014-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1014-unsigned.apk /tmp/bb1014-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1014-signed.apk /tmp/bb1014-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1014-signed.apk
cp /tmp/bb1014-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
