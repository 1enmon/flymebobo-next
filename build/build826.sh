#!/bin/bash
# v826: 应 wei 令把细边呼吸灯的视觉渲染整体退回
# v812 (a05f9f0 / 2.5.4 发布) 实现——旧光晕
# (RADIAL dp(80) + 绑定窄带三层)、旧签身 (纯色
# tab + 窄带、slim 长度 dp(lightSlimLen))、旧呼吸
# (0.25→1 / 1600ms REVERSE)、旧落位与换色路径。
# v819-v825 重绘机器 (位图光云/SRC_IN 色调/强度
# 乘子/呼吸快慢/细边新键 lightStripLen/4dp 芯+
# 两头缩 8dp) 全撤;三滑杆中发光强度、呼吸快慢
# 两行删除,细边长度行恢复旧键 lightSlimLen
# (36-160,默认 72)。保留全部非视觉 v813-v825:
# 下载 12s 退休+暂停、横屏高度滑杆 lightDotYLand、
# 横屏手势监听、v818 窗口类型跟锁屏、v820 位置
# 即时落位;颜色解析保留数字感知口径,RGB 自定义
# 色继续喂旧渲染。未 commit/push。
# versionName 仍 2.5.5(versionCode 826)。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v826-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb826-classes /tmp/bb826-dex /tmp/bb826-stubs && mkdir -p /tmp/bb826-classes /tmp/bb826-dex /tmp/bb826-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb826-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb826-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb826-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb826-classes && $JDK/bin/jar --create --file /tmp/bb826-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb826-dex /tmp/bb826-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb826-apktool && cp -r $APKTOOL_DIR /tmp/bb826-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 826/' /tmp/bb826-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb826-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb826-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb826-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb826-base.apk")
zo = zipfile.ZipFile("/tmp/bb826-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb826-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb826-unsigned.apk /tmp/bb826-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb826-signed.apk /tmp/bb826-aligned.apk
$BT/apksigner verify --verbose /tmp/bb826-signed.apk
cp /tmp/bb826-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


