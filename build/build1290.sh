# build1290 / 2.6.5.1290 测试包：
# v1290（wei 2026-12-16 18:24 定「全部都应用都采
# 用深链吧，包括音乐推荐这些」；基线 v1289）：v1289
# 全部内容＋音乐推荐也走深链。
# v1289 的内容（五域替老分类＋顶栏全撤＋学习与隐私
# 搬家＋听/玩/看都上卡＋附近推荐直接导航＋看剧深链）
# 原样保留，见 build1289.sh 头注。
# v1290 只加一件事——音乐推荐走搜歌深链：点歌卡
# 「放」先试搜歌深链（resolveOpen，song 档），搜得
# 到就直接进音乐 App 搜这首歌（不走 MediaSession
# 续队列——续队列放的是上次那首，不是推荐这首，
# wei 2026-12-16 07:55 问过「他只能播放上次播放
# 的歌吗」）；搜不到回落到原有 Session/前台拉起
# ＋等 Session 按播放。深链：网易云 orpheus://search、
# QQ音乐 qqmusic://search、酷狗 kugouURL://search、
# 酷我 kuwo://search，按同款 pattern 给候选（scheme
# 已核实，search 路径是候选）。resolveOpen 里 song
# 档走 search 之前先运行时验（uriResolves），认不
# 出就回落，不发错链。面板侧与 App 侧「放」都先试
# 深链；面板走通时 App 侧不再发 RECO_PLAY。
# 其余应用：店/东西/视频/导航本来就有深链（美团/
# 淘宝搜、视频搜剧、高德导航）；游戏/App 没有搜的
# 概念，打开 App 本身就是深链（launch 档），不再
# 另加。
# 测试包，不推库、不发版。
# FLAVOR=selfuse（默认）出测试包，FLAVOR=release 出
# 正式校验（本版只打测试味）。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-modular/src
SRC=/tmp/bb1290-src
APKTOOL_DIR=$HOME/workspace/flymebobo-modular/build/apktool
FLAVOR=${FLAVOR:-selfuse}
if [ "$FLAVOR" = "release" ]; then
  OUT=$HOME/workspace/flymebobo-2.6.5-v1290.apk
else
  OUT=$HOME/workspace/flymebobo-2.6.5-v1290-test.apk
fi
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked, same as every self-use build since
# v1080 and as baked into the v1111 baseline). The
# repo source keeps the formal value false; both
# directions asserted.
rm -rf /tmp/bb1290-src && cp -r $REPO_SRC /tmp/bb1290-src
python3 - <<'PYEOF'
p = "/tmp/bb1290-src/com/chenan/flymebobo/FestSkin.java"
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
awk '/^--- a\/com\/chenan\/flymebobo\/MainActivity/{exit} {print}' $HOME/workspace/flymebobo-modular/build/amap-selfuse.patch > /tmp/bb1290-amap-mr.patch
patch -p1 -d $SRC < /tmp/bb1290-amap-mr.patch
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
p = "/tmp/bb1290-src/com/chenan/flymebobo/FeatureFlags.java"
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

# v1290 source assertions（五域替老分类＋顶栏全撤＋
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
  || { echo "ASSERT FAIL: v1290 MemorySub bare 常用 fix missing"; exit 1; }
grep -q 'rl.startsWith("app")' $SRC/com/chenan/flymebobo/NotificationService.java \
  || { echo "ASSERT FAIL: v1290 mention APP-strip missing"; exit 1; }
if grep -q 'buildTopSeg1286' $SRC/com/chenan/flymebobo/XinyuEnhActivity.java; then
  echo "ASSERT FAIL: v1290 buildTopSeg1286 must be gone"; exit 1;
fi
grep -q '"learnprivacy"' $SRC/com/chenan/flymebobo/MainActivity.java \
  || { echo "ASSERT FAIL: v1290 learnprivacy row missing"; exit 1; }
grep -q 'PKG_AMAP' $SRC/com/chenan/flymebobo/RecoCard.java \
  || { echo "ASSERT FAIL: v1290 RecoCard PKG_AMAP missing"; exit 1; }
grep -q 'naviUriFor' $SRC/com/chenan/flymebobo/RecoCard.java \
  || { echo "ASSERT FAIL: v1290 RecoCard naviUriFor missing"; exit 1; }
grep -q 'parseShowName' $SRC/com/chenan/flymebobo/NotificationService.java \
  || { echo "ASSERT FAIL: v1290 parseShowName missing"; exit 1; }
grep -q 'mentionAppFallback' $SRC/com/chenan/flymebobo/NotificationService.java \
  || { echo "ASSERT FAIL: v1290 mentionAppFallback missing"; exit 1; }
grep -q 'mentionNaviFallback' $SRC/com/chenan/flymebobo/NotificationService.java \
  || { echo "ASSERT FAIL: v1290 mentionNaviFallback missing"; exit 1; }
grep -q '"navi"' $SRC/com/chenan/flymebobo/BubbleWindow.java \
  || { echo "ASSERT FAIL: v1290 BubbleWindow navi button missing"; exit 1; }
grep -q 'bilibili://search' $SRC/com/chenan/flymebobo/RecoCard.java \
  || { echo "ASSERT FAIL: v1290 RecoCard bilibili search missing"; exit 1; }
grep -q 'uriResolves' $SRC/com/chenan/flymebobo/RecoCard.java \
  || { echo "ASSERT FAIL: v1290 RecoCard uriResolves missing"; exit 1; }
grep -q 'orpheus://search' $SRC/com/chenan/flymebobo/RecoCard.java \
  || { echo "ASSERT FAIL: v1290 RecoCard orpheus search missing"; exit 1; }
grep -q 'qqmusic://search' $SRC/com/chenan/flymebobo/RecoCard.java \
  || { echo "ASSERT FAIL: v1290 RecoCard qqmusic search missing"; exit 1; }
grep -q 'deepLink' $SRC/com/chenan/flymebobo/BubbleWindow.java \
  || { echo "ASSERT FAIL: v1290 BubbleWindow play deepLink missing"; exit 1; }
grep -q 'act=play panelOpen deepLink' $SRC/com/chenan/flymebobo/MorningReceiver.java \
  || { echo "ASSERT FAIL: v1290 MorningReceiver play deepLink missing"; exit 1; }
echo "v1290 source assertions OK"

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# src-stubs: @hide API compile-time stubs, symbols only, never packaged.
# NOTE (modular step): the shade subpackage is listed explicitly —
# the historical line only globbed the top-level package.
rm -rf /tmp/bb1290-classes /tmp/bb1290-dex /tmp/bb1290-stubs /tmp/bb1290-driver-classes /tmp/bb1290-driver-dex && mkdir -p /tmp/bb1290-classes /tmp/bb1290-dex /tmp/bb1290-stubs /tmp/bb1290-driver-classes /tmp/bb1290-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1290-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-modular/src-stubs/android/view/*.java
# v1248: javac 失败即停（本脚本无 set -e，v1248
# 首轮曾因 NotificationService.java 一个未声明
# 变量导致 javac 报错、脚本照常往下走，产出缺
# NotificationService 的坏包；是 dex 检查拦住
# 的。从此主编译与驱动编译都加出口守卫）。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1290-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1290-classes $SRC/com/chenan/flymebobo/*.java $SRC/com/chenan/flymebobo/shade/*.java \
  || { echo "ASSERT FAIL: javac failed (main sources)"; exit 1; }
echo "javac main OK"

# 1b. Driver classes (StreamDriver + CallDriver), compiled and dexed
# separately into assets/stream_driver.bin, same as the historical line.
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1290-driver-classes \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/CallDriver.java \
  || { echo "ASSERT FAIL: javac failed (driver sources)"; exit 1; }
echo "javac driver OK"
cd /tmp/bb1290-driver-classes && $JDK/bin/jar --create --file /tmp/bb1290-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1290-driver-dex /tmp/bb1290-driver.jar

# 2. Dex (r8 8.5.35 D8, same as the historical line).
cd /tmp/bb1290-classes && $JDK/bin/jar --create --file /tmp/bb1290-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1290-dex /tmp/bb1290-classes.jar

# 2b. Temp apktool copy: version bump in the COPY only.
rm -rf /tmp/bb1290-apktool && cp -r $APKTOOL_DIR /tmp/bb1290-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.6.5.1290/' -e 's/versionCode: 538/versionCode: 1290/' /tmp/bb1290-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1290-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1290-apktool

# 3. Resources (apktool must use --use-aapt2).
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1290-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1290-base.apk")
zo = zipfile.ZipFile("/tmp/bb1290-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1290-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1290-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1290-unsigned.apk /tmp/bb1290-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1290-signed.apk /tmp/bb1290-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1290-signed.apk
cp /tmp/bb1290-signed.apk "$OUT"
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
src = open("/tmp/bb1290-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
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
src = open("/tmp/bb1290-src/com/chenan/flymebobo/XinyuEnhActivity.java", encoding="utf-8").read()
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
src = open("/tmp/bb1290-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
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
xe = open("/tmp/bb1290-src/com/chenan/flymebobo/XinyuEnh.java", encoding="utf-8").read()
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
src = open("/tmp/bb1290-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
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
rdf = open("/tmp/bb1290-src/com/chenan/flymebobo/RestDayFile.java", encoding="utf-8").read()
for frag in ["flymebobo_restday",
             "public static TreeSet<String> restDays(",
             "public static TreeSet<String> workDays(",
             "public static void addRestDay(",
             "public static void addWorkDay(",
             "public static void removeRestDay(",
             "public static void removeWorkDay("]:
    assert frag in rdf, "v1261 source: missing in RestDayFile: " + frag
    print("V1261 SRC present=RestDayFile:%s OK" % frag)
xe = open("/tmp/bb1290-src/com/chenan/flymebobo/XinyuEnhActivity.java", encoding="utf-8").read()
for frag in ['"restday".equals(mode)',
             "buildRestDay()",
             "buildRestDayGroup(",
             "pickRestDay(",
             "DatePickerDialog"]:
    assert frag in xe, "v1261 source: missing in XinyuEnhActivity: " + frag
    print("V1261 SRC present=XinyuEnhActivity:%s OK" % frag)
ma = open("/tmp/bb1290-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
for frag in ['buildMemEntryRow("休息日",',
             '"restday",',
             'addSearch("休息日",',
             "ACTIVITY_RECOGNITION"]:
    assert frag in ma, "v1261 source: missing in MainActivity: " + frag
    print("V1261 SRC present=MainActivity:%s OK" % frag)
man = open("/tmp/bb1290-apktool/AndroidManifest.xml", encoding="utf-8").read()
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
mr = open("/tmp/bb1290-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
ns = open("/tmp/bb1290-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
bw = open("/tmp/bb1290-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
xe = open("/tmp/bb1290-src/com/chenan/flymebobo/XposedEntry.java", encoding="utf-8").read()
ma = open("/tmp/bb1290-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
xa = open("/tmp/bb1290-src/com/chenan/flymebobo/XinyuEnhActivity.java", encoding="utf-8").read()
xenh = open("/tmp/bb1290-src/com/chenan/flymebobo/XinyuEnh.java", encoding="utf-8").read()
ap = open("/tmp/bb1290-src/com/chenan/flymebobo/AiPrompts.java", encoding="utf-8").read()
bf = open("/tmp/bb1290-src/com/chenan/flymebobo/BedtimeFile.java", encoding="utf-8").read()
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
mr = open("/tmp/bb1290-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
xenh = open("/tmp/bb1290-src/com/chenan/flymebobo/XinyuEnh.java", encoding="utf-8").read()
xa = open("/tmp/bb1290-src/com/chenan/flymebobo/XinyuEnhActivity.java", encoding="utf-8").read()
ma = open("/tmp/bb1290-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
qf = open("/tmp/bb1290-src/com/chenan/flymebobo/QuietHoursFile.java", encoding="utf-8").read()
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
ma = open("/tmp/bb1290-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
mr = open("/tmp/bb1290-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
ns = open("/tmp/bb1290-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
wmf = open("/tmp/bb1290-src/com/chenan/flymebobo/WxMorningFile.java", encoding="utf-8").read()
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
ma = open("/tmp/bb1290-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
mr = open("/tmp/bb1290-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
ns = open("/tmp/bb1290-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
bw = open("/tmp/bb1290-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
ss = open("/tmp/bb1290-src/com/chenan/flymebobo/SettingsStore.java", encoding="utf-8").read()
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
ma = open("/tmp/bb1290-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
mr = open("/tmp/bb1290-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
bw = open("/tmp/bb1290-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
wd = open("/tmp/bb1290-src/com/chenan/flymebobo/WxDualFile.java", encoding="utf-8").read()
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
mr = open("/tmp/bb1290-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
ma = open("/tmp/bb1290-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
bw = open("/tmp/bb1290-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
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
mr = open("/tmp/bb1290-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
ns = open("/tmp/bb1290-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
bw = open("/tmp/bb1290-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
ir = open("/tmp/bb1290-src/com/chenan/flymebobo/InfoRemindReceiver.java", encoding="utf-8").read()
ap = open("/tmp/bb1290-src/com/chenan/flymebobo/AiPrompts.java", encoding="utf-8").read()
xc = open("/tmp/bb1290-src/com/chenan/flymebobo/XinyuCls.java", encoding="utf-8").read()
ff = open("/tmp/bb1290-src/com/chenan/flymebobo/FeatureFlags.java", encoding="utf-8").read()
xe = open("/tmp/bb1290-src/com/chenan/flymebobo/XposedEntry.java", encoding="utf-8").read()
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
ns = open("/tmp/bb1290-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
ss = open("/tmp/bb1290-src/com/chenan/flymebobo/SettingsStore.java", encoding="utf-8").read()
mr = open("/tmp/bb1290-src/com/chenan/flymebobo/MorningReceiver.java", encoding="utf-8").read()
ab = open("/tmp/bb1290-src/com/chenan/flymebobo/AicyBorrow.java", encoding="utf-8").read()
lt = open("/tmp/bb1290-src/com/chenan/flymebobo/LearnedTags.java", encoding="utf-8").read()
ma = open("/tmp/bb1290-src/com/chenan/flymebobo/MainActivity.java", encoding="utf-8").read()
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
ns = open("/tmp/bb1290-src/com/chenan/flymebobo/NotificationService.java", encoding="utf-8").read()
bw = open("/tmp/bb1290-src/com/chenan/flymebobo/BubbleWindow.java", encoding="utf-8").read()
lt = open("/tmp/bb1290-src/com/chenan/flymebobo/LearnedTags.java", encoding="utf-8").read()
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
base = "/tmp/bb1290-src/com/chenan/flymebobo/"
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
# 搜深链三条原样在 RecoCard。
rc = read("RecoCard.java")
for s in ["imeituan://www.meituan.com/search?q=",
          "taobao://s.taobao.com/search?q=",
          "meituanwaimai://waimai.meituan.com/search?query="]:
    assert s in rc, "v1271 source: scheme missing: " + s
    print("V1271 SRC present=RecoCard:scheme OK")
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
    # v1290: “记忆里有这家的链接”那档说明行已按 wei
    # 2026-12-16 定整段删掉，不再断言它在 dex 里（见 §37）。
    # v1290 fix: 问答卡打开 App（测试）是测试行标题，release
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
base = "/tmp/bb1290-src/com/chenan/flymebobo/"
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
base = "/tmp/bb1290-src/com/chenan/flymebobo/"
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
man = open("/tmp/bb1290-apktool/AndroidManifest.xml", encoding="utf-8").read()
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
base = "/tmp/bb1290-src/com/chenan/flymebobo/"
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
base = "/tmp/bb1290-src/com/chenan/flymebobo/"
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
base = "/tmp/bb1290-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
par = read("PanelActionReceiver.java")
mr = read("MorningReceiver.java")
bw = read("BubbleWindow.java")
ns = read("NotificationService.java")
man = open("/tmp/bb1290-apktool/AndroidManifest.xml",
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
base = "/tmp/bb1290-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
par = read("PanelActionReceiver.java")
mr = read("MorningReceiver.java")
bw = read("BubbleWindow.java")
man = open("/tmp/bb1290-apktool/AndroidManifest.xml",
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
base = "/tmp/bb1290-src/com/chenan/flymebobo/"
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
base = "/tmp/bb1290-src/com/chenan/flymebobo/"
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
base = "/tmp/bb1290-src/com/chenan/flymebobo/"
def read(n):
    return open(base + n, encoding="utf-8").read()
bw = read("BubbleWindow.java")
ns = read("NotificationService.java")
ap = read("AiPrompts.java")
man = open("/tmp/bb1290-apktool/AndroidManifest.xml", encoding="utf-8").read()
# 31a. 打开通道：openIntent / openPendingIntent 成功
# 分支调 dismissLightPanel（各两处）；失败分支不收。
def method_body(src, sig):
    s = src.index(sig)
    e = src.index("\n    private ", s + len(sig))
    return src[s:e]
oi = method_body(bw, "private boolean openIntent(")
opi = method_body(bw, "private boolean openPendingIntent(")
assert oi.count("dismissLightPanel();") == 2, \
    "v1280 source: openIntent must dismiss twice, got %d" % oi.count("dismissLightPanel();")
print("V1280 SRC present=BW:openIntent-dismiss-x2 OK")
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
assert '(material == null? "": material)\n+ sceneFullMaterial()' in ns, \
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
base = "/tmp/bb1290-src/com/chenan/flymebobo/"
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
assert "launchAppPkg(ctx, pkg)" in ra, \
    "v1284 source: recoAction play must launchAppPkg when panel did not"
assert "RecoPlay fgLaunch pkg=" in ra, \
    "v1284 source: recoAction must log fgLaunch"
assert "launched=" in ra, \
    "v1284 source: recoAction must keep launched= log"
assert "com.meizu.media.music" not in ra, \
    "v1284 source: recoAction must not hardcode a music pkg"
print("V1284 SRC present=MR:recoAction-fg-launch OK")
op = method_body(mr, "private static boolean openRecoPlan(")
assert "launchAppPkg(ctx, p.pkg)" in op, \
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
base = "/tmp/bb1290-src/com/chenan/flymebobo/"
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
base = "/tmp/bb1290-src/com/chenan/flymebobo/"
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
base = "/tmp/bb1290-src/com/chenan/flymebobo/"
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
man = open("/tmp/bb1290-apktool/AndroidManifest.xml",
        encoding="utf-8").read()
# 喜好层：五大类固定 + 常看 + 六项归属映射。
for s in ["H_WATCH = \"常看\"", "TASTE_DOMAINS",
        "tasteDomainOf", "supplementDomainOf",
        "subsOfTaste"]:
    assert s in ms, "v1285 source: %s missing from MemorySub" % s
print("V1285 SRC present=MemorySub:taste-layer OK")
# 自补小类只在五大类下：登记先验 domain 在五大类里，
# 且无「开新大类」的路。
assert "for (String d : TASTE_DOMAINS)" in ms, \
    "v1285 source: registerCustomSub must gate on TASTE_DOMAINS"
assert "registerCustomSub(ctx," in ss, \
    "v1285 source: SelfSupplement must register subs via MemorySub"
print("V1285 SRC present=MemorySub:self-sub-under-5-domains OK")
# 自我补充一个机制：行为→记忆点→推荐同一份账，
# 含未注意到的缺口发现、反馈闭环、30 天退场、加密。
for s in ["learnFromBehavior", "discoverGap",
        "domainForTopic", "feedback", "pruneStale",
        "AiKey.encrypt"]:
    assert s in ss, "v1285 source: %s missing from SelfSupplement" % s
assert "他养宠物" in ss and "乐器" in ss, \
    "v1285 source: SelfSupplement must learn pet/instrument"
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
assert "喜好学习" in ap and "习惯六档" in ap, \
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
base = "/tmp/bb1290-src/com/chenan/flymebobo/"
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
# v1290: 顶栏全撤——buildTopSeg1286 必须不在，
# buildLearn1286 还在（学习与隐私页本身保留，
# 只改入口：从「我的 › 数据·安全·关于 › 安全」进）。
assert "buildTopSeg1286" not in xe, \
    "v1290 source: buildTopSeg1286 must be gone"
assert "buildLearn1286" in xe, \
    "v1290 source: learn page missing"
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
# 37. v1290 checks: 源码级（推荐卡 buildRecoCard 里 sub 与
# foot 两处小字整段已删，正文按钮高度还在）＋dex 级
# （两处显示文本不在）。
python3 - <<'V1290SRC_EOF'
base = "/tmp/bb1290-src/com/chenan/flymebobo/"
bw = open(base + "BubbleWindow.java", encoding="utf-8").read()
a = bw.index("private View buildRecoCard")
b = bw.index("private View buildTodoReminderCard", a)
body = bw[a:b]
for s in ["答完消失", "拉起来接着放", "点「打开」，直接打开",
        "记忆里有这家的链接", "打开并自动搜出", "TextView sub",
        "TextView foot"]:
    assert s not in body, "v1290 source: %s still in buildRecoCard" % s
assert "body.setText(c.text)" in body, \
    "v1290 source: reco body must stay"
assert '"放"' in body and '"不要"' in body, \
    "v1290 source: reco buttons must stay"
assert "tripCardH()" in body, \
    "v1290 source: reco card height must stay"
print("V1290 SRC absent=buildRecoCard:sub+foot OK")
# 学习与隐私闪退修：buildLearn1286 里 card() 建的三张卡
# （how/src/priv）不能再 box.addView 一次（card() 内已加，
# 重复加抛 IllegalStateException，2026-12-16 15:49:18
# v1286 真机崩溃）；卡本身与卡内内容不动。
xe = open(base + "XinyuEnhActivity.java", encoding="utf-8").read()
a2 = xe.index("private void buildLearn1286()")
b2 = xe.index("private void buildOverview1247", a2)
learn = xe[a2:b2]
for s in ["box.addView(how)", "box.addView(src)",
        "box.addView(priv)"]:
    assert s not in learn, \
        "v1290 source: %s still in buildLearn1286" % s
for s in ["LinearLayout how = card();",
        "LinearLayout src = card();",
        "LinearLayout priv = card();"]:
    assert s in learn, "v1290 source: %s must stay" % s
print("V1290 SRC absent=buildLearn1286:dup-addView OK")
# 输入法学习两处根因修：① maybeDailyScan 必须调
# learnRound（以前是死代码，全树零调用）；② 魅族
# 版搜狗包名必须在词表里。
ss = open(base + "SelfSupplement.java", encoding="utf-8").read()
a3 = ss.index("public static void maybeDailyScan")
b3 = ss.index("public static List<JSONObject> listPoints", a3)
scan = ss[a3:b3]
assert "RootLearn.learnRound(ctx)" in scan, \
    "v1290 source: maybeDailyScan must call learnRound"
print("V1290 SRC present=maybeDailyScan:learnRound OK")
rl = open(base + "RootLearn.java", encoding="utf-8").read()
assert "com.sohu.inputmethod.sogou.meizu" in rl, \
    "v1290 source: meizu sogou glob missing"
print("V1290 SRC present=readImeWords:meizu-glob OK")
# 词表再扩五家＋通用兜底＋每路调试日志（只记路径
# 和字节数，不记词内容）。
for s in ["com.tencent.wetype",
        "com.google.android.inputmethod.latin",
        "com.touchtype.swiftkey",
        "org.fcitx.fcitx5.android",
        "com.sohu.inputmethod.sogou.xiaomi",
        "/data/data/*inputmethod*/files/*user*",
        "RootLearn ime glob="]:
    assert s in rl, "v1290 source: %s missing from RootLearn" % s
print("V1290 SRC present=readImeWords:more-imes+glob-log OK")
V1290SRC_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1290 source check failed"; exit 1; }
python3 - "$OUT" "$FLAVOR" <<'V1290_EOF'
import sys, zipfile
out, flavor = sys.argv[1], sys.argv[2]
z = zipfile.ZipFile(out)
names = z.namelist()
assert "classes.dex" in names, "v1290 dex missing classes.dex"
dex = z.read("classes.dex")
s = dex.decode("latin-1", "ignore")
for bad in ["答完消失", "拉起来接着放", "记忆里有这家的链接",
        "打开并自动搜出", "点「打开」，直接打开"]:
    assert bad not in s, "v1290 dex must NOT contain: " + bad
    print("V1290 CHECK absent=%s OK" % bad)
for cls in ["learnRound", "RootLearn round fed=",
        "com.sohu.inputmethod.sogou.meizu"]:
    assert cls in s, "v1290 dex must contain: " + cls
    print("V1290 CHECK present=%s OK" % cls)
for cls in ["com.tencent.wetype",
        "com.google.android.inputmethod.latin",
        "com.touchtype.swiftkey",
        "org.fcitx.fcitx5.android",
        "com.sohu.inputmethod.sogou.xiaomi",
        "/data/data/*inputmethod*/files/*user*",
        "RootLearn ime glob="]:
    assert cls in s, "v1290 dex must contain: " + cls
    print("V1290 CHECK present=%s OK" % cls)
V1290_EOF
[ $? -eq 0 ] || { echo "ASSERT FAIL: v1290 dex string check failed"; exit 1; }
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
