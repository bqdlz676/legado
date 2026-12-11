package io.legado.app.core.covercolor.apply

/**
 * 亮度夹紧守卫：把颜色相对亮度压入 [minLum, maxLum]，通道等比缩放以保持色相。
 * 适用条件：纯 JVM；纯黑亮度为 0 无法缩放，直接置为下限灰；alpha 原样保留。
 */
object TintGuard {

    /** Rec.709 相对亮度，输入 0..255 通道，输出 0f..1f。 */
    private fun luminance(r: Int, g: Int, b: Int): Float =
        0.2126f * (r / 255f) + 0.7152f * (g / 255f) + 0.0722f * (b / 255f)

    /** 亮度低于下限按比例提亮，高于上限按比例压暗；越界通道回夹 0..255，通道比值不变故色相不变。 */
    fun brightnessClamp(argb: Int, minLum: Float = 0.12f, maxLum: Float = 0.92f): Int {
        val alpha = argb and 0xFF000000.toInt()
        var r = (argb ushr 16) and 0xFF
        var g = (argb ushr 8) and 0xFF
        var b = argb and 0xFF
        val y = luminance(r, g, b)
        if (y <= 1e-6f) {
            // 纯黑无法通过提亮系数恢复，直接落到下限亮度对应的中性灰。
            val gray = (minLum * 255f + 0.5f).toInt().coerceIn(0, 255)
            return alpha or (gray shl 16) or (gray shl 8) or gray
        }
        val k = when {
            y < minLum -> minLum / y
            y > maxLum -> maxLum / y
            else -> 1f
        }
        r = (r * k + 0.5f).toInt().coerceIn(0, 255)
        g = (g * k + 0.5f).toInt().coerceIn(0, 255)
        b = (b * k + 0.5f).toInt().coerceIn(0, 255)
        return alpha or (r shl 16) or (g shl 8) or b
    }
}
