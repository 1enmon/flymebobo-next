#!/bin/bash
# v961 / 2.5.6（只出测试包、不上线）：
# 基线=v960 工作树。改动一件（wei 点名）：QQ 音乐 Flyme 版免费听
# （QQFreeMode.java）补满时长改到 99 小时——TARGET_SECONDS 14400→
# 356400、MAX_ATTEMPTS 12→350（每次领 20 分钟，从 0 补满 99h 需
# 297 次，12 次只够 4h）；TRIGGER_SECONDS 保持 7200（2 小时）不
# 动（wei 定「触发不改」），触发口径与「大于2小时无法领取」的
# toast/日志全部原样；COOLDOWN_MILLIS 仍 4 小时（领取冷却，与时
# 长口径分开）；补满侧文案改 99 小时口径（已免费领取99小时听歌
# 时长 / 未能补满99小时 / 日志 >= 99h）；加密串（XOR 0x5A 的
# CLS_*/M_*/E_*）一字不动；zeroStreak=3 停机规则保留（服务端给
# 0 即停，属服务端上限、代码层改不了）。
# ⚠ 自用专属、未进正式线：99 小时只进 wei 自用线，与 v863 自用
# 种子同等待遇——将来提交/发正式版前必须剥离这处改动（TARGET
# 回 4h、MAX_ATTEMPTS 回 12；TRIGGER 本就没动）。
# 回滚方法：本次改动已存成补丁 build/qqfree-99h-selfuse.patch，
# 在仓库根目录执行 git apply -R build/qqfree-99h-selfuse.patch
# 即可还原 QQFreeMode.java（已验 --check 通过）；或按 patch 内
# 容手动改回上述两个常量与补满文案。
# 不 commit/push。其下为 v960 沿革说明（见 build960.sh）——
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v961-selfuse-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb961-classes /tmp/bb961-dex /tmp/bb961-stubs /tmp/bb961-driver-classes /tmp/bb961-driver-dex && mkdir -p /tmp/bb961-classes /tmp/bb961-dex /tmp/bb961-stubs /tmp/bb961-driver-classes /tmp/bb961-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb961-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb961-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb961-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb961-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb961-driver-classes && $JDK/bin/jar --create --file /tmp/bb961-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb961-driver-dex /tmp/bb961-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb961-classes && $JDK/bin/jar --create --file /tmp/bb961-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb961-dex /tmp/bb961-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb961-apktool && cp -r $APKTOOL_DIR /tmp/bb961-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 961/' /tmp/bb961-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb961-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb961-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb961-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb961-base.apk")
zo = zipfile.ZipFile("/tmp/bb961-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb961-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb961-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb961-unsigned.apk /tmp/bb961-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb961-signed.apk /tmp/bb961-aligned.apk
$BT/apksigner verify --verbose /tmp/bb961-signed.apk
cp /tmp/bb961-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
