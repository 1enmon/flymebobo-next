# v989 / 2.5.6（只出测试包、不上线）：基线=v988
# （下载链重设计 P3 已交付）。本版主体 = 下载链重
# 设计 P4（韧性）：先审计 v986 已带入的止血残部——
# AppWatchdog 自救（卡死 15 秒重复报告 / 18 秒请求
# 重绑 / 45 秒预约拉起 + 进程自重启）验明已在树里、
# 本版保留不重造。本版补三件（各自带开关、默认
# 开，设置行挂「下载与安装」卡）：①看门狗自救加
# 开关 wdRescue（关时两级自救只记 skipped）；看
# 门狗另写 NS 卡死标记文件 ns_blocked.txt（卡死
# 报告同节奏刷新、心跳恢复即删）。②hook 侧兜底
# 撤除（开关 nsFallbackCancel）：标记新鲜（45 秒
# 内）且 blockedMs ≥ 20000 时，本应由 NS 撤除的
# 普通通知由 hook 代撤（照常 onPosted 收进面板、
# 不进系统集合）；音乐/下载走各自藏栏分支不进本
# 分支。③药丸续闪守卫（开关 pillLoopGuard）：「一
# 直显示」续闪记名超 10 分钟无新到达刷新、或源
# 通知已不在收纳/时光机栈里，停续闪并清记名。
# 正常路径的判定/解析/状态/渲染一律不动。不做
# P5（规则线上层）。
# ---- 以下沿革见 build988.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v989-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb989-classes /tmp/bb989-dex /tmp/bb989-stubs /tmp/bb989-driver-classes /tmp/bb989-driver-dex && mkdir -p /tmp/bb989-classes /tmp/bb989-dex /tmp/bb989-stubs /tmp/bb989-driver-classes /tmp/bb989-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb989-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb989-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb989-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb989-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb989-driver-classes && $JDK/bin/jar --create --file /tmp/bb989-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb989-driver-dex /tmp/bb989-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb989-classes && $JDK/bin/jar --create --file /tmp/bb989-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb989-dex /tmp/bb989-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb989-apktool && cp -r $APKTOOL_DIR /tmp/bb989-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 989/' /tmp/bb989-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb989-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb989-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb989-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb989-base.apk")
zo = zipfile.ZipFile("/tmp/bb989-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb989-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb989-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb989-unsigned.apk /tmp/bb989-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb989-signed.apk /tmp/bb989-aligned.apk
$BT/apksigner verify --verbose /tmp/bb989-signed.apk
cp /tmp/bb989-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
