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
    public static final String KEY_DIGEST = "aiDigestPrompt";
    public static final String KEY_WEEKLY = "aiWeeklyPrompt";
    public static final String KEY_NUDGE = "aiNudgePrompt";
    // v1143 / 2.6.0: 心语与主动提醒合并为一个引擎
    // （wei 终定：对用户只以「心语」一个名头出
    // 现）——本键是合并引擎的主词：场景触发与闲
    // 时闲话共用一份，模式由触发源决定（有由头
    // 走场景判断、没由头走闲话本性不套分析框
    // 架）；原主动提醒/今日心语/下班等词条降为
    // 场景简报（brief），只作素材说明、生成归主
    // 词一处。
    public static final String KEY_XINYU =
            "aiXinyuPrompt";
    public static final String KEY_DEPART =
            "aiDepartPrompt";
    public static final String KEY_CARE =
            "aiCarePrompt";
    public static final String KEY_MEAL =
            "aiMealPrompt";
    public static final String KEY_COMMUTE =
            "aiCommutePrompt";
    public static final String KEY_BEDTIME =
            "aiBedtimePrompt";
    public static final String KEY_LEISURE =
            "aiLeisurePrompt";
    // v1141: 下班提前提醒——治理上并入主动提醒
    // （开关从属 aiNudge、生成走说话组谱系），本
    // 键是它自己的指令段，素材（通常下班时间 /
    // 待办 / 今日安排 / 在司时长 / 回家路况）由
    // 代码拼接，改词改不坏口径。
    public static final String KEY_WORKOFF =
            "aiWorkOffPrompt";
    public static final String KEY_TODAY = "aiTodayPrompt";
    public static final String KEY_TODO = "aiTodoPrompt";
    public static final String KEY_MEMORY = "aiMemoryPrompt";
    public static final String KEY_INFO = "aiInfoPrompt";
    public static final String KEY_MANUAL = "aiManualPrompt";
    public static final String KEY_LYRIC = "aiLyricPrompt";
    // v1099: 恶劣天气预警（新键，此前无旧默认，不
    // 存在存量迁移问题——migrateSpeakingDefaults /
    // migrateTagsDefault 都不碰它；用户没改过时
    // AiPrompts.get 直接回 SEVERE_WX_DEFAULT，改
    // 过的存本键、原样尊重）。
    public static final String KEY_SEVERE_WX =
            "aiSevereWxPrompt";

    // v1248: 到家问候现编句（主词 XINYU 的到家
    // 分支独立成键，提示词页可单独改；生成仍走
    // FN_XINYU 行）、待办 AI 生成档简报（todo
    // 场景的简报键，见 sceneBriefKey）。
    public static final String KEY_HOME_GREET =
            "aiHomeGreetPrompt";
    public static final String KEY_TODOAI =
            "aiTodoAiPrompt";

    // v1262: 天气预报 AI 推荐提示词（wei 2026-12-15
    // 04:17–04:18 定）——单独一键，仿心语提示词简
    // 报键，走场景心语的取数口与分流（心语通道
    // FN_XINYU），不另起一套 AI 通道。两处用：①
    // 早上/手动天气预报的推荐单问（素材 = 今天＋
    // 明天街道级天气＋明天第一件事）；② 睡前提醒
    // 那句（追加进睡前提示词）。AI 只给一句推荐、
    // 不编造天气数字（数字以素材里给出的为准）。
    public static final String KEY_WX_ADVICE =
            "aiWxAdvicePrompt";

    // v1268: 播报润色提示词（wei 2026-12-15 07:44–07:52
    // 定）——固定模板播报开了心语 AI 就先交心语写一句
    // 再念，没开 AI 就念本地模板。两键：提醒类（票务
    // 倒数/充电/存储/久屏）与通知播报（只改报的方
    // 式，消息内容一字不改）。走场景心语通道
    // FN_XINYU，不另起 AI 通道、不新增开关。
    public static final String KEY_POLISH_REMIND =
            "aiPolishRemindPrompt";
    public static final String KEY_POLISH_NOTIF =
            "aiPolishNotifPrompt";

    // v1254: 10 条新功能场景简报键（wei 2026-12-14
    // 定「全部都加」）——每条一个简报键，与
    // KEY_DEPART / KEY_CARE … 同族；场景 id 见
    // XinyuCls.NEW_IDS。v1257: 12 条并入场景心语
    // （wei 2026-12-15 定），每条 aiCls_<场景 id>
    // 开关已撤、由场景心语 aiCls_scene 统一管理，
    // 简报键与取数口留着、走场景心语那条线。
    public static final String KEY_LISTEN =
            "aiListenPrompt";
    public static final String KEY_RESTOCK =
            "aiRestockPrompt";
    public static final String KEY_GOWORK =
            "aiGoWorkPrompt";
    public static final String KEY_MEDS =
            "aiMedsPrompt";
    public static final String KEY_WEEKEND =
            "aiWeekendPrompt";
    public static final String KEY_PAYDAY =
            "aiPaydayPrompt";
    public static final String KEY_SHOP_ARRIVE =
            "aiShopArrivePrompt";
    public static final String KEY_SIT_LONG =
            "aiSitLongPrompt";
    public static final String KEY_SHOP_VISIT =
            "aiShopVisitPrompt";
    public static final String KEY_RELAY =
            "aiRelayPrompt";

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
            + "要硬塞进别的类）。多标签（wei 定，交给"
            + "AI 辨别）：一条通知可同时涉及多类就同"
            + "时打多枚、并列显示，有几个挂几个、"
            + "不设枚数上限、按相关度降序——如社交带风险"
            + "信号打 social+risk 两枚，快递又涉风险"
            + "又涉账单打 express+risk+bill 三枚；只"
            + "沾一类才一枚。风险信号有就必打 risk，"
            + "但 risk 可与其它类并列、不压掉其它类。"
            + "易混分界：运的是这一顿"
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
"把还没了结的事当作你转告我的话认真分析过后，先逐条分析：内容是什么、目的是想让你做什么；"
            + "再挑今天最该提醒我的一件，以知心大姐姐的语气轻声说出来（30字以内，带上具体信息和时间）"
            + "，不要用「最要紧的是」之类强调重要性的说法，有事直接说事。如果都没有值得提醒的，"
            + "只输出空字符串。只输出这句话或空，不要 JSON、不要代码块。记忆取用口径（只认已转正条目）"
            + "：巡检只读日常·作息、习惯·常点/常听、位置·家；待办、支出/收入、按人各档一律不读，"
            + "巡检不点名、不催待办。";

    // v1141: 下班提前提醒默认词（说话组，与主动
    // 提醒同谱系：知心大姐姐、先分析再挑一件、
    // 没值得说的就沉默）。素材由 NS 代码拼接
    // （通常下班时间与近期范围 / 今天到公司时
    // 间 / 已在司时长 / 未了结待办 / 今日接下来
    // 的安排 / 回家路况结论），词里只管判断与
    // 说法：何时开口、挑哪件、怎么说全在这里
    // 定；路况只许照素材说、没给不许编。
    public static final String WORKOFF_DEFAULT =
"把这些下班前的素材当作你转告我的话认真分析过后，挑此刻最值得说的一件，以知心大姐姐的语气轻声说出来（40字以内）"
            + "：可以是还没了结的事、今晚或明天一早的安排，或者说说回家路上的情况；不要用「最要紧的是」之类强调重要性的说法，"
            + "有事直接说事。路况只许照给你的素材说，没给就不许提、更不许编。如果还没到该开口的时候、"
            + "或者都没有值得说的，只输出空字符串。只输出这句话或空，不要 JSON、不要代码块。"
            + "记忆取用口径（只认已转正条目）：下班提醒只读位置·公司、日常·出行/饮食、习惯·常点/常听、"
            + "按人·家人；待办、支出/收入、位置·家不读。";

    // v1143: 心语引擎主词（合并版）——两种模式在
    // 词里分开写死：有由头（场景触发）先分析素材
    // 再挑一件；没由头（闲时）保留心语本性——想
    // 到什么说什么、不套分析框架（2026-12-04
    // wei 定版：心语不要分析框架，合并不得冲
    // 掉）。调用方在素材头注明模式，词只管判断
    // 与说法；没给的事实一律不许编。
    public static final String XINYU_DEFAULT =
            "你是一个贴身的生活管家，看着他的日子过日子。先看清这次叫醒你的由头：\n"
            + "【有由头时】把素材当作你转告我的话认真分析过后，先逐条分析：内容是什么、目的是想让你做"
            + "什么；再挑此刻最值得说的一件，以知心大姐姐的语气轻声说出来（40字以内，带上素材里的具体"
            + "信息和时间）。时效性的事（赶时间、到期、续费）优先于生活关心。\n"
            + "【没由头时】就放开像平时聊天那样，想到什么说什么：叮咛、感慨、闲话、关心吃没吃饭喝没喝水、"
            + "新鲜事都行，不用挑最重要的、不用分析、不用面面俱到，像忽然想起来似的随口一句（40字以内）。\n"
            + "两种模式都守：不要用「最要紧的是」之类强调重要性的说法，有事直接说事；素材没给的数字、店名、"
            + "评分、路况、关系结论一律不许编。如果此刻不适合开口、或者都没有值得说的，只输出空字符串。"
            + "只输出这句话或空，不要 JSON、不要代码块。记忆取用口径：素材里的记忆条目都已按新记忆本七大类"
            + "加小类分好、只认已转正条目，暂定条目不在素材里；场景心语读全素材：天气、日程、通知、记忆本、"
            + "关系素材、场景素材都读一遍、有全貌，不只读场景素材那一份；读全不等于每样都得写进话里，不许把"
            + "所有素材硬塞进每一句，用上的才写；金额一律不进语音，支出/收入只字不提；"
            + "位置只读地名、不读坐标。铁规矩：写话要清楚明白，提到什么就写明是什么，不许写得模模糊糊；"
            + "话里一旦提到某样东西，就必须写明素材里给的具体名字（歌名、店名、东西名、游戏/App 名），"
            + "不许用「常玩的那个」「那家店」这类含糊说法。新功能十条场景各按自己的简报取数，简报只管挑事偏好、不收窄读什么。"
            + "喜好学习：素材里的习惯记录不只记名字——要从常买/常点/常听/常看/常玩/常用APP 里学出喜好/风格再按风格推荐"
            + "（同风格里没听过/买过/看过的也可以推），推的写明具体名字；喜好分衣食住行娱乐五大类（固定五个，不开新大类），"
            + "身体与健康、天气季节适配、消费节奏、宠物全周期、学习与日常状态、手机数码都按归属并进五大类里，不另立补充类。"
            + "自我学习和自我优化就是一个东西：自我补充不完善的——从行为里学出记忆点、从反馈（有用/没用/别再提）里调整推荐，"
            + "自己发现没注意到的缺口、在五大类下补小类（不开新大类）；小类按记忆本「我的喜好」里每类六小项来。";

    // v1143: 场景简报（brief）——只说明这个场景
    // 的素材是什么、挑事的偏好；判断与说法归主
    // 词。用户改词改的是简报，主词兜底不乱。
    public static final String DEPART_DEFAULT =
            "场景简报·出门：他刚要出门。素材里有今日"
            + "天气、去公司的路况、上午第一个安排——"
            + "挑最要紧的一件叮嘱（要下雨带伞、降温加"
            + "衣、路上堵早点走、安排别迟到），别几件"
            + "全念。";
    public static final String CARE_DEFAULT =
            "场景简报·在司关心：他在公司坐了挺久了。"
            + "从喝水、起来走走、看看远处歇眼睛里挑一"
            + "件最自然的说，别像打卡提醒。";
    public static final String MEAL_DEFAULT =
            "场景简报·吃饭：到他平常的饭点了，他还没"
            + "去吃。喊他去吃饭；素材里若有附近的店，"
            + "只许照素材提店名、距离和评分，不许编口"
            + "味、招牌菜这类素材没说的。";
    public static final String COMMUTE_DEFAULT =
            "场景简报·回家路上：他已经下班在路上了。"
            + "素材里有没了结的事和明天最早的安排，挑"
            + "一件轻轻提，别让他路上还焦虑。";
    public static final String BEDTIME_DEFAULT =
            "场景简报·睡前：夜里了，他在家。素材里有"
            + "明天天气和明天第一件事，挑一件一句收"
            + "尾，像道晚安那样，别罗列。";
    public static final String LEISURE_DEFAULT =
            "场景简报·附近推荐：素材里有附近好玩的地"
            + "方，只许照素材提名字、距离、评分，挑一"
            + "家最顺路的随口提，像朋友安利，别像广"
            + "告。";

    // v735: 今日卡「今日心语」——摘要为主料揉今日
    // 上下文（天气/行程/待取/收纳概况/时段）。
    // v788: wei 改定方向——心语是「想到什么就说
    // 什么」，不挑最要紧、不结构化；素材同步放宽
    // 到联网搜来的新鲜事（新闻/新歌/影视，见
    // NotificationService.fetchTodayFreshNews）。
    public static final String TODAY_DEFAULT =
"看看今天的天气、安排和这些通知，也瞅瞅最近的新鲜事——新闻、新歌、新剧、新片都行，"
            + "像忽然想到什么似的，以一个喜欢和你聊天的知心邻家大姐姐的语气随口对我说一句话："
            + "想到什么就说什么，可以是提醒、叮咛、感慨，也可以是关心我吃没吃饭、喝没喝水这类小事，"
            + "或者就是一句闲话，不用挑最重要的，不用面面俱到。不许编造没给你的事，不要用「最要紧的是」之类强调重要性的说法，"
            + "40字以内，只输出这一句，不要JSON、不要代码块、不要引号。记忆取用口径（只认已转正条目）"
            + "：闲聊素材最宽——按人读家人/朋友/同学/同事，日常读作息/饮食/运动/出行/健康，"
            + "习惯读常买/常点/常听/常看/常玩/常用APP，位置读常去的店/常去的休闲地；待办与支出/收入金额不进闲话，"
            + "按人·仅出现过一次的人、位置·其他地点不读；联网新鲜事只在闲话线，素材里没给新鲜事就不提；"
            + "位置只读地名、不读坐标。铁规矩：读全素材、有全貌，但不是读到的每样都得写进话里，用上的才写；"
            + "写就写明具体是哪个（歌名、店名、东西名、游戏/App 名），不许用「常玩的那个」「那家店」这类含糊说法，"
            + "写话要清楚明白、不许模模糊糊。「起来走走、看看风景」这类内容尤其放今日闲话里说。"
            + "喜好学习：从习惯记录里学风格（曲风/歌手/口味/价位），按风格推同类里没听过/没买过/没看过的，写明具体名字；"
            + "喜好分衣食住行娱乐五大类（固定五个），身体与健康等六项按归属并进五大类，不另立补充类。"
            + "自我学习和自我优化就是一个东西：自我补充不完善的——从行为里学出记忆点、从反馈（有用/没用/别再提）里调整推荐，"
            + "自己发现没注意到的缺口、在五大类下补小类（不开新大类）；小类按记忆本「我的喜好」里每类六小项来。";

    public static final String TODO_DEFAULT =
            "把昨天的流水当作你转告我的话认真分析过"
            + "后，挑出我明确要去办的事（要回复/要交/"
            + "要取/要处理/要转告给某人）记成 todos：text 一句话"
            + "说清办什么，最多 4 条，没有给空数组。";

    public static final String MEMORY_DEFAULT =
"按新记忆本七大类加小类整理记忆，输出新条目时每个条目都要带 sub 小类字段；"
            + "七个大类是：按人/习惯/位置/日常/待办（pending 仍记还没了结、值得日后提醒的事）"
            + "/支出/收入。按人六档：家人/朋友/同学/同事/商家服务/仅出现过一次的人（只出现过一次、"
            + "关系没定的进这一档，出现第二次且有往来时再改上面五档）；习惯六档：常买/常点/常听/常看/常玩/常用APP——常买是重复买的东西（美团点外卖付款/接单/送达归常买，"
            + "标题只留关键信息、无金额，金额拆去支出账）、常买记购买周期（如几天一买）、常买按买的什么分衣/食/住（外套进衣、食材进食、抽纸进住）、常点写成「常点某某家」、常听是常听的歌/播客/电台、"
            + "常看是常看的电影电视剧（记类型/导演/演员）、"
            + "常玩只记游戏类、常用APP记非游戏的高频工具类应用；「常去」不占习惯档，常去的地方记位置类；"
            + "喜好层：习惯记录要学出喜好/风格再按风格推荐，喜好分衣食住行娱乐五大类（固定五个，不开新大类），每类六个小项；"
            + "每类六小项是：衣（常买品牌、价位、穿衣风格、尺码身材、天气季节适配、洗护偏好）、食（常点店、爱吃的菜与口味、常买食材零食、菜系、消费节奏、健康饮食）、住（常住区域、住宿价位与类型、家居用品、补货周期、宠物全周期、身体与健康）、行（常去的地方、出行方式、常走路线、通勤时间、票务偏好、学习与日常状态）、娱乐（常听、常玩、常看、常用 App、收藏、手机数码）；"
            + "身体与健康、天气季节适配、消费节奏、宠物全周期、学习与日常状态、手机数码都按归属并进五大类，不另立补充类；"
            + "写条目也要写明具体名字（店名、歌名、东西名、游戏/App 名），不许写「常玩的那个」「那家店」这类含糊说法；"
            + "自我学习和自我优化就是一个东西：自我补充不完善的——从行为里学出记忆点、从反馈（有用/没用/别再提）里调整推荐，自己发现没注意到的缺口、在五大类下补小类（不开新大类）；"
            + "新东西不合现有小类的，在所属大类下补小类（五大类固定，不开新大类），归属不明的不硬归；"
            + "位置六档：家/公司/常去的店/常去的服务点/常去的休闲地/其他地点（家/公司只认手动设的点，"
            + "采样学到的不顶掉手动点；取件点记常去的服务点，取件码本身记待办·取件；位置只记地名、"
            + "不记坐标）；日常六档：作息/饮食/运动/出行/健康/其他日常（作息只认带时间的规律，"
            + "饮食只认吃相关的，运动只认运动相关的，出行认通勤路线与常坐的地铁/公交，健康认吃药/体检/喝水/看病提醒）"
            + "；待办六档：按人/有定时间/没定时间/暂定/取件/提醒（暂定优先：本地识别到、"
            + "AI 还没确认的先放暂定；确认后按取件>按人>有定时间>没定时间重分，提醒别人的事进提醒档；"
            + "有定时间再分今天/本周/更晚）；支出两维同存：渠道美团/微信/支付宝/银行卡/现金/线下扫码＋用途餐饮/出行/购物/生活/住房/医疗/娱乐/其他＋周期字段每月固定/一次性；"
            + "收入两维同存：类型工资/奖金/补贴/报销/退款/转账进账/其他收入＋渠道银行卡/微信/支付宝/现金。收入记发薪日（每月几号发）。"
            + "people 记常联系的人——从消息类通知的发送者与出现频率归纳关系或来由，"
            + "写成「名字 · 一句来由」的短句（如「妈妈 · 有事多半发微信语音」），只记反复出现的，"
            + "不许凭一条通知编关系；habits 记长期习惯，常点的外卖店记 habits、"
            + "写成「常点某某家」；places 只记家和常去的地方，只认补充事实里的位置采样与手动登记，"
            + "外卖/快递通知里的店名、商家名、收货地址不许进 places（点外卖是店来找他，"
            + "不是他去店里）；places 里若已有店名/商家/收货地址，那是记错了，走下面 forget 矫正移出、"
            + "改记 habits；daily 记日常节奏（出门/回家时间、每周固定安排）；"
            + "没有新发现就保留原来的，不许编造；铁规矩（v1157，wei 定）：已有的条目一条都不许删、"
            + "不许漏回，办完的、放久了的也照样原样带回，每组条数没有上限；只有当某条旧条目确实记错了（和新证据对不上）"
            + "才许动它——把它的 text 原文一字不差抄进输出的 forget 数组，再在对应组里写下改对的新条目；"
            + "除此之外，不许以任何理由让旧条目消失。";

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

    // v1099: 恶劣天气预警默认词（wei 逐字定稿）：
    // 只判真恶劣、没事回「无」、报过不重复；数据
    // 段（逐小时预报 + 已提醒账本）由 SevereWx 代
    // 码拼接，词里只管判断口径。
    public static final String SEVERE_WX_DEFAULT =
            "你只负责一件事：看接下来 24 小时的天气预报，判断有没有真正恶劣的天气。输入是逐小时预报（天气、"
            + "雨量、风速、温度），还会带上「已经提醒过的天气」记录。\n"
            + "只有这些才算：暴雨、暴雪、大风、雷暴、冰雹、24 小时内气温升降超过 10 度。普通的下雨、下雪、降温、阴天，都不算。\n"
            + "没有真正恶劣的天气，只回一个字：「无」。宁可不报，也不要拿普通天气来提醒。\n"
            + "已经提醒过的同一场天气（类型和时段对得上），也回「无」，绝不重复报；只有明显加重了，才可以再报一次。\n"
            + "要报的，写一句话：什么时候开始、是什么天气、有多强、持续到什么时候。40字以内，平实说，不夸张。只报最要紧的那一段。"
            + "记忆取用口径：只读位置·家/公司/常去的店与日常·出行，待办、支出/收入、按人各档不读；位置只读地名、不读坐标。";

    // v1248: 到家问候现编句（只读家/家人/作息/
    // 饮食/常点/常听；到家不催待办，金额不进语
    // 音；AI 关了走固定句「欢迎回家」，见
    // XinyuCls OFF_LINES）。
    public static final String HOME_GREET_DEFAULT =
"到家了，按情景现编一句问候：以知心大姐姐的语气轻声说一句（40字以内），带上时段与屋里/路上的真实情形，"
            + "不要用「最要紧的是」之类强调重要性的说法，有事直接说事。记忆取用口径（只认已转正条目）"
            + "：只读位置·家、按人·家人、日常·作息/饮食、习惯·常点/常听；待办、支出/收入、"
            + "位置·公司、按人·家人以外的档一律不读，到家不催待办；位置只读地名、不读坐标；"
            + "素材没给的不许编。如果此刻不适合开口，只输出空字符串。只输出这句话或空，不要 JSON、"
            + "不要代码块。";

    // v1248: 待办提醒·AI 生成档简报（todo 场景
    // 的简报键；取件待办配对位置·常去的服务点）。
    public static final String TODOAI_DEFAULT =
"把这条到期的待办当作你转告我的话认真分析过后，以知心大姐姐的语气轻声说出来（40字以内）"
            + "：自然说清办什么、为什么这时候提、截止什么时候；不要编完成状态，不要用「最要紧的是」之类强调重要性的说法，"
            + "有事直接说事。记忆取用口径（只认已转正条目）：待办六档按人/有定时间/没定时间/暂定/取件/提醒都可读，"
            + "取件待办配对位置·常去的服务点（驿站地址），按人待办认按人六档；习惯、日常、"
            + "支出/收入不读；位置只读地名、不读坐标。如果没有值得提醒的，只输出空字符串。"
            + "只输出这句话或空，不要 JSON、不要代码块。";

    // v1262: 天气预报 AI 推荐默认词——只给一句建
    // 议（带伞、加衣、防晒、错峰出门等），不编造天
    // 气数字（数字以素材里给出的为准）；没有天气
    // 素材就不给建议。提示词页可单独改。
    public static final String WX_ADVICE_DEFAULT =
            "天气预报推荐：再根据素材里给出的天气和"
            + "明天第一件事，给一句天气建议（带伞、加衣、"
            + "防晒、错峰出门等，只给建议、不编造天气数字，"
            + "天气数字以素材里给出的为准）；没有天气素材"
            + "就不给建议。只输出这一句，不要 JSON、不要"
            + "代码块。";

    // v1268: 播报润色默认词。提醒类：按素材事实自然
    // 说一句提醒（40 字以内），动词按种类说对（电
    // 影开场、演出开演、门票入场、火车/汽车发车、
    // 航班起飞、会议开会），数字（分钟/电量/存储/
    // 时长）以素材为准、不许编。通知类：按档位自然
    // 报出这条消息，应用名、标题、正文、说话人一字
    // 不改、全文照念，不能概括、不能缩短、不能总结、
    // 不能改写消息内容，只改报的方式；没内容可报就
    // 只输出空字符串。两键都只输出这一句，不要
    // JSON、不要代码块。
    public static final String POLISH_REMIND_DEFAULT =
            "播报润色（提醒）：素材里有这条提醒的事实（种"
            + "类、标题、还剩几分钟/当前电量/剩余存储/亮屏"
            + "时长）——按种类说对动词（电影开场、演出开演、"
            + "门票入场、火车/汽车发车、航班起飞、会议开会），"
            + "自然说一句提醒，像知心大姐姐轻声提醒一句"
            + "（40字以内）；数字以素材为准、不许编。只输"
            + "出这一句，不要 JSON、不要代码块。";
    public static final String POLISH_NOTIF_DEFAULT =
            "播报润色（通知）：素材里有应用名、标题、正文、"
            + "说话人、详细档位——按档位自然报出这条消息，"
            + "像知心大姐姐转告一句；应用名、标题、正文、"
            + "说话人一字不改、全文照念，不能概括、不能缩"
            + "短、不能总结、不能改写消息内容，只改报的方"
            + "式；没有值得报的内容只输出空字符串。只输出"
            + "这一句，不要 JSON、不要代码块。";

    // v1254: 10 条新功能场景简报默认词（方案 §四.2
    // 全文照抄，家法每条都守：知心大姐姐语气、40
    // 字以内、只输出一句话或空、不用「最要紧的是」、
    // 素材没给的不许编、只认已转正条目、金额不进
    // 语音、位置只读地名不读坐标）。
    public static final String LISTEN_DEFAULT =
            "场景简报·常听推荐：他现在空闲，素材里有他最近常听的歌、播客或频道——挑一首最近常听的、写明歌名随口推荐，问他要不要再听一遍，像朋友安利，别像歌单推送。记忆取用口径（只认已转正条目）：读全素材——天气、日程、通知、记忆本、关系素材、场景素材都读一遍、有全貌；读全不等于每样都得写进话里，用上的才写；铁规矩：话里一旦提到某样东西，就必须写明简报里给的具体名字（歌名、店名、东西名、游戏/App 名），不许用「常玩的那个」「那家店」这类含糊说法，写话要清楚明白、不许模模糊糊。";
    public static final String RESTOCK_DEFAULT =
            "场景简报·补货提醒：素材里有他常买的东西、距上次购买的天数和常买周期——快用完的那件、写明东西名才提，顺带一句上次在哪买的，别报价格、别报金额。记忆取用口径（只认已转正条目）：读全素材——天气、日程、通知、记忆本、关系素材、场景素材都读一遍、有全貌；读全不等于每样都得写进话里，用上的才写；铁规矩：话里一旦提到某样东西，就必须写明简报里给的具体名字（歌名、店名、东西名、游戏/App 名），不许用「常玩的那个」「那家店」这类含糊说法，写话要清楚明白、不许模模糊糊。金额一律不进语音。";
    public static final String GOWORK_DEFAULT =
            "场景简报·出门前通勤：快到他平时出门上班的点了，素材里有通勤时间、目的地和今天天气——提醒他出门，顺带一句天气（下雨带伞、降温加衣），别罗列全天安排。记忆取用口径（只认已转正条目）：读全素材——天气、日程、通知、记忆本、关系素材、场景素材都读一遍、有全貌；读全不等于每样都得写进话里，用上的才写；铁规矩：话里一旦提到某样东西，就必须写明简报里给的具体名字（歌名、店名、东西名、游戏/App 名），不许用「常玩的那个」「那家店」这类含糊说法，写话要清楚明白、不许模模糊糊。位置只读地名、不读坐标。";
    public static final String MEDS_DEFAULT =
            "场景简报·吃药喝水：到了健康档里记的时间点，素材里有该吃什么药、几点喝水——轻声提醒一句，像家人叮嘱，别像闹钟报时；只说素材里写明的药和时间，没写的不许编。记忆取用口径（只认已转正条目）：读全素材——天气、日程、通知、记忆本、关系素材、场景素材都读一遍、有全貌；读全不等于每样都得写进话里，用上的才写；铁规矩：话里一旦提到某样东西，就必须写明简报里给的具体名字（歌名、店名、东西名、游戏/App 名），不许用「常玩的那个」「那家店」这类含糊说法，写话要清楚明白、不许模模糊糊。";
    public static final String WEEKEND_DEFAULT =
            "场景简报·周末休闲：今天周末，他空闲，素材里有他常玩的东西和常去的地方——推一个最顺的，写明是哪家店、哪个地方，像朋友随口提议，别像广告；天气好可以顺带一句。记忆取用口径（只认已转正条目）：读全素材——天气、日程、通知、记忆本、关系素材、场景素材都读一遍、有全貌；读全不等于每样都得写进话里，用上的才写；铁规矩：话里一旦提到某样东西，就必须写明简报里给的具体名字（歌名、店名、东西名、游戏/App 名），不许用「常玩的那个」「那家店」这类含糊说法，写话要清楚明白、不许模模糊糊。金额一律不进语音。";
    public static final String PAYDAY_DEFAULT =
            "场景简报·发薪日：今天是发薪日，素材里只有发薪日期——只说一声发薪了，具体数一个字不许提。记忆取用口径（只认已转正条目）：读全素材——天气、日程、通知、记忆本、关系素材、场景素材都读一遍、有全貌；读全不等于每样都得写进话里，用上的才写；铁规矩：话里一旦提到某样东西，就必须写明简报里给的具体名字（歌名、店名、东西名、游戏/App 名），不许用「常玩的那个」「那家店」这类含糊说法，写话要清楚明白、不许模模糊糊。金额一律不进语音。";
    public static final String SHOP_ARRIVE_DEFAULT =
            "场景简报·商家到达：他刚到某家店附近，素材里有上次跟这个商家约过的事——转告那件事（写明是哪家店、约了什么事），别寒暄、别推销。记忆取用口径（只认已转正条目）：读全素材——天气、日程、通知、记忆本、关系素材、场景素材都读一遍、有全貌；读全不等于每样都得写进话里，用上的才写；铁规矩：话里一旦提到某样东西，就必须写明简报里给的具体名字（歌名、店名、东西名、游戏/App 名），不许用「常玩的那个」「那家店」这类含糊说法，写话要清楚明白、不许模模糊糊。位置只读地名、不读坐标。";
    public static final String SIT_LONG_DEFAULT =
            "场景简报·久坐：他连续坐了 60 分钟了，素材里有他常玩的东西——提醒他起来动动，也可以提醒他起来走走、看看风景；顺带一句起来之后玩哪个游戏要写明游戏名，不只说去玩常玩的那个，别像打卡提醒、别催他运动。记忆取用口径（只认已转正条目）：读全素材——天气、日程、通知、记忆本、关系素材、场景素材都读一遍、有全貌；读全不等于每样都得写进话里，用上的才写；铁规矩：话里一旦提到某样东西，就必须写明简报里给的具体名字（歌名、店名、东西名、游戏/App 名），不许用「常玩的那个」「那家店」这类含糊说法，写话要清楚明白、不许模模糊糊。";
    public static final String SHOP_VISIT_DEFAULT =
            "场景简报·到店：他刚到常去的店，素材里有上次在这买过什么——提醒他上次买的那款（写明是哪款）还在，别报价格、别推销。记忆取用口径（只认已转正条目）：读全素材——天气、日程、通知、记忆本、关系素材、场景素材都读一遍、有全貌；读全不等于每样都得写进话里，用上的才写；铁规矩：话里一旦提到某样东西，就必须写明简报里给的具体名字（歌名、店名、东西名、游戏/App 名），不许用「常玩的那个」「那家店」这类含糊说法，写话要清楚明白、不许模模糊糊。金额一律不进语音；位置只读地名、不读坐标。";
    public static final String RELAY_DEFAULT =
            "场景简报·提醒别人复述：素材里有一件要转告给某个人的事——提醒他把这件事跟那个人说一声，自然说清转告给谁、说什么事，别催、别编对方的反应。记忆取用口径（只认已转正条目）：读全素材——天气、日程、通知、记忆本、关系素材、场景素材都读一遍、有全貌；读全不等于每样都得写进话里，用上的才写；铁规矩：话里一旦提到某样东西，就必须写明简报里给的具体名字（歌名、店名、东西名、游戏/App 名），不许用「常玩的那个」「那家店」这类含糊说法，写话要清楚明白、不许模模糊糊。";

    // v1226: places 口径改版（店名记常点不记常去）
    // 前的旧默认原文（v1157 版），仅供存量比对清除
    // 用（见 migrateMemoryDefault），不再作生成默认。
    private static final String OLD_MEMORY_DEFAULT_V1157 =
            "pending 记还没了结、值得日后提醒的事"
            + "（有人找没回、快递待取、将到的行程/账"
            + "单/停水停电）；people 记常联系的人——从消息类"
            + "通知的发送者与出现频率归纳关系或来由，"
            + "写成「名字 · 一句来由」的短句（如「妈"
            + "妈 · 有事多半发微信语音」），只记反复出"
            + "现的，不许凭一条通知编关系；habits 记"
            + "长期习惯，places 记家和常去的地方（结"
            + "合补充事实与通知里的地址），daily 记日"
            + "常节奏（出门/回家时间、每周固定安排）；"
            + "没有新发现就保留原来的，不许编造；铁规"
            + "矩（v1157，wei 定）：已有的条目一条都不"
            + "许删、不许漏回，办完的、放久了的也照样"
            + "原样带回，每组条数没有上限；只有当某条"
            + "旧条目确实记错了（和新证据对不上）才许"
            + "动它——把它的 text 原文一字不差抄进输"
            + "出的 forget 数组，再在对应组里写下改对"
            + "的新条目；除此之外，不许以任何理由让旧"
            + "条目消失。";

    // v1157: 记忆本规矩改版前的旧默认原文，仅供
    // 存量比对清除用（见 migrateMemoryDefault），
    // 不再作生成默认。
    private static final String OLD_MEMORY_DEFAULT =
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

    // v1008: 上一版（v1007 及以前）的六份说话组
    // 默认原文，仅供存量比对清除用（见
    // migrateSpeakingDefaults），不再作生成默认。
    private static final String OLD_SUMMARY_DEFAULT =
            "把这些通知当作你转告我的话认真分析过后,"
            + "用亲切的称呼，以亲切的知心大姐姐的语气"
            + "写一句摘要:先说最要紧的一件,再顺带提其"
            + "余的;不要用「共X条」「通知包括」这类报"
            + "表说法,40字以内。";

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

    /** v1157 一次性迁移（wei 定：记忆本不自动删
     * 除、除非矫正）：记忆更新词（KEY_MEMORY）的
     * 存量值若与旧默认一字不差（trim 后比对），
     * 说明没被亲手改过，清掉该键让新默认（不删
     * 条目 + forget 矫正通道）生效；亲手改过的自
     * 定义原样保留。与前两支迁移共用
     * aiPromptDefaultsRev 标记，必须排在
     * migrateTagsDefault 之后调用，升到 1226 后
     * 不再重复跑（v1226 追加 places 口径改版一段：
     * 店名记常点不记常去）。返回清掉的键数（0/1）。 */
    public static int migrateMemoryDefault(
            Context ctx) {
        int cleared = 0;
        try {
            SharedPreferences p = ctx.getSharedPreferences(
                    PREFS, Context.MODE_PRIVATE);
            if (p.getInt("aiPromptDefaultsRev", 0)
                    >= 1226) {
                return 0;
            }
            String v = p.getString(KEY_MEMORY, null);
            SharedPreferences.Editor e = p.edit();
            // v1157 前旧默认与 v1157 版旧默认（v1226
            // places 口径改版前）任一命中即清键；亲手
            // 改过的自定义与两者都不同，原样保留（其
            // places 口径由 NS 写死铁规矩兜底）。
            if (v != null && (v.trim().equals(
                    OLD_MEMORY_DEFAULT.trim())
                    || v.trim().equals(
                    OLD_MEMORY_DEFAULT_V1157.trim()))) {
                e.remove(KEY_MEMORY);
                cleared = 1;
            }
            e.putInt("aiPromptDefaultsRev", 1226);
            e.apply();
        } catch (Throwable t) {
            return cleared;
        }
        return cleared;
    }

    /** v1248 一次性迁移（心语重做 + 记忆小类）：
     * 七份提示词的存量值若还带着旧默认的标志句、
     * 又没有新默认的标志句，说明没被亲手改过，
     * 清掉该键让新默认生效；亲手改过的自定义原
     * 样保留（新标志句缺失但旧标志句也不在的，
     * 视为自定义，不动）。与前面三支迁移共用
     * aiPromptDefaultsRev 标记，必须排在
     * migrateMemoryDefault 之后调用，升到 1248
     * 后不再重复跑。返回清掉的键数。 */
    public static int migrateXinyu1248Defaults(
            Context ctx) {
        int cleared = 0;
        try {
            SharedPreferences p = ctx.getSharedPreferences(
                    PREFS, Context.MODE_PRIVATE);
            if (p.getInt("aiPromptDefaultsRev", 0)
                    >= 1248) {
                return 0;
            }
            String[][] pairs = {
                    {KEY_SUMMARY, "先说最要紧的一件",
                            "认发件人是按人六档里哪一档"},
                    {KEY_XINYU, "你是一个贴身的生活管家",
                            "场景心语读按人"},
                    {KEY_TODAY, "看看今天的天气、安排和这些通知",
                            "闲聊素材最宽"},
                    {KEY_NUDGE, "把还没了结的事当作你转告我的话",
                            "巡检只读日常"},
                    {KEY_WORKOFF, "把这些下班前的素材当作你转告我的话",
                            "下班提醒只读位置"},
                    {KEY_SEVERE_WX, "你只负责一件事",
                            "只读位置·家/公司/常去的店"},
                    {KEY_MEMORY, "pending 记还没了结",
                            "按新记忆本七大类加小类整理记忆"},
            };
            SharedPreferences.Editor e = p.edit();
            for (String[] pair : pairs) {
                String v = p.getString(pair[0], null);
                if (v != null && v.contains(pair[1])
                        && !v.contains(pair[2])) {
                    e.remove(pair[0]);
                    cleared++;
                }
            }
            e.putInt("aiPromptDefaultsRev", 1248);
            e.apply();
        } catch (Throwable t) {
            return cleared;
        }
        return cleared;
    }

    /** v1254 一次性迁移（10 条新功能提示词）：四份
     * 提示词的存量值若还带着旧默认的标志句、又没
     * 有新默认的标志句，说明没被亲手改过，清掉
     * 该键让新默认生效；亲手改过的自定义原样保
     * 留。KEY_WORKOFF 本次只删一句、无新增标志
     * 句——新标志句为空，只按旧标志句判（含旧句
     * 即清键；空串不能直接套 contains 公式，见
     * 下 isEmpty 特判）。10 个新简报键此前无旧
     * 默认，不迁移。与前面迁移共用
     * aiPromptDefaultsRev 标记，必须排在
     * migrateXinyu1248Defaults 之后调用，升到
     * 1254 后不再重复跑。返回清掉的键数。 */
    public static int migrateXinyu1254Defaults(
            Context ctx) {
        int cleared = 0;
        try {
            SharedPreferences p = ctx.getSharedPreferences(
                    PREFS, Context.MODE_PRIVATE);
            if (p.getInt("aiPromptDefaultsRev", 0)
                    >= 1254) {
                return 0;
            }
            String[][] pairs = {
                    {KEY_XINYU, "场景心语读按人",
                            "新功能十条场景"},
                    {KEY_WORKOFF, "坐得太久了", ""},
                    {KEY_TODO, "要取/要处理",
                            "要转告给某人"},
                    {KEY_MEMORY, "常买是重复买的东西",
                            "常买记购买周期"},
            };
            SharedPreferences.Editor e = p.edit();
            for (String[] pair : pairs) {
                String v = p.getString(pair[0], null);
                if (v != null && v.contains(pair[1])
                        && (pair[2].isEmpty()
                                || !v.contains(pair[2]))) {
                    e.remove(pair[0]);
                    cleared++;
                }
            }
            e.putInt("aiPromptDefaultsRev", 1254);
            e.apply();
        } catch (Throwable t) {
            return cleared;
        }
        return cleared;
    }

    /** v1280 一次性迁移（wei 2026-12-16 06:36–06:47
     * 定：推荐写明具体名字、场景心语读全素材、读
     * 全不等于全写、久坐可提走走看看风景、闲话最
     * 多用）：12 份提示词的存量值若还带着旧默认
     * 的标志句、又没有新默认的标志句（「读全素
     * 材」），说明没被亲手改过，清掉该键让新默
     * 认生效；亲手改过的自定义原样保留。10 个简
     * 报键的旧标志句是各自 v1254 默认里的「只读
     * ……」收窄句。与前面迁移共用
     * aiPromptDefaultsRev 标记，必须排在
     * migrateXinyu1254Defaults 之后调用，升到
     * 1280 后不再重复跑。返回清掉的键数。 */
    public static int migrateXinyu1280Defaults(
            Context ctx) {
        int cleared = 0;
        try {
            SharedPreferences p = ctx.getSharedPreferences(
                    PREFS, Context.MODE_PRIVATE);
            if (p.getInt("aiPromptDefaultsRev", 0)
                    >= 1280) {
                return 0;
            }
            String[][] pairs = {
                    {KEY_XINYU, "场景心语读按人",
                            "读全素材"},
                    {KEY_TODAY, "闲聊素材最宽",
                            "读全素材"},
                    {KEY_LISTEN, "只读习惯·常听",
                            "读全素材"},
                    {KEY_RESTOCK, "只读习惯·常买",
                            "读全素材"},
                    {KEY_GOWORK, "只读日常·出行",
                            "读全素材"},
                    {KEY_MEDS, "只读日常·健康",
                            "读全素材"},
                    {KEY_WEEKEND, "只读习惯·常玩",
                            "读全素材"},
                    {KEY_PAYDAY, "只读收入·渠道",
                            "读全素材"},
                    {KEY_SHOP_ARRIVE, "只读按人·商家服务",
                            "读全素材"},
                    {KEY_SIT_LONG, "只读日常·作息",
                            "读全素材"},
                    {KEY_SHOP_VISIT,
                            "只读位置·常去的地方、习惯·常买/常点",
                            "读全素材"},
                    {KEY_RELAY, "只读按人档",
                            "读全素材"},
            };
            SharedPreferences.Editor e = p.edit();
            for (String[] pair : pairs) {
                String v = p.getString(pair[0], null);
                if (v != null && v.contains(pair[1])
                        && !v.contains(pair[2])) {
                    e.remove(pair[0]);
                    cleared++;
                }
            }
            e.putInt("aiPromptDefaultsRev", 1280);
            e.apply();
        } catch (Throwable t) {
            return cleared;
        }
        return cleared;
    }

    /** v1285 一次性迁移（wei 2026-12-16 定：场景
     * 心语学出喜好再推荐、习惯加常看、喜好层衣食
     * 住行娱乐五大类固定、六项按归属并进五大类、
     * 只在五大类下自补小类不开新大类）：三份提示
     * 词的存量值若还带着旧默认的标志句、又没有新
     * 默认的标志句，说明没被亲手改过，清掉该键让
     * 新默认生效；亲手改过的自定义原样保留。与前
     * 面迁移共用 aiPromptDefaultsRev 标记，必须排
     * 在 migrateXinyu1280Defaults 之后调用，升到
     * 1285 后不再重复跑。返回清掉的键数。 */
    public static int migrateXinyu1285Defaults(
            Context ctx) {
        int cleared = 0;
        try {
            SharedPreferences p = ctx.getSharedPreferences(
                    PREFS, Context.MODE_PRIVATE);
            if (p.getInt("aiPromptDefaultsRev", 0)
                    >= 1285) {
                return 0;
            }
            String[][] pairs = {
                    {KEY_XINYU, "读全素材", "喜好学习"},
                    {KEY_TODAY,
                            "习惯读常买/常点/常听/常玩/常用APP",
                            "常看"},
                    {KEY_MEMORY, "习惯五档", "习惯六档"},
            };
            SharedPreferences.Editor e = p.edit();
            for (String[] pair : pairs) {
                String v = p.getString(pair[0], null);
                if (v != null && v.contains(pair[1])
                        && !v.contains(pair[2])) {
                    e.remove(pair[0]);
                    cleared++;
                }
            }
            e.putInt("aiPromptDefaultsRev", 1285);
            e.apply();
        } catch (Throwable t) {
            return cleared;
        }
        return cleared;
    }

    /** v1286 一次性迁移（wei 2026-12-16 定：记忆
     * 本与心语统一重设计——三份提示词与记忆本同
     * 一套口径：同一套衣食住行娱乐五大类、同一
     * 条「提到什么写明具体名字」铁规矩、同一套
     * 自我学习/自我补充说法；每类六小项按预览细
     * 分表）：存量值若还带着旧默认的标志句、又
     * 没有新默认的标志句，说明没被亲手改过，清
     * 掉该键让新默认生效；亲手改过的自定义原样
     * 保留。与前面迁移共用 aiPromptDefaultsRev
     * 标记，必须排在 migrateXinyu1285Defaults
     * 之后调用，升到 1286 后不再重复跑。返回清
     * 掉的键数。 */
    public static int migrateXinyu1286Defaults(
            Context ctx) {
        int cleared = 0;
        try {
            SharedPreferences p = ctx.getSharedPreferences(
                    PREFS, Context.MODE_PRIVATE);
            if (p.getInt("aiPromptDefaultsRev", 0)
                    >= 1286) {
                return 0;
            }
            String[][] pairs = {
                    {KEY_XINYU, "喜好学习",
                            "自我学习和自我优化就是一个东西"},
                    {KEY_TODAY, "喜好学习",
                            "自我学习和自我优化就是一个东西"},
                    {KEY_MEMORY, "喜好层",
                            "每类六小项是"},
            };
            SharedPreferences.Editor e = p.edit();
            for (String[] pair : pairs) {
                String v = p.getString(pair[0], null);
                if (v != null && v.contains(pair[1])
                        && !v.contains(pair[2])) {
                    e.remove(pair[0]);
                    cleared++;
                }
            }
            e.putInt("aiPromptDefaultsRev", 1286);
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
