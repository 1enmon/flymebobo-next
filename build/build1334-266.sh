# build1334-266 / 2.6.6.1334 正式包：正式 2.6.6，versionCode 1334，FLAVOR=release，由 v1334 树状态打包（与测试线 v1334 同内容，只换正式味）。
# v1334（面板卡片「打开」跟普通通知同步打开方式，走
# miniwindow 设置：小窗/全屏；wei 2026-12-19 07:43「是的」
# 点头）：① 新 MiniWindow.java——打开 App 的窗口模式只
# 有这一份实现（原 BubbleWindow 三份私有方法搬过来，
# prepareFlymeMiniWindow / clearFlymeMiniWindow /
# makeFreeformOptions + startActivity：窗口模式打开＋失
# 败回落裸拉起＋1.5 秒前台复核）；② BubbleWindow
# openIntent / openPendingIntent 改调 MiniWindow，
# recoOpenDirect（面板侧主路）把写死的 false 改成
# FeatureFlags.miniwindow；③ MorningReceiver
# openRecoPlan / launchAppPkg 加 freeform 参数走
# MiniWindow，打开动作传 miniwindow、放歌动作传
# false（放歌不动）；④ 顺手补 META-INF/xposed/
# scope.list 加一行 system——v1333 系统框架钩的静态
# 作用域缺这一项，LSPosed 里加不进去、钩子永远跑不
# 起来（wei 07:53–07:56 纠正：框架那项就是 system）。
# 只改实现文件（见 v1334 断言块）；v1333 系统框架钩、
# v1332 魅族音乐例外＋跳过原因、v1331 SceneRelay 探针、
# v1330 AI 补标、v1329 按习惯推荐、v1328 推荐卡来源规
# 则、v1327 充电樱花树、v1326 手动教深链、v1325 五分
# 钟取消断言块保留在本脚本；新增 v1334 断言块。
# 正式 2.6.6 包：FLAVOR=release 运行，RELEASE_FLAVOR=true，
# 彩云 seed 不进包，调试/测试行按发布味移除校验。
# 只打正式包，不推库、不发 Release（发版另由哥哥点头后做）。
# 正式 2.6.6 包：FLAVOR=release 运行，RELEASE_FLAVOR=true，
# 彩云 seed 不进包，调试/测试行按发布味移除校验。
# 只打正式包，不推库、不发 Release（发版另由哥哥点头后做）。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-modular/src
SRC=/tmp/bb1334-src
APKTOOL_DIR=$HOME/workspace/flymebobo-modular/build/apktool
FLAVOR=${FLAVOR:-selfuse}
if [ "$FLAVOR" = "release" ]; then
  OUT=$HOME/workspace/flymebobo-2.6.6-v1334.apk
else
  OUT=$HOME/workspace/flymebobo-2.6.6-v1334-test.apk
fi
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked, same as every self-use build since
# v1080 and as baked into the v1111 baseline). The
# repo source keeps the formal value false; both
# directions asserted.
rm -rf /tmp/bb1334-src && cp -r $REPO_SRC /tmp/bb1334-src
python3 - <<'PYEOF'
p = "/tmp/bb1334-src/com/chenan/flymebobo/FestSkin.java"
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
awk '/^--- a\/com\/chenan\/flymebobo\/MainActivity/{exit} {print}' $HOME/workspace/flymebobo-modular/build/amap-selfuse.patch > /tmp/bb1334-amap-mr.patch
patch -p1 -d $SRC < /tmp/bb1334-amap-mr.patch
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
p = "/tmp/bb1334-src/com/chenan/flymebobo/FeatureFlags.java"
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
s = open("/tmp/bb1334-src/com/chenan/flymebobo/RootAppDb.java", encoding="utf-8").read()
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
s = open("/tmp/bb1334-src/com/chenan/flymebobo/RootAppDb.java", encoding="utf-8").read()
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
s = open("/tmp/bb1334-src/com/chenan/flymebobo/RootAppDb.java", encoding="utf-8").read()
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
s = open("/tmp/bb1334-src/com/chenan/flymebobo/RootAppDb.java", encoding="utf-8").read()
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
s = open("/tmp/bb1334-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
m = open("/tmp/bb1334-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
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
i = s.index("maybeOfferMentionCard(String text,")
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
s = open("/tmp/bb1334-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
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
s = open("/tmp/bb1334-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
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
b = open("/tmp/bb1334-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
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
src = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
src = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
src = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
adt = open("/tmp/bb1334-src/com/chenan/flymebobo/AicyDirectTts.java", encoding="utf-8").read()
va = open("/tmp/bb1334-src/com/chenan/flymebobo/VoiceAnnouncer.java", encoding="utf-8").read()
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
s = open("/tmp/bb1334-src/com/chenan/flymebobo/InfoParse.java", encoding="utf-8").read()
b = open("/tmp/bb1334-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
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
s = open("/tmp/bb1334-src/com/chenan/flymebobo/InfoParse.java", encoding="utf-8").read()
b = open("/tmp/bb1334-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
n = open("/tmp/bb1334-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
x = open("/tmp/bb1334-src/com/chenan/flymebobo/XposedEntry.java", encoding="utf-8").read()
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
src = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
for s in ["想到什么就说什么",
          "每天 07:30 由维护线生成",
          "只发标题与正文；验证码类永不发送",
          "口径：条目永不按时间过期",
          "防护总开关",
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
rm -rf /tmp/bb1334-classes /tmp/bb1334-dex /tmp/bb1334-stubs /tmp/bb1334-driver-classes /tmp/bb1334-driver-dex && mkdir -p /tmp/bb1334-classes /tmp/bb1334-dex /tmp/bb1334-stubs /tmp/bb1334-driver-classes /tmp/bb1334-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1334-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-modular/src-stubs/android/view/*.java
# v1248: javac 失败即停（本脚本无 set -e，v1248
# 首轮曾因 NotificationService.java 一个未声明
# 变量导致 javac 报错、脚本照常往下走，产出缺
# NotificationService 的坏包；是 dex 检查拦住
# 的。从此主编译与驱动编译都加出口守卫）。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1334-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1334-classes $SRC/com/chenan/flymebobo/*.java $SRC/com/chenan/flymebobo/shade/*.java \
  || { echo "ASSERT FAIL: javac failed (main sources)"; exit 1; }
echo "javac main OK"

# 1b. Driver classes (StreamDriver + CallDriver), compiled and dexed
# separately into assets/stream_driver.bin, same as the historical line.
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1334-driver-classes \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/CallDriver.java \
  || { echo "ASSERT FAIL: javac failed (driver sources)"; exit 1; }
echo "javac driver OK"
cd /tmp/bb1334-driver-classes && $JDK/bin/jar --create --file /tmp/bb1334-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1334-driver-dex /tmp/bb1334-driver.jar

# 2. Dex (r8 8.5.35 D8, same as the historical line).
cd /tmp/bb1334-classes && $JDK/bin/jar --create --file /tmp/bb1334-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1334-dex /tmp/bb1334-classes.jar

# 2b. Temp apktool copy: version bump in the COPY only.
rm -rf /tmp/bb1334-apktool && cp -r $APKTOOL_DIR /tmp/bb1334-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.6.6.1334/' -e 's/versionCode: 538/versionCode: 1334/' /tmp/bb1334-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1334-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1334-apktool

# 3. Resources (apktool must use --use-aapt2).
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1334-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1334-base.apk")
zo = zipfile.ZipFile("/tmp/bb1334-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1334-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1334-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1334-unsigned.apk /tmp/bb1334-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1334-signed.apk /tmp/bb1334-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1334-signed.apk
cp /tmp/bb1334-signed.apk "$OUT"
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
src = open("/tmp/bb1334-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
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
src = open("/tmp/bb1334-src/com/chenan/flymebobo/XinyuEnhActivity.java", encoding="utf-8").read()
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
src = open("/tmp/bb1334-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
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
xe = open("/tmp/bb1334-src/com/chenan/flymebobo/XinyuEnh.java", encoding="utf-8").read()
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
src = open("/tmp/bb1334-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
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
rdf = open("/tmp/bb1334-src/com/chenan/flymebobo/RestDayFile.java", encoding="utf-8").read()
for frag in ["flymebobo_restday",
             "public static TreeSet<String> restDays(",
             "public static TreeSet<String> workDays(",
             "public static void addRestDay(",
             "public static void addWorkDay(",
             "public static void removeRestDay(",
             "public static void removeWorkDay("]:
    assert frag in rdf, "v1261 source: missing in RestDayFile: " + frag
    print("V1261 SRC present=RestDayFile:%s OK" % frag)
xe = open("/tmp/bb1334-src/com/chenan/flymebobo/XinyuEnhActivity.java", encoding="utf-8").read()
for frag in ['"restday".equals(mode)',
             "buildRestDay()",
             "buildRestDayGroup(",
             "pickRestDay(",
             "DatePickerDialog"]:
    assert frag in xe, "v1261 source: missing in XinyuEnhActivity: " + frag
    print("V1261 SRC present=XinyuEnhActivity:%s OK" % frag)
ma = open("/tmp/bb1334-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
for frag in ['buildMemEntryRow("休息日",',
             '"restday",',
             'addSearch("休息日",',
             "ACTIVITY_RECOGNITION"]:
    assert frag in ma, "v1261 source: missing in MainActivity: " + frag
    print("V1261 SRC present=MainActivity:%s OK" % frag)
man = open("/tmp/bb1334-apktool/AndroidManifest.xml", encoding="utf-8").read()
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
mr = open("/tmp/bb1334-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
ns = open("/tmp/bb1334-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
bw = open("/tmp/bb1334-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
xe = open("/tmp/bb1334-src/com/chenan/flymebobo/XposedEntry.java", encoding="utf-8").read()
ma = open("/tmp/bb1334-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
xa = open("/tmp/bb1334-src/com/chenan/flymebobo/XinyuEnhActivity.java", encoding="utf-8").read()
xenh = open("/tmp/bb1334-src/com/chenan/flymebobo/XinyuEnh.java", encoding="utf-8").read()
ap = open("/tmp/bb1334-src/com/chenan/flymebobo/AiPrompts.java", encoding="utf-8").read()
bf = open("/tmp/bb1334-src/com/chenan/flymebobo/BedtimeFile.java", encoding="utf-8").read()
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
mr = open("/tmp/bb1334-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
xenh = open("/tmp/bb1334-src/com/chenan/flymebobo/XinyuEnh.java", encoding="utf-8").read()
xa = open("/tmp/bb1334-src/com/chenan/flymebobo/XinyuEnhActivity.java", encoding="utf-8").read()
ma = open("/tmp/bb1334-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
qf = open("/tmp/bb1334-src/com/chenan/flymebobo/QuietHoursFile.java", encoding="utf-8").read()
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
ma = open("/tmp/bb1334-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
mr = open("/tmp/bb1334-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
ns = open("/tmp/bb1334-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
wmf = open("/tmp/bb1334-src/com/chenan/flymebobo/WxMorningFile.java", encoding="utf-8").read()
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
ma = open("/tmp/bb1334-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
mr = open("/tmp/bb1334-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
ns = open("/tmp/bb1334-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
bw = open("/tmp/bb1334-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
ss = open("/tmp/bb1334-src/com/chenan/flymebobo/SettingsStore.java", encoding="utf-8").read()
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
ma = open("/tmp/bb1334-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
mr = open("/tmp/bb1334-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
bw = open("/tmp/bb1334-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
wd = open("/tmp/bb1334-src/com/chenan/flymebobo/WxDualFile.java", encoding="utf-8").read()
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
mr = open("/tmp/bb1334-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
ma = open("/tmp/bb1334-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
bw = open("/tmp/bb1334-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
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
# v1323: A-120「你的彩云 Key，彩云优先 · 高德兜底」
# 已删，计数 12 → 11。
import re
lits = []
for fname, src in [("MainActivity", ma), ("MorningReceiver", mr),
                   ("BubbleWindow", bw)]:
    for m in re.finditer(r'"[^"\n]*彩云[^"\n]*"', src):
        lits.append((fname, src[:m.start()].count("\n") + 1, m.group(0)[:18]))
assert len(lits) == 11, "v1267 source: expected exactly 11 彩云 literals, got %d: %s" % (len(lits), lits)
print("V1267 SRC 彩云-literal-count=11 OK")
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
mr = open("/tmp/bb1334-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
ns = open("/tmp/bb1334-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
bw = open("/tmp/bb1334-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
ir = open("/tmp/bb1334-src/com/chenan/flymebobo/InfoRemindReceiver.java", encoding="utf-8").read()
ap = open("/tmp/bb1334-src/com/chenan/flymebobo/AiPrompts.java", encoding="utf-8").read()
xc = open("/tmp/bb1334-src/com/chenan/flymebobo/XinyuCls.java", encoding="utf-8").read()
ff = open("/tmp/bb1334-src/com/chenan/flymebobo/FeatureFlags.java", encoding="utf-8").read()
xe = open("/tmp/bb1334-src/com/chenan/flymebobo/XposedEntry.java", encoding="utf-8").read()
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
ns = open("/tmp/bb1334-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
ss = open("/tmp/bb1334-src/com/chenan/flymebobo/SettingsStore.java", encoding="utf-8").read()
mr = open("/tmp/bb1334-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
ab = open("/tmp/bb1334-src/com/chenan/flymebobo/AicyBorrow.java", encoding="utf-8").read()
lt = open("/tmp/bb1334-src/com/chenan/flymebobo/LearnedTags.java", encoding="utf-8").read()
ma = open("/tmp/bb1334-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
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
ns = open("/tmp/bb1334-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
bw = open("/tmp/bb1334-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
lt = open("/tmp/bb1334-src/com/chenan/flymebobo/LearnedTags.java", encoding="utf-8").read()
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
man = open("/tmp/bb1334-apktool/AndroidManifest.xml", encoding="utf-8").read()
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
par = read("PanelActionReceiver.java")
mr = read("MorningReceiver.java")
bw = read("BubbleWindow.java")
ns = read("NotificationService.java")
man = open("/tmp/bb1334-apktool/AndroidManifest.xml",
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
par = read("PanelActionReceiver.java")
mr = read("MorningReceiver.java")
bw = read("BubbleWindow.java")
man = open("/tmp/bb1334-apktool/AndroidManifest.xml",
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
bw = read("BubbleWindow.java")
ns = read("NotificationService.java")
ap = read("AiPrompts.java")
man = open("/tmp/bb1334-apktool/AndroidManifest.xml", encoding="utf-8").read()
# 31a. 打开通道：openIntent / openPendingIntent 成功
# 分支调 dismissLightPanel（openPendingIntent 各两处）；
# 失败分支不收。v1334：openIntent 改调
# MiniWindow.startActivity——原来两条成功分支并成一条，
# 只剩一处 dismiss（if (ok) 里）；行为不变（成功收一次、
# 失败不收）。
def method_body(src, sig):
    s = src.index(sig)
    e = src.index("\n    private ", s + len(sig))
    return src[s:e]
oi = method_body(bw, "private boolean openIntent(")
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
# v1334: launchAppPkg 多了 freeform 参数——放歌那路传 false
#（全屏，不动）；panel 没拉起时仍走 launchAppPkg 兜底。
assert "launchAppPkg(ctx, pkg, false)" in ra, \
    "v1284 source: recoAction play must launchAppPkg when panel did not"
assert "RecoPlay fgLaunch pkg=" in ra, \
    "v1284 source: recoAction must log fgLaunch"
assert "launched=" in ra, \
    "v1284 source: recoAction must keep launched= log"
assert "com.meizu.media.music" not in ra, \
    "v1284 source: recoAction must not hardcode a music pkg"
print("V1284 SRC present=MR:recoAction-fg-launch OK")
op = method_body(mr, "private static boolean openRecoPlan(")
# v1334: launchAppPkg 多了 freeform 参数——打开动作把
# freeform 透传进去（打开传 miniwindow、放歌传 false）。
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
man = open("/tmp/bb1334-apktool/AndroidManifest.xml",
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
rl = open("/tmp/bb1334-src/com/chenan/flymebobo/RootLearn.java", encoding="utf-8").read()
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
man = open("/tmp/bb1334-apktool/AndroidManifest.xml", encoding="utf-8").read()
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
src = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
src = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
xe = open("/tmp/bb1334-src/com/chenan/flymebobo/XinyuEnhActivity.java", encoding="utf-8").read()
ns = open("/tmp/bb1334-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
ma = open("/tmp/bb1334-src/com/chenan/flymebobo/MemoryActivity.java", encoding="utf-8").read()
rl = open("/tmp/bb1334-src/com/chenan/flymebobo/RootLearn.java", encoding="utf-8").read()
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
man = open("/tmp/bb1334-apktool/AndroidManifest.xml", encoding="utf-8").read()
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
base = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
src = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
src = "/tmp/bb1334-src/com/chenan/flymebobo/"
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
# no second copy of the Flyme logic, play branch untouched (still false)
for good in ["MiniWindow.startActivity(app, intent,",
             "MiniWindow.makeFreeformOptions(",
             "openIntent(it, FeatureFlags.miniwindow)",
             "RecoCard open direct mode="]:
    assert good in bw, "v1334 source: BubbleWindow must contain: " + good
    print("V1334 SRC present=BubbleWindow:" + good + " OK")
for bad in ["private boolean prepareFlymeMiniWindow",
            "private void clearFlymeMiniWindow",
            "private android.os.Bundle makeFreeformOptions"]:
    assert bad not in bw, "v1334 source: BubbleWindow must not keep a second copy: " + bad
    print("V1334 SRC absent=BubbleWindow second copy:" + bad + " OK")
assert "openIntent(it, false)" in bw, "v1334 source: play branch must stay fullscreen (openIntent(it, false))"
print("V1334 SRC present=play branch still fullscreen OK")
# MorningReceiver: open passes miniwindow, play passes false, no raw starts
for good in ["MiniWindow.startActivity(",
             "openRecoPlan(ctx, p, c, false)",
             "launchAppPkg(ctx, pkg, false)",
             "FeatureFlags.miniwindow)",
             "RecoCard open mode=",
             "RecoCard launch pkg="]:
    assert good in mr, "v1334 source: MorningReceiver must contain: " + good
    print("V1334 SRC present=MorningReceiver:" + good + " OK")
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
assert len(have) == 7, "v1334 source: scope.list must have exactly 7 entries"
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
assert len(have) == 7, "v1334 dex/apk: scope.list in APK must have exactly 7 entries"
print("V1334 APK scope.list has system + original 6 OK")
V1334DEX_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1334 dex check failed"; exit 1; }
echo "v1334 dex assertions OK"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
$BT/aapt2 dump badging "$OUT" | grep -q "versionCode='1334'" || { echo "ASSERT FAIL: versionCode must be 1334"; exit 1; }
$BT/aapt2 dump badging "$OUT" | grep -q "versionName='2.6.6.1334'" || { echo "ASSERT FAIL: versionName must be 2.6.6.1334"; exit 1; }
echo "versionCode 1334 / versionName 2.6.6.1334 OK"
