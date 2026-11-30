#!/bin/bash
# v827: 修「保留原通知」开着时原通知照样被撤 +
# 收纳通知全程无声(wei 真机日志实锤)。两处根因:
# (a) NS 内存里的 FeatureFlags.keepOriginal 永远
# 跟不上开关——FEATURE_TOGGLE 广播连日零送达 NS
# 进程的证据,静态值停在 false,NS 照撤;而
# SystemUI 侧应用了开关(旧补播门又因此不响),
# 两进程分裂 = 没原通知也没声。修:NS 裁决点改
# 现读 flymebobo_features prefs 落盘值(App 每次
# 拨开关都 commit,NS 同进程同 prefs),静态只作
# 缺省;SettingsStore.buildContent 给 keepOriginal
# 加显式保底行,镜像文件恒有 f.keepOriginal。
# (b) 补播门 origCancelled 把 keepOriginal 算成
# 「不补播」(旧假设「原通知还在、系统自己会响」,
# Flyme 上不成立)。修:补播与撤除分家——
# NotifCollectionHook 公式去掉 !keepOriginal;
# NotificationService 新增 origReplay(同公式去
# keepOrigShade)管声音 extra 的附带,撤除仍走原
# origCancelled 一字不动;OrigSound 其余门(静音/
# 勿扰/1 秒节流/无声不播)全保留,补播日志行不变。
# 其余与 v826 完全一致(细边已退回原版)。未
# commit/push。
# versionName 仍 2.5.5(versionCode 827)。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v827-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb827-classes /tmp/bb827-dex /tmp/bb827-stubs && mkdir -p /tmp/bb827-classes /tmp/bb827-dex /tmp/bb827-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb827-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb827-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb827-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb827-classes && $JDK/bin/jar --create --file /tmp/bb827-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb827-dex /tmp/bb827-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb827-apktool && cp -r $APKTOOL_DIR /tmp/bb827-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 827/' /tmp/bb827-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb827-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb827-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb827-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb827-base.apk")
zo = zipfile.ZipFile("/tmp/bb827-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb827-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb827-unsigned.apk /tmp/bb827-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb827-signed.apk /tmp/bb827-aligned.apk
$BT/apksigner verify --verbose /tmp/bb827-signed.apk
cp /tmp/bb827-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


