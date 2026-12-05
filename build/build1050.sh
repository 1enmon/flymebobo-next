# v1050 / 2.5.9 测试版（只出测试包、不上线）：
# 横屏「整个面板」大小自适应重做，只动
# BubbleWindow.java，竖屏与平板横屏一字未动。
#
# wei 最终口径（逐字）：「横屏整个面板大小自
# 适应」「上下」。v1045/v1049 只夹通知视口是
# 错的方向——横屏（非平板）时整个面板作为一
# 个整体按屏幕可用高入账：信息卡/音乐/便签/
# 收纳行/通知区/底条全部一起排，面板总高 =
# min(自然总高, 可用高)、上下贴合，而不是固
# 定件原样硬塞、只剩通知区被夹到半条。真机
# 实证（wei v1049 截图）：底条虽回，但信息卡
# 全高 + 收纳行之后唯一一条通知只露上半截——
# v1045 clamp 的「不够一整条回落 avail 原值」
# 兜底让视口 = avail < 一行高，行被齐齐切掉
# 下半截，整条口径正是被这条兜底破掉的。
#
# 改动（全在非平板手机横屏门控内，最小边
# <600dp 判定，新增 lightLandPhoneNow）：
# 1) 新增 clampLightScrollHPhoneLand：
#    clampLightScrollHLand 在手机横屏分流至
#    此。账面同 v1045（lightLandAvailScrollH：
#    根高 - inset - 盒顶 - 盒 padding - 全部
#    固定件落定实测高，底条先扣先留）；公式高
#    装得下原样返回（总高 = 自然总高），装不
#    下整条向下取整；连一整条都装不下时落 0
#    （零行），删掉回落 avail 的兜底——半条绝
#    不露。未落定时原样返回、由 v1049 的重试
#    与 armLightLandRecap 补夹兜底。平板横屏
#    仍走 clampLightScrollHLand 老账一字不动。
# 2) 信息卡摘要槽压缩（buildLightTodayCard）：
#    槽文本原本不限行数，手机横屏把上限收紧
#    到 2 行（可读下限）、超出省略，腾高归通
#    知区；只收上限——不折叠、不隐藏信息卡
#    （折叠案 wei 已取消）。
# 3) applyLightScrollCap 的屏高 72% 经验钳在
#    手机横屏停用：整面板可用高账才是本档上
#    限，72% 落进来会把整条高再削出半条（翻
#    分页页/菜单页收尾重套视口时同走此路）。
# 时序沿用 v1049（等落定 + 落定后补算），首
# 次打开即成立、旋转重算；v1046 横屏长按菜
# 单页自有 clamp，未动、共存不回归。
# versionName 2.5.9，versionCode 1050。
# ---- v1049 沿革见 build1049.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1050-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1050-classes /tmp/bb1050-dex /tmp/bb1050-stubs /tmp/bb1050-driver-classes /tmp/bb1050-driver-dex && mkdir -p /tmp/bb1050-classes /tmp/bb1050-dex /tmp/bb1050-stubs /tmp/bb1050-driver-classes /tmp/bb1050-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1050-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1050-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1050-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1050-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1050-driver-classes && $JDK/bin/jar --create --file /tmp/bb1050-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1050-driver-dex /tmp/bb1050-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1050-classes && $JDK/bin/jar --create --file /tmp/bb1050-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1050-dex /tmp/bb1050-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1050-apktool && cp -r $APKTOOL_DIR /tmp/bb1050-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1050/' /tmp/bb1050-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1050-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1050-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1050-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1050-base.apk")
zo = zipfile.ZipFile("/tmp/bb1050-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1050-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1050-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1050-unsigned.apk /tmp/bb1050-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1050-signed.apk /tmp/bb1050-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1050-signed.apk
cp /tmp/bb1050-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
