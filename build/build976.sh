#!/bin/bash
# v976 / 2.5.6（只出测试包、不上线）：基线=v975 工作树
# （含 v960 供血灯 + v961 自用 99h + v962 识图结构定位
# + v963 审计修复 + v964 识图失败便签 + v965 类路线 +
# v966 克隆供体换芯 + v967 RobotTool 形状解析 U +
# v968 识字取字多腿 + v969 流转/呼吸周期/歌词渐变 +
# v970 歌词流光边框/呼吸灯变色 + v971 天气链逐腿兜底 +
# v972 小节改名「超级Aicy供血」+ v973 首开关改名
# 「超级Aicy换供血」+ v974 大类头「超级Aicy」折叠层 +
# v975 更新后自动收尾 AutoSetup，全部原样保留）。
# ⚠ 本包仍含 v961 自用 99h（QQFreeMode TARGET 99h /
# MAX_ATTEMPTS 350 只进 wei 自用线，正式提交/发版前须按
# build/qqfree-99h-selfuse.patch 剥离）。
# 本版只修天气链（MorningReceiver，wei 令精确到街区）：
# v975 真机实锤死因——兜底城市串是「重庆市江北区」，
# Open-Meteo geocoding 对它根本不回 results 字段，现行
# getJSONArray("results") 直接抛 JSONException 整链死。
# ① geocode 容错：无 results/空 = 无匹配回 null 打
# no match，不再整链死。② 查名归一化：原串→市级
# （…市）→裸市名逐级试（cityNameLevels）。③ 名字→
# 坐标解析链（精度优先序）：原串 prefs 缓存 →
# Nominatim 按名解析区县全名（新 nominatimSearch-
# LatLon，免费无 Key，只做名字→坐标）→ Open-Meteo
# geocode 逐级 → 内置表（归一名相等/互相包含命中，
# builtinLatLon）；命中落缓存（剥级命中同时落原串）。
# ④ 链上每腿 try/skip 全打日志；腿③只用设置城市且
# 腿①已是城市兜底时复用目标（不再同串 geocode 两
# 遍）；腿④缓存名先归一化+内置、再完整解析；手动
# 城市模式路径补 mode=city 自报行。⑤ auto 新鲜度
# 6h→24h 并打 last-known age 日志。⑥ auto 标签街区
# 级：Geocoder thoroughfare/featureName 拼「市+街
# 区」，只到区县时 Nominatim reverse zoom=18
# （nominatimStreet：suburb/neighbourhood/road/
# quarter）补一腿；LABEL_VER 937→976 旧标签缓存作
# 废；标签只显示、绝不回流当查询城市。天气数据源仍
# Open-Meteo forecast、节流与缓存口径不变。
# driver-dex 清单未变。不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v976-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb976-classes /tmp/bb976-dex /tmp/bb976-stubs /tmp/bb976-driver-classes /tmp/bb976-driver-dex && mkdir -p /tmp/bb976-classes /tmp/bb976-dex /tmp/bb976-stubs /tmp/bb976-driver-classes /tmp/bb976-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb976-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb976-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb976-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb976-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb976-driver-classes && $JDK/bin/jar --create --file /tmp/bb976-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb976-driver-dex /tmp/bb976-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb976-classes && $JDK/bin/jar --create --file /tmp/bb976-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb976-dex /tmp/bb976-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb976-apktool && cp -r $APKTOOL_DIR /tmp/bb976-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 976/' /tmp/bb976-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb976-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb976-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb976-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb976-base.apk")
zo = zipfile.ZipFile("/tmp/bb976-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb976-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb976-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb976-unsigned.apk /tmp/bb976-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb976-signed.apk /tmp/bb976-aligned.apk
$BT/apksigner verify --verbose /tmp/bb976-signed.apk
cp /tmp/bb976-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
