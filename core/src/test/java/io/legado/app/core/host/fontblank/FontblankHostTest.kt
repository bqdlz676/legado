package io.legado.app.core.host.fontblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字号空态状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class FontblankHostTest {

    private fun host() = FontblankHost()

    @Test
    fun `initial state is empty with initial copy key`() {
        val h = host()
        assertEquals(FontblankStage.Empty, h.stage)
        assertEquals(BlankReason.INITIAL, h.state.reason)
        assertEquals(FontblankSpec.KEY_INITIAL, h.state.copyKey)
        assertEquals(180, h.state.fallbackSizeX10)
        assertEquals(170, h.state.fallbackRatioX100)
    }

    @Test
    fun `valid setting becomes ready with ready copy key`() {
        val h = host()
        h.dispatch(FontblankEvent.Evaluate(180, 1080, 0))
        assertEquals(FontblankStage.Ready, h.stage)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals(FontblankSpec.KEY_READY, h.state.copyKey)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `size above max is size out of range and falls back`() {
        val h = host()
        h.dispatch(FontblankEvent.Evaluate(400, 1080, 0))
        assertEquals(FontblankStage.Degraded, h.stage)
        assertEquals(BlankReason.SIZE_OUT_OF_RANGE, h.state.reason)
        assertEquals(FontblankSpec.KEY_SIZE_OUT, h.state.copyKey)
        assertEquals(1, h.stats.sizeOORCount)
        assertTrue(h.stats.fallbackCount >= 1)
        assertEquals(180, h.state.fallbackSizeX10)
    }

    @Test
    fun `size below min is size out of range`() {
        val h = host()
        h.dispatch(FontblankEvent.Evaluate(80, 1080, 0))
        assertEquals(BlankReason.SIZE_OUT_OF_RANGE, h.state.reason)
        assertEquals(1, h.stats.sizeOORCount)
    }

    @Test
    fun `narrow width is width too narrow and falls back`() {
        val h = host()
        h.dispatch(FontblankEvent.Evaluate(180, 200, 0))
        assertEquals(FontblankStage.Degraded, h.stage)
        assertEquals(BlankReason.WIDTH_TOO_NARROW, h.state.reason)
        assertEquals(FontblankSpec.KEY_WIDTH_NARROW, h.state.copyKey)
        assertEquals(1, h.stats.narrowCount)
        assertEquals(170, h.state.fallbackRatioX100)
    }

    @Test
    fun `corrupt flag marks setting corrupt and fails`() {
        val h = host()
        h.dispatch(FontblankEvent.Evaluate(180, 1080, 1))
        assertEquals(FontblankStage.Failed, h.stage)
        assertEquals(BlankReason.SETTING_CORRUPT, h.state.reason)
        assertEquals(FontblankSpec.KEY_CORRUPT, h.state.copyKey)
        assertEquals(1, h.stats.corruptCount)
        assertEquals("setting corrupt", h.reason)
    }

    @Test
    fun `corrupt takes priority over bad size and narrow width`() {
        val h = host()
        h.dispatch(FontblankEvent.Evaluate(400, 200, 1))
        assertEquals(FontblankStage.Failed, h.stage)
        assertEquals(BlankReason.SETTING_CORRUPT, h.state.reason)
        assertEquals(1, h.stats.corruptCount)
        assertEquals(0, h.stats.sizeOORCount)
        assertEquals(0, h.stats.narrowCount)
    }

    @Test
    fun `negative size lands failed`() {
        val h = host()
        h.dispatch(FontblankEvent.Evaluate(-1, 1080, 0))
        assertEquals(FontblankStage.Failed, h.stage)
        assertEquals("negative blank value", h.reason)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative corrupt flag lands failed`() {
        val h = host()
        h.dispatch(FontblankEvent.Evaluate(180, 1080, -1))
        assertEquals(FontblankStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `boundary size and boundary width are valid`() {
        val h = host()
        h.dispatch(FontblankEvent.Evaluate(100, 240, 0))
        assertEquals(FontblankStage.Ready, h.stage)
        h.dispatch(FontblankEvent.Evaluate(320, 240, 0))
        assertEquals(BlankReason.READY, h.state.reason)
    }

    @Test
    fun `reset restores empty initial state but keeps stats`() {
        val h = host()
        h.dispatch(FontblankEvent.Evaluate(400, 1080, 0))
        h.dispatch(FontblankEvent.Reset)
        assertEquals(FontblankStage.Empty, h.stage)
        assertEquals(BlankReason.INITIAL, h.state.reason)
        // 依 DP1 口径：Reset 是控制事件，不计 eventTotal；一次 Evaluate 后 eventTotal=1。
        assertEquals(1, h.stats.eventTotal)
        assertTrue(h.stats.sizeOORCount >= 1)
    }

    @Test
    fun `second ready evaluation increments ready count again`() {
        val h = host()
        h.dispatch(FontblankEvent.Evaluate(160, 1080, 0))
        h.dispatch(FontblankEvent.Evaluate(200, 1080, 0))
        assertEquals(2, h.stats.readyCount)
        assertEquals(FontblankStage.Ready, h.stage)
    }

    @Test
    fun `负屏宽失败边界外侧归类损坏回退档位回查`() {
        val negWidth = host()
        negWidth.dispatch(FontblankEvent.Evaluate(180, -1, 0))
        assertEquals(FontblankStage.Failed, negWidth.stage)
        assertEquals(1, negWidth.stats.rejectedCount)

        val belowSize = host()
        belowSize.dispatch(FontblankEvent.Evaluate(99, 1080, 0))
        assertEquals(BlankReason.SIZE_OUT_OF_RANGE, belowSize.state.reason)
        val aboveSize = host()
        aboveSize.dispatch(FontblankEvent.Evaluate(321, 1080, 0))
        assertEquals(BlankReason.SIZE_OUT_OF_RANGE, aboveSize.state.reason)
        val narrow = host()
        narrow.dispatch(FontblankEvent.Evaluate(180, 239, 0))
        assertEquals(BlankReason.WIDTH_TOO_NARROW, narrow.state.reason)

        val corrupt = host()
        corrupt.dispatch(FontblankEvent.Evaluate(180, 1080, 1))
        assertEquals(180, corrupt.state.fallbackSizeX10)
        assertEquals(170, corrupt.state.fallbackRatioX100)
    }

    @Test
    fun `综合批次各类计数与兜底非法口径回查`() {
        val h = host()
        h.dispatch(FontblankEvent.Evaluate(180, 1080, 0))
        h.dispatch(FontblankEvent.Evaluate(160, 1080, 0))
        h.dispatch(FontblankEvent.Evaluate(400, 1080, 0))
        h.dispatch(FontblankEvent.Evaluate(180, 200, 0))
        h.dispatch(FontblankEvent.Evaluate(180, 1080, 1))
        h.dispatch(FontblankEvent.Evaluate(-1, 1080, 0))
        val s = h.stats
        assertEquals(6, s.eventTotal)
        assertEquals(2, s.readyCount)
        assertEquals(1, s.sizeOORCount)
        assertEquals(1, s.narrowCount)
        assertEquals(1, s.corruptCount)
        assertEquals(3, s.fallbackCount)
        assertEquals(3, s.invalidCount)
        assertEquals(1, s.rejectedCount)

        h.dispatch(FontblankEvent.Reset)
        assertEquals(6, h.stats.eventTotal)
        assertEquals(2, h.stats.readyCount)
        assertEquals(FontblankStage.Empty, h.stage)
    }
}
