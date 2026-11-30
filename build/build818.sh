#!/bin/bash
# v818: 常驻窗口类型跟随锁屏状态（v817 实验定版）：
# 解锁 → TYPE_APPLICATION_OVERLAY（不抢视频应
# 用的亮度话语权，v817 已实测恢复）；锁屏 →
# TYPE_SYSTEM_ERROR（浮在锁屏之上）。BubbleWin-
# dow.persistentWindowType() 按 KeyguardManager
# 锁状态回型，覆盖六处构建：经典胶囊坞/堆叠、
# 轻气泡呼吸灯/呼出带/光晕、充电动画（后者参数
# 一次性缓存、只换构建不加重挂）。init 注册屏幕
# 关/开/解锁广播，锁状态一变 applyPersistent-
# WindowTypes 把已挂的五个常驻窗口（坞/堆叠/
# 呼吸灯/呼出带/光晕）原地换型重挂（只改 .type，
# v816 横屏 NOT_TOUCHABLE 等旗全保留），日志
# WinType init/apply 对账。v817 实验开关
# winTypeOverlay（设置行 + FeatureFlags 字段/
# set/load）整体删除。音乐 LED 窗口不动：它自
# v483 起就是 OVERLAY（SYSTEM_ERROR 在 Flyme
# 上会被状态栏内缩、压掉底排灯珠），本就没有亮
# 度问题。瞬时窗口（面板/菜单/舞台/来电/时光
# 机/面纱）恒 SYSTEM_ERROR 不动。累积 v564-
# v817。未 commit/push。
# versionName 仍 2.5.5（versionCode 818）。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v818-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb818-classes /tmp/bb818-dex /tmp/bb818-stubs && mkdir -p /tmp/bb818-classes /tmp/bb818-dex /tmp/bb818-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb818-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb818-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb818-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb818-classes && $JDK/bin/jar --create --file /tmp/bb818-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb818-dex /tmp/bb818-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb818-apktool && cp -r $APKTOOL_DIR /tmp/bb818-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 818/' /tmp/bb818-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb818-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb818-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb818-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb818-base.apk")
zo = zipfile.ZipFile("/tmp/bb818-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb818-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb818-unsigned.apk /tmp/bb818-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb818-signed.apk /tmp/bb818-aligned.apk
$BT/apksigner verify --verbose /tmp/bb818-signed.apk
cp /tmp/bb818-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


