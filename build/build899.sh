#!/bin/bash
# v899: wei 定版四件（叠在 v898 之上，未 commit/push）——
# 1) 识别气泡挪到边缘：手动识别忙碌药丸（showManualBusyPill）
#    不再屏幕居中，改挂呼吸灯窗口的药丸列首位，与新通知药丸
#    同位置同锚点（applyLightDotPos：pillFollowDot 跟随/独立、
#    左右恒同边、横竖屏），脸面改药丸同款底色；边缘窗口不在
#    场才回落旧居中窗口。脉冲与 35 秒看门狗不变。
# 2) 识别高于全部气泡：manualUiBlocking（边缘忙碌药丸或结
#    果便签在场）为最高档——到达（含 v893 并入集合）/消息提
#    醒/歌词/摘要/心语/主动提醒/早报各闪入口一律让路：到达
#    顺延存档（通知本体照常收纳），其余文本留置待续；收尾
#    链只清场不续闪；识别侧收尾后 resumeAfterManualUi 按原
#    优先级链统一续场。日志：Manual busy pill at edge /
#    Light pill yields to manual ui / resume deferred。
# 3) 识别结果便签整体小一号（约 0.89）：悬浮版宽 = 面板宽
#    x0.89，内距/字号（标题 13.5->12、正文 14->12.5、chip
#    11->10、落款与垫话 11.5->10.5、按钮 13.5->12）/胶带
#    92x25->82x22/卷角 30->27/圆角 6->5/红叉 38->34 同比
#    例收；面板便签行宽仍 MATCH_PARENT，字号内距同步下调
#    （正文 13.5->12、内距 16/13->14/12、胶带 72x18->
#    64x16、红叉 36->32）。
# 4) 悬浮便签落位改面板区 + 同为最高：不再居中，与面板盒
#    同对齐（同边 lightDotRight、同侧距 14dp、顶 = 面板顶
#    公式 dotLiveY+12-30 下限 24）；亮起前先走正常收尾清
#    掉在闪药丸、最后入窗居最前，在场期间 manualNoteUp
#    让路门与识别药丸同口径，关掉/收进/超时后续场恢复。
# versionCode 899。

set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v899-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb899-classes /tmp/bb899-dex /tmp/bb899-stubs && mkdir -p /tmp/bb899-classes /tmp/bb899-dex /tmp/bb899-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb899-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb899-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb899-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb899-classes && $JDK/bin/jar --create --file /tmp/bb899-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb899-dex /tmp/bb899-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb899-apktool && cp -r $APKTOOL_DIR /tmp/bb899-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 899/' /tmp/bb899-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb899-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb899-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb899-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb899-base.apk")
zo = zipfile.ZipFile("/tmp/bb899-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb899-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb899-unsigned.apk /tmp/bb899-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb899-signed.apk /tmp/bb899-aligned.apk
$BT/apksigner verify --verbose /tmp/bb899-signed.apk
cp /tmp/bb899-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


