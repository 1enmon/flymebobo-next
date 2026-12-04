# v1011 / 2.5.6（只出测试包、不上线）：基线=v1010。
# 本版一件（wei 2026-12-04 19:30 定）：「播报
# 普通通知」加详细程度三档选择（键 voiceNor-
# malDetail，字符串档位，默认 full）。
# 档位（句式为 wei 定稿的成句播报、来源打
# 头；应用名走既有 lightAppLabel(lightDis-
# playPkg) 口径，推送服务还原来源的用还原
# 后的真名）：app = 只报来源「{应用名}有一
# 条新通知」，外加队列合并——同应用短时间
# 连来多条，待播条目就地计数改写成「{应用
# 名}有 N 条新通知」只念一次（VoiceAnnoun-
# cer.speakArrivalMerged，正在念的不追改）；
# title = 「{应用名}提醒你，{标题}」，不念
# 正文，无标题回落「{应用名}有一条新通知」；
# full = 标题是人「{应用名}里，{说话人}
# 说，{正文}」、是事由「{应用名}提醒你，
# {标题}，{正文}」——人/事由判定复用消息提
# 醒口径（isLightMsgApp 名单 + msgSender-
# Parts 拆说话人，群聊为「群名 · 发言人」），
# 拿不准/正文空一律回落事由式、绝不对事由
# 用「说」；正文与标题重复时正文段省略，
# 标题正文都空回落 app 档句。默认 full。
# 改动四处：① FeatureFlags 加 voiceNormal-
# Detail 字段（默认 "full"）+ parseVoiceNor-
# malDetail（只认 app/title、余皆回 full）+
# load 加载（fileOrPrefsString 镜像字符串通
# 道，同音色口径）。② XposedEntry FEATURE_
# TOGGLE 加 voiceNormalDetail 分支（detail
# extra，SystemUI 当场换值）。③ MainActivity
# 语音小节：「播报普通通知」开关行正下方加详
# 细程度行（标签+三档 chips，与气泡显示 chips
# 同构的 buildRecallTtlChip + paintAiShow-
# Chip；落盘 prefs + SettingsStore.saveAll +
# FEATURE_TOGGLE 带 detail extra）；登记
# voiceChildRows 随语音总开关置灰；「播报普
# 通通知」副文案随档位变（buildSubSwitch 按
# key 登记副文案视图 voiceArrivalSub，app→
# 「普通通知到达时只报来源应用名」、title→
# 「普通通知到达时念应用名和标题」、full→
# 「普通通知到达时念应用名和内容」）。
# ④ BubbleWindow.speakArrival 组词分档（消
# 费点实锤在此、非 VoiceAnnouncer 内部）：
# app 档在打码门之前整句替换并走队列合并入
# 口（不带标题正文、打码时同样安全）；title
# 档排在打码门之后（打码时仍走既有只报应用
# 名句）；full 档按人/事由分式组词（事由式
# 拼法收进 arrivalMatterText）。VoiceAn-
# nouncer 侧配套：Item 加 mergeKey/merge-
# Count 字段（text 转非 final）+ speakArri-
# valMerged 合并入口（门与 speak 同口径：
# 总开关/范围/锁屏/新入队同文去重）。
# 不动：验证码整条不念、取件码「只报到了」
# 特殊口径（不随档位变）、180 字截断、去重、
# 串行队列、锁屏门、其余六个播报节点的组词
# 与出声，全部功能其余部分。
# ---- 以下沿革见 build1010.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v1011-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1011-classes /tmp/bb1011-dex /tmp/bb1011-stubs /tmp/bb1011-driver-classes /tmp/bb1011-driver-dex && mkdir -p /tmp/bb1011-classes /tmp/bb1011-dex /tmp/bb1011-stubs /tmp/bb1011-driver-classes /tmp/bb1011-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1011-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1011-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1011-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1011-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1011-driver-classes && $JDK/bin/jar --create --file /tmp/bb1011-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1011-driver-dex /tmp/bb1011-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1011-classes && $JDK/bin/jar --create --file /tmp/bb1011-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1011-dex /tmp/bb1011-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1011-apktool && cp -r $APKTOOL_DIR /tmp/bb1011-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 1011/' /tmp/bb1011-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1011-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1011-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1011-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1011-base.apk")
zo = zipfile.ZipFile("/tmp/bb1011-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1011-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1011-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1011-unsigned.apk /tmp/bb1011-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1011-signed.apk /tmp/bb1011-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1011-signed.apk
cp /tmp/bb1011-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
