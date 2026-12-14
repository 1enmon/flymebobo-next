# build1253 / 2.6.4.1253 测试包：
# v1253（wei 2026-12-14 22:52-22:55 连定，基线
# v1252）：只做一件事——早报摘除。早报整条线
# 摘掉：每天 07:30 触发、一日一次锁、早报播报、
# 早报测试行、早报 AI 开关、早报提示词、早报记
# 忆取用；只保留天气提醒（恶劣天气小类保留、
# 天气分析保留，走规则版、AI 那边摘除）；心语页
# 语音小类 8→7，早报那一行撤掉。不做摘要合并、
# 不改名（心语就叫心语）、不碰票务倒数方案；
# 心语/摘要/打标三者独立、不合并；通道行与总闸
# 归属不动；按人记事代码未碰；v1248 四点口径冲
# 突不动。删：MorningReceiver 触发/生成/测试线
# （reschedule 改仅取消存量闹钟）、XinyuCls.
# MORNING、AiPrompts 早报提示词、FeatureFlags
# voiceCls_morning 迁移、NS 早报 prep、MainActivity
# 每日早报卡/测试行/搜索、BubbleWindow onMorning-
# Report 与早报测试支、XposedEntry ACTION_REPORT
# 接收。昨日维护 digest 线、恶劣天气每小时线、
# 天气链完整保留。
# v1253-voice（wei 补充，2026-12-14 23:41）：出声
# 开关全部移到声音去——本地开关归声音，AI 开关
# 留管家。七个 voiceCls_* 行 + 播报主动提醒行
# 自管家 › 心语页、voiceCls_summary 行自管家 ›
# 摘要页，搬到声音 › 念什么（「心语出声」「摘要
# 出声」两卡）；到家问候管线总开关行（voiceHome-
# Hello）搬回声音 › 到家问候页首；打标页本无出
# 声行，不动。键/标题/副文案/字形一字不动，只挪
# 页；AI 开关（aiCls_*）仍在管家。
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
SRC=/tmp/bb1253-src
APKTOOL_DIR=$HOME/workspace/flymebobo-modular/build/apktool
FLAVOR=${FLAVOR:-selfuse}
if [ "$FLAVOR" = "release" ]; then
  OUT=$HOME/workspace/flymebobo-2.6.4-v1253.apk
else
  OUT=$HOME/workspace/flymebobo-2.6.4-v1253-test.apk
fi
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked, same as every self-use build since
# v1080 and as baked into the v1111 baseline). The
# repo source keeps the formal value false; both
# directions asserted.
rm -rf /tmp/bb1253-src && cp -r $REPO_SRC /tmp/bb1253-src
python3 - <<'PYEOF'
p = "/tmp/bb1253-src/com/chenan/flymebobo/FestSkin.java"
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
awk '/^--- a\/com\/chenan\/flymebobo\/MainActivity/{exit} {print}' $HOME/workspace/flymebobo-modular/build/amap-selfuse.patch > /tmp/bb1253-amap-mr.patch
patch -p1 -d $SRC < /tmp/bb1253-amap-mr.patch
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
p = "/tmp/bb1253-src/com/chenan/flymebobo/FeatureFlags.java"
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
rm -rf /tmp/bb1253-classes /tmp/bb1253-dex /tmp/bb1253-stubs /tmp/bb1253-driver-classes /tmp/bb1253-driver-dex && mkdir -p /tmp/bb1253-classes /tmp/bb1253-dex /tmp/bb1253-stubs /tmp/bb1253-driver-classes /tmp/bb1253-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1253-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-modular/src-stubs/android/view/*.java
# v1248: javac 失败即停（本脚本无 set -e，v1248
# 首轮曾因 NotificationService.java 一个未声明
# 变量导致 javac 报错、脚本照常往下走，产出缺
# NotificationService 的坏包；是 dex 检查拦住
# 的。从此主编译与驱动编译都加出口守卫）。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1253-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1253-classes $SRC/com/chenan/flymebobo/*.java $SRC/com/chenan/flymebobo/shade/*.java \
  || { echo "ASSERT FAIL: javac failed (main sources)"; exit 1; }
echo "javac main OK"

# 1b. Driver classes (StreamDriver + CallDriver), compiled and dexed
# separately into assets/stream_driver.bin, same as the historical line.
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1253-driver-classes \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/CallDriver.java \
  || { echo "ASSERT FAIL: javac failed (driver sources)"; exit 1; }
echo "javac driver OK"
cd /tmp/bb1253-driver-classes && $JDK/bin/jar --create --file /tmp/bb1253-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1253-driver-dex /tmp/bb1253-driver.jar

# 2. Dex (r8 8.5.35 D8, same as the historical line).
cd /tmp/bb1253-classes && $JDK/bin/jar --create --file /tmp/bb1253-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1253-dex /tmp/bb1253-classes.jar

# 2b. Temp apktool copy: version bump in the COPY only.
rm -rf /tmp/bb1253-apktool && cp -r $APKTOOL_DIR /tmp/bb1253-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.6.4.1253/' -e 's/versionCode: 538/versionCode: 1253/' /tmp/bb1253-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1253-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1253-apktool

# 3. Resources (apktool must use --use-aapt2).
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1253-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1253-base.apk")
zo = zipfile.ZipFile("/tmp/bb1253-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1253-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1253-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1253-unsigned.apk /tmp/bb1253-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1253-signed.apk /tmp/bb1253-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1253-signed.apk
cp /tmp/bb1253-signed.apk "$OUT"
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
# 8. v1253 dex string check: v1249 strings kept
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
# (FeatureFlags.migrateVoiceSwitches1249) -- they
# are NOT asserted either way here; the absent
# anchors are the old ROW titles / page registration.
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
python3 - "$OUT" <<'V1253_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
def needle(t):
    return bytes([len(t)]) + t.encode("utf-8") + b"\x00"
present = ["aiCls_",
           "\u5173\u4e86\u8d70\u56fa\u5b9a\u53e5\u300c\u6b22\u8fce\u56de\u5bb6\u300d",
           "voiceCls_scene", "voiceCls_chat",
           "voiceCls_home",
           "voiceCls_patrol", "voiceCls_offwork",
           "voiceCls_weather", "voiceCls_summary",
           "voiceCls_todoai",
           "voiceScopeNudge", "voiceScopeDownload",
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
           "\u64ad\u62a5\u4e3b\u52a8\u63d0\u9192",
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
           "\u628a\u901a\u77e5\u8f6c\u544a\u7ed9\u4f60\u542c \u00b7 \u51fa\u58f0\u5f00\u5173",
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
           "\u6628\u65e5\u56de\u987e\u5df2\u53d6\u6d88\uff0c\u53ea\u7559\u5929\u6c14\u63d0\u9192",
           "\u63d0\u9192\u4e0e\u56de\u987e",
           "\u6628\u65e5\u56de\u987e\u3001\u6d88\u606f\u63d0\u9192\u90fd\u5728\u8fd9\u4e00\u5f20\u5361\u91cc",
           # v1253-voice 新增：出声开关搬回声音 › 念
           # 什么（两卡标题/新搜索路径/新版说明行）
           "\u5fc3\u8bed\u51fa\u58f0",
           "\u6458\u8981\u51fa\u58f0",
           "\u58f0\u97f3 \u203a \u5ff5\u4ec0\u4e48 \u203a \u5fc3\u8bed\u51fa\u58f0",
           "\u58f0\u97f3 \u203a \u5ff5\u4ec0\u4e48 \u203a \u6458\u8981\u51fa\u58f0",
           "AI \u5f00\u5173\u5173\u4e86\u8d70\u54ea\u6761\u8def\uff0c\u89c1\u7ba1\u5bb6 \u203a \u5fc3\u8bed\u5404\u5c0f\u7c7b\u7684\u526f\u6587\u6848\uff1b\u8bed\u97f3\u64ad\u62a5\u603b\u5f00\u5173\u5173\u7740\u65f6\u8fd9\u91cc\u5168\u505c"]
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
          "AI \u5f00\u5173\u5173\u4e86\u8d70\u54ea\u6761\u8def\uff0c\u89c1\u672c\u9875\u5404\u5c0f\u7c7b\u7684\u526f\u6587\u6848\uff1b\u8bed\u97f3\u64ad\u62a5\u603b\u5f00\u5173\u5173\u7740\u65f6\u8fd9\u91cc\u5168\u505c"]
for t in present:
    assert needle(t) in dex, "v1253 dex must contain: " + t
    print("V1253 CHECK present=%s OK" % t)
for t in absent:
    assert needle(t) not in dex, "v1253 dex must NOT contain: " + t
    print("V1253 CHECK absent=%s OK" % t)
V1253_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1253 dex string check failed"; exit 1; }
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
