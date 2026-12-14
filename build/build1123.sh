# v1123 / 2.5.9 信息卡越界回归修复（只出测试包、不上线）：wei 真机报信息卡皮下字色变样。根因两条：① 横屏信息条（信息卡横屏形态）v1121 曾把 ink 改走皮声明、faint 随 lpFaintC 走声明——本版回退模式三元 + lpFaintModeC；② FontShade 的 shadePanelSurfaces 对信息卡/原音乐卡两面按面板合成图采样改色，皮下被景带偏翻掉构建期模式色——本版皮在场时两面整面跳过（skip=skinSelfBg 回执），无皮照旧 v1120。另手动识别药丸直写 WHITE 形式收口走 busyPillInk（逐值不变）。通则：跟皮换字色只有药丸（含识别胶囊）/普通卡/便签/光幕音乐卡；带底自成对的面（信息卡/原音乐卡/验证码卡等）皮下与无皮逐值一致。其余与 v1122 逐字一致（光幕四漏斗皮分支、busyPillInk、标签 tagInkBase、春节/元旦景、便签次级墨均不动）。
# wei 点头「上线」的是预览 skins-redesign-preview.html
# （37 套逐套审定）。本版落：① 春节史诗级主案「灯映万
# 家」景定值 #0D1530→#22335E（画家 drawSpringScene 全
# 从景值派生，红只剩灯笼、金只走烟花）；② 元旦弃公式
# 缺省景、手工定景 #1A1430→#8A4A1E（预览点名修正）；
# ③ 便签次级墨 55%→85% 定死（noteInkSub，预览点名修
# 正）；④ 标签 chip 皮下底改走皮声明 tagInkBase
# （accent 加深 25%，半偶入取整与预览 37 套印值逐值
# 一致）；⑤ 光幕音乐卡四脸（歌名/歌手/歌词/进度）改
# 走皮声明（inkTitle/inkSub/inkBody/inkTime，新增
# screenLyricInk/screenTimeInk 两漏斗，无皮逐值不
# 变）；⑥ 识别胶囊主字走 busyPillInk 皮声明收口（三
# 形态共用一漏斗）；⑦ FontShade 收口（判定本体一字
# 未动）：皮在场时面板行走查与药丸/忙碌药丸面采样不
# 落色（skip=skinDecl 回执），声明优先、FontShade 只
# 管无皮；歌词流光判定缓存皮下定死亮侧。其余 35 套
# 景/边框/纸面经逐套核对与预览一致、未动。COLLECTION_
# ALL_UNLOCKED 构建期副本翻 true、仓库源保持 false。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-modular/src
SRC=/tmp/bb1123-src
APKTOOL_DIR=$HOME/workspace/flymebobo-modular/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1123-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked, same as every self-use build since
# v1080 and as baked into the v1111 baseline). The
# repo source keeps the formal value false; both
# directions asserted.
rm -rf /tmp/bb1123-src && cp -r $REPO_SRC /tmp/bb1123-src
python3 - <<'PYEOF'
p = "/tmp/bb1123-src/com/chenan/flymebobo/FestSkin.java"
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
rm -rf /tmp/bb1123-classes /tmp/bb1123-dex /tmp/bb1123-stubs /tmp/bb1123-driver-classes /tmp/bb1123-driver-dex && mkdir -p /tmp/bb1123-classes /tmp/bb1123-dex /tmp/bb1123-stubs /tmp/bb1123-driver-classes /tmp/bb1123-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1123-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-modular/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1123-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1123-classes $SRC/com/chenan/flymebobo/*.java $SRC/com/chenan/flymebobo/shade/*.java

# 1b. Driver classes (StreamDriver + CallDriver), compiled and dexed
# separately into assets/stream_driver.bin, same as the historical line.
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1123-driver-classes \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1123-driver-classes && $JDK/bin/jar --create --file /tmp/bb1123-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1123-driver-dex /tmp/bb1123-driver.jar

# 2. Dex (r8 8.5.35 D8, same as the historical line).
cd /tmp/bb1123-classes && $JDK/bin/jar --create --file /tmp/bb1123-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1123-dex /tmp/bb1123-classes.jar

# 2b. Temp apktool copy: version bump in the COPY only.
rm -rf /tmp/bb1123-apktool && cp -r $APKTOOL_DIR /tmp/bb1123-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1123/' /tmp/bb1123-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1123-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1123-apktool

# 3. Resources (apktool must use --use-aapt2).
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1123-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1123-base.apk")
zo = zipfile.ZipFile("/tmp/bb1123-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1123-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1123-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1123-unsigned.apk /tmp/bb1123-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1123-signed.apk /tmp/bb1123-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1123-signed.apk
cp /tmp/bb1123-signed.apk "$OUT"
$BT/apksigner verify --print-certs "$OUT" | grep -q "926879cd3f0f1f75c5140fd40d7ab079e63ed1e3d431aa0321ad31f8691c5877" \
  || { echo "ASSERT FAIL: signer SHA-256 mismatch"; exit 1; }
echo "SIGNER SHA-256 OK: 926879cd...5877"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
