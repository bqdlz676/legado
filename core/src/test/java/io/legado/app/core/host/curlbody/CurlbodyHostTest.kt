package io.legado.app.core.host.curlbody

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 螭龙卷身卷身配比纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CurlbodyHostTest {

    private fun host() = CurlbodyHost()

    private fun inspect(h: CurlbodyHost, bodyLength: Int, coilCount: Int, nowMs: Long = 0L) {
        h.dispatch(BodyEvent.Inspect(bodyLength = bodyLength, coilCount = coilCount, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(BodyReason.READY, h.state.reason)
        assertEquals(BodyStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `exact winding resolves ready`() {
        val h = host()
        inspect(h, 100, 4)
        assertTrue(h.state.resolved)
        assertEquals(25, h.state.perimeter)
        assertEquals(0, h.state.remainder)
        assertEquals(12, h.state.halfCoil)
        assertEquals(100, h.state.totalWound)
        assertFalse(h.state.needExtra)
        assertEquals(BodyReason.READY, h.state.reason)
        assertEquals("curlbody-ready", h.state.messageKey)
        assertEquals("curlbody-advice-none", h.state.adviceKey)
        assertEquals(BodyMark.READY, h.lastMark)
        assertEquals(BodyStage.Ready, h.stage)
    }

    @Test
    fun `short remainder needs extra coil`() {
        val h = host()
        inspect(h, 100, 3)
        assertFalse(h.state.resolved)
        assertEquals(33, h.state.perimeter)
        assertEquals(1, h.state.remainder)
        assertEquals(16, h.state.halfCoil)
        assertEquals(99, h.state.totalWound)
        assertTrue(h.state.needExtra)
        assertEquals(BodyReason.NEED_EXTRA, h.state.reason)
        assertEquals("curlbody-need-extra", h.state.messageKey)
        assertEquals("curlbody-advice-add-coil", h.state.adviceKey)
        assertEquals(BodyMark.NEED_EXTRA, h.lastMark)
        assertEquals(BodyStage.Degraded, h.stage)
    }

    @Test
    fun `zero remainder on even split does not need extra`() {
        val h = host()
        inspect(h, 60, 4)
        assertEquals(15, h.state.perimeter)
        assertEquals(0, h.state.remainder)
        assertEquals(7, h.state.halfCoil)
        assertEquals(60, h.state.totalWound)
        assertFalse(h.state.needExtra)
        assertEquals(BodyStage.Ready, h.stage)
    }

    @Test
    fun `remainder just under half coil triggers extra`() {
        val h = host()
        inspect(h, 101, 4)
        assertEquals(25, h.state.perimeter)
        assertEquals(1, h.state.remainder)
        assertEquals(12, h.state.halfCoil)
        assertTrue(h.state.needExtra)
        assertEquals(BodyStage.Degraded, h.stage)
    }

    @Test
    fun `coils outnumber body degrades`() {
        val h = host()
        inspect(h, 3, 10)
        assertFalse(h.state.resolved)
        assertEquals(0, h.state.perimeter)
        assertEquals(3, h.state.remainder)
        assertEquals(0, h.state.totalWound)
        assertEquals(BodyReason.TOO_MANY_COILS, h.state.reason)
        assertEquals("curlbody-too-many-coils", h.state.messageKey)
        assertEquals("curlbody-advice-cut-coil", h.state.adviceKey)
        assertEquals(BodyMark.TOO_MANY_COILS, h.lastMark)
        assertEquals(BodyStage.Degraded, h.stage)
    }

    @Test
    fun `zero body length reports empty key`() {
        val h = host()
        inspect(h, 0, 4)
        assertFalse(h.state.resolved)
        assertEquals(BodyReason.BODY_ZERO, h.state.reason)
        assertEquals("curlbody-body-zero", h.state.messageKey)
        assertEquals("curlbody-advice-set-body", h.state.adviceKey)
        assertEquals(BodyMark.BODY_ZERO, h.lastMark)
        assertEquals(BodyStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero coil count reports empty key`() {
        val h = host()
        inspect(h, 100, 0)
        assertFalse(h.state.resolved)
        assertEquals(BodyReason.COIL_ZERO, h.state.reason)
        assertEquals("curlbody-coil-zero", h.state.messageKey)
        assertEquals("curlbody-advice-set-coil", h.state.adviceKey)
        assertEquals(BodyMark.COIL_ZERO, h.lastMark)
        assertEquals(BodyStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative body length fails`() {
        val h = host()
        inspect(h, -1, 4)
        assertEquals(BodyMark.INVALID, h.lastMark)
        assertEquals("curlbody-invalid-input", h.lastHint)
        assertEquals(BodyStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative coil count fails`() {
        val h = host()
        inspect(h, 100, -1)
        assertEquals(BodyStage.Failed, h.stage)
        assertEquals(BodyMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 100, 4)
        h.dispatch(BodyEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(BodyStage.Empty, h.stage)
        assertEquals(BodyMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total and ready`() {
        val h = host()
        inspect(h, 100, 4)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["extraCount"])
    }

    @Test
    fun `degraded and extra counters accumulate across inspects`() {
        val h = host()
        inspect(h, 100, 3)
        inspect(h, 3, 10)
        assertEquals(2, h.stats.degradedCount)
        assertEquals(1, h.stats.extraCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 100, 4)
        inspect(h, -3, 1)
        assertTrue(h.state.resolved)
        assertEquals(100, h.state.bodyLength)
        assertEquals(BodyStage.Failed, h.stage)
    }

    @Test
    fun `single coil wraps whole body`() {
        val h = host()
        inspect(h, 100, 1)
        assertEquals(100, h.state.perimeter)
        assertEquals(0, h.state.remainder)
        assertEquals(50, h.state.halfCoil)
        assertEquals(100, h.state.totalWound)
        assertFalse(h.state.needExtra)
        assertEquals(BodyStage.Ready, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 100, 4)
        inspect(h, 100, 3)
        h.dispatch(BodyEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
