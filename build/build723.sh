#!/bin/bash
# v723: 四件（wei 2026-11-29 晚定）：
# ① 取消模块自有气泡提示音（BubbleSound 类/设置卡/按应用
# 音效规则 UI/FeatureFlags 四键全删），通知到达改响原通知
# 自带的声音：NS 决策点解析原声（notification.sound →
# Ranking/渠道）随 ACTION_NOTIFY 广播带给 SystemUI，
# BubbleWindow 经典真弹/轻气泡收纳两处调用点改
# OrigSound.replay（静音/勿扰/1 秒节流沿用旧口径）；
# 防叠播门 origCancelled 与 NS 撤除共用同一个值算
# （keepOriginal 开/轻气泡放行/未接管时不回放）。
# ② 「保留原通知」不生效修复：根因是 NS 撤除决策直读
# flymebobo_features prefs，而 MainActivity.onCreate 的
# SettingsStore.restoreToPrefs 会用可能过期的备份镜像
# 回写 prefs 把新值回滚；改读 FeatureFlags.keepOriginal
# （NS 有 FEATURE_TOGGLE 接收器实时跟随），NS 侧应用
# 新值时打「NS keepOriginal -> on/off」验收行，命中保留
# 时仍打「KeepOriginal keep shade」。
# ③ Aicy 档位目录导出换抓法：v722 按反编译类名钩缓存类
# 真机 ClassNotFound（零售混淆名不同）——改在 Aicy 进程
# 内枚举 dex 类名，按结构认人（core.storage 包里实现
# 存储接口 i 的类 + catalog 包里持有 kv 的类），截获 kv
# 实例后主动读 model_catalog_remote_json；put 命中该
# key 时当场截获新目录。日志前缀仍「Aicy catalog tiers:」。
# ④ 借道 ask 成功日志加实际模型名：流式 chunk（d7.f）
# 序列化描述符实证字段 h=actualModelId / i=degradeReason
# / j=tierId，collector 顺手收集，日志行扩为
# 「Aicy ask ok ... model=<模型名> tier=<档>」——快速
# 模式下到底哪个模型干活，对照③导出的目录即可定性。
# 累积 v564-v722 全部内容。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v723-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb723-classes /tmp/bb723-dex && mkdir -p /tmp/bb723-classes /tmp/bb723-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb723-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb723-classes && $JDK/bin/jar --create --file /tmp/bb723-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb723-dex /tmp/bb723-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb723-apktool && cp -r $APKTOOL_DIR /tmp/bb723-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 723/' /tmp/bb723-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb723-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb723-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb723-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb723-base.apk")
zo = zipfile.ZipFile("/tmp/bb723-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb723-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb723-unsigned.apk /tmp/bb723-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb723-signed.apk /tmp/bb723-aligned.apk
$BT/apksigner verify --verbose /tmp/bb723-signed.apk
cp /tmp/bb723-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
