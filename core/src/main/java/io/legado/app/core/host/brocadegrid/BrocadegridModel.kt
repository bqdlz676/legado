package io.legado.app.core.host.brocadegrid

// 版心铺格模型：版心宽高与锦地单元推横纵单元数、余边与是否需对称补边，纯 JVM 纯整数。

/** 铺格归因：READY 铺格正常；EMPTY_PAGE 版心为空；WIDE_REMAINDER 余边过半；INVALID 入参非法。 */
enum class GridReason {
    READY,
    EMPTY_PAGE,
    WIDE_REMAINDER,
    INVALID,
}

/** 铺格结论（全部整数，禁 null 兜底）。 */
data class GridResolution(
    val reason: GridReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val pageWidth: Int,
    val pageHeight: Int,
    val cellW: Int,
    val cellH: Int,
    val cols: Int,
    val rows: Int,
    val remW: Int,
    val remH: Int,
    val needPad: Boolean,
    val symmetricPad: Boolean,
    val wideRemainder: Boolean,
)

/** 事件封闭集合：壳层发动作，铺格规则收口在 [BrocadegridHost]。 */
sealed interface GridEvent {

    /** 按版心宽高与单元铺格；负值或单元为零落 Failed，版心为零落 Empty，余边过半落 Degraded。 */
    data class Inspect(
        val pageWidth: Int,
        val pageHeight: Int,
        val cellW: Int,
        val cellH: Int,
        val nowMs: Long,
    ) : GridEvent

    /** 复位：清空铺格结论（累计统计不清零）。 */
    data object Reset : GridEvent
}

/** 收口标记：READY 正常；EMPTY_PAGE 版心为空；WIDE_REMAINDER 余边过宽；INVALID 入参非法。 */
enum class GridMark {
    READY,
    EMPTY_PAGE,
    WIDE_REMAINDER,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 余边过宽；Empty 版心为空；Failed 入参非法。 */
sealed interface GridStage {

    data object Ready : GridStage

    data object Degraded : GridStage

    data object Empty : GridStage

    data object Failed : GridStage
}
