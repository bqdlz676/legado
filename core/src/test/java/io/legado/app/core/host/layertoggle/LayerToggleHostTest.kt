package io.legado.app.core.host.layertoggle

import io.legado.app.core.host.layertoggle.LayerEvent
import io.legado.app.core.host.layertoggle.LayerKind
import io.legado.app.core.host.layertoggle.LayerStage
import io.legado.app.core.host.layertoggle.LayerState
import io.legado.app.core.host.layertoggle.Mark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 图层开关状态机单测：逐条对照派单 §2 判据，断言均为具体值——改坏行为即变红。
 */
class LayerToggleHostTest {

    private fun host(maxVisible: Int = LayerToggleHost.MAX_VISIBLE) = LayerToggleHost(maxVisible)

    private fun LayerToggleHost.isVisible(kind: LayerKind): Boolean =
        snapshot.layers.first { it.id == kind }.visible

    @Test
    fun `initial snapshot shows default visible set terrain route label`() {
        val h = host()
        assertTrue(h.isVisible(LayerKind.TERRAIN))
        assertTrue(h.isVisible(LayerKind.ROUTE))
        assertTrue(h.isVisible(LayerKind.LABEL))
        assertFalse(h.isVisible(LayerKind.RIVER))
        assertFalse(h.isVisible(LayerKind.STAR))
        assertFalse(h.isVisible(LayerKind.PHENOLOGY))
        assertFalse(h.isVisible(LayerKind.TERRITORY))
        assertFalse(h.isVisible(LayerKind.TAG))
    }

    @Test
    fun `reset restores default visible set`() {
        val h = host()
        h.dispatch(LayerEvent.Toggle(LayerKind.RIVER))
        h.dispatch(LayerEvent.Toggle(LayerKind.TERRITORY))
        h.dispatch(LayerEvent.Reset)
        assertTrue(h.isVisible(LayerKind.TERRAIN))
        assertTrue(h.isVisible(LayerKind.ROUTE))
        assertTrue(h.isVisible(LayerKind.LABEL))
        assertFalse(h.isVisible(LayerKind.RIVER))
        assertFalse(h.isVisible(LayerKind.TERRITORY))
    }

    @Test
    fun `open hidden layer succeeds under cap`() {
        val h = host()
        h.dispatch(LayerEvent.Toggle(LayerKind.RIVER))
        assertTrue(h.isVisible(LayerKind.RIVER))
        assertEquals(Mark.PLAIN, h.lastMark)
    }

    @Test
    fun `open rejected when visible count reaches cap`() {
        // 构造上限 3：默认已可见 3 个，再开 RIVER 必须被拒，可见性不变。
        val h = host(maxVisible = 3)
        h.dispatch(LayerEvent.Toggle(LayerKind.RIVER))
        assertFalse(h.isVisible(LayerKind.RIVER))
        assertEquals(Mark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `star opens and implicitly closes terrain`() {
        val h = host()
        h.dispatch(LayerEvent.Toggle(LayerKind.STAR))
        assertTrue(h.isVisible(LayerKind.STAR))
        assertFalse(h.isVisible(LayerKind.TERRAIN))
        assertEquals(Mark.IMPLICIT_OFF, h.lastMark)
        assertEquals("STAR_HIDES_TERRAIN", h.lastHint)
        assertEquals(1, h.stats.implicitOffCount)
    }

    @Test
    fun `terrain opens and implicitly closes star`() {
        val h = host()
        h.dispatch(LayerEvent.Toggle(LayerKind.STAR))
        h.dispatch(LayerEvent.Toggle(LayerKind.TERRAIN))
        assertTrue(h.isVisible(LayerKind.TERRAIN))
        assertFalse(h.isVisible(LayerKind.STAR))
        assertEquals(Mark.IMPLICIT_OFF, h.lastMark)
        assertEquals("TERRAIN_HIDES_STAR", h.lastHint)
    }

    @Test
    fun `river and phenology mutex pair later opener wins`() {
        val h = host()
        h.dispatch(LayerEvent.Toggle(LayerKind.RIVER))
        h.dispatch(LayerEvent.Toggle(LayerKind.PHENOLOGY))
        assertTrue(h.isVisible(LayerKind.PHENOLOGY))
        assertFalse(h.isVisible(LayerKind.RIVER))
        assertEquals("PHENOLOGY_HIDES_RIVER", h.lastHint)
    }

    @Test
    fun `opacity tier above max clamps to three`() {
        val h = host()
        h.dispatch(LayerEvent.SetOpacity(LayerKind.STAR, 7))
        val star = h.snapshot.layers.first { it.id == LayerKind.STAR }
        assertEquals(3, star.opacityTier)
        assertTrue(star.visible)
        assertEquals(Mark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `opacity tier below min clamps to zero`() {
        val h = host()
        h.dispatch(LayerEvent.SetOpacity(LayerKind.ROUTE, -2))
        val route = h.snapshot.layers.first { it.id == LayerKind.ROUTE }
        assertEquals(0, route.opacityTier)
        assertFalse(route.visible)
        assertEquals(Mark.CLAMPED, h.lastMark)
    }

    @Test
    fun `tier zero hides layer and tier back up restores visible`() {
        val h = host()
        h.dispatch(LayerEvent.SetOpacity(LayerKind.ROUTE, 0))
        assertFalse(h.snapshot.layers.first { it.id == LayerKind.ROUTE }.visible)
        h.dispatch(LayerEvent.SetOpacity(LayerKind.ROUTE, 1))
        val route = h.snapshot.layers.first { it.id == LayerKind.ROUTE }
        assertTrue(route.visible)
        assertEquals(1, route.opacityTier)
    }

    @Test
    fun `focus follows operated layer and implicit closed partner is not focus`() {
        val h = host()
        h.dispatch(LayerEvent.Toggle(LayerKind.STAR))
        assertEquals(LayerKind.STAR, h.snapshot.focus)
        assertFalse(h.snapshot.focus == LayerKind.TERRAIN)
    }

    @Test
    fun `all invisible clears focus`() {
        val h = host()
        h.dispatch(LayerEvent.Toggle(LayerKind.TERRAIN))
        h.dispatch(LayerEvent.Toggle(LayerKind.ROUTE))
        h.dispatch(LayerEvent.Toggle(LayerKind.LABEL))
        assertNull(h.snapshot.focus)
    }

    @Test
    fun `set opacity zero on every default visible layer clears focus`() {
        // 调档路径（SetOpacity）置零与 Toggle 关闭路径同口径：全不可见时 focus 必须为 null。
        val h = host()
        h.dispatch(LayerEvent.SetOpacity(LayerKind.TERRAIN, 0))
        h.dispatch(LayerEvent.SetOpacity(LayerKind.ROUTE, 0))
        h.dispatch(LayerEvent.SetOpacity(LayerKind.LABEL, 0))
        assertTrue(h.snapshot.layers.none { it.visible })
        assertNull(h.snapshot.focus)
    }

    @Test
    fun `set opacity zero leaves focus on operated layer when others still visible`() {
        // 对照：仅隐去被操作图层、仍有其他可见图层时，focus 落被操作图层，不清空。
        val h = host()
        h.dispatch(LayerEvent.SetOpacity(LayerKind.TERRAIN, 0))
        assertFalse(h.isVisible(LayerKind.TERRAIN))
        assertEquals(LayerKind.TERRAIN, h.snapshot.focus)
    }

    @Test
    fun `toggle twice returns to original visibility`() {
        val h = host()
        val before = h.snapshot.layers.map { it.id to it.visible }.toMap()
        h.dispatch(LayerEvent.Toggle(LayerKind.RIVER))
        h.dispatch(LayerEvent.Toggle(LayerKind.RIVER))
        val after = h.snapshot.layers.map { it.id to it.visible }.toMap()
        assertEquals(before, after)
    }

    @Test
    fun `data ready full set is ready and subset is degraded`() {
        val full = LayerKind.values().map { LayerState(it, false, 0, it.ordinal) }
        val h1 = host()
        h1.dispatch(LayerEvent.DataReady(full))
        assertEquals(LayerStage.Ready, h1.stage)

        val h2 = host()
        h2.dispatch(LayerEvent.DataReady(full.take(3)))
        assertEquals(LayerStage.Degraded, h2.stage)
    }

    @Test
    fun `data missing with zero layers settles empty`() {
        val h = host()
        h.dispatch(LayerEvent.DataReady(emptyList()))
        h.dispatch(LayerEvent.DataMissing("cache flushed"))
        assertEquals(LayerStage.Empty, h.stage)
        assertEquals("cache flushed", h.reason)
    }

    @Test
    fun `data ready after missing restores ready stage`() {
        val h = host()
        val full = LayerKind.values().map { LayerState(it, false, 0, it.ordinal) }
        h.dispatch(LayerEvent.DataReady(full))
        h.dispatch(LayerEvent.DataMissing("source down"))
        assertEquals(LayerStage.Failed, h.stage)
        h.dispatch(LayerEvent.DataReady(full))
        assertEquals(LayerStage.Ready, h.stage)
        assertNull(h.reason)
    }

    @Test
    fun `event total increments per dispatched event`() {
        val h = host()
        h.dispatch(LayerEvent.Toggle(LayerKind.RIVER))
        h.dispatch(LayerEvent.Toggle(LayerKind.TERRITORY))
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `success count accumulates on accepted toggle`() {
        val h = host()
        h.dispatch(LayerEvent.Toggle(LayerKind.RIVER))
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `reset keeps accumulated implicit off tally`() {
        val h = host()
        h.dispatch(LayerEvent.Toggle(LayerKind.STAR))
        h.dispatch(LayerEvent.Reset)
        assertEquals(1, h.stats.implicitOffCount)
    }

    @Test
    fun `fresh host stats snapshot all zero`() {
        val snap = host().stats.snapshot()
        assertEquals(0, snap["eventTotal"])
        assertEquals(0, snap["successCount"])
        assertEquals(0, snap["rejectedCount"])
    }

    @Test
    fun `snapshot exposes stable six keys`() {
        val h = host()
        h.dispatch(LayerEvent.Toggle(LayerKind.RIVER))
        val snap = h.stats.snapshot()
        assertEquals(6, snap.size)
        assertTrue(snap.containsKey("clampedCount"))
        assertTrue(snap.containsKey("invalidCount"))
    }

    @Test
    fun `reset clears reason mark and focus`() {
        val h = host()
        h.dispatch(LayerEvent.Toggle(LayerKind.RIVER))
        h.dispatch(LayerEvent.Reset)
        assertNull(h.reason)
        assertEquals(Mark.PLAIN, h.lastMark)
        assertNull(h.snapshot.focus)
    }

    @Test
    fun `snapshot carries implicit off tally key`() {
        val h = host()
        h.dispatch(LayerEvent.Toggle(LayerKind.STAR))
        assertEquals(1, h.stats.snapshot()["implicitOffCount"])
    }

    @Test
    fun `data ready keeps visible focus`() {
        val h = host()
        h.dispatch(LayerEvent.Focus(LayerKind.ROUTE))
        val subset = LayerKind.values().filter { it == LayerKind.ROUTE }
            .map { LayerState(it, true, 2, it.ordinal) }
        h.dispatch(LayerEvent.DataReady(subset))
        assertEquals(LayerKind.ROUTE, h.snapshot.focus)
    }
}
