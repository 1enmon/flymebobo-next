# build1183 / 2.6.0（基线 v1182）：三件事，wei 2026-12-08 23:15 点 ok。①基站取证全走回调刷新（_81 日志实证修法）：fetchCellInto 与登记 registerPlaceEnv 的基站采集收口到 collectCellIdsCallbackFirst——requestCellInfoUpdate 回调落地且解析出非空 ID 集才算命中（via=cb、名单顺手刷新直读缓存）；回调返空名单/全 ID 不可解析（节拍/通知路径 2–10ms 即返空名单、旧实现照单全收标 cellGot 的实证形态）回落直读（via=direct）；等待计入整场 2.5 秒预算不拉长，fetch 回执加 cellvia=cb|direct。评估侧连带修：fsnap 的 cell fresh 只认 cellGot 且名单非空（空集不再冒充 fresh 挡 carry）；currentCellIds/currentCellIdsDirect 空集不入 60 秒缓存（一次限频不再放大成一分钟缺席）。基站变化回调 onCellInfoEvent 直接吃系统送达的名单本体、不再回头直读（空才回落直读）；登记种子名单异步回调刷新校一次。登记另修：空采不覆写旧基线——某组本次采到空集而旧基线非空时保留旧值（回执 keep=、计数按有效基线计），修 _81 实证「21:55:25 设家二合一登记时蓝牙可见集为空、ManBtFp 被整表覆写成空串、蓝牙组整晚无基线可比恒 U2」（同批定位：与 live 路径无差异，是时间差不是路径差；22:46 后 bt:Y 恢复与学习侧 BtFp 计数攒满转正吻合）；ManWifiBssid 不在保留之列（v1166 口径不变）。②最近任务横滑被抢（调查案 A+B）：案 A——ImmersiveSceneGuard.noteOverviewSmEdge 的 sm 边 false 不再零防抖即退，改喂退出候选 feedOverviewExitEvidence（同探针/应用腿，连续 700ms 判退），滞留期内 true 边清候选取消退出；另设硬上限 SM_EXIT_FORCE_MS=2000ms：首个 false 边起 2 秒仍未判退则强制退（via=smforce，代际+候选起记时刻双认防误杀）。案 B——BubbleWindow.applyLightDotPos 删无条件清 FLAG_NOT_TOUCHABLE 行，清/置旗只许 syncLightDotTouchGate 按仲裁（want=lightDotVisualOff||lightOverviewDotOff）做，并在 applyLightDotPos 尾部补一次 sync 收尾（全树约 28 个调用点逐一过：lightDotParams.flags 的写者从此只剩 sync 一处；其余调用点只写 x/y/height/gravity，无一处依赖「apply 后旗必清」——常规态 want=false 时 sync 照样清旗，v850 横屏吃手势行为不变；9013 行 lightSwipeParams 是小签实体带窗口自己的旗、每次 show 重评且 overview 在场时入口守门+摘窗，不在本案范围）。③可观测性：chipStateFace 加回执 Chip face=headphone|speaker|speaker-dim + 原始料摘要（hpOnly/worn/homeBypass/switchClosed），同组合去重只打一次，仅加日志不改行为。种子/签名/三件套同前，不推 GitHub。自 build1182.sh 复制改版本号与本头注。
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-modular/src
SRC=/tmp/bb1183-src
APKTOOL_DIR=$HOME/workspace/flymebobo-modular/build/apktool
FLAVOR=${FLAVOR:-selfuse}
if [ "$FLAVOR" = "release" ]; then
  OUT=/tmp/bb1183-release-check.apk
else
  OUT=$HOME/workspace/flymebobo-2.6.0-v1183-test.apk
fi
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked, same as every self-use build since
# v1080 and as baked into the v1111 baseline). The
# repo source keeps the formal value false; both
# directions asserted.
rm -rf /tmp/bb1183-src && cp -r $REPO_SRC /tmp/bb1183-src
python3 - <<'PYEOF'
p = "/tmp/bb1183-src/com/chenan/flymebobo/FestSkin.java"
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
awk '/^--- a\/com\/chenan\/flymebobo\/MainActivity/{exit} {print}' $HOME/workspace/flymebobo-modular/build/amap-selfuse.patch > /tmp/bb1183-amap-mr.patch
patch -p1 -d $SRC < /tmp/bb1183-amap-mr.patch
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
rm -rf /tmp/bb1183-classes /tmp/bb1183-dex /tmp/bb1183-stubs /tmp/bb1183-driver-classes /tmp/bb1183-driver-dex && mkdir -p /tmp/bb1183-classes /tmp/bb1183-dex /tmp/bb1183-stubs /tmp/bb1183-driver-classes /tmp/bb1183-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1183-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-modular/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1183-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1183-classes $SRC/com/chenan/flymebobo/*.java $SRC/com/chenan/flymebobo/shade/*.java

# 1b. Driver classes (StreamDriver + CallDriver), compiled and dexed
# separately into assets/stream_driver.bin, same as the historical line.
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1183-driver-classes \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1183-driver-classes && $JDK/bin/jar --create --file /tmp/bb1183-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1183-driver-dex /tmp/bb1183-driver.jar

# 2. Dex (r8 8.5.35 D8, same as the historical line).
cd /tmp/bb1183-classes && $JDK/bin/jar --create --file /tmp/bb1183-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1183-dex /tmp/bb1183-classes.jar

# 2b. Temp apktool copy: version bump in the COPY only.
rm -rf /tmp/bb1183-apktool && cp -r $APKTOOL_DIR /tmp/bb1183-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.6.0/' -e 's/versionCode: 538/versionCode: 1183/' /tmp/bb1183-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1183-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1183-apktool

# 3. Resources (apktool must use --use-aapt2).
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1183-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1183-base.apk")
zo = zipfile.ZipFile("/tmp/bb1183-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1183-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1183-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1183-unsigned.apk /tmp/bb1183-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1183-signed.apk /tmp/bb1183-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1183-signed.apk
cp /tmp/bb1183-signed.apk "$OUT"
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
