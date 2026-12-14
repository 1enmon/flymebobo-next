package com.chenan.flymebobo;

import android.app.Activity;
import android.app.Dialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * flymebobo 2.0 — update check (v430, user 2026-11-23).
 *
 * After the user publishes a new release on GitHub, the phone
 * detects it and PROMPTS — never a silent install (user
 * "不要静默安装" / "提示一下有更新就行"). The check reads the
 * latest release of 1enmon/flymebobo-next, parses the versionCode
 * out of the APK asset name (flymebobo-2.4-v430.apk -> 430) and
 * compares it with the installed versionCode. A newer release
 * shows a dialog (in the app) and/or a system notification.
 * v521: the download happens in-app (progress dialog, no
 * browser round-trip) and hands the finished APK to the system
 * installer; the final install tap is still the user's, as
 * before — Android never allows a silent install here.
 *
 * Built fresh for 2.0 (not copied from 1.x). Only framework APIs:
 * HttpURLConnection + org.json, no new dependencies.
 *
 * v921: the update dialogs wear the app's own dialog style
 * (same spec as the v916 restart / about dialogs — self-drawn
 * white card, teal primary button), and the APK download
 * falls over from the direct GitHub URL to mirror prefixes
 * when a route fails or stalls (~15s without a new byte).
 */
public final class UpdateChecker {

    private UpdateChecker() {
    }

    private static final String REPO = "1enmon/flymebobo-next";
    private static final String API_URL =
            "https://api.github.com/repos/" + REPO + "/releases/latest";

    /** SharedPreferences for "already notified for this version". */
    private static final String PREFS = "flymebobo_update";
    private static final String KEY_NOTIFIED_CODE = "notifiedCode";

    private static final String CHANNEL_ID = "flymebobo_update";
    private static final int NOTIFY_ID = 9001;

    /** Result of one check. */
    public static final class UpdateInfo {
        /** True when the release is newer than the installed build. */
        public boolean available;
        /** The release's versionCode (from the APK asset name). */
        public int latestCode;
        /** The release's versionName (from the tag, without "v"). */
        public String latestName;
        /** The APK's browser download URL (null when unavailable). */
        public String downloadUrl;
        /** v840: the asset's byte size from the GitHub API
         * (integrity check for downloads and cache reuse,
         * audit high-9). 0 when the API didn't report one. */
        public long latestSize;
        /** v524: the release notes (GitHub release "body") so the
         * update dialog can show what's new before downloading. */
        public String releaseNotes;
        /** Non-null when the check itself failed (network / parse). */
        public String error;
    }

    public interface Callback {
        void onResult(UpdateInfo info);
    }

    /** Run one check on a background thread; the callback runs on
     * the main thread. */
    public static void checkAsync(final Context ctx,
            final Callback cb) {
        if (ctx == null || cb == null) {
            return;
        }
        final Context appCtx = ctx.getApplicationContext();
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override
            public void run() {
                final UpdateInfo info = checkSync(appCtx);
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            cb.onResult(info);
                        } catch (Throwable ignored) {
                        }
                    }
                });
            }
        }).start();
    }

    /** The actual check (background thread only): installed
     * versionCode vs the latest GitHub release's APK asset. */
    private static UpdateInfo checkSync(Context ctx) {
        UpdateInfo info = new UpdateInfo();
        int installed = 0;
        try {
            installed = ctx.getPackageManager()
                    .getPackageInfo(ctx.getPackageName(), 0).versionCode;
        } catch (Throwable ignored) {
        }
        HttpURLConnection conn = null;
        try {
            URL url = new URL(API_URL);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            // GitHub's API refuses requests without a User-Agent.
            conn.setRequestProperty("User-Agent", "flymebobo");
            conn.setRequestProperty("Accept",
                    "application/vnd.github+json");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);
            int status = conn.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                info.error = "GitHub HTTP " + status;
                return info;
            }
            InputStream in = conn.getInputStream();
            BufferedReader r = new BufferedReader(
                    new InputStreamReader(in, "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) {
                sb.append(line);
            }
            try {
                r.close();
            } catch (Throwable ignored) {
            }
            JSONObject release = new JSONObject(sb.toString());
            String tag = release.optString("tag_name", "");
            info.latestName = tag.startsWith("v")
                    ? tag.substring(1) : tag;
            // v524: release notes ride along in the same response
            // (user 2026-11-26 "更新内容预览") — the dialog shows
            // them before offering the download.
            info.releaseNotes = release.optString("body", "");
            JSONArray assets = release.optJSONArray("assets");
            if (assets == null) {
                info.error = "no assets";
                return info;
            }
            int bestCode = 0;
            String bestUrl = null;
            long bestSize = 0;
            for (int i = 0; i < assets.length(); i++) {
                JSONObject a = assets.optJSONObject(i);
                if (a == null) {
                    continue;
                }
                String name = a.optString("name", "");
                if (!name.startsWith("flymebobo-")
                        || !name.endsWith(".apk")) {
                    continue;
                }
                int code = parseCodeFromName(name);
                if (code > bestCode) {
                    bestCode = code;
                    bestUrl = a.optString("browser_download_url",
                            null);
                    bestSize = a.optLong("size", 0);
                }
            }
            if (bestCode <= 0 || bestUrl == null) {
                info.error = "no apk asset";
                return info;
            }
            info.latestCode = bestCode;
            info.downloadUrl = bestUrl;
            info.latestSize = bestSize;
            info.available = bestCode > installed;
            return info;
        } catch (Throwable t) {
            info.error = t.getMessage() != null
                    ? t.getMessage() : t.toString();
            return info;
        } finally {
            if (conn != null) {
                try {
                    conn.disconnect();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /** "flymebobo-2.4-v430.apk" -> 430; -1 when unparsable. */
    private static int parseCodeFromName(String name) {
        try {
            int v = name.lastIndexOf("-v");
            int dot = name.lastIndexOf(".apk");
            if (v < 0 || dot <= v + 2) {
                return -1;
            }
            return Integer.parseInt(name.substring(v + 2, dot));
        } catch (Throwable ignored) {
            return -1;
        }
    }

    /** 显示版本号四段形态（wei 2026-12-12 定）：
     * tag 三段（2.6.3）补小号成 2.6.3.1228；tag
     * 已是四段则原样，不重复拼。更新判断只比
     * versionCode，与 versionName 形态无关。 */
    private static String displayVersion(UpdateInfo info) {
        String n = info.latestName == null ? "" : info.latestName;
        int dots = 0;
        for (int i = 0; i < n.length(); i++) {
            if (n.charAt(i) == '.') dots++;
        }
        return dots >= 3 ? n : n + "." + info.latestCode;
    }

    /** Post the "new version" system notification — once per
     * versionCode (a later check for the same release stays quiet).
     * Tapping it opens the release download page; nothing is
     * installed automatically. */
    public static void notifyUpdate(Context ctx, UpdateInfo info) {
        if (ctx == null || info == null || !info.available
                || info.downloadUrl == null) {
            return;
        }
        try {
            SharedPreferences p = ctx.getSharedPreferences(PREFS,
                    Context.MODE_PRIVATE);
            if (p.getInt(KEY_NOTIFIED_CODE, -1) == info.latestCode) {
                return;
            }
            p.edit().putInt(KEY_NOTIFIED_CODE, info.latestCode)
                    .apply();
        } catch (Throwable ignored) {
        }
        try {
            NotificationManager nm = (NotificationManager)
                    ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) {
                return;
            }
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel(
                        CHANNEL_ID, "版本更新",
                        NotificationManager.IMPORTANCE_DEFAULT);
                nm.createNotificationChannel(ch);
            }
            // v521: tapping the notification opens the app; its
            // on-open check shows the download dialog in-app.
            Intent view = new Intent(ctx, MainActivity.class);
            view.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent pi = PendingIntent.getActivity(ctx, 0, view,
                    PendingIntent.FLAG_UPDATE_CURRENT
                            | PendingIntent.FLAG_IMMUTABLE);
            String text = "v" + displayVersion(info)
                    + " 已发布，点此打开应用更新";
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) {
                b = new Notification.Builder(ctx, CHANNEL_ID);
            } else {
                b = new Notification.Builder(ctx);
            }
            b.setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle("轻气泡有新版本")
                    .setContentText(text)
                    .setContentIntent(pi)
                    .setAutoCancel(true);
            nm.notify(NOTIFY_ID, b.build());
        } catch (Throwable ignored) {
        }
    }

    /** The in-app prompt: a dialog with the new version and a
     * "下载更新" button that downloads inside the app (v521) and
     * then hands the APK to the system installer. Call on the
     * main thread (checkAsync's callback already is). */
    public static void showUpdateDialog(final Activity activity,
            final UpdateInfo info) {
        if (activity == null || info == null || !info.available
                || info.downloadUrl == null) {
            return;
        }
        try {
            String msg = "轻气泡 v" + displayVersion(info)
                    + " 已发布";
            // v524: show the release notes first, so the user sees
            // what's new before choosing download or ignore.
            if (info.releaseNotes != null
                    && !info.releaseNotes.trim().isEmpty()) {
                String notes = info.releaseNotes.trim();
                if (notes.length() > 800) {
                    notes = notes.substring(0, 800) + "…";
                }
                msg += "\n\n更新内容：\n" + notes;
            }
            msg += "\n\n是否下载更新？";
            Dialog dlg = newStyledDialog(activity);
            LinearLayout box = styledCard(activity, "发现新版本");
            box.addView(styledMessage(activity, msg));
            styledButtons(activity, box, dlg, "稍后", null,
                    "下载更新", new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            downloadAndInstall(activity, info);
                        }
                    });
            dlg.setContentView(box);
            styledShow(activity, dlg);
        } catch (Throwable ignored) {
        }
    }

    // ---- App-styled dialogs (v921) ----
    // wei 定：更新流程弹窗与设置页同款——自绘白卡大
    // 圆角（16dp）、标题 16sp 墨色加粗、正文 13.5sp、
    // 主按钮青绿 #0D9F8A、次按钮灰色文字钮；与 v916
    // 重启确认框 / 关于弹窗同一套规格。文案与逻辑不
    // 动，只换外壳。

    private static final int C_INK = Color.rgb(15, 23, 42);
    private static final int C_BODY = Color.rgb(51, 65, 85);
    private static final int C_SUB = Color.rgb(100, 116, 139);
    private static final int C_TEAL = Color.rgb(13, 159, 138);

    private static int dp(Activity activity, int value) {
        return (int) (value * activity.getResources()
                .getDisplayMetrics().density + 0.5f);
    }

    private static Dialog newStyledDialog(Activity activity) {
        Dialog dlg = new Dialog(activity);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        return dlg;
    }

    /** White card (16dp corners) with the bold 16sp title
     * already added; callers append body / buttons. */
    private static LinearLayout styledCard(Activity activity,
            String title) {
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(activity, 20), dp(activity, 18),
                dp(activity, 20), dp(activity, 16));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(activity, 16));
        box.setBackground(bg);
        TextView titleView = new TextView(activity);
        titleView.setText(title);
        titleView.setTextSize(16);
        titleView.setTextColor(C_INK);
        titleView.getPaint().setFakeBoldText(true);
        box.addView(titleView);
        return box;
    }

    private static void styledShow(Activity activity,
            Dialog dlg) {
        Window win = dlg.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams wlp = win.getAttributes();
            wlp.width = (int) (activity.getResources()
                    .getDisplayMetrics().widthPixels * 0.88);
            win.setAttributes(wlp);
        }
        dlg.show();
    }

    /** Body text in a height-capped ScrollView, so long
     * release notes scroll like they did inside the old
     * AlertDialog instead of pushing the card off-screen. */
    private static View styledMessage(final Activity activity,
            String text) {
        TextView body = new TextView(activity);
        body.setText(text);
        body.setTextSize(13.5f);
        body.setTextColor(C_BODY);
        body.setLineSpacing(dp(activity, 3), 1f);
        ScrollView scroll = new ScrollView(activity) {
            @Override
            protected void onMeasure(int widthSpec,
                    int heightSpec) {
                int max = (int) (activity.getResources()
                        .getDisplayMetrics().heightPixels * 0.45);
                if (MeasureSpec.getSize(heightSpec) > max) {
                    heightSpec = MeasureSpec.makeMeasureSpec(
                            max, MeasureSpec.getMode(heightSpec));
                }
                super.onMeasure(widthSpec, heightSpec);
            }
        };
        scroll.addView(body);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(activity, 8);
        scroll.setLayoutParams(lp);
        return scroll;
    }

    private static Button styledPrimary(Activity activity,
            String text) {
        Button b = new Button(activity);
        b.setText(text);
        b.setTextSize(14);
        b.setTextColor(Color.WHITE);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(C_TEAL);
        bg.setCornerRadius(dp(activity, 10));
        b.setBackground(bg);
        return b;
    }

    private static Button styledSecondary(Activity activity,
            String text) {
        Button b = new Button(activity);
        b.setText(text);
        b.setTextSize(14);
        b.setTextColor(C_SUB);
        b.setBackground(null);
        return b;
    }

    /** Old AlertDialog click semantics: dismiss first,
     * then run the button's action (if any). */
    private static View.OnClickListener dismissThen(
            final Dialog dlg,
            final View.OnClickListener action) {
        return new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    dlg.dismiss();
                } catch (Throwable ignored) {
                }
                if (action != null) {
                    action.onClick(v);
                }
            }
        };
    }

    /** Secondary (weight 1) + primary (weight 2) in one
     * row; a lone full-width primary when negativeText is
     * null (the About dialog's single-button shape). */
    private static void styledButtons(Activity activity,
            LinearLayout box, Dialog dlg, String negativeText,
            View.OnClickListener negativeAction,
            String positiveText,
            View.OnClickListener positiveAction) {
        if (negativeText == null) {
            Button pos = styledPrimary(activity, positiveText);
            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(activity, 14);
            pos.setLayoutParams(lp);
            pos.setOnClickListener(
                    dismissThen(dlg, positiveAction));
            box.addView(pos);
            return;
        }
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(activity, 14);
        row.setLayoutParams(rowLp);
        Button neg = styledSecondary(activity, negativeText);
        neg.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        neg.setOnClickListener(
                dismissThen(dlg, negativeAction));
        row.addView(neg);
        Button pos = styledPrimary(activity, positiveText);
        pos.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f));
        pos.setOnClickListener(
                dismissThen(dlg, positiveAction));
        row.addView(pos);
        box.addView(row);
    }

    // ---- in-app download + install (v521) ----

    private static volatile boolean sDownloadCancelled;

    private static File updateDir(Context ctx) {
        File dir = new File(ctx.getCacheDir(), "update");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    private static File updateFile(Context ctx, UpdateInfo info) {
        return new File(updateDir(ctx),
                "flymebobo-update-" + info.latestCode + ".apk");
    }

    /** v840: 下载包完整性校验（全盘审计高-9）——能被
     * PackageManager 解析、包名是本模块、版本号与目标
     * 版本一致，三样全过才算好包。此前零校验：弱网截
     * 断的坏包被 rename 成正式文件后，复用判定只看
     * 「存在且 >0」，每次更新都拿坏包去装、失败、永
     * 不重下，用户无自愈入口。 */
    private static boolean verifyDownloadedApk(Context ctx,
            File file, int expectCode) {
        try {
            if (file == null || !file.isFile()
                    || file.length() <= 0) {
                return false;
            }
            android.content.pm.PackageInfo pi = ctx
                    .getPackageManager()
                    .getPackageArchiveInfo(
                            file.getAbsolutePath(), 0);
            if (pi == null) {
                return false;
            }
            if (!ctx.getPackageName().equals(pi.packageName)) {
                return false;
            }
            return pi.versionCode == expectCode;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Download the release APK inside the app, with a progress
     * dialog, then hand it to the system installer. A finished
     * download for the same versionCode is reused, so the
     * grant-install-permission round trip never re-downloads. */
    public static void downloadAndInstall(final Activity activity,
            final UpdateInfo info) {
        if (activity == null || info == null
                || info.downloadUrl == null) {
            return;
        }
        final File target = updateFile(activity, info);
        if (target.isFile() && target.length() > 0) {
            // v840: 复用前先验包（高-9）——大小与 API 报
            // 的 asset size 对不上、或解析/包名/版本任
            // 一不过，删掉坏包走正常下载，不再永久复用。
            boolean sizeOk = info.latestSize <= 0
                    || target.length() == info.latestSize;
            if (sizeOk && verifyDownloadedApk(activity,
                    target, info.latestCode)) {
                installDownloaded(activity, target);
                return;
            }
            try {
                target.delete();
            } catch (Throwable ignored) {
            }
        }

        final Handler main = new Handler(Looper.getMainLooper());
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        final TextView status = new TextView(activity);
        status.setTextSize(13.5f);
        status.setTextColor(C_BODY);
        status.setText("正在下载 " + target.getName());
        final ProgressBar bar = new ProgressBar(activity, null,
                android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setIndeterminate(true);
        bar.setProgressTintList(
                ColorStateList.valueOf(C_TEAL));
        bar.setIndeterminateTintList(
                ColorStateList.valueOf(C_TEAL));
        LinearLayout.LayoutParams barLp =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
        barLp.topMargin = dp(activity, 10);
        box.addView(status);
        box.addView(bar, barLp);
        LinearLayout.LayoutParams boxLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        boxLp.topMargin = dp(activity, 8);

        sDownloadCancelled = false;
        // v921: 进度弹窗换自家卡；「取消」是灰色文字钮
        // （次按钮规格），点它置取消标记并关窗——与旧
        // AlertDialog 负按钮同语义，下载线程照旧收尾。
        final Dialog dlg = newStyledDialog(activity);
        LinearLayout card = styledCard(activity, "下载更新");
        card.addView(box, boxLp);
        Button cancelBtn = styledSecondary(activity, "取消");
        LinearLayout.LayoutParams cancelLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        cancelLp.topMargin = dp(activity, 14);
        cancelBtn.setLayoutParams(cancelLp);
        cancelBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sDownloadCancelled = true;
                try {
                    dlg.dismiss();
                } catch (Throwable ignored) {
                }
            }
        });
        card.addView(cancelBtn);
        dlg.setContentView(card);
        dlg.setCancelable(false);
        styledShow(activity, dlg);

        new Thread(new Runnable() {
            @Override
            public void run() {
                File tmp = new File(target.getParentFile(),
                        target.getName() + ".part");
                // v921: 下载线路三级轮换——先直连
                // GitHub 官方地址；连接失败、报错或
                // 中途约 15 秒无新字节（读超时即触发）
                // 自动换镜像前缀接着下，两个镜像按序
                // 尝试；全线路失败才报「下载失败」。
                // 每条线路下完照旧走 v840 完整性校验
                // （大小 + 可解析 + 包名 + 版本号），
                // 校验不过同样换下一条线路。
                String[] routeNames = {"direct", "mirror1",
                        "mirror2"};
                String[] routeUrls = {info.downloadUrl,
                        "https://gh-proxy.com/"
                                + info.downloadUrl,
                        "https://ghfast.top/"
                                + info.downloadUrl};
                Throwable lastError = null;
                boolean ok = false;
                for (int r = 0; r < routeUrls.length; r++) {
                    if (sDownloadCancelled) {
                        break;
                    }
                    try {
                        long done = downloadToFile(
                                routeUrls[r], tmp, bar, status,
                                main);
                        if (info.latestSize > 0
                                && done != info.latestSize) {
                            throw new java.io.IOException(
                                    "下载大小异常，请重试");
                        }
                        if (!verifyDownloadedApk(activity, tmp,
                                info.latestCode)) {
                            throw new java.io.IOException(
                                    "安装包校验失败，请重试");
                        }
                        if (!tmp.renameTo(target)) {
                            throw new java.io.IOException(
                                    "保存安装包失败");
                        }
                        FileLog.i("Update download route="
                                + routeNames[r] + " ok");
                        ok = true;
                        break;
                    } catch (DownloadCancelled cancelled) {
                        break;
                    } catch (Throwable t) {
                        lastError = t;
                        FileLog.i("Update download route="
                                + routeNames[r] + " failed: "
                                + t.getMessage());
                        try {
                            tmp.delete();
                        } catch (Throwable ignored) {
                        }
                    }
                }
                if (sDownloadCancelled) {
                    try {
                        tmp.delete();
                    } catch (Throwable ignored) {
                    }
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            try { dlg.dismiss(); } catch (Throwable ignored) {}
                        }
                    });
                    return;
                }
                if (ok) {
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            try { dlg.dismiss(); } catch (Throwable ignored) {}
                            installDownloaded(activity, target);
                        }
                    });
                    return;
                }
                final Throwable err = lastError;
                try {
                    tmp.delete();
                } catch (Throwable ignored) {
                }
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        try { dlg.dismiss(); } catch (Throwable ignored) {}
                        showDownloadFailed(activity, err);
                    }
                });
            }
        }).start();
    }

    /** Marker thrown out of downloadToFile when the user
     * cancels; never treated as a route failure. */
    private static final class DownloadCancelled
            extends Exception {
    }

    /** Download one URL into tmp, posting progress to the
     * dialog; returns the byte count written. The 15s read
     * timeout doubles as the stall detector: ~15s without
     * a new byte aborts the attempt (SocketTimeoutException)
     * so the caller can fall over to the next route. The
     * byte-count-vs-ContentLength integrity check (v840)
     * stays here; size-vs-API and APK verification run in
     * the caller, per route. */
    private static long downloadToFile(String urlStr, File tmp,
            final ProgressBar bar, final TextView status,
            final Handler main) throws Exception {
        HttpURLConnection conn = null;
        InputStream in = null;
        FileOutputStream out = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestProperty("User-Agent", "flymebobo");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(15000);
            int code = conn.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                throw new java.io.IOException("HTTP " + code);
            }
            final long total = conn.getContentLength();
            in = conn.getInputStream();
            out = new FileOutputStream(tmp);
            byte[] buf = new byte[16384];
            long done = 0;
            int n;
            while ((n = in.read(buf)) >= 0) {
                if (sDownloadCancelled) {
                    throw new DownloadCancelled();
                }
                out.write(buf, 0, n);
                done += n;
                final long doneF = done;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (total > 0) {
                            bar.setIndeterminate(false);
                            bar.setProgress((int) (doneF
                                    * 100 / total));
                            status.setText("正在下载 "
                                    + (doneF / 1024)
                                    + " KB / "
                                    + (total / 1024)
                                    + " KB");
                        } else {
                            status.setText("正在下载 "
                                    + (doneF / 1024)
                                    + " KB");
                        }
                    }
                });
            }
            out.close();
            out = null;
            in.close();
            in = null;
            // v840: 字节数与 ContentLength 对不上即判
            // 截断（本线路失败，删 .part 由调用方处理，
            // 绝不 rename 成正式文件毒化缓存）。
            if (total > 0 && done != total) {
                throw new java.io.IOException(
                        "下载不完整（" + done + "/"
                                + total + "），请重试");
            }
            return done;
        } finally {
            if (out != null) {
                try { out.close(); } catch (Throwable ignored) {}
            }
            if (in != null) {
                try { in.close(); } catch (Throwable ignored) {}
            }
            if (conn != null) {
                try {
                    conn.disconnect();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /** v921: 「下载失败」换自家卡（单青绿主按钮
     * 「知道了」），文案仍是原异常信息。 */
    private static void showDownloadFailed(Activity activity,
            Throwable t) {
        try {
            Dialog dlg = newStyledDialog(activity);
            LinearLayout box = styledCard(activity, "下载失败");
            box.addView(styledMessage(activity,
                    String.valueOf(t == null ? null
                            : t.getMessage())));
            styledButtons(activity, box, dlg, null, null,
                    "知道了", null);
            dlg.setContentView(box);
            styledShow(activity, dlg);
        } catch (Throwable ignored) {
        }
    }

    /** Hand a downloaded APK to the system installer. On
     * Android 8+ the user must first allow this app to install
     * packages; the downloaded file stays cached, so after
     * granting they just tap 检查更新 again to continue. */
    private static void installDownloaded(final Activity activity,
            final File file) {
        if (Build.VERSION.SDK_INT >= 26
                && !activity.getPackageManager()
                        .canRequestPackageInstalls()) {
            try {
                Dialog dlg = newStyledDialog(activity);
                LinearLayout box = styledCard(activity,
                        "需要安装权限");
                box.addView(styledMessage(activity,
                        "系统要求先允许轻气泡安装应用。"
                                + "开启后回来再点一次「检查更新」即可继续"
                                + "安装（安装包已下载好，不用重下）。"));
                styledButtons(activity, box, dlg, "取消", null,
                        "去设置", new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                try {
                                    Intent it = new Intent(
                                            Settings
                                            .ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                            Uri.parse("package:"
                                                    + activity
                                                    .getPackageName()));
                                    activity.startActivity(it);
                                } catch (Throwable ignored) {
                                }
                            }
                        });
                dlg.setContentView(box);
                styledShow(activity, dlg);
            } catch (Throwable ignored) {
            }
            return;
        }
        try {
            Uri uri = new Uri.Builder()
                    .scheme("content")
                    .authority(ApkFileProvider.AUTHORITY)
                    .appendPath(file.getName())
                    .build();
            Intent it = new Intent(Intent.ACTION_VIEW);
            it.setDataAndType(uri,
                    "application/vnd.android.package-archive");
            it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(it);
        } catch (Throwable t) {
            Toast.makeText(activity, "打开安装界面失败",
                    Toast.LENGTH_LONG).show();
        }
    }
}
