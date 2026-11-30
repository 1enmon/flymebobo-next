#!/bin/bash
# v774: 票据识别补全 + 核心分层落卡（wei 03:25
# 起连定）。① 新增三类票：演出票 show（大麦等，
# 《名》+开演时间硬门）、汽车票 bus（双站+班次
# +发车时间硬门）、门票 ticket（景点/展览/赛事，
# 名称+使用日期硬门，只有日期按当天 09:00 排；
# 船票不做）——全链照电影票：tryParse/tryParseAs
# /aiCardPlausible、票面骨架 buildTicketFace（三
# 个新 builder）、自动提醒白名单、退票撤卡、已
# 删名单、AI 五处表（NS 核对/手动/识屏提示词与
# 种类表、AiPrompts INFO/MANUAL、落卡白名单、
# infoKindName）。② 核心分层（wei 定版，门槛
# 4）：票类本地实际抠到的核心字段（标识/时间/
# 地点组/座位/码共 5 样，InfoParse 各解析器数
# 进 Card.cores）≥4 直接落卡；<4 的新卡先挂起
# （lightInfoHeldCards）送 AI 检测，AI 确认同种
# 且 aiCardPlausible 对得上原文才落（标 AI 识
# 别），否了/判别种/对不上作废当普通通知；AI
# 没开直接回现行口径落卡，AI 开了但 45 秒没回
# 递（没 Key/借道不可用）兜底按现行口径落卡。
# 红线不变：验证码永不送 AI、带码条目不走信息
# 卡 AI、种类冲突不翻已落卡的案、已落卡补时间
# 照旧。累积 v564-v773。未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v774-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb774-classes /tmp/bb774-dex && mkdir -p /tmp/bb774-classes /tmp/bb774-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb774-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb774-classes && $JDK/bin/jar --create --file /tmp/bb774-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb774-dex /tmp/bb774-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb774-apktool && cp -r $APKTOOL_DIR /tmp/bb774-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 774/' /tmp/bb774-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb774-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb774-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb774-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb774-base.apk")
zo = zipfile.ZipFile("/tmp/bb774-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb774-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb774-unsigned.apk /tmp/bb774-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb774-signed.apk /tmp/bb774-aligned.apk
$BT/apksigner verify --verbose /tmp/bb774-signed.apk
cp /tmp/bb774-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"

