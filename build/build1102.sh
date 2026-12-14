# v1102 / 2.5.9 修复（只出测试包、不上线）：
# overview 呼吸灯恢复换方法——wei 真机验 v1101
# 后判「还是不行，换方法吧」（2026-12-07
# 01:22）。v1100 的场景化框架（进场藏、出场总
# 闸恢复、消费方认 lightOverviewDotOff）保留不
# 动；换掉的是信号源：
# ① 钩启动器的状态机，不要再猜可见性：Quick-
# step 启动器里桌面/最近任务是同一状态机的两
# 个状态（NORMAL ↔ OVERVIEW），在启动器进程
# 按锚点纪律（类名只作候选提示、命中必须过形
# 状验证、全程 FAIL-OPEN）运行时发现并钩住状
# 态机切换面——状态类常量（OVERVIEW 单例身份
# 比对）+ 管理器 goToState 面 + RecentsView 概
# 览回调面，多路候选任一命中即用；切到
# OVERVIEW 进场、切回非 OVERVIEW 出场边即时
# 投递（ACTION_OVERVIEW 带 sm=true 与原始状态
# 名），守卫侧当最高优先级退出证据、零防抖即
# 退（via=sm）。全落空退回 v1101 的腿原样兜
# 底，不许比 v1101 更差。
# ② 锚点中继进可导出日志：守卫每次 overview
# 进/出场（含 via 与状态机原始状态名）在 App
# 进程落中继行（Scene overview relay enter/
# exit via=…，新 ACTION_OVERVIEW_RELAY →
# NS 落 FileLog）；状态机发现结果同样中继一
# 行 OverviewSM relay armed=…（发现时一发 +
# 状态查询往返时一次性补发）。
# ③ 触摸主诉（wei 实锤，优先级最高）：视觉隐
# 藏时根窗口还挂在原地吃触摸——灯位那条带子
# 点不动。修法收敛到一个触摸门函数（sync-
# LightDotTouchGate，仲裁期望 = 视觉隐藏 ||
# overview 在场）：隐藏+穿透（sceneHideDot 等
# 视觉隐藏路径同进同出）、只穿透不隐藏两种模
# 式共用。光晕/撒雪两窗建窗即 NOT_TOUCHABLE
# 不动。
# ④ overview 改不隐藏（wei 放宽口径：硬要求只
# 有绝不影响点击）：进场删 hideLightDotVisual-
# Only 调用、refreshLightDot 视觉隐藏分支只认
# lightSceneDotOff；灯照常亮在最近任务上，只
# 置 NOT_TOUCHABLE 穿透给任务卡片；呼出带解
# 武装、借道闪 hold 口径不变。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-next/src
SRC=/tmp/bb1102-src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1102-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked). The repo source keeps the formal
# value false; both directions asserted.
rm -rf /tmp/bb1102-src && cp -r $REPO_SRC /tmp/bb1102-src
python3 - <<'PYEOF'
p = "/tmp/bb1102-src/com/chenan/flymebobo/FestSkin.java"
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
rm -rf /tmp/bb1102-classes /tmp/bb1102-dex /tmp/bb1102-stubs /tmp/bb1102-driver-classes /tmp/bb1102-driver-dex && mkdir -p /tmp/bb1102-classes /tmp/bb1102-dex /tmp/bb1102-stubs /tmp/bb1102-driver-classes /tmp/bb1102-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1102-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1102-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1102-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1102-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1102-driver-classes && $JDK/bin/jar --create --file /tmp/bb1102-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1102-driver-dex /tmp/bb1102-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1102-classes && $JDK/bin/jar --create --file /tmp/bb1102-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1102-dex /tmp/bb1102-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1102-apktool && cp -r $APKTOOL_DIR /tmp/bb1102-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1102/' /tmp/bb1102-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1102-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1102-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1102-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1102-base.apk")
zo = zipfile.ZipFile("/tmp/bb1102-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1102-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1102-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1102-unsigned.apk /tmp/bb1102-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1102-signed.apk /tmp/bb1102-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1102-signed.apk
cp /tmp/bb1102-signed.apk "$OUT"
$BT/apksigner verify --print-certs "$OUT" | grep -q "926879cd3f0f1f75c5140fd40d7ab079e63ed1e3d431aa0321ad31f8691c5877" \
  || { echo "ASSERT FAIL: signer SHA-256 mismatch"; exit 1; }
echo "SIGNER SHA-256 OK: 926879cd...5877"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
