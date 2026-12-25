package com.chenan.flymebobo;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.util.Log;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * v995: 语音播报「借道优先」腿的混合直连实现
 * （SystemUI 侧）——不再借 Aicy 的播放管理器
 * （v994 真机 + 反编译实锤：enqueue 的 spoke 只
 * 是入队回执，条目要穿会话五道关，试听无会话必
 * 被静默吞音频，见 aicy-tts-直连接口调研.md §5）。
 * 改按调研报告 §4 的混合方案：BizToken 由 Aicy
 * 进程内的 AicyTts 钩 BizTokenProvider 抄出递过
 * 来（账号 token 与 native 签名全程不出 Aicy），
 * 合成请求由本类自己发、音频自己放：
 *
 *   POST https://mcp-gw.flyme.com/gateway/
 *        bytedance-tts/tts_synthesize
 *   头：Authorization: Bearer <BizToken>（v997
 *        字节码实锤：BizAuthPlugin 的 HttpSend 拦
 *        截器 lambda BizAuthPluginKt$BizAuthPlugin
 *        $2$2 在 classes3.dex 中以 "Bearer " 拼
 *        token 后按 "Authorization" 头 append，别
 *        无其他鉴权头）、X-Api-Request-Id /
 *        X-Request-ID（客户端实锤的两个头）、
 *        Content-Type: json。
 *   体：逐字复刻 DoubaoTtsApiClient 的拼装
 *        （v999 在 classes3.dex 把 synthesize$1
 *        的 invokeSuspend 强行反编译 + 字节码复
 *        核，逐项对齐）：
 *        {"user":{"uid":"agentos"}（user writer
 *        实锤只有 uid 一项），"req_params":{
 *        "text":…,"speaker":"zh_female_vv_
 *        uranus_bigtts"（v997 改「微微」，wei
 *        定；ID 实锤见 SPEAKER 常量注）、
 *        "audio_params":{"format":"pcm",
 *        "sample_rate":24000,"speech_rate":20}
 *        （speech_rate 是 speed 的线性映射
 *        (speed-1)*80+20、clamp[-50,100]，speed
 *        =1.0 时实锤 =20——v995 的 0 是推定、错
 *        的；v1000 起 speed/pitch 吃 wei 的语速/
 *        音调滑杆倍率、经 speechRateFor/pitchFor
 *        换算，默认 1.0 时与此处逐字一致），"additions":"<字符串化的 JSON：
 *        context_texts=[TtsConfig 默认新闻播报
 *        语气],post_process.pitch=0（pitch=1.0
 *        映射实锤：rint((p-1)/0.2)*4 clamp ±4）>"}}
 *   头：X-Api-Request-Id = "agentos-tts-<0..9999
 *        随机>-<毫秒>"、X-Request-ID = 去横线
 *        UUID（均为客户端实锤形状，v999 对齐；
 *        此前两枚都发整 UUID、带横线）。
 *   响应：SSE 只认 "data: "（带空格）开头的行；
 *        payload 是信封 JSON {code,message,
 *        data}——**音频不在 base64Audio 键下**
 *        （v995 按状态机局部变量名误读，那只是
 *        变量名）：code==0 的事件里，**data 字
 *        段的字符串内容本身就是 base64**，解码
 *        即裸 PCM(24000Hz/单声道/16bit)，边收边
 *        喂自有 AudioTrack；code=20000000 是网
 *        关 OK 信封、其他非 0 是会话事件，客户
 *        端都只记账不取音频（v999 字节码实锤：
 *        065a 处 code!=0 直接跳过 data 提取，
 *        data 还须非 JsonNull 的 JsonPrimitive）。
 *
 * 全程在调用线程同步完成（VoiceAnnouncer 的串
 * 行工作线程 / 试听线程），返回结构化结果供上层
 * 打日志与决定回退：已播出任何字节后失败报
 * PLAYED_PARTIAL，上层不许再回退系统 TTS 防双
 * 声。FAIL-OPEN：异常只进结果，不外抛。
 */
public class AicyDirectTts {

    public static final int ST_OK = 0;
    public static final int ST_HTTP_ERROR = 1;
    public static final int ST_NO_AUDIO = 2;
    public static final int ST_PLAYED_PARTIAL = 3;
    public static final int ST_FAILED = 4;

    public static final String ENDPOINT =
            "https://mcp-gw.flyme.com/gateway/"
                    + "bytedance-tts/tts_synthesize";
    // v997: 默认音色改「微微」（wei 定）——ID 实
    // 锤自 Aicy 13.0.87 自家音色表（callagent
    // x0：("zh_female_vv_uranus_bigtts", "微微
    // 女声")，且是通话翻译的默认发音人）；网关侧
    // 的 CloudTtsConfig 缺省仍是云舟男声，这里是
    // 我们直连请求的显式指定，覆盖其缺省。
    // v999 复核：全 APK 只有 vv 与云舟两枚 bigtts
    // ID；vv 的引用全在通话翻译线（InCallPresenter
    // 的 translate.rx/tx.tts 远端配置默认值、同栈
    // TtsConfig.speaker），网关线本身不引用它、
    // 也没有任何「网关拒收 vv / 需另填模型参数」
    // 的证据——按 wei 口径无证据不换，保留微微；
    // 若真机仍无音频，先看 raw= 诊断里网关的回
    // 话再定嫌疑。
    // v1002: 本常量降为「默认音色」——设置页可
    // 在候选表里改选（FeatureFlags.voiceSpeaker，
    // 默认仍是这一款），发声时现读所选值拼请求，
    // 本常量只作缺省与请求体函数的兜底。
    public static final String SPEAKER =
            "zh_female_vv_uranus_bigtts";
    public static final int SAMPLE_RATE = 24000;
    private static final String CONTEXT_TEXT =
            "请用平静、客观、不带任何情绪的语气"
                    + "朗读，像新闻播报一样平稳";

    private static final int CONNECT_TIMEOUT_MS =
            8000;
    private static final int READ_TIMEOUT_MS =
            30000;

    public static final class Result {
        public int status = ST_FAILED;
        public int httpCode = -1;
        public long audioBytes = 0;
        public int chunks = 0;
        /** 失败定位：token/http/connect/sse/play。 */
        public String stage = "?";
        public String detail = "";
        /** v999: 响应流开头原文（截断 300 字）——
         *  无音频/失败时随日志打出，下次真机一眼
         *  看清网关到底回了什么。 */
        public String rawHead = "";
        /** v1002: 本次请求用的音色 ID——随结果进
         *  日志，真机一轮试听后按 speaker 清点网
         *  关认了哪几款。 */
        public String speaker = "";
        /** v1156: 抓取版合成（synthesizeToBytes）
         *  的 PCM 成品（24kHz/16bit/单声道，与播
         *  放版同口径）；播放版恒 null。 */
        public byte[] audio;
        /** v1177: 播放实况（装表）——钉制/路由/
         *  焦点/音量/播放头，synthesizeAndPlay
         *  回填，VoiceAnnouncer 据此打 Voice
         *  play 回执。trackPlayed=false 表示本
         *  次没建轨没出声（没证/HTTP 失败等），
         *  上层不打播放回执。 */
        public boolean trackPlayed;
        public boolean pinAttempted;
        public boolean pinOk;
        public String pinDevice = "";
        /** none=钉上了 / repinned=复钉后落位 /
         *  default-route=钉不住已放回默认路由 /
         *  unpinned=本次没要求钉 / verify-fail。 */
        public String pinFallback = "";
        public String routed = "";
        public boolean focusGranted;
        public int streamVol = -1;
        public int streamMax = -1;
        public int playState = -1;
        public long headFrames = -1;
        public long totalFrames = 0;

        @Override
        public String toString() {
            return "status=" + status + " http="
                    + httpCode + " stage=" + stage
                    + " speaker=" + speaker
                    + " bytes=" + audioBytes
                    + " chunks=" + chunks
                    + (detail == null || detail.isEmpty()
                            ? "" : " detail=" + detail);
        }
    }

    private AicyDirectTts() {
    }

    // ------------------------------------------------------------------
    // 纯函数（无 Android 依赖，JVM harness 直验）
    // ------------------------------------------------------------------

    /** JSON 字符串转义（只处理字符串值用）。 */
    static String esc(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(
                s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"':
                    sb.append("\\\"");
                    break;
                case '\\':
                    sb.append("\\\\");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format(
                                "\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        return sb.toString();
    }

    /** v1000: speed 倍率 → speech_rate（v999 字节
     *  码实锤映射的函数化，此前 buildBodyJson 写死
     *  speed=1.0 的 20）：speed≥1 时 (speed-1)*80
     *  +20，speed<1 时 (speed-1)*140+20，clamp
     *  [-50,100]。speed=1.0 → 20、2.0 → 100、
     *  0.5 → -50。 */
    static int speechRateFor(float speed) {
        double v = speed >= 1f
                ? (speed - 1.0) * 80.0 + 20.0
                : (speed - 1.0) * 140.0 + 20.0;
        int r = (int) Math.round(v);
        if (r < -50) {
            return -50;
        }
        if (r > 100) {
            return 100;
        }
        return r;
    }

    /** v1000: pitch 倍率 → post_process.pitch
     *  （v999 实锤：rint((p-1)/0.2)*4、clamp ±4；
     *  p=1.0 → 0、1.2 → 4、0.8 → -4；±0.4 两档在
     *  客户端映射里同饱和到 ±4）。 */
    static int pitchFor(float pitch) {
        long v = Math.round((pitch - 1.0) / 0.2) * 4;
        if (v < -4) {
            return -4;
        }
        if (v > 4) {
            return 4;
        }
        return (int) v;
    }

    /** 请求体：逐字复刻 DoubaoTtsApiClient 的拼装
     *  形状（见类头注）。additions 是被字符串化的
     *  JSON（客户端实锤 e.j(xVar,"additions",
     *  xVar2.a().toString())）。v1000: speech_rate
     *  与 pitch 改按 wei 的语速/音调滑杆倍率换算
     *  （speechRateFor / pitchFor，映射均 v999 字
     *  节码实锤；倍率默认 1.0 时与 v999 写死值逐
     *  字一致：speech_rate=20、pitch=0）。 */
    static String buildBodyJson(String text,
            float speed, float pitch) {
        return buildBodyJson(text, speed, pitch,
                SPEAKER);
    }

    /** v1002: 带音色的请求体——speaker 由设置页
     *  单选决定、发声时现读（FeatureFlags
     *  .voiceSpeaker，已在 parse 处按候选表验过）；
     *  空值回默认微微。 */
    static String buildBodyJson(String text,
            float speed, float pitch, String speaker) {
        if (speaker == null || speaker.isEmpty()) {
            speaker = SPEAKER;
        }
        String additions = "{\"context_texts\":[\""
                + esc(CONTEXT_TEXT)
                + "\"],\"post_process\":{\"pitch\":"
                + pitchFor(pitch) + "}}";
        return "{\"user\":{\"uid\":\"agentos\"},"
                + "\"req_params\":{\"text\":\""
                + esc(text)
                + "\",\"speaker\":\"" + speaker
                + "\",\"audio_params\":{\"format\":"
                + "\"pcm\",\"sample_rate\":"
                + SAMPLE_RATE + ",\"speech_rate\":"
                + speechRateFor(speed) + "},"
                + "\"additions\":\"" + esc(additions)
                + "\"}}";
    }

    /** 从一行 SSE data 内容（已剥 "data:" 前缀的
     *  信封 JSON）里取音频：v999 字节码实锤——音
     *  频是信封 **data 字段的字符串内容本身**
     *  （base64），没有 base64Audio 这个键（那是
     *  客户端状态机的局部变量名，v995 误读）。没
     *  有 data 字段返回 null。base64 字符集不含
     *  引号/转义，定点提取足够且不引 org.json
     *  （保持本类可在 JVM 直验）。 */
    static String extractDataAudio(String json) {
        return extractJsonString(json, "data");
    }

    /** 从一行 SSE data 里取 code（整数）；没有返
     *  回 -1。 */
    static int extractCode(String json) {
        if (json == null) {
            return -1;
        }
        int i = json.indexOf("\"code\"");
        if (i < 0) {
            return -1;
        }
        int colon = json.indexOf(':', i + 6);
        if (colon < 0) {
            return -1;
        }
        int p = colon + 1;
        while (p < json.length()
                && (json.charAt(p) == ' '
                        || json.charAt(p) == '\t')) {
            p++;
        }
        int start = p;
        if (p < json.length()
                && json.charAt(p) == '-') {
            p++;
        }
        while (p < json.length()
                && Character.isDigit(json.charAt(p))) {
            p++;
        }
        if (p == start) {
            return -1;
        }
        try {
            return Integer.parseInt(
                    json.substring(start, p));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** 极小 JSON 字符串字段提取：找 "key" 后第一
     *  个冒号后的字符串值，处理 \" \\ \/ \n 等转
     *  义。找不到返回 null。 */
    static String extractJsonString(String json,
            String key) {
        if (json == null || key == null) {
            return null;
        }
        String needle = "\"" + key + "\"";
        int i = json.indexOf(needle);
        if (i < 0) {
            return null;
        }
        int colon = json.indexOf(':', i + needle.length());
        if (colon < 0) {
            return null;
        }
        int p = colon + 1;
        while (p < json.length()
                && (json.charAt(p) == ' '
                        || json.charAt(p) == '\t')) {
            p++;
        }
        if (p >= json.length()
                || json.charAt(p) != '"') {
            return null;
        }
        p++;
        StringBuilder sb = new StringBuilder();
        while (p < json.length()) {
            char c = json.charAt(p);
            if (c == '\\' && p + 1 < json.length()) {
                char n = json.charAt(p + 1);
                switch (n) {
                    case 'n':
                        sb.append('\n');
                        break;
                    case 't':
                        sb.append('\t');
                        break;
                    case 'r':
                        sb.append('\r');
                        break;
                    case '/':
                        sb.append('/');
                        break;
                    case 'u':
                        if (p + 5 < json.length()) {
                            try {
                                sb.append((char) Integer
                                        .parseInt(json
                                                .substring(
                                                        p + 2,
                                                        p + 6),
                                                16));
                            } catch (Throwable ignored) {
                            }
                            p += 4;
                        }
                        break;
                    default:
                        sb.append(n);
                        break;
                }
                p += 2;
                continue;
            }
            if (c == '"') {
                return sb.toString();
            }
            sb.append(c);
            p++;
        }
        return null;
    }

    /** base64 → PCM 字节（java.util.Base64 双端
     *  可用：Android API 26+ 与 JVM 同签名，生产
     *  与 harness 走同一份代码）。 */
    static byte[] decodeB64(String b64) {
        if (b64 == null || b64.isEmpty()) {
            return new byte[0];
        }
        try {
            return java.util.Base64.getMimeDecoder()
                    .decode(b64);
        } catch (Throwable t) {
            return new byte[0];
        }
    }

    // ------------------------------------------------------------------
    // 合成 + 播放（Android 侧，同步执行）
    // ------------------------------------------------------------------

    /** v1137: 出口钉扬声器时由 VoiceAnnouncer
     * 在 synthesizeAndPlay 入口解析好的内置扬声
     * 器设备，newTrack 建轨时钉上（交付串行、
     * 单线程进出，入口设、出口清）。null = 不
     * 钉、走系统默认路由（旧行为）。 */
    private static volatile
            android.media.AudioDeviceInfo
            sForceSpeakerDevice;

    /** v1177: newTrack 最近一次钉制的结果（入
     *  口设 sForceSpeakerDevice、建轨时写、内
     *  层读回填 Result；交付串行单线程，口径
     *  与 sForceSpeakerDevice 同）。旧版 set-
     *  PreferredDevice 的返回值被连同异常一
     *  起吞掉——钉没钉上从来无人知道。 */
    private static boolean sPinOk;
    private static String sPinDeviceDesc = "";

    /** v1309: 真开口钩子——VoiceAnnouncer 在
     *  deliverDirect 里按条目置位（闭包带 node/
     *  len）、调完清掉；首个音频块建轨 play() 后
     *  立刻回调，行标时间就是语音真正开口那一
     *  刻（Voice play 回执是 drainTrack 等播完
     *  后才打的，量出来的是音频长度、不是延迟）。
     *  钩子抛错绝不许断播放。 */
    static volatile Runnable sPlayStartHook;

    // v1354（wei 2026-12-20 定，预览「打开面板停止播
    // 报预览」已点头）：面板打开停播——VoiceAnnouncer.
    // onPanelOpened 调 requestStop()，本腿当场停。代
    // 次制：每停一次 sStopSeq +1；synthesizeAndPlay-
    // Inner 入口记下当刻代次，播途中代次变了即断流
    // 回 ST_PLAYED_PARTIAL（已播过的算播过、没播的
    // 不续，上层不回退防双声）。sCurrentTrack／sCur-
    // rentConn：在播的轨与在读的 SSE 连接（建好即
    // 记、finally 清）——requestStop 当场停轨＋断连
    // 接，readLine 在 30 秒读超时里卡着也能立刻松
    // 开；只停播放版，抓取版 synthesizeToBytes 不
    // 出声、不走这套（主设备替副设备合成不受本机面
    // 板影响）。
    private static volatile long sStopSeq = 0;
    private static volatile AudioTrack sCurrentTrack;
    private static volatile java.net.HttpURLConnection
            sCurrentConn;

    /** v1354: 面板打开停播——代次 +1，并当场停掉
     *  在播的轨、断开在读的 SSE 连接。任何线程可调；
     *  没在播时只是代次 +1，下一次播放入口记新代次、
     *  不受影响。 */
    public static void requestStop() {
        sStopSeq++;
        AudioTrack t = sCurrentTrack;
        if (t != null) {
            try {
                t.stop();
            } catch (Throwable ignored) {
            }
        }
        java.net.HttpURLConnection c = sCurrentConn;
        if (c != null) {
            try {
                c.disconnect();
            } catch (Throwable ignored) {
            }
        }
    }

    /** v1177: 设备描述（type 名/产品名/#id），
     *  回执用——「声音到底钉到哪、最后从哪
     *  出」要能一眼认出设备。 */
    static String devDesc(
            android.media.AudioDeviceInfo d) {
        if (d == null) {
            return "none";
        }
        try {
            return typeName(d.getType()) + "/"
                    + String.valueOf(
                            d.getProductName())
                    + "#" + d.getId();
        } catch (Throwable t) {
            return "unknown";
        }
    }

    static String typeName(int t) {
        switch (t) {
            case android.media.AudioDeviceInfo
                    .TYPE_BUILTIN_EARPIECE:
                return "builtin-earpiece";
            case android.media.AudioDeviceInfo
                    .TYPE_BUILTIN_SPEAKER:
                return "builtin-speaker";
            case android.media.AudioDeviceInfo
                    .TYPE_BUILTIN_SPEAKER_SAFE:
                return "builtin-speaker-safe";
            case android.media.AudioDeviceInfo
                    .TYPE_WIRED_HEADSET:
                return "wired-headset";
            case android.media.AudioDeviceInfo
                    .TYPE_WIRED_HEADPHONES:
                return "wired-headphones";
            case android.media.AudioDeviceInfo
                    .TYPE_BLUETOOTH_SCO:
                return "bt-sco";
            case android.media.AudioDeviceInfo
                    .TYPE_BLUETOOTH_A2DP:
                return "bt-a2dp";
            case android.media.AudioDeviceInfo
                    .TYPE_USB_DEVICE:
                return "usb-device";
            case android.media.AudioDeviceInfo
                    .TYPE_USB_HEADSET:
                return "usb-headset";
            case android.media.AudioDeviceInfo
                    .TYPE_HEARING_AID:
                return "hearing-aid";
            case android.media.AudioDeviceInfo
                    .TYPE_BLE_HEADSET:
                return "ble-headset";
            case android.media.AudioDeviceInfo
                    .TYPE_BLE_SPEAKER:
                return "ble-speaker";
            default:
                return "type" + t;
        }
    }

    public static Result synthesizeAndPlay(
            Context ctx, String bizToken,
            String text) {
        return synthesizeAndPlay(ctx, bizToken,
                text, false);
    }

    public static Result synthesizeAndPlay(
            Context ctx, String bizToken,
            String text, boolean forceSpeaker) {
        if (forceSpeaker && ctx != null) {
            sForceSpeakerDevice = VoiceAnnouncer
                    .builtinSpeakerDevice(ctx);
        } else {
            sForceSpeakerDevice = null;
        }
        try {
            return synthesizeAndPlayInner(ctx,
                    bizToken, text);
        } finally {
            sForceSpeakerDevice = null;
        }
    }

    /** v1156: 抓取版合成——与 synthesizeAndPlay
     *  同请求/同 SSE 解析，但不建 AudioTrack、不
     *  抢焦点、不出声，PCM 累进内存回带（Result.
     *  audio）。用途：主设备替副设备合成（数据走
     *  主设备·语音委托），成品经 LanSync 回传、
     *  副设备本地播放。超过 maxBytes 立刻断流回
     *  ST_FAILED/detail=too-big（调用方据此回落
     *  本机腿，不许拖住播报）。音色/语速/音调同
     *  播放版现读本机 FeatureFlags（主设备用自己
     *  的腿设置，天经地义）。 */
    public static Result synthesizeToBytes(
            Context ctx, String bizToken,
            String text, int maxBytes) {
        Result r = new Result();
        r.speaker = FeatureFlags.parseVoiceSpeaker(
                FeatureFlags.voiceSpeaker);
        if (bizToken == null || bizToken.isEmpty()) {
            r.stage = "token";
            r.detail = "empty token";
            return r;
        }
        HttpURLConnection conn = null;
        try {
            String reqId = "agentos-tts-"
                    + new java.util.Random()
                            .nextInt(10000)
                    + "-" + System.currentTimeMillis();
            String xReqId = UUID.randomUUID().toString()
                    .replace("-", "");
            URL url = new URL(ENDPOINT);
            conn = (HttpURLConnection) url
                    .openConnection();
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Authorization",
                    "Bearer " + bizToken);
            conn.setRequestProperty("Content-Type",
                    "application/json");
            conn.setRequestProperty("Accept",
                    "text/event-stream");
            conn.setRequestProperty("X-Api-Request-Id",
                    reqId);
            conn.setRequestProperty("X-Request-ID",
                    xReqId);
            byte[] body = buildBodyJson(text,
                    FeatureFlags.voiceRate,
                    FeatureFlags.voicePitch,
                    r.speaker)
                    .getBytes(StandardCharsets.UTF_8);
            conn.setRequestProperty("Content-Length",
                    String.valueOf(body.length));
            r.stage = "connect";
            OutputStream os = conn.getOutputStream();
            os.write(body);
            os.flush();
            os.close();
            r.httpCode = conn.getResponseCode();
            if (r.httpCode == 401) {
                r.status = ST_HTTP_ERROR;
                r.stage = "http";
                r.detail = "401 unauthorized";
                return r;
            }
            if (r.httpCode != 200) {
                r.status = ST_HTTP_ERROR;
                r.stage = "http";
                r.detail = "http " + r.httpCode + " "
                        + readSnippet(
                                conn.getErrorStream());
                return r;
            }
            r.stage = "sse";
            InputStream in = conn.getInputStream();
            BufferedReader br = new BufferedReader(
                    new InputStreamReader(in,
                            StandardCharsets.UTF_8));
            java.io.ByteArrayOutputStream bos =
                    new java.io.ByteArrayOutputStream();
            String line;
            int lastCode = -1;
            String lastMsg = null;
            StringBuilder rawHead = new StringBuilder();
            while ((line = br.readLine()) != null) {
                if (rawHead.length() < 300) {
                    String t = line.trim();
                    if (!t.isEmpty()) {
                        if (rawHead.length() > 0) {
                            rawHead.append(" | ");
                        }
                        int room = 300
                                - rawHead.length();
                        rawHead.append(t, 0, Math.min(
                                room, t.length()));
                    }
                }
                String s = line.trim();
                if (s.isEmpty()) {
                    continue;
                }
                if (s.startsWith("data:")) {
                    s = s.substring(5).trim();
                } else if (s.startsWith("event:")
                        || s.startsWith("id:")
                        || s.startsWith("retry:")) {
                    continue;
                }
                if (s.isEmpty() || "[DONE]".equals(s)) {
                    continue;
                }
                if (!s.startsWith("{")) {
                    continue;
                }
                int code = extractCode(s);
                String msg = extractJsonString(s,
                        "message");
                if (msg != null) {
                    lastMsg = msg;
                }
                if (code > 0) {
                    lastCode = code;
                    continue;
                }
                String b64 = extractDataAudio(s);
                if (b64 == null || b64.isEmpty()
                        || "null".equals(b64)) {
                    continue;
                }
                byte[] pcm = decodeB64(b64);
                if (pcm.length == 0) {
                    continue;
                }
                if (bos.size() + pcm.length
                        > maxBytes) {
                    r.status = ST_FAILED;
                    r.stage = "capture";
                    r.detail = "too-big cap="
                            + maxBytes;
                    r.audioBytes = bos.size();
                    return r;
                }
                bos.write(pcm, 0, pcm.length);
                r.audioBytes += pcm.length;
                r.chunks++;
            }
            r.rawHead = rawHead.toString();
            if (r.audioBytes <= 0) {
                r.status = ST_NO_AUDIO;
                r.stage = "sse";
                r.detail = "no audio in stream"
                        + " lastCode=" + lastCode
                        + " lastMsg=" + lastMsg;
                return r;
            }
            r.audio = bos.toByteArray();
            r.status = ST_OK;
            r.stage = "done";
            r.detail = "lastCode=" + lastCode;
            return r;
        } catch (Throwable t) {
            Log.i("flymebobo", "AicyDirectTts capture"
                    + " fail " + t);
            if (r.status == ST_FAILED) {
                r.detail = String.valueOf(t);
            }
            return r;
        } finally {
            if (conn != null) {
                try {
                    conn.disconnect();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static Result synthesizeAndPlayInner(
            Context ctx, String bizToken,
            String text) {
        Result r = new Result();
        // v1002: 音色在入口就定格进 Result——连没
        // 证这种早期失败的日志也带得上 speaker。
        r.speaker = FeatureFlags.parseVoiceSpeaker(
                FeatureFlags.voiceSpeaker);
        if (bizToken == null || bizToken.isEmpty()) {
            r.stage = "token";
            r.detail = "empty token";
            return r;
        }
        // v1354: 本次播放的停播代次快照——播途中
        // 面板打开（代次变）即断流；入口前已经停
        // 过的不算（代次已记进快照）。
        long stopSeq0 = sStopSeq;
        HttpURLConnection conn = null;
        AudioTrack track = null;
        AudioManager am = null;
        AudioFocusRequest focusReq = null;
        boolean focusGranted = false;
        boolean routeChecked = false;
        try {
            // v999: 请求头 ID 形状对齐客户端实锤——
            // X-Api-Request-Id = "agentos-tts-" +
            // [0,9999] 随机数 + "-" + 当前毫秒；
            // X-Request-ID = UUID 去掉横线。此前两
            // 枚都发带横线的整 UUID，与实锤不符。
            String reqId = "agentos-tts-"
                    + new java.util.Random()
                            .nextInt(10000)
                    + "-" + System.currentTimeMillis();
            String xReqId = UUID.randomUUID().toString()
                    .replace("-", "");
            URL url = new URL(ENDPOINT);
            conn = (HttpURLConnection) url
                    .openConnection();
            // v1354: 在读的连接记下来，面板打开时
            // requestStop 当场断开（readLine 30 秒
            // 读超时里卡着也能立刻松开）。
            sCurrentConn = conn;
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            // 鉴权头（v997 字节码实锤）：BizAuth-
            // Plugin 的拦截器就是 "Authorization:
            // Bearer <token>"，与此处逐字一致——
            // 401 的嫌疑不在头名，在证种（总线）或
            // 证本身，由上层换新 token 重试一次后
            // 分层判定。
            conn.setRequestProperty("Authorization",
                    "Bearer " + bizToken);
            conn.setRequestProperty("Content-Type",
                    "application/json");
            conn.setRequestProperty("Accept",
                    "text/event-stream");
            conn.setRequestProperty("X-Api-Request-Id",
                    reqId);
            conn.setRequestProperty("X-Request-ID",
                    xReqId);
            // v1000: 语速/音调倍率发声时现读（设置页
            // 滑杆改完下一条即生效）。
            // v1002: 音色同样现读所选 speaker（入口
            // 已定格进 r.speaker，设置页单选改完下
            // 一条即生效）。
            byte[] body = buildBodyJson(text,
                    FeatureFlags.voiceRate,
                    FeatureFlags.voicePitch,
                    r.speaker)
                    .getBytes(StandardCharsets.UTF_8);
            conn.setRequestProperty("Content-Length",
                    String.valueOf(body.length));
            r.stage = "connect";
            OutputStream os = conn.getOutputStream();
            os.write(body);
            os.flush();
            os.close();
            r.httpCode = conn.getResponseCode();
            if (r.httpCode == 401) {
                r.status = ST_HTTP_ERROR;
                r.stage = "http";
                r.detail = "401 unauthorized"
                        + " (header=Authorization"
                        + " Bearer proven; token kind"
                        + " or token itself suspect)";
                return r;
            }
            if (r.httpCode != 200) {
                r.status = ST_HTTP_ERROR;
                r.stage = "http";
                r.detail = "http " + r.httpCode + " "
                        + readSnippet(
                                conn.getErrorStream());
                return r;
            }
            r.stage = "sse";
            // 音频焦点：与系统 TTS 腿同款（瞬时、
            // 可压低他人），念完释放。
            if (ctx != null) {
                try {
                    am = (AudioManager) ctx
                            .getSystemService(
                                    Context
                                            .AUDIO_SERVICE);
                    if (am != null) {
                        AudioAttributes attrs =
                                new AudioAttributes
                                        .Builder()
                                        .setUsage(
                                                AudioAttributes
                                                        .USAGE_NOTIFICATION)
                                        .setContentType(
                                                AudioAttributes
                                                        .CONTENT_TYPE_SPEECH)
                                        .build();
                        focusReq = new AudioFocusRequest
                                .Builder(AudioManager
                                        .AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                                .setAudioAttributes(attrs)
                                .setWillPauseWhenDucked(
                                        false)
                                .build();
                        focusGranted = am
                                .requestAudioFocus(
                                        focusReq)
                                == AudioManager
                                        .AUDIOFOCUS_REQUEST_GRANTED;
                    }
                } catch (Throwable ignored) {
                }
            }
            InputStream in = conn.getInputStream();
            BufferedReader br = new BufferedReader(
                    new InputStreamReader(in,
                            StandardCharsets.UTF_8));
            String line;
            int lastCode = -1;
            String lastMsg = null;
            int nonJsonLines = 0;
            // v999: 响应流开头原文（截断 300 字），
            // 无音频/失败时随结果带回打日志。
            StringBuilder rawHead = new StringBuilder();
            while ((line = br.readLine()) != null) {
                // v1354: 播途中打开面板——断流（已播
                // 过的算播过、没播的不续；finally 停
                // 轨收声，上层不回退防双声）。
                if (sStopSeq != stopSeq0) {
                    r.status = ST_PLAYED_PARTIAL;
                    r.stage = "play";
                    r.detail = "panel-stop";
                    return r;
                }
                if (rawHead.length() < 300) {
                    String t = line.trim();
                    if (!t.isEmpty()) {
                        if (rawHead.length() > 0) {
                            rawHead.append(" | ");
                        }
                        int room = 300 - rawHead.length();
                        rawHead.append(t, 0, Math.min(
                                room, t.length()));
                    }
                }
                String s = line.trim();
                if (s.isEmpty()) {
                    continue;
                }
                // v999: 客户端只认 "data: "（带空格）
                // 开头；这里剥 "data:" 后 trim，等价
                // 且对无空格变体宽容。
                if (s.startsWith("data:")) {
                    s = s.substring(5).trim();
                } else if (s.startsWith("event:")
                        || s.startsWith("id:")
                        || s.startsWith("retry:")) {
                    continue;
                }
                if (s.isEmpty() || "[DONE]".equals(s)) {
                    continue;
                }
                if (!s.startsWith("{")) {
                    nonJsonLines++;
                    continue;
                }
                int code = extractCode(s);
                String msg = extractJsonString(s,
                        "message");
                if (msg != null) {
                    lastMsg = msg;
                }
                if (code > 0) {
                    // v999 字节码实锤：非 0 code 是信
                    // 封/会话事件（20000000=网关 OK 信
                    // 封，其余=会话事件），客户端只记
                    // 账、绝不在这类事件里取音频。
                    lastCode = code;
                    continue;
                }
                // code==0（或无 code 字段，客户端同
                // 口径按 0 处理）：音频在 data 字段
                // 的字符串内容里（base64 本身）。
                String b64 = extractDataAudio(s);
                if (b64 == null || b64.isEmpty()
                        || "null".equals(b64)) {
                    continue;
                }
                byte[] pcm = decodeB64(b64);
                if (pcm.length == 0) {
                    continue;
                }
                if (track == null) {
                    // v1354: 建轨前再对一次代次——建
                    // 轨期间打开面板的，不开口直接断
                    // 流（回 ST_PLAYED_PARTIAL，上层
                    // 不回退）。
                    if (sStopSeq != stopSeq0) {
                        r.stage = "play";
                        r.detail = "panel-stop";
                        r.status = ST_PLAYED_PARTIAL;
                        return r;
                    }
                    track = newTrack();
                    if (track == null) {
                        r.stage = "play";
                        r.detail = "AudioTrack"
                                + " create failed";
                        r.status = r.audioBytes > 0
                                ? ST_PLAYED_PARTIAL
                                : ST_FAILED;
                        return r;
                    }
                    track.play();
                    // v1354: 在播的轨记下来，面板打
                    // 开时 requestStop 当场停它。
                    sCurrentTrack = track;
                    // v1309: 真开口——首块建轨即
                    // 播，钩子行标时间就是开口时
                    // 刻（在 Voice play 回执之前，
                    // 那行是播完才打的）。
                    Runnable hook = sPlayStartHook;
                    if (hook != null) {
                        try {
                            hook.run();
                        } catch (Throwable ignored) {
                        }
                    }
                    // v1177: 装表回填——钉制三件
                    // （试没试/成没成/钉的哪台设
                    // 备）+ 焦点结果，收尾采样在
                    // finishPlay。
                    r.pinAttempted =
                            sForceSpeakerDevice != null;
                    r.pinOk = sPinOk;
                    r.pinDevice = sPinDeviceDesc;
                    r.focusGranted = focusGranted;
                    r.trackPlayed = true;
                }
                r.stage = "play";
                int off = 0;
                while (off < pcm.length) {
                    // v1354: 写轨途中打开面板——停喂
                    // （requestStop 已当场停轨，这里
                    // 是双保险；回 ST_PLAYED_PARTIAL，
                    // 上层不回退）。
                    if (sStopSeq != stopSeq0) {
                        r.status = ST_PLAYED_PARTIAL;
                        r.stage = "play";
                        r.detail = "panel-stop";
                        return r;
                    }
                    int w = track.write(pcm, off,
                            pcm.length - off);
                    if (w < 0) {
                        r.status = r.audioBytes > 0
                                ? ST_PLAYED_PARTIAL
                                : ST_FAILED;
                        r.detail = "AudioTrack write"
                                + " rc=" + w;
                        finishPlay(r, track, am);
                        return r;
                    }
                    off += w;
                }
                r.audioBytes += pcm.length;
                r.chunks++;
                if (!routeChecked) {
                    routeChecked = true;
                    verifyRoute(track, r);
                }
            }
            // v1000: 播完才算完——流读完时 AudioTrack
            // 缓冲里还压着最多约 1 秒（缓冲 = 采样率
            // ×2 字节）未播的尾巴，此前 finally 直接
            // stop 会把最后一截剪掉。等播放头追平已
            // 写帧数再收尾（超时兜底见 drainTrack，
            // 超时不改判结果）。
            if (track != null && r.audioBytes > 0) {
                drainTrack(track, r.audioBytes / 2,
                        stopSeq0);
            }
            // v1354: 等尾音期间打开面板——尾巴没播
            // 完，按断流算（不回退；finishPlay 的收
            // 尾采样随之跳过，面板停播行即为准）。
            if (sStopSeq != stopSeq0) {
                r.status = ST_PLAYED_PARTIAL;
                r.stage = "play";
                r.detail = "panel-stop";
                return r;
            }
            // v1177: 收尾采样（stop 在 finally、
            // 在此之后，采样必须赶在前面）。
            if (track != null) {
                finishPlay(r, track, am);
            }
            r.rawHead = rawHead.toString();
            if (r.audioBytes <= 0) {
                r.status = ST_NO_AUDIO;
                r.stage = "sse";
                r.detail = "no audio in stream"
                        + " lastCode=" + lastCode
                        + " lastMsg=" + lastMsg
                        + " nonJsonLines=" + nonJsonLines;
                return r;
            }
            r.status = ST_OK;
            r.stage = "done";
            r.detail = "lastCode=" + lastCode
                    + (focusGranted ? "" : " noFocus");
            return r;
        } catch (Throwable t) {
            Log.i("flymebobo", "AicyDirectTts fail "
                    + t);
            // v1362: 面板停播打断（requestStop 断连）
            // 不是真失败——代次变了说明是开面板取
            // 消的，单独报 panel-stop，上层不记失
            // 败、不标 down、不回落；收尾采样也跳
            // 过（与播途中各断流点同口径）。
            if (sStopSeq != stopSeq0) {
                r.status = ST_PLAYED_PARTIAL;
                r.stage = "play";
                r.detail = "panel-stop";
                return r;
            }
            if (track != null) {
                finishPlay(r, track, am);
            }
            if (r.status == ST_FAILED) {
                r.detail = String.valueOf(t);
                if (r.audioBytes > 0) {
                    r.status = ST_PLAYED_PARTIAL;
                }
            }
            return r;
        } finally {
            // v1354: 在播记号随本次播放一起清（只清
            // 自己那条轨／那条连接，串行交付不会撞
            // 上别条；抓取版不用这套）。
            if (sCurrentTrack == track) {
                sCurrentTrack = null;
            }
            if (sCurrentConn == conn) {
                sCurrentConn = null;
            }
            if (track != null) {
                try {
                    track.stop();
                } catch (Throwable ignored) {
                }
                try {
                    track.release();
                } catch (Throwable ignored) {
                }
            }
            if (am != null && focusReq != null
                    && focusGranted) {
                try {
                    am.abandonAudioFocusRequest(
                            focusReq);
                } catch (Throwable ignored) {
                }
            }
            if (conn != null) {
                try {
                    conn.disconnect();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /** v1000: 等 AudioTrack 把已写帧播完（播放头
     *  追平写入帧数）再让上层收尾；截止 = 剩余时
     *  长 + 2 秒兜底，超时/异常静默放弃（音频已写
     *  入，结果口径不变）。 */
    private static void drainTrack(AudioTrack track,
            long totalFrames, long stopSeq0) {
        try {
            long played0 = track
                    .getPlaybackHeadPosition()
                    & 0xffffffffL;
            long remain = totalFrames - played0;
            if (remain < 0) {
                remain = 0;
            }
            long deadline = System.currentTimeMillis()
                    + remain * 1000L / SAMPLE_RATE
                    + 2000;
            while (System.currentTimeMillis()
                    < deadline) {
                // v1354: 等尾音期间打开面板——不等
                // 播完，立刻回（requestStop 已停轨）。
                if (sStopSeq != stopSeq0) {
                    return;
                }
                long played = track
                        .getPlaybackHeadPosition()
                        & 0xffffffffL;
                if (played >= totalFrames) {
                    return;
                }
                Thread.sleep(40);
            }
        } catch (Throwable ignored) {
        }
    }

    /** v1177: 钉制落位校验 + 自愈。背景（真机
     *  实证）：v1162 把 force 放宽到「出口=扬
     *  声器即钉」后，借道腿回执全绿却无声；
     *  v1162 前同格 force=false 不钉、走默认
     *  路由时声音可闻。钉制是唯一新变量，而
     *  旧代码从不读 setPreferredDevice 返回
     *  值、从不看 getRoutedDevice——钉到哪
     *  里全是盲区。本法：首帧写完后读实际路
     *  由设备，不是内置扬声器就复钉一次；再
     *  不落位就撤钉放回默认路由（实证可闻的
     *  老路），宁可回到老行为也不许静默播
     *  放。结果记进 Result.pinFallback 供回
     *  执对账（最后一跳的真实落点由 Voice
     *  play 回执的 routed 字段下次钉死）。 */
    private static void verifyRoute(AudioTrack track,
            Result r) {
        android.media.AudioDeviceInfo want =
                sForceSpeakerDevice;
        if (want == null) {
            r.pinFallback = "unpinned";
            return;
        }
        try {
            android.media.AudioDeviceInfo rd =
                    track.getRoutedDevice();
            if (rd != null && rd.getType()
                    == android.media.AudioDeviceInfo
                            .TYPE_BUILTIN_SPEAKER) {
                r.pinFallback = "none";
                return;
            }
            boolean ok = false;
            try {
                ok = track.setPreferredDevice(want);
            } catch (Throwable ignored) {
            }
            try {
                Thread.sleep(30);
            } catch (Throwable ignored) {
            }
            rd = track.getRoutedDevice();
            if (rd != null && rd.getType()
                    == android.media.AudioDeviceInfo
                            .TYPE_BUILTIN_SPEAKER) {
                r.pinFallback = "repinned";
                r.pinOk = ok;
                return;
            }
            try {
                track.setPreferredDevice(null);
            } catch (Throwable ignored) {
            }
            r.pinFallback = "default-route";
        } catch (Throwable t) {
            r.pinFallback = "verify-fail";
        }
    }

    /** v1177: 播放收尾采样——实际路由设备、
     *  播放状态、播放头帧数（与总帧数对照可
     *  分辨「头根本没动」与「头动了但路由不
     *  对」）、通知流音量。必须在 stop/release
     *  之前采（finally 收尾在返回值之后，所
     *  以在各 return 前调用）。 */
    private static void finishPlay(Result r,
            AudioTrack track, AudioManager am) {
        try {
            if (track != null) {
                r.playState = track.getPlayState();
                r.headFrames = track
                        .getPlaybackHeadPosition()
                        & 0xffffffffL;
                r.totalFrames = r.audioBytes / 2;
                android.media.AudioDeviceInfo rd =
                        null;
                try {
                    rd = track.getRoutedDevice();
                } catch (Throwable ignored) {
                }
                r.routed = devDesc(rd);
            }
            if (am != null) {
                r.streamVol = am.getStreamVolume(
                        AudioManager
                                .STREAM_NOTIFICATION);
                r.streamMax = am.getStreamMaxVolume(
                        AudioManager
                                .STREAM_NOTIFICATION);
            }
        } catch (Throwable ignored) {
        }
    }

    private static AudioTrack newTrack() {
        try {
            AudioAttributes attrs =
                    new AudioAttributes.Builder()
                            .setUsage(AudioAttributes
                                    .USAGE_NOTIFICATION)
                            .setContentType(
                                    AudioAttributes
                                            .CONTENT_TYPE_SPEECH)
                            .build();
            AudioFormat fmt = new AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(
                            AudioFormat
                                    .CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat
                            .ENCODING_PCM_16BIT)
                    .build();
            int minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT);
            // v1177: 缓冲取 0.5s（24000B），不再
            // 用 1.0s（48000B）。真机日志实证
            // （v1176 全量样本统计）：整段 PCM
            // 小于缓冲的短播报（到家提醒恒 5 字
            // ≈46790B、下载完成 0.6–0.8s 片）在
            // 该机上播放头不推进、drainTrack 等
            // 满超时、stop 丢弃缓冲——回执全绿
            // 但无声；超过缓冲的播报（arrival/
            // msg/summary 全部 ≥62880B）因
            // write 阻塞被混音器持续拉走而正
            // 常。同为 download 节点：0.83s 片
            // 哑、1.64s 片正常，分界恰在旧缓冲
            // 48000B。缓冲减半后短片同样进入超
            // 缓冲体制，与普通播报同一播放行
            // 为——修在共享播放器上，不给单个
            // 节点打补丁。
            int buf = Math.max(minBuf,
                    SAMPLE_RATE);
            AudioTrack t = new AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(fmt)
                    .setBufferSizeInBytes(buf)
                    .setTransferMode(
                            AudioTrack.MODE_STREAM)
                    .build();
            if (t.getState()
                    != AudioTrack.STATE_INITIALIZED) {
                try {
                    t.release();
                } catch (Throwable ignored) {
                }
                return null;
            }
            // v1137: 出口钉扬声器——入口（Voice-
            // Announcer 交付判定）要求扬声器时，
            // 把这条轨道钉到内置扬声器；不钉时
            // 一个字不设、默认路由逐值不变。
            // v1177: setPreferredDevice 的返回
            // 值必须收下（旧版连同异常一起吞，
            // 钉没钉上无人知道）。
            android.media.AudioDeviceInfo spk =
                    sForceSpeakerDevice;
            sPinOk = false;
            sPinDeviceDesc = "";
            if (spk != null) {
                sPinDeviceDesc = devDesc(spk);
                try {
                    sPinOk = t.setPreferredDevice(
                            spk);
                } catch (Throwable ignored) {
                    sPinOk = false;
                }
            }
            return t;
        } catch (Throwable t) {
            return null;
        }
    }

    private static String readSnippet(InputStream in) {
        if (in == null) {
            return "";
        }
        try {
            byte[] buf = new byte[512];
            int n = in.read(buf);
            if (n <= 0) {
                return "";
            }
            return new String(buf, 0, n,
                    StandardCharsets.UTF_8)
                    .replace('\n', ' ')
                    .trim();
        } catch (Throwable t) {
            return "";
        }
    }
}
