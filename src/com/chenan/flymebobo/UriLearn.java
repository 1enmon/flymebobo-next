package com.chenan.flymebobo;

import java.util.Locale;

/**
 * v1333: 纯字符串的链接学习工具——无 Android 依赖，可在
 * system_server 进程（FrameworkStartHook）与 App 进程
 * （RootAppDb.learnCapturedUri）共用，也可离线单测。
 *
 * 三件事：
 *  1. searchTemplateFromUrl / schemeOf：与
 *     RootAppDb.learnFromRealLinks 原来那套一字不差的
 *     推导（path 含 search 且带 q/keyword/query/kw/key
 *     参数才成模板；http/https 不成 scheme）。RootAppDb
 *     里那两个私有方法自 v1333 起直接委托到这里，行为
 *     不变，只剩一份实现。
 *  2. scrubUri：隐私过滤——只留深链模板要的东西
 *     （scheme/host/path 与搜索类参数），凭证类参数
 *     （token/密码/session/签名/验证码等）与形似凭证
 *     的长串一律去掉；content/file/intent 这类根本不
 *     是深链的直接丢掉；userinfo（scheme://user:pass@
 *     host）直接丢掉。返回 null 表示这条链接不许记。
 *  3. displayName / kindFor：给记下的真链接配名字与
 *     类（RecoCard.saveLink 要的两个字段），与
 *     saveFromShare 的口径一致（名字截 20 字；歌走
 *     song，淘宝/京东/拼多多走 item，其余走 shop）。
 */
public final class UriLearn {

    private UriLearn() {
    }

    /** learnFromRealLinks 认的搜索参数（RootAppDb 原样）。 */
    public static final String[] SEARCH_KEYS = {
            "q", "keyword", "query", "kw", "key"
    };

    /** 按名去掉的凭证类参数（小写比对）。"key" 不在里面——
     * 它是合法的搜索参数（见 SEARCH_KEYS），只靠值形
     * 状（looksLikeCredential）去拦它。 */
    private static final String[] SENSITIVE_KEYS = {
            "token", "authtoken", "access_token",
            "refresh_token", "auth", "authorization",
            "password", "passwd", "pwd", "secret",
            "client_secret", "session", "sessionid",
            "session_id", "cookie", "apikey", "api_key",
            "accesskey", "signature", "sign", "otp",
            "code"
    };

    /** 真链接 → 搜索模板（RootAppDb 原样，一字不差：
     * 只认含 search 的 path 且带 q/keyword/query/kw/key
     * 参数的，值换 {q}）。 */
    public static String searchTemplateFromUrl(String url) {
        try {
            int qm = url.indexOf('?');
            if (qm < 0) return null;
            String path = url.substring(0, qm);
            String lowPath = path.toLowerCase(
                    java.util.Locale.US);
            if (!lowPath.contains("search")) return null;
            String query = url.substring(qm + 1);
            String[] params = query.split("&");
            for (String p : params) {
                int eq = p.indexOf('=');
                if (eq <= 0) continue;
                String k = p.substring(0, eq)
                        .toLowerCase(
                                java.util.Locale.US);
                if (!"q".equals(k)
                        && !"keyword".equals(k)
                        && !"query".equals(k)
                        && !"kw".equals(k)
                        && !"key".equals(k)) {
                    continue;
                }
                String before = url.substring(0,
                        qm + 1 + query.indexOf(p));
                return before + k + "={q}";
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** scheme（RootAppDb 原样：一字不差；http/https 不算）。 */
    public static String schemeOf(String url) {
        if (url == null) return null;
        int c = url.indexOf("://");
        if (c <= 0) return null;
        String s = url.substring(0, c).trim()
                .toLowerCase(java.util.Locale.US);
        if (s.isEmpty() || "http".equals(s)
                || "https".equals(s)) {
            return null;
        }
        return s;
    }

    /** 这条 URI 值得抓吗——有 scheme，且不是根本不
     * 是深链的那几种。http/https 也算（只作真链接记，
     * 不成模板）。 */
    public static boolean isInterestingUri(String uri) {
        if (uri == null) return false;
        String u = uri.trim();
        if (u.isEmpty()) return false;
        int c = u.indexOf("://");
        if (c <= 0) return false;
        String scheme = u.substring(0, c).trim()
                .toLowerCase(Locale.US);
        if (scheme.isEmpty()) return false;
        if ("content".equals(scheme)
                || "file".equals(scheme)
                || "intent".equals(scheme)
                || "android-app".equals(scheme)) {
            return false;
        }
        return true;
    }

    /** 隐私过滤：去掉凭证类参数与形似凭证的长串，
     * 去掉 userinfo 与 fragment；超长直接丢掉。
     * 返回 null 表示这条链接不许记。 */
    public static String scrubUri(String uri) {
        if (uri == null) return null;
        String u = uri.trim();
        if (u.isEmpty() || u.length() > 2048) return null;
        if (!isInterestingUri(u)) return null;
        int schemeEnd = u.indexOf("://");
        int restStart = schemeEnd + 3;
        // fragment 一律不要（模板与真链接都不需要它）。
        int hash = u.indexOf('#', restStart);
        if (hash >= 0) {
            u = u.substring(0, hash);
        }
        // userinfo（scheme://user:pass@host）直接丢掉。
        int slash = u.indexOf('/', restStart);
        int q = u.indexOf('?', restStart);
        int authEnd = u.length();
        if (slash >= 0) authEnd = Math.min(authEnd, slash);
        if (q >= 0) authEnd = Math.min(authEnd, q);
        int at = u.indexOf('@', restStart);
        if (at >= 0 && at < authEnd) {
            u = u.substring(0, restStart)
                    + u.substring(at + 1);
        }
        int qm = u.indexOf('?');
        if (qm < 0) {
            return u.length() > 512 ? null : u;
        }
        String base = u.substring(0, qm);
        String query = u.substring(qm + 1);
        String[] params = query.split("&");
        StringBuilder kept = new StringBuilder();
        for (String p : params) {
            if (p.isEmpty()) continue;
            int eq = p.indexOf('=');
            String k = eq < 0 ? p : p.substring(0, eq);
            String v = eq < 0 ? "" : p.substring(eq + 1);
            String kl = k.toLowerCase(Locale.US);
            if (isSensitiveKey(kl)) continue;
            if (looksLikeCredential(v)) continue;
            if (kept.length() > 0) kept.append('&');
            kept.append(p);
        }
        String out = kept.length() == 0
                ? base : base + "?" + kept.toString();
        if (out.length() > 512) return null;
        return out;
    }

    private static boolean isSensitiveKey(String kl) {
        if (kl == null || kl.isEmpty()) return false;
        for (String s : SENSITIVE_KEYS) {
            if (s.equals(kl)) return true;
        }
        if (kl.endsWith("_token")
                || kl.endsWith("_secret")
                || kl.endsWith("_key")
                || kl.endsWith("_password")
                || kl.endsWith("_passwd")
                || kl.endsWith("_session")
                || kl.endsWith("password")
                || kl.endsWith("passwd")
                || kl.startsWith("auth")) {
            return true;
        }
        return false;
    }

    /** 值形似凭证：32 字符以上、且全是 token 字母表
     * （字母数字 + / = - _ .）。搜索词带空格或中文，
     * 歌/店 ID 都短于这个长度，不会误伤。 */
    private static boolean looksLikeCredential(String v) {
        if (v == null) return false;
        String d = v;
        try {
            d = java.net.URLDecoder.decode(v, "UTF-8");
        } catch (Throwable ignored) {
        }
        if (d.length() < 32) return false;
        for (int i = 0; i < d.length(); i++) {
            char c = d.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z')
                    || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9')
                    || c == '+' || c == '/' || c == '='
                    || c == '-' || c == '_' || c == '.';
            if (!ok) return false;
        }
        return true;
    }

    /** 搜索词（第一个搜索参数的值，解码后截 20 字），
     * 没有返回 null。 */
    public static String searchValue(String uri) {
        if (uri == null) return null;
        int qm = uri.indexOf('?');
        if (qm < 0) return null;
        String query = uri.substring(qm + 1);
        int hash = query.indexOf('#');
        if (hash >= 0) query = query.substring(0, hash);
        String[] params = query.split("&");
        for (String p : params) {
            int eq = p.indexOf('=');
            if (eq <= 0) continue;
            String k = p.substring(0, eq)
                    .toLowerCase(Locale.US);
            boolean isSearch = false;
            for (String s : SEARCH_KEYS) {
                if (s.equals(k)) {
                    isSearch = true;
                    break;
                }
            }
            if (!isSearch) continue;
            String v = percentDecode(
                    p.substring(eq + 1).replace('+', ' '));
            v = v.trim();
            if (v.isEmpty()) return null;
            if (v.length() > 20) {
                v = v.substring(0, 20).trim();
            }
            return v;
        }
        return null;
    }

    /** 真链接的名字：先取搜索词，没有取最后一段
     * path，再没有取 host；都没有返回 null。 */
    public static String displayName(String uri) {
        if (uri == null) return null;
        String v = searchValue(uri);
        if (v != null && !v.isEmpty()) return v;
        String seg = lastPathSegment(uri);
        if (seg != null && !seg.isEmpty()) return seg;
        String host = hostOf(uri);
        if (host != null && !host.isEmpty()) return host;
        return null;
    }

    /** 真链接的类：歌走 song，淘宝/京东/拼多多走
     * item，其余走 shop（与 saveFromShare 同口径）。 */
    public static String kindFor(String uri) {
        if (uri == null) return "shop";
        String u = uri.toLowerCase(Locale.US);
        String scheme = schemeOf(uri);
        if ("qqmusic".equals(scheme)
                || "orpheus".equals(scheme)
                || "kugou".equals(scheme)
                || "kuwo".equals(scheme)
                || "migu".equals(scheme)
                || "xiami".equals(scheme)
                || u.contains("music.163.com")
                || u.contains("y.qq.com")
                || u.contains("kugou")
                || u.contains("kuwo")
                || u.contains("migu")) {
            return "song";
        }
        if (u.contains("taobao.com")
                || u.contains("tmall.com")
                || u.contains("jd.com")
                || u.contains("jingdong.com")
                || u.contains("pinduoduo.com")
                || "taobao".equals(scheme)) {
            return "item";
        }
        return "shop";
    }

    public static String hostOf(String uri) {
        if (uri == null) return null;
        int c = uri.indexOf("://");
        if (c < 0) return null;
        int start = c + 3;
        int end = uri.length();
        int slash = uri.indexOf('/', start);
        if (slash >= 0) end = Math.min(end, slash);
        int q = uri.indexOf('?', start);
        if (q >= 0) end = Math.min(end, q);
        int hash = uri.indexOf('#', start);
        if (hash >= 0) end = Math.min(end, hash);
        if (end <= start) return null;
        String host = uri.substring(start, end);
        int at = host.lastIndexOf('@');
        if (at >= 0) host = host.substring(at + 1);
        int colon = host.indexOf(':');
        if (colon >= 0) host = host.substring(0, colon);
        return host.isEmpty() ? null : host;
    }

    public static String lastPathSegment(String uri) {
        if (uri == null) return null;
        int qm = uri.indexOf('?');
        String noQuery = qm < 0 ? uri : uri.substring(0, qm);
        int hash = noQuery.indexOf('#');
        if (hash >= 0) noQuery = noQuery.substring(0, hash);
        int slash = noQuery.lastIndexOf('/');
        if (slash < 0) return null;
        String seg = noQuery.substring(slash + 1).trim();
        if (seg.isEmpty()) return null;
        seg = percentDecode(seg);
        if (seg.length() > 20) {
            seg = seg.substring(0, 20).trim();
        }
        return seg.isEmpty() ? null : seg;
    }

    /** 只解 %XX，不动 '+'（path 段里的 '+' 是字面量）。 */
    private static String percentDecode(String s) {
        if (s == null) return null;
        if (s.indexOf('%') < 0) return s;
        StringBuilder out = new StringBuilder();
        byte[] bytes = new byte[s.length()];
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '%' && i + 2 < s.length()) {
                int h = hexVal(s.charAt(i + 1));
                int l = hexVal(s.charAt(i + 2));
                if (h >= 0 && l >= 0) {
                    bytes[n++] = (byte) ((h << 4) + l);
                    i += 2;
                    continue;
                }
            }
            if (n > 0) {
                try {
                    out.append(new String(bytes, 0, n, "UTF-8"));
                } catch (Throwable ignored) {
                    out.append(new String(bytes, 0, n));
                }
                n = 0;
            }
            out.append(c);
        }
        if (n > 0) {
            try {
                out.append(new String(bytes, 0, n, "UTF-8"));
            } catch (Throwable ignored) {
                out.append(new String(bytes, 0, n));
            }
        }
        return out.toString();
    }

    private static int hexVal(char c) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= 'a' && c <= 'f') return c - 'a' + 10;
        if (c >= 'A' && c <= 'F') return c - 'A' + 10;
        return -1;
    }
}
