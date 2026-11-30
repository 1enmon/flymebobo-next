#!/bin/bash
# v743: 只改一条形态口径——分页模式（lightTodayPager
# 开）下今日卡常驻完整形态（wei：「这个卡片不变细条
# 了，就常驻」）：buildLightTodayCard 里 pagerOn 分支
# 的 full 判定钉死 true，无论有没有待处理普通通知、
# 栈空不空，打开面板都是完整卡（头部+今日一句+中段
# 分页区/清闲版+卡下横排计数行随 lightTodayFullForm
# 照旧挂载）；v742 为够着行程页做的判定调整被此口径
# 吸收。分页关时细条判定一字未动（v741 及更早定版，
# 细条透明无底 v658）。呼吸灯/小签显隐与药丸逻辑不
# 在此列。其余 v742 全部内容不动。累积 v564-v743。
# 未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v743-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb743-classes /tmp/bb743-dex && mkdir -p /tmp/bb743-classes /tmp/bb743-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb743-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb743-classes && $JDK/bin/jar --create --file /tmp/bb743-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb743-dex /tmp/bb743-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb743-apktool && cp -r $APKTOOL_DIR /tmp/bb743-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 743/' /tmp/bb743-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb743-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb743-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb743-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb743-base.apk")
zo = zipfile.ZipFile("/tmp/bb743-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb743-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb743-unsigned.apk /tmp/bb743-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb743-signed.apk /tmp/bb743-aligned.apk
$BT/apksigner verify --verbose /tmp/bb743-signed.apk
cp /tmp/bb743-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
