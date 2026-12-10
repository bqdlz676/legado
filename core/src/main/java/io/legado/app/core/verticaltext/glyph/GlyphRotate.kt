package io.legado.app.core.verticaltext.glyph

/**
 * 判断竖排时单字是否需要旋转 90°。
 * 规则：拉丁字母、数字、半角标点属于横排字形，竖排须侧转；
 * CJK 表意文字与全角标点本就为竖排设计，不旋转。
 */
object GlyphRotate {

    private fun isAsciiLetter(cp: Int): Boolean =
        (cp in 0x41..0x5A) || (cp in 0x61..0x7A) // A-Z / a-z

    private fun isAsciiDigit(cp: Int): Boolean = cp in 0x30..0x39

    /** 半角标点：ASCII 可打印区中除去字母数字的四段。 */
    private fun isHalfWidthPunct(cp: Int): Boolean = when (cp) {
        in 0x21..0x2F, in 0x3A..0x40, in 0x5B..0x60, in 0x7B..0x7E -> true
        else -> false
    }

    /** 空白字符不参与旋转判断，交由 GlyphAdvance 计 0 前进量。 */
    private fun isWhitespace(cp: Int): Boolean = cp == 0x20 || cp == 0x09 ||
        cp == 0x0A || cp == 0x0B || cp == 0x0C || cp == 0x0D

    fun needsRotate(cp: Int): Boolean {
        if (isWhitespace(cp)) return false
        return isAsciiLetter(cp) || isAsciiDigit(cp) || isHalfWidthPunct(cp)
    }
}
