package io.legado.app.core.verticaltext.glyph

/**
 * 竖排单字在列方向上的前进量（em 倍数 × 字形尺寸）。
 * 三档：CJK 1.0em；需旋转的拉丁/半角字符占 0.5em；空白 0f。
 */
object GlyphAdvance {

    fun advance(cp: Int, glyphSize: Float): Float {
        if (glyphSize <= 0f) return 0f // 字形尺寸非法时不产生前进量，避免负宽
        if (isSpace(cp)) return 0f
        if (GlyphRotate.needsRotate(cp)) return 0.5f * glyphSize
        return glyphSize
    }

    private fun isSpace(cp: Int): Boolean = cp == 0x20 || cp == 0x09 ||
        cp == 0x0A || cp == 0x0B || cp == 0x0C || cp == 0x0D
}
