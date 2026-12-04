package io.legado.app.core.a2.csvx2

/**
 * 单行 CSV 切分结果。
 *
 * @param fields 切出的字段，保序；引号内逗号不参与切分，成对双引号还原为单个引号
 * @param unclosed 行尾仍处于引号内：引号未闭合，字段取已读部分并留痕待上层复核
 * @param emptyLine 整行空白：空行跳过，不进字段与平均字段数口径
 */
data class CsvLine(
    val fields: List<String>,
    val unclosed: Boolean,
    val emptyLine: Boolean,
)

/**
 * CSV 切分器：按 RFC 4180 口径做单行状态机切分。
 *
 * 为什么用状态机而不是裸 split(",")：引号包裹的字段里允许出现逗号、换行与成对
 * 转义引号，裸切分会把字段劈碎；状态机只在引号外认逗号，转义引号成对还原，
 * 未闭合不补引号，保留已读部分并打标，避免静默吞掉坏行。
 */
object CsvSplit {

    /** 双引号：字段包裹符，也是转义符。 */
    private const val QUOTE = '"'

    /** 字段分隔符：只在引号外生效。 */
    private const val COMMA = ','

    /**
     * 切单行。
     *
     * @param line 原始一行；null 或全空白判 emptyLine
     */
    fun splitLine(line: String?): CsvLine {
        if (line == null || line.isBlank()) {
            return CsvLine(emptyList(), unclosed = false, emptyLine = true)
        }

        val fields = mutableListOf<String>()
        val buf = StringBuilder()
        var inQuote = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == QUOTE -> {
                    if (inQuote) {
                        // 引号内再遇引号：下一个仍是引号才算成对转义，否则视为收口引号
                        if (i + 1 < line.length && line[i + 1] == QUOTE) {
                            buf.append(QUOTE)
                            i += 2
                            continue
                        }
                        inQuote = false
                    } else {
                        inQuote = true
                    }
                }
                c == COMMA && !inQuote -> {
                    fields.add(buf.toString())
                    buf.clear()
                }
                else -> buf.append(c)
            }
            i++
        }
        fields.add(buf.toString())

        // 行尾仍在引号内：未闭合。不臆造收口引号，已读字段照留，unclosed 留痕。
        return CsvLine(fields, unclosed = inQuote, emptyLine = false)
    }

    /**
     * 切整段文本：按换行拆行，去掉行尾回车后逐行走 [splitLine]。
     *
     * 为什么不在本层处理引号内跨行换行：CSV 引号内换行属于记录级跨行，本件只按
     * 物理行切分；跨行记录由上层按未闭合标记拼接，避免单件同时背行切与记录切两套口径。
     */
    fun splitText(text: String?): List<CsvLine> {
        if (text == null) return emptyList()
        return text.split('\n').map { raw ->
            splitLine(raw.removeSuffix("\r"))
        }
    }
}
