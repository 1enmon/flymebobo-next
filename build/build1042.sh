# v1042 / 2.5.8 测试版（只出测试包、不上线）：
# 一件：根治右端档尾列 chip 被裁（v1038/v1041
# 两修未愈，wei 真机 v1041 截图仍裁约半个字）。
#
# 根因审计（静态账 + 日志确数 + 截图像素实测）：
# wei 机设置（BubbleNotify_46 日志 Light load
# 行）：style=292,5,18,76,80,...，即面板宽
# 292dp、比例 80%（盒 scaleX=0.80、支点左上
# 角）、面板透明 76%、通知卡透明 100（行无底
# 色）。以 MEIZU 20 Pro 密度 3.5、截图
# 921px↔屏 1440px 折算：抽屉明细行红 chip
# （风险）可见 x=492..537（截图 px），其右缘
# 537 与「尾列右缘应落点」（盒内容右缘 282dp
# 处减抽屉右 margin 2 + 抽屉内距 4 + 行右内
# 距 6 = 270dp 处，视觉折算 ≈540）吻合（差
# 3px 在采样误差内）；普通行（6092 图）同理：
# 尾列右缘落在行内容右缘、chip 恰在该处被直
# 切。结论：尾列位置没错、行没溢出——是尾列
# 本身的宽度塌了：列宽只剩时间（23:00）的宽
# 度，chip（比时间宽）左对齐溢出列右界、被尾
# 列自身 clip 切掉右半截。四条已知事实由此
# 全解：时间比列窄故完整；头行并列标在横排
# 里按实宽入列故完整；正文前档 chip 在正文
# 横排行首同理完整；三档样式裁量一致，因列
# 宽由时间定型、与 chip 样式无关（wei 先前
# 「字大了」亦由此排除）。病灶在尾列的宽度
# 来源：全板 chip 里只有尾列这枚是裸 addView
# （无显式 LP）、且列宽走竖排 LinearLayout
# 「wrap 汇总子项宽」的量测——这条账在本机
# 多层 AT_MOST 链下短了一截（v893 注里有同
# 型前科：真机上 UNSPECIFIED/AT_MOST 实测
# 短一截）；v1041 钉宽钉的是行与容器，没钉
# 到尾列自身的宽度来源，故未愈。
#
# 修法（BubbleWindow.buildLightRow 尾列块）：
# 1) chip 补显式 WRAP LP（与头行并列标同款）；
# 2) 列宽运行时现算钉死：chip 与时间各自
#    UNSPECIFIED 实测，tailLp.width = 两者较
#    大值。数值全部运行时从当前设备真实视图
#    实测得出，无任何写死常量/机型值，换手
#    机/平板同理成立（wei 定：按手机实际算、
#    不许写死他这台机的数值救急）。
# 3) 测量日志：行布局后回读 rowW/tailW/
#    chipW/chipRightDelta（chip 右缘−行右
#    缘，正常 = −行右内距 −6dp 折算 px），锚
#    「Light tail measure」，签名去重、变化
#    才打一行（同 Light rows budget 口径，
#    发版不吵）。若仍裁，wei 回传带锚日志一
#    行即可判 chipW 与 tailW 谁在说谎。
# chip/字号一字不缩；正文前档一字未动。
# versionName 2.5.8，versionCode 1042。
# ---- v1041 沿革见 build1041.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1042-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1042-classes /tmp/bb1042-dex /tmp/bb1042-stubs /tmp/bb1042-driver-classes /tmp/bb1042-driver-dex && mkdir -p /tmp/bb1042-classes /tmp/bb1042-dex /tmp/bb1042-stubs /tmp/bb1042-driver-classes /tmp/bb1042-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1042-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1042-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1042-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1042-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1042-driver-classes && $JDK/bin/jar --create --file /tmp/bb1042-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1042-driver-dex /tmp/bb1042-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1042-classes && $JDK/bin/jar --create --file /tmp/bb1042-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1042-dex /tmp/bb1042-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1042-apktool && cp -r $APKTOOL_DIR /tmp/bb1042-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1042/' /tmp/bb1042-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1042-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1042-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1042-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1042-base.apk")
zo = zipfile.ZipFile("/tmp/bb1042-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1042-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1042-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1042-unsigned.apk /tmp/bb1042-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1042-signed.apk /tmp/bb1042-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1042-signed.apk
cp /tmp/bb1042-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
