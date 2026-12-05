# v1059 / 2.5.8 测试版（只出测试包、不上线）：
# 免打扰模式整套收口，叠在 v1058 树上。改名 +
# 场景主卡重构 + 游戏/影视双开关 + 三处闪接闸 +
# 场景动画按模式分款（含新插图资产）。
#
# 1) 改名：临时静默 → 免打扰模式，只改用户可见层
#    （QuietRulesActivity 节/栏标题、TempSilence-
#    Activity 标题/状态/按钮、SilenceAnim 两款标题、
#    MainActivity 入口行与搜索条目、面板页脚文案）；
#    内部类名/prefs 键/存量值一律不动；搜索留同义
#    词——「临时静默」整词进新条目关键词，搜旧名仍
#    命中（历次改名同口径）。
# 2) 场景主卡（QuietRulesActivity）：「场景模式」
#    由一行开关改可展开主卡，展开三子卡——游戏模
#    式 / 影视模式（两开关、默认都开、突破名单共用
#    SceneExceptions 一份）/ 免打扰模式（原临时静
#    默整套搬入，原独立一节撤销）；场景中隐藏呼吸
#    灯留在主卡内。老 sceneMode 键降为派生总闸
#    （FeatureFlags：load 以老存量播种两子开关、
#    set 双向同步，总闸 = 两子开关任一开）；守卫
#    detect 改 detectKind 分辨游戏/影视后按子开
#    关过滤，两关全关 = 场景压制整体不生效，出场
#    防抖/flush 不变。
# 3) 免打扰联动（linkDnd）默认开核实无误：State/
#    readState/load/volatile 初值全 true，本次搬家
#    未动任何默认值与迁移路径。
# 4) 三处闪接免打扰闸（审计缺口，wei 定性「免打
#    扰下所有主动提醒全停」）：maybeFlashLight-
#    Summary / maybeFlashLightNudge / maybeFlash-
#    Morning 入口加 TempSilence.suppressionOn 检
#    查（不闪、文本保留）；maybeFlushSilenceQueue
#    升沿 pause 三路在闪药丸（摘要走现成 scene
#    pause、早报走 stopLightMorningFlash、主动提
#    醒新增 pauseLightNudgeFlash），落沿按摘要→
#    主动提醒→早报原优先级补续闪。到达侧已接闸
#    与下载/音乐豁免不动。
# 5) 场景动画分款（预览 scene-anim-split 定稿，
#    wei 点「加入吧」）：进/出动画按当次场景种类
#    （守卫 immersiveKind）选款——游戏款：新插图
#    anim_scene_game(.webp/_exit) 手柄+准星+像素
#    方块（出场带勾）、点缀 #3EE6C4、标题「游戏
#    模式已开启/已退出」、副「游戏中 · …」；影视
#    款：anim_scene_video(.webp/_exit) 宽银幕+
#    播放键+胶片齿孔+观众席（出场带勾）、点缀
#    #FFB454、标题「影视模式已开启/已退出」、副
#    「观影中 · …」。点缀色落在光晕环与标题下划
#    线（SilenceAnim.Style.accent，旧款 accent=0
#    视觉不变）；出场副标题沿用补弹计数/恢复正
#    常口径。设置里拨游戏/影视子开关的回执动画
#    同样按模式选款。骨架（渐变罩/圆图白环/2.8s/
#    不挡操作/30 分钟冷却）不变；免打扰动画保持
#    月亮图、仅改字（见 1）。新插图为 PIL 照预览
#    SVG 复刻、512x512 RGB webp，与旧资产同规格。
# 改动文件：SilenceAnim / TempSilenceActivity /
# QuietRulesActivity / MainActivity / FeatureFlags /
# ImmersiveSceneGuard / BubbleWindow + assets 新增
# 4 张 webp。
# versionName 2.5.8，versionCode 1059。
# ---- v1058 沿革见 build1058.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1059-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1059-classes /tmp/bb1059-dex /tmp/bb1059-stubs /tmp/bb1059-driver-classes /tmp/bb1059-driver-dex && mkdir -p /tmp/bb1059-classes /tmp/bb1059-dex /tmp/bb1059-stubs /tmp/bb1059-driver-classes /tmp/bb1059-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1059-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1059-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1059-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1059-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1059-driver-classes && $JDK/bin/jar --create --file /tmp/bb1059-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1059-driver-dex /tmp/bb1059-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1059-classes && $JDK/bin/jar --create --file /tmp/bb1059-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1059-dex /tmp/bb1059-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1059-apktool && cp -r $APKTOOL_DIR /tmp/bb1059-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1059/' /tmp/bb1059-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1059-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1059-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1059-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1059-base.apk")
zo = zipfile.ZipFile("/tmp/bb1059-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1059-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1059-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1059-unsigned.apk /tmp/bb1059-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1059-signed.apk /tmp/bb1059-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1059-signed.apk
cp /tmp/bb1059-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
