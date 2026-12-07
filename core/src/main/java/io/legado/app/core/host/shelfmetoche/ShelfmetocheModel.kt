package io.legado.app.core.host.shelfmetoche

/**
 * 层间缝隙与跨层对齐纯数据模型（纯 JVM；本包与其他 host 子包互不 import）。
 */

/** 对齐规格：tolerancePx 对齐容差 px。 */
data class MetocheSpec(
    val tolerancePx: Float,
)

/** 对齐结果：firstOffset 首列错位；lastOffset 末列错位；correctionPx 修正量；aligned 是否对齐。 */
data class MetocheState(
    val firstOffset: Float,
    val lastOffset: Float,
    val correctionPx: Float,
    val aligned: Boolean,
    val upperCount: Int,
    val lowerCount: Int,
)

/** 事件封闭集合：空层 / 错长与超差校验规则收口在 [ShelfmetocheHost]。 */
sealed interface MetocheEvent {
    /** 设对齐容差 px。 */
    data class SetTolerance(val tolerancePx: Float) : MetocheEvent

    /** 设上层列位 px 序列。 */
    data class SetUpper(val positions: List<Float>) : MetocheEvent

    /** 设下层列位 px 序列。 */
    data class SetLower(val positions: List<Float>) : MetocheEvent

    /** 对齐校验；空层 / 长度不一致被拒，计 rejected（判据⑤）。 */
    data object Align : MetocheEvent

    /** 复位到未设层态；累计统计不清零。 */
    data object Reset : MetocheEvent
}

/** 收口标记：常规对齐 / 超差错位 / 被拒 / 非法输入。 */
enum class MetocheMark {
    PLAIN,
    MISALIGNED,
    REJECTED,
    INVALID,
}

/** 宿主四态：Ready / Degraded（超差错位）/ Empty（未设层）/ Failed（判据⑥）。 */
enum class MetocheStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
