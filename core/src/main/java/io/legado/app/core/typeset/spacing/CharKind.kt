package io.legado.app.core.typeset.spacing

/**
 * 字符五类：汉字 [CJK]、西文 [LATIN]、数字 [DIGIT]、空格 [SPACE]、标点 [PUNCT]。
 * 判定按码点进行，区分全角 / 半角；表外未知字保守落 [CJK]，避免西文边界漏加间距。
 */
enum class Kind { CJK, LATIN, DIGIT, SPACE, PUNCT }

/**
 * 字符性质判定器：供中西文间距规则取相邻两侧类别；不读字体、不读系统区域设置。
 */
object CharKind {

    /** 码点归类；控制字符与不可见符落 [Kind.SPACE]，其余表外保守落 [Kind.CJK]。 */
    fun classify(codePoint: Int): Kind = when {
        isSpace(codePoint) -> Kind.SPACE
        isDigit(codePoint) -> Kind.DIGIT
        isLatin(codePoint) -> Kind.LATIN
        isCjk(codePoint) -> Kind.CJK
        isPunct(codePoint) -> Kind.PUNCT
        else -> Kind.CJK
    }

    /** 全角判定：CJK 表意 / 假名、全角形式区、全角空格。 */
    fun isFullWidth(codePoint: Int): Boolean = when {
        codePoint == 0x3000 -> true
        codePoint in 0xFF00..0xFFEF -> true
        isCjk(codePoint) -> true
        else -> false
    }

    /** 半角判定：ASCII 可见字符与 ASCII 空格。 */
    fun isHalfWidth(codePoint: Int): Boolean = codePoint in 0x20..0x7E

    private fun isSpace(cp: Int): Boolean = when (cp) {
        0x20, 0x09, 0x0A, 0x0D, 0x3000, 0xFEFF -> true
        in 0x2000..0x200A, in 0x202F..0x202F, in 0x205F..0x205F -> true
        else -> false
    }

    private fun isDigit(cp: Int): Boolean =
        cp in 0x30..0x39 || cp in 0xFF10..0xFF19

    private fun isLatin(cp: Int): Boolean =
        cp in 0x41..0x5A || cp in 0x61..0x7A ||
            cp in 0xC0..0xFF || cp in 0xFF21..0xFF3A || cp in 0xFF41..0xFF5A

    private fun isCjk(cp: Int): Boolean =
        cp in 0x3040..0x30FF ||   // 假名
            cp in 0x3400..0x4DBF || // 扩展 A
            cp in 0x4E00..0x9FFF || // 基本表意
            cp in 0xF900..0xFAFF || // 兼容表意
            cp in 0x20000..0x2A6DF // 补充平面

    private fun isPunct(cp: Int): Boolean =
        cp in 0x21..0x2F || cp in 0x3A..0x40 || cp in 0x5B..0x60 || cp in 0x7B..0x7E ||
            cp in 0x3000..0x303F || cp in 0xFF00..0xFF0F || cp in 0xFF1A..0xFF20 ||
            cp in 0x2000..0x206F
}
