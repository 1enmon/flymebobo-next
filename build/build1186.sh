# build1186 / 2.6.0（基线 v1185）：判定取证定位腿加速（两段式），wei 2026-12-09 00:09–00:19 连定。只动 VoiceAnnouncer 的取证定位腿与取证编排，判定规则/票制/半径一字未动：①够新的旧点直用——定位腿先查 gps/network/passive 三源 lastKnown＋被动喂点，年龄 ≤60s 且精度可用者直接作本趟读数（gpsSrc=lastknown），零主动请求；②快组先行、定局免采——doFetch 改两段：先采 WiFi/基站/蓝牙三组快组并按现行票制预判（fastGroupsSettle 逐项同 verdictEval 口径），家/工作两地都定局（铁证/够票判家=gpsSkip=quorum；三组全 N、定位翻不了盘=gpsSkip=fast-all-n，仅 2of4 口径；无可比材料同 quorum）才免采定位，票面未定照常采；③两段式分腿——找家阶段（基站会话/proving/WiFi·解锁·蓝牙触发等一切未落判到家的轮次）GPS＋网络双腿并行、精度择优、现行 2.5s 预算不变；通知模式（已落判到家、仅 place=home 的 trigger=notif 刷新轮）定位腿只走 network provider、绝不向 GPS 发主动请求（gpsSrc=network(mode=notif)，lastKnown/carry 照用）；④被动监听保热度——App 进程挂 passive provider 被动监听（只收系统分发、零主动请求、耗电近零），新点喂 lastKnown 通道，注册回执 Verdict passive feed on；⑤离家 GPS 复核——通知模式轮构成 home→away 落判时不定案：本拍按 home 锁存出结论，后台立即补一趟 away-confirm 全组复核轮（双腿含 GPS 主动取点）定案（GPS 投 Y/翻家=revoked、GPS 投 N 或全排除仍成立=confirmed、GPS 弃权且全排除不成立=held 维持锁存），每次落判离家都补、无周期上限，回执锚 away-confirm=gps；⑥网络点 acc+20——仅家·通知模式轮里网络来源点的投票 acc 按原始+20 计（Y 带与 dist−acc>300 离家门同吃），GPS 点/工作/找家轮不加，回执 acc 打「原始+20」。范围护栏：本批只限判定取证定位腿——天气/恶劣天气/记忆本采样/手动设家等其他精确定位消费方（MorningReceiver 的 requestSingleUpdate 双源路与 currentPreciseFix，v1135 GPS 优先按精度择优）一概未碰。PowerStats 判定取证账照旧记账（趟数/时长自然变小、系数不动）。种子/签名/三件套同前，不推 GitHub。自 build1185.sh 复制改版本号与本头注。
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-modular/src
SRC=/tmp/bb1186-src
APKTOOL_DIR=$HOME/workspace/flymebobo-modular/build/apktool
FLAVOR=${FLAVOR:-selfuse}
if [ "$FLAVOR" = "release" ]; then
  OUT=/tmp/bb1186-release-check.apk
else
  OUT=$HOME/workspace/flymebobo-2.6.0-v1186-test.apk
fi
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked, same as every self-use build since
# v1080 and as baked into the v1111 baseline). The
# repo source keeps the formal value false; both
# directions asserted.
rm -rf /tmp/bb1186-src && cp -r $REPO_SRC /tmp/bb1186-src
python3 - <<'PYEOF'
p = "/tmp/bb1186-src/com/chenan/flymebobo/FestSkin.java"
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
awk '/^--- a\/com\/chenan\/flymebobo\/MainActivity/{exit} {print}' $HOME/workspace/flymebobo-modular/build/amap-selfuse.patch > /tmp/bb1186-amap-mr.patch
patch -p1 -d $SRC < /tmp/bb1186-amap-mr.patch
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
rm -rf /tmp/bb1186-classes /tmp/bb1186-dex /tmp/bb1186-stubs /tmp/bb1186-driver-classes /tmp/bb1186-driver-dex && mkdir -p /tmp/bb1186-classes /tmp/bb1186-dex /tmp/bb1186-stubs /tmp/bb1186-driver-classes /tmp/bb1186-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1186-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-modular/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1186-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1186-classes $SRC/com/chenan/flymebobo/*.java $SRC/com/chenan/flymebobo/shade/*.java

# 1b. Driver classes (StreamDriver + CallDriver), compiled and dexed
# separately into assets/stream_driver.bin, same as the historical line.
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1186-driver-classes \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1186-driver-classes && $JDK/bin/jar --create --file /tmp/bb1186-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1186-driver-dex /tmp/bb1186-driver.jar

# 2. Dex (r8 8.5.35 D8, same as the historical line).
cd /tmp/bb1186-classes && $JDK/bin/jar --create --file /tmp/bb1186-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1186-dex /tmp/bb1186-classes.jar

# 2b. Temp apktool copy: version bump in the COPY only.
rm -rf /tmp/bb1186-apktool && cp -r $APKTOOL_DIR /tmp/bb1186-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.6.0/' -e 's/versionCode: 538/versionCode: 1186/' /tmp/bb1186-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1186-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1186-apktool

# 3. Resources (apktool must use --use-aapt2).
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1186-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1186-base.apk")
zo = zipfile.ZipFile("/tmp/bb1186-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1186-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1186-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1186-unsigned.apk /tmp/bb1186-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1186-signed.apk /tmp/bb1186-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1186-signed.apk
cp /tmp/bb1186-signed.apk "$OUT"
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
