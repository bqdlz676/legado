package io.legado.app.core.stats.exporttext.cell

/**
 * 列宽估算：按显示宽度计，全角字符记 2，半角记 1，供对齐排版用。
 *
 * 为什么不用 String.length——对齐要照终端 / 纸张的可见宽度；汉字占两格，
 * 按字符数补空格会错位。本件只做宽度估算，不做断行、不裁字。
 */
object CellWidth {

    /** 全角判定：CJK 标点、假名、谚文、CJK 表意与扩展、全角字母标点。 */
    fun isFullWidth(ch: Char): Boolean {
        val c = ch.code
        return (c in 0x3000..0x303F) ||   // CJK 标点
            (c in 0x3040..0x30FF) ||      // 平假名 / 片假名
            (c in 0x3400..0x4DBF) ||      // CJK 扩展 A
            (c in 0x4E00..0x9FFF) ||      // CJK 统一表意
            (c in 0xAC00..0xD7AF) ||      // 谚文音节
            (c in 0xFF00..0xFFEF)         // 全角字母 / 标点
    }

    /** 单串可见宽度；null 按空串计。 */
    fun measure(text: String?): Int {
        val s = text ?: return 0
        var w = 0
        for (ch in s) w += if (isFullWidth(ch)) 2 else 1
        return w
    }

    /** 一批串里的最大可见宽度；空批返回 0。 */
    fun widest(texts: List<String?>): Int = texts.maxOfOrNull { measure(it) } ?: 0
}
