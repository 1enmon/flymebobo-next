#!/bin/bash
# v733: 识屏取字改走「读现成结果」+ 全文直喂
# AI 落卡。Aicy 侧新增 OcrTextCache：在
# capture 结果广播（ACTION_SEND_CAPTURE_
# CURRENT_SCREEN，栏与中继共用的送达点）常
# 驻截获栏已识别好的全文 {文本, 来源包名,
# 时间戳}；AiBarButtonHook 点「识别」先看
# 缓存（新鲜 120 秒内且非空）→ 直接经
# ACTION_OCR_TEXT 回 SystemUI（src=aibar），
# 缺失/过期回落截屏+中继老链；磁贴不动。
# SystemUI 侧回执换口径：onScreenOcrDeliver
# 保留探针日志（OCR relay got len=/sample），
# 全文不走 onScreenOcrText 本地管线，直托
# NS 的 OCR 专线（ACTION_OCR_AI_RECOGNIZE）：
# 现有 AI 通道（aiChatOnce 借道优先）+ 手动
# 识别提示词（AiPrompts.KEY_MANUAL）+ 结构
# 化输出 {kind,code,label,reply}，票种过
# tryParseAs 才算数。外送前验证码红线双拦
# （短文本+验证码语义+数字码，SystemUI 与
# NS 各一道）。落点：票卡走 landOcrInfoCard
# （指纹合并/落盘/提醒排期同 maybeMakeInfo
# Card），码卡走 landOcrCodeEntry 进收纳栈；
# 落卡成功 NS 新发一条普通通知告知（ID 取
# 时间、不复用）；没认出则 AI 回复出悬浮卡。
# 塞钮纪律全同 v732。累积 v564-v732。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v733-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb733-classes /tmp/bb733-dex && mkdir -p /tmp/bb733-classes /tmp/bb733-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb733-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb733-classes && $JDK/bin/jar --create --file /tmp/bb733-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb733-dex /tmp/bb733-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb733-apktool && cp -r $APKTOOL_DIR /tmp/bb733-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 733/' /tmp/bb733-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb733-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb733-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb733-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb733-base.apk")
zo = zipfile.ZipFile("/tmp/bb733-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb733-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb733-unsigned.apk /tmp/bb733-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb733-signed.apk /tmp/bb733-aligned.apk
$BT/apksigner verify --verbose /tmp/bb733-signed.apk
cp /tmp/bb733-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
