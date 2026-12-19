package com.chenan.flymebobo;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** v1313 局域网同步引擎（wei 2026-12-18 定：云端同步全撤、只留局域网）。
 * 同步范围四项：记忆本、待办、按人记事、喜好；只在同一 WiFi 下同步，不走互联网、
 * 不上云。两台设备（手机/平板）通过 LanSync 的 UDP 发现 + TCP 长连互相传输。
 * 记录模型（SyncRecord）与合并口径（本类）：每条记录跨端稳定键 + 内容时间 + 指纹；
 * 合并按 updatedAt 新者胜、相等留本地；删了的发墓碑（deleted=true）30 天后清。
 * 四项落点（各是一处存储，开关互不重叠）：
 * 记忆本 = ai_memory.json 的 pending/habits/places/daily 四组；按人记事 = ai_memory.json
 * 的 people 组 + xinyu_enh 的 peopleOverrides/peopleBlocked/peopleDoneNotes/peopleAsk；待办
 * = xinyu_enh 的 todos；喜好 = selfsupp 的 points（局域网内明文走，只在自家 WiFi 里）。
 * 触发：手动「立即同步」+ 打开 App 超 30 分钟未同步时静默跑一次 + 进同步页时拉一次。
 * v1307 的云端同步与 v1312 的实时那套已在 v1313 整条拿掉。 */
public final class MultiSync {

    // ---------- prefs 键（flymebobo_features） ----------
    public static final String PREFS = "flymebobo_features";
    public static final String KEY_LAN_DATA = "lanDataSync";
    public static final String KEY_MEM = "syncMemory";
    public static final String KEY_TODO = "syncTodo";
    public static final String KEY_PEOPLE = "syncPeople";
    public static final String KEY_PREFS = "syncPrefs";

    // ---------- 状态文件（跨进程走 SettingsStore） ----------
    public static final String STATE_NAME =
            "multi-sync-state.json";
    private static final long AUTO_SYNC_GAP_MS =
            30L * 60 * 1000;
    private static final long TOMBSTONE_KEEP_MS =
            30L * 86400000L;

    // ---------- 回调 ----------
    public interface SyncCallback {
        void onOk(String summary);
        void onError(String why);
    }

    private static final Object STATE_LOCK = new Object();

    // ---------- prefs 读 ----------

    public static boolean prefBool(Context ctx, String key,
            boolean def) {
        try {
            SharedPreferences p = ctx.getSharedPreferences(
                    PREFS, Context.MODE_PRIVATE);
            return p.getBoolean(key, def);
        } catch (Throwable t) {
            return def;
        }
    }

    public static boolean isLanDataOn(Context ctx) {
        return prefBool(ctx, KEY_LAN_DATA, false);
    }

    public static boolean contentOn(Context ctx,
            String kind) {
        if (SyncRecord.KIND_MEMORY.equals(kind)) {
            return prefBool(ctx, KEY_MEM, true);
        }
        if (SyncRecord.KIND_TODO.equals(kind)) {
            return prefBool(ctx, KEY_TODO, true);
        }
        if (SyncRecord.KIND_PEOPLE.equals(kind)) {
            return prefBool(ctx, KEY_PEOPLE, true);
        }
        if (SyncRecord.KIND_PREFS.equals(kind)) {
            return prefBool(ctx, KEY_PREFS, true);
        }
        return false;
    }

    public static int contentOnCount(Context ctx) {
        int n = 0;
        if (contentOn(ctx, SyncRecord.KIND_MEMORY)) n++;
        if (contentOn(ctx, SyncRecord.KIND_TODO)) n++;
        if (contentOn(ctx, SyncRecord.KIND_PEOPLE)) n++;
        if (contentOn(ctx, SyncRecord.KIND_PREFS)) n++;
        return n;
    }

    /** 当前生效的传输：只有局域网一档。 */
    public static SyncProvider providerFor(Context ctx) {
        if (isLanDataOn(ctx)) {
            return new LanProvider();
        }
        return null;
    }

    public static String deviceId(Context ctx) {
        try {
            return LanSync.myDevId(ctx);
        } catch (Throwable t) {
            return "";
        }
    }

    public static String deviceModel() {
        try {
            return LanSync.deviceName();
        } catch (Throwable t) {
            return "Android";
        }
    }

    // ---------- 状态文件 ----------

    private static File stateFile() {
        return new File(SettingsStore.DIR_PUBLIC,
                STATE_NAME);
    }

    public static JSONObject loadState() {
        try {
            String s = SettingsStore.readTextRobust(
                    stateFile().getAbsolutePath());
            if (s != null && !s.isEmpty()) {
                JSONObject o = new JSONObject(s);
                if (o.optJSONObject("index") == null) {
                    o.put("index", new JSONObject());
                }
                if (o.optJSONObject("devices") == null) {
                    o.put("devices", new JSONObject());
                }
                logStateDiag("load", o);
                return o;
            }
        } catch (Throwable ignored) {
        }
        try {
            JSONObject o = new JSONObject();
            o.put("index", new JSONObject());
            o.put("devices", new JSONObject());
            o.put("lastPullMs", 0);
            o.put("lastSyncAt", 0);
            o.put("lastSyncStatus", "");
            o.put("lastSyncErr", "");
            logStateDiag("load", o);
            return o;
        } catch (Throwable t) {
            return new JSONObject();
        }
    }

    private static void saveState(JSONObject st) {
        try {
            logStateDiag("save", st);
            SettingsStore.writeTextRobust(null,
                    stateFile(), st.toString());
        } catch (Throwable ignored) {
        }
    }

    /** v1311 状态诊断（只记日志，不改状态逻辑）：
     * v1310 日志里每轮拉取都是 sinceMs=0 全量，
     * 凭这两行看索引规模与 lastPullMs 是不是真
     * 落盘了。 */
    private static void logStateDiag(String tag,
            JSONObject st) {
        try {
            JSONObject ix = st == null ? null
                    : st.optJSONObject("index");
            FileLog.i("MultiSync state " + tag + " index="
                    + (ix == null ? 0 : ix.length())
                    + " lastPullMs="
                    + (st == null ? 0
                            : st.optLong("lastPullMs", 0)));
        } catch (Throwable ignored) {
        }
    }

    public static long lastSyncAt() {
        return loadState().optLong("lastSyncAt", 0);
    }

    public static String lastSyncStatus() {
        return loadState().optString("lastSyncStatus", "");
    }

    public static String lastSyncErr() {
        return loadState().optString("lastSyncErr", "");
    }

    /** 设置页状态行：尚未开启 / 已同步 · 刚刚 /
     * 上次同步 HH:mm / 同步失败：原因 / 正在同
     * 步…。 */
    public static String syncStatusLine(Context ctx) {
        if (!isLanDataOn(ctx)) {
            return "尚未开启";
        }
        JSONObject st = loadState();
        String err = st.optString("lastSyncErr", "");
        if (!err.isEmpty()) {
            return "同步失败：" + err;
        }
        long at = st.optLong("lastSyncAt", 0);
        if (at == 0) {
            return "尚未同步";
        }
        if (System.currentTimeMillis() - at < 60000) {
            return "已同步 · 刚刚";
        }
        return "上次同步："
                + new SimpleDateFormat("HH:mm", Locale.US)
                        .format(new Date(at));
    }

    public static String lastSyncText() {
        long at = lastSyncAt();
        if (at == 0) {
            return "上次同步：还没有同步过";
        }
        if (System.currentTimeMillis() - at < 60000) {
            return "上次同步：刚刚";
        }
        return "上次同步："
                + new SimpleDateFormat("HH:mm", Locale.US)
                        .format(new Date(at));
    }

    /** 云端已知的设备（deviceId → {model, name,
     * lastSeen}，由 device 记录养出来；本机那
     * 行由调用方另补）。 */
    public static JSONObject knownDevices() {
        return loadState().optJSONObject("devices");
    }

    // ---------- 内容时间 ----------

    private static long parseSince(String since) {
        if (since == null || since.isEmpty()) {
            return 0;
        }
        try {
            return new SimpleDateFormat("yyyy-MM-dd",
                    Locale.US).parse(since).getTime();
        } catch (Throwable t) {
            return 0;
        }
    }

    // ---------- 收集本地记录 ----------

    public static List<SyncRecord> collectLocal(
            Context ctx) {
        List<SyncRecord> out = new ArrayList<>();
        String dev = deviceId(ctx);
        long now = System.currentTimeMillis();
        // 记忆本：ai_memory.json 的 pending/habits/
        // places/daily（people 组归按人记事）。
        if (contentOn(ctx, SyncRecord.KIND_MEMORY)) {
            try {
                JSONObject mem = AiMemory.load(ctx);
                long fileMs = 0;
                try {
                    fileMs = AiMemory.file(ctx)
                            .lastModified();
                } catch (Throwable ignored) {
                }
                String[] groups = {"pending", "habits",
                        "places", "daily"};
                for (String g : groups) {
                    JSONArray a = mem.optJSONArray(g);
                    if (a == null) {
                        continue;
                    }
                    for (int i = 0; i < a.length(); i++) {
                        JSONObject e = a.optJSONObject(i);
                        if (e == null) {
                            continue;
                        }
                        String text = e.optString("text",
                                "");
                        if (text.isEmpty()) {
                            continue;
                        }
                        long at = parseSince(
                                e.optString("since", ""));
                        if (at == 0) {
                            at = fileMs;
                        }
                        if (at == 0) {
                            at = now;
                        }
                        SyncRecord r = new SyncRecord(
                                SyncRecord.KIND_MEMORY,
                                SyncRecord.memoryId(g, text),
                                at, e.toString());
                        r.deviceId = dev;
                        out.add(r);
                    }
                }
            } catch (Throwable t) {
                FileLog.i("MultiSync collect memory err "
                        + t.getClass().getSimpleName());
            }
        }
        // 按人记事：ai_memory.json 的 people 组 +
        // xinyu_enh 的 people* 四个键（整键一条记
        // 录，内容变了指纹变、updatedAt 重写为现
        // 在）。
        if (contentOn(ctx, SyncRecord.KIND_PEOPLE)) {
            try {
                JSONObject mem = AiMemory.load(ctx);
                long fileMs = 0;
                try {
                    fileMs = AiMemory.file(ctx)
                            .lastModified();
                } catch (Throwable ignored) {
                }
                JSONArray a = mem.optJSONArray("people");
                if (a != null) {
                    for (int i = 0; i < a.length(); i++) {
                        JSONObject e = a.optJSONObject(i);
                        if (e == null) {
                            continue;
                        }
                        String text = e.optString("text",
                                "");
                        if (text.isEmpty()) {
                            continue;
                        }
                        long at = parseSince(
                                e.optString("since", ""));
                        if (at == 0) {
                            at = fileMs;
                        }
                        if (at == 0) {
                            at = now;
                        }
                        SyncRecord r = new SyncRecord(
                                SyncRecord.KIND_PEOPLE,
                                SyncRecord.KIND_PEOPLE + ":"
                                        + SyncRecord.sha1(
                                                text),
                                at, e.toString());
                        r.deviceId = dev;
                        out.add(r);
                    }
                }
                SharedPreferences xp = ctx
                        .getSharedPreferences(
                                XinyuEnh.PREFS,
                                Context.MODE_PRIVATE);
                String[] keys = {"peopleOverrides",
                        "peopleBlocked", "peopleDoneNotes",
                        "peopleAsk"};
                for (String k : keys) {
                    String v = xp.getString(k, "");
                    if (v == null || v.isEmpty()
                            || "[]".equals(v)) {
                        continue;
                    }
                    SyncRecord r = new SyncRecord(
                            SyncRecord.KIND_PEOPLE,
                            SyncRecord.KIND_PEOPLE + ":ov:"
                                    + k,
                            now, v);
                    r.deviceId = dev;
                    out.add(r);
                }
            } catch (Throwable t) {
                FileLog.i("MultiSync collect people err "
                        + t.getClass().getSimpleName());
            }
        }
        // 待办：xinyu_enh 的 todos（自带 id）。
        if (contentOn(ctx, SyncRecord.KIND_TODO)) {
            try {
                SharedPreferences xp = ctx
                        .getSharedPreferences(
                                XinyuEnh.PREFS,
                                Context.MODE_PRIVATE);
                JSONArray a = new JSONArray(
                        xp.getString("todos", "[]"));
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.optJSONObject(i);
                    if (o == null) {
                        continue;
                    }
                    String id = o.optString("id", "");
                    if (id.isEmpty()) {
                        continue;
                    }
                    long at = Math.max(
                            o.optLong("createdAt", 0),
                            Math.max(o.optLong("doneAt", 0),
                                    o.optLong("lastRemindAt",
                                            0)));
                    if (at == 0) {
                        at = now;
                    }
                    SyncRecord r = new SyncRecord(
                            SyncRecord.KIND_TODO,
                            SyncRecord.todoId(id), at,
                            o.toString());
                    r.deviceId = dev;
                    out.add(r);
                }
            } catch (Throwable t) {
                FileLog.i("MultiSync collect todo err "
                        + t.getClass().getSimpleName());
            }
        }
        // 喜好：selfsupp 的 points（局域网内明文走，
        // 只在自家 WiFi 里，不上互联网）。
        if (contentOn(ctx, SyncRecord.KIND_PREFS)) {
            try {
                List<JSONObject> pts =
                        SelfSupplement.allPoints(ctx);
                for (JSONObject p : pts) {
                    String id = p.optString("id", "");
                    if (id.isEmpty()) {
                        continue;
                    }
                    long at = Math.max(
                            p.optLong("lastSeen", 0),
                            p.optLong("createdAt", 0));
                    if (at == 0) {
                        at = now;
                    }
                    SyncRecord r = new SyncRecord(
                            SyncRecord.KIND_PREFS,
                            SyncRecord.prefId(id), at,
                            p.toString());
                    r.deviceId = dev;
                    out.add(r);
                }
            } catch (Throwable t) {
                FileLog.i("MultiSync collect prefs err "
                        + t.getClass().getSimpleName());
            }
        }
        // 设备登记（本机）：payload 只带 model+名
        // + 当天日期，指纹一天一变、每天最多推一
        // 次；局域网对端凭它认出这台设备、填平板那行。
        if (contentOnCount(ctx) > 0) {
            try {
                JSONObject d = new JSONObject();
                d.put("model", deviceModel());
                d.put("name", LanSync.deviceName());
                d.put("day", new SimpleDateFormat(
                        "yyyy-MM-dd", Locale.US)
                        .format(new Date(now)));
                SyncRecord r = new SyncRecord("device",
                        "device:" + dev, now, d.toString());
                r.deviceId = dev;
                out.add(r);
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    // ---------- 差分：本地哪些要推 ----------

    /** 返回要推的记录：新增、指纹变了的（更新
     * 时间重写为现在）、本地删了的墓碑。过期
     * 墓碑（30 天）顺带清掉。 */
    private static List<SyncRecord> diffToPush(
            Context ctx, List<SyncRecord> local,
            JSONObject st) {
        JSONObject index = st.optJSONObject("index");
        if (index == null) {
            index = new JSONObject();
            try {
                st.put("index", index);
            } catch (Throwable ignored) {
            }
        }
        Map<String, SyncRecord> byId = new HashMap<>();
        for (SyncRecord r : local) {
            byId.put(r.itemId, r);
        }
        List<SyncRecord> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (SyncRecord r : local) {
            JSONObject ix = index.optJSONObject(r.itemId);
            if (ix == null) {
                out.add(r);
            } else if (!r.fingerprint().equals(
                    ix.optString("fp", ""))) {
                // 本地改了：更新时间重写为现在（内
                // 容时间不准，改动时间才准）。
                r.updatedAt = now;
                out.add(r);
            }
        }
        // 本地删了的：索引里有、本地没了、且该
        // 类开关开着 → 发墓碑。
        List<String> drop = new ArrayList<>();
        Iterator<String> it = index.keys();
        while (it.hasNext()) {
            String id = it.next();
            JSONObject ix = index.optJSONObject(id);
            if (ix == null) {
                continue;
            }
            if (ix.optBoolean("deleted", false)) {
                if (now - ix.optLong("deletedAt", 0)
                        > TOMBSTONE_KEEP_MS) {
                    drop.add(id);
                }
                continue;
            }
            String kind = id.contains(":")
                    ? id.substring(0, id.indexOf(':'))
                    : "";
            if (!"device".equals(kind)
                    && !contentOn(ctx, kind)) {
                continue;
            }
            if (!byId.containsKey(id)) {
                SyncRecord tomb = new SyncRecord(kind, id,
                        now, "");
                tomb.deleted = true;
                tomb.deviceId = deviceId(ctx);
                out.add(tomb);
            }
        }
        for (String id : drop) {
            index.remove(id);
        }
        return out;
    }

    /** 推完后把索引写成推后状态（指纹、更新时
     * 间、objectId；墓碑记 deletedAt）。 */
    private static void notePushed(JSONObject st,
            List<SyncRecord> pushed) {
        JSONObject index = st.optJSONObject("index");
        if (index == null) {
            return;
        }
        long now = System.currentTimeMillis();
        for (SyncRecord r : pushed) {
            try {
                JSONObject ix = new JSONObject();
                ix.put("fp", r.fingerprint());
                ix.put("updatedAt", r.updatedAt);
                if (r.objectId != null
                        && !r.objectId.isEmpty()) {
                    ix.put("objectId", r.objectId);
                }
                if (r.deleted) {
                    ix.put("deleted", true);
                    ix.put("deletedAt", now);
                }
                index.put(r.itemId, ix);
            } catch (Throwable ignored) {
            }
        }
    }

    // ---------- 应用远端记录 ----------

    /** 把远端记录合并进本地。返回应用了的条
     * 数。device 类只养设备登记。墓碑：远端删
     * 得比本地新才删本地。相等留本地。解密失
     * 败（喜好）跳过、记日志、不坏本地。 */
    public static int applyRemote(Context ctx,
            List<SyncRecord> remote) {
        int applied = 0;
        JSONObject st;
        JSONObject index;
        synchronized (STATE_LOCK) {
            st = loadState();
            index = st.optJSONObject("index");
            if (index == null) {
                index = new JSONObject();
                try {
                    st.put("index", index);
                } catch (Throwable ignored) {
                }
            }
        }
        for (SyncRecord r : remote) {
            try {
                if (r == null || r.itemId == null
                        || r.itemId.isEmpty()) {
                    continue;
                }
                if ("device".equals(r.kind)) {
                    try {
                        JSONObject d = new JSONObject(
                                r.payload);
                        JSONObject devs = st.optJSONObject(
                                "devices");
                        if (devs == null) {
                            devs = new JSONObject();
                            st.put("devices", devs);
                        }
                        JSONObject one = new JSONObject();
                        one.put("model", d.optString(
                                "model", ""));
                        one.put("name", d.optString("name",
                                ""));
                        one.put("lastSeen", r.updatedAt);
                        devs.put(r.deviceId, one);
                        applied++;
                    } catch (Throwable ignored) {
                    }
                    continue;
                }
                if (!contentOn(ctx, r.kind)) {
                    continue;
                }
                String payload = r.payload;
                JSONObject ix = index.optJSONObject(
                        r.itemId);
                if (r.deleted) {
                    if (ix == null || !ix.optBoolean(
                            "deleted", false)) {
                        if (deleteLocal(ctx, r)) {
                            try {
                                JSONObject nix =
                                        new JSONObject();
                                nix.put("deleted", true);
                                nix.put("deletedAt",
                                        r.updatedAt);
                                index.put(r.itemId, nix);
                            } catch (Throwable ignored) {
                            }
                            applied++;
                        }
                    }
                    continue;
                }
                if (ix != null && ix.optBoolean("deleted",
                        false)) {
                    if (ix.optLong("deletedAt", 0)
                            >= r.updatedAt) {
                        continue;
                    }
                }
                if (ix != null && ix.optLong("updatedAt",
                        0) >= r.updatedAt) {
                    continue;
                }
                if (writeLocal(ctx, r, payload)) {
                    try {
                        JSONObject nix = new JSONObject();
                        nix.put("fp", r.fingerprint());
                        nix.put("updatedAt", r.updatedAt);
                        if (r.objectId != null
                                && !r.objectId.isEmpty()) {
                            nix.put("objectId",
                                    r.objectId);
                        }
                        index.put(r.itemId, nix);
                    } catch (Throwable ignored) {
                    }
                    applied++;
                }
            } catch (Throwable t) {
                FileLog.i("MultiSync apply err "
                        + t.getClass().getSimpleName());
            }
        }
        synchronized (STATE_LOCK) {
            saveState(st);
        }
        FileLog.i("MultiSync apply done=" + applied
                + " total=" + remote.size());
        return applied;
    }

    /** 从本地删一条（墓碑落地）。 */
    private static boolean deleteLocal(Context ctx,
            SyncRecord r) {
        try {
            if (SyncRecord.KIND_MEMORY.equals(r.kind)
                    || SyncRecord.KIND_PEOPLE.equals(
                            r.kind)) {
                JSONObject mem = AiMemory.load(ctx);
                String group = SyncRecord.KIND_MEMORY
                        .equals(r.kind)
                                ? groupOfMemoryId(r.itemId)
                                : "people";
                JSONArray a = mem.optJSONArray(group);
                if (a == null) {
                    return true;
                }
                JSONArray out = new JSONArray();
                for (int i = 0; i < a.length(); i++) {
                    JSONObject e = a.optJSONObject(i);
                    if (e == null) {
                        continue;
                    }
                    String id;
                    if (SyncRecord.KIND_MEMORY.equals(
                            r.kind)) {
                        id = SyncRecord.memoryId(group,
                                e.optString("text", ""));
                    } else {
                        id = SyncRecord.KIND_PEOPLE + ":"
                                + SyncRecord.sha1(
                                        e.optString("text",
                                                ""));
                    }
                    if (!id.equals(r.itemId)) {
                        out.put(e);
                    }
                }
                mem.put(group, out);
                AiMemory.save(ctx, mem);
                return true;
            }
            if (SyncRecord.KIND_TODO.equals(r.kind)) {
                SharedPreferences xp = ctx
                        .getSharedPreferences(
                                XinyuEnh.PREFS,
                                Context.MODE_PRIVATE);
                JSONArray a = new JSONArray(
                        xp.getString("todos", "[]"));
                JSONArray out = new JSONArray();
                String want = r.itemId.substring(
                        "todo:".length());
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.optJSONObject(i);
                    if (o != null && !want.equals(
                            o.optString("id", ""))) {
                        out.put(o);
                    }
                }
                xp.edit().putString("todos",
                        out.toString()).apply();
                return true;
            }
            if (SyncRecord.KIND_PREFS.equals(r.kind)) {
                List<JSONObject> pts =
                        SelfSupplement.allPoints(ctx);
                String want = r.itemId.substring(
                        "pref:".length());
                List<JSONObject> out = new ArrayList<>();
                for (JSONObject p : pts) {
                    if (!want.equals(
                            p.optString("id", ""))) {
                        out.add(p);
                    }
                }
                SelfSupplement.replacePoints(ctx, out);
                return true;
            }
            if (r.itemId.startsWith(
                    SyncRecord.KIND_PEOPLE + ":ov:")) {
                String key = r.itemId.substring(
                        (SyncRecord.KIND_PEOPLE + ":ov:")
                                .length());
                ctx.getSharedPreferences(XinyuEnh.PREFS,
                        Context.MODE_PRIVATE).edit()
                        .putString(key, "[]").apply();
                return true;
            }
        } catch (Throwable t) {
            FileLog.i("MultiSync deleteLocal err "
                    + t.getClass().getSimpleName());
        }
        return false;
    }

    /** 把一条远端记录写进本地（按 id 覆盖/新
     * 增）。 */
    private static boolean writeLocal(Context ctx,
            SyncRecord r, String payload) {
        try {
            if (SyncRecord.KIND_MEMORY.equals(r.kind)
                    || SyncRecord.KIND_PEOPLE.equals(
                            r.kind)) {
                if (r.itemId.startsWith(
                        SyncRecord.KIND_PEOPLE + ":ov:")) {
                    String key = r.itemId.substring(
                            (SyncRecord.KIND_PEOPLE
                                    + ":ov:").length());
                    ctx.getSharedPreferences(
                            XinyuEnh.PREFS,
                            Context.MODE_PRIVATE).edit()
                            .putString(key, payload)
                            .apply();
                    return true;
                }
                JSONObject mem = AiMemory.load(ctx);
                String group = SyncRecord.KIND_MEMORY
                        .equals(r.kind)
                                ? groupOfMemoryId(r.itemId)
                                : "people";
                JSONArray a = mem.optJSONArray(group);
                if (a == null) {
                    a = new JSONArray();
                    mem.put(group, a);
                }
                JSONObject e = new JSONObject(payload);
                // v1316: 远端来的标题可能还嵌着旧后缀
                // （对方没升 v1316）——先归一化再比对，
                // 按归一化标题匹配本地条目，免得旧后缀
                // 标题当新条目复活成重复。
                if (SyncRecord.KIND_MEMORY.equals(r.kind)) {
                    e.put("text", XinyuEnh.normTitle(
                            e.optString("text", "")));
                }
                boolean found = false;
                for (int i = 0; i < a.length(); i++) {
                    JSONObject cur = a.optJSONObject(i);
                    if (cur == null) {
                        continue;
                    }
                    String id;
                    if (SyncRecord.KIND_MEMORY.equals(
                            r.kind)) {
                        id = SyncRecord.memoryId(group,
                                cur.optString("text", ""));
                    } else {
                        id = SyncRecord.KIND_PEOPLE + ":"
                                + SyncRecord.sha1(
                                        cur.optString(
                                                "text",
                                                ""));
                    }
                    if (id.equals(r.itemId)) {
                        a.put(i, e);
                        found = true;
                        break;
                    }
                    // v1316: 归一化标题相同即同一条
                    // （后缀形式不同也算同一条）；since
                    // 取新的一方，shopKey/sub 缺的补。
                    if (SyncRecord.KIND_MEMORY.equals(
                            r.kind)
                            && XinyuEnh.normTitle(
                                    cur.optString("text", ""))
                                    .equals(e.optString(
                                            "text", ""))) {
                        String os = cur.optString("since",
                                "");
                        String ns = e.optString("since",
                                "");
                        e.put("since", ns.compareTo(os) > 0
                                ? ns : os);
                        if (!e.has("shopKey")
                                && cur.has("shopKey")) {
                            e.put("shopKey", cur.optString(
                                    "shopKey", ""));
                        }
                        if (!e.has("sub") && cur.has("sub")) {
                            e.put("sub", cur.optString(
                                    "sub", ""));
                        }
                        String oldText = cur.optString(
                                "text", "");
                        a.put(i, e);
                        XinyuEnh.moveMeta(ctx, group,
                                oldText,
                                e.optString("text", ""));
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    a.put(e);
                }
                AiMemory.save(ctx, mem);
                return true;
            }
            if (SyncRecord.KIND_TODO.equals(r.kind)) {
                SharedPreferences xp = ctx
                        .getSharedPreferences(
                                XinyuEnh.PREFS,
                                Context.MODE_PRIVATE);
                JSONArray a = new JSONArray(
                        xp.getString("todos", "[]"));
                JSONObject o = new JSONObject(payload);
                String want = r.itemId.substring(
                        "todo:".length());
                boolean found = false;
                for (int i = 0; i < a.length(); i++) {
                    JSONObject cur = a.optJSONObject(i);
                    if (cur != null && want.equals(
                            cur.optString("id", ""))) {
                        a.put(i, o);
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    a.put(o);
                }
                xp.edit().putString("todos",
                        a.toString()).apply();
                return true;
            }
            if (SyncRecord.KIND_PREFS.equals(r.kind)) {
                JSONObject p = new JSONObject(payload);
                // v1316: 本机已并成一份——远端来的旧学点
                // 不再进 points 账，直接并进记忆本；垃
                // 圾短语不并；对方已停推的也记停推。
                if (SelfSupplement.isMigrated1316(ctx)) {
                    String text = p.optString("text", "");
                    if (!text.isEmpty()
                            && !SelfSupplement.isRejectedText(
                                    ctx, text)) {
                        if ("retired".equals(p.optString(
                                "status", ""))) {
                            SelfSupplement.markStoppedText(
                                    ctx,
                                    XinyuEnh.canonicalHabitTitle(
                                            text, p.optString(
                                                    "sub",
                                                    "")));
                        }
                        XinyuEnh.mergePointIntoMemory(ctx, p);
                    }
                    return true;
                }
                List<JSONObject> pts =
                        SelfSupplement.allPoints(ctx);
                String want = r.itemId.substring(
                        "pref:".length());
                boolean found = false;
                for (int i = 0; i < pts.size(); i++) {
                    if (want.equals(pts.get(i).optString(
                            "id", ""))) {
                        pts.set(i, p);
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    // v1315: 按原文去重——远端来的点与
                    // 本地已有点同文（id 不同，多是云
                    // 上重复拉回），不另起一条：证据相
                    // 加、来源并集、转正取并、最近取新。
                    String text = p.optString("text", "");
                    boolean merged = false;
                    if (!text.isEmpty()) {
                        for (int i = 0; i < pts.size();
                                i++) {
                            JSONObject q = pts.get(i);
                            if (!text.equals(q.optString(
                                    "text", ""))) {
                                continue;
                            }
                            q.put("evidence",
                                    q.optInt("evidence", 0)
                                            + p.optInt(
                                                    "evidence",
                                                    0));
                            org.json.JSONArray sa = q
                                    .optJSONArray("sources");
                            org.json.JSONArray sb = p
                                    .optJSONArray("sources");
                            if (sa == null) {
                                sa = new org.json
                                        .JSONArray();
                            }
                            if (sb != null) {
                                for (int k = 0;
                                        k < sb.length();
                                        k++) {
                                    String s = sb
                                            .optString(k);
                                    boolean has = false;
                                    for (int m = 0;
                                            m < sa.length();
                                            m++) {
                                        if (s.equals(sa
                                                .optString(
                                                        m))) {
                                            has = true;
                                            break;
                                        }
                                    }
                                    if (!has) sa.put(s);
                                }
                            }
                            q.put("sources", sa);
                            if (p.optLong("lastSeen", 0)
                                    > q.optLong("lastSeen",
                                            0)) {
                                q.put("lastSeen",
                                        p.optLong(
                                                "lastSeen",
                                                0));
                            }
                            if ("confirmed".equals(
                                    p.optString(
                                            "status", ""))) {
                                q.put("status",
                                        "confirmed");
                            }
                            merged = true;
                            FileLog.i("MultiSync prefs"
                                    + " merge text=" + text);
                            break;
                        }
                    }
                    if (!merged) {
                        pts.add(p);
                    }
                }
                SelfSupplement.replacePoints(ctx, pts);
                return true;
            }
        } catch (Throwable t) {
            FileLog.i("MultiSync writeLocal err "
                    + t.getClass().getSimpleName());
        }
        return false;
    }

    /** 记忆本 itemId（memory:<组>:<sha1>）里
     * 的组名。 */
    private static String groupOfMemoryId(String id) {
        try {
            String rest = id.substring(
                    "memory:".length());
            int i = rest.indexOf(':');
            if (i > 0) {
                return rest.substring(0, i);
            }
        } catch (Throwable ignored) {
        }
        return "pending";
    }

    // ---------- 同步一次 ----------

    /** 立即同步：推本地改动、拉远端改动。回调
     * 在后台线程跑，调用方自己切 UI 线程。 */
    public static void syncNow(final Context ctx,
            final SyncCallback cb) {
        final SyncProvider prov = providerFor(ctx);
        if (prov == null) {
            if (cb != null) {
                cb.onError("先打开同步总开关");
            }
            return;
        }
        if (contentOnCount(ctx) == 0) {
            if (cb != null) {
                cb.onError("四项内容都关着，不会同步东西");
            }
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                runSync(ctx, prov, cb);
            }
        }, "multisync-run").start();
    }

    private static void runSync(Context ctx,
            SyncProvider prov, SyncCallback cb) {
        final Context app = ctx.getApplicationContext();
        JSONObject st;
        List<SyncRecord> toPush;
        synchronized (STATE_LOCK) {
            st = loadState();
            toPush = diffToPush(app,
                    collectLocal(app), st);
            saveState(st);
        }
        final long sinceMs = st.optLong("lastPullMs", 0);
        final List<SyncRecord> pushList = toPush;
        final StringBuilder err = new StringBuilder();
        final int[] pushed = {0};
        final int[] pulled = {0};
        final int[] applied = {0};
        final CountDownLatch done = new CountDownLatch(1);
        if (!pushList.isEmpty()) {
            prov.push(app, pushList,
                    new SyncProvider.Callback() {
                        @Override
                        public void onOk(
                                List<SyncRecord> ok) {
                            pushed[0] = ok.size();
                            synchronized (STATE_LOCK) {
                                JSONObject s2 = loadState();
                                notePushed(s2, ok);
                                saveState(s2);
                            }
                            doPull();
                        }

                        @Override
                        public void onError(String why) {
                            err.append("推不上去：").append(
                                    why);
                            doPull();
                        }

                        private void doPull() {
                            prov.pull(app, sinceMs,
                                    new SyncProvider
                                            .Callback() {
                                        @Override
                                        public void onOk(
                                                List<SyncRecord> rs) {
                                            pulled[0] =
                                                    rs.size();
                                            applied[0] =
                                                    applyRemote(
                                                            app,
                                                            rs);
                                            finish();
                                        }

                                        @Override
                                        public void onError(
                                                String why) {
                                            if (err.length()
                                                    > 0) {
                                                err.append("；");
                                            }
                                            err.append(
                                                    "拉不下来：")
                                                    .append(
                                                            why);
                                            finish();
                                        }

                                        private void finish() {
                                            synchronized (
                                                    STATE_LOCK) {
                                                JSONObject s3 =
                                                        loadState();
                                                try {
                                                    s3.put(
                                                            "lastPullMs",
                                                            System.currentTimeMillis());
                                                    s3.put(
                                                            "lastSyncAt",
                                                            System.currentTimeMillis());
                                                    s3.put(
                                                            "lastSyncStatus",
                                                            "ok");
                                                    s3.put(
                                                            "lastSyncErr",
                                                            err.toString());
                                                } catch (Throwable ignored) {
                                                }
                                                saveState(
                                                        s3);
                                            }
                                            FileLog.i(
                                                    "MultiSync done pushed="
                                                            + pushed[0]
                                                            + " pulled="
                                                            + pulled[0]
                                                            + " applied="
                                                            + applied[0]
                                                            + (err.length()
                                                                    > 0
                                                                            ? " err="
                                                                                    + err
                                                                            : ""));
                                            if (cb != null) {
                                                if (err.length()
                                                        == 0) {
                                                    cb.onOk(
                                                            "已同步 · 推 "
                                                                    + pushed[0]
                                                                    + " 条，拉 "
                                                                    + pulled[0]
                                                                    + " 条");
                                                } else {
                                                    cb.onError(
                                                            err.toString());
                                                }
                                            }
                                            done.countDown();
                                        }
                                    });
                        }
                    });
        } else {
            prov.pull(app, sinceMs,
                    new SyncProvider.Callback() {
                        @Override
                        public void onOk(
                                List<SyncRecord> rs) {
                            pulled[0] = rs.size();
                            applied[0] = applyRemote(app,
                                    rs);
                            finish();
                        }

                        @Override
                        public void onError(String why) {
                            err.append("拉不下来：")
                                    .append(why);
                            finish();
                        }

                        private void finish() {
                            synchronized (STATE_LOCK) {
                                JSONObject s3 = loadState();
                                try {
                                    s3.put("lastPullMs",
                                            System.currentTimeMillis());
                                    s3.put("lastSyncAt",
                                            System.currentTimeMillis());
                                    s3.put("lastSyncStatus",
                                            "ok");
                                    s3.put("lastSyncErr",
                                            err.toString());
                                } catch (Throwable ignored) {
                                }
                                saveState(s3);
                            }
                            FileLog.i("MultiSync done "
                                    + "pushed=0 pulled="
                                    + pulled[0]
                                    + " applied="
                                    + applied[0]
                                    + (err.length() > 0
                                            ? " err=" + err
                                            : ""));
                            if (cb != null) {
                                if (err.length() == 0) {
                                    cb.onOk("已同步 · 拉 "
                                            + pulled[0]
                                            + " 条");
                                } else {
                                    cb.onError(
                                            err.toString());
                                }
                            }
                            done.countDown();
                        }
                    });
        }
        try {
            done.await(120, TimeUnit.SECONDS);
        } catch (Throwable ignored) {
        }
    }

    /** 打开 App 时的静默同步：同步开着、且距
     * 上次超 30 分钟才跑，不打扰。 */
    public static void maybeAutoSync(Context ctx) {
        if (providerFor(ctx) == null) {
            return;
        }
        if (contentOnCount(ctx) == 0) {
            return;
        }
        long at = lastSyncAt();
        if (System.currentTimeMillis() - at
                < AUTO_SYNC_GAP_MS) {
            return;
        }
        syncNow(ctx, null);
    }

    // ---------- 局域网传输 ----------

    /** 局域网那路：复用 LanSync 的 UDP 发现 +
     * TCP 长连；push 是尽力发（对端拉时会补
     * 齐），pull 是带 id 的请求/响应（8 秒超
     * 时）。信任模型与通知同步同款：同一 WiFi
     * + 局域网开着，不另设口令（待定项）。 */
    public static final class LanProvider
            implements SyncProvider {
        @Override
        public String id() {
            return "lan";
        }

        @Override
        public String displayName() {
            return "局域网 · 同一 WiFi";
        }

        private List<String> onlinePeers(Context ctx) {
            List<String> out = new ArrayList<>();
            try {
                for (String[] row : LanSync.peersForUi(
                        ctx)) {
                    if ("self".equals(row[0])) {
                        continue;
                    }
                    if ("1".equals(row[2])) {
                        out.add(row[0]);
                    }
                }
            } catch (Throwable ignored) {
            }
            return out;
        }

        @Override
        public void push(final Context ctx,
                final List<SyncRecord> records,
                final Callback cb) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    List<String> peers =
                            onlinePeers(ctx);
                    if (peers.isEmpty()) {
                        cb.onError(
                                "同一 WiFi 下没有发现其他设备");
                        return;
                    }
                    // 分块发，每块约 150KB（LanSync
                    // 单行上限 1MB，留足余量）。
                    List<JSONArray> chunks = new ArrayList<>();
                    JSONArray cur = new JSONArray();
                    int curBytes = 0;
                    for (SyncRecord r : records) {
                        try {
                            JSONObject j = r.toJson();
                            int len = j.toString().length();
                            if (cur.length() > 0
                                    && curBytes + len
                                            > 150000) {
                                chunks.add(cur);
                                cur = new JSONArray();
                                curBytes = 0;
                            }
                            cur.put(j);
                            curBytes += len;
                        } catch (Throwable ignored) {
                        }
                    }
                    if (cur.length() > 0) {
                        chunks.add(cur);
                    }
                    int sent = 0;
                    for (String peer : peers) {
                        for (JSONArray chunk : chunks) {
                            try {
                                JSONObject m =
                                        new JSONObject();
                                m.put("multiSync", 1);
                                m.put("kind", "push");
                                m.put("records", chunk);
                                if (LanSync.sendToPeer(peer,
                                        m)) {
                                    sent++;
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                    FileLog.i("MultiSync lan push "
                            + "peers=" + peers.size()
                            + " chunks=" + chunks.size()
                            + " sent=" + sent);
                    if (sent > 0) {
                        cb.onOk(records);
                    } else {
                        cb.onError("发不出去（对端断了）");
                    }
                }
            }, "multisync-lan-push").start();
        }

        @Override
        public void pull(final Context ctx,
                final long sinceMs, final Callback cb) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    List<String> peers =
                            onlinePeers(ctx);
                    if (peers.isEmpty()) {
                        cb.onError(
                                "同一 WiFi 下没有发现其他设备");
                        return;
                    }
                    Map<String, SyncRecord> merged =
                            new HashMap<>();
                    for (String peer : peers) {
                        String id = UUID.randomUUID()
                                .toString();
                        final CountDownLatch latch =
                                new CountDownLatch(1);
                        final List<SyncRecord> got =
                                new ArrayList<>();
                        PENDING.put(id,
                                new PendingPull(latch,
                                        got));
                        try {
                            JSONObject m = new JSONObject();
                            m.put("multiSync", 1);
                            m.put("kind", "pullReq");
                            m.put("id", id);
                            m.put("sinceMs", sinceMs);
                            LanSync.sendToPeer(peer, m);
                            latch.await(8,
                                    TimeUnit.SECONDS);
                        } catch (Throwable ignored) {
                        } finally {
                            PENDING.remove(id);
                        }
                        for (SyncRecord r : got) {
                            SyncRecord old = merged.get(
                                    r.itemId);
                            if (old == null
                                    || r.updatedAt
                                            > old.updatedAt) {
                                merged.put(r.itemId, r);
                            }
                        }
                    }
                    FileLog.i("MultiSync lan pull got="
                            + merged.size() + " peers="
                            + peers.size());
                    cb.onOk(new ArrayList<>(merged
                            .values()));
                }
            }, "multisync-lan-pull").start();
        }
    }

    // ---------- 局域网收到那端 ----------

    private static final class PendingPull {
        final CountDownLatch latch;
        final List<SyncRecord> got;

        PendingPull(CountDownLatch latch,
                List<SyncRecord> got) {
            this.latch = latch;
            this.got = got;
        }
    }

    private static final ConcurrentHashMap<String, PendingPull>
            PENDING = new ConcurrentHashMap<>();

    /** 挂到 LanSync.syncExtHandler 上（NotificationService
     * 里随 CfgShare.attach 一起挂）。收到 push
     * 就地合并；收到 pullReq 回自己 since 之后
     * 的改动（走同一条连接回）；收到 pullResp
     * 完成等待中的拉取。 */
    public static void attachLan(final Context ctx) {
        try {
            LanSync.syncExtHandler =
                    new LanSync.ExtHandler() {
                        @Override
                        public void onLine(String from,
                                JSONObject o,
                                LanSync.ExtSend send) {
                            handleLanLine(ctx, from, o,
                                    send);
                        }
                    };
        } catch (Throwable t) {
            FileLog.i("MultiSync attachLan err "
                    + t.getClass().getSimpleName());
        }
    }

    private static void handleLanLine(final Context ctx,
            String from, JSONObject m,
            final LanSync.ExtSend send) {
        try {
            String kind = m.optString("kind", "");
            final Context app =
                    ctx.getApplicationContext();
            if ("push".equals(kind)) {
                JSONArray a = m.optJSONArray("records");
                if (a == null) {
                    return;
                }
                List<SyncRecord> rs = new ArrayList<>();
                for (int i = 0; i < a.length(); i++) {
                    SyncRecord r = SyncRecord.fromJson(
                            a.optJSONObject(i));
                    if (r != null) {
                        rs.add(r);
                    }
                }
                if (!rs.isEmpty()) {
                    final List<SyncRecord> recs = rs;
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            applyRemote(app, recs);
                        }
                    }, "multisync-lan-apply").start();
                }
            } else if ("pullReq".equals(kind)) {
                final String id = m.optString("id", "");
                final long sinceMs = m.optLong("sinceMs",
                        0);
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            JSONObject st = loadState();
                            List<SyncRecord> changed =
                                    diffToPush(app,
                                            collectLocal(
                                                    app),
                                            st);
                            List<SyncRecord> fresh =
                                    new ArrayList<>();
                            for (SyncRecord r : changed) {
                                if (r.updatedAt
                                        > sinceMs) {
                                    fresh.add(r);
                                }
                            }
                            JSONObject resp =
                                    new JSONObject();
                            resp.put("multiSync", 1);
                            resp.put("kind", "pullResp");
                            resp.put("id", id);
                            JSONArray arr = new JSONArray();
                            for (SyncRecord r : fresh) {
                                arr.put(r.toJson());
                            }
                            resp.put("records", arr);
                            send.send(resp);
                        } catch (Throwable t) {
                            FileLog.i("MultiSync lan "
                                    + "pullReq err "
                                    + t.getClass()
                                            .getSimpleName());
                        }
                    }
                }, "multisync-lan-serve").start();
            } else if ("pullResp".equals(kind)) {
                String id = m.optString("id", "");
                PendingPull p = PENDING.get(id);
                if (p == null) {
                    return;
                }
                JSONArray a = m.optJSONArray("records");
                if (a != null) {
                    for (int i = 0; i < a.length(); i++) {
                        SyncRecord r = SyncRecord.fromJson(
                                a.optJSONObject(i));
                        if (r != null) {
                            p.got.add(r);
                        }
                    }
                }
                p.latch.countDown();
            }
        } catch (Throwable t) {
            FileLog.i("MultiSync lan line err "
                    + t.getClass().getSimpleName());
        }
    }
}
