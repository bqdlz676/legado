package io.legado.app.core.a2.definite2

/**
 * definite2 辅助件：行首缩进计数、内联术语 / 释义切分、续行缩进判定。
 *
 * 全部字符扫描自实现，不引正则；冒号口径含 ASCII `:` 与全角 `：`，取最先出现者。
 */
internal object DefPair2 {

    /** 续行最小缩进差（空格数）：释义行缩进须深于术语行至少此值。 */
    const val CONTINUE_MIN_INDENT: Int = 2

    /** 行首连续空格数；遇到首个非空白字符即停。 */
    fun leadingSpaces(line: String): Int {
        var count = 0
        for (ch in line) {
            if (ch == ' ') count++ else break
        }
        return count
    }

    /**
     * 内联切分：按第一个 ASCII / 全角冒号把行分为术语与释义。
     *
     * @return （术语裁剪, 释义裁剪）；行内无冒号返回 null
     */
    fun splitInline(line: String): Pair<String, String>? {
        var colonAt = -1
        for (i in line.indices) {
            val ch = line[i]
            if (ch == ':' || ch == '：') {
                colonAt = i
                break
            }
        }
        if (colonAt < 0) return null
        val term = line.substring(0, colonAt).trim()
        val def = line.substring(colonAt + 1).trim()
        return term to def
    }

    /** 是否为续行：缩进深于术语行（内容可空，空续行计入空释义）。 */
    fun isContinuation(line: String, termIndent: Int): Boolean {
        return leadingSpaces(line) > termIndent
    }
}
