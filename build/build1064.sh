# v1064 / 2.5.9 测试版（只出测试包、不上线）：
# 节日/节气自动换肤系统（wei 点「开始做」，规格=
# festival-skin-preview.html 图鉴 + 宪法口径）：
#  · 新类 FestSkin：日期引擎（农历 ICU 换算/节气
#    寿星公式本地算/不联网；日期表=代码内数据表，
#    结构留在线更新口子）+ 13 节日独立规格 + 24 节
#    气一副模板 + 31 种元素全自绘矢量 + 面板水印/
#    动态背景 + 卡片印章/节气签 + 小签变形签。
#  · 九面落点：面板(PanelBg+角挂件)/药丸(底染色+
#    描边+文首徽，春节特例不变形——本版全节药丸都
#    不变形)/信息卡/音乐卡(描边+音符)/光幕卡(光色
#    一口)/便签(纸面罩染+角印)/普通通知(描边)/App
#    本体(设置卡底)/呼吸灯(限定色经 lightDotColor
#    Int 一口接管；细边只换色沿线不变形，小签变形)。
#  · 光效强制：窗口期小签光晕强制开（syncLightGlow
#    的 lightTabGlow 门加 FestSkin.activeNow 豁免；
#    细边在 slim 分支先行返回、永不被点亮），过期
#    回落用户原值。
#  · 临时调试切换器（wei 点名）：设置页「数据与关
#    于」卡尾行「节日皮肤（临时调试）」，键
#    festSkinOverride（默认 auto=跟随日期），走
#    FEATURE_TOGGLE 的 pos 通道（同 lightDotPos）。
#  · 皮肤本身全自动、无开关；内容区几何逐像素不
#    动（总纲）。管道沿 v1063（会议卡）不变。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1064-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1064-classes /tmp/bb1064-dex /tmp/bb1064-stubs /tmp/bb1064-driver-classes /tmp/bb1064-driver-dex && mkdir -p /tmp/bb1064-classes /tmp/bb1064-dex /tmp/bb1064-stubs /tmp/bb1064-driver-classes /tmp/bb1064-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1064-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1064-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1064-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1064-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1064-driver-classes && $JDK/bin/jar --create --file /tmp/bb1064-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1064-driver-dex /tmp/bb1064-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1064-classes && $JDK/bin/jar --create --file /tmp/bb1064-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1064-dex /tmp/bb1064-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1064-apktool && cp -r $APKTOOL_DIR /tmp/bb1064-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1064/' /tmp/bb1064-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1064-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1064-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1064-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1064-base.apk")
zo = zipfile.ZipFile("/tmp/bb1064-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1064-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1064-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1064-unsigned.apk /tmp/bb1064-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1064-signed.apk /tmp/bb1064-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1064-signed.apk
cp /tmp/bb1064-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
