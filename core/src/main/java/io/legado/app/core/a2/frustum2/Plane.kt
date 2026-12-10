package io.legado.app.core.a2.frustum2

import kotlin.math.hypot
import kotlin.math.sin

/**
 * 视锥裁剪平面（向外法向，内部满足 n·p ≤ distance）。
 *
 * @param nx 法向 x 分量（归一后）
 * @param ny 法向 y 分量（归一后）
 * @param nz 法向 z 分量（归一后）
 * @param distance 平面距原点的有符号偏移；退化输入兜底 0
 * @param renormalized 原始法向未归一，已重新单位化
 * @param invalid 距离 ≤0、法向零长或含非数值，平面不可信
 */
data class Plane3(
    val nx: Double,
    val ny: Double,
    val nz: Double,
    val distance: Double,
    val renormalized: Boolean,
    val invalid: Boolean,
)

/**
 * 视锥六平面构造器。
 *
 * 为什么法向必须单位化：包围球与平面求穿透量时，距离阈值要与法向同量纲；未归一的
 * 法向会把球半径放大或缩小，边缘相切的球会被误剔或误留。长度偏离 1 超阈值才归一，
 * 避免每次构造都做无谓开方。
 */
object PlaneFactory {

    /** 法向长度与 1 的容差；小于此偏差视为已归一，不动。 */
    private const val UNIT_EPSILON: Double = 1e-6

    /** 六平面名：左 / 右 / 下 / 上 / 近 / 远。 */
    const val PLANE_LEFT: String = "left"
    const val PLANE_RIGHT: String = "right"
    const val PLANE_BOTTOM: String = "bottom"
    const val PLANE_TOP: String = "top"
    const val PLANE_NEAR: String = "near"
    const val PLANE_FAR: String = "far"

    /**
     * 显式构造一个平面。
     *
     * 距离 ≤0、法向零长或含 NaN 判 invalid，距离兜底 0；法向未归一标 renormalized
     * 并就地归一。
     */
    fun make(nx: Double, ny: Double, nz: Double, distance: Double): Plane3 {
        val invalid = distance <= 0.0 ||
            (nx == 0.0 && ny == 0.0 && nz == 0.0) ||
            nx.isNaN() || ny.isNaN() || nz.isNaN() || distance.isNaN()
        if (invalid) {
            return Plane3(0.0, 0.0, 0.0, 0.0, renormalized = false, invalid = true)
        }
        val len = hypot(hypot(nx, ny), nz)
        val renormalized = kotlin.math.abs(len - 1.0) > UNIT_EPSILON
        val sx = if (renormalized) nx / len else nx
        val sy = if (renormalized) ny / len else ny
        val sz = if (renormalized) nz / len else nz
        return Plane3(sx, sy, sz, distance, renormalized, invalid = false)
    }

    /**
     * 由垂直视场角 [fovDeg]、宽高比 [aspect]、近裁剪面 [near]、远裁剪面 [far] 求六平面。
     *
     * 视场角非法、宽高比非正、近面 ≤0 或远面不大于近面时，六平面一律判 invalid 占位，
     * 不返回半套几何；上层见到 invalid 应跳过本次剔除。
     */
    fun fromFrustum(fovDeg: Double, aspect: Double, near: Double, far: Double): List<Plane3> {
        val degenerate = fovDeg <= 0.0 || fovDeg >= 180.0 || aspect <= 0.0 ||
            near <= 0.0 || far <= near || fovDeg.isNaN() || aspect.isNaN()
        if (degenerate) {
            return List(6) { Plane3(0.0, 0.0, 0.0, 0.0, renormalized = false, invalid = true) }
        }
        val halfFov = Math.toRadians(fovDeg / 2.0)
        val h = sin(halfFov) * near / Math.cos(halfFov)
        val w = h * aspect

        fun unit(x: Double, y: Double, z: Double, distance: Double): Plane3 {
            val len = hypot(hypot(x, y), z)
            val renorm = kotlin.math.abs(len - 1.0) > UNIT_EPSILON
            return Plane3(x / len, y / len, z / len, distance = distance,
                renormalized = renorm, invalid = false)
        }

        // 外法向口径：内部满足 distance − n·p ≥ 0。近面外法向朝相机（+Z），
        // 其有符号偏移为负；这是几何推导的必然结果，不参与「距离 ≤0」退化判定。
        return listOf(
            unit(-near, 0.0, w, 0.0),   // left
            unit(near, 0.0, w, 0.0),    // right
            unit(0.0, -near, h, 0.0),  // bottom
            unit(0.0, near, h, 0.0),     // top
            Plane3(0.0, 0.0, 1.0, -near, renormalized = false, invalid = false),
            Plane3(0.0, 0.0, -1.0, far, renormalized = false, invalid = false),
        )
    }
}
