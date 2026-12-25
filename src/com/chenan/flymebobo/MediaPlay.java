package com.chenan.flymebobo;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** v1337: 歌/视频直接播放（wei 2026-12-19 10:39–10:45 定）——
 * 推荐歌/剧时，先拿标题＋平台去问 AI（分析通道）要这
 * 个平台的 ID，再合成直接播放深链，挂到面板卡上；点
 * 「放」/「打开看看」就直接播，不走搜索、不续队列。
 *
 * 模板只从探针已记下的 Manifest 声明里来，不反编译、
 * 不写死格式（wei 10:43 纠正）：
 * ① 挑得准的直接用——声明里 host 或 path 段正好是
 * video/song（如 bilibili://video/<id>、orpheus://
 * song/<id>），ID 直接拼在 path 后面；
 * ② play/player 这类拿不准的（ID 往往在 query 参数
 * 里、Manifest 不声明参数名）不猜，先把声明列表拿
 * 去问 AI（分析通道），让 AI 认哪条是播放、怎么把
 * ID 拼进去（wei 10:44 定）；
 * ③ AI 分析完只留两种（wei 10:45 定）：搜索（带 {q}）
 * 与直接播放（带 {id}），按平台存进深链记录（RootAppDb
 * deeplinks 一册），以后直接用，不用每次再问 AI；声
 * 明里其他的深链不留。搜索走现在的搜索/打开线，直
 * 放走新的直放线（配 AI 要来的 ID）。
 * ④ 两种只留给音乐/视频类 App（wei 10:45 补）——判
 * 断不另写 App 名单：本管线只从推荐歌/剧的卡上触发，
 * 卡上的 pkg 本就是模块已有的推荐目标解析（音乐 App
 * 走 musicController/lastMusicPkg，视频 App 走
 * RecoCard.videoAppPkg），别的 App 永远走不到这里，
 * 也就不会为它们问 AI 认播放链接。
 *
 * v1338（wei 2026-12-19 11:22 定「直接全部存模板
 * 吧」）：上面 ② 的 AI 分类在真机上三次回空——声明
 * 里没有查询参数，AI 认不出来。所以反编译已经完了
 * 的 8 家（魅族音乐＋七家报告）直接存成已知模板
 * （KnownTpl），有已知模板的直接用、不再走 AI 分类；
 * 没拆过的新平台仍走 ②。ID 仍问 AI（分析通道），
 * 不走网页版接口（wei 11:24 坚持「让你拿去问ai」）；
 * 问 AI 要 ID 时魅族音乐的平台写「QQ音乐」（曲库和
 * songmid 都是 QQ音乐那套，见 idPlatformName）。
 *
 * v1339（wei 2026-12-19 11:53「可以」）：洗歌池——
 * v1338 真机上模板通了（tpl=known），但随机测试抽
 * 到的「歌」不是歌（「作曲：枳畅」是署名行，「好爱
 * 这种感觉 my love」是歌词碎片），AI 给不出不存在
 * 的歌的 songmid 是对的。songPool 只留真歌名（见
 * isSongTitleClean）：署名行与歌词碎片不进池子。
 *
 * v1340（wei 2026-12-19 12:26–12:27 定「本来就随机
 * 推荐」＋「拿常听的去让他推荐也可以啊」＋「要么
 * 就推荐常听歌曲歌手的」）：诊断随机测试本来就是
 * 随机推荐，不是从池子里抽——池子本来就脏（放歌
 * 记录里的署名行/歌词句），抽它就是打地鼠。诊断
 * 改成让 AI 按他现在的风格＋常听（干净真歌单）＋
 * 常听歌手随机推荐一首/一部，歌名/剧名＋平台 ID
 * 一次给回来（见 parseMediaReco），再走已知模板
 * 合成直放链接播。池子本身不动（v1339 的过滤还
 * 在，真实推荐流还用它），只是诊断不再抽它。
 * 常听标题只读已转正的习惯（StyleReco.
 * confirmedHabitTitles）；歌手是按已转正标题到
 * 播放记录里反查的——确认习惯本身不存歌手字段，
 * 只能这样反查，只认标题本身也干净的记录行，查
 * 不到就跳过，歌手空了就只按风格＋常听标题推。
 *
 * v1343（wei 2026-12-19 19:03 定「全部接入吧」＋
 * 19:07–19:09 三句口径）：AI 给不出真 songmid——
 * v1342 真机实锤（同一首歌两次两个 songmid、歌手
 * 也对不上；Lemon 那次 App 续了上一首晴天）。ID
 * 改走网页查：AI 只推歌名＋歌手，不用给 ID（提示
 * 词里写明：系统会直接拿歌名去平台搜索这首歌的
 * ID）；模块拿歌名去网页播放平台搜，拿到一串候
 * 选结果本地挑对的那一首（v1355 起；挑好的 ID 再
 * 交给 AI 核验一次，v1356；ID 只能从搜索结果里拿，
 * 搜不到回 {}，绝不许自己编；歌名、歌手、ID 三者
 * 须在同一条候选里对得上；模块 AI 本身不上网——
 * 先把列表抓回来再本地挑、AI 核验）。七家音乐平台全接搜歌接口
 * 查 ID（QQ音乐/魅族、网易、酷狗、酷我、咪咕、
 * 苹果走 iTunes 公开接口、汽水待定）＋视频哔哩
 * 哔哩（见 WebIdLookup）；查不到回落老路（搜歌
 * 页/续队列），不回落到 AI 给 ID。parseMediaReco
 * 从此只认标题＋歌手，ID 可有可无（旧形回包带了
 * ID 也顺手认出来，只是存着不用）。
 *
 * Fail-open：拿不到 ID、模板挑不出来、合成的链接解
 * 析不通过，一律不存、回落到现在的搜索/续队列，卡
 * 上的「放」永远有路走。ID 按歌/剧缓存（本文件
 * flymebobo_mediaids 一册），同一首/同一部不反复问。
 * 合成的直放链接另记进 RecoCard 的 App 链接账
 * （flymebobo_applinks，kind=song/video），面板侧
 * resolveOpen 读到即走 direct 档——那是记忆本链接
 * 的既有直达机制，不是新账。
 *
 * 本文件的方法分两半：纯逻辑（挑模板/拼链接/解析 AI
 * 回包/随机抽）不碰 Context，可离线单测；要 Context
 * 的（ID 缓存、取池）只在 App 进程里跑。 */
public final class MediaPlay {

    public static final String KIND_SONG = "song";
    public static final String KIND_VIDEO = "video";

    /** v1344: mention 卡分 kind 的纯逻辑（wei 2026-12-19
     * 19:51 定：歌、剧、其他几类各自独立、分开识别，
     * 识别凭产生这条 mention 的场景/来源本身带的类型，
     * 不要只凭标题文字猜——标题猜最容易错，凡人修仙
     * 传就是这么错的）。每种凭什么认出来的：
     * ① scene=follow（追剧更新）：来源本身就知道是剧，
     * 直接 video，不看标题动词；
     * ② 文本里有看剧动词（看/观看/追/追的/看个/看看）
     * 加《》：语言信号，video——只用于没有场景信号
     * 的文本（如闲话线）；
     * ③ 文本里有《》：歌名，song（旧口径：第一个《》
     * 就是歌名）；
     * ④ 都没有：null，不上卡。
     * 剧绝不能建成歌卡、歌绝不能建成剧卡：follow 与
     * 看剧动词只出 video，歌只出 song；两类卡各走各
     * 的 App（剧卡进视频 App、歌卡进音乐 App，见 NS
     * 里建卡处的 pkg）。纯逻辑，离线可测。 */
    public static String mentionKindFor(String scene,
            String text) {
        if ("follow".equals(scene)) return KIND_VIDEO;
        String show = showNameFromText(text);
        if (show != null && !show.isEmpty()) {
            return KIND_VIDEO;
        }
        String song = bracketName(text);
        if (song != null && !song.isEmpty()) {
            return KIND_SONG;
        }
        return null;
    }

    /** v1344: 文本里看剧动词加《》的剧名（v1288 旧口
     * 径；v1344 补「追的」——追剧更新的话是「你追的
     * 《X》第 N 话更新了」，旧正则「追\\s*《」在「追
     * 的」中间卡住，认不出来，才掉进歌名那路）。只
     * 用于没有场景信号的文本；有场景信号时 kind 以
     * mentionKindFor 的场景分支为准。 */
    public static String showNameFromText(String text) {
        if (text == null || text.isEmpty()) return null;
        try {
            java.util.regex.Matcher m =
                    java.util.regex.Pattern.compile(
                    "(看|观看|追的|追|看个|看看)\\s*《([^》]{2,30})》")
                    .matcher(text);
            if (m.find()) {
                String s = m.group(2);
                if (s != null) s = s.trim();
                return (s == null || s.isEmpty()) ? null : s;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** v1344: 文本里第一个《…》（与 RecoCard.
     * parseSongName 同形：只取名字，不定 kind——
     * kind 由 mentionKindFor 按场景/动词定；follow
     * 分支用它取剧名（场景已定是剧）。 */
    public static String bracketName(String text) {
        if (text == null || text.isEmpty()) return null;
        int a = text.indexOf('《');
        int b = a >= 0 ? text.indexOf('》', a + 1) : -1;
        if (a < 0 || b <= a + 1) return null;
        return text.substring(a + 1, b).trim();
    }

    /** ID 缓存账（App 进程专用；面板只读合成好的链接，
     * 不读原始 ID）。key = kind|归一化标题|pkg。 */
    private static final String ID_PREFS =
            "flymebobo_mediaids";

    /** Manifest 里声明的一条深链（scheme/host/path；
     * path 为空表示声明里没写 path）。 */
    public static final class Declared {
        public String scheme = "";
        public String host = "";
        public String path = "";

        public Declared() {
        }

        public Declared(String s, String h, String p) {
            scheme = s == null ? "" : s;
            host = h == null ? "" : h;
            path = p == null ? "" : p;
        }

        public String key() {
            return scheme + "://" + host + path;
        }

        public String display() {
            return scheme + "://" + host + path;
        }
    }

    /** 随机测试抽到的一个（标题＋歌手，剧的歌手为空）。 */
    public static final class Pick {
        public String title = "";
        public String artist = "";

        public Pick() {
        }

        public Pick(String t, String a) {
            title = t == null ? "" : t;
            artist = a == null ? "" : a;
        }
    }

    /** AI 返回的一个平台 ID。id2/idKind2 是第二个 ID
     * （v1338 苹果双 ID：id=trackId，id2=collectionId；
     * 单 ID 平台 id2 留空）。id3/idKind3 是第三个 ID
     * （v1348 爱奇艺三件套：id=tvid，id2=aid，
     * id3=cid；单/双 ID 平台 id3 留空）。 */
    public static final class MediaId {
        public String id = "";
        public String idKind = "";
        public String id2 = "";
        public String idKind2 = "";
        public String id3 = "";
        public String idKind3 = "";

        public MediaId() {
        }

        public MediaId(String i, String k) {
            id = i == null ? "" : i;
            idKind = k == null ? "" : k;
        }
    }

    /** AI 对声明列表的分类结果（只留搜索＋直放两种）。 */
    public static final class Classify {
        public String searchTpl = "";
        public String playTpl = "";
        public String playIdKind = "";
    }

    /** v1340: AI 随机推荐一次的结果：推荐的歌名/剧名
     * ＋它在该平台的 ID（一次回包里一起给回来）。
     * 标题与 ID 缺一不可，缺一个就算没推荐出来。
     * v1341: singer 是回包里可选的歌手（只记、只
     * 展示，缺了不算失败，解析不要求它）。 */
    public static final class Reco {
        public String title = "";
        public MediaId mid;
        public String singer = "";
        /** v1350: 同批多备的 5 首/5 部（主推之外的同风格
         * 备选；wei 2026-12-20 02:33 定「推荐的时候
         * 就多备几首」、点「备 5 首」；剧/电影同数）。
         * 换一首/换一部先从这里顺延，备选走完了再
         * 找 AI 要新一批。 */
        public List<Reco> spares = new ArrayList<>();
        /** v1350: 这一批视频是剧还是电影（AI 回包里的
         * "media"；歌为空；缺了默认按剧算）。 */
        public String media = "";

        public Reco() {
        }

        public Reco(String t, MediaId m) {
            title = t == null ? "" : t;
            mid = m;
        }
    }

    private MediaPlay() {
    }

    // ---------- 声明处理（纯逻辑） ----------

    /** RootAppDb.isCustomScheme 同款（http/https/content/
     * file/tel/sms/mailto 不算自定义 scheme）。 */
    public static boolean isCustomScheme(String s) {
        if (s == null) return false;
        String low = s.trim().toLowerCase(
                java.util.Locale.US);
        if (low.isEmpty()) return false;
        return !"http".equals(low) && !"https".equals(low)
                && !"content".equals(low)
                && !"file".equals(low) && !"tel".equals(low)
                && !"sms".equals(low)
                && !"mailto".equals(low);
    }

    /** RootAppDb.pickPath 同款：path 优先，其次
     * pathPrefix，pathPattern 只取干净的 .* 前缀。 */
    public static String pickPath(AxmlParser.Data d) {
        if (d == null) return null;
        if (d.path != null && !d.path.isEmpty()) {
            return d.path;
        }
        if (d.pathPrefix != null
                && !d.pathPrefix.isEmpty()) {
            return d.pathPrefix;
        }
        if (d.pathPattern != null
                && !d.pathPattern.isEmpty()) {
            String p = d.pathPattern;
            if (p.endsWith(".*")) {
                String base = p.substring(0,
                        p.length() - 2);
                if (!base.isEmpty()
                        && base.indexOf('*') < 0
                        && base.indexOf('[') < 0
                        && base.indexOf('(') < 0
                        && base.indexOf('\\') < 0) {
                    return base;
                }
            }
        }
        return null;
    }

    /** 从解析出的 Manifest filters 里抽声明列表（只留
     * 自定义 scheme；scheme/host/path 三元去重）。 */
    public static List<Declared> declaredFromFilters(
            List<AxmlParser.Filter> filters) {
        List<Declared> out = new ArrayList<>();
        if (filters == null) return out;
        Set<String> seen = new HashSet<>();
        for (AxmlParser.Filter f : filters) {
            if (f == null || f.datas == null) continue;
            for (AxmlParser.Data d : f.datas) {
                if (d == null || d.scheme == null
                        || !isCustomScheme(d.scheme)) {
                    continue;
                }
                String scheme = d.scheme.trim()
                        .toLowerCase(java.util.Locale.US);
                String host = d.host == null ? ""
                        : d.host.trim();
                String path = pickPath(d);
                if (path == null) path = "";
                Declared e = new Declared(scheme, host,
                        path);
                if (!seen.add(e.key())) continue;
                out.add(e);
            }
        }
        return out;
    }

    /** 声明列表 → 存深链记录用的 JSON（[{scheme,host,
     * path},…]）。 */
    public static String declaredToJson(
            List<Declared> list) {
        try {
            JSONArray a = new JSONArray();
            if (list != null) {
                for (Declared d : list) {
                    if (d == null) continue;
                    JSONObject o = new JSONObject();
                    o.put("scheme", d.scheme);
                    o.put("host", d.host);
                    o.put("path", d.path);
                    a.put(o);
                }
            }
            return a.toString();
        } catch (Throwable t) {
            return "[]";
        }
    }

    /** 存过的 JSON → 声明列表（读不出回空列表，不崩）。 */
    public static List<Declared> declaredFromJson(
            String json) {
        List<Declared> out = new ArrayList<>();
        if (json == null || json.isEmpty()) return out;
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                out.add(new Declared(
                        o.optString("scheme", ""),
                        o.optString("host", ""),
                        o.optString("path", "")));
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** 声明列表 → 问 AI 分类用的文本（一行一条）。 */
    public static String declaredToText(
            List<Declared> list) {
        StringBuilder sb = new StringBuilder();
        if (list != null) {
            for (Declared d : list) {
                if (d == null) continue;
                if (sb.length() > 0) sb.append("\n");
                sb.append(d.display());
            }
        }
        return sb.toString();
    }

    // ---------- 已知模板（v1338，反编译已验） ----------

    /** 反编译已验的一条直放模板（wei 2026-12-19 11:22 定
     * 「直接全部存模板吧」）。AI 分类从 Manifest 声明里
     * 认不出播放链接——声明里只有 scheme/host/path，没
     * 有 action=play_music、songmid 这些查询参数，而播
     * 放链接的要害就在查询参数里；AI 又被要求不要编造，
     * 只能回空。这 8 家的播放格式反编译已经完了、格式
     * 已核实，直接存成已知模板：有已知模板的直接用，
     * 不再走 AI 分类；没拆过的新平台才走 AI 分类。
     * idKind 是 {id} 要的 ID 叫法；id2Kind 非空时还要
     * 第二个 ID（苹果：collectionId；爱奇艺：aid）；
     * id3Kind 非空时还要第三个 ID（爱奇艺：cid）。
     * 模板里 {id} 是主 ID；酷狗另有 {title}（歌名）；
     * 苹果另有 {collectionId}（id2）。 */
    public static final class KnownTpl {
        public final String pkg;
        public final String template;
        public final String idKind;
        public final String id2Kind;
        public final String id3Kind;

        public KnownTpl(String pkg, String template,
                String idKind, String id2Kind) {
            this(pkg, template, idKind, id2Kind, "");
        }

        public KnownTpl(String pkg, String template,
                String idKind, String id2Kind,
                String id3Kind) {
            this.pkg = pkg == null ? "" : pkg;
            this.template = template == null ? "" : template;
            this.idKind = idKind == null ? "" : idKind;
            this.id2Kind = id2Kind == null ? "" : id2Kind;
            this.id3Kind = id3Kind == null ? "" : id3Kind;
        }
    }

    /** 已知直放模板表（格式来源：反编译报告；均未真机验）。
     * 注意两处与任务简报字面不同，以报告为准：① 咪咕包名
     * 是 cmccwm.mobilemusic（报告 §5），不是 com.migu.
     * music；② 苹果模板里 {id}=trackId（归一成 {id}，
     * 这样现有的 {id} 存取路径直接认），{collectionId}
     * 是第二个 ID。 */
    private static final KnownTpl[] KNOWN_TEMPLATES = {
        // 魅族音乐 12.2.0（报告 meizu-1220）：songmid 优先。
        new KnownTpl("com.meizu.media.music",
                "meizu-music://qqmusiclite?action=play_music&songmid={id}",
                "songmid", ""),
        // 腾讯 QQ音乐 12.2.0.8（七家报告 §1）：p 是 JSON，
        // 须整段 URL 编码（见 composeKnownUri）。
        new KnownTpl("com.tencent.qqmusic",
                "qqmusic://qq.com/media/playSonglist?p={\"song\":[{\"type\":\"0\",\"songid\":\"\",\"songmid\":\"{id}\"}],\"action\":\"play\"}",
                "songmid", ""),
        // 网易云 9.6.45（七家报告 §2）：id 在 path 里，
        // orpheus://song?id= 不认。
        new KnownTpl("com.netease.cloudmusic",
                "orpheus://song/{id}",
                "songid", ""),
        // 酷狗 22.0.0（七家报告 §3）：hash + 歌名都必填。
        new KnownTpl("com.kugou.android",
                "kugou://m.kugou.com/playsong?hash={id}&filename={title}",
                "FileHash", ""),
        // 酷我 12.2.2.0（七家报告 §4）。
        new KnownTpl("cn.kuwo.player",
                "kwapp://play?rid={id}",
                "rid", ""),
        // 咪咕 8.11.2（七家报告 §5）：包名 cmccwm.mobilemusic。
        new KnownTpl("cmccwm.mobilemusic",
                "mgmusic://play?type=song&id={id}",
                "contentId", ""),
        // Apple Music 7.1.0（七家报告 §6）：{id}=trackId，
        // 另要 collectionId；autoplay=true 必填；没订阅
        // 可能只放 30 秒试听。
        new KnownTpl("com.apple.android.music",
                "https://music.apple.com/cn/album/x/{collectionId}?i={id}&autoplay=true",
                "trackId", "collectionId"),
        // 汽水 22.1.0（七家报告 §7）：track id 格式未定，
        // 真机验。
        new KnownTpl("com.luna.music",
                "luna://luna.com/playing?track_id={id}",
                "track_id", ""),
        // v1348: 视频五家（wei 2026-12-20 00:32 定「下版
        // 把视频平台补齐」；格式来源：四家反编译报告
        // ~/workspace/research_notes/video-direct-play-
        // deeplinks-20261220/report-4-platforms.md，均
        // 代码核实、均未真机验）。
        // 哔哩哔哩（已通，wei 00:32 确认）：bvid 在 path 里。
        new KnownTpl("tv.danmaku.bili",
                "bilibili://video/{id}",
                "bvid", ""),
        // 爱奇艺 17.12.2：三件套全带（tvid 核心＋aid
        // 专辑＋cid 分类；只给 tvid 也过解析关，但选集
        // 行为未经证实）。{id}=tvid，{id2}=aid，
        // {id3}=cid。
        new KnownTpl("com.qiyi.video",
                "iqiyi://mobile/player?tvid={id}&aid={id2}&cid={id3}",
                "tvid", "aid", "cid"),
        // 腾讯视频 9.05.06.32669：cid 是字符串封面 id
        // （绝不是数字），vid 是单集 id（可选）；isAutoPlay=1
        // 是点开就放的开关。{id}=cid，{id2}=vid。
        new KnownTpl("com.tencent.qqlive",
                "txvideo://v.qq.com/VideoDetailActivity?isAutoPlay=1&cid={id}&vid={id2}",
                "cid", "vid"),
        // 优酷 11.2.31：一个 vid 就能放（vid 是不透明
        // 字符串，常带 base64 尾巴 ==；见 isPlausibleId）。
        new KnownTpl("com.youku.phone",
                "youku://play?vid={id}",
                "vid", ""),
        // 芒果TV 9.4.8：videoId 是数字 int；四家里唯一
        // 代码上确认直接进播放器页的一家。别用 iPlayer
        //（小程序容器），plId 单独发会进沉浸式连播。
        new KnownTpl("com.hunantv.imgo.activity",
                "imgotv://player?videoId={id}",
                "videoId", ""),
    };

    /** 取某包的已知直放模板；没有回 null（调用方走
     * 声明挑/AI 分类）。 */
    public static KnownTpl knownTemplate(String pkg) {
        if (pkg == null || pkg.isEmpty()) return null;
        for (KnownTpl t : KNOWN_TEMPLATES) {
            if (pkg.equals(t.pkg)) return t;
        }
        return null;
    }

    /** 已知模板 + ID → 直放链接（处理四类特殊占位）：
     * ① QQ p JSON：模板里 p={"song":…"{id}"…}，先把 {id}
     *    换进 JSON，再把整段 JSON URL 编码后拼进 p=
     *    （App 自己的分享模板就是编码过的，裸 JSON 不
     *    保证被认）；
     * ② 酷狗 {title}：用 URL 编码后的歌名替换；歌名空
     *    回 null（不发残缺链接）；
     * ③ 苹果 {collectionId}：用 id2（collectionId）替
     *    换，{id} 是 trackId；任一缺失回 null。
     * ④ v1348 通用第二/第三 ID：{id2}、{id3}（爱奇艺
     *    aid/cid、腾讯视频 vid）；v1349 改：query 里
     *    的第二/第三 ID（&key={idN} 形）缺了就整对
     *    摘掉、不拼整条失败（腾讯只给 cid 也要能放；
     *    爱奇艺 tvid 单件也行）。path 里的占位缺了
     *    仍回 null。任一步失败回 null（调用方回落）。 */
    public static String composeKnownUri(String template,
            MediaId mid, String title) {
        if (template == null || mid == null) return null;
        String tpl = template.trim();
        if (tpl.isEmpty() || mid.id == null
                || mid.id.trim().isEmpty()) return null;
        String id = mid.id.trim();
        if (!isPlausibleId(id)) return null;
        try {
            // ① QQ p JSON。
            int pIdx = tpl.indexOf("p={\"song\"");
            if (pIdx >= 0) {
                String head = tpl.substring(0, pIdx + 2);
                String json = tpl.substring(pIdx + 2);
                if (!json.contains("{id}")) return null;
                json = json.replace("{id}", id);
                String enc = java.net.URLEncoder.encode(
                        json, "UTF-8");
                return head + enc;
            }
            // ③ 苹果双 ID。
            if (tpl.contains("{collectionId}")) {
                if (mid.id2 == null
                        || mid.id2.trim().isEmpty()
                        || !isPlausibleId(mid.id2.trim())) {
                    return null;
                }
                String coll = java.net.URLEncoder.encode(
                        mid.id2.trim(), "UTF-8");
                String enc = java.net.URLEncoder.encode(
                        id, "UTF-8");
                return tpl.replace("{collectionId}", coll)
                        .replace("{id}", enc);
            }
            // ② 酷狗 {title}。
            if (tpl.contains("{title}")) {
                if (title == null
                        || title.trim().isEmpty()) {
                    return null;
                }
                String encTitle =
                        java.net.URLEncoder.encode(
                                title.trim(), "UTF-8");
                String enc = java.net.URLEncoder.encode(
                        id, "UTF-8");
                return tpl.replace("{id}", enc)
                        .replace("{title}", encTitle);
            }
            // ④ v1348: 通用第二/第三 ID（爱奇艺 {id2}=aid、
            // {id3}=cid；腾讯视频 {id2}=vid）。v1349 改：
            // query 里的第二/第三 ID（&key={idN} 形）缺
            // 了就整对摘掉、不拼整条失败——腾讯只给 cid
            // （搜索引擎结果常只有封面地址）也要能放
            // （报告：只给 cid 就进该剧）；爱奇艺 tvid
            // 单件也能过解析关。占位在 path 里（不在
            // query 对里）缺了才回 null。换完落到下面
            // 单 {id} 那步。
            if (tpl.contains("{id2}")
                    || tpl.contains("{id3}")) {
                String d2 = dropQueryPair(tpl, "{id2}",
                        mid.id2);
                if (d2 == null) return null;
                tpl = d2;
                String d3 = dropQueryPair(tpl, "{id3}",
                        mid.id3);
                if (d3 == null) return null;
                tpl = d3;
            }
            // 其余：单 {id}。
            return composePlayUri(tpl, id);
        } catch (Throwable t) {
            return null;
        }
    }

    /** v1349: 模板里 &key={idN} 这一对：有值就换上
     * 编码后的值；没值就整对摘掉（只摘 & 开头的对；
     * ? 开头的第一对摘不得——摘了 query 就散了，
     * 那种缺了回 null）。占位不在 query 对里（在
     * path 里）又没值，也回 null。返回换好/摘好的
     * 模板；模板里没这个占位原样回。 */
    static String dropQueryPair(String tpl, String ph,
            String val) {
        if (tpl == null || ph == null) return null;
        if (!tpl.contains(ph)) return tpl;
        if (val != null && !val.trim().isEmpty()
                && isPlausibleId(val.trim())) {
            try {
                return tpl.replace(ph,
                        java.net.URLEncoder.encode(
                                val.trim(), "UTF-8"));
            } catch (Throwable t) {
                return null;
            }
        }
        // 没值：找 &key={idN} 形，整对摘掉。
        int i = tpl.indexOf(ph);
        int amp = tpl.lastIndexOf('&', i);
        int qm = tpl.lastIndexOf('?', i);
        int start = Math.max(amp, qm);
        if (start < 0) return null;
        if (tpl.charAt(start) == '?') return null;
        int end = tpl.indexOf('&', i);
        if (end < 0) end = tpl.length();
        return tpl.substring(0, start)
                + tpl.substring(end);
    }

    /** v1338: 问 AI 要 ID 时的平台名（wei 2026-12-19
     * 11:24 定）——魅族音乐的曲库和 songmid 都是 QQ音乐
     * 那套，AI 得知道是 QQ音乐才给得出 songmid；写
     * 「魅族音乐」它没有可查的 ID 体系。别的平台照常
     * 走面板显示名。 */
    public static String idPlatformName(String pkg) {
        if ("com.meizu.media.music".equals(pkg)) {
            return "QQ音乐";
        }
        return RecoCard.appDisplayName(pkg);
    }

    // ---------- 挑播放模板（纯逻辑） ----------

    /** 挑得准的直接用（wei 10:44：路径明显是播放、
     * 能直接带 ID）：host 或 path 段正好是 video/song
     * 的那条，ID 直接拼在 path 后面，模板里留 {id}。
     * host=video/song 且 path 为空或 "/" 时拼
     * scheme://host/{id}；path 正好是 /video 或
     * /song 时拼 scheme://host/path/{id}。play/player
     * 不在这档——那类 ID 往往在 query 参数里、Manifest
     * 不声明参数名，拼法拿不准，交给 AI 认（不猜）。
     * 挑不出返回 null（调用方走 AI 分类或回落）。 */
    public static String pickDirectPlayTemplate(
            List<Declared> list) {
        if (list == null) return null;
        for (Declared d : list) {
            if (d == null) continue;
            String scheme = d.scheme == null ? ""
                    : d.scheme.trim().toLowerCase(
                            java.util.Locale.US);
            if (scheme.isEmpty()) continue;
            String host = d.host == null ? ""
                    : d.host.trim().toLowerCase(
                            java.util.Locale.US);
            String path = d.path == null ? ""
                    : d.path.trim();
            String lowPath = path.toLowerCase(
                    java.util.Locale.US);
            if ("video".equals(host) || "song".equals(host)) {
                if (path.isEmpty() || "/".equals(path)) {
                    return scheme + "://" + d.host.trim()
                            + "/{id}";
                }
                continue;
            }
            if ("/video".equals(lowPath)
                    || "/song".equals(lowPath)) {
                return scheme + "://"
                        + (d.host == null ? ""
                                : d.host.trim())
                        + path + "/{id}";
            }
        }
        return null;
    }

    /** 模板 + ID → 直放链接（ID 做 URL 编码；模板里
     * 没 {id} 或 ID 非法返回 null）。 */
    public static String composePlayUri(String template,
            String id) {
        if (template == null || id == null) return null;
        template = template.trim();
        id = id.trim();
        if (template.isEmpty() || id.isEmpty()) return null;
        if (!template.contains("{id}")) return null;
        if (!isPlausibleId(id)) return null;
        try {
            String enc = java.net.URLEncoder.encode(
                    id, "UTF-8");
            return template.replace("{id}", enc);
        } catch (Throwable t) {
            return null;
        }
    }

    /** ID 像不像个 ID：4–64 位可见字符，不含空白与
     * 链接味（http/{/}/?/&/=），不是 unknown/null/
     * none 这类推脱词。v1348：优酷 vid 是 base64 形，
     * 尾巴常带一两个 = 填充（XNjUwMzM5MDkyNA==）——
     * 末尾的 = 只当填充认，中间的 = 仍不认；+ 与 /
     * 仍不认（base64 里也可能出现，遇上时拼链接失败
     * 回落，真机验到再说）。1–3 位纯数字也认（爱奇
     * 艺 cid 是 1 位数字，如 6=综艺；非数字短串仍不认）。 */
    public static boolean isPlausibleId(String id) {
        if (id == null) return false;
        String s = id.trim();
        if (s.length() > 64) return false;
        if (s.length() < 4) {
            // v1348: 1–3 位纯数字也认（爱奇艺 cid）。
            if (s.isEmpty()) return false;
            for (int i = 0; i < s.length(); i++) {
                if (!Character.isDigit(s.charAt(i))) {
                    return false;
                }
            }
            return true;
        }
        String low = s.toLowerCase(java.util.Locale.US);
        if ("unknown".equals(low) || "null".equals(low)
                || "none".equals(low) || "n/a".equals(low)
                || "id".equals(low)) {
            return false;
        }
        int end = s.length();
        while (end > 0 && s.charAt(end - 1) == '=') end--;
        if (s.length() - end > 2) return false;
        for (int i = 0; i < end; i++) {
            char ch = s.charAt(i);
            if (ch <= ' ' || ch == '{' || ch == '}'
                    || ch == '?' || ch == '&'
                    || ch == '=' || ch == '/'
                    || ch == ':' || ch == '#') {
                return false;
            }
        }
        return true;
    }

    /** AI 回包 → ID：先按 JSON 解析（id/idKind，或
     * songmid/songid/bvid/avid/vid/rid/contentid 任一
     * 键）；不是 JSON 时，整段去掉代码块后若只剩一个
     * 合法 token 就认作 ID（idKind 留空）。都不行返
     * 回 null（调用方回落，不猜）。平面对象不用
     * org.json（android.jar 里它是桩，离线 JVM 上全
     * 抛 Stub!；手写字段抽取与真机 org.json 同效）。 */
    public static MediaId parseMediaId(String reply) {
        if (reply == null) return null;
        String s = stripCodeFence(reply).trim();
        if (s.isEmpty()) return null;
        if (s.startsWith("{")) {
            String id = jsonStringField(s, "id");
            String kind = jsonStringField(s, "idKind");
            if (id.isEmpty()) {
                String[] keys = {"songmid", "songid",
                        "bvid", "avid", "vid", "rid",
                        "contentid", "trackid",
                        "track_id", "tvid", "cid",
                        "videoId", "videoid"};
                for (String k : keys) {
                    String v = jsonStringField(s, k);
                    if (!v.isEmpty()) {
                        id = v;
                        kind = k;
                        break;
                    }
                }
            }
            // v1338 苹果双 ID：collectionId + trackId，
            // 两个都要，缺一不可。AI 回包可能是双键形
            // {"collectionId":"…","trackId":"…"}，也可能
            // 是 id 字段本身就是 trackId 再加一个
            // collectionId 键；两种都认。
            String coll = jsonStringField(s, "collectionId");
            if (coll.isEmpty()) {
                coll = jsonStringField(s, "collectionid");
            }
            String trk = jsonStringField(s, "trackId");
            if (trk.isEmpty()) {
                trk = jsonStringField(s, "trackid");
            }
            if (!coll.isEmpty() && isPlausibleId(coll)) {
                if (!trk.isEmpty() && isPlausibleId(trk)) {
                    MediaId m = new MediaId(trk, "trackId");
                    m.id2 = coll;
                    m.idKind2 = "collectionId";
                    return m;
                }
                if (!id.isEmpty() && isPlausibleId(id)
                        && "trackid".equalsIgnoreCase(
                                kind)) {
                    MediaId m = new MediaId(id, kind);
                    m.id2 = coll;
                    m.idKind2 = "collectionId";
                    return m;
                }
            }
            if (!id.isEmpty() && isPlausibleId(id)) {
                return new MediaId(id, kind);
            }
            return null;
        }
        String tok = s.replace("\"", "").trim();
        if (isPlausibleId(tok) && tok.indexOf(' ') < 0
                && tok.indexOf('\n') < 0) {
            return new MediaId(tok, "");
        }
        return null;
    }

    /** v1340: AI 随机推荐回包 → 推荐结果：JSON 里
     * 标题（"title"，没有时认 "name"）＋歌手。v1343
     * （wei 19:07 定）：AI 的活只到给歌名为止，ID
     * 由系统拿歌名去平台网页搜索查（见 WebIdLookup），
     * 所以这里标题有了就算推荐出来，ID 有没有都不
     * 影响；singer 可选。标题空、不是 JSON 回 null
     * （调用方回落，不猜）。{"title":"…"} 只有标题
     * 也算推荐出来（v1343 改，以前算没推荐出来）。
     * v1341: 通用形 {"title","id","idKind",
     * "singer"}（singer 可选，视频没有；旧的单键
     * 形 songmid/bvid 与苹果双 ID 仍认）——旧形回
     * 包带了 ID 也顺手认出来存进 mid（只是存着，
     * 诊断推荐管线不用它，ID 以网页查到的为准）。 */
    public static Reco parseMediaReco(String reply) {
        if (reply == null) return null;
        String s = stripCodeFence(reply).trim();
        if (s.isEmpty() || !s.startsWith("{")) return null;
        String title = jsonStringField(s, "title");
        if (title.isEmpty()) {
            title = jsonStringField(s, "name");
        }
        title = title.trim();
        if (title.isEmpty()) return null;
        // v1343: ID 可选——没有也不影响（系统会去
        // 网页查）；旧形回包带了 ID 就顺手认出来。
        MediaId mid = parseMediaId(s);
        if (mid != null && (mid.id == null
                || mid.id.trim().isEmpty())) {
            mid = null;
        }
        Reco r = new Reco(title, mid);
        // v1341: singer 可选（只记、不要求；没有也不影响）。
        String singer = jsonStringField(s, "singer");
        r.singer = singer == null ? "" : singer.trim();
        // v1350: 同批多备的 5 首/5 部（"spares" 数组；
        // 缺了、形坏了都不影响主推）＋这一批视频是剧
        // 还是电影（"media"）。
        r.spares = parseRecoSpares(s, title);
        r.media = jsonStringField(s, "media").trim();
        return r;
    }

    /** v1350: 一批备选是 5 首/5 部（wei 2026-12-20
     * 02:33 点「备 5 首」；剧/电影同数）。 */
    public static final int SPARE_COUNT = 5;

    /** v1350: AI 推荐回包里的 "spares" 数组 → 备选
     * （主推之外的同风格、没听过/没看过的 5 首/5 部）。
     * 数组缺了、形坏了都回空表，不让整条推荐失败；
     * 主推标题、备选之间去重（sameTitle 互含也算重）；
     * 只留前 5 条。字符串里出现 [ ] { } 时按 JSON 转
     * 义走，不当结构符。 */
    static List<Reco> parseRecoSpares(String s,
            String mainTitle) {
        List<Reco> out = new ArrayList<>();
        if (s == null) return out;
        int ki = s.indexOf("\"spares\"");
        if (ki < 0) return out;
        int bi = s.indexOf('[', ki);
        if (bi < 0) return out;
        int ei = matchPair(s, bi, ']');
        if (ei < 0) return out;
        String arr = s.substring(bi + 1, ei);
        int i = 0;
        while (i < arr.length()
                && out.size() < SPARE_COUNT) {
            int ob = arr.indexOf('{', i);
            if (ob < 0) break;
            int oe = matchPair(arr, ob, '}');
            if (oe < 0) break;
            String o = arr.substring(ob, oe + 1);
            String t = jsonStringField(o, "title").trim();
            if (t.isEmpty()) {
                t = jsonStringField(o, "name").trim();
            }
            String sg = jsonStringField(o, "singer").trim();
            i = oe + 1;
            if (t.isEmpty()) continue;
            // v1350: 备选去重只认归一后相等（不认互含——
            // 「流浪地球2」是另一部，不是「流浪地球」
            // 的重名；sameTitle 的互含规则是给 ID 校验
            // 用的，到这里会把续集也当重复砍掉）。
            if (mainTitle != null && !mainTitle.isEmpty()
                    && sameSpareTitle(t, mainTitle)) continue;
            boolean dup = false;
            for (Reco r : out) {
                if (sameSpareTitle(t, r.title)) {
                    dup = true;
                    break;
                }
            }
            if (dup) continue;
            Reco r = new Reco(t, null);
            r.singer = sg;
            out.add(r);
        }
        return out;
    }

    /** v1350: 备选去重用的标题相等——去副标题（" - 英文
     * 副标题"）再归一，只认相等，不认互含。 */
    static boolean sameSpareTitle(String a, String b) {
        if (a == null || b == null) return false;
        String na = StyleReco.norm(
                WebIdLookup.stripSubtitle(a));
        String nb = StyleReco.norm(
                WebIdLookup.stripSubtitle(b));
        return !na.isEmpty() && na.equals(nb);
    }

    /** 纯 JSON 扫描：从开括号起找配对的闭括号，字符
     * 串里的括号不算（转义 \" 跳过）。找不到回 -1。 */
    static int matchPair(String s, int open,
            char close) {
        if (s == null || open < 0 || open >= s.length()) {
            return -1;
        }
        char wantOpen = s.charAt(open);
        int depth = 0;
        boolean inStr = false;
        for (int i = open; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (inStr) {
                if (ch == '\\') {
                    i++;
                    continue;
                }
                if (ch == '"') inStr = false;
                continue;
            }
            if (ch == '"') {
                inStr = true;
                continue;
            }
            if (ch == wantOpen) {
                depth++;
                continue;
            }
            if (ch == close) {
                depth--;
                if (depth == 0) return i;
            }
        }
        return -1;
    }

    /** v1350: 备选队列编解码（Card.spares 存的串）：
     * 第一行 media=…（剧/电影，歌为空）；其余每行
     * URL 编过的 title \t singer（歌才有 singer）。
     * URL 编码进 prefs 的 XML 安全；纯 JDK，可离线测。 */
    public static final class SpareBatch {
        public String media = "";
        public List<Reco> spares = new ArrayList<>();
    }

    public static String encodeSpares(List<Reco> spares,
            String media) {
        if ((spares == null || spares.isEmpty())
                && (media == null || media.isEmpty())) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("media=").append(urlEnc(media));
        if (spares != null) {
            for (Reco r : spares) {
                if (r == null || r.title == null
                        || r.title.trim().isEmpty()) continue;
                sb.append('\n').append(
                        urlEnc(r.title.trim()));
                sb.append('\t').append(urlEnc(
                        r.singer == null ? ""
                                : r.singer.trim()));
            }
        }
        return sb.toString();
    }

    public static SpareBatch decodeSpares(String raw) {
        SpareBatch b = new SpareBatch();
        if (raw == null || raw.isEmpty()) return b;
        String[] lines = raw.split("\n", -1);
        for (String ln : lines) {
            if (ln.startsWith("media=")) {
                b.media = urlDec(ln.substring(6));
                continue;
            }
            if (ln.isEmpty()) continue;
            int tab = ln.indexOf('\t');
            String t = tab < 0 ? urlDec(ln)
                    : urlDec(ln.substring(0, tab));
            String sg = tab < 0 ? ""
                    : urlDec(ln.substring(tab + 1));
            if (t.trim().isEmpty()) continue;
            Reco r = new Reco(t.trim(), null);
            r.singer = sg.trim();
            b.spares.add(r);
        }
        return b;
    }

    /** v1350: 从备选队列里取下一首/下一部：取走第
     * 一条，剩下的重新编回串（media 跟着走）。队列
     * 空回 null。 */
    public static final class SpareTake {
        public Reco spare;
        public String rest = "";
        public int left = 0;
        public String media = "";
    }

    public static SpareTake takeSpare(String encoded) {
        SpareBatch b = decodeSpares(encoded);
        if (b.spares.isEmpty()) return null;
        SpareTake t = new SpareTake();
        t.spare = b.spares.remove(0);
        t.media = b.media;
        t.left = b.spares.size();
        t.rest = encodeSpares(b.spares, b.media);
        return t;
    }

    static String urlEnc(String s) {
        try {
            return java.net.URLEncoder.encode(
                    s == null ? "" : s, "UTF-8");
        } catch (Throwable t) {
            return s == null ? "" : s;
        }
    }

    static String urlDec(String s) {
        try {
            return java.net.URLDecoder.decode(
                    s == null ? "" : s, "UTF-8");
        } catch (Throwable t) {
            return s == null ? "" : s;
        }
    }

    /** v1350: 备选走完了、AI 也没新的一批时，卡留着
     * 说的话（wei 2026-12-20 02:32 定：卡留着告诉
     * 一声，不让卡点完就没了）。歌 / 剧 / 电影三句；
     * 视频那批是电影还是剧，看 AI 回包里的 media。 */
    public static String noMoreMessage(String kind,
            String media) {
        if (KIND_SONG.equals(kind)) {
            return "今天同风格的新歌就这一首了";
        }
        if (media != null && media.contains("电影")) {
            return "今天同风格的新电影就这一部了";
        }
        return "今天同风格的新剧就这一部了";
    }

    /** AI 回包 → 分类结果（只留搜索＋直放两种）：
     * JSON {"search":"…{q}…","play":"…{id}…",
     * "playIdKind":"…"}。play 里没 {id}（或含 <id>
     * 占位）时：<id> 归一成 {id} 再认；仍没有 {id}
     * 就当没认出（play 留空，不硬拼）。search 里没
     * {q} 同理留空。两条都空返回 null。 */
    public static Classify parseClassifyReply(
            String reply) {
        if (reply == null) return null;
        String s = stripCodeFence(reply).trim();
        if (s.isEmpty() || !s.startsWith("{")) return null;
        Classify c = new Classify();
        String search = jsonStringField(s, "search");
        String play = jsonStringField(s, "play");
        if (play.contains("<id>")) {
            play = play.replace("<id>", "{id}");
        }
        if (search.contains("<q>")) {
            search = search.replace("<q>", "{q}");
        }
        if (!search.isEmpty()
                && search.contains("{q}")) {
            c.searchTpl = search;
        }
        if (!play.isEmpty()
                && play.contains("{id}")) {
            c.playTpl = play;
            c.playIdKind = jsonStringField(s,
                    "playIdKind");
        }
        if (c.searchTpl.isEmpty()
                && c.playTpl.isEmpty()) {
            return null;
        }
        return c;
    }

    /** 平面 JSON 里取一个字符串字段的值（只认
     * "key":"value" 形；value 里 \" \\ \/ \n \t \r
     * U+XXXX 按 JSON 转义还原）。找不到回 ""。
     * v1338：key 出现为值时不认——"trackId" 若是
     * "idKind":"trackId" 里的值，后面跟的不是 ':'，
     * 不能把下一个键的值当成它的值；只认紧跟 ':' 的
     * 那次出现。 */
    // v1343: 包内可见——WebIdLookup 复用它解析搜索
    // 回包（同包，JVM 离线测试里 org.json 是 Stub，
    // 手写解析是唯一出路）。
    static String jsonStringField(String s,
            String key) {
        if (s == null || key == null) return "";
        String want = "\"" + key + "\"";
        int from = 0;
        while (true) {
            int i = s.indexOf(want, from);
            if (i < 0) return "";
            int j = i + want.length();
            while (j < s.length()
                    && (s.charAt(j) == ' '
                            || s.charAt(j) == '\t'
                            || s.charAt(j) == '\n'
                            || s.charAt(j) == '\r')) {
                j++;
            }
            if (j >= s.length()
                    || s.charAt(j) != ':') {
                from = i + 1;
                continue;
            }
            int q1 = s.indexOf('"', j + 1);
            if (q1 < 0) return "";
            StringBuilder out = new StringBuilder();
            for (int k = q1 + 1; k < s.length(); k++) {
                char ch = s.charAt(k);
                if (ch == '\\' && k + 1 < s.length()) {
                    char nx = s.charAt(k + 1);
                    if (nx == '"' || nx == '\\'
                            || nx == '/') {
                        out.append(nx);
                        k++;
                        continue;
                    }
                    if (nx == 'n') {
                        out.append('\n');
                        k++;
                        continue;
                    }
                    if (nx == 't') {
                        out.append('\t');
                        k++;
                        continue;
                    }
                    if (nx == 'r') {
                        out.append('\r');
                        k++;
                        continue;
                    }
                    if (nx == 'u' && k + 5 < s.length()) {
                        try {
                            int code = Integer.parseInt(
                                    s.substring(k + 2, k + 6),
                                    16);
                            out.append((char) code);
                        } catch (Throwable ignored) {
                        }
                        k += 5;
                        continue;
                    }
                    out.append(ch);
                    continue;
                }
                if (ch == '"') return out.toString();
                out.append(ch);
            }
            return "";
        }
    }

    /** 一步到位：模板 + AI 回包 → 直放链接，任一步
     * 失败回 null（调用方回落到搜索/续队列）。 */
    public static String playUriOrNull(String template,
            String idReply) {
        MediaId mid = parseMediaId(idReply);
        if (mid == null) return null;
        return composePlayUri(template, mid.id);
    }

    // v1343: 包内可见——WebIdLookup 复用（挑歌回包
    // 也要去围栏）。
    static String stripCodeFence(String s) {
        if (s == null) return "";
        String t = s.trim();
        if (t.startsWith("```")) {
            int first = t.indexOf('\n');
            int last = t.lastIndexOf("```");
            if (first >= 0 && last > first) {
                t = t.substring(first + 1, last).trim();
            } else {
                t = t.replace("```json", "")
                        .replace("```", "").trim();
            }
        }
        return t;
    }

    // ---------- 随机抽（纯逻辑） ----------

    /** 从池子里随机抽一个；池子空回 null（不编）。 */
    public static String randomPick(List<String> pool) {
        if (pool == null || pool.isEmpty()) return null;
        int i = (int) (Math.random() * pool.size());
        if (i < 0) i = 0;
        if (i >= pool.size()) i = pool.size() - 1;
        return pool.get(i);
    }

    /** 从 Pick 池子里随机抽一个；池子空回 null。 */
    public static Pick randomPickPick(List<Pick> pool) {
        if (pool == null || pool.isEmpty()) return null;
        int i = (int) (Math.random() * pool.size());
        if (i < 0) i = 0;
        if (i >= pool.size()) i = pool.size() - 1;
        return pool.get(i);
    }

    // ---------- 池子（要 Context，App 进程） ----------

    /** v1339：署名行里的角色词（歌名以「角色＋冒号」
     * 开头的，就是署名行、不是歌名）。 */
    private static final String[] CREDIT_ROLES = {
        "作词", "作曲", "编曲", "填词", "谱曲", "词曲",
        "词", "曲", "演唱", "原唱", "演唱者", "主唱",
        "歌手", "作词人", "作曲人", "编曲人", "制作",
        "制作人", "混音", "混音师", "母带", "监制",
        "出品", "出品人", "和声", "和音", "吉他",
        "贝斯", "鼓", "键盘", "弦乐", "录音", "配唱",
        "配器",
    };

    /** v1339：歌词碎片尾巴里的常见英文词（单个英文
     * 词拖在中文歌名后面的，基本是歌词碎片）。 */
    private static final String[] LYRIC_TAIL_WORDS = {
        "baby", "babe", "oh", "yeah", "yeh", "honey",
        "darling", "love", "my", "angel",
    };

    /** 歌名是不是真歌名（v1339 洗歌池）：署名行与歌
     * 词碎片不进池子。署名行＝标题以角色＋冒号（全角
     * 或半角）开头；歌词碎片＝中文短语后拖了一段英文
     * （括号里的副标题不算，纯英文歌名不算）。拿不准
     * 的留着（宁可多留一首，不错杀一首真歌名）。 */
    public static boolean isSongTitleClean(String title) {
        if (title == null) return false;
        String t = title.trim();
        if (t.isEmpty()) return false;
        for (String role : CREDIT_ROLES) {
            if (t.startsWith(role + "：")
                    || t.startsWith(role + ":")) {
                return false;
            }
        }
        if (t.indexOf('(') < 0 && t.indexOf('（') < 0
                && t.indexOf('[') < 0
                && t.indexOf('【') < 0) {
            int i = t.length();
            while (i > 0) {
                char ch = t.charAt(i - 1);
                if ((ch >= 'a' && ch <= 'z')
                        || (ch >= 'A' && ch <= 'Z')
                        || ch == ' ') {
                    i--;
                } else {
                    break;
                }
            }
            if (i > 0 && i < t.length()) {
                String head = t.substring(0, i).trim();
                String tail = t.substring(i).trim();
                if (!tail.isEmpty() && hasChinese(head)) {
                    String[] words = tail.split("\\s+");
                    if (words.length >= 2) return false;
                    if (words.length == 1) {
                        String w = words[0].toLowerCase(
                                java.util.Locale.US);
                        for (String bad
                                : LYRIC_TAIL_WORDS) {
                            if (bad.equals(w)) return false;
                        }
                    }
                }
            }
        }
        return true;
    }

    /** 串里有没有汉字。 */
    private static boolean hasChinese(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch >= '\u4e00' && ch <= '\u9fff') {
                return true;
            }
        }
        return false;
    }

    /** 歌曲池：听过的歌（放歌记录＋常听习惯，标题＋
     * 歌手原样）去重。诊断随机测试与推荐共用这口
     * 径——不写死歌名。 */
    public static List<Pick> songPool(Context ctx) {
        List<Pick> out = new ArrayList<>();
        if (ctx == null) return out;
        try {
            Set<String> seen = new HashSet<>();
            for (StyleReco.Evidence e
                    : StyleReco.songEvidence(ctx)) {
                if (e == null || e.title == null) continue;
                String t = e.title.trim();
                if (t.isEmpty()) continue;
                if (!isSongTitleClean(t)) {
                    FileLog.i("MediaPlay songPool drop "
                            + "title=" + t);
                    continue;
                }
                String n = StyleReco.norm(t);
                if (n.isEmpty() || !seen.add(n)) continue;
                Pick p = new Pick();
                p.title = t;
                p.artist = e.artist == null ? ""
                        : e.artist.trim();
                out.add(p);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** 视频池：看过的剧（常看习惯，标题原样）去重。 */
    public static List<Pick> videoPool(Context ctx) {
        List<Pick> out = new ArrayList<>();
        if (ctx == null) return out;
        try {
            Set<String> seen = new HashSet<>();
            for (StyleReco.Evidence e
                    : StyleReco.dramaEvidence(ctx)) {
                if (e == null || e.title == null) continue;
                String t = e.title.trim();
                if (t.isEmpty()) continue;
                String n = StyleReco.norm(t);
                if (n.isEmpty() || !seen.add(n)) continue;
                Pick p = new Pick();
                p.title = t;
                p.artist = "";
                out.add(p);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    // ---------- 随机推荐上下文（v1340，要 Context） ----------

    /** v1340: 随机推荐的锚点：他现在的风格＋已转正的
     * 常听/常看标题＋常听歌手。风格没定论时 concluded
     * 为 false、topStyle 为空；标题/歌手空了就是没
     * 有（调用方按空处理，不编）。
     * v1343: weakStyle——没过 30% 结论线时，induce
     * 留下的第一名（弱锚点，topStyle/topShare 里
     * 装着它，concluded 仍为 false）；提示词里写
     * 一句「偏向 X（约 N%）」，不至于整行消失。 */
    public static final class RecoCtx {
        public boolean concluded = false;
        public String topStyle = "";
        public int topShare = 0;
        public int topCount = 0;
        public List<String> breakdown = new ArrayList<>();
        public List<String> titles = new ArrayList<>();
        public List<String> singers = new ArrayList<>();
        public boolean weakStyle = false;
        /** v1351: 换一首/换一部补批的锚点行（已拼好的
         * 一整句，如「像《白夜追凶》这样的悬疑犯罪
         * 剧，再推一部」，见 anchorLineFor；标题空
         * 时给 AI 一个具体锚点，不空手问）。 */
        public String anchorLine = "";
    }

    /** v1340: 随机推荐的锚点（App 进程专用）：风格走
     * StyleReco 的纯归纳（induce，不写结论、不动记
     * 忆本）；标题只读已转正的常听/常看习惯；歌手
     * 是按已转正标题到播放记录里反查的（见
     * confirmedListenSingers）。汇总行记 FileLog。 */
    public static RecoCtx recoContext(Context ctx,
            boolean song) {
        RecoCtx rc = new RecoCtx();
        if (ctx == null) return rc;
        try {
            String kind = song ? KIND_SONG : KIND_VIDEO;
            List<StyleReco.Evidence> items = song
                    ? StyleReco.songEvidence(ctx)
                    : StyleReco.dramaEvidence(ctx);
            StyleReco.Induct in = StyleReco.induce(kind,
                    items, StyleReco.feedbackMap(ctx),
                    StyleReco.loadAiTags(ctx));
            if (in != null && in.concluded
                    && in.topStyle != null
                    && !in.topStyle.isEmpty()) {
                rc.concluded = true;
                rc.topStyle = in.topStyle;
                rc.topShare = in.topShare;
                rc.topCount = in.topCount;
                if (in.breakdown != null) {
                    rc.breakdown.addAll(in.breakdown);
                }
            } else if (in != null && in.weakStyle != null
                    && !in.weakStyle.isEmpty()) {
                // v1343: 没过结论线，留弱锚点（只给提
                // 示词用，concluded 仍为 false）。另把
                // induce 没给结论的原因记下来——v1342
                // 日志里 style 时有时无（18:55/19:00
                // 空、19:00:40 又是抒情流行 30%），就
                // 是这行之前没记原因，查不下去。
                rc.weakStyle = true;
                rc.topStyle = in.weakStyle;
                rc.topShare = in.weakShare;
                FileLog.i("MediaPlay recoCtx why="
                        + in.learningWhy);
            } else if (in != null && in.learningWhy != null
                    && !in.learningWhy.isEmpty()) {
                FileLog.i("MediaPlay recoCtx why="
                        + in.learningWhy);
            }
        } catch (Throwable ignored) {
        }
        try {
            rc.titles = StyleReco.confirmedHabitTitles(
                    ctx, !song);
        } catch (Throwable ignored) {
        }
        if (song) {
            try {
                rc.singers = confirmedListenSingers(
                        ctx, rc.titles);
            } catch (Throwable ignored) {
            }
        }
        FileLog.i("MediaPlay recoCtx kind="
                + (song ? "song" : "video")
                + " style=" + rc.topStyle
                + " share=" + rc.topShare
                + " titles=" + rc.titles.size()
                + " singers=" + rc.singers.size());
        return rc;
    }

    /** v1340: 已转正常听的歌手：以已转正的常听标题为
     * 准，到播放记录里按标题反查歌手。确认习惯本身
     * 不存歌手字段，只能这样反查；只认标题本身也干
     * 净的记录行（isSongTitleClean），歌名脏的行不
     * 参与；查不到歌手就跳过。按出现次数排，最多
     * 10 位；没有回空（调用方回落到风格＋常听标题，
     * 不编）。
     * v1352: 再加一直播记录里的常听歌手（topPlayed-
     * Artists：近 30 天、至少听过 2 次，按次数排，
     * 最多 10 位）——标题反查那路要求已转正标题正
     * 好在播放记录里对得上；日志里 titles=8、
     * singers=0，就是 8 个已转正标题在播放记录里
     * 反查不到歌手。Top 歌手不依赖标题对上，只要
     * 媒体会话报过 artist 就能取到；两路并集。会
     * 话不报 artist 时仍是空（见交付说明）。 */
    private static List<String> confirmedListenSingers(
            Context ctx, List<String> titles) {
        List<String> out = new ArrayList<>();
        if (ctx == null) {
            return out;
        }
        int joinN = 0;
        try {
            if (titles != null && !titles.isEmpty()) {
                Map<String, String> artistByTitle =
                        new HashMap<>();
                for (String[] row : MemoryFacts.playedSongs(
                        ctx)) {
                    if (row == null || row.length < 3) continue;
                    String t = row[1] == null ? ""
                            : row[1].trim();
                    String a = row[2] == null ? ""
                            : row[2].trim();
                    if (t.isEmpty() || a.isEmpty()) continue;
                    if (!isSongTitleClean(t)) continue;
                    String n = XinyuEnh.normTitle(t);
                    if (n.isEmpty()
                            || artistByTitle.containsKey(n)) {
                        continue;
                    }
                    artistByTitle.put(n, a);
                }
                Map<String, Integer> cnt = new HashMap<>();
                for (String title : titles) {
                    if (title == null) continue;
                    String a = artistByTitle.get(
                            XinyuEnh.normTitle(
                                    title.trim()));
                    if (a == null || a.isEmpty()) continue;
                    Integer c = cnt.get(a);
                    cnt.put(a, (c == null ? 0 : c) + 1);
                }
                List<Map.Entry<String, Integer>> sorted =
                        new ArrayList<>(cnt.entrySet());
                for (int i = 0; i < sorted.size(); i++) {
                    for (int j = i + 1; j < sorted.size(); j++) {
                        if (sorted.get(j).getValue()
                                > sorted.get(i).getValue()) {
                            Map.Entry<String, Integer> t =
                                    sorted.get(i);
                            sorted.set(i, sorted.get(j));
                            sorted.set(j, t);
                        }
                    }
                }
                for (int i = 0; i < sorted.size() && i < 10;
                        i++) {
                    out.add(sorted.get(i).getKey());
                }
            }
            joinN = out.size();
        } catch (Throwable ignored) {
        }
        // v1352: Top 歌手那路（不依赖标题对上）。
        int topN = 0;
        try {
            List<String> top = topPlayedArtists(
                    MemoryFacts.playedSongs(ctx),
                    System.currentTimeMillis());
            for (String a : top) {
                if (a == null || a.isEmpty()) continue;
                if (out.contains(a)) continue;
                if (out.size() >= 10) break;
                out.add(a);
            }
            topN = top.size();
        } catch (Throwable ignored) {
        }
        try {
            FileLog.i("MediaPlay singers join=" + joinN
                    + " top=" + topN
                    + " total=" + out.size());
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** v1352: 播放记录里的常听歌手（纯逻辑）：近 30
     * 天（与 StyleReco.RECENT_DAYS 同窗）、至少听
     * 过 2 次的 artist，按次数排，最多 10 位。日期
     * 解析不出的行跳过（与 musicFactsText 同口
     * 径）。artist 空的行不参与——媒体会话不报
     * ARTIST/ALBUM_ARTIST 时这里就是空，调用方
     * 不编。 */
    static List<String> topPlayedArtists(
            List<String[]> rows, long nowMs) {
        List<String> out = new ArrayList<>();
        if (rows == null || rows.isEmpty()) return out;
        try {
            java.text.SimpleDateFormat df =
                    new java.text.SimpleDateFormat(
                            "yyyy-MM-dd",
                            java.util.Locale.US);
            long cutoff = nowMs - (long) StyleReco
                    .RECENT_DAYS * 86400000L;
            Map<String, Integer> cnt = new HashMap<>();
            for (String[] row : rows) {
                if (row == null || row.length < 3) continue;
                String a = row[2] == null ? ""
                        : row[2].trim();
                if (a.isEmpty()) continue;
                try {
                    String d = row[0] == null ? ""
                            : row[0].trim();
                    if (d.isEmpty()
                            || df.parse(d).getTime()
                                    < cutoff) {
                        continue;
                    }
                } catch (Throwable ignored) {
                    continue;
                }
                Integer c = cnt.get(a);
                cnt.put(a, (c == null ? 1 : c + 1));
            }
            List<Map.Entry<String, Integer>> sorted =
                    new ArrayList<>(cnt.entrySet());
            for (int i = 0; i < sorted.size(); i++) {
                for (int j = i + 1; j < sorted.size(); j++) {
                    if (sorted.get(j).getValue()
                            > sorted.get(i).getValue()) {
                        Map.Entry<String, Integer> t =
                                sorted.get(i);
                        sorted.set(i, sorted.get(j));
                        sorted.set(j, t);
                    }
                }
            }
            for (int i = 0; i < sorted.size() && i < 10;
                    i++) {
                if (sorted.get(i).getValue() < 2) break;
                out.add(sorted.get(i).getKey());
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** v1352: 推荐批次计数（纯逻辑）：主推 1 个＋备
     * 选数；回包空回 0。批次下限是 5（主推＋备选
     * 一共至少 5 个，wei 2026-12-20 06:54 定）。 */
    static int batchCount(Reco r) {
        if (r == null) return 0;
        int n = 1;
        if (r.spares != null) n += r.spares.size();
        return n;
    }

    /** v1352: 批次够不够 5 个（纯逻辑）。 */
    static boolean batchShort(Reco r) {
        return batchCount(r) < 5;
    }

    /** v1352: 把补问回来的那一批并进主推那批（纯逻
     * 辑）：补问的主推标题也算一个备选；与主推、已
     * 有备选去重（sameSpareTitle 只认归一后相等，
     * 续集不算重）；上限 SPARE_COUNT。返回并进去
     * 的条数。 */
    static int mergeBatch(Reco main, Reco extra) {
        if (main == null || extra == null) return 0;
        int added = 0;
        List<Reco> more = new ArrayList<>();
        if (extra.title != null
                && !extra.title.trim().isEmpty()) {
            more.add(extra);
        }
        if (extra.spares != null) more.addAll(extra.spares);
        if (main.spares == null) {
            main.spares = new ArrayList<>();
        }
        for (Reco c : more) {
            if (c == null || c.title == null
                    || c.title.trim().isEmpty()) continue;
            if (main.spares.size() >= SPARE_COUNT) break;
            if (sameSpareTitle(c.title, main.title)) {
                continue;
            }
            boolean dup = false;
            for (Reco r : main.spares) {
                if (sameSpareTitle(c.title, r.title)) {
                    dup = true;
                    break;
                }
            }
            if (dup) continue;
            Reco n = new Reco(c.title.trim(), null);
            n.singer = c.singer == null ? ""
                    : c.singer.trim();
            main.spares.add(n);
            added++;
        }
        return added;
    }

    /** v1352: 批次补问那句（纯逻辑）：告诉 AI 这次
     * 只给了 have 个、还差几个才够 5 个，再补同风
     * 格、没听过/没看过也没跳过的作备选，不要重复
     * 上面已给的、不要编造。歌/剧/电影只差量词。 */
    static String batchFillLine(boolean song, int have) {
        int need = 5 - have;
        if (need <= 0) return "";
        String unit = song ? "首" : "部";
        String seen = song ? "没听过也没跳过"
                : "没看过也没跳过";
        return "这次只给出了 " + have + " " + unit
                + "，还差 " + need + " " + unit
                + "才够 5 " + unit + "，再补 " + need
                + " " + unit + "同风格、" + seen
                + "的作备选（不要重复上面已给的，不"
                + "要编造）。";
    }

    /** v1352: 歌名＋歌手对不上的纠错那句（纯逻辑）：
     * 告诉 AI 上一次推荐的歌名/剧名在平台搜索里找
     * 不到（歌手错了或标题错了），只推荐确定歌名
     * 和歌手都对得上的，不要重复推荐这一首/一部。
     * 歌才有 singer，视频只纠标题。 */
    static String correctPairLine(String kind,
            String title, String singer) {
        if (title == null || title.trim().isEmpty()) {
            return "";
        }
        boolean song = KIND_SONG.equals(kind);
        StringBuilder sb = new StringBuilder();
        sb.append("注意：上一次推荐的《")
                .append(title.trim()).append("》");
        if (song && singer != null
                && !singer.trim().isEmpty()) {
            sb.append("歌手错了（平台搜索里找不到")
                    .append(singer.trim()).append("唱的《")
                    .append(title.trim()).append("》）");
        } else {
            sb.append("在平台搜索里找不到");
        }
        sb.append("，这次只推荐你确定");
        if (song) {
            sb.append("歌名和歌手都对得上的歌");
        } else {
            sb.append("名字对得上的剧或电影");
        }
        sb.append("，不要重复推荐《")
                .append(title.trim()).append("》。");
        return sb.toString();
    }

    /** v1352: 换一首/换一部防连点重取（纯逻辑＋落
     * 盘）：同一张卡 id 取走同一个备选两次，就是
     * 06:24 那次连点两下取了两次「绿色」。记录
     * （卡 id，备选标题）进小账，2 分钟内再点同
     * 一张卡取同一个备选直接跳过（act=next
     * dup-skip），不重复上卡。2 分钟够盖广播往返
     * （06:24 那次两下隔 5 秒）；2 分钟后有意再点
     * 照常走（nomore 卡同 id 留回来，再点不应一直
     * 拦着）。记录行：卡 id \t
     * 备选标题 \t 毫秒时间戳（两字段 URL 编过，防
     * 标题里的分隔符）；过期行读写时清掉。 */
    static final long NEXTSWAP_TTL_MS = 120000L;
    static final String NEXTSWAP_PATH =
            "/sdcard/flymebobo/flymebobo_nextswap.txt";

    static boolean nextSwapHas(String content,
            String cardId, String spareTitle, long nowMs) {
        if (content == null || content.isEmpty()
                || cardId == null || cardId.isEmpty()
                || spareTitle == null
                || spareTitle.isEmpty()) {
            return false;
        }
        try {
            String ci = urlEnc(cardId.trim());
            String si = urlEnc(spareTitle.trim());
            for (String ln : content.split("\n", -1)) {
                if (ln == null || ln.isEmpty()) continue;
                String[] p = ln.split("\t", -1);
                if (p.length < 3) continue;
                long ts;
                try {
                    ts = Long.parseLong(p[2].trim());
                } catch (Throwable ignored) {
                    continue;
                }
                if (nowMs - ts > NEXTSWAP_TTL_MS) continue;
                if (ci.equals(p[0]) && si.equals(p[1])) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    static String nextSwapAdd(String content,
            String cardId, String spareTitle, long nowMs) {
        StringBuilder sb = new StringBuilder();
        try {
            if (content != null && !content.isEmpty()) {
                for (String ln : content.split("\n", -1)) {
                    if (ln == null || ln.isEmpty()) continue;
                    String[] p = ln.split("\t", -1);
                    if (p.length < 3) continue;
                    long ts;
                    try {
                        ts = Long.parseLong(p[2].trim());
                    } catch (Throwable ignored) {
                        continue;
                    }
                    if (nowMs - ts > NEXTSWAP_TTL_MS) {
                        continue;
                    }
                    if (sb.length() > 0) sb.append('\n');
                    sb.append(ln);
                }
            }
            if (sb.length() > 0) sb.append('\n');
            sb.append(urlEnc(cardId.trim())).append('\t')
                    .append(urlEnc(spareTitle.trim()))
                    .append('\t').append(nowMs);
        } catch (Throwable ignored) {
        }
        return sb.toString();
    }

    /** v1352: 连点重取查账（跨进程走 SettingsStore
     * 稳健读写，与词表/规则小账同口径）。 */
    static boolean isNextSwapDup(Context ctx,
            String cardId, String spareTitle) {
        if (ctx == null) return false;
        try {
            String s = SettingsStore.readTextRobust(
                    NEXTSWAP_PATH);
            return nextSwapHas(s, cardId, spareTitle,
                    System.currentTimeMillis());
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** v1352: 连点重取记账（跨进程走 SettingsStore
     * 稳健读写）。写失败只记日志，不拦换卡。 */
    static void markNextSwap(Context ctx, String cardId,
            String spareTitle) {
        if (ctx == null) return;
        try {
            String s = SettingsStore.readTextRobust(
                    NEXTSWAP_PATH);
            String next = nextSwapAdd(s, cardId,
                    spareTitle, System.currentTimeMillis());
            boolean ok = SettingsStore.writeTextRobust(
                    ctx, new java.io.File(NEXTSWAP_PATH),
                    next);
            if (!ok) {
                FileLog.i("MediaPlay nextswap write fail "
                        + "card=" + cardId);
            }
        } catch (Throwable ignored) {
        }
    }

    /** v1356: 换卡文本比对（纯逻辑）——新卡与面板
     * 上那张（或点按的那张）是不是同一张：同类＋
     * 标题归一化后完全相等才算一样。wei 2026-12-22
     * 定「除非文本全部一样」才拦：v1352 的 2 分钟
     * 同卡同备选改走这条——点按本身不再拦，只拦
     * 结果一样的卡。注：卡上不存歌手字段，这一步
     * 只比（种类＋标题）；歌名＋歌手双锚仍在挑歌
     * 校验（candidateMatches）里，换卡这一步不重
     * 比歌手。 */
    static boolean sameRecoText(String kind,
            String title, String otherKind,
            String otherTitle) {
        if (kind == null || otherKind == null
                || !kind.equals(otherKind)) {
            return false;
        }
        if (title == null || otherTitle == null) {
            return false;
        }
        String a = WebIdLookup.normKey(title);
        String b = WebIdLookup.normKey(otherTitle);
        return !a.isEmpty() && a.equals(b);
    }

    /** v1359: 备选过滤（纯逻辑）——卡自己的标题不算
     * 备选（换一首不换回同一首），同标题归一化去重，
     * 最多留 max 条。verified 是核验通过的顺序表。 */
    static java.util.List<Reco> filterSparesForCard(
            java.util.List<Reco> verified, String kind,
            String cardTitle, int max) {
        java.util.List<Reco> out =
                new java.util.ArrayList<>();
        if (verified == null || max <= 0) return out;
        java.util.Set<String> seen =
                new java.util.HashSet<>();
        for (Reco r : verified) {
            if (r == null || r.title == null
                    || r.title.trim().isEmpty()) continue;
            if (sameRecoText(kind, r.title, kind,
                    cardTitle)) continue;
            String nk = WebIdLookup.normKey(r.title);
            if (nk.isEmpty() || !seen.add(nk)) continue;
            out.add(r);
            if (out.size() >= max) break;
        }
        return out;
    }

    /** v1359: 补批在途记录（跨进程走 SettingsStore 稳健
     * 读写，与 nextswap 同口径）。2026-12-23 真机：
     * 春が灯り卡 15 下换一首各发一批补批，一起回来把
     * 3 张卡队挤满、全被扔了——补批在路上时再点不另
     * 发一批。记录行：卡 id \t 毫秒时间戳；120 秒超时
     * （一次补批约 14 秒，顶格算进重试也够；超时后
     * 旧记录失效，下次点按可再发）。 */
    static final long REFILL_INFLIGHT_TTL_MS = 120000L;
    static final String REFILL_INFLIGHT_PATH =
            "/sdcard/flymebobo/flymebobo_refillinflight.txt";

    static String refillInflightLine(String cardId,
            long nowMs) {
        if (cardId == null || cardId.trim().isEmpty()) {
            return "";
        }
        return urlEnc(cardId.trim()) + "\t" + nowMs;
    }

    static boolean refillInflightFresh(String line,
            String cardId, long nowMs) {
        if (line == null || line.isEmpty()
                || cardId == null || cardId.isEmpty()) {
            return false;
        }
        try {
            String[] p = line.split("\t", -1);
            if (p.length < 2) return false;
            if (!urlEnc(cardId.trim()).equals(p[0])) {
                return false;
            }
            long ts = Long.parseLong(p[1].trim());
            if (ts <= 0 || ts > nowMs) return false;
            return nowMs - ts < REFILL_INFLIGHT_TTL_MS;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static String refillInflightPrune(String content,
            long nowMs) {
        StringBuilder sb = new StringBuilder();
        if (content == null || content.isEmpty()) {
            return "";
        }
        for (String ln : content.split("\n", -1)) {
            if (ln == null || ln.isEmpty()) continue;
            String[] p = ln.split("\t", -1);
            if (p.length < 2) continue;
            long ts;
            try {
                ts = Long.parseLong(p[1].trim());
            } catch (Throwable ignored) {
                continue;
            }
            if (ts <= 0 || ts > nowMs
                    || nowMs - ts >= REFILL_INFLIGHT_TTL_MS) {
                continue;
            }
            if (sb.length() > 0) sb.append('\n');
            sb.append(ln);
        }
        return sb.toString();
    }

    /** v1359: 这张卡的补批是不是在路上。 */
    static boolean isRefillInflight(Context ctx,
            String cardId) {
        if (ctx == null || cardId == null
                || cardId.isEmpty()) return false;
        try {
            String s = SettingsStore.readTextRobust(
                    REFILL_INFLIGHT_PATH);
            if (s == null || s.isEmpty()) return false;
            long now = System.currentTimeMillis();
            for (String ln : s.split("\n", -1)) {
                if (refillInflightFresh(ln, cardId, now)) {
                    return true;
                }
            }
            return false;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** v1359: 记一笔补批在途（同卡旧行先清掉，一次
     * 只留一条）。写失败只记日志，不拦换卡。 */
    static void markRefillInflight(Context ctx,
            String cardId) {
        if (ctx == null || cardId == null
                || cardId.isEmpty()) return;
        try {
            long now = System.currentTimeMillis();
            String s = SettingsStore.readTextRobust(
                    REFILL_INFLIGHT_PATH);
            String kept = refillInflightPrune(s, now);
            StringBuilder sb = new StringBuilder();
            for (String ln : kept.split("\n", -1)) {
                if (ln == null || ln.isEmpty()) continue;
                String[] p = ln.split("\t", -1);
                if (p.length >= 1
                        && urlEnc(cardId.trim()).equals(p[0])) {
                    continue;
                }
                if (sb.length() > 0) sb.append('\n');
                sb.append(ln);
            }
            if (sb.length() > 0) sb.append('\n');
            sb.append(refillInflightLine(cardId, now));
            boolean ok = SettingsStore.writeTextRobust(
                    ctx, new java.io.File(REFILL_INFLIGHT_PATH),
                    sb.toString());
            if (!ok) {
                FileLog.i("MediaPlay refill-inflight write "
                        + "fail card=" + cardId);
            }
        } catch (Throwable ignored) {
        }
    }

    /** v1359: 清掉这张卡的补批在途记录（补批跑完、
     * 没发出去、超时都走这里；记录没了下次点按可
     * 再发一批）。 */
    static void clearRefillInflight(Context ctx,
            String cardId) {
        if (ctx == null || cardId == null
                || cardId.isEmpty()) return;
        try {
            String s = SettingsStore.readTextRobust(
                    REFILL_INFLIGHT_PATH);
            if (s == null || s.isEmpty()) return;
            StringBuilder sb = new StringBuilder();
            for (String ln : s.split("\n", -1)) {
                if (ln == null || ln.isEmpty()) continue;
                String[] p = ln.split("\t", -1);
                if (p.length >= 1
                        && urlEnc(cardId.trim()).equals(p[0])) {
                    continue;
                }
                if (sb.length() > 0) sb.append('\n');
                sb.append(ln);
            }
            String next = sb.toString();
            if (!next.equals(s)) {
                SettingsStore.writeTextRobust(ctx,
                        new java.io.File(REFILL_INFLIGHT_PATH),
                        next);
            }
        } catch (Throwable ignored) {
        }
    }

    /** v1351: 补批锚点行（纯逻辑）：老卡自己的标
     * 题＋风格拼一句「像《X》这样的<S>剧/电影/歌，
     * 再推一部/一首」——老卡标题已在排除清单里
     * （refillExclude 含 c.name），AI 不会重复推
     * 它。风格或标题空了返回空（不拼半句）。 */
    public static String anchorLineFor(String kind,
            String name, String style, String media) {
        if (name == null || name.trim().isEmpty()
                || style == null || style.trim().isEmpty()) {
            return "";
        }
        boolean song = KIND_SONG.equals(kind);
        String noun;
        String verb;
        if (song) {
            noun = "歌";
            verb = "再推一首";
        } else if ("电影".equals(media)) {
            noun = "电影";
            verb = "再推一部";
        } else {
            noun = "剧";
            verb = "再推一部";
        }
        return "像《" + name.trim() + "》这样的"
                + style.trim() + noun + "，" + verb + "。";
    }

    /** v1340: 随机推荐提示词（纯逻辑）：base 是
     * AiPrompts 取来的推荐默认词；后面接风格行＋常
     * 听/常看行＋歌手行（只有歌）＋最近推荐过行＋
     * 平台行＋任务行。风格没定论、标题/歌手空了，
     * 对应行就不写（不编）。调用方保证至少风格与
     * 标题二者有一，否则不问。
     * v1341: 平台行是通用形——平台名＋ID 种类按平
     * 台填，一个模板走全部平台（wantIdKind 由模板
     * 决议给，见各平台 KnownTpl）；任务行 JSON 也
     * 是通用形 {"title","id","idKind"}（歌加
     * "singer"），见 recoExampleJson。
     * v1343（wei 19:07 定）：AI 只给标题＋歌手，
     * 不用给 ID（ID 是系统的事，系统会拿歌名去平
     * 台搜索）——平台行只留平台名，不再要 ID 种类；
     * 任务行 JSON 只剩 {"title","singer"}（视频
     * 只有 title），尾句「不要猜一个假 ID」随 ID
     * 一起撤掉，改成「推荐不出来就返回 {}，不要编
     * 造」。wantIdKind 参数只留着保签名（老测试调
     * 用它），提示词里不再用它。另：风格没过 30%
     * 结论线时，若有弱锚点（rc.weakStyle），写一句
     * 「偏向 X（约 N%）」——风格在 30% 线上下抖动
     * 时提示词里不至于整行消失（v1342 日志：18:55/
     * 19:00 空、19:00:40 又是抒情流行 30%）。 */
    public static String buildRecoPrompt(String base,
            String kind, RecoCtx rc, String platform,
            String pkg, String wantIdKind,
            List<String> excludeTitles) {
        StringBuilder sb = new StringBuilder();
        if (base != null && !base.trim().isEmpty()) {
            sb.append(base.trim());
        }
        boolean song = KIND_SONG.equals(kind);
        if (rc != null && rc.concluded
                && rc.topStyle != null
                && !rc.topStyle.isEmpty()) {
            sb.append("\n他现在").append(song ? "听歌" : "追剧")
                    .append("的风格是").append(rc.topStyle);
            // v1351: 兜底/补批风格没有占比（share=0）
            // 时不写「占 0%」——AI 会当成完全不看这
            // 类（05:49 补批 AI 回 {} 的疑因之一）；
            // 真归纳出的结论占比恒 ≥30%，这行只影响
            // 兜底/补批锚点。
            if (rc.topShare > 0) {
                sb.append("（占").append(rc.topShare)
                        .append("%");
                if (rc.topCount > 0) {
                    sb.append("，共").append(rc.topCount)
                            .append(song ? " 首已打标" : " 部");
                }
                if (rc.breakdown != null
                        && rc.breakdown.size() > 1) {
                    sb.append("；其次");
                    for (int i = 1; i < rc.breakdown.size();
                            i++) {
                        if (i > 1) sb.append("、");
                        sb.append(rc.breakdown.get(i));
                    }
                }
                sb.append("）。");
            } else {
                sb.append("。");
            }
        } else if (rc != null && rc.weakStyle
                && rc.topStyle != null
                && !rc.topStyle.isEmpty()) {
            // v1343: 没过结论线，只留弱锚点一句。
            sb.append("\n他最近").append(song ? "听歌" : "追剧")
                    .append("的风格偏向").append(rc.topStyle)
                    .append("（约").append(rc.topShare)
                    .append("%）。");
        }
        if (rc != null && rc.titles != null
                && !rc.titles.isEmpty()) {
            sb.append("\n他").append(
                    song ? "常听的歌：" : "常看的剧：");
            int n = 0;
            for (String t : rc.titles) {
                if (t == null || t.trim().isEmpty()) continue;
                if (n >= 15) break;
                if (n > 0) sb.append("、");
                sb.append("《").append(t.trim()).append("》");
                n++;
            }
            sb.append("（共").append(n)
                    .append(song ? " 首）" : " 部）");
        }
        // v1351: 补批锚点行（标题空时才有值）——给 AI
        // 一个具体锚点，不空手问。
        if (rc != null && rc.anchorLine != null
                && !rc.anchorLine.isEmpty()) {
            sb.append("\n").append(rc.anchorLine);
        }
        if (song && rc != null && rc.singers != null
                && !rc.singers.isEmpty()) {
            sb.append("\n他常听的歌手：");
            int n = 0;
            for (String s : rc.singers) {
                if (s == null || s.trim().isEmpty()) continue;
                if (n >= 10) break;
                if (n > 0) sb.append("、");
                sb.append(s.trim());
                n++;
            }
            sb.append("（共").append(n).append(" 位）。");
        }
        if (excludeTitles != null && !excludeTitles.isEmpty()) {
            StringBuilder ex = new StringBuilder();
            boolean first = true;
            for (String t : excludeTitles) {
                if (t == null || t.trim().isEmpty()) continue;
                if (!first) ex.append("、");
                ex.append("《").append(t.trim()).append("》");
                first = false;
            }
            if (!first) {
                sb.append("\n最近推荐过：").append(ex)
                        .append("，这次换一首别的，不要重复。");
            }
        }
        // v1343: 平台行只留平台名——ID 不归 AI 给，
        // 不再要 ID 种类（wantIdKind 留着保签名）。
        sb.append("\n平台：")
                .append(platform == null ? "" : platform)
                .append("。");
        if (song) {
            sb.append("\n随机推荐一首他这个风格的歌：优先"
                    + "从他常听的歌手里随机挑一位，推荐那歌"
                    + "手的一首歌；也可以推荐一首他常听的"
                    + "歌。再多备 5 首同风格、他没听过也没"
                    + "跳过的歌作备选，和主推一起放在 "
                    + "\"spares\" 里（每首都要有歌名和歌手）。"
                    + "只输出 JSON，不要解释、不要编造：");
            sb.append(recoExampleJson(true, wantIdKind))
                    .append("。");
        } else {
            sb.append("\n随机推荐一部他这个风格的剧：优先"
                    + "推荐他常看的剧里的一部，也可以推荐"
                    + "同风格别的剧。再多备 5 部同风格、他"
                    + "没看过也没跳过的作备选，和主推一起"
                    + "放在 \"spares\" 里；再用 \"media\" "
                    + "说明这一批是剧还是电影（\"剧\" 或 "
                    + "\"电影\"）。只输出 JSON，不要解释、"
                    + "不要编造：");
            sb.append(recoExampleJson(false, wantIdKind))
                    .append("。");
        }
        // v1343: 尾句只说推荐不出来回 {}，不再提 ID
        // （旧的那句随 ID 一起撤掉）。
        sb.append("推荐不出来就返回 {}，不要编造。");
        return sb.toString();
    }

    /** v1340: wantIdKind 的主键（"collectionId+trackId"
     * 里 trackId 是拼进链接的那一个；单键就它自己）。 */
    static String recoPrimaryIdKind(String wantIdKind) {
        if (wantIdKind == null || wantIdKind.isEmpty()) {
            return "";
        }
        int plus = wantIdKind.indexOf('+');
        return plus >= 0
                ? wantIdKind.substring(plus + 1).trim()
                : wantIdKind.trim();
    }

    /** v1340: wantIdKind 的副键（苹果双 ID 时
     * collectionId；单键回空）。 */
    static String recoSecondIdKind(String wantIdKind) {
        if (wantIdKind == null) return "";
        int plus = wantIdKind.indexOf('+');
        return plus > 0
                ? wantIdKind.substring(0, plus).trim() : "";
    }

    /** v1343: 推荐回包的 JSON 例子——AI 只给标题＋
     * 歌手，不给 ID：{"title","singer"}（歌），视频
     * 只有 {"title"}。wantIdKind 参数留着保签名，
     * 不再往例子里写 id/idKind（ID 是系统的事）。
     * 旧形 {"title","id","idKind"} 已撤（v1341 的
     * 通用形，AI 给 ID 那路已死）。 */
    static String recoExampleJson(boolean song,
            String wantIdKind) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"title\":\"…\"");
        if (song) {
            sb.append(",\"singer\":\"…\"");
        }
        // v1350: 主推之外再多备 5 首/5 部（同风格备选，
        // wei 2026-12-20 02:33 定；歌的备选带 singer，
        // 视频的备选只有 title——视频提示词里不许出
        // 现 "singer"（v1341 断言）；视频再带 media
        // 说明这一批是剧还是电影。
        sb.append(",\"spares\":[");
        for (int i = 0; i < SPARE_COUNT; i++) {
            if (i > 0) sb.append(",");
            sb.append("{\"title\":\"…\"");
            if (song) sb.append(",\"singer\":\"…\"");
            sb.append("}");
        }
        sb.append("]");
        if (!song) sb.append(",\"media\":\"剧\"");
        sb.append("}");
        return sb.toString();
    }

    // ---------- ID 缓存（要 Context，App 进程专用） ----------

    private static SharedPreferences idPrefs(
            Context ctx) {
        return ctx.getSharedPreferences(ID_PREFS,
                Context.MODE_PRIVATE);
    }

    private static String idKey(String kind, String title,
            String pkg) {
        return (kind == null ? "" : kind) + "|"
                + StyleReco.norm(title) + "|"
                + (pkg == null ? "" : pkg);
    }

    /** 读缓存的 ID（没有回 null）。 */
    public static MediaId getCachedId(Context ctx,
            String kind, String title, String pkg) {
        if (ctx == null) return null;
        return getCachedId(idPrefs(ctx), kind, title, pkg);
    }

    /** v1347: 读缓存的 ID（prefs 形态；harness 读）。 */
    public static MediaId getCachedId(
            android.content.SharedPreferences prefs,
            String kind, String title, String pkg) {
        if (prefs == null || title == null
                || title.trim().isEmpty()) {
            return null;
        }
        try {
            String raw = prefs.getString(
                    idKey(kind, title, pkg), "");
            if (raw == null || raw.isEmpty()) return null;
            JSONObject o = new JSONObject(raw);
            String id = o.optString("id", "").trim();
            if (id.isEmpty() || !isPlausibleId(id)) {
                return null;
            }
            MediaId m = new MediaId(id,
                    o.optString("idKind", ""));
            // v1338 苹果双 ID：旧缓存没有 id2 字段时留空。
            String id2 = o.optString("id2", "").trim();
            if (!id2.isEmpty() && isPlausibleId(id2)) {
                m.id2 = id2;
                m.idKind2 = o.optString("idKind2", "");
            }
            // v1348 爱奇艺第三 ID：旧缓存没有 id3 字段时留空。
            String id3 = o.optString("id3", "").trim();
            if (!id3.isEmpty() && isPlausibleId(id3)) {
                m.id3 = id3;
                m.idKind3 = o.optString("idKind3", "");
            }
            return m;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 写缓存的 ID（同歌同平台覆盖旧的，只留最新一条）。
     * v1338：苹果双 ID 时一并存 id2（collectionId）。
     * v1348：爱奇艺三件套时一并存 id3（cid）。 */
    public static void saveCachedId(Context ctx,
            String kind, String title, String pkg,
            MediaId mid) {
        if (ctx == null || mid == null) return;
        saveCachedId(ctx, kind, title, pkg,
                mid.id, mid.idKind, mid.id2, mid.idKind2,
                mid.id3, mid.idKind3);
    }

    /** 写缓存的 ID（同歌同平台覆盖旧的，只留最新一条）。 */
    public static void saveCachedId(Context ctx,
            String kind, String title, String pkg,
            String id, String idKind) {
        saveCachedId(ctx, kind, title, pkg,
                id, idKind, "", "");
    }

    private static void saveCachedId(Context ctx,
            String kind, String title, String pkg,
            String id, String idKind,
            String id2, String idKind2) {
        saveCachedId(ctx, kind, title, pkg,
                id, idKind, id2, idKind2, "", "");
    }

    private static void saveCachedId(Context ctx,
            String kind, String title, String pkg,
            String id, String idKind,
            String id2, String idKind2,
            String id3, String idKind3) {
        if (ctx == null) return;
        saveCachedId(idPrefs(ctx), kind, title, pkg,
                id, idKind, id2, idKind2, id3, idKind3);
    }

    /** v1347: 写缓存的 ID（prefs 形态；播放证实后才调）。 */
    private static void saveCachedId(
            android.content.SharedPreferences prefs,
            String kind, String title, String pkg,
            String id, String idKind) {
        saveCachedId(prefs, kind, title, pkg,
                id, idKind, "", "");
    }

    /** v1347: 写缓存的 ID（prefs 形态；播放证实后才调）。 */
    private static void saveCachedId(
            android.content.SharedPreferences prefs,
            String kind, String title, String pkg,
            String id, String idKind,
            String id2, String idKind2) {
        saveCachedId(prefs, kind, title, pkg,
                id, idKind, id2, idKind2, "", "");
    }

    /** v1348: 写缓存的 ID（prefs 形态；播放证实后才调；
     * 三件套全存，少一件下次拼链接就拼不出）。 */
    private static void saveCachedId(
            android.content.SharedPreferences prefs,
            String kind, String title, String pkg,
            String id, String idKind,
            String id2, String idKind2,
            String id3, String idKind3) {
        if (prefs == null || title == null || id == null) {
            return;
        }
        title = title.trim();
        id = id.trim();
        if (title.isEmpty() || id.isEmpty()
                || !isPlausibleId(id)) {
            return;
        }
        try {
            JSONObject o = new JSONObject();
            o.put("id", id);
            o.put("idKind", idKind == null ? "" : idKind);
            if (id2 != null && !id2.trim().isEmpty()
                    && isPlausibleId(id2.trim())) {
                o.put("id2", id2.trim());
                o.put("idKind2",
                        idKind2 == null ? "" : idKind2);
            }
            if (id3 != null && !id3.trim().isEmpty()
                    && isPlausibleId(id3.trim())) {
                o.put("id3", id3.trim());
                o.put("idKind3",
                        idKind3 == null ? "" : idKind3);
            }
            o.put("ts", System.currentTimeMillis());
            prefs.edit().putString(
                    idKey(kind, title, pkg),
                    o.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    /** v1347: 从 ID 缓存账里删一条（毒 ID 自清用：
     * 播出来不是这首，说明账里这条是错的）。 */
    public static void evictCachedId(Context ctx,
            String kind, String title, String pkg) {
        if (ctx == null) return;
        evictCachedId(idPrefs(ctx), kind, title, pkg);
    }

    /** v1347: 可离线测的删账本体（prefs 形态）。 */
    public static void evictCachedId(
            android.content.SharedPreferences prefs,
            String kind, String title, String pkg) {
        if (prefs == null || title == null
                || title.trim().isEmpty()) {
            return;
        }
        try {
            prefs.edit().remove(
                    idKey(kind, title, pkg)).apply();
            FileLog.i("MediaPlay id=evict kind=" + kind
                    + " title=" + title + " pkg=" + pkg);
        } catch (Throwable ignored) {
        }
    }

    /** v1347: 一次性清掉毒 ID 缓存——v1342 时代 AI
     * 编的 ID（如 Lemon 名下那条晴天 songmid
     * 0039MnYb0qxYhV）仍在账里，管线先查缓存就短路
     * 了真查。升到 v1347 第一次跑就清整本（lastReco
     * 也一并清，只是最近推荐去重，丢了无害），清完
     * 立 flag，第二次是 no-op。flag 与账同本：clear
     * 后同笔写回。 */
    public static void purgeMediaIdsOnce(Context ctx) {
        if (ctx == null) return;
        purgeMediaIdsOnce(idPrefs(ctx));
    }

    /** v1347: 可离线测的清账本体（prefs 形态；
     * harness 用代理 prefs 喂）。 */
    public static void purgeMediaIdsOnce(
            android.content.SharedPreferences prefs) {
        if (prefs == null) return;
        try {
            if (prefs.getBoolean(
                    "mediaids_purged_v1347", false)) {
                return;
            }
            int n = prefs.getAll().size();
            prefs.edit().clear().putBoolean(
                    "mediaids_purged_v1347", true).apply();
            FileLog.i("MediaPlay idcache purge v1347"
                    + " cleared=" + n);
        } catch (Throwable ignored) {
        }
    }

    /** v1347: 两标题是不是同一首/同一部——去副标题
     * （v1346 校验同款：官方名常带 " - 英文副标题"，
     * 如地球儀 - Spinning Globe）再按 StyleReco.norm
     * 归一；相等或互含都算对（findLink 同款互含规则）。 */
    public static boolean sameTitle(String a, String b) {
        if (a == null || b == null) return false;
        String na = StyleReco.norm(
                WebIdLookup.stripSubtitle(a));
        String nb = StyleReco.norm(
                WebIdLookup.stripSubtitle(b));
        if (na.isEmpty() || nb.isEmpty()) return false;
        return na.equals(nb) || na.contains(nb)
                || nb.contains(na);
    }

    /** v1347: 从直放链接里反提 ID（卡上只有链接、
     * 没有 ID 时用；记忆里直达链接那路）。只认已知
     * 模板的取 ID 位（v1348 起十三家：八家音乐＋
     * 五家视频）；不认回 null，不猜。纯字符串解析，
     * 不用 android.net.Uri（离线可测）。 */
    public static MediaId extractIdFromUri(String uri) {
        if (uri == null || uri.trim().isEmpty()) {
            return null;
        }
        try {
            String u = uri.trim();
            String low = u.toLowerCase(
                    java.util.Locale.US);
            if (low.startsWith("meizu-music://")) {
                String id = queryParam(u, "songmid");
                if (isPlausibleId(id)) {
                    return new MediaId(id, "songmid");
                }
                id = queryParam(u, "songid");
                if (isPlausibleId(id)) {
                    return new MediaId(id, "songid");
                }
                return null;
            }
            if (low.startsWith("qqmusic://")) {
                String p = queryParam(u, "p");
                if (p == null) return null;
                String dec;
                try {
                    dec = java.net.URLDecoder.decode(
                            p, "UTF-8");
                } catch (Throwable t) {
                    dec = p;
                }
                int i = dec.indexOf("\"songmid\"");
                if (i < 0) return null;
                int c = dec.indexOf(':', i);
                int q1 = c < 0 ? -1 : dec.indexOf('"', c);
                int q2 = q1 < 0 ? -1
                        : dec.indexOf('"', q1 + 1);
                if (q1 < 0 || q2 <= q1) return null;
                String id = dec.substring(q1 + 1, q2);
                return isPlausibleId(id)
                        ? new MediaId(id, "songmid") : null;
            }
            if (low.startsWith("orpheus://song/")) {
                String id = lastSegment(u);
                return isPlausibleId(id)
                        ? new MediaId(id, "songid") : null;
            }
            if (low.startsWith("kugou://")) {
                String id = queryParam(u, "hash");
                return isPlausibleId(id)
                        ? new MediaId(id, "FileHash") : null;
            }
            if (low.startsWith("kwapp://")) {
                String id = queryParam(u, "rid");
                return isPlausibleId(id)
                        ? new MediaId(id, "rid") : null;
            }
            if (low.startsWith("mgmusic://")) {
                String id = queryParam(u, "id");
                return isPlausibleId(id)
                        ? new MediaId(id, "contentId") : null;
            }
            if (low.startsWith("https://music.apple.com/")) {
                String id = queryParam(u, "i");
                return isPlausibleId(id)
                        ? new MediaId(id, "trackId") : null;
            }
            if (low.startsWith("luna://")) {
                String id = queryParam(u, "track_id");
                return isPlausibleId(id)
                        ? new MediaId(id, "track_id") : null;
            }
            if (low.startsWith("bilibili://video/")) {
                String id = lastSegment(u);
                return isPlausibleId(id)
                        ? new MediaId(id, "bvid") : null;
            }
            // v1348: 视频四家（直放链接里反提 ID；多 ID
            // 的全提，证实缓存要整套存，少一件下次拼
            // 不出链接）。
            if (low.startsWith("iqiyi://mobile/player")) {
                String tvid = queryParam(u, "tvid");
                if (!isPlausibleId(tvid)) return null;
                MediaId m = new MediaId(tvid, "tvid");
                String aid = queryParam(u, "aid");
                if (isPlausibleId(aid)) {
                    m.id2 = aid;
                    m.idKind2 = "aid";
                }
                String cid = queryParam(u, "cid");
                if (isPlausibleId(cid)) {
                    m.id3 = cid;
                    m.idKind3 = "cid";
                }
                return m;
            }
            if (low.startsWith(
                    "txvideo://v.qq.com/videodetailactivity")) {
                String cid = queryParam(u, "cid");
                if (!isPlausibleId(cid)) return null;
                MediaId m = new MediaId(cid, "cid");
                String vid = queryParam(u, "vid");
                if (isPlausibleId(vid)) {
                    m.id2 = vid;
                    m.idKind2 = "vid";
                }
                return m;
            }
            if (low.startsWith("youku://play")) {
                String id = queryParam(u, "vid");
                if (isPlausibleId(id)) {
                    return new MediaId(id, "vid");
                }
                id = queryParam(u, "id");
                return isPlausibleId(id)
                        ? new MediaId(id, "vid") : null;
            }
            if (low.startsWith("imgotv://player")) {
                String id = queryParam(u, "videoId");
                if (isPlausibleId(id)) {
                    return new MediaId(id, "videoId");
                }
                id = queryParam(u, "clipId");
                return isPlausibleId(id)
                        ? new MediaId(id, "clipId") : null;
            }
            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** v1349: 从网页地址里抠视频 ID（wei 2026-12-20
     * 02:28 定「那就扣链接啊」）——ID 就在封面页地址
     * 里，不用抓页面内容（腾讯搜页/封面页抓回来都是
     * JS 空壳，2026-12-20 curl 已验）。只认下面这几
     * 种地址形，别的回 null，不猜：
     * 腾讯 v.qq.com/x/cover/<cid>[/<vid>.html] →
     * id=cid（mzc00200 开头）、id2=vid（有才带）；
     * 芒果 mgtv.com/b/<clipId>/<videoId>.html →
     * id=videoId（数字）、id2=clipId；优酷
     * v.youku.com/v_show/id_<vid>.html /
     * m.youku.com/video/id_<vid>.html → id=vid；
     * 哔哩哔哩 bilibili.com/video/<bvid> → id=bvid。
     * 爱奇艺 v_ 地址不认（vcode ≠ tvid，tvid 在页
     * 内嵌 JSON 里，v1348 那条路拿）；b23.tv 短链
     * 不认（要跳转解析，纯字符串抠不出来）。纯字符
     * 串解析，离线可测。 */
    public static MediaId extractIdFromUrl(String url) {
        if (url == null || url.trim().isEmpty()) return null;
        try {
            String u = url.trim();
            int q = u.indexOf('?');
            if (q >= 0) u = u.substring(0, q);
            int h = u.indexOf('#');
            if (h >= 0) u = u.substring(0, h);
            while (u.endsWith("/")) {
                u = u.substring(0, u.length() - 1);
            }
            int schemeEnd = u.indexOf("://");
            if (schemeEnd < 0) return null;
            String rest = u.substring(schemeEnd + 3);
            int slash = rest.indexOf('/');
            String host = slash < 0 ? rest
                    : rest.substring(0, slash);
            String path = slash < 0 ? ""
                    : rest.substring(slash);
            String hostLow =
                    host.toLowerCase(java.util.Locale.US);
            if (hostLow.startsWith("www.")) {
                hostLow = hostLow.substring(4);
            }
            String[] seg = path.split("/");
            // seg[0] 是 ""（path 以 / 开头）。
            if ("v.qq.com".equals(hostLow)) {
                // /x/cover/<cid>[/<vid>.html]
                if (seg.length >= 4 && "x".equalsIgnoreCase(
                        seg[1]) && "cover".equalsIgnoreCase(
                        seg[2])) {
                    String cid = stripHtml(seg[3]);
                    if (!isTencentCid(cid)) return null;
                    MediaId m = new MediaId(cid, "cid");
                    if (seg.length >= 5) {
                        String vid = stripHtml(seg[4]);
                        if (isPlausibleId(vid)) {
                            m.id2 = vid;
                            m.idKind2 = "vid";
                        }
                    }
                    return m;
                }
                return null;
            }
            if ("mgtv.com".equals(hostLow)
                    || "m.mgtv.com".equals(hostLow)) {
                // /b/<clipId>/<videoId>.html
                if (seg.length >= 4 && "b".equalsIgnoreCase(
                        seg[1])) {
                    String clip = seg[2];
                    String vid = stripHtml(seg[3]);
                    if (!isAllDigits(clip)
                            || !isAllDigits(vid)) {
                        return null;
                    }
                    if (!isPlausibleId(vid)) return null;
                    MediaId m = new MediaId(vid, "videoId");
                    m.id2 = clip;
                    m.idKind2 = "clipId";
                    return m;
                }
                return null;
            }
            if ("v.youku.com".equals(hostLow)
                    || "youku.com".equals(hostLow)) {
                // /v_show/id_<vid>.html
                if (seg.length >= 3
                        && "v_show".equalsIgnoreCase(seg[1])
                        && seg[2].startsWith("id_")) {
                    String vid = stripHtml(
                            seg[2].substring(3));
                    return isPlausibleId(vid)
                            ? new MediaId(vid, "vid") : null;
                }
                return null;
            }
            if ("m.youku.com".equals(hostLow)) {
                // /video/id_<vid>.html
                if (seg.length >= 3
                        && "video".equalsIgnoreCase(seg[1])
                        && seg[2].startsWith("id_")) {
                    String vid = stripHtml(
                            seg[2].substring(3));
                    return isPlausibleId(vid)
                            ? new MediaId(vid, "vid") : null;
                }
                return null;
            }
            if ("bilibili.com".equals(hostLow)
                    || hostLow.endsWith(".bilibili.com")) {
                // /video/<bvid>
                if (seg.length >= 3
                        && "video".equalsIgnoreCase(seg[1])) {
                    String id = seg[2];
                    return isPlausibleId(id)
                            ? new MediaId(id, "bvid") : null;
                }
                return null;
            }
            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** v1349: 腾讯封面 ID 形（反编译报告：cid 形如
     * mzc00200 + 7 位小写字母数字）。 */
    static boolean isTencentCid(String cid) {
        if (cid == null) return false;
        if (!cid.startsWith("mzc00200")) return false;
        int n = cid.length();
        if (n < 9 || n > 20) return false;
        if (!isPlausibleId(cid)) return false;
        for (int i = 8; i < n; i++) {
            char c = cid.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z')
                    || (c >= '0' && c <= '9');
            if (!ok) return false;
        }
        return true;
    }

    /** v1349: 全数字串（芒果 clipId/videoId 用）。 */
    static boolean isAllDigits(String s) {
        if (s == null || s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    /** v1349: path 段去 .html/.htm 后缀。 */
    static String stripHtml(String seg) {
        if (seg == null) return null;
        String low = seg.toLowerCase(java.util.Locale.US);
        if (low.endsWith(".html")) {
            return seg.substring(0, seg.length() - 5);
        }
        if (low.endsWith(".htm")) {
            return seg.substring(0, seg.length() - 4);
        }
        return seg;
    }

    /** v1349: 扣链接待办（wei 02:28「那就扣链接啊」
     * 的落地）：管线在某平台查不到 ID 时记一笔「这
     * 部剧还缺链接」（30 分钟有效、一次消耗），之
     * 后他打开那家封面页、框架钩子抓到地址时，凭
     * 这笔把地址和剧名对上号、记进链接账（下次查
     * 就从链接里扣）。只认同一平台、30 分钟内、封
     * 面地址形三点都对得上；对不上不记、不缓存。
     * 与 ID 缓存分开记（flymebobo_linkneed），不走
     * v1347 那本毒账。 */
    public static final String PREF_LINK_NEED =
            "flymebobo_linkneed";
    public static final long LINK_NEED_TTL_MS =
            30 * 60 * 1000L;

    public static void noteLinkNeed(Context ctx, String kind,
            String pkg, String title) {
        if (ctx == null || pkg == null || pkg.isEmpty()
                || title == null || title.trim().isEmpty()) {
            return;
        }
        try {
            SharedPreferences prefs = ctx.getSharedPreferences(
                    PREF_LINK_NEED, Context.MODE_PRIVATE);
            noteLinkNeed(prefs, kind, pkg, title);
        } catch (Throwable ignored) {
        }
    }

    static void noteLinkNeed(SharedPreferences prefs,
            String kind, String pkg, String title) {
        if (prefs == null || pkg == null || pkg.isEmpty()
                || title == null || title.trim().isEmpty()) {
            return;
        }
        try {
            prefs.edit()
                    .putString("linkneed_" + pkg,
                            (kind == null ? "" : kind) + "\n"
                            + title.trim() + "\n"
                            + System.currentTimeMillis())
                    .apply();
        } catch (Throwable ignored) {
        }
    }

    /** 取一次活的待办（同平台、30 分钟内）：有就
     * 消费掉回 {kind, title}；过期/没有回 null。 */
    public static String[] takeLinkNeed(Context ctx,
            String pkg) {
        if (ctx == null || pkg == null || pkg.isEmpty()) {
            return null;
        }
        try {
            SharedPreferences prefs = ctx.getSharedPreferences(
                    PREF_LINK_NEED, Context.MODE_PRIVATE);
            return takeLinkNeed(prefs, pkg);
        } catch (Throwable ignored) {
            return null;
        }
    }

    static String[] takeLinkNeed(SharedPreferences prefs,
            String pkg) {
        if (prefs == null || pkg == null || pkg.isEmpty()) {
            return null;
        }
        try {
            String key = "linkneed_" + pkg;
            String v = prefs.getString(key, null);
            if (v == null) return null;
            prefs.edit().remove(key).apply();
            String[] parts = v.split("\n", 3);
            if (parts.length < 3) return null;
            long ts;
            try {
                ts = Long.parseLong(parts[2].trim());
            } catch (Throwable t) {
                return null;
            }
            if (System.currentTimeMillis() - ts
                    > LINK_NEED_TTL_MS) {
                return null;
            }
            return new String[]{parts[0], parts[1]};
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** v1347: 取链接 ?a=b&c=d 里指定参数的值（URL
     * 解码后回；没有回 null）。 */
    static String queryParam(String uri, String key) {
        if (uri == null || key == null) return null;
        int q = uri.indexOf('?');
        if (q < 0) return null;
        String qs = uri.substring(q + 1);
        int h = qs.indexOf('#');
        if (h >= 0) qs = qs.substring(0, h);
        for (String part : qs.split("&")) {
            int e = part.indexOf('=');
            if (e <= 0) continue;
            String k = part.substring(0, e);
            if (!k.equals(key)) continue;
            String v = part.substring(e + 1);
            try {
                return java.net.URLDecoder.decode(
                        v, "UTF-8");
            } catch (Throwable t) {
                return v;
            }
        }
        return null;
    }

    /** v1347: 取链接 path 最后一段（去 query/fragment）。 */
    static String lastSegment(String uri) {
        if (uri == null) return null;
        String u = uri.trim();
        int q = u.indexOf('?');
        if (q >= 0) u = u.substring(0, q);
        int h = u.indexOf('#');
        if (h >= 0) u = u.substring(0, h);
        while (u.endsWith("/")) {
            u = u.substring(0, u.length() - 1);
        }
        int s = u.lastIndexOf('/');
        if (s < 0 || s == u.length() - 1) return null;
        return u.substring(s + 1);
    }

    /** v1347: 播放证实缓存 —— 直放链接发出后才武装，
     * 会话报出同一首才把 ID 写进缓存（wei 2026-12-19
     * 23:53 定：播过的歌 ID 正确的才缓存本地）。
     * 武装只活 30 秒：窗口内第一次报出同一首标题即
     * 证实、写缓存；窗口内只报出别的标题、窗口过后
     * 还没对上，说明这条 ID 播的不是这首——把账里
     * 同名那条清掉（毒缓存自清）；用户没播/切歌前
     * 没会话，武装静默过期、什么都不写——是对的，
     * 不是 bug。武装只在 App 进程内存里（30 秒短命、
     * 丢了只少一次缓存），不落盘。 */
    public static final long PLAY_CONFIRM_WINDOW_MS =
            30000L;
    private static volatile String armKind = "";
    private static volatile String armTitle = "";
    private static volatile String armPkg = "";
    private static volatile String armId = "";
    private static volatile String armIdKind = "";
    // v1348: 武装也要整套 ID（爱奇艺三件套、腾讯双
    // ID、苹果双 ID——证实缓存只存主键，下次拼链接
    // 就缺件拼不出；v1347 只武装主键是多 ID 平台
    // 的潜伏缺口）。
    private static volatile String armId2 = "";
    private static volatile String armIdKind2 = "";
    private static volatile String armId3 = "";
    private static volatile String armIdKind3 = "";
    private static volatile long armAt = 0L;
    private static volatile boolean armMismatch = false;

    /** v1347: 武装一次播放证实（发直放链接时调）。
     * ID 空时试着从链接里反提；还提不到就不武装
     * （链接照发，只是这次不缓存）。 */
    public static synchronized void armPlayConfirm(
            String kind, String title, String pkg,
            String id, String idKind, String directUri) {
        MediaId m = new MediaId(
                id == null ? "" : id,
                idKind == null ? "" : idKind);
        armPlayConfirm(kind, title, pkg, m, directUri);
    }

    /** v1348: 武装一次播放证实（整套 ID 版；NS 侧
     * compose 处有完整 mid 就走这条）。mid 里缺的
     * 第二/第三 ID 再从链接里反提（卡上点「放」那
     * 路只有主键＋链接，链接里三件全有）。 */
    public static synchronized void armPlayConfirm(
            String kind, String title, String pkg,
            MediaId mid, String directUri) {
        String id = mid == null ? "" : mid.id;
        String idKind = mid == null ? "" : mid.idKind;
        String id2 = mid == null ? "" : mid.id2;
        String idKind2 = mid == null ? "" : mid.idKind2;
        String id3 = mid == null ? "" : mid.id3;
        String idKind3 = mid == null ? "" : mid.idKind3;
        if (id == null || id.trim().isEmpty()) {
            MediaId ex = extractIdFromUri(directUri);
            if (ex != null) {
                id = ex.id;
                idKind = ex.idKind;
                id2 = ex.id2;
                idKind2 = ex.idKind2;
                id3 = ex.id3;
                idKind3 = ex.idKind3;
            }
        } else if ((id2 == null || id2.trim().isEmpty()
                || id3 == null || id3.trim().isEmpty())) {
            MediaId ex = extractIdFromUri(directUri);
            if (ex != null) {
                if ((id2 == null || id2.trim().isEmpty())
                        && ex.id2 != null
                        && !ex.id2.trim().isEmpty()) {
                    id2 = ex.id2;
                    idKind2 = ex.idKind2;
                }
                if ((id3 == null || id3.trim().isEmpty())
                        && ex.id3 != null
                        && !ex.id3.trim().isEmpty()) {
                    id3 = ex.id3;
                    idKind3 = ex.idKind3;
                }
            }
        }
        if (id == null || id.trim().isEmpty()
                || !isPlausibleId(id.trim())
                || title == null || title.trim().isEmpty()) {
            return;
        }
        armKind = kind == null ? "" : kind;
        armTitle = title.trim();
        armPkg = pkg == null ? "" : pkg;
        armId = id.trim();
        armIdKind = idKind == null ? "" : idKind;
        armId2 = id2 == null ? "" : id2.trim();
        armIdKind2 = idKind2 == null ? "" : idKind2;
        armId3 = id3 == null ? "" : id3.trim();
        armIdKind3 = idKind3 == null ? "" : idKind3;
        armAt = System.currentTimeMillis();
        armMismatch = false;
        FileLog.i("MediaPlay arm kind=" + armKind
                + " title=" + armTitle + " pkg=" + armPkg
                + " id=" + armId + " idKind=" + armIdKind
                + (armId2.isEmpty() ? ""
                        : " id2=" + armId2)
                + (armId3.isEmpty() ? ""
                        : " id3=" + armId3));
    }

    /** v1347: 测试用——当前有没有武装（harness 读）。 */
    public static synchronized boolean hasArm() {
        return armAt != 0L;
    }

    /** v1347: 生产入口：会话报曲时调（NS 侧歌词轮询 /
     * 元数据回调；title 是会话 TITLE，title2 是通知
     * 标题，两者任一对上即算播对了——TITLE 有时是
     * 署名行；playing 为 false 时不判，免得暂停在
     * 上一首时错杀一条对的缓存）。 */
    public static void checkPlayConfirm(Context ctx,
            String sessionPkg, String sessionTitle,
            String sessionTitle2, boolean playing) {
        if (ctx == null) return;
        checkPlayConfirm(idPrefs(ctx), sessionPkg,
                sessionTitle, sessionTitle2, playing,
                System.currentTimeMillis());
    }

    /** v1347: 可离线测的证实本体（prefs 形态＋可注入
     * 时间；harness 用代理 prefs 喂、调时间快进）。 */
    public static synchronized void checkPlayConfirm(
            android.content.SharedPreferences prefs,
            String sessionPkg, String sessionTitle,
            String sessionTitle2, boolean playing,
            long now) {
        if (armAt == 0L) return;
        if (now - armAt > PLAY_CONFIRM_WINDOW_MS) {
            // 窗口过了：期间报过别的标题＝这条 ID 播的
            // 不是这首，清掉账里同名那条（毒缓存自清）；
            // 一次都没报过＝没播，静默过期、不清。
            if (armMismatch) {
                evictCachedId(prefs, armKind, armTitle,
                        armPkg);
            }
            disarm();
            return;
        }
        if (!playing) return;
        if (sessionPkg != null && !sessionPkg.isEmpty()
                && !sessionPkg.equals(armPkg)) {
            return;
        }
        if (sameTitle(armTitle, sessionTitle)
                || sameTitle(armTitle, sessionTitle2)) {
            saveCachedId(prefs, armKind, armTitle, armPkg,
                    armId, armIdKind, armId2, armIdKind2,
                    armId3, armIdKind3);
            FileLog.i("MediaPlay id=proven kind=" + armKind
                    + " title=" + armTitle + " pkg=" + armPkg
                    + " id=" + armId + " idKind=" + armIdKind
                    + (armId2.isEmpty() ? ""
                            : " id2=" + armId2)
                    + (armId3.isEmpty() ? ""
                            : " id3=" + armId3));
            disarm();
            return;
        }
        // 标题对不上：先记一笔、不立刻清——App 可能还
        // 在切歌（前一首的会话先报上来），等窗口过后
        // 还没对上再清。
        if (!armMismatch) {
            armMismatch = true;
            FileLog.i("MediaPlay arm mismatch kind="
                    + armKind + " title=" + armTitle
                    + " pkg=" + armPkg
                    + " session=" + sessionTitle);
        }
    }

    private static synchronized void disarm() {
        armKind = "";
        armTitle = "";
        armPkg = "";
        armId = "";
        armIdKind = "";
        armId2 = "";
        armIdKind2 = "";
        armId3 = "";
        armIdKind3 = "";
        armAt = 0L;
        armMismatch = false;
    }

    /** v1340: 最近推荐过的标题（轻量去重，不建重账）：
     * 存在 ID 缓存同一 prefs 里，key = "lastReco|" +
     * kind，JSON 数组，最多留 3 条；提示词里拿它让
     * AI 换一首，同一首不连着推两次。 */
    public static List<String> lastRecoTitles(Context ctx,
            String kind) {
        List<String> out = new ArrayList<>();
        if (ctx == null) return out;
        try {
            String raw = idPrefs(ctx).getString(
                    "lastReco|" + (kind == null ? "" : kind),
                    "");
            if (raw == null || raw.isEmpty()) return out;
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length() && i < 3; i++) {
                String t = arr.optString(i, "").trim();
                if (!t.isEmpty()) out.add(t);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** v1340: 记一条最近推荐过的标题（最新在前，
     * 去重，最多留 3 条）。 */
    public static void noteRecoTitle(Context ctx,
            String kind, String title) {
        if (ctx == null || title == null
                || title.trim().isEmpty()) {
            return;
        }
        try {
            String t = title.trim();
            List<String> cur = lastRecoTitles(ctx, kind);
            List<String> next = new ArrayList<>();
            next.add(t);
            for (String c : cur) {
                if (next.size() >= 3) break;
                if (!t.equals(c)) next.add(c);
            }
            JSONArray arr = new JSONArray();
            for (String s : next) arr.put(s);
            idPrefs(ctx).edit().putString(
                    "lastReco|" + (kind == null ? "" : kind),
                    arr.toString()).apply();
        } catch (Throwable ignored) {
        }
    }
}
