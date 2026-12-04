# v1015 / 2.5.8 第三条（只出测试包、不上线）：基线=
# v1014 工作树。本版两件（用户反馈，wei 22:31 转达
# + 22:37 追加）：
# 一、手动识别「识别中一直卡着」（用户日志
# BubbleNotify__1__13 v1012 段实锤：选字 19.1s=
# 直连借道腿干等满 15s 才回落 summary 路由 3s 出
# 结果；圈图回包 JSON 残缺——模型漏引号 "time":
# "seat":""——旧解析整包抛错连 reply 一起扔；圈
# 图两腿 25+25 串行能叠 50s）。只动手动识别链
# （NotificationService），摘要/打标等其他借道消
# 费方不碰：
# ① 全链 25s 总闸：manual/ocr/image 三链共用
# MANUAL_TOTAL_BUDGET_MS=25s——每腿等待按剩余
# 额度现算（manualRemainSec），另设看门狗
# armManualDeadline，到点未结算按该链既有失败形
# 状发终局结果（claim 账保证只出一份、迟到回包
# 自动丢弃），忙碌药丸必消、最迟 25s 出失败结
# 果（SystemUI 按 v964 口径落黄色便签）。
# ② 砍串行白等：文字链借道腿 15s->7s
# （MANUAL_TEXT_BORROW_SEC；归因 borrow-
# timeout15s 改 borrow-timeout7s，付费腿维持
# 15s 上限但与剩余额度取小）；圈图借道 ask
# 25s->15s（MANUAL_IMAGE_BORROW_SEC，其 ping/
# 唤醒前导由总闸兜底）、付费腿维持 25s 上限同
# 样与额度取小（超时日志/err 按实际秒数拼）。
# 借道健康时：选字实测 2s 量级回包，总耗时回到
# 5s 量级；最坏被总闸 25s 兜住。
# ③ 残缺 JSON 抢救 salvageAiJson：extractAiJson
# 严格摘取失败后先修一轮——路线 A 截断补全
# （补未闭合引号/按栈补括号），路线 B 按已知平
# 铺字段集逐字段抠取（抠错的字段下游走
# assembleAiCard 对原文验真/码类原文含码门，进
# 不了卡）；带 kind 才收、全程打 salvage 日志，
# 修不好才按原路落 none/aiFail，绝不编造。文
# 字链 parseManualAiReply 与圈图链共用（圈图解
# 析由旧首尾花括号整段截改走 extractAiJson+
# salvage，纯文本回落 reply 的旧行为保留）。
# 二、忙碌药丸「有时候在中间」（同用户日志查
# 实：showManualBusyPill 边缘路径一次都没命中、
# 旧居中回落不打日志）。只动 BubbleWindow
# .showManualBusyPill 回落块：
# ① 回落补日志「Manual busy pill edge miss」逐
# 项布尔：lightMode/dotAdded（refreshLightDot
# 后）/pillCol/pill，一眼定位哪条腿没起来；
# ② lightMode 开着不许居中：按 applyLightDotPos
# 同一套锚点单独开窗贴边（左右恒同边、横屏钉
# 左；纵向跟随开=对呼吸灯竖向居中、关=独立锚
# lightPillY；药丸外缘离屏边 14dp 与列内落位同
# 值；黑/白双模 999 圆角与列内同款），置
# manualBusyEdgeUp 走同路收尾（优先级/闪烁/腿
# 标补挂照旧）；lightMode 关（经典）居中回落保
# 留不动。日志锚点：at edge solo (v1015)。
# 其余一律未动（验证码红线、落卡/便签口径、
# SystemUI 35s 看门狗仍作第二道兜底）。
# ---- 以下沿革见 build1014.sh 脚本头 ----
# ---- 以下沿革见 build1013.sh 脚本头 ----
# v1013 / 2.5.8 首条（只出测试包、不上线）：基线=已提交的
# 2.5.7（v1012，4048d42）。本版一件（wei 2026-12-04 22:05
# 截图 + BubbleNotify_11 日志实锤）：修机器人工具的回话腿。
# 病根：c0 本名在 Aicy 13.0.87 被 ToolSelectionFunnel 顶名
# （首字段 int、无 boolean 字段），RobotTool.resolveC0Class
# 照名直取从不过形状验收 -> 旧三路构造（写死 14 参尾 mask /
# 15 参前 mask / Unsafe）对着冒名类全灭 -> 回 null -> Aicy
# 按工具调用失败处理：重复调用一次（任务派两遍）再念假失败
# 话术「任务机器人这次没能启动」。改动只在 RobotTool：
# ① 结果类解析改形状验收制（isResultClassShape：首字段
# boolean + 次字段 String 的位置形状 + 构造器头验收）：
# 本名只作提示（不过形状打 impostor 自报跳过）、
# noteResultClass 加形状门（防 Object 毒化）、真类靠
# tool 包 dex 形状扫描定（13.0.87 实锤 a0：14 属性，
# {a 布尔, b 正文, c Map 元数据, ...}），候选列逐个试构造；
# ② 构造路线重排：克隆真结果（注册成功后在原生工具执行
# 方法上挂捕获钩，偷第一个真结果对象逐字段照抄换芯）->
# 前导 mask 序列化构造 -> 尾随 mask 默认值构造（参数数与
# mask 按签名现算，含 DefaultConstructorMarker 变体）->
# 主构造智能默认（枚举首常量/同型单例/空集合）-> Unsafe
# 直写（垫空集合/枚举/单例）；每条过回读验收，命中锁定
# 缓存构造器；
# ③ 红线：形状类在手时验收不过也交 Unsafe 裸实例，绝不
# 再回 null（日志打 DEGRADED 明示）；
# ④ 保险丝（次生灾害防复发，非根因）：同 pkg+instruction
# 3 秒内重复调用且上次已受理成功 -> 不二次派发，回同一份
# 成功结果，日志打 fuse 明示；上次失败不拦。
# 注册/注入/派发/ACK 口径一律未动。
# ---- 以下沿革见 build1012.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.7-v1015-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1015-classes /tmp/bb1015-dex /tmp/bb1015-stubs /tmp/bb1015-driver-classes /tmp/bb1015-driver-dex && mkdir -p /tmp/bb1015-classes /tmp/bb1015-dex /tmp/bb1015-stubs /tmp/bb1015-driver-classes /tmp/bb1015-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1015-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1015-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1015-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1015-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1015-driver-classes && $JDK/bin/jar --create --file /tmp/bb1015-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1015-driver-dex /tmp/bb1015-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1015-classes && $JDK/bin/jar --create --file /tmp/bb1015-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1015-dex /tmp/bb1015-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1015-apktool && cp -r $APKTOOL_DIR /tmp/bb1015-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.7/' -e 's/versionCode: 538/versionCode: 1015/' /tmp/bb1015-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1015-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1015-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1015-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1015-base.apk")
zo = zipfile.ZipFile("/tmp/bb1015-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1015-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1015-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1015-unsigned.apk /tmp/bb1015-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1015-signed.apk /tmp/bb1015-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1015-signed.apk
cp /tmp/bb1015-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
