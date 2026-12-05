package io.legado.app.core.a2.rrule2

/**
 * rrule2 统计画像只读快照：解析 / 展开计数 + 三态分桶计数。
 *
 * 为什么用不可变快照：重复序列在提醒链路持续展开，直接暴露可变字段会让下游读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 回执入账轮次
 * @param parseCount 规则解析次数
 * @param expandCount 展开批次次数
 * @param occurrenceCount 展开条目总数（含被排除日）
 * @param excludedCount 被排除日条目数
 * @param assumedCount 推定态条数
 * @param clampedCount 钳制态条数
 * @param invalidCount 非法态条数
 */
data class RRule2Stats2(
    val rounds: Int,
    val parseCount: Int,
    val expandCount: Int,
    val occurrenceCount: Int,
    val excludedCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: RRule2Stats2 = RRule2Stats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：解析 / 展开回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；频次步进与排除跳过归 [RRuleKernel2]。
 */
class RRule2Stats2Recorder {

    private var rounds = 0
    private var parse = 0
    private var expand = 0
    private var occurrence = 0
    private var excluded = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    private fun bump(mark: RRuleMark2) {
        when (mark) {
            RRuleMark2.ASSUMED -> assumed++
            RRuleMark2.CLAMPED -> clamped++
            RRuleMark2.INVALID -> invalid++
            RRuleMark2.PLAIN -> Unit
        }
    }

    /** 上报一次规则解析回执。 */
    fun recordParse(rule: RRule2) {
        rounds++; parse++; bump(rule.mark)
    }

    /** 上报一次展开批次回执；条目与排除日分别入账。 */
    fun recordExpand(result: RRuleExpand2) {
        rounds++; expand++
        occurrence += result.occurrences.size
        excluded += result.occurrences.count { it.excluded }
        bump(result.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): RRule2Stats2 =
        RRule2Stats2(
            rounds = rounds,
            parseCount = parse,
            expandCount = expand,
            occurrenceCount = occurrence,
            excludedCount = excluded,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
