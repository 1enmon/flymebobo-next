#!/bin/bash
# v771: 轻气泡面板纵向顺序收口（wei 03:00
# 定：「音乐卡片排在今日卡下面」「然后普通通
# 知单独」）+ 沉底计数条两段分列两端。审计发
# 现：分页开时顺序本已是今日卡→清除行→音乐卡
# →列表；分页关（分离式）下早报卡（v631）排在
# 音乐卡之前，音乐并非紧贴今日卡、也不是卡片
# 区第一张。本版把音乐块挪到早报块之前：两种
# 摆法统一为今日卡（含分页区）→「全部清除」行
# （完整形态、位置不动，仍在今日卡正下方、音
# 乐卡之上）→ 音乐卡 → 其余卡（早报/码/信息/
# 下载）→ 普通通知列表。普通通知纯度审计无改
# 动：列表本就跳过带码条目与信息卡源通知，下
# 载/音乐数据在栈外，无同条既出卡又出普通行。
# 计数条（buildLightCountsStrip）：v768 挪走
# 收纳段后只剩两段，wei 定改成今日已处理贴左
# 端、时光机贴右端（「N 条 ›」与可点不变），
# 中间弹性 spacer 留空（高给死 1px，v747 教
# 训）、段间「·」去掉。累积 v564-v770。
# 未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v771-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb771-classes /tmp/bb771-dex && mkdir -p /tmp/bb771-classes /tmp/bb771-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb771-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb771-classes && $JDK/bin/jar --create --file /tmp/bb771-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb771-dex /tmp/bb771-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb771-apktool && cp -r $APKTOOL_DIR /tmp/bb771-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 771/' /tmp/bb771-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb771-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb771-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb771-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb771-base.apk")
zo = zipfile.ZipFile("/tmp/bb771-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb771-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb771-unsigned.apk /tmp/bb771-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb771-signed.apk /tmp/bb771-aligned.apk
$BT/apksigner verify --verbose /tmp/bb771-signed.apk
cp /tmp/bb771-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"

