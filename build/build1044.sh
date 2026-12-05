# v1044 / 2.5.8 测试版（只出测试包、不上线）：
# 大卡模式整体重新设计落地（wei 点定、bigcard-
# fold-preview 八节定稿；三个待定点按预览呈现
# 的默认取：簇头 A 不带预览 / 同屏甲整屏滚动 /
# 标题不滚省略）。全部改动只在 BubbleWindow。
#
# 1) 卡本体新规格（照预览解剖节）：图标 50→
#    40dp、顶对齐（v903 图标/文字块互相居中退
#    役）；meta 行只放应用名（12sp 弱色不加
#    粗）+ 时间（正文前档 11.5sp 在行尾；右端
#    档 meta 只有应用名、时间去尾列）；标题
#    16.5sp 粗体独占一行、不滚（跑马灯退役、
#    超长省略）；正文改固定两行窗（新
#    buildLightBigBody：14sp、行距 1.5、min/
#    maxLines 同钉 2 行、不足两行也占满）——
#    v900 的 BigBodyView 纵滚窗退役（类保留未
#    再实例化）；无正文也挂空窗，全卡等高靠
#    构造恒立；卡高改自然高（v900 单位×2 显
#    式高退役，纵向内距回到 11dp），lightBig-
#    CardH 改为探针实测的单卡自然高（不含
#    margin）、只供视口公式取数；卡面仍走共
#    享滑杆公式（无独立卡底，v906 口径不变）。
#    注：预览 prose 写卡高约 96dp，其自家 CSS
#    元素规格（内距 11×2 + meta/标题/两行正
#    文）逐项相加约 106dp——本版逐项照元素规
#    格落，成高以真机实测为准。
# 2) 标签归一（修双标重影）：双标产生点钉死
#    ——右端档大卡行有两枚 chip：meta 行内嵌
#    一枚（v1035 条件 tagTail || !hasBody 经
#    buildTagChipSized 放大块）+ 行尾共享尾列
#    又一枚（buildTagChip 普通块），时间也各
#    一份（meta bigTime + 尾列 tailTime），两
#    枚错位叠印即 wei 23:34 截图的重影。本版
#    meta 永不放 chip、右端档 meta 也不放时
#    间——大卡标签只剩正文首（正文前档、大卡
#    放大块）与尾列（右端档、共享尾列路径）
#    两处落点，判定走 lightRowTagKey、工厂走
#    buildTagChip 家族、位置/样式跟随设置，
#    与普通行同口径，大卡不再自带标签。
# 3) 同应用折叠接入大卡：rebuildLightPanel-
#    Rows 的簇判定去掉 !lightBigCardMode() 排
#    除（判定/展开锚/开关 burstMerge 与普通行
#    一套）；簇头新 buildLightBurstHeaderRow-
#    Big（A 版：40dp 图标 + 应用名 +「N 条消
#    息」计数（数字 #0D9F8A 粗体）+ 最新时
#    间，次行 distinct 标 ≤3+「+」，收纳簇压
#    暗 0.62+「收纳」小注，手势共用普通头行
#    的 attachLightBurstHeaderGestures）；展
#    开抽屉复用 buildLightBurstDrawer（明细 =
#    buildLightRow 大卡全规格），大卡明细在
#    抽屉内清零底 margin 贴排；同屏处理取甲
#    ——视口仍走 lightNotifCardHeight 大卡公
#    式（张数 ×（卡高+间隔）− 间隔），展开总
#    高超了就整屏滚，不做簇内嵌套滚动。
# 普通行（非大卡）一字未动；大卡/普通模式切
# 换的现有广播链未碰。
# 基线注记：工作树含已落地的 v1043 定宽块工
# 厂（buildTagChipSized 38×19 / 大卡 42×21，
# 中断的 v1043 代理已把代码与 build1043.sh 落
# 完、APK 亦已出），本版叠其上、不动其几何。
# versionName 2.5.8，versionCode 1044。
# ---- v1043 沿革见 build1043.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1044-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1044-classes /tmp/bb1044-dex /tmp/bb1044-stubs /tmp/bb1044-driver-classes /tmp/bb1044-driver-dex && mkdir -p /tmp/bb1044-classes /tmp/bb1044-dex /tmp/bb1044-stubs /tmp/bb1044-driver-classes /tmp/bb1044-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1044-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1044-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1044-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1044-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1044-driver-classes && $JDK/bin/jar --create --file /tmp/bb1044-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1044-driver-dex /tmp/bb1044-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1044-classes && $JDK/bin/jar --create --file /tmp/bb1044-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1044-dex /tmp/bb1044-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1044-apktool && cp -r $APKTOOL_DIR /tmp/bb1044-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1044/' /tmp/bb1044-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1044-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1044-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1044-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1044-base.apk")
zo = zipfile.ZipFile("/tmp/bb1044-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1044-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1044-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1044-unsigned.apk /tmp/bb1044-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1044-signed.apk /tmp/bb1044-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1044-signed.apk
cp /tmp/bb1044-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
