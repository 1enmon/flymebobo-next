# v1103 / 2.5.9 修复（只出测试包、不上线）：
# wei 2026-12-07 01:34 新规矩 + 总原则——「换
# 了皮肤不要改变原来触摸窗口大小」「皮肤单纯
# 就是皮肤」：皮肤只许改变外观，窗口尺寸/触
# 摸/手势/布局几何/行为时序等非视觉差异一律
# 算 bug。本版全量审计皮肤相关窗口后只揪出
# 一处违规：applyFestDotAndPill 皮肤期把边缘
# 药丸 padding 由基线 (8,5,10,5) 加厚到
# (13,11,21,9)，药丸列实测高 +10dp、宽
# +16dp，WRAP_CONTENT 的呼吸灯根窗（可触
# 摸）跟着长、可触区（InternalInsets 并集）
# 与手势豁免区同步漂移，切换瞬间还跳一帧。
# 修法：皮肤期 padding 钉回基线逐值，
# PillSceneBg 全部 bounds 相对绘制、原盒内
# 照常画。其余窗口逐个核过均一致：光晕窗
# 84x170 恒定且 NOT_TOUCHABLE（皮肤期强制在
# 场属规则明许的穿透绘制窗）、撒雪窗 v1092
# 独立穿透窗、面板窗恒 MATCH_PARENT（PanelBg
# 只换背景、无 getPadding 覆写）、角挂件/
# 页头徽 clickable=false 的窗内子视图、忙碌
# 药丸 OuterSkinBg 同 bounds 无 intrinsic/
# padding 覆写、便签纸面只换 drawable 参数、
# 标签 chip 三档共用定宽几何（强制 sat 只改
# 色）、飘层粒子只换形态/颜色。
# 附带 wei 同日定的普通皮肤改名（只改显示
# 名、键/值/逻辑不动）：黑 -> 曜石、白 ->
# 月白。改了 4 处文案：设置面板颜色分段
# 「黑色模式/白色模式」->「曜石模式/月白模
# 式」；首页节日皮肤提示「切换一次黑白模
# 式」->「切换一次曜石/月白模式」；收藏页
# 状态条与启用 Toast 的「切一次黑/白模式」
# ->「切一次曜石/月白模式」。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-next/src
SRC=/tmp/bb1103-src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1103-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked). The repo source keeps the formal
# value false; both directions asserted.
rm -rf /tmp/bb1103-src && cp -r $REPO_SRC /tmp/bb1103-src
python3 - <<'PYEOF'
p = "/tmp/bb1103-src/com/chenan/flymebobo/FestSkin.java"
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
rm -rf /tmp/bb1103-classes /tmp/bb1103-dex /tmp/bb1103-stubs /tmp/bb1103-driver-classes /tmp/bb1103-driver-dex && mkdir -p /tmp/bb1103-classes /tmp/bb1103-dex /tmp/bb1103-stubs /tmp/bb1103-driver-classes /tmp/bb1103-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1103-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1103-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1103-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1103-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1103-driver-classes && $JDK/bin/jar --create --file /tmp/bb1103-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1103-driver-dex /tmp/bb1103-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1103-classes && $JDK/bin/jar --create --file /tmp/bb1103-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1103-dex /tmp/bb1103-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1103-apktool && cp -r $APKTOOL_DIR /tmp/bb1103-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1103/' /tmp/bb1103-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1103-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1103-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1103-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1103-base.apk")
zo = zipfile.ZipFile("/tmp/bb1103-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1103-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1103-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1103-unsigned.apk /tmp/bb1103-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1103-signed.apk /tmp/bb1103-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1103-signed.apk
cp /tmp/bb1103-signed.apk "$OUT"
$BT/apksigner verify --print-certs "$OUT" | grep -q "926879cd3f0f1f75c5140fd40d7ab079e63ed1e3d431aa0321ad31f8691c5877" \
  || { echo "ASSERT FAIL: signer SHA-256 mismatch"; exit 1; }
echo "SIGNER SHA-256 OK: 926879cd...5877"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
