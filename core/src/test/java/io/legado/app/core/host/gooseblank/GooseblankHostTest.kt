package io.legado.app.core.host.gooseblank

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 雁阵纹压印·空态收口纯 JVM 单测：三种空态（雁数为零 / 阵角非法 / 雁宽为零）文案键与建议，
 * 另含单雁降级、参数齐备正例与非法入参，断言均为具体值。
 */
class GooseblankHostTest {

    private fun host() = GooseblankHost()

    private fun inspect(h: GooseblankHost, count: Int, angle: Int, width: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(gooseCount = count, angleDeg = angle, gooseWidth = width, nowMs = nowMs))
    }

    @Test
    fun `empty when goose count is zero`() {
        val h = host()
        inspect(h, 0, 45, 10)
        assertEquals(1, h.state.emptyKind)
        assertEquals("gooseblank-count-zero", h.state.copyKey)
        assertEquals("添雁后再布阵", h.state.suggestion)
        assertEquals(BlankMark.COUNT_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `empty when angle is below zero`() {
        val h = host()
        inspect(h, 5, -1, 10)
        assertEquals(2, h.state.emptyKind)
        assertEquals("gooseblank-angle-invalid", h.state.copyKey)
        assertEquals("阵角须在零至一百八十度之间", h.state.suggestion)
        assertEquals(BlankMark.ANGLE_INVALID, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `empty when angle exceeds one hundred eighty`() {
        val h = host()
        inspect(h, 5, 181, 10)
        assertEquals(2, h.state.emptyKind)
        assertEquals("gooseblank-angle-invalid", h.state.copyKey)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `empty when goose width is zero`() {
        val h = host()
        inspect(h, 5, 90, 0)
        assertEquals(3, h.state.emptyKind)
        assertEquals("gooseblank-width-zero", h.state.copyKey)
        assertEquals("给定雁宽后再排相邻雁距", h.state.suggestion)
        assertEquals(BlankMark.WIDTH_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `ready when all parameters are present`() {
        val h = host()
        inspect(h, 5, 90, 10)
        assertEquals(0, h.state.emptyKind)
        assertEquals("", h.state.copyKey)
        assertEquals("", h.state.suggestion)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `degraded when single goose cannot form a row`() {
        val h = host()
        inspect(h, 1, 90, 10)
        assertEquals("gooseblank-single", h.state.copyKey)
        assertEquals("单雁不成阵，建议至少两雁", h.state.suggestion)
        assertEquals(BlankMark.SINGLE, h.lastMark)
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(1, h.stats.singleCount)
    }

    @Test
    fun `failed when goose count is negative`() {
        val h = host()
        inspect(h, -1, 90, 10)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed when goose width is negative`() {
        val h = host()
        inspect(h, 5, 90, -1)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `count zero beats invalid angle into first empty kind`() {
        val h = host()
        inspect(h, 0, -9, 10)
        assertEquals(1, h.state.emptyKind)
        assertEquals("gooseblank-count-zero", h.state.copyKey)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `invalid angle beats zero width into second empty kind`() {
        val h = host()
        inspect(h, 5, 200, 0)
        assertEquals(2, h.state.emptyKind)
        assertEquals("gooseblank-angle-invalid", h.state.copyKey)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `ready two geese at flat angle`() {
        val h = host()
        inspect(h, 2, 0, 1)
        assertEquals(0, h.state.emptyKind)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `ready two geese at straight angle`() {
        val h = host()
        inspect(h, 2, 180, 12)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `count zero with zero width still resolves first kind`() {
        val h = host()
        inspect(h, 0, 0, 0)
        assertEquals(1, h.state.emptyKind)
        assertEquals("gooseblank-count-zero", h.state.copyKey)
    }

    @Test
    fun `single goose with invalid angle falls to angle empty kind`() {
        val h = host()
        inspect(h, 1, -5, 0)
        assertEquals(2, h.state.emptyKind)
        assertEquals("gooseblank-angle-invalid", h.state.copyKey)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `ready three geese at sixty degrees`() {
        val h = host()
        inspect(h, 3, 60, 8)
        assertEquals("", h.state.suggestion)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `degraded single goose at straight angle`() {
        val h = host()
        inspect(h, 1, 180, 5)
        assertEquals(BlankMark.SINGLE, h.lastMark)
        assertEquals(BlankStage.Degraded, h.stage)
    }

    @Test
    fun `negative width beats zero count into failed`() {
        val h = host()
        inspect(h, 0, 181, -1)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
    }

    @Test
    fun `reset keeps cumulative stats`() {
        val h = host()
        inspect(h, 0, 45, 10)
        h.dispatch(BlankEvent.Reset)
        assertEquals(0, h.state.emptyKind)
        assertEquals("", h.state.copyKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `空态单雁非法分项计数回查`() {
        val h = host()
        inspect(h, 0, 45, 10)
        inspect(h, 1, 90, 10)
        inspect(h, -1, 90, 10)
        assertEquals(3, h.stats.eventTotal)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.singleCount)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `就绪快照回带入参原值`() {
        val h = host()
        inspect(h, 5, 90, 10)
        assertEquals(5, h.state.gooseCount)
        assertEquals(90, h.state.angleDeg)
        assertEquals(10, h.state.gooseWidth)
    }
}
