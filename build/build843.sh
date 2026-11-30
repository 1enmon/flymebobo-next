#!/bin/bash
# v843: 配置导入导出 + GitHub 云备份落地（wei
# 2026-11-30 令，预览 pei-zhi-dao-ru-dao-chu-yu-
# yun-duan-bei-fen 定稿 + PREVIEW-GAPS 1-3）：
# - ConfigBackup：本地文件与云端共用一份 JSON
#   载荷（settings 八组 prefs 快照 + prompts 全键
#   生效值）；AI Key 硬红线——组装跳过 aiKey、写
#   出前自检（键名核对 + 密文全文扫描），导入应
#   用走 prefs + SettingsStore.saveAll + 重载广
#   播，本机 Key 不碰。
# - GithubBackup：设备码 OAuth 全流程（CLIENT_ID
#   留空待 wei 注册 OAuth App，填上即启用）、令
#   牌 AiKey 同款加密、私有仓库 flymebobo-backup
#   的 config.json 备份/恢复、自动备份（设置变更
#   后指纹+10 分钟防抖 / 每天一次）。
# - 数据与关于：补导出/导入/GitHub 三行；wei 追
#   加令——删「时光机」导航行、「时光机保留时长」
#   迁去「面板卡片」卡末尾。
# - 面板新默认（wei 定）：比例 80%、不透明度
#   75%（只改未存值默认，已存值不动）。
# v842 诊断探针（RemoveReason/KeepAlive）保留；
# v841 重写与审计修复全部保留。未 commit/push。
# versionCode 843。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v843-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb843-classes /tmp/bb843-dex /tmp/bb843-stubs && mkdir -p /tmp/bb843-classes /tmp/bb843-dex /tmp/bb843-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb843-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb843-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb843-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb843-classes && $JDK/bin/jar --create --file /tmp/bb843-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb843-dex /tmp/bb843-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb843-apktool && cp -r $APKTOOL_DIR /tmp/bb843-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 843/' /tmp/bb843-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb843-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb843-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb843-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb843-base.apk")
zo = zipfile.ZipFile("/tmp/bb843-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb843-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb843-unsigned.apk /tmp/bb843-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb843-signed.apk /tmp/bb843-aligned.apk
$BT/apksigner verify --verbose /tmp/bb843-signed.apk
cp /tmp/bb843-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


