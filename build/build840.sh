#!/bin/bash
# v840: 审计修复版（wei 令「按审计顺序全修，一版出」）——
# 只修代码不动设置定义/UI（v839 版面原样）。逐项对
# SWITCH-AUDIT-v829 与 FULL-AUDIT-v830 核过现行代码后
# 落地（详见各处 v840 注释）：
# A1/B10 NS 裁决现读化：13 个前置过滤分支与主裁决
#   origCancelled、musicVideo 分类改现读 prefs
#   （freshFeatureBool），前置分支统一过 keepOriginal
#   || 放行（mode 3）门（高-6/高-15）。
# A2 总开关关清存量：onNotifMasterDisabled 扩权
#   （栈进时光机、摘要行清、闪全停、呼吸灯收起）；
#   面板呼出查 notif；MorningReceiver 心语 tick 查
#   notif。
# A3 音乐藏匿补查 notif（高-13）；A4 v370 锁屏可
#   见性改写补 per-app 放行豁免（§4-1）。
# A5 僵尸键清理：lightDotGlow / lightSummonSwipe
#   字段/set/load/分发/读点摘除，digestAiFast /
#   morningAiFast 默认值特判摘除（§5）。
# B6 验证码红线补门（高-1）：手动识别链 BW 入口 +
#   NS handleManualRecognize 双层 looksLikeOcrVcode
#   门；parseManualAiReply 补 label 验证码检查，
#   BW onManualResult 补 vcode 只展示不落卡分支。
# B7 删信息卡摘源通知（高-7）：两处删卡路径对源通
#   知补 lightRemove（先摘栈再进时光机）。
# B8 打码对齐（高-8/中-38）：码卡「原文一行」、面
#   板行/时光机行（buildLightRow）打码时换圆点/隐藏。
# B9 广播治理（高-4/高-5）：cancelByKey 三参撤除加
#   已见 key 校验；NS 出站 25 处 + AicyBorrow 回执
#   3 处改显式包名投递（SystemUI / Aicy / 本包）。
# B11 存盘与日志（高-10/11/12）：SettingsStore
#   writeFile 改 temp+rename 原子写、su 路加 10 秒
#   超时与 .tmp+mv 原子覆盖；FileLog 版本戳/进程名
#   只缓存成功值（失败 5 秒节流重试）。
# B12 更新校验（高-9）：UpdateChecker 记 asset
#   size，下载完比对 ContentLength/size 并验包
#   （可解析+包名+版本号），坏包删掉不复用。
# 未 commit/push。versionCode 840。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v840-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb840-classes /tmp/bb840-dex /tmp/bb840-stubs && mkdir -p /tmp/bb840-classes /tmp/bb840-dex /tmp/bb840-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb840-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb840-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb840-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb840-classes && $JDK/bin/jar --create --file /tmp/bb840-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb840-dex /tmp/bb840-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb840-apktool && cp -r $APKTOOL_DIR /tmp/bb840-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 840/' /tmp/bb840-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb840-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb840-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb840-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb840-base.apk")
zo = zipfile.ZipFile("/tmp/bb840-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb840-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb840-unsigned.apk /tmp/bb840-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb840-signed.apk /tmp/bb840-aligned.apk
$BT/apksigner verify --verbose /tmp/bb840-signed.apk
cp /tmp/bb840-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


