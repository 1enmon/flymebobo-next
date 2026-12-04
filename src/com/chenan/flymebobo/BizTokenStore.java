package com.chenan.flymebobo;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * v1005: BizToken 自有加密存货（SystemUI 侧，
 * wei 定「让他自动缓存一下账号这些」）——
 * Aicy 侧任一 src 推来的新鲜证，落一份 AES-GCM
 * 加密存货在本机；重启/冷启动后播报先读存货，
 * 余量足就直接用，不再等 Aicy 账号层就绪。手
 * 动激活从「每次重启」降到「有史以来一次」。
 *
 * 加密口径与 AiKey 一致（AES-GCM +
 * AndroidKeyStore 托管密钥、enc:v1:
 * Base64(IV12+密文)），但用独立别名
 * flymebobo_biz_token，不与 AI Key 共用。明文
 * 载荷只有两行：token 本体 + exp（epoch 秒）；
 * token 永不落日志（调用方只记长度/到期）。
 * 存货文件只存密文，落在模块自己的目录（App
 * 专属外部目录优先、/sdcard/flymebobo 兜底，
 * 与 SettingsStore 同套路径口径）。
 *
 * 失效口径在调用方：余量 > USE_MARGIN_SEC 直
 * 接用；临期先走现要链、链断了才拿存货兜底；
 * 过期/被网关 401 即清存货。全程 FAIL-OPEN：
 * 读写/解密任何失败都当无存货，绝不挡播报。
 */
public class BizTokenStore {

    /** 存货可直接采用的最小余量：24 小时。 */
    public static final long USE_MARGIN_SEC =
            24L * 3600L;

    private static final String PREFIX = "enc:v1:";
    private static final String ALIAS =
            "flymebobo_biz_token";
    private static final int IV_LEN = 12;
    private static final String FILE_NAME =
            "biz_token_store.txt";
    private static final String DAILY_FILE_NAME =
            "biz_token_daily.txt";

    private BizTokenStore() {
    }

    // ------------------------------------------------
    // 加解密（AiKey 同口径、独立别名）
    // ------------------------------------------------

    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance(
                "AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(ALIAS)) {
            KeyStore.Entry e = ks.getEntry(ALIAS, null);
            if (e instanceof KeyStore.SecretKeyEntry) {
                return ((KeyStore.SecretKeyEntry) e)
                        .getSecretKey();
            }
        }
        KeyGenerator kg = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                "AndroidKeyStore");
        kg.init(new KeyGenParameterSpec.Builder(ALIAS,
                KeyProperties.PURPOSE_ENCRYPT
                        | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(
                        KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(
                        KeyProperties
                                .ENCRYPTION_PADDING_NONE)
                .build());
        return kg.generateKey();
    }

    private static String encrypt(String plain) {
        try {
            Cipher c = Cipher.getInstance(
                    "AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key());
            byte[] iv = c.getIV();
            byte[] ct = c.doFinal(
                    plain.getBytes(
                            StandardCharsets.UTF_8));
            byte[] blob = new byte[iv.length + ct.length];
            System.arraycopy(iv, 0, blob, 0, iv.length);
            System.arraycopy(ct, 0, blob, iv.length,
                    ct.length);
            return PREFIX + Base64.encodeToString(blob,
                    Base64.NO_WRAP);
        } catch (Throwable t) {
            return null;
        }
    }

    private static String decrypt(String stored) {
        if (stored == null
                || !stored.startsWith(PREFIX)) {
            return null;
        }
        try {
            byte[] blob = Base64.decode(
                    stored.substring(PREFIX.length()),
                    Base64.NO_WRAP);
            if (blob.length <= IV_LEN) {
                return null;
            }
            byte[] iv = new byte[IV_LEN];
            System.arraycopy(blob, 0, iv, 0, IV_LEN);
            Cipher c = Cipher.getInstance(
                    "AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key(),
                    new GCMParameterSpec(128, iv));
            byte[] pt = c.doFinal(blob, IV_LEN,
                    blob.length - IV_LEN);
            return new String(pt, StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------
    // 文件位置（模块自己的目录，多候选读写）
    // ------------------------------------------------

    private static File[] candidateFiles(Context ctx,
            String name) {
        java.util.List<File> out =
                new java.util.ArrayList<>();
        try {
            File ext = ctx == null ? null
                    : ctx.getExternalFilesDir(null);
            if (ext != null) {
                out.add(new File(ext, name));
            }
        } catch (Throwable ignored) {
        }
        out.add(new File("/sdcard/Android/data/"
                + "com.chenan.flymebobo/files", name));
        out.add(new File("/sdcard/flymebobo", name));
        return out.toArray(new File[0]);
    }

    private static String readFile(File f) {
        try {
            if (f == null || !f.exists()) {
                return null;
            }
            FileInputStream in = new FileInputStream(f);
            try {
                byte[] buf = new byte[(int) Math.min(
                        f.length(), 65536L)];
                int n = in.read(buf);
                if (n <= 0) {
                    return null;
                }
                return new String(buf, 0, n,
                        StandardCharsets.UTF_8).trim();
            } finally {
                in.close();
            }
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean writeFile(File f,
            String content) {
        try {
            File dir = f.getParentFile();
            if (dir != null && !dir.exists()) {
                dir.mkdirs();
            }
            FileOutputStream out =
                    new FileOutputStream(f);
            try {
                out.write(content.getBytes(
                        StandardCharsets.UTF_8));
                out.flush();
            } finally {
                out.close();
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    // ------------------------------------------------
    // 存货读写
    // ------------------------------------------------

    /** 存一枚证（密文落盘）。失败静默。 */
    public static void save(Context ctx, String token,
            long expSec) {
        if (token == null || token.isEmpty()) {
            return;
        }
        String enc = encrypt(token + "\n" + expSec);
        if (enc == null) {
            return;
        }
        for (File f : candidateFiles(ctx, FILE_NAME)) {
            if (writeFile(f, enc)) {
                return;
            }
        }
    }

    /** 读存货：{token, exp字符串}；无/坏返回
     *  null。 */
    public static String[] load(Context ctx) {
        for (File f : candidateFiles(ctx, FILE_NAME)) {
            String raw = readFile(f);
            if (raw == null) {
                continue;
            }
            String plain = decrypt(raw);
            if (plain == null) {
                continue;
            }
            int nl = plain.indexOf('\n');
            if (nl <= 0) {
                continue;
            }
            String tok = plain.substring(0, nl).trim();
            String exp = plain.substring(nl + 1).trim();
            if (!tok.isEmpty()) {
                return new String[]{tok, exp};
            }
        }
        return null;
    }

    /** 清存货（过期/401 时调用）。 */
    public static void clear(Context ctx) {
        for (File f : candidateFiles(ctx, FILE_NAME)) {
            try {
                if (f.exists()) {
                    f.delete();
                }
            } catch (Throwable ignored) {
            }
        }
    }

    /** exp 剩余秒数；exp=0（未知）按无限余量
     *  处理（与 BizTokenState 口径一致：让网关
     *  401 来判）。 */
    public static long marginSec(long expSec,
            long nowSec) {
        if (expSec == 0L) {
            return Long.MAX_VALUE;
        }
        return expSec - nowSec;
    }

    // ------------------------------------------------
    // 每日一查的日期标记（明文小文件，只存日期）
    // ------------------------------------------------

    public static String loadCheckDay(Context ctx) {
        for (File f : candidateFiles(ctx,
                DAILY_FILE_NAME)) {
            String v = readFile(f);
            if (v != null && !v.isEmpty()) {
                return v;
            }
        }
        return "";
    }

    public static void saveCheckDay(Context ctx,
            String day) {
        if (day == null || day.isEmpty()) {
            return;
        }
        for (File f : candidateFiles(ctx,
                DAILY_FILE_NAME)) {
            if (writeFile(f, day)) {
                return;
            }
        }
    }
}
