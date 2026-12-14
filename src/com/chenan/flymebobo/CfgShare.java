package com.chenan.flymebobo;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * flymebobo v1150 — 配置共享 + 数据走主设备（wei
 * 定版，替代已取消的「配置同步」方案）。
 *
 * 模型：同一局域网（LanSync 已发现的设备）里由
 * 用户选定一台「主设备」。被共享的配置（首批 =
 * 天气源链配置 flavor + 彩云/高德 Key，即本地配
 * 置里的天气段）只存主设备一份；从设备需要时向
 * 主设备读同一份（单一出处、读时取最新，不是各
 * 存一份互相推送）。主设备离线 → 从设备用上次
 * 读到的缓存继续工作，功能不停摆。
 *
 * 「数据走主设备」模式（v1155 起无独立开关、
 * 启停跟安全开关：安全关 + 本机是从设备即启
 * 用）：从设备的全部数据服务委托主设备执行——
 * 天气全段查询（fetchByLatLon 成品 + 逐小时）
 * 与 AI 生成类请求（aiChatOnce / aicyAsk 两个收
 * 口）都发给主设备，主设备用自己的通道与钥匙产
 * 出成品回给从设备；本机感知（通知到达、地点判
 * 定采样、来电状态）与呈现（面板/药丸/闪灯/播
 * 报播放）仍在本机不上行。回落以**链接断开事件
 * 本身**为触发：链路一断，未过期成品缓存先顶，
 * 缓存过期/没有立刻走本机通道；链路恢复自动切
 * 回主设备。回执按服务类分开打（WxData / AiGen
 * 的 src= 与 route= 两组）。
 *
 * v1156「走全」补齐（wei 定）：语音播报合成
 * （svc=tts，主设备借道抓取/自带 Key 腿合成
 * PCM 回传、副设备本地播放，字节/耗时记账、
 * 超限超时自动放弃委托）、黄页查询（svc=
 * callerid）、今/明日天气（svc=daily，此前只
 * 共钥匙、查询在本机）、高德周边 POI（svc=
 * poi）、驾车路况两口径（svc=drive/drivegcj）、
 * 地址解析（svc=geocode）、联网搜索（svc=
 * search）全部进委托面；仍留本机的只有感知与
 * 呈现及其就地配套（详见各调用点注释）。
 *
 * 访问控制：读共享配置与数据服务都要过口令——
 * 各机在 LanSync 设置区设同一串「同步口令」，
 * 请求带 HMAC 凭证、载荷用口令派生密钥
 * AES-GCM 加密 + 完整性校验；主设备验不过直接
 * 拒绝并打回执。口令与 Key 永不进日志/回执明
 * 文；共享配置缓存里的 Key 字段经 AiKey 加密落
 * 盘（与应用内 Key 同级）。
 *
 * 通道：复用 LanSync 的发现与 TCP 长连接（扩
 * 展行 cfgShare），不新开端口；仅 LanSync 开启
 * 时工作。本类活在 App 进程（随 LanSync 启停）。
 */
public class CfgShare {

    public static final String KEY_PRIMARY = "lanPrimaryDev";
    public static final String KEY_PASS = "lanSyncPass";
    // v1155: KEY_VIA（lanDataViaPrimary）退役——
    // 「数据走主设备」开关行已摘除，启停跟安全
    // 开关走（见 dataViaPrimary）。

    private static final long PROOF_WINDOW_MS = 180000L;
    private static final long CFG_REFRESH_MS = 30L * 60000L;
    private static final long WX_TTL_MS = 30L * 60000L;
    private static final long HOURLY_TTL_MS = 50L * 60000L;
    private static final long AI_CACHE_TTL_MS = 30L * 60000L;
    private static final long WX_REQ_TIMEOUT_MS = 20000L;
    private static final long CFG_REQ_TIMEOUT_MS = 8000L;
    private static final long AI_REQ_TIMEOUT_MS = 30000L;
    // v1156: 语音委托——请求超时 30s（主设备借道
    // 冷证等待 + 合成都在里面），PCM 回传上限
    // 480KB（≈10 秒 24kHz/16bit 单声道；加密+双
    // 层 base64 后整行仍稳在 LanSync 的 1MB 行限
    // 之内）。超限/超时一律放弃委托、回落本机腿，
    // 不许拖住播报。
    private static final long TTS_REQ_TIMEOUT_MS =
            30000L;
    public static final int MAX_TTS_PCM_BYTES =
            480 * 1024;
    private static final long CALLERID_REQ_TIMEOUT_MS =
            5000L;
    private static final long SVC_REQ_TIMEOUT_MS =
            15000L;

    // ---------------- 结果载体 ----------------

    public static class WxProduct {
        public String[] arr;
        public int sunrise = -1;
        public int sunset = -1;
        public String minutely = "";
        public String alert = "";
        public String src = "";
    }

    public static class AiResult {
        public final String text;
        public final String prov;

        public AiResult(String text, String prov) {
            this.text = text;
            this.prov = prov == null ? "" : prov;
        }
    }

    /** v1156: 语音委托成品——主设备合成的裸 PCM
     * （24kHz/16bit/单声道，与本机各腿同口径）+
     * 主设备实际用的腿（borrow/ownkey）+ 往返
     * 耗时（毫秒，含合成与回传）。 */
    public static class TtsProduct {
        public byte[] pcm;
        public String leg = "";
        public long ms;
    }

    /** 主设备侧的 AI 生成执行口（NS 注册；主设备
     * 用自己的通道与钥匙生成）。 */
    public interface AiServer {
        AiResult serveChat(String userText);

        AiResult serveAicy(String system, String user);
    }

    public static volatile AiServer aiServer;

    // ---------------- 状态 ----------------

    private static volatile Context appCtx;
    private static volatile boolean watcherOn = false;
    /** v1156: 委托启用态的镜像已同步值（watcher
     *  轮询比对、变了才同步，避免 3 秒一写）。 */
    private static volatile Boolean viaMirrorLast =
            null;
    private static volatile boolean routePrimary = false;
    private static volatile long lastCfgFetchAt = 0;
    private static volatile boolean cfgFetchBusy = false;
    private static final ThreadLocal<Boolean> SERVING =
            new ThreadLocal<>();
    private static final ConcurrentHashMap<String, Pending>
            PENDING = new ConcurrentHashMap<>();

    private static class Pending {
        final CountDownLatch latch = new CountDownLatch(1);
        volatile JSONObject plain;
        volatile boolean denied;
    }

    /** AI 成品缓存（同提示词短时复用；主设备不可
     * 达时按回落口径顶一顶，过期即弃）。 */
    private static final LinkedHashMap<String, Object[]>
            AI_CACHE = new LinkedHashMap<String, Object[]>(
                    16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(
                        Map.Entry<String, Object[]> e) {
                    return size() > 32;
                }
            };

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(LanSync.PREFS,
                Context.MODE_PRIVATE);
    }

    // ---------------- 角色与设置 ----------------

    /** 选定的主设备 id；空 = 未选（本机即出处）。 */
    public static String primaryDev(Context ctx) {
        try {
            String v = prefs(ctx).getString(KEY_PRIMARY, "");
            return v == null ? "" : v;
        } catch (Throwable t) {
            return "";
        }
    }

    public static boolean isReader(Context ctx) {
        String p = primaryDev(ctx);
        return !p.isEmpty()
                && !p.equals(LanSync.myDevId(ctx));
    }

    public static boolean isPrimary(Context ctx) {
        return !isReader(ctx);
    }

    public static void setPrimaryDev(Context ctx,
            String dev) {
        try {
            prefs(ctx).edit().putString(KEY_PRIMARY,
                    dev == null ? "" : dev).commit();
        } catch (Throwable ignored) {
        }
        routePrimary = false;
        lastCfgFetchAt = 0;
        if (isReader(ctx)) {
            refreshCfgAsync(ctx, true);
        }
    }

    public static String primaryLabel(Context ctx) {
        if (!isReader(ctx)) {
            return "本机（自己）";
        }
        String p = primaryDev(ctx);
        String nm = LanSync.peerName(p);
        return nm == null || nm.isEmpty() ? p : nm;
    }

    public static boolean hasPassphrase(Context ctx) {
        return !passphrase(ctx).isEmpty();
    }

    private static String passphrase(Context ctx) {
        try {
            String v = prefs(ctx).getString(KEY_PASS, "");
            return v == null ? "" : v;
        } catch (Throwable t) {
            return "";
        }
    }

    public static void setPassphrase(Context ctx,
            String pass) {
        try {
            prefs(ctx).edit().putString(KEY_PASS,
                    pass == null ? "" : pass).commit();
        } catch (Throwable ignored) {
        }
        lastCfgFetchAt = 0;
    }

    public static boolean dataViaPrimary(Context ctx) {
        try {
            // v1151: 安全区「副设备数据走主设备」
            // 门（预览定稿）。v1153: 只读安全开关。
            // v1155: wei 改定——LanSync 页的拨动开
            // 关行整行摘除，启停直接跟安全开关：安
            // 全关（开放）+ 本机是从设备 = 委托启
            // 用；安全开（防护）= 委托整件停（天
            // 气/AI 委托同经此口），副设备走自己
            // 的通道。lanDataViaPrimary 键退役。
            if (secBlocked(ctx, "secDataVia")) {
                return false;
            }
            return isReader(ctx);
        } catch (Throwable t) {
            return false;
        }
    }

    /** v1151: 安全区门。v1153: 逐项撤掉、只读安
     * 全开关（安全开 = 拦）。v1155: 判定收敛到
     * FeatureFlags.safetyMasterEffective（全树
     * 唯一口径：已落盘读落盘、未落盘按九项承接
     * 推导）——此前这里只读裸 prefs、无承接推
     * 导，升级后 MainActivity 物化落盘前与 NS
     * 侧 FeatureFlags 的内存态承接值分叉（那正
     * 是 v1153 真机「横幅开放、功能行/委托却按
     * 锁死走」的一半病灶）。读不到按不拦的
     * fail-open 只留给真异常路径。itemKey 仅作
     * 调用点标注、不参与判定。 */
    private static boolean secBlocked(Context ctx,
            String itemKey) {
        try {
            SharedPreferences f = ctx
                    .getSharedPreferences(
                            "flymebobo_features",
                            Context.MODE_PRIVATE);
            return FeatureFlags
                    .safetyMasterEffective(f);
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isServing() {
        return Boolean.TRUE.equals(SERVING.get());
    }

    private static void beginServing() {
        SERVING.set(Boolean.TRUE);
    }

    private static void endServing() {
        SERVING.remove();
    }

    // ---------------- 启停（LanSync 挂钩） ----------------

    public static void attach(Context ctx) {
        appCtx = ctx.getApplicationContext();
        LanSync.extHandler = EXT;
        if (!watcherOn) {
            watcherOn = true;
            Thread t = new Thread(new Runnable() {
                @Override
                public void run() {
                    watchLoop();
                }
            }, "cfgshare-watch");
            t.setDaemon(true);
            t.start();
        }
        if (isReader(ctx)) {
            refreshCfgAsync(ctx, false);
        }
        syncViaMirror(ctx, "attach");
    }

    /** v1156: 把「数据走主设备」的启用态（从设
     *  备＋安全关，dataViaPrimary 的值）经
     *  SettingsStore 镜像递给 SystemUI 的 Voice-
     *  Announcer（它凭 FeatureFlags.ttsViaPrimary
     *  决定播报先走委托腿）。链路在不在由接单侧
     *  实时判，镜像只递启用态。 */
    private static void syncViaMirror(Context ctx,
            String src) {
        try {
            boolean via = dataViaPrimary(ctx);
            Boolean last = viaMirrorLast;
            if (last != null
                    && last.booleanValue() == via) {
                return;
            }
            viaMirrorLast = via;
            SettingsStore.syncCfgShareMirror(ctx, via,
                    src);
        } catch (Throwable ignored) {
        }
    }

    public static void detach() {
        watcherOn = false;
        viaMirrorLast = null;
        if (routePrimary) {
            routePrimary = false;
            FileLog.i("WxData route=self why=link-down");
            FileLog.i("AiGen route=self why=link-down");
        }
    }

    /** 链路看守：3 秒一轮，只认「与主设备的连接
     * 在/不在」这个事件本身——断开即翻 route 并
     * 打回执（不等下一次请求失败），恢复即切回
     * 并顺手刷新共享配置。 */
    private static void watchLoop() {
        while (watcherOn) {
            try {
                Thread.sleep(3000);
            } catch (Throwable ignored) {
            }
            if (!watcherOn) {
                return;
            }
            try {
                Context ctx = appCtx;
                if (ctx != null) {
                    // v1156: 委托启用态变化（选主设
                    // 备/安全开关拨动）3 秒内同步进
                    // 镜像，VoiceAnnouncer 跟得上。
                    syncViaMirror(ctx, "watch");
                }
                if (ctx == null || !LanSync.isRunning()) {
                    if (routePrimary) {
                        routePrimary = false;
                        FileLog.i("WxData route=self "
                                + "why=link-down");
                        FileLog.i("AiGen route=self "
                                + "why=link-down");
                    }
                    continue;
                }
                if (!isReader(ctx)) {
                    routePrimary = false;
                    continue;
                }
                String prim = primaryDev(ctx);
                boolean linked = LanSync.isLinked(prim);
                if (linked && !routePrimary) {
                    routePrimary = true;
                    FileLog.i("WxData route=primary "
                            + "why=link-up");
                    FileLog.i("AiGen route=primary "
                            + "why=link-up");
                    refreshCfgAsync(ctx, false);
                } else if (!linked && routePrimary) {
                    routePrimary = false;
                    FileLog.i("WxData route=self "
                            + "why=link-down");
                    FileLog.i("AiGen route=self "
                            + "why=link-down");
                    FileLog.i("CfgShare role=reader "
                            + "primary=" + prim
                            + " read=cache");
                }
                if (routePrimary
                        && System.currentTimeMillis()
                                - lastCfgFetchAt
                                > CFG_REFRESH_MS) {
                    refreshCfgAsync(ctx, false);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    // ---------------- 加密与凭证 ----------------

    private static byte[] passKey(Context ctx) {
        try {
            String pass = passphrase(ctx);
            if (pass.isEmpty()) {
                return null;
            }
            MessageDigest md = MessageDigest
                    .getInstance("SHA-256");
            return md.digest(("fb-cfgshare-v1|" + pass)
                    .getBytes("UTF-8"));
        } catch (Throwable t) {
            return null;
        }
    }

    private static JSONObject encPayload(byte[] key,
            JSONObject plain) {
        try {
            byte[] iv = new byte[12];
            new SecureRandom().nextBytes(iv);
            Cipher c = Cipher.getInstance(
                    "AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE,
                    new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(128, iv));
            byte[] ct = c.doFinal(plain.toString()
                    .getBytes("UTF-8"));
            JSONObject o = new JSONObject();
            o.put("iv", Base64.encodeToString(iv,
                    Base64.NO_WRAP));
            o.put("data", Base64.encodeToString(ct,
                    Base64.NO_WRAP));
            return o;
        } catch (Throwable t) {
            return null;
        }
    }

    private static JSONObject decPayload(byte[] key,
            JSONObject enc) {
        try {
            if (enc == null) {
                return null;
            }
            byte[] iv = Base64.decode(
                    enc.getString("iv"), Base64.NO_WRAP);
            byte[] ct = Base64.decode(
                    enc.getString("data"), Base64.NO_WRAP);
            Cipher c = Cipher.getInstance(
                    "AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE,
                    new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(128, iv));
            return new JSONObject(new String(
                    c.doFinal(ct), "UTF-8"));
        } catch (Throwable t) {
            return null;
        }
    }

    private static String proof(byte[] key, String kind,
            String from, long ts) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            byte[] out = mac.doFinal((kind + "|" + from
                    + "|" + ts).getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : out) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    private static boolean proofOk(byte[] key,
            JSONObject o, String kind) {
        try {
            String from = o.optString("from", "");
            long ts = o.optLong("ts", 0);
            if (from.isEmpty() || ts <= 0
                    || Math.abs(System
                            .currentTimeMillis() - ts)
                            > PROOF_WINDOW_MS) {
                return false;
            }
            String expect = proof(key, kind, from, ts);
            return !expect.isEmpty() && expect.equals(
                    o.optString("proof", ""));
        } catch (Throwable t) {
            return false;
        }
    }

    // ---------------- 请求骨架（从设备侧） ----------------

    /** 向主设备发一条请求并等回执（解密后的明文
     * JSONObject）；被拒回 null 且 pending.denied
     * 置位（调用方据此打 denied 回执）。 */
    private static JSONObject request(Context ctx,
            String kind, JSONObject plain,
            long timeoutMs, boolean[] deniedOut) {
        String prim = primaryDev(ctx);
        byte[] key = passKey(ctx);
        if (prim.isEmpty() || key == null
                || !LanSync.isLinked(prim)) {
            return null;
        }
        String id = LanSync.myDevId(ctx) + ":"
                + System.nanoTime();
        Pending p = new Pending();
        PENDING.put(id, p);
        try {
            JSONObject msg = new JSONObject();
            msg.put("cfgShare", 1);
            msg.put("kind", kind);
            msg.put("id", id);
            msg.put("from", LanSync.myDevId(ctx));
            long ts = System.currentTimeMillis();
            msg.put("ts", ts);
            msg.put("proof", proof(key, kind,
                    LanSync.myDevId(ctx), ts));
            if (plain != null) {
                JSONObject enc = encPayload(key, plain);
                if (enc == null) {
                    return null;
                }
                msg.put("enc", enc);
            }
            if (!LanSync.sendToPeer(prim, msg)) {
                return null;
            }
            p.latch.await(timeoutMs,
                    TimeUnit.MILLISECONDS);
            if (deniedOut != null) {
                deniedOut[0] = p.denied;
            }
            return p.plain;
        } catch (Throwable t) {
            return null;
        } finally {
            PENDING.remove(id);
        }
    }

    // ---------------- 服务端（主设备侧） ----------------

    private static final LanSync.ExtHandler EXT =
            new LanSync.ExtHandler() {
                @Override
                public void onLine(String fromDev,
                        JSONObject o,
                        LanSync.ExtSend send) {
                    handleExt(fromDev, o, send);
                }
            };

    private static void handleExt(final String fromDev,
            final JSONObject o,
            final LanSync.ExtSend send) {
        final Context ctx = appCtx;
        if (ctx == null) {
            return;
        }
        final String kind = o.optString("kind", "");
        final String id = o.optString("id", "");
        if (id.isEmpty()) {
            return;
        }
        if ("cfgResp".equals(kind)
                || "svcResp".equals(kind)) {
            Pending p = PENDING.get(id);
            if (p != null) {
                byte[] key = passKey(ctx);
                p.plain = key == null ? null
                        : decPayload(key,
                                o.optJSONObject("enc"));
                p.latch.countDown();
            }
            return;
        }
        if ("cfgDeny".equals(kind)
                || "svcDeny".equals(kind)) {
            Pending p = PENDING.get(id);
            if (p != null) {
                p.denied = true;
                p.latch.countDown();
            }
            return;
        }
        if (!"cfgReq".equals(kind)
                && !"svcReq".equals(kind)) {
            return;
        }
        // 请求只认主设备角色作答；凭证不过直接拒。
        byte[] key = passKey(ctx);
        if (!isPrimary(ctx) || key == null
                || !proofOk(key, o, kind)
                || !fromDev.equals(
                        o.optString("from", ""))) {
            JSONObject deny = new JSONObject();
            try {
                deny.put("cfgShare", 1);
                deny.put("kind", "cfgReq".equals(kind)
                        ? "cfgDeny" : "svcDeny");
                deny.put("id", id);
                deny.put("why", "auth");
            } catch (Throwable ignored) {
            }
            send.send(deny);
            FileLog.i("CfgShare role=primary read=denied"
                    + " why=auth from=" + fromDev
                    + " kind=" + kind);
            return;
        }
        final JSONObject plainIn = "svcReq".equals(kind)
                ? decPayload(key, o.optJSONObject("enc"))
                : null;
        if ("svcReq".equals(kind) && plainIn == null) {
            JSONObject deny = new JSONObject();
            try {
                deny.put("cfgShare", 1);
                deny.put("kind", "svcDeny");
                deny.put("id", id);
                deny.put("why", "auth");
            } catch (Throwable ignored) {
            }
            send.send(deny);
            FileLog.i("CfgShare role=primary read=denied"
                    + " why=auth from=" + fromDev
                    + " kind=svcReq");
            return;
        }
        // 慢活（HTTP/AI）挪到工作线程，别堵连接读线。
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                serve(ctx, kind, id, fromDev, plainIn,
                        send);
            }
        }, "cfgshare-serve");
        t.setDaemon(true);
        t.start();
    }

    private static void serve(Context ctx, String kind,
            String id, String fromDev, JSONObject in,
            LanSync.ExtSend send) {
        byte[] key = passKey(ctx);
        if (key == null) {
            return;
        }
        beginServing();
        try {
            JSONObject out = new JSONObject();
            if ("cfgReq".equals(kind)) {
                out.put("flavor", MorningReceiver
                        .wxFlavor(ctx));
                // v1151: 安全区「配置共享（含钥匙过
                // 局域网）」门（主设备侧）。v1153:
                // 只读安全开关——安全开时，共享包只
                // 带配置口径（flavor），两把钥匙留
                // 空不出本机。
                boolean keysBlocked = secBlocked(ctx,
                        "secCfgKeys");
                out.put("caiyunKey", keysBlocked
                        ? "" : MorningReceiver
                                .caiyunKey(ctx));
                out.put("amapKey", keysBlocked
                        ? "" : MorningReceiver
                                .amapKey(ctx));
                out.put("at",
                        System.currentTimeMillis());
                JSONObject enc = encPayload(key, out);
                if (enc == null) {
                    return;
                }
                JSONObject resp = new JSONObject();
                resp.put("cfgShare", 1);
                resp.put("kind", "cfgResp");
                resp.put("id", id);
                resp.put("enc", enc);
                send.send(resp);
                FileLog.i("CfgShare role=primary "
                        + "primary="
                        + LanSync.myDevId(ctx)
                        + " read=ok for=" + fromDev);
                return;
            }
            // svcReq
            String svc = in.optString("svc", "");
            out.put("svc", svc);
            boolean ok = false;
            if ("wx".equals(svc)) {
                JSONObject prod = MorningReceiver
                        .serveWxProduct(ctx,
                                in.optDouble("lat", 0),
                                in.optDouble("lon", 0));
                if (prod != null) {
                    out.put("prod", prod);
                    ok = true;
                }
            } else if ("hourly".equals(svc)) {
                SevereWx.Loc loc = new SevereWx.Loc();
                loc.lat = in.optDouble("lat", 0);
                loc.lon = in.optDouble("lon", 0);
                loc.src = "primary";
                loc.name = in.optString("name", "");
                List<SevereWx.Hour> hs = SevereWx
                        .fetchHourly(ctx, loc);
                if (hs != null && !hs.isEmpty()) {
                    out.put("text", hoursText(hs));
                    out.put("at",
                            System.currentTimeMillis());
                    ok = true;
                }
            } else if ("ai".equals(svc)) {
                AiServer srv = aiServer;
                if (srv != null) {
                    AiResult r;
                    if ("aicy".equals(in.optString(
                            "aiKind", ""))) {
                        r = srv.serveAicy(
                                in.optString("sys", ""),
                                in.optString("user", ""));
                    } else {
                        r = srv.serveChat(
                                in.optString("user", ""));
                    }
                    if (r != null && r.text != null) {
                        out.put("text", r.text);
                        out.put("prov", r.prov);
                        ok = true;
                    }
                }
            } else if ("tts".equals(svc)) {
                // v1156: 语音合成委托——本机（主设
                // 备）用自己的腿合成：借道抓取优先、
                // 自带 Key 腿兜底（与本机 deliver
                // 的腿序一致；系统 TTS 腿只出声不
                // 出文件、不在服务面）。PCM 超回传
                // 上限如实回 too-big，副设备回落本
                // 机腿，绝不硬塞大包拖住播报。
                long st = System.currentTimeMillis();
                String text = in.optString("text",
                        "");
                byte[] pcm = null;
                String leg = "";
                String failWhy = "";
                if (text.isEmpty()) {
                    failWhy = "empty-text";
                } else {
                    PrimaryTts.CaptureResult cap =
                            PrimaryTts.captureBorrow(
                                    ctx, text);
                    if (cap.ok && cap.path != null
                            && !cap.path.isEmpty()) {
                        pcm = readFileBytes(new File(
                                cap.path));
                        new File(cap.path).delete();
                        if (pcm != null) {
                            leg = "borrow";
                        } else {
                            failWhy = "read-fail";
                        }
                    } else {
                        failWhy = "borrow-" + cap.why;
                    }
                    if (pcm == null) {
                        OwnKeyTtsBridge.SynthResult sr =
                                OwnKeyTtsBridge
                                        .synthesize(ctx,
                                                System.nanoTime(),
                                                text,
                                                FeatureFlags.voiceRate,
                                                null, false);
                        if (sr.ok && sr.file != null) {
                            pcm = readFileBytes(
                                    sr.file);
                            sr.file.delete();
                            if (pcm != null) {
                                leg = "ownkey";
                            } else {
                                failWhy = "read-fail";
                            }
                        } else {
                            failWhy = failWhy
                                    + " ownkey-"
                                    + sr.why;
                        }
                    }
                }
                long ms = System.currentTimeMillis()
                        - st;
                if (pcm != null
                        && pcm.length
                                > MAX_TTS_PCM_BYTES) {
                    FileLog.i("Tts serve fail"
                            + " why=too-big bytes="
                            + pcm.length + " ms=" + ms
                            + " for=" + fromDev);
                    out.put("why", "too-big");
                    pcm = null;
                }
                if (pcm != null) {
                    out.put("pcm", Base64
                            .encodeToString(pcm,
                                    Base64.NO_WRAP));
                    out.put("leg", leg);
                    out.put("bytes", pcm.length);
                    out.put("ms", ms);
                    ok = true;
                    FileLog.i("Tts serve src=primary"
                            + " leg=" + leg + " bytes="
                            + pcm.length + " ms=" + ms
                            + " for=" + fromDev);
                } else {
                    out.put("why", failWhy);
                    FileLog.i("Tts serve fail why="
                            + failWhy + " ms=" + ms
                            + " for=" + fromDev);
                }
            } else if ("callerid".equals(svc)) {
                // v1156: 黄页查询委托——主设备跑同
                // 一份 callerIdLookup（tmini 主源 +
                // 360 兜底，只发号码本身），结果四
                // 元组原样回带。
                String[] r = NotificationService
                        .callerIdLookup(
                                in.optString("num", ""));
                if (r != null) {
                    out.put("text", r[0]);
                    out.put("tag", r[1]);
                    out.put("src", r[2]);
                    out.put("cat", r[3]);
                    ok = true;
                }
            } else if ("daily".equals(svc)) {
                // v1156: 今/明日天气（fetchDaily-
                // Pair）委托——此前这段只共钥匙、
                // 查询仍在副设备本地跑，本版补进委
                // 托面。double 以字符串原样过线
                // （NaN 哨兵不丢）。
                double[] d = MorningReceiver
                        .fetchDailyPair(ctx,
                                in.optDouble("lat", 0),
                                in.optDouble("lon", 0));
                if (d != null) {
                    JSONArray va = new JSONArray();
                    for (double v : d) {
                        va.put(Double.toString(v));
                    }
                    out.put("vals", va);
                    ok = true;
                }
            } else if ("poi".equals(svc)) {
                // v1156: 高德周边 POI 委托——主设
                // 备跑同一份 poiAround（缓存落专属
                // prefs、不污染主设备自己的 POI
                // 缓存）。
                String[] r = MorningReceiver
                        .poiAround(ctx, ctx
                                .getSharedPreferences(
                                        "cfgshare_poi", 0),
                                in.optString("slot",
                                        ""),
                                new double[]{
                                        in.optDouble(
                                                "lat", 0),
                                        in.optDouble(
                                                "lon", 0)},
                                in.optString("types",
                                        ""));
                if (r != null) {
                    out.put("text", r[0]);
                    out.put("stat", r[1]);
                    ok = true;
                }
            } else if ("drive".equals(svc)) {
                // v1156: 通勤路况（高德驾车）委托
                // ——主设备用自己的 Key 跑同一份
                // queryAmapDrive，响应原文回带、
                // 副设备按原口径解析。
                String body = MorningReceiver
                        .queryAmapDrive(
                                MorningReceiver
                                        .amapKey(ctx),
                                new double[]{
                                        in.optDouble(
                                                "flat", 0),
                                        in.optDouble(
                                                "flon", 0)},
                                new double[]{
                                        in.optDouble(
                                                "tlat", 0),
                                        in.optDouble(
                                                "tlon", 0)});
                if (body != null) {
                    out.put("body", body);
                    ok = true;
                }
            } else if ("drivegcj".equals(svc)) {
                // v1156: GCJ 口径驾车（行程/赶场场
                // 景）委托——主设备跑同一份 query-
                // AmapDriveGcj，解析后的 durMin/
                // distM 回带。
                org.json.JSONObject r =
                        MorningReceiver
                                .queryAmapDriveGcj(
                                        MorningReceiver
                                                .amapKey(ctx),
                                        new double[]{
                                                in.optDouble(
                                                        "flat", 0),
                                                in.optDouble(
                                                        "flon", 0)},
                                        new double[]{
                                                in.optDouble(
                                                        "tlat", 0),
                                                in.optDouble(
                                                        "tlon", 0)});
                if (r != null) {
                    out.put("durMin",
                            r.optInt("durMin", 0));
                    out.put("distM",
                            r.optInt("distM", 0));
                    ok = true;
                }
            } else if ("geocode".equals(svc)) {
                // v1156: 地址→坐标（车站等场景锚
                // 点）委托——主设备跑同一份 geo-
                // codeCached（缓存落专属 prefs）。
                double[] r = MorningReceiver
                        .geocodeCached(ctx, ctx
                                .getSharedPreferences(
                                        "cfgshare_geo", 0),
                                in.optString("addr",
                                        ""));
                if (r != null) {
                    out.put("lat", r[0]);
                    out.put("lon", r[1]);
                    ok = true;
                }
            } else if ("search".equals(svc)) {
                // v1156: 心语联网搜索（Bing）委托
                // ——主设备跑同一份 bingSearch-
                // Titles，标题+摘要回带。
                try {
                    java.util.List<String[]> rs =
                            NotificationService
                                    .bingSearchTitles(ctx,
                                            in.optString(
                                                    "q", ""),
                                            in.optInt(
                                                    "max", 3));
                    if (rs != null) {
                        JSONArray items =
                                new JSONArray();
                        for (String[] e : rs) {
                            JSONObject it2 =
                                    new JSONObject();
                            it2.put("t", e[0]);
                            it2.put("s", e.length > 1
                                    ? e[1] : "");
                            items.put(it2);
                        }
                        out.put("items", items);
                        ok = true;
                    }
                } catch (Throwable ignored) {
                }
            }
            out.put("ok", ok);
            JSONObject enc = encPayload(key, out);
            if (enc == null) {
                return;
            }
            JSONObject resp = new JSONObject();
            resp.put("cfgShare", 1);
            resp.put("kind", "svcResp");
            resp.put("id", id);
            resp.put("enc", enc);
            send.send(resp);
        } catch (Throwable t) {
            FileLog.i("CfgShare serve fail kind=" + kind
                    + " " + t.getClass().getSimpleName());
        } finally {
            endServing();
        }
    }

    private static String hoursText(
            List<SevereWx.Hour> hs) {
        StringBuilder sb = new StringBuilder();
        for (SevereWx.Hour h : hs) {
            if (sb.length() > 0) {
                sb.append("\n");
            }
            sb.append(h.t).append(",").append(h.code)
                    .append(",").append(h.precip)
                    .append(",").append(h.gust)
                    .append(",").append(h.temp);
        }
        return sb.toString();
    }

    // ---------------- 共享配置（从设备读口） ----------------

    private static File cfgFile(Context ctx) {
        File dir = new File(ctx.getFilesDir(),
                "cfgshare");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return new File(dir, "shared.json");
    }

    private static JSONObject readCfgCache(Context ctx) {
        try {
            File f = cfgFile(ctx);
            if (!f.exists()) {
                return null;
            }
            byte[] buf = new byte[(int) f.length()];
            FileInputStream in = new FileInputStream(f);
            int off = 0;
            while (off < buf.length) {
                int n = in.read(buf, off,
                        buf.length - off);
                if (n < 0) {
                    break;
                }
                off += n;
            }
            in.close();
            return new JSONObject(new String(buf, 0,
                    off, "UTF-8"));
        } catch (Throwable t) {
            return null;
        }
    }

    private static void writeCfgCache(Context ctx,
            JSONObject plain) {
        try {
            JSONObject st = new JSONObject();
            st.put("flavor",
                    plain.optString("flavor", ""));
            // Key 字段经 AiKey 加密落盘，与应用内
            // Key 同级；明文只在内存里过手。
            st.put("caiyunKey", AiKey.encrypt(
                    plain.optString("caiyunKey", "")));
            st.put("amapKey", AiKey.encrypt(
                    plain.optString("amapKey", "")));
            st.put("at", plain.optLong("at",
                    System.currentTimeMillis()));
            File f = cfgFile(ctx);
            File tmp = new File(f.getParent(),
                    "shared.json.tmp");
            FileOutputStream out =
                    new FileOutputStream(tmp);
            out.write(st.toString().getBytes("UTF-8"));
            out.close();
            tmp.renameTo(f);
        } catch (Throwable ignored) {
        }
    }

    private static void refreshCfgAsync(
            final Context ctx, boolean force) {
        if (ctx == null || !isReader(ctx)
                || cfgFetchBusy) {
            return;
        }
        if (!force && !routePrimary) {
            return;
        }
        cfgFetchBusy = true;
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    fetchSharedCfg(ctx);
                } finally {
                    cfgFetchBusy = false;
                }
            }
        }, "cfgshare-cfgfetch");
        t.setDaemon(true);
        t.start();
    }

    /** 向主设备读共享配置并落缓存。回执
     * read=ok / read=denied。读不到且已有缓存时
     * 静默用缓存（watcher 已打 read=cache）。 */
    public static boolean fetchSharedCfg(Context ctx) {
        if (!isReader(ctx)) {
            return false;
        }
        if (!hasPassphrase(ctx)) {
            FileLog.i("CfgShare role=reader primary="
                    + primaryDev(ctx)
                    + " read=denied why=no-pass");
            return false;
        }
        boolean[] denied = new boolean[1];
        JSONObject plain = request(ctx, "cfgReq", null,
                CFG_REQ_TIMEOUT_MS, denied);
        lastCfgFetchAt = System.currentTimeMillis();
        if (plain != null) {
            writeCfgCache(ctx, plain);
            FileLog.i("CfgShare role=reader primary="
                    + primaryDev(ctx) + " read=ok");
            return true;
        }
        if (denied[0]) {
            FileLog.i("CfgShare role=reader primary="
                    + primaryDev(ctx)
                    + " read=denied why=auth");
        }
        return false;
    }

    private static String sharedField(Context ctx,
            String field, boolean isKey) {
        if (!isReader(ctx)) {
            return null;
        }
        JSONObject c = readCfgCache(ctx);
        if (c == null) {
            // 还没读到过：链路在就顺手补读一次
            // （本方法多在后台线程被调）。
            if (routePrimary) {
                fetchSharedCfg(ctx);
                c = readCfgCache(ctx);
            }
            if (c == null) {
                return null;
            }
        }
        String v = c.optString(field, "");
        if (isKey) {
            String dec = AiKey.decrypt(v);
            v = dec == null ? "" : dec.trim();
        }
        return v.isEmpty() ? null : v;
    }

    /** 主设备共享来的彩云 Key（从设备生效；无共
     * 享值回 null，调用方落回本机口径）。
     * v1151: 副设备侧同归「配置共享（含钥匙过局
     * 域网）」门。v1153: 只读安全开关——安全开
     * 时，缓存里的共享钥匙不采用、回本机口径。 */
    public static String sharedCaiyunKey(Context ctx) {
        if (secBlocked(ctx, "secCfgKeys")) {
            return null;
        }
        return sharedField(ctx, "caiyunKey", true);
    }

    public static String sharedAmapKey(Context ctx) {
        if (secBlocked(ctx, "secCfgKeys")) {
            return null;
        }
        return sharedField(ctx, "amapKey", true);
    }

    public static String sharedFlavor(Context ctx) {
        return sharedField(ctx, "flavor", false);
    }

    // ---------------- 天气成品（数据走主设备） ----------------

    private static File prodFile(Context ctx,
            String name) {
        File dir = new File(ctx.getFilesDir(),
                "cfgshare");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return new File(dir, name);
    }

    private static byte[] readFileBytes(File f) {
        try {
            if (f == null || !f.exists()
                    || f.length() == 0
                    || f.length()
                            > MAX_TTS_PCM_BYTES * 2L) {
                return null;
            }
            byte[] buf = new byte[(int) f.length()];
            FileInputStream in = new FileInputStream(f);
            int off = 0;
            while (off < buf.length) {
                int n = in.read(buf, off,
                        buf.length - off);
                if (n < 0) {
                    break;
                }
                off += n;
            }
            in.close();
            return off == buf.length ? buf : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static JSONObject readJsonFile(File f) {
        try {
            if (!f.exists()) {
                return null;
            }
            byte[] buf = new byte[(int) f.length()];
            FileInputStream in = new FileInputStream(f);
            int off = 0;
            while (off < buf.length) {
                int n = in.read(buf, off,
                        buf.length - off);
                if (n < 0) {
                    break;
                }
                off += n;
            }
            in.close();
            return new JSONObject(new String(buf, 0,
                    off, "UTF-8"));
        } catch (Throwable t) {
            return null;
        }
    }

    private static void writeJsonFile(File f,
            JSONObject o) {
        try {
            File tmp = new File(f.getParent(),
                    f.getName() + ".tmp");
            FileOutputStream out =
                    new FileOutputStream(tmp);
            out.write(o.toString().getBytes("UTF-8"));
            out.close();
            tmp.renameTo(f);
        } catch (Throwable ignored) {
        }
    }

    private static String locKey(double lat,
            double lon) {
        return String.format(java.util.Locale.US,
                "%.2f,%.2f", lat, lon);
    }

    private static WxProduct productFromJson(
            JSONObject p, String src) {
        try {
            JSONArray a = p.getJSONArray("arr");
            String[] arr = new String[a.length()];
            for (int i = 0; i < a.length(); i++) {
                arr[i] = a.optString(i, "");
            }
            WxProduct w = new WxProduct();
            w.arr = arr;
            w.sunrise = p.optInt("sr", -1);
            w.sunset = p.optInt("ss", -1);
            w.minutely = p.optString("minutely", "");
            w.alert = p.optString("alert", "");
            w.src = src;
            return w;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 数据走主设备：主天气成品。链路在且新鲜问
     * 主设备（src=primary）；主设备不可达先吃成
     * 品缓存（src=primary-cache）；缓存过期/没有
     * 回 null 由调用方走本机通道（src=self 的回
     * 执在这里打）。模式关/非从设备恒回 null。 */
    public static WxProduct fetchWx(Context ctx,
            double lat, double lon) {
        if (!dataViaPrimary(ctx) || isServing()) {
            return null;
        }
        String key = locKey(lat, lon);
        JSONObject cache = readJsonFile(
                prodFile(ctx, "wxprod.json"));
        JSONObject cached = cache == null ? null
                : cache.optJSONObject(key);
        long cachedAge = cached == null ? -1
                : System.currentTimeMillis()
                        - cached.optLong("at", 0);
        boolean cacheFresh = cached != null
                && cachedAge >= 0
                && cachedAge < WX_TTL_MS;
        if (routePrimary) {
            try {
                JSONObject req = new JSONObject();
                req.put("svc", "wx");
                req.put("lat", lat);
                req.put("lon", lon);
                boolean[] denied = new boolean[1];
                JSONObject resp = request(ctx,
                        "svcReq", req,
                        WX_REQ_TIMEOUT_MS, denied);
                if (resp != null && resp.optBoolean(
                        "ok", false)) {
                    JSONObject prod = resp
                            .optJSONObject("prod");
                    WxProduct w = prod == null ? null
                            : productFromJson(prod,
                                    "primary");
                    if (w != null) {
                        JSONObject st = cache == null
                                ? new JSONObject()
                                : cache;
                        JSONObject ent =
                                new JSONObject(prod,
                                        new String[]{"arr",
                                                "sr", "ss",
                                                "minutely",
                                                "alert"});
                        ent.put("at", System
                                .currentTimeMillis());
                        st.put(key, ent);
                        writeJsonFile(prodFile(ctx,
                                "wxprod.json"), st);
                        FileLog.i("WxData src=primary"
                                + " svc=main lat=" + lat
                                + " lon=" + lon);
                        return w;
                    }
                }
                if (denied[0]) {
                    FileLog.i("WxData src=self "
                            + "svc=main why=denied");
                    return null;
                }
            } catch (Throwable ignored) {
            }
        }
        if (cacheFresh) {
            WxProduct w = productFromJson(cached,
                    "primary-cache");
            if (w != null) {
                FileLog.i("WxData src=primary-cache"
                        + " svc=main lat=" + lat
                        + " lon=" + lon);
                return w;
            }
        }
        FileLog.i("WxData src=self svc=main why="
                + (cached != null ? "cache-stale"
                        : "link-down"));
        return null;
    }

    /** 数据走主设备：逐小时成品（cacheText 格式
     * 串）。口径同 fetchWx，时效沿 SevereWx 的
     * 50 分钟缓存口径。 */
    public static String fetchHourlyText(Context ctx,
            double lat, double lon) {
        if (!dataViaPrimary(ctx) || isServing()) {
            return null;
        }
        String key = locKey(lat, lon);
        JSONObject cache = readJsonFile(
                prodFile(ctx, "hourly.json"));
        JSONObject cached = cache == null ? null
                : cache.optJSONObject(key);
        long cachedAge = cached == null ? -1
                : System.currentTimeMillis()
                        - cached.optLong("at", 0);
        boolean cacheFresh = cached != null
                && cachedAge >= 0
                && cachedAge < HOURLY_TTL_MS;
        if (routePrimary) {
            try {
                JSONObject req = new JSONObject();
                req.put("svc", "hourly");
                req.put("lat", lat);
                req.put("lon", lon);
                boolean[] denied = new boolean[1];
                JSONObject resp = request(ctx,
                        "svcReq", req,
                        WX_REQ_TIMEOUT_MS, denied);
                if (resp != null && resp.optBoolean(
                        "ok", false)) {
                    String text = resp.optString(
                            "text", "");
                    if (!text.isEmpty()) {
                        JSONObject st = cache == null
                                ? new JSONObject()
                                : cache;
                        JSONObject ent =
                                new JSONObject();
                        ent.put("text", text);
                        ent.put("at", System
                                .currentTimeMillis());
                        st.put(key, ent);
                        writeJsonFile(prodFile(ctx,
                                "hourly.json"), st);
                        FileLog.i("WxData src=primary"
                                + " svc=hourly lat="
                                + lat + " lon=" + lon);
                        return text;
                    }
                }
                if (denied[0]) {
                    FileLog.i("WxData src=self "
                            + "svc=hourly why=denied");
                    return null;
                }
            } catch (Throwable ignored) {
            }
        }
        if (cacheFresh) {
            String text = cached.optString("text", "");
            if (!text.isEmpty()) {
                FileLog.i("WxData src=primary-cache"
                        + " svc=hourly lat=" + lat
                        + " lon=" + lon);
                return text;
            }
        }
        FileLog.i("WxData src=self svc=hourly why="
                + (cached != null ? "cache-stale"
                        : "link-down"));
        return null;
    }

    // ---------------- AI 生成（数据走主设备） ----------------

    private static String aiCacheKey(String kind,
            String sys, String user) {
        try {
            MessageDigest md = MessageDigest
                    .getInstance("SHA-256");
            byte[] out = md.digest((kind + "|"
                    + (sys == null ? "" : sys) + "|"
                    + (user == null ? "" : user))
                            .getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : out) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    /** 数据走主设备：AI 生成委托。kind = chat
     * （aiChatOnce 收口）/ aicy（aicyAsk 收口）。
     * 链路在 → 主设备用自己的通道与钥匙生成
     * （src=primary）；不可达 → 同提示词成品缓存
     * （src=cache）；都没有回 null，调用方走本机
     * 通道自生成（src=self 回执在这里打）。 */
    public static AiResult aiViaPrimary(Context ctx,
            String kind, String sys, String user) {
        if (!dataViaPrimary(ctx) || isServing()) {
            return null;
        }
        String ck = aiCacheKey(kind, sys, user);
        if (routePrimary) {
            try {
                JSONObject req = new JSONObject();
                req.put("svc", "ai");
                req.put("aiKind", kind);
                req.put("sys", sys == null ? "" : sys);
                req.put("user", user == null
                        ? "" : user);
                boolean[] denied = new boolean[1];
                JSONObject resp = request(ctx,
                        "svcReq", req,
                        AI_REQ_TIMEOUT_MS, denied);
                if (resp != null && resp.optBoolean(
                        "ok", false)) {
                    String text = resp.optString(
                            "text", null);
                    if (text != null) {
                        AiResult r = new AiResult(text,
                                resp.optString("prov",
                                        ""));
                        if (ck != null) {
                            synchronized (AI_CACHE) {
                                AI_CACHE.put(ck,
                                        new Object[]{text,
                                                r.prov,
                                                System
                                                    .currentTimeMillis()});
                            }
                        }
                        FileLog.i("AiGen src=primary"
                                + " kind=" + kind);
                        return r;
                    }
                }
                if (denied[0]) {
                    FileLog.i("AiGen src=self kind="
                            + kind + " why=denied");
                    return null;
                }
                FileLog.i("AiGen src=self kind=" + kind
                        + " why=primary-fail");
            } catch (Throwable ignored) {
            }
        }
        if (ck != null) {
            synchronized (AI_CACHE) {
                Object[] e = AI_CACHE.get(ck);
                if (e != null && System
                        .currentTimeMillis()
                        - (Long) e[2]
                        < AI_CACHE_TTL_MS) {
                    FileLog.i("AiGen src=cache kind="
                            + kind);
                    return new AiResult((String) e[0],
                            (String) e[1]);
                }
            }
        }
        FileLog.i("AiGen src=self kind=" + kind
                + " why=link-down");
        return null;
    }

    // ---------------- v1156: 委托面补齐 ----------------
    // 「走全」审计后补进的服务：语音合成、黄页查
    // 询、今/明日天气、高德 POI、驾车路况（WGS
    // 与 GCJ 两口径）、地址解析、联网搜索。共同
    // 口径：dataViaPrimary 关/主设备不在 → 直接
    // 回 null，调用方走本机原链（回执 src=self 由
    // 各调用方原口径打）；委托成功 → 成品回带，
    // 调用方打 src=primary。

    /** 语音合成委托：主设备合成 PCM 回传。字节
     *  数与往返耗时如实记账；超限/超时/被拒回
     *  null，调用方（PrimaryTts）据此回落本机
     *  腿，不许拖住播报。 */
    public static TtsProduct ttsViaPrimary(
            Context ctx, String text) {
        if (!dataViaPrimary(ctx) || isServing()
                || text == null || text.isEmpty()) {
            return null;
        }
        if (!routePrimary) {
            FileLog.i("Tts src=self why=link-down");
            return null;
        }
        long t0 = System.currentTimeMillis();
        try {
            JSONObject req = new JSONObject();
            req.put("svc", "tts");
            req.put("text", text);
            boolean[] denied = new boolean[1];
            JSONObject resp = request(ctx, "svcReq",
                    req, TTS_REQ_TIMEOUT_MS, denied);
            long ms = System.currentTimeMillis() - t0;
            if (resp != null && resp.optBoolean("ok",
                    false)) {
                String b64 = resp.optString("pcm",
                        "");
                if (!b64.isEmpty()) {
                    byte[] pcm = Base64.decode(b64,
                            Base64.NO_WRAP);
                    if (pcm.length > 0
                            && pcm.length
                                    <= MAX_TTS_PCM_BYTES) {
                        TtsProduct p = new TtsProduct();
                        p.pcm = pcm;
                        p.leg = resp.optString("leg",
                                "");
                        p.ms = ms;
                        FileLog.i("Tts src=primary"
                                + " leg=" + p.leg
                                + " bytes=" + pcm.length
                                + " ms=" + ms);
                        return p;
                    }
                    FileLog.i("Tts src=self"
                            + " why=bad-pcm bytes="
                            + pcm.length + " ms=" + ms);
                    return null;
                }
            }
            FileLog.i("Tts src=self why="
                    + (denied[0] ? "denied"
                            : resp == null ? "no-resp"
                                    : "primary-"
                                            + resp.optString(
                                                    "why",
                                                    "fail"))
                    + " ms=" + ms);
            return null;
        } catch (Throwable t) {
            FileLog.i("Tts src=self why=exception "
                    + t.getClass().getSimpleName());
            return null;
        }
    }

    /** 黄页查询委托：主设备跑同一份查询，结果
     *  {主体, 标记, source, 类别} 原样回带；不
     *  成回 null，调用方走本机查询（响铃期预算
     *  紧，超时只给 5 秒）。 */
    public static String[] callerIdViaPrimary(
            Context ctx, String num) {
        if (!dataViaPrimary(ctx) || isServing()
                || num == null || num.isEmpty()
                || !routePrimary) {
            return null;
        }
        try {
            JSONObject req = new JSONObject();
            req.put("svc", "callerid");
            req.put("num", num);
            boolean[] denied = new boolean[1];
            JSONObject resp = request(ctx, "svcReq",
                    req, CALLERID_REQ_TIMEOUT_MS,
                    denied);
            if (resp != null && resp.optBoolean("ok",
                    false)) {
                FileLog.i("CallerId src=primary num="
                        + "***" + num.substring(
                                Math.max(0,
                                        num.length()
                                                - 4)));
                return new String[]{
                        resp.optString("text", ""),
                        resp.optString("tag", ""),
                        resp.optString("src", ""),
                        resp.optString("cat", "")};
            }
            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 今/明日天气委托（fetchDailyPair 的委托
     *  面）：7 元 double 原样回带（字符串过线、
     *  NaN 哨兵不丢）。 */
    public static double[] dailyViaPrimary(
            Context ctx, double lat, double lon) {
        if (!dataViaPrimary(ctx) || isServing()
                || !routePrimary) {
            return null;
        }
        try {
            JSONObject req = new JSONObject();
            req.put("svc", "daily");
            req.put("lat", lat);
            req.put("lon", lon);
            boolean[] denied = new boolean[1];
            JSONObject resp = request(ctx, "svcReq",
                    req, WX_REQ_TIMEOUT_MS, denied);
            if (resp != null && resp.optBoolean("ok",
                    false)) {
                JSONArray va = resp.optJSONArray(
                        "vals");
                if (va != null && va.length() == 7) {
                    double[] out = new double[7];
                    for (int i = 0; i < 7; i++) {
                        out[i] = Double.parseDouble(
                                va.optString(i, "NaN"));
                    }
                    FileLog.i("WxData src=primary"
                            + " svc=daily lat=" + lat
                            + " lon=" + lon);
                    return out;
                }
            }
            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 高德周边 POI 委托：{文案, 状态} 回带。 */
    public static String[] poiViaPrimary(Context ctx,
            String slot, double lat, double lon,
            String types) {
        if (!dataViaPrimary(ctx) || isServing()
                || !routePrimary) {
            return null;
        }
        try {
            JSONObject req = new JSONObject();
            req.put("svc", "poi");
            req.put("slot", slot == null ? "" : slot);
            req.put("lat", lat);
            req.put("lon", lon);
            req.put("types", types == null
                    ? "" : types);
            boolean[] denied = new boolean[1];
            JSONObject resp = request(ctx, "svcReq",
                    req, SVC_REQ_TIMEOUT_MS, denied);
            if (resp != null && resp.optBoolean("ok",
                    false)) {
                FileLog.i("Poi src=primary slot="
                        + slot);
                return new String[]{
                        resp.optString("text", ""),
                        resp.optString("stat", "fail")};
            }
            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 驾车路况委托（WGS 口径）：高德响应原文回
     *  带，调用方按原口径解析。 */
    public static String driveViaPrimary(Context ctx,
            double[] from, double[] to) {
        if (!dataViaPrimary(ctx) || isServing()
                || from == null || to == null
                || !routePrimary) {
            return null;
        }
        try {
            JSONObject req = new JSONObject();
            req.put("svc", "drive");
            req.put("flat", from[0]);
            req.put("flon", from[1]);
            req.put("tlat", to[0]);
            req.put("tlon", to[1]);
            boolean[] denied = new boolean[1];
            JSONObject resp = request(ctx, "svcReq",
                    req, SVC_REQ_TIMEOUT_MS, denied);
            if (resp != null && resp.optBoolean("ok",
                    false)) {
                String body = resp.optString("body",
                        "");
                if (!body.isEmpty()) {
                    FileLog.i("Drive src=primary");
                    return body;
                }
            }
            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 驾车路况委托（GCJ 口径）：解析后的
     *  durMin/distM 回带（与本机 queryAmapDrive-
     *  Gcj 同形状 JSONObject）。 */
    public static org.json.JSONObject
            driveGcjViaPrimary(Context ctx,
                    double[] fromGcj, double[] toGcj) {
        if (!dataViaPrimary(ctx) || isServing()
                || fromGcj == null || toGcj == null
                || !routePrimary) {
            return null;
        }
        try {
            JSONObject req = new JSONObject();
            req.put("svc", "drivegcj");
            req.put("flat", fromGcj[0]);
            req.put("flon", fromGcj[1]);
            req.put("tlat", toGcj[0]);
            req.put("tlon", toGcj[1]);
            boolean[] denied = new boolean[1];
            JSONObject resp = request(ctx, "svcReq",
                    req, SVC_REQ_TIMEOUT_MS, denied);
            if (resp != null && resp.optBoolean("ok",
                    false)) {
                org.json.JSONObject out =
                        new org.json.JSONObject();
                out.put("durMin",
                        resp.optInt("durMin", 0));
                out.put("distM",
                        resp.optInt("distM", 0));
                FileLog.i("Drive src=primary"
                        + " gcj=1");
                return out;
            }
            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 地址→坐标委托（场景锚点解析）。 */
    public static double[] geocodeViaPrimary(
            Context ctx, String addr) {
        if (!dataViaPrimary(ctx) || isServing()
                || addr == null || addr.isEmpty()
                || !routePrimary) {
            return null;
        }
        try {
            JSONObject req = new JSONObject();
            req.put("svc", "geocode");
            req.put("addr", addr);
            boolean[] denied = new boolean[1];
            JSONObject resp = request(ctx, "svcReq",
                    req, SVC_REQ_TIMEOUT_MS, denied);
            if (resp != null && resp.optBoolean("ok",
                    false)) {
                FileLog.i("Geocode src=primary");
                return new double[]{
                        resp.optDouble("lat", 0),
                        resp.optDouble("lon", 0)};
            }
            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 联网搜索委托（Bing 标题+摘要）：心语新鲜
     *  事素材与手动识别搜索参考共用。 */
    public static java.util.List<String[]>
            searchViaPrimary(Context ctx, String q,
                    int max) {
        if (!dataViaPrimary(ctx) || isServing()
                || q == null || q.isEmpty()
                || !routePrimary) {
            return null;
        }
        try {
            JSONObject req = new JSONObject();
            req.put("svc", "search");
            req.put("q", q);
            req.put("max", max);
            boolean[] denied = new boolean[1];
            JSONObject resp = request(ctx, "svcReq",
                    req, SVC_REQ_TIMEOUT_MS, denied);
            if (resp != null && resp.optBoolean("ok",
                    false)) {
                JSONArray items = resp.optJSONArray(
                        "items");
                if (items != null) {
                    java.util.List<String[]> out =
                            new java.util.ArrayList<>();
                    for (int i = 0; i < items.length();
                            i++) {
                        JSONObject e = items
                                .optJSONObject(i);
                        if (e != null) {
                            out.add(new String[]{
                                    e.optString("t",
                                            ""),
                                    e.optString("s",
                                            "")});
                        }
                    }
                    FileLog.i("Search src=primary"
                            + " n=" + out.size());
                    return out;
                }
            }
            return null;
        } catch (Throwable t) {
            return null;
        }
    }
}
