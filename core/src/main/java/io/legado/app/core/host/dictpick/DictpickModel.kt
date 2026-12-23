package io.legado.app.core.host.dictpick

/**
 * 取词清洗层模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的区间、候选与清洗结果，不引用其他 host 包）。
 */

/**
 * 词在源文本中的半开区间 `[start, end)`；区间口径恒为源文本下标。
 *
 * @property start 起始下标，含。
 * @property end 结束下标，不含。
 */
data class PickSpan(
    val start: Int,
    val end: Int,
)

/**
 * 一条待挑选候选词：原始片段及其在源文本中的区间。
 *
 * @property raw 候选原始词面。
 * @property span 候选在源文本中的区间。
 */
data class PickCandidate(
    val raw: String,
    val span: PickSpan,
)

/**
 * 一次清洗的只读结果：成品词、保留的原区间、归一化形态与判定标记。
 *
 * @property word 清洗后上屏词面。
 * @property span 源文本原区间，非法输入时为 `(0, 0)`。
 * @property normalized 异体字归并后的标准形态。
 * @property mark 清洗判定标记。
 */
data class PickResult(
    val word: String,
    val span: PickSpan,
    val normalized: String,
    val mark: PickMark,
)

/** 清洗判定标记：OK 原样保留；STRIPPED 首尾标点空白被剥；VARIANT 异体字被归并；EMPTY 清洗后无有效词；INVALID 区间非法。 */
enum class PickMark {

    OK,
    STRIPPED,
    VARIANT,
    EMPTY,
    INVALID,
}

/**
 * 取词状态机输入事件封闭集合。
 *
 * 视觉层只把「源片段 + 区间」翻译成这些事件；清洗与挑选规则全部收口在
 * [DictpickHost]，外部不得就地改成品词。
 */
sealed interface PickEvent {

    /** 从源文本 [raw] 的 [start, end) 区间取词并清洗。 */
    data class Parse(
        val raw: String,
        val start: Int,
        val end: Int,
    ) : PickEvent

    /** 从候选列表中保留最长有效词。 */
    data class Candidates(
        val candidates: List<PickCandidate>,
    ) : PickEvent

    /** 复位：回到无结果初始态；累计统计不清零。 */
    data object Reset : PickEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class PickStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
