#!/bin/bash
# v834: 按预览只做顶部一段（wei：「先做这些，其他不
# 做，必须百分百像」；截图 5145 为准）：
# - 页眉状态标与「常用」分组小标按截图取色（青字
#   #0D9F8A / 浅青底 #E6F5F2）。
# - 搜索框：提示文案 = 预览句「搜索设置，如：呼吸
#   灯、早报、备份」（上一稿已改、本版保留）；圆角
#   改 13dp 圆角矩形（截图量算，非全药丸）；左侧补
#   运行时绘制的放大镜 compound drawable。接线不动。
# - 常用三开关（notif/keepOriginal/lightDotSteady）
#   开态换青绿 #0D9F8A（buildSwitch 内按键名圈定，
#   其余行维持主题蓝）。
# - 静默规则「全部应用」大药丸 TierPills 按截图重
#   做：文字定宽（左右 15dp）、高 40dp、间隔 8dp、
#   未选 #EEEEEE 底深字、选中 #0D9F8A 实底白字；
#   药丸行与「应用规则」之间去掉多余发丝线；临时
#   静默栏紧贴「场景例外」之下（发丝线分隔，位置
#   与分隔之外不动，本段控件/接线原样）。
# - 下载与安装 / 验证码与隐私两张卡按 wei 定挪
#   到「常用」卡正下方：去掉 v833 的「功能」板块
#   标题，两卡本体与内部不动；搜索索引路径由
#   「功能」改记「常用下方」。
# - 树清洁：两稿被取消的 v834 残留（SegControl 独
#   立药丸渲染、AI 通道分段药丸化、信息卡提前量/
#   静默时长/时长药丸一族的青绿着色与几何加大）已
#   全部回滚为 v833 原样（对 v833 成品 dex 逐项核
#   对）；功能/外观/提醒/AI/数据与关于五段未动。
# - 纯呈现层：41 条 Feature 定义（键/文案/默认/
#   parent）与 v833 逐字一致（脚本外已自动比对）。
# 未 commit/push。versionCode 834。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v834-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb834-classes /tmp/bb834-dex /tmp/bb834-stubs && mkdir -p /tmp/bb834-classes /tmp/bb834-dex /tmp/bb834-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb834-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb834-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb834-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb834-classes && $JDK/bin/jar --create --file /tmp/bb834-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb834-dex /tmp/bb834-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb834-apktool && cp -r $APKTOOL_DIR /tmp/bb834-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 834/' /tmp/bb834-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb834-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb834-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb834-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb834-base.apk")
zo = zipfile.ZipFile("/tmp/bb834-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb834-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb834-unsigned.apk /tmp/bb834-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb834-signed.apk /tmp/bb834-aligned.apk
$BT/apksigner verify --verbose /tmp/bb834-signed.apk
cp /tmp/bb834-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


