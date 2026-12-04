# v1004 / 2.5.6（只出测试包、不上线）：基线=v1003。
# 本版一件事：语音证免激活（wei 定）——模块自己
# 把 voice_mcp_token 换出来，不等 wei 去让 Aicy
# 开口。真机事实：voice_mcp_token 是懒换的，光
# 打开 Aicy 不够、必须让它真走一次语音才换证。
# 13.0.87 定点反编译实锤（auth 包字节码）：
# BizTokenProvider（auth.m）换证入口三条——
# getValidToken e(String,cont) 与 fetchAndCache
# c(String,String,cont) 都要外部递入 Flyme 账号
# token 原串（造不出）；唯一自带燃料的是
# getValidTokenWithAccountRefresh
# f(Function2,cont)，账号 token 提供者 Function2
# 就装在 BizHttpClientFactory（auth.e）的
# public 字段里（字段形状 core.network.j /
# auth.m / auth.i / Function2），宿主插件
# BizAuthPlugin 的 HttpSend 拦截器正是取这枚
# Function2 调 m.f 取证（$2$2 字节码实锤）。
# AicyTts 新增：按形状锚定工厂类、钩构造+建客
# 户端方法（返回 io.ktor.client.b），按工厂自
# 带配置分类只收网关总线（SuperAicy /
# voice_mcp_token）那台，提供者+账号提供者成
# 套收下；无新鲜证时用既有 CallDriver 驱动
# m.f 主动换证并推送（src=proactive）。触发：
# 工厂捕获后自查一次 + TOKEN_REQ 现要时缓存
# 过期/缺位升级驱动。纪律：主动尝试 ≥10 分钟
# 才许再来（共用时间戳）、单飞、失败回退原有
# 被动/读缓存路径，全程 FAIL-OPEN。
# VoiceAnnouncer 配合：本进程没持有过证时现要
# 冷等放宽到 12 秒；仍无果时无脸唤醒 Aicy 一
# 次（按 13.0.87 manifest：查导出 Settings
# Provider authority=com.meizu.voiceassistant
# .provider.SETTINGS + 拉导出服务
# com.meizu.voiceassistant.support.
# VoiceService，均不露脸），唤醒后补发现要等
# 证最长 15 秒；唤醒尝试同样 ≥10 分钟间隔。
# 不动：播报队列、音色页、语速/音调滑杆、场
# 景与光晕、其余一切。
# ---- 以下沿革见 build1003.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v1004-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1004-classes /tmp/bb1004-dex /tmp/bb1004-stubs /tmp/bb1004-driver-classes /tmp/bb1004-driver-dex && mkdir -p /tmp/bb1004-classes /tmp/bb1004-dex /tmp/bb1004-stubs /tmp/bb1004-driver-classes /tmp/bb1004-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1004-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1004-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1004-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1004-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1004-driver-classes && $JDK/bin/jar --create --file /tmp/bb1004-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1004-driver-dex /tmp/bb1004-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1004-classes && $JDK/bin/jar --create --file /tmp/bb1004-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1004-dex /tmp/bb1004-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1004-apktool && cp -r $APKTOOL_DIR /tmp/bb1004-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 1004/' /tmp/bb1004-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1004-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1004-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1004-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1004-base.apk")
zo = zipfile.ZipFile("/tmp/bb1004-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1004-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1004-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1004-unsigned.apk /tmp/bb1004-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1004-signed.apk /tmp/bb1004-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1004-signed.apk
cp /tmp/bb1004-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
