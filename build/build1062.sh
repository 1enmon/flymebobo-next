# v1062 / 2.5.9 测试版（只出测试包、不上线）：
# 信息卡自动入日历（2.5.9 剩余两件之一），叠在
# v1061 树上。预览 infocard-calendar-preview 的
# 手动方案被 wei 改定为自动版，口径如下：
#
#  1) 自动写：票类信息卡（火车/机票/电影/演出/
#     汽车/门票）一经识别落卡，自动在系统日历建
#     带提前提醒的事件，不用手点。落笔在 App 进
#     程新类 InfoCalendar——BubbleWindow 只在落
#     卡（landLocalInfoCard / AI 补卡 / OCR 落
#     卡 / 时光机恢复）、同票并卡（改签）、AI 补
#     时间、AI 复核改卡六个口广播事实
#     （ACTION_INFO_CALENDAR），NS 接收后落笔；
#     日历权限是 App 的权限，SystemUI 不碰日历库。
#  2) 总开关 infoCalAuto 放「早报与消息提醒」卡
#     尾行（wei 亲点落点），默认开；关了不再自动
#     写、已写事件不追溯删。FeatureFlags 同步加
#     字段/apply/load；设置搜索可搜到。
#  3) 联动撤销：退票/取消强信号撤卡口广播
#     ACTION_INFO_CALENDAR_DELETE → 按账本删事
#     件；删除不受总开关拦截（清残留，不是新
#     写）。账本 prefs flymebobo_infocal：key =
#     票据指纹 fp（无指纹退卡 id），value =
#     eventId + 内容指纹——内容没变跳过、事件被
#     用户在日历里删了自动补建、内容变了原地更
#     新（提醒重写）。改签同订单走并卡口径更新
#     同一条；改签换新订单号按 v606 既有口径出
#     两张卡、两条事件并存（宁分开不误并）。
#  4) 预览待定点取的推荐默认：提前提醒火车 60
#     分钟 / 飞机 180 分钟 / 其余票类 30 分钟
#     （预览「会议 30 分钟」档——本模块暂无会议
#     类卡，其余票类按此档）；结束时间卡上只有
#     出发时刻、按种类估时长（火车 120 / 飞机
#     150 / 电影 120 / 演出 120 / 汽车 60 / 门
#     票 120 分钟），备注明写「结束时间按时长
#     估算」；写入目标 = 系统日历默认（primary）
#     可见可写日历，无默认取第一个可见可写；
#     退票撤事件静默删、只留日志锚（预览待定点
#     取静默档，不另闪药丸）。预览的 .ics 导出兜
#     底未做：自动模式下无权限即静默跳过，设置
#     页开关行下留一行权限提示。
#  5) 权限：Manifest 加 WRITE_CALENDAR；启动
#     统一申请（v916）把 WRITE_CALENDAR 并进
#     READ_CALENDAR 同批一次申请，不另弹窗；
#     拒绝后写入侧静默跳过（日志锚 InfoCal
#     skip (no perm)），设置页提示行 onResume
#     重算显隐。
# 改动文件：InfoCalendar（新）/ Notification-
# Service（常量 + 接收块）/ BubbleWindow
# （sendInfoCalendar + 六口挂钩）/ FeatureFlags
# / MainActivity（开关行 + 提示行 + 搜索 +
# 启动权限）/ build/apktool/AndroidManifest.xml。
# versionName 2.5.9，versionCode 1062。
# ---- v1061 沿革见 build1061.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1062-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1062-classes /tmp/bb1062-dex /tmp/bb1062-stubs /tmp/bb1062-driver-classes /tmp/bb1062-driver-dex && mkdir -p /tmp/bb1062-classes /tmp/bb1062-dex /tmp/bb1062-stubs /tmp/bb1062-driver-classes /tmp/bb1062-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1062-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1062-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1062-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1062-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1062-driver-classes && $JDK/bin/jar --create --file /tmp/bb1062-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1062-driver-dex /tmp/bb1062-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1062-classes && $JDK/bin/jar --create --file /tmp/bb1062-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1062-dex /tmp/bb1062-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1062-apktool && cp -r $APKTOOL_DIR /tmp/bb1062-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1062/' /tmp/bb1062-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1062-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1062-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1062-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1062-base.apk")
zo = zipfile.ZipFile("/tmp/bb1062-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1062-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1062-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1062-unsigned.apk /tmp/bb1062-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1062-signed.apk /tmp/bb1062-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1062-signed.apk
cp /tmp/bb1062-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
