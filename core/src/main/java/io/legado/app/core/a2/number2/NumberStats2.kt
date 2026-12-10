package io.legado.app.core.a2.number2

/**
 * 数字量词画像只读快照。
 *
 * 为什么按体例分列计数：上层要看文本里章节号是中文小写、大写还是阿拉伯数字，
 * 以决定排序与补零口径；混在一个「数字总数」里无法分体例对账。
 *
 * @param rounds 解析轮次（单值 + 区间合计）
 * @param parsedCount 成功解析的单值个数
 * @param invalidCount 非法条目数
 * @param upperCount 大写体例个数
 * @param lowerCount 中文小写体例个数
 * @param traditionalCount 繁体万 / 亿体例个数
 * @param digitCount 阿拉伯数字体例个数
 * @param rangeCount 区间回执个数
 * @param assumedCount 推定条目数
 * @param clampedCount 钳制条目数
 */
data class NumberStats2(
    val rounds: Int,
    val parsedCount: Int,
    val invalidCount: Int,
    val upperCount: Int,
    val lowerCount: Int,
    val traditionalCount: Int,
    val digitCount: Int,
    val rangeCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: NumberStats2 = NumberStats2(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            parsedCount: Int,
            invalidCount: Int,
            upperCount: Int,
            lowerCount: Int,
            traditionalCount: Int,
            digitCount: Int,
            rangeCount: Int,
            assumedCount: Int,
            clampedCount: Int,
        ): NumberStats2 = NumberStats2(
            rounds = rounds,
            parsedCount = parsedCount,
            invalidCount = invalidCount,
            upperCount = upperCount,
            lowerCount = lowerCount,
            traditionalCount = traditionalCount,
            digitCount = digitCount,
            rangeCount = rangeCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
        )
    }
}

/**
 * 可变累加器：单值与区间两条支路就地递增，取 [snapshot] 冻结一帧上报。
 */
class NumberStats2Recorder {

    private var rounds = 0
    private var parsedCount = 0
    private var invalidCount = 0
    private var upperCount = 0
    private var lowerCount = 0
    private var traditionalCount = 0
    private var digitCount = 0
    private var rangeCount = 0
    private var assumedCount = 0
    private var clampedCount = 0

    /** 上报一个单值解析回执。 */
    fun recordParse(parse: NumberParse2) {
        rounds++
        if (parse.value == null) {
            invalidCount++
        } else {
            parsedCount++
            when (parse.numeralCase) {
                NumeralCase2.UPPER -> upperCount++
                NumeralCase2.LOWER -> lowerCount++
                NumeralCase2.TRADITIONAL -> traditionalCount++
                NumeralCase2.DIGIT -> digitCount++
                NumeralCase2.UNKNOWN -> Unit
            }
        }
        when (parse.mark) {
            Mark2.ASSUMED -> assumedCount++
            Mark2.CLAMPED -> clampedCount++
            Mark2.INVALID -> Unit
            else -> Unit
        }
    }

    /** 上报一个区间回执；区间非法计入非法数，不计入单值成功数。 */
    fun recordRange(range: NumberRange2) {
        rounds++
        rangeCount++
        if (range.invalid) invalidCount++
        when (range.mark) {
            Mark2.ASSUMED -> assumedCount++
            Mark2.CLAMPED -> clampedCount++
            Mark2.INVALID -> Unit
            else -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): NumberStats2 = NumberStats2.snapshot(
        rounds = rounds,
        parsedCount = parsedCount,
        invalidCount = invalidCount,
        upperCount = upperCount,
        lowerCount = lowerCount,
        traditionalCount = traditionalCount,
        digitCount = digitCount,
        rangeCount = rangeCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
    )
}
