# build1189 / 2.6.0（基线 v1188）：五单合并——①【崩溃修复+动效放行时机】v1188 展开必崩 SystemUI 根因＝入场段在 attach 前捕获 floating ViewTreeObserver、首帧 onDraw 第一句对已死 observer 调 removeOnDrawListener 抛 IllegalStateException 穿出 draw 分发。v1189 按文件既有惯例重写（BubbleWindow）：不存 observer、回调内现取+isAlive+try/catch 再摘、根/代次对账（新增 lightPanelAnimGen，dismiss 入口递增）提到摘监听之前；展开起滑机制（首帧 draw 落定后起滑）、时长 380/350、曲线、位移公式、根单动画器、小签零改动全保留。落实 wei 定「等面板完全展开再绘制动效」：fxSlideHold 覆盖整个滑程——滑入落定（且根/代次对账通过）的 endAction 才清旗并打 Panel slide fx released phase=open；滑入未落定被关面板时过期 endAction 空转不清旗；缩回清旗点收口到 removeLightPanelNow 摘窗处并打 phase=close 一行（两行均走 relayPanelLine 中继口径进导出日志）。②【到达播报前两档换转告腔】应用档「{app}有一条新通知」→「{app}来消息了」、聚合形「{app}有 {N} 条新通知」→「{app}来了 {N} 条消息」（同在 VoiceAnnouncer.speakArrivalMerged 一处组词，单条/合并共用）；标题档「{app}提醒你，{title}」→「{app}那边说，{title}」，title 空回落应用档新句（BubbleWindow.speakArrival）；完整档逐字不动（含 arrivalMatterText 与完整档自身空回落）、打码分支「有一条新通知」按例外口径保留、取件码/验证码专档/消息提醒线不动。改的都是语音组词（到达药丸显示的是通知原文、无同句组词点）。③【到家问候改心语现编】新增独立账本 GreetCacheFile（flymebobo_greet，存储分册；NS 独写、SystemUI 只读，ManRegFile 同法直读 XML）。接近到家阶段（基站找家会话起/ WiFi 断开证明态起，VoiceAnnouncer 两触发点广播 HOME_GREET_PREP）→ NS handleHomeGreetPrep 后台现编一句缓存：走心语主提示词+人设、素材只用现成事实（时段/时刻、3 小时内天气实况、切换形事实）、不占心语每日 4 次预算、不查预算账；切换形在触发当刻按「当时插着耳机」预编（真切换才用、形不对回落固定切换句、信息不丢）。落判当场（VoiceAnnouncer.deliverHomeRemind）只读缓存：同日+6 小时内+形对版才念、来源标 greet=ai-cache 并在回执带 text= 原句；无缓存/过期/跨天/形不对→原固定两形兜底（greet=fixed），绝不等 AI；真边沿念完即踢补编（消费掉的先清缓存再编、防旧句二念），测试钮只读不消费不补编。触发边沿/闸门组/出口/落判逻辑全照旧，只换文案来源。④【称谓扩到全部播报】VoiceAnnouncer 交付点（workerLoop→deliver 之间、全通道唯一交付口）统一加：callname.txt 非空时出声文本句首拼「{称谓}，」——deliver 期间临时换 it.text、交付完立即还原（去重基准/回执原文/显示文字全按原文不受影响），带 Voice callname=1 回执行；原文已以称谓开头（后跟 、，：等标点容忍）不叠加；NODE_TEST 固定探针句不加（测试面非播报）。经 speak() 与 speakArrivalMerged 两入口入队的全部生产节点一处生效（含主设备委托腿：换文本在 deliver 之前）。⑤【提示词侧对齐】摘要称谓注入整套退役：NS 摘要生成点摘 withSummaryCallName 包裹、summaryCallName/withSummaryCallName 两方法删除（callname.txt 改由 VoiceAnnouncer 读）；说话组默认提示词自 v1008 起本就不带称呼要求、逐字不改，AiPrompts 的 OLD_* 默认原文是 v1008 存量比对串、不动；用户存量自定义提示词不覆盖不迁移（注入本就是运行时拼、不落存）；设置页称呼说明文案改「用在全部语音播报里…」与新口径对齐。自 build1188.sh 复制改版本号与本头注。
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-modular/src
SRC=/tmp/bb1189-src
APKTOOL_DIR=$HOME/workspace/flymebobo-modular/build/apktool
FLAVOR=${FLAVOR:-selfuse}
if [ "$FLAVOR" = "release" ]; then
  OUT=/tmp/bb1189-release-check.apk
else
  OUT=$HOME/workspace/flymebobo-2.6.0-v1189-test.apk
fi
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked, same as every self-use build since
# v1080 and as baked into the v1111 baseline). The
# repo source keeps the formal value false; both
# directions asserted.
rm -rf /tmp/bb1189-src && cp -r $REPO_SRC /tmp/bb1189-src
python3 - <<'PYEOF'
p = "/tmp/bb1189-src/com/chenan/flymebobo/FestSkin.java"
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
awk '/^--- a\/com\/chenan\/flymebobo\/MainActivity/{exit} {print}' $HOME/workspace/flymebobo-modular/build/amap-selfuse.patch > /tmp/bb1189-amap-mr.patch
patch -p1 -d $SRC < /tmp/bb1189-amap-mr.patch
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
rm -rf /tmp/bb1189-classes /tmp/bb1189-dex /tmp/bb1189-stubs /tmp/bb1189-driver-classes /tmp/bb1189-driver-dex && mkdir -p /tmp/bb1189-classes /tmp/bb1189-dex /tmp/bb1189-stubs /tmp/bb1189-driver-classes /tmp/bb1189-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1189-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-modular/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1189-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1189-classes $SRC/com/chenan/flymebobo/*.java $SRC/com/chenan/flymebobo/shade/*.java

# 1b. Driver classes (StreamDriver + CallDriver), compiled and dexed
# separately into assets/stream_driver.bin, same as the historical line.
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1189-driver-classes \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-modular/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1189-driver-classes && $JDK/bin/jar --create --file /tmp/bb1189-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1189-driver-dex /tmp/bb1189-driver.jar

# 2. Dex (r8 8.5.35 D8, same as the historical line).
cd /tmp/bb1189-classes && $JDK/bin/jar --create --file /tmp/bb1189-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1189-dex /tmp/bb1189-classes.jar

# 2b. Temp apktool copy: version bump in the COPY only.
rm -rf /tmp/bb1189-apktool && cp -r $APKTOOL_DIR /tmp/bb1189-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.6.0/' -e 's/versionCode: 538/versionCode: 1189/' /tmp/bb1189-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1189-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1189-apktool

# 3. Resources (apktool must use --use-aapt2).
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1189-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1189-base.apk")
zo = zipfile.ZipFile("/tmp/bb1189-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1189-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1189-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-modular/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1189-unsigned.apk /tmp/bb1189-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1189-signed.apk /tmp/bb1189-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1189-signed.apk
cp /tmp/bb1189-signed.apk "$OUT"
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
