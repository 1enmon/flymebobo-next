# v1036 / 2.5.8 测试版（只出测试包、不上线）：
# 连发折叠按 B 抽屉式落地（预览 burst-fold-
# redesign-preview 定稿，wei 口径优先）：全
# 部改动在 BubbleWindow——
# ① 头行重写：单行横栏 = 图标 28dp（与普通
# 行同）+ 应用名 +「N 条消息」弱化计数 + 簇
# 内 distinct 标签并列（≤3、更多收「+」，判
# 定走新助手 lightRowTagKey、与 buildLight
# Row 一处口径，buildLightRow 的内联判定同
# 步收口到该助手）+ 右端时间。头行大小与普
# 通通知行一样：内距 (6,7,6,7) 同普通行、高
# 钉普通行单位高（重建时探针实测 lightBurst
# UnitH、量不到自然高兜底）。不要箭头——∨/∧
# 整行不出现，整行点击开合（手势判定未动）。
# v1026 旧头行（34dp 图标+计数拼名+预览半露
# +箭头）整套退役。
# ② 明细换抽屉：buildLightBurstDrawer 新建
# ——带底色描边容器（深面白 .045/.07、白面
# 镜像同档 alpha、圆角 14dp、左缩进 14dp），
# 明细逐条走 buildLightRow 全规格（chip 随
# 「标签位置」开关、跑马灯同口径、手势全
# 套）；v1026 轻量明细行（无标/不滚/一行硬
# 挤）删除。明细左滑单清在抽屉内、不穿透；
# 长按菜单按父容器插入、天生落抽屉内。
# lightRowsCount 配套改账：抽屉按内部真实行
# 数记（与 v1026 逐行入列同账，菜单在抽屉内
# 时同样不记）。
# ③ 展开状态改锚：burstClusterId 改为应用+
# 簇首条（最老成员）key——新消息只往最新端
# 长、id 不变，展开中的簇不被新消息打断回
# 折（预览问题 8 修法）；簇首条被清才换代。
# ④ 收纳档簇（AppRules.modeFor==EDGE）：头
# 行与抽屉整簇压暗 0.62 + 头行「收纳」小注
# （细描边小字，新增标识）；药丸侧汇总不
# 变；大卡/只读不折叠不变。
# ⑤ 展开动画：预览建议的抽屉高度滑出与全量
# 重建机制冲突（重建即换新滚动层、cap 同步
# 重算高），按 wei 口径以不跳位为准——实际
# 做法是点按展开一路给抽屉挂视觉入场（淡入
# + 自头行下 8dp 轻滑、220ms，只动视觉不动
# 布局），其余路径重建的抽屉静态出现。
# versionName 2.5.8，versionCode 1036。
# ---- v1035 沿革见 build1035.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1036-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1036-classes /tmp/bb1036-dex /tmp/bb1036-stubs /tmp/bb1036-driver-classes /tmp/bb1036-driver-dex && mkdir -p /tmp/bb1036-classes /tmp/bb1036-dex /tmp/bb1036-stubs /tmp/bb1036-driver-classes /tmp/bb1036-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1036-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1036-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1036-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1036-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1036-driver-classes && $JDK/bin/jar --create --file /tmp/bb1036-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1036-driver-dex /tmp/bb1036-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1036-classes && $JDK/bin/jar --create --file /tmp/bb1036-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1036-dex /tmp/bb1036-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1036-apktool && cp -r $APKTOOL_DIR /tmp/bb1036-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1036/' /tmp/bb1036-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1036-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1036-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1036-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1036-base.apk")
zo = zipfile.ZipFile("/tmp/bb1036-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1036-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1036-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1036-unsigned.apk /tmp/bb1036-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1036-signed.apk /tmp/bb1036-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1036-signed.apk
cp /tmp/bb1036-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
