#!/bin/bash
# v844: wei 2026-11-30 令删除 GitHub 云备份——
# 「GitHub 云备份」行 + 卡内展开区（账号/仓库/最近
# 备份/立即备份/从云端恢复/断开/自动备份开关+分段）
# 全删，GithubBackup.java 整文件删除，设备码登录、
# 仓库备份/恢复、自动备份钩子一并摘除，源码内零残
# 留（SettingsStore 经核查本无该钩子，无需改动）。
# 保留 v844 其余全部：本地导出/导入配置（行、SAF
# 流程、确认框、ConfigBackup 载荷、Key 红线）、面
# 板新默认 比例 80% / 不透明度 75%、时光机导航行
# 删除 + 保留时长迁面板卡片；v842 诊断探针
# （RemoveReason/KeepAlive）保留。未 commit/push。
# versionCode 844。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v844-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb844-classes /tmp/bb844-dex /tmp/bb844-stubs && mkdir -p /tmp/bb844-classes /tmp/bb844-dex /tmp/bb844-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb844-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb844-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb844-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb844-classes && $JDK/bin/jar --create --file /tmp/bb844-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb844-dex /tmp/bb844-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb844-apktool && cp -r $APKTOOL_DIR /tmp/bb844-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 844/' /tmp/bb844-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb844-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb844-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb844-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb844-base.apk")
zo = zipfile.ZipFile("/tmp/bb844-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb844-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb844-unsigned.apk /tmp/bb844-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb844-signed.apk /tmp/bb844-aligned.apk
$BT/apksigner verify --verbose /tmp/bb844-signed.apk
cp /tmp/bb844-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


