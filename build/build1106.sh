# v1106 / 2.5.9 修复（只出测试包、不上线）：①通用
# 皮肤全部不透明（wei 02:33 定版）——六款场景的
# 半透明停靠/叠加逐个按「压该款底色合成」换算成
# 等效不透明色落码（frameIn 六值、曜石矿脉/光晕、
# 月白云层、青岚雾带、深海光柱/水母、睡莲莲叶、
# 星夜银河带全清；星芒/星点闪烁改逐帧 cmOver 亮
# 度合成、alpha 恒 255；边框外圈与药丸描边同
# 口径），场景自身不再带 alpha，透不透只剩
# PanelBg saveLayerAlpha（滑杆）一个口子，0% 必
# 实底；节日支一字未动。②识别结果浮卡（wei
# 02:34/02:35）：任何皮肤下都不套 CardBg——沿纸
# 轮廓描边/压纹/右上角元素装饰（曜石金菱形）全
# 摘，只剩纸本体+柔影（manualFloatBuild 构建期
# 门，面板便签行不走）；唯曜石下纸面回原版（缺
# 省 NotePaperDrawable 暖黄纸）+ 墨回 NOTE_INK，
# 其余皮肤浮卡纸面、曜石皮肤本体规格不动。
# ——— 以下为 v1105 原说明 ———
# v1105 / 2.5.9 修复（只出测试包、不上线）：v1104
# 全审修复——①皮肤键广播目标错写自家包名、投不到
# SystemUI 接收器（选皮/手动皮/撤下/通用互切全不
# 实时、重启 SystemUI 才生效）→ 全部改投
# com.android.systemui（v840 显式投递同款）；图标
# 半截状态随广播修好而消除（图标腿在 App 进程、
# 面板腿在 SystemUI，同一状态双腿同刻收敛，NS/
# MainActivity 启动再兜底对账）；②透明度滑杆落值
# 后直播重挂打开中的面板（通用皮下拖动即见效；
# alpha 语义经全审与基线逐值一致、非公式反转，
# 是值没送达）；③歌词流光边框三处门改判
# effective()（通用皮在场同样退场、还原落
# CommonPillBg）；④选皮页并入节日皮肤区（解锁
# 计算/缩略图/手动选用与收藏页同一套底层状态），
# 入口与页头改称「皮肤」、分区名「通用皮肤」/
# 「节日皮肤」。发送端锚 CommonSkin send -> /
# FestSkin manual send ->（App 侧日志可对账）。
# ——— 以下为 v1104 原说明 ———
# v1104 / 2.5.9 新功能（只出测试包、不上线）：
# wei 2026-12-07 01:43 点头预览 tong-yong-pi-fu-
# she-ji-yu-lan「做吧」——六款通用皮肤落地：
# 曜石（原黑换新设计：深黑+金银矿脉+抛光微光、
# 炭黑便签）/ 月白（原白换新设计：月光皎白+银
# 灰薄云）/ 青岚（层叠青山雾带）/ 深海（光柱
# 气泡水母）/ 睡莲（莫奈池塘莲叶）/ 星夜（银
# 河弯月）。色板与五项规格（面板景/边框/便签/
# 飘浮元素/药丸呼吸灯）逐款照预览 SKINS 表。
# 口径（wei 定版）：通用 ≠ 节日——常驻可选、不
# 锁数值（面板/卡片透明度、圆角等用户滑杆照
# 常生效，PanelBg 对 common 项改读用户值）、
# 不按日期自动上身、不进节日收藏；曜石/月白
# 即原黑/白模式换设计，深浅存储 lightPanelWhite
# 由选中款 lightSide 同步（曜石/深海/星夜=深、
# 月白/青岚/睡莲=浅）；优先级手动节日皮 ＞ 节
# 日窗口自动皮 ＞ 通用皮肤（FestSkin.effective
# 收敛），节日窗口内选任何一款通用 = 退出节日
# 皮（festSkinDismissed 锚账照旧）、撤下后回
# 到选中的通用款；渲染复用 FestSkin 场景/边框/
# 飘元素通道（COMMON 新表 + drawCommonScene/
# drawCommonRim/CommonPillBg），不另起管线；
# 桌面图标通用不换；内容区布局/尺寸/触摸窗口
# 与无皮肤基线逐值一致（药丸 padding 仍钉
# (8,5,10,5)）。入口：设置「面板颜色」原黑/白
# 分段扩成通用皮肤选择行 -> CommonSkinActivity
# （场景缩略 + 当前选中态）；首页节日提示与收
# 藏页文案同步改「选一款通用皮肤即可」。验收
# 锚：切换落日志 CommonSkin -> <id>。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-next/src
SRC=/tmp/bb1106-src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1106-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked). The repo source keeps the formal
# value false; both directions asserted.
rm -rf /tmp/bb1106-src && cp -r $REPO_SRC /tmp/bb1106-src
python3 - <<'PYEOF'
p = "/tmp/bb1106-src/com/chenan/flymebobo/FestSkin.java"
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
rm -rf /tmp/bb1106-classes /tmp/bb1106-dex /tmp/bb1106-stubs /tmp/bb1106-driver-classes /tmp/bb1106-driver-dex && mkdir -p /tmp/bb1106-classes /tmp/bb1106-dex /tmp/bb1106-stubs /tmp/bb1106-driver-classes /tmp/bb1106-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1106-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1106-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1106-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1106-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1106-driver-classes && $JDK/bin/jar --create --file /tmp/bb1106-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1106-driver-dex /tmp/bb1106-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1106-classes && $JDK/bin/jar --create --file /tmp/bb1106-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1106-dex /tmp/bb1106-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1106-apktool && cp -r $APKTOOL_DIR /tmp/bb1106-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1106/' /tmp/bb1106-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1106-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1106-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1106-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1106-base.apk")
zo = zipfile.ZipFile("/tmp/bb1106-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1106-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1106-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1106-unsigned.apk /tmp/bb1106-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1106-signed.apk /tmp/bb1106-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1106-signed.apk
cp /tmp/bb1106-signed.apk "$OUT"
$BT/apksigner verify --print-certs "$OUT" | grep -q "926879cd3f0f1f75c5140fd40d7ab079e63ed1e3d431aa0321ad31f8691c5877" \
  || { echo "ASSERT FAIL: signer SHA-256 mismatch"; exit 1; }
echo "SIGNER SHA-256 OK: 926879cd...5877"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
