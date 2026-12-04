package io.legado.app.core.text.layout.dither

/**
 * Bayer 有序抖动矩阵：按阶数生成 2^order × 2^order 的阈值阵，元素归一到 0..(n²−1)。
 *
 * 〔为什么用 Bayer〕有序抖动把阈值按坐标周期铺开，同一坐标任何时候取同一值，
 * 滚动时颗粒位置不漂移；矩阵越小颗粒越粗，阶数越高颗粒越细。
 * 〔阶数口径〕order <1 钳到 1、>4 钳到 4 并标 [BayerResult.clamped]；
 * 阶数只影响颗粒粗细，不影响值域。
 * 〔合法性口径〕矩阵元素去重后数量必须等于 n²，且每个元素落在 0..n²−1；
 * 任一不满足判 [BayerResult.invalid]，上层不得把该矩阵送进量化。
 * 本件只算矩阵，不接触坐标与绘制。
 */
object BayerMatrix {

    /** 允许的最小阶数：2×2。 */
    const val MIN_ORDER: Int = 1

    /** 允许的最大阶数：16×16，再大颗粒收益递减且缓存翻倍。 */
    const val MAX_ORDER: Int = 4

    /**
     * 取指定阶数的矩阵。
     *
     * @param order 阶数；越界钳到 [MIN_ORDER, MAX_ORDER] 并标 clamped。
     */
    fun matrix(order: Int): BayerResult {
        var clamped = false
        var eff = order
        if (eff < MIN_ORDER) {
            eff = MIN_ORDER
            clamped = true
        } else if (eff > MAX_ORDER) {
            eff = MAX_ORDER
            clamped = true
        }

        // 递推：B(k+1) = [[4B, 4B+2], [4B+3, 4B+1]]，元素随阶数整体乘 4 抬高位。
        var current: List<List<Int>> = listOf(listOf(0))
        repeat(eff - 1) {
            val k = current.size
            val next = List(k * 2) { IntArray(k * 2) }
            for (y in 0 until k) {
                for (x in 0 until k) {
                    val v = current[y][x]
                    next[y][x] = 4 * v
                    next[y][x + k] = 4 * v + 2
                    next[y + k][x] = 4 * v + 3
                    next[y + k][x + k] = 4 * v + 1
                }
            }
            current = next.map { it.toList() }
        }

        val n = current.size
        val domain = n * n
        val flat = current.flatten()
        val distinct = flat.toSet().size
        val inRange = flat.all { it in 0 until domain }
        val invalid = distinct != domain || !inRange

        return BayerResult(
            order = eff,
            size = n,
            values = current,
            distinctCount = distinct,
            domain = domain,
            clamped = clamped,
            invalid = invalid,
        )
    }
}

/**
 * 一次矩阵生成结果。
 *
 * @property order 钳后阶数。
 * @property size 矩阵边长 n = 2^order。
 * @property values 逐行阈值阵，值域 0..(domain−1)。
 * @property distinctCount 去重后元素个数；合法矩阵等于 [domain]。
 * @property domain 元素总数 n²，也是值域上界 +1。
 * @property clamped 阶数是否被钳制。
 * @property invalid 去重数量或值域是否不合法。
 */
data class BayerResult(
    val order: Int,
    val size: Int,
    val values: List<List<Int>>,
    val distinctCount: Int,
    val domain: Int,
    val clamped: Boolean,
    val invalid: Boolean,
) {
    /** 取 (x, y) 处阈值；越界返 0，调用方应先保证坐标在阵内。 */
    fun at(x: Int, y: Int): Int =
        values.getOrNull(y)?.getOrNull(x) ?: 0
}
