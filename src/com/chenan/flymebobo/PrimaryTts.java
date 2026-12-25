package com.chenan.flymebobo;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;

import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * v1156: 语音播报委托主设备的 App 进程桥（wei
 * 定「副设备走主设备就走全」）。VoiceAnnouncer
 * 在 SystemUI 进程、CfgShare 在 App 进程，两边
 * 靠广播接头（与 OwnKeyTtsBridge 同构）：
 *
 * - 副设备侧：VoiceAnnouncer.deliverPrimary 发
 *   ACTION_ASK（id/text），本类接单后调 CfgShare
 *   .ttsViaPrimary 向主设备要合成成品，PCM 落盘
 *   /sdcard/flymebobo/primary_tts/ 后以 ACTION_
 *   REPLY（id/ok/path/bytes/ms/leg/why）回给
 *   SystemUI 播放。委托门（从设备＋AI 开；v1358
 *   安全开关取消）在 CfgShare.dataViaPrimary 收
 *   口，本类接单时再
 *   验一次，不合直接回 via-off、不发请求。
 * - 主设备侧：CfgShare.serve 的 tts 服务先走
 *   本类的 captureBorrow——向本机 SystemUI 的
 *   VoiceAnnouncer.servePrimaryCapture 发抓取单
 *   （借道腿只合成不播放、PCM 落盘），等回执拿
 *   文件；借道不成再由 CfgShare 落到本机自带
 *   Key 腿（OwnKeyTtsBridge.synthesize，同进
 *   程直调）。
 *
 * 字节与耗时如实随回执走（bytes/ms），日志只
 * 打数字与腿名，不打文本内容。
 */
public final class PrimaryTts {

    public static final String ACTION_ASK =
            "com.chenan.flymebobo.DELEGATE_TTS_ASK";
    public static final String ACTION_REPLY =
            "com.chenan.flymebobo.DELEGATE_TTS_REPLY";

    private static final String DIR_NAME =
            "primary_tts";
    private static final long CAPTURE_WAIT_MS =
            35000L;

    private static volatile boolean registered;
    private static final AtomicLong SEQ =
            new AtomicLong(1L);

    private PrimaryTts() {
    }

    private static final class CapWait {
        final CountDownLatch latch =
                new CountDownLatch(1);
        volatile boolean ok;
        volatile String path = "";
        volatile long bytes;
        volatile String why = "";
    }

    private static final ConcurrentHashMap<Long,
            CapWait> CAP_PENDING =
            new ConcurrentHashMap<>();

    /** 借道抓取结果（主设备侧 serve 用）。 */
    public static final class CaptureResult {
        public boolean ok;
        public String path = "";
        public long bytes;
        public String why = "";
    }

    // ---- 注册（NS 连接时，与 OwnKeyTtsBridge 同点） ----

    public static void register(final Context ctx) {
        if (registered || ctx == null) {
            return;
        }
        synchronized (PrimaryTts.class) {
            if (registered) {
                return;
            }
            try {
                BroadcastReceiver askRecv =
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
                                final Context app =
                                        ctx.getApplicationContext();
                                new Thread(new Runnable() {
                                    @Override
                                    public void run() {
                                        handleDelegateAsk(
                                                app != null
                                                        ? app
                                                        : ctx,
                                                id, text);
                                    }
                                }, "PrimaryTtsAsk").start();
                            }
                        };
                registerExported(ctx, askRecv,
                        new IntentFilter(ACTION_ASK));
                BroadcastReceiver capRecv =
                        new BroadcastReceiver() {
                            @Override
                            public void onReceive(
                                    Context c,
                                    Intent intent) {
                                if (intent == null) {
                                    return;
                                }
                                long id =
                                        intent.getLongExtra(
                                                "id", 0L);
                                CapWait w =
                                        CAP_PENDING.get(id);
                                if (w == null) {
                                    return;
                                }
                                w.ok = intent
                                        .getBooleanExtra(
                                                "ok", false);
                                String p = intent
                                        .getStringExtra(
                                                "path");
                                w.path = p == null
                                        ? "" : p;
                                w.bytes = intent
                                        .getLongExtra(
                                                "bytes", 0L);
                                String why = intent
                                        .getStringExtra(
                                                "why");
                                w.why = why == null
                                        ? "" : why;
                                w.latch.countDown();
                            }
                        };
                registerExported(ctx, capRecv,
                        new IntentFilter(VoiceAnnouncer
                                .ACTION_PRIMARY_TTS_REPLY));
                registered = true;
                cleanupStale(ctx);
                FileLog.i("PrimaryTts bridge registered");
            } catch (Throwable t) {
                FileLog.i("PrimaryTts bridge register"
                        + " fail " + t);
            }
        }
    }

    private static void registerExported(Context ctx,
            BroadcastReceiver r, IntentFilter f) {
        try {
            java.lang.reflect.Method m =
                    Context.class.getMethod(
                            "registerReceiver",
                            BroadcastReceiver.class,
                            IntentFilter.class, int.class);
            // 2 = RECEIVER_EXPORTED
            m.invoke(ctx, r, f, Integer.valueOf(2));
        } catch (Throwable t) {
            ctx.registerReceiver(r, f);
        }
    }

    private static File dir() {
        File d = new File("/sdcard/flymebobo/"
                + DIR_NAME);
        if (!d.exists()) {
            d.mkdirs();
        }
        return d;
    }

    /** 残留 PCM 清理（>10 分钟）：委托/抓取两侧
     *  播完/传完都会删，兜底防异常路径漏删。 */
    private static void cleanupStale(Context ctx) {
        try {
            File d = dir();
            File[] fs = d.listFiles();
            if (fs == null) {
                return;
            }
            long cut = System.currentTimeMillis()
                    - 10L * 60000L;
            for (File f : fs) {
                if (f.lastModified() < cut) {
                    f.delete();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    // ---- 副设备侧：接 VoiceAnnouncer 的委托单 ----

    private static void handleDelegateAsk(
            Context ctx, long id, String text) {
        if (text == null || text.isEmpty()) {
            reply(ctx, id, false, null, 0, 0, "",
                    "empty-text");
            return;
        }
        if (!CfgShare.dataViaPrimary(ctx)) {
            reply(ctx, id, false, null, 0, 0, "",
                    "via-off");
            return;
        }
        CfgShare.TtsProduct p = CfgShare
                .ttsViaPrimary(ctx, text);
        if (p == null || p.pcm == null
                || p.pcm.length == 0) {
            reply(ctx, id, false, null, 0, 0, "",
                    "primary-fail");
            return;
        }
        // v1197: 委托成品格式守卫——主设备同版时
        // 自带 Key 腿已在合成侧解成 PCM，这里再
        // 嗅探一遍防版本漂移/平台格式变化：压缩
        // 格式本机解码对齐，解不成具名回
        // decode-fail:<步>、绝不拿压缩字节喂
        // AudioTrack。
        byte[] audio = p.pcm;
        String fmt = OwnKeyTts.sniffFormat(audio);
        // v1199: pcm-assumed = 无确证格式头，按裸
        // PCM 直通（旧嗅探把 PCM 静音头 FF FF 误
        // 认 MP3，见 OwnKeyTts.sniffFormat 头注）。
        if (!"pcm-assumed".equals(fmt)) {
            byte[] stripped = "wav".equals(fmt)
                    ? OwnKeyTts.stripWav(audio)
                    : null;
            if (stripped != null
                    && stripped.length > 0) {
                audio = stripped;
                FileLog.i("PrimaryTts fmt=wav"
                        + " stripped bytes="
                        + audio.length);
            } else {
                AudioDecode.Result d = AudioDecode
                        .decode(ctx, audio);
                if (d.pcm == null
                        || d.pcm.length == 0) {
                    FileLog.i("PrimaryTts fail"
                            + " why=decode-fail:"
                            + d.why + " fmt=" + fmt
                            + " detail=" + d.detail);
                    reply(ctx, id, false, null, 0,
                            p.ms, p.leg,
                            "decode-fail:" + d.why);
                    return;
                }
                audio = d.pcm;
                FileLog.i("PrimaryTts fmt=" + fmt
                        + "->pcm rate=" + d.srcRate
                        + " ch=" + d.srcCh
                        + " bytes=" + audio.length);
            }
        }
        try {
            // v1195: 与自带 Key 腿同病同治——旧址
            // /sdcard/flymebobo/primary_tts App 进程
            // 写不进（分区存储 EPERM，ownkey 腿已
            // 实证）、Android/data 路径 SystemUI 又
            // 读不到；改落 App 专属目录、经
            // PcmStoreProvider 交 fd 播放。
            File d = OwnKeyTtsBridge.pcmDir(ctx);
            if (!d.isDirectory()) {
                d.mkdirs();
            }
            File f = new File(d,
                    "deleg_" + id + ".pcm");
            FileOutputStream fos =
                    new FileOutputStream(f);
            fos.write(audio);
            fos.close();
            reply(ctx, id, true,
                    f.getAbsolutePath(), audio.length,
                    p.ms, p.leg, "ok");
        } catch (Throwable t) {
            reply(ctx, id, false, null, 0, p.ms,
                    p.leg, "write-fail");
        }
    }

    private static void reply(Context ctx, long id,
            boolean ok, String path, long bytes,
            long ms, String leg, String why) {
        try {
            Intent it = new Intent(ACTION_REPLY);
            it.setPackage("com.android.systemui");
            it.putExtra("id", id);
            it.putExtra("ok", ok);
            if (path != null) {
                it.putExtra("path", path);
                it.putExtra("uri", PcmStoreProvider
                        .uriFor(new File(path)
                                .getName())
                        .toString());
            }
            it.putExtra("bytes", bytes);
            it.putExtra("ms", ms);
            it.putExtra("leg",
                    leg == null ? "" : leg);
            it.putExtra("why",
                    why == null ? "" : why);
            ctx.sendBroadcast(it);
        } catch (Throwable t) {
            FileLog.i("PrimaryTts reply fail id=" + id
                    + " " + t);
        }
    }

    // ---- 主设备侧：借道抓取（向本机 SystemUI 发单） ----

    /** 在工作线程调：向本机 SystemUI 的借道抓取
     *  服务发单，等回执。超时/失败如实回 why，调
     *  用方（CfgShare.serve）据此落自带 Key 腿。 */
    public static CaptureResult captureBorrow(
            Context ctx, String text) {
        CaptureResult r = new CaptureResult();
        long id = SEQ.getAndIncrement()
                + System.currentTimeMillis() % 100000L;
        CapWait w = new CapWait();
        CAP_PENDING.put(id, w);
        try {
            Intent ask = new Intent(VoiceAnnouncer
                    .ACTION_PRIMARY_TTS_ASK);
            ask.setPackage("com.android.systemui");
            ask.putExtra("id", id);
            ask.putExtra("text", text);
            ctx.sendBroadcast(ask);
        } catch (Throwable t) {
            CAP_PENDING.remove(id);
            r.why = "send-fail";
            return r;
        }
        boolean done;
        try {
            done = w.latch.await(CAPTURE_WAIT_MS,
                    TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            done = false;
        }
        CAP_PENDING.remove(id);
        if (!done) {
            r.why = "timeout";
            return r;
        }
        r.ok = w.ok;
        r.path = w.path;
        r.bytes = w.bytes;
        r.why = w.why;
        return r;
    }
}
