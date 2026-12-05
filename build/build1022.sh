# v1022 / 2.5.8 测试版第四包（只出测试包、不上线）：
# 修功耗统计剩余漏记（wei 日志 BubbleNotify_24 +
# 16:59 截图实锤：App 进程四漏斗全活，panel/
# vCnt/vMs 恒 0、累计 total 全 0、dl 恒 0）：
# ① SystemUI 的账落不了盘——notePanel/noteVoice
# 只在 SystemUI 进程跑，而 SystemUI 对全部共享
# 文件路径都被 SELinux 挡（FileLog 四路对它恒
# 零行、v994 类头注早有实证），v1020 三候选目录
# 对它逐处全败、增量永远困在它内存里，失败 err
# 又走 FileLog 同样 invisible。改：非 App 进程
# 不写文件，flush 整行增量改走广播中继
# (ACTION_STATS，与 ACTION_AICY_LOG 同路) 给
# NS，NS 接收器 (ensureAgentSwapPusher) 并进
# App 进程计数后走原文件路落盘 + merged 日志
# 留证；每份增量只走一条路不双计。
# ② 累计恒 0——journalDayOf 文件名总长写死 30、
# 真实名长 28，校验永假恒 null，readTotal 认
# 不出任何 journal、fold 也从未跑过。改按前
# 缀/后缀长度切分。
# ③ 下载恒 0——NS 对同一帖先 trackSpeed（内部
# getOrCreate 先建条目）后 onFrame，onFrame 的
# !containsKey 新 key 判定恒假。DownloadTracker
# .Frame 加 framed 标记，首个真帧才记一次。
# ④ armed/首记日志提到每个 note* 入口第一行
# （try 之前），入口异常另留每进程每入口一次的
# note err（不吃节流）。
# 面板埋点已逐路对位：边缘呼出/点签/点药丸三入
# 口全收敛到 showLightPanelInternal 的 addView
# 成功点，位置无误，坏的只是落盘（见①）。
# 其余口径不动（系数、页面、追加 journal、三目
# 录聚合、识字两修、机器人）。
# versionName 2.5.8，versionCode 1022。
# ---- v1021 沿革见 build1021.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1022-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1022-classes /tmp/bb1022-dex /tmp/bb1022-stubs /tmp/bb1022-driver-classes /tmp/bb1022-driver-dex && mkdir -p /tmp/bb1022-classes /tmp/bb1022-dex /tmp/bb1022-stubs /tmp/bb1022-driver-classes /tmp/bb1022-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1022-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1022-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1022-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1022-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1022-driver-classes && $JDK/bin/jar --create --file /tmp/bb1022-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1022-driver-dex /tmp/bb1022-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1022-classes && $JDK/bin/jar --create --file /tmp/bb1022-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1022-dex /tmp/bb1022-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1022-apktool && cp -r $APKTOOL_DIR /tmp/bb1022-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1022/' /tmp/bb1022-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1022-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1022-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1022-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1022-base.apk")
zo = zipfile.ZipFile("/tmp/bb1022-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1022-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1022-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1022-unsigned.apk /tmp/bb1022-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1022-signed.apk /tmp/bb1022-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1022-signed.apk
cp /tmp/bb1022-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
