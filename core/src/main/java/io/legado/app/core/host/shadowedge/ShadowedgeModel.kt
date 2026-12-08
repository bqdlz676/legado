package io.legado.app.core.host.shadowedge

/**
 * 书页圆角边影契约：按页面宽度与圆角半径推算四角阴影带宽度、内缘起点与裁切标记，
 * 纯 JVM 整数内核，不持有 UI / 平台类型；本包与其他 host 子目录互不 import。
 */

/** 书页四角枚举，顺序固定为左上、右上、左下、右下。 */
enum class Corner {
    TopLeft,
    TopRight,
    BottomLeft,
    BottomRight,
}

/**
 * 单角阴影带结果（不可变，外部只读）。
 *
 * @property corner 所属角。
 * @property bandWidth 阴影带宽度（整数像素口径）。
 * @property innerStart 内缘横向起点：左角自左边起算，右角自右边回算。
 * @property clipped 该角是否需要裁切（带宽吃掉圆角）。
 */
data class CornerBand(
    val corner: Corner,
    val bandWidth: Int,
    val innerStart: Int,
    val clipped: Boolean,
)

/**
 * 圆角边影快照（不可变，外部只读）。
 *
 * @property pageWidth 页面宽度（整数像素口径）。
 * @property cornerRadius 圆角半径。
 * @property bands 四角阴影带，按 [Corner] 固定顺序。
 * @property clipRequired 任一角需要裁切即为真。
 * @property lastMs 最近一次事件的调用方时间戳。
 */
data class EdgeState(
    val pageWidth: Int,
    val cornerRadius: Int,
    val bands: List<CornerBand>,
    val clipRequired: Boolean,
    val lastMs: Long,
)

/** 事件封闭集合：测量版面、收窄圆角、复位；迁移规则收口在 [ShadowedgeHost]。 */
sealed interface EdgeEvent {
    /** 按页面宽度与圆角半径测量四角阴影带。 */
    data class Measure(val pageWidth: Int, val cornerRadius: Int, val nowMs: Long) : EdgeEvent

    /** 圆角半径按增量收窄；delta ≤0 被拒。 */
    data class Shrink(val delta: Int, val nowMs: Long) : EdgeEvent

    /** 复位到零宽空态。 */
    data class Reset(val nowMs: Long) : EdgeEvent
}

/** 处置标记：常规 / 越界钳制 / 需裁切 / 拒入 / 非法输入。 */
enum class EdgeMark {
    PLAIN,

    /** 半径越界被钳回合法区间。 */
    CLAMPED,

    /** 阴影带需要裁切。 */
    CLIPPED,

    /** 增量非正或 Failed 态下事件被挡回。 */
    REJECTED,

    /** 页宽为负或时间戳非法，状态机进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded / Empty / Failed，禁止 null 兜底。 */
enum class EdgeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
