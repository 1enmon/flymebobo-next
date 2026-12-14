# v1124 / 2.5.9 通用皮肤六款按现行口径加回（只出测试包、不上线）：wei 令把 v1104 已点定的通用皮（曜石/月白/青岚/深海/睡莲/星夜）移植进模块化线。规格自 v1104 包反编译逐值核回（COMMON 表/六画家/drawCommonRim/CommonPillBg/CommonSkinActivity），与 v1104 设计一致：常驻衣柜、不锁透明度（PanelBg 对 common 改读用户 alpha/圆角、便签 alpha 读用户滑杆）、不换图标、节日窗口内点选即退出节日皮；优先级 FestSkin.effective 收敛（手动收藏/通用 > 窗口自动 > 普通黑白）。字色按 v1123 定版作用域逐款定死声明（离线 WCAG 审计全 >=4.5：深景三款白字系、浅景三款黑字系、药丸字认药丸底、便签字认纸面；深纸三款 noteHiMix=0.12、亮 accent 三款 tagBaseMul=0.5 两处声明内修正）；跟皮面只有药丸(全形态含识别胶囊)/普通卡/便签/光幕音乐卡，带底面（信息卡/原音乐卡等）FontShade skinSelfBg 跳过判据扩为 effective()、通用皮在场同跳过。FeatureFlags 的 v1111 回退迁移垫片摘除、commonSkin 恢复功能键。COLLECTION_ALL_UNLOCKED 构建期副本翻 true、仓库源保持 false。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-modular/src
SRC=/tmp/bb1124-src
APKTOOL_DIR=$HOME/workspace/flymebobo-modular/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1124-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked, same as every self-use build since
# v1080 and as baked into the v1111 baseline). The
# repo source keeps the formal value false; both
# directions asserted.
rm -rf /tmp/bb1124-src && cp -r $REPO_SRC /tmp/bb1124-src
python3 - <<'PYEOF'
p = "/tmp/bb1124-src/com/chenan/flymebobo/FestSkin.java"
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
rm -rf /tmp/bb1124-classes /tmp/bb1124-dex /tmp/bb1124-stubs /tmp/bb1124-driver-classes /tmp/bb1124-driver-dex && mkdir -p /tmp/bb1124-classes /tmp/bb1124-dex /tmp/bb1124-stubs /tmp/bb1124-driver-classes /tmp/bb1124-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1124-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-modular/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1124-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1124-classes $SRC/com/chenan/flymebobo/*.java $SRC/com/chenan/flymebobo/shade/*.java

# 1b. Driver classes (StreamDriver + CallDriver), compiled and dexed
# separately into assets/stream_driver.bin, same as the historical line.
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1124-driver-classes \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1124-driver-classes && $JDK/bin/jar --create --file /tmp/bb1124-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1124-driver-dex /tmp/bb1124-driver.jar

# 2. Dex (r8 8.5.35 D8, same as the historical line).
cd /tmp/bb1124-classes && $JDK/bin/jar --create --file /tmp/bb1124-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1124-dex /tmp/bb1124-classes.jar

# 2b. Temp apktool copy: version bump in the COPY only.
rm -rf /tmp/bb1124-apktool && cp -r $APKTOOL_DIR /tmp/bb1124-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1124/' /tmp/bb1124-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1124-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1124-apktool

# 3. Resources (apktool must use --use-aapt2).
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1124-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1124-base.apk")
zo = zipfile.ZipFile("/tmp/bb1124-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1124-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1124-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1124-unsigned.apk /tmp/bb1124-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1124-signed.apk /tmp/bb1124-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1124-signed.apk
cp /tmp/bb1124-signed.apk "$OUT"
$BT/apksigner verify --print-certs "$OUT" | grep -q "926879cd3f0f1f75c5140fd40d7ab079e63ed1e3d431aa0321ad31f8691c5877" \
  || { echo "ASSERT FAIL: signer SHA-256 mismatch"; exit 1; }
echo "SIGNER SHA-256 OK: 926879cd...5877"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
