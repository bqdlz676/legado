package io.legado.app.core.glossary.term

/**
 * 词条归一化：把异体写法映射到同一比较键，供别名匹配与去重使用。
 * 适用条件：纯 JVM 字符串处理；不走 locale，规避土耳其语 i 之类大小写边界。
 */
object TermNormalizer {

    // 零宽字符集合：零宽空格、ZWNJ、ZWJ、BOM，夹在词中会破坏等值判断，需先剔除。
    private val zeroWidth = setOf('\u200B', '\u200C', '\u200D', '\uFEFF')

    fun normalize(raw: String): String {
        // 先剔零宽字符，避免它们夹在全角/半角字符之间干扰后续空白压缩。
        val stripped = raw.filter { it !in zeroWidth }
        // 全角 ASCII（U+FF01..U+FF5E）平移回半角；全角空格 U+3000 转普通空格。
        val half = stripped.map { ch ->
            when {
                ch in '\uFF01'..'\uFF5E' -> Char(ch.code - 0xFEE0)
                ch == '\u3000' -> ' '
                else -> ch
            }
        }.joinToString("")
        // 先去首尾空白，再把内部连续空白压成单空格，防止缩进差异影响别名命中。
        val collapsed = collapseWhitespace(half.trim())
        // 仅把大写英文字母转小写；中文、假名、符号不做大小写映射。
        return collapsed.map { ch ->
            if (ch in 'A'..'Z') Char(ch.code + 32) else ch
        }.joinToString("")
    }

    private fun collapseWhitespace(s: String): String {
        val sb = StringBuilder(s.length)
        var prevSpace = false
        for (ch in s) {
            val isSpace = ch.isWhitespace()
            if (isSpace) {
                if (!prevSpace) sb.append(' ')
            } else {
                sb.append(ch)
            }
            prevSpace = isSpace
        }
        return sb.toString()
    }
}
