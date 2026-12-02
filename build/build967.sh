#!/bin/bash
# v967 / 2.5.6（只出测试包、不上线）：基线=v966 工作树
# （含 v960 供血灯 + v961 自用 99h + v962 识图结构定位
# + v963 审计修复 + v964 识图失败便签 + v965 类路线 +
# v966 克隆供体换芯，全部原样保留）。
# ⚠ 本包仍含 v961 自用 99h（QQFreeMode TARGET 99h /
# MAX_ATTEMPTS 350 只进 wei 自用线，正式提交/发版前须按
# build/qqfree-99h-selfuse.patch 剥离）。
# 本版只修一件事：v966 在新版 Aicy 下 RobotTool 登记不
# 上（安全目标已达成、Aicy 不再闪退，但 registered 行
# 始终不出现）。真机日志（BubbleNotify_43_gfuw.log，
# v966 场次）对账出三处断点（只改 RobotTool.java）：
# ①【本名 U 已被洗牌复用】anchor 实锤：本名 tool.U 现
# 为 final 数据类——字段 [a:String, b:int, c:int,
# d:int, e:Integer, f:boolean] 全 final、6 参构造形参
# [String,int,int,int,Integer,boolean]、声明方法只有
# equals/hashCode/toString。它没有工具方法、没有
# handler/定义字段，根本不是工具类型；resolveUClass
# 却照旧无条件收下本名命中并缓存，注册表值形状解析
# 永远轮不到。v967 改：本名命中先验形态——是接口、
# 或类层级里声明了 equals/hashCode/toString 以外的方
# 法，才收；否则判「混淆改名复用」拒绝本名（只报一
# 次 anchor），落到注册表值形状解析（真工具实现的
# tool 包接口、优先带 Map 参方法的那个），且形状扫
# 描改为监视图+目录图双图全扫，每张新落位注册表自
# 报一次值类清单（类名+tool 包接口）留作对账。也正
# 因这 U 是数据记录类，任务里的「6 参真构造直造」不
# 采用：把非工具对象直造塞进注册表 = v965 裸实例同
# 类 hazard（登记成功≠可用），且日志里根本没有供体
# 字段 dump（grep donor=0——findDonor 每次都在 dump
# 之前就因没供体返回了），无从对位参数语义。
# ②【等待态被当失败耗尽】v966 场次时序：03:35:44 起
# 克隆路线因注册表未定位、没供体，连记 4 次失败，
# 03:35:52 触发 30s 退避；注册表 03:36:05 才经 f0
# ctor capture 定位成功（entries=10），但退避期内没
# 有任何补登触发，第二进程（03:36:17 起）原样重演。
# v967 改：创建结果分三态——U 未解析/没供体 = 等待
# 态（lastCreatePending），不记失败账、不触发退避、
# 自报节流（状态变化才再报）；供体在手却克隆失败
# （名/handler 辨认、自检、异常）仍是真失败、原 30s
# 退避记账不动。事件驱动补登：setSelfRegistry（注
# 册表定位）/adoptZ/候选监视挂图时调 signalRegistra-
# tionRetry——清退避、复位节流、置 retryNow 唤醒切
# 片睡的轮询立刻补一轮，不再只靠定时轮询捱退避。
# ③【监视目标被小图顶掉】v966 真机：a0 的图（旧版里
# 长到 75 条的那张）刚挂上监视，03:36:05 又被 W 的
# size=1 小图顶掉 watchedB，populationTarget 优先
# watchedB → 插错图风险。v967 改：候选挂图加尺寸守
# 卫（不许被更小的图顶替），populationTarget 在监
# 视图与目录图之间取当前条目多的一张；findDonor 改
# 为双图全扫。
# 安全红线不变：克隆自检不过绝不插入、宁可不登记也
# 不崩 Aicy；接口形态旧 Proxy 路线、广告/注入/
# RobotDispatch 派发/ack 一字未动。driver-dex 清单
# 未变。不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v967-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb967-classes /tmp/bb967-dex /tmp/bb967-stubs /tmp/bb967-driver-classes /tmp/bb967-driver-dex && mkdir -p /tmp/bb967-classes /tmp/bb967-dex /tmp/bb967-stubs /tmp/bb967-driver-classes /tmp/bb967-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb967-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb967-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb967-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb967-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb967-driver-classes && $JDK/bin/jar --create --file /tmp/bb967-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb967-driver-dex /tmp/bb967-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb967-classes && $JDK/bin/jar --create --file /tmp/bb967-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb967-dex /tmp/bb967-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb967-apktool && cp -r $APKTOOL_DIR /tmp/bb967-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 967/' /tmp/bb967-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb967-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb967-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb967-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb967-base.apk")
zo = zipfile.ZipFile("/tmp/bb967-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb967-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb967-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb967-unsigned.apk /tmp/bb967-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb967-signed.apk /tmp/bb967-aligned.apk
$BT/apksigner verify --verbose /tmp/bb967-signed.apk
cp /tmp/bb967-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
