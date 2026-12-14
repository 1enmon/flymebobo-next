# build1190 / 2.6.0（基线 v1189）：只改面板出入场机制一类——【滑入滑出收口：去掉等绘制那套、直接起滑】v1188 展开必崩（起滑挂 OnDrawListener、捕获 attach 前已死 observer）、v1189 真机呼不出来（排查报告 ~/workspace/v1189-呼不出排查.md 钉死：起滑的一次性绘制回调带四条过期守卫，其中全局 lightPanelClosing 不分根——面板开着再呼/皮肤切换时，showLightPanelInternal 先行 dismiss 让旧根走 350ms 异步滑出，新根首帧必撞 closing 旗判过期作废，无人再起滑、面板永停屏外且状态自我 perpetuate 只能重启 SystemUI；代次又被任何路过式 dismiss（含没开面板的空 dismiss）顶过期，是第二毒源）。wei 拍板：保留滑入滑出，只去掉等绘制那套。v1190 落法（BubbleWindow）：① 展开删 OnDrawListener 起滑段与全部过期守卫——wm.addView 完成当场在根上直接起滑（回到 v1187 真机验过的起滑时序），回执 Panel slide anim=open 回到起滑点当场打；② 缩回删 OnPreDrawListener 起滑——状态清扫（dismiss 上方同步段）跑完当场直接起滑，350ms，摘窗仍推迟到滑出落定；③ 根单动画器（v1188 整合）、380/350ms、fast-out-slow-out 曲线、位移公式、小签零改动全保留；④ fxSlideHold 保留覆盖整个滑程（wei 定「等面板完全展开再绘制动效」）：滑入 endAction 落定才清旗打 Panel slide fx released phase=open、滑出清旗点仍收口在 removeLightPanelNow 摘窗处打 phase=close，异常路径（滑入被打断等）旗由 dismiss 入口先清＋摘窗清双保险、永不悬挂；⑤ 代次 lightPanelAnimGen 只保留一处用途——滑入 endAction 防过期误清旗（dismiss 入口自增保留），且其 closing 条件按排查报告根限定（closingRoot==本根才作废），不再拦起滑；lightPanelClosePreDraw 字段随 pre-draw 机制整套删除。⑥ 旧根异步滑出收尾对新根的安全性逐行核过：completeLightPanelClose 只清全局 closing 对，removeLightPanelNow 首行根对账在清旗/摘窗之前——旧根尾巴摘不掉新根、清不掉新根的旗。其余 v1189 五单内容（验证码专档、到家问候心语现编＋GreetCacheFile、到达播报转告腔、称谓播报口统一加、提示词对齐、设置页称谓说明）逐字保留、一项未动。自 build1189.sh 复制改版本号与本头注。
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-modular/src
SRC=/tmp/bb1190-src
APKTOOL_DIR=$HOME/workspace/flymebobo-modular/build/apktool
FLAVOR=${FLAVOR:-selfuse}
if [ "$FLAVOR" = "release" ]; then
  OUT=/tmp/bb1190-release-check.apk
else
  OUT=$HOME/workspace/flymebobo-2.6.0-v1190-test.apk
fi
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked, same as every self-use build since
# v1080 and as baked into the v1111 baseline). The
# repo source keeps the formal value false; both
# directions asserted.
rm -rf /tmp/bb1190-src && cp -r $REPO_SRC /tmp/bb1190-src
python3 - <<'PYEOF'
p = "/tmp/bb1190-src/com/chenan/flymebobo/FestSkin.java"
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
awk '/^--- a\/com\/chenan\/flymebobo\/MainActivity/{exit} {print}' $HOME/workspace/flymebobo-modular/build/amap-selfuse.patch > /tmp/bb1190-amap-mr.patch
patch -p1 -d $SRC < /tmp/bb1190-amap-mr.patch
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
rm -rf /tmp/bb1190-classes /tmp/bb1190-dex /tmp/bb1190-stubs /tmp/bb1190-driver-classes /tmp/bb1190-driver-dex && mkdir -p /tmp/bb1190-classes /tmp/bb1190-dex /tmp/bb1190-stubs /tmp/bb1190-driver-classes /tmp/bb1190-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1190-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-modular/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1190-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1190-classes $SRC/com/chenan/flymebobo/*.java $SRC/com/chenan/flymebobo/shade/*.java

# 1b. Driver classes (StreamDriver + CallDriver), compiled and dexed
# separately into assets/stream_driver.bin, same as the historical line.
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1190-driver-classes \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1190-driver-classes && $JDK/bin/jar --create --file /tmp/bb1190-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1190-driver-dex /tmp/bb1190-driver.jar

# 2. Dex (r8 8.5.35 D8, same as the historical line).
cd /tmp/bb1190-classes && $JDK/bin/jar --create --file /tmp/bb1190-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1190-dex /tmp/bb1190-classes.jar

# 2b. Temp apktool copy: version bump in the COPY only.
rm -rf /tmp/bb1190-apktool && cp -r $APKTOOL_DIR /tmp/bb1190-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.6.0/' -e 's/versionCode: 538/versionCode: 1190/' /tmp/bb1190-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1190-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1190-apktool

# 3. Resources (apktool must use --use-aapt2).
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1190-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1190-base.apk")
zo = zipfile.ZipFile("/tmp/bb1190-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1190-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1190-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1190-unsigned.apk /tmp/bb1190-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1190-signed.apk /tmp/bb1190-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1190-signed.apk
cp /tmp/bb1190-signed.apk "$OUT"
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
