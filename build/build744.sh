#!/bin/bash
# v744: 只挪两个位置，其余不动（wei 截图红框定版：
# 「前三条永远沉底」「给他贴在最下面」+ 补口径分
# 家）：① 计数行三段（今日已处理/收纳/时光机）沉
# 底——不再贴今日卡下方，改由 rebuildLightPanelRows
# 在末尾挂到面板最底部作最后一行（普通通知列表之
# 下），列表长短、栈空与否都贴底边；行内口径、时
# 光机段点击不变，行内不再带「全部清除」。② 「全
# 部清除」单独一个位置：栈非空时贴今日卡正下方独
# 立一行靠右出现（buildLightClearAllRow），红色口
# 径与 lightClearAll 点击行为不变；栈空不出现。挂
# 载条件沿旧口径：只在今日卡完整形态；细条形态与
# 分页关的旧摆法（收纳标题行带全部清除）一字未
# 动。其余 v743 全部内容不动。累积 v564-v744。
# 未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v744-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb744-classes /tmp/bb744-dex && mkdir -p /tmp/bb744-classes /tmp/bb744-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb744-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb744-classes && $JDK/bin/jar --create --file /tmp/bb744-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb744-dex /tmp/bb744-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb744-apktool && cp -r $APKTOOL_DIR /tmp/bb744-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 744/' /tmp/bb744-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb744-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb744-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb744-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb744-base.apk")
zo = zipfile.ZipFile("/tmp/bb744-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb744-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb744-unsigned.apk /tmp/bb744-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb744-signed.apk /tmp/bb744-aligned.apk
$BT/apksigner verify --verbose /tmp/bb744-signed.apk
cp /tmp/bb744-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
