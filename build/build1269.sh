# build1269 / 2.6.4.1269 测试包：
# v1269（wei 2026-12-15 定做，基线 v1268）：修
# 2026-12-15 早上日志（BubbleNotify_38_qf4h.log，
# 08:15–09:47）里的一批问题。测试包，不做新功能。
# A. AI 打标去置信度门（wei 原话：AI 那边不要可信
# 度；可信度是真对本地的）：NS 里 conf<95 换标
# normal 的门删掉（只记日志），conf>=95 才沉淀
# 改成无条件 learnMulti；本地机制不动
# （CONFIRM_MIN=2、matchMulti 准确度门、
# correctTag）。
# B. （取消）本地词表 08:16:41 的清空是 wei 专门
# 点的，不是 bug——不恢复、不加固、不动清空钮；
# 本版对 LearnedTags / MainActivity 零改动。
# C1. SettingsStore 保存撤掉 /data/local/tmp 写
# 腿（自 v464 起 SELinux-blocked 的死腿，每回
# 保存都报 fail）；读腿保留。
# C2. 高德裁判腿静默 no-key：fetchAmapWeather 的
# no-key 路原来不记日志，现自报；amapKey 里存值
# 解出空串别直接回，掉到种子路；种子被旧标记
# （user/cleared）拦下时也记一行。源顺序不动。
# C3. GPS 单次定位 10 秒 → 30 秒（隔夜冷启动
# 10 秒内拿不到 fix，17 次退城市兜底；≤100m
# 一到就提前收工，上限只影响慢路）。
# C4. catalog 导出冷启动竞态：首读 key 不在时
# 等 2 秒重读一次，仍没有才记失败。
# C5. AicyTts 换 token 失败：冷启动时 Flyme 账
# 号未就绪，45 秒后重试已成功——无代码改动。
# C6. SWAP2 "holder timeouts=a factory=b" 只是
# 探查日志，后一行 layout OK——不是失败，无改动。
# FLAVOR=selfuse（默认）出测试包，FLAVOR=release 出
# 正式校验。
# v1250 起本脚本加 set -e：任一步失败即停，不许产
# 坏包（v1248 曾因 javac 报错未停产过坏包；主编译
# 与驱动编译的出口守卫保留）。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-modular/src
SRC=/tmp/bb1269-src
APKTOOL_DIR=$HOME/workspace/flymebobo-modular/build/apktool
FLAVOR=${FLAVOR:-selfuse}
if [ "$FLAVOR" = "release" ]; then
  OUT=$HOME/workspace/flymebobo-2.6.4-v1269.apk
else
  OUT=$HOME/workspace/flymebobo-2.6.4-v1269-test.apk
fi
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked, same as every self-use build since
# v1080 and as baked into the v1111 baseline). The
# repo source keeps the formal value false; both
# directions asserted.
rm -rf /tmp/bb1269-src && cp -r $REPO_SRC /tmp/bb1269-src
python3 - <<'PYEOF'
p = "/tmp/bb1269-src/com/chenan/flymebobo/FestSkin.java"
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
awk '/^--- a\/com\/chenan\/flymebobo\/MainActivity/{exit} {print}' $HOME/workspace/flymebobo-modular/build/amap-selfuse.patch > /tmp/bb1269-amap-mr.patch
patch -p1 -d $SRC < /tmp/bb1269-amap-mr.patch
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
# asserts the copy stays seed-free. The runtime
# flavor config is written by the app itself from
# seed presence (MorningReceiver.wxFlavor) — v1267
# 起发布味 wxFlavor() 恒为 release、链里 selfuse
# 分支另有常量守卫，发布味链只剩和风→高德。
if [ "$FLAVOR" = "selfuse" ]; then
  patch -p1 -d $SRC < $HOME/workspace/flymebobo-modular/build/caiyun-seed-selfuse.patch
  grep -q "CAIYUN_KEY_SEED" $SRC/com/chenan/flymebobo/MorningReceiver.java \
    || { echo "ASSERT FAIL: caiyun seed missing in selfuse build copy"; exit 1; }
  echo "caiyun seed applied to build copy (FLAVOR=selfuse)"
else
  if grep -rq "CAIYUN_KEY_SEED" $SRC; then
    echo "ASSERT FAIL: release build copy must not contain the caiyun seed"; exit 1;
  fi
  echo "FLAVOR=release: caiyun seed patch skipped (release chain: qweather primary, amap fallback)"
fi
if grep -rq "CAIYUN_KEY_SEED" $REPO_SRC; then
  echo "ASSERT FAIL: repo source must stay caiyun-seed-free"; exit 1;
fi

# 0d. QWeather seed preset (wei decision, 2026-12-15
# 05:40-05:42): BOTH flavors — the untracked
# build/qweather-seed.patch injects the encoded Key
# + dedicated Host seed bytes behind MorningReceiver
# .qweatherKey()/qweatherHost() into the build COPY
# only (same management tier as the caiyun/amap
# seed patches: never committed, never in the repo
# source). Release builds NEED it: qweather is the
# release primary source (amap fallback); selfuse
# builds need it too for the dual-compare leg. The
# repo source must stay seed-free; both directions
# asserted. This is wei's explicit exception to
# "keys must never be built into the APK": his
# qweather key ships in the release for users' free
# use (daily call limit, stops for the day when
# exceeded, no charge); he accepted the risk on
# that basis.
patch -p1 -d $SRC < $HOME/workspace/flymebobo-modular/build/qweather-seed.patch
grep -q "QWEATHER_KEY_SEED" $SRC/com/chenan/flymebobo/MorningReceiver.java \
  || { echo "ASSERT FAIL: qweather key seed missing in build copy"; exit 1; }
grep -q "QWEATHER_HOST_SEED" $SRC/com/chenan/flymebobo/MorningReceiver.java \
  || { echo "ASSERT FAIL: qweather host seed missing in build copy"; exit 1; }
if grep -rq "QWEATHER_KEY_SEED" $REPO_SRC; then
  echo "ASSERT FAIL: repo source must stay qweather-key-seed-free"; exit 1;
fi
if grep -rq "QWEATHER_HOST_SEED" $REPO_SRC; then
  echo "ASSERT FAIL: repo source must stay qweather-host-seed-free"; exit 1;
fi
echo "qweather seed applied to build copy (FLAVOR=$FLAVOR)"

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
p = "/tmp/bb1269-src/com/chenan/flymebobo/FeatureFlags.java"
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
rm -rf /tmp/bb1269-classes /tmp/bb1269-dex /tmp/bb1269-stubs /tmp/bb1269-driver-classes /tmp/bb1269-driver-dex && mkdir -p /tmp/bb1269-classes /tmp/bb1269-dex /tmp/bb1269-stubs /tmp/bb1269-driver-classes /tmp/bb1269-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1269-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-modular/src-stubs/android/view/*.java
# v1248: javac 失败即停（本脚本无 set -e，v1248
# 首轮曾因 NotificationService.java 一个未声明
# 变量导致 javac 报错、脚本照常往下走，产出缺
# NotificationService 的坏包；是 dex 检查拦住
# 的。从此主编译与驱动编译都加出口守卫）。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1269-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1269-classes $SRC/com/chenan/flymebobo/*.java $SRC/com/chenan/flymebobo/shade/*.java \
  || { echo "ASSERT FAIL: javac failed (main sources)"; exit 1; }
echo "javac main OK"

# 1b. Driver classes (StreamDriver + CallDriver), compiled and dexed
# separately into assets/stream_driver.bin, same as the historical line.
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1269-driver-classes \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/CallDriver.java \
  || { echo "ASSERT FAIL: javac failed (driver sources)"; exit 1; }
echo "javac driver OK"
cd /tmp/bb1269-driver-classes && $JDK/bin/jar --create --file /tmp/bb1269-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1269-driver-dex /tmp/bb1269-driver.jar

# 2. Dex (r8 8.5.35 D8, same as the historical line).
cd /tmp/bb1269-classes && $JDK/bin/jar --create --file /tmp/bb1269-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1269-dex /tmp/bb1269-classes.jar

# 2b. Temp apktool copy: version bump in the COPY only.
rm -rf /tmp/bb1269-apktool && cp -r $APKTOOL_DIR /tmp/bb1269-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.6.4.1269/' -e 's/versionCode: 538/versionCode: 1269/' /tmp/bb1269-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1269-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1269-apktool

# 3. Resources (apktool must use --use-aapt2).
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1269-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1269-base.apk")
zo = zipfile.ZipFile("/tmp/bb1269-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1269-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1269-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1269-unsigned.apk /tmp/bb1269-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1269-signed.apk /tmp/bb1269-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1269-signed.apk
cp /tmp/bb1269-signed.apk "$OUT"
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
# v1268: 旧址 ~/workspace/flymebobo-next/build/
# caiyun-selfuse.patch 已在 v1267 推库时删掉——
# 改读模块树里同一份（同一把 Key、同格式）。
old = open(os.path.expanduser("~/workspace/flymebobo-modular/build/caiyun-selfuse.patch"), encoding="utf-8").read()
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
# 6b. Plaintext scan: the qweather key AND host must
# appear NOWHERE in the package (any entry, UTF-8 or
# UTF-16LE forms). The seeds are decoded from the
# build copy in this step only (same XOR 0xA5+i*7 as
# the caiyun seed) and are never echoed.
python3 - "$OUT" <<'QSCAN_EOF'
import re, sys, zipfile
src = open("/tmp/bb1269-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
def decode(name):
    m = re.search(name + r"\s*=\s*\{([^}]+)\}", src)
    assert m, "seed not found in build copy: " + name
    bs = [int(x) for x in m.group(1).replace("\n", " ").split(",") if x.strip()]
    return "".join(chr((b & 0xFF) ^ ((0xA5 + i * 7) & 0xFF)) for i, b in enumerate(bs))
key = decode("QWEATHER_KEY_SEED")
host = decode("QWEATHER_HOST_SEED")
assert len(key) == 32 and len(host) > 0, "decoded qweather seed shape unexpected"
needles = [key.encode("utf-8"), key.encode("utf-16-le"),
           host.encode("utf-8"), host.encode("utf-16-le")]
hits = 0
z = zipfile.ZipFile(sys.argv[1])
for name in z.namelist():
    data = z.read(name)
    for n in needles:
        if n in data:
            hits += 1
print("QWEATHER PLAINTEXT SCAN: entries=%d hits=%d" % (len(z.namelist()), hits))
assert hits == 0, "qweather key/host plaintext found in package"
QSCAN_EOF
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
          "\u539f\u901a\u77e5\u97f3\u6548\u6d4b\u8bd5",
          # v1260: 触发检测组名 + 两个测试开关名（测试版
          # 才有，正式版整组摘掉——release 味须不在）。
          "\u89e6\u53d1\u68c0\u6d4b\uff08\u6d4b\u8bd5\uff09",
          "\u89e3\u9664\u62e6\u622a\uff08\u6d4b\u8bd5\uff09",
          "\u5173\u95ed\u53bb\u91cd\uff08\u6d4b\u8bd5\uff09"]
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
# 8. v1257 dex string check: v1249 strings kept
# except the removed ones, new v1250 strings present,
# removed rows gone (same standalone-string needle
# as step 7). NOTE: 「教它记住」NOT in absent -- it
# still lives in XinyuEnhActivity (memory book's own
# teach dialog/page header, kept by task); only the
# SETTINGS row was removed, so its exact sub text
# (with ，立刻转正 suffix, unique to the old row)
# is the absent anchor. NOTE 2: the 12-18 digit
# regex is checked as its full literal source
# string; the 韵达 15-digit number itself is a
# runtime input, not a dex literal. NOTE 3: old
# key literals (voiceScopeSummary/Today/Morning,
# voiceTimed_download, morningAi) still occur in
# dex ONLY inside the one-time migration code
# (FeatureFlags.migrateVoiceSwitches1249 and
# migrateVoiceSwitches1254) -- they are NOT asserted
# either way here; the absent anchors are the old
# ROW titles / page registration.
# NOTE 3b (v1254): the 8 voiceCls_* + voiceScope-
# Nudge literals now live ONLY in migrateVoice-
# Switches1254 (same as 1249's NOTE 3) -- no other
# reader remains. New keys voiceXinyu / voiceSummary
# ARE asserted present below; old UI strings
# (「心语出声」「摘要出声」「播报主动提醒」…)
# are asserted absent below.
# NOTE 4: aiCls_scene/chat/... full literals are gone
# by design -- the dead FeatureFlags.aiCls_* fields
# (their only full-literal holders) were deleted, and
# the rows build the key as "aiCls_" + id. Only the
# "aiCls_" prefix remains as a literal; "aiCls_morning"
# is gone with the morning class (v1253, see absent);
# aiCls rows are pinned by the section header plus
# the OFF_LINES strings instead.
# NOTE 5 (v1250): 心语页摘要行已撤——旧 OFF_LINES
# 摘要句「关了走规则版摘要，照样转告」与旧页头
# 「管控小类 · 管上面九个怎么说话」须不在；旧类
# 名「摘要与打标」独立字面量须不在（它仍以子串
# 形式留在搜索路径改记规则与三条外观行旧路径里，
# 那些是更长的字面量，独立针不命中）。新锚点：
# 摘要页两行标题/副文案、打标页五行文案、管家新
# 类目「摘要」「打标」与新搜索路径。
python3 - "$OUT" <<'V1257_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
def needle(t):
    return bytes([len(t)]) + t.encode("utf-8") + b"\x00"
present = ["aiCls_",
           "\u5173\u4e86\u8d70\u56fa\u5b9a\u53e5\u300c\u6b22\u8fce\u56de\u5bb6\u300d",
           # v1254: 8 个 voiceCls_* + voiceScopeNudge
           # 已合进 voiceXinyu／voiceSummary（字面量
           # 只剩迁移代码，见 NOTE 3b，不再断言
           # present）；新键与新行文案断言在本段末
           # 的 v1254 新增块。
           "voiceScopeDownload",
           "voiceTimed_todo", "voiceTimed_charge",
           "voiceTimed_storage", "voiceTimed_screen",
           "voiceTimed_ticket",
           "aiHomeGreetPrompt", "aiTodoAiPrompt",
           "\u5230\u65f6\u63d0\u9192",
           "\u8bb0\u4f4f\u5bb6", "\u8bb0\u4f4f\u516c\u53f8",
           "\u5e38\u4e70", "\u5e38\u7528APP",
           "\u4ec5\u51fa\u73b0\u8fc7\u4e00\u6b21\u7684\u4eba",
           "\u5e38\u53bb\u7684\u5e97",
           "\u5230\u5bb6\u95ee\u5019 AI \u5f00\u5173\u5173\u7740\uff0c\u73b0\u7f16\u505c\u3001\u56fa\u5b9a\u53e5\u515c\u5e95",
           "(?<!\\d)(\\d{12,18})(?!\\d)",
           "\u6309\u6e20\u9053\u7b5b",
           "\u6309\u7528\u9014\u7b5b\uff08\u4e8c\u7ea7\uff09",
           "\u8bed\u97f3\u5c0f\u7c7b \u00b7 \u6bcf\u5c0f\u7c7b\u4e00\u4e2a AI \u5f00\u5173",
           # v1253-voice: 「语音小类 · 每小类一个出声
           # 开关」旧节题随出声区搬走，改断言不在
           # （见 absent）；AI 开关节题仍在。
           # v1254: 旧「播报主动提醒」行已合进心语发
           # 声（见 absent）；行标题断言不在（见
           # absent）。
           "\u5230\u5bb6\u95ee\u5019 \u00b7 \u7ba1\u7ebf\u603b\u5f00\u5173",
           "\u64ad\u62a5\u4e0b\u8f7d\u5b8c\u6210",
           # v1250 新增：摘要页两行 + 打标页五行 +
           # 管家新类目 + 新搜索路径
           "\u6536\u7eb3\u6458\u8981",
           "\u6458\u8981", "\u6253\u6807",
           "\u8bed\u4e49\u6253\u6807", "\u6253\u6807\u5feb\u901f\u6a21\u5f0f",
           "\u672c\u5730\u6253\u6807\u8bcd\u8868", "\u6807\u7b7e\u7c7b\u578b\u5f00\u5173",
           "\u6807\u7b7e\u957f\u4ec0\u4e48\u6837", "\u7ed9\u901a\u77e5\u8d34\u4ec0\u4e48\u6807\u7b7e",
           "\u603b\u95f8\uff1a\u5173\u4e86\u6839\u672c\u4e0d\u53d1\u6458\u8981\u8bf7\u6c42\uff0c\u9762\u677f\u4e5f\u4e0d\u51fa\u6458\u8981",
           "AI \u5199\u4e00\u53e5\u8bdd\u603b\u7ed3\uff1b\u5173\u4e86\u7167\u53d1\u8bf7\u6c42\u3001\u8d70\u89c4\u5219\u7248\u6458\u8981",
           # v1254: 旧摘要行副文案「把通知转告给你听
           # · 出声开关」随改名撤掉（见 absent）；新
           # 行副文案断言在本段末的 v1254 新增块。
           "\u6536\u7eb3\u6458\u8981 \u00b7 AI \u5199\u8fd8\u662f\u89c4\u5219\u7248",
           "Ai \u203a AI \u7ba1\u5bb6 \u203a \u6458\u8981 \u203a AI \u6458\u8981",
           # v1251 新增：地址行直接登记 + 总开关搬家 +
           # 跟随场景模式改名 + 摘要测试行在摘要页
           "\u6b63\u5728\u8bb0\u4f4f",
           "\uff1a\u8fd8\u6ca1\u5b9a\uff0c\u70b9\u8bb0\u4f4f",
           " \u00b7 \u73af\u5883\u6307\u7eb9\uff1a\u57fa\u7ad9 ",
           " \u00b7 \u767b\u8bb0\u4e8e ",
           "\u573a\u666f\u4e2d\u5fc3\u8bed\u4e0d\u95ea",
           "\u7ba1\u5bb6 \u203a AI \u603b\u5f00\u5173",
           "\u7ba1\u5bb6 \u203a \u6458\u8981 \u203a \u6c14\u6ce1\u663e\u793a",
           "\u6458\u8981\u64ad\u62a5\u6d4b\u8bd5",
           "Ai \u203a AI \u7ba1\u5bb6 \u203a \u6253\u6807 \u203a \u8bed\u4e49\u6253\u6807",
           "\u6536\u7eb3\u6458\u8981 AI \u5f00\u5173",
           # v1252 新增：念什么组标题 + 场景行新副文案
           # + 场景/AI 形象新搜索路径 + 总览搜索常用
           # + 音色新路径（「验证码」行标题仍在，故
           # 只断言新组标题「验证码」在，不另断言
           # 旧卡标题不在）
           "\u91cd\u8981\u5ea6\u5206\u7ea7",
           "\u9a8c\u8bc1\u7801",
           "\u8fdb\u573a\u666f\u540e\u5fc3\u8bed\u836f\u4e38\u4e0d\u95ea\uff0c\u5f00\u7740\u66f4\u5b89\u9759",
           "\u901a\u77e5 \u203a \u573a\u666f\u4e0e\u514d\u6253\u6270",
           "\u7ba1\u5bb6 \u203a AI \u5f62\u8c61",
           "\u7ba1\u5bb6 \u203a AI \u5f62\u8c61 \u203a \u5979\u5bf9\u4f60\u7684\u79f0\u547c",
           "AI \u5f62\u8c61",
           "\u5e38\u7528 \u00b7 \u4e0d\u7528\u8f93\u5b57\u5c31\u80fd\u70b9",
           "\u58f0\u97f3 \u203a \u97f3\u8272\u4e0e\u8bed\u901f \u203a \u97f3\u8272",
           "\u5230\u5bb6\u95ee\u5019",
           "\u76ae\u80a4",
           # v1253 新增：恶劣天气小类留着、digest
           # 文案改天气提醒、六类页改名提醒与回顾、
           # 提醒卡副文案
           "\u6076\u52a3\u5929\u6c14",
           # v1262: 「昨日回顾已取消，只留天气提醒」
           # 已随 digest 恢复撤掉，不再是 present。
           "\u63d0\u9192\u4e0e\u56de\u987e",
           "\u6628\u65e5\u56de\u987e\u3001\u6d88\u606f\u63d0\u9192\u90fd\u5728\u8fd9\u4e00\u5f20\u5361\u91cc",
           # v1253-voice 新增：出声开关搬回声音 › 念
           # 什么（两卡标题/新搜索路径/新版说明行）
           # ——v1254：旧卡标题与旧搜索路径随合并撤
           # 掉（见 absent），新标题/新路径断言在
           # 本段末的 v1254 新增块。
           # v1254 新增：发声开关合并（新键、新卡、
           # 新搜索路径、合并后脚注全文）＋10 条新
           # 功能提示词（10 个简报键、6 条整串默认
           # 词——其余 4 条超 128 字，单字节针够不
           # 着，改用简报键＋提示词页标题锚定；迁
           # 移标志句、新功能区组题、取数口标签、
           # 去重账本键）
           "voiceXinyu", "voiceSummary",
           "voiceSwitchMigrated1254",
           "\u5fc3\u8bed\u53d1\u58f0",
           "\u6458\u8981\u53d1\u58f0",
           "\u573a\u666f\u5fc3\u8bed\u3001\u4eca\u65e5\u95f2\u8bdd\u3001\u5230\u5bb6\u95ee\u5019\u3001\u5de1\u68c0\u3001\u4e0b\u73ed\u3001\u6076\u52a3\u5929\u6c14\u3001\u5f85\u529e AI \u751f\u6210\u6863\u4e0e 10 \u6761\u65b0\u529f\u80fd\uff0c\u51fa\u58f0\u90fd\u8d70\u8fd9\u4e00\u4e2a\u5f00\u5173\uff0c\u5173\u4e86\u53ea\u62e6\u51fa\u58f0\u3001\u4e0d\u62e6\u751f\u6210\u3002",
           "\u6536\u7eb3\u6458\u8981\u3001\u9501\u5c4f\u6458\u8981\u3001\u5feb\u901f\u6458\u8981\uff0c\u51fa\u58f0\u90fd\u8d70\u8fd9\u4e00\u4e2a\u5f00\u5173\uff0c\u5173\u4e86\u53ea\u62e6\u51fa\u58f0\u3002",
           "\u666e\u901a\u901a\u77e5\u5ff5\u591a\u7ec6\uff1a\u53ea\u62a5\u6765\u6e90\u3001\u53ea\u5ff5\u6807\u9898\uff0c\u6216\u8fde\u5185\u5bb9\u4e00\u8d77\u5ff5\u3002",
           # v1256 新增：新搜索条目「普通通知」关键词串
           "\u666e\u901a\u901a\u77e5 \u64ad\u62a5 \u5ff5\u591a\u7ec6 \u53ea\u62a5\u6765\u6e90 \u5e94\u7528\u540d \u6807\u9898 \u5185\u5bb9",
           "\u58f0\u97f3 \u203a \u5ff5\u4ec0\u4e48 \u203a \u5fc3\u8bed",
           "\u58f0\u97f3 \u203a \u5ff5\u4ec0\u4e48 \u203a \u6458\u8981",
           "\u573a\u666f\u6a21\u5f0f\u3001\u514d\u6253\u6270\u3001\u5b89\u9759\u65f6\u6bb5\u7167\u65e7\u62e6\u65f6\u673a\uff1b\u4ec5\u8033\u673a\u64ad\u62a5\u548c\u300c\u6211\u4e0d\u8981\u793e\u6b7b\u300d\u7684\u51fa\u53e3\u4e5f\u4e0d\u53d8\uff1bAI \u5f00\u5173\u5173\u4e86\u8d70\u54ea\u6761\u8def\uff0c\u89c1\u7ba1\u5bb6 \u203a \u5fc3\u8bed\u5404\u5c0f\u7c7b\u7684\u526f\u6587\u6848\uff1b\u8bed\u97f3\u64ad\u62a5\u603b\u5f00\u5173\u5173\u7740\u65f6\u8fd9\u91cc\u5168\u505c",
           "aiListenPrompt", "aiRestockPrompt",
           "aiGoWorkPrompt", "aiMedsPrompt",
           "aiWeekendPrompt", "aiPaydayPrompt",
           "aiShopArrivePrompt", "aiSitLongPrompt",
           "aiShopVisitPrompt", "aiRelayPrompt",
           "\u573a\u666f\u7b80\u62a5\u00b7\u5e38\u542c\u63a8\u8350\uff1a\u4ed6\u73b0\u5728\u7a7a\u95f2\uff0c\u7d20\u6750\u91cc\u6709\u4ed6\u6700\u8fd1\u5e38\u542c\u7684\u6b4c\u3001\u64ad\u5ba2\u6216\u9891\u9053\u2014\u2014\u6311\u4e00\u9996\u6700\u8fd1\u5e38\u542c\u7684\u968f\u53e3\u63a8\u8350\uff0c\u95ee\u4ed6\u8981\u4e0d\u8981\u518d\u542c\u4e00\u904d\uff0c\u50cf\u670b\u53cb\u5b89\u5229\uff0c\u522b\u50cf\u6b4c\u5355\u63a8\u9001\u3002\u8bb0\u5fc6\u53d6\u7528\u53e3\u5f84\uff08\u53ea\u8ba4\u5df2\u8f6c\u6b63\u6761\u76ee\uff09\uff1a\u53ea\u8bfb\u4e60\u60ef\u00b7\u5e38\u542c\uff1b\u652f\u51fa/\u6536\u5165\u3001\u5f85\u529e\u3001\u6309\u4eba\u3001\u4f4d\u7f6e\u3001\u65e5\u5e38\u5176\u4f59\u6863\u4e00\u5f8b\u4e0d\u8bfb\u3002",
           "\u573a\u666f\u7b80\u62a5\u00b7\u5403\u836f\u559d\u6c34\uff1a\u5230\u4e86\u5065\u5eb7\u6863\u91cc\u8bb0\u7684\u65f6\u95f4\u70b9\uff0c\u7d20\u6750\u91cc\u6709\u8be5\u5403\u4ec0\u4e48\u836f\u3001\u51e0\u70b9\u559d\u6c34\u2014\u2014\u8f7b\u58f0\u63d0\u9192\u4e00\u53e5\uff0c\u50cf\u5bb6\u4eba\u53ee\u5631\uff0c\u522b\u50cf\u95f9\u949f\u62a5\u65f6\uff1b\u53ea\u8bf4\u7d20\u6750\u91cc\u5199\u660e\u7684\u836f\u548c\u65f6\u95f4\uff0c\u6ca1\u5199\u7684\u4e0d\u8bb8\u7f16\u3002\u8bb0\u5fc6\u53d6\u7528\u53e3\u5f84\uff08\u53ea\u8ba4\u5df2\u8f6c\u6b63\u6761\u76ee\uff09\uff1a\u53ea\u8bfb\u65e5\u5e38\u00b7\u5065\u5eb7\uff1b\u652f\u51fa/\u6536\u5165\u3001\u6309\u4eba\u3001\u4f4d\u7f6e\u3001\u4e60\u60ef\u3001\u5f85\u529e\u4e00\u5f8b\u4e0d\u8bfb\u3002",
           "\u573a\u666f\u7b80\u62a5\u00b7\u53d1\u85aa\u65e5\uff1a\u4eca\u5929\u662f\u53d1\u85aa\u65e5\uff0c\u7d20\u6750\u91cc\u53ea\u6709\u53d1\u85aa\u65e5\u671f\u2014\u2014\u53ea\u8bf4\u4e00\u58f0\u53d1\u85aa\u4e86\uff0c\u5177\u4f53\u6570\u4e00\u4e2a\u5b57\u4e0d\u8bb8\u63d0\u3002\u8bb0\u5fc6\u53d6\u7528\u53e3\u5f84\uff08\u53ea\u8ba4\u5df2\u8f6c\u6b63\u6761\u76ee\uff09\uff1a\u53ea\u8bfb\u6536\u5165\u00b7\u6e20\u9053\uff08\u53ea\u8bfb\u54ea\u5929\u53d1\u85aa\uff0c\u4e0d\u8bfb\u91d1\u989d\uff09\uff1b\u652f\u51fa\u3001\u6309\u4eba\u3001\u4f4d\u7f6e\u3001\u4e60\u60ef\u3001\u5f85\u529e\u4e00\u5f8b\u4e0d\u8bfb\uff1b\u91d1\u989d\u4e00\u5f8b\u4e0d\u8fdb\u8bed\u97f3\u3002",
           "\u573a\u666f\u7b80\u62a5\u00b7\u5546\u5bb6\u5230\u8fbe\uff1a\u4ed6\u521a\u5230\u67d0\u5bb6\u5e97\u9644\u8fd1\uff0c\u7d20\u6750\u91cc\u6709\u4e0a\u6b21\u8ddf\u8fd9\u4e2a\u5546\u5bb6\u7ea6\u8fc7\u7684\u4e8b\u2014\u2014\u8f6c\u544a\u90a3\u4ef6\u4e8b\uff0c\u522b\u5bd2\u6684\u3001\u522b\u63a8\u9500\u3002\u8bb0\u5fc6\u53d6\u7528\u53e3\u5f84\uff08\u53ea\u8ba4\u5df2\u8f6c\u6b63\u6761\u76ee\uff09\uff1a\u53ea\u8bfb\u6309\u4eba\u00b7\u5546\u5bb6\u670d\u52a1\u3001\u4f4d\u7f6e\u00b7\u5e38\u53bb\u7684\u5730\u65b9\uff1b\u652f\u51fa\u91d1\u989d\u3001\u6536\u5165\u3001\u65e5\u5e38\u3001\u4e60\u60ef\u3001\u5f85\u529e\u4e00\u5f8b\u4e0d\u8bfb\uff1b\u4f4d\u7f6e\u53ea\u8bfb\u5730\u540d\u3001\u4e0d\u8bfb\u5750\u6807\u3002",
           "\u573a\u666f\u7b80\u62a5\u00b7\u4e45\u5750\uff1a\u4ed6\u8fde\u7eed\u5750\u4e86 60 \u5206\u949f\u4e86\uff0c\u7d20\u6750\u91cc\u6709\u4ed6\u5e38\u73a9\u7684\u4e1c\u897f\u2014\u2014\u63d0\u9192\u4ed6\u8d77\u6765\u52a8\u52a8\uff0c\u53ef\u4ee5\u987a\u5e26\u4e00\u53e5\u8d77\u6765\u4e4b\u540e\u73a9\u4ec0\u4e48\uff0c\u522b\u50cf\u6253\u5361\u63d0\u9192\u3001\u522b\u50ac\u4ed6\u8fd0\u52a8\u3002\u8bb0\u5fc6\u53d6\u7528\u53e3\u5f84\uff08\u53ea\u8ba4\u5df2\u8f6c\u6b63\u6761\u76ee\uff09\uff1a\u53ea\u8bfb\u65e5\u5e38\u00b7\u4f5c\u606f\u3001\u4e60\u60ef\u00b7\u5e38\u73a9\uff1b\u652f\u51fa/\u6536\u5165\u3001\u6309\u4eba\u3001\u4f4d\u7f6e\u3001\u5f85\u529e\u4e00\u5f8b\u4e0d\u8bfb\u3002",
           "\u573a\u666f\u7b80\u62a5\u00b7\u63d0\u9192\u522b\u4eba\u590d\u8ff0\uff1a\u7d20\u6750\u91cc\u6709\u4e00\u4ef6\u8981\u8f6c\u544a\u7ed9\u67d0\u4e2a\u4eba\u7684\u4e8b\u2014\u2014\u63d0\u9192\u4ed6\u628a\u8fd9\u4ef6\u4e8b\u8ddf\u90a3\u4e2a\u4eba\u8bf4\u4e00\u58f0\uff0c\u81ea\u7136\u8bf4\u6e05\u8f6c\u544a\u7ed9\u8c01\u3001\u8bf4\u4ec0\u4e48\u4e8b\uff0c\u522b\u50ac\u3001\u522b\u7f16\u5bf9\u65b9\u7684\u53cd\u5e94\u3002\u8bb0\u5fc6\u53d6\u7528\u53e3\u5f84\uff08\u53ea\u8ba4\u5df2\u8f6c\u6b63\u6761\u76ee\uff09\uff1a\u53ea\u8bfb\u6309\u4eba\u6863\u3001\u5f85\u529e\u00b7\u63d0\u9192\uff1b\u652f\u51fa/\u6536\u5165\u3001\u4f4d\u7f6e\u3001\u4e60\u60ef\u3001\u65e5\u5e38\u5176\u4f59\u6863\u4e00\u5f8b\u4e0d\u8bfb\u3002",
           "\u65b0\u529f\u80fd\u5341\u6761\u573a\u666f",
           "\u8981\u8f6c\u544a\u7ed9\u67d0\u4eba",
           "\u5e38\u4e70\u8bb0\u8d2d\u4e70\u5468\u671f",
           "\u5fc3\u8bed\u7b80\u62a5 \u00b7 \u5e38\u542c\u63a8\u8350",
           "\u5fc3\u8bed\u7b80\u62a5 \u00b7 \u8865\u8d27\u63d0\u9192",
           "\u5fc3\u8bed\u7b80\u62a5 \u00b7 \u51fa\u95e8\u524d\u901a\u52e4\u63d0\u9192",
           "\u5fc3\u8bed\u7b80\u62a5 \u00b7 \u5403\u836f\u559d\u6c34\u63d0\u9192",
           "\u5fc3\u8bed\u7b80\u62a5 \u00b7 \u5468\u672b\u4f11\u95f2\u63a8\u8350",
           "\u5fc3\u8bed\u7b80\u62a5 \u00b7 \u53d1\u85aa\u65e5\u63d0\u9192",
           "\u5fc3\u8bed\u7b80\u62a5 \u00b7 \u5546\u5bb6\u5230\u8fbe\u8f6c\u544a",
           "\u5fc3\u8bed\u7b80\u62a5 \u00b7 \u4e45\u5750\u63d0\u9192",
           "\u5fc3\u8bed\u7b80\u62a5 \u00b7 \u5e38\u53bb\u7684\u5e97\u5230\u5e97\u63d0\u9192",
           "\u5fc3\u8bed\u7b80\u62a5 \u00b7 \u63d0\u9192\u522b\u4eba\u590d\u8ff0",
           "\u5e38\u542c\u63a8\u8350",
           "\u63d0\u9192\u522b\u4eba\u590d\u8ff0",
           "\u8bb0\u4f4f\u7684\u5f85\u529e",
           "\u8bb0\u4f4f\u7684\u652f\u51fa",
           "\u8bb0\u4f4f\u7684\u6536\u5165",
           "sceneFiredAt_", "sceneFiredDay_",
           # v1257 新增：充电组副文案＋提示行、票务两开关＋倒数播报行、
           # 三键、倒数广播 action、首页回顾卡、信息核对新搜索路径
           "\u5f52\u5fc3\u8bed\u7ba1\u3001\u6ca1\u6709\u5355\u72ec\u5f00\u5173\uff1a\u5fc3\u8bed\u603b\u5f00\u5173\u5f00\u7740\u5c31\u63d0\u9192\u3002\u4f4e\u7535\u91cf\u63d0\u9192\u5145\u7535\uff0c\u5145\u5230\u8bbe\u5b9a\u503c\u63d0\u9192\u62d4\u6389\uff1b\u514d\u6253\u6270\u3001\u5b89\u9759\u65f6\u6bb5\u3001\u6e38\u620f\u5f71\u89c6\u573a\u666f\u91cc\u5148\u618b\u7740\u3002",
           "\u5fc3\u8bed\u603b\u5f00\u5173\u5173\u7740\uff1a\u5145\u7535\u63d0\u9192\u4e5f\u505c\u3002\u573a\u666f\u5fc3\u8bed\u5173\u4e0d\u5173\uff0c\u4e0d\u5f71\u54cd\u5b83\u3002",
           "\u7968\u52a1\u7cbe\u786e\u95f9\u949f",
           "\u5f00\u7740\u624d\u6392\u95f9\u949f\uff0c\u5230\u70b9\u53d1\u63d0\u9192\u901a\u77e5\uff1b\u5173\u7740\u4e0d\u6392\u95f9\u949f\u3001\u4e0d\u53d1\u901a\u77e5\uff0c\u5173\u6389\u5373\u64a4\u5df2\u6392\u7684\u95f9\u949f",
           "\u7968\u52a1\u5012\u6570\u63d0\u9192",
           "\u5f00\u7740\u6bcf 15 \u5206\u949f\u5012\u6570\u4e00\u6b21\uff1b\u5173\u7740\u4e0d\u5012\u6570\uff0c\u5230\u70b9\u53ea\u53d1\u4e00\u6761\u901a\u77e5",
           "\u7968\u52a1\u5012\u6570\u64ad\u62a5",
           "\u6bcf 15 \u5206\u949f\u5ff5\u4e00\u6b21\u8fd8\u6709\u591a\u4e45\u53d1\u8f66\uff1b\u5173\u4e86\u53ea\u5f39\u901a\u77e5\u4e0d\u5ff5",
           "\u7ba1\u51fa\u884c\u573a\u666f\u5f00\u53e3\u90a3\u53e5\uff1b\u5012\u6570\u64ad\u62a5\u53e6\u6709\u5f00\u5173",
           "infoRemindExact",
           "infoRemindCountdown",
           "voiceTicketCountdown",
           "com.chenan.flymebobo.TICKET_COUNTDOWN",
           "\u8fd8\u6709",
           "\u53ea\u5728\u9996\u9875\u770b\uff0c\u4e0d\u4e0a\u9762\u677f",
           "\u6682\u65e0\u6628\u65e5\u56de\u987e",
           # v1262: 「昨日回顾生成目前是停的……」旧
           # 备注已换成「每天 07:30 由维护线生成……」。
           "\u6682\u65e0\u6bcf\u5468\u56de\u987e\uff08\u6bcf\u5468\u4e00\u751f\u6210\uff09",
           "aiDigestPrompt",
           "aiWeeklyPrompt",
           "\u901a\u77e5 \u203a \u4fe1\u606f\u6838\u5bf9"]
absent = ["\u8c01\u662f\u8c01 / \u4e00\u4ef6\u4e8b / \u4e00\u4e2a\u4e60\u60ef\uff0c\u7acb\u523b\u8f6c\u6b63",
          "\u65e9\u62a5\u7528 AI \u5199",
          "\u64ad\u62a5 AI \u6458\u8981",
          "\u64ad\u62a5\u4eca\u65e5\u5fc3\u8bed",
          "\u64ad\u62a5\u65e9\u62a5",
          "\u5fc3\u8bed\u64ad\u62a5",
          "\u4e0b\u8f7d\u5b8c\u6210\u5e27\u5ff5\u4e00\u53e5\uff0c\u8fdb\u5ea6\u5e27\u4e0d\u5ff5",
          # v1250 新增：心语页摘要行相关须不在
          "\u5173\u4e86\u8d70\u89c4\u5219\u7248\u6458\u8981\uff0c\u7167\u6837\u8f6c\u544a",
          "\u7ba1\u63a7\u5c0f\u7c7b \u00b7 \u7ba1\u4e0a\u9762\u4e5d\u4e2a\u600e\u4e48\u8bf4\u8bdd",
          "\u6458\u8981\u4e0e\u6253\u6807",
          # v1251 新增：心语/摘要页首总开关行、跟随场
          # 景模式旧名、摘要素材卡、aiGenOn 死代码、
          # 死反馈字段须不在（独立针；注释不进 dex）
          "AI \u7ba1\u5bb6\u603b\u5f00\u5173",
          "\u8ddf\u968f\u573a\u666f\u6a21\u5f0f",
          "\u6700\u8fd1\u4e00\u6761\u6458\u8981 \u00b7 \u7528\u4e86\u4ec0\u4e48\u7d20\u6750",
          "aiGenOn",
          "homeHint1221",
          "settingHome1221",
          # v1252 新增：心语页撤掉的管控小类节题 +
          # 人设/语气两行 + 场景行旧副文案 + 念什么
          # 旧组标题 + 场景/AI 形象/场景模式旧搜索
          # 路径（独立针；注释不进 dex。NOTE: 旧卡
          # 标题「验证码播报」不在此列——行标题
          # 「验证码播报」仍在，独立针会命中它）
          "\u7ba1\u63a7\u5c0f\u7c7b \u00b7 \u7ba1\u4e0a\u9762\u516b\u4e2a\u600e\u4e48\u8bf4\u8bdd",
          "\u4eba\u8bbe",
          "\u8bed\u6c14",
          "\u77e5\u5fc3\u90bb\u5bb6\u5927\u59d0\u59d0\uff0c\u4e0d\u53d8",
          "\u6309\u6309\u4eba\u6863\u8d70\uff1a\u5bb6\u4eba\u4eb2\u6635\u3001\u670b\u53cb\u968f\u610f\u3001\u5546\u5bb6\u670d\u52a1\u6b63\u5f0f",
          "\u573a\u666f\u4e2d\u5fc3\u8bed\u4e0d\u95ea\uff0c\u5f00\u7740\u66f4\u5b89\u9759",
          "\u901a\u77e5\u64ad\u62a5",
          "Ai \u203a AI \u7ba1\u5bb6 \u203a \u5fc3\u8bed \u203a \u573a\u666f\u4e2d\u5fc3\u8bed\u4e0d\u95ea",
          "Ai \u203a AI \u5f62\u8c61",
          "Ai \u203a AI \u5f62\u8c61 \u203a \u5979\u5bf9\u4f60\u7684\u79f0\u547c",
          "Ai \u203a AI \u5f62\u8c61 \u203a \u97f3\u8272",
          "Ai \u203a AI \u5f62\u8c61 \u203a \u8bed\u901f",
          "Ai \u203a AI \u5f62\u8c61 \u203a \u97f3\u8c03",
          "\u9759\u9ed8\u89c4\u5219 \u203a \u573a\u666f\u6a21\u5f0f",
          # v1253 新增：早报 AI/出声开关键、早报提示
          # 词键、早报行/测试行标题、早报 OFF 文案、
          # 早报现生成兜底句、早报播报文账。NOTE：
          # 「每日早报」不在此列——BubbleWindow 死
          # 代码早报卡渲染里仍有该字面量（未触发）。
          "aiCls_morning",
          "voiceCls_morning",
          "aiMorningPrompt",
          "\u65e9\u62a5\u64ad\u62a5\u6d4b\u8bd5",
          "\u65e9\u62a5\u65f6\u95f4\u4e0e\u57ce\u5e02",
          "\u5173\u4e86\u8d70\u89c4\u5219\u7248\u65e9\u62a5\uff0c\u7167\u5e38\u64ad\u62a5",
          "\u65e9\u62a5\u73b0\u751f\u6210\u51fa\u4e86\u70b9\u95ee\u9898",
          "morning_speak",
          # v1253-voice 新增：心语/摘要页旧出声节题
          # 与旧版说明行须不在（卡标题与行本身搬去
          # 声音 › 念什么，字面量随之走）。
          "\u8bed\u97f3\u5c0f\u7c7b \u00b7 \u6bcf\u5c0f\u7c7b\u4e00\u4e2a\u51fa\u58f0\u5f00\u5173",
          "\u6536\u7eb3\u6458\u8981 \u00b7 \u51fa\u58f0\u5f00\u5173",
          "AI \u5f00\u5173\u5173\u4e86\u8d70\u54ea\u6761\u8def\uff0c\u89c1\u672c\u9875\u5404\u5c0f\u7c7b\u7684\u526f\u6587\u6848\uff1b\u8bed\u97f3\u64ad\u62a5\u603b\u5f00\u5173\u5173\u7740\u65f6\u8fd9\u91cc\u5168\u505c",
          # v1254 新增：旧两卡标题／旧卡副文案／旧
          # 脚注标题与旧脚注正文独立串／旧行标题／
          # 旧行副文案／旧搜索标签与旧搜索路径须不
          # 在（独立针；注释不进 dex。旧键字面量
          # voiceCls_*／voiceScopeNudge 不在此列
          # ——只剩迁移代码，见 NOTE 3b）。
          "\u5fc3\u8bed\u51fa\u58f0",
          "\u6458\u8981\u51fa\u58f0",
          "\u6bcf\u5c0f\u7c7b\u4e00\u4e2a\u51fa\u58f0\u5f00\u5173 \u00b7 \u53ea\u7ba1\u51fa\u4e0d\u51fa\u58f0\uff0c\u4e0d\u7ba1\u751f\u4e0d\u751f\u6210\u3002",
          "\u6536\u7eb3\u6458\u8981\u5ff5\u4e0d\u5ff5\uff0c\u53ea\u62e6\u51fa\u58f0\u3002",
          "\u53ea\u7ba1\u51fa\u4e0d\u51fa\u58f0",
          "\u64ad\u62a5\u4e3b\u52a8\u63d0\u9192",
          "\u508d\u665a\u4e3b\u52a8\u63d0\u9192\u7684\u90a3\u4ef6\u4e8b\u5ff5\u4e00\u904d",
          "\u6536\u7eb3\u6458\u8981\u51fa\u58f0\u5f00\u5173",
          "\u58f0\u97f3 \u203a \u5ff5\u4ec0\u4e48 \u203a \u5fc3\u8bed\u51fa\u58f0",
          "\u58f0\u97f3 \u203a \u5ff5\u4ec0\u4e48 \u203a \u6458\u8981\u51fa\u58f0",
          "\u628a\u901a\u77e5\u8f6c\u544a\u7ed9\u4f60\u542c \u00b7 \u51fa\u58f0\u5f00\u5173",
          "\u6309\u5f53\u524d\u573a\u666f\u4e3b\u52a8\u5f00\u53e3 \u00b7 \u51fa\u58f0\u5f00\u5173",
          "AI \u5f00\u5173\u5173\u4e86\u8d70\u54ea\u6761\u8def\uff0c\u89c1\u7ba1\u5bb6 \u203a \u5fc3\u8bed\u5404\u5c0f\u7c7b\u7684\u526f\u6587\u6848\uff1b\u8bed\u97f3\u64ad\u62a5\u603b\u5f00\u5173\u5173\u7740\u65f6\u8fd9\u91cc\u5168\u505c"]
# NOTE 6 (v1255): v1254 的两卡副文案与两行副
# 文案已各合成一段放卡上（见 present 新锚点），
# 旧四句须不在；详细程度卡是新增副文案，无旧
# 句可禁。重要度分级卡与验证码卡一字不动，
# 其卡副文案／行副文案仍在 present（v1254 锚
# 点未动——本段只禁 v1254 的心语／摘要四句）。
# NOTE 7 (v1256): 「详细程度」组改名「普通通知」、
# 整页一张卡——旧组标题独立字面量须不在（源码
# 里只剩注释，注释不进 dex）；新搜索条目关键词
# 串须在（见 present 新增锚点）。v1255 的 NOTE 6
# 四句仍禁（见 absent +=）。
# NOTE 8 (v1257): 12 条并入场景心语——「按记忆长出来的新功能」组题与副文案、巡检/
# 下班两行副文案、10 条新功能行副文案、「 · 关了不生成、不念」后缀字面量、12 条
# aiCls_<id> 全字面量须不在（键只以 "aiCls_" + id 拼接，旧键留作迁移兼容、无人再读）；
# 旧票务行副文案与旧充电搜索路径须不在。新锚点：充电组副文案＋提示行、票务两开关＋
# 倒数播报行标题/副文案/三键、倒数广播 action、首页回顾卡副文案＋空态＋两条提示词键、
# 信息核对新搜索路径。
absent += ["\u5fc3\u8bed\u6240\u6709\u5c0f\u7c7b\u4e0e\u65b0\u529f\u80fd\u5171\u7528\u8fd9\u4e00\u4e2a\u51fa\u58f0\u5f00\u5173\uff0c\u5173\u4e86\u53ea\u62e6\u51fa\u58f0\u3001\u4e0d\u62e6\u751f\u6210\u3002", "\u6536\u7eb3\u3001\u9501\u5c4f\u3001\u5feb\u901f\u6458\u8981\u5171\u7528\u8fd9\u4e00\u4e2a\u51fa\u58f0\u5f00\u5173\uff0c\u5173\u4e86\u53ea\u62e6\u51fa\u58f0\u3002",
           "\u573a\u666f\u5fc3\u8bed\u3001\u4eca\u65e5\u95f2\u8bdd\u3001\u5230\u5bb6\u95ee\u5019\u3001\u5de1\u68c0\u3001\u4e0b\u73ed\u3001\u6076\u52a3\u5929\u6c14\u3001\u5f85\u529e AI \u751f\u6210\u6863\u4e0e 10 \u6761\u65b0\u529f\u80fd\uff0c\u51fa\u58f0\u90fd\u8d70\u8fd9\u91cc\u3002", "\u6536\u7eb3\u6458\u8981\u3001\u9501\u5c4f\u6458\u8981\u3001\u5feb\u901f\u6458\u8981\uff0c\u51fa\u58f0\u90fd\u8d70\u8fd9\u91cc\u3002",
           # v1256: 旧组标题独立串须不在
           "\u8be6\u7ec6\u7a0b\u5ea6",
           # v1257: 12 条并入场景心语——组题/副文案、巡检/下班两行副文案、
           # 10 条新功能行副文案、「 · 关了不生成、不念」后缀字面量、
           # aiCls_<id> 全字面量须不在
           "\u6309\u8bb0\u5fc6\u957f\u51fa\u6765\u7684\u65b0\u529f\u80fd \u00b7 \u6bcf\u6761\u4e00\u4e2a AI \u5f00\u5173",
           "\u8bb0\u5fc6\u672c\u91cc\u8bb0\u7684\u4e1c\u897f\uff0c\u80fd\u957f\u51fa\u4ec0\u4e48\u5c31\u957f\u4ec0\u4e48\u3002\u6bcf\u6761\u4e00\u4e2a AI \u5f00\u5173\uff0c\u5173\u4e86\u8fd9\u6761\u5c31\u4e0d\u751f\u6210\u3001\u4e0d\u5ff5\uff1b\u51fa\u58f0\u8d70\u58f0\u97f3 \u203a \u5ff5\u4ec0\u4e48\u7684\u300c\u5fc3\u8bed\u53d1\u58f0\u300d\u3002",
           "\u508d\u665a\u56de\u5bb6\u8def\u4e0a\u63d0\u4e00\u53e5",
           "\u4e0b\u73ed\u8bc4\u4f30\u6210\u7acb\u624d\u5f00\u53e3",
           "\u7a7a\u95f2\u65f6\u63a8\u4e00\u9996\u4f60\u5e38\u542c\u7684",
           "\u5e38\u4e70\u7684\u4e1c\u897f\u5feb\u7528\u5b8c\u4e86\u63d0\u524d\u8bf4",
           "\u5feb\u5230\u901a\u52e4\u70b9\u4e86\uff0c\u63d0\u9192\u4f60\u51fa\u95e8",
           "\u5230\u4e86\u65f6\u95f4\u63d0\u9192\u4f60\u5403\u836f\u3001\u559d\u6c34",
           "\u5468\u672b\u7a7a\u95f2\uff0c\u63a8\u4e2a\u4f60\u5e38\u53bb\u7684\u5730\u65b9",
           "\u53d1\u85aa\u4e86\u53ea\u8bf4\u4e00\u58f0\uff0c\u4e0d\u62a5\u6570",
           "\u5230\u4e86\u5e97\u9644\u8fd1\uff0c\u8f6c\u544a\u4e0a\u6b21\u8ddf\u5546\u5bb6\u7684\u4e8b",
           "\u5750\u4e45\u4e86\u63d0\u9192\u4f60\u8d77\u6765\u52a8\u52a8",
           "\u5230\u4e86\u5e38\u53bb\u7684\u5e97\uff0c\u63d0\u9192\u4f60\u4e0a\u6b21\u4e70\u8fc7\u4ec0\u4e48",
           "\u63d0\u9192\u4f60\u628a\u67d0\u4ef6\u4e8b\u590d\u8ff0\u7ed9\u90a3\u4e2a\u4eba",
           " \u00b7 \u5173\u4e86\u4e0d\u751f\u6210\u3001\u4e0d\u5ff5",
           "\u884c\u7a0b/\u53d1\u8f66\u524d\u63d0\u9192 \u00b7 \u95f9\u949f\u7ebf\u53ea\u53d1\u901a\u77e5\u4e0d\u76f4\u63a5\u64ad\u62a5",
           "Ai \u203a AI \u7ba1\u5bb6 \u203a \u5fc3\u8bed \u203a \u5f00\u53e3\u65f6\u673a \u203a \u5145\u7535\u63d0\u9192",
           "aiCls_listen",
           "aiCls_patrol",
           "aiCls_offwork"]
for t in present:
    assert needle(t) in dex, "v1257 dex must contain: " + t
    print("V1257 CHECK present=%s OK" % t)
for t in absent:
    assert needle(t) not in dex, "v1257 dex must NOT contain: " + t
    print("V1257 CHECK absent=%s OK" % t)
V1257_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1257 dex string check failed"; exit 1; }
# 9. v1258 dex string check（回归）: 新副文案与「查看词表」
# 入口文案须在（独立串针）；旧副文案后缀只以子串形式
# 活在长句里，独立串针够不着，用原始子串针查整段 dex；
# 目标 TagLexiconActivity 以类型描述符形式进 dex，同样
# 用子串针。NOTE: 「查看词表」也出现在 MainActivity 的
# 注释里，注释不进 dex，不影响本检查。
python3 - "$OUT" <<'V1258_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
def needle(s):
    return bytes([len(s)]) + s.encode("utf-8") + b"\x00"
present = ["\u67e5\u770b\u8bcd\u8868",
           "AI \u6253\u8fc7\u7684\u6807\u7b7e\u4f1a\u6c89\u6dc0\u5230\u8fd9\u91cc\uff0c\u51c6\u786e\u5ea6\u5230 95% \u624d\u5b8c\u5168\u4ea4\u672c\u5730"]
for s in present:
    assert needle(s) in dex, "v1258 dex must contain: " + s
    print("V1258 CHECK present=%s OK" % s)
assert b"TagLexiconActivity" in dex, "v1258 dex must contain TagLexiconActivity"
print("V1258 CHECK present=TagLexiconActivity OK")
assert "\u70b9\u8fdb\u770b\u8bcd\u8868".encode("utf-8") not in dex, "v1258 dex must NOT contain: \u70b9\u8fdb\u770b\u8bcd\u8868"
print("V1258 CHECK absent=\u70b9\u8fdb\u770b\u8bcd\u8868 OK")
V1258_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1258 dex string check failed"; exit 1; }
# 10. v1259 checks（回归）: 源码级（buildMaterial 体内）＋dex 级。
# NOTE: 「还没有心语记录」仍活在 buildFeedback() 的空态卡里，
# 所以源码检查只切 buildMaterial() 方法体，不做全文件 grep；
# dex 级也不断言它 absent。同样「今日心语」「用了什么素材」
# 仍在反馈页／historyCard 里，不在此断言。
python3 - <<'V1259SRC_EOF'
src = open("/tmp/bb1269-src/com/chenan/flymebobo/XinyuEnhActivity.java", encoding="utf-8").read()
start = src.index("private void buildMaterial() {")
end = src.index("\n    private ", start + 10)
body = src[start:end]
for bad in ["\u8fd8\u6ca1\u6709\u5fc3\u8bed\u8bb0\u5f55", "XinyuEnh.history(", "historyCard("]:
    assert bad not in body, "v1259 source: buildMaterial must not contain: " + bad
    print("V1259 SRC absent=%s OK" % bad)
assert 'header("\u7d20\u6750\u4e0e\u8054\u7f51", null)' in body, "v1259 source: buildMaterial header must be 素材与联网"
print("V1259 SRC present=header(素材与联网, null) OK")
# v1259 补定（wei 02:23「加上吧」）: buildFeedback() 两处
# historyCard(..., false) 改成 true，素材展开回到反馈页。
# NOTE: buildFeedback() 是本文件最后一个方法，体到文件
# 尾，不再切下一个 private（旧切法在当前文件上恒
# ValueError，v1259 交付时同款写法亦然——体到尾即
# 本意）。
fb = src[src.index("private void buildFeedback() {"):]
for good in ["historyCard(latest, true)", "historyCard(o, true)"]:
    assert fb.count(good) == 1, "v1259 source: buildFeedback must contain exactly once: " + good
    print("V1259 SRC present=%s OK" % good)
for bad in ["historyCard(latest, false)", "historyCard(o, false)"]:
    assert bad not in fb, "v1259 source: buildFeedback must not contain: " + bad
    print("V1259 SRC absent=%s OK" % bad)
V1259SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1259 source check failed"; exit 1; }
python3 - "$OUT" <<'V1259_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
def needle(s):
    return bytes([len(s)]) + s.encode("utf-8") + b"\x00"
present = ["\u7d20\u6750\u4e0e\u8054\u7f51",
           "\u8054\u7f51\u65b0\u9c9c\u4e8b",
           "\u9762\u677f\u95ee\u7b54\u5361",
           "\u8054\u7f51\u65b0\u9c9c\u4e8b\u5f00\u5173 / \u9762\u677f\u95ee\u7b54\u5361",
           # v1262: 素材与联网搜索关键词后追加「新闻类型」
           # （类型选择行可搜到），旧串不再是独立字面量。
           "\u5fc3\u8bed \u7d20\u6750 \u8054\u7f51 \u65b0\u9c9c\u4e8b \u9762\u677f\u95ee\u7b54\u5361 \u65b0\u95fb\u7c7b\u578b",
           "\u5b83\u5b66\u5230\u7684\u5206\u5bf8",
           "\u5df2\u9759\u9ed8\u7684\u9898\u6750",
           "\u8fd9\u6761\u5fc3\u8bed\u600e\u4e48\u6837\uff1f",
           "\u66f4\u65e9\u7684\u5fc3\u8bed",
           # v1259 补定：反馈页历史条目带「用了什么素材」展开
           "\u7528\u4e86\u4ec0\u4e48\u7d20\u6750"]
for s in present:
    assert needle(s) in dex, "v1259 dex must contain: " + s
    print("V1259 CHECK present=%s OK" % s)
absent = ["\u6bcf\u6761\u7d20\u6750\u5c55\u5f00 / \u5173\u7cfb\u7d20\u6750 / \u8054\u7f51\u65b0\u9c9c\u4e8b\u5f00\u5173",
          "\u5fc3\u8bed \u7d20\u6750 \u8054\u7f51 \u65b0\u9c9c\u4e8b \u5386\u53f2 \u7528\u4e86\u4ec0\u4e48",
          "\u5fc3\u8bed\u4e0b\u6b21\u5f00\u53e3\u540e\uff0c\u8fd9\u6761\u4f1a\u8bb0\u5728\u8fd9\u91cc\u2014\u2014\u7528\u4e86\u4ec0\u4e48\u7d20\u6750\uff0c\u5c55\u5f00\u5c31\u80fd\u67e5\u3002\u6ca1\u7528\u7684\u4e0d\u786c\u51d1\uff0c\u7f16\u4e0d\u51fa\u6765\u7684\u4e0d\u8bb8\u7f16\u3002"]
for s in absent:
    assert needle(s) not in dex, "v1259 dex must NOT contain: " + s
    print("V1259 CHECK absent=%s OK" % s)
V1259_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1259 dex string check failed"; exit 1; }
# 11. v1260 checks（回归）: 源码级（10 条触发调用＋学习取数口）
# ＋dex 级（触发检测组名/开关名/键名/账本键 present；
# 写死触发值 absent 的正向锚——学习来源函数名 present）。
# v1267: dex 断言按味区分——组名与两开关名只在自用味
# （守卫块里的行标题，发布味整组摘掉；§7 已有同口
# 径断言）；其余串在独立方法/字段常量里，两味都在。
# NOTE: 触发调用不断言字面量「listen」等（太短、到处都
# 有），改断言源码里每条的 evalNewTrigger＋sendScenePrep
# 两处调用点；dex 级断言组名/开关/键/账本等独立串针。
python3 - <<'V1260SRC_EOF'
src = open("/tmp/bb1269-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
for scene in ["listen", "restock", "gowork", "meds", "weekend",
              "payday", "shop-arrive", "sit-long", "shop-visit"]:
    a = 'evalNewTrigger(ctx, "%s",' % scene
    b = 'sendScenePrep(ctx, places, "%s",' % scene
    assert a in src, "v1260 source: missing eval call: " + a
    print("V1260 SRC present=%s OK" % a)
    assert b in src, "v1260 source: missing trigger call: " + b
    print("V1260 SRC present=%s OK" % b)
# relay 不进场景链（走 todoEval 拦截）：eval 与发送
# 分两行写，另断言。
assert 'evalNewTrigger(ctx, "relay",' in src, "v1260 source: missing relay eval call"
print("V1260 SRC present=relay-eval OK")
assert '"relay", r.material, r.matKind,' in src, "v1260 source: missing relay trigger call"
print("V1260 SRC present=relay-trigger OK")
# 学习取数口（时间点须从记忆本取数，不写死）：通勤中位
# 出门时刻、补货周期、发薪日、吃药时间点、店名坐标、
# 提醒别人待办、久坐静止计时。
for fn in ["learnedOutDepMin(places)",
           "parseCycleDays(", "parsePayday(",
           "parseTimePoints(", "shopPointFor(",
           "dueRelayTodo(", "sitLongTick(",
           "evalNewTriggerForTest(",
           "fireNewTriggerManual("]:
    assert fn in src, "v1260 source: missing learned-source: " + fn
    print("V1260 SRC present=%s OK" % fn)
# 场景链 10 条入口 + relay 走 todoEval（不在链里）。
for m in ["scGoWork(ctx, places)", "scMeds(ctx, places)",
          "scShopArrive(ctx, places)",
          "scShopVisit(ctx, places)",
          "scSitLong(ctx, places)",
          "scRestock(ctx, places)",
          "scPayday(ctx, places)",
          "scWeekend(ctx, places)",
          "scListen(ctx, places)"]:
    assert m in src, "v1260 source: missing chain entry: " + m
    print("V1260 SRC present=%s OK" % m)
assert 'MemorySub.T_REMIND.equals(' in src, "v1260 source: relay must route via todoEval T_REMIND"
print("V1260 SRC present=relay-todoEval OK")
# 10 条各有自己的题材（topicOf 新分支）。
xe = open("/tmp/bb1269-src/com/chenan/flymebobo/XinyuEnh.java", encoding="utf-8").read()
assert "XinyuCls.isNewFeature(kind)" in xe, "v1260 source: topicOf must map new features"
print("V1260 SRC present=topicOf-new-feature OK")
V1260SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1260 source check failed"; exit 1; }
python3 - "$OUT" "$FLAVOR" <<'V1260_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
flavor = sys.argv[2]
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
def needle(s):
    return bytes([len(s)]) + s.encode("utf-8") + b"\x00"
# v1267: 以下按味区分——组名与两个测试开关名只在
# 自用味（守卫块里的行标题，发布味整组摘掉）；
# 其余串在独立方法/字段常量里（eval 函数、字段
# 常量、未守卫的搜索注册），两味都在。
present = ["\u7acb\u5373\u68c0\u6d4b",
           "\u8fd8\u6ca1\u5b66\u5230",
           "\u5b66\u5230\u7684\u89e6\u53d1\u503c\uff1a",
           "\u4e0a\u6b21\u68c0\u6d4b\uff08",
           "\u5b89\u9759\u65f6\u6bb5\uff0c\u624b\u52a8\u6d4b\u8bd5\u4ecd\u64ad\u62a5",
           "flymebobo_diagtest",
           "diagBypassGates",
           "diagNoDedup",
           "sceneFiredKey_",
           "newShopPoints",
           "manualTest",
           "trigtest:",
           "\u6211\u7684 \u203a \u8bca\u65ad \u203a \u89e6\u53d1\u68c0\u6d4b\uff08\u6d4b\u8bd5\uff09",
           "\u89e6\u53d1\u68c0\u6d4b \u6d4b\u8bd5 \u89e6\u53d1 \u65b0\u529f\u80fd \u5fc3\u8bed \u7acb\u5373\u68c0\u6d4b"]
selfuse_only = ["\u89e6\u53d1\u68c0\u6d4b\uff08\u6d4b\u8bd5\uff09",
                "\u89e3\u9664\u62e6\u622a\uff08\u6d4b\u8bd5\uff09",
                "\u5173\u95ed\u53bb\u91cd\uff08\u6d4b\u8bd5\uff09"]
for s in present:
    assert needle(s) in dex, "v1260 dex must contain: " + s
    print("V1260 CHECK present=%s OK" % s)
if flavor == "selfuse":
    for s in selfuse_only:
        assert needle(s) in dex, "v1260 dex selfuse must contain: " + s
        print("V1260 CHECK present-selfuse=%s OK" % s)
else:
    for s in selfuse_only:
        assert needle(s) not in dex, "v1260 dex release must NOT contain: " + s
        print("V1260 CHECK absent-release=%s OK" % s)
V1260_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1260 dex string check failed"; exit 1; }
# 12. v1261 checks: 源码级（休息日表＋通勤读表＋步数取数口
# ＋回落分支）＋dex 级（休息日表入口/两张表读写/通勤读表
# 分支/步数取数口/久坐回落分支/测试开关组名与键名 present；
# v1260 内容不动）＋清单级（ACTIVITY_RECOGNITION 声明在
# 最终包里）。
# v1267: 组名只在自用味（同 §11 说明），其余两味都在。
python3 - <<'V1261SRC_EOF'
src = open("/tmp/bb1269-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
for frag in ["RestDayFile.isRestDay(ctx, today)",
             "RestDayFile.isWorkDay(ctx, today)",
             "今天按休息日表",
             "今天按调休工作日表",
             "sitLongStepState(ctx, places)",
             "requestStepSample(ctx, places)",
             "onStepSample(app,",
             "sitLongStepBaseTs",
             "TYPE_STEP_COUNTER",
             "ACTIVITY_RECOGNITION",
             "步数权限未授权",
             "无计步传感器"]:
    assert frag in src, "v1261 source: missing in MorningReceiver: " + frag
    print("V1261 SRC present=MorningReceiver:%s OK" % frag)
rdf = open("/tmp/bb1269-src/com/chenan/flymebobo/RestDayFile.java", encoding="utf-8").read()
for frag in ["flymebobo_restday",
             "public static TreeSet<String> restDays(",
             "public static TreeSet<String> workDays(",
             "public static void addRestDay(",
             "public static void addWorkDay(",
             "public static void removeRestDay(",
             "public static void removeWorkDay("]:
    assert frag in rdf, "v1261 source: missing in RestDayFile: " + frag
    print("V1261 SRC present=RestDayFile:%s OK" % frag)
xe = open("/tmp/bb1269-src/com/chenan/flymebobo/XinyuEnhActivity.java", encoding="utf-8").read()
for frag in ['"restday".equals(mode)',
             "buildRestDay()",
             "buildRestDayGroup(",
             "pickRestDay(",
             "DatePickerDialog"]:
    assert frag in xe, "v1261 source: missing in XinyuEnhActivity: " + frag
    print("V1261 SRC present=XinyuEnhActivity:%s OK" % frag)
ma = open("/tmp/bb1269-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
for frag in ['buildMemEntryRow("休息日",',
             '"restday",',
             'addSearch("休息日",',
             "ACTIVITY_RECOGNITION"]:
    assert frag in ma, "v1261 source: missing in MainActivity: " + frag
    print("V1261 SRC present=MainActivity:%s OK" % frag)
man = open("/tmp/bb1269-apktool/AndroidManifest.xml", encoding="utf-8").read()
assert "android.permission.ACTIVITY_RECOGNITION" in man, "v1261 source: manifest must declare ACTIVITY_RECOGNITION"
print("V1261 SRC present=manifest:ACTIVITY_RECOGNITION OK")
assert "android.hardware.sensor.stepcounter" in man, "v1261 source: manifest must declare stepcounter feature"
print("V1261 SRC present=manifest:stepcounter-feature OK")
V1261SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1261 source check failed"; exit 1; }
python3 - "$OUT" "$FLAVOR" <<'V1261_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
flavor = sys.argv[2]
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
def needle(s):
    return bytes([len(s)]) + s.encode("utf-8") + b"\x00"
present = ["\u4f11\u606f\u65e5",
           "\u8c03\u4f11\u5de5\u4f5c\u65e5",
           "\u8fd8\u6ca1\u6807\u4f11\u606f\u65e5",
           "flymebobo_restday",
           "\uff1b\u4eca\u5929\u6309\u4f11\u606f\u65e5\u8868\uff1a\u4e0d\u4e0a\u73ed",
           "\uff1b\u4eca\u5929\u6309\u8c03\u4f11\u5de5\u4f5c\u65e5\u8868\uff1a\u4e0a\u73ed",
           "\u6b65\u6570\uff1a60 \u5206\u949f\u5185\u65e0\u65b0\u589e\u6b65\u6570\u624d\u7b97",
           "\u4eae\u5c4f\u8ba1\u65f6\uff0c\u7184\u5c4f/\u8d70\u52a8\u4f1a\u91cd\u7f6e\uff08\u6b65\u6570\u6743\u9650\u672a\u6388\u6743\uff09",
           "\u4eae\u5c4f\u8ba1\u65f6\uff0c\u7184\u5c4f/\u8d70\u52a8\u4f1a\u91cd\u7f6e\uff08\u65e0\u8ba1\u6b65\u4f20\u611f\u5668\uff09",
           "diagBypassGates",
           "diagNoDedup",
           "Ai \u203a AI \u7ba1\u5bb6 \u203a \u5fc3\u8bed \u203a \u4f11\u606f\u65e5",
           "\u4f11\u606f\u65e5 \u8c03\u4f11 \u8282\u5047\u65e5 \u901a\u52e4 \u653e\u5047 \u4e0a\u73ed \u4e0d\u4e0a\u73ed"]
for s in present:
    assert needle(s) in dex, "v1261 dex must contain: " + s
    print("V1261 CHECK present=%s OK" % s)
# v1267: 组名只在自用味（同 v1260 说明）。
if flavor == "selfuse":
    assert needle("\u89e6\u53d1\u68c0\u6d4b\uff08\u6d4b\u8bd5\uff09") in dex, \
        "v1261 dex selfuse must contain: 触发检测（测试）"
    print("V1261 CHECK present-selfuse=触发检测（测试） OK")
else:
    assert needle("\u89e6\u53d1\u68c0\u6d4b\uff08\u6d4b\u8bd5\uff09") not in dex, \
        "v1261 dex release must NOT contain: 触发检测（测试）"
    print("V1261 CHECK absent-release=触发检测（测试） OK")
V1261_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1261 dex string check failed"; exit 1; }
# 12b. 清单级：最终包须声明 ACTIVITY_RECOGNITION
# （aapt2 dump badging 列 uses-permission）。
$BT/aapt2 dump badging "$OUT" | grep -q "uses-permission: name='android.permission.ACTIVITY_RECOGNITION'" \
  || { echo "ASSERT FAIL: v1261 manifest check failed (no ACTIVITY_RECOGNITION in badging)"; exit 1; }
echo "V1261 MANIFEST present=ACTIVITY_RECOGNITION OK"
# 13. v1262 checks: 源码级（digest 恢复＋维护闹钟＋
# 起床账本＋天气预报播报＋睡点行＋诊断天气行）＋
# dex 级 present/absent。硬约束（wei 04:15）：昨日
# 回顾/周回顾面板落卡与播报调用 absent——只写昨
# 日账与 weekly_speak.txt，唯一出口是 APP 内首页
# 周结卡。
# v1267: 组名只在自用味（同 §11 说明），其余两味都在。
python3 - <<'V1262SRC_EOF'
mr = open("/tmp/bb1269-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
ns = open("/tmp/bb1269-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
bw = open("/tmp/bb1269-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
xe = open("/tmp/bb1269-src/com/chenan/flymebobo/XposedEntry.java", encoding="utf-8").read()
ma = open("/tmp/bb1269-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
xa = open("/tmp/bb1269-src/com/chenan/flymebobo/XinyuEnhActivity.java", encoding="utf-8").read()
xenh = open("/tmp/bb1269-src/com/chenan/flymebobo/XinyuEnh.java", encoding="utf-8").read()
ap = open("/tmp/bb1269-src/com/chenan/flymebobo/AiPrompts.java", encoding="utf-8").read()
bf = open("/tmp/bb1269-src/com/chenan/flymebobo/BedtimeFile.java", encoding="utf-8").read()
# 13a. digest 恢复：维护闹钟＋digestFire 触发＋
# wantDigest 开关归属＋测试入口落账。
for frag in ["ACTION_DIGEST_TICK", "scheduleDigestTick",
             "scheduleWakeForecast", "wakeLedger",
             "effectiveBedtimeMin", "recordWakeFirst",
             "wantDigest", "digestTest"]:
    assert frag in mr, "v1262 source: missing in MorningReceiver: " + frag
    print("V1262 SRC present=MorningReceiver:%s OK" % frag)
assert "digestText" in ns and "KEY_DIGEST" in ns, \
    "v1262 source: NS must ask digest and pass digestText"
print("V1262 SRC present=NS:digest-ask+digestText OK")
assert "yesterday_speak.txt" in bw, \
    "v1262 source: BubbleWindow must write yesterday ledger"
print("V1262 SRC present=BubbleWindow:yesterday_speak.txt OK")
# 13b. 硬约束：onDigestReport 体内（到下一个私有
# 方法为止）不得调 VoiceAnnouncer.speak（不播回顾
# 内容）；digest 报告链不得落面板卡——onDigestReport
# 体内不得出现 addDigestCard/落卡调用。
import re
m = re.search(r"public void onDigestReport\(.*?\n    \}\n", bw, re.S)
assert m, "v1262 source: onDigestReport body not found"
body = m.group(0)
assert "VoiceAnnouncer.speak" not in body, \
    "v1262 source: onDigestReport must NOT speak review content"
print("V1262 SRC absent=onDigestReport:VoiceAnnouncer.speak OK")
assert "addDigestCard" not in body and "addWeeklyCard" not in body, \
    "v1262 source: onDigestReport must NOT drop panel cards"
print("V1262 SRC absent=onDigestReport:panel-card-drop OK")
assert "digestText" in xe and "digestFail" in xe, \
    "v1262 source: XposedEntry must pass digestText+digestFail"
print("V1262 SRC present=XposedEntry:digestText+digestFail OK")
# 13c. 睡点行＋自动学习＋天气预报 AI 推荐＋诊断天气行。
for frag in ["readDailyText1257", "aiWxAdvice",
             "bedtimeAutoLearn", "buildBedtimeRow1262",
             "buildWxTestRow1262", "sendWxForecastTest"]:
    assert frag in ma, "v1262 source: missing in MainActivity: " + frag
    print("V1262 SRC present=MainActivity:%s OK" % frag)
assert "报今天" in ma and "报明天" in ma, \
    "v1262 source: MainActivity must have 报今天/报明天 buttons"
print("V1262 SRC present=MainActivity:报今天/报明天 OK")
assert "新闻类型" in xa, \
    "v1262 source: XinyuEnhActivity must have news-type chips"
print("V1262 SRC present=XinyuEnhActivity:新闻类型 OK")
assert "webNewsTypes" in xenh, \
    "v1262 source: XinyuEnh must store webNewsTypes"
print("V1262 SRC present=XinyuEnh:webNewsTypes OK")
assert "KEY_WX_ADVICE" in ap, \
    "v1262 source: AiPrompts must have KEY_WX_ADVICE"
print("V1262 SRC present=AiPrompts:KEY_WX_ADVICE OK")
assert "flymebobo_bedtime" in bf, \
    "v1262 source: BedtimeFile must use flymebobo_bedtime"
print("V1262 SRC present=BedtimeFile:flymebobo_bedtime OK")
V1262SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1262 source check failed"; exit 1; }
python3 - "$OUT" "$FLAVOR" <<'V1262_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
flavor = sys.argv[2]
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
def needle(s):
    return bytes([len(s)]) + s.encode("utf-8") + b"\x00"
present = ["yesterday_speak.txt",
           "aiWxAdvicePrompt",
           "flymebobo_bedtime",
           "wakeLedger",
           "com.chenan.flymebobo.DIGEST_TICK",
           "com.chenan.flymebobo.WX_FORECAST_PREP",
           "com.chenan.flymebobo.WX_FORECAST_TICK",
           "\u62a5\u4eca\u5929",
           "\u62a5\u660e\u5929",
           "\u81ea\u52a8\u5b66\u4e60",
           "\u6628\u65e5\u56de\u987e\u5df2\u751f\u6210",
           "\u7761\u70b9",
           # v1260 内容不动：测试开关键名 present（字
           # 段常量，两味都在）；组名按味区分（见下）。
           "flymebobo_diagtest",
           "diagBypassGates",
           "diagNoDedup"]
absent = ["\u6628\u65e5\u56de\u987e\u5df2\u53d6\u6d88\uff0c\u53ea\u7559\u5929\u6c14\u63d0\u9192",
          "\u6628\u65e5\u56de\u987e\u751f\u6210\u76ee\u524d\u662f\u505c\u7684\uff0c\u63d0\u793a\u8bcd\u7559\u7740\uff0c\u7b49\u65b0\u7684\u89e6\u53d1\u70b9\u5b9a\u4e0b\u6765\u518d\u6062\u590d\u3002"]
for s in present:
    assert needle(s) in dex, "v1262 dex must contain: " + s
    print("V1262 CHECK present=%s OK" % s)
for s in absent:
    assert needle(s) not in dex, "v1262 dex must NOT contain: " + s
    print("V1262 CHECK absent=%s OK" % s)
# v1267: 组名只在自用味（同 v1260 说明）。
if flavor == "selfuse":
    assert needle("\u89e6\u53d1\u68c0\u6d4b\uff08\u6d4b\u8bd5\uff09") in dex, \
        "v1262 dex selfuse must contain: 触发检测（测试）"
    print("V1262 CHECK present-selfuse=触发检测（测试） OK")
else:
    assert needle("\u89e6\u53d1\u68c0\u6d4b\uff08\u6d4b\u8bd5\uff09") not in dex, \
        "v1262 dex release must NOT contain: 触发检测（测试）"
    print("V1262 CHECK absent-release=触发检测（测试） OK")
V1262_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1262 dex string check failed"; exit 1; }
# 14. v1263 checks: 源码级（安静开始/结束生效值＋
# inQuietHours 读生效起止＋开口时机行＋诊断行＋自
# 动学习副文案）＋dex 级 present/absent。硬约束：
# 诊断行与安静时段行副文案的旧写死串必须 absent。
python3 - <<'V1263SRC_EOF'
mr = open("/tmp/bb1269-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
xenh = open("/tmp/bb1269-src/com/chenan/flymebobo/XinyuEnh.java", encoding="utf-8").read()
xa = open("/tmp/bb1269-src/com/chenan/flymebobo/XinyuEnhActivity.java", encoding="utf-8").read()
ma = open("/tmp/bb1269-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
qf = open("/tmp/bb1269-src/com/chenan/flymebobo/QuietHoursFile.java", encoding="utf-8").read()
# 14a. 生效起止（手动优先、否则跟睡点/起床时间学
# 到的值、否则 23:00/07:00 暂设）。
for frag in ["effectiveQuietStartMin", "effectiveQuietEndMin",
             "quietStartSource", "quietEndSource",
             "learnedBedtimeFromLedger(places)",
             "learnedWakeMin(places)"]:
    assert frag in mr, "v1263 source: missing in MorningReceiver: " + frag
    print("V1263 SRC present=MorningReceiver:%s OK" % frag)
assert "flymebobo_quiet" in qf, \
    "v1263 source: QuietHoursFile must use flymebobo_quiet"
print("V1263 SRC present=QuietHoursFile:flymebobo_quiet OK")
for frag in ["TEMP_START_MIN", "TEMP_END_MIN",
             "manualStartMin", "manualEndMin"]:
    assert frag in qf, "v1263 source: missing in QuietHoursFile: " + frag
    print("V1263 SRC present=QuietHoursFile:%s OK" % frag)
# 14b. inQuietHours 读生效起止＋跨夜窗口＋起止相
# 等视作无安静时段（读数失败回落旧窗口仍在 catch
# 里，不查 absent）。
for frag in ["effectiveQuietStartMin",
             "effectiveQuietEndMin",
             "now >= start || now < end",
             "start == end"]:
    assert frag in xenh, "v1263 source: missing in XinyuEnh: " + frag
    print("V1263 SRC present=XinyuEnh:%s OK" % frag)
# 14c. 开口时机行＋诊断行＋自动学习副文案。
for frag in ["buildQuietStartRow1263", "buildQuietEndRow1263",
             "showQuietEdgePicker1263",
             "\u5b89\u9759\u5f00\u59cb",
             "\u5b89\u9759\u7ed3\u675f",
             "\u5df2\u66f4\u65b0\u4e3a\u5b66\u5230\u7684\u7761\u70b9",
             "\u5df2\u66f4\u65b0\u4e3a\u5b66\u5230\u7684\u8d77\u5e8a\u65f6\u95f4"]:
    assert frag in xa, "v1263 source: missing in XinyuEnhActivity: " + frag
    print("V1263 SRC present=XinyuEnhActivity:%s OK" % frag)
for bad in ["23:00 \u2013 07:00 \u4e0d\u4e3b\u52a8\u5f00\u53e3\uff0c\u65e9\u4e0a\u6c47\u603b",
            "\u6b63\u5904\u5728\u5b89\u9759\u65f6\u6bb5\uff0823:00\u201307:00\uff09"]:
    assert bad not in xa, "v1263 source: hardcoded quiet string must be gone: " + bad
    print("V1263 SRC absent=XinyuEnhActivity:%s OK" % bad)
assert "\u5b89\u9759\u65f6\u6bb5\u4e5f\u8ddf\u7740\u5b66\u5230\u7684\u7761\u70b9/\u8d77\u5e8a\u65f6\u95f4\u8d70" in ma, \
    "v1263 source: MainActivity auto-learn subtitle must mention quiet hours"
print("V1263 SRC present=MainActivity:auto-learn-quiet OK")
V1263SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1263 source check failed"; exit 1; }
python3 - "$OUT" <<'V1263_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
def needle(s):
    return bytes([len(s)]) + s.encode("utf-8") + b"\x00"
present = ["flymebobo_quiet",
           "\u5b89\u9759\u5f00\u59cb",
           "\u5b89\u9759\u7ed3\u675f",
           " \u00b7 \u5df2\u66f4\u65b0\u4e3a\u5b66\u5230\u7684\u7761\u70b9",
           " \u00b7 \u5df2\u66f4\u65b0\u4e3a\u5b66\u5230\u7684\u8d77\u5e8a\u65f6\u95f4",
           "\u5f00\u7740\u65f6\uff0c\u5b66\u5230\u7761\u70b9/\u8d77\u5e8a\u65f6\u95f4\u540e\u751f\u6548\u503c\u81ea\u52a8\u66f4\u65b0\u4e3a\u5b66\u5230\u7684\u503c\uff0c\u5b89\u9759\u65f6\u6bb5\u4e5f\u8ddf\u7740\u5b66\u5230\u7684\u7761\u70b9/\u8d77\u5e8a\u65f6\u95f4\u8d70\uff1b\u5173\u7740\u53ea\u7528\u624b\u52a8\u6682\u8bbe\u503c\uff08\u7761\u70b9 21:30\u3001\u8d77\u5e8a 07:30\u3001\u5b89\u9759 23:00\u201307:00\uff09\uff0c\u8d26\u672c\u8bb0\u5f55\u4e0d\u505c"]
absent = ["\u6b63\u5904\u5728\u5b89\u9759\u65f6\u6bb5\uff0823:00\u201307:00\uff09",
          "23:00 \u2013 07:00 \u4e0d\u4e3b\u52a8\u5f00\u53e3\uff0c\u65e9\u4e0a\u6c47\u603b"]
for s in present:
    assert needle(s) in dex, "v1263 dex must contain: " + s
    print("V1263 CHECK present=%s OK" % s)
for s in absent:
    assert needle(s) not in dex, "v1263 dex must NOT contain: " + s
    print("V1263 CHECK absent=%s OK" % s)
V1263_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1263 dex string check failed"; exit 1; }
# 15. v1264 checks: 源码级（普版行＋早上播报时
# 间手动值＋生效早上时间＋NS 跟 AI 开关＋自定义
# 源入口＋自定义链回归）＋dex 级 present。硬约
# 束：普版行副文案的版本/源/时间三段必须齐；自定
# 义链（v977）的取数口与占位符必须还在。
python3 - <<'V1264SRC_EOF'
ma = open("/tmp/bb1269-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
mr = open("/tmp/bb1269-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
ns = open("/tmp/bb1269-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
wmf = open("/tmp/bb1269-src/com/chenan/flymebobo/WxMorningFile.java", encoding="utf-8").read()
# 15a. 普版行（念什么页心语组）——建行＋两钮＋
# 发送路＋副文案＋源标签＋置灰＋选源＋早上时间。
for frag in ["buildWxLocalRow1264", "wxLocalBtn1264",
             "sendWxLocalForecast1264",
             "EXTRA_WX_FOLLOW_ADVICE", "EXTRA_WX_TEST_TAG",
             "wxLocalSubText1264", "wxLocalSrcLabel1264",
             "showWxSrcPicker1264", "showWxMorningPicker1264",
             "refreshWxLocalLinkage1264",
             "refreshWxLocalSub1264",
             "\u5929\u6c14\u9884\u62a5\uff08\u672c\u5730\uff09",
             "\u5fc3\u8bed\u53d1\u58f0\u5173\u7740",
             "wxlocal", "WxMorningFile"]:
    assert frag in ma, "v1264 source: missing in MainActivity: " + frag
    print("V1264 SRC present=MainActivity:%s OK" % frag)
# 15b. 生效早上播报时间（手动优先、否则跟起床
# 时间）＋早上预报闹钟读它；诊断行副文案读它。
for frag in ["EXTRA_WX_FOLLOW_ADVICE", "EXTRA_WX_TEST_TAG",
             "effectiveWxMorningMin", "wxMorningSourceName",
             "WxMorningFile"]:
    assert frag in mr, "v1264 source: missing in MorningReceiver: " + frag
    print("V1264 SRC present=MorningReceiver:%s OK" % frag)
assert "effectiveWxMorningMin(ctx," in mr, \
    "v1264 source: scheduleWakeForecast must read effectiveWxMorningMin"
print("V1264 SRC present=MorningReceiver:scheduleWxMorning OK")
# 15c. 自定义链回归（v977 口径不动：用户亲手选
# 的自定义接口优先于内置链，{lat}/{lon} 占位符）。
for frag in ["WX_SRC_CUSTOM", "wxCustomReady",
             "fetchCustomWeather", "{lat}", "{lon}"]:
    assert frag in mr, "v1264 source: custom chain missing in MorningReceiver: " + frag
    print("V1264 SRC present=MorningReceiver:custom-chain:%s OK" % frag)
# 15d. NS 跟 AI 开关＋最近命中源落账＋反馈 tag。
for frag in ["followAdvice", "wxLastServedBy", "fbTag",
             "EXTRA_WX_FOLLOW_ADVICE", "EXTRA_WX_TEST_TAG"]:
    assert frag in ns, "v1264 source: missing in NotificationService: " + frag
    print("V1264 SRC present=NotificationService:%s OK" % frag)
# 15e. 早上播报时间手动值（独立键文件，分册）。
for frag in ["flymebobo_wxmorning", "manualMin",
             "clearManual", "isManualSet"]:
    assert frag in wmf, "v1264 source: missing in WxMorningFile: " + frag
    print("V1264 SRC present=WxMorningFile:%s OK" % frag)
V1264SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1264 source check failed"; exit 1; }
python3 - "$OUT" <<'V1264_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
def needle(s):
    return bytes([len(s)]) + s.encode("utf-8") + b"\x00"
present = ["flymebobo_wxmorning",
           "wxlocal",
           "wxFollowAdvice",
           "wxTestTag",
           "\u5929\u6c14\u9884\u62a5\uff08\u672c\u5730\uff09",
           "\u65e9\u4e0a\u64ad\u62a5\u65f6\u95f4",
           "\u81ea\u5b9a\u4e49\u6e90 \u203a",
           "\u5df2\u8bbe\u7f6e\u81ea\u5b9a\u4e49\u6e90",
           "\u5f53\u524d\uff1a",
           "AI \u7248",
           "\u672c\u5730\u7248",
           "\u5fc3\u8bed\u53d1\u58f0\u5173\u7740",
           "\u62a5\u4eca\u5929",
           "\u62a5\u660e\u5929",
           "\u53bb\u6253\u5f00"]
for s in present:
    assert needle(s) in dex, "v1264 dex must contain: " + s
    print("V1264 CHECK present=%s OK" % s)
V1264_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1264 dex string check failed"; exit 1; }
# 16. v1265 checks: 源码级（面板天气源跟随＋自用
# 彩云选项＋07:04 根因修复＋新闻中文过滤＋和风
# 已撤）＋dex 级 present/absent。硬约束：面板缓
# 存源标记与设置源一致才吃、切源后立即重拉；副
# 文案晚上时间读生效睡点；新闻段只进中文条目。
python3 - <<'V1265SRC_EOF'
ma = open("/tmp/bb1269-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
mr = open("/tmp/bb1269-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
ns = open("/tmp/bb1269-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
bw = open("/tmp/bb1269-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
ss = open("/tmp/bb1269-src/com/chenan/flymebobo/SettingsStore.java", encoding="utf-8").read()
# 16a. 面板天气源跟随——面板读镜像源（三档直通）、
# 缓存源标记、切源后立即重拉的接收侧。
for frag in ["WX_SRC_SELFUSE", "wxConfiguredSrc",
             "lightTodayWxSrc"]:
    assert frag in bw, "v1265 source: missing in BubbleWindow: " + frag
    print("V1265 SRC present=BubbleWindow:%s OK" % frag)
# 16b. 镜像同步——custom/selfuse 直通、不压成
# openmeteo，同步写（切源＋重拉原子）。
for frag in ["WX_SRC_SELFUSE", "syncWxSrcMirrorSync"]:
    assert frag in ss, "v1265 source: missing in SettingsStore: " + frag
    print("V1265 SRC present=SettingsStore:%s OK" % frag)
# 16c. 自用（彩云）选项＋切源立即重拉。
for frag in ["WX_SRC_SELFUSE",
             "\u81ea\u7528\uff08\u5f69\u4e91\uff09",
             "requestTodayWeatherNow1265",
             "ACTION_TODAY_WEATHER_REQ"]:
    assert frag in ma, "v1265 source: missing in MainActivity: " + frag
    print("V1265 SRC present=MainActivity:%s OK" % frag)
# 16d. 07:04 根因——凌晨 0–6 点才记睡点账本＋
# 读时过滤非夜间样本（有效睡点只在 18:00–06:00）。
for frag in ["isValidLedgerOnset", "sleepLedgerTick",
             "WX_SRC_SELFUSE"]:
    assert frag in mr, "v1265 source: missing in MorningReceiver: " + frag
    print("V1265 SRC present=MorningReceiver:%s OK" % frag)
# 16e. 新闻中文过滤——标题与摘要都须中文，非中
# 文跳过计数、往后补够 10 条。
for frag in ["isChineseNewsText", "skippedNonZh"]:
    assert frag in ns, "v1265 source: missing in NotificationService: " + frag
    print("V1265 SRC present=NotificationService:%s OK" % frag)
# 16f. 和风推荐链接仍须不在（wei 05:37 叫停——
# 底页不加推荐行、不加链接；v1266 起和风本身是
# 发布版主源，qweather/QWeather/和风字面量在源码
# 里是合法的，只剩 console.qweather.com 须不在）。
for f, src in [("MorningReceiver", mr), ("MainActivity", ma)]:
    for bad in ["console.qweather.com"]:
        assert bad not in src, "v1265 source: qweather console link must be gone in %s: %s" % (f, bad)
        print("V1265 SRC absent=%s:%s OK" % (f, bad))
V1265SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1265 source check failed"; exit 1; }
python3 - "$OUT" "$FLAVOR" <<'V1265_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
flavor = sys.argv[2]
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
def needle(s):
    return bytes([len(s)]) + s.encode("utf-8") + b"\x00"
present = ["isChineseNewsText",
           "isValidLedgerOnset",
           "requestTodayWeatherNow1265"]
# v1267: 「自用（彩云）」只在自用味；发布味须不在。
if flavor == "selfuse":
    present.append("\u81ea\u7528\uff08\u5f69\u4e91\uff09")
for s in present:
    assert needle(s) in dex, "v1265 dex must contain: " + s
    print("V1265 CHECK present=%s OK" % s)
if flavor != "selfuse":
    assert needle("\u81ea\u7528\uff08\u5f69\u4e91\uff09") not in dex, \
        "v1265 dex must NOT contain in release: 自用（彩云）"
    print("V1265 CHECK absent-release=自用（彩云） OK")
# “你的彩云 Key”是长字面量“你的彩云 Key，彩云优先 · ”
# 的前缀、“skippedNonZh”是日志常量“ skippedNonZh=”
# 的一部分——局部变量名与长字面量子串都不进 dex
# 常量表，needle 要求整串常量，改用原始子串匹配。
# v1267: 「你的彩云 Key」只在自用味；发布味须不在。
for sub in ["skippedNonZh"]:
    assert sub.encode("utf-8") in dex, \
        "v1265 dex must contain substring: " + sub
    print("V1265 CHECK present-sub=%s OK" % sub)
if flavor == "selfuse":
    assert "\u4f60\u7684\u5f69\u4e91 Key".encode("utf-8") in dex, \
        "v1265 dex must contain substring: 你的彩云 Key"
    print("V1265 CHECK present-sub=你的彩云 Key OK")
else:
    assert "\u4f60\u7684\u5f69\u4e91 Key".encode("utf-8") not in dex, \
        "v1265 dex must NOT contain substring in release: 你的彩云 Key"
    print("V1265 CHECK absent-release-sub=你的彩云 Key OK")
# v1266 起和风是发布版主源，qweather/QWeather 在
# dex 里是合法的；只剩已取消的推荐链接
# console.qweather.com 须不在。
for bad in [b"console.qweather.com"]:
    assert bad not in dex, "v1265 dex must not contain: " + repr(bad)
    print("V1265 CHECK absent=%s OK" % bad)
V1265_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1265 dex string check failed"; exit 1; }
# 17. v1266 checks: 源码级（和风腿＋链序＋双源对比
# 开关＋隐藏入口＋面板实时）＋dex 级 present/
# absent。硬约束：发布版和风优先、高德兜底；自用
# 双源合并降雨听彩云、温度听和风；开关默认关、
# 独立键文件；正式版底页不显示该行、点 7 下版本
# 号进隐藏开关；面板打开拉一次最新实况、不吃 30
# 分钟缓存、60 秒节流保留。
# v1267: 以下 dex 断言按味区分——「双源对比」只
# 在自用味；发布味须不在（开关行与隐藏入口都已
# 摘掉）。源码断言不动（守卫后的源码仍含这些串）。
python3 - <<'V1266SRC_EOF'
import re
ma = open("/tmp/bb1269-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
mr = open("/tmp/bb1269-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
bw = open("/tmp/bb1269-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
wd = open("/tmp/bb1269-src/com/chenan/flymebobo/WxDualFile.java", encoding="utf-8").read()
repo_mr = open("/home/hatch/workspace/flymebobo-modular/src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
# 17a. 和风腿——取数口、3d 预报、图标码、失败
# 原因字段、种子字段（构建副本里）都在。
for frag in ["fetchQWeatherWeather", "fetchQWeatherDailyPair",
             "qweatherWxCode", "qweatherUrl", "lastQweatherFail",
             "QWEATHER_KEY_SEED", "QWEATHER_HOST_SEED",
             "/v7/weather/now", "/v7/weather/3d"]:
    assert frag in mr, "v1266 source: missing in MorningReceiver: " + frag
    print("V1266 SRC present=MorningReceiver:%s OK" % frag)
# 17b. 链序——发布版分支里和风在高德之前（注释锚
# 点之后第一次出现）；自用双源合并降雨听彩云、
# 温度听和风（合并数组下标）。
rel = mr.index("发布版——和风优先")
assert mr.index("fetchQWeatherWeather", rel) < mr.index("fetchAmapWeather", rel), \
    "v1266 source: release chain must try qweather before amap"
print("V1266 SRC chain-order=release qweather-before-amap OK")
assert "{cw[0], qw[1], qw[2]," in mr, "v1266 source: dual merge must take temps from qweather"
assert "cw[3], cw[4], cw[5], qw[6]" in mr, "v1266 source: dual merge must take precip from caiyun"
assert "fetchDualMerged" in mr and "WxDualFile.isDualOn" in mr, "v1266 source: dual merge entry missing"
print("V1266 SRC dual-merge=precip-caiyun temp-qweather OK")
# 17c. 双源对比开关——独立键文件（默认关）、底页
# 行（自用才显示）、隐藏入口（点 7 下版本号）。
for frag in ["flymebobo_wxdual", "dualCompareOn",
             "isDualOn", "setDualOn"]:
    assert frag in wd, "v1266 source: missing in WxDualFile: " + frag
    print("V1266 SRC present=WxDualFile:%s OK" % frag)
assert re.search(r"getBoolean\(KEY_DUAL_ON,\s*false\)", wd), \
    "v1266 source: dual switch must default off"
print("V1266 SRC dual-default-off OK")
for frag in ["\u548c\u98ce\u4f18\u5148 \u00b7 \u9ad8\u5fb7\u515c\u5e95",
             "\u53cc\u6e90\u5bf9\u6bd4",
             "showWxDualHidden1266", "aboutVersionTaps1266",
             "WxDualFile.isDualOn", "\"qweather\"", "\"dual\""]:
    assert frag in ma, "v1266 source: missing in MainActivity: " + frag
    print("V1266 SRC present=MainActivity:%s OK" % frag)
# 17d. 面板实时——面板两处渲染走 live 口径；今日一
# 句素材仍走缓存口径（不多不少两处 true）。
assert bw.count("todayWeather(true)") == 2, \
    "v1266 source: exactly two panel call sites must use todayWeather(true), got %d" % bw.count("todayWeather(true)")
assert "Wx panel live req" in bw, "v1266 source: panel live req log missing in BubbleWindow"
print("V1266 SRC panel-live=two call sites OK")
# 17e. 正式源码零种子（桩在、种子不在）。
assert "qweatherSeedKey" in repo_mr and "qweatherSeedHost" in repo_mr, \
    "v1266 source: repo stubs missing"
assert "QWEATHER_KEY_SEED" not in repo_mr and "QWEATHER_HOST_SEED" not in repo_mr, \
    "v1266 source: repo must stay qweather-seed-free"
print("V1266 SRC repo-seed-free OK")
V1266SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1266 source check failed"; exit 1; }
python3 - "$OUT" "$FLAVOR" <<'V1266_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
flavor = sys.argv[2]
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
def needle(s):
    return bytes([len(s)]) + s.encode("utf-8") + b"\x00"
# v1267: 「双源对比」只在自用味；发布味须不在
# （开关行与隐藏入口都已摘掉）。「和风」两味都在。
for s in ["\u548c\u98ce"]:
    assert needle(s) in dex, "v1266 dex must contain: " + s
    print("V1266 CHECK present=%s OK" % s)
if flavor == "selfuse":
    assert needle("\u53cc\u6e90\u5bf9\u6bd4") in dex, \
        "v1266 dex must contain: 双源对比"
    print("V1266 CHECK present=双源对比 OK")
else:
    assert needle("\u53cc\u6e90\u5bf9\u6bd4") not in dex, \
        "v1266 dex must NOT contain in release: 双源对比"
    print("V1266 CHECK absent-release=双源对比 OK")
for sub in ["qweather", "QWeather", "flymebobo_wxdual",
            "fetchQWeatherWeather", "Wx panel live req"]:
    assert sub.encode("utf-8") in dex, \
        "v1266 dex must contain substring: " + sub
    print("V1266 CHECK present-sub=%s OK" % sub)
# 已取消的和风推荐链接仍须不在。
for bad in [b"console.qweather.com"]:
    assert bad not in dex, "v1266 dex must not contain: " + repr(bad)
    print("V1266 CHECK absent=%s OK" % bad)
V1266_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1266 dex string check failed"; exit 1; }
# 18. v1267 checks: 源码级（三重锁＋全部守卫
# 锚点）＋dex 级按味 present/absent。硬约束：
# 发布味 dex 里「彩云」字节为零、「双源对比」
# 为零、彩云种子不在、和风种子在、链只剩和风
# →高德；自用味彩云全在、双源对比在、两味种子
# 都在。彩云取数方法本身仍在类文件里作不可达
# 死代码（与测试行建造方法同口径），本节只断
# 言可达性（三重锁）与字面量，不对拉丁日志串
# 「caiyun」断言 absent——它仍在死代码里。
python3 - <<'V1267SRC_EOF'
mr = open("/tmp/bb1269-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
ma = open("/tmp/bb1269-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
bw = open("/tmp/bb1269-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
# 18a. 三重锁——版图、选源、链分支。
for frag in ["v1267: 发布味去彩云——版图恒为 release",
             "flavor = WX_FLAVOR_RELEASE;",
             "flavor = sharedFlavor;",
             "flavor = expect;",
             "v1267: 发布味去彩云——存过的 selfuse",
             "boolean selfuse = !FeatureFlags.RELEASE_FLAVOR"]:
    assert frag in mr, "v1267 source: missing in MorningReceiver: " + frag
    print("V1267 SRC present=MorningReceiver:%s OK" % frag)
# 18b. 全部 UI 守卫锚点——每处「彩云」字面量都
# 在 RELEASE_FLAVOR 守卫内（字面量清点见 18d
# 的 dex 断言；此处只锚定守卫本身存在）。
for frag in ["v1267: 发布味去彩云——该分支发布",
             "v1267: 同上，双源合并份只在自用味。",
             "v1267: 发布味去彩云——双源对比开关整",
             "v1267: 发布味去彩云——双源对比整行与",
             "v1267: 发布味去彩云——「自用（彩云）」",
             "v1267: 发布味去彩云——内置链副文案",
             "v1267: 发布味去彩云——选源弹窗副文案",
             "v1267: 发布味去彩云——风险告知里不提彩",
             "v1267: 发布味去彩云——报错提示里",
             "v1267: 同上——行不存在时不挂监听",
             "v1267: 发布味无此行"]:
    assert frag in ma, "v1267 source: missing guard anchor in MainActivity: " + frag
    print("V1267 SRC present=MainActivity-guard:%s OK" % frag)
assert "v1267: 发布味去彩云——镜像里存过的" in bw, \
    "v1267 source: missing mirror guard in BubbleWindow"
print("V1267 SRC present=BubbleWindow-mirror-guard OK")
# 18c. 源码里「彩云」字面量清点——只剩 MainActivity
# 的 12 处，且每处 8 行内必有 RELEASE_FLAVOR 守
# 卫（if/else 的发布分支或 !RELEASE_FLAVOR 块）。
import re
lits = []
for fname, src in [("MainActivity", ma), ("MorningReceiver", mr),
                   ("BubbleWindow", bw)]:
    for m in re.finditer(r'"[^"\n]*彩云[^"\n]*"', src):
        lits.append((fname, src[:m.start()].count("\n") + 1, m.group(0)[:18]))
assert len(lits) == 12, "v1267 source: expected exactly 12 彩云 literals, got %d: %s" % (len(lits), lits)
print("V1267 SRC 彩云-literal-count=12 OK")
for fname, ln, _ in lits:
    assert fname == "MainActivity", "v1267 source: 彩云 literal outside MainActivity: %s:%d" % (fname, ln)
    src = ma
    lines = src.split("\n")
    window = "\n".join(lines[max(0, ln - 9):ln])
    assert "RELEASE_FLAVOR" in window, \
        "v1267 source: 彩云 literal at MainActivity:%d has no RELEASE_FLAVOR guard within 8 lines above" % ln
    print("V1267 SRC guard-above MainActivity:%d OK" % ln)
V1267SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1267 source check failed"; exit 1; }
python3 - "$OUT" "$FLAVOR" <<'V1267_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
flavor = sys.argv[2]
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
def needle(s):
    return bytes([len(s)]) + s.encode("utf-8") + b"\x00"
caiyun_bytes = "\u5f69\u4e91".encode("utf-8")
if flavor == "selfuse":
    assert caiyun_bytes in dex, "v1267 dex selfuse must contain 彩云 bytes"
    print("V1267 CHECK selfuse present=彩云-bytes OK")
    for s in ["\u81ea\u7528\uff08\u5f69\u4e91\uff09",
              "\u53cc\u6e90\u5bf9\u6bd4",
              "\u548c\u98ce"]:
        assert needle(s) in dex, "v1267 dex selfuse must contain: " + s
        print("V1267 CHECK selfuse present=%s OK" % s)
    for sub in ["CAIYUN_KEY_SEED", "QWEATHER_KEY_SEED"]:
        assert sub.encode("utf-8") in dex, \
            "v1267 dex selfuse must contain: " + sub
        print("V1267 CHECK selfuse present-sub=%s OK" % sub)
else:
    assert caiyun_bytes not in dex, \
        "v1267 dex release must NOT contain any 彩云 bytes"
    print("V1267 CHECK release absent=彩云-bytes OK")
    for s in ["\u81ea\u7528\uff08\u5f69\u4e91\uff09",
              "\u53cc\u6e90\u5bf9\u6bd4"]:
        assert needle(s) not in dex, \
            "v1267 dex release must NOT contain: " + s
        print("V1267 CHECK release absent=%s OK" % s)
    assert needle("\u548c\u98ce") in dex, \
        "v1267 dex release must contain: 和风"
    print("V1267 CHECK release present=和风 OK")
    assert b"CAIYUN_KEY_SEED" not in dex, \
        "v1267 dex release must NOT contain CAIYUN_KEY_SEED"
    print("V1267 CHECK release absent=CAIYUN_KEY_SEED OK")
    assert b"QWEATHER_KEY_SEED" in dex, \
        "v1267 dex release must contain QWEATHER_KEY_SEED"
    print("V1267 CHECK release present=QWEATHER_KEY_SEED OK")
V1267_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1267 dex string check failed"; exit 1; }
# 19. v1268 checks: 源码级（润色引擎＋动词修
# 正＋摘要出声门＋无时序触发）＋dex 级两味
# present（润色是味中立逻辑，两味都须在）。
# 硬约束：AI 润色门由 aiCls_scene＋aiEnabled
# 管、不新增开关；票务动词按种类说对；通知内
# 容校验在 NS 侧；摘要只拦出声、不动生成；时
# 序触发（30 分钟）已作废、源码里须无痕迹。
python3 - <<'V1268SRC_EOF'
mr = open("/tmp/bb1269-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
ns = open("/tmp/bb1269-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
bw = open("/tmp/bb1269-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
ir = open("/tmp/bb1269-src/com/chenan/flymebobo/InfoRemindReceiver.java", encoding="utf-8").read()
ap = open("/tmp/bb1269-src/com/chenan/flymebobo/AiPrompts.java", encoding="utf-8").read()
xc = open("/tmp/bb1269-src/com/chenan/flymebobo/XinyuCls.java", encoding="utf-8").read()
ff = open("/tmp/bb1269-src/com/chenan/flymebobo/FeatureFlags.java", encoding="utf-8").read()
xe = open("/tmp/bb1269-src/com/chenan/flymebobo/XposedEntry.java", encoding="utf-8").read()
# 19a. 润色简报键——提醒类与通知类各一键。
for frag in ["KEY_POLISH_REMIND",
             "aiPolishRemindPrompt",
             "KEY_POLISH_NOTIF",
             "aiPolishNotifPrompt",
             "POLISH_REMIND_DEFAULT",
             "POLISH_NOTIF_DEFAULT"]:
    assert frag in ap, "v1268 source: missing in AiPrompts: " + frag
    print("V1268 SRC present=AiPrompts:%s OK" % frag)
# 19b. 润色门——AI 总开关＋场景心语 AI 开关。
for frag in ["polishOn(Context ctx)",
             "masterOn(Context ctx)",
             "aiOn(ctx, SCENE)"]:
    assert frag in xc, "v1268 source: missing in XinyuCls: " + frag
    print("V1268 SRC present=XinyuCls:%s OK" % frag)
assert ff.count('"aiCls_scene"') >= 2, \
    "v1268 source: FeatureFlags missing aiCls_scene mirror"
print("V1268 SRC present=FeatureFlags:aiClsScene-mirror OK")
# 19c. NS 润色引擎——接 PREP、限时单问、校验、回程。
for frag in ["handlePolishPrep(",
             "askPolish(", "polishCheck(",
             "rowAskTimed(", "aicyAskTimed(",
             "POLISH_BUDGET_SEC"]:
    assert frag in ns, "v1268 source: missing in NotificationService: " + frag
    print("V1268 SRC present=NotificationService:%s OK" % frag)
assert ns.count("ACTION_POLISH_PREP") >= 2, \
    "v1268 source: NS missing POLISH_PREP filter+dispatch"
print("V1268 SRC present=NS:POLISH_PREP-filter-dispatch OK")
# 19d. 票务动词——电影开场、演出开演、门票入场；
# 旧的「门票/演出/电影都算发车」已清掉。
for frag in ['"movie".equals(kind)',
             'return "开场"',
             '"show".equals(kind)',
             'return "开演"',
             '"ticket".equals(kind)',
             'return "入场"']:
    assert frag in ir, "v1268 source: missing verb in InfoRemindReceiver: " + frag
    print("V1268 SRC present=InfoRemind:verb:%s OK" % frag)
assert "门票/演出/电影发车" not in ir, \
    "v1268 source: old lumped verb comment still in InfoRemindReceiver"
print("V1268 SRC absent=InfoRemind:old-lumped-verb OK")
assert "sendPolishPrep(ctx," in ir, \
    "v1268 source: missing ticket polish branch"
print("V1268 SRC present=InfoRemind:ticket-polish-branch OK")
assert "ACTION_POLISH_WATCHDOG" in ir, \
    "v1268 source: missing watchdog in InfoRemindReceiver"
print("V1268 SRC present=InfoRemind:watchdog OK")
# 19e. 触发侧——常量、PREP＋看门狗、充电/存储/久屏
# 三处润色分支。
for frag in ["ACTION_POLISH_PREP",
             "ACTION_POLISH_WATCHDOG",
             "ACTION_NOTIF_POLISHED",
             "POLISH_BUDGET_SEC",
             "sendPolishPrep(Context ctx",
             "schedulePolishWatchdog(Context ctx"]:
    assert frag in mr, "v1268 source: missing in MorningReceiver: " + frag
    print("V1268 SRC present=MorningReceiver:%s OK" % frag)
assert mr.count("XinyuCls.polishOn(ctx)") == 3, \
    "v1268 source: MorningReceiver must have 3 polish branches, got %d" % mr.count("XinyuCls.polishOn(ctx)")
print("V1268 SRC present=MorningReceiver:3-polish-branches OK")
# 19f. 通知播报润色——title/full 两档走 PREP、回程
# 方法、待回表、摘要出声门；验证码专档在润色前
# 已 return（专档句仍在、无润色）。
for frag in ["speakArrivalPolished(",
             "onNotifPolished(", "notifPolishPending",
             "detailedBroadcastOn()"]:
    assert frag in bw, "v1268 source: missing in BubbleWindow: " + frag
    print("V1268 SRC present=BubbleWindow:%s OK" % frag)
assert bw.count("detailedBroadcastOn()") == 3, \
    "v1268 source: detailedBroadcastOn must appear 3 times (2 calls + def), got %d" % bw.count("detailedBroadcastOn()")
print("V1268 SRC present=BubbleWindow:summary-gate-2-sites OK")
assert "vcodeSpeakText(d.code)" in bw, \
    "v1268 source: vcode branch gone from BubbleWindow"
assert bw.index("vcodeSpeakText(d.code)") < bw.index("speakArrivalPolished(label, t,"), \
    "v1268 source: vcode branch must precede polish branch"
print("V1268 SRC present=BubbleWindow:vcode-untouched OK")
# 19g. XposedEntry——通知润色回程的过滤与分发。
assert xe.count("ACTION_NOTIF_POLISHED") == 2, \
    "v1268 source: XposedEntry must have 2 ACTION_NOTIF_POLISHED refs, got %d" % xe.count("ACTION_NOTIF_POLISHED")
print("V1268 SRC present=XposedEntry:NOTIF_POLISHED-filter-dispatch OK")
# 19h. 时序触发已作废——源码里须无痕迹；摘要生成
# 路（handleAiAnalyze、sendAiRequest 单参）不动。
for frag in ["SUMMARY_TICK", "lightAiSummarySig",
             "sendAiRequest(sig, true"]:
    assert frag not in bw, \
        "v1268 source: time-trigger leftover in BubbleWindow: " + frag
print("V1268 SRC absent=BubbleWindow:time-trigger OK")
assert "handleAiAnalyze" in ns, \
    "v1268 source: handleAiAnalyze gone from NotificationService"
print("V1268 SRC present=NS:handleAiAnalyze-untouched OK")
V1268SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1268 source check failed"; exit 1; }
python3 - "$OUT" "$FLAVOR" <<'V1268_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
flavor = sys.argv[2]
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
def needle(s):
    return bytes([len(s)]) + s.encode("utf-8") + b"\x00"
# 润色是味中立逻辑——两味 dex 都须含着。
for s in ["handlePolishPrep", "speakArrivalPolished",
          "onNotifPolished", "rowAskTimed",
          "aicyAskTimed", "polishOn",
          "detailedBroadcastOn", "POLISH_PREP",
          "POLISH_WATCHDOG", "NOTIF_POLISHED",
          "aiPolishRemindPrompt", "aiPolishNotifPrompt",
          "flymebobo_polish", "handleAiAnalyze"]:
    assert s.encode("utf-8") in dex, \
        "v1268 dex must contain: " + s
    print("V1268 CHECK present=%s OK" % s)
for s in ["\u5f00\u573a", "\u5f00\u6f14", "\u5165\u573a"]:
    assert needle(s) in dex, "v1268 dex must contain: " + s
    print("V1268 CHECK present=%s OK" % s)
V1268_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1268 dex string check failed"; exit 1; }
# 20. v1269 checks: 源码级（AI 打标去置信度门＋
# 本地机制不动＋B 取消零改动＋tmp 写腿撤＋高德
# no-key 自报与解密空串掉种子＋GPS 30 秒＋
# catalog 重读）＋dex 级（新日志串在、旧串不在）。
python3 - <<'V1269SRC_EOF'
ns = open("/tmp/bb1269-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
ss = open("/tmp/bb1269-src/com/chenan/flymebobo/SettingsStore.java", encoding="utf-8").read()
mr = open("/tmp/bb1269-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
ab = open("/tmp/bb1269-src/com/chenan/flymebobo/AicyBorrow.java", encoding="utf-8").read()
lt = open("/tmp/bb1269-src/com/chenan/flymebobo/LearnedTags.java", encoding="utf-8").read()
ma = open("/tmp/bb1269-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
# 20a. A: AI 打标去置信度门——旧门与旧日志须无，
# 新日志与无条件沉淀须在。
assert "Light ai tags low conf=" not in ns, \
    "v1269 source: conf gate log still in NotificationService"
print("V1269 SRC absent=NS:low-conf-dropped OK")
assert "if (conf < 95)" not in ns, \
    "v1269 source: display gate still in NotificationService"
print("V1269 SRC absent=NS:display-gate OK")
assert "if (conf >= 95)" not in ns, \
    "v1269 source: learn gate still in NotificationService"
print("V1269 SRC absent=NS:learn-gate OK")
assert "Light ai tags conf=" in ns, \
    "v1269 source: new conf log missing from NotificationService"
print("V1269 SRC present=NS:conf-log-only OK")
# 20b. A: 本地可信度机制须原样保留。
assert "CONFIRM_MIN = 2" in lt, \
    "v1269 source: LearnedTags CONFIRM_MIN changed"
print("V1269 SRC present=LearnedTags:CONFIRM_MIN-untouched OK")
assert "correctTag(String pkg" in lt, \
    "v1269 source: LearnedTags correctTag gone"
print("V1269 SRC present=LearnedTags:correctTag-untouched OK")
# 20c. B 取消：LearnedTags 与 MainActivity 本版
# 零改动（词表空着是 wei 要的状态）。
assert "v1269" not in lt, \
    "v1269 source: LearnedTags must be untouched (B cancelled)"
print("V1269 SRC absent=LearnedTags:v1269 OK")
assert "v1269" not in ma, \
    "v1269 source: MainActivity must be untouched (B cancelled)"
print("V1269 SRC absent=MainActivity:v1269 OK")
# 20d. C1: tmp 写腿已撤、读腿保留。
assert "noteSave(okList, failList, FILE_TMP, tmpOk)" not in ss, \
    "v1269 source: tmp write leg still in SettingsStore"
print("V1269 SRC absent=SettingsStore:tmp-write-leg OK")
assert "FILE_TMP," in ss, \
    "v1269 source: tmp read fallback gone from SettingsStore"
print("V1269 SRC present=SettingsStore:tmp-read-kept OK")
# 20e. C2: no-key 自报、解密空串掉种子、种子被
# 旧标记拦下记行（种子日志在补丁里，进构建副本）。
assert "这条原来静默" in mr, \
    "v1269 source: amap no-key log missing from MorningReceiver"
print("V1269 SRC present=MorningReceiver:amap-no-key-log OK")
assert "!plain.trim().isEmpty()" in mr, \
    "v1269 source: amap decrypt fall-through missing"
print("V1269 SRC present=MorningReceiver:amap-decrypt-fallthrough OK")
assert "Weather amap seed-suppressed" in mr, \
    "v1269 source: amap seed-suppressed log missing (patch?)"
print("V1269 SRC present=MorningReceiver:amap-seed-suppressed-log OK")
# 20f. C3: GPS 单次定位 30 秒。
assert "latch.await(30," in mr, \
    "v1269 source: GPS single-update wait not 30s"
print("V1269 SRC present=MorningReceiver:gps-30s OK")
# 20g. C4: catalog 重读。
assert "Thread.sleep(2000);" in ab, \
    "v1269 source: catalog retry sleep missing"
print("V1269 SRC present=AicyBorrow:catalog-retry OK")
V1269SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1269 source check failed"; exit 1; }
python3 - "$OUT" "$FLAVOR" <<'V1269_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
flavor = sys.argv[2]
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
# 新日志串须在（味中立逻辑）。
for s in ["Light ai tags conf=",
          "Weather amap seed-suppressed"]:
    assert s.encode("utf-8") in dex, \
        "v1269 dex must contain: " + s
    print("V1269 CHECK present=%s OK" % s)
# 旧 dropped 串须不在。
assert b"low conf=" not in dex, \
    "v1269 dex must NOT contain low conf="
print("V1269 CHECK absent=low-conf OK")
V1269_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1269 dex string check failed"; exit 1; }
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
