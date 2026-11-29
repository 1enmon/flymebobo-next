#!/bin/bash
# v724: 两件（wei 2026-11-29 晚定）：
# ① 模型档位正式接入（预览 mo-xing-dang-wei 已点头）：
# AI 卡「系统 AI·免费」通道下新增「模型档位」节——三档
# 单选（均衡 chat-auto 0.7x / 深度 chat-deep 1x / 轻量
# chat-lite 免费，默认轻量）+「快速思考」合并开关同节；
# 档位存 flymebobo_ai 的 aiTier，NS 的 aicyAsk 唯一出口
# 随广播 extra "tier" 带出，AicyBorrow.buildRequest 填
# ChatRequest param 3 tierId（mask bit3 + args[4]，侦察
# 报告 MODEL-TIER-RECON 路线①）；自带 Key 通道不经
# aicyAsk、天然不带档，且 UI 整节随通道置灰禁点。节内
# 快速开关 = aiSummaryFast + aiTagsFast 双键的合并控制
# 面（同开才算开，拨动同写双键并同步重绘原有两行，
# 拨关只弹一次 v721 同款 token 提示）。ask 成功日志加
# reqTier=<tier_id>（与回包 tier 字段区分），供真机 A/B
# 验服务端认不认 QUICKPASS 场景的 tierId。
# ② 测试期摘掉 AI 通道回退兜底：aiChatOnce 里 Aicy 借
# 道失败不再落穿到自带 Key 的 HTTP 直连，干净失败 +
# 日志「Light ai aicy failed, no fallback (v724)」；
# 改动收拢在该方法一处、注释里写明恢复点；设置页状态
# 框「会自动回退自带 Key」的文案同步改掉。
# 累积 v564-v723 全部内容。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v724-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb724-classes /tmp/bb724-dex && mkdir -p /tmp/bb724-classes /tmp/bb724-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb724-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb724-classes && $JDK/bin/jar --create --file /tmp/bb724-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb724-dex /tmp/bb724-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb724-apktool && cp -r $APKTOOL_DIR /tmp/bb724-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 724/' /tmp/bb724-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb724-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb724-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb724-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb724-base.apk")
zo = zipfile.ZipFile("/tmp/bb724-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb724-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb724-unsigned.apk /tmp/bb724-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb724-signed.apk /tmp/bb724-aligned.apk
$BT/apksigner verify --verbose /tmp/bb724-signed.apk
cp /tmp/bb724-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
