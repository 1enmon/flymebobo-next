#!/bin/bash
# v900: 通知卡大卡模式（wei 预览定版，叠在 v899 之上，未
# commit/push）——预览 artifact tong-zhi-qia-da-qia-mo-shi-
# yu-lan 数值即规格：
# 1) 开关「通知卡大卡模式」键 lightNotifBigCard，默认关，
#    放设置页「面板卡片」卡新「通知卡片」节单独一行；全链：
#    FeatureFlags 字段/set/load + SettingsStore.saveAll 通用
#    镜像 + FEATURE_TOGGLE 广播（XposedEntry 转
#    onNotifBigCardChanged，面板开着当场重建换形态）+ 搜索
#    索引一条 + MainActivity.defaultFor 特判默认关 + 青绿
#    accent 名单。
# 2) 大卡形态（仅面板普通通知区，时光机不跟）：走共享行
#    构造 buildLightRow 分叉——卡高 = 普通行实测单位高 ×2
#    （建行前探针行量单位），图标 50dp，标题 17.5sp 粗
#    （applyLightScroll 横向跑马灯同源），正文 15sp 两行
#    窗，应用名/AI 标签/时间进首行 meta（预览排版），卡
#    间隔 10dp、圆角 18、内距 14。卡面：通知卡不透明度
#    滑杆 >0 跟随滑杆同公式；=0（默认没动）用音乐卡同款
#    标准底满 alpha，保证「一张卡」成立。手势（点开/左
#    滑删/长按菜单）与普通行同源不动。
# 3) 正文塞不下纵滚：BigBodyView 两行窗内纵向滚动播放
#    （正文复制首尾相接循环上滚，起止停顿同预览关键帧；
#    滚不滚跟全局 scroll 开关，与跑马灯同口径；Value-
#    Animator 既有做法，离窗/关面板即停）。
# 4) 同屏最多 3 张：lightBigCardVisible——基础 3 张，
#    其他卡占位账照 v868 折算（音乐/每张便签/分页页卡
#    各扣 1 张），保底 1 张；视口高仍走 v887/v894 单点
#    公式（lightNotifCardHeight 大卡分支：张数 × 卡单位
#    高 − 尾间隔，cap 的 post 一个写手；applyLightScroll-
#    Cap 大卡分支回同一公式取数）。
# versionCode 900。

set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v900-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb900-classes /tmp/bb900-dex /tmp/bb900-stubs && mkdir -p /tmp/bb900-classes /tmp/bb900-dex /tmp/bb900-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb900-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb900-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb900-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb900-classes && $JDK/bin/jar --create --file /tmp/bb900-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb900-dex /tmp/bb900-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb900-apktool && cp -r $APKTOOL_DIR /tmp/bb900-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 900/' /tmp/bb900-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb900-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb900-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb900-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb900-base.apk")
zo = zipfile.ZipFile("/tmp/bb900-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb900-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb900-unsigned.apk /tmp/bb900-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb900-signed.apk /tmp/bb900-aligned.apk
$BT/apksigner verify --verbose /tmp/bb900-signed.apk
cp /tmp/bb900-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


