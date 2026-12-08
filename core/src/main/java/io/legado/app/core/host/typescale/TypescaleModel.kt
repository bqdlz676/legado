package io.legado.app.core.host.typescale

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class TypescaleHostState {
    /** 基准字号与档位均在舒适区间，分级结果可直接上屏。 */
    Ready,

    /** 基准字号落在边缘区间，可用但建议提示用户回调。 */
    Degraded,

    /** 尚未发起过分级评估。 */
    Empty,

    /** 档位越界、基准字号非正或超出硬上限。 */
    Failed,
}

/** 一次字号分级结论：基准字号、档位、各级字号、首行缩进与标点占位宽。 */
data class TypescaleResult(
    val baseFontPx: Int,
    val level: Int,
    val fontPx: Int,
    val firstLineIndentPx: Int,
    val punctuationSlotPx: Int,
    val atMs: Long,
)

/** 事件封闭集合：调度侧只翻译事件，分级判定收口在 Host。 */
sealed interface TypescaleEvent {

    /** 发起一次分级：基准字号（px）、档位（-2…+4）；nowMs 由外部携带。 */
    data class Evaluate(
        val baseFontPx: Int,
        val level: Int,
        val nowMs: Long,
    ) : TypescaleEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : TypescaleEvent
}

/**
 * 不可变状态快照（外部只读）。
 *
 * 尚未评估时 latest 取一条全零占位结论，不做 null 兜底。
 */
data class TypescaleState(
    val latest: TypescaleResult,
    val history: List<TypescaleResult>,
)
