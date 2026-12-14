# build1182 / 2.6.0（基线 v1181）：面板手动出口片改单钮两态——wei 2026-12-08 22:26–22:39 连定封板（本日中间稿的三档选择/并排两钮/静音档诸稿全部作废、不留痕）。①形态：一颗钮两副脸——手动未设=状态钮：脸问 VoiceAnnouncer.chipStateFace，只读状态原始料（耳机插没插/仅耳机开关/到家扬声器家规/社死扬声器开关），不读 effectiveOutlet/outletWithDetail 出口判定结论。三行脸表：声音在扬声器→脸耳机（点=钉耳机，即切仅耳机模式同一套门；没插耳机点了一样钉、真仅耳机语义不出声）；声音在耳机→脸扬声器（点=钉扬声器）；当前无声（离家被社死关着/仅耳机开着没戴）→脸扬声器。社死离家不单独立规矩、原始料自然落表。手动已设=恢复钮：脸恒定KIND_AUTO 回退箭头，点=清手动回自动、重建后变回状态钮。高亮：恢复形态恒青绿实底；状态形态有声青绿、无声转灰。钮 36dp×22dp、片盒/触摸/片宽占位 50dp 与 v1181 一字不动；SegIconView 新增 KIND_AUTO 一种脸。②常驻 voiceChipAlways 只改可见性（开=钮常在、含没插耳机时），两态与恢复路径不变。③手动取值三类：未设/钉扬声器/钉耳机；手点最高优先级不变；parse 只认 speaker/headphone、旧存值同名直迁、v1089 压制折算不变。④钉耳机=仅耳机模式同一套门（wei 补明）：headphoneGatePass 早退条件收口——manual=headphone 时无论仅耳机开关都落下方仅耳机模式本体的 scanHeadphones 扫描段（指定耳机扫描、没耳机不出声），手动只是换触发方、不另造耳机逻辑；新路打专属锚 Voice gate outlet manual headphone scan (manual pin, door off)。此收口正好补掉 v1181 回执核出的「仅耳机关+手动耳机+没耳机漏到扬声器」格。⑤到家提醒/OrigSound/试听/出口判定（effectiveOutlet、outletWithDetail）逐值与 v1181 一致、未动（静音稿作废后全部回退）。判定引擎/腿序/去重/心语闸门/v1180 状态机不动。种子/签名/三件套同前，不推 GitHub。自 build1181.sh 复制改版本号与本头注。
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-modular/src
SRC=/tmp/bb1182-src
APKTOOL_DIR=$HOME/workspace/flymebobo-modular/build/apktool
FLAVOR=${FLAVOR:-selfuse}
if [ "$FLAVOR" = "release" ]; then
  OUT=/tmp/bb1182-release-check.apk
else
  OUT=$HOME/workspace/flymebobo-2.6.0-v1182-test.apk
fi
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked, same as every self-use build since
# v1080 and as baked into the v1111 baseline). The
# repo source keeps the formal value false; both
# directions asserted.
rm -rf /tmp/bb1182-src && cp -r $REPO_SRC /tmp/bb1182-src
python3 - <<'PYEOF'
p = "/tmp/bb1182-src/com/chenan/flymebobo/FestSkin.java"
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
# v1151: 只取补丁的 MorningReceiver hunk（原
# MainActivity hunk 是给已删除的 Key 录入行写
# amapKeySrc 标记用的，随行删除弃用——预置值
# 经 amapKey() 的 seed 路径生效，用户值优先的
# 标记位从此无写入方、恒走预置，与「设置页不
# 要输入」的定版一致）。
awk '/^--- a\/com\/chenan\/flymebobo\/MainActivity/{exit} {print}' $HOME/workspace/flymebobo-modular/build/amap-selfuse.patch > /tmp/bb1182-amap-mr.patch
patch -p1 -d $SRC < /tmp/bb1182-amap-mr.patch
grep -q "AMAP_KEY_SEED" $SRC/com/chenan/flymebobo/MorningReceiver.java \
  || { echo "ASSERT FAIL: amap preset missing in build copy"; exit 1; }
if grep -rq "AMAP_KEY_SEED" $REPO_SRC; then
  echo "ASSERT FAIL: repo source must stay seed-free"; exit 1;
fi
echo "amap preset applied to build copy only"

# 0c. Caiyun seed preset (wei decision, 2026-12-08):
# SELFUSE-ONLY — the untracked build/caiyun-seed-
# selfuse.patch injects the encoded seed bytes
# behind MorningReceiver.caiyunKey() into the build
# COPY only (same management tier as the qqfree /
# legacy caiyun self-use patches: never committed,
# never in the repo source). Release builds must
# NOT apply it: FLAVOR=release skips the patch and
# asserts the copy stays seed-free, so the release
# chain (amap primary, caiyun dormant) holds by
# construction. The runtime flavor config is
# written by the app itself from seed presence
# (MorningReceiver.wxFlavor), not by this script.
if [ "$FLAVOR" = "selfuse" ]; then
  patch -p1 -d $SRC < $HOME/workspace/flymebobo-modular/build/caiyun-seed-selfuse.patch
  grep -q "CAIYUN_KEY_SEED" $SRC/com/chenan/flymebobo/MorningReceiver.java \
    || { echo "ASSERT FAIL: caiyun seed missing in selfuse build copy"; exit 1; }
  echo "caiyun seed applied to build copy (FLAVOR=selfuse)"
else
  if grep -rq "CAIYUN_KEY_SEED" $SRC; then
    echo "ASSERT FAIL: release build copy must not contain the caiyun seed"; exit 1;
  fi
  echo "FLAVOR=release: caiyun seed patch skipped (release chain: amap primary)"
fi
if grep -rq "CAIYUN_KEY_SEED" $REPO_SRC; then
  echo "ASSERT FAIL: repo source must stay caiyun-seed-free"; exit 1;
fi

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# src-stubs: @hide API compile-time stubs, symbols only, never packaged.
# NOTE (modular step): the shade subpackage is listed explicitly —
# the historical line only globbed the top-level package.
rm -rf /tmp/bb1182-classes /tmp/bb1182-dex /tmp/bb1182-stubs /tmp/bb1182-driver-classes /tmp/bb1182-driver-dex && mkdir -p /tmp/bb1182-classes /tmp/bb1182-dex /tmp/bb1182-stubs /tmp/bb1182-driver-classes /tmp/bb1182-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1182-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-modular/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1182-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1182-classes $SRC/com/chenan/flymebobo/*.java $SRC/com/chenan/flymebobo/shade/*.java

# 1b. Driver classes (StreamDriver + CallDriver), compiled and dexed
# separately into assets/stream_driver.bin, same as the historical line.
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1182-driver-classes \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1182-driver-classes && $JDK/bin/jar --create --file /tmp/bb1182-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1182-driver-dex /tmp/bb1182-driver.jar

# 2. Dex (r8 8.5.35 D8, same as the historical line).
cd /tmp/bb1182-classes && $JDK/bin/jar --create --file /tmp/bb1182-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1182-dex /tmp/bb1182-classes.jar

# 2b. Temp apktool copy: version bump in the COPY only.
rm -rf /tmp/bb1182-apktool && cp -r $APKTOOL_DIR /tmp/bb1182-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.6.0/' -e 's/versionCode: 538/versionCode: 1182/' /tmp/bb1182-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1182-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1182-apktool

# 3. Resources (apktool must use --use-aapt2).
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1182-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1182-base.apk")
zo = zipfile.ZipFile("/tmp/bb1182-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1182-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1182-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1182-unsigned.apk /tmp/bb1182-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1182-signed.apk /tmp/bb1182-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1182-signed.apk
cp /tmp/bb1182-signed.apk "$OUT"
$BT/apksigner verify --print-certs "$OUT" | grep -q "926879cd3f0f1f75c5140fd40d7ab079e63ed1e3d431aa0321ad31f8691c5877" \
  || { echo "ASSERT FAIL: signer SHA-256 mismatch"; exit 1; }
echo "SIGNER SHA-256 OK: 926879cd...5877"

# 6. Plaintext scan: the caiyun key must appear
# NOWHERE in the package (any entry, UTF-8 or
# UTF-16LE forms). The key is re-read from the
# legacy selfuse patch inside this step only and
# is never echoed.
python3 - "$OUT" <<'SCAN_EOF'
import re, os, sys, zipfile
old = open(os.path.expanduser("~/workspace/flymebobo-next/build/caiyun-selfuse.patch"), encoding="utf-8").read()
key = re.search(r"api\.caiyunapp\.com/v2\.6/([^/]+)/", old).group(1)
needles = [key.encode("utf-8"), key.encode("utf-16-le")]
hits = 0
z = zipfile.ZipFile(sys.argv[1])
for name in z.namelist():
    data = z.read(name)
    for n in needles:
        if n in data:
            hits += 1
print("CAIYUN PLAINTEXT SCAN: entries=%d hits=%d" % (len(z.namelist()), hits))
assert hits == 0, "caiyun key plaintext found in package"
SCAN_EOF
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
