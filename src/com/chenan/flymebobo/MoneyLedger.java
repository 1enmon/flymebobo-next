package com.chenan.flymebobo;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** v1246: 支出 / 收入各记一本单独的账（wei 定，
* 存储分册口径）——支出一本 flymebobo_expense、
* 收入一本 flymebobo_income，各自一个 prefs 文
* 件、各自一个键，不跟「常买」习惯混在一起，也
* 不跟记忆本其他条目混在一起。两本账都只由台账
* 扫描（MorningReceiver.scanLedgers）这一个入口
* 写，不存在多入口整表回写冲账。美团点外卖付款
* 金额进支出账；收入账先建账备着（v1246 未接任
* 何自动收入信号，收入自动识别不在本轮范围）。
* 条目：{amount, amountText, shop, date, ts, src}；
* 同一 ts+金额+店名去重，迁移重跑不重复记。 */
public final class MoneyLedger {

    public static final String EXPENSE_PREFS =
            "flymebobo_expense";
    public static final String INCOME_PREFS =
            "flymebobo_income";
    private static final String EXPENSE_KEY =
            "expenseLedger";
    private static final String INCOME_KEY =
            "incomeLedger";

    public static final class Entry {
        public double amount;
        public String amountText = "";
        public String shop = "";
        public String date = "";
        public long ts;
        public String src = "";
        // v1248: 两维同存——支出：渠道 + 用途 + 周期
        // 字段；收入：渠道 + 类型（purpose 存类型）。
        // 老条目缺字段时读作空串，展示侧按规则现派生。
        public String channel = "";
        public String purpose = "";
        public String period = "";
    }

    private MoneyLedger() {
    }

    /** 两本账建账：文件不存在时写空数组占位，
     * 账本从此存在（收入账 v1246 暂无自动信号，
     * 先建空账备着）。 */
    public static void ensureBooks(Context ctx) {
        try {
            SharedPreferences e = ctx.getSharedPreferences(
                    EXPENSE_PREFS, Context.MODE_PRIVATE);
            if (!e.contains(EXPENSE_KEY)) {
                e.edit().putString(EXPENSE_KEY, "[]")
                        .apply();
            }
            SharedPreferences i = ctx.getSharedPreferences(
                    INCOME_PREFS, Context.MODE_PRIVATE);
            if (!i.contains(INCOME_KEY)) {
                i.edit().putString(INCOME_KEY, "[]")
                        .apply();
            }
        } catch (Throwable ignored) {
        }
    }

    private static JSONArray loadRaw(Context ctx,
            String prefsName, String key) {
        try {
            String s = ctx.getSharedPreferences(
                    prefsName, Context.MODE_PRIVATE)
                    .getString(key, "[]");
            return new JSONArray(s == null ? "[]" : s);
        } catch (Throwable t) {
            return new JSONArray();
        }
    }

    private static void saveRaw(Context ctx,
            String prefsName, String key, JSONArray a) {
        try {
            ctx.getSharedPreferences(
                    prefsName, Context.MODE_PRIVATE)
                    .edit().putString(key, a.toString())
                    .apply();
        } catch (Throwable ignored) {
        }
    }

    private static boolean record(Context ctx,
            String prefsName, String key, double amount,
            String amountText, String shop, long ts,
            String src, String channel, String purpose,
            String period) {
        try {
            if (amount <= 0 || ts <= 0) return false;
            JSONArray a = loadRaw(ctx, prefsName, key);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o != null
                        && o.optLong("ts", 0) == ts
                        && Math.abs(o.optDouble("amount", 0)
                                - amount) < 0.005
                        && (shop == null ? "" : shop)
                                .equals(o.optString(
                                        "shop", ""))) {
                    return false;
                }
            }
            JSONObject o = new JSONObject();
            o.put("amount", amount);
            o.put("amountText",
                    amountText == null ? "" : amountText);
            o.put("shop", shop == null ? "" : shop);
            o.put("date", new SimpleDateFormat(
                    "yyyy-MM-dd", Locale.US)
                    .format(new Date(ts)));
            o.put("ts", ts);
            o.put("src", src == null ? "" : src);
            o.put("channel", channel == null ? "" : channel);
            o.put("purpose", purpose == null ? "" : purpose);
            o.put("period", period == null ? "" : period);
            a.put(o);
            saveRaw(ctx, prefsName, key, a);
            FileLog.i("MoneyLedger record "
                    + prefsName + " amount=" + amount
                    + " shop=" + shop);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 记一笔支出（美团点外卖付款通知分流到此）。 */
    public static boolean recordExpense(Context ctx,
            double amount, String amountText, String shop,
            long ts, String src) {
        // v1248: 支出两维同存——渠道（来源应用）+
        // 用途（内容）+ 周期字段（每月固定/一次性）。
        String hay = (shop == null ? "" : shop)
                + " " + (amountText == null ? "" : amountText);
        return record(ctx, EXPENSE_PREFS, EXPENSE_KEY,
                amount, amountText, shop, ts, src,
                MemorySub.deriveExpenseChannel(src, shop),
                MemorySub.deriveExpensePurpose(hay),
                MemorySub.deriveExpensePeriod(hay));
    }

    /** 记一笔收入（v1246 未接自动信号，备着）。 */
    public static boolean recordIncome(Context ctx,
            double amount, String amountText, String shop,
            long ts, String src) {
        // v1248: 收入两维同存——类型 + 渠道。
        String hay = (shop == null ? "" : shop)
                + " " + (amountText == null ? "" : amountText)
                + " " + (src == null ? "" : src);
        return record(ctx, INCOME_PREFS, INCOME_KEY,
                amount, amountText, shop, ts, src,
                MemorySub.deriveIncomeChannel(src),
                MemorySub.deriveIncomeType(hay), "");
    }

    private static List<Entry> load(Context ctx,
            String prefsName, String key) {
        List<Entry> out = new ArrayList<>();
        try {
            JSONArray a = loadRaw(ctx, prefsName, key);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                Entry e = new Entry();
                e.amount = o.optDouble("amount", 0);
                e.amountText = o.optString("amountText", "");
                e.shop = o.optString("shop", "");
                e.date = o.optString("date", "");
                e.ts = o.optLong("ts", 0);
                e.src = o.optString("src", "");
                e.channel = o.optString("channel", "");
                e.purpose = o.optString("purpose", "");
                e.period = o.optString("period", "");
                out.add(e);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    public static List<Entry> expenses(Context ctx) {
        return load(ctx, EXPENSE_PREFS, EXPENSE_KEY);
    }

    public static List<Entry> incomes(Context ctx) {
        return load(ctx, INCOME_PREFS, INCOME_KEY);
    }
}
