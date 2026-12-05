package io.legado.app.core.a2.rrule2

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/**
 * 重复规则内核：FREQ / INTERVAL / BYDAY 简化子集解析、展开 N 次、跳过排除日、越界终止。
 *
 * 纯计算：不读系统时钟、不联网、不做 IO、不持线程、无可变全局；锚点时刻由入参
 * startEpoch 带入。时间口径：UTC 民用日历，一日 86400 秒，不计闰秒。本层只算日期
 * 序列，真正的提醒投递与回调归上层接线。
 */
object RRuleKernel2 {

    /** 展开上界年份：候选日落入该年之后即判越界终止。 */
    const val MAX_YEAR: Int = 9999

    private const val SECONDS_PER_DAY: Long = 86400L

    /**
     * 解析规则文本，形如 `FREQ=DAILY;INTERVAL=2;BYDAY=MO,FR;COUNT=5`。
     *
     * - FREQ 未知、COUNT ≤0、BYDAY 别名不可解析、出现未知键：整式 [RRuleMark2.INVALID]。
     * - INTERVAL ≤0：夹回 1，记 [RRuleMark2.CLAMPED]。
     * - BYDAY 挂在非 WEEKLY 频次上：字段被忽略，记 [RRuleMark2.ASSUMED]。
     */
    fun parse(text: String, exDates: List<Long> = emptyList()): RRule2 {
        val pairs = text.trim().split(";").filter { it.isNotBlank() }
        var freq: Freq2? = null
        var interval = 1
        var byDay: Set<Int> = emptySet()
        var count = 1
        var invalid = false
        var clamped = false
        for (pair in pairs) {
            val kv = pair.split("=", limit = 2)
            if (kv.size != 2) {
                invalid = true
                continue
            }
            when (kv[0].trim().uppercase()) {
                "FREQ" -> freq = RRuleField2.parseFreq(kv[1].trim()) ?: run { invalid = true; null }
                "INTERVAL" -> {
                    val n = kv[1].trim().toIntOrNull() ?: run { invalid = true; 1 }
                    if (n <= 0) {
                        clamped = true
                        interval = 1
                    } else {
                        interval = n
                    }
                }
                "BYDAY" -> byDay = RRuleField2.parseByDay(kv[1].trim()) ?: run { invalid = true; emptySet() }
                "COUNT" -> count = kv[1].trim().toIntOrNull() ?: run { invalid = true; 0 }
                else -> invalid = true
            }
        }
        if (freq == null || count <= 0) invalid = true
        val mark = when {
            invalid -> RRuleMark2.INVALID
            clamped -> RRuleMark2.CLAMPED
            byDay.isNotEmpty() && freq != Freq2.WEEKLY -> RRuleMark2.ASSUMED
            else -> RRuleMark2.PLAIN
        }
        return RRule2(freq ?: Freq2.DAILY, interval, byDay, count, exDates.toSet(), mark, text)
    }

    /**
     * 自锚点展开序列。
     *
     * @param rule 解析后的规则
     * @param startEpoch 锚点日 00:00:00Z 纪元秒；负值判 INVALID
     * @param maxOccurrences 调用方条数上限；达到上限截断并记 [RRuleMark2.ASSUMED]
     * @return 展开批量回执；触及 [MAX_YEAR] 上界时 terminated=true
     */
    fun expand(rule: RRule2, startEpoch: Long, maxOccurrences: Int = Int.MAX_VALUE): RRuleExpand2 {
        if (rule.mark == RRuleMark2.INVALID || startEpoch < 0) {
            return RRuleExpand2(emptyList(), false, RRuleMark2.INVALID)
        }
        val startDate = LocalDate.ofEpochDay(Math.floorDiv(startEpoch, SECONDS_PER_DAY))
        val out = ArrayList<RRuleOccurrence2>()
        var nonExcluded = 0
        var k = 0
        var truncatedByCap = false
        while (nonExcluded < rule.count) {
            val (candidate, dayClamped) = stepDate(rule, startDate, k)
            if (candidate.year > MAX_YEAR) return RRuleExpand2(out, true, RRuleMark2.ASSUMED)
            if (rule.freq == Freq2.WEEKLY && rule.byDay.isNotEmpty() &&
                !rule.byDay.contains(candidate.dayOfWeek.value % 7)
            ) {
                k++
                continue
            }
            val ts = candidate.toEpochSecond(LocalTime.MIDNIGHT, ZoneOffset.UTC)
            val excluded = rule.exDates.contains(ts)
            val occMark = if (dayClamped) RRuleMark2.CLAMPED else RRuleMark2.PLAIN
            out.add(RRuleOccurrence2(ts, if (excluded) -1 else nonExcluded, excluded, occMark))
            if (!excluded) nonExcluded++
            k++
            if (out.size >= maxOccurrences) {
                truncatedByCap = true
                break
            }
        }
        val mark = if (truncatedByCap) RRuleMark2.ASSUMED else RRuleMark2.PLAIN
        return RRuleExpand2(out, false, mark)
    }

    /** 按频次步进 k 步；月 / 年频次锚日超出当月天数时夹回当月末日。 */
    private fun stepDate(rule: RRule2, anchor: LocalDate, k: Int): Pair<LocalDate, Boolean> {
        return when (rule.freq) {
            Freq2.DAILY -> anchor.plusDays(rule.interval.toLong() * k) to false
            Freq2.WEEKLY -> anchor.plusDays(rule.interval.toLong() * 7L * k) to false
            Freq2.MONTHLY -> clampDay(anchor, anchor.plusMonths(rule.interval.toLong() * k))
            Freq2.YEARLY -> clampDay(anchor, anchor.plusYears(rule.interval.toLong() * k))
        }
    }

    /** 锚日晚于当月天数：回当月末日并标记钳制；否则原样返回。 */
    private fun clampDay(anchor: LocalDate, candidate: LocalDate): Pair<LocalDate, Boolean> {
        val dim = RRuleField2.daysInMonth(candidate.year, candidate.monthValue)
        return if (anchor.dayOfMonth > dim) {
            candidate.withDayOfMonth(dim) to true
        } else {
            candidate to false
        }
    }
}
