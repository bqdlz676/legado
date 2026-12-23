package io.legado.app.core.scrollletter.threadbind

/**
 * 奇偶页镜像纯函数 · 装订侧随页别翻边（无状态、无随机）。
 * 为什么单列：双面书页展开时，装订线在奇数页左、偶数页右；镜像方向是分栏槽位左缘 /
 * 右缘折算的判据端口，与均分公式解耦后可单独压测奇偶对照。
 */

/** 装订侧：左 / 右。 */
enum class BindingSide {
    /** 装订边在左（奇数页）。 */
    LEFT,

    /** 装订边在右（偶数页）。 */
    RIGHT,
}

/**
 * 镜像方向纯函数集合；同页别两次判定逐位一致。
 */
object ThreadBindMirror {

    /**
     * 装订侧：奇数页在左，偶数页翻页后装订侧在右。
     * @param side 页别。
     */
    fun bindingSide(side: FolioSide): BindingSide =
        if (side == FolioSide.ODD) BindingSide.LEFT else BindingSide.RIGHT

    /**
     * 版心左缘（格，相对页缘）：奇数页装订边距压左，左缘即边距；
     * 偶数页装订边距压右，左侧为翻口，左缘取 0。
     */
    fun innerLeftEdge(sideMarginCells: Float, side: FolioSide): Float =
        if (side == FolioSide.ODD) sideMarginCells else 0f

    /**
     * 版心右缘（格，相对页缘）：偶数页装订边距压右，右缘扣边距；
     * 奇数页右侧为翻口，右缘取整页宽。
     * @param pageWidthCells 页宽（格）。
     * @param sideMarginCells 装订侧边距（格）。
     * @param side 页别。
     */
    fun innerRightEdge(
        pageWidthCells: Float,
        sideMarginCells: Float,
        side: FolioSide,
    ): Float =
        if (side == FolioSide.EVEN) pageWidthCells - sideMarginCells else pageWidthCells

    /**
     * 是否镜像页：偶数页装订侧翻到右边，记 `true`，供接线层做镜像描边核对。
     */
    fun isMirrored(side: FolioSide): Boolean = side == FolioSide.EVEN
}
