package io.legado.app.core.metaclean.field

/**
 * 字段值规整：去首尾空白、全角转半角、连续空白压单空格、去零宽字符。
 * 只处理 rawValue，不改 key 与 origin；纯函数，不读系统时钟。
 */
object MetaNormalizer {

    // 全角 ASCII（0xFF01–0xFF5E）按码位偏移映射到半角（0x21–0x7E）；全角空格单独映射为半角空格。
    private fun toHalfWidth(c: Char): Char = when {
        c.code in 0xFF01..0xFF5E -> Char(c.code - 0xFEE0)
        c == '　' -> ' '
        else -> c
    }

    // 零宽字符（ZWJ/ZWNJ/ZWSP/BOM/word-joiner）不参与展示与比对，必须剔除，否则同名值会因隐藏字符被判为不同。
    private fun isZeroWidth(c: Char): Boolean =
        c == '\u200B' || c == '\u200C' || c == '\u200D' || c == '\uFEFF' || c == '\u2060'

    /** 规整流程：先全角转半角 → 去零宽 → 去首尾空白 → 连续空白压成单空格。 */
    fun normalize(f: MetaField): MetaField {
        val half = f.rawValue.map(::toHalfWidth).joinToString("")
        val noZw = half.filterNot(::isZeroWidth)
        val collapsed = noZw.trim().split(Regex("\\s+")).joinToString(" ")
        return f.copy(rawValue = collapsed)
    }
}
