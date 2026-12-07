package io.legado.app.core.host.exlibris

/**
 * 藏书票贴附度量契约（纯 JVM 整数几何：票宽高与版心框 → 贴附框、边距、是否需缩印）。
 *
 * 本包与其他 host 子目录互不 import：矩形、状态快照、事件封闭集合、处置标记、
 * 四态枚举各自在此声明，不持有 UI / 平台类型。
 */

/** 整数矩形（不可变，外部只读），宽高均为整数像素。 */
data class PlateRect(
    val width: Int,
    val height: Int,
)

/** 贴附度量快照（不可变，外部只读）。 */
data class ExlibrisState(
    val plate: PlateRect,
    val box: PlateRect,
    val frame: PlateRect,
    val marginX: Int,
    val marginY: Int,
    val padding: Int,
    val shrinkNeeded: Boolean,
    val scalePercent: Int,
)

/** 事件封闭集合：量取票与版心、调票芯内边距、复位；迁移规则收口在 [ExlibrisHost]。 */
sealed interface ExlibrisEvent {
    /** 量取票与版心尺寸（判据①②）。 */
    data class Measure(
        val plateW: Int,
        val plateH: Int,
        val boxW: Int,
        val boxH: Int,
    ) : ExlibrisEvent

    /** 调整票芯内边距（判据④）。 */
    data class SetPadding(val v: Int) : ExlibrisEvent

    /** 复位到无票态。 */
    data object Reset : ExlibrisEvent
}

/** 处置标记：常规接受 / 需缩印 / 内边距钳制 / 拒入 / 空票。 */
enum class ExlibrisMark {
    PLAIN,

    /** 票大过版心，按整数比例缩印落框（判据②）。 */
    SHRUNK,

    /** 内边距越界被钳回（判据④）。 */
    CLAMPED,

    /** 负尺寸拒入，或 Failed 态挡回。 */
    REJECTED,

    /** 票或版心尺寸为 0（判据③）。 */
    EMPTY,
}

/** 宿主四态：Ready / Degraded(缩印或钳制) / Empty(票或版心为 0) / Failed(负尺寸)。 */
enum class ExlibrisStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
