package com.chenan.flymebobo;

import android.content.Context;
import android.content.pm.PackageManager;

import org.json.JSONObject;

/**
 * v1285: 推荐直达三档（wei 2026-12-16 08:19–08:21
 * 定；预览批准）。推的内容必须能 App 直达播放——
 * 点推荐卡直接打开对应 App、播那首歌/放那个视频
 * /进那家店，不只开首页、不只搜一下。
 *
 * 第一档 · root 直达（主路）：root 读各 App 私有
 * 数据、拿到内容编号和打开方式，直接打开到那一
 * 页（某条视频、招聘软件某个工作页面）。本版实
 * 现：root 读到的内容直达地址记在直达缓存里
 * （prefs flymebobo_rootdirect，键 pkg|名字→uri，
 * 只记他进过/学到的内容的打开地址，不记别
 * 的）；音乐类不走 uri，走 v1284 前台唤醒播放
 * （卡上包名/pickMusicPkg，不写死魅族音乐、不
 * 后台播放、不 dispatch）。
 * 第二档 · 记下链接：记忆本记下的专属链接直达
 * （RecoCard.findLink，v1271 已有）。
 * 第三档 · 搜索兜底：编号和链接都拿不到，才打开
 * App 搜出具体名字（RecoCard.searchUriFor，核
 * 实过的三家深链；别的 App 不编深链，只打开
 * App）。点进去后记下链接，下回升到直达。
 *
 * 推之前先验直达（verifyBeforePush）：App 在不
 * 在、链接还通不通（非空、包名能解析）；验不过
 * 就降档，不冒充直达；链接失效了降回搜索档、
 * 重新记。每个 App 的打开方式适配验通一次后复
 * 用（直达缓存就是复用的账）；还没适配通的 App
 * 先走搜索兜底。
 */
public final class RootDirect {

    private static final String PREFS = "flymebobo_rootdirect";
    private static final String KEY_CACHE = "cache";

    public static final String TIER_ROOT = "root";
    public static final String TIER_LINK = "link";
    public static final String TIER_SEARCH = "search";
    public static final String TIER_LAUNCH = "launch";
    public static final String TIER_NONE = "none";

    public static final class Plan {
        public String tier = TIER_NONE;
        public String uri = "";
        public String pkg = "";
        public String detail = "";
        public boolean verified = false;
    }

    private RootDirect() {
    }

    /** 三档解析：root 直达缓存 → 记下链接 →
     * 搜索兜底 → 只开 App。音乐类返回 tier root、
     * uri 为空（调用方走 v1284 前台唤醒，不走
     * uri）。 */
    public static Plan resolve(Context ctx, String pkg,
            String kind, String name) {
        Plan p = new Plan();
        p.pkg = pkg == null ? "" : pkg;
        if (ctx == null || name == null
                || name.trim().isEmpty()) {
            p.detail = "没有推荐内容";
            return p;
        }
        String n = name.trim();
        // 音乐类：直达就是前台唤醒放歌（v1284），
        // 不编 uri、不走搜索。
        if (RecoCard.isKnownMusicPkg(p.pkg)) {
            p.tier = TIER_ROOT;
            p.detail = "前台唤醒" + RecoCard
                    .appDisplayName(p.pkg) + "放「" + n
                    + "」";
            p.verified = isInstalled(ctx, p.pkg);
            return p;
        }
        // 第一档：root 直达缓存（root 读到的内容
        // 编号/打开地址）。
        String cached = cachedUri(ctx, p.pkg, n);
        if (!cached.isEmpty()) {
            p.tier = TIER_ROOT;
            p.uri = cached;
            p.detail = "root 直达：直接打开"
                    + RecoCard.appDisplayName(p.pkg)
                    + "里的「" + n + "」";
            p.verified = isInstalled(ctx, p.pkg);
            return p;
        }
        // 第二档：记忆本记下的专属链接。
        JSONObject link = RecoCard.findLink(ctx, kind,
                n, p.pkg);
        if (link != null) {
            p.tier = TIER_LINK;
            p.uri = link.optString("url", "");
            p.pkg = link.optString("pkg", p.pkg);
            p.detail = "记忆里有链接，直接打开"
                    + RecoCard.appDisplayName(p.pkg)
                    + "里的「"
                    + link.optString("name", n) + "」";
            p.verified = !p.uri.isEmpty()
                    && isInstalled(ctx, p.pkg);
            return p;
        }
        // 第三档：搜索兜底（只认核实过的深链）。
        String uri = RecoCard.searchUriFor(p.pkg, n);
        if (uri != null) {
            p.tier = TIER_SEARCH;
            p.uri = uri;
            p.detail = "打开" + RecoCard
                    .appDisplayName(p.pkg) + "并搜「"
                    + n + "」";
            p.verified = isInstalled(ctx, p.pkg);
            return p;
        }
        if (!p.pkg.isEmpty()) {
            p.tier = TIER_LAUNCH;
            p.detail = "只打开" + RecoCard
                    .appDisplayName(p.pkg)
                    + "（这家没有核实过的搜深链）";
            p.verified = isInstalled(ctx, p.pkg);
            return p;
        }
        p.detail = "不知道打开哪个 App";
        return p;
    }

    /** 推之前先验直达：App 在、uri 非空（root/
     * link/search 档）；验不过返回 false，调用
     * 方降档或不推这张卡，不冒充。 */
    public static boolean verifyBeforePush(Context ctx,
            Plan p) {
        if (p == null || !p.verified) return false;
        if (TIER_ROOT.equals(p.tier)
                && !RecoCard.isKnownMusicPkg(p.pkg)
                && p.uri.isEmpty()) {
            return false;
        }
        if ((TIER_LINK.equals(p.tier)
                || TIER_SEARCH.equals(p.tier))
                && p.uri.isEmpty()) {
            return false;
        }
        return true;
    }

    /** 记一条 root 读到的直达地址（他进过的内容
     * 编号+打开方式；只记打开地址，不记内容本
     * 身、不记隐私）。 */
    public static void saveRootUri(Context ctx,
            String pkg, String name, String uri) {
        if (ctx == null || pkg == null || name == null
                || uri == null || uri.isEmpty()) {
            return;
        }
        try {
            String key = pkg + "|" + name.trim();
            JSONObject cache = readCache(ctx);
            cache.put(key, uri);
            ctx.getSharedPreferences(PREFS,
                    Context.MODE_PRIVATE).edit()
                    .putString(KEY_CACHE, cache.toString())
                    .apply();
            FileLog.i("RootDirect saved " + key);
        } catch (Throwable ignored) {
        }
    }

    /** 直达地址失效了：删掉，下回降回搜索档重新
     * 记，不拿死链接糊弄。 */
    public static void dropRootUri(Context ctx,
            String pkg, String name) {
        if (ctx == null || pkg == null || name == null) {
            return;
        }
        try {
            JSONObject cache = readCache(ctx);
            cache.remove(pkg + "|" + name.trim());
            ctx.getSharedPreferences(PREFS,
                    Context.MODE_PRIVATE).edit()
                    .putString(KEY_CACHE, cache.toString())
                    .apply();
        } catch (Throwable ignored) {
        }
    }

    public static String cachedUri(Context ctx,
            String pkg, String name) {
        if (ctx == null || pkg == null || name == null) {
            return "";
        }
        try {
            return readCache(ctx).optString(
                    pkg + "|" + name.trim(), "");
        } catch (Throwable t) {
            return "";
        }
    }

    private static JSONObject readCache(Context ctx) {
        try {
            String s = ctx.getSharedPreferences(PREFS,
                    Context.MODE_PRIVATE)
                    .getString(KEY_CACHE, "");
            if (s == null || s.isEmpty()) {
                return new JSONObject();
            }
            return new JSONObject(s);
        } catch (Throwable t) {
            return new JSONObject();
        }
    }

    private static boolean isInstalled(Context ctx,
            String pkg) {
        if (ctx == null || pkg == null || pkg.isEmpty()) {
            return false;
        }
        try {
            ctx.getPackageManager().getPackageInfo(pkg,
                    0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        } catch (Throwable t) {
            return false;
        }
    }
}
