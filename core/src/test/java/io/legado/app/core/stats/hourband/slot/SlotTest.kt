package io.legado.app.core.stats.hourband.slot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * slot 子包单测：格越界与钳制、毫秒换算与偏移钳制、负毫秒、跨零点拆段、标签补零。
 * 纯 JVM；只写不跑，编译留待云端 CI。
 */
class SlotTest {

    // —— 格越界：非法返 null，合法入格 ——

    @Test
    fun `合法小时入格越界返 null`() {
        requireNotNull(HourSlot.of(0)) { "合法小时应入格" }
        requireNotNull(HourSlot.of(23)) { "合法小时应入格" }
        assertNull(HourSlot.of(-1))
        assertNull(HourSlot.of(24))
        assertNull(HourSlot.of(25))
    }

    @Test
    fun `钳制越界到最近端点`() {
        assertEquals(0, HourSlot.clamp(-5).hour)
        assertEquals(23, HourSlot.clamp(30).hour)
        assertEquals(9, HourSlot.clamp(9).hour)
    }

    // —— 毫秒换算与偏移钳制 ——

    @Test
    fun `UTC 毫秒加东八区偏移落对小时与日键`() {
        // 1970-01-01 00:00:00 UTC；+8h 本地 08:00
        val local = HourOfMs.at(0L, 8 * 3600)
        assertEquals(8, local.hour)
        assertEquals(1970, local.day.year)
        assertEquals(1, local.day.month)
        assertEquals(1, local.day.day)
        // 偏移 0 按 UTC 零点
        assertEquals(0, HourOfMs.at(0L, 0).hour)
    }

    @Test
    fun `非法偏移钳 0 按 UTC 日界回算`() {
        // 2026-12-06 16:00:00 UTC；合法 +8h 进 12-07 00:00，非法偏移钳 0 仍为 12-06 16:00
        val utcMs = 1_796_572_800_000L
        val badPositive = HourOfMs.at(utcMs, 999_999)
        val badNegative = HourOfMs.at(utcMs, -999_999)
        assertEquals(16, badPositive.hour)
        assertEquals(2026, badPositive.day.year)
        assertEquals(12, badPositive.day.month)
        assertEquals(6, badPositive.day.day)
        assertEquals(16, badNegative.hour)
    }

    @Test
    fun `负毫秒早年份可回算`() {
        // 1969-12-31 12:00:00 UTC
        val local = HourOfMs.at(-43_200_000L, 0)
        assertEquals(12, local.hour)
        assertEquals(1969, local.day.year)
        assertEquals(12, local.day.month)
        assertEquals(31, local.day.day)
    }

    // —— 区间包含 / 拆段 / 长度 ——

    @Test
    fun `普通区间包含两端与中间小时`() {
        val range = requireNotNull(SlotRange.of(9, 11)) { "合法区间应开出" }
        assertTrue(range.contains(9))
        assertTrue(range.contains(10))
        assertTrue(range.contains(11))
        assertFalse(range.contains(8))
        assertFalse(range.contains(12))
    }

    @Test
    fun `跨零点拆两段并包含首尾夜段`() {
        val range = requireNotNull(SlotRange.of(22, 2)) { "合法区间应开出" }
        assertEquals(true, range.wrapsMidnight)
        assertTrue(range.contains(22))
        assertTrue(range.contains(23))
        assertTrue(range.contains(0))
        assertTrue(range.contains(1))
        assertTrue(range.contains(2))
        assertFalse(range.contains(21))
        assertFalse(range.contains(3))
        assertEquals(listOf(22..23, 0..2), range.parts())
    }

    @Test
    fun `区间长度普通段与跨零段`() {
        assertEquals(3, requireNotNull(SlotRange.of(9, 11)) { "合法区间应开出" }.size())
        assertEquals(5, requireNotNull(SlotRange.of(22, 2)) { "合法区间应开出" }.size())
        assertEquals(1, requireNotNull(SlotRange.of(13, 13)) { "合法区间应开出" }.size())
    }

    @Test
    fun `非法小时区间工厂返 null`() {
        assertNull(SlotRange.of(24, 3))
        assertNull(SlotRange.of(-1, 5))
    }

    // —— 标签补零与区间串 ——

    @Test
    fun `整点标签两位补零`() {
        assertEquals("09:00", SlotLabel.hour(9))
        assertEquals("23:00", SlotLabel.hour(23))
        assertEquals("00:00", SlotLabel.hour(0))
    }

    @Test
    fun `区间标签不补零用 en dash`() {
        assertEquals("9:00–10:00", SlotLabel.range(9, 10))
    }

    @Test
    fun `非法小时标签返 null`() {
        assertNull(SlotLabel.hour(24))
        assertNull(SlotLabel.range(-1, 3))
    }
}
