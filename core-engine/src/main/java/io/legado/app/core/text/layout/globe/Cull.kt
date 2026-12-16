package io.legado.app.core.text.layout.globe

/**
 * 背面剔除裁决。
 *
 * 口径：相机方向向量与点法线做点积；>0.05 可见，<−0.05 背面，
 * 中间 [-0.05, 0.05] 为擦边带，渲染侧需淡出，否则球缘会出现硬切。
 */
object Cull {

    /** 擦边半带宽：点积绝对值在此带内判 [GlobeFlag.EDGE_FADE]。 */
    private const val EDGE_BAND: Double = 0.05

    fun evaluate(camera: Vec3, normal: Vec3): GlobeFlag {
        if (camera.isZero || normal.isZero) return GlobeFlag.INVALID

        val dot = camera.dot(normal)
        if (!dot.isFinite()) return GlobeFlag.INVALID

        return when {
            dot in -EDGE_BAND..EDGE_BAND -> GlobeFlag.EDGE_FADE
            dot < 0.0 -> GlobeFlag.BACK
            else -> GlobeFlag.FRONT
        }
    }
}
