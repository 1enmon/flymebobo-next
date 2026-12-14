# v1125 / 2.5.9（只出测试包、不上线）：① 春节史诗皮全量（wei 队列第二件）：主案「灯映万家」五层景 drawSpringScene 重画（夜空五段渐变+满月疏星→远山村落窗火→檐下四串灯笼→三组错峰动画烟花→金福牌/雪梅/爆竹串/剪纸小羊+金粉缓落）+ 史诗皮边 drawSpringRim（金双线+回纹带+四角垂灯笼/如意云纹，小面只双线）+ 药丸顶缘灯笼排与福字挂牌 + 便签洒金（纸面与字色声明维持 v1122 定版，冲突见报告）+ 小签灯笼字形 + 桌面图标按预览重绘。② 黑/白模式移除（wei 定版）：设置页黑/白分段摘除、深浅改由通用皮肤选中款 lightSide 派生（FeatureFlags.panelWhite/applyCommonSkinSelection；load 存量迁移 原黑→曜石/原白→月白、新装缺省曜石，App 侧一次性落盘迁移 migrateSkinBaselineIfNeeded）；MainActivity 的 dismissFestSkinIfActive/clearCommonSkinIfSet/clearFestSkinManualIfSet 旧路径删除，退出法改皮肤页点选。③ 皮肤选择统一一页（wei 定版）：CommonSkinActivity 改「皮肤」页——三组折叠卡（通用皮肤 6 / 节日皮肤 13 / 节气皮肤 24，全名），默认收起、当前选中款所在组自动展开、卡头显组内选中款名；节日/节气已解锁可手动选、未解锁灰置标解锁日；FestCollectionActivity 与设置页收藏入口行整段摘除。COLLECTION_ALL_UNLOCKED 构建期副本翻 true、仓库源保持 false。自 v1124 脚本复制。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-modular/src
SRC=/tmp/bb1125-src
APKTOOL_DIR=$HOME/workspace/flymebobo-modular/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1125-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked, same as every self-use build since
# v1080 and as baked into the v1111 baseline). The
# repo source keeps the formal value false; both
# directions asserted.
rm -rf /tmp/bb1125-src && cp -r $REPO_SRC /tmp/bb1125-src
python3 - <<'PYEOF'
p = "/tmp/bb1125-src/com/chenan/flymebobo/FestSkin.java"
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
rm -rf /tmp/bb1125-classes /tmp/bb1125-dex /tmp/bb1125-stubs /tmp/bb1125-driver-classes /tmp/bb1125-driver-dex && mkdir -p /tmp/bb1125-classes /tmp/bb1125-dex /tmp/bb1125-stubs /tmp/bb1125-driver-classes /tmp/bb1125-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1125-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-modular/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1125-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1125-classes $SRC/com/chenan/flymebobo/*.java $SRC/com/chenan/flymebobo/shade/*.java

# 1b. Driver classes (StreamDriver + CallDriver), compiled and dexed
# separately into assets/stream_driver.bin, same as the historical line.
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1125-driver-classes \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1125-driver-classes && $JDK/bin/jar --create --file /tmp/bb1125-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1125-driver-dex /tmp/bb1125-driver.jar

# 2. Dex (r8 8.5.35 D8, same as the historical line).
cd /tmp/bb1125-classes && $JDK/bin/jar --create --file /tmp/bb1125-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1125-dex /tmp/bb1125-classes.jar

# 2b. Temp apktool copy: version bump in the COPY only.
rm -rf /tmp/bb1125-apktool && cp -r $APKTOOL_DIR /tmp/bb1125-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1125/' /tmp/bb1125-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1125-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1125-apktool

# 3. Resources (apktool must use --use-aapt2).
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1125-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1125-base.apk")
zo = zipfile.ZipFile("/tmp/bb1125-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1125-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1125-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1125-unsigned.apk /tmp/bb1125-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1125-signed.apk /tmp/bb1125-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1125-signed.apk
cp /tmp/bb1125-signed.apk "$OUT"
$BT/apksigner verify --print-certs "$OUT" | grep -q "926879cd3f0f1f75c5140fd40d7ab079e63ed1e3d431aa0321ad31f8691c5877" \
  || { echo "ASSERT FAIL: signer SHA-256 mismatch"; exit 1; }
echo "SIGNER SHA-256 OK: 926879cd...5877"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
