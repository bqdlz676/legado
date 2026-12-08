package io.legado.app.core.quotecanvas.palette

/**
 * 由种子数值派生配色：seed 经位移/异或混合出色相，纯数值确定性。
 * 同 seed、同 dark 必同结果；不读随机数、不读系统主题、不读时钟。
 */
object PaletteDerive {

    /** 异或扰动常数：打散 seed 高位分布，避免相邻种子色相扎堆。 */
    private const val MIX = 0x9E3779B9.toInt()

    /**
     * 派生一套配色。
     * @param seed 种子 Int；色相取其位移后 8 位，饱和度/明度按深/浅主题固定档位
     * @param dark true 深底浅字，false 浅底深字；accent 始终由派生色相给出
     */
    fun derive(seed: Int, dark: Boolean): Palette {
        val mixed = seed xor MIX
        // 色相由 seed 右移 7 位取低 8 位归一化：同 seed 位移路径固定，结果可复现。
        val hue = ((mixed ushr 7) and 0xFF) / 255f
        val accent = hslToRgb(hue, 0.55f, 0.55f)

        return if (dark) {
            // 深底：背景低明度、正文高明度，点缀色中等明度保证在暗底上可辨。
            val bg = hslToRgb(hue, 0.12f, 0.10f)
            val fg = hslToRgb(hue, 0.08f, 0.92f)
            Palette(bg = bg, fg = fg, accent = accent)
        } else {
            // 浅底：背景高明度、正文低明度，点缀色与纸面拉开层次。
            val bg = hslToRgb(hue, 0.10f, 0.94f)
            val fg = hslToRgb(hue, 0.12f, 0.12f)
            Palette(bg = bg, fg = fg, accent = accent)
        }
    }
}
