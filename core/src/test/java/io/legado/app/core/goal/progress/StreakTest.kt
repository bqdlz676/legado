package io.legado.app.core.goal.progress

import io.legado.app.core.goal.progress.streak.StreakCalendar
import io.legado.app.core.goal.progress.streak.StreakCounter
import io.legado.app.core.goal.progress.streak.StreakState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * [StreakCounter] 连续达成单测（纯 JVM，只用 org.junit；不跑编译、不接渲染层）。
 *
 * 断言回源生产件 KDoc 口径：跨日连续计数；断档清零并留断点；跨月 / 跨年按日历日序号推进；
 * 日期只由 nowMs + offsetSeconds 换算，不读系统钟。每条用例标注「改坏哪条规则会让它红」。
 */
class StreakTest {

    /** 东八区偏移秒。 */
    private val cst = 28800

    /** 指定本地日 00:00 的 epoch 毫秒（注入 nowMs，内核不读系统钟）。 */
    private fun ms(year: Int, month: Int, day: Int, offsetSeconds: Int = cst): Long =
        StreakCalendar.dayStartMs(year, month, day, offsetSeconds)

    /** 正例 1：空基线全零、断点与最近达成日均为 null。 */
    @Test
    fun `空基线全零`() {
        val empty = StreakState.empty()
        assertEquals(0, empty.current)
        assertEquals(0, empty.longest)
        assertNull(empty.lastAchievedDayKey)
        assertNull(empty.brokenDayKey)
        assertEquals(0, empty.days.size)
    }

    /** 正例 2：首日达成，连续与最长均为 1，记录最近达成日、无断点。 */
    @Test
    fun `首日达成起算`() {
        val state = StreakCounter.record(StreakState.empty(), true, ms(2026, 12, 6), cst)
        assertEquals(1, state.current)
        assertEquals(1, state.longest)
        assertEquals(20261206L, state.lastAchievedDayKey)
        assertNull(state.brokenDayKey)
    }

    /** 正例 3：相邻自然日连续，当前连续累加、最长同步更新。 */
    @Test
    fun `相邻日连续累加`() {
        val first = StreakCounter.record(StreakState.empty(), true, ms(2026, 12, 6), cst)
        val second = StreakCounter.record(first, true, ms(2026, 12, 7), cst)
        assertEquals(2, second.current)
        assertEquals(2, second.longest)
    }

    /** 正例 4：断档当日连续清零，断点留到断档日。 */
    @Test
    fun `断档清零留断点`() {
        val first = StreakCounter.record(StreakState.empty(), true, ms(2026, 12, 6), cst)
        val second = StreakCounter.record(first, true, ms(2026, 12, 7), cst)
        val broken = StreakCounter.record(second, false, ms(2026, 12, 8), cst)
        assertEquals(0, broken.current)
        assertEquals(20261208L, broken.brokenDayKey)
        assertEquals(2, broken.longest)
    }

    /** 正例 5：断档后再达成，从 1 重新起算；历史断点保留不被覆盖。 */
    @Test
    fun `断档后重新起算保留断点`() {
        val first = StreakCounter.record(StreakState.empty(), true, ms(2026, 12, 6), cst)
        val broken = StreakCounter.record(first, false, ms(2026, 12, 7), cst)
        val again = StreakCounter.record(broken, true, ms(2026, 12, 8), cst)
        assertEquals(1, again.current)
        assertEquals(20261207L, again.brokenDayKey)
        assertEquals(20261208L, again.lastAchievedDayKey)
    }

    /** 正例 6：跨月边界——1 月 31 日接 2 月 1 日仍算相邻连续。 */
    @Test
    fun `跨月连续`() {
        val first = StreakCounter.record(StreakState.empty(), true, ms(2026, 1, 31), cst)
        val second = StreakCounter.record(first, true, ms(2026, 2, 1), cst)
        assertEquals(2, second.current)
        assertEquals(2, second.longest)
    }

    /** 正例 7：跨年边界——12 月 31 日接次年 1 月 1 日仍算相邻连续。 */
    @Test
    fun `跨年连续`() {
        val first = StreakCounter.record(StreakState.empty(), true, ms(2026, 12, 31), cst)
        val second = StreakCounter.record(first, true, ms(2027, 1, 1), cst)
        assertEquals(2, second.current)
        assertEquals(20270101L, second.lastAchievedDayKey)
    }

    /** 正例 8：中间缺一天，再达成不接上一段，当前连续回到 1。 */
    @Test
    fun `缺日不接前段`() {
        val first = StreakCounter.record(StreakState.empty(), true, ms(2026, 12, 6), cst)
        val missed = StreakCounter.record(first, true, ms(2026, 12, 8), cst)
        assertEquals(1, missed.current)
        assertEquals(20261208L, missed.lastAchievedDayKey)
    }

    /** 正例 9：日键格式为 yyyyMMdd，同日同入参恒同键。 */
    @Test
    fun `日键格式稳定`() {
        assertEquals(20261207L, StreakCalendar.localDayKey(ms(2026, 12, 7), cst))
    }

    /** 正例 10：偏移秒决定归属日——同一时刻按 UTC 归前一日，按东八区归当日。 */
    @Test
    fun `偏移决定归属日`() {
        val moment = ms(2026, 12, 7, cst)
        assertEquals(20261206L, StreakCalendar.localDayKey(moment, 0))
        assertEquals(20261207L, StreakCalendar.localDayKey(moment, cst))
    }

    /** 正例 11：留痕表逐日累积，记录条数与记入天数一致。 */
    @Test
    fun `留痕表逐日累积`() {
        var state = StreakState.empty()
        state = StreakCounter.record(state, true, ms(2026, 12, 6), cst)
        state = StreakCounter.record(state, false, ms(2026, 12, 7), cst)
        state = StreakCounter.record(state, true, ms(2026, 12, 8), cst)
        assertEquals(3, state.days.size)
    }
}
