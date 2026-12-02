package com.chenan.flymebobo;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * v956: 任务机器人换供血的步图文件槽（自探针
 * PredictStoreProvider 移植）。
 *
 * taskagent 进程写不了 sdcard（探针 v0.6/v0.7
 * 实锤），PredictBrain 把每步截图（以及开启录像
 * 时的 stepNN.json 记录）经本 provider 流式写出：
 * content://com.chenan.flymebobo.brain/stepNN.png
 * （mode "w"）。模块 App 进程持有存储访问权，拥
 * 有 /sdcard/flymebobo-brain/ 目录并在此建文件；
 * Aicy 进程的决策层（RobotBrain）按路径直读步图。
 *
 * exported 无权限（与探针同口径）：路径段消毒成
 * 纯文件名（无分隔符、无 ".."），最坏只能往这一个
 * 目录里丢垃圾文件。
 */
public final class BrainStoreProvider
        extends ContentProvider {

    public static final String AUTHORITY =
            "com.chenan.flymebobo.brain";
    public static final String DIR_NAME =
            "flymebobo-brain";

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri,
            String mode) throws FileNotFoundException {
        String name = uri == null ? null
                : uri.getLastPathSegment();
        if (!isSafeName(name)) {
            throw new FileNotFoundException(
                    "bad name: " + name);
        }
        File dir = new File(
                Environment.getExternalStorageDirectory(),
                DIR_NAME);
        try {
            if (!dir.exists()) {
                dir.mkdirs();
            }
        } catch (Throwable ignored) {
        }
        File f = new File(dir, name);
        int m = ParcelFileDescriptor.MODE_CREATE
                | ParcelFileDescriptor.MODE_TRUNCATE;
        if (mode != null && mode.contains("r")) {
            m |= ParcelFileDescriptor.MODE_READ_ONLY;
        } else {
            m |= ParcelFileDescriptor.MODE_WRITE_ONLY;
        }
        return ParcelFileDescriptor.open(f, m);
    }

    private static boolean isSafeName(String name) {
        if (name == null || name.isEmpty()
                || name.length() > 64
                || name.contains("..")) {
            return false;
        }
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z')
                    || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9')
                    || c == '.' || c == '_' || c == '-';
            if (!ok) {
                return false;
            }
        }
        return true;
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
    public int delete(Uri uri, String selection,
            String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values,
            String selection, String[] selectionArgs) {
        return 0;
    }
}
