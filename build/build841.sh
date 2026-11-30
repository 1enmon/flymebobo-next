#!/bin/bash
# v841: 「保留原通知」整链重写（wei 令——v827/v829/
# v830/v840 四轮补丁后仍未端到端打通：开关开着、NS
# 实锤没撤、钩子也放行，原通知却不在通知栏也不响）。
# 病根：四层状态（prefs / 镜像 / 各进程静态 / 开关广
# 播）+ 两份重复公式（NS 主裁决 + 钩子 803 行自算）。
# 本版砍到只剩「裁决点现读 + 唯一公式 + 裁决日志」：
# - 新增 KeepDecision：唯一裁决公式（keepShade /
#   origCancelled），NS 与 SystemUI 共用同一份代码、
#   同一组输入（总开关/保留/放行档/音乐/下载）。
# - NS：每条通知只算一次——输入用前置分支前已现读的
#   nsNotifOn/nsKo/nsRel（裁决点删除 v827 起的第二遍
#   prefs 重读）；裁决随 ACTION_NOTIFY 恒带出
#   （origCancelled true/false 都是裁决，广播路以
#   这份为准）；前置 13 分支的 nsKeepShade 改走
#   KeepDecision.keepShade（值不变）。
# - SystemUI（NotifCollectionHook）：三处裁决门
#   （v370 可见性改写 / 音乐藏匿 / 下载藏匿）与
#   data.origCancelled 全部改现读镜像文件
#   （SettingsStore.fileFeature 每次现读落盘）+
#   KeepDecision；FeatureFlags 的 keepOriginal /
#   notif / dl 静态退出一切裁决（只剩 UI 显示），
#   钩子内静态读点清零；保留判定成立时对原通知什
#   么都不做（不改可见性、不藏栏、不干涉声音）。
# - 可观测性：两边各打一行 KeepDecide（src=ns /
#   src=hook，同 key，带 ko/rel/master 现读值），
#   下次再坏一眼看出哪层读到了什么；CancelDiag 保留。
# - 进栏路径复审（NotifCollectionHook +
#   BubbleWindow.onNotification）：除上述三处静态门
#   外没有别的吃栏/吃声点——BubbleWindow 无
#   NotificationManager 访问、ACTION_DISMISS 只在
#   用户动作路径发送、NS 无 snooze/隐藏类调用。
# v840 其余审计修复全部保留；设置定义/UI 未动。
# 未 commit/push。versionCode 841。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v841-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb841-classes /tmp/bb841-dex /tmp/bb841-stubs && mkdir -p /tmp/bb841-classes /tmp/bb841-dex /tmp/bb841-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb841-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb841-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb841-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb841-classes && $JDK/bin/jar --create --file /tmp/bb841-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb841-dex /tmp/bb841-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb841-apktool && cp -r $APKTOOL_DIR /tmp/bb841-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 841/' /tmp/bb841-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb841-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb841-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb841-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb841-base.apk")
zo = zipfile.ZipFile("/tmp/bb841-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb841-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb841-unsigned.apk /tmp/bb841-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb841-signed.apk /tmp/bb841-aligned.apk
$BT/apksigner verify --verbose /tmp/bb841-signed.apk
cp /tmp/bb841-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


