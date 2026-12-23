package io.legado.app.core.host.brocadestep

// 单元净空模型：单元边长与线宽推单元内净空、是否糊地与建议线宽，纯 JVM 纯整数。

/** 净空归因：READY 净空充足；CELL_ZERO 单元为零；MUSHY 糊地；OVERRUN 线宽压穿；INVALID 入参非法。 */
enum class StepReason {
    READY,
    CELL_ZERO,
    MUSHY,
    OVERRUN,
    INVALID,
}

/** 净空结论（全部整数，禁 null 兜底）。 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val cellSide: Int,
    val lineW: Int,
    val netClearance: Int,
    val mushy: Boolean,
    val suggestedLineW: Int,
    val sides: Int,
)

/** 事件封闭集合：壳层发动作，净空规则收口在 [BrocadestepHost]。 */
sealed interface StepEvent {

    /** 按单元边长、线宽推净空；负值零落 Failed，单元为零落 Empty，糊地落 Degraded。 */
    data class Inspect(
        val cellSide: Int,
        val lineW: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空净空结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 充足；CELL_ZERO 单元为零；MUSHY 糊地；OVERRUN 压穿；INVALID 入参非法。 */
enum class StepMark {
    READY,
    CELL_ZERO,
    MUSHY,
    OVERRUN,
    INVALID,
}

/** 宿主显式四态：Ready 充足；Degraded 糊地；Empty 单元为零；Failed 入参非法或压穿。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
