#!/bin/bash
# v966 / 2.5.6（只出测试包、不上线）：基线=v965 工作树
# （含 v960 供血灯 + v962 识图结构定位 + v963 审计修复
# + v964 识图失败便签，全部原样保留）。
# ⚠ 本包仍含 v961 自用 99h（QQFreeMode TARGET 99h /
# MAX_ATTEMPTS 350 只进 wei 自用线，正式提交/发版前须按
# build/qqfree-99h-selfuse.patch 剥离）。
# 本版是紧急修复，只修一件事：v965 的 RobotTool 类路线
# 把 Aicy 弄闪退。崩因（真机 BubbleNotify_41_hx4c.log）：
# v965 用 Unsafe.allocateInstance 跳过 6 参构造裸造 U
# 实例（U 已由接口变成 final 类、identity hooks=0），
# 字段全空却登记成功（03:29:21 registered 75->76）；
# wei 在 Aicy 对话里说完「买鸡蛋」触发 dispatch_task_
# robot 调用后 Aicy 闪退，进程重启后重新登记、再说再
# 崩（日志 03:29:24 戛然而止）。定性：登记成功≠实例
# 可用，宿主执行/读取该工具时踩空字段 NPE 崩进程。
# 改法（只改 RobotTool.java）：类路线改走「克隆供体 +
# 换芯」——从注册表取一个宿主自有工具实例为供体，
# Unsafe 裸分配后逐字段拷贝（反射 set 回读验证、失
# 败走 Unsafe 偏移写，final 字段也写得进），保证无
# 空字段；再换芯：工具名字段（值==供体注册表键的
# String 字段，或定义对象内层同名槽）-> dispatch_
# task_robot、说明字段 -> 本工具说明、定义对象字段
# -> 克隆后改名改说明的副本、handler 字段 -> 我们
# 的 handler（字段类型是接口则 Proxy 分发到既有
# execute 链；是具体类则裸分配同类实例 + 身份钩分
# 发）。anchor 自报补全：U 全部字段清单 + 最宽构造
# 形参类型 + 供体逐字段值形态 dump（只报一次）。
# 安全红线：名/handler 任一关键字段辨认失败、或克
# 隆后自检（供体非空字段克隆后不许为空、名与
# handler 回读验证）任一不过 -> 只打 anchor miss
# 自报、宁可不登记，Aicy 必须保持不崩。登记成功后
# 的 registered 行与实际派发链（广告/注入/Robot-
# Dispatch 派发/ack/创建失败 30s 退避）一字未动，
# 接口形态的旧 Proxy 路线原样保留。driver-dex 清
# 单未变（未用编译期子类路线）。
# 不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v966-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb966-classes /tmp/bb966-dex /tmp/bb966-stubs /tmp/bb966-driver-classes /tmp/bb966-driver-dex && mkdir -p /tmp/bb966-classes /tmp/bb966-dex /tmp/bb966-stubs /tmp/bb966-driver-classes /tmp/bb966-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb966-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb966-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb966-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb966-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb966-driver-classes && $JDK/bin/jar --create --file /tmp/bb966-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb966-driver-dex /tmp/bb966-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb966-classes && $JDK/bin/jar --create --file /tmp/bb966-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb966-dex /tmp/bb966-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb966-apktool && cp -r $APKTOOL_DIR /tmp/bb966-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 966/' /tmp/bb966-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb966-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb966-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb966-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb966-base.apk")
zo = zipfile.ZipFile("/tmp/bb966-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb966-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb966-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb966-unsigned.apk /tmp/bb966-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb966-signed.apk /tmp/bb966-aligned.apk
$BT/apksigner verify --verbose /tmp/bb966-signed.apk
cp /tmp/bb966-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
