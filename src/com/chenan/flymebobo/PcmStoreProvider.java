package com.chenan.flymebobo;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * v1195: 自带 Key / 主设备委托 PCM 的跨进程交接
 * 口。病根（真机日志实证，2026-12-10 复盘
 * BubbleNotify_76）：合成产物落 App 专属外部目录
 * Android/data/com.chenan.flymebobo/files/
 * ownkey_tts，App 进程写得进，但 SystemUI 进程被
 * 分区存储挡在门外——exists() 直接为 false，
 * playPcmFile 入口守卫静默 return 0（合成 ok 后
 * 11ms 即 play-fail，无异常行、无 Voice play 回
 * 执），试听弹窗「合成好了但没播出来」并回落系
 * 统语音。路径交接这条路在 Android 16 分区存储
 * 下对 Android/data 不成立，改走 Provider：文件
 * 仍住 App 专属目录（App 进程免权限写），播放侧
 * 经 content:// 拿 fd 流式读，播完经 delete() 回
 * 收。调用方只认 SystemUI 与本包自身，其余一律
 * 拒（PCM 是播报内容，不外借）。
 */
public final class PcmStoreProvider
        extends ContentProvider {

    public static final String AUTHORITY =
            "com.chenan.flymebobo.pcm";

    public static Uri uriFor(String fileName) {
        return Uri.parse("content://" + AUTHORITY
                + "/" + fileName);
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    private boolean callerAllowed() {
        try {
            String p = getCallingPackage();
            return "com.android.systemui".equals(p)
                    || "com.chenan.flymebobo"
                            .equals(p);
        } catch (Throwable t) {
            return false;
        }
    }

    /** 文件名消毒：只认 ask-<id>.pcm /
     *  deleg_<id>.pcm 形状（纯字母数字._-，无分隔
     *  符无 ..），与 BrainStoreProvider 同口径。 */
    static boolean isSafeName(String name) {
        if (name == null || name.isEmpty()
                || name.length() > 64
                || name.contains("..")
                || !name.endsWith(".pcm")) {
            return false;
        }
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z')
                    || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9')
                    || c == '.' || c == '_'
                    || c == '-';
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    private File resolve(Uri uri)
            throws FileNotFoundException {
        if (!callerAllowed()) {
            throw new FileNotFoundException(
                    "caller not allowed");
        }
        String name = uri == null ? null
                : uri.getLastPathSegment();
        if (!isSafeName(name)) {
            throw new FileNotFoundException(
                    "bad name: " + name);
        }
        File dir = OwnKeyTtsBridge.pcmDir(
                getContext());
        File f = new File(dir, name);
        try {
            String base = dir.getCanonicalPath();
            if (!f.getCanonicalPath().startsWith(
                    base + File.separator)) {
                throw new FileNotFoundException(
                        "outside pcm dir");
            }
        } catch (FileNotFoundException e) {
            throw e;
        } catch (Throwable t) {
            throw new FileNotFoundException(
                    String.valueOf(t));
        }
        return f;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri,
            String mode) throws FileNotFoundException {
        File f = resolve(uri);
        if (!f.isFile()) {
            throw new FileNotFoundException(
                    f.getName());
        }
        return ParcelFileDescriptor.open(f,
                ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public int delete(Uri uri, String selection,
            String[] selectionArgs) {
        try {
            File f = resolve(uri);
            return f.delete() ? 1 : 0;
        } catch (Throwable t) {
            return 0;
        }
    }

    @Override
    public String getType(Uri uri) {
        return "application/octet-stream";
    }

    @Override
    public Cursor query(Uri uri, String[] projection,
            String selection, String[] selectionArgs,
            String sortOrder) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int update(Uri uri, ContentValues values,
            String selection, String[] selectionArgs) {
        return 0;
    }
}
