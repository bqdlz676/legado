package io.legado.app.core.a2.frustum2

/** 包围球与视锥的可见性判定结果。 */
enum class Visibility {
    /** 完全落在至少一个平面外侧，剔除。 */
    OUTSIDE,

    /** 六个平面内侧都留有裕量，保留。 */
    INSIDE,

    /** 跨越某个平面边界，保留（交由精细剔除再判）。 */
    INTERSECT,
}

/**
 * 视锥可见性判定结果。
 *
 * @param verdict 可见性类别
 * @param invalid 半径为负（已兜底取 0）或球心含非数值，结果不可信
 */
data class CullResult(
    val verdict: Visibility,
    val invalid: Boolean,
)

/**
 * 包围球视锥剔除器。
 *
 * 为什么跨越也算保留：剔除是保守优化，宁可多留一个相交球进精细阶段，也不能把部分
 * 可见的物体剔掉；只有整颗球都越过平面才判 outside。负半径没有几何意义，兜底取 0
 * 并标 invalid，避免负半径把穿透量反号、把内球判到外侧。
 */
object FrustumCull {

    /** 判定裕量容差：法向与距离均为双精度，残留误差在此之内按相切处理。 */
    private const val EPSILON: Double = 1e-9

    /**
     * 用六平面 [planes] 判球心 ([cx],[cy],[cz])、半径 [radius] 的包围球。
     *
     * 空平面列表视为全在内（保守保留）；半径为负判 invalid 取 0；球心非数值判 invalid。
     */
    fun test(planes: List<Plane3>, cx: Double, cy: Double, cz: Double, radius: Double): CullResult {
        val invalid = radius < 0.0 || cx.isNaN() || cy.isNaN() || cz.isNaN() || radius.isNaN()
        val r = if (invalid) 0.0 else radius
        if (planes.isEmpty()) {
            return CullResult(Visibility.INSIDE, invalid)
        }

        var intersect = false
        for (plane in planes) {
            if (plane.invalid) continue
            val dot = plane.nx * cx + plane.ny * cy + plane.nz * cz
            val signed = plane.distance - dot
            if (signed + r < -EPSILON) {
                return CullResult(Visibility.OUTSIDE, invalid)
            }
            if (signed - r < EPSILON) {
                intersect = true
            }
        }
        val verdict = if (intersect) Visibility.INTERSECT else Visibility.INSIDE
        return CullResult(verdict, invalid)
    }
}
