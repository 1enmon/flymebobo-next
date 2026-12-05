# v1026 / 2.5.8 测试版第八包（只出测试包、不上线）：
# 一、「连发合并」（预览 burst-merge-preview
# 定稿，wei 点头）：同一应用连发只动展示层。
# 判定 = 链式窗（同 pkg 相邻两条到达间隔 ≤30
# 秒同链、链长 ≥3 起合并，链按首条起锚随续到
# 达滚动延长）：药丸侧 lightCollect 到达闪分
# 支按链长分流——≥3 走新汇总脸「应用名 · N
# 条新消息」+ 药丸内右端红色计数筹（预览的右
# 上角悬挂角标改内嵌：药丸贴边、悬挂必被窗口
# 裁），同链续到只刷数；面板侧建行时按栈内
# postTime 同口径现算簇折成头行（图标 34dp+
# 「名（N 条）」+ 最新一条预览 + 箭头），点开
# 向下展开预览式明细行（谁/说什么/时间，单条
# 手势全保留），展开态关面板即清。收纳档只折
# 面板不出药丸（原分支）；消息提醒药丸与语音
# 播报逐条不动；带码/信息卡源通知/便签不参
# 与；通知叠加开时并入脸优先、汇总脸不抢；大
# 卡模式不折。头行左滑 = 整组清（逐条进时光
# 机、已处理/划掉账按真实条数记，与全部清除
# 同语义）。开关「连发合并」burstMerge 默认
# 开，挂「常用」卡平铺组（预览的通知气泡卡已
# 拆、其平铺组即常用卡），关掉当场全恢复逐
# 条（链账清、汇总脸还原单条脸、面板重建）。
# 到达账/排行榜/收纳建议账只在到达点记，合
# 并分流在其后，条数一字不动。
# 二、体检「上次唤醒」落戳修复（v1024 遗留）：
# 根因——AicyWakeGate 落戳只写 /sdcard/
# flymebobo 一处且失败静默：该目录是别的 uid
# 建的、App 进程新建文件恒 EACCES（v1020 实
# 锤），SystemUI 侧又被 SELinux 全挡（v1022
# 实锤），戳文件从未建成，12:15 那次实锤唤醒
# 正是 App 进程 wakeOnce 落的、静默失败。改
# 多候选目录（DIR_PUBLIC → App 专属外部 →
# /data/local/tmp，与 PowerStats/StoreSuggest
# 同列）逐处写、读逐处扫取大，并留日志锚点
# （stamp saved -> 路径 / stamp read <- 路
# 径 / stamp FAILED）。
# 其余口径不动（收纳建议 v1025、功耗/排行榜
# v1024、体检 v1023、识字 v1021）。
# versionName 2.5.8，versionCode 1026。
# ---- v1025 沿革见 build1025.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1026-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1026-classes /tmp/bb1026-dex /tmp/bb1026-stubs /tmp/bb1026-driver-classes /tmp/bb1026-driver-dex && mkdir -p /tmp/bb1026-classes /tmp/bb1026-dex /tmp/bb1026-stubs /tmp/bb1026-driver-classes /tmp/bb1026-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1026-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1026-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1026-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1026-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1026-driver-classes && $JDK/bin/jar --create --file /tmp/bb1026-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1026-driver-dex /tmp/bb1026-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1026-classes && $JDK/bin/jar --create --file /tmp/bb1026-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1026-dex /tmp/bb1026-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1026-apktool && cp -r $APKTOOL_DIR /tmp/bb1026-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1026/' /tmp/bb1026-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1026-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1026-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1026-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1026-base.apk")
zo = zipfile.ZipFile("/tmp/bb1026-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1026-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1026-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1026-unsigned.apk /tmp/bb1026-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1026-signed.apk /tmp/bb1026-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1026-signed.apk
cp /tmp/bb1026-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
