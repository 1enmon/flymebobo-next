package com.chenan.flymebobo;

import android.animation.ObjectAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.StrikethroughSpan;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** v1246 按人记事深化（wei 定预览
 * an-ren-ji-shi-shen-hua-she-ji-yu-lan，布局/文
 * 案/计数/排序按预览原样）：列表 + 一人一页，
 * 接记忆本真数据（AiMemory 事实 + 结构化待办
 * + 亲手教的条目），预览里的示例人物一律不进
 * 正式代码。入口唯一：管家 › 记忆本 › 按人记事。 */
public class XinyuPeopleActivity extends Activity {

    private static final int BG = Color.rgb(237, 242, 248);
    private static final int INK = Color.rgb(22, 32, 43);
    private static final int SUB = Color.rgb(93, 109, 125);
    private static final int SUB2 = Color.rgb(122, 135, 148);
    private static final int MUTED = Color.rgb(147, 162, 177);
    private static final int FAINT = Color.rgb(176, 189, 201);
    private static final int HAIR = Color.rgb(238, 243, 248);
    private static final int TEAL = Color.rgb(13, 159, 138);
    private static final int TEAL_D = Color.rgb(13, 122, 104);
    private static final int TEAL_DIS = Color.rgb(185, 217, 211);
    private static final int TINT = Color.rgb(226, 244, 240);
    private static final int AMBER = Color.rgb(217, 119, 6);
    private static final int AMBER_D = Color.rgb(180, 83, 9);
    private static final int AMBER_BG = Color.rgb(253, 243, 227);
    private static final int BLUE = Color.rgb(37, 99, 235);
    private static final int BLUE_BG = Color.rgb(227, 237, 253);
    private static final int PINK = Color.rgb(190, 75, 125);
    private static final int PINK_BG = Color.rgb(251, 231, 240);
    private static final int ROSE = Color.rgb(214, 69, 69);
    private static final int GRAY_BG = Color.rgb(238, 243, 248);
    private static final int[] AVATAR_COLORS = {
            0xFF0D9F8A, 0xFF3B82C4, 0xFFE08A3C,
            0xFFC45B8A, 0xFF6A7FD7, 0xFF4D9E57};

    private FrameLayout root;
    private LinearLayout listScreen;
    private LinearLayout detailScreen;
    private LinearLayout listBox;
    private ScrollView detailScroll;
    private LinearLayout detailBox;
    private TextView listMeta;
    private EditText searchInput;

    private boolean detailOpen = false;
    private String currentPerson = null;
    private String filter = "all";
    private String editingEntryId = null;
    private String entryType = "note";
    private String editingPersonName = null;

    private String pendingDelKind = null;
    private String pendingDelId = null;
    private String pendingDelLabel = null;

    private View entryOverlay;
    private View entrySheet;
    private TextView entrySheetTitle;
    private TextView entrySheetSub;
    private TextView entryFieldLabel;
    private EditText entryText;
    private TextView entrySave;
    private final List<TextView> typeSegBtns =
            new ArrayList<>();

    private View personOverlay;
    private View personSheet;
    private TextView personSheetTitle;
    private TextView personSheetSub;
    private EditText personNameInput;
    private EditText personRelInput;
    private TextView personSave;
    private TextView personDeleteLink;

    private View confirmOverlay;
    private View confirmCard;
    private TextView confirmTitle;
    private TextView confirmText;

    private int dp(int v) {
        return Math.round(v * getResources()
                .getDisplayMetrics().density);
    }

    private int statusBarHeight() {
        int id = getResources().getIdentifier(
                "status_bar_height", "dimen", "android");
        return id > 0 ? getResources()
                .getDimensionPixelSize(id) : dp(24);
    }

    private int navBarHeight() {
        int id = getResources().getIdentifier(
                "navigation_bar_height", "dimen", "android");
        return id > 0 ? getResources()
                .getDimensionPixelSize(id) : 0;
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        try {
            Window w = getWindow();
            w.setStatusBarColor(Color.TRANSPARENT);
            w.setNavigationBarColor(Color.TRANSPARENT);
            w.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
            w.setSoftInputMode(
                    android.view.WindowManager.LayoutParams
                            .SOFT_INPUT_ADJUST_RESIZE);
        } catch (Throwable ignored) {
        }
        getWindow().setBackgroundDrawable(
                new ColorDrawable(BG));
        root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        buildListScreen();
        buildDetailScreen();
        buildEntrySheet();
        buildPersonSheet();
        buildConfirm();
        setContentView(root);
        renderList();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (detailOpen && currentPerson != null) {
            renderDetail();
        } else {
            renderList();
        }
    }

    @Override
    public void onBackPressed() {
        if (confirmOverlay.getVisibility()
                == View.VISIBLE) {
            hideConfirm();
            return;
        }
        if (entryOverlay.getVisibility()
                == View.VISIBLE) {
            hideSheet(entryOverlay);
            return;
        }
        if (personOverlay.getVisibility()
                == View.VISIBLE) {
            hideSheet(personOverlay);
            return;
        }
        if (detailOpen) {
            closeDetail();
            return;
        }
        super.onBackPressed();
    }

    // ---------- 通用件（预览形态） ----------

    private GradientDrawable rounded(int color,
            int radiusDp) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radiusDp));
        return bg;
    }

    private GradientDrawable roundedTop(int color,
            int radiusDp) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadii(new float[]{
                dp(radiusDp), dp(radiusDp),
                dp(radiusDp), dp(radiusDp),
                0, 0, 0, 0});
        return bg;
    }

    private TextView pill(String text, int bgColor,
            int fg) {
        TextView p = new TextView(this);
        p.setText(text);
        p.setTextSize(11);
        p.setTextColor(fg);
        p.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        p.setPadding(dp(8), dp(2), dp(8), dp(2));
        p.setBackground(rounded(bgColor, 999));
        return p;
    }

    private View hairline() {
        View v = new View(this);
        v.setBackgroundColor(HAIR);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Math.max(1, dp(1) / 2));
        lp.topMargin = dp(10);
        lp.bottomMargin = dp(10);
        v.setLayoutParams(lp);
        return v;
    }

    private TextView avatar(String name, int sizeDp,
            float textSp) {
        TextView a = new TextView(this);
        a.setText(name == null || name.isEmpty()
                ? "?" : name.substring(0, 1));
        a.setTextSize(textSp);
        a.setTextColor(Color.WHITE);
        a.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        a.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(AVATAR_COLORS[Math.abs(
                (name == null? 0: name.hashCode()))
                % AVATAR_COLORS.length]);
        bg.setShape(GradientDrawable.OVAL);
        a.setBackground(bg);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        dp(sizeDp), dp(sizeDp));
        a.setLayoutParams(lp);
        return a;
    }

    private String relLabel(String rel) {
        return rel == null || rel.isEmpty()
                ? "认识的人" : rel;
    }

    private String fmtTime(long ts) {
        if (ts <= 0) {
            return "";
        }
        long now = System.currentTimeMillis();
        SimpleDateFormat hm = new SimpleDateFormat(
                "HH:mm", Locale.CHINA);
        String day = new SimpleDateFormat("yyyy-MM-dd",
                Locale.US).format(new Date(ts));
        String today = new SimpleDateFormat("yyyy-MM-dd",
                Locale.US).format(new Date(now));
        String yday = new SimpleDateFormat("yyyy-MM-dd",
                Locale.US).format(new Date(
                        now - 86400000L));
        if (day.equals(today)) {
            return "今天 " + hm.format(new Date(ts));
        }
        if (day.equals(yday)) {
            return "昨天 " + hm.format(new Date(ts));
        }
        return new SimpleDateFormat("M月d日 HH:mm",
                Locale.CHINA).format(new Date(ts));
    }

    private String fmtDay(long ts) {
        if (ts <= 0) {
            return "";
        }
        long now = System.currentTimeMillis();
        String day = new SimpleDateFormat("yyyy-MM-dd",
                Locale.US).format(new Date(ts));
        String today = new SimpleDateFormat("yyyy-MM-dd",
                Locale.US).format(new Date(now));
        String yday = new SimpleDateFormat("yyyy-MM-dd",
                Locale.US).format(new Date(
                        now - 86400000L));
        if (day.equals(today)) {
            return "今天";
        }
        if (day.equals(yday)) {
            return "昨天";
        }
        return new SimpleDateFormat("M月d日",
                Locale.CHINA).format(new Date(ts));
    }

    private void toast(String msg) {
        Toast.makeText(this, msg,
                Toast.LENGTH_SHORT).show();
    }

    private void hideKeyboard() {
        try {
            InputMethodManager imm =
                    (InputMethodManager) getSystemService(
                            INPUT_METHOD_SERVICE);
            View f = getCurrentFocus();
            if (imm != null && f != null) {
                imm.hideSoftInputFromWindow(
                        f.getWindowToken(), 0);
            }
        } catch (Throwable ignored) {
        }
    }

    // ---------- 列表页 ----------

    private void buildListScreen() {
        listScreen = new LinearLayout(this);
        listScreen.setOrientation(LinearLayout.VERTICAL);
        listScreen.setBackgroundColor(BG);
        FrameLayout.LayoutParams lp =
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT);
        listScreen.setLayoutParams(lp);
        listScreen.setPadding(0, statusBarHeight()
                + dp(8), 0, 0);
        root.addView(listScreen);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(dp(20), 0, dp(20), dp(4));
        TextView crumb = new TextView(this);
        crumb.setText("记忆本");
        crumb.setTextSize(13);
        crumb.setTextColor(TEAL);
        crumb.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        head.addView(crumb);
        TextView title = new TextView(this);
        title.setText("按人记事");
        title.setTextSize(27);
        title.setTextColor(INK);
        title.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        title.setPadding(0, dp(2), 0, 0);
        head.addView(title);
        listMeta = new TextView(this);
        listMeta.setTextSize(13);
        listMeta.setTextColor(SUB2);
        listMeta.setPadding(0, dp(4), 0, 0);
        head.addView(listMeta);
        listScreen.addView(head);

        LinearLayout search = new LinearLayout(this);
        search.setOrientation(LinearLayout.HORIZONTAL);
        search.setGravity(Gravity.CENTER_VERTICAL);
        search.setBackground(rounded(Color.WHITE, 16));
        search.setElevation(dp(2));
        search.setPadding(dp(14), 0, dp(14), 0);
        LinearLayout.LayoutParams slp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(46));
        slp.topMargin = dp(14);
        slp.leftMargin = dp(16);
        slp.rightMargin = dp(16);
        slp.bottomMargin = dp(6);
        search.setLayoutParams(slp);
        searchInput = new EditText(this);
        searchInput.setHint("搜人，或者搜记过的事");
        searchInput.setHintTextColor(MUTED);
        searchInput.setTextSize(15);
        searchInput.setTextColor(INK);
        searchInput.setBackground(null);
        searchInput.setSingleLine(true);
        searchInput.setCompoundDrawablesWithIntrinsicBounds(
                android.R.drawable.ic_menu_search, 0, 0, 0);
        searchInput.setCompoundDrawablePadding(dp(8));
        searchInput.addTextChangedListener(
                new TextWatcher() {
                    @Override
                    public void beforeTextChanged(
                            CharSequence s, int st,
                            int c, int a) {
                    }

                    @Override
                    public void onTextChanged(
                            CharSequence s, int st,
                            int b, int c) {
                    }

                    @Override
                    public void afterTextChanged(
                            Editable s) {
                        renderList();
                    }
                });
        search.addView(searchInput,
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        1f));
        listScreen.addView(search);

        ScrollView scroll = new ScrollView(this);
        LinearLayout.LayoutParams scrollLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        0, 1f);
        scroll.setLayoutParams(scrollLp);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(dp(16), 0, dp(16), dp(20));
        scroll.addView(listBox);
        listScreen.addView(scroll);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setBackgroundColor(BG);
        bar.setPadding(dp(16), dp(10), dp(16),
                dp(14) + navBarHeight());
        TextView addBtn = new TextView(this);
        addBtn.setText("＋ 教它认识一个人");
        addBtn.setTextSize(15.5f);
        addBtn.setTextColor(TEAL_D);
        addBtn.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        addBtn.setGravity(Gravity.CENTER);
        addBtn.setBackground(rounded(Color.WHITE, 18));
        addBtn.setElevation(dp(3));
        addBtn.setPadding(0, dp(15), 0, dp(15));
        addBtn.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openPersonSheet(null);
                    }
                });
        bar.addView(addBtn);
        listScreen.addView(bar);
    }

    private void renderList() {
        if (listBox == null) {
            return;
        }
        List<XinyuPeopleTodo.PersonRow> rows =
                XinyuPeopleTodo.rows(this);
        String q = searchInput == null ? ""
                : searchInput.getText().toString().trim();
        int total = 0;
        for (XinyuPeopleTodo.PersonRow r : rows) {
            total += r.total;
        }
        listMeta.setText("记着 " + rows.size() + " 个人 · "
                + total + " 条事");
        listBox.removeAllViews();
        List<XinyuPeopleTodo.PersonRow> shown =
                new ArrayList<>();
        for (XinyuPeopleTodo.PersonRow r : rows) {
            if (q.isEmpty()
                    || (r.searchText != null
                    && r.searchText.contains(q))) {
                shown.add(r);
            }
        }
        if (shown.isEmpty()) {
            TextView e = new TextView(this);
            e.setGravity(Gravity.CENTER);
            e.setTextSize(14);
            e.setTextColor(MUTED);
            e.setLineSpacing(dp(12), 1f);
            e.setPadding(0, dp(44), 0, dp(44));
            if (rows.isEmpty()) {
                e.setText("还没有按人记下的\n"
                        + "反复出现的人会慢慢记到这里，"
                        + "你也可以亲手教它认识一个");
            } else {
                e.setText("没找到跟「" + q + "」有关的人\n"
                        + "换个词试试，或者教它认识一个");
            }
            listBox.addView(e);
            return;
        }
        for (final XinyuPeopleTodo.PersonRow r : shown) {
            listBox.addView(personCard(r));
        }
    }

    private View personCard(
            final XinyuPeopleTodo.PersonRow r) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(rounded(Color.WHITE, 24));
        card.setElevation(dp(2));
        card.setPadding(dp(18), dp(16), dp(18), dp(16));
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        card.setLayoutParams(lp);
        card.addView(avatar(r.name, 52, 21));
        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        main.setPadding(dp(14), 0, dp(8), 0);
        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = new TextView(this);
        name.setText(r.name);
        name.setTextSize(17);
        name.setTextColor(INK);
        name.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        nameRow.addView(name);
        TextView rel = pill(relLabel(r.relation),
                TINT, TEAL_D);
        LinearLayout.LayoutParams relLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        relLp.leftMargin = dp(8);
        rel.setLayoutParams(relLp);
        nameRow.addView(rel);
        main.addView(nameRow);
        TextView last = new TextView(this);
        last.setText(r.lastText == null
                || r.lastText.isEmpty()
                ? "还没记过事" : r.lastText);
        last.setTextSize(13.5f);
        last.setTextColor(SUB);
        last.setMaxLines(2);
        last.setEllipsize(
                android.text.TextUtils.TruncateAt.END);
        last.setPadding(0, dp(3), 0, 0);
        main.addView(last);
        LinearLayout meta = new LinearLayout(this);
        meta.setOrientation(LinearLayout.HORIZONTAL);
        meta.setPadding(0, dp(6), 0, 0);
        if (r.lastTs > 0) {
            TextView recent = new TextView(this);
            recent.setText("最近 " + fmtDay(r.lastTs));
            recent.setTextSize(12);
            recent.setTextColor(MUTED);
            meta.addView(recent);
        }
        TextView count = new TextView(this);
        count.setText(r.total + " 条记录");
        count.setTextSize(12);
        count.setTextColor(MUTED);
        LinearLayout.LayoutParams clp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = dp(10);
        count.setLayoutParams(clp);
        meta.addView(count);
        if (r.openTodos > 0) {
            TextView todoN = new TextView(this);
            todoN.setText(r.openTodos + " 件待办");
            todoN.setTextSize(12);
            todoN.setTextColor(AMBER);
            todoN.setTypeface(Typeface.DEFAULT,
                    Typeface.BOLD);
            LinearLayout.LayoutParams tlp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            tlp.leftMargin = dp(10);
            todoN.setLayoutParams(tlp);
            meta.addView(todoN);
        }
        main.addView(meta);
        card.addView(main, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView chev = new TextView(this);
        chev.setText("›");
        chev.setTextSize(20);
        chev.setTextColor(Color.rgb(182, 194, 207));
        card.addView(chev);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openDetail(r.name);
            }
        });
        return card;
    }

    // ---------- 详情页 ----------

    private void buildDetailScreen() {
        detailScreen = new LinearLayout(this);
        detailScreen.setOrientation(LinearLayout.VERTICAL);
        detailScreen.setBackgroundColor(BG);
        detailScreen.setClickable(true);
        detailScreen.setElevation(dp(10));
        detailScreen.setVisibility(View.GONE);
        FrameLayout.LayoutParams lp =
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT);
        detailScreen.setLayoutParams(lp);
        detailScreen.setPadding(0, statusBarHeight()
                + dp(4), 0, 0);
        root.addView(detailScreen);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(14), 0, dp(14), 0);
        TextView back = new TextView(this);
        back.setText("‹");
        back.setTextSize(24);
        back.setTextColor(INK);
        back.setGravity(Gravity.CENTER);
        back.setPadding(0, 0, 0, dp(2));
        LinearLayout.LayoutParams blp =
                new LinearLayout.LayoutParams(
                        dp(44), dp(44));
        back.setLayoutParams(blp);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closeDetail();
            }
        });
        head.addView(back);
        TextView title = new TextView(this);
        title.setText("按人记事");
        title.setTextSize(16);
        title.setTextColor(INK);
        title.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        title.setPadding(dp(4), 0, 0, 0);
        head.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView edit = new TextView(this);
        edit.setText("改资料");
        edit.setTextSize(14);
        edit.setTextColor(TEAL_D);
        edit.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        edit.setGravity(Gravity.CENTER);
        edit.setBackground(rounded(Color.WHITE, 999));
        edit.setElevation(dp(2));
        edit.setPadding(dp(16), dp(10), dp(16), dp(10));
        edit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openPersonSheet(currentPerson);
            }
        });
        head.addView(edit);
        detailScreen.addView(head);

        detailScroll = new ScrollView(this);
        LinearLayout.LayoutParams scrollLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        0, 1f);
        detailScroll.setLayoutParams(scrollLp);
        detailBox = new LinearLayout(this);
        detailBox.setOrientation(LinearLayout.VERTICAL);
        detailBox.setPadding(dp(16), dp(8), dp(16),
                dp(20));
        detailScroll.addView(detailBox);
        detailScreen.addView(detailScroll);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setBackgroundColor(BG);
        bar.setPadding(dp(16), dp(10), dp(16),
                dp(14) + navBarHeight());
        TextView teachBtn = new TextView(this);
        teachBtn.setText("＋ 教它记一件事");
        teachBtn.setTextSize(16);
        teachBtn.setTextColor(Color.WHITE);
        teachBtn.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        teachBtn.setGravity(Gravity.CENTER);
        teachBtn.setBackground(rounded(TEAL, 18));
        teachBtn.setElevation(dp(3));
        teachBtn.setPadding(0, dp(15), 0, dp(15));
        teachBtn.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openEntrySheet(null);
                    }
                });
        bar.addView(teachBtn);
        detailScreen.addView(bar);
    }

    private void openDetail(final String name) {
        currentPerson = name;
        filter = "all";
        renderDetail();
        detailScroll.scrollTo(0, 0);
        final int w = root.getWidth();
        if (w <= 0) {
            root.post(new Runnable() {
                @Override
                public void run() {
                    openDetail(name);
                }
            });
            return;
        }
        detailScreen.setVisibility(View.VISIBLE);
        detailScreen.setTranslationX(w);
        detailOpen = true;
        PathInterpolator pi = new PathInterpolator(
                0.32f, 0.72f, 0.24f, 1f);
        ObjectAnimator dl = ObjectAnimator.ofFloat(
                detailScreen, "translationX", w, 0);
        dl.setDuration(340);
        dl.setInterpolator(pi);
        ObjectAnimator ll = ObjectAnimator.ofFloat(
                listScreen, "translationX", 0, -w * 0.26f);
        ll.setDuration(340);
        ll.setInterpolator(pi);
        dl.start();
        ll.start();
    }

    private void closeDetail() {
        if (!detailOpen) {
            return;
        }
        final int w = root.getWidth();
        PathInterpolator pi = new PathInterpolator(
                0.32f, 0.72f, 0.24f, 1f);
        ObjectAnimator dl = ObjectAnimator.ofFloat(
                detailScreen, "translationX",
                detailScreen.getTranslationX(), w);
        dl.setDuration(340);
        dl.setInterpolator(pi);
        ObjectAnimator ll = ObjectAnimator.ofFloat(
                listScreen, "translationX",
                listScreen.getTranslationX(), 0);
        ll.setDuration(340);
        ll.setInterpolator(pi);
        dl.addListener(new android.animation
                .AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(
                    android.animation.Animator a) {
                detailScreen.setVisibility(View.GONE);
                detailOpen = false;
                currentPerson = null;
                renderList();
            }
        });
        dl.start();
        ll.start();
    }

    private static final class Agg {
        String name;
        int count;
        long lastTs;
    }

    private List<Agg> aggregate(
            List<XinyuPeopleTodo.PersonEntry> entries,
            String kind) {
        Map<String, Agg> map = new LinkedHashMap<>();
        for (XinyuPeopleTodo.PersonEntry e : entries) {
            if (!kind.equals(e.kind)) {
                continue;
            }
            Agg a = map.get(e.text);
            if (a == null) {
                a = new Agg();
                a.name = e.text;
                a.lastTs = e.ts;
                map.put(e.text, a);
            }
            a.count++;
            if (e.ts > a.lastTs) {
                a.lastTs = e.ts;
            }
        }
        List<Agg> out = new ArrayList<>(map.values());
        java.util.Collections.sort(out,
                new java.util.Comparator<Agg>() {
                    @Override
                    public int compare(Agg x, Agg y) {
                        if (x.count != y.count) {
                            return y.count - x.count;
                        }
                        return Long.compare(
                                y.lastTs, x.lastTs);
                    }
                });
        return out;
    }

    private void renderDetail() {
        if (detailBox == null
                || currentPerson == null) {
            return;
        }
        List<XinyuPeopleTodo.PersonEntry> entries =
                XinyuPeopleTodo.timeline(this,
                        currentPerson);
        String rel = "";
        for (XinyuPeopleTodo.PersonRow r :
                XinyuPeopleTodo.rows(this)) {
            if (currentPerson.equals(r.name)) {
                rel = r.relation;
                break;
            }
        }
        int notes = 0;
        int openTodos = 0;
        for (XinyuPeopleTodo.PersonEntry e : entries) {
            if ("note".equals(e.kind)) {
                notes++;
            }
            if ("todo".equals(e.kind) && !e.done) {
                openTodos++;
            }
        }
        List<Agg> places = aggregate(entries, "place");
        List<Agg> shops = aggregate(entries, "shop");
        XinyuPeopleTodo.PersonEntry last =
                entries.isEmpty() ? null : entries.get(0);

        detailBox.removeAllViews();

        // Hero
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setBackground(rounded(Color.WHITE, 26));
        hero.setElevation(dp(2));
        hero.setPadding(dp(20), dp(20), dp(20), dp(20));
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(avatar(currentPerson, 64, 27));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), 0, 0, 0);
        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = new TextView(this);
        name.setText(currentPerson);
        name.setTextSize(23);
        name.setTextColor(INK);
        name.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        nameRow.addView(name);
        TextView relChip = pill(relLabel(rel),
                TINT, TEAL_D);
        LinearLayout.LayoutParams relLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        relLp.leftMargin = dp(9);
        relChip.setLayoutParams(relLp);
        nameRow.addView(relChip);
        col.addView(nameRow);
        TextView sub = new TextView(this);
        sub.setText(last == null
                ? "还没记过事，教它第一条吧"
                : "最近一次是" + fmtTime(last.ts) + "记的");
        sub.setTextSize(13);
        sub.setTextColor(SUB2);
        sub.setPadding(0, dp(4), 0, 0);
        col.addView(sub);
        top.addView(col, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        hero.addView(top);
        LinearLayout stats = new LinearLayout(this);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams statsLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        statsLp.topMargin = 0;
        stats.setLayoutParams(statsLp);
        stats.setPadding(0, dp(16), 0, 0);
        View line = new View(this);
        line.setBackgroundColor(HAIR);
        LinearLayout.LayoutParams lineLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Math.max(1, dp(1) / 2));
        lineLp.topMargin = dp(18);
        line.setLayoutParams(lineLp);
        hero.addView(line);
        String[] statLabels = {"记的事", "待办未办",
                "常去的地方", "常点店"};
        int[] statNums = {notes, openTodos,
                places.size(), shops.size()};
        for (int i = 0; i < 4; i++) {
            LinearLayout stat = new LinearLayout(this);
            stat.setOrientation(LinearLayout.VERTICAL);
            stat.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView n = new TextView(this);
            n.setText(String.valueOf(statNums[i]));
            n.setTextSize(20);
            n.setTextColor(i == 1 && statNums[i] > 0
                    ? AMBER : INK);
            n.setTypeface(Typeface.DEFAULT,
                    Typeface.BOLD);
            n.setGravity(Gravity.CENTER);
            stat.addView(n);
            TextView l = new TextView(this);
            l.setText(statLabels[i]);
            l.setTextSize(11.5f);
            l.setTextColor(MUTED);
            l.setGravity(Gravity.CENTER);
            l.setPadding(0, dp(2), 0, 0);
            stat.addView(l);
            stats.addView(stat,
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            1f));
        }
        hero.addView(stats);
        detailBox.addView(hero);

        // 待办
        detailBox.addView(sectionHead("待办",
                openTodos > 0 ? "还有 " + openTodos
                        + " 件没办" : "都办完了"));
        LinearLayout todoCard = new LinearLayout(this);
        todoCard.setOrientation(LinearLayout.VERTICAL);
        todoCard.setBackground(rounded(Color.WHITE, 24));
        todoCard.setElevation(dp(2));
        todoCard.setPadding(dp(18), dp(6), dp(18), dp(6));
        List<XinyuPeopleTodo.PersonEntry> todos =
                new ArrayList<>();
        List<XinyuPeopleTodo.PersonEntry> doneTodos =
                new ArrayList<>();
        for (XinyuPeopleTodo.PersonEntry e : entries) {
            if (!"todo".equals(e.kind)) {
                continue;
            }
            if (e.done) {
                doneTodos.add(e);
            } else {
                todos.add(e);
            }
        }
        if (todos.isEmpty() && doneTodos.isEmpty()) {
            TextView e = new TextView(this);
            e.setText("跟" + currentPerson
                    + "之间还没有待办，教它记一件就会出现在这里。");
            e.setTextSize(13.5f);
            e.setTextColor(MUTED);
            e.setLineSpacing(dp(6), 1f);
            e.setPadding(0, dp(10), 0, dp(10));
            todoCard.addView(e);
        } else {
            List<XinyuPeopleTodo.PersonEntry> ordered =
                    new ArrayList<>(todos);
            ordered.addAll(doneTodos);
            for (int i = 0; i < ordered.size(); i++) {
                if (i > 0) {
                    todoCard.addView(hairline());
                }
                todoCard.addView(todoRow(ordered.get(i)));
            }
        }
        detailBox.addView(todoCard);

        // 常去的地方
        detailBox.addView(sectionHead("常去的地方",
                "去得多的排前面"));
        if (places.isEmpty()) {
            detailBox.addView(emptyCard("还没记下"
                    + currentPerson + "常去哪。"));
        } else {
            detailBox.addView(chipCloud(places, false));
        }

        // 常点店
        detailBox.addView(sectionHead("常点店",
                "点得多的排前面"));
        if (shops.isEmpty()) {
            detailBox.addView(emptyCard("还没记下"
                    + currentPerson + "常点哪家。"));
        } else {
            detailBox.addView(chipCloud(shops, true));
        }

        // 时间线
        detailBox.addView(sectionHead("时间线",
                "按时间倒序 · 最近的在最上面"));
        detailBox.addView(filterRow());
        List<XinyuPeopleTodo.PersonEntry> shown =
                new ArrayList<>();
        for (XinyuPeopleTodo.PersonEntry e : entries) {
            if ("all".equals(filter)
                    || filter.equals(e.kind)) {
                shown.add(e);
            }
        }
        if (shown.isEmpty()) {
            detailBox.addView(emptyCard(
                    "这一类还没有记录。"));
        } else {
            detailBox.addView(timelineList(shown));
        }
    }

    private View sectionHead(String title,
            String hint) {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(4), 0, dp(4), 0);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(22);
        lp.bottomMargin = dp(10);
        head.setLayoutParams(lp);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(16.5f);
        t.setTextColor(INK);
        t.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        head.addView(t);
        TextView h = new TextView(this);
        h.setText(hint);
        h.setTextSize(12);
        h.setTextColor(MUTED);
        LinearLayout.LayoutParams hlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.leftMargin = dp(8);
        h.setLayoutParams(hlp);
        head.addView(h);
        return head;
    }

    private View emptyCard(String text) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(rounded(Color.WHITE, 24));
        c.setElevation(dp(2));
        c.setPadding(dp(18), dp(16), dp(18), dp(16));
        TextView e = new TextView(this);
        e.setText(text);
        e.setTextSize(13.5f);
        e.setTextColor(MUTED);
        e.setLineSpacing(dp(6), 1f);
        c.addView(e);
        return c;
    }

    private View todoRow(
            final XinyuPeopleTodo.PersonEntry e) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(13), 0, dp(13));
        TextView dot = new TextView(this);
        dot.setText(e.done ? "✓" : "");
        dot.setTextSize(13);
        dot.setTextColor(Color.WHITE);
        dot.setGravity(Gravity.CENTER);
        GradientDrawable dbg = new GradientDrawable();
        dbg.setShape(GradientDrawable.OVAL);
        if (e.done) {
            dbg.setColor(TEAL);
        } else {
            dbg.setColor(Color.WHITE);
            dbg.setStroke(dp(2), Color.rgb(240, 179, 94));
        }
        dot.setBackground(dbg);
        LinearLayout.LayoutParams dlp =
                new LinearLayout.LayoutParams(
                        dp(22), dp(22));
        dot.setLayoutParams(dlp);
        row.addView(dot);
        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        main.setPadding(dp(12), 0, dp(12), 0);
        TextView text = new TextView(this);
        text.setText(e.text);
        text.setTextSize(15);
        text.setTextColor(e.done ? MUTED : INK);
        if (e.done) {
            text.setPaintFlags(text.getPaintFlags()
                    | Paint.STRIKE_THRU_TEXT_FLAG);
        }
        main.addView(text);
        TextView time = new TextView(this);
        time.setText(fmtTime(e.ts) + "记的");
        time.setTextSize(12);
        time.setTextColor(MUTED);
        time.setPadding(0, dp(2), 0, 0);
        main.addView(time);
        row.addView(main, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView act = new TextView(this);
        act.setText(e.done ? "恢复" : "标完成");
        act.setTextSize(13);
        act.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        act.setGravity(Gravity.CENTER);
        act.setMinHeight(dp(40));
        act.setPadding(dp(14), dp(10), dp(14), dp(10));
        act.setBackground(rounded(
                e.done ? GRAY_BG : AMBER_BG, 999));
        act.setTextColor(e.done ? SUB : AMBER_D);
        act.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                XinyuPeopleTodo.toggleTodo(
                        XinyuPeopleActivity.this,
                        e.todoId);
                renderDetail();
                toast("已更新待办");
            }
        });
        row.addView(act);
        return row;
    }

    private View chipCloud(List<Agg> aggs,
            boolean shop) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        DisplayMetrics dm = getResources()
                .getDisplayMetrics();
        int maxW = dm.widthPixels - dp(32);
        Paint p = new Paint();
        p.setTextSize(14 * dm.scaledDensity);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        Paint pc = new Paint();
        pc.setTextSize(11.5f * dm.scaledDensity);
        pc.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout row = null;
        int used = 0;
        for (Agg a : aggs) {
            String cnt = a.count + " 次";
            int w = (int) (p.measureText(a.name)
                    + pc.measureText(cnt)
                    + dp(15) * 2 + dp(7) + dp(14)
                    + dp(9));
            if (row == null || used + w > maxW) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams lp =
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams
                                        .MATCH_PARENT,
                                ViewGroup.LayoutParams
                                        .WRAP_CONTENT);
                if (col.getChildCount() > 0) {
                    lp.topMargin = dp(9);
                }
                row.setLayoutParams(lp);
                col.addView(row);
                used = 0;
            }
            LinearLayout chip = new LinearLayout(this);
            chip.setOrientation(LinearLayout.HORIZONTAL);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setBackground(rounded(Color.WHITE, 999));
            chip.setElevation(dp(2));
            chip.setPadding(dp(15), dp(10), dp(15),
                    dp(10));
            chip.setMinimumHeight(dp(40));
            TextView name = new TextView(this);
            name.setText(a.name);
            name.setTextSize(14);
            name.setTextColor(INK);
            name.setTypeface(Typeface.DEFAULT,
                    Typeface.BOLD);
            chip.addView(name);
            TextView c = pill(cnt,
                    shop ? AMBER_BG : TINT,
                    shop ? AMBER_D : TEAL_D);
            LinearLayout.LayoutParams clp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.leftMargin = dp(7);
            c.setLayoutParams(clp);
            chip.addView(c);
            LinearLayout.LayoutParams chipLp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            if (used > 0) {
                chipLp.leftMargin = dp(9);
            }
            chip.setLayoutParams(chipLp);
            row.addView(chip);
            used += w + (used > 0 ? dp(9) : 0);
        }
        return col;
    }

    private View filterRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(2), 0, dp(2), 0);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        row.setLayoutParams(lp);
        String[][] defs = {{"all", "全部"},
                {"note", "事"}, {"todo", "待办"},
                {"place", "常去"}, {"shop", "常点店"}};
        for (int i = 0; i < defs.length; i++) {
            final String key = defs[i][0];
            TextView chip = new TextView(this);
            chip.setText(defs[i][1]);
            chip.setTextSize(13.5f);
            chip.setTypeface(Typeface.DEFAULT,
                    Typeface.BOLD);
            chip.setGravity(Gravity.CENTER);
            chip.setMinHeight(dp(38));
            chip.setPadding(dp(15), dp(8), dp(15), dp(8));
            boolean sel = key.equals(filter);
            chip.setBackground(rounded(
                    sel ? INK : Color.WHITE, 999));
            chip.setTextColor(sel ? Color.WHITE : SUB);
            chip.setElevation(dp(1));
            LinearLayout.LayoutParams clp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) {
                clp.leftMargin = dp(8);
            }
            chip.setLayoutParams(clp);
            chip.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            filter = key;
                            renderDetail();
                        }
                    });
            row.addView(chip);
        }
        return row;
    }

    private View timelineList(
            List<XinyuPeopleTodo.PersonEntry> shown) {
        RelativeLayoutWithLine holder =
                new RelativeLayoutWithLine();
        holder.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < shown.size(); i++) {
            holder.addView(timelineItem(shown.get(i)));
        }
        return holder;
    }

    /** 时间线竖线 + 圆点：竖线画在容器背景层（x=5dp），
     * 每条卡片左留 20dp，圆点 8dp 放在 x=1dp 处、
     * 圆心正好落在竖线上。 */
    private final class RelativeLayoutWithLine
            extends LinearLayout {
        RelativeLayoutWithLine() {
            super(XinyuPeopleActivity.this);
        }

        @Override
        protected void dispatchDraw(
                android.graphics.Canvas canvas) {
            Paint line = new Paint();
            line.setColor(Color.rgb(215, 226, 238));
            line.setStrokeWidth(dp(2));
            float x = dp(5);
            canvas.drawLine(x, dp(12), x,
                    getHeight() - dp(12), line);
            super.dispatchDraw(canvas);
        }
    }

    private View timelineItem(
            final XinyuPeopleTodo.PersonEntry e) {
        android.widget.RelativeLayout item =
                new android.widget.RelativeLayout(this);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        item.setLayoutParams(lp);
        TextView dot = new TextView(this);
        GradientDrawable dbg = new GradientDrawable();
        dbg.setShape(GradientDrawable.OVAL);
        dbg.setColor(Color.WHITE);
        dbg.setStroke(Math.max(1, dp(2)), TEAL);
        dot.setBackground(dbg);
        android.widget.RelativeLayout.LayoutParams dotLp =
                new android.widget.RelativeLayout
                        .LayoutParams(dp(8), dp(8));
        dotLp.leftMargin = dp(1);
        dotLp.topMargin = dp(16);
        dot.setLayoutParams(dotLp);
        item.addView(dot);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(rounded(Color.WHITE, 20));
        card.setElevation(dp(2));
        card.setPadding(dp(16), dp(14), dp(16), dp(8));
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(tagPill(e.kind));
        TextView time = new TextView(this);
        time.setText(fmtTime(e.ts));
        time.setTextSize(12);
        time.setTextColor(MUTED);
        LinearLayout.LayoutParams tlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = dp(8);
        time.setLayoutParams(tlp);
        top.addView(time);
        TextView src = new TextView(this);
        src.setText(e.taught ? "你教的" : "心语记的");
        src.setTextSize(11.5f);
        src.setTextColor(FAINT);
        top.addView(src, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        src.setGravity(Gravity.RIGHT);
        card.addView(top);
        TextView text = new TextView(this);
        if ("todo".equals(e.kind) && e.done) {
            SpannableStringBuilder sb =
                    new SpannableStringBuilder();
            sb.append(e.text);
            sb.setSpan(new StrikethroughSpan(), 0,
                    e.text.length(), 0);
            int start = sb.length();
            sb.append(" 已办");
            sb.setSpan(new ForegroundColorSpan(TEAL_D),
                    start, sb.length(), 0);
            text.setText(sb);
            text.setTextColor(MUTED);
        } else {
            text.setText(e.text);
            text.setTextColor(INK);
        }
        text.setTextSize(15);
        text.setLineSpacing(dp(4), 1f);
        text.setPadding(0, dp(7), 0, 0);
        card.addView(text);
        LinearLayout acts = new LinearLayout(this);
        acts.setOrientation(LinearLayout.HORIZONTAL);
        acts.setPadding(0, dp(4), 0, 0);
        View line = new View(this);
        line.setBackgroundColor(Color.rgb(242, 246, 250));
        LinearLayout.LayoutParams lineLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Math.max(1, dp(1) / 2));
        line.setLayoutParams(lineLp);
        card.addView(line);
        TextView edit = new TextView(this);
        edit.setText("改");
        edit.setTextSize(13);
        edit.setTextColor(SUB);
        edit.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        edit.setGravity(Gravity.CENTER_VERTICAL);
        edit.setMinHeight(dp(40));
        edit.setPadding(dp(12), 0, dp(12), 0);
        edit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openEntrySheet(e.id);
            }
        });
        acts.addView(edit);
        TextView del = new TextView(this);
        del.setText("删");
        del.setTextSize(13);
        del.setTextColor(ROSE);
        del.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        del.setGravity(Gravity.CENTER_VERTICAL);
        del.setMinHeight(dp(40));
        del.setPadding(dp(12), 0, dp(12), 0);
        del.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                askDeleteEntry(e);
            }
        });
        acts.addView(del);
        card.addView(acts);
        android.widget.RelativeLayout.LayoutParams cardLp =
                new android.widget.RelativeLayout
                        .LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.leftMargin = dp(20);
        item.addView(card, cardLp);
        return item;
    }

    private TextView tagPill(String kind) {
        if ("todo".equals(kind)) {
            return pill("待办", AMBER_BG, AMBER_D);
        }
        if ("place".equals(kind)) {
            return pill("常去", TINT, TEAL_D);
        }
        if ("shop".equals(kind)) {
            return pill("常点店", PINK_BG, PINK);
        }
        return pill("事", BLUE_BG, BLUE);
    }

    // ---------- 教它记一件事（底部表单） ----------

    private static final String[] ENTRY_TYPES = {
            "note", "todo", "place", "shop"};
    private static final String[] ENTRY_TYPE_LABELS = {
            "事", "待办", "常去", "常点店"};
    private static final String[] ENTRY_FIELD_LABELS = {
            "记什么事", "要办什么", "常去的地方", "常点的店"};
    private static final String[] ENTRY_PLACEHOLDERS = {
            "比如：他说下个月要搬家，搬到观音桥附近",
            "比如：周六陪他去看房",
            "比如：观音桥步行街",
            "比如：楼下小面馆"};

    private void buildEntrySheet() {
        FrameLayout sheetWrap = new FrameLayout(this);
        sheetWrap.setVisibility(View.GONE);
        FrameLayout.LayoutParams swlp =
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT);
        sheetWrap.setLayoutParams(swlp);
        sheetWrap.setClickable(true);
        sheetWrap.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        hideSheet(entryOverlay);
                    }
                });
        root.addView(sheetWrap);
        entryOverlay = sheetWrap;
        entryOverlay.setBackgroundColor(
                Color.argb(107, 18, 28, 40));

        entrySheet = new LinearLayout(this);
        ((LinearLayout) entrySheet).setOrientation(
                LinearLayout.VERTICAL);
        entrySheet.setClickable(true);
        entrySheet.setBackground(
                roundedTop(Color.WHITE, 28));
        entrySheet.setPadding(dp(20), dp(12), dp(20),
                dp(20) + navBarHeight());
        FrameLayout.LayoutParams slp =
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.gravity = Gravity.BOTTOM;
        entrySheet.setLayoutParams(slp);
        sheetWrap.addView(entrySheet);

        View grab = new View(this);
        grab.setBackground(rounded(
                Color.rgb(219, 228, 238), 3));
        LinearLayout.LayoutParams glp =
                new LinearLayout.LayoutParams(
                        dp(42), dp(5));
        glp.gravity = Gravity.CENTER_HORIZONTAL;
        glp.bottomMargin = dp(14);
        grab.setLayoutParams(glp);
        ((LinearLayout) entrySheet).addView(grab);

        entrySheetTitle = new TextView(this);
        entrySheetTitle.setTextSize(18);
        entrySheetTitle.setTextColor(INK);
        entrySheetTitle.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        ((LinearLayout) entrySheet)
                .addView(entrySheetTitle);
        entrySheetSub = new TextView(this);
        entrySheetSub.setTextSize(13);
        entrySheetSub.setTextColor(SUB2);
        entrySheetSub.setLineSpacing(dp(4), 1f);
        entrySheetSub.setPadding(0, dp(4), 0, dp(16));
        ((LinearLayout) entrySheet).addView(entrySheetSub);

        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams segLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        segLp.bottomMargin = dp(14);
        seg.setLayoutParams(segLp);
        for (int i = 0; i < ENTRY_TYPES.length; i++) {
            final String type = ENTRY_TYPES[i];
            TextView b = new TextView(this);
            b.setText(ENTRY_TYPE_LABELS[i]);
            b.setTextSize(14);
            b.setTypeface(Typeface.DEFAULT,
                    Typeface.BOLD);
            b.setGravity(Gravity.CENTER);
            b.setMinHeight(dp(44));
            b.setBackground(rounded(GRAY_BG, 14));
            b.setTextColor(SUB);
            LinearLayout.LayoutParams blp =
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            1f);
            if (i > 0) {
                blp.leftMargin = dp(8);
            }
            b.setLayoutParams(blp);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    setEntryType(type);
                }
            });
            typeSegBtns.add(b);
            seg.addView(b);
        }
        ((LinearLayout) entrySheet).addView(seg);

        entryFieldLabel = new TextView(this);
        entryFieldLabel.setTextSize(13);
        entryFieldLabel.setTextColor(
                Color.rgb(67, 83, 106));
        entryFieldLabel.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        LinearLayout.LayoutParams flLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        flLp.bottomMargin = dp(7);
        entryFieldLabel.setLayoutParams(flLp);
        ((LinearLayout) entrySheet)
                .addView(entryFieldLabel);

        entryText = new EditText(this);
        entryText.setTextSize(15);
        entryText.setTextColor(INK);
        entryText.setHintTextColor(MUTED);
        entryText.setBackground(rounded(
                Color.rgb(251, 253, 255), 16));
        entryText.setPadding(dp(15), dp(13), dp(15),
                dp(13));
        entryText.setMinLines(3);
        entryText.setMaxLines(5);
        entryText.setInputType(
                android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType
                        .TYPE_TEXT_FLAG_MULTI_LINE);
        entryText.addTextChangedListener(
                new TextWatcher() {
                    @Override
                    public void beforeTextChanged(
                            CharSequence s, int st,
                            int c, int a) {
                    }

                    @Override
                    public void onTextChanged(
                            CharSequence s, int st,
                            int b, int c) {
                    }

                    @Override
                    public void afterTextChanged(
                            Editable s) {
                        syncEntrySave();
                    }
                });
        ((LinearLayout) entrySheet).addView(entryText);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams btnsLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        btnsLp.topMargin = dp(18);
        btns.setLayoutParams(btnsLp);
        TextView cancel = new TextView(this);
        cancel.setText("取消");
        cancel.setTextSize(15);
        cancel.setTextColor(SUB);
        cancel.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(rounded(GRAY_BG, 16));
        cancel.setPadding(0, dp(15), 0, dp(15));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hideSheet(entryOverlay);
            }
        });
        btns.addView(cancel, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        entrySave = new TextView(this);
        entrySave.setText("记下");
        entrySave.setTextSize(15);
        entrySave.setTextColor(Color.WHITE);
        entrySave.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        entrySave.setGravity(Gravity.CENTER);
        entrySave.setBackground(rounded(TEAL, 16));
        entrySave.setPadding(0, dp(15), 0, dp(15));
        entrySave.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        saveEntrySheet();
                    }
                });
        LinearLayout.LayoutParams saveLp =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        2f);
        saveLp.leftMargin = dp(10);
        btns.addView(entrySave, saveLp);
        ((LinearLayout) entrySheet).addView(btns);
    }

    private void setEntryType(String type) {
        entryType = type;
        for (int i = 0; i < ENTRY_TYPES.length; i++) {
            boolean on = ENTRY_TYPES[i].equals(type);
            typeSegBtns.get(i).setBackground(rounded(
                    on ? TEAL : GRAY_BG, 14));
            typeSegBtns.get(i).setTextColor(
                    on ? Color.WHITE : SUB);
            if (on) {
                entryFieldLabel.setText(
                        ENTRY_FIELD_LABELS[i]);
                entryText.setHint(ENTRY_PLACEHOLDERS[i]);
            }
        }
        syncEntrySave();
    }

    private void syncEntrySave() {
        boolean ok = entryText.getText().toString()
                .trim().length() > 0;
        entrySave.setBackground(rounded(
                ok ? TEAL : TEAL_DIS, 16));
        entrySave.setClickable(ok);
    }

    private XinyuPeopleTodo.PersonEntry findEntry(
            String id) {
        if (id == null || currentPerson == null) {
            return null;
        }
        for (XinyuPeopleTodo.PersonEntry e :
                XinyuPeopleTodo.timeline(this,
                        currentPerson)) {
            if (id.equals(e.id)) {
                return e;
            }
        }
        return null;
    }

    private void openEntrySheet(String editId) {
        if (currentPerson == null) {
            return;
        }
        editingEntryId = editId;
        XinyuPeopleTodo.PersonEntry en =
                findEntry(editId);
        entrySheetTitle.setText(en != null
                ? "改这一条" : "教它记一件事");
        entrySheetSub.setText(en != null
                ? "改完就按新的记，旧的不会留。"
                : "记到「" + currentPerson
                        + "」这一页，标成你教的。");
        entrySave.setText(en != null ? "保存修改" : "记下");
        entryText.setText(en != null ? en.text : "");
        entryText.setSelection(
                entryText.getText().length());
        setEntryType(en != null ? en.kind : "note");
        showSheet(entryOverlay);
        entryText.postDelayed(new Runnable() {
            @Override
            public void run() {
                try {
                    entryText.requestFocus();
                    InputMethodManager imm =
                            (InputMethodManager)
                                    getSystemService(
                                            INPUT_METHOD_SERVICE);
                    if (imm != null) {
                        imm.showSoftInput(entryText, 0);
                    }
                } catch (Throwable ignored) {
                }
            }
        }, 340);
    }

    private void saveEntrySheet() {
        String text = entryText.getText().toString()
                .trim();
        if (text.isEmpty() || currentPerson == null) {
            return;
        }
        if (editingEntryId == null) {
            XinyuPeopleTodo.PersonEntry pe =
                    XinyuPeopleTodo.addTaughtEntry(this,
                            currentPerson, entryType, text);
            if (pe == null) {
                toast("没记下：验证码、票证这类不进记忆本");
                return;
            }
            filter = "all";
            hideSheet(entryOverlay);
            renderDetail();
            toast("记下了，进「" + currentPerson
                    + "」的时间线最上面了");
            return;
        }
        XinyuPeopleTodo.PersonEntry en =
                findEntry(editingEntryId);
        if (en == null) {
            hideSheet(entryOverlay);
            return;
        }
        if (en.id.startsWith("taught:")) {
            XinyuPeopleTodo.updateTaughtEntry(this,
                    en.id.substring(7), entryType, text);
        } else if (en.id.startsWith("todo:")) {
            if ("todo".equals(entryType)) {
                XinyuPeopleTodo.setTodoTitle(this,
                        en.todoId, text);
            } else {
                XinyuPeopleTodo.todoToTaught(this,
                        en.todoId, entryType, text);
            }
        } else if (en.id.startsWith("mem:")) {
            if (text.contains(currentPerson)) {
                XinyuPeopleTodo.editMemEntry(this,
                        currentPerson, en.group,
                        en.rawText, text, entryType);
            } else {
                // 改完正文里没了人名，留在记忆本里会
                // 掉出这一页：转成亲手教的条目保住。
                XinyuPeopleTodo.deleteMemEntry(this,
                        en.group, en.rawText);
                XinyuPeopleTodo.addTaughtEntry(this,
                        currentPerson, entryType, text);
            }
        }
        hideSheet(entryOverlay);
        renderDetail();
        toast("改好了");
    }

    // ---------- 教它认识一个人 / 改资料（底部表单） ----------

    private void buildPersonSheet() {
        FrameLayout sheetWrap = new FrameLayout(this);
        sheetWrap.setVisibility(View.GONE);
        FrameLayout.LayoutParams swlp =
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT);
        sheetWrap.setLayoutParams(swlp);
        sheetWrap.setClickable(true);
        sheetWrap.setBackgroundColor(
                Color.argb(107, 18, 28, 40));
        sheetWrap.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        hideSheet(personOverlay);
                    }
                });
        root.addView(sheetWrap);
        personOverlay = sheetWrap;

        personSheet = new LinearLayout(this);
        ((LinearLayout) personSheet).setOrientation(
                LinearLayout.VERTICAL);
        personSheet.setClickable(true);
        personSheet.setBackground(
                roundedTop(Color.WHITE, 28));
        personSheet.setPadding(dp(20), dp(12), dp(20),
                dp(20) + navBarHeight());
        FrameLayout.LayoutParams slp =
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.gravity = Gravity.BOTTOM;
        personSheet.setLayoutParams(slp);
        sheetWrap.addView(personSheet);

        View grab = new View(this);
        grab.setBackground(rounded(
                Color.rgb(219, 228, 238), 3));
        LinearLayout.LayoutParams glp =
                new LinearLayout.LayoutParams(
                        dp(42), dp(5));
        glp.gravity = Gravity.CENTER_HORIZONTAL;
        glp.bottomMargin = dp(14);
        grab.setLayoutParams(glp);
        ((LinearLayout) personSheet).addView(grab);

        personSheetTitle = new TextView(this);
        personSheetTitle.setTextSize(18);
        personSheetTitle.setTextColor(INK);
        personSheetTitle.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        ((LinearLayout) personSheet)
                .addView(personSheetTitle);
        personSheetSub = new TextView(this);
        personSheetSub.setTextSize(13);
        personSheetSub.setTextColor(SUB2);
        personSheetSub.setLineSpacing(dp(4), 1f);
        personSheetSub.setPadding(0, dp(4), 0, dp(16));
        ((LinearLayout) personSheet)
                .addView(personSheetSub);

        personNameInput = personField("名字",
                "比如：小宇");
        personRelInput = personField("关系",
                "比如：朋友 / 家人 / 同事");

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams btnsLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        btnsLp.topMargin = dp(18);
        btns.setLayoutParams(btnsLp);
        TextView cancel = new TextView(this);
        cancel.setText("取消");
        cancel.setTextSize(15);
        cancel.setTextColor(SUB);
        cancel.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(rounded(GRAY_BG, 16));
        cancel.setPadding(0, dp(15), 0, dp(15));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hideSheet(personOverlay);
            }
        });
        btns.addView(cancel, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        personSave = new TextView(this);
        personSave.setText("记下");
        personSave.setTextSize(15);
        personSave.setTextColor(Color.WHITE);
        personSave.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        personSave.setGravity(Gravity.CENTER);
        personSave.setBackground(rounded(TEAL, 16));
        personSave.setPadding(0, dp(15), 0, dp(15));
        personSave.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        savePersonSheet();
                    }
                });
        LinearLayout.LayoutParams saveLp =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        2f);
        saveLp.leftMargin = dp(10);
        btns.addView(personSave, saveLp);
        ((LinearLayout) personSheet).addView(btns);

        personDeleteLink = new TextView(this);
        personDeleteLink.setText(
                "删掉这个人（连同他这一页的记录）");
        personDeleteLink.setTextSize(14);
        personDeleteLink.setTextColor(ROSE);
        personDeleteLink.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        personDeleteLink.setGravity(Gravity.CENTER);
        personDeleteLink.setMinHeight(dp(44));
        personDeleteLink.setPadding(0, dp(8), 0, 0);
        personDeleteLink.setVisibility(View.GONE);
        personDeleteLink.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        hideSheet(personOverlay);
                        askDeletePerson();
                    }
                });
        ((LinearLayout) personSheet)
                .addView(personDeleteLink);
    }

    private EditText personField(String label,
            String hint) {
        TextView l = new TextView(this);
        l.setText(label);
        l.setTextSize(13);
        l.setTextColor(Color.rgb(67, 83, 106));
        l.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams llp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.topMargin = dp(12);
        llp.bottomMargin = dp(7);
        l.setLayoutParams(llp);
        ((LinearLayout) personSheet).addView(l);
        EditText input = new EditText(this);
        input.setHint(hint);
        input.setHintTextColor(MUTED);
        input.setTextSize(15);
        input.setTextColor(INK);
        input.setBackground(rounded(
                Color.rgb(251, 253, 255), 16));
        input.setPadding(dp(15), dp(13), dp(15), dp(13));
        input.setSingleLine(true);
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(
                    CharSequence s, int st, int c, int a) {
            }

            @Override
            public void onTextChanged(CharSequence s,
                    int st, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                syncPersonSave();
            }
        });
        ((LinearLayout) personSheet).addView(input);
        return input;
    }

    private void syncPersonSave() {
        boolean ok = personNameInput.getText()
                .toString().trim().length() > 0;
        personSave.setBackground(rounded(
                ok ? TEAL : TEAL_DIS, 16));
        personSave.setClickable(ok);
    }

    private void openPersonSheet(String editName) {
        editingPersonName = editName;
        String rel = "";
        if (editName != null) {
            for (XinyuPeopleTodo.PersonRow r :
                    XinyuPeopleTodo.rows(this)) {
                if (editName.equals(r.name)) {
                    rel = r.relation;
                    break;
                }
            }
        }
        personSheetTitle.setText(editName != null
                ? "改资料" : "教它认识一个人");
        personSheetSub.setText(editName != null
                ? "改名字或关系，他这一页的记录都还在。"
                : "记下名字和关系，以后跟他有关的事都会归到他这一页。");
        personNameInput.setText(editName != null
                ? editName : "");
        personRelInput.setText(editName != null ? rel : "");
        personSave.setText(editName != null
                ? "保存修改" : "记下");
        personDeleteLink.setVisibility(editName != null
                ? View.VISIBLE : View.GONE);
        syncPersonSave();
        showSheet(personOverlay);
        personNameInput.postDelayed(new Runnable() {
            @Override
            public void run() {
                try {
                    personNameInput.requestFocus();
                    InputMethodManager imm =
                            (InputMethodManager)
                                    getSystemService(
                                            INPUT_METHOD_SERVICE);
                    if (imm != null) {
                        imm.showSoftInput(
                                personNameInput, 0);
                    }
                } catch (Throwable ignored) {
                }
            }
        }, 340);
    }

    private void savePersonSheet() {
        String name = personNameInput.getText()
                .toString().trim();
        String rel = personRelInput.getText()
                .toString().trim();
        if (name.isEmpty()) {
            return;
        }
        if (rel.isEmpty()) {
            rel = "认识的人";
        }
        if (editingPersonName == null) {
            for (XinyuPeopleTodo.PersonRow r :
                    XinyuPeopleTodo.rows(this)) {
                if (name.equals(r.name)) {
                    hideSheet(personOverlay);
                    openDetail(name);
                    toast("「" + name + "」已经记着了");
                    return;
                }
            }
            XinyuPeopleTodo.teachPerson(this, name, rel);
            boolean exists = false;
            for (XinyuPeopleTodo.PersonRow r :
                    XinyuPeopleTodo.rows(this)) {
                if (name.equals(r.name)) {
                    exists = true;
                    break;
                }
            }
            if (!exists) {
                toast("这个名字记不进去，换一个吧");
                return;
            }
            hideSheet(personOverlay);
            renderList();
            openDetail(name);
            toast("记住了「" + name + "」，教它第一条吧");
            return;
        }
        if (!name.equals(editingPersonName)) {
            for (XinyuPeopleTodo.PersonRow r :
                    XinyuPeopleTodo.rows(this)) {
                if (name.equals(r.name)) {
                    toast("已经有「" + name
                            + "」了，换个名字吧");
                    return;
                }
            }
        }
        XinyuPeopleTodo.renamePerson(this,
                editingPersonName, name, rel);
        hideSheet(personOverlay);
        currentPerson = name;
        renderDetail();
        toast("资料改好了");
    }

    // ---------- 底部表单 / 确认框的显隐 ----------

    private void showSheet(View overlay) {
        overlay.setVisibility(View.VISIBLE);
        overlay.setAlpha(0f);
        overlay.animate().alpha(1f).setDuration(240)
                .start();
        View sheet = overlay instanceof FrameLayout
                ? ((FrameLayout) overlay).getChildAt(0)
                : null;
        if (sheet != null) {
            sheet.setTranslationY(dp(60));
            sheet.setAlpha(0.4f);
            sheet.animate().translationY(0).alpha(1f)
                    .setDuration(320)
                    .setInterpolator(new PathInterpolator(
                            0.32f, 0.72f, 0.24f, 1f))
                    .start();
        }
    }

    private void hideSheet(final View overlay) {
        hideKeyboard();
        overlay.animate().alpha(0f).setDuration(200)
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        overlay.setVisibility(View.GONE);
                        overlay.setAlpha(1f);
                    }
                }).start();
    }

    // ---------- 删除确认 ----------

    private void buildConfirm() {
        FrameLayout wrap = new FrameLayout(this);
        wrap.setVisibility(View.GONE);
        FrameLayout.LayoutParams wlp =
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT);
        wrap.setLayoutParams(wlp);
        wrap.setClickable(true);
        wrap.setBackgroundColor(
                Color.argb(107, 18, 28, 40));
        wrap.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hideConfirm();
            }
        });
        root.addView(wrap);
        confirmOverlay = wrap;

        confirmCard = new LinearLayout(this);
        ((LinearLayout) confirmCard).setOrientation(
                LinearLayout.VERTICAL);
        confirmCard.setClickable(true);
        confirmCard.setBackground(
                rounded(Color.WHITE, 26));
        confirmCard.setElevation(dp(6));
        confirmCard.setPadding(dp(22), dp(24), dp(22),
                dp(18));
        FrameLayout.LayoutParams clp =
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.gravity = Gravity.CENTER;
        clp.leftMargin = dp(28);
        clp.rightMargin = dp(28);
        confirmCard.setLayoutParams(clp);
        wrap.addView(confirmCard);

        confirmTitle = new TextView(this);
        confirmTitle.setTextSize(17);
        confirmTitle.setTextColor(INK);
        confirmTitle.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        ((LinearLayout) confirmCard)
                .addView(confirmTitle);
        confirmText = new TextView(this);
        confirmText.setTextSize(14);
        confirmText.setTextColor(SUB);
        confirmText.setLineSpacing(dp(6), 1f);
        confirmText.setPadding(0, dp(8), 0, dp(18));
        ((LinearLayout) confirmCard).addView(confirmText);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        TextView cancel = new TextView(this);
        cancel.setText("先不删");
        cancel.setTextSize(15);
        cancel.setTextColor(SUB);
        cancel.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(rounded(GRAY_BG, 16));
        cancel.setPadding(0, dp(15), 0, dp(15));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hideConfirm();
            }
        });
        btns.addView(cancel, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView ok = new TextView(this);
        ok.setText("删掉");
        ok.setTextSize(15);
        ok.setTextColor(Color.WHITE);
        ok.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        ok.setGravity(Gravity.CENTER);
        ok.setBackground(rounded(ROSE, 16));
        ok.setPadding(0, dp(15), 0, dp(15));
        ok.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                doDelete();
            }
        });
        LinearLayout.LayoutParams okLp =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        2f);
        okLp.leftMargin = dp(10);
        btns.addView(ok, okLp);
        ((LinearLayout) confirmCard).addView(btns);
    }

    private void askDeleteEntry(
            XinyuPeopleTodo.PersonEntry e) {
        pendingDelKind = "entry";
        pendingDelId = e.id;
        pendingDelLabel = e.text;
        confirmTitle.setText("删掉这条？");
        confirmText.setText("「" + e.text
                + "」删掉就找不回来了，"
                + "心语也不会再拿它开口。");
        showConfirm();
    }

    private void askDeletePerson() {
        if (currentPerson == null) {
            return;
        }
        int n = XinyuPeopleTodo.timeline(this,
                currentPerson).size();
        pendingDelKind = "person";
        pendingDelId = currentPerson;
        pendingDelLabel = currentPerson + "和他这一页的 "
                + n + " 条记录";
        confirmTitle.setText("删掉这个人？");
        confirmText.setText("「" + pendingDelLabel
                + "」删掉就找不回来了，"
                + "心语也不会再拿它开口。");
        showConfirm();
    }

    private void showConfirm() {
        confirmOverlay.setVisibility(View.VISIBLE);
        confirmOverlay.setAlpha(0f);
        confirmOverlay.animate().alpha(1f)
                .setDuration(240).start();
        confirmCard.setScaleX(0.94f);
        confirmCard.setScaleY(0.94f);
        confirmCard.animate().scaleX(1f).scaleY(1f)
                .setDuration(240).start();
    }

    private void hideConfirm() {
        pendingDelKind = null;
        pendingDelId = null;
        pendingDelLabel = null;
        confirmOverlay.animate().alpha(0f)
                .setDuration(200)
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        confirmOverlay.setVisibility(
                                View.GONE);
                        confirmOverlay.setAlpha(1f);
                    }
                }).start();
    }

    private void doDelete() {
        String kind = pendingDelKind;
        String id = pendingDelId;
        hideConfirm();
        if ("entry".equals(kind) && id != null) {
            XinyuPeopleTodo.PersonEntry e =
                    findEntry(id);
            if (e != null) {
                if (e.id.startsWith("taught:")) {
                    XinyuPeopleTodo.deleteTaughtEntry(this,
                            e.id.substring(7));
                } else if (e.id.startsWith("todo:")) {
                    XinyuPeopleTodo.delete(this, e.todoId);
                } else if (e.id.startsWith("mem:")) {
                    XinyuPeopleTodo.deleteMemEntry(this,
                            e.group, e.rawText);
                }
            }
            renderDetail();
            toast("删掉了");
        } else if ("person".equals(kind)
                && id != null) {
            XinyuPeopleTodo.deletePerson(this, id);
            toast("删掉了");
            closeDetail();
        }
    }
}
