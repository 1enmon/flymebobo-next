#!/bin/bash
# v783: 只修一个用户反馈的 bug，其余
# v782 状态全保留（wei 04:50 定版）：
# TC_MENG 反馈「视频时滑动左侧调节
# 亮度失效」——轻气泡呼吸灯没接
# ImmersiveSceneGuard 场景让位，横屏
# 视频/游戏时小签还钉在边缘吃触摸。
# 改 BubbleWindow 场景让位一处：
# onSceneChanged 进场景——呼出带两种
# 形态都撤（hideLightSwipeZone）；
# 小签形态（!lightSlimDot）置
# lightSceneHidden 标记并 hideLightDot
# （连光晕一起撤，日志锚 "Light dot
# scene hide"）；退出场景清标记+重跑
# refreshLightDot 按现行规则恢复（日志
# 锚 "Light dot scene restore"）。
# refreshLightDot / syncLightGlow /
# showLightSwipeZone 各加同标记守卫，
# 让位中谁也不许把呼吸灯/光晕/呼出带
# 挂回来。细边形态整套不碰（不置位、
# 不记日志、场景里照旧）。
# 保留不动：v782 识屏三件（去蓝框/
# 结果框恢复/基线对齐）+ 经典侧让位。
# 累积 v564-v782。未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v783-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb783-classes /tmp/bb783-dex && mkdir -p /tmp/bb783-classes /tmp/bb783-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb783-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb783-classes && $JDK/bin/jar --create --file /tmp/bb783-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb783-dex /tmp/bb783-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb783-apktool && cp -r $APKTOOL_DIR /tmp/bb783-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 783/' /tmp/bb783-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb783-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb783-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb783-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb783-base.apk")
zo = zipfile.ZipFile("/tmp/bb783-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb783-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb783-unsigned.apk /tmp/bb783-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb783-signed.apk /tmp/bb783-aligned.apk
$BT/apksigner verify --verbose /tmp/bb783-signed.apk
cp /tmp/bb783-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"

