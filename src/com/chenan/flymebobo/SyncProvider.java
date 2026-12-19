package com.chenan.flymebobo;

import android.content.Context;

import java.util.List;

/** v1313 局域网同步：通用同步接口（v1307 立
 * 的接口，v1313 起只有局域网一个实现
 * LanProvider；网络后端已整条拿掉）。两个
 * 方向都是异步回调，不在调用线程做网络。 */
public interface SyncProvider {

    /** 后端 id（如 "lan"）。 */
    String id();

    /** 后端显示名（如 "局域网 · 同一 WiFi"）。 */
    String displayName();

    /** 推一批本地记录到对端。结果里每条记录带
     * 回远端 objectId（局域网无 objectId，恒
     * 为空），引擎据此更新索引；失败的记录留
     * 在脏集合里，下次再推。 */
    void push(Context ctx, List<SyncRecord> records,
            Callback cb);

    /** 拉自 sinceMs 之后有变的远端记录（含删
     * 除墓碑 deleted=true）。 */
    void pull(Context ctx, long sinceMs, Callback cb);

    interface Callback {
        void onOk(List<SyncRecord> records);
        void onError(String why);
    }
}
