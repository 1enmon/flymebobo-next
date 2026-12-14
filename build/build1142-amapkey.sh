# build1142-amapkey: v1142 正式测试包 + 高德 Key 预置版（wei 2026-12-07 拍板：预置只经未跟踪补丁在构建副本注入、永不进源码树；用户手填/清空优先于预置）。与 build1142.sh 同树同 versionCode 1142，差别仅第 0b 步。
# v1142 / 2.5.9（wei 定：这些不加开关）：撤 v1141「下班提前提醒」与 v1138「到家提醒」两行独立开关——下班提醒只随主动提醒 aiNudge + AI 总开关（MorningReceiver 巡检摘 workOffRemind 一环、skip 分因保留 nudge-off）；到家提醒出声条件摘自有开关、叠加从属 aiNudge（VoiceAnnouncer 直读 features、skip 新码 nudge-off，原破例/耳机门等条件保留）；FeatureFlags.voiceHomeArriveRemind 字段整套退役；高德 Key 录入行保留、置灰改从属主动提醒（refreshAmapLinkage 接替 refreshWorkOffLinkage）；两行搜索登记随行摘除。自 build1141.sh 复制改版本号与本头注。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-modular/src
SRC=/tmp/bb1142k-src
APKTOOL_DIR=$HOME/workspace/flymebobo-modular/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1142-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked, same as every self-use build since
# v1080 and as baked into the v1111 baseline). The
# repo source keeps the formal value false; both
# directions asserted.
rm -rf /tmp/bb1142k-src && cp -r $REPO_SRC /tmp/bb1142k-src
python3 - <<'PYEOF'
p = "/tmp/bb1142k-src/com/chenan/flymebobo/FestSkin.java"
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

# 0b. Amap key preset (wei decision, 2026-12-07): apply
# the untracked build/amap-selfuse.patch to the build
# COPY only. It seeds a factory-default Amap key as
# encoded seed bytes (never plaintext) behind
# MorningReceiver.amapKey(); at runtime the value is
# persisted through the same AiKey-encrypted prefs
# path as a user-typed key, and any user-typed (or
# user-cleared) value wins over the preset via the
# amapKeySrc marker written by the settings save path.
# The repo source must stay seed-free; both
# directions asserted.
patch -p1 -d $SRC < $HOME/workspace/flymebobo-modular/build/amap-selfuse.patch
grep -q "AMAP_KEY_SEED" $SRC/com/chenan/flymebobo/MorningReceiver.java \
  || { echo "ASSERT FAIL: amap preset missing in build copy"; exit 1; }
if grep -rq "AMAP_KEY_SEED" $REPO_SRC; then
  echo "ASSERT FAIL: repo source must stay seed-free"; exit 1;
fi
echo "amap preset applied to build copy only"

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# src-stubs: @hide API compile-time stubs, symbols only, never packaged.
# NOTE (modular step): the shade subpackage is listed explicitly —
# the historical line only globbed the top-level package.
rm -rf /tmp/bb1142k-classes /tmp/bb1142k-dex /tmp/bb1142k-stubs /tmp/bb1142k-driver-classes /tmp/bb1142k-driver-dex && mkdir -p /tmp/bb1142k-classes /tmp/bb1142k-dex /tmp/bb1142k-stubs /tmp/bb1142k-driver-classes /tmp/bb1142k-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1142k-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-modular/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1142k-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1142k-classes $SRC/com/chenan/flymebobo/*.java $SRC/com/chenan/flymebobo/shade/*.java

# 1b. Driver classes (StreamDriver + CallDriver), compiled and dexed
# separately into assets/stream_driver.bin, same as the historical line.
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1142k-driver-classes \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1142k-driver-classes && $JDK/bin/jar --create --file /tmp/bb1142k-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1142k-driver-dex /tmp/bb1142k-driver.jar

# 2. Dex (r8 8.5.35 D8, same as the historical line).
cd /tmp/bb1142k-classes && $JDK/bin/jar --create --file /tmp/bb1142k-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1142k-dex /tmp/bb1142k-classes.jar

# 2b. Temp apktool copy: version bump in the COPY only.
rm -rf /tmp/bb1142k-apktool && cp -r $APKTOOL_DIR /tmp/bb1142k-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1142/' /tmp/bb1142k-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1142k-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1142k-apktool

# 3. Resources (apktool must use --use-aapt2).
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1142k-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1142k-base.apk")
zo = zipfile.ZipFile("/tmp/bb1142k-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1142k-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1142k-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1142k-unsigned.apk /tmp/bb1142k-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1142k-signed.apk /tmp/bb1142k-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1142k-signed.apk
cp /tmp/bb1142k-signed.apk "$OUT"
$BT/apksigner verify --print-certs "$OUT" | grep -q "926879cd3f0f1f75c5140fd40d7ab079e63ed1e3d431aa0321ad31f8691c5877" \
  || { echo "ASSERT FAIL: signer SHA-256 mismatch"; exit 1; }
echo "SIGNER SHA-256 OK: 926879cd...5877"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
