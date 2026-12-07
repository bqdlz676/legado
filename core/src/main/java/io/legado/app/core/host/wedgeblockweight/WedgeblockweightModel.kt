package io.legado.app.core.host.wedgeblockweight

/**
 * 双权重作坊排序模型（作坊器物口径）。
 * 按出油率与工时两个维度加权打分，输出名次、量级分组与逐条贡献分解；
 * 本包只做纯函数排序，不触外部数据。
 */

/** 待排序作坊条目：出油率取 [0,1]，工时为正数（小时）。
 *  id 用于并列时的稳定次序，name 仅作展示注记。 */
data class WorkshopEntry(
    val id: String,
    val name: String,
    val yieldRate: Double,
    val worktimeHours: Double
)

/** 两套可切权重方案。
 *  为什么权重写在枚举上：方案切换只换枚举值，打分公式不变；
 *  每套两维权重之和为 1，保证综合分落在归一化后的可比区间内。 */
enum class WeightScheme(
    val yieldWeight: Double,
    val timeWeight: Double
) {
    /** 均衡：出油与工时各占一半。 */
    BALANCED(yieldWeight = 0.5, timeWeight = 0.5),

    /** 出油优先：出油率占七成，工时占三成。 */
    YIELD_FIRST(yieldWeight = 0.7, timeWeight = 0.3)
}

/** 名次量级分组：按名次三段切分，供界面分层展示，不改变综合分次序。 */
enum class RankBand {
    /** 前列：前三分之一名次。 */
    TOP,

    /** 中游：中间三分之一名次。 */
    MIDDLE,

    /** 榜尾：后三分之一名次。 */
    BOTTOM
}

/** 排序错误码。整体入参为空走空态；单条非法条目剔除并记入 rejected，不打断整批排序。 */
sealed interface WeightError {
    /** 整批条目为空，无可排对象。 */
    data object EmptyEntries : WeightError

    /** 全部条目都非法，无合法对象可排。 */
    data object AllInvalid : WeightError
}

/** 单条排序结果：综合分、两维归一化分、贡献占比、量级分组与名次。
 *  yieldShare / timeShare 为该条目综合分中出油段、工时段各自贡献的占比，
 *  二者之和为 1（综合分为零时取 0，避免除零）。 */
data class WeightedItem(
    val entry: WorkshopEntry,
    val composite: Double,
    val yieldNorm: Double,
    val timeNorm: Double,
    val yieldShare: Double,
    val timeShare: Double,
    val band: RankBand,
    val rank: Int
)

/** 两套方案下的名次变动记录：move 为均衡名次减出油优先名次，
 *  正数表示出油优先方案下排名上升，负数表示下降，零表示持平。 */
data class SchemeMove(
    val id: String,
    val rankBalanced: Int,
    val rankYieldFirst: Int,
    val move: Int
)

/** 一批排序的结果状态。items 为全量合法排序结果，topK 为前列切片，
 *  rejected 为被剔除的非法条目；所有字段非空，错误时给出确定空对象。 */
data class WeightState(
    val items: List<WeightedItem>,
    val topK: List<WeightedItem>,
    val scheme: WeightScheme,
    val rejected: List<WorkshopEntry>,
    val error: WeightError?,
    val snapshotAtMs: Long
) {
    companion object {
        /** 空态：尚未排序或整批为空时使用，集合为空、错误按入参标注。 */
        fun empty(scheme: WeightScheme, error: WeightError?, nowMs: Long): WeightState =
            WeightState(
                items = emptyList(),
                topK = emptyList(),
                scheme = scheme,
                rejected = emptyList(),
                error = error,
                snapshotAtMs = nowMs
            )
    }
}

/** 宿主接收的事件。排序事件携带整批条目与方案，便于回放核对。 */
sealed interface WeightEvent {
    /** 发起一批排序。 */
    data class Ranked(
        val entries: List<WorkshopEntry>,
        val scheme: WeightScheme,
        val topK: Int
    ) : WeightEvent

    /** 复位到空态。 */
    data object Reset : WeightEvent
}

/** 单条合法性：出油率为有限值且落在 [0,1]，工时为有限正值。
 *  适用条件：作坊注记口径；NaN / 无穷 / 零工时 / 负工时一律剔除。 */
internal fun entryValid(entry: WorkshopEntry): Boolean {
    val yieldOk = !entry.yieldRate.isNaN() && !entry.yieldRate.isInfinite() &&
        entry.yieldRate >= 0.0 && entry.yieldRate <= 1.0
    val timeOk = !entry.worktimeHours.isNaN() && !entry.worktimeHours.isInfinite() &&
        entry.worktimeHours > 0.0
    return yieldOk && timeOk
}
