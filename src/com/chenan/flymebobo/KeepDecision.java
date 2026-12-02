package com.chenan.flymebobo;

/**
 * v841: 「保留原通知」裁决的唯一公式——NS（监听进程）
 * 与 SystemUI（钩子进程）共用同一份代码、同一组输入，
 * 两边构造上一致，不再各算一份。
 *
 * 重写背景：v827（NS 现读）/ v829（锁屏可见性门）/
 * v830（补播回退）/ v840（现读推广）四轮补丁后，真机
 * 仍出现「开关开着、NS 没撤、钩子也放行，原通知却既
 * 不在通知栏也不响」。四层状态（prefs / 镜像文件 /
 * 各进程静态 / FEATURE_TOGGLE 广播）+ 两份重复公式
 * （NS 主裁决与 NotifCollectionHook 的 data.origCancelled）
 * 就是病根：任何一层读数分裂，行为就分裂，还查不出
 * 是哪一层——本次重写把状态层砍到只剩「裁决点现读」：
 *
 * - NS 侧：裁决点现读 prefs（freshFeatureBool，v840
 *   已实证可用），每条通知只算一次，裁决随
 *   ACTION_NOTIFY 广播的 origCancelled extra 显式
 *   带出（恒带，false 也是裁决），SystemUI 广播路以
 *   这份为准。
 * - SystemUI 侧：裁决点现读镜像文件
 *   （SettingsStore.fileFeature 每次现读落盘），公式
 *   走本类；FeatureFlags.keepOriginal / notif 静态
 *   （广播维护）退出一切裁决，只剩 UI 显示。
 * - 两边各打一行 KeepDecide（src=ns / src=hook，同
 *   key），下次再坏，一眼看出哪层读到了什么。
 *
 * 输入口径（与 v840 的语义输入完全一致，只换实现）：
 * masterOn = 通知总开关；keepOriginal = 保留原通知；
 * released = 该应用是轻气泡「放行」档（AppRules
 * mode 3）；isMusic / isDownload = 音乐 / 下载通知
 * （这两类 NS 本来就不撤）。
 */
public final class KeepDecision {

    private KeepDecision() {
    }

    /** 原通知是否保留在通知栏（不被 NS 撤除）：
     * 开了保留原通知、或该应用是「放行」档。 */
    public static boolean keepShade(boolean keepOriginal,
            boolean released) {
        return keepOriginal || released;
    }

    /** v983: 三路保留——再或上「锁屏保留」：开关
     * 「锁屏显示通知」开着、且裁决那一刻正锁屏时，
     * 本条同样保留（任一要求保留的路径生效即保留，
     * 与 keepOriginal / 放行档互不打架）。音乐/下载
     * 的钩子侧藏匿门仍走两参版，特殊通知待遇不变。 */
    public static boolean keepShade(boolean keepOriginal,
            boolean released, boolean lockKeep) {
        return keepOriginal || released || lockKeep;
    }

    /** 原通知是否会被 NS 撤除（同时是 OrigSound 的
     * 补播门：只在真撤除时补播，保留时系统自己响，
     * 不叠第二声——v830 口径，由本公式统一驱动）：
     * 总开关开着、没保留、没放行、且不是音乐/下载。 */
    public static boolean origCancelled(boolean masterOn,
            boolean keepOriginal, boolean released,
            boolean isMusic, boolean isDownload) {
        return masterOn && !isMusic && !isDownload
                && !keepShade(keepOriginal, released);
    }

    /** v983: 带锁屏保留的撤除裁决，口径同上再或
     * lockKeep（见三参 keepShade）。 */
    public static boolean origCancelled(boolean masterOn,
            boolean keepOriginal, boolean released,
            boolean isMusic, boolean isDownload,
            boolean lockKeep) {
        return masterOn && !isMusic && !isDownload
                && !keepShade(keepOriginal, released,
                        lockKeep);
    }
}
