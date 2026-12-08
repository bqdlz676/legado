package io.legado.app.core.stats.heat.day

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * day 子包单测：闰年与月天数、星期已知日、区间边界与迭代序、毫秒换算与时区钳制、跨年推进。
 * 纯 JVM；只写不跑，编译留待云端 CI。
 */
class DayTest {

    private fun day(y: Int, m: Int, d: Int) = DayKey(y, m, d)

    // —— 闰年与月天数 ——

    @Test
    fun `2000 是闰年（400 整除例外）`() {
        assertTrue(DayKey.isLeapYear(2000))
        assertEquals(29, DayKey.daysInMonth(2000, 2))
    }

    @Test
    fun `1900 不是闰年（整百年不被 400 整除）`() {
        assertFalse(DayKey.isLeapYear(1900))
        assertEquals(28, DayKey.daysInMonth(1900, 2))
    }

    @Test
    fun `2024 闰年 2023 平年`() {
        assertTrue(DayKey.isLeapYear(2024))
        assertFalse(DayKey.isLeapYear(2023))
        assertEquals(28, DayKey.daysInMonth(2023, 2))
    }

    // —— 序列化与反解 ——

    @Test
    fun `序列化八位串与反解往返一致`() {
        val key = day(2026, 12, 7)
        assertEquals("20261207", key.serialize())
        assertEquals(key, DayKey.parseOrNull("20261207"))
    }

    @Test
    fun `非法日期串反解返回 null`() {
        assertNull(DayKey.parseOrNull("20261307"))
        assertNull(DayKey.parseOrNull("20260230"))
        assertNull(DayKey.parseOrNull("abcdefgh"))
    }

    // —— 星期换算（0=周日 … 6=周六）——

    @Test
    fun `已知日星期核对`() {
        assertEquals(1, DayOfWeek.dayOfWeek(day(2026, 12, 7)))  // 周一
        assertEquals(6, DayOfWeek.dayOfWeek(day(2000, 1, 1)))   // 周六
        assertEquals(4, DayOfWeek.dayOfWeek(day(1970, 1, 1)))   // 周四
        assertEquals(4, DayOfWeek.dayOfWeek(day(2024, 2, 29)))  // 周四
    }

    // —— 区间包含 / 天数 / 迭代序 ——

    @Test
    fun `区间边界与中间日包含判定`() {
        val range = assertNotNull(DayRange.of(day(2026, 12, 1), day(2026, 12, 7)))
        assertTrue(range.contains(day(2026, 12, 1)))
        assertTrue(range.contains(day(2026, 12, 4)))
        assertTrue(range.contains(day(2026, 12, 7)))
        assertFalse(range.contains(day(2026, 11, 30)))
        assertFalse(range.contains(day(2026, 12, 8)))
    }

    @Test
    fun `区间天数含两端且迭代序升序`() {
        val range = assertNotNull(DayRange.of(day(2026, 12, 5), day(2026, 12, 7)))
        assertEquals(3, range.size())
        assertEquals(
            listOf(day(2026, 12, 5), day(2026, 12, 6), day(2026, 12, 7)),
            range.days()
        )
    }

    @Test
    fun `反转区间工厂返回 null`() {
        assertNull(DayRange.of(day(2026, 12, 7), day(2026, 12, 1)))
    }

    // —— 毫秒换算与时区钳制 ——

    @Test
    fun `UTC 毫秒加东八区偏移落在当日`() {
        // 2026-12-07 00:00:00 +08:00 的 UTC 毫秒
        val ms = 1_796_572_800_000L
        assertEquals(day(2026, 12, 7), DayFromMs.dayOf(ms, 8 * 3600))
    }

    @Test
    fun `非法偏移钳 0 按 UTC 日界回算`() {
        // 2026-12-06 16:00:00 UTC：合法 +8h 进 12-07，非法偏移钳 0 仍为 12-06
        val utcMs = 1_796_572_800_000L
        assertEquals(day(2026, 12, 7), DayFromMs.dayOf(utcMs, 8 * 3600))
        assertEquals(day(2026, 12, 6), DayFromMs.dayOf(utcMs, 999_999))
        assertEquals(day(2026, 12, 6), DayFromMs.dayOf(utcMs, -999_999))
    }

    @Test
    fun `负毫秒早年份可回算`() {
        // 1969-12-31 12:00:00 UTC
        assertEquals(day(1969, 12, 31), DayFromMs.dayOf(-43_200_000L, 0))
    }

    // —— 跨年推进 ——

    @Test
    fun `月末加一天跨入新年`() {
        assertEquals(day(2027, 1, 1), day(2026, 12, 31).plusDays(1))
        assertEquals(day(2024, 3, 1), day(2024, 2, 29).plusDays(1))
    }
}
