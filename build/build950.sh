#!/bin/bash
# v950 / 2.5.6（只出测试包、不上线）：基线=
# v949 工作树（内容=v949 全部 + 本条）。修微信
# 发消息两单失败（wei 真机定案：75 工具目录里
# 根本没有 wechat_send_message 叶子工具，模型
# 在翻译段编造该名并套进 invoke_tool 直调、被
# 元工具冷调回绝；另一单同指令落本地匹配不
# 到）。两处：①元工具禁直调——dispatchModel-
# Translate 验真加 isDispatchMetaTool 排除名单
# （invoke_tool/search_tool/read_tool_result/
# skill_runtime），invoke_tool 套目录内真实叶
# 子工具时拆壳改直调该叶子、套编造名整条丢
# 弃；翻译提示词同步写明只许选叶子工具、禁止
# invoke_tool 代理、禁止猜目录外工具名。②分
# 诊归属修正——DISPATCH_CLASSIFY_PROMPT 补：
# 微信/QQ 里发消息、回消息归 ui，发短信/打电
# 话仍归 ai；本地分类器 localClassifyDispatch
# 开头加规则：含微信/QQ 且有发消息意图（消
# 息+发/回/告诉/说）→ ui，排在领地词扫描之
# 前。其余不动。不 commit/push。其下为 v949
# 沿革说明——
# v949 / 2.5.6（只出测试包、不上线）：基线=
# v948 工作树（内容=v948 全部 + 本条）。两件
# 事：①纯聊天改模块自己回复（wei 定：「纯聊
# 天也别调用他的，我们自己回复」）——chat 形
# 态废除剪贴板递送 Aicy（DispatchActivity 的
# dispatchAi 整段删除，不再打开 Aicy/复制指
# 令）；NS 侧落 chat 时用现有通道（借道->Key
# 既有口径）以聊天方式生成一句回复
# （dispatchChatReply），正文随分诊回复
# extra chatReply 带回 App：落已完成、全文
# 记进任务（行上可长按复制、归属标 [模
# 型]）；两腿全败如实落失败「回复失败」，不
# 回退剪贴板。②补 v948 没赶上的修复：本地
# 匹配未命中且形态为 chat 时，先过一遍模型
# 翻译找工具（dispatchTranslateUnpack 第二
# 处调用），模型回 none/全败后才按形态落
# chat/nomatch；dispatchToolMissState 把通
# 知/消息/短信钉死 nomatch 作双保险（「看一
# 下最近的通知」应找到读通知工具直调）。其
# 余（语音、分诊、待选、组装、回执）不动。
# 不 commit/push。其下为 v948 沿革说明——
# v948：基线 v947 工作树（内容=v947 全部 +
# 本条）。派活
# 加语音输入（wei 期待已久的语音版，后面做语
# 音是他早就定的期）：只动 DispatchActivity
# 输入区与清单权限——输入卡按钮行在「派活」
# 旁加麦克风按钮（MicView 矢量自绘字形：话筒
# 胶囊+托弧+立杆+底座，与页面圆角软按钮同风
# 格，聆听中变红）；点麦克风缺 RECORD_AUDIO
# 先运行时申请（清单已加该权限）；系统
# SpeechRecognizer（FREE_FORM、zh-CN、开
# partial）识别，partial 实时填输入框，再点
# 一次可停；onResults 拿最终文本后自动触发
# 派活（与点「派活」同一条 startClassify 流
# 转），原文照常入任务账；识别不可用/出错如
# 实 Toast，已识别文本留输入框可改可手动派
# 活。其余流转（分诊、AI 分析、待选、队列、
# 回执）一律不碰。不 commit/push。其下为
# v947 沿革说明——
# v947：wei
# 最终定版（原话：「先把命令交给 ai 分析，
# 然后下达；ai 分析不出来就交还给用户——这
# 才是最终效果」）：选应用/翻译两段提示词的
# 候选口径收紧并写明——能拿主意就必须拿主
# 意，能判断出最合适的一个（给了标准、表示
# 随便、或常理明显最优）就只回单个直接执
# 行；只有确实分析不出来、真分不出高下时才
# 回多候选交还用户待选，多候选是「分析不出
# 来」的出口、不是默认形态。其余不变。其下
# 为 v946/v945 沿革说明——
# v946：基线 v945 工作树（内容=v945+本条）。真机
# 案例追加：用户给了挑选标准（「哪个便宜下
# 那个」）仍落待选——NS 侧选应用/翻译两段提
# 示词与「表示随便只回单个」并列再扩一条：
# 给出挑选标准（更便宜/更快/评分高/最近等）
# 时也只回最符合标准的一个候选；组装段要求
# 把标准写进给机器人的任务文本、让标准在应
# 用内执行。其下为 v945 原说明——
# 去掉 v944 的本地「随意」词表
# （wei 指出：那又是本地识别，与「两边都过
# AI」定版相拧）。DispatchActivity 删除
# CASUAL_WORDS/casualFirstCandidate 与两个
# 候选分流点的本地触发；「用户是否不在乎」
# 改由模型在产出候选的那次调用里自判——NS
# 侧 dispatchModelTranslate 与
# dispatchModelPickApp 两段提示词各加口
# 径：用户明确表示随便/都行/无所谓时只回
# 最合适的一个候选并标 userCasual=true，
# 没表示才可回多个。候选数=1 自动走、≥2
# 待选的既有分流不变；userCasual 随分诊回
# 复（extra→pending→任务 autoPick 字段）
# 带回，仅在单候选自动执行时出注记行「已
# 自动选了 X」。其余一律不动。不
# commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v950-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb950-classes /tmp/bb950-dex /tmp/bb950-stubs /tmp/bb950-driver-classes /tmp/bb950-driver-dex && mkdir -p /tmp/bb950-classes /tmp/bb950-dex /tmp/bb950-stubs /tmp/bb950-driver-classes /tmp/bb950-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb950-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb950-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb950-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb950-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb950-driver-classes && $JDK/bin/jar --create --file /tmp/bb950-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb950-driver-dex /tmp/bb950-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb950-classes && $JDK/bin/jar --create --file /tmp/bb950-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb950-dex /tmp/bb950-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb950-apktool && cp -r $APKTOOL_DIR /tmp/bb950-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 950/' /tmp/bb950-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb950-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb950-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb950-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb950-base.apk")
zo = zipfile.ZipFile("/tmp/bb950-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb950-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb950-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb950-unsigned.apk /tmp/bb950-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb950-signed.apk /tmp/bb950-aligned.apk
$BT/apksigner verify --verbose /tmp/bb950-signed.apk
cp /tmp/bb950-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
