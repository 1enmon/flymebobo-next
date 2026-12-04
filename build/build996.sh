# v996 / 2.5.6（只出测试包、不上线）：基线=v995。
# 本版只修语音直连腿的 token 衔接（v995 真机
# 日志 BubbleNotify_1_00oz.log 实锤三处接线错）：
# 1) 两枚证分总线：Aicy 里多个 BizTokenProvider
#    实例按配置分总线（llm-router/agentos/
#    llm_token 与 mcp-gw/SuperAicy/mcp_token、
#    voice_mcp_token），v995 不分全抄（len=48 与
#    len=289 交替推）。AicyTts 改按实例自带
#    BizTokenConfig（形状定位+内容分类）只收
#    mcp-gw 总线的证，推送日志带 src 方法名 +
#    bus + key；配置锚点落空退回全抄并打日志。
# 2) 吞证点：SystemUI 接收器原只在 deliverDirect
#    懒注册（02:13 两推无人收）→ 改 speak/试听入
#    口提前注册；Aicy 侧去重 + lastPushed 新鲜短
#    路把 SystemUI 重启后的现要应答吞了 → 现要
#    路径一律强推、只认网关缓存；主动驱动只许
#    已证明的读缓存方法（堵 v995 盲驱动可能误清
#    clearCache 的隐患）。
# 3) 拉黑规则：证持有/新鲜/拉黑收进纯状态机
#    BizTokenState——没证不拉黑、新证到立即解
#    黑、只有真请求失败（新鲜证 401 两连/网络
#    错）才拉黑 10 分钟；过期证不存、毫秒 exp
#    归一化；401 两连日志与没证明确分开（下一
#    层若败即可判证种/头名）。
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
OUT=$HOME/workspace/flymebobo-2.5.6-v996-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb996-classes /tmp/bb996-dex /tmp/bb996-stubs /tmp/bb996-driver-classes /tmp/bb996-driver-dex && mkdir -p /tmp/bb996-classes /tmp/bb996-dex /tmp/bb996-stubs /tmp/bb996-driver-classes /tmp/bb996-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb996-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb996-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb996-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb996-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb996-driver-classes && $JDK/bin/jar --create --file /tmp/bb996-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb996-driver-dex /tmp/bb996-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb996-classes && $JDK/bin/jar --create --file /tmp/bb996-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb996-dex /tmp/bb996-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb996-apktool && cp -r $APKTOOL_DIR /tmp/bb996-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 996/' /tmp/bb996-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb996-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb996-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb996-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb996-base.apk")
zo = zipfile.ZipFile("/tmp/bb996-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb996-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb996-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb996-unsigned.apk /tmp/bb996-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb996-signed.apk /tmp/bb996-aligned.apk
$BT/apksigner verify --verbose /tmp/bb996-signed.apk
cp /tmp/bb996-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
