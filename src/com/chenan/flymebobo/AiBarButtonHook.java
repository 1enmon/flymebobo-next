package com.chenan.flymebobo;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ImageSpan;
import android.view.ActionMode;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * Aicy 进程（com.meizu.voiceassistant）里的识屏
 * 相关钩子。本类跑在 Aicy 进程里，日志经
 * ACTION_AICY_LOG 回 SystemUI 落盘。
 *
 * v777 收口（wei 定「以前的所有修改都去掉，
 * 只改解释」）：本轮识屏/选字线以前加的入口
 * 全部撤销，本类只剩两件事——
 *
 * 唯一改动：替换识屏文字层选字菜单里
 *    的「解释」。侦察定缝（Aicy 13.0.82）：
 *    文字层 TextLongPressSelectorView 的选
 *    字 ActionMode 菜单由回调类
 *    com.meizu.picker.textselector.view.h
 *    的 onCreateActionMode 从
 *    picker_menu_text(.xml/_english) inflate，
 *    「解释」是其中 explain 项（标题按语言
 *    为 解释/解釋/Explain），与 AI搜索/复制/
 *    全选/翻译 同排。hook 两个方法：
 *    - onCreateActionMode 的 after：proceed
 *      后按标题找到「解释」项，标题改为
 *      「识别」、图标换成煤气泡的应用图标
 *      （位置/排序/showAsAction 一概不动，
 *      其他项一概不碰），记下它的 itemId，
 *      日志锚点 "explain replaced"。
 *    - onActionItemClicked：itemId 与标题
 *      双合才认是我们改名的这项——截获，不
 *      proceed（原解释逻辑不走），改走 v789
 *      选中文字链 onExplainRecognizeTap，再
 *      finish 掉 ActionMode 收菜单。
 *    fail-open：hook 不中/类名变动/任何异
 *    常都只记日志，菜单保持 Aicy 原样（解
 *    释照常出现、照常能点）。
 *
 * v789 选中文字链（wei 05:31/05:32/05:33
 * 三连纠正）：v777–v782 的 explain 点击走
 * 的是整屏 OCR 取字链，wei 点破不对——用
 * 户长按时已经选中了一段文字，「识别」要
 * 认的是选中文字本身，且这条链不需要
 * OCR。侦察原 explain 的处理方式（Aicy
 * 13.0.82，jadx 源码 + dex dump 双证）：
 * 菜单回调（K0.a 之于
 * TextSlideSelectorView、h 之于
 * TextLongPressSelectorView）的
 * onActionItemClicked 只把 itemId 转发给
 * 控件的菜单监听 wd.b.q(I)；AiBar 侧的
 * 分发实现 com.meizu.ai.picker.t.q(I) 在
 * explain 分支里调控件的公开 getter
 * getSelectedText() 取选中文字（两控件的
 * 该 getter 都只拼当前选中的行/段，未选
 * 的不进）、另调 getAllText() 取全文作
 * 上下文，再 F3.l(选中文字, 全文, 回调)
 * 交给 Aicy 自己的 AI 出解释。本版复用
 * 同一个取字点：点击截获时从回调对象持
 * 有的控件本体（K0.a 的字段 b / h 的字
 * 段 a）反射调 getSelectedText() 拿到选
 * 中文字，下游换成手动识别管线——广播
 * NotificationService.ACTION_PICK_TEXT
 * （原 PROCESS_TEXT 选中文字那条：本地
 * 解析先行落卡、没认出送 AI 检测、结果
 * 走 ManualCard、验证码永不外送）。与
 * OCR 零关系：不碰 ScreenOcrRelay、不
 * 读 OcrTextCache、不触发任何截屏/捕
 * 获；取不到选中文字记 "Explain
 * recognize no selection" 并借空
 * PICK_TEXT 让 SystemUI 弹「没拿到文
 * 字」，绝不回退整屏冒充；取到记
 * "Explain recognize selected len=<n>"。
 * 会话标记钩子与等字链随之删除（其唯一
 * 消费者就是旧 explain 取字链）。
 *
 * v968 修「没拿到文字」（真机
 * BubbleNotify_48，v966 场次四连点全死
 * "explain selector view not found"）。
 * 对照 v921 HEAD 逐行核查定责：
 * findSelectorView / onExplainRecognizeTap
 * 本体 v963 一字未动（与 HEAD 逐字一致）；
 * 坏在 v963 给 hookExtraClickCallbacks 放
 * 宽的准入门——新门把 inflate 栈帧里的框
 * 架包装类 DecorView$ActionModeCallback2
 * Wrapper 也补了点击钩。点击时框架先调包
 * 装者的 onActionItemClicked，我们的钩子
 * 在这一层先触发：this 是包装者（只持有
 * 被包装的真回调、没有选字控件），旧腿扫
 * 字段扑空，且钩子直接吞掉点击 + finish，
 * 内层真回调（K0.a）的钩子根本轮不到。
 * v968 两手修：① 准入门恢复旧口径的一半
 * ——框架类（android./com.android./java.
 * 等）永不补点击钩（v963 对宿主类的放宽
 * 保留，K0.a 仍靠它 + hookK0Click 双保险）；
 * ② 取字改多腿形状解析（fetchSelectedText）：
 * 腿1 沿回调链解包（字段值是 ActionMode
 * .Callback 形状者逐层剥）到真回调，在链
 * 上对象里找带选区的 TextView / Editor 形
 * 状对象切选区；腿2 当前窗口视图树按形状
 * 找带选区的 TextView/EditText；腿3 旧
 * selector view + getSelectedText 兜底保
 * 留。每腿自报命中/扑空、末尾汇总一行。
 * 红线不变：只认选中段、取不到明说、绝
 * 不拿整屏/整页冒充、不走 OCR。
 *
 * 设置里「手动识别入口」（manualRecognize）
 * 关掉时不替换（解释保持原样），与该开关
 * 既有语义一致；直读设置镜像文件判定。
 *
 * v778 修真机不触发：v777 真机日志里
 * "explain hook ok" 有、"explain replaced"
 * 一次都没有——h.onCreateActionMode 的
 * after 回调从未执行到改名（连异常都无），
 * 且开关门排除。改打法「守菜单不守类」：
 * 另 hook android.view.MenuInflater
 * .inflate(int, Menu)，resId 是
 * picker_menu_text(2131689474) 或
 * picker_menu_text_english(2131689475)
 * 时，proceed 后对成品 Menu 照旧改名，
 * 并打一段调用栈日志 "menu inflate res=
 * <id> by <frames>" 看清到底是谁 inflate
 * 的；栈里 com.meizu.picker 包其他声明
 * 了 onActionItemClicked 的类，顺手补一
 * 个同口径的点击截获 hook（h 本人除外，
 * 已在 hookExplainMenu 挂好）。h 的
 * onCreateActionMode 拦截改为无条件先打
 * 一条 "h create fired"（在开关门之前），
 * 判定 h 到底活不活。
 *
 * v779 补 v778 两个尾巴（真机日志
 * BubbleNotify_106 实锤）：建菜单的真回
 * 调类是 K0.a（dex 定位：LK0/a;，classes
 * .dex，ActionMode$Callback2 子类，
 * onCreateActionMode 按中文分支 inflate
 * picker_menu_text/_english，与日志栈
 * "K0.a.onCreateActionMode" 对上；h 从
 * 未触发、留作摆设）。其
 * onActionItemClicked 把 itemId 转发给
 * 宿主 View 的 wd/b.q(I)V——转发在截获
 * 点内侧，故直接 hook K0.a 本方法即截
 * 得住，不另设第二道。标题按 wei 定改
 * 「煤气泡识别」，且做成图文混排：
 * SpannableString 首字位置嵌一个与文字
 * 等高、基线对齐的 ImageSpan（煤气泡图
 * 标），后面接「煤气泡识别」；工具栏若
 * 不渲染 span 则退纯文字（真机验）。
 * 认人比对先剥占位符再比纯文本。
 *
 * v780 标题再改定（wei 真机验过 v779：
 * 蓝气泡图标渲染成功）：图标本身就是牌
 * 子，文字改回只要「识别」两字（标题短
 * 了，被挤进 ⋮ 的「翻译」能回主排）；
 * 图标对齐从基线改中线居中（ALIGN_
 * CENTER，真机看着原先偏高），尺寸从
 * 18sp 放大一档到约 22sp（×1.2，略大
 * 于字面、不撑行高）。点击截获与链路
 * 不动；链路侧的去悬浮框改动在
 * BubbleWindow（src=explain 不弹
 * ManualCard，只落卡+通知）。
 *
 * v781 两处补（wei 04:40 复验 v780）：
 * (1) src=explain 链启动识别时不显示扫
 * 光蓝框 overlay（改动在 BubbleWindow
 * .startScreenRecognize 按 src 分叉，
 * 日志锚 "Scan frame skipped
 * src=explain"），全程无框；
 * (2) 对齐口径纠正——偏的是文字不是图
 * 标：ALIGN_CENTER 的 getSize 会按图
 * 标高度改写 FontMetrics、撑动本项行
 * 高/基线。换自定义 VisualCenter
 * ImageSpan：getSize 绝不碰 Font
 * Metrics（本项与同排纯文字项同高同基
 * 线），draw 时才按 FontMetrics 把图
 * 标图形本体的视觉中心画到文字视觉中
 * 心上（平移比例常量 ICON_VIS_
 * CENTER_FRAC=0.50）。尺寸维持 22sp。
 *
 * v802 图片识别（wei 定版：Aicy 只出
 * 图、识别走我们的大模型）：圈选后图
 * 片菜单最后一键「关闭」（view/j 分
 * 发 index=4，现行只取消圈选、键冗
 * 余）换成「识图」——构造 hook 把
 * iv_image_close 图标换成煤气泡图标，
 * invoke hook 在 index=4 时截获：取
 * ImageMenuLayout.getRectF() 圈选矩
 * 形 + 顺 layout.f→x0.a 拿到 A0 调
 * y() 取识屏截图，裁图压 JPEG 后广播
 * ACTION_PICK_IMAGE 给 NS。v802/v803
 * 原走落盘 /sdcard/flymebobo/ 传路径，
 * v803 真机定罪：文件归 Aicy 应用身
 * 份所有、NS 直读被分区存储拒
 * （EACCES）；v804 改字节直达——裁图
 * 在 hook 内压成 JPEG 字节（上限
 * 700KB，超了逐级降质/缩长边）随广播
 * byte[] extra 发送。取图/压图任一
 * 步失败记日志并放行原关闭，不吞键。
 * 设置里「手动识别入口」关着时不换
 * （与 explain 替换同一道门）。
 *
 * v1108 识屏自动退出（wei 02:53–02:55
 * 点定：识字、识图两个按钮，点了走我们
 * 的识别之后，Aicy 识屏自动退出）：旧
 * closeBarDelayed 自 v802 起就有退出尝
 * 试（延迟试宿主 Activity 的 r()、异常
 * 退 finish()），但全程静默——act 没解
 * 出来、r() 没命中、finish 没执行都不记
 * 日志，真机退不掉无从对账。本版换成
 * exitPickerDelayed 多腿收口：先验宿主
 * （FragmentManager 里有识屏形状
 * Fragment，或窗口树里有 com.meizu.
 * picker. 系 View，才算识屏宿主）→ 腿1
 * 宿主自有 r()（形状校验：声明在宿主类
 * 或非框架父类、public、无参、void；
 * 调后 400ms 复查 isFinishing/
 * isDestroyed，没真退 finish 兜底）→
 * 腿2 finish() → 腿3 onBackPressed()。
 * 每腿成败都落 "AicyScreen exit ..." 锚
 * （经 ACTION_AICY_LOG 进导出日志）。
 * 退的判据：识别请求广播真发出才退；
 * 识字取不到字、识图任一步失败、广播
 * 本身失败——都不退，用户留在识屏里重
 * 试（识图失败时放行 Aicy 原关闭照旧，
 * 只取消圈选）。只挂在我们两条识别链的
 * 成功路径上，Aicy 原生识屏操作一概不
 * 碰。fail-open：退出全腿失败只记
 * "exit miss"，识别结果照常走浮卡/胶囊。
 */
public class AiBarButtonHook {

    private final XposedModule module;
    private final Application app;
    private final ClassLoader cl;

    public AiBarButtonHook(XposedModule module,
            Application app, ClassLoader cl) {
        this.module = module;
        this.app = app;
        this.cl = cl;
    }

    private void log(String msg) {
        try {
            Intent it = new Intent(AicyBorrow.ACTION_AICY_LOG);
            it.putExtra("msg", "AiBar " + msg);
            app.sendBroadcast(it);
        } catch (Throwable ignored) {
        }
        try {
            module.log(4, "flymebobo",
                    "AiBarButtonHook: " + msg);
        } catch (Throwable ignored) {
        }
    }

    /** 设置里关了「文字识别」入口就不替换：
     * 直读设置镜像文件找 f.manualRecognize=0。 */
    private boolean featureOn() {
        return mirrorOn("manualRecognize");
    }

    /** v805: 图片识别入口独立开关（新 pref
     * manualRecognizeImage，默认开）——识图键
     * 的换图标与点按只看它，不再跟文字入口
     * 共用一个开关。 */
    private boolean featureOnImage() {
        return mirrorOn("manualRecognizeImage");
    }

    private boolean mirrorOn(String key) {
        try {
            File f = new File(SettingsStore.DIR_PUBLIC,
                    SettingsStore.FILE_NAME);
            if (!f.exists()) {
                return true;
            }
            byte[] data = new byte[(int) Math.min(
                    f.length(), 1 << 20)];
            java.io.FileInputStream in =
                    new java.io.FileInputStream(f);
            int n = in.read(data);
            in.close();
            if (n <= 0) {
                return true;
            }
            String text = new String(data, 0, n, "UTF-8");
            return !text.contains("f." + key + "=0");
        } catch (Throwable t) {
            return true;
        }
    }

    public void install() {
        hookExplainMenu();
        hookMenuInflate();
        hookK0Click();
        hookImageMenu();
    }

    // ---- v779：真回调类 K0.a 的点击截获 ----

    /** 真机栈实锤的选字菜单回调类是 K0.a
     * （h 从未触发）。hook 它的
     * onActionItemClicked，口径与 h 版共用
     * makeClickHooker：itemId + 标题双合才
     * 截获。K0.a 点击后是把 itemId 转发给
     * 宿主 View 的 wd/b.q(I)V，转发发生在
     * 本方法体内、即截获点内侧，截住本方
     * 法转发就不会发生，不另设第二道。
     * fail-open：类对不上只记日志。 */
    private void hookK0Click() {
        try {
            Class<?> k0Cls = Class.forName(
                    "K0.a", false, cl);
            Method clicked = k0Cls.getDeclaredMethod(
                    "onActionItemClicked",
                    ActionMode.class, MenuItem.class);
            clicked.setAccessible(true);
            module.hook(clicked).intercept(
                    makeClickHooker());
            log("explain click hook K0 ok");
        } catch (Throwable t) {
            log("explain click hook K0 fail " + t);
        }
    }

    // ---- 反射小工具（沿类层次找字段） ----

    private static Field findField(Class<?> cls,
            String name) {
        Class<?> c = cls;
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }

    private Object readField(Object o, String name) {
        if (o == null) {
            return null;
        }
        try {
            Field f = findField(o.getClass(), name);
            return f == null ? null : f.get(o);
        } catch (Throwable t) {
            return null;
        }
    }


    // ---- 「解释」→「识别」替换 ----

    // 改名项的 itemId（onCreate 时记下，点击
    // 时按它 + 标题双合认人）；-1 = 还没改过。
    private volatile int explainItemId = -1;
    // 煤气泡图标进程内缓存，只取一次。
    private Drawable ourIconCache;
    private boolean ourIconTried;

    private void hookExplainMenu() {
        try {
            Class<?> hCls = Class.forName(
                    "com.meizu.picker.textselector.view.h",
                    false, cl);
            Method create = hCls.getDeclaredMethod(
                    "onCreateActionMode",
                    ActionMode.class, Menu.class);
            create.setAccessible(true);
            module.hook(create).intercept(
                    new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(
                                XposedInterface.Chain chain)
                                throws Throwable {
                            // v778：无条件先记一
                            // 条（在开关门之前），
                            // 判定 h 这个方法到底
                            // 有没有被调用过。
                            log("h create fired");
                            // 先让宿主 inflate 完菜
                            // 单，再改名。改名全程
                            // fail-open：任何异常只
                            // 记日志，菜单原样。
                            Object result = chain.proceed();
                            try {
                                Object menuObj =
                                        chain.getArg(1);
                                if (menuObj instanceof Menu) {
                                    renameExplainItem(
                                            (Menu) menuObj);
                                }
                            } catch (Throwable t) {
                                log("explain replace err "
                                        + t);
                            }
                            return result;
                        }
                    });
            Method clicked = hCls.getDeclaredMethod(
                    "onActionItemClicked",
                    ActionMode.class, MenuItem.class);
            clicked.setAccessible(true);
            module.hook(clicked).intercept(
                    makeClickHooker());
            log("explain hook ok");
        } catch (Throwable t) {
            log("explain hook fail " + t);
        }
    }

    /** 「解释」项点击截获（h 与 inflate 栈里
     * 挖到的其他回调类共用同一口径）：不是
     * 我们改名的这项，立刻原样放行、不碰不
     * 吞；是才截获，不 proceed（原解释逻辑
     * 不走），改走 v789 选中文字链
     * onExplainRecognizeTap，再 finish 掉
     * ActionMode 收菜单。截获过程出任何异
     * 常也只记日志、绝不抛回宿主。 */
    private XposedInterface.Hooker makeClickHooker() {
        return new XposedInterface.Hooker() {
            @Override
            public Object intercept(
                    XposedInterface.Chain chain)
                    throws Throwable {
                Object itemObj = null;
                try {
                    itemObj = chain.getArg(1);
                } catch (Throwable ignored) {
                }
                if (!(itemObj instanceof MenuItem)
                        || !isOurExplainItem(
                                (MenuItem) itemObj)) {
                    return chain.proceed();
                }
                try {
                    Object callback =
                            chain.getThisObject();
                    View view = findCallbackView(
                            callback);
                    Activity act = null;
                    if (view != null) {
                        act = activityFromContext(
                                view.getContext());
                    }
                    onExplainRecognizeTap(
                            callback, act);
                } catch (Throwable t) {
                    log("explain click err " + t);
                }
                try {
                    Object modeObj = chain.getArg(0);
                    if (modeObj instanceof ActionMode) {
                        ((ActionMode) modeObj).finish();
                    }
                } catch (Throwable ignored) {
                }
                return true;
            }
        };
    }

    /** 从回调对象里找它持有的 View（h 是字
     * 段 a；K0.a 是字段 b 里的宿主对象；其
     * 他回调类按字段逐个试，取第一个 View
     * 型字段值）。找不到返回 null——识别
     * 照走，只是关栏降级为不动。 */
    private View findCallbackView(Object callback) {
        if (callback == null) {
            return null;
        }
        Object a = readField(callback, "a");
        if (a instanceof View) {
            return (View) a;
        }
        Class<?> c = callback.getClass();
        while (c != null) {
            Field[] fields;
            try {
                fields = c.getDeclaredFields();
            } catch (Throwable t) {
                return null;
            }
            for (Field f : fields) {
                try {
                    f.setAccessible(true);
                    Object v = f.get(callback);
                    if (v instanceof View) {
                        return (View) v;
                    }
                } catch (Throwable ignored) {
                }
            }
            c = c.getSuperclass();
        }
        return null;
    }

    // ---- v778：守菜单不守类 ----

    // picker_menu_text / _english 的资源 id
    // （Aicy 13.0.82 两份 R 里一致）。
    private static final int MENU_TEXT_RES =
            2131689474;
    private static final int MENU_TEXT_EN_RES =
            2131689475;
    // 已补过点击 hook 的回调类名（防重复补）。
    private final java.util.Set<String>
            extraClickHooked =
            java.util.Collections.synchronizedSet(
                    new java.util.HashSet<String>());

    /** hook android.view.MenuInflater.inflate
     * (int, Menu)：不管菜单是哪个回调类建
     * 的，只要 inflate 的是 picker_menu_text
     * (_english)，proceed 后就对成品 Menu 照
     * 旧改名「解释」项，并把调用栈前几帧应
     * 用类名记进日志，看清到底是谁 inflate
     * 的；栈里 com.meizu.picker 包其他声明
     * 了 onActionItemClicked 的类，顺手补上
     * 同口径点击截获。其他 resId 一概不碰、
     * 不记（防刷屏）。全程 fail-open。 */
    private void hookMenuInflate() {
        try {
            Method inflate = MenuInflater.class
                    .getMethod("inflate",
                            int.class, Menu.class);
            module.hook(inflate).intercept(
                    new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(
                                XposedInterface.Chain chain)
                                throws Throwable {
                            Object result =
                                    chain.proceed();
                            try {
                                Object resObj =
                                        chain.getArg(0);
                                Object menuObj =
                                        chain.getArg(1);
                                if (resObj instanceof
                                        Integer
                                        && menuObj
                                                instanceof
                                                Menu) {
                                    int resId =
                                            (Integer) resObj;
                                    if (resId
                                                    == MENU_TEXT_RES
                                            || resId
                                                    == MENU_TEXT_EN_RES) {
                                        StackTraceElement[]
                                                st =
                                                new Throwable()
                                                        .getStackTrace();
                                        log("menu inflate res="
                                                + resId
                                                + " by "
                                                + stackFrames(
                                                        st));
                                        renameExplainItem(
                                                (Menu) menuObj);
                                        hookExtraClickCallbacks(
                                                st);
                                    }
                                }
                            } catch (Throwable t) {
                                log("menu inflate err "
                                        + t);
                            }
                            return result;
                        }
                    });
            log("menu inflate hook ok");
        } catch (Throwable t) {
            log("menu inflate hook fail " + t);
        }
    }

    /** 调用栈前几帧（跳过我们自己、libxposed
     * 与 MenuInflater 本人），以「类名.方法
     * 名」用 " <- " 连接，最多 6 帧。 */
    private static String stackFrames(
            StackTraceElement[] st) {
        StringBuilder sb = new StringBuilder();
        int taken = 0;
        for (StackTraceElement e : st) {
            String cn = e.getClassName();
            if (cn.startsWith("com.chenan.flymebobo")
                    || cn.startsWith(
                            "io.github.libxposed")
                    || cn.equals(
                            "android.view.MenuInflater")
                    || cn.startsWith("java.lang.")) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(" <- ");
            }
            sb.append(cn).append('.')
                    .append(e.getMethodName());
            if (++taken >= 6) {
                break;
            }
        }
        return sb.length() == 0 ? "?" : sb.toString();
    }

    /** 栈里 com.meizu.picker 包的类若声明了
     * onActionItemClicked(ActionMode, MenuItem)
     * 且还没补过，就补一个与 h 版同口径的
     * 点击截获 hook（h 本人已在
     * hookExplainMenu 挂好，跳过）。没声明
     * 该方法/类找不到的静默跳过，不硬猜。
     * v968：框架类（android./com.android.
     * 等）永不补钩——见方法内注释（v963 放
     * 宽误钩 DecorView 包装者是「没拿到文
     * 字」的元凶）。 */
    private void hookExtraClickCallbacks(
            StackTraceElement[] st) {
        for (StackTraceElement e : st) {
            String cn = e.getClassName();
            // v963 形状放宽：真回调类 K0.a 不在
            // com.meizu.picker. 包下（顶层混淆名），
            // 旧前缀门会把它漏掉。凡栈帧方法就是
            // onCreateActionMode 的类（建菜单者本人）
            // 一律纳入候选——点钩仍以声明了
            // onActionItemClicked 精确签名为准入门。
            boolean inPicker = cn.startsWith(
                    "com.meizu.picker.");
            boolean isCreator = "onCreateActionMode"
                    .equals(e.getMethodName());
            // v968：框架类永不补点击钩（恢复
            // v963 之前的旧口径这一半）。v963
            // 放宽把 DecorView$ActionMode-
            // Callback2Wrapper 也钩了：点击时
            // 它在真回调外层先触发，this 里没
            // 有选字控件，旧腿扑空且点击被吞、
            // 内层真回调轮不到——「没拿到文
            // 字」的元凶。框架包装层只许放行
            // 穿透，不许截获。
            boolean isFramework = cn.startsWith(
                            "android.")
                    || cn.startsWith("com.android.")
                    || cn.startsWith("java.")
                    || cn.startsWith("javax.")
                    || cn.startsWith("kotlin.")
                    || cn.startsWith("dalvik.");
            if (isFramework) {
                if (extraClickHooked.add(cn)) {
                    log("explain click hook extra"
                            + " skip framework " + cn);
                }
                continue;
            }
            if ((!inPicker && !isCreator)
                    || cn.equals(
                            "com.meizu.picker.textselector.view.h")
                    || extraClickHooked.contains(cn)) {
                continue;
            }
            extraClickHooked.add(cn);
            try {
                Class<?> cls = Class.forName(
                        cn, false, cl);
                Method m = cls.getDeclaredMethod(
                        "onActionItemClicked",
                        ActionMode.class,
                        MenuItem.class);
                m.setAccessible(true);
                module.hook(m).intercept(
                        makeClickHooker());
                log("explain click hook extra "
                        + cn + (inPicker ? ""
                                : " via stack shape"));
            } catch (NoSuchMethodException nsme) {
                // 该类不处理菜单点击，跳过。
            } catch (Throwable t) {
                log("explain click hook extra fail "
                        + cn + " " + t);
            }
        }
    }

    /** 我们改名后的标题纯文本（v779 曾定
     * 「煤气泡识别」；v780 wei 改定：图标本
     * 身就是牌子、真机渲染已验，文字只要
     * 「识别」两字，标题短了还能把被挤进
     * ⋮ 的「翻译」放回主排）。 */
    private static final String OUR_TITLE =
            "识别";

    /** 认人：itemId 是改名时记下的那个，且标
     * 题纯文本仍是我们改的「识别」。
     * 标题带 ImageSpan 时 toString() 首字是
     * 占位符 U+FFFC，先剥掉再比，别让 span
     * 把双合认人弄失效。 */
    private boolean isOurExplainItem(MenuItem item) {
        if (explainItemId == -1
                || item.getItemId() != explainItemId) {
            return false;
        }
        CharSequence title = item.getTitle();
        if (title == null) {
            return false;
        }
        String t = title.toString()
                .replace("\uFFFC", "").trim();
        return OUR_TITLE.equals(t);
    }

    /** 在已 inflate 的菜单里按标题找「解释」
     * 项（解释/解釋/Explain 都是同一字符串
     * 资源 btn_txt_explain 的语言变体），把
     * 标题改成图文混排：首字位置嵌一个煤
     * 气泡图标自定义 ImageSpan（不动行高
     * 基线、图标按视觉中心绘图，见
     * buildOurTitle），后接「识别」；span
     * 做不出（无图标/异常）就退纯文字标
     * 题。位置、排序、showAsAction 不动。 */
    private void renameExplainItem(Menu menu) {
        if (!featureOn()) {
            return;
        }
        for (int i = 0; i < menu.size(); i++) {
            MenuItem item = menu.getItem(i);
            if (item == null) {
                continue;
            }
            CharSequence title = item.getTitle();
            if (title == null) {
                continue;
            }
            String t = title.toString();
            if (!"解释".equals(t) && !"解釋".equals(t)
                    && !"Explain".equals(t)) {
                continue;
            }
            explainItemId = item.getItemId();
            item.setTitle(buildOurTitle());
            Drawable icon = ourIconDrawable();
            if (icon != null) {
                try {
                    item.setIcon(icon);
                } catch (Throwable ignored) {
                }
            }
            log("explain replaced id=" + explainItemId);
            return;
        }
    }

    /** 图标图形本体的视觉中心在画布高度里
     * 的比例（平移量常量）。实测依据：煤气
     * 泡是自适应图标，背景铺满整个画布
     * （alpha 质心 0.499），前景气泡图形的
     * bbox 中心恰在画布 0.50，且 v780 真机
     * wei 已确认「图片是对齐了的」——故取
     * 0.50。真机若还差一两像素只改这个数：
     * 调大 → 图标上移，调小 → 图标下移。 */
    private static final float
            ICON_VIS_CENTER_FRAC = 0.50f;

    /** 自定义 ImageSpan：对齐口径（v781
     * wei 纠正「图片是对齐了的，字没有对
     * 齐」）。v780 用 ALIGN_CENTER 时，
     * DynamicDrawableSpan.getSize 会按图
     * 标高度改写 FontMetrics，把这一项的
     * 行高/基线撑得与同排纯文字项（复制/
     * 全选/翻译）不一致——偏的是文字。
     * 本 span 两条规矩：
     * 1) getSize 绝不碰 FontMetrics，只回
     *    图标宽度——本项行高、基线与纯文字
     *    项完全一致，「识别」与邻项同基线；
     * 2) draw 时按 Paint 的 FontMetrics
     *    显式算平移：文字视觉中心 = 基线 +
     *    (ascent+descent)/2，图标顶 = 文字
     *    视觉中心 − 画布高 × ICON_VIS_
     *    CENTER_FRAC，让图标图形本体的视
     *    觉中心落在文字视觉中心上。 */
    private static final class VisualCenterImageSpan
            extends ImageSpan {
        VisualCenterImageSpan(Drawable d) {
            super(d);
        }

        @Override
        public int getSize(Paint paint,
                CharSequence text, int start,
                int end, Paint.FontMetricsInt fm) {
            // fm 一个字都不动（见类注释第 1 条）。
            return getDrawable().getBounds().right;
        }

        @Override
        public void draw(Canvas canvas,
                CharSequence text, int start,
                int end, float x, int top, int y,
                int bottom, Paint paint) {
            Drawable d = getDrawable();
            Paint.FontMetricsInt fm =
                    paint.getFontMetricsInt();
            float textCenter = y
                    + (fm.ascent + fm.descent) / 2f;
            int transY = Math.round(textCenter
                    - d.getBounds().height()
                            * ICON_VIS_CENTER_FRAC);
            canvas.save();
            canvas.translate(x, transY);
            d.draw(canvas);
            canvas.restore();
        }
    }

    /** 拼图文混排标题：占位符 + 自定义
     * ImageSpan（见 VisualCenterImageSpan：
     * getSize 不动 FontMetrics、draw 按视
     * 觉中心绘图）+「识别」。尺寸维持
     * v780 的 22sp 档（18sp 放大约一档，
     * ×1.2，略大于字面、不撑行高）。
     * 成功记 "explain title span ok"；图
     * 标取不到或任何异常记 "explain title
     * span fail ..." 并退回纯文字标题。 */
    private CharSequence buildOurTitle() {
        try {
            Drawable icon = ourIconDrawable();
            if (icon == null) {
                log("explain title span fail noicon");
                return OUR_TITLE;
            }
            float density = app.getResources()
                    .getDisplayMetrics().density;
            int size = Math.max(1,
                    Math.round(22f * density));
            // 图标可能被多处共用，复制一份再
            // 定边界，免得改 bounds 串味。
            Drawable d = icon.mutate();
            d.setBounds(0, 0, size, size);
            SpannableStringBuilder sb =
                    new SpannableStringBuilder();
            sb.append("\uFFFC");
            sb.append(OUR_TITLE);
            sb.setSpan(new VisualCenterImageSpan(d),
                    0, 1,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            log("explain title span ok");
            return sb;
        } catch (Throwable t) {
            log("explain title span fail " + t);
            return OUR_TITLE;
        }
    }

    /** 煤气泡自己的应用图标：经本进程（Aicy）
     * 的 PackageManager 取 com.chenan.flymebobo
     * 的 applicationIcon。任何异常返回 null，
     * 上层只改标题不换图标。 */
    private Drawable ourIconDrawable() {
        if (ourIconTried) {
            return ourIconCache;
        }
        ourIconTried = true;
        try {
            ourIconCache = app.getPackageManager()
                    .getApplicationIcon(
                            "com.chenan.flymebobo");
            log("explain icon ok="
                    + (ourIconCache != null));
        } catch (Throwable t) {
            log("explain icon fail " + t);
            ourIconCache = null;
        }
        return ourIconCache;
    }

    /** 从 View 的 Context 里解出 Activity
     * （ContextWrapper 逐层剥）。解不出返回
     * null——识别照走，只是关栏降级为不动。 */
    private static Activity activityFromContext(
            Context ctx) {
        Context c = ctx;
        while (c != null) {
            if (c instanceof Activity) {
                return (Activity) c;
            }
            if (c instanceof ContextWrapper) {
                c = ((ContextWrapper) c)
                        .getBaseContext();
            } else {
                return null;
            }
        }
        return null;
    }

    // ---- v789 选中文字链（与 OCR 零关系） ----

    /** 从菜单回调对象里找选字控件本体：
     * K0.a 的字段 b 就是
     * TextSlideSelectorView 本人，h 的字段
     * a 是 TextLongPressSelectorView 本
     * 人；两者的共同点是都带公开的
     * getSelectedText()。先按 b、a 两字段
     * 直取（以带该 getter 为准），都不中
     * 再逐字段兜底扫描。找不到返回 null。 */
    private Object findSelectorView(
            Object callback) {
        if (callback == null) {
            return null;
        }
        Object b = readField(callback, "b");
        if (hasSelectedTextGetter(b)) {
            return b;
        }
        Object a = readField(callback, "a");
        if (hasSelectedTextGetter(a)) {
            return a;
        }
        Class<?> c = callback.getClass();
        while (c != null) {
            Field[] fields;
            try {
                fields = c.getDeclaredFields();
            } catch (Throwable t) {
                return null;
            }
            for (Field f : fields) {
                try {
                    f.setAccessible(true);
                    Object v = f.get(callback);
                    if (hasSelectedTextGetter(v)) {
                        return v;
                    }
                } catch (Throwable ignored) {
                }
            }
            c = c.getSuperclass();
        }
        return null;
    }

    /** 对象（运行时类或其父类）是否带公开
     * 的 getSelectedText() 方法。 */
    private static boolean hasSelectedTextGetter(
            Object o) {
        if (o == null) {
            return false;
        }
        try {
            o.getClass().getMethod(
                    "getSelectedText");
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    // ---- v968 多腿取字（只认形状） ----

    /** 沿 ActionMode 回调链解包：从外层对
     * 象起，字段值里凡是 ActionMode.Callback
     * 形状（Callback / Callback2 都算）、且
     * 不是本人、没收过的，逐层剥进去，最多
     * 5 层。返回外→内顺序的候选列表（含起
     * 点本人）。框架包装者（DecorView 的
     * ActionModeCallback2Wrapper 之类）就是
     * 这样被剥掉的——它的字段里只有被包装
     * 的真回调。 */
    private static java.util.List<Object>
            unwrapCallbackChain(Object callback) {
        java.util.List<Object> chain =
                new java.util.ArrayList<>();
        Object cur = callback;
        while (cur != null && chain.size() < 6) {
            chain.add(cur);
            Object next = null;
            Class<?> c = cur.getClass();
            while (c != null && next == null) {
                Field[] fields;
                try {
                    fields = c.getDeclaredFields();
                } catch (Throwable t) {
                    break;
                }
                for (Field f : fields) {
                    try {
                        f.setAccessible(true);
                        Object v = f.get(cur);
                        if (v != null && v != cur
                                && v instanceof
                                        ActionMode.Callback
                                && !chain.contains(v)) {
                            next = v;
                            break;
                        }
                    } catch (Throwable ignored) {
                    }
                }
                c = c.getSuperclass();
            }
            cur = next;
        }
        return chain;
    }

    /** TextView 上切当前选区：selectionStart
     * /End 是公开框架 API、形状稳定。没有有
     * 效选区（光标未选/范围为空）返回 null
     * ——绝不退而取全文。 */
    private static String sliceSelection(
            TextView tv) {
        try {
            int s = tv.getSelectionStart();
            int e = tv.getSelectionEnd();
            CharSequence t = tv.getText();
            if (s < 0 || e <= s || t == null
                    || e > t.length()) {
                return null;
            }
            return t.subSequence(s, e).toString();
        } catch (Throwable t) {
            return null;
        }
    }

    /** Editor 形状对象（类层级里同时有无参
     * getSelectionStart/getSelectionEnd（返
     * int）与 getText（返 CharSequence）的
     * 对象）反射切选区。认方法签名形状，不
     * 认类名。任一环对不上返回 null。 */
    private static String sliceEditorShape(
            Object o) {
        if (o == null || o instanceof TextView) {
            return null;
        }
        try {
            Method ms = findNoArgMethod(o.getClass(),
                    "getSelectionStart");
            Method me = findNoArgMethod(o.getClass(),
                    "getSelectionEnd");
            Method mt = findNoArgMethod(o.getClass(),
                    "getText");
            if (ms == null || me == null
                    || mt == null) {
                return null;
            }
            if (!isIntLike(ms.getReturnType())
                    || !isIntLike(me.getReturnType())
                    || !CharSequence.class
                            .isAssignableFrom(
                                    mt.getReturnType())) {
                return null;
            }
            Object so = ms.invoke(o);
            Object eo = me.invoke(o);
            Object to = mt.invoke(o);
            if (!(so instanceof Number)
                    || !(eo instanceof Number)
                    || !(to instanceof CharSequence)) {
                return null;
            }
            int s = ((Number) so).intValue();
            int e = ((Number) eo).intValue();
            CharSequence t = (CharSequence) to;
            if (s < 0 || e <= s || e > t.length()) {
                return null;
            }
            return t.subSequence(s, e).toString();
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean isIntLike(Class<?> c) {
        return c == int.class || c == Integer.class
                || c == long.class || c == Long.class;
    }

    /** 沿类层级找无参方法（公开优先，私有
     * 退而 setAccessible）。 */
    private static Method findNoArgMethod(
            Class<?> cls, String name) {
        try {
            return cls.getMethod(name);
        } catch (Throwable ignored) {
        }
        Class<?> c = cls;
        while (c != null) {
            try {
                Method m = c.getDeclaredMethod(name);
                m.setAccessible(true);
                return m;
            } catch (Throwable t) {
                c = c.getSuperclass();
            }
        }
        return null;
    }

    /** 在一个宿主对象的字段（沿类层级）里
     * 按形状找带选区的文本持有者：TextView
     * 本人、或 Editor 形状对象。命中返回切
     * 出的选中文字，并把来源类名写进
     * srcOut[0]。 */
    private String findSelectionInFields(
            Object host, String[] srcOut) {
        if (host == null) {
            return null;
        }
        Class<?> c = host.getClass();
        while (c != null) {
            Field[] fields;
            try {
                fields = c.getDeclaredFields();
            } catch (Throwable t) {
                return null;
            }
            for (Field f : fields) {
                try {
                    f.setAccessible(true);
                    Object v = f.get(host);
                    if (v == null || v == host) {
                        continue;
                    }
                    String hit = null;
                    if (v instanceof TextView) {
                        hit = sliceSelection(
                                (TextView) v);
                    } else {
                        hit = sliceEditorShape(v);
                    }
                    if (hit != null
                            && !hit.trim().isEmpty()) {
                        srcOut[0] = v.getClass()
                                .getName();
                        return hit;
                    }
                } catch (Throwable ignored) {
                }
            }
            c = c.getSuperclass();
        }
        return null;
    }

    /** 视图树里按形状找带选区的 TextView
     * （EditText 是其子类、天然覆盖）：深度
     * 优先、节点上限 3000 防爆。只认有有效
     * 选区的，普通展示文本一概不取。 */
    private String findSelectionInTree(
            View root, String[] srcOut) {
        if (root == null) {
            return null;
        }
        java.util.ArrayDeque<View> stack =
                new java.util.ArrayDeque<>();
        stack.push(root);
        int budget = 3000;
        while (!stack.isEmpty() && budget-- > 0) {
            View v = stack.pop();
            if (v instanceof TextView) {
                String hit = sliceSelection(
                        (TextView) v);
                if (hit != null
                        && !hit.trim().isEmpty()) {
                    srcOut[0] = v.getClass()
                            .getName();
                    return hit;
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = g.getChildCount() - 1;
                        i >= 0; i--) {
                    View ch = g.getChildAt(i);
                    if (ch != null) {
                        stack.push(ch);
                    }
                }
            }
        }
        return null;
    }

    /** v968 多腿取字总入口：逐腿自报命中/
     * 扑空，末尾汇总一行。任一腿命中即返回
     * （返回前不 trim——下游统一处理）；全
     * 扑空返回 null，下游照旧明说「没拿到
     * 文字」。腿序：1 解包回调链→链上对象字
     * 段里的 TextView/Editor 选区；2 当前窗
     * 口视图树里的带选区 TextView；3 旧
     * selector view + getSelectedText 兜底
     * （v789 原腿，含对解包后真回调的重试）。 */
    private String fetchSelectedText(
            Object callback, Activity act) {
        java.util.List<Object> chain =
                unwrapCallbackChain(callback);
        StringBuilder chainDesc = new StringBuilder();
        for (Object o : chain) {
            if (chainDesc.length() > 0) {
                chainDesc.append(">");
            }
            chainDesc.append(o.getClass().getName());
        }
        String[] src = new String[1];

        // 腿 1：解包链（内→外）字段形状找选区。
        for (int i = chain.size() - 1; i >= 0; i--) {
            Object host = chain.get(i);
            String hit = findSelectionInFields(
                    host, src);
            if (hit == null) {
                // 链上对象持有的选字控件若本身
                // 是 TextView 形状，也归腿 1。
                Object sel = findSelectorView(host);
                if (sel instanceof TextView) {
                    hit = sliceSelection(
                            (TextView) sel);
                    if (hit != null) {
                        src[0] = sel.getClass()
                                .getName();
                    }
                }
            }
            if (hit != null) {
                log("explain fetch leg1 hit via "
                        + src[0] + " len="
                        + hit.length());
                log("explain fetch summary leg=1"
                        + " chain=" + chainDesc);
                return hit;
            }
        }
        log("explain fetch leg1 miss chain="
                + chainDesc);

        // 腿 2：当前窗口视图树。
        View root = null;
        try {
            if (act != null && act.getWindow()
                    != null) {
                root = act.getWindow()
                        .getDecorView();
            }
        } catch (Throwable ignored) {
        }
        if (root == null) {
            View cv = findCallbackView(callback);
            if (cv != null) {
                try {
                    root = cv.getRootView();
                } catch (Throwable ignored) {
                }
            }
        }
        String hit2 = findSelectionInTree(root, src);
        if (hit2 != null) {
            log("explain fetch leg2 hit via "
                    + src[0] + " len=" + hit2.length());
            log("explain fetch summary leg=2 chain="
                    + chainDesc);
            return hit2;
        }
        log("explain fetch leg2 miss root="
                + (root == null ? "null"
                        : root.getClass().getName()));

        // 腿 3：旧 selector view 腿兜底（解包
        // 后的真回调逐个试，最后才是原始对象）。
        for (int i = chain.size() - 1; i >= 0; i--) {
            Object selector = findSelectorView(
                    chain.get(i));
            if (selector == null) {
                continue;
            }
            try {
                Method m = selector.getClass()
                        .getMethod("getSelectedText");
                Object r = m.invoke(selector);
                if (r instanceof String
                        && !((String) r).trim()
                                .isEmpty()) {
                    log("explain fetch leg3 hit via "
                            + selector.getClass()
                                    .getName()
                            + " len="
                            + ((String) r).length());
                    log("explain fetch summary leg=3"
                            + " chain=" + chainDesc);
                    return (String) r;
                }
            } catch (Throwable t) {
                log("explain getSelectedText fail "
                        + t);
            }
        }
        log("explain fetch leg3 miss");
        log("explain fetch summary leg=none chain="
                + chainDesc);
        return null;
    }

    /** 点了「识别」（v789）：复用 Aicy 原
     * explain 的取字点——从回调持有的选字
     * 控件反射调 getSelectedText() 取当前
     * 选中文字（Aicy 自己的 explain/复制/
     * 翻译各分支用的就是这一个 getter），
     * 下游换成手动识别管线：广播
     * ACTION_PICK_TEXT 交 SystemUI 的
     * onPickedText（本地解析先行落卡、没
     * 认出送 AI 检测、结果走 ManualCard、
     * 验证码永不外送）。全程不碰 OCR：不
     * 调 ScreenOcrRelay、不读
     * OcrTextCache、不触发截屏/捕获。取
     * 不到选中文字（控件找不到/getter 异
     * 常/空串）记 "Explain recognize no
     * selection"，并广播一条空 PICK_TEXT
     * 借管线现成的「没拿到文字」提示反馈，
     * 绝不回退整屏 OCR 冒充；取到记
     * "Explain recognize selected
     * len=<n>"，送出后关栏露出结果。
     * v968：取字点改为 fetchSelectedText 多
     * 腿形状解析（解包回调链→视图树→旧
     * selector 腿兜底），本方法的下游（广
     * 播/反馈/关栏）一字未动。 */
    private void onExplainRecognizeTap(
            Object callback, Activity act) {
        String selected = fetchSelectedText(
                callback, act);
        if (selected != null) {
            selected = selected.trim();
        }
        if (selected == null || selected.isEmpty()) {
            log("Explain recognize no selection");
            // v1108：入口就失败（没拿到字）不
            // 退识屏——用户留在文字层重选重试。
            log("AicyScreen exit skip src=text"
                    + " reason=no-selection");
            try {
                Intent it = new Intent(
                        NotificationService
                                .ACTION_PICK_TEXT);
                it.putExtra("text", "");
                app.sendBroadcast(it);
            } catch (Throwable t) {
                log("explain no-selection feedback"
                        + " fail " + t);
            }
            return;
        }
        if (selected.length() > 4000) {
            selected = selected.substring(0, 4000);
        }
        log("Explain recognize selected len="
                + selected.length());
        boolean sent = false;
        try {
            Intent it = new Intent(
                    NotificationService
                            .ACTION_PICK_TEXT);
            it.putExtra("text", selected);
            app.sendBroadcast(it);
            sent = true;
        } catch (Throwable t) {
            log("explain pick broadcast fail " + t);
        }
        // v1108：广播真发出了才退识屏；广播
        // 本身失败 = 请求没发出去，不退（旧
        // closeBarDelayed 在这里是无条件调
        // 的，一并修）。
        if (sent) {
            exitPickerDelayed(act, null, "text");
        } else {
            log("AicyScreen exit skip src=text"
                    + " reason=send-fail");
        }
    }

    // ---- v802 图片识别：图片菜单最后一键换「识图」 ----

    /** v802: 圈选后的图片菜单（ImageMenuLayout）
     * 五键点击统一经 com.meizu.ai.picker.view.j
     * （Function1，字段 a=index、b=宿主 layout；
     * dex 实证构造 <init>(int, ImageMenuLayout)）
     * 的 invoke(Object) 分发，最后一键「关闭」
     * 是 index=4（packed-switch 的默认落空分
     * 支，现行行为只调 A0.o() 取消圈选 + 收菜
     * 单，点空白同样能取消，键冗余）。照
     * 「解释→识别」同款手法换键：hook j 的构
     * 造（index=4 那次）把 layout 里
     * iv_image_close 的图标换成煤气泡图标；
     * hook j.invoke，index=4 且功能开着时截获
     * 不放行，改走 onImageRecognizeTap；其余
     * index 与功能关着时一律原样放行，Aicy 自
     * 家行为不动。fail-open：类/方法对不上只
     * 记日志，菜单保持原样。 */
    /** v963: 图片菜单回调类定位——本名 view.j 优
     *  先；漂移时 dex 扫 com.meizu.ai.picker.view
     *  包，按构造形状 (int, ImageMenuLayout) 认
     *  （ImageMenuLayout 是可读名死锚点）。 */
    private Class<?> resolveImageMenuJ(
            Class<?> layoutCls) throws Exception {
        try {
            Class<?> j = Class.forName(
                    "com.meizu.ai.picker.view.j",
                    false, cl);
            log("image menu anchor ok: j class via"
                    + " name");
            return j;
        } catch (Throwable ignored) {
        }
        for (String name : enumerateClassNames()) {
            if (!name.startsWith(
                    "com.meizu.ai.picker.view.")
                    || name.contains("$")) {
                continue;
            }
            try {
                Class<?> c = Class.forName(name,
                        false, cl);
                c.getDeclaredConstructor(int.class,
                        layoutCls);
                log("image menu anchor ok: j class = "
                        + name + " via ctor shape"
                        + " (int, ImageMenuLayout)");
                return c;
            } catch (Throwable ignored) {
            }
        }
        log("image menu anchor miss: j class (name"
                + " + ctor shape both failed)");
        throw new ClassNotFoundException(
                "image menu j unresolved");
    }

    private java.util.List<String>
            enumerateClassNames() throws Exception {
        java.util.List<String> out =
                new java.util.ArrayList<>();
        Class<?> bdl = Class.forName(
                "dalvik.system.BaseDexClassLoader",
                false, cl);
        Field pathListF = bdl.getDeclaredField(
                "pathList");
        pathListF.setAccessible(true);
        Object pathList = pathListF.get(cl);
        Field elementsF = pathList.getClass()
                .getDeclaredField("dexElements");
        elementsF.setAccessible(true);
        Object[] elements = (Object[]) elementsF
                .get(pathList);
        for (Object el : elements) {
            if (el == null) {
                continue;
            }
            Field dfF = el.getClass().getDeclaredField(
                    "dexFile");
            dfF.setAccessible(true);
            Object df = dfF.get(el);
            if (df == null) {
                continue;
            }
            Method entriesM = df.getClass().getMethod(
                    "entries");
            @SuppressWarnings("unchecked")
            java.util.Enumeration<String> en =
                    (java.util.Enumeration<String>)
                            entriesM.invoke(df);
            while (en.hasMoreElements()) {
                out.add(en.nextElement());
            }
        }
        return out;
    }

    private void hookImageMenu() {
        try {
            final Class<?> layoutCls = Class.forName(
                    "com.meizu.ai.picker.view"
                            + ".ImageMenuLayout",
                    false, cl);
            Class<?> jCls = resolveImageMenuJ(
                    layoutCls);
            java.lang.reflect.Constructor<?> ctor =
                    jCls.getDeclaredConstructor(
                            int.class, layoutCls);
            ctor.setAccessible(true);
            module.hook(ctor).intercept(
                    new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(
                                XposedInterface.Chain chain)
                                throws Throwable {
                            Object result =
                                    chain.proceed();
                            try {
                                Object idx =
                                        chain.getArg(0);
                                Object layout =
                                        chain.getArg(1);
                                if (idx instanceof Integer
                                        && (Integer) idx
                                                == 4
                                        && layout != null
                                        && featureOnImage()) {
                                    replaceCloseKeyIcon(
                                            layout);
                                }
                            } catch (Throwable t) {
                                log("image key icon err "
                                        + t);
                            }
                            return result;
                        }
                    });
            Method invoke = jCls.getDeclaredMethod(
                    "invoke", Object.class);
            invoke.setAccessible(true);
            module.hook(invoke).intercept(
                    new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(
                                XposedInterface.Chain chain)
                                throws Throwable {
                            Object self =
                                    chain.getThisObject();
                            Object idx = readField(self,
                                    "a");
                            if (!(idx instanceof Integer)
                                    || (Integer) idx != 4
                                    || !featureOnImage()) {
                                return chain.proceed();
                            }
                            Object layout = readField(
                                    self, "b");
                            if (layout == null
                                    || !onImageRecognizeTap(
                                            layout)) {
                                // 取图/裁图/落盘任一
                                // 步没成：原样放行走
                                // Aicy 自己的关闭，
                                // 不吞键（日志已记）。
                                // v1108：识别没发出去
                                // 就不退识屏（原关闭
                                // 只取消圈选，用户留
                                // 在识屏里重试）。
                                log("AicyScreen exit skip"
                                        + " src=image"
                                        + " reason=tap-failed");
                                return chain.proceed();
                            }
                            try {
                                return Class.forName(
                                        "kotlin.Unit",
                                        false, cl)
                                        .getField("INSTANCE")
                                        .get(null);
                            } catch (Throwable t) {
                                return null;
                            }
                        }
                    });
            log("image menu hook ok");
        } catch (Throwable t) {
            log("image menu hook fail " + t);
        }
    }

    /** 把图片菜单最后一键（iv_image_close）的
     * 图标换成煤气泡图标（按资源名查 id，不写
     * 死数值）。换不到只记日志，点击截获照常
     * 工作（图标仍是 ×）。 */
    private void replaceCloseKeyIcon(Object layout) {
        try {
            if (!(layout instanceof View)) {
                return;
            }
            int id = app.getResources().getIdentifier(
                    "iv_image_close", "id",
                    "com.meizu.voiceassistant");
            if (id == 0) {
                log("image key icon miss noid");
                return;
            }
            View v = ((View) layout).findViewById(id);
            if (!(v instanceof android.widget.ImageView)) {
                log("image key icon miss noview");
                return;
            }
            Drawable icon = ourIconDrawable();
            if (icon == null) {
                log("image key icon miss noicon");
                return;
            }
            android.widget.ImageView iv =
                    (android.widget.ImageView) v;
            iv.setImageDrawable(icon.mutate());
            try {
                iv.setImageTintList(null);
            } catch (Throwable ignored) {
            }
            log("image menu key replaced");
        } catch (Throwable t) {
            log("image key icon err " + t);
        }
    }

    /** 点了「识图」：从 ImageMenuLayout 取圈
     * 选矩形（公开 getRectF，与截图同一像素坐
     * 标系），顺 layout 的监听字段 f → x0.a 拿
     * 到 PickerFragment（A0）实例调 y() 取识
     * 屏截图原图，当场裁图、压成 JPEG 字节
     * （硬上限 700KB，超了逐级降质/缩长边），
     * 再广播 ACTION_PICK_IMAGE（显式包名）
     * 带 byte[] extra + 圈选尺寸给 NS 走识
     * 图模型。成功返回 true（调用方不再放行
     * 原关闭）；任一步失败记日志并返回
     * false（调用方放行原关闭，不吞键）。
     * v804：图不过文件——v802/v803 的落盘
     * 路径被分区存储堵死（文件归 Aicy 应用
     * 身份所有，NS 直读 EACCES），改字节
     * 直达。 */
    private boolean onImageRecognizeTap(
            Object layout) {
        try {
            if (!(layout instanceof View)) {
                log("Pick image no layout view");
                return false;
            }
            View layoutView = (View) layout;
            // 圈选矩形。
            android.graphics.RectF rect = null;
            try {
                Method m = layout.getClass()
                        .getMethod("getRectF");
                Object r = m.invoke(layout);
                if (r instanceof
                        android.graphics.RectF) {
                    rect = (android.graphics.RectF) r;
                }
            } catch (Throwable t) {
                log("Pick image getRectF fail " + t);
            }
            if (rect == null || rect.width() < 8
                    || rect.height() < 8) {
                log("Pick image no rect");
                return false;
            }
            // A0 实例：layout.f（view/m 监听，运
            // 行时是 x0）字段 a 就是 A0（关闭分支
            // dex 实证同一条藤）。
            Object a0 = findPickerFragment(layout);
            if (a0 == null) {
                log("Pick image a0 miss");
                return false;
            }
            android.graphics.Bitmap bmp = null;
            try {
                Method y = null;
                try {
                    y = a0.getClass().getMethod("y");
                } catch (Throwable ignored) {
                }
                if (y == null) {
                    // v963 形状兜底：y 漂移时扫无参
                    // 返回 Bitmap 的方法。
                    for (Method cand : a0.getClass()
                            .getDeclaredMethods()) {
                        if (cand.getParameterTypes()
                                        .length == 0
                                && cand.getReturnType()
                                        == android.graphics
                                                .Bitmap.class) {
                            cand.setAccessible(true);
                            y = cand;
                            break;
                        }
                    }
                }
                if (y == null) {
                    throw new NoSuchMethodException(
                            "bitmap getter (name y +"
                                    + " shape both failed)");
                }
                Object r = y.invoke(a0);
                if (r instanceof
                        android.graphics.Bitmap) {
                    bmp = (android.graphics.Bitmap) r;
                }
            } catch (Throwable t) {
                log("Pick image get bitmap fail "
                        + t);
            }
            if (bmp == null || bmp.isRecycled()) {
                log("Pick image no bitmap");
                return false;
            }
            int x = Math.max(0,
                    Math.round(rect.left));
            int y0 = Math.max(0,
                    Math.round(rect.top));
            int w = Math.min(bmp.getWidth() - x,
                    Math.round(rect.width()));
            int h = Math.min(bmp.getHeight() - y0,
                    Math.round(rect.height()));
            if (w < 8 || h < 8) {
                log("Pick image crop too small "
                        + w + "x" + h);
                return false;
            }
            log("Pick image tap rect=" + x + ","
                    + y0 + " " + w + "x" + h
                    + " bmp=" + bmp.getWidth() + "x"
                    + bmp.getHeight());
            android.graphics.Bitmap crop =
                    android.graphics.Bitmap
                            .createBitmap(bmp, x, y0,
                                    w, h);
            if (crop == null) {
                log("Pick image crop fail");
                return false;
            }
            // v804: 裁图压成 JPEG 字节随广播直
            // 达 NS（不再落盘——落盘文件归 Aicy
            // 应用身份所有，NS 无特权直读被分
            // 区存储拒，v803 真机 err 实锤
            // EACCES）。
            byte[] imgBytes = encodeCropJpeg(crop);
            if (imgBytes == null) {
                log("Pick image encode fail");
                return false;
            }
            log("Pick image send bytes="
                    + imgBytes.length);
            try {
                Intent it = new Intent(
                        NotificationService
                                .ACTION_PICK_IMAGE);
                it.setPackage(
                        "com.chenan.flymebobo");
                // v863: 图片请求身份由入口生成，NS
                // 的 recv/start/result 全程透传，
                // SystemUI 据此丢弃已结算的迟到结果。
                it.putExtra("reqId",
                        java.util.UUID.randomUUID()
                                .toString());
                it.putExtra("manualChain", "image");
                it.putExtra("img", imgBytes);
                it.putExtra("rx", x);
                it.putExtra("ry", y0);
                it.putExtra("rw", w);
                it.putExtra("rh", h);
                app.sendBroadcast(it);
            } catch (Throwable t) {
                log("Pick image broadcast fail "
                        + t);
                return false;
            }
            Activity act = activityFromContext(
                    layoutView.getContext());
            // v1108：图已广播发出，退识屏（A0
            // 一并作宿主解析的备腿来源）。
            exitPickerDelayed(act, a0, "image");
            return true;
        } catch (Throwable t) {
            log("Pick image tap err " + t);
            return false;
        }
    }

    /** v804: 裁图 → JPEG 字节，硬上限
     * 700KB（Binder 事务缓冲约 1MB，留足
     * 余量）。策略：长边阶梯 1920/1600/
     * 1280/1024/800/640/480，每档长边内
     * 画质阶梯 85/72/60/48/36/28 逐级试，
     * 压到线下即返回；全走完还超线返回
     * null（调用方记 encode fail 并放行
     * 原关闭）。实测识屏裁图 q85 约百 KB
     * （87–113KB），通常第一档即过。 */
    private byte[] encodeCropJpeg(
            android.graphics.Bitmap src) {
        final int LIMIT = 700 * 1024;
        final int[] edges = {1920, 1600, 1280,
                1024, 800, 640, 480};
        final int[] quals = {85, 72, 60, 48,
                36, 28};
        for (int e = 0; e < edges.length; e++) {
            android.graphics.Bitmap b =
                    scaleLongEdge(src, edges[e]);
            try {
                for (int qi = 0;
                        qi < quals.length; qi++) {
                    java.io.ByteArrayOutputStream
                            bos = new java.io
                                    .ByteArrayOutputStream();
                    if (!b.compress(
                            android.graphics.Bitmap
                                    .CompressFormat
                                    .JPEG,
                            quals[qi], bos)) {
                        continue;
                    }
                    byte[] bytes =
                            bos.toByteArray();
                    if (bytes.length <= LIMIT) {
                        return bytes;
                    }
                }
            } catch (Throwable t) {
                log("Pick image encode err " + t);
                return null;
            } finally {
                if (b != src) {
                    try {
                        b.recycle();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        return null;
    }

    /** 长边超过 maxEdge 才等比缩，否则原图
     * 返回（不复制）。 */
    private android.graphics.Bitmap scaleLongEdge(
            android.graphics.Bitmap src,
            int maxEdge) {
        int w = src.getWidth();
        int h = src.getHeight();
        int m = Math.max(w, h);
        if (m <= maxEdge) {
            return src;
        }
        float s = (float) maxEdge / (float) m;
        int nw = Math.max(1, Math.round(w * s));
        int nh = Math.max(1, Math.round(h * s));
        android.graphics.Bitmap b =
                android.graphics.Bitmap
                        .createScaledBitmap(src, nw,
                                nh, true);
        return b != null ? b : src;
    }

    /** 顺藤摸 A0：先按关闭分支的实证路径
     * layout.f → 字段 a；不中再扫 layout 各字
     * 段值的 a 字段；最后兜底经 Activity 的
     * FragmentManager 找类名为
     * com.meizu.ai.picker.A0 的 Fragment。 */
    /** v963: 识屏 Fragment 认人——本名 A0 优先；
     *  漂移时按形状：类在 com.meizu.ai.picker 包
     *  下、是 Fragment 子类、且声明了无参返回
     *  Bitmap 的方法（取图口）。 */
    private static boolean isPickerFragment(
            Object o) {
        if (o == null) {
            return false;
        }
        Class<?> c = o.getClass();
        if ("com.meizu.ai.picker.A0".equals(
                c.getName())) {
            return true;
        }
        if (!c.getName().startsWith(
                "com.meizu.ai.picker.")) {
            return false;
        }
        boolean isFragment = false;
        for (Class<?> k = c; k != null;
                k = k.getSuperclass()) {
            if (k.getName().contains("Fragment")) {
                isFragment = true;
                break;
            }
        }
        if (!isFragment) {
            return false;
        }
        for (Method m : c.getDeclaredMethods()) {
            if (m.getParameterTypes().length == 0
                    && m.getReturnType()
                            == android.graphics.Bitmap
                                    .class) {
                return true;
            }
        }
        return false;
    }

    private Object findPickerFragment(Object layout) {
        Object f = readField(layout, "f");
        Object a = readField(f, "a");
        if (isPickerFragment(a)) {
            return a;
        }
        Class<?> c = layout.getClass();
        while (c != null) {
            Field[] fields;
            try {
                fields = c.getDeclaredFields();
            } catch (Throwable t) {
                break;
            }
            for (Field fld : fields) {
                try {
                    fld.setAccessible(true);
                    Object v = fld.get(layout);
                    Object cand = readField(v, "a");
                    if (isPickerFragment(cand)) {
                        return cand;
                    }
                    // v963: 内层字段名 a 漂移时，再
                    // 扫 v 的字段值按形状认。
                    if (v != null) {
                        for (Field vf : v.getClass()
                                .getDeclaredFields()) {
                            try {
                                vf.setAccessible(true);
                                Object vv = vf.get(v);
                                if (isPickerFragment(
                                        vv)) {
                                    return vv;
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            c = c.getSuperclass();
        }
        try {
            if (layout instanceof View) {
                Activity act = activityFromContext(
                        ((View) layout).getContext());
                if (act != null) {
                    Method gfm = act.getClass()
                            .getMethod(
                                    "getSupportFragmentManager");
                    Object fm = gfm.invoke(act);
                    Method gl = fm.getClass()
                            .getMethod("getFragments");
                    Object list = gl.invoke(fm);
                    if (list instanceof
                            java.util.List) {
                        for (Object fr
                                : (java.util.List) list) {
                            if (isPickerFragment(fr)) {
                                return fr;
                            }
                        }
                    }
                }
            }
        } catch (Throwable t) {
            log("Pick image fm route fail " + t);
        }
        return null;
    }

    // ---- v1108 识屏自动退出（多腿、全程落锚） ----

    /** 退出任务防叠：一次点击只排一个退出
     * runnable，连点不堆叠。 */
    private final java.util.concurrent.atomic
            .AtomicBoolean exitPending =
            new java.util.concurrent.atomic
                    .AtomicBoolean();

    /** 识别请求已发出后调：延迟 150ms（让
     * 广播先离手、识字链的 ActionMode 先收
     * 完）再退识屏，只排一次。宿主 Activity
     * 的解析顺序：入参 act（视图 Context 解
     * 包）→ fragHint（识屏 Fragment）的
     * getActivity()。两个都解不到记 miss、
     * 不退（识别本身不受影响）。 */
    private void exitPickerDelayed(Activity actIn,
            Object fragHint, final String src) {
        Activity act = actIn;
        if (act == null && fragHint != null) {
            act = fragmentActivity(fragHint);
        }
        if (act == null) {
            log("AicyScreen exit miss src=" + src
                    + " reason=no-host");
            return;
        }
        if (!exitPending.compareAndSet(false, true)) {
            log("AicyScreen exit skip src=" + src
                    + " reason=pending");
            return;
        }
        final Activity host = act;
        final Object frag = fragHint;
        new Handler(Looper.getMainLooper())
                .postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            doExitPicker(host, frag,
                                    src);
                        } catch (Throwable t) {
                            log("AicyScreen exit err"
                                    + " src=" + src
                                    + " " + t);
                        } finally {
                            exitPending.set(false);
                        }
                    }
                }, 150);
    }

    /** 退出三腿（可靠性序）：
     * 腿1 宿主自有 r()——形状校验过才调
     * （见 findHostExitR），调完 400ms 复
     * 查 isFinishing/isDestroyed：真退了
     * 记 verify ok；没退说明 r() 不是退出
     * 方法（或只收了一半），finish() 兜底
     * 并记 after=host-r。
     * 腿2 finish()——宿主 Activity 的正统
     * 退出（r() 不存在/调用抛错时走）。
     * 腿3 onBackPressed()——模拟识屏自己
     * 的返回键路径（finish 都抛错才走）。
     * verified = 宿主身份验证结果（见
     * isPickerHost），只记日志不设门——解
     * 到的 Activity 来自识屏视图自己的
     * Context 链，验不验中都试，fail-open。 */
    private void doExitPicker(final Activity host,
            Object fragHint, final String src) {
        final String hostName =
                host.getClass().getName();
        boolean verified = isPickerHost(host,
                fragHint);
        Method r = findHostExitR(host.getClass());
        if (r != null) {
            try {
                r.invoke(host);
                log("AicyScreen exit via=host-r"
                        + " src=" + src + " host="
                        + hostName + " verified="
                        + verified);
                new Handler(Looper.getMainLooper())
                        .postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                try {
                                    if (host.isFinishing()
                                            || host
                                                    .isDestroyed()) {
                                        log("AicyScreen"
                                                + " exit verify"
                                                + " ok"
                                                + " via=host-r"
                                                + " src="
                                                + src);
                                        return;
                                    }
                                    host.finish();
                                    log("AicyScreen exit"
                                            + " via=finish"
                                            + " src=" + src
                                            + " after=host-r");
                                } catch (Throwable t) {
                                    log("AicyScreen exit"
                                            + " verify fail"
                                            + " src=" + src
                                            + " " + t);
                                }
                            }
                        }, 400);
                return;
            } catch (Throwable t) {
                log("AicyScreen exit host-r fail"
                        + " src=" + src + " " + t);
            }
        }
        try {
            host.finish();
            log("AicyScreen exit via=finish src="
                    + src + " host=" + hostName
                    + " verified=" + verified);
            return;
        } catch (Throwable t) {
            log("AicyScreen exit finish fail src="
                    + src + " " + t);
        }
        try {
            host.onBackPressed();
            log("AicyScreen exit via=back src="
                    + src + " host=" + hostName);
        } catch (Throwable t) {
            log("AicyScreen exit miss src=" + src
                    + " reason=all-legs-fail host="
                    + hostName);
        }
    }

    /** 宿主自有退出方法候选「r」的形状校验
     * （老规矩：死字符串名 + 形状，不合一
     * 律不认）：沿宿主类层级向上找声明了
     * 名为 r 的方法的类（到 android./
     * androidx./java. 框架层为止），要求
     * public、无参、void 返回。某层声明了
     * r 但形状不对 → 直接判无（不拿父类的
     * 同名方法冒充）。旧 closeBarDelayed
     * 是 getMethod("r") 裸调、无校验无日
     * 志，本版收口在此。 */
    private static Method findHostExitR(
            Class<?> cls) {
        Class<?> c = cls;
        while (c != null) {
            String n = c.getName();
            if (n.startsWith("android.")
                    || n.startsWith("androidx.")
                    || n.startsWith("java.")) {
                return null;
            }
            try {
                Method m = c.getDeclaredMethod("r");
                if (java.lang.reflect.Modifier
                                .isPublic(
                                        m.getModifiers())
                        && m.getParameterTypes()
                                        .length == 0
                        && m.getReturnType()
                                == void.class) {
                    m.setAccessible(true);
                    return m;
                }
                return null;
            } catch (NoSuchMethodException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }

    /** 宿主身份验证：这个 Activity 是不是
     * 识屏宿主。任一命中即算：① fragHint
     * 本人是识屏 Fragment 形状（isPicker-
     * Fragment，死名 A0 + 形状双认）且它的
     * getActivity() 就是本人；② 它的
     * FragmentManager（support/框架两口都
     * 试）里有识屏形状 Fragment；③ 它的窗
     * 口视图树里有 com.meizu.picker. /
     * com.meizu.ai.picker. 包的 View。全
     * 扑空返回 false（只影响日志里的
     * verified 标记，不拦退出）。 */
    private boolean isPickerHost(Activity act,
            Object fragHint) {
        if (isPickerFragment(fragHint)
                && fragmentActivity(fragHint)
                        == act) {
            return true;
        }
        try {
            Method gfm = act.getClass().getMethod(
                    "getSupportFragmentManager");
            Object fm = gfm.invoke(act);
            if (fmHasPickerFragment(fm)) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        try {
            Method gfm = act.getClass().getMethod(
                    "getFragmentManager");
            Object fm = gfm.invoke(act);
            if (fmHasPickerFragment(fm)) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        try {
            View root = act.getWindow() != null
                    ? act.getWindow().getDecorView()
                    : null;
            if (root != null
                    && treeHasPickerView(root)) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** FragmentManager 的 getFragments()
     * 里有没有识屏形状 Fragment。 */
    private boolean fmHasPickerFragment(
            Object fm) {
        if (fm == null) {
            return false;
        }
        try {
            Method gl = fm.getClass().getMethod(
                    "getFragments");
            Object list = gl.invoke(fm);
            if (list instanceof java.util.List) {
                for (Object fr
                        : (java.util.List) list) {
                    if (isPickerFragment(fr)) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** 视图树里按类名找识屏系 View（深度
     * 优先、节点上限 3000，与取字腿 2 同
     * 预算口径）。 */
    private boolean treeHasPickerView(View root) {
        java.util.ArrayDeque<View> stack =
                new java.util.ArrayDeque<>();
        stack.push(root);
        int budget = 3000;
        while (!stack.isEmpty() && budget-- > 0) {
            View v = stack.pop();
            String cn = v.getClass().getName();
            if (cn.startsWith("com.meizu.picker.")
                    || cn.startsWith(
                            "com.meizu.ai.picker.")) {
                return true;
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = g.getChildCount() - 1;
                        i >= 0; i--) {
                    View ch = g.getChildAt(i);
                    if (ch != null) {
                        stack.push(ch);
                    }
                }
            }
        }
        return false;
    }

    /** Fragment 的宿主 Activity（反射调
     * 公开 getActivity()，沿父类找）。解不
     * 到返回 null。 */
    private static Activity fragmentActivity(
            Object frag) {
        if (frag == null) {
            return null;
        }
        try {
            Method m = frag.getClass().getMethod(
                    "getActivity");
            Object a = m.invoke(frag);
            if (a instanceof Activity) {
                return (Activity) a;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
