# v1027 / 2.5.8 测试版第九包（只出测试包、不上线）：
# 一、药丸久挂修复（wei 2026-12-05 实测「消失特别
# 慢」，日志 BubbleNotify_29 钉死）：根因 = Bubble-
# Window.lightCollect 算出 wasUpdate 却没人拿它拦闪
# ——同 key 更新式重发（aura 常驻通知每周期同 key
# 连投）走新到达全套点火。本版照 lightCollectMusic-
# Off 的老口径修：
# （1）lightCollect 闪分支加 wasUpdate 门：更新只
# 换栈内内容 + 刷面板行/角标，不点消息提醒/汇总/
# 单闪任一闪、不进叠加 re-offer；同 key 药丸正闪
# 着的按原排期走完，不重排收尾、不碰 lightPillLoop-
# NamedAt（v989 的 10 分钟续闪守卫恢复有效）。
# （2）offerLightMergedPill 同 key 重入保留原到期
# 戳、渲后恢复记名时刻，只刷内容与脸。
# （3）摘要接力第二刀：lightCollect 双序记账（新到
# 序/更新序），sendAiRequest 盖「纯更新派生」戳，
# onAiResult 对纯更新派生的摘要只刷文本（在闪文本
# 同步换新）、不清零 lightAiFlashRounds、不重新武
# 装接力、不出声。
# （4）日志补强：Light collect 行加 wasUpdate=；
# 药丸 show（arrival/msg/burst/merged）/hide
# （round-end/stop-arrival）各一条 FileLog 对账行
# （pkg/key/pillShow/pillStack/原因）；设置转储行
# （FeatureFlags Light load）带 pillShow/pillStack。
# 二、静默规则合并页落地（预览 app-rules-style-
# preview.html 合并版定稿，wei 点头）：QuietRules-
# Activity 整页重写为合并页——全部应用默认行（平
# 时三档 + 场景里两档合一张卡）/ 场景模式 + 场景
# 中隐藏呼吸灯 / 临时静默全套（菜单栏 + 时长单选
# + 勿扰联动 + 授权提示，含开启/取消全屏回执动画
# 与补弹回执接收器）/ 搜索 / 应用名单（每行平时 +
# 场景里两排、翻面规则全套、近 7 天条数·点开率小
# 字、建议收纳角标接 StoreSuggest、已单独设置与全
# 部应用分段、计数行、空态）/ 连发突破 / @我突破
# （名单卡尾）。风格按预览：#EDF2F8 底、白卡
# 22dp、slate 灰阶、#E7EEF5 分段 + 白片墨字、页头
# ‹+19sp。主页静默规则卡收敛为一个入口行；主页搜
# 索六条（临时静默/应用规则/全部应用/场景模式/连
# 发突破/@我突破）改指新页锚点（新增 Class 型
# addSearch 重载，highlight 传 silence/apps/scene/
# burst/mention）；功耗页排行榜跳入改指新页（pkg
# 参数，滚到目标行 + 浅绿底 #E9F6F2 闪两下）。
# Manifest：AppRulesActivity 条目换 QuietRules-
# Activity（旧页入口撤下、类留仓）。数据与判定链
# 零迁移（AppRules/SceneExceptions/TempSilence/
# flymebobo_features + FEATURE_TOGGLE 通路不动）；
# 「静默时来电突破」不复活（persist 恒传 true）。
# 其余口径不动（爆发合并/唤醒落戳 v1026、收纳建
# 议 v1025、排行榜/体检 v1024、识字 v1021）。
# versionName 2.5.8，versionCode 1027。
# ---- v1026 沿革见 build1026.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1027-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1027-classes /tmp/bb1027-dex /tmp/bb1027-stubs /tmp/bb1027-driver-classes /tmp/bb1027-driver-dex && mkdir -p /tmp/bb1027-classes /tmp/bb1027-dex /tmp/bb1027-stubs /tmp/bb1027-driver-classes /tmp/bb1027-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1027-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1027-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1027-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1027-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1027-driver-classes && $JDK/bin/jar --create --file /tmp/bb1027-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1027-driver-dex /tmp/bb1027-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1027-classes && $JDK/bin/jar --create --file /tmp/bb1027-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1027-dex /tmp/bb1027-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1027-apktool && cp -r $APKTOOL_DIR /tmp/bb1027-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1027/' /tmp/bb1027-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1027-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1027-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1027-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1027-base.apk")
zo = zipfile.ZipFile("/tmp/bb1027-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1027-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1027-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1027-unsigned.apk /tmp/bb1027-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1027-signed.apk /tmp/bb1027-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1027-signed.apk
cp /tmp/bb1027-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
