package com.chenan.flymebobo;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipFile;

/**
 * v1324: 二进制 AndroidManifest.xml（AXML）解析——读 APK 的
 * Manifest 拿全量 intent-filter（scheme + host + path /
 * pathPrefix / pathPattern），替代旧的 dumpsys 读 scheme 那路。
 * 纯 Java，不依赖 Android API，可离线单测（javac + 固件）。
 */
public final class AxmlParser {

    /** 一条 <data> 声明（一个 intent-filter 里可有多条）。 */
    public static final class Data {
        public String scheme;
        public String host;
        public String path;
        public String pathPrefix;
        public String pathPattern;
    }

    /** 一个带 ACTION_VIEW 的 intent-filter（只认
     * activity / activity-alias 下的）。 */
    public static final class Filter {
        public final List<Data> datas = new ArrayList<>();
    }

    private static final int CHUNK_STRING_POOL = 0x0001;
    private static final int CHUNK_START_ELEMENT = 0x0102;
    private static final int CHUNK_END_ELEMENT = 0x0103;
    private static final int TYPE_STRING = 0x03;

    /** 从 APK 文件里读一个 zip 条目（AndroidManifest.xml）。 */
    public static byte[] readZipEntry(String apkPath,
            String entryName) {
        if (apkPath == null || entryName == null) return null;
        ZipFile zf = null;
        try {
            zf = new ZipFile(apkPath);
            java.util.zip.ZipEntry e = zf.getEntry(entryName);
            if (e == null) return null;
            InputStream in = zf.getInputStream(e);
            ByteArrayOutputStream out =
                    new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            in.close();
            return out.toByteArray();
        } catch (Throwable t) {
            return null;
        } finally {
            try {
                if (zf != null) zf.close();
            } catch (Throwable ignored) {
            }
        }
    }

    /** 解析二进制 Manifest，返回所有带 ACTION_VIEW 的
     * intent-filter。解析失败返回空表，不抛错。 */
    public static List<Filter> parseManifest(byte[] axml) {
        List<Filter> out = new ArrayList<>();
        if (axml == null || axml.length < 8) return out;
        try {
            Reader r = new Reader(axml);
            if (r.u32(0) != 0x00080003) return out;
            List<String> pool = new ArrayList<>();
            List<String> stack = new ArrayList<>();
            Filter cur = null;
            boolean curView = false;
            int off = 8;
            int guard = 0;
            while (off + 8 <= axml.length
                    && guard++ < 100000) {
                int type = r.u16(off);
                int size = r.u32(off + 4);
                if (size < 8 || off + size > axml.length) {
                    break;
                }
                if (type == CHUNK_STRING_POOL
                        && pool.isEmpty()) {
                    pool = readStringPool(r, off);
                } else if (type == CHUNK_START_ELEMENT) {
                    String name = elementName(r, off, pool);
                    if (name == null) name = "";
                    if ("intent-filter".equals(name)) {
                        String parent = stack.isEmpty()
                                ? "" : stack.get(
                                        stack.size() - 1);
                        if ("activity".equals(parent)
                                || "activity-alias"
                                        .equals(parent)) {
                            cur = new Filter();
                            curView = false;
                        }
                    } else if ("action".equals(name)
                            && cur != null) {
                        String an = attrString(r, off, pool,
                                "name");
                        if ("android.intent.action.VIEW"
                                .equals(an)) {
                            curView = true;
                        }
                    } else if ("data".equals(name)
                            && cur != null) {
                        Data d = new Data();
                        d.scheme = attrString(r, off, pool,
                                "scheme");
                        d.host = attrString(r, off, pool,
                                "host");
                        d.path = attrString(r, off, pool,
                                "path");
                        d.pathPrefix = attrString(r, off,
                                pool, "pathPrefix");
                        d.pathPattern = attrString(r, off,
                                pool, "pathPattern");
                        if (d.scheme != null
                                || d.host != null
                                || d.path != null
                                || d.pathPrefix != null
                                || d.pathPattern != null) {
                            cur.datas.add(d);
                        }
                    }
                    stack.add(name);
                } else if (type == CHUNK_END_ELEMENT) {
                    if (!stack.isEmpty()) {
                        String name = stack.remove(
                                stack.size() - 1);
                        if ("intent-filter".equals(name)
                                && cur != null) {
                            if (curView
                                    && !cur.datas.isEmpty()) {
                                out.add(cur);
                            }
                            cur = null;
                            curView = false;
                        }
                    }
                }
                off += size;
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** 小端读数（越界返回 0，不抛错）。 */
    private static final class Reader {
        final byte[] b;

        Reader(byte[] b) {
            this.b = b;
        }

        int u16(int off) {
            if (off < 0 || off + 2 > b.length) return 0;
            return (b[off] & 0xff)
                    | ((b[off + 1] & 0xff) << 8);
        }

        int u32(int off) {
            if (off < 0 || off + 4 > b.length) return 0;
            return u16(off) | (u16(off + 2) << 16);
        }
    }

    private static List<String> readStringPool(Reader r,
            int off) {
        List<String> pool = new ArrayList<>();
        int stringCount = r.u32(off + 8);
        int flags = r.u32(off + 16);
        int stringsStart = r.u32(off + 20);
        if (stringCount <= 0 || stringCount > 100000) {
            return pool;
        }
        boolean utf8 = (flags & 0x100) != 0;
        int offsetsBase = off + 28;
        int dataBase = off + stringsStart;
        for (int i = 0; i < stringCount; i++) {
            int strOff = r.u32(offsetsBase + i * 4);
            int pos = dataBase + strOff;
            if (pos < 0 || pos >= r.b.length) {
                pool.add("");
                continue;
            }
            pool.add(readPoolString(r, pos, utf8));
        }
        return pool;
    }

    private static String readPoolString(Reader r, int pos,
            boolean utf8) {
        try {
            if (utf8) {
                int p = pos + utf8LenBytes(r, pos);
                int utf8Len = readUtf8Len(r, p);
                p += utf8LenBytes(r, p);
                if (utf8Len < 0 || p + utf8Len > r.b.length) {
                    return "";
                }
                return new String(r.b, p, utf8Len, "UTF-8");
            }
            int len = r.u16(pos);
            int p = pos + 2;
            if ((len & 0x8000) != 0) {
                len = ((len & 0x7fff) << 16) | r.u16(p);
                p += 2;
            }
            if (len < 0 || p + len * 2 > r.b.length) {
                return "";
            }
            char[] chars = new char[len];
            for (int i = 0; i < len; i++) {
                chars[i] = (char) r.u16(p + i * 2);
            }
            return new String(chars);
        } catch (Throwable t) {
            return "";
        }
    }

    /** UTF-8 池里的变长长度（1 或 2 字节）。 */
    private static int readUtf8Len(Reader r, int pos) {
        if (pos < 0 || pos >= r.b.length) return 0;
        int b0 = r.b[pos] & 0xff;
        if ((b0 & 0x80) == 0) return b0;
        if (pos + 1 >= r.b.length) return 0;
        return ((b0 & 0x7f) << 8) | (r.b[pos + 1] & 0xff);
    }

    private static int utf8LenBytes(Reader r, int pos) {
        if (pos < 0 || pos >= r.b.length) return 1;
        return ((r.b[pos] & 0x80) == 0) ? 1 : 2;
    }

    /** start-element 块的元素名（池下标在 off+20）。 */
    private static String elementName(Reader r, int off,
            List<String> pool) {
        int idx = r.u32(off + 20);
        if (idx < 0 || idx >= pool.size()) return null;
        return pool.get(idx);
    }

    /** start-element 块里某属性的字符串值（只认
     * TYPE_STRING，资源引用不认）。 */
    private static String attrString(Reader r, int off,
            List<String> pool, String want) {
        int attrStart = r.u16(off + 24);
        int attrSize = r.u16(off + 26);
        int attrCount = r.u16(off + 28);
        if (attrStart < 0 || attrSize < 20 || attrCount < 0
                || attrCount > 256) {
            return null;
        }
        // v1335 修：attributeStart 是相对 attrExt 起点
        // （chunk 内 +16，节点头 16 字节之后）的偏移，
        // 不是相对 chunk 起点。之前写成 off + attrStart，
        // 属性区读偏了 16 字节，全是错位垃圾，attrString
        // 永远匹配不到 name/scheme/host，parseManifest
        // 对任何 Manifest 都返回 0 个 filter，探针永远
        // 报「Manifest 里没声明深链」（v1324 起一直坏）。
        int base = off + 16 + attrStart;
        for (int i = 0; i < attrCount; i++) {
            int a = base + i * attrSize;
            int nameIdx = r.u32(a + 4);
            if (nameIdx < 0 || nameIdx >= pool.size()) {
                continue;
            }
            if (!want.equals(pool.get(nameIdx))) continue;
            int dataType = r.b.length > a + 15
                    ? (r.b[a + 15] & 0xff) : 0;
            if (dataType != TYPE_STRING) return null;
            int valIdx = r.u32(a + 16);
            if (valIdx < 0 || valIdx >= pool.size()) {
                return null;
            }
            return pool.get(valIdx);
        }
        return null;
    }
}
