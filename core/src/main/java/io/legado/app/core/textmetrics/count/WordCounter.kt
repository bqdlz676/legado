package io.legado.app.core.textmetrics.count

/**
 * 词数统计：中文按单字计、拉丁字母按连续词计、连续数字整串一词，标点与空白不计。
 * 状态机逐字符扫描，不做正则回溯，保证长文本线性时间。
 */
object WordCounter {

    /** 统计词数；空文本返回 0。 */
    fun words(text: String): Int {
        var count = 0
        var inLatin = false // 当前是否处于连续拉丁字母串内
        var inDigit = false // 当前是否处于连续数字串内
        for (ch in text) {
            when {
                isCjk(ch) -> {
                    inLatin = false
                    inDigit = false
                    count++ // 中文一字一词，每个汉字独立成词
                }
                ch.isDigit() -> {
                    inLatin = false
                    if (!inDigit) {
                        count++
                        inDigit = true
                    } // 连续数字合并为一个词，重复数字不重复计数
                }
                isLatinLetter(ch) -> {
                    inDigit = false
                    if (!inLatin) {
                        count++
                        inLatin = true
                    } // 连续拉丁字母合并为一个词
                }
                else -> {
                    inLatin = false
                    inDigit = false // 标点/空白断开词流，下一段重新起词
                }
            }
        }
        return count
    }

    // 常用 CJK 统一表意文字与扩展 A 区；覆盖正文中文，生僻扩展区可按需追加。
    private fun isCjk(ch: Char): Boolean =
        ch in '\u4E00'..'\u9FFF' || ch in '\u3400'..'\u4DBF'

    private fun isLatinLetter(ch: Char): Boolean = ch in 'a'..'z' || ch in 'A'..'Z'
}
