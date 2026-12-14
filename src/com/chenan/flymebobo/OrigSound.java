package com.chenan.flymebobo;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.service.notification.NotificationListenerService.Ranking;
import android.service.notification.NotificationListenerService.RankingMap;

/**
 * v723: 原声回放——模块自有气泡提示音（BubbleSound）整个
 * 取消后（wei 2026-11-29 拍板），通知到达该响的声音 =
 * 原通知自带的声音（即系统那个声）。但原通知被 NS 撤除
 * 时系统提示音跟着一起消失，所以由本类在气泡弹出/收纳
 * 到达的同一位置把原声补播出来。
 *
 * 取声（resolveSound）：notification.sound 优先；为空时
 * 问 Ranking（系统算好的实际发声音，含渠道声音），再退
 * Ranking 里的渠道 getSound()。现代应用声音都在渠道上，
 * notification.sound 常年为空，Ranking 这条是主力。
 *
 * 回放门（replay）：
 * - 补播门：原通知被模块撤除时才播（data.origCancelled
 *   ——两条投递路径同口径算）。「保留原通知」开着 / 轻
 *   气泡「放行」档 / 音乐 / 下载 / 没被接管时不播，那些
 *   原通知还在、系统自己会响（v827 曾在保留时也播，
 *   v830 真机双响后回退）；
 * - 原通知本身无声（soundUri 为空）不无中生有；
 * - 礼貌门沿用原 BubbleSound 口径：系统静音/振动不响、
 *   勿扰压制不响、1 秒节流（一波连弹只响第一声）；
 * - 通道 USAGE_NOTIFICATION，走系统通知音量。
 * 播不成安静跳过（记一行日志），绝不拖累气泡本身。
 *
 * v1179 收编（审计 §2-2.2）：补播前多问一道统一口的门
 * （VoiceAnnouncer.origSoundAllowed：播报总开关/免打
 * 扰/社死扬声器开关，与播报漏斗同源、回执入统一账）；
 * 本类自备门（补播门/铃声模式/勿扰/节流）保留叠加。
 *
 * v1193: 返回值改 boolean（true = 真播了）并加一声
 * 制：data.sndPlayed 已置位的对象直接跳过。场景入
 * 队口（BubbleWindow 场景门）照搬本补播保留提示音
 * （wei 15:29/15:33 定：游戏/影视模式不取消提示
 * 音），补播成功置 sndPlayed，flush 补发重走到达
 * 点时不再重响——一条通知整个生命周期只响一声，
 * 与普通到达同口径。既有调用点忽略返回值，行为
 * 不变。
 */
public class OrigSound {

    private static final long THROTTLE_MS = 1000;

    private static long lastPlayAt = 0;
    private static MediaPlayer player;

    private OrigSound() {
    }

    /** 解析一条通知实际会发的声音 Uri；解析不到返回 null。 */
    public static Uri resolveSound(RankingMap rm, String key,
            Notification n) {
        Uri u = null;
        if (n != null) {
            try {
                u = n.sound;
            } catch (Throwable ignored) {
            }
        }
        if (u == null && rm != null && key != null) {
            try {
                Ranking r = new Ranking();
                if (rm.getRanking(key, r)) {
                    try {
                        if (r.getChannel() != null) {
                            u = r.getChannel().getSound();
                        }
                    } catch (Throwable ignored) {
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return u;
    }

    /** 在气泡真弹出 / 轻气泡收纳到达点补播原通知的声音。
     * v1193: 返回 true = 这一声真播出去了。 */
    public static synchronized boolean replay(Context ctx,
            NotifData data) {
        if (ctx == null || data == null) {
            return false;
        }
        if (data.sndPlayed) {
            // v1193: 一声制——这条已在场景入队口补响
            // 过，flush 补发重走到达点时不再重响。
            return false;
        }
        if (!data.origCancelled) {
            // 原通知没被撤除（放行 / 保留原通知 / 音乐 /
            // 下载 / 未接管）：系统自己会响，不回放。
            return false;
        }
        String s = data.soundUri;
        if (s == null || s.isEmpty()) {
            // 原通知本身没声音，不无中生有。
            return false;
        }
        // v1179: 收编入统一口（审计 §2-2.2）——
        // 补播前问 VoiceAnnouncer 的收编门：播
        // 报总开关 / 免打扰 / 社死扬声器开关，
        // 与播报漏斗同源；拦下时回执已在统一
        // 账里打明，本处静默返回（不占下方 1
        // 秒节流名额）。本类自备的铃声模式/勿
        // 扰过滤保留（那是音效自身的礼貌门，
        // 与统一口三道门叠加不冲突）。
        if (!VoiceAnnouncer.origSoundAllowed(ctx,
                null)) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (now - lastPlayAt < THROTTLE_MS) {
            return false;
        }
        boolean played = false;
        try {
            AudioManager am = (AudioManager) ctx.getSystemService(
                    Context.AUDIO_SERVICE);
            if (am != null && am.getRingerMode()
                    != AudioManager.RINGER_MODE_NORMAL) {
                // 静音 / 振动模式：不响。
                return false;
            }
            NotificationManager nm = (NotificationManager)
                    ctx.getSystemService(
                            Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                int filter = nm.getCurrentInterruptionFilter();
                if (filter != NotificationManager
                                .INTERRUPTION_FILTER_ALL
                        && filter != NotificationManager
                                .INTERRUPTION_FILTER_UNKNOWN) {
                    // 勿扰压制中：不响。
                    return false;
                }
            }
            Uri uri = Uri.parse(s);
            MediaPlayer mp = new MediaPlayer();
            boolean ok = false;
            try {
                mp.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes
                                .CONTENT_TYPE_SONIFICATION)
                        .build());
                mp.setDataSource(ctx, uri);
                if (player != null) {
                    try {
                        player.release();
                    } catch (Throwable ignored) {
                    }
                    player = null;
                }
                mp.setOnCompletionListener(
                        new MediaPlayer.OnCompletionListener() {
                            @Override
                            public void onCompletion(
                                    MediaPlayer p) {
                                try {
                                    p.release();
                                } catch (Throwable ignored) {
                                }
                                synchronized (OrigSound.class) {
                                    if (player == p) {
                                        player = null;
                                    }
                                }
                            }
                        });
                mp.prepare();
                mp.start();
                player = mp;
                ok = true;
                played = true;
                // v1193: 一声制落记（见方法头注）。
                data.sndPlayed = true;
                lastPlayAt = now;
                FileLog.i("OrigSound replay pkg=" + data.pkg);
            } finally {
                if (!ok) {
                    try {
                        mp.release();
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable t) {
            // 响不了就安静跳过——声音是锦上添花。
            FileLog.i("OrigSound replay failed pkg=" + data.pkg
                    + ": " + t);
        }
        return played;
    }
}
