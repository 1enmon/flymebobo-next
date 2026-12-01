#!/bin/bash
# v909: 记忆本全套增强（wei 2026-12-02 批准，预览
# ji-yi-ben-yu-ti-shi-ci-ye-mian-zhong-xin-she-ji-yu-lan）
# ——本包只做数据管线 + 默认值 + 风险告知，两页 UI 重
# 设计留 v910：
# 1) 第五组「人物」：AiMemory KEYS/LABELS 在 pending
#    后加 people/记住的人（老文件缺键 load() 补空数组
#    容错）；MEMORY_DEFAULT 加 people 规则（从消息类通
#    知发送者与频率归纳「名字 · 一句来由」，只记反复
#    出现的、不许编关系，每组上限仍 8）；prep 的 JSON
#    骨架同步加 people，防整本重写时被清。MemoryActi-
#    vity 版式不动，只多渲染一组（addSection 同口径）。
# 2) 新数据源（全本机采集、只以文字进 prep 补充事实）：
#    ① 应用使用情况——UsageFacts 在 SystemUI 进程以特
#    权身份查 UsageStatsManager 昨日聚合（时长 Top5/
#    深夜应用/活动时段），写 /sdcard/flymebobo/usage_
#    facts.txt，NS prep 按日期验真读取；不让 App 申请
#    使用情况权限，异常静默 fail-open。② 日历——
#    MemoryFacts.calendarFacts 在 prep 时读 Instances
#    （昨天→未来 7 天，周期标注每周/每天等）；manifest
#    加 READ_CALENDAR，记忆本开关拨开且缺权限时设置页
#    申请一次（9091），读不到跳过。③ 音乐——NS
#    refreshLyricFromActive 解出曲目处 MemoryFacts.
#    notePlayed 按日去重落 music_plays.txt，prep 汇总
#    常听歌手/歌曲（近 7 天、各 Top3、≥2 次）。④ 信
#    息卡沉淀 + 落地即记——BubbleWindow 三处落卡点
#    （landLocalInfoCard/AI 组卡/OCR 落卡）广播
#    ACTION_INFO_LANDED，NS handleInfoLanded 在 AI 总
#    开关 + 记忆本都开时：事实原文沉淀 info_facts.txt
#    （归一去重、200 行滚动），新落待取快递/将到行程
#    当下经 mergeTodos 并进 pending（归一去重 + 40 字
#    截断 + 8 条上限，与次日 prep 整本重写不重复）。
#    四路事实由 MemoryFacts.extraFacts 拼成「补充事实
#    （本机统计）」一段，与 placeFacts 并列进记忆更新/
#    昨日回顾/每周回顾/早报四处提示词。位置采样不动。
# 3) 记忆本默认开启：核查现行代码三处读点（MainActi-
#    vity.defaultFor / MorningReceiver 两处 getBoolean）
#    自 v845 起默认已为 true，本包不改、只确认。
# 4) 风险告知：showAiRiskDialog 正文末尾（Aicy 变体
#    替换之后）追加 wei 准稿一段，一字未改；正文里旧
#    「免费档」措辞按令不动。
# 5) 追加（wei 同日定）：今日心语也读记忆本——
#    handleTodayLinePrep 素材段加「你的记忆本」一段
#    （promptText 全文；记忆本关或为空不带），强制关
#    快速思考等原有规矩不动。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v909-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb909-classes /tmp/bb909-dex /tmp/bb909-stubs && mkdir -p /tmp/bb909-classes /tmp/bb909-dex /tmp/bb909-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb909-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb909-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb909-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb909-classes && $JDK/bin/jar --create --file /tmp/bb909-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb909-dex /tmp/bb909-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb909-apktool && cp -r $APKTOOL_DIR /tmp/bb909-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 909/' /tmp/bb909-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb909-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb909-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb909-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb909-base.apk")
zo = zipfile.ZipFile("/tmp/bb909-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb909-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb909-unsigned.apk /tmp/bb909-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb909-signed.apk /tmp/bb909-aligned.apk
$BT/apksigner verify --verbose /tmp/bb909-signed.apk
cp /tmp/bb909-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
