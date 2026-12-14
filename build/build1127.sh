# v1127 / 2.5.9（只出测试包、不上线）：v1126 真机差分收口——真机全量判读坏集={曜石/深海/睡莲}、好集=其余 40 款。① 坏三款实体修复：三款景画家基底逐行核均为全矩形 FF 实色（逐款证据见交付报告），静态链无差异环，唯一可摘环=saveLayerAlpha 离屏层合成：三款 Skin 加 layerBypass 标记，alpha=255 时 PanelBg 直绘绕层（255 下层合成应为恒等），alpha<255 仍走层；其余 40 款零改动、不动任何设计色值（睡莲/青岚 v1126 白字托底景值保留）。② 面板回执改走中继：v1126 的 PanelBg hang 写 SystemUI 侧 FileLog、导出日志读不到（BubbleNotify_23 零条实证）——v1127 经 FontShade relay 通道（ACTION_FONTSHADE_RELAY→NS 落 FileLog）送 hang 行，字段含 skin id、滑杆实读 alphaPct、景画家标识（FestSkin.scenePainterTag）、PanelBg 实锁 layerAlpha 与离屏实测 proofMinA/proofSub（同皮同值离屏渲染 90x160 逐像素量 alpha）。③ 春节静态取证：查实显示链无位图缓存（合成位图仅 FontShade 采样捕获、不上屏）、手动/自动春节同一 Skin 实例同一 PanelBg 路径、相位数学逐式验活——冻点在 tick→invalidate→draw 回路的设备侧一环，静态不可见；PanelBg 加 tick/draw 计数与 lastDrawMs，每 40 tick（约 2s、帧率口径不变）经中继送 「PanelBg tick」行，下次导日志可证伪定位。COLLECTION_ALL_UNLOCKED 构建期副本翻 true、仓库源保持 false。自 build1126.sh 复制改版本号与本头注。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-modular/src
SRC=/tmp/bb1127-src
APKTOOL_DIR=$HOME/workspace/flymebobo-modular/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1127-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked, same as every self-use build since
# v1080 and as baked into the v1111 baseline). The
# repo source keeps the formal value false; both
# directions asserted.
rm -rf /tmp/bb1127-src && cp -r $REPO_SRC /tmp/bb1127-src
python3 - <<'PYEOF'
p = "/tmp/bb1127-src/com/chenan/flymebobo/FestSkin.java"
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
rm -rf /tmp/bb1127-classes /tmp/bb1127-dex /tmp/bb1127-stubs /tmp/bb1127-driver-classes /tmp/bb1127-driver-dex && mkdir -p /tmp/bb1127-classes /tmp/bb1127-dex /tmp/bb1127-stubs /tmp/bb1127-driver-classes /tmp/bb1127-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1127-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-modular/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1127-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1127-classes $SRC/com/chenan/flymebobo/*.java $SRC/com/chenan/flymebobo/shade/*.java

# 1b. Driver classes (StreamDriver + CallDriver), compiled and dexed
# separately into assets/stream_driver.bin, same as the historical line.
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1127-driver-classes \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1127-driver-classes && $JDK/bin/jar --create --file /tmp/bb1127-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1127-driver-dex /tmp/bb1127-driver.jar

# 2. Dex (r8 8.5.35 D8, same as the historical line).
cd /tmp/bb1127-classes && $JDK/bin/jar --create --file /tmp/bb1127-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1127-dex /tmp/bb1127-classes.jar

# 2b. Temp apktool copy: version bump in the COPY only.
rm -rf /tmp/bb1127-apktool && cp -r $APKTOOL_DIR /tmp/bb1127-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1127/' /tmp/bb1127-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1127-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1127-apktool

# 3. Resources (apktool must use --use-aapt2).
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1127-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1127-base.apk")
zo = zipfile.ZipFile("/tmp/bb1127-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1127-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1127-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1127-unsigned.apk /tmp/bb1127-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1127-signed.apk /tmp/bb1127-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1127-signed.apk
cp /tmp/bb1127-signed.apk "$OUT"
$BT/apksigner verify --print-certs "$OUT" | grep -q "926879cd3f0f1f75c5140fd40d7ab079e63ed1e3d431aa0321ad31f8691c5877" \
  || { echo "ASSERT FAIL: signer SHA-256 mismatch"; exit 1; }
echo "SIGNER SHA-256 OK: 926879cd...5877"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
