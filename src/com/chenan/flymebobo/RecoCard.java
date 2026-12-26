package com.chenan.flymebobo;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/** v1271: 推荐动作卡（面板问答卡 · 打开 App）——
 * 心语开口问推荐（歌/店/东西）时，面板上出一张
 * 带动作的问答卡：点「放」拉起音乐 App 接着放，
 * 点「打开看看」打开 App 并自动搜出那个东西。
 *
 * 存储分册（wei 2026-12-08 定）：待答的推荐卡
 * 独占 flymebobo_recocard 一册（与问答卡
 * flymebobo_panelask、登记账 flymebobo_places
 * 各分其册）；记下的 App 链接独占
 * flymebobo_applinks 一册（与记忆本 AiMemory
 * 主账分开，链接只是记忆本的附属记法，不混进
 * 八组条目）。
 *
 * 打开分两档（wei 2026-12-16 定）：「搜到」档
 * 肯定能——打开 App 进搜索结果页；「直达」档
 * 有条件——记忆里有那一家在对应 App 里的专属
 * 链接才能一步到位，没有先走搜到，不硬凑。
 * 链接的合法来源只有两个：① 模块自己用直达链
 * 打开时记下用的那条链；② wei 通过系统分享把
 * 一家店/一件东西/一首歌的链接分享给
 * flymebobo 时记下来。不钩任何 App 的进程。 */
public final class RecoCard {

    public static final String PREFS =
            "flymebobo_recocard";
    public static final String LINK_PREFS =
            "flymebobo_applinks";
    /** 面板上一次最多挂几张未答的推荐卡。 */
    public static final int MAX_QUEUE = 3;

    /** v1273: 诊断测试卡 id 前缀——测试卡与心语
     * 真推荐的卡同队同渲染，面板侧凭此前缀认出
     * 测试卡（安静时段不拦手动测试）。
     * v1282: 直插口 offerTest 已撤，测试卡改由
     * 真路生成后经正常 offer() 进队（队尾、不插
     * 队首、不撤上一张）；此前缀只留作面板侧认
     * 手动测试卡的标记（安静时段不拦手动测试那
     * 条显示规则），不再代表直插。 */
    public static final String TEST_ID_PREFIX =
            "reco-test-";

    /** v1273: 是不是诊断测试卡。 */
    public static boolean isTestCard(Card c) {
        return c != null && c.id != null
                && c.id.startsWith(TEST_ID_PREFIX);
    }

    /** 音乐 App（与 NotificationService 的
     * isKnownMusicApp 同表）。 */
    public static final String[] MUSIC_PKGS = {
            "com.tencent.qqmusic",
            "com.netease.cloudmusic",
            "com.kugou.android",
            "cn.kuwo.player",
            "cmccwm.mobilemusic",
            "com.ximalaya.ting.android",
            "com.luna.music",
            "com.meizu.media.music"};

    /** v1278: 挑一台装了的音乐 App（上次用的优先，
     * 再按 MUSIC_PKGS 顺序）。原在 MorningReceiver，
     * 面板侧直接放歌也要用，搬到 RecoCard 共用——
     * 只读 PackageManager 与 flymebobo_features 里
     * 的 lastMusicPkg，SystemUI 进程读 prefs 为空
     * 时自然落到按表挑，不会崩。 */
    public static String pickMusicPkg(Context ctx,
            String want) {
        try {
            android.content.pm.PackageManager pm =
                    ctx.getPackageManager();
            // v1351: want/last 只认 MUSIC_PKGS 表里的
            // 音乐 App——lastMusicPkg 曾被 Facebook 视
            // 频的媒体会话写进非音乐包名（2026-12-20
            // 05:49 日志：诊断拿 com.facebook.aura 当
            // 音乐平台，classify 回空、tpl=none）；非
            // 音乐的 want/last 一律跳过、落到按表挑。
            if (want != null && !want.isEmpty()
                    && isKnownMusicPkg(want)
                    && pm.getLaunchIntentForPackage(want)
                            != null) {
                return want;
            }
            String last = readLastMusicPkg(ctx);
            if (last != null && !last.isEmpty()
                    && pm.getLaunchIntentForPackage(last)
                            != null) {
                return last;
            }
            for (String p : MUSIC_PKGS) {
                if (pm.getLaunchIntentForPackage(p)
                        != null) {
                    return p;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** v1351: 读最近放歌的 App——只认 MUSIC_PKGS
     * 表里的包名；账里已有的非音乐包名（毒值，如
     * Facebook）当场清掉、不再返回（写入口见 NS
     * 侧媒体会话那处，已加同表门控）。 */
    public static String readLastMusicPkg(Context ctx) {
        if (ctx == null) return "";
        try {
            android.content.SharedPreferences p =
                    ctx.getSharedPreferences(
                            "flymebobo_features",
                            Context.MODE_PRIVATE);
            String last = p.getString("lastMusicPkg", "");
            if (last == null || last.isEmpty()) return "";
            if (isKnownMusicPkg(last)) return last;
            try {
                p.edit().remove("lastMusicPkg").apply();
            } catch (Throwable ignored) {
            }
            FileLog.i("RecoCard lastMusicPkg stale clear"
                    + " pkg=" + last);
            return "";
        } catch (Throwable ignored) {
        }
        return "";
    }

    public static final String PKG_MEITUAN =
            "com.sankuai.meituan";

    /** v1286: App/游戏名 → 包名（提到就上面板
     * 用）：按已安装 App 的启动器显示名精确匹
     * 配（去空格后比对），找不到返回空、不猜。
     * 走 queryIntentActivities（启动器入口可见，
     * 不用 QUERY_ALL_PACKAGES）。 */
    public static String pkgForAppLabel(Context ctx,
            String name) {
        if (ctx == null || name == null) return "";
        String want = name.replace(" ", "")
                .replace("　", "").trim();
        if (want.isEmpty()) return "";
        try {
            android.content.pm.PackageManager pm =
                    ctx.getPackageManager();
            android.content.Intent li =
                    new android.content.Intent(
                            android.content.Intent
                                    .ACTION_MAIN);
            li.addCategory(android.content.Intent
                    .CATEGORY_LAUNCHER);
            java.util.List<android.content.pm.ResolveInfo>
                    rs = pm.queryIntentActivities(li, 0);
            for (android.content.pm.ResolveInfo r : rs) {
                if (r == null
                        || r.activityInfo == null) {
                    continue;
                }
                String label = "";
                try {
                    CharSequence cs = r.loadLabel(pm);
                    label = cs == null ? ""
                            : cs.toString();
                } catch (Throwable ignored) {
                }
                String norm = label.replace(" ", "")
                        .replace("　", "").trim();
                if (want.equalsIgnoreCase(norm)) {
                    return r.activityInfo.packageName;
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }
    public static final String PKG_TAOBAO =
            "com.taobao.taobao";
    public static final String PKG_WAIMAI =
            "com.sankuai.meituan.takeoutnew";
    public static final String PKG_AMAP =
            "com.autonavi.minimap";

    /** v1288: 高德关键字导航深链（附近推荐直接导
     * 航用，2026-12-16 高德官方 URI API 文档核实：
     * androidamap://keywordNavi?sourceApplication=
     * …&keyword=…&style=2，按名称搜终点、选定后直
     * 接导航；keyword 中文要 URI 编码）。 */
    public static String naviUriFor(String keyword) {
        if (keyword == null) return null;
        keyword = keyword.trim();
        if (keyword.isEmpty()) return null;
        try {
            String q = java.net.URLEncoder.encode(
                    keyword, "UTF-8");
            return "androidamap://keywordNavi"
                    + "?sourceApplication=flymebobo"
                    + "&keyword=" + q + "&style=2";
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** v1328: 店卡看推荐来源——只有附近推荐才走地图。
     * 来源 App 非空且不是高德时，走来源 App（kind=shop，
     * 打开来源 App 搜这家店）；来源是高德或没有来源时，
     * 才按场景走（shop-visit→导航/高德，shop-arrive→
     * 美团搜）。生产侧 shop-visit 只在店在附近（60 米
     * 内）时才触发，本就是附近推荐；诊断测试不校验距
     * 离，靠调用方传 recoApp。返回 {kind, pkg}。 */
    public static String[] shopKindPkgFor(String scene,
            String recoApp) {
        if (recoApp != null && !recoApp.isEmpty()
                && !PKG_AMAP.equals(recoApp)) {
            return new String[]{"shop", recoApp};
        }
        if ("shop-visit".equals(scene)) {
            return new String[]{"navi", PKG_AMAP};
        }
        return new String[]{"shop", PKG_MEITUAN};
    }

    /** v1288: 找一个已装的视频 App（看什么用）——
     * 按启动器显示名认（哔哩哔哩/爱奇艺/腾讯视频/
     * 优酷/芒果TV），找到返回包名，找不到返回空。
     * 只打开 App，不编搜剧深链（没核实过）。 */
    public static String videoAppPkg(Context ctx) {
        if (ctx == null) return "";
        String[] wants = {"哔哩哔哩", "爱奇艺", "腾讯视频",
                "优酷", "芒果TV"};
        try {
            android.content.pm.PackageManager pm =
                    ctx.getPackageManager();
            android.content.Intent li =
                    new android.content.Intent(
                            android.content.Intent
                                    .ACTION_MAIN);
            li.addCategory(android.content.Intent
                    .CATEGORY_LAUNCHER);
            java.util.List<android.content.pm.ResolveInfo>
                    rs = pm.queryIntentActivities(li, 0);
            for (String w : wants) {
                for (android.content.pm.ResolveInfo r : rs) {
                    if (r == null
                            || r.activityInfo == null) {
                        continue;
                    }
                    String label = "";
                    try {
                        CharSequence cs = r.loadLabel(pm);
                        label = cs == null ? ""
                                : cs.toString();
                    } catch (Throwable ignored) {
                    }
                    String norm = label.replace(" ", "")
                            .replace("　", "").trim();
                    if (w.equalsIgnoreCase(norm)) {
                        return r.activityInfo.packageName;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private RecoCard() {
    }

    public static final class Card {
        public String id = "";
        public String scene = "";
        /** song / shop / item / app / navi / video
         * （v1286 提到就上面板：游戏/App 只打开，
         * 不搜；v1288：navi=附近推荐直接导航（高德
         * keywordNavi），video=看什么（只打开视频
         * App，搜剧深链没核实过不编） */
        public String kind = "";
        public String name = "";
        /** 目标 App 包名（可空：放歌时现场再定） */
        public String pkg = "";
        /** 搜关键词（默认同 name） */
        public String keyword = "";
        /** 心语开口问的那句话（卡面正文） */
        public String text = "";
        public long createdAt = 0;
        /** v1325: 进队时间戳（毫秒）——5 分钟自动
         * 取消的时钟起点；offer() 里现打。 */
        public long ts = 0;
        /** v1329: 风格推荐的风格/类型（歌剧风格体
         * 系：这次按哪个风格推；空＝不是风格推荐，
         * 面板不显示换一首/不感兴趣）。 */
        public String style = "";
        /** v1346: 卡自带的直放链接（歌/剧直放管线拼出
         * 的链接、或记忆里已有的直达链接）。点「放」/
         * 「打开看看」先发这条，不再经过链接账查找
         * （23:06 那次链接账读不到、回落续队列放了
         * 别的歌）。空＝没有，照旧走 resolveOpen。 */
        public String directUri = "";
        /** v1347: 卡自带的直放链接对应的 ID（与
         * directUri 同源；点「放」发链接时武装播放
         * 证实，会话报出同一首才把这条 ID 写进缓存。
         * 记忆里直达链接那路没有 ID，空着，武装时
         * 再从链接里反提）。 */
        public String directId = "";
        public String directIdKind = "";
        /** v1350: 这张卡同批多备的 5 首/5 部（MediaPlay
         * 编的串：第一行 media，余下每行 title \t
         * singer）。换一首/换一部先从这里取下一首；
         * 空＝这批已备完（或老卡本来就没有备选），
         * 点换就找 AI 要新一批。跟 directUri 一起进
         * 卡 JSON＋磁盘镜像，SystemUI 重启不丢。 */
        public String spares = "";
    }

    public static final class OpenPlan {
        /** direct / search / launch */
        public String mode = "";
        public String uri = "";
        public String pkg = "";
        public String detail = "";
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS,
                Context.MODE_PRIVATE);
    }

    private static SharedPreferences linkPrefs(
            Context ctx) {
        return ctx.getSharedPreferences(LINK_PREFS,
                Context.MODE_PRIVATE);
    }

    private static JSONObject cardJson(Card c) {
        try {
            JSONObject o = new JSONObject();
            o.put("id", c.id);
            o.put("scene", c.scene);
            o.put("kind", c.kind);
            o.put("name", c.name);
            o.put("pkg", c.pkg);
            o.put("keyword", c.keyword);
            o.put("text", c.text);
            o.put("createdAt", c.createdAt);
            o.put("ts", c.ts);
            o.put("style", c.style == null ? "" : c.style);
            o.put("directUri",
                    c.directUri == null ? "" : c.directUri);
            o.put("directId",
                    c.directId == null ? "" : c.directId);
            o.put("directIdKind",
                    c.directIdKind == null
                            ? "" : c.directIdKind);
            o.put("spares",
                    c.spares == null ? "" : c.spares);
            return o;
        } catch (Throwable t) {
            return new JSONObject();
        }
    }

    private static Card cardFrom(JSONObject o) {
        if (o == null) return null;
        Card c = new Card();
        c.id = o.optString("id", "");
        c.scene = o.optString("scene", "");
        c.kind = o.optString("kind", "");
        c.name = o.optString("name", "");
        c.pkg = o.optString("pkg", "");
        c.keyword = o.optString("keyword", "");
        c.text = o.optString("text", "");
        c.createdAt = o.optLong("createdAt", 0);
        c.ts = o.optLong("ts", 0);
        c.style = o.optString("style", "");
        c.directUri = o.optString("directUri", "");
        c.directId = o.optString("directId", "");
        c.directIdKind = o.optString("directIdKind", "");
        c.spares = o.optString("spares", "");
        if (c.id.isEmpty() || c.kind.isEmpty()) return null;
        return c;
    }

    private static JSONArray queueFromPrefs(Context ctx) {
        try {
            return new JSONArray(prefs(ctx).getString(
                    "queue", "[]"));
        } catch (Throwable t) {
            return new JSONArray();
        }
    }

    /** v1275: 跨进程镜像文件——队写在 App 进程、
     * 读在 SystemUI 进程（BubbleWindow），
     * SharedPreferences 每进程一份内存缓存、写了
     * 另一边照旧读旧值（v1273 的 queueSeq 失效机
     * 制跨进程无效：seq 本身也是从过期缓存里读
     * 的——05:29:24 那次打开距上次 23 秒、seq 仍
     * 是旧值，05:31:15 那次 peek 读的还是过期空
     * 队）。照 SettingsStore 的做法走磁盘镜像：
     * /sdcard/flymebobo/flymebobo_recocard.json，
     * 每次读都从磁盘重新解析、不缓存；文件缺失/
     * 读错/解析失败回落到 prefs。读哪份凭 seq：
     * 镜像 seq 更大用镜像，否则用 prefs（写侧
     * 自己的 prefs 永远最新，读侧过期缓存的 seq
     * 永远追不上镜像）。 */
    public static final String MIRROR_NAME =
            "flymebobo_recocard.json";

    private static File mirrorFile() {
        return new File(SettingsStore.DIR_PUBLIC,
                MIRROR_NAME);
    }

    /** v1276: 镜像读走 SettingsStore.readTextRobust
     * （普通读 + su -c cat 兜底；读不到时分类记在
     * lastTextReadStatus，供原因日志区分“文件不在”
     * 还是“在但读不出来”）——v1275 的裸
     * FileInputStream 在 SystemUI 侧被分区存储拦
     * 住时静默回 null，与裸写一样是 v1204/v716
     * 早就修过的病根（LearnedTags 词表 0 条同
     * 病）。文件不在 / 解析失败仍回 null，读侧
     * 回落 prefs。 */
    private static JSONObject readMirror() {
        try {
            String s = SettingsStore.readTextRobust(
                    mirrorFile().getAbsolutePath());
            if (s == null || s.isEmpty()) return null;
            return new JSONObject(s);
        } catch (Throwable t) {
            return null;
        }
    }

    /** v1276: 镜像写走 SettingsStore.writeTextRobust
     * （普通写 + su 兜底 cp + chmod 644 + mv，与
     * 设置镜像、LearnedTags 词表同口径）——v1275
     * 的裸 FileOutputStream 写 /sdcard/flymebobo/
     * 被 Android 11+ 分区存储拦住、静默失败，镜
     * 像文件根本没建起来（v475/v1204 同病），读
     * 侧回落过期 prefs、todoask 六次 false。写
     * 在单线程后台跑：su 最多等 10 秒，不能堵
     * MorningReceiver 主线程；单线程保证多次改
     * 队按调用顺序落盘，不会新写被旧写盖掉。队
     * 从本进程内存里的 prefs 读，一定是新鲜的。
     * 写失败记一行 FileLog（App 进程，能进导出
     * 日志）；失败不删旧镜像（旧镜像 seq 仍比过
     * 期 prefs 新，留着比删了强）。全程
     * try/catch，绝不影响 prefs 写。 */
    /** v1368: 队改写锁——offer/remove/setDirectUri/
     * setDirectId/setSparesById/swapMainById 全是
     * 「读队→改→存 prefs→bumpSeq→镜像快照」的读
     * 改写序列，补链接的异步回调（NS 线程）与点按
     * 的 handler 线程会交错：2026-12-26 08:57 真机，
     * 简单爱的查 ID 回调在 remove 之后才把读到的旧
     * 队存回 prefs，刚撤掉的卡被复活、镜像一直停
     * 在旧队首，面板刷新发了也换不了卡（最后一次
     * 刷新没落到屏上）。六处改队全程持同一把锁，
     * 读改写不再交错；读队（peek/findById/面板收
     * 集）不持锁，读到的 prefs 快照本身是一致的。
     * 锁只管本进程——改队只发生在 App 进程（面板
     * SystemUI 进程只读队，pruneAndMaybePersist
     * 也有 isAppProcess 守卫）。 */
    private static final Object QUEUE_LOCK = new Object();

    private static final java.util.concurrent.ExecutorService
            MIRROR_WRITER =
            java.util.concurrent.Executors
                    .newSingleThreadExecutor();

    private static void writeMirror(Context ctx) {
        final String json;
        try {
            JSONObject o = new JSONObject();
            o.put("queue", queueFromPrefs(ctx));
            o.put("queueSeq", prefs(ctx).getLong(
                    "queueSeq", 0L));
            json = o.toString();
        } catch (Throwable t) {
            return;
        }
        final Context appCtx =
                ctx == null ? null : ctx.getApplicationContext();
        final File dest = mirrorFile();
        MIRROR_WRITER.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    boolean ok = SettingsStore.writeTextRobust(
                            appCtx, dest, json);
                    if (!ok) {
                        FileLog.i("RecoCard mirror write fail");
                    }
                } catch (Throwable ignored) {
                }
            }
        });
    }

    /** v1367: 队变了（可见的卡换了）→ 通知面板进程
     * 重刷。notify 排在 MIRROR_WRITER 队尾：镜像写
     * 是异步单线程，notify 必须在写任务之后执行，
     * 否则面板重读到的还是旧镜像（旧 seq）。只给可
     * 见变化的四处调（offer/remove/setSparesById/
     * swapMainById）；setDirectUri/setDirectId 只补
     * 链接、卡面不变，不调（下次可见变化的 push 会
     * 把链接一起带过去）。 */
    private static void notifyPanelChanged(Context ctx) {
        final Context appCtx = ctx == null ? null
                : ctx.getApplicationContext();
        MIRROR_WRITER.execute(new Runnable() {
            @Override
            public void run() {
                MorningReceiver.notifyRecoChanged(appCtx);
            }
        });
    }

    /** v1278: App 链接记忆的磁盘镜像（与队列镜像
     * 同口径）——面板跑在 SystemUI 进程，读不到
     * App 的私有 prefs（flymebobo_applinks），
     * 面板侧直接发打开深链时 resolveOpen 会看不
     * 到直达档、只能走搜索档；镜像让面板侧也能
     * 读到记下的链接，直达档照常一步到位。文件
     * /sdcard/flymebobo/flymebobo_applinks.json，
     * 读走 SettingsStore.readTextRobust，写走
     * writeTextRobust（单线程后台，与队列镜像共
     * 用 MIRROR_WRITER）；写失败记一行、不删旧
     * 镜像。prefs 非空时以 prefs 为准（App 进程
     * 自己的 prefs 永远最新），prefs 为空才读镜
     * 像——只在 SystemUI 侧生效。 */
    public static final String LINK_MIRROR_NAME =
            "flymebobo_applinks.json";

    private static File linkMirrorFile() {
        return new File(SettingsStore.DIR_PUBLIC,
                LINK_MIRROR_NAME);
    }

    private static JSONArray readLinkMirror() {
        try {
            String s = SettingsStore.readTextRobust(
                    linkMirrorFile().getAbsolutePath());
            if (s == null || s.isEmpty()) return null;
            JSONObject o = new JSONObject(s);
            if (!o.has("links")) return null;
            return o.getJSONArray("links");
        } catch (Throwable t) {
            return null;
        }
    }

    private static void writeLinkMirror(Context ctx) {
        final String json;
        try {
            JSONObject o = new JSONObject();
            o.put("links", links(ctx));
            json = o.toString();
        } catch (Throwable t) {
            return;
        }
        final Context appCtx =
                ctx == null ? null : ctx.getApplicationContext();
        final File dest = linkMirrorFile();
        MIRROR_WRITER.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    boolean ok = SettingsStore.writeTextRobust(
                            appCtx, dest, json);
                    if (!ok) {
                        FileLog.i(
                                "RecoCard link mirror write fail");
                    }
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private static JSONArray queue(Context ctx) {
        try {
            JSONObject m = readMirror();
            if (m != null && m.has("queue")) {
                long mSeq = m.optLong("queueSeq", -1);
                long pSeq = prefs(ctx).getLong(
                        "queueSeq", 0L);
                if (mSeq > pSeq) {
                    // v1325: 读队即清过期（App 进程
                    // 落盘，SystemUI 进程只内存过滤）。
                    return pruneAndMaybePersist(ctx,
                            m.getJSONArray("queue"));
                }
            }
        } catch (Throwable ignored) {
        }
        return pruneAndMaybePersist(ctx,
                queueFromPrefs(ctx));
    }

    private static void saveQueue(Context ctx,
            JSONArray a) {
        try {
            prefs(ctx).edit().putString("queue",
                    a.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    /** 新推荐卡进队（同 id 去重；满 3 张时最老
     * 的一并丢掉并打日志）。 */
    public static void offer(Context ctx, Card c) {
        if (ctx == null || c == null
                || c.id == null || c.id.isEmpty()) {
            return;
        }
        try {
            synchronized (QUEUE_LOCK) {
                // v1325: 进队时间戳——5 分钟自动取消的
                // 时钟从进队这一刻开始算（不是露出来）。
                c.ts = System.currentTimeMillis();
                JSONArray a = queue(ctx);
                JSONArray kept = new JSONArray();
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.optJSONObject(i);
                    if (o == null) continue;
                    if (c.id.equals(o.optString("id", ""))) {
                        continue;
                    }
                    kept.put(o);
                }
                while (kept.length() >= MAX_QUEUE) {
                    JSONObject drop = kept.optJSONObject(0);
                    JSONArray next = new JSONArray();
                    for (int i = 1; i < kept.length(); i++) {
                        next.put(kept.optJSONObject(i));
                    }
                    kept = next;
                    FileLog.i("RecoCard queue full drop id="
                            + (drop == null ? ""
                                    : drop.optString("id", "")));
                }
                kept.put(cardJson(c));
                saveQueue(ctx, kept);
                bumpSeq(ctx);
                notifyPanelChanged(ctx);
                FileLog.i("RecoCard offer kind=" + c.kind
                        + " name=" + c.name + " id=" + c.id);
            }
        } catch (Throwable t) {
            FileLog.i("RecoCard offer fail " + t);
        }
    }

    /** v1346: 给已进队的卡补上直放链接（真实推荐卡：
     * 卡先上队、直放管线后台跑完才拼出链接，拼出后
     * 调这里把链接写到队里同名同类同包的卡上；卡自
     * 带链接后，点「放」/「打开看看」直接发卡上的链
     * 接，不再经过链接账查找）。没匹配的卡不做事。
     * 写队后 bumpSeq（镜像同步给面板侧读）。 */
    public static void setDirectUri(Context ctx,
            String kind, String name, String pkg,
            String uri) {
        if (ctx == null || uri == null || uri.isEmpty()
                || name == null || name.isEmpty()) {
            return;
        }
        try {
            synchronized (QUEUE_LOCK) {
                String nn = normalizeName(name);
                JSONArray a = queue(ctx);
                boolean changed = false;
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.optJSONObject(i);
                    if (o == null) continue;
                    if (kind != null && !kind.isEmpty()
                            && !kind.equals(
                                    o.optString("kind", ""))) {
                        continue;
                    }
                    String on = normalizeName(
                            o.optString("name", ""));
                    if (on.isEmpty()) continue;
                    if (!on.contains(nn) && !nn.contains(on)) {
                        continue;
                    }
                    if (pkg != null && !pkg.isEmpty()
                            && !pkg.equals(
                                    o.optString("pkg", ""))) {
                        continue;
                    }
                    o.put("directUri", uri);
                    changed = true;
                }
                if (changed) {
                    saveQueue(ctx, a);
                    bumpSeq(ctx);
                    FileLog.i("RecoCard directUri set kind="
                            + kind + " name=" + name
                            + " pkg=" + pkg);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** v1347: 给已进队的卡补上直放链接对应的 ID
     * （与 setDirectUri 同款匹配：同名同类同包；
     * 点「放」发链接时武装播放证实，播对了才缓存
     * 这条 ID）。没匹配的卡不做事。 */
    public static void setDirectId(Context ctx,
            String kind, String name, String pkg,
            String id, String idKind) {
        if (ctx == null || id == null || id.isEmpty()
                || name == null || name.isEmpty()) {
            return;
        }
        try {
            synchronized (QUEUE_LOCK) {
                String nn = normalizeName(name);
                JSONArray a = queue(ctx);
                boolean changed = false;
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.optJSONObject(i);
                    if (o == null) continue;
                    if (kind != null && !kind.isEmpty()
                            && !kind.equals(
                                    o.optString("kind", ""))) {
                        continue;
                    }
                    String on = normalizeName(
                            o.optString("name", ""));
                    if (on.isEmpty()) continue;
                    if (!on.contains(nn) && !nn.contains(on)) {
                        continue;
                    }
                    if (pkg != null && !pkg.isEmpty()
                            && !pkg.equals(
                                    o.optString("pkg", ""))) {
                        continue;
                    }
                    o.put("directId", id);
                    o.put("directIdKind",
                            idKind == null ? "" : idKind);
                    changed = true;
                }
                if (changed) {
                    saveQueue(ctx, a);
                    bumpSeq(ctx);
                    FileLog.i("RecoCard directId set kind="
                            + kind + " name=" + name
                            + " pkg=" + pkg + " id=" + id);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** v1359: 按 id 找队里的卡（备选写回、主推换位用）。 */
    public static Card findById(Context ctx, String id) {
        if (ctx == null || id == null || id.isEmpty()) {
            return null;
        }
        try {
            JSONArray a = queue(ctx);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                if (id.equals(o.optString("id", ""))) {
                    return cardFrom(o);
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** v1359: 给已进队的卡补上备选（与 setDirectUri 同款
     * 写队＋bumpSeq；卡不在队里不做事）。 */
    public static void setSparesById(Context ctx,
            String cardId, String sparesEncoded) {
        if (ctx == null || cardId == null
                || cardId.isEmpty()) return;
        try {
            synchronized (QUEUE_LOCK) {
                JSONArray a = queue(ctx);
                boolean changed = false;
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.optJSONObject(i);
                    if (o == null) continue;
                    if (!cardId.equals(o.optString("id", ""))) {
                        continue;
                    }
                    o.put("spares", sparesEncoded == null
                            ? "" : sparesEncoded);
                    changed = true;
                }
                if (changed) {
                    saveQueue(ctx, a);
                    bumpSeq(ctx);
                    notifyPanelChanged(ctx);
                    FileLog.i("RecoCard spares set id=" + cardId
                            + " count=" + MediaPlay.decodeSpares(
                                    sparesEncoded).spares.size());
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** v1359: 换卡主推（卡自己的主推核验不过时，换成第
     * 一首核验过的备选：名字/文案/链接/ID/备选一起换，
     * 卡 id 不变，面板上还是同一张卡）。 */
    public static void swapMainById(Context ctx,
            String cardId, String newName, String newText,
            String directUri, String directId,
            String directIdKind, String sparesEncoded) {
        if (ctx == null || cardId == null
                || cardId.isEmpty()
                || newName == null || newName.isEmpty()) {
            return;
        }
        try {
            synchronized (QUEUE_LOCK) {
                JSONArray a = queue(ctx);
                boolean changed = false;
                String old = "";
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.optJSONObject(i);
                    if (o == null) continue;
                    if (!cardId.equals(o.optString("id", ""))) {
                        continue;
                    }
                    old = o.optString("name", "");
                    o.put("name", newName);
                    o.put("keyword", newName);
                    o.put("text", newText == null ? "" : newText);
                    o.put("directUri",
                            directUri == null ? "" : directUri);
                    o.put("directId",
                            directId == null ? "" : directId);
                    o.put("directIdKind",
                            directIdKind == null
                                    ? "" : directIdKind);
                    o.put("spares", sparesEncoded == null
                            ? "" : sparesEncoded);
                    changed = true;
                }
                if (changed) {
                    saveQueue(ctx, a);
                    bumpSeq(ctx);
                    notifyPanelChanged(ctx);
                    FileLog.i("RecoCard main swap id=" + cardId
                            + " old=" + old + " new=" + newName);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** v1273: 队列序号（面板侧凭它认出队变了，
     * 不用等 30 秒缓存过期再读队首）。offer /
     * remove 都 bump 一次（v1282: offerTest 已撤）。
     * v1275: seq 也跨进程失效——镜像 seq 更大
     * 时认镜像，否则认 prefs（取两边更新的那
     * 个）。 */
    public static long queueSeq(Context ctx) {
        if (ctx == null) return 0;
        try {
            long pSeq = prefs(ctx).getLong("queueSeq", 0L);
            JSONObject m = readMirror();
            if (m != null) {
                long mSeq = m.optLong("queueSeq", -1);
                if (mSeq > pSeq) return mSeq;
            }
            return pSeq;
        } catch (Throwable t) {
            return 0;
        }
    }

    /** v1276: 读队诊断串（供面板侧原因日志，一行
     * 打全）：镜像在不在 / 能不能读 / 多长、镜像
     * seq 与队里几张、prefs seq 与队里几张、队首
     * id、最近一次稳健读的分类（0=OK 1=文件不在
     * 2=读失败，见 SettingsStore.lastTextReadStatus
     * ——读的是本次 readMirror 刚那次的分类）。
     * 只做一次镜像读 + 一次 prefs 读，不重复读。 */
    public static String diagQueue(Context ctx) {
        File f = mirrorFile();
        boolean ex = false;
        boolean cr = false;
        long len = -1;
        try {
            ex = f.exists();
            cr = f.canRead();
            len = f.length();
        } catch (Throwable ignored) {
        }
        long mSeq = -1;
        int mN = -1;
        String peekId = "null";
        JSONObject m = readMirror();
        if (m != null) {
            mSeq = m.optLong("queueSeq", -1);
            try {
                JSONArray q = m.getJSONArray("queue");
                mN = q.length();
                long now = System.currentTimeMillis();
                java.util.List<Card> cards =
                        new java.util.ArrayList<>();
                for (int i = 0; i < q.length(); i++) {
                    JSONObject o = q.optJSONObject(i);
                    // v1325: 队首按清过期后的算（只
                    // 跳过、不落盘；落盘走 queue()）。
                    if (o != null && isExpired(o, now)) {
                        continue;
                    }
                    Card c = cardFrom(o);
                    if (c != null) cards.add(c);
                }
                // v1346: 与 peek() 同口径——测试卡优先露。
                Card peeked = peekFromCards(cards);
                if (peeked != null) peekId = peeked.id;
            } catch (Throwable ignored) {
            }
        }
        long pSeq = -1;
        int pN = -1;
        try {
            pSeq = prefs(ctx).getLong("queueSeq", 0L);
            pN = queueFromPrefs(ctx).length();
        } catch (Throwable ignored) {
        }
        int rs = SettingsStore.lastTextReadStatus();
        return "mirror:ex=" + ex + "/canRead=" + cr
                + "/len=" + len + "/mSeq=" + mSeq
                + "/mN=" + mN + " prefs:pSeq=" + pSeq
                + "/pN=" + pN + " peek=" + peekId
                + " read=" + rs;
    }

    private static void bumpSeq(Context ctx) {
        try {
            SharedPreferences p = prefs(ctx);
            p.edit().putLong("queueSeq",
                    p.getLong("queueSeq", 0L) + 1)
                    .apply();
        } catch (Throwable ignored) {
        }
        // v1275: prefs 写完再写镜像（offer /
        // remove 两处改队后都调 bumpSeq，
        // 别处没有改队不调 bumpSeq 的路）。
        writeMirror(ctx);
    }

    /** 队首未答的卡（面板一次只露一张）。v1346：队里
     * 有测试卡时先露最新的一张测试卡（刚点的测试要立
     * 刻看见，不排在旧 mention 卡后面）；没有测试卡
     * 照旧露队首。 */
    public static Card peek(Context ctx) {
        if (ctx == null) return null;
        try {
            JSONArray a = queue(ctx);
            java.util.List<Card> list =
                    new java.util.ArrayList<>();
            for (int i = 0; i < a.length(); i++) {
                Card c = cardFrom(a.optJSONObject(i));
                if (c != null) list.add(c);
            }
            return peekFromCards(list);
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** v1346: 从一张卡表里挑面板要露的那张——最新
     * 的测试卡优先（队尾往前找第一张测试卡），没有
     * 测试卡露队首。纯方法，供离线断言直接测。 */
    public static Card peekFromCards(
            java.util.List<Card> cards) {
        if (cards == null || cards.isEmpty()) return null;
        for (int i = cards.size() - 1; i >= 0; i--) {
            Card c = cards.get(i);
            if (c != null && isTestCard(c)) return c;
        }
        for (Card c : cards) {
            if (c != null) return c;
        }
        return null;
    }

    /** v1367: 「正在换…」状态判定（纯方法，供离线
     * 断言直接测）：点换后旧卡快照（id/名/文案）
     * 与当前卡全一样、且在 120 秒内（与补批在途
     * TTL 同值），才算还在换——新卡到了（id/名/
     * 文案任一变了）或超时就恢复。备选只写回（id/
     * 名/文案都不变）不算换完，仍显示正在换。 */
    public static boolean swapPending(String pendId,
            String pendName, String pendText, long pendAt,
            Card c, long now) {
        if (pendId == null || pendId.isEmpty()
                || c == null || c.id == null) return false;
        if (!pendId.equals(c.id)) return false;
        if (!sameStr(pendName, c.name)) return false;
        if (!sameStr(pendText, c.text)) return false;
        if (now < pendAt) return false;
        if (now - pendAt >= 120000L) return false;
        return true;
    }

    /** v1367: 空安全的字符串相等（两边都空算相等）。 */
    private static boolean sameStr(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    /** v1282: 队里有没有这张卡（诊断真路测试报
     * 结果时核验：offer() 之后队里认得到这张卡
     * 才算进队）。 */
    public static boolean containsId(Context ctx,
            String id) {
        if (ctx == null || id == null
                || id.isEmpty()) return false;
        try {
            JSONArray a = queue(ctx);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o != null
                        && id.equals(o.optString(
                                "id", ""))) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static int pendingCount(Context ctx) {
        if (ctx == null) return 0;
        try {
            return queue(ctx).length();
        } catch (Throwable t) {
            return 0;
        }
    }

    /** 答完/不要后撤下这张卡。 */
    public static void remove(Context ctx, String id) {
        if (ctx == null || id == null) return;
        try {
            synchronized (QUEUE_LOCK) {
                JSONArray a = queue(ctx);
                JSONArray kept = new JSONArray();
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.optJSONObject(i);
                    if (o == null) continue;
                    if (id.equals(o.optString("id", ""))) {
                        continue;
                    }
                    kept.put(o);
                }
                if (kept.length() != a.length()) {
                    saveQueue(ctx, kept);
                    bumpSeq(ctx);
                    notifyPanelChanged(ctx);
                    FileLog.i("RecoCard remove id=" + id);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** v1325: 推荐卡 5 分钟自动取消（wei 2026-12-19
     * 03:28 定：卡进了队 5 分钟没人点就自动撤，时钟
     * 从进队开始算，不是露出来；取代「测试卡插队首 /
     * 跳过被拦的队首」两个修法）。范围只限 RecoCard
     * 队，todoask 页（待办＋询问）不在内；安静时段门
     * 与测试卡绕行、答完 30 秒抑制（recoSuppressed）
     * 都不动。 */
    public static final long EXPIRE_MS = 5 * 60 * 1000L;

    /** v1325: 这张卡的进队时间。ts 字段是 offer()
     * 现打的；旧卡没有 ts，就从 id 末尾的毫秒数取
     * （全部 id 都是 …-<进队毫秒> 形：测试卡
     * reco-test-<scene>-<millis>，mention 卡
     * reco-mention-<名>-<millis>，真推荐
     * reco-<scene>-<millis>）；取不到返回 0。 */
    private static long offeredAt(JSONObject o) {
        if (o == null) return 0;
        long ts = o.optLong("ts", 0);
        if (ts > 0) return ts;
        String id = o.optString("id", "");
        int end = id.length();
        int i = end;
        while (i > 0
                && Character.isDigit(id.charAt(i - 1))) {
            i--;
        }
        if (i >= end) return 0;
        try {
            long t = Long.parseLong(id.substring(i));
            // 毫秒时间戳至少 13 位（2001 年后）；
            // 短数字后缀不是时间戳，不认。
            if (t > 1000000000000L) return t;
        } catch (Throwable ignored) {
        }
        return 0;
    }

    /** v1325: 这张卡是不是已经过了 5 分钟——没
     * 有可认的进队时间也算过期（旧卡无 ts 又无
     * 尾数时间戳的，不留）。未来时间戳（时钟抖）
     * 不算过期。 */
    private static boolean isExpired(JSONObject o,
            long now) {
        long at = offeredAt(o);
        if (at <= 0) return true;
        return now - at >= EXPIRE_MS;
    }

    /** v1325: 过掉期的卡，只做内存过滤、不落盘；
     * 过期的每张打一行日志（下一份日志凭这行验）。
     * 返回去过期后的队（原数组不动）。 */
    private static JSONArray pruneExpired(JSONArray a,
            long now) {
        JSONArray kept = new JSONArray();
        if (a == null) return kept;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            if (isExpired(o, now)) {
                long at = offeredAt(o);
                FileLog.i("RecoCard expire id="
                        + o.optString("id", "")
                        + " ageMs="
                        + (at > 0 ? (now - at) : -1));
                continue;
            }
            kept.put(o);
        }
        return kept;
    }

    /** v1325: 是不是 App 进程——队只有 App 进程
     * 能写。SystemUI 进程的 SharedPreferences 是
     * 过期缓存（v1275 同病：BubbleNotify_82 里
     * prefs:pSeq=0/pN=0、镜像 mSeq=115/mN=2），
     * 从那边写回会盖掉 App 进程的新队；写镜像
     * 也一样（writeMirror 按本进程 prefs 快照，
     * SystemUI 那边是空队）。读 /proc/self/cmdline
     * （FileLog 同款写法），不是就只做内存过滤。 */
    private static boolean isAppProcess() {
        try {
            java.io.FileInputStream in =
                    new java.io.FileInputStream(
                            "/proc/self/cmdline");
            byte[] b = new byte[256];
            int n = in.read(b);
            in.close();
            if (n <= 0) return false;
            // FileLog.processName() 同款：只取第一个
            // \0 之前的进程名（cmdline 后面还跟参数）。
            String cmd = new String(b, 0, n, "UTF-8");
            int z = cmd.indexOf('\0');
            if (z >= 0) cmd = cmd.substring(0, z);
            return "com.chenan.flymebobo"
                    .equals(cmd.trim());
        } catch (Throwable t) {
            return false;
        }
    }

    /** v1325: 读队时顺手清过期——App 进程清完
     * 落盘（prefs＋镜像，bumpSeq 让面板重读）；
     * SystemUI 进程只做内存过滤、不写盘（单写
     * 者原则，见 isAppProcess）。 */
    private static JSONArray pruneAndMaybePersist(
            Context ctx, JSONArray raw) {
        long now = System.currentTimeMillis();
        JSONArray kept = pruneExpired(raw, now);
        if (kept.length() != raw.length()
                && isAppProcess()) {
            saveQueue(ctx, kept);
            bumpSeq(ctx);
        }
        return kept;
    }

    // ---------- 名字归一 ----------

    /** 剥《》「」与空白，转小写，供链接匹配用。 */
    public static String normalizeName(String s) {
        if (s == null) return "";
        return s.replace("《", "").replace("》", "")
                .replace("「", "").replace("」", "")
                .replace(" ", "").replace("　", "")
                .toLowerCase(java.util.Locale.US).trim();
    }

    /** 取文本里第一个《歌名》；没有返回空。 */
    public static String parseSongName(String text) {
        if (text == null) return "";
        int a = text.indexOf('《');
        int b = a >= 0 ? text.indexOf('》', a + 1) : -1;
        if (a < 0 || b <= a + 1) return "";
        return text.substring(a + 1, b).trim();
    }

    // ---------- App 链接记忆 ----------

    /** v1292: 记下的链接（供自动检测深链从真实
     * 链接里学格式；包内可见）。 */
    static JSONArray recordedLinks(Context ctx) {
        return links(ctx);
    }

    private static JSONArray links(Context ctx) {
        try {
            JSONArray a = new JSONArray(linkPrefs(ctx).getString(
                    "links", "[]"));
            if (a.length() > 0) return a;
            // v1278: prefs 为空时读链接镜像——面板在
            // SystemUI 进程，App 私有 prefs 读出来永远
            // 是空；镜像是 saveLink 时同写的副本。
            JSONArray m = readLinkMirror();
            if (m != null) return m;
            return a;
        } catch (Throwable t) {
            return new JSONArray();
        }
    }

    private static void saveLinks(Context ctx,
            JSONArray a) {
        try {
            linkPrefs(ctx).edit().putString("links",
                    a.toString()).apply();
        } catch (Throwable ignored) {
        }
        // v1278: 同写磁盘镜像，供面板侧（SystemUI
        // 进程）读直达档链接。
        writeLinkMirror(ctx);
    }

    /** 记下一条链接（同名同类同包覆盖旧的，只留
     * 最新一条）。name 为空或 url 为空不记。 */
    public static boolean saveLink(Context ctx,
            String name, String kind, String pkg,
            String url) {
        if (ctx == null || name == null || kind == null
                || url == null) {
            return false;
        }
        name = name.trim();
        url = url.trim();
        if (name.isEmpty() || url.isEmpty()) return false;
        try {
            String nn = normalizeName(name);
            JSONArray a = links(ctx);
            JSONArray kept = new JSONArray();
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                if (kind.equals(o.optString("kind", ""))
                        && nn.equals(normalizeName(
                                o.optString("name", "")))
                        && (pkg == null || pkg.isEmpty()
                                || pkg.equals(o.optString(
                                        "pkg", "")))) {
                    continue;
                }
                kept.put(o);
            }
            JSONObject o = new JSONObject();
            o.put("name", name);
            o.put("kind", kind);
            o.put("pkg", pkg == null ? "" : pkg);
            o.put("url", url);
            o.put("ts", System.currentTimeMillis());
            kept.put(o);
            saveLinks(ctx, kept);
            FileLog.i("RecoCard link saved kind=" + kind
                    + " name=" + name + " pkg=" + pkg);
            return true;
        } catch (Throwable t) {
            FileLog.i("RecoCard link save fail " + t);
            return false;
        }
    }

    /** 按（类、名）找记忆里的链接：名归一后互含
     * 即算同一家；同包优先。 */
    public static JSONObject findLink(Context ctx,
            String kind, String name, String pkg) {
        if (ctx == null || name == null) return null;
        String nn = normalizeName(name);
        if (nn.isEmpty()) return null;
        try {
            JSONArray a = links(ctx);
            JSONObject best = null;
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                if (kind != null && !kind.isEmpty()
                        && !kind.equals(
                                o.optString("kind", ""))) {
                    continue;
                }
                String on = normalizeName(
                        o.optString("name", ""));
                if (on.isEmpty()) continue;
                if (!on.contains(nn) && !nn.contains(on)) {
                    continue;
                }
                if (best == null) best = o;
                if (pkg != null && !pkg.isEmpty()
                        && pkg.equals(o.optString(
                                "pkg", ""))) {
                    best = o;
                    break;
                }
            }
            return best;
        } catch (Throwable t) {
            return null;
        }
    }

    public static int linkCount(Context ctx) {
        if (ctx == null) return 0;
        try {
            return links(ctx).length();
        } catch (Throwable t) {
            return 0;
        }
    }

    public static List<JSONObject> allLinks(Context ctx) {
        List<JSONObject> out = new ArrayList<>();
        if (ctx == null) return out;
        try {
            JSONArray a = links(ctx);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o != null) out.add(o);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    // ---------- 打开分档 ----------

    /** 搜关键词的深链（只加核实过的两条：美团/
     * 淘宝；别的 App 没有核实过的深链，返回 null
     * 走只打开 App，别编深链。v1293：美团外卖
     * meituanwaimai://…search 拿掉——他手机上两
     * 次 ActivityNotFoundException（12-16 21:44、
     * 12-17 07:45），证实打不开；不替成美团主 App
     * 的深链（那还是写死），交给 v1292 的自动检
     * 测去学，测通哪个就学哪个；没学到之前只打开
     * App。v1289 例外：视频 App 搜剧深链——哔哩
     * 哔哩 bilibili://search?keyword=…已核实。v1348：
     * 四家搜剧深链按反编译报告改成核实过的格式（以前
     * 是按同款 pattern 猜的候选，三条都是错的：爱奇
     * 艺 iqiyi://search 不存在，腾讯 tenvideo:// 是旧
     * 式 scheme，优酷 youku://search 只开搜索页不带
     * 关键词）。爱奇艺没有带关键词的搜索深链
     * （iqiyi://mobile/search 只开搜索页，让用户自己
     * 打字），返回它；其余三家带关键词。resolveOpen
     * 里运行时验（queryIntentActivities 认不出就回落
     * 到只打开 App，不发错链；两处打开通道本来就有
     * 失败回落）。 */
    public static String searchUriFor(String pkg,
            String keyword) {
        if (pkg == null || keyword == null) return null;
        keyword = keyword.trim();
        if (keyword.isEmpty()) return null;
        try {
            String q = URLEncoder.encode(keyword, "UTF-8");
            if (PKG_MEITUAN.equals(pkg)) {
                return "imeituan://www.meituan.com/search?q="
                        + q;
            }
            if (PKG_TAOBAO.equals(pkg)) {
                return "taobao://s.taobao.com/search?q=" + q;
            }
            // v1293: 美团外卖分支已拿掉（见上面注释）——
            // 打不开的 meituanwaimai://…search 不再试；
            // 深链靠自动检测学，没学到之前走只打开 App。
            if ("tv.danmaku.bili".equals(pkg)) {
                return "bilibili://search?keyword=" + q;
            }
            if ("com.qiyi.video".equals(pkg)) {
                return "iqiyi://mobile/search";
            }
            if ("com.tencent.qqlive".equals(pkg)) {
                return "txvideo://v.qq.com/SearchPagerActivity"
                        + "?redirectType=1&searchKey=" + q;
            }
            if ("com.youku.phone".equals(pkg)) {
                return "youku://soku/searchresult?keyword="
                        + q;
            }
            if ("com.hunantv.imgo.activity".equals(pkg)) {
                return "imgotv://search?keyword=" + q;
            }
            // v1290: 音乐 App 搜歌深链（候选，scheme 已核
            // 实，search 路径是候选）——网易云 orpheus、
            // QQ音乐 qqmusic、酷狗 kugouURL、酷我 kuwo。
            // resolveOpen 里 song 档走 search 之前先运行
            // 时验（uriResolves），认不出就回落到只打开
            // App / MediaSession 续队列按播放，不发错链。
            if ("com.netease.cloudmusic".equals(pkg)) {
                return "orpheus://search?keyword=" + q;
            }
            if ("com.tencent.qqmusic".equals(pkg)) {
                return "qqmusic://search?keyword=" + q;
            }
            if ("com.kugou.android".equals(pkg)) {
                return "kugouURL://search?keyword=" + q;
            }
            if ("cn.kuwo.player".equals(pkg)) {
                return "kuwo://search?keyword=" + q;
            }
            // v1349: 魅族音乐搜歌深链——meizu-music://
            // search 只开搜索页、不带关键词（12.2.0
            // 反编译已验）；没有关键词路也比续队列
            // 强（wei 02:30 定：搜索在续队列前面，
            // 续队列只是没有搜索路时的最后兜底）。
            if ("com.meizu.media.music".equals(pkg)) {
                return "meizu-music://search";
            }
            // v1349: 咪咕搜歌深链（七家反编译报告已
            // 验：mgmusic://search-action?search_word=…）。
            if ("cmccwm.mobilemusic".equals(pkg)) {
                return "mgmusic://search-action?search_word="
                        + q;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** v1292: 带 ctx 的搜深链——自动检测到并测通
     * 的深链优先，写死的表只当 fallback（无 ctx
     * 的老方法原样保留，供无 ctx 的调用方）。 */
    public static String searchUriFor(Context ctx,
            String pkg, String keyword) {
        if (ctx != null && pkg != null
                && keyword != null) {
            String detected = RootAppDb
                    .detectedSearchUri(ctx, pkg, keyword);
            if (detected != null) return detected;
        }
        return searchUriFor(pkg, keyword);
    }

    /** v1289: 这条深链系统认不认得出接手 App（
     * queryIntentActivities 有结果才算认得出）。
     * video 档搜剧深链走 search 之前先验这个。 */
    public static boolean uriResolves(Context ctx,
            String uri) {
        if (ctx == null || uri == null
                || uri.isEmpty()) return false;
        try {
            android.content.Intent it =
                    new android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse(uri));
            java.util.List<android.content.pm.ResolveInfo> rs =
                    ctx.getPackageManager()
                            .queryIntentActivities(it, 0);
            return rs != null && !rs.isEmpty();
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** 包名 → 面板上显示的 App 名（RobotTool 的
     * 别名表同口径，核实过的才写）。 */
    public static String appDisplayName(String pkg) {
        if (pkg == null || pkg.isEmpty()) return "音乐 App";
        if (PKG_MEITUAN.equals(pkg)) return "美团";
        if (PKG_TAOBAO.equals(pkg)) return "淘宝";
        if (PKG_WAIMAI.equals(pkg)) return "美团外卖";
        if ("com.jingdong.app.mall".equals(pkg)) {
            return "京东";
        }
        if ("com.xunmeng.pinduoduo".equals(pkg)) {
            return "拼多多";
        }
        if ("me.ele".equals(pkg)) return "饿了么";
        if ("com.tencent.qqmusic".equals(pkg)) {
            return "QQ音乐";
        }
        if ("com.netease.cloudmusic".equals(pkg)) {
            return "网易云音乐";
        }
        if ("com.kugou.android".equals(pkg)) return "酷狗";
        if ("cn.kuwo.player".equals(pkg)) return "酷我";
        if ("cmccwm.mobilemusic".equals(pkg)) {
            return "咪咕音乐";
        }
        if ("com.apple.android.music".equals(pkg)) {
            return "Apple Music";
        }
        if ("com.luna.music".equals(pkg)) {
            return "汽水音乐";
        }
        if ("com.meizu.media.music".equals(pkg)) {
            return "魅族音乐";
        }
        if ("tv.danmaku.bili".equals(pkg)) {
            return "哔哩哔哩";
        }
        if ("com.qiyi.video".equals(pkg)) {
            return "爱奇艺";
        }
        if ("com.tencent.qqlive".equals(pkg)) {
            return "腾讯视频";
        }
        if ("com.youku.phone".equals(pkg)) {
            return "优酷";
        }
        if ("com.hunantv.imgo.activity".equals(pkg)) {
            return "芒果TV";
        }
        return pkg;
    }

    /** 买东西的渠道名 → 包名（补货提醒用：上次在
     * 哪买的就走哪家；对不上时返回空，调用方按
     * 淘宝默认——自定口径，见交付说明）。 */
    public static String pkgForShopLabel(String label) {
        if (label == null) return "";
        if (label.contains("淘宝")) return PKG_TAOBAO;
        if (label.contains("美团外卖")) return PKG_WAIMAI;
        if (label.contains("美团")) return PKG_MEITUAN;
        if (label.contains("京东")) {
            return "com.jingdong.app.mall";
        }
        if (label.contains("拼多多")) {
            return "com.xunmeng.pinduoduo";
        }
        if (label.contains("饿了么")) return "me.ele";
        return "";
    }

    public static boolean isKnownMusicPkg(String pkg) {
        if (pkg == null) return false;
        for (String p : MUSIC_PKGS) {
            if (p.equals(pkg)) return true;
        }
        return false;
    }

    /** 打开方案：先查记忆里的直达链（有就直达），
     * 没有就搜关键词的深链（核实过的三家），再
     * 没有就只打开 App。 */
    public static OpenPlan resolveOpen(Context ctx,
            Card c) {
        OpenPlan p = new OpenPlan();
        if (c == null) {
            p.mode = "";
            p.detail = "没有推荐卡";
            return p;
        }
        String kw = c.keyword != null
                && !c.keyword.isEmpty() ? c.keyword
                : c.name;
        // v1288: 附近推荐直接导航——navi 档不走
        // root/链接/搜索三档，直接给高德 keywordNavi
        // 深链（按名搜终点、选定后直接导航），走
        // direct 档由 ACTION_VIEW 拉起。
        if ("navi".equals(c.kind)) {
            String uri = naviUriFor(kw);
            if (uri != null) {
                p.mode = "direct";
                p.uri = uri;
                p.pkg = PKG_AMAP;
                p.detail = "打开高德导航去「" + kw + "」";
                return p;
            }
            p.mode = "";
            p.detail = "不知道导航去哪";
            return p;
        }
        // v1285: 直达三档——先走 root 直达档
        // （RootDirect：root 读到的直达地址；音乐
        // 类走 v1284 前台唤醒，不编 uri）。root 档
        // 验不过就往下走原有的记下链接/搜索兜底，
        // 不冒充直达。
        RootDirect.Plan root = RootDirect.resolve(ctx,
                c.pkg, c.kind, kw);
        if (RootDirect.TIER_ROOT.equals(root.tier)
                && root.verified) {
            p.mode = "direct";
            p.uri = root.uri;
            p.pkg = root.pkg;
            p.detail = root.detail;
            return p;
        }
        JSONObject link = findLink(ctx, c.kind, c.name,
                c.pkg);
        if (link != null) {
            p.mode = "direct";
            p.uri = link.optString("url", "");
            p.pkg = link.optString("pkg", c.pkg);
            p.detail = "记忆里有链接，直接打开"
                    + appDisplayName(p.pkg) + "里的「"
                    + link.optString("name", c.name)
                    + "」";
            return p;
        }
        String uri = searchUriFor(ctx, c.pkg, kw);
        if (uri != null) {
            // v1289/v1290: video 档搜剧、song 档搜歌深链
            // 运行时验——只有系统认得出接手 App 才走
            // search，否则回落到只打开 App（video）或
            // MediaSession 续队列（song 在 play 侧另行
            // 回落，这里只不发错链）。
            if (("video".equals(c.kind)
                    || "song".equals(c.kind))
                    && !uriResolves(ctx, uri)) {
                FileLog.i("RecoCard search uri"
                        + " no handler kind=" + c.kind
                        + " pkg=" + c.pkg);
            } else {
                p.mode = "search";
                p.uri = uri;
                p.pkg = c.pkg;
                p.detail = "打开" + appDisplayName(c.pkg)
                        + "并搜「" + kw + "」";
                return p;
            }
        }
        if (c.pkg != null && !c.pkg.isEmpty()) {
            p.mode = "launch";
            p.pkg = c.pkg;
            p.detail = "只打开" + appDisplayName(c.pkg)
                    + "（这家没有核实过的搜深链）";
            return p;
        }
        p.mode = "";
        p.detail = "不知道打开哪个 App";
        return p;
    }

    // ---------- 分享来的链接 ----------

    /** 链接 → 包名（按 host/scheme 认，只认核实
     * 过的几家；认不出返回空）。 */
    public static String pkgForUrl(String url) {
        if (url == null) return "";
        String u = url.toLowerCase(java.util.Locale.US);
        if (u.startsWith("imeituan://")
                || u.contains("meituan.com")) {
            return PKG_MEITUAN;
        }
        if (u.startsWith("taobao://")
                || u.contains("taobao.com")
                || u.contains("tmall.com")) {
            return PKG_TAOBAO;
        }
        if (u.startsWith("meituanwaimai://")) {
            return PKG_WAIMAI;
        }
        if (u.contains("jingdong.com")
                || u.contains("jd.com")) {
            return "com.jingdong.app.mall";
        }
        if (u.contains("pinduoduo.com")) {
            return "com.xunmeng.pinduoduo";
        }
        if (u.contains("ele.me")) return "me.ele";
        // v1349: 视频封面页地址 → 平台包（分享入
        // 口与扣链接那路用；封面地址形见
        // MediaPlay.extractIdFromUrl）。
        if (u.contains("v.qq.com")) {
            return "com.tencent.qqlive";
        }
        if (u.contains("mgtv.com")) {
            return "com.hunantv.imgo.activity";
        }
        if (u.contains("youku.com")) {
            return "com.youku.phone";
        }
        if (u.contains("bilibili.com")
                || u.contains("b23.tv")) {
            return "tv.danmaku.bili";
        }
        if (u.contains("iqiyi.com")) {
            return "com.qiyi.video";
        }
        return "";
    }

    /** 从一段分享文字里取第一个链接（http/https
     * 或已知 App 的 scheme）。 */
    public static String extractUrl(String text) {
        if (text == null) return "";
        try {
            java.util.regex.Matcher m =
                    java.util.regex.Pattern.compile(
                            "(https?://\\S+|imeituan://\\S+"
                            + "|taobao://\\S+"
                            + "|meituanwaimai://\\S+)")
                            .matcher(text);
            if (!m.find()) return "";
            String u = m.group(1);
            while (u.length() > 0 && ",.;!?)]}".indexOf(
                    u.charAt(u.length() - 1)) >= 0) {
                u = u.substring(0, u.length() - 1);
            }
            return u;
        } catch (Throwable t) {
            return "";
        }
    }

    /** 分享来的文字里有链接就记下来：名字取第
     * 一行去链接后的文字（截 20 字）；类按包名
     * 定（美团的算店，淘宝/京东/拼多多的算东西，
     * 其余算店）。返回记下的名字，没有链接返回
     * 空。 */
    public static String saveFromShare(Context ctx,
            String text) {
        if (ctx == null || text == null) return "";
        String url = extractUrl(text);
        if (url.isEmpty()) return "";
        String pkg = pkgForUrl(url);
        String name = text.replace(url, " ")
                .replace("\n", " ").trim();
        if (name.length() > 20) {
            name = name.substring(0, 20).trim();
        }
        if (name.isEmpty()) {
            name = appDisplayName(pkg);
        }
        // v1349: 视频平台封面页分享进来是 video 卡
        // （扣链接那路按 kind=video 找链接；分享文字
        // 里带剧名，saveLink 的 name 就是剧名）。
        String kind = "com.tencent.qqlive".equals(pkg)
                || "com.hunantv.imgo.activity".equals(pkg)
                || "com.youku.phone".equals(pkg)
                || "tv.danmaku.bili".equals(pkg)
                || "com.qiyi.video".equals(pkg)
                ? "video"
                : (PKG_TAOBAO.equals(pkg)
                || "com.jingdong.app.mall".equals(pkg)
                || "com.xunmeng.pinduoduo".equals(pkg)
                ? "item" : "shop");
        if (saveLink(ctx, name, kind, pkg, url)) {
            return name;
        }
        return "";
    }
}
