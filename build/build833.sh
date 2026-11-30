#!/bin/bash
# v833: 设置页按预览定稿重做版式（wei 判 v832 只换分组、
# 没换版式语言）——行去图标砖改平铺、卡内发丝线分隔、
# 静默规则常展开、早报时间城市收成导航行。纯呈现层。
# - 六板块：常用（轻气泡总开关/保留原通知/呼吸灯常亮平铺
#   直达 + 下载与安装/验证码与隐私两张功能卡）/ 静默规则
#   （原卡不动）/ 外观（轻气泡卡改名「呼吸灯与面板」）/
#   提醒（新平铺卡：每日早报/昨日回顾/消息提醒/今日心语/
#   跟随场景模式整段搬入）/ AI（AI 卡改名「AI 管家」，今
#   日心语两行搬去提醒）/ 数据与关于（新平铺卡：时光机保
#   留时长 + 检查更新行；导出/导入/云备份未实现不造行）。
# - 长按菜单行搬进呼吸灯与面板卡；检查更新从页脚链接行
#   搬进数据与关于。notif 的 Feature 改 parent="common"
#   退出顶层卡（同 sceneMode 记 "quiet" 的口径），行标题
#   按预览改「轻气泡」。
# - 63 个开关的键、默认值、联动、落盘/镜像/广播链一概
#   未动（构建前已逐条 diff 全部 Feature 定义核对）。
# 未 commit/push。versionName 仍 2.5.5（versionCode 833）。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v833-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb833-classes /tmp/bb833-dex /tmp/bb833-stubs && mkdir -p /tmp/bb833-classes /tmp/bb833-dex /tmp/bb833-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb833-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb833-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb833-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb833-classes && $JDK/bin/jar --create --file /tmp/bb833-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb833-dex /tmp/bb833-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb833-apktool && cp -r $APKTOOL_DIR /tmp/bb833-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 833/' /tmp/bb833-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb833-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb833-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb833-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb833-base.apk")
zo = zipfile.ZipFile("/tmp/bb833-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb833-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb833-unsigned.apk /tmp/bb833-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb833-signed.apk /tmp/bb833-aligned.apk
$BT/apksigner verify --verbose /tmp/bb833-signed.apk
cp /tmp/bb833-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


