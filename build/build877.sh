#!/bin/bash
# v877: 两件（源于论坛用户「会飞的鱼饵来了」的强
# 提醒反馈，wei 定稿形态）：
# ① 到达药丸「气泡显示」三档——不叫强提醒、不
# 做开关：与 AI 卡 aiSummaryShow 同名同文案同款
# chips（一直显示/闪几下/不显示），挂「面板卡
# 片」卡今日卡下方，键 pillShow（字符串，编码同
# aiSummaryShow，默认 few = 现行行为、现有用户
# 无感）。always：到达药丸（含消息提醒式）一轮
# 闪完由收尾链最先续上、一直闪到打开面板（停条
# 件仍是 v659 开面板；该条被打开/被移除、切档
# 也停）；never：到达只收纳 + 角标、边缘不闪；
# few：一字照旧。主药丸优先级链（到达 > 歌词 >
# 摘要 > 主动提醒 > 早报）不动，续闪只占链首。
# ② 「通知叠加」开关 pillStack（默认关，挂提醒
# 卡）：开时主药丸被到达占着，新到达进药丸列里
# 两颗叠加槽（与主药丸同款、同 v873 锚点），同
# 时可见到达药丸 ≤ 3，槽满 FIFO 排队、空位补
# 上；每颗自带 11.2 秒计时，点按开面板（全窗统
# 一路）、朝外横划按落指命中单颗消，中间颗消了
# 下面自动上移；always 档下槽药丸也续显。关 =
# 现行顶替行为一字不变。动 BubbleWindow /
# FeatureFlags / MainActivity / XposedEntry /
# SettingsStore（pillShow 进字符串恢复名单）。
# 未 commit/push（wei 先测）。versionCode 877。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v877-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb877-classes /tmp/bb877-dex /tmp/bb877-stubs && mkdir -p /tmp/bb877-classes /tmp/bb877-dex /tmp/bb877-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb877-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb877-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb877-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb877-classes && $JDK/bin/jar --create --file /tmp/bb877-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb877-dex /tmp/bb877-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb877-apktool && cp -r $APKTOOL_DIR /tmp/bb877-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 877/' /tmp/bb877-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb877-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb877-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb877-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb877-base.apk")
zo = zipfile.ZipFile("/tmp/bb877-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb877-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb877-unsigned.apk /tmp/bb877-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb877-signed.apk /tmp/bb877-aligned.apk
$BT/apksigner verify --verbose /tmp/bb877-signed.apk
cp /tmp/bb877-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


