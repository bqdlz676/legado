package io.legado.app.core.emptystate.ornament.ring

/**
 * 墨渍环：外径、内径与偏心率档。环带 = 内径到外径之间的渍痕；内径必须小于外径。
 *
 * @param outerRadius 外径（抽象像素）。
 * @param innerRadius 内径（抽象像素）；构造期钳到外径之内。
 * @param eccentricityTier 偏心率档 1..3，越大环越扁。
 */
data class InkRing(
    val outerRadius: Int,
    val innerRadius: Int,
    val eccentricityTier: Int,
) {

    /** 偏心率（0..1），由档换算；档 3 最扁，档 1 最圆。 */
    val eccentricity: Float
        get() = eccentricityTier.coerceIn(1, 3) / 3f

    companion object {

        /** 半径最小兜底值。 */
        const val MIN_RADIUS: Int = 1

        /**
         * 建环：内径 ≥ 外径时向内收为外径的一半，保证内环不顶破外环；
         * 偏心率档钳到 1..3，不抛异常。
         */
        fun create(outerRadius: Int, innerRadius: Int, eccentricityTier: Int): InkRing {
            val outer = outerRadius.coerceAtLeast(MIN_RADIUS)
            val inner = if (innerRadius >= outer) outer / 2 else innerRadius.coerceAtLeast(0)
            return InkRing(
                outerRadius = outer,
                innerRadius = inner,
                eccentricityTier = eccentricityTier.coerceIn(1, 3),
            )
        }
    }
}
