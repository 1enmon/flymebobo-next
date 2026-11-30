#!/bin/bash
# v742: 落 wei 点准的预览定版（中段分页卡片）——今日
# 卡尺寸不变，中段那一块（原行程/待取件两行或清闲文
# 案的区域）钉死 114dp，改成左右滑分页器：音乐页（音
# 乐卡紧凑版）、行程页（信息卡+独立码+快递并入码统
# 一归集，紧凑行）、下载页（下载卡紧凑版）、早报页、
# 昨日回顾页、周总结页，按内容存在建页；页序与默认
# 页按各页内容最新时间戳排（wei 定：谁最新先露谁，
# 同刻按音乐→行程→下载→早报→回顾→周总结），手动
# 滑走后本次开面板期间不抢回、下次打开重新定位；页
# 底小点可点跳页；无页时中段回清闲版、卡高一致。原
# 独立卡（音乐/信息/码/下载/早报）不再单独渲染，数
# 据/落盘/提醒/一票一卡合并/时光机联动管线全保留。
# 普通通知列表可视封顶 5 条（与行数滑杆冲突时 5 优
# 先）。总开关「中段分页卡片」(lightTodayPager，默
# 认开，今日卡节内)：关掉即回 v741 旧摆法（应用内
# 回退）。经典模式不受影响。累积 v564-v742。未
# commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v742-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb742-classes /tmp/bb742-dex && mkdir -p /tmp/bb742-classes /tmp/bb742-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb742-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb742-classes && $JDK/bin/jar --create --file /tmp/bb742-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb742-dex /tmp/bb742-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb742-apktool && cp -r $APKTOOL_DIR /tmp/bb742-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 742/' /tmp/bb742-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb742-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb742-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb742-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb742-base.apk")
zo = zipfile.ZipFile("/tmp/bb742-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb742-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb742-unsigned.apk /tmp/bb742-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb742-signed.apk /tmp/bb742-aligned.apk
$BT/apksigner verify --verbose /tmp/bb742-signed.apk
cp /tmp/bb742-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
