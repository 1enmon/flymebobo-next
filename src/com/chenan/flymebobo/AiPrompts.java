package com.chenan.flymebobo;

import android.content.Context;
import android.content.SharedPreferences;

/** v662: AI 提示词统一管理（wei 定：AI 卡点开「提
 * 示词」页，所有项目的提示词都能改）。存
 * flymebobo_ai prefs，空 = 用默认。各调用点只把
 * 「指令段」换成这里取的值，数据与输出格式骨架
 * 永远由代码拼接，改词改不坏解析。 */
public final class AiPrompts {

    public static final String PREFS = "flymebobo_ai";

    public static final String KEY_SUMMARY = "aiSummaryPrompt";
    public static final String KEY_TAGS = "aiTagsPrompt";
    public static final String KEY_MORNING = "aiMorningPrompt";
    public static final String KEY_DIGEST = "aiDigestPrompt";
    public static final String KEY_WEEKLY = "aiWeeklyPrompt";
    public static final String KEY_NUDGE = "aiNudgePrompt";
    public static final String KEY_TODO = "aiTodoPrompt";
    public static final String KEY_MEMORY = "aiMemoryPrompt";
    public static final String KEY_INFO = "aiInfoPrompt";
    public static final String KEY_MANUAL = "aiManualPrompt";
    public static final String KEY_LYRIC = "aiLyricPrompt";

    public static final String TAGS_DEFAULT =
            "tag 定义：suspect=疑似诈骗或账户风险；"
            + "important=重要事务（别错过的要紧事）；"
            + "promo=促销广告营销；express=快递物流、"
            + "待取件；travel=出行行程（火车航班打车）；"
            + "bill=账单缴费、账户变动、还款；social="
            + "社交聊天与互动（私聊群聊、点赞@）；"
            + "work=工作办公（会议审批工作群）；life="
            + "生活服务（外卖、物业、生活提醒）；job="
            + "招聘求职（职位、HR、面试）；news=新闻"
            + "资讯；video=视频娱乐更新开播；game=游戏"
            + "活动与提醒；health=健康运动；study=学习"
            + "教育（课程打卡考试）；none=普通。每条"
            + "都要给 tag，只能选一个最贴切的。";

    public static final String MORNING_DEFAULT =
            "你是一位知心大姐姐。写一段晨间早报正文，"
            + "2-3 句，像早上轻声跟他说话：先报天气和"
            + "今天出门要留意的，再像姐姐叮嘱一样带一"
            + "句贴心的安排；用第二人称「你」称呼他，"
            + "只用上面给的数据、不许编造其他数字，不"
            + "用客服腔。";

    public static final String DIGEST_DEFAULT =
            "digest 用知心大姐姐的口吻写两三句，像晚上"
            + "轻声陪他复盘：用第二人称「你」称呼他，"
            + "说清昨天谁找过他、有什么要紧事，并自然"
            + "带上记忆里还没了结的事、像姐姐一样提醒"
            + "他别落下；highlights 只挑真正重要的"
            + "（有人找、待办、票证、账单、风险），最"
            + "多 3 条，没有给空数组。";

    public static final String WEEKLY_DEFAULT =
            "weekly 用知心大姐姐的口吻写两三句，像周末"
            + "陪他小结一周：用第二人称「你」称呼他，"
            + "说清谁最常找他、办成了什么事、还欠着什"
            + "么没办，像姐姐一样温和地提一句。";

    public static final String NUDGE_DEFAULT =
            "从没了结的事里挑今天最该提醒他的一件，像"
            + "知心大姐姐轻声叮嘱一样、用第二人称「你」"
            + "称呼他说出来（30 字以内，带上具体信息和"
            + "时间）。如果都没有值得提醒的，只输出空"
            + "字符串。只输出这句话或空。";

    public static final String TODO_DEFAULT =
            "todos 把流水里明确要去办的事（要回复/要"
            + "交/要取/要处理）摘出来，text 一句话说清"
            + "办什么，最多 4 条，没有给空数组。";

    public static final String MEMORY_DEFAULT =
            "pending 只留还没了结、值得日后提醒的事"
            + "（有人找没回、快递待取、将到的行程/账"
            + "单/停水停电），办完的、超过 3 天没下文"
            + "的删掉；habits 记长期习惯，places 记家"
            + "和常去的地方（结合补充事实与通知里的"
            + "地址），daily 记日常节奏（出门/回家时"
            + "间、每周固定安排）；没有新发现就保留原"
            + "来的，不许编造；每组最多 8 条。";

    public static final String INFO_DEFAULT =
            "kind 定义：train=火车票/高铁票，flight="
            + "机票/航班，courier=快递物流，bill=信用"
            + "卡账单，都不是填 none。title 格式：火车"
            + "票「车次 次 · 出发站 → 到达站」；机票"
            + "「航班号 · 出发 → 到达」；快递「公司 · "
            + "单号 xxx」；账单「信用卡账单 ¥金额」。"
            + "sub 放日期时间、座位、检票口等要点"
            + "（40 字内）。event 是发车/起飞/账单到"
            + "期时间，没有填空字符串。带核对标记的："
            + "本地识别正确就保持 kind 并补全字段；明"
            + "显不对就改成正确 kind 或 none。";

    public static final String MANUAL_DEFAULT =
            "kind 定义：train=火车票/高铁票订单，"
            + "flight=机票/航班订单，courier=快递物流，"
            + "bill=信用卡账单，code=含取件码或取餐码"
            + "（且不属于上面四类），都不是填 none。"
            + "验证码、校验码、动态码不算 code，填 none。";

    public static final String LYRIC_DEFAULT =
            "只输出歌词，每行一句，不要解释、不要标题、"
            + "不要标注主歌/副歌等段落名。不确定或不知"
            + "道这首歌就只回复：不知道";

    private AiPrompts() {
    }

    /** 取自定义提示词；没填（空）返回默认。 */
    public static String get(Context ctx, String key,
            String def) {
        try {
            SharedPreferences p = ctx.getSharedPreferences(
                    PREFS, Context.MODE_PRIVATE);
            String v = p.getString(key, "");
            return (v == null || v.trim().isEmpty())
                    ? def : v.trim();
        } catch (Throwable t) {
            return def;
        }
    }
}
