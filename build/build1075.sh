# v1075 / 2.5.8 正式线去调试行版（只出测试包、
# 不上线）：基线 = v1074（main@b24ee4e），仍走构
# 建期副本裁剪、仍是 2.5.8 大雪单节口径（名单/
# 图标/机制三件/v1072 浮卡修复与 v1074 逐值一
# 致）。唯一新增裁剪：wei 指出 v1074 里还带着
# 「节日皮肤（临时调试）」选择器行——那是验收工
# 具、不该出现在给用户的 2.5.8 正式线里。本脚
# 本在构建期副本里把 MainActivity 的该行整行摘
# 除（行构建块 + 只被它调用的选择器方法
# showFestSkinPicker 一并摘，两处文案字符串随之
# 出局，dex 断言零残留）；仓库源码保留该行供
# 2.5.9 验收用。festSkinOverride 存储/读取/广
# 播链一字不动，只是设置页不露那行。
# 验收：装后设置「数据与关于」卡里没有节日皮
# 肤调试行；其余与 v1074 一致（大雪自动上身、
# 切黑白撤皮、首页提示行、浮卡双线边）。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-next/src
SRC=/tmp/bb1075-src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.8-v1075-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time trim: copy src to /tmp and cut the
# COPY of FestSkin.java back to daxue-only (the repo
# source keeps the full 37-skin roster for 2.5.9).
rm -rf /tmp/bb1075-src && cp -r $REPO_SRC /tmp/bb1075-src
python3 - <<'EOF'
import re
p = "/tmp/bb1075-src/com/chenan/flymebobo/FestSkin.java"
t = open(p, encoding="utf-8").read()
orig_len = len(t)

# FESTIVALS -> empty (festival engine removed below,
# so no festival can ever be current).
t, n = re.subn(
    r"    private static final Skin\[\] FESTIVALS = \{.*?\n    \};",
    "    // v1074 构建期裁剪：2.5.8 大雪专版——节日表\n"
    "    // 清空（仓库源码保持全量，本副本裁剪）。\n"
    "    private static final Skin[] FESTIVALS = {\n"
    "    };",
    t, flags=re.S)
assert n == 1, "FESTIVALS table not found"

# TERMS -> daxue only (exact original entry text).
t, n = re.subn(
    r"    private static final Skin\[\] TERMS = \{.*?\n    \};",
    "    // v1074 构建期裁剪：节气表只留大雪。\n"
    "    private static final Skin[] TERMS = {\n"
    "        term(\"daxue\", \"大雪\", 0x33506E, 0x33506E, EL_PINE,\n"
    "                DYN_SNOW, true, SHED_FLAKE, 0xFFEAF3FA,\n"
    "                \"雪压松枝，围炉夜话\"),\n"
    "    };",
    t, flags=re.S)
assert n == 1, "TERMS table not found"

# festivalFor -> constant-null stub (festival date
# engine removed in the 2.5.8 daxue-only build).
t, n = re.subn(
    r"    private static Skin festivalFor\(int y, long today\) \{.*?\n    \}\n"
    r"(?=\n    // ---------- 节气命中)",
    "    // v1074 构建期裁剪：节日命中整段摘除（2.5.8\n"
    "    // 只有大雪、无节日名单）。\n"
    "    private static Skin festivalFor(int y, long today) {\n"
    "        return null;\n"
    "    }",
    t, flags=re.S)
assert n == 1, "festivalFor not found"

# TERM_CAL -> daxue row only (C=7.18, wei-verified:
# 2026 daxue = 12/7, window 12/6-12/8).
t, n = re.subn(
    r"    private static final Object\[\]\[\] TERM_CAL = \{.*?\n    \};",
    "    // v1074 构建期裁剪：节气常数表只留大雪。\n"
    "    private static final Object[][] TERM_CAL = {\n"
    "        {\"daxue\", 12, 7.18},\n"
    "    };",
    t, flags=re.S)
assert n == 1, "TERM_CAL not found"

# Flagship-festival scene static block -> removed
# (it only assigns scene values to festival skins
# that no longer exist in this build; the loop over
# the emptied FESTIVALS table would be dead code
# still carrying the festival id literals).
t, n = re.subn(
    r"    static \{\n        // v1073: 旗舰节日景手工定值.*?\n    \}\n"
    r"(?=\n    static \{\n        // v1065: 大雪便签精做)",
    "",
    t, flags=re.S)
assert n == 1, "flagship static block not found"

# Spring-only cloud trim branch in PanelBg ->
# condition pinned false (spring is not in this
# build's roster, so the branch could never fire;
# drawCloudTrim itself stays, unused).
t, n = re.subn(
    r"if \(\"spring\"\.equals\(skin\.id\)\) \{",
    "if (false) { // v1074 构建期裁剪：春节云纹收边\n"
    "                // 随节日名单摘除（条件恒假）",
    t, flags=re.S)
assert n == 1, "spring cloud-trim branch not found"

# Lunar conversion section -> removed entirely
# (lunarOf/lunarHitDay/cnyDayNum/CNY_CACHE were only
# reachable from the removed festival engine).
t, n = re.subn(
    r"    // ---------- 农历换算（ICU ChineseCalendar） ----------.*?\n"
    r"(?=    // ================= 通用小工具 =================)",
    "    // v1074 构建期裁剪：农历换算整段摘除（大雪走\n"
    "    // 节气公式、无农历节日）。\n\n",
    t, flags=re.S)
assert n == 1, "lunar section not found"

assert "ChineseCalendar" not in t, "lunar engine residue"
assert t.count('term("') == 1, "TERMS entries != 1"
assert 'fest("' not in t, "FESTIVALS entries != 0"
assert t.count('{"daxue", 12, 7.18}') == 1, "TERM_CAL rows != 1"
for other in ("laba", "spring", "yuanxiao", "qingming",
              "duanwu", "qixi", "zhongqiu", "chongyang",
              "christmas", "newyear", "labour", "children",
              "national", "lichun", "yushui", "jingzhe",
              "chunfen", "qingmingt", "guyu", "lixia",
              "xiaoman", "mangzhong", "xiazhi", "xiaoshu",
              "dashu", "liqiu", "chushu", "bailu",
              "qiufen", "hanlu", "shuangjiang", "lidong",
              "xiaoxue", "dongzhi", "xiaohan", "dahan"):
    assert '"%s"' % other not in t, "roster residue: " + other
open(p, "w", encoding="utf-8").write(t)
print("FestSkin trim OK: %d -> %d chars" % (orig_len, len(t)))
EOF

# v1075 extra trim (build-time copy only): remove
# the temp-debug skin picker row from the settings
# "数据与关于" card in the COPY of MainActivity.
# The row block + showFestSkinPicker() (only called
# by that row) go out; festSkinOverride storage /
# read / broadcast stay untouched.
python3 - <<'EOF'
import re
p = "/tmp/bb1075-src/com/chenan/flymebobo/MainActivity.java"
t = open(p, encoding="utf-8").read()

# Row construction block -> gone (row never built,
# never added to the card).
t, n = re.subn(
    r"        final LinearLayout festRow = flatNavRow\(.*?\n"
    r"        card\.addView\(festRow\);\n",
    "        // v1075 构建期裁剪：2.5.8 正式线摘除节日皮肤临时调试行\n"
    "        // 行（验收工具不进用户版；仓库源码保留、festSkinOverride\n"
    "        // 存储与读取不动）。\n",
    t, flags=re.S)
assert n == 1, "festRow block not found"

# Picker dialog method -> gone (its only caller was
# the removed row; takes the dialog title string
# with it).
t, n = re.subn(
    r"    /\*\* v1064: 节日皮肤调试选择器.*?\n    \}\n"
    r"(?=\n    /\*\* v1064: 写调试 override)",
    "    // v1075 构建期裁剪：调试选择器方法随行摘除。\n",
    t, flags=re.S)
assert n == 1, "showFestSkinPicker not found"

assert "showFestSkinPicker" not in t, "picker residue"
assert "节日皮肤（临时调试）" not in t, "row title residue"
assert "节日皮肤 · 临时调试" not in t, "dialog title residue"
assert "festSkinOverride" in t, "override chain damaged"
open(p, "w", encoding="utf-8").write(t)
print("MainActivity debug-row trim OK")
EOF

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1075-classes /tmp/bb1075-dex /tmp/bb1075-stubs /tmp/bb1075-driver-classes /tmp/bb1075-driver-dex && mkdir -p /tmp/bb1075-classes /tmp/bb1075-dex /tmp/bb1075-stubs /tmp/bb1075-driver-classes /tmp/bb1075-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1075-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1075-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1075-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1075-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1075-driver-classes && $JDK/bin/jar --create --file /tmp/bb1075-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1075-driver-dex /tmp/bb1075-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1075-classes && $JDK/bin/jar --create --file /tmp/bb1075-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1075-dex /tmp/bb1075-classes.jar

# v1075 assertion: the debug row's text must be
# zero-residue in the compiled dex (the two string
# literals lived only in the trimmed copy paths).
if grep -aq "临时调试" /tmp/bb1075-dex/classes.dex; then
  echo "FAIL: 临时调试 string residue in classes.dex"; exit 1
fi
echo "DEX CHECK OK: no 临时调试 strings in classes.dex"

# 2b. Temp apktool copy: version 2.5.8 / 1074 in the
# COPY only (repo apktool.yml keeps 2.4.4/538), plus
# the daxue-only manifest/icon trim in the copy.
rm -rf /tmp/bb1075-apktool && cp -r $APKTOOL_DIR /tmp/bb1075-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.8/' -e 's/versionCode: 538/versionCode: 1075/' /tmp/bb1075-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1075-apktool/apktool.yml
python3 - <<'EOF'
import re
p = "/tmp/bb1075-apktool/AndroidManifest.xml"
t = open(p, encoding="utf-8").read()
blocks = re.findall(r"<activity-alias\b.*?</activity-alias>",
                     t, re.S)
assert len(blocks) == 38, "expected 38 aliases, got %d" % len(blocks)
def keep(b):
    return (".icon.IconDefault" in b
            or ".icon.Icon_daxue" in b)
removed = [b for b in blocks if not keep(b)]
t = re.sub(r"<activity-alias\b.*?</activity-alias>",
           lambda m: m.group(0) if keep(m.group(0)) else "",
           t, flags=re.S)
assert t.count("<activity-alias") == 2, \
    "aliases after trim: %d" % t.count("<activity-alias")
open(p, "w", encoding="utf-8").write(t)
print("manifest trim OK: removed %d aliases, kept "
      "IconDefault + Icon_daxue" % len(removed))
EOF
for f in /tmp/bb1075-apktool/res/mipmap-xxxhdpi/ic_fest_*.png; do
  case "$f" in *ic_fest_daxue.png) ;; *) rm "$f";; esac
done
ls /tmp/bb1075-apktool/res/mipmap-xxxhdpi/ | grep ic_fest
APKTOOL_DIR=/tmp/bb1075-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1075-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1075-base.apk")
zo = zipfile.ZipFile("/tmp/bb1075-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1075-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1075-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1075-unsigned.apk /tmp/bb1075-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1075-signed.apk /tmp/bb1075-aligned.apk
$BT/apksigner verify --verbose --print-certs /tmp/bb1075-signed.apk | grep -E "Verifies|SHA-256 digest"
$BT/apksigner verify --print-certs /tmp/bb1075-signed.apk | grep "SHA-256 digest" | grep -qi "926879cd3f0f1f75c5140fd40d7ab079e63ed1e3d431aa0321ad31f8691c5877" && echo "CERT SHA-256 OK (926879...5877)"
cp /tmp/bb1075-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
unzip -l "$OUT" | grep "ic_fest" || true
