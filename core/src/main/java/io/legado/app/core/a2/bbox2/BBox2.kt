package io.legado.app.core.a2.bbox2

/** 包围盒内的整数坐标点。 */
data class BBox2Point2(val x: Int, val y: Int)

/**
 * 整数轴对齐包围盒（闭区间）。
 *
 * maxX < minX 或 maxY < minY 记为退化盒：退化盒不包含任何点，交并运算按空盒收口，
 * 不抛异常、不产出负宽高。
 *
 * @param minX 左界（含）
 * @param minY 上界（含）
 * @param maxX 右界（含）
 * @param maxY 下界（含）
 */
data class BBox2(
    val minX: Int,
    val minY: Int,
    val maxX: Int,
    val maxY: Int,
) {
    /** 是否退化：任一轴上下界颠倒。 */
    val isDegenerate: Boolean get() = maxX < minX || maxY < minY

    /** 横向格点数；退化盒记 0。 */
    val width: Int get() = if (isDegenerate) 0 else maxX - minX + 1

    /** 纵向格点数；退化盒记 0。 */
    val height: Int get() = if (isDegenerate) 0 else maxY - minY + 1

    /** 点是否落在盒内；退化盒恒 false。 */
    fun contains(x: Int, y: Int): Boolean =
        !isDegenerate && x in minX..maxX && y in minY..maxY

    /** 另一盒是否被本盒完全包含；任一方退化返 false。 */
    fun containsBox(other: BBox2): Boolean =
        !isDegenerate && !other.isDegenerate &&
            other.minX >= minX && other.maxX <= maxX &&
            other.minY >= minY && other.maxY <= maxY

    /**
     * 与另一盒求交；无交、任一方退化返 null。
     * 边相切（共享一条边或一个点）仍算有交，交盒为单像素或线段。
     */
    fun intersect(other: BBox2): BBox2? {
        if (isDegenerate || other.isDegenerate) return null
        val ix1 = maxOf(minX, other.minX)
        val iy1 = maxOf(minY, other.minY)
        val ix2 = minOf(maxX, other.maxX)
        val iy2 = minOf(maxY, other.maxY)
        if (ix2 < ix1 || iy2 < iy1) return null
        return BBox2(ix1, iy1, ix2, iy2)
    }

    /**
     * 与另一盒求并；退化盒视作空盒：本盒退化返另一盒，另一盒退化返本盒。
     */
    fun union(other: BBox2): BBox2 {
        if (isDegenerate) return other
        if (other.isDegenerate) return this
        return BBox2(
            minOf(minX, other.minX),
            minOf(minY, other.minY),
            maxOf(maxX, other.maxX),
            maxOf(maxY, other.maxY),
        )
    }

    companion object {
        /** 由点集求包围盒；空集返 null。 */
        fun ofPoints(points: List<BBox2Point2>): BBox2? {
            if (points.isEmpty()) return null
            val xs = points.map { it.x }
            val ys = points.map { it.y }
            return BBox2(xs.min(), ys.min(), xs.max(), ys.max())
        }
    }
}
