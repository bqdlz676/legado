package io.legado.app.core.host.regexpick

/**
 * 候选规则打分层模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立
 * 声明自己的规则、得分与排序结果，不引用其他 host 包）。
 */

/**
 * 一条待打分候选规则：标识与规则串原文。
 *
 * @property id 候选稳定标识；同分时按标识升序兜底。
 * @property pattern 规则串原文。
 */
data class PickRule(
    val id: String,
    val pattern: String,
)

/**
 * 一条候选的打分只读结果：命中数、命中总长度与综合得分。
 *
 * @property id 候选标识。
 * @property pattern 规则串原文。
 * @property hits 非重叠命中数。
 * @property totalLength 全部命中文段长度之和。
 * @property score 综合得分 = 命中数权重 × 命中数 + 命中总长度；只含整数运算。
 */
data class PickScore(
    val id: String,
    val pattern: String,
    val hits: Int,
    val totalLength: Int,
    val score: Long,
)

/**
 * 一次排序的只读结果：降序榜单、榜首与判定标记。
 *
 * @property ranked 按得分降序排列的候选；同分按标识升序。
 * @property best 榜首候选；无有效候选时为零值。
 * @property mark 排序判定标记。
 * @property nowMs 回执时刻入参；本包不读系统钟，只原样留痕。
 */
data class PickResult(
    val ranked: List<PickScore>,
    val best: PickScore,
    val mark: PickMark,
    val nowMs: Long,
)

/** 排序判定标记：OK 出榜首；ALL_MISS 全部零命中；INVALID 候选规则全部编译失败。 */
enum class PickMark {

    OK,
    ALL_MISS,
    INVALID,
}

/**
 * 候选打分状态机输入事件封闭集合。
 *
 * 视觉层只把「候选列表 + 样本」翻译成这些事件；打分权重与排序口径全部
 * 收口在 [RegexpickHost]，外部不得就地改得分。
 */
sealed interface PickEvent {

    /** 对候选 [rules] 在样本 [sample] 上打分并降序排序。 */
    data class Rank(
        val rules: List<PickRule>,
        val sample: String,
        val nowMs: Long,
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
