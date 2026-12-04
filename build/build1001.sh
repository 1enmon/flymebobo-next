# v1001 / 2.5.6（只出测试包、不上线）：基线=v1000。
# 本版一件事：横屏小签光晕不贴边（wei 截图实锤
# 5962_6_2erv.png：横屏游戏里小签贴左边缘，但蓝
# 色光晕脱开边缘、往内侧下方糊成一团，左界是一
# 条离边的直边；竖屏正常）。
# 病灶：applyLightGlowPos 里 v749 的老锚点——横
# 屏时光晕窗口单独留 x=dp(10) 离边量（当年注释称
# 「与小签横屏锚点同值」）。小签本体已在 v812 按
# wei 令改回贴边 x=0（「10dp 是实现自作主张、wei
# 没定过」），光晕这一处没跟上：光晕窗口左界悬
# 在离边 10dp 处，径向渐变核心又钉在窗口左界
# （setGradientCenter 0f），整团光连同窗口的硬
# 左界一起脱开边缘。截图像素复核吻合：签下方区
# 域 x=0..20px 处零蓝溢、团峰在 x≈40-60px。
# 修法：光晕横向锚点直接吃小签窗口的 x
# （lightGlowParams.x = lightDotParams.x）——两
# 窗同锚、结构上永不再漂移；小签 x 横竖屏恒 0，
# 竖屏行为逐字不变，横屏光晕窗贴边、核心压在边
# 上绕签，与竖屏同观感。纵向数学复核无误（签中
# 心 = 窗口 y+12+19 与光晕 centerAbs 同式，钳位
# 时靠 cy 平移保中心，JVM 几何 harness 57/57：
# 旧码横屏恒偏 dp(10)、新码横竖全扫贴边且中心
# 对齐、竖屏新旧一致）。
# 连带：横屏光晕落位加一行签名去重对账日志
# 「Light glow land x=.. y=.. center=..」。
# 不动：横屏签落位规则（贴左、离顶滑杆比例）、
# lightTabGlow 开关语义、sceneHideDot 视觉隐藏
# 时光晕随灭（syncLightGlow 的 lightSceneDotOff
# 守卫原样）、其余一切。
# ---- 以下沿革见 build1000.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v1001-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1001-classes /tmp/bb1001-dex /tmp/bb1001-stubs /tmp/bb1001-driver-classes /tmp/bb1001-driver-dex && mkdir -p /tmp/bb1001-classes /tmp/bb1001-dex /tmp/bb1001-stubs /tmp/bb1001-driver-classes /tmp/bb1001-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1001-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1001-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1001-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1001-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1001-driver-classes && $JDK/bin/jar --create --file /tmp/bb1001-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1001-driver-dex /tmp/bb1001-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1001-classes && $JDK/bin/jar --create --file /tmp/bb1001-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1001-dex /tmp/bb1001-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1001-apktool && cp -r $APKTOOL_DIR /tmp/bb1001-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 1001/' /tmp/bb1001-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1001-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1001-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1001-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1001-base.apk")
zo = zipfile.ZipFile("/tmp/bb1001-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1001-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1001-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1001-unsigned.apk /tmp/bb1001-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1001-signed.apk /tmp/bb1001-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1001-signed.apk
cp /tmp/bb1001-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
