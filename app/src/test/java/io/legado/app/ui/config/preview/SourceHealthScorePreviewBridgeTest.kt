package io.legado.app.ui.config.preview

import io.legado.app.core.host.sourcehealth.HealthGrade
import io.legado.app.core.host.sourcehealth.HealthHostState
import io.legado.app.core.host.sourcehealth.HealthRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书源健康度评分桥单测：经 [SourceHealthScorePreviewBridge] 对 core `sourcehealth`
 * Host 做断言。断言对象为名次、分数、等级、非法条目计数与四态；分数按 core 口径手算得出，
 * 改坏行为即变红，不做子串放宽。
 */
class SourceHealthScorePreviewBridgeTest {

    private companion object {
        const val nowMs: Long = 1_700_000_000_000L
        const val HOUR: Long = 3_600_000L
    }

    private fun bridge() = SourceHealthScorePreviewBridge()

    @Test
    fun `initial snapshot is empty with zero stats`() {
        val view = bridge().snapshot()
        assertNull(view.state)
        assertTrue(view.ordered.isEmpty())
        assertEquals(0, view.invalid)
        assertEquals(0, view.stats.events)
        assertTrue(view.appNote.isNotEmpty())
    }

    @Test
    fun `records scored by success share and freshness penalty ranked descending`() {
        val bridge = bridge()
        val view = bridge.submit(
            records = listOf(
                HealthRecord("r1", 80, 20, nowMs - 2 * HOUR),
                HealthRecord("r2", 10, 40, nowMs - 12 * HOUR),
                HealthRecord("r3", 0, 0, 0L),
                HealthRecord("", 1, 1, 0L),
            ),
            nowMs = nowMs,
        )

        assertTrue(view.state is HealthHostState.Degraded)
        assertEquals(1, view.invalid)
        assertEquals(3, view.ordered.size)

        val first = view.ordered[0]
        assertEquals("r1", first.id)
        assertEquals(1, first.rank)
        assertEquals(56, first.score)
        assertEquals(HealthGrade.Fair, first.grade)
        assertEquals(80, first.successShare)
        assertEquals(24, first.penalty)

        assertEquals("r3", view.ordered[1].id)
        assertEquals(50, view.ordered[1].score)
        assertEquals("r2", view.ordered[2].id)
        assertEquals(HealthGrade.Broken, view.ordered[2].grade)
        // 桥确实被调：事件累计 ≥1。
        assertTrue(view.stats.events >= 1)
    }

    @Test
    fun `empty record list lands empty state`() {
        val bridge = bridge()
        val view = bridge.submit(emptyList(), nowMs)
        assertTrue(view.state is HealthHostState.Empty)
        assertTrue(view.ordered.isEmpty())
        assertEquals(0, view.invalid)
    }

    @Test
    fun `negative failure count is invalid and excluded from ranking`() {
        val bridge = bridge()
        val view = bridge.submit(
            records = listOf(
                HealthRecord("ok", 50, 10, nowMs),
                HealthRecord("bad", 5, -3, nowMs),
            ),
            nowMs = nowMs,
        )
        assertEquals(1, view.invalid)
        assertEquals(1, view.ordered.size)
        assertEquals("ok", view.ordered[0].id)
    }

    @Test
    fun `data missing lands failed and later submit rejected`() {
        val bridge = bridge()
        bridge.submit(listOf(HealthRecord("ok", 50, 10, nowMs)), nowMs)
        val missing = bridge.dataMissing("书源列表未就绪")

        assertTrue(missing.state is HealthHostState.Failed)
        assertEquals("书源列表未就绪", missing.reason)

        val afterSubmit = bridge.submit(listOf(HealthRecord("again", 1, 1, nowMs)), nowMs)
        assertTrue(afterSubmit.state is HealthHostState.Failed)
        // 桥确实被调：事件累计 ≥2，终端态驳回计入 rejected。
        assertTrue(afterSubmit.stats.events >= 2)
        assertTrue(afterSubmit.stats.rejected >= 1)
    }
}
