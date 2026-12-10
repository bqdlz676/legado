package io.legado.app.core.host.claritysortweight

/**
 * 琉璃料器·双权重排序包。
 * 口径：按通透度与工时双权重给料器打分排序，输出 TopK 与逐条贡献分解
 * （通透段占比、工时段占比）；两套权重方案可切：均衡 / 通透优先。
 * 本包只做排序与分解，不承接料器图鉴数据来源。
 */

/** 待排条目：通透度 0–100，工时 h（非负）；合法性由 Host 收口。 */
data class WeightItem(
    val id: String,
    val clarity: Double,
    val workHours: Double
)

/** 排序后条目：综合分与两段贡献分解；占比之和在 composite>0 时恒为 1。 */
data class RankedItem(
    val id: String,
    val composite: Double,
    val clarityPart: Double,
    val hourPart: Double,
    val clarityShare: Double,
    val hourShare: Double
)

/** 被拒条目：带原因码与说明，便于台账回查是哪一项入参不合格。 */
data class RejectedItem(
    val id: String,
    val reason: String,
    val reasonCode: Int
)

/** 排序结果快照；topK 与 rejected 均为不可变列表，失败路径回落空列表。 */
data class SortResult(
    val code: Int,
    val message: String,
    val schemeLabel: String,
    val topK: List<RankedItem>,
    val rejected: List<RejectedItem>,
    val totalValid: Int,
    val requestedK: Int,
    val servedK: Int,
    val valid: Boolean
)

/** 两套权重方案；权重之和恒为 1，便于两段占比直接对照。 */
enum class WeightScheme(val label: String, val wClarity: Double, val wHour: Double) {
    BALANCED("均衡", 0.5, 0.5),
    CLARITY_FIRST("通透优先", 0.8, 0.2)
}

/** 结果级错误码；条目级原因码见 RejectReason。 */
enum class WeightCode(val code: Int) {
    OK(0),
    ERR_EMPTY(1),
    ERR_K(2)
}

/** 条目级拒入原因码；与说明文字一一对应。 */
enum class RejectReason(val code: Int, val label: String) {
    CLARITY_NAN(1, "通透度非有限数"),
    CLARITY_LOW(2, "通透度低于 0"),
    CLARITY_HIGH(3, "通透度高于 100"),
    HOURS_NAN(4, "工时非有限数"),
    HOURS_NEG(5, "工时为负")
}

/** 区间常量集中收口；接线侧不要在外部复刻一份口径。 */
object WeightBounds {
    const val CLARITY_MIN: Double = 0.0
    const val CLARITY_MAX: Double = 100.0
    const val HOURS_MIN: Double = 0.0
    /** 占比兜底：综合分为 0 时两段占比均落 0，不做除零。 */
    const val SHARE_FALLBACK: Double = 0.0
    /** 两段占比之和与 1 的允许偏差；浮点折算下对账用此容差。 */
    const val SHARE_EPSILON: Double = 1e-9
}
