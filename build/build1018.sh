# v1018 / 机器人回话腿第二轮（测试包，基线=v1017
# 树）：只动 RobotTool.java。v1013 真机（v1015 段
# 23:04）形状扫描命中 a0、假失败稿已去，但三条正
# 经构造路全灭、只剩 Unsafe 裸实例，模型没读到正
# 文、19 秒后换个说法把工具又调了一遍。本版先侦
# 察后修（13.0.87 反编译 + classes2.dex 定点）：
# 消费方实锤——loop 包 AgentLoop（类 P）转换处正
# 文走 a0.c()/字段 b 直读、成功旗走字段 a、其余
# 经 getter 进 loop ToolResult 事件；该事件构造
# 器对 a0.e(structuredData)/a0.n(pixelUiActions)
# 等做非空检查，hashCode 与 a0 序列化器都解引用
# e/n 内层 Map。而 e/n 是 kotlinx JsonObject
# （Xh.w），其空单例挂在 L6.b 名下、Xh.w 自身没
# 有 -> v1013 的 singletonOf 找不到 -> Unsafe 实
# 例 e/n 恒 null -> 转换处炸掉、正文没送达。
# 本版：① 模板加第二来源（钩 a0 自身全部构造器，
# 良构门滤掉自家裸实例）；② 构造路逐条死因日志
# （ctor died 异常链 / verify failed 不符项），
# SER/DEF 各加全提供变体（智能默认填满，mask 按
# 签名现算）；③ emptyObjectFor 学会 (Map) 构造
# 直造 JsonObject 形空对象 + 无参构造，智能默认
# 与 Unsafe 填充共用——e/n 不再为 null，PRI 主构
# 造第一次能过非空检查。注册/派发/ACK/保险丝与
# 绝不回 null 红线不动。versionName 保持 2.5.7，
# versionCode 1018。
# ---- 以下沿革见 build1012.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.7-v1018-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1018-classes /tmp/bb1018-dex /tmp/bb1018-stubs /tmp/bb1018-driver-classes /tmp/bb1018-driver-dex && mkdir -p /tmp/bb1018-classes /tmp/bb1018-dex /tmp/bb1018-stubs /tmp/bb1018-driver-classes /tmp/bb1018-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1018-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1018-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1018-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1018-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1018-driver-classes && $JDK/bin/jar --create --file /tmp/bb1018-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1018-driver-dex /tmp/bb1018-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1018-classes && $JDK/bin/jar --create --file /tmp/bb1018-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1018-dex /tmp/bb1018-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1018-apktool && cp -r $APKTOOL_DIR /tmp/bb1018-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.7/' -e 's/versionCode: 538/versionCode: 1018/' /tmp/bb1018-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1018-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1018-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1018-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1018-base.apk")
zo = zipfile.ZipFile("/tmp/bb1018-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1018-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1018-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1018-unsigned.apk /tmp/bb1018-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1018-signed.apk /tmp/bb1018-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1018-signed.apk
cp /tmp/bb1018-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
