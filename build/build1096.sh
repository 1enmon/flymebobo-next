# v1096 / 2.5.9 续修（只出测试包、不上线）：
# wei 2026-12-06 17:43–17:44 连点三件，并成一包：
#  ① 验证码 AI 兜底识别（隐秘开启）：「关于轻
#     气泡」弹窗连点版本号 7 次落盘解锁键
#     vcodeSecretUnlocked，此后 Ai 卡「摘要与打
#     标」组多一行「验证码 AI 兜底」（键
#     aiVcodeFallback，默认关，行下带风险提示
#     小字）；未解锁时行不存在、设置搜索搜不到。
#     行为：本地提码永远先行（v1095 链不动），
#     仅当本地没提出且红线谓词 looksLikeOcr-
#     Vcode 判像验证码类时，BW 经新广播
#     VCODE_AI_ASK 托 NS 送当前所选 AI 通道提
#     取一次（aiChatOnce 同口径：选 aicy 先借
#     道、失败有 Key 才回退；选 byok 直走 Key；
#     纯干活提示词不套人设；AI 给的码须形态合
#     格且能在原文里找回来才作数）；结果经
#     VCODE_AI_RESULT 回 BW onVcodeAiResult
#     落码，下游与本地码完全一致（自动复制 /
#     码药丸 / 面板码条目）。AI 总开关关或通道
#     不可用静默跳过。日志锚 VcodeAi ask/hit/
#     miss/applied/skip，全程不落码明文。
#  ② 验证码播报（同解锁包，wei 追加）：语音播
#     报小节（「早报与消息提醒」卡）多一行「验
#     证码播报」（键 voiceVcodeSpeak，默认关，
#     播报开关归播报节）；关 = 现行永不播报；
#     开 = 验证码与普通通知完全同等待遇走全管
#     线（speakArrival 结构化前置门与 Voice-
#     Announcer 两道文本红线同时让位，来源档
#     位 / 耳机门 / 免打扰 / 场景等既有闸照常
#     过）。未解锁同样不可见、搜不到。
#  ③ 本地提码规则优化（v1095 之上）：关键词族
#     补齐（确认码/安全码/一次性密码 + 英文
#     one-time password），码位形态放宽（码在
#     关键词前/后、冒号空格横线间隔、数字带空
#     格/连字符分隔、字母数字混合码），误报防
#     线收紧（validDigitToken 验真：长串整串拒
#     ——手机号/订单号/运单号不再截 8 位误提、
#     日期/小数金额/单位后缀/货币前缀全拒）；
#     三处红线谓词（BW/NS looksLikeOcrVcode、
#     VoiceAnnouncer.containsVcode）与提码口
#     径对齐成同一词族。离线回归 49 例（26 正
#     /17 负 /6 谓词对齐，直接切仓库源码跑）
#     全过。
# 其余红线不变：验证码不进记忆本、不打标沉
# 淀、不进昨日流水原文（播报/AI 兜底两条是
# wei 亲点开的例外，各有默认关的隐秘开关）。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-next/src
SRC=/tmp/bb1096-src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1096-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked). The repo source keeps the formal
# value false; both directions asserted.
rm -rf /tmp/bb1096-src && cp -r $REPO_SRC /tmp/bb1096-src
python3 - <<'PYEOF'
p = "/tmp/bb1096-src/com/chenan/flymebobo/FestSkin.java"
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

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1096-classes /tmp/bb1096-dex /tmp/bb1096-stubs /tmp/bb1096-driver-classes /tmp/bb1096-driver-dex && mkdir -p /tmp/bb1096-classes /tmp/bb1096-dex /tmp/bb1096-stubs /tmp/bb1096-driver-classes /tmp/bb1096-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1096-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1096-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1096-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1096-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1096-driver-classes && $JDK/bin/jar --create --file /tmp/bb1096-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1096-driver-dex /tmp/bb1096-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1096-classes && $JDK/bin/jar --create --file /tmp/bb1096-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1096-dex /tmp/bb1096-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1096-apktool && cp -r $APKTOOL_DIR /tmp/bb1096-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1096/' /tmp/bb1096-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1096-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1096-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1096-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1096-base.apk")
zo = zipfile.ZipFile("/tmp/bb1096-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1096-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1096-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1096-unsigned.apk /tmp/bb1096-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1096-signed.apk /tmp/bb1096-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1096-signed.apk
cp /tmp/bb1096-signed.apk "$OUT"
$BT/apksigner verify --print-certs "$OUT" | grep -q "926879cd3f0f1f75c5140fd40d7ab079e63ed1e3d431aa0321ad31f8691c5877" \
  || { echo "ASSERT FAIL: signer SHA-256 mismatch"; exit 1; }
echo "SIGNER SHA-256 OK: 926879cd...5877"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
