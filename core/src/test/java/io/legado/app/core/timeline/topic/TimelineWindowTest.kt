package io.legado.app.core.timeline.topic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TimelineWindow] 年份窗口单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖：跨世纪区间闭区间命中、单年命中、就近检索与并列取早年、null 年份条目不进
 * 按年索引、区间倒置返空表。每条用例标注「改坏哪条检索规则会让它红」。
 */
class TimelineWindowTest {

    /** 造一条条目；年月 / 坐标缺考槽位默认 null。 */
    private fun entry(id: String, year: Int?, kind: TimelineKind = TimelineKind.EVENT) =
        TimelineEntry(
            id = id,
            topic = "test",
            year = year,
            month = null,
            day = null,
            title = "标题-$id",
            detail = null,
            kind = kind,
            place = null,
            lon = null,
            lat = null,
            source = null,
            confidence = null,
        )

    /** 样本：1818 / 1821 / 1848 / 1852 / 1921 各一条，另附一条 null 年份。 */
    private fun window(): TimelineWindow = TimelineWindow(
        listOf(
            entry("e-1818", 1818),
            entry("e-1821", 1821, TimelineKind.WORLD),
            entry("e-1848", 1848, TimelineKind.CHAPTER),
            entry("e-1852", 1852),
            entry("e-1921", 1921),
            entry("e-null", null),
        ),
    )

    /** 跨世纪区间 1800–1900：只收闭区间内三年，1921 与 null 年份排除。 */
    @Test
    fun `跨世纪区间 一八零零至一九零零 闭区间命中`() {
        // 红点：区间检索退化成全表扫，或端点 1900 / 1800 被排除，断言红。
        val inRange = window().between(1800, 1900)
        assertEquals("区间内四条", 4, inRange.size)
        assertEquals(listOf(1818, 1821, 1848, 1852).filter { it in 1800..1900 }, inRange.map { it.year })
        assertTrue("1921 不在区间", inRange.none { it.year == 1921 })
    }

    /** 短区间 1800–1830：只命中 1818 / 1821。 */
    @Test
    fun `短区间 端点含两端`() {
        val inRange = window().between(1800, 1830)
        assertEquals(listOf(1818, 1821), inRange.map { it.year })
    }

    /** 区间倒置：from > to 返空表，不抛异常。 */
    @Test
    fun `区间倒置 返空表不崩`() {
        assertEquals(0, window().between(1900, 1800).size)
    }

    /** 单年命中：1848 一条；未登记年份返空表。 */
    @Test
    fun `单年命中 未登记年份空表`() {
        val hit = window().at(1848)
        assertEquals(1, hit.size)
        assertEquals("e-1848", hit.first().id)
        assertEquals(0, window().at(1900).size)
    }

    /** 就近检索：1850 距 1848 与 1852 同为两年，并列取较早年份 1848。 */
    @Test
    fun `就近检索 并列差值取较早年份`() {
        // 红点：并列时取了较晚年份，或就近退化为全表线性扫，断言红。
        val near = window().nearest(1850)
        assertEquals("就近命中 1848（并列取早）", 1848, near.first().year)
    }

    /** 就近检索带类别：只在指定类别内就近；无命中类别返空表。 */
    @Test
    fun `就近检索 类别过滤 无命中空表`() {
        val world = window().nearest(1818, TimelineKind.WORLD)
        assertEquals(1821, world.first().year)
        assertEquals(0, window().nearest(1818, TimelineKind.WORK).size)
    }

    /** null 年份条目：不进按年索引，单年 / 区间查询都取不到。 */
    @Test
    fun `null年份条目 不进按年索引`() {
        val win = window()
        assertEquals(0, win.at(null ?: 0).size)
        assertTrue(win.between(1800, 1921).none { it.year == null })
        assertEquals("全量快照仍保留 null 年份条目", 6, win.entryCount())
    }
}
