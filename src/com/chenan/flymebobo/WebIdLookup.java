package com.chenan.flymebobo;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/** v1343: 网页查 ID（wei 2026-12-19 19:03 定「全部
 * 接入吧」＋19:08–19:09 口径）——AI 给不出真 songmid
 * （v1342 真机实锤：同一首歌两次两个 songmid、歌手
 * 也对不上；Lemon 那次 App 续了上一首晴天），ID 改
 * 走网页查。模块拿歌名去网页播放平台搜，拿到一串候
 * 选结果（每条带标题、歌手、ID），本地从里面挑
 * 对的那一首（v1355 起，wei 2026-12-22 定「本地负
 * 责查询 id」；挑好的 ID 再交给 AI 核验一次，v1356，
 * wei 同日定「本地挑选然后交给 ai 核验」「不做双
 * 证」；ID 只能从搜索结果里拿，搜不到回 {}，绝不
 * 许自己编；歌名、歌手、ID 三者须在同一条候选结
 * 果里对得上；模块 AI 本身不上网——先把列表抓回
 * 来再本地挑、AI 核验，项目既定原则）。
 * 七家音乐平台全接（QQ音乐/魅族、网易、酷狗、酷我、
 * 咪咕、苹果走 iTunes 公开接口、汽水待定）＋视频五家
 * （哔哩哔哩、爱奇艺、优酷有验证过的查 ID 路；腾讯
 * 视频 v1349 走 DDG 搜封面地址扣链接，芒果TV 见
 * supported 注释——链接来源只剩打开/分享过的封
 * 面地址）。
 * 查不到回落老路（搜剧深链/续队列），不回落到 AI 给
 * ID。QQ 搜歌接口（c.y.qq.com）是 500，
 * 备用 musicu.fcg 的 DoSearchForQQMusicDesktop 回
 * 200 但 sum=0（搜什么都是 0，2026-12-19 19:45
 * curl＋真机双验证）——v1344 起 QQ 只走
 * shc.y.qq.com 的 search_for_qq_cp（不用 g_tk/uin；
 * 退后→001L1lqm4UAdyo、怎么办我爱你→004Y4P2B38wx02，
 * 已验）。
 * v1348: 视频查 ID——爱奇艺走 so.iqiyi.com 搜剧页内
 * 嵌 JSON（一次抓全 tvid＋aid＋cid，2026-12-20 curl
 * 已验）；优酷走 search.youku.com/api/search（JSON，
 * 2026-12-20 curl 已验，凡人修仙传第 1 集 videoId
 * XNjQ3MTc1MDYwMA==）；腾讯视频 pbaccess trpc 回
 * 10401、芒果TV pcweb 参数异常＋mobileso 403，本机
 * 验证没有能匿名用的查 ID 路，本版不支持。
 *
 * 解析不用 org.json——JVM 离线测试里 org.json 是
 * Stub（会抛），手写解析是唯一出路（与 MediaPlay.
 * jsonStringField 同路）。抓取走 HttpURLConnection，
 * 5s/5s，浏览器 UA＋Referer（与 NS.httpGetText 同形）。
 * 纯逻辑（URL/回包解析/挑歌校验）不碰 Context，可
 * 离线单测；抓取只在后台线程调，别在主线程。 */
public final class WebIdLookup {

    // ---------- 平台包名 ----------

    public static final String PKG_MEIZU =
            "com.meizu.media.music";
    public static final String PKG_QQ =
            "com.tencent.qqmusic";
    public static final String PKG_NETEASE =
            "com.netease.cloudmusic";
    public static final String PKG_KUGOU =
            "com.kugou.android";
    public static final String PKG_KUWO =
            "cn.kuwo.player";
    public static final String PKG_MIGU =
            "cmccwm.mobilemusic";
    public static final String PKG_APPLE =
            "com.apple.android.music";
    /** 汽水：报告里的包名是 com.luna.music（brief
     * 里的 com.ss.android.luna 是错的，见七家报告
     * §7）。搜歌接口没确认，本版不支持网页查 ID。 */
    public static final String PKG_QISHUI =
            "com.luna.music";
    public static final String PKG_BILI =
            "tv.danmaku.bili";
    /** v1348: 视频四家（反编译报告
     * ~/workspace/research_notes/video-direct-play-
     * deeplinks-20261220/report-4-platforms.md）。 */
    public static final String PKG_IQIYI =
            "com.qiyi.video";
    public static final String PKG_QQLIVE =
            "com.tencent.qqlive";
    public static final String PKG_YOUKU =
            "com.youku.phone";
    public static final String PKG_MANGO =
            "com.hunantv.imgo.activity";

    /** 浏览器 UA（搜歌接口加浏览器头才肯回数据）。 */
    public static final String UA =
            "Mozilla/5.0 (Linux; Android 13; Mobile) "
            + "AppleWebKit/537.36 (KHTML, like Gecko) "
            + "Chrome/120.0.0.0 Mobile Safari/537.36";

    /** 一次返回几条候选（够本地挑＋AI 核验，也够区分同名歌）。 */
    public static final int CANDIDATE_LIMIT = 3;

    // ---------- 候选结果 ----------

    /** 网页搜索返回的一条候选：标题＋歌手＋ID。
     * id2/idKind2 只苹果用（trackId＋collectionId）；
     * id3/idKind3 只爱奇艺用（tvid＋aid＋cid）。 */
    public static final class Candidate {
        public String title = "";
        public String singer = "";
        public String id = "";
        public String idKind = "";
        public String id2 = "";
        public String idKind2 = "";
        public String id3 = "";
        public String idKind3 = "";

        public Candidate() {
        }

        public Candidate(String t, String s, String i,
                String k) {
            title = t == null ? "" : t;
            singer = s == null ? "" : s;
            id = i == null ? "" : i;
            idKind = k == null ? "" : k;
        }
    }

    /** 一次查找的结果：候选列表＋走了哪条路＋失败原因。
     * cands 空时 failWhy 写明原因（unsupported /
     * no-match / http-<码> / empty-title）。route 写
     * 明这次走的是哪条路（qq-shc / netease-search …），
     * attempts 写明这次抓了几次（v1357：B 站 412 重试
     * 最多 3 次；别的路永远是 1），调用方记 FileLog。 */
    public static final class LookupResult {
        public List<Candidate> cands = new ArrayList<>();
        public String route = "";
        public String failWhy = "";
        public int httpCode = 0;
        public int attempts = 1;
    }

    // ---------- 网络（可注入桩） ----------

    public static final class FetchOut {
        public String body = "";
        public int code = 0;
        public String err = "";
    }

    /** 抓取口：postBody 非空时 POST JSON，否则 GET。 */
    public interface Fetcher {
        FetchOut fetch(String url, String referer,
                String postBody);
    }

    /** 生产抓取（与 NS.httpGetText 同形：5s/5s、
     * 浏览器 UA、Referer；POST 时 Content-Type 是
     * application/json）。 */
    public static final class HttpFetcher implements Fetcher {
        @Override
        public FetchOut fetch(String url, String referer,
                String postBody) {
            FetchOut out = new FetchOut();
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(url)
                        .openConnection();
                c.setConnectTimeout(5000);
                c.setReadTimeout(5000);
                c.setRequestProperty("User-Agent", UA);
                c.setRequestProperty("Accept",
                        "application/json, text/plain, */*");
                if (referer != null && !referer.isEmpty()) {
                    c.setRequestProperty("Referer", referer);
                }
                if (postBody != null) {
                    c.setRequestMethod("POST");
                    c.setDoOutput(true);
                    c.setRequestProperty("Content-Type",
                            "application/json; charset=UTF-8");
                    OutputStream os = c.getOutputStream();
                    os.write(postBody.getBytes("UTF-8"));
                    os.flush();
                    os.close();
                } else {
                    c.setRequestMethod("GET");
                }
                out.code = c.getResponseCode();
                InputStream in = out.code >= 200
                        && out.code < 300
                        ? c.getInputStream()
                        : c.getErrorStream();
                if (in != null) {
                    BufferedReader br = new BufferedReader(
                            new InputStreamReader(in, "UTF-8"));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) {
                        sb.append(line).append('\n');
                    }
                    br.close();
                    out.body = sb.toString();
                }
            } catch (Throwable t) {
                out.err = t == null ? ""
                        : String.valueOf(t.getMessage());
                if (out.err == null) out.err = "";
            } finally {
                if (c != null) c.disconnect();
            }
            return out;
        }
    }

    // ---------- 是否支持网页查 ID ----------

    /** Qishui（com.luna.music）没确认搜歌接口，本版
     * 不支持；别的未知包也不支持。
     * v1348: 视频五家——哔哩哔哩、爱奇艺、优酷有验
     * 证过的网页查 ID 路；腾讯视频（pbaccess trpc
     * 回 10401，搜页是空壳）与芒果TV（pcweb 参数异
     * 常、mobileso 403、搜页是空壳）从本机 curl 验
     * 证没有能匿名用的查 ID 路，本版不支持，管线回
     * 落到已核实的带关键词搜索深链（见 RecoCard.
     * searchUriFor），不编 ID；真机（运营商 IP）上
     * 若有路，下版再接。 */
    public static boolean supported(String pkg,
            String kind) {
        if (pkg == null) return false;
        if (MediaPlay.KIND_VIDEO.equals(kind)) {
            return PKG_BILI.equals(pkg)
                    || PKG_IQIYI.equals(pkg)
                    || PKG_YOUKU.equals(pkg);
        }
        return PKG_MEIZU.equals(pkg)
                || PKG_QQ.equals(pkg)
                || PKG_NETEASE.equals(pkg)
                || PKG_KUGOU.equals(pkg)
                || PKG_KUWO.equals(pkg)
                || PKG_MIGU.equals(pkg)
                || PKG_APPLE.equals(pkg);
    }

    // ---------- 查 ID（入口） ----------

    /** 查 ID：拿歌名去网页播放平台搜，返回候选列表。
     * 不挑最佳匹配——挑是本地的活（见
     * pickMediaIdLocally），v1356 起挑好的 ID 再交
     * 给 AI 核验一次（见 buildVerifyPrompt /
     * parseMediaVerify）。失败时 cands 为空、failWhy
     * 写明原因。后台线程调，别在主线程。 */
    public static LookupResult search(String title,
            String singer, String pkg, String kind) {
        return search(title, singer, pkg, kind,
                new HttpFetcher());
    }

    public static LookupResult search(String title,
            String singer, String pkg, String kind,
            Fetcher fetcher) {
        LookupResult r = new LookupResult();
        if (title == null || title.trim().isEmpty()) {
            r.failWhy = "empty-title";
            return r;
        }
        String t = title.trim();
        String s = singer == null ? "" : singer.trim();
        if (fetcher == null) fetcher = new HttpFetcher();
        if (MediaPlay.KIND_VIDEO.equals(kind)) {
            if (PKG_BILI.equals(pkg)) {
                return fetchParseBiliRetry(fetcher,
                        biliSearchUrl(t),
                        "https://www.bilibili.com/",
                        null, "bili-search",
                        new BiliParser());
            }
            if (PKG_IQIYI.equals(pkg)) {
                return fetchParse(fetcher,
                        iqiyiSearchUrl(t),
                        "https://www.iqiyi.com/",
                        null, "iqiyi-search",
                        new IqiyiParser());
            }
            if (PKG_YOUKU.equals(pkg)) {
                return fetchParse(fetcher,
                        youkuSearchUrl(t),
                        "https://www.youku.com/",
                        null, "youku-search",
                        new YoukuParser());
            }
            // 腾讯视频 / 芒果TV：本机验证没有能匿名用
            // 的查 ID 路（见 supported 注释），不支持。
            r.failWhy = "unsupported";
            return r;
        }
        if (PKG_MEIZU.equals(pkg) || PKG_QQ.equals(pkg)) {
            return searchQq(t, s, fetcher);
        }
        if (PKG_NETEASE.equals(pkg)) {
            return fetchParse(fetcher,
                    neteaseSearchUrl(t, s),
                    "https://music.163.com/",
                    null, "netease-search",
                    new NeteaseParser());
        }
        if (PKG_KUGOU.equals(pkg)) {
            return fetchParse(fetcher,
                    kugouSearchUrl(t),
                    "https://www.kugou.com/",
                    null, "kugou-search",
                    new KugouParser());
        }
        if (PKG_KUWO.equals(pkg)) {
            return fetchParse(fetcher,
                    kuwoSearchUrl(t),
                    "https://www.kuwo.cn/",
                    null, "kuwo-search",
                    new KuwoParser());
        }
        if (PKG_MIGU.equals(pkg)) {
            return fetchParse(fetcher,
                    miguSearchUrl(t),
                    "https://m.music.migu.cn/",
                    null, "migu-search",
                    new MiguParser());
        }
        if (PKG_APPLE.equals(pkg)) {
            return fetchParse(fetcher,
                    appleSearchUrl(t),
                    null, null, "itunes-search",
                    new AppleParser());
        }
        r.failWhy = "unsupported";
        return r;
    }

    /** v1344: QQ 只走 shc.y.qq.com 搜歌接口（v1343 的
     * 两路都死了：c.y.qq.com 是 500；musicu.fcg 的
     * DoSearchForQQMusicDesktop 回 200 但 sum=0，搜
     * 什么都是 0，连退后都搜不到——2026-12-19 19:45
     * curl＋真机双验证，musicu 备用已撤）。shc 那条
     * 不用 g_tk/uin，退后→001L1lqm4UAdyo、怎么办我爱
     * 你→004Y4P2B38wx02，已验。失败时 failWhy 写清
     * 路由＋HTTP 码，回落，不回落到 AI 给 ID。 */
    private static LookupResult searchQq(String t,
            String s, Fetcher fetcher) {
        return fetchParse(fetcher, qqSearchUrl(t, s),
                "https://y.qq.com/", null, "qq-shc",
                new QqShcParser());
    }

    /** 抓一次、解析一次：body 空回 http-<码>，解析
     * 出 0 条回 no-match。 */
    private static LookupResult fetchParse(Fetcher fetcher,
            String url, String referer, String postBody,
            String route, Parser parser) {
        LookupResult r = new LookupResult();
        r.route = route;
        FetchOut f = fetcher.fetch(url, referer, postBody);
        r.httpCode = f.code;
        if (f.body == null || f.body.isEmpty()) {
            r.failWhy = "http-" + f.code
                    + (f.err == null || f.err.isEmpty()
                            ? "" : " " + f.err);
            return r;
        }
        r.cands = parser.parse(f.body);
        if (r.cands.isEmpty()) r.failWhy = "no-match";
        return r;
    }

    /** v1357: B 站搜 412 重试（只这条路）。412 是 B 站
     * 反爬（request was banned），不是没搜到；单次大
     * 概一半能过，拦几秒就放行（2026-12-22 早上 curl
     * 复现：5 部剧 4 部第 3 次过，余罪 3 次都不过；
     * v1355 真机 17 次 412）。412 就隔 2 秒再试，最
     * 多 3 次；3 次都不过按老路回空（failWhy http-412
     * 或 no-match），调用方照常回落搜索卡。attempts
     * 写进结果里，调用方记进 id=web 那行。后台线程
     * 调，别在主线程（sleep 2 秒）。 */
    private static final int BILI_RETRY_MAX = 3;
    private static final long BILI_RETRY_WAIT_MS = 2000;

    private static LookupResult fetchParseBiliRetry(
            Fetcher fetcher, String url, String referer,
            String postBody, String route, Parser parser) {
        LookupResult r = null;
        for (int attempt = 1;
                attempt <= BILI_RETRY_MAX; attempt++) {
            r = fetchParse(fetcher, url, referer,
                    postBody, route, parser);
            r.attempts = attempt;
            if (r.httpCode != 412
                    || attempt >= BILI_RETRY_MAX) {
                return r;
            }
            try {
                Thread.sleep(BILI_RETRY_WAIT_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return r;
            }
        }
        return r;
    }

    private interface Parser {
        List<Candidate> parse(String body);
    }

    private static final class QqShcParser implements Parser {
        @Override
        public List<Candidate> parse(String body) {
            return parseQqShc(body);
        }
    }

    private static final class BiliParser implements Parser {
        @Override
        public List<Candidate> parse(String body) {
            return parseBili(body);
        }
    }

    private static final class NeteaseParser
            implements Parser {
        @Override
        public List<Candidate> parse(String body) {
            return parseNetease(body);
        }
    }

    private static final class KugouParser
            implements Parser {
        @Override
        public List<Candidate> parse(String body) {
            return parseKugou(body);
        }
    }

    private static final class KuwoParser implements Parser {
        @Override
        public List<Candidate> parse(String body) {
            return parseKuwo(body);
        }
    }

    private static final class MiguParser implements Parser {
        @Override
        public List<Candidate> parse(String body) {
            return parseMigu(body);
        }
    }

    private static final class AppleParser implements Parser {
        @Override
        public List<Candidate> parse(String body) {
            return parseApple(body);
        }
    }

    private static final class IqiyiParser implements Parser {
        @Override
        public List<Candidate> parse(String body) {
            return parseIqiyi(body);
        }
    }

    private static final class YoukuParser implements Parser {
        @Override
        public List<Candidate> parse(String body) {
            return parseYouku(body);
        }
    }

    private static final class DdgParser implements Parser {
        @Override
        public List<Candidate> parse(String body) {
            return parseDdg(body);
        }
    }

    /** v1349: 封面页地址 → 平台包名（扣链接那路用：
     * 地址本身说明是哪家，不用 intent 的调用包）。
     * 只认下面五家，别的不认回 ""。 */
    public static String pkgForCoverUrl(String url) {
        if (url == null) return "";
        try {
            String u = url.trim();
            int schemeEnd = u.indexOf("://");
            if (schemeEnd < 0) return "";
            String rest = u.substring(schemeEnd + 3);
            int slash = rest.indexOf('/');
            String host = slash < 0 ? rest
                    : rest.substring(0, slash);
            String hostLow =
                    host.toLowerCase(java.util.Locale.US);
            if (hostLow.startsWith("www.")) {
                hostLow = hostLow.substring(4);
            }
            if ("v.qq.com".equals(hostLow)) {
                return PKG_QQLIVE;
            }
            if ("mgtv.com".equals(hostLow)
                    || "m.mgtv.com".equals(hostLow)) {
                return PKG_MANGO;
            }
            if ("v.youku.com".equals(hostLow)
                    || "m.youku.com".equals(hostLow)
                    || "youku.com".equals(hostLow)) {
                return PKG_YOUKU;
            }
            if ("bilibili.com".equals(hostLow)
                    || hostLow.endsWith(".bilibili.com")) {
                return PKG_BILI;
            }
            if ("iqiyi.com".equals(hostLow)
                    || hostLow.endsWith(".iqiyi.com")) {
                return PKG_IQIYI;
            }
            return "";
        } catch (Throwable t) {
            return "";
        }
    }

    /** v1349: DuckDuckGo html 端点搜剧（只腾讯视频
     * 用，2026-12-20 curl 已验：桌面头与移动头都
     * 回 200 拿得到 cover 地址，但间歇回 202 挑战
     * 页——202 当 no-match 回落，不重试。Bing 已验
     * 不出封面地址、百度/搜狗 302 拦机器人，都不用；
     * 芒果在 DDG 上拿不到 /b/ 地址（只给 /s/ 专题页，
     * 页本身也是空壳），芒果不走这条。 */
    static String ddgSearchUrl(String title) {
        return "https://html.duckduckgo.com/html/?q="
                + urlEncode(title + " 腾讯视频");
    }

    /** v1349: DDG html 结果页 → 腾讯候选。结果块是
     * <a class="result__a" href="//duckduckgo.com/l/
     * ?uddg=<URL 编码的目标地址>&rut=…">标题</a>：
     * 解出 uddg（URL 解码）、只认 v.qq.com/x/cover/
     * 形、从地址里抠 cid（＋vid），标题取 a 的文本
     * （去标签、解实体）。标题不洗——挑歌校验用互
     * 含比（v1346），「现在就出发第4季_综艺_…_腾讯
     * 视频」含「现在就出发第4季」就算对得上。202
     * 挑战页里没有 result__a，回 0 条 → no-match。 */
    static List<Candidate> parseDdg(String body) {
        List<Candidate> out = new ArrayList<>();
        if (body == null || body.isEmpty()) return out;
        java.util.HashSet<String> seen =
                new java.util.HashSet<>();
        int from = 0;
        while (out.size() < CANDIDATE_LIMIT) {
            int a = body.indexOf("result__a", from);
            if (a < 0) break;
            int href = body.indexOf("href=\"", a);
            if (href < 0) break;
            int hs = href + 6;
            int he = body.indexOf('"', hs);
            if (he < 0) break;
            String h = body.substring(hs, he);
            int u = h.indexOf("uddg=");
            String target = "";
            if (u >= 0) {
                int us = u + 5;
                int ue = h.indexOf("&amp;", us);
                if (ue < 0) ue = h.indexOf('&', us);
                if (ue < 0) ue = h.length();
                try {
                    target = java.net.URLDecoder.decode(
                            h.substring(us, ue), "UTF-8");
                } catch (Throwable t) {
                    target = "";
                }
            }
            int gt = body.indexOf('>', he);
            int close = gt < 0 ? -1
                    : body.indexOf("</a>", gt);
            String title = "";
            if (gt >= 0 && close > gt) {
                title = decodeEntities(stripTags(
                        body.substring(gt + 1, close))).trim();
            }
            from = close < 0 ? he + 1 : close + 4;
            if (target.isEmpty() || title.isEmpty()) {
                continue;
            }
            MediaPlay.MediaId mid =
                    MediaPlay.extractIdFromUrl(target);
            if (mid == null) continue;
            if (!"cid".equals(mid.idKind)) continue;
            if (!seen.add(mid.id)) continue;
            Candidate c = new Candidate(title, "", mid.id,
                    mid.idKind);
            c.id2 = mid.id2;
            c.idKind2 = mid.idKind2;
            out.add(c);
        }
        return out;
    }

    /** v1349: 扣链接查 ID（wei 02:28 定）——API/网页
     * 搜不到时再走这条。本版只接腾讯视频（DDG html
     * 端点，curl 已验）；芒果没有验过的引擎路，不
     * 接（只剩打开过的链接那路）。别的包/kind 回
     * unsupported。 */
    public static LookupResult searchLink(String title,
            String pkg, String kind) {
        return searchLink(title, pkg, kind,
                new HttpFetcher());
    }

    public static LookupResult searchLink(String title,
            String pkg, String kind, Fetcher fetcher) {
        LookupResult r = new LookupResult();
        if (title == null || title.trim().isEmpty()) {
            r.failWhy = "empty-title";
            return r;
        }
        if (!MediaPlay.KIND_VIDEO.equals(kind)
                || !PKG_QQLIVE.equals(pkg)) {
            r.failWhy = "unsupported";
            return r;
        }
        return fetchParse(fetcher, ddgSearchUrl(title.trim()),
                "https://duckduckgo.com/", null, "ddg",
                new DdgParser());
    }

    // ---------- 搜歌 URL / 请求体（纯逻辑） ----------

    static String queryTitle(String title, String singer) {
        String q = title == null ? "" : title.trim();
        if (singer != null && !singer.trim().isEmpty()) {
            q += " " + singer.trim();
        }
        return q;
    }

    static String urlEncode(String s) {
        if (s == null) return "";
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Throwable ignored) {
            return s;
        }
    }

    /** v1344: QQ 搜歌只走 shc.y.qq.com（lyrix 的
     * search2 那条；g_tk/uin 不用也行，已验）。 */
    static String qqSearchUrl(String title, String singer) {
        return "https://shc.y.qq.com/soso/fcgi-bin/"
                + "search_for_qq_cp?format=json"
                + "&inCharset=utf-8&outCharset=utf-8"
                + "&notice=0&platform=h5&needNewCode=1"
                + "&zhidaqu=1&catZhida=1&t=0&flag=1"
                + "&ie=utf-8&sem=&aggr=0&perpage="
                + CANDIDATE_LIMIT + "&n=" + CANDIDATE_LIMIT
                + "&p=1&remoteplace=txt.mqq.all&w="
                + urlEncode(queryTitle(title, singer));
    }

    /** 网易：歌词联网那路已在真机上走通过同接口。 */
    static String neteaseSearchUrl(String title,
            String singer) {
        return "https://music.163.com/api/search/get/web"
                + "?type=1&limit=" + CANDIDATE_LIMIT
                + "&s=" + urlEncode(queryTitle(title, singer));
    }

    static String kugouSearchUrl(String title) {
        return "https://mobilecdn.kugou.com/api/v3/search/"
                + "song?keyword=" + urlEncode(title)
                + "&page=1&pagesize=" + CANDIDATE_LIMIT
                + "&showtype=10";
    }

    /** 酷我 r.s 回的是单引号 JS 字面量（不是严格
     * JSON），见 parseKuwo；走 https（避开明文流量）。 */
    static String kuwoSearchUrl(String title) {
        return "https://search.kuwo.cn/r.s?client=kt&all="
                + urlEncode(title) + "&pn=0&rn="
                + CANDIDATE_LIMIT
                + "&ft=music&rformat=json&encoding=utf8";
    }

    static String miguSearchUrl(String title) {
        return "https://m.music.migu.cn/migu/remoting/"
                + "scr_search_tag?rows=" + CANDIDATE_LIMIT
                + "&type=2&keyword=" + urlEncode(title)
                + "&pgc=1";
    }

    /** iTunes 公开接口，不用 key。 */
    static String appleSearchUrl(String title) {
        return "https://itunes.apple.com/search?term="
                + urlEncode(title)
                + "&media=music&entity=song&limit="
                + CANDIDATE_LIMIT + "&country=CN";
    }

    static String biliSearchUrl(String title) {
        return "https://api.bilibili.com/x/web-interface/"
                + "search/type?keyword=" + urlEncode(title)
                + "&search_type=video&page=1&page_size="
                + CANDIDATE_LIMIT;
    }

    /** v1348: 爱奇艺搜剧页（so.iqiyi.com/so/q_<剧名>）。
     * 2026-12-20 curl 已验：回包 HTML 里内嵌 JSON 对象，
     * 每条带 displayName（剧名）＋albumId＋videoId
     * （=tvid）＋channelId（=cid），一次抓全三件套
     * （奔跑吧→奔跑吧大湾区篇 albumId 5697483204143901
     * / tvid 4275243159971800 / cid 6，与反编译报告
     * 的真例一致）。 */
    static String iqiyiSearchUrl(String title) {
        return "https://so.iqiyi.com/so/q_"
                + urlEncode(title);
    }

    /** v1348: 优酷搜剧接口（search.youku.com/api/search）。
     * 2026-12-20 curl 已验：JSON，pageComponentList[]
     * 每条是 commonData.titleDTO.displayName（剧名）
     * ＋commonData.sourceName（只留「优酷」的，搜
     * 索会混进哔哩哔哩源的结果）＋componentMap 下
     * data[] 首条有 videoId 的那条（videoId 是 base64
     * 形 vid，如 XNjQ3MTc1MDYwMA==；凡人修仙传第 1 集）。
     * 注意 so.youku.com 搜页本身被反爬拦（punish 页），
     * 别走搜页，走这条 API。 */
    static String youkuSearchUrl(String title) {
        return "https://search.youku.com/api/search?keyword="
                + urlEncode(title) + "&page=1";
    }

    // ---------- 回包解析（纯逻辑） ----------

    /** v1344: QQ shc 搜歌接口：data.song.list[] →
     * songmid / songname / singer[0].name。回包形与
     * 已死的 c.y.qq.com 那条相同（同是 data.song.
     * list），但那条是 500，只认 shc 这条。旧的
     * parseQq / parseQqMusicu（c.y.qq.com＋musicu）
     * 已随死路一起撤掉。 */
    static List<Candidate> parseQqShc(String body) {
        List<Candidate> out = new ArrayList<>();
        if (body == null || body.isEmpty()) return out;
        String data = objAt(body, "data");
        String song = objAt(data, "song");
        String list = arrAt(song, "list");
        for (String o : objsInArr(list, CANDIDATE_LIMIT)) {
            String id = strField(o, "songmid");
            String title = strField(o, "songname");
            String singer = "";
            String singers = arrAt(o, "singer");
            List<String> first = objsInArr(singers, 1);
            if (!first.isEmpty()) {
                singer = strField(first.get(0), "name");
            }
            if (!id.isEmpty() && !title.isEmpty()) {
                out.add(new Candidate(title, singer, id,
                        "songmid"));
            }
        }
        return out;
    }

    /** 网易：result.songs[] → id（数字）/ name /
     * artists[0].name。 */
    static List<Candidate> parseNetease(String body) {
        List<Candidate> out = new ArrayList<>();
        if (body == null || body.isEmpty()) return out;
        String result = objAt(body, "result");
        String list = arrAt(result, "songs");
        for (String o : objsInArr(list, CANDIDATE_LIMIT)) {
            String id = numField(o, "id");
            String title = strField(o, "name");
            String singer = "";
            String artists = arrAt(o, "artists");
            List<String> first = objsInArr(artists, 1);
            if (!first.isEmpty()) {
                singer = strField(first.get(0), "name");
            }
            if (!id.isEmpty() && !title.isEmpty()) {
                out.add(new Candidate(title, singer, id,
                        "songid"));
            }
        }
        return out;
    }

    /** 酷狗：data.info[] → hash / songname / singername。
     * 顶层直接有 info 时也认。 */
    static List<Candidate> parseKugou(String body) {
        List<Candidate> out = new ArrayList<>();
        if (body == null || body.isEmpty()) return out;
        String data = objAt(body, "data");
        String list = arrAt(data, "info");
        if (list.isEmpty()) list = arrAt(body, "info");
        for (String o : objsInArr(list, CANDIDATE_LIMIT)) {
            String id = strField(o, "hash");
            String title = strField(o, "songname");
            String singer = strField(o, "singername");
            if (!id.isEmpty() && !title.isEmpty()) {
                out.add(new Candidate(title, singer, id,
                        "FileHash"));
            }
        }
        return out;
    }

    /** 酷我 r.s：abslist[]（单引号 JS 字面量）→
     * MUSICRID（"MUSIC_5036063" 去前缀得 rid；去不
     * 掉时退到 DC_TARGETID）/ SONGNAME / ARTIST。
     * 值里有 HTML 实体（&nbsp; 等），先解码。 */
    static List<Candidate> parseKuwo(String body) {
        List<Candidate> out = new ArrayList<>();
        if (body == null || body.isEmpty()) return out;
        String list = arrAtQ(body, "abslist", '\'');
        if (list.isEmpty()) list = arrAt(body, "abslist");
        for (String o : objsInArr(list, CANDIDATE_LIMIT)) {
            String rid = qStrField(o, "MUSICRID");
            if (rid.startsWith("MUSIC_")) {
                rid = rid.substring(6);
            }
            if (rid.isEmpty()) {
                rid = qStrField(o, "DC_TARGETID");
            }
            String title = decodeEntities(
                    qStrField(o, "SONGNAME"));
            if (title.isEmpty()) {
                title = decodeEntities(
                        qStrField(o, "NAME"));
            }
            String singer = decodeEntities(
                    qStrField(o, "ARTIST"));
            if (!rid.isEmpty() && !title.isEmpty()) {
                out.add(new Candidate(title, singer, rid,
                        "rid"));
            }
        }
        return out;
    }

    /** 咪咕：songList[] → contentId / songName /
     * singerName（另兼容 musics[] 形）。 */
    static List<Candidate> parseMigu(String body) {
        List<Candidate> out = new ArrayList<>();
        if (body == null || body.isEmpty()) return out;
        String list = arrAt(body, "songList");
        if (list.isEmpty()) list = arrAt(body, "musics");
        for (String o : objsInArr(list, CANDIDATE_LIMIT)) {
            String id = strField(o, "contentId");
            if (id.isEmpty()) id = strField(o, "contentid");
            String title = strField(o, "songName");
            if (title.isEmpty()) title = strField(o, "songname");
            String singer = strField(o, "singerName");
            if (singer.isEmpty()) {
                singer = strField(o, "singername");
            }
            if (!id.isEmpty() && !title.isEmpty()) {
                out.add(new Candidate(title, singer, id,
                        "contentId"));
            }
        }
        return out;
    }

    /** 苹果：results[] → trackId / collectionId /
     * trackName / artistName（双 ID 都带上）。 */
    static List<Candidate> parseApple(String body) {
        List<Candidate> out = new ArrayList<>();
        if (body == null || body.isEmpty()) return out;
        String list = arrAt(body, "results");
        for (String o : objsInArr(list, CANDIDATE_LIMIT)) {
            String track = numField(o, "trackId");
            String coll = numField(o, "collectionId");
            String title = strField(o, "trackName");
            String singer = strField(o, "artistName");
            if (!track.isEmpty() && !title.isEmpty()) {
                Candidate c = new Candidate(title, singer,
                        track, "trackId");
                c.id2 = coll;
                c.idKind2 = "collectionId";
                out.add(c);
            }
        }
        return out;
    }

    /** 哔哩哔哩：data.result[] → bvid / title /
     * author。标题里有 <em class="keyword"> 高亮
     * 标记，先去掉。 */
    static List<Candidate> parseBili(String body) {
        List<Candidate> out = new ArrayList<>();
        if (body == null || body.isEmpty()) return out;
        String data = objAt(body, "data");
        String list = arrAt(data, "result");
        for (String o : objsInArr(list, CANDIDATE_LIMIT)) {
            String id = strField(o, "bvid");
            String title = stripTags(strField(o, "title"));
            String singer = strField(o, "author");
            if (!id.isEmpty() && !title.isEmpty()) {
                out.add(new Candidate(title, singer, id,
                        "bvid"));
            }
        }
        return out;
    }

    /** v1348: 爱奇艺搜剧页内嵌 JSON——找带 albumId＋
     * videoId＋channelId＋displayName 的对象（albumId
     * 是每条的第一个键，对象起点就是它前面最近的 {）。
     * title=displayName（剧名；mainTitle 是单集文案，
     * 不当标题），id=videoId（tvid），id2=albumId
     * （aid），id3=channelId（cid）。去重按 tvid。 */
    static List<Candidate> parseIqiyi(String body) {
        List<Candidate> out = new ArrayList<>();
        if (body == null || body.isEmpty()) return out;
        java.util.Set<String> seen =
                new java.util.HashSet<>();
        int from = 0;
        while (out.size() < CANDIDATE_LIMIT) {
            int k = body.indexOf("\"albumId\"", from);
            if (k < 0) break;
            int open = body.lastIndexOf('{', k);
            if (open < 0) {
                from = k + 1;
                continue;
            }
            int end = balancedEnd(body, open);
            if (end < 0) {
                from = k + 1;
                continue;
            }
            String o = body.substring(open, end);
            String aid = numField(o, "albumId");
            String tvid = numField(o, "videoId");
            String cid = numField(o, "channelId");
            String title = strField(o, "displayName");
            if (!aid.isEmpty() && !tvid.isEmpty()
                    && !title.isEmpty() && seen.add(tvid)) {
                Candidate c = new Candidate(title, "",
                        tvid, "tvid");
                c.id2 = aid;
                c.idKind2 = "aid";
                c.id3 = cid;
                c.idKind3 = "cid";
                out.add(c);
            }
            from = end;
        }
        return out;
    }

    /** v1348: 优酷搜剧 API——pageComponentList[] 里每
     * 条：commonData.titleDTO.displayName 是剧名，
     * commonData.sourceName 只留「优酷」（搜索会混进
     * 哔哩哔哩源的结果，那种 vid 优酷播不了），
     * componentMap 下第一个 data 数组里首条带 videoId
     * 的是第 1 集（videoId 是 base64 形 vid）。
     * title=displayName，id=videoId（vid）。 */
    static List<Candidate> parseYouku(String body) {
        List<Candidate> out = new ArrayList<>();
        if (body == null || body.isEmpty()) return out;
        String list = arrAt(body, "pageComponentList");
        for (String comp : objsInArr(list,
                CANDIDATE_LIMIT * 4)) {
            if (out.size() >= CANDIDATE_LIMIT) break;
            String common = objAt(comp, "commonData");
            String source = strField(common, "sourceName");
            if (!"优酷".equals(source)) continue;
            String titleDto = objAt(common, "titleDTO");
            String title = strField(titleDto,
                    "displayName");
            if (title.isEmpty()) continue;
            String map = objAt(comp, "componentMap");
            if (map.isEmpty()) continue;
            String eps = arrAt(map, "data");
            if (eps.isEmpty()) continue;
            String vid = "";
            for (String ep : objsInArr(eps,
                    CANDIDATE_LIMIT)) {
                vid = strField(ep, "videoId");
                if (!vid.isEmpty()) break;
            }
            if (vid.isEmpty()) continue;
            out.add(new Candidate(title, "", vid, "vid"));
        }
        return out;
    }

    // ---------- 挑歌提示词 / 回包校验（纯逻辑） ----------

    /** 挑歌提示词：base 是 AiPrompts 取来的挑歌默认
     * 词；后面接推荐（歌名＋歌手）＋候选列表（每条
     * 带标题、歌手、ID），让 AI 从里面挑对的那一
     * 条、把 ID 原样填回来。idKind 是这个 ID 在该
     * 平台的叫法（songmid/songid/…；苹果取主键
     * trackId）。候选为空时只回 base（调用方不应问）。 */
    public static String buildPickPrompt(String base,
            String kind, String title, String singer,
            List<Candidate> cands, String wantIdKind) {
        StringBuilder sb = new StringBuilder();
        if (base != null && !base.trim().isEmpty()) {
            sb.append(base.trim());
        }
        sb.append("\n推荐：");
        if (MediaPlay.KIND_VIDEO.equals(kind)) {
            sb.append("《").append(title == null ? ""
                    : title.trim()).append("》");
        } else {
            sb.append("《").append(title == null ? ""
                    : title.trim()).append("》");
            if (singer != null && !singer.trim().isEmpty()) {
                sb.append("，歌手：").append(singer.trim());
            }
        }
        sb.append("。");
        if (cands != null && !cands.isEmpty()) {
            sb.append("\n候选结果：");
            String kindLabel =
                    MediaPlay.recoPrimaryIdKind(wantIdKind);
            if (kindLabel.isEmpty()) kindLabel = "ID";
            int n = 0;
            for (Candidate c : cands) {
                if (c == null) continue;
                n++;
                sb.append("\n").append(n).append(". 标题：")
                        .append(c.title).append("，歌手：")
                        .append(c.singer).append("，ID（")
                        .append(kindLabel).append("）：")
                        .append(c.id);
            }
        }
        return sb.toString();
    }

    /** AI 挑歌回包 → 填回的 ID（只认候选列表里原样
     * 存在的 ID）。硬校验：① 回包里的 id 必须在候
     * 选列表里逐字出现；② 那条候选的标题必须和推
     * 荐标题对得上（先去副标题再归一化比对，互含也
     * 算对得上；v1346）；③ 推荐歌手给了、候选歌手
     * 也给了时，两边也必须对得上。任一不过回 null
     * （调用方回落，不猜、不拼）。{} / 不是 JSON /
     * 只有标题没 ID 都回 null。填回的是候选里的完整
     * ID（含苹果双 ID），不是回包里的字面值——回包
     * 只当「挑了第几条」的信号。 */
    public static MediaPlay.MediaId parseMediaPick(
            String reply, List<Candidate> cands,
            String wantTitle, String wantSinger) {
        if (reply == null || cands == null
                || cands.isEmpty()) {
            return null;
        }
        String s = MediaPlay.stripCodeFence(reply).trim();
        if (s.isEmpty() || !s.startsWith("{")) return null;
        String id = MediaPlay.jsonStringField(s, "id");
        if (id.isEmpty()) {
            // 单键形（songmid/songid/bvid/rid/…）也认，
            // 但仍须在候选里。
            MediaPlay.MediaId m2 = MediaPlay.parseMediaId(s);
            if (m2 != null) id = m2.id;
        }
        // v1349: AI 回了封面地址没给 ID（或 ID 之外
        // 还给了地址）——从地址里抠 ID；抠出来的 ID
        // 必须在候选里原样存在（下面同一校验），编
        // 的地址抠出来也对不上候选，直接拒。
        if (id.isEmpty()) {
            String url = MediaPlay.jsonStringField(s, "url");
            if (!url.isEmpty()) {
                MediaPlay.MediaId m3 =
                        MediaPlay.extractIdFromUrl(url);
                if (m3 != null) id = m3.id;
            }
        }
        if (id == null || id.trim().isEmpty()) return null;
        id = id.trim();
        Candidate hit = null;
        for (Candidate c : cands) {
            if (c != null && id.equals(c.id)) {
                hit = c;
                break;
            }
        }
        if (hit == null) return null;
        // v1355: 标题＋歌手校验抽到 candidateMatches
        // （本地挑共用同一套，见 pickMediaIdLocally）。
        if (!candidateMatches(hit, wantTitle,
                wantSinger)) {
            return null;
        }
        MediaPlay.MediaId out = new MediaPlay.MediaId(
                hit.id, hit.idKind);
        out.id2 = hit.id2;
        out.idKind2 = hit.idKind2;
        out.id3 = hit.id3;
        out.idKind3 = hit.idKind3;
        return out;
    }

    /** v1356: 核验提示词——本地挑好的那一个候选交
     * 给 AI 核验（只答 ok 是/否，不挑、不改 ID）。
     * 拼法与 buildPickPrompt 的候选行同形，AI 看到
     * 的是同一份数据形状。 */
    static String buildVerifyPrompt(String base,
            String kind, String title, String singer,
            Candidate c) {
        StringBuilder sb = new StringBuilder();
        sb.append(base == null ? "" : base.trim());
        sb.append("\n推荐：");
        sb.append("《").append(title).append("》");
        if (MediaPlay.KIND_SONG.equals(kind)
                && singer != null && !singer.isEmpty()) {
            sb.append("，歌手：").append(singer);
        }
        sb.append("\n候选：标题：").append(c.title);
        if (c.singer != null && !c.singer.isEmpty()) {
            sb.append("，歌手：").append(c.singer);
        }
        sb.append("，ID（").append(c.idKind)
                .append("）：").append(c.id);
        return sb.toString();
    }

    /** v1356: 核验回复解析——只认 {"ok":true/false}
     * 这一种；空回复、非 JSON、没 ok 键都回 null（调
     * 用方按核验不过处理，换下一条推荐）。 */
    static Boolean parseMediaVerify(String reply) {
        if (reply == null) return null;
        String s = MediaPlay.stripCodeFence(reply).trim();
        if (s.isEmpty() || !s.startsWith("{")) return null;
        int i = s.indexOf("\"ok\"");
        if (i < 0) return null;
        int c = s.indexOf(':', i + 4);
        if (c < 0) return null;
        String rest = s.substring(c + 1).trim();
        if (rest.startsWith("true")) return Boolean.TRUE;
        if (rest.startsWith("false")) return Boolean.FALSE;
        return null;
    }

    /** 候选与推荐对得上（parseMediaPick 与本地挑共用
     * 同一校验）：标题先去副标题再归一化比对（相等
     * 或一边含另一边都算对得上；v1346，与 findLink
     * 同口径）；歌：推荐歌手给了、候选歌手也给了时，
     * 两边也必须对得上；剧：只认标题（候选歌手为空
     * 时不拦；「第几集」后缀互含也算对得上）。 */
    static boolean candidateMatches(Candidate c,
            String wantTitle, String wantSinger) {
        if (c == null) return false;
        // v1346: 标题先去副标题再比对（官方歌名常带英文副
        // 标题「地球儀 - Spinning Globe」，推荐标题只有主
        // 名；23:11 那次 AI 挑对了 ID，校验因副标题拒了）。
        // 去副标题后相等、或一边含另一边都算对得上（与
        // findLink 同口径）。
        String hitTitle = normKey(stripSubtitle(c.title));
        String wantTitleKey =
                normKey(stripSubtitle(wantTitle));
        if (hitTitle.isEmpty() || wantTitleKey.isEmpty()
                || (!hitTitle.equals(wantTitleKey)
                        && !hitTitle.contains(wantTitleKey)
                        && !wantTitleKey.contains(hitTitle))) {
            return false;
        }
        if (wantSinger != null
                && !wantSinger.trim().isEmpty()
                && c.singer != null
                && !c.singer.trim().isEmpty()
                && !singerMatch(c.singer, wantSinger)) {
            return false;
        }
        return true;
    }

    /** v1355: 本地挑 ID（不问 AI）——从候选里找第一条
     * 与推荐对得上的（candidateMatches 同一套硬校
     * 验），返回候选里的完整 ID（含苹果双 ID / 爱奇
     * 艺三 ID）；没有回 null。通用路：只认候选列表，
     * 不认平台——音乐七家（QQ/网易/酷狗/酷我/咪咕/
     * Apple/汽水）、视频五家（哔哩哔哩/爱奇艺/腾讯/
     * 优酷/芒果）同一套；搜不到候选时自然挑不出
     * （调用方按对不上换下一个推荐）。 */
    public static MediaPlay.MediaId pickMediaIdLocally(
            List<Candidate> cands, String wantTitle,
            String wantSinger) {
        if (cands == null || cands.isEmpty()) return null;
        for (Candidate c : cands) {
            if (c == null || c.id == null
                    || c.id.trim().isEmpty()) continue;
            if (!candidateMatches(c, wantTitle,
                    wantSinger)) {
                continue;
            }
            MediaPlay.MediaId out = new MediaPlay.MediaId(
                    c.id, c.idKind);
            out.id2 = c.id2;
            out.idKind2 = c.idKind2;
            out.id3 = c.id3;
            out.idKind3 = c.idKind3;
            return out;
        }
        return null;
    }

    /** 歌手对得上：归一化后一边含另一边（候选歌手
     * 常带多人「周杰伦 / 方文山」）。 */
    static boolean singerMatch(String candSinger,
            String wantSinger) {
        String a = normKey(candSinger);
        String b = normKey(wantSinger);
        if (a.isEmpty() || b.isEmpty()) return false;
        return a.contains(b) || b.contains(a);
    }

    /** v1346: 去副标题——歌名里 " - " 之后的部分是副标题
     * （英文名/版本说明），比对标题时先去掉。 */
    static String stripSubtitle(String s) {
        if (s == null) return "";
        int i = s.indexOf(" - ");
        if (i < 0) return s.trim();
        return s.substring(0, i).trim();
    }

    /** 归一化（比对用）：只留字母数字、小写；空格、
     * 标点、书名号、破折号都去掉。 */
    static String normKey(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (Character.isLetterOrDigit(ch)) {
                out.append(Character.toLowerCase(ch));
            }
        }
        return out.toString();
    }

    /** 去 HTML 标签（哔哩哔哩标题的高亮 <em>）。 */
    static String stripTags(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder();
        boolean inTag = false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '<') {
                inTag = true;
                continue;
            }
            if (ch == '>') {
                inTag = false;
                continue;
            }
            if (!inTag) out.append(ch);
        }
        return out.toString().trim();
    }

    /** 解 HTML 实体（酷我值里的 &nbsp; / &amp; 等）。 */
    static String decodeEntities(String s) {
        if (s == null) return "";
        return s.replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&#39;", "'")
                .replace("&quot;", "\"")
                .replace("&lt;", "<")
                .replace("&gt;", ">");
    }

    // ---------- 手写 JSON 提取（org.json 在 JVM
    // 离线测试里是 Stub，只能手写；与 MediaPlay.
    // jsonStringField 同路） ----------

    static String strField(String json, String key) {
        return MediaPlay.jsonStringField(json, key);
    }

    /** "key": 后面的数字（只认纯数字，字符串形回空）。 */
    static String numField(String json, String key) {
        int v = afterKeyColon(json, key, '"');
        if (v < 0) return "";
        int i = v;
        while (i < json.length()
                && (json.charAt(i) == ' '
                        || json.charAt(i) == '\t')) {
            i++;
        }
        int start = i;
        if (i < json.length() && json.charAt(i) == '-') i++;
        boolean any = false;
        while (i < json.length()
                && Character.isDigit(json.charAt(i))) {
            i++;
            any = true;
        }
        if (!any) return "";
        return json.substring(start, i);
    }

    /** 单引号版字符串字段（酷我 r.s 回的是单引号
     * JS 字面量）。 */
    static String qStrField(String json, String key) {
        if (json == null || key == null) return "";
        String want = "'" + key + "'";
        int from = 0;
        while (true) {
            int i = json.indexOf(want, from);
            if (i < 0) return "";
            int j = i + want.length();
            while (j < json.length()
                    && (json.charAt(j) == ' '
                            || json.charAt(j) == '\t'
                            || json.charAt(j) == '\n'
                            || json.charAt(j) == '\r')) {
                j++;
            }
            if (j >= json.length()
                    || json.charAt(j) != ':') {
                from = i + 1;
                continue;
            }
            int q1 = json.indexOf('\'', j + 1);
            if (q1 < 0) return "";
            StringBuilder out = new StringBuilder();
            for (int k = q1 + 1; k < json.length(); k++) {
                char ch = json.charAt(k);
                if (ch == '\\' && k + 1 < json.length()) {
                    char nx = json.charAt(k + 1);
                    if (nx == '\'' || nx == '\\') {
                        out.append(nx);
                        k++;
                        continue;
                    }
                    if (nx == 'n') {
                        out.append('\n');
                        k++;
                        continue;
                    }
                    out.append(nx);
                    k++;
                    continue;
                }
                if (ch == '\'') break;
                out.append(ch);
            }
            return out.toString();
        }
    }

    /** "key": 后面值开始的位置（key 出现为值时不认，
     * 与 MediaPlay.jsonStringField 同规则；q 是键
     * 的引号，双引号或单引号）。 */
    static int afterKeyColon(String s, String key, char q) {
        if (s == null || key == null) return -1;
        String want = q + key + q;
        int from = 0;
        while (true) {
            int i = s.indexOf(want, from);
            if (i < 0) return -1;
            int j = i + want.length();
            while (j < s.length()
                    && (s.charAt(j) == ' '
                            || s.charAt(j) == '\t'
                            || s.charAt(j) == '\n'
                            || s.charAt(j) == '\r')) {
                j++;
            }
            if (j >= s.length() || s.charAt(j) != ':') {
                from = i + 1;
                continue;
            }
            j++;
            while (j < s.length()
                    && (s.charAt(j) == ' '
                            || s.charAt(j) == '\t'
                            || s.charAt(j) == '\n'
                            || s.charAt(j) == '\r')) {
                j++;
            }
            return j;
        }
    }

    /** 平衡括号的末尾（开括号下标 → 闭括号后一位）；
     * 跳过字符串内容（双引号与单引号都认，\ 转义）。 */
    static int balancedEnd(String s, int open) {
        if (s == null || open < 0 || open >= s.length()) {
            return -1;
        }
        char o = s.charAt(open);
        char c = o == '{' ? '}' : o == '[' ? ']' : 0;
        if (c == 0) return -1;
        int depth = 0;
        char str = 0;
        for (int i = open; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (str != 0) {
                if (ch == '\\' && i + 1 < s.length()) {
                    i++;
                    continue;
                }
                if (ch == str) str = 0;
                continue;
            }
            if (ch == '"' || ch == '\'') {
                str = ch;
                continue;
            }
            if (ch == o) depth++;
            else if (ch == c) {
                depth--;
                if (depth == 0) return i + 1;
            }
        }
        return -1;
    }

    /** "key":{…} 的对象子串（没有回 ""）。 */
    static String objAt(String s, String key) {
        return objAtQ(s, key, '"');
    }

    static String objAtQ(String s, String key, char q) {
        int v = afterKeyColon(s, key, q);
        if (v < 0 || v >= s.length()
                || s.charAt(v) != '{') {
            return "";
        }
        int e = balancedEnd(s, v);
        return e < 0 ? "" : s.substring(v, e);
    }

    /** "key":[…} 的数组子串（没有回 ""）。 */
    static String arrAt(String s, String key) {
        return arrAtQ(s, key, '"');
    }

    static String arrAtQ(String s, String key, char q) {
        int v = afterKeyColon(s, key, q);
        if (v < 0 || v >= s.length()
                || s.charAt(v) != '[') {
            return "";
        }
        int e = balancedEnd(s, v);
        return e < 0 ? "" : s.substring(v, e);
    }

    /** 数组里的顶层对象（最多 max 个；字符串里的
     * { 不算）。 */
    static List<String> objsInArr(String arr, int max) {
        List<String> out = new ArrayList<>();
        if (arr == null) return out;
        char str = 0;
        for (int i = 0; i < arr.length()
                && out.size() < max; i++) {
            char ch = arr.charAt(i);
            if (str != 0) {
                if (ch == '\\' && i + 1 < arr.length()) {
                    i++;
                    continue;
                }
                if (ch == str) str = 0;
                continue;
            }
            if (ch == '"' || ch == '\'') {
                str = ch;
                continue;
            }
            if (ch != '{') continue;
            int e = balancedEnd(arr, i);
            if (e < 0) break;
            out.add(arr.substring(i, e));
            i = e - 1;
        }
        return out;
    }
}
