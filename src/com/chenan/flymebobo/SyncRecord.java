package com.chenan.flymebobo;

import org.json.JSONObject;

import java.security.MessageDigest;

/** v1307 多端同步：一条同步记录。
 * 四项同步内容（预览定版：记忆本 / 待办 / 按人记
 * 事 / 喜好）共用这一份记录模型，局域网传输走
 * 它，合并口径只此一处。
 * itemId 是跨端稳定的派生键（本地条目本身没有
 * 全局唯一 ID——记忆本只有 text+since、喜好只
 * 有 ssp+时间戳——所以键由内容派生，见各 id 方
 * 法）；updatedAt 是内容时间（记忆本取 since、
 * 待办取 createdAt、按人取 lastTs、喜好取
 * lastSeen/createdAt），本地改动后由引擎按指
 * 纹变化重写为当前时间。 */
public final class SyncRecord {

    public static final String KIND_MEMORY = "memory";
    public static final String KIND_TODO = "todo";
    public static final String KIND_PEOPLE = "people";
    public static final String KIND_PREFS = "prefs";

    public String kind = "";
    public String itemId = "";
    public long updatedAt;
    public String payload = "";
    public boolean deleted;
    public String deviceId = "";
    public String objectId = "";

    public SyncRecord() {
    }

    public SyncRecord(String kind, String itemId,
            long updatedAt, String payload) {
        this.kind = kind;
        this.itemId = itemId;
        this.updatedAt = updatedAt;
        this.payload = payload == null ? "" : payload;
    }

    /** 记忆本条目键：组 + 文本 SHA-1（文本是条
     * 目的唯一稳定内容；since 只有日期、会随纠
     * 正变，不做键）。 */
    public static String memoryId(String group,
            String text) {
        return KIND_MEMORY + ":" + group + ":"
                + sha1(text == null ? "" : text);
    }

    /** 待办键：待办自带 id（XinyuPeopleTodo.Todo.id）。 */
    public static String todoId(String id) {
        return KIND_TODO + ":" + (id == null ? "" : id);
    }

    /** 按人记事键：人名是自然键（同名多条合并为
     * 一个 Person，见 XinyuPeopleTodo）。 */
    public static String peopleId(String name) {
        return KIND_PEOPLE + ":" + (name == null ? ""
                : name.trim());
    }

    /** 喜好键：喜好点自带 id（SelfSupplement Point.id，
     * "ssp"+时间戳）。 */
    public static String prefId(String id) {
        return KIND_PREFS + ":" + (id == null ? "" : id);
    }

    /** 内容指纹：本地改动检测用（指纹变了 = 条
     * 目被改过，引擎把 updatedAt 重写为现在）。 */
    public String fingerprint() {
        return sha1(kind + "|" + itemId + "|" + payload);
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("kind", kind);
            o.put("itemId", itemId);
            o.put("updatedAt", updatedAt);
            o.put("payload", payload);
            o.put("deleted", deleted);
            o.put("deviceId", deviceId);
            if (objectId != null && !objectId.isEmpty()) {
                o.put("objectId", objectId);
            }
        } catch (Throwable ignored) {
        }
        return o;
    }

    public static SyncRecord fromJson(JSONObject o) {
        if (o == null) {
            return null;
        }
        SyncRecord r = new SyncRecord();
        r.kind = o.optString("kind", "");
        r.itemId = o.optString("itemId", "");
        r.updatedAt = o.optLong("updatedAt", 0);
        r.payload = o.optString("payload", "");
        r.deleted = o.optBoolean("deleted", false);
        r.deviceId = o.optString("deviceId", "");
        r.objectId = o.optString("objectId", "");
        if (r.kind.isEmpty() || r.itemId.isEmpty()) {
            return null;
        }
        return r;
    }

    public static String sha1(String s) {
        try {
            MessageDigest md = MessageDigest
                    .getInstance("SHA-1");
            byte[] d = md.digest(s.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) {
                int v = b & 0xFF;
                if (v < 16) {
                    sb.append('0');
                }
                sb.append(Integer.toHexString(v));
            }
            return sb.toString();
        } catch (Throwable t) {
            return Integer.toHexString(
                    s == null ? 0 : s.hashCode());
        }
    }
}
