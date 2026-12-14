# v1126 / 2.5.9（只出测试包、不上线）：v1125 真机问题一包五件——① 春节皮下识别忙碌药丸白底白字修复（列内/独窗两形态底改走皮自有药丸景 PillSceneBg/CommonPillBg、与 busyPillInk 皮声明同源；来源标皮下加深至 ≥4.5）；② 春节景动态驱动接通（PanelBg tick 空回调重试自愈 + onBoundsChange 复活；药丸灯笼排接时间相位轻晃/暖晕呼吸，帧率口径不变 50ms/110ms）；③ 青岚/睡莲全白字（wei 定版，覆盖 v1124 黑字系）：lightSide 改 false + 链接/便签墨白字覆写，景/纸/山脊/雾带逐面压深托底（离线实算全 ≥4.5，景值清单见交付报告）；④ 43 款皮肤实体化：景画家基底全矩形实色渐变逐款核（颜料层无透出漏点）；⑤ 透明度两层分开：面板 alpha 全皮读用户滑杆（节日 panelAlpha 定值退役）+ 节日三定值退役（信息卡 60→滑杆、普通行 0→滑杆、菜单 153→245 无皮深款值、便签 cardAlphaPct→滑杆），已存滑杆值不动；PanelBg 挂载对账日志行。COLLECTION_ALL_UNLOCKED 构建期副本翻 true、仓库源保持 false。自 build1125.sh 复制改版本号。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-modular/src
SRC=/tmp/bb1126-src
APKTOOL_DIR=$HOME/workspace/flymebobo-modular/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1126-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked, same as every self-use build since
# v1080 and as baked into the v1111 baseline). The
# repo source keeps the formal value false; both
# directions asserted.
rm -rf /tmp/bb1126-src && cp -r $REPO_SRC /tmp/bb1126-src
python3 - <<'PYEOF'
p = "/tmp/bb1126-src/com/chenan/flymebobo/FestSkin.java"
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
rm -rf /tmp/bb1126-classes /tmp/bb1126-dex /tmp/bb1126-stubs /tmp/bb1126-driver-classes /tmp/bb1126-driver-dex && mkdir -p /tmp/bb1126-classes /tmp/bb1126-dex /tmp/bb1126-stubs /tmp/bb1126-driver-classes /tmp/bb1126-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1126-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-modular/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1126-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1126-classes $SRC/com/chenan/flymebobo/*.java $SRC/com/chenan/flymebobo/shade/*.java

# 1b. Driver classes (StreamDriver + CallDriver), compiled and dexed
# separately into assets/stream_driver.bin, same as the historical line.
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1126-driver-classes \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1126-driver-classes && $JDK/bin/jar --create --file /tmp/bb1126-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1126-driver-dex /tmp/bb1126-driver.jar

# 2. Dex (r8 8.5.35 D8, same as the historical line).
cd /tmp/bb1126-classes && $JDK/bin/jar --create --file /tmp/bb1126-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1126-dex /tmp/bb1126-classes.jar

# 2b. Temp apktool copy: version bump in the COPY only.
rm -rf /tmp/bb1126-apktool && cp -r $APKTOOL_DIR /tmp/bb1126-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1126/' /tmp/bb1126-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1126-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1126-apktool

# 3. Resources (apktool must use --use-aapt2).
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1126-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1126-base.apk")
zo = zipfile.ZipFile("/tmp/bb1126-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1126-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1126-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1126-unsigned.apk /tmp/bb1126-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1126-signed.apk /tmp/bb1126-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1126-signed.apk
cp /tmp/bb1126-signed.apk "$OUT"
$BT/apksigner verify --print-certs "$OUT" | grep -q "926879cd3f0f1f75c5140fd40d7ab079e63ed1e3d431aa0321ad31f8691c5877" \
  || { echo "ASSERT FAIL: signer SHA-256 mismatch"; exit 1; }
echo "SIGNER SHA-256 OK: 926879cd...5877"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
