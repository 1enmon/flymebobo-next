#!/bin/bash
# v838: 在 v837 之上（wei 逐项定）两件事：
# A. 外观（呼吸灯与面板）卡颜色统一收尾——本卡最后
#    三处蓝：
#    1. 呼吸灯位置 chips：自共用 paintRecallTtlChip
#       分叉 paintLightPosChip，选中改青绿 PILL_TEAL
#       实底白字，未选不变；共享 painter 的其余用户
#       （时光机时长药丸、AI 摘要三档）不动。
#    2. 信息卡提醒提前量 chips（paintInfoLeadChips）：
#       选中蓝 L_ACCENT -> 青绿 PILL_TEAL。
#    3. 打开方式两示意图卡：选中态描边/底/名色与图
#       内示意（L_ACCENT/L_ACCENT_BG）-> 青绿
#       PILL_TEAL/PILL_TEAL_BG。
# B. 四区另立「面板卡片」（wei 令：这些卡片单独一
#    栏，推翻同版先前的卡内重排）：信息卡片 / 今日
#    卡 / 音乐卡片 / 打开方式四区自呼吸灯卡搬出、
#    另立独立板块 + 折叠卡「面板卡片」（暂用名）紧
#    随外观之后，区内次序信息卡片在前、打开方式经
#    wei 追加排最后；呼吸灯卡保留呼吸灯位置/长度/
#    位置/颜色、长按菜单、面板外观。搜索路径/展开
#    键随迁（音乐三条 + 打开方式改记「面板卡片」+
#    expandCard "panel"，登记次序随新版面）。四区
#    构建代码原样搬家、开关青绿按 key 圈定不受影
#    响。结构其余/文案/默认值/键/接线不动，Feature
#    定义与 v837 逐字全等（41 条已自动比对）。
# 未 commit/push。versionCode 838。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v838-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb838-classes /tmp/bb838-dex /tmp/bb838-stubs && mkdir -p /tmp/bb838-classes /tmp/bb838-dex /tmp/bb838-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb838-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb838-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb838-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb838-classes && $JDK/bin/jar --create --file /tmp/bb838-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb838-dex /tmp/bb838-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb838-apktool && cp -r $APKTOOL_DIR /tmp/bb838-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 838/' /tmp/bb838-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb838-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb838-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb838-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb838-base.apk")
zo = zipfile.ZipFile("/tmp/bb838-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb838-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb838-unsigned.apk /tmp/bb838-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb838-signed.apk /tmp/bb838-aligned.apk
$BT/apksigner verify --verbose /tmp/bb838-signed.apk
cp /tmp/bb838-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


