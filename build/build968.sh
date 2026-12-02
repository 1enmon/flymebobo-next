#!/bin/bash
# v968 / 2.5.6（只出测试包、不上线）：基线=v967 工作树
# （含 v960 供血灯 + v961 自用 99h + v962 识图结构定位
# + v963 审计修复 + v964 识图失败便签 + v965 类路线 +
# v966 克隆供体换芯 + v967 RobotTool 形状解析 U，全部
# 原样保留；RobotTool 一字未动）。
# ⚠ 本包仍含 v961 自用 99h（QQFreeMode TARGET 99h /
# MAX_ATTEMPTS 350 只进 wei 自用线，正式提交/发版前须按
# build/qqfree-99h-selfuse.patch 剥离）。
# 本版只修一件事：手动识字入口（Aicy 识屏选字菜单里煤
# 气泡「识别」）取不到选中文字。真机证据（BubbleNotify
# _48_8mto.log，v966 场次 03:42-03:43 四连点）：菜单侧
# 全活（explain replaced / title span / 点击钩都 ok），
# 每次点击都死在 "explain selector view not found" ->
# "Explain recognize no selection" -> 药丸「没拿到文字」。
# 定责（对照 v921 HEAD 逐行 diff）：findSelectorView /
# onExplainRecognizeTap 本体 v963 一字未动、与 HEAD 逐字
# 一致；坏在 v963 给 hookExtraClickCallbacks 放宽的准入
# 门——新门把 inflate 栈帧里的框架包装类 DecorView$
# ActionModeCallback2Wrapper 也补了点击钩。点击时框架
# 先调包装者的 onActionItemClicked，我们的钩子在外层先
# 触发：this 是包装者（只持有被包装的真回调、没有选字
# 控件），旧腿扫字段扑空，且钩子吞掉点击 + finish，内
# 层真回调（K0.a）的钩子根本轮不到。
# 修复（只动 AiBarButtonHook 取字相关，其余一字不改）：
# ① 准入门恢复旧口径的一半：框架类（android./com.
# android./java./javax./kotlin./dalvik. 前缀）永不补点
# 击钩，只报一次 skip；v963 对宿主类的放宽保留（K0.a
# 仍靠它 + hookK0Click 双保险）。
# ② 取字改多腿形状解析 fetchSelectedText，逐腿自报命
# 中/扑空、末尾汇总一行：腿1 沿 ActionMode 回调链解包
# （字段值是 ActionMode.Callback 形状者逐层剥，最多 5
# 层）在链上对象字段里找带选区的 TextView / Editor 形
# 状对象（getSelectionStart/End + getText 签名形状）切
# 选区，选字控件若本身是 TextView 也在此切；腿2 当前
# 窗口视图树（Activity decorView，退而取回调 View 的
# rootView）深度优先找带有效选区的 TextView/EditText
# 切选区；腿3 旧 selector view + getSelectedText 兜底
# 保留（对解包后的真回调逐个重试）。每腿只认形状，不
# 写死新混淆名。
# 语义红线不变（wei 定版）：只认长按选中的那段文字；
# 取不到就明说「没拿到文字」；绝不拿整屏/整页文本冒
# 充；不走 OCR。成功后链路（广播 ACTION_PICK_TEXT 送
# AI 检测 -> 边缘悬浮卡）一字不动。菜单替换、图标、图
# 片菜单、借道、识图全未动。driver-dex 清单未变。
# 不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v968-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb968-classes /tmp/bb968-dex /tmp/bb968-stubs /tmp/bb968-driver-classes /tmp/bb968-driver-dex && mkdir -p /tmp/bb968-classes /tmp/bb968-dex /tmp/bb968-stubs /tmp/bb968-driver-classes /tmp/bb968-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb968-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb968-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb968-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb968-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb968-driver-classes && $JDK/bin/jar --create --file /tmp/bb968-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb968-driver-dex /tmp/bb968-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb968-classes && $JDK/bin/jar --create --file /tmp/bb968-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb968-dex /tmp/bb968-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb968-apktool && cp -r $APKTOOL_DIR /tmp/bb968-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 968/' /tmp/bb968-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb968-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb968-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb968-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb968-base.apk")
zo = zipfile.ZipFile("/tmp/bb968-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb968-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb968-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb968-unsigned.apk /tmp/bb968-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb968-signed.apk /tmp/bb968-aligned.apk
$BT/apksigner verify --verbose /tmp/bb968-signed.apk
cp /tmp/bb968-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
