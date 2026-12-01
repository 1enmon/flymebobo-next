#!/bin/bash
# v884: 面板列表压住全部清除行——几何定案 + 结构
# 修复（只动 BubbleWindow）：
#  wei v883 截图逐像素坐实：滚动层顶与全部清除行
#  顶同带，第一条通知与「收纳 N 条/全部清除」同
#  带重叠——全部清除行在盒子的 AT_MOST 逐个量子
#  里被量成 0 高（v747 同族：剩余高被前面兄弟吃
#  光），子视图溢出绘制压进列表第一行；v881 的
#  dispatchDraw 硬裁只裁滚动层自身矩形，矩形本
#  身摆错了就无能为力（且终校只改高、不动顶）。
#  修：① 固定行（全部清除行/沉底计数行/标题行）
#  建好即 standalone 实测并把高度钉进
#  LayoutParams（pinFixedRowHeight），EXACTLY
#  入列、剩余高账再紧也饿不到；② 列表视口高在
#  重建当场同步落值（applyLightScrollHeightNow），
#  不再只等 post 的 cap，第一帧布局起视口即对；
#  ③ 终校落定自检：全部清除行高被改偏当场写回、
#  滚动层顶与清除行底差 >1px 打 WARN；④ 几何对
#  账日志 Light panel geom（open/exact/exact2，
#  签名去重）：盒内各直子 top-bottom/高/实测高
#  一次打全，下一份日志可直接核对几何。
#  v868 预算口径与 v881 硬裁不变。
# 未 commit/push（wei 先测）。
# versionCode 884。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v884-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb884-classes /tmp/bb884-dex /tmp/bb884-stubs && mkdir -p /tmp/bb884-classes /tmp/bb884-dex /tmp/bb884-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb884-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb884-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb884-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb884-classes && $JDK/bin/jar --create --file /tmp/bb884-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb884-dex /tmp/bb884-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb884-apktool && cp -r $APKTOOL_DIR /tmp/bb884-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 884/' /tmp/bb884-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb884-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb884-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb884-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb884-base.apk")
zo = zipfile.ZipFile("/tmp/bb884-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb884-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb884-unsigned.apk /tmp/bb884-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb884-signed.apk /tmp/bb884-aligned.apk
$BT/apksigner verify --verbose /tmp/bb884-signed.apk
cp /tmp/bb884-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


