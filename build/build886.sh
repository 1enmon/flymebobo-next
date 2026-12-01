#!/bin/bash
# v886: 三件事（wei 定）。① 歌词药丸飘音符：新
# 开关「歌词药丸飘音符」（lyricPillFloat，默认
# 关，挂音乐卡片组、飘歌词邻座）——词跟随药丸在
# 边缘亮着时，PillNoteFloatView 盖在小签窗口最上
# 层，5 颗小音符在药丸矩形（略外扩）里轻飘，与
# 面板飘层同一套视觉语言。② 飘层生命周期三态
# （wei 定版，药丸飘层与面板飘层同口径）：播放
# = 飘；暂停 = 冻在原地、保持可见（不淡出不消
# 失，慢速自检等恢复）；音乐没了（会话结束/音
# 乐卡关）= 才淡出消散（约 650ms）。面板飘层原
# 先暂停/没了都立即停，本版改 freeze/fade 两态。
# ③「隐藏通知栏音乐卡」整项删除（wei 判没效
# 果、「不做了」）：删 Feature/FeatureFlags 键、
# ShadeMediaHook 整文件、NotifCollectionHook 装
# 载、XposedEntry 翻动分支、NS 自撤路径（自撤
# 记号/会话销毁兜底/移除认号），源码与 dex 均零
# 残留（hideShadeMusic/ShadeMedia）。④ 音乐卡
# 片主行摘开关：主行只剩展开/收起，总开关搬进
# 展开区第一行改名「音乐总开关」（lightMusic-
# Card 本键），其余子行置灰联动不变，搜索落点
# 改总开关行。未 commit/push（wei 先测）。
# versionCode 886。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v886-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb886-classes /tmp/bb886-dex /tmp/bb886-stubs && mkdir -p /tmp/bb886-classes /tmp/bb886-dex /tmp/bb886-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb886-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb886-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb886-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb886-classes && $JDK/bin/jar --create --file /tmp/bb886-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb886-dex /tmp/bb886-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb886-apktool && cp -r $APKTOOL_DIR /tmp/bb886-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 886/' /tmp/bb886-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb886-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb886-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb886-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb886-base.apk")
zo = zipfile.ZipFile("/tmp/bb886-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb886-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb886-unsigned.apk /tmp/bb886-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb886-signed.apk /tmp/bb886-aligned.apk
$BT/apksigner verify --verbose /tmp/bb886-signed.apk
cp /tmp/bb886-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


