# v1052 / 2.5.9 测试版（只出测试包、不上线）：
# 手机横屏通知区展开口径修正，只动 Bubble-
# Window.java，叠在 v1051 树上。
#
# wei 真机 v1051 后定新口径（逐字）：「有几
# 条展开几条」「最高到屏幕下面」。病症：横屏
# 栈里有 2 条通知、面板只露 1 条——旧公式的
# 行数预算（基础行数 − 音乐/便签/分页扣减、
# 夹 [1,5]）在没到屏高上限时就先把视口砍短。
#
# 改法（仅非平板手机横屏 lightLandPhoneNow
# 且非时光机；平板/竖屏一字不动）：
# 1) lightNotifCardHeight 头部加 v1052 分
#    支：视口定高与公式行数预算脱钩，改按在
#    场内容实测总高——顶层孩子逐个显式实测
#    求和（lightRowsVisibleHeight 全量，跳
#    内嵌菜单）。有几条算几条；折叠簇收起按
#    簇头行计入（抽屉不在列），展开时抽屉入
#    列、重建重算带上抽屉全高；大卡同理按在
#    场张数实测总高（和减一份尾间隔、与公式
#    同形），并回填 lightRowUnitH 供夹取整
#    条取整（普通模式同样回填单位高）。本档
#    不再刷新预算字段（lightBudgetCardRows
#    等只剩日志参考意义）；lightNotifVisible-
#    Count 的几何日志计数仍走预算口径、非视
#    口写手，未动。
# 2) applyLightScrollCap 的普通行路径在手
#    机横屏同样回 lightNotifCardHeight 收口
#    （与 cap 的 post 同一账），不再另算预算
#    行数——免得菜单增删重算把视口砍回预算
#    值；量不到高回 -1 走既有重试。
# 3) 夹取侧全保留：总高回主链过 clampLight-
#    ScrollHPhoneLand——≤ 整高框 avail 原样
#    （面板随内容长高/收缩），超 avail 才整
#    条向下取整、区内滚动、半条不露、连一整
#    条都装不下落零行；底条在 avail 账里先
#    扣先留不变；整高框与边距公式（v1051）
#    不变；固定件（信息卡/音乐/便签）仍按实
#    测先入账。时序沿用（等落定 + 补算、旋
#    转重算）。
# versionName 2.5.9，versionCode 1052。
# ---- v1051 沿革见 build1051.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1052-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1052-classes /tmp/bb1052-dex /tmp/bb1052-stubs /tmp/bb1052-driver-classes /tmp/bb1052-driver-dex && mkdir -p /tmp/bb1052-classes /tmp/bb1052-dex /tmp/bb1052-stubs /tmp/bb1052-driver-classes /tmp/bb1052-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1052-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1052-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1052-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1052-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1052-driver-classes && $JDK/bin/jar --create --file /tmp/bb1052-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1052-driver-dex /tmp/bb1052-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1052-classes && $JDK/bin/jar --create --file /tmp/bb1052-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1052-dex /tmp/bb1052-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1052-apktool && cp -r $APKTOOL_DIR /tmp/bb1052-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1052/' /tmp/bb1052-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1052-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1052-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1052-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1052-base.apk")
zo = zipfile.ZipFile("/tmp/bb1052-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1052-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1052-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1052-unsigned.apk /tmp/bb1052-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1052-signed.apk /tmp/bb1052-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1052-signed.apk
cp /tmp/bb1052-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
