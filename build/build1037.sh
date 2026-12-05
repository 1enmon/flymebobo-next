# v1037 / 2.5.8 测试版（只出测试包、不上线）：
# 面板折叠改「同应用折叠」（wei 点定）：
# ① 面板簇现算换口径（BubbleWindow 建行前
# 的现算块）：同 pkg 可折条目 ≥2 条即整组
# 成一簇，不再要求 v1026 的 30 秒链、不再
# 要求 ≥3 条——隔几分钟的同应用通知（如外
# 卖订单一生）照样折；只有 1 条的应用照常
# 普通行。簇头 = 最新一条，簇以最新成员的
# 时间随主循环与普通行混排；簇内抽屉陈列
# 改时间正序（旧→新，v1036 是新→旧）。可
# 折口径不变：带码条目/信息卡源通知/便签
# 不参与（票证照旧独立成卡、不进簇）；只
# 读/大卡模式不折不变；展开锚（应用+簇首
# 条 key）、收纳簇压暗+小注、头行/抽屉形
# 态全套沿用 v1036。
# ② 药丸侧连发合并一字不动：到达闪分支的
# 30 秒链 ≥3 汇总药丸、续闪重渲仍走链账
# （noteBurstArrival/burstChainCount）。
# ③ 开关改名：常用卡「连发合并」→「同应用
# 折叠」（副文案同步），键 "burstMerge" 不
# 变、默认开、存量值不丢；关掉面板全平铺、
# 药丸侧连发合并随之一起关（与此前一致）。
# 设置搜索改「同应用折叠」，旧名「连发合
# 并」留同义词照样命中。
# versionName 2.5.8，versionCode 1037。
# ---- v1036 沿革见 build1036.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1037-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1037-classes /tmp/bb1037-dex /tmp/bb1037-stubs /tmp/bb1037-driver-classes /tmp/bb1037-driver-dex && mkdir -p /tmp/bb1037-classes /tmp/bb1037-dex /tmp/bb1037-stubs /tmp/bb1037-driver-classes /tmp/bb1037-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1037-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1037-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1037-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1037-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1037-driver-classes && $JDK/bin/jar --create --file /tmp/bb1037-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1037-driver-dex /tmp/bb1037-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1037-classes && $JDK/bin/jar --create --file /tmp/bb1037-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1037-dex /tmp/bb1037-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1037-apktool && cp -r $APKTOOL_DIR /tmp/bb1037-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1037/' /tmp/bb1037-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1037-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1037-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1037-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1037-base.apk")
zo = zipfile.ZipFile("/tmp/bb1037-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1037-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1037-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1037-unsigned.apk /tmp/bb1037-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1037-signed.apk /tmp/bb1037-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1037-signed.apk
cp /tmp/bb1037-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
