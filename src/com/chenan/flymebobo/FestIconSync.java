package com.chenan.flymebobo;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;

/**
* v1065: 桌面图标随节日换装（wei 点「图标可以
* 变」；App 内部页面不进皮肤、保持原样）。
*
* 路线：清单 activity-alias——主 Activity 的
* LAUNCHER 入口拆给一组别名组件（IconDefault
* 用原图标，其余每节一个别名、用各自的节日图
* 标 @mipmap/ic_fest_<id>），任一时刻恰好一个
* 别名 enabled、其余 disabled，桌面显示的就是
* enabled 那个的图标。窗口翻篇/调试切换时由本
* 类对账切换，窗口一过自动切回 IconDefault，
* 桌面不留残。
*
* 对账点（App 进程）：MainActivity.onCreate、
* 收藏页手动启用 setManual、
* NotificationService.onListenerConnected（监听
* 常驻，跨日翻篇在下一次连上/打开 App 时补齐）。
* 全程 try/catch 包死：图标对账失败绝不拖累
* 调用方，日志锚 "FestIcon"。
*
* 已知边界（如实）：① 桌面上指向旧组件的图标不跟随别名切换（系统
* 机制，新从抽屉拖出的走别名）；② 个别启动器
* 对别名图标的刷新有延迟、偶需重启启动器才换
* 图；③ 别名切换瞬间个别启动器会把图标闪一
* 下/重排一次，属系统行为。
*/
public class FestIconSync {

private static final String PREFIX =
"com.chenan.flymebobo.icon.Icon_";
private static final String DEFAULT_NAME =
"com.chenan.flymebobo.icon.IconDefault";

/** 当前皮肤 → 应启用的别名组件名（无皮肤=
* 默认图标别名）。 */
private static String wantedName() {
FestSkin.Skin s = FestSkin.current();
return s == null? DEFAULT_NAME
: PREFIX + s.id;
}

/** 别名全集：默认 + FestSkin 全名单
* （与规格表单一来源，不另维护一份）。v1081:
* 原走调试选择器的 pickerItems 枚举，选择器撤
* 除后改走 FestSkin.allSkins（同一份名单）。 */
private static java.util.List<String> allNames() {
java.util.List<String> out =
new java.util.ArrayList<>();
out.add(DEFAULT_NAME);
for (FestSkin.Skin s : FestSkin.allSkins()) {
out.add(PREFIX + s.id);
}
return out;
}

private static boolean effectivelyEnabled(
PackageManager pm, ComponentName comp,
boolean manifestDefault) {
int st = pm.getComponentEnabledSetting(comp);
if (st == PackageManager
.COMPONENT_ENABLED_STATE_ENABLED) {
return true;
}
if (st == PackageManager
.COMPONENT_ENABLED_STATE_DEFAULT) {
return manifestDefault;
}
return false;
}

/** 对账一次：把 enabled 别名切到当前皮肤应
* 启用的那个。无变化零调用（不扰启动器）。 */
public static void apply(Context ctx) {
try {
if (ctx == null) {
return;
}
PackageManager pm =
ctx.getPackageManager();
String want = wantedName();
boolean changed = false;
for (String name: allNames()) {
ComponentName comp = new ComponentName(
ctx.getPackageName(), name);
boolean isDefault =
DEFAULT_NAME.equals(name);
boolean wantOn = name.equals(want);
boolean isOn = effectivelyEnabled(pm,
comp, isDefault);
if (wantOn!= isOn) {
pm.setComponentEnabledSetting(comp,
wantOn
? PackageManager
.COMPONENT_ENABLED_STATE_ENABLED
: PackageManager
.COMPONENT_ENABLED_STATE_DISABLED,
PackageManager.DONT_KILL_APP);
changed = true;
}
}
if (changed) {
FileLog.i("FestIcon -> " + want);
}
} catch (Throwable t) {
try {
FileLog.i("FestIcon apply err: " + t);
} catch (Throwable ignored) {
}
}
}
}
