package com.chenan.flymebobo;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import java.security.MessageDigest;
import java.util.List;

/**
 * v1291: 剪切板学习＋识别（wei 2026-12-17 04:24 定）。
 * 他搜东西喜欢复制粘贴，剪切板能抓到搜的内容。
 * 做法：App 回前台（MainActivity.onResume）时读一次
 * 剪切板——Android 10+ 后台读不到剪切板，监听那条
 * 路走不通；无障碍不要。一读两用：
 * 学习：抽习惯词喂自我补充，来源标 clipboard（存
 *   储值；我的喜好里按来源可追溯），隐私过滤同输
 *   入法路（密码、验证码、证件号、银行卡号不记；
 *   带码的整段不学，只认不用）。
 * 识别：发广播给 SystemUI，面板侧本地预检同一套
 *   （信息卡＋取码）认出才走 onScreenOcrText 落
 *   卡；没认出静默丢弃，不弹识别药丸、不托 AI。
 * 只读最新一条；不记剪切板原文，只存内容哈希做
 * 去重（同一条剪切板只处理一次）。Android 12+ 每
 * 次读剪切板系统会弹「已粘贴剪切板内容」提示，
 * 那是系统行为，不是 bug。
 */
public class ClipboardLearn {
    private static final String PREFS = "clipboard_learn";
    private static final String KEY_LAST_HASH = "last_hash";

    /** 带码文本的关键词（与取码逻辑同义词集）：含任
     * 一词的整段只认不用、不学（码是认的料，不是习
     * 惯词；验证码尤其不进记忆本）。 */
    private static final String[] CODE_KEYWORDS = new String[]{
            "验证码", "校验码", "动态码", "确认码", "安全码",
            "一次性密码", "取货码", "取件码", "提货码",
            "取餐码", "自提码", "寄存码", "领取码"};

    /** App 回前台时调一次（MainActivity.onResume）。 */
    public static void maybeLearnFromClipboard(Context ctx) {
        if (ctx == null) return;
        try {
            String text = readClipboardText(ctx);
            if (text == null || text.trim().isEmpty()) return;
            text = text.trim();
            // 长度上限：剪切板可能很大，只取前 4000 字
            // （与 RecognizeActivity 同口径）。
            if (text.length() > 4000) {
                text = text.substring(0, 4000);
            }
            // 只记长度，不记内容。
            FileLog.i("ClipboardLearn read len="
                    + text.length());
            // 去重：同一条剪切板只处理一次（只存哈希，
            // 不存原文）。
            String hash = sha256Hex(text);
            SharedPreferences p = ctx.getSharedPreferences(
                    PREFS, Context.MODE_PRIVATE);
            if (hash != null && hash.equals(
                    p.getString(KEY_LAST_HASH, ""))) {
                return;
            }
            if (hash != null) {
                p.edit().putString(KEY_LAST_HASH, hash)
                        .apply();
            }
            boolean isCodeText = containsCodeKeyword(text);
            // 学习：带码整段跳过；其余抽习惯词喂。
            if (SelfSupplement.isOn(ctx) && !isCodeText) {
                int fed = 0;
                try {
                    List<String> words =
                            SelfSupplement.habitWords(text);
                    for (String w : words) {
                        if (w == null) continue;
                        w = w.trim();
                        if (w.length() < 2) continue;
                        // 链接本身不学，只学词（与
                        // RootLearn.countHabitWords 同口径）。
                        if (w.contains("://")
                                || w.contains(".com")
                                || w.contains("http")) {
                            continue;
                        }
                        // 纯数字串不学（码的数字、年份、
                        // 编号都不是习惯词）。
                        if (w.matches("\\d+")) continue;
                        String id = SelfSupplement
                                .learnFromBehavior(
                                        ctx, "clipboard", w);
                        if (id != null && !id.isEmpty()) {
                            fed++;
                        }
                    }
                } catch (Throwable ignored) {
                }
                if (fed > 0) {
                    FileLog.i("ClipboardLearn fed=" + fed);
                }
            }
            // 识别：发给 SystemUI，面板侧本地预检
            // （信息卡＋取码）认出才落卡；没认出静默
            // 丢弃。手动识别开关关着不发。
            if (FeatureFlags.manualRecognize) {
                try {
                    Intent it = new Intent(
                            NotificationService
                                    .ACTION_CLIPBOARD_TEXT);
                    it.putExtra("text", text);
                    ctx.sendBroadcast(it);
                    FileLog.i("ClipboardLearn recog sent");
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable t) {
            FileLog.i("ClipboardLearn err " + t);
        }
    }

    /** 前台读剪切板当前条（后台读不到，见类注释）。 */
    private static String readClipboardText(Context ctx) {
        try {
            ClipboardManager cm = (ClipboardManager)
                    ctx.getSystemService(
                            Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip()) {
                return null;
            }
            ClipData clip = cm.getPrimaryClip();
            if (clip == null || clip.getItemCount() <= 0) {
                return null;
            }
            CharSequence cs = clip.getItemAt(0)
                    .coerceToText(ctx);
            return cs == null ? null : cs.toString();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean containsCodeKeyword(String text) {
        for (String kw : CODE_KEYWORDS) {
            if (text.contains(kw)) return true;
        }
        return false;
    }

    /** 内容 SHA-256（只存哈希做去重，不存原文）。 */
    private static String sha256Hex(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance(
                    "SHA-256");
            byte[] d = md.digest(s.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) {
                sb.append(String.format("%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Throwable ignored) {
            return null;
        }
    }
}
