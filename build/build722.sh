#!/bin/bash
# v722: 只加 Aicy 档位目录导出（wei 2026-11-29 定：
# 三档选择搬进模块的前置——先在真机把 Aicy 服务端下发
# 的模型目录读出来拿到真实 tierId）。仅改 AicyBorrow：
# 钩 catalog/KeyValueModelCatalogCache 构造截获其 KV
# 存储（core/storage/i），主动调 getString 读 key
# model_catalog_remote_json（dexdump 实证末参是
# Continuation 接口、Proxy 续体可直调）；另钩其 write
# 方法被动截获新目录；触发 = install 后 +8s/+35s 及
# 每次 PING/ASK 未导时重试。解析后以「Aicy catalog
# tiers: 」前缀逐行落 FileLog（场景 default_tier_id/
# fallback_free_tier_id + 每档 tier_id/name/model_ids
# + 模型 id/name/mode），解析不到就整段 raw 分片打印；
# 失败留一行原因（同因限流）。借道请求/档位/快速逻辑
# 一律未动。累积 v564-v721 全部内容。
# 其他 AI 开关默认（总开关、摘要/打标本身、早报/回顾
# 快速默认关）一律未动。累积 v564-v720 全部内容。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v722-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb722-classes /tmp/bb722-dex && mkdir -p /tmp/bb722-classes /tmp/bb722-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb722-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb722-classes && $JDK/bin/jar --create --file /tmp/bb722-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb722-dex /tmp/bb722-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb722-apktool && cp -r $APKTOOL_DIR /tmp/bb722-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 722/' /tmp/bb722-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb722-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb722-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb722-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb722-base.apk")
zo = zipfile.ZipFile("/tmp/bb722-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb722-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb722-unsigned.apk /tmp/bb722-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb722-signed.apk /tmp/bb722-aligned.apk
$BT/apksigner verify --verbose /tmp/bb722-signed.apk
cp /tmp/bb722-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
