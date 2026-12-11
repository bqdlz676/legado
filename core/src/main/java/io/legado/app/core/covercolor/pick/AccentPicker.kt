package io.legado.app.core.covercolor.pick

import io.legado.app.core.covercolor.sample.Histogram

/**
 * 点缀色选择器：取第二高频色作为强调色；频次不足或候选唯一时回退主色。
 * 适用条件：minCount 为第二候选的最低频次门槛；空直方图由主色选择器兜底为灰。
 */
object AccentPicker {

    /** 4 位 nibble 还原为 8 位：与主色选择器同一还原规则，保证色相一致。 */
    private fun expand(nibble: Int): Int = nibble or (nibble shl 4)

    /** 量化 key 展开为不透明 ARGB 整数。 */
    private fun toArgb(key: Int): Int {
        val r = expand((key ushr 8) and 0x0F)
        val g = expand((key ushr 4) and 0x0F)
        val b = expand(key and 0x0F)
        return 0xFF000000.toInt() or (r shl 16) or (g shl 8) or b
    }

    /** 第二高频且次数 >= minCount 时返回其不透明 ARGB；否则回退 dominant。 */
    fun accent(h: Histogram, minCount: Int): Int {
        val top = h.top(2)
        if (top.size < 2) {
            return DominantPicker.dominant(h)
        }
        val secondKey = top[1]
        val count = h.buckets[secondKey] ?: 0
        if (count < minCount) {
            return DominantPicker.dominant(h)
        }
        return toArgb(secondKey)
    }
}
