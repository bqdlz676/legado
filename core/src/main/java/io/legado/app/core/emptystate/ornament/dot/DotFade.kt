package io.legado.app.core.emptystate.ornament.dot

/**
 * 墨点不透明度衰减：按距画心距离由内向外渐淡；钳在 [MIN_OPACITY, 1]，
 * 中心点不低于下限，避免最内圈点被压成透明。
 */
object DotFade {

    /** 衰减下限：再远的点也保留这一层淡墨，不露空。 */
    const val MIN_OPACITY: Float = 0.15f

    /** 中心点不透明度上限。 */
    const val MAX_OPACITY: Float = 1.0f

    /**
     * @param distance 距画心距离（抽象像素）；负距离钳 0。
     * @param maxDistance 满衰减距离；≤0 兜底为 1，避免除零。
     */
    fun opacityAt(distance: Int, maxDistance: Int): Float {
        val d = distance.coerceAtLeast(0)
        val m = maxDistance.coerceAtLeast(1)
        val ratio = d.toFloat() / m
        val raw = MAX_OPACITY - ratio * (MAX_OPACITY - MIN_OPACITY)
        return raw.coerceIn(MIN_OPACITY, MAX_OPACITY)
    }
}
