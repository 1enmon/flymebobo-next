#!/bin/bash
# v738: wei 在卡片合并预览里点准的两件 + 之后连定的三件——
# ① 面板卡片玻璃效果：面板窗口 blur-behind（FLAG_BLUR_BEHIND +
# setBlurBehindRadius 24dp，Android 12+；低版本退化纯半透明并打
# 日志标记 glass=translucent-only）+ 卡面底色经 glassColor 压
# alpha 0.62（今日卡完整形态/音乐/信息/码/下载/早报 + 面板底
# 板），「面板外观」加开关「玻璃效果」（lightPanelGlass 默认
# 开），不透明度滑杆照旧叠加；今日卡细条仍 v658 透明无底。
# ② 快递信息卡 + 取件码卡合并（一票一卡）：对票口径=运单号一
# 致优先，次级=同公司+同来源+≤72h+卡无码+唯一候选（宁可不并
# 不可误并）；码并进信息卡下段渲染码区（色片/大字码/柜号/复
# 制/出示页沿用码卡行为），面板不再单独出码卡；合并关系随信
# 息卡 code* 字段落盘；删卡码跟随进时光机；OCR 落卡同判定；
# 今日卡待取件认合并卡兜底。早报合并没点，不做。
# ③ 今日卡卡脚计数移出卡外：贴卡下方落在面板底板上一行，只
# 留收纳 + 今日已处理（时光机计数不要，时光机入口行不动）。
# ④ 今日一句整体按摘要对待：每次新句（不分触发来源）按摘要
# 口径闪边缘药丸（aiSummaryShow 三档治理、与摘要闪共用通道、
# 摘要刚闪过 120s 内不叠闪）+ NS 新发一条通知（独立新 ID、
# 正文=新句、低打扰渠道，日志 Today line notice id=）；NS 回
# 送带 fromSummary 标记（主料带真摘要=高、闲时句=低）。
# ⑤ 摘要优先：卡上是未看过的摘要驱动句时，闲时句让路（不上
# 卡/不闪/不通知），面板打开看过后解除。
# ⑥ 今日一句独立开关 aiTodayLine（默认开）：放 AI 卡「AI 摘
# 要」可展开卡内、紧挨收纳摘要开关；关掉不生成/不显示/不刷
# 新/不弹通知，摘要本体照常；展示三档与形象仍与摘要共用。
# 其余全同 v737。累积 v564-v738。未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v738-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb738-classes /tmp/bb738-dex && mkdir -p /tmp/bb738-classes /tmp/bb738-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb738-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb738-classes && $JDK/bin/jar --create --file /tmp/bb738-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb738-dex /tmp/bb738-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb738-apktool && cp -r $APKTOOL_DIR /tmp/bb738-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 738/' /tmp/bb738-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb738-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb738-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb738-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb738-base.apk")
zo = zipfile.ZipFile("/tmp/bb738-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb738-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb738-unsigned.apk /tmp/bb738-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb738-signed.apk /tmp/bb738-aligned.apk
$BT/apksigner verify --verbose /tmp/bb738-signed.apk
cp /tmp/bb738-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
