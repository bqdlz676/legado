package io.legado.app.core.emptystate.skeleton.shape

/** 骨架排布形态：单列列表，或按宽度档分列的网格。 */
enum class BoneArrangement {

    /** 列表：单列通栏，条目自上而下堆叠。 */
    List,

    /** 网格：列数随可用宽分档，列间距固定。 */
    Grid,
}

/**
 * 网格 / 列表单格落位几何。
 *
 * @param index 条目全局序号，0 起始。
 * @param row 所在行序。
 * @param col 所在列序。
 * @param x 格左缘横坐标。
 * @param y 格上缘纵坐标。
 * @param width 格宽，按列数与固定列间距均分。
 * @param height 格高，由上层按条目型给出。
 */
data class BoneCell(
    val index: Int,
    val row: Int,
    val col: Int,
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

/**
 * 骨架网格排布：列表与外框（网格）两种形态共用一套均分几何。
 *
 * 为什么列数按宽度档而不是每屏现算：窄屏两列、中屏三列、宽屏四列，档间跳变才稳定；列间距
 * 固定常量，格宽由可用宽扣掉列间距后均分，避免不同页面各取间距出现对齐错位。纯几何计算，
 * 不碰时间 / 随机 / IO。
 */
object BoneGrid {

    /** 网格固定列间距（抽象像素）；行间距默认同值，可在 [arrange] 覆写。 */
    const val COLUMN_GAP: Int = 12

    private const val LIST_COLUMNS: Int = 1
    private const val NARROW_MAX_WIDTH: Int = 360
    private const val MEDIUM_MAX_WIDTH: Int = 600

    /**
     * 网格列数分档：窄屏（<360）两列，中屏（360–599）三列，宽屏（≥600）四列；
     * 宽 ≤0 按窄屏兜底两列，不返 0 列。
     */
    fun columnsForWidth(availableWidth: Int): Int = when {
        availableWidth < NARROW_MAX_WIDTH -> 2
        availableWidth < MEDIUM_MAX_WIDTH -> 3
        else -> 4
    }

    /**
     * 把 [itemCount] 个条目排进列表或网格。
     *
     * @param itemCount 条目数；≤0 返回空表。
     * @param arrangement 列表 / 网格；列表恒为单列。
     * @param availableWidth 容器可用宽。
     * @param cellHeight 单格高；≤0 兜底为 1。
     * @param rowGap 行间距；默认取 [COLUMN_GAP]。
     */
    fun arrange(
        itemCount: Int,
        arrangement: BoneArrangement,
        availableWidth: Int,
        cellHeight: Int,
        rowGap: Int = COLUMN_GAP,
    ): List<BoneCell> {
        val count = itemCount.coerceAtLeast(0)
        if (count == 0) return emptyList()

        val cols = if (arrangement == BoneArrangement.List) LIST_COLUMNS else columnsForWidth(availableWidth)
        val width = availableWidth.coerceAtLeast(0)
        val cellWidth = ((width - COLUMN_GAP * (cols - 1)) / cols)
            .coerceAtLeast(BoneLayout.MIN_BLOCK_WIDTH)
        val height = cellHeight.coerceAtLeast(1)
        val gap = rowGap.coerceAtLeast(0)

        return List(count) { index ->
            val row = index / cols
            val col = index % cols
            BoneCell(
                index = index,
                row = row,
                col = col,
                x = col * (cellWidth + COLUMN_GAP),
                y = row * (height + gap),
                width = cellWidth,
                height = height,
            )
        }
    }
}
