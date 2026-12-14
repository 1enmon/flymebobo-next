# build1248 / 2.6.4.1248 测试包（2.6.4 第五个测试包）：
# v1248（任务定版，基线 v1247）：心语重新设计 +
# 记忆分类细化 + 识屏取件码修法 + 设置页「地址」行。
# 心语：九个语音小类各带 AI 开关（aiCls_*，默认全
# 开）+ 五个管控小类（人设/语气/素材/开口时机/
# 反馈学习），按预览样机；声音新增心语播报页与
# 到时提醒页（voiceCls_*/voiceTimed_* 开关行）；
# 做法 A 拆待办提醒（AI 档归心语、固定句档留到
# 时提醒）；提示词按新记忆本分类与取用口径全改。
# 记忆：七大类不动、只拆小类（条目 sub 字段），
# 记忆本卡片加小类 pill，账本支出/收入两维同存
# （渠道+用途/类型+周期）并加两维筛。
# 识屏：纯数字单号 12-14 位放宽到 12-18 位，出码
# 后补建快递卡进待办暂定。设置页记忆本区「教它
# 记住」取消，改成「地址」行（记住家/记住公司，
# 手动、不自动学）。按人记事深化代码只读不动。
# FLAVOR=selfuse（默认）出测试包，FLAVOR=release 出
# 正式校验。
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-modular/src
SRC=/tmp/bb1248-src
APKTOOL_DIR=$HOME/workspace/flymebobo-modular/build/apktool
FLAVOR=${FLAVOR:-selfuse}
if [ "$FLAVOR" = "release" ]; then
  OUT=$HOME/workspace/flymebobo-2.6.4-v1248.apk
else
  OUT=$HOME/workspace/flymebobo-2.6.4-v1248-test.apk
fi
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked, same as every self-use build since
# v1080 and as baked into the v1111 baseline). The
# repo source keeps the formal value false; both
# directions asserted.
rm -rf /tmp/bb1248-src && cp -r $REPO_SRC /tmp/bb1248-src
python3 - <<'PYEOF'
p = "/tmp/bb1248-src/com/chenan/flymebobo/FestSkin.java"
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
awk '/^--- a\/com\/chenan\/flymebobo\/MainActivity/{exit} {print}' $HOME/workspace/flymebobo-modular/build/amap-selfuse.patch > /tmp/bb1248-amap-mr.patch
patch -p1 -d $SRC < /tmp/bb1248-amap-mr.patch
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
p = "/tmp/bb1248-src/com/chenan/flymebobo/FeatureFlags.java"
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
rm -rf /tmp/bb1248-classes /tmp/bb1248-dex /tmp/bb1248-stubs /tmp/bb1248-driver-classes /tmp/bb1248-driver-dex && mkdir -p /tmp/bb1248-classes /tmp/bb1248-dex /tmp/bb1248-stubs /tmp/bb1248-driver-classes /tmp/bb1248-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1248-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-modular/src-stubs/android/view/*.java
# v1248: javac 失败即停（本脚本无 set -e，v1248
# 首轮曾因 NotificationService.java 一个未声明
# 变量导致 javac 报错、脚本照常往下走，产出缺
# NotificationService 的坏包；是 dex 检查拦住
# 的。从此主编译与驱动编译都加出口守卫）。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1248-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1248-classes $SRC/com/chenan/flymebobo/*.java $SRC/com/chenan/flymebobo/shade/*.java \
  || { echo "ASSERT FAIL: javac failed (main sources)"; exit 1; }
echo "javac main OK"

# 1b. Driver classes (StreamDriver + CallDriver), compiled and dexed
# separately into assets/stream_driver.bin, same as the historical line.
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1248-driver-classes \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/CallDriver.java \
  || { echo "ASSERT FAIL: javac failed (driver sources)"; exit 1; }
echo "javac driver OK"
cd /tmp/bb1248-driver-classes && $JDK/bin/jar --create --file /tmp/bb1248-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1248-driver-dex /tmp/bb1248-driver.jar

# 2. Dex (r8 8.5.35 D8, same as the historical line).
cd /tmp/bb1248-classes && $JDK/bin/jar --create --file /tmp/bb1248-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1248-dex /tmp/bb1248-classes.jar

# 2b. Temp apktool copy: version bump in the COPY only.
rm -rf /tmp/bb1248-apktool && cp -r $APKTOOL_DIR /tmp/bb1248-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.6.4.1248/' -e 's/versionCode: 538/versionCode: 1248/' /tmp/bb1248-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1248-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1248-apktool

# 3. Resources (apktool must use --use-aapt2).
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1248-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1248-base.apk")
zo = zipfile.ZipFile("/tmp/bb1248-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1248-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1248-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1248-unsigned.apk /tmp/bb1248-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1248-signed.apk /tmp/bb1248-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1248-signed.apk
cp /tmp/bb1248-signed.apk "$OUT"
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
# 8. v1248 dex string check: v1247 strings kept,
# new v1248 strings present, removed settings-row
# string gone (same standalone-string needle as
# step 7). NOTE: 「教它记住」NOT in absent -- it
# still lives in XinyuEnhActivity (memory book's own
# teach dialog/page header, kept by task); only the
# SETTINGS row was removed, so its exact sub text
# (with ，立刻转正 suffix, unique to the old row)
# is the absent anchor. NOTE 2: the 12-18 digit
# regex is checked as its full literal source
# string; the 韵达 15-digit number itself is a
# runtime input, not a dex literal.
python3 - "$OUT" <<'V1248_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
def needle(t):
    return bytes([len(t)]) + t.encode("utf-8") + b"\x00"
present = ["aiCls_scene", "aiCls_chat", "aiCls_morning",
           "aiCls_home", "aiCls_patrol", "aiCls_offwork",
           "aiCls_weather", "aiCls_summary", "aiCls_todoai",
           "voiceCls_scene", "voiceCls_morning",
           "voiceCls_home", "voiceCls_todoai",
           "voiceTimed_todo", "voiceTimed_charge",
           "voiceTimed_download",
           "aiHomeGreetPrompt", "aiTodoAiPrompt",
           "\u5fc3\u8bed\u64ad\u62a5",
           "\u5230\u65f6\u63d0\u9192",
           "\u8bb0\u4f4f\u5bb6", "\u8bb0\u4f4f\u516c\u53f8",
           "\u5e38\u4e70", "\u5e38\u7528APP",
           "\u4ec5\u51fa\u73b0\u8fc7\u4e00\u6b21\u7684\u4eba",
           "\u5e38\u53bb\u7684\u5e97",
           "\u5230\u5bb6\u95ee\u5019 AI \u5f00\u5173\u5173\u7740\uff0c\u73b0\u7f16\u505c\u3001\u56fa\u5b9a\u53e5\u515c\u5e95",
           "(?<!\\d)(\\d{12,18})(?!\\d)",
           "\u6309\u6e20\u9053\u7b5b",
           "\u6309\u7528\u9014\u7b5b\uff08\u4e8c\u7ea7\uff09",
           "\u8bed\u97f3\u5c0f\u7c7b \u00b7 \u6bcf\u5c0f\u7c7b\u4e00\u4e2a AI \u5f00\u5173"]
absent = ["\u8c01\u662f\u8c01 / \u4e00\u4ef6\u4e8b / \u4e00\u4e2a\u4e60\u60ef\uff0c\u7acb\u523b\u8f6c\u6b63"]
for t in present:
    assert needle(t) in dex, "v1248 dex must contain: " + t
    print("V1248 CHECK present=%s OK" % t)
for t in absent:
    assert needle(t) not in dex, "v1248 dex must NOT contain: " + t
    print("V1248 CHECK absent=%s OK" % t)
V1248_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1248 dex string check failed"; exit 1; }
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
