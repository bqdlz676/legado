package io.legado.app.core.timeline

/**
 * FU-243 马克思数据表（Compute，纯 JVM，确定性，零平台依赖；不读盘、不联网、不取时钟随机）。
 *
 * 〔干什么〕把已读到内存的文本行解析成马克思年表条目：时间点原文 / 年份 / 地点 / 事件 /
 * 出处 / 原文摘句；不合规行进告警清单，不丢行、不抛异常穿透。
 *
 * 〔为什么归 timeline〕年表条目是时间轴宿主（FU-242）的数据源；本件只做文本 → 条目规则
 * 转换，不持有轴状态、不渲染、不接 assets。
 *
 * 〔与 FU-114 的分工〕资源读取归 FU-114 端口；本件入口 [parseLines] 只吃已读到内存的
 * 文本行序列，函数体内无文件 / 网络访问；接线层把端口文本转成行序列再喂给本件。
 *
 * 〔口径冻结〕
 *  - 列分隔：制表符 `\t`；列序 dateText / year / place / event / source / quote；
 *  - 以 `#` 开头的行作表头 / 注释跳过；空行跳过；
 *  - 缺列进 warnings 但行保留：可空列记 null，非空列记空串；
 *  - 年份：year 列可解析为整数则填入；不可解析 / 留空时回退 dateText 前导四位年份，
 *    仍取不到记 null 并告警；本件不做历法换算。
 *
 * 〔适用边界〕时间点按原文保留；地点 / 摘句可空；告警为字符串清单，供排障回源，不分级。
 */

/** 马克思年表条目：一条时间地点事件记录。 */
data class MarxEntry(
    /** 时间点原文：年份 / 年月 / 日期文本，原值保留。 */
    val dateText: String,
    /** 解析出的公历年；取不到记 null（不做纪年换算）。 */
    val year: Int?,
    /** 地点原文（可空）。 */
    val place: String?,
    /** 事件简述原文。 */
    val event: String,
    /** 出处文献 / 卷次标记。 */
    val source: String,
    /** 原文摘句（可空）。 */
    val quote: String?,
)

/** 解析结果：条目清单 + 告警字符串清单；两类清单均不可变快照。 */
data class ParseResult(
    val entries: List<MarxEntry>,
    val warnings: List<String>,
)

/** 年表解析器：纯函数，重复调用结果一致，无全局可变状态。 */
object MarxTable {

    /** 列序与列数；缺列按 [COLUMN_COUNT] 对账。 */
    private const val COLUMN_COUNT = 6

    /** 前导四位年份：dateText 回退取值用（如「1818-05-05」取 1818）。 */
    private val LEADING_YEAR = Regex("""\d{4}""")

    /**
     * 纯解析入口：输入文本行序列，输出条目清单 + 告警清单。
     *
     * 〔边界〕空序列 → 空条目 + 空告警；`#` 行 / 空行跳过；缺列告警但不丢行；
     * 非法年份记 null 并告警。本函数不做任何文件 / 网络 / 时钟访问。
     */
    fun parseLines(lines: Sequence<String>): ParseResult {
        val entries = ArrayList<MarxEntry>()
        val warnings = ArrayList<String>()

        lines.forEachIndexed { index, raw ->
            val lineNo = index + 1
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEachIndexed

            // 先按原始行切列：整行 trim 会吃掉尾随列分隔符，使末列空摘句的六列行被误判成缺列；
            // 各字段取值时再单独 trim（可空列留 null，非空列留空串）。
            val fields = raw.split("\t", limit = COLUMN_COUNT)
            if (fields.size < COLUMN_COUNT) {
                warnings.add("第 $lineNo 行缺列：${fields.size}/$COLUMN_COUNT，缺失列按空处理，行保留")
            }

            val dateText = fields.getOrNull(0).orEmpty()
            val yearText = fields.getOrNull(1)?.trim()?.ifEmpty { null }
            val place = fields.getOrNull(2)?.trim()?.ifEmpty { null }
            val event = fields.getOrNull(3).orEmpty()
            val source = fields.getOrNull(4).orEmpty()
            val quote = fields.getOrNull(5)?.trim()?.ifEmpty { null }

            val year = yearText?.toIntOrNull() ?: LEADING_YEAR.find(dateText)?.value?.toIntOrNull()
            when {
                yearText != null && yearText.toIntOrNull() == null ->
                    warnings.add("第 $lineNo 行年份「$yearText」非法，year 记 null")
                year == null ->
                    warnings.add("第 $lineNo 行年份不可解析：year 列与 dateText 均无年份，year 记 null")
            }

            entries.add(MarxEntry(dateText, year, place, event, source, quote))
        }

        return ParseResult(entries.toList(), warnings.toList())
    }
}
