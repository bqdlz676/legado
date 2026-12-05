package io.legado.app.core.a2.warp2

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * 简易几何变换纯计算内核：缩放 / 平移 / 旋转矩阵、矩阵合成与求逆、边界回绕与裁剪。
 *
 * 纯计算：无 IO、无线程、无可变全局；入参只读，回执为不可变 data class。
 * 矩阵口径：x' = m00·x + m01·y + tx；y' = m10·x + m11·y + ty；合成 M = A·B
 * （点列向量先被 B 变换再被 A 变换）。边界三策略：WRAP 周期取模、CLAMP 夹回边、
 * CROP 越界点保留原值但 inBounds=false 交上层丢弃。
 */
object Warp2 {

    /** 行列式判零阈值：浮点合成后行列式不会恰好为 0，留小余量避免误判退化。 */
    private const val DET_EPS: Double = 1e-12

    /** 角度 → 弧度换算系数。 */
    private const val TO_RAD: Double = PI / 180.0

    /** 单位阵；无变换基线与奇异兜底共用。 */
    fun identity(): WarpMatrix2 = WarpMatrix2(1.0, 0.0, 0.0, 1.0, 0.0, 0.0, false)

    /** 缩放矩阵；任一轴向为 0 时行列式为 0，标 singular。 */
    fun scale(sx: Double, sy: Double): WarpMatrix2 {
        val singular = sx == 0.0 || sy == 0.0
        return WarpMatrix2(sx, 0.0, 0.0, sy, 0.0, 0.0, singular)
    }

    /** 纯平移矩阵。 */
    fun translate(tx: Double, ty: Double): WarpMatrix2 =
        WarpMatrix2(1.0, 0.0, 0.0, 1.0, tx, ty, false)

    /** 旋转矩阵（逆时针，角度制）。 */
    fun rotate(deg: Double): WarpMatrix2 {
        val rad = deg * TO_RAD
        val c = cos(rad)
        val s = sin(rad)
        return WarpMatrix2(c, -s, s, c, 0.0, 0.0, false)
    }

    /** 矩阵合成：先应用 [right]、再应用 [left]（M = L · R）。 */
    fun compose(left: WarpMatrix2, right: WarpMatrix2): WarpMatrix2 {
        val m00 = left.m00 * right.m00 + left.m01 * right.m10
        val m01 = left.m00 * right.m01 + left.m01 * right.m11
        val m10 = left.m10 * right.m00 + left.m11 * right.m10
        val m11 = left.m10 * right.m01 + left.m11 * right.m11
        val tx = left.m00 * right.tx + left.m01 * right.ty + left.tx
        val ty = left.m10 * right.tx + left.m11 * right.ty + left.ty
        val det = m00 * m11 - m01 * m10
        return WarpMatrix2(
            m00 = m00,
            m01 = m01,
            m10 = m10,
            m11 = m11,
            tx = tx,
            ty = ty,
            singular = left.singular || right.singular || abs(det) < DET_EPS,
        )
    }

    /**
     * 逆变换；行列式为 0 时不求逆，回单位阵并标 singular。
     * 退化时回单位阵而不是抛错：链式变换不能因一条退化矩阵中断。
     */
    fun inverse(m: WarpMatrix2): WarpMatrix2 {
        val det = m.m00 * m.m11 - m.m01 * m.m10
        if (m.singular || abs(det) < DET_EPS) return identity().copy(singular = true)
        val inv = 1.0 / det
        return WarpMatrix2(
            m00 = m.m11 * inv,
            m01 = -m.m01 * inv,
            m10 = -m.m10 * inv,
            m11 = m.m00 * inv,
            tx = (m.m01 * m.ty - m.tx * m.m11) * inv,
            ty = (m.tx * m.m10 - m.m00 * m.ty) * inv,
            singular = false,
        )
    }

    /** 顺向映射一个点。 */
    fun apply(m: WarpMatrix2, p: Pt2): Pt2 =
        Pt2(m.m00 * p.x + m.m01 * p.y + m.tx, m.m10 * p.x + m.m11 * p.y + m.ty)

    /** 边界框合法性：min 不得大于 max。 */
    private fun validBounds(r: Rect2): Boolean = r.xmin <= r.xmax && r.ymin <= r.ymax

    /** 单点点变换并按策略处置边界；非法域框返 INVALID 占位。 */
    fun applyBoundary(
        m: WarpMatrix2,
        p: Pt2,
        bounds: Rect2,
        policy: Boundary2,
    ): WarpPoint2 {
        if (!validBounds(bounds)) return WarpPoint2(p, false, Mark2.INVALID)
        val q = apply(m, p)
        return when (policy) {
            Boundary2.WRAP -> wrap(q, bounds)
            Boundary2.CLAMP -> clamp(q, bounds)
            Boundary2.CROP -> crop(q, bounds)
        }
    }

    /** 周期回绕：超出宽 / 高按模折叠回边界内。 */
    private fun wrap(q: Pt2, b: Rect2): WarpPoint2 {
        val w = b.xmax - b.xmin
        val h = b.ymax - b.ymin
        val x = if (w == 0.0) b.xmin else b.xmin + mod(q.x - b.xmin, w)
        val y = if (h == 0.0) b.ymin else b.ymin + mod(q.y - b.ymin, h)
        return WarpPoint2(Pt2(x, y), true, Mark2.PLAIN)
    }

    /** 钳制：越界坐标夹回边界边；原本在内标 PLAIN。 */
    private fun clamp(q: Pt2, b: Rect2): WarpPoint2 {
        val cx = q.x.coerceIn(b.xmin, b.xmax)
        val cy = q.y.coerceIn(b.ymin, b.ymax)
        val wasOut = q.x !in b.xmin..b.xmax || q.y !in b.ymin..b.ymax
        return WarpPoint2(Pt2(cx, cy), true, if (wasOut) Mark2.CLAMPED else Mark2.PLAIN)
    }

    /** 裁剪：越界点保留变换前坐标，inBounds=false 交上层丢弃。 */
    private fun crop(q: Pt2, b: Rect2): WarpPoint2 {
        val inside = q.x >= b.xmin && q.x <= b.xmax && q.y >= b.ymin && q.y <= b.ymax
        return if (inside) WarpPoint2(q, true, Mark2.PLAIN) else WarpPoint2(q, false, Mark2.INVALID)
    }

    /** 点列批量变换；非法域框或空点列返 INVALID。 */
    fun warpField(
        m: WarpMatrix2,
        points: List<Pt2>,
        bounds: Rect2,
        policy: Boundary2,
    ): WarpField2 {
        if (!validBounds(bounds)) return WarpField2(emptyList(), Mark2.INVALID)
        if (points.isEmpty()) return WarpField2(emptyList(), Mark2.INVALID)
        val out = points.map { applyBoundary(m, it, bounds, policy) }
        val agg = out.fold(Mark2.PLAIN) { a, b -> foldMark(a, b.mark) }
        return WarpField2(out, agg)
    }

    /** 非负取模：与语言层余数符号解耦，保证回绕落在 [0, w)。 */
    private fun mod(v: Double, w: Double): Double = ((v % w) + w) % w

    /** 汇总态收口：非法 > 钳制 > 推定 > PLAIN。 */
    private fun foldMark(a: Mark2, b: Mark2): Mark2 = when {
        a == Mark2.INVALID || b == Mark2.INVALID -> Mark2.INVALID
        a == Mark2.CLAMPED || b == Mark2.CLAMPED -> Mark2.CLAMPED
        a == Mark2.ASSUMED || b == Mark2.ASSUMED -> Mark2.ASSUMED
        else -> Mark2.PLAIN
    }
}
