package io.legado.app.core.host.settinghint

/** 候选来源档位：前缀候选 > 最近访问 > 普通建议。 */
enum class HintSource {

    PREFIX,
    RECENT,
    SUGGEST,
    NONE,
}

/**
 * 一条供给候选（纯数据，不含平台类型）。
 *
 * @param text 候选词面；上屏直接展示
 * @param initials 拼音首字母串；由上游词典供给，本包不做拼音切分
 */
data class HintCandidate(
    val text: String,
    val initials: String,
)

/**
 * 混排后的上屏条目：词面 + 来源档位 + 整数优先级 + 最近访问时刻。
 *
 * @param text 候选词面
 * @param source 来源档位
 * @param priority 整数优先级；来源档分为主键，访问新旧为次键，同分行字典序
 * @param recentAt 最近访问时刻（nowMs 口径）；非最近访问项记 0
 */
data class RankedHint(
    val text: String,
    val source: HintSource,
    val priority: Int,
    val recentAt: Long,
)

/**
 * 提示只读快照：当前关键词、混排后候选、被截断丢弃条数。
 *
 * @param keyword 当前输入词；空串表示尚未输入关键词
 * @param ranked 上屏候选，优先级降序、同分按词面字典序
 * @param dropped 超出截断上限被丢弃的候选条数
 */
data class HintState(
    val keyword: String,
    val ranked: List<RankedHint>,
    val dropped: Int,
)

/**
 * 提示状态机输入事件封闭集合。
 *
 * 视觉层只把输入、候选回执与访问记录翻译成这些事件；混排、截断、兜底口径全部收口在
 * [SettinghintHost]，渲染层不得自行拼装候选清单。
 */
sealed interface HintEvent {

    /** 输入关键词：只改关键词，不自行生成候选。 */
    data class Input(
        val keyword: String,
    ) : HintEvent

    /** 候选回执：前缀候选与最近访问项混排后截断到 [maxResults] 条；[nowMs] 为当前时刻入参。 */
    data class Supply(
        val candidates: List<HintCandidate>,
        val maxResults: Int,
        val nowMs: Long,
    ) : HintEvent

    /** 记录一次最近访问；[nowMs] 为访问时刻入参。 */
    data class Visit(
        val text: String,
        val nowMs: Long,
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

/** 宿主显式状态枚举，供视觉层按态分流；与宿主四态一一对应。 */
enum class HintStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
