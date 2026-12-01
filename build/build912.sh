#!/bin/bash
# v912: AI 通道改自动测试 + 指示灯（wei 2026-12-02
# 00:44 起连改三句定版：不要文字钮、不要挪位置）。
# 1) 两张通道卡的「测试连接」文字钮全部去掉（系统
#    卡底部 foot 只剩风险说明、自带 Key 卡底部整行
#    删除不留空行）；每卡头右上角（与通道名同行、
#    右对齐）放 10dp 小圆点指示灯：绿 = 连接成功、
#    红 = 失败、未出结果前暗灰过渡，有结果只准红/
#    绿两态；灯旁无文字，系统卡内状态行保留不动。
# 2) 探测逻辑复用原 testAicyConnection/testAiConn-
#    ection 的探测体，改造成回调式 probeAicyConn-
#    ection/probeAiConnection：结果不弹 Toast，只回
#    调点灯 + FileLog 留痕；BYOK 配置为空直接判红。
# 3) 自动测触发：Ai 卡展开 / AI 通道组展开 / 切换
#    通道（均走节流）/ 保存 Key 后（BYOK 强制重
#    测）。节流：同一通道进程内 30 秒不重复测；测
#    中防重入（aicyTestRunning / aiKeyProbeRun-
#    ning）。灯状态存成员字段 aiLampSys/KeyState，
#    页面重建按上次结果恢复。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v912-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb912-classes /tmp/bb912-dex /tmp/bb912-stubs && mkdir -p /tmp/bb912-classes /tmp/bb912-dex /tmp/bb912-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb912-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb912-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb912-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb912-classes && $JDK/bin/jar --create --file /tmp/bb912-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb912-dex /tmp/bb912-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb912-apktool && cp -r $APKTOOL_DIR /tmp/bb912-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 912/' /tmp/bb912-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb912-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb912-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb912-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb912-base.apk")
zo = zipfile.ZipFile("/tmp/bb912-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb912-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb912-unsigned.apk /tmp/bb912-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb912-signed.apk /tmp/bb912-aligned.apk
$BT/apksigner verify --verbose /tmp/bb912-signed.apk
cp /tmp/bb912-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
