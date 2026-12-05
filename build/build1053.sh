# v1053 / 2.5.9 测试版（只出测试包、不上线）：
# 手机横屏面板改恒整高全展开，只动 Bubble-
# Window.java，叠在 v1052 树上。
#
# wei 口径（逐字）：「直接改成全展开吧」「收
# 缩的老是只显示一条」——supersede v1051 乙
# 案（随内容收缩）：收缩形态在 wei 真机上老
# 是只露一条通知，不要了。手机横屏打开面板
# 恒为整高形态（v1051 整高框：上下小边距 =
# 比例与安全区取大、四角圆角、宽走现制），
# 不再随内容多少变矮。
#
# 改动点（全在 BubbleWindow.java）：
# 1) 收缩分支停用点 = clampLightScrollH-
#    PhoneLand 的 h <= avail 分支：原样返回
#    h（盒 WRAP_CONTENT 按自然高收尾、底条
#    随内容上移）改为落 avail——视口填满中
#    段剩余全部高度，盒总高恒 = 框高 - mt -
#    mb，通知少时中段留白、底条恒钉面板底。
#    avail <= 0 时仍原样返回不抢跑（落值时
#    机由既有重试/补夹兜住）。日志锚新增
#    Light land fit(phone) fill。h > avail
#    的整条取整/区内滚/半条不露/不够一整条
#    落零行全保留（v1050/v1051/v1052 口径
#    不动）；本函数自此不再是整高/收缩切换
#    点，两分支殊途同归到总高 = 框高 - mt
#    - mb（超高时整条余量 < 1 单位高留在视
#    口底、底条仍贴面板底）。
# 2) 复查 2 条全露：视口写手仍只有 cap 的
#    post 与 applyLightScrollCap、都过本函
#    数；v1052 的按在场实测总高定 h 不变，
#    h(=2 条总高) <= avail 时落 avail，2 条
#    全在视口内整条露出——无预算/夹取再砍
#    回一条（applyLightScrollCap 的 landA-
#    vail 兜底钳与 72% 钳停用口径不变）。
# 3) 菜单页同口径：clampLightLandMenuScroll
#    的手机横屏分支（landMargins != null），
#    条目总高不超 avail 时滚动层由自然高改
#    落 avail 填满中段——页在场时盒同样恒整
#    高、底条恒贴面板底；超高整条取整不变；
#    平板横屏分支（自然高）一字未动。
# 守界：仅非平板手机横屏（lightLandPhone-
# Now）；竖屏一字不动；平板横屏沿 v1045/
# v1046 老路；大卡同走本函数（整卡取整不
# 变）；时序沿用 v1049/v1050（等落定 + 落
# 定后补算）、旋转重算。验收以视觉为准（导
# 出日志看不到 SystemUI 行，同前）。
#
# wei 追加脱钩口径（同版落实）：「横屏不和
# 竖屏的大小调整绑定」+「大小比例也不绑
# 定」——脱钩只切定高输入与比例，圆角/透
# 明度/宽度照旧横竖共享。审计 + 切断清单：
# 切 1) 比例：showLightPanel 入场动画读
#    lightPanelScalePct() 对盒落 scale 终值
#    ——手机横屏恒 1f；旋转残留由 assert-
#    LightPanelBoxTopMargin 并入比例断言
#    （进横屏钉 1f、离开恢复设定值）。
# 切 2) 行数（时光机残留）：lightNotifCard-
#    Height 与 applyLightScrollCap 两处门控
#    原带 !lightPanelRecallMode，时光机横屏
#    回落公式读行数滑杆——门控已摘，时光机
#    手机横屏同走实测总高。非时光机横屏自
#    v1052 已脱钩、公式分支横屏够不着。
# 留（只喂日志、不喂定高）：logLightRows-
#    Budget / lightNotifVisibleCount 仍读行
#    数算预算账，lightBudgetCardRows 只拼进
#    FileLog 字符串，无任何高度写手消费。
# 共享保持（未动）：宽度 lightPanelWidthDp
#    （wei 预览亲点走现有设置，待 veto）、
#    圆角 lightPanelRadiusDp、透明度 light-
#    PanelAlphaPct 及各卡 alpha——横竖同一
#    份设置照旧。
# versionName 2.5.9，versionCode 1053。
# ---- v1052 沿革见 build1052.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1053-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1053-classes /tmp/bb1053-dex /tmp/bb1053-stubs /tmp/bb1053-driver-classes /tmp/bb1053-driver-dex && mkdir -p /tmp/bb1053-classes /tmp/bb1053-dex /tmp/bb1053-stubs /tmp/bb1053-driver-classes /tmp/bb1053-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1053-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1053-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1053-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1053-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1053-driver-classes && $JDK/bin/jar --create --file /tmp/bb1053-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1053-driver-dex /tmp/bb1053-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1053-classes && $JDK/bin/jar --create --file /tmp/bb1053-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1053-dex /tmp/bb1053-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1053-apktool && cp -r $APKTOOL_DIR /tmp/bb1053-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1053/' /tmp/bb1053-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1053-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1053-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1053-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1053-base.apk")
zo = zipfile.ZipFile("/tmp/bb1053-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1053-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1053-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1053-unsigned.apk /tmp/bb1053-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1053-signed.apk /tmp/bb1053-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1053-signed.apk
cp /tmp/bb1053-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
