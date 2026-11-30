#!/bin/bash
# v835: 在 v834 之上四件事（wei 逐项定）：
# 1. 「场景例外」行撤销——「场景模式只是开关」：场景
#    模式总开关行迁到「应用规则」正下方（纯开关行，
#    无箭头无展开，副文案/落盘/联动未动）；场景相关
#    内容全收进「应用规则」展开区（顶部「全部应用」
#    场景里默认段 + 说明 + 逐应用平时/场景里两排）。
#    原名「场景例外」只留作搜索隐藏同义词（并入场景
#    模式开关条目的关键词，搜旧名仍落到该行）。
# 2. 展开箭头中心旋转：buildExpandChevron 改固定
#    28dp 正方形盒 + 字形居中（gravity CENTER + 去字
#    体内边距）+ pivot 钉在盒心——旧 WRAP_CONTENT 行
#    盒里字形墨迹偏位、绕盒心公转看着像绕边转。旋转
#    动画（setChevronExpanded 的 animate().rotation，
#    180ms 不变）全程绕同一 pivot，每一帧都原地转。
#    全部可展开卡头/导航行共用此构建器，一处齐。
# 3. 下载与安装 / 验证码与隐私并入「常用」卡：常用
#    卡 = 三开关行 + 两段卡内可展开行（行头 + 卡内
#    展开原内容），五行发丝线分隔；卡外两张独立卡
#    撤销。内容/接线未动；搜索路径改记「常用」（验
#    证码子行前缀同步）；功能引导的滚动目标改父链
#    累加（视图嵌套变深，scrollToView 同口径）。
# 4. 两卡颜色统一到 v834 预览取色板：青绿 #0D9F8A
#    （PILL_TEAL）/ 浅青 #E6F5F2 / 未选灰 #EEEEEE。
#    buildSwitch 青绿圈定扩到 dl/code 主开关 + 验证
#    码子行 + sceneMode/burstBreak/mentionBreak；
#    静默规则卡的勿扰联动行（QuietSwitchRow 开态）、
#    逐应用分段选中字色（quietSegRow accent）、无图
#    标应用首字、临时静默动作按钮（字 PILL_TEAL /
#    底 PILL_TEAL_BG）、静默时长药丸（选中 PILL_TEAL
#    / 未选 PILL_GREY）一并换青绿。两卡之外不动。
# 纯呈现/文案：41 条 Feature 定义与 v834 逐字一致
# （脚本外已自动比对）。未 commit/push。versionCode 835。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v835-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb835-classes /tmp/bb835-dex /tmp/bb835-stubs && mkdir -p /tmp/bb835-classes /tmp/bb835-dex /tmp/bb835-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb835-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb835-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb835-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb835-classes && $JDK/bin/jar --create --file /tmp/bb835-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb835-dex /tmp/bb835-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb835-apktool && cp -r $APKTOOL_DIR /tmp/bb835-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 835/' /tmp/bb835-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb835-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb835-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb835-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb835-base.apk")
zo = zipfile.ZipFile("/tmp/bb835-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb835-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb835-unsigned.apk /tmp/bb835-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb835-signed.apk /tmp/bb835-aligned.apk
$BT/apksigner verify --verbose /tmp/bb835-signed.apk
cp /tmp/bb835-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


