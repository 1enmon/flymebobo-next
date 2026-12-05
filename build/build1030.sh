# v1030 / 2.5.8 测试版（只出测试包、不上线）：
# 耳机门加「到家/常用位置自动破例」（wei 定版：
# 不加开关、不加任何设置行、不让用户记任何东
# 西，是 v1029 耳机模式自带的默认行为）。
# 口径：voiceHeadphoneOnly 开着时，VoiceAnnouncer
# 的 headphoneGatePass 在耳机查询之前先判「人在
# 不在熟地方」：在 → 打锚点 Voice gate place
# bypass (<地名>) 直接放行走扬声器、不查耳机；
# 不在 → 落回 v1029 耳机门原判。三个调用点
# （speak / speakArrivalMerged 入队门 +
# workerLoop 交付前复查）共用同一函数，排队期
# 间走出家门的交付复判同样生效（不在熟地方又
# 没耳机即弃播）。
# 熟地方数据源（只读、不改学习逻辑）：位置采
# 样账 flymebobo_places——homeKey 是凌晨样本学
# 到的「家」（地名 homeText），samples 里出现
# ≥3 次的点是常用位置（地名取 geo:<点> 缓存，
# 无则「常用位置」），家排第一、常用最多再收
# 8 个，名单解析 5 分钟缓存一份。这本账正是喂
# 记忆本 ai_memory.json 位置组的同一份学习结
# 果（记忆本里只有地名文字、没有坐标，判距只
# 能读这本）；跨进程走 AppRules 同款
# createPackageContext 兜底读模块 prefs。
# 判定用当刻粗定位：last-known 三 provider 取
# 最新（与 samplePlace / 天气 freshLocation 第
# 一阶段同通道），新鲜度门槛 3 小时（天气的
# 24h 旧点不够格判「现在在不在」），精度自报
# >1km 当没取到；落进任一地点 300 米（无半径
# 字段的定版默认）+ 定位精度值之内即算在。
# 兜底：没学到地点 / 没粗定位权限 / 定位取不
# 到或太旧，一律算「不在熟地方」，全程
# fail-open 回 v1029 行为，绝不误放行误拦截。
# 不命中不打日志（免噪音），耳机门原有 skip /
# ok 锚点保持。界面零新增。
# versionName 2.5.8，versionCode 1030。
# ---- v1029 沿革见 build1029.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1030-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1030-classes /tmp/bb1030-dex /tmp/bb1030-stubs /tmp/bb1030-driver-classes /tmp/bb1030-driver-dex && mkdir -p /tmp/bb1030-classes /tmp/bb1030-dex /tmp/bb1030-stubs /tmp/bb1030-driver-classes /tmp/bb1030-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1030-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1030-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1030-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1030-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1030-driver-classes && $JDK/bin/jar --create --file /tmp/bb1030-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1030-driver-dex /tmp/bb1030-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1030-classes && $JDK/bin/jar --create --file /tmp/bb1030-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1030-dex /tmp/bb1030-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1030-apktool && cp -r $APKTOOL_DIR /tmp/bb1030-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1030/' /tmp/bb1030-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1030-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1030-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1030-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1030-base.apk")
zo = zipfile.ZipFile("/tmp/bb1030-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1030-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1030-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1030-unsigned.apk /tmp/bb1030-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1030-signed.apk /tmp/bb1030-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1030-signed.apk
cp /tmp/bb1030-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
