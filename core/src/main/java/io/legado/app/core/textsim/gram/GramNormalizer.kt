package io.legado.app.core.textsim.gram

object GramNormalizer {

    // 归一化入口：大小写、全半角、标点空白差异不应改变章节相似度，故先归一再保留字母数字与汉字
    fun normalize(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            val half = toHalfWidth(ch)
            if (isKept(half)) sb.append(half)
        }
        return sb.toString().lowercase()
    }

    // 全角 ASCII（U+FF01..U+FF5E）按固定偏移映射半角；全角空格 U+3000 归普通空格，后续被过滤掉
    private fun toHalfWidth(ch: Char): Char {
        if (ch.code in 0xFF01..0xFF5E) return Char(ch.code - 0xFEE0)
        if (ch == '　') return ' '
        return ch
    }

    // 保留 ASCII 字母数字与 CJK 统一表意文字；标点、空白、符号一律丢弃，避免噪声干扰哈希
    private fun isKept(ch: Char): Boolean {
        val code = ch.code
        return (code in '0'.code..'9'.code)
            || (code in 'a'.code..'z'.code)
            || (code in 'A'.code..'Z'.code)
            || (code in 0x4E00..0x9FFF)
    }
}
