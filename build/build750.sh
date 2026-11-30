#!/bin/bash
# v750: 收纳行时间呈现改版（wei 定版：「标签后
# 面的通知时间显示具体通知时间」「把时间换个地
# 方」「和标签上下行」「就上下行吧」）。只改
# BubbleWindow.buildLightRow 右端：原来 [标签
# chip][相对时间「刚刚/N分钟前」] 并排，改为竖
# 向小栈——上行标签 chip、下行具体时间（新
# lightClockText：HH:mm，跨天加「M月d日 」前缀），
# 11sp 灰字、右对齐、两行间隔 2dp，不再用相对时
# 间。时光机行与收纳行共用 buildLightRow（recall
# 参数区分），不打标、栈里只有时间一行，样式自
# 然一致。码卡片/分页码卡头/今日卡等其他
# lightAgoText 调用点一律不动；行高因此略增属
# 预期，列表封顶 5 条、长按菜单、左滑不变；经典
# 模式不动。累积 v564-v749。
# 未 commit/push。
# ---- 以下为 v749 头注（存档）----
# v749: 横屏呼吸灯钉死左上（wei 定版：「横屏呼吸
# 灯，给他固定显示，在左上角，再往上一段，不贴
# 紧」）。只改横屏锚点，竖屏一字不动：
# ① 横屏判定 lightLandscapeNow()：窗口管理器边
# 界宽>高（与 v711 落位同源）。实际方向
# lightDotRightEff()：横屏恒左、竖屏照设置——
# applyLightDotPos/光晕/角标/细条带四处落位共用，
# 小签与细贴边两形态同口径。
# ② 横屏锚点：lightDotParams.x=离左 10dp（悬浮
# 不贴边；面板卡离边 14dp 的量级、灯小略收），
# 签顶离顶 56dp（y=56-触摸扩区 12）——比竖屏上
# 档 0.16 换到横屏高约合 73dp 再往上提一段，又
# 不顶角。横屏不吃 lightDotY 自由停放、不吃档位。
# 横屏挖孔在长边中段（离顶约半屏高），56dp 处
# 与之不相干；窗口本就 CUTOUT_MODE_ALWAYS。
# ③ 横屏不解锁拖动（armDragRunnable 守卫）+
# persistLightPosFromDrag 横屏不落盘：钉死锚点，
# 且防横屏屏高算出的比例污染竖屏自由停放。
# ④ 光晕 x 同步离边 10dp；细条带 gravity 在落位
# 时顺带对齐（旋转立刻跟上）。显隐/呼吸/常亮/
# 栈空隐藏/手势方向/面板锚点（读 dotLiveY 自动
# 跟随）一律不动。旋转切换走 v711 既有回调重落位。
# 未 commit/push。
# ---- 以下为 v748 头注（存档）----
# ---- 以下为 v747 头注（存档）----
# ---- 以下为 v746 头注（存档）----
# ---- 以下为 v745 头注（存档）----
# v745: 今日卡内部版式三调整 + 音乐卡单独（wei
# 碎片定版）：① 摘要与行程换位——今日卡内今日一
# 句（摘要框）移到分页区之上（头部→今日一句→分
# 页区）。② 分页区不钉死高度——取消 v742 的
# 114dp 固定高，LightPagerView 按当前页实际条数
# 自适应：可视高 = min(条数, 2) 行（列表页累前两
# 条行高，长文页标题+正文前两行），不够两条就一
# 条高、不留白，多的页内纵向滚；0 条不建页（原
# 口径）。③ 音乐退出分页区恢复独立卡——collect
# PagerPages 不再建音乐页，rebuildLightPanelRows
# 两种摆法都在今日卡正下方挂 buildLightMusic
# Card（普通通知列表之上），内容行为沿用、不受
# 「最多两条」影响；分页区只剩行程/下载/早报/昨
# 日回顾/周总结五类页。其余（最新页排序、计数沉
# 底、全部清除贴卡下、常驻完整形态、总开关）全
# 部不动。累积 v564-v745。
# 未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v750-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb750-classes /tmp/bb750-dex && mkdir -p /tmp/bb750-classes /tmp/bb750-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb750-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb750-classes && $JDK/bin/jar --create --file /tmp/bb750-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb750-dex /tmp/bb750-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb750-apktool && cp -r $APKTOOL_DIR /tmp/bb750-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 750/' /tmp/bb750-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb750-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb750-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb750-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb750-base.apk")
zo = zipfile.ZipFile("/tmp/bb750-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb750-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb750-unsigned.apk /tmp/bb750-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb750-signed.apk /tmp/bb750-aligned.apk
$BT/apksigner verify --verbose /tmp/bb750-signed.apk
cp /tmp/bb750-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
