package io.legado.app.core.heatcal

import io.legado.app.core.heatcal.day.DayIndex
import io.legado.app.core.heatcal.day.DayKey
import io.legado.app.core.heatcal.day.DayOfWeek
import io.legado.app.core.heatcal.day.DayRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 日序链路验收：取整、周四锚点、星期循环、键格式、lastNDays 升序与 0。
 * 只用 JUnit 基础断言，不引入时间 API；锚点 1970-01-01 = day 0 = 周四。
 */
class DayIndexTest {

    // 一天毫秒数，测试中与实现保持一致，便于换算边界时刻。
    private val dayMs: Long = 86_400_000L

    @Test
    fun `epoch start maps to day zero`() {
        assertEquals(0L, DayIndex.of(0L))
    }

    @Test
    fun `same day ms stays same day and next boundary rolls over`() {
        assertEquals(0L, DayIndex.of(dayMs - 1))
        assertEquals(1L, DayIndex.of(dayMs))
    }

    @Test
    fun `negative timestamp floors not toward zero`() {
        // -1ms 属于前一天，不能被截断成第 0 天；整天边界与跨边界分别核验。
        assertEquals(-1L, DayIndex.of(-1L))
        assertEquals(-1L, DayIndex.of(-dayMs))
        assertEquals(-2L, DayIndex.of(-dayMs - 1))
    }

    @Test
    fun `anchor day zero is thursday`() {
        assertEquals(4, DayOfWeek.of(0L))
    }

    @Test
    fun `weekday advances by seven day cycle`() {
        assertEquals(5, DayOfWeek.of(1L)) // 周五
        assertEquals(7, DayOfWeek.of(3L)) // 周日
        assertEquals(1, DayOfWeek.of(4L)) // 周一
        assertEquals(3, DayOfWeek.of(6L)) // 周三
    }

    @Test
    fun `negative day weekday wraps correctly`() {
        assertEquals(3, DayOfWeek.of(-1L)) // 1969-12-31 周三
    }

    @Test
    fun `day key format`() {
        assertEquals("D+12345", DayKey.of(12345L))
        assertEquals("D+0", DayKey.of(0L))
    }

    @Test
    fun `lastNDays ascending and includes today`() {
        val days = DayRange.lastNDays(0L, 5)
        assertEquals(5, days.size)
        assertEquals(listOf(-4L, -3L, -2L, -1L, 0L), days)
    }

    @Test
    fun `lastNDays n nonpositive returns empty`() {
        assertTrue(DayRange.lastNDays(0L, 0).isEmpty())
        assertTrue(DayRange.lastNDays(0L, -3).isEmpty())
    }
}
