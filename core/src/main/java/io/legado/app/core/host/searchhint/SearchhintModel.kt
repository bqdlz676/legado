package io.legado.app.core.host.searchhint

/**
 * 候选命中档位：前缀 > 包含 > 拼音首字母 > 未命中。
 *
 * 为什么档位用枚举而不是布尔链：三档排序主键固定，视觉层可按档着色；
 * 未命中的候选不进上屏清单，只在统计口径里留痕。
 */
enum class HintTier {

    PREFIX,
    CONTAIN,
    INITIAL,
    NONE,
}

/**
 * 一条输入提示候选（纯数据，不含平台类型）。
 *
 * @param text 候选词面；上屏直接展示
 * @param initials 拼音首字母串（如「庆余年」记为 qyn）；由上游词典供给，本包不做拼音切分
 * @param source 来源标识（历史词 / 热词 / 书目），仅留痕不参与排序
 */
data class HintCandidate(
    val text: String,
    val initials: String,
    val source: String,
)

/**
 * 打分后的上屏条目：候选 + 命中档位 + 整数分数。
 *
 * @param text 候选词面
 * @param initials 拼音首字母串
 * @param source 来源标识
 * @param tier 命中档位
 * @param score 整数分数；档位分为主键，词长修正为次键，同分行字典序
 */
data class RankedCandidate(
    val text: String,
    val initials: String,
    val source: String,
    val tier: HintTier,
    val score: Int,
)

/**
 * 提示只读快照：当前关键词、排序后的候选、被截断丢弃条数。
 *
 * @param keyword 当前输入词；空串表示尚未输入关键词
 * @param ranked 上屏候选，档位降序、同分按词面字典序
 * @param dropped 超出截断上限被丢弃的命中条数
 */
data class HintState(
    val keyword: String,
    val ranked: List<RankedCandidate>,
    val dropped: Int,
)

/**
 * 提示状态机输入事件封闭集合。
 *
 * 视觉层只把输入与候选回执翻译成这些事件；三档打分、截断、兜底口径全部收口在
 * [SearchhintHost]，渲染层不得自行拼装候选清单。
 */
sealed interface HintEvent {

    /** 输入关键词：只改关键词，不自行生成候选。 */
    data class Input(
        val keyword: String,
    ) : HintEvent

    /** 候选回执：按三档打分排序后截断到 [maxResults] 条。 */
    data class Result(
        val candidates: List<HintCandidate>,
        val maxResults: Int,
    ) : HintEvent

    /** 数据缺失回执：携带可读原因码，等待下一次候选回执恢复。 */
    data class Failure(
        val reasonCode: String,
    ) : HintEvent

    /** 清空关键词与候选。 */
    data object Clear : HintEvent

    /** 复位：回到空关键词初始态；累计统计不清零。 */
    data object Reset : HintEvent
}
