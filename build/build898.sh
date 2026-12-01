#!/bin/bash
# v898: wei 最终定版（v897 的「维持原样」作废）——
# 「通知卡不透明度」单项改默认 0、范围 0–100：
# FeatureFlags 解析默认/下限、设置页滑杆下限、
# MainActivity 初值三处同改。0 = 行卡面（含描边）
# alpha 全 0、完全不可见，回 v896 前的无背景观
# 感；往上拉按比例淡入，100 = v896 满面。其余
# 三项仍默认 100、范围 30–100；已存值不动。
# 以下为 v896 的原始说明（除通知卡默认外同样适用）：
# v896: wei 定版三件——
# 1) 今日卡改名「信息卡」、开关摘除常驻默认开：
#    设置里删开关行（面板卡片卡副题同步改记），
#    FeatureFlags.lightTodayCard 恒真（load 不读存
#    值、set 写入强制真），MorningReceiver 心语排期
#    不再查该存值——共享槽与今日心语生成无开关可
#    关，存量关值自动转开。
# 2) 外观组新增「卡片透明度调整」折叠子组（默认
#    收起、中心旋转箭头、搜索 "cardalpha" 落点展
#    开）：信息卡/音乐卡/便签/通知卡四滑杆 30–100、
#    默认 100，尾加进 lightPanelStyle 同串（下标
#    5–8、共九项）同通道落盘广播。作用面：信息卡
#    = 头卡底色 + 分页票面（含撕线缺口色）；音乐卡
#    = 经典卡底色（光幕无底，改压整卡内容 alpha）；
#    便签 = 纸面四笔同比例；通知卡 = 普通通知行新
#    卡面（与音乐卡同族底色）。内容文字一律不动。
# 3) 搜索索引加四滑杆（路径 呼吸灯与面板 › 卡片
#    透明度调整 › …）。
# 含 v895 全部改动。未 commit/push。
# versionCode 898。

set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v898-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb898-classes /tmp/bb898-dex /tmp/bb898-stubs && mkdir -p /tmp/bb898-classes /tmp/bb898-dex /tmp/bb898-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb898-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb898-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb898-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb898-classes && $JDK/bin/jar --create --file /tmp/bb898-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb898-dex /tmp/bb898-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb898-apktool && cp -r $APKTOOL_DIR /tmp/bb898-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 898/' /tmp/bb898-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb898-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb898-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb898-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb898-base.apk")
zo = zipfile.ZipFile("/tmp/bb898-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb898-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb898-unsigned.apk /tmp/bb898-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb898-signed.apk /tmp/bb898-aligned.apk
$BT/apksigner verify --verbose /tmp/bb898-signed.apk
cp /tmp/bb898-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


