# v999 / 2.5.6（只出测试包、不上线）：基线=v998。
# 本版两件事：
# 1) 语音直连最后一公里（v998 真机实锤：证种
#    过滤已生效、401 消失，网关回 200 却零音
#    频——Voice direct no-audio lastCode=
#    20000000 lastMsg=OK）。回 Aicy 13.0.87
#    classes3.dex 把 DoubaoTtsApiClient$
#    synthesize$1 的 invokeSuspend 强行反编译
#    （--show-bad-code）+ 关键段字节码复核，
#    逐项实锤：
#    - 响应协议推翻 v995 的误读：SSE 信封是
#      {code,message,data}，**音频在 code==0
#      事件的 data 字段里、data 的字符串内容
#      本身就是 base64**，根本没有 base64Audio
#      键（那是状态机局部变量名）。旧解析器满
#      流找 base64Audio 永远扑空——哪怕网关发
#      了音频也全扔了。改：code>0 只记账（2000
#      0000=OK 信封、其余=会话事件，客户端同
#      口径），code==0/无 code 才取 data 解码；
#      data 须为字符串（JsonNull/对象不取）。
#    - 请求体：user={"uid":"agentos"} 实锤无
#      误；speech_rate 推翻 v995 推定值 0——
#      audio_params writer（callagent.data.r
#      模式 24）是线性映射 (speed-1)*80+20
#      （speed<1 时 *140+20）clamp[-50,100]，
#      默认 speed=1.0 → **20**，已改齐。
#      post_process.pitch=0 复核无误（pitch
#      1.0 → rint((p-1)/0.2)*4 clamp ±4 = 0）。
#    - 请求头 ID 形状对齐：X-Api-Request-Id
#      ="agentos-tts-<0..9999>-<毫秒>"、
#      X-Request-ID=UUID 去横线、Content-Type
#      =application/json（此前两枚整 UUID 带
#      横线、CT 带 charset 后缀）。
#    - 音色微微保留：全 APK 只有 vv/云舟两枚
#      bigtts ID，vv 的引用在通话翻译线（同栈
#      TtsConfig.speaker 的远端配置默认值），
#      无任何「网关拒收 vv/需另填模型参数」的
#      证据——无证据不换（wei 口径）。
#    - 新增诊断：直连解析攒响应流开头 300 字
#      原文（Result.rawHead），VoiceAnnouncer
#      在 no-audio / fail 两条日志尾附 raw=，
#      下次真机一眼看清网关回话。
#    - JVM harness 14/14（body 形状 + 六组样
#      本流回放：双音频事件+OK 信封、纯 OK 信
#      封、data=null、无 code 字段、data 为对
#      象（旧误读形状）拒绝、会话事件穿插）。
# 2) sceneHideDot 隐藏改视觉隐藏（wei 定：
#    隐藏时不要撤掉手势屏蔽）：v998 的隐藏走
#    hideLightDot 整窗撤下，v712 登记在灯窗
#    口根视图上的系统手势豁免区跟着没了。改：
#    新增 hideLightDotVisualOnly/restore-
#    LightDotVisual——窗口本体保持挂载（挂载
#    态/豁免登记/根触摸拦截/触摸捕捉层全不
#    动），只把本体（签+药丸）/角标/歌词浮窗
#    置 INVISIBLE（不用 GONE，布局尺寸不缩、
#    豁免矩形不缩水）、光晕照旧灭；藏前角标/
#    歌词浮窗可见性存档、恢复时原样还原，
#    refresh 重显路径统一过 restore 点、
#    updateLightBadge 与 syncLyricPillFloat
#    加视觉隐藏守卫防中途被点亮。进场/开关
#    开打点改「Light dot visual hide (...)」
#    与整窗移除区分。栈空总闸/壳让位/息屏等
#    其他路径的整窗 hideLightDot 一字不动；
#    v998 的场景脱钩、消息门、横屏总闸、证
#    种过滤、微微音色全部保留不回退。
# ---- 以下沿革为 v998 脚本头 ----
# v998 / 2.5.6（只出测试包、不上线）：基线=v997。
# 本版重做场景与小签的关系（wei 定版原则：「场
# 景模式只管消息突破，没有设置突破的就在后面
# 排队」）——场景只管消息：进场景后设了突破的
# 应用照常弹、没设的排队、出场景补发；除此之
# 外场景这套不许碰任何窗口显隐。v997 的
# sceneMode 总闸形状（开关管藏不藏签）方向错
# 了，本版彻底脱钩：
# 1) onSceneChanged 进场：不再 hideLightDot /
#    不置标记 / 不撤呼出带 / 不灭音乐 LED；出
#    场：对应恢复动作（LED 恢复、标记清理）一
#    并退役。保留：sceneSuppressed 状态跟踪
#    （消息门 + aiFlashSceneFollow 在用）、出场
#    flushSuppressedQueue 补发、进出场动画
#    （本就 sceneMode 门控）、摘要/心语跟随场景
#    的收/续（aiFlashSceneFollow 自己的开关）、
#    进出场 applyLightDotPosLive 落位（只落位
#    不显隐）。LED 两处亮起门（setMusicLed /
#    onMusicProgress）的场景拦截同属显隐干预，
#    一并退役（场景中放音乐 LED 照常亮）。
# 2) lightSceneHidden 字段、refreshLightDot /
#    syncLightGlow / showLightSwipeZone 的相关
#    守卫、v997 的 sceneMode 防御、
#    BubbleWindow.onSceneModeChanged 与
#    XposedEntry 的 sceneMode 分发分支，全部清
#    理干净，无死代码残留。
# 3) 消息门（sceneMode && isSuppressed() &&
#    !excepted → enqueueSuppressed / 突破放
#    行）一字不动——这是场景模式的全部职责。
# 4) 新增独立开关「场景中隐藏呼吸灯」
#    （sceneHideDot，默认关，wei 定）：挂场景设
#    置卡、紧贴场景模式行下方；FeatureFlags 加
#    字段/加载/set 分发，落盘走 f. 前缀通用通
#    道。语义：开 → 进场景藏呼吸灯（新标记
#    lightSceneDotOff：进场置位+hideLightDot
#    整窗撤下，小签/细条本体连光晕一起收——
#    细条也藏是本开关开时的新行为；refresh /
#    syncLightGlow 加同标记守卫防中途回来），
#    出场景清标记走 refresh 按现行规则恢复；
#    开关翻动经 XposedEntry 分发当场生效（关时
#    正藏着→恢复，开时正在场景中→藏下）。关
#    （默认）→ 场景对呼吸灯零干预。呼出带、音
#    乐 LED 不归这个开关。
# 5) v997 其余三件原样保留、不许回退：横屏栈
#    空总闸（lightGateEmpty / land gate hide）、
#    TTS 证种过滤七字段形状、默认音色微微
#    （zh_female_vv_uranus_bigtts）。
# ---- 以下沿革为 v997 脚本头 ----
# 本版两件事：
# 1) 场景模式总闸（wei 真机实锤：关了场景模式，
#    小签进游戏/视频照样被场景守卫藏掉＝「异常消
#    失」）：此前 ImmersiveSceneGuard 的隐藏动作
#    （hideMusicLed / hideLightSwipeZone / 小签
#    lightSceneHidden+hideLightDot）全不看
#    FeatureFlags.sceneMode，只有到达排队与进出
#    场动画受开关管。改：onSceneChanged 的隐藏/
#    恢复动作以 sceneMode 为总闸（关→进场不藏、
#    出场无可恢复）；sceneSuppressed 仍照常跟踪
#    （摘要/心语跟随场景是 aiFlashSceneFollow 自
#    己的开关，不归 sceneMode，勿误伤）；藏着时
#    关掉开关（FEATURE_TOGGLE 分发新增 sceneMode
#    分支 → BubbleWindow.onSceneModeChanged）立
#    即按出场口径恢复；refreshLightDot /
#    syncLightGlow / showLightSwipeZone 的
#    lightSceneHidden 守卫加 sceneMode 防御（关
#    时标记无效、refresh 顺带清标）；两处音乐
#    LED 亮起门同口径。场景模式开着时行为一字
#    不变（v783 口径）。
# 2) 语音直连 401 钉层：鉴权头名已字节码实锤
#    排除——BizAuthPlugin 的 HttpSend 拦截器
#    lambda（BizAuthPluginKt$BizAuthPlugin$2$2，
#    classes3.dex 定点反汇编）在目标 origin 校验
#    后以 "Bearer "+token 按 "Authorization" 头
#    append，与 AicyDirectTts 现发法逐字一致，
#    不需要候选头轮试。真凶是证种过滤从未生效：
#    v996 的 config 锚点按「恰五字段」验
#    BizTokenConfig，而真类 auth.i 是七字段
#    （String×3+long+enum+派生 String+Url），真
#    机恒 MISS → 全抄 → 用了 llm 总线的 len=48
#    证敲语音网关。改：isConfigShape 放宽为核心
#    字段计数（String≥3+long 恰 1+enum≥1，派生
#    字段不限）；classifyConfigStrings 对派生交
#    换 URL（同为 http 开头）取最短者为 baseUrl；
#    401 日志分层改口径（头已实锤、嫌疑只剩证
#    种），推送日志将带真实 bus/key 供终判。
# 3) 横屏小签假常亮（wei 实测：小签形态 + 场景
#    关 + 常亮关，竖屏栈空自动收、一进横屏栈空
#    也不藏）：旋转路径（广播 config×3 / 组件回
#    调 / 场景进出）只落位、从不重判显隐，横屏
#    期间又鲜有事件顺路 refresh——栈空总闸在横
#    屏没有稳定执行点。改：总闸输入抽成
#    lightGateEmpty() 横竖共用一份判定；
#    refreshLightDot 总闸横屏命中打点（Light dot
#    gate hide (landscape, stack empty)）；
#    applyLightDotPosLive 横屏落位后补跑总闸
#    （窗口挂着 + 判空 + 无药丸正主在闪 → 藏签
#    + 打点 Light dot land gate hide，呼出带走
#    showLightSwipeZone 自守卫）。横屏落位规则
#    （贴左、离顶）不动，重显仍归 refresh。
# 4) 语音直连默认音色改「微微」（wei 定）：ID
#    实锤自 Aicy 13.0.87 自家音色表（callagent
#    x0：("zh_female_vv_uranus_bigtts", "微微女
#    声")，且为通话翻译默认发音人），
#    AicyDirectTts.SPEAKER 由云舟男声换成它。
# ---- 以下沿革为 v995 脚本头 ----
# v995 / 2.5.6（只出测试包、不上线）：基线=v994。
# 本版合并两件已实锤的事：
# 1) ROBOT-TOOL 注册：v994 真机实锤注册表是只读
#    包装（put 抛 UnsupportedOperationException
#    "read-only collection"），且每 2.5s 重试刷
#    屏。改：put 撞 UOE → 反射解包后备 Map（沿
#    「值是 Map 的实例字段」BFS + 探针试写验证）
#    再 put、回读仍走宿主视图三件套；解包也失败
#    → FAILED 一次 + 60s 退避，poll 跳过不再刷
#    屏；摘除（门关）同走解包路线。
# 2) 语音播报借道腿换混合直连（依据 aicy-tts-
#    直连接口调研.md）：旧播放借道腿（驱动 Aicy
#    的 TtsPlaybackManager.enqueue）已证死、整
#    体删除。AicyTts 改为只钩 BizTokenProvider
#    抄 BizToken（形状锚点三级：构造/挂起方法后
#    置/TOKEN_REQ 时 CallDriver 主动驱动）经广
#    播递 SystemUI；VoiceAnnouncer 直连腿改走新
#    类 AicyDirectTts：带 token 直发网关 SSE 合
#    成接口（请求体逐字复刻 DoubaoTtsApiClient
#    定点反编译形状）、逐块解 base64 PCM、自有
#    AudioTrack 播放（自管音频焦点）；401 换新
#    token 重试一次；失败链不变（回退系统 TTS、
#    已播部分不回退防双声）；试听走同一新腿。
# ---- 以下沿革为 v994 脚本头 ----
# v994 / 2.5.6（只出测试包、不上线）：基线=v993。
# 本版只修语音播报（v991）的三件事：
# 1) 借道腿广播包名双向纠正（恒断实锤）：ASK 此前
#    发往 com.chenan.flymebobo、接收器却在 Aicy 进
#    程 → 永远无回包；REPLY 同理发错（接收器在
#    SystemUI）。改按接收方进程包名显式投递。
# 2) VoiceAnnouncer 日志双通道：本类只在 SystemUI
#    跑、其 FileLog 在 wei 机器上落不进导出文件，
#    改 FileLog + ACTION_AICY_LOG 中继（NS 落盘）；
#    总开关/范围关的静默出口补一次性门日志。
# 3) 设置页语音组加「试听」行：广播 VOICE_TEST →
#    SystemUI 侧 speakTest 用当前通道念固定测试
#    句，全程 Voice test 打头落日志（含 via/结果）。
# ---- 以下沿革为 v993 脚本头 ----
# v993 / 2.5.6（只出测试包、不上线）：基线=v992
# （Aicy 13.0.87 锚点修复）。本版只修一处：ROBOT-
# TOOL 注册最后一环——v992 真机复盘三叠断点
# （tool.U 本名被 ToolArguments 参数记录类占
# 位、克隆腿永卡等待；接口包外漂移使值形状解
# 析落空；无第二腿无总超时）。改判：参数记录形
# 拒绝本名 + 接口方法面形状兜底解析；直造直插
# 第二腿（按形状造实现类实例 + 身份钩绑定 +
# 回读自检）；registered 改 put 后回读验证才
# 打；等待态 10 分钟总超时 + 轮询降频。
# ---- 以下沿革为 v992 脚本头（TTS） ----
# v992 / 2.5.6（只出测试包、不上线）：基线=v990
# （下载链 P1–P5 已交付）。本版主体 = 语音播报
# （TTS，wei 定版）：新类 VoiceAnnouncer
# （SystemUI 侧播报中枢：总开关/节点范围/锁屏门/
# 验证码红线/同文去重 + 借道优先、失败回退系统
# TextToSpeech 双腿）与 AicyTts（Aicy 主进程借道
# 腿：形状锚点定位 TtsPlaybackManager.enqueue、
# 截获真实例与真配置、CallDriver 驱动挂起调用）。
# BubbleWindow 七节点在事件入口接入（到达/消息提
# 醒/摘要/心语/主动提醒/早报/下载完成），设置组
# 挂「早报与消息提醒」卡（总开关默认关 + 借道/
# 锁屏 + 范围七档，FeatureFlags 十键）。
# ---- 以下沿革见 build989.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v999-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb999-classes /tmp/bb999-dex /tmp/bb999-stubs /tmp/bb999-driver-classes /tmp/bb999-driver-dex && mkdir -p /tmp/bb999-classes /tmp/bb999-dex /tmp/bb999-stubs /tmp/bb999-driver-classes /tmp/bb999-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb999-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb999-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb999-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb999-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb999-driver-classes && $JDK/bin/jar --create --file /tmp/bb999-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb999-driver-dex /tmp/bb999-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb999-classes && $JDK/bin/jar --create --file /tmp/bb999-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb999-dex /tmp/bb999-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb999-apktool && cp -r $APKTOOL_DIR /tmp/bb999-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 999/' /tmp/bb999-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb999-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb999-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb999-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb999-base.apk")
zo = zipfile.ZipFile("/tmp/bb999-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb999-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb999-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb999-unsigned.apk /tmp/bb999-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb999-signed.apk /tmp/bb999-aligned.apk
$BT/apksigner verify --verbose /tmp/bb999-signed.apk
cp /tmp/bb999-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
