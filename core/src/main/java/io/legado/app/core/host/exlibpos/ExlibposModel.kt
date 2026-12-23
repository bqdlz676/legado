package io.legado.app.core.host.exlibpos

/**
 * 书脊票位度量契约（纯 JVM 整数几何：书脊厚度与票位比例 → 距上沿距离、文字区冲突、建议位）。
 *
 * 本包与其他 host 子目录互不 import：建议位枚举、状态快照、事件封闭集合、处置标记、
 * 四态枚举各自在此声明，不持有 UI / 平台类型。
 */

/** 建议位：贴上沿 / 居中 / 贴下沿 / 移入侧带（与文字区避让）。 */
enum class PosSlot {
    TOP,
    MIDDLE,
    BOTTOM,
    SIDEBAND,
}

/** 票位度量快照（不可变，外部只读）。 */
data class ExlibposState(
    val spineThickness: Int,
    val ratioPerMille: Int,
    val plateH: Int,
    val textTop: Int,
    val textBottom: Int,
    val offsetTop: Int,
    val conflict: Boolean,
    val suggestion: PosSlot,
)

/** 事件封闭集合：落位、复位；迁移规则收口在 [ExlibposHost]。 */
sealed interface ExlibposEvent {
    /** 落位：书脊厚度、票位比例（千分比 0..1000）、票高、文字区上下沿（判据①②③）。 */
    data class Place(
        val spineThickness: Int,
        val ratioPerMille: Int,
        val plateH: Int,
        val textTop: Int,
        val textBottom: Int,
    ) : ExlibposEvent

    /** 复位到无位态。 */
    data object Reset : ExlibposEvent
}

/** 处置标记：常规 / 撞文字区 / 比例钳制 / 拒入 / 空位。 */
enum class ExlibposMark {
    PLAIN,

    /** 票身纵段与文字区相交（判据③）。 */
    CONFLICT,

    /** 比例越界被钳回 [0,1000]（判据②）。 */
    CLAMPED,

    /** 负尺寸拒入，或 Failed 态挡回。 */
    REJECTED,

    /** 书脊厚度或票高为 0（判据①）。 */
    EMPTY,
}

/** 宿主四态：Ready / Degraded(撞区或钳制) / Empty(厚度或票高为 0) / Failed(负尺寸)。 */
enum class ExlibposStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
