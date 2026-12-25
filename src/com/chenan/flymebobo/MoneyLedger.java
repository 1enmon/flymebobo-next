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
* 同一 ts+金额+店名去重，迁移重跑不重复记。
*
* v1364（预览 zhang-ben-tong-zhi-he-yan-yu-lan）：
* 去重交给 AI 校验来判（金额、商家、付款时间
* 三项全部一样才叫重合），本地不再做机械比对，
* 5 分钟窗口与账单/聊天记录准源整件撤掉（勾账
* 单那条线 wei 2026-12-24 18:55 叫停，hook 文
* 件已删）。这里只留一道完全相同（金额到分 +
* 同一 ts + 同一店名）才拦的防重记守卫——同一
* 条流水线重复跑一遍也不会记两条；两条通知说
* 同一笔钱是不是重合，由 AI 定，不由这里定。
* AI 核验过的条目走 recordExpenseVerified /
* recordIncomeVerified，直接存 AI 定好的付款平
* 台（channel）与消费分类（purpose），不再现
* 派生。 */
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
        // v1366: shop 是不是平台名占位（通知里没
        // 店名、按发通知的平台填的）；老条目没有这
        // 个键，读作 false。
        public boolean shopPlaceholder = false;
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

    /** v1364: 只留一道完全相同才拦的防重记守卫——
     * 金额精确到分相同 + 同一 ts + 同一店名，才
     * 跳过不记（同一条流水线重复跑一遍也不会记
     * 两条）。两条通知说同一笔钱是不是重合，由
     * AI 校验定（金额、商家、付款时间三项全部一
     * 样才叫重合），不在这里机械比对。 */
    private static boolean record(Context ctx,
            String prefsName, String key, double amount,
            String amountText, String shop, long ts,
            String src, String channel, String purpose,
            String period) {
        return record(ctx, prefsName, key, amount,
                amountText, shop, ts, src, channel,
                purpose, period, false);
    }

    /** v1366: record 的占位旗版——shop 是平台名
     * 占位时把 shopPlaceholder 一起存进条目，
     * 供以后 AI 判重合时“留真店名”用；老条目没
     * 有这个键，读作 false。 */
    private static boolean record(Context ctx,
            String prefsName, String key, double amount,
            String amountText, String shop, long ts,
            String src, String channel, String purpose,
            String period, boolean shopPlaceholder) {
        try {
            if (amount <= 0 || ts <= 0) return false;
            JSONArray a = loadRaw(ctx, prefsName, key);
            String shopN = shop == null ? "" : shop;
            for (int i = a.length() - 1; i >= 0; i--) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                if (Math.abs(o.optDouble("amount", 0)
                        - amount) < 0.005
                        && o.optLong("ts", 0) == ts
                        && shopN.equals(
                                o.optString("shop", ""))) {
                    FileLog.i("MoneyLedger exact-dup skip "
                            + prefsName + " amount="
                            + amount + " shop=" + shop
                            + " src=" + src);
                    return false;
                }
            }
            JSONObject o = new JSONObject();
            o.put("amount", amount);
            o.put("amountText",
                    amountText == null ? "" : amountText);
            o.put("shop", shop == null ? "" : shop);
            o.put("shopPlaceholder", shopPlaceholder);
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

    /** 记一笔支出（v1364 前的三渠道通知/短信直接
     * 记这条；v1364 起统一管线只走
     * recordExpenseVerified，本地直接记的口子留
     * 着给待确认页“确认记账”与旧条目手工补记用）。 */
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

    /** v1364: 记一笔支出（AI 核验过的）——付款平
     * 台 channel 与消费分类 purpose 都由 AI 定好
     * 直接存，不再现派生（派生会把水电/物业错分
     * 到住房、还会把医疗/娱乐这俩预览没有的类
     * 带进来）。category 只会是 餐饮/出行/购物/
     * 生活/住房/其他 六类之一。 */
    public static boolean recordExpenseVerified(
            Context ctx, double amount, String amountText,
            String shop, long ts, String src,
            String channel, String purpose) {
        return recordExpenseVerified(ctx, amount,
                amountText, shop, ts, src, channel,
                purpose, false);
    }

    /** v1366: recordExpenseVerified 的占位旗版——
     * shop 是平台名占位时把旗一起存进条目。 */
    public static boolean recordExpenseVerified(
            Context ctx, double amount, String amountText,
            String shop, long ts, String src,
            String channel, String purpose,
            boolean shopPlaceholder) {
        String hay = (shop == null ? "" : shop)
                + " " + (amountText == null ? "" : amountText);
        return record(ctx, EXPENSE_PREFS, EXPENSE_KEY,
                amount, amountText, shop, ts, src,
                channel, purpose,
                MemorySub.deriveExpensePeriod(hay),
                shopPlaceholder);
    }

    /** 记一笔收入（v1364 前的三渠道入账通知/短
     * 信直接记这条；v1364 起统一管线只走
     * recordIncomeVerified）。 */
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

    /** v1364: 记一笔收入（AI 核验过的）——付款平
     * 台 channel 与收入类型 purpose 都由 AI/核验
     * 流程定好直接存（退款的 purpose 是「退款」，
     * 不改原支出，只另记一笔收入，退款分类跟原
     * 支出的分类走：原支出是什么类，这笔退款就
     * 在账页上跟那类挂钩显示——原支出那条不动）。 */
    public static boolean recordIncomeVerified(
            Context ctx, double amount, String amountText,
            String shop, long ts, String src,
            String channel, String purpose) {
        return recordIncomeVerified(ctx, amount,
                amountText, shop, ts, src, channel,
                purpose, false);
    }

    /** v1366: recordIncomeVerified 的占位旗版——
     * shop 是平台名占位时把旗一起存进条目。 */
    public static boolean recordIncomeVerified(
            Context ctx, double amount, String amountText,
            String shop, long ts, String src,
            String channel, String purpose,
            boolean shopPlaceholder) {
        return record(ctx, INCOME_PREFS, INCOME_KEY,
                amount, amountText, shop, ts, src,
                channel, purpose, "", shopPlaceholder);
    }

    /** v1364: 找最近 30 天内同金额（到分）的条目
     * ——AI 核验时当“可能重合”附给 AI 比对（只
     * 附可能重合的几条，不附整本账）。最近的在
     * 前，最多 limit 条。 */
    public static List<Entry> findSameAmount(
            Context ctx, double amount, boolean expense,
            int limit) {
        List<Entry> out = new ArrayList<>();
        try {
            List<Entry> all = expense
                    ? expenses(ctx) : incomes(ctx);
            long cut = System.currentTimeMillis()
                    - 30L * 86400000L;
            for (Entry e : all) {
                if (e.ts < cut) continue;
                if (Math.abs(e.amount - amount) < 0.005) {
                    out.add(e);
                }
            }
            out.sort((a, b) -> Long.compare(b.ts, a.ts));
            if (out.size() > limit) {
                return out.subList(0, limit);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** v1364: 改一条已在账本里的条目的店名（账本
     * 页“待确认的账”里旧垃圾店名人工纠正用）——
     * 按同一 ts + 同一金额（到分）定位，改第一
     * 条命中。返回是否改到了。 */
    public static boolean updateShop(Context ctx,
            boolean expense, long ts, double amount,
            String newShop) {
        try {
            String prefsName = expense
                    ? EXPENSE_PREFS : INCOME_PREFS;
            String key = expense ? EXPENSE_KEY : INCOME_KEY;
            JSONArray a = loadRaw(ctx, prefsName, key);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                if (o.optLong("ts", 0) == ts
                        && Math.abs(o.optDouble("amount", 0)
                                - amount) < 0.005) {
                    o.put("shop",
                            newShop == null ? "" : newShop);
                    // v1366: 人工改名后是真店名，占位
                    // 旗清掉（以后再判重合按真店名算）。
                    o.put("shopPlaceholder", false);
                    saveRaw(ctx, prefsName, key, a);
                    FileLog.i("MoneyLedger update-shop "
                            + prefsName + " amount=" + amount
                            + " shop=" + newShop);
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** v1364: 删一条已在账本里的条目（AI 判重合
     * 时“新条目比旧条目更全”才用：把旧的不全
     * 的那条删掉、再记新的那条；其余情况不删）。
     * 按同一 ts + 同一金额（到分）+ 同一店名定
     * 位，只删第一条命中。 */
    public static boolean removeEntry(Context ctx,
            boolean expense, long ts, double amount,
            String shop) {
        try {
            String prefsName = expense
                    ? EXPENSE_PREFS : INCOME_PREFS;
            String key = expense ? EXPENSE_KEY : INCOME_KEY;
            JSONArray a = loadRaw(ctx, prefsName, key);
            String shopN = shop == null ? "" : shop;
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                if (o.optLong("ts", 0) == ts
                        && Math.abs(o.optDouble("amount", 0)
                                - amount) < 0.005
                        && shopN.equals(
                                o.optString("shop", ""))) {
                    a.remove(i);
                    saveRaw(ctx, prefsName, key, a);
                    FileLog.i("MoneyLedger remove-entry "
                            + prefsName + " amount=" + amount
                            + " shop=" + shop);
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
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
                e.shopPlaceholder =
                        o.optBoolean("shopPlaceholder",
                                false);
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
