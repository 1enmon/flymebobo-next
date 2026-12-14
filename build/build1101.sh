# v1101 / 2.5.9 修复（只出测试包、不上线）：
# 收 v1100 的尾——wei 真机验 v1100 后反馈「呼吸
# 灯回来了，但有点延迟出现」（2026-12-07
# 01:11）。功能口径一字不改，只缩短 overview
# 场景退出→呼吸灯恢复的延迟：
# ① 延迟构成（v1100）：Home 回桌面这条路 hidden
# 边丢失时无腿可走（顶层对账对启动器不结论），
# 边在时也要等轮询相位 + 共用 1.6s 防抖，最坏
# 约 2.4s、丢边时无界。
# ② 新退出腿「探针状态直读」：顶层是启动器且在
# 场时，场景引擎每轮对账广播查询（ACTION_
# OVERVIEW_QUERY），启动器探针读 RecentsView
# 实例实时可见性回话（ACTION_OVERVIEW 带
# state_reply），不可见即退出证据；探针答不准
# 不回话、引擎不下结论（fail-open 不变）。
# ③ overview 专属退出防抖 700ms（新常量
# OVERVIEW_EXIT_HOLD_MS，普通应用腿与探针腿共
# 用），游戏/影视共用的 EXIT_HOLD_MS 1.6s 不
# 动；候选起记约一发到点复查 refresh，成熟判
# 定不等下一轮轮询相位。轮询仍 800ms 不加密。
# ④ 退出锚带 via：Scene overview exit via=
# edge/app/probe/screenoff。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-next/src
SRC=/tmp/bb1101-src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1101-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked). The repo source keeps the formal
# value false; both directions asserted.
rm -rf /tmp/bb1101-src && cp -r $REPO_SRC /tmp/bb1101-src
python3 - <<'PYEOF'
p = "/tmp/bb1101-src/com/chenan/flymebobo/FestSkin.java"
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
rm -rf /tmp/bb1101-classes /tmp/bb1101-dex /tmp/bb1101-stubs /tmp/bb1101-driver-classes /tmp/bb1101-driver-dex && mkdir -p /tmp/bb1101-classes /tmp/bb1101-dex /tmp/bb1101-stubs /tmp/bb1101-driver-classes /tmp/bb1101-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1101-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1101-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1101-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1101-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1101-driver-classes && $JDK/bin/jar --create --file /tmp/bb1101-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1101-driver-dex /tmp/bb1101-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1101-classes && $JDK/bin/jar --create --file /tmp/bb1101-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1101-dex /tmp/bb1101-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1101-apktool && cp -r $APKTOOL_DIR /tmp/bb1101-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1101/' /tmp/bb1101-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1101-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1101-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1101-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1101-base.apk")
zo = zipfile.ZipFile("/tmp/bb1101-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1101-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1101-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1101-unsigned.apk /tmp/bb1101-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1101-signed.apk /tmp/bb1101-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1101-signed.apk
cp /tmp/bb1101-signed.apk "$OUT"
$BT/apksigner verify --print-certs "$OUT" | grep -q "926879cd3f0f1f75c5140fd40d7ab079e63ed1e3d431aa0321ad31f8691c5877" \
  || { echo "ASSERT FAIL: signer SHA-256 mismatch"; exit 1; }
echo "SIGNER SHA-256 OK: 926879cd...5877"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
