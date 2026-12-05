# v1034 / 2.5.8 测试版（只出测试包、不上线）：
# 两件事——
# ① 标签类型开关（wei 点定：打标加「类型开
# 关」，每个标签类型一个开关）：Ai 卡「摘要与
# 打标」组词表行下方加入口行「标签类型开关」，
# 点开整页 TagSwitchActivity（自家风格页，19
# 标逐行色点+名+开关，默认全开；普通是兜底不
# 给开关、置灰注「兜底常开」）。存储走 Ai 设置
# 同路：flymebobo_features 字符串键
# aiTagsDisabled（逗号拼被关集、空=全开）+
# SettingsStore 镜像（含声明字符串键登记）+
# FEATURE_TOGGLE 广播（show extra 带整串），
# FeatureFlags.aiTagsDisabled 两端活值、即时
# 生效。消费三处：NS 打标提示词代码拼接段按
# 开关组装枚举与边界句（用户提示词文本不动）、
# 解析端收到被关类型一律归普通；LearnedTags
# .learn 被关类型不再沉淀、match 命中被关类
# 型视为未命中；本该打被关类型的通知归普通，
# 面板旧行不追溯。
# ② 布局改 C 案（wei 改令：D2 不要了、也不回
# A，上预览 C 案正文前置小标）：v1033 左脊+
# 小耳整套撤除；标签 chip 改放正文行开头作行
# 首徽章（10sp/内距 5/1/圆角 6，v1032 新标表
# 配色含普通正灰），标题行只留时间在行尾，右
# 端尾栈不恢复；无正文的行 chip 回落标题行
# （预览 C 案回落口径）；大卡 chip 移正文首、
# meta 只剩应用名与时间，无正文时回落 meta
# 行。时光机行同构造（不打标、只有时间随标题
# 行）。手势回挂行本体、判定阈值未动。
# versionName 2.5.8，versionCode 1034。
# ---- v1033 沿革见 build1033.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1034-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1034-classes /tmp/bb1034-dex /tmp/bb1034-stubs /tmp/bb1034-driver-classes /tmp/bb1034-driver-dex && mkdir -p /tmp/bb1034-classes /tmp/bb1034-dex /tmp/bb1034-stubs /tmp/bb1034-driver-classes /tmp/bb1034-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1034-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1034-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1034-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1034-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1034-driver-classes && $JDK/bin/jar --create --file /tmp/bb1034-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1034-driver-dex /tmp/bb1034-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1034-classes && $JDK/bin/jar --create --file /tmp/bb1034-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1034-dex /tmp/bb1034-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1034-apktool && cp -r $APKTOOL_DIR /tmp/bb1034-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1034/' /tmp/bb1034-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1034-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1034-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1034-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1034-base.apk")
zo = zipfile.ZipFile("/tmp/bb1034-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1034-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1034-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1034-unsigned.apk /tmp/bb1034-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1034-signed.apk /tmp/bb1034-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1034-signed.apk
cp /tmp/bb1034-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
