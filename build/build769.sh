#!/bin/bash
# v769: 修「删掉的卡片又被识别出现了一次」（wei
# 02:49 实测：TestNotify 票点检票删卡 → 关面板 →
# 再开面板卡又回来）。病根：面板重建只读
# lightInfoCards、不重解析，卡是被删后到达的 AI
# 核对回递重新落回来的——落卡时排的 AI 核对（防
# 抖 3 秒）回递晚于删卡，onAiInfoResult 见源条目
# 还在收纳栈里、key 映射已被删卡摘掉，就按「本
# 地没认出」补了一张新卡；删除没有任何跨路径记
# 忆，本地重解析/识屏落卡同理。修法（删除要粘
# 住）：新增落盘已删名单 /sdcard/flymebobo/
# info_deleted.txt——检票/删除（onInfoCardDelete
# 与分离式卡面删除钮）删卡时先把卡身份（指纹优
# 先、id 兜底、连同全部源通知 key）记名；所有落
# 卡路径落卡前查名单：maybeMakeInfoCard（指纹
# 同就算改签也不许复活）、maybeMergePickupCode、
# onAiInfoResult（key 整行作废 + 落卡前身份兜
# 底）、landOcrInfoCard，命中不落。清理：源通
# 知真消失时摘对应 key（记录 key 全摘完才整条
# 清，移除回调里与 v665 下载名单同处）、事件过
# 24 小时清、无事件记满 7 天清、上限 200 条。
# 累积 v564-v768。
# 未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v769-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb769-classes /tmp/bb769-dex && mkdir -p /tmp/bb769-classes /tmp/bb769-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb769-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb769-classes && $JDK/bin/jar --create --file /tmp/bb769-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb769-dex /tmp/bb769-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb769-apktool && cp -r $APKTOOL_DIR /tmp/bb769-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 769/' /tmp/bb769-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb769-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb769-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb769-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb769-base.apk")
zo = zipfile.ZipFile("/tmp/bb769-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb769-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb769-unsigned.apk /tmp/bb769-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb769-signed.apk /tmp/bb769-aligned.apk
$BT/apksigner verify --verbose /tmp/bb769-signed.apk
cp /tmp/bb769-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"

