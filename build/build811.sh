#!/bin/bash
# v811: 修摘要药丸文字被竖切（wei 实测 2.5.4
# v809 截图 10:04 实证：3 行摘要药丸只露约 2.5
# 行，第三行字只剩上半截）。只动 BubbleWindow
# 的药丸窗口高量算（applyLightDotPos）。【根
# 因】v795 起窗口高 = max(签高, 药丸列实测高
# +24)：药丸列（lightPillCol）整列实测在长摘
# 要（3 行）时偶发低估约半行——列测的宽度口径
# （整列 AT_MOST 屏宽逐层传）与 label 最终实
# 拿宽度存在细小漂移（签+列边距、药丸内边距、
# 头像占位、maxWidth 交互），折行临界处就差
# 半行；窗口跟着矮半行，TextView 的 Layout 是
# 全文全高、视图矮了末行就被窗框齐切一半。
# 【修法一：量算取大】列测保留，另按 label 本
# 人定宽实测一遍：宽 = 它最终真拿到的宽（屏
# 宽 − 签与列边距 14 − 药丸内边距 18 − label
# 左距 5 − 头像在场时图标 18，再 min 过
# maxWidth），高 UNSPECIFIED 全量折行；药丸
# 高 = max(label 高, 图标 18) + 药丸上下边距
# 10，副药丸在场再加其实测高 +6；需求高 =
# max(列测, 上式) + 24（根上下触摸扩区）。
# 短文本测出来恒是一行高、窗口仍由签高托
# 底，不撑大。【修法二：布局后自检兜底】新增
# lightPillHCheckRunnable：applyLightDotPos
# 在药丸可见且窗口已挂时 post 一次，布局落
# 定后比 label 的 Layout 全高与其视图高——
# Layout 更高 = 文字正被切，当场把窗口长高
# 差额（updateViewLayout）并记 Light pill h
# grow +<差额> lines=<行数>。量算另记对账行
# Light pill measure col=<列测> label=<定宽
# 测> lines=<行数> need=<需求> base=<签高>，
# 下一份日志可定罪到底哪测低估。【不动】药
# 丸亮/收各路径、v795 窗口随药丸长高与收回
# 签高的框架、歌词/到达/消息提醒/早报/主动
# 提醒各闪的文本与时机、v810 时光机快照全
# 部成果。累积 v564-v810。未 commit/push。
# versionName 仍 2.5.5（versionCode 811）。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v811-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb811-classes /tmp/bb811-dex && mkdir -p /tmp/bb811-classes /tmp/bb811-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb811-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb811-classes && $JDK/bin/jar --create --file /tmp/bb811-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb811-dex /tmp/bb811-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb811-apktool && cp -r $APKTOOL_DIR /tmp/bb811-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 811/' /tmp/bb811-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb811-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb811-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb811-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb811-base.apk")
zo = zipfile.ZipFile("/tmp/bb811-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb811-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb811-unsigned.apk /tmp/bb811-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb811-signed.apk /tmp/bb811-aligned.apk
$BT/apksigner verify --verbose /tmp/bb811-signed.apk
cp /tmp/bb811-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


