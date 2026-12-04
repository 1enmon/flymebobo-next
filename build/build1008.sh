# v1008 / 2.5.6（只出测试包、不上线）：基线=v1007。
# 本版六件（全是提示词与人设，wei 2026-12-04
# 18:40 起连定）：
# ① 称呼不加要求：六份「对你说话的」默认提示
# 词（AiPrompts 的早报/昨日回顾/周总结/主动提
# 醒/今日心语 + NotificationService 的摘要）摘
# 掉「用亲切的称呼，」那句，大姐姐语气保留。
# ② 禁开场白：六份各加禁令——不要用「最要紧
# 的是」之类强调重要性的说法、有事直接说事
# （措辞按各份句式微调）。
# ③ 分析落点：摘要钉死逐条分析「内容是什么、
# 目的是想让你做什么」，摘要落到目的上、不
# 只复述通知文字；带同构「认真分析过后」的四
# 份（早报/回顾/周总结/主动提醒）同口径对齐
# （早报对象是安排，措辞作「目的是要办什么
# 事」）；心语无「分析」表述不加。
# ⑤ 「亲切」全摘（wei 追加）：默认提示词里五
# 处「以亲切的知心大姐姐的语气」去掉「亲切
# 的」，「知心大姐姐」称谓保留；心语与干活组
# 本无「亲切」。
# ⑥ 存量清旧默认（wei 追加，覆盖原「存量不
# 动」口径、仅本版）：AiPrompts.migrate-
# SpeakingDefaults 比对清除——说话组六键的存
# 量值与旧默认（OLD_* 常量，v1007 原文）一字
# 不差才清键、亲手改过的保留，干活组存储不
# 动；aiPromptDefaultsRev=1008 一次性标记，
# NS onListenerConnected 与提示词页 onCreate
# 两处触发。
# ④ 人设名注入：NS 新增 withPersonaName——六
# 份说话组生成取词（摘要/早报/回顾×2 路/周总
# 结/心语/主动提醒共七处）统一过一遍：用户给
# 摘要形象填了名字（源头 flymebobo_ai 的
# aiPersonaName、经 persona.txt 镜像，与
# morningPersonaName 同源读）就在指令段前拼
# 「你的名字是 X。」；没填名原样、保持无名。
# 名字不写死进默认词文本；只给自称来源、不
# 给用户称呼加要求。
# 不动：干活组提示词（打标/记忆本/信息核对/
# 手动识别/歌词/待办）与它们的取词点、提示
# 词页展示与配置导出（仍用原始默认词）、存
# 量已存自定义值（AiPrompts.get 既有口径：
# 存了值就用存量、默认值只对没存值的生效，
# 无迁移）、其余全部功能。
# ---- 以下沿革见 build1007.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v1008-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1008-classes /tmp/bb1008-dex /tmp/bb1008-stubs /tmp/bb1008-driver-classes /tmp/bb1008-driver-dex && mkdir -p /tmp/bb1008-classes /tmp/bb1008-dex /tmp/bb1008-stubs /tmp/bb1008-driver-classes /tmp/bb1008-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1008-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1008-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1008-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1008-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1008-driver-classes && $JDK/bin/jar --create --file /tmp/bb1008-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1008-driver-dex /tmp/bb1008-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1008-classes && $JDK/bin/jar --create --file /tmp/bb1008-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1008-dex /tmp/bb1008-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1008-apktool && cp -r $APKTOOL_DIR /tmp/bb1008-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 1008/' /tmp/bb1008-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1008-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1008-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1008-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1008-base.apk")
zo = zipfile.ZipFile("/tmp/bb1008-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1008-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1008-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1008-unsigned.apk /tmp/bb1008-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1008-signed.apk /tmp/bb1008-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1008-signed.apk
cp /tmp/bb1008-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
