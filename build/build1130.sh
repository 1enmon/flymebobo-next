# v1130 / 2.5.9（只出测试包、不上线）：八大传统节日史诗皮全部重设（wei 点头预览 ba-da-chuan-tong-jie-ri-shi-shi-pi-zhong-xin-she-ji-yu-lan 后施工，逐款对表落地）：春节·万巷灯河（整套替换 v1125 灯映万家）/腊八·灶火粥香/元宵·灯市花千树/清明·烟雨青团（唯一浅底）/端午·龙舟破浪/七夕·鹊桥星渡/中秋·月宫桂影/重阳·菊篱登高——每款专属景画家（构图+动态系统）+ 自带边框（drawEpicRim/drawSpringRim）+ 专属药丸（drawEpicPill）+ 覆盖层特效（fxOverlay 八款全置 true、drawPanelFxOverlay 八路分派）+ 字色/便签纸面按预览自查表逐款声明（离线复算全 ≥4.5）。PanelBg/onBoundsChange tick 闸门并 fxOverlay（元宵/端午/七夕 dynamic=NONE 不再冻景，帧率仍 50ms 既有 tick）。v1129 切皮落值/信息卡量程、v1128 覆盖层机制、v1127 layerBypass 三款、默认皮星夜均原样保留；非史诗皮肤绘制零变化。自 build1129.sh 复制改版本号与本头注。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-modular/src
SRC=/tmp/bb1130-src
APKTOOL_DIR=$HOME/workspace/flymebobo-modular/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1130-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked, same as every self-use build since
# v1080 and as baked into the v1111 baseline). The
# repo source keeps the formal value false; both
# directions asserted.
rm -rf /tmp/bb1130-src && cp -r $REPO_SRC /tmp/bb1130-src
python3 - <<'PYEOF'
p = "/tmp/bb1130-src/com/chenan/flymebobo/FestSkin.java"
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
rm -rf /tmp/bb1130-classes /tmp/bb1130-dex /tmp/bb1130-stubs /tmp/bb1130-driver-classes /tmp/bb1130-driver-dex && mkdir -p /tmp/bb1130-classes /tmp/bb1130-dex /tmp/bb1130-stubs /tmp/bb1130-driver-classes /tmp/bb1130-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1130-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-modular/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1130-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1130-classes $SRC/com/chenan/flymebobo/*.java $SRC/com/chenan/flymebobo/shade/*.java

# 1b. Driver classes (StreamDriver + CallDriver), compiled and dexed
# separately into assets/stream_driver.bin, same as the historical line.
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1130-driver-classes \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1130-driver-classes && $JDK/bin/jar --create --file /tmp/bb1130-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1130-driver-dex /tmp/bb1130-driver.jar

# 2. Dex (r8 8.5.35 D8, same as the historical line).
cd /tmp/bb1130-classes && $JDK/bin/jar --create --file /tmp/bb1130-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1130-dex /tmp/bb1130-classes.jar

# 2b. Temp apktool copy: version bump in the COPY only.
rm -rf /tmp/bb1130-apktool && cp -r $APKTOOL_DIR /tmp/bb1130-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1130/' /tmp/bb1130-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1130-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1130-apktool

# 3. Resources (apktool must use --use-aapt2).
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1130-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1130-base.apk")
zo = zipfile.ZipFile("/tmp/bb1130-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1130-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1130-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1130-unsigned.apk /tmp/bb1130-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1130-signed.apk /tmp/bb1130-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1130-signed.apk
cp /tmp/bb1130-signed.apk "$OUT"
$BT/apksigner verify --print-certs "$OUT" | grep -q "926879cd3f0f1f75c5140fd40d7ab079e63ed1e3d431aa0321ad31f8691c5877" \
  || { echo "ASSERT FAIL: signer SHA-256 mismatch"; exit 1; }
echo "SIGNER SHA-256 OK: 926879cd...5877"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
