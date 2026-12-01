#!/bin/bash
# v908: wei 逐项点定——App 整理第二批 + 临时静默单选修复：
# 1) Ai 卡改名：卡头「AI 管家」→「Ai」；总开关行「AI 助
#    手」→「AI 总开关」（仍平铺卡首、v873 全灰联动不动）。
# 2) Ai 卡折叠五组（默认收起）：「摘要与打标」（气泡显示/
#    AI 摘要/摘要快速/今日心语/跟随场景/语义打标/打标快速/
#    摘要形象节）、「AI 管家」（昨日回顾用AI写/早报用AI写/
#    主动提醒/待办提取/每周回顾）、「记忆与提示词」（记忆本
#    开关/查看记忆本/提示词入口，自原位挪入）、「手动识别」
#    （文字/图片识别+各自快速思考四行）、「AI 通道」（按预览
#    ai-tong-dao-zhong-xin-she-ji-yu-lan 重做：组头带当前通
#    道摘要；两张可选卡纵排——选中青绿描边+浅青底；系统 AI
#    卡内状态行/风险小字+「风险说明」展开全文/测试连接文字
#    钮；自带 Key 卡内 Key 密码框+保存文字钮/邀请链接/接口
#    地址/三模型行（输入+选模型钮）/测试连接文字钮。通道
#    键、Key 加密存取、模型存取、测试连接逻辑、风险文案、
#    借道状态来源全照旧，只换容器与控件形态）。
#    卡内平铺行：约 33–41 行 → 总开关 + 5 组头 = 6 行。
# 3) 页脚清理：删链接行（开源仓库/酷安主页/请我喝咖啡）、
#    GPL 行、两行口号、页脚「功能引导」链接、绿色大按钮
#    「开启通知权限」；日志路径页脚那份删除（「关于轻气泡」
#    弹窗里本就有同一行，关于内容不动）。核查：该按钮是
#    App 内唯一的通知监听设置页入口，页首状态丸「通知权
#    限」只是展示、无点击——删后 App 内无此入口（wei 已知
#    并明确要删）。
# 4) 临时静默单选修复：时长药丸「关闭」与各时长改真单选——
#    选中态从 TempSilence.State 实推导（active() + minutes），
#    不再拿 quietSelectedMinutes 记忆值与未开启态同时点亮；
#    未开启只亮「关闭」、运行中只亮当前时长、到期/取消自
#    动回到只亮「关闭」。勿扰联动行不动。
# 搜索索引：Ai 卡条目路径改记新卡名/新组名，跳转自动展开
# 所在组（expandCard 新增 aisumfold/aimanualfold 等键）。
# 其余键/联动/数值一字不动，只变容器、层级与文案名。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v908-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb908-classes /tmp/bb908-dex /tmp/bb908-stubs && mkdir -p /tmp/bb908-classes /tmp/bb908-dex /tmp/bb908-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb908-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb908-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb908-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb908-classes && $JDK/bin/jar --create --file /tmp/bb908-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb908-dex /tmp/bb908-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb908-apktool && cp -r $APKTOOL_DIR /tmp/bb908-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 908/' /tmp/bb908-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb908-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb908-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb908-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb908-base.apk")
zo = zipfile.ZipFile("/tmp/bb908-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb908-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb908-unsigned.apk /tmp/bb908-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb908-signed.apk /tmp/bb908-aligned.apk
$BT/apksigner verify --verbose /tmp/bb908-signed.apk
cp /tmp/bb908-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
