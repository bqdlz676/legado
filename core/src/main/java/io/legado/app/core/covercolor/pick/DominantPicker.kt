package io.legado.app.core.covercolor.pick

import io.legado.app.core.covercolor.sample.Histogram

/**
 * 主色选择器：取直方图最高频量化色，还原为 8 位通道并补全不透明 alpha。
 * 适用条件：空直方图回退默认灰 0xFF808080，保证上层永远拿到合法 ARGB。
 */
object DominantPicker {

    /** 4 位 nibble 还原为 8 位：n | (n<<4)，保证 0x0F 还原到 0xFF、0x00 还原到 0x00。 */
    private fun expand(nibble: Int): Int = nibble or (nibble shl 4)

    /** 最高频色展开为不透明 ARGB；直方图为空回默认中灰。 */
    fun dominant(h: Histogram): Int {
        val top = h.top(1)
        if (top.isEmpty()) return 0xFF808080.toInt()
        val key = top[0]
        val r = expand((key ushr 8) and 0x0F)
        val g = expand((key ushr 4) and 0x0F)
        val b = expand(key and 0x0F)
        return 0xFF000000.toInt() or (r shl 16) or (g shl 8) or b
    }
}
