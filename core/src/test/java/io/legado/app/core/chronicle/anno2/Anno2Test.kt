package io.legado.app.core.chronicle.anno2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 纪年 / 干支 / 区间统计内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：起止归一与 swapped 标记、天文纪年负年份、公元 4 年甲子锚点、
 * 六十甲子循环、year 0 与极端值返空串、invalid 区间不入均值。每条用例标注「改坏哪条规则会让它红」。
 */
class Anno2Test {

    @Test
    fun `正序起止归一不交换`() {
        // 红点：下界上界倒置、swapped 误标，相等断言会红。
        val span = AnnoSpan.of(-403, -221)
        assertEquals(-403, span.start)
        assertEquals(-221, span.end)
        assertFalse(span.swapped)
        assertFalse(span.invalid)
        assertEquals(182, span.length)
    }

    @Test
    fun `起大于止自动交换并标 swapped`() {
        // 红点：未交换或 swapped 漏标，下界 / 标记断言会红。
        val span = AnnoSpan.of(221, -403)
        assertEquals(-403, span.start)
        assertEquals(221, span.end)
        assertTrue(span.swapped)
        assertEquals(624, span.length)
    }

    @Test
    fun `起止相等跨度为零且不交换`() {
        // 红点：相等入参被误标 swapped，或跨度算成负值。
        val span = AnnoSpan.of(1086, 1086)
        assertEquals(1086, span.start)
        assertEquals(1086, span.end)
        assertFalse(span.swapped)
        assertEquals(0, span.length)
    }

    @Test
    fun `公元前负年份按天文纪年保留负值`() {
        // 红点：天文纪年被换成「公元前 N 年 +1」口径，负界断言会红；year 0 在天文口径合法。
        val span = AnnoSpan.of(-1, 0)
        assertEquals(-1, span.start)
        assertEquals(0, span.end)
        assertFalse(span.invalid)
        assertEquals(1, span.length)
    }

    @Test
    fun `越界年份判 invalid 长度归零`() {
        // 红点：极端值被放行参与跨度，invalid 或长度断言会红。
        val span = AnnoSpan.of(100_001, 200)
        assertTrue(span.invalid)
        assertEquals(0, span.length)
    }

    @Test
    fun `干支锚点公元四年为甲子`() {
        // 红点：锚点错位（如按 year 0 起算），甲子断言会红。
        assertEquals("甲子", YearGanzhi.label(4))
        assertEquals("甲子", YearGanzhi.label(1984))
    }

    @Test
    fun `干支二零二四年为甲辰`() {
        // 红点：天干 / 地支取模错位，干支两字任一不符即红。
        assertEquals("甲辰", YearGanzhi.label(2024))
    }

    @Test
    fun `干支负年份同算法回推`() {
        // 红点：负年差未做 Euclidean 归一，负年份干支会落到错序位。
        assertEquals("癸亥", YearGanzhi.label(3))
        assertEquals("己未", YearGanzhi.label(-1))
    }

    @Test
    fun `干支公元零年返空串`() {
        // 红点：year 0 被折位成某一甲子，空串断言会红。
        assertEquals("", YearGanzhi.label(0))
    }

    @Test
    fun `干支极端值返空串不抛`() {
        // 红点：越界值参与取模或抛异常，空串断言 / 用例本身会红。
        assertEquals("", YearGanzhi.label(100_001))
        assertEquals("", YearGanzhi.label(-100_001))
    }

    @Test
    fun `六十年循环往返一致`() {
        // 红点：周期不是 60，或循环表序位漂移，相隔 60 年断言会红。
        assertEquals(YearGanzhi.label(4), YearGanzhi.label(64))
        assertEquals(YearGanzhi.label(2024), YearGanzhi.label(2084))
    }

    @Test
    fun `统计快照计数与平均跨度`() {
        // 红点：invalid 被摊进分母、swapped 漏记，均值或计数断言会红。
        val recorder = AnnoStatsRecorder()
        recorder.record(AnnoSpan.of(10, 20))
        recorder.record(AnnoSpan.of(30, 10))
        recorder.record(AnnoSpan.of(999_999, 1))
        val stats = recorder.snapshot()
        assertEquals(2, stats.spanCount)
        assertEquals(1, stats.swappedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(15.0, stats.avgSpan, 1e-9)
    }

    @Test
    fun `纪年统计空基线归零`() {
        // 红点：Empty 任一项非零，下游拆字段会拿到脏基线。
        assertEquals(0, AnnoStats.Empty.spanCount)
        assertEquals(0, AnnoStats.Empty.swappedCount)
        assertEquals(0, AnnoStats.Empty.invalidCount)
        assertEquals(0.0, AnnoStats.Empty.avgSpan, 1e-9)
    }
}
