package io.legado.app.core.i18n.format

/**
 * 量词拼接件：中文语境「三章」「十二章」读数 + 量词；非中文语境数字保留阿拉伯。
 *
 * 为什么独立成件：读数归 [ChineseNumberFormatter]，本件只管量词挂接与语种口径；
 * 单复数屈折归 [PluralSelector] 件，本件不越界做复数变格。纯 JVM 纯函数。
 *
 * 边界：量词空白时只输出数字并标 MISSING_MEASURE，不拼空后缀；零值标 ZERO；
 * 读数越界兜底时数字口径跟随读数件标记。
 */
object QuantityPhrase {

    /** 拼接标记：PLAIN 正常中文拼接；ZERO 零值；FALLBACK_NUMERIC 读数越界保留阿拉伯；
     *  NON_ZH_ARABIC 非中文语种；MISSING_MEASURE 量词缺失只出数字。 */
    enum class Mark { PLAIN, ZERO, FALLBACK_NUMERIC, NON_ZH_ARABIC, MISSING_MEASURE }

    /** 拼接回执：[text] 出口短语；[mark] 口径；[reason] 留痕。 */
    data class QuantityResult(
        val text: String,
        val mark: Mark,
        val reason: String,
    )

    /** 是否中文语种：标签主段以 zh 起头（zh / zh-CN / zh-Hans 同口径）。 */
    private fun isZh(localeTag: String): Boolean =
        localeTag.trim().lowercase().substringBefore('-').startsWith("zh")

    /** 读数标记映射：口径内直译 → PLAIN；越界 / 负数兜底 → FALLBACK_NUMERIC。 */
    private fun mapReadMark(read: ChineseNumberFormatter.Mark): Mark =
        if (read == ChineseNumberFormatter.Mark.PLAIN) Mark.PLAIN else Mark.FALLBACK_NUMERIC

    /**
     * 拼接入口：[number] 数量；[measureWord] 量词（章 / 回 / 页）；[localeTag] 语种标签。
     * 量词空白兜底不崩；非中文走阿拉伯数字 + 原词，单复数由调用方交 PluralSelector。
     */
    fun phrase(number: Long, measureWord: String, localeTag: String = "zh"): QuantityResult {
        val tag = localeTag.trim().lowercase()
        val measure = measureWord.trim()

        if (measure.isEmpty()) {
            val read = ChineseNumberFormatter.format(number)
            return QuantityResult(
                text = read.text,
                mark = Mark.MISSING_MEASURE,
                reason = "量词为空，仅输出数字（${read.reason}）",
            )
        }

        if (!isZh(tag)) {
            return QuantityResult(
                text = "$number $measure",
                mark = Mark.NON_ZH_ARABIC,
                reason = "非中文语种，数字保留阿拉伯，量词按原词拼接",
            )
        }

        val read = ChineseNumberFormatter.format(number)
        val mark = when {
            number == 0L -> Mark.ZERO
            else -> mapReadMark(read.mark)
        }
        return QuantityResult(
            text = read.text + measure,
            mark = mark,
            reason = "中文读数 + 量词拼接",
        )
    }
}
