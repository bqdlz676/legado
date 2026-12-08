package io.legado.app.core.host.spirittabletform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 庙室形制注记纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 覆盖正常、边界（0/1/极大/NaN）、非法入参、幂等、空态、等值归属。
 */
class SpirittabletformHostTest {

    private fun host() = SpirittabletformHost()

    private fun inspect(h: SpirittabletformHost, width: Double, depth: Double, alcove: Int) {
        h.dispatch(FormEvent.Inspect(width = width, depth = depth, alcoveCount = alcove, nowMs = 0L))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `normal room resolves ready`() {
        val h = host()
        inspect(h, 10.0, 6.0, 4)
        assertTrue(h.state.resolved)
        assertEquals(60.0, h.state.roomArea, 1e-9)
        assertEquals(15.0, h.state.singleAlcoveArea, 1e-9)
        assertEquals(0.6, h.state.depthWidthRatio, 1e-9)
        assertEquals(12, h.state.capacityByAlcove)
        assertEquals(120, h.state.capacityByArea)
        assertEquals(12, h.state.capacity)
        assertEquals(FormErrCode.OK, h.state.errCode)
        assertEquals(FormMark.READY, h.lastMark)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `one zhang boundary computes exact ratio`() {
        val h = host()
        inspect(h, 1.0, 1.0, 1)
        assertEquals(1.0, h.state.roomArea, 1e-9)
        assertEquals(1.0, h.state.singleAlcoveArea, 1e-9)
        assertEquals(1.0, h.state.depthWidthRatio, 1e-9)
        assertEquals(3, h.state.capacityByAlcove)
        assertEquals(2, h.state.capacityByArea)
        assertEquals(2, h.state.capacity)
    }

    @Test
    fun `capacity follows area when alcove overprovisioned`() {
        val h = host()
        inspect(h, 2.0, 1.0, 10)
        assertEquals(2.0, h.state.roomArea, 1e-9)
        assertEquals(30, h.state.capacityByAlcove)
        assertEquals(4, h.state.capacityByArea)
        assertEquals(4, h.state.capacity)
    }

    @Test
    fun `single alcove area divides evenly`() {
        val h = host()
        inspect(h, 8.0, 4.0, 2)
        assertEquals(32.0, h.state.roomArea, 1e-9)
        assertEquals(16.0, h.state.singleAlcoveArea, 1e-9)
        assertEquals(0.5, h.state.depthWidthRatio, 1e-9)
    }

    @Test
    fun `alcove zero lands empty hall`() {
        val h = host()
        inspect(h, 10.0, 6.0, 0)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.EMPTY, h.state.reason)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(FormErrCode.ALCOVE_ZERO, h.state.errCode)
        assertEquals(0, h.state.capacity)
        assertEquals(60.0, h.state.roomArea, 1e-9)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.alcoveZeroCount)
    }

    @Test
    fun `width zero reports invalid width`() {
        val h = host()
        inspect(h, 0.0, 6.0, 4)
        assertFalse(h.state.resolved)
        assertEquals(FormErrCode.INVALID_WIDTH, h.state.errCode)
        assertEquals(FormMark.INVALID_WIDTH, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `depth zero reports invalid depth`() {
        val h = host()
        inspect(h, 10.0, 0.0, 4)
        assertEquals(FormErrCode.INVALID_DEPTH, h.state.errCode)
        assertEquals(FormMark.INVALID_DEPTH, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
    }

    @Test
    fun `negative width fails without throwing`() {
        val h = host()
        inspect(h, -3.0, 6.0, 4)
        assertEquals(FormErrCode.INVALID_WIDTH, h.state.errCode)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(0, h.state.capacity)
    }

    @Test
    fun `negative depth fails without throwing`() {
        val h = host()
        inspect(h, 10.0, -2.0, 4)
        assertEquals(FormErrCode.INVALID_DEPTH, h.state.errCode)
        assertEquals(FormStage.Failed, h.stage)
    }

    @Test
    fun `negative alcove fails`() {
        val h = host()
        inspect(h, 10.0, 6.0, -1)
        assertEquals(FormErrCode.INVALID_ALCOVE, h.state.errCode)
        assertEquals(FormMark.INVALID_ALCOVE, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
    }

    @Test
    fun `nan width returns error code not exception`() {
        val h = host()
        inspect(h, Double.NaN, 6.0, 4)
        assertEquals(FormErrCode.NAN_INPUT, h.state.errCode)
        assertEquals(FormMark.NAN_INPUT, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.stats.nanCount)
    }

    @Test
    fun `nan depth returns error code not exception`() {
        val h = host()
        inspect(h, 10.0, Double.NaN, 4)
        assertEquals(FormErrCode.NAN_INPUT, h.state.errCode)
        assertEquals(1, h.stats.nanCount)
    }

    @Test
    fun `infinite width returns inf code`() {
        val h = host()
        inspect(h, Double.POSITIVE_INFINITY, 6.0, 4)
        assertEquals(FormErrCode.INF_INPUT, h.state.errCode)
        assertEquals(FormMark.INF_INPUT, h.lastMark)
        assertEquals(1, h.stats.infCount)
    }

    @Test
    fun `oversize width reports oversize`() {
        val h = host()
        inspect(h, SpirittabletformHost.MAX_DIM + 1.0, 6.0, 4)
        assertEquals(FormErrCode.OVERSIZE, h.state.errCode)
        assertEquals(FormMark.OVERSIZE, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.stats.oversizeCount)
    }

    @Test
    fun `oversize depth reports oversize`() {
        val h = host()
        inspect(h, 10.0, SpirittabletformHost.MAX_DIM + 5.0, 4)
        assertEquals(FormErrCode.OVERSIZE, h.state.errCode)
        assertEquals(1, h.stats.oversizeCount)
    }

    @Test
    fun `repeated inspect is idempotent on conclusion`() {
        val h = host()
        inspect(h, 10.0, 6.0, 4)
        val first = h.state
        inspect(h, 10.0, 6.0, 4)
        assertEquals(first, h.state)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(2, h.stats.readyCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 10.0, 6.0, 4)
        h.dispatch(FormEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `invalid count accumulates across inspects`() {
        val h = host()
        inspect(h, -1.0, 6.0, 4)
        inspect(h, 10.0, -1.0, 4)
        assertEquals(2, h.stats.invalidCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 10.0, 6.0, 4)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["alcoveZeroCount"])
        assertEquals(0, snap["nanCount"])
        assertEquals(0, snap["oversizeCount"])
    }

    // 主路径：面阔恰为极巨上限 MAX_DIM 等号合法，不判 OVERSIZE，落 Ready。
    @Test
    fun `width at max dim equal stays ready`() {
        val h = host()
        inspect(h, SpirittabletformHost.MAX_DIM, 6.0, 4)
        assertEquals(FormErrCode.OK, h.state.errCode)
        assertEquals(FormStage.Ready, h.stage)
        assertEquals(0, h.stats.oversizeCount)
    }

    // 边界：进深恰为极巨上限 MAX_DIM 等号合法，不判 OVERSIZE，落 Ready。
    @Test
    fun `depth at max dim equal stays ready`() {
        val h = host()
        inspect(h, 6.0, SpirittabletformHost.MAX_DIM, 4)
        assertEquals(FormErrCode.OK, h.state.errCode)
        assertEquals(FormStage.Ready, h.stage)
        assertEquals(0, h.stats.oversizeCount)
    }
}
