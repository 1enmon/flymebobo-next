#!/bin/bash
# v858: 一件事——面板便签行也斜着。wei：
# 「也要斜着」+「出边也没事」——
# buildLightNoteRow 的纸面 note 加
# setRotation(-1.3f)（与悬浮便签同角，
# v851 面板不倾斜的定版被推翻）；不做
# 防裁边距，只把 root/frame 两层
# clipChildren/clipToPadding 放开让倾
# 角微微出边；手势仍挂未旋转的 root，
# 点按/滑动/长按不变。悬浮便签未动，
# v857 其余内容原样。未 commit/push
# （wei 先测）。versionCode 858。
# （以下为 v857 头注，存档）
# v857: 三件事——① 今日卡共享槽标记
# （SlotLeadSpan）多行居中改对可见字形。
# v855 对 Layout 行框（首行顶→末行底）
# 居中，但槽行行距 1.45、行框带行间空
# 白，末行字形下方那截空白把中心拽低，
# wei 验后说「下滑了」。v857 多行分支
# 改为：块顶 = 首行基线 + ascent、块底
# = 末行基线 + descent（基线取自
# Layout、伸量取自文本画笔字体系数），
# 对字形本身居中；单行分支仍走首行行
# 框公式、像素级不变。环绕流式、标记
# 尺寸、三态规则不动。② wei：「下面的
# 按钮也换成文字版」——悬浮便签按钮去
# 胶囊底改纯文字：主按钮墨字加粗+下划
# 线、次按钮墨字 70%，标签/顺序/行为/
# 位置不变。③ wei：「便签都换成手写字
# 体」——站酷快乐体（ZCOOL KuaiLe，免
# 费商用）子集 assets/note_hand.ttf
# （GB2312+ASCII+常用标点；原字体本身
# 即 GB2312 级覆盖，子集 1,441,380 B、
# 仅比原 1,514,968 B 小 74 KB），便签
# 全部文字（标题/chip/正文/垫话/落款时
# 间/按钮，悬浮+面板行）经 noteHand-
# Typeface() 套用（createPackageContext
# 同 aiSlotIcon 路，静态缓存，读不到静
# 默回落原字体；加粗处传 BOLD 保强调）。
# 未 commit/push（wei 先测）。
# versionCode 857。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v858-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb858-classes /tmp/bb858-dex /tmp/bb858-stubs && mkdir -p /tmp/bb858-classes /tmp/bb858-dex /tmp/bb858-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb858-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb858-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb858-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb858-classes && $JDK/bin/jar --create --file /tmp/bb858-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb858-dex /tmp/bb858-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb858-apktool && cp -r $APKTOOL_DIR /tmp/bb858-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 858/' /tmp/bb858-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb858-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb858-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb858-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb858-base.apk")
zo = zipfile.ZipFile("/tmp/bb858-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb858-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb858-unsigned.apk /tmp/bb858-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb858-signed.apk /tmp/bb858-aligned.apk
$BT/apksigner verify --verbose /tmp/bb858-signed.apk
cp /tmp/bb858-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


