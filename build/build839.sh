#!/bin/bash
# v839: 在 v838 之上（wei 逐项定）五件事，全在 MainActivity：
# 1. 长按菜单迁卡：自「呼吸灯与面板」卡移入「面板卡片」
#    卡，排在打开方式之前（面板卡片次序：信息卡片/今日卡/
#    音乐卡片/长按菜单/打开方式）；构建、subRowViews 登记、
#    refreshNotifSubLinkage 联动一字未动，搜索路径/展开键
#    改记「面板卡片」/"panel"。
# 2. 呼吸灯颜色「自定义」chip 变形修复：原口径下七点自然
#    宽超卡内宽，横排把行尾「自定义」挤窄、三字竖排撑成
#    高药丸。颜色行七点统一收口（新增 fixLightColorChip
#    Layout：单行禁换行 + 横向内边距 14->10dp、间距
#    8->6dp），同高同形、文字横排居中；自定义点着色定版
#    ——生效色为自定义色时填该色+青绿环+白字，否则回标准
#    未选样（浅灰底+细线+灰字）。点开取色弹窗与
#    lightDotColor 落盘不变。
# 3. 「提醒」卡颜色统一：每日早报自绘开关轨道蓝
#    rgb(61,123,214)->青绿 PILL_TEAL；buildSwitch 青绿
#    圈定扩三键（digestOn/msgRemind/msgRemindContent）；
#    早报城市「保存」钮改走青绿（buildWhitePillButton 自
#    本版起认 PILL_TEAL 入参，见第 5 件）。
# 4. 今日心语/跟随场景模式迁回 AI 管家卡：自「提醒」卡
#    移出（提醒卡到「提醒带上内容」为止），在 buildAiCard
#    摘要快速模式之后成对相邻同定义构建、同样登记
#    lightAiSubViews、置灰联动照旧；搜索新增两条、路径
#    记「AI 管家」、展开键 "ai"。
# 5. AI 管家卡颜色统一：buildSwitch 青绿圈定扩 17 键
#    （aiEnabled/aiSummary/aiSummaryFast/aiTags/aiTags
#    Fast/digestAi/morningAi/aiMemory/aiNudge/aiTodo/
#    aiWeekly/手动识别四键 + 迁回的 aiTodayLine/
#    aiFlashSceneFollow）；气泡显示三档自分叉
#    paintAiShowChip（选中青绿，共用 painter 其余用户
#    不动）；卡头通道标覆写青绿；通道段选中字 L_INK->
#    青绿；Aicy 盒底浅蓝->PILL_TEAL_BG；邀请链接字色
#    ->青绿；文字按钮 10 处（提示词/查看记忆本/两处测试
#    连接/三颗选模型/保存 AI 设置/选择图片/保存名字）
#    入参改 PILL_TEAL，buildWhitePillButton 认该入参
#    时字/底一并青绿、其余入参渲染一字不变（清除钮红
#    入参维持历史蓝渲染，语义色/状态点/风险文案色未
#    动）。选模型弹窗内「推荐」行与风险告知弹窗按钮未
#    在本版口径内，仍蓝，报备在案。
# 纪律：41 条 new Feature(...) 定义与 v838 基线自动比对
# 逐字全等（多重集比对 IDENTICAL）；键/默认值/落盘/接线
# 不动。未 commit/push。versionCode 839。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v839-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb839-classes /tmp/bb839-dex /tmp/bb839-stubs && mkdir -p /tmp/bb839-classes /tmp/bb839-dex /tmp/bb839-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb839-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb839-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb839-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb839-classes && $JDK/bin/jar --create --file /tmp/bb839-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb839-dex /tmp/bb839-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb839-apktool && cp -r $APKTOOL_DIR /tmp/bb839-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 839/' /tmp/bb839-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb839-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb839-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb839-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb839-base.apk")
zo = zipfile.ZipFile("/tmp/bb839-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb839-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb839-unsigned.apk /tmp/bb839-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb839-signed.apk /tmp/bb839-aligned.apk
$BT/apksigner verify --verbose /tmp/bb839-signed.apk
cp /tmp/bb839-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


