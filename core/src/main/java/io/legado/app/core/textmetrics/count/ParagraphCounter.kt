package io.legado.app.core.textmetrics.count

/**
 * 段落计数：按换行切分，非空段落各计一段；连续空行只作一次分界。
 */
object ParagraphCounter {

    /** 段落数；全空文本（空串、纯空白、纯换行）返回 0。 */
    fun paragraphs(text: String): Int {
        if (text.isEmpty()) return 0
        var count = 0
        var inBlank = true // 起始视为处于空行态，首个非空行才计第一段
        for (line in text.split('\n', '\r')) {
            if (line.isBlank()) {
                inBlank = true // 空行只记录分界状态，不直接计数，连续空行不重复成段
            } else {
                if (inBlank) count++
                inBlank = false
            }
        }
        return count
    }
}
