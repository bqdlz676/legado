package io.legado.app.core.text.layout.grid

/**
 * 书写模式：决定栏序号从哪一侧起排。
 * 〔为什么横竖分两套〕横排读者视线从左向右起，竖排汉文由右向左读；同一套栏位序号
 * 在两种模式下落点方位相反，必须由本件按模式翻好，断行层不重复判横竖。
 */
enum class WritingMode {

    /** 横排：栏序号 0 从左沿起排，序号递增向右。 */
    HORIZONTAL,

    /** 竖排：栏序号 0 从右沿起排，序号递增向左。 */
    VERTICAL,
}

/**
 * 对开页方位：左页 / 右页 / 单页。
 * 〔书脊口径〕书脊在两页相邻侧：左页书脊在右，右页书脊在左；单页无跨页镜像。
 */
enum class PageLayoutSide {

    /** 对开左页：翻开后位于左侧。 */
    LEFT,

    /** 对开右页：翻开后位于右侧。 */
    RIGHT,

    /** 单页：无书脊，左右不翻转。 */
    SINGLE,
}

/**
 * 栏位方位与对页镜像：纯几何翻转，不读平台状态、不做绘制。
 */
object Gutter {

    /**
     * 按书写模式落栏位。
     * 横排沿用网格从左到右的次序；竖排把每个栏位在版心宽内水平镜像并反向给出，
     * 逻辑序号 0 落在最右沿。镜像只翻左右，上下方位不动。
     */
    fun columnsOf(grid: ColumnGrid, mode: WritingMode): List<ColumnSlot> = when (mode) {
        WritingMode.HORIZONTAL -> grid.columns

        WritingMode.VERTICAL -> grid.columns.asReversed().map { slot ->
            slot.copy(x = grid.areaWidth - slot.x - slot.width)
        }
    }

    /**
     * 对开页左右对称镜像：把矩形在页面宽内水平翻转，天头地脚不动。
     * [PageLayoutSide.SINGLE] 单页无书脊，原样返回；LEFT 与 RIGHT 互为翻转，
     * 翻转两次回到原矩形。
     *
     * @param rect 待镜像矩形（页面坐标系）。
     * @param pageWidth 页面宽；镜像后右沿贴回页面右沿。
     * @param side 本页方位；仅 LEFT / RIGHT 触发翻转。
     */
    fun mirrorFor(rect: TextArea, pageWidth: Float, side: PageLayoutSide): TextArea = when (side) {
        PageLayoutSide.SINGLE -> rect
        PageLayoutSide.LEFT, PageLayoutSide.RIGHT ->
            rect.copy(x = pageWidth - rect.x - rect.width)
    }
}
