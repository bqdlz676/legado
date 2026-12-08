package io.legado.app.core.nightdim

import io.legado.app.core.nightdim.schedule.DimNotice
import io.legado.app.core.nightdim.schedule.DimSchedule
import io.legado.app.core.nightdim.schedule.DimScheduleParser
import io.legado.app.core.nightdim.schedule.DimWindowResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * schedule 子包验收：解析成功、解析非法 null、跨零点窗口内/外、描述格式。
 */
class DimWindowResolverTest {

    private val crossNight = DimSchedule(22 * 60 + 30, 6 * 60 + 30, 40)
    private val sameDay = DimSchedule(8 * 60, 12 * 60 + 30, 60)

    @Test
    fun `解析跨零点串成功并换算分钟与亮度`() {
        val parsed = DimScheduleParser.parse("22:30-06:30@40")
        assertNotNull(parsed)
        assertEquals(1350, parsed!!.startMinuteOfDay)
        assertEquals(390, parsed.endMinuteOfDay)
        assertEquals(40, parsed.level)
    }

    @Test
    fun `解析同日窗口串成功`() {
        val parsed = DimScheduleParser.parse("08:00-12:30@60")
        assertNotNull(parsed)
        assertEquals(480, parsed!!.startMinuteOfDay)
        assertEquals(750, parsed.endMinuteOfDay)
    }

    @Test
    fun `小时越界返回 null`() {
        assertNull(DimScheduleParser.parse("25:00-06:30@40"))
    }

    @Test
    fun `分钟越界返回 null`() {
        assertNull(DimScheduleParser.parse("22:61-06:30@40"))
    }

    @Test
    fun `亮度超出 0 到 100 返回 null`() {
        assertNull(DimScheduleParser.parse("22:30-06:30@120"))
    }

    @Test
    fun `缺少亮度分隔符返回 null`() {
        assertNull(DimScheduleParser.parse("22:30-06:30"))
    }

    @Test
    fun `缺少时段分隔符返回 null`() {
        assertNull(DimScheduleParser.parse("22:30@40"))
    }

    @Test
    fun `非数字内容返回 null`() {
        assertNull(DimScheduleParser.parse("aa:30-bb:30@40"))
    }

    @Test
    fun `跨零点窗口夜间段判定在内`() {
        assertTrue(DimWindowResolver.contains(crossNight, 23 * 60))
    }

    @Test
    fun `跨零点窗口凌晨段判定在内`() {
        assertTrue(DimWindowResolver.contains(crossNight, 3 * 60))
    }

    @Test
    fun `跨零点窗口白天段判定在外`() {
        assertFalse(DimWindowResolver.contains(crossNight, 12 * 60))
    }

    @Test
    fun `同日窗口时段内判定在内`() {
        assertTrue(DimWindowResolver.contains(sameDay, 9 * 60))
    }

    @Test
    fun `同日窗口时段外判定在外`() {
        assertFalse(DimWindowResolver.contains(sameDay, 13 * 60))
    }

    @Test
    fun `越界分钟数判定在外`() {
        assertFalse(DimWindowResolver.contains(sameDay, -1))
        assertFalse(DimWindowResolver.contains(sameDay, 1440))
    }

    @Test
    fun `跨零点描述输出补零时间与亮度百分比`() {
        assertEquals("22:30–06:30 亮度40%", DimNotice.describe(crossNight))
    }

    @Test
    fun `单位数分钟与小时补前导零`() {
        val schedule = DimSchedule(6 * 60 + 5, 7 * 60 + 8, 30)
        assertEquals("06:05–07:08 亮度30%", DimNotice.describe(schedule))
    }

    @Test
    fun `描述时负亮度夹紧到 0`() {
        val schedule = DimSchedule(0, 0, -10)
        assertEquals("00:00–00:00 亮度0%", DimNotice.describe(schedule))
    }
}
