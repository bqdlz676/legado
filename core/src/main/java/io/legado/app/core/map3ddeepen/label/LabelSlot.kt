package io.legado.app.core.map3ddeepen.label

/**
 * 已占位槽：轴对齐矩形，供同 kind 标注重叠检测（纯 JVM 不可变）。
 *
 * 为什么用半开区间判定重叠：两条标注边贴边（x + w == 另一槽 x）时文字不压字，不应判
 * 重叠；闭区间会把贴边误判为冲突，导致标注无故下移。
 */
data class LabelSlot(
    val id: String,
    val kind: String,
    val x: Double,
    val y: Double,
    val width: Double,
    val height: Double,
) {

    /** 右边界 x 坐标（半开，不含）。 */
    val right: Double get() = x + width

    /** 下边界 y 坐标（半开，不含）。 */
    val bottom: Double get() = y + height

    /** 与另一槽是否相交；边贴边不相交。 */
    fun overlaps(other: LabelSlot): Boolean {
        val xOverlap = x < other.right && right > other.x
        val yOverlap = y < other.bottom && bottom > other.y
        return xOverlap && yOverlap
    }
}
