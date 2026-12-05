# v1048 / 2.5.8 测试版（只出测试包、不上线）：
# 机器人线双修，全部改动只在 RobotTool.java。
#
# 单据一（新症状定性，日志 BubbleNotify_53）：
# v1046 派发段与 v1044 成功次（日志 50）逐行同
# 形——注册回读 verified、call 进、dispatch
# sent 后 553ms 收到 sceneengine 的 ACK(ok) 回
# result ok=true、taskagent 进程随派发起动
# （00:57:47.266 install 行，与 v1044 的
# 00:34:36.665 同签名）。分叉在结果返回之后：
# 约 5.3s 后（00:57:52.599 起）Aicy 主进程整套
# 重装并重新注册工具——Aicy 在消费工具结果前
# 进程重启，对话当场断、机器人窗口没留住，wei
# 眼里即「打不开」。AutoSetup 当时无动作、模块
# 侧无重启触发行；v1045/v1046 只动
# BubbleWindow、机器人链与 v1044 逐字相同，不
# 在这两版的改动里。宿主死因栈不进本日志文件，
# 不能写死因果；但返回给宿主的结果对象仍是
# Unsafe 裸实例且两只 Xh.w 字段恒 null（单据
# 二），是模块侧唯一在案嫌疑，本版一并根除。
#
# 单据二（构造器正修）：
# 1) 填充器方向修正：旧判据「Map.isAssignable
#    From(t)」对实现了 Map 的 Xh.w 恒真 -> 递裸
#    HashMap 被 newInstance/Field.set 按类型拒
#    绝，(Map) 直造分支被遮挡永不达。新口径：
#    JDK 空集合只给「能合法填进 t」的槽；具体
#    宿主类走 constructRealInstance 造本尊真
#    实例（(Map) 构造 -> 同型单例 -> 无参 ->
#    (Collection) 构造），emptyObjectFor 与
#    defaultForParam 同口径。克隆 > 真构造 >
#    Unsafe 的优先序与绝不回 null 底线不变。
# 2) 形状侦察：constructRealInstance 每造出一
#    个宿主类真实例，打一条该类的构造器签名 +
#    字段表日志（probeShapeOnce，每类一次），
#    Xh.w 的真实形状从此在日志里有据可查。
# 3) Unsafe 兜底路全程记账：两芯按名写、形状
#    兜底写、全字段扫尾逐项进 fill report
#    （OK/KEPT/FILLED <类名>/NULL(kept)/
#    FAIL:<异常>），末尾另打 verify after
#    fill PASS/因——字段填充质量不再无据。
# versionName 2.5.8，versionCode 1048。
# ---- v1046 沿革见 build1046.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1048-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1048-classes /tmp/bb1048-dex /tmp/bb1048-stubs /tmp/bb1048-driver-classes /tmp/bb1048-driver-dex && mkdir -p /tmp/bb1048-classes /tmp/bb1048-dex /tmp/bb1048-stubs /tmp/bb1048-driver-classes /tmp/bb1048-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1048-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1048-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1048-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1048-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1048-driver-classes && $JDK/bin/jar --create --file /tmp/bb1048-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1048-driver-dex /tmp/bb1048-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1048-classes && $JDK/bin/jar --create --file /tmp/bb1048-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1048-dex /tmp/bb1048-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1048-apktool && cp -r $APKTOOL_DIR /tmp/bb1048-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1048/' /tmp/bb1048-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1048-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1048-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1048-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1048-base.apk")
zo = zipfile.ZipFile("/tmp/bb1048-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1048-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1048-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1048-unsigned.apk /tmp/bb1048-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1048-signed.apk /tmp/bb1048-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1048-signed.apk
cp /tmp/bb1048-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
