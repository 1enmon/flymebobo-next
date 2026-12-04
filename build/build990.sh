# v990 / 2.5.6（只出测试包、不上线）：基线=v989
# （下载链重设计 P4 已交付）。本版主体 = 下载链重
# 设计 P5（规则线上层）：DownloadSignal 规则 JSON
# 带版本号（内置默认 v1），新增 applyRulesJson /
# applyRulesFile——解析成功 + 否决/语境/完成三组
# 关键词非空 + 版本不低于现行才换上，否则拒绝保
# 留现行；NS 在监听连上后延迟 60 秒、每日至多一
# 次（尝试时刻落 prefs）从仓库 raw 拉取
# download-rules.json（纯 GET、零用户数据），应
# 用成功后落盘外部专属目录 download_rules.json，
# 任何进程首次取规则时自动应用该缓存（NS 与
# SystemUI 两边同一份规则）。回退路径：拉取失败
# /被拒 → 现行规则不动；无缓存 → 内置默认。仓库
# 根目录同步放 download-rules.json（与内置默认一
# 致，version=1）——需随后续提交推送上线后 raw
# 地址才可达，未上线前拉取 404/失败即走回退。
# 至此下载链重设计 P1–P5 全部落地。
# ---- 以下沿革见 build989.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v990-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb990-classes /tmp/bb990-dex /tmp/bb990-stubs /tmp/bb990-driver-classes /tmp/bb990-driver-dex && mkdir -p /tmp/bb990-classes /tmp/bb990-dex /tmp/bb990-stubs /tmp/bb990-driver-classes /tmp/bb990-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb990-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb990-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb990-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb990-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb990-driver-classes && $JDK/bin/jar --create --file /tmp/bb990-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb990-driver-dex /tmp/bb990-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb990-classes && $JDK/bin/jar --create --file /tmp/bb990-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb990-dex /tmp/bb990-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb990-apktool && cp -r $APKTOOL_DIR /tmp/bb990-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 990/' /tmp/bb990-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb990-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb990-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb990-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb990-base.apk")
zo = zipfile.ZipFile("/tmp/bb990-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb990-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb990-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb990-unsigned.apk /tmp/bb990-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb990-signed.apk /tmp/bb990-aligned.apk
$BT/apksigner verify --verbose /tmp/bb990-signed.apk
cp /tmp/bb990-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
