#!/bin/bash
# v777: 识屏线收口（wei 04:10-04:12 定版：
# 「以前的所有修改都去掉，只改解释」）。
# 唯一新改动：Aicy 识屏文字层选字菜单里的
# 「解释」换成「识别」+煤气泡图标——hook
# textselector.view.h 的 onCreateActionMode
# 改名换图标、onActionItemClicked 截获走取
# 字链（src=explain，会话门口径同 v758）。
# 撤销四项：① v776 的 activity-alias
# 「煤气泡识屏」+ RecognizeActivity 别名分
# 流；② AiBar 建议行「识别」塞钮 + A0.M 点
# 击链（AiBarButtonHook 只剩 u 会话标记与
# 解释替换，OCR 缓存管线保留）；③
# RecognizeActivity 的 PROCESS_TEXT 注册
# （成品 manifest 里 PROCESS_TEXT 应为 0
# 处；分享/快捷方式入口保留）；④ 控制中心
# 磁贴「识别屏幕」（manifest 注册与
# RecognizeTileService 本体删除，
# ACTION_TILE_RECOGNIZE 常量搬家
# ScreenOcrRelay、广播字符串不变，设置说
# 明文案改指现存入口）。
# 累积 v564-v776。未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v777-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb777-classes /tmp/bb777-dex && mkdir -p /tmp/bb777-classes /tmp/bb777-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb777-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb777-classes && $JDK/bin/jar --create --file /tmp/bb777-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb777-dex /tmp/bb777-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb777-apktool && cp -r $APKTOOL_DIR /tmp/bb777-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 777/' /tmp/bb777-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb777-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb777-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb777-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb777-base.apk")
zo = zipfile.ZipFile("/tmp/bb777-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb777-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb777-unsigned.apk /tmp/bb777-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb777-signed.apk /tmp/bb777-aligned.apk
$BT/apksigner verify --verbose /tmp/bb777-signed.apk
cp /tmp/bb777-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"

