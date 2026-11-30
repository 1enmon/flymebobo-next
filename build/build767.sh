#!/bin/bash
# v767: 修 v766 四处实测异常（均只动 BubbleWindow）：
# 1) 取件码页顶行变原始标题 + 整页拉散——codeStationOf
#    旧正则 {2,10} 字前缀贪吞整句（「您有一个包裹已到
#    菜鸟驿站」驿站前恰 10 字），站名变整句、顶行时间
#    TextView 被挤到近 0 宽逐字折行把顶行撑高。改品牌
#    锚+引入语锚两路摘站名，时间加 singleLine 保底。
# 2) 昨日回顾/周总结底行删除签被裁——右栏约 147dp 而
#    日期+看全文+删除签自然宽约 183dp，日期改弹性权
#    重可省略收口，删除签保全宽（正文 maxLines=2 是设
#    计内截断、非挤爆原因）。
# 3) 账单页底行时间与状态粘连——三段自然宽约 233dp
#    超行宽 214dp、spacer 先缩没；时间改弹性收口、状
#    态段加固定 8dp 左距（同查取餐/验证码底行与下载状
#    态行：宽度富余或已是弹性口径，无此病）。
# 4) 周总结样本看不见——TestNotify 与 NS 转发均无误，
#    病根在 SystemUI onMorningReport 迟到守卫：先看过
#    回顾样本后，同 dateStr 的周总结报告被静默丢弃。
#    守卫加例外：迟到报告带当前没有的新段（周总结/
#    回顾）时放行合并；真实周一流程同源同段不触发，
#    原口径不变。累积 v564-v766。未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v767-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb767-classes /tmp/bb767-dex && mkdir -p /tmp/bb767-classes /tmp/bb767-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb767-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb767-classes && $JDK/bin/jar --create --file /tmp/bb767-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb767-dex /tmp/bb767-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb767-apktool && cp -r $APKTOOL_DIR /tmp/bb767-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 767/' /tmp/bb767-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb767-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb767-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb767-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb767-base.apk")
zo = zipfile.ZipFile("/tmp/bb767-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb767-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb767-unsigned.apk /tmp/bb767-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb767-signed.apk /tmp/bb767-aligned.apk
$BT/apksigner verify --verbose /tmp/bb767-signed.apk
cp /tmp/bb767-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"

