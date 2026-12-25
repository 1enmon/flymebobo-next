package com.chenan.flymebobo;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** v1364: 账本核验队列 + 待确认存量（核验队与
 * 待确认各一本 prefs，存量与 SelfSupplement 的
 * pendingJudge 同款加密 JSON 数组，见
 * SelfSupplement.savePending）。
 *
 * 队里是本地识别完、等 AI 校验的候选；待确认
 * 里是 AI 判完说不清的（商家/平台原文里没有、
 * 或 AI 没回/超时），等 wei 在账本页点一下再
 * 进账——待确认的不算进本月金额（它还没进账
 * 本）。旧的垃圾店名条目不在这两本里（它们已
 * 在账本里，账本页另列出来等他确认了再改）。
 *
 * 队里条目超过 7 天没被 AI 校验就丢掉（日志
 * 留痕），不无限攒；待确认不设过期（等他开账
 * 本页处理），只 cap 100 条、超了丢最旧的。 */
public final class LedgerVerify {

    public static final String PREFS =
            "flymebobo_ledger_verify";
    private static final String KEY_QUEUE = "queue";
    private static final String KEY_PENDING = "pending";
    private static final int MAX_QUEUE = 200;
    private static final int MAX_PENDING = 100;
    private static final long QUEUE_TTL_MS =
            7L * 86400000L;

    private LedgerVerify() {
    }

    /** 从本地识别结果拼核验队条目。id = 通知到
     * 时 + 金额分（同一通知只进一次队：id 相同
     * 的重复入队直接拦下）。 */
    public static JSONObject itemFromLocal(
            LedgerNotify.Local loc, String pkg,
            String label, String title, String text,
            long notifyTs) {
        try {
            JSONObject o = new JSONObject();
            o.put("id", notifyTs + "-"
                    + Math.round(loc.amount * 100));
            o.put("pkg", pkg == null ? "" : pkg);
            o.put("label", label == null ? "" : label);
            o.put("title", title == null ? "" : title);
            o.put("text", text == null ? "" : text);
            o.put("notifyTs", notifyTs);
            o.put("amount", loc.amount);
            o.put("amountText", loc.amountText);
            o.put("shop", loc.shop);
            o.put("shopBad", loc.shopBad);
            o.put("shopPlaceholder",
                    loc.shopPlaceholder);
            o.put("pay", loc.pay);
            o.put("payTimeMs", loc.payTimeMs);
            o.put("payTimeMissing", loc.payTimeMissing);
            o.put("kind", loc.kind);
            o.put("refund", loc.refund);
            o.put("category", loc.category);
            o.put("src", loc.src);
            o.put("status", loc.status);
            o.put("reason", loc.reason);
            o.put("enqueuedAt",
                    System.currentTimeMillis());
            return o;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static List<JSONObject> loadList(Context ctx,
            String key) {
        List<JSONObject> out = new ArrayList<>();
        if (ctx == null) return out;
        try {
            SharedPreferences p = ctx.getSharedPreferences(
                    PREFS, Context.MODE_PRIVATE);
            String enc = p.getString(key, "");
            if (enc == null || enc.isEmpty()) return out;
            String plain = AiKey.decrypt(enc);
            if (plain == null || plain.isEmpty()) {
                return out;
            }
            JSONArray a = new JSONArray(plain);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o != null) out.add(o);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static void saveList(Context ctx, String key,
            List<JSONObject> q) {
        if (ctx == null) return;
        try {
            JSONArray a = new JSONArray();
            for (JSONObject o : q) a.put(o);
            String enc = AiKey.encrypt(a.toString());
            ctx.getSharedPreferences(PREFS,
                    Context.MODE_PRIVATE).edit()
                    .putString(key, enc).apply();
        } catch (Throwable ignored) {
        }
    }

    /** 入核验队。同一 id 已在队里时不重复入（返
     * 回 false，调用方不记日志、不重复触发核验）。 */
    public static boolean enqueue(Context ctx,
            JSONObject item) {
        if (ctx == null || item == null) return false;
        try {
            List<JSONObject> q = loadList(ctx, KEY_QUEUE);
            String id = item.optString("id", "");
            for (JSONObject o : q) {
                if (id.equals(o.optString("id", ""))) {
                    return false;
                }
            }
            q.add(item);
            while (q.size() > MAX_QUEUE) q.remove(0);
            saveList(ctx, KEY_QUEUE, q);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 取队头 n 条（不移除；核验完由调用方按结
     * 果逐条移走）。超 7 天的先清掉（日志留痕）。 */
    public static List<JSONObject> peekQueue(Context ctx,
            int n) {
        List<JSONObject> out = new ArrayList<>();
        if (ctx == null) return out;
        try {
            List<JSONObject> q = loadList(ctx, KEY_QUEUE);
            long now = System.currentTimeMillis();
            boolean pruned = false;
            for (int i = q.size() - 1; i >= 0; i--) {
                long at = q.get(i).optLong("enqueuedAt", 0);
                if (at > 0 && now - at > QUEUE_TTL_MS) {
                    q.remove(i);
                    pruned = true;
                }
            }
            if (pruned) {
                saveList(ctx, KEY_QUEUE, q);
                FileLog.i("LedgerNotify verify queue"
                        + " expired pruned");
            }
            for (int i = 0; i < q.size() && out.size() < n;
                    i++) {
                out.add(q.get(i));
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    public static void removeFromQueue(Context ctx,
            String id) {
        if (ctx == null || id == null) return;
        try {
            List<JSONObject> q = loadList(ctx, KEY_QUEUE);
            boolean changed = false;
            for (int i = q.size() - 1; i >= 0; i--) {
                if (id.equals(q.get(i).optString("id", ""))) {
                    q.remove(i);
                    changed = true;
                }
            }
            if (changed) saveList(ctx, KEY_QUEUE, q);
        } catch (Throwable ignored) {
        }
    }

    /** 进待确认（AI 说不清、或 AI 没回/超时）。
     * reason 写清为什么待确认（ai-no-reply /
     * shop-unknown / pay-unknown 等）。 */
    public static void toPending(Context ctx,
            JSONObject item, String reason) {
        if (ctx == null || item == null) return;
        try {
            item.put("pendingReason",
                    reason == null ? "" : reason);
            item.put("pendingAt",
                    System.currentTimeMillis());
            List<JSONObject> q = loadList(ctx, KEY_PENDING);
            String id = item.optString("id", "");
            for (JSONObject o : q) {
                if (id.equals(o.optString("id", ""))) {
                    return;
                }
            }
            q.add(item);
            while (q.size() > MAX_PENDING) q.remove(0);
            saveList(ctx, KEY_PENDING, q);
        } catch (Throwable ignored) {
        }
    }

    public static List<JSONObject> pendingItems(
            Context ctx) {
        return loadList(ctx, KEY_PENDING);
    }

    /** 取出一条待确认（并从存量里删掉）——账本
     * 页“确认记账”用；取不到返回 null。 */
    public static JSONObject takePending(Context ctx,
            String id) {
        if (ctx == null || id == null) return null;
        try {
            List<JSONObject> q = loadList(ctx, KEY_PENDING);
            for (int i = 0; i < q.size(); i++) {
                if (id.equals(q.get(i).optString("id", ""))) {
                    JSONObject o = q.remove(i);
                    saveList(ctx, KEY_PENDING, q);
                    return o;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 丢弃一条待确认（账本页“丢弃”用）。 */
    public static void removePending(Context ctx,
            String id) {
        if (ctx == null || id == null) return;
        try {
            List<JSONObject> q = loadList(ctx, KEY_PENDING);
            boolean changed = false;
            for (int i = q.size() - 1; i >= 0; i--) {
                if (id.equals(q.get(i).optString("id", ""))) {
                    q.remove(i);
                    changed = true;
                }
            }
            if (changed) saveList(ctx, KEY_PENDING, q);
        } catch (Throwable ignored) {
        }
    }
}
