#!/bin/bash
# v919（wei 2026-12-02 定）：只加一件——App 进
# 程崩溃哨兵（新文件 AppCrashGuard，与
# XposedEntry 给 SystemUI 装的同款：默认未捕
# 获异常处理器先把 FATAL 堆栈落 FileLog 再交
# 回原处理器，不改变崩溃行为）。装在
# MainActivity.onCreate 与 RiskGateActivity.
# onCreate 最开头（super 之后），进程级只装一
# 次。此前哨兵只有 SystemUI/Aicy 进程有，v918
# 真机「打开 App 什么都没点就闪退」没留下堆
# 栈，故补此哨兵留证。本轮曾试作的弹窗风格统
# 一 / GitHub 加速线路 / 启动链兜底加固已按
# wei 01:46 改令全部撤销，本包相对 v918 仅此
# 一处改动。其余沿用 v918（咖啡二维码图修复/
# 许可声明/角标 11dp/标题行双丸/入场动画/冷
# 启动链/风险整页/启动动画 A 等）。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v919-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb919-classes /tmp/bb919-dex /tmp/bb919-stubs && mkdir -p /tmp/bb919-classes /tmp/bb919-dex /tmp/bb919-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb919-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb919-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb919-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb919-classes && $JDK/bin/jar --create --file /tmp/bb919-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb919-dex /tmp/bb919-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb919-apktool && cp -r $APKTOOL_DIR /tmp/bb919-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 919/' /tmp/bb919-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb919-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb919-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb919-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb919-base.apk")
zo = zipfile.ZipFile("/tmp/bb919-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb919-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb919-unsigned.apk /tmp/bb919-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb919-signed.apk /tmp/bb919-aligned.apk
$BT/apksigner verify --verbose /tmp/bb919-signed.apk
cp /tmp/bb919-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
