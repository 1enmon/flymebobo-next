# v1020 / 2.5.8 测试版第二包（只出测试包、不上线）：
# 修 v1019 功耗统计落盘 EACCES。wei 真机日志
# BubbleNotify_21 v1019 段实锤：记账漏斗已通
# （23:28:26 测试通知 Posted 后 5ms 触发落盘），
# 但落盘当场失败——flush err 的进程名是
# com.chenan.flymebobo（跑 NS 与设置页的 App 进
# 程本体）：它在 /sdcard/flymebobo 里新建当日
# journal 被 FUSE 拒（目录由别的 uid 建、跨 uid
# 新建不放行），而同进程写早已存在的设置文件却
# 一直 save ok——能续写旧文件、不能建新文件。
# 本版照 FileLog 的多路打法修（只动 PowerStats
# 落盘/读取与三处预建调用点，其余 v1019 口径不
# 动）：① 候选目录三处（DIR_PUBLIC → App 专属
# 外部目录 EXT_DIR → /data/local/tmp），落盘逐
# 处 mkdirs+追加试写、第一处成功即用并缓存（一
# 行只落一处防重复计），全败才加回增量且 err 点
# 名目录+pid/proc，各进程独立选路互不连累；②
# App 进程预建当日 journal/base 空文件
# （ensureTodayFiles，MainActivity.onCreate /
# NS onListenerConnected / 统计页 onCreate 三处
# 调用），能建的目录里其他进程只追加不新建；③
# 读侧跨三处聚合，fold 改按目录各自折、clearAll
# 扫三处；④ armed 零命中一并修：时序与「装后监
# 听重连回放 burst 在日志轮转前打掉 armed、err
# 被 60 秒节流压住」吻合，一发性行本就脆——
# flush 成功/失败行恒带 pid+proc，每进程首次落
# 盘另补 armed via=flush（走已证能落地的路）。
# versionName 2.5.8，versionCode 1020。
# ---- v1019 沿革见 build1019.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1020-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1020-classes /tmp/bb1020-dex /tmp/bb1020-stubs /tmp/bb1020-driver-classes /tmp/bb1020-driver-dex && mkdir -p /tmp/bb1020-classes /tmp/bb1020-dex /tmp/bb1020-stubs /tmp/bb1020-driver-classes /tmp/bb1020-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1020-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1020-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1020-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1020-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1020-driver-classes && $JDK/bin/jar --create --file /tmp/bb1020-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1020-driver-dex /tmp/bb1020-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1020-classes && $JDK/bin/jar --create --file /tmp/bb1020-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1020-dex /tmp/bb1020-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1020-apktool && cp -r $APKTOOL_DIR /tmp/bb1020-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1020/' /tmp/bb1020-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1020-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1020-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1020-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1020-base.apk")
zo = zipfile.ZipFile("/tmp/bb1020-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1020-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1020-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1020-unsigned.apk /tmp/bb1020-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1020-signed.apk /tmp/bb1020-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1020-signed.apk
cp /tmp/bb1020-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
