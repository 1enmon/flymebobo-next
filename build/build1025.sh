# v1025 / 2.5.8 测试版第七包（只出测试包、不上线）：
# 「收纳建议」（预览 store-suggest-preview 定
# 稿，wei 点头）：本地态度账——PowerStats 按应
# 用三账在 v1024 到达账（n）旁加两列：点开
# （o，面板行/码卡点开走 lightOpenItem 漏斗+
# 到达药丸点开面板）与划掉（d，面板行左滑+
# 全部清除按包名分账），journal app 行扩为
# app=<包名>;n=<>;o=<>;d=<>、base apps= 段扩
# 四段式（旧两段兼容读），与排行榜共用同一份
# 数据；SystemUI 增量随既有中继线（appN/appO/
# appD 段）回 NS 落盘。
# 判定（StoreSuggest）：近 7 天（含今日）到达
# ≥10 且点开率 <10%、当前未收纳（跟随/弹出）、
# 从未提过且未被拒——候选按点开率从低到高排。
# 评估只在面板打开/规则页加载时顺带算（进程
# 内按日缓存、非空才缓存），不起定时器。
# 落点一：面板建议行——贴建议对象第一条普通
# 行下方，浅绿卡（预览样式），文案照预览；
# 「设为收纳」广播走 AppRules 单一数据源当场
# 改档撤行；「不用了」广播记免提撤行；行真展
# 示过回执记已提（提过永不再提，无重置入口）。
# 落点二：AppRulesActivity 行尾「建议收纳」
# 角标（候选才挂，与 v1024 跳入定位不冲突），
# 在本页改成收纳当场摘角标并落已提。
# 已提/免提状态存 store_suggest.txt（PowerStats
# 同款三候选目录，App 进程独写、逐处写一份）。
# 纯本地、不经 AI。其余口径不动（功耗/排行
# 榜 v1024、体检 v1023、识字 v1021）。
# versionName 2.5.8，versionCode 1025。
# ---- v1024 沿革见 build1024.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1025-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1025-classes /tmp/bb1025-dex /tmp/bb1025-stubs /tmp/bb1025-driver-classes /tmp/bb1025-driver-dex && mkdir -p /tmp/bb1025-classes /tmp/bb1025-dex /tmp/bb1025-stubs /tmp/bb1025-driver-classes /tmp/bb1025-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1025-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1025-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1025-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1025-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1025-driver-classes && $JDK/bin/jar --create --file /tmp/bb1025-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1025-driver-dex /tmp/bb1025-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1025-classes && $JDK/bin/jar --create --file /tmp/bb1025-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1025-dex /tmp/bb1025-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1025-apktool && cp -r $APKTOOL_DIR /tmp/bb1025-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1025/' /tmp/bb1025-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1025-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1025-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1025-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1025-base.apk")
zo = zipfile.ZipFile("/tmp/bb1025-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1025-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1025-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1025-unsigned.apk /tmp/bb1025-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1025-signed.apk /tmp/bb1025-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1025-signed.apk
cp /tmp/bb1025-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
