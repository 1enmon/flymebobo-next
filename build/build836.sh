#!/bin/bash
# v836: 在 v835 之上（wei 逐项定，全部落在静默规则卡）：
# 1. 「应用规则」展开区顶部「全部应用」块补回「平时」
#    段（弹出/收纳/永不弹，QUIET_RULE_LABELS_DEFAULT）：
#    与卡首大药丸同一设定（KEY_DEFAULT /
#    setQuietRuleMode），两处在 refreshQuietRuleSegs
#    里互刷（改一处另一处跟着变）；平时在上、场景里
#    在下，与逐应用行同构。不走逐应用行的翻面逻辑，
#    单独登记 quietDefaultRuleSeg 同步。
# 2. 临时静默改菜单栏：整宽栏（左标题 + 右状态值
#    「未开启 / 剩 X 分钟」+ 中心旋转箭头），点栏卡
#    内展开（默认收起）：展开区 = 按钮行 [关闭]
#    [30 分钟][1 小时][2 小时][4 小时]（统一药丸样：
#    选中青绿实底白字；未开启时「关闭」选中、静默中
#    正在跑的时长选中；点时长开启/重启、点关闭提前
#    取消，选完收起；所选时长经 persistQuietSettings
#    落盘原键）+ 发丝线 + 勿扰联动开关行与授权提示
#    （自原分区迁入，接线/联动不动）。整宽动作按钮、
#    大状态字/倒计时/状态副文案、长说明段全删。
# 3. 连发突破 / @我突破迁进「应用规则」展开区底部
#    （名单之下），接线/联动不动；原「突破」「联动
#    与突破」分区标题、场景模式行下说明段、卡底
#    「判定顺序」整段一并删除——本卡到临时静默展开
#    区为止。
# 纯呈现/结构：Feature 定义、键、默认值与落盘口径
# 未动。未 commit/push。versionCode 836。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v836-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb836-classes /tmp/bb836-dex /tmp/bb836-stubs && mkdir -p /tmp/bb836-classes /tmp/bb836-dex /tmp/bb836-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb836-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb836-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb836-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb836-classes && $JDK/bin/jar --create --file /tmp/bb836-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb836-dex /tmp/bb836-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb836-apktool && cp -r $APKTOOL_DIR /tmp/bb836-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 836/' /tmp/bb836-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb836-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb836-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb836-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb836-base.apk")
zo = zipfile.ZipFile("/tmp/bb836-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb836-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb836-unsigned.apk /tmp/bb836-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb836-signed.apk /tmp/bb836-aligned.apk
$BT/apksigner verify --verbose /tmp/bb836-signed.apk
cp /tmp/bb836-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


