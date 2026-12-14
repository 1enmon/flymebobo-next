# v1109 / 2.5.9 修复（只出测试包、不上线）：
# 两件（wei 2026-12-07 03:00-03:05 连定）：
# 一、星夜改默认：通用皮肤没选过（commonSkin 无
# 存储值）时默认生效款改星夜（supersede v1104 按
# lightPanelWhite 回落曜石/月白）；回落时深浅同
# 步按星夜深色侧落（FeatureFlags.load 里 common-
# Skin 为空则内存 lightPanelWhite=false，与选皮
# 同步口径一致）。已存 commonSkin 的用户不受影
# 响。设置「皮肤」行右端当前名与选皮页「使用中」
# 标记都读 FestSkin.commonCurrent()，与新默认自
# 然一致（没选过时显示星夜为使用中）。
# 二、全皮肤 x 全文字面字体可读性总检 + 通用六
# 款面板蒙版（先蒙版、后校准）：
# (a) 蒙版（主方案，wei 03:04）：只上通用六款——
# PanelBg 场景之上、边框之下同 saveLayerAlpha
# 层内压一层均匀膜（深款黑膜/浅款白膜），不新
# 增窗口、不动几何触摸；膜与场景同属不透明合
# 成（膜色实色压实底场景），0% 透明度时整幅仍
# 逐像素实底（v1106 口径不回归）；用户透明度滑
# 杆继续作用于整个合成。膜厚逐款由总检离线算
# 定（Skin.maskAlpha，最薄值使该款最差局部等
# 效底上各面板文字面原始对比 >=3.0，ago 除外
# ——双色板均为 alpha 封顶灰、膜不可治、恒走
# 校准）：青岚白膜 88、睡莲白膜 140，曜石/月
# 白/深海/星夜局部等效底不脱离场景自身范围、
# 厚 0。节日皮本版不压膜（定版不动）。
# (b) 校准引擎收敛：FestSkin.readableInkOn(ink,
# stops, target) 通用引擎（达标逐值不动；半透
# 明先抬 alpha、再朝更有利端点混合保色相方
# 向）；readableOnSkin 按生效皮肤场景停靠算
# （通用款停靠先过蒙版 = 先膜后校准落账；节日
# 款停靠 = 场景渐变两端 + 中点，节日面板文字
# 首次纳入校准）；readableOnCommon 保留签名转
# 调。停靠族：skinStops / noteStops（便签纸面
# 两停）/ pillStops（药丸皮面两停）。
# (c) 接入面：面板五漏斗（lpTitleC 新纳入 4.5；
# lpTextC 5.0 / lpFaintC 4.5 / lpAgoC 4.0 /
# lpLinkC 4.0 不变）；信息卡主墨 + 横屏条主墨
# （!wxBgOn，4.5）；音乐卡歌名/歌词行两处构建
# （4.5，歌手本走 lpTextC）；底条「全部清除」
# 红字（4.0）；长按菜单主/副（4.5/4.0 兜底）；
# 药丸字（通用按 pillStops、节日按场景，4.5；
# 普通/副/歌词胶囊共用标签同口径）+ 忙碌药丸
# 字同规（顺带补齐节日支）；便签全皮肤无豁免
# （wei 03:01）：noteInkC=(255,4.5) 正文、
# noteFaintC=(140,4.0) 落款/垫话（原写死
# argb(140,58,50,38) 不跟皮肤、深纸款隐形，
# 改走漏斗）、次级钮 noteInkCal(179,4.0)；
# 只调墨一侧、纸面设计一律不动，曜石原版纸
# 便签与节日正文墨经总检达标、逐值不动只过
# 检。小签无字面（角标白字红盘为固定设计），
# 时光机列表行本走五漏斗。
# 离线总检（脚本复刻 Java 数学逐值对拍）：44
# 行（通用 6 + 节日 13 + 节气 24 + 基线 1）x
# 10 面全表见交付报告；节日白模式附表另算
# （灾难组合经同一运行时路径收掉）。
# 几何/窗口/触摸零改动（皮肤单纯就是皮肤）；
# 识别浮卡描边/曜石纸面等 v1106/v1107 口径不
# 动；Aicy 识屏退出（v1108）不动。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-next/src
SRC=/tmp/bb1109-src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1109-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked). The repo source keeps the formal
# value false; both directions asserted.
rm -rf /tmp/bb1109-src && cp -r $REPO_SRC /tmp/bb1109-src
python3 - <<'PYEOF'
p = "/tmp/bb1109-src/com/chenan/flymebobo/FestSkin.java"
t = open(p, encoding="utf-8").read()
old = "public static final boolean COLLECTION_ALL_UNLOCKED = false;"
new = "public static final boolean COLLECTION_ALL_UNLOCKED = true;"
assert t.count(old) == 1, "COLLECTION_ALL_UNLOCKED=false not found exactly once in copy"
t = t.replace(old, new)
open(p, "w", encoding="utf-8").write(t)
print("build-time flip OK: COLLECTION_ALL_UNLOCKED=true in build copy")
PYEOF
grep -q "COLLECTION_ALL_UNLOCKED = false" $REPO_SRC/com/chenan/flymebobo/FestSkin.java \
  || { echo "ASSERT FAIL: repo source must keep COLLECTION_ALL_UNLOCKED=false"; exit 1; }

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1109-classes /tmp/bb1109-dex /tmp/bb1109-stubs /tmp/bb1109-driver-classes /tmp/bb1109-driver-dex && mkdir -p /tmp/bb1109-classes /tmp/bb1109-dex /tmp/bb1109-stubs /tmp/bb1109-driver-classes /tmp/bb1109-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1109-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1109-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1109-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1109-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1109-driver-classes && $JDK/bin/jar --create --file /tmp/bb1109-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1109-driver-dex /tmp/bb1109-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1109-classes && $JDK/bin/jar --create --file /tmp/bb1109-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1109-dex /tmp/bb1109-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1109-apktool && cp -r $APKTOOL_DIR /tmp/bb1109-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1109/' /tmp/bb1109-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1109-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1109-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1109-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1109-base.apk")
zo = zipfile.ZipFile("/tmp/bb1109-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1109-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1109-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1109-unsigned.apk /tmp/bb1109-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1109-signed.apk /tmp/bb1109-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1109-signed.apk
cp /tmp/bb1109-signed.apk "$OUT"
$BT/apksigner verify --print-certs "$OUT" | grep -q "926879cd3f0f1f75c5140fd40d7ab079e63ed1e3d431aa0321ad31f8691c5877" \
  || { echo "ASSERT FAIL: signer SHA-256 mismatch"; exit 1; }
echo "SIGNER SHA-256 OK: 926879cd...5877"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
