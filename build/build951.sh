#!/bin/bash
# v951 / 2.5.6（只出测试包、不上线）：基线=
# v950 工作树（内容=v950 全部 + 本条）。纯诊断
# 版：只给网络歌词抓取链加日志、不改任何行为
# （wei 反馈网络歌词没了；NS 日志实查全天歌词
# 全是 src=player、0 条 src=net，一次抓取回空
# 而全链静默无从判读）。统一前缀「Lyric net」：
# maybeFetchNetworkLyrics 每个 return 打原因
# （lyricNet 关/正在抓/同 key 已抓/已有缓存
# 词）+ fetch start（歌名/歌手/时长）；
# fetchNetworkLyrics 打 cache hit / cache
# stale（残缓存覆盖度不足重抓）/ stale cache
# fallback + 总结行 fetch done result=
# lrclib|netease|qq|cache|ai|EMPTY；
# applySyncedLrc 每个 return false 写拒因到
# lastLrcReject（null/empty/时长差/无有效行/
# 异常），三个 try* 与 tryAiLyrics 在调用点
# 回读打「apply rejected（拒因）」，并各打
# HTTP 无响应/无匹配/空词/异常/成功（源+行
# 数）；tryAiLyrics 补入口行与结果行（无
# Key 只打状态码，日志不带 Key 内容）。其余
# 一律不动。不 commit/push。其下为 v950
# 沿革说明——
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v951-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb951-classes /tmp/bb951-dex /tmp/bb951-stubs /tmp/bb951-driver-classes /tmp/bb951-driver-dex && mkdir -p /tmp/bb951-classes /tmp/bb951-dex /tmp/bb951-stubs /tmp/bb951-driver-classes /tmp/bb951-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb951-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb951-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb951-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb951-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb951-driver-classes && $JDK/bin/jar --create --file /tmp/bb951-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb951-driver-dex /tmp/bb951-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb951-classes && $JDK/bin/jar --create --file /tmp/bb951-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb951-dex /tmp/bb951-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb951-apktool && cp -r $APKTOOL_DIR /tmp/bb951-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 951/' /tmp/bb951-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb951-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb951-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb951-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb951-base.apk")
zo = zipfile.ZipFile("/tmp/bb951-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb951-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb951-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb951-unsigned.apk /tmp/bb951-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb951-signed.apk /tmp/bb951-aligned.apk
$BT/apksigner verify --verbose /tmp/bb951-signed.apk
cp /tmp/bb951-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
