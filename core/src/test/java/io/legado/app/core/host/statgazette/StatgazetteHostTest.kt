package io.legado.app.core.host.statgazette

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** statgazette 统计卷册纯 JVM 单测；纯函数入参，断言均为具体值。 */
class StatgazetteHostTest {

    private fun rec(day: Int, pages: Int) = GazetteRecord(dayIndex = day, pages = pages)

    private fun seededHost(records: List<GazetteRecord>): StatgazetteHost {
        val host = StatgazetteHost()
        host.accept(GazetteEvent.DataReady(records))
        return host
    }

    @Test
    fun `compile sums total active streak and average`() {
        val host = seededHost(listOf(rec(0, 10), rec(1, 20), rec(2, 30)))
        val result = host.accept(GazetteEvent.Compile)
        assertEquals(GazetteMark.Ok, result.mark)
        assertEquals(60, result.summary.totalPages)
        assertEquals(3, result.summary.activeDays)
        assertEquals(3, result.summary.longestStreak)
        assertEquals(20f, result.summary.dailyAvg, 1e-6f)
        assertEquals(GazetteStage.Ready, host.stage())
    }

    @Test
    fun `empty source summary is zero`() {
        val host = seededHost(emptyList())
        val result = host.accept(GazetteEvent.Compile)
        assertEquals(GazetteMark.EmptySource, result.mark)
        assertEquals(GazetteStage.Empty, host.stage())
        assertEquals(0, result.summary.totalPages)
        assertEquals(0f, result.summary.dailyAvg, 1e-6f)
    }

    @Test
    fun `three consecutive days streak is three`() {
        val summary = seededHost(listOf(rec(3, 5), rec(4, 5), rec(5, 5))).accept(GazetteEvent.Compile).summary
        assertEquals(3, summary.longestStreak)
    }

    @Test
    fun `broken streak takes longest segment`() {
        val host = seededHost(listOf(rec(0, 5), rec(1, 5), rec(3, 5), rec(4, 5), rec(5, 5)))
        assertEquals(3, host.accept(GazetteEvent.Compile).summary.longestStreak)
    }

    @Test
    fun `same day records merge pages`() {
        val summary = seededHost(listOf(rec(0, 5), rec(0, 7))).accept(GazetteEvent.Compile).summary
        assertEquals(12, summary.totalPages)
        assertEquals(1, summary.activeDays)
    }

    @Test
    fun `negative pages are skipped and degrade`() {
        val host = seededHost(listOf(rec(0, 10), rec(1, -3)))
        val result = host.accept(GazetteEvent.Compile)
        assertEquals(GazetteMark.Degraded, result.mark)
        assertEquals(GazetteStage.Degraded, host.stage())
        assertEquals(10, result.summary.totalPages)
        assertEquals(1, result.summary.activeDays)
    }

    @Test
    fun `daily average divides by active days`() {
        val summary = seededHost(listOf(rec(0, 4), rec(1, 6))).accept(GazetteEvent.Compile).summary
        assertEquals(10, summary.totalPages)
        assertEquals(5f, summary.dailyAvg, 1e-6f)
    }

    @Test
    fun `summary snapshot is immutable`() {
        val host = seededHost(listOf(rec(0, 10)))
        host.accept(GazetteEvent.Compile)
        val snap = host.summary()
        host.accept(GazetteEvent.DataReady(listOf(rec(1, 20), rec(2, 30))))
        host.accept(GazetteEvent.Compile)
        assertEquals(10, snap.totalPages)
        assertEquals(50, host.summary().totalPages)
    }

    @Test
    fun `reset clears summary`() {
        val host = seededHost(listOf(rec(0, 10)))
        host.accept(GazetteEvent.Compile)
        host.accept(GazetteEvent.Reset)
        assertEquals(0, host.summary().totalPages)
        assertEquals(GazetteStage.Empty, host.stage())
    }

    @Test
    fun `stats bucket counts`() {
        val host = seededHost(listOf(rec(0, 10), rec(1, 20), rec(2, 30)))
        host.accept(GazetteEvent.Compile)
        val s = host.stats().snapshot()
        assertEquals(3, s["records"])
        assertEquals(3, s["activeDays"])
        assertEquals(3, s["longestStreak"])
        assertEquals(60, s["totalPages"])
    }

    @Test
    fun `all invalid records fail`() {
        val host = seededHost(listOf(rec(0, -1), rec(1, -2)))
        val result = host.accept(GazetteEvent.Compile)
        assertEquals(GazetteMark.Invalid, result.mark)
        assertEquals(GazetteStage.Failed, host.stage())
        assertTrue(result.summary.totalPages == 0)
    }

    // 主路径：零页数为合法下限等号，不被剔除；计入总页但不计活跃日。
    @Test
    fun `zero pages valid but not active day`() {
        val summary = seededHost(listOf(rec(0, 0), rec(1, 10))).accept(GazetteEvent.Compile).summary
        assertEquals(10, summary.totalPages)
        assertEquals(1, summary.activeDays)
        assertEquals(1, summary.longestStreak)
    }

    // 边界：仅一个活跃日，连续段长度压在下限 1。
    @Test
    fun `single active day streak length one`() {
        val summary = seededHost(listOf(rec(0, 5))).accept(GazetteEvent.Compile).summary
        assertEquals(1, summary.activeDays)
        assertEquals(1, summary.longestStreak)
    }
}
