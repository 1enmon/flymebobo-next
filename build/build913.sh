#!/bin/bash
# v913: 记忆本页与提示词页全沉浸 + 进入动画
# （wei 2026-12-02 00:46–00:50 定，动画预览已点准）。
# 1) 全沉浸：两页 requestWindowFeature(NO_TITLE)
#    去掉系统标题栏大黑边；applyEdgeToEdge 同
#    MainActivity 口径——状态栏/导航栏透明、内容
#    延伸到两栏下方、状态栏图标深色；box 顶部内
#    边距补状态栏高、底部补导航栏高；窗口底色设
#    PAGE_BG 防上滑动画露底。页头左侧补轻量返回
#    箭头（‹ → finish()），提示词页头同时补回标
#    题「提示词」（原靠标题栏显示）。
# 2) 进入动画（照预览参数）：整页根视图上滑
#    12dp + 淡入 280ms；页内元素自 30ms 起每张延
#    迟 45ms、上浮 8dp + 淡入 260ms（记忆本：页
#    头→教记卡→来源卡→五组卡→清空钮；提示词：
#    页头→分组标签/卡依次→页底钮）。enterPlayed
#    标记只播首次创建，onResume 与页内重渲染不
#    重播。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v913-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb913-classes /tmp/bb913-dex /tmp/bb913-stubs && mkdir -p /tmp/bb913-classes /tmp/bb913-dex /tmp/bb913-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb913-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb913-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb913-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb913-classes && $JDK/bin/jar --create --file /tmp/bb913-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb913-dex /tmp/bb913-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb913-apktool && cp -r $APKTOOL_DIR /tmp/bb913-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 913/' /tmp/bb913-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb913-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb913-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb913-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb913-base.apk")
zo = zipfile.ZipFile("/tmp/bb913-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb913-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb913-unsigned.apk /tmp/bb913-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb913-signed.apk /tmp/bb913-aligned.apk
$BT/apksigner verify --verbose /tmp/bb913-signed.apk
cp /tmp/bb913-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
