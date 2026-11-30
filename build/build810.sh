#!/bin/bash
# v810: 删掉的信息卡先进时光机、可恢复，真删才
# 永久拉黑（wei 2026-11-30 定）。背景：v769 起删
# 卡把指纹记进 info_deleted.txt 永久拦落卡（防 AI
# 核对复活），但用户误删就再也回不来——今早 wei
# 本人删掉 JD5712 机票后重发通知被拦才发现这坑。
# 【新规矩】删除动作（删除键/分页删除签/卡面删除
# 钮）除照旧记已删名单外，再把卡的完整快照存进
# 新落盘 /sdcard/flymebobo/info_timemachine.txt
# （与 info_cards.txt 同格式同通道，字段序对齐、
# 尾加 deletedAt 与 source），时光机期间指纹留在
# 名单里、落卡拦截行为一字不变。【检票】是消费动
# 作、不进时光机：onInfoCardDelete 加 viaCheck 分
# 流（检票动画的移除调用传 true），只记名单维持
# 现状。【时光机展示】面板回看视图在通知条目后
# 追加快照行（样式跟随 buildLightRow：来源应用图
# 标或种类色方块+种类首字、标题、小字「已删除的
# 卡片 · 点按恢复」、右端删除时刻）；头部/底栏/
# 横排条三处时光机计数改为通知+快照合计，通知栈
# 空但有快照时入口照样可点、回看模式不自动退出。
# 【点按=恢复】快照出时光机、该卡已删记录整条摘
# 名单（指纹/id/源 key 拦截一并解除）、卡落回面
# 板分页（源 key 映射按落盘恢复同口径补回）、事
# 件时间在未来且 infoRemind 开着重挂提醒，记
# Light info card restored fp=<指纹>，恢复后回
# 收纳视图直见卡。【左滑=真删】快照清掉、名单不
# 动继续永久拦，记 Light info card purged fp=
# <指纹>。【存量兼容】已删名单旧条目无快照、不
# 生成时光机条目、保持拉黑不报错。【生命周期】
# 快照清理与已删名单同口径（事件过 24h / 无事件
# 7 天 / 上限 200），落盘重启恢复；面板与 App 时
# 光机均无手动「清空」动作（通知条目只有 TTL 到
# 期清），故快照不跟 TTL、按自己口径过期——这才
# 保得住「重启后还在」。【不动】v769 拦截本体
# （isInfoCardDeleted/isInfoKeyDeleted/并码四路
# 落卡门）、检票动画与口径、时光机通知条目行为、
# v801-v809 全部成果。累积 v564-v809。
# 【版本号】wei 定本包起 versionName 2.5.5
# （versionCode 810）。未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v810-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb810-classes /tmp/bb810-dex && mkdir -p /tmp/bb810-classes /tmp/bb810-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb810-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb810-classes && $JDK/bin/jar --create --file /tmp/bb810-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb810-dex /tmp/bb810-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb810-apktool && cp -r $APKTOOL_DIR /tmp/bb810-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 810/' /tmp/bb810-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb810-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb810-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb810-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb810-base.apk")
zo = zipfile.ZipFile("/tmp/bb810-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb810-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb810-unsigned.apk /tmp/bb810-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb810-signed.apk /tmp/bb810-aligned.apk
$BT/apksigner verify --verbose /tmp/bb810-signed.apk
cp /tmp/bb810-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


