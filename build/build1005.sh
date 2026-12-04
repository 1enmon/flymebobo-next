# v1005 / 2.5.6（只出测试包、不上线）：基线=v1004。
# 本版：免激活真机断点修复（wei 实测日志
# BubbleNotify_8_wl9n 实锤）+ 存货/续证/日查。
# v1004 断点：冷启动工厂捕获后 proactive 真跑
# 了却死在 FlymeAuthTokenUnavailable（Aicy 账
# 号层未就绪），之后被自己的 10 分钟节律挡到
# 底；无脸唤醒 service 路成功也不触发重试；
# req 兜底的读缓存方法从没被被动捕获教过（no
# learned cache-reader method yet）；17:00 wei
# 手动点一下 Aicy 写缓存后全通。
# AicyTts 六改：① 节律分账——账号层未就绪
# （FlymeAuthTokenUnavailable）记 kind=1，不
# 烧 10 分钟预算，改 45 秒短退避并排一次（仅
# 一次）自动补试 why=wake-retry；唤醒后带
# wake 标记的现要置 wakeUnlock，解锁立即重试
# 一次；其余失败 kind=2 维持 10 分钟纪律，成
# 功清账。② 唤醒后补发的现要走同一 wake 标
# 记。③ 读缓存方法按形状自学：13.0.87 反编译
# 实锤 auth.m 单参挂起方法三个——a=clearCache
# / i=readCachedToken / l=removeCachedToken
# （两销毁性绝不盲驱动）；按泛型签名
# （Continuation<条目类>，另两为 Unit）或状态
# 机 DebugMetadata 原始名 readCachedToken 定
# 本，唯一命中才采用，落空维持被动学习。
# ④ 临期续证：网关证剩余 <3 天（捕获自查 /
# 现要回包 / 6 小时看门线任一发现）顺手
# proactive 换新（why=expiring），共用单飞与
# 退避。
# VoiceAnnouncer/BizTokenStore 三件：⑤ 自有
# 加密存货——新类 BizTokenStore（AES-GCM +
# AndroidKeyStore 独立别名 flymebobo_biz_
# token，口径同 AiKey）：任一 src 新鲜推送覆
# 盖存货；冷启动播报先读存货，余量 >24 小时
# 直接用（src=store），临期先走现要链、链断
# 拿存货兜底，过期/网关 401 即清存货。手动激
# 活从每次重启降到有史以来一次。⑥ 每日一
# 查：XposedEntry 的 USER_PRESENT（当日首次
# 解锁）触发，日期落盘去重；存货余量 >3 天只
# 记一行，缺失/临期/曾 401 → 现要+无脸唤醒
# 只尝试一次（唤醒节律与 wakeAndWait 共用时
# 间戳），失败静默等次日。总闸（wei 定）：未
# 接通只尝试一次；短退避补试只限账号层未就
# 绪且最多一次。不动：播报队列、音色页、语
# 速/音调、场景与光晕、其余一切。全程
# FAIL-OPEN。
# ---- 以下沿革见 build1004.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v1005-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1005-classes /tmp/bb1005-dex /tmp/bb1005-stubs /tmp/bb1005-driver-classes /tmp/bb1005-driver-dex && mkdir -p /tmp/bb1005-classes /tmp/bb1005-dex /tmp/bb1005-stubs /tmp/bb1005-driver-classes /tmp/bb1005-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1005-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1005-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1005-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1005-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1005-driver-classes && $JDK/bin/jar --create --file /tmp/bb1005-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1005-driver-dex /tmp/bb1005-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1005-classes && $JDK/bin/jar --create --file /tmp/bb1005-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1005-dex /tmp/bb1005-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1005-apktool && cp -r $APKTOOL_DIR /tmp/bb1005-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 1005/' /tmp/bb1005-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1005-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1005-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1005-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1005-base.apk")
zo = zipfile.ZipFile("/tmp/bb1005-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1005-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1005-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1005-unsigned.apk /tmp/bb1005-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1005-signed.apk /tmp/bb1005-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1005-signed.apk
cp /tmp/bb1005-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
