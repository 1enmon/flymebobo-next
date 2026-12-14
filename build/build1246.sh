# build1246 / 2.6.4.1246 测试包（2.6.4 第三个测试包）：
# v1246（任务定版，基线 v1245）：
# 1）清两条过期待办（走 done() 销账留痕，不直删）。
# 2）昨日回顾功能侧整条取消，只留早报（播报-only）；
#    周回顾（周结）只在 App 内展示（周一 buildWeekly
#    + weekly_speak.txt + 记忆本周结卡），面板不落卡。
# 3）待办链路：本地识别 → AI 分析确认 → 进账；本地
#    识别到即挂面板（暂定标“待确认”），AI 确认后留
#    着、确认不是撤下来；确认后立即进账并立即刷新
#    面板展示位。面板待办 + 询问合用一张卡，占原来
#    昨日总结卡片的位置；最多露 1 条，多条点卡进列表。
# 4）测试区加“待办链路测试”行（三步：挂上/留着/撤下）。
# 5）美团点外卖习惯：保留“常买”、标题只留店名/外卖
#    事件、无金额、来源标清；金额拆去支出账；支出/收入
#    各记一本单独的账（MoneyLedger，分账本存储）。
# 6）记忆本新布局：顶部四筛（全部条目/按人/待办/账本），
#    七类分区逐类口径，通用字段结构，位置类下家/公司
#    两项常驻（读判定同源账）。
# FLAVOR=selfuse（默认）出测试包，FLAVOR=release 出
# 正式校验。
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-modular/src
SRC=/tmp/bb1246-src
APKTOOL_DIR=$HOME/workspace/flymebobo-modular/build/apktool
FLAVOR=${FLAVOR:-selfuse}
if [ "$FLAVOR" = "release" ]; then
  OUT=$HOME/workspace/flymebobo-2.6.4-v1246.apk
else
  OUT=$HOME/workspace/flymebobo-2.6.4-v1246-test.apk
fi
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked, same as every self-use build since
# v1080 and as baked into the v1111 baseline). The
# repo source keeps the formal value false; both
# directions asserted.
rm -rf /tmp/bb1246-src && cp -r $REPO_SRC /tmp/bb1246-src
python3 - <<'PYEOF'
p = "/tmp/bb1246-src/com/chenan/flymebobo/FestSkin.java"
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
awk '/^--- a\/com\/chenan\/flymebobo\/MainActivity/{exit} {print}' $HOME/workspace/flymebobo-modular/build/amap-selfuse.patch > /tmp/bb1246-amap-mr.patch
patch -p1 -d $SRC < /tmp/bb1246-amap-mr.patch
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

# 0e. Release flavor marker (wei decision, 2026-12-09
# 15:40-15:43): RELEASE_FLAVOR stays false in the repo
# source and in selfuse copies; release copies flip it
# to true. With the constant true, javac eliminates the
# guarded test-row / verdict-switch blocks wholesale
# (their titles never reach the release dex; step 7
# asserts this), and TestFlagsFile.refresh short-
# circuits to all-enabled. Same flip family as the
# COLLECTION_ALL_UNLOCKED self-use flip, opposite
# direction. Both directions asserted.
if [ "$FLAVOR" = "release" ]; then
  python3 - <<'PYEOF'
import sys
p = "/tmp/bb1246-src/com/chenan/flymebobo/FeatureFlags.java"
lines = open(p, encoding="utf-8").read().split(chr(10))
hit = -1
for i, ln in enumerate(lines):
    if "public static final boolean RELEASE_FLAVOR =" in ln:
        hit = i
        break
if hit < 0 or lines[hit + 1].strip() != "false;":
    sys.exit("RELEASE_FLAVOR declaration shape unexpected in copy")
lines[hit + 1] = lines[hit + 1].replace("false", "true")
open(p, "w", encoding="utf-8").write(chr(10).join(lines))
print("build-time flip OK: RELEASE_FLAVOR=true in release copy")
PYEOF
  grep -A1 "public static final boolean RELEASE_FLAVOR =" $SRC/com/chenan/flymebobo/FeatureFlags.java | grep -q "true" \
    || { echo "ASSERT FAIL: release copy must have RELEASE_FLAVOR=true"; exit 1; }
else
  grep -q "RELEASE_FLAVOR =" $SRC/com/chenan/flymebobo/FeatureFlags.java \
    || { echo "ASSERT FAIL: RELEASE_FLAVOR missing in selfuse copy"; exit 1; }
  if grep -A1 "public static final boolean RELEASE_FLAVOR =" $SRC/com/chenan/flymebobo/FeatureFlags.java | grep -q "true"; then
    echo "ASSERT FAIL: selfuse copy must keep RELEASE_FLAVOR=false"; exit 1;
  fi
  echo "FLAVOR=selfuse: RELEASE_FLAVOR stays false (test rows present)"
fi
grep -A1 "public static final boolean RELEASE_FLAVOR =" $REPO_SRC/com/chenan/flymebobo/FeatureFlags.java | grep -q "false" \
  || { echo "ASSERT FAIL: repo source must keep RELEASE_FLAVOR=false"; exit 1; }
echo "release flavor marker OK"

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# src-stubs: @hide API compile-time stubs, symbols only, never packaged.
# NOTE (modular step): the shade subpackage is listed explicitly —
# the historical line only globbed the top-level package.
rm -rf /tmp/bb1246-classes /tmp/bb1246-dex /tmp/bb1246-stubs /tmp/bb1246-driver-classes /tmp/bb1246-driver-dex && mkdir -p /tmp/bb1246-classes /tmp/bb1246-dex /tmp/bb1246-stubs /tmp/bb1246-driver-classes /tmp/bb1246-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1246-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-modular/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1246-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1246-classes $SRC/com/chenan/flymebobo/*.java $SRC/com/chenan/flymebobo/shade/*.java

# 1b. Driver classes (StreamDriver + CallDriver), compiled and dexed
# separately into assets/stream_driver.bin, same as the historical line.
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1246-driver-classes \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1246-driver-classes && $JDK/bin/jar --create --file /tmp/bb1246-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1246-driver-dex /tmp/bb1246-driver.jar

# 2. Dex (r8 8.5.35 D8, same as the historical line).
cd /tmp/bb1246-classes && $JDK/bin/jar --create --file /tmp/bb1246-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1246-dex /tmp/bb1246-classes.jar

# 2b. Temp apktool copy: version bump in the COPY only.
rm -rf /tmp/bb1246-apktool && cp -r $APKTOOL_DIR /tmp/bb1246-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.6.4.1246/' -e 's/versionCode: 538/versionCode: 1246/' /tmp/bb1246-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1246-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1246-apktool

# 3. Resources (apktool must use --use-aapt2).
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1246-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1246-base.apk")
zo = zipfile.ZipFile("/tmp/bb1246-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1246-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1246-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1246-unsigned.apk /tmp/bb1246-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1246-signed.apk /tmp/bb1246-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1246-signed.apk
cp /tmp/bb1246-signed.apk "$OUT"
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
# 7. Flavor title check (wei 2026-12-09 release
# rules): the three test-row titles must be ABSENT
# as standalone dex strings in release builds and
# PRESENT in selfuse builds. Dex strings are stored
# as uleb128 utf16-length + MUTF-8 bytes + NUL, so
# the needle is length-byte + title bytes + NUL —
# this matches only the standalone title string,
# not longer strings that merely contain it.
python3 - "$OUT" "$FLAVOR" <<'TITLE_EOF'
import sys, zipfile
apk, flavor = sys.argv[1], sys.argv[2]
z = zipfile.ZipFile(apk)
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
titles = ["\u7acb\u5373\u6d4b\u8bd5\u5230\u5bb6\u63d0\u9192",
          "\u4e3b\u8bbe\u5907\u59d4\u6258\u56de\u653e\u6d4b\u8bd5",
          "\u539f\u901a\u77e5\u97f3\u6548\u6d4b\u8bd5"]
for t in titles:
    needle = bytes([len(t)]) + t.encode("utf-8") + b"\x00"
    found = needle in dex
    if flavor == "release":
        assert not found, "release dex must not contain test-row title: " + t
    else:
        assert found, "selfuse dex must contain test-row title: " + t
    print("TITLE CHECK flavor=%s title=%s found=%s OK"
          % (flavor, t, found))
TITLE_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: flavor title check failed"; exit 1; }
# 8. v1246 dex string check: new strings present, yesterday-review
# strings gone (same standalone-string needle as step 7).
python3 - "$OUT" <<'V1246_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
def needle(t):
    return bytes([len(t)]) + t.encode("utf-8") + b"\x00"
present = ["\u5f85\u529e\u94fe\u8def\u6d4b\u8bd5",
           "com.chenan.flymebobo.TODO_CHANGED",
           "\u7f8e\u56e2\u5916\u5356",
           "\u4e0a\u5468\u5c0f\u7ed3",
           "todoask", "jumpTodo"]
absent = ["digest_speak.txt",
          "buildPagerDigestPage", "buildPagerWeeklyPage",
          "lightMorningDigest", "lightMorningWeekly"]
for t in present:
    assert needle(t) in dex, "v1246 dex must contain: " + t
    print("V1246 CHECK present=%s OK" % t)
for t in absent:
    assert needle(t) not in dex, "v1246 dex must NOT contain: " + t
    print("V1246 CHECK absent=%s OK" % t)
V1246_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1246 dex string check failed"; exit 1; }
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
