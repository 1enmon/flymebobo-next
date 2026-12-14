package com.chenan.flymebobo;

import android.content.Context;
import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaDataSource;
import android.media.MediaExtractor;
import android.media.MediaFormat;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * v1197: 压缩音频解码兜底（App 进程）。合成请求
 * 要的是 response_format=pcm + sample_rate=24000，
 * 但硅基流动 CosyVoice2 实测不认、回 MP3（wei
 * 2026-12-11 02:57 真机截图，试听 bella 弹窗
 * 「平台回的不是 PCM 音频（实际是 MP3）」）。
 * 请求侧口径不动（平台哪天认了 pcm 就直通），
 * 回压缩格式时在本类经 MediaExtractor+MediaCodec
 * 解成播放链口径的裸 PCM（24kHz/16bit/单声道），
 * 再走原落盘 → PcmStoreProvider 交 fd →
 * VoiceAnnouncer.playPcmStream 一条路——播放侧
 * 统一口零改动，试听/播报/主设备委托三路同治
 * （解码点在合成侧落盘前，产物恒为 PCM）。
 *
 * 采样率/声道以解码实际输出为准：多声道平均下
 * 混单声道，非 24k 线性重采样对齐；解码器输出
 * float PCM 时转 16bit。失败具名到步，调用方拼
 * why=decode-fail:<step> 回执，不静默、不硬播。
 * v1198: 喂法改临时文件路径（内存源喂法真机
 * 断在 extractor-set），失败 detail 带异常与
 * 头部 hex。
 */
public final class AudioDecode {

    public static final class Result {
        /** 解出的 24kHz/16bit/单声道裸 PCM；
         *  失败为 null。 */
        public byte[] pcm;
        /** 失败步名（成功为空串）：extractor-set /
         *  no-track / codec-create / codec-config /
         *  decode-timeout / empty-output / 异常类名。 */
        public String why = "";
        /** v1198: 失败细节（异常类名+message+
         *  头部 16 字节 hex），回执/弹窗判读用，
         *  不许只有步名。成功为空串。 */
        public String detail = "";
        /** 源采样率/声道（解码实际值，日志判读）。 */
        public int srcRate;
        public int srcCh;
        public String mime = "";
    }

    /** 解码墙钟上限：合成产物是短句，15 秒解不
     *  完按卡死报，不拖播报队列。 */
    private static final long DECODE_BUDGET_MS =
            15000;
    /** 输出上限防爆：24k 单声道 16bit 约 48KB/s，
     *  64MB ≈ 22 分钟，短句合成远够。 */
    private static final int MAX_SAMPLES =
            32 * 1024 * 1024;

    private AudioDecode() {
    }

    /** 内存字节源（合成产物已整份在内存，不落盘
     *  中转）。 */
    private static final class BytesSource
            extends MediaDataSource {
        private final byte[] data;

        BytesSource(byte[] data) {
            this.data = data;
        }

        @Override
        public int readAt(long position,
                byte[] buffer, int offset, int size)
                throws IOException {
            if (position >= data.length) {
                return -1;
            }
            int n = (int) Math.min(size,
                    data.length - position);
            System.arraycopy(data, (int) position,
                    buffer, offset, n);
            return n;
        }

        @Override
        public long getSize() {
            return data.length;
        }

        @Override
        public void close() {
        }
    }

    /** 头部 16 字节 hex（非敏感，判读格式真身：
     *  ID3/帧同步/垃圾字节一眼分清）。 */
    public static String headHex(byte[] data) {
        if (data == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        int n = Math.min(16, data.length);
        for (int i = 0; i < n; i++) {
            sb.append(String.format("%02x",
                    data[i] & 0xFF));
        }
        return sb.toString();
    }

    /** 解一份压缩音频（mp3/ogg/flac/wav 等系统
     *  解码器认的格式）成播放链 PCM。阻塞调用，
     *  须在工作线程。
     *  v1198: 喂法换最稳的一条——字节先落 App
     *  私有 cache 临时文件、setDataSource(路径)
     *  （v1197 内存 MediaDataSource 喂法在 wei
     *  真机断在 extractor-set，2026-12-11 03:01
     *  截图试听 david；路径喂法是系统媒体栈最
     *  常规的入口）。路径喂法若仍抛，再试内存
     *  源作第二落点；两条都断才报 extractor-set，
     *  detail 带两条异常与头部 hex。 */
    public static Result decode(Context ctx,
            byte[] data) {
        Result r = new Result();
        if (data == null || data.length == 0) {
            r.why = "empty-input";
            return r;
        }
        MediaExtractor ex = new MediaExtractor();
        MediaCodec codec = null;
        File tmp = null;
        try {
            String setErr = null;
            try {
                File dir = new File(ctx.getCacheDir(),
                        "audiodecode");
                if (!dir.isDirectory()
                        && !dir.mkdirs()
                        && !dir.isDirectory()) {
                    throw new IOException(
                            "mkdir fail " + dir);
                }
                tmp = new File(dir, "dec-"
                        + System.nanoTime() + ".bin");
                FileOutputStream fos =
                        new FileOutputStream(tmp);
                try {
                    fos.write(data);
                    fos.flush();
                } finally {
                    fos.close();
                }
                ex.setDataSource(
                        tmp.getAbsolutePath());
            } catch (Throwable t) {
                setErr = t.getClass().getSimpleName()
                        + ": " + t.getMessage();
                try {
                    ex.setDataSource(
                            new BytesSource(data));
                    setErr = null;
                    r.detail = "path-feed-fail "
                            + "bytes-feed-ok";
                } catch (Throwable t2) {
                    r.why = "extractor-set";
                    r.detail = "path=" + setErr
                            + " bytes="
                            + t2.getClass()
                                    .getSimpleName()
                            + ": " + t2.getMessage()
                            + " head=" + headHex(data)
                            + " len=" + data.length;
                    return r;
                }
            }
            int track = -1;
            MediaFormat fmt = null;
            for (int i = 0; i < ex.getTrackCount();
                    i++) {
                MediaFormat f = ex.getTrackFormat(i);
                String mime = f.getString(
                        MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith(
                        "audio/")) {
                    track = i;
                    fmt = f;
                    r.mime = mime;
                    break;
                }
            }
            if (track < 0 || fmt == null) {
                r.why = "no-track";
                return r;
            }
            ex.selectTrack(track);
            r.srcRate = fmt.containsKey(
                    MediaFormat.KEY_SAMPLE_RATE)
                    ? fmt.getInteger(
                            MediaFormat.KEY_SAMPLE_RATE)
                    : 0;
            r.srcCh = fmt.containsKey(
                    MediaFormat.KEY_CHANNEL_COUNT)
                    ? fmt.getInteger(
                            MediaFormat
                                    .KEY_CHANNEL_COUNT)
                    : 1;
            int pcmEnc = AudioFormat
                    .ENCODING_PCM_16BIT;
            try {
                codec = MediaCodec
                        .createDecoderByType(r.mime);
            } catch (Throwable t) {
                r.why = "codec-create";
                r.detail = t.getClass()
                        .getSimpleName() + ": "
                        + t.getMessage() + " mime="
                        + r.mime + " head="
                        + headHex(data);
                return r;
            }
            try {
                codec.configure(fmt, null, null, 0);
                codec.start();
            } catch (Throwable t) {
                r.why = "codec-config";
                r.detail = t.getClass()
                        .getSimpleName() + ": "
                        + t.getMessage() + " mime="
                        + r.mime + " head="
                        + headHex(data);
                return r;
            }
            // 解出样本先攒单声道 short 序列（下混在
            // 收集时做），重采样最后统一走。
            short[] mono = new short[1 << 16];
            int monoLen = 0;
            MediaCodec.BufferInfo info =
                    new MediaCodec.BufferInfo();
            boolean inDone = false;
            boolean outDone = false;
            long deadline = System.currentTimeMillis()
                    + DECODE_BUDGET_MS;
            while (!outDone) {
                if (System.currentTimeMillis()
                        > deadline) {
                    r.why = "decode-timeout";
                    return r;
                }
                if (!inDone) {
                    int inIdx = codec
                            .dequeueInputBuffer(10000);
                    if (inIdx >= 0) {
                        ByteBuffer in = codec
                                .getInputBuffer(inIdx);
                        int n = ex.readSampleData(
                                in, 0);
                        if (n < 0) {
                            codec.queueInputBuffer(
                                    inIdx, 0, 0, 0,
                                    MediaCodec
                                            .BUFFER_FLAG_END_OF_STREAM);
                            inDone = true;
                        } else {
                            codec.queueInputBuffer(
                                    inIdx, 0, n,
                                    ex.getSampleTime(),
                                    0);
                            ex.advance();
                        }
                    }
                }
                int outIdx = codec.dequeueOutputBuffer(
                        info, 10000);
                if (outIdx == MediaCodec
                        .INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat of = codec
                            .getOutputFormat();
                    if (of.containsKey(MediaFormat
                            .KEY_SAMPLE_RATE)) {
                        r.srcRate = of.getInteger(
                                MediaFormat
                                        .KEY_SAMPLE_RATE);
                    }
                    if (of.containsKey(MediaFormat
                            .KEY_CHANNEL_COUNT)) {
                        r.srcCh = of.getInteger(
                                MediaFormat
                                        .KEY_CHANNEL_COUNT);
                    }
                    if (of.containsKey(MediaFormat
                            .KEY_PCM_ENCODING)) {
                        pcmEnc = of.getInteger(
                                MediaFormat
                                        .KEY_PCM_ENCODING);
                    }
                    continue;
                }
                if (outIdx < 0) {
                    continue;
                }
                ByteBuffer out = codec
                        .getOutputBuffer(outIdx);
                if (out != null && info.size > 0) {
                    out.position(info.offset);
                    out.limit(info.offset + info.size);
                    out.order(ByteOrder
                            .LITTLE_ENDIAN);
                    int ch = Math.max(1, r.srcCh);
                    if (pcmEnc == AudioFormat
                            .ENCODING_PCM_FLOAT) {
                        int frames = info.size
                                / (4 * ch);
                        if (monoLen + frames
                                > MAX_SAMPLES) {
                            r.why = "too-big";
                            codec.releaseOutputBuffer(
                                    outIdx, false);
                            return r;
                        }
                        mono = ensure(mono,
                                monoLen + frames);
                        for (int i = 0; i < frames;
                                i++) {
                            float sum = 0f;
                            for (int c = 0; c < ch;
                                    c++) {
                                sum += out.getFloat();
                            }
                            float v = sum / ch;
                            if (v > 1f) {
                                v = 1f;
                            } else if (v < -1f) {
                                v = -1f;
                            }
                            mono[monoLen++] =
                                    (short) (v * 32767f);
                        }
                    } else {
                        int frames = info.size
                                / (2 * ch);
                        if (monoLen + frames
                                > MAX_SAMPLES) {
                            r.why = "too-big";
                            codec.releaseOutputBuffer(
                                    outIdx, false);
                            return r;
                        }
                        mono = ensure(mono,
                                monoLen + frames);
                        for (int i = 0; i < frames;
                                i++) {
                            int sum = 0;
                            for (int c = 0; c < ch;
                                    c++) {
                                sum += out.getShort();
                            }
                            mono[monoLen++] =
                                    (short) (sum / ch);
                        }
                    }
                }
                codec.releaseOutputBuffer(outIdx,
                        false);
                if ((info.flags & MediaCodec
                        .BUFFER_FLAG_END_OF_STREAM)
                        != 0) {
                    outDone = true;
                }
            }
            if (monoLen == 0) {
                r.why = "empty-output";
                return r;
            }
            if (r.srcRate <= 0) {
                r.srcRate = OwnKeyTts.SAMPLE_RATE;
            }
            short[] aligned = resample(mono, monoLen,
                    r.srcRate, OwnKeyTts.SAMPLE_RATE);
            byte[] pcm = new byte[aligned.length * 2];
            for (int i = 0; i < aligned.length; i++) {
                pcm[i * 2] = (byte) (aligned[i]
                        & 0xFF);
                pcm[i * 2 + 1] = (byte) ((aligned[i]
                        >> 8) & 0xFF);
            }
            r.pcm = pcm;
            return r;
        } catch (Throwable t) {
            r.why = t.getClass().getSimpleName();
            r.detail = String.valueOf(t.getMessage())
                    + " head=" + headHex(data);
            r.pcm = null;
            return r;
        } finally {
            if (tmp != null) {
                try {
                    tmp.delete();
                } catch (Throwable ignored) {
                }
            }
            if (codec != null) {
                try {
                    codec.stop();
                } catch (Throwable ignored) {
                }
                try {
                    codec.release();
                } catch (Throwable ignored) {
                }
            }
            try {
                ex.release();
            } catch (Throwable ignored) {
            }
        }
    }

    private static short[] ensure(short[] a,
            int need) {
        if (a.length >= need) {
            return a;
        }
        int cap = a.length;
        while (cap < need) {
            cap *= 2;
        }
        short[] b = new short[cap];
        System.arraycopy(a, 0, b, 0, a.length);
        return b;
    }

    /** 线性重采样（短句语音足够；同率直通）。 */
    private static short[] resample(short[] in,
            int len, int srcRate, int dstRate) {
        if (srcRate == dstRate || len == 0) {
            short[] out = new short[len];
            System.arraycopy(in, 0, out, 0, len);
            return out;
        }
        int outLen = (int) Math.max(1,
                (long) len * dstRate / srcRate);
        short[] out = new short[outLen];
        double step = (double) srcRate / dstRate;
        for (int i = 0; i < outLen; i++) {
            double pos = i * step;
            int idx = (int) pos;
            if (idx >= len - 1) {
                out[i] = in[len - 1];
            } else {
                double frac = pos - idx;
                out[i] = (short) Math.round(
                        in[idx] * (1 - frac)
                                + in[idx + 1] * frac);
            }
        }
        return out;
    }
}
