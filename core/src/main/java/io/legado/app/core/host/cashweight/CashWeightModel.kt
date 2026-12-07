package io.legado.app.core.host.cashweight

/**
 * 库藏排序包：按枚数与成色双权重算排序分，输出 TopK 与贡献分解。
 * 两套权重可切：枚数优先 / 成色优先；系数之和恒为 1，分数落在 [0,1] 区间便于跨批对照。
 * 适用条件：同币种同成色口径的一批藏品；跨币种混合估值需先归一，不属本层职责。
 */

/** 两套排序权重：BY_COUNT 枚数占 0.7，BY_FINENESS 成色占 0.7；对调即换口径。 */
enum class CashWeightScheme(
    val countCoef: Double,
    val finenessCoef: Double,
    val label: String,
) {
    BY_COUNT(0.7, 0.3, "枚数优先"),
    BY_FINENESS(0.3, 0.7, "成色优先");

    /** 系数校验：两套系数和均为 1，防止配权漂移导致分数不可比。 */
    fun coefficientSum(): Double = countCoef + finenessCoef
}

/** 单条库藏条目：id 为馆藏编号；count 为枚数；fineness 为成色比值 0–1。 */
data class CashWeightItem(
    val id: String,
    val count: Long,
    val fineness: Double,
)

/** 贡献分解：枚数部分与成色部分分列，合计即总分，便于追溯排分来源。 */
data class CashWeightContribution(
    val countPart: Double,
    val finenessPart: Double,
    val total: Double,
)

/** 贡献占比：总分拆成枚数/成色两段百分比，便于展示主因；总分为零时两段均记 0。 */
data class CashWeightShare(
    val countShare: Double,
    val finenessShare: Double,
)

/** 排序后的单条记录：rank 从 1 起；contribution 为该条的双权分解。 */
data class CashWeightRanked(
    val item: CashWeightItem,
    val score: Double,
    val contribution: CashWeightContribution,
    val rank: Int,
)

/** 排序规格：方案与 TopK 一并注入；TopK 必须为正整数，非法由 Host 拦在 Failed。 */
data class CashWeightSpec(
    val scheme: CashWeightScheme = CashWeightScheme.BY_COUNT,
    val topK: Int = 10,
)

/** 排序错误码：空批、全拒、TopK 非法分别成码，Host 不抛异常。 */
enum class CashWeightError(val code: String, val reason: String) {
    OK("W00", "排序成立"),
    E_EMPTY("W01", "库藏条目为空"),
    E_ALL_REJECTED("W02", "全部条目非法"),
    E_BAD_TOPK("W03", "TopK 须为正整数"),
}

/** 批次结果：ranked 为 TopK 切片，rejected 为非法条目留痕；错误码随行。 */
data class CashWeightBatch(
    val ranked: List<CashWeightRanked>,
    val rejected: List<CashWeightItem>,
    val scheme: CashWeightScheme,
    val topK: Int,
    val validCount: Int,
    val error: CashWeightError,
)

/** 宿主状态机：Idle 待排；Ready 全合法；Degraded 有非法条目但仍出榜；Empty/Failed 不出榜。 */
sealed class CashWeightState {
    data object Idle : CashWeightState()
    data class Ready(val batch: CashWeightBatch) : CashWeightState()
    data class Degraded(val batch: CashWeightBatch) : CashWeightState()
    data object Empty : CashWeightState()
    data class Failed(val error: CashWeightError) : CashWeightState()
}

/** 宿主动作：Rank 排一批；SwitchScheme 切换后续默认方案；Reset 归零。 */
sealed class CashWeightAction {
    data class Rank(
        val items: List<CashWeightItem>,
        val scheme: CashWeightScheme,
        val topK: Int,
    ) : CashWeightAction()
    data class SwitchScheme(val scheme: CashWeightScheme) : CashWeightAction()
    data object Reset : CashWeightAction()
}

/** 归一化常量：maxCount 为 0 时枚数归一取 0，避免除零产生 NaN。 */
object CashWeightRules {
    const val EPSILON: Double = 1.0e-12
}
