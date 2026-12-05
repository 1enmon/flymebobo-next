# v1031 / 2.5.8 测试版（只出测试包、不上线）：
# 打标自学（wei 点定「跟 AI 学」，与信息卡自学
# v643 同口径：不加开关，AI 打标开着就跟着学）。
# 新增 LearnedTags：AI 打标成功后在 NS 侧把
# 「包名 + 标题/正文特征词 → 标签」沉淀进
# learned_tags.json（公共目录，NS 唯一写方、
# SystemUI 只读，LearnedRules 同款）；同关联被
# AI 独立确认 ≥2 次才转正，词表封顶 60 条按最
# 近确认时间淘汰；只存特征词不存全文，验证码/
# 带码内容双重把关永不沉淀。BubbleWindow 入栈
# 即查词表（applyLocalTags，与 AI 开关解耦：
# AI 全关照样命中、显示门与关 AI 清标签都给本
# 地来源让路），命中直接打标且 sendAiRequest
# 不再把它放进打标子集 tagsBlob（摘要仍吃全量
# blob，两线解耦；摘要关且全本地命中时整发不
# 发）；AI 回标覆盖本地来源。请求 blob 行加第
# 4 段包名供 NS 沉淀。Ai 卡「摘要与打标」组加
# 只读状态行「本地打标词表 · 已学 N 条」+ 清空
# 钮（删文件 + 广播 TAG_TABLE_CLEAR 让
# SystemUI 当场摘本地标签；状态行不随 AI 总开
# 关置灰）。日志锚点：Light ai tags local hit。
# 同版外卖纠偏（wei 真机实锤美团「骑手已成功
# 取到商品」被打成快递）：标签词表原 15 类无
# 「外卖」（外卖原本塞在 life 里）——新增
# takeout=外卖：AiPrompts.TAGS_DEFAULT 补定义
# 并把外卖从 life 摘出、express 收紧为包裹物
# 流；NS 打标提示词代码拼接段补边界口径（餐
# 饮外卖打 takeout、包裹物流才打 express，用
# 户改提示词也改不掉）；isKnownAiTag 与
# BubbleWindow 标签名/配色同步收 takeout；
# LearnedTags.correctTag 按包名（美团/饿了么）
# + 骑手/取餐/送餐/取到商品特征把 express 改
# 判 takeout，NS 回递、沉淀、命中三处共用。
# versionName 2.5.8，versionCode 1031。
# ---- v1030 沿革见 build1030.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1031-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1031-classes /tmp/bb1031-dex /tmp/bb1031-stubs /tmp/bb1031-driver-classes /tmp/bb1031-driver-dex && mkdir -p /tmp/bb1031-classes /tmp/bb1031-dex /tmp/bb1031-stubs /tmp/bb1031-driver-classes /tmp/bb1031-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1031-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1031-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1031-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1031-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1031-driver-classes && $JDK/bin/jar --create --file /tmp/bb1031-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1031-driver-dex /tmp/bb1031-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1031-classes && $JDK/bin/jar --create --file /tmp/bb1031-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1031-dex /tmp/bb1031-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1031-apktool && cp -r $APKTOOL_DIR /tmp/bb1031-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1031/' /tmp/bb1031-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1031-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1031-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1031-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1031-base.apk")
zo = zipfile.ZipFile("/tmp/bb1031-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1031-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1031-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1031-unsigned.apk /tmp/bb1031-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1031-signed.apk /tmp/bb1031-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1031-signed.apk
cp /tmp/bb1031-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
