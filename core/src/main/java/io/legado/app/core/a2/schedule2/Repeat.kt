package io.legado.app.core.a2.schedule2

/** 重复类型：DAILY 每日；WEEKLY 按工作日掩码；MONTHLY 按月内日序。 */
enum class RepeatKind { DAILY, WEEKLY, MONTHLY }

/** 展开状态：OK 正常；EMPTY_MASK 掩码/日序为空返空；INVALID 日序越界。 */
enum class RepeatStatus { OK, EMPTY_MASK, INVALID }

/** 重复规则：weekdayMask 位 0..6 对应周一至周日；monthDays 为月内日序 1..31。 */
data class RepeatRule(
    val kind: RepeatKind,
    val weekdayMask: Int = 0,
    val monthDays: List<Int> = emptyList(),
)

/** 展开回执：ordinals 为命中的序数清单。 */
data class RepeatResult(val status: RepeatStatus, val ordinals: List<Int>)

/**
 * 重复规则展开器。
 *
 * 为什么空掩码返空而不是默认全选：空掩码通常是配置未完成，默认全选会把静默选择写成
 * 显性排程；返空 + EMPTY_MASK 留痕，上层可据此提示补全。
 */
object Repeat {

    /** 周一至周日共 7 位。 */
    private const val WEEKDAY_BITS = 7
    private const val MIN_MONTH_DAY = 1
    private const val MAX_MONTH_DAY = 31

    fun expand(rule: RepeatRule): RepeatResult = when (rule.kind) {
        RepeatKind.DAILY -> RepeatResult(RepeatStatus.OK, listOf(0))
        RepeatKind.WEEKLY -> expandWeekly(rule.weekdayMask)
        RepeatKind.MONTHLY -> expandMonthly(rule.monthDays)
    }

    private fun expandWeekly(mask: Int): RepeatResult {
        if (mask == 0) return RepeatResult(RepeatStatus.EMPTY_MASK, emptyList())
        val ordinals = mutableListOf<Int>()
        for (bit in 0 until WEEKDAY_BITS) {
            if (mask and (1 shl bit) != 0) ordinals.add(bit)
        }
        return RepeatResult(RepeatStatus.OK, ordinals)
    }

    private fun expandMonthly(days: List<Int>): RepeatResult {
        if (days.isEmpty()) return RepeatResult(RepeatStatus.EMPTY_MASK, emptyList())
        for (day in days) {
            if (day < MIN_MONTH_DAY || day > MAX_MONTH_DAY) {
                return RepeatResult(RepeatStatus.INVALID, emptyList())
            }
        }
        return RepeatResult(RepeatStatus.OK, days.distinct().sorted())
    }
}
