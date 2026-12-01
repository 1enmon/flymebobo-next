#!/bin/bash
# v907: wei 定（2026-12-02 凌晨）——设置页整理三张卡：
# 1) 外观卡（呼吸灯与面板）按对象分三组折叠：「呼吸灯」组
# （位置chips/形态/光效/细条长度/竖屏位置/横屏位置/颜色）、
# 「气泡」组（气泡显示/弹出通知跟随/药丸位置；气泡显示按
# wei 新令收进组内、不再平铺卡首，v878 口径作废）、「面板」
# 组（面板颜色/五杆/卡片透明度调整子组原样套入）。全卡 14
# 项分完无平铺剩余，三组默认收起、组头同款 chevron。
# 2) 面板卡片卡按卡片分四组折叠：「信息卡」（信息卡片节
# 全套）/「音乐卡」（音乐卡片节全套，自建主行换同款组头、
# 沿用 musicSubBlock 展开结构、组内第一行仍音乐总开关）/
# 「通知卡」（大卡模式+打开方式）/「其他」（长按菜单+时光
# 机保留时长）。原小节标由组头吸收。
# 3) 提醒卡整卡改折叠卡（卡头名「早报与消息提醒」，wei 点
# 头；分组标签仍「提醒」），卡内 5 行原样不动、不分组。
# 搜索索引：三张卡路径全部改记新组/新卡头路径，跳转自动展
# 开所在组/整卡（expandCard 新增 dotfold/pillfold/panelfold/
# infofold/notiffold/otherfold/remind，cardalpha 连带展开面
# 板组）；提醒卡 5 项索引此前整卡缺失、本版补齐。
# 所有键/联动/条件显隐/数值一字不动，只变容器与层级。
# versionCode 907。

set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v907-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb907-classes /tmp/bb907-dex /tmp/bb907-stubs && mkdir -p /tmp/bb907-classes /tmp/bb907-dex /tmp/bb907-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb907-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb907-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb907-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb907-classes && $JDK/bin/jar --create --file /tmp/bb907-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb907-dex /tmp/bb907-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb907-apktool && cp -r $APKTOOL_DIR /tmp/bb907-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 907/' /tmp/bb907-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb907-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb907-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb907-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb907-base.apk")
zo = zipfile.ZipFile("/tmp/bb907-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb907-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb907-unsigned.apk /tmp/bb907-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb907-signed.apk /tmp/bb907-aligned.apk
$BT/apksigner verify --verbose /tmp/bb907-signed.apk
cp /tmp/bb907-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
