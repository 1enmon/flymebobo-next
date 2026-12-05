# v1032 / 2.5.8 测试版（只出测试包、不上线）：
# 标签体系按重新设计落地（预览定稿
# tags-redesign-preview.html，wei 点头；「无
# 标就叫普通」wei 21:25 点定）。
# 新标表 18+1：risk 风险 / social 社交 /
# work 工作（并入 job）/ takeout 外卖 /
# express 快递 / ticket 票务（新拆）/ travel
# 出行 / money 财务（新拆）/ bill 账单 /
# shop 购物（新）/ promo 促销 / life 生活 /
# health 健康 / study 学习 / media 娱乐
# （video 改名换色）/ game 游戏 / news 资讯
# / system 系统（新）/ normal 普通。普通是
# 正经标：AI 哪类都不沾明确打普通、面板挂
# chip，本地词表永不产出普通。important 取
# 消，改为提示词横切规则（先判 risk 与风险
# 信号、再判分类）。
# 四处定义收拢：AiPrompts.TAGS_DEFAULT（边
# 界照预览逐标详解 + 易混对分界线）/
# NotificationService.isKnownAiTag 白名单 /
# BubbleWindow.lightTagLabel /
# lightTagColors（浅色照预览全规格、深色同
# 色相压暗续配；普通正灰 #E5E7EB/#6B7280
# 与促销蓝灰拉开）。NS 打标提示词输出格式
# key 表换新，代码拼接段扩成不可改边界组
# （外卖/快递、风险优先、票务/出行、财务/
# 账单、普通兜底）。解析端旧 key 映射垫片
# LearnedTags.mapLegacyTag（suspect→risk、
# video→media、job→work、important/none→
# 普通，未知 key 归普通），存量自定义提示
# 词产旧 key 也容错。默认提示词走
# aiPromptDefaultsRev 升版到 1032
# （migrateTagsDefault：存量与 v1031 旧默认
# 一字不差才清、自定义不动；调用顺序必须
# 在 migrateSpeakingDefaults 之后）。
# learned_tags 一次性迁移（LearnedTags.
# migrateIfNeeded，NS onCreate/learn 触发）：
# 改名/合并按映射改写计数不动；拆分类
# travel/bill 计数减半待复核（m1032 记号防
# 重复减半）；important 沉淀丢弃；新增标零
# 沉淀冷启动；先备份 learned_tags.json.
# bak1032 再改、版本标记 learned_tags_mig
# .txt 只跑一次，失败不毁原表（命中/解析
# 两端垫片兜底）。v1031 的 correctTag 外卖
# 纠偏保留。
# versionName 2.5.8，versionCode 1032。
# ---- v1031 沿革见 build1031.sh 脚本头 ----
# ---- v1030 沿革见 build1030.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1032-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1032-classes /tmp/bb1032-dex /tmp/bb1032-stubs /tmp/bb1032-driver-classes /tmp/bb1032-driver-dex && mkdir -p /tmp/bb1032-classes /tmp/bb1032-dex /tmp/bb1032-stubs /tmp/bb1032-driver-classes /tmp/bb1032-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1032-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1032-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1032-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1032-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1032-driver-classes && $JDK/bin/jar --create --file /tmp/bb1032-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1032-driver-dex /tmp/bb1032-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1032-classes && $JDK/bin/jar --create --file /tmp/bb1032-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1032-dex /tmp/bb1032-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1032-apktool && cp -r $APKTOOL_DIR /tmp/bb1032-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1032/' /tmp/bb1032-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1032-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1032-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1032-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1032-base.apk")
zo = zipfile.ZipFile("/tmp/bb1032-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1032-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1032-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1032-unsigned.apk /tmp/bb1032-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1032-signed.apk /tmp/bb1032-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1032-signed.apk
cp /tmp/bb1032-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
