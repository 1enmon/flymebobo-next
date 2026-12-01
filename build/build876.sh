#!/bin/bash
# v876: 一件事——把老小签加回来当呼吸灯形态选项
# （wei：「以前的小签能加回来吗」→「加上吧」）。
# v784 当年只摘了设置开关、把 FeatureFlags
# .lightSlimDot 强制 true，下游全部形态分支（签
# 尺寸 13×38/圆角/药丸间距/光晕窗口/场景藏签/
# 点开面板）都原样留着，本版即按当年预留的回滚
# 路恢复：① FeatureFlags 键 lightSlimDot 恢复真
# 值直收（set/load 都读存量，默认 true=细边——
# v784 后装机的用户没这个键、现有用户形态不变）；
# ② 设置页「呼吸灯与面板」卡位置行下方加「呼吸
# 灯形态」chips（细边/小签，与位置 chips 同款），
# 写布尔 + 镜像 + FEATURE_TOGGLE 广播，XposedEntry
# 收到喊 refreshLightDot 当场换形态、不用重启；
# 选小签时细条长度行置灰（细边专属）。③ 距离口
# 径核对（wei：「记得小签和药丸、面板之间的距
# 离啊」）：药丸列间距本就是 14dp − 签宽（v686），
# 两种形态下药丸内缘都落在离屏边 14dp——小签侧
# 只剩 1dp 发丝缝、贴着签长出来不重叠；面板盒
# 左右 14dp 边距 + 顶锚（签顶 −30dp）与形态无
# 关，切换不挪位，无需改码。④ 小签形态开面板自
# 动藏签（wei 定）：showLightPanelInternal 藏、
# dismissLightPanel 恢复，applyLightDotPos 末尾
# 加守卫 syncLightTabPanelHide 防闪收尾把签顶回
# 来；细边形态面板开合行为一字不变。⑤ 横屏小签
# 内侧触摸扩区归零：当年小签被摘的动因之一就是
# 横屏视频里约 25dp 宽的窗口吃亮度竖划，横屏窗
# 口只剩签本体 13dp（细边窗口 12dp 同量级），
# 竖屏照旧 12dp 扩区。动 BubbleWindow /
# FeatureFlags / MainActivity / XposedEntry。
# 未 commit/push（wei 先测）。versionCode 876。
# （以下为 v874 头注，存档）
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v876-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb876-classes /tmp/bb876-dex /tmp/bb876-stubs && mkdir -p /tmp/bb876-classes /tmp/bb876-dex /tmp/bb876-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb876-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb876-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb876-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb876-classes && $JDK/bin/jar --create --file /tmp/bb876-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb876-dex /tmp/bb876-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb876-apktool && cp -r $APKTOOL_DIR /tmp/bb876-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 876/' /tmp/bb876-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb876-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb876-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb876-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb876-base.apk")
zo = zipfile.ZipFile("/tmp/bb876-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb876-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb876-unsigned.apk /tmp/bb876-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb876-signed.apk /tmp/bb876-aligned.apk
$BT/apksigner verify --verbose /tmp/bb876-signed.apk
cp /tmp/bb876-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


