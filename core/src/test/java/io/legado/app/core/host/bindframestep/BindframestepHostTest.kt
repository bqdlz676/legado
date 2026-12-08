package io.legado.app.core.host.bindframestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 分阶包测试：覆盖五阶落位、四档边界归属（边界归高阶）、脏值与越界、幂等、批量统计。
class BindframestepHostTest {

    private val host = BindframestepHost()

    @Test
    fun `小径落选叶阶`() {
        val model = host.classify(5.0)
        assertEquals(STAGE_PICK, model.stage)
    }

    @Test
    fun `边界八归晒压高阶`() {
        val model = host.classify(BOUND_1)
        assertEquals(STAGE_PRESS, model.stage)
    }

    @Test
    fun `中径落晒压阶`() {
        val model = host.classify(15.0)
        assertEquals(STAGE_PRESS, model.stage)
    }

    @Test
    fun `边界十六归剪形高阶`() {
        val model = host.classify(BOUND_2)
        assertEquals(STAGE_CUT, model.stage)
    }

    @Test
    fun `中径落剪形阶`() {
        val model = host.classify(23.0)
        assertEquals(STAGE_CUT, model.stage)
    }

    @Test
    fun `边界二十四归包边高阶`() {
        val model = host.classify(BOUND_3)
        assertEquals(STAGE_EDGE, model.stage)
    }

    @Test
    fun `中径落包边阶`() {
        val model = host.classify(31.0)
        assertEquals(STAGE_EDGE, model.stage)
    }

    @Test
    fun `边界三十二归装柄高阶`() {
        val model = host.classify(BOUND_4)
        assertEquals(STAGE_HANDLE, model.stage)
    }

    @Test
    fun `大径落装柄阶`() {
        val model = host.classify(40.0)
        assertEquals(STAGE_HANDLE, model.stage)
    }

    @Test
    fun `NaN 落未定阶`() {
        val model = host.classify(Double.NaN)
        assertEquals(STAGE_UNKNOWN, model.stage)
        assertEquals(STEP_ERR_NUMERIC, model.code)
    }

    @Test
    fun `负径落未定阶`() {
        val model = host.classify(-1.0)
        assertEquals(STAGE_UNKNOWN, model.stage)
        assertEquals(STEP_ERR_RANGE, model.code)
    }

    @Test
    fun `超上限径落未定阶`() {
        val model = host.classify(61.0)
        assertEquals(STAGE_UNKNOWN, model.stage)
        assertEquals(STEP_ERR_RANGE, model.code)
    }

    @Test
    fun `一厘米仍落选叶阶`() {
        val model = host.classify(1.0)
        assertEquals(STAGE_PICK, model.stage)
    }

    @Test
    fun `工序名与阶号对齐`() {
        assertEquals("选叶", host.nameOf(STAGE_PICK))
        assertEquals("装柄", host.nameOf(STAGE_HANDLE))
    }

    @Test
    fun `重复落阶幂等一致`() {
        val first = host.classify(16.0)
        val second = host.classify(16.0)
        assertEquals(first.stage, second.stage)
        assertEquals(first.segmentLabel(), second.segmentLabel())
    }

    @Test
    fun `批量落阶计数正确`() {
        val items = host.classifyBatch(listOf(5.0, 8.0, 16.0, 24.0, 32.0))
        val stats = BindframestepStatsCollector().tally(items)
        assertEquals(5, stats.settled)
        assertEquals(1, stats.pickCount)
        assertEquals(1, stats.pressCount)
        assertEquals(1, stats.cutCount)
        assertEquals(1, stats.edgeCount)
        assertEquals(1, stats.handleCount)
    }

    @Test
    fun `空批量统计回落零`() {
        val stats = BindframestepStatsCollector().tally(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0.0, stats.averageDiameter, 1e-9)
    }

    @Test
    fun `边界段标签左闭右开`() {
        val model = host.classify(BOUND_2)
        assertEquals("[$BOUND_2, $BOUND_3)", model.segmentLabel())
        assertTrue(model.isSettled())
    }

    @Test
    fun `边界表与落阶边界一致`() {
        assertEquals(listOf(BOUND_1, BOUND_2, BOUND_3, BOUND_4), host.boundaries())
    }

    @Test
    fun `阶号回退与上下阶收口`() {
        assertEquals(STAGE_PRESS, host.nextStage(STAGE_PICK))
        assertEquals(STAGE_HANDLE, host.nextStage(STAGE_HANDLE))
        assertEquals(STAGE_PICK, host.prevStage(STAGE_PICK))
        assertEquals(STAGE_PRESS, host.prevStage(STAGE_CUT))
        assertEquals(STAGE_UNKNOWN, host.stageOf(Double.NaN))
        assertEquals("未定阶", host.nameOf(STAGE_UNKNOWN))
    }

    @Test
    fun `末阶与段宽判读`() {
        val last = host.classify(BOUND_4)
        assertTrue(last.isLastStage())
        assertEquals(STEP_DIAMETER_MAX - BOUND_4, last.segmentWidth(), 1e-9)
        val unknown = host.classify(-1.0)
        assertEquals(0.0, unknown.segmentWidth(), 1e-9)
    }

    @Test
    fun `批量统计极值均值与分账`() {
        val items = host.classifyBatch(listOf(5.0, 8.0, 16.0, 24.0, 32.0))
        val stats = BindframestepStatsCollector().tally(items)
        assertEquals(5, stats.total)
        assertEquals(0, stats.unsettled)
        assertEquals(5.0, stats.minDiameter, 1e-9)
        assertEquals(32.0, stats.maxDiameter, 1e-9)
        assertEquals(17.0, stats.averageDiameter, 1e-9)
        assertEquals(1, BindframestepStatsCollector().countOf(stats, STAGE_PRESS))
        assertEquals(0, BindframestepStatsCollector().countOf(stats, 99))
        assertEquals(STAGE_PICK, BindframestepStatsCollector().busiestStage(stats))
        assertEquals(0.2, BindframestepStatsCollector().loadRate(stats, STAGE_PICK), 1e-9)
        assertEquals(0.0, BindframestepStatsCollector().unsettledRate(stats), 1e-9)
        assertEquals(listOf(1, 1, 1, 1, 1), BindframestepStatsCollector().orderedCounts(stats))
    }

    @Test
    fun `空批负荷率与未定率回落零`() {
        val stats = BindframestepStatsCollector().tally(emptyList())
        assertEquals(0.0, BindframestepStatsCollector().loadRate(stats, STAGE_PICK), 1e-9)
        assertEquals(0.0, BindframestepStatsCollector().unsettledRate(stats), 1e-9)
        assertEquals(STAGE_UNKNOWN, BindframestepStatsCollector().busiestStage(stats))
    }
}
