# build1373-267fix / 2.6.7 修复包 v1373：正式 2.6.7 修复包，versionCode 1373，
# versionName 2.6.7（三段，版本号还是 2.6.7，只修问题、无新功能），
# FLAVOR=release，由 v1373 树状态打包（与测试线 v1373 同内容，只换正式味；
# wei 2026-12-31 04:14「上传修复包」——按次例外，不等真机验）。
# v1373（wei 2026-12-30 22:15 定、22:29 点「做」，按改后预览
# mei-shi-tui-jian-an-shi-jian-tui-yu-lan 施工）：美食推荐归场景心语——
# 管家下单独的「美食推荐」子页整页拿掉，推不推归场景心语一个 AI 开关管；
# 三餐只按订单时间走；美食类补货提醒也要过时间门；学时间常开、换着推常开。
# v1371 到货播报去重、v1372 外卖点单时间学习一字不动（Test1371/Test1372 回归）。
# 正式 2.6.7 修复包：FLAVOR=release 运行，RELEASE_FLAVOR=true，
# 彩云 seed 不进包，调试/测试行按发布味移除校验。
# 注意：诊断页「问答卡打开 App（测试）」整组走 RELEASE_FLAVOR 守卫，正式版整组摘掉——v1356 的两条诊断行字面量（recotest_songplay_meizu／「歌曲直放 · QQ音乐/魅族音乐」）在正式 dex 里须不在，见 V1357VERIFYDEX 的分味断言（build1357-266fix.sh 同款）。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-modular/src
SRC=/tmp/bb1373-src
APKTOOL_DIR=$HOME/workspace/flymebobo-modular/build/apktool
FLAVOR=${FLAVOR:-selfuse}
if [ "$FLAVOR" = "release" ]; then
  OUT=$HOME/workspace/flymebobo-2.6.7-v1373.apk
else
  OUT=$HOME/workspace/flymebobo-2.6.7-v1373-test.apk
fi
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked, same as every self-use build since
# v1080 and as baked into the v1111 baseline). The
# repo source keeps the formal value false; both
# directions asserted.
rm -rf /tmp/bb1373-src && cp -r $REPO_SRC /tmp/bb1373-src
python3 - <<'PYEOF'
p = "/tmp/bb1373-src/com/chenan/flymebobo/FestSkin.java"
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
awk '/^--- a\/com\/chenan\/flymebobo\/MainActivity/{exit} {print}' $HOME/workspace/flymebobo-modular/build/amap-selfuse.patch > /tmp/bb1373-amap-mr.patch
patch -p1 -d $SRC < /tmp/bb1373-amap-mr.patch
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
p = "/tmp/bb1373-src/com/chenan/flymebobo/FeatureFlags.java"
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

# v1292 source assertions（五域替老分类＋顶栏全撤＋
# 学习与隐私搬家＋听/玩/看都上卡＋附近推荐直接导航）——
# 编之前先断言改动在位：
# ① MemorySub 裸「常用」算常用 APP；
# ② NotificationService 常用档剥 APP 残留；
# ③ XinyuEnhActivity 里 buildTopSeg1286 全无；
# ④ MainActivity 安全区有学习与隐私导航行；
# ⑤ RecoCard 有高德导航（PKG_AMAP/naviUriFor）；
# ⑥ NotificationService 有看剧/玩兜底/导航兜底
#    与到店提醒走导航；
# ⑦ BubbleWindow 推荐卡有「导航」按钮。
grep -q '|| t.startsWith("常用")) return H_APP;' $SRC/com/chenan/flymebobo/MemorySub.java \
  || { echo "ASSERT FAIL: v1292 MemorySub bare 常用 fix missing"; exit 1; }
grep -q 'rl.startsWith("app")' $SRC/com/chenan/flymebobo/NotificationService.java \
  || { echo "ASSERT FAIL: v1292 mention APP-strip missing"; exit 1; }
if grep -q 'buildTopSeg1286' $SRC/com/chenan/flymebobo/XinyuEnhActivity.java; then
  echo "ASSERT FAIL: v1292 buildTopSeg1286 must be gone"; exit 1;
fi
grep -q '"learnprivacy"' $SRC/com/chenan/flymebobo/MainActivity.java \
  || { echo "ASSERT FAIL: v1292 learnprivacy row missing"; exit 1; }
grep -q 'PKG_AMAP' $SRC/com/chenan/flymebobo/RecoCard.java \
  || { echo "ASSERT FAIL: v1292 RecoCard PKG_AMAP missing"; exit 1; }
grep -q 'naviUriFor' $SRC/com/chenan/flymebobo/RecoCard.java \
  || { echo "ASSERT FAIL: v1292 RecoCard naviUriFor missing"; exit 1; }
grep -q 'parseShowName' $SRC/com/chenan/flymebobo/NotificationService.java \
  || { echo "ASSERT FAIL: v1292 parseShowName missing"; exit 1; }
grep -q 'mentionAppFallback' $SRC/com/chenan/flymebobo/NotificationService.java \
  || { echo "ASSERT FAIL: v1292 mentionAppFallback missing"; exit 1; }
grep -q 'mentionNaviFallback' $SRC/com/chenan/flymebobo/NotificationService.java \
  || { echo "ASSERT FAIL: v1292 mentionNaviFallback missing"; exit 1; }
grep -q '"navi"' $SRC/com/chenan/flymebobo/BubbleWindow.java \
  || { echo "ASSERT FAIL: v1292 BubbleWindow navi button missing"; exit 1; }
grep -q 'bilibili://search' $SRC/com/chenan/flymebobo/RecoCard.java \
  || { echo "ASSERT FAIL: v1292 RecoCard bilibili search missing"; exit 1; }
grep -q 'uriResolves' $SRC/com/chenan/flymebobo/RecoCard.java \
  || { echo "ASSERT FAIL: v1292 RecoCard uriResolves missing"; exit 1; }
grep -q 'orpheus://search' $SRC/com/chenan/flymebobo/RecoCard.java \
  || { echo "ASSERT FAIL: v1292 RecoCard orpheus search missing"; exit 1; }
grep -q 'qqmusic://search' $SRC/com/chenan/flymebobo/RecoCard.java \
  || { echo "ASSERT FAIL: v1292 RecoCard qqmusic search missing"; exit 1; }
grep -q 'deepLink' $SRC/com/chenan/flymebobo/BubbleWindow.java \
  || { echo "ASSERT FAIL: v1292 BubbleWindow play deepLink missing"; exit 1; }
grep -q 'act=play panelOpen deepLink' $SRC/com/chenan/flymebobo/MorningReceiver.java \
  || { echo "ASSERT FAIL: v1292 MorningReceiver play deepLink missing"; exit 1; }
echo "v1292 source assertions OK"
# v1304 source assertions（枚举并集＋join 加长＋
# enum 诊断日志；沿用：系统应用不扫＋输入法除外＋
# dbs=0 诊断＋面板提一句摘掉；新增：进全局命名空
# 间扫库＋跳过的系统应用不展示）——编之前先断言改动在位：
grep -q 'RootAppDb enum root=' $SRC/com/chenan/flymebobo/RootAppDb.java \
  || { echo "ASSERT FAIL: v1304 RootAppDb enum log missing"; exit 1; }
grep -q 'getInstalledApplications(0)' $SRC/com/chenan/flymebobo/RootAppDb.java \
  || { echo "ASSERT FAIL: v1304 RootAppDb PM enumeration missing"; exit 1; }
python3 - <<'V1304NOFALLBACK_EOF'
s = open("/tmp/bb1373-src/com/chenan/flymebobo/RootAppDb.java", encoding="utf-8").read()
i = s.index("private static List<String> listPkgs")
j = s.index("private static void refreshImePkgs")
body = s[i:j]
assert "if (out.isEmpty())" not in body, "v1304 old fallback gating must be gone from listPkgs"
print("V1304 SRC absent=listPkgs:old-fallback OK")
V1304NOFALLBACK_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1304 fallback gating check failed"; exit 1; }
grep -q 'reader.join(5000);' $SRC/com/chenan/flymebobo/RootLearn.java \
  || { echo "ASSERT FAIL: v1304 RootLearn join(5000) missing"; exit 1; }
if grep -q 'reader.join(1000);' $SRC/com/chenan/flymebobo/RootLearn.java; then
  echo "ASSERT FAIL: v1304 old join(1000) must be gone"; exit 1;
fi
# v1304 美团外卖深链：打不开的写死搜索深链须拿掉
# （12-16 21:44、12-17 07:45 两次 ActivityNotFound-
# Exception）；不许替成美团主 App 深链（那还是写
# 死），深链靠自动检测学。链接识别里的 meituanwaimai
# （记下的真链接）不动，只禁搜索深链整条字面量。
if grep -q 'meituanwaimai://waimai.meituan.com/search' $SRC/com/chenan/flymebobo/RecoCard.java; then
  echo "ASSERT FAIL: v1304 dead waimai search uri must be gone"; exit 1;
fi
# v1304 系统应用不扫＋输入法除外。
for s in 'sysSkipped=' 'isSystemApp' 'FLAG_UPDATED_SYSTEM_APP' 'getInputMethodList' 'buildDbMap' 'RootAppDb nodbs pkg=' 'RootAppDb nofp pkg=' 'RootAppDb dbmap via=' 'RootAppDb suprobe id=' 'RootAppDb ime pkgs='; do
  grep -q "$s" $SRC/com/chenan/flymebobo/RootAppDb.java \
    || { echo "ASSERT FAIL: v1304 RootAppDb missing: $s"; exit 1; }
done
# v1304 跳过的系统应用不展示：源码里不许再有
# 「已跳过（系统应用）」那行。
if grep -q '已跳过（系统应用）' $SRC/com/chenan/flymebobo/XinyuEnhActivity.java; then
  echo "ASSERT FAIL: v1304 sys-skipped row must be gone"; exit 1;
fi
# v1304 进全局命名空间扫库：探针＋切换＋全链路。
for s in 'RootAppDb nsenter ok=' 'nsenter -t 1 -m' 'runSuFs' 'RootAppDb nsmode mode=' 'RootAppDb nsmm ok=' 'RootAppDb proc1 ok='; do
  grep -q "$s" $SRC/com/chenan/flymebobo/RootAppDb.java \
    || { echo "ASSERT FAIL: v1304 RootAppDb missing: $s"; exit 1; }
done
# v1304：readAppDb 改走 DbReader（v1295 的直跑 sqlite3
# 退掉）；DbReader 本身仍经 runSuFs 拷库（上一个 for
# 循环已断言 runSuFs 在 RootAppDb 里）。
grep -q 'openDbReader' $SRC/com/chenan/flymebobo/RootLearn.java \
  || { echo "ASSERT FAIL: v1304 readAppDb must use openDbReader"; exit 1; }
if grep -q 'RootAppDb.runSuFs' $SRC/com/chenan/flymebobo/RootLearn.java; then
  echo "ASSERT FAIL: v1304 readAppDb must not shell out to sqlite3 directly"; exit 1;
fi
# v1304 读库改走 Android API＋指纹/find 修法。
for s in 'RootAppDb sqlite3probe which=' 'RootAppDb toolprobe stat=' 'DbReader' 'openDbReader' 'dbread via=api' 'via=sqlite3' 'findprintf' 'RootAppDb finddiag which=' 'cleanupAppDbCache' 'probeToolchain' 'sDbFp' 'readFail='; do
  grep -q "$s" $SRC/com/chenan/flymebobo/RootAppDb.java \
    || { echo "ASSERT FAIL: v1304 RootAppDb missing: $s"; exit 1; }
done
# v1304：scanDb 不许再直跑 sqlite3 读表（须走 DbReader）。
python3 - <<'V1304NOSQLITE3_EOF'
s = open("/tmp/bb1373-src/com/chenan/flymebobo/RootAppDb.java", encoding="utf-8").read()
i = s.index("private static ScanDb scanDb")
j = s.index("private static boolean isExcludedTable")
body = s[i:j]
assert "sqlite3" not in body, "v1304 scanDb must not shell out to sqlite3 directly"
print("V1304 SRC absent=scanDb:sqlite3 OK")
V1304NOSQLITE3_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1304 scanDb sqlite3 check failed"; exit 1; }
grep -q '枚举你装的应用' $SRC/com/chenan/flymebobo/XinyuEnhActivity.java \
  || { echo "ASSERT FAIL: v1304 enum copy missing"; exit 1; }
# v1304 面板提一句摘掉：源码里不许再有面板提示。
if grep -q 'appdb_notice' $SRC/com/chenan/flymebobo/RootAppDb.java; then
  echo "ASSERT FAIL: v1304 panel notice must be gone from RootAppDb"; exit 1;
fi
if grep -q 'displayAppDbNotice\|appdb_notice' $SRC/com/chenan/flymebobo/BubbleWindow.java; then
  echo "ASSERT FAIL: v1304 panel notice must be gone from BubbleWindow"; exit 1;
fi
# v1304 表名普查＋指纹 ls -l＋find toybox 档。
for s in 'RootAppDb tables pkg=' 'RootAppDb cols pkg=' 'PKG_MEITUAN' 'parseLsLong' 'listDbsDir' 'RootAppDb finddiag2 lsfind=' 'RootAppDb lsprobe raw=' 'toybox find' 'dbmap skipfind' 'joinComma' 'sToyboxFindOk' 'sFindOk' 'String findBin'; do
  grep -q "$s" $SRC/com/chenan/flymebobo/RootAppDb.java \
    || { echo "ASSERT FAIL: v1304 RootAppDb missing: $s"; exit 1; }
done
# v1304：scanDb 不许再直跑 sqlite3（沿用 v1296 的检查，换标号重申）。
python3 - <<'V1304NOSQLITE3_EOF'
s = open("/tmp/bb1373-src/com/chenan/flymebobo/RootAppDb.java", encoding="utf-8").read()
i = s.index("private static ScanDb scanDb")
j = s.index("private static boolean isExcludedTable")
body = s[i:j]
assert "sqlite3" not in body, "v1304 scanDb must not shell out to sqlite3 directly"
print("V1304 SRC absent=scanDb:sqlite3 OK")
V1304NOSQLITE3_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1304 scanDb sqlite3 check failed"; exit 1; }
# v1304 RKStorage 键名普查＋递归列库＋nsenter "--"＋dbls。
for s in 'RootAppDb kvkeys pkg=' 'RootAppDb personalabels pkg=' 'catalystLocalStorage' 'SELECT DISTINCT' 'parseLsLongR' 'ls -lR' 'RootAppDb dbls via=' 'RootAppDb lsparse pkg=' 'RootAppDb lsR fail pkg=' 'nsenter -t 1 -m -- ' 'MAX_APPS_PER_ROUND * 6'; do
  grep -qF "$s" $SRC/com/chenan/flymebobo/RootAppDb.java \
    || { echo "ASSERT FAIL: v1304 RootAppDb missing: $s"; exit 1; }
done
grep -q 'MAX_DBS_PER_APP = 20;' $SRC/com/chenan/flymebobo/RootAppDb.java \
  || { echo "ASSERT FAIL: v1304 MAX_DBS_PER_APP must be 20"; exit 1; }
# v1304：kvkeys 只读键名不读值——普查段里不许出现取 value 列的查询。
python3 - <<'V1304KVKEYS_EOF'
s = open("/tmp/bb1373-src/com/chenan/flymebobo/RootAppDb.java", encoding="utf-8").read()
i = s.index('"databases/RKStorage".equals(dbRel)')
j = s.index("int checked = 0;", i)
body = s[i:j]
assert "SELECT key FROM" in body, "v1304 kvkeys must select key only"
assert "SELECT value" not in body, "v1304 kvkeys must not select value"
assert "SELECT DISTINCT" in body and "label_id FROM persona" in body, "v1304 personalabels must select label_id only"
print("V1304 SRC kvkeys=key-only OK")
V1304KVKEYS_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1304 kvkeys check failed"; exit 1; }
# v1304: mention 卡打开进来源 App——店/东西从 shopKey/台账取包名，
# 分不清的东西看最常用购物 App，还是分不清不上卡；日期过滤不动；
# 不默认淘宝、不写死美团。聊天类的人卡已撤（v1302）：人卡分支、
# 三个 helper、台账 pkg 记录全删，人 mention 不再出卡。
python3 - <<'V1304MENTION_EOF'
s = open("/tmp/bb1373-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
m = open("/tmp/bb1373-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
assert "isDateOrNumberName" in s, "v1304 date filter helper must exist"
assert "DATE_NUM_NAME" in s, "v1304 date pattern must exist"
assert s.count("RecoCard mention skip date") >= 3, "v1304 date guard must log at show/song/habits"
assert " no pkg item=" in s, "v1304 item skip log must exist"
assert " no pkg shop=" in s, "v1304 shop skip log must exist"
assert " no pkg people=" not in s, "v1304 people skip log must be gone"
assert "RecoCard mention people=" not in s, "v1304 people card log must be gone"
assert "RecoCard mention most used shop pkg=" in s, "v1304 most-used shopping log must exist"
assert "shopPkgFor" in s and "itemPkgFor" in s, "v1304 shop/item source-pkg helpers must exist"
assert "matchPeopleName" not in s and "peoplePkgFor" not in s, "v1304 people source helpers must be gone"
assert "mostUsedShoppingPkg" in s, "v1304 most-used shopping helper must exist"
assert "peoplePkgFromJournal" not in s, "v1304 journal fallback helper must be gone"
assert "IM_PKGS_MENTION" not in s, "v1304 IM pkg list must be gone"
assert "SHOP_PKGS" in s, "v1304 shopping pkg list must exist"
assert s.count("PKG_TAOBAO") == 1, "v1304 only the restock Taobao default may remain (mention default must be gone)"
assert "渠道不明默认走淘宝搜" in s, "v1304 restock Taobao default must stay untouched"
assert "c.pkg = RecoCard.PKG_MEITUAN;" not in s, "v1304 mention must not hardcode Meituan"
i = s.index("maybeOfferMentionCard(String scene,")
j = s.index("private RecoCard.Card mentionAppFallback", i)
body = s[i:j]
assert "PKG_TAOBAO" not in body, "v1304 maybeOfferMentionCard must not default to Taobao"
assert "isDateOrNumberName" in body, "v1304 date filter must be inside maybeOfferMentionCard"
assert "peoplePkgFor" not in body, "v1304 people path must be gone from maybeOfferMentionCard"
assert 'c.kind = "people"' not in body, "v1304 people card kind must be gone"
assert 'pe.put("pkg", pkg);' not in m, "v1304 people ledger pkg recording must be gone from MorningReceiver"
print("V1304 SRC mention=source-app OK")
V1304MENTION_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1304 mention check failed"; exit 1; }
echo "v1304 source assertions OK"
# v1304 source assertions（拓宽 mention＋游戏修法）——
# 编之前先断言改动在位：
# ① mentionAppFallback 改走 installedAppLabelMap
#    两路并集枚举＋诊断日志；
# ② mentionOrderFallback（下单意图＋关键词反查 App）
#    在位，且在 maybeOfferMentionCard 里被调用；
# ③ 日期过滤、来源 App、补货兜底都不动。
python3 - <<'V1304MENTION_EOF'
s = open("/tmp/bb1373-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
assert "installedAppLabelMap" in s, "v1304 installedAppLabelMap helper must exist"
assert "getInstalledApplications(0)" in s, "v1304 app enumeration must use getInstalledApplications"
assert "private RecoCard.Card mentionOrderFallback" in s, "v1304 mentionOrderFallback must exist"
assert "mentionOrderFallback(text)" in s, "v1304 order fallback must be called"
assert "RecoCard mention appFallback scan apps=" in s, "v1304 appFallback scan log must exist"
assert "RecoCard mention appFallback none" in s, "v1304 appFallback none log must exist"
assert "RecoCard mention appFallback skip" in s, "v1304 appFallback skip logs must exist"
assert "RecoCard mention order=" in s, "v1304 order card log must exist"
assert "RecoCard mention order none" in s, "v1304 order none log must exist"
i = s.index("private RecoCard.Card mentionAppFallback")
j = s.index("private java.util.Map<String, String> installedAppLabelMap", i)
body = s[i:j]
assert "installedAppLabelMap()" in body, "v1304 mentionAppFallback must use installedAppLabelMap"
assert "queryIntentActivities(li" not in body, "v1304 mentionAppFallback must not call queryIntentActivities directly (comment may name it)"
assert "isDateOrNumberName" in s, "v1304 date filter must stay"
assert "mostUsedShoppingPkg" in s, "v1304 most-used shopping must stay"
assert s.count("PKG_TAOBAO") == 1, "v1304 only the restock Taobao default may remain"
print("V1304 SRC mention=widened OK")
V1304MENTION_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1304 mention check failed"; exit 1; }
echo "v1304 source assertions OK"
# v1305 source assertions（取消 mention 卡「一天一张」）：
# ① 6 处 mentionCardedToday 检查全撤（看剧/听歌/习惯
#    循环/appFallback/orderFallback/导航），「skip
#    carded」日志串须不在；
# ② 6 处 markMentionCarded 打标全撤，函数与台账
#    flymebobo_mention 须不在源码里；
# ③ 别的去重不动：停推 mentionStopped、日期过滤、
#    appFallback 的 skip stopped 日志须还在。
python3 - <<'V1305MENTION_EOF'
s = open("/tmp/bb1373-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
assert "mentionCardedToday" not in s, "v1305 mentionCardedToday check must be gone"
assert "markMentionCarded" not in s, "v1305 markMentionCarded call must be gone"
assert "flymebobo_mention" not in s, "v1305 mention day ledger must be gone"
assert "skip carded" not in s, "v1305 skip carded log must be gone"
assert "mentionStopped" in s, "v1305 stopped dedup must stay"
assert "isDateOrNumberName" in s, "v1305 date filter must stay"
assert "RecoCard mention appFallback skip" in s, "v1305 appFallback skip stopped log must stay"
assert "installedAppLabelMap" in s, "v1305 app enumeration must stay"
assert "mentionOrderFallback(text)" in s, "v1305 order fallback must stay"
print("V1305 SRC mention=no-day-limit OK")
V1305MENTION_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1305 mention check failed"; exit 1; }
echo "v1305 source assertions OK"
# v1306 source assertions（摘要去重指纹加时间窗，N=5 分钟）：
# ① 指纹时间表与 5 分钟窗常量在位；
# ② v709 分支读时间、窗内补回已知集合、超窗落到 hasNew；
# ③ 发送时跟指纹一起记时间、>200 清表时一起清；
# ④ 已知集合剪除在栈空早退之前（retainAll 在 any 检查前）。
python3 - <<'V1306DEDUP_EOF'
b = open("/tmp/bb1373-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
assert "lightAiSeenAt" in b, "v1306 seen-time map must exist"
assert "LIGHT_AI_SEEN_WINDOW_MS" in b, "v1306 window constant must exist"
assert "5 * 60 * 1000L" in b, "v1306 window must be 5 minutes"
assert "lightAiSeenAt.put(d.key," in b, "v1306 send must record seen time"
assert "lightAiSeenAt.clear()" in b, "v1306 clear must clear seen-time map"
assert "lightAiSeenAt.get(k)" in b, "v1306 dedup must read seen time"
assert "Light ai new face (seen window)" in b, "v1306 beyond-window log must exist"
i = b.index("lightAiKnownKeys.retainAll(curKeys);")
j = b.index("if (!hasNew) {", i)
body = b[i:j]
assert "LIGHT_AI_SEEN_WINDOW_MS" in body, "v1306 window check must be inside the new-face gate"
assert body.count("lightAiKnownKeys.add(k);") == 1, "v1306 within-window must be the only add-back in the gate"
# 剪除在早退之前：retainAll 须在 any 检查与栈空 return 之前。
k = b.index("private void maybeRequestAi()")
assert b.index("lightAiKnownKeys.retainAll(curKeys);", k) < b.index("boolean any = false;", k), "v1306 prune must precede the any check"
assert b.index("lightAiKnownKeys.retainAll(curKeys);", k) < b.index("if (!any && lightDownloads.isEmpty()", k), "v1306 prune must precede the empty-stack early return"
# 旧口径不动：v663 已知 key 照旧拦、v709 指纹照旧比、>200 清表照旧。
assert "lightAiSeenHashes.get(k)" in b, "v1306 fingerprint read must stay"
assert "lightAiSeenHashes.size() > 200" in b, "v1306 200-cap clear must stay"
assert "lightAiSeenHashes.put(d.key," in b, "v1306 fingerprint record must stay"
print("V1306 SRC summary-dedup-window OK")
V1306DEDUP_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1306 dedup check failed"; exit 1; }
echo "v1306 source assertions OK"
# v1315 source assertions（网络同步全撤、只留局域网——沿用 v1313；
# 局域网同步与配置共享合成一个入口——新增合并断言）：
# ① Back4app/LiveQuery 三个文件已删，源码里无任何
#    Back4app/LiveQuery/种子字面量；
# ② MultiSync 只剩局域网一档（LanProvider、isLanDataOn、
#    无 netSync 键、无去重/钥匙门）；
# ③ 设置页只有局域网页（lansync 入口、内容开关、
#    立即同步），无网络页、无互斥、无实时连接行；
# ④ NS 不再起长连；通知镜像与 CfgShare 不动。
# ⑤ 合并：我的列表只剩「局域网同步与共享」一行；总览卡的
#    v1081 配置共享导航行整段摘除；合并页一页两组（数据同步
#    组头在前、配置共享组头在后），通知镜像行在第二组（组头
#    之后、页脚之前），第一组只留数据同步；第二组值行刷新 +
#    主设备 picker / 同步口令表单在位；通知镜像拨动走
#    LanSyncActivity 总开关同口径广播；两组开关各写各的键。
python3 - <<'V1315REMOVAL_EOF'
import os
src = "/tmp/bb1373-src/com/chenan/flymebobo/"
def exists(n):
    return os.path.exists(src + n)
def read(n):
    return open(src + n, encoding="utf-8").read()
for dead in ["Back4appSync.java", "LiveQueryClient.java",
             "LiveQueryWs.java"]:
    assert not exists(dead), "v1315 dead file must be gone: " + dead
    print("V1315 SRC absent=" + dead + " OK")
ms = read("MultiSync.java")
ma = read("MainActivity.java")
ns = read("NotificationService.java")
ls = read("LanSync.java")
for bad in ["Back4app", "back4app", "LiveQuery", "livequery",
            "netSync", "netsync", "parseapi", "b4a.io",
            "FlymeSync", "msync:v1:", "keysReady",
            "B4APP_APP_ID_SEED", "B4APP_CLIENT_KEY_SEED",
            "maybeDedup", "dedupServerDuplicates"]:
    assert bad not in ms, "v1315 MultiSync must not contain: " + bad
    assert bad not in ma, "v1315 MainActivity must not contain: " + bad
    assert bad not in ns, "v1315 NotificationService must not contain: " + bad
for bad in ["\u7f51\u7edc\u540c\u6b65", "\u5b9e\u65f6\u8fde\u63a5",
            "\u53e6\u4e00\u79cd\u540c\u6b65"]:
    assert bad not in ma, "v1315 MainActivity must not contain UI string"
    assert bad not in ms, "v1315 MultiSync must not contain UI string"
assert "LanProvider" in ms, "v1315 LanProvider must stay"
assert "isLanDataOn" in ms, "v1315 isLanDataOn must stay"
assert "lanDataSync" in ms, "v1315 lan master key must stay"
assert "syncNow" in ms and "applyRemote" in ms and "collectLocal" in ms, "v1315 engine entry points must stay"
assert "attachLan" in ms, "v1315 LAN handler attach must stay"
assert "syncExtHandler" in ls, "v1315 LanSync ext slot must stay"
assert '"multiSync"' in ls, "v1315 LanSync multiSync dispatch must stay"
assert "MultiSync.isLanDataOn" in ns, "v1315 NS transport gate must stay"
assert "MultiSync.attachLan" in ls, "v1315 LAN handler attach must stay in LanSync"
assert '"lansync"' in ma, "v1315 lansync entry must stay"
assert '"netsync"' not in ma, "v1315 netsync entry must be gone"
assert "buildLanSyncPage" in ma, "v1315 LAN page builder must stay"
assert "buildNetSyncPage" not in ma, "v1315 net page builder must be gone"
assert "refreshSyncLinkage" in ma, "v1315 linkage refresh must stay"
assert "onSyncMasterToggled" in ma, "v1315 master toggle must stay"
assert "syncNowFromPage" in ma, "v1315 manual sync action must stay"
assert "\u7acb\u5373\u540c\u6b65" in ma, "v1315 sync-now button must stay"
assert "\u5c40\u57df\u7f51\u540c\u6b65" in ma, "v1315 LAN page title must stay"
assert "syncMemory" in ms and "syncTodo" in ms and "syncPeople" in ms and "syncPrefs" in ms, "v1315 content keys must stay"
assert "LanSync.start(" in ns, "v1315 NS LAN start must stay"
print("V1315 SRC lan-only OK")
# --- v1315 merge: one entry, two groups, mirror in group 2 ---
# ⑤a 我的列表只剩合并后一行（子页 id 沿用 "lansync"）。
assert '"\u5c40\u57df\u7f51\u540c\u6b65\u4e0e\u5171\u4eab"' in ma, "v1315 merged entry title must exist"
assert '"\u540c\u4e00 WiFi \u4e0b\u540c\u6b65 \u00b7 \u5171\u7528\u914d\u7f6e"' in ma, "v1315 merged entry subtitle must exist"
assert '{"me", "share", "\u914d\u7f6e\u5171\u4eab"' not in ma, "v1315 old share list row must be gone"
assert 'sixAddByTitle("share", data, "\u914d\u7f6e\u5171\u4eab")' not in ma, "v1315 share sub-page move must be gone"
# ⑤b 总览卡的 v1081 配置共享导航行整段摘除（不再留第二个入口）。
assert '"\u540c\u4e00 WiFi \u4e0b\u9009\u4e00\u53f0\u4e3b\u8bbe\u5907"' not in ma, "v1315 old nav row subtitle must be gone"
assert 'private android.widget.TextView lanSyncState;' not in ma, "v1315 lanSyncState field must be gone"
assert 'boolean lanSyncOn()' not in ma, "v1315 lanSyncOn() must be gone"
assert 'lanSyncState.setText' not in ma, "v1315 lanSyncState refresh must be gone"
# ⑤c 两组组头 + 各行齐全。
assert 'syncSectionLabel("\u6570\u636e\u540c\u6b65")' in ma, "v1315 group 1 header must exist"
assert 'syncSectionLabel("\u914d\u7f6e\u5171\u4eab")' in ma, "v1315 group 2 header must exist"
assert 'flatNavRow("\u4e3b", "\u4e3b\u8bbe\u5907"' in ma, "v1315 primary row must exist"
assert 'flatNavRow("\u53e3", "\u540c\u6b65\u53e3\u4ee4"' in ma, "v1315 passphrase row must exist"
assert 'shareSharedRow("\u5171", "\u5f00\u5173\u4e0e\u9009\u9879"' in ma, "v1315 shared switches row must exist"
assert 'shareSharedRow("\u667a", "AI \u901a\u9053"' in ma, "v1315 shared AI channel row must exist"
assert 'shareSharedRow("\u5929", "\u5929\u6c14\u6e90"' in ma, "v1315 shared weather row must exist"
assert '"lanSync", "\u901a\u77e5\u955c\u50cf"' in ma, "v1315 mirror switch row must exist"
assert ma.count('"lanSync", "\u901a\u77e5\u955c\u50cf"') == 1, "v1315 mirror row must exist exactly once"
assert '\u5171\u4eab\u6bb5\u5728\u4ece\u8bbe\u5907\u4e0a\u53ea\u8bfb' in ma, "v1315 reader-only note must exist"
assert 'pickPrimary1314' in ma, "v1315 primary picker must exist"
assert 'editPassphrase1314' in ma, "v1315 passphrase form must exist"
assert 'refreshShareRows' in ma, "v1315 share refresh must exist"
assert 'CfgShare.setPrimaryDev' in ma, "v1315 setPrimaryDev call must exist"
assert 'CfgShare.setPassphrase' in ma, "v1315 setPassphrase call must exist"
assert 'CfgShare.hasPassphrase' in ma, "v1315 hasPassphrase call must exist"
assert 'CfgShare.primaryLabel' in ma, "v1315 primaryLabel call must exist"
assert 'CfgShare.isReader' in ma, "v1315 isReader call must exist"
# ⑤d 顺序：组头 1 < 总开关 < 组头 2 < 通知镜像 < 页脚；第一组行
# 在组头 2 之前（立即同步行也在组头 2 之前）。
i_g1 = ma.index('syncSectionLabel("\u6570\u636e\u540c\u6b65")')
i_m = ma.index('"lanDataSync", "\u5c40\u57df\u7f51\u540c\u6b65"')
i_g2 = ma.index('syncSectionLabel("\u914d\u7f6e\u5171\u4eab")')
i_mirror = ma.index('"lanSync", "\u901a\u77e5\u955c\u50cf"')
i_foot = ma.index('foot.setText("\u79bb\u5f00\u8fd9\u4e2a WiFi')
i_now = ma.index('sixAdd("lansync", now)')
assert i_g1 < i_m < i_g2 < i_mirror < i_foot, "v1315 page order must be group1 < master < group2 < mirror < footer"
assert i_now < i_g2, "v1315 sync-now row must be in group 1 (before group 2 header)"
# ⑤e 通知镜像拨动走 LanSyncActivity 总开关同口径广播。
assert '"lanSync".equals(f.key)' in ma, "v1315 mirror toggle branch must exist"
assert ma.index('"lanDataSync".equals(f.key)') < ma.index('"lanSync".equals(f.key)'), "v1315 mirror branch must follow the lanDataSync branch"
assert '((KaiSwitch) lanMirrorSwitch).setOn(isOn("lanSync"))' in ma, "v1315 mirror switch must follow its own key on refresh"
# ⑤f 两组互不干扰：第一组总开关的副作用不写 lanSync 键（只发
# 传输广播 + 刷联动）；第二组值行刷新只读 CfgShare/lanSync。
i_tog = ma.index("private void onSyncMasterToggled")
j_tog = ma.index("\n    private ", i_tog + 10)
tog_body = ma[i_tog:j_tog]
assert '"lanSync"' not in tog_body, "v1315 master toggle must not write the lanSync key"
assert 'refreshSyncLinkage()' in tog_body, "v1315 master toggle must refresh linkage"
# ⑤g LanSyncActivity 本体不动（同步方向/设备列表/配置共享段仍在
# 那页，搜索与旧入口可达）。
la = read("LanSyncActivity.java")
assert "buildShareSection" in la, "v1315 LanSyncActivity share section must stay"
assert "pickPrimary" in la and "editPassphrase" in la, "v1315 LanSyncActivity picker/form must stay"
assert '"\u540c\u6b65\u65b9\u5411"' in la, "v1315 LanSyncActivity direction row must stay"
print("V1315 SRC merge OK")
V1315REMOVAL_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1315 removal check failed"; exit 1; }
echo "v1315 source assertions OK"
# v1315 分析通道断言（自学习改走 AI 分析通道，
# wei 2026-12-18 22:00 定路由规矩；22:17 全量
# 送检、22:18 常态流程）：
# ① 通道组新增「分析」行（FN_ANALYSIS + 选卡选
#    模型，跟随系统 AI；已迁移设备补行）；
# ② 自学习只排队不转正（learnFromBehavior 入队，
#    本地判习惯的四个快捷口子摘掉；判定走分析通
#    道批量问，落账按 AI 决定；AI 关着不新增）；
# ③ 店名走 AI（打标 takeout/express 候选入队；
#    商家标题 ASK 问答在位）；
# ④ 信息核对/验证码兜底/待办确认/天气分析走分析
#    通道；通知润色走摘要通道；
# ⑤ 去重清理（同步按原文合、喜好渲染同文一条、
#    两句垃圾一次性清理、习惯全量送检一次）。
python3 - <<'V1315ANALYSIS_EOF'
src = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(src + n, encoding="utf-8").read()
ma = read("MultiApi.java")
ap = read("AiPrompts.java")
ss = read("SelfSupplement.java")
ns = read("NotificationService.java")
mr = read("MorningReceiver.java")
xa = read("XinyuEnhActivity.java")
ms = read("MultiSync.java")
# ① 分析行。
assert 'FN_ANALYSIS = "analysis"' in ma, "v1315 FN_ANALYSIS must exist"
assert '"分析"' in ma, "v1315 analysis name must exist"
assert "migrateAnalysis1315" in ma, "v1315 analysis migration must exist"
assert '"analysisRow1315"' in ma, "v1315 analysis flag must exist"
assert "FN_ANALYSIS" in ma and "putAssign(assign, FN_ANALYSIS" in ma, "v1315 fresh-install analysis row must exist"
# ② 自学习判定。
assert "KEY_SELFLEARN_JUDGE" in ap, "v1315 judge prompt key must exist"
assert "SELFLEARN_JUDGE_DEFAULT" in ap, "v1315 judge default must exist"
assert "KEY_SHOP_TITLE" in ap, "v1315 shop title prompt key must exist"
assert "KEY_HABITS_AUDIT" in ap, "v1315 audit prompt key must exist"
assert "pendingJudge" in ss, "v1315 pending queue must exist"
assert "judgeRejected" in ss, "v1315 rejected set must exist"
assert "enqueueCandidate" in ss, "v1315 enqueue must exist"
assert "applyJudgeResult" in ss, "v1315 judge apply must exist"
assert "cleanupJunk1315" in ss, "v1315 junk cleanup must exist"
assert "junkCleaned1315" in ss, "v1315 junk flag must exist"
assert '"听人劝吃饱饭"' in ss, "v1315 junk phrase 1 must exist"
assert '"原来听人劝真的能吃饱饭"' in ss, "v1315 junk phrase 2 must exist"
assert 'addEvidence(ctx, "他养宠物"' not in ss, "v1315 local pet shortcut must be gone"
assert 'addEvidence(ctx, "他爱自己做饭"' not in ss, "v1315 local cooking shortcut must be gone"
assert 'addEvidence(ctx, "他爱听抒情慢歌"' not in ss, "v1315 local song shortcut must be gone"
assert "learnFromBehavior" in ss and "enqueueCandidate(ctx, t, source" in ss, "v1315 learn must enqueue"
assert "runSelfLearnJudge" in ns, "v1315 judge runner must exist"
assert "buildJudgePrompt" in ns, "v1315 judge prompt builder must exist"
assert "peekPending(" in ns, "v1315 judge must drain queue"
assert "FeatureFlags.aiEnabled" in ns, "v1315 ai gate must exist"
# ③ 店名走 AI。
assert "enqueueCandidate(" in ns and '"shop"' in ns, "v1315 shop candidate must exist"
assert 'relMap.containsKey("takeout")' in ns, "v1315 takeout hook must exist"
assert "ACTION_SHOP_TITLE_ASK" in ns, "v1315 shop title action must exist"
assert "handleShopTitleAsk" in ns, "v1315 shop title handler must exist"
assert "applyShopTitleVerdict" in ns, "v1315 shop title apply must exist"
assert "noteShopSample" in mr, "v1315 shop sample must exist"
assert "cleanupJunkShopTitles" in mr, "v1315 junk title cleanup must exist"
assert "ACTION_SHOP_TITLE_ASK" in mr, "v1315 MR must send shop title ask"
# ④ 四项走分析、润色走摘要。
assert 'aiChatOnce(\n                            MultiApi.FN_ANALYSIS,' in ns or "MultiApi.FN_ANALYSIS" in ns, "v1315 analysis calls must exist"
assert 'multiBase("analysis"' in ns, "v1315 analysis base must exist"
assert 'multiKey("analysis"' in ns, "v1315 analysis key must exist"
assert 'multiModel("analysis"' in ns, "v1315 analysis model must exist"
assert "morningAskAnalysis" in ns, "v1315 todo analysis ask must exist"
assert "confirmTodosViaAnalysis" in ns, "v1315 todo confirm helper must exist"
assert "rowAskTimed(MultiApi.FN_SUMMARY" in ns, "v1315 polish must use summary channel"
assert 'multiKey("summary"' in ns, "v1315 polish must use summary key"
assert "FN_SUMMARY" in ns, "v1315 summary fn must exist"
# ⑤ 去重清理与全量送检。
assert "runHabitsAudit1315" in ns, "v1315 audit runner must exist"
assert '"habitsAudited1315"' in ns, "v1315 audit flag must exist"
assert "applyAuditDecisions" in ns, "v1315 audit apply must exist"
assert "mergeHabitSuffix" in ns, "v1315 habit suffix merge must exist"
assert "MultiSync prefs" in ms and "merge text=" in ms, "v1315 sync text-merge must exist"
assert "deduped" in xa, "v1315 fav render dedup must exist"
print("V1315 SRC analysis-channel OK")
V1315ANALYSIS_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1315 analysis check failed"; exit 1; }
echo "v1315 analysis assertions OK"
# v1316 记忆统一断言（预览 ji-yi-tong-yi-qian-hou-dui-bi-yu-lan 逐项对）：
# ① 并成一份（自学点直接进记忆本，points 键迁移后删除；喜好页只读
#    记忆本，不再两边拼）；
# ② 不反复（标题不再嵌「（已出现 N 次…）」后缀，次数/日期/周期进元
#    数据；同一条只留一条，后面只更新元数据；重复条目合成一条）；
# ③ 只留八个组（顺序固定：衣、食、住、行、娱乐、待办、人、其他）；
# ④ 旧记忆重分（位置按内容分住/行，习惯/日常按内容分进衣食住行娱
#    乐、分不进的进其他；重分经分析通道 AI 确认一遍，一次性落旗）；
# ⑤ 垃圾标题清理（App 本身归常用APP，前缀「常用APP：」；通知整句
#    不当标题；两句垃圾不回来）；
# ⑥ handleAiInfoCheck 改走分析通道（提示词与门槛不动）。
python3 - <<'V1316UNIFY_EOF'
src = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(src + n, encoding="utf-8").read()
xe = read("XinyuEnh.java")
ss = read("SelfSupplement.java")
ns = read("NotificationService.java")
mr = read("MorningReceiver.java")
xa = read("XinyuEnhActivity.java")
ms = read("MultiSync.java")
ap = read("AiPrompts.java")
# ① 并成一份。
assert "UNIFIED_GROUPS" in xe, "v1316 eight groups must exist"
assert "addMemoryEvidence" in xe, "v1316 memory write path must exist"
assert "mergePointIntoMemory" in xe, "v1316 point merge must exist"
assert "migratePointsToMemory1316" in ss, "v1316 migration must exist"
assert "selfPointsMigrated1316" in ss, "v1316 migration flag must exist"
assert "isMigrated1316" in ss, "v1316 migration check must exist"
assert "clearLearned1316" in xe, "v1316 clear-learned must exist"
assert "fromSelf" in xe, "v1316 fromSelf marker must exist"
assert "listPoints(this)" not in xa, "v1316 fav must not read self points"
assert "favPointsFor1286" in xa, "v1316 fav builder must exist"
assert "unifiedGroupOf" in xa, "v1316 fav must use unified group"
# addEvidence must delegate to memory, not keep its own points store.
assert "XinyuEnh.addMemoryEvidence" in ss, "v1316 addEvidence must write memory"
assert 'hit.put("evidence"' not in ss, "v1316 addEvidence must not keep point evidence"
assert 'hit.put("id", "ssp"' not in ss, "v1316 addEvidence must not mint point ids"
# ② 不反复。
assert "stripCountSuffix" in xe, "v1316 suffix strip must exist"
assert "normTitle" in xe, "v1316 norm title must exist"
assert "stripSuffixes1316" in xe, "v1316 strip+merge must exist"
assert "updateShopMeta" in xe, "v1316 shop meta must exist"
assert "canonicalHabitTitle" in xe, "v1316 habit title canon must exist"
assert '"（已出现 "' not in mr, "v1316 shop habit must not embed suffix"
assert 'String text = prefix\n+ s.optString("label");' in mr, "v1316 shop title must be suffix-free"
assert "intervalDays" in xe, "v1316 buy cycle must survive in meta"
# ③ 八组顺序。
assert '"衣", "食", "住", "行", "娱乐", "待办", "人", "其他"' in xe, "v1316 eight-group order must exist"
# v1318: chips defs gone with the chips row; the eight groups now live
# in the selector's order array and in buildAll1247's order array.
assert 'final String[] order = {"衣", "食", "住", "行",' in xa, "v1318 selector eight-group order must exist"
assert 'String[] order = {"衣", "食", "住", "行", "娱乐",' in xa, "v1316 all-entries order must exist"
# ④ 旧记忆重分。
assert "KEY_UNIFY_RESPLIT" in ap, "v1316 resplit prompt key must exist"
assert "UNIFY_RESPLIT_DEFAULT" in ap, "v1316 resplit default must exist"
assert "runUnifyMigrate1316" in ns, "v1316 migrate trigger must exist"
assert "runUnifyResplit1316" in ns, "v1316 resplit runner must exist"
assert '"unifyResplit1316"' in ns, "v1316 resplit flag must exist"
assert "applyUnifyDecisions" in ns, "v1316 resplit apply must exist"
assert "buildUnifyPrompt" in ns, "v1316 resplit prompt builder must exist"
assert "applyUnifyMeta" in xe, "v1316 resplit meta write must exist"
assert 'MultiApi.FN_ANALYSIS' in ns and 'multiKey("analysis"' in ns, "v1316 resplit must use analysis channel"
# ⑤ 垃圾标题清理。
assert '"常用APP："' in xe, "v1316 常用APP prefix must exist"
assert '"常用APP："' in mr, "v1316 shop 常用APP prefix must exist"
assert '"常用APP："' in ns, "v1316 audit/shop 常用APP prefix must exist"
assert "habitBareName" in xe, "v1316 bare-name helper must exist"
# ⑥ handleAiInfoCheck 走分析通道。
assert "handleAiInfoCheck" in ns, "v1316 info check must exist"
assert 'multiKey("analysis"' in ns, "v1316 info check must use analysis key"
assert 'multiBase("analysis"' in ns, "v1316 info check must use analysis base"
assert 'multiModel("analysis"' in ns, "v1316 info check must use analysis model"
i_info = ns.index("private void handleAiInfoCheck")
assert "FN_ANALYSIS" in ns[i_info:i_info + 6000], "v1316 info check must use analysis channel"
assert '"RowMode fn=analysis"' in ns, "v1316 info check log must say analysis"
assert 'final String decrypt = AiKey.decrypt' not in ns, "v1316 info check must not keep legacy key var"
# 同步：归一化标题合重 + 旧学点并进记忆本。
assert "isMigrated1316(ctx)" in ms, "v1316 sync must check migration"
assert "mergePointIntoMemory(ctx, p)" in ms, "v1316 sync must convert old points"
assert "moveMeta" in xe, "v1316 sync meta move must exist"
assert "normTitle" in ms, "v1316 sync must match by norm title"
print("V1316 SRC unify OK")
V1316UNIFY_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1316 unify check failed"; exit 1; }
echo "v1316 unify assertions OK"
# v1309 source assertions（只加一行语音开口日志）：
# ① AicyDirectTts 有真开口钩子字段（包可见、
#    volatile Runnable），首块 play() 后立刻回调，
#    在 drainTrack/finishPlay 之前，且只在首块建
#    轨分支内、带空判与 try/catch（钩子抛错不许
#    断播放）；
# ② deliverDirect 按条目置位钩子（闭包带 node/
#    len，打 Voice start 行），调完 finally 清掉，
#    且 logPlayReceipt 仍在合成返回后才打（旧行为
#    不动）。
python3 - <<'V1309VOICESTART_EOF'
adt = open("/tmp/bb1373-src/com/chenan/flymebobo/AicyDirectTts.java", encoding="utf-8").read()
va = open("/tmp/bb1373-src/com/chenan/flymebobo/VoiceAnnouncer.java", encoding="utf-8").read()
assert "static volatile Runnable sPlayStartHook;" in adt, "v1309 hook field must exist"
assert "private static volatile Runnable sPlayStartHook;" not in adt, "v1309 hook must be package-visible for VoiceAnnouncer"
i_play = adt.index("track.play();")
i_hook = adt.index("Runnable hook = sPlayStartHook;", i_play)
assert 0 < i_hook - i_play < 800, "v1309 hook must run right after first track.play()"
assert i_hook < adt.index("drainTrack(track,", i_play), "v1309 hook must precede drainTrack"
assert i_hook < adt.index("finishPlay(r, track, am);", i_play), "v1309 hook must precede finishPlay"
i_branch = adt.index("if (track == null) {", 0, i_play)
assert i_branch < i_play < adt.index('r.stage = "play";', i_play), "v1309 hook must be inside the first-chunk branch only"
assert "if (hook != null) {" in adt, "v1309 hook must be null-guarded"
assert "catch (Throwable ignored)" in adt[i_hook:i_hook + 400], "v1309 hook failure must not break playback"
i_synth = va.index("public AicyDirectTts.Result\n                            synth(String token)")
i_set = va.index("AicyDirectTts.sPlayStartHook =", i_synth)
i_call = va.index(".synthesizeAndPlay(", i_set)
i_clear = va.index("AicyDirectTts.sPlayStartHook =\n                                    null;", i_call)
assert i_set < i_call < i_clear, "v1309 hook must be set before synth and cleared after"
assert va.count("AicyDirectTts.sPlayStartHook =") == 2, "v1309 hook must be set only in deliverDirect (set + clear)"
assert '"Voice start"' in va[i_set:i_set + 800], "v1309 hook must log Voice start"
assert "nodeName(" in va[i_set:i_set + 800], "v1309 start line must carry node"
assert ".length()" in va[i_set:i_set + 800], "v1309 start line must carry len"
assert 'log("Voice start"' in va, "v1309 start line must use relayed log()"
assert va.index("logPlayReceipt(fit, rr);") > i_call, "v1309 play receipt must stay after synth returns"
print("V1311 SRC voice-start OK")
V1309VOICESTART_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1309 voice-start check failed"; exit 1; }
echo "v1309 source assertions OK"
# v1304 source assertions（取件码被认成快递——两处都修）：
# ① tryCourier 纯数字单号排除 106 网关号段；
# ② tryCourier 抽取件码（只认取件类关键词），没单号时也能出卡；
# ③ extractCode 凭 pattern 每段放宽到 1–4 位。
python3 - <<'V1304PICKUP_EOF'
s = open("/tmp/bb1373-src/com/chenan/flymebobo/InfoParse.java", encoding="utf-8").read()
b = open("/tmp/bb1373-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
assert "BubbleWindow.extractCode" in s, "v1304 tryCourier must call BubbleWindow.extractCode"
assert "isPickupCodeLabel" in s, "v1304 pickup label guard must exist"
assert "c.code = pickupCode;" in s, "v1304 courier card must fill code"
assert "c.codeLabel = pickupLabel;" in s, "v1304 courier card must fill codeLabel"
assert "(?!106)" in s, "v1304 pure-digit tracking must exclude 106 gateway prefix"
assert "courier:code:" in s, "v1304 no-number courier id must use pickup code"
assert "[0-9]{1,4}(?:-[0-9]{1,4}){1,2}" in b, "v1304 凭 pattern must allow 1-digit groups"
assert "[0-9]{2,4}(?:-[0-9]{2,4}){1,2}" not in b, "v1304 old 凭 pattern must be gone"
print("V1304 SRC pickup-code OK")
V1304PICKUP_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1304 pickup check failed"; exit 1; }
echo "v1304 source assertions OK"
# v1304 source assertions（码/号 AI 校对专线）：
# ① InfoParse 有逐字找回 helper；
# ② BW 有校对发问/回填/纠正 helper 与 kind 白名单，
#    落卡三处（正常/并卡/改期）走校对分支，本地没认
#    出那处仍走 v605，挂起确认那处不动；
# ③ v605 兜底卡加逐字找回门；
# ④ NS 有校对 action/接收/handler；
# ⑤ XposedEntry 有校对结果路由。
python3 - <<'V1304PROOFREAD_EOF'
s = open("/tmp/bb1373-src/com/chenan/flymebobo/InfoParse.java", encoding="utf-8").read()
b = open("/tmp/bb1373-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
n = open("/tmp/bb1373-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
x = open("/tmp/bb1373-src/com/chenan/flymebobo/XposedEntry.java", encoding="utf-8").read()
assert "verbatimContains" in s, "v1304 verbatim helper must exist in InfoParse"
assert "maybeAskAiProofread" in b, "v1304 proofread ask must exist in BubbleWindow"
assert "onInfoProofreadResult" in b, "v1304 proofread result must exist in BubbleWindow"
assert "applyInfoProofread" in b, "v1304 proofread apply must exist in BubbleWindow"
assert "applyCourierCopyFix" in b, "v1304 courier copy fix must exist"
assert "applyTrainOrderFix" in b, "v1304 train order fix must exist"
assert "applyCardNumberFix" in b, "v1304 card number fix must exist"
assert "replaceNumberSegment" in b, "v1304 number segment replace must exist"
assert "isProofreadKind" in b, "v1304 proofread kind guard must exist"
assert "lightProofreadAsked" in b, "v1304 proofread dedup set must exist"
assert "InfoProofread ask key=" in b, "v1304 proofread ask log must exist"
assert "private InfoParse.Card maybeMergePickupCode" in b, "v1304 merge must return the card"
assert "maybeAskAiProofread(d, merged)" in b, "v1304 code path must ask proofread"
assert "maybeAskAiProofread(d, e)" in b, "v1304 merge path must ask proofread"
assert "maybeAskAiProofread(d, tgt)" in b, "v1304 reschedule path must ask proofread"
assert "maybeAskAiProofread(d, ic)" in b, "v1304 land path must ask proofread"
assert "rejected kind=" in b and "(verbatim)" in b, "v1304 v605 verbatim gate must exist"
assert "ACTION_INFO_PROOFREAD_ASK" in n, "v1304 proofread ask action must exist"
assert "ACTION_INFO_PROOFREAD_RESULT" in n, "v1304 proofread result action must exist"
assert "handleInfoProofreadAsk" in n, "v1304 proofread handler must exist"
assert "InfoProofread skip off" in n, "v1304 proofread gate log must exist"
assert "info-proofread" in n, "v1304 proofread thread name must exist"
assert "ACTION_INFO_PROOFREAD_RESULT" in x, "v1304 proofread result must be routed in XposedEntry"
assert "onInfoProofreadResult" in x, "v1304 proofread result must call BW in XposedEntry"
print("V1304 SRC proofread-line OK")
V1304PROOFREAD_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1304 proofread check failed"; exit 1; }
echo "v1304 source assertions OK"

# v1321 source assertions（APP 介绍文字清扫，只删清单
# 判「建议删」的项；「建议留」「拿不准」不动）：
# ① A路 MainActivity：删 142 条/162 处（清单按处计
#    159，差 3 是 A-184 两处与 A-254 三段的计数口径）；
#    A-044 副文案按清单判留（本任务书初版误列，子代理
#    按清单未删——以清单为准）；② B路 XinyuEnh/
#    XinyuPeople：删 32 处（C3 与 v1319 冲突跳过、G组
#    死页跳过）；③ C路其余 16 页：删 13 处；④ 三处顺
#    带修复：LanSyncActivity 标题改「局域网同步与共享」、
#    AppRules「自动收纳进左侧扇子」去「扇子」、
#    PowerStats「借道前无脸唤醒」改「借道前后台唤醒」
#    （无脸 = AicyWakeGate.wakeAicyFaceless 后台拉活）。
# 注意：「借道前无脸唤醒」在 MainActivity 借道体检行
# （setHealthSub）另有一处，那是另一页的动态状态行、
# 不在清单内，本版不动，故不做全仓 absent 断言。
# 同理「面板同步」在 LanSync 等处另有他用，只断言
# LanSyncActivity 标题已改名。
python3 - <<'V1323SRC_EOF'
src = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(src + n, encoding="utf-8").read()
ma = read("MainActivity.java")
xe = read("XinyuEnhActivity.java")
xp = read("XinyuPeopleActivity.java")
# --- A路：已删的 must be gone from MainActivity ---
for s in ["通知气泡 · 保留原通知 · 三入口",
          "收纳 · 安静 · 场景 · 免打扰",
          "皮肤 · 呼吸灯 · 面板 · 卡片",
          "播报出口 · 提醒 · 专项",
          "心语 · 通道组 · 提示词",
          "安全 · 共享 · 耗电 · 版本",
          "现在怎么样", "谁能打扰我",
          "什么时候出声", "它记住了什么",
          "点进去，每项单独一页",
          "它今天干了什么，一眼看完",
          "选免费走免费，选付费走付费",
          "没有待处理通知时，细边也一直显示",
          "处理过的都在", "它记住的事",
          "关掉后通知恢复系统原生样子",
          "开着：普通通知静默收进轻气泡面板",
          "收纳的同时，原通知也留在通知栏",
          "长按通知出菜单，能直接回复",
          "下载进度实时显示",
          "借用 Aicy 遗留免费通道，不涉及收费项目",
          "当前开放状态由上一版的逐项全开承接而来",
          "（规则、场景、声音、提示词与一般开关）",
          "（选皮与面板样式）",
          "（安全区与验证码开关状态、高德 Key 密文）",
          "给每个应用单独定气泡行为",
          "每个应用弹出 / 收纳 / 永不弹",
          "通用 / 节日 / 节气皮肤",
          "总开关与通知怎么露面"]:
    assert s not in ma, "v1321 source: deleted A string still in MainActivity: " + s
# A-044 按清单判留（副文案带数值“第 3 条”），必须还在。
assert "同一人连发 3 条，第 3 条突破排队" in ma, "v1321 source: A-044 subtitle must stay"
# 拿不准/建议留的口径句必须还在。
# v1358: 安全开关取消，「安全」子页副文案「防护总开关」
# 已改成「学习与隐私 · 应用数据库」，本处随之改。
for s in ["想到什么就说什么",
          "每天 07:30 由维护线生成",
          "只发标题与正文；验证码类永不发送",
          "口径：条目永不按时间过期",
          "学习与隐私 · 应用数据库",
          "同一 WiFi 下同步 · 共用配置"]:
    assert s in ma, "v1321 source: kept string missing from MainActivity: " + s
# A-1321 守卫：7 处（buildFeatureCard 正文、buildSubSwitch
# 介绍段、sixPageHead、buildMemEntryRow、buildMemSectionCard、
# wxSrcOptRow1264、buildVoiceTestRow）。
assert ma.count("A-1321") == 7, "v1321 source: A-1321 guards must be 7, got %d" % ma.count("A-1321")
assert "if (feature.body != null && !feature.body.isEmpty())" in ma, "v1321 source: Feature body guard missing"
assert "if (sub.body != null && !sub.body.isEmpty())" in ma, "v1321 source: subSwitch body guard missing"
# --- B路：XinyuEnhActivity ---
for s in ["它记住的，都在这儿",
          "这个筛选下没有条目。",
          "行为 → 记忆点 → 推荐 → 看你的反应",
          "用 root 只读扫描你装的应用的库",
          "现在扫一轮（只扫变过的库）",
          "红线拦下，一律不读",
          "周结只在 App 内展示 · 不上面板 · 不进早报播报",
          "还没有记账。",
          "谁是谁 / 一件事 / 一个习惯",
          "学错改过什么、为什么改"]:
    assert s not in xe, "v1321 source: deleted B string still in XinyuEnhActivity: " + s
for s in ["刚学到的记忆点，",
          "自己发现缺口，归不进的进其他",
          "每周一生成，只在 App 内展示，"]:
    assert s in xe, "v1321 source: kept B string missing from XinyuEnhActivity: " + s
# C1 删了，但同一句在 MainActivity 的 A-195（拿不准）应留——
# 这里只断言 XinyuEnhActivity 内无此句。
assert "它怎么学，你说了算" not in xe, "v1321 source: C1 must be gone from XinyuEnhActivity"
assert "它怎么学，你说了算" in ma, "v1321 source: A-195 same text must stay in MainActivity"
# --- B路：XinyuPeopleActivity ---
for s in ["去得多的排前面", "点得多的排前面",
          "按时间倒序 · 最近的在最上面",
          "这一类还没有记录。"]:
    assert s not in xp, "v1321 source: deleted H string still in XinyuPeopleActivity: " + s
assert "还没有按人记下的" in xp, "v1321 source: H2 must stay"
# --- C路 ---
ai = read("AiTtsVoiceActivity.java")
assert "还没有克隆音色——在下面上传一段自己的声音就能建一个" not in ai, "v1321 source: C3 must be gone"
cs = read("CommonSkinActivity.java")
assert "横滑每组大卡 · 点选即切换" not in cs, "v1321 source: C18 must be gone"
assert "皮肤只是皮肤：通用皮肤不锁任何数值" not in cs, "v1321 source: C19 must be gone"
assert "buildEndLine" not in cs and "buildFootnote" not in cs, "v1321 source: C18/C19 builders must be gone"
la = read("LanSyncActivity.java")
assert "只把本机通知发给对方，不收对方的" not in la, "v1321 source: C34 must be gone"
assert "同步方向设为单向时，只按所选方向传播" not in la, "v1321 source: C45 must be gone"
assert "局域网同步与共享" in la, "v1321 source: LanSync title must be renamed"
assert "面板同步" not in la.replace("局域网面板同步设置页", ""), "v1321 source: old LanSync title must be gone"
ps = read("PowerStatsActivity.java")
assert "直连合成 + 播放" not in ps, "v1321 source: C53 must be gone"
assert "借道前无脸唤醒" not in ps, "v1321 source: old PowerStats term must be gone"
assert "借道前后台唤醒" in ps, "v1321 source: new PowerStats term must be present"
assert "其后续耗电记 Aicy 账" in ps, "v1321 source: C55 must stay"
qr = read("QuietRulesActivity.java")
assert "原来这一行的「平时」档在静默规则卡首" not in qr, "v1321 source: C66 must be gone"
assert "游戏、影视、免打扰，三个模式都在这张卡里" not in qr, "v1321 source: C67 must be gone"
assert "判定顺序：先看应用名单" not in qr, "v1321 source: C78 must be gone"
assert "buildFoot" not in qr, "v1321 source: C78 builder must be gone"
se = read("SceneExceptionsActivity.java")
assert "横屏打游戏、看视频时，通知先排队、退出场景再补弹" not in se, "v1321 source: C82 first half must be gone"
assert "来电一直照常。微信、QQ 默认突破。" in se, "v1321 source: C83 must stay"
ts = read("TempSilenceActivity.java")
assert "开启后普通通知先排队、不弹气泡" not in ts, "v1321 source: C90 must be gone"
assert "explainCard" not in ts, "v1321 source: C90 card must be gone"
ar = read("AppRulesActivity.java")
assert "自动收纳进左侧扇子" not in ar, "v1321 source: old AppRules wording must be gone"
assert "自动收纳进左侧" in ar, "v1321 source: new AppRules wording must be present"
# 死页不动：MemoryActivity 仍在且 G 组原文仍在。
mm = read("MemoryActivity.java")
assert "它从你的通知、日常使用里慢慢记住的" in mm, "v1321 source: G2 must stay (dead page untouched)"
# 心语二级页不动：开口时机/素材与联网/反馈学习原文仍在。
assert "开口时机" in xe or "素材与联网" in xe, "v1321 source: XinyuEnh heart sub-pages must stay"
print("V1323 SRC text-sweep OK")
V1323SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1321 source check failed"; exit 1; }
echo "v1321 source assertions OK"

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# src-stubs: @hide API compile-time stubs, symbols only, never packaged.
# NOTE (modular step): the shade subpackage is listed explicitly —
# the historical line only globbed the top-level package.
rm -rf /tmp/bb1373-classes /tmp/bb1373-dex /tmp/bb1373-stubs /tmp/bb1373-driver-classes /tmp/bb1373-driver-dex && mkdir -p /tmp/bb1373-classes /tmp/bb1373-dex /tmp/bb1373-stubs /tmp/bb1373-driver-classes /tmp/bb1373-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1373-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-modular/src-stubs/android/view/*.java
# v1248: javac 失败即停（本脚本无 set -e，v1248
# 首轮曾因 NotificationService.java 一个未声明
# 变量导致 javac 报错、脚本照常往下走，产出缺
# NotificationService 的坏包；是 dex 检查拦住
# 的。从此主编译与驱动编译都加出口守卫）。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1373-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1373-classes $SRC/com/chenan/flymebobo/*.java $SRC/com/chenan/flymebobo/shade/*.java \
  || { echo "ASSERT FAIL: javac failed (main sources)"; exit 1; }
echo "javac main OK"

# 1b. Driver classes (StreamDriver + CallDriver), compiled and dexed
# separately into assets/stream_driver.bin, same as the historical line.
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1373-driver-classes \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/CallDriver.java \
  || { echo "ASSERT FAIL: javac failed (driver sources)"; exit 1; }
echo "javac driver OK"
cd /tmp/bb1373-driver-classes && $JDK/bin/jar --create --file /tmp/bb1373-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1373-driver-dex /tmp/bb1373-driver.jar

# 2. Dex (r8 8.5.35 D8, same as the historical line).
cd /tmp/bb1373-classes && $JDK/bin/jar --create --file /tmp/bb1373-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1373-dex /tmp/bb1373-classes.jar

# 2b. Temp apktool copy: version bump in the COPY only.
rm -rf /tmp/bb1373-apktool && cp -r $APKTOOL_DIR /tmp/bb1373-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.6.7/' -e 's/versionCode: 538/versionCode: 1373/' /tmp/bb1373-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1373-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1373-apktool

# 3. Resources (apktool must use --use-aapt2).
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1373-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1373-base.apk")
zo = zipfile.ZipFile("/tmp/bb1373-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1373-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1373-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1373-unsigned.apk /tmp/bb1373-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1373-signed.apk /tmp/bb1373-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1373-signed.apk
cp /tmp/bb1373-signed.apk "$OUT"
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
src = open("/tmp/bb1373-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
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
# 6c. Absence scan: no Back4app / LiveQuery / cloud-sync
# strings may appear ANYWHERE in the package (any
# entry, UTF-8 or UTF-16LE forms). v1313 removed the
# whole network sync (v1315 keeps it removed): there
# are no keys to decode and nothing to scan for
# plaintext — assert the strings themselves are gone.
python3 - "$OUT" <<'B4ABSENT_EOF'
import sys, zipfile
needles = []
for t in ["back4app", "Back4app", "parseapi", "b4a.io",
          "LiveQuery", "FlymeSync", "msync:v1:"]:
    needles.append(t.encode("utf-8"))
    needles.append(t.encode("utf-16-le"))
hits = []
z = zipfile.ZipFile(sys.argv[1])
for name in z.namelist():
    data = z.read(name)
    for n in needles:
        if n in data:
            hits.append((name, n))
print("NETSYNC ABSENCE SCAN: entries=%d hits=%d" % (len(z.namelist()), len(hits)))
assert not hits, "network-sync strings found in package: %s" % hits[:5]
B4ABSENT_EOF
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
          "\u5173\u95ed\u53bb\u91cd\uff08\u6d4b\u8bd5\uff09",
          # v1271: 问答卡打开 App（测试）组名（测试版
          # 才有，正式版整组摘掉——release 味须不在）。
          "\u95ee\u7b54\u5361\u6253\u5f00 App\uff08\u6d4b\u8bd5\uff09"]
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
           "(?<!\\d)(?!106)(\\d{12,18})(?!\\d)",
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
           "\u6807\u7b7e\u957f\u4ec0\u4e48\u6837",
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
           
           
           
           
           
           
           # v1280: 6 条简报新默认全文均超 128 字，单字节针够不着（同 v1254 其余 4 条的旧例：只靠简报键＋提示词页标题锚定）；新口径短锚改走 §31 的 plain 子串查（needle 带长度前缀＋尾零，只命中整条入口）。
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
# NOTE 9 (v1323): 文本清扫删掉的介绍文字，旧 present 锚点
# 随之撤掉（v1257/v1258 present 表各 5/1 处）：A-284
# 「给通知贴什么标签」、A-131「进场景后心语药丸不闪，
# 开着更安静」、A-084「昨日回顾、消息提醒都在这一张
# 卡里」、A-108「普通通知念多细…」、A-169 搜索路径
# 「按当前场景主动开口 · 出声开关」、A-136「联网新鲜
# 事开关 / 面板问答卡」。新断言见本脚本末尾 v1323 块。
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
src = open("/tmp/bb1373-src/com/chenan/flymebobo/XinyuEnhActivity.java", encoding="utf-8").read()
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
src = open("/tmp/bb1373-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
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
xe = open("/tmp/bb1373-src/com/chenan/flymebobo/XinyuEnh.java", encoding="utf-8").read()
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
src = open("/tmp/bb1373-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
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
rdf = open("/tmp/bb1373-src/com/chenan/flymebobo/RestDayFile.java", encoding="utf-8").read()
for frag in ["flymebobo_restday",
             "public static TreeSet<String> restDays(",
             "public static TreeSet<String> workDays(",
             "public static void addRestDay(",
             "public static void addWorkDay(",
             "public static void removeRestDay(",
             "public static void removeWorkDay("]:
    assert frag in rdf, "v1261 source: missing in RestDayFile: " + frag
    print("V1261 SRC present=RestDayFile:%s OK" % frag)
xe = open("/tmp/bb1373-src/com/chenan/flymebobo/XinyuEnhActivity.java", encoding="utf-8").read()
for frag in ['"restday".equals(mode)',
             "buildRestDay()",
             "buildRestDayGroup(",
             "pickRestDay(",
             "DatePickerDialog"]:
    assert frag in xe, "v1261 source: missing in XinyuEnhActivity: " + frag
    print("V1261 SRC present=XinyuEnhActivity:%s OK" % frag)
ma = open("/tmp/bb1373-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
for frag in ['buildMemEntryRow("休息日",',
             '"restday",',
             'addSearch("休息日",',
             "ACTIVITY_RECOGNITION"]:
    assert frag in ma, "v1261 source: missing in MainActivity: " + frag
    print("V1261 SRC present=MainActivity:%s OK" % frag)
man = open("/tmp/bb1373-apktool/AndroidManifest.xml", encoding="utf-8").read()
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
mr = open("/tmp/bb1373-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
ns = open("/tmp/bb1373-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
bw = open("/tmp/bb1373-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
xe = open("/tmp/bb1373-src/com/chenan/flymebobo/XposedEntry.java", encoding="utf-8").read()
ma = open("/tmp/bb1373-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
xa = open("/tmp/bb1373-src/com/chenan/flymebobo/XinyuEnhActivity.java", encoding="utf-8").read()
xenh = open("/tmp/bb1373-src/com/chenan/flymebobo/XinyuEnh.java", encoding="utf-8").read()
ap = open("/tmp/bb1373-src/com/chenan/flymebobo/AiPrompts.java", encoding="utf-8").read()
bf = open("/tmp/bb1373-src/com/chenan/flymebobo/BedtimeFile.java", encoding="utf-8").read()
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
mr = open("/tmp/bb1373-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
xenh = open("/tmp/bb1373-src/com/chenan/flymebobo/XinyuEnh.java", encoding="utf-8").read()
xa = open("/tmp/bb1373-src/com/chenan/flymebobo/XinyuEnhActivity.java", encoding="utf-8").read()
ma = open("/tmp/bb1373-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
qf = open("/tmp/bb1373-src/com/chenan/flymebobo/QuietHoursFile.java", encoding="utf-8").read()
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
ma = open("/tmp/bb1373-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
mr = open("/tmp/bb1373-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
ns = open("/tmp/bb1373-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
wmf = open("/tmp/bb1373-src/com/chenan/flymebobo/WxMorningFile.java", encoding="utf-8").read()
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
ma = open("/tmp/bb1373-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
mr = open("/tmp/bb1373-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
ns = open("/tmp/bb1373-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
bw = open("/tmp/bb1373-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
ss = open("/tmp/bb1373-src/com/chenan/flymebobo/SettingsStore.java", encoding="utf-8").read()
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
# v1323: A-120「你的彩云 Key，彩云优先 · 高德兜底」已删，
# 自用味 present-sub 断言随之撤掉（行标题「自用（彩云）」
# 还在，见上 present 表；发布味 absent 断言仍成立）。
if flavor != "selfuse":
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
ma = open("/tmp/bb1373-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
mr = open("/tmp/bb1373-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
bw = open("/tmp/bb1373-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
wd = open("/tmp/bb1373-src/com/chenan/flymebobo/WxDualFile.java", encoding="utf-8").read()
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
mr = open("/tmp/bb1373-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
ma = open("/tmp/bb1373-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
bw = open("/tmp/bb1373-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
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
             # v1358: 「风险告知里不提彩」锚点随安全开关整件取消而
             # 撤掉——它守的是安全区「配置共享」项的风险告知（自用
             # 味提「连同彩云、高德钥匙」，发布味不提彩），那份告
             # 知随安全区一起摘了；发布味 dex 零彩云的硬约束仍由
             # 18d 守着。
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
# v1323: A-120「你的彩云 Key，彩云优先 · 高德兜底」
# 已删，计数 12 → 11。v1358: 安全区「配置共享」项
# 的风险告知随安全开关整件取消而摘掉，那份告知里
# 的「连同彩云、高德钥匙」字面量随之消失，计数
# 11 → 10。
import re
lits = []
for fname, src in [("MainActivity", ma), ("MorningReceiver", mr),
                   ("BubbleWindow", bw)]:
    for m in re.finditer(r'"[^"\n]*彩云[^"\n]*"', src):
        lits.append((fname, src[:m.start()].count("\n") + 1, m.group(0)[:18]))
assert len(lits) == 10, "v1267 source: expected exactly 10 彩云 literals, got %d: %s" % (len(lits), lits)
print("V1267 SRC 彩云-literal-count=10 OK")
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
mr = open("/tmp/bb1373-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
ns = open("/tmp/bb1373-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
bw = open("/tmp/bb1373-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
ir = open("/tmp/bb1373-src/com/chenan/flymebobo/InfoRemindReceiver.java", encoding="utf-8").read()
ap = open("/tmp/bb1373-src/com/chenan/flymebobo/AiPrompts.java", encoding="utf-8").read()
xc = open("/tmp/bb1373-src/com/chenan/flymebobo/XinyuCls.java", encoding="utf-8").read()
ff = open("/tmp/bb1373-src/com/chenan/flymebobo/FeatureFlags.java", encoding="utf-8").read()
xe = open("/tmp/bb1373-src/com/chenan/flymebobo/XposedEntry.java", encoding="utf-8").read()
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
# 20. v1269 回归 checks: v1269 的修法须仍成立
# （AI 打标去置信度门＋本地机制不动＋B 取消零
# 改动＋tmp 写腿撤＋高德 no-key 自报与解密空串
# 掉种子＋GPS 30 秒＋catalog 重读）＋dex 级（新
# 日志串在、旧串不在）；v1270 把 conf 日志换成
# rel 日志，相应断言随之改。
python3 - <<'V1269SRC_EOF'
ns = open("/tmp/bb1373-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
ss = open("/tmp/bb1373-src/com/chenan/flymebobo/SettingsStore.java", encoding="utf-8").read()
mr = open("/tmp/bb1373-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
ab = open("/tmp/bb1373-src/com/chenan/flymebobo/AicyBorrow.java", encoding="utf-8").read()
lt = open("/tmp/bb1373-src/com/chenan/flymebobo/LearnedTags.java", encoding="utf-8").read()
ma = open("/tmp/bb1373-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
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
# v1270: conf 日志已换成 rel 日志（可信度仍只归本地）。
assert "Light ai tags conf=" not in ns, \
    "v1270 source: old conf log still in NotificationService"
print("V1269 SRC absent=NS:conf-log OK")
assert "Light ai tags rel=" in ns, \
    "v1270 source: new rel log missing from NotificationService"
print("V1269 SRC present=NS:rel-log OK")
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
for s in ["Light ai tags rel=",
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
# 21. v1270 checks: 源码级（打标按相关度＋重要
# 度读内容＋本地 95 门不动）＋dex 级（rel 串在、
# 旧 conf 串不在）。
python3 - <<'V1270SRC_EOF'
ns = open("/tmp/bb1373-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
bw = open("/tmp/bb1373-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
lt = open("/tmp/bb1373-src/com/chenan/flymebobo/LearnedTags.java", encoding="utf-8").read()
# 21a. 提示词：每枚标签带 rel，相关度大于 80 才列出；conf 句已撤。
assert '\\"rel\\":0到100的整数' in ns, \
    "v1270 source: rel format missing from NS prompt"
print("V1270 SRC present=NS:prompt-rel-format OK")
assert "只列出相关度大于 80 的" in ns, \
    "v1270 source: rel>80 rule missing from NS prompt"
print("V1270 SRC present=NS:prompt-rel80 OK")
assert "conf 是你对这组标签的" not in ns, \
    "v1270 source: old conf sentence still in NS prompt"
print("V1270 SRC absent=NS:prompt-conf OK")
# 21b. 解析端：rel>80 过滤，缺 rel 按 100。
assert "rel <= 80" in ns, \
    "v1270 source: rel>80 filter missing from NS parse"
print("V1270 SRC present=NS:parse-rel80 OK")
assert 'o.optInt("rel", 100)' in ns, \
    "v1270 source: missing rel defaults to 100"
print("V1270 SRC present=NS:parse-rel-default OK")
# 21c. 发送方全量：tagsBlob 不再过滤本地已命中；合并表与助手在。
assert "if (!lightLocalTagKeys.contains(d.key))" not in bw, \
    "v1270 source: tagsBlob still filters local hits"
print("V1270 SRC absent=BW:tagsBlob-local-filter OK")
assert "lightTagRel" in bw, \
    "v1270 source: tag rel merge table missing"
print("V1270 SRC present=BW:tag-rel-table OK")
assert "putAiTags" in bw and "putLocalTags" in bw, \
    "v1270 source: tag merge helpers missing"
print("V1270 SRC present=BW:tag-merge-helpers OK")
# 21d. 重要度读内容：IMP_IMPORTANT_TAGS 已撤（只剩注释里一处说明），
# 两处判定改读内容。
assert bw.count("IMP_IMPORTANT_TAGS") == 1, \
    "v1270 source: IMP_IMPORTANT_TAGS still in code (expect 1 comment mention)"
print("V1270 SRC absent=BW:imp-important-tags-field OK")
assert "impContentImportant" in bw, \
    "v1270 source: content importance helper missing"
print("V1270 SRC present=BW:imp-content-helper OK")
assert "IMP_CONTENT_RISK" in bw and "IMP_CONTENT_HEALTH" in bw, \
    "v1270 source: content signal keywords missing"
print("V1270 SRC present=BW:imp-content-keywords OK")
# 21e. 本地 95 门不动。
assert "CONFIRM_MIN = 2" in lt, \
    "v1270 source: LearnedTags CONFIRM_MIN changed"
print("V1270 SRC present=LearnedTags:CONFIRM_MIN-untouched OK")
assert "ACC_GATE = 0.95" in lt, \
    "v1270 source: LearnedTags ACC_GATE changed"
print("V1270 SRC present=LearnedTags:ACC_GATE-untouched OK")
assert "v1270" not in lt, \
    "v1270 source: LearnedTags must be untouched"
print("V1270 SRC absent=LearnedTags:v1270 OK")
V1270SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1270 source check failed"; exit 1; }
python3 - "$OUT" "$FLAVOR" <<'V1270_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
flavor = sys.argv[2]
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
for s in ["Light ai tags rel=",
          "只列出相关度大于 80 的"]:
    assert s.encode("utf-8") in dex, \
        "v1270 dex must contain: " + s
    print("V1270 CHECK present=%s OK" % s)
assert b"Light ai tags conf=" not in dex, \
    "v1270 dex must NOT contain old conf log"
print("V1270 CHECK absent=conf-log OK")
V1270_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1270 dex string check failed"; exit 1; }
# 22. v1271 checks: 源码级（推荐动作卡＋诊断组）。
python3 - <<'V1271SRC_EOF'
import sys
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
ns = read("NotificationService.java")
mr = read("MorningReceiver.java")
bw = read("BubbleWindow.java")
ma = read("MainActivity.java")
ra = read("RecognizeActivity.java")
import os
assert os.path.exists(base + "RecoCard.java"), \
    "v1271 source: RecoCard.java missing"
print("V1271 SRC present=RecoCard.java OK")
for s, where in [
        ("ACTION_RECO_PLAY", ns),
        ("armRecoPlay", ns),
        ("maybeOfferRecoCard", ns),
        ("lastMusicPkg", ns),
        ("ACTION_RECO_ACTION", mr),
        ("ACTION_RECO_TEST", mr),
        ("EXTRA_RECO_NAME", mr),
        ("recoAction", mr),
        ("recoTest", mr),
        ("buildRecoCard", bw),
        ("recoCardCandidate", bw),
        ("recoCardAnswer", bw),
        ("buildRecoTestRow", ma),
        ("setRecoTestFoldExpanded", ma),
        ("sendRecoTest", ma),
        ("saveFromShare", ra)]:
    assert s in where, \
        "v1271 source: %s missing" % s
    print("V1271 SRC present=%s OK" % s)
# 诊断组搜索注册须进 RELEASE_FLAVOR 守卫（v1267 教训）。
assert "if (!FeatureFlags.RELEASE_FLAVOR) {" in ma, \
    "v1271 source: flavor guard missing in MainActivity"
print("V1271 SRC present=MA:flavor-guard OK")
# 搜深链原样在 RecoCard（v1304：美团外卖那条已拿掉——
# 他手机上两次 ActivityNotFoundException，证实打不
# 开；深链靠自动检测学，不再写死。只剩美团/淘宝两条）。
rc = read("RecoCard.java")
for s in ["imeituan://www.meituan.com/search?q=",
          "taobao://s.taobao.com/search?q="]:
    assert s in rc, "v1271 source: scheme missing: " + s
    print("V1271 SRC present=RecoCard:scheme OK")
assert "meituanwaimai://waimai.meituan.com/search?query=" not in rc, \
    "v1304 source: dead waimai search uri must be gone from RecoCard"
print("V1271 SRC absent=RecoCard:dead-waimai-scheme OK")
V1271SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1271 source check failed"; exit 1; }
python3 - "$OUT" "$FLAVOR" <<'V1271_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
flavor = sys.argv[2]
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
for s in ["\u95ee\u7b54\u5361\u6253\u5f00 App\uff08\u6d4b\u8bd5\uff09",
          "RecoCard",
          "imeituan://www.meituan.com/search?q=",
          "taobao://s.taobao.com/search?q="]:
    # v1292: “记忆里有这家的链接”那档说明行已按 wei
    # 2026-12-16 定整段删掉，不再断言它在 dex 里（见 §37）。
    # v1292 fix: 问答卡打开 App（测试）是测试行标题，release
    # 味须不在 dex 里（与第 7 步 flavor title check 口径一致），
    # selfuse 味须在；其余三串两味都须在。
    if s == "\u95ee\u7b54\u5361\u6253\u5f00 App\uff08\u6d4b\u8bd5\uff09":
        if flavor == "release":
            assert s.encode("utf-8") not in dex, \
                "v1271 dex must NOT contain (release): " + s
            print("V1271 CHECK absent(release)=%s OK" % s)
        else:
            assert s.encode("utf-8") in dex, \
                "v1271 dex must contain (selfuse): " + s
            print("V1271 CHECK present(selfuse)=%s OK" % s)
    else:
        assert s.encode("utf-8") in dex, \
            "v1271 dex must contain: " + s
        print("V1271 CHECK present=%s OK" % s)
V1271_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1271 dex string check failed"; exit 1; }
# 23. v1273 checks（v1282 改写）：v1273 的直插口
# 已撤——诊断测试不再 offerTest 直插、不再回
# 「已上卡」。源码级（直插方法与上卡结果串全
# 撤干净＋测试卡标记与看门狗撤除仍成立）＋dex 级。
python3 - <<'V1273SRC_EOF'
import sys
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
ns = read("NotificationService.java")
mr = read("MorningReceiver.java")
rc = read("RecoCard.java")
bw = read("BubbleWindow.java")
ma = read("MainActivity.java")
# 23a. 直插口与上卡结果串必须全撤（代码＋注释
# 里都不许再有可执行的直插调用与上卡回报）。
for s, where in [
        ("RecoCard.offerTest", mr),
        ("RecoCard.offerTest", rc),
        ("public static void offerTest", rc),
        ("lastTestId", rc),
        ("已上卡", mr),
        ("已上卡", rc),
        ("已上卡", ma)]:
    assert s not in where, \
        "v1273-removed source: %s should be gone" % s
    print("V1273 SRC absent=%s OK" % s)
# 23b. 测试卡标记留着——v1282 的真路卡仍带
# reco-test- 前缀，只为面板侧认手动测试卡
# （安静时段不拦显示）；进队改走正常 offer()。
for s, where in [
        ("TEST_ID_PREFIX", rc),
        ("reco-test-", rc),
        ("isTestCard", rc),
        ("isTestCard", bw),
        ("containsId", rc)]:
    assert s in where, \
        "v1273 source: %s missing" % s
    print("V1273 SRC present=%s OK" % s)
# v1272 看门狗与 NS 重续必须已撤干净。
for s, where in [
        ("ACTION_RECO_TEST_TIMEOUT", mr),
        ("RECO_TEST_TIMEOUT_REQ", mr),
        ("armRecoTestWatchdog", mr),
        ("recoTestTimeout", mr),
        ("resumeRecoPlay", ns),
        ("recoPlayTestTag", ns)]:
    assert s not in where, \
        "v1273 source: %s should be gone" % s
    print("V1273 SRC absent=%s OK" % s)
V1273SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1273 source check failed"; exit 1; }
python3 - "$OUT" "$FLAVOR" <<'V1273_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
flavor = sys.argv[2]
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
for s in ["reco-test-"]:
    assert s.encode("utf-8") in dex, \
        "v1273 dex must contain: " + s
    print("V1273 CHECK present=%s OK" % s)
for s in ["\u5df2\u4e0a\u5361",
          "RecoCard offerTest kind=",
          "com.chenan.flymebobo.RECO_TEST_TIMEOUT",
          "RecoTest watchdog armed",
          "RecoPlay resumed"]:
    assert s.encode("utf-8") not in dex, \
        "v1273 dex must not contain: " + s
    print("V1273 CHECK absent=%s OK" % s)
V1273_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1273 dex string check failed"; exit 1; }
# 24. v1274 回归 checks: v1274 的修法须仍成立
# （诊断测试显式广播＋Manifest 补 RECO_TEST＋
# 点下去日志）＋dex 级。本版只加 v1277，不动它。
python3 - <<'V1274SRC_EOF'
import sys
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
ma = read("MainActivity.java")
# 24a. sendRecoTest 须是显式广播（照 panelAskAnswer
# / recoCardAnswer 的写法），点下去须记一行日志。
assert "it.setClassName(\"com.chenan.flymebobo\"," in ma, \
    "v1274 source: sendRecoTest missing setClassName"
print("V1274 SRC present=MA:sendRecoTest-setClassName OK")
assert "\".MorningReceiver\");" in ma, \
    "v1274 source: sendRecoTest missing MorningReceiver class"
print("V1274 SRC present=MA:sendRecoTest-MR-class OK")
assert "RecoTest tap kind=" in ma, \
    "v1274 source: sendRecoTest tap log missing"
print("V1274 SRC present=MA:sendRecoTest-tap-log OK")
# 24b. MainActivity 侧 sendRecoTest 不动（action /
# kind / testTag 三处 extra 原样；MR 侧 recoTest
# 本体 v1282 改走真路，见 §33）。
assert "MorningReceiver.ACTION_RECO_TEST);" in ma, \
    "v1274 source: sendRecoTest action changed"
print("V1274 SRC present=MA:sendRecoTest-action-kept OK")
assert "it.putExtra(\"kind\", kind);" in ma, \
    "v1274 source: sendRecoTest kind extra changed"
print("V1274 SRC present=MA:sendRecoTest-kind-extra OK")
assert "it.putExtra(\"testTag\", tag);" in ma, \
    "v1274 source: sendRecoTest testTag extra changed"
print("V1274 SRC present=MA:sendRecoTest-testTag-extra OK")
# 24c. Manifest 里 MorningReceiver 须声明 RECO_TEST。
man = open("/tmp/bb1373-apktool/AndroidManifest.xml", encoding="utf-8").read()
assert "com.chenan.flymebobo.RECO_TEST" in man, \
    "v1274 source: manifest missing RECO_TEST action"
print("V1274 SRC present=manifest:RECO_TEST-action OK")
V1274SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1274 source check failed"; exit 1; }
python3 - "$OUT" "$FLAVOR" <<'V1274_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
flavor = sys.argv[2]
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
for s in ["RecoTest tap kind=",
          "com.chenan.flymebobo.RECO_TEST"]:
    assert s.encode("utf-8") in dex, \
        "v1274 dex must contain: " + s
    print("V1274 CHECK present=%s OK" % s)
V1274_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1274 dex string check failed"; exit 1; }
# 25. v1275 checks: 源码级（RecoCard 磁盘镜像＋
# BubbleWindow 两行中继日志＋门与形状不动）＋
# dex 级。
python3 - <<'V1275SRC_EOF'
import sys
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
rc = read("RecoCard.java")
bw = read("BubbleWindow.java")
# 25a. 镜像文件在、写在 bumpSeq 里。
# v1276: 原子写（renameTo）不在 RecoCard 里了——
# 改由 SettingsStore.writeTextRobust 内部做
# （tmp+rename / su cp+chmod+mv），见 §26 断言。
for s in ["flymebobo_recocard.json",
          "SettingsStore.DIR_PUBLIC",
          "readMirror", "writeMirror",
          "queueFromPrefs"]:
    assert s in rc, "v1275 source: %s missing from RecoCard" % s
    print("V1275 SRC present=RecoCard:%s OK" % s)
assert "writeMirror(ctx);" in rc, \
    "v1275 source: bumpSeq must call writeMirror"
print("V1275 SRC present=RecoCard:bumpSeq-writeMirror OK")
assert rc.count("writeMirror(ctx);") == 1, \
    "v1275 source: writeMirror must be called exactly once (bumpSeq), got %d" % rc.count("writeMirror(ctx);")
print("V1275 SRC present=RecoCard:writeMirror-once OK")
# 25b. 两行中继日志在，原 FileLog 行保留。
assert "Light pager collect todoask=" in bw, \
    "v1275 source: collect relay log missing"
print("V1275 SRC present=BW:collect-relay OK")
assert "Light pager open todoAsk=" in bw, \
    "v1275 source: open relay log missing"
print("V1275 SRC present=BW:open-relay OK")
assert "kinds.contains(\"todoask\")" in bw, \
    "v1275 source: open relay must read todoAsk from pages, not recompute"
print("V1275 SRC present=BW:relay-from-pages OK")
assert "Light pager pages=" in bw, \
    "v1275 source: original FileLog line gone"
print("V1275 SRC present=BW:filelog-kept OK")
# 25c. 门与形状不动。
assert "FeatureFlags.aiTodayLine" in bw, \
    "v1275 source: aiTodayLine gate gone from recoCardCandidate"
print("V1275 SRC present=BW:aiTodayLine-gate-kept OK")
assert "recoSuppressed" in bw, \
    "v1275 source: recoSuppressed gate gone"
print("V1275 SRC present=BW:recoSuppressed-kept OK")
for s in ["MAX_QUEUE = 3", "TEST_ID_PREFIX",
          "public static Card peek(",
          "findLink", "resolveOpen"]:
    assert s in rc, "v1275 source: %s changed in RecoCard" % s
    print("V1275 SRC present=RecoCard:%s-kept OK" % s)
V1275SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1275 source check failed"; exit 1; }
python3 - "$OUT" "$FLAVOR" <<'V1275_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
flavor = sys.argv[2]
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
for s in ["flymebobo_recocard.json",
          "Light pager open todoAsk=",
          "Light pager collect todoask=",
          "Light pager pages="]:
    assert s.encode("utf-8") in dex, \
        "v1275 dex must contain: " + s
    print("V1275 CHECK present=%s OK" % s)
V1275_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1275 dex string check failed"; exit 1; }
# 26. v1276 checks: 源码级（镜像读写走稳健助手＋
# 原因日志一行打全＋门与形状不动）＋dex 级。
python3 - <<'V1276SRC_EOF'
import sys
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
rc = read("RecoCard.java")
bw = read("BubbleWindow.java")
# 26a. 镜像读写走稳健助手，裸 IO 清掉。
for s in ["SettingsStore.writeTextRobust",
          "SettingsStore.readTextRobust",
          "MIRROR_WRITER",
          "newSingleThreadExecutor",
          "RecoCard mirror write fail",
          "public static String diagQueue("]:
    assert s in rc, "v1276 source: %s missing from RecoCard" % s
    print("V1276 SRC present=RecoCard:%s OK" % s)
assert "new FileOutputStream" not in rc, \
    "v1276 source: bare FileOutputStream still in RecoCard"
print("V1276 SRC absent=RecoCard:bare-FileOutputStream OK")
assert "new FileInputStream" not in rc, \
    "v1276 source: bare FileInputStream still in RecoCard"
print("V1276 SRC absent=RecoCard:bare-FileInputStream OK")
assert "writeMirror(ctx);" in rc, \
    "v1276 source: bumpSeq must call writeMirror"
print("V1276 SRC present=RecoCard:bumpSeq-writeMirror OK")
assert rc.count("writeMirror(ctx);") == 1, \
    "v1276 source: writeMirror must be called exactly once (bumpSeq), got %d" % rc.count("writeMirror(ctx);")
print("V1276 SRC present=RecoCard:writeMirror-once OK")
# 26b. 原因日志一行打全。
for s in ["why=aiTodayLine:", "tempSil:", "scene:",
          "RecoCard.diagQueue(", "recoCache:", "recoSuppressed:"]:
    assert s in bw, "v1276 source: %s missing from BW reason log" % s
    print("V1276 SRC present=BW:reason-log-%s OK" % s)
assert "Light pager collect todoask=" in bw, \
    "v1276 source: collect relay log gone"
print("V1276 SRC present=BW:collect-relay-kept OK")
assert "Light pager open todoAsk=" in bw, \
    "v1276 source: open relay log gone"
print("V1276 SRC present=BW:open-relay-kept OK")
# 26c. 门与形状不动。
assert "FeatureFlags.aiTodayLine" in bw, \
    "v1276 source: aiTodayLine gate gone from recoCardCandidate"
print("V1276 SRC present=BW:aiTodayLine-gate-kept OK")
assert "SceneStateFile.sceneSuppressed()" in bw, \
    "v1276 source: scene gate gone from recoCardCandidate"
print("V1276 SRC present=BW:scene-gate-kept OK")
assert "TempSilence.suppressionOn(app)" in bw, \
    "v1276 source: temp-silence gate gone from recoCardCandidate"
print("V1276 SRC present=BW:tempSil-gate-kept OK")
for s in ["MAX_QUEUE = 3", "TEST_ID_PREFIX",
          "public static Card peek(",
          "findLink", "resolveOpen",
          "public static long queueSeq("]:
    assert s in rc, "v1276 source: %s changed in RecoCard" % s
    print("V1276 SRC present=RecoCard:%s-kept OK" % s)
V1276SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1276 source check failed"; exit 1; }
python3 - "$OUT" "$FLAVOR" <<'V1276_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
flavor = sys.argv[2]
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
for s in ["flymebobo_recocard.json",
          "why=aiTodayLine:",
          "mirror:ex=",
          "RecoCard mirror write fail",
          "Light pager collect todoask="]:
    assert s.encode("utf-8") in dex, \
        "v1276 dex must contain: " + s
    print("V1276 CHECK present=%s OK" % s)
V1276_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1276 dex string check failed"; exit 1; }
# 27. v1277 checks: 源码级（透明度 chipBg＋导出
# 接收器转发＋播放链逐段日志）＋dex 级＋包内
# Manifest 确认新接收器已登记。
python3 - <<'V1277SRC_EOF'
import sys
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
par = read("PanelActionReceiver.java")
mr = read("MorningReceiver.java")
bw = read("BubbleWindow.java")
ns = read("NotificationService.java")
man = open("/tmp/bb1373-apktool/AndroidManifest.xml",
           encoding="utf-8").read()
# 27a. 新接收器：只接两档、转调分发、收到即记日志。
for s in ["MorningReceiver",
          ".handlePanelAction(ctx, intent)",
          "PanelAction recv action=",
          "PanelAction unhandled action="]:
    assert s in par, "v1277 source: %s missing from PanelActionReceiver" % s
    print("V1277 SRC present=PanelActionReceiver:%s OK" % s)
# 27b. 分发共用一条：onReceive 与新接收器都走它。
# v1281：play 分支的条件前台拉起（launchAppPkg(ctx,
# pkg)＋if (!panelDid)）已按 wei 07:09「能不能改成
# 后台，不前台启动」撤掉（放歌改走 NS 侧后台播放键，
# 见 §32d）；handlePanelAction 与 launched= 日志口
# 径保留，launched 恒为 false。
for s in ["public static boolean handlePanelAction(Context ctx,",
          "launched=",
          "PanelAsk.answer(ctx, c,"]:
    assert s in mr, "v1277 source: %s missing from MorningReceiver" % s
    print("V1277 SRC present=MorningReceiver:%s OK" % s)
assert "handlePanelAction(ctx, intent)" in mr, \
    "v1277 source: onReceive must route through handlePanelAction"
print("V1277 SRC present=MorningReceiver:onReceive-route OK")
# 27c. 面板四处按钮改指新接收器；v1278 把 TODO_ACTION
# 两处发送方也接进来了（wei 06:11 定），MorningReceiver
# 不再被面板指。§28 另有 v1278 专查。
assert bw.count('".PanelActionReceiver"') == 4, \
    "v1277/v1278 source: panel must point at PanelActionReceiver four times, got %d" % bw.count('".PanelActionReceiver"')
print("V1277 SRC present=BW:PanelActionReceiver-x4 OK")
assert bw.count('".MorningReceiver"') == 0, \
    "v1277/v1278 source: no panel send may still point at MorningReceiver, got %d" % bw.count('".MorningReceiver"')
print("V1277 SRC present=BW:MorningReceiver-x0 OK")
# 27d. 透明度：todoask 页内 chipBg 走标准半透明，
# 天气背景分支走 argb(38)，实色清掉。
start = bw.index("private View buildPagerTodoAskPage()")
end = bw.index("private View buildPagerTodoRow(int chipBg)", start)
todoask = bw[start:end]
for s in ["todayWxBgActive",
          "Color.argb(38, 255, 255, 255)",
          "Color.argb(14, 0, 0, 0)",
          "Color.argb(24, 255, 255, 255)"]:
    assert s in todoask, "v1277 source: %s missing from buildPagerTodoAskPage" % s
    print("V1277 SRC present=BW:todoask-chipBg-%s OK" % s)
for s in ["Color.rgb(241, 245, 249)",
          "Color.rgb(30, 41, 59)"]:
    assert s not in todoask, "v1277 source: solid chipBg still in buildPagerTodoAskPage: " + s
    print("V1277 SRC absent=BW:todoask-solid-%s OK" % s)
# 27e. 播放链逐段日志在 NS 侧；armed / timeout /
# report（只记 FileLog）不动。
for s in ["RecoPlay recv pkg=",
          "RecoPlay wait controller=",
          "recoPlayWaitLogged",
          "RecoPlay armed pkg=",
          "RecoPlay timeout",
          "reportRecoPlayResult"]:
    assert s in ns, "v1277 source: %s missing from NotificationService" % s
    print("V1277 SRC present=NS:%s OK" % s)
# 27f. Manifest：新接收器导出、只列两档；MR 仍不导出。
assert 'android:exported="true" android:name=".PanelActionReceiver"' in man, \
    "v1277 source: PanelActionReceiver missing or not exported in manifest"
print("V1277 SRC present=manifest:PanelActionReceiver-exported OK")
for s in ["com.chenan.flymebobo.RECO_ACTION",
          "com.chenan.flymebobo.PANEL_ASK_ACTION"]:
    assert s in man, "v1277 source: %s missing from manifest" % s
    print("V1277 SRC present=manifest:%s OK" % s)
assert 'android:exported="false" android:name=".MorningReceiver"' in man, \
    "v1277 source: MorningReceiver must stay non-exported"
print("V1277 SRC present=manifest:MorningReceiver-still-false OK")
V1277SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1277 source check failed"; exit 1; }
python3 - "$OUT" "$FLAVOR" <<'V1277_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
flavor = sys.argv[2]
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
for s in ["PanelAction recv action=",
          "RecoPlay recv pkg=",
          "RecoPlay wait controller=",
          "launched=",
          "PanelActionReceiver",
          "com.chenan.flymebobo.RECO_ACTION",
          "com.chenan.flymebobo.PANEL_ASK_ACTION"]:
    assert s.encode("utf-8") in dex, \
        "v1277 dex must contain: " + s
    print("V1277 CHECK present=%s OK" % s)
V1277_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1277 dex string check failed"; exit 1; }
# 27g. 包内 Manifest 确认：新接收器确实进了包
# （别只改了源码没进包）。
$BT/aapt2 dump xmltree --file AndroidManifest.xml "$OUT" \
    | grep -q "PanelActionReceiver" \
    || { echo "ASSERT FAIL: PanelActionReceiver not in built manifest"; exit 1; }
echo "V1277 MANIFEST present=PanelActionReceiver OK"
# 28. v1278 checks: 源码级（待办第三档进 PanelActionReceiver
# ＋分发共用 handlePanelAction＋两处发送方改指）＋dex 级
# ＋包内 Manifest 确认第三档已登记。
python3 - <<'V1278SRC_EOF'
import sys
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
par = read("PanelActionReceiver.java")
mr = read("MorningReceiver.java")
bw = read("BubbleWindow.java")
man = open("/tmp/bb1373-apktool/AndroidManifest.xml",
           encoding="utf-8").read()
# 28a. 新接收器日志带 todoId；注释写明三档到此为止。
for s in ["todoId=",
          "intent.getStringExtra(\"todoId\")"]:
    assert s in par, "v1278 source: %s missing from PanelActionReceiver" % s
    print("V1278 SRC present=PanelActionReceiver:%s OK" % s)
# 28b. 分发共用一条：TODO 分支在 handlePanelAction 里
# （done / snooze / reject / confirm 四档＋落账日志），
# onReceive 不再内联——全文件只剩一处 if (ACTION_TODO_ACTION。
assert "if (ACTION_TODO_ACTION.equals(" in mr, \
    "v1278 source: TODO branch missing from MorningReceiver"
print("V1278 SRC present=MorningReceiver:TODO-branch OK")
assert "XinyuPeopleTodo.confirmTodo(ctx, id);" in mr, \
    "v1278 source: confirmTodo missing from MorningReceiver"
print("V1278 SRC present=MorningReceiver:confirmTodo OK")
assert mr.count("if (ACTION_TODO_ACTION.equals(") == 1, \
    "v1278 source: TODO branch must live only in handlePanelAction, got %d" % mr.count("if (ACTION_TODO_ACTION.equals(")
print("V1278 SRC present=MorningReceiver:TODO-single-branch OK")
# 28c. 面板四处发送方全指新接收器；MorningReceiver 零处。
assert bw.count('".PanelActionReceiver"') == 4, \
    "v1278 source: panel must point at PanelActionReceiver four times, got %d" % bw.count('".PanelActionReceiver"')
print("V1278 SRC present=BW:PanelActionReceiver-x4 OK")
assert bw.count('".MorningReceiver"') == 0, \
    "v1278 source: no panel send may still point at MorningReceiver, got %d" % bw.count('".MorningReceiver"')
print("V1278 SRC present=BW:MorningReceiver-x0 OK")
# 28d. Manifest：第三档已登记；MR 仍不导出。
assert "com.chenan.flymebobo.TODO_ACTION" in man, \
    "v1278 source: TODO_ACTION missing from manifest"
print("V1278 SRC present=manifest:TODO_ACTION OK")
assert 'android:exported="false" android:name=".MorningReceiver"' in man, \
    "v1278 source: MorningReceiver must stay non-exported"
print("V1278 SRC present=manifest:MorningReceiver-still-false OK")
V1278SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1278 source check failed"; exit 1; }
python3 - "$OUT" "$FLAVOR" <<'V1278_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
flavor = sys.argv[2]
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
for s in ["com.chenan.flymebobo.TODO_ACTION",
          "todoId=",
          "XinyuTodo action="]:
    assert s.encode("utf-8") in dex, \
        "v1278 dex must contain: " + s
    print("V1278 CHECK present=%s OK" % s)
V1278_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1278 dex string check failed"; exit 1; }
# 28e. 包内 Manifest 确认：第三档确实进了包。
$BT/aapt2 dump xmltree --file AndroidManifest.xml "$OUT" \
    | grep -q "TODO_ACTION" \
    || { echo "ASSERT FAIL: TODO_ACTION not in built manifest" ; exit 1; }
echo "V1278 MANIFEST present=TODO_ACTION OK"
# 29. v1278 直达检查：源码级（面板侧直接发深链/直按
# 播放/拉起 App＋广播只记账兜底＋链接镜像＋play 命令）
# ＋dex 级。
python3 - <<'V1278DIRECTSRC_EOF'
import sys
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
bw = read("BubbleWindow.java")
mr = read("MorningReceiver.java")
rc = read("RecoCard.java")
ns = read("NotificationService.java")
# 29a. 面板侧直达：recoOpenDirect＋三标记。
for s in ["recoOpenDirect",
          "panelOpen",
          "panelPlay",
          "panelLaunched"]:
    assert s in bw, "v1278 direct source: %s missing from BubbleWindow" % s
    print("V1278 DIRECT SRC present=BW:%s OK" % s)
# 29b. 面板发送方仍是四处（直达没另起发送方）。
assert bw.count('".PanelActionReceiver"') == 4, \
    "v1278 direct source: panel senders must stay four, got %d" % bw.count('".PanelActionReceiver"')
print("V1278 DIRECT SRC present=BW:PanelActionReceiver-x4 OK")
# 29c. App 侧认面板标记：play 跳过重复拉起、open 只记账。
for s in ["panelDid",
          "panelOpen"]:
    assert s in mr, "v1278 direct source: %s missing from MorningReceiver" % s
    print("V1278 DIRECT SRC present=MR:%s OK" % s)
assert "RecoCard.pickMusicPkg" in mr, \
    "v1278 direct source: MorningReceiver must use RecoCard.pickMusicPkg"
print("V1278 DIRECT SRC present=MR:RecoCard.pickMusicPkg OK")
# 29d. 链接镜像＋共用的 pickMusicPkg 在 RecoCard。
for s in ["LINK_MIRROR_NAME",
          "readLinkMirror",
          "writeLinkMirror",
          "public static String pickMusicPkg"]:
    assert s in rc, "v1278 direct source: %s missing from RecoCard" % s
    print("V1278 DIRECT SRC present=RecoCard:%s OK" % s)
# 29e. NS 的 play 命令（不用 toggle）。
assert '"play".equals(str)' in ns, \
    "v1278 direct source: play command missing from NotificationService"
print("V1278 DIRECT SRC present=NS:play-command OK")
V1278DIRECTSRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1278 direct source check failed"; exit 1; }
python3 - "$OUT" "$FLAVOR" <<'V1278DIRECT_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
for s in ["RecoCard open direct",
          "RecoCard play direct",
          "panelOpen",
          "panelLaunched",
          "RecoCard link mirror write fail"]:
    assert s.encode("utf-8") in dex, \
        "v1278 direct dex must contain: " + s
    print("V1278 DIRECT CHECK present=%s OK" % s)
V1278DIRECT_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1278 direct dex string check failed"; exit 1; }
# 30. v1279 checks: 源码级（四卡与行程卡同高、类别标题摘掉、
# 字全白）＋ dex 级（类别标题字不在 dex 里）。
python3 - <<'V1279SRC_EOF'
import sys
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
bw = read("BubbleWindow.java")
# 30a. tripCardH 助手存在，取行程卡实测高的中值 120dp。
assert "private int tripCardH()" in bw, \
    "v1279 source: tripCardH missing"
assert "return dp(120);" in bw, \
    "v1279 source: tripCardH must return dp(120)"
print("V1279 SRC present=BW:tripCardH-120 OK")
# 30b. 四张卡都挂最小高度（推荐卡/问答卡/提醒卡/待办行）。
assert bw.count("setMinimumHeight(tripCardH())") == 4, \
    "v1279 source: setMinimumHeight(tripCardH()) must be 4, got %d" % bw.count("setMinimumHeight(tripCardH())")
print("V1279 SRC present=BW:minHeight-x4 OK")
# 30c. 待办行成卡：签名带 chipBg、挂行底色。
assert "private View buildPagerTodoRow(int chipBg)" in bw, \
    "v1279 source: buildPagerTodoRow(int chipBg) missing"
assert "row.setBackground(rowBg)" in bw, \
    "v1279 source: todo row background missing"
print("V1279 SRC present=BW:todoRow-card OK")
# 30d. 字全白（预览最终版 v3）：询问+待办页的 faint
# 不再是灰，改成跟 ink 同值（深色白、浅色深）。
start = bw.index("private View buildPagerTodoAskPage()")
end = bw.index("private View buildPagerTodoRow(int chipBg)", start)
todoask = bw[start:end]
assert "Color.rgb(100, 116, 139)" not in todoask, \
    "v1279 source: grey faint still in buildPagerTodoAskPage"
assert "Color.rgb(148, 163, 184)" not in todoask, \
    "v1279 source: grey faint still in buildPagerTodoAskPage"
print("V1279 SRC present=BW:todoask-no-grey-faint OK")
# 30e. 待办行：✓ 圆圈与「确认进账」不再青绿，改成 ink。
assert "circle.setTextColor(lpWhite()" in bw, \
    "v1279 source: todo circle must use ink"
assert "confirm.setTextColor(lpWhite()" in bw, \
    "v1279 source: todo confirm must use ink"
assert "circle.setTextColor(Color.rgb(13, 159, 138))" not in bw, \
    "v1279 source: todo circle still teal"
print("V1279 SRC present=BW:todoRow-ink OK")
# 30f. 提醒卡调用点：小字（why/detail）改传 ink。
assert "buildTodoReminderCard(ink, ink, chipBg)" in bw, \
    "v1279 source: reminder card must pass ink as faint"
print("V1279 SRC present=BW:reminder-ink OK")
# 30g. 票面字色跟预览：琥珀改成 ink，存根/日期/
# 时间/箭头小字改成 ink（票面结构、撕线不动）。
assert "int amber = ink;" in bw, \
    "v1279 source: ticket amber must be ink"
for s in ["typeTv.setTextColor(ink);",
          "arrow.setTextColor(ink);",
          "ftTv.setTextColor(ink);",
          "dTv.setTextColor(ink);"]:
    assert s in bw, "v1279 source: %s missing" % s
    print("V1279 SRC present=BW:ticket-%s OK" % s.split(".")[0])
V1279SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1279 source check failed"; exit 1; }
python3 - "$OUT" "$FLAVOR" <<'V1279_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
# 类别标题字只剩源码注释，不进 dex（「心语 · 想跟你确认」
# 还在 PanelAsk.java 里活着，只是不渲染，故不查它）。
for s in ["问答卡 · 推荐歌",
          "问答卡 · 推荐店",
          "问答卡 · 补货推荐",
          "心语 · 待办跟进"]:
    assert s.encode("utf-8") not in dex, \
        "v1279 dex must NOT contain: " + s
    print("V1279 CHECK absent=%s OK" % s)
V1279_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1279 dex string check failed"; exit 1; }
# 31. v1280 checks: 源码级（打开通道收面板＋全貌素材＋
# 冷启动会话兜底＋12 键迁移）＋dex 级（新标志句与新
# 日志串）＋PanelActionReceiver filter 不变。
python3 - <<'V1280SRC_EOF'
import sys
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
bw = read("BubbleWindow.java")
ns = read("NotificationService.java")
ap = read("AiPrompts.java")
man = open("/tmp/bb1373-apktool/AndroidManifest.xml", encoding="utf-8").read()
# 31a. 打开通道：openIntent / openPendingIntent 成功
# 分支调 dismissLightPanel（openPendingIntent 各两处）；
# 失败分支不收。v1335：openIntent 改调
# MiniWindow.startActivity——原来两条成功分支并成一条，
# 只剩一处 dismiss（if (ok) 里）；行为不变（成功收一次、
# 失败不收）。
def method_body(src, sig):
    s = src.index(sig)
    e = src.index("\n    private ", s + len(sig))
    return src[s:e]
# v1353: openIntent 分成两参（委派）与三参（实现，带
# targetPkg）——断言查三参实现那份，行为口径不变
# （成功收一次、失败不收、走 MiniWindow）。
oi = method_body(bw, "private boolean openIntent(\n            android.content.Intent intent, boolean freeform,\n            String targetPkg) {")
opi = method_body(bw, "private boolean openPendingIntent(")
assert oi.count("dismissLightPanel();") == 1, \
    "v1280 source: openIntent must dismiss once on success, got %d" % oi.count("dismissLightPanel();")
print("V1280 SRC present=BW:openIntent-dismiss-x1 OK")
assert "if (ok) {" in oi, \
    "v1280 source: openIntent dismiss must be success-gated"
print("V1280 SRC present=BW:openIntent-dismiss-gated OK")
assert "MiniWindow.startActivity(app, intent," in oi, \
    "v1280 source: openIntent must delegate to MiniWindow"
print("V1280 SRC present=BW:openIntent-delegates-MiniWindow OK")
assert opi.count("dismissLightPanel();") == 2, \
    "v1280 source: openPendingIntent must dismiss twice, got %d" % opi.count("dismissLightPanel();")
print("V1280 SRC present=BW:openPendingIntent-dismiss-x2 OK")
# 问答卡 choose 只落账不开 App、待办动作只落账不
# 开 App——两处不加 dismiss（panelAskAnswer /
# sendTodoAction 里须没有 dismissLightPanel）。
pa = method_body(bw, "private void panelAskAnswer(")
assert "dismissLightPanel();" not in pa, \
    "v1280 source: panelAskAnswer must not dismiss (choose opens no app)"
print("V1280 SRC absent=BW:panelAskAnswer-dismiss OK")
st = method_body(bw, "private void sendTodoAction(")
assert "dismissLightPanel();" not in st, \
    "v1280 source: sendTodoAction must not dismiss (todo actions open no app)"
print("V1280 SRC absent=BW:sendTodoAction-dismiss OK")
# 31b. 全貌素材：helper 在、生成点接上、复用今日闲话
# 取数（appendTodayPart / promptTextForXinyu(CHAT) /
# fetchTodayFreshNews / webOn 门）；场景素材不动。
assert "private String sceneFullMaterial()" in ns, \
    "v1280 source: sceneFullMaterial missing"
assert "sceneFullMaterial()" in ns, \
    "v1280 source: sceneFullMaterial not called"
for s in ["appendTodayPart(full, ",
          "promptTextForXinyu(this,",
          "XinyuCls.CHAT",
          "fetchTodayFreshNews()",
          "XinyuEnh.webOn(this)",
          "weather_live.txt"]:
    assert s in ns, "v1280 source: %s missing from NotificationService" % s
    print("V1280 SRC present=NS:sceneFull-%s OK" % s.split("(")[0])
assert 'String fullMat = sceneFullMaterial();' in ns, \
    "v1280 source: handleScenePrep must call sceneFullMaterial once into a local"
# v1329: 全素材只取一次进 fullMat（里面有联网新鲜事的
# Bing 抓取，取两次就抓两次）；提示词里仍是场景素材
# 在前、全素材在后（中间只插一行「最新可推」）。
assert '(material == null? "": material)\n+ latestLine\n+ fullMat' in ns, \
    "v1280 source: handleScenePrep must append sceneFullMaterial after material"
print("V1280 SRC present=NS:scenePrep-full-material OK")
# 31c. 冷启动会话兜底：助手在、tryRecoPlay 与
# handleMusicControl("play") 里调、日志串在；助手
# 内不调 ensureMusicController（会反调 tryRecoPlay
# 造成内外两层重复按播放）。
assert "private void attachMusicSessionFor(String pkg)" in ns, \
    "v1280 source: attachMusicSessionFor missing"
att = method_body(ns, "private void attachMusicSessionFor(")
for s in ["getActiveSessions(",
          "MediaSessionManager",
          "RecoPlay activeSessions n=",
          "RecoPlay session found pkg=",
          "RecoPlay session none want="]:
    assert s in att, "v1280 source: %s missing from attachMusicSessionFor" % s
    print("V1280 SRC present=NS:attach-%s OK" % s.split("=")[0])
assert "ensureMusicController();" not in att, \
    "v1280 source: attachMusicSessionFor must not call ensureMusicController (recursion)"
print("V1280 SRC absent=NS:attach-no-ensureMusicController OK")
assert "attachMusicSessionFor(recoPlayPkg);" in ns, \
    "v1280 source: tryRecoPlay must attach"
assert 'attachMusicSessionFor(lastPkg);' in ns, \
    "v1280 source: handleMusicControl play must attach"
print("V1280 SRC present=NS:attach-call-sites OK")
# 31d. 迁移函数在、12 个键逐对判、rev 升到 1280、
# NS 在 1254 之后调它。
assert "public static int migrateXinyu1280Defaults(" in ap, \
    "v1280 source: migrateXinyu1280Defaults missing"
for s in ['{KEY_XINYU, "场景心语读按人"',
          '{KEY_TODAY, "闲聊素材最宽"',
          '{KEY_LISTEN, "只读习惯·常听"',
          '{KEY_SIT_LONG, "只读日常·作息"',
          '{KEY_RELAY, "只读按人档"',
          '"读全素材"',
          'e.putInt("aiPromptDefaultsRev", 1280);']:
    assert s in ap, "v1280 source: %s missing from AiPrompts" % s
    print("V1280 SRC present=AiPrompts:%s OK" % s[:28])
assert "migrateXinyu1280Defaults(this);" in ns, \
    "v1280 source: NS must call migrateXinyu1280Defaults"
print("V1280 SRC present=NS:migrate1280-call OK")
# 31e. PanelActionReceiver 的 filter 不变：三档都在、
# MR 仍不导出；面板发送方仍是四处。
for s in ["com.chenan.flymebobo.RECO_ACTION",
          "com.chenan.flymebobo.PANEL_ASK_ACTION",
          "com.chenan.flymebobo.TODO_ACTION"]:
    assert s in man, "v1280 source: %s missing from manifest" % s
    print("V1280 SRC present=manifest:%s OK" % s.split(".")[-1])
assert 'android:exported="false" android:name=".MorningReceiver"' in man, \
    "v1280 source: MorningReceiver must stay non-exported"
print("V1280 SRC present=manifest:MorningReceiver-still-false OK")
assert bw.count('".PanelActionReceiver"') == 4, \
    "v1280 source: panel senders must stay four, got %d" % bw.count('".PanelActionReceiver"')
print("V1280 SRC present=BW:PanelActionReceiver-x4 OK")
V1280SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1280 source check failed"; exit 1; }
python3 - "$OUT" "$FLAVOR" <<'V1280_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
for s in ["\u8bfb\u5168\u7d20\u6750",
          "RecoPlay activeSessions",
          "RecoPlay session found",
          "RecoPlay session none",
          "migrateXinyu1280Defaults",
          "sceneFullMaterial",
          "attachMusicSessionFor",
          "\u5199\u660e\u6b4c\u540d\u968f\u53e3\u63a8\u8350",
          "\u53ea\u8bf4\u7d20\u6750\u91cc\u5199\u660e\u7684\u836f\u548c\u65f6\u95f4",
          "\u53ea\u8bf4\u4e00\u58f0\u53d1\u85aa\u4e86",
          "\u5199\u660e\u662f\u54ea\u5bb6\u5e97\u3001\u7ea6\u4e86\u4ec0\u4e48\u4e8b",
          "\u81ea\u7136\u8bf4\u6e05\u8f6c\u544a\u7ed9\u8c01\u3001\u8bf4\u4ec0\u4e48\u4e8b",
          "\u8d77\u6765\u8d70\u8d70\u3001\u770b\u770b\u98ce\u666f"]:
    assert s.encode("utf-8") in dex, \
        "v1280 dex must contain: " + s
    print("V1280 CHECK present=%s OK" % s)
V1280_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1280 dex string check failed"; exit 1; }
# 32. v1284 checks: 源码级（前台唤醒播放：按卡上的
# 包名前台拉起，后台播放整段删掉；30 秒等
# Session，超时如实报）＋dex 级（新日志串在，
# 旧后台串不在）。v1281/v1283 的后台播放断言已
# 超时：先核对了源码、确认是断言跟上新决
# 定（wei 2026-12-16 07:44 前台唤醒）而不是代码问题，
# 再改断言（同 v1283 改 §32a 的旧例）。
python3 - <<'V1284SRC_EOF'
import sys
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
bw = read("BubbleWindow.java")
ns = read("NotificationService.java")
mr = read("MorningReceiver.java")
def method_body(src, sig):
    s = src.index(sig)
    e = src.index("\n    private ", s + len(sig))
    return src[s:e]
# 32a. 后台播放整段不在：助手、调调、调调
# 派发、后台日志串全部没有。
for s in ["sendBackgroundPlay",
          "dispatchMediaKeyEvent",
          "RecoPlay bgPlay",
          "via=dispatch",
          "ACTION_MEDIA_BUTTON"]:
    assert s not in ns, \
        "v1284 source: dead background-play %s still in NS" % s
print("V1284 SRC absent=NS:no-bgPlay-no-dispatch OK")
# 32b. 前台拉起助手在：按包名拉起，不发广播、
# 不派发播放键；前台校验在。
fg = method_body(ns, "private boolean launchRecoAppFg(")
for s in ["getLaunchIntentForPackage",
          "FLAG_ACTIVITY_NEW_TASK",
          "RecoPlay fgLaunch pkg="]:
    assert s in fg, "v1284 source: %s missing from launchRecoAppFg" % s
    print("V1284 SRC present=NS:fgLaunch-%s OK" % s.split("=")[0])
assert "sendBroadcast" not in fg, \
    "v1284 source: launchRecoAppFg must not sendBroadcast"
assert "com.meizu.media.music" not in fg, \
    "v1284 source: launchRecoAppFg must not hardcode a music pkg"
print("V1284 SRC absent=NS:fgLaunch-no-broadcast-no-hardcode OK")
chk = method_body(ns, "private boolean isPkgForeground(")
for s in ["IMPORTANCE_FOREGROUND",
          "getRunningAppProcesses"]:
    assert s in chk, "v1284 source: %s missing from isPkgForeground" % s
    print("V1284 SRC present=NS:fgCheck-%s OK" % s)
# 32c. 三处起播点都走前台拉起：armRecoPlay 首发、
# 轮询 5 秒补拉、handleMusicControl("play") 无控制器时。
arm = method_body(ns, "private void armRecoPlay(")
assert "30000L" in arm, \
    "v1284 source: armRecoPlay must wait 30s"
assert 'launchRecoAppFg(pkg, "ns-arm")' in arm, \
    "v1284 source: armRecoPlay must fg-launch"
assert "RecoPlay fgCheck" in arm, \
    "v1284 source: armRecoPlay must log fgCheck"
print("V1284 SRC present=NS:arm-fgLaunch-30s OK")
pol = method_body(ns, "private void ensureRecoPlayPoll(")
assert "launchRecoAppFg(" in pol, \
    "v1284 source: poll must retry fg launch"
assert "5000L" in pol, \
    "v1284 source: poll retry must be 5s"
assert "RecoPlay fgCheck" in pol, \
    "v1284 source: poll must log fgCheck"
assert "30 \u79d2\u5185\u6ca1\u51fa\u64ad\u653e\u72b6\u6001" in pol, \
    "v1284 source: poll timeout must say App opened but no session"
assert "\u6ca1\u80fd\u6253\u5f00" in pol \
    and "\u5230\u524d\u53f0\uff0c30 \u79d2\u5185\u6ca1\u7b49\u5230" in pol, \
    "v1284 source: poll timeout must say App never reached foreground"
print("V1284 SRC present=NS:poll-fgRetry-5s-timeout OK")
hmc = method_body(ns, "private void handleMusicControl(")
assert 'launchRecoAppFg(lastPkg, "musicControl")' in hmc, \
    "v1284 source: handleMusicControl play must fg-launch"
print("V1284 SRC present=NS:hmc-fgLaunch OK")
# 32d. 面板侧「放」无 Session 时前台拉起、仍收面板。
rc = method_body(bw, "private void recoCardAnswer(")
assert "getLaunchIntentForPackage" in rc, \
    "v1284 source: recoCardAnswer must launch for play"
assert "RecoPlay fgLaunch pkg=" in rc, \
    "v1284 source: recoCardAnswer must log fgLaunch"
assert "session=none bg=ns" not in rc, \
    "v1284 source: recoCardAnswer must not log bg=ns"
assert rc.count("dismissLightPanel();") == 1, \
    "v1284 source: recoCardAnswer must dismiss once, got %d" % rc.count("dismissLightPanel();")
print("V1284 SRC present=BW:recoAnswer-fg-dismiss OK")
# 32e. App 侧「放」：面板没拉时补拉一次；日志口径
# 留着 launched=；店/东西直达仍开 App。目标包不写死。
ra = method_body(mr, "private static void recoAction(")
# v1335: launchAppPkg 多了 freeform 参数；v1345 起放歌那路
# 改传 miniwindow（v1334 的 false 已撤）；panel 没拉起时
# 仍走 launchAppPkg 兜底（调用跨行，扁平化后断言）。
assert "launchAppPkg(ctx, pkg, FeatureFlags.miniwindow)" in " ".join(ra.split()), \
    "v1284 source: recoAction play must launchAppPkg when panel did not"
assert "RecoPlay fgLaunch pkg=" in ra, \
    "v1284 source: recoAction must log fgLaunch"
assert "launched=" in ra, \
    "v1284 source: recoAction must keep launched= log"
assert "com.meizu.media.music" not in ra, \
    "v1284 source: recoAction must not hardcode a music pkg"
print("V1284 SRC present=MR:recoAction-fg-launch OK")
op = method_body(mr, "private static boolean openRecoPlan(")
# v1335: launchAppPkg 多了 freeform 参数——打开动作把
# freeform 透传进去（v1345 起打开/放歌都传 miniwindow）。
assert "launchAppPkg(ctx, p.pkg, freeform)" in op, \
    "v1284 source: openRecoPlan must still launch for open"
print("V1284 SRC present=MR:openRecoPlan-still-launch OK")
# 32f. 魅族音乐专属深链没有用上：它只有魅族一家
# 能用，用了就违反了 wei 07:46 的纠正（五家同一条路）。
assert "meizu-music://playback" not in ns, \
    "v1284 source: meizu-only deep link must not be in NS"
assert "meizu-music://playback" not in bw, \
    "v1284 source: meizu-only deep link must not be in BW"
assert "meizu-music://playback" not in mr, \
    "v1284 source: meizu-only deep link must not be in MR"
print("V1284 SRC absent=ALL:no-meizu-deep-link OK")
V1284SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1284 source check failed"; exit 1; }
python3 - "$OUT" "$FLAVOR" <<'V1284_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
for s in ["launchRecoAppFg",
          "RecoPlay fgLaunch",
          "RecoPlay fgCheck",
          "RecoPlay activeSessions",
          "RecoPlay session found",
          "\u5df2\u6253\u5f00\u4f46 30 \u79d2\u5185\u6ca1\u51fa\u64ad\u653e\u72b6\u6001",
          "\u6ca1\u80fd\u6253\u5f00\u5230\u524d\u53f0"]:
    assert s.encode("utf-8") in dex, \
        "v1284 dex must contain: " + s
    print("V1284 CHECK present=%s OK" % s)
for s in ["sendBackgroundPlay",
          "RecoPlay bgPlay",
          "via=dispatch",
          "dispatchMediaKeyEvent",
          "session=none bg=ns"]:
    assert s.encode("utf-8") not in dex, \
        "v1284 dex must NOT contain: " + s
    print("V1284 CHECK absent=%s OK" % s)
V1284_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1284 dex string check failed"; exit 1; }
# 33. v1282 checks: 源码级（诊断测试走真路：recoTest
# 发 prep＋NS 真生成后正常 offer 进队＋回 testfb）
# ＋dex 级（新 extra 与新结果串；直插串已撤见 §23）。
python3 - <<'V1282SRC_EOF'
import sys
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
ns = read("NotificationService.java")
mr = read("MorningReceiver.java")
rc = read("RecoCard.java")
ma = read("MainActivity.java")
def method_body(src, sig):
    s = src.index(sig)
    e = src.index("\n    private ", s + len(sig))
    return src[s:e]
# 33a. recoTest 发真路 prep，不再插卡、不再当场报结果。
assert "EXTRA_RECO_REAL_TEST" in mr, \
    "v1282 source: EXTRA_RECO_REAL_TEST missing"
assert "EXTRA_TEST_TAG" in mr, \
    "v1282 source: EXTRA_TEST_TAG missing"
rt = method_body(mr, "private static void recoTest(")
for s in ["ACTION_SCENE_PREP",
          "EXTRA_RECO_REAL_TEST",
          "EXTRA_TEST_TAG",
          "EXTRA_MANUAL_TEST",
          "RecoTest real-flow fired"]:
    assert s in rt, "v1282 source: %s missing from recoTest" % s
    print("V1282 SRC present=MR:recoTest-%s OK" % s.split("=")[0])
assert "RecoCard.offerTest" not in rt, \
    "v1282 source: recoTest must not offerTest"
assert "已上卡" not in rt, \
    "v1282 source: recoTest must not report 已上卡"
print("V1282 SRC absent=MR:recoTest-no-direct-insert OK")
# 33b. NS 生成侧：真路测试放行挂卡＋核验进队＋回 testfb。
for s in ["EXTRA_RECO_REAL_TEST",
          "recoTestTag",
          "reportRecoRealTest",
          "reportRecoRealTestResult",
          "真路已跑",
          "RecoTest real-flow done",
          "没挂卡",
          "没进队"]:
    assert s in ns, "v1282 source: %s missing from NS" % s
    print("V1282 SRC present=NS:%s OK" % s)
assert 'out.putExtra("testTag", recoTestTag);' in ns, \
    "v1282 source: handleScenePrep must forward testTag"
assert "reportRecoRealTestResult(recoTestTag," in ns, \
    "v1282 source: handleScenePrep must report real-flow result"
print("V1282 SRC present=NS:scenePrep-forward-report OK")
# 33c. maybeOfferRecoCard：回卡＋真路放行＋歌名兜底＋
# 正常 offer 进队（队尾）。
for s in ["(manualTest && !recoRealTest)",
          "TEST_ID_PREFIX",
          "listen fallback recoName=",
          "RecoCard.offer(this, c);",
          "return c;"]:
    assert s in ns, \
        "v1282 source: %s missing from maybeOfferRecoCard" % s
    print("V1282 SRC present=NS:maybeOffer-%s OK" % s.split("=")[0])
# 33d. RecoCard 进队核验助手在；MainActivity 注释
# 已改真路口径。
assert "containsId" in rc, \
    "v1282 source: RecoCard.containsId missing"
print("V1282 SRC present=RC:containsId OK")
assert "真路" in ma, \
    "v1282 source: MainActivity comment not updated"
print("V1282 SRC present=MA:true-flow-comment OK")
V1282SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1282 source check failed"; exit 1; }
python3 - "$OUT" "$FLAVOR" <<'V1282_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
for s in ["recoRealTest",
          "RecoTest real-flow",
          "\u771f\u8def\u5df2\u8dd1",
          "\u6ca1\u6302\u5361",
          "containsId"]:
    assert s.encode("utf-8") in dex, \
        "v1282 dex must contain: " + s
    print("V1282 CHECK present=%s OK" % s)
V1282_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1282 dex string check failed"; exit 1; }
# 34. v1284 checks: 源码级（后台播放彻底删掉：方
# 法不在，三个文件里一个后台播放串都不
# 留；注释写明删的原因是视频唤醒风险）。
python3 - <<'V1284RM_EOF'
import sys
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
ns = read("NotificationService.java")
bw = read("BubbleWindow.java")
mr = read("MorningReceiver.java")
assert "private boolean sendBackgroundPlay(" not in ns, \
    "v1284 source: sendBackgroundPlay method still present"
assert "sendBackgroundPlay" not in ns, \
    "v1284 source: sendBackgroundPlay still referenced in NS"
assert "sendBackgroundPlay" not in bw, \
    "v1284 source: sendBackgroundPlay still referenced in BW"
assert "sendBackgroundPlay" not in mr, \
    "v1284 source: sendBackgroundPlay still referenced in MR"
print("V1284 SRC absent=ALL:sendBackgroundPlay-gone OK")
for s in ["dispatchMediaKeyEvent",
          "RecoPlay bgPlay",
          "via=dispatch",
          "session=none bg=ns",
          "ACTION_MEDIA_BUTTON"]:
    assert s not in ns, \
        "v1284 source: dead bg string %s still in NS" % s
    assert s not in bw, \
        "v1284 source: dead bg string %s still in BW" % s
    assert s not in mr, \
        "v1284 source: dead bg string %s still in MR" % s
print("V1284 SRC absent=ALL:no-bg-strings OK")
# 删掉的原因要写在注释里（视频唤醒风险）。
cmt = ns[ns.index("v1284:"):ns.index("private boolean launchRecoAppFg(")]
assert "\u89c6\u9891" in cmt and "\u6700\u540e\u64ad\u8fc7\u97f3" in cmt, \
    "v1284 source: removal comment must explain the video-wake risk"
print("V1284 SRC present=NS:removal-comment OK")
V1284RM_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1284 removal check failed"; exit 1; }
# 35. v1285 checks（回归；v1286 改动：记忆本喜好层
# 卡已从死页 MemoryActivity 撤掉，改断言它不在，
# 喜好内容的新位置见 §36）：源码级（喜好层五大类
# 固定＋常看＋自补小类只在五大类下＋自我补充一个
# 机制＋七项记忆来源齐全且无障碍彻底没进＋首次打
# 开权限页＋直达三档）＋dex 级（新类与迁移在，旧
# 口径不在）。
python3 - <<'V1285SRC_EOF'
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
ms = read("MemorySub.java")
ss = read("SelfSupplement.java")
rl = read("RootLearn.java")
rd = read("RootDirect.java")
fp = read("FirstPermActivity.java")
ma = read("MainActivity.java")
ap = read("AiPrompts.java")
mem = read("MemoryActivity.java")
rc = read("RecoCard.java")
ns = read("NotificationService.java")
man = open("/tmp/bb1373-apktool/AndroidManifest.xml",
        encoding="utf-8").read()
# 喜好层：五大类固定 + 常看 + 六项归属映射。
for s in ["H_WATCH = \"常看\"", "TASTE_DOMAINS",
        "tasteDomainOf", "supplementDomainOf",
        "subsOfTaste"]:
    assert s in ms, "v1285 source: %s missing from MemorySub" % s
print("V1285 SRC present=MemorySub:taste-layer OK")
# 自补小类只在五大类下：登记先验 domain 在五大类里，
# 且无「开新大类」的路。
# v1319: 自我补充停了（wei 2026-12-19 00:04 定）——
# registerCustomSub 方法仍在（历史口径），但
# SelfSupplement 里不再调它（addEvidence 补小类那段已
# 撤、discoverGap 已空转）；下面断言改成「方法在、
# 调用不在」。
assert "for (String d : TASTE_DOMAINS)" in ms, \
    "v1285 source: registerCustomSub must gate on TASTE_DOMAINS"
assert "registerCustomSub(ctx," not in ss, \
    "v1319 source: SelfSupplement must NOT call registerCustomSub"
assert "public static boolean registerCustomSub(" in ms, \
    "v1319 source: registerCustomSub must stay defined in MemorySub"
print("V1285 SRC present=MemorySub:self-sub-under-5-domains OK")
# 自我补充一个机制：行为→记忆点→推荐同一份账，
# 含未注意到的缺口发现、反馈闭环、30 天退场、加密。
for s in ["learnFromBehavior", "discoverGap",
        "domainForTopic", "feedback", "pruneStale",
        "AiKey.encrypt"]:
    assert s in ss, "v1285 source: %s missing from SelfSupplement" % s
# v1315: 本地判习惯的快捷口子摘了（learnFromBehavior
# 只排队），宠物/乐器/做饭/慢歌这四个已知好例子
# 搬进 AI 判定提示词（AiPrompts 判定默认词），由
# AI 定加不加——v1285「学得出」的口径不变，只换
# 执行方（本地规则 → 分析通道 AI）。
assert "他养宠物" in ap and "乐器" in ap, \
    "v1285 source: judge prompt must keep pet/instrument examples"
assert "他爱自己做饭" in ap and "他爱听抒情慢歌" in ap, \
    "v1285 source: judge prompt must keep cooking/song examples"
print("V1285 SRC present=SelfSupplement:one-mechanism OK")
# 隐私过滤：私聊不学、密码等不记、原始按键不存。
for s in ["isPrivate", "密码", "验证码", "银行卡"]:
    assert s in ss, "v1285 source: %s missing from SelfSupplement" % s
print("V1285 SRC present=SelfSupplement:privacy-filter OK")
# root 读：输入法/浏览器/App 库三路 + 同意门；
# 无障碍彻底没进（源码里无 android.accessibilityservice）。
for s in ["readImeWords", "readBrowserHistory",
        "readAppDb", "isRootLearnOn"]:
    assert s in rl, "v1285 source: %s missing from RootLearn" % s
import glob as _g
for f in _g.glob(base + "*.java"):
    t = open(f, encoding="utf-8").read()
    assert "android.accessibilityservice" not in t, \
        "v1285 source: accessibility must not enter (%s)" % f
print("V1285 SRC present=RootLearn:3-roads-no-a11y OK")
# 直达三档：root 缓存 → 记下链接 → 搜索兜底；
# 音乐类走前台唤醒，不编 uri。
for s in ["TIER_ROOT", "TIER_LINK", "TIER_SEARCH",
        "verifyBeforePush", "saveRootUri"]:
    assert s in rd, "v1285 source: %s missing from RootDirect" % s
assert "RootDirect.resolve" in rc, \
    "v1285 source: RecoCard must call RootDirect first"
print("V1285 SRC present=RootDirect:3-tiers-wired OK")
# 首次打开权限页：五项 + 风险告知 + 只弹一次；
# MainActivity 冷启动链先弹它（9163）。
for s in ["通知读取", "应用使用统计", "root 读取",
        "只用于完善服务", "KEY_SHOWN"]:
    assert s in fp, "v1285 source: %s missing from FirstPerm" % s
assert "launchFirstPerm" in ma and "9163" in ma, \
    "v1285 source: MainActivity must launch FirstPerm (9163)"
assert "FirstPermActivity" in man, \
    "v1285 source: manifest missing FirstPermActivity"
assert "PACKAGE_USAGE_STATS" in man, \
    "v1285 source: manifest missing PACKAGE_USAGE_STATS"
print("V1285 SRC present=FirstPerm:one-time-all-perms OK")
# 提示词迁移 rev 1285 + NS 调用 + 每日扫描。
assert "migrateXinyu1285Defaults" in ap, \
    "v1285 source: AiPrompts missing migrateXinyu1285Defaults"
# v1319: MEMORY_DEFAULT 不再写「习惯六档」（改成「习惯按内容
# 分进衣食住行娱乐」），下面断言跟新词。
assert "喜好学习" in ap and "习惯按内容分进衣食住行娱乐" in ap, \
    "v1285 source: AiPrompts defaults must carry taste learning"
assert "migrateXinyu1285Defaults" in ns, \
    "v1285 source: NS must call migrateXinyu1285Defaults"
assert "maybeDailyScan" in ns, \
    "v1285 source: NS must call SelfSupplement.maybeDailyScan"
print("V1285 SRC present=AiPrompts:migrate-1285 OK")
# v1286: 页底喜好层卡已撤——死页 MemoryActivity 里
# 不再有 buildTasteCard（喜好内容改成活页
# XinyuEnhActivity 里的「我的喜好」页签，见 §36）。
# 喜好层本身（五大类/自补小类）仍在 MemorySub 里。
assert "buildTasteCard" not in mem, \
    "v1286 source: dead taste card must be gone from MemoryActivity"
print("V1285 SRC absent=MemoryActivity:taste-card-gone OK")
V1285SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1285 source check failed"; exit 1; }
python3 - "$OUT" "$FLAVOR" <<'V1285_EOF'
import sys, zipfile
out, flavor = sys.argv[1], sys.argv[2]
z = zipfile.ZipFile(out)
names = z.namelist()
assert "classes.dex" in names, "v1285 dex missing classes.dex"
dex = z.read("classes.dex")
s = dex.decode("latin-1", "ignore")
for cls in ["SelfSupplement", "RootLearn", "RootDirect",
        "FirstPermActivity",
        "migrateXinyu1285Defaults",
        "subsOfTaste"]:
    assert cls in s, "v1285 dex must contain: " + cls
    print("V1285 CHECK present=%s OK" % cls)
for bad in ["sendBackgroundPlay", "dispatchMediaKeyEvent"]:
    assert bad not in s, "v1285 dex must NOT contain: " + bad
    print("V1285 CHECK absent=%s OK" % bad)
V1285_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1285 dex string check failed"; exit 1; }
# 36. v1286 checks: 源码级（我的喜好页签在账本之后
# ＋页底旧卡已撤＋三页签统一＋提示词三份统一口径＋
# 提到就上面板＋学习与隐私页）＋dex 级（新方法在，
# 死卡与后台播放不在）。
python3 - <<'V1286SRC_EOF'
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
xe = read("XinyuEnhActivity.java")
ap = read("AiPrompts.java")
ns = read("NotificationService.java")
rc = read("RecoCard.java")
bw = read("BubbleWindow.java")
mem = read("MemoryActivity.java")
ms = read("MemorySub.java")
ss = read("SelfSupplement.java")
import glob as _g
# 我的喜好页签在账本之后（活页 XinyuEnhActivity）。
assert '{"ledger", "账本"}, {"fav", "我的喜好"}' in xe, \
    "v1286 source: fav tab must follow ledger"
assert "buildFav1286" in xe, \
    "v1286 source: XinyuEnhActivity missing buildFav1286"
# v1292: 顶栏全撤——buildTopSeg1286 必须不在，
# buildLearn1286 还在（学习与隐私页本身保留，
# 只改入口：从「我的 › 数据·安全·关于 › 安全」进）。
assert "buildTopSeg1286" not in xe, \
    "v1292 source: buildTopSeg1286 must be gone"
assert "buildLearn1286" in xe, \
    "v1292 source: learn page missing"
# 页底旧卡已撤（死页 + 活页都没有第二份喜好卡）。
assert "buildTasteCard" not in mem, \
    "v1286 source: dead taste card must be gone"
assert "buildTasteCard" not in xe, \
    "v1286 source: no second taste card in live page"
# 喜好归属标签：小类 pill 前加「域·小类」。
assert 'subLabel = dom + "·" + sub1248' in xe, \
    "v1286 source: entry cards must carry taste attribution"
# 待你确认点按切回全部条目并闪一下。
assert "flashPending1286" in xe, \
    "v1286 source: pending tap must scroll+flash"
# 提示词三份统一口径：自我学习/自我补充说法 + 六小项表 + 铁规矩。
for s in ["自我学习和自我优化就是一个东西",
        "每类六小项是", "写条目也要写明具体名字"]:
    assert s in ap, "v1286 source: %s missing from AiPrompts" % s
assert "migrateXinyu1286Defaults" in ap, \
    "v1286 source: AiPrompts missing migrateXinyu1286Defaults"
assert "migrateXinyu1286Defaults" in ns, \
    "v1286 source: NS must call migrateXinyu1286Defaults"
print("V1286 SRC present=fav-tab+prompts-unified OK")
# 细分表按批准预览（消费节奏→食、学习与日常状态→行）。
for s in ["消费节奏", "学习与日常状态"]:
    assert s in ms, "v1286 source: %s missing from MemorySub" % s
assert '"常买品牌", "价位", "穿衣风格"' in ms, \
    "v1286 source: taste subs must follow preview table"
print("V1286 SRC present=preview-subs-table OK")
# 停推/恢复：自学点 feedback+resume，老条目停推集合。
for s in ["toggleStopped", "isStopped", "resume"]:
    assert s in ss, "v1286 source: %s missing from SelfSupplement" % s
print("V1286 SRC present=stop-push OK")
# 提到就上面板：NS 检测 + RecoCard 包名解析 + 面板 app 档。
assert "maybeOfferMentionCard" in ns, \
    "v1286 source: NS missing maybeOfferMentionCard"
assert "pkgForAppLabel" in rc, \
    "v1286 source: RecoCard missing pkgForAppLabel"
assert '"app".equals(c.kind)' in bw, \
    "v1286 source: panel must render app-kind cards"
# 无障碍彻底没进（全树复查）。
for f in _g.glob(base + "*.java"):
    t = open(f, encoding="utf-8").read()
    assert "android.accessibilityservice" not in t, \
        "v1286 source: accessibility must not enter (%s)" % f
print("V1286 SRC present=mention-card+no-a11y OK")
V1286SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1286 source check failed"; exit 1; }
python3 - "$OUT" "$FLAVOR" <<'V1286_EOF'
import sys, zipfile
out, flavor = sys.argv[1], sys.argv[2]
z = zipfile.ZipFile(out)
names = z.namelist()
assert "classes.dex" in names, "v1286 dex missing classes.dex"
dex = z.read("classes.dex")
s = dex.decode("latin-1", "ignore")
for cls in ["buildFav1286", "buildLearn1286",
        "migrateXinyu1286Defaults",
        "maybeOfferMentionCard", "pkgForAppLabel"]:
    assert cls in s, "v1286 dex must contain: " + cls
    print("V1286 CHECK present=%s OK" % cls)
for bad in ["buildTasteCard", "sendBackgroundPlay",
        "dispatchMediaKeyEvent", "buildTopSeg1286"]:
    assert bad not in s, "v1286 dex must NOT contain: " + bad
    print("V1286 CHECK absent=%s OK" % bad)
V1286_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1286 dex string check failed"; exit 1; }
# 37. v1292 checks: 源码级（推荐卡 buildRecoCard 里 sub 与
# foot 两处小字整段已删，正文按钮高度还在）＋dex 级
# （两处显示文本不在）。
python3 - <<'V1292SRC_EOF'
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
bw = open(base + "BubbleWindow.java", encoding="utf-8").read()
a = bw.index("private View buildRecoCard")
b = bw.index("private View buildTodoReminderCard", a)
body = bw[a:b]
for s in ["答完消失", "拉起来接着放", "点「打开」，直接打开",
        "记忆里有这家的链接", "打开并自动搜出", "TextView sub",
        "TextView foot"]:
    assert s not in body, "v1292 source: %s still in buildRecoCard" % s
assert "body.setText(c.text)" in body, \
    "v1292 source: reco body must stay"
assert '"放"' in body and '"不要"' in body, \
    "v1292 source: reco buttons must stay"
assert "tripCardH()" in body, \
    "v1292 source: reco card height must stay"
print("V1292 SRC absent=buildRecoCard:sub+foot OK")
# 学习与隐私闪退修：buildLearn1286 里 card() 建的三张卡
# （how/src/priv）不能再 box.addView 一次（card() 内已加，
# 重复加抛 IllegalStateException，2026-12-16 15:49:18
# v1286 真机崩溃）；卡本身与卡内内容不动。
xe = open(base + "XinyuEnhActivity.java", encoding="utf-8").read()
a2 = xe.index("private void buildLearn1286()")
# v1318: buildOverview1247 is gone (green card replaced by the status
# strip); the strip is the next method after buildLearn1286.
b2 = xe.index("private void buildStatusStrip1318", a2)
learn = xe[a2:b2]
for s in ["box.addView(how)", "box.addView(src)",
        "box.addView(priv)"]:
    assert s not in learn, \
        "v1292 source: %s still in buildLearn1286" % s
for s in ["LinearLayout how = card();",
        "LinearLayout src = card();",
        "LinearLayout priv = card();"]:
    assert s in learn, "v1292 source: %s must stay" % s
print("V1292 SRC absent=buildLearn1286:dup-addView OK")
# 输入法学习两处根因修：① maybeDailyScan 必须调
# learnRound（以前是死代码，全树零调用）；② 魅族
# 版搜狗包名必须在词表里。
ss = open(base + "SelfSupplement.java", encoding="utf-8").read()
a3 = ss.index("public static void maybeDailyScan")
b3 = ss.index("public static List<JSONObject> listPoints", a3)
scan = ss[a3:b3]
assert "RootLearn.learnRound(ctx)" in scan, \
    "v1292 source: maybeDailyScan must call learnRound"
print("V1292 SRC present=maybeDailyScan:learnRound OK")
rl = open(base + "RootLearn.java", encoding="utf-8").read()
assert "com.sohu.inputmethod.sogou.meizu" in rl, \
    "v1292 source: meizu sogou glob missing"
print("V1292 SRC present=readImeWords:meizu-glob OK")
# 词表再扩五家＋通用兜底＋每路调试日志（只记路径
# 和字节数，不记词内容）。
for s in ["com.tencent.wetype",
        "com.google.android.inputmethod.latin",
        "com.touchtype.swiftkey",
        "org.fcitx.fcitx5.android",
        "com.sohu.inputmethod.sogou.xiaomi",
        "/data/data/*inputmethod*/files/*user*",
        "RootLearn ime glob="]:
    assert s in rl, "v1292 source: %s missing from RootLearn" % s
print("V1292 SRC present=readImeWords:more-imes+glob-log OK")
V1292SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1292 source check failed"; exit 1; }
python3 - "$OUT" "$FLAVOR" <<'V1292_EOF'
import sys, zipfile
out, flavor = sys.argv[1], sys.argv[2]
z = zipfile.ZipFile(out)
names = z.namelist()
assert "classes.dex" in names, "v1292 dex missing classes.dex"
dex = z.read("classes.dex")
s = dex.decode("latin-1", "ignore")
for bad in ["答完消失", "拉起来接着放", "记忆里有这家的链接",
        "打开并自动搜出", "点「打开」，直接打开"]:
    assert bad not in s, "v1292 dex must NOT contain: " + bad
    print("V1292 CHECK absent=%s OK" % bad)
for cls in ["learnRound", "RootLearn round fed=",
        "com.sohu.inputmethod.sogou.meizu"]:
    assert cls in s, "v1292 dex must contain: " + cls
    print("V1292 CHECK present=%s OK" % cls)
for cls in ["com.tencent.wetype",
        "com.google.android.inputmethod.latin",
        "com.touchtype.swiftkey",
        "org.fcitx.fcitx5.android",
        "com.sohu.inputmethod.sogou.xiaomi",
        "/data/data/*inputmethod*/files/*user*",
        "RootLearn ime glob="]:
    assert cls in s, "v1292 dex must contain: " + cls
    print("V1292 CHECK present=%s OK" % cls)
V1292_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1292 dex string check failed"; exit 1; }
# 16. v1292 checks（通用版，wei 04:34 纠正加回）:
# 源码级（搜狗两条 *usrdict*＋魅族版 s_frequencies.
# rec 在位；通用版两层——系统用户词典与运行时枚
# 举——须在位；dict/ 目录 glob 须不在；其余 11 条
# 写死 glob 不动；learnRound 四路合并）＋dex 级
# （新 glob 字面量在、通用版符号在）＋清单级
# （READ_USER_DICTIONARY 须在最终包里——普通权限，
# 随装即授）。
python3 - <<'V1292UNIV_SRC_EOF'
rl = open("/tmp/bb1373-src/com/chenan/flymebobo/RootLearn.java", encoding="utf-8").read()
# 新 glob：搜狗标准版与魅族版各一条 *usrdict*。
assert rl.count('"files/*usrdict*"') == 2, \
    "v1292 source: exactly two files/*usrdict* globs expected (sogou + sogou.meizu)"
print("V1292 SRC present=2x files/*usrdict* OK")
assert '"files/s_frequencies.rec"' in rl, \
    "v1292 source: meizu s_frequencies.rec glob missing"
print("V1292 SRC present=files/s_frequencies.rec OK")
# 通用版两层须在位（wei 04:34 纠正加回）。
for good in ["readSystemUserDict", "readImeWordsDynamic",
             "UserDictionary", "InputMethodManager",
             "getInputMethodList", "mergeInto"]:
    assert good in rl, \
        "v1292 source: universal layer must be present: " + good
    print("V1292 SRC present=%s OK" % good)
# dict/ 目录 glob 须不在（系统词典会污染学习）。
assert '"files/dict' not in rl, \
    "v1292 source: dict/ glob must NOT be present"
print("V1292 SRC absent=files/dict-glob OK")
# 其余 11 条写死 glob 不动（9 条是 "files/*user*"
# 分段写法，百度与通用兜底两条写在长字面量里）。
assert rl.count('"files/*user*"') == 9, \
    "v1292 source: 9 split files/*user* globs must stay"
assert '"/data/data/com.baidu.input/files/*user*"' in rl, \
    "v1292 source: baidu files/*user* glob must stay"
assert '"/data/data/*inputmethod*/files/*user*"' in rl, \
    "v1292 source: generic files/*user* catch-all must stay"
print("V1292 SRC present=11x files/*user* unchanged OK")
# learnRound 四路合并（写死＋系统词典＋运行时枚举
# ＋浏览器历史）。
assert "mergeInto" in rl
lr = rl[rl.index("public static void learnRound("):]
lr = lr[:lr.index("\n    }\n") + 6]
for src in ["readImeWords(ctx)", "readSystemUserDict(ctx)",
            "readImeWordsDynamic(ctx)", "readBrowserHistory(ctx)"]:
    assert src in lr, \
        "v1292 source: learnRound must merge: " + src
print("V1292 SRC present=learnRound:four-source merge OK")
man = open("/tmp/bb1373-apktool/AndroidManifest.xml", encoding="utf-8").read()
assert "READ_USER_DICTIONARY" in man, \
    "v1292 source: manifest must declare READ_USER_DICTIONARY"
print("V1292 SRC present=manifest:READ_USER_DICTIONARY OK")
V1292UNIV_SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1292 universal source check failed"; exit 1; }
# 16a-clip. v1292 剪切板学习＋识别（wei 04:24 定，
# 04:25 定进 v1292）：ClipboardLearn 新类＋
# MainActivity.onResume 钩子＋ACTION_CLIPBOARD_TEXT
# 常量＋XposedEntry 面板侧预检＋extractCode 包内可见。
python3 - <<'V1292CLIP_SRC_EOF'
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
cl = open(base + "ClipboardLearn.java", encoding="utf-8").read()
for s in ["maybeLearnFromClipboard", "\"clipboard\"",
          "ClipboardLearn read len=", "ClipboardLearn fed=",
          "ClipboardLearn recog sent", "ACTION_CLIPBOARD_TEXT",
          "sha256Hex", "CODE_KEYWORDS"]:
    assert s in cl, "v1292 clipboard source: %s missing from ClipboardLearn" % s
print("V1292 CLIP SRC present=ClipboardLearn OK")
# 剪切板原文不记：ClipboardLearn 里不许出现把剪切板
# 内容写进日志/账本的写法（只记长度与条数）。
assert "FileLog.i(\"ClipboardLearn read len=\"" in cl
assert "text.length()" in cl
print("V1292 CLIP SRC present=log-len-only OK")
ma = open(base + "MainActivity.java", encoding="utf-8").read()
assert "ClipboardLearn.maybeLearnFromClipboard(this)" in ma, \
    "v1292 clipboard source: MainActivity.onResume hook missing"
print("V1292 CLIP SRC present=MainActivity hook OK")
ns = open(base + "NotificationService.java", encoding="utf-8").read()
assert 'ACTION_CLIPBOARD_TEXT = "com.chenan.flymebobo.CLIPBOARD_TEXT"' in ns, \
    "v1292 clipboard source: ACTION_CLIPBOARD_TEXT constant missing"
print("V1292 CLIP SRC present=ACTION_CLIPBOARD_TEXT OK")
xe = open(base + "XposedEntry.java", encoding="utf-8").read()
assert xe.count("ACTION_CLIPBOARD_TEXT") >= 2, \
    "v1292 clipboard source: XposedEntry filter+handler must both reference ACTION_CLIPBOARD_TEXT"
assert '"clipboard", t' in xe, \
    "v1292 clipboard source: XposedEntry must route clipboard text as src clipboard"
assert "extractCode(\"\", t)" in xe, \
    "v1292 clipboard source: XposedEntry pre-check must call extractCode"
print("V1292 CLIP SRC present=XposedEntry pre-check OK")
bw = open(base + "BubbleWindow.java", encoding="utf-8").read()
assert "    static String[] extractCode(" in bw, \
    "v1292 clipboard source: extractCode must be package-visible"
assert "    private static String[] extractCode(" not in bw, \
    "v1292 clipboard source: extractCode must NOT stay private"
print("V1292 CLIP SRC present=extractCode package-visible OK")
V1292CLIP_SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1292 clipboard source check failed"; exit 1; }
python3 - "$OUT" <<'V1292UNIV_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = z.read("classes.dex")
s = dex.decode("latin-1", "ignore")
for good in ["/data/data/com.sohu.inputmethod.sogou/files/*usrdict*",
             "/data/data/com.sohu.inputmethod.sogou.meizu/files/*usrdict*",
             "/data/data/com.sohu.inputmethod.sogou.meizu/files/s_frequencies.rec"]:
    assert good in s, "v1292 dex must contain: " + good
    print("V1292 CHECK present=%s OK" % good)
for good in ["ClipboardLearn read len=", "ClipboardLearn fed=",
             "ClipboardLearn recog sent",
             "com.chenan.flymebobo.CLIPBOARD_TEXT"]:
    assert good in s, "v1292 dex must contain: " + good
    print("V1292 CLIP CHECK present=%s OK" % good)
for good in ["readSystemUserDict", "readImeWordsDynamic",
             "UserDictionary", "getInputMethodList"]:
    assert good in s, "v1292 dex must contain: " + good
    print("V1292 UNIV CHECK present=%s OK" % good)
V1292UNIV_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1292 universal dex string check failed"; exit 1; }
# 16b. 清单级：最终包须声明 READ_USER_DICTIONARY
# （普通权限，随装即授）。
if $BT/aapt2 dump badging "$OUT" | grep -q "uses-permission: name='android.permission.READ_USER_DICTIONARY'"; then
  echo "V1292 MANIFEST present=READ_USER_DICTIONARY OK"
else
  echo "ASSERT FAIL: v1292 manifest check failed (READ_USER_DICTIONARY must be in package)"; exit 1;
fi
# 17. v1292 checks（源码级＋dex 级）: 自动检测
# 所有 App 的库＋深链自动检测；学习与隐私修回
# 安全子页；新入口 sixAdd 到安全子页。
python3 - <<'V1292SRC_EOF'
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
ra = read("RootAppDb.java")
# v1324: dumpsys 读 scheme 那路已撤（wei 2026-12-19
# 02:52 定全走打开时探 Manifest 模型）；probeDeepLink
# ＋ AxmlParser 替它（断言只换这一项，别的不动）。
for good in ["scanRound", "latestDishForShop",
             "detectedSearchUri", "probeDeepLink",
             "AxmlParser",
             "learnFromRealLinks", "isSkippedPkg",
             "com.tencent.mm",
             "com.eg.android.AlipayGphone"]:
    assert good in ra, "v1292 source: RootAppDb must contain: " + good
    print("V1292 SRC present=RootAppDb:" + good + " OK")
# v1304: 面板提一句已摘，appdb_notice 不许再在源码里。
assert "appdb_notice" not in ra, "v1304 source: panel notice must be gone from RootAppDb"
print("V1304 SRC absent=RootAppDb:appdb_notice OK")
rc = read("RecoCard.java")
for good in ["detectedSearchUri", "recordedLinks",
             "searchUriFor(Context ctx"]:
    assert good in rc, "v1292 source: RecoCard must contain: " + good
    print("V1292 SRC present=RecoCard:" + good + " OK")
ss = read("SelfSupplement.java")
# v1324: 每天一轮已撤（wei 2026-12-19 02:52「每天那轮
# 不要了，全走打开时探」）；maybeDailyScan 里不许再有
# scanRound 调用（手动整轮在 XinyuEnhActivity 里）。
assert "RootAppDb.scanRound" not in ss, "v1324 source: daily scanRound call must be gone from SelfSupplement"
print("V1324 SRC absent=SelfSupplement:RootAppDb.scanRound OK")
mr = read("MorningReceiver.java")
for good in ["latestDishForShop", "dish1292"]:
    assert good in mr, "v1292 source: MorningReceiver must contain: " + good
    print("V1292 SRC present=MorningReceiver:" + good + " OK")
ma = read("MainActivity.java")
for good in ['sixAddByTitle("safety", data, "学习与隐私")',
             'sixAdd("safety", appdbRow)',
             '"appdb"', '"mode", "appdb"']:
    assert good in ma, "v1292 source: MainActivity must contain: " + good
    print("V1292 SRC present=MainActivity:" + good + " OK")
xe = read("XinyuEnhActivity.java")
for good in ["buildAppDb1292", '"appdb"',
             "RootAppDb.lastScan", "自动检测应用数据库"]:
    assert good in xe, "v1292 source: XinyuEnhActivity must contain: " + good
    print("V1292 SRC present=XinyuEnhActivity:" + good + " OK")
bw = read("BubbleWindow.java")
# v1304: 面板提一句已摘，面板提示函数与文件名不许再在源码里。
for bad in ["displayAppDbNotice", "appdb_notice.txt"]:
    assert bad not in bw, "v1304 source: panel notice must be gone from BubbleWindow: " + bad
    print("V1304 SRC absent=BubbleWindow:" + bad + " OK")
V1292SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1292 source check failed"; exit 1; }
python3 - "$OUT" <<'V1292DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
def needle(s):
    return bytes([len(s)]) + s.encode("utf-8") + b"\x00"
# v1324: 开关副文案按批准预览改了（每天一次那句已撤，
# 见交付说明）；dex 里查新文案。
present = ["自动检测应用数据库",
           "RootAppDb scan apps=",
           "RootAppDb new app pkg=",
           "RootAppDb deeplink pkg=",
           "打开 App 时顺便探深链，同一个开关管"]
for s in present:
    assert needle(s) in dex, "v1292 dex must contain: " + s
    print("V1292 DEX present=%s OK" % s)
# v1304: 面板提示文件路径不许再在 dex 里。
assert b"appdb_notice" not in dex, "v1304 dex must NOT contain appdb_notice"
print("V1304 DEX absent=appdb_notice OK")
V1292DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1292 dex string check failed"; exit 1; }
# v1304 dex check: enum 诊断日志串须在 dex 里。
python3 - "$OUT" <<'V1304DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
assert b"RootAppDb enum root=" in dex, "v1304 dex must contain: RootAppDb enum root="
print("V1304 DEX present=RootAppDb enum root= OK")
# v1304: 打不开的美团外卖搜索深链整条字面量须不在 dex 里。
assert b"meituanwaimai://waimai.meituan.com/search" not in dex, "v1304 dex must NOT contain dead waimai search uri"
print("V1304 DEX absent=dead waimai search uri OK")
# v1304: 新诊断日志串须在 dex 里。
for s in ["RootAppDb enum root=", "sysSkipped=", "RootAppDb nodbs pkg=",
          "RootAppDb nofp pkg=", "RootAppDb dbmap via=", "RootAppDb suprobe id=",
          "RootAppDb ime pkgs=", "isSystemApp", "RootAppDb nsenter ok=",
          "nsenter -t 1 -m", "RootAppDb nsmode mode=",
          "RootAppDb sqlite3probe which=", "RootAppDb toolprobe stat=",
          "RootAppDb dbread via=api", "RootAppDb dbread via=sqlite3 pkg=",
          "RootAppDb finddiag which=", "RootAppDb dbmap via=findprintf-",
          "RootAppDb tables pkg=", "RootAppDb cols pkg=",
          "RootAppDb finddiag2 lsfind=", "RootAppDb lsprobe raw=",
          "toybox find", "dbmap skipfind",
          "RootAppDb kvkeys pkg=", "RootAppDb personalabels pkg=",
          "RootAppDb dbls via=", "RootAppDb lsparse pkg=",
          "RootAppDb lsR fail pkg=", "nsenter -t 1 -m -- ",
          "ls -lR",
          "RecoCard mention skip date", "RecoCard mention skip no pkg item=",
          "RecoCard mention skip no pkg shop=", "RecoCard mention most used shop pkg=",
          "RecoCard mention appFallback scan apps=", "RecoCard mention appFallback none",
          "RecoCard mention appFallback skip", "RecoCard mention appFallback=",
          "RecoCard mention order=", "RecoCard mention order none",
          "RecoCard openIntent fg pkg="]:
    assert s.encode("utf-8") in dex, "v1304 dex must contain: " + s
    print("V1304 DEX present=%s OK" % s)
# v1304: 人卡已撤，这两串不许再在 dex 里。
for s in ["RecoCard mention skip no pkg people=",
          "RecoCard mention people="]:
    assert s.encode("utf-8") not in dex, "v1304 dex must NOT contain: " + s
    print("V1304 DEX absent=%s OK" % s)
# v1305: 一天一张已撤，这些串不许再在 dex 里。
for s in ["skip carded", "mentionCardedToday",
          "markMentionCarded", "flymebobo_mention"]:
    assert s.encode("utf-8") not in dex, "v1305 dex must NOT contain: " + s
    print("V1305 DEX absent=%s OK" % s)
# v1315: 局域网同步串须在 dex 里（设置页行名 + 引擎
# 日志）；网络同步 / Back4app / LiveQuery 相关串
# 一律不许在（整条已拿掉）。
for s in ["局域网同步", "同步方式", "同步内容",
          "立即同步", "上次同步",
          "MultiSync done",
          "MultiSync apply done=", "MultiSync lan push ",
          "MultiSync lan pull got=",
          "先打开同步总开关", "四项内容都关着，不会同步东西",
          "同一 WiFi 下没有发现其他设备",
          # v1315: 合并入口与第二组行名须在 dex 里。
          "局域网同步与共享",
          "同一 WiFi 下同步 · 共用配置",
          "数据同步", "配置共享",
          "通知镜像", "主设备", "同步口令",
          "开关与选项", "AI 通道", "天气源",
          "共享自：", "本机（自己作主设备）",
          "已设置", "共用",
          "共享段在从设备上只读"]:
    assert s.encode("utf-8") in dex, "v1315 dex must contain: " + s
    print("V1315 DEX present=%s OK" % s)
for s in ["Master Key", "网络同步", "另一种同步",
          "Back4app", "back4app", "FlymeSync",
          "Back4app push done=", "Back4app pull got=",
          "msync:v1:", "LiveQuery", "实时连接",
          "改动秒级推到对端", "b4a.io", "parseapi",
          # v1315: 撤掉的两行文案不许再在 dex 里（旧
          # share 入口副文案 + 总览卡导航行副文案）。
          "两台机共用一份配置",
          "同一 WiFi 下选一台主设备"]:
    assert s.encode("utf-8") not in dex, "v1315 dex must NOT contain: " + s
    print("V1315 DEX absent=%s OK" % s)
V1304DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1304 dex string check failed"; exit 1; }
# v1318 source assertions（记忆本页整体重设计，布局/导航-only；预览
# ji-yi-ben-zheng-ti-zhong-she-ji-yu-lan 改后逐项对，wei 2026-12-18
# 23:40 点头）：
# ① 绿卡撤掉，改顶栏下一行小字状态条（共 N 条 · 待你确认 N 条 › ·
#    待办未完 N 件；待你确认点法与原来绿卡那格一样）；
# ② 分类 chips 整行删掉，改搜索框左边「全部类 ▾」分组选择器
#    （PopupMenu：全部类 + 八组带计数，点一个只看该组）；
# ③ 分组区块标题可折叠/展开（collapsedGroups1318 会话内记态，
#    默认全展开；「+ 登记常去地」仍在行组容器里）；
# ④ 收支行收到账本页（buildLedger1247 里），记忆本页不再有；
# ⑤ 口径灰字与「清空记忆本」撤出列表页：口径进设置·数据「关于
#    记忆本」行（弹出口径说明），清空进设置·数据「清空记忆本」
#    行（确认框与原来一样）；
# ⑥ 页签行、条目白卡、八组顺序、教它记悬浮 pill 不动；数据链路
#    （迁移/重分/去后缀）不动。
python3 - <<'V1318SRC_EOF'
src = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(src + n, encoding="utf-8").read()
xa = read("XinyuEnhActivity.java")
ma = read("MainActivity.java")
ns = read("NotificationService.java")
ss = read("SelfSupplement.java")
xe = read("XinyuEnh.java")
# ① 状态条替绿卡。
assert "buildOverview1247" not in xa, "v1318 green card builder must be gone"
assert "buildStatusStrip1318" in xa, "v1318 status strip must exist"
i_st = xa.index("private void buildStatusStrip1318")
j_st = xa.index("private void buildTabs1247", i_st)
st = xa[i_st:j_st]
assert '"共 " + totalCount + " 条"' in st, "v1318 strip total must exist"
assert '"待你确认 " + waitCount + " 条 ›"' in st, "v1318 strip pending must exist"
assert '"待办未完 "' in st, "v1318 strip todos must exist"
assert 'memTab = "all";' in st and 'memCat1247 = "all";' in st, "v1318 strip pending click must reset tab+filter"
assert "flashPending1286 = true;" in st, "v1318 strip pending click must flash"
assert "（分开记，只在 App 内看）" not in st, "v1318 money line must not stay in strip"
assert "monthMoney1318" in xa, "v1318 money helper must exist"
# ② chips 删掉，改分组选择器。
assert "chipsWrap" not in xa and "chipsRow1" not in xa, "v1318 chips must be gone"
assert '{"all", "全部类"}' not in xa, "v1318 chips defs must be gone"
assert "PopupMenu" in xa, "v1318 group selector must use PopupMenu"
assert "showGroupSelector1318" in xa, "v1318 selector shower must exist"
assert "groupCount1318" in xa, "v1318 selector counts must exist"
assert '"全部类 ▾"' in xa, "v1318 selector label must exist"
assert '"全部类 · " + totalCount + " 条"' in xa, "v1318 selector all item must carry total"
assert '"待办".equals(cat)' in xa, "v1318 selector todo count rule must exist"
# ③ 分组折叠。
assert "collapsedGroups1318" in xa, "v1318 collapse state must exist"
assert "addGroupSection1318" in xa, "v1318 group section must exist"
assert "addGroupHead1247" in xa, "v1318 old header must stay for pending/people/todo"
assert "box.removeView(cv);" in xa, "v1318 cards must move into group body"
assert "addFreqPlaceRow1247" in xa, "v1318 register-place row must stay"
# ④ 收支行进账本页。
i_le = xa.index("private void buildLedger1247")
le = xa[i_le:]
assert "monthMoney1318()" in le, "v1318 ledger must use money helper"
assert '"本月支出 ¥"' in le, "v1318 ledger money line must exist"
# ⑤ 口径与清空撤出列表页，进设置·数据。
assert "口径不变" not in xa, "v1318 motto must be gone from memory page"
assert "clearMemory1247" not in xa, "v1318 list-page clear must be gone"
assert 'clear.setText("清空记忆本")' not in xa, "v1318 clear button must be gone from memory page"
assert "关于记忆本" in ma, "v1318 about-memory row must exist"
assert "口径不变：条目永不按时间过期" in ma, "v1318 motto must live in about-memory dialog"
assert "清空记忆本" in ma, "v1318 clear-memory row must exist"
assert "AiMemory.empty()" in ma, "v1318 clear must empty AiMemory"
assert '"aboutmemory"' in ma and '"clearmemory"' in ma, "v1318 rows must be searchable"
# ⑥ 不动的东西：页签、卡片、八组、悬浮 pill、数据链路。
assert '"全部条目 " + totalCount' in xa, "v1318 tab label must carry total"
assert "RelativeSizeSpan(" in xa, "v1318 tab count must be smaller"
assert '{"people", "按人"}, {"todo", "待办"},' in xa, "v1318 other tabs must stay"
assert 'fab.setText("教它记一件事")' in xa, "v1318 floating pill must stay"
assert '"+ 教它记"' not in xa, "v1318 top teach label must stay gone"
assert "migratePointsToMemory1316" in ss, "v1318 migration must stay"
assert "runUnifyResplit1316" in ns, "v1318 resplit must stay"
assert "stripSuffixes1316" in xe, "v1318 strip+merge must stay"
assert "UNIFIED_GROUPS" in xe, "v1318 eight groups must stay"
print("V1318 SRC memory-page-full-redesign OK")
V1318SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1318 source check failed"; exit 1; }
echo "v1318 source assertions OK"
# v1318 dex check：页签/状态条/选择器/悬浮 pill/设置两行文案在
# dex 里，顶栏「+ 教它记」那串不许再在 dex 里。
python3 - "$OUT" <<'V1318DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
for s in ["全部条目", "待办未完", "待你确认",
          "教它记一件事", "全部类", "全部类 ▾",
          "关于记忆本", "清空记忆本", "我的喜好"]:
    assert s.encode("utf-8") in dex, "v1318 dex must contain: " + s
    print("V1318 DEX present=%s OK" % s)
assert "+ 教它记".encode("utf-8") not in dex, "v1318 dex must NOT contain top teach label"
print("V1318 DEX absent=+ 教它记 OK")
V1318DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1318 dex check failed"; exit 1; }
echo "v1318 dex assertions OK"
# v1319 source assertions（提示词同步记忆本八组＋自学习侧同步＋
# 自我补充停了；wei 2026-12-19 00:03 点修、00:04 定自我补充停了）：
# ① AiPrompts 九份提示词同步八组（MEMORY_DEFAULT 全文、六处取用口
# 径、SELFLEARN_JUDGE）；② 迁移 rev 1319 九对标志、NS 在 1286 之
# 后调；③ 自学习判定读 group、八组校验、归不进的进其他；
# ④ discoverGap 空转、addEvidence 补小类那段撤掉；⑤ MemorySub
# 注释按八组改；⑥ 学习与隐私行改名；⑦ 五域喜好层与铁规矩不动。
python3 - <<'V1319SRC_EOF'
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
ap = read("AiPrompts.java")
ss = read("SelfSupplement.java")
ms = read("MemorySub.java")
xe = read("XinyuEnhActivity.java")
ns = read("NotificationService.java")
xenh = read("XinyuEnh.java")
# 提示词默认区（迁移函数之前）里旧七大类零命中。
defs = ap[:ap.index("public static int migrateXinyu1248Defaults")]
for s in ["七大类", "七个大类", "按人/习惯", "五选一",
          "在五大类下补小类", "巡检只读日常", "下班提醒只读位置",
          "只读位置·家/公司/常去的店", "取件待办配对位置",
          "习惯六档"]:
    assert s not in defs, "v1319 source: old prompt %s still in defaults" % s
print("V1319 SRC absent=AiPrompts-defaults:old-seven OK")
# 八组齐全 + 取用口径新词在。
for s in ["按新记忆本八个组加小类整理记忆",
          "八个组是：衣、食、住、行、娱乐、待办、人、其他",
          "新记忆本八个组",
          "巡检只读住·家、住·作息、食·常点、娱乐·常听",
          "下班提醒只读行·公司、行·出行、食·饮食/常点、娱乐·常听",
          "人读家人/朋友/同学/同事，住读作息/健康，食读饮食，行读出行，娱乐读运动",
          "只读住·家、行·公司/常去的店/出行",
          "只读住·家、住·作息、人·家人、食·饮食/常点、娱乐·常听",
          "取件待办配对行·常去的服务点",
          "习惯按内容分进衣食住行娱乐",
          "位置六档：家/公司/常去的店/常去的服务点/常去的休闲地/其他地点（按内容分进住或行",
          "日常六档：作息/饮食/运动/出行/健康/其他日常（按内容分进衣食住行娱乐，分不进的进其他",
          "group 字段只说明它属于八组里的哪一组，不改变存放位置",
          "支出/收入仍归账本，不进八个组"]:
    assert s in defs, "v1319 source: %s missing from defaults" % s
print("V1319 SRC present=AiPrompts-defaults:eight-groups OK")
# 旧词只许留在迁移标志里（全文件计数）。
assert ap.count("七大类") == 1, "v1319 source: 七大类 must survive only as migration old marker"
assert ap.count("五选一") == 1, "v1319 source: 五选一 must survive only as migration old marker"
print("V1319 SRC count=AiPrompts:old-markers-only OK")
# 判定提示词：八组 ugroup + 只许现有小类 + 不许提议新小类。
for s in ["八选一", "只许从现有小类", "归不进的进其他，不许提议新小类",
          "组按内容分：住的进住", "行的进行", "只有 App 本身",
          "的归常用APP"]:
    assert s in defs, "v1319 source: judge %s missing" % s
assert 'group\\":\\"食' in defs, "v1319 source: judge example must use group"
assert 'domain\\":\\"食' not in defs, "v1319 source: judge example must not use domain"
# 喜好五域与铁规矩不动。
for s in ["喜好分衣食住行娱乐五大类（固定五个，不开新大类）",
          "每类六小项是", "常买记购买周期", "标题只留关键信息、无金额",
          "自我学习和自我优化就是一个东西"]:
    assert s in defs, "v1319 source: %s must stay" % s
print("V1319 SRC present=AiPrompts:judge-eight-groups+taste-five OK")
# 迁移 1319：函数在 + NS 在 1286 之后调 + rev 1319。
assert "migrateXinyu1319Defaults" in ap, "v1319 source: AiPrompts missing migrateXinyu1319Defaults"
assert "migrateXinyu1319Defaults" in ns, "v1319 source: NS must call migrateXinyu1319Defaults"
assert ns.index("migrateXinyu1286Defaults(this)") < ns.index("migrateXinyu1319Defaults(this)"), "v1319 source: migrate 1319 must run after 1286"
assert ">= 1319" in ap and "aiPromptDefaultsRev\", 1319" in ap, "v1319 source: rev 1319 must be set"
print("V1319 SRC present=migrate-1319 OK")
# 自学习判定链：读 group、八组校验、归不进的进其他、不跳过。
assert 'd.optString("group", "")' in ss, "v1319 source: judge must read group"
assert "isValidUgroup(group)" in ss, "v1319 source: judge group must be validated by isValidUgroup"
assert 'group = "其他";' in ss, "v1319 source: unclassifiable must fall to 其他"
assert "SelfSupp judge skip no-domain" not in ss, "v1319 source: no-domain skip must be gone"
assert "isKnownSub" in ss, "v1319 source: isKnownSub must exist"
assert ss.count("addEvidence(ctx,") == 1, "v1319 source: only judge path may call addEvidence"
assert "registerCustomSub(ctx," not in ss, "v1319 source: no registerCustomSub call"
# discoverGap 空转（方法在、体为空）。
dg = ss[ss.index("public static String discoverGap"):]
dg = dg[:dg.index("domainForTopic")]
assert 'return "";' in dg and "addEvidence" not in dg, "v1319 source: discoverGap must be empty"
assert "自我补充停了" in ss, "v1319 source: stop note must be in SelfSupplement"
print("V1319 SRC present=SelfSupplement:judge-eight-groups+stop OK")
# MemorySub 注释按八组改。
for s in ["七大类不动", "七大类存储", "七大类条目", "七大类里原有的小类"]:
    assert s not in ms, "v1319 source: old comment %s still in MemorySub" % s
assert "七大类已并成八个组" in ms and "自我补充停了" in ms, "v1319 source: MemorySub v1319 notes missing"
# 学习与隐私行改名。
assert "自我学习（自我补充）" not in xe, "v1319 source: old learn row title must be gone"
assert "自己发现缺口，归不进的进其他" in xe, "v1319 source: new learn row subtitle missing"
# ugroup 写路在（八组校验方法在 XinyuEnh）。
assert "UNIFIED_GROUPS" in xenh and "isValidUgroup" in xenh, "v1319 source: XinyuEnh ugroup helpers must stay"
print("V1319 SRC present=MemorySub+XinyuEnhActivity+XinyuEnh OK")
V1319SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1319 source check failed"; exit 1; }
echo "v1319 source assertions OK"
# v1319 dex check：新词在，旧词不在。
python3 - "$OUT" <<'V1319DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist()
               if n.endswith(".dex"))
for s in ["新记忆本八个组", "八个组是", "归不进的进其他",
          "八选一", "migrateXinyu1319Defaults",
          "自己发现缺口，归不进的进其他"]:
    assert s.encode("utf-8") in dex, "v1319 dex must contain: " + s
    print("V1319 DEX present=%s OK" % s)
for s in ["七个大类", "按人/习惯/位置/日常", "在五大类下补小类"]:
    assert s.encode("utf-8") not in dex, "v1319 dex must NOT contain: " + s
    print("V1319 DEX absent=%s OK" % s)
V1319DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1319 dex check failed"; exit 1; }
echo "v1319 dex assertions OK"
# v1320 source assertions（APP 主页心语反馈卡，只做这一件
# 事；照预览 xin-yu-fan-kui-qia-yu-lan 逐项对）：
# ① 卡在周结卡下面、总览卡上面（插入顺序）；
# ② 卡上是最新一条没评过的心语原文 + 时间·题材·话题
#    + 「这条心语怎么样？」+ 三个按钮（有用青绿描边
#    pill、没用/别再提这类灰字）；
# ③ 点一个按钮记一次反馈（与反馈学习页同效：fbStats/
#    静默名单/历史条目标反馈），换下一条；
# ④ 没的可评卡收起来（GONE）；⑤ 同一题材评满 3 次停
#    问（fbStats 有用+没用计数）；⑥ 点「别再提这类」
#    那类不再出卡；⑦ 面板版不要（BubbleWindow 里无
#    反馈卡代码）；⑧ 反馈学习页不动。
python3 - <<'V1320SRC_EOF'
src = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(src + n, encoding="utf-8").read()
ma = read("MainActivity.java")
xa = read("XinyuEnhActivity.java")
bw = read("BubbleWindow.java")
# ① 位置：周结卡下面、总览卡上面。
i_rev = ma.index("settingsRoot.addView(reviewCard1257);")
i_fb = ma.index("fbCard1320 = buildFeedbackCard1320();")
i_ov = ma.index("sixOverviewCard = buildOverviewCard();")
assert i_rev < i_fb < i_ov, "v1320 card must sit between review card and overview card"
assert "settingsRoot.addView(fbCard1320);" in ma, "v1320 card must be added to home root"
assert "refreshFeedbackCard1320();" in ma, "v1320 card must be refreshed"
# 回首页刷新：refreshSixHome 里在 refreshReviewCard1257 之后。
i_six = ma.index("private void refreshSixHome()")
assert "refreshFeedbackCard1320();" in ma[i_six:i_six + 1200], "v1320 home refresh must call refreshFeedbackCard1320"
# ② 卡面元素齐全。
for s in ["buildFeedbackCard1320", "fbText1320", "fbMeta1320",
          "fbRemain1320", "fbProg1320", "fbTs1320", "fbTopic1320",
          "FB_STOP_AFTER_1320 = 3", "FB_TEAL_D_1320",
          "这条心语怎么样？", "条没评",
          "已评 ", "评满就不再问这类",
          "还有 ", " · 题材 · "]:
    assert s in ma, "v1320 card must contain: " + s
# 三个按钮：文案 + 权重（预览：有用 1.05 / 没用 0.85 /
# 别再提这类 1.3）+ 有用是青绿描边 pill。
assert '"有用", "good"' in ma, "v1320 useful button must exist"
assert '"没用", "bad"' in ma, "v1320 useless button must exist"
assert '"别再提这类", "silence"' in ma, "v1320 silence button must exist"
assert "1.05f" in ma and "0.85f" in ma and "1.3f" in ma, "v1320 button weights must match preview"
assert "setStroke(Math.max(1, dp(1)), PILL_TEAL)" in ma, "v1320 useful button must be teal-outlined pill"
# ③ 记反馈与换下一条。
assert "onFbRate1320" in ma, "v1320 rate handler must exist"
assert "XinyuEnh.noteFeedback" in ma, "v1320 must record fbStats"
assert "XinyuEnh.silenceTopic" in ma, "v1320 silence must silence topic"
assert "XinyuEnh.markHistoryFeedback" in ma, "v1320 must mark history feedback"
i_rate = ma.index("private void onFbRate1320")
assert "refreshFeedbackCard1320();" in ma[i_rate:i_rate + 2500], "v1320 rate must refresh to next item"
# ④ 没的可评收起来。
i_ref = ma.index("private void refreshFeedbackCard1320()")
ref_body = ma[i_ref:i_ref + 4500]
assert "setVisibility(View.GONE)" in ref_body, "v1320 must hide card when nothing askable"
assert "XinyuFbCard1320 hide: no askable" in ref_body, "v1320 hide must log"
# ⑤ 同一题材评满 3 次停问（fbStats 有用+没用）。
assert "ratedCount1320" in ma, "v1320 rated-count helper must exist"
i_pick = ma.index("private org.json.JSONObject pickFeedback1320(")
pick_body = ma[i_pick:i_pick + 2500]
assert "ratedCount1320(topic) >= FB_STOP_AFTER_1320" in pick_body, "v1320 pick must skip topics rated 3 times"
assert "isTopicSilent" in pick_body, "v1320 pick must skip silenced topics"
assert 'o.optString("feedback").isEmpty()' in pick_body, "v1320 pick must skip rated entries"
assert "optInt(\"good\", 0) + o.optInt(\"bad\", 0)" in ma, "v1320 rated count must be good+bad"
# ⑥ 别再提这类 → 那类不再出卡（静默名单 + 挑时跳过）。
assert "isTopicSilent" in ma, "v1320 silence check must exist"
# ⑦ 面板版不要：BubbleWindow 里不许有反馈卡代码。
assert "XinyuFbCard1320" not in bw, "v1320 must not touch the panel (BubbleWindow)"
assert "fbCard1320" not in bw, "v1320 must not touch the panel (BubbleWindow)"
assert "buildFeedbackCard1320" not in bw, "v1320 must not touch the panel (BubbleWindow)"
# ⑧ 反馈学习页不动：旧反馈行还在。
assert "这条心语怎么样？" in xa, "v1320 feedback page must keep its ask line"
assert "private void feedbackRow" in xa, "v1320 feedbackRow must stay"
assert "markHistoryFeedback" in xa, "v1320 old page mark must stay"
# ⑨ 挑序：从新到旧（history 末尾最新）。
assert "h.length() - 1" in pick_body, "v1320 pick must scan newest-first"
# ⑩ 其余卡不动：周结/总览 builder 都还在。
assert "buildReviewCard1257" in ma, "v1320 review card must stay"
assert "buildOverviewCard" in ma, "v1320 overview card must stay"
print("V1320 SRC home-feedback-card OK")
V1320SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1320 source check failed"; exit 1; }
echo "v1320 source assertions OK"
# v1320 dex assertions（新卡字符串在 dex 里）：
python3 - "$OUT" <<'V1320DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for s in ["XinyuFbCard1320 show topic=", "XinyuFbCard1320 hide: no askable",
          "XinyuFbCard1320 rated topic=", "这条心语怎么样？",
          "条没评", "评满就不再问这类"]:
    assert s.encode("utf-8") in dex, "v1320 dex must contain: " + s
    print("V1320 DEX present=%s OK" % s)
V1320DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1320 dex check failed"; exit 1; }
echo "v1320 dex assertions OK"
# v1321 dex assertions（已删的介绍文字不在 dex 里，
# 留的口径句与三处新措辞在 dex 里）：
# 注意不做全仓 absent 断言的两处：「借道前无脸唤醒」
# 在 MainActivity 借道体检行另有一处（不在清单内，
# 本版不动）；「面板同步」在 LanSync 等处另有他用。
python3 - "$OUT" <<'V1323DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for s in ["通知气泡 · 保留原通知 · 三入口",
          "它今天干了什么，一眼看完",
          "选免费走免费，选付费走付费",
          "皮肤只是皮肤：通用皮肤不锁任何数值",
          "判定顺序：先看应用名单",
          "开启后普通通知先排队、不弹气泡",
          "横滑每组大卡 · 点选即切换",
          "自动收纳进左侧扇子",
          "它记住的，都在这儿",
          "用 root 只读扫描你装的应用的库",
          "去得多的排前面",
          "按时间倒序 · 最近的在最上面",
          "还没有克隆音色——在下面上传一段自己的声音就能建一个",
          "借用 Aicy 遗留免费通道，不涉及收费项目",
          "当前开放状态由上一版的逐项全开承接而来"]:
    assert s.encode("utf-8") not in dex, "v1321 dex must NOT contain: " + s
    print("V1323 DEX absent=%s OK" % s)
for s in ["局域网同步与共享",
          "借道前后台唤醒",
          "自动收纳进左侧",
          "想到什么就说什么",
          "自己发现缺口，归不进的进其他",
          "同一人连发 3 条，第 3 条突破排队",
          "来电一直照常。微信、QQ 默认突破。",
          "口径：条目永不按时间过期"]:
    assert s.encode("utf-8") in dex, "v1321 dex must contain: " + s
    print("V1323 DEX present=%s OK" % s)
V1323DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1321 dex check failed"; exit 1; }
echo "v1321 dex assertions OK"
# v1323 source assertions（教 picker 改八组＋早报记忆
# 更新接线＋页脚旧名，三样一起）：
# ① 教入口选项就是八组，人走教人表单、待办进 pending、
#    其余进 habits 并记 ugroup；死页同套芯片同步改；
# ② 早报记忆更新合并新条目时把 AI 回包 group 写进
#    元数据 ugroup（只接新条目）；
# ③ 页脚「自我补充开关」改「自我学习开关」。
python3 - <<'V1323TEACH_EOF'
xe = open("/tmp/bb1373-src/com/chenan/flymebobo/XinyuEnhActivity.java", encoding="utf-8").read()
ns = open("/tmp/bb1373-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
ma = open("/tmp/bb1373-src/com/chenan/flymebobo/MemoryActivity.java", encoding="utf-8").read()
rl = open("/tmp/bb1373-src/com/chenan/flymebobo/RootLearn.java", encoding="utf-8").read()
assert "final String[] opts = XinyuEnh.UNIFIED_GROUPS;" in xe, "v1323 teach picker must offer the eight groups"
assert '{"谁是谁", "一件事", "一个习惯"}' not in xe, "v1323 old three-option teach picker must be gone"
assert 'teachThingDialog("pending", "待办")' in xe, "v1323 todo teach path must exist"
assert "private void teachThingDialog(final String group," in xe, "v1323 teachThingDialog must take ugroup"
assert "XinyuEnh.setUgroup(" in xe, "v1323 teach must write ugroup"
assert "自我补充开关" not in xe, "v1323 footer old name must be gone"
assert "自我学习开关" in xe, "v1323 footer new name must be present"
assert "XinyuEnh.UNIFIED_GROUPS.length" in ma, "v1323 dead-page chips must offer the eight groups"
assert "teachUgroup" in ma, "v1323 dead-page must track the picked group"
assert "v1323: 早报记忆更" in ns, "v1323 morning wiring comment must exist"
assert "ug1323" in ns, "v1323 morning wiring variable must exist"
assert "XinyuEnh.setUgroup(this,k,nt,ug1323)" in "".join(ns.split()), "v1323 morning merge must write ugroup"
assert "RootLearn nsenter ok=" in rl, "v1323 RootLearn nsenter must stay (no revert)"
print("V1323 SRC teach/wiring/footer OK")
V1323TEACH_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1323 teach check failed"; exit 1; }
echo "v1323 source assertions OK"
# v1323 dex check：新标题与新页脚文案在 dex 里。
python3 - "$OUT" <<'V1323DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for s in ["教它一件待办", "自我学习开关"]:
    assert s.encode("utf-8") in dex, "v1323 dex must contain: " + s
    print("V1323 DEX present=%s OK" % s)
V1323DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1323 dex check failed"; exit 1; }
echo "v1323 dex assertions OK"
# v1324 source + dex + manifest assertions（打开 App 时
# 探测深链＋变库；每天一轮已撤；dumpsys 读 scheme 已撤）：
# ① AXML 解析器（scheme+host+path 全量）＋打开时探
#    （钩＋显式广播＋接收侧日志）＋Manifest 探（不用
#    dumpsys）＋每天调用已撤＋手动整轮保留；
# ② 预览文案原样（开关副文案／三格数据条／搜索深链区／
#    未测通两句）进源码与 dex，每天那轮旧文案不在；
# ③ OpenProbeReceiver 导出进 manifest。
python3 - <<'V1324SRC_EOF'
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
ra = read("RootAppDb.java")
for good in ["probeOnOpen", "probeDeepLink", "probeDbs",
             "AxmlParser", "saveProbeRecord", "probeRecords",
             "deepLinkEntry", "deepLinkPkgs",
             "RootAppDb probe pkg="]:
    assert good in ra, "v1324 source: RootAppDb must contain: " + good
    print("V1324 SRC present=RootAppDb:" + good + " OK")
# dumpsys 读 scheme 那路已撤：函数名不许再出现。
assert "schemeFromDumpsys" not in ra, "v1324 source: schemeFromDumpsys must be gone from RootAppDb"
print("V1324 SRC absent=RootAppDb:schemeFromDumpsys OK")
# 每天一轮已撤：SelfSupplement 里不许再调 scanRound。
ss = read("SelfSupplement.java")
assert "RootAppDb.scanRound" not in ss, "v1324 source: daily scanRound must be gone from SelfSupplement"
print("V1324 SRC absent=SelfSupplement:RootAppDb.scanRound OK")
# 手动整轮还在（XinyuEnhActivity 的立即检测按钮）。
xe = read("XinyuEnhActivity.java")
assert "RootAppDb.scanRound(" in xe, "v1324 source: manual scanRound must stay in XinyuEnhActivity"
print("V1324 SRC present=XinyuEnhActivity:manual scanRound OK")
# 预览文案原样（开关副文案／三格／搜索深链区／未测通两句）。
for s in ["打开 App 时顺便探深链，同一个开关管",
          "打开即探", "不占 15 个名额",
          "全量", "scheme+host+path",
          "每版本一次", "升级才重探",
          "搜索深链", "打开时探到 · 已存模板",
          "打开时探到 · Manifest 声明：scheme ",
          "声明了但真打不开，不硬编",
          "Manifest 里没声明深链",
          "还没探过，点下面的立即检测",
          "新装的应用打开时自动认出，默认开"]:
    assert s in xe, "v1324 source: preview string missing from XinyuEnhActivity: " + s
    print("V1324 SRC present=XinyuEnhActivity:" + s + " OK")
# 每天那轮的旧文案不许再出现（开关副文案／脚注）。
for s in ["每天一次，只扫变过的库",
          "每天那轮批量扫描还在"]:
    assert s not in xe, "v1324 source: daily-batch copy must be gone from XinyuEnhActivity: " + s
    print("V1324 SRC absent=XinyuEnhActivity:" + s + " OK")
# AXML 解析器：字符串池＋元素流＋VIEW＋data 五属性。
ax = read("AxmlParser.java")
for s in ["0x00080003", "CHUNK_STRING_POOL",
          "android.intent.action.VIEW",
          "scheme", "pathPrefix", "pathPattern",
          "parseManifest", "readZipEntry"]:
    assert s in ax, "v1324 source: AxmlParser must contain: " + s
    print("V1324 SRC present=AxmlParser:" + s + " OK")
# 钩：反射注册 TaskStackListener，抓前台包名。
oh = read("OpenProbeHook.java")
for s in ["registerTaskStackListener",
          "onTaskMovedToFront", "onTaskCreated",
          "OpenProbe listener ok=",
          "ITaskStackListener"]:
    assert s in oh, "v1324 source: OpenProbeHook must contain: " + s
    print("V1324 SRC present=OpenProbeHook:" + s + " OK")
# 接收器：接收侧日志＋调 probeOnOpen。
opr = read("OpenProbeReceiver.java")
for s in ["OPEN_PROBE", "OpenProbe recv pkg=",
          "RootAppDb.probeOnOpen"]:
    assert s in opr, "v1324 source: OpenProbeReceiver must contain: " + s
    print("V1324 SRC present=OpenProbeReceiver:" + s + " OK")
# XposedEntry 里装钩。
x = read("XposedEntry.java")
assert "OpenProbeHook.install" in x, "v1324 source: XposedEntry must install OpenProbeHook"
print("V1324 SRC present=XposedEntry:OpenProbeHook.install OK")
V1324SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1324 source check failed"; exit 1; }
echo "v1324 source assertions OK"
# v1324 dex check：预览新文案＋探针日志串在 dex 里，
# 每天那轮旧文案不在 dex 里。
python3 - "$OUT" <<'V1324DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for s in ["打开 App 时顺便探深链，同一个开关管",
          "搜索深链", "打开时探到 · 已存模板",
          "OpenProbe recv pkg=",
          "RootAppDb probe pkg=",
          "RootAppDb deeplink pkg="]:
    assert s.encode("utf-8") in dex, "v1324 dex must contain: " + s
    print("V1324 DEX present=%s OK" % s)
assert "每天一次，只扫变过的库".encode("utf-8") not in dex, "v1324 dex must NOT contain daily-batch switch copy"
print("V1324 DEX absent=daily-batch switch copy OK")
V1324DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1324 dex check failed"; exit 1; }
echo "v1324 dex assertions OK"
# v1324 manifest check：OpenProbeReceiver 导出。
python3 - <<'V1324MAN_EOF'
man = open("/tmp/bb1373-apktool/AndroidManifest.xml", encoding="utf-8").read()
assert 'android:exported="true" android:name=".OpenProbeReceiver"' in man, "v1324 manifest: OpenProbeReceiver must be exported"
assert "com.chenan.flymebobo.OPEN_PROBE" in man, "v1324 manifest: OPEN_PROBE action must be declared"
print("V1324 MANIFEST OpenProbeReceiver exported OK")
V1324MAN_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1324 manifest check failed"; exit 1; }
echo "v1324 manifest assertions OK"
# v1325 source + dex assertions（推荐卡 5 分钟自动取消；
# wei 2026-12-19 03:28 定：进队 5 分钟没人点就自动撤，
# 时钟从进队开始算；取代测试卡插队首／跳过被拦队首）：
# ① offer() 现打 ts；offeredAt（ts 优先，旧卡从 id 末尾
# 毫秒数取，取不到算过期）；读队即清过期，App 进程落盘、
# SystemUI 只内存过滤；② 安静时段门、测试卡绕行、答完
# 30 秒抑制、MAX_QUEUE=3、FIFO 都不动；③ 只有
# RecoCard.java 一个文件动（范围锁由离线测试脚本验）。
python3 - <<'V1325SRC_EOF'
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
rc = read("RecoCard.java")
for good in ["EXPIRE_MS = 5 * 60 * 1000L",
             "public long ts = 0;",
             'o.put("ts", c.ts);',
             'c.ts = o.optLong("ts", 0);',
             "c.ts = System.currentTimeMillis();",
             "offeredAt(JSONObject o)",
             "Long.parseLong(id.substring(i))",
             "1000000000000L",
             "if (at <= 0) return true;",
             "now - at >= EXPIRE_MS",
             '"RecoCard expire id="',
             "pruneExpired(JSONArray a,",
             "pruneAndMaybePersist(",
             "isAppProcess()",
             "/proc/self/cmdline",
             "saveQueue(ctx, kept);",
             "bumpSeq(ctx);",
             "MAX_QUEUE = 3"]:
    assert good in rc, "v1325 source: RecoCard must contain: " + good
    print("V1325 SRC present=RecoCard:" + good + " OK")
assert rc.count("pruneAndMaybePersist(ctx") >= 2, "v1325 source: queue() must prune on both mirror and prefs branches"
print("V1325 SRC present=queue() prunes both branches OK")
# BubbleWindow 不动规则：安静时段门、测试卡绕行、答完
# 30 秒抑制都在（v1325 不碰这三处）。
bw = read("BubbleWindow.java")
for good in ["inQuietHours(c)", "isTestCard(peeked)",
             "recoSuppressed = c.id;", "now - recoAt > 30000"]:
    assert good in bw, "v1325 source: BubbleWindow must keep: " + good
    print("V1325 SRC present=BubbleWindow:" + good + " OK")
# RootLearn / 探测链 / v1323 三样不动（只读断言，不改回归）。
rl = read("RootLearn.java")
assert "RootLearn nsenter ok=" in rl, "v1325 source: RootLearn nsenter must stay"
print("V1325 SRC present=RootLearn:nsenter OK")
V1325SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1325 source check failed"; exit 1; }
echo "v1325 source assertions OK"
python3 - "$OUT" <<'V1325DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
assert "RecoCard expire id=".encode("utf-8") in dex, "v1325 dex must contain the expire log string"
print("V1325 DEX present=RecoCard expire id= OK")
V1325DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1325 dex check failed"; exit 1; }
echo "v1325 dex assertions OK"
# v1326 source + dex assertions（手动教深链＋Gap A＋手动优先守卫；
# wei 2026-12-19 03:29 定，预览 shou-dong-jiao-shen-lian-yu-lan）：
# ① 手动教 UI 在自动检测页（未测通行入口、三格表单、
# 实时拼地址、试一下、保存、改/删、三色标记、优先顺序行）；
# ② probeOnOpenInner 调 learnFromRealLinks；③ 探测写点
# 守卫手动模板；④ 每天那轮不加回来（v1324 块已断言）。
python3 - <<'V1326SRC_EOF'
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
ra = read("RootAppDb.java")
for good in ["isManualDeepLink(Context ctx,",
             "saveManualDeepLink(Context ctx,",
             "deleteDeepLink(Context ctx,",
             "composeManualTemplate(String scheme,",
             "validateManual(String scheme,",
             '"manual", versionCodeOf(ctx, pkg));',
             "learnFromRealLinks(ctx);\n            String linkStatus",
             '"RootAppDb deeplink skip manual"',
             '" skip manual pkg="',
             '"RootAppDb manual deeplink pkg="',
             '"RootAppDb manual deeplink reject"',
             '"RootAppDb manual deeplink delete"']:
    assert good in ra, "v1326 source: RootAppDb must contain: " + good
    print("V1326 SRC present=RootAppDb:" + good + " OK")
# learnFromRealLinks 只在两处调：手动整轮与打开时探。
assert ra.count("learnFromRealLinks(ctx);") == 2, "v1326 source: learnFromRealLinks must be called from scanRound and probeOnOpenInner"
print("V1326 SRC present=learnFromRealLinks called twice OK")
xe = read("XinyuEnhActivity.java")
for good in ["手动教一个", "已测通 · 手动教的",
             "已测通 · 真实链接学的", "已测通 · Manifest 测通",
             "优先顺序", "手动教的", "探测到的", "内置表",
             "dlTeachForm1326", "dlTeachPkg1326",
             "你手动教的，记下来一直用",
             "VIOLET1326", "BLUE1326"]:
    assert good in xe, "v1326 source: XinyuEnhActivity must contain: " + good
    print("V1326 SRC present=XinyuEnhActivity:" + good + " OK")
# v1325 5 分钟取消不动。
rc = read("RecoCard.java")
assert "EXPIRE_MS = 5 * 60 * 1000L" in rc, "v1326 source: RecoCard expire must stay"
print("V1326 SRC present=RecoCard:expire OK")
V1326SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1326 source check failed"; exit 1; }
echo "v1326 source assertions OK"
python3 - "$OUT" <<'V1326DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
assert "RootAppDb manual deeplink".encode("utf-8") in dex, "v1326 dex must contain the manual deeplink log string"
print("V1326 DEX present=RootAppDb manual deeplink OK")
V1326DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1326 dex check failed"; exit 1; }
echo "v1326 dex assertions OK"
# v1327 source + dex assertions（充电樱花树＋插上心语现编一句；
# wei 2026-12-19 04:09 定，预览 chong-dian-ying-hua-shu-yu-lan）：
# ① ChargingAnimView 按预览重写（三段 0.95/3.35/4.25s、38 瓣、
# 归一化树骨架、炸开心 0.63/0.30）；② ChargePlugLine 新文件
# （battery-plug、固定句「开始充电了」、claim 账、polish 链）；
# ③ batteryTick 插上边沿调 fire；④ nudgeSpeakOn 与 topicOf
# 把 battery-plug 归进充电提醒组；⑤ v1326/v1325 不动。
python3 - <<'V1327SRC_EOF'
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
ca = read("ChargingAnimView.java")
for good in ["T_GROW_MS = 950L", "T_BURST_MS = 3350L",
             "T_END_MS = 4250L", "PETAL_COUNT = 38",
             "BURST_CX_FRAC = 0.63f", "BURST_CY_FRAC = 0.30f",
             "buildScene(", "branchGeom(", "petalPos(",
             "radialVel(", "0xFFFDA4C0", "BRANCH_PTS",
             "整体炸开消散"]:
    assert good in ca, "v1327 source: ChargingAnimView must contain: " + good
    print("V1327 SRC present=ChargingAnimView:" + good + " OK")
assert "PETAL_COUNT = 22" not in ca, "v1327 source: old 22-petal code must be gone"
print("V1327 SRC present=ChargingAnimView:old-22-gone OK")
cp = read("ChargePlugLine.java")
for good in ['KIND = "battery-plug"',
             'FIXED_TEXT = "开始充电了"',
             '"batteryPlugLastMs"', 'CLAIM_WINDOW_MS = 10000L',
             "xinyuLocalGate(ctx)", "timingGateBlocked(ctx)",
             "sendPolishPrep(ctx, KIND,", 'FIXED_TEXT, "",',
             "sendSceneFlash(ctx, KIND,",
             "recordHistory(ctx, KIND,"]:
    assert good in cp, "v1327 source: ChargePlugLine must contain: " + good
    print("V1327 SRC present=ChargePlugLine:" + good + " OK")
mr = read("MorningReceiver.java")
for good in ["ChargePlugLine.fire(ctx, pct);",
             "kind == null && charging && !lastCharging"]:
    assert good in mr, "v1327 source: MorningReceiver must contain: " + good
    print("V1327 SRC present=MorningReceiver:" + good + " OK")
bw = read("BubbleWindow.java")
assert '"battery-plug".equals(kind)' in bw, "v1327 source: BubbleWindow nudgeSpeakOn must cover battery-plug"
print("V1327 SRC present=BubbleWindow:battery-plug OK")
xe = read("XinyuEnh.java")
assert 'case "battery-plug": return "充电提醒";' in xe, "v1327 source: XinyuEnh topicOf must map battery-plug to 充电提醒"
print("V1327 SRC present=XinyuEnh:battery-plug OK")
# v1326 手动教深链与 v1325 五分钟取消不动。
ra = read("RootAppDb.java")
assert "isManualDeepLink(Context ctx," in ra, "v1327 source: v1326 manual deeplink must stay"
print("V1327 SRC present=RootAppDb:v1326 OK")
rc = read("RecoCard.java")
assert "EXPIRE_MS = 5 * 60 * 1000L" in rc, "v1327 source: RecoCard expire must stay"
print("V1327 SRC present=RecoCard:expire OK")
V1327SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1327 source check failed"; exit 1; }
echo "v1327 source assertions OK"
python3 - "$OUT" <<'V1327DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for good in ["battery-plug", "XinyuBattery plug fired pct=",
             "开始充电了"]:
    assert good.encode("utf-8") in dex, "v1327 dex must contain: " + good
    print("V1327 DEX present=" + good + " OK")
V1327DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1327 dex check failed"; exit 1; }
echo "v1327 dex assertions OK"
# v1328 source + dex assertions（推荐卡看推荐来源，只有附近推荐才走地图；
# wei 2026-12-19 04:59 定）：
# ① 店卡分支 recoApp 优先（来源 App 非高德时走来源 App kind=shop，
# 来源是高德或无来源时按场景走）；② 诊断「推荐店」测试带
# recoApp=美团；③ 补货分支（渠道不明默认走淘宝搜）不动；
# ④ v1327/v1326/v1325 不动。
python3 - <<'V1328SRC_EOF'
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
rc = read("RecoCard.java")
for good in ["shopKindPkgFor(String scene,",
             '"shop", recoApp};',
             '"navi", PKG_AMAP};',
             '"shop", PKG_MEITUAN};']:
    assert good in rc, "v1328 source: RecoCard must contain: " + good
    print("V1328 SRC present=RecoCard:" + good + " OK")
ns = read("NotificationService.java")
for good in ['"RecoCard shop src pkg="',
             "RecoCard.shopKindPkgFor(scene, recoApp);",
             "c.pkg = shopKp[1];",
             "v1288 旧口径",
             "渠道不明默认走淘宝搜"]:
    assert good in ns, "v1328 source: NotificationService must contain: " + good
    print("V1328 SRC present=NotificationService:" + good + " OK")
assert "PKG_AMAP : RecoCard.PKG_MEITUAN" not in ns, "v1328 source: old shop-visit hardcode ternary must be gone"
print("V1328 SRC present=NotificationService:old-ternary-gone OK")
mr = read("MorningReceiver.java")
for good in ["recoApp = RecoCard.PKG_MEITUAN;",
             "v1328: 这条测试场景是美团点单习惯"]:
    assert good in mr, "v1328 source: MorningReceiver must contain: " + good
    print("V1328 SRC present=MorningReceiver:" + good + " OK")
# v1327 充电樱花树与 v1326 手动教与 v1325 五分钟取消不动。
ca = read("ChargingAnimView.java")
assert "PETAL_COUNT = 38" in ca, "v1328 source: v1327 sakura tree must stay"
print("V1328 SRC present=ChargingAnimView:v1327 OK")
ra = read("RootAppDb.java")
assert "isManualDeepLink(Context ctx," in ra, "v1328 source: v1326 manual deeplink must stay"
print("V1328 SRC present=RootAppDb:v1326 OK")
assert "EXPIRE_MS = 5 * 60 * 1000L" in rc, "v1328 source: RecoCard expire must stay"
print("V1328 SRC present=RecoCard:expire OK")
V1328SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1328 source check failed"; exit 1; }
echo "v1328 source assertions OK"
python3 - "$OUT" <<'V1328DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for good in ["RecoCard shop src pkg=", "shopKindPkgFor"]:
    assert good.encode("utf-8") in dex, "v1328 dex must contain: " + good
    print("V1328 DEX present=" + good + " OK")
V1328DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1328 dex check failed"; exit 1; }
echo "v1328 dex assertions OK"
# v1329 source + dex assertions（按习惯推荐：地图美食＋歌剧风格体系＋AI 联网搜最新＋美食习惯料接线）。
python3 - <<'V1329SRC_EOF'
import os
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
sr = read("StyleReco.java")
for good in ["MIN_SONGS = 20", "MIN_DRAMAS = 5",
             "SHARE_MIN = 30", "FAV_WEIGHT = 3",
             "RECENT_DAYS = 30", "MIX_EVERY = 5",
             "抒情慢歌", "摇滚", "民谣", "说唱", "古风",
             "电子", "轻音乐", "爵士蓝调", "经典老歌",
             "悬疑犯罪", "古装武侠", "都市职场", "喜剧",
             "爱情", "动作", "科幻", "家庭伦理", "战争谍战",
             "动画动漫", "综艺纪录片",
             "tryClaimDailyPick", "noteFeedback",
             "pickFoodPoi", "dishForShop",
             "pickLatest", "nextPick"]:
    assert good in sr, "v1329 source: StyleReco must contain: " + good
    print("V1329 SRC present=StyleReco:" + good + " OK")
mr = read("MorningReceiver.java")
for good in ["EXTRA_STYLE = \"style\"",
             "evalDrama(Context ctx,",
             "scDrama(ctx, places)",
             "attachStylePick(ctx, r,",
             "mealPoiPick(ctx, poi[0])",
             "StyleReco.dishForShop(ctx,",
             "\"drama\".equals(kind)? \"drama\"",
             "\"food\".equals(kind)? \"meal\"",
             "act=next", "act=dislike",
             "sceneFiredDay_drama"]:
    assert good in mr, "v1329 source: MorningReceiver must contain: " + good
    print("V1329 SRC present=MorningReceiver:" + good + " OK")
ns = read("NotificationService.java")
for good in ["EXTRA_STYLE",
             "sceneFullMaterial()",
             "StyleReco.freshSongTitles(fullMat)",
             "StyleReco.freshDramaTitles(fullMat)",
             "RecoCard skip listen: already heard",
             "RecoCard skip drama: already watched",
             "RecoCard skip meal:",
             "AiPrompts.KEY_DRAMA",
             "AiPrompts.SHOW_DEFAULT",
             "StyleReco.pickedToday("]:
    assert good in ns, "v1329 source: NotificationService must contain: " + good
    print("V1329 SRC present=NotificationService:" + good + " OK")
ap = read("AiPrompts.java")
assert "KEY_DRAMA =" in ap, "v1329 source: AiPrompts must contain KEY_DRAMA"
print("V1329 SRC present=AiPrompts:KEY_DRAMA OK")
assert "SHOW_DEFAULT =" in ap, "v1329 source: AiPrompts must contain SHOW_DEFAULT"
print("V1329 SRC present=AiPrompts:SHOW_DEFAULT OK")
assert "风格推荐" in ap, "v1329 source: AiPrompts must contain style instruction"
print("V1329 SRC present=AiPrompts:style-instruction OK")
rc = read("RecoCard.java")
assert "public String style = \"\";" in rc, "v1329 source: RecoCard.Card must contain style field"
print("V1329 SRC present=RecoCard:style-field OK")
bw = read("BubbleWindow.java")
for good in ["换一首", "换一部", "不感兴趣",
             "putExtra(\"style\", c.style"]:
    assert good in bw, "v1329 source: BubbleWindow must contain: " + good
    print("V1329 SRC present=BubbleWindow:" + good + " OK")
xe = read("XinyuEnh.java")
for good in ["setStyleMeta(Context ctx,",
             "isStyleEntry(Context ctx,",
             "saveMemMetaPublic(Context ctx,"]:
    assert good in xe, "v1329 source: XinyuEnh must contain: " + good
    print("V1329 SRC present=XinyuEnh:" + good + " OK")
xa = read("XinyuEnhActivity.java")
for good in ["buildStyleSection1329(detail)",
             "isStyleEntry(this, me.group,",
             "deleteStyleConclusion("]:
    assert good in xa, "v1329 source: XinyuEnhActivity must contain: " + good
    print("V1329 SRC present=XinyuEnhActivity:" + good + " OK")
xc = read("XinyuCls.java")
assert "NEW_DRAMA = \"drama\"" in xc, "v1329 source: XinyuCls must contain NEW_DRAMA"
print("V1329 SRC present=XinyuCls:NEW_DRAMA OK")
assert "追剧推荐" in xc, "v1329 source: XinyuCls must contain drama name"
print("V1329 SRC present=XinyuCls:drama-name OK")
ms = read("MemorySub.java")
assert "\"watch\".equals(clsId)" in ms, "v1329 source: MemorySub must contain watch branch"
print("V1329 SRC present=MemorySub:watch OK")
mf = read("MemoryFacts.java")
assert "playedSongs(" in mf, "v1329 source: MemoryFacts must contain playedSongs"
print("V1329 SRC present=MemoryFacts:playedSongs OK")
ra = read("RootAppDb.java")
assert "allDishWords(" in ra, "v1329 source: RootAppDb must contain allDishWords"
print("V1329 SRC present=RootAppDb:allDishWords OK")
ma = read("MainActivity.java")
for good in ["\"drama\", \"推荐剧", "\"food\", \"附近美食"]:
    assert good in ma, "v1329 source: MainActivity must contain: " + good
    print("V1329 SRC present=MainActivity:" + good + " OK")
# v1329 不碰联盟接口：源码里不许出现联盟/淘宝联盟/美团联盟字样。
for n in ["StyleReco.java", "MorningReceiver.java",
          "NotificationService.java", "AiPrompts.java"]:
    s = read(n)
    assert "美团联盟" not in s and "淘宝联盟" not in s, "v1329 source: no alliance APIs in " + n
print("V1329 SRC absent=alliance OK")
V1329SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1329 source check failed"; exit 1; }
echo "v1329 source assertions OK"
python3 - "$OUT" <<'V1329DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for good in ["StyleReco", "tryClaimDailyPick", "pickFoodPoi",
             "sceneFiredDay_drama", "追剧推荐", "换一首",
             "不感兴趣", "最新可推"]:
    assert good.encode("utf-8") in dex, "v1329 dex must contain: " + good
    print("V1329 DEX present=" + good + " OK")
V1329DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1329 dex check failed"; exit 1; }
echo "v1329 dex assertions OK"
# v1330 source + dex assertions（AI 补标：信号词认不出的歌/剧走分析通道补标）。
python3 - <<'V1330SRC_EOF'
import os
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
sr = read("StyleReco.java")
for good in ["AITAG_BATCH = 10", "AITAG_ROUNDS = 3",
             "AITAG_UNSURE_DAYS = 30",
             "tagSongWithAi", "tagDramaWithAi",
             "parseAiTags", "untaggedForAi",
             "needsAiTag", "loadAiTags", "saveAiTags",
             "aiTagKey", "aiTagged"]:
    assert good in sr, "v1330 source: StyleReco must contain: " + good
    print("V1330 SRC present=StyleReco:" + good + " OK")
ap = read("AiPrompts.java")
assert "KEY_STYLE_AITAG =" in ap, "v1330 source: AiPrompts must contain KEY_STYLE_AITAG"
print("V1330 SRC present=AiPrompts:KEY_STYLE_AITAG OK")
assert "STYLE_AITAG_DEFAULT =" in ap, "v1330 source: AiPrompts must contain STYLE_AITAG_DEFAULT"
print("V1330 SRC present=AiPrompts:STYLE_AITAG_DEFAULT OK")
assert "认不准" in ap, "v1330 source: AiPrompts must contain unsure rule"
print("V1330 SRC present=AiPrompts:unsure-rule OK")
ns = read("NotificationService.java")
for good in ["ACTION_STYLE_AITAG_ASK",
             "runStyleAiTag(", "runStyleAiTagKind(",
             "buildStyleAiTagPrompt(", "handleStyleAiTagAsk(",
             "MultiApi.FN_ANALYSIS"]:
    assert good in ns, "v1330 source: NotificationService must contain: " + good
    print("V1330 SRC present=NotificationService:" + good + " OK")
mr = read("MorningReceiver.java")
assert "needsAiTag(ctx, kind)" in mr, "v1330 source: MorningReceiver must ask NS for AI tags"
print("V1330 SRC present=MorningReceiver:aiTag-ask OK")
assert "ACTION_STYLE_AITAG_ASK" in mr, "v1330 source: MorningReceiver must send the aiTag ask"
print("V1330 SRC present=MorningReceiver:ask-action OK")
V1330SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1330 source check failed"; exit 1; }
echo "v1330 source assertions OK"
python3 - "$OUT" <<'V1330DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for good in ["StyleAiTag", "parseAiTags", "STYLE_AITAG_ASK"]:
    assert good.encode("utf-8") in dex, "v1330 dex must contain: " + good
    print("V1330 DEX present=" + good + " OK")
V1330DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1330 dex check failed"; exit 1; }
echo "v1330 dex assertions OK"
# v1331 source + dex assertions（打开时探改走 SceneRelay
# 触发＋注册结果双记；钩的注册尝试留着，接收器与探针
# 内核不动）：
# ① OpenProbeHook：logResult 双记（FileLog＋Log.i），
#    三处注册结果都走 logResult；fireProbe 公共入口
#    （10 秒同包去重＋跳过本 App＋显式广播）；钩的
#    proxy 调 fireProbe；
# ② ImmersiveSceneGuard：refresh 的包名变化块里调
#    fireProbe（只在变化时，不在每轮扫描里）；
# ③ 接收器与探针内核不动（OPEN_PROBE＋recv 日志＋
#    probeOnOpen＋5 分钟同版本去重）。
python3 - <<'V1331SRC_EOF'
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
oh = read("OpenProbeHook.java")
for good in ["logResult", "android.util.Log",
             'Log.i("flymebobo"',
             "OpenProbe listener ok=",
             "public static void fireProbe(Context ctx,",
             "com.chenan.flymebobo\".equals(pkg)",
             "now - sLastMs < 10000",
             "OpenProbeReceiver.ACTION_OPEN_PROBE",
             "fireProbe(app, pkg)"]:
    assert good in oh, "v1331 source: OpenProbeHook must contain: " + good
    print("V1331 SRC present=OpenProbeHook:" + good + " OK")
assert oh.count("logResult(") >= 4, "v1331 source: logResult must be defined + called on all three outcomes"
print("V1331 SRC logResult-call-sites OK")
assert "FileLog.i(\"OpenProbe listener" not in oh, "v1331 source: listener results must go through logResult, not FileLog directly"
print("V1331 SRC absent=OpenProbeHook:direct-FileLog-listener OK")
assert "registerTaskStackListener" in oh, "v1331 source: listener registration attempt must stay"
print("V1331 SRC present=OpenProbeHook:registration-attempt OK")
assert "onForeground" not in oh, "v1331 source: old onForeground must be replaced by fireProbe"
print("V1331 SRC absent=OpenProbeHook:onForeground OK")
isg = read("ImmersiveSceneGuard.java")
assert "OpenProbeHook.fireProbe(app, lastPickedPkg);" in isg, "v1331 source: SceneRelay must fire probe on picked change"
print("V1331 SRC present=ImmersiveSceneGuard:fireProbe-on-picked-change OK")
i = isg.index("if (!lastPickedPkg.equals(pickedTrackPkg)) {")
j = isg.index("relayScanIfChanged(kind);", i)
body = isg[i:j]
assert "OpenProbeHook.fireProbe(app, lastPickedPkg);" in body, "v1331 source: fireProbe must sit inside the picked-change block (not on every scan)"
print("V1331 SRC fireProbe-inside-change-block OK")
opr = read("OpenProbeReceiver.java")
for good in ["OPEN_PROBE", "OpenProbe recv pkg=",
             "RootAppDb.probeOnOpen"]:
    assert good in opr, "v1331 source: OpenProbeReceiver must stay: " + good
    print("V1331 SRC present=OpenProbeReceiver:" + good + " OK")
ra = read("RootAppDb.java")
for good in ["public static void probeOnOpen(",
             "probeOnOpenInner",
             "5 * 60 * 1000"]:
    assert good in ra, "v1331 source: probe kernel must stay: " + good
    print("V1331 SRC present=RootAppDb:" + good + " OK")
V1331SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1331 source check failed"; exit 1; }
echo "v1331 source assertions OK"
python3 - "$OUT" <<'V1331DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for good in ["fireProbe", "OpenProbe listener ok=",
             "OpenProbe recv pkg=", "RootAppDb probe pkg="]:
    assert good.encode("utf-8") in dex, "v1331 dex must contain: " + good
    print("V1331 DEX present=" + good + " OK")
V1331DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1331 dex check failed"; exit 1; }
echo "v1331 dex assertions OK"
# v1332 source + dex assertions（魅族音乐系统应用例外＋
# 探针跳过记原因）：
# ① RootAppDb：PKG_MEIZU_MUSIC 常量＋isSystemApp 例外
#    行，且例外行在 sSysPkgs 分支与 PM 回落之前（两条
#    路都短路）；探针/整轮/每 App 开关三处调用点仍走
#    isSystemApp（例外由此流到三处）；其余包规则不动
#    （isSkippedPkg 仍只含微信/支付宝）；
# ② probeOnOpenInner：七道早退门各记一行 probe skip
#    原因；原 probe / probe fail 行不动。
python3 - <<'V1332SRC_EOF'
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
ra = read("RootAppDb.java")
for good in ["PKG_MEIZU_MUSIC",
             '"com.meizu.media.music"',
             "if (PKG_MEIZU_MUSIC.equals(pkg)) return false;",
             "RootAppDb probe skip pkg=",
             "reason=switches-off",
             "reason=skipped-pkg",
             "reason=system-app",
             "reason=app-disabled",
             "reason=no-version",
             "reason=recent-probe",
             "reason=already-probing"]:
    assert good in ra, "v1332 source: RootAppDb must contain: " + good
    print("V1332 SRC present=RootAppDb:" + good + " OK")
# exception must short-circuit BOTH branches of isSystemApp
i = ra.index("if (PKG_MEIZU_MUSIC.equals(pkg)) return false;")
assert i < ra.index("if (sSysPkgs != null) {", i), "v1332 source: exception must precede the sSysPkgs branch"
assert i < ra.index("getApplicationInfo(pkg, 0)", i), "v1332 source: exception must precede the PM fallback"
print("V1332 SRC exception-before-both-branches OK")
# the three call sites still gate through the single choke point
for good in ["if (isSystemApp(ctx, pkg)) return;",
             "if (isSystemApp(ctx, pkg)) continue;",
             "if (isSystemApp(ctx, pkg)) return false;"]:
    assert good in ra, "v1332 source: call site must still use isSystemApp: " + good
    print("V1332 SRC present=call-site:" + good + " OK")
# no other package gets an exception; skip list unchanged
assert "com.meizu" not in ra[ra.index("public static boolean isSkippedPkg"):ra.index("public static boolean isAppEnabled")], "v1332 source: music must not enter the skip list"
print("V1332 SRC absent=isSkippedPkg:music OK")
# original probe / probe-fail lines stay
for good in ['FileLog.i("RootAppDb probe pkg="',
             'FileLog.i("RootAppDb probe fail pkg="']:
    assert good in ra, "v1332 source: probe lines must stay: " + good
    print("V1332 SRC present=probe-lines:" + good + " OK")
V1332SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1332 source check failed"; exit 1; }
echo "v1332 source assertions OK"
python3 - "$OUT" <<'V1332DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for good in ["RootAppDb probe skip pkg=",
             "reason=system-app",
             "reason=switches-off",
             "com.meizu.media.music"]:
    assert good.encode("utf-8") in dex, "v1332 dex must contain: " + good
    print("V1332 DEX present=" + good + " OK")
V1332DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1332 dex check failed"; exit 1; }
echo "v1332 dex assertions OK"
# v1333 source + dex assertions（系统框架钩：system_server
# 里钩 startActivity，全 App 自动学深链）
python3 - <<'V1333SRC_EOF'
import sys
src = "/tmp/bb1373-src/com/chenan/flymebobo/"
xe = open(src + "XposedEntry.java", encoding="utf-8").read()
fh = open(src + "FrameworkStartHook.java", encoding="utf-8").read()
ul = open(src + "UriLearn.java", encoding="utf-8").read()
ra = open(src + "RootAppDb.java", encoding="utf-8").read()
opr = open(src + "OpenProbeReceiver.java", encoding="utf-8").read()
# XposedEntry: two entry points, both call install once
for good in ["onSystemServerStarting(",
             "FrameworkStartHook.install(this);",
             '"android".equals(pkg)']:
    assert good in xe, "v1333 source: XposedEntry must contain: " + good
    print("V1333 SRC present=XposedEntry:" + good + " OK")
# FrameworkStartHook: choke points + fail-open + privacy + queue
for good in ["ActivityTaskManagerService",
             "ActivityStarter",
             "startActivity",
             "execute",
             "ExceptionMode.PROTECTIVE",
             "chain.proceed()",
             "UriLearn.scrubUri(",
             "ACTION_CAPTURED_URI",
             "ArrayBlockingQueue",
             "mContext",
             "FrameworkStartHook bind ok="]:
    assert good in fh, "v1333 source: FrameworkStartHook must contain: " + good
    print("V1333 SRC present=FrameworkStartHook:" + good + " OK")
# never blocks or modifies: no setReturnValue / proceedWith in the hook
assert "setReturnValue" not in fh, "v1333 source: hook must never rewrite the call result"
assert "proceedWith" not in fh, "v1333 source: hook must never re-run the call with changed args"
print("V1333 SRC absent=hook-must-not-rewrite OK")
# UriLearn: derivation verbatim + privacy filter
for good in ['if (!lowPath.contains("search")) return null;',
             '"q".equals(k)',
             '"keyword".equals(k)',
             "SENSITIVE_KEYS",
             "looksLikeCredential",
             "isInterestingUri"]:
    assert good in ul, "v1333 source: UriLearn must contain: " + good
    print("V1333 SRC present=UriLearn:" + good + " OK")
# RootAppDb: delegates + captured-uri entry, old derivation gone
for good in ["return UriLearn.schemeOf(url);",
             "return UriLearn.searchTemplateFromUrl(url);",
             "public static void learnCapturedUri(",
             "isManualDeepLink(ctx, pkg)",
             "FrameworkCapture deeplink pkg="]:
    assert good in ra, "v1333 source: RootAppDb must contain: " + good
    print("V1333 SRC present=RootAppDb:" + good + " OK")
assert 'if (c <= 0) return null;\n        String s = url.substring(0, c).trim()' not in ra, "v1333 source: old schemeOf body must be gone (delegated)"
print("V1333 SRC absent=old-schemeOf-body OK")
# OpenProbeReceiver: new action, old action untouched
for good in ["ACTION_CAPTURED_URI",
             "FrameworkCapture recv pkg=",
             "RootAppDb.learnCapturedUri(appCtx, pkg, uri);",
             "ACTION_OPEN_PROBE"]:
    assert good in opr, "v1333 source: OpenProbeReceiver must contain: " + good
    print("V1333 SRC present=OpenProbeReceiver:" + good + " OK")
V1333SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1333 source check failed"; exit 1; }
echo "v1333 source assertions OK"
python3 - "$OUT" <<'V1333DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for good in ["FrameworkStartHook",
             "FRAMEWORK_CAPTURE",
             "FrameworkStartHook bind ok=",
             "FrameworkCapture deeplink pkg=",
             "ActivityTaskManagerService",
             "ActivityStarter"]:
    assert good.encode("utf-8") in dex, "v1333 dex must contain: " + good
    print("V1333 DEX present=" + good + " OK")
V1333DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1333 dex check failed"; exit 1; }
echo "v1333 dex assertions OK"
# v1334 source + dex assertions（推荐卡「打开」跟普通通知同步
# 打开方式：MiniWindow 单一实现＋scope.list 加 system）
python3 - <<'V1334SRC_EOF'
import sys
src = "/tmp/bb1373-src/com/chenan/flymebobo/"
mw = open(src + "MiniWindow.java", encoding="utf-8").read()
bw = open(src + "BubbleWindow.java", encoding="utf-8").read()
mr = open(src + "MorningReceiver.java", encoding="utf-8").read()
xe = open(src + "XposedEntry.java", encoding="utf-8").read()
scope = open("/home/hatch/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed/scope.list", encoding="utf-8").read()
# MiniWindow: single implementation of the windowed-open channel
for good in ["public static boolean startActivity(",
             "public static android.os.Bundle makeFreeformOptions(",
             "public static boolean prepareFlymeMiniWindow(",
             "public static void clearFlymeMiniWindow(",
             "setLaunchWindowingMode",
             "setStartWindowMode",
             "RecoCard openIntent fg pkg=",
             "clearFlymeMiniWindow(ctx, pkg)",
             "prepareFlymeMiniWindow(ctx, pkg)"]:
    assert good in mw, "v1334 source: MiniWindow must contain: " + good
    print("V1334 SRC present=MiniWindow:" + good + " OK")
assert mw.count("android.content.Context appCtx = ctx == null ? null") == 4, \
    "v1334 source: appCtx resolution must be a body statement in all 4 MiniWindow methods"
print("V1334 SRC MiniWindow appCtx resolution x4 OK")
# BubbleWindow: delegates to MiniWindow, recoOpenDirect follows miniwindow,
# no second copy of the Flyme logic.
# v1345 supersedes v1334 here: play branch no longer stays fullscreen
# (wei 2026-12-19 20:20 「全部统一」) — it must pass miniwindow too.
# v1353 supersedes the call form: openIntent now takes the fresh
# mini value + target pkg (openIntent(it, mini, c.pkg/p.pkg)) —
# the rule is unchanged (open follows the setting), only the
# pkg has to come along so the Flyme small-window path is taken.
for good in ["MiniWindow.startActivity(app, intent,",
             "MiniWindow.makeFreeformOptions(",
             "openIntent(it, mini, c.pkg)",
             "openIntent(it, mini, p.pkg)",
             "RecoCard open direct mode="]:
    assert good in bw, "v1334 source: BubbleWindow must contain: " + good
    print("V1334 SRC present=BubbleWindow:" + good + " OK")
for bad in ["private boolean prepareFlymeMiniWindow",
            "private void clearFlymeMiniWindow",
            "private android.os.Bundle makeFreeformOptions"]:
    assert bad not in bw, "v1334 source: BubbleWindow must not keep a second copy: " + bad
    print("V1334 SRC absent=BubbleWindow second copy:" + bad + " OK")
assert "openIntent(it, false)" not in bw, "v1345 source: play branch must not hardcode fullscreen (v1334 rule superseded)"
print("V1345 SRC absent=play branch fullscreen OK")
# MorningReceiver (v1345: open AND play pass miniwindow now; v1334's
# play-passes-false is superseded), no raw starts
for good in ["MiniWindow.startActivity(",
             "FeatureFlags.miniwindow)",
             "RecoCard open mode=",
             "RecoCard launch pkg="]:
    assert good in mr, "v1334 source: MorningReceiver must contain: " + good
    print("V1334 SRC present=MorningReceiver:" + good + " OK")
assert "openRecoPlan(ctx, p, c, false)" not in mr, "v1345 source: play deep-link must not hardcode fullscreen"
assert "launchAppPkg(ctx, pkg, false)" not in mr, "v1345 source: play fallback launch must not hardcode fullscreen"
print("V1345 SRC absent=MorningReceiver play fullscreen OK")
assert "ctx.startActivity(it);" not in mr, "v1334 source: no raw startActivity left in MorningReceiver card paths"
print("V1334 SRC absent=raw startActivity in MorningReceiver OK")
# XposedEntry: framework-hook main path intact (no package name involved)
for good in ["onSystemServerStarting(",
             "FrameworkStartHook.install(this);"]:
    assert good in xe, "v1334 source: XposedEntry must contain: " + good
    print("V1334 SRC present=XposedEntry:" + good + " OK")
# scope.list: original 6 + system (what makes the v1333 framework hook load)
have = [ln.strip() for ln in scope.splitlines() if ln.strip()]
for good in ["com.android.systemui", "com.meizu.media.music",
             "com.meizu.voiceassistant", "com.meizu.flyme.launcher",
             "com.flyme.sceneengine", "com.flyme.ai.taskagent",
             "system"]:
    assert good in have, "v1334 source: scope.list must contain: " + good
    print("V1334 SRC present=scope.list:" + good + " OK")
assert len(have) == 7, "v1334 source: scope.list must have exactly 7 entries (v1364 removes com.tencent.mm)"
print("V1334 SRC scope.list count=7 OK")
V1334SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1334 source check failed"; exit 1; }
echo "v1334 source assertions OK"
python3 - "$OUT" <<'V1334DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for good in ["MiniWindow",
             "RecoCard open mode=",
             "RecoCard launch pkg=",
             "RecoCard open direct mode="]:
    assert good.encode("utf-8") in dex, "v1334 dex must contain: " + good
    print("V1334 DEX present=" + good + " OK")
scope = z.read("META-INF/xposed/scope.list").decode("utf-8")
have = [ln.strip() for ln in scope.splitlines() if ln.strip()]
assert "system" in have, "v1334 dex/apk: scope.list in APK must contain system"
assert len(have) == 7, "v1334 dex/apk: scope.list in APK must have exactly 7 entries (v1364 removes com.tencent.mm)"
print("V1334 APK scope.list has system + original 6 OK")
V1334DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1334 dex check failed"; exit 1; }
echo "v1334 dex assertions OK"
# v1335 source + functional + dex assertions（探针解析器
# 偏移修法：AxmlParser.attrString 里 attributeStart
# 是相对 attrExt 起点（chunk 内 +16）的偏移，不是
# 相对 chunk 起点；旧码 off + attrStart 读偏 16 字
# 节，parseManifest 对任何 Manifest 都返回 0 个
# filter，探针永远报「Manifest 里没声明深链」）：
# ① 源码断言（build copy）：修后行在位、旧行不在；
# ② 功能断言：拿真 12.2.0 Manifest（75,056 字节，
#    与 aapt2 验过同一份）跑模块自己的解析器，修后
#    须得 11 个 filter、meizu-music 的 host 须含
#    playback/qqmusiclite/search/radar/display；
#    阴性对照：把修法改回旧码，须得 0 个 filter；
# ③ dex 断言：AxmlParser 类在包里。
grep -q 'int base = off + 16 + attrStart;' $SRC/com/chenan/flymebobo/AxmlParser.java \
  || { echo "ASSERT FAIL: v1335 fixed attr base missing"; exit 1; }
if grep -q 'int base = off + attrStart;' $SRC/com/chenan/flymebobo/AxmlParser.java; then
  echo "ASSERT FAIL: v1335 old attr base must be gone"; exit 1;
fi
echo "v1335 source assertions OK"
MANIFEST1220=$HOME/workspace/research_notes/meizu-1220/axml-test/AndroidManifest-1220.xml
[ -f "$MANIFEST1220" ] || { echo "ASSERT FAIL: v1335 12.2.0 manifest missing: $MANIFEST1220"; exit 1; }
[ "$(stat -c %s "$MANIFEST1220")" = "75056" ] || { echo "ASSERT FAIL: v1335 manifest size must be 75056"; exit 1; }
rm -rf /tmp/bb1335-axml-test && mkdir -p /tmp/bb1335-axml-test/fixed /tmp/bb1335-axml-test/buggy /tmp/bb1335-axml-test/classes-fixed /tmp/bb1335-axml-test/classes-buggy
cp $SRC/com/chenan/flymebobo/AxmlParser.java /tmp/bb1335-axml-test/fixed/
cp $SRC/com/chenan/flymebobo/AxmlParser.java /tmp/bb1335-axml-test/buggy/
sed -i 's/int base = off + 16 + attrStart;/int base = off + attrStart;/' /tmp/bb1335-axml-test/buggy/AxmlParser.java
grep -q 'int base = off + attrStart;' /tmp/bb1335-axml-test/buggy/AxmlParser.java \
  || { echo "ASSERT FAIL: v1335 buggy control not reverted"; exit 1; }
cat > /tmp/bb1335-axml-test/Test1335.java <<'V1335TEST_EOF'
import com.chenan.flymebobo.AxmlParser;
import java.nio.file.*;
import java.util.List;
public class Test1335 {
    public static void main(String[] a) throws Exception {
        byte[] b = Files.readAllBytes(Paths.get(a[0]));
        List<AxmlParser.Filter> fs = AxmlParser.parseManifest(b);
        System.out.println("filters=" + fs.size());
        for (AxmlParser.Filter f : fs) {
            for (AxmlParser.Data d : f.datas) {
                System.out.println("scheme=" + d.scheme + " host=" + d.host);
            }
        }
    }
}
V1335TEST_EOF
$JDK/bin/javac -encoding UTF-8 -d /tmp/bb1335-axml-test/classes-fixed /tmp/bb1335-axml-test/fixed/AxmlParser.java /tmp/bb1335-axml-test/Test1335.java \
  || { echo "ASSERT FAIL: v1335 fixed parser compile failed"; exit 1; }
$JDK/bin/javac -encoding UTF-8 -d /tmp/bb1335-axml-test/classes-buggy /tmp/bb1335-axml-test/buggy/AxmlParser.java /tmp/bb1335-axml-test/Test1335.java \
  || { echo "ASSERT FAIL: v1335 buggy control compile failed"; exit 1; }
$JDK/bin/java -cp /tmp/bb1335-axml-test/classes-fixed Test1335 "$MANIFEST1220" > /tmp/bb1335-axml-test/fixed.out
$JDK/bin/java -cp /tmp/bb1335-axml-test/classes-buggy Test1335 "$MANIFEST1220" > /tmp/bb1335-axml-test/buggy.out
python3 - /tmp/bb1335-axml-test/fixed.out /tmp/bb1335-axml-test/buggy.out <<'V1335FUNC_EOF'
import sys
fixed = open(sys.argv[1], encoding="utf-8").read().splitlines()
buggy = open(sys.argv[2], encoding="utf-8").read().splitlines()
assert fixed[0] == "filters=11", "v1335 fixed parser must return 11 filters, got: " + fixed[0]
schemes, hosts = set(), set()
for ln in fixed[1:]:
    kv = dict(p.split("=", 1) for p in ln.split(" ") if "=" in p)
    if kv.get("scheme") not in (None, "null"):
        schemes.add(kv["scheme"])
    if kv.get("host") not in (None, "null"):
        hosts.add(kv["host"])
assert "meizu-music" in schemes, "v1335 fixed parser must find scheme meizu-music"
for h in ["playback", "qqmusiclite", "search", "radar", "display"]:
    assert h in hosts, "v1335 fixed parser must find host " + h
assert buggy[0] == "filters=0", "v1335 buggy control must return 0 filters, got: " + buggy[0]
print("V1335 FUNC fixed=11 filters meizu-music hosts playback/qqmusiclite/search/radar/display OK; buggy=0 OK")
V1335FUNC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1335 functional check failed"; exit 1; }
echo "v1335 functional assertions OK"
python3 - "$OUT" <<'V1335DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
assert b"AxmlParser" in dex, "v1335 dex must contain AxmlParser"
print("V1335 DEX present=AxmlParser OK")
V1335DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1335 dex check failed"; exit 1; }
echo "v1335 dex assertions OK"
# v1337 source + functional + dex assertions（歌/视频直放
# 接进推荐）：
# ① 源码断言（build copy）：MediaPlay 新文件在位（挑模板/
#    拼链接/解析 AI 回包/随机抽/ID 缓存/池子）；RootAppDb
#    声明列表与直放模板存取在位（declaredLinks/playTemplate/
#    savePlayTemplate/saveDeclaredLinks/mergeDeepLinkEntry，
#    saveDeepLinkEx 改并入不整条 new 掉）；探针读到 Manifest
#    就存声明列表；NS 直放管线在位（ACTION_MEDIA_ID_ASK/
#    handleMediaIdAsk/requestMediaPlayId/runMediaPlayPipeline/
#    classifyDeeplinks/WebIdLookup.search，均走 FN_ANALYSIS；
#    v1344：askMediaId 已删，老卡「放」也走网页查 ID）；四处
#    推荐卡触发在位（maybeOfferRecoCard 歌/视频、mention
#    歌/视频、习惯循环歌、MR「换一首」托广播）；MR 诊断
#    随机测试在位（songplay/videoplay＋recoDirectPlayTest）；
#    两处「放」直达档放行在位（BubbleWindow 面板侧与
#    MorningReceiver App 侧 mode=direct）；诊断页两行在位；
#    AiPrompts 两键在位；
# ② 功能断言（离线，AI 回包用 stub——真 AI 不进断言）：
#    (a) 歌：AI 分类 stub 认出魅族播放模板，AI 回 songmid
#        001L1lqm4UAdyo → 直放链接正好是 meizu-music://
#        qqmusiclite?action=play_music&songmid=
#        001L1lqm4UAdyo；魅族声明里没有 video/song 段，
#        直接挑须回 null（走 AI 分类，不猜）；
#    (b) AI 回空/非法 ID、无模板 → playUriOrNull 回 null
#        （回落到搜索/续队列）；
#    (c) 视频：Bilibili 声明里 host=video 直接挑出
#        bilibili://video/{id}，拼 BV 号得 bilibili://
#        video/BV1xx411c7mD；AI 分类 stub 解析正确；
#    (d) 随机抽：30 次抽 5 条池子，抽到的去重后多于 1
#        条（不固定同一条），抽到的都在池子里，空池回
#        null；
#    (e) v1336 代码上必失败：MediaPlay.java 不在源码里
#        时本块第一步即 FAIL（新文件不存在＝旧版）；
# ③ dex 断言：MediaPlay 类在包里。
python3 - <<'V1337SRC_EOF'
import os
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    p = base + n
    assert os.path.isfile(p), "v1337 source: missing file " + n
    return open(p, encoding="utf-8").read()
mp = read("MediaPlay.java")
for frag in ["pickDirectPlayTemplate", "composePlayUri",
             "parseMediaId", "parseClassifyReply",
             "randomPick", "getCachedId", "saveCachedId",
             "songPool", "videoPool", "flymebobo_mediaids",
             "KIND_SONG", "KIND_VIDEO", "playUriOrNull",
             "declaredFromFilters", "declaredToText",
             "jsonStringField"]:
    assert frag in mp, "v1337 source: MediaPlay missing " + frag
    print("V1337 SRC present=MediaPlay:%s OK" % frag)
ra = read("RootAppDb.java")
for frag in ["playTemplate", "savePlayTemplate",
             "saveDeclaredLinks", "declaredLinks",
             "mergeDeepLinkEntry",
             "saveSearchTemplateIfAbsent",
             "declaredVc", "playVc", "playSrc"]:
    assert frag in ra, "v1337 source: RootAppDb missing " + frag
    print("V1337 SRC present=RootAppDb:%s OK" % frag)
# saveDeepLinkEx 须并入旧条目（不再整条 new 掉）。
i = ra.index("private static void saveDeepLinkEx")
j = ra.index("private static void mergeDeepLinkEntry", i)
body = ra[i:j]
assert "links.optJSONObject(pkg)" in body, "v1337 source: saveDeepLinkEx must merge into existing entry"
print("V1337 SRC saveDeepLinkEx=merge OK")
# 探针读到 Manifest 就存声明列表。
i = ra.index("private static String probeDeepLink(")
j = ra.index("private static final class DbProbeResult", i)
body = ra[i:j]
assert "saveDeclaredLinks(ctx, pkg," in body, "v1337 source: probe must save declared list"
print("V1337 SRC probe=saves-declared OK")
ns = read("NotificationService.java")
for frag in ["ACTION_MEDIA_ID_ASK", "handleMediaIdAsk",
             "requestMediaPlayId", "runMediaPlayPipeline",
             "classifyDeeplinks", "WebIdLookup.search",
             "reportMediaPlayTest", "fireMediaPlayUri"]:
    assert frag in ns, "v1337 source: NS missing " + frag
    print("V1337 SRC present=NS:%s OK" % frag)
# 管线走分析通道（classify、挑歌与 reco 三处；v1344：
# askMediaId 已删，ID 改走网页查＋AI 挑歌）。
i = ns.index("private void runMediaPlayPipeline")
j = ns.index("private void reportMediaPlayTest", i)
body = ns[i:j]
assert body.count("MultiApi.FN_ANALYSIS") >= 2, "v1337 source: pipeline must call analysis channel twice (classify + id)"
print("V1337 SRC pipeline=analysis-channel OK")
# 合成的直放链接记进 App 链接账（面板侧 direct 档的来源）。
assert "RecoCard.saveLink(ctx, title, kind, pkg, uri);" in ns, "v1337 source: pipeline must save composed link"
print("V1337 SRC pipeline=saves-link OK")
# 四处推荐卡触发。
for frag in ["requestMediaPlayId(c.kind, c.name,",
             "requestMediaPlayId(\"video\", show,",
             "requestMediaPlayId(\"song\", song,",
             "requestMediaPlayId(kind, name,"]:
    assert frag in ns, "v1337 source: reco trigger missing " + frag
    print("V1337 SRC trigger=%s OK" % frag)
mr = read("MorningReceiver.java")
for frag in ["recoDirectPlayTest", "sendMediaIdAsk",
             "\"songplay\"", "\"videoplay\"",
             "sendMediaRecoAsk", "ACTION_MEDIA_RECO_ASK"]:
    assert frag in mr, "v1337 source: MR missing " + frag
    print("V1337 SRC present=MR:%s OK" % frag)
# v1341: 诊断随机测试不再从池子抽——recoDirectPlayTest
# 里不许出现 songPool/videoPool/randomPickPick 与
# sendMediaIdAsk（池子本身还在，真实推荐流与 v1339
# 过滤不动；换一首那路仍走 sendMediaIdAsk）。
i = mr.index("private static void recoDirectPlayTest")
j = mr.index("private static void sendMediaRecoAsk", i)
body = mr[i:j]
for frag in ["songPool", "videoPool", "randomPickPick",
             "sendMediaIdAsk"]:
    assert frag not in body, "v1337 source: diag must not draw from pool: " + frag
print("V1337 SRC diag=no-pool OK")
# MR「换一首」托广播。
assert "sendMediaIdAsk(ctx, nc.kind," in mr, "v1337 source: next must ask NS"
print("V1337 SRC next=asks-NS OK")
# 两处「放」直达档放行。
assert "\"direct\".equals(p.mode)" in mr, "v1337 source: MR play must accept direct"
print("V1337 SRC MR-play=direct OK")
bw = read("BubbleWindow.java")
assert "\"direct\".equals(p.mode)" in bw, "v1337 source: panel play must accept direct"
print("V1337 SRC panel-play=direct OK")
ma = read("MainActivity.java")
for frag in ["\"songplay\"", "\"videoplay\"",
             "recotest_songplay", "recotest_videoplay"]:
    assert frag in ma, "v1337 source: diag rows missing " + frag
    print("V1337 SRC present=diag:%s OK" % frag)
ap = read("AiPrompts.java")
for frag in ["KEY_MEDIA_ID", "KEY_DEEPLINK_CLASSIFY",
             "MEDIA_ID_DEFAULT",
             "DEEPLINK_CLASSIFY_DEFAULT"]:
    assert frag in ap, "v1337 source: AiPrompts missing " + frag
    print("V1337 SRC present=AiPrompts:%s OK" % frag)
V1337SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1337 source check failed"; exit 1; }
echo "v1337 source assertions OK"
mkdir -p /tmp/bb1373-mediatest
cat > /tmp/bb1373-mediatest/Test1337.java <<'V1337TEST_EOF'
import com.chenan.flymebobo.MediaPlay;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class Test1337 {
    public static void main(String[] args) {
        // (a) 歌：魅族音乐——声明里没有 video/song 段，
        // 直接挑须回 null（走 AI 分类，不猜）。
        List<MediaPlay.Declared> mz = new ArrayList<>();
        mz.add(new MediaPlay.Declared("meizu-music", "qqmusiclite", ""));
        mz.add(new MediaPlay.Declared("meizu-music", "search", ""));
        mz.add(new MediaPlay.Declared("meizu-music", "playback", ""));
        System.out.println("mzDirect=" + MediaPlay.pickDirectPlayTemplate(mz));
        // AI 分类 stub：认出播放模板 + ID 种类。
        String cls = "{\"search\":\"meizu-music://search?q={q}\",\"play\":\"meizu-music://qqmusiclite?action=play_music&songmid={id}\",\"playIdKind\":\"songmid\"}";
        MediaPlay.Classify c = MediaPlay.parseClassifyReply(cls);
        System.out.println("classifyPlay=" + (c == null ? "null" : c.playTpl));
        System.out.println("classifyKind=" + (c == null ? "null" : c.playIdKind));
        System.out.println("classifySearch=" + (c == null ? "null" : c.searchTpl));
        // AI ID stub：songmid。
        String idReply = "{\"id\":\"001L1lqm4UAdyo\",\"idKind\":\"songmid\"}";
        System.out.println("songUri=" + MediaPlay.playUriOrNull(c == null ? null : c.playTpl, idReply));
        // (a2) 裸 token 与 songmid 单键两种 ID 回包形。
        System.out.println("bareId=" + MediaPlay.playUriOrNull("bilibili://video/{id}", "BV1xx411c7mD"));
        System.out.println("midOnly=" + MediaPlay.playUriOrNull("meizu-music://qqmusiclite?action=play_music&songmid={id}", "{\"songmid\":\"001L1lqm4UAdyo\"}"));
        // (b) 空/非法 ID、无模板 → 回 null（回落）。
        System.out.println("fbEmpty=" + MediaPlay.playUriOrNull("meizu-music://qqmusiclite?action=play_music&songmid={id}", ""));
        System.out.println("fbBraces=" + MediaPlay.playUriOrNull("meizu-music://qqmusiclite?action=play_music&songmid={id}", "{}"));
        System.out.println("fbBad=" + MediaPlay.playUriOrNull("meizu-music://qqmusiclite?action=play_music&songmid={id}", "{\"id\":\"\"}"));
        System.out.println("fbNoTpl=" + MediaPlay.playUriOrNull(null, idReply));
        // (c) 视频：Bilibili 声明里 host=video 直接挑。
        List<MediaPlay.Declared> bili = new ArrayList<>();
        bili.add(new MediaPlay.Declared("bilibili", "forward", "/search"));
        bili.add(new MediaPlay.Declared("bilibili", "video", ""));
        String vtpl = MediaPlay.pickDirectPlayTemplate(bili);
        System.out.println("videoTpl=" + vtpl);
        System.out.println("videoUri=" + MediaPlay.playUriOrNull(vtpl, "{\"id\":\"BV1xx411c7mD\",\"idKind\":\"bvid\"}"));
        String vcls = "{\"search\":\"bilibili://forward/search?q={q}\",\"play\":\"bilibili://video/{id}\",\"playIdKind\":\"bvid\"}";
        MediaPlay.Classify vc = MediaPlay.parseClassifyReply(vcls);
        System.out.println("videoClassifyPlay=" + (vc == null ? "null" : vc.playTpl));
        System.out.println("videoClassifyKind=" + (vc == null ? "null" : vc.playIdKind));
        // (d) 随机抽：30 次抽 5 条池子。
        List<String> pool = new ArrayList<>();
        pool.add("退后"); pool.add("晴天"); pool.add("稻香"); pool.add("夜曲"); pool.add("七里香");
        Set<String> seen = new HashSet<>();
        boolean inPool = true;
        for (int i = 0; i < 30; i++) {
            String p = MediaPlay.randomPick(pool);
            if (p == null || !pool.contains(p)) inPool = false;
            if (p != null) seen.add(p);
        }
        System.out.println("pickDistinct=" + seen.size());
        System.out.println("pickInPool=" + inPool);
        System.out.println("pickEmpty=" + MediaPlay.randomPick(new ArrayList<String>()));
        // (e) ID 合理性。
        System.out.println("plausibleOk=" + MediaPlay.isPlausibleId("001L1lqm4UAdyo"));
        System.out.println("plausibleBad=" + MediaPlay.isPlausibleId("unknown"));
    }
}
V1337TEST_EOF
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -cp "/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  -d /tmp/bb1373-mediatest /tmp/bb1373-mediatest/Test1337.java \
  || { echo "ASSERT FAIL: v1337 harness compile failed"; exit 1; }
$JDK/bin/java -cp "/tmp/bb1373-mediatest:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  Test1337 > /tmp/bb1373-mediatest/out.txt \
  || { echo "ASSERT FAIL: v1337 harness run failed"; exit 1; }
python3 - /tmp/bb1373-mediatest/out.txt <<'V1337FUNC_EOF'
import sys
lines = {}
for ln in open(sys.argv[1], encoding="utf-8").read().splitlines():
    if "=" in ln:
        k, v = ln.split("=", 1)
        lines[k.strip()] = v.strip()
def eq(k, want):
    got = lines.get(k)
    assert got == want, "v1337 func: %s must be %r, got %r" % (k, want, got)
    print("V1337 FUNC %s=%s OK" % (k, got))
# (a) 歌：魅族走 AI 分类模板＋songmid，链接须一字不差。
eq("mzDirect", "null")
eq("classifyPlay", "meizu-music://qqmusiclite?action=play_music&songmid={id}")
eq("classifyKind", "songmid")
eq("classifySearch", "meizu-music://search?q={q}")
eq("songUri", "meizu-music://qqmusiclite?action=play_music&songmid=001L1lqm4UAdyo")
# (a2) 裸 token 与 songmid 单键。
eq("bareId", "bilibili://video/BV1xx411c7mD")
eq("midOnly", "meizu-music://qqmusiclite?action=play_music&songmid=001L1lqm4UAdyo")
# (b) 空/非法 ID、无模板 → 回落。
for k in ["fbEmpty", "fbBraces", "fbBad", "fbNoTpl"]:
    eq(k, "null")
# (c) 视频：Bilibili 直接挑＋拼 BV 号；分类 stub 解析正确。
eq("videoTpl", "bilibili://video/{id}")
eq("videoUri", "bilibili://video/BV1xx411c7mD")
eq("videoClassifyPlay", "bilibili://video/{id}")
eq("videoClassifyKind", "bvid")
# (d) 随机抽：不固定同一条、都在池子里、空池回 null。
d = int(lines.get("pickDistinct", "0"))
assert d >= 2, "v1337 func: pickDistinct must be >= 2, got %d" % d
print("V1337 FUNC pickDistinct=%d OK" % d)
eq("pickInPool", "true")
eq("pickEmpty", "null")
# (e) ID 合理性。
eq("plausibleOk", "true")
eq("plausibleBad", "false")
print("V1337 FUNC song+video+random OK")
V1337FUNC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1337 functional check failed"; exit 1; }
echo "v1337 functional assertions OK"
python3 - "$OUT" <<'V1337DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
assert b"MediaPlay" in dex, "v1337 dex must contain MediaPlay"
print("V1337 DEX present=MediaPlay OK")
V1337DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1337 dex check failed"; exit 1; }
echo "v1337 dex assertions OK"
# v1338 source + functional + dex assertions（已知直放模板
# 直接存 + ID 平台口径）：
# ① 源码断言（build copy）：MediaPlay 已知模板表在位
#    （KnownTpl/KNOWN_TEMPLATES/knownTemplate/composeKnownUri/
#    idPlatformName）；8 家模板与 idKind 齐全，咪咕包名是
#    cmccwm.mobilemusic（不是 com.migu.music）；NS 管线先
#    查已知模板（tpl=known，存进深链记录），已知在先、
#    分类只在未知平台走；v1344：askMediaId 已删，改走网
#    页查 ID，idPlatformName 由诊断推荐提示词用；
# ② 功能断言（离线）：8 家已知模板逐一返回、拼出的链接
#    一字不差（QQ p JSON 整段编码后解码回原 JSON、酷狗
#    hash+歌名、苹果双 ID 缺一不可）；未知包与错包名回
#    null；idPlatformName 魅族音乐→QQ音乐；苹果双 ID 解
#    析；缺 ID/缺歌名/缺第二 ID → 回 null（回落）；
# ③ dex 断言：KnownTpl 类在包里。
python3 - <<'V1338SRC_EOF'
import os
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    p = base + n
    assert os.path.isfile(p), "v1338 source: missing file " + n
    return open(p, encoding="utf-8").read()
mp = read("MediaPlay.java")
for frag in ["knownTemplate", "KNOWN_TEMPLATES",
             "composeKnownUri", "idPlatformName",
             "KnownTpl", "id2Kind"]:
    assert frag in mp, "v1338 source: MediaPlay missing " + frag
    print("V1338 SRC present=MediaPlay:%s OK" % frag)
# 8 家模板与 idKind。
for pkg, tpl, kind in [
    ("com.meizu.media.music",
     "meizu-music://qqmusiclite?action=play_music&songmid={id}",
     "songmid"),
    ("com.tencent.qqmusic",
     "qqmusic://qq.com/media/playSonglist?p=",
     "songmid"),
    ("com.netease.cloudmusic",
     "orpheus://song/{id}", "songid"),
    ("com.kugou.android",
     "kugou://m.kugou.com/playsong?hash={id}&filename={title}",
     "FileHash"),
    ("cn.kuwo.player",
     "kwapp://play?rid={id}", "rid"),
    ("cmccwm.mobilemusic",
     "mgmusic://play?type=song&id={id}", "contentId"),
    ("com.apple.android.music",
     "https://music.apple.com/cn/album/x/{collectionId}?i={id}&autoplay=true",
     "trackId"),
    ("com.luna.music",
     "luna://luna.com/playing?track_id={id}", "track_id"),
]:
    assert ('"%s"' % pkg) in mp, "v1338 source: missing pkg " + pkg
    assert tpl in mp, "v1338 source: missing tpl for " + pkg
    assert ('"%s"' % kind) in mp, "v1338 source: missing idKind " + kind + " for " + pkg
    print("V1338 SRC known=%s OK" % pkg)
# 咪咕包名必须是 cmccwm.mobilemusic，不能是 com.migu.music。
assert "com.migu.music" not in mp, "v1338 source: wrong Migu pkg com.migu.music must not appear"
print("V1338 SRC migu-pkg=cmccwm.mobilemusic OK")
# idPlatformName：魅族音乐→QQ音乐。
assert 'if ("com.meizu.media.music".equals(pkg))' in mp, "v1338 source: idPlatformName Meizu branch missing"
assert 'return "QQ音乐";' in mp, "v1338 source: idPlatformName must return QQ音乐"
print("V1338 SRC idPlatformName=QQ音乐 OK")
ns = read("NotificationService.java")
# 管线先查已知模板，再走存好的/声明/AI 分类。
i = ns.index("private void runMediaPlayPipeline")
j = ns.index("private void reportMediaPlayTest", i)
body = ns[i:j]
assert "knownTemplate(pkg)" in body, "v1338 source: pipeline must check knownTemplate first"
assert "MediaPlay tpl=known" in body, "v1338 source: pipeline must log tpl=known"
assert "wantIdKind" in body, "v1338 source: pipeline must carry wantIdKind"
assert "composeKnownUri(" in body, "v1338 source: pipeline must compose via composeKnownUri"
assert "template, mid, title" in body, "v1338 source: pipeline must pass MediaId+title to compose"
# v1347 (wei 2026-12-19 23:53 定：播过的歌 ID 正确的
# 才缓存本地）：挑完不再写缓存，缓存只发生在播放证实
# 后（MediaPlay.checkPlayConfirm 里）。v1338 那条“管线
# 缓存完整 MediaId (id2)”已被新口径取代。
assert "saveCachedId" not in body, "v1347 source: pipeline must not cache before playback (confirm-only caching)"
assert body.index("knownTemplate(pkg)") < body.index("playTemplate(ctx, pkg)"), "v1338 source: known must precede cached template"
assert body.index("knownTemplate(pkg)") < body.index("classifyDeeplinks(ctx, pkg,"), "v1338 source: known must precede AI classify"
# AI 分类仍在（未知平台的回落），且只在 known==null 时走。
assert "classifyDeeplinks" in body, "v1338 source: classifyDeeplinks must stay as fallback"
assert "else if (known == null)" in body, "v1338 source: classify path must be gated on known==null"
print("V1338 SRC pipeline=known-first OK")
# v1344：askMediaId 已删（老卡「放」改走网页查 ID）；
# idPlatformName 由诊断推荐提示词用（buildRecoPrompt
# 里平台名仍写 QQ音乐）。断言只认它在 NS 里还在用。
assert "MediaPlay.idPlatformName(pkg)" in ns, "v1338 source: idPlatformName must still be used in NS"
print("V1338 SRC idPlatformName=in-use OK")
V1338SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1338 source check failed"; exit 1; }
echo "v1338 source assertions OK"
mkdir -p /tmp/bb1373-mediatest
cat > /tmp/bb1373-mediatest/Test1338.java <<'V1338TEST_EOF'
import com.chenan.flymebobo.MediaPlay;
import java.net.URLDecoder;

public class Test1338 {
    static MediaPlay.MediaId mid(String id, String kind) {
        return new MediaPlay.MediaId(id, kind);
    }
    static MediaPlay.MediaId mid2(String id, String kind, String id2, String kind2) {
        MediaPlay.MediaId m = new MediaPlay.MediaId(id, kind);
        m.id2 = id2;
        m.idKind2 = kind2;
        return m;
    }
    public static void main(String[] args) throws Exception {
        // 8 家已知模板。
        String[] pkgs = {
            "com.meizu.media.music",
            "com.tencent.qqmusic",
            "com.netease.cloudmusic",
            "com.kugou.android",
            "cn.kuwo.player",
            "cmccwm.mobilemusic",
            "com.apple.android.music",
            "com.luna.music",
        };
        for (String p : pkgs) {
            MediaPlay.KnownTpl t = MediaPlay.knownTemplate(p);
            System.out.println("known_" + p + "=" + (t == null ? "null" : t.template + "|" + t.idKind + "|" + t.id2Kind));
        }
        System.out.println("known_unknown=" + MediaPlay.knownTemplate("com.example.unknown"));
        System.out.println("known_wrongMigu=" + MediaPlay.knownTemplate("com.migu.music"));
        // 拼链接。
        MediaPlay.KnownTpl mz = MediaPlay.knownTemplate("com.meizu.media.music");
        System.out.println("mzUri=" + MediaPlay.composeKnownUri(mz.template, mid("001L1lqm4UAdyo", "songmid"), "退后"));
        MediaPlay.KnownTpl qq = MediaPlay.knownTemplate("com.tencent.qqmusic");
        String qqUri = MediaPlay.composeKnownUri(qq.template, mid("001L1lqm4UAdyo", "songmid"), "退后");
        System.out.println("qqUri=" + qqUri);
        String qqP = qqUri.substring(qqUri.indexOf("p=") + 2);
        System.out.println("qqDecodedP=" + URLDecoder.decode(qqP, "UTF-8"));
        System.out.println("qqEncoded=" + qqP.contains("%22"));
        MediaPlay.KnownTpl ne = MediaPlay.knownTemplate("com.netease.cloudmusic");
        System.out.println("neUri=" + MediaPlay.composeKnownUri(ne.template, mid("102066449", "songid"), "退后"));
        MediaPlay.KnownTpl kg = MediaPlay.knownTemplate("com.kugou.android");
        System.out.println("kgUri=" + MediaPlay.composeKnownUri(kg.template, mid("ABCDEF1234567890ABCDEF1234567890", "FileHash"), "退后"));
        System.out.println("kgNoTitle=" + MediaPlay.composeKnownUri(kg.template, mid("ABCDEF1234567890ABCDEF1234567890", "FileHash"), ""));
        MediaPlay.KnownTpl kw = MediaPlay.knownTemplate("cn.kuwo.player");
        System.out.println("kwUri=" + MediaPlay.composeKnownUri(kw.template, mid("123456", "rid"), "退后"));
        MediaPlay.KnownTpl mg = MediaPlay.knownTemplate("cmccwm.mobilemusic");
        System.out.println("mgUri=" + MediaPlay.composeKnownUri(mg.template, mid("60012345678", "contentId"), "退后"));
        MediaPlay.KnownTpl ap = MediaPlay.knownTemplate("com.apple.android.music");
        System.out.println("apUri=" + MediaPlay.composeKnownUri(ap.template, mid2("9876543210", "trackId", "1234567890", "collectionId"), "退后"));
        System.out.println("apNoColl=" + MediaPlay.composeKnownUri(ap.template, mid("9876543210", "trackId"), "退后"));
        System.out.println("apNoTrack=" + MediaPlay.composeKnownUri(ap.template, mid2("", "trackId", "1234567890", "collectionId"), "退后"));
        MediaPlay.KnownTpl qs = MediaPlay.knownTemplate("com.luna.music");
        System.out.println("qsUri=" + MediaPlay.composeKnownUri(qs.template, mid("track123", "track_id"), "退后"));
        // 回落。
        System.out.println("fbNullMid=" + MediaPlay.composeKnownUri(mz.template, null, "退后"));
        System.out.println("fbEmptyId=" + MediaPlay.composeKnownUri(mz.template, mid("", "songmid"), "退后"));
        System.out.println("fbNullTpl=" + MediaPlay.composeKnownUri(null, mid("001L1lqm4UAdyo", "songmid"), "退后"));
        // idPlatformName。
        System.out.println("platMeizu=" + MediaPlay.idPlatformName("com.meizu.media.music"));
        System.out.println("platQQ=" + MediaPlay.idPlatformName("com.tencent.qqmusic"));
        System.out.println("platNetEase=" + MediaPlay.idPlatformName("com.netease.cloudmusic"));
        System.out.println("platKugou=" + MediaPlay.idPlatformName("com.kugou.android"));
        // 苹果双 ID 解析。
        MediaPlay.MediaId a1 = MediaPlay.parseMediaId("{\"collectionId\":\"1234567890\",\"trackId\":\"9876543210\"}");
        System.out.println("apParse1=" + (a1 == null ? "null" : a1.id + "|" + a1.id2));
        MediaPlay.MediaId a2 = MediaPlay.parseMediaId("{\"id\":\"9876543210\",\"idKind\":\"trackId\",\"collectionId\":\"1234567890\"}");
        System.out.println("apParse2=" + (a2 == null ? "null" : a2.id + "|" + a2.id2));
        MediaPlay.MediaId a3 = MediaPlay.parseMediaId("{\"collectionId\":\"1234567890\"}");
        System.out.println("apParse3=" + (a3 == null ? "null" : a3.id + "|" + a3.id2));
        // 单 ID 解析不受双 ID 分支影响。
        MediaPlay.MediaId s1 = MediaPlay.parseMediaId("{\"id\":\"001L1lqm4UAdyo\",\"idKind\":\"songmid\"}");
        System.out.println("singleParse=" + (s1 == null ? "null" : s1.id + "|" + s1.idKind + "|" + s1.id2));
        // 回归：trackId 只出现在 idKind 的值里时，不能把
        // 下一个键的值误读成 trackId（jsonStringField 修法）。
        MediaPlay.MediaId s2 = MediaPlay.parseMediaId("{\"id\":\"9876543210\",\"idKind\":\"trackId\"}");
        System.out.println("trackKindOnly=" + (s2 == null ? "null" : s2.id + "|" + s2.idKind + "|" + s2.id2));
    }
}
V1338TEST_EOF
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -cp "/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  -d /tmp/bb1373-mediatest /tmp/bb1373-mediatest/Test1338.java \
  || { echo "ASSERT FAIL: v1338 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  Test1338 > /tmp/bb1373-mediatest/out.txt \
  || { echo "ASSERT FAIL: v1338 harness run failed"; exit 1; }
python3 - /tmp/bb1373-mediatest/out.txt <<'V1338FUNC_EOF'
import sys
lines = {}
for ln in open(sys.argv[1], encoding="utf-8").read().splitlines():
    if "=" in ln:
        k, v = ln.split("=", 1)
        lines[k.strip()] = v.strip()
def eq(k, want):
    got = lines.get(k)
    assert got == want, "v1338 func: %s must be %r, got %r" % (k, want, got)
    print("V1338 FUNC %s=%s OK" % (k, got))
# 8 家已知模板：模板 + idKind + id2Kind 一字不差。
eq("known_com.meizu.media.music", "meizu-music://qqmusiclite?action=play_music&songmid={id}|songmid|")
eq("known_com.tencent.qqmusic", "qqmusic://qq.com/media/playSonglist?p={\"song\":[{\"type\":\"0\",\"songid\":\"\",\"songmid\":\"{id}\"}],\"action\":\"play\"}|songmid|")
eq("known_com.netease.cloudmusic", "orpheus://song/{id}|songid|")
eq("known_com.kugou.android", "kugou://m.kugou.com/playsong?hash={id}&filename={title}|FileHash|")
eq("known_cn.kuwo.player", "kwapp://play?rid={id}|rid|")
eq("known_cmccwm.mobilemusic", "mgmusic://play?type=song&id={id}|contentId|")
eq("known_com.apple.android.music", "https://music.apple.com/cn/album/x/{collectionId}?i={id}&autoplay=true|trackId|collectionId")
eq("known_com.luna.music", "luna://luna.com/playing?track_id={id}|track_id|")
# 未知包与错包名回 null。
eq("known_unknown", "null")
eq("known_wrongMigu", "null")
# 拼链接：8 家一字不差。
eq("mzUri", "meizu-music://qqmusiclite?action=play_music&songmid=001L1lqm4UAdyo")
eq("neUri", "orpheus://song/102066449")
eq("kgUri", "kugou://m.kugou.com/playsong?hash=ABCDEF1234567890ABCDEF1234567890&filename=%E9%80%80%E5%90%8E")
eq("kwUri", "kwapp://play?rid=123456")
eq("mgUri", "mgmusic://play?type=song&id=60012345678")
eq("apUri", "https://music.apple.com/cn/album/x/1234567890?i=9876543210&autoplay=true")
eq("qsUri", "luna://luna.com/playing?track_id=track123")
# QQ：p 整段编码，解码回原 JSON。
qqUri = lines.get("qqUri", "")
assert qqUri.startswith("qqmusic://qq.com/media/playSonglist?p="), "v1338 func: qqUri must start with playSonglist?p=, got %r" % qqUri
print("V1338 FUNC qqUri prefix OK")
eq("qqEncoded", "true")
eq("qqDecodedP", "{\"song\":[{\"type\":\"0\",\"songid\":\"\",\"songmid\":\"001L1lqm4UAdyo\"}],\"action\":\"play\"}")
# 缺歌名 / 缺第二 ID / 缺主 ID → 回 null（回落）。
eq("kgNoTitle", "null")
eq("apNoColl", "null")
eq("apNoTrack", "null")
eq("fbNullMid", "null")
eq("fbEmptyId", "null")
eq("fbNullTpl", "null")
# idPlatformName：魅族音乐→QQ音乐。
eq("platMeizu", "QQ音乐")
eq("platQQ", "QQ音乐")
eq("platNetEase", "网易云音乐")
eq("platKugou", "酷狗")
# 苹果双 ID 解析。
eq("apParse1", "9876543210|1234567890")
eq("apParse2", "9876543210|1234567890")
eq("apParse3", "null")
# 单 ID 解析不受双 ID 分支影响。
eq("singleParse", "001L1lqm4UAdyo|songmid|")
# 回归：trackId 只出现在 idKind 的值里时，不能误读。
eq("trackKindOnly", "9876543210|trackId|")
print("V1338 FUNC known-templates+platform+apple OK")
V1338FUNC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1338 functional check failed"; exit 1; }
echo "v1338 functional assertions OK"
python3 - "$OUT" <<'V1338DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
assert b"KnownTpl" in dex, "v1338 dex must contain KnownTpl"
assert b"knownTemplate" in dex, "v1338 dex must contain knownTemplate"
print("V1338 DEX present=KnownTpl+knownTemplate OK")
V1338DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1338 dex check failed"; exit 1; }
echo "v1338 dex assertions OK"
# v1339 source + functional + dex assertions（洗歌池）：
# ① 源码断言（build copy）：MediaPlay.isSongTitleClean
#    在位，署名行角色表齐全，songPool 调它过滤并记
#    日志，videoPool 不动（本版只洗歌池）；
# ② 功能断言（离线）：署名行（全角/半角冒号）与歌
#    词碎片全掉，真歌名全留，拿不准的留着；
# ③ dex 断言：isSongTitleClean 在包里。
python3 - <<'V1339SRC_EOF'
import os
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    p = base + n
    assert os.path.isfile(p), "v1339 source: missing file " + n
    return open(p, encoding="utf-8").read()
mp = read("MediaPlay.java")
for frag in ["isSongTitleClean", "CREDIT_ROLES",
             "LYRIC_TAIL_WORDS", "hasChinese"]:
    assert frag in mp, "v1339 source: MediaPlay missing " + frag
    print("V1339 SRC present=MediaPlay:%s OK" % frag)
for role in ["作词", "作曲", "编曲", "词", "曲", "演唱",
             "制作", "混音", "母带", "监制", "出品",
             "词曲", "和声", "吉他", "贝斯", "鼓",
             "键盘", "弦乐", "录音", "混音师", "制作人"]:
    assert ('"%s"' % role) in mp, "v1339 source: missing credit role " + role
print("V1339 SRC credit-roles OK")
i = mp.index("public static List<Pick> songPool")
j = mp.index("public static List<Pick> videoPool", i)
assert "isSongTitleClean(t)" in mp[i:j], "v1339 source: songPool must filter via isSongTitleClean"
assert "MediaPlay songPool drop" in mp[i:j], "v1339 source: songPool must log dropped titles"
print("V1339 SRC songPool=filter+log OK")
i = mp.index("public static List<Pick> videoPool")
# v1341: 随机推荐上下文（RecoCtx/recoContext）插在
# videoPool 与 ID 缓存之间——切片终点改到那块注释，
# 仍只验 videoPool 本身不调 isSongTitleClean。
j = mp.index("    // ---------- 随机推荐上下文", i)
assert "isSongTitleClean" not in mp[i:j], "v1339 source: videoPool must not call isSongTitleClean"
print("V1339 SRC videoPool=untouched OK")
V1339SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1339 source check failed"; exit 1; }
echo "v1339 source assertions OK"
mkdir -p /tmp/bb1373-mediatest
cat > /tmp/bb1373-mediatest/Test1339.java <<'V1339TEST_EOF'
import com.chenan.flymebobo.MediaPlay;

public class Test1339 {
    public static void main(String[] args) {
        // 署名行：全角/半角冒号都要掉。
        System.out.println("drop_zq=" + MediaPlay.isSongTitleClean("作曲：枳畅"));
        System.out.println("drop_cf=" + MediaPlay.isSongTitleClean("词：方文山"));
        System.out.println("drop_bq=" + MediaPlay.isSongTitleClean("编曲：谢闻"));
        System.out.println("drop_zc=" + MediaPlay.isSongTitleClean("作词：庄奴"));
        System.out.println("drop_yc=" + MediaPlay.isSongTitleClean("演唱：张三"));
        System.out.println("drop_half=" + MediaPlay.isSongTitleClean("作曲:枳畅"));
        System.out.println("drop_zr=" + MediaPlay.isSongTitleClean("制作人：李荣浩"));
        // 歌词碎片：中文短语后拖英文。
        System.out.println("drop_ml=" + MediaPlay.isSongTitleClean("好爱这种感觉 my love"));
        System.out.println("drop_rf=" + MediaPlay.isSongTitleClean("稻香 Rice Fragrance"));
        System.out.println("drop_baby=" + MediaPlay.isSongTitleClean("爱 baby"));
        // 真歌名：都要留。
        System.out.println("keep_th=" + MediaPlay.isSongTitleClean("退后"));
        System.out.println("keep_zy=" + MediaPlay.isSongTitleClean("自由的鹰"));
        System.out.println("keep_jp=" + MediaPlay.isSongTitleClean("其胸に春が灯り"));
        System.out.println("keep_dx=" + MediaPlay.isSongTitleClean("稻香"));
        System.out.println("keep_yq=" + MediaPlay.isSongTitleClean("夜曲"));
        // 保守项：拿不准的留着。
        System.out.println("keep_noc=" + MediaPlay.isSongTitleClean("夜曲 Nocturne"));
        System.out.println("keep_br=" + MediaPlay.isSongTitleClean("晴天 (Sunny Day)"));
        System.out.println("keep_en=" + MediaPlay.isSongTitleClean("Shape of You"));
        System.out.println("keep_ing=" + MediaPlay.isSongTitleClean("恋爱ing"));
        System.out.println("keep_qz=" + MediaPlay.isSongTitleClean("曲终人散"));
        System.out.println("keep_baby=" + MediaPlay.isSongTitleClean("Baby"));
        System.out.println("keep_null=" + MediaPlay.isSongTitleClean(null));
        System.out.println("keep_empty=" + MediaPlay.isSongTitleClean("   "));
    }
}
V1339TEST_EOF
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -cp "/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  -d /tmp/bb1373-mediatest /tmp/bb1373-mediatest/Test1339.java \
  || { echo "ASSERT FAIL: v1339 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  Test1339 > /tmp/bb1373-mediatest/out1339.txt \
  || { echo "ASSERT FAIL: v1339 harness run failed"; exit 1; }
python3 - /tmp/bb1373-mediatest/out1339.txt <<'V1339FUNC_EOF'
import sys
lines = {}
for ln in open(sys.argv[1], encoding="utf-8").read().splitlines():
    if "=" in ln:
        k, v = ln.split("=", 1)
        lines[k.strip()] = v.strip()
def eq(k, want):
    got = lines.get(k)
    assert got == want, "v1339 func: %s must be %r, got %r" % (k, want, got)
    print("V1339 FUNC %s=%s OK" % (k, got))
# 署名行与歌词碎片全掉。
for k in ["drop_zq", "drop_cf", "drop_bq", "drop_zc",
          "drop_yc", "drop_half", "drop_zr",
          "drop_ml", "drop_rf", "drop_baby"]:
    eq(k, "false")
# 真歌名全留。
for k in ["keep_th", "keep_zy", "keep_jp", "keep_dx",
          "keep_yq"]:
    eq(k, "true")
# 保守项：拿不准的留着。
for k in ["keep_noc", "keep_br", "keep_en", "keep_ing",
          "keep_qz", "keep_baby"]:
    eq(k, "true")
# 空/非法不进池。
eq("keep_null", "false")
eq("keep_empty", "false")
print("V1339 FUNC song-pool-clean OK")
V1339FUNC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1339 functional check failed"; exit 1; }
echo "v1339 functional assertions OK"
python3 - "$OUT" <<'V1339DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
assert b"isSongTitleClean" in dex, "v1339 dex must contain isSongTitleClean"
print("V1339 DEX present=isSongTitleClean OK")
V1339DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1339 dex check failed"; exit 1; }
echo "v1339 dex assertions OK"
# v1341 source + functional + dex assertions（诊断随机推荐）：
# ① 源码断言（build copy）：MediaPlay.parseMediaReco/
#    buildRecoPrompt/recoContext/RecoCtx/Reco/lastRecoTitles/
#    noteRecoTitle 在位；StyleReco.confirmedHabitTitles 只
#    读已转正习惯（不碰播放记录）；AiPrompts 新键在位；
#    NS 新广播＋新管线＋抽出来的两步在位；MR 诊断改走
#    sendMediaRecoAsk；MainActivity 文案已改。
python3 - <<'V1341SRC_EOF'
import os
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    p = base + n
    assert os.path.isfile(p), "v1341 source: missing file " + n
    return open(p, encoding="utf-8").read()
mp = read("MediaPlay.java")
for frag in ["parseMediaReco", "buildRecoPrompt",
             "recoContext", "RecoCtx", "class Reco",
             "lastRecoTitles", "noteRecoTitle",
             "confirmedListenSingers",
             "recoPrimaryIdKind", "recoSecondIdKind",
             "recoExampleJson"]:
    assert frag in mp, "v1341 source: MediaPlay missing " + frag
    print("V1341 SRC present=MediaPlay:%s OK" % frag)
# parseMediaReco：标题＋ID 缺一不可；singer 可选只记。
i = mp.index("public static Reco parseMediaReco(String reply) {")
j = mp.index("    /** AI 回包 → 分类结果", i)
body = mp[i:j]
for frag in ['jsonStringField(s, "title")',
             'jsonStringField(s, "name")',
             "parseMediaId(s)",
             "Reco r = new Reco(title, mid)",
             'jsonStringField(s, "singer")',
             "r.singer"]:
    assert frag in body, "v1341 source: parseMediaReco missing " + frag
print("V1341 SRC parseMediaReco=title+id+singer OK")
# buildRecoPrompt：风格＋常听/常看＋常听歌手＋最近推荐过。
# v1343：平台行只留平台名，不再要 ID 种类；尾句「不要猜
# 一个假 ID」随 ID 一起撤掉，改成「推荐不出来就返回 {}」。
i = mp.index("public static String buildRecoPrompt(String base,")
j = mp.index("    /** v1340: wantIdKind 的主键", i)
body = mp[i:j]
for frag in ["常听的歌：", "常看的剧：", "常听的歌手：",
             "最近推荐过", "推荐不出来就返回 {}",
             "随机推荐一首他这个风格的歌：优先",
             "从他常听的歌手里随机挑一位，推荐那歌",
             "recoExampleJson(true, wantIdKind)",
             "recoExampleJson(false, wantIdKind)",
             "平台："]:
    assert frag in body, "v1341 source: buildRecoPrompt missing " + frag
# v1341 通用化：模板本身不许写死平台名/ID 种类；v1343：
# 提示词里不许再提 ID（ID 是系统的事）。
for bad in ["QQ音乐", "songmid", "bvid",
            "请返回这个", "不要猜一个假 ID"]:
    assert bad not in body, "v1341 source: buildRecoPrompt must not hardcode " + bad
print("V1341 SRC buildRecoPrompt=style+titles+singers+generic OK")
# recoExampleJson：v1343 只剩 {"title","singer"}（歌），
# 视频只有 {"title"}；idKind 已撤（ID 是系统的事）。
i = mp.index("static String recoExampleJson(boolean song,")
j = mp.index("// ---------- ID 缓存", i)
body = mp[i:j]
for frag in ['\\"title\\":\\"…\\"', '\\"singer\\":\\"…\\"']:
    assert frag in body, "v1343 source: recoExampleJson missing " + frag
for bad in ["songmid", "bvid", "QQ音乐", "idKind"]:
    assert bad not in body, "v1343 source: recoExampleJson must not hardcode " + bad
print("V1343 SRC recoExampleJson=title+singer-no-id OK")
# recoContext：纯归纳＋已转正标题＋反查歌手，汇总记日志。
i = mp.index("public static RecoCtx recoContext(Context ctx,")
j = mp.index("    /** v1340: 已转正常听的歌手", i)
body = mp[i:j]
for frag in ["StyleReco.induce(", "StyleReco.songEvidence(ctx)",
             "StyleReco.dramaEvidence(ctx)",
             "StyleReco.confirmedHabitTitles(",
             "confirmedListenSingers(",
             "MediaPlay recoCtx"]:
    assert frag in body, "v1341 source: recoContext missing " + frag
print("V1341 SRC recoContext=induce+confirmed+singers OK")
# 池子本身还在（真实推荐流与 v1339 过滤不动）。
for frag in ["songPool", "videoPool", "isSongTitleClean"]:
    assert frag in mp, "v1341 source: MediaPlay pool must stay " + frag
print("V1341 SRC pool=intact OK")
sr = read("StyleReco.java")
assert "confirmedHabitTitles" in sr, "v1341 source: StyleReco missing confirmedHabitTitles"
i = sr.index("public static List<String> confirmedHabitTitles(")
j = sr.index("    /** 归纳并写结论", i)
body = sr[i:j]
for frag in ["isConfirmed", "H_LISTEN", "H_WATCH",
             "isStyleEntry", "habitBareName"]:
    assert frag in body, "v1341 source: confirmedHabitTitles missing " + frag
assert "playedSongs" not in body, "v1341 source: confirmedHabitTitles must not read playedSongs"
print("V1341 SRC confirmedHabitTitles=confirmed-only OK")
ap = read("AiPrompts.java")
for frag in ["KEY_MEDIA_RECOMMEND", "MEDIA_RECOMMEND_DEFAULT",
             '"aiMediaRecommendPrompt"',
             "KEY_MEDIA_PICK", "MEDIA_PICK_DEFAULT",
             '"aiMediaPickPrompt"']:
    assert frag in ap, "v1341 source: AiPrompts missing " + frag
    print("V1341 SRC present=AiPrompts:%s OK" % frag)
# v1343: 推荐默认词只给标题＋歌手，不用给 ID（ID 是
# 系统的事，系统会拿歌名去平台搜）；idKind 不再出现。
i = ap.index("MEDIA_RECOMMEND_DEFAULT =")
j = ap.index("KEY_MEDIA_PICK", i)
body = ap[i:j]
assert "不用给 ID" in body, "v1343 source: MEDIA_RECOMMEND_DEFAULT must say 不用给 ID"
assert "系统会直接拿歌名去平台搜索" in body, "v1343 source: MEDIA_RECOMMEND_DEFAULT must say 系统会拿歌名去平台搜索"
assert "idKind" not in body, "v1343 source: MEDIA_RECOMMEND_DEFAULT must not mention idKind"
print("V1343 SRC MEDIA_RECOMMEND_DEFAULT=title+singer-no-id OK")
# v1343: 挑歌默认词——ID 只能从搜索结果里拿，绝不许编。
i = ap.index("MEDIA_PICK_DEFAULT =")
j = ap.index("DEEPLINK_CLASSIFY_DEFAULT", i)
body = ap[i:j]
assert "ID 只能从上面给你的搜索结果里拿" in body, "v1343 source: MEDIA_PICK_DEFAULT must say ID 只能从搜索结果里拿"
assert "绝不许自己编一个 ID" in body, "v1343 source: MEDIA_PICK_DEFAULT must say 绝不许自己编"
assert "不能改 ID" in body, "v1343 source: MEDIA_PICK_DEFAULT must say 不能改 ID"
print("V1343 SRC MEDIA_PICK_DEFAULT=pick-only-no-fabricate OK")
ns = read("NotificationService.java")
for frag in ["ACTION_MEDIA_RECO_ASK", "handleMediaRecoAsk",
             "requestMediaPlayReco", "runMediaPlayRecoPipeline",
             "resolveMediaPlayTemplate", "finishMediaPlayPipeline",
             "TplRes"]:
    assert frag in ns, "v1341 source: NS missing " + frag
    print("V1341 SRC present=NS:%s OK" % frag)
# v1342: 新管线去掉脏标题守卫——分析通道＋推荐提示词＋
# 标题解析＋合成（verb=推荐），失败报「没测成：AI 没
# 推荐出…」。AI 推荐那路不再调 isSongTitleClean
# （那是给脏歌池的；AI 给了标题就直接走合成）。
# v1343: ID 改走网页查——推荐只给标题＋歌手，模块拿
# 歌名去网页平台搜候选、本地挑 ID、AI 核验（v1357，双认
# 已撤）；诊断推荐管线不再调 askMediaId/parseMediaId
# （老卡「放」那路还用它，不动），失败报「没测成：平台没
# 搜到这首歌的 ID」/「平台搜索失败」/「AI 没核验通过这首
# 歌的 ID」/「平台搜到的候选里没有这首歌的 ID」。
i = ns.index("private void runMediaPlayRecoPipeline(Context ctx,")
j = ns.index("    /** v1337: 拿不准播放模板时", i)
body = ns[i:j]
for frag in ["MultiApi.FN_ANALYSIS", "KEY_MEDIA_RECOMMEND",
             "buildRecoPrompt", "parseMediaReco",
             "finishMediaPlayRecoCard",
             "没测成：AI 没推荐出这首",
             "MediaPlay reco ", "MediaPlay id=web",
             "WebIdLookup.search"]:
    assert frag in body, "v1343 source: reco pipeline missing " + frag
# v1349: 挑歌段抽到 pickMediaIdFromCandidates（两条管线
# 共用），核验词/核验解析/核验失败上报都在 helper 里；
# 诊断管线只调它。no-match 不再报「没测成」（02:30 回落
# 口径：卡照样上、点卡进 App 搜，见 v1349 f5 断言）。
# v1357: helper 签名改走 PickRes（本地挑＋AI 核验，双认
# 已撤；见 v1357 断言块 g2）。
hp = ns.index("private PickRes pickMediaIdFromCandidates(")
hj = ns.index("\n    private ", hp + 10)
pick_body = ns[hp:hj]
for frag in ["KEY_MEDIA_VERIFY", "buildVerifyPrompt",
             "parseMediaVerify",
             "没测成：AI 没核验通过这首"]:
    assert frag in pick_body, "v1357 source: pick helper missing " + frag
# v1347 (wei 2026-12-19 23:53): 挑完不再写缓存，缓存只
# 发生在播放证实后（MediaPlay.checkPlayConfirm 里）。
assert "saveCachedId" not in body, "v1347 source: reco pipeline must not cache before playback (confirm-only caching)"
# v1343: 诊断推荐管线里不许再调 askMediaId/parseMediaId
# （ID 不再问 AI 要；老卡「放」那路还用它）。
assert "askMediaId(" not in body, "v1343 source: reco pipeline must not call askMediaId"
assert "parseMediaId(" not in body, "v1343 source: reco pipeline must not call parseMediaId"
# v1342: reco 管线里不许再调 isSongTitleClean、也不许有
# "reco dirty" 分支（AI 推荐标题直接走合成＋直放）。
assert "isSongTitleClean(" not in body, "v1342 source: reco pipeline must not call isSongTitleClean"
assert "reco dirty" not in body, "v1342 source: reco pipeline must not have reco-dirty branch"
assert "AI 推荐那路不过滤标题" in body, "v1342 source: reco pipeline must note the v1342 change"
print("V1343 SRC reco-pipeline=analysis+web-lookup+pick-no-filter OK")
# 老管线报告仍是「抽到」，新管线是「推荐《…》」（v1344：
# 诊断收尾改走 finishMediaPlayRecoCard，上面板、不直发）。
assert '"抽到"' in ns, "v1341 source: old pipeline must still report 抽到"
assert '"推荐《"' in ns, "v1344 source: reco finish must report 推荐《…》"
assert '"已上面板，点卡上的「放」来播"' in ns, "v1344 source: reco finish must report 已上面板"
print("V1341 SRC report-verbs=抽到+推荐 OK")
mr = read("MorningReceiver.java")
i = mr.index("private static void sendMediaRecoAsk(Context ctx,")
j = mr.index("private static void sendMediaIdAsk", i)
body = mr[i:j]
assert "ACTION_MEDIA_RECO_ASK" in body, "v1341 source: sendMediaRecoAsk must send ACTION_MEDIA_RECO_ASK"
assert "MediaPlay reco ask" in body, "v1341 source: sendMediaRecoAsk must log reco ask"
print("V1341 SRC sendMediaRecoAsk OK")
ma = read("MainActivity.java")
# v1343: AI 只给歌名和歌手，平台网页搜 ID、本地挑、AI 核
# 验（v1357，双认已撤——旧文案「AI 从候选里挑对的填回
# 来」已改，见 v1357 断言块 g4）。
for frag in ["按当前风格＋常听歌手随机推荐一首，AI 只给歌名和歌手，平台网页搜 ID、本地挑、AI 核验，合成直放链接、真的播出来",
             "按当前风格＋常看随机推荐一部，AI 只给剧名，平台网页搜 ID、本地挑、AI 核验，合成直放链接、真的播出来"]:
    assert frag in ma, "v1357 source: diag copy missing " + frag
    print("V1357 SRC diag-copy=%s OK" % frag[:12])
for frag in ["AI 从候选里挑对的填回来"]:
    assert frag not in ma, "v1357 source: old diag copy must be gone: " + frag
for frag in ["AI 给歌名和 ID、合成直放链接", "AI 给剧名和 ID、合成直放链接",
             "随机抽一首他听过的歌", "随机抽一部他看过的剧"]:
    assert frag not in ma, "v1343 source: old diag copy must be gone: " + frag
print("V1343 SRC diag-copy-old-gone OK")
V1341SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1341 source check failed"; exit 1; }
echo "v1341 source assertions OK"
mkdir -p /tmp/bb1373-mediatest
cat > /tmp/bb1373-mediatest/Test1341.java <<'V1341TEST_EOF'
import com.chenan.flymebobo.MediaPlay;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class Test1341 {
    public static void main(String[] a) {
        // ① 歌：通用形回包（title/id/idKind/singer）＋已知模板合成。
        // wei 给的验算用例：退后 songmid 001L1lqm4UAdyo（反编译核实过）。
        MediaPlay.Reco r = MediaPlay.parseMediaReco(
                "{\"title\":\"退后\",\"id\":\"001L1lqm4UAdyo\",\"idKind\":\"songmid\",\"singer\":\"周杰伦\"}");
        System.out.println("song_title=" + (r == null ? "" : r.title));
        System.out.println("song_id=" + (r == null || r.mid == null ? "" : r.mid.id));
        System.out.println("song_idKind=" + (r == null || r.mid == null ? "" : r.mid.idKind));
        System.out.println("song_singer=" + (r == null ? "" : r.singer));
        String mzTpl = MediaPlay.knownTemplate("com.meizu.media.music").template;
        System.out.println("song_uri=" + (r == null ? "" : MediaPlay.composeKnownUri(mzTpl, r.mid, r.title)));
        // ② 歌：夜曲＋通用形 songmid，singer 只记不要求。
        MediaPlay.Reco r2 = MediaPlay.parseMediaReco(
                "{\"title\":\"夜曲\",\"id\":\"002abc\",\"idKind\":\"songmid\",\"singer\":\"周杰伦\"}");
        System.out.println("singer_title=" + (r2 == null ? "" : r2.title));
        System.out.println("singer_id=" + (r2 == null || r2.mid == null ? "" : r2.mid.id));
        System.out.println("singer_singer=" + (r2 == null ? "" : r2.singer));
        System.out.println("singer_uri=" + (r2 == null ? "" : MediaPlay.composeKnownUri(mzTpl, r2.mid, r2.title)));
        // ③ 网易云：通用形 songid → orpheus://song/<数字id>。
        MediaPlay.Reco ne = MediaPlay.parseMediaReco(
                "{\"title\":\"夜曲\",\"id\":\"123456\",\"idKind\":\"songid\",\"singer\":\"周杰伦\"}");
        System.out.println("netease_title=" + (ne == null ? "" : ne.title));
        System.out.println("netease_id=" + (ne == null || ne.mid == null ? "" : ne.mid.id));
        System.out.println("netease_idKind=" + (ne == null || ne.mid == null ? "" : ne.mid.idKind));
        String neTpl = MediaPlay.knownTemplate("com.netease.cloudmusic").template;
        System.out.println("netease_uri=" + (ne == null ? "" : MediaPlay.composeKnownUri(neTpl, ne.mid, ne.title)));
        // ④ 视频：白夜追凶＋bvid，模板从声明里直接挑（无 singer）。
        MediaPlay.Reco v = MediaPlay.parseMediaReco(
                "{\"title\":\"白夜追凶\",\"id\":\"BV1xx411c7mD\",\"idKind\":\"bvid\"}");
        System.out.println("video_title=" + (v == null ? "" : v.title));
        System.out.println("video_id=" + (v == null || v.mid == null ? "" : v.mid.id));
        System.out.println("video_singer=" + (v == null ? "" : v.singer));
        List<MediaPlay.Declared> dec = new ArrayList<>();
        dec.add(new MediaPlay.Declared("bilibili", "video", ""));
        String vTpl = MediaPlay.pickDirectPlayTemplate(dec);
        System.out.println("video_tpl=" + vTpl);
        System.out.println("video_uri=" + (v == null ? "" : MediaPlay.composeKnownUri(vTpl, v.mid, v.title)));
        // ⑤ 空回包 / 只有 ID → null（不发）；v1343：
        // 只有标题也算推荐出来（ID 由系统去网页查，
        // 不再要求回包里带 ID）。
        System.out.println("empty_null=" + (MediaPlay.parseMediaReco("{}") == null));
        MediaPlay.Reco to = MediaPlay.parseMediaReco("{\"title\":\"退后\"}");
        System.out.println("titleonly_ok=" + (to != null && "退后".equals(to.title) && to.mid == null));
        System.out.println("idonly_null=" + (MediaPlay.parseMediaReco("{\"songmid\":\"001L1lqm4UAdyo\"}") == null));
        System.out.println("garbage_null=" + (MediaPlay.parseMediaReco("not json") == null));
        // ⑥ 苹果双 ID 回包（旧单键形仍认）。
        MediaPlay.Reco ap = MediaPlay.parseMediaReco(
                "{\"title\":\"夜曲\",\"trackId\":\"9876543210\",\"collectionId\":\"1234567890\"}");
        System.out.println("apple_title=" + (ap == null ? "" : ap.title));
        System.out.println("apple_id=" + (ap == null || ap.mid == null ? "" : ap.mid.id));
        System.out.println("apple_id2=" + (ap == null || ap.mid == null ? "" : ap.mid.id2));
        String apTpl = MediaPlay.knownTemplate("com.apple.android.music").template;
        System.out.println("apple_uri=" + (ap == null ? "" : MediaPlay.composeKnownUri(apTpl, ap.mid, ap.title)));
        // ⑦ 提示词：风格＋常听标题＋常听歌手＋平台＋
        // 最近推荐过；v1343：平台行只留平台名，不再要
        // ID 种类；任务 JSON 只剩 {"title","singer"}，
        // 尾句「不要猜一个假 ID」随 ID 一起撤掉。
        MediaPlay.RecoCtx rc = new MediaPlay.RecoCtx();
        rc.concluded = true;
        rc.topStyle = "摇滚";
        rc.topShare = 58;
        rc.topCount = 92;
        rc.breakdown = new ArrayList<>(Arrays.asList("摇滚 58%", "流行 22%", "民谣 9%"));
        rc.titles = new ArrayList<>(Arrays.asList("退后", "稻香", "夜曲"));
        rc.singers = new ArrayList<>(Arrays.asList("周杰伦", "薛之谦"));
        List<String> ex = new ArrayList<>(Arrays.asList("晴天"));
        String p = MediaPlay.buildRecoPrompt("BASE", "song", rc, "QQ音乐",
                "com.meizu.media.music", "songmid", ex);
        System.out.println("prompt_has_style=" + p.contains("摇滚"));
        System.out.println("prompt_has_share=" + p.contains("58%"));
        System.out.println("prompt_has_title=" + p.contains("退后"));
        System.out.println("prompt_has_singer=" + p.contains("周杰伦"));
        System.out.println("prompt_has_platform=" + p.contains("QQ音乐"));
        System.out.println("prompt_no_idkind=" + !p.contains("songmid"));
        System.out.println("prompt_has_exclude=" + p.contains("晴天"));
        System.out.println("prompt_platform_line=" + (p.contains("平台：QQ音乐") && !p.contains("请返回这个歌曲的 ID")));
        System.out.println("prompt_example=" + (p.contains("\"title\":\"…\"") && p.contains("\"singer\":\"…\"") && !p.contains("idKind")));
        System.out.println("prompt_example_singer=" + p.contains("\"singer\":\"…\""));
        System.out.println("prompt_no_fabricate=" + p.contains("不要编造"));
        // ⑧ 视频提示词：风格＋常看，无歌手行；v1343：
        // 平台行只留平台名，任务 JSON 只有 {"title"}。
        MediaPlay.RecoCtx rcv = new MediaPlay.RecoCtx();
        rcv.concluded = true;
        rcv.topStyle = "悬疑";
        rcv.topShare = 41;
        rcv.titles = new ArrayList<>(Arrays.asList("白夜追凶"));
        String pv = MediaPlay.buildRecoPrompt("BASE", "video", rcv, "哔哩哔哩",
                "tv.danmaku.bili", "bvid", null);
        System.out.println("video_prompt_has_style=" + pv.contains("悬疑"));
        System.out.println("video_prompt_has_title=" + pv.contains("白夜追凶"));
        System.out.println("video_prompt_no_singer=" + !pv.contains("常听的歌手"));
        System.out.println("video_prompt_platform_line=" + (pv.contains("平台：哔哩哔哩") && !pv.contains("请返回这个视频的 ID")));
        System.out.println("video_prompt_example=" + (pv.contains("\"title\":\"…\"") && !pv.contains("idKind")));
        System.out.println("video_prompt_no_singer_key=" + !pv.contains("\"singer\""));
        // ⑨ 风格没定论＋标题空：提示词仍能拼（不崩），不编风格行。
        MediaPlay.RecoCtx rce = new MediaPlay.RecoCtx();
        String pe = MediaPlay.buildRecoPrompt("BASE", "song", rce, "QQ音乐",
                "com.meizu.media.music", "songmid", null);
        System.out.println("empty_prompt_no_style=" + !pe.contains("的风格是"));
        System.out.println("empty_prompt_has_platform=" + pe.contains("QQ音乐"));
    }
}
V1341TEST_EOF
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -cp "/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  -d /tmp/bb1373-mediatest /tmp/bb1373-mediatest/Test1341.java \
  || { echo "ASSERT FAIL: v1341 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  Test1341 > /tmp/bb1373-mediatest/out.txt \
  || { echo "ASSERT FAIL: v1341 harness run failed"; exit 1; }
python3 - /tmp/bb1373-mediatest/out.txt <<'V1341FUNC_EOF'
import sys
lines = {}
for ln in open(sys.argv[1], encoding="utf-8").read().splitlines():
    if "=" in ln:
        k, v = ln.split("=", 1)
        lines[k.strip()] = v.strip()
def eq(k, want):
    got = lines.get(k)
    assert got == want, "v1341 func: %s must be %r, got %r" % (k, want, got)
    print("V1341 FUNC %s=%s OK" % (k, got))
# ① 通用形回包（title/id/idKind/singer）解析＋已知模板合成。
eq("song_title", "退后")
eq("song_id", "001L1lqm4UAdyo")
eq("song_idKind", "songmid")
eq("song_singer", "周杰伦")
eq("song_uri", "meizu-music://qqmusiclite?action=play_music&songmid=001L1lqm4UAdyo")
# ② 夜曲＋通用形 songmid，singer 只记不要求。
eq("singer_title", "夜曲")
eq("singer_id", "002abc")
eq("singer_singer", "周杰伦")
eq("singer_uri", "meizu-music://qqmusiclite?action=play_music&songmid=002abc")
# ③ 网易云：通用形 songid → orpheus://song/<数字id>。
eq("netease_title", "夜曲")
eq("netease_id", "123456")
eq("netease_idKind", "songid")
eq("netease_uri", "orpheus://song/123456")
# ④ 视频：白夜追凶＋bvid，声明直挑＋合成（无 singer）。
eq("video_title", "白夜追凶")
eq("video_id", "BV1xx411c7mD")
eq("video_singer", "")
eq("video_tpl", "bilibili://video/{id}")
eq("video_uri", "bilibili://video/BV1xx411c7mD")
# ⑤ 空/缺标题/缺 ID/非 JSON → null（不发）；v1343：
# 只有标题也算推荐出来（ID 由系统去网页查）。
eq("empty_null", "true")
eq("titleonly_ok", "true")
eq("idonly_null", "true")
eq("garbage_null", "true")
# ⑥ 苹果双 ID 回包解析＋合成（旧单键形仍认）。
eq("apple_title", "夜曲")
eq("apple_id", "9876543210")
eq("apple_id2", "1234567890")
eq("apple_uri", "https://music.apple.com/cn/album/x/1234567890?i=9876543210&autoplay=true")
# ⑦ 提示词含风格＋常听标题＋常听歌手＋平台＋最近推荐过；
# v1343：平台行只留平台名，不再要 ID 种类；任务 JSON 只剩
# {"title","singer"}；尾句「不要猜一个假 ID」随 ID 一起撤掉。
eq("prompt_has_style", "true")
eq("prompt_has_share", "true")
eq("prompt_has_title", "true")
eq("prompt_has_singer", "true")
eq("prompt_has_platform", "true")
eq("prompt_no_idkind", "true")
eq("prompt_has_exclude", "true")
eq("prompt_platform_line", "true")
eq("prompt_example", "true")
eq("prompt_example_singer", "true")
eq("prompt_no_fabricate", "true")
# ⑧ 视频提示词含风格＋常看，无歌手行；v1343：平台行只留
# 平台名，任务 JSON 只有 {"title"}。
eq("video_prompt_has_style", "true")
eq("video_prompt_has_title", "true")
eq("video_prompt_no_singer", "true")
eq("video_prompt_platform_line", "true")
eq("video_prompt_example", "true")
eq("video_prompt_no_singer_key", "true")
# ⑨ 空锚点提示词不崩、不编风格行，仍带平台。
eq("empty_prompt_no_style", "true")
eq("empty_prompt_has_platform", "true")
print("V1341 FUNC reco-parse+compose+prompt OK")
V1341FUNC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1341 functional check failed"; exit 1; }
echo "v1341 functional assertions OK"
python3 - "$OUT" <<'V1341DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
assert b"parseMediaReco" in dex, "v1341 dex must contain parseMediaReco"
assert b"buildRecoPrompt" in dex, "v1341 dex must contain buildRecoPrompt"
assert b"confirmedHabitTitles" in dex, "v1341 dex must contain confirmedHabitTitles"
assert b"ACTION_MEDIA_RECO_ASK" in dex, "v1341 dex must contain ACTION_MEDIA_RECO_ASK"
print("V1341 DEX present=parseMediaReco+buildRecoPrompt+confirmedHabitTitles+ACTION_MEDIA_RECO_ASK OK")
V1341DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1341 dex check failed"; exit 1; }
echo "v1341 dex assertions OK"
# v1342 source assertions（AI 推荐那路不过滤标题）：
# ① isSongTitleClean 定义还在（歌池过滤不动）；
# ② reco 管线里已无 isSongTitleClean 调用与 "reco dirty" 分支。
python3 - <<'V1342SRC_EOF'
import os
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    p = base + n
    assert os.path.isfile(p), "v1342 source: missing file " + n
    return open(p, encoding="utf-8").read()
mp = read("MediaPlay.java")
i = mp.index("public static boolean isSongTitleClean(String title) {")
body = mp[i:i+3000]
assert "CREDIT_ROLES" in body, "v1342 source: isSongTitleClean must keep credit-role rule"
assert "LYRIC_TAIL_WORDS" in body, "v1342 source: isSongTitleClean must keep lyric-tail rule"
print("V1342 SRC isSongTitleClean=definition-intact OK")
assert mp.count("isSongTitleClean(t)") >= 2, "v1342 source: songPool must still call isSongTitleClean"
print("V1342 SRC songPool=still-filters OK")
ns = read("NotificationService.java")
i = ns.index("private void runMediaPlayRecoPipeline(Context ctx,")
j = ns.index("    /** v1337: 拿不准播放模板时", i)
rbody = ns[i:j]
assert "isSongTitleClean(" not in rbody, "v1342 source: reco pipeline must not call isSongTitleClean"
assert "reco dirty" not in rbody, "v1342 source: reco pipeline must not have reco-dirty branch"
print("V1342 SRC reco-pipeline=no-filter OK")
V1342SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1342 source check failed"; exit 1; }
echo "v1342 source assertions OK"
mkdir -p /tmp/bb1373-mediatest
cat > /tmp/bb1373-mediatest/Test1342.java <<'V1342TEST_EOF'
import com.chenan.flymebobo.MediaPlay;

public class Test1342 {
    public static void main(String[] a) {
        // ① 双语歌名回包：parseMediaReco 接受（标题＋ID 都有），
        // 合成直放链接。v1341 真机上 AI 给的就是这首，
        // 当时被 reco 管线的标题过滤拦了；v1342 不再拦。
        MediaPlay.Reco bi = MediaPlay.parseMediaReco(
                "{\"title\":\"春が灯り - When Spring Glows\",\"id\":\"001L1lqm4UAdyo\",\"idKind\":\"songmid\",\"singer\":\"周杰伦\"}");
        System.out.println("bi_title=" + (bi == null ? "" : bi.title));
        System.out.println("bi_id=" + (bi == null || bi.mid == null ? "" : bi.mid.id));
        System.out.println("bi_idKind=" + (bi == null || bi.mid == null ? "" : bi.mid.idKind));
        System.out.println("bi_singer=" + (bi == null ? "" : bi.singer));
        String mzTpl = MediaPlay.knownTemplate("com.meizu.media.music").template;
        System.out.println("bi_uri=" + (bi == null ? "" : MediaPlay.composeKnownUri(mzTpl, bi.mid, bi.title)));
        // ② 退后（用户验算用例）照常。
        MediaPlay.Reco r = MediaPlay.parseMediaReco(
                "{\"title\":\"退后\",\"id\":\"001L1lqm4UAdyo\",\"idKind\":\"songmid\",\"singer\":\"周杰伦\"}");
        System.out.println("song_uri=" + (r == null ? "" : MediaPlay.composeKnownUri(mzTpl, r.mid, r.title)));
        // ③ 空/缺标题/缺 ID/非 JSON → null；v1343：
        // 只有标题也算推荐出来（ID 由系统去网页查，
        // 不再要求回包里带 ID）。
        System.out.println("empty_null=" + (MediaPlay.parseMediaReco("{}") == null));
        MediaPlay.Reco to = MediaPlay.parseMediaReco("{\"title\":\"退后\"}");
        System.out.println("titleonly_ok=" + (to != null && "退后".equals(to.title) && to.mid == null));
        System.out.println("idonly_null=" + (MediaPlay.parseMediaReco("{\"songmid\":\"001L1lqm4UAdyo\"}") == null));
        System.out.println("garbage_null=" + (MediaPlay.parseMediaReco("not json") == null));
        // ④ 歌池过滤本身不动：isSongTitleClean 仍拦署名行/歌词碎片，
        // 仍放真歌名；双语歌名按过滤器仍是脏的（所以 reco 路才要跳过它）。
        System.out.println("drop_zq=" + MediaPlay.isSongTitleClean("作曲：枳畅"));
        System.out.println("drop_ml=" + MediaPlay.isSongTitleClean("好爱这种感觉 my love"));
        System.out.println("keep_yq=" + MediaPlay.isSongTitleClean("夜曲"));
        System.out.println("keep_th=" + MediaPlay.isSongTitleClean("退后"));
        System.out.println("bi_still_dirty=" + MediaPlay.isSongTitleClean("春が灯り - When Spring Glows"));
    }
}
V1342TEST_EOF
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -cp "/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  -d /tmp/bb1373-mediatest /tmp/bb1373-mediatest/Test1342.java \
  || { echo "ASSERT FAIL: v1342 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  Test1342 > /tmp/bb1373-mediatest/out.txt \
  || { echo "ASSERT FAIL: v1342 harness run failed"; exit 1; }
python3 - /tmp/bb1373-mediatest/out.txt <<'V1342FUNC_EOF'
import sys
lines = {}
for ln in open(sys.argv[1], encoding="utf-8").read().splitlines():
    if "=" in ln:
        k, v = ln.split("=", 1)
        lines[k.strip()] = v.strip()
def eq(k, want):
    got = lines.get(k)
    assert got == want, "v1342 func: %s must be %r, got %r" % (k, want, got)
    print("V1342 FUNC %s=%s OK" % (k, got))
# ① 双语歌名回包解析＋合成（v1341 真机 AI 给的那首）。
eq("bi_title", "春が灯り - When Spring Glows")
eq("bi_id", "001L1lqm4UAdyo")
eq("bi_idKind", "songmid")
eq("bi_singer", "周杰伦")
eq("bi_uri", "meizu-music://qqmusiclite?action=play_music&songmid=001L1lqm4UAdyo")
# ② 退后（用户验算用例）。
eq("song_uri", "meizu-music://qqmusiclite?action=play_music&songmid=001L1lqm4UAdyo")
# ③ 空/缺标题/缺 ID/非 JSON → null；v1343：只有标题
# 也算推荐出来（ID 由系统去网页查）。
eq("empty_null", "true")
eq("titleonly_ok", "true")
eq("idonly_null", "true")
eq("garbage_null", "true")
# ④ 歌池过滤本身不动；双语歌名按过滤器仍是脏的。
eq("drop_zq", "false")
eq("drop_ml", "false")
eq("keep_yq", "true")
eq("keep_th", "true")
eq("bi_still_dirty", "false")
print("V1342 FUNC reco-bilingual+pool-filter OK")
V1342FUNC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1342 functional check failed"; exit 1; }
echo "v1342 functional assertions OK"
python3 - "$OUT" <<'V1342DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
assert b"parseMediaReco" in dex, "v1342 dex must contain parseMediaReco"
assert b"buildRecoPrompt" in dex, "v1342 dex must contain buildRecoPrompt"
assert b"isSongTitleClean" in dex, "v1342 dex must still contain isSongTitleClean (songPool uses it)"
assert b"reco dirty" not in dex, "v1342 dex must not contain reco-dirty branch"
print("V1342 DEX present=parseMediaReco+buildRecoPrompt+isSongTitleClean-no-reco-dirty OK")
V1342DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1342 dex check failed"; exit 1; }
echo "v1342 dex assertions OK"
# v1343 source assertions（网页查 ID＋AI 挑歌＋风格弱锚点）：
# ① WebIdLookup 新类：七家＋哔哩哔哩的搜歌 URL/解析/
# 挑歌提示词/挑歌校验都在；Qishui 不支持。
python3 - <<'V1343SRC_EOF'
import os
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    p = base + n
    assert os.path.isfile(p), "v1343 source: missing file " + n
    return open(p, encoding="utf-8").read()
wl = read("WebIdLookup.java")
for frag in ["public final class WebIdLookup",
             "public static LookupResult search(",
             "parseQqShc(", "parseNetease(",
             "parseKugou(", "parseKuwo(", "parseMigu(",
             "parseApple(", "parseBili(",
             "buildPickPrompt(", "parseMediaPick(",
             "supported(", "class Candidate",
             "class LookupResult", "interface Fetcher",
             "qq-shc", "netease-search",
             "kugou-search", "kuwo-search", "migu-search",
             "itunes-search", "bili-search"]:
    assert frag in wl, "v1343 source: WebIdLookup missing " + frag
    print("V1343 SRC present=WebIdLookup:%s OK" % frag)
assert "PKG_QISHUI" in wl, "v1343 source: WebIdLookup must name Qishui pkg"
assert '"unsupported"' in wl, "v1343 source: WebIdLookup must mark unsupported"
print("V1343 SRC WebIdLookup=qishui-unsupported OK")
# ② 弱锚点：StyleReco.Induct 留 weakStyle/weakShare，
# 没过 30% 线时也留下来（结论仍以 concluded 为准）。
sr = read("StyleReco.java")
assert "weakStyle" in sr and "weakShare" in sr, "v1343 source: StyleReco missing weak anchor fields"
i = sr.index("if (r.topShare < SHARE_MIN) {")
body = sr[i:i+900]
assert "r.weakStyle = r.topStyle" in body, "v1343 source: induce must keep weakStyle"
assert "r.weakShare = r.topShare" in body, "v1343 source: induce must keep weakShare"
print("V1343 SRC StyleReco=weak-anchor OK")
# ③ RecoCtx 弱锚点＋recoContext 记原因；buildRecoPrompt
# 弱锚点渲染「偏向 X（约 N%）」。
mp = read("MediaPlay.java")
assert "public boolean weakStyle" in mp, "v1343 source: RecoCtx missing weakStyle"
i = mp.index("public static RecoCtx recoContext(Context ctx,")
j = mp.index("    /** v1340: 已转正常听的歌手", i)
body = mp[i:j]
assert "MediaPlay recoCtx why=" in body, "v1343 source: recoContext must log why"
assert "rc.weakStyle = true" in body, "v1343 source: recoContext must carry weak anchor"
print("V1343 SRC recoContext=weak-anchor+why OK")
i = mp.index("public static String buildRecoPrompt(String base,")
j = mp.index("    /** v1340: wantIdKind 的主键", i)
body = mp[i:j]
assert "偏向" in body and "约" in body, "v1343 source: buildRecoPrompt must render weak style"
print("V1343 SRC buildRecoPrompt=weak-style-line OK")
V1343SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1343 source check failed"; exit 1; }
echo "v1343 source assertions OK"
mkdir -p /tmp/bb1373-mediatest
cat > /tmp/bb1373-mediatest/Test1343.java <<'V1343TEST_EOF'
import com.chenan.flymebobo.AiPrompts;
import com.chenan.flymebobo.MediaPlay;
import com.chenan.flymebobo.StyleReco;
import com.chenan.flymebobo.WebIdLookup;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class Test1343 {
    /** 桩抓取：按 URL 回罐头回包，不碰真网。 */
    static final class Stub implements WebIdLookup.Fetcher {
        @Override
        public WebIdLookup.FetchOut fetch(String url,
                String referer, String postBody) {
            WebIdLookup.FetchOut o =
                    new WebIdLookup.FetchOut();
            o.code = 200;
            if (url.contains("search_for_qq_cp")) {
                // v1344: QQ 只走 shc 路（c.y.qq.com 是 500，
                // musicu 回 200 但 sum=0，全撤）。回包形：
                // data.song.list[] → songmid/songname/
                // singer[0].name。
                if (url.contains("%E9%80%80%E5%90%8E")) {
                    // QQ 搜「退后」：周杰伦真歌＋同名萧敬腾＋稻香干扰。
                    o.body = "{\"code\":0,\"data\":{\"song\":{\"list\":["
                            + "{\"songmid\":\"001L1lqm4UAdyo\",\"songname\":\"退后\",\"singer\":[{\"name\":\"周杰伦\"}]},"
                            + "{\"songmid\":\"00AAAA00000000\",\"songname\":\"退后\",\"singer\":[{\"name\":\"萧敬腾\"}]},"
                            + "{\"songmid\":\"00BBBB00000000\",\"songname\":\"稻香\",\"singer\":[{\"name\":\"周杰伦\"}]}]}}}";
                } else if (url.contains("%E6%9C%AA%E5%AE%8C%E6%88%90")) {
                    // 未完成/孙燕姿（地面真值 001fsNdn1zuZnA）。
                    o.body = "{\"code\":0,\"data\":{\"song\":{\"list\":["
                            + "{\"songmid\":\"001fsNdn1zuZnA\",\"songname\":\"未完成\",\"singer\":[{\"name\":\"孙燕姿\"}]},"
                            + "{\"songmid\":\"00CCCC00000000\",\"songname\":\"未完成\",\"singer\":[{\"name\":\"陈奕迅\"}]}]}}}";
                } else if (url.contains("%E6%80%8E%E4%B9%88%E5%8A%9E")) {
                    // v1344: 怎么办我爱你/本兮（v1343 真机测试
                    // 那首；shc 实测第一条 004Y4P2B38wx02）。
                    o.body = "{\"code\":0,\"data\":{\"song\":{\"list\":["
                            + "{\"songmid\":\"004Y4P2B38wx02\",\"songname\":\"怎么办我爱你\",\"singer\":[{\"name\":\"本兮\"}]},"
                            + "{\"songmid\":\"00DDDD00000000\",\"songname\":\"怎么办我爱你\",\"singer\":[{\"name\":\"陈奕迅\"}]}]}}}";
                } else {
                    // 别的歌：空列表 → no-match。
                    o.body = "{\"code\":0,\"data\":{\"song\":{\"list\":[]}}}";
                }
            } else if (url.contains("music.163.com")) {
                o.body = "{\"result\":{\"songs\":["
                        + "{\"id\":123456,\"name\":\"夜曲\",\"artists\":[{\"name\":\"周杰伦\"}]},"
                        + "{\"id\":654321,\"name\":\"夜曲\",\"artists\":[{\"name\":\"周杰伦\"}]}]}}";
            } else if (url.contains("mobilecdn.kugou.com")) {
                o.body = "{\"status\":1,\"data\":{\"info\":["
                        + "{\"hash\":\"ABCDEF123456\",\"songname\":\"夜曲\",\"singername\":\"周杰伦\"}]}}";
            } else if (url.contains("search.kuwo.cn")) {
                // 酷我 r.s 回的是单引号 JS 字面量。
                o.body = "{'TOTAL':'851','abslist':["
                        + "{'MUSICRID':'MUSIC_5036063','SONGNAME':'退后','ARTIST':'萧敬腾','DC_TARGETID':'5036063'},"
                        + "{'MUSICRID':'MUSIC_5036064','SONGNAME':'退后','ARTIST':'周杰伦','DC_TARGETID':'5036064'}]}";
            } else if (url.contains("migu.cn")) {
                o.body = "{\"songList\":["
                        + "{\"contentId\":\"60012345678\",\"songName\":\"夜曲\",\"singerName\":\"周杰伦\"}]}";
            } else if (url.contains("itunes.apple.com")) {
                o.body = "{\"resultCount\":1,\"results\":["
                        + "{\"trackId\":1234567890,\"collectionId\":987654321,\"trackName\":\"夜曲\",\"artistName\":\"周杰伦\"}]}";
            } else if (url.contains("api.bilibili.com")) {
                o.body = "{\"code\":0,\"data\":{\"result\":["
                        + "{\"bvid\":\"BV1xx411c7mD\",\"title\":\"白夜追凶\",\"author\":\"白夜剧组\"}]}}";
            } else {
                o.code = 500;
                o.body = "";
            }
            return o;
        }
    }

    /** 桩抓取：永远 500（网络失败）。 */
    static final class FailStub implements WebIdLookup.Fetcher {
        @Override
        public WebIdLookup.FetchOut fetch(String url,
                String referer, String postBody) {
            WebIdLookup.FetchOut o =
                    new WebIdLookup.FetchOut();
            o.code = 500;
            o.body = "";
            return o;
        }
    }

    public static void main(String[] a) {
        Stub stub = new Stub();
        // ① 推荐提示词（真默认词）：只给标题＋歌手，不用给 ID；
        // 系统会拿歌名去平台搜 ID；例子只有 title/singer。
        MediaPlay.RecoCtx rc = new MediaPlay.RecoCtx();
        rc.concluded = true;
        rc.topStyle = "摇滚";
        rc.topShare = 58;
        rc.topCount = 92;
        rc.titles = new ArrayList<>(Arrays.asList("退后", "稻香", "夜曲"));
        rc.singers = new ArrayList<>(Arrays.asList("周杰伦"));
        String p = MediaPlay.buildRecoPrompt(AiPrompts.MEDIA_RECOMMEND_DEFAULT, "song", rc, "QQ音乐",
                "com.meizu.media.music", "songmid", null);
        System.out.println("prompt_no_id=" + p.contains("不用给 ID"));
        System.out.println("prompt_sys_search=" + p.contains("系统会直接拿歌名去平台搜索"));
        System.out.println("prompt_no_idkind=" + !p.contains("idKind"));
        System.out.println("prompt_no_fakeid=" + !p.contains("不要猜一个假 ID"));
        System.out.println("prompt_example=" + (p.contains("\"title\":\"…\"") && p.contains("\"singer\":\"…\"") && !p.contains("\"id\"")));
        // 挑歌默认词：ID 只能从搜索结果里拿，绝不许编。
        System.out.println("pick_base=" + (AiPrompts.MEDIA_PICK_DEFAULT.contains("ID 只能从上面给你的搜索结果里拿")
                && AiPrompts.MEDIA_PICK_DEFAULT.contains("绝不许自己编一个 ID")
                && AiPrompts.MEDIA_PICK_DEFAULT.contains("不能改 ID")));
        // ② parseMediaReco：只有标题＋歌手也算推荐出来。
        MediaPlay.Reco r0 = MediaPlay.parseMediaReco("{\"title\":\"退后\",\"singer\":\"周杰伦\"}");
        System.out.println("reco_title=" + (r0 == null ? "" : r0.title));
        System.out.println("reco_singer=" + (r0 == null ? "" : r0.singer));
        System.out.println("reco_noid=" + (r0 != null && r0.mid == null));
        MediaPlay.Reco r1 = MediaPlay.parseMediaReco("{\"title\":\"未完成\",\"singer\":\"孙燕姿\"}");
        System.out.println("reco_wcw=" + (r1 != null && "未完成".equals(r1.title)));
        System.out.println("reco_empty_null=" + (MediaPlay.parseMediaReco("{}") == null));
        System.out.println("reco_nosinger_null=" + (MediaPlay.parseMediaReco("{\"singer\":\"周杰伦\"}") == null));
        // ③ QQ/魅族：搜「退后」→ 3 条候选 → AI 挑对的 → 合成直放链接。
        WebIdLookup.LookupResult lr = WebIdLookup.search("退后", "周杰伦", "com.meizu.media.music", "song", stub);
        System.out.println("qq_route=" + lr.route);
        System.out.println("qq_cands=" + lr.cands.size());
        System.out.println("qq_first=" + (lr.cands.isEmpty() ? "" : lr.cands.get(0).id));
        String pickP = WebIdLookup.buildPickPrompt(AiPrompts.MEDIA_PICK_DEFAULT, "song", "退后", "周杰伦", lr.cands, "songmid");
        System.out.println("pick_prompt_cands=" + (pickP.contains("001L1lqm4UAdyo") && pickP.contains("萧敬腾") && pickP.contains("ID 只能从上面给你的搜索结果里拿")));
        MediaPlay.MediaId picked = WebIdLookup.parseMediaPick(
                "{\"title\":\"退后\",\"id\":\"001L1lqm4UAdyo\",\"idKind\":\"songmid\",\"singer\":\"周杰伦\"}",
                lr.cands, "退后", "周杰伦");
        System.out.println("pick_id=" + (picked == null ? "" : picked.id));
        String mzTpl = MediaPlay.knownTemplate("com.meizu.media.music").template;
        System.out.println("qq_uri=" + (picked == null ? "" : MediaPlay.composeKnownUri(mzTpl, picked, "退后")));
        // ④ 地面真值：未完成/孙燕姿 → 001fsNdn1zuZnA（v1344：QQ 只走 shc 路）。
        WebIdLookup.LookupResult lr2 = WebIdLookup.search("未完成", "孙燕姿", "com.meizu.media.music", "song", stub);
        System.out.println("wcw_route=" + lr2.route);
        System.out.println("wcw_cands=" + lr2.cands.size());
        MediaPlay.MediaId picked2 = WebIdLookup.parseMediaPick(
                "{\"title\":\"未完成\",\"id\":\"001fsNdn1zuZnA\",\"idKind\":\"songmid\",\"singer\":\"孙燕姿\"}",
                lr2.cands, "未完成", "孙燕姿");
        System.out.println("wcw_id=" + (picked2 == null ? "" : picked2.id));
        System.out.println("wcw_uri=" + (picked2 == null ? "" : MediaPlay.composeKnownUri(mzTpl, picked2, "未完成")));
        // ⑤ 挑歌校验：同名不同歌手 / 编的 ID / 标题对不上 / {} 都拒。
        MediaPlay.MediaId wrongSinger = WebIdLookup.parseMediaPick(
                "{\"title\":\"退后\",\"id\":\"00AAAA00000000\",\"idKind\":\"songmid\",\"singer\":\"萧敬腾\"}",
                lr.cands, "退后", "周杰伦");
        System.out.println("pick_wrong_singer_null=" + (wrongSinger == null));
        MediaPlay.MediaId fakeId = WebIdLookup.parseMediaPick(
                "{\"title\":\"退后\",\"id\":\"00FAKEID000000\",\"idKind\":\"songmid\",\"singer\":\"周杰伦\"}",
                lr.cands, "退后", "周杰伦");
        System.out.println("pick_fake_id_null=" + (fakeId == null));
        // 标题对不上：AI 挑了稻香那条候选的 ID，但推荐是退后——
        // 候选的标题与推荐对不上，拒。注意回包里的 title 字段
        // 本身不参与校验（候选列表才是真值，模块只信它）。
        MediaPlay.MediaId wrongTitle = WebIdLookup.parseMediaPick(
                "{\"title\":\"稻香\",\"id\":\"00BBBB00000000\",\"idKind\":\"songmid\",\"singer\":\"周杰伦\"}",
                lr.cands, "退后", "周杰伦");
        System.out.println("pick_wrong_title_null=" + (wrongTitle == null));
        System.out.println("pick_empty_null=" + (WebIdLookup.parseMediaPick("{}", lr.cands, "退后", "周杰伦") == null));
        System.out.println("pick_no_cands_null=" + (WebIdLookup.parseMediaPick("{\"title\":\"退后\",\"id\":\"001L1lqm4UAdyo\"}", new ArrayList<WebIdLookup.Candidate>(), "退后", "周杰伦") == null));
        // ⑥ 网易：songid → orpheus://song/<id>。
        WebIdLookup.LookupResult lrNe = WebIdLookup.search("夜曲", "周杰伦", "com.netease.cloudmusic", "song", stub);
        System.out.println("ne_route=" + lrNe.route);
        System.out.println("ne_cands=" + lrNe.cands.size());
        MediaPlay.MediaId pickedNe = WebIdLookup.parseMediaPick(
                "{\"title\":\"夜曲\",\"id\":\"123456\",\"idKind\":\"songid\",\"singer\":\"周杰伦\"}",
                lrNe.cands, "夜曲", "周杰伦");
        System.out.println("ne_id=" + (pickedNe == null ? "" : pickedNe.id));
        String neTpl = MediaPlay.knownTemplate("com.netease.cloudmusic").template;
        System.out.println("ne_uri=" + (pickedNe == null ? "" : MediaPlay.composeKnownUri(neTpl, pickedNe, "夜曲")));
        // ⑦ 酷狗：FileHash＋歌名 → kugou://…?hash=…&filename=…（歌名 URL 编码）。
        WebIdLookup.LookupResult lrKg = WebIdLookup.search("夜曲", "周杰伦", "com.kugou.android", "song", stub);
        System.out.println("kg_route=" + lrKg.route);
        MediaPlay.MediaId pickedKg = WebIdLookup.parseMediaPick(
                "{\"title\":\"夜曲\",\"id\":\"ABCDEF123456\",\"idKind\":\"FileHash\",\"singer\":\"周杰伦\"}",
                lrKg.cands, "夜曲", "周杰伦");
        System.out.println("kg_id=" + (pickedKg == null ? "" : pickedKg.id));
        String kgTpl = MediaPlay.knownTemplate("com.kugou.android").template;
        System.out.println("kg_uri=" + (pickedKg == null ? "" : MediaPlay.composeKnownUri(kgTpl, pickedKg, "夜曲")));
        // ⑧ 酷我：rid 是 MUSICRID 去前缀的数字 → kwapp://play?rid=…。
        WebIdLookup.LookupResult lrKw = WebIdLookup.search("退后", "萧敬腾", "cn.kuwo.player", "song", stub);
        System.out.println("kw_route=" + lrKw.route);
        System.out.println("kw_cands=" + lrKw.cands.size());
        MediaPlay.MediaId pickedKw = WebIdLookup.parseMediaPick(
                "{\"title\":\"退后\",\"id\":\"5036063\",\"idKind\":\"rid\",\"singer\":\"萧敬腾\"}",
                lrKw.cands, "退后", "萧敬腾");
        System.out.println("kw_id=" + (pickedKw == null ? "" : pickedKw.id));
        String kwTpl = MediaPlay.knownTemplate("cn.kuwo.player").template;
        System.out.println("kw_uri=" + (pickedKw == null ? "" : MediaPlay.composeKnownUri(kwTpl, pickedKw, "退后")));
        // ⑨ 咪咕：contentId → mgmusic://play?type=song&id=…。
        WebIdLookup.LookupResult lrMg = WebIdLookup.search("夜曲", "周杰伦", "cmccwm.mobilemusic", "song", stub);
        System.out.println("mg_route=" + lrMg.route);
        MediaPlay.MediaId pickedMg = WebIdLookup.parseMediaPick(
                "{\"title\":\"夜曲\",\"id\":\"60012345678\",\"idKind\":\"contentId\",\"singer\":\"周杰伦\"}",
                lrMg.cands, "夜曲", "周杰伦");
        System.out.println("mg_id=" + (pickedMg == null ? "" : pickedMg.id));
        String mgTpl = MediaPlay.knownTemplate("cmccwm.mobilemusic").template;
        System.out.println("mg_uri=" + (pickedMg == null ? "" : MediaPlay.composeKnownUri(mgTpl, pickedMg, "夜曲")));
        // ⑩ 苹果：trackId＋collectionId 双 ID → music.apple.com/…?i=<trackId>&autoplay=true。
        WebIdLookup.LookupResult lrAp = WebIdLookup.search("夜曲", "周杰伦", "com.apple.android.music", "song", stub);
        System.out.println("ap_route=" + lrAp.route);
        MediaPlay.MediaId pickedAp = WebIdLookup.parseMediaPick(
                "{\"title\":\"夜曲\",\"id\":\"1234567890\",\"idKind\":\"trackId\",\"singer\":\"周杰伦\"}",
                lrAp.cands, "夜曲", "周杰伦");
        System.out.println("ap_id=" + (pickedAp == null ? "" : pickedAp.id));
        System.out.println("ap_id2=" + (pickedAp == null ? "" : pickedAp.id2));
        String apTpl = MediaPlay.knownTemplate("com.apple.android.music").template;
        System.out.println("ap_uri=" + (pickedAp == null ? "" : MediaPlay.composeKnownUri(apTpl, pickedAp, "夜曲")));
        // ⑪ 哔哩哔哩：bvid → bilibili://video/<bvid>。
        WebIdLookup.LookupResult lrBi = WebIdLookup.search("白夜追凶", "", "tv.danmaku.bili", "video", stub);
        System.out.println("bi_route=" + lrBi.route);
        MediaPlay.MediaId pickedBi = WebIdLookup.parseMediaPick(
                "{\"title\":\"白夜追凶\",\"id\":\"BV1xx411c7mD\",\"idKind\":\"bvid\"}",
                lrBi.cands, "白夜追凶", "");
        System.out.println("bi_id=" + (pickedBi == null ? "" : pickedBi.id));
        List<MediaPlay.Declared> dec = new ArrayList<>();
        dec.add(new MediaPlay.Declared("bilibili", "video", ""));
        String biTpl = MediaPlay.pickDirectPlayTemplate(dec);
        System.out.println("bi_uri=" + (pickedBi == null ? "" : MediaPlay.composeKnownUri(biTpl, pickedBi, "白夜追凶")));
        // ⑫ 汽水：接口没确认，不支持网页查 ID。
        WebIdLookup.LookupResult lrQs = WebIdLookup.search("夜曲", "周杰伦", "com.luna.music", "song", stub);
        System.out.println("qs_unsupported=" + "unsupported".equals(lrQs.failWhy));
        System.out.println("qs_cands=" + lrQs.cands.size());
        // ⑬ 查不到 / 查失败 → 回落（不发、不编）。
        WebIdLookup.LookupResult lrMiss = WebIdLookup.search("不存在的歌", "", "com.meizu.media.music", "song", stub);
        System.out.println("miss_failwhy=" + lrMiss.failWhy);
        System.out.println("miss_cands=" + lrMiss.cands.size());
        WebIdLookup.LookupResult lrFail = WebIdLookup.search("夜曲", "周杰伦", "com.netease.cloudmusic", "song", new FailStub());
        System.out.println("fail_failwhy=" + lrFail.failWhy);
        System.out.println("fail_cands=" + lrFail.cands.size());
        WebIdLookup.LookupResult lrEmpty = WebIdLookup.search("", "", "com.meizu.media.music", "song", stub);
        System.out.println("empty_failwhy=" + lrEmpty.failWhy);
        WebIdLookup.LookupResult lrUnk = WebIdLookup.search("夜曲", "周杰伦", "com.example.unknown", "song", stub);
        System.out.println("unk_failwhy=" + lrUnk.failWhy);
        // ⑭ supported()。
        System.out.println("sup_meizu=" + WebIdLookup.supported("com.meizu.media.music", "song"));
        System.out.println("sup_qishui=" + WebIdLookup.supported("com.luna.music", "song"));
        System.out.println("sup_bili_video=" + WebIdLookup.supported("tv.danmaku.bili", "video"));
        System.out.println("sup_bili_song=" + WebIdLookup.supported("tv.danmaku.bili", "song"));
        // ⑮ 风格弱锚点：7/25=28% 不下结论、但留弱锚点；提示词里写「偏向」。
        List<StyleReco.Evidence> items = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            StyleReco.Evidence e = new StyleReco.Evidence();
            e.title = "抒情歌" + i;
            e.artist = "流行歌手";
            items.add(e);
        }
        for (int i = 0; i < 6; i++) {
            StyleReco.Evidence e = new StyleReco.Evidence();
            e.title = "摇滚歌" + i;
            items.add(e);
        }
        for (int i = 0; i < 6; i++) {
            StyleReco.Evidence e = new StyleReco.Evidence();
            e.title = "民谣歌" + i;
            items.add(e);
        }
        for (int i = 0; i < 6; i++) {
            StyleReco.Evidence e = new StyleReco.Evidence();
            e.title = "古风歌" + i;
            items.add(e);
        }
        StyleReco.Induct in = StyleReco.induce("song", items, null);
        System.out.println("weak_concluded=" + in.concluded);
        System.out.println("weak_style=" + in.weakStyle);
        System.out.println("weak_share=" + in.weakShare);
        System.out.println("weak_top_empty=" + in.topStyle.isEmpty());
        System.out.println("weak_why=" + in.learningWhy);
        MediaPlay.RecoCtx rcw = new MediaPlay.RecoCtx();
        rcw.weakStyle = true;
        rcw.topStyle = "抒情流行";
        rcw.topShare = 28;
        String pw = MediaPlay.buildRecoPrompt("BASE", "song", rcw, "QQ音乐", "com.meizu.media.music", "songmid", null);
        System.out.println("weak_prompt=" + pw.contains("偏向抒情流行"));
        System.out.println("weak_prompt_share=" + pw.contains("约28%"));
        System.out.println("weak_prompt_no_concluded=" + !pw.contains("的风格是"));
    }
}
V1343TEST_EOF
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -cp "/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  -d /tmp/bb1373-mediatest /tmp/bb1373-mediatest/Test1343.java \
  || { echo "ASSERT FAIL: v1343 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  Test1343 > /tmp/bb1373-mediatest/out.txt \
  || { echo "ASSERT FAIL: v1343 harness run failed"; exit 1; }
python3 - /tmp/bb1373-mediatest/out.txt <<'V1343FUNC_EOF'
import sys
lines = {}
for ln in open(sys.argv[1], encoding="utf-8").read().splitlines():
    if "=" in ln:
        k, v = ln.split("=", 1)
        lines[k.strip()] = v.strip()
def eq(k, want):
    got = lines.get(k)
    assert got == want, "v1343 func: %s must be %r, got %r" % (k, want, got)
    print("V1343 FUNC %s=%s OK" % (k, got))
# ① 推荐提示词（真默认词）：只给标题＋歌手，不用给 ID。
eq("prompt_no_id", "true")
eq("prompt_sys_search", "true")
eq("prompt_no_idkind", "true")
eq("prompt_no_fakeid", "true")
eq("prompt_example", "true")
eq("pick_base", "true")
# ② parseMediaReco：只有标题＋歌手也算推荐出来。
eq("reco_title", "退后")
eq("reco_singer", "周杰伦")
eq("reco_noid", "true")
eq("reco_wcw", "true")
eq("reco_empty_null", "true")
eq("reco_nosinger_null", "true")
# ③ QQ/魅族：搜「退后」→ 3 条候选 → AI 挑对的 → 合成直放链接。
eq("qq_route", "qq-shc")
eq("qq_cands", "3")
eq("qq_first", "001L1lqm4UAdyo")
eq("pick_prompt_cands", "true")
eq("pick_id", "001L1lqm4UAdyo")
eq("qq_uri", "meizu-music://qqmusiclite?action=play_music&songmid=001L1lqm4UAdyo")
# ④ 地面真值：未完成/孙燕姿 → 001fsNdn1zuZnA（v1344：只走 shc 路）。
eq("wcw_route", "qq-shc")
eq("wcw_cands", "2")
eq("wcw_id", "001fsNdn1zuZnA")
eq("wcw_uri", "meizu-music://qqmusiclite?action=play_music&songmid=001fsNdn1zuZnA")
# ⑤ 挑歌校验：同名不同歌手 / 编的 ID / 标题对不上 / {} 都拒。
eq("pick_wrong_singer_null", "true")
eq("pick_fake_id_null", "true")
eq("pick_wrong_title_null", "true")
eq("pick_empty_null", "true")
eq("pick_no_cands_null", "true")
# ⑥ 网易：songid → orpheus://song/<id>。
eq("ne_route", "netease-search")
eq("ne_cands", "2")
eq("ne_id", "123456")
eq("ne_uri", "orpheus://song/123456")
# ⑦ 酷狗：FileHash＋歌名 → kugou://…?hash=…&filename=…（歌名 URL 编码）。
eq("kg_route", "kugou-search")
eq("kg_id", "ABCDEF123456")
eq("kg_uri", "kugou://m.kugou.com/playsong?hash=ABCDEF123456&filename=%E5%A4%9C%E6%9B%B2")
# ⑧ 酷我：rid 是 MUSICRID 去前缀的数字 → kwapp://play?rid=…。
eq("kw_route", "kuwo-search")
eq("kw_cands", "2")
eq("kw_id", "5036063")
eq("kw_uri", "kwapp://play?rid=5036063")
# ⑨ 咪咕：contentId → mgmusic://play?type=song&id=…。
eq("mg_route", "migu-search")
eq("mg_id", "60012345678")
eq("mg_uri", "mgmusic://play?type=song&id=60012345678")
# ⑩ 苹果：trackId＋collectionId 双 ID → music.apple.com/…?i=<trackId>&autoplay=true。
eq("ap_route", "itunes-search")
eq("ap_id", "1234567890")
eq("ap_id2", "987654321")
eq("ap_uri", "https://music.apple.com/cn/album/x/987654321?i=1234567890&autoplay=true")
# ⑪ 哔哩哔哩：bvid → bilibili://video/<bvid>。
eq("bi_route", "bili-search")
eq("bi_id", "BV1xx411c7mD")
eq("bi_uri", "bilibili://video/BV1xx411c7mD")
# ⑫ 汽水：接口没确认，不支持网页查 ID。
eq("qs_unsupported", "true")
eq("qs_cands", "0")
# ⑬ 查不到 / 查失败 → 回落（不发、不编）。
eq("miss_failwhy", "no-match")
eq("miss_cands", "0")
eq("fail_failwhy", "http-500")
eq("fail_cands", "0")
eq("empty_failwhy", "empty-title")
eq("unk_failwhy", "unsupported")
# ⑭ supported()。
eq("sup_meizu", "true")
eq("sup_qishui", "false")
eq("sup_bili_video", "true")
eq("sup_bili_song", "false")
# ⑮ 风格弱锚点：7/25=28% 不下结论、但留弱锚点；提示词里写「偏向」。
eq("weak_concluded", "false")
eq("weak_style", "抒情流行")
eq("weak_share", "28")
eq("weak_top_empty", "true")
eq("weak_why", "听得最散，最高的抒情流行只占 28%，未过 30%")
eq("weak_prompt", "true")
eq("weak_prompt_share", "true")
eq("weak_prompt_no_concluded", "true")
print("V1343 FUNC web-lookup+pick+weak-style OK")
V1343FUNC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1343 functional check failed"; exit 1; }
echo "v1343 functional assertions OK"
python3 - "$OUT" <<'V1343DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for frag in [b"WebIdLookup", b"parseMediaPick", b"buildPickPrompt",
             b"parseQqShc", b"parseKuwo", b"parseMediaReco",
             b"buildRecoPrompt", b"KEY_MEDIA_PICK",
             b"MediaPlay id=web", b"MediaPlay id=pick"]:
    assert frag in dex, "v1343 dex must contain %r" % frag
print("V1343 DEX present=WebIdLookup+pick+reco OK")
V1343DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1343 dex check failed"; exit 1; }
echo "v1343 dex assertions OK"
# v1344 source + functional + dex assertions（QQ 换 shc 路＋
# 卡片分 kind＋老卡「放」走网页查 ID）：
# ① 源码断言（build copy）：WebIdLookup 只走 shc（musicu/
# c.y.qq.com 死路撤干净）；老管线不再调 askMediaId，改走
# 网页查 ID＋AI 挑歌；mention 分 kind 凭场景信号（follow
# 分支＋scene 入参＋MediaPlay 三个纯方法）。
python3 - <<'V1344SRC_EOF'
import os
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    p = base + n
    assert os.path.isfile(p), "v1344 source: missing file " + n
    return open(p, encoding="utf-8").read()
wl = read("WebIdLookup.java")
for frag in ["shc.y.qq.com", "search_for_qq_cp",
             "parseQqShc(", "qq-shc"]:
    assert frag in wl, "v1344 source: WebIdLookup missing " + frag
    print("V1344 SRC present=WebIdLookup:%s OK" % frag)
# 死路撤干净：musicu/c.y.qq.com 的方法与 URL 不许再出现
# （注释里提旧路作说明的不算，只查带括号的方法/URL 名）。
for bad in ["qqMusicuUrl(", "qqMusicuBody(", "parseQqMusicu(",
            "parseQq(", "client_search_cp",
            "u.y.qq.com/cgi-bin/musicu.fcg"]:
    assert bad not in wl, "v1344 source: dead QQ route must be gone: " + bad
print("V1344 SRC absent=WebIdLookup:dead-qq-routes-gone OK")
mp = read("MediaPlay.java")
for frag in ["mentionKindFor(", "showNameFromText(",
             "bracketName("]:
    assert frag in mp, "v1344 source: MediaPlay missing " + frag
    print("V1344 SRC present=MediaPlay:%s OK" % frag)
ns = read("NotificationService.java")
# askMediaId 方法已删：定义与调用（带括号）全都不许再出现。
assert "askMediaId(" not in ns, "v1344 source: askMediaId must be gone from NS"
print("V1344 SRC absent=NS:askMediaId-gone OK")
# 老管线 step ② 走网页查 ID＋本地挑＋AI 核验（方法体
# 范围：runMediaPlayPipeline 起，到 TplRes 类为止）。
i = ns.index("private void runMediaPlayPipeline")
j = ns.index("private static final class TplRes", i)
body = ns[i:j]
for frag in ["WebIdLookup.search(title, artist,",
             "MediaPlay id=web", "MediaPlay id=pick"]:
    assert frag in body, "v1344 source: old pipeline missing " + frag
# v1349: 挑歌段抽到 pickMediaIdFromCandidates（同上，
# 核验词/核验解析在 helper 里，老管线只调它）。
# v1357: helper 签名改走 PickRes（本地挑＋AI 核验，双认
# 已撤）。
hp = ns.index("private PickRes pickMediaIdFromCandidates(")
hj = ns.index("\n    private ", hp + 10)
pick_body = ns[hp:hj]
for frag in ["buildVerifyPrompt("]:
    assert frag in pick_body, "v1357 source: pick helper missing " + frag
assert "parseMediaVerify(reply)" in pick_body, "v1357 source: pick helper must call parseMediaVerify(reply)"
assert "parseMediaPick(" not in pick_body, "v1357 source: pick helper must not call parseMediaPick anymore"
assert "askMediaId(" not in body, "v1344 source: old pipeline must not call askMediaId"
assert "AI 给的" not in body, "v1344 source: old pipeline must not report AI-given ID"
print("V1344 SRC old-pipeline=web-lookup+pick OK")
# follow 分支：maybeOfferRecoCard 里 scene=follow → video 卡。
assert '"follow".equals(scene)' in ns, "v1344 source: follow branch missing"
i = ns.index('"follow".equals(scene)')
seg = ns[i:i+1200]
assert 'c.kind = "video"' in seg, "v1344 source: follow branch must build video card"
assert "MediaPlay.bracketName(text)" in seg, "v1344 source: follow branch must take name from 《》"
assert "RecoCard.videoAppPkg(this)" in seg, "v1344 source: follow card must go to video app"
print("V1344 SRC follow-branch=video-card OK")
# mention 入参带 scene；follow 先行；parseShowName 委托。
assert "maybeOfferMentionCard(String scene," in ns, "v1344 source: mention must take scene"
assert "maybeOfferMentionCard(scene, t, manualTest," in ns, "v1344 source: scene caller must pass scene"
assert "maybeOfferMentionCard(null, t, false, false);" in ns, "v1344 source: idle caller must pass null scene"
assert "RecoCard mention follow video=" in ns, "v1344 source: mention follow must log video card"
i = ns.index("private String parseShowName(String text)")
seg = ns[i:i+600]
assert "MediaPlay.showNameFromText(text)" in seg, "v1344 source: parseShowName must delegate to MediaPlay"
print("V1344 SRC mention=scene-first OK")
# 诊断先上面板（v1344, wei 2026-12-19 20:02 定）：诊断
# 推荐管线收尾走 finishMediaPlayRecoCard，上面板一张
# 跟真实推荐卡一样的卡，不再直接 fire；老管线 finish
# 仍直发（testTag 非空时）。
i = ns.index("private void runMediaPlayRecoPipeline(Context ctx,")
j = ns.index("    /** v1337: 拿不准播放模板时", i)
reco = ns[i:j]
assert "finishMediaPlayRecoCard(" in reco, "v1344 source: reco pipeline must finish with card"
assert "finishMediaPlayPipeline(" not in reco, "v1344 source: reco pipeline must not use old finish"
assert "fireMediaPlayUri(" not in reco, "v1344 source: reco pipeline must not fire directly"
print("V1344 SRC reco-finish=card-not-fire OK")
i = ns.index("private void finishMediaPlayRecoCard(")
j = ns.index("    /** v1340: 诊断随机推荐问询入口", i)
fin = ns[i:j]
for frag in ["composeAndSaveMediaPlay(", "RecoCard.offer(",
             "c.kind = kind", '"drama" : "listen"',
             "TEST_ID_PREFIX", "已上面板"]:
    assert frag in fin, "v1344 source: reco card finish missing " + frag
    print("V1344 SRC present=reco-card-finish:%s OK" % frag)
assert "fireMediaPlayUri(" not in fin, "v1344 source: reco card finish must not fire"
print("V1344 SRC reco-card=offer-kind-scene OK")
# 老管线 finish 仍直发（testTag 非空时）；点面板卡上的
# 放走 resolveOpen 读存下的直放链接（MorningReceiver）。
i = ns.index("private void finishMediaPlayPipeline(")
j = ns.index("    /** v1344: 诊断随机推荐收尾", i)
old = ns[i:j]
assert "fireMediaPlayUri(" in old, "v1344 source: old finish must still fire"
assert "composeAndSaveMediaPlay(" in old, "v1344 source: old finish must share compose+save"
print("V1344 SRC old-finish=still-fires OK")
mr = read("MorningReceiver.java")
assert "RecoCard.resolveOpen(ctx, c)" in mr, "v1344 source: panel play must resolve saved link"
# v1345: panel play 改传 miniwindow（调用跨行，扁平化后断言）。
assert "openRecoPlan(ctx, p, c, FeatureFlags.miniwindow)" in " ".join(mr.split()), "v1345 source: panel play must open resolved plan with miniwindow"
print("V1344 SRC panel-play=resolve-saved-link OK")
V1344SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1344 source check failed"; exit 1; }
echo "v1344 source assertions OK"
mkdir -p /tmp/bb1373-mediatest
cat > /tmp/bb1373-mediatest/Test1344.java <<'V1344TEST_EOF'
import com.chenan.flymebobo.MediaPlay;
import com.chenan.flymebobo.WebIdLookup;
import java.util.ArrayList;
import java.util.List;

public class Test1344 {
    /** 桩抓取：QQ 只走 shc（search_for_qq_cp），不碰真网。 */
    static final class Stub implements WebIdLookup.Fetcher {
        @Override
        public WebIdLookup.FetchOut fetch(String url,
                String referer, String postBody) {
            WebIdLookup.FetchOut o =
                    new WebIdLookup.FetchOut();
            o.code = 200;
            if (url.contains("search_for_qq_cp")) {
                if (url.contains("%E9%80%80%E5%90%8E")) {
                    o.body = "{\"code\":0,\"data\":{\"song\":{\"list\":["
                            + "{\"songmid\":\"001L1lqm4UAdyo\",\"songname\":\"退后\",\"singer\":[{\"name\":\"周杰伦\"}]},"
                            + "{\"songmid\":\"00AAAA00000000\",\"songname\":\"退后\",\"singer\":[{\"name\":\"萧敬腾\"}]}]}}}";
                } else if (url.contains("%E6%80%8E%E4%B9%88%E5%8A%9E")) {
                    o.body = "{\"code\":0,\"data\":{\"song\":{\"list\":["
                            + "{\"songmid\":\"004Y4P2B38wx02\",\"songname\":\"怎么办我爱你\",\"singer\":[{\"name\":\"本兮\"}]},"
                            + "{\"songmid\":\"00DDDD00000000\",\"songname\":\"怎么办我爱你\",\"singer\":[{\"name\":\"陈奕迅\"}]}]}}}";
                } else {
                    o.body = "{\"code\":0,\"data\":{\"song\":{\"list\":[]}}}";
                }
            } else {
                o.code = 500;
                o.body = "";
            }
            return o;
        }
    }

    public static void main(String[] a) {
        Stub stub = new Stub();
        // ① 追剧 follow 的 mention → video（场景信号定 kind）。
        System.out.println("follow_video=" + MediaPlay.mentionKindFor("follow",
                "你追的《凡人修仙传》第205话更新了，慕兰之战29。"));
        // 场景已定是剧，哪怕文本里没《》也还是 video（取不到
        // 名字是建卡那步回 null，不是 kind 猜错）。
        System.out.println("follow_nobracket=" + MediaPlay.mentionKindFor("follow",
                "追剧更新了"));
        // ② 没场景信号时，靠看剧动词认剧（「追的」也算）。
        System.out.println("verb_zhui=" + MediaPlay.mentionKindFor(null,
                "追《凡人修仙传》"));
        System.out.println("verb_zhuide=" + MediaPlay.mentionKindFor(null,
                "你追的《凡人修仙传》第205话更新了，慕兰之战29。"));
        System.out.println("verb_kan=" + MediaPlay.mentionKindFor(null,
                "看《白夜追凶》"));
        // ③ 真歌的 mention → song（绝不能出剧卡）。
        System.out.println("song_ting=" + MediaPlay.mentionKindFor(null,
                "我想听《退后》"));
        System.out.println("song_plain=" + MediaPlay.mentionKindFor(null,
                "《退后》真好听"));
        // ④ 什么都没有 → null，不上卡。
        System.out.println("none_null=" + MediaPlay.mentionKindFor(null,
                "今天天气不错"));
        // ⑤ 取名：follow 的剧名从《》里取；追的动词也认得出。
        System.out.println("bracket=" + MediaPlay.bracketName(
                "你追的《凡人修仙传》第205话更新了，慕兰之战29。"));
        System.out.println("show_zhuide=" + MediaPlay.showNameFromText(
                "你追的《凡人修仙传》第205话更新了，慕兰之战29。"));
        System.out.println("show_song_null=" + MediaPlay.showNameFromText(
                "我想听《退后》"));
        // ⑥ QQ shc 路：退后 → 001L1lqm4UAdyo（地面真值）。
        WebIdLookup.LookupResult lr = WebIdLookup.search("退后", "周杰伦",
                "com.meizu.media.music", "song", stub);
        System.out.println("shc_route=" + lr.route);
        System.out.println("shc_cands=" + lr.cands.size());
        System.out.println("shc_first=" + (lr.cands.isEmpty() ? "" : lr.cands.get(0).id));
        // ⑦ QQ shc 路：怎么办我爱你/本兮 → 004Y4P2B38wx02
        // （v1343 真机测试那首，shc 实测第一条）。
        WebIdLookup.LookupResult lr2 = WebIdLookup.search("怎么办我爱你", "本兮",
                "com.meizu.media.music", "song", stub);
        System.out.println("shc_zmb_route=" + lr2.route);
        System.out.println("shc_zmb_first=" + (lr2.cands.isEmpty() ? "" : lr2.cands.get(0).id));
        MediaPlay.MediaId picked = WebIdLookup.parseMediaPick(
                "{\"title\":\"怎么办我爱你\",\"id\":\"004Y4P2B38wx02\",\"idKind\":\"songmid\",\"singer\":\"本兮\"}",
                lr2.cands, "怎么办我爱你", "本兮");
        System.out.println("shc_zmb_pick=" + (picked == null ? "" : picked.id));
        String mzTpl = MediaPlay.knownTemplate("com.meizu.media.music").template;
        System.out.println("shc_zmb_uri=" + (picked == null ? "" : MediaPlay.composeKnownUri(mzTpl, picked, "怎么办我爱你")));
        // ⑨ 诊断卡 kind 取管线 kind（歌是歌卡、剧是剧卡）：
        // 常量本身就是 song/video，finishMediaPlayRecoCard
        // 里 c.kind = kind（源码断言已锁），这里锁常量值。
        System.out.println("kind_song=" + MediaPlay.KIND_SONG);
        System.out.println("kind_video=" + MediaPlay.KIND_VIDEO);
        // ⑧ shc 空列表 → no-match（不发、不编）。
        WebIdLookup.LookupResult lrMiss = WebIdLookup.search("不存在的歌", "",
                "com.meizu.media.music", "song", stub);
        System.out.println("shc_miss_failwhy=" + lrMiss.failWhy);
        System.out.println("shc_miss_cands=" + lrMiss.cands.size());
    }
}
V1344TEST_EOF
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -cp "/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  -d /tmp/bb1373-mediatest /tmp/bb1373-mediatest/Test1344.java \
  || { echo "ASSERT FAIL: v1344 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  Test1344 > /tmp/bb1373-mediatest/out.txt \
  || { echo "ASSERT FAIL: v1344 harness run failed"; exit 1; }
python3 - /tmp/bb1373-mediatest/out.txt <<'V1344FUNC_EOF'
import sys
lines = {}
for ln in open(sys.argv[1], encoding="utf-8").read().splitlines():
    if "=" in ln:
        k, v = ln.split("=", 1)
        lines[k.strip()] = v.strip()
def eq(k, want):
    got = lines.get(k)
    assert got == want, "v1344 func: %s must be %r, got %r" % (k, want, got)
    print("V1344 FUNC %s=%s OK" % (k, got))
# ① 追剧 follow → video（场景信号定 kind，绝不出歌卡）。
eq("follow_video", "video")
eq("follow_nobracket", "video")
# ② 没场景信号时，看剧动词认剧（「追的」也算）。
eq("verb_zhui", "video")
eq("verb_zhuide", "video")
eq("verb_kan", "video")
# ③ 真歌 → song（绝不出剧卡）。
eq("song_ting", "song")
eq("song_plain", "song")
# ④ 什么都没有 → null。
eq("none_null", "null")
# ⑤ 取名。
eq("bracket", "凡人修仙传")
eq("show_zhuide", "凡人修仙传")
eq("show_song_null", "null")
# ⑥⑦ QQ shc 路：两条地面真值。
eq("shc_route", "qq-shc")
eq("shc_cands", "2")
eq("shc_first", "001L1lqm4UAdyo")
eq("shc_zmb_route", "qq-shc")
eq("shc_zmb_first", "004Y4P2B38wx02")
eq("shc_zmb_pick", "004Y4P2B38wx02")
eq("shc_zmb_uri", "meizu-music://qqmusiclite?action=play_music&songmid=004Y4P2B38wx02")
# ⑨ 诊断卡 kind 常量（歌卡 song、剧卡 video）。
eq("kind_song", "song")
eq("kind_video", "video")
# ⑧ shc 空列表 → no-match。
eq("shc_miss_failwhy", "no-match")
eq("shc_miss_cands", "0")
print("V1344 FUNC mention-kind+shc OK")
V1344FUNC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1344 functional check failed"; exit 1; }
echo "v1344 functional assertions OK"
python3 - "$OUT" <<'V1344DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for frag in [b"mentionKindFor", b"showNameFromText",
             b"parseQqShc", b"qq-shc",
             b"RecoCard mention follow video"]:
    assert frag in dex, "v1344 dex must contain %r" % frag
print("V1344 DEX present=mention-kind+shc OK")
V1344DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1344 dex check failed"; exit 1; }
echo "v1344 dex assertions OK"
# v1345 source + dex assertions（卡片「放」统一跟小窗设置走，wei
# 2026-12-19 20:20 定「改成跟打开一样，跟小窗设置走」「全部统
# 一」；v1334 的「放传 false 不动」已撤）：
# (a) 面板 play 分支两处都传 miniwindow（直放深链＋兜底拉起），
#     且 mini 记进日志；
# (b) 打开分支仍传 miniwindow（回归）；
# (c) 面板上再无写死的 openIntent(..., false)；
# (d) App 侧补拉两处（MR recoAction play 分支）传 miniwindow；
# (e) NS 侧 launchRecoAppFg 走 MiniWindow.startActivity(..., miniwindow)，
#     仍保留 FLAG_ACTIVITY_NEW_TASK 与 fgLaunch 日志；
# (f) 待办行 / 借道体检条两处也传 miniwindow 并记日志；
# (g) dex 里新日志行在位。
python3 - <<'V1345SRC_EOF'
src = "/tmp/bb1373-src/com/chenan/flymebobo/"
bw = open(src + "BubbleWindow.java", encoding="utf-8").read()
mr = open(src + "MorningReceiver.java", encoding="utf-8").read()
ns = open(src + "NotificationService.java", encoding="utf-8").read()
mw = open(src + "MiniWindow.java", encoding="utf-8").read()
def method_body(s, sig):
    i = s.index(sig)
    j = s.index("{", i)
    d = 0
    k = j
    while k < len(s):
        if s[k] == "{": d += 1
        elif s[k] == "}":
            d -= 1
            if d == 0: break
        k += 1
    return s[i:k+1]
def flat(s):
    return " ".join(s.split())
# (c) 面板上再无写死的 openIntent(..., false)。
for bad in ["openIntent(it, false)", "openIntent(li, false)",
            "openIntent(i, false)"]:
    assert bad not in bw, "v1345 source: BubbleWindow must not hardcode fullscreen: " + bad
print("V1345 SRC absent=BubbleWindow:openIntent-false OK")
# (a) play 分支两处传 miniwindow 且记 mini。
# v1353: 调用改成现读的 mini 值＋目标包名
# （openIntent(it, mini, c.pkg)／(it, mini, p.pkg)／
# (li, mini, pkg)）——口径不变（放跟小窗设置走），
# 只是包名得由卡上传进来，Flyme 小窗路才走得通。
rc = method_body(bw, "private void recoCardAnswer(")
rcf = flat(rc)
assert '"play".equals(act)' in rc, "v1345 source: recoCardAnswer play branch must exist"
play = rcf[rcf.index('"play".equals(act)'):]
assert "FeatureFlags.miniwindowNow()" in play, "v1345 source: play branch must read mini fresh at tap time"
assert "openIntent(it, mini, c.pkg)" in play, "v1345 source: play card-direct must pass mini + pkg"
assert "openIntent(it, mini, p.pkg)" in play, "v1345 source: play deep-link must pass mini + pkg"
assert "openIntent(li, mini, pkg)" in play, "v1345 source: play fallback launch must pass mini + pkg"
assert '" mini=" + mini' in play, "v1345 source: play branch must log mini"
print("V1345 SRC present=play branch miniwindow OK")
# (b) 打开分支仍传 miniwindow（回归）。
# v1353: 同上，打开分支也传现读 mini＋包名。
od = method_body(bw, "private boolean recoOpenDirect(")
odf = flat(od)
assert "FeatureFlags.miniwindowNow()" in odf, "v1345 source: open branch must read mini fresh at tap time"
assert "openIntent(it, mini, c.pkg)" in odf, "v1345 source: open direct must still pass mini + pkg"
assert "openIntent(it, mini, p.pkg)" in odf, "v1345 source: open resolve must still pass mini + pkg"
assert "openIntent(li, mini, p.pkg)" in odf, "v1345 source: open fallback launch must still pass mini + pkg"
print("V1345 SRC present=open branch miniwindow OK")
# (f) 待办行 / 借道体检条。
todo = method_body(bw, "private void openTodoList()")
assert "openIntent(i, FeatureFlags.miniwindow)" in flat(todo), "v1345 source: todo row must pass miniwindow"
assert "Todo open list mini=" in todo, "v1345 source: todo row must log mini"
print("V1345 SRC present=todo row miniwindow OK")
bor = method_body(bw, "private void openBorrowHealthDetail()")
assert "openIntent(i, FeatureFlags.miniwindow)" in flat(bor), "v1345 source: borrow health bar must pass miniwindow"
assert "Borrow open health mini=" in bor, "v1345 source: borrow health bar must log mini"
print("V1345 SRC present=borrow health bar miniwindow OK")
# (d) App 侧补拉两处（play 分支，截到 open 分支为止）。
ra = method_body(mr, "private static void recoAction(")
raf = flat(ra)
pi = raf.index('"play".equals(act)')
oi = raf.index('"open".equals(act)', pi)
playmr = raf[pi:oi]
assert "openRecoPlan(ctx, p, c, FeatureFlags.miniwindow)" in playmr, "v1345 source: app-side play deep-link must pass miniwindow"
assert "launchAppPkg(ctx, pkg, FeatureFlags.miniwindow)" in playmr, "v1345 source: app-side play fallback launch must pass miniwindow"
assert '" via=app mini=" + FeatureFlags.miniwindow' in playmr, "v1345 source: app-side play must log mini"
print("V1345 SRC present=app-side play miniwindow OK")
# (e) NS 侧 launchRecoAppFg。
fg = method_body(ns, "private boolean launchRecoAppFg(")
assert "MiniWindow.startActivity(this, it, pkg," in fg, "v1345 source: fgLaunch must route via MiniWindow.startActivity"
assert "FeatureFlags.miniwindow" in fg, "v1345 source: fgLaunch must pass miniwindow"
assert "FLAG_ACTIVITY_NEW_TASK" in fg, "v1345 source: fgLaunch must keep NEW_TASK flag"
assert "RecoPlay fgLaunch pkg=" in fg, "v1345 source: fgLaunch must keep its log line"
assert "startActivity(it);" not in fg, "v1345 source: fgLaunch must not keep the bare startActivity"
print("V1345 SRC present=ns fgLaunch miniwindow OK")
# MiniWindow 头注释已更新（v1334 的「放不走这里」已撤）。
assert "v1345" in mw and "全部统一" in mw, "v1345 source: MiniWindow header must note the unification"
print("V1345 SRC present=MiniWindow header OK")
V1345SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1345 source check failed"; exit 1; }
echo "v1345 source assertions OK"
python3 - "$OUT" <<'V1345DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for good in ["RecoCard play deepLink mode=",
             "RecoPlay fgLaunch pkg=",
             "Todo open list mini=",
             "Borrow open health mini="]:
    assert good.encode("utf-8") in dex, "v1345 dex must contain: " + good
    print("V1345 DEX present=" + good + " OK")
V1345DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1345 dex check failed"; exit 1; }
echo "v1345 dex assertions OK"
# v1346 source + functional + dex assertions（卡自带直放链接＋
# 挑歌校验去副标题＋链接记忆测试真测直达＋测试卡优先露）：
# (a) 卡自带 directUri：字段＋序列化＋诊断卡写卡上＋管线
#     写队里同名卡＋真实推荐卡预填记忆里的直达链接；
# (b) 旧卡（没带链接）仍走 resolveOpen（回归）；
# (c) 挑歌校验：副标题 case 接受，4 类拒绝仍拒；
# (d) 直达测试挑记忆里有链接的店，没有就报没测成；
# (e) 新测试卡成面板 peek。
python3 - <<'V1346SRC_EOF'
import os
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    p = base + n
    assert os.path.isfile(p), "v1346 source: missing file " + n
    return open(p, encoding="utf-8").read()
def method_body(s, sig):
    i = s.index(sig)
    j = s.index("{", i)
    d = 0
    k = j
    while k < len(s):
        if s[k] == "{": d += 1
        elif s[k] == "}":
            d -= 1
            if d == 0: break
        k += 1
    return s[i:k+1]
def flat(s):
    return " ".join(s.split())
rc = read("RecoCard.java")
# (a1) Card carries directUri; serialized through cardJson/cardFrom.
assert "public String directUri" in rc, "v1346 source: Card must carry directUri"
assert 'o.put("directUri"' in rc, "v1346 source: cardJson must write directUri"
assert 'o.optString("directUri", "")' in rc, "v1346 source: cardFrom must read directUri"
assert "setDirectUri(" in rc, "v1346 source: setDirectUri must exist"
assert "RecoCard directUri set kind=" in rc, "v1346 source: setDirectUri must log"
assert "peekFromCards(" in rc, "v1346 source: peekFromCards must exist"
print("V1346 SRC present=RecoCard:directUri+peek OK")
# peek() delegates to peekFromCards.
pk = method_body(rc, "public static Card peek(Context ctx)")
assert "peekFromCards(" in pk, "v1346 source: peek must delegate to peekFromCards"
print("V1346 SRC present=RecoCard:peek-delegates OK")
ns = read("NotificationService.java")
# (a2) diagnostic card carries the composed URI.
fin = method_body(ns, "private void finishMediaPlayRecoCard(")
assert "c.directUri = uri;" in fin, "v1346 source: diag card must carry directUri"
print("V1346 SRC present=NS:diag-card-directUri OK")
# (a3) pipeline finish writes the URI onto queued cards.
assert "RecoCard.setDirectUri(ctx, kind, title, pkg, uri);" in ns, "v1346 source: compose must setDirectUri"
print("V1346 SRC present=NS:compose-setDirectUri OK")
# (a4) real reco cards pre-fill from remembered links.
moc = method_body(ns, "private RecoCard.Card maybeOfferRecoCard(")
assert "RecoCard.findLink(this, c.kind, c.name, c.pkg)" in moc, "v1346 source: maybeOffer must pre-fill from remembered link"
assert "c.directUri = rememberedUri;" in moc, "v1346 source: maybeOffer must write directUri"
print("V1346 SRC present=NS:maybeOffer-prefill OK")
bw = read("BubbleWindow.java")
# (a5) panel play branch fires card-direct first, miniwindow, logs.
ra = method_body(bw, "private void recoCardAnswer(")
raf = flat(ra)
assert '"play".equals(act)' in ra
play = raf[raf.index('"play".equals(act)'):]
assert "c.directUri" in play, "v1346 source: panel play must check card directUri"
assert "deepLink mode=card-direct" in play, "v1346 source: panel play must log card-direct"
# v1353: 调用改成现读 mini＋包名（同 v1345）。
assert "openIntent(it, mini, c.pkg)" in play, "v1346 source: panel play card-direct must pass mini + pkg"
print("V1346 SRC present=BW:play-card-direct OK")
# (a6) broadcast carries directUri to the NS side.
assert 'i.putExtra("directUri"' in bw, "v1346 source: broadcast must carry directUri"
print("V1346 SRC present=BW:broadcast-directUri OK")
# (a7) recoOpenDirect fires card-direct first.
od = method_body(bw, "private boolean recoOpenDirect(")
assert "c.directUri" in od, "v1346 source: recoOpenDirect must check card directUri"
assert "mode=card-direct" in od, "v1346 source: recoOpenDirect must log card-direct"
print("V1346 SRC present=BW:open-card-direct OK")
mr = read("MorningReceiver.java")
# (a8) NS reconstructs directUri from the broadcast.
assert 'c.directUri = intent.getStringExtra("directUri");' in mr, "v1346 source: recoAction must read directUri"
print("V1346 SRC present=MR:recoAction-reads-directUri OK")
# (a9) NS play branch fires card-direct first + resolveOpen diag log.
raf_mr = flat(method_body(mr, "private static void recoAction("))
pi = raf_mr.index('"play".equals(act)')
oi = raf_mr.index('"open".equals(act)', pi)
playmr = raf_mr[pi:oi]
assert "c.directUri" in playmr, "v1346 source: NS play must check card directUri"
assert "act=play deepLink mode=card-direct" in playmr, "v1346 source: NS play must log card-direct"
assert "act=play resolveOpen mode=" in playmr, "v1346 source: NS play must log resolveOpen diag"
assert "linkCount(ctx)" in playmr, "v1346 source: NS play resolveOpen diag must count links"
# (b) old chain still present (regression: cards without a URI).
assert "RecoCard.resolveOpen(ctx, c)" in playmr, "v1346 source: NS play must keep resolveOpen fallback"
assert "openRecoPlan(ctx, p, c, FeatureFlags.miniwindow)" in playmr, "v1346 source: NS play must keep resolveOpen fire"
print("V1346 SRC present=MR:play-card-direct+diag OK")
# (a10) NS open branch fires card-direct.
openmr = raf_mr[oi:]
assert "act=open mode=card-direct" in openmr, "v1346 source: NS open must log card-direct"
print("V1346 SRC present=MR:open-card-direct OK")
# (d) direct test picks a remembered shop link; reports when none.
rt = method_body(mr, "private static void recoTest(")
assert "RecoCard.allLinks(ctx)" in rt, "v1346 source: direct test must read remembered links"
assert '"shop".equals(' in rt, "v1346 source: direct test must pick a shop link"
assert "记忆里还没有可直达的店" in rt, "v1346 source: direct test must report when no link"
assert "RecoTest real-flow fired" in rt, "v1346 source: direct test must still fire real flow"
print("V1346 SRC present=MR:direct-test-remembered OK")
wl = read("WebIdLookup.java")
# (c) pick validation strips subtitles.
assert "stripSubtitle(" in wl, "v1346 source: stripSubtitle must exist"
pp = method_body(wl, "public static MediaPlay.MediaId parseMediaPick(")
cm = method_body(wl, "static boolean candidateMatches(")
assert "candidateMatches(hit, wantTitle," in pp, "v1346 source: pick must use the shared validation"
assert "stripSubtitle(c.title)" in cm, "v1346 source: shared validation must strip candidate subtitle"
assert "stripSubtitle(wantTitle)" in cm, "v1346 source: shared validation must strip wanted subtitle"
print("V1346 SRC present=WL:pick-subtitle OK")
V1346SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1346 source check failed"; exit 1; }
echo "v1346 source assertions OK"
mkdir -p /tmp/bb1373-mediatest
cat > /tmp/bb1373-mediatest/Test1346.java <<'V1346TEST_EOF'
import com.chenan.flymebobo.MediaPlay;
import com.chenan.flymebobo.RecoCard;
import com.chenan.flymebobo.WebIdLookup;
import java.util.ArrayList;
import java.util.List;

public class Test1346 {
    static List<WebIdLookup.Candidate> cands(WebIdLookup.Candidate... cs) {
        List<WebIdLookup.Candidate> out = new ArrayList<>();
        for (WebIdLookup.Candidate c : cs) out.add(c);
        return out;
    }

    static RecoCard.Card card(String id, String kind, String name) {
        RecoCard.Card c = new RecoCard.Card();
        c.id = id;
        c.kind = kind;
        c.name = name;
        return c;
    }

    public static void main(String[] a) {
        // (c1) 23:11 真机那次：候选标题带副标题，AI 回的 ID 是对的。
        List<WebIdLookup.Candidate> globe = cands(
                new WebIdLookup.Candidate("地球儀 - Spinning Globe", "米津玄師", "002bU7ju4SNQKn", "songmid"),
                new WebIdLookup.Candidate("地球儀", "米津玄師", "00XXXX00000000", "songmid"));
        MediaPlay.MediaId p1 = WebIdLookup.parseMediaPick(
                "{\"title\":\"地球儀 - Spinning Globe\",\"id\":\"002bU7ju4SNQKn\",\"idKind\":\"songmid\",\"singer\":\"米津玄師\"}",
                globe, "地球儀", "米津玄師");
        System.out.println("pick_subtitle=" + (p1 == null ? "" : p1.id));
        // (c2) 完全匹配照旧通过。
        List<WebIdLookup.Candidate> zmb = cands(
                new WebIdLookup.Candidate("怎么办我爱你", "本兮", "004Y4P2B38wx02", "songmid"),
                new WebIdLookup.Candidate("怎么办我爱你", "陈奕迅", "00DDDD00000000", "songmid"));
        MediaPlay.MediaId p2 = WebIdLookup.parseMediaPick(
                "{\"title\":\"怎么办我爱你\",\"id\":\"004Y4P2B38wx02\",\"idKind\":\"songmid\",\"singer\":\"本兮\"}",
                zmb, "怎么办我爱你", "本兮");
        System.out.println("pick_exact=" + (p2 == null ? "" : p2.id));
        // (c3) 同名不同歌手仍拒（ID 在候选里，但是别人的）。
        MediaPlay.MediaId p3 = WebIdLookup.parseMediaPick(
                "{\"title\":\"怎么办我爱你\",\"id\":\"00DDDD00000000\",\"idKind\":\"songmid\",\"singer\":\"陈奕迅\"}",
                zmb, "怎么办我爱你", "本兮");
        System.out.println("pick_wrongsinger=" + (p3 == null ? "" : p3.id));
        // (c4) 编造的 ID 仍拒（不在候选里）。
        MediaPlay.MediaId p4 = WebIdLookup.parseMediaPick(
                "{\"title\":\"怎么办我爱你\",\"id\":\"004Z8Ihr4Ri686\",\"idKind\":\"songmid\",\"singer\":\"本兮\"}",
                zmb, "怎么办我爱你", "本兮");
        System.out.println("pick_fabricated=" + (p4 == null ? "" : p4.id));
        // (c5) 核心歌名对不上仍拒。
        List<WebIdLookup.Candidate> sunny = cands(
                new WebIdLookup.Candidate("晴天", "周杰伦", "001L1lqm4UAdyo", "songmid"));
        MediaPlay.MediaId p5 = WebIdLookup.parseMediaPick(
                "{\"title\":\"晴天\",\"id\":\"001L1lqm4UAdyo\",\"idKind\":\"songmid\",\"singer\":\"周杰伦\"}",
                sunny, "夜曲", "周杰伦");
        System.out.println("pick_wrongtitle=" + (p5 == null ? "" : p5.id));
        // (c6) {} 仍拒。
        MediaPlay.MediaId p6 = WebIdLookup.parseMediaPick("{}", zmb, "怎么办我爱你", "本兮");
        System.out.println("pick_empty=" + (p6 == null ? "" : p6.id));
        // (c7) 副标题在想要的标题一边也行（候选主名、想要的标题带副标题）。
        MediaPlay.MediaId p7 = WebIdLookup.parseMediaPick(
                "{\"title\":\"地球儀\",\"id\":\"00XXXX00000000\",\"idKind\":\"songmid\",\"singer\":\"米津玄師\"}",
                globe, "地球儀 - Spinning Globe", "米津玄師");
        System.out.println("pick_subtitle_want=" + (p7 == null ? "" : p7.id));
        // (e) 测试卡优先露。
        List<RecoCard.Card> q1 = new ArrayList<>();
        q1.add(card("reco-mention-中国联通-1", "shop", "中国联通"));
        q1.add(card("reco-test-listen-2", "song", "怎么办我爱你"));
        System.out.println("peek_test_first=" + RecoCard.peekFromCards(q1).id);
        List<RecoCard.Card> q2 = new ArrayList<>();
        q2.add(card("reco-mention-中国联通-1", "shop", "中国联通"));
        q2.add(card("reco-ask-2", "shop", "老街砂锅米线"));
        System.out.println("peek_no_test=" + RecoCard.peekFromCards(q2).id);
        List<RecoCard.Card> q3 = new ArrayList<>();
        q3.add(card("reco-test-listen-1", "song", "退后"));
        q3.add(card("reco-test-listen-2", "song", "怎么办我爱你"));
        System.out.println("peek_newest_test=" + RecoCard.peekFromCards(q3).id);
        System.out.println("peek_empty=" + RecoCard.peekFromCards(new ArrayList<RecoCard.Card>()));
        System.out.println("prefix=" + RecoCard.TEST_ID_PREFIX);
    }
}
V1346TEST_EOF
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -cp "/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  -d /tmp/bb1373-mediatest /tmp/bb1373-mediatest/Test1346.java \
  || { echo "ASSERT FAIL: v1346 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  Test1346 > /tmp/bb1373-mediatest/out.txt \
  || { echo "ASSERT FAIL: v1346 harness run failed"; exit 1; }
python3 - /tmp/bb1373-mediatest/out.txt <<'V1346FUNC_EOF'
import sys
lines = {}
for ln in open(sys.argv[1], encoding="utf-8").read().splitlines():
    if "=" in ln:
        k, v = ln.split("=", 1)
        lines[k.strip()] = v.strip()
def eq(k, want):
    got = lines.get(k)
    assert got == want, "v1346 func: %s must be %r, got %r" % (k, want, got)
    print("V1346 FUNC %s=%s OK" % (k, got))
# (c) 副标题 case 接受（23:11 真机那次），完全匹配照旧。
eq("pick_subtitle", "002bU7ju4SNQKn")
eq("pick_exact", "004Y4P2B38wx02")
eq("pick_subtitle_want", "00XXXX00000000")
# (c) 四类拒绝仍拒。
eq("pick_wrongsinger", "")
eq("pick_fabricated", "")
eq("pick_wrongtitle", "")
eq("pick_empty", "")
# (e) 测试卡优先露（最新的一张测试卡；没有测试卡露队首；空队 null）。
eq("peek_test_first", "reco-test-listen-2")
eq("peek_no_test", "reco-mention-中国联通-1")
eq("peek_newest_test", "reco-test-listen-2")
eq("peek_empty", "null")
eq("prefix", "reco-test-")
print("V1346 FUNC pick-subtitle+peek OK")
V1346FUNC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1346 functional check failed"; exit 1; }
echo "v1346 functional assertions OK"
python3 - "$OUT" <<'V1346DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for good in ["mode=card-direct",
             "RecoCard directUri set",
             "act=play resolveOpen mode=",
             "记忆里还没有可直达的店",
             "directUri",
             "stripSubtitle"]:
    assert good.encode("utf-8") in dex, "v1346 dex must contain: " + good
    print("V1346 DEX present=" + good + " OK")
V1346DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1346 dex check failed"; exit 1; }
echo "v1346 dex assertions OK"
echo "v1347 source assertions"
python3 - <<'V1347SRC_EOF'
import os
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    p = base + n
    assert os.path.isfile(p), "v1347 source: missing file " + n
    return open(p, encoding="utf-8").read()
def method_body(s, sig):
    i = s.index(sig)
    j = s.index("{", i)
    d = 0
    k = j
    while k < len(s):
        if s[k] == "{": d += 1
        elif s[k] == "}":
            d -= 1
            if d == 0: break
        k += 1
    return s[i:k+1]
def flat(s):
    return " ".join(s.split())
mp = read("MediaPlay.java")
fmp = flat(mp)
# (b1) purge once: method + flag + log, both overloads.
assert "purgeMediaIdsOnce(Context ctx)" in mp, "v1347 source: purgeMediaIdsOnce(Context) must exist"
assert "purgeMediaIdsOnce( android.content.SharedPreferences prefs)" in fmp, "v1347 source: purgeMediaIdsOnce(prefs) must exist"
assert '"mediaids_purged_v1347"' in mp, "v1347 source: purge flag must exist"
assert "MediaPlay idcache purge v1347" in mp, "v1347 source: purge must log"
print("V1347 SRC present=MediaPlay:purge-once OK")
# (b2) arm / confirm / window / evict / extract / sameTitle.
assert "armPlayConfirm( String kind, String title, String pkg, String id, String idKind, String directUri)" in fmp, "v1347 source: armPlayConfirm must exist"
assert "checkPlayConfirm(Context ctx, String sessionPkg, String sessionTitle, String sessionTitle2, boolean playing)" in fmp, "v1347 source: checkPlayConfirm(Context) must exist"
assert "checkPlayConfirm( android.content.SharedPreferences prefs, String sessionPkg, String sessionTitle, String sessionTitle2, boolean playing," in fmp, "v1347 source: checkPlayConfirm(prefs) must exist"
assert "PLAY_CONFIRM_WINDOW_MS = 30000L" in fmp, "v1347 source: confirm window must be 30s"
assert "static boolean sameTitle(String a, String b)" in mp, "v1347 source: sameTitle must exist"
assert "static MediaId extractIdFromUri(String uri)" in mp, "v1347 source: extractIdFromUri must exist"
assert "evictCachedId( android.content.SharedPreferences prefs," in fmp, "v1347 source: evictCachedId(prefs) must exist"
assert "getCachedId( android.content.SharedPreferences prefs," in fmp, "v1347 source: getCachedId(prefs) must exist"
assert "MediaPlay id=proven" in mp, "v1347 source: confirm must log id=proven"
assert "MediaPlay id=evict" in mp, "v1347 source: evict must log"
assert "MediaPlay arm kind=" in mp, "v1347 source: arm must log"
assert "saveCachedId(prefs, armKind, armTitle, armPkg," in fmp, "v1347 source: only confirm path may saveCachedId"
assert "MediaPlay.saveCachedId" not in mp, "v1347 source: no MediaPlay.saveCachedId qualified call"
print("V1347 SRC present=MediaPlay:arm-confirm-evict OK")
ns = read("NotificationService.java")
# (b3) no pre-playback saveCachedId anywhere in NS (v1347: 挑完不再写缓存）。
assert "saveCachedId" not in ns, "v1347 source: NS must not call saveCachedId before playback"
print("V1347 SRC present=NS:no-preplayback-save OK")
# (b4) purge runs at both pipeline entries.
assert ns.count("MediaPlay.purgeMediaIdsOnce(ctx);") >= 2, "v1347 source: both pipelines must purge"
print("V1347 SRC present=NS:purge-both-pipelines OK")
# (b5) compose writes directId onto queued cards; finish arms before fire; reco finish sets directId.
assert "RecoCard.setDirectId(ctx, kind, title, pkg," in ns, "v1347 source: compose must setDirectId"
fin = method_body(ns, "private void finishMediaPlayPipeline(")
assert "MediaPlay.armPlayConfirm(kind, title, pkg," in fin, "v1347 source: finish must arm before fire"
print("V1347 SRC present=NS:setDirectId+arm OK")
frc = method_body(ns, "private void finishMediaPlayRecoCard(")
assert "c.directId = id;" in frc, "v1347 source: reco finish must set directId"
assert "c.directIdKind = midKind;" in frc, "v1347 source: reco finish must set directIdKind"
print("V1347 SRC present=NS:reco-finish-directId OK")
# (b6) lyric poll confirms playback (session title vs armed title).
lyr = method_body(ns, "private void refreshLyricFromActive()")
assert "MediaPlay.checkPlayConfirm(this, sessionPkg, title, notifTitle, playing);" in flat(lyr), "v1347 source: lyric poll must checkPlayConfirm"
print("V1347 SRC present=NS:lyric-confirm-hook OK")
rc = read("RecoCard.java")
# (b7) Card carries directId/directIdKind; serialized; setDirectId.
assert "public String directId" in rc, "v1347 source: Card must carry directId"
assert "public String directIdKind" in rc, "v1347 source: Card must carry directIdKind"
assert 'o.put("directId"' in rc, "v1347 source: cardJson must write directId"
assert 'o.optString("directId", "")' in rc, "v1347 source: cardFrom must read directId"
assert 'o.put("directIdKind"' in rc, "v1347 source: cardJson must write directIdKind"
assert 'o.optString("directIdKind", "")' in rc, "v1347 source: cardFrom must read directIdKind"
assert "public static void setDirectId(" in rc, "v1347 source: setDirectId must exist"
assert "RecoCard directId set kind=" in rc, "v1347 source: setDirectId must log"
print("V1347 SRC present=RecoCard:directId OK")
mr = read("MorningReceiver.java")
# (b8) NS-side card rebuild carries directId; all three fire paths arm.
assert 'getStringExtra("directId")' in mr, "v1347 source: MR must rebuild directId"
assert 'getStringExtra("directIdKind")' in mr, "v1347 source: MR must rebuild directIdKind"
assert mr.count("MediaPlay.armPlayConfirm(") >= 3, "v1347 source: MR must arm on play/open/openRecoPlan"
print("V1347 SRC present=MorningReceiver:rebuild+arm OK")
bw = read("BubbleWindow.java")
# (b9) panel broadcast carries directId extras.
assert 'i.putExtra("directId"' in bw, "v1347 source: BW must broadcast directId"
assert 'i.putExtra("directIdKind"' in bw, "v1347 source: BW must broadcast directIdKind"
print("V1347 SRC present=BubbleWindow:directId-extras OK")
asf = read("AutoSetup.java")
# (b10) version-change branch purges.
assert "MediaPlay.purgeMediaIdsOnce(app);" in asf, "v1347 source: AutoSetup must purge on version change"
print("V1347 SRC present=AutoSetup:purge-on-upgrade OK")
# (b11) generic (wei 2026-12-20 00:05: 直放是公开功能，
# 不只魅族能用）：清账＋证实整段只认 (kind, title, pkg)
# 三个参数，不写死任何一家平台包名。八家链接模板分支
# （extractIdFromUri 里的 scheme 判断）是通用模板表，
# 不是某一家特判。
v1347region = mp[mp.index("public static void purgeMediaIdsOnce(Context ctx)"):mp.index("private static synchronized void disarm()")]
for pkg in ["com.meizu.media.music", "com.tencent.qqmusic", "com.netease.cloudmusic", "com.kugou.android", "cn.kuwo.player", "cmccwm.mobilemusic", "com.apple.android.music", "com.luna.music"]:
    assert pkg not in v1347region, "v1347 source: purge/confirm must not hardcode pkg " + pkg
print("V1347 SRC present=MediaPlay:generic-no-hardcoded-pkg OK")
V1347SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1347 source check failed"; exit 1; }
echo "v1347 source assertions OK"
echo "v1347 functional assertions"
mkdir -p /tmp/bb1373-mediatest
cat > /tmp/bb1373-mediatest/Test1347.java <<'V1347TEST_EOF'
package com.chenan.flymebobo;

import android.content.SharedPreferences;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONObject;

public class Test1347 {
    static final String PKG = "com.meizu.media.music";
    static final String LEMON = "000akynZ2Rbro5";
    static final String POISON = "0039MnYb0qxYhV";
    static final String BANFA = "004Y4P2B38wx02";

    static SharedPreferences fakePrefs(final Map<String, Object> store) {
        return (SharedPreferences) Proxy.newProxyInstance(
                Test1347.class.getClassLoader(),
                new Class<?>[]{SharedPreferences.class},
                new InvocationHandler() {
                    public Object invoke(Object proxy, Method m,
                            Object[] a) throws Throwable {
                        String n = m.getName();
                        if (n.equals("getAll")) {
                            return new HashMap<String, Object>(store);
                        }
                        if (n.equals("getString")
                                || n.equals("getBoolean")
                                || n.equals("getInt")
                                || n.equals("getLong")
                                || n.equals("getFloat")
                                || n.equals("getStringSet")) {
                            Object v = store.get(a[0]);
                            return v == null ? a[1] : v;
                        }
                        if (n.equals("contains")) {
                            return store.containsKey(a[0]);
                        }
                        if (n.equals("edit")) {
                            return fakeEditor(store);
                        }
                        if (n.equals(
                                "registerOnSharedPreferenceChangeListener")
                                || n.equals(
                                "unregisterOnSharedPreferenceChangeListener")) {
                            return null;
                        }
                        throw new UnsupportedOperationException(n);
                    }
                });
    }

    static SharedPreferences.Editor fakeEditor(
            final Map<String, Object> store) {
        return (SharedPreferences.Editor) Proxy.newProxyInstance(
                Test1347.class.getClassLoader(),
                new Class<?>[]{SharedPreferences.Editor.class},
                new InvocationHandler() {
                    public Object invoke(Object proxy, Method m,
                            Object[] a) throws Throwable {
                        String n = m.getName();
                        if (n.equals("putString")
                                || n.equals("putBoolean")
                                || n.equals("putInt")
                                || n.equals("putLong")
                                || n.equals("putFloat")
                                || n.equals("putStringSet")) {
                            store.put((String) a[0], a[1]);
                            return proxy;
                        }
                        if (n.equals("remove")) {
                            store.remove(a[0]);
                            return proxy;
                        }
                        if (n.equals("clear")) {
                            store.clear();
                            return proxy;
                        }
                        if (n.equals("commit")) return Boolean.TRUE;
                        if (n.equals("apply")) return null;
                        throw new UnsupportedOperationException(n);
                    }
                });
    }

    static void seed(Map<String, Object> store, String kind,
            String title, String id, String idKind) {
        String key = kind + "|" + StyleReco.norm(title)
                + "|" + PKG;
        try {
            store.put(key, new JSONObject().put("id", id)
                    .put("idKind", idKind).put("ts", 1L).toString());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static String cached(SharedPreferences p, String kind,
            String title) {
        MediaPlay.MediaId m = MediaPlay.getCachedId(
                p, kind, title, PKG);
        return m == null ? "null" : m.id;
    }

    static String idOf(MediaPlay.MediaId m) {
        return m == null ? "null" : m.id + "/" + m.idKind;
    }

    public static void main(String[] a) throws Exception {
        // (b1) purge once: poison + correct + lastReco 全清，
        // 只剩 flag；再调一次是 no-op，新写的不动。
        Map<String, Object> s1 = new HashMap<String, Object>();
        seed(s1, "song", "Lemon", POISON, "songmid");
        seed(s1, "song", "怎么办我爱你", BANFA, "songmid");
        s1.put("lastReco|song|test", "x");
        SharedPreferences p1 = fakePrefs(s1);
        MediaPlay.purgeMediaIdsOnce(p1);
        System.out.println("purge_size_after="
                + p1.getAll().size());
        System.out.println("purge_flag="
                + p1.getBoolean("mediaids_purged_v1347", false));
        System.out.println("purge_lemon="
                + cached(p1, "song", "Lemon"));
        System.out.println("purge_banfa="
                + cached(p1, "song", "怎么办我爱你"));
        seed(s1, "song", "Lemon", LEMON, "songmid");
        MediaPlay.purgeMediaIdsOnce(p1);
        System.out.println("purge_second_lemon="
                + cached(p1, "song", "Lemon"));
        System.out.println("purge_second_size="
                + p1.getAll().size());
        // (b2) Lemon stub：shc 解析 → AI 挑 → 合成链接。
        String shc = "{\"data\":{\"song\":{\"list\":["
                + "{\"songmid\":\"" + LEMON
                + "\",\"songname\":\"Lemon\",\"singer\":"
                + "[{\"name\":\"米津玄師\"}]}]}}}";
        List<WebIdLookup.Candidate> cands =
                WebIdLookup.parseQqShc(shc);
        System.out.println("shc_cands=" + cands.size());
        System.out.println("shc_first_id="
                + (cands.isEmpty() ? "null" : cands.get(0).id));
        String pickJson = "{\"title\":\"Lemon\",\"id\":\""
                + LEMON
                + "\",\"idKind\":\"songmid\",\"singer\":\"米津玄師\"}";
        MediaPlay.MediaId picked = WebIdLookup.parseMediaPick(
                pickJson, cands, "Lemon", "米津玄師");
        System.out.println("pick_id="
                + (picked == null ? "null" : picked.id));
        String uri = MediaPlay.composeKnownUri(
                "meizu-music://qqmusiclite?action=play_music"
                        + "&songmid={id}", picked, "Lemon");
        System.out.println("compose_uri=" + uri);
        // (b3) 武装＋会话报同一首 → 缓存。
        Map<String, Object> s2 = new HashMap<String, Object>();
        SharedPreferences p2 = fakePrefs(s2);
        MediaPlay.armPlayConfirm("song", "Lemon", PKG,
                LEMON, "songmid", null);
        long t0 = System.currentTimeMillis();
        MediaPlay.checkPlayConfirm(p2, PKG, "Lemon", null,
                true, t0 + 5000);
        System.out.println("confirm_match="
                + cached(p2, "song", "Lemon"));
        System.out.println("confirm_armed_after="
                + MediaPlay.hasArm());
        // (b4) 先报别的标题 → 不缓存、仍武装；窗口内
        // 再报同一首 → 缓存（切歌过渡不丢证实）。
        Map<String, Object> s3 = new HashMap<String, Object>();
        SharedPreferences p3 = fakePrefs(s3);
        MediaPlay.armPlayConfirm("song", "Lemon", PKG,
                LEMON, "songmid", null);
        long t1 = System.currentTimeMillis();
        MediaPlay.checkPlayConfirm(p3, PKG, "晴天", null,
                true, t1 + 2000);
        System.out.println("mismatch_cached="
                + cached(p3, "song", "Lemon"));
        System.out.println("mismatch_armed="
                + MediaPlay.hasArm());
        MediaPlay.checkPlayConfirm(p3, PKG, "Lemon", null,
                true, t1 + 4000);
        System.out.println("transition_cached="
                + cached(p3, "song", "Lemon"));
        // (b5) 毒缓存＋播错＋窗口过 → 自清。
        Map<String, Object> s4 = new HashMap<String, Object>();
        seed(s4, "song", "Lemon", POISON, "songmid");
        SharedPreferences p4 = fakePrefs(s4);
        MediaPlay.armPlayConfirm("song", "Lemon", PKG,
                POISON, "songmid", null);
        long t2 = System.currentTimeMillis();
        MediaPlay.checkPlayConfirm(p4, PKG, "晴天", null,
                true, t2 + 2000);
        System.out.println("evict_before="
                + cached(p4, "song", "Lemon"));
        MediaPlay.checkPlayConfirm(p4, PKG, "晴天", null,
                true, t2 + 31000);
        System.out.println("evict_after="
                + cached(p4, "song", "Lemon"));
        System.out.println("evict_armed="
                + MediaPlay.hasArm());
        // (b6) 暂停不算播；没会话静默过期，对的缓存
        // 不清（用户切歌/没播都不是错）。
        Map<String, Object> s5 = new HashMap<String, Object>();
        seed(s5, "song", "Lemon", LEMON, "songmid");
        SharedPreferences p5 = fakePrefs(s5);
        MediaPlay.armPlayConfirm("song", "Lemon", PKG,
                LEMON, "songmid", null);
        long t3 = System.currentTimeMillis();
        MediaPlay.checkPlayConfirm(p5, PKG, "Lemon", null,
                false, t3 + 2000);
        System.out.println("paused_cached="
                + cached(p5, "song", "Lemon"));
        System.out.println("paused_armed="
                + MediaPlay.hasArm());
        MediaPlay.checkPlayConfirm(p5, PKG, null, null,
                true, t3 + 31000);
        System.out.println("expire_nosession_cached="
                + cached(p5, "song", "Lemon"));
        System.out.println("expire_nosession_armed="
                + MediaPlay.hasArm());
        // (b7) 会话标题带副标题也算同一首。
        Map<String, Object> s6 = new HashMap<String, Object>();
        SharedPreferences p6 = fakePrefs(s6);
        MediaPlay.armPlayConfirm("song", "地球儀", PKG,
                "002bU7ju4SNQKn", "songmid", null);
        long t4 = System.currentTimeMillis();
        MediaPlay.checkPlayConfirm(p6, PKG,
                "地球儀 - Spinning Globe", null, true,
                t4 + 3000);
        System.out.println("subtitle_cached="
                + cached(p6, "song", "地球儀"));
        // (b8) 别的 App 的会话不算（包名守卫）。
        Map<String, Object> s7 = new HashMap<String, Object>();
        SharedPreferences p7 = fakePrefs(s7);
        MediaPlay.armPlayConfirm("song", "Lemon", PKG,
                LEMON, "songmid", null);
        long t5 = System.currentTimeMillis();
        MediaPlay.checkPlayConfirm(p7, "com.tencent.qqmusic",
                "Lemon", null, true, t5 + 2000);
        System.out.println("wrongpkg_cached="
                + cached(p7, "song", "Lemon"));
        System.out.println("wrongpkg_armed="
                + MediaPlay.hasArm());
        // (b9) extractIdFromUri：八家已知模板取 ID 位。
        System.out.println("extract_meizu=" + idOf(
                MediaPlay.extractIdFromUri(
                        "meizu-music://qqmusiclite?action=play_music"
                                + "&songmid=004Y4P2B38wx02")));
        System.out.println("extract_meizu_songid=" + idOf(
                MediaPlay.extractIdFromUri(
                        "meizu-music://qqmusiclite?action=play_music"
                                + "&songid=102066449")));
        System.out.println("extract_meizu_search=" + idOf(
                MediaPlay.extractIdFromUri(
                        "meizu-music://search")));
        String qqJson = "{\"song\":[{\"type\":\"0\","
                + "\"songmid\":\"004Y4P2B38wx02\"}],"
                + "\"action\":\"play\"}";
        System.out.println("extract_qq=" + idOf(
                MediaPlay.extractIdFromUri(
                        "qqmusic://qq.com/media/playSonglist?p="
                                + URLEncoder.encode(qqJson, "UTF-8"))));
        System.out.println("extract_orpheus=" + idOf(
                MediaPlay.extractIdFromUri(
                        "orpheus://song/102066449")));
        System.out.println("extract_kugou=" + idOf(
                MediaPlay.extractIdFromUri(
                        "kugou://m.kugou.com/playsong?hash=ABCDEF123456"
                                + "&filename=Test")));
        System.out.println("extract_kwapp=" + idOf(
                MediaPlay.extractIdFromUri(
                        "kwapp://play?rid=123456")));
        System.out.println("extract_mgmusic=" + idOf(
                MediaPlay.extractIdFromUri(
                        "mgmusic://play?type=song&id=98765")));
        System.out.println("extract_apple=" + idOf(
                MediaPlay.extractIdFromUri(
                        "https://music.apple.com/cn/album/test/1234567890"
                                + "?i=1234567891&autoplay=true")));
        System.out.println("extract_luna=" + idOf(
                MediaPlay.extractIdFromUri(
                        "luna://luna.com/playing?track_id=abc123")));
        System.out.println("extract_bilibili=" + idOf(
                MediaPlay.extractIdFromUri(
                        "bilibili://video/BV1xx411c7mD")));
        System.out.println("extract_unknown=" + idOf(
                MediaPlay.extractIdFromUri(
                        "https://example.com/foo")));
        // (b10) sameTitle：去副标题＋归一。
        System.out.println("sametitle_sub="
                + MediaPlay.sameTitle("地球儀",
                        "地球儀 - Spinning Globe"));
        System.out.println("sametitle_eq="
                + MediaPlay.sameTitle("Lemon", "Lemon"));
        System.out.println("sametitle_no="
                + MediaPlay.sameTitle("Lemon", "晴天"));
        System.out.println("V1347 FUNC OK");
    }
}
V1347TEST_EOF
JSON_JAR="$HOME/workspace/tools/test-libs/json-20240303.jar"
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -cp "$JSON_JAR:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  -d /tmp/bb1373-mediatest /tmp/bb1373-mediatest/Test1347.java \
  || { echo "ASSERT FAIL: v1347 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest:$JSON_JAR:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  com.chenan.flymebobo.Test1347 > /tmp/bb1373-mediatest/out1347.txt \
  || { echo "ASSERT FAIL: v1347 harness run failed"; exit 1; }
python3 - /tmp/bb1373-mediatest/out1347.txt <<'V1347FUNC_EOF'
import sys
lines = {}
for ln in open(sys.argv[1], encoding="utf-8").read().splitlines():
    if "=" in ln:
        k, v = ln.split("=", 1)
        lines[k.strip()] = v.strip()
def eq(k, want):
    got = lines.get(k)
    assert got == want, "v1347 func: %s must be %r, got %r" % (k, want, got)
    print("V1347 FUNC %s=%s OK" % (k, got))
# (b1) purge once: poison + correct + lastReco 全清只剩 flag；再调 no-op。
eq("purge_size_after", "1")
eq("purge_flag", "true")
eq("purge_lemon", "null")
eq("purge_banfa", "null")
eq("purge_second_lemon", "000akynZ2Rbro5")
eq("purge_second_size", "2")
# (b2) Lemon stub: shc 解析 → AI 挑 → 合成链接（真 ID）。
eq("shc_cands", "1")
eq("shc_first_id", "000akynZ2Rbro5")
eq("pick_id", "000akynZ2Rbro5")
eq("compose_uri", "meizu-music://qqmusiclite?action=play_music&songmid=000akynZ2Rbro5")
# (b3) 武装＋会话报同一首 → 缓存；证实后解除武装。
eq("confirm_match", "000akynZ2Rbro5")
eq("confirm_armed_after", "false")
# (b4) 先报别的标题 → 不缓存、仍武装；窗口内再报同一首 → 缓存。
eq("mismatch_cached", "null")
eq("mismatch_armed", "true")
eq("transition_cached", "000akynZ2Rbro5")
# (b5) 毒缓存＋播错＋窗口过 → 自清。
eq("evict_before", "0039MnYb0qxYhV")
eq("evict_after", "null")
eq("evict_armed", "false")
# (b6) 暂停不算播；没会话静默过期，对的缓存不清。
eq("paused_cached", "000akynZ2Rbro5")
eq("paused_armed", "true")
eq("expire_nosession_cached", "000akynZ2Rbro5")
eq("expire_nosession_armed", "false")
# (b7) 会话标题带副标题也算同一首。
eq("subtitle_cached", "002bU7ju4SNQKn")
# (b8) 别的 App 的会话不算。
eq("wrongpkg_cached", "null")
eq("wrongpkg_armed", "true")
# (b9) extractIdFromUri：八家已知模板。
eq("extract_meizu", "004Y4P2B38wx02/songmid")
eq("extract_meizu_songid", "102066449/songid")
eq("extract_meizu_search", "null")
eq("extract_qq", "004Y4P2B38wx02/songmid")
eq("extract_orpheus", "102066449/songid")
eq("extract_kugou", "ABCDEF123456/FileHash")
eq("extract_kwapp", "123456/rid")
eq("extract_mgmusic", "98765/contentId")
eq("extract_apple", "1234567891/trackId")
eq("extract_luna", "abc123/track_id")
eq("extract_bilibili", "BV1xx411c7mD/bvid")
eq("extract_unknown", "null")
# (b10) sameTitle：去副标题＋归一。
eq("sametitle_sub", "true")
eq("sametitle_eq", "true")
eq("sametitle_no", "false")
print("V1347 FUNC purge+confirm+extract OK")
V1347FUNC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1347 functional check failed"; exit 1; }
echo "v1347 functional assertions OK"
python3 - "$OUT" <<'V1347DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for good in ["mediaids_purged_v1347",
             "MediaPlay idcache purge v1347",
             "MediaPlay arm kind=",
             "MediaPlay id=proven",
             "MediaPlay id=evict",
             "directId",
             "extractIdFromUri"]:
    assert good.encode("utf-8") in dex, "v1347 dex must contain: " + good
    print("V1347 DEX present=" + good + " OK")
V1347DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1347 dex check failed"; exit 1; }
echo "v1347 dex assertions OK"
echo "v1348 source assertions"
python3 - <<'V1348SRC_EOF'
import os
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    p = base + n
    assert os.path.isfile(p), "v1348 source: missing file " + n
    return open(p, encoding="utf-8").read()
def method_body(s, sig):
    i = s.index(sig)
    j = s.index("{", i)
    d = 0
    k = j
    while k < len(s):
        if s[k] == "{": d += 1
        elif s[k] == "}":
            d -= 1
            if d == 0: break
        k += 1
    return s[i:k+1]
def flat(s):
    return " ".join(s.split())
mp = read("MediaPlay.java")
fmp = flat(mp)
# (c1) 五家视频模板（反编译报告的真格式）＋第三 ID。
assert '"bilibili://video/{id}"' in mp, "v1348 source: bili template must exist"
assert '"iqiyi://mobile/player?tvid={id}&aid={id2}&cid={id3}"' in mp, "v1348 source: iqiyi template must exist"
assert '"txvideo://v.qq.com/VideoDetailActivity?isAutoPlay=1&cid={id}&vid={id2}"' in mp, "v1348 source: qqlive template must exist"
assert '"youku://play?vid={id}"' in mp, "v1348 source: youku template must exist"
assert '"imgotv://player?videoId={id}"' in mp, "v1348 source: mango template must exist"
assert "public String id3" in mp, "v1348 source: MediaId must carry id3"
assert "public String idKind3" in mp, "v1348 source: MediaId must carry idKind3"
assert "String id3Kind" in mp, "v1348 source: KnownTpl must carry id3Kind"
print("V1348 SRC present=MediaPlay:video-templates OK")
# (c2) 模板里没有「第 N 集」参数——选集拿那一集自己
# 的 ID（四家反编译报告的共性）。
for line in mp.splitlines():
    if any(u in line for u in ["bilibili://video/{id}",
            "iqiyi://mobile/player", "txvideo://v.qq.com",
            "youku://play?vid", "imgotv://player?videoId"]):
        assert "episode" not in line.lower(), "v1348 source: template must not carry episode param: " + line
        assert "ep=" not in line and "epNum" not in line, "v1348 source: template must not carry ep param: " + line
print("V1348 SRC present=MediaPlay:no-episode-param OK")
# (c3) 链接里反提四家＋哔哩哔哩；通用第二/第三 ID 拼
# 装；优酷 vid 尾部 = 只当填充认。
assert 'low.startsWith("iqiyi://mobile/player")' in mp, "v1348 source: extract iqiyi must exist"
assert 'low.startsWith(' in mp and '"txvideo://v.qq.com/videodetailactivity"' in mp, "v1348 source: extract qqlive must exist"
assert 'low.startsWith("youku://play")' in mp, "v1348 source: extract youku must exist"
assert 'low.startsWith("imgotv://player")' in mp, "v1348 source: extract mango must exist"
assert 'tpl.contains("{id2}")' in mp, "v1348 source: compose must handle {id2}"
assert 'tpl.contains("{id3}")' in mp, "v1348 source: compose must handle {id3}"
assert "s.charAt(end - 1) == '='" in mp, "v1348 source: isPlausibleId must allow trailing = padding"
assert "1–3 位纯数字" in mp, "v1348 source: isPlausibleId must allow short numeric ids (iqiyi cid)"
print("V1348 SRC present=MediaPlay:extract-compose-plausible OK")
# (c4) 武装整套 ID 版；证实写缓存带第三 ID；v1347
# 的清账旗原样，不重清。
assert "armPlayConfirm( String kind, String title, String pkg, MediaId mid, String directUri)" in fmp, "v1348 source: armPlayConfirm(MediaId) must exist"
assert '"mediaids_purged_v1348"' not in mp, "v1348 source: must not re-purge"
assert '"mediaids_purged_v1347"' in mp, "v1348 source: v1347 purge flag must stay"
print("V1348 SRC present=MediaPlay:arm-full-id-no-repurge OK")
wl = read("WebIdLookup.java")
# (c5) 查 ID：爱奇艺＋优酷有路，腾讯/芒果不支持；
# 候选带第三 ID；pick 回传第三 ID。
assert '"com.qiyi.video"' in wl, "v1348 source: PKG_IQIYI must exist"
assert '"com.tencent.qqlive"' in wl, "v1348 source: PKG_QQLIVE must exist"
assert '"com.youku.phone"' in wl, "v1348 source: PKG_YOUKU must exist"
assert '"com.hunantv.imgo.activity"' in wl, "v1348 source: PKG_MANGO must exist"
sup = method_body(wl, "public static boolean supported(")
assert "PKG_IQIYI" in sup and "PKG_YOUKU" in sup, "v1348 source: supported video must include iqiyi+youku"
assert "PKG_QQLIVE" not in sup and "PKG_MANGO" not in sup, "v1348 source: supported video must exclude qqlive+mango"
assert "static List<Candidate> parseIqiyi(" in wl, "v1348 source: parseIqiyi must exist"
assert "static List<Candidate> parseYouku(" in wl, "v1348 source: parseYouku must exist"
assert '"https://so.iqiyi.com/so/q_"' in wl, "v1348 source: iqiyi search url must exist"
assert '"https://search.youku.com/api/search?keyword="' in wl, "v1348 source: youku search url must exist"
assert '"优酷".equals(source)' in wl, "v1348 source: youku parser must filter sourceName"
assert "public String id3" in wl, "v1348 source: Candidate must carry id3"
assert "out.id3 = hit.id3;" in wl, "v1348 source: parseMediaPick must pass id3 through"
print("V1348 SRC present=WebIdLookup:video-lookup OK")
rc = read("RecoCard.java")
# (c6) 搜剧深链改成核实过的格式，旧错链全撤；五家
# 视频 App 显示名（Reco 提示词里不再露包名）。
assert '"iqiyi://mobile/search"' in rc, "v1348 source: iqiyi search link must exist"
assert '"txvideo://v.qq.com/SearchPagerActivity"' in rc, "v1348 source: qqlive search link must exist"
assert '"youku://soku/searchresult?keyword="' in rc, "v1348 source: youku search link must exist"
assert '"imgotv://search?keyword="' in rc, "v1348 source: mango search link must exist"
assert '"iqiyi://search?keyword="' not in rc, "v1348 source: stale iqiyi search link must be gone"
assert '"tenvideo://search?keyword="' not in rc, "v1348 source: stale qqlive search link must be gone"
assert '"youku://search?keyword="' not in rc, "v1348 source: stale youku search link must be gone"
for name in ["哔哩哔哩", "爱奇艺", "腾讯视频", "优酷", "芒果TV"]:
    assert '"' + name + '"' in rc, "v1348 source: display name must exist: " + name
print("V1348 SRC present=RecoCard:search-links+names OK")
ma = read("MainActivity.java")
# (c7) 诊断页视频直放分平台四行。
for kind in ["videoplay_iqiyi", "videoplay_qqlive",
        "videoplay_youku", "videoplay_mango"]:
    assert '"' + kind + '"' in ma, "v1348 source: diag row must exist: " + kind
    assert '"recotest_' + kind + '"' in ma, "v1348 source: diag testTag must exist: " + kind
print("V1348 SRC present=MainActivity:diag-rows OK")
mr = read("MorningReceiver.java")
# (c8) 分平台分发：先验装没装，装了托 NS。
assert "private static void recoDirectPlayTestPkg(" in mr, "v1348 source: recoDirectPlayTestPkg must exist"
assert "getLaunchIntentForPackage(pkg)" in mr, "v1348 source: per-platform test must check installed"
for kind in ["videoplay_iqiyi", "videoplay_qqlive",
        "videoplay_youku", "videoplay_mango"]:
    assert '"' + kind + '"' in mr, "v1348 source: MR must dispatch: " + kind
print("V1348 SRC present=MorningReceiver:per-platform-dispatch OK")
ns = read("NotificationService.java")
# (c9) 查 ID 不支持的平台诊断卡照样上（点卡进 App
# 搜），不是「没测成」；老管线（真实推荐卡已在面板
# 上，点卡自带搜索回落）保持原样。
assert "private void finishMediaPlayRecoSearchCard(" in ns, "v1348 source: finishMediaPlayRecoSearchCard must exist"
reco = method_body(ns, "private void runMediaPlayRecoPipeline(")
assert "collectVerifiedRecos(" in reco, "v1348 source: reco pipeline must resolve the id through the collect helper"
collect = method_body(ns, "private VerifiedBatch collectVerifiedRecos(")
assert "lookupRecoId(" in collect, "v1348 source: collect helper must resolve the id through the lookup helper"
lookup = method_body(ns, "private RecoIdRes lookupRecoId(")
assert "finishMediaPlayRecoSearchCard(" in reco, "v1348 source: reco pipeline must use search card on unsupported (terminal fallback)"
assert "没测成：这个平台暂不支持" not in reco, "v1348 source: reco pipeline must not fail on unsupported"
assert "没测成：这个平台暂不支持" not in lookup, "v1348 source: lookup must not fail on unsupported"
old = method_body(ns, "private void runMediaPlayPipeline(")
assert "没测成：这个平台暂不支持" in old, "v1348 source: old pipeline keeps unsupported report"
assert "MediaPlay.armPlayConfirm(kind, title, pkg, mid, uri)" in flat(ns), "v1348 source: finish must arm with full mid"
print("V1348 SRC present=NS:search-card-fallback OK")
V1348SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1348 source check failed"; exit 1; }
echo "v1348 source assertions OK"
echo "v1349 source assertions"
python3 - <<'V1349SRC_EOF'
import os
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    p = base + n
    assert os.path.isfile(p), "v1349 source: missing file " + n
    return open(p, encoding="utf-8").read()
def method_body(s, sig):
    i = s.index(sig)
    j = s.index("{", i)
    d = 0
    k = j
    while k < len(s):
        if s[k] == "{": d += 1
        elif s[k] == "}":
            d -= 1
            if d == 0: break
        k += 1
    return s[i:k+1]
def flat(s):
    return " ".join(s.split())
mp = read("MediaPlay.java")
wl = read("WebIdLookup.java")
ns = read("NotificationService.java")
rd = read("RootAppDb.java")
rc = read("RecoCard.java")
frd = flat(rd)
# (f1) extractIdFromUrl + compose query-pair drop + 待办。
assert "public static MediaId extractIdFromUrl(" in mp, "v1349 source: extractIdFromUrl must exist"
assert "isTencentCid" in mp, "v1349 source: isTencentCid must exist"
assert "static String dropQueryPair(" in mp, "v1349 source: dropQueryPair must exist"
assert '"mediaids_purged_v1349"' not in mp, "v1349 source: must not re-purge"
assert "noteLinkNeed(" in mp and "takeLinkNeed(" in mp, "v1349 source: link-need must exist"
assert '"flymebobo_linkneed"' in mp, "v1349 source: link-need prefs must be separate"
print("V1349 SRC present=MediaPlay:extract-linkneed-compose OK")
# (f2) DDG 路＋AI 回包地址回落（Bing 不接线）。
assert "public static LookupResult searchLink(" in wl, "v1349 source: searchLink must exist"
assert "static List<Candidate> parseDdg(" in wl, "v1349 source: parseDdg must exist"
assert '"https://html.duckduckgo.com/html/?q="' in wl, "v1349 source: ddg url must exist"
assert "public static String pkgForCoverUrl(" in wl, "v1349 source: pkgForCoverUrl must exist"
assert "MediaPlay.extractIdFromUrl(url)" in flat(wl), "v1349 source: parseMediaPick must try url fallback"
assert "bing.com" not in wl, "v1349 source: bing must not be wired"
print("V1349 SRC present=WebIdLookup:ddg-urlfallback OK")
# (f3) 框架抓取＋learnFromRealLinks 的待办对账。
assert "MediaPlay.takeLinkNeed(ctx, pkg2)" in frd, "v1349 source: capture must consume link need"
assert "MediaPlay.extractIdFromUrl(clean)" in frd, "v1349 source: capture must extract from cover url"
assert "MediaPlay.extractIdFromUrl(url)" in frd, "v1349 source: learnFromRealLinks must re-associate cover urls"
print("V1349 SRC present=RootAppDb:link-assoc OK")
# (f4) 分享认视频五家＋搜索回落行（魅族/咪咕）。
assert '"com.tencent.qqlive"' in rc, "v1349 source: pkgForUrl must know qqlive"
assert '"com.hunantv.imgo.activity"' in rc, "v1349 source: pkgForUrl must know mango"
assert '"meizu-music://search"' in rc, "v1349 source: searchUriFor must have meizu row"
assert '"mgmusic://search-action?search_word="' in rc, "v1349 source: searchUriFor must have migu row"
print("V1349 SRC present=RecoCard:share-searchrows OK")
# (f5) 管线接线＋02:30 回落（搜卡，不到无卡/错播）。
assert "tryMediaPlayLinkRoute(" in ns, "v1349 source: tryMediaPlayLinkRoute must exist"
assert "pickMediaIdFromCandidates(" in ns, "v1349 source: pick helper must exist"
reco = method_body(ns, "private void runMediaPlayRecoPipeline(")
assert "collectVerifiedRecos(" in reco, "v1349 source: reco pipeline must resolve the id through the collect helper"
lookup = method_body(ns, "private RecoIdRes lookupRecoId(")
assert "tryMediaPlayLinkRoute(" in lookup, "v1349 source: reco pipeline must try link route"
assert "finishMediaPlayRecoSearchCard(" in reco, "v1349 source: reco pipeline must fall back to search card (terminal)"
assert "没测成：平台没搜到这首" not in reco, "v1349 source: reco pipeline must not fail on no-match"
assert "没测成：平台搜索失败" not in reco, "v1349 source: reco pipeline must not fail on search error"
old = method_body(ns, "private void runMediaPlayPipeline(")
assert "tryMediaPlayLinkRoute(" in old, "v1349 source: old pipeline must try link route"
assert "noteLinkNeed(ctx, kind," in flat(old), "v1349 source: old pipeline must note link need on miss"
fin = method_body(ns, "private void finishMediaPlayRecoCard(")
assert "finishMediaPlayRecoSearchCard(" in fin, "v1349 source: compose failure must fall back to search card"
assert "linkFailNote(" in ns, "v1349 source: linkFailNote must exist"
print("V1349 SRC present=NS:link-route-search-fallback OK")
V1349SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1349 source check failed"; exit 1; }
echo "v1349 source assertions OK"
echo "v1351 source assertions"
python3 - <<'V1351SRC_EOF'
import os
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    p = base + n
    assert os.path.isfile(p), "v1351 source: missing file " + n
    return open(p, encoding="utf-8").read()
def method_body(s, sig):
    i = s.index(sig)
    j = s.index("{", i)
    d = 0
    k = j
    while k < len(s):
        if s[k] == "{":
            d += 1
        elif s[k] == "}":
            d -= 1
            if d == 0:
                break
        k += 1
    return s[i:k + 1]
def flat(s):
    return s.replace("\n", " ")
mp = read("MediaPlay.java")
# (f1) 批量推荐：Reco 带 spares＋media；parseMediaReco 认
# "spares" 数组与 "media"；去重、只留前 5 条；缺了不
# 影响主推。
assert "public List<Reco> spares" in mp, "v1351 source: Reco must carry spares"
assert "public String media" in mp, "v1351 source: Reco must carry media"
assert "SPARE_COUNT = 5" in mp, "v1351 source: SPARE_COUNT must be 5"
assert "parseRecoSpares(s, title)" in mp, "v1351 source: parseMediaReco must parse spares"
assert 'jsonStringField(s, "media")' in mp, "v1351 source: parseMediaReco must parse media"
assert "parseRecoSpares(String s," in mp, "v1351 source: parseRecoSpares must exist"
assert "matchPair(s, bi, ']')" in mp, "v1351 source: spares parse must match brackets"
assert "out.size() < SPARE_COUNT" in mp, "v1351 source: spares must cap at 5"
assert "sameSpareTitle(t, mainTitle)" in mp, "v1351 source: spares must dedupe vs main title"
print("V1351 SRC present=MediaPlay:batch-reco OK")
# (f2) 备选队列编解码＋取下一首＋没得换时的话。
assert "public static String encodeSpares(" in mp, "v1351 source: encodeSpares must exist"
assert "public static SpareBatch decodeSpares(" in mp, "v1351 source: decodeSpares must exist"
assert "public static SpareTake takeSpare(" in mp, "v1351 source: takeSpare must exist"
assert "public static String noMoreMessage(" in mp, "v1351 source: noMoreMessage must exist"
assert "今天同风格的新歌就这一首了" in mp, "v1351 source: song no-more message must exist"
assert "今天同风格的新剧就这一部了" in mp, "v1351 source: drama no-more message must exist"
assert "今天同风格的新电影就这一部了" in mp, "v1351 source: movie no-more message must exist"
print("V1351 SRC present=MediaPlay:spare-queue OK")
# (f3) 提示词要主推之外再多备 5 首/5 部；歌的备选带
# singer，视频的备选只有 title；视频再带 media。
assert "再多备 5 首同风格" in mp, "v1351 source: song prompt must ask for 5 spares"
assert "再多备 5 部同风格" in mp, "v1351 source: video prompt must ask for 5 spares"
assert '"media"' in mp, "v1351 source: video prompt must ask for media"
assert "SPARE_COUNT; i++)" in mp, "v1351 source: recoExampleJson must loop SPARE_COUNT"
ap = read("AiPrompts.java")
assert "再多备 5 首/5 部" in ap, "v1351 source: MEDIA_RECOMMEND_DEFAULT must ask for spares"
assert "不用给 ID" in ap, "v1351 source: MEDIA_RECOMMEND_DEFAULT must still say 不用给 ID"
print("V1351 SRC present=prompt:batch-5 OK")
# (f4) 卡带备选：RecoCard.Card.spares 进卡 JSON；面板
# 广播带 spares 给 MR。
rc = read("RecoCard.java")
assert "public String spares" in rc, "v1351 source: Card must carry spares"
assert 'o.put("spares"' in rc, "v1351 source: cardJson must persist spares"
assert 'o.optString("spares", "")' in rc, "v1351 source: cardFrom must read spares"
bw = read("BubbleWindow.java")
assert 'i.putExtra("spares"' in bw, "v1351 source: recoCardAnswer must forward spares"
print("V1351 SRC present=RecoCard:card-spares OK")
# (f5) 换一首/换一部：备选里有先取备选（带剩下的备
# 选、备选的歌手当查 ID 锚点）；备选走完发补批；
# nextPick 不再走这条路；卡永不静默消失（不许再有
# act=next none）。
mr = read("MorningReceiver.java")
assert "MediaPlay.takeSpare(c.spares)" in mr, "v1351 source: next must take from spares"
assert "sendMediaRecoRefill(ctx, c)" in mr, "v1351 source: next must refill when spares run out"
assert "act=next spare=" in mr, "v1351 source: next must log spare picks"
assert "act=next refill" in mr, "v1351 source: next must log refills"
assert "nextPick(ctx," not in mr, "v1351 source: next must not use nextPick any more"
assert "act=next none" not in mr, "v1351 source: next must never silently dismiss the card"
assert "private static void sendMediaRecoRefill(" in mr, "v1351 source: sendMediaRecoRefill must exist"
assert 'ask.putExtra("refillId", c.id)' in mr, "v1351 source: refill must carry old card id"
assert 'ask.putExtra("refillExclude"' in mr, "v1351 source: refill must carry exclude titles"
print("V1351 SRC present=MR:next-spares-refill OK")
# (f6) 补批：NS 接 refill，风格以老卡那格为准；新一
# 批到了上普通推荐卡；AI 没新的老卡带话留回来；还
# 没问 AI 就拦住了老卡原样留回；诊断卡也带 style＋
# spares。
ns = read("NotificationService.java")
assert "private static final class Refill" in ns, "v1351 source: Refill must exist"
assert 'intent.getStringExtra("refillId")' in ns, "v1351 source: handleMediaRecoAsk must read refill"
assert "requestMediaPlayReco(kind, pkg, testTag," in ns, "v1351 source: reco ask must pass refill"
assert "rc.topStyle = refill.style" in ns, "v1351 source: refill must anchor on old card style"
assert "refillExclude(ctx, kind, refill)" in ns, "v1351 source: refill must merge exclude titles"
assert "reofferRefillNoMore(ctx, refill, kind)" in ns, "v1351 source: refill must keep card with message on AI miss"
assert "reofferRefillUnchanged(refill, kind)" in ns, "v1351 source: refill must keep card unchanged on early block"
assert "MediaPlay.noMoreMessage(kind," in ns, "v1351 source: refill nomore must use noMoreMessage"
fin = method_body(ns, "private void finishMediaPlayRecoCard(")
assert "sparesEncoded" in fin, "v1351 source: finishMediaPlayRecoCard must carry spares"
assert "refill != null" in fin, "v1351 source: finishMediaPlayRecoCard must branch on refill"
assert '"reco-" + c.scene' in fin, "v1351 source: refill card must be a normal reco card"
assert "c.style = style" in fin or "c.style = refill.style" in fin, "v1351 source: reco card must carry style"
assert "c.spares = sparesEncoded" in fin, "v1351 source: reco card must carry spares"
reco = method_body(ns, "private void runMediaPlayRecoPipeline(")
assert "MediaPlay.encodeSpares(reco.spares," in reco, "v1351 source: reco pipeline must attach spares to card"
assert "MediaPlay.decodeSpares(" in fin, "v1351 source: reco finish must log spare count"
print("V1351 SRC present=NS:refill OK")
V1351SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1351 source check failed"; exit 1; }
echo "v1351 source assertions OK"
# v1351 fixes source assertions（三修：平台不再认非
# 音乐 App＋诊断/补批不再空手问 AI＋换卡不再先撤）——
# 编之前先断言改动在位：
# ① Fix 1：写入口门控（NS 媒体会话那处只记表里包
#    名）；pickMusicPkg 的 want/last 只认表里包名、
#    毒值清掉（readLastMusicPkg）；NS 另三处读账点同
#    守卫（handleMusicControl／听歌卡／mentionMusicPkg）；
#    videoAppPkg 固定五家显示名精确匹配。
# ② Fix 2：诊断兜底风格（MR 常量＋sendMediaRecoAsk
#    带 fallbackStyle＋NS 读 extra＋管线兜底＋锚点行
#    anchorLineFor＋提示词不写「占 0%」）；归纳门槛
#    不动；「老卡已撤」旧注释全无。
# ③ Fix 3：recoAction 顶上统一先撤已无，各分支撤
#    卡在位（备选先上新卡再撤老卡、补批不撤）；面板
#    recoCardAnswer 只对非 next 抑制；补批新卡到了撤
#    老卡（直放卡与搜索卡两路）；offer 同 id 去重。
echo "v1351 fixes source assertions"
python3 - <<'V1351FIXSRC_EOF'
src = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(src + n, encoding="utf-8").read()
def method_body(s, sig):
    i = s.index(sig)
    d = 0
    j = i
    while j < len(s):
        if s[j] == "{":
            d += 1
        elif s[j] == "}":
            d -= 1
            if d == 0:
                return s[i:j + 1]
        j += 1
    raise AssertionError("method body not found: " + sig)
rc = read("RecoCard.java")
ns = read("NotificationService.java")
mr = read("MorningReceiver.java")
bw = read("BubbleWindow.java")
mp = read("MediaPlay.java")
# (f1) writer gate: NS media-session write is gated on the table.
assert "RecoCard.isKnownMusicPkg(" in ns, "v1351 fix1: NS writer must gate on isKnownMusicPkg"
# Only the writer still holds the key literal — the 3 readers go
# through the validated helper (see the count assert below).
assert ns.count('"lastMusicPkg"') == 1, "v1351 fix1: only the gated writer may hold the key literal"
# (f1) reader: pickMusicPkg gates want/last; stale value cleared.
assert "isKnownMusicPkg(want)" in rc, "v1351 fix1: pickMusicPkg must gate want on the table"
assert "readLastMusicPkg(ctx)" in rc, "v1351 fix1: pickMusicPkg must use the validated read"
assert "public static String readLastMusicPkg(Context ctx)" in rc, "v1351 fix1: readLastMusicPkg must exist"
assert 'p.edit().remove("lastMusicPkg")' in rc, "v1351 fix1: stale non-music value must be cleared"
assert "RecoCard lastMusicPkg stale clear" in rc, "v1351 fix1: stale clear must be logged"
# (f1) the other three readers use the validated read.
assert "RecoCard.readLastMusicPkg(this)" in ns, "v1351 fix1: NS readers must use the validated read"
assert ns.count("RecoCard.readLastMusicPkg(this)") == 3, "v1351 fix1: exactly the 3 NS readers must use it"
assert "mentionMusicPkg" in ns, "v1351 fix1: mentionMusicPkg must stay"
# (f1) videoAppPkg: fixed five labels, exact match (no contains).
i_v = ns.index("RecoCard.videoAppPkg")
vbody = ns[i_v:i_v + 200]
assert "videoAppPkg" in ns, "v1351 fix1: videoAppPkg call must stay"
for w in ['"哔哩哔哩"', '"爱奇艺"', '"腾讯视频"', '"优酷"', '"芒果TV"']:
    assert w in rc, "v1351 fix1: videoAppPkg must match label: " + w
print("V1351 FIX SRC present=fix1:music-pkg-gate OK")
# (f2) diagnostic fallback style, sender side.
assert 'DIAG_VIDEO_STYLE' in mr, "v1351 fix2: DIAG_VIDEO_STYLE must exist"
assert 'DIAG_VIDEO_STYLE =\n        "悬疑犯罪"' in mr, "v1351 fix2: fallback must be the drama-test style value"
assert 'style = DIAG_VIDEO_STYLE;' in mr, "v1351 fix2: drama reco test must use the shared constant"
assert 'sendMediaRecoAsk(ctx, kind, pkg, testTag, null);' in mr, "v1351 fix2: 3-arg ask must delegate with null fallback"
assert 'ask.putExtra("fallbackStyle", fallbackStyle);' in mr, "v1351 fix2: ask must carry fallbackStyle"
assert mr.count("DIAG_VIDEO_STYLE, DIAG_VIDEO_ANCHOR);") == 2, "v1351 fix2: song+video diagnostics must pass the fallback (video rows); v1352: video rows also pass the anchor"
# (f2) NS side: read extra, thread through, apply + anchor.
assert 'intent.getStringExtra("fallbackStyle")' in ns, "v1351 fix2: handleMediaRecoAsk must read fallbackStyle"
assert "requestMediaPlayReco(kind, pkg, testTag," in ns, "v1351 fix2: ask must pass the reco call through"
assert "refill, fallbackStyle == null" in ns, "v1351 fix2: ask must pass fallbackStyle through"
assert "final String fallbackStyle" in ns, "v1351 fix2: 5-arg reco must take fallbackStyle"
assert "rc.topStyle = fallbackStyle;" in ns, "v1351 fix2: pipeline must anchor on the fallback style"
assert "MediaPlay reco fallback style=" in ns, "v1351 fix2: fallback must be logged"
assert "anchorLineFor(" in ns, "v1351 fix2: pipeline must build the card-title anchor"
assert "rc.anchorLine = MediaPlay.anchorLineFor(" in ns, "v1351 fix2: anchor must land on rc"
# (f2) prompt: anchor rendered; no "占 0%" when share is 0.
assert "public String anchorLine" in mp, "v1351 fix2: RecoCtx must carry anchorLine"
assert "public static String anchorLineFor(String kind," in mp, "v1351 fix2: anchorLineFor must exist"
assert "rc.anchorLine" in mp, "v1351 fix2: prompt must render the anchor line"
assert "if (rc.topShare > 0) {" in mp, "v1351 fix2: prompt must skip the share when it is 0"
# (f2) induction threshold untouched: noground gate + 20-title rule stay.
assert "MediaPlay reco=noground " in ns, "v1351 fix2: noground must stay for genuine no-data"
assert "if (!rc.concluded && rc.titles.isEmpty()) {" in ns, "v1351 fix2: noground gate must stay as-is"
# (f2) stale "老卡已撤" comments gone everywhere.
for f, t in [("MorningReceiver.java", mr), ("NotificationService.java", ns)]:
    assert "老卡已撤" not in t, "v1351 fix2: stale comment must be gone from " + f
print("V1351 FIX SRC present=fix2:fallback-anchor OK")
# (f3) recoAction: no top remove; per-branch removes.
ra = method_body(mr, "private static void recoAction(Context ctx,")
assert "RecoCard.remove(ctx, c.id);" in ra, "v1351 fix3: recoAction must still remove somewhere"
assert ra.count("RecoCard.remove(ctx, c.id);") == 7, "v1351 fix3: exactly 7 removes (dismiss/dislike/spare/play/open/unknown/foodnext-v1372)"
i_top = ra.index('if (c.spares == null) c.spares = "";')
i_dis = ra.index('if ("dismiss".equals(act)) {')
assert "RecoCard.remove(ctx, c.id);" not in ra[i_top:i_dis], "v1351 fix3: no remove may run before dispatch"
i_next = ra.index('if ("next".equals(act)) {')
i_play = ra.index('if ("play".equals(act)) {')
# v1372: foodnext 分支插在 next 与 play 之间——next 体只算到 foodnext 为止；
# foodnext 自己的 offer-before-remove 另断。
i_food = ra.index('if ("foodnext".equals(act)) {')
nbody = ra[i_next:i_food]
fbody = ra[i_food:i_play]
assert "RecoCard.offer(ctx, nc);" in fbody, "v1372: foodnext must offer the new card"
assert fbody.index("RecoCard.offer(ctx, nc);") < fbody.index("RecoCard.remove(ctx, c.id);"), "v1372: foodnext new card must be offered before the old one is removed"
assert "RecoCard.remove(ctx, c.id);" in nbody, "v1351 fix3: spare path must remove the old card"
assert nbody.index("RecoCard.offer(ctx, nc);") < nbody.index("RecoCard.remove(ctx, c.id);"), "v1351 fix3: new card must be offered before the old one is removed"
assert "sendMediaRecoRefill(ctx, c);" in nbody, "v1351 fix3: refill path must stay"
assert nbody.count("RecoCard.remove(ctx, c.id);") == 1, "v1351 fix3: refill path must not remove"
assert "act=next no-style" in nbody, "v1351 fix3: empty-style next must be logged, card kept"
# (f3) panel: suppression only for non-next acts.
assert 'if (!"next".equals(act) && !"foodnext".equals(act)) {' in bw, "v1351 fix3: panel must skip suppression for next/foodnext only (v1368/v1372)"
ib = bw.index('if (!"next".equals(act) && !"foodnext".equals(act)) {')
assert "recoSuppressed = c.id;" in bw[ib:ib + 300], "v1351 fix3: suppression must stay inside the non-next branch"
assert "recoCache = null;" in bw[ib:ib + 300], "v1351 fix3: cache clear must stay inside the non-next branch"
# (f3) refill result: new card offered -> old refill card removed (both kinds).
assert ns.count("RecoCard.remove(ctx, refill.id);") == 2, "v1351 fix3: both finish paths must remove the old refill card"
# (f3) nomore re-offer with the same id is safe: offer dedupes by id.
assert "if (c.id.equals(o.optString(\"id\", \"\"))) {" in rc, "v1351 fix3: offer must dedupe by id"
print("V1351 FIX SRC present=fix3:no-vanish OK")
V1351FIXSRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1351 fixes source check failed"; exit 1; }
echo "v1351 fixes source assertions OK"
# v1352 fixes source assertions（四件：视频诊断锚点／歌名＋
# 歌手对不上重问／连点去重／推荐批次下限＋歌手证据）。
echo "v1352 fixes source assertions"
python3 - <<'V1352FIXSRC_EOF'
src = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(src + n, encoding="utf-8").read()
def method_body(s, sig):
    i = s.index(sig)
    d = 0
    j = i
    while j < len(s):
        if s[j] == "{":
            d += 1
        elif s[j] == "}":
            d -= 1
            if d == 0:
                return s[i:j + 1]
        j += 1
    raise AssertionError("method body not found: " + sig)
rc = read("RecoCard.java")
ns = read("NotificationService.java")
mr = read("MorningReceiver.java")
mp = read("MediaPlay.java")
wl = read("WebIdLookup.java")
# (f1) diagnostic video anchor: constant + extra + NS apply.
assert 'DIAG_VIDEO_ANCHOR' in mr, "v1352 fix1: DIAG_VIDEO_ANCHOR must exist"
assert 'DIAG_VIDEO_ANCHOR =\n        "白夜追凶"' in mr, "v1352 fix1: anchor must be 白夜追凶"
assert 'ask.putExtra("fallbackAnchor", fallbackAnchor);' in mr, "v1352 fix1: ask must carry fallbackAnchor"
assert 'intent.getStringExtra("fallbackAnchor")' in ns, "v1352 fix1: handleMediaRecoAsk must read fallbackAnchor"
assert "final String fallbackAnchor" in ns, "v1352 fix1: reco must take fallbackAnchor"
assert ns.count("rc.anchorLine = MediaPlay.anchorLineFor(") == 2, "v1352 fix1: fallback anchor must land on rc alongside the refill anchor"
assert "MediaPlay reco anchor " in ns, "v1352 fix1: anchor must be logged"
assert 'anchor=" + ((rc.anchorLine' in ns, "v1352 fix1: reco bad must log anchor=yes/no"
# (f1) induction threshold untouched.
assert "if (!rc.concluded && rc.titles.isEmpty()) {" in ns, "v1352 fix1: noground gate must stay as-is"
print("V1352 FIX SRC present=fix1:video-anchor OK")
# (f2) wrong-singer correction re-ask: helper + correction line.
assert "private static final class RecoIdRes" in ns, "v1352 fix2: RecoIdRes must exist"
assert "private RecoIdRes lookupRecoId(" in ns, "v1352 fix2: lookupRecoId must exist"
# v1359: 计数只算诊断/补批管线本体（备选线程 runMediaPlaySpares
# 是第三个 collectVerifiedRecos 调用方，不算进管线两次里）。
reco_pipe = method_body(ns, "private void runMediaPlayRecoPipeline(")
assert reco_pipe.count("collectVerifiedRecos(ctx,") == 2, "v1352 fix2: pipeline must collect twice (first batch + after repick)"
collect = method_body(ns, "private VerifiedBatch collectVerifiedRecos(")
assert "lookupRecoId(ctx, kind, pkg," in collect, "v1352 fix2: collect helper must resolve through the lookup"
assert "String logHead, boolean reportPick)" in ns, "v1352 fix2: lookup must take reportPick"
assert "one.pickFail" in ns, "v1352 fix2: pickFail must be handled (swap)"
# v1357: 双认已撤，末尾回落原因句分三路——网页搜不到
# （linkFailNote）、本地没挑上（nomatch）、AI 核验没通
# 过（verify）；旧的「AI 和本地没认到同一个 ID」不许再出现。
assert "AI 和本地没认到同一个 ID" not in ns, "v1357: consensus fallback wording must be gone"
assert "AI 核验没通过这首" in ns, "v1357: terminal fallback must name the verify failure"
assert "平台搜到的候选里没有这首" in ns, "v1357: terminal fallback must name the local no-match"
assert "MediaPlay reco repick " in ns, "v1352 fix2: repick must be logged"
assert "MediaPlay.correctPairLine(" in ns, "v1352 fix2: repick must carry the correction line"
assert "static String correctPairLine(String kind," in mp, "v1352 fix2: correctPairLine must exist"
# (f2) pick validation itself untouched (v1346 lesson).
# v1357: 校验抽到 candidateMatches（本地挑共用同一套）——
# parseMediaPick 仍走它，行为不变。
assert "candidateMatches(hit, wantTitle," in wl, "v1352 fix2: pick must still use the shared validation"
assert "singerMatch(c.singer, wantSinger)" in wl, "v1352 fix2: shared validation must still reject a mismatched singer"
assert "if (hit == null) return null;" in wl, "v1352 fix2: pick must still require the id in candidates"
print("V1352 FIX SRC present=fix2:repick OK")
# (f3) rapid double-tap dedupe — v1357: 文本去重（wei
# 2026-12-22 定「除非文本全部一样」）。v1352 的 2 分钟
# 同卡同备选已撤：点按本身不再拦，只拦结果一样的卡。
# nextSwap 记账方法留在 MediaPlay（离线断言仍覆盖），
# 但换卡这条路不再读/写它；旧文件里的记录 2 分钟过期。
assert "static final long NEXTSWAP_TTL_MS = 120000L" in mp, "v1352 fix3: dedupe TTL record must still exist"
assert "static boolean nextSwapHas(String content," in mp, "v1352 fix3: nextSwapHas must exist"
assert "static String nextSwapAdd(String content," in mp, "v1352 fix3: nextSwapAdd must exist"
assert "SettingsStore.readTextRobust(" in mp, "v1352 fix3: dedupe must read cross-process robustly"
assert "SettingsStore.writeTextRobust(" in mp, "v1352 fix3: dedupe must write cross-process robustly"
assert mr.count("MediaPlay.isNextSwapDup(ctx,") == 0, "v1357 fix3: next-swap path must no longer check the 2-minute record"
assert mr.count("MediaPlay.markNextSwap(ctx, c.id,") == 0, "v1357 fix3: next-swap path must no longer mark the 2-minute record"
assert "static boolean sameRecoText(" in mp, "v1357 fix3: sameRecoText helper must exist"
assert mr.count("act=next dup-skip same-text") == 1, "v1357 fix3: spare branch must skip only on identical text"
ra = method_body(mr, "private static void recoAction(Context ctx,")
i_next = ra.index('if ("next".equals(act)) {')
i_play = ra.index('if ("play".equals(act)) {')
nbody = ra[i_next:i_play]
assert "RecoCard.peek(ctx)" in nbody, "v1357 fix3: spare branch must compare against the panel's current card"
assert nbody.index("sameRecoText") < nbody.index("RecoCard.offer(ctx, nc);"), "v1357 fix3: text check must run before offering"
assert "isNextSwapDup" not in nbody, "v1357 fix3: next body must not call the old dedupe"
assert "markNextSwap" not in nbody, "v1357 fix3: next body must not mark the old dedupe"
assert ns.count("MediaPlay refill dup-skip ") == 2, "v1357 fix3: both refill dup-skips must be logged"
# v1359: sameRecoText 计数只算两张补批卡的上卡方法（备选
# 线程 runMediaPlaySpares 里为找第一首备选的 ID 也调了
# 一次 sameRecoText，不算进这两处）。
finish_card = method_body(ns, "private void finishMediaPlayRecoCard(Context ctx,")
finish_search = method_body(ns, "private void finishMediaPlayRecoSearchCard(Context ctx,\n            String kind, String title, String pkg,\n            String testTag, String failNote,")
assert finish_card.count("MediaPlay.sameRecoText(") == 1, "v1357 fix3: direct refill card must check identical text"
assert finish_search.count("MediaPlay.sameRecoText(") == 1, "v1357 fix3: search refill card must check identical text"
print("V1352 FIX SRC present=fix3:dup-skip OK")
# (f4) batch floor + singer evidence.
assert "static List<String> topPlayedArtists(" in mp, "v1352 fix4: topPlayedArtists must exist"
assert "MediaPlay singers join=" in mp, "v1352 fix4: singer sources must be logged"
assert "static int batchCount(Reco r)" in mp, "v1352 fix4: batchCount must exist"
assert "static boolean batchShort(Reco r)" in mp, "v1352 fix4: batchShort must exist"
assert "static int mergeBatch(Reco main, Reco extra)" in mp, "v1352 fix4: mergeBatch must exist"
assert "static String batchFillLine(boolean song, int have)" in mp, "v1352 fix4: batchFillLine must exist"
assert "main.spares.size() >= SPARE_COUNT" in mp, "v1352 fix4: merge must cap spares at 5"
assert "MediaPlay.batchShort(reco)" in ns, "v1352 fix4: pipeline must check the batch floor"
assert "MediaPlay.mergeBatch(reco," in ns, "v1352 fix4: pipeline must merge the fill batch"
assert "MediaPlay.batchFillLine(" in ns, "v1352 fix4: fill prompt must carry the fill line"
assert "MediaPlay reco batch-fill " in ns, "v1352 fix4: batch fill must be logged"
assert "MediaPlay reco batch-short " in ns, "v1352 fix4: still-short batch must be logged"
print("V1352 FIX SRC present=fix4:batch-floor OK")
V1352FIXSRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1352 fixes source check failed"; exit 1; }
echo "v1352 fixes source assertions OK"
# v1353 fixes source assertions（三件：面板 mini＋窗口模式
# 结果进导出日志／深链带包名走 Flyme 小窗路／点按时现读
# 小窗设置）——编之前先断言改动在位；v1345 口径不变
# （放跟小窗设置走，全部统一；面板上仍无写死全屏），
# 只是调用改成现读 mini＋包名（v1345 断言块已同步改）。
echo "v1353 fixes source assertions"
python3 - <<'V1353FIXSRC_EOF'
src = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(src + n, encoding="utf-8").read()
def method_body(s, sig):
    i = s.index(sig)
    d = 0
    j = i
    while j < len(s):
        if s[j] == "{":
            d += 1
        elif s[j] == "}":
            d -= 1
            if d == 0:
                return s[i:j + 1]
        j += 1
    raise AssertionError("method body not found: " + sig)
def flat(s):
    return " ".join(s.split())
mw = read("MiniWindow.java")
ff = read("FeatureFlags.java")
bw = read("BubbleWindow.java")
mr = read("MorningReceiver.java")
# (f1) MiniWindow: outcome holder + pure classifier.
assert "public static volatile String lastOutcome" in mw, "v1353 fix1: lastOutcome must exist"
assert "public static volatile boolean lastFlyme" in mw, "v1353 fix1: lastFlyme must exist"
assert "static String outcomeFor(boolean flymeOk, boolean freeform," in mw, "v1353 fix1: outcomeFor must exist"
assert 'return "flyme";' in mw, "v1353 fix1: outcomeFor must return flyme"
assert 'return freeform ? "freeform" : "fullscreen";' in mw, "v1353 fix1: outcomeFor must split freeform/fullscreen"
assert 'return "bare";' in mw, "v1353 fix1: outcomeFor must return bare"
assert 'return "fail";' in mw, "v1353 fix1: outcomeFor must return fail"
# makeFreeformOptions resets + records the Flyme path.
mfo = method_body(mw, "public static android.os.Bundle makeFreeformOptions(")
assert "lastFlyme = false;" in mfo, "v1353 fix1: makeFreeformOptions must reset lastFlyme"
assert "lastFlyme = true;" in mfo, "v1353 fix1: Flyme success must set lastFlyme"
# startActivity records the outcome on every exit path.
sa = method_body(mw, "public static boolean startActivity(")
assert sa.count("lastOutcome = outcomeFor(") == 4, "v1353 fix1: all 4 exits must record the outcome"
print("V1353 FIX SRC present=fix1:outcome-recording OK")
# (f2) FeatureFlags.miniwindowNow: mirror file first, static fallback.
assert "public static boolean miniwindowNow()" in ff, "v1353 fix2: miniwindowNow must exist"
assert 'SettingsStore.fileFeature("miniwindow")' in ff, "v1353 fix2: miniwindowNow must read the mirror file first"
assert "return miniwindow;" in ff, "v1353 fix2: miniwindowNow must fall back to the static value"
print("V1353 FIX SRC present=fix2:miniwindowNow OK")
# (f3) BubbleWindow: 3-arg openIntent passes the pkg through.
assert "return openIntent(intent, freeform, null);" in flat(bw), "v1353 fix3: 2-arg openIntent must delegate with null pkg"
assert "MiniWindow.startActivity(app, intent, targetPkg, freeform)" in flat(bw), "v1353 fix3: 3-arg openIntent must pass targetPkg"
# play branch: fresh mini + pkg on all three launches + outcome.
rc = method_body(bw, "private void recoCardAnswer(")
rcf = flat(rc)
play = rcf[rcf.index('"play".equals(act)'):]
assert "boolean mini = FeatureFlags.miniwindowNow();" in play, "v1353 fix3: play branch must read mini fresh"
assert "openIntent(it, mini, c.pkg)" in play, "v1353 fix3: play card-direct must pass c.pkg"
assert "openIntent(it, mini, p.pkg)" in play, "v1353 fix3: play deep-link must pass p.pkg"
assert "openIntent(li, mini, pkg)" in play, "v1353 fix3: play fallback must pass pkg"
assert "lastCardWin = MiniWindow.lastOutcome;" in play, "v1353 fix3: play branch must capture the outcome"
assert 'lastCardWin = "session";' in play, "v1353 fix3: session play must record session"
# (f3b) 回归点 v1346：深链 intent 是隐式 ACTION_VIEW
# （无 component），包名只能由卡上／管线传——
# startActivity 自己推不出来。
assert play.count("Intent.ACTION_VIEW") == 2, "v1353 fix3: play branch must build both deep links as implicit ACTION_VIEW"
assert "setComponent" not in play, "v1353 fix3: play branch must not set a component on the deep-link intents"
assert 'i.putExtra("panelMini", lastCardMini);' in rc, "v1353 fix1: broadcast must carry panelMini"
assert 'i.putExtra("panelWin", lastCardWin);' in rc, "v1353 fix1: broadcast must carry panelWin"
print("V1353 FIX SRC present=fix3:play-pkg+outcome OK")
# open branch: same treatment.
od = method_body(bw, "private boolean recoOpenDirect(")
odf = flat(od)
assert "boolean mini = FeatureFlags.miniwindowNow();" in odf, "v1353 fix3: open branch must read mini fresh"
assert "openIntent(it, mini, c.pkg)" in odf, "v1353 fix3: open card-direct must pass c.pkg"
assert "openIntent(it, mini, p.pkg)" in odf, "v1353 fix3: open resolve must pass p.pkg"
assert "openIntent(li, mini, p.pkg)" in odf, "v1353 fix3: open fallback must pass p.pkg"
assert "lastCardWin = MiniWindow.lastOutcome;" in odf, "v1353 fix3: open branch must capture the outcome"
# (f3b) 回归点 v1346（同 play 分支）。
assert odf.count("Intent.ACTION_VIEW") == 2, "v1353 fix3: open branch must build both deep links as implicit ACTION_VIEW"
assert "setComponent" not in odf, "v1353 fix3: open branch must not set a component on the deep-link intents"
print("V1353 FIX SRC present=fix3:open-pkg+outcome OK")
# (f1) MorningReceiver: panelMini/panelWin land in the App-process log.
assert mr.count('intent.getBooleanExtra(\n                            "panelMini", FeatureFlags.miniwindow)') == 2, "v1353 fix1: play+open panelOpen branches must read panelMini"
assert mr.count('intent.getStringExtra(\n                            "panelWin")') == 2, "v1353 fix1: play+open panelOpen branches must read panelWin"
assert mr.count('" mini=" + panelMini') == 2, "v1353 fix1: both branches must log mini"
assert mr.count('" win=" + panelWin') == 2, "v1353 fix1: both branches must log win"
print("V1353 FIX SRC present=fix1:mr-logging OK")
V1353FIXSRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1353 fixes source check failed"; exit 1; }
echo "v1353 fixes source assertions OK"
echo "v1354 fixes source assertions"
python3 - <<'V1354FIXSRC_EOF'
src = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    return open(src + n, encoding="utf-8").read()
def method_body(s, sig):
    # v1354: string/comment aware brace walk — naive counting
    # overruns on literals like s.startsWith("{") (the capture
    # method carries one) and would swallow the next method.
    i = s.index(sig)
    d = 0
    j = i
    while j < len(s):
        c = s[j]
        if c == '"':
            j += 1
            while j < len(s) and s[j] != '"':
                if s[j] == "\\":
                    j += 1
                j += 1
        elif c == "'":
            j += 1
            while j < len(s) and s[j] != "'":
                if s[j] == "\\":
                    j += 1
                j += 1
        elif s[j:j + 2] == "//":
            j = s.find("\n", j)
            if j < 0:
                break
        elif s[j:j + 2] == "/*":
            j = s.find("*/", j + 2)
            if j < 0:
                break
            j += 1
        elif c == "{":
            d += 1
        elif c == "}":
            d -= 1
            if d == 0:
                return s[i:j + 1]
        j += 1
    raise AssertionError("method body not found: " + sig)
def flat(s):
    return " ".join(s.split())
va = read("VoiceAnnouncer.java")
ad = read("AicyDirectTts.java")
bw = read("BubbleWindow.java")
# (g1) VoiceAnnouncer: panel gate state + open/close hooks.
assert "private static volatile boolean sPanelOpen" in va, "v1354 g1: sPanelOpen must exist"
assert "private static volatile long sPanelStopSeq" in va, "v1354 g1: sPanelStopSeq must exist"
assert "public static void onPanelOpened()" in va, "v1354 g1: onPanelOpened must exist"
assert "public static void onPanelClosed()" in va, "v1354 g1: onPanelClosed must exist"
assert "private static int awaitPanelAware(" in va, "v1354 g1: awaitPanelAware must exist"
op = method_body(va, "public static void onPanelOpened()")
assert "sPanelOpen = true;" in op, "v1354 g1: onPanelOpened must set the flag"
assert "sPanelStopSeq++;" in op, "v1354 g1: onPanelOpened must bump the generation"
assert "QUEUE.clear();" in op, "v1354 g1: onPanelOpened must clear the queue"
assert "AicyDirectTts.requestStop();" in op, "v1354 g1: onPanelOpened must stop the borrow leg"
assert "engine.stop();" in op, "v1354 g1: onPanelOpened must stop the system engine"
assert "UTTER_LATCHES.values()" in op, "v1354 g1: onPanelOpened must release utterance latches"
assert "Voice panel-open stop seq=" in op, "v1354 g1: onPanelOpened must log"
oc = method_body(va, "public static void onPanelClosed()")
assert "sPanelOpen = false;" in oc, "v1354 g1: onPanelClosed must clear the flag"
print("V1354 FIX SRC present=g1:panel-state OK")
# (g2) speak() + speakArrivalMerged() enqueue gates (panel-open: drop, no queue, no dedup slot).
assert va.count("Voice drop panel-open node=") == 2, "v1354 g2: both enqueue entries must drop on panel-open"
sp = method_body(va, "public static void speak(Context ctx, int node,\n            String text, NotifData src) {")
assert "if (sPanelOpen) {" in sp, "v1354 g2: speak must gate on panel-open"
assert "reportTestBlock" in sp and "面板开着" in sp, "v1354 g2: speak gate must report the block"
sa = method_body(va, "public static void speakArrivalMerged(")
assert "if (sPanelOpen) {" in sa, "v1354 g2: speakArrivalMerged must gate on panel-open"
print("V1354 FIX SRC present=g2:enqueue-gates OK")
# (g3) workerLoop: delivery re-check + morning chunk stop.
wl = method_body(va, "private static void workerLoop()")
assert "Voice panel-open drop" in wl and "(at delivery)" in wl, "v1354 g3: workerLoop must re-check the panel gate at delivery"
assert "Voice chunk stop" in wl and " panel-open node=" in wl, "v1354 g3: chunk loop must stop on panel-open"
assert "final long deliverSeq0 = sPanelStopSeq;" in wl, "v1354 g3: chunk loop must snapshot the generation"
print("V1354 FIX SRC present=g3:delivery-recheck OK")
# (g4) Legs stop mid-play / mid-wait and never fall back.
assert "awaitPanelAware(w.latch, waitMs," in va, "v1354 g4: ownkey wait must be panel-aware"
assert "awaitPanelAware(w.latch," in va, "v1354 g4: primary wait must be panel-aware"
assert "Voice panel-stop ownkey node=" in va, "v1354 g4: ownkey must log panel-stop"
assert "Voice panel-stop primary node=" in va, "v1354 g4: primary must log panel-stop"
assert "playPcmStream(ac, pin, w.bytes," in va, "v1354 g4: pcm play must exist"
assert "nodeName(it.node), step, seq0);" in va, "v1354 g4: pcm play must take the generation"
pp = method_body(va, "private static int playPcmStream(")
assert "step, long seq0)" in pp, "v1354 g4: playPcmStream must take seq0"
assert "Voice panel-stop pcm" in pp, "v1354 g4: pcm play must stop on panel-open"
ds = method_body(va, "private static boolean deliverSystem(")
assert "no engine fallback" in ds, "v1354 g4: system leg must not fall back after panel-stop"
assert "deliverSystemSpeakerFile(it, seq0)" in ds, "v1354 g4: file leg must take the generation"
sf = method_body(va, "private static boolean deliverSystemSpeakerFile(")
assert "Item it, long seq0)" in sf, "v1354 g4: file leg must take seq0"
assert "Voice panel-stop system-file" in sf, "v1354 g4: file leg must stop on panel-open"
assert "sCurrentSysMp = mp;" in sf, "v1354 g4: file leg must track its player"
ss = method_body(va, "private static boolean deliverSystemSpeak(")
assert "awaitPanelAware(latch, capMs," in ss, "v1354 g4: system speak wait must be panel-aware"
assert "Voice panel-stop system node=" in ss, "v1354 g4: system speak must log panel-stop"
dd = method_body(va, "private static int deliverDirect(")
assert "panel-stop" in dd, "v1354 g4: borrow leg must not speak after a panel-open during token wait"
print("V1354 FIX SRC present=g4:legs-stop OK")
# (g5) AicyDirectTts: generation stop on the borrow leg only.
assert "public static void requestStop()" in ad, "v1354 g5: requestStop must exist"
assert "private static volatile long sStopSeq" in ad, "v1354 g5: sStopSeq must exist"
assert "private static volatile AudioTrack sCurrentTrack" in ad, "v1354 g5: sCurrentTrack must exist"
assert "sCurrentConn = conn;" in ad, "v1354 g5: current connection must be tracked"
spi = method_body(ad, "private static Result synthesizeAndPlayInner(")
assert "long stopSeq0 = sStopSeq;" in spi, "v1354 g5: play entry must snapshot the generation"
assert spi.count("panel-stop") >= 3, "v1354 g5: play loop + write loop + drain must all check the generation"
assert "drainTrack(track, r.audioBytes / 2," in spi, "v1354 g5: drain must take the generation"
dt = method_body(ad, "private static void drainTrack(")
assert "long stopSeq0)" in dt, "v1354 g5: drainTrack must take stopSeq0"
assert "sStopSeq != stopSeq0" in dt, "v1354 g5: drainTrack must stop on panel-open"
cap = ad[ad.index("public static Result synthesizeToBytes("):ad.index("private static Result synthesizeAndPlayInner(")]
assert "panel-stop" not in cap and "sStopSeq" not in cap and "sCurrentConn" not in cap, "v1354 g5: capture path must not be touched (no audio on this device)"
print("V1354 FIX SRC present=g5:borrow-stop OK")
# (g6) BubbleWindow: hooks on real panel open / real window removal only.
assert bw.count("VoiceAnnouncer.onPanelOpened();") == 1, "v1354 g6: exactly one panel-open hook"
assert bw.count("VoiceAnnouncer.onPanelClosed();") == 2, "v1354 g6: exactly two panel-close hooks"
oi = bw[bw.index("lightPanelAdded = true;"):]
assert "VoiceAnnouncer.onPanelOpened();" in oi[:600], "v1354 g6: open hook must follow the real addView"
assert "VoiceAnnouncer.onPanelClosed();" in bw, "v1354 g6: close hooks must exist"
print("V1354 FIX SRC present=g6:panel-hooks OK")
V1354FIXSRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1354 fixes source check failed"; exit 1; }
echo "v1354 fixes source assertions OK"
echo "v1357 source assertions"
python3 - <<'V1357SRC_EOF'
import os
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    p = base + n
    assert os.path.isfile(p), "v1357 source: missing file " + n
    return open(p, encoding="utf-8").read()
def method_body(s, sig):
    i = s.index(sig)
    j = s.index("{", i)
    d = 0
    k = j
    while k < len(s):
        if s[k] == "{":
            d += 1
        elif s[k] == "}":
            d -= 1
            if d == 0:
                break
        k += 1
    return s[i:k + 1]
wl = read("WebIdLookup.java")
ns = read("NotificationService.java")
# (g1) 本地挑：共用校验＋通用路（只认候选列表，不认平台）。
assert "static boolean candidateMatches(" in wl, "v1357 source: candidateMatches must exist"
assert "public static MediaPlay.MediaId pickMediaIdLocally(" in wl, "v1357 source: pickMediaIdLocally must exist"
assert "candidateMatches(hit, wantTitle," in wl, "v1357 source: parseMediaPick must use the shared validation"
assert "candidateMatches(c, wantTitle," in wl, "v1357 source: local pick must use the shared validation"
# (g2) 核验：本地先挑，挑好的 ID 交 AI 核验一次（只答
# ok 是/否）；双认已撤，挑歌那路不再调用。
ap = read("AiPrompts.java")
assert "KEY_MEDIA_VERIFY" in ap, "v1357 source: verify prompt key must exist"
assert "MEDIA_VERIFY_DEFAULT" in ap, "v1357 source: verify prompt default must exist"
assert "static String buildVerifyPrompt(" in wl, "v1357 source: buildVerifyPrompt must exist"
assert "static Boolean parseMediaVerify(" in wl, "v1357 source: parseMediaVerify must exist"
pick = method_body(ns, "private PickRes pickMediaIdFromCandidates(")
assert "pickMediaIdLocally(" in pick, "v1357 source: pick helper must try the local pick first"
assert "buildVerifyPrompt(" in pick, "v1357 source: pick helper must build the verify prompt"
assert "parseMediaVerify(" in pick, "v1357 source: pick helper must parse the verify reply"
assert "MediaPlay verify local=" in pick, "v1357 source: pick helper must log the verification"
assert "parseMediaPick(" not in pick, "v1357 source: pick helper must not ask the AI pick anymore"
assert "agree=" not in pick, "v1357 source: no consensus gating in the pick helper"
assert "local.id.equals(ai.id)" not in pick, "v1357 source: no same-id consensus in the pick helper"
assert '"nomatch"' in pick and '"verify"' in pick, "v1357 source: pick helper must distinguish the failure kinds"
# (g3) 凑批：主推、备选依次过第 ④ 步，满 5 个或试完即停；一个都没认上才纠错重问；末尾回落搜索卡。
assert "private static final class VerifiedBatch" in ns, "v1357 source: VerifiedBatch must exist"
assert "private VerifiedBatch collectVerifiedRecos(" in ns, "v1357 source: collectVerifiedRecos must exist"
# v1359: 计数只算诊断/补批管线本体（备选线程是第三个调用方）。
reco_pipe = method_body(ns, "private void runMediaPlayRecoPipeline(")
assert reco_pipe.count("collectVerifiedRecos(ctx,") == 2, "v1357 source: pipeline must collect twice (first batch + after repick)"
assert "MediaPlay reco swap " in ns, "v1357 source: dropped recommendations must be logged"
assert "MediaPlay reco verified " in ns, "v1357 source: verified recommendations must be logged"
assert "lastFailKind" in ns, "v1357 source: VerifiedBatch must carry the failure kind"
assert "AI 和本地没认到同一个 ID" not in ns, "v1357 source: consensus fallback wording must be gone"
assert "AI 核验没通过这首" in ns, "v1357 source: terminal fallback must name the verify failure"
assert "平台搜到的候选里没有这首" in ns, "v1357 source: terminal fallback must name the local no-match"
# (g4) 诊断页音乐分平台：七行＋分发＋结果行写明平台；
# 视频四行不动；换卡文本比对 helper 在。
ma = read("MainActivity.java")
mr = read("MorningReceiver.java")
mp = read("MediaPlay.java")
rc = read("RecoCard.java")
for kind in ["songplay_meizu", "songplay_netease", "songplay_kugou", "songplay_kuwo", "songplay_migu", "songplay_apple", "songplay_qishui"]:
    assert '"' + kind + '"' in ma, "v1357 source: music row must exist: " + kind
assert mr.count('recoDirectPlayTestPkg(ctx, "song",') == 7, "v1357 source: seven music rows must dispatch through the song path"
assert mr.count('recoDirectPlayTestPkg(ctx, "video",') == 4, "v1357 source: four video rows must stay on the video path"
assert "videoplay_iqiyi" in mr and "songplay_iqiyi" not in mr, "v1357 source: video rows must be untouched"
assert "RecoCard.appDisplayName(pkg) + idSrc" in ns, "v1357 source: direct-card result must name the platform"
assert '"咪咕音乐"' in rc and '"Apple Music"' in rc and '"汽水音乐"' in rc, "v1357 source: appDisplayName must cover the three new music platforms"
assert "static boolean sameRecoText(" in mp, "v1357 source: sameRecoText helper must exist"
# (g5) v1357: B 站搜 412 重试（只这条路）：412 隔 2 秒再试，最多 3 次；别的平台不重试；attempts 进结果、调用方记进 id=web 那行。
assert "BILI_RETRY_MAX = 3" in wl, "v1357 source: bili retry max must be 3"
assert "BILI_RETRY_WAIT_MS = 2000" in wl, "v1357 source: bili retry wait must be 2000ms"
assert wl.count("fetchParseBiliRetry(") == 2, "v1357 source: bili retry helper must have exactly one definition and one call site"
assert "return fetchParseBiliRetry(fetcher," in wl, "v1357 source: bili search must go through the retry helper"
assert "r.httpCode != 412" in wl, "v1357 source: retry must trigger on http 412"
assert "Thread.sleep(BILI_RETRY_WAIT_MS)" in wl, "v1357 source: retry must sleep between attempts"
assert "public int attempts = 1;" in wl, "v1357 source: LookupResult must carry the attempt count"
assert ns.count('" attempts=" + lr.attempts') == 2, "v1357 source: both id=web log lines must carry the attempt count"
print("V1357 SRC present=verify+platform-rows OK")
V1357SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1357 source check failed"; exit 1; }
echo "v1357 source assertions OK"
echo "v1358 source assertions"
python3 - <<'V1358SRC_EOF'
import os
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    p = base + n
    assert os.path.isfile(p), "v1358 source: missing file " + n
    return open(p, encoding="utf-8").read()
def method_body(s, sig):
    i = s.index(sig)
    j = s.index("{", i)
    d = 0
    k = j
    while k < len(s):
        if s[k] == "{":
            d += 1
        elif s[k] == "}":
            d -= 1
            if d == 0:
                break
        k += 1
    return s[i:k + 1]
def allsrc():
    out = []
    for n in sorted(os.listdir(base)):
        if n.endswith(".java"):
            out.append(open(base + n, encoding="utf-8").read())
    return "\n".join(out)
tree = allsrc()
bw = read("BubbleWindow.java")
ns = read("NotificationService.java")
ma = read("MainActivity.java")
va = read("VoiceAnnouncer.java")
ip = read("InfoParse.java")
cs = read("CfgShare.java")
# (a) 安全开关整件取消：树里不再有 safetyMaster。
assert "safetyMaster" not in tree, "v1358 source: safetyMaster must be gone from the tree"
print("V1358 SRC absent=safetyMaster OK")
# (b) 三路核验门只剩 AI 总开关。
for sig in ["private void maybeAskAiVcode(",
            "private boolean maybeAskAiProofread("]:
    body = method_body(bw, sig)
    assert "!FeatureFlags.aiEnabled" in body, "v1358 source: gate must read aiEnabled: " + sig
    assert "safetyMaster" not in body, "v1358 source: gate must not read safetyMaster: " + sig
for sig in ["private void handleVcodeAiAsk(",
            "private void handleInfoProofreadAsk("]:
    body = method_body(ns, sig)
    assert "!FeatureFlags.aiEnabled" in body, "v1358 source: NS gate must read aiEnabled: " + sig
    assert "safetyMaster" not in body, "v1358 source: NS gate must not read safetyMaster: " + sig
print("V1358 SRC present=verify-gates-aiEnabled-only OK")
# (c) 截断全摘：批量 220 字、校对 2000 字。
assert "substring(0, 220)" not in bw, "v1358 source: batch 220-char truncation must be gone"
assert "substring(0, 2000)" not in bw, "v1358 source: proofread 2000-char truncation must be gone"
print("V1358 SRC absent=truncations OK")
# (d) 批量核对：带码条目与验证码文本都进；blob 第 6 段带本地码。
q = method_body(bw, "private void queueInfoAiCheck(")
assert "d.code != null" not in q, "v1358 source: batch must not exclude code items"
assert 'hay.contains(' not in q, "v1358 source: batch must not exclude vcode texts"
assert '.append(d.code == null ? "" : d.code)' in bw, "v1358 source: batch blob must carry the local code"
print("V1358 SRC present=batch-code-field OK")
# (e) 验证码核验式：本地结果随问发过去；空码拒收回执。
assert "本地规则提出来的验证码是" in ns, "v1358 source: vcode prompt must carry the local result"
assert "的码是对的就原样返回它" in ns, "v1358 source: vcode prompt must verify the local code"
assert "VcodeAi reject via=" in ns, "v1358 source: vcode reject must be broadcast"
assert "VcodeAi verified key=" in bw, "v1358 source: vcode verified log must exist"
assert "VcodeAi corrected key=" in bw, "v1358 source: vcode corrected log must exist"
print("V1358 SRC present=vcode-verify OK")
# (f) AI 种类判断为准：校对与批量都改卡；判 none 撤卡。
assert "static boolean isKnownInfoKind(" in ip, "v1358 source: isKnownInfoKind must exist"
assert "static void rekeyInfoCardKind(" in ip, "v1358 source: rekeyInfoCardKind must exist"
assert "InfoParse.rekeyInfoCardKind(cur, kind)" in bw, "v1358 source: batch must correct the kind"
assert "InfoParse.rekeyInfoCardKind(card, aiKind)" in bw, "v1358 source: proofread must correct the kind"
assert 'changed.append("kind,");' in bw, "v1358 source: proofread must record the kind correction"
assert "sendInfoCalendar(false, cur)" in bw, "v1358 source: batch none must remove the local card"
print("V1358 SRC present=kind-authority OK")
# (g) 验证码播报只剩 readVcode；采样/学习/黄页/通讯录/共享只剩 AI 总开关。
assert "return FeatureFlags.readVcode;" in bw, "v1358 source: impReadWillRead must return readVcode"
assert "Voice arrival skip vcode-off pkg=" in bw, "v1358 source: arrival vcode-off log must exist"
assert "Voice arrival skip vcode pkg=" not in bw, "v1358 source: safety arrival block must be gone"
assert "!FeatureFlags.readVcode" in va, "v1358 source: VoiceAnnouncer must read readVcode"
assert "验证码播报关" in va, "v1358 source: VoiceAnnouncer red-line wording must name readVcode"
assert "安全开关开" not in va, "v1358 source: VoiceAnnouncer must not mention the safety switch"
assert "return !FeatureFlags.aiEnabled;" in cs, "v1358 source: CfgShare secBlocked must read aiEnabled"
print("V1358 SRC present=vcode-speak+sampling-gates OK")
# (h) 文案：验证码播报副文案、安全子页副文案、AI 风险告知第二段。
assert "开着：念「你的验证码是」逐位拆开；关着不念。" in ma, "v1358 source: readVcode subtitle must be the new wording"
assert "安全关时念" not in ma, "v1358 source: old readVcode subtitle must be gone"
assert "安全开着时整条不念" not in ma, "v1358 source: old readVcode subtitle must be gone"
assert "学习与隐私 · 应用数据库" in ma, "v1358 source: safety page subtitle must name its content"
assert "防护总开关" not in ma, "v1358 source: safety page subtitle must not name the removed switch"
assert "本地识别出的票务、行程、快递、取件码与验证码会连同完整原文一起发送" in ma, "v1358 source: AI risk body must state the new verification rule"
assert "关掉「数据与关于」的安全开关" not in ma, "v1358 source: AI risk body must not mention the safety switch"
print("V1358 SRC present=copy OK")
V1358SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1358 source check failed"; exit 1; }
echo "v1358 source assertions OK"
echo "v1359 source assertions"
python3 - <<'V1359SRC_EOF'
import os
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    p = base + n
    assert os.path.isfile(p), "v1359 source: missing file " + n
    return open(p, encoding="utf-8").read()
def method_body(s, sig):
    i = s.index(sig)
    j = s.index("{", i)
    d = 0
    k = j
    while k < len(s):
        if s[k] == "{":
            d += 1
        elif s[k] == "}":
            d -= 1
            if d == 0:
                break
        k += 1
    return s[i:k + 1]
ns = read("NotificationService.java")
mr = read("MorningReceiver.java")
mp = read("MediaPlay.java")
rc = read("RecoCard.java")
import re
# (a) 备选补齐钩子只在带风格的推荐卡上：maybeOfferRecoCard
# 里调 requestMediaPlaySpares，且 recoRealTest 卡不走。
offer = method_body(ns, "private RecoCard.Card maybeOfferRecoCard(String scene,")
assert re.search(r"requestMediaPlaySpares\(\s*c\.kind,\s*c\.pkg,\s*c\.style,\s*c\.id,\s*c\.name\)", offer), "v1359 source: maybeOfferRecoCard must hook spares attach"
assert "!recoRealTest" in offer, "v1359 source: spares hook must skip recoRealTest cards"
assert "private void requestMediaPlaySpares(" in ns, "v1359 source: requestMediaPlaySpares must exist"
assert "private void runMediaPlaySpares(" in ns, "v1359 source: runMediaPlaySpares must exist"
print("V1359 SRC present=spares-hook OK")
# (b) 卡写回与备选过滤 helper 存在。
assert "public static Card findById(" in rc, "v1359 source: RecoCard.findById must exist"
assert "public static void setSparesById(" in rc, "v1359 source: RecoCard.setSparesById must exist"
assert "public static void swapMainById(" in rc, "v1359 source: RecoCard.swapMainById must exist"
assert "static java.util.List<Reco> filterSparesForCard(" in mp, "v1359 source: MediaPlay.filterSparesForCard must exist"
assert "MediaPlay spares swap " in ns, "v1359 source: spares swap log must exist"
assert "MediaPlay spares attach " in ns, "v1359 source: spares attach log must exist"
print("V1359 SRC present=spares-helpers OK")
# (c) 补批在途记录：MR 点按拦在途补批、NS 跑完清记录。
assert re.search(r"MediaPlay\.isRefillInflight\(\s*ctx,\s*c\.id\)", mr), "v1359 source: MR must check refill in-flight"
assert "act=next refill-inflight" in mr, "v1359 source: MR must log refill-inflight taps"
assert re.search(r"MediaPlay\.markRefillInflight\(\s*ctx,\s*c\.id\)", mr), "v1359 source: MR must mark refill in-flight"
assert "sendMediaRecoRefill(ctx, c)" in mr, "v1359 source: MR must still send the first refill"
assert re.search(r"isRefillInflight\(\s*ctx,\s*c\.id\)", mr).start() < mr.index("sendMediaRecoRefill(ctx, c)"), "v1359 source: MR guard must sit before sendMediaRecoRefill"
assert "static boolean isRefillInflight(" in mp, "v1359 source: MediaPlay.isRefillInflight must exist"
assert "static void markRefillInflight(" in mp, "v1359 source: MediaPlay.markRefillInflight must exist"
assert "static void clearRefillInflight(" in mp, "v1359 source: MediaPlay.clearRefillInflight must exist"
assert re.search(r"clearRefillInflight\(\s*appCtx,", ns), "v1359 source: NS refill thread finally must clear the record"
assert "MediaPlay.clearRefillInflight(this," in ns, "v1359 source: NS refill early returns must clear the record"
print("V1359 SRC present=refill-inflight-guard OK")
# (d) 备选线程不做纠错重问：runMediaPlaySpares 里没有
# reco repick / correctPairLine（备选一批没认上，卡就
# 留着没备选，换一首照旧走补批）。
spares = method_body(ns, "private void runMediaPlaySpares(")
assert "reco repick" not in spares, "v1359 source: spares thread must not do a correction re-ask"
assert "correctPairLine" not in spares, "v1359 source: spares thread must not do a correction re-ask"
assert "collectVerifiedRecos(ctx," in spares, "v1359 source: spares thread must verify via collectVerifiedRecos"
assert "batchShort(reco)" in spares, "v1359 source: spares thread must batch-fill once when short"
print("V1359 SRC present=spares-no-repick OK")
# (e) v1358 回归：安全开关仍不在树里。
tree = ""
for n in sorted(os.listdir(base)):
    if n.endswith(".java"):
        tree += open(base + n, encoding="utf-8").read() + "\n"
assert "safetyMaster" not in tree, "v1359 source: safetyMaster must still be gone"
print("V1359 SRC absent=safetyMaster OK")
V1359SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1359 source check failed"; exit 1; }
echo "v1359 source assertions OK"
# v1360 source assertions（SWAP2 装机按形状找客户类和方法）：
# (a) helper 存在；(b) 形状规则在 pick 里；(c) 直取名后
# 先验方法、没候选才走 continuation 兜底、MISS 只记一行诊断。
echo "v1360 source assertions"
python3 - <<'V1360SRC_EOF'
import os, re
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    p = base + n
    assert os.path.isfile(p), "v1360 source: missing file " + n
    return open(p, encoding="utf-8").read()
def method_body(s, sig):
    i = s.index(sig)
    j = s.index("{", i)
    d = 0
    k = j
    while k < len(s):
        if s[k] == "{":
            d += 1
        elif s[k] == "}":
            d -= 1
            if d == 0:
                break
        k += 1
    return s[i:k + 1]
asw = read("AgentSwap.java")
# (a) helper 存在：按形状找 chatStream、找 close、方法表、Aicy 版本。
assert "static Method pickChatStreamMethod(" in asw, "v1360 source: pickChatStreamMethod must exist"
assert "static Method findCloseMethod(" in asw, "v1360 source: findCloseMethod must exist"
assert "static String describeClientMethods(" in asw, "v1360 source: describeClientMethods must exist"
assert "aicyVersionString()" in asw, "v1360 source: aicyVersionString must exist"
print("V1360 SRC present=shape-helpers OK")
# (b) 形状规则在 pickChatStreamMethod 里：d7.i 快路、flow 形状、JDK 排除、caller 枚举兜底。
pick = method_body(asw, "static Method pickChatStreamMethod(")
assert 'p[0].getName().equals("d7.i")' in pick, "v1360 source: picker must keep the d7.i fast path"
assert '.toLowerCase(java.util.Locale.ROOT)' in pick, "v1360 source: picker shape rule must be case-insensitive on flow"
assert '.contains("flow")' in pick, "v1360 source: picker shape rule must match a Flow return"
assert '.startsWith("java.")' in pick, "v1360 source: picker shape rule must exclude JDK param types"
assert "SwapCore.hasCallerEnum(p[0])" in pick, "v1360 source: picker must keep the caller-enum fallback"
print("V1360 SRC present=shape-rules OK")
# (c) installSwap2：直取名后先验方法，没候选才走 continuation 兜底；MISS 只记一行诊断。
inst = method_body(asw, "private void installSwap2() {")
assert inst.index("pickChatStreamMethod(client)") < inst.index("contNames"), "v1360 source: direct-name client must be verified before the continuation fallback"
assert inst.count("pickChatStreamMethod(client)") >= 2, "v1360 source: continuation fallback must also verify with pickChatStreamMethod"
assert '" an object; methods: "' in inst, "v1360 source: MISS line must carry the method table"
assert '"; aicy=" + aicyVersionString()' in inst, "v1360 source: MISS line must carry the Aicy version"
assert "SWAP2 MISS chatStream method on " in inst, "v1360 source: MISS prefix must stay"
assert "SWAP2 INSTALL" in inst and " OpenAiCompatibleClient: " in inst, "v1360 source: INSTALL log wording must stay"
print("V1360 SRC present=install-order+miss-diag OK")
V1360SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1360 source check failed"; exit 1; }
echo "v1360 source assertions OK"
echo "v1361 source assertions"
python3 - <<'V1361SRC_EOF'
import os
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    p = base + n
    assert os.path.isfile(p), "v1361 source: missing file " + n
    return open(p, encoding="utf-8").read()
def method_body(s, sig):
    i = s.index(sig)
    j = s.index("{", i)
    d = 0
    k = j
    while k < len(s):
        if s[k] == "{":
            d += 1
        elif s[k] == "}":
            d -= 1
            if d == 0:
                break
        k += 1
    return s[i:k + 1]
xe = read("XinyuEnh.java")
# (a) 别名表＋去歌手：美团外卖→美团；歌名去尾巴歌手。
assert "HABIT_ALIASES" in xe, "v1361 source: alias table must exist"
assert '"美团外卖", "美团"' in xe, "v1361 source: alias must map 美团外卖 to 美团"
assert "static String stripSongSinger(" in xe, "v1361 source: stripSongSinger must exist"
assert "static String aliasBareName(" in xe, "v1361 source: aliasBareName must exist"
canon = method_body(xe, "public static String canonicalHabitTitle(String title,")
assert "aliasBareName(bare, s)" in canon, "v1361 source: canon must apply the alias table"
assert "stripSongSinger(bare)" in canon, "v1361 source: canon must strip the singer for 常听"
print("V1361 SRC present=alias+singer OK")
# (b) 转正间隔门：新账单独成册；放行＋排队＋补转扫尾。
assert '"flymebobo_confirm_gate"' in xe, "v1361 source: gate must live in its own prefs file"
assert "CONFIRM_GATE_MS = 3600000L" in xe, "v1361 source: gate interval must be 1 hour"
assert "public static boolean tryConfirmNow(" in xe, "v1361 source: tryConfirmNow must exist"
assert "public static void confirmDue(" in xe, "v1361 source: confirmDue must exist"
assert "public static void dedupeExistingOnce(" in xe, "v1361 source: dedupeExistingOnce must exist"
assert '"lastConfirmTs"' in xe and '"pendingConfirms"' in xe, "v1361 source: gate must persist last time + queue"
print("V1361 SRC present=gate-helpers OK")
# (c) 三个翻转点都过门；旧的翻转日志措辞保留。风格结论（origin=style）不受门限制。
assert xe.count("tryConfirmNow(ctx,") >= 4, "v1361 source: all flip sites must go through the gate"
assert '"style".equals(origin)' in xe, "v1361 source: style conclusions must bypass the gate"
assert '"XinyuEnh memory confirmed"' in xe, "v1361 source: confirmed log wording must stay"
assert '"XinyuEnh memory confirmed due id="' in xe, "v1361 source: due-flip must log"
assert '"XinyuEnh dedupe1361 merged="' in xe, "v1361 source: sweep must log the merged count"
print("V1361 SRC present=gate-at-flips OK")
# (d) 合并比较按归一化标题比；来源日期账；并过来源行。
assert "normTitle(canonicalHabitTitle(" in xe, "v1361 source: merge compare must use the canonical key"
assert '"srcDates"' in xe, "v1361 source: per-source dates must be kept"
assert "public static String mergedSourceLine(" in xe, "v1361 source: mergedSourceLine must exist"
print("V1361 SRC present=merge-compare+srcDates OK")
# (e) 钩子：判定批尾、NS 初始化、打开这页都跑扫尾/并账。
ss = read("SelfSupplement.java")
assert "XinyuEnh.confirmDue(ctx);" in ss, "v1361 source: judge batch end must sweep due confirms"
ns = read("NotificationService.java")
assert "XinyuEnh.dedupeExistingOnce(this);" in ns, "v1361 source: NS init must run the dedupe sweep"
assert "XinyuEnh.confirmDue(this);" in ns, "v1361 source: NS init must sweep due confirms"
xa = read("XinyuEnhActivity.java")
assert "XinyuEnh.dedupeExistingOnce(this);" in xa, "v1361 source: opening the page must run the dedupe sweep"
assert "XinyuEnh.mergedSourceLine(" in xa, "v1361 source: list + evidence must show merged sources"
print("V1361 SRC present=hooks OK")
V1361SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1361 source check failed"; exit 1; }
echo "v1361 source assertions OK"
echo "v1362 source assertions"
python3 - <<'V1362SRC_EOF'
import os
base = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(n):
    p = base + n
    assert os.path.isfile(p), "v1362 source: missing file " + n
    return open(p, encoding="utf-8").read()
def method_body(s, sig):
    i = s.index(sig)
    j = s.index("{", i)
    d = 0
    k = j
    while k < len(s):
        if s[k] == "{":
            d += 1
        elif s[k] == "}":
            d -= 1
            if d == 0:
                break
        k += 1
    return s[i:k + 1]
ad = read("AicyDirectTts.java")
va = read("VoiceAnnouncer.java")
# (a) catch of synthesizeAndPlayInner: panel-stop check first.
spi = method_body(ad, "private static Result synthesizeAndPlayInner(")
assert "AicyDirectTts fail " in spi, "v1362 source: catch must log the failure"
ci = spi.find("} catch (Throwable t) {")
assert ci >= 0, "v1362 source: catch block must exist"
catch = spi[ci:]
assert "if (sStopSeq != stopSeq0) {" in catch, "v1362 source: catch must check the stop generation first"
assert catch.index("if (sStopSeq != stopSeq0) {") < catch.index("finishPlay(r, track, am);"), "v1362 source: panel-stop check must precede the tail sampling"
assert spi.count('"panel-stop"') >= 5, "v1362 source: play entry must report panel-stop on every stop point"
print("V1362 SRC present=catch-panel-stop OK")
# (b) deliverDirect panel-stop branch.
dd = method_body(va, "private static int deliverDirect(")
assert '"Voice direct panel-stop node="' in dd, "v1362 source: panel-stop must log its own line"
assert '"panel-stop".equals(r.detail)' in dd, "v1362 source: partial branch must single out panel-stop"
assert '" (no down, no fail, no fallback)"' in dd, "v1362 source: panel-stop line must carry the no-down-no-fail-no-fallback wording"
print("V1362 SRC present=direct-panel-stop OK")
# (c) misleading log lines reworded; markers kept.
assert "-> system tts" not in va, "v1362 source: no deliverDirect line may claim system tts before ownkey is tried"
assert "(direct down 10m: real failure;" in va, "v1362 source: real-failure line must keep the down + real-failure markers"
assert va.count("next leg ownkey") == 4, "v1362 source: the four reworded lines must point at ownkey next"
print("V1362 SRC present=log-wording OK")
# (d) leg order pinned: borrow -> ownkey -> system in deliver().
dv = method_body(va, "private static String deliver(")
assert dv.index("deliverDirect(it, forceSpeaker)") < dv.rindex("deliverOwnKey(it, forceSpeaker)"), "v1362 source: borrow must come before ownkey"
assert dv.rindex("deliverOwnKey(it, forceSpeaker)") < dv.rindex("deliverSystem(it, forceSpeaker)"), "v1362 source: ownkey must come before system"
print("V1362 SRC present=leg-order OK")
V1362SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1362 source check failed"; exit 1; }
echo "v1362 source assertions OK"
echo "v1364 source assertions"
python3 - <<'V1364SRC_EOF'
import os
src = "/tmp/bb1373-src/com/chenan/flymebobo/"
# v1363 hook files must be gone from the build copy.
for gone in ["LedgerPay.java", "WeChatLedgerHooks.java",
             "LedgerBillReceiver.java", "LedgerHookMode.java"]:
    assert not os.path.isfile(src + gone), \
        "v1364 source: " + gone + " must be deleted"
    print("V1364 SRC gone=" + gone + " OK")
ln = open(src + "LedgerNotify.java", encoding="utf-8").read()
lv = open(src + "LedgerVerify.java", encoding="utf-8").read()
ml = open(src + "MoneyLedger.java", encoding="utf-8").read()
mr = open(src + "MorningReceiver.java", encoding="utf-8").read()
ns = open(src + "NotificationService.java", encoding="utf-8").read()
ap = open(src + "AiPrompts.java", encoding="utf-8").read()
xe = open(src + "XposedEntry.java", encoding="utf-8").read()
xa = open(src + "XinyuEnhActivity.java", encoding="utf-8").read()
man = open("/tmp/bb1373-apktool/AndroidManifest.xml", encoding="utf-8").read()
scope = open("/home/hatch/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed/scope.list", encoding="utf-8").read()
# LedgerNotify: unified local recognition (5 items + category).
for good in ["public static Local recognize(",
             "public static String categoryOf(",
             "public static boolean isLedgerCategory(",
             "public static boolean isGarbageShop(",
             "PAY_WECHAT",
             "LOCAL_OK",
             "LOCAL_FIX",
             "LOCAL_SUSPECT",
             "\"已扣费\"",
             "\"点击领取\"",
             "\"将退还至\""]:
    assert good in ln, "v1364 source: LedgerNotify must contain: " + good
    print("V1364 SRC present=LedgerNotify:" + good + " OK")
# LedgerVerify: encrypted queue + pending stores.
for good in ["flymebobo_ledger_verify",
             "enqueue",
             "peekQueue",
             "toPending",
             "pendingItems",
             "removePending"]:
    assert good in lv, "v1364 source: LedgerVerify must contain: " + good
    print("V1364 SRC present=LedgerVerify:" + good + " OK")
# MoneyLedger: verified recorders + exact-dup guard only.
for good in ["recordExpenseVerified(",
             "recordIncomeVerified(",
             "MoneyLedger exact-dup skip",
             "findSameAmount(",
             "updateShop(",
             "removeEntry("]:
    assert good in ml, "v1364 source: MoneyLedger must contain: " + good
    print("V1364 SRC present=MoneyLedger:" + good + " OK")
for bad in ["recordExpenseAuthoritative(",
            "recordIncomeAuthoritative(",
            "MoneyLedger dedup-skip ",
            "MoneyLedger replace-bill removed=",
            "boolean authoritative",
            "DEDUP_WINDOW_MS",
            "samePayment"]:
    assert bad not in ml, "v1364 source: MoneyLedger must not contain: " + bad
    print("V1364 SRC absent=MoneyLedger:" + bad + " OK")
# MorningReceiver: unified pipeline entry + backfill into queue.
for good in ["LedgerNotify.recognize(",
             "LedgerVerify.enqueue",
             "ACTION_LEDGER_VERIFY",
             "backfillLedgerPayments(ctx)",
             "ledgerBackfill1363Done",
             "Xinyu ledger backfill1363 queued=",
             "getDefaultSmsPackage(ctx)"]:
    assert good in mr, "v1364 source: MorningReceiver must contain: " + good
    print("V1364 SRC present=MorningReceiver:" + good + " OK")
for bad in ["LedgerPay.",
            "LedgerPay no-amount skip",
            "Xinyu ledger backfill1363 added=",
            "if (!isMeituanTakeout(pkg, both))"]:
    assert bad not in mr, "v1364 source: MorningReceiver must not contain: " + bad
    print("V1364 SRC absent=MorningReceiver:" + bad + " OK")
# NotificationService: AI verify worker on the analysis channel.
for good in ["ACTION_LEDGER_VERIFY",
             "runLedgerVerify",
             "LedgerVerify.peekQueue",
             "buildLedgerVerifyPrompt(",
             "applyLedgerVerdicts(",
             "AiPrompts.KEY_LEDGER_VERIFY",
             "LedgerNotify dedup=ai-hit",
             "LedgerNotify dedup=ai-miss",
             "ai=not-trade",
             "LedgerNotify verify hold",
             "LedgerNotify verify no-reply"]:
    assert good in ns, "v1364 source: NotificationService must contain: " + good
    print("V1364 SRC present=NotificationService:" + good + " OK")
# AiPrompts: ledger verify prompt key + default.
for good in ["KEY_LEDGER_VERIFY",
             "LEDGER_VERIFY_DEFAULT",
             "aiLedgerVerifyPrompt"]:
    assert good in ap, "v1364 source: AiPrompts must contain: " + good
    print("V1364 SRC present=AiPrompts:" + good + " OK")
# XposedEntry: WeChat hook branch gone; only the unrelated isChatApp check left.
for bad in ["hookAppOnCreateWeChat",
            "WeChatLedgerHooks.install",
            "wechatClassLoader"]:
    assert bad not in xe, "v1364 source: XposedEntry must not contain: " + bad
    print("V1364 SRC absent=XposedEntry:" + bad + " OK")
assert xe.count('"com.tencent.mm".equals(pkg)') == 1, \
    "v1364 source: XposedEntry must keep exactly one com.tencent.mm (isChatApp)"
print("V1364 SRC present=XposedEntry:isChatApp once OK")
# Manifest + scope.list: hook receiver gone, wechat out of scope.
for bad in ["LedgerBillReceiver",
            "com.chenan.flymebobo.LEDGER_BILL"]:
    assert bad not in man, "v1364 source: Manifest must not contain: " + bad
    print("V1364 SRC absent=Manifest:" + bad + " OK")
assert "com.tencent.mm" not in scope, "v1364 source: scope.list must not contain com.tencent.mm"
print("V1364 SRC absent=scope.list:com.tencent.mm OK")
# XinyuEnhActivity: pending section + garbage-shop fix.
for good in ["LedgerVerify.pendingItems",
             "isGarbageShop",
             "updateShop",
             "待确认的账",
             '"全部", "银行卡", "支付宝",',
             '"全部", "银行卡", "微信",']:
    assert good in xa, "v1364 source: XinyuEnhActivity must contain: " + good
    print("V1364 SRC present=XinyuEnhActivity:" + good + " OK")
assert '"全部", "美团", "微信",' not in xa, "v1364 source: expense channel chips must not list Meituan any more"
print("V1364 SRC absent=XinyuEnhActivity:meituan-chip OK")
print("V1364 SRC OK")
V1364SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1364 source check failed"; exit 1; }
echo "v1364 source assertions OK"

# v1365 source assertions: XinyuTime + NotificationService
# 九处提示词带具体时间（8 x timeBlock + idle nowText/timeRule），
# 六处心语兜底校验（12 x wrongHour(t)、6 x retry、6 x drop），
# 旧的「现在时段」标签与硬编码「现在是傍晚。」已撤。
echo "v1365 source assertions"
python3 - <<'V1365SRC_EOF'
import os
src = "/tmp/bb1373-src/com/chenan/flymebobo/"
assert os.path.isfile(src + "XinyuTime.java"), \
    "v1365 source: XinyuTime.java must exist"
print("V1365 SRC present=XinyuTime.java OK")
xt = open(src + "XinyuTime.java", encoding="utf-8").read()
ns = open(src + "NotificationService.java", encoding="utf-8").read()
for good in ["public static String periodName(",
             "public static int to12(",
             "public static int parseCnHour(",
             "public static String cnHour(",
             "public static String hourPhrase(",
             "public static String nowText(",
             "public static String timeRule(",
             "public static String timeBlock(",
             "public static int wrongHour(",
             "提到时间时只能按 ",
             "不许自己推算或编造钟点",
             "素材里写明的时间按原文说"]:
    assert good in xt, \
        "v1365 source: XinyuTime must contain: " + good
    print("V1365 SRC present=XinyuTime:" + good + " OK")
assert ns.count("XinyuTime.timeBlock()") == 8, \
    "v1365 source: timeBlock must appear exactly 8 times, got %d" % ns.count("XinyuTime.timeBlock()")
print("V1365 SRC present=NotificationService:timeBlock x8 OK")
assert ns.count("XinyuTime.nowText()") == 1, \
    "v1365 source: nowText must appear exactly once"
print("V1365 SRC present=NotificationService:nowText x1 OK")
assert ns.count("XinyuTime.timeRule()") == 1, \
    "v1365 source: timeRule must appear exactly once"
print("V1365 SRC present=NotificationService:timeRule x1 OK")
assert ns.count("XinyuTime.wrongHour(t)") == 12, \
    "v1365 source: wrongHour(t) must appear exactly 12 times, got %d" % ns.count("XinyuTime.wrongHour(t)")
print("V1365 SRC present=NotificationService:wrongHour x12 OK")
assert ns.count("Xinyu time-guard retry") == 6, \
    "v1365 source: time-guard retry must appear exactly 6 times"
print("V1365 SRC present=NotificationService:retry x6 OK")
assert ns.count("Xinyu time-guard drop") == 6, \
    "v1365 source: time-guard drop must appear exactly 6 times"
print("V1365 SRC present=NotificationService:drop x6 OK")
for bad in ['"现在时段"', '"现在是傍晚。"',
            'in.getStringExtra("period")']:
    assert bad not in ns, \
        "v1365 source: NotificationService must not contain: " + bad
    print("V1365 SRC absent=NotificationService:" + bad + " OK")
print("V1365 SRC OK")
V1365SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1365 source check failed"; exit 1; }
echo "v1365 source assertions OK"

# v1366 source assertions: 没店名写平台名（占位）
# + 占位判重合留真店名 + 付款方式先按发通知平
# 台记。v1365 的心语时间修法一字不动（上面 v1365
# 断言块已守住）。
echo "v1366 source assertions"
python3 - <<'V1366SRC_EOF'
import sys
def read(p):
    with open(p, encoding="utf-8") as f:
        return f.read()
src = "/tmp/bb1373-src/com/chenan/flymebobo/"
ln = read(src + "LedgerNotify.java")
# 1) 平台名段在。
for good in [
        "platformNameOf(",
        "hasTextPayAction(",
        "effectiveShop(",
        "isPlaceholderShop(",
        "shopPlaceholder",
        "MEITUAN_PKG",
        "BANK_NAMES",
        "shop-platform",
        # v1366: “详情”进状态词——“点击查看详情>”
        # 剥剩的“详情>”不能当店名（run 2 实证）。
        "\"详情\"",
        # v1366: “您的/你的”进状态词——“您的美团订
        # 单…”剥剩的“您的”不能当店名（run 4 实证）。
        "\"您的\"",
        ]:
    assert good in ln, \
        "v1366 source: LedgerNotify must contain: " + good
    print("V1366 SRC present=LedgerNotify:" + good + " OK")
# 2) pay 兜底：payPlatformOf 正常路的最后一行是
# return PAY_OTHER（catch 里的 PAY_UNKNOWN 是
# 异常兜底，不算），try 块里不再有 PAY_UNKNOWN。
i = ln.index("static String payPlatformOf(")
j = ln.index("static String payDisplay(")
body = ln[i:j]
try_part = body.split("} catch")[0]
assert try_part.rstrip().endswith("return PAY_OTHER;"), \
    "v1366 source: payPlatformOf must end with return PAY_OTHER"
assert "return PAY_UNKNOWN;" not in try_part, \
    "v1366 source: payPlatformOf must not return PAY_UNKNOWN"
print("V1366 SRC present=LedgerNotify:payPlatformOf other OK")
# 3) 占位旗进队、进账、进待确认页。
lv = read(src + "LedgerVerify.java")
assert '"shopPlaceholder"' in lv, \
    "v1366 source: LedgerVerify must carry shopPlaceholder"
print("V1366 SRC present=LedgerVerify:shopPlaceholder OK")
ml = read(src + "MoneyLedger.java")
for good in [
        "public boolean shopPlaceholder",
        '"shopPlaceholder"',
        "optBoolean(\"shopPlaceholder\"",
        # v1366: 人工改名清占位旗（updateShop）。
        "o.put(\"shopPlaceholder\", false)",
        ]:
    assert good in ml, \
        "v1366 source: MoneyLedger must contain: " + good
    print("V1366 SRC present=MoneyLedger:" + good + " OK")
# 4) 提示词：占位不算错、留真店名、付款方式先记。
ap = read(src + "AiPrompts.java")
for good in [
        "平台名占位",
        "留真店名那条",
        "按发通知的平台先记",
        "无法确认是不是真付款时",
        ]:
    assert good in ap, \
        "v1366 source: AiPrompts must contain: " + good
    print("V1366 SRC present=AiPrompts:" + good + " OK")
# 5) 核验三处：去重留真店名、退款占位待确认、
# 记账平台名兜底。
ns = read(src + "NotificationService.java")
for good in [
        "refund-shop-unknown",
        "isPlaceholderShop(",
        "shopPlaceholder",
        ]:
    assert good in ns, \
        "v1366 source: NotificationService must contain: " + good
    print("V1366 SRC present=NotificationService:" + good + " OK")
# 6) 待确认页：占位不列垃圾店名，确认时平台名填。
xe = read(src + "XinyuEnhActivity.java")
assert "!e.shopPlaceholder" in xe, \
    "v1366 source: XinyuEnhActivity must exclude placeholders"
print("V1366 SRC present=XinyuEnhActivity:!e.shopPlaceholder OK")
print("V1366 SRC OK")
V1366SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1366 source check failed"; exit 1; }
echo "v1366 source assertions OK"

# v1368 source assertions: 不感兴趣撤卡＋换一首
# 记负反馈＋队改写串行（QUEUE_LOCK，修 12-26
# 08:57 最后一次刷新没落屏）＋补批作废门。v1367
# 的实时刷新（广播＋镜像后通知＋swapPending＋
# onRecoChanged）全部保留（下面 Test1367 回归）。
echo "v1368 source assertions"
python3 - <<'V1368SRC_EOF'
import sys
def read(p):
    with open(p, encoding="utf-8") as f:
        return f.read()
src = "/tmp/bb1373-src/com/chenan/flymebobo/"
# 1) 前进路只剩 next；日志 next-only 整句在位，
# dislike 变体不在位。
mr = read(src + "MorningReceiver.java")
for good in [
        "RECO_CHANGED",
        "notifyRecoChanged",
        'if ("next".equals(act)) {',
        '" act=next refill"',
        '" act=next spare="',
        '" act=next refill-inflight"',
        '" act=next dup-skip same-text spare="',
        '" act=next no-style"',
        ]:
    assert good in mr, \
        "v1368 source: MorningReceiver must contain: " + good
    print("V1368 SRC present=MorningReceiver:" + good + " OK")
for bad in [
        'if ("next".equals(act) || "dislike".equals(act)) {',
        '" act=dislike refill"',
        '" act=dislike spare="',
        '" act=dislike refill-inflight"',
        '" act=dislike dup-skip same-text spare="',
        '" act=dislike no-style"',
        ]:
    assert bad not in mr, \
        "v1368 source: MorningReceiver must not contain: " + bad
    print("V1368 SRC absent=MorningReceiver:" + bad + " OK")
# dislike 分支：只撤卡＋清在途，不记负反馈；
# next 分支：负反馈在 takeSpare 之前。
i = mr.index('if ("dislike".equals(act)) {')
j = mr.index('if ("next".equals(act)) {', i)
body = mr[i:j]
assert "RecoCard.remove(ctx, c.id);" in body, \
    "v1368 source: dislike must remove"
assert "clearRefillInflight(ctx, c.id);" in body, \
    "v1368 source: dislike must clear refill inflight"
assert '" act=dislike remove"' in body, \
    "v1368 source: dislike must log act=dislike remove"
assert "noteFeedback" not in body, \
    "v1368 source: dislike must not note feedback"
print("V1368 SRC present=MorningReceiver:dislike-remove OK")
i_next = mr.index('if ("next".equals(act)) {')
i_play = mr.index('if ("play".equals(act)) {', i_next)
nbody = mr[i_next:i_play]
assert "noteFeedback(ctx, c.style," in nbody, \
    "v1368 source: next must note negative feedback"
assert nbody.index("noteFeedback(ctx, c.style,") \
    < nbody.index("takeSpare(c.spares)"), \
    "v1368 source: next feedback must come before takeSpare"
print("V1368 SRC present=MorningReceiver:next-feedback OK")
rc = read(src + "RecoCard.java")
# 2) 队改写串行：锁在位，六处改队都持锁；通知
# 次数不动（offer/remove/setSpares/swapMain 四处）。
assert "private static final Object QUEUE_LOCK" in rc, \
    "v1368 source: RecoCard must declare QUEUE_LOCK"
assert rc.count("synchronized (QUEUE_LOCK)") == 6, \
    "v1368 source: exactly 6 synchronized QUEUE_LOCK blocks"
print("V1368 SRC present=RecoCard:QUEUE_LOCK-x6 OK")
assert rc.count("notifyPanelChanged(ctx);") == 4, \
    "v1368 source: exactly 4 notifyPanelChanged calls"
print("V1368 SRC present=RecoCard:notify-x4 OK")
assert "MorningReceiver.notifyRecoChanged(appCtx)" in rc, \
    "v1368 source: RecoCard must notify via MorningReceiver"
print("V1368 SRC present=RecoCard:notifyRecoChanged OK")
i = rc.index("public static void setDirectUri(")
j = rc.index("public static void setDirectId(", i)
assert "notifyPanelChanged" not in rc[i:j], \
    "v1368 source: setDirectUri must not push"
print("V1368 SRC absent=RecoCard:setDirectUri-notify OK")
i = rc.index("public static void setDirectId(")
j = rc.index("public static Card findById(", i)
assert "notifyPanelChanged" not in rc[i:j], \
    "v1368 source: setDirectId must not push"
print("V1368 SRC absent=RecoCard:setDirectId-notify OK")
assert "public static boolean swapPending(" in rc, \
    "v1368 source: RecoCard.swapPending must exist"
print("V1368 SRC present=RecoCard:swapPending OK")
# 3) 面板侧：onRecoChanged + 正在换… + 抑制/快照
# next-only；换的过程中不感兴趣不置灰。
bw = read(src + "BubbleWindow.java")
# v1372: 抑制与换中快照两处条件都加了 foodnext（与 next 同待遇）。
for good in [
        "onRecoChanged",
        "RecoCard.swapPending(",
        "正在换…",
        'if (!"next".equals(act) && !"foodnext".equals(act)) {',
        'if ("next".equals(act) || "foodnext".equals(act)) {',
        "recoSwapPendingId",
        ]:
    assert good in bw, \
        "v1368 source: BubbleWindow must contain: " + good
    print("V1368 SRC present=BubbleWindow:" + good + " OK")
for bad in [
        'if (!"next".equals(act) && !"dislike".equals(act)) {',
        'if ("next".equals(act) || "dislike".equals(act)) {',
        ]:
    assert bad not in bw, \
        "v1368 source: BubbleWindow must not contain: " + bad
    print("V1368 SRC absent=BubbleWindow:" + bad + " OK")
# 4) 补批作废门：helper＋四处调用＋日志串。
ns = read(src + "NotificationService.java")
assert "private static boolean refillVoid(" in ns, \
    "v1368 source: NotificationService must define refillVoid"
assert ns.count("if (refillVoid(ctx, refill)) return;") == 3, \
    "v1368 source: refillVoid gate must guard both finish paths + reofferRefillNoMore"
assert ns.count("if (refillVoid(this, refill)) return;") == 1, \
    "v1368 source: refillVoid gate must guard reofferRefillUnchanged"
assert '"MediaPlay refill void id="' in ns, \
    "v1368 source: refillVoid must log MediaPlay refill void"
print("V1368 SRC present=NotificationService:refillVoid OK")
# 5) SystemUI 侧接广播（v1367 保留）。
xe = read(src + "XposedEntry.java")
assert xe.count("ACTION_RECO_CHANGED") >= 2, \
    "v1368 source: XposedEntry must filter+dispatch RECO_CHANGED"
print("V1368 SRC present=XposedEntry:ACTION_RECO_CHANGED OK")
assert "bw.onRecoChanged()" in xe, \
    "v1368 source: XposedEntry must call onRecoChanged"
print("V1368 SRC present=XposedEntry:onRecoChanged OK")
print("V1368 SRC OK")
V1368SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1368 source check failed"; exit 1; }
echo "v1368 source assertions OK"

# v1369 source assertions: 天气 60 分钟退避＋上次记住
# 的精确地点＋看门狗 nativePollOnce 空闲不报警。
echo "v1369 source assertions"
python3 - <<'V1369SRC_EOF'
import sys
def read(p):
    with open(p, encoding="utf-8") as f:
        return f.read()
src = "/tmp/bb1373-src/com/chenan/flymebobo/"
mr = read(src + "MorningReceiver.java")
# 1) 退避常量与超时记录：60 分钟窗、只记等满超时。
assert "private static final long LOC_BACKOFF_MS =" in mr, \
    "v1369 source: LOC_BACKOFF_MS must be declared"
assert "60L * 60L * 1000L" in mr, \
    "v1369 source: backoff window must be 60 minutes"
assert mr.count("lastLocTimeoutAt") == 4, \
    "v1369 source: lastLocTimeoutAt def+call+get+put"
assert mr.count("noteLocTimeout") == 2, \
    "v1369 source: noteLocTimeout def+call"
assert "Weather auto backoff: last " in mr, \
    "v1369 source: backoff log must exist"
print("V1369 SRC present=MorningReceiver:backoff OK")
# 2) 退避门只在天气腿（resolveAutoPlace 内），且在
# 权限门之前；超时判定只认等满超时串。
i = mr.index("private static AutoPlace resolveAutoPlace(")
j = mr.index("private static android.location.Location", i)
body = mr[i:j]
assert "lastLocTimeoutAt(ctx)" in body, \
    "v1369 source: backoff gate must be in resolveAutoPlace"
assert body.index("lastLocTimeoutAt(ctx)") \
    < body.index("hasLocPerm(ctx)"), \
    "v1369 source: backoff gate must come before permission gate"
assert "LOC_BACKOFF_MS" in body, \
    "v1369 source: backoff window must gate resolveAutoPlace"
assert "noteLocTimeout(ctx)" in body, \
    "v1369 source: timeout must be recorded in resolveAutoPlace"
assert "lastAutoFail.contains(" in body, \
    "v1369 source: timeout must be judged from lastAutoFail"
assert '"single update timeout"' in body, \
    "v1369 source: only full-timeout fails enter backoff"
assert body.index("noteLocTimeout(ctx)") \
    < body.index('"Weather auto leg fail: "'), \
    "v1369 source: timeout must be recorded before fail log"
print("V1369 SRC present=MorningReceiver:resolveAutoPlace-gate OK")
# 3) 记住的精确地点：只在 auto 成功时记 label+坐标；
# 拿不到新点时先用它，再退城市。
i = mr.index("private static void rememberPlace(")
j = mr.index("private static final long LOC_BACKOFF_MS", i)
body = mr[i:j]
assert '"lastAutoPlace"' in body, \
    "v1369 source: rememberPlace must store lastAutoPlace"
assert '"lastAutoLat"' in body, \
    "v1369 source: rememberPlace must store lastAutoLat"
assert '"lastAutoLon"' in body, \
    "v1369 source: rememberPlace must store lastAutoLon"
assert '"auto".equals(t.src)' in body, \
    "v1369 source: auto place must only be stored on auto success"
assert body.index('"auto".equals(t.src)') \
    < body.index("e.apply();"), \
    "v1369 source: auto-place store must come before apply"
print("V1369 SRC present=MorningReceiver:rememberPlace-auto OK")
i = mr.index("private static WeatherTarget rememberedAutoTarget(")
j = mr.index("private static volatile String lastAutoFail", i)
body = mr[i:j]
assert '"lastAutoPlace"' in body, \
    "v1369 source: rememberedAutoTarget must read lastAutoPlace"
assert '"lastAutoLat"' in body and '"lastAutoLon"' in body, \
    "v1369 source: rememberedAutoTarget must read auto coords"
assert 't.src = "auto";' in body, \
    "v1369 source: remembered target must carry src auto"
print("V1369 SRC present=MorningReceiver:rememberedAutoTarget OK")
i = mr.index("private static WeatherTarget weatherTarget(")
j = mr.index("private static WeatherTarget cityTarget(", i)
body = mr[i:j]
assert "rememberedAutoTarget(ctx)" in body, \
    "v1369 source: weatherTarget must try remembered place"
assert "Weather target remembered auto " in body, \
    "v1369 source: remembered target must log"
assert body.index("rememberedAutoTarget(ctx)") \
    < body.index("WeatherTarget t = cityTarget(ctx);"), \
    "v1369 source: remembered place must come before city fallback"
print("V1369 SRC present=MorningReceiver:weatherTarget-remembered OK")
# 4) 看门狗：栈顶 nativePollOnce 只记 idle gap。
wd = read(src + "AppWatchdog.java")
assert "static boolean isIdleStack(StackTraceElement[] els)" in wd, \
    "v1369 source: AppWatchdog must define isIdleStack"
assert '"android.os.MessageQueue"' in wd, \
    "v1369 source: idle check must match MessageQueue"
assert '"nativePollOnce"' in wd, \
    "v1369 source: idle check must match nativePollOnce"
assert wd.count("isIdleStack") == 2, \
    "v1369 source: isIdleStack def+call"
assert wd.count("idleReported") == 4, \
    "v1369 source: idleReported declare+reset+check+set"
assert "main idle gap " in wd, \
    "v1369 source: idle gap must be logged"
assert wd.count("writeBlockMarker") == 2, \
    "v1369 source: block marker written once (def+call)"
assert wd.count(".getStackTrace()") == 1, \
    "v1369 source: stack sampled once per check"
assert "stackOf(mainThread, stack)" in wd, \
    "v1369 source: report must reuse the sampled stack"
assert wd.count("reportBlocked(mainThread,") == 1, \
    "v1369 source: reportBlocked must take the sampled stack"
print("V1369 SRC present=AppWatchdog:idle-gap OK")
# 5) 天气值与回落链不动：取数链四腿与取数入口一字不动。
assert "Weather chain leg1 try src=" in mr, \
    "v1369 source: weather chain leg1 must stay"
assert "Weather chain leg2 try last-good " in mr, \
    "v1369 source: weather chain leg2 must stay"
assert "Weather chain leg3 try city " in mr, \
    "v1369 source: weather chain leg3 must stay"
assert "Weather chain leg4 try cached " in mr, \
    "v1369 source: weather chain leg4 must stay"
assert "fetchByLatLon(ctx, t.lat, t.lon)" in mr, \
    "v1369 source: leg1 fetch must stay"
print("V1369 SRC present=MorningReceiver:chain-unchanged OK")
print("V1369 SRC OK")
V1369SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1369 source check failed"; exit 1; }
echo "v1369 source assertions OK"
echo "v1348 functional assertions"
cat > /tmp/bb1373-mediatest/Test1349.java <<'V1348TEST_EOF'
package com.chenan.flymebobo;

import android.content.SharedPreferences;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Test1349 {
    static final String IQIYI = "com.qiyi.video";
    static final String QQLIVE = "com.tencent.qqlive";
    static final String YOUKU = "com.youku.phone";
    static final String MANGO = "com.hunantv.imgo.activity";
    static final String BILI = "tv.danmaku.bili";
    static final String TITLE = "奔跑吧大湾区篇";
    static final String TVID = "4275243159971800";
    static final String AID = "5697483204143901";
    static final String CID = "6";

    static SharedPreferences fakePrefs(final Map<String, Object> store) {
        return (SharedPreferences) Proxy.newProxyInstance(
                Test1349.class.getClassLoader(),
                new Class<?>[]{SharedPreferences.class},
                new InvocationHandler() {
                    public Object invoke(Object proxy, Method m,
                            Object[] a) throws Throwable {
                        String n = m.getName();
                        if (n.equals("getAll")) {
                            return new HashMap<String, Object>(store);
                        }
                        if (n.equals("getString")
                                || n.equals("getBoolean")
                                || n.equals("getInt")
                                || n.equals("getLong")
                                || n.equals("getFloat")
                                || n.equals("getStringSet")) {
                            Object v = store.get(a[0]);
                            return v == null ? a[1] : v;
                        }
                        if (n.equals("contains")) {
                            return store.containsKey(a[0]);
                        }
                        if (n.equals("edit")) {
                            return fakeEditor(store);
                        }
                        if (n.equals(
                                "registerOnSharedPreferenceChangeListener")
                                || n.equals(
                                "unregisterOnSharedPreferenceChangeListener")) {
                            return null;
                        }
                        throw new UnsupportedOperationException(n);
                    }
                });
    }

    static SharedPreferences.Editor fakeEditor(
            final Map<String, Object> store) {
        return (SharedPreferences.Editor) Proxy.newProxyInstance(
                Test1349.class.getClassLoader(),
                new Class<?>[]{SharedPreferences.Editor.class},
                new InvocationHandler() {
                    public Object invoke(Object proxy, Method m,
                            Object[] a) throws Throwable {
                        String n = m.getName();
                        if (n.equals("putString")
                                || n.equals("putBoolean")
                                || n.equals("putInt")
                                || n.equals("putLong")
                                || n.equals("putFloat")
                                || n.equals("putStringSet")) {
                            store.put((String) a[0], a[1]);
                            return proxy;
                        }
                        if (n.equals("remove")) {
                            store.remove(a[0]);
                            return proxy;
                        }
                        if (n.equals("clear")) {
                            store.clear();
                            return proxy;
                        }
                        if (n.equals("commit")) return Boolean.TRUE;
                        if (n.equals("apply")) return null;
                        throw new UnsupportedOperationException(n);
                    }
                });
    }

    static String s(String v) {
        return v == null ? "" : v;
    }

    static String fullIdOf(MediaPlay.MediaId m) {
        if (m == null) return "null";
        return s(m.id) + "/" + s(m.idKind) + "/"
                + s(m.id2) + "/" + s(m.idKind2) + "/"
                + s(m.id3) + "/" + s(m.idKind3);
    }

    static String cachedFull(SharedPreferences p,
            String kind, String title, String pkg) {
        return fullIdOf(MediaPlay.getCachedId(
                p, kind, title, pkg));
    }

    static MediaPlay.MediaId triple(String id, String idKind,
            String id2, String idKind2,
            String id3, String idKind3) {
        MediaPlay.MediaId m =
                new MediaPlay.MediaId(id, idKind);
        m.id2 = id2;
        m.idKind2 = idKind2;
        m.id3 = id3;
        m.idKind3 = idKind3;
        return m;
    }

    // v1349: DDG html 结果页真形（2026-12-20 curl 实
    // 测：第一条是腾讯封面地址，第二条是爱奇艺 v_ 页
    // ——解析只认 cover 地址形，第二条跳过）。
    static final String DDG_BODY = "<div class=\"result results_links results_links_deep web-result \">"
            + "<a rel=\"nofollow\" class=\"result__a\" href=\"//duckduckgo.com/l/?uddg=https%3A%2F%2Fv.qq.com%2Fx%2Fcover%2Fmzc002001bk7moh.html&amp;rut=abc123\">现在就出发第4季_综艺_高清完整版视频在线观看_腾讯视频</a>"
            + "</div><div class=\"result results_links results_links_deep web-result \">"
            + "<a rel=\"nofollow\" class=\"result__a\" href=\"//duckduckgo.com/l/?uddg=https%3A%2F%2Fwww.iqiyi.com%2Fv_19rrk4e0h8.html&amp;rut=def456\">现在就出发第4季-爱奇艺</a>"
            + "</div>";
    static final String DDG_CHALLENGE = "<html><head><title>DuckDuckGo</title></head><body><p>Please verify you are human</p></body></html>";

    static final class DdgStub implements WebIdLookup.Fetcher {
        @Override
        public WebIdLookup.FetchOut fetch(String url,
                String referer, String postBody) {
            WebIdLookup.FetchOut o =
                    new WebIdLookup.FetchOut();
            if (url.contains("duckduckgo.com/html")) {
                o.code = 200;
                o.body = DDG_BODY;
            } else {
                o.code = 404;
                o.body = "";
            }
            return o;
        }
    }

    public static void main(String[] a) throws Exception {
        // (d1) 五家直放模板按反编译报告真例合成。
        MediaPlay.MediaId iq = triple(TVID, "tvid",
                AID, "aid", CID, "cid");
        String uriIq = MediaPlay.composeKnownUri(
                "iqiyi://mobile/player?tvid={id}&aid={id2}&cid={id3}",
                iq, TITLE);
        System.out.println("compose_iqiyi=" + uriIq);
        MediaPlay.MediaId tx = triple("mzc002002kqssyu",
                "cid", "vtest00001", "vid", "", "");
        String uriTx = MediaPlay.composeKnownUri(
                "txvideo://v.qq.com/VideoDetailActivity"
                        + "?isAutoPlay=1&cid={id}&vid={id2}",
                tx, "庆余年");
        System.out.println("compose_qqlive=" + uriTx);
        MediaPlay.MediaId yk = triple(
                "XNjUwMzM5MDkyNA==", "vid", "", "", "", "");
        String uriYk = MediaPlay.composeKnownUri(
                "youku://play?vid={id}", yk, "凡人修仙传");
        System.out.println("compose_youku=" + uriYk);
        MediaPlay.MediaId mg = triple("22104206",
                "videoId", "", "", "", "");
        String uriMg = MediaPlay.composeKnownUri(
                "imgotv://player?videoId={id}", mg,
                "酱油是什么");
        System.out.println("compose_mango=" + uriMg);
        MediaPlay.MediaId bi = triple("BV1xx411c7mD",
                "bvid", "", "", "", "");
        String uriBi = MediaPlay.composeKnownUri(
                "bilibili://video/{id}", bi, "白夜追凶");
        System.out.println("compose_bili=" + uriBi);
        MediaPlay.MediaId iqNoAid = triple(TVID, "tvid",
                "", "", CID, "cid");
        System.out.println("compose_iqiyi_noid2="
                + MediaPlay.composeKnownUri(
                        "iqiyi://mobile/player?tvid={id}&aid={id2}&cid={id3}",
                        iqNoAid, TITLE));
        MediaPlay.MediaId iqNoCid = triple(TVID, "tvid",
                AID, "aid", "", "");
        System.out.println("compose_iqiyi_noid3="
                + MediaPlay.composeKnownUri(
                        "iqiyi://mobile/player?tvid={id}&aid={id2}&cid={id3}",
                        iqNoCid, TITLE));
        // v1349: 腾讯只给 cid（&vid={id2} 整对摘掉）。
        MediaPlay.MediaId qqNoVid = triple(
                "mzc002002kqssyu", "cid", "", "", "", "");
        System.out.println("compose_qqlive_novid="
                + MediaPlay.composeKnownUri(
                        "txvideo://v.qq.com/VideoDetailActivity?isAutoPlay=1&cid={id}&vid={id2}",
                        qqNoVid, "现在就出发"));
        // (d2) 爱奇艺搜剧页内嵌 JSON 解析（报告真例＋
        // 去重＋无 displayName 跳过）。
        String iqBody = "[{\"albumId\":5697483204143901,"
                + "\"videoId\":4275243159971800,"
                + "\"channelId\":6,\"displayName\":\""
                + TITLE + "\",\"mainTitle\":\"第20261219期\"},"
                + "{\"albumId\":5697483204143901,"
                + "\"videoId\":4275243159971800,"
                + "\"channelId\":6,\"displayName\":\""
                + TITLE + "\"},"
                + "{\"albumId\":6206056351576301,"
                + "\"videoId\":5155219094921500,"
                + "\"channelId\":6,\"displayName\":"
                + "\"宇宙闪烁请注意第2季\"},"
                + "{\"albumId\":111,\"videoId\":222,"
                + "\"channelId\":6}]";
        List<WebIdLookup.Candidate> iqCands =
                WebIdLookup.parseIqiyi(iqBody);
        System.out.println("iqiyi_cands=" + iqCands.size());
        System.out.println("iqiyi_first_id="
                + (iqCands.isEmpty() ? "null"
                        : iqCands.get(0).id));
        System.out.println("iqiyi_first_id2="
                + (iqCands.isEmpty() ? "null"
                        : iqCands.get(0).id2));
        System.out.println("iqiyi_first_id3="
                + (iqCands.isEmpty() ? "null"
                        : iqCands.get(0).id3));
        System.out.println("iqiyi_first_title="
                + (iqCands.isEmpty() ? "null"
                        : iqCands.get(0).title));
        System.out.println("iqiyi_second_id="
                + (iqCands.size() < 2 ? "null"
                        : iqCands.get(1).id));
        // (d3) 优酷搜剧 API 解析（只留优酷源、无集节
        // 点的跳过；凡人修仙传第 1 集真 videoId）。
        String ykBody = "{\"pageComponentList\":["
                + "{\"commonData\":{\"sourceName\":\"优酷\","
                + "\"titleDTO\":{\"displayName\":\"凡人修仙传\"},"
                + "\"showId\":\"eaea48e7a4c746c7b62b\"},"
                + "\"componentMap\":{\"1035\":{\"data\":["
                + "{\"videoId\":\"XNjQ3MTc1MDYwMA==\","
                + "\"vid\":\"1617937650\","
                + "\"title\":\"凡人修仙传 01\"}]}}},"
                + "{\"commonData\":{\"sourceName\":\"bilibili\","
                + "\"titleDTO\":{\"displayName\":\"凡人修仙传\"},"
                + "\"showId\":\"fdadd8a4b7754932adda\"},"
                + "\"componentMap\":{\"1035\":{\"data\":["
                + "{\"videoId\":\"BVxxxxxxxxxx\","
                + "\"title\":\"凡人修仙传 01\"}]}}},"
                + "{\"commonData\":{\"sourceName\":\"优酷\","
                + "\"titleDTO\":{\"displayName\":\"凡人修仙传2\"},"
                + "\"showId\":\"aaeb1199768e4d349593\"},"
                + "\"componentMap\":{\"1052\":{\"data\":[]}}}]}";
        List<WebIdLookup.Candidate> ykCands =
                WebIdLookup.parseYouku(ykBody);
        System.out.println("youku_cands=" + ykCands.size());
        System.out.println("youku_first_id="
                + (ykCands.isEmpty() ? "null"
                        : ykCands.get(0).id));
        System.out.println("youku_first_title="
                + (ykCands.isEmpty() ? "null"
                        : ykCands.get(0).title));
        // (d4) pick 校验：回传第三 ID；编的 ID、标题
        // 不对都拒。
        String pickJson = "{\"title\":\"" + TITLE
                + "\",\"id\":\"" + TVID
                + "\",\"idKind\":\"tvid\",\"singer\":\"\"}";
        MediaPlay.MediaId picked =
                WebIdLookup.parseMediaPick(pickJson,
                        iqCands, TITLE, "");
        System.out.println("pick_iqiyi_id="
                + (picked == null ? "null" : picked.id));
        System.out.println("pick_iqiyi_id2="
                + (picked == null ? "null" : picked.id2));
        System.out.println("pick_iqiyi_id3="
                + (picked == null ? "null" : picked.id3));
        String fabJson = "{\"title\":\"" + TITLE
                + "\",\"id\":\"9999999999999999\","
                + "\"idKind\":\"tvid\",\"singer\":\"\"}";
        System.out.println("pick_fabricated="
                + WebIdLookup.parseMediaPick(fabJson,
                        iqCands, TITLE, ""));
        String misJson = "{\"title\":\"别的剧\",\"id\":\""
                + TVID + "\",\"idKind\":\"tvid\","
                + "\"singer\":\"\"}";
        System.out.println("pick_title_mismatch="
                + WebIdLookup.parseMediaPick(misJson,
                        iqCands, "别的剧", ""));
        // (d5) 链接里反提五家（多 ID 的全提）。
        System.out.println("extract_iqiyi="
                + fullIdOf(MediaPlay.extractIdFromUri(
                        uriIq)));
        System.out.println("extract_qqlive="
                + fullIdOf(MediaPlay.extractIdFromUri(
                        uriTx)));
        System.out.println("extract_youku="
                + fullIdOf(MediaPlay.extractIdFromUri(
                        uriYk)));
        System.out.println("extract_mango="
                + fullIdOf(MediaPlay.extractIdFromUri(
                        uriMg)));
        System.out.println("extract_bili="
                + fullIdOf(MediaPlay.extractIdFromUri(
                        uriBi)));
        // (d6) 武装＋会话报同一部 → 缓存整套三件；
        // 只带主键武装时从链接里补全二/三件。
        Map<String, Object> s1 = new HashMap<String, Object>();
        SharedPreferences p1 = fakePrefs(s1);
        MediaPlay.armPlayConfirm("video", TITLE, IQIYI,
                iq, uriIq);
        long t1 = System.currentTimeMillis();
        MediaPlay.checkPlayConfirm(p1, IQIYI, TITLE, null,
                true, t1 + 5000);
        System.out.println("arm_full_cached="
                + cachedFull(p1, "video", TITLE, IQIYI));
        System.out.println("arm_full_armed_after="
                + MediaPlay.hasArm());
        Map<String, Object> s2 = new HashMap<String, Object>();
        SharedPreferences p2 = fakePrefs(s2);
        MediaPlay.MediaId iqPrimary =
                new MediaPlay.MediaId(TVID, "tvid");
        MediaPlay.armPlayConfirm("video", TITLE, IQIYI,
                iqPrimary, uriIq);
        long t2 = System.currentTimeMillis();
        MediaPlay.checkPlayConfirm(p2, IQIYI, TITLE, null,
                true, t2 + 5000);
        System.out.println("arm_uri_cached="
                + cachedFull(p2, "video", TITLE, IQIYI));
        System.out.println("arm_uri_armed_after="
                + MediaPlay.hasArm());
        // (d7) 优酷 vid 尾部 = 只当填充认，中间的 = 仍不认；
        // 爱奇艺 cid 是 1 位数字，也认。
        System.out.println("plausible_cid="
                + MediaPlay.isPlausibleId("6"));
        System.out.println("plausible_youku_eq="
                + MediaPlay.isPlausibleId(
                        "XNjUwMzM5MDkyNA=="));
        System.out.println("plausible_mid_eq="
                + MediaPlay.isPlausibleId("abc=def"));
        System.out.println("plausible_short="
                + MediaPlay.isPlausibleId("ab"));
        System.out.println("plausible_slash="
                + MediaPlay.isPlausibleId("abc/def"));
        // (d8) 搜剧深链：爱奇艺只开搜索页（没有带关键
        // 词的链），其余三家带关键词。
        String kw = "凡人修仙传";
        String enc = URLEncoder.encode(kw, "UTF-8");
        System.out.println("search_iqiyi="
                + RecoCard.searchUriFor(IQIYI, kw));
        System.out.println("search_qqlive="
                + RecoCard.searchUriFor(QQLIVE, kw));
        System.out.println("search_youku="
                + RecoCard.searchUriFor(YOUKU, kw));
        System.out.println("search_mango="
                + RecoCard.searchUriFor(MANGO, kw));
        System.out.println("search_enc=" + enc);
        // (d9) 查 ID 支持面：视频三家有路，腾讯/芒果
        // 没有；汽水音乐也没有。
        System.out.println("supported_iqiyi="
                + WebIdLookup.supported(IQIYI, "video"));
        System.out.println("supported_youku="
                + WebIdLookup.supported(YOUKU, "video"));
        System.out.println("supported_bili="
                + WebIdLookup.supported(BILI, "video"));
        System.out.println("supported_qqlive="
                + WebIdLookup.supported(QQLIVE, "video"));
        System.out.println("supported_mango="
                + WebIdLookup.supported(MANGO, "video"));
        System.out.println("supported_qishui="
                + WebIdLookup.supported("com.luna.music",
                        "song"));
        // (e1) v1349: 从链接里抠视频 ID（真例）。
        System.out.println("url_tencent="
                + fullIdOf(MediaPlay.extractIdFromUrl(
                        "https://v.qq.com/x/cover/mzc002008mqkh7a/n4103wx1d5s.html")));
        System.out.println("url_tencent_cidonly="
                + fullIdOf(MediaPlay.extractIdFromUrl(
                        "https://v.qq.com/x/cover/mzc002002kqssyu.html")));
        System.out.println("url_mango="
                + fullIdOf(MediaPlay.extractIdFromUrl(
                        "https://www.mgtv.com/b/704061/22104206.html")));
        System.out.println("url_youku="
                + fullIdOf(MediaPlay.extractIdFromUrl(
                        "https://v.youku.com/v_show/id_XNjUwMzM5MDkyNA==.html")));
        System.out.println("url_youku_m="
                + fullIdOf(MediaPlay.extractIdFromUrl(
                        "https://m.youku.com/video/id_XNjQ3MTc1MDYwMA==.html")));
        System.out.println("url_bili="
                + fullIdOf(MediaPlay.extractIdFromUrl(
                        "https://www.bilibili.com/video/BV15Rpm6nEDo")));
        // 从抠出的 ID 合成直放链接（腾讯双 ID、芒果单 ID）。
        MediaPlay.MediaId txLink = MediaPlay.extractIdFromUrl(
                "https://v.qq.com/x/cover/mzc002008mqkh7a/n4103wx1d5s.html");
        System.out.println("url_tencent_compose="
                + MediaPlay.composeKnownUri(
                        "txvideo://v.qq.com/VideoDetailActivity?isAutoPlay=1&cid={id}&vid={id2}",
                        txLink, "现在就出发 第4季"));
        MediaPlay.MediaId mgLink = MediaPlay.extractIdFromUrl(
                "https://www.mgtv.com/b/704061/22104206.html");
        System.out.println("url_mango_compose="
                + MediaPlay.composeKnownUri(
                        "imgotv://player?videoId={id}",
                        mgLink, "现在就出发"));
        // (e2) v1349: 拒认（错 host、缺段、芒果非数字、
        // cid 形不对、爱奇艺 v_、b23 短链、芒果 /s/ 页）。
        System.out.println("url_wronghost="
                + MediaPlay.extractIdFromUrl(
                        "https://example.com/x/cover/mzc002008mqkh7a/n4103wx1d5s.html"));
        System.out.println("url_noseg="
                + MediaPlay.extractIdFromUrl(
                        "https://v.qq.com/x/cover/"));
        System.out.println("url_mango_bad="
                + MediaPlay.extractIdFromUrl(
                        "https://www.mgtv.com/b/704061/abc.html"));
        System.out.println("url_cid_bad="
                + MediaPlay.extractIdFromUrl(
                        "https://v.qq.com/x/cover/abc123/n4103wx1d5s.html"));
        System.out.println("url_iqiyi="
                + MediaPlay.extractIdFromUrl(
                        "https://m.iqiyi.com/v_19rrk4e0h8.html"));
        System.out.println("url_b23="
                + MediaPlay.extractIdFromUrl(
                        "https://b23.tv/abc1234"));
        System.out.println("url_mango_s="
                + MediaPlay.extractIdFromUrl(
                        "https://www.mgtv.com/s/19470534.html"));
        // (e3) v1349: DDG html 结果页解析（真形 stub）
        // ＋202 挑战页回 0 条；searchLink 只接腾讯视频。
        List<WebIdLookup.Candidate> ddg =
                WebIdLookup.parseDdg(DDG_BODY);
        System.out.println("ddg_cands=" + ddg.size());
        System.out.println("ddg_first="
                + (ddg.isEmpty() ? "null"
                        : ddg.get(0).id + "/" + ddg.get(0).idKind
                                + "/" + s(ddg.get(0).id2)));
        System.out.println("ddg_first_title="
                + (ddg.isEmpty() ? "null" : ddg.get(0).title));
        System.out.println("ddg_challenge="
                + WebIdLookup.parseDdg(DDG_CHALLENGE).size());
        WebIdLookup.LookupResult lrLink =
                WebIdLookup.searchLink("现在就出发 第4季",
                        QQLIVE, "video", new DdgStub());
        System.out.println("link_qqlive_route=" + lrLink.route);
        System.out.println("link_qqlive_cands="
                + lrLink.cands.size());
        System.out.println("link_qqlive_fail=" + lrLink.failWhy);
        WebIdLookup.LookupResult lrMango =
                WebIdLookup.searchLink("现在就出发 第4季",
                        MANGO, "video", new DdgStub());
        System.out.println("link_mango_fail=" + lrMango.failWhy);
        WebIdLookup.LookupResult lrSong =
                WebIdLookup.searchLink("退后",
                        "com.meizu.media.music", "song",
                        new DdgStub());
        System.out.println("link_song_fail=" + lrSong.failWhy);
        // (e4) v1349: AI 回包带封面地址——在候选里对得
        // 上才认，编的地址、DDG 跳转地址都拒。
        List<WebIdLookup.Candidate> ddgCands =
                new ArrayList<WebIdLookup.Candidate>();
        WebIdLookup.Candidate dc = new WebIdLookup.Candidate(
                "现在就出发第4季", "", "mzc002001bk7moh", "cid");
        ddgCands.add(dc);
        System.out.println("pick_url="
                + fullIdOf(WebIdLookup.parseMediaPick(
                        "{\"url\": \"https://v.qq.com/x/cover/mzc002001bk7moh.html\"}",
                        ddgCands, "现在就出发第4季", "")));
        System.out.println("pick_url_fake="
                + WebIdLookup.parseMediaPick(
                        "{\"url\": \"https://v.qq.com/x/cover/mzc002009999999.html\"}",
                        ddgCands, "现在就出发第4季", ""));
        System.out.println("pick_url_ddg="
                + WebIdLookup.parseMediaPick(
                        "{\"url\": \"https://duckduckgo.com/l/?uddg=https%3A%2F%2Fv.qq.com%2Fx%2Fcover%2Fmzc002001bk7moh.html\"}",
                        ddgCands, "现在就出发第4季", ""));
        // (e5) v1349: 扣链接待办（活、消费掉、过期、
        // 错包）。
        Map<String, Object> needStore =
                new HashMap<String, Object>();
        SharedPreferences needPrefs = fakePrefs(needStore);
        MediaPlay.noteLinkNeed(needPrefs, "video", QQLIVE,
                "现在就出发 第4季");
        String[] need1 = MediaPlay.takeLinkNeed(needPrefs,
                QQLIVE);
        System.out.println("need_live="
                + (need1 == null ? "null"
                        : need1[0] + "/" + need1[1]));
        System.out.println("need_consumed="
                + MediaPlay.takeLinkNeed(needPrefs, QQLIVE));
        System.out.println("need_wrongpkg="
                + MediaPlay.takeLinkNeed(needPrefs, MANGO));
        needStore.put("linkneed_" + MANGO,
                "video\n现在就出发 第4季\n"
                + (System.currentTimeMillis()
                        - 31 * 60 * 1000L));
        System.out.println("need_expired="
                + MediaPlay.takeLinkNeed(needPrefs, MANGO));
        // (e6) v1349: 搜索回落行（魅族只开搜索页、咪咕
        // 带关键词）与视频 host → 包名。
        System.out.println("search_meizu="
                + RecoCard.searchUriFor(
                        "com.meizu.media.music", "退后"));
        System.out.println("search_migu="
                + RecoCard.searchUriFor(
                        "cmccwm.mobilemusic", "退后"));
        System.out.println("pkgurl_qqlive="
                + RecoCard.pkgForUrl(
                        "https://v.qq.com/x/cover/mzc002008mqkh7a/n4103wx1d5s.html"));
        System.out.println("pkgurl_mango="
                + RecoCard.pkgForUrl(
                        "https://www.mgtv.com/b/704061/22104206.html"));
        System.out.println("pkgcover_qqlive="
                + WebIdLookup.pkgForCoverUrl(
                        "https://v.qq.com/x/cover/mzc002008mqkh7a/n4103wx1d5s.html"));
        System.out.println("pkgcover_mango="
                + WebIdLookup.pkgForCoverUrl(
                        "https://www.mgtv.com/b/704061/22104206.html"));
        System.out.println("V1348 FUNC OK");
    }
}
V1348TEST_EOF
JSON_JAR="$HOME/workspace/tools/test-libs/json-20240303.jar"
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -cp "$JSON_JAR:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  -d /tmp/bb1373-mediatest /tmp/bb1373-mediatest/Test1349.java \
  || { echo "ASSERT FAIL: v1348 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest:$JSON_JAR:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  com.chenan.flymebobo.Test1349 > /tmp/bb1373-mediatest/out1349.txt \
  || { echo "ASSERT FAIL: v1348 harness run failed"; exit 1; }
python3 - /tmp/bb1373-mediatest/out1349.txt <<'V1348FUNC_EOF'
import sys
lines = {}
for ln in open(sys.argv[1], encoding="utf-8").read().splitlines():
    if "=" in ln:
        k, v = ln.split("=", 1)
        lines[k.strip()] = v.strip()
def eq(k, want):
    got = lines.get(k)
    assert got == want, "v1348 func: %s must be %r, got %r" % (k, want, got)
    print("V1348 FUNC %s=%s OK" % (k, got))
# (d1) 五家直放模板按反编译报告真例合成（优酷 vid
# 尾部 == 编成 %3D%3D，App 读参时解回 =）。
eq("compose_iqiyi", "iqiyi://mobile/player?tvid=4275243159971800&aid=5697483204143901&cid=6")
eq("compose_qqlive", "txvideo://v.qq.com/VideoDetailActivity?isAutoPlay=1&cid=mzc002002kqssyu&vid=vtest00001")
eq("compose_youku", "youku://play?vid=XNjUwMzM5MDkyNA%3D%3D")
eq("compose_mango", "imgotv://player?videoId=22104206")
eq("compose_bili", "bilibili://video/BV1xx411c7mD")
eq("compose_iqiyi_noid2", "iqiyi://mobile/player?tvid=4275243159971800&cid=6")
eq("compose_iqiyi_noid3", "iqiyi://mobile/player?tvid=4275243159971800&aid=5697483204143901")
# v1349: 腾讯只给 cid 也要能放（&vid={id2} 整对摘掉）。
eq("compose_qqlive_novid", "txvideo://v.qq.com/VideoDetailActivity?isAutoPlay=1&cid=mzc002002kqssyu")
# (d2) 爱奇艺解析：去重＋无 displayName 跳过。
eq("iqiyi_cands", "2")
eq("iqiyi_first_id", "4275243159971800")
eq("iqiyi_first_id2", "5697483204143901")
eq("iqiyi_first_id3", "6")
eq("iqiyi_first_title", "奔跑吧大湾区篇")
eq("iqiyi_second_id", "5155219094921500")
# (d3) 优酷解析：只留优酷源、无集节点的跳过。
eq("youku_cands", "1")
eq("youku_first_id", "XNjQ3MTc1MDYwMA==")
eq("youku_first_title", "凡人修仙传")
# (d4) pick 校验：回传第三 ID；编的 ID、标题不对都拒。
eq("pick_iqiyi_id", "4275243159971800")
eq("pick_iqiyi_id2", "5697483204143901")
eq("pick_iqiyi_id3", "6")
eq("pick_fabricated", "null")
eq("pick_title_mismatch", "null")
# (d5) 链接里反提五家（多 ID 的全提；优酷 %3D%3D 解回 ==）。
eq("extract_iqiyi", "4275243159971800/tvid/5697483204143901/aid/6/cid")
eq("extract_qqlive", "mzc002002kqssyu/cid/vtest00001/vid//")
eq("extract_youku", "XNjUwMzM5MDkyNA==/vid////")
eq("extract_mango", "22104206/videoId////")
eq("extract_bili", "BV1xx411c7mD/bvid////")
# (d6) 武装＋证实：缓存整套三件；只带主键时从链接补全。
eq("arm_full_cached", "4275243159971800/tvid/5697483204143901/aid/6/cid")
eq("arm_full_armed_after", "false")
eq("arm_uri_cached", "4275243159971800/tvid/5697483204143901/aid/6/cid")
eq("arm_uri_armed_after", "false")
# (d7) 优酷 vid 尾部 = 只当填充认；爱奇艺 cid 1 位数字也认。
eq("plausible_cid", "true")
eq("plausible_youku_eq", "true")
eq("plausible_mid_eq", "false")
eq("plausible_short", "false")
eq("plausible_slash", "false")
# (d8) 搜剧深链：爱奇艺只开搜索页，其余三家带关键词。
eq("search_iqiyi", "iqiyi://mobile/search")
eq("search_qqlive", "txvideo://v.qq.com/SearchPagerActivity?redirectType=1&searchKey=%E5%87%A1%E4%BA%BA%E4%BF%AE%E4%BB%99%E4%BC%A0")
eq("search_youku", "youku://soku/searchresult?keyword=%E5%87%A1%E4%BA%BA%E4%BF%AE%E4%BB%99%E4%BC%A0")
eq("search_mango", "imgotv://search?keyword=%E5%87%A1%E4%BA%BA%E4%BF%AE%E4%BB%99%E4%BC%A0")
eq("search_enc", "%E5%87%A1%E4%BA%BA%E4%BF%AE%E4%BB%99%E4%BC%A0")
# (d9) 查 ID 支持面。
eq("supported_iqiyi", "true")
eq("supported_youku", "true")
eq("supported_bili", "true")
eq("supported_qqlive", "false")
eq("supported_mango", "false")
eq("supported_qishui", "false")
# (e1) v1349: 从链接里抠视频 ID（真例）＋合成直放链接。
eq("url_tencent", "mzc002008mqkh7a/cid/n4103wx1d5s/vid//")
eq("url_tencent_cidonly", "mzc002002kqssyu/cid////")
eq("url_mango", "22104206/videoId/704061/clipId//")
eq("url_youku", "XNjUwMzM5MDkyNA==/vid////")
eq("url_youku_m", "XNjQ3MTc1MDYwMA==/vid////")
eq("url_bili", "BV15Rpm6nEDo/bvid////")
eq("url_tencent_compose", "txvideo://v.qq.com/VideoDetailActivity?isAutoPlay=1&cid=mzc002008mqkh7a&vid=n4103wx1d5s")
eq("url_mango_compose", "imgotv://player?videoId=22104206")
# (e2) v1349: 拒认。
eq("url_wronghost", "null")
eq("url_noseg", "null")
eq("url_mango_bad", "null")
eq("url_cid_bad", "null")
eq("url_iqiyi", "null")
eq("url_b23", "null")
eq("url_mango_s", "null")
# (e3) v1349: DDG 解析＋searchLink 只接腾讯视频。
eq("ddg_cands", "1")
eq("ddg_first", "mzc002001bk7moh/cid/")
eq("ddg_first_title", "现在就出发第4季_综艺_高清完整版视频在线观看_腾讯视频")
eq("ddg_challenge", "0")
eq("link_qqlive_route", "ddg")
eq("link_qqlive_cands", "1")
eq("link_qqlive_fail", "")
eq("link_mango_fail", "unsupported")
eq("link_song_fail", "unsupported")
# (e4) v1349: AI 回包带封面地址——只认候选里有的。
eq("pick_url", "mzc002001bk7moh/cid////")
eq("pick_url_fake", "null")
eq("pick_url_ddg", "null")
# (e5) v1349: 扣链接待办（活、消费掉、过期、错包）。
eq("need_live", "video/现在就出发 第4季")
eq("need_consumed", "null")
eq("need_wrongpkg", "null")
eq("need_expired", "null")
# (e6) v1349: 搜索回落行与视频 host → 包名。
eq("search_meizu", "meizu-music://search")
eq("search_migu", "mgmusic://search-action?search_word=%E9%80%80%E5%90%8E")
eq("pkgurl_qqlive", "com.tencent.qqlive")
eq("pkgurl_mango", "com.hunantv.imgo.activity")
eq("pkgcover_qqlive", "com.tencent.qqlive")
eq("pkgcover_mango", "com.hunantv.imgo.activity")
print("V1348 FUNC video-templates+lookup+confirm OK")
V1348FUNC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1348 functional check failed"; exit 1; }
echo "v1348 functional assertions OK"
python3 - "$OUT" <<'V1348DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for good in ["iqiyi://mobile/player",
             "txvideo://v.qq.com/VideoDetailActivity",
             "youku://play?vid=",
             "imgotv://player?videoId=",
             "bilibili://video/",
             "SearchPagerActivity",
             "soku/searchresult",
             "videoplay_iqiyi",
             "videoplay_qqlive",
             "videoplay_youku",
             "videoplay_mango",
             "MediaPlay test search-card",
             "so.iqiyi.com/so/q_",
             "search.youku.com/api/search"]:
    assert good.encode("utf-8") in dex, "v1348 dex must contain: " + good
    print("V1348 DEX present=" + good + " OK")
V1348DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1348 dex check failed"; exit 1; }
echo "v1348 dex assertions OK"
python3 - "$OUT" <<'V1349DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for good in ["html.duckduckgo.com/html",
             "flymebobo_linkneed",
             "meizu-music://search",
             "mgmusic://search-action?search_word=",
             "MediaPlay link learned",
             "id=link"]:
    assert good.encode("utf-8") in dex, "v1349 dex must contain: " + good
    print("V1349 DEX present=" + good + " OK")
V1349DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1349 dex check failed"; exit 1; }
echo "v1349 dex assertions OK"
echo "v1351 functional assertions"
cat > /tmp/bb1373-mediatest/Test1351.java <<'V1351TEST_EOF'
package com.chenan.flymebobo;

import com.chenan.flymebobo.MediaPlay;
import com.chenan.flymebobo.RecoCard;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class Test1351 {
    static String s(String v) {
        return v == null ? "" : v;
    }

    static String sparesTitles(List<MediaPlay.Reco> spares) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < spares.size(); i++) {
            if (i > 0) sb.append("|");
            sb.append(s(spares.get(i).title));
        }
        return sb.toString();
    }

    static String sparesSingers(List<MediaPlay.Reco> spares) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < spares.size(); i++) {
            if (i > 0) sb.append("|");
            sb.append(s(spares.get(i).singer));
        }
        return sb.toString();
    }

    public static void main(String[] a) {
        // (f1) v1351: 批量推荐——主推＋备选 5 首（歌，带歌手）。
        MediaPlay.Reco r = MediaPlay.parseMediaReco(
                "{\"title\":\"退后\",\"singer\":\"周杰伦\","
                + "\"spares\":[{\"title\":\"夜曲\",\"singer\":\"周杰伦\"},"
                + "{\"title\":\"稻香\",\"singer\":\"周杰伦\"},"
                + "{\"title\":\"晴天\",\"singer\":\"周杰伦\"},"
                + "{\"title\":\"七里香\",\"singer\":\"周杰伦\"},"
                + "{\"title\":\"青花瓷\",\"singer\":\"周杰伦\"}]}");
        System.out.println("batch_main=" + (r == null ? "" : r.title));
        System.out.println("batch_main_singer=" + (r == null ? "" : r.singer));
        System.out.println("batch_spares_n=" + (r == null ? -1 : r.spares.size()));
        System.out.println("batch_spares=" + (r == null ? "" : sparesTitles(r.spares)));
        System.out.println("batch_spares_singers=" + (r == null ? "" : sparesSingers(r.spares)));
        // (f1b) 视频批量——主推＋备选 5 部＋media 电影。
        MediaPlay.Reco v = MediaPlay.parseMediaReco(
                "{\"title\":\"流浪地球\","
                + "\"spares\":[{\"title\":\"流浪地球2\"},{\"title\":\"独行月球\"},"
                + "{\"title\":\"长津湖\"},{\"title\":\"红海行动\"},{\"title\":\"战狼2\"}],"
                + "\"media\":\"电影\"}");
        System.out.println("video_main=" + (v == null ? "" : v.title));
        System.out.println("video_spares_n=" + (v == null ? -1 : v.spares.size()));
        System.out.println("video_spares=" + (v == null ? "" : sparesTitles(v.spares)));
        System.out.println("video_media=" + (v == null ? "" : v.media));
        // (f1c) 去重＋上限：备选里混着主推、同名重复、超 5 条——只留前 5 条干净的。
        MediaPlay.Reco d = MediaPlay.parseMediaReco(
                "{\"title\":\"退后\","
                + "\"spares\":[{\"title\":\"退后\"},{\"title\":\"夜曲\"},"
                + "{\"title\":\"夜曲\"},{\"title\":\"稻香\"},{\"title\":\"晴天\"},"
                + "{\"title\":\"七里香\"},{\"title\":\"青花瓷\"},{\"title\":\"告白气球\"}]}");
        System.out.println("dedupe_n=" + (d == null ? -1 : d.spares.size()));
        System.out.println("dedupe=" + (d == null ? "" : sparesTitles(d.spares)));
        // (f1d) 没有 spares / 形坏了——主推照样认，备选空。
        MediaPlay.Reco n = MediaPlay.parseMediaReco("{\"title\":\"退后\"}");
        System.out.println("nospares_n=" + (n == null ? -1 : n.spares.size()));
        System.out.println("nospares_main=" + (n == null ? "" : n.title));
        MediaPlay.Reco b = MediaPlay.parseMediaReco(
                "{\"title\":\"退后\",\"spares\":\"not-an-array\"}");
        System.out.println("badspares_n=" + (b == null ? -1 : b.spares.size()));
        System.out.println("badspares_main=" + (b == null ? "" : b.title));
        MediaPlay.Reco br = MediaPlay.parseMediaReco(
                "{\"title\":\"夜曲 [Live]\",\"spares\":[{\"title\":\"稻香 [Live版]\"}]}");
        System.out.println("bracket_main=" + (br == null ? "" : br.title));
        System.out.println("bracket_spare=" + (br == null || br.spares.isEmpty() ? "" : br.spares.get(0).title));
        // (f2) v1351: 备选队列编解码往返（中文＋副标题＋空格）＋取下一首顺序。
        List<MediaPlay.Reco> spares = new ArrayList<MediaPlay.Reco>();
        String[] ts = {"夜曲", "地球儀 - Spinning Globe", "稻香", "晴天", "七里香"};
        String[] sg = {"周杰伦", "米津玄師", "周杰伦", "周杰伦", "周杰伦"};
        for (int i = 0; i < ts.length; i++) {
            MediaPlay.Reco x = new MediaPlay.Reco(ts[i], null);
            x.singer = sg[i];
            spares.add(x);
        }
        String enc = MediaPlay.encodeSpares(spares, "");
        MediaPlay.SpareBatch dec = MediaPlay.decodeSpares(enc);
        System.out.println("codec_n=" + dec.spares.size());
        System.out.println("codec_titles=" + sparesTitles(dec.spares));
        System.out.println("codec_singers=" + sparesSingers(dec.spares));
        System.out.println("codec_media=" + dec.media);
        MediaPlay.SpareTake t1 = MediaPlay.takeSpare(enc);
        System.out.println("take1=" + (t1 == null ? "" : t1.spare.title));
        System.out.println("take1_left=" + (t1 == null ? -1 : t1.left));
        MediaPlay.SpareTake t2 = MediaPlay.takeSpare(t1.rest);
        System.out.println("take2=" + (t2 == null ? "" : t2.spare.title));
        System.out.println("take2_left=" + (t2 == null ? -1 : t2.left));
        MediaPlay.SpareTake t3 = MediaPlay.takeSpare(t2.rest);
        MediaPlay.SpareTake t4 = MediaPlay.takeSpare(t3.rest);
        MediaPlay.SpareTake t5 = MediaPlay.takeSpare(t4.rest);
        System.out.println("take5=" + (t5 == null ? "" : t5.spare.title));
        System.out.println("take5_left=" + (t5 == null ? -1 : t5.left));
        // 取完 5 条再取——空，触发补批。
        System.out.println("take_empty=" + (MediaPlay.takeSpare(t5.rest) == null));
        System.out.println("take_empty_str=" + (MediaPlay.takeSpare("") == null));
        // media 跟着队列走。
        String encM = MediaPlay.encodeSpares(spares, "电影");
        MediaPlay.SpareBatch decM = MediaPlay.decodeSpares(encM);
        System.out.println("codec_media_movie=" + decM.media);
        MediaPlay.SpareTake tm = MediaPlay.takeSpare(encM);
        System.out.println("take_media=" + (tm == null ? "" : tm.media));
        System.out.println("take_media_rest=" + (tm == null ? "" : MediaPlay.decodeSpares(tm.rest).media));
        // (f2b) 没得换时卡留着说的话——歌 / 剧 / 电影三句。
        System.out.println("nomore_song=" + MediaPlay.noMoreMessage("song", ""));
        System.out.println("nomore_drama=" + MediaPlay.noMoreMessage("video", "剧"));
        System.out.println("nomore_drama_default=" + MediaPlay.noMoreMessage("video", ""));
        System.out.println("nomore_movie=" + MediaPlay.noMoreMessage("video", "电影"));
        // (f3) v1351: 提示词要主推之外再多备 5 首/5 部；歌例带
        // singer，视频例不带 singer、带 media。
        MediaPlay.RecoCtx rc = new MediaPlay.RecoCtx();
        rc.concluded = true;
        rc.topStyle = "抒情流行";
        rc.topShare = 30;
        rc.titles = new ArrayList<String>(Arrays.asList("退后", "稻香"));
        rc.singers = new ArrayList<String>(Arrays.asList("周杰伦"));
        String p = MediaPlay.buildRecoPrompt("BASE", "song", rc, "QQ音乐",
                "com.meizu.media.music", "songmid",
                new ArrayList<String>(Arrays.asList("晴天")));
        System.out.println("prompt_spares5=" + p.contains("再多备 5 首同风格"));
        System.out.println("prompt_spares_key=" + p.contains("\"spares\""));
        int exCount = 0;
        int from = 0;
        while ((from = p.indexOf("{\"title\":\"", from)) >= 0) {
            exCount++;
            from += 1;
        }
        System.out.println("prompt_example_titles=" + exCount);
        System.out.println("prompt_example_singer=" + p.contains("\"singer\":\""));
        MediaPlay.RecoCtx rcv = new MediaPlay.RecoCtx();
        rcv.concluded = true;
        rcv.topStyle = "悬疑";
        rcv.topShare = 41;
        rcv.titles = new ArrayList<String>(Arrays.asList("白夜追凶"));
        String pv = MediaPlay.buildRecoPrompt("BASE", "video", rcv, "哔哩哔哩",
                "tv.danmaku.bili", "bvid", null);
        System.out.println("video_prompt_spares5=" + pv.contains("再多备 5 部同风格"));
        System.out.println("video_prompt_media=" + pv.contains("\"media\""));
        System.out.println("video_prompt_no_singer=" + !pv.contains("\"singer\""));
        // (f4) v1351: 备选走直放合成——从备选里取一首，拼出的
        // 链接就是那首歌的直放链接（不是主推的）。
        MediaPlay.Reco spareReco = MediaPlay.parseMediaReco(
                "{\"title\":\"退后\",\"id\":\"001L1lqm4UAdyo\",\"idKind\":\"songmid\"}");
        String mzTpl = MediaPlay.knownTemplate("com.meizu.media.music").template;
        System.out.println("spare_uri=" + MediaPlay.composeKnownUri(mzTpl, spareReco.mid, spareReco.title));
        // (f5) v1351: 备选没 ID 也不死——搜索回落行还在（点卡进
        // App 搜这首歌/这部剧，不续播错的）。
        System.out.println("spare_search_song=" + RecoCard.searchUriFor("com.meizu.media.music", "夜曲"));
        System.out.println("spare_search_qqlive=" + RecoCard.searchUriFor("com.tencent.qqlive", "凡人修仙传"));
        System.out.println("V1351 FUNC OK");
    }
}
V1351TEST_EOF
JSON_JAR="$HOME/workspace/tools/test-libs/json-20240303.jar"
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -cp "$JSON_JAR:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  -d /tmp/bb1373-mediatest /tmp/bb1373-mediatest/Test1351.java \
  || { echo "ASSERT FAIL: v1351 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest:$JSON_JAR:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  com.chenan.flymebobo.Test1351 > /tmp/bb1373-mediatest/out1351.txt \
  || { echo "ASSERT FAIL: v1351 harness run failed"; exit 1; }
python3 - /tmp/bb1373-mediatest/out1351.txt <<'V1351FUNC_EOF'
import sys
lines = {}
for ln in open(sys.argv[1], encoding="utf-8").read().splitlines():
    if "=" in ln:
        k, v = ln.split("=", 1)
        lines[k.strip()] = v.strip()
def eq(k, want):
    got = lines.get(k)
    assert got == want, "v1351 func: %s must be %r, got %r" % (k, want, got)
    print("V1351 FUNC %s=%s OK" % (k, got))
# (f1) 批量推荐：主推＋备选 5 首；视频备选 5 部＋media。
eq("batch_main", "退后")
eq("batch_main_singer", "周杰伦")
eq("batch_spares_n", "5")
eq("batch_spares", "夜曲|稻香|晴天|七里香|青花瓷")
eq("batch_spares_singers", "周杰伦|周杰伦|周杰伦|周杰伦|周杰伦")
eq("video_main", "流浪地球")
eq("video_spares_n", "5")
eq("video_spares", "流浪地球2|独行月球|长津湖|红海行动|战狼2")
eq("video_media", "电影")
eq("dedupe_n", "5")
eq("dedupe", "夜曲|稻香|晴天|七里香|青花瓷")
eq("nospares_n", "0")
eq("nospares_main", "退后")
eq("badspares_n", "0")
eq("badspares_main", "退后")
eq("bracket_main", "夜曲 [Live]")
eq("bracket_spare", "稻香 [Live版]")
# (f2) 编解码往返＋取下一首顺序＋取完触发补批＋media 跟着走。
eq("codec_n", "5")
eq("codec_titles", "夜曲|地球儀 - Spinning Globe|稻香|晴天|七里香")
eq("codec_singers", "周杰伦|米津玄師|周杰伦|周杰伦|周杰伦")
eq("codec_media", "")
eq("take1", "夜曲")
eq("take1_left", "4")
eq("take2", "地球儀 - Spinning Globe")
eq("take2_left", "3")
eq("take5", "七里香")
eq("take5_left", "0")
eq("take_empty", "true")
eq("take_empty_str", "true")
eq("codec_media_movie", "电影")
eq("take_media", "电影")
eq("take_media_rest", "电影")
eq("nomore_song", "今天同风格的新歌就这一首了")
eq("nomore_drama", "今天同风格的新剧就这一部了")
eq("nomore_drama_default", "今天同风格的新剧就这一部了")
eq("nomore_movie", "今天同风格的新电影就这一部了")
# (f3) 提示词：主推之外再多备 5 首/5 部；歌例 6 个 title
# （主推＋5 备选）、带 singer；视频例不带 singer、带 media。
eq("prompt_spares5", "true")
eq("prompt_spares_key", "true")
eq("prompt_example_titles", "6")
eq("prompt_example_singer", "true")
eq("video_prompt_spares5", "true")
eq("video_prompt_media", "true")
eq("video_prompt_no_singer", "true")
# (f4) 备选走直放合成；(f5) 备选没 ID 搜索回落行还在。
eq("spare_uri", "meizu-music://qqmusiclite?action=play_music&songmid=001L1lqm4UAdyo")
eq("spare_search_song", "meizu-music://search")
eq("spare_search_qqlive", "txvideo://v.qq.com/SearchPagerActivity?redirectType=1&searchKey=%E5%87%A1%E4%BA%BA%E4%BF%AE%E4%BB%99%E4%BC%A0")
print("V1351 FUNC batch-spares+queue+prompt+fallback OK")
V1351FUNC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1351 functional check failed"; exit 1; }
echo "v1351 functional assertions OK"
# v1351 fixes functional assertions（Test1351，JVM）：
# (g1) isKnownMusicPkg：Facebook 假音乐包认不出，
# 魅族/QQ/网易认得出；(g2) anchorLineFor 三种拼法＋
# 空值；(g3) 兜底风格提示词：结论行无「占 0%」，锚
# 点行在；(g4) 真结论占比行还在（回归）。
cat > /tmp/bb1373-mediatest/Test1351.java <<'V1351TEST_EOF'
package com.chenan.flymebobo;

import com.chenan.flymebobo.MediaPlay;
import com.chenan.flymebobo.RecoCard;
import java.util.ArrayList;
import java.util.Arrays;

public class Test1351 {
    public static void main(String[] args) {
        // (g1) v1351 fix1: only MUSIC_PKGS counts as music.
        System.out.println("music_fb=" + RecoCard.isKnownMusicPkg("com.facebook.aura"));
        System.out.println("music_meizu=" + RecoCard.isKnownMusicPkg("com.meizu.media.music"));
        System.out.println("music_qq=" + RecoCard.isKnownMusicPkg("com.tencent.qqmusic"));
        System.out.println("music_netease=" + RecoCard.isKnownMusicPkg("com.netease.cloudmusic"));
        System.out.println("music_null=" + RecoCard.isKnownMusicPkg(null));
        System.out.println("music_empty=" + RecoCard.isKnownMusicPkg(""));
        System.out.println("music_bili=" + RecoCard.isKnownMusicPkg("tv.danmaku.bili"));
        // (g2) v1351 fix2: anchor line composition.
        System.out.println("anchor_drama=" + MediaPlay.anchorLineFor("video", "白夜追凶", "悬疑犯罪", ""));
        System.out.println("anchor_movie=" + MediaPlay.anchorLineFor("video", "流浪地球", "科幻", "电影"));
        System.out.println("anchor_song=" + MediaPlay.anchorLineFor("song", "退后", "抒情流行", ""));
        System.out.println("anchor_no_style=" + MediaPlay.anchorLineFor("video", "白夜追凶", "", ""));
        System.out.println("anchor_no_name=" + MediaPlay.anchorLineFor("video", "", "悬疑犯罪", ""));
        System.out.println("anchor_null=" + MediaPlay.anchorLineFor("video", null, "悬疑犯罪", ""));
        // (g3) v1351 fix2: fallback-style prompt (concluded,
        // share 0, no titles) + anchor line on the card.
        MediaPlay.RecoCtx rc = new MediaPlay.RecoCtx();
        rc.concluded = true;
        rc.topStyle = "悬疑犯罪";
        rc.topShare = 0;
        rc.titles = new ArrayList<String>();
        rc.anchorLine = MediaPlay.anchorLineFor("video", "白夜追凶", "悬疑犯罪", "");
        String p = MediaPlay.buildRecoPrompt("BASE", "video", rc, "哔哩哔哩",
                "tv.danmaku.bili", "bvid", null);
        System.out.println("prompt_fallback_style=" + p.contains("他现在追剧的风格是悬疑犯罪。"));
        System.out.println("prompt_no_zero_pct=" + !p.contains("占0%"));
        System.out.println("prompt_anchor=" + p.contains("像《白夜追凶》这样的悬疑犯罪剧，再推一部。"));
        // (g3b) same, song side.
        MediaPlay.RecoCtx rcs = new MediaPlay.RecoCtx();
        rcs.concluded = true;
        rcs.topStyle = "抒情流行";
        rcs.topShare = 0;
        rcs.titles = new ArrayList<String>();
        String ps = MediaPlay.buildRecoPrompt("BASE", "song", rcs, "QQ音乐",
                "com.meizu.media.music", "songmid", null);
        System.out.println("prompt_song_style=" + ps.contains("他现在听歌的风格是抒情流行。"));
        System.out.println("prompt_song_no_zero=" + !ps.contains("占0%"));
        // (g4) regression: a real concluded style keeps its share.
        MediaPlay.RecoCtx rcr = new MediaPlay.RecoCtx();
        rcr.concluded = true;
        rcr.topStyle = "悬疑";
        rcr.topShare = 41;
        rcr.titles = new ArrayList<String>(Arrays.asList("白夜追凶"));
        String pr = MediaPlay.buildRecoPrompt("BASE", "video", rcr, "哔哩哔哩",
                "tv.danmaku.bili", "bvid", null);
        System.out.println("prompt_real_share=" + pr.contains("占41%"));
        System.out.println("V1351 FUNC OK");
    }
}
V1351TEST_EOF
JSON_JAR="$HOME/workspace/tools/test-libs/json-20240303.jar"
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -cp "$JSON_JAR:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  -d /tmp/bb1373-mediatest /tmp/bb1373-mediatest/Test1351.java \
  || { echo "ASSERT FAIL: v1351 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest:$JSON_JAR:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  com.chenan.flymebobo.Test1351 > /tmp/bb1373-mediatest/out1351.txt \
  || { echo "ASSERT FAIL: v1351 harness run failed"; exit 1; }
python3 - /tmp/bb1373-mediatest/out1351.txt <<'V1351FUNC_EOF'
import sys
lines = {}
for ln in open(sys.argv[1], encoding="utf-8").read().splitlines():
    if "=" in ln:
        k, v = ln.split("=", 1)
        lines[k.strip()] = v.strip()
def eq(k, want):
    got = lines.get(k)
    assert got == want, "v1351 func: %s must be %r, got %r" % (k, want, got)
    print("V1351 FUNC %s=%s OK" % (k, got))
# (g1) music table membership.
eq("music_fb", "false")
eq("music_meizu", "true")
eq("music_qq", "true")
eq("music_netease", "true")
eq("music_null", "false")
eq("music_empty", "false")
eq("music_bili", "false")
# (g2) anchor lines.
eq("anchor_drama", "像《白夜追凶》这样的悬疑犯罪剧，再推一部。")
eq("anchor_movie", "像《流浪地球》这样的科幻电影，再推一部。")
eq("anchor_song", "像《退后》这样的抒情流行歌，再推一首。")
eq("anchor_no_style", "")
eq("anchor_no_name", "")
eq("anchor_null", "")
# (g3) fallback prompt: style line without "占 0%", anchor present.
eq("prompt_fallback_style", "true")
eq("prompt_no_zero_pct", "true")
eq("prompt_anchor", "true")
eq("prompt_song_style", "true")
eq("prompt_song_no_zero", "true")
# (g4) real conclusion keeps its share.
eq("prompt_real_share", "true")
print("V1351 FUNC music-gate+anchor+prompt OK")
V1351FUNC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1351 functional check failed"; exit 1; }
echo "v1351 fixes functional assertions OK"
# v1352 fixes functional assertions（Test1352，JVM）：
# (h1) 批次下限：计数／够不够 5 个／合并去重＋上限 5／
# 补问句；(h2) 纠错句；(h3) 常听歌手 top 2 次＋30 天窗；
# (h4) 连点去重记账（2 分钟 TTL、过期清）；(h5) 挑歌
# 校验回归：歌手对不上绝不给 ID（小恋曲是徐良的，
# 不是本兮的）。
cat > /tmp/bb1373-mediatest/Test1352.java <<'V1352TEST_EOF'
package com.chenan.flymebobo;

import com.chenan.flymebobo.MediaPlay;
import com.chenan.flymebobo.WebIdLookup;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class Test1352 {
    static MediaPlay.Reco reco(String title, String... spares) {
        MediaPlay.Reco r = new MediaPlay.Reco(title, null);
        for (String s : spares) {
            MediaPlay.Reco sp = new MediaPlay.Reco(s, null);
            r.spares.add(sp);
        }
        return r;
    }
    public static void main(String[] args) {
        // (h1) batch floor.
        System.out.println("batch_null=" + MediaPlay.batchCount(null));
        System.out.println("batch_short_null=" + MediaPlay.batchShort(null));
        MediaPlay.Reco r2 = reco("A", "B");
        System.out.println("batch_2=" + MediaPlay.batchCount(r2));
        System.out.println("batch_short_2=" + MediaPlay.batchShort(r2));
        MediaPlay.Reco r4 = reco("A", "B", "C", "D");
        System.out.println("batch_4=" + MediaPlay.batchCount(r4));
        System.out.println("batch_short_4=" + MediaPlay.batchShort(r4));
        MediaPlay.Reco r5 = reco("A", "B", "C", "D", "E");
        System.out.println("batch_5=" + MediaPlay.batchCount(r5));
        System.out.println("batch_short_5=" + MediaPlay.batchShort(r5));
        // merge: extra title becomes a spare; dup + cap.
        MediaPlay.Reco main = reco("A", "B", "C");
        MediaPlay.Reco extra = reco("D", "E", "B", "F");
        int added = MediaPlay.mergeBatch(main, extra);
        System.out.println("merge_added=" + added);
        System.out.println("merge_total=" + MediaPlay.batchCount(main));
        StringBuilder sb = new StringBuilder();
        for (MediaPlay.Reco s : main.spares) sb.append(s.title).append("|");
        System.out.println("merge_spares=" + sb.toString());
        // merge: full batch takes nothing more.
        MediaPlay.Reco full = reco("A", "B", "C", "D", "E", "F");
        MediaPlay.Reco extra2 = reco("G", "H");
        System.out.println("merge_full_added=" + MediaPlay.mergeBatch(full, extra2));
        System.out.println("merge_full_total=" + MediaPlay.batchCount(full));
        // merge: extra title == main title skipped.
        MediaPlay.Reco dupTitle = reco("A", "B");
        MediaPlay.Reco extra3 = reco("A", "C");
        System.out.println("merge_duptitle_added=" + MediaPlay.mergeBatch(dupTitle, extra3));
        // fill line.
        System.out.println("fill_song3=" + MediaPlay.batchFillLine(true, 3));
        System.out.println("fill_video4=" + MediaPlay.batchFillLine(false, 4));
        System.out.println("fill_full=" + MediaPlay.batchFillLine(true, 5));
        // (h2) correction line.
        System.out.println("corr_song=" + MediaPlay.correctPairLine("song", "小恋曲", "本兮"));
        System.out.println("corr_video=" + MediaPlay.correctPairLine("video", "白夜追凶", ""));
        System.out.println("corr_empty=" + MediaPlay.correctPairLine("song", "", "本兮"));
        // (h3) top artists from played rows.
        SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        long now = System.currentTimeMillis();
        String today = df.format(new Date(now));
        String old = df.format(new Date(now - 40L * 86400000L));
        List<String[]> rows = new ArrayList<String[]>();
        rows.add(new String[]{today, "退后", "周杰伦"});
        rows.add(new String[]{today, "晴天", "周杰伦"});
        rows.add(new String[]{today, "七里香", "周杰伦"});
        rows.add(new String[]{today, "小恋曲", "徐良"});
        rows.add(new String[]{today, "坏女孩", "徐良"});
        rows.add(new String[]{today, "怎么办我爱你", "本兮"});
        rows.add(new String[]{old, "浮夸", "陈奕迅"});
        rows.add(new String[]{old, "十年", "陈奕迅"});
        rows.add(new String[]{today, "无名歌", ""});
        List<String> top = MediaPlay.topPlayedArtists(rows, now);
        StringBuilder tb = new StringBuilder();
        for (String a : top) tb.append(a).append("|");
        System.out.println("top_artists=" + tb.toString());
        System.out.println("top_empty=" + MediaPlay.topPlayedArtists(new ArrayList<String[]>(), now).size());
        // (h4) next-swap dedupe.
        String c0 = "";
        System.out.println("swap_empty=" + MediaPlay.nextSwapHas(c0, "card1", "绿色", now));
        String c1 = MediaPlay.nextSwapAdd(c0, "card1", "绿色", now);
        System.out.println("swap_has=" + MediaPlay.nextSwapHas(c1, "card1", "绿色", now + 5000));
        System.out.println("swap_other_spare=" + MediaPlay.nextSwapHas(c1, "card1", "红色", now + 5000));
        System.out.println("swap_other_card=" + MediaPlay.nextSwapHas(c1, "card2", "绿色", now + 5000));
        System.out.println("swap_expired=" + MediaPlay.nextSwapHas(c1, "card1", "绿色", now + 130000));
        String c2 = MediaPlay.nextSwapAdd(c1, "card1", "红色", now + 10000);
        System.out.println("swap_second=" + MediaPlay.nextSwapHas(c2, "card1", "红色", now + 15000));
        System.out.println("swap_first_kept=" + MediaPlay.nextSwapHas(c2, "card1", "绿色", now + 15000));
        // expired line pruned on add.
        String cOld = MediaPlay.nextSwapAdd("", "card9", "旧", now - 200000);
        String c3 = MediaPlay.nextSwapAdd(cOld, "card1", "绿色", now);
        System.out.println("swap_pruned=" + !MediaPlay.nextSwapHas(c3, "card9", "旧", now));
        System.out.println("swap_pruned_new=" + MediaPlay.nextSwapHas(c3, "card1", "绿色", now));
        // (h5) pick validation: wrong singer never yields a link.
        List<WebIdLookup.Candidate> cands = new ArrayList<WebIdLookup.Candidate>();
        cands.add(new WebIdLookup.Candidate("小恋曲", "徐良", "001zdQWd4bD3CF", "songmid"));
        cands.add(new WebIdLookup.Candidate("小恋曲", "群星", "00abc123", "songmid"));
        cands.add(new WebIdLookup.Candidate("恋曲", "徐良", "00def456", "songmid"));
        MediaPlay.MediaId mWrong = WebIdLookup.parseMediaPick("{\"id\":\"001zdQWd4bD3CF\"}", cands, "小恋曲", "本兮");
        System.out.println("pick_wrong_singer=" + (mWrong == null ? "null" : mWrong.id));
        MediaPlay.MediaId mRight = WebIdLookup.parseMediaPick("{\"id\":\"001zdQWd4bD3CF\"}", cands, "小恋曲", "徐良");
        System.out.println("pick_right_singer=" + (mRight == null ? "null" : mRight.id));
        MediaPlay.MediaId mFake = WebIdLookup.parseMediaPick("{\"id\":\"99999999999999\"}", cands, "小恋曲", "徐良");
        System.out.println("pick_fake_id=" + (mFake == null ? "null" : mFake.id));
        System.out.println("V1352 FUNC OK");
    }
}
V1352TEST_EOF
JSON_JAR="$HOME/workspace/tools/test-libs/json-20240303.jar"
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -cp "$JSON_JAR:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  -d /tmp/bb1373-mediatest /tmp/bb1373-mediatest/Test1352.java \
  || { echo "ASSERT FAIL: v1352 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest:$JSON_JAR:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  com.chenan.flymebobo.Test1352 > /tmp/bb1373-mediatest/out1352.txt \
  || { echo "ASSERT FAIL: v1352 harness run failed"; exit 1; }
python3 - /tmp/bb1373-mediatest/out1352.txt <<'V1352FUNC_EOF'
import sys
lines = {}
for ln in open(sys.argv[1], encoding="utf-8").read().splitlines():
    if "=" in ln:
        k, v = ln.split("=", 1)
        lines[k.strip()] = v.strip()
def eq(k, want):
    got = lines.get(k)
    assert got == want, "v1352 func: %s must be %r, got %r" % (k, want, got)
    print("V1352 FUNC %s=%s OK" % (k, got))
# (h1) batch floor: main + spares total, floor 5.
eq("batch_null", "0")
eq("batch_short_null", "true")
eq("batch_2", "2")
eq("batch_short_2", "true")
eq("batch_4", "4")
eq("batch_short_4", "true")
eq("batch_5", "5")
eq("batch_short_5", "false")
# merge: D/E/F added, B dup skipped, cap 5 spares.
eq("merge_added", "3")
eq("merge_total", "6")
eq("merge_spares", "B|C|D|E|F|")
eq("merge_full_added", "0")
eq("merge_full_total", "6")
eq("merge_duptitle_added", "1")
# fill line carries the gap; full batch asks nothing.
eq("fill_song3", "这次只给出了 3 首，还差 2 首才够 5 首，再补 2 首同风格、没听过也没跳过的作备选（不要重复上面已给的，不要编造）。")
eq("fill_video4", "这次只给出了 4 部，还差 1 部才够 5 部，再补 1 部同风格、没看过也没跳过的作备选（不要重复上面已给的，不要编造）。")
eq("fill_full", "")
# (h2) correction line names the wrong pair, bans the repeat.
eq("corr_song", "注意：上一次推荐的《小恋曲》歌手错了（平台搜索里找不到本兮唱的《小恋曲》），这次只推荐你确定歌名和歌手都对得上的歌，不要重复推荐《小恋曲》。")
eq("corr_video", "注意：上一次推荐的《白夜追凶》在平台搜索里找不到，这次只推荐你确定名字对得上的剧或电影，不要重复推荐《白夜追凶》。")
eq("corr_empty", "")
# (h3) top artists: 30-day window, >=2 plays; 1 play and
# 40-day-old rows and empty artists drop out.
eq("top_artists", "周杰伦|徐良|")
eq("top_empty", "0")
# (h4) dedupe: same card+spare within TTL hits, others miss,
# expired misses, add prunes expired lines.
eq("swap_empty", "false")
eq("swap_has", "true")
eq("swap_other_spare", "false")
eq("swap_other_card", "false")
eq("swap_expired", "false")
eq("swap_second", "true")
eq("swap_first_kept", "true")
eq("swap_pruned", "true")
eq("swap_pruned_new", "true")
# (h5) pick validation: wrong singer -> no id; right singer
# -> the id; invented id not in candidates -> no id.
eq("pick_wrong_singer", "null")
eq("pick_right_singer", "001zdQWd4bD3CF")
eq("pick_fake_id", "null")
print("V1352 FUNC batch+correct+top+dedupe+pick OK")
V1352FUNC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1352 functional check failed"; exit 1; }
echo "v1352 functional assertions OK"
# v1357 fixes functional assertions（Test1357，JVM）：
# (k1) 本地挑：歌要标题＋歌手都对得上；剧只认标题，
# 「第几集」后缀也认；错歌手／无候选／编的 ID 都不认；
# 苹果双 ID／爱奇艺三 ID 原样带回；先挑到的排前面。
# (k6) 核验解析：只认 {"ok":true/false}，空/非 JSON/
# 没 ok 键都回 null。(k7) 核验提示词：带推荐标题＋歌手
# 与挑好的那一个候选。(k8) 文本比对：同类＋标题归一化
# 相等才算一样。
cat > /tmp/bb1373-mediatest/Test1357.java <<'V1357TEST_EOF'
package com.chenan.flymebobo;

import com.chenan.flymebobo.MediaPlay;
import com.chenan.flymebobo.WebIdLookup;
import java.util.ArrayList;
import java.util.List;

public class Test1357 {
    static String idOf(MediaPlay.MediaId m) {
        return m == null ? "null" : m.id;
    }
    static String bStr(Boolean b) {
        return b == null ? "null" : b.toString();
    }
    /** 桩：B 站前两次 412、第三次 200 带候选。 */
    static final class Bili412ThenOk implements WebIdLookup.Fetcher {
        int calls = 0;
        @Override
        public WebIdLookup.FetchOut fetch(String url,
                String referer, String postBody) {
            calls++;
            WebIdLookup.FetchOut o =
                    new WebIdLookup.FetchOut();
            if (calls < 3) {
                o.code = 412;
                o.body = "";
                return o;
            }
            o.code = 200;
            o.body = "{\"code\":0,\"data\":{\"result\":["
                    + "{\"bvid\":\"BV1op421S7yc\",\"title\":\"沉默的真相\",\"author\":\"白夜剧组\"}]}}";
            return o;
        }
    }
    /** 桩：永远 412。 */
    static final class Bili412Always implements WebIdLookup.Fetcher {
        int calls = 0;
        @Override
        public WebIdLookup.FetchOut fetch(String url,
                String referer, String postBody) {
            calls++;
            WebIdLookup.FetchOut o =
                    new WebIdLookup.FetchOut();
            o.code = 412;
            o.body = "";
            return o;
        }
    }
    public static void main(String[] args) {
        // (k1) song: title + singer must both match.
        List<WebIdLookup.Candidate> cands = new ArrayList<WebIdLookup.Candidate>();
        cands.add(new WebIdLookup.Candidate("小恋曲", "徐良", "001zdQWd4bD3CF", "songmid"));
        cands.add(new WebIdLookup.Candidate("小恋曲", "群星", "00abc123", "songmid"));
        cands.add(new WebIdLookup.Candidate("恋曲", "徐良", "00def456", "songmid"));
        System.out.println("local_right=" + idOf(WebIdLookup.pickMediaIdLocally(cands, "小恋曲", "徐良")));
        System.out.println("local_wrong_singer=" + idOf(WebIdLookup.pickMediaIdLocally(cands, "小恋曲", "本兮")));
        System.out.println("local_no_singer_want=" + idOf(WebIdLookup.pickMediaIdLocally(cands, "小恋曲", "")));
        System.out.println("local_empty=" + idOf(WebIdLookup.pickMediaIdLocally(new ArrayList<WebIdLookup.Candidate>(), "小恋曲", "徐良")));
        System.out.println("local_null=" + idOf(WebIdLookup.pickMediaIdLocally(null, "小恋曲", "徐良")));
        // shared validation still rejects a wrong singer through the AI pick path.
        MediaPlay.MediaId mWrong = WebIdLookup.parseMediaPick("{\"id\":\"001zdQWd4bD3CF\"}", cands, "小恋曲", "本兮");
        System.out.println("pick_wrong_singer=" + idOf(mWrong));
        MediaPlay.MediaId mRight = WebIdLookup.parseMediaPick("{\"id\":\"001zdQWd4bD3CF\"}", cands, "小恋曲", "徐良");
        System.out.println("pick_right_singer=" + idOf(mRight));
        // (k2) subtitle stripped before matching.
        List<WebIdLookup.Candidate> sub = new ArrayList<WebIdLookup.Candidate>();
        sub.add(new WebIdLookup.Candidate("地球儀 - Spinning Globe", "米津玄師", "002bU7ju4SNQKn", "songmid"));
        System.out.println("local_subtitle=" + idOf(WebIdLookup.pickMediaIdLocally(sub, "地球儀", "米津玄師")));
        // (k3) video: title only; episode suffix still counts.
        List<WebIdLookup.Candidate> vid = new ArrayList<WebIdLookup.Candidate>();
        vid.add(new WebIdLookup.Candidate("无证之罪", "", "BV15Rpm6nEDo", "bvid"));
        vid.add(new WebIdLookup.Candidate("白夜追凶", "", "BV1xx", "bvid"));
        System.out.println("local_drama=" + idOf(WebIdLookup.pickMediaIdLocally(vid, "无证之罪", "")));
        System.out.println("local_drama_ep=" + idOf(WebIdLookup.pickMediaIdLocally(vid, "无证之罪第3集", "")));
        System.out.println("local_drama_miss=" + idOf(WebIdLookup.pickMediaIdLocally(vid, "沉默的真相", "")));
        // (k4) first match wins when two candidates match.
        List<WebIdLookup.Candidate> two = new ArrayList<WebIdLookup.Candidate>();
        two.add(new WebIdLookup.Candidate("退后", "周杰伦", "001L1lqm4UAdyo", "songmid"));
        two.add(new WebIdLookup.Candidate("退后", "周杰伦", "00other", "songmid"));
        System.out.println("local_first=" + idOf(WebIdLookup.pickMediaIdLocally(two, "退后", "周杰伦")));
        // (k5) Apple dual id / iQIYI triple id pass through.
        List<WebIdLookup.Candidate> ap = new ArrayList<WebIdLookup.Candidate>();
        WebIdLookup.Candidate apc = new WebIdLookup.Candidate("稻香", "周杰伦", "12345", "trackId");
        apc.id2 = "67890";
        apc.idKind2 = "collectionId";
        ap.add(apc);
        MediaPlay.MediaId mAp = WebIdLookup.pickMediaIdLocally(ap, "稻香", "周杰伦");
        System.out.println("local_apple=" + idOf(mAp) + "/" + (mAp == null ? "null" : mAp.id2));
        List<WebIdLookup.Candidate> iq = new ArrayList<WebIdLookup.Candidate>();
        WebIdLookup.Candidate iqc = new WebIdLookup.Candidate("狂飙", "", "tvid1", "tvid");
        iqc.id2 = "aid2";
        iqc.idKind2 = "aid";
        iqc.id3 = "6";
        iqc.idKind3 = "cid";
        iq.add(iqc);
        MediaPlay.MediaId mIq = WebIdLookup.pickMediaIdLocally(iq, "狂飙", "");
        System.out.println("local_iqiyi=" + idOf(mIq) + "/" + (mIq == null ? "null" : mIq.id2) + "/" + (mIq == null ? "null" : mIq.id3));
        // (k6) verify reply parsing: only {"ok":true/false} counts.
        System.out.println("verify_ok_true=" + bStr(WebIdLookup.parseMediaVerify("{\"ok\":true}")));
        System.out.println("verify_ok_false=" + bStr(WebIdLookup.parseMediaVerify("{\"ok\":false}")));
        System.out.println("verify_ok_space=" + bStr(WebIdLookup.parseMediaVerify("{\"ok\": true}")));
        System.out.println("verify_ok_fence=" + bStr(WebIdLookup.parseMediaVerify("```json\n{\"ok\":true}\n```")));
        System.out.println("verify_ok_empty=" + bStr(WebIdLookup.parseMediaVerify("{}")));
        System.out.println("verify_ok_blank=" + bStr(WebIdLookup.parseMediaVerify("")));
        System.out.println("verify_ok_null=" + bStr(WebIdLookup.parseMediaVerify(null)));
        System.out.println("verify_ok_pickshape=" + bStr(WebIdLookup.parseMediaVerify("{\"id\":\"001zdQWd4bD3CF\"}")));
        // (k7) verify prompt carries the wanted title/singer and the one picked candidate.
        String vp = WebIdLookup.buildVerifyPrompt("BASE", "song", "小恋曲", "徐良", cands.get(0));
        System.out.println("verify_prompt_song=" + (vp.contains("《小恋曲》") && vp.contains("徐良") && vp.contains("001zdQWd4bD3CF") && vp.contains("songmid")));
        String vpv = WebIdLookup.buildVerifyPrompt("BASE", "video", "无证之罪", "", vid.get(0));
        System.out.println("verify_prompt_video=" + (vpv.contains("《无证之罪》") && vpv.contains("BV15Rpm6nEDo") && !vpv.contains("歌手：")));
        // (k8) text-identity dedupe: same kind + normalized title only.
        System.out.println("sametext_same=" + MediaPlay.sameRecoText("song", "绿色", "song", "绿色"));
        System.out.println("sametext_punct=" + MediaPlay.sameRecoText("song", "《绿色》", "song", "绿色"));
        System.out.println("sametext_diff=" + MediaPlay.sameRecoText("song", "绿色", "song", "稻香"));
        System.out.println("sametext_kind=" + MediaPlay.sameRecoText("song", "绿色", "video", "绿色"));
        System.out.println("sametext_empty=" + MediaPlay.sameRecoText("song", "", "song", ""));
        System.out.println("sametext_null=" + MediaPlay.sameRecoText("song", null, "song", "绿色"));
        // (k9) v1357: B 站 412 隔 2 秒重试，最多 3 次；别的平台不重试。
        Bili412ThenOk ok412 = new Bili412ThenOk();
        WebIdLookup.LookupResult lrBi = WebIdLookup.search("沉默的真相", "", "tv.danmaku.bili", "video", ok412);
        System.out.println("bili_retry_cands=" + lrBi.cands.size());
        System.out.println("bili_retry_id=" + (lrBi.cands.isEmpty() ? "" : lrBi.cands.get(0).id));
        System.out.println("bili_retry_attempts=" + lrBi.attempts);
        System.out.println("bili_retry_calls=" + ok412.calls);
        System.out.println("bili_retry_route=" + lrBi.route);
        Bili412Always all412 = new Bili412Always();
        WebIdLookup.LookupResult lrFail = WebIdLookup.search("余罪", "", "tv.danmaku.bili", "video", all412);
        System.out.println("bili_fail_cands=" + lrFail.cands.size());
        System.out.println("bili_fail_attempts=" + lrFail.attempts);
        System.out.println("bili_fail_calls=" + all412.calls);
        System.out.println("bili_fail_why=" + lrFail.failWhy);
        Bili412Always qq412 = new Bili412Always();
        WebIdLookup.LookupResult lrQq = WebIdLookup.search("退后", "周杰伦", "com.meizu.media.music", "song", qq412);
        System.out.println("qq_412_attempts=" + lrQq.attempts);
        System.out.println("qq_412_calls=" + qq412.calls);
        System.out.println("V1357 FUNC OK");
    }
}
V1357TEST_EOF
JSON_JAR="$HOME/workspace/tools/test-libs/json-20240303.jar"
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -cp "$JSON_JAR:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  -d /tmp/bb1373-mediatest /tmp/bb1373-mediatest/Test1357.java \
  || { echo "ASSERT FAIL: v1357 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest:$JSON_JAR:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  com.chenan.flymebobo.Test1357 > /tmp/bb1373-mediatest/out1357.txt \
  || { echo "ASSERT FAIL: v1357 harness run failed"; exit 1; }
python3 - /tmp/bb1373-mediatest/out1357.txt <<'V1357FUNC_EOF'
import sys
out = open(sys.argv[1], encoding="utf-8").read()
d = {}
for ln in out.splitlines():
    if "=" in ln:
        k, v = ln.split("=", 1)
        d[k.strip()] = v.strip()
def eq(k, want):
    assert d.get(k) == want, "v1357 func: " + k + " want " + want + " got " + d.get(k)
eq("local_right", "001zdQWd4bD3CF")
eq("local_wrong_singer", "null")
eq("local_no_singer_want", "001zdQWd4bD3CF")
eq("local_empty", "null")
eq("local_null", "null")
eq("pick_wrong_singer", "null")
eq("pick_right_singer", "001zdQWd4bD3CF")
eq("local_subtitle", "002bU7ju4SNQKn")
eq("local_drama", "BV15Rpm6nEDo")
eq("local_drama_ep", "BV15Rpm6nEDo")
eq("local_drama_miss", "null")
eq("local_first", "001L1lqm4UAdyo")
eq("local_apple", "12345/67890")
eq("local_iqiyi", "tvid1/aid2/6")
# (k6) verify reply parsing.
eq("verify_ok_true", "true")
eq("verify_ok_false", "false")
eq("verify_ok_space", "true")
eq("verify_ok_fence", "true")
eq("verify_ok_empty", "null")
eq("verify_ok_blank", "null")
eq("verify_ok_null", "null")
eq("verify_ok_pickshape", "null")
# (k7) verify prompt assembly.
eq("verify_prompt_song", "true")
eq("verify_prompt_video", "true")
# (k8) text-identity dedupe.
eq("sametext_same", "true")
eq("sametext_punct", "true")
eq("sametext_diff", "false")
eq("sametext_kind", "false")
eq("sametext_empty", "false")
eq("sametext_null", "false")
# (k9) bili 412 retry.
eq("bili_retry_cands", "1")
eq("bili_retry_id", "BV1op421S7yc")
eq("bili_retry_attempts", "3")
eq("bili_retry_calls", "3")
eq("bili_retry_route", "bili-search")
eq("bili_fail_cands", "0")
eq("bili_fail_attempts", "3")
eq("bili_fail_calls", "3")
eq("bili_fail_why", "http-412")
eq("qq_412_attempts", "1")
eq("qq_412_calls", "1")
print("V1357 FUNC local-pick OK")
V1357FUNC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1357 functional check failed"; exit 1; }
echo "v1357 functional assertions OK"
# v1358 fixes functional assertions（Test1358，JVM）：
# InfoParse.isKnownInfoKind / rekeyInfoCardKind：本地卡与
# AI 卡改种类时 id/fp 换前缀；前缀对不上只改种类；
# null/空种类不改。
cat > /tmp/bb1373-mediatest/Test1358.java <<'V1358TEST_EOF'
package com.chenan.flymebobo;

public class Test1358 {
    public static void main(String[] args) {
        System.out.println("known_train=" + InfoParse.isKnownInfoKind("train"));
        System.out.println("known_bill=" + InfoParse.isKnownInfoKind("bill"));
        System.out.println("known_vcode=" + InfoParse.isKnownInfoKind("vcode"));
        System.out.println("known_empty=" + InfoParse.isKnownInfoKind(""));
        System.out.println("known_null=" + InfoParse.isKnownInfoKind(null));
        InfoParse.Card c = new InfoParse.Card();
        c.kind = "train";
        c.id = "train:G1234|1710000000000";
        c.fp = "train|G1234|1710000000000";
        InfoParse.rekeyInfoCardKind(c, "flight");
        System.out.println("rekey_local_kind=" + c.kind);
        System.out.println("rekey_local_id=" + c.id);
        System.out.println("rekey_local_fp=" + c.fp);
        InfoParse.Card a = new InfoParse.Card();
        a.kind = "courier";
        a.id = "ai:courier:SF123|0";
        a.fp = "ai|courier|顺丰速运|0";
        InfoParse.rekeyInfoCardKind(a, "ticket");
        System.out.println("rekey_ai_kind=" + a.kind);
        System.out.println("rekey_ai_id=" + a.id);
        System.out.println("rekey_ai_fp=" + a.fp);
        InfoParse.Card m = new InfoParse.Card();
        m.kind = "movie";
        m.id = "custom:xxx";
        m.fp = "custom|xxx";
        InfoParse.rekeyInfoCardKind(m, "show");
        System.out.println("rekey_nomatch_kind=" + m.kind);
        System.out.println("rekey_nomatch_id=" + m.id);
        System.out.println("rekey_nomatch_fp=" + m.fp);
        InfoParse.rekeyInfoCardKind(null, "train");
        InfoParse.rekeyInfoCardKind(c, "");
        InfoParse.rekeyInfoCardKind(c, null);
        System.out.println("rekey_nullsafe=ok");
    }
}
V1358TEST_EOF
JSON_JAR="$HOME/workspace/tools/test-libs/json-20240303.jar"
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -cp "$JSON_JAR:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  -d /tmp/bb1373-mediatest /tmp/bb1373-mediatest/Test1358.java \
  || { echo "ASSERT FAIL: v1358 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest:$JSON_JAR:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  com.chenan.flymebobo.Test1358 > /tmp/bb1373-mediatest/out1358.txt \
  || { echo "ASSERT FAIL: v1358 harness run failed"; exit 1; }
python3 - /tmp/bb1373-mediatest/out1358.txt <<'V1358FUNC_EOF'
import sys
out = open(sys.argv[1], encoding="utf-8").read()
d = {}
for ln in out.splitlines():
    if "=" in ln:
        k, v = ln.split("=", 1)
        d[k.strip()] = v.strip()
def eq(k, want):
    assert d.get(k) == want, "v1358 func: " + k + " want " + want + " got " + d.get(k)
eq("known_train", "true")
eq("known_bill", "true")
eq("known_vcode", "false")
eq("known_empty", "false")
eq("known_null", "false")
eq("rekey_local_kind", "flight")
eq("rekey_local_id", "flight:G1234|1710000000000")
eq("rekey_local_fp", "flight|G1234|1710000000000")
eq("rekey_ai_kind", "ticket")
eq("rekey_ai_id", "ai:ticket:SF123|0")
eq("rekey_ai_fp", "ai|ticket|顺丰速运|0")
eq("rekey_nomatch_kind", "show")
eq("rekey_nomatch_id", "custom:xxx")
eq("rekey_nomatch_fp", "custom|xxx")
eq("rekey_nullsafe", "ok")
print("V1358 FUNC rekey OK")
V1358FUNC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1358 functional check failed"; exit 1; }
echo "v1358 functional assertions OK"
# v1359 fixes functional assertions（Test1359，JVM）：
# MediaPlay.filterSparesForCard：卡自己的标题不算备选，
# 同标题归一化去重，最多留 max 条；空/空表返回空表。
# MediaPlay.refillInflightLine / refillInflightFresh /
# refillInflightPrune：行格式「卡 id \t 毫秒时间戳」，
# 120 秒内新鲜、到点失效、卡 id 不对不算、未来时间戳
# 不算、坏行不算；剪枝只留新鲜行。
cat > /tmp/bb1373-mediatest/Test1359.java <<'V1359TEST_EOF'
package com.chenan.flymebobo;

import java.util.ArrayList;
import java.util.List;

public class Test1359 {
    private static String joinTitles(List<MediaPlay.Reco> rs) {
        StringBuilder sb = new StringBuilder();
        for (MediaPlay.Reco r : rs) {
            if (sb.length() > 0) sb.append(",");
            sb.append(r.title);
        }
        return sb.toString();
    }
    private static MediaPlay.Reco reco(String title) {
        MediaPlay.Reco r = new MediaPlay.Reco();
        r.title = title;
        return r;
    }
    public static void main(String[] args) {
        List<MediaPlay.Reco> verified = new ArrayList<>();
        verified.add(reco("七里香"));
        verified.add(reco("稻香"));
        verified.add(reco("春が灯り"));
        verified.add(reco("稻香 "));
        verified.add(reco("简单爱"));
        List<MediaPlay.Reco> out = MediaPlay.filterSparesForCard(
                verified, "song", "春が灯り", 5);
        System.out.println("spares_all=" + joinTitles(out));
        List<MediaPlay.Reco> out2 = MediaPlay.filterSparesForCard(
                verified, "song", "春が灯り", 2);
        System.out.println("spares_max2=" + joinTitles(out2));
        List<MediaPlay.Reco> out3 = MediaPlay.filterSparesForCard(
                new ArrayList<MediaPlay.Reco>(), "song", "春が灯り", 5);
        System.out.println("spares_empty=" + out3.size());
        List<MediaPlay.Reco> out4 = MediaPlay.filterSparesForCard(
                null, "song", "春が灯り", 5);
        System.out.println("spares_null=" + out4.size());
        List<MediaPlay.Reco> out5 = MediaPlay.filterSparesForCard(
                verified, "video", "春が灯り", 5);
        System.out.println("spares_video=" + joinTitles(out5));
        String line = MediaPlay.refillInflightLine("card1", 1000L);
        System.out.println("inflight_line=" + line);
        System.out.println("inflight_fresh60=" + MediaPlay.refillInflightFresh("card1\t1000", "card1", 1000L + 60000L));
        System.out.println("inflight_fresh120=" + MediaPlay.refillInflightFresh("card1\t1000", "card1", 1000L + 120000L));
        System.out.println("inflight_wrongid=" + MediaPlay.refillInflightFresh("card1\t1000", "card2", 1000L + 60000L));
        System.out.println("inflight_bad=" + MediaPlay.refillInflightFresh("garbage", "card1", 1000L));
        System.out.println("inflight_future=" + MediaPlay.refillInflightFresh("card1\t9999999999999", "card1", 1000L));
        String pruned = MediaPlay.refillInflightPrune("card1\t1000\ncard2\t1000\ncard3\tbad", 1000L + 60000L);
        System.out.println("inflight_prune=" + pruned.replace("\n", ","));
        System.out.println("inflight_line_empty=" + MediaPlay.refillInflightLine("", 1000L));
    }
}
V1359TEST_EOF
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -cp "$JSON_JAR:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  -d /tmp/bb1373-mediatest /tmp/bb1373-mediatest/Test1359.java \
  || { echo "ASSERT FAIL: v1359 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest:$JSON_JAR:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  com.chenan.flymebobo.Test1359 > /tmp/bb1373-mediatest/out1359.txt \
  || { echo "ASSERT FAIL: v1359 harness run failed"; exit 1; }
python3 - /tmp/bb1373-mediatest/out1359.txt <<'V1359FUNC_EOF'
import sys
out = open(sys.argv[1], encoding="utf-8").read()
d = {}
for ln in out.splitlines():
    if "=" in ln:
        k, v = ln.split("=", 1)
        d[k.strip()] = v.strip()
def eq(k, want):
    assert d.get(k) == want, "v1359 func: " + k + " want " + want + " got " + d.get(k)
eq("spares_all", "七里香,稻香,简单爱")
eq("spares_max2", "七里香,稻香")
eq("spares_empty", "0")
eq("spares_null", "0")
eq("spares_video", "七里香,稻香,简单爱")
eq("inflight_line", "card1\t1000")
eq("inflight_fresh60", "true")
eq("inflight_fresh120", "false")
eq("inflight_wrongid", "false")
eq("inflight_bad", "false")
eq("inflight_future", "false")
eq("inflight_prune", "card1\t1000,card2\t1000")
eq("inflight_line_empty", "")
print("V1359 FUNC spares+inflight OK")
V1359FUNC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1359 functional check failed"; exit 1; }
echo "v1359 functional assertions OK"
# v1360 fixes functional assertions（Test1360，JVM）：
# AgentSwap.pickChatStreamMethod：对四份真实方法表
# （13.0.82 openai.j、13.0.87 openai.j、13.0.97
# openai.k 为正、13.0.97 openai.j lambda 为负）只挑
# 出 a，不挑 invoke / 返回 int 的 i / 返回 String
# 的 j；findCloseMethod 只在有 close 的类上找到
# close；describeClientMethods 列出方法表。
mkdir -p /tmp/bb1373-mediatest/d7 /tmp/bb1373-mediatest/kotlinx/coroutines/flow /tmp/bb1373-mediatest/kotlin/coroutines/jvm/internal /tmp/bb1373-mediatest/io/ktor/client /tmp/bb1373-mediatest/Xh /tmp/bb1373-mediatest/N6 /tmp/bb1373-mediatest/com/flyme/agentos/llm/api/model /tmp/bb1373-mediatest/com/flyme/agentos/llm/impl/openai
cat > /tmp/bb1373-mediatest/d7/i.java <<'V1360STUB_EOF'
package d7;
public class i {
    public com.flyme.agentos.llm.api.model.ChatCaller f;
}
V1360STUB_EOF
cat > /tmp/bb1373-mediatest/d7/j.java <<'V1360STUB_EOF'
package d7;
public class j {
    public com.flyme.agentos.llm.api.model.ChatCaller f;
}
V1360STUB_EOF
cat > /tmp/bb1373-mediatest/d7/c0.java <<'V1360STUB_EOF'
package d7;
public class c0 {
}
V1360STUB_EOF
cat > /tmp/bb1373-mediatest/kotlinx/coroutines/flow/h.java <<'V1360STUB_EOF'
package kotlinx.coroutines.flow;
public class h {
}
V1360STUB_EOF
cat > /tmp/bb1373-mediatest/kotlinx/coroutines/flow/i.java <<'V1360STUB_EOF'
package kotlinx.coroutines.flow;
public class i {
}
V1360STUB_EOF
cat > /tmp/bb1373-mediatest/kotlin/coroutines/jvm/internal/ContinuationImpl.java <<'V1360STUB_EOF'
package kotlin.coroutines.jvm.internal;
public class ContinuationImpl {
}
V1360STUB_EOF
cat > /tmp/bb1373-mediatest/io/ktor/client/b.java <<'V1360STUB_EOF'
package io.ktor.client;
public class b {
}
V1360STUB_EOF
cat > /tmp/bb1373-mediatest/Xh/q.java <<'V1360STUB_EOF'
package Xh;
public class q {
}
V1360STUB_EOF
cat > /tmp/bb1373-mediatest/Xh/w.java <<'V1360STUB_EOF'
package Xh;
public class w {
}
V1360STUB_EOF
cat > /tmp/bb1373-mediatest/N6/p.java <<'V1360STUB_EOF'
package N6;
public class p {
}
V1360STUB_EOF
cat > /tmp/bb1373-mediatest/com/flyme/agentos/llm/api/model/ChatCaller.java <<'V1360STUB_EOF'
package com.flyme.agentos.llm.api.model;
public enum ChatCaller {
    AGENT_CHAT,
    QUICKPASS_SUMMARY,
    CONTEXT_COMPRESS,
    IMAGE_EDIT,
    IMAGE_GENERATE,
    MEMORY_EXTRACT
}
V1360STUB_EOF
cat > /tmp/bb1373-mediatest/com/flyme/agentos/llm/impl/openai/J82.java <<'V1360STUB_EOF'
package com.flyme.agentos.llm.impl.openai;
public class J82 {
    public kotlinx.coroutines.flow.h a(d7.i r) { return null; }
    public d7.c0 b() { return null; }
    public Object c(d7.i r, kotlin.coroutines.jvm.internal.ContinuationImpl cont) { return null; }
    public void close() { }
    public String j(d7.i r) { return null; }
    public static Object d(J82 c, kotlinx.coroutines.flow.i f, d7.i r, io.ktor.client.b k, kotlin.coroutines.jvm.internal.ContinuationImpl cont) { return null; }
    public static Xh.q e(J82 c) { return null; }
    public static N6.p g(J82 c) { return null; }
    public static int h(J82 c, Xh.w w) { return 0; }
    public static int i(Xh.w w) { return 0; }
}
V1360STUB_EOF
cat > /tmp/bb1373-mediatest/com/flyme/agentos/llm/impl/openai/J87.java <<'V1360STUB_EOF'
package com.flyme.agentos.llm.impl.openai;
public class J87 {
    public kotlinx.coroutines.flow.h a(d7.j r) { return null; }
    public d7.c0 b() { return null; }
    public Object c(d7.j r, kotlin.coroutines.jvm.internal.ContinuationImpl cont) { return null; }
    public void close() { }
    public String j(d7.j r) { return null; }
    public static Object d(J87 c, kotlinx.coroutines.flow.i f, d7.j r, io.ktor.client.b k, kotlin.coroutines.jvm.internal.ContinuationImpl cont) { return null; }
    public static Xh.q e(J87 c) { return null; }
    public static N6.p g(J87 c) { return null; }
    public static int h(J87 c, Xh.w w) { return 0; }
    public static int i(Xh.w w) { return 0; }
}
V1360STUB_EOF
cat > /tmp/bb1373-mediatest/com/flyme/agentos/llm/impl/openai/K97.java <<'V1360STUB_EOF'
package com.flyme.agentos.llm.impl.openai;
public class K97 {
    public kotlinx.coroutines.flow.h a(d7.j r) { return null; }
    public d7.c0 b() { return null; }
    public Object c(d7.j r, kotlin.coroutines.jvm.internal.ContinuationImpl cont) { return null; }
    public void close() { }
    public String j(d7.j r) { return null; }
    public static Object d(K97 c, kotlinx.coroutines.flow.i f, d7.j r, io.ktor.client.b k, kotlin.coroutines.jvm.internal.ContinuationImpl cont) { return null; }
    public static Xh.q e(K97 c) { return null; }
    public static N6.p g(K97 c) { return null; }
    public static int h(K97 c, Xh.w w) { return 0; }
    public static int i(Xh.w w) { return 0; }
}
V1360STUB_EOF
cat > /tmp/bb1373-mediatest/com/flyme/agentos/llm/impl/openai/J97.java <<'V1360STUB_EOF'
package com.flyme.agentos.llm.impl.openai;
public class J97 {
    public Object invoke(Object o) { return null; }
}
V1360STUB_EOF
cat > /tmp/bb1373-mediatest/Test1360.java <<'V1360TEST_EOF'
package com.chenan.flymebobo;
import java.lang.reflect.Method;
import com.flyme.agentos.llm.impl.openai.J82;
import com.flyme.agentos.llm.impl.openai.J87;
import com.flyme.agentos.llm.impl.openai.K97;
import com.flyme.agentos.llm.impl.openai.J97;
public class Test1360 {
    private static String pick(Class<?> c) {
        Method m = AgentSwap.pickChatStreamMethod(c);
        return m == null ? "null" : m.getName();
    }
    private static String close(Class<?> c) {
        Method m = AgentSwap.findCloseMethod(c);
        return m == null ? "null" : m.getName();
    }
    public static void main(String[] args) {
        System.out.println("pick_82=" + pick(J82.class));
        System.out.println("pick_87=" + pick(J87.class));
        System.out.println("pick_97k=" + pick(K97.class));
        System.out.println("pick_97j=" + pick(J97.class));
        System.out.println("close_82=" + close(J82.class));
        System.out.println("close_87=" + close(J87.class));
        System.out.println("close_97k=" + close(K97.class));
        System.out.println("close_97j=" + close(J97.class));
        System.out.println("desc_82=" + AgentSwap.describeClientMethods(J82.class));
        System.out.println("desc_87=" + AgentSwap.describeClientMethods(J87.class));
        System.out.println("desc_97k=" + AgentSwap.describeClientMethods(K97.class));
        System.out.println("desc_97j=" + AgentSwap.describeClientMethods(J97.class));
        System.out.println("desc_null=" + AgentSwap.describeClientMethods(null));
    }
}
V1360TEST_EOF
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -cp "/tmp/bb1373-stubs:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1373-mediatest \
  /tmp/bb1373-mediatest/Test1360.java \
  /tmp/bb1373-mediatest/d7/*.java \
  /tmp/bb1373-mediatest/kotlinx/coroutines/flow/*.java \
  /tmp/bb1373-mediatest/kotlin/coroutines/jvm/internal/*.java \
  /tmp/bb1373-mediatest/io/ktor/client/*.java \
  /tmp/bb1373-mediatest/Xh/*.java \
  /tmp/bb1373-mediatest/N6/*.java \
  /tmp/bb1373-mediatest/com/flyme/agentos/llm/api/model/*.java \
  /tmp/bb1373-mediatest/com/flyme/agentos/llm/impl/openai/*.java \
  || { echo "ASSERT FAIL: v1360 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  com.chenan.flymebobo.Test1360 > /tmp/bb1373-mediatest/out1360.txt \
  || { echo "ASSERT FAIL: v1360 harness run failed"; exit 1; }
python3 - /tmp/bb1373-mediatest/out1360.txt <<'V1360FUNC_EOF'
import sys
out = open(sys.argv[1], encoding="utf-8").read()
d = {}
for ln in out.splitlines():
    if "=" in ln:
        k, v = ln.split("=", 1)
        d[k.strip()] = v.strip()
def eq(k, want):
    assert d.get(k) == want, "v1360 func: " + k + " want " + want + " got " + d.get(k)
def has(k, want):
    assert want in d.get(k, ""), "v1360 func: " + k + " must contain " + want + " got " + d.get(k)
eq("pick_82", "a")
eq("pick_87", "a")
eq("pick_97k", "a")
eq("pick_97j", "null")
eq("close_82", "close")
eq("close_87", "close")
eq("close_97k", "close")
eq("close_97j", "null")
eq("desc_null", "null")
has("desc_82", "a(d7.i)kotlinx.coroutines.flow.h")
has("desc_82", "c(d7.i,kotlin.coroutines.jvm.internal.ContinuationImpl)java.lang.Object")
has("desc_87", "a(d7.j)kotlinx.coroutines.flow.h")
has("desc_97k", "a(d7.j)kotlinx.coroutines.flow.h")
has("desc_97k", "j(d7.j)java.lang.String")
has("desc_97j", "invoke(java.lang.Object)java.lang.Object")
print("V1360 FUNC pick+close+describe OK")
V1360FUNC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1360 functional check failed"; exit 1; }
echo "v1360 functional assertions OK"
# v1361 functional assertions（Test1361，JVM）：归一化
# 真值表——别名（美团外卖→美团）与歌名去歌手（同一首歌只留一条）。
cat > /tmp/bb1373-mediatest/Test1361.java <<'V1361TEST_EOF'
package com.chenan.flymebobo;
public class Test1361 {
    public static void main(String[] args) {
        System.out.println("canon_app_wm=" + XinyuEnh.canonicalHabitTitle("美团外卖", "常用APP"));
        System.out.println("canon_app_m=" + XinyuEnh.canonicalHabitTitle("美团", "常用APP"));
        System.out.println("canon_app_m2=" + XinyuEnh.canonicalHabitTitle("常用APP：美团外卖", "常用APP"));
        System.out.println("canon_song_dash=" + XinyuEnh.canonicalHabitTitle("广东爱情故事 - 广东雨神", "常听"));
        System.out.println("canon_song_paren=" + XinyuEnh.canonicalHabitTitle("广东爱情故事（广东雨神）", "常听"));
        System.out.println("canon_song_plain=" + XinyuEnh.canonicalHabitTitle("广东爱情故事", "常听"));
        System.out.println("canon_song_lemon=" + XinyuEnh.canonicalHabitTitle("Lemon（米津玄師）", "常听"));
        System.out.println("canon_song_dao=" + XinyuEnh.canonicalHabitTitle("稻香", "常听"));
        System.out.println("alias_wm=" + XinyuEnh.aliasBareName("美团外卖", "常用APP"));
        System.out.println("alias_wm_other=" + XinyuEnh.aliasBareName("美团外卖", "常买"));
        System.out.println("strip_dash=" + XinyuEnh.stripSongSinger("广东爱情故事 - 广东雨神"));
        System.out.println("strip_paren=" + XinyuEnh.stripSongSinger("Lemon（米津玄師）"));
        System.out.println("strip_plain=" + XinyuEnh.stripSongSinger("稻香"));
        System.out.println("norm_eq=" + XinyuEnh.normTitle(XinyuEnh.canonicalHabitTitle("广东爱情故事 - 广东雨神", "常听")).equals(XinyuEnh.normTitle(XinyuEnh.canonicalHabitTitle("广东爱情故事", "常听"))));
        System.out.println("norm_eq_app=" + XinyuEnh.normTitle(XinyuEnh.canonicalHabitTitle("美团外卖", "常用APP")).equals(XinyuEnh.normTitle(XinyuEnh.canonicalHabitTitle("美团", "常用APP"))));
    }
}
V1361TEST_EOF
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -cp "/tmp/bb1373-stubs:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1373-mediatest \
  /tmp/bb1373-mediatest/Test1361.java \
  || { echo "ASSERT FAIL: v1361 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  com.chenan.flymebobo.Test1361 > /tmp/bb1373-mediatest/out1361.txt \
  || { echo "ASSERT FAIL: v1361 harness run failed"; exit 1; }
python3 - /tmp/bb1373-mediatest/out1361.txt <<'V1361FUNC_EOF'
import sys
out = open(sys.argv[1], encoding="utf-8").read()
d = {}
for ln in out.splitlines():
    if "=" in ln:
        k, v = ln.split("=", 1)
        d[k.strip()] = v.strip()
def eq(k, want):
    assert d.get(k) == want, "v1361 func: " + k + " want " + want + " got " + d.get(k)
eq("canon_app_wm", "常用APP：美团")
eq("canon_app_m", "常用APP：美团")
eq("canon_app_m2", "常用APP：美团")
eq("canon_song_dash", "常听：广东爱情故事")
eq("canon_song_paren", "常听：广东爱情故事")
eq("canon_song_plain", "常听：广东爱情故事")
eq("canon_song_lemon", "常听：Lemon")
eq("canon_song_dao", "常听：稻香")
eq("alias_wm", "美团")
eq("alias_wm_other", "美团外卖")
eq("strip_dash", "广东爱情故事")
eq("strip_paren", "Lemon")
eq("strip_plain", "稻香")
eq("norm_eq", "true")
eq("norm_eq_app", "true")
print("V1361 FUNC alias+singer+norm OK")
V1361FUNC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1361 functional check failed"; exit 1; }
echo "v1361 functional assertions OK"
# v1364 functional assertions（Test1364，JVM，LedgerNotify 纯逻辑）：
# 预览 8 条示例逐条验本地识别：拼多多 ¥9.60（状态词已
# 剥掉、本地直接提对）、美团通知微信付（发通知的 App
# 不等于付款平台）、支付宝 ¥18.50、银行短信、同店同价
# 时间不同（本地只提时间、不判重）、点击领取 ¥9.63、
# 火锅券 ¥23.90（suspect）、退款 ¥70.00（半句话店名
# 不合格）、零钱提现（skip）、无金额、非付款聊天、
# 付款时间提取、六类分类、垃圾店名判定。AI 判重合不在
# JVM 里验（走源码断言 + 真机验点）。
cat > /tmp/bb1373-mediatest/Test1364.java <<'V1364TEST_EOF'
package com.chenan.flymebobo;
public class Test1364 {
    static void p(String k, Object v) {
        System.out.println(k + "=" + v);
    }
    static void loc(String pre, LedgerNotify.Local l) {
        if (l == null) {
            p(pre + "_null", "true");
            return;
        }
        p(pre + "_null", "false");
        p(pre + "_status", l.status);
        p(pre + "_kind", l.kind);
        p(pre + "_refund", l.refund);
        p(pre + "_amt", l.amount);
        p(pre + "_shop", l.shop);
        p(pre + "_shopBad", l.shopBad);
        // v1367: 占位旗也打出来（银行短信那例在
        // v1367 下变了：店名填银行名、占位 true）。
        p(pre + "_shopPlaceholder", l.shopPlaceholder);
        p(pre + "_pay", l.pay);
        p(pre + "_payTimeMs", l.payTimeMs);
        p(pre + "_payTimeMissing", l.payTimeMissing);
        p(pre + "_cat", l.category);
        p(pre + "_src", l.src);
    }
    // 与 LedgerNotify.payTimeOf 同规则算期望值（同一
    // 默认时区下算，时区无关）。
    static long bare(long base, int hh, int mm) {
        java.util.Calendar c =
                java.util.Calendar.getInstance();
        c.setTimeInMillis(base);
        c.set(java.util.Calendar.HOUR_OF_DAY, hh);
        c.set(java.util.Calendar.MINUTE, mm);
        c.set(java.util.Calendar.SECOND, 0);
        c.set(java.util.Calendar.MILLISECOND, 0);
        long t = c.getTimeInMillis();
        if (t > base + 5L * 60L * 1000L) {
            c.add(java.util.Calendar.DAY_OF_MONTH, -1);
            t = c.getTimeInMillis();
        }
        return t;
    }
    static long full(int y, int mo, int d, int hh, int mm) {
        java.util.Calendar c =
                java.util.Calendar.getInstance();
        c.set(y, mo - 1, d, hh, mm, 0);
        c.set(java.util.Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }
    static long md(long base, int mo, int d, int hh, int mm) {
        java.util.Calendar c =
                java.util.Calendar.getInstance();
        c.setTimeInMillis(base);
        int y = c.get(java.util.Calendar.YEAR);
        return full(y, mo, d, hh, mm);
    }
    static long yday(long base, int hh, int mm) {
        java.util.Calendar c =
                java.util.Calendar.getInstance();
        c.setTimeInMillis(base);
        c.add(java.util.Calendar.DAY_OF_MONTH, -1);
        c.set(java.util.Calendar.HOUR_OF_DAY, hh);
        c.set(java.util.Calendar.MINUTE, mm);
        c.set(java.util.Calendar.SECOND, 0);
        c.set(java.util.Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }
    public static void main(String[] args) {
        long T = 1700000000000L;
        String sms = "com.android.mms";
        LedgerNotify.setSmsPackage(sms);
        // 1) 微信 拼多多 ¥9.60（预览例 1：状态词已剥掉）。
        loc("wx_pdd", LedgerNotify.recognize(
                "com.tencent.mm", "微信", "微信支付",
                "拼多多 已扣费 ¥9.60，点击查看详情", T, sms));
        // 2) 美团通知、微信付的（预览例 2：平台是微信不是美团）。
        loc("mt_wx", LedgerNotify.recognize(
                "com.sankuai.meituan", "美团", "美团外卖",
                "小柴购超市 订单支付成功 ¥32.00 微信支付 12:03",
                T, sms));
        // 3) 支付宝 ¥18.50 便利店（预览例 3）。
        loc("ali_store", LedgerNotify.recognize(
                "com.eg.android.AlipayGphone", "支付宝", "支付宝",
                "18:42 付款成功 ¥18.50，商户：便利店", T, sms));
        // 4) 银行短信（同笔的另一路：金额对、店名提不出）。
        loc("sms_bank", LedgerNotify.recognize(
                "com.android.mms", "短信", "工商银行",
                "【工商银行】您尾号1802的储蓄卡消费支出128.60元，余额1234.56元",
                T, sms));
        // 5) 同店同价、时间不同（预览例 4：本地只提时间，不判重）。
        LedgerNotify.Local s1 = LedgerNotify.recognize(
                "com.tencent.mm", "微信", "微信支付",
                "09:12 奶茶店 已扣费 ¥9.60", T, sms);
        LedgerNotify.Local s2 = LedgerNotify.recognize(
                "com.tencent.mm", "微信", "微信支付",
                "09:15 奶茶店 已扣费 ¥9.60", T, sms);
        loc("same_0912", s1);
        loc("same_0915", s2);
        p("same_time_diff", s1.payTimeMs != s2.payTimeMs);
        p("same_time_0912", s1.payTimeMs);
        p("same_time_0912_want", bare(T, 9, 12));
        p("same_time_0915", s2.payTimeMs);
        p("same_time_0915_want", bare(T, 9, 15));
        // 6) “点击领取” ¥9.63（预览例 5：按钮字不是店名）。
        loc("click_get", LedgerNotify.recognize(
                "com.tencent.mm", "微信", "微信支付",
                "¥9.63 点击领取", T, sms));
        // 7) 火锅券 ¥23.90（预览例 6：券提醒，先标 suspect）。
        loc("coupon", LedgerNotify.recognize(
                "com.sankuai.meituan", "美团", "美团",
                "火锅通兑券即将到期，面值 ¥23.90，点击使用",
                T, sms));
        // 8) 退款 ¥70.00（预览例 7：半句话店名不合格）。
        loc("refund", LedgerNotify.recognize(
                "com.tencent.mm", "微信", "微信支付",
                "退款 ¥70.00，将退还至中国…", T, sms));
        // 9) 零钱提现 ¥200.00（预览例 8：内部转账 skip）。
        loc("withdraw", LedgerNotify.recognize(
                "com.tencent.mm", "微信", "微信支付",
                "零钱提现 ¥200.00 已到账银行卡", T, sms));
        // 10) 无金额不硬记。
        loc("noamount", LedgerNotify.recognize(
                "com.tencent.mm", "微信", "微信支付",
                "微信支付凭证 付款成功", T, sms));
        // 11) 不是付款通知：普通聊天 / 私人短信 / 验证码。
        loc("chat_wx", LedgerNotify.recognize(
                "com.tencent.mm", "微信", "张三",
                "晚上吃什么", T, sms));
        loc("chat_wxpayword", LedgerNotify.recognize(
                "com.tencent.mm", "微信", "张三",
                "我付款了100元", T, sms));
        loc("chat_qq", LedgerNotify.recognize(
                "com.tencent.mobileqq", "QQ", "张三",
                "晚上吃什么", T, sms));
        loc("sms_personal", LedgerNotify.recognize(
                "com.android.mms", "短信", "短信",
                "我付款了100元", T, sms));
        loc("sms_vcode", LedgerNotify.recognize(
                "com.android.mms", "短信", "短信",
                "验证码 123456", T, sms));
        // 12) 付款时间提取（五种写法 + 提不出）。
        p("pt_bare", LedgerNotify.payTimeOf(
                "12:03 订单支付成功", T));
        p("pt_bare_want", bare(T, 12, 3));
        p("pt_md", LedgerNotify.payTimeOf(
                "12月24日 09:44 付款成功", T));
        p("pt_md_want", md(T, 12, 24, 9, 44));
        p("pt_full", LedgerNotify.payTimeOf(
                "2026-12-24 09:44 付款成功", T));
        p("pt_full_want", full(2026, 12, 24, 9, 44));
        p("pt_yday", LedgerNotify.payTimeOf(
                "昨天 09:44 付款成功", T));
        p("pt_yday_want", yday(T, 9, 44));
        p("pt_today", LedgerNotify.payTimeOf(
                "今天 09:44 付款成功", T));
        p("pt_today_want", bare(T, 9, 44));
        p("pt_none", LedgerNotify.payTimeOf(
                "付款成功 ¥9.60", T));
        // 13) 六类分类（水电/话费/物业进生活，房租进住房）。
        p("cat_milk", LedgerNotify.categoryOf("奶茶店", ""));
        p("cat_taxi", LedgerNotify.categoryOf("滴滴打车", ""));
        p("cat_rent", LedgerNotify.categoryOf("房租", ""));
        p("cat_water", LedgerNotify.categoryOf("水电费", ""));
        p("cat_phone", LedgerNotify.categoryOf("话费", ""));
        p("cat_estate", LedgerNotify.categoryOf("物业费", ""));
        p("cat_pdd", LedgerNotify.categoryOf("拼多多", ""));
        p("cat_store", LedgerNotify.categoryOf("便利店", ""));
        p("cat_unknown", LedgerNotify.categoryOf("某某店", ""));
        p("cat_ok_food", LedgerNotify.isLedgerCategory("餐饮"));
        p("cat_bad_med", LedgerNotify.isLedgerCategory("医疗"));
        p("cat_bad_fun", LedgerNotify.isLedgerCategory("娱乐"));
        // 14) 垃圾店名判定（旧条目列出来等他确认了再改）。
        p("garbage_paid", LedgerNotify.isGarbageShop("已扣费"));
        p("garbage_click", LedgerNotify.isGarbageShop("点击领取"));
        p("garbage_empty", LedgerNotify.isGarbageShop(""));
        p("garbage_half", LedgerNotify.isGarbageShop("将退还至中国"));
        p("garbage_pdd", LedgerNotify.isGarbageShop("拼多多"));
        p("garbage_store", LedgerNotify.isGarbageShop("美宜佳便利店"));
        // 15) 支付宝退款、真店名。
        loc("ali_refund", LedgerNotify.recognize(
                "com.eg.android.AlipayGphone", "支付宝", "支付宝",
                "退款 ¥32.00 拼多多", T, sms));
        // 16) 展示名与状态名。
        p("disp_wechat", LedgerNotify.payDisplay("wechat"));
        p("disp_alipay", LedgerNotify.payDisplay("alipay"));
        p("disp_bank", LedgerNotify.payDisplay("bank"));
        p("disp_other", LedgerNotify.payDisplay("other"));
        p("disp_unknown", LedgerNotify.payDisplay(""));
        p("st_ok", LedgerNotify.statusName(0));
        p("st_fix", LedgerNotify.statusName(1));
        p("st_suspect", LedgerNotify.statusName(2));
        p("st_noamount", LedgerNotify.statusName(3));
        p("st_skip", LedgerNotify.statusName(4));
    }
}
V1364TEST_EOF
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -cp "/tmp/bb1373-stubs:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1373-mediatest \
  /tmp/bb1373-mediatest/Test1364.java \
  || { echo "ASSERT FAIL: v1364 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  com.chenan.flymebobo.Test1364 > /tmp/bb1373-mediatest/out1364.txt \
  || { echo "ASSERT FAIL: v1364 harness run failed"; exit 1; }
python3 - /tmp/bb1373-mediatest/out1364.txt <<'V1364FUNC_EOF'
import sys
out = open(sys.argv[1], encoding="utf-8").read()
d = {}
for ln in out.splitlines():
    if "=" in ln:
        k, v = ln.split("=", 1)
        d[k.strip()] = v.strip()
def eq(k, want):
    assert d.get(k) == want, "v1364 func: " + k + " want " + want + " got " + d.get(k)
# 1) 微信 拼多多 ¥9.60：状态词已剥掉，本地直接提对。
eq("wx_pdd_null", "false")
eq("wx_pdd_status", "0")
eq("wx_pdd_kind", "1")
eq("wx_pdd_refund", "false")
eq("wx_pdd_amt", "9.6")
eq("wx_pdd_shop", "拼多多")
eq("wx_pdd_shopBad", "")
eq("wx_pdd_pay", "wechat")
eq("wx_pdd_payTimeMs", "-1")
eq("wx_pdd_payTimeMissing", "true")
eq("wx_pdd_cat", "购物")
eq("wx_pdd_src", "微信支付通知")
# 2) 美团通知、微信付的：平台是微信不是美团。
eq("mt_wx_null", "false")
eq("mt_wx_status", "0")
eq("mt_wx_kind", "1")
eq("mt_wx_amt", "32.0")
eq("mt_wx_shop", "小柴购超市")
eq("mt_wx_pay", "wechat")
eq("mt_wx_cat", "餐饮")
eq("mt_wx_src", "美团付款通知")
eq("mt_wx_payTimeMs", d.get("pt_bare_want"))
# 3) 支付宝 ¥18.50 便利店。
eq("ali_store_null", "false")
eq("ali_store_status", "0")
eq("ali_store_kind", "1")
eq("ali_store_amt", "18.5")
eq("ali_store_shop", "便利店")
eq("ali_store_pay", "alipay")
eq("ali_store_cat", "购物")
eq("ali_store_src", "支付宝付款通知")
# 4) 银行短信：v1367 故意行为变更——正文有
# 消费动词、店名提不出，店名写银行名“工商银
# 行”（占位），直接记、不进待确认。
eq("sms_bank_null", "false")
eq("sms_bank_status", "0")
eq("sms_bank_kind", "1")
eq("sms_bank_amt", "128.6")
eq("sms_bank_shop", "工商银行")
eq("sms_bank_shopPlaceholder", "true")
eq("sms_bank_pay", "bank")
eq("sms_bank_cat", "其他")
eq("sms_bank_src", "银行卡扣款短信")
# 5) 同店同价、时间不同：两笔都提出来，时间不一样（本地不判重）。
eq("same_0912_status", "0")
eq("same_0912_shop", "奶茶店")
eq("same_0912_cat", "餐饮")
eq("same_0915_status", "0")
eq("same_0915_shop", "奶茶店")
eq("same_time_diff", "true")
eq("same_time_0912", d.get("same_time_0912_want"))
eq("same_time_0915", d.get("same_time_0915_want"))
# 6) “点击领取” ¥9.63：按钮字不是店名。
eq("click_get_null", "false")
eq("click_get_status", "1")
eq("click_get_kind", "1")
eq("click_get_amt", "9.63")
eq("click_get_shop", "")
eq("click_get_pay", "wechat")
# 7) 火锅券 ¥23.90：suspect，等 AI 判是不是交易。
eq("coupon_null", "false")
eq("coupon_status", "2")
eq("coupon_amt", "23.9")
eq("coupon_src", "coupon-reminder")
eq("coupon_cat", "餐饮")
# 8) 退款 ¥70.00：半句话店名不合格，退款记收入。
eq("refund_null", "false")
eq("refund_status", "1")
eq("refund_kind", "2")
eq("refund_refund", "true")
eq("refund_amt", "70.0")
eq("refund_shop", "")
eq("refund_shopBad", "中国")
eq("refund_pay", "wechat")
eq("refund_src", "微信支付退款提醒")
# 9) 零钱提现：内部转账 skip。
eq("withdraw_null", "false")
eq("withdraw_status", "4")
eq("withdraw_amt", "200.0")
eq("withdraw_src", "internal-transfer")
# 10) 无金额不硬记。
eq("noamount_null", "false")
eq("noamount_status", "3")
# 11) 不是付款通知：一律 null。
eq("chat_wx_null", "true")
eq("chat_wxpayword_null", "true")
eq("chat_qq_null", "true")
eq("sms_personal_null", "true")
eq("sms_vcode_null", "true")
# 12) 付款时间提取。
eq("pt_bare", d.get("pt_bare_want"))
eq("pt_md", d.get("pt_md_want"))
eq("pt_full", d.get("pt_full_want"))
eq("pt_yday", d.get("pt_yday_want"))
eq("pt_today", d.get("pt_today_want"))
eq("pt_none", "-1")
# 13) 六类分类。
eq("cat_milk", "餐饮")
eq("cat_taxi", "出行")
eq("cat_rent", "住房")
eq("cat_water", "生活")
eq("cat_phone", "生活")
eq("cat_estate", "生活")
eq("cat_pdd", "购物")
eq("cat_store", "购物")
eq("cat_unknown", "其他")
eq("cat_ok_food", "true")
eq("cat_bad_med", "false")
eq("cat_bad_fun", "false")
# 14) 垃圾店名判定。
eq("garbage_paid", "true")
eq("garbage_click", "true")
eq("garbage_empty", "true")
eq("garbage_half", "true")
eq("garbage_pdd", "false")
eq("garbage_store", "false")
# 15) 支付宝退款、真店名。
eq("ali_refund_null", "false")
eq("ali_refund_status", "0")
eq("ali_refund_kind", "2")
eq("ali_refund_refund", "true")
eq("ali_refund_amt", "32.0")
eq("ali_refund_shop", "拼多多")
eq("ali_refund_pay", "alipay")
eq("ali_refund_src", "支付宝退款提醒")
# 16) 展示名与状态名。
eq("disp_wechat", "微信")
eq("disp_alipay", "支付宝")
eq("disp_bank", "银行卡")
eq("disp_other", "其他")
eq("disp_unknown", "其他")
eq("st_ok", "ok")
eq("st_fix", "fix")
eq("st_suspect", "suspect")
eq("st_noamount", "no-amount")
eq("st_skip", "skip")
print("V1364 FUNC ledger-notify OK")
V1364FUNC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1364 functional check failed"; exit 1; }
echo "v1364 functional assertions OK"

# v1365 functional assertions（Test1365，JVM，XinyuTime 纯逻辑）：
# 预览六个时间点 + 两次真事故（19:07 说成十点多、22:18 说
# 成九点多）：nowText、hourPhrase、timeBlock、wrongHour
# （「的」后缀不算、素材时间不算）、parseCnHour、periodName。
cat > /tmp/bb1373-mediatest/Test1365.java <<'V1365TEST_EOF'
package com.chenan.flymebobo;
public class Test1365 {
    static void p(String k, Object v) {
        System.out.println(k + "=" + v);
    }
    static long full(int y, int mo, int d, int hh, int mm) {
        java.util.Calendar c =
                java.util.Calendar.getInstance();
        c.set(y, mo - 1, d, hh, mm, 0);
        c.set(java.util.Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }
    public static void main(String[] args) {
        java.util.TimeZone.setDefault(
                java.util.TimeZone.getTimeZone(
                        "Asia/Shanghai"));
        // nowText: 2026-12-24 是周四。
        p("nt_2218", XinyuTime.nowText(
                full(2026, 12, 24, 22, 18)));
        p("nt_1907", XinyuTime.nowText(
                full(2026, 12, 24, 19, 7)));
        p("nt_0712", XinyuTime.nowText(
                full(2026, 12, 24, 7, 12)));
        p("nt_1205", XinyuTime.nowText(
                full(2026, 12, 24, 12, 5)));
        p("nt_1540", XinyuTime.nowText(
                full(2026, 12, 24, 15, 40)));
        p("nt_2352", XinyuTime.nowText(
                full(2026, 12, 24, 23, 52)));
        p("nt_0030", XinyuTime.nowText(
                full(2026, 12, 24, 0, 30)));
        // hourPhrase.
        p("hp_2218", XinyuTime.hourPhrase(22, 18));
        p("hp_1907", XinyuTime.hourPhrase(19, 7));
        p("hp_2352", XinyuTime.hourPhrase(23, 52));
        p("hp_1205", XinyuTime.hourPhrase(12, 5));
        p("hp_0712", XinyuTime.hourPhrase(7, 12));
        p("hp_1540", XinyuTime.hourPhrase(15, 40));
        p("hp_0005", XinyuTime.hourPhrase(0, 5));
        p("hp_1230", XinyuTime.hourPhrase(12, 30));
        p("hp_2150", XinyuTime.hourPhrase(21, 50));
        // timeBlock / timeRule at 22:18.
        String tb = XinyuTime.timeBlock(
                full(2026, 12, 24, 22, 18));
        p("tb", tb);
        p("tb_now", tb.contains("现在是 22:18，周四晚上"));
        p("tb_rule", tb.contains("提到时间时只能按 22:18 说"));
        p("tb_phrase", tb.contains("十点多了"));
        p("tb_noinvent", tb.contains("不许自己推算或编造钟点"));
        p("tb_period", tb.contains("比如「晚上」"));
        p("tb_material", tb.contains("素材里写明的时间按原文说"));
        String tr = XinyuTime.timeRule(
                full(2026, 12, 24, 22, 18));
        p("tr_rule", tr.contains("提到时间时只能按 22:18 说"));
        // wrongHour: 两次真事故 + 预览六个时间点。
        p("wh_2218_nine", XinyuTime.wrongHour(
                "九点多了，外面九度有点凉，记得把窗户关小点再忙。", 22));
        p("wh_2218_ten", XinyuTime.wrongHour(
                "十点多了，外面九度有点凉，记得把窗户关小点再忙。", 22));
        p("wh_1907_ten", XinyuTime.wrongHour(
                "十点多了，外面阴着有点凉……", 19));
        p("wh_1907_seven", XinyuTime.wrongHour(
                "七点多了，外面阴着有点凉，晚饭吃了吗？", 19));
        p("wh_2352_almost", XinyuTime.wrongHour(
                "快十二点了，夜深了，早点歇着吧。", 23));
        p("wh_2352_wrong", XinyuTime.wrongHour(
                "快十二点了，夜深了，早点歇着吧。", 22));
        p("wh_1205_just", XinyuTime.wrongHour(
                "刚过十二点，忙了一上午，先吃口热乎的吧。", 12));
        p("wh_1205_wrong", XinyuTime.wrongHour(
                "刚过十二点，忙了一上午", 11));
        p("wh_1540_three", XinyuTime.wrongHour(
                "三点多了，天阴着，泡杯热茶歇会儿。", 15));
        p("wh_1530_half", XinyuTime.wrongHour(
                "三点半了，该出发了", 15));
        p("wh_1430_half", XinyuTime.wrongHour(
                "三点半了，该出发了", 14));
        // 「的」后缀 / 素材时间不算。
        p("wh_meeting", XinyuTime.wrongHour(
                "三点多的会终于开完了，辛苦了", 18));
        p("wh_tomorrow", XinyuTime.wrongHour(
                "明早九点有个会，记得带伞", 22));
        p("wh_train", XinyuTime.wrongHour(
                "三点的高铁还有两小时", 14));
        // 12 小时制对得上就不拦。
        p("wh_9am", XinyuTime.wrongHour("九点多了", 9));
        p("wh_9pm", XinyuTime.wrongHour("九点多了", 21));
        p("wh_8_wrong", XinyuTime.wrongHour("八点多了", 7));
        p("wh_12_midnight", XinyuTime.wrongHour(
                "十二点多了，该睡了", 0));
        p("wh_12_noon", XinyuTime.wrongHour(
                "十二点多了，该睡了", 12));
        p("wh_2150_ok", XinyuTime.wrongHour(
                "快十点了，该出门了", 21));
        p("wh_2050_wrong", XinyuTime.wrongHour(
                "快十点了，该出门了", 20));
        p("wh_null", XinyuTime.wrongHour(null, 22));
        p("wh_empty", XinyuTime.wrongHour("", 22));
        // parseCnHour / periodName / to12.
        p("pc_ten", XinyuTime.parseCnHour("十"));
        p("pc_eleven", XinyuTime.parseCnHour("十一"));
        p("pc_twelve", XinyuTime.parseCnHour("十二"));
        p("pc_seven", XinyuTime.parseCnHour("七"));
        p("pc_two", XinyuTime.parseCnHour("两"));
        p("pc_nine", XinyuTime.parseCnHour("九"));
        p("pc_twenty", XinyuTime.parseCnHour("二十"));
        p("pc_d9", XinyuTime.parseCnHour("9"));
        p("pc_d22", XinyuTime.parseCnHour("22"));
        p("pc_d0", XinyuTime.parseCnHour("0"));
        p("pc_thirteen", XinyuTime.parseCnHour("十三"));
        p("pn_4", XinyuTime.periodName(4));
        p("pn_5", XinyuTime.periodName(5));
        p("pn_7", XinyuTime.periodName(7));
        p("pn_8", XinyuTime.periodName(8));
        p("pn_11", XinyuTime.periodName(11));
        p("pn_12", XinyuTime.periodName(12));
        p("pn_13", XinyuTime.periodName(13));
        p("pn_14", XinyuTime.periodName(14));
        p("pn_17", XinyuTime.periodName(17));
        p("pn_18", XinyuTime.periodName(18));
        p("pn_22", XinyuTime.periodName(22));
        p("pn_23", XinyuTime.periodName(23));
        p("pn_0", XinyuTime.periodName(0));
        p("t12_0", XinyuTime.to12(0));
        p("t12_12", XinyuTime.to12(12));
        p("t12_13", XinyuTime.to12(13));
        p("t12_23", XinyuTime.to12(23));
        p("t12_24", XinyuTime.to12(24));
    }
}
V1365TEST_EOF
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -cp "/tmp/bb1373-stubs:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1373-mediatest \
  /tmp/bb1373-mediatest/Test1365.java \
  || { echo "ASSERT FAIL: v1365 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  com.chenan.flymebobo.Test1365 > /tmp/bb1373-mediatest/out1365.txt \
  || { echo "ASSERT FAIL: v1365 harness run failed"; exit 1; }
python3 - /tmp/bb1373-mediatest/out1365.txt <<'V1365FUNC_EOF'
import sys
out = open(sys.argv[1], encoding="utf-8").read()
d = {}
for ln in out.splitlines():
    if "=" in ln:
        k, v = ln.split("=", 1)
        d[k.strip()] = v.strip()
def eq(k, want):
    assert d.get(k) == want, "v1365 func: " + k + " want " + want + " got " + d.get(k)
eq("nt_2218", "22:18，周四晚上")
eq("nt_1907", "19:07，周四晚上")
eq("nt_0712", "07:12，周四清晨")
eq("nt_1205", "12:05，周四中午")
eq("nt_1540", "15:40，周四下午")
eq("nt_2352", "23:52，周四深夜")
eq("nt_0030", "00:30，周四深夜")
eq("hp_2218", "十点多了")
eq("hp_1907", "刚过七点")
eq("hp_2352", "快十二点了")
eq("hp_1205", "刚过十二点")
eq("hp_0712", "七点多了")
eq("hp_1540", "三点多了")
eq("hp_0005", "刚过十二点")
eq("hp_1230", "十二点多了")
eq("hp_2150", "快十点了")
eq("tb_now", "true")
eq("tb_rule", "true")
eq("tb_phrase", "true")
eq("tb_noinvent", "true")
eq("tb_period", "true")
eq("tb_material", "true")
eq("tr_rule", "true")
eq("wh_2218_nine", "9")
eq("wh_2218_ten", "-1")
eq("wh_1907_ten", "10")
eq("wh_1907_seven", "-1")
eq("wh_2352_almost", "-1")
eq("wh_2352_wrong", "12")
eq("wh_1205_just", "-1")
eq("wh_1205_wrong", "12")
eq("wh_1540_three", "-1")
eq("wh_1530_half", "-1")
eq("wh_1430_half", "3")
eq("wh_meeting", "-1")
eq("wh_tomorrow", "-1")
eq("wh_train", "-1")
eq("wh_9am", "-1")
eq("wh_9pm", "-1")
eq("wh_8_wrong", "8")
eq("wh_12_midnight", "-1")
eq("wh_12_noon", "-1")
eq("wh_2150_ok", "-1")
eq("wh_2050_wrong", "10")
eq("wh_null", "-1")
eq("wh_empty", "-1")
eq("pc_ten", "10")
eq("pc_eleven", "11")
eq("pc_twelve", "12")
eq("pc_seven", "7")
eq("pc_two", "2")
eq("pc_nine", "9")
eq("pc_twenty", "-1")
eq("pc_d9", "9")
eq("pc_d22", "10")
eq("pc_d0", "12")
eq("pc_thirteen", "-1")
eq("pn_4", "深夜")
eq("pn_5", "清晨")
eq("pn_7", "清晨")
eq("pn_8", "上午")
eq("pn_11", "上午")
eq("pn_12", "中午")
eq("pn_13", "中午")
eq("pn_14", "下午")
eq("pn_17", "下午")
eq("pn_18", "晚上")
eq("pn_22", "晚上")
eq("pn_23", "深夜")
eq("pn_0", "深夜")
eq("t12_0", "12")
eq("t12_12", "12")
eq("t12_13", "1")
eq("t12_23", "11")
eq("t12_24", "12")
print("V1365 FUNC xinyu-time OK")
V1365FUNC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1365 functional check failed"; exit 1; }
echo "v1365 functional assertions OK"

# v1366 functional assertions（Test1366，JVM，LedgerNotify 纯逻辑）：
# 预览九例里的本地层：例 2 美团 ¥17.08 没店名写
# 平台名、例 3 美团通知微信付、例 6 点击领取不填、
# 例 8 退款不填，另加平台名/占位/有效店名单元检查。
echo "v1366 functional assertions"
cat > /tmp/bb1373-mediatest/Test1366.java <<'V1366TEST_EOF'
package com.chenan.flymebobo;
public class Test1366 {
    static void p(String k, Object v) {
        System.out.println(k + "=" + v);
    }
    static void loc(String pre, LedgerNotify.Local l) {
        if (l == null) {
            p(pre + "_null", "true");
            return;
        }
        p(pre + "_null", "false");
        p(pre + "_status", l.status);
        p(pre + "_kind", l.kind);
        p(pre + "_refund", l.refund);
        p(pre + "_amt", l.amount);
        p(pre + "_shop", l.shop);
        p(pre + "_shopBad", l.shopBad);
        p(pre + "_shopPlaceholder", l.shopPlaceholder);
        p(pre + "_pay", l.pay);
        p(pre + "_payTimeMs", l.payTimeMs);
        p(pre + "_payTimeMissing", l.payTimeMissing);
        p(pre + "_cat", l.category);
        p(pre + "_src", l.src);
    }
    // 与 LedgerNotify.payTimeOf 同规则算期望值（同一
    // 默认时区下算，时区无关）。
    static long bare(long base, int hh, int mm) {
        java.util.Calendar c =
                java.util.Calendar.getInstance();
        c.setTimeInMillis(base);
        c.set(java.util.Calendar.HOUR_OF_DAY, hh);
        c.set(java.util.Calendar.MINUTE, mm);
        c.set(java.util.Calendar.SECOND, 0);
        c.set(java.util.Calendar.MILLISECOND, 0);
        long t = c.getTimeInMillis();
        if (t > base + 5L * 60L * 1000L) {
            c.add(java.util.Calendar.DAY_OF_MONTH, -1);
            t = c.getTimeInMillis();
        }
        return t;
    }
    public static void main(String[] args) {
        long T = 1700000000000L;
        String sms = "com.android.mms";
        LedgerNotify.setSmsPackage(sms);
        // 例 2) 美团 ¥17.08 没店名（真实一例）：店名
        // 写平台名“美团”，直接记，付款平台 other。
        loc("mt_1708", LedgerNotify.recognize(
                "com.sankuai.meituan", "美团",
                "您已成功付款17.08元",
                "您的美团订单已支付成功，点击查看详情>",
                T, sms));
        // 例 3) 美团通知、微信付的 ¥32.00：店名写平
        // 台名“美团”，付款平台微信，时间 12:03。
        loc("mt_wx32", LedgerNotify.recognize(
                "com.sankuai.meituan", "美团", "美团外卖",
                "12:03 订单支付成功 ¥32.00，微信支付",
                T, sms));
        p("mt_wx32_time_want", bare(T, 12, 3));
        // 例 6) “点击领取” ¥9.63：正文没付款动作，
        // 店名不填平台名，等 AI 判。
        loc("click_get", LedgerNotify.recognize(
                "com.tencent.mm", "微信", "微信支付",
                "¥9.63 点击领取", T, sms));
        // 例 8) 退款 ¥70.00：退款不填平台名，挂不上
        // 原支出先待确认。
        loc("refund", LedgerNotify.recognize(
                "com.tencent.mm", "微信", "微信支付",
                "退款 ¥70.00，将退还至中国…", T, sms));
        // 单元：平台名映射（包名压过 label）。
        p("pn_mt", LedgerNotify.platformNameOf(
                "com.sankuai.meituan", "外卖",
                "您的美团订单已支付成功", sms));
        p("pn_wx", LedgerNotify.platformNameOf(
                "com.tencent.mm", "微信", "x", sms));
        p("pn_ali", LedgerNotify.platformNameOf(
                "com.eg.android.AlipayGphone", "支付宝",
                "x", sms));
        p("pn_bank", LedgerNotify.platformNameOf(
                "com.android.mms", "短信",
                "【工商银行】消费支出128.60元", sms));
        p("pn_bank2", LedgerNotify.platformNameOf(
                "com.android.mms", "短信",
                "消费支出128.60元", sms));
        p("pn_other", LedgerNotify.platformNameOf(
                "com.example.app", "", "x", sms));
        // 单元：占位判定与有效店名。
        p("ph_mt", LedgerNotify.isPlaceholderShop(
                "美团", "com.sankuai.meituan", "美团",
                "您的美团订单已支付成功，点击查看详情>",
                sms));
        p("ph_pdd", LedgerNotify.isPlaceholderShop(
                "拼多多", "com.tencent.mm", "微信",
                "拼多多 已扣费 ¥9.60", sms));
        p("ph_empty", LedgerNotify.isPlaceholderShop(
                "", "com.sankuai.meituan", "美团",
                "您的美团订单已支付成功", sms));
        p("eff_empty", LedgerNotify.effectiveShop(
                "", "", "com.sankuai.meituan", "美团",
                "x", sms));
        p("eff_ai", LedgerNotify.effectiveShop(
                "拼多多", "", "com.tencent.mm", "微信",
                "x", sms));
        p("eff_local", LedgerNotify.effectiveShop(
                "", "奶茶店", "com.tencent.mm", "微信",
                "x", sms));
    }
}
V1366TEST_EOF
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -cp "/tmp/bb1373-stubs:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1373-mediatest \
  /tmp/bb1373-mediatest/Test1366.java \
  || { echo "ASSERT FAIL: v1366 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  com.chenan.flymebobo.Test1366 > /tmp/bb1373-mediatest/out1366.txt \
  || { echo "ASSERT FAIL: v1366 harness run failed"; exit 1; }
python3 - /tmp/bb1373-mediatest/out1366.txt <<'V1366FUNC_EOF'
import sys
out = open(sys.argv[1], encoding="utf-8").read()
d = {}
for ln in out.splitlines():
    if "=" in ln:
        k, v = ln.split("=", 1)
        d[k.strip()] = v.strip()
def eq(k, want):
    assert d.get(k) == want, "v1366 func: " + k + " want " + want + " got " + d.get(k)
# 例 2：美团 ¥17.08 没店名写平台名，直接记。
eq("mt_1708_null", "false")
eq("mt_1708_status", "0")
eq("mt_1708_kind", "1")
eq("mt_1708_refund", "false")
eq("mt_1708_amt", "17.08")
eq("mt_1708_shop", "美团")
eq("mt_1708_shopPlaceholder", "true")
eq("mt_1708_pay", "other")
eq("mt_1708_cat", "餐饮")
eq("mt_1708_src", "美团付款通知")
# 例 3：美团通知微信付 ¥32.00。
eq("mt_wx32_null", "false")
eq("mt_wx32_status", "0")
eq("mt_wx32_kind", "1")
eq("mt_wx32_amt", "32.0")
eq("mt_wx32_shop", "美团")
eq("mt_wx32_shopPlaceholder", "true")
eq("mt_wx32_pay", "wechat")
eq("mt_wx32_payTimeMs", d.get("mt_wx32_time_want"))
eq("mt_wx32_cat", "餐饮")
eq("mt_wx32_src", "美团付款通知")
# 例 6：“点击领取” ¥9.63 不填平台名，等 AI 判。
eq("click_get_null", "false")
eq("click_get_status", "1")
eq("click_get_kind", "1")
eq("click_get_amt", "9.63")
eq("click_get_shop", "")
eq("click_get_shopPlaceholder", "false")
eq("click_get_pay", "wechat")
# 例 8：退款 ¥70.00 不填平台名，挂不上先待确认。
eq("refund_null", "false")
eq("refund_status", "1")
eq("refund_kind", "2")
eq("refund_refund", "true")
eq("refund_amt", "70.0")
eq("refund_shop", "")
eq("refund_shopBad", "中国")
eq("refund_shopPlaceholder", "false")
eq("refund_pay", "wechat")
# 单元：平台名映射与占位判定。
eq("pn_mt", "美团")
eq("pn_wx", "微信支付")
eq("pn_ali", "支付宝")
eq("pn_bank", "工商银行")
eq("pn_bank2", "银行卡")
eq("pn_other", "其他")
eq("ph_mt", "true")
eq("ph_pdd", "false")
eq("ph_empty", "false")
eq("eff_empty", "美团")
eq("eff_ai", "拼多多")
eq("eff_local", "奶茶店")
print("V1366 FUNC ledger-platform-name OK")
V1366FUNC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1366 functional check failed"; exit 1; }
echo "v1366 functional assertions OK"

# v1367 functional assertions（Test1367，JVM，RecoCard.swapPending
# 纯逻辑）：「正在换…」真值表——同卡 120 秒内还在换、
# 到 120 秒超时恢复、新卡/换主推/带话回来都恢复、备选
# 只写回仍在换、快照空/卡空/时钟倒退不算换。
echo "v1367 functional assertions"
cat > /tmp/bb1373-mediatest/Test1367.java <<'V1367TEST_EOF'
package com.chenan.flymebobo;
public class Test1367 {
    static void p(String k, Object v) {
        System.out.println(k + "=" + v);
    }
    static RecoCard.Card card(String id, String name,
            String text) {
        RecoCard.Card c = new RecoCard.Card();
        c.id = id;
        c.name = name;
        c.text = text;
        return c;
    }
    public static void main(String[] args) {
        long T = 1000000L;
        RecoCard.Card old = card("reco-listen-1",
                "春が灯り",
                "换一首「流行」风格的：《春が灯り》");
        // 1) 同卡 1 秒后：还在换。
        p("same_1s", RecoCard.swapPending(old.id,
                old.name, old.text, T, old, T + 1000));
        // 2) 同卡 119999ms 后：还在换（边界内）。
        p("same_119999", RecoCard.swapPending(old.id,
                old.name, old.text, T, old, T + 119999));
        // 3) 同卡 120000ms 后：超时，恢复。
        p("same_120000", RecoCard.swapPending(old.id,
                old.name, old.text, T, old, T + 120000));
        // 4) 同卡 200000ms 后：超时。
        p("same_200000", RecoCard.swapPending(old.id,
                old.name, old.text, T, old, T + 200000));
        // 5) 新卡到了（id 变了）：恢复。
        RecoCard.Card next = card("reco-listen-2",
                "七里香",
                "换一首「流行」风格的：《七里香》");
        p("new_id", RecoCard.swapPending(old.id,
                old.name, old.text, T, next, T + 1000));
        // 6) 主推换位（名变了）：恢复。
        RecoCard.Card swapped = card("reco-listen-1",
                "七里香",
                "换一首「流行」风格的：《七里香》");
        p("name_changed", RecoCard.swapPending(old.id,
                old.name, old.text, T, swapped, T + 1000));
        // 7) 补批没新货、老卡带话回来（文案变了）：恢复。
        RecoCard.Card nomore = card("reco-listen-1",
                "春が灯り", "今天同风格的新歌就这一首了");
        p("text_changed", RecoCard.swapPending(old.id,
                old.name, old.text, T, nomore, T + 1000));
        // 8) 备选只写回（id/名/文案都不变）：还在换。
        RecoCard.Card spares = card("reco-listen-1",
                "春が灯り",
                "换一首「流行」风格的：《春が灯り》");
        spares.spares = "media\n七里香\t周杰伦";
        p("spares_only", RecoCard.swapPending(old.id,
                old.name, old.text, T, spares, T + 5000));
        // 9) 快照空：不算换。
        p("pend_null", RecoCard.swapPending(null,
                old.name, old.text, T, old, T + 1000));
        // 10) 卡空：不算换。
        p("card_null", RecoCard.swapPending(old.id,
                old.name, old.text, T, null, T + 1000));
        // 11) 时钟倒退：不算换。
        p("now_before", RecoCard.swapPending(old.id,
                old.name, old.text, T, old, T - 1000));
    }
}
V1367TEST_EOF
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -cp "/tmp/bb1373-stubs:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1373-mediatest \
  /tmp/bb1373-mediatest/Test1367.java \
  || { echo "ASSERT FAIL: v1367 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  com.chenan.flymebobo.Test1367 > /tmp/bb1373-mediatest/out1367.txt \
  || { echo "ASSERT FAIL: v1367 harness run failed"; exit 1; }
python3 - /tmp/bb1373-mediatest/out1367.txt <<'V1367FUNC_EOF'
import sys
out = open(sys.argv[1], encoding="utf-8").read()
d = {}
for ln in out.splitlines():
    if "=" in ln:
        k, v = ln.split("=", 1)
        d[k.strip()] = v.strip()
def eq(k, want):
    assert d.get(k) == want, "v1367 func: " + k + " want " + want + " got " + d.get(k)
eq("same_1s", "true")
eq("same_119999", "true")
eq("same_120000", "false")
eq("same_200000", "false")
eq("new_id", "false")
eq("name_changed", "false")
eq("text_changed", "false")
eq("spares_only", "true")
eq("pend_null", "false")
eq("card_null", "false")
eq("now_before", "false")
print("V1367 FUNC OK")
V1367FUNC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1367 functional check failed"; exit 1; }
echo "v1367 functional assertions OK"
# v1368 functional assertions（Test1368，JVM，RecoCard 队改写竞态）：
# 复现 12-26 08:57 最后一次刷新没落屏——offer(B)+remove(A)
# 与 setDirectUri/setDirectId(A) 两线程同时跑，300 轮里
# 已撤的 A 一次都不许复活、新卡 B 一次都不许丢。未修
# 的码上跑是 108/300 丢（两种丢法：A 复活、B 被覆盖）；
# QUEUE_LOCK 修好后须 0 丢。
echo "v1368 functional assertions"
mkdir -p /tmp/bb1373-smoke/cache
cat > /tmp/bb1373-mediatest/Test1368Race.java <<'V1368TEST_EOF'
package com.chenan.flymebobo;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import java.lang.reflect.*;
import java.util.*;
import java.io.File;
import java.util.concurrent.CountDownLatch;
public class Test1368Race {
    static SharedPreferences fakePrefs(final Map<String, Object> store) {
        return (SharedPreferences) Proxy.newProxyInstance(
            Test1368Race.class.getClassLoader(),
            new Class<?>[]{SharedPreferences.class},
            new InvocationHandler() {
                public Object invoke(Object proxy, Method m, Object[] a) throws Throwable {
                    String n = m.getName();
                    if (n.equals("getString") || n.equals("getLong")) {
                        Object v;
                        synchronized (store) { v = store.get(a[0]); }
                        return v == null ? a[1] : v;
                    }
                    if (n.equals("edit")) {
                        return Proxy.newProxyInstance(Test1368Race.class.getClassLoader(),
                            new Class<?>[]{SharedPreferences.Editor.class},
                            new InvocationHandler() {
                                public Object invoke(Object p2, Method m2, Object[] a2) throws Throwable {
                                    String n2 = m2.getName();
                                    if (n2.equals("putString") || n2.equals("putLong")) {
                                        synchronized (store) { store.put((String) a2[0], a2[1]); }
                                        return p2;
                                    }
                                    if (n2.equals("apply") || n2.equals("commit")) return n2.equals("commit") ? Boolean.TRUE : null;
                                    if (n2.equals("remove")) { synchronized (store) { store.remove(a2[0]); } return p2; }
                                    return null;
                                }
                            });
                    }
                    if (n.equals("contains")) { synchronized (store) { return store.containsKey(a[0]); } }
                    return null;
                }
            });
    }
    static class FakeCtx extends ContextWrapper {
        SharedPreferences sp;
        FakeCtx() { super(null); }
        @Override public SharedPreferences getSharedPreferences(String n, int m) { return sp; }
        @Override public Context getApplicationContext() { return this; }
        @Override public File getCacheDir() { return new File("/tmp/bb1373-smoke/cache"); }
        @Override public void sendBroadcast(android.content.Intent i) {}
    }
    static FakeCtx fakeCtx(SharedPreferences sp) throws Exception {
        Class<?> uc = Class.forName("sun.misc.Unsafe");
        Field f = uc.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        Object unsafe = f.get(null);
        Method alloc = uc.getMethod("allocateInstance", Class.class);
        FakeCtx ctx = (FakeCtx) alloc.invoke(unsafe, FakeCtx.class);
        Field spf = FakeCtx.class.getDeclaredField("sp");
        spf.setAccessible(true);
        spf.set(ctx, sp);
        return ctx;
    }
    static RecoCard.Card card(String id, String name) {
        RecoCard.Card c = new RecoCard.Card();
        c.id = id; c.kind = "song"; c.name = name;
        c.pkg = "com.meizu.media.music"; c.style = "流行";
        c.scene = "listen"; c.text = "t";
        c.createdAt = System.currentTimeMillis();
        return c;
    }
    public static void main(String[] args) throws Exception {
        // stale mirror from earlier runs must not leak into this run
        new File("/sdcard/flymebobo/flymebobo_recocard.json").delete();
        Map<String, Object> store = Collections.synchronizedMap(new HashMap<String, Object>());
        final FakeCtx ctx = fakeCtx(fakePrefs(store));
        int N = 300, lost = 0, setupFail = 0;
        for (int i = 0; i < N; i++) {
            final String aId = "reco-listen-A" + i;
            final String bId = "reco-listen-B" + i;
            RecoCard.offer(ctx, card(aId, "简单爱"));
            if (RecoCard.findById(ctx, aId) == null) { setupFail++; continue; }
            final CountDownLatch go = new CountDownLatch(1);
            Thread t1 = new Thread(new Runnable() {
                public void run() {
                    try {
                        go.await();
                        RecoCard.offer(ctx, card(bId, "可惜没如果"));
                        RecoCard.remove(ctx, aId);
                    } catch (Throwable ignored) {}
                }
            });
            Thread t2 = new Thread(new Runnable() {
                public void run() {
                    try {
                        go.await();
                        RecoCard.setDirectUri(ctx, "song", "简单爱",
                                "com.meizu.media.music", "meizu-music://x");
                        RecoCard.setDirectId(ctx, "song", "简单爱",
                                "com.meizu.media.music", "id" + aId, "songmid");
                    } catch (Throwable ignored) {}
                }
            });
            t1.start();
            t2.start();
            go.countDown();
            t1.join();
            t2.join();
            boolean aGone = RecoCard.findById(ctx, aId) == null;
            boolean bHere = RecoCard.findById(ctx, bId) != null;
            if (!aGone || !bHere) {
                lost++;
                if (lost <= 5) System.out.println("LOST i=" + i + " aGone=" + aGone + " bHere=" + bHere);
            }
        }
        System.out.println("race_lost=" + lost);
        System.out.println("race_setup_fail=" + setupFail);
        System.out.println("race_N=" + N);
        System.exit(0);
    }
}
V1368TEST_EOF
JSON_JAR="$HOME/workspace/tools/test-libs/json-20240303.jar"
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -cp "/tmp/bb1373-stubs:/tmp/bb1373-classes:$JSON_JAR:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1373-mediatest \
  /tmp/bb1373-mediatest/Test1368Race.java \
  || { echo "ASSERT FAIL: v1368 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest:/tmp/bb1373-classes:$JSON_JAR:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  com.chenan.flymebobo.Test1368Race > /tmp/bb1373-mediatest/out1368.txt \
  || { echo "ASSERT FAIL: v1368 harness run failed"; exit 1; }
grep -q "^race_lost=0$" /tmp/bb1373-mediatest/out1368.txt \
  || { echo "ASSERT FAIL: v1368 race lost>0"; cat /tmp/bb1373-mediatest/out1368.txt; exit 1; }
grep -q "^race_setup_fail=0$" /tmp/bb1373-mediatest/out1368.txt \
  || { echo "ASSERT FAIL: v1368 race setup failed"; cat /tmp/bb1373-mediatest/out1368.txt; exit 1; }
echo "v1368 functional assertions OK"

# v1369 functional assertions（Test1369，JVM，决策表）：
# 退避窗（60 分钟内跳过取点、满 60 分钟再试）＋超时
# 只认等满超时串＋回落顺序（记住的地点优先于城市）＋
# 空闲栈判定（栈顶 nativePollOnce 才算空闲）。镜像
# 源码里同一套判定（常量与条件与源码一字不差，
# 上面 v1369 源码断言已把源码侧的字符串钉死）。
echo "v1369 functional assertions"
cat > /tmp/bb1373-mediatest/Test1369.java <<'V1369TEST_EOF'
package com.chenan.flymebobo;
public class Test1369 {
    static final long BACKOFF_MS = 60L * 60L * 1000L;
    static boolean skipFix(long lastTimeoutAt, long nowMs) {
        return lastTimeoutAt > 0
                && nowMs - lastTimeoutAt < BACKOFF_MS;
    }
    static boolean isTimeoutFail(String lastAutoFail) {
        return lastAutoFail != null
                && lastAutoFail.contains("single update timeout");
    }
    static int targetChoice(boolean skip, boolean fixOk,
            boolean hasRemembered) {
        if (!skip && fixOk) return 0;
        if (hasRemembered) return 1;
        return 2;
    }
    static boolean isIdleStack(StackTraceElement[] els) {
        try {
            if (els == null || els.length == 0) return false;
            StackTraceElement top = els[0];
            return "android.os.MessageQueue".equals(
                    top.getClassName())
                    && "nativePollOnce".equals(
                            top.getMethodName());
        } catch (Throwable ignored) {
            return false;
        }
    }
    static int checks = 0, fails = 0;
    static void check(String name, boolean cond) {
        checks++;
        if (!cond) {
            fails++;
            System.out.println("FAIL " + name);
        } else {
            System.out.println("ok " + name);
        }
    }
    public static void main(String[] a) {
        long now = 1798260000000L;
        check("backoff/never", !skipFix(0, now));
        check("backoff/30m-ago",
                skipFix(now - 30L * 60L * 1000L, now));
        check("backoff/59m59s-ago",
                skipFix(now - (59L * 60L + 59L) * 1000L, now));
        check("backoff/exactly-60m",
                !skipFix(now - 60L * 60L * 1000L, now));
        check("backoff/61m-ago",
                !skipFix(now - 61L * 60L * 1000L, now));
        check("backoff/future-ts",
                skipFix(now + 60000L, now));
        check("timeout/no-lastknown",
                isTimeoutFail("no fix (no last-known, single update timeout)"));
        check("timeout/stale-lastknown",
                isTimeoutFail("no fix (last-known stale 5h, single update timeout)"));
        check("timeout/no-provider",
                !isTimeoutFail("no provider accepted single update"));
        check("timeout/no-permission",
                !isTimeoutFail("no location permission"));
        check("timeout/no-lm",
                !isTimeoutFail("no LocationManager"));
        check("timeout/null", !isTimeoutFail(null));
        check("timeout/empty", !isTimeoutFail(""));
        check("target/fresh-ok",
                targetChoice(false, true, true) == 0);
        check("target/fresh-ok-no-remembered",
                targetChoice(false, true, false) == 0);
        check("target/backoff-remembered",
                targetChoice(true, false, true) == 1);
        check("target/backoff-no-remembered",
                targetChoice(true, false, false) == 2);
        check("target/fail-remembered",
                targetChoice(false, false, true) == 1);
        check("target/fail-no-remembered",
                targetChoice(false, false, false) == 2);
        StackTraceElement idleTop = new StackTraceElement(
                "android.os.MessageQueue", "nativePollOnce",
                "MessageQueue.java", 123);
        StackTraceElement loopFrame = new StackTraceElement(
                "android.os.Looper", "loop", "Looper.java", 1);
        check("idle/nativePollOnce-top",
                isIdleStack(new StackTraceElement[]{
                        idleTop, loopFrame}));
        check("idle/busy-fastSubstring",
                !isIdleStack(new StackTraceElement[]{
                        new StackTraceElement("java.lang.String",
                                "fastSubstring", "String.java", 1),
                        idleTop}));
        check("idle/top-is-next",
                !isIdleStack(new StackTraceElement[]{
                        new StackTraceElement(
                                "android.os.MessageQueue", "next",
                                "MessageQueue.java", 1),
                        idleTop}));
        check("idle/empty",
                !isIdleStack(new StackTraceElement[]{}));
        check("idle/null", !isIdleStack(null));
        check("idle/other-class-same-method",
                !isIdleStack(new StackTraceElement[]{
                        new StackTraceElement("com.example.Foo",
                                "nativePollOnce", "Foo.java", 1)}));
        System.out.println("checks=" + checks);
        System.out.println("fails=" + fails);
        if (fails > 0) System.exit(1);
    }
}
V1369TEST_EOF
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -d /tmp/bb1373-mediatest \
  /tmp/bb1373-mediatest/Test1369.java \
  || { echo "ASSERT FAIL: v1369 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest" \
  com.chenan.flymebobo.Test1369 > /tmp/bb1373-mediatest/out1369.txt \
  || { echo "ASSERT FAIL: v1369 harness run failed"; exit 1; }
grep -q "^fails=0$" /tmp/bb1373-mediatest/out1369.txt \
  || { echo "ASSERT FAIL: v1369 decision table failed"; cat /tmp/bb1373-mediatest/out1369.txt; exit 1; }
grep -q "^checks=25$" /tmp/bb1373-mediatest/out1369.txt \
  || { echo "ASSERT FAIL: v1369 check count changed"; cat /tmp/bb1373-mediatest/out1369.txt; exit 1; }
echo "v1369 functional assertions OK"
# v1353 fixes functional assertions（Test1353，JVM）：
# (h1) outcomeFor 真值表；(h2) lastOutcome/lastFlyme
# 初始值与读写；(h3) miniwindowNow 回落到静态值（JVM
# 下镜像文件不存在，fileFeature 回 null）。
cat > /tmp/bb1373-mediatest/Test1353.java <<'V1353TEST_EOF'
package com.chenan.flymebobo;

import com.chenan.flymebobo.FeatureFlags;
import com.chenan.flymebobo.MiniWindow;

public class Test1353 {
    public static void main(String[] args) {
        // (h1) outcomeFor truth table.
        System.out.println("out_flyme=" + MiniWindow.outcomeFor(true, true, true, false));
        System.out.println("out_flyme_full=" + MiniWindow.outcomeFor(true, false, false, false));
        System.out.println("out_freeform=" + MiniWindow.outcomeFor(false, true, true, false));
        System.out.println("out_fullscreen=" + MiniWindow.outcomeFor(false, false, true, false));
        System.out.println("out_bare=" + MiniWindow.outcomeFor(false, true, false, true));
        System.out.println("out_bare_full=" + MiniWindow.outcomeFor(false, false, false, true));
        System.out.println("out_fail=" + MiniWindow.outcomeFor(false, true, false, false));
        System.out.println("out_fail_full=" + MiniWindow.outcomeFor(false, false, false, false));
        // (h2) holders start empty/false, then round-trip.
        System.out.println("last_outcome_init=" + MiniWindow.lastOutcome);
        System.out.println("last_flyme_init=" + MiniWindow.lastFlyme);
        MiniWindow.lastOutcome = "flyme";
        MiniWindow.lastFlyme = true;
        System.out.println("last_outcome_rw=" + MiniWindow.lastOutcome);
        System.out.println("last_flyme_rw=" + MiniWindow.lastFlyme);
        // (h3) miniwindowNow falls back to the static value
        // when the mirror file has no key (JVM: no /sdcard).
        FeatureFlags.miniwindow = false;
        System.out.println("mini_now_false=" + FeatureFlags.miniwindowNow());
        FeatureFlags.miniwindow = true;
        System.out.println("mini_now_true=" + FeatureFlags.miniwindowNow());
        System.out.println("V1353 FUNC OK");
    }
}
V1353TEST_EOF
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -cp "/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  -d /tmp/bb1373-mediatest /tmp/bb1373-mediatest/Test1353.java \
  || { echo "ASSERT FAIL: v1353 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest:/tmp/bb1373-classes:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  com.chenan.flymebobo.Test1353 > /tmp/bb1373-mediatest/out1353.txt \
  || { echo "ASSERT FAIL: v1353 harness run failed"; exit 1; }
python3 - /tmp/bb1373-mediatest/out1353.txt <<'V1353FUNC_EOF'
import sys
lines = {}
for ln in open(sys.argv[1], encoding="utf-8").read().splitlines():
    if "=" in ln:
        k, v = ln.split("=", 1)
        lines[k.strip()] = v.strip()
def eq(k, want):
    got = lines.get(k)
    assert got == want, "v1353 func: %s must be %r, got %r" % (k, want, got)
    print("V1353 FUNC %s=%s OK" % (k, got))
# (h1) outcome classification.
eq("out_flyme", "flyme")
eq("out_flyme_full", "flyme")
eq("out_freeform", "freeform")
eq("out_fullscreen", "fullscreen")
eq("out_bare", "bare")
eq("out_bare_full", "bare")
eq("out_fail", "fail")
eq("out_fail_full", "fail")
# (h2) holder defaults + round-trip.
eq("last_outcome_init", "")
eq("last_flyme_init", "false")
eq("last_outcome_rw", "flyme")
eq("last_flyme_rw", "true")
# (h3) miniwindowNow falls back to the static value.
eq("mini_now_false", "false")
eq("mini_now_true", "true")
print("V1353 FUNC outcome+holders+mini-now OK")
V1353FUNC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1353 functional check failed"; exit 1; }
echo "v1353 functional assertions OK"
python3 - "$OUT" <<'V1351DEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for good in ["MediaPlay refill nomore",
             "MediaPlay refill keep",
             "act=next spare=",
             "act=next refill",
             "再多备 5 首同风格",
             "今天同风格的新歌就这一首了",
             "今天同风格的新电影就这一部了"]:
    assert good.encode("utf-8") in dex, "v1351 dex must contain: " + good
    print("V1351 DEX present=" + good + " OK")
V1351DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1351 dex check failed"; exit 1; }
echo "v1351 dex assertions OK"
python3 - "$OUT" <<'V1351FIXDEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for good in ["MediaPlay reco fallback style=",
             "RecoCard lastMusicPkg stale clear",
             "act=next no-style",
             "fallbackStyle",
             "》这样的"]:
    assert good.encode("utf-8") in dex, "v1351 dex must contain: " + good
    print("V1351 DEX present=" + good + " OK")
V1351FIXDEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1351 fixes dex check failed"; exit 1; }
echo "v1351 fixes dex assertions OK"
python3 - "$OUT" <<'V1352FIXDEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for good in ["MediaPlay reco anchor ",
             "MediaPlay reco repick ",
             "MediaPlay reco batch-fill ",
             "MediaPlay reco batch-short ",
             "MediaPlay singers join=",
             "act=next dup-skip",
             "fallbackAnchor",
             "白夜追凶"]:
    assert good.encode("utf-8") in dex, "v1352 dex must contain: " + good
    print("V1352 DEX present=" + good + " OK")
V1352FIXDEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1352 fixes dex check failed"; exit 1; }
echo "v1352 fixes dex assertions OK"
python3 - "$OUT" <<'V1353FIXDEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for good in ["panelMini",
             "panelWin",
             "miniwindowNow",
             "lastOutcome",
             "outcomeFor",
             " win=",
             "act=play panelOpen deepLink"]:
    assert good.encode("utf-8") in dex, "v1353 dex must contain: " + good
    print("V1353 DEX present=" + good + " OK")
V1353FIXDEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1353 fixes dex check failed"; exit 1; }
echo "v1353 fixes dex assertions OK"
python3 - "$OUT" <<'V1354FIXDEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for good in ["Voice panel-open stop",
             "Voice drop panel-open",
             "Voice panel-closed",
             "panel-stop",
             "onPanelOpened",
             "onPanelClosed",
             "awaitPanelAware",
             "requestStop",
             "Voice panel-open drop",
             "Voice chunk stop"]:
    assert good.encode("utf-8") in dex, "v1354 dex must contain: " + good
    print("V1354 DEX present=" + good + " OK")
V1354FIXDEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1354 fixes dex check failed"; exit 1; }
echo "v1354 fixes dex assertions OK"
python3 - "$OUT" <<'V1357VERIFYDEX_EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for good in ["MediaPlay verify local=",
             "MediaPlay reco swap ",
             "MediaPlay reco verified ",
             "same-text",
             "MediaPlay refill dup-skip ",
             "songplay_meizu",
             "AI 核验没通过这首",
             "平台搜到的候选里没有这首",
             "pickMediaIdLocally",
             "candidateMatches",
             "parseMediaVerify",
             "buildVerifyPrompt",
             "fetchParseBiliRetry",
             " attempts="]:
    assert good.encode("utf-8") in dex, "v1357 dex must contain: " + good
    print("V1357 DEX present=" + good + " OK")
# 分味断言（build1357-266fix.sh 同款）：两条诊断行字面量只活在 MainActivity 的 RELEASE_FLAVOR
# 守卫块里（诊断页「问答卡打开 App（测试）」整组），正式版整组摘掉，
# 所以 release 味须不在、selfuse 味须在；与第 7 步的味标题检查同向。
# "songplay_meizu" 不在此列——MorningReceiver 的分发（未守卫）还留着它。
import os
flavor = os.environ.get("FLAVOR", "selfuse")
for t in ["recotest_songplay_meizu",
          "歌曲直放 · QQ音乐/魅族音乐"]:
    found = t.encode("utf-8") in dex
    if flavor == "release":
        assert not found, "v1357 dex release must NOT contain guarded diag row: " + t
    else:
        assert found, "v1357 dex selfuse must contain diag row: " + t
    print("V1357 DEX flavor=%s diag-row=%s found=%s OK" % (flavor, t, found))
for bad in ["AI 和本地没认到同一个 ID",
            "MediaPlay pick local="]:
    assert bad.encode("utf-8") not in dex, "v1357 dex must not contain: " + bad
    print("V1357 DEX absent=" + bad + " OK")
V1357VERIFYDEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1357 verify dex check failed"; exit 1; }
echo "v1357 verify dex assertions OK"
echo "v1358 verify dex assertions"
python3 - <<'V1358DEX_EOF'
import os
dex = "/tmp/bb1373-dex/classes.dex"
assert os.path.isfile(dex), "v1358 dex: classes.dex missing"
b = open(dex, "rb").read()
for s in ["VcodeAi reject via=",
          "VcodeAi verified key=",
          "VcodeAi corrected key=",
          "Light info ai disagree(none)",
          "InfoProofread disagree kind local=",
          "开着：念「你的验证码是」逐位拆开；关着不念。",
          "本地识别出的票务、行程、快递、取件码与验证码会连同完整原文一起发送",
          "rekeyInfoCardKind",
          "isKnownInfoKind",
          "Voice arrival skip vcode-off pkg=",
          "本地规则提出来的验证码是",
          "验证码播报关"]:
    assert s.encode("utf-8") in b, "v1358 dex: must contain " + s
for s in ["safetyMaster",
          "安全开关",
          "安全关时念",
          "安全开着时整条不念",
          "vcode off or safety on",
          "Voice arrival skip vcode pkg=",
          "防护总开关"]:
    assert s.encode("utf-8") not in b, "v1358 dex: must not contain " + s
print("V1358 DEX OK")
V1358DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1358 dex check failed"; exit 1; }
echo "v1358 verify dex assertions OK"
echo "v1359 verify dex assertions"
python3 - <<'V1359DEX_EOF'
import os
dex = "/tmp/bb1373-dex/classes.dex"
assert os.path.isfile(dex), "v1359 dex: classes.dex missing"
b = open(dex, "rb").read()
for s in ["refill-inflight",
          "MediaPlay spares attach ",
          "MediaPlay spares swap ",
          "MediaPlay spares none ",
          "setSparesById",
          "swapMainById",
          "requestMediaPlaySpares",
          "mediaplay-spares-1359",
          "RecoCard spares set id=",
          "RecoCard main swap id="]:
    assert s.encode("utf-8") in b, "v1359 dex: must contain " + s
print("V1359 DEX OK")
V1359DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1359 dex check failed"; exit 1; }
echo "v1359 verify dex assertions OK"
echo "v1360 verify dex assertions"
python3 - <<'V1360DEX_EOF'
import os
dex = "/tmp/bb1373-dex/classes.dex"
assert os.path.isfile(dex), "v1360 dex: classes.dex missing"
b = open(dex, "rb").read()
for s in ["pickChatStreamMethod",
          "findCloseMethod",
          "describeClientMethods",
          "aicyVersionString",
          "SWAP2 MISS chatStream method on ",
          " an object; methods: ",
          "; aicy=",
          "com.meizu.voiceassistant",
          "SWAP2 INSTALL chatStream fork hook:"]:
    assert s.encode("utf-8") in b, "v1360 dex: must contain " + s
print("V1360 DEX OK")
V1360DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1360 dex check failed"; exit 1; }
echo "v1360 verify dex assertions OK"
echo "v1361 verify dex assertions"
python3 - <<'V1361DEX_EOF'
import os
dex = "/tmp/bb1373-dex/classes.dex"
assert os.path.isfile(dex), "v1361 dex: classes.dex missing"
b = open(dex, "rb").read()
for s in ["flymebobo_confirm_gate",
          "lastConfirmTs",
          "pendingConfirms",
          "dedupeDone1361",
          "tryConfirmNow",
          "confirmDue",
          "dedupeExistingOnce",
          "mergedSourceLine",
          "srcDates",
          "XinyuEnh confirm gate allow id=",
          "XinyuEnh confirm gate queued id=",
          "XinyuEnh memory confirmed due id=",
          "XinyuEnh dedupe1361 merged=",
          "美团外卖",
          "stripSongSinger"]:
    assert s.encode("utf-8") in b, "v1361 dex: must contain " + s
print("V1361 DEX OK")
V1361DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1361 dex check failed"; exit 1; }
echo "v1361 verify dex assertions OK"
echo "v1362 verify dex assertions"
python3 - <<'V1362DEX_EOF'
import os
dex = "/tmp/bb1373-dex/classes.dex"
assert os.path.isfile(dex), "v1362 dex: classes.dex missing"
b = open(dex, "rb").read()
for s in ["Voice direct panel-stop node=",
          "(no down, no fail, no fallback)",
          "next leg ownkey",
          "direct down 10m: real failure"]:
    assert s.encode("utf-8") in b, "v1362 dex: must contain " + s
for s in ["-> system tts"]:
    assert s.encode("utf-8") not in b, "v1362 dex: must not contain " + s
print("V1362 DEX OK")
V1362DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1362 dex check failed"; exit 1; }
echo "v1362 verify dex assertions OK"
echo "v1364 verify dex assertions"
python3 - <<'V1364DEX_EOF'
import os
dex = "/tmp/bb1373-dex/classes.dex"
assert os.path.isfile(dex), "v1364 dex: classes.dex missing"
b = open(dex, "rb").read()
for s in ["LedgerNotify local=",
          "LedgerNotify dedup=ai-hit",
          "LedgerNotify dedup=ai-miss",
          "ai=not-trade",
          "LedgerNotify verify hold",
          "LedgerNotify verify no-reply",
          "LedgerNotify verify skip ai-off",
          " ai=ok shop=",
          "aiLedgerVerifyPrompt",
          "flymebobo_ledger_verify",
          "待确认的账",
          "Xinyu ledger backfill1363 queued=",
          "MoneyLedger exact-dup skip"]:
    assert s.encode("utf-8") in b, "v1364 dex: must contain " + s
    print("V1364 DEX present=" + s + " OK")
for s in ["LedgerBill hook ok: factory",
          "LedgerChat hook ok: funnel",
          "LedgerChat type49 talker=",
          "LedgerBill recv kind=",
          "MoneyLedger dedup-skip ",
          "MoneyLedger replace-bill removed=",
          "DEDUP_WINDOW_MS",
          "parseBillJson",
          "parseBillFields",
          "parseBillListJson",
          "parseWeChatPayMsg",
          "gh_3dfda90e39d6",
          "MallTransactionObject",
          "com.tencent.mm.plugin.order.model",
          "com.tencent.mm.storage.g9",
          "shouldInterceptRequest",
          "ledger-hook-mode.txt",
          "LedgerHook mode=",
          "LedgerPay no-amount skip",
          "Xinyu ledger backfill1363 added="]:
    assert s.encode("utf-8") not in b, "v1364 dex: must not contain " + s
    print("V1364 DEX absent=" + s + " OK")
# "com.tencent.mm" stays in the dex on purpose: it is
# LedgerNotify.WECHAT_PKG (notification recognition)
# and the unrelated isChatApp check in XposedEntry.
# The removal is asserted at source level only
# (scope.list must not contain it; hook branch gone).
# "美团外卖付款通知" stays in the dex on purpose: it is the
# display fallback for old Meituan entries (XinyuEnh /
# XinyuEnhActivity show it when an old entry has an empty
# src). The removal is asserted at source level only
# (MorningReceiver must not record new Meituan expenses).
print("V1364 DEX OK")
V1364DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1364 dex check failed"; exit 1; }
echo "v1364 verify dex assertions OK"

# v1365 dex assertions: time-guard 日志、规矩句、「现在时间」
# 标签进 dex；旧的「现在时段」标签与硬编码「现在是傍晚。」
# 不进 dex。
echo "v1365 verify dex assertions"
python3 - <<'V1365DEX_EOF'
import os
dex = "/tmp/bb1373-dex/classes.dex"
assert os.path.isfile(dex), "v1365 dex: classes.dex missing"
b = open(dex, "rb").read()
for s in ["Xinyu time-guard retry",
          "Xinyu time-guard drop",
          "提到时间时只能按 ",
          "不许自己推算或编造钟点",
          "素材里写明的时间按原文说",
          "现在时间"]:
    assert s.encode("utf-8") in b, \
        "v1365 dex: must contain " + s
    print("V1365 DEX present=" + s + " OK")
for s in ["现在时段",
          "现在是傍晚"]:
    assert s.encode("utf-8") not in b, \
        "v1365 dex: must not contain " + s
    print("V1365 DEX absent=" + s + " OK")
print("V1365 DEX OK")
V1365DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1365 dex check failed"; exit 1; }
echo "v1365 verify dex assertions OK"
echo "v1366 verify dex assertions"
python3 - <<'V1366DEX_EOF'
import os
dex = "/tmp/bb1373-dex/classes.dex"
assert os.path.isfile(dex), "v1366 dex: classes.dex missing"
b = open(dex, "rb").read()
for s in ["refund-shop-unknown",
          "shop-platform",
          "平台名占位",
          "留真店名那条",
          "按发通知的平台先记",
          "无法确认是不是真付款时",
          "shopPlaceholder",
          "(平台名兜底)"]:
    assert s.encode("utf-8") in b, "v1366 dex: must contain " + s
    print("V1366 DEX present=" + s + " OK")
print("V1366 DEX OK")
V1366DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1366 dex check failed"; exit 1; }
echo "v1366 verify dex assertions OK"

# v1367 dex assertions：队变广播、面板刷新日志、「正在
# 换…」与三个新方法名进 dex。
echo "v1367 verify dex assertions"
python3 - <<'V1367DEX_EOF'
import os
dex = "/tmp/bb1373-dex/classes.dex"
assert os.path.isfile(dex), "v1367 dex: classes.dex missing"
b = open(dex, "rb").read()
for s in ["RECO_CHANGED",
          "RecoCard panel refresh reco-changed",
          "正在换…",
          "notifyRecoChanged",
          "onRecoChanged",
          "swapPending"]:
    assert s.encode("utf-8") in b, "v1367 dex: must contain " + s
    print("V1367 DEX present=" + s + " OK")
print("V1367 DEX OK")
V1367DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1367 dex check failed"; exit 1; }
echo "v1367 verify dex assertions OK"

# v1368 dex assertions：不感兴趣撤卡日志、补批作废门
# 日志与方法名进 dex。
echo "v1368 verify dex assertions"
python3 - <<'V1368DEX_EOF'
import os
dex = "/tmp/bb1373-dex/classes.dex"
assert os.path.isfile(dex), "v1368 dex: classes.dex missing"
b = open(dex, "rb").read()
for s in ["act=dislike remove",
          "MediaPlay refill void",
          "refillVoid"]:
    assert s.encode("utf-8") in b, "v1368 dex: must contain " + s
    print("V1368 DEX present=" + s + " OK")
print("V1368 DEX OK")
V1368DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1368 dex check failed"; exit 1; }
echo "v1368 verify dex assertions OK"

# v1369 dex assertions：退避＋记住的地点＋空闲 gap
# 日志串与键名进 dex。
echo "v1369 verify dex assertions"
python3 - <<'V1369DEX_EOF'
import os
dex = "/tmp/bb1373-dex/classes.dex"
assert os.path.isfile(dex), "v1369 dex: classes.dex missing"
b = open(dex, "rb").read()
for s in ["Weather auto backoff",
          "Weather target remembered auto",
          "main idle gap",
          "lastAutoPlace",
          "lastLocTimeoutAt",
          "isIdleStack",
          "nativePollOnce"]:
    assert s.encode("utf-8") in b, "v1369 dex: must contain " + s
    print("V1369 DEX present=" + s + " OK")
print("V1369 DEX OK")
V1369DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1369 dex check failed"; exit 1; }
echo "v1369 verify dex assertions OK"
# v1370 source assertions: 后台定位申请——Manifest
# 声明＋权限门三件套＋后台无权限单记一行＋冷启
# 动不动＋后台定位行（位置/两套文案/说明框/跳转）。
echo "v1370 source assertions"
python3 - <<'V1370SRC_EOF'
import sys
def read(p):
    with open(p, encoding="utf-8") as f:
        return f.read()
src = "/tmp/bb1373-src/com/chenan/flymebobo/"
mr = read(src + "MorningReceiver.java")
ma = read(src + "MainActivity.java")
sw = read(src + "SevereWx.java")
man = read("/tmp/bb1373-apktool/AndroidManifest.xml")
# 1) Manifest 声明后台定位权限。
assert "android.permission.ACCESS_BACKGROUND_LOCATION" in man, \
    "v1370 source: manifest must declare ACCESS_BACKGROUND_LOCATION"
print("V1370 SRC present=manifest:ACCESS_BACKGROUND_LOCATION OK")
# 2) 权限门三件套：前台/后台/前台判定，hasLocPerm 用它们；
# 四处调用点一处不少（MorningReceiver 三处 + SevereWx 一处）。
assert "static boolean hasFgLocPerm(Context ctx)" in mr, \
    "v1370 source: hasFgLocPerm must be defined"
assert "static boolean hasBgLocPerm(Context ctx)" in mr, \
    "v1370 source: hasBgLocPerm must be defined"
assert "static boolean isAppForeground(Context ctx)" in mr, \
    "v1370 source: isAppForeground must be defined"
assert "ACCESS_BACKGROUND_LOCATION" in mr, \
    "v1370 source: bg perm constant must be checked"
assert "android.os.Build.VERSION.SDK_INT < 29" in mr, \
    "v1370 source: bg perm must only apply on API 29+"
assert "IMPORTANCE_FOREGROUND" in mr, \
    "v1370 source: foreground check must use IMPORTANCE_FOREGROUND"
i = mr.index("static boolean hasLocPerm(Context ctx)")
j = mr.index("static float accOf(", i)
body = mr[i:j]
assert "hasFgLocPerm(ctx)" in body, \
    "v1370 source: hasLocPerm must check fg perm"
assert "isAppForeground(ctx)" in body, \
    "v1370 source: hasLocPerm must check foreground"
assert "hasBgLocPerm(ctx)" in body, \
    "v1370 source: hasLocPerm must check bg perm"
assert mr.count("hasLocPerm(ctx)") == 3, \
    "v1370 source: MorningReceiver must keep 3 hasLocPerm call sites"
assert sw.count("hasLocPerm(ctx)") == 1, \
    "v1370 source: SevereWx must keep 1 hasLocPerm call site"
print("V1370 SRC present=MorningReceiver:perm-gate OK")
# 3) 后台无权限单独记一行，不和超时混；只在天气腿。
assert "Weather auto leg fail: no background location permission" in mr, \
    "v1370 source: bg-no-perm log must exist"
i = mr.index("private static AutoPlace resolveAutoPlace(")
j = mr.index("private static android.location.Location", i)
body = mr[i:j]
assert "Weather auto leg fail: no background location permission" in body, \
    "v1370 source: bg-no-perm log must be in resolveAutoPlace"
assert body.index("hasFgLocPerm(ctx)") \
    < body.index("Weather auto leg fail: no background location permission"), \
    "v1370 source: bg reason must be judged before logging"
print("V1370 SRC present=MorningReceiver:bg-log OK")
# 4) 冷启动统一申请不动：MainActivity 不含后台权限常量。
assert "ACCESS_BACKGROUND_LOCATION" not in ma, \
    "v1370 source: MainActivity must not request bg perm at cold start"
print("V1370 SRC present=MainActivity:cold-start-unchanged OK")
# 5) 后台定位行：两套文案、说明框全文、跳转方式。
assert "后台定位" in ma, \
    "v1370 source: bg-loc row title must exist"
assert "未开启：后台拿不到定位，天气只能回落设置城市" in ma, \
    "v1370 source: bg-loc off subtitle must exist"
assert "已开启：后台可定位，天气跟人走" in ma, \
    "v1370 source: bg-loc on subtitle must exist"
assert "去开启 ›" in ma, \
    "v1370 source: bg-loc go action must exist"
assert "✓ 已开启" in ma, \
    "v1370 source: bg-loc done action must exist"
assert "开启后台定位" in ma, \
    "v1370 source: bg-loc dialog title must exist"
assert "天气在后台拉取，但系统只给了前台定位权限，后台拿不到点，天气位置只能回落设置城市。" in ma, \
    "v1370 source: bg-loc dialog p1 must exist"
assert "去系统设置里，把轻气泡的位置权限改成「始终允许」，后台就能定位，天气跟人走。" in ma, \
    "v1370 source: bg-loc dialog p2 must exist"
assert "Android 11 起，系统弹框里没有「始终允许」这一档，必须去设置里改。" in ma, \
    "v1370 source: bg-loc dialog note must exist"
assert '"暂不"' in ma, \
    "v1370 source: bg-loc dialog cancel must exist"
assert '"去系统设置"' in ma, \
    "v1370 source: bg-loc dialog go must exist"
assert "ACTION_APPLICATION_DETAILS_SETTINGS" in ma, \
    "v1370 source: bg-loc jump must use app details settings"
# 行位置：在 buildWxLocalRow1264 内，主行 col.addView(row)
# 之后、早上播报时间子行之前；回前台刷新。
i = ma.index("private View buildWxLocalRow1264()")
j = ma.index("private TextView wxLocalBtn1264(", i)
fn = ma[i:j]
assert "col.addView(bgRow);" in fn, \
    "v1370 source: bg-loc row must be added to wx col"
assert fn.index("col.addView(row);") \
    < fn.index("col.addView(bgRow);"), \
    "v1370 source: bg-loc row must come after wx main row"
assert fn.index("col.addView(bgRow);") \
    < fn.index("早上播报时间子行"), \
    "v1370 source: bg-loc row must come before morning sub-row"
assert "refreshWxBgLocRow1370();" in ma, \
    "v1370 source: bg-loc row must refresh on resume"
print("V1370 SRC present=MainActivity:bg-loc-row OK")
print("V1370 SRC OK")
V1370SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1370 source check failed"; exit 1; }
echo "v1370 source assertions OK"

# v1370 functional assertions（Test1370，JVM，决策表）：
# 定位权限门（前台权限/后台权限/前台状态/API 级别）
# ＋失败原因分流（后台无权限单独一行）。镜像源码
# 里同一套判定（条件与源码一字不差，上面 v1370
# 源码断言已把源码侧的字符串钉死）。
echo "v1370 functional assertions"
cat > /tmp/bb1373-mediatest/Test1370.java <<'V1370TEST_EOF'
package com.chenan.flymebobo;
public class Test1370 {
    // 镜像 MorningReceiver.hasLocPerm：前台权限是底子；
    // API 29 以下没有后台定位这档权限、不查；前台时
    // 前台权限够用；后台时须另有后台权限。
    static boolean locAllowed(boolean fgPerm, boolean bgPerm,
            boolean foreground, int sdk) {
        if (!fgPerm) return false;
        if (sdk < 29) return true;
        if (foreground) return true;
        return bgPerm;
    }
    // 镜像 resolveAutoPlace 的失败分流：只在有前台权限、
    // 在后台、又没后台权限时记后台无权限那行。
    static String failReason(boolean fgPerm, boolean bgPerm,
            boolean foreground, int sdk) {
        if (fgPerm && !foreground && sdk >= 29 && !bgPerm) return "bg";
        return "none";
    }
    static int checks = 0, fails = 0;
    static void check(String name, boolean cond) {
        checks++;
        if (!cond) {
            fails++;
            System.out.println("FAIL " + name);
        } else {
            System.out.println("ok " + name);
        }
    }
    public static void main(String[] a) {
        check("gate/fg+bg+foreground",
                locAllowed(true, true, true, 34));
        check("gate/fg+bg+background",
                locAllowed(true, true, false, 34));
        check("gate/fg-only+foreground",
                locAllowed(true, false, true, 34));
        check("gate/fg-only+background",
                !locAllowed(true, false, false, 34));
        check("gate/no-fg+bg+foreground",
                !locAllowed(false, true, true, 34));
        check("gate/neither+background",
                !locAllowed(false, false, false, 34));
        check("gate/neither+foreground",
                !locAllowed(false, false, true, 34));
        check("gate/fg-only+background+sdk28",
                locAllowed(true, false, false, 28));
        check("gate/fg-only+background+sdk29",
                !locAllowed(true, false, false, 29));
        check("gate/fg+bg+background+sdk29",
                locAllowed(true, true, false, 29));
        check("reason/bg-no-perm",
                failReason(true, false, false, 34).equals("bg"));
        check("reason/bg-no-perm+sdk29",
                failReason(true, false, false, 29).equals("bg"));
        check("reason/foreground-no-bg-line",
                failReason(true, false, true, 34).equals("none"));
        check("reason/bg-ok-no-bg-line",
                failReason(true, true, false, 34).equals("none"));
        check("reason/no-fg-no-bg-line",
                failReason(false, false, false, 34).equals("none"));
        check("reason/sdk28-no-bg-line",
                failReason(true, false, false, 28).equals("none"));
        System.out.println("checks=" + checks);
        System.out.println("fails=" + fails);
        if (fails > 0) System.exit(1);
    }
}
V1370TEST_EOF
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -d /tmp/bb1373-mediatest \
  /tmp/bb1373-mediatest/Test1370.java \
  || { echo "ASSERT FAIL: v1370 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest" \
  com.chenan.flymebobo.Test1370 > /tmp/bb1373-mediatest/out1370.txt \
  || { echo "ASSERT FAIL: v1370 harness run failed"; exit 1; }
grep -q "^fails=0$" /tmp/bb1373-mediatest/out1370.txt \
  || { echo "ASSERT FAIL: v1370 decision table failed"; cat /tmp/bb1373-mediatest/out1370.txt; exit 1; }
grep -q "^checks=16$" /tmp/bb1373-mediatest/out1370.txt \
  || { echo "ASSERT FAIL: v1370 check count changed"; cat /tmp/bb1373-mediatest/out1370.txt; exit 1; }
echo "v1370 functional assertions OK"

# v1370 dex assertions：后台无权限日志、行文案、说明框
# 全文、方法名与权限常量串进 dex。
echo "v1370 verify dex assertions"
python3 - <<'V1370DEX_EOF'
import os
dex = "/tmp/bb1373-dex/classes.dex"
assert os.path.isfile(dex), "v1370 dex: classes.dex missing"
b = open(dex, "rb").read()
for s in ["Weather auto leg fail: no background location permission",
          "后台定位",
          "未开启：后台拿不到定位，天气只能回落设置城市",
          "已开启：后台可定位，天气跟人走",
          "去开启 ›",
          "✓ 已开启",
          "开启后台定位",
          "天气在后台拉取，但系统只给了前台定位权限，后台拿不到点，天气位置只能回落设置城市。",
          "去系统设置里，把轻气泡的位置权限改成「始终允许」，后台就能定位，天气跟人走。",
          "Android 11 起，系统弹框里没有「始终允许」这一档，必须去设置里改。",
          "去系统设置",
          "hasBgLocPerm",
          "hasFgLocPerm",
          "isAppForeground",
          "android.permission.ACCESS_BACKGROUND_LOCATION"]:
    assert s.encode("utf-8") in b, "v1370 dex: must contain " + s
    print("V1370 DEX present=" + s + " OK")
print("V1370 DEX OK")
V1370DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1370 dex check failed"; exit 1; }
echo "v1370 verify dex assertions OK"

# v1370 badging assertions：包里声明后台定位权限。
$BT/aapt2 dump badging "$OUT" | grep -q "uses-permission: name='android.permission.ACCESS_BACKGROUND_LOCATION'" \
  || { echo "ASSERT FAIL: v1370 manifest check failed (no ACCESS_BACKGROUND_LOCATION in badging)"; exit 1; }
echo "v1370 verify badging assertions OK"

# v1371 source assertions: 到货播报按通知 key 去重——
# 10 分钟滑动窗＋落盘＋码类/测试 key 豁免＋下游不动。
echo "v1371 source assertions"
python3 - <<'V1371SRC_EOF'
import os, glob
src = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(p):
    with open(p, encoding="utf-8") as f:
        return f.read()
b = read(src + "BubbleWindow.java")
va = read(src + "VoiceAnnouncer.java")
# 1) 常量＋落盘路径＋三件套 helper 在位。
assert "ARRIVAL_DUP_WINDOW_MS" in b, "v1371 source: window constant must exist"
assert "600_000L" in b, "v1371 source: window must be 10 minutes"
assert "flymebobo_arrival_dup.txt" in b, "v1371 source: dup ledger path must exist"
assert "static long arrivalDupLast(String content, String key," in b, "v1371 source: arrivalDupLast must exist"
assert "static String arrivalDupAdd(String content, String key," in b, "v1371 source: arrivalDupAdd must exist"
assert "static long arrivalDupAge(String content, String key," in b, "v1371 source: arrivalDupAge must exist"
assert "ARRIVAL_DUP_MAX = 64" in b, "v1371 source: ledger cap must be 64"
print("V1371 SRC present=BubbleWindow:helpers OK")
# 2) 门在 speakArrival 体内、码类分支之前；日志行一整串。
i = b.index("private void speakArrival(NotifData d)")
j = b.index("private boolean speakArrivalPolished(", i)
fn = b[i:j]
assert 'if (d.code == null && d.key != null' in fn, "v1371 source: gate must skip code notifications"
assert '!d.key.startsWith("voice-test-")' in fn, "v1371 source: gate must skip channel-test keys"
assert "arrivalDupAge(content, d.key," in fn, "v1371 source: gate must judge by key age"
assert "arrivalDupAdd(content," in fn, "v1371 source: gate must refresh timestamp on every delivery"
assert "SettingsStore.readTextRobust(" in fn, "v1371 source: gate must reload ledger from disk"
assert "SettingsStore" in fn and "writeTextRobust(app," in fn, "v1371 source: gate must persist ledger"
assert "Voice arrival dup write fail key=" in fn, "v1371 source: write failure must be logged"
assert 'FileLog.i("Voice drop dup-arrival key="' in fn, "v1371 source: drop log prefix must be one literal"
assert '" ageMs=" + age' in fn, "v1371 source: drop log must carry ageMs"
assert fn.index("Voice drop dup-arrival key=") < fn.index("Voice arrival vcode-speak pkg="), "v1371 source: gate must run before the vcode branch"
print("V1371 SRC present=BubbleWindow:gate OK")
# 3) 调用点不变：speakArrival 4 处（生产 3 处＋通道测试 1 处），
# speakArrivalMerged 2 处（speakArrival 内 1 处＋通道测试 1 处）。
assert b.count("speakArrival(d);") == 4, "v1371 source: speakArrival must keep 4 call sites"
assert b.count("speakArrivalMerged(app,") == 2, "v1371 source: speakArrivalMerged must keep 2 call sites"
print("V1371 SRC present=BubbleWindow:call-sites OK")
# 4) 只动这一片：v1371 标识只出现在 BubbleWindow；
# VoiceAnnouncer 一字不动（门不在它里面）。
for p in glob.glob(src + "*.java"):
    if p.endswith("BubbleWindow.java"):
        continue
    assert "arrivalDup" not in read(p), "v1371 source: dedup must live in BubbleWindow only: " + p
    assert "ARRIVAL_DUP" not in read(p), "v1371 source: dup constants must live in BubbleWindow only: " + p
assert "dup-arrival" not in va, "v1371 source: VoiceAnnouncer must not carry the new gate"
print("V1371 SRC present=tree:only-BubbleWindow OK")
# 5) 不变项：摘要 v1306 窗、30 秒同文去重、队列合并、
# 面板门、码类分支都在。
assert "LIGHT_AI_SEEN_WINDOW_MS" in b, "v1371 source: v1306 summary window must stay"
assert "DEDUPE_WINDOW_MS" in va, "v1371 source: 30s same-text window must stay"
assert "Voice drop dup node=" in va, "v1371 source: 30s same-text drop log must stay"
assert "Voice arrival merged pkg=" in va, "v1371 source: queue merge must stay"
assert "Voice drop panel-open node=" in va, "v1371 source: panel gate must stay"
assert "Voice arrival vcode-speak pkg=" in b, "v1371 source: vcode branch must stay"
assert "vcodeSpeakText(d.code)" in b, "v1371 source: vcode sentence must stay"
print("V1371 SRC present=invariants OK")
print("V1371 SRC OK")
V1371SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1371 source check failed"; exit 1; }
echo "v1371 source assertions OK"

# v1371 functional assertions（Test1371，JVM，决策表）：
# 到货播报 key 去重判定（与 BubbleWindow 里同一套
# 判定一字不差的镜像；源码断言已把源码侧钉死）。
# 测试数据用日志里的真例子：key
# 0|com.facebook.aura|-1477078783|null|10250，三投
# 间隔 2 分 51 秒（171000ms）、7 分 03 秒
# （423000ms）；16:47/16:49 那对间隔 126 秒。
echo "v1371 functional assertions"
cat > /tmp/bb1373-mediatest/Test1371.java <<'V1371TEST_EOF'
package com.chenan.flymebobo;
public class Test1371 {
    static final long WINDOW_MS = 600_000L;
    static final int MAX = 64;
    static String urlEnc(String s) {
        try { return java.net.URLEncoder.encode(s == null ? "" : s, "UTF-8"); }
        catch (Throwable t) { return s == null ? "" : s; }
    }
    // 镜像 BubbleWindow.arrivalDupLast：找 key 的上次投递时刻。
    static long arrivalDupLast(String content, String key, long nowMs) {
        if (content == null || content.isEmpty() || key == null || key.isEmpty()) return -1L;
        String ek;
        try { ek = urlEnc(key.trim()); } catch (Throwable ignored) { return -1L; }
        for (String ln : content.split("\n", -1)) {
            if (ln == null || ln.isEmpty()) continue;
            String[] p = ln.split("\t", -1);
            if (p.length < 2) continue;
            if (!ek.equals(p[0])) continue;
            long ts;
            try { ts = Long.parseLong(p[1].trim()); } catch (Throwable ignored) { continue; }
            if (nowMs - ts > WINDOW_MS) return -1L;
            return ts;
        }
        return -1L;
    }
    // 镜像 BubbleWindow.arrivalDupAdd：刷新 key 的投递时刻。
    static String arrivalDupAdd(String content, String key, long nowMs) {
        java.util.ArrayList<String> kept = new java.util.ArrayList<String>();
        String ek;
        try { ek = urlEnc(key.trim()); } catch (Throwable ignored) { return content == null ? "" : content; }
        try {
            if (content != null && !content.isEmpty()) {
                for (String ln : content.split("\n", -1)) {
                    if (ln == null || ln.isEmpty()) continue;
                    String[] p = ln.split("\t", -1);
                    if (p.length < 2) continue;
                    if (ek.equals(p[0])) continue;
                    long ts;
                    try { ts = Long.parseLong(p[1].trim()); } catch (Throwable ignored) { continue; }
                    if (nowMs - ts > WINDOW_MS) continue;
                    kept.add(ln);
                }
            }
            while (kept.size() >= MAX) kept.remove(0);
            kept.add(ek + "\t" + nowMs);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < kept.size(); i++) {
                if (i > 0) sb.append('\n');
                sb.append(kept.get(i));
            }
            return sb.toString();
        } catch (Throwable ignored) {
            return content == null ? "" : content;
        }
    }
    // 镜像 BubbleWindow.arrivalDupAge：返回 drop 日志 ageMs，不拦返回 -1。
    static long arrivalDupAge(String content, String key, long nowMs) {
        long last = arrivalDupLast(content, key, nowMs);
        if (last < 0) return -1L;
        long age = nowMs - last;
        return age < WINDOW_MS ? age : -1L;
    }
    // 镜像 speakArrival 门条件：码类与诊断测试 key 不进门。
    static boolean gateApplies(String key, boolean hasCode) {
        return !hasCode && key != null && !key.startsWith("voice-test-");
    }
    static int checks = 0, fails = 0;
    static void check(String name, boolean cond) {
        checks++;
        if (!cond) { fails++; System.out.println("FAIL " + name); }
        else { System.out.println("ok " + name); }
    }
    public static void main(String[] a) {
        String fb = "0|com.facebook.aura|-1477078783|null|10250";
        long t0 = 1_700_000_000_000L;
        // 上午三连投：只念第一遍，后两遍 drop，age 从上一次投递算（滑动窗）。
        check("fb/first-speaks", arrivalDupAge("", fb, t0) < 0);
        String c1 = arrivalDupAdd("", fb, t0);
        check("fb/second-drop-age-171000", arrivalDupAge(c1, fb, t0 + 171000) == 171000);
        String c2 = arrivalDupAdd(c1, fb, t0 + 171000);
        check("fb/third-drop-age-423000", arrivalDupAge(c2, fb, t0 + 171000 + 423000) == 423000);
        // 同一 key 隔 11 分钟再投照常念。
        String c3 = arrivalDupAdd(c2, fb, t0 + 594000);
        check("fb/11min-speaks", arrivalDupAge(c3, fb, t0 + 594000 + 660000) < 0);
        // 新 key 照常念。
        check("newkey-speaks", arrivalDupAge(c3, "0|com.facebook.aura|-999|null|10250", t0 + 594000) < 0);
        // 16:47/16:49 那对：第二遍 drop。
        long t1 = 1_700_000_100_000L;
        String p1 = arrivalDupAdd("", fb, t1);
        check("pair/1649-drop-age-126000", arrivalDupAge(p1, fb, t1 + 126000) == 126000);
        // 窗口边界：正好 10 分钟念，599999 毫秒拦。
        check("boundary/600000-speaks", arrivalDupAge(arrivalDupAdd("", fb, t0), fb, t0 + 600000) < 0);
        check("boundary/599999-drop", arrivalDupAge(arrivalDupAdd("", fb, t0), fb, t0 + 599999) == 599999);
        // 过期行：读不到、写时清掉。
        String oldLine = urlEnc("oldkey|pkg") + "\t" + (t0 - 660000);
        check("prune/expired-unreadable", arrivalDupLast(oldLine, "oldkey|pkg", t0) < 0);
        check("prune/expired-removed-on-add", arrivalDupAdd(oldLine, fb, t0).indexOf("oldkey") < 0);
        // 坏行跳过，不影响正常行。
        String messy = "badline-no-tab\n" + urlEnc(fb) + "\t" + t0 + "\nnotanumber\tx";
        check("malformed/skipped", arrivalDupLast(messy, fb, t0) == t0);
        // 空账、空 key 放行。
        check("empty/content-speaks", arrivalDupAge(null, fb, t0) < 0);
        check("empty/key-speaks", arrivalDupAge(c1, null, t0 + 1000) < 0);
        // 同 key 刷新后账里只有一行、时刻是新的。
        String c4 = arrivalDupAdd(c1, fb, t0 + 1000);
        check("refresh/single-row", c4.split("\n", -1).length == 1);
        check("refresh/new-timestamp", arrivalDupLast(c4, fb, t0 + 1000) == t0 + 1000);
        // 超 64 条丢最旧的。
        String many = "";
        for (int k = 0; k < 65; k++) many = arrivalDupAdd(many, "k" + k, t0 + k);
        check("cap/64-lines", many.split("\n", -1).length == 64);
        check("cap/oldest-dropped", arrivalDupLast(many, "k0", t0 + 64) < 0);
        check("cap/newest-kept", arrivalDupLast(many, "k64", t0 + 64) == t0 + 64);
        // 门豁免：码类照常念、诊断测试 key 照常念、普通 key 进门。
        check("exempt/code-speaks", !gateApplies(fb, true));
        check("exempt/testkey-speaks", !gateApplies("voice-test-arrival", false));
        check("exempt/plain-applies", gateApplies(fb, false));
        check("exempt/nullkey-skips", !gateApplies(null, false));
        System.out.println("checks=" + checks);
        System.out.println("fails=" + fails);
        if (fails > 0) System.exit(1);
    }
}
V1371TEST_EOF
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -d /tmp/bb1373-mediatest \
  /tmp/bb1373-mediatest/Test1371.java \
  || { echo "ASSERT FAIL: v1371 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest" \
  com.chenan.flymebobo.Test1371 > /tmp/bb1373-mediatest/out1371.txt \
  || { echo "ASSERT FAIL: v1371 harness run failed"; exit 1; }
grep -q "^fails=0$" /tmp/bb1373-mediatest/out1371.txt \
  || { echo "ASSERT FAIL: v1371 decision table failed"; cat /tmp/bb1373-mediatest/out1371.txt; exit 1; }
grep -q "^checks=22$" /tmp/bb1373-mediatest/out1371.txt \
  || { echo "ASSERT FAIL: v1371 check count changed"; cat /tmp/bb1373-mediatest/out1371.txt; exit 1; }
echo "v1371 functional assertions OK"

# v1371 dex assertions：drop 日志、落盘路径、helper 名进 dex。
echo "v1371 verify dex assertions"
python3 - <<'V1371DEX_EOF'
import os
dex = "/tmp/bb1373-dex/classes.dex"
assert os.path.isfile(dex), "v1371 dex: classes.dex missing"
b = open(dex, "rb").read()
for s in ["Voice drop dup-arrival key=",
          " ageMs=",
          "Voice arrival dup write fail key=",
          "flymebobo_arrival_dup.txt",
          "arrivalDupLast",
          "arrivalDupAdd",
          "arrivalDupAge",
          "voice-test-"]:
    assert s.encode("utf-8") in b, "v1371 dex: must contain " + s
    print("V1371 DEX present=" + s + " OK")
print("V1371 DEX OK")
V1371DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1371 dex check failed"; exit 1; }
echo "v1371 verify dex assertions OK"

# v1372 source assertions: 外卖点单时间——学时间＋设置页＋到点推＋轮换队＋记忆本·食。
echo "v1372 source assertions"
python3 - <<'V1372SRC_EOF'
import glob
src = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(p):
    with open(p, encoding="utf-8") as f:
        return f.read()
m = read(src + "MorningReceiver.java")
n = read(src + "NotificationService.java")
b = read(src + "BubbleWindow.java")
ma = read(src + "MainActivity.java")
xe = read(src + "XinyuEnhActivity.java")
# 1) 学习：helper 全套＋水位线＋扫描节流＋漂移门槛。
for sig in ["static String foodMealKind(int min) {",
            "static int foodMedian(java.util.List<Integer> v) {",
            "static String foodOrderAddHistory(String json,",
            "static int[] foodOrderUsual(String json, String kind) {",
            "static int foodTriggerMin(int usual) {",
            "static boolean foodInOrderWindow(int nowMin, int usual,",
            "static String foodRotateNext(",
            "static void foodRotatePush(Context ctx, String name) {",
            "static String foodOrderPickShop(Context ctx,",
            "static void scanFoodOrderTimes(Context ctx,",
            "public static void clearFoodOrderTime(Context ctx,",
            "static boolean orderedTakeoutSnack("]:
    assert sig in m, "v1372 source: missing helper " + sig
assert "if (min >= 600 && min <= 840) return \"lunch\";" in m, "v1372 source: lunch window must be 10:00-14:00"
assert "if (min >= 960 && min <= 1260) return \"dinner\";" in m, "v1372 source: dinner window must be 16:00-21:00"
assert "if (min > 1260 || min < 60) return \"snack\";" in m, "v1372 source: snack window must be 21:00-01:00"
assert "foodOrderWatermark" in m, "v1372 source: food watermark must exist"
assert "foodOrderHistory" in m, "v1372 source: food history must exist"
assert "orderLunchUsualMin" in m and "orderDinnerUsualMin" in m and "orderSnackUsualMin" in m, "v1372 source: three order keys must exist"
assert "Math.abs(usual - old) >= 20" in m, "v1372 source: drift must be 20 minutes"
assert "FOOD_ROTATE_MAX = 32" in m, "v1372 source: rotate cap must be 32"
assert "flymebobo_food_rotate.txt" in m, "v1372 source: rotate ledger path must exist"
assert "scanFoodOrderTimes(ctx, places);" in m, "v1372 source: sceneTick must call scanFoodOrderTimes"
assert "xinyuBlocked(places, \"routine\"," in m, "v1372 source: blocked meals must not relearn"
print("V1372 SRC present=MorningReceiver:learn OK")
# 2) 到点推：场景心语门＋单侧窗＋三餐选店＋夜宵分支＋换一家。
# v1373: 总开关门换成场景心语（单独开关已撤）。
assert "XinyuCls.aiOn(ctx, XinyuCls.SCENE)" in m, "v1373 source: scMeal must gate on 场景心语"
assert "scene=meal why=scene-off" in m, "v1373 source: scene-off must log"
assert "foodRecoOn(ctx)" not in m, "v1373 source: foodRecoOn must be gone"
assert "foodRecoMaster" not in m, "v1373 source: foodRecoMaster key must be gone"
assert "foodOrderTimeOn(ctx)" not in m, "v1373 source: foodOrderTimeOn must be gone"
assert "foodPushTime(ctx)" not in m, "v1373 source: foodPushTime must be gone"
assert "foodRotateOn(ctx)" not in m, "v1373 source: foodRotateOn must be gone"
assert "\"early30\"" not in m, "v1373 source: early30 must be gone"
assert "foodInOrderWindow(nowMin, ol," in m, "v1372 source: lunch must use single-side window"
assert "foodInOrderWindow(nowMin, od," in m, "v1372 source: dinner must use single-side window"
assert m.count("foodOrderPickShop") == 5, "v1372 source: one shop pick per meal plus foodnext plus definition"
assert m.count(": RecoCard.PKG_MEITUAN);") == 3, "v1373 source: lunch, dinner and snack must pass Meituan pkg (direct arg, ends with );)"
assert m.count(": RecoCard.PKG_MEITUAN;") == 0, "v1373 source: no bare Meituan pkg assignment must remain"
assert "sceneMealSnackDate" in m, "v1372 source: snack once-a-day key must exist"
assert "orderedTakeoutSnack(today, now)" in m, "v1372 source: snack must check already-ordered"
assert "\"foodnext\".equals(act)" in m, "v1372 source: foodnext branch must exist"
assert "FoodOrder answer id=" in m, "v1372 source: foodnext must log"
assert "bumpMealCount(places, today, \"snack\")" in m, "v1372 source: snack must count toward care cap"
print("V1373 SRC present=MorningReceiver:push OK")
# 3) v1373: 旧推法撤了——固定窗／外出段学得点不再进 scMeal
# （外出段学习代码与键本身仍在）；已点跳过／各道门都在。
assert "nowMin >= 680" not in m and "nowMin <= 760" not in m, "v1373 source: lunch fixed window must be gone from scMeal"
assert "nowMin >= 1060" not in m and "nowMin <= 1160" not in m, "v1373 source: dinner fixed window must be gone from scMeal"
assert "mealLunchUsualMin" in m and "mealDinnerUsualMin" in m, "v1373 source: outing-segment keys must stay (learning code)"
assert "mealRecMaterial" not in m, "v1373 source: old meal material builder must be gone"
assert "mealRecLastDate" not in m, "v1373 source: mealRecLastDate bookkeeping must be gone"
assert "orderedTakeoutToday(today, true)" in m, "v1372 source: lunch already-ordered must stay"
assert "orderedTakeoutToday(today, false)" in m, "v1372 source: dinner already-ordered must stay"
assert "timingGateBlocked(ctx)" in m, "v1372 source: timing gate must stay"
assert "sendScenePrep(ctx, places, \"meal\"," in m, "v1372 source: scene prep must stay"
print("V1373 SRC present=MorningReceiver:invariants OK")
# 4) 卡：美团店卡＋推过排队尾。
assert "if (PKG_MEITUAN.equals(recoApp)) {" in n, "v1372 source: meal branch must split Meituan"
assert n.count("c.kind = \"shop\";") == 1, "v1372 source: Meituan meal card must be kind=shop"
assert "MorningReceiver.foodRotatePush(this, c.name);" in n, "v1372 source: offered food shop must join rotation tail"
print("V1372 SRC present=NotificationService:card OK")
# 5) 面板：去看看/换一家＋不抑制＋换中态。
assert b.count("foodnext") == 4, "v1372 source: foodnext must appear 4 times in BubbleWindow"
assert "\"去看看\"" in b, "v1372 source: food card main button must read 去看看"
assert "\"换一家\"" in b, "v1372 source: food card second button must read 换一家"
assert "\"shop\".equals(c.kind)" in b and "\"meal\".equals(c.scene)" in b, "v1372 source: food card must be shop+meal"
print("V1372 SRC present=BubbleWindow:buttons OK")
# 6) v1373: 单独页面整页拿掉——入口、建页、刷新、联动、默认开全撤。
assert "foodreco" not in ma, "v1373 source: foodreco page id must be gone"
assert "buildFoodRecoPage1372" not in ma, "v1373 source: foodreco page builder must be gone"
assert "refreshFoodRecoPage1372" not in ma, "v1373 source: foodreco refresh must be gone"
assert "refreshFoodRecoLinkage1372" not in ma, "v1373 source: foodreco linkage must be gone"
assert "paintFoodPushChips1372" not in ma, "v1373 source: food push chips must be gone"
assert "foodLearnedBox1372" not in ma, "v1373 source: learned rows box must be gone"
assert "\"foodRecoMaster\"" not in ma, "v1373 source: foodRecoMaster key must be gone"
assert "\"foodOrderTime\"" not in ma, "v1373 source: foodOrderTime key must be gone"
assert "\"foodRotate\"" not in ma, "v1373 source: foodRotate key must be gone"
assert "\"foodPushTime\"" not in ma, "v1373 source: foodPushTime key must be gone"
assert "\"early30\"" not in ma, "v1373 source: early30 must be gone"
assert "\"美食推荐\"" not in ma, "v1373 source: 美食推荐 page title must be gone"
assert "\"点单时间记忆\"" not in ma, "v1373 source: 点单时间记忆 row must be gone"
assert "管家 8（v1373" in ma, "v1373 source: 管家 count must be back to 8"
print("V1373 SRC present=MainActivity:page-gone OK")
# 7) 记忆本·食：三行卡＋删除防学回。
assert xe.count("foodOrderCard1372") == 2, "v1372 source: food card must be defined and added"
assert xe.count("hasFoodOrderRows1372") == 5, "v1372 source: food rows gate must be wired 5 times"
assert "\"点单时间（自动学习）\"" in xe, "v1372 source: food card title must exist"
assert "MorningReceiver.clearFoodOrderTime(" in xe, "v1372 source: delete must clear and block"
print("V1372 SRC present=XinyuEnhActivity:memory OK")
# 8) 只动这一片：v1372 标识只出现在上述五文件。
allowed = {"MorningReceiver.java", "NotificationService.java", "BubbleWindow.java", "MainActivity.java", "XinyuEnhActivity.java"}
for p in glob.glob(src + "*.java"):
    name = p.split("/")[-1]
    if name in allowed:
        continue
    t = read(p)
    for k in ["foodOrder", "FoodOrder", "foodRotate", "foodnext", "foodReco", "orderLunch", "orderDinner", "orderSnack", "foodRestock", "foodMealWindow"]:
        assert k not in t, "v1372 source: " + k + " must live in the five files only: " + p
print("V1372 SRC present=tree:five-files OK")
print("V1372 SRC OK")
V1372SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1372 source check failed"; exit 1; }
echo "v1372 source assertions OK"

# v1372 functional assertions（Test1372，JVM，决策表）：
# 纯逻辑 helper 镜像：分餐/中位数/历史/单侧窗/轮换。
# 测试数据用预览与日志里的真例子：11:42（702）、18:35（1115）。
echo "v1372 functional assertions"
mkdir -p /tmp/bb1373-mediatest
cat > /tmp/bb1373-mediatest/Test1372.java <<'V1372TEST_EOF'
import java.util.*;
public class Test1372 {
    // 镜像 MorningReceiver.foodMealKind：午 10:00-14:00，晚 16:00-21:00，夜宵 21:00-次日 01:00。
    static String foodMealKind(int min) {
        if (min >= 600 && min <= 840) return "lunch";
        if (min >= 960 && min <= 1260) return "dinner";
        if (min > 1260 || min < 60) return "snack";
        return null;
    }
    // 镜像 MorningReceiver.foodMedian：排序后取 size/2。
    static int foodMedian(List<Integer> v) {
        if (v == null || v.isEmpty()) return -1;
        Collections.sort(v);
        return v.get(v.size() / 2);
    }
    // 历史镜像：每条 "d|k|m"；同日同餐只留首单。
    static List<String> foodHistAdd(List<String> h, String date, String kind, int min) {
        for (String e : h) {
            String[] p = e.split("\\|", -1);
            if (p.length == 3 && p[0].equals(date) && p[1].equals(kind)) return h;
        }
        List<String> n = new ArrayList<>(h);
        n.add(date + "|" + kind + "|" + min);
        return n;
    }
    static int[] foodUsual(List<String> h, String kind) {
        List<Integer> mins = new ArrayList<>();
        for (String e : h) {
            String[] p = e.split("\\|", -1);
            if (p.length == 3 && p[1].equals(kind)) mins.add(Integer.parseInt(p[2]));
        }
        return new int[]{foodMedian(mins), mins.size()};
    }
    // 镜像 MorningReceiver.foodTriggerMin / foodInOrderWindow。
    // v1373: 提前 30 分钟档已撤——触发分钟就是学到的点，只有到点就推。
    static int foodTriggerMin(int usual) {
        return usual;
    }
    static boolean foodInOrderWindow(int nowMin, int usual, boolean dinner) {
        if (usual < 0) return false;
        int t = foodTriggerMin(usual);
        return nowMin >= t && nowMin <= t + (dinner ? 45 : 40);
    }
    // 镜像 MorningReceiver.foodRotateNext / foodRotatePush（队：先推的在前，32 条上限）。
    static String foodRotateNext(List<String> pool, List<String> queue, String exclude) {
        if (pool == null || pool.isEmpty()) return null;
        for (String s : pool) {
            if (s.equals(exclude)) continue;
            if (!queue.contains(s)) return s;
        }
        for (String s : pool) {
            if (!s.equals(exclude)) return s;
        }
        return null;
    }
    static List<String> foodRotatePush(List<String> q, String name) {
        List<String> n = new ArrayList<>(q);
        n.remove(name);
        n.add(name);
        while (n.size() > 32) n.remove(0);
        return n;
    }
    static int checks = 0, fails = 0;
    static void check(String name, boolean cond) {
        checks++;
        if (!cond) { fails++; System.out.println("FAIL " + name); }
        else { System.out.println("ok " + name); }
    }
    public static void main(String[] a) {
        // 分餐：预览 11:42 午餐、18:35 晚餐；边界 21:00 整点归晚餐、01:01 不学。
        check("meal/lunch-1142", "lunch".equals(foodMealKind(702)));
        check("meal/dinner-1835", "dinner".equals(foodMealKind(1115)));
        check("meal/snack-2101", "snack".equals(foodMealKind(1261)));
        check("meal/snack-0030", "snack".equals(foodMealKind(30)));
        check("meal/dinner-2100", "dinner".equals(foodMealKind(1260)));
        check("meal/lunch-1000", "lunch".equals(foodMealKind(600)));
        check("meal/lunch-1400", "lunch".equals(foodMealKind(840)));
        check("meal/none-1401", foodMealKind(841) == null);
        check("meal/dinner-1600", "dinner".equals(foodMealKind(960)));
        check("meal/none-0101", foodMealKind(61) == null);
        check("meal/none-0959", foodMealKind(599) == null);
        // 中位数：三样本取中间；偶数个取 size/2；空 -1。
        check("median/3", foodMedian(new ArrayList<>(Arrays.asList(702, 700, 705))) == 702);
        check("median/4", foodMedian(new ArrayList<>(Arrays.asList(700, 702, 704, 710))) == 704);
        check("median/empty", foodMedian(new ArrayList<Integer>()) == -1);
        // 历史：同日同餐只留首单；同日不同餐各记；3 次定点（中位数＋样本数）。
        List<String> h = new ArrayList<>();
        h = foodHistAdd(h, "2026-12-29", "lunch", 700);
        h = foodHistAdd(h, "2026-12-29", "lunch", 710);
        check("hist/dedup-sameday", h.size() == 1);
        h = foodHistAdd(h, "2026-12-29", "dinner", 1110);
        check("hist/other-meal", h.size() == 2);
        h = foodHistAdd(h, "2026-12-30", "lunch", 702);
        h = foodHistAdd(h, "2026-12-31", "lunch", 704);
        int[] u = foodUsual(h, "lunch");
        check("hist/usual-702", u[0] == 702);
        check("hist/samples-3", u[1] == 3);
        List<String> h2 = foodHistAdd(new ArrayList<String>(), "2026-12-29", "lunch", 700);
        h2 = foodHistAdd(h2, "2026-12-30", "lunch", 702);
        check("hist/samples-2-not-ready", foodUsual(h2, "lunch")[1] == 2);
        // 单侧窗：午 11:42 到点 [702,742]；没有提前档，672 不在窗内；晚 18:35 [1115,1160]。
        check("window/lunch-ontime-at", foodInOrderWindow(702, 702, false));
        check("window/lunch-ontime-end", foodInOrderWindow(742, 702, false));
        check("window/lunch-ontime-after", !foodInOrderWindow(743, 702, false));
        check("window/lunch-ontime-before", !foodInOrderWindow(701, 702, false));
        check("window/lunch-no-early30-672", !foodInOrderWindow(672, 702, false));
        check("window/lunch-no-early30-671", !foodInOrderWindow(671, 702, false));
        check("window/dinner-end", foodInOrderWindow(1160, 1115, true));
        check("window/dinner-after", !foodInOrderWindow(1161, 1115, true));
        // 触发分钟。
        check("trigger/ontime", foodTriggerMin(702) == 702);
        check("window/dinner-ontime-at", foodInOrderWindow(1115, 1115, true));
        // 轮换：队里没推过的优先；都推过一轮从头；排除当前卡；只剩当前卡没得换；空池不挂卡。
        List<String> pool = Arrays.asList("老灶火锅冒菜", "巷子口小面", "山城鸡公煲");
        check("rotate/next-skips-pushed", "巷子口小面".equals(foodRotateNext(pool, Arrays.asList("老灶火锅冒菜"), null)));
        check("rotate/fresh-round", "老灶火锅冒菜".equals(foodRotateNext(pool, Arrays.asList("老灶火锅冒菜", "巷子口小面", "山城鸡公煲"), null)));
        check("rotate/exclude-current", "山城鸡公煲".equals(foodRotateNext(pool, Arrays.asList("老灶火锅冒菜"), "巷子口小面")));
        check("rotate/only-current-none", foodRotateNext(Arrays.asList("老灶火锅冒菜"), new ArrayList<String>(), "老灶火锅冒菜") == null);
        check("rotate/empty-pool-none", foodRotateNext(new ArrayList<String>(), new ArrayList<String>(), null) == null);
        List<String> q = foodRotatePush(new ArrayList<String>(), "老灶火锅冒菜");
        q = foodRotatePush(q, "巷子口小面");
        q = foodRotatePush(q, "老灶火锅冒菜");
        check("rotate/push-to-tail", q.equals(Arrays.asList("巷子口小面", "老灶火锅冒菜")));
        List<String> big = new ArrayList<>();
        for (int k = 0; k < 33; k++) big = foodRotatePush(big, "s" + k);
        check("rotate/cap-32", big.size() == 32 && !big.contains("s0") && big.contains("s32"));
        check("rotate/empty-queue-first", "老灶火锅冒菜".equals(foodRotateNext(pool, new ArrayList<String>(), null)));
        System.out.println("checks=" + checks);
        System.out.println("fails=" + fails);
        if (fails > 0) System.exit(1);
    }
}
V1372TEST_EOF
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -d /tmp/bb1373-mediatest \
  /tmp/bb1373-mediatest/Test1372.java \
  || { echo "ASSERT FAIL: v1372 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest" \
  Test1372 > /tmp/bb1373-mediatest/out1373.txt \
  || { echo "ASSERT FAIL: v1372 harness run failed"; exit 1; }
grep -q "^fails=0$" /tmp/bb1373-mediatest/out1373.txt \
  || { echo "ASSERT FAIL: v1372 decision table failed"; cat /tmp/bb1373-mediatest/out1373.txt; exit 1; }
grep -q "^checks=37$" /tmp/bb1373-mediatest/out1373.txt \
  || { echo "ASSERT FAIL: v1372 check count changed"; cat /tmp/bb1373-mediatest/out1373.txt; exit 1; }
echo "v1372 functional assertions OK"

# v1372 dex assertions：日志前缀、落盘路径、helper 名、设置页与卡片文案进 dex。
# v1373: 「点单时间记忆」「美食推荐」两串随单独页面一起撤了（不在 dex 里了）。
echo "v1372 verify dex assertions"
python3 - <<'V1372DEX_EOF'
import os
dex = "/tmp/bb1373-dex/classes.dex"
assert os.path.isfile(dex), "v1372 dex: classes.dex missing"
b = open(dex, "rb").read()
for s in ["FoodOrder learn meal=",
          "FoodOrder scan new=",
          "FoodOrder rotate push shop=",
          "flymebobo_food_rotate.txt",
          "foodRotateNext",
          "foodOrderPickShop",
          "scanFoodOrderTimes",
          "换一家",
          "去看看",
          "点单时间（自动学习）",
          "foodnext",
          "orderLunchUsualMin",
          "sceneMealSnackDate"]:
    assert s.encode("utf-8") in b, "v1372 dex: must contain " + s
    print("V1372 DEX present=" + s + " OK")
print("V1372 DEX OK")
V1372DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1372 dex check failed"; exit 1; }
echo "v1372 verify dex assertions OK"

# v1373 source assertions：场景心语门已在 v1372 块里改过；这里断补货时间门
# ＋学时间常开＋换着推常开三处。
echo "v1373 source assertions"
python3 - <<'V1373SRC_EOF'
import glob
src = "/tmp/bb1373-src/com/chenan/flymebobo/"
def read(p):
    with open(p, encoding="utf-8") as f:
        return f.read()
m = read(src + "MorningReceiver.java")
# 1) 补货时间门：scRestock 先认是不是美食、再过推窗；推了算一次该餐。
assert "foodRestockMealKind(ctx, r, now)" in m, "v1373 source: scRestock must classify food restock"
assert "foodMealWindowOpen(ctx, places, now," in m, "v1373 source: scRestock must check the meal window"
assert "scene=restock why=time-gate" in m, "v1373 source: restock gate block must log"
assert "bumpMealCount(places, dateOfMs(now)," in m, "v1373 source: sent food restock must count toward the meal"
# 2) 三个 helper 在位。
for sig in ["static String foodRestockMealKind(Context ctx,",
            "static boolean foodRestockNameHit(Context ctx,",
            "static boolean foodMealWindowOpen(Context ctx,"]:
    assert sig in m, "v1373 source: missing helper " + sig
assert "RecoCard.PKG_WAIMAI.equals(app)" in m, "v1373 source: food restock must recognize 美团外卖"
assert "RecoCard.PKG_MEITUAN.equals(app)" in m, "v1373 source: food restock must recognize 美团"
assert "\"me.ele\".equals(app)" in m, "v1373 source: food restock must recognize 饿了么"
assert "foodOrderShops(ctx)" in m, "v1373 source: food restock must consult the 常点 pool"
assert "\"sceneMealLunchDate\"" in m and "\"sceneMealDinnerDate\"" in m and "\"sceneMealSnackDate\"" in m, "v1373 source: window must check already-pushed today"
assert "orderedTakeoutToday(today, true)" in m and "orderedTakeoutToday(today, false)" in m, "v1373 source: window must check already-ordered"
assert "orderedTakeoutSnack(today, now)" in m, "v1373 source: window must check already-ordered snack"
# 3) 学时间常开、换着推常开：开关早退与哈希分支都撤了。
assert "if (!foodOrderTimeOn(ctx)) return;" not in m, "v1373 source: learn scan must not early-return on a switch"
assert "today.hashCode()" not in m, "v1373 source: day-hash shop pick must be gone"
print("V1373 SRC OK")
V1373SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1373 source check failed"; exit 1; }
echo "v1373 source assertions OK"

# v1373 functional assertions（Test1373，JVM，决策表）：
# 纯逻辑 helper 镜像：补货是不是美食（渠道／常点池）＋推窗开没开。
# 测试数据用 2026-12-30 的真例子：19:46（1186）、21:24（1284）、22:28（1348）、
# 夜宵已学 6 次 22:28、午餐没定点、晚餐只学 1 次、冒大仙成都鲜冒菜。
echo "v1373 functional assertions"
mkdir -p /tmp/bb1373-mediatest
cat > /tmp/bb1373-mediatest/Test1373.java <<'V1373TEST_EOF'
import java.util.*;
public class Test1373 {
    // 镜像 MorningReceiver.foodMealKind。
    static String foodMealKind(int min) {
        if (min >= 600 && min <= 840) return "lunch";
        if (min >= 960 && min <= 1260) return "dinner";
        if (min > 1260 || min < 60) return "snack";
        return null;
    }
    // 镜像 MorningReceiver.foodTriggerMin / foodInOrderWindow（v1373：只有到点就推）。
    static int foodTriggerMin(int usual) {
        return usual;
    }
    static boolean foodInOrderWindow(int nowMin, int usual, boolean dinner) {
        if (usual < 0) return false;
        int t = foodTriggerMin(usual);
        return nowMin >= t && nowMin <= t + (dinner ? 45 : 40);
    }
    // 镜像 MorningReceiver.foodRestockNameHit。
    static boolean foodRestockNameHit(List<String> pool, String key) {
        if (key == null || key.isEmpty()) return false;
        for (String s : pool) {
            if (!s.isEmpty() && (key.contains(s) || s.contains(key))) return true;
        }
        return false;
    }
    // 镜像 MorningReceiver.foodRestockMealKind。
    static String foodRestockMealKind(String recoApp, String dedupKey, String recoName, List<String> pool, int nowMin) {
        boolean food = false;
        if ("com.sankuai.meituan.takeoutnew".equals(recoApp)
                || "com.sankuai.meituan".equals(recoApp)
                || "me.ele".equals(recoApp)) {
            food = true;
        }
        if (!food) {
            food = foodRestockNameHit(pool, dedupKey) || foodRestockNameHit(pool, recoName);
        }
        if (!food) return null;
        return foodMealKind(nowMin);
    }
    // 镜像 MorningReceiver.foodMealWindowOpen（usual/samples/nowMin/今天推过/今天点过）。
    static boolean foodMealWindowOpen(String kind, int usual, int samples, int nowMin, boolean pushedToday, boolean orderedToday) {
        if (kind == null) return false;
        boolean dinner = "dinner".equals(kind);
        if (usual < 0 || samples < 3) return false;
        if (!foodInOrderWindow(nowMin, usual, dinner)) return false;
        if (pushedToday) return false;
        if (orderedToday) return false;
        return true;
    }
    static int checks = 0, fails = 0;
    static void check(String name, boolean cond) {
        checks++;
        if (!cond) { fails++; System.out.println("FAIL " + name); }
        else { System.out.println("ok " + name); }
    }
    public static void main(String[] a) {
        List<String> pool = Arrays.asList("曼玲粥店", "美团外卖·冒大仙成都鲜冒菜", "美团外卖·饭饱香（阳光城店）");
        String waimai = "com.sankuai.meituan.takeoutnew";
        // 补货是不是美食：19:46 与 21:24 都是外卖渠道，按当时那一餐认。
        check("kind/waimai-1946-dinner", "dinner".equals(foodRestockMealKind(waimai, "美团外卖·冒大仙成都鲜冒菜", "冒大仙成都鲜冒菜", pool, 1186)));
        check("kind/waimai-2124-snack", "snack".equals(foodRestockMealKind(waimai, "美团外卖·冒大仙成都鲜冒菜", "冒大仙成都鲜冒菜", pool, 1284)));
        check("kind/waimai-2228-snack", "snack".equals(foodRestockMealKind(waimai, "美团外卖·冒大仙成都鲜冒菜", "冒大仙成都鲜冒菜", pool, 1348)));
        check("kind/waimai-1500-none", foodRestockMealKind(waimai, "美团外卖·冒大仙成都鲜冒菜", "冒大仙成都鲜冒菜", pool, 900) == null);
        check("kind/taobao-none", foodRestockMealKind("com.taobao.taobao", "纸巾", "纸巾", pool, 1348) == null);
        check("kind/pool-hit-snack", "snack".equals(foodRestockMealKind("", "美团外卖·冒大仙成都鲜冒菜", "冒大仙成都鲜冒菜", pool, 1348)));
        check("kind/ele-1946-dinner", "dinner".equals(foodRestockMealKind("me.ele", "饿了么·冒大仙成都鲜冒菜", "冒大仙成都鲜冒菜", pool, 1186)));
        check("kind/dish-hit-snack", "snack".equals(foodRestockMealKind("", "冒大仙成都鲜冒菜", "冒菜", pool, 1348)));
        // 推窗：19:46 晚餐没定点拦下；21:24 夜宵没到点拦下；22:28 到点推一次；过点不补。
        check("gate/dinner-not-learned", !foodMealWindowOpen("dinner", -1, 1, 1186, false, false));
        check("gate/snack-2124-before", !foodMealWindowOpen("snack", 1348, 6, 1284, false, false));
        check("gate/snack-2228-at", foodMealWindowOpen("snack", 1348, 6, 1348, false, false));
        check("gate/snack-2308-end", foodMealWindowOpen("snack", 1348, 6, 1388, false, false));
        check("gate/snack-2309-after", !foodMealWindowOpen("snack", 1348, 6, 1389, false, false));
        check("gate/snack-pushed-today", !foodMealWindowOpen("snack", 1348, 6, 1350, true, false));
        check("gate/snack-ordered-today", !foodMealWindowOpen("snack", 1348, 6, 1350, false, true));
        check("gate/lunch-not-learned", !foodMealWindowOpen("lunch", -1, 0, 702, false, false));
        check("gate/lunch-1142-at", foodMealWindowOpen("lunch", 702, 3, 702, false, false));
        check("gate/lunch-1222-end", foodMealWindowOpen("lunch", 702, 3, 742, false, false));
        check("gate/lunch-1223-after", !foodMealWindowOpen("lunch", 702, 3, 743, false, false));
        check("gate/dinner-1835-at", foodMealWindowOpen("dinner", 1115, 3, 1115, false, false));
        check("gate/dinner-1920-end", foodMealWindowOpen("dinner", 1115, 3, 1160, false, false));
        System.out.println("checks=" + checks);
        System.out.println("fails=" + fails);
        if (fails > 0) System.exit(1);
    }
}
V1373TEST_EOF
$JDK/bin/javac -nowarn -encoding UTF-8 \
  -d /tmp/bb1373-mediatest \
  /tmp/bb1373-mediatest/Test1373.java \
  || { echo "ASSERT FAIL: v1373 harness compile failed"; exit 1; }
$JDK/bin/java -Dfile.encoding=UTF-8 -cp "/tmp/bb1373-mediatest" \
  Test1373 > /tmp/bb1373-mediatest/out1373.txt \
  || { echo "ASSERT FAIL: v1373 harness run failed"; exit 1; }
grep -q "^fails=0$" /tmp/bb1373-mediatest/out1373.txt \
  || { echo "ASSERT FAIL: v1373 decision table failed"; cat /tmp/bb1373-mediatest/out1373.txt; exit 1; }
grep -q "^checks=21$" /tmp/bb1373-mediatest/out1373.txt \
  || { echo "ASSERT FAIL: v1373 check count changed"; cat /tmp/bb1373-mediatest/out1373.txt; exit 1; }
echo "v1373 functional assertions OK"

# v1373 dex assertions：新日志行与新 helper 名进 dex。
echo "v1373 verify dex assertions"
python3 - <<'V1373DEX_EOF'
import os
dex = "/tmp/bb1373-dex/classes.dex"
assert os.path.isfile(dex), "v1373 dex: classes.dex missing"
b = open(dex, "rb").read()
for s in [" scene=meal why=scene-off",
          " scene=restock why=time-gate",
          "foodRestockMealKind",
          "foodMealWindowOpen",
          "foodRestockNameHit"]:
    assert s.encode("utf-8") in b, "v1373 dex: must contain " + s
    print("V1373 DEX present=" + s + " OK")
print("V1373 DEX OK")
V1373DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1373 dex check failed"; exit 1; }
echo "v1373 verify dex assertions OK"

echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
$BT/aapt2 dump badging "$OUT" | grep -q "versionCode='1373'" || { echo "ASSERT FAIL: versionCode must be 1373"; exit 1; }
$BT/aapt2 dump badging "$OUT" | grep -q "versionName='2.6.7'" || { echo "ASSERT FAIL: versionName must be 2.6.7"; exit 1; }
echo "versionCode 1373 / versionName 2.6.7 OK"
