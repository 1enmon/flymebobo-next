#!/bin/bash
# v718: 概览让位单向陷阱修复（用户 2026-11-29 “气泡不见了”）。
# 根因：v693 概览让位只有下没有上——启动器探针实测只报
# shown、hidden 边从不到达，lightShellDown 置位后扛过设置
# 重载、扛过手动开关，只有 SystemUI 重启才恢复（今天启动
# 器作用域首次生效后爆发：down 五次、up 零次）。修法四道：
# ① 看门狗：down 后 5 秒自动恢复（新 down 重置计时），日志
# “Light overview up reason=timeout”；② ShellTop 恢复：
# ImmersiveSceneGuard 新增 onTopChanged 全变化回调，顶层
# 离开壳界面（非桌面/最近任务）立即恢复 reason=shelltop；
# ③ 重载恢复：ACTION_RELOAD_SETTINGS 与轻气泡开关翻动都
# 清过期让位 reason=reload；④ 启动器侧多备两条 hidden 边
# 探针（RecentsView.onVisibilityChanged、View.setVisibility
# 只认 RecentsView 实例），真边到了走 reason=hook。恢复统
# 一走 BubbleWindow.restoreOverviewDown。让位行为本身不
# 变（概览开着时呼吸灯照常撤下）。累积 v564-v717 全部内容。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v718-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb718-classes /tmp/bb718-dex && mkdir -p /tmp/bb718-classes /tmp/bb718-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb718-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb718-classes && $JDK/bin/jar --create --file /tmp/bb718-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb718-dex /tmp/bb718-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb718-apktool && cp -r $APKTOOL_DIR /tmp/bb718-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 718/' /tmp/bb718-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb718-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb718-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb718-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb718-base.apk")
zo = zipfile.ZipFile("/tmp/bb718-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb718-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb718-unsigned.apk /tmp/bb718-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb718-signed.apk /tmp/bb718-aligned.apk
$BT/apksigner verify --verbose /tmp/bb718-signed.apk
cp /tmp/bb718-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
