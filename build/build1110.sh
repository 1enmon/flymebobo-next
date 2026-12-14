# v1110 / 2.5.9 验收工具（只出测试包、不上线）：
# 「皮肤字体体检」——wei 2026-12-07 03:04 点定
# （「你想个办法」后 Kai 提的方案、03:05 连同蒙
# 版方案一并「做吧」；蒙版本体已在 v1109 落地，
# 本版只做体检页）。不再靠人眼看截图判字体可读
# 性：App 内新增 SkinFontCheckActivity（入口在
# 设置「数据与关于」卡、节日皮肤收藏行下方），
# 把全部皮肤（通用 6 + 节日 37 + 基线黑/白 = 45
# 款）逐款真渲染采样：
# · 面板用 FestSkin.PanelBg 本体离屏画 Bitmap
#   （场景+蒙版+边框同一绘制路径、Skin 参数化入
#   参、不切换用户当前皮肤），各文字面按面板布
#   局规格落位矩形采样像素亮度分布、按墨色明暗
#   取不利分位（亮字 P90/暗字 P10）与实际渲染墨
#   色（BubbleWindow 漏斗原色过 readableInkOn
#   校准、逐值同源）算 WCAG 对比；面板高内容驱
#   动、真落位离屏拿不到，面板面一律标「近似采
#   样」不假装真落位。
# · 药丸（CommonPillBg/PillSceneBg 本体）与便
#   签（notePaperFor 同公式画纸）是自包含面，
#   真采样不标近似。
# · 节日款面板/药丸字分黑/白两套底层色板各算
#   （覆盖不改底层模式、两套都是真机组合），取
#   差者记账并注明翻车色板。
# · 通用款 PanelBg 读用户面板不透明%——体检量
#   皮肤本身：渲染六款期间把 App 进程内 light-
#   PanelStyle 的不透明% 临时置 100、finally 逐
#   值恢复（真面板在 SystemUI 进程、不受影响）；
#   除此一处外无全局状态改动。
# · 判定目标沿 v1109（正文 5.0 / 标题·信息卡·
#   底条·药丸·便签正文 4.5 / 时间·链接·红字·
#   便签次级 4.0）；页面按皮肤分组只列不达标
#   项、全达标一行带过，页头总览；摘要落 File-
#   Log 锚「SkinFontCheck total=45 fail=N」+ 每
#   条 fail 明细行。只读体检、不改任何颜色。
# FestSkin 仅加两个纯出口（luminanceOf/
# contrastOf 转调既有私有 WCAG 数学，保证体检
# 与校准同尺）；MainActivity 仅加入口行 + 搜
# 索条目；manifest 加一行 Activity 声明。
# 几何/窗口/触摸零改动；v1109 校准与蒙版、
# v1106/v1107 便签口径、v1108 识屏退出均不动。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-next/src
SRC=/tmp/bb1110-src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1110-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked). The repo source keeps the formal
# value false; both directions asserted.
rm -rf /tmp/bb1110-src && cp -r $REPO_SRC /tmp/bb1110-src
python3 - <<'PYEOF'
p = "/tmp/bb1110-src/com/chenan/flymebobo/FestSkin.java"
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
rm -rf /tmp/bb1110-classes /tmp/bb1110-dex /tmp/bb1110-stubs /tmp/bb1110-driver-classes /tmp/bb1110-driver-dex && mkdir -p /tmp/bb1110-classes /tmp/bb1110-dex /tmp/bb1110-stubs /tmp/bb1110-driver-classes /tmp/bb1110-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1110-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1110-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1110-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1110-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1110-driver-classes && $JDK/bin/jar --create --file /tmp/bb1110-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1110-driver-dex /tmp/bb1110-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1110-classes && $JDK/bin/jar --create --file /tmp/bb1110-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1110-dex /tmp/bb1110-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1110-apktool && cp -r $APKTOOL_DIR /tmp/bb1110-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1110/' /tmp/bb1110-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1110-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1110-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1110-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1110-base.apk")
zo = zipfile.ZipFile("/tmp/bb1110-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1110-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1110-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1110-unsigned.apk /tmp/bb1110-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1110-signed.apk /tmp/bb1110-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1110-signed.apk
cp /tmp/bb1110-signed.apk "$OUT"
$BT/apksigner verify --print-certs "$OUT" | grep -q "926879cd3f0f1f75c5140fd40d7ab079e63ed1e3d431aa0321ad31f8691c5877" \
  || { echo "ASSERT FAIL: signer SHA-256 mismatch"; exit 1; }
echo "SIGNER SHA-256 OK: 926879cd...5877"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
