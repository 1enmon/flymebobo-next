# v1051 / 2.5.9 测试版（只出测试包、不上线）：
# 手机横屏「整高面板」落地，只动 BubbleWindow
# .java，叠在 v1050 树上。预览 landscape-full-
# height-panel-preview.html 已过 wei 目、两点
# 已定（乙案随内容收缩 + 边距叠加 inset 让位）。
#
# wei 定案（逐项）：
# 1) 外框仿 Flyme 游戏空间横屏侧边栏：面板贴
#    其所在侧、高度撑满可用高、上下各留小边
#    距、四角圆角保留；边距与高度运行时按实
#    测可用高比例现算、自适应（参照图数值不
#    写死）；边距口径 = 屏高比例再叠加状态
#    栏/刘海安全区让位（实测 inset 取 max、
#    不相加）。落地：lightLandPanelMarginsPx
#    ——marginTop = max(框高*4%, insetTop)、
#    marginBottom = max(框高*3%, insetBot-
#    tom)；框高/inset 来源：根已落定读根高+
#    根 inset，未落定读窗口度量，再退显示度
#    量。盒顶由 assertLightPanelBoxTopMargin
#    在建盒/cap 的 post/横屏 recap 三处幂等
#    断言成 marginTop（旋转只重建盒内孩子、
#    盒不重建，靠断言跟上方向）；接管前存原
#    topMargin，离开手机横屏原样恢复——竖屏
#    锚小签一字不动。宽度不跟参照，仍走现有
#    面板宽设置，侧距 dp(14) 不动。
# 2) 乙案随内容收缩：lightLandAvailScrollH
#    手机横屏分支换整高框账（框高 - mt - mb
#    - 盒 padding - 全部固定件落定实测高，
#    底条先扣先留不变）；切换点仍在 clamp-
#    LightScrollHPhoneLand：公式高 h <= avail
#    = 内容不足整高、原样返回、盒 WRAP_CON-
#    TENT 按自然高收尾（底条随内容走）；h >
#    avail = 撑满整高、整条向下取整落值，
#    面板总高钉在框高 - mt - mb（整条余量
#    < 1 单位高），不够一整条落零行（v1050
#    口径保留，半条绝不露），大卡整卡同形。
# 3) 内部排布不变：信息卡钉顶（v1050 摘要横
#    屏 2 行保留、不折不藏，本版新增 light-
#    TodayCardView 活引用）、音乐/便签随其
#    下、通知中段、底条沉底。
# 4) v1046 横屏长按菜单页改落中段：手机横屏
#    时信息卡加入原位保留集（与计数行/时光
#    机入口行同列），只藏中段兄弟，页改插列
#    表区的位置（信息卡之下、底条之上）；
#    clampLightLandMenuScroll 同步换整高框
#    账并扣信息卡全高，整条取整/一行兜底沿
#    v1046。平板横屏菜单页沿 v1046 整列切换
#    一字不动。
# 守界：仅非平板手机横屏（lightLandPhone-
# Now，最小边 <600dp）；竖屏一字不动；平板
# 横屏沿 v1045/v1046 老路；呼吸灯横屏落位、
# 场景只读行不受影响。时序沿用 v1049/v1050
# （等落定 + 落定后补算），首次打开即成立、
# 旋转重算。日志锚新增 Light land frame
# （边距接管时），Light land fit(phone) /
# Light land menu fit 沿用（导出日志仍看不
# 到 SystemUI 行，验收以视觉为准）。
# versionName 2.5.9，versionCode 1051。
# ---- v1050 沿革见 build1050.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1051-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1051-classes /tmp/bb1051-dex /tmp/bb1051-stubs /tmp/bb1051-driver-classes /tmp/bb1051-driver-dex && mkdir -p /tmp/bb1051-classes /tmp/bb1051-dex /tmp/bb1051-stubs /tmp/bb1051-driver-classes /tmp/bb1051-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1051-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1051-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1051-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1051-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1051-driver-classes && $JDK/bin/jar --create --file /tmp/bb1051-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1051-driver-dex /tmp/bb1051-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1051-classes && $JDK/bin/jar --create --file /tmp/bb1051-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1051-dex /tmp/bb1051-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1051-apktool && cp -r $APKTOOL_DIR /tmp/bb1051-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1051/' /tmp/bb1051-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1051-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1051-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1051-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1051-base.apk")
zo = zipfile.ZipFile("/tmp/bb1051-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1051-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1051-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1051-unsigned.apk /tmp/bb1051-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1051-signed.apk /tmp/bb1051-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1051-signed.apk
cp /tmp/bb1051-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
