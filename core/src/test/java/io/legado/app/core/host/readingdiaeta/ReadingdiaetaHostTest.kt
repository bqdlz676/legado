package io.legado.app.core.host.readingdiaeta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 日间小屋单测：正例（窗数遮阳齐备落 Ready、照度折算）/ 边界（眩光闸门等号、上下限钳制、幂等、复位）/
 * 非法（未设窗数先报遮阳、Failed 预留收口）三类齐，断言均为具体值。
 */
class ReadingdiaetaHostTest {

    private fun host() = ReadingdiaetaHost()

    @Test
    fun `windows then shade settles ready with luminance`() {
        val h = host()
        h.dispatch(ReadingdiaetaEvent.SetWindows(4))
        h.dispatch(ReadingdiaetaEvent.SetShade(50))
        assertEquals(ReadingdiaetaStage.Ready, h.stage)
        assertEquals(4, h.state.spec.windows)
        assertEquals(50, h.state.spec.shadePct)
        assertEquals(0.5f, h.state.luminance, 1e-5f)
        assertFalse(h.state.glare)
    }

    @Test
    fun `full windows and no shade caps luminance at one`() {
        val h = host()
        h.dispatch(ReadingdiaetaEvent.SetWindows(8))
        h.dispatch(ReadingdiaetaEvent.SetShade(0))
        assertEquals(1f, h.state.luminance, 1e-5f)
        assertTrue(h.state.glare)
        assertEquals(ReadingdiaetaStage.Degraded, h.stage)
        assertEquals(1, h.stats.glareCount)
    }

    @Test
    fun `high luminance above gate settles glare degraded`() {
        val h = host()
        h.dispatch(ReadingdiaetaEvent.SetWindows(8))
        h.dispatch(ReadingdiaetaEvent.SetShade(20))
        assertEquals(0.92f, h.state.luminance, 1e-5f)
        assertTrue(h.state.glare)
        assertEquals(1, h.stats.glareCount)
    }

    @Test
    fun `exact gate zero eighty five is not glare`() {
        val h = host()
        h.dispatch(ReadingdiaetaEvent.SetWindows(6))
        h.dispatch(ReadingdiaetaEvent.SetShade(0))
        assertEquals(ReadingdiaetaStage.Ready, h.stage)
        assertEquals(0.85f, h.state.luminance, 1e-5f)
        assertFalse(h.state.glare)
        assertEquals(0, h.stats.glareCount)
    }

    @Test
    fun `windows below one clamps to minimum`() {
        val h = host()
        h.dispatch(ReadingdiaetaEvent.SetWindows(0))
        assertEquals(1, h.state.spec.windows)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingdiaetaStage.Degraded, h.stage)
    }

    @Test
    fun `windows above eight clamps to maximum`() {
        val h = host()
        h.dispatch(ReadingdiaetaEvent.SetWindows(20))
        assertEquals(8, h.state.spec.windows)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `shade below zero clamps to minimum`() {
        val h = host()
        h.dispatch(ReadingdiaetaEvent.SetWindows(4))
        h.dispatch(ReadingdiaetaEvent.SetShade(-10))
        assertEquals(0, h.state.spec.shadePct)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `shade above hundred clamps to maximum`() {
        val h = host()
        h.dispatch(ReadingdiaetaEvent.SetWindows(4))
        h.dispatch(ReadingdiaetaEvent.SetShade(150))
        assertEquals(100, h.state.spec.shadePct)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `shade before windows is rejected and stays empty`() {
        val h = host()
        h.dispatch(ReadingdiaetaEvent.SetShade(50))
        assertEquals(ReadingdiaetaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingdiaetaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `same windows and shade repeat is idempotent`() {
        val h = host()
        h.dispatch(ReadingdiaetaEvent.SetWindows(4))
        h.dispatch(ReadingdiaetaEvent.SetShade(50))
        h.dispatch(ReadingdiaetaEvent.SetWindows(4))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(0.5f, h.state.luminance, 1e-5f)
    }

    @Test
    fun `reset returns to empty`() {
        val h = host()
        h.dispatch(ReadingdiaetaEvent.SetWindows(4))
        h.dispatch(ReadingdiaetaEvent.SetShade(50))
        h.dispatch(ReadingdiaetaEvent.Reset)
        assertEquals(ReadingdiaetaStage.Empty, h.stage)
        assertEquals(1, h.state.spec.windows)
        assertEquals(0, h.state.spec.shadePct)
        assertEquals(0f, h.state.luminance, 1e-5f)
        assertFalse(h.state.glare)
    }

    @Test
    fun `fresh host starts empty with zero luminance`() {
        val h = host()
        assertEquals(ReadingdiaetaStage.Empty, h.stage)
        assertEquals(0f, h.state.luminance, 1e-5f)
        assertFalse(h.state.glare)
        assertNull(h.reason)
    }

    @Test
    fun `degraded sticky after later plain value`() {
        val h = host()
        h.dispatch(ReadingdiaetaEvent.SetWindows(0))
        h.dispatch(ReadingdiaetaEvent.SetWindows(4))
        assertEquals(ReadingdiaetaStage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `stats snapshot records event and success counters`() {
        val h = host()
        h.dispatch(ReadingdiaetaEvent.SetWindows(4))
        h.dispatch(ReadingdiaetaEvent.SetShade(50))
        assertEquals(2, h.stats.eventTotal)
        assertEquals(2, h.stats.successCount)
        assertTrue(h.stats.snapshot().containsKey("eventTotal"))
        assertTrue(h.stats.snapshot().containsKey("glareCount"))
    }

    @Test
    fun `full shade lowers luminance`() {
        val h = host()
        h.dispatch(ReadingdiaetaEvent.SetWindows(4))
        h.dispatch(ReadingdiaetaEvent.SetShade(100))
        assertEquals(0.3f, h.state.luminance, 1e-5f)
        assertFalse(h.state.glare)
    }

    // 主路径：两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = host()
        h.dispatch(ReadingdiaetaEvent.SetWindows(8))
        h.dispatch(ReadingdiaetaEvent.SetShade(20))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设窗数 8、遮阳未设取 0，照度 = 8/8×0.6 + (100−0)/100×0.4 = 1.0，判眩光。
    @Test
    fun `windows only blends zero shade part`() {
        val h = host()
        h.dispatch(ReadingdiaetaEvent.SetWindows(8))
        assertEquals(1f, h.state.luminance, 1e-5f)
        assertTrue(h.state.glare)
    }

    @Test
    fun `second windows dispatch does not double count glare`() {
        val h = host()
        h.dispatch(ReadingdiaetaEvent.SetWindows(8))
        h.dispatch(ReadingdiaetaEvent.SetShade(20))
        assertEquals(1, h.stats.glareCount)
        h.dispatch(ReadingdiaetaEvent.SetWindows(6))
        assertEquals(1, h.stats.glareCount)
    }
}
