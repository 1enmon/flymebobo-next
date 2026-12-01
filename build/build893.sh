#!/bin/bash
# v893: 三件事（wei 清单复验后连报）。① 音乐卡
# 「词」开关观感反转修复：开关极性本身没错——经
# 典卡歌词行显隐此前只认「有没有行」、不认跟随
# 开关，NS 监听被 v888 自愈等通道武装后行自己冒
# 出来、开关脸却是关的，点一下想关反而打开。经
# 典卡建卡/新行到达/分页建卡三处行显隐一律改认
# lightLyricFollow，与光幕卡同规。② 通知卡溢出
# 行翻不到（清单 1 号）：行本来全建了，病在行容
# 器高只靠 ScrollView 的 UNSPECIFIED 实测、多层
# AT_MOST 下在真机量短——容器把超出的行 clip 在
# 界外、滚动范围恰为 0。行容器高改显式钉全量内
# 容高（重建两分支 + 菜单增删后刷新），行数预算
# 只管视口高；可用高测算优先用孩子真实布局高。
# ③ 通知叠加改并入一颗药丸（wei 定版，推翻 v877
# 多槽位）：到达/消息提醒进并入集合（≤3、新→
# 旧），脸 = 最新条——图标牌堆（最新全露、其余
# 每张露 1/3）、文字显最新条；每条各自 11.2 秒
# 到期（常显档不设到期）、被打开/移除摘条落脸
# 到下一条最新、开面板全清；v877 槽机器整体删
# 除（grep 零残留）。含 v892 全部改动。未
# commit/push。versionCode 893。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v893-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb893-classes /tmp/bb893-dex /tmp/bb893-stubs && mkdir -p /tmp/bb893-classes /tmp/bb893-dex /tmp/bb893-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb893-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb893-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb893-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb893-classes && $JDK/bin/jar --create --file /tmp/bb893-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb893-dex /tmp/bb893-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb893-apktool && cp -r $APKTOOL_DIR /tmp/bb893-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 893/' /tmp/bb893-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb893-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb893-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb893-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb893-base.apk")
zo = zipfile.ZipFile("/tmp/bb893-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb893-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb893-unsigned.apk /tmp/bb893-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb893-signed.apk /tmp/bb893-aligned.apk
$BT/apksigner verify --verbose /tmp/bb893-signed.apk
cp /tmp/bb893-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


