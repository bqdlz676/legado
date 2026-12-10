package io.legado.app.core.charset.score

/**
 * 各候选编码的打分汇总；best() 在并列时按固定优先序决出胜者。
 */
data class ScoreTable(
    val utf8: Float,
    val gbk: Float,
    val utf16le: Float,
    val utf16be: Float,
    val ascii: Float,
) {

    /**
     * 返回胜者键名：utf8 / gbk / ascii / utf16le / utf16be。
     * 并列固定优先序 utf8 > gbk > ascii > utf16le > utf16be：严格大于才换人，先序者保留，
     * 避免同分抖动导致同一批字节在不同次探测间结论反复。
     */
    fun best(): String {
        var key = "utf8"
        var value = utf8
        if (gbk > value) { value = gbk; key = "gbk" }
        if (ascii > value) { value = ascii; key = "ascii" }
        if (utf16le > value) { value = utf16le; key = "utf16le" }
        if (utf16be > value) { value = utf16be; key = "utf16be" }
        return key
    }
}
