package com.chenan.flymebobo;

/**
 * v1154: 自带 Key 通道语音合成的参数面（wei 定：
 * 自带 Key 接语音——他的 Key 是硅基流动，该平台
 * 有 OpenAI 同构的 /audio/speech 端点与 CosyVoice2
 * 预置音色；通道侧配置是合成参数的源头）：
 *
 * - 配置住 App 进程私有 prefs（flymebobo_ai）：
 *   aiTtsModel（语音模型，默认 FunAudioLLM/
 *   CosyVoice2-0.5B、可改文本）、aiTtsVoice（当前
 *   通道音色：预置短名或克隆 uri）、aiTtsClones
 *   （克隆名单，行格式 name\turi、多行拼接——不
 *   引 org.json，本类纯函数可在 JVM 直验）。
 * - 音色名单分两区：预置区（硅基流动 CosyVoice2
 *   的 8 个预置，合成时 voice = 模型名 + ":" +
 *   短名）＋克隆区（用户上传克隆拿回的 speech:
 *   uri，合成时 voice = uri 本身）。克隆只走上
 *   传一条路（v1154 wei 纠正分类：预设＋克隆两
 *   类，零样本随请求克隆不做）。
 * - Key 永不进本类：合成/上传/删除的 HTTP 在
 *   OwnKeyTtsBridge（App 进程）里拿解密后的 Key
 *   拼请求，本类只管参数形状。
 */
public final class OwnKeyTts {

    public static final String MODEL_DEFAULT =
            "FunAudioLLM/CosyVoice2-0.5B";
    /** v1155: 语音模型可选清单（wei 定：可选＋可
     *  改）——预置三款全名以硅基流动官方模型名为
     *  准（2026-12-08 写前核对官方模型广场：
     *  CosyVoice2 与 IndexTTS-2 同名、MOSS-TTSD
     *  带 fnlp/ 前缀），清单之外照样可在框里手填
     *  任意模型名（parseModel 不拦）。 */
    public static final String MODEL_COSY =
            "FunAudioLLM/CosyVoice2-0.5B";
    public static final String MODEL_INDEXTTS2 =
            "IndexTeam/IndexTTS-2";
    public static final String MODEL_MOSS =
            "fnlp/MOSS-TTSD-v0.5";
    public static final String[] MODEL_PRESETS = {
            MODEL_COSY, MODEL_INDEXTTS2, MODEL_MOSS};
    public static final String[] MODEL_PRESET_NAMES = {
            "CosyVoice2 · 低延迟流式（预置 8 音色）",
            "IndexTTS-2 · 高可控（克隆/手填音色）",
            "MOSS-TTSD · 双人对话（克隆/手填音色）"};

    /** 是不是 CosyVoice2 口径（预置 8＋模型前缀
     *  拼装只对它成立；其余模型不许硬套）。 */
    public static boolean isCosyModel(String model) {
        return MODEL_COSY.equals(parseModel(model));
    }
    /** 默认通道音色（预置短名）：claire 温柔女声，
     *  贴知心大姐姐人设；用户可在名单里改选。 */
    public static final String VOICE_DEFAULT =
            "claire";
    /** 合成输出采样率（pcm，与借道腿 AudioTrack
     *  24kHz/16bit/单声道同口径，字节可直接喂）。 */
    public static final int SAMPLE_RATE = 24000;

    public static final String[] PRESET_IDS = {
            "alex", "benjamin", "charles", "david",
            "anna", "bella", "claire", "diana"};
    public static final String[] PRESET_NAMES = {
            "alex · 沉稳男声", "benjamin · 低沉男声",
            "charles · 磁性男声", "david · 欢快男声",
            "anna · 沉稳女声", "bella · 激情女声",
            "claire · 温柔女声", "diana · 欢快女声"};

    private OwnKeyTts() {
    }

    /** 语音模型解析：空/坏值回默认。 */
    public static String parseModel(String raw) {
        if (raw != null) {
            String v = raw.trim();
            if (!v.isEmpty()) {
                return v;
            }
        }
        return MODEL_DEFAULT;
    }

    /** 通道音色解析：speech: 开头 = 克隆 uri 原样；
     *  预置短名在表内原样；其余一律回默认 claire。 */
    public static String parseVoice(String raw) {
        if (raw != null) {
            String v = raw.trim();
            if (v.startsWith("speech:")
                    && v.length() > 7) {
                return v;
            }
            for (String id : PRESET_IDS) {
                if (id.equals(v)) {
                    return v;
                }
            }
        }
        return VOICE_DEFAULT;
    }

    public static boolean isPreset(String voice) {
        if (voice == null) {
            return false;
        }
        for (String id : PRESET_IDS) {
            if (id.equals(voice)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isClone(String voice) {
        return voice != null
                && voice.startsWith("speech:");
    }

    /** 预置短名 → 显示名（不在表内回原值）。 */
    public static String presetName(String id) {
        if (id != null) {
            for (int i = 0; i < PRESET_IDS.length;
                    i++) {
                if (PRESET_IDS[i].equals(id)) {
                    return PRESET_NAMES[i];
                }
            }
        }
        return id == null ? "" : id;
    }

    /** v1155: 按模型解析通道音色——CosyVoice2 走
     *  parseVoice（预置短名/克隆 uri/缺省 claire）；
     *  其余模型没有平台预置名单：克隆 uri 与手填
     *  音色 ID 原样，CosyVoice2 的预置短名对它们
     *  不成立、视同未选（回空串，合成侧如实报
     *  no-voice、不许把 8 个预置硬套过去）。 */
    public static String parseVoiceForModel(
            String model, String raw) {
        if (isCosyModel(model)) {
            return parseVoice(raw);
        }
        if (raw == null) {
            return "";
        }
        String v = raw.trim();
        if (v.isEmpty() || isPreset(v)) {
            return "";
        }
        return v;
    }

    /** 合成请求的 voice 参数：CosyVoice2——克隆
     *  uri 原样、预置短名拼「模型:短名」（平台口
     *  径：预置音色必须带模型前缀）、已带冒号的
     *  原样；其余模型——parseVoiceForModel 的结
     *  果原样（克隆 uri/手填 ID），未选回空串。 */
    public static String voiceParam(String model,
            String voice) {
        if (!isCosyModel(model)) {
            return parseVoiceForModel(model, voice);
        }
        String v = parseVoice(voice);
        if (isClone(v) || v.contains(":")) {
            return v;
        }
        return parseModel(model) + ":" + v;
    }

    /** v1155: 按模型的显示名——CosyVoice2 同
     *  voiceDisplayName；其余模型：克隆查名、手
     *  填 ID 原样显示、未选（含存量 Cosy 预置短
     *  名残值）回「未选音色」。 */
    public static String voiceDisplayNameForModel(
            String model, String voice,
            String clonesRaw) {
        if (isCosyModel(model)) {
            return voiceDisplayName(voice, clonesRaw);
        }
        String v = parseVoiceForModel(model, voice);
        if (v.isEmpty()) {
            return "未选音色";
        }
        if (isClone(v)) {
            String n = cloneName(clonesRaw, v);
            return n != null && !n.isEmpty()
                    ? n : "克隆音色";
        }
        return v;
    }

    /** 当前通道音色的显示名：预置走预置名；克隆
     *  在名单里查名，查不到回「克隆音色」。 */
    public static String voiceDisplayName(
            String voice, String clonesRaw) {
        String v = parseVoice(voice);
        if (isPreset(v)) {
            return presetName(v);
        }
        if (isClone(v)) {
            String n = cloneName(clonesRaw, v);
            return n != null && !n.isEmpty()
                    ? n : "克隆音色";
        }
        return v;
    }

    // ---- 克隆名单（name\turi 多行串） ----

    /** 名单条数。 */
    public static int cloneCount(String raw) {
        return cloneUris(raw).length;
    }

    /** 名单里的 uri 数组（坏行跳过）。 */
    public static String[] cloneUris(String raw) {
        java.util.ArrayList<String> out =
                new java.util.ArrayList<>();
        if (raw != null) {
            for (String line : raw.split("\n")) {
                String t = line.trim();
                if (t.isEmpty()) {
                    continue;
                }
                int tab = t.indexOf('\t');
                String uri = tab >= 0
                        ? t.substring(tab + 1).trim()
                        : t;
                if (uri.startsWith("speech:")) {
                    out.add(uri);
                }
            }
        }
        return out.toArray(new String[0]);
    }

    /** 名单里的名字数组（与 cloneUris 同序）。 */
    public static String[] cloneNames(String raw) {
        java.util.ArrayList<String> out =
                new java.util.ArrayList<>();
        if (raw != null) {
            for (String line : raw.split("\n")) {
                String t = line.trim();
                if (t.isEmpty()) {
                    continue;
                }
                int tab = t.indexOf('\t');
                String uri = tab >= 0
                        ? t.substring(tab + 1).trim()
                        : t;
                if (!uri.startsWith("speech:")) {
                    continue;
                }
                out.add(tab >= 0
                        ? t.substring(0, tab).trim()
                        : "");
            }
        }
        return out.toArray(new String[0]);
    }

    /** 按 uri 查克隆名（不在名单回 null）。 */
    public static String cloneName(String raw,
            String uri) {
        if (raw == null || uri == null) {
            return null;
        }
        String[] uris = cloneUris(raw);
        String[] names = cloneNames(raw);
        for (int i = 0; i < uris.length; i++) {
            if (uris[i].equals(uri)) {
                return names[i];
            }
        }
        return null;
    }

    /** 追加一条克隆（同 uri 已在名单则先删旧行，
     *  名字里的制表/换行一律剔除防串行）。 */
    public static String cloneAdd(String raw,
            String name, String uri) {
        String base = cloneRemove(raw, uri);
        String n = sanitizeName(name);
        String line = n + "\t" + uri.trim();
        if (base == null || base.isEmpty()) {
            return line;
        }
        return base + "\n" + line;
    }

    /** 按 uri 删一条克隆。 */
    public static String cloneRemove(String raw,
            String uri) {
        if (raw == null || uri == null) {
            return raw == null ? "" : raw;
        }
        StringBuilder sb = new StringBuilder();
        for (String line : raw.split("\n")) {
            String t = line.trim();
            if (t.isEmpty()) {
                continue;
            }
            int tab = t.indexOf('\t');
            String u = tab >= 0
                    ? t.substring(tab + 1).trim() : t;
            if (u.equals(uri)) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(t);
        }
        return sb.toString();
    }

    private static String sanitizeName(String name) {
        if (name == null) {
            return "";
        }
        return name.replace('\t', ' ')
                .replace('\n', ' ')
                .replace('\r', ' ').trim();
    }

    // ---- 端点 URL（OpenAI 同构） ----

    /** aiBase 归一：去掉尾部斜杠；不带 /v1 的补
     *  /v1（DeepSeek 式裸域名口径），带了的原样。 */
    public static String apiRoot(String base) {
        String b = base == null ? "" : base.trim();
        while (b.endsWith("/")) {
            b = b.substring(0, b.length() - 1);
        }
        if (b.isEmpty()) {
            return b;
        }
        if (!b.endsWith("/v1")) {
            b = b + "/v1";
        }
        return b;
    }

    public static String speechUrl(String base) {
        return apiRoot(base) + "/audio/speech";
    }

    public static String uploadVoiceUrl(String base) {
        return apiRoot(base) + "/uploads/audio/voice";
    }

    public static String deleteVoiceUrl(String base) {
        return apiRoot(base) + "/audio/voice/deletions";
    }

    /** 是不是硅基流动（预置识别：该平台确定有语
     *  音端点与 CosyVoice2 预置/克隆全套）。 */
    public static boolean isSiliconFlow(String base) {
        if (base == null) {
            return false;
        }
        try {
            String h = new java.net.URL(base).getHost();
            return h != null
                    && h.contains("siliconflow");
        } catch (Throwable t) {
            return base.contains("siliconflow");
        }
    }

    /** v1155: 按模型的日志短标——CosyVoice2 同
     *  voiceLogTag；其余模型：克隆回 clone:<名
     *  字>、手填 ID 原样（用户自填的标识、非凭
     *  据）、未选回 none。 */
    public static String voiceLogTagForModel(
            String model, String voice,
            String clonesRaw) {
        if (isCosyModel(model)) {
            return voiceLogTag(voice, clonesRaw);
        }
        String v = parseVoiceForModel(model, voice);
        if (v.isEmpty()) {
            return "none";
        }
        if (isClone(v)) {
            String n = cloneName(clonesRaw, v);
            return "clone:" + (n == null
                    || n.isEmpty() ? "?" : n);
        }
        return v;
    }

    /** 日志/回执里用的音色短标：预置回短名，克隆
     *  回 clone:<名字>（uri 本体是账号侧标识，不
     *  整串进日志）。 */
    public static String voiceLogTag(String voice,
            String clonesRaw) {
        String v = parseVoice(voice);
        if (isPreset(v)) {
            return v;
        }
        if (isClone(v)) {
            String n = cloneName(clonesRaw, v);
            return "clone:" + (n == null || n.isEmpty()
                    ? "?" : n);
        }
        return v;
    }

    // ---- v1195: 合成产物格式嗅探（纯函数） ----
    // 请求要的是 response_format=pcm + sample_rate
    // 24000，但平台/兼容端点可能回 wav 容器甚至
    // mp3——落盘前嗅探字节头：wav 剥容器取 data
    // 块，确证的 mp3/ogg/flac 走解码对齐。
    // v1199 纠正 v1195 的误判：旧 MP3 嗅探只查
    // 0xFF + 同步位三位，裸 PCM 静音起头
    // FF FF 00 00（采样 -1、0、1…）正好命中，被
    // 认成 MP3 后 v1197/v1198 全在给不存在的 MP3
    // 解码（wei 2026-12-11 03:05 截图 head=
    // ffff0000… len=167040 ≈ 3.48 秒 PCM 24k）。
    // 硅基流动其实一直按请求回裸 PCM。现 MP3 须
    // 过完整 MPEG 帧头校验 + 第二帧对位才算确
    // 证；嗅探不确定按请求的 pcm 24k 直通
    // （pcm-assumed），不再报死。

    /** @return "wav" / "mp3" / "ogg" / "flac"
     *  （确证压缩/容器格式）/ "pcm-assumed"
     *  （无确证格式头，按请求的裸 PCM 直通）。 */
    public static String sniffFormat(byte[] b) {
        if (b == null || b.length < 4) {
            return "pcm-assumed";
        }
        if (b[0] == 'R' && b[1] == 'I' && b[2] == 'F'
                && b[3] == 'F') {
            return "wav";
        }
        if (looksLikeMp3(b)) {
            return "mp3";
        }
        if (b[0] == 'O' && b[1] == 'g' && b[2] == 'g'
                && b[3] == 'S') {
            return "ogg";
        }
        if (b[0] == 'f' && b[1] == 'L' && b[2] == 'a'
                && b[3] == 'C') {
            return "flac";
        }
        return "pcm-assumed";
    }

    /** MP3 确证：ID3v2 头（版本/同步安全长度合
     *  法）单独认；裸帧须第一帧帧头全字段合法、
     *  且按帧长算出的第二帧位置上帧头同样合法
     *  （版本/层/采样率一致，码率可变）。 */
    private static boolean looksLikeMp3(byte[] b) {
        int off = 0;
        if (b.length >= 10 && b[0] == 'I'
                && b[1] == 'D' && b[2] == '3'
                && (b[3] & 0xFF) != 0xFF
                && (b[4] & 0xFF) != 0xFF
                && (b[6] & 0x80) == 0
                && (b[7] & 0x80) == 0
                && (b[8] & 0x80) == 0
                && (b[9] & 0x80) == 0) {
            int tagLen = 10 + ((b[6] & 0x7F) << 21)
                    + ((b[7] & 0x7F) << 14)
                    + ((b[8] & 0x7F) << 7)
                    + (b[9] & 0x7F);
            // ID3 头本身即确证（裸 PCM 不会以合法
            // ID3v2 头起头）；帧在标签后能对上更
            // 好，对不上也按 mp3 交解码器判。
            return tagLen <= b.length;
        }
        int[] f1 = mp3FrameAt(b, off);
        if (f1 == null) {
            return false;
        }
        int next = off + f1[0];
        if (next >= b.length) {
            // 整份只有一个帧且帧长正好盖满——确证。
            return next == b.length;
        }
        int[] f2 = mp3FrameAt(b, next);
        return f2 != null && f2[1] == f1[1]
                && f2[2] == f1[2] && f2[3] == f1[3];
    }

    // MPEG 音频码率表（kbps，索引 1..14）。
    private static final int[][] MP3_BITRATES = {
        // MPEG1: Layer I / II / III
        {32, 64, 96, 128, 160, 192, 224, 256,
            288, 320, 352, 384, 416, 448},
        {32, 48, 56, 64, 80, 96, 112, 128,
            160, 192, 224, 256, 320, 384},
        {32, 40, 48, 56, 64, 80, 96, 112,
            128, 160, 192, 224, 256, 320},
        // MPEG2/2.5: Layer I / II+III
        {32, 48, 56, 64, 80, 96, 112, 128,
            144, 160, 176, 192, 224, 256},
        {8, 16, 24, 32, 40, 48, 56, 64,
            80, 96, 112, 128, 144, 160},
    };
    private static final int[][] MP3_RATES = {
        {44100, 48000, 32000},   // MPEG1
        {22050, 24000, 16000},   // MPEG2
        {11025, 12000, 8000},    // MPEG2.5
    };

    /** 解析 off 处 MPEG 音频帧头。合法回
     *  {帧长, 版本, 层, 采样率}，否则 null。
     *  版本/层/码率索引/采样率索引/强调位任一
     *  保留值即不合法（裸 PCM 的 FF FF 00 00
     *  死在码率索引 0=自由格式）。 */
    private static int[] mp3FrameAt(byte[] b,
            int off) {
        if (off < 0 || off + 4 > b.length) {
            return null;
        }
        int h = ((b[off] & 0xFF) << 24)
                | ((b[off + 1] & 0xFF) << 16)
                | ((b[off + 2] & 0xFF) << 8)
                | (b[off + 3] & 0xFF);
        if ((h >>> 21) != 0x7FF) {
            return null; // 同步位 11 位
        }
        int ver = (h >>> 19) & 3;   // 3=MPEG1
        int layer = (h >>> 17) & 3; // 3=I 2=II 1=III
        if (ver == 1 || layer == 0) {
            return null; // 保留值
        }
        int brIdx = (h >>> 12) & 0xF;
        int srIdx = (h >>> 10) & 3;
        int pad = (h >>> 9) & 1;
        int emph = h & 3;
        if (brIdx == 0 || brIdx == 15 || srIdx == 3
                || emph == 2) {
            return null;
        }
        int rate = MP3_RATES[ver == 3 ? 0
                : ver == 2 ? 1 : 2][srIdx];
        int br;
        if (ver == 3) {
            br = MP3_BITRATES[3 - layer][brIdx - 1];
        } else {
            br = MP3_BITRATES[layer == 3 ? 3 : 4]
                    [brIdx - 1];
        }
        int frameLen;
        if (layer == 3) {
            frameLen = (12 * br * 1000 / rate + pad)
                    * 4;
        } else if (layer == 2 || ver == 3) {
            frameLen = 144 * br * 1000 / rate + pad;
        } else {
            frameLen = 72 * br * 1000 / rate + pad;
        }
        if (frameLen < 4) {
            return null;
        }
        return new int[]{frameLen, ver, layer, rate};
    }

    private static int le32(byte[] b, int off) {
        return (b[off] & 0xFF)
                | ((b[off + 1] & 0xFF) << 8)
                | ((b[off + 2] & 0xFF) << 16)
                | ((b[off + 3] & 0xFF) << 24);
    }

    private static int le16(byte[] b, int off) {
        return (b[off] & 0xFF)
                | ((b[off + 1] & 0xFF) << 8);
    }

    /** wav fmt 块参数行（rate/ch/bits），非 wav 或
     *  解析不出回空串。只供回执判读。 */
    public static String wavInfo(byte[] b) {
        if (!"wav".equals(sniffFormat(b))
                || b.length < 44) {
            return "";
        }
        int off = 12;
        while (off + 8 <= b.length) {
            String id = new String(b, off, 4,
                    java.nio.charset.StandardCharsets
                            .US_ASCII);
            int size = le32(b, off + 4);
            if ("fmt ".equals(id) && size >= 16
                    && off + 8 + 16 <= b.length) {
                int ch = le16(b, off + 8 + 2);
                int rate = le32(b, off + 8 + 4);
                int bits = le16(b, off + 8 + 14);
                return "rate=" + rate + " ch=" + ch
                        + " bits=" + bits;
            }
            if (size < 0) {
                break;
            }
            off += 8 + size + (size & 1);
        }
        return "";
    }

    /** 剥 wav 容器回 data 块裸 PCM；非 wav / 找
     *  不到 data / 块长越界回 null（调用方如实报
     *  格式失败，不硬播）。 */
    public static byte[] stripWav(byte[] b) {
        if (!"wav".equals(sniffFormat(b))
                || b.length < 44) {
            return null;
        }
        int off = 12;
        while (off + 8 <= b.length) {
            String id = new String(b, off, 4,
                    java.nio.charset.StandardCharsets
                            .US_ASCII);
            int size = le32(b, off + 4);
            if (size < 0) {
                return null;
            }
            if ("data".equals(id)) {
                int start = off + 8;
                int len = Math.min(size,
                        b.length - start);
                if (len <= 0) {
                    return null;
                }
                byte[] out = new byte[len];
                System.arraycopy(b, start, out, 0,
                        len);
                return out;
            }
            off += 8 + size + (size & 1);
        }
        return null;
    }
}
