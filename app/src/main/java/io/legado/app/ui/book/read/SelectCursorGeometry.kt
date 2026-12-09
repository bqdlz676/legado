package io.legado.app.ui.book.read

/**
 * 文字选择手柄（选区光标）位置与触摸范围换算（纯 JVM，不持 View / Context）。
 *
 * 〔来源〕旧实现内联于已下线的 `ReadBookActivity`：光标视图在选区外侧和下方留有内边距
 * 以扩大触摸范围，图标尖端仍对齐选区边界。C4A 选区标注簇（B4-22）Compose 手柄重写时
 * 直接调用本换算，不再在手势回调里手算偏移。
 *
 * 〔坐标系约定〕
 *  - [anchorX] / [anchorY]：选区起止锚点（图标尖端对齐处）在阅读页内的坐标，px；
 *  - 开始手柄图标右上角对齐选区起点，结束手柄图标左上角对齐选区终点；
 *  - 手柄向下扩触摸范围，不向上遮挡选区所在行；
 *  - [viewWidth]：开始手柄视图总宽（图标宽 + 外侧内边距）；[paddingRight] / [paddingLeft]
 *    为视图内朝选区一侧的内边距，dp 口径与测试常量一致。
 */
internal object SelectCursorGeometry {

    /** 开始手柄图标的右上角对齐选区起点：返回手柄视图左缘 x。 */
    fun startCursorX(anchorX: Float, viewWidth: Int, paddingRight: Int): Float =
        anchorX - viewWidth + paddingRight

    /** 结束手柄图标的左上角对齐选区终点：返回手柄视图左缘 x。 */
    fun endCursorX(anchorX: Float, paddingLeft: Int): Float = anchorX - paddingLeft

    /** 手柄视图上缘 y：向下扩触摸范围，顶部贴行底（锚点行）。 */
    fun cursorY(anchorY: Float, paddingTop: Int): Float = anchorY - paddingTop

    /**
     * 按下点到图标中心的偏移。拖动时按下原始坐标加上该偏移，
     * 按在图标外的触摸范围内也等同于按住图标中心，选区不会跳动。
     *
     * @param touch 按下点在手柄视图内的坐标
     * @param leadingPadding 视图内朝选区一侧的内边距
     * @param iconSize 图标边长
     */
    fun touchOffset(touch: Float, leadingPadding: Int, iconSize: Int): Float =
        leadingPadding + iconSize / 2f - touch
}
