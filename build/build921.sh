#!/bin/bash
# v921（wei 2026-12-02 定）：把 v919 曾试作后撤销的两件
# 加回来（wei 验过本包即发 2.5.5 正式版）：① 更新流程弹
# 窗风格统一——UpdateChecker 全部弹窗（发现新版本/下载
# 更新/下载失败/需要安装权限）+ MainActivity 咖啡二维码
# 子弹窗，换 App 自家样式（与 v916 重启确认框/关于弹窗
# 同款：自绘白卡 16dp 圆角、主按钮青绿 #0D9F8A、次按钮
# 灰色文字钮）；文案、按钮语义、下载/安装/权限跳转逻辑
# 一字不动。② 更新下载 GitHub 加速——先直连官方地址，
# 连接失败/报错/中途约 15 秒无新字节（读超时）自动换镜
# 像前缀（gh-proxy.com、ghfast.top 按序），全线路失败才
# 报下载失败；下完照旧 v840 校验；FileLog 记实际线路
# （direct/mirror1/mirror2）。v920 的 badgeStyle 修复与
# AppCrashGuard 哨兵原样保留。其余沿用 v920，无其他改动。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v921-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb921-classes /tmp/bb921-dex /tmp/bb921-stubs && mkdir -p /tmp/bb921-classes /tmp/bb921-dex /tmp/bb921-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb921-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb921-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb921-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb921-classes && $JDK/bin/jar --create --file /tmp/bb921-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb921-dex /tmp/bb921-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb921-apktool && cp -r $APKTOOL_DIR /tmp/bb921-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 921/' /tmp/bb921-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb921-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb921-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb921-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb921-base.apk")
zo = zipfile.ZipFile("/tmp/bb921-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb921-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb921-unsigned.apk /tmp/bb921-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb921-signed.apk /tmp/bb921-aligned.apk
$BT/apksigner verify --verbose /tmp/bb921-signed.apk
cp /tmp/bb921-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
