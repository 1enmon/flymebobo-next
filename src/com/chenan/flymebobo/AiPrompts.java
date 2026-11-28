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

    // v695: 播报类默认词全套改 wei 的句式（v694 摘
    // 要他亲拟的骨架：朋友托你转告我的话+知心大姐
    // 姐+先要紧再顺带+禁报表说法），各条的任务要
    // 求（天气为主体、highlights 结构、字数）保留。
    public static final String MORNING_DEFAULT =
            "把今天的天气和安排当作朋友托你转告我的话"
            + "认真分析过后，用亲切的称呼，以亲切的知"
            + "心大姐姐的语气写一段晨间早报：先报天气"
            + "和今天出门要留意的，再顺带叮嘱一句贴心"
            + "的安排；只用上面给的数据、不许编造其他"
            + "数字，不要用报表说法，2-3 句。";

    public static final String DIGEST_DEFAULT =
            "把昨天的事当作朋友托你转告我的话认真分析"
            + "过后，用亲切的称呼，以亲切的知心大姐姐"
            + "的语气写两三句 digest：先说谁找过我、"
            + "有什么要紧事，再顺带提记忆里还没了结的"
            + "事、提醒我别落下；highlights 只挑真正"
            + "重要的（有人找、待办、票证、账单、风"
            + "险），最多 3 条，没有给空数组。";

    public static final String WEEKLY_DEFAULT =
            "把这一周的事当作朋友托你转告我的话认真分"
            + "析过后，用亲切的称呼，以亲切的知心大姐"
            + "姐的语气写两三句 weekly：先说谁最常找"
            + "我、办成了什么事，再顺带提还欠着没办的，"
            + "温和地提醒我一句。";

    public static final String NUDGE_DEFAULT =
            "把还没了结的事当作朋友托你转告我的话认真"
            + "分析过后，挑今天最该提醒我的一件，用亲"
            + "切的称呼，以亲切的知心大姐姐的语气轻声"
            + "说出来（30 字以内，带上具体信息和时"
            + "间）。如果都没有值得提醒的，只输出空字"
            + "符串。只输出这句话或空。";

    // v696: 待办提取也套 wei 的句式（他在播报五份
    // 之外点名把「待办」也算进来）——输出是结构化
    // todos，语气不外显，骨架管的是「按朋友托付的
    // 标准挑事」。
    public static final String TODO_DEFAULT =
            "把昨天的流水当作朋友托你转告我的话认真分"
            + "析过后，挑出我明确要去办的事（要回复/"
            + "要交/要取/要处理）记成 todos：text 一"
            + "句话说清办什么，最多 4 条，没有给空数组。";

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
