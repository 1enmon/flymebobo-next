package com.chenan.flymebobo;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * flymebobo v1081 — 局域网面板同步引擎（wei 定版，
 * 设计 = panel-sync-preview.html）。
 *
 * 口径（2026-12-06 wei 定死）：只局域网、同网自动
 * 扫描发现、不配对不绑定、无 SSID 门槛；只同步
 * **普通通知**的到达/已读/清除/收纳四种事件，双
 * 向传播、事件账合并、最新动作胜；同步来的行只
 * 进面板（不闪不响）、标来源机型名、点它只标已
 * 读不跨设备打开；总开关默认关，关着不扫描不监
 * 听。信息卡/音乐不同步。
 *
 * 落点：本类活在 **App 进程**（宿主
 * NotificationService——通知监听本体，本地到达事
 * 件在它手里、面板动作经广播回它手里）。面板
 * （SystemUI/BubbleWindow）只经两条广播与本引擎
 * 对话：ACTION_LANSYNC_REMOTE（引擎→面板：镜像
 * 行上/下/标读）与 ACTION_LANSYNC_ACT（面板→引
 * 擎：用户在本机面板上的动作）。
 *
 * 协议（全自有、局域网直连、不出网）：
 * · 发现：UDP 广播（41917）心跳 {proto,dev,name,
 *   tcp}，4 秒一轮；12 秒没心跳判离线。
 * · 传输：TCP（41918）长连接，设备 id 小的一方
 *   主动连、大的只接受，避免双连接。连上先互发
 *   hello，再互发**状态转储**（每条通知只带最新
 *   一条事件）——离线期间攒的事件都在本地账里，
 *   重连转储即补合，不需要单独的队列通道。
 * · 事件：{v,id:"<actor>:<seq>",dev,key,act,actor,
 *   seq,ts,...}。dev/key 是通知的**出身**（哪台
 *   设备的哪条通知），actor/seq 是**动作方**与其
 *   单调序号。每条通知的当前状态 = ts 最大（同
 *   ts 比 seq）的那个事件说了算。
 * · 防环：事件只由动作方本人发出、任何节点都不
 *   转发二手事件；事件 id 全局唯一且落账去重；
 *   连线上只收 actor == 对端本人的事件，冒名/乱
 *   格式一律丢弃。从网线上收到 actor == 本机的
 *   事件恒丢（自己发出的不回灌）。
 *
 * 账本：files/lansync/state.json（条目最新状态 +
 * 已应用事件 id + 对端名录），临时文件 + rename
 * 原子落盘。条目上限 400、id 集上限 1200，超了
 * 先淘汰已清除/已收纳的旧条目。
 */
public class LanSync {

    public static final String PREFS = "flymebobo_features";
    public static final String KEY_ENABLED = "lanSync";
    public static final String KEY_DEV_ID = "lanSyncDevId";
    public static final String KEY_DIR = "lanSyncDir";

    // v1163: 同步方向限定（wei 定）——0 双向（默
    // 认，即现行行为，存量不迁移）/ 1 只发送 /
    // 2 只接收。只管通知同步事件链（post / read /
    // clear / store 四类）；配置共享的 cfgShare
    // 扩展行与委托链不经此门、结构上隔离。
    public static final int DIR_BOTH = 0;
    public static final int DIR_SEND_ONLY = 1;
    public static final int DIR_RECV_ONLY = 2;

    private static final String PROTO = "fb-lan/1";
    private static final int UDP_PORT = 41917;
    private static final int TCP_PORT = 41918;
    private static final long PEER_ONLINE_MS = 12000L;
    private static final int MAX_ENTRIES = 400;
    private static final int MAX_APPLIED = 1200;
    private static final int MAX_TEXT = 500;

    public static final int ST_ACTIVE = 0;
    public static final int ST_READ = 1;
    public static final int ST_CLEARED = 2;
    public static final int ST_STORED = 3;

    /** 一条通知在同步账上的最新状态。 */
    public static class Entry {
        public String dev;      // 出身设备 id
        public String key;      // 出身设备上的通知 key
        public String pkg;
        public String title;
        public String text;
        public long postTime;
        public int state = ST_ACTIVE;
        public long ts;         // 最新事件的墙钟
        public long seq;        // 最新事件的 actor 序号
        public String actor;    // 最新事件的动作方
        public String id;       // 最新事件 id
    }

    public static class Peer {
        public String dev;
        public String name;
        public long lastSeen;
        public String addr;
    }

    /** 远端事件落到本机后的出口（NS 实现：转广播
     * 给面板 / 撤本机通知）。回调在引擎线程上，自
     * 行切线程。 */
    public interface Sink {
        void onRemotePost(Entry e);
        void onRemoteState(Entry e);
        void onCatchUp(int n);
    }

    /** v1150: 配置共享 / 数据服务的扩展行出口
     * （CfgShare 注册）：带 "cfgShare" 标记的行不
     * 走通知事件合并，整行交给扩展处理器；回复经
     * ExtSend 回到同一条连接。 */
    public interface ExtSend {
        void send(JSONObject o);
    }

    public interface ExtHandler {
        void onLine(String fromDev, JSONObject o,
                ExtSend send);
    }

    public static volatile ExtHandler extHandler;

    /** v1307：多端同步的扩展行出口（MultiSync
     * 注册）：带 "multiSync" 标记的行整行交给
     * 本处理器；与 CfgShare 的 extHandler 并行，
     * 不共用（CfgShare 那路只放主设备、要口令，
     * 不合对等数据同步）。 */
    public static volatile ExtHandler syncExtHandler;

    private static final Object LOCK = new Object();
    private static volatile boolean running = false;
    private static Context appCtx;
    private static Sink sink;
    private static String myDev = "";
    private static String myName = "";
    private static long mySeq = 0;
    private static final LinkedHashMap<String, Entry> ENTRIES =
            new LinkedHashMap<>();
    private static final LinkedHashSet<String> APPLIED =
            new LinkedHashSet<>();
    private static final HashMap<String, Peer> PEERS =
            new HashMap<>();
    private static final ArrayList<Conn> CONNS =
            new ArrayList<>();
    private static DatagramSocket udp;
    private static ServerSocket server;
    private static volatile long lastCatchUpAt = 0;
    private static volatile int lastCatchUpCount = 0;
    private static boolean loaded = false;

    // ---------------- 本机标识 ----------------

    public static synchronized String myDevId(Context ctx) {
        if (!myDev.isEmpty()) {
            return myDev;
        }
        try {
            SharedPreferences p = ctx.getSharedPreferences(
                    PREFS, Context.MODE_PRIVATE);
            String id = p.getString(KEY_DEV_ID, null);
            if (id == null || id.isEmpty()) {
                id = UUID.randomUUID().toString();
                p.edit().putString(KEY_DEV_ID, id).commit();
            }
            myDev = id;
        } catch (Throwable t) {
            if (myDev.isEmpty()) {
                myDev = "dev-" + Build.BOARD;
            }
        }
        return myDev;
    }

    /** 来源徽标用的机型名（Build 口径：型号已含厂
     * 商名就不重复拼）。 */
    public static String deviceName() {
        if (!myName.isEmpty()) {
            return myName;
        }
        String mfr = Build.MANUFACTURER;
        String model = Build.MODEL;
        String out;
        if (model == null || model.trim().isEmpty()) {
            out = mfr == null ? "Android" : mfr;
        } else if (mfr != null && !mfr.isEmpty()
                && !model.toLowerCase()
                        .startsWith(mfr.toLowerCase())) {
            out = mfr + " " + model;
        } else {
            out = model;
        }
        myName = out;
        return out;
    }

    public static boolean isEnabled(Context ctx) {
        try {
            return ctx.getSharedPreferences(PREFS,
                    Context.MODE_PRIVATE)
                    .getBoolean(KEY_ENABLED, false);
        } catch (Throwable t) {
            return false;
        }
    }

    /** v1163: 同步方向现值（prefs 直读；缺键/坏
     * 值一律回双向，与现行行为一致）。 */
    public static int direction(Context ctx) {
        try {
            int d = ctx.getSharedPreferences(PREFS,
                    Context.MODE_PRIVATE)
                    .getInt(KEY_DIR, DIR_BOTH);
            return (d == DIR_SEND_ONLY
                    || d == DIR_RECV_ONLY)
                            ? d : DIR_BOTH;
        } catch (Throwable t) {
            return DIR_BOTH;
        }
    }

    public static void setDirection(Context ctx, int d) {
        if (d != DIR_SEND_ONLY && d != DIR_RECV_ONLY) {
            d = DIR_BOTH;
        }
        try {
            ctx.getSharedPreferences(PREFS,
                    Context.MODE_PRIVATE).edit()
                    .putInt(KEY_DIR, d).commit();
        } catch (Throwable ignored) {
        }
        FileLog.i("LanSync dir set=" + dirName(d));
    }

    public static String dirName(int d) {
        switch (d) {
            case DIR_SEND_ONLY:
                return "send-only";
            case DIR_RECV_ONLY:
                return "recv-only";
            default:
                return "both";
        }
    }

    /** 引擎侧现读方向：NS 进程在每个门点现读
     * prefs，不吃进程内静态旧值（与 v1155 安全开
     * 关 prefs 直读收口同范式）。 */
    private static int dirNow() {
        Context c = appCtx;
        return c == null ? DIR_BOTH : direction(c);
    }

    public static boolean isRunning() {
        return running;
    }

    /** 对端机型名（镜像行徽标用；没见过就回空）。 */
    public static String peerName(String dev) {
        if (dev == null) {
            return "";
        }
        if (dev.equals(myDev)) {
            return deviceName();
        }
        synchronized (LOCK) {
            Peer p = PEERS.get(dev);
            return p != null && p.name != null
                    ? p.name : "";
        }
    }

    // ---------------- 启停 ----------------

    public static void start(Context ctx, Sink s) {
        synchronized (LOCK) {
            if (running) {
                if (s != null) {
                    sink = s;
                }
                return;
            }
            appCtx = ctx.getApplicationContext();
            sink = s;
            myDevId(appCtx);
            deviceName();
            loadLocked();
            running = true;
        }
        FileLog.i("LanSync start dev=" + myDev
                + " name=" + myName
                + " entries=" + ENTRIES.size()
                + " dir=" + dirName(dirNow()));
        // v1150: 配置共享引擎随 LanSync 启停。
        try {
            CfgShare.attach(appCtx);
        } catch (Throwable ignored) {
        }
        // v1307：多端同步的局域网出口随 LanSync 启
        // 停（数据同步与通知同步共用同一条传输）。
        try {
            MultiSync.attachLan(appCtx);
        } catch (Throwable ignored) {
        }
        // 已有对端条目先补投面板（NS/SystemUI 重启后
        // 镜像行靠这条回来；首启账空、无操作）。
        redeliverMirrors();
        Thread t1 = new Thread(new Runnable() {
            @Override
            public void run() {
                udpLoop();
            }
        }, "lansync-udp");
        t1.setDaemon(true);
        t1.start();
        Thread t2 = new Thread(new Runnable() {
            @Override
            public void run() {
                tcpServerLoop();
            }
        }, "lansync-tcp");
        t2.setDaemon(true);
        t2.start();
        Thread t3 = new Thread(new Runnable() {
            @Override
            public void run() {
                tickLoop();
            }
        }, "lansync-tick");
        t3.setDaemon(true);
        t3.start();
    }

    public static void stop() {
        ArrayList<Conn> cs;
        synchronized (LOCK) {
            if (!running) {
                return;
            }
            running = false;
            cs = new ArrayList<>(CONNS);
            CONNS.clear();
            try {
                if (udp != null) {
                    udp.close();
                }
            } catch (Throwable ignored) {
            }
            udp = null;
            try {
                if (server != null) {
                    server.close();
                }
            } catch (Throwable ignored) {
            }
            server = null;
            saveLocked();
        }
        for (Conn c : cs) {
            c.close();
        }
        try {
            CfgShare.detach();
        } catch (Throwable ignored) {
        }
        FileLog.i("LanSync stop");
    }

    private static void redeliverMirrors() {
        Sink s = sink;
        if (s == null) {
            return;
        }
        ArrayList<Entry> out = new ArrayList<>();
        synchronized (LOCK) {
            for (Entry e : ENTRIES.values()) {
                if (!myDev.equals(e.dev)
                        && (e.state == ST_ACTIVE
                                || e.state == ST_READ)) {
                    out.add(copy(e));
                }
            }
        }
        for (Entry e : out) {
            try {
                s.onRemotePost(e);
                if (e.state == ST_READ) {
                    s.onRemoteState(e);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    // ---------------- 本地事件源 ----------------

    /** 本机一条普通通知到达（NS 投递点调用）。
     * 音乐/下载/自家包在源头就拦下——不同步。 */
    public static void onLocalPost(Context ctx, String key,
            String pkg, String title, String text,
            long postTime, boolean isMusic,
            boolean isDownload) {
        if (!running || isMusic || isDownload
                || key == null || pkg == null) {
            return;
        }
        if (ctx.getPackageName().equals(pkg)) {
            return;
        }
        String t = trim(title);
        String x = trim(text);
        synchronized (LOCK) {
            Entry old = ENTRIES.get(myDev + "|" + key);
            if (old != null && old.state == ST_ACTIVE
                    && eq(old.title, t) && eq(old.text, x)) {
                return; // 同 key 同内容重投，不重复记账
            }
            if (old != null && old.state == ST_CLEARED
                    && eq(old.title, t) && eq(old.text, x)) {
                return; // 清掉的又原样重投，不复活
            }
        }
        JSONObject ev = newEventLocked("post", myDev, key);
        if (ev == null) {
            return;
        }
        try {
            ev.put("pkg", pkg);
            ev.put("title", t);
            ev.put("text", x);
            ev.put("pt", postTime);
        } catch (Throwable ignored) {
        }
        emitLocal(ev);
    }

    /** 本机用户在面板上的动作（广播回 NS 后调用）。
     * originDev 空 = 本机自己的通知；非空 = 对镜像
     * 行的动作（账记在出身设备名下、actor 是本
     * 机）。动作的本机视觉效果由面板自己当场做
     * 完，这里只记账 + 发给对端。 */
    public static void onLocalAction(Context ctx,
            String originDev, String key, String act) {
        if (!running || key == null || act == null) {
            return;
        }
        String dev = (originDev == null
                || originDev.isEmpty()
                || originDev.equals(myDev))
                        ? myDev : originDev;
        JSONObject ev = newEventLocked(act, dev, key);
        if (ev == null) {
            return;
        }
        // 内容快照随状态事件带上（对端可能还没这条
        // 的 post，转储/补合时能对上）。
        synchronized (LOCK) {
            Entry e = ENTRIES.get(dev + "|" + key);
            if (e != null) {
                try {
                    ev.put("pkg", e.pkg == null
                            ? "" : e.pkg);
                    ev.put("title", e.title == null
                            ? "" : e.title);
                    ev.put("text", e.text == null
                            ? "" : e.text);
                    ev.put("pt", e.postTime);
                } catch (Throwable ignored) {
                }
            }
        }
        emitLocal(ev);
    }

    /** 造一条本机事件（actor 恒本机、seq 单调）。 */
    private static JSONObject newEventLocked(String act,
            String dev, String key) {
        synchronized (LOCK) {
            if (!running) {
                return null;
            }
            mySeq++;
            JSONObject ev = new JSONObject();
            try {
                ev.put("v", 1);
                ev.put("id", myDev + ":" + mySeq);
                ev.put("dev", dev);
                ev.put("key", key);
                ev.put("act", act);
                ev.put("actor", myDev);
                ev.put("seq", mySeq);
                ev.put("ts", System.currentTimeMillis());
            } catch (Throwable t) {
                return null;
            }
            return ev;
        }
    }

    /** 本机事件：先过同一套合并逻辑落账，再发给
     * 所有连接（自己的事件不经网线回灌，落账在
     * 这里一次完成）。 */
    private static void emitLocal(JSONObject ev) {
        applyEvent(ev, null);
        // v1163: 只接收档——本机事件只落账、不出
        // 网（发送侧在出口处拦下；拦截留回执，不
        // 静默吞）。post 与 read/clear/store 同受
        // 此门（都经 emitLocal）。
        if (dirNow() == DIR_RECV_ONLY) {
            ArrayList<String> peers = new ArrayList<>();
            synchronized (LOCK) {
                for (Conn c : CONNS) {
                    if (!c.dead && c.dev != null) {
                        String nm = peerName(c.dev);
                        peers.add(nm == null
                                || nm.isEmpty()
                                        ? c.dev : nm);
                    }
                }
            }
            FileLog.i("LanSync dir-block send"
                    + " dir=recv-only act="
                    + ev.optString("act", "")
                    + " dev=" + ev.optString("dev", "")
                    + " key=" + ev.optString("key", "")
                    + " peers=" + peers);
            return;
        }
        String line = ev.toString();
        ArrayList<Conn> cs;
        synchronized (LOCK) {
            cs = new ArrayList<>(CONNS);
        }
        for (Conn c : cs) {
            c.send(line);
        }
    }

    // ---------------- 事件合并 ----------------

    private static int stateOf(String act) {
        if ("read".equals(act)) {
            return ST_READ;
        }
        if ("clear".equals(act)) {
            return ST_CLEARED;
        }
        if ("store".equals(act)) {
            return ST_STORED;
        }
        return ST_ACTIVE;
    }

    private static String actOf(int st) {
        switch (st) {
            case ST_READ:
                return "read";
            case ST_CLEARED:
                return "clear";
            case ST_STORED:
                return "store";
            default:
                return "post";
        }
    }

    /** 合并一条事件进账。from != null 表示来自网线
     * （要过防环/格式校验 + 触发 sink）；from ==
     * null 是本机事件。返回是否产生了可见变化。 */
    private static boolean applyEvent(JSONObject ev,
            Conn from) {
        String id, dev, key, act, actor;
        long seq, ts;
        try {
            if (ev.getInt("v") != 1) {
                return false;
            }
            id = ev.getString("id");
            dev = ev.getString("dev");
            key = ev.getString("key");
            act = ev.getString("act");
            actor = ev.getString("actor");
            seq = ev.getLong("seq");
            ts = ev.getLong("ts");
        } catch (Throwable t) {
            return false;
        }
        if (id.isEmpty() || dev.isEmpty() || key.isEmpty()
                || actor.isEmpty() || seq <= 0 || ts <= 0
                || !(id.equals(actor + ":" + seq))) {
            return false;
        }
        if (!("post".equals(act) || "read".equals(act)
                || "clear".equals(act)
                || "store".equals(act))) {
            return false;
        }
        if (from != null) {
            // 防环与冒名：只收对端本人作为 actor 的事
            // 件；actor 是本机的恒丢（不回灌）。
            if (actor.equals(myDev)) {
                return false;
            }
            if (from.dev == null
                    || !actor.equals(from.dev)) {
                return false;
            }
            // v1163: 只发送档——对端事件到达即弃：
            // 不落账、不回 sink、不进 APPLIED（日后
            // 切回双向还能靠对端转储补齐）；拦截留
            // 回执。四类事件同受此门（含对端对本机
            // 通知的已读/清除/收纳回告）。
            if (dirNow() == DIR_SEND_ONLY) {
                String nm = peerName(from.dev);
                FileLog.i("LanSync dir-block recv"
                        + " dir=send-only act=" + act
                        + " dev=" + dev
                        + " actor=" + actor
                        + " from=" + from.dev
                        + " (" + (nm == null
                                || nm.isEmpty()
                                        ? "?" : nm)
                        + ") key=" + key);
                return false;
            }
        }
        Entry changed = null;
        boolean isNewPost = false;
        synchronized (LOCK) {
            if (APPLIED.contains(id)) {
                return false;
            }
            APPLIED.add(id);
            while (APPLIED.size() > MAX_APPLIED) {
                Iterator<String> it = APPLIED.iterator();
                it.next();
                it.remove();
            }
            String mk = dev + "|" + key;
            Entry e = ENTRIES.get(mk);
            boolean wins = e == null || ts > e.ts
                    || (ts == e.ts && seq > e.seq);
            if (e == null) {
                e = new Entry();
                e.dev = dev;
                e.key = key;
                ENTRIES.put(mk, e);
            }
            if ("post".equals(act)) {
                // 内容永远以最新 post 为准补齐（哪怕
                // 状态输给更新的 read/clear，内容先
                // 落账，将来 post 以更大 ts 复活时不
                // 缺料）。
                String nt = trim(ev.optString("title", ""));
                String nx = trim(ev.optString("text", ""));
                if (e.pkg == null || wins) {
                    e.pkg = ev.optString("pkg", e.pkg);
                    e.title = nt;
                    e.text = nx;
                    e.postTime = ev.optLong("pt", e.postTime);
                }
                isNewPost = wins;
            }
            if (wins) {
                e.state = stateOf(act);
                e.ts = ts;
                e.seq = seq;
                e.actor = actor;
                e.id = id;
                changed = copy(e);
            }
            trimEntriesLocked();
            saveLocked();
        }
        if (changed != null && from != null) {
            Sink s = sink;
            if (s != null) {
                try {
                    if ("post".equals(act)
                            && !myDev.equals(dev)) {
                        s.onRemotePost(changed);
                    } else {
                        s.onRemoteState(changed);
                    }
                } catch (Throwable ignored) {
                }
            }
            if (from.dumpMode) {
                from.dumpApplied++;
            }
        }
        return changed != null;
    }

    private static void trimEntriesLocked() {
        if (ENTRIES.size() <= MAX_ENTRIES) {
            return;
        }
        // 先淘汰已清除/已收纳里最老的，再淘汰任意最老。
        for (int pass = 0; pass < 2
                && ENTRIES.size() > MAX_ENTRIES; pass++) {
            Iterator<Map.Entry<String, Entry>> it =
                    ENTRIES.entrySet().iterator();
            while (it.hasNext()
                    && ENTRIES.size() > MAX_ENTRIES) {
                Entry e = it.next().getValue();
                if (pass == 0 && e.state != ST_CLEARED
                        && e.state != ST_STORED) {
                    continue;
                }
                it.remove();
            }
        }
    }

    private static Entry copy(Entry e) {
        Entry c = new Entry();
        c.dev = e.dev;
        c.key = e.key;
        c.pkg = e.pkg;
        c.title = e.title;
        c.text = e.text;
        c.postTime = e.postTime;
        c.state = e.state;
        c.ts = e.ts;
        c.seq = e.seq;
        c.actor = e.actor;
        c.id = e.id;
        return c;
    }

    private static boolean eq(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    private static String trim(String s) {
        if (s == null) {
            return "";
        }
        return s.length() > MAX_TEXT
                ? s.substring(0, MAX_TEXT) : s;
    }

    // ---------------- 账本落盘 ----------------

    private static File stateFile() {
        File dir = new File(appCtx.getFilesDir(),
                "lansync");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return new File(dir, "state.json");
    }

    private static void loadLocked() {
        if (loaded) {
            return;
        }
        loaded = true;
        try {
            File f = stateFile();
            if (!f.exists()) {
                return;
            }
            byte[] buf = new byte[(int) f.length()];
            FileInputStream in = new FileInputStream(f);
            int off = 0;
            while (off < buf.length) {
                int n = in.read(buf, off, buf.length - off);
                if (n < 0) {
                    break;
                }
                off += n;
            }
            in.close();
            JSONObject root = new JSONObject(
                    new String(buf, 0, off, "UTF-8"));
            mySeq = root.optLong("seq", 0);
            JSONArray arr = root.optJSONArray("entries");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    Entry e = new Entry();
                    e.dev = o.getString("dev");
                    e.key = o.getString("key");
                    e.pkg = o.optString("pkg", null);
                    e.title = o.optString("title", "");
                    e.text = o.optString("text", "");
                    e.postTime = o.optLong("pt", 0);
                    e.state = o.optInt("st", ST_ACTIVE);
                    e.ts = o.optLong("ts", 0);
                    e.seq = o.optLong("seq", 0);
                    e.actor = o.optString("actor", "");
                    e.id = o.optString("id", "");
                    ENTRIES.put(e.dev + "|" + e.key, e);
                }
            }
            JSONArray ap = root.optJSONArray("applied");
            if (ap != null) {
                for (int i = 0; i < ap.length(); i++) {
                    APPLIED.add(ap.getString(i));
                }
            }
            JSONObject pr = root.optJSONObject("peers");
            if (pr != null) {
                Iterator<String> keys = pr.keys();
                while (keys.hasNext()) {
                    String d = keys.next();
                    JSONObject o = pr.getJSONObject(d);
                    Peer p = new Peer();
                    p.dev = d;
                    p.name = o.optString("name", d);
                    p.lastSeen = o.optLong("last", 0);
                    PEERS.put(d, p);
                }
            }
        } catch (Throwable t) {
            FileLog.i("LanSync load fail: " + t);
        }
    }

    private static void saveLocked() {
        if (appCtx == null) {
            return;
        }
        try {
            JSONObject root = new JSONObject();
            root.put("seq", mySeq);
            JSONArray arr = new JSONArray();
            for (Entry e : ENTRIES.values()) {
                JSONObject o = new JSONObject();
                o.put("dev", e.dev);
                o.put("key", e.key);
                o.put("pkg", e.pkg == null ? "" : e.pkg);
                o.put("title", e.title == null
                        ? "" : e.title);
                o.put("text", e.text == null
                        ? "" : e.text);
                o.put("pt", e.postTime);
                o.put("st", e.state);
                o.put("ts", e.ts);
                o.put("seq", e.seq);
                o.put("actor", e.actor == null
                        ? "" : e.actor);
                o.put("id", e.id == null ? "" : e.id);
                arr.put(o);
            }
            root.put("entries", arr);
            JSONArray ap = new JSONArray();
            for (String id : APPLIED) {
                ap.put(id);
            }
            root.put("applied", ap);
            JSONObject pr = new JSONObject();
            for (Peer p : PEERS.values()) {
                JSONObject o = new JSONObject();
                o.put("name", p.name == null
                        ? "" : p.name);
                o.put("last", p.lastSeen);
                pr.put(p.dev, o);
            }
            root.put("peers", pr);
            File f = stateFile();
            File tmp = new File(f.getParent(),
                    "state.json.tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            out.write(root.toString().getBytes("UTF-8"));
            out.close();
            tmp.renameTo(f);
        } catch (Throwable t) {
            FileLog.i("LanSync save fail: " + t);
        }
    }

    // ---------------- 发现（UDP 广播） ----------------

    private static JSONObject announceJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("proto", PROTO);
            o.put("dev", myDev);
            o.put("name", myName);
            o.put("tcp", TCP_PORT);
        } catch (Throwable ignored) {
        }
        return o;
    }

    private static void udpLoop() {
        while (running) {
            try {
                if (udp == null || udp.isClosed()) {
                    DatagramSocket s = new DatagramSocket(
                            null);
                    s.setReuseAddress(true);
                    s.bind(new InetSocketAddress(UDP_PORT));
                    s.setBroadcast(true);
                    udp = s;
                }
                byte[] buf = new byte[1024];
                DatagramPacket p = new DatagramPacket(
                        buf, buf.length);
                udp.receive(p);
                String msg = new String(p.getData(), 0,
                        p.getLength(), "UTF-8");
                JSONObject o = new JSONObject(msg);
                if (!PROTO.equals(o.optString("proto"))) {
                    continue;
                }
                String dev = o.optString("dev", "");
                if (dev.isEmpty() || dev.equals(myDev)) {
                    continue;
                }
                String name = o.optString("name", dev);
                if (name.length() > 64) {
                    name = name.substring(0, 64);
                }
                synchronized (LOCK) {
                    Peer peer = PEERS.get(dev);
                    if (peer == null) {
                        peer = new Peer();
                        peer.dev = dev;
                        PEERS.put(dev, peer);
                        FileLog.i("LanSync peer+ " + name
                                + " (" + dev + ")");
                    }
                    peer.name = name;
                    peer.lastSeen =
                            System.currentTimeMillis();
                    peer.addr = p.getAddress()
                            .getHostAddress();
                }
            } catch (Throwable t) {
                if (!running) {
                    return;
                }
                try {
                    Thread.sleep(800);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static void sendAnnounce() {
        try {
            DatagramSocket s = udp;
            if (s == null || s.isClosed()) {
                return;
            }
            byte[] data = announceJson().toString()
                    .getBytes("UTF-8");
            ArrayList<InetAddress> targets =
                    new ArrayList<>();
            targets.add(InetAddress.getByName(
                    "255.255.255.255"));
            try {
                Enumeration<NetworkInterface> nis =
                        NetworkInterface
                                .getNetworkInterfaces();
                while (nis.hasMoreElements()) {
                    NetworkInterface ni = nis.nextElement();
                    if (!ni.isUp() || ni.isLoopback()) {
                        continue;
                    }
                    for (InterfaceAddress ia
                            : ni.getInterfaceAddresses()) {
                        InetAddress b = ia.getBroadcast();
                        if (b != null
                                && !targets.contains(b)) {
                            targets.add(b);
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
            for (InetAddress a : targets) {
                try {
                    s.send(new DatagramPacket(data,
                            data.length, a, UDP_PORT));
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }

    // ---------------- 连接（TCP） ----------------

    private static class Conn {
        final Socket sock;
        final BufferedWriter out;
        final BufferedReader in;
        volatile String dev;
        volatile boolean dumpMode = true;
        volatile int dumpApplied = 0;
        volatile boolean dead = false;

        Conn(Socket s) throws Exception {
            sock = s;
            out = new BufferedWriter(
                    new OutputStreamWriter(
                            s.getOutputStream(), "UTF-8"));
            in = new BufferedReader(
                    new InputStreamReader(
                            s.getInputStream(), "UTF-8"));
        }

        synchronized void send(String line) {
            if (dead) {
                return;
            }
            try {
                out.write(line);
                out.write("\n");
                out.flush();
            } catch (Throwable t) {
                close();
            }
        }

        void close() {
            dead = true;
            try {
                sock.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private static void tcpServerLoop() {
        while (running) {
            try {
                if (server == null || server.isClosed()) {
                    ServerSocket ss = new ServerSocket();
                    ss.setReuseAddress(true);
                    ss.bind(new InetSocketAddress(
                            TCP_PORT));
                    server = ss;
                }
                Socket s = server.accept();
                Conn c = new Conn(s);
                registerConn(c);
                startReader(c);
            } catch (Throwable t) {
                if (!running) {
                    return;
                }
                try {
                    Thread.sleep(800);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static void registerConn(Conn c) {
        synchronized (LOCK) {
            CONNS.add(c);
        }
        // 先发 hello，对端 hello 到齐后各自发转储。
        JSONObject hello = new JSONObject();
        try {
            hello.put("hello", 1);
            hello.put("dev", myDev);
            hello.put("name", myName);
        } catch (Throwable ignored) {
        }
        c.send(hello.toString());
    }

    private static void startReader(final Conn c) {
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String line;
                    while (running && !c.dead
                            && (line = c.in.readLine())
                                    != null) {
                        handleLine(c, line);
                    }
                } catch (Throwable ignored) {
                }
                synchronized (LOCK) {
                    CONNS.remove(c);
                }
                c.close();
            }
        }, "lansync-conn");
        t.setDaemon(true);
        t.start();
    }

    private static void handleLine(Conn c, String line) {
        if (line == null || line.length() > 1000000) {
            return;
        }
        // v1150: cfgShare 行（加密载荷）放宽到 1MB，
        // 通知事件行仍守 16KB 上限。
        // v1307：multiSync 行（同步记录块）同样
        // 放宽到 1MB。
        if (line.length() > 16384
                && !line.contains("\"cfgShare\"")
                && !line.contains("\"multiSync\"")) {
            return;
        }
        try {
            JSONObject o = new JSONObject(line);
            if (o.has("multiSync")) {
                ExtHandler h = syncExtHandler;
                if (h != null && c.dev != null) {
                    final Conn cc = c;
                    try {
                        h.onLine(c.dev, o,
                                new ExtSend() {
                                    @Override
                                    public void send(
                                            JSONObject oo) {
                                        cc.send(oo
                                                .toString());
                                    }
                                });
                    } catch (Throwable ignored) {
                    }
                }
                return;
            }
            if (o.has("cfgShare")) {
                ExtHandler h = extHandler;
                if (h != null && c.dev != null) {
                    final Conn cc = c;
                    try {
                        h.onLine(c.dev, o,
                                new ExtSend() {
                                    @Override
                                    public void send(
                                            JSONObject oo) {
                                        cc.send(oo
                                                .toString());
                                    }
                                });
                    } catch (Throwable ignored) {
                    }
                }
                return;
            }
            if (o.has("hello")) {
                String dev = o.optString("dev", "");
                if (dev.isEmpty() || dev.equals(myDev)) {
                    c.close();
                    return;
                }
                c.dev = dev;
                synchronized (LOCK) {
                    Peer p = PEERS.get(dev);
                    if (p == null) {
                        p = new Peer();
                        p.dev = dev;
                        PEERS.put(dev, p);
                    }
                    String nm = o.optString("name", "");
                    if (!nm.isEmpty()) {
                        p.name = nm;
                    }
                    p.lastSeen =
                            System.currentTimeMillis();
                    if (c.sock.getInetAddress() != null) {
                        p.addr = c.sock.getInetAddress()
                                .getHostAddress();
                    }
                }
                FileLog.i("LanSync conn dev=" + dev);
                sendDump(c);
                return;
            }
            if (o.has("dumpEnd")) {
                if (c.dumpMode) {
                    c.dumpMode = false;
                    int n = c.dumpApplied;
                    c.dumpApplied = 0;
                    if (n > 0) {
                        lastCatchUpAt =
                                System.currentTimeMillis();
                        lastCatchUpCount = n;
                        Sink s = sink;
                        if (s != null) {
                            try {
                                s.onCatchUp(n);
                            } catch (Throwable ignored) {
                            }
                        }
                        FileLog.i("LanSync catchup n=" + n
                                + " from=" + c.dev);
                    }
                }
                return;
            }
            if (c.dev == null) {
                return; // hello 之前不收事件
            }
            applyEvent(o, c);
        } catch (Throwable t) {
            // 坏包丢弃（格式校验在 applyEvent 里收口）。
        }
    }

    /** 转储：账上每条通知的最新事件各发一条 + 收尾
     * 标记。对端靠事件 id 去重 + 最新胜合并，重复
     * 转储无副作用。 */
    private static void sendDump(Conn c) {
        ArrayList<String> lines = new ArrayList<>();
        // v1163: 只接收档——转储也是发送出口：本机
        // 产生的事件（actor=本机）不外发；对端自己
        // 的事件回送无害、照发（对端按 id 去重）。
        boolean recvOnly = dirNow() == DIR_RECV_ONLY;
        int blocked = 0;
        synchronized (LOCK) {
            for (Entry e : ENTRIES.values()) {
                if (e.id == null || e.id.isEmpty()) {
                    continue;
                }
                if (recvOnly && myDev.equals(e.actor)) {
                    blocked++;
                    continue;
                }
                JSONObject o = new JSONObject();
                try {
                    o.put("v", 1);
                    o.put("id", e.id);
                    o.put("dev", e.dev);
                    o.put("key", e.key);
                    o.put("act", actOf(e.state));
                    o.put("actor", e.actor);
                    o.put("seq", e.seq);
                    o.put("ts", e.ts);
                    o.put("pkg", e.pkg == null
                            ? "" : e.pkg);
                    o.put("title", e.title == null
                            ? "" : e.title);
                    o.put("text", e.text == null
                            ? "" : e.text);
                    o.put("pt", e.postTime);
                } catch (Throwable ignored) {
                }
                lines.add(o.toString());
            }
        }
        if (blocked > 0) {
            String nm = peerName(c.dev);
            FileLog.i("LanSync dir-block dump"
                    + " dir=recv-only to=" + c.dev
                    + " (" + (nm == null || nm.isEmpty()
                            ? "?" : nm) + ")"
                    + " blocked=" + blocked);
        }
        for (String l : lines) {
            c.send(l);
        }
        JSONObject end = new JSONObject();
        try {
            end.put("dumpEnd", 1);
        } catch (Throwable ignored) {
        }
        c.send(end.toString());
    }

    private static boolean hasConnFor(String dev) {
        synchronized (LOCK) {
            for (Conn c : CONNS) {
                if (!c.dead && dev.equals(c.dev)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** v1150: 向指定对端发一行（配置共享/数据服务
     * 用）。连接不在回 false。 */
    public static boolean sendToPeer(String dev,
            JSONObject o) {
        if (dev == null || o == null) {
            return false;
        }
        String line = o.toString();
        synchronized (LOCK) {
            for (Conn c : CONNS) {
                if (!c.dead && dev.equals(c.dev)) {
                    c.send(line);
                    return true;
                }
            }
        }
        return false;
    }

    /** v1150: 与某对端的链路是否在（心跳新鲜 +
     * 连接活着）——配置共享的 route 判定只认它。 */
    public static boolean isLinked(String dev) {
        if (dev == null || dev.isEmpty()) {
            return false;
        }
        synchronized (LOCK) {
            Peer p = PEERS.get(dev);
            if (p == null || System.currentTimeMillis()
                    - p.lastSeen > PEER_ONLINE_MS) {
                return false;
            }
        }
        return hasConnFor(dev);
    }

    private static void tickLoop() {
        int round = 0;
        while (running) {
            try {
                sendAnnounce();
                // 连接管理：id 小的一方主动连。
                ArrayList<Peer> snapshot;
                synchronized (LOCK) {
                    snapshot = new ArrayList<>(
                            PEERS.values());
                }
                long now = System.currentTimeMillis();
                for (Peer p : snapshot) {
                    if (p.addr == null
                            || now - p.lastSeen
                                    > PEER_ONLINE_MS) {
                        continue;
                    }
                    if (myDev.compareTo(p.dev) < 0
                            && !hasConnFor(p.dev)) {
                        try {
                            Socket s = new Socket();
                            s.connect(new InetSocketAddress(
                                    p.addr, TCP_PORT),
                                    2500);
                            Conn c = new Conn(s);
                            registerConn(c);
                            startReader(c);
                        } catch (Throwable ignored) {
                        }
                    }
                }
                round++;
                if (round % 15 == 0) {
                    synchronized (LOCK) {
                        saveLocked();
                    }
                }
                Thread.sleep(2000);
            } catch (Throwable t) {
                if (!running) {
                    return;
                }
                try {
                    Thread.sleep(1000);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    // ---------------- 设置页读数 ----------------

    /** 状态行文案（设置页口径，照预览四节）。 */
    public static String statusLine(Context ctx) {
        if (!isEnabled(ctx)) {
            return "未开启";
        }
        if (!running) {
            return "正在启动…";
        }
        long now = System.currentTimeMillis();
        int online = 0;
        StringBuilder names = new StringBuilder();
        synchronized (LOCK) {
            for (Peer p : PEERS.values()) {
                if (now - p.lastSeen <= PEER_ONLINE_MS) {
                    online++;
                    if (names.length() > 0) {
                        names.append("、");
                    }
                    names.append(p.name);
                }
            }
        }
        if (lastCatchUpCount > 0
                && now - lastCatchUpAt < 5 * 60 * 1000L) {
            return "刚刚补齐 " + lastCatchUpCount
                    + " 条 · 同步中";
        }
        if (online > 0) {
            return "已连接 · 同步中（已发现 " + online
                    + " 台：" + names + "）";
        }
        return "未连接 · 正在扫描同一 WiFi 下的设备";
    }

    /** 设备列表行：{标记, 名字, 在线"1"/"0", 尾
     * 文案}——四元素契约，与 LanSyncActivity 的渲
     * 染读取一一对应（r[0]=标记、r[1]=名字、
     * r[2]=在线、r[3]=尾文案）。本机恒第一行、
     * 标记 "self"。
     * v1082 对齐：v1081 本方法只回三元素 {名字,
     * 副文案, 在线}、Activity 按四元素读 r[3]
     * 越界——一点开页就 ArrayIndexOutOfBounds
     * 闪退（真机日志实锤），本版在此统一契约。 */
    public static List<String[]> peersForUi(Context ctx) {
        ArrayList<String[]> out = new ArrayList<>();
        out.add(new String[]{"self",
                deviceName() + "（本机）", "1",
                running ? "正在同步" : "同步未启动"});
        long now = System.currentTimeMillis();
        synchronized (LOCK) {
            for (Peer p : PEERS.values()) {
                boolean on = now - p.lastSeen
                        <= PEER_ONLINE_MS;
                String sub;
                if (on) {
                    sub = "在线 · 正在同步";
                } else {
                    java.text.SimpleDateFormat f =
                            new java.text.SimpleDateFormat(
                                    "HH:mm",
                                    java.util.Locale.US);
                    sub = "离线 · 上次在线 "
                            + f.format(new java.util.Date(
                                    p.lastSeen));
                }
                String nm = p.name != null
                        && !p.name.isEmpty()
                                ? p.name : p.dev;
                out.add(new String[]{p.dev, nm,
                        on ? "1" : "0", sub});
            }
        }
        return out;
    }
}
