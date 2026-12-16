package io.legado.app.core.text.layout.silk

/**
 * 接缝方向：按纹理回绕的那条边选比对位置。
 *
 * 〔LEFT_RIGHT〕列向回绕：首列与末列应逐行相等，错的那条缝是竖直走向。
 * 〔TOP_BOTTOM〕行向回绕：首行与末行应逐列相等，错的那条缝是水平走向。
 */
enum class SeamAxis {
    LEFT_RIGHT,
    TOP_BOTTOM,
}

/**
 * 接缝校验结果：是否判出缝、全通道最大差值、差值最大的位置（行号或列号）。
 *
 * 〔位置口径〕LEFT_RIGHT 下 [seamIndex] 是差值最大的行号；TOP_BOTTOM 下是列号；
 * 无有效样本记 -1，供上层回查是哪一条边对不上。
 */
data class SeamResult(
    val seam: Boolean,
    val maxDelta: Int,
    val seamIndex: Int,
)

/**
 * 无缝纹理校验：首尾边逐点比色，差值超过注入容差即判缝。
 *
 * 〔容差口径〕[tolerance] 默认 0（严格相等）；放宽容差等于允许一条渐隐缝存在，
 * 上层只在纹理本身带柔和过渡时才注入，容差过松会把真缝放成周期闪烁，故默认收紧。
 * 〔差值口径〕四通道（A/R/G/B）绝对差求和，整图一个标量差值，取最大者为 [SeamResult.maxDelta]。
 */
object SeamCheck {

    /** 校验 [tile] 在 [axis] 方向的回绕边；[tolerance] 为可注入的差值上限，默认 0。 */
    fun check(tile: TilePattern, axis: SeamAxis, tolerance: Int = 0): SeamResult {
        if (tile.invalid) return SeamResult(seam = false, maxDelta = 0, seamIndex = -1)
        val n = tile.sizePx
        val samples = tile.samples
        var max = 0
        var maxIndex = -1
        when (axis) {
            SeamAxis.LEFT_RIGHT -> {
                for (y in 0 until n) {
                    val left = samples[y * n]
                    val right = samples[y * n + n - 1]
                    val d = colorDelta(left, right)
                    if (d > max) {
                        max = d
                        maxIndex = y
                    }
                }
            }
            SeamAxis.TOP_BOTTOM -> {
                for (x in 0 until n) {
                    val top = samples[x]
                    val bottom = samples[(n - 1) * n + x]
                    val d = colorDelta(top, bottom)
                    if (d > max) {
                        max = d
                        maxIndex = x
                    }
                }
            }
        }
        return SeamResult(seam = max > tolerance, maxDelta = max, seamIndex = maxIndex)
    }

    /** 四通道绝对差求和；通道按 0xAARRGGBB 打包取位。 */
    private fun colorDelta(a: Int, b: Int): Int =
        channel(a, 24) diff channel(b, 24) +
            channel(a, 16) diff channel(b, 16) +
            channel(a, 8) diff channel(b, 8) +
            (a and 0xFF) diff (b and 0xFF)

    private fun channel(value: Int, shift: Int): Int = (value ushr shift) and 0xFF

    private infix fun Int.diff(other: Int): Int = if (this >= other) this - other else other - this
}
