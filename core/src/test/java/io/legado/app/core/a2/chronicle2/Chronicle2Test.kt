package io.legado.app.core.a2.chronicle2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * chronicle2 对照实现纯 JVM 单测：纪年换算、同期归并、排序裁剪、画像分桶。
 *
 * 断言回源生产件口径：null 年份走未知态不抛；干支 60 年循环；年号纪年超段落返 null；
 * 已知年升序、未知年排末尾；裁剪不删未知年。
 */
class Chronicle2Test {

    private fun event(id: String, title: String, year: Long?, dynasty: String = "唐", note: String = "") =
        ChronicleEvent(id, title, year, dynasty, note)

    /** 正常：公元 4 年为甲子，干支换算落确定组合。 */
    @Test
    fun ganZhiKnownYear() {
        val ganZhi = EraConverter.ganZhi(4L)
        assertEquals("甲", ganZhi?.stem)
        assertEquals("子", ganZhi?.branch)
        assertEquals("甲子", ganZhi?.label)
    }

    /** 边界：年份缺失返 null，走未知态，不填 0 冒充。 */
    @Test
    fun ganZhiNullYearUnknown() {
        assertNull(EraConverter.ganZhi(null))
    }

    /** 正常：干支 60 年一循环，相隔 60 年组合相同。 */
    @Test
    fun ganZhiCycleSixty() {
        assertEquals(EraConverter.ganZhi(4L)?.label, EraConverter.ganZhi(64L)?.label)
    }

    /** 正常：年号首年折公元年 = 起始年。 */
    @Test
    fun reignTitleToGregorian() {
        val title = ReignTitle("贞观", 627L, 649L)
        assertEquals(627L, EraConverter.toGregorian(title, 1L))
    }

    /** 非法：纪年超年号段落范围返 null，不猜折算结果。 */
    @Test
    fun reignYearOutOfRangeNull() {
        val title = ReignTitle("贞观", 627L, 649L)
        assertNull(EraConverter.toGregorian(title, 30L))
    }

    /** 非法：纪年 <1 返 null。 */
    @Test
    fun reignYearInvalidNull() {
        val title = ReignTitle("贞观", 627L, 649L)
        assertNull(EraConverter.toGregorian(title, 0L))
    }

    /** 正常：同年事件归并到同一组。 */
    @Test
    fun mergeByYearGroupsSameYear() {
        val events = listOf(
            event("a", "事件甲", 627L),
            event("b", "事件乙", 627L),
            event("c", "事件丙", 628L),
        )
        val grouped = ChronicleBook.mergeByYear(events)
        assertEquals(2, grouped[627L]?.size)
        assertEquals(1, grouped[628L]?.size)
    }

    /** 正常：已知年按年升序排列。 */
    @Test
    fun sortKnownYearAscending() {
        val events = listOf(event("c", "丙", 628L), event("a", "甲", 626L), event("b", "乙", 627L))
        val sorted = ChronicleBook.sort(events)
        assertEquals(listOf(626L, 627L, 628L), sorted.map { it.year })
    }

    /** 边界：未知年事件统一排末尾，不与已知年比大小。 */
    @Test
    fun sortUnknownYearAtTail() {
        val events = listOf(event("u", "待考", null), event("a", "甲", 626L))
        val sorted = ChronicleBook.sort(events)
        assertEquals(626L, sorted.first().year)
        assertNull(sorted.last().year)
    }

    /** 裁剪：早于起始年的事件被剔除。 */
    @Test
    fun clipSpanFromBoundary() {
        val events = listOf(event("a", "甲", 620L), event("b", "乙", 627L))
        val clipped = ChronicleBook.clipSpan(events, 625L, null)
        assertEquals(1, clipped.size)
        assertEquals("乙", clipped.first().title)
    }

    /** 裁剪：晚于截止年的事件被剔除。 */
    @Test
    fun clipSpanToBoundary() {
        val events = listOf(event("a", "甲", 640L), event("b", "乙", 655L))
        val clipped = ChronicleBook.clipSpan(events, null, 650L)
        assertEquals(1, clipped.size)
        assertEquals("甲", clipped.first().title)
    }

    /** 边界：两边界都为 null 时不裁剪，全量保留。 */
    @Test
    fun clipNullBoundaryKeepsAll() {
        val events = listOf(event("a", "甲", 620L), event("b", "乙", 655L))
        assertEquals(2, ChronicleBook.clipSpan(events, null, null).size)
    }

    /** 画像：未知年计数与朝代分布可快照对账。 */
    @Test
    fun statsUnknownYearAndDynastyDistribution() {
        val events = listOf(
            event("a", "甲", 627L, "唐"),
            event("b", "乙", null, "唐"),
            event("c", "丙", 960L, "宋"),
        )
        val recorder = ChronicleStats.Recorder()
        recorder.recordEvents(events)
        val snap = recorder.snapshot()
        assertEquals(3, snap.total)
        assertEquals(2, snap.knownYear)
        assertEquals(1, snap.unknownYear)
        assertEquals(2, snap.dynastyCount["唐"])
        assertEquals(1, snap.dynastyCount["宋"])
    }

    /** 边界：空记录器快照归零，朝代分布为空表。 */
    @Test
    fun statsEmptyBaseline() {
        val snap = ChronicleStats.Recorder().snapshot()
        assertEquals(ChronicleStats.Snapshot.Empty, snap)
        assertTrue(snap.dynastyCount.isEmpty())
    }

    /** 边界：未知年事件在任何跨度裁剪下都保留，不被边界误删。 */
    @Test
    fun unknownYearNotCompared() {
        val events = listOf(event("u", "待考", null))
        val clipped = ChronicleBook.clipSpan(events, 700L, 800L)
        assertEquals(1, clipped.size)
    }
}
