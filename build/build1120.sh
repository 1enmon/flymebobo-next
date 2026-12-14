# v1120 / 2.5.9 模块化字体全面扩展（只出测试包、不上线）：
# wei 点单「把字体模块扩到全部面」+ 定版总规则「字体只
# 有纯黑白两色」。FontShade：mapColor 改纯黑（亮带
# 0xFF000000，取代藏青 0F172A）；新增单面入口
# computeUnit（快照带/自身背景/自身背景压快照带三式）
# 与 judgeOwnBackground；collect 升级（带不透明自底的
# TextView 对自己的底判定——chip/徽章/便签 chip 同路；
# ICON_TAG 矢量图标出图标配色）；walk 认 NOTE_TAG（便
# 签列对自身纸面判定）。面板侧：行走查同轮逐面判定
# （info/music/bottom/clearall/tmhead + 音乐键 tint）、
# 长按菜单两形态单独调度、药丸八形态 + 忙碌药丸 + 手
# 动药丸 + 识别浮卡各接 shadePillSurface/shadeNote-
# FloatCard，回执按面一行（surf=…）。歌词流光字：特效
# 开 = 构建期按皮判定、帧循环消费（亮皮流光压暗侧）；
# 特效关 = pill.lyric 面判定直落字色。角标维持固定设
# 计不纳入。其余同 v1119（可编译 Java 工程 + shade 独
# 立模块零跨区引用；全工程其余类为漂移树原样背景）。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-modular/src
SRC=/tmp/bb1120-src
APKTOOL_DIR=$HOME/workspace/flymebobo-modular/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1120-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked, same as every self-use build since
# v1080 and as baked into the v1111 baseline). The
# repo source keeps the formal value false; both
# directions asserted.
rm -rf /tmp/bb1120-src && cp -r $REPO_SRC /tmp/bb1120-src
python3 - <<'PYEOF'
p = "/tmp/bb1120-src/com/chenan/flymebobo/FestSkin.java"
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
rm -rf /tmp/bb1120-classes /tmp/bb1120-dex /tmp/bb1120-stubs /tmp/bb1120-driver-classes /tmp/bb1120-driver-dex && mkdir -p /tmp/bb1120-classes /tmp/bb1120-dex /tmp/bb1120-stubs /tmp/bb1120-driver-classes /tmp/bb1120-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1120-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-modular/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1120-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1120-classes $SRC/com/chenan/flymebobo/*.java $SRC/com/chenan/flymebobo/shade/*.java

# 1b. Driver classes (StreamDriver + CallDriver), compiled and dexed
# separately into assets/stream_driver.bin, same as the historical line.
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1120-driver-classes \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1120-driver-classes && $JDK/bin/jar --create --file /tmp/bb1120-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1120-driver-dex /tmp/bb1120-driver.jar

# 2. Dex (r8 8.5.35 D8, same as the historical line).
cd /tmp/bb1120-classes && $JDK/bin/jar --create --file /tmp/bb1120-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1120-dex /tmp/bb1120-classes.jar

# 2b. Temp apktool copy: version bump in the COPY only.
rm -rf /tmp/bb1120-apktool && cp -r $APKTOOL_DIR /tmp/bb1120-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1120/' /tmp/bb1120-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1120-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1120-apktool

# 3. Resources (apktool must use --use-aapt2).
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1120-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1120-base.apk")
zo = zipfile.ZipFile("/tmp/bb1120-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1120-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1120-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1120-unsigned.apk /tmp/bb1120-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1120-signed.apk /tmp/bb1120-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1120-signed.apk
cp /tmp/bb1120-signed.apk "$OUT"
$BT/apksigner verify --print-certs "$OUT" | grep -q "926879cd3f0f1f75c5140fd40d7ab079e63ed1e3d431aa0321ad31f8691c5877" \
  || { echo "ASSERT FAIL: signer SHA-256 mismatch"; exit 1; }
echo "SIGNER SHA-256 OK: 926879cd...5877"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
