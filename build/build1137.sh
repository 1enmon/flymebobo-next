# v1137 / 2.5.9 修复（只出测试包、不上线）：到家自动扬声器失效三环修（塔什干用户实报+wei 同链）——①头环·路由从未落实：effectiveOutlet 此前只供面板出口片显图标，交付链从没问过它，门按到家破例放行后播放仍走默认路由（戴耳机进耳机）；本版 workerLoop 交付前现算有效出口，直连腿 AudioTrack 钉内置扬声器（setPreferredDevice）、系统腿钉时改走 synthesizeToFile+自有 MediaPlayer 钉设备（失败回落引擎直念并留痕），钉路由只在耳机门开时生效，v1091 手动优先/清零口径不动；②学习覆盖孤儿化 WiFi 记录：凌晨学家选出邻格点即改写 homeKey、homeManualKey 对不上使 homeWifiVerdict 恒 -1 静默失效——现家为手动家且学习点 ≤150 米时视同同址不覆盖（真搬家照旧学习接管）；③坐标路选点：currentPreciseFix 纯精度择优会被 3h 内别处旧 GPS 点压过新鲜网络点，改新鲜层（≤30 分钟）优先、层内精度择优，空才回落旧口径；④回执：每次交付一行 Voice outlet apply（manual/wifi 值与 BSSID 尾段/place 与 fix 实据/why/force），耳机门自动路落空处补 Voice outlet verdict 行。自 build1136.sh 复制改版本号与本头注。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-modular/src
SRC=/tmp/bb1137-src
APKTOOL_DIR=$HOME/workspace/flymebobo-modular/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1137-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked, same as every self-use build since
# v1080 and as baked into the v1111 baseline). The
# repo source keeps the formal value false; both
# directions asserted.
rm -rf /tmp/bb1137-src && cp -r $REPO_SRC /tmp/bb1137-src
python3 - <<'PYEOF'
p = "/tmp/bb1137-src/com/chenan/flymebobo/FestSkin.java"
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
rm -rf /tmp/bb1137-classes /tmp/bb1137-dex /tmp/bb1137-stubs /tmp/bb1137-driver-classes /tmp/bb1137-driver-dex && mkdir -p /tmp/bb1137-classes /tmp/bb1137-dex /tmp/bb1137-stubs /tmp/bb1137-driver-classes /tmp/bb1137-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1137-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-modular/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1137-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1137-classes $SRC/com/chenan/flymebobo/*.java $SRC/com/chenan/flymebobo/shade/*.java

# 1b. Driver classes (StreamDriver + CallDriver), compiled and dexed
# separately into assets/stream_driver.bin, same as the historical line.
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1137-driver-classes \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1137-driver-classes && $JDK/bin/jar --create --file /tmp/bb1137-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1137-driver-dex /tmp/bb1137-driver.jar

# 2. Dex (r8 8.5.35 D8, same as the historical line).
cd /tmp/bb1137-classes && $JDK/bin/jar --create --file /tmp/bb1137-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1137-dex /tmp/bb1137-classes.jar

# 2b. Temp apktool copy: version bump in the COPY only.
rm -rf /tmp/bb1137-apktool && cp -r $APKTOOL_DIR /tmp/bb1137-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1137/' /tmp/bb1137-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1137-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1137-apktool

# 3. Resources (apktool must use --use-aapt2).
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1137-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1137-base.apk")
zo = zipfile.ZipFile("/tmp/bb1137-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1137-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1137-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1137-unsigned.apk /tmp/bb1137-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1137-signed.apk /tmp/bb1137-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1137-signed.apk
cp /tmp/bb1137-signed.apk "$OUT"
$BT/apksigner verify --print-certs "$OUT" | grep -q "926879cd3f0f1f75c5140fd40d7ab079e63ed1e3d431aa0321ad31f8691c5877" \
  || { echo "ASSERT FAIL: signer SHA-256 mismatch"; exit 1; }
echo "SIGNER SHA-256 OK: 926879cd...5877"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
