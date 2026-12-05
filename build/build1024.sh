# v1024 / 2.5.8 测试版第六包（只出测试包、不上线）：
# ① 「最吵应用排行榜」并入功耗统计页（预览
# power-stats-preview 新增「应用通知量」一节、
# wei 点头）：NS 在与 noteNotif 同一 Posted 点
# 位按包名分账（noteAppNotif，含被收纳的、总
# 数与「处理通知」对得上），随 PowerStats 同
# 一套 journal 落盘（当日 journal 追加
# app=<包名>;n=<增量> 独立行、base 新增
# apps= 段供 fold 保真，8 天滚动/累计口径与
# 六项活动量一致；SystemUI 不参与、不走中
# 继）。PowerStatsActivity 六行下方、柱图上
# 方加排行榜一节：降序前 6、图标+应用名+占
# 比细条+条数、跟随今日/累计切换、无数据整
# 节隐藏；点行带包名跳 AppRulesActivity（新
# 增 pkg/highlight 定位：加载完滚到该行+闪
# 两下）。清零连排行榜一并清（同文件+内存增
# 量，确认文案已注明）。
# ② 体检三小修（wei 真机截图反馈）：
# a) 证余量优先读 BorrowHealth.tokenExp——
# NS 在「Voice token updated」日志链落点
# （BorrowHealth.noteLine 同口）摘 exp 记
# 簿；App 进程 BizTokenStore 读不到 Aicy 侧
# 存证时不再误显「暂无存证」，簿里没有才回
# 落 BizTokenStore.load。
# b) 今日借道：成败拆分还是 0 而总数（全天
# 口径、含装本版前）>0 时，行显「调用 N ·
# 成败明细从本版起记」，不再摆误导的 0/0；
# 拆分有数后照常。
# c) 上次唤醒：体检簿无正式记录时回落
# AicyWakeGate.lastSharedWakeMs()（共享落
# 戳文件）只显时间、不带成败字样；有记录以
# 记录为准。
# 其余口径不动（功耗 v1022、体检 v1024、识
# 字 v1021）。
# versionName 2.5.8，versionCode 1024。
# ---- v1024 沿革见 build1024.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1024-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1024-classes /tmp/bb1024-dex /tmp/bb1024-stubs /tmp/bb1024-driver-classes /tmp/bb1024-driver-dex && mkdir -p /tmp/bb1024-classes /tmp/bb1024-dex /tmp/bb1024-stubs /tmp/bb1024-driver-classes /tmp/bb1024-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1024-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1024-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1024-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1024-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1024-driver-classes && $JDK/bin/jar --create --file /tmp/bb1024-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1024-driver-dex /tmp/bb1024-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1024-classes && $JDK/bin/jar --create --file /tmp/bb1024-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1024-dex /tmp/bb1024-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1024-apktool && cp -r $APKTOOL_DIR /tmp/bb1024-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1024/' /tmp/bb1024-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1024-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1024-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1024-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1024-base.apk")
zo = zipfile.ZipFile("/tmp/bb1024-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1024-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1024-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1024-unsigned.apk /tmp/bb1024-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1024-signed.apk /tmp/bb1024-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1024-signed.apk
cp /tmp/bb1024-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
