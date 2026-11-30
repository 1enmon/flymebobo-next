#!/bin/bash
# v789: 只改一件事（wei 05:31/05:32/05:33 三连
# 纠正）：识屏菜单「解释」换成的「识别」不再
# 把点击当整屏识别开关——用户长按时已经选中
# 了一段文字，要认的是选中文字本身，且这条
# 链不需要 OCR。侦察原 explain 处理方式
# （Aicy 13.0.82 jadx+dex 双证）：菜单回调
# （K0.a / h）的 onActionItemClicked 只把
# itemId 转发给控件菜单监听 wd.b.q(I)；AiBar
# 侧分发实现 com.meizu.ai.picker.t.q(I) 的
# explain 分支调控件公开 getter
# getSelectedText() 取选中文字（两控件该
# getter 都只拼当前选中的行/段）、另调
# getAllText() 取全文作上下文，再 F3.l(选中,
# 全文, 回调) 交 Aicy 自己的 AI 出解释。
# 本版复用同一个取字点：AiBarButtonHook 点
# 击截获时从回调持有的控件本体（K0.a 字段
# b = TextSlideSelectorView / h 字段 a =
# TextLongPressSelectorView）反射调
# getSelectedText()，下游换成手动识别管
# 线：广播 NotificationService
# .ACTION_PICK_TEXT → SystemUI
# onPickedText（本地先行落卡、没认出送
# AI、ManualCard 反馈、验证码不外送）。
# 与 OCR 零关系：explain 点击不再调
# startScreenRecognize、不再广播
# TILE_RECOGNIZE、不读 OcrTextCache——
# 旧等字链（onRecognizeTap/sendSession
# Text/tapBusy）与会话标记钩子整段删除；
# 取不到选中文字记 Explain recognize no
# selection 并借空 PICK_TEXT 弹「没拿到
# 文字」，绝不回退整屏。取到记 Explain
# recognize selected len=<n>。改名/图标/
# 基线对齐等 v777-v788 一切不回退。
# 累积 v564-v788。未 commit/push。
# v788: 三件事（wei 定）。① 新开关「跟随场景
# 模式」（AI 卡，摘要/心语行下方，键
# aiFlashSceneFollow，默认开）：开 = 游戏/视频
# 等场景里 AI 摘要与今日心语不在边缘闪，关 =
# 照常闪。门加在 BubbleWindow.maybeFlashLight
# Summary 单点（喂入源只有摘要与心语两个——主
# 动提醒走 nudge 通道、早报走 morning 通道，不
# 受门）；进场时正闪着的药丸由 pauseLight
# SummaryFlashForScene 收下（留文本），出场续
# 闪；日志锚点 Summary flash skipped (scene
# follow)。② 今日心语默认提示词换新稿（wei
# 改定方向：想到什么就说什么，不挑最要紧、不
# 结构化；素材含联网新鲜事），只换
# AiPrompts.TODAY_DEFAULT 常量，自定义过的不
# 动。③ 心语素材放宽 + 两道门：生成前用 Bing
# （zh-CN，AicyChat v0.2 同款 App 侧搜索）搜
# 三方向（今日新闻热点带日期/最近新歌/新上映
# 电影·热播剧），每方向前 3 条、按类别标注、
# 标题去重、共 8 条封顶拼成「最近的新鲜事」
# 段；fail-open（全空记 TodayLine news fail、
# 有数记 TodayLine news n=N），4s 短超时，只
# 跟心语生成同行；两个通道都搜（wei 05:23 拍
# 板，不分系统 AI/自带 Key）；心语这次 AI 调用强制 fast=false
# （aiFastOverride 改正为 FALSE，记 TodayLine
# fast forced off），不受 aiSummaryFast 影响。
# 累积 v564-v787。未 commit/push。
# v787: 三件事（wei 定）。① 改名：「今日一
# 句」改叫「今日心语」（Kai 定名）——只改用
# 户可见文字 4 处字面量（MainActivity 开关
# 标题+行图标字「句→语」/ PromptSettings
# 条目名 / NotificationService 新句通知渠道
# 名+标题），内部键 aiTodayLine/KEY_TODAY、
# 注释、日志不动。② 今日心语的闪 = 摘要闪
# 本身（wei 纠正口径：和摘要一模一样、只是
# 刷新机制不一样）：BubbleWindow.maybeFlash
# TodayLine 摘掉 v738 的 120 秒让行，新心语
# 文本（与旧文不同才触发）直接喂进摘要闪同
# 一通道（lightAiFlashText + maybeFlashLight
# Summary）——呈现/循环到开面板/三档/占位让
# 行全同摘要，单通道后到覆盖、不做双队列；
# 喂入处日志锚点 TodayLine flash via summary
# channel。③ 刷新纯随机（wei 定）：删
# MainActivity 的 v770 间隔 chips 整行（三
# 个方法+字段一并删，搜索索引无指向条目）；
# FeatureFlags.parseAiTodayLineRefresh 单点
# 恒回 0（全工程唯一解析点，存量固定档残值
# 越过）；MorningReceiver 随机区间 25–100
# 改 1–200 分钟（日志 mode=random 照旧打实
# 际分钟数）；深夜 0–6 顺延、新摘要跟刷、
# aiTodayLine 开关本体不动。累积 v564-v786。
# 未 commit/push。
# v786: 两件事（wei 定）。① 去「边缘滑动
# 呼出」开关、呼出带改常开：今日卡常驻面
# 板，没通知时也有理由开面板，呼出能力不
# 该被开关挡着——MainActivity 开关行删除
# （搜索索引无指向此行的条目，无需清）；
# BubbleWindow.showLightSwipeZone 摘掉
# lightSummonSwipe 守卫（其余守卫含 v783
# 场景让位全保留）；FeatureFlags 该键三处
# 恒真（字段/加载/广播切换），防旧 prefs
# false 残值与备份恢复翻回。② 纯文案：功
# 能名「安静规则」改叫「静默规则」——只改
# 用户可见文字共 12 处（主页分区标题/卡标
# 题/QuietRulesActivity 页标题/搜索索引 8
# 条路径+临时静默关键词/搜索框 hint 示例
# 词），内部 quiet 键名、类名、代码注释、
# 日志一律不动。累积 v564-v785。
# 未 commit/push。
# v785: 纯文案变更（wei 04:58 对着设置页截图定）：
# 全 App 用户可见文案里的「小签」全部改成
# 「呼吸灯」——只动 MainActivity 字符串字面量
# 共 11 处（模式卡简介/轻气泡卡内各行副标题/
# 位置标签/早报行/设置搜索索引）；其中轻气泡
# 卡副标题按 wei 04:59 追加定版整句替换为
# 「简洁收纳 · 横划呼吸灯或点药丸打开面板」
# （非字面换词）。代码注释/变量名/日志里的
# 「小签」84 处一律不动。功能与 v784 完全
# 一致（去小签恒真 + 上下位置滑杆原样保留）。
# 累积 v564-v784。未 commit/push。
# v784: wei 拍板去掉小签形态，呼吸灯只留
# 细贴边一种（「小签没有细的好看」+ 小签
# 触摸扩区吃视频亮度手势 TC_MENG 反馈）。
# 单点收口：FeatureFlags.lightSlimDot 恒
# 为 true（字段默认/加载/广播切换三处强制，
# 下游 BubbleWindow 全部读点零改动，小签
# 分支自然走不到，回滚只改这一处）；设置
# 里「细贴边呼吸灯」形态开关整行删除，细
# 条长度滑杆常显、标签改「细条长度」。旧
# 用户位置/颜色/常亮 prefs 照旧生效。
# 追加（wei 04:55）：细边加「上下位置」滑
# 杆（紧挨长度滑杆）——与长按拖动同源：
# 写同一个 prefs 键 lightDotY（签顶占屏高
# 比例 %.3f），档位按拖动同款算法同步，走
# FEATURE_TOGGLE pos/yfrac 通道 SystemUI
# 即时 refreshLightDot；量程 6%–94% 千分
# 刻度，拖动中节流广播实时跟随、松手落盘。
# 横屏不吃此值（v749 钉左上不变）。
# v783 的小签场景隐藏分支因 !lightSlimDot
# 永假自然失效（细边在视频里照旧，符合
# wei「细边不管」），呼出带场景撤除保留。
# 保留不动：v782 识屏三件 + v783 呼出带
# 让位 + 药丸/角标/拖动/常亮/横屏钉位。
# 累积 v564-v783。未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v789-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb789-classes /tmp/bb789-dex && mkdir -p /tmp/bb789-classes /tmp/bb789-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb789-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb789-classes && $JDK/bin/jar --create --file /tmp/bb789-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb789-dex /tmp/bb789-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb789-apktool && cp -r $APKTOOL_DIR /tmp/bb789-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 789/' /tmp/bb789-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb789-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb789-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb789-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb789-base.apk")
zo = zipfile.ZipFile("/tmp/bb789-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb789-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb789-unsigned.apk /tmp/bb789-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb789-signed.apk /tmp/bb789-aligned.apk
$BT/apksigner verify --verbose /tmp/bb789-signed.apk
cp /tmp/bb789-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"

