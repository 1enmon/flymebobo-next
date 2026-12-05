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
    public static final String KEY_TODAY = "aiTodayPrompt";
    public static final String KEY_TODO = "aiTodoPrompt";
    public static final String KEY_MEMORY = "aiMemoryPrompt";
    public static final String KEY_INFO = "aiInfoPrompt";
    public static final String KEY_MANUAL = "aiManualPrompt";
    public static final String KEY_LYRIC = "aiLyricPrompt";

    // v1032: 标签体系重新设计落地（预览定稿
    // tags-redesign-preview.html，wei 点头）——
    // 18 类按钱/路/人/事/乐五域组织 + normal 普
    // 通成正经标（wei 点定：无标就叫普通，AI 明
    // 确打、面板挂 chip）；important 取消，改为
    // 判断顺序里的横切规则（先判风险、再判分
    // 类）；travel 拆出 ticket 票务、bill 拆出
    // money 财务、job 并入 work、video 改名
    // media 娱乐、suspect 改名 risk 风险，新增
    // shop 购物与 system 系统。每标边界与易混
    // 对分界线照预览逐标详解写死在本默认里；
    // NS 打标提示词的代码拼接段另有不可改的边
    // 界兜底（外卖/快递、票务/出行、财务/账单、
    // 风险优先、普通兜底）。
    public static final String TAGS_DEFAULT =
            "tag 定义：risk=风险（疑似诈骗、钓鱼、"
            + "账户异常或被盗、资金风险警告，优先级"
            + "最高）；social=社交（私人私聊群聊、@、"
            + "点赞评论回复，发信方是人不是机构）；"
            + "work=工作（会议、审批、排班、工作群，"
            + "以及招聘求职：职位、HR、面试）；"
            + "takeout=外卖（餐饮点餐、骑手取餐送餐、"
            + "订单送达，这一顿饭的全周期）；express="
            + "快递（包裹物流：揽收、派送、签收、运单"
            + "号、待取件，含非餐饮即时配送）；ticket="
            + "票务（一张票或订单成立：火车票、机票、"
            + "电影票、演出票、酒店订单的出票、改签、"
            + "退票确认）；travel=出行（人在路上的动"
            + "态：打车进度、航班动态、晚点、检票登机"
            + "提醒）；money=财务（钱已经动了：工资到"
            + "账、转账收支、消费扣款、退款到账、余额"
            + "变动）；bill=账单（该交钱了：还款提醒、"
            + "水电物业话费、续费预告，有金额和截止日、"
            + "等你处理）；shop=购物（电商订单本身的事"
            + "务：下单确认、你关注的商品降价、售后退"
            + "换货进度）；promo=促销（面向所有人的营"
            + "销广播，与你没有具体事务）；life=生活"
            + "（居住与公共服务：物业通知、停水停电、"
            + "社区公告、政务提醒）；health=健康（挂号"
            + "就诊、体检报告、医保结算、运动健康、吃"
            + "药提醒）；study=学习（学校通知、课程更"
            + "新、作业考试、培训打卡）；media=娱乐"
            + "（追剧更新、主播开播、视频音乐上新推"
            + "荐，点开为了消遣）；game=游戏（游戏内"
            + "事务：版本更新、活动、体力提醒、公会消"
            + "息）；news=资讯（新闻快讯、公众号文章，"
            + "看完为了知道事）；system=系统（系统或"
            + "应用更新、存储电量告警、无异常的例行安"
            + "全提醒、备份同步状态）；normal=普通"
            + "（哪类都不沾的一般通知，明确打这个，不"
            + "要硬塞进别的类）。判断顺序：先看有没有"
            + "风险信号——有就打 risk，压过一切分类；"
            + "再按内容分类。每条都要给 tag，只能选"
            + "一个最贴切的。易混分界：运的是这一顿"
            + "饭打 takeout、包裹打 express；钱已动"
            + "打 money、该交钱打 bill；出票改签退票"
            + "打 ticket、行程动态打 travel；指向你"
            + "的订单和关注打 shop、面向所有人的广播"
            + "打 promo。";

    // v1032: 上一版（v1031 及以前）的打标默认原
    // 文，仅供存量比对清除用（见
    // migrateTagsDefault），不再作生成默认。
    private static final String OLD_TAGS_DEFAULT =
            "tag 定义：suspect=疑似诈骗或账户风险；"
            + "important=重要事务（别错过的要紧事）；"
            + "promo=促销广告营销；express=快递包裹"
            + "物流（派送、签收、运单号、待取件）；"
            + "takeout=外卖餐饮（点餐、骑手取餐送餐、"
            + "订单送达）；travel=出行行程（火车航班打车）；"
            + "bill=账单缴费、账户变动、还款；social="
            + "社交聊天与互动（私聊群聊、点赞@）；"
            + "work=工作办公（会议审批工作群）；life="
            + "生活服务（物业、生活提醒）；job="
            + "招聘求职（职位、HR、面试）；news=新闻"
            + "资讯；video=视频娱乐更新开播；game=游戏"
            + "活动与提醒；health=健康运动；study=学习"
            + "教育（课程打卡考试）；none=普通。每条"
            + "都要给 tag，只能选一个最贴切的。";

    // v700: 其余五份套摘要定稿的句式（wei 23:12
    // 「其他也改成类似的」）：「当作你转告我的话」
    // +亲切称呼+知心大姐姐，先要紧再顺带，各条任
    // 务要求（天气为主体/highlights 结构/字数/
    // todos 格式）保留。
    // v1008: wei 定四件事——① 称呼不加要求：六
    // 份「对你说话的」（含 NS 里的摘要）摘掉「用
    // 亲切的称呼，」那句；② 每份加禁令：不要用
    // 「最要紧的是」之类强调重要性的说法、有事
    // 直接说事；③ 分析落点对齐：带「认真分析过
    // 后」的四份（早报/回顾/周总结/主动提醒，
    // 摘要在 NS 同步）加逐条分析内容与目的、落
    // 到目的上不只复述原文；心语无「分析」表述
    // 不加；④ 「亲切」修饰全摘：五处「以亲切的
    // 知心大姐姐的语气」去掉「亲切的」，人设称
    // 谓「知心大姐姐」保留。各条任务要求不动。
    public static final String MORNING_DEFAULT =
            "把今天的天气和安排当作你转告我的话认真分"
            + "析过后，先把安排逐条分析：内容是什么、"
            + "目的是要办什么事，叮嘱落到要办的事上、"
            + "不要只复述原文；再以知心大姐姐的"
            + "语气写一段晨间早报：先报天气和今天"
            + "出门要留意的，再顺带叮嘱一句贴心的安排；"
            + "只用上面给的数据、不许编造其他数字，不"
            + "要用报表说法，也不要用「最要紧的是」之"
            + "类强调重要性的说法，有事直接说事，2-3"
            + " 句。只输出正文，不要 JSON、不要代码块。";

    public static final String DIGEST_DEFAULT =
            "把昨天的事当作你转告我的话认真分析过后，"
            + "先逐条分析：内容是什么、目的是想让你做"
            + "什么；写的时候落到目的上，不要只复述原"
            + "文。再以知心大姐姐的语气"
            + "写两三句 digest：先说谁找过我、有什么"
            + "要紧事，再顺带提记忆里还没了结的事、提"
            + "醒我别落下；不要用「最要紧的是」之类强"
            + "调重要性的说法，有事直接说事；"
            + "highlights 只挑真正重要的"
            + "（有人找、待办、票证、账单、风险），最"
            + "多 3 条，没有给空数组。";

    public static final String WEEKLY_DEFAULT =
            "把这一周的事当作你转告我的话认真分析过"
            + "后，先逐条分析：内容是什么、目的是想让"
            + "你做什么；写的时候落到目的上，不要只复"
            + "述原文。再以知心大姐姐的"
            + "语气写两三句 weekly：先说谁最常找我、"
            + "办成了什么事，再顺带提还欠着没办的，温"
            + "和地提醒我一句；不要用「最要紧的是」之"
            + "类强调重要性的说法，有事直接说事。";

    public static final String NUDGE_DEFAULT =
            "把还没了结的事当作你转告我的话认真分析过"
            + "后，先逐条分析：内容是什么、目的是想让"
            + "你做什么；再挑今天最该提醒我的一件，以"
            + "知心大姐姐的语气轻声说出来"
            + "（30 字以内，带上具体信息和时间），不"
            + "要用「最要紧的是」之类强调重要性的说法，"
            + "有事直接说事。如"
            + "果都没有值得提醒的，只输出空字符串。只"
            + "输出这句话或空，不要 JSON、不要代码块。";

    // v735: 今日卡「今日心语」——摘要为主料揉今日
    // 上下文（天气/行程/待取/收纳概况/时段）。
    // v788: wei 改定方向——心语是「想到什么就说
    // 什么」，不挑最要紧、不结构化；素材同步放宽
    // 到联网搜来的新鲜事（新闻/新歌/影视，见
    // NotificationService.fetchTodayFreshNews）。
    public static final String TODAY_DEFAULT =
            "看看今天的天气、安排和这些通知，也瞅瞅最"
            + "近的新鲜事——新闻、新歌、新剧、新片都"
            + "行，像忽然想到什么似的，"
            + "以一个喜欢和你聊天的知心邻家大姐姐的语"
            + "气随口对我说一句话：想"
            + "到什么就说什么，可以是提醒、叮咛、感慨，"
            + "也可以是关心我吃没吃饭、喝没喝水这类小"
            + "事，或者就是一句闲话，不用挑最重要的，"
            + "不用面面俱到。不许编造没给你的事，不要"
            + "用「最要紧的是」之类强调重要性的说法，"
            + "40字以内，只输出这一句，不要JSON、不要"
            + "代码块、不要引号。";

    public static final String TODO_DEFAULT =
            "把昨天的流水当作你转告我的话认真分析过"
            + "后，挑出我明确要去办的事（要回复/要交/"
            + "要取/要处理）记成 todos：text 一句话"
            + "说清办什么，最多 4 条，没有给空数组。";

    public static final String MEMORY_DEFAULT =
            "pending 只留还没了结、值得日后提醒的事"
            + "（有人找没回、快递待取、将到的行程/账"
            + "单/停水停电），办完的、超过 3 天没下文"
            + "的删掉；people 记常联系的人——从消息类"
            + "通知的发送者与出现频率归纳关系或来由，"
            + "写成「名字 · 一句来由」的短句（如「妈"
            + "妈 · 有事多半发微信语音」），只记反复出"
            + "现的，不许凭一条通知编关系；habits 记"
            + "长期习惯，places 记家和常去的地方（结"
            + "合补充事实与通知里的地址），daily 记日"
            + "常节奏（出门/回家时间、每周固定安排）；"
            + "没有新发现就保留原来的，不许编造；每组"
            + "最多 8 条。";

    public static final String INFO_DEFAULT =
            "kind 定义：train=火车票/高铁票，flight="
            + "机票/航班，courier=快递物流，bill=信用"
            + "卡账单，movie=电影票，show=演出票，"
            + "bus=汽车票，ticket=景点/展览/赛事门"
            + "票，meeting=会议邀请/会议通知，都不是"
            + "填 none。"
            + "title 格式：火车"
            + "票「车次 次 · 出发站 → 到达站」；机票"
            + "「航班号 · 出发 → 到达」；快递「公司 · "
            + "单号 xxx」；账单「信用卡账单 ¥金额」；"
            + "电影票「《片名》」；演出票「《演出"
            + "名》」；汽车票「班次 · 出发站 → 到达"
            + "站」；门票「门票名称」；会议「会议主"
            + "题」。"
            + "sub 放日期时间、座位、检票口等要点"
            + "（40 字内；电影票放开场时间、影院、影"
            + "厅、座位；演出票放开演时间、场馆、座"
            + "位；汽车票放发车时间、座位；门票放入"
            + "园日期时间、地点、份数；会议放开始时"
            + "间、地点、发起人）。event 是发车/起飞/账单到"
            + "期/电影开场/演出开演/汽车发车/门票入"
            + "园/会议开始时间，没有填空字符串。带核对标记的："
            + "本地识别正确就保持 kind 并补全字段；明"
            + "显不对就改成正确 kind 或 none。";

    public static final String MANUAL_DEFAULT =
            "kind 定义：train=火车票/高铁票订单，"
            + "flight=机票/航班订单，courier=快递物流，"
            + "bill=信用卡账单，movie=电影票订单，"
            + "show=演出票订单，bus=汽车票订单，"
            + "ticket=景点/展览/赛事门票订单，"
            + "meeting=会议邀请/会议通知，"
            + "code=含取件码或取餐码"
            + "（且不属于上面九类），都不是填 none。"
            + "验证码、校验码、动态码不算 code，填 none。";

    public static final String LYRIC_DEFAULT =
            "只输出歌词，每行一句，不要解释、不要标题、"
            + "不要标注主歌/副歌等段落名。不确定或不知"
            + "道这首歌就只回复：不知道";

    // v1008: 上一版（v1007 及以前）的六份说话组
    // 默认原文，仅供存量比对清除用（见
    // migrateSpeakingDefaults），不再作生成默认。
    private static final String OLD_SUMMARY_DEFAULT =
            "把这些通知当作你转告我的话认真分析过后,"
            + "用亲切的称呼，以亲切的知心大姐姐的语气"
            + "写一句摘要:先说最要紧的一件,再顺带提其"
            + "余的;不要用「共X条」「通知包括」这类报"
            + "表说法,40字以内。";

    private static final String OLD_MORNING_DEFAULT =
            "把今天的天气和安排当作你转告我的话认真分"
            + "析过后，用亲切的称呼，以亲切的知心大姐"
            + "姐的语气写一段晨间早报：先报天气和今天"
            + "出门要留意的，再顺带叮嘱一句贴心的安排；"
            + "只用上面给的数据、不许编造其他数字，不"
            + "要用报表说法，2-3 句。只输出正文，不要"
            + " JSON、不要代码块。";

    private static final String OLD_DIGEST_DEFAULT =
            "把昨天的事当作你转告我的话认真分析过后，"
            + "用亲切的称呼，以亲切的知心大姐姐的语气"
            + "写两三句 digest：先说谁找过我、有什么"
            + "要紧事，再顺带提记忆里还没了结的事、提"
            + "醒我别落下；highlights 只挑真正重要的"
            + "（有人找、待办、票证、账单、风险），最"
            + "多 3 条，没有给空数组。";

    private static final String OLD_WEEKLY_DEFAULT =
            "把这一周的事当作你转告我的话认真分析过"
            + "后，用亲切的称呼，以亲切的知心大姐姐的"
            + "语气写两三句 weekly：先说谁最常找我、"
            + "办成了什么事，再顺带提还欠着没办的，温"
            + "和地提醒我一句。";

    private static final String OLD_NUDGE_DEFAULT =
            "把还没了结的事当作你转告我的话认真分析过"
            + "后，挑今天最该提醒我的一件，用亲切的称"
            + "呼，以亲切的知心大姐姐的语气轻声说出来"
            + "（30 字以内，带上具体信息和时间）。如"
            + "果都没有值得提醒的，只输出空字符串。只"
            + "输出这句话或空，不要 JSON、不要代码块。";

    private static final String OLD_TODAY_DEFAULT =
            "看看今天的天气、安排和这些通知，也瞅瞅最"
            + "近的新鲜事——新闻、新歌、新剧、新片都"
            + "行，像忽然想到什么似的，用亲切的称呼，"
            + "以一个喜欢和你聊天的知心邻家大姐姐的语"
            + "气随口对我说一句话：想"
            + "到什么就说什么，可以是提醒、叮咛、感慨，"
            + "也可以是关心我吃没吃饭、喝没喝水这类小"
            + "事，或者就是一句闲话，不用挑最重要的，"
            + "不用面面俱到。不许编造没给你的事，40字以"
            + "内，只输出这一句，不要JSON、不要代码块、"
            + "不要引号。";

    /** v1008 一次性迁移（wei 定，仅本版）：说话
     * 组六个键的存量值若与旧默认一字不差（trim
     * 后比对），说明没被亲手改过，清掉该键让新
     * 默认生效；与旧默认不同的（亲手改过的自定
     * 义）原样保留。干活组键不碰。跑完在同一
     * prefs 落 aiPromptDefaultsRev=1008，此后直
     * 接返回 0。返回清掉的键数。 */
    public static int migrateSpeakingDefaults(
            Context ctx) {
        int cleared = 0;
        try {
            SharedPreferences p = ctx.getSharedPreferences(
                    PREFS, Context.MODE_PRIVATE);
            if (p.getInt("aiPromptDefaultsRev", 0)
                    >= 1008) {
                return 0;
            }
            String[][] pairs = {
                    {KEY_SUMMARY, OLD_SUMMARY_DEFAULT},
                    {KEY_MORNING, OLD_MORNING_DEFAULT},
                    {KEY_DIGEST, OLD_DIGEST_DEFAULT},
                    {KEY_WEEKLY, OLD_WEEKLY_DEFAULT},
                    {KEY_NUDGE, OLD_NUDGE_DEFAULT},
                    {KEY_TODAY, OLD_TODAY_DEFAULT},
            };
            SharedPreferences.Editor e = p.edit();
            for (String[] pair : pairs) {
                String v = p.getString(pair[0], null);
                if (v != null && v.trim().equals(
                        pair[1].trim())) {
                    e.remove(pair[0]);
                    cleared++;
                }
            }
            e.putInt("aiPromptDefaultsRev", 1008);
            e.apply();
        } catch (Throwable t) {
            return cleared;
        }
        return cleared;
    }

    /** v1032 一次性迁移（标签体系换代）：打标词
     * （KEY_TAGS）的存量值若与 v1031 旧默认一字
     * 不差（trim 后比对），说明没被亲手改过，清
     * 掉该键让新默认（18+1 新表）生效；亲手改过
     * 的自定义原样保留——它产出的旧 key 由 NS 解
     * 析端的映射垫片兜底（suspect→risk 等、未知
     * 归普通）。与 migrateSpeakingDefaults 共用
     * aiPromptDefaultsRev 标记，升到 1032 后不再
     * 重复跑。返回清掉的键数（0 或 1）。 */
    public static int migrateTagsDefault(
            Context ctx) {
        int cleared = 0;
        try {
            SharedPreferences p = ctx.getSharedPreferences(
                    PREFS, Context.MODE_PRIVATE);
            if (p.getInt("aiPromptDefaultsRev", 0)
                    >= 1032) {
                return 0;
            }
            String v = p.getString(KEY_TAGS, null);
            SharedPreferences.Editor e = p.edit();
            if (v != null && v.trim().equals(
                    OLD_TAGS_DEFAULT.trim())) {
                e.remove(KEY_TAGS);
                cleared = 1;
            }
            e.putInt("aiPromptDefaultsRev", 1032);
            e.apply();
        } catch (Throwable t) {
            return cleared;
        }
        return cleared;
    }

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
