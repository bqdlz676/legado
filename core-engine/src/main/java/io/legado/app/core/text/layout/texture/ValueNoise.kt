package io.legado.app.core.text.layout.texture

import kotlin.math.floor

/**
 * 二维值噪声：整数格点各自哈希出 [-1,1] 标量，格点之间按平滑插值过渡。
 * 同坐标同种子必等，滚动 / 重绘不换种子就不会颗粒乱跳；本件只出标量，不写缓冲、
 * 不接绘制，也不依赖时间戳或随机源。
 *
 * 〔确定性口径〕哈希全程整型位运算；坐标只经格点与分数位换算，不引入系统随机。
 * 〔兜底口径〕x / y 任一非有限（NaN、±Inf）按 0 处理并在 [ValueNoiseSample.clamped]
 * 留痕；非有限坐标若进插值会把结果带成 NaN，故在入口先兜住。
 */
object ValueNoise {

    // 下列 64 位雪崩常数按有符号 Long 补码书写；整型位模式不变，只要求序列确定。

    /** x 混入乘数：黄金分割长整数，打散低位相邻格点。 */
    private const val MUL_X: Long = -7046029254386353131L

    /** y 混入乘数：与 MUL_X 错开，避免 x/y 互换后哈希重合。 */
    private const val MUL_Y: Long = -4417276706812531889L

    /** splitmix64 终混常数一。 */
    private const val MIX_C1: Long = -4658895280553007687L

    /** splitmix64 终混常数二。 */
    private const val MIX_C2: Long = -7723592293110705685L

    /**
     * 取 (x, y, seed) 处噪声：有限坐标返回格点双线性插值结果，落 [-1,1]；
     * 非有限坐标返回 0.0 并标 clamped。
     */
    fun at(x: Double, y: Double, seed: Long): ValueNoiseSample {
        if (!x.isFinite() || !y.isFinite()) {
            return ValueNoiseSample(0.0, true)
        }
        val x0 = floorLong(x)
        val y0 = floorLong(y)
        val fx = x - x0.toDouble()
        val fy = y - y0.toDouble()
        val u = fade(fx)
        val v = fade(fy)
        val v00 = lattice(x0, y0, seed)
        val v10 = lattice(x0 + 1, y0, seed)
        val v01 = lattice(x0, y0 + 1, seed)
        val v11 = lattice(x0 + 1, y0 + 1, seed)
        val alongX0 = lerp(v00, v10, u)
        val alongX1 = lerp(v01, v11, u)
        return ValueNoiseSample(lerp(alongX0, alongX1, v), false)
    }

    /** 平滑过渡曲线：消除格点边界的折线感，值仍落在 [0,1]。 */
    private fun fade(t: Double): Double = t * t * (3.0 - 2.0 * t)

    private fun lerp(a: Double, b: Double, t: Double): Double = a + (b - a) * t

    /** 向下取整为 Long；有限坐标进来到此一步不会溢出到 NaN。 */
    private fun floorLong(t: Double): Long = floor(t).toLong()

    /** 格点 + 种子整型终混，取高 32 位无符号值映射到 [-1,1]。 */
    private fun lattice(ix: Long, iy: Long, seed: Long): Double {
        var h = seed xor (ix * MUL_X) xor (iy * MUL_Y)
        h = h xor (h ushr 30)
        h *= MIX_C1
        h = h xor (h ushr 27)
        h *= MIX_C2
        h = h xor (h ushr 31)
        val unsignedHigh = (h ushr 32) and 0xFFFFFFFFL
        val unit = unsignedHigh.toDouble() / 0xFFFFFFFFL.toDouble()
        return unit * 2.0 - 1.0
    }
}

/**
 * 单次噪声采样回执。
 *
 * @property value 噪声标量；有限坐标落 [-1,1]，非有限坐标为 0.0。
 * @property clamped 坐标非有限被兜底时为真。
 */
data class ValueNoiseSample(
    val value: Double,
    val clamped: Boolean,
)
