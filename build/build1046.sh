# v1046 / 2.5.8 测试版（只出测试包、不上线）：
# 横屏长按菜单按预览 C 案（整列切换）落地。全部
# 改动只在 BubbleWindow。
#
# 口径（wei 点定 C 案，预览 landscape-longpress-
# preview.html 定稿）：
# 1) 仅横屏：toggleLightInlineMenu 按
#    lightLandscapeNow() 分流，横屏长按（通知行/
#    码卡）走 showLightLandMenuPage，竖屏内嵌展开
#    一字不动。
# 2) 整列切换的手法：不拆视图——盒内底条（计数
#    行 lightCountsStripView / 时光机入口行
#    lightTmEntryView，本版新增引用）之外的兄弟
#    全部置 GONE（只藏自己藏过的、记名恢复），菜
#    单页插盒首位。退出时兄弟原样点亮：滚动位置、
#    折叠展开态、卡片状态全不丢；退出另按竖屏收
#    内嵌菜单同路钉回打开前 scrollY +
#    applyLightScrollCap 复断言视口。
# 3) 菜单页 = 页头（← 返回 + 应用名 + 标题一行）
#    + 条目滚动层 + 页脚。条目走现行
#    buildMenuItems 全项（条件项原逻辑、执行语义
#    零改动，条目点击第一步的 dismissMenu 已挂收
#    页钩子，点项即回列）；页内行额外 +5dp 纵向
#    padding 做大行（只动页内副本，buildMenuRow
#    共享几何不改）。「回复」输入框在页内承接：
#    toggleMenuReplyBox 加横屏分支（重夹 + 滚进
#    可视区），不走通知视口公式。
# 4) 底条红线：切换只换底条以上，底条原位不动、
#    照常可点。页内条目层高由
#    clampLightLandMenuScroll 按 v1045 同账夹取
#    （根高 − inset − 盒顶/内距 − 底条实测全高 −
#    页头/页脚实测全高），超高按条目行高整条向下
#    取整、半行不露、多出页内滚；日志锚
#    Light land menu fit。
# 5) 返回路径：页头 ← / 点页内空白 / 点面板外 /
#    物理返回（页在场期间窗口临时可聚焦 + 根拿
#    焦点 + 根 OnKeyListener 收页，与回复框同路）。
# 6) 重建防护：rebuildLightPanelRows 开头摘恢复
#    凭据（captureLightLandMenuRestore：页在场 +
#    仍横屏 + 那条还在栈里），重建落定后 post 把
#    页开回去——新通知/摘要刷新不把人甩出菜单
#    页。面板开着转竖屏：凭据不成立、平滑回通知
#    列（不硬切竖屏内嵌菜单，v1046 取舍）。
# 7) 与 v1045 共存：菜单页不进通知视口公式（页
#    不是滚动层里的行）；页在场时 cap 的 avail 账
#    里页按固定件扣、夹取自动无害化，收页后
#    applyLightScrollCap 按原口径复位。
# versionName 2.5.8，versionCode 1046。
# ---- v1045 沿革见 build1045.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1046-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1046-classes /tmp/bb1046-dex /tmp/bb1046-stubs /tmp/bb1046-driver-classes /tmp/bb1046-driver-dex && mkdir -p /tmp/bb1046-classes /tmp/bb1046-dex /tmp/bb1046-stubs /tmp/bb1046-driver-classes /tmp/bb1046-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1046-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1046-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1046-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1046-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1046-driver-classes && $JDK/bin/jar --create --file /tmp/bb1046-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1046-driver-dex /tmp/bb1046-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1046-classes && $JDK/bin/jar --create --file /tmp/bb1046-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1046-dex /tmp/bb1046-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1046-apktool && cp -r $APKTOOL_DIR /tmp/bb1046-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1046/' /tmp/bb1046-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1046-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1046-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1046-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1046-base.apk")
zo = zipfile.ZipFile("/tmp/bb1046-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1046-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1046-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1046-unsigned.apk /tmp/bb1046-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1046-signed.apk /tmp/bb1046-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1046-signed.apk
cp /tmp/bb1046-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
