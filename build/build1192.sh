# build1192 / 2.6.0（基线 v1191）：场景修复四刀（wei 15:12–15:21 连令）。改动三文件（BubbleWindow / ImmersiveSceneGuard / NotificationService）：① 场景改走排队通道（主刀，wei 15:16 令「把免打扰改成游戏和视频」）——onNotification 场景门删掉 v564 的 carve-out !(lightMode && isOrdinaryForLight)，轻气泡普通通知与经典通知同权：场景中、未命中 SceneExceptions、未命中 brk 突破、非来电 → enqueueSuppressed 进与 TempSilence 共用的 suppressedQueue，出场 flushSuppressedQueue 统一补发（重走 onNotification → popCapsule → lightCollect 照常闪）；lightCollect 侧不加压制（上游一处口径，避免双重）；两压制源交叠语义保持现状（整队冲刷＋逐条重走双门复检，另一源未解除则重走时再入队、不提前倒出）。② 进场收回——onSceneChanged(true) 补调现成的 stopLightArrivalFlash() 只收普通到达药丸；呼吸点本体/歌词闪/摘要心语药丸既有处理一字未动，sceneHideDot 独立管灯不变。③ 小窗精准识别做实（wei 令）——topFullscreenActivity 改三值判定（全屏/跳过/判不明）：模式反射两条路互备（TaskInfo.getWindowingMode 直读 → configuration.windowConfiguration 同值兜底，查找含 getDeclaredMethod+setAccessible，含「确实没有」缓存）；模式两路全落空才启用 bounds 后备（WindowConfiguration.getBounds 与显示尺寸比对：双维 ≥98% 全屏等值记 1b、任一维 ≤92% 非全屏记 nb、灰区/读不到判不明记 ?）；判不明的任务挡在更靠前位置即停扫、本轮扫描不成立走 fail-open，绝不拿下层任务冒充顶层（取代 v1191「读不到当非全屏跳过」的模糊口径）；判据入口仍是 detectKind 总入口，游戏支与视频支同享看透（wei 15:18 令：视频内开小窗同样不退场）。④ 回执中继＋面板文案——新增 ACTION_SCENE_RELAY（FontShade/overview 中继同制：整行广播、NS 原样落 FileLog）：守卫翻转 SceneRelay flip、hold/unhold、SceneGate 决策（覆盖轻通知入队/突破）、取顶扫描 SceneRelay scan（包名:形态链＋命中＋via=mode|bounds＋kind，签名去重、形态变化必达）；面板原「场景中只能查看」提示位置/样式照旧，文案按守卫 immersiveKind 分开写：游戏=「游戏模式」、视频=「影视模式」（wei 15:21 定版；状态源仍是开面板时现读 sceneGuard.isSuppressed()，与新判定同源；面板开着遇守卫翻转按现值重算 readOnly 并重建行，进场亮起/出场消失/类型切换换词；设置页与功能命名本版不动）。守则核对：v1191 三刀（全屏取顶/浮层冻结/竖屏游戏）语义不许回归——取顶只认 mode==1 的口径不变、只是把读法做实；经典队列其余行为（brk 突破/来电豁免/去重前置）一字未改；TempSilence 的 maybeFlushSilenceQueue/suppressionOn 语义未动；场景只管消息排队/突破的定版口径不变。自 build1191.sh 复制改版本号与本头注。
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-modular/src
SRC=/tmp/bb1192-src
APKTOOL_DIR=$HOME/workspace/flymebobo-modular/build/apktool
FLAVOR=${FLAVOR:-selfuse}
if [ "$FLAVOR" = "release" ]; then
  OUT=/tmp/bb1192-release-check.apk
else
  OUT=$HOME/workspace/flymebobo-2.6.0-v1192-test.apk
fi
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked, same as every self-use build since
# v1080 and as baked into the v1111 baseline). The
# repo source keeps the formal value false; both
# directions asserted.
rm -rf /tmp/bb1192-src && cp -r $REPO_SRC /tmp/bb1192-src
python3 - <<'PYEOF'
p = "/tmp/bb1192-src/com/chenan/flymebobo/FestSkin.java"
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
awk '/^--- a\/com\/chenan\/flymebobo\/MainActivity/{exit} {print}' $HOME/workspace/flymebobo-modular/build/amap-selfuse.patch > /tmp/bb1192-amap-mr.patch
patch -p1 -d $SRC < /tmp/bb1192-amap-mr.patch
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
rm -rf /tmp/bb1192-classes /tmp/bb1192-dex /tmp/bb1192-stubs /tmp/bb1192-driver-classes /tmp/bb1192-driver-dex && mkdir -p /tmp/bb1192-classes /tmp/bb1192-dex /tmp/bb1192-stubs /tmp/bb1192-driver-classes /tmp/bb1192-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1192-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-modular/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1192-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1192-classes $SRC/com/chenan/flymebobo/*.java $SRC/com/chenan/flymebobo/shade/*.java

# 1b. Driver classes (StreamDriver + CallDriver), compiled and dexed
# separately into assets/stream_driver.bin, same as the historical line.
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1192-driver-classes \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1192-driver-classes && $JDK/bin/jar --create --file /tmp/bb1192-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1192-driver-dex /tmp/bb1192-driver.jar

# 2. Dex (r8 8.5.35 D8, same as the historical line).
cd /tmp/bb1192-classes && $JDK/bin/jar --create --file /tmp/bb1192-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1192-dex /tmp/bb1192-classes.jar

# 2b. Temp apktool copy: version bump in the COPY only.
rm -rf /tmp/bb1192-apktool && cp -r $APKTOOL_DIR /tmp/bb1192-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.6.0/' -e 's/versionCode: 538/versionCode: 1192/' /tmp/bb1192-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1192-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1192-apktool

# 3. Resources (apktool must use --use-aapt2).
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1192-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1192-base.apk")
zo = zipfile.ZipFile("/tmp/bb1192-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1192-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1192-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1192-unsigned.apk /tmp/bb1192-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1192-signed.apk /tmp/bb1192-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1192-signed.apk
cp /tmp/bb1192-signed.apk "$OUT"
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
