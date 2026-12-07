package io.legado.app.core.host.scaleblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 鳞纹空态装配纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ScaleblankHostTest {

    private fun host() = ScaleblankHost()

    private fun inspect(h: ScaleblankHost, width: Int, height: Int, diam: Int, depth: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(bodyWidth = width, bodyHeight = height, scaleDiameter = diam, pressDepth = depth, nowMs = nowMs))
    }

    @Test
    fun `initial face plain with empty keys`() {
        val h = host()
        assertEquals(BlankKind.NONE, h.state.kind)
        assertEquals("", h.state.copyKey)
        assertFalse(h.state.actionable)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `all positive parameters ready and actionable`() {
        val h = host()
        inspect(h, 100, 100, 30, 20)
        assertEquals(BlankKind.NONE, h.state.kind)
        assertEquals("scaleblank.ready", h.state.copyKey)
        assertTrue(h.state.actionable)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `zero diameter gives diameter blank face`() {
        val h = host()
        inspect(h, 100, 100, 0, 20)
        assertEquals(BlankKind.DIAM_ZERO, h.state.kind)
        assertEquals("scaleblank.diam_zero", h.state.copyKey)
        assertEquals("retry-set-diameter", h.state.retryHint)
        assertFalse(h.state.actionable)
        assertEquals(BlankMark.DIAM_ZERO, h.lastMark)
        assertEquals("blank-diam-zero", h.lastHint)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.diamZeroCount)
    }

    @Test
    fun `zero width gives body invalid face`() {
        val h = host()
        inspect(h, 0, 100, 30, 20)
        assertEquals(BlankKind.BODY_INVALID, h.state.kind)
        assertEquals("scaleblank.body_invalid", h.state.copyKey)
        assertEquals("retry-set-body", h.state.retryHint)
        assertEquals(BlankMark.BODY_INVALID, h.lastMark)
        assertEquals("blank-body-invalid", h.lastHint)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.bodyInvalidCount)
    }

    @Test
    fun `zero height gives body invalid face`() {
        val h = host()
        inspect(h, 100, 0, 30, 20)
        assertEquals(BlankKind.BODY_INVALID, h.state.kind)
        assertEquals("scaleblank.body_invalid", h.state.copyKey)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `zero depth gives depth blank face`() {
        val h = host()
        inspect(h, 100, 100, 30, 0)
        assertEquals(BlankKind.DEPTH_ZERO, h.state.kind)
        assertEquals("scaleblank.depth_zero", h.state.copyKey)
        assertEquals("retry-set-depth", h.state.retryHint)
        assertFalse(h.state.actionable)
        assertEquals(BlankMark.DEPTH_ZERO, h.lastMark)
        assertEquals("blank-depth-zero", h.lastHint)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.depthZeroCount)
    }

    @Test
    fun `negative width fails`() {
        val h = host()
        inspect(h, -1, 100, 30, 20)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative height fails`() {
        val h = host()
        inspect(h, 100, -2, 30, 20)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        inspect(h, 100, 100, -3, 20)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative depth fails`() {
        val h = host()
        inspect(h, 100, 100, 30, -4)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `diameter larger than body degrades`() {
        val h = host()
        inspect(h, 100, 100, 120, 20)
        assertEquals(BlankKind.OVERSIZE, h.state.kind)
        assertEquals("scaleblank.oversize", h.state.copyKey)
        assertEquals("retry-shrink-diameter", h.state.retryHint)
        assertFalse(h.state.actionable)
        assertEquals(BlankMark.OVERSIZE, h.lastMark)
        assertEquals("blank-oversize", h.lastHint)
        assertEquals(BlankStage.Degraded, h.stage)
    }

    @Test
    fun `diameter exceeding height degrades`() {
        val h = host()
        inspect(h, 100, 80, 90, 20)
        assertEquals(BlankKind.OVERSIZE, h.state.kind)
        assertEquals(BlankStage.Degraded, h.stage)
    }

    @Test
    fun `blank suggestions are non empty`() {
        val h = host()
        inspect(h, 100, 100, 0, 20)
        assertTrue(h.state.suggestion.isNotEmpty())
        inspect(h, 0, 100, 30, 20)
        assertTrue(h.state.suggestion.isNotEmpty())
        inspect(h, 100, 100, 30, 0)
        assertTrue(h.state.suggestion.isNotEmpty())
    }

    @Test
    fun `diameter zero takes precedence over body invalid`() {
        val h = host()
        inspect(h, 0, 0, 0, 20)
        assertEquals(BlankKind.DIAM_ZERO, h.state.kind)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `reset clears face and restores empty`() {
        val h = host()
        inspect(h, 100, 100, 30, 20)
        h.dispatch(BlankEvent.Reset)
        assertEquals(BlankKind.NONE, h.state.kind)
        assertEquals("", h.state.copyKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.PLAIN, h.lastMark)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        inspect(h, 100, 100, 30, 20)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["blankCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `failed inspect keeps previous valid face`() {
        val h = host()
        inspect(h, 100, 100, 30, 20)
        inspect(h, -3, 100, 30, 20)
        assertEquals(BlankKind.NONE, h.state.kind)
        assertEquals("scaleblank.ready", h.state.copyKey)
        assertEquals(BlankStage.Failed, h.stage)
    }
}
