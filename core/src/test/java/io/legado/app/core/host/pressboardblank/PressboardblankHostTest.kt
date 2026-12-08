package io.legado.app.core.host.pressboardblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 纸模兜底纯 JVM 单测：六种脏值各落确定对象，断言不抛异常、不吐 null、安全值恒定。
 */
class PressboardblankHostTest {

    private fun host() = PressboardblankHost()

    private fun inspect(h: PressboardblankHost, w: Double, s: Double, m: Double, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(width = w, strip = s, mesh = m, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with safe constants`() {
        val h = host()
        assertFalse(h.state.handled)
        assertEquals(BlankKind.READY, h.state.kind)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(120, h.state.safeWidth)
        assertEquals(24, h.state.safeStrip)
        assertEquals(24, h.state.safeMesh)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `all nan falls back to constant`() {
        val h = host()
        inspect(h, Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BlankKind.ALL_NAN, h.state.kind)
        assertEquals(4, h.state.reasonCode)
        assertTrue(h.state.handled)
        assertEquals(120, h.state.safeWidth)
        assertEquals(24, h.state.safeStrip)
        assertEquals(24, h.state.safeMesh)
        assertTrue(h.state.rawSnapshot.contains("NaN"))
        assertEquals(BlankMark.ALL_NAN, h.lastMark)
        assertEquals(BlankStage.Fallback, h.stage)
        assertEquals(1, h.stats.allNanCount)
    }

    @Test
    fun `single nan also falls back`() {
        val h = host()
        inspect(h, Double.NaN, 24.0, 24.0)
        assertEquals(BlankKind.ALL_NAN, h.state.kind)
        assertTrue(h.state.handled)
        assertEquals(1, h.stats.allNanCount)
    }

    @Test
    fun `negative mesh falls back`() {
        val h = host()
        inspect(h, 120.0, 24.0, -1.0)
        assertEquals(BlankKind.NEG_MESH, h.state.kind)
        assertEquals(3, h.state.reasonCode)
        assertTrue(h.state.handled)
        assertEquals("pressboardblank-negative", h.state.messageKey)
        assertEquals(BlankStage.Fallback, h.stage)
        assertEquals(1, h.stats.negMeshCount)
    }

    @Test
    fun `negative width falls back to negative branch`() {
        val h = host()
        inspect(h, -2.0, 24.0, 24.0)
        assertEquals(BlankKind.NEG_MESH, h.state.kind)
        assertEquals(3, h.state.reasonCode)
        assertEquals(1, h.stats.negMeshCount)
    }

    @Test
    fun `negative strip falls back to negative branch`() {
        val h = host()
        inspect(h, 120.0, -3.0, 24.0)
        assertEquals(BlankKind.NEG_MESH, h.state.kind)
        assertEquals(BlankStage.Fallback, h.stage)
    }

    @Test
    fun `over max width falls back`() {
        val h = host()
        inspect(h, 2_000_000_000.0, 24.0, 24.0)
        assertEquals(BlankKind.OVER_MAX, h.state.kind)
        assertEquals(5, h.state.reasonCode)
        assertTrue(h.state.handled)
        assertEquals(BlankStage.Fallback, h.stage)
        assertEquals(1, h.stats.overMaxCount)
    }

    @Test
    fun `over max mesh falls back`() {
        val h = host()
        inspect(h, 120.0, 24.0, 3_000_000_000.0)
        assertEquals(BlankKind.OVER_MAX, h.state.kind)
        assertEquals(5, h.state.reasonCode)
        assertEquals(1, h.stats.overMaxCount)
    }

    @Test
    fun `all zero lands empty mold`() {
        val h = host()
        inspect(h, 0.0, 0.0, 0.0)
        assertEquals(BlankKind.EMPTY_MOLD, h.state.kind)
        assertEquals(1, h.state.reasonCode)
        assertTrue(h.state.handled)
        assertEquals("pressboardblank-empty-mold", h.state.messageKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyMoldCount)
    }

    @Test
    fun `zero strip falls back separately`() {
        val h = host()
        inspect(h, 120.0, 0.0, 24.0)
        assertEquals(BlankKind.ZERO_STRIP, h.state.kind)
        assertEquals(2, h.state.reasonCode)
        assertTrue(h.state.handled)
        assertEquals("pressboardblank-zero-strip", h.state.messageKey)
        assertEquals(BlankStage.Fallback, h.stage)
        assertEquals(1, h.stats.zeroStripCount)
    }

    @Test
    fun `under min width falls back`() {
        val h = host()
        inspect(h, 0.5, 24.0, 24.0)
        assertEquals(BlankKind.UNDER_MIN, h.state.kind)
        assertEquals(6, h.state.reasonCode)
        assertTrue(h.state.handled)
        assertEquals("pressboardblank-under-min", h.state.messageKey)
        assertEquals(BlankStage.Fallback, h.stage)
        assertEquals(1, h.stats.underMinCount)
    }

    @Test
    fun `under min mesh falls back`() {
        val h = host()
        inspect(h, 120.0, 24.0, 0.2)
        assertEquals(BlankKind.UNDER_MIN, h.state.kind)
        assertEquals(6, h.state.reasonCode)
        assertEquals(1, h.stats.underMinCount)
    }

    @Test
    fun `normal values pass through ready`() {
        val h = host()
        inspect(h, 120.0, 24.0, 24.0)
        assertEquals(BlankKind.READY, h.state.kind)
        assertEquals(0, h.state.reasonCode)
        assertFalse(h.state.handled)
        assertEquals(120, h.state.safeWidth)
        assertEquals(24, h.state.safeStrip)
        assertEquals(24, h.state.safeMesh)
        assertEquals("pressboardblank-ready", h.state.messageKey)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `every branch returns non null resolution`() {
        val cases = listOf(
            doubleArrayOf(0.0, 0.0, 0.0),
            doubleArrayOf(120.0, 0.0, 24.0),
            doubleArrayOf(120.0, 24.0, -1.0),
            doubleArrayOf(Double.NaN, Double.NaN, Double.NaN),
            doubleArrayOf(2_000_000_000.0, 24.0, 24.0),
            doubleArrayOf(0.5, 24.0, 24.0),
        )
        cases.forEach { c ->
            val h = host()
            inspect(h, c[0], c[1], c[2])
            assertNotNull(h.state)
            assertNotNull(h.state.rawSnapshot)
            assertTrue(h.state.safeWidth > 0)
            assertTrue(h.state.safeStrip > 0)
            assertTrue(h.state.safeMesh > 0)
        }
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 0.0, 0.0, 0.0)
        h.dispatch(BlankEvent.Reset)
        assertEquals(BlankKind.READY, h.state.kind)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.fallbackCount)
    }

    @Test
    fun `fallback counts accumulate by cause`() {
        val h = host()
        inspect(h, 0.0, 0.0, 0.0)
        inspect(h, 120.0, 0.0, 24.0)
        inspect(h, 120.0, 24.0, -1.0)
        assertEquals(3, h.stats.fallbackCount)
        assertEquals(1, h.stats.emptyMoldCount)
        assertEquals(1, h.stats.zeroStripCount)
        assertEquals(1, h.stats.negMeshCount)
    }

    @Test
    fun `same input yields same kind idempotently`() {
        val first = host()
        inspect(first, 120.0, 0.0, 24.0)
        val second = host()
        inspect(second, 120.0, 0.0, 24.0)
        assertEquals(first.state.kind, second.state.kind)
        assertEquals(first.state.safeStrip, second.state.safeStrip)
        assertEquals(first.state.rawSnapshot, second.state.rawSnapshot)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 120.0, 24.0, 24.0)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["fallbackCount"])
        assertEquals(0, snap["allNanCount"])
        assertEquals(0, snap["overMaxCount"])
        assertEquals(0, snap["underMinCount"])
    }

    @Test
    fun `width at lower bound passes through ready`() {
        val h = host()
        inspect(h, PressboardblankHost.MIN_VALUE, 24.0, 24.0)
        assertEquals(BlankKind.READY, h.state.kind)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `width at upper bound passes through ready`() {
        val h = host()
        inspect(h, PressboardblankHost.MAX_VALUE, 24.0, 24.0)
        assertEquals(BlankKind.READY, h.state.kind)
        assertEquals(BlankStage.Ready, h.stage)
    }
}
