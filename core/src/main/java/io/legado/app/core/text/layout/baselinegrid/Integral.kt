package io.legado.app.core.text.layout.baselinegrid

/** 高度取整方向：向上取整 / 向下取整 / 就近取整（半档向上）。 */
enum class RoundMode { CEIL, FLOOR, NEAREST }

/**
 * 整数倍补齐回执。
 *
 * @property heightPx 补齐后的高度（px），恒 ≥0 且为步长整数倍。
 * @property flag 抬一阶标记；无抬升记 [Flag.NONE]。
 */
data class IntegralResult(
    val heightPx: Int,
    val flag: Flag,
) {

    /** 补齐裁决：无抬升 / 不足一阶抬到一阶 / 向下取整落到 0 抬到一阶。 */
    enum class Flag { NONE, MIN_ONE, RAISED }
}

/**
 * 把任意高度取成节律步长的整数倍：占不满一阶用留白补齐，不把后续行推离栅格。
 *
 * 〔口径〕不足一阶抬到一阶标 [IntegralResult.Flag.MIN_ONE]；FLOOR 落到 0 时抬到一阶标
 * [IntegralResult.Flag.RAISED]；结果必须 ≥0 且为步长整数倍，不满足即断言失败。
 */
object Integral {

    /**
     * 按注入方向补齐高度。
     *
     * @param rhythm 节律规格；[heightPx] 原始高度（负值先钳 0）；[mode] 取整方向。
     */
    fun integral(rhythm: Rhythm, heightPx: Int, mode: RoundMode = RoundMode.NEAREST): IntegralResult {
        val step = rhythm.step
        val h = heightPx.coerceAtLeast(0)

        var n = when (mode) {
            RoundMode.CEIL -> ceilDiv(h, step)
            RoundMode.FLOOR -> h / step
            RoundMode.NEAREST -> nearestDiv(h, step)
        }

        var flag = IntegralResult.Flag.NONE
        when {
            n <= 0 -> {
                n = 1
                // FLOOR 到 0 单列 raised；其余方向不足一阶归 minOne。
                flag = if (mode == RoundMode.FLOOR) IntegralResult.Flag.RAISED else IntegralResult.Flag.MIN_ONE
            }
            mode == RoundMode.CEIL && h in 1 until step -> flag = IntegralResult.Flag.MIN_ONE
        }

        val out = n * step
        check(out >= 0 && out % step == 0) { "integral result must be a non-negative multiple of step" }
        return IntegralResult(out, flag)
    }

    /** 向上取整除法（被除数非负）。 */
    private fun ceilDiv(a: Int, b: Int): Int = (a + b - 1) / b

    /** 就近取整除法（半档向上）。 */
    private fun nearestDiv(a: Int, b: Int): Int = (a + b / 2) / b
}
