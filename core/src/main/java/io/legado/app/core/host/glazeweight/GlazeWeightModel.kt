package io.legado.app.core.host.glazeweight

// 模型层：批次条目、权重方案、错误码与四态状态，纯数据不排序。
// 为什么方案枚举内置权重比例：两套权重可切，比例写死在枚举里，Host 不散落魔法数。

/** 排序权重方案：均衡双权与成品优先两套，调用方按需切换。 */
enum class GlazeWeightScheme(
    val yieldWeight: Double,
    val gradeWeight: Double,
    val label: String
) {
    /** 均衡：成品率与釉面等级各占一半，适合整批验收对比。 */
    DUAL_BALANCED(0.5, 0.5, "均衡双权"),

    /** 成品优先：成品率七成、釉面三成，适合先保出窑数量的排产场景。 */
    DUAL_YIELD_HEAVY(0.7, 0.3, "成品优先")
}

/** 条目成色分级：按釉面等级划优质 / 合格 / 待整，只作验收提示。 */
enum class GlazeRowTier(val label: String) {
    /** 优质：等级 85 以上，釉面光洁度达标。 */
    PRIME("优质"),

    /** 合格：等级 60 到 85，允许出厂。 */
    PASS("合格"),

    /** 待整：等级 60 以下，需复烧或拣选。 */
    REWORK("待整")
}

/** 错误码：条目字段与 TopK 参数分开记，定位时不用整批回查。 */
enum class GlazeWeightCode {
    /** 条目合法，排序完成。 */
    READY,

    /** 条目列表为空，归入空态。 */
    EMPTY,

    /** TopK 小于 1，取不出榜首。 */
    BAD_TOPK,

    /** 成品率非法：NaN 或越出 0..1。 */
    BAD_YIELD,

    /** 釉面等级非法：NaN 或越出 0..100。 */
    BAD_GRADE,

    /** 件数非法：NaN 或负值。 */
    BAD_COUNT,

    /** 批次号为空，排序后无法对账。 */
    BAD_ID
}

/**
 * 批次条目：batchId 为对账键，yield 成品率 0..1，grade 釉面等级 0..100，count 件数 ≥0。
 * 适用条件：同一批坯件入同一窑位；跨窑位的条目应先在外部合并。
 */
data class GlazeWeightEntry(
    val batchId: String,
    val yield: Double,
    val grade: Double,
    val count: Int
)

/** 四态密封类：Ready 带排序快照，Failed 带错误码与条目定位。 */
sealed class GlazeWeightState {

    /** 就绪：排序与贡献分解完成。 */
    data class Ready(val stats: GlazeWeightStats) : GlazeWeightState()

    /** 降级：条目可排但存在重复批次号，快照仍出，note 注明重复键。 */
    data class Degraded(val stats: GlazeWeightStats, val note: String) : GlazeWeightState()

    /** 空态：没有条目可排。 */
    object Empty : GlazeWeightState()

    /** 失败：条目或参数非法，code 标明类别，reason 带条目号。 */
    data class Failed(val code: GlazeWeightCode, val reason: String) : GlazeWeightState()
}
