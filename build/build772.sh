#!/bin/bash
# v772: 去掉「分离式」布局，只保留分页一种
# （wei 03:07-03:08：「去掉分离式」「不做分离
# 式了」「就保留这一种」）。删除范围：设置页轻
# 气泡节「中段分页卡片」开关整行下线；FeatureFlags
# 的分页开关字段/广播分支/载入一并删除，键不再读
# 取、旧 prefs 值忽略；面板构建里分离开关分支整
# 体下线——rebuildLightPanelRows 中独立早报卡/
# 码卡/信息卡/下载卡四条分支删除，分离式专属的
# buildLightMorningCard、buildLightDownloadCard、
# todayCalmText 三个函数无其他调用方一并删除
# （buildLightCodeCard/buildLightInfoCard 还有手
# 动识别悬浮卡在用，保留）；buildLightTodayCard
# 中段的行程/待取件两行与清闲版删除，中段恒走分
# 页器，今日卡常驻完整形态（v743 口径升为唯一口
# 径）。面板顺序与 v771 定版一致：今日卡（含分页
# 区）→全部清除行→音乐卡→普通通知单独成区→计
# 数条沉底。细条形态：原触发判定（有待处理项时
# 收细条）只活在分离式布局内，分页布局下今日卡
# 本就常驻完整形态——细条渲染分支保留未删，但
# full 恒真、面板内已无出场条件；今日卡关时仍走
# 收纳标题行+底部时光机入口（与细条无关，未动）。
# 数据层（信息卡落盘、早报状态、各卡数据）不动。
# 累积 v564-v771。未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v772-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb772-classes /tmp/bb772-dex && mkdir -p /tmp/bb772-classes /tmp/bb772-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb772-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb772-classes && $JDK/bin/jar --create --file /tmp/bb772-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb772-dex /tmp/bb772-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb772-apktool && cp -r $APKTOOL_DIR /tmp/bb772-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 772/' /tmp/bb772-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb772-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb772-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb772-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb772-base.apk")
zo = zipfile.ZipFile("/tmp/bb772-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb772-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb772-unsigned.apk /tmp/bb772-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb772-signed.apk /tmp/bb772-aligned.apk
$BT/apksigner verify --verbose /tmp/bb772-signed.apk
cp /tmp/bb772-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"

