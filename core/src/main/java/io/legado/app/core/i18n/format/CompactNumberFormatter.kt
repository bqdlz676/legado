package io.legado.app.core.i18n.format

/**
 * 数字短单位与千分位件：中文「1.2 万 / 1 亿」、英文「12K / 3.4M / 2.1B」，另给千分位分组。
 *
 * 为什么独立成件：短单位是展示层口径，与读数 / 量词正交；纯 JVM 纯函数，
 * 不调格式化 API、不碰 Locale 隐式格式、不读时钟。
 *
 * 边界：零值记 `0`；负数带负号递归格式化；未达阈值原样输出；短单位保留一位小数，
 * 小数为 0 时去掉 `.0`；分组仅按三位切分，固定逗号分隔。
 */
object CompactNumberFormatter {

    /** 短单位标记：PLAIN 未达阈值原样；COMPACTED 已压短单位；ZERO 零值；NEGATIVE 负数。 */
    enum class Mark { PLAIN, COMPACTED, ZERO, NEGATIVE }

    /** 短单位回执：[text] 出口文案；[mark] 口径；[reason] 留痕。 */
    data class CompactResult(
        val text: String,
        val mark: Mark,
        val reason: String,
    )

    /** 单位档：阈值从大到小探测；[suffix] 短单位后缀。 */
    private data class Unit(val threshold: Long, val suffix: String)

    /** 中文单位档：亿 → 万；未达万阈值原样。 */
    private val ZH_UNITS: List<Unit> = listOf(Unit(1_0000_0000, "亿"), Unit(1_0000, "万"))

    /** 英文单位档：B → M → K；未达 K 阈值原样。 */
    private val EN_UNITS: List<Unit> = listOf(Unit(1_000_000_000, "B"), Unit(1_000_000, "M"), Unit(1_000, "K"))

    /** 是否中文语种：与量词件同口径，主段 zh 起头。 */
    private fun isZh(localeTag: String): Boolean =
        localeTag.trim().lowercase().substringBefore('-').startsWith("zh")

    /**
     * 短单位入口：[number] 整数；[localeTag] 决定单位档（zh 万/亿，其余 K/M/B）。
     * 一位小数四舍五入：先放大十倍取整再除回，避免浮点尾差；小数为零去尾零。
     */
    fun formatCompact(number: Long, localeTag: String = "zh"): CompactResult {
        if (number == 0L) return CompactResult("0", Mark.ZERO, "零值短单位口径记 0")
        if (number < 0L) {
            val abs = formatCompact(-number, localeTag)
            return CompactResult("-${abs.text}", Mark.NEGATIVE, "负数带负号递归格式化")
        }

        val units = if (isZh(localeTag)) ZH_UNITS else EN_UNITS
        for (unit in units) {
            if (number >= unit.threshold) {
                // 放大十倍四舍五入：(number*10 + 阈值/2) / 阈值，全整数运算。
                val tenth = (number * 10 + unit.threshold / 2) / unit.threshold
                val intPart = tenth / 10
                val frac = tenth % 10
                val body = if (frac == 0L) intPart.toString() else "$intPart.$frac"
                return CompactResult("$body${unit.suffix}", Mark.COMPACTED, "短单位 ${unit.suffix}")
            }
        }
        return CompactResult(number.toString(), Mark.PLAIN, "未达短单位阈值，原样输出")
    }

    /** 千分位分组：纯整除反转切分，固定逗号；负数递归绝对值后补负号。 */
    fun formatGrouped(number: Long): String {
        if (number < 0L) return "-${formatGrouped(-number)}"
        val raw = number.toString()
        val sb = StringBuilder()
        var count = 0
        for (ch in raw.reversed()) {
            if (count > 0 && count % 3 == 0) sb.append(',')
            sb.append(ch)
            count++
        }
        return sb.reverse().toString()
    }
}
