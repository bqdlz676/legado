package io.legado.app.core.host.fontrule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 行距规则状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class FontruleHostTest {

    private fun host() = FontruleHost()

    @Test
    fun `initial state is empty at default rule`() {
        val h = host()
        assertEquals(FontruleStage.Empty, h.stage)
        assertEquals(180, h.state.sizeX10)
        assertEquals(170, h.state.ratioX100)
        assertEquals(30, h.state.lineHeightPx)
        assertEquals(170, h.state.recommendedRatioX100)
    }

    @Test
    fun `recommend at default size keeps one seventy ratio and thirty pixels`() {
        val h = host()
        h.dispatch(FontruleEvent.Recommend(180))
        assertEquals(FontruleStage.Ready, h.stage)
        assertEquals(170, h.state.ratioX100)
        assertEquals(30, h.state.lineHeightPx)
        assertEquals(1, h.stats.recommendCount)
        assertEquals(FontruleMark.RECOMMENDED, h.lastMark)
    }

    @Test
    fun `recommend small font loosens ratio and computes twenty two pixels`() {
        val h = host()
        h.dispatch(FontruleEvent.Recommend(120))
        assertEquals(185, h.state.ratioX100)
        assertEquals(22, h.state.lineHeightPx)
    }

    @Test
    fun `recommend large font tightens ratio and computes forty pixels`() {
        val h = host()
        h.dispatch(FontruleEvent.Recommend(280))
        assertEquals(145, h.state.ratioX100)
        assertEquals(40, h.state.lineHeightPx)
    }

    @Test
    fun `valid rule applies given ratio and truncates line height`() {
        val h = host()
        h.dispatch(FontruleEvent.SetRule(180, 160))
        assertEquals(FontruleStage.Ready, h.stage)
        assertEquals(160, h.state.ratioX100)
        assertEquals(28, h.state.lineHeightPx)
    }

    @Test
    fun `ratio out of range degrades and falls back to recommended`() {
        val h = host()
        h.dispatch(FontruleEvent.SetRule(180, 300))
        assertEquals(FontruleStage.Degraded, h.stage)
        assertEquals(1, h.stats.ratioOutCount)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(1, h.stats.fallbackCount)
        assertEquals(170, h.state.ratioX100)
        assertEquals(FontruleMark.FALLBACK, h.lastMark)
    }

    @Test
    fun `size out of range degrades and falls back to default size`() {
        val h = host()
        h.dispatch(FontruleEvent.SetRule(400, 160))
        assertEquals(FontruleStage.Degraded, h.stage)
        assertEquals(1, h.stats.sizeOutCount)
        assertEquals(180, h.state.sizeX10)
        assertEquals(170, h.state.ratioX100)
    }

    @Test
    fun `negative rule value lands failed`() {
        val h = host()
        h.dispatch(FontruleEvent.SetRule(-1, 160))
        assertEquals(FontruleStage.Failed, h.stage)
        assertEquals("negative rule value", h.reason)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative recommend size lands failed`() {
        val h = host()
        h.dispatch(FontruleEvent.Recommend(-20))
        assertEquals(FontruleStage.Failed, h.stage)
        assertEquals("size negative", h.reason)
    }

    @Test
    fun `line height integer truncation at sixteen sp one fifty ratio`() {
        val h = host()
        h.dispatch(FontruleEvent.SetRule(160, 150))
        assertEquals(24, h.state.lineHeightPx)
    }

    @Test
    fun `ratio bounds one hundred and two forty are both valid`() {
        val h = host()
        h.dispatch(FontruleEvent.SetRule(180, 100))
        assertEquals(FontruleStage.Ready, h.stage)
        h.dispatch(FontruleEvent.SetRule(180, 240))
        assertEquals(240, h.state.ratioX100)
        assertEquals(FontruleStage.Ready, h.stage)
    }

    @Test
    fun `recommend out of range size degrades to default`() {
        val h = host()
        h.dispatch(FontruleEvent.Recommend(80))
        assertEquals(FontruleStage.Degraded, h.stage)
        assertEquals(180, h.state.sizeX10)
        assertTrue(h.stats.fallbackCount >= 1)
    }

    @Test
    fun `reset restores empty but keeps accumulated stats`() {
        val h = host()
        h.dispatch(FontruleEvent.Recommend(180))
        h.dispatch(FontruleEvent.Reset)
        assertEquals(FontruleStage.Empty, h.stage)
        assertEquals(180, h.state.sizeX10)
        assertTrue(h.stats.eventTotal >= 2)
    }

    @Test
    fun `字号边界含等号合法推荐倍数上下夹取`() {
        val low = host()
        low.dispatch(FontruleEvent.SetRule(100, 160))
        assertEquals(FontruleStage.Ready, low.stage)
        assertEquals(100, low.state.sizeX10)

        val high = host()
        high.dispatch(FontruleEvent.SetRule(320, 200))
        assertEquals(FontruleStage.Ready, high.stage)
        assertEquals(320, high.state.sizeX10)

        assertEquals(120, FontruleSpec.recommendRatio(400))
        assertEquals(220, FontruleSpec.recommendRatio(-100))
    }

    @Test
    fun `综合批次推荐字号倍数越界拒收计数回查`() {
        val h = host()
        h.dispatch(FontruleEvent.SetRule(180, 160))
        h.dispatch(FontruleEvent.Recommend(180))
        h.dispatch(FontruleEvent.SetRule(400, 160))
        h.dispatch(FontruleEvent.SetRule(180, 300))
        h.dispatch(FontruleEvent.Recommend(-20))
        val s = h.stats
        assertEquals(5, s.eventTotal)
        assertEquals(1, s.recommendCount)
        assertEquals(1, s.sizeOutCount)
        assertEquals(1, s.ratioOutCount)
        assertEquals(2, s.invalidCount)
        assertEquals(2, s.degradedCount)
        assertEquals(2, s.fallbackCount)
        assertEquals(1, s.rejectedCount)
        assertEquals(FontruleStage.Failed, h.stage)
    }
}
