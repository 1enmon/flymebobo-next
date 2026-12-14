# v1118 / 2.5.9 模块化样板（只出测试包、不上线）：
# v1117 + 两件事（判定公式/阈值/步进/两遍时序未动）：
# ① 根因修复：FontShade 样本数组原定长 1240，步进整
# 除截断使实际采样点数系统性超出（真机行带 1250–
# 1450 点），越界异常被 compute 兜底静默吞掉——模
# 块自 v1116 起在真机从未落过色（wei 11:37 截图复
# 现：行字仍是 builder 的 lp 白模式三色）。改按网格
# 实算点数开数组，采样点与分位口径不变（离线复算：
# 截图三行 L25/L75=28/152、20/43、9/34，全判白）。
# ② 判定回执中继（正式功能）：FontShade 新增数据出
# 口 computeEx（Result=配色表+逐行 RowVerdict+采样
# 来源）；面板侧适配器每次落色后拼「FontShade relay
# …」行经广播送 NS 落 FileLog（仿 v1102 中继），模
# 块边界不破（模块只出数据、不发广播）。其余同 v1117：
# 可编译 Java 工程 + shade 独立模块（零跨区引用），
# 面板侧只在 rebuild 的三个固定出口经 shadeNotifRows()
# 调用、全程包 Throwable；全工程其余类为漂移树原样
# 背景、本步未逐类对账（详见交付报告）。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-modular/src
SRC=/tmp/bb1118-src
APKTOOL_DIR=$HOME/workspace/flymebobo-modular/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1118-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked, same as every self-use build since
# v1080 and as baked into the v1111 baseline). The
# repo source keeps the formal value false; both
# directions asserted.
rm -rf /tmp/bb1118-src && cp -r $REPO_SRC /tmp/bb1118-src
python3 - <<'PYEOF'
p = "/tmp/bb1118-src/com/chenan/flymebobo/FestSkin.java"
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
# src-stubs: @hide API compile-time stubs, symbols only, never packaged.
# NOTE (modular step): the shade subpackage is listed explicitly —
# the historical line only globbed the top-level package.
rm -rf /tmp/bb1118-classes /tmp/bb1118-dex /tmp/bb1118-stubs /tmp/bb1118-driver-classes /tmp/bb1118-driver-dex && mkdir -p /tmp/bb1118-classes /tmp/bb1118-dex /tmp/bb1118-stubs /tmp/bb1118-driver-classes /tmp/bb1118-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1118-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-modular/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1118-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1118-classes $SRC/com/chenan/flymebobo/*.java $SRC/com/chenan/flymebobo/shade/*.java

# 1b. Driver classes (StreamDriver + CallDriver), compiled and dexed
# separately into assets/stream_driver.bin, same as the historical line.
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1118-driver-classes \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1118-driver-classes && $JDK/bin/jar --create --file /tmp/bb1118-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1118-driver-dex /tmp/bb1118-driver.jar

# 2. Dex (r8 8.5.35 D8, same as the historical line).
cd /tmp/bb1118-classes && $JDK/bin/jar --create --file /tmp/bb1118-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1118-dex /tmp/bb1118-classes.jar

# 2b. Temp apktool copy: version bump in the COPY only.
rm -rf /tmp/bb1118-apktool && cp -r $APKTOOL_DIR /tmp/bb1118-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1118/' /tmp/bb1118-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1118-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1118-apktool

# 3. Resources (apktool must use --use-aapt2).
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1118-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1118-base.apk")
zo = zipfile.ZipFile("/tmp/bb1118-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1118-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1118-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1118-unsigned.apk /tmp/bb1118-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1118-signed.apk /tmp/bb1118-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1118-signed.apk
cp /tmp/bb1118-signed.apk "$OUT"
$BT/apksigner verify --print-certs "$OUT" | grep -q "926879cd3f0f1f75c5140fd40d7ab079e63ed1e3d431aa0321ad31f8691c5877" \
  || { echo "ASSERT FAIL: signer SHA-256 mismatch"; exit 1; }
echo "SIGNER SHA-256 OK: 926879cd...5877"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
