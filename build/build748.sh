#!/bin/bash
# v748: 火车票 B 票面式 + 多票横滑 + 空态缩卡
# （wei 三条定版）：
# ① 火车票条目改 B 票面式（预览 huo-che-piao-
# pai-ban-yu-lan 点准 B）：左栏车次大字 + 车型
# （G 高铁/D 动车…首字母推）+ 日期词，竖线分
# 隔；右栏出发/到达站对排、全名不截断，发车时
# 间贴出发站下（到达时间 InfoParse 没解析——
# 整段不排、不编造），完整日期（带星期）与检
# 票口单独一行，座位 + 删除收底部行。字段全
# 部反解自卡面 title/sub/extra，有才排；解不
# 出区间的票退回原紧凑行。机票/快递/账单不动。
# ② 火车票按 2 行计（wei：「就算两行吧」）：
# pagerTwoItemHeight 改行权累计——普通条目 1
# 行、票面条目/票组（Integer(2) 标记）2 行，
# 累计到 2 为止，票在可视区时独占。
# ③ 多票横滑（wei：「如果有2张及以上的票，就
# 一样左右滑吧」）：行程页内火车票抽组置顶，
# ≥2 张组内横滑（一票一屏 + 组内小点，机制照
# LightPagerView，停留页 lightTicketPageIdx
# 本次开面板期间不抢回）；1 张独占（组高=一
# 张票高）。取件码/机票等其余条目排票组下方、
# 纵向原口径不变；外层分页器结构不动。
# ④ 空态缩卡（wei：「没有东西的话，这里就缩
# 到摘要卡吧」）：分页摆法下一页都没有时分页
# 区整段不渲染（buildLightTodayZone 返回
# null，清闲版填充下线），分隔线只在今日一句
# 或分页区存在时才挂——今日卡缩到头部+今日一
# 句为止，没一句就只剩头部。旧摆法不动。
# 「删除」抽 buildInfoDeleteView 共用（紧凑行
# 与票面同口径）。v747 的全部清除行修复与
# Light panel kids 诊断日志保留不动。
# 未 commit/push。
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
OUT=$HOME/workspace/flymebobo-2.5.2-v748-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb748-classes /tmp/bb748-dex && mkdir -p /tmp/bb748-classes /tmp/bb748-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb748-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb748-classes && $JDK/bin/jar --create --file /tmp/bb748-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb748-dex /tmp/bb748-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb748-apktool && cp -r $APKTOOL_DIR /tmp/bb748-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 748/' /tmp/bb748-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb748-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb748-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb748-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb748-base.apk")
zo = zipfile.ZipFile("/tmp/bb748-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb748-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb748-unsigned.apk /tmp/bb748-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb748-signed.apk /tmp/bb748-aligned.apk
$BT/apksigner verify --verbose /tmp/bb748-signed.apk
cp /tmp/bb748-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
