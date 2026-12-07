package io.legado.app.core.host.bamboodigitweight

/**
 * 双权重排序包：按用筹量与摆幅双权重对布算方案排序，
 * 输出 TopK 与逐条贡献分解（用筹段占比、摆幅段占比）；两套权重方案可切。
 */

/** 候选方案：用筹量越小越省筹，摆幅越小越省位，均为非负指标。 */
data class PlanCandidate(
    val id: String,
    val rodUse: Double,
    val span: Double
)

/** 权重方案：两段权重之和为一；均衡与省筹优先两套可切。 */
data class WeightScheme(
    val key: String,
    val rodWeight: Double,
    val spanWeight: Double,
    val label: String
)

/** 单条打分结果：总分、两段贡献额与占比，占比之和恒为一（分母为零时均分兜底）。 */
data class ScoredPlan(
    val id: String,
    val rank: Int,
    val score: Double,
    val rodContrib: Double,
    val spanContrib: Double,
    val rodShare: Double,
    val spanShare: Double,
    val rodUse: Double,
    val span: Double
)

/** 批次排序结果：全量打分表加 TopK 切片；空批给空表确定对象。 */
data class WeightResult(
    val ok: Boolean,
    val code: Int,
    val schemeKey: String,
    val schemeLabel: String,
    val plans: List<ScoredPlan>,
    val topK: List<ScoredPlan>,
    val message: String
)

/** 错误码表：0 成功；1 空候选批；2 候选指标非法；3 权重方案非法；4 TopK 非法。 */
object WeightCode {
    const val OK = 0
    const val EMPTY = 1
    const val BAD_CANDIDATE = 2
    const val BAD_SCHEME = 3
    const val BAD_TOPK = 4
}

/** 权重方案口径：均衡各半；省筹优先给用筹量更高权重，摆幅让位。 */
object WeightSchemes {
    const val KEY_BALANCED = "balanced"
    const val KEY_ROD_FIRST = "rod_first"

    val BALANCED = WeightScheme(
        key = KEY_BALANCED,
        rodWeight = 0.5,
        spanWeight = 0.5,
        label = "均衡"
    )

    val ROD_FIRST = WeightScheme(
        key = KEY_ROD_FIRST,
        rodWeight = 0.7,
        spanWeight = 0.3,
        label = "省筹优先"
    )

    /** 按键取方案；未知键回均衡，保证调用方拿到确定方案。 */
    fun byKey(key: String): WeightScheme =
        if (key == KEY_ROD_FIRST) ROD_FIRST else BALANCED
}
