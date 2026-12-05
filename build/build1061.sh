# v1061 / 2.5.9 测试版（只出测试包、不上线）：
# 借道异常主动提醒（预览 borrow-alert-preview 定稿，
# 2.5.9 四件之二、现队首），叠在 v1060 树上。
#
# 先行清理核查：上一版关键词规则施工代理被叫停后，
# 全树 git diff 逐项审过——无任何关键词规则残留
# （命中的两处「关键词」字面量是 v1059 改名的搜索
# 同义词注释），diff 与 v1058–v1060 沿革逐项对齐，
# 无需回退、树即 v1060 口径。
#
# 本版内容：
#  1) 新类 BorrowAlert（App 进程评估，只读体检
#     账）：证临期（剩余 ≤3 天）/证已过期/借道断开
#     （唤醒失败证据连续 2 次确认才算）/连续失败
#     （今日失败 ≥5 且最近连败 ≥3）四种判定，与
#     BorrowHealth 同源（证余量 tokenExp 优先、
#     BizTokenStore 回落，与体检页同口径），不发
#     请求、不耗额度。BorrowHealth 加 lastOkAt
#     （成败时序）并在 writeFile 唯一收口挂
#     afterLedger 钩——账一变就重评。
#  2) 防扰记账（borrow_alert.txt，BorrowAlert 独
#     占）：边沿触发；同一异常 24 小时最多闪 2
#     轮；临期每张证只闪 1 轮；点开看过体检详情
#     （jumpToHealthDetail 挂 markSeen）后降为只
#     留条；任意一次借道成功即撤条（恢复不另发
#     通知）。预览「自带 Key 也坏了文案升级」一
#     条未做：Key 健康没有与体检同源的实时信号
#     （只有设置页手动测试记录），不硬凑——已在
#     回报里列明。
#  3) 显示（BubbleWindow）：告知条钉面板顶部、
#     信息卡上方（临期琥珀条 + 异常红条，可同
#     时在场），点条经 jumpHealth extra 直达 Ai
#     卡体检详情；呼吸灯异常闪 = 强制琥珀 +
#     双闪一停 ×6 周期约 9.6 秒一轮。本地门：
#     免打扰开→不闪只留条（待办销）；场景中→
#     不闪、出场补闪；夜间 23–7 点→不闪只留条
#     （「夜间也闪灯」开则放行）；音乐流转中→
#     不插队、停了再闪；药丸正亮/面板正开/息屏
#     锁屏→攒着，refresh/出场等恢复点重试。闪
#     期间暂停呼吸、applyLightDotPos 不许抢签
#     色/底纹，收尾走现行收口恢复。
#  4) 开关：Ai 卡体检块内两行（与体检同组）——
#     「借道异常主动提醒」默认开、「夜间也闪
#     灯」默认关（FeatureFlags borrowAlert /
#     borrowAlertNight）。「立即体检」收尾顺带
#     重评刷新告知条。
#  5) 预览待定点取的推荐默认：临期阈值 3 天；
#     异常闪固定琥珀（不跟所选灯色）；夜间默认
#     只留条不闪（另有开关）；告知条只留面板、
#     不同步主页体检摘要卡。
# 改动文件：BorrowAlert（新）/ BorrowHealth /
# FeatureFlags / NotificationService（广播常
# 量）/ XposedEntry（过滤+分发）/ BubbleWindow /
# MainActivity。
# versionName 2.5.9，versionCode 1061。
# ---- v1060 沿革见 build1060.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1061-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1061-classes /tmp/bb1061-dex /tmp/bb1061-stubs /tmp/bb1061-driver-classes /tmp/bb1061-driver-dex && mkdir -p /tmp/bb1061-classes /tmp/bb1061-dex /tmp/bb1061-stubs /tmp/bb1061-driver-classes /tmp/bb1061-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1061-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1061-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1061-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1061-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1061-driver-classes && $JDK/bin/jar --create --file /tmp/bb1061-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1061-driver-dex /tmp/bb1061-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1061-classes && $JDK/bin/jar --create --file /tmp/bb1061-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1061-dex /tmp/bb1061-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1061-apktool && cp -r $APKTOOL_DIR /tmp/bb1061-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1061/' /tmp/bb1061-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1061-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1061-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1061-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1061-base.apk")
zo = zipfile.ZipFile("/tmp/bb1061-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1061-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1061-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1061-unsigned.apk /tmp/bb1061-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1061-signed.apk /tmp/bb1061-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1061-signed.apk
cp /tmp/bb1061-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
