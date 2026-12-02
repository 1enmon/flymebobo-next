#!/bin/bash
# v983 / 2.5.6（只出测试包、不上线）：基线=v982 工作树。
# 本版新增开关「锁屏显示通知」（wei 定：设置「常用」
# 组、默认关=现行行为）。语义：开关开 + 裁决那一刻
# 正锁屏时，锁屏期间到达的普通通知按「保留」走——
# NS 不撤原通知（KeepDecision 加第三路 lockKeep，
# 与 keepOriginal/放行档任一生效即保留、互不打架）、
# SystemUI 钩子不降 visibility（v829 同理，锁屏上
# 按应用自己的设置显示）、补播门随 origCancelled
# 同步不开（不双响）；通知照常进收纳栈/面板；解锁
# 后不补撤。音乐/下载等特殊通知待遇不动（钩子侧
# 藏匿门仍走两参公式）。
# 落点：FeatureFlags 新键 lockShowNotif（字段初值
# false / load 缺省 false / MainActivity.defaultFor
# 特判 false 三处钉死）；NS 裁决点 freshFeatureBool
# 现读 prefs + PrivacyMask.isLocked（Keyguard 口
# 径）算 nsLockKeep，前置分支 nsKeepShade 与主裁决
# origCancelled 同入公式，KeepDecide 行加 lk= 字段、
# 纯锁屏保留时打 LockShow keep shade 行；钩子侧
# liveLockKeep（liveFeature 现读镜像 + isLocked）
# 同入 visibility 门与 data.origCancelled 自算路，
# KeepDecide src=hook 同加 lk=。设置 UI：常用卡平
# 铺第五行（通知叠加之后），青绿圈定、搜索索引
# 「锁屏显示通知 / 常用 › 锁屏显示通知」。
# ---- 以下为 v981 脚本头原文（基线沿革；v982 改动
# 内容见 build982.sh 脚本头） ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v983-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb983-classes /tmp/bb983-dex /tmp/bb983-stubs /tmp/bb983-driver-classes /tmp/bb983-driver-dex && mkdir -p /tmp/bb983-classes /tmp/bb983-dex /tmp/bb983-stubs /tmp/bb983-driver-classes /tmp/bb983-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb983-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb983-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb983-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb983-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb983-driver-classes && $JDK/bin/jar --create --file /tmp/bb983-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb983-driver-dex /tmp/bb983-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb983-classes && $JDK/bin/jar --create --file /tmp/bb983-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb983-dex /tmp/bb983-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb983-apktool && cp -r $APKTOOL_DIR /tmp/bb983-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 983/' /tmp/bb983-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb983-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb983-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb983-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb983-base.apk")
zo = zipfile.ZipFile("/tmp/bb983-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb983-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb983-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb983-unsigned.apk /tmp/bb983-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb983-signed.apk /tmp/bb983-aligned.apk
$BT/apksigner verify --verbose /tmp/bb983-signed.apk
cp /tmp/bb983-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
