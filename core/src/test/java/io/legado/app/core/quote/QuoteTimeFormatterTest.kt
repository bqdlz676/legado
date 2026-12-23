package io.legado.app.core.quote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * [QuoteTimeFormatter] 摘录时刻相对化单测（纯 JVM，只用 org.junit 与 java.time 夹具）。
 *
 * 断言回源生产件 KDoc 口径：六档文案（刚刚 / N 分钟前 / 今天 HH:mm / 昨天 HH:mm /
 * M月d日 / yyyy年M月d日）与分组键一一对应；负值 / 未来超容差落时刻非法；时区偏移越界 /
 * 参考时刻非法落拒绝；同输入幂等、结果确定、时分两位补零而月日不补零。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class QuoteTimeFormatterTest {

    /** 夹具时区偏移：UTC+8。 */
    private val OFFSET_MINUTES: Int = 480

    /** 夹具固定参考时刻：2026-12-03 12:00:00，UTC+8；不读系统时钟。 */
    private val referenceMillis: Long = LocalDateTime
        .of(2026, 12, 3, 12, 0, 0)
        .toInstant(ZoneOffset.ofTotalSeconds(OFFSET_MINUTES * 60))
        .toEpochMilli()

    /** 夹具：把本地日历时刻折算成同偏移下的毫秒时间戳。 */
    private fun ldt(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime
            .of(year, month, day, hour, minute)
            .toInstant(ZoneOffset.ofTotalSeconds(OFFSET_MINUTES * 60))
            .toEpochMilli()

    /** 夹具快捷折算，参考时刻与偏移走默认值。 */
    private fun format(
        momentMillis: Long,
        referenceMillis: Long = this.referenceMillis,
        offsetMinutes: Int = OFFSET_MINUTES,
    ): QuoteTimeState = QuoteTimeFormatter.format(
        QuoteTimeInput(momentMillis, referenceMillis, offsetMinutes),
    )

    /** 夹具：把成品状态强转成品分支并回带，失败即红。 */
    private fun formatted(state: QuoteTimeState): QuoteTimeState.Formatted =
        state as QuoteTimeState.Formatted

    @Test
    fun `零秒归刚刚档`() {
        // 红点：流逝秒数为负或被误归分钟 / 日期档，文案与分组键断言会红。
        val state = formatted(format(referenceMillis))
        assertEquals("刚刚", state.text)
        assertEquals(TimeTier.JUST, state.tier)
        assertEquals(TimeGroupKey.JUST, state.groupKey)
        assertEquals("just", state.groupKey.key)
    }

    @Test
    fun `59秒仍归刚刚档`() {
        // 红点：刚刚阈值被改成小于 59 秒，59 秒误进分钟档，文案断言会红。
        val state = formatted(format(referenceMillis - 59_000))
        assertEquals("刚刚", state.text)
        assertEquals(TimeTier.JUST, state.tier)
    }

    @Test
    fun `60秒进分钟档文案1分钟前`() {
        // 红点：刚刚阈值边界外推，或分钟换算向上取整，文案与分组键断言会红。
        val state = formatted(format(referenceMillis - 60_000))
        assertEquals("1 分钟前", state.text)
        assertEquals(TimeTier.MINUTES_AGO, state.tier)
        assertEquals(TimeGroupKey.MINUTES_AGO, state.groupKey)
        assertEquals("minutes_ago", state.groupKey.key)
    }

    @Test
    fun `59分钟仍在分钟档`() {
        // 红点：分钟档上限被改成小于 59 分钟，59 分钟误落日期档，文案断言会红。
        val state = formatted(format(referenceMillis - 59 * 60_000L))
        assertEquals("59 分钟前", state.text)
        assertEquals(TimeTier.MINUTES_AGO, state.tier)
    }

    @Test
    fun `两分钟文案取整向下`() {
        // 红点：分钟换算四舍五入或向上取整，120 秒被写成 3 分钟，文案断言会红。
        val state = formatted(format(referenceMillis - 120_000))
        assertEquals("2 分钟前", state.text)
    }

    @Test
    fun `同一日落今天档`() {
        // 红点：本地日期比较误用系统时区，或今天档被昨天 / 同年档抢先命中，文案断言会红。
        val state = formatted(format(ldt(2026, 12, 3, 10, 0)))
        assertEquals("今天 10:00", state.text)
        assertEquals(TimeTier.TODAY, state.tier)
        assertEquals(TimeGroupKey.TODAY, state.groupKey)
        assertEquals("today", state.groupKey.key)
    }

    @Test
    fun `前一天落昨天档`() {
        // 红点：昨天判定差一天（减 2 天或未减天），前一天被误归同年档，文案断言会红。
        val state = formatted(format(ldt(2026, 12, 2, 11, 0)))
        assertEquals("昨天 11:00", state.text)
        assertEquals(TimeTier.YESTERDAY, state.tier)
        assertEquals(TimeGroupKey.YESTERDAY, state.groupKey)
        assertEquals("yesterday", state.groupKey.key)
    }

    @Test
    fun `同年不同日落同年月日档`() {
        // 红点：同年判定误看月份，或月日补零规则被套到日期档，文案断言会红。
        val state = formatted(format(ldt(2026, 3, 5, 7, 0)))
        assertEquals("3月5日", state.text)
        assertEquals(TimeTier.SAME_YEAR, state.tier)
        assertEquals(TimeGroupKey.SAME_YEAR, state.groupKey)
        assertEquals("same_year", state.groupKey.key)
    }

    @Test
    fun `更早年份落年份档`() {
        // 红点：年份比较误看同年，或格式丢年份段，文案与分组键断言会红。
        val state = formatted(format(ldt(2025, 12, 1, 9, 30)))
        assertEquals("2025年12月1日", state.text)
        assertEquals(TimeTier.EARLIER_YEAR, state.tier)
        assertEquals(TimeGroupKey.EARLIER_YEAR, state.groupKey)
        assertEquals("earlier_year", state.groupKey.key)
    }

    @Test
    fun `分组键与文案档位一一对应`() {
        // 红点：档位与分组键表错位（如今天档回昨天键），逐档键串断言会红。
        val cases = listOf(
            ldt(2026, 12, 3, 8, 5) to TimeGroupKey.TODAY,
            ldt(2026, 12, 2, 8, 5) to TimeGroupKey.YESTERDAY,
            ldt(2026, 4, 20, 8, 5) to TimeGroupKey.SAME_YEAR,
            ldt(2024, 4, 20, 8, 5) to TimeGroupKey.EARLIER_YEAR,
        )
        for ((moment, expectedKey) in cases) {
            val state = formatted(format(moment))
            assertEquals(expectedKey, state.groupKey)
            assertEquals(expectedKey, state.tier.groupKey)
        }
    }

    @Test
    fun `未来超容差落时刻非法`() {
        // 红点：未来时刻被静默折算成相对文案，或容差边界外推，非法分支断言会红。
        val future = referenceMillis + 61_000
        val state = format(future)
        assertTrue(state is QuoteTimeState.InvalidMoment)
        val illegal = state as QuoteTimeState.InvalidMoment
        assertEquals(InvalidMomentReason.FUTURE_OVER_TOLERANCE, illegal.reasonCode)
        assertEquals(future, illegal.momentMillis)
        assertTrue(illegal.reason.isNotBlank())
    }

    @Test
    fun `负时刻落时刻非法`() {
        // 红点：负时刻被按 0 兜底进刚刚档，非法分支断言会红。
        val state = format(-1)
        assertTrue(state is QuoteTimeState.InvalidMoment)
        val illegal = state as QuoteTimeState.InvalidMoment
        assertEquals(InvalidMomentReason.NEGATIVE_MOMENT, illegal.reasonCode)
        assertEquals(-1, illegal.momentMillis)
        assertTrue(illegal.reason.isNotBlank())
    }

    @Test
    fun `时区偏移下界越界落拒绝`() {
        // 红点：偏移下界被放宽，-721 分钟未被拒绝，拒绝分支断言会红。
        val state = format(referenceMillis, offsetMinutes = MIN_OFFSET_MINUTES - 1)
        assertTrue(state is QuoteTimeState.Rejected)
        val rejected = state as QuoteTimeState.Rejected
        assertEquals(QuoteTimeRejectReason.OFFSET_OUT_OF_RANGE, rejected.reasonCode)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `时区偏移上界越界落拒绝`() {
        // 红点：偏移上界被放宽，841 分钟未被拒绝，拒绝分支断言会红。
        val state = format(referenceMillis, offsetMinutes = MAX_OFFSET_MINUTES + 1)
        assertTrue(state is QuoteTimeState.Rejected)
        val rejected = state as QuoteTimeState.Rejected
        assertEquals(QuoteTimeRejectReason.OFFSET_OUT_OF_RANGE, rejected.reasonCode)
    }

    @Test
    fun `参考时刻为零落拒绝`() {
        // 红点：零参考时刻被当作当前时刻或合法基准，拒绝分支断言会红。
        val state = format(momentMillis = 1_000, referenceMillis = 0)
        assertTrue(state is QuoteTimeState.Rejected)
        val rejected = state as QuoteTimeState.Rejected
        assertEquals(QuoteTimeRejectReason.REFERENCE_MOMENT_INVALID, rejected.reasonCode)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `参考时刻为负落拒绝`() {
        // 红点：负参考时刻未先于时刻校验被放行，拒绝分支断言会红。
        val state = format(momentMillis = 1_000, referenceMillis = -1_000)
        assertTrue(state is QuoteTimeState.Rejected)
        val rejected = state as QuoteTimeState.Rejected
        assertEquals(QuoteTimeRejectReason.REFERENCE_MOMENT_INVALID, rejected.reasonCode)
    }

    @Test
    fun `同输入两次折算幂等`() {
        // 红点：成品含可变状态或依赖遍历序，两次调用文案 / 档位 / 键串不一致，断言会红。
        val input = QuoteTimeInput(ldt(2026, 12, 3, 9, 30), referenceMillis, OFFSET_MINUTES)
        val first = QuoteTimeFormatter.format(input)
        val second = QuoteTimeFormatter.format(input)
        assertEquals(first, second)
        val a = formatted(first)
        val b = formatted(second)
        assertEquals(a.text, b.text)
        assertEquals(a.tier, b.tier)
        assertEquals(a.groupKey, b.groupKey)
    }

    @Test
    fun `多次调用结果确定`() {
        // 红点：输出混入哈希序 / 随机序 / 系统时钟，三次调用结果发散，断言会红。
        val moment = ldt(2026, 11, 2, 6, 15)
        val first = formatted(format(moment))
        val second = formatted(format(moment))
        val third = formatted(format(moment))
        assertEquals(first.text, second.text)
        assertEquals(second.text, third.text)
        assertEquals(first.groupKey, third.groupKey)
    }

    @Test
    fun `时分两位零填充`() {
        // 红点：早间时刻小时 / 分钟未补零，出现「今天 8:5」而非「今天 08:05」，文案断言会红。
        val state = formatted(format(ldt(2026, 12, 3, 8, 5)))
        assertEquals("今天 08:05", state.text)
    }

    @Test
    fun `日期档月日不零填充`() {
        // 红点：补零规则被误套到月日，出现「03月05日」，文案断言会红。
        val state = formatted(format(ldt(2026, 3, 5, 16, 40)))
        assertEquals("3月5日", state.text)
    }

    @Test
    fun `容差内未来时刻按刚刚接受`() {
        // 红点：容差内轻微未来被拒，或被归进分钟档，刚刚档断言会红。
        val slightFuture = referenceMillis + 30_000
        val state = formatted(format(slightFuture))
        assertEquals("刚刚", state.text)
        assertEquals(TimeTier.JUST, state.tier)
    }

    @Test
    fun `事件携带同口径输入`() {
        // 红点：事件入参与直调输入口径不一致，两条链路结果发散，断言会红。
        val input = QuoteTimeInput(ldt(2026, 12, 3, 11, 20), referenceMillis, OFFSET_MINUTES)
        val event = QuoteTimeEvent.Format(input)
        assertEquals(input, event.input)
        assertEquals(QuoteTimeFormatter.format(input), QuoteTimeFormatter.format(event.input))
    }
}
