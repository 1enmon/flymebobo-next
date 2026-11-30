#!/bin/bash
# v766: 分页六页按定稿预览（zao-bao-yu-xia-zai-
# fen-ye-she-ji-yu-lan）重排——早报（天气主体
# 大温度+状况/城市+高低温/空气、虚线下 AI 附
# 加段至多两句、页脚日期+「早报」签）、下载
# （来源行+百分比大字+圆角进度条+状态行；已
# 完成态绿勾+满条+大小）、取件码（大码主角+
# 驿站+格口/位置+公司/保管弱行）、取餐码
# （大码+店名+凭码行+排队一句）、账单（大金
# 额主角+商户行+时间/状态）、验证码（分组大
# 码+有效期倒计时与细剩余条）。六页+昨日回
# 顾/周总结各加「删除」小签（检票同族样式+
# v764 同款点击区外扩；码走既有移除+时光机
# 口径、账单走 onInfoCardDelete、下载删下载
# 卡、早报/回顾/周结只关本期页不碰流水）。
# 新增电影票识别（InfoParse kind=movie：片
# 名+开场时间双门、指纹片名+影院+场次+座
# 位），分页独占一页走车票骨架（存根开场时
# 刻/影厅/座位、主体片名/影院/取票码、距开
# 场倒计时、检票键全套）；AI 核对/手动/识屏
# 种类表加 movie。快递页与分离式旧摆法不动。
# 累积 v564-v765。未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v766-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb766-classes /tmp/bb766-dex && mkdir -p /tmp/bb766-classes /tmp/bb766-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb766-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb766-classes && $JDK/bin/jar --create --file /tmp/bb766-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb766-dex /tmp/bb766-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb766-apktool && cp -r $APKTOOL_DIR /tmp/bb766-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 766/' /tmp/bb766-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb766-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb766-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb766-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb766-base.apk")
zo = zipfile.ZipFile("/tmp/bb766-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb766-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb766-unsigned.apk /tmp/bb766-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb766-signed.apk /tmp/bb766-aligned.apk
$BT/apksigner verify --verbose /tmp/bb766-signed.apk
cp /tmp/bb766-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"

