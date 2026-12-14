# v1111 / 2.5.9 测试包（不出正式版）：
# 通用皮肤整线回退——wei 2026-12-07 03:42–03:43
# 连下两令「全部退回吧」「退回黑白皮肤」。皮肤系
# 统回到 v1104 之前：只有黑/白两模式 + 节日皮肤
# 系统（v1073–v1083 原样）。
# 拆：FestSkin 的 COMMON 注册/六款场景/Common-
# PillBg/蒙版（maskAlpha 压膜）/文字校准引擎
# （readableOn*/readableInkOn）/effective() 通用
# 支全拆；CommonSkinActivity 选皮页整页删；设
# 置 v1105 合并的「皮肤」页拆回「面板颜色」黑/
# 白分段（SegControl + 黑色模式/白色模式原名，
# v1103 曜石/月白改名一并退）；星夜默认作废
# （回落 lightPanelWhite 二模式）；v1106 浮卡
# 曜石原版纸+全局去描边、v1107 忙碌药丸通用支、
# v1109 便签墨校准、v1105 歌词流光 effective()
# 门一并回退到 v1108 前行为；v1110 皮肤字体体
# 检页整页拆除（入口/Activity/manifest/搜索/
# FestSkin 亮度出口）。
# 存量迁移：FeatureFlags.load 检出 commonSkin
# 残值时一次性按其深/浅归属对齐 lightPanel-
# White（深→黑、浅→白）并摘键，此后不再读。
# 明确保留：v1103 药丸 padding 钉回基线
# (8,5,10,5)；v1105 广播包名修复（FEATURE_
# TOGGLE 改投 com.android.systemui，含 light-
# PanelStyle 支的当场重挂）；v1108 识屏自动退
# 出；节日皮肤系统本体与呼吸灯色原口径（节日
# 接管、平时自选色）。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-next/src
SRC=/tmp/bb1111-src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1111-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked). The repo source keeps the formal
# value false; both directions asserted.
rm -rf /tmp/bb1111-src && cp -r $REPO_SRC /tmp/bb1111-src
python3 - <<'PYEOF'
p = "/tmp/bb1111-src/com/chenan/flymebobo/FestSkin.java"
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
rm -rf /tmp/bb1111-classes /tmp/bb1111-dex /tmp/bb1111-stubs /tmp/bb1111-driver-classes /tmp/bb1111-driver-dex && mkdir -p /tmp/bb1111-classes /tmp/bb1111-dex /tmp/bb1111-stubs /tmp/bb1111-driver-classes /tmp/bb1111-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1111-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1111-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1111-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1111-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1111-driver-classes && $JDK/bin/jar --create --file /tmp/bb1111-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1111-driver-dex /tmp/bb1111-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1111-classes && $JDK/bin/jar --create --file /tmp/bb1111-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1111-dex /tmp/bb1111-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1111-apktool && cp -r $APKTOOL_DIR /tmp/bb1111-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1111/' /tmp/bb1111-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1111-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1111-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1111-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1111-base.apk")
zo = zipfile.ZipFile("/tmp/bb1111-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1111-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1111-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1111-unsigned.apk /tmp/bb1111-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1111-signed.apk /tmp/bb1111-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1111-signed.apk
cp /tmp/bb1111-signed.apk "$OUT"
$BT/apksigner verify --print-certs "$OUT" | grep -q "926879cd3f0f1f75c5140fd40d7ab079e63ed1e3d431aa0321ad31f8691c5877" \
  || { echo "ASSERT FAIL: signer SHA-256 mismatch"; exit 1; }
echo "SIGNER SHA-256 OK: 926879cd...5877"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
