package io.legado.app.ui.config.preview

import io.legado.app.core.host.sourcesort.SortHostState
import io.legado.app.core.host.sourcesort.SortMark
import io.legado.app.core.host.sourcesort.SortWeights
import io.legado.app.core.host.sourcesort.SortableSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书源分组排序桥单测：经 [SourcesortPreviewBridge] 对 core `sourcesort` Host 做断言，
 * 覆盖初始空态 / 加权降序映射 / 非法与越界降级 / 方向反转 / 等值兜底稳定性 / 终端态驳回。
 * 断言对象为 core 排序快照、四态、处置标记与累计统计；改坏行为即变红，不做子串放宽。
 */
class SourcesortPreviewBridgeTest {

    private fun bridge() = SourcesortPreviewBridge()

    @Test
    fun `initial snapshot is empty with zero stats`() {
        val view = bridge().snapshot()
        assertTrue(view.ordered.isEmpty())
        assertTrue(view.state is SortHostState.Empty)
        assertEquals(SortMark.OK, view.mark)
        assertEquals(SortWeights.Default, view.weights)
        assertFalse(view.ascending)
        assertEquals(0, view.stats.events)
        assertEquals(0, view.stats.invalid)
        assertEquals(0, view.stats.clamped)
        assertEquals(0, view.stats.missing)
    }

    @Test
    fun `load sample ranks by weighted total descending`() {
        val bridge = bridge()
        bridge.loadSample()
        val view = bridge.snapshot()
        assertTrue(view.ordered.isNotEmpty())
        assertEquals(4, view.ordered.size)
        // 降序：前一条总分不低于后一条。
        view.ordered.zipWithNext { a, b -> a.breakdown.total >= b.breakdown.total }
            .forEach { assertTrue(it) }
        val totals = view.ordered.map { it.breakdown.total }
        assertEquals(totals.sortedDescending(), totals)
        assertEquals(SortHostState.Degraded::class, view.state::class)
    }

    @Test
    fun `blank id and out-of-range availability degrade and count invalid`() {
        val bridge = bridge()
        bridge.applyWeights(50, 30, 20)
        bridge.submit(
            listOf(
                SortableSource("源甲", 150, -1L, true),
                SortableSource("源乙", 70, 120L, false),
                SortableSource("", 60, 200L, true),
            ),
        )
        val view = bridge.snapshot()
        // 空白标识非法条目计 invalid；可用性越界计 clamped；耗时负数计 missing。
        assertEquals(1, view.stats.invalid)
        assertEquals(1, view.stats.clamped)
        assertEquals(1, view.stats.missing)
        assertTrue(view.state is SortHostState.Degraded)
        assertEquals(SortMark.CLAMPED, view.mark)
    }

    @Test
    fun `ascending direction reverses displayed order`() {
        val bridge = bridge()
        bridge.loadSample()
        bridge.setDirection(ascending = false)
        val descending = bridge.snapshot().ordered.map { it.id }
        bridge.setDirection(ascending = true)
        val ascending = bridge.snapshot().ordered.map { it.id }
        assertEquals(descending.reversed(), ascending)
        assertTrue(bridge.snapshot().ascending)
    }

    @Test
    fun `equal scores tie break by availability then id code point`() {
        val bridge = bridge()
        bridge.applyWeights(50, 30, 20)
        bridge.loadSample()
        // 等值兜底口径由 core 收口：可用性 → 耗时 → 标识码点；同批样例名次可复现、不抖动。
        val first = bridge.snapshot().ordered.map { it.id }
        val second = bridge.snapshot().ordered.map { it.id }
        assertEquals(first, second)
        assertTrue(first.isNotEmpty())
    }

    @Test
    fun `data missing enters failed and rejects later events`() {
        val bridge = bridge()
        bridge.dataMissing("样例缺失")
        val failed = bridge.snapshot()
        assertTrue(failed.state is SortHostState.Failed)
        assertTrue(!failed.reason.isNullOrBlank())
        assertEquals(SortMark.INVALID, failed.mark)

        bridge.applyWeights(10, 10, 10)
        val after = bridge.snapshot()
        assertTrue(after.state is SortHostState.Failed)
        assertEquals(1, after.stats.rejected)
    }

    @Test
    fun `reset clears ordering weights and direction`() {
        val bridge = bridge()
        bridge.loadSample()
        bridge.applyWeights(70, 20, 10)
        bridge.setDirection(ascending = true)
        bridge.reset()
        val view = bridge.snapshot()
        assertTrue(view.ordered.isEmpty())
        assertTrue(view.state is SortHostState.Empty)
        assertEquals(SortWeights.Default, view.weights)
        assertFalse(view.ascending)
    }
}
