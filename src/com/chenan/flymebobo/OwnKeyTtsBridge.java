package com.chenan.flymebobo;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.MediaPlayer;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * v1154: 自带 Key 语音的 App 进程执行面（wei 定：
 * 自带 Key 通道接语音合成）。分工的根：Key 只存
 * App 进程私有 prefs 且是 AndroidKeyStore 加密，
 * SystemUI 换 UID 解不开、也不碰 Key（v600 口
 * 径）——所以合成动作回 App 进程做：
 *
 * - VoiceAnnouncer（SystemUI）在借道失败后发
 *   ACTION_OWNKEY_TTS_ASK（id/text/speed），本类
 *   在 NS 进程接单：读 aiPrefs（aiBase/aiKey 解
 *   密/aiTtsModel/aiTtsVoice）→ POST {base}/audio/
 *   speech（OpenAI 同构；硅基流动预置识别，其余
 *   兼容地址同端点尝试）→ PCM（24kHz/16bit/单声
 *   道，与借道腿 AudioTrack 同口径）落盘到 App
 *   专属外部目录（v1174：getExternalFilesDir(
 *   "ownkey_tts")，即 Android/data/com.chenan.
 *   flymebobo/files/ownkey_tts——旧址 /sdcard/
 *   flymebobo/ownkey_tts 被分区存储 EPERM 拒写，
 *   真机实证回退机器人音后迁此）→ ACTION_OWNKEY_
 *   TTS_REPLY（id/ok/path/bytes/why）回给 SystemUI
 *   播放（绝对路径随回执走，播放侧不另拼）。回
 *   退链：借道 → 本腿 → 系统 TTS。
 * - 记账：请求真发出点 PowerStats.noteAiKey()
 *   （与文本走自带 Key 同一本功耗账）；成败 FileLog
 *   打明，平台错误消息原样带出（如未实名 code=
 *   20051 的 message），绝不假装成功。
 * - Key 只拼 Authorization 头：不进日志、不进回
 *   执 extras、不落盘。音色 uri 是账号侧标识，日
 *   志只打 voiceLogTag（预置短名/克隆名）。
 * - 克隆（上传一条路）：uploadClone/deleteClone
 *   供 AiTtsVoiceActivity 在 App 进程内直调（同
 *   进程，不必绕广播）。
 */
public final class OwnKeyTtsBridge {

    public static final String ACTION_ASK =
            "com.chenan.flymebobo.OWNKEY_TTS_ASK";
    public static final String ACTION_REPLY =
            "com.chenan.flymebobo.OWNKEY_TTS_REPLY";

    private static final String DIR_NAME =
            "ownkey_tts";
    private static volatile boolean registered;

    /** v1174: PCM 中转目录的唯一拼装点——App 专
     *  属外部目录（App 进程免权限可写；SystemUI
     *  特权侧按回执里的绝对路径读同一文件、播完
     *  删，不另拼路径）。getExternalFilesDir 拿不
     *  到时按同址包名拼装兜底（地址一致）。 */
    public static File pcmDir(Context ctx) {
        File d = null;
        try {
            if (ctx != null) {
                d = ctx.getExternalFilesDir(DIR_NAME);
            }
        } catch (Throwable ignored) {
        }
        if (d == null) {
            d = new File("/sdcard/Android/data/"
                    + "com.chenan.flymebobo/files/"
                    + DIR_NAME);
        }
        return d;
    }

    private OwnKeyTtsBridge() {
    }

    // ---- 配置读取（App 进程内，NS/设置页共用） ----

    static SharedPreferences aiPrefs(Context ctx) {
        return ctx.getSharedPreferences(
                "flymebobo_ai", 0);
    }

    static String cfgBase(Context ctx) {
        // v1200: 语音行指派的卡是源头（多 API）。
        MultiApi.Resolved r = MultiApi.resolve(ctx,
                MultiApi.FN_VOICE);
        if (r != null) {
            return r.card.effectiveBase();
        }
        String b = aiPrefs(ctx).getString("aiBase",
                "");
        return b == null ? "" : b.trim();
    }

    static boolean cfgMimo(Context ctx) {
        MultiApi.Resolved r = MultiApi.resolve(ctx,
                MultiApi.FN_VOICE);
        return r != null && MultiApi.TYPE_MIMO
                .equals(r.card.type);
    }

    static String cfgKey(Context ctx) {
        MultiApi.Resolved r = MultiApi.resolve(ctx,
                MultiApi.FN_VOICE);
        if (r != null) {
            return r.card.key();
        }
        String k = AiKey.decrypt(aiPrefs(ctx)
                .getString("aiKey", ""));
        return k == null ? "" : k.trim();
    }

    static String cfgModel(Context ctx) {
        MultiApi.Resolved r = MultiApi.resolve(ctx,
                MultiApi.FN_VOICE);
        if (r != null && !r.model.isEmpty()) {
            return r.model;
        }
        if (r != null && MultiApi.TYPE_MIMO
                .equals(r.card.type)) {
            return MultiApi.MIMO_MODEL;
        }
        return OwnKeyTts.parseModel(aiPrefs(ctx)
                .getString("aiTtsModel", ""));
    }

    static String cfgVoice(Context ctx) {
        // v1155: 按当前模型口径解析（非 CosyVoice2
        // 时手填 ID/克隆 uri 原样、Cosy 预置短名视
        // 同未选）。
        MultiApi.Resolved r = MultiApi.resolve(ctx,
                MultiApi.FN_VOICE);
        if (r != null) {
            if (MultiApi.TYPE_MIMO.equals(
                    r.card.type)) {
                return r.voice;
            }
            return OwnKeyTts.parseVoiceForModel(
                    cfgModel(ctx), r.voice);
        }
        return OwnKeyTts.parseVoiceForModel(
                cfgModel(ctx), aiPrefs(ctx)
                        .getString("aiTtsVoice", ""));
    }

    static String cfgClones(Context ctx) {
        String c = aiPrefs(ctx).getString(
                "aiTtsClones", "");
        return c == null ? "" : c;
    }

    /** 就绪位：Key 与地址都非空（硅基流动确定可
     *  用；其余 OpenAI 兼容地址按同构端点尝试，真
     *  不支持会在合成时如实失败回落，不预先假判）。 */
    static boolean ready(Context ctx) {
        return !cfgKey(ctx).isEmpty()
                && !cfgBase(ctx).isEmpty();
    }

    /** 非密四值外科同步进镜像（SystemUI 的 Voice-
     * Announcer 凭它判可用与打回执；Key 不递）。 */
    public static void syncMirror(Context ctx,
            String src) {
        try {
            SettingsStore.syncAiTtsMirror(ctx,
                    cfgBase(ctx), cfgModel(ctx),
                    cfgVoice(ctx), ready(ctx), src);
        } catch (Throwable ignored) {
        }
    }

    // ---- 广播接单（NS 进程） ----

    public static void register(final Context inCtx) {
        if (registered || inCtx == null) {
            return;
        }
        synchronized (OwnKeyTtsBridge.class) {
            if (registered) {
                return;
            }
            // v1196: 一律挂 applicationContext——旧版
            // 只在 NS onListenerConnected 注册、且挂
            // Service 上下文：覆盖安装后 App 前台活
            // 着、通知监听还没重连时，接单口根本不
            // 存在，合成单广播无人接、SystemUI 等满
            // 25 秒只报笼统「没回音」（2026-12-11
            // 02:54 真机截图）。改挂应用上下文后，
            // NS/MainActivity/音色页任一入口先到都
            // 能把接单口立起来（幂等），且不随
            // Service/Activity 销毁被摘。
            final Context ctx = inCtx
                    .getApplicationContext() != null
                    ? inCtx.getApplicationContext()
                    : inCtx;
            try {
                BroadcastReceiver receiver =
                        new BroadcastReceiver() {
                            @Override
                            public void onReceive(
                                    Context c,
                                    Intent intent) {
                                if (intent == null) {
                                    return;
                                }
                                final long id =
                                        intent.getLongExtra(
                                                "id", 0L);
                                final String text =
                                        intent.getStringExtra(
                                                "text");
                                final float speed =
                                        intent.getFloatExtra(
                                                "speed",
                                                1.0f);
                                // v1155: 试听可带 voice
                                // 覆盖（听指定行音色，不
                                // 动通道侧已选配置）。
                                final String voiceOv =
                                        intent.getStringExtra(
                                                "voice");
                                // v1198: 试听单标记
                                // （解码再失败时试听
                                // 可走 MediaPlayer 直
                                // 播兜底，播报单不走，
                                // 见 synthesize）。
                                final boolean audition =
                                        intent.getBooleanExtra(
                                                "test",
                                                false);
                                final Context app =
                                        ctx.getApplicationContext();
                                // v1196: 先回接单回执再
                                // 开工——SystemUI 据此区
                                // 分「没人接单」与「已接
                                // 单合成慢」，不再一个
                                // 笼统超时。
                                ack(app != null ? app
                                        : ctx, id);
                                new Thread(new Runnable() {
                                    @Override
                                    public void run() {
                                        handleAsk(app != null
                                                ? app : ctx,
                                                id, text,
                                                speed, voiceOv,
                                                audition);
                                    }
                                }, "OwnKeyTtsAsk").start();
                            }
                        };
                IntentFilter filter =
                        new IntentFilter(ACTION_ASK);
                try {
                    java.lang.reflect.Method m =
                            Context.class.getMethod(
                                    "registerReceiver",
                                    BroadcastReceiver.class,
                                    IntentFilter.class,
                                    int.class);
                    // 2 = RECEIVER_EXPORTED
                    m.invoke(ctx, receiver, filter,
                            Integer.valueOf(2));
                } catch (Throwable t) {
                    ctx.registerReceiver(receiver,
                            filter);
                }
                registered = true;
                FileLog.i("OwnKeyTts bridge registered");
            } catch (Throwable t) {
                FileLog.i("OwnKeyTts bridge register"
                        + " fail " + t);
            }
        }
    }

    private static void handleAsk(Context ctx,
            long id, String text, float speed,
            String voiceOverride, boolean audition) {
        // v1196: 整单兜底——synthesize 的配置读取段
        // 在其 HTTP try 之外，任何异常旧版都会让接
        // 单线程静默死掉、SystemUI 等满超时只报
        // 「没回音」。现在异常也回具名回执。
        try {
            if (text == null || text.isEmpty()) {
                reply(ctx, id, false, null, 0,
                        "empty-text", "");
                return;
            }
            SynthResult r = synthesize(ctx, id, text,
                    speed, voiceOverride, audition);
            if (r.ok && r.playedDirect) {
                // v1198: 试听已在本进程直播完，
                // SystemUI 侧认 why=ok-direct 直接
                // 记已念、不再开 PCM。
                reply(ctx, id, true, null, 0,
                        "ok-direct", "");
            } else if (r.ok) {
                reply(ctx, id, true,
                        r.file.getAbsolutePath(),
                        r.bytes, "ok", "");
            } else {
                reply(ctx, id, false, null, 0, r.why,
                        r.msg);
            }
        } catch (Throwable t) {
            FileLog.i("OwnKeyTts crash id=" + id
                    + " " + t);
            reply(ctx, id, false, null, 0, "crash",
                    "合成线程异常：" + t);
        }
    }

    /** v1196: 接单回执（stage=ack）——只证明接单
     *  口在岗、单已收到，不代表合成成败；终局回
     *  执随后另发（stage 缺省=final）。 */
    private static void ack(Context ctx, long id) {
        try {
            Intent it = new Intent(ACTION_REPLY);
            it.setPackage("com.android.systemui");
            it.putExtra("id", id);
            it.putExtra("stage", "ack");
            ctx.sendBroadcast(it);
            FileLog.i("OwnKeyTts ack id=" + id);
        } catch (Throwable t) {
            FileLog.i("OwnKeyTts ack fail id=" + id
                    + " " + t);
        }
    }

    private static void reply(Context ctx, long id,
            boolean ok, String path, long bytes,
            String why, String msg) {
        try {
            Intent it = new Intent(ACTION_REPLY);
            it.setPackage("com.android.systemui");
            it.putExtra("id", id);
            it.putExtra("ok", ok);
            if (path != null) {
                it.putExtra("path", path);
            }
            it.putExtra("bytes", bytes);
            // v1195: 播放侧经 PcmStoreProvider 拿
            // fd（路径在 SystemUI 侧被分区存储挡，
            // 见 PcmStoreProvider 头注）；path 保留
            // 作兜底与日志判读。
            if (path != null) {
                String name = new File(path)
                        .getName();
                it.putExtra("uri", PcmStoreProvider
                        .uriFor(name).toString());
            }
            it.putExtra("why", why == null ? "" : why);
            it.putExtra("msg", msg == null ? "" : msg);
            ctx.sendBroadcast(it);
        } catch (Throwable t) {
            FileLog.i("OwnKeyTts reply fail id=" + id
                    + " " + t);
        }
    }

    // ---- 合成（阻塞调用，须在工作线程） ----

    static final class SynthResult {
        boolean ok;
        String why = "";
        String msg = "";
        File file;
        long bytes;
        /** v1198: 试听解码失败后已用 MediaPlayer
         *  在本进程直播完（无 PCM 文件交付）。 */
        boolean playedDirect;
    }

    static SynthResult synthesize(Context ctx,
            long id, String text, float speed,
            String voiceOverride, boolean audition) {
        SynthResult r = new SynthResult();
        String base = cfgBase(ctx);
        String key = cfgKey(ctx);
        String model = cfgModel(ctx);
        // v1155: voiceOverride 非空 = 试听指定音色
        // （按当前模型口径解析，不动已选配置）；
        // 空 = 用通道侧已选音色。
        boolean mimo = cfgMimo(ctx);
        String voice = voiceOverride != null
                && !voiceOverride.trim().isEmpty()
                ? (mimo ? voiceOverride.trim()
                        : OwnKeyTts
                                .parseVoiceForModel(
                                        model,
                                        voiceOverride))
                : cfgVoice(ctx);
        String clones = cfgClones(ctx);
        if (key.isEmpty()) {
            r.why = "no-key";
            FileLog.i("OwnKeyTts fail id=" + id
                    + " why=no-key");
            return r;
        }
        if (base.isEmpty()) {
            r.why = "no-base";
            FileLog.i("OwnKeyTts fail id=" + id
                    + " why=no-base");
            return r;
        }
        if (!mimo && OwnKeyTts.voiceParam(model, voice)
                .isEmpty()) {
            // 非 CosyVoice2 模型未选音色（存量
            // Cosy 预置短名残值不算选）——如实报、
            // 不拿错音色硬发。
            r.why = "no-voice";
            r.msg = "当前模型（" + model
                    + "）还没选音色：到音色页选一个"
                    + "克隆音色或手填音色 ID";
            FileLog.i("OwnKeyTts fail id=" + id
                    + " why=no-voice model=" + model);
            return r;
        }
        FileLog.i("OwnKeyTts ask id=" + id
                + " len=" + text.length()
                + " model=" + model
                + " voice=" + OwnKeyTts
                        .voiceLogTagForModel(model,
                                voice, clones)
                + " siliconflow="
                + OwnKeyTts.isSiliconFlow(base));
        HttpURLConnection conn = null;
        try {
            PowerStats.noteAiKey();
            if (mimo) {
                // v1200: 小米 MiMo 通道——chat/
                // completions + audio 参数，回
                // base64 pcm16 24k（官方文档
                // mimo.mi.com 2026-12-11 核对）。
                byte[] pcm = fetchMimo(ctx, id, text,
                        base, key, model, voice, r);
                if (pcm == null) {
                    return r;
                }
                return writePcm(ctx, id, pcm, r);
            }
            String url = OwnKeyTts.speechUrl(base);
            conn = (HttpURLConnection) new URL(url)
                    .openConnection();
            // v1196: 连接 8 秒（旧 10 秒）；读取 30
            // 秒保留给平台冷启动，SystemUI 侧等待
            // 口径与之对齐（试听 50 秒/播报 25 秒，
            // 见 VoiceAnnouncer.deliverOwnKey）。
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(30000);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Authorization",
                    "Bearer " + key);
            conn.setRequestProperty("Content-Type",
                    "application/json");
            org.json.JSONObject body =
                    new org.json.JSONObject();
            body.put("model", model);
            body.put("input", text);
            body.put("voice", OwnKeyTts.voiceParam(
                    model, voice));
            body.put("response_format", "pcm");
            body.put("sample_rate",
                    OwnKeyTts.SAMPLE_RATE);
            double sp = speed;
            if (sp < 0.25) {
                sp = 0.25;
            }
            if (sp > 4.0) {
                sp = 4.0;
            }
            body.put("speed", sp);
            byte[] payload = body.toString()
                    .getBytes(StandardCharsets.UTF_8);
            conn.setRequestProperty("Content-Length",
                    String.valueOf(payload.length));
            OutputStream os = conn.getOutputStream();
            os.write(payload);
            os.flush();
            os.close();
            int code = conn.getResponseCode();
            if (code != 200) {
                String err = readAll(
                        conn.getErrorStream());
                r.why = "http-" + code;
                r.msg = platformMessage(err);
                FileLog.i("OwnKeyTts fail id=" + id
                        + " why=http-" + code
                        + " msg=" + r.msg);
                return r;
            }
            InputStream in = conn.getInputStream();
            java.io.ByteArrayOutputStream bos =
                    new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            in.close();
            byte[] pcm = bos.toByteArray();
            if (pcm.length == 0) {
                r.why = "no-audio";
                FileLog.i("OwnKeyTts fail id=" + id
                        + " why=no-audio http=200");
                return r;
            }
            // v1195: 格式嗅探——要的是裸 PCM，平台
            // 回 wav 容器就剥 data 块再落盘；确证
            // mp3/ogg/flac 经 AudioDecode 解成播放
            // 链 PCM（v1197），绝不拿压缩字节喂
            // AudioTrack。Content-Type 与嗅探结果
            // 一并进回执，下次截图可判。
            // v1199 纠正误判始末：硅基流动其实一直
            // 按请求回裸 PCM 24k，v1195 嗅探把
            // PCM 静音头 FF FF 误认 MP3 帧同步，
            // v1197/v1198 的「平台回 MP3」全是误判
            // （03:05 截图 head=ffff0000… 实证）。
            // 现嗅探收紧为完整帧头+第二帧对位才
            // 确证压缩格式；不确定按 pcm-assumed
            // 直通播放链，不再报死。wav 参数与播
            // 放链不符（非 24k/单声道/16bit）同样
            // 走解码对齐，剥容器只作标准参数直通
            // 与解码失败兜底。解码失败具名
            // why=decode-fail:<步>。
            String ctype = conn.getContentType();
            String fmt = OwnKeyTts.sniffFormat(pcm);
            if ("wav".equals(fmt)) {
                String info = OwnKeyTts.wavInfo(pcm);
                byte[] stripped =
                        OwnKeyTts.stripWav(pcm);
                boolean std = info.contains(
                        "rate=" + OwnKeyTts.SAMPLE_RATE)
                        && info.contains("ch=1")
                        && info.contains("bits=16");
                FileLog.i("OwnKeyTts fmt=wav " + info
                        + " ctype=" + ctype
                        + " stripped="
                        + (stripped == null ? -1
                                : stripped.length));
                if (stripped != null
                        && stripped.length > 0
                        && std) {
                    pcm = stripped;
                } else {
                    byte[] decoded = decodeCompressed(
                            ctx, id, pcm, fmt, ctype,
                            r);
                    if (decoded != null) {
                        pcm = decoded;
                    } else if (stripped != null
                            && stripped.length > 0) {
                        // 解码不成但剥得出：参数可能
                        // 偏差也比没声强，日志留痕。
                        FileLog.i("OwnKeyTts"
                                + " fmt=wav-strip"
                                + " fallback " + info);
                        pcm = stripped;
                        r.why = "";
                        r.msg = "";
                    } else if (audition
                            && playDirect(ctx, id, pcm,
                                    fmt)) {
                        r.ok = true;
                        r.playedDirect = true;
                        r.why = "ok-direct";
                        r.msg = "";
                        return r;
                    } else {
                        if (audition) {
                            r.msg += "；直播兜底"
                                    + "也失败";
                        }
                        return r;
                    }
                }
            } else if (!"pcm-assumed".equals(fmt)) {
                byte[] decoded = decodeCompressed(
                        ctx, id, pcm, fmt, ctype, r);
                if (decoded == null) {
                    // v1198: 解码再失败，试听单走
                    // MediaPlayer 直播兜底（用户
                    // 本人前台点试听，直播不绕出口
                    // 治理）；播报单不走——出口/打断
                    // 规矩在 SystemUI 统一口，本进程
                    // 直播会对不齐，如实回失败走回
                    // 退链。
                    if (audition
                            && playDirect(ctx, id, pcm,
                                    fmt)) {
                        r.ok = true;
                        r.playedDirect = true;
                        r.why = "ok-direct";
                        r.msg = "";
                    } else if (audition) {
                        // v1199: 直播兜底试过但失败要
                        // 写进弹窗——v1198 它其实触发
                        // 了，只是 MediaPlayer 同样拒
                        // 裸 PCM，失败只进日志、弹窗
                        // 看着像没触发。
                        r.msg += "；直播兜底也失败";
                    }
                    return r;
                }
                pcm = decoded;
            } else {
                FileLog.i("OwnKeyTts fmt=" + fmt
                        + " ctype=" + ctype
                        + " bytes=" + pcm.length);
            }
            File dir = pcmDir(ctx);
            if (!dir.isDirectory()
                    && !dir.mkdirs()
                    && !dir.isDirectory()) {
                r.why = "mkdir-fail";
                r.msg = "中转目录建不出来："
                        + dir.getAbsolutePath();
                FileLog.i("OwnKeyTts fail id=" + id
                        + " why=mkdir-fail dir="
                        + dir.getAbsolutePath());
                return r;
            }
            cleanStale(dir);
            File f = new File(dir,
                    "ask-" + id + ".pcm");
            try {
                FileOutputStream fos =
                        new FileOutputStream(f);
                try {
                    fos.write(pcm);
                    fos.flush();
                } finally {
                    fos.close();
                }
            } catch (Throwable t) {
                // 写盘失败单独报（与网络/合成的 io
                // 分开）：EPERM 如实标 write-eperm。
                r.why = String.valueOf(t)
                        .contains("EPERM")
                        ? "write-eperm"
                        : "write-fail";
                r.msg = String.valueOf(t);
                FileLog.i("OwnKeyTts fail id=" + id
                        + " why=" + r.why + " " + t);
                return r;
            }
            r.ok = true;
            r.file = f;
            r.bytes = pcm.length;
            FileLog.i("OwnKeyTts ok id=" + id
                    + " bytes=" + pcm.length);
            return r;
        } catch (Throwable t) {
            r.why = "io";
            r.msg = String.valueOf(t);
            FileLog.i("OwnKeyTts fail id=" + id
                    + " why=io " + t);
            return r;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }


    /** v1200: 小米 MiMo 合成取字节——官方形状：
     * POST {base}/chat/completions，api-key 头，
     * 合成文本放 assistant 消息，audio{format:
     * pcm16, voice}，回 choices[0].message.audio
     * .data base64（24k PCM16LE）。voicedesign：
     * user 消息放音色描述、不带 voice；我的音色
     * （design:<名>）复用优先样本走 voiceclone，
     * 无样本回描述现生成。失败具名 why/msg。 */
    private static byte[] fetchMimo(Context ctx,
            long id, String text, String base,
            String key, String model, String voice,
            SynthResult r) {
        try {
            String useModel = model;
            String desc = "";
            String sample = "";
            String preset = voice;
            MultiApi.Resolved res = MultiApi.resolve(
                    ctx, MultiApi.FN_VOICE);
            if (res != null) {
                desc = res.voiceDesc;
            }
            if (voice != null
                    && voice.startsWith("design:")) {
                String name = voice.substring(7);
                org.json.JSONArray mine =
                        MultiApi.myVoices(ctx);
                for (int i = 0; i < mine.length();
                        i++) {
                    org.json.JSONObject o =
                            mine.optJSONObject(i);
                    if (o != null && name.equals(
                            o.optString("name"))) {
                        desc = o.optString("desc", desc);
                        sample = o.optString(
                                "sample", "");
                        break;
                    }
                }
                preset = "";
                useModel = sample.isEmpty()
                        ? MultiApi.MIMO_DESIGN_MODEL
                        : MultiApi.MIMO_CLONE_MODEL;
            } else if (MultiApi.MIMO_DESIGN_MODEL
                    .equals(model)) {
                preset = "";
                if (desc.isEmpty()) {
                    r.why = "no-voice-desc";
                    r.msg = "一句话设计音色还没填描述";
                    return null;
                }
            } else if (MultiApi.MIMO_CLONE_MODEL
                    .equals(model)) {
                r.why = "no-voice";
                r.msg = "克隆模型需先在我的音色里"
                        + "保存样本音色";
                return null;
            } else {
                useModel = MultiApi.MIMO_MODEL;
                if (preset == null
                        || preset.isEmpty()) {
                    preset = "茉莉";
                }
                if (!MultiApi.isMimoVoice(preset)
                        && !"mimo_default".equals(
                                preset)) {
                    r.why = "no-voice";
                    r.msg = "音色「" + preset
                            + "」不是小米预置音色，"
                            + "请在语音行重新选音色";
                    FileLog.i("OwnKeyTts mimo fail"
                            + " why=no-voice voice="
                            + preset);
                    return null;
                }
            }
            String root = base.trim();
            while (root.endsWith("/")) {
                root = root.substring(0,
                        root.length() - 1);
            }
            if (!root.endsWith("/v1")) {
                root = root + "/v1";
            }
            org.json.JSONObject body =
                    new org.json.JSONObject();
            body.put("model", useModel);
            org.json.JSONArray msgs =
                    new org.json.JSONArray();
            if (MultiApi.MIMO_DESIGN_MODEL
                    .equals(useModel)) {
                org.json.JSONObject u =
                        new org.json.JSONObject();
                u.put("role", "user");
                u.put("content", desc);
                msgs.put(u);
            }
            org.json.JSONObject a =
                    new org.json.JSONObject();
            a.put("role", "assistant");
            a.put("content", text);
            msgs.put(a);
            body.put("messages", msgs);
            org.json.JSONObject audio =
                    new org.json.JSONObject();
            audio.put("format", "pcm16");
            if (MultiApi.MIMO_CLONE_MODEL
                    .equals(useModel)) {
                audio.put("voice",
                        "data:audio/wav;base64,"
                                + sample);
            } else if (!preset.isEmpty()) {
                audio.put("voice", preset);
            }
            body.put("audio", audio);
            HttpURLConnection conn =
                    (HttpURLConnection) new URL(root
                            + "/chat/completions")
                            .openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(30000);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("api-key", key);
            conn.setRequestProperty("Authorization",
                    "Bearer " + key);
            conn.setRequestProperty("Content-Type",
                    "application/json");
            byte[] payload = body.toString()
                    .getBytes(StandardCharsets.UTF_8);
            OutputStream os = conn.getOutputStream();
            os.write(payload);
            os.close();
            int code = conn.getResponseCode();
            if (code != 200) {
                String err = readAll(
                        conn.getErrorStream());
                r.why = "mimo-http-" + code;
                r.msg = platformMessage(err);
                FileLog.i("OwnKeyTts mimo fail id="
                        + id + " why=" + r.why
                        + " msg=" + r.msg);
                conn.disconnect();
                return null;
            }
            String resp = readAll(
                    conn.getInputStream());
            conn.disconnect();
            org.json.JSONObject jo =
                    new org.json.JSONObject(resp);
            String b64 = jo.getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getJSONObject("audio")
                    .getString("data");
            byte[] pcm = android.util.Base64.decode(
                    b64, android.util.Base64.DEFAULT);
            // pcm16 直通；若平台回 wav 容器剥壳。
            if ("wav".equals(
                    OwnKeyTts.sniffFormat(pcm))) {
                byte[] stripped =
                        OwnKeyTts.stripWav(pcm);
                if (stripped != null
                        && stripped.length > 0) {
                    pcm = stripped;
                }
            }
            if (pcm.length == 0) {
                r.why = "no-audio";
                r.msg = "小米回了空音频";
                return null;
            }
            if (MultiApi.MIMO_DESIGN_MODEL
                    .equals(useModel)) {
                // 设计生成样本留存（wav 封装 b64），
                // UI 保存到我的音色时双存复用。
                try {
                    ctx.getSharedPreferences(
                            MultiApi.PREFS, 0).edit()
                            .putString(
                                    "lastDesignDesc",
                                    desc)
                            .putString(
                                    "lastDesignSample",
                                    android.util.Base64
                                            .encodeToString(
                                                    wavWrap(pcm),
                                                    android.util.Base64.NO_WRAP))
                            .apply();
                } catch (Throwable ignored) {
                }
            }
            FileLog.i("OwnKeyTts mimo ok id=" + id
                    + " model=" + useModel
                    + " bytes=" + pcm.length);
            return pcm;
        } catch (Throwable t) {
            r.why = "mimo-io";
            r.msg = String.valueOf(t);
            FileLog.i("OwnKeyTts mimo fail id=" + id
                    + " why=mimo-io " + t);
            return null;
        }
    }


    private static byte[] wavWrap(byte[] pcm) {
        int rate = OwnKeyTts.SAMPLE_RATE;
        byte[] out = new byte[44 + pcm.length];
        System.arraycopy("RIFF".getBytes(
                StandardCharsets.US_ASCII), 0, out, 0, 4);
        putLe32(out, 4, 36 + pcm.length);
        System.arraycopy("WAVEfmt ".getBytes(
                StandardCharsets.US_ASCII), 0, out, 8, 8);
        putLe32(out, 16, 16);
        putLe16(out, 20, 1);
        putLe16(out, 22, 1);
        putLe32(out, 24, rate);
        putLe32(out, 28, rate * 2);
        putLe16(out, 32, 2);
        putLe16(out, 34, 16);
        System.arraycopy("data".getBytes(
                StandardCharsets.US_ASCII), 0, out, 36, 4);
        putLe32(out, 40, pcm.length);
        System.arraycopy(pcm, 0, out, 44, pcm.length);
        return out;
    }

    private static void putLe32(byte[] b, int off,
            int v) {
        b[off] = (byte) v;
        b[off + 1] = (byte) (v >> 8);
        b[off + 2] = (byte) (v >> 16);
        b[off + 3] = (byte) (v >> 24);
    }

    private static void putLe16(byte[] b, int off,
            int v) {
        b[off] = (byte) v;
        b[off + 1] = (byte) (v >> 8);
    }

    /** v1200: PCM 落盘交付（与主链尾段同口径）。 */
    private static SynthResult writePcm(Context ctx,
            long id, byte[] pcm, SynthResult r) {
        try {
            File dir = pcmDir(ctx);
            if (!dir.isDirectory() && !dir.mkdirs()
                    && !dir.isDirectory()) {
                r.why = "mkdir-fail";
                r.msg = "中转目录建不出来";
                return r;
            }
            cleanStale(dir);
            File f = new File(dir, "ask-" + id + ".pcm");
            FileOutputStream fos =
                    new FileOutputStream(f);
            try {
                fos.write(pcm);
                fos.flush();
            } finally {
                fos.close();
            }
            r.ok = true;
            r.file = f;
            r.bytes = pcm.length;
            FileLog.i("OwnKeyTts ok id=" + id
                    + " bytes=" + pcm.length);
            return r;
        } catch (Throwable t) {
            r.why = String.valueOf(t).contains("EPERM")
                    ? "write-eperm" : "write-fail";
            r.msg = String.valueOf(t);
            return r;
        }
    }

    /** v1197: 压缩格式解码兜底——成功回播放链
     *  PCM 并打 fmt=<格式>->pcm 锚点；失败把
     *  why=decode-fail:<步> 与人话写进 r、回
     *  null，调用方直接 return r。 */
    private static byte[] decodeCompressed(
            Context ctx, long id,
            byte[] data, String fmt, String ctype,
            SynthResult r) {
        AudioDecode.Result d = AudioDecode
                .decode(ctx, data);
        if (d.pcm == null || d.pcm.length == 0) {
            r.why = "decode-fail:" + d.why;
            // v1198: 弹窗带异常与头部 hex，不许
            // 只有步名（截图即可判读）。
            r.msg = "平台回的是 "
                    + fmt.toUpperCase()
                    + "，解码失败（断在：" + d.why
                    + (d.detail.isEmpty() ? ""
                            : "，" + d.detail)
                    + "）";
            FileLog.i("OwnKeyTts fail id=" + id
                    + " why=decode-fail:" + d.why
                    + " fmt=" + fmt
                    + " ctype=" + ctype
                    + " detail=" + d.detail);
            return null;
        }
        FileLog.i("OwnKeyTts fmt=" + fmt + "->pcm"
                + " rate=" + d.srcRate
                + " ch=" + d.srcCh
                + " mime=" + d.mime
                + " ctype=" + ctype
                + " bytes=" + d.pcm.length);
        return d.pcm;
    }

    /** v1198: 试听专用兜底——解码失败时压缩字节
     *  落 App 私有 cache 临时文件，MediaPlayer
     *  直接播完再回执（阻塞等播完/出错/30 秒
     *  上限）。只给试听：用户本人前台点听，直播
     *  不绕出口治理；播报链的出口/打断规矩在
     *  SystemUI 统一口，本进程直播对不齐，不走
     *  这条。成功回 true。 */
    private static boolean playDirect(Context ctx,
            long id, byte[] data, String fmt) {
        File tmp = null;
        MediaPlayer mp = null;
        try {
            File dir = new File(ctx.getCacheDir(),
                    "audiodecode");
            if (!dir.isDirectory()
                    && !dir.mkdirs()
                    && !dir.isDirectory()) {
                throw new java.io.IOException(
                        "mkdir fail " + dir);
            }
            tmp = new File(dir, "direct-"
                    + System.nanoTime() + "." + fmt);
            FileOutputStream fos =
                    new FileOutputStream(tmp);
            try {
                fos.write(data);
                fos.flush();
            } finally {
                fos.close();
            }
            mp = new MediaPlayer();
            mp.setAudioAttributes(
                    new AudioAttributes.Builder()
                            .setUsage(AudioAttributes
                                    .USAGE_MEDIA)
                            .setContentType(
                                    AudioAttributes
                                            .CONTENT_TYPE_SPEECH)
                            .build());
            final java.util.concurrent
                    .CountDownLatch done =
                    new java.util.concurrent
                            .CountDownLatch(1);
            final boolean[] failed =
                    new boolean[1];
            mp.setOnCompletionListener(
                    new MediaPlayer
                            .OnCompletionListener() {
                        @Override
                        public void onCompletion(
                                MediaPlayer p) {
                            done.countDown();
                        }
                    });
            mp.setOnErrorListener(
                    new MediaPlayer.OnErrorListener() {
                        @Override
                        public boolean onError(
                                MediaPlayer p,
                                int what, int extra) {
                            failed[0] = true;
                            FileLog.i("OwnKeyTts"
                                    + " direct-play"
                                    + " error what="
                                    + what + " extra="
                                    + extra);
                            done.countDown();
                            return true;
                        }
                    });
            mp.setDataSource(
                    tmp.getAbsolutePath());
            mp.prepare();
            mp.start();
            boolean finished = done.await(30,
                    java.util.concurrent.TimeUnit
                            .SECONDS);
            boolean ok = finished && !failed[0];
            FileLog.i("OwnKeyTts direct-play id="
                    + id + " fmt=" + fmt + " ok="
                    + ok + " finished=" + finished);
            return ok;
        } catch (Throwable t) {
            FileLog.i("OwnKeyTts direct-play fail id="
                    + id + " fmt=" + fmt + " " + t
                    + " head="
                    + AudioDecode.headHex(data));
            return false;
        } finally {
            if (mp != null) {
                try {
                    mp.release();
                } catch (Throwable ignored) {
                }
            }
            if (tmp != null) {
                try {
                    tmp.delete();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /** 清掉目录里超过 10 分钟的残留 PCM（播完本
     *  来由 SystemUI 删，这里兜底防泄漏堆积）。 */
    private static void cleanStale(File dir) {
        try {
            File[] fs = dir.listFiles();
            if (fs == null) {
                return;
            }
            long now = System.currentTimeMillis();
            for (File f : fs) {
                if (now - f.lastModified()
                        > 10 * 60 * 1000L) {
                    f.delete();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    // ---- 克隆：上传 / 删除（App 进程内直调） ----

    static final class CloneResult {
        boolean ok;
        String uri = "";
        String msg = "";
    }

    /** 上传克隆：JSON + base64 形式（平台双形式
     *  之一，免 multipart 拼装）：{model, customName,
     *  text, audio:"data:<mime>;base64,..."} → 200
     *  回 {uri:"speech:..."}。平台拒绝（未实名
     *  code=20051 等）把 message 原样带回，绝不假
     *  装成功。阻塞调用，须在工作线程。 */
    static CloneResult uploadClone(Context ctx,
            byte[] audio, String mime, String name,
            String text) {
        CloneResult r = new CloneResult();
        String base = cfgBase(ctx);
        String key = cfgKey(ctx);
        if (key.isEmpty() || base.isEmpty()) {
            r.msg = "先填好自带 Key 与接口地址";
            return r;
        }
        HttpURLConnection conn = null;
        try {
            String b64 = android.util.Base64.encodeToString(
                    audio, android.util.Base64.NO_WRAP);
            org.json.JSONObject body =
                    new org.json.JSONObject();
            body.put("model", cfgModel(ctx));
            body.put("customName", name);
            body.put("text", text);
            body.put("audio", "data:"
                    + (mime == null || mime.isEmpty()
                            ? "audio/mpeg" : mime)
                    + ";base64," + b64);
            byte[] payload = body.toString()
                    .getBytes(StandardCharsets.UTF_8);
            conn = (HttpURLConnection) new URL(
                    OwnKeyTts.uploadVoiceUrl(base))
                    .openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(60000);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Authorization",
                    "Bearer " + key);
            conn.setRequestProperty("Content-Type",
                    "application/json");
            conn.setRequestProperty("Content-Length",
                    String.valueOf(payload.length));
            OutputStream os = conn.getOutputStream();
            os.write(payload);
            os.flush();
            os.close();
            int code = conn.getResponseCode();
            String resp = readAll(code == 200
                    ? conn.getInputStream()
                    : conn.getErrorStream());
            if (code == 200) {
                try {
                    org.json.JSONObject j =
                            new org.json.JSONObject(
                                    resp);
                    r.uri = j.optString("uri", "");
                } catch (Throwable ignored) {
                }
                if (r.uri.startsWith("speech:")) {
                    r.ok = true;
                    FileLog.i("OwnKeyTts clone uploaded"
                            + " name=" + name);
                    return r;
                }
                r.msg = "平台没返回音色 ID："
                        + trimMsg(resp);
            } else {
                r.msg = platformMessage(resp);
                if (r.msg.isEmpty()) {
                    r.msg = "HTTP " + code;
                }
            }
            FileLog.i("OwnKeyTts clone upload fail"
                    + " http=" + code + " msg=" + r.msg);
            return r;
        } catch (Throwable t) {
            r.msg = String.valueOf(t);
            FileLog.i("OwnKeyTts clone upload fail "
                    + t);
            return r;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    /** 删除克隆：POST /audio/voice/deletions
     *  {uri}。平台删成功才回 ok；失败带 message，
     *  调用方据此决定本地名单去留（不假装）。 */
    static CloneResult deleteClone(Context ctx,
            String uri) {
        CloneResult r = new CloneResult();
        String base = cfgBase(ctx);
        String key = cfgKey(ctx);
        if (key.isEmpty() || base.isEmpty()) {
            r.msg = "先填好自带 Key 与接口地址";
            return r;
        }
        HttpURLConnection conn = null;
        try {
            org.json.JSONObject body =
                    new org.json.JSONObject();
            body.put("uri", uri);
            byte[] payload = body.toString()
                    .getBytes(StandardCharsets.UTF_8);
            conn = (HttpURLConnection) new URL(
                    OwnKeyTts.deleteVoiceUrl(base))
                    .openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Authorization",
                    "Bearer " + key);
            conn.setRequestProperty("Content-Type",
                    "application/json");
            conn.setRequestProperty("Content-Length",
                    String.valueOf(payload.length));
            OutputStream os = conn.getOutputStream();
            os.write(payload);
            os.flush();
            os.close();
            int code = conn.getResponseCode();
            if (code == 200) {
                r.ok = true;
                FileLog.i("OwnKeyTts clone deleted");
                return r;
            }
            String resp = readAll(
                    conn.getErrorStream());
            r.msg = platformMessage(resp);
            if (r.msg.isEmpty()) {
                r.msg = "HTTP " + code;
            }
            FileLog.i("OwnKeyTts clone delete fail"
                    + " http=" + code + " msg=" + r.msg);
            return r;
        } catch (Throwable t) {
            r.msg = String.valueOf(t);
            FileLog.i("OwnKeyTts clone delete fail "
                    + t);
            return r;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    // ---- 小工具 ----

    private static String readAll(InputStream in) {
        if (in == null) {
            return "";
        }
        try {
            BufferedReader br = new BufferedReader(
                    new InputStreamReader(in,
                            StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
            br.close();
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    /** 从平台错误体里掏 message（{"code":..,
     *  "message":".."} 形状）；掏不到回截断原文。 */
    static String platformMessage(String body) {
        if (body == null || body.isEmpty()) {
            return "";
        }
        try {
            org.json.JSONObject j =
                    new org.json.JSONObject(body);
            String m = j.optString("message", "");
            if (m != null && !m.isEmpty()) {
                return trimMsg(m);
            }
        } catch (Throwable ignored) {
        }
        return trimMsg(body);
    }

    private static String trimMsg(String s) {
        if (s == null) {
            return "";
        }
        String t = s.replace('\n', ' ')
                .replace('\r', ' ').trim();
        return t.length() > 160
                ? t.substring(0, 160) : t;
    }
}
