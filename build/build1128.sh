# v1128 / 2.5.9（只出测试包、不上线）：两件。① 春节史诗皮氛围覆盖层（wei 定「动画效果要覆盖到其他卡片上面来」）：新增 FestSkin.PanelFxView 纯视觉层，挂面板根、盒之上、角挂件/飘层之下，触摸穿透、不改窗口几何/布局/时序；FestSkin.Skin 加 fxOverlay 通用标记（本轮只春节置 true）+ drawPanelFxOverlay 分派，春节覆盖内容=灯笼暖光轻晕+金尘（与景内同籽同相位、浓度 0.55）+烟花火星疏点，裁进面板圆角、不动卡本身颜色/底；驱动借 PanelBg 同一 tick 经 fxPeer 叫醒（不新增高频源），长按菜单（内嵌/横屏页）在场整层让位不画；回执走中继：挂载行「PanelFx hang .. overlay=spring」、tick 行加 overlay=/fxDraws=。② 默认通用皮改星夜（wei 定）：无已存选择（新装/未选过/迁移无值）时 FeatureFlags.load 与 MainActivity 迁移落盘的兜底由旧黑白映射（曜石/月白）改指 xingye，已存选择一律不覆盖；加「CommonSkin default -> xingye」解析回执。v1127 的 layerBypass 三款保持原样、不扩展不回退。自 build1127.sh 复制改版本号与本头注。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-modular/src
SRC=/tmp/bb1128-src
APKTOOL_DIR=$HOME/workspace/flymebobo-modular/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1128-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked, same as every self-use build since
# v1080 and as baked into the v1111 baseline). The
# repo source keeps the formal value false; both
# directions asserted.
rm -rf /tmp/bb1128-src && cp -r $REPO_SRC /tmp/bb1128-src
python3 - <<'PYEOF'
p = "/tmp/bb1128-src/com/chenan/flymebobo/FestSkin.java"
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
rm -rf /tmp/bb1128-classes /tmp/bb1128-dex /tmp/bb1128-stubs /tmp/bb1128-driver-classes /tmp/bb1128-driver-dex && mkdir -p /tmp/bb1128-classes /tmp/bb1128-dex /tmp/bb1128-stubs /tmp/bb1128-driver-classes /tmp/bb1128-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1128-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-modular/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1128-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1128-classes $SRC/com/chenan/flymebobo/*.java $SRC/com/chenan/flymebobo/shade/*.java

# 1b. Driver classes (StreamDriver + CallDriver), compiled and dexed
# separately into assets/stream_driver.bin, same as the historical line.
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1128-driver-classes \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1128-driver-classes && $JDK/bin/jar --create --file /tmp/bb1128-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1128-driver-dex /tmp/bb1128-driver.jar

# 2. Dex (r8 8.5.35 D8, same as the historical line).
cd /tmp/bb1128-classes && $JDK/bin/jar --create --file /tmp/bb1128-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1128-dex /tmp/bb1128-classes.jar

# 2b. Temp apktool copy: version bump in the COPY only.
rm -rf /tmp/bb1128-apktool && cp -r $APKTOOL_DIR /tmp/bb1128-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1128/' /tmp/bb1128-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1128-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1128-apktool

# 3. Resources (apktool must use --use-aapt2).
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1128-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1128-base.apk")
zo = zipfile.ZipFile("/tmp/bb1128-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1128-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1128-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1128-unsigned.apk /tmp/bb1128-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1128-signed.apk /tmp/bb1128-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1128-signed.apk
cp /tmp/bb1128-signed.apk "$OUT"
$BT/apksigner verify --print-certs "$OUT" | grep -q "926879cd3f0f1f75c5140fd40d7ab079e63ed1e3d431aa0321ad31f8691c5877" \
  || { echo "ASSERT FAIL: signer SHA-256 mismatch"; exit 1; }
echo "SIGNER SHA-256 OK: 926879cd...5877"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
