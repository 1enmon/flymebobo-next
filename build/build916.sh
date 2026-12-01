#!/bin/bash
# v916（wei 2026-12-02 01:16–01:22 连定）：
# 1) 数字角标再小一号：v911 的 num 角标高/最小
#    宽 13dp→11dp、字 8sp→7sp、内距按 11/13 等
#    比微收、关字体内距防裁字；红点（5dp）与
#    v632 位置/显隐不动（BubbleWindow）。
# 2) 设置页顶部三绿丸整行删除；标题行右侧改
#    [状态检测丸][重启丸] 并列：状态丸收三项检
#    测（通知使用权/LSPosed 激活代判/运行），缺
#    通知权限点丸跳系统设置页，未激活弹说明，
#    onResume + 3 秒轮询刷新；重启丸沿用 v354。
# 3) 主设置页入场动画（v913 同参数：根 12dp/
#    280ms，元素 30+45ms 递延、8dp/260ms，守卫
#    只播一次）。
# 4) 冷启动链：风险告知首弹（正文抽共用
#    buildAiRiskBodyText，开 AI 老触发共用；
#    本版新键 aiRiskLaunchAgreed916，只弹第一
#    次，取消=退出 App）→ 统一权限申请
#    （POST_NOTIFICATIONS/READ_CALENDAR/
#    ACCESS_COARSE_LOCATION 打包一次，会话内
#    不重复）→ 入场动画。v798 单独申请并入。
# 5) 启动门风险告知改整页 RiskGateActivity
#    （v913 设计语言、六节分段白卡、整页专属开
#    头段；按钮只留 同意/不同意；老 Dialog 不
#    动）；10 秒倒计时两处全废（v612 口径作
#    废）；启动被拒的日历/定位在启用 AI 总开关
#    或记忆本时各补申请一轮。
# 6) 「重启系统界面」确认框与「关于轻气泡」弹窗
#    换自家自绘样式（白卡大圆角+青绿主按钮/链
#    接，文案不动）；GPL 行定版「GPL-3.0-only
#    · 本模块完全开源」，全仓「灵动岛」清零。
# 7) 「重启系统界面」确认框换自家自绘弹窗样式
#    （白卡大圆角+青绿主按钮+灰文字钮，文案与
#    重启逻辑不动）。
# 7) 启动动画方案 A（SplashAnimView 气泡上浮
#    汇聚+图标呼吸+细边亮起，约 2.2s，点屏跳
#    过、热启动不播、减弱动态降级淡入），位于
#    权限之后、主页入场之前（MainActivity 遮罩）。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v916-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb916-classes /tmp/bb916-dex /tmp/bb916-stubs && mkdir -p /tmp/bb916-classes /tmp/bb916-dex /tmp/bb916-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb916-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb916-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb916-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb916-classes && $JDK/bin/jar --create --file /tmp/bb916-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb916-dex /tmp/bb916-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb916-apktool && cp -r $APKTOOL_DIR /tmp/bb916-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 916/' /tmp/bb916-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb916-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb916-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb916-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb916-base.apk")
zo = zipfile.ZipFile("/tmp/bb916-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb916-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb916-unsigned.apk /tmp/bb916-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb916-signed.apk /tmp/bb916-aligned.apk
$BT/apksigner verify --verbose /tmp/bb916-signed.apk
cp /tmp/bb916-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
