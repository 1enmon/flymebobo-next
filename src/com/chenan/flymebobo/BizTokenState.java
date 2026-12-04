package com.chenan.flymebobo;

/**
 * v996: 语音直连腿的 BizToken 状态机（纯逻辑、无
 * Android 依赖，JVM harness 可直验）——从
 * VoiceAnnouncer 拆出，专管「证」的持有/新鲜判
 * 定/拉黑三件事。v995 真机三处接线错在此收口：
 *
 * 1) 没证不许拉黑：v995 在 no-token 时把直连腿
 *    拉黑 10 分钟，可证是 Aicy 侧异步抄送的，没
 *    赶上只是「这一次没证」，拉黑等于把后面 10
 *    分钟的直连机会全葬送（02:14:52/02:15:01 两
 *    次试听连直连尝试都没有）。本类里 no-token
 *    路径根本没有写 down 的入口——noteRealFailure
 *    只许真请求失败（401 两连/网络错）调用。
 * 2) 新证到达立即解黑：onTokenUpdate 存证成功时
 *    若正拉黑，一并清掉（02:15:29 证到了、02:15:
 *    36 试听仍被旧拉黑挡住的实锤，不许重演）。
 * 3) 证的新鲜判定只有一个口径：exp 是 epoch 秒
 *    （Aicy 侧 BizTokenResult.expiresAtEpoch-
 *    Seconds 实锤）；万一对端递来毫秒量级的值
 *    （>1e11），在此归一化除 1000。已过期的证不
 *    存（存了也只会误导 fresh 判定），回
 *    UPD_IGNORED_EXPIRED 让上层打日志区分。
 *
 * 全部方法 synchronized：写方是广播接收线程，
 * 读方是播报工作线程/试听线程。
 */
public final class BizTokenState {

    /** 真请求失败的拉黑时长（沿 v995 口径）。 */
    public static final long DOWN_MS = 10 * 60 * 1000L;
    /** 新鲜判定预留余量（与网关 refreshSkew=30s
     *  同口径）。 */
    public static final long FRESH_SKEW_SEC = 30L;
    /** exp 大于此值视为毫秒量级（1e11 秒 ≈ 公元
     *  5138 年，不可能是真秒值）。 */
    private static final long MILLIS_HINT =
            100_000_000_000L;

    public static final int UPD_STORED = 0;
    public static final int UPD_STORED_CLEARED_DOWN =
            1;
    public static final int UPD_IGNORED_EMPTY = 2;
    public static final int UPD_IGNORED_EXPIRED = 3;

    private String token;
    private long expSec;
    private long downUntilMs;

    /**
     * 收下一枚新证。@return UPD_* 之一，语义见常
     * 量；只有 UPD_STORED* 表示证已易主。
     */
    public synchronized int onTokenUpdate(String tok,
            long expRaw, long nowMs) {
        if (tok == null || tok.isEmpty()) {
            return UPD_IGNORED_EMPTY;
        }
        long exp = expRaw;
        if (exp > MILLIS_HINT) {
            exp = exp / 1000L;
        }
        long nowSec = nowMs / 1000L;
        if (exp != 0L && exp <= nowSec) {
            return UPD_IGNORED_EXPIRED;
        }
        token = tok;
        expSec = exp;
        if (downUntilMs > nowMs) {
            downUntilMs = 0L;
            return UPD_STORED_CLEARED_DOWN;
        }
        downUntilMs = 0L;
        return UPD_STORED;
    }

    public synchronized boolean hasToken() {
        return token != null && !token.isEmpty();
    }

    public synchronized String token() {
        return token;
    }

    public synchronized long expSec() {
        return expSec;
    }

    /** 当前证是否可用（未过期且留 30 秒余量）。
     *  exp=0（对端没读到到期）不按过期处理，让网
     *  关 401 来判。 */
    public synchronized boolean fresh(long nowMs) {
        if (!hasToken()) {
            return false;
        }
        if (expSec == 0L) {
            return true;
        }
        return expSec > nowMs / 1000L
                + FRESH_SKEW_SEC;
    }

    /** 直连腿当前是否被拉黑（真失败后 10 分钟）。
     *  没证不在此列——没证只是回退这一次。 */
    public synchronized boolean directAllowed(
            long nowMs) {
        return nowMs >= downUntilMs;
    }

    public synchronized long downUntilMs() {
        return downUntilMs;
    }

    /** 真请求失败（401 两连/网络错）才许调用：
     *  拉黑直连腿 DOWN_MS。没证路径不许调。 */
    public synchronized void noteRealFailure(
            long nowMs) {
        downUntilMs = nowMs + DOWN_MS;
    }

    /** 401 后丢弃手里的证（逼下一次现要新证）。 */
    public synchronized void clearToken() {
        token = null;
        expSec = 0L;
    }
}
