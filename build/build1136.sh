# v1136 / 2.5.9（只出测试包、不上线）：设家链三修（wei 连令）——①失败分因：无授权/只有大概授权/定位关/真取不到四码分开（新码 SET_HOME_NEED_PRECISE、SET_HOME_LOCATION_OFF），UI 按码给话并复用既有申请点拉起精确授权，不再用「定位没开或信号不好」一句盖掉缺授权；②主动现取：手动设家触发当刻 GPS+网络双路单次请求现取精确 fix（15 秒窗、精度择优、≤50m 提前收工），现取失败才回落 last-known 精度择优（旧门 3h/>1km 只管回落），每次尝试一行回执标 src=fresh-gps/fresh-net/lastknown；③地名全址统一：区级解析 reversePlace（BigDataCloud 只拼 city+locality）退役删除，采样 placeText/学家 homeText/手动设家三处改走 geocodeLabel（Geocoder 街道段+Nominatim 补腿，与天气/恶劣天气同套全址解析）；已存无名/粗名家条目由 backfillHomeName 在打开记忆本/采样时回填；④定位权限一次性重申请：首次进记忆本页（标记 locReask1136Done 落 flymebobo_features 先写后弹、只跑一次）若 FINE 未持有主动申请 FINE+COARSE，已持有只记回执不弹，结果一行回执。后台自动点（采样/天气/到家）维持 v1136 精度择优口径不变。自 build1136.sh 复制改版本号与本头注。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-modular/src
SRC=/tmp/bb1136-src
APKTOOL_DIR=$HOME/workspace/flymebobo-modular/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1136-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked, same as every self-use build since
# v1080 and as baked into the v1111 baseline). The
# repo source keeps the formal value false; both
# directions asserted.
rm -rf /tmp/bb1136-src && cp -r $REPO_SRC /tmp/bb1136-src
python3 - <<'PYEOF'
p = "/tmp/bb1136-src/com/chenan/flymebobo/FestSkin.java"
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
rm -rf /tmp/bb1136-classes /tmp/bb1136-dex /tmp/bb1136-stubs /tmp/bb1136-driver-classes /tmp/bb1136-driver-dex && mkdir -p /tmp/bb1136-classes /tmp/bb1136-dex /tmp/bb1136-stubs /tmp/bb1136-driver-classes /tmp/bb1136-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1136-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-modular/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1136-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1136-classes $SRC/com/chenan/flymebobo/*.java $SRC/com/chenan/flymebobo/shade/*.java

# 1b. Driver classes (StreamDriver + CallDriver), compiled and dexed
# separately into assets/stream_driver.bin, same as the historical line.
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1136-driver-classes \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1136-driver-classes && $JDK/bin/jar --create --file /tmp/bb1136-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1136-driver-dex /tmp/bb1136-driver.jar

# 2. Dex (r8 8.5.35 D8, same as the historical line).
cd /tmp/bb1136-classes && $JDK/bin/jar --create --file /tmp/bb1136-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1136-dex /tmp/bb1136-classes.jar

# 2b. Temp apktool copy: version bump in the COPY only.
rm -rf /tmp/bb1136-apktool && cp -r $APKTOOL_DIR /tmp/bb1136-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1136/' /tmp/bb1136-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1136-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1136-apktool

# 3. Resources (apktool must use --use-aapt2).
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1136-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1136-base.apk")
zo = zipfile.ZipFile("/tmp/bb1136-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1136-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1136-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1136-unsigned.apk /tmp/bb1136-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1136-signed.apk /tmp/bb1136-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1136-signed.apk
cp /tmp/bb1136-signed.apk "$OUT"
$BT/apksigner verify --print-certs "$OUT" | grep -q "926879cd3f0f1f75c5140fd40d7ab079e63ed1e3d431aa0321ad31f8691c5877" \
  || { echo "ASSERT FAIL: signer SHA-256 mismatch"; exit 1; }
echo "SIGNER SHA-256 OK: 926879cd...5877"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
