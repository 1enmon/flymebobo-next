# v1100 / 2.5.9 修复（只出测试包、不上线）：
# 「切后台任务后回桌面，呼吸灯丢失不回来」
# （wei 2026-12-07 00:35 在 v1099 真机复现）。
# 改法（wei 定案）：overview 改场景机制——场景
# 引擎（ImmersiveSceneGuard）新增 overview 场
# 景状态（无条件、不跟任何场景开关），信号三路
# 对账：启动器探针/OverviewProxy 显隐边转交、
# 800ms 顶层轮询对账（独立最近任务 Activity 进
# 场 / 普通应用顶层稳定 1.6s 出场）、息屏出场；
# 进出成对、只在翻转时回调。BubbleWindow 侧旧
# 让位整套退役（lightShellDown + 整窗撤下 +
# v718 看门狗 + v957 多路 restoreOverviewDown
# + shelltop/notif/reload 恢复路），改走与
# sceneHideDot 同路的视觉隐藏（lightOverview-
# DotOff 镜像标记）：进场 hideLightDotVisual-
# Only + 呼出带解武装 + 面板收起，出场 refresh-
# LightDot 总闸恢复；消费方（refresh 总闸 /
# syncLightGlow / 呼出带 / 带监听 gate / 面板呼
# 出 / 借道闪 hold）全部改认新标记/视觉态。日
# 志锚：Scene overview enter / exit。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-next/src
SRC=/tmp/bb1100-src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1100-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked). The repo source keeps the formal
# value false; both directions asserted.
rm -rf /tmp/bb1100-src && cp -r $REPO_SRC /tmp/bb1100-src
python3 - <<'PYEOF'
p = "/tmp/bb1100-src/com/chenan/flymebobo/FestSkin.java"
t = open(p, encoding="utf-8").read()
old = "public static final boolean COLLECTION_ALL_UNLOCKED = false;"
new = "public static final boolean COLLECTION_ALL_UNLOCKED = true;"
assert t.count(old) == 1, "COLLECTION_ALL_UNLOCKED=false not found exactly once in copy"
t = t.replace(old, new)
open(p, "w", encoding="utf-8").write(t)
print("build-time flip OK: COLLECTION_ALL_UNLOCKED=true in build copy")
PYEOF
grep -q "COLLECTION_ALL_UNLOCKED = false" $REPO_SRC/com/chenan/flymebobo/FestSkin.java \
  || { echo "ASSERT FAIL: repo source must keep COLLECTION_ALL_UNLOCKED=false"; exit 1; }

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1100-classes /tmp/bb1100-dex /tmp/bb1100-stubs /tmp/bb1100-driver-classes /tmp/bb1100-driver-dex && mkdir -p /tmp/bb1100-classes /tmp/bb1100-dex /tmp/bb1100-stubs /tmp/bb1100-driver-classes /tmp/bb1100-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1100-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1100-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1100-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1100-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1100-driver-classes && $JDK/bin/jar --create --file /tmp/bb1100-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1100-driver-dex /tmp/bb1100-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1100-classes && $JDK/bin/jar --create --file /tmp/bb1100-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1100-dex /tmp/bb1100-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1100-apktool && cp -r $APKTOOL_DIR /tmp/bb1100-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1100/' /tmp/bb1100-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1100-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1100-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1100-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1100-base.apk")
zo = zipfile.ZipFile("/tmp/bb1100-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1100-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1100-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1100-unsigned.apk /tmp/bb1100-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1100-signed.apk /tmp/bb1100-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1100-signed.apk
cp /tmp/bb1100-signed.apk "$OUT"
$BT/apksigner verify --print-certs "$OUT" | grep -q "926879cd3f0f1f75c5140fd40d7ab079e63ed1e3d431aa0321ad31f8691c5877" \
  || { echo "ASSERT FAIL: signer SHA-256 mismatch"; exit 1; }
echo "SIGNER SHA-256 OK: 926879cd...5877"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
