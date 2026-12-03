package io.legado.app.core.text.layout.silk

/**
 * 绢帛纹理样本：一张边长 [sizePx] 的小方图，[samples] 按行优先存放打包 ARGB。
 *
 * 〔合法性口径〕[sizePx] ≤ 0，或样本长度不等于 sizePx²，一律判 [invalid]；
 * 取模回绕与接缝校验在 invalid 上不抛空、不除零，回落安全值交上层兜底。
 * 〔回绕口径〕纹理平铺是周期场，任意坐标都要折回 [0, sizePx)；Kotlin 的 `%` 保留
 * 被除数符号，负数会落进负下标，故先加一个边长再取模二次兜底。
 */
class TilePattern(
    val sizePx: Int,
    val samples: IntArray,
) {

    /** 样本是否不可用：边长非正，或样本条数与 sizePx² 不符。 */
    val invalid: Boolean
        get() = sizePx <= 0 || samples.size != sizePx * sizePx

    /**
     * 取纹理坐标 (x, y) 处的打包 ARGB；坐标先按边长周期回绕，负数安全。
     * invalid 样本返回 0（透明黑），调用方应先看 [invalid] 再取样。
     */
    fun sampleAt(x: Int, y: Int): Int {
        if (invalid) return 0
        val sx = wrap(x, sizePx)
        val sy = wrap(y, sizePx)
        return samples[sy * sizePx + sx]
    }

    private fun wrap(value: Int, size: Int): Int = ((value % size) + size) % size
}
