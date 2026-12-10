package io.legado.app.core.a2.edges2

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * 抗锯齿覆盖率回执。
 *
 * @param coverage 像素被线段覆盖的比例，钳到 0..1
 * @param clamped 原始覆盖率越界（有限值但不在 0..1），已钳制
 * @param invalid 入参坐标非有限值，覆盖率按 0 兜底
 */
data class CoverageResult(
    val coverage: Double,
    val clamped: Boolean,
    val invalid: Boolean,
)

/**
 * 线段覆盖率：按像素到线段的有符号距离求 1px 带宽内的覆盖比例。
 *
 * 为什么用有符号距离而不是单纯绝对值：线段内外侧要分别落 >0.5 与 <0.5，
 * 符号决定归属方向；绝对值会把两侧镜像成同一覆盖率，边缘过渡就反了。
 */
object Coverage {

    fun segmentCoverage(
        px: Double,
        py: Double,
        ax: Double,
        ay: Double,
        bx: Double,
        by: Double,
    ): CoverageResult {
        val inputs = listOf(px, py, ax, ay, bx, by)
        if (inputs.any { !it.isFinite() }) {
            return CoverageResult(coverage = 0.0, clamped = false, invalid = true)
        }
        val dx = bx - ax
        val dy = by - ay
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0.0) {
            0.0
        } else {
            val raw = ((px - ax) * dx + (py - ay) * dy) / len2
            max(0.0, min(1.0, raw))
        }
        val closestX = ax + t * dx
        val closestY = ay + t * dy
        val dist = hypot(px - closestX, py - closestY)
        val cross = dx * (py - ay) - dy * (px - ax)
        val signed = if (cross >= 0.0) dist else -dist
        // 1px 带宽：贴线覆盖 0.5，向内递增到 1，向外递减到 0。
        val raw = 0.5 - signed
        val clamped = raw < 0.0 || raw > 1.0
        return CoverageResult(
            coverage = raw.coerceIn(0.0, 1.0),
            clamped = clamped,
            invalid = false,
        )
    }
}
