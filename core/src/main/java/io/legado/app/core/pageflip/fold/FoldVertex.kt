package io.legado.app.core.pageflip.fold

/**
 * 卷角多边形顶点（页坐标系，y 向下，单位与页面尺寸一致）。
 *
 * @property x 横向坐标
 * @property y 纵向坐标
 *
 * 〔为什么用不可变数据类〕顶点只是几何值，不挂状态；同输入两次构造必相等，便于单测回查。
 */
data class FoldVertex(val x: Double, val y: Double) {

    /** 非有限值判定：脏点不进多边形，由拓扑校验拦回。 */
    fun isFinite(): Boolean = x.isFinite() && y.isFinite()
}
