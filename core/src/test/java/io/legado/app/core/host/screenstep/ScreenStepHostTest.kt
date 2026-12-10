package io.legado.app.core.host.screenstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// 遮蔽阶包测试：五阶正例、边界等值归属、NaN/越界非法入参、幂等、空态统计。
// 只用 JUnit4 断言；不依赖平台类型与系统时钟。

class ScreenStepHostTest {

    private fun host() = ScreenStepHost()

    private fun rankOf(t: Double): ScreenStepRank {
        val state = host().classify(ScreenStepSpec(t))
        return (state as ScreenStepState.Ranked).result.rank
    }

    @Test
    fun `高透光率落全透`() {
        assertEquals(ScreenStepRank.TRANSPARENT, rankOf(0.90))
    }

    @Test
    fun `中上透光率落半透`() {
        assertEquals(ScreenStepRank.SEMI, rankOf(0.70))
    }

    @Test
    fun `中下透光率落微遮`() {
        assertEquals(ScreenStepRank.SLIGHT, rankOf(0.40))
    }

    @Test
    fun `低透光率落重遮`() {
        assertEquals(ScreenStepRank.HEAVY, rankOf(0.20))
    }

    @Test
    fun `极低透光率落不透`() {
        assertEquals(ScreenStepRank.OPAQUE, rankOf(0.02))
    }

    @Test
    fun `边界零点八归全透`() {
        // 等值归属低阶（更透光一档）：0.80 含在全透区间
        assertEquals(ScreenStepRank.TRANSPARENT, rankOf(0.80))
    }

    @Test
    fun `边界零点五五归半透`() {
        assertEquals(ScreenStepRank.SEMI, rankOf(0.55))
    }

    @Test
    fun `边界零点三零归微遮`() {
        assertEquals(ScreenStepRank.SLIGHT, rankOf(0.30))
    }

    @Test
    fun `边界零点零八归重遮`() {
        assertEquals(ScreenStepRank.HEAVY, rankOf(0.08))
    }

    @Test
    fun `不透区间下界以下仍为不透`() {
        assertEquals(ScreenStepRank.OPAQUE, rankOf(0.07999))
    }

    @Test
    fun `透光率零落不透`() {
        assertEquals(ScreenStepRank.OPAQUE, rankOf(0.00))
    }

    @Test
    fun `透光率一落全透`() {
        assertEquals(ScreenStepRank.TRANSPARENT, rankOf(1.00))
    }

    @Test
    fun `NaN 落失败脏值码`() {
        val h = host()
        val state = h.classify(ScreenStepSpec(Double.NaN))
        assertTrue(state is ScreenStepState.Failed)
        assertEquals(ScreenStepErr.TRANSPARENCY_NAN, (state as ScreenStepState.Failed).err)
    }

    @Test
    fun `负透光率落越界码`() {
        val h = host()
        val state = h.classify(ScreenStepSpec(-0.2))
        assertEquals(ScreenStepErr.OUT_OF_RANGE, (state as ScreenStepState.Failed).err)
    }

    @Test
    fun `超一亮光率落越界码`() {
        val h = host()
        val state = h.classify(ScreenStepSpec(1.5))
        assertEquals(ScreenStepErr.OUT_OF_RANGE, (state as ScreenStepState.Failed).err)
    }

    @Test
    fun `同一透光率复算幂等一致`() {
        val h = host()
        val first = h.classify(ScreenStepSpec(0.42))
        val second = h.classify(ScreenStepSpec(0.42))
        assertEquals(first, second)
    }

    @Test
    fun `各阶区间下界小于上界`() {
        val h = host()
        ScreenStepRank.values().forEach { rank ->
            val (low, high) = h.bandOf(rank)
            assertTrue(low < high)
        }
    }

    @Test
    fun `相邻阶从轻到重可逐级查找`() {
        val h = host()
        assertEquals(ScreenStepRank.SEMI, h.lighter(ScreenStepRank.SLIGHT))
        assertEquals(ScreenStepRank.HEAVY, h.heavier(ScreenStepRank.SLIGHT))
        assertNull(h.lighter(ScreenStepRank.TRANSPARENT))
        assertNull(h.heavier(ScreenStepRank.OPAQUE))
    }

    @Test
    fun `复位回到空态`() {
        val h = host()
        h.act(ScreenStepAction.Classify(ScreenStepSpec(0.6)))
        val afterReset = h.act(ScreenStepAction.Reset)
        assertTrue(afterReset is ScreenStepState.Idle)
    }

    @Test
    fun `空态统计快照等于基准空值`() {
        val recorder = ScreenStepStatsRecorder()
        assertEquals(ScreenStepStats.Empty, recorder.snapshot())
    }

    @Test
    fun `统计按档位分列计数`() {
        val recorder = ScreenStepStatsRecorder()
        val h = host()
        listOf(0.9, 0.7, 0.4, 0.2, 0.02).forEach { t ->
            val result = (h.classify(ScreenStepSpec(t)) as ScreenStepState.Ranked).result
            recorder.recordRanked(result)
        }
        recorder.recordFailed(ScreenStepErr.OUT_OF_RANGE)
        val stats = recorder.snapshot()
        assertEquals(1, stats.countTransparent)
        assertEquals(1, stats.countSemi)
        assertEquals(1, stats.countSlight)
        assertEquals(1, stats.countHeavy)
        assertEquals(1, stats.countOpaque)
        assertEquals(1, stats.failed)
        assertEquals(5, stats.rankedTotal())
    }

    @Test
    fun `注记文案含档位名与区间`() {
        val h = host()
        val result = (h.classify(ScreenStepSpec(0.40)) as ScreenStepState.Ranked).result
        val text = h.describe(result)
        assertTrue(text.contains("微遮"))
        assertTrue(text.contains("0.30"))
    }

    // 主路径：0.50 合法可落阶，1.50 越界不可落阶。
    @Test
    fun `isValid accepts in range and rejects out of range`() {
        val h = host()
        assertTrue(h.isValid(0.50))
        assertFalse(h.isValid(1.50))
    }

    // 边界：重遮下界 0.08 含入，上界 0.30 不含。
    @Test
    fun `in band includes lower bound and excludes upper bound`() {
        val h = host()
        assertTrue(h.inBand(ScreenStepRank.HEAVY, 0.08))
        assertFalse(h.inBand(ScreenStepRank.HEAVY, 0.30))
    }
}
