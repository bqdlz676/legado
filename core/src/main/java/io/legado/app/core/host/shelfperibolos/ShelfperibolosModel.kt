package io.legado.app.core.host.shelfperibolos

/**
 * 书架外沿留白与可容纳列数纯数据模型（纯 JVM；本包与其他 host 子包互不 import）。
 */

/** 外沿规格：widthPx 屏宽、spinePx 书脊宽、gapPx 列间距、marginPx 目标外边距，单位 px。 */
data class PeribolosSpec(
    val widthPx: Float,
    val spinePx: Float,
    val gapPx: Float,
    val marginPx: Float,
)

/** 排布结果：columns 列数；occupiedPx 已占用宽；outerMarginPx 左右均分留白；leftoverPx 总余量。 */
data class PeribolosState(
    val columns: Int,
    val occupiedPx: Float,
    val outerMarginPx: Float,
    val leftoverPx: Float,
)

/** 事件封闭集合：钳制、零列与排布校验规则收口在 [ShelfperibolosHost]。 */
sealed interface PeribolosEvent {
    /** 设屏宽 px。 */
    data class SetCanvas(val widthPx: Float) : PeribolosEvent

    /** 设书脊宽 px。 */
    data class SetSpine(val spinePx: Float) : PeribolosEvent

    /** 设列间距 px。 */
    data class SetGap(val gapPx: Float) : PeribolosEvent

    /** 设目标外边距 px。 */
    data class SetMargin(val marginPx: Float) : PeribolosEvent

    /** 执行排布；放不下一列时列数为 0，计 rejected（判据⑤）。 */
    data object Pack : PeribolosEvent

    /** 复位到未设画布态；累计统计不清零。 */
    data object Reset : PeribolosEvent
}

/** 收口标记：常规 / 越界钳制 / 被拒 / 非法输入。 */
enum class PeribolosMark {
    PLAIN,
    CLAMPED,
    REJECTED,
    INVALID,
}

/** 宿主四态：Ready / Degraded（clamped 或零列）/ Empty（未设画布）/ Failed（判据⑥）。 */
enum class PeribolosStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
