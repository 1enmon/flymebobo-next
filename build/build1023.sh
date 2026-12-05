# v1023 / 2.5.8 测试版第五包（只出测试包、不上线）：
# 实现「借道体检」（预览 borrow-health-preview
# 定稿、wei 点头；口径全是 wei 逐条定过的）：
# ① 主页摘要卡：主页（homeRoot）顶栏下紧凑白卡
# ——总状态点+「AI 通道体检」+箭头、四小点一行
# （借道/Key/Agent 供血/机器人换供血）+一句总
# 评（实况生成）；点整卡切设置页+展开 Ai 卡
# 「AI 通道」组+滚到体检块。只读现成状态不发请
# 求（回前台/页内 3 秒轮询只重画）。
# ② 详情块（Ai 卡「AI 通道」组、两通道卡之后）：
# 借道连接/自带 Key/Agent 供血/机器人换供血/
# 证余量/上次唤醒/今日借道 七行 + 失败原因框 +
# 「立即体检」钮。两通道指示灯按 wei 定整合进
# 本块（aiLampSys/aiLampKey 改绑体检行、通道卡
# 头不再留灯；探测/节流/上色逻辑一字不动）。
# 证过期或借道灯红时两供血行转红注「受借道影
# 响」；Key 行未配置灰、失败翻人话（HTTP 码映
# 射）、正走这条时标「当前走这条」。
# ③ 状态存取：新 BorrowHealth 簿（SupplyWitness
# 同款文件，NS 唯一写方）——唤醒定论（borrow-
# WakeAndReady/warmUp 两点，fired>=1 才记）、
# 今日借道成败拆分（与 PowerStats.noteAiBorrow
# 同点落锤：aicyAskInternal 与 aicyVision-
# BorrowTimed 的已发 ASK 按结果记 ok/fail，
# ok+fail=已发数；没发出去的早退只留原因不计
# 数）、最近失败原因码（mapErr 按现有失败粒度
# 分 token/account/no-client/wake/dns/timeout/
# quota/anchor/http）、供血真跑见证（ACTION_
# AICY_LOG 摘 SWAP2 fork OK/free 翻转行）、换
# 脑动脑见证（PREDICT-SWAP VERIFY-OK）。今日
# 调用总数页面侧读 PowerStats（同源不造数）。
# App 侧两路探测结果另存 flymebobo_ai prefs
# （borrowProbe*/keyTest*，含 Key 测试耗时与原
# 始 err），页面重建靠它恢复灯态。证余量读
# BizTokenStore.load 的 exp。全部记账 fail-open。
# ④ 立即体检：借道试问+Key 测试+供血见证重推
# 并行，逐项回来逐项刷新，35 秒看门狗防卡死。
# ⑤ 设置搜索登记「借道体检」「通道状态」（关键
# 词含体检/证/唤醒/绿灯等，落点体检块、展开键
# aichannelfold）。
# 其余口径不动（功耗 v1022、识字 v1021、机器
# 人、提示词、供血行原灯与见证）。
# versionName 2.5.8，versionCode 1023。
# ---- v1022 沿革见 build1022.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1023-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1023-classes /tmp/bb1023-dex /tmp/bb1023-stubs /tmp/bb1023-driver-classes /tmp/bb1023-driver-dex && mkdir -p /tmp/bb1023-classes /tmp/bb1023-dex /tmp/bb1023-stubs /tmp/bb1023-driver-classes /tmp/bb1023-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1023-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1023-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1023-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1023-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1023-driver-classes && $JDK/bin/jar --create --file /tmp/bb1023-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1023-driver-dex /tmp/bb1023-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1023-classes && $JDK/bin/jar --create --file /tmp/bb1023-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1023-dex /tmp/bb1023-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1023-apktool && cp -r $APKTOOL_DIR /tmp/bb1023-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1023/' /tmp/bb1023-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1023-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1023-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1023-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1023-base.apk")
zo = zipfile.ZipFile("/tmp/bb1023-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1023-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1023-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1023-unsigned.apk /tmp/bb1023-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1023-signed.apk /tmp/bb1023-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1023-signed.apk
cp /tmp/bb1023-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
