#!/bin/bash
# v823: 光层撤胶囊轮廓——applyLightGlowPos 细贴边
# 分支里光层圆角改 0（纯矩形），与豆包源码 glow_bg
# 一致（源码本就无圆角）。v821 给的半高圆角在短条
# 长（74dp）时把 72×74 光层窗圆成近正圆盘（wei 截
# 图实锤）。其余全从 v822。其下为 v822 说明：
# v822: 细边渲染照豆包 demo 完整源码（wei 拿到全
# 套工程）对齐——v821 跟的是聊天里贴的片段，源码
# 有三处不同，全部改从源码：①灯条渐变翻转：源码
# bar_bg 是本色 → 近白色 → 本色（#29B6FF →
# #FFEAF7FF → #29B6FF，README「白芯青边」白色
# 是中央脊），v821 做反了（近白在两边）。②辉光起
# 始浓度改 α89（0x59，35%）（源码 glow_bg 原值，
# v821 用了片段的 0x66=102），光层窗宽改 72dp
# （源码 layout 原值，v821 是 74）；发光强度缩放
# 基准随之改 89（160% = 142）。③呼吸改源码
# MainActivity 驱动：单个动画器 0.35↔1 同值驱动
# 灯条与光层两层（撤 v821 的分层底 0.35/0.40 与
# 相位映射），插值器改框架公开的 Accelerate
# DecelerateInterpolator（撤 PathInterpolator
# 冒充的 FastOutSlowIn）；单程 1800ms 与快慢滑杆
# 口径不变。其余 v821 结构（光层窗贴边、胶囊轮
# 廓、长度同定两层高、流转同走两上色口、RGB/预
# 设单解析口、v818 窗口类型、v820 位置即时生效）
# 全保留。累积 v564-v821。未 commit/push。
# versionName 仍 2.5.5（versionCode 822）。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v823-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb823-classes /tmp/bb823-dex /tmp/bb823-stubs && mkdir -p /tmp/bb823-classes /tmp/bb823-dex /tmp/bb823-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb823-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb823-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb823-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb823-classes && $JDK/bin/jar --create --file /tmp/bb823-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb823-dex /tmp/bb823-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb823-apktool && cp -r $APKTOOL_DIR /tmp/bb823-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 823/' /tmp/bb823-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb823-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb823-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb823-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb823-base.apk")
zo = zipfile.ZipFile("/tmp/bb823-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb823-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb823-unsigned.apk /tmp/bb823-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb823-signed.apk /tmp/bb823-aligned.apk
$BT/apksigner verify --verbose /tmp/bb823-signed.apk
cp /tmp/bb823-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


