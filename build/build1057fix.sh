# v1057 / 2.5.8 修复包：内容与 build1057.sh（2.5.9 测试线 v1057）完全一致，仅 versionName 改 2.5.8、versionCode 保持 1057，作为修复包加进既有 v2.5.8 Release（参照 2026-12-04 的 2.5.7 修复包 v1018 先例）。wei 2026-12-06 03:04 真机评横屏线「完美」后令上传。
# v1057 / 2.5.9 测试版（只出测试包、不上线）：
# 横屏今日卡两行条四处细化，只动
# BubbleWindow.java，叠在 v1056 树上。
#
# wei 真机 v1055 后逐项点定（逐字）：「摘
# 要这里给他加个框吧」「顶部再往上走一点
# ——我是说字」「空气污染不显示」「只显
# 示时间日期，温度和天气」「折叠了就不
# 要显示行程这些了」：
# 1) 第一行只留四样：时间、日期（含星
#    期、与完整卡同源但摘掉「 · 农历…」
#    尾巴）、温度、天气状况词——农历不显
#    示、空气质量整段不显示（状况词尾的
#    AQI 数字不再拼 wxAqiText）。砍序反
#    转：天气改占弹性宽 END 省略（状况词
#    先截）、日期改定宽保住本体；时间定
#    宽、温度居天气文本行首随左端保住。
# 2) 字往上提：条容器 top padding 6dp→0、
#    第一行三只字关字体内距，第一行字贴
#    近条顶；条与面板顶相对位置、整高框
#    边距不动（wei 明说指字不指边距）。
# 3) 摘要加框：条第二行改与完整卡摘要槽
#    同构的单个气泡 TextView——chipBg 底
#    色（白模 argb(14,0,0,0)/黑模 argb(24,
#    255,255,255)）、12dp 圆角、12/9 内距；
#    头像照完整卡作 SlotLeadSpan 嵌回气泡
#    内文首（原条的独立左列 ImageView 摘
#    除），无图回落「名字说」加粗前缀同
#    旧；字号 12.5sp、2 行封顶不变，条其
#    余部分仍透明无底。
# 4) 分页卡整组不显示（追加项）：条分支
#    在完整版组装之前返回，分页区（行程/
#    早报/回顾/下载）条形态期间根本不建、
#    不占面板高、不入固定件实测账；
#    lightPagerMorningBuilt 保持假——早报
#    不因条形态被算露过面、关面板不置已
#    看过；恢复完整卡时分页卡原样回来。
#    本项经代码核查为既有结构即如此，本
#    版只在分支处补注钉死、无新增逻辑。
# 守界：仅非平板手机横屏条形态；无通知
# 完整卡一字不动；竖屏/平板不动；两态切
# 换口径不变。验收以视觉为准（导出日志
# 看不到 SystemUI 行，同前）。
# versionName 2.5.9，versionCode 1057。
# ---- v1056 沿革见 build1056.sh 脚本头 ----
# ---- v1055 沿革见 build1055.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1057.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1057fix-classes /tmp/bb1057fix-dex /tmp/bb1057fix-stubs /tmp/bb1057fix-driver-classes /tmp/bb1057fix-driver-dex && mkdir -p /tmp/bb1057fix-classes /tmp/bb1057fix-dex /tmp/bb1057fix-stubs /tmp/bb1057fix-driver-classes /tmp/bb1057fix-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1057fix-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1057fix-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1057fix-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1057fix-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1057fix-driver-classes && $JDK/bin/jar --create --file /tmp/bb1057fix-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1057fix-driver-dex /tmp/bb1057fix-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1057fix-classes && $JDK/bin/jar --create --file /tmp/bb1057fix-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1057fix-dex /tmp/bb1057fix-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1057fix-apktool && cp -r $APKTOOL_DIR /tmp/bb1057fix-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1057/' /tmp/bb1057fix-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1057fix-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1057fix-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1057fix-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1057fix-base.apk")
zo = zipfile.ZipFile("/tmp/bb1057fix-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1057fix-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1057fix-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1057fix-unsigned.apk /tmp/bb1057fix-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1057fix-signed.apk /tmp/bb1057fix-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1057fix-signed.apk
cp /tmp/bb1057fix-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
