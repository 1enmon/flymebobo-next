#!/bin/bash
# v910: 记忆本页与提示词页按已批准预览重设计（wei
# 2026-12-02 00:31 准，预览 ji-yi-ben-yu-ti-shi-ci-
# ye-mian-zhong-xin-she-ji-yu-lan 最终版）。只动
# MemoryActivity 与 PromptSettingsActivity 两页的版
# 式与交互，数据与功能口径不变：
# 1) MemoryActivity：页头（标题 + 「已开启/已关闭 ·
#    共 N 条」状态 + 记忆本总开关本体——同一
#    flymebobo_features/aiMemory 键，拨动口径与设置
#    页一字对齐：commit 落盘 + SettingsStore.saveAll
#    + FEATURE_TOGGLE 广播 + 拨开按 v909 口径申请日
#    历权限 9091；关时页头以下整页变灰不可点，Ai 卡
#    v873 全灰先例）；「教它记一句」浅青卡（#E6F5F2，
#    输入框 + 「记住」+ 五分类 chips 选组写入——旧版
#    写死 habits 组，改走选定组，条目格式 {text,
#    since} 不变，写完刷新并自动展开该组）；「它从哪
#    学」来源卡（六行，状态读真实情况：通知流水恒已
#    接入；应用使用情况走 UsageFacts.factsTextFor(昨
#    日）验真；日历看 READ_CALENDAR 授权、未授权整
#    行可点申请；音乐/信息卡看 filesDir 下 music_
#    plays.txt/info_facts.txt 是否存在；位置看
#    flymebobo_places 的 placeNow/homeText，未授粗
#    定位权限显示未授权、整行可点申请 6351——旧版页
#    底定位授权入口并入此行）；五组各一张可折叠白卡
#    （组名用短名：还没了结的事/人物/习惯/位置/日
#    常，存储与提示词仍用 AiMemory.LABELS；默认展开
#    第一组，条目删除逻辑照旧、删除钮改灰字）；页底
#    「清空记忆本」红字钮（确认与清空逻辑照旧，仅有
#    条目时出现，与旧版一致）。
# 2) PromptSettingsActivity：页头小字改「点开一条
#    编辑；留空则用默认词」；条目收成目录行（名称 +
#    首句预览灰字一行截断 + 默认灰标/已改青绿标 +
#    箭头），分「对你说话的」（摘要/早报/昨日回顾/每
#    周回顾/主动提醒/今日心语）与「埋头干活的」（待
#    办提取/语义打标/记忆本更新/信息核对/手动识别/
#    歌词）两组白卡；点开就地展开编辑区（原 EditText
#    与字数计数原样搬入 + 恢复默认灰字钮 + 保存青绿
#    钮），同时只开一条，编辑器常驻、收起只改可见
#    性，未保存草稿不丢。保存/恢复口径：键、默认词
#    常量、trim 后落盘不变；因全局保存钮随版式取
#    消，「保存」改逐条只写本条键（apply 后刷新本行
#    并收起），「恢复默认」仍只清编辑框（点保存才落
#    盘），「全部恢复默认」改确认后即时清全部键并刷
#    新（旧版靠全局保存落盘，新版无此钮只能即时）。
#    显示名微调：收纳摘要→摘要、每日早报→早报、记
#    忆本→记忆本更新、歌词默写→歌词（键与默认值不
#    动）。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v910-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb910-classes /tmp/bb910-dex /tmp/bb910-stubs && mkdir -p /tmp/bb910-classes /tmp/bb910-dex /tmp/bb910-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb910-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb910-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb910-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb910-classes && $JDK/bin/jar --create --file /tmp/bb910-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb910-dex /tmp/bb910-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb910-apktool && cp -r $APKTOOL_DIR /tmp/bb910-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 910/' /tmp/bb910-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb910-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb910-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb910-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb910-base.apk")
zo = zipfile.ZipFile("/tmp/bb910-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb910-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb910-unsigned.apk /tmp/bb910-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb910-signed.apk /tmp/bb910-aligned.apk
$BT/apksigner verify --verbose /tmp/bb910-signed.apk
cp /tmp/bb910-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
