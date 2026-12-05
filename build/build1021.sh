# v1021 / 2.5.8 测试版第三包（只出测试包、不上线）：
# 修主动识字两处实锤（wei 日志 BubbleNotify_2__22
# v1018 段 00:29:59 一单 + wei 确认症状）：
# ① 答案到了却被扔——借道腿 00:30:05 已 ask ok，
# NS 却等满 7 秒判 ask timeout、转摘要路线把同一
# 问题重问一遍（总 10.3 秒）。根因：回包接收器
# ensureAicyReceiver 只靠 aicyPing() 顺手注册，而
# 手动链直问腿按 v809 口径故意不 ping；NS 实例自
# 监听重连后没 ping 过时接收器不存在，Aicy 回包
# 广播无人接、干等超时（识图腿一直是先 ensure 再
# 发、从没这毛病，正反对照坐实）。修：aicyAsk-
# Internal 每次发问前先 ensureAicyReceiver 自保；
# 另文字链采纳门对齐识屏链——借道腿自判 none 且
# 带回复文（结构化可解析答案）直接采纳、不再重
# 问（借道被本地验真拦下的 borrow-rejected 与解
# 析失败仍回退复核，设计不动）。
# ② 成功出便签后忙碌药丸不灭——结果便签与忙碌药
# 丸是两套引用（manualPill / manualBusyEdgeView）、
# 两种挂载（药丸列内 / 窗口直挂 solo+经典居中）。
# 旧 hideManualPill 摘除只认 manualPill，且父非空
# 就强转 ViewGroup：窗口形态的父是 ViewRootImpl，
# 强转 ClassCastException 被静默吞掉、removeView
# 永不执行——view 挂在屏上、引用却已置空，再没
# 人摘得掉。修：新增 removeManualView（父是
# ViewGroup 从父摘、否则 wm.removeView，摘不掉
# 换 removeViewImmediate 再试、仍失败打日志）；
# hideManualPill 摘完 manualPill 后再按
# manualBusyEdgeView 自己的引用补摘一次（失同步
# 兜底）；看门狗升级为独立版——每次升丸必武装
# （旧版只在有原文快照时武装、图片链无防），30
# 秒（NS 总闸 25 秒 + 5 秒余量）到点丸还挂着就
# 强灭并打 Manual busy pill watchdog kill，不依
# 赖链路回调；有快照时照旧结算+落未识别便签。
# 其余 v1015/v1020 口径不动（25 秒总闸、超时配
# 比、JSON 抢救、功耗三处落盘）。
# versionName 2.5.8，versionCode 1021。
# ---- v1020 沿革见 build1020.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1021-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1021-classes /tmp/bb1021-dex /tmp/bb1021-stubs /tmp/bb1021-driver-classes /tmp/bb1021-driver-dex && mkdir -p /tmp/bb1021-classes /tmp/bb1021-dex /tmp/bb1021-stubs /tmp/bb1021-driver-classes /tmp/bb1021-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1021-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1021-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1021-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1021-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1021-driver-classes && $JDK/bin/jar --create --file /tmp/bb1021-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1021-driver-dex /tmp/bb1021-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1021-classes && $JDK/bin/jar --create --file /tmp/bb1021-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1021-dex /tmp/bb1021-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1021-apktool && cp -r $APKTOOL_DIR /tmp/bb1021-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1021/' /tmp/bb1021-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1021-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1021-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1021-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1021-base.apk")
zo = zipfile.ZipFile("/tmp/bb1021-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1021-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1021-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1021-unsigned.apk /tmp/bb1021-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1021-signed.apk /tmp/bb1021-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1021-signed.apk
cp /tmp/bb1021-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
