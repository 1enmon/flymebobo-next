#!/bin/bash
# v739: 只修两件，其余全同 v738——
# ① 玻璃效果落第 3 档：v738 的窗口级 blur-behind 实测两宗罪
# （面板窗口是全屏 MATCH_PARENT、根布局靠全屏接点外关闭，
# FLAG_BLUR_BEHIND 按窗口足迹糊满整屏，wei 骂「怎么把我背景
# 模糊了」；且跨窗口模糊走合成管线天生慢一帧、开面板磨砂拖
# 着出来，wei 嫌延迟大）→ 撤掉窗口模糊，玻璃感靠卡面半透明
# （glassColor ×0.62）+ 底板轻压色（新增 glassPlateColor
# ×0.85，整块磨砂板压匀背景、卡面再透一层）实现，纯色层绘
# 制、开合即时到位无拖影；面板之外的背景全程不动、保持锐
# 利。开关 lightPanelGlass/不透明度滑杆/白模式黑描边/今日卡
# 细条透明红线都不变；日志标记 glass=tier3-frosted。
# ② 今日一句显示端再洗一道（纵深防御）：v738 真机截图里今
# 日一句仍是带壳 JSON 原文——NS 生成端 v736 已拆包，但修复
# 前落盘进 today_line.txt 的脏句被 BubbleWindow 读入时原样
# 端出、一直脏。BubbleWindow 新增 washTodayLineText（与 NS
# cleanLineReply 同款：剥围栏→JSON 取字段→正则抽中文句→终
# 检），loadTodayLineFile 读入与 onTodayLine 入口各洗一遍：
# 洗出变化回写落盘保持干净，洗不出人话整句丢弃走兜底；日
# 志打清来源（Today line load savedAt=… washed=… / load
# dropped dirty / in dropped dirty）。NS 生成端拆包不动。
# ③ 摘要开关标题恢复：aiSummary 开关标题「收纳摘要」改回
# 原标题「AI 摘要」（wei 本人确认；只改标题，key/行为不动）。
# 累积 v564-v739。未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v739-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb739-classes /tmp/bb739-dex && mkdir -p /tmp/bb739-classes /tmp/bb739-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb739-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb739-classes && $JDK/bin/jar --create --file /tmp/bb739-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb739-dex /tmp/bb739-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb739-apktool && cp -r $APKTOOL_DIR /tmp/bb739-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 739/' /tmp/bb739-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb739-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb739-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb739-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb739-base.apk")
zo = zipfile.ZipFile("/tmp/bb739-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb739-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb739-unsigned.apk /tmp/bb739-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb739-signed.apk /tmp/bb739-aligned.apk
$BT/apksigner verify --verbose /tmp/bb739-signed.apk
cp /tmp/bb739-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
