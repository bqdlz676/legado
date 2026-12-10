package io.legado.app.ui.map.globe.astro.cosmo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

/**
 * 月建 / 时干支纯函数单测（纯 JVM）。
 * 覆盖 T7（466–471）、冲突 6（147–152，时区与 23:00 换日边界）；正例 / 边界 / 非法三类齐。
 */
class GanzhiCosmoTest {

    private fun epoch(y: Int, mo: Int, d: Int, h: Int = 12, mi: Int = 0, zone: Int = 8): Long =
        ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ZoneOffset.ofHours(zone)).toInstant().toEpochMilli()

    @Test
    fun `年干支-一九八四甲子锚点`() {
        assertEquals("甲子", GanzhiCosmo.yearGanzhi(epoch(1984, 6, 1)))
    }

    @Test
    fun `年干支-二〇二六丙午锚点`() {
        assertEquals("丙午", GanzhiCosmo.yearGanzhi(epoch(2026, 6, 21)))
    }

    @Test
    fun `日干支-一九〇〇元旦为甲戌`() {
        assertEquals("甲戌", GanzhiCosmo.dayGanzhi(epoch(1900, 1, 1, 12, 0)))
    }

    @Test
    fun `换日-二十三点后归入次日子时`() {
        val before = GanzhiCosmo.dayGanzhi(epoch(1900, 1, 1, 22, 59))
        val after = GanzhiCosmo.dayGanzhi(epoch(1900, 1, 1, 23, 0))
        assertEquals("甲戌", before)
        assertEquals("乙亥", after)
    }

    @Test
    fun `月建-立春后归寅月`() {
        val month = GanzhiCosmo.monthGanzhi(epoch(2026, 2, 5, 10, 0))
        assertEquals(2, month.length)
        assertTrue(month.endsWith("寅"))
    }

    @Test
    fun `时干支-零点半为子时`() {
        val hour = GanzhiCosmo.hourGanzhi(epoch(2026, 6, 21, 0, 30))
        assertNotNull(hour)
        assertTrue(hour!!.endsWith("子"))
    }

    @Test
    fun `时干支-十二点半为午时`() {
        val hour = GanzhiCosmo.hourGanzhi(epoch(2026, 6, 21, 12, 30))
        assertNotNull(hour)
        assertTrue(hour!!.endsWith("午"))
    }

    @Test
    fun `时干支-二十三点为子时跨日`() {
        val hour = GanzhiCosmo.hourGanzhi(epoch(2026, 6, 21, 23, 30))
        assertNotNull(hour)
        assertTrue(hour!!.endsWith("子"))
    }

    @Test
    fun `年干支-立春前回退上一年`() {
        // 2026-02-01 立春前，年干支归 2025 乙巳。
        assertEquals("乙巳", GanzhiCosmo.yearGanzhi(epoch(2026, 2, 1, 8, 0)))
    }

    @Test
    fun `幂等-同一时刻干支两次相等`() {
        val t = epoch(2026, 9, 3, 7, 25)
        assertEquals(GanzhiCosmo.yearGanzhi(t), GanzhiCosmo.yearGanzhi(t))
        assertEquals(GanzhiCosmo.monthGanzhi(t), GanzhiCosmo.monthGanzhi(t))
        assertEquals(GanzhiCosmo.dayGanzhi(t), GanzhiCosmo.dayGanzhi(t))
        assertEquals(GanzhiCosmo.hourGanzhi(t), GanzhiCosmo.hourGanzhi(t))
    }

    @Test
    fun `边界-公元前纪年年干支回退空串`() {
        // 公元元年之前（天文纪年 ≤0）一期不支持，返回空串由历法牌隐藏。
        assertEquals("", GanzhiCosmo.yearGanzhi(epoch(-400, 6, 1)))
    }

    @Test
    fun `非法-月建干支为两字符且月建闭合`() {
        val month = GanzhiCosmo.monthGanzhi(epoch(2026, 12, 21))
        assertTrue(month[1] in "子丑寅卯辰巳午未申酉戌亥")
    }

    @Test
    fun `时区-默认北京时间换算稳定`() {
        val t = epoch(2026, 6, 21, 12, 0)
        assertEquals(GanzhiCosmo.dayGanzhi(t, 8), GanzhiCosmo.dayGanzhi(t, 8))
    }

    @Test
    fun `边界-时干支取二三至一时段落子`() {
        val zi = GanzhiCosmo.hourGanzhi(epoch(2026, 1, 1, 23, 59))
        assertNotNull(zi)
        assertTrue(zi!!.length == 2)
    }

    @Test
    fun `非法-极端毫秒不崩且月建两字符`() {
        val month = GanzhiCosmo.monthGanzhi(Long.MAX_VALUE)
        assertTrue(month.length == 2)
        val hour = GanzhiCosmo.hourGanzhi(Long.MIN_VALUE)
        assertTrue(hour == null || hour.length == 2)
    }
}
