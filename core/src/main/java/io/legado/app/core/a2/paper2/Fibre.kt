package io.legado.app.core.a2.paper2

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 一条宣纸纤维短线段。
 *
 * @param x1 端点一 x；越界已裁剪到纸面内
 * @param y1 端点一 y
 * @param x2 端点二 x
 * @param y2 端点二 y
 * @param clipped 任一端点越出纸面被裁剪
 */
data class Segment(
    val x1: Double,
    val y1: Double,
    val x2: Double,
    val y2: Double,
    val clipped: Boolean,
)

/**
 * 纤维生成结果。
 *
 * @param segments 生成的线段清单；invalid 时为空
 * @param density 入参密度原样带回
 * @param invalid 密度 ≤0 或纸面尺寸非法判非法
 * @param clipped 被裁剪的线段条数
 */
data class FibreResult(
    val segments: List<Segment>,
    val density: Double,
    val invalid: Boolean,
    val clipped: Int,
)

/**
 * 宣纸纤维：按密度撒短线段，长度与走向按高斯扰动。
 *
 * 为什么用高斯扰动而不是均匀随机：均匀抖动会让纤维走向长短雷同、排布
 * 发板；高斯分布多数纤维贴近基准方向、少数明显偏转，更接近天然纸筋的
 * 疏密层次。随机源用文件内自走的 LCG，不依赖平台随机数，保证纯 JVM 可复现。
 */
object Fibre {

    /** 基准纤维长度（纸面坐标单位）。 */
    private const val BASE_LENGTH = 6.0

    /** 长度高斯扰动幅度。 */
    private const val LENGTH_JITTER = 3.0

    /** 走向高斯扰动幅度（弧度）。 */
    private const val ANGLE_JITTER = 0.5

    /** 密度到条数的换算：密度 1 对应满档条数。 */
    private const val DENSITY_SCALE = 48.0

    /**
     * 生成纤维线段。
     *
     * @param density 纤维密度；≤0 判 invalid
     * @param width 纸面宽；≤0 视为非法纸面
     * @param height 纸面高；≤0 视为非法纸面
     * @param seed 随机种子；同种子同结果，便于回归对账
     */
    fun generate(density: Double, width: Double, height: Double, seed: Long = 0L): FibreResult {
        if (density <= 0.0 || width <= 0.0 || height <= 0.0) {
            return FibreResult(emptyList(), density, invalid = true, clipped = 0)
        }

        val count = (density.coerceIn(0.0, 1.0) * DENSITY_SCALE).toInt()
        val rng = Lcg(seed)
        val segments = ArrayList<Segment>(count)
        var clippedCount = 0

        repeat(count) {
            val cx = rng.next() * width
            val cy = rng.next() * height
            val angle = gaussian(rng) * ANGLE_JITTER
            val length = BASE_LENGTH + gaussian(rng) * LENGTH_JITTER
            val dx = cos(angle) * length / 2.0
            val dy = sin(angle) * length / 2.0

            var x1 = cx - dx
            var y1 = cy - dy
            var x2 = cx + dx
            var y2 = cy + dy
            var clipped = false

            // 端点越出纸面即裁到边界内；移动过才标 clipped，避免贴边线段误报
            val cx1 = x1.coerceIn(0.0, width)
            val cy1 = y1.coerceIn(0.0, height)
            val cx2 = x2.coerceIn(0.0, width)
            val cy2 = y2.coerceIn(0.0, height)
            if (cx1 != x1 || cy1 != y1 || cx2 != x2 || cy2 != y2) {
                clipped = true
            }
            x1 = cx1; y1 = cy1; x2 = cx2; y2 = cy2

            if (clipped) clippedCount++
            segments.add(Segment(x1, y1, x2, y2, clipped))
        }

        return FibreResult(segments, density, invalid = false, clipped = clippedCount)
    }

    /** Box-Muller 变换：两个均匀随机数合成一个标准正态采样。 */
    private fun gaussian(rng: Lcg): Double {
        val u1 = if (rng.next() <= 1e-9) 1e-9 else rng.next()
        val u2 = rng.next()
        return sqrt(-2.0 * ln(u1)) * cos(2.0 * PI * u2)
    }

    /** 线性同余随机源：自走状态，纯 JVM，同种子可复现。 */
    private class Lcg(private var state: Long) {
        fun next(): Double {
            state = (state * 6364136223846793005L + 1442695040888963407L) and Long.MAX_VALUE
            return state.toDouble() / Long.MAX_VALUE
        }
    }
}
