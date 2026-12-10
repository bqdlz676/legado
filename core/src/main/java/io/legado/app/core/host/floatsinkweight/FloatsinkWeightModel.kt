package io.legado.app.core.host.floatsinkweight

/**
 * 双权重排序模块的数据契约。
 * 排序依据两个维度：网目数（细密程度）与耗线量（用料成本）；
 * 两套权重方案可切：均衡（各半）与细目优先（目数权重更高）。
 */

/** 待排序网具条目：编号、目数、耗线长度（毫米）。 */
data class WeightItem(
    val id: String,
    val meshCount: Long,
    val lineMm: Double
)

/** 权重方案：meshWeight/lineWeight 为两维归一化值在综合分中的占比。 */
enum class WeightScheme(
    val label: String,
    val meshWeight: Double,
    val lineWeight: Double
) {
    /** 均衡方案：目数与耗线各占一半，排序不偏科。 */
    BALANCED("均衡", 0.5, 0.5),

    /** 细目优先方案：目数占七成，优先细密网具，耗线占三成作约束。 */
    FINE_FIRST("细目优先", 0.7, 0.3)
}

/** 排序结果条目：综合分与逐条贡献分解，占比按贡献在总分中的份额计。 */
data class WeightEntry(
    val id: String,
    val rank: Int,
    val score: Double,
    /** 网目段贡献占比：目数维贡献 / 综合分，落在 0–1。 */
    val meshShare: Double,
    /** 耗线段贡献占比：耗线维贡献 / 综合分，落在 0–1。 */
    val lineShare: Double,
    val meshCount: Long,
    val lineMm: Double
)

/** 判码：空清单与非法条目走码值，不抛异常。 */
sealed class WeightErrorCode {
    /** 待排清单为空，无对象可排序。 */
    object EmptyItems : WeightErrorCode()

    /** 条目目数为负，量纲不成立。 */
    object MeshCountNegative : WeightErrorCode()

    /** 条目耗线为负，量纲不成立。 */
    object LineNegative : WeightErrorCode()

    /** 条目数值含 NaN 或无穷大，归一化会失真。 */
    object ItemNotFinite : WeightErrorCode()

    /** TopK 非正：取前列数必须至少为一。 */
    object TopKNonPositive : WeightErrorCode()
}

/** 宿主状态机：就绪（全量排序 + 前列）/ 空态 / 判码失败，三态互斥。 */
sealed class WeightState {
    /** 排序就绪：ranked 为全量降序，topK 为前列切片。 */
    data class Ready(
        val scheme: WeightScheme,
        val ranked: List<WeightEntry>,
        val topK: List<WeightEntry>
    ) : WeightState()

    /** 清单为空的兜底态：返回确定空对象，不抛异常。 */
    object Empty : WeightState()

    /** 判码失败，携带错误码与可读原因。 */
    data class Failed(val code: WeightErrorCode, val reason: String) : WeightState()
}

/** 排序口径常量：归一化与占比兜底集中在此。 */
object WeightLimits {
    /** 综合分为零时两段占比的兜底值，避免除零。 */
    const val ZERO_SCORE_SHARE: Double = 0.0

    /** 同值条目归一化兜底：极差为零时统一记满分，避免除零且不压低并列项。 */
    const val TIE_NORM: Double = 1.0
}
