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
}
