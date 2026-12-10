package io.legado.app.core.host.dynastyslider

import io.legado.app.core.host.dynastyslider.DynastyBand
import io.legado.app.core.host.dynastyslider.SliderEvent
import io.legado.app.core.host.dynastyslider.SliderMark
import io.legado.app.core.host.dynastyslider.SliderStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 朝代滑条状态机单测：逐条对照派单 §3 判据，断言均为具体值——改坏行为即变红。
 */
class DynastySliderHostTest {

    private fun hostWith(vararg bands: DynastyBand): DynastySliderHost {
        val h = DynastySliderHost()
        h.dispatch(SliderEvent.DataReady(bands.toList()))
        return h
    }

    private fun band(id: String, start: Int?, end: Int?) = DynastyBand(id, id, start, end)

    @Test
    fun `offset below zero clamps to zero`() {
        val h = hostWith(band("a", 0, 100), band("b", 100, 200))
        h.dispatch(SliderEvent.Drag(-0.5f))
        assertEquals(0f, h.slider.offset, 1e-6f)
        assertEquals(SliderMark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `non finite drag delta rejected and keeps offset`() {
        val h = hostWith(band("a", 0, 100), band("b", 100, 200))
        val before = h.slider.offset
        h.dispatch(SliderEvent.Drag(Float.NaN))
        h.dispatch(SliderEvent.Drag(Float.POSITIVE_INFINITY))
        assertEquals(before, h.slider.offset, 1e-6f)
        assertEquals(SliderMark.INVALID, h.lastMark)
        assertEquals(2, h.stats.invalidCount)
    }

    @Test
    fun `non finite drag end velocity rejected and velocity untouched`() {
        val h = hostWith(band("a", 0, 100), band("b", 100, 200))
        h.dispatch(SliderEvent.DragEnd(Float.NaN))
        h.dispatch(SliderEvent.DragEnd(Float.POSITIVE_INFINITY))
        assertEquals(0f, h.slider.velocity, 1e-6f)
        assertEquals(SliderMark.INVALID, h.lastMark)
        assertEquals(2, h.stats.invalidCount)
    }

    @Test
    fun `offset above one clamps to one`() {
        val h = hostWith(band("a", 0, 100), band("b", 100, 200))
        h.dispatch(SliderEvent.Drag(2f))
        assertEquals(1f, h.slider.offset, 1e-6f)
        assertEquals(SliderMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `drag start marks dragging true`() {
        val h = hostWith(band("a", 0, 100))
        h.dispatch(SliderEvent.DragStart)
        assertTrue(h.slider.dragging)
    }

    @Test
    fun `drag end snaps to nearest band center`() {
        val h = hostWith(band("a", 100, 200), band("b", 300, 400))
        h.dispatch(SliderEvent.Drag(0.9f - h.slider.offset))
        h.dispatch(SliderEvent.DragEnd(0.1f))
        assertEquals(1, h.slider.snappedIndex)
    }

    @Test
    fun `tie distance picks earlier band`() {
        // 两带互不相交且留空档：a[0,50]、b[150,200]，offset 0.5 对应年份 100 落在两带
        // 区间之外，不会被「包含当前年份优先」分支命中，真正走 nearestCenter 等距比较；
        // 中心偏移 0.125 / 0.875 对 0.5 等距，严格小于才替换，靠前者 a 胜出。
        val h = hostWith(band("a", 0, 50), band("b", 150, 200))
        h.dispatch(SliderEvent.Drag(0.5f - h.slider.offset))
        h.dispatch(SliderEvent.DragEnd(0.1f))
        assertEquals(0, h.slider.snappedIndex)
    }

    @Test
    fun `inertia above threshold crosses one band`() {
        val h = hostWith(band("a", 0, 100), band("b", 100, 200), band("c", 200, 300))
        h.dispatch(SliderEvent.DragEnd(0.5f))
        assertEquals(1, h.slider.snappedIndex)
    }

    @Test
    fun `inertia below threshold does not cross band`() {
        val h = hostWith(band("a", 0, 100), band("b", 100, 200), band("c", 200, 300))
        h.dispatch(SliderEvent.DragEnd(0.2f))
        assertEquals(0, h.slider.snappedIndex)
    }

    @Test
    fun `inertia crosses at most three bands`() {
        // 0.6 衰减链条 a→b→c→d，最多跨 3 档，确切落点 index 3（d），不允许区间放宽。
        val h = hostWith(
            band("a", 0, 100), band("b", 100, 200), band("c", 200, 300),
            band("d", 300, 400), band("e", 400, 500),
        )
        h.dispatch(SliderEvent.DragEnd(3f))
        assertEquals(3, h.slider.snappedIndex)
    }

    @Test
    fun `inertia strong velocity does not overshoot last band`() {
        // 速度再大也受 MAX_INERTIA_STEPS=3 封顶：落点仍为 index 3，不越过末档 e（index 4）。
        val h = hostWith(
            band("a", 0, 100), band("b", 100, 200), band("c", 200, 300),
            band("d", 300, 400), band("e", 400, 500),
        )
        h.dispatch(SliderEvent.DragEnd(10f))
        assertEquals(3, h.slider.snappedIndex)
        assertTrue(h.slider.snappedIndex < h.eligibleBands.size)
    }

    @Test
    fun `missing year band excluded from snap but retained and counted skipped`() {
        val h = hostWith(band("a", 1, 100), band("b", null, null))
        assertEquals(2, h.bands.size)
        assertEquals(1, h.eligibleBands.size)
        h.dispatch(SliderEvent.DragEnd(0.1f))
        assertEquals(0, h.slider.snappedIndex)
        assertEquals(1, h.stats.skippedCount)
        assertEquals(SliderStage.Degraded, h.stage)
    }

    @Test
    fun `overlap bands stable sorted by start year`() {
        val h = hostWith(band("c", 300, 400), band("a", 100, 200), band("b", 200, 300))
        assertEquals(listOf("a", "b", "c"), h.eligibleBands.map { it.id })
    }

    @Test
    fun `equal start year keeps input order`() {
        val h = hostWith(band("x", 100, 150), band("y", 100, 200))
        assertEquals(listOf("x", "y"), h.eligibleBands.map { it.id })
    }

    @Test
    fun `snap picks first band containing current year`() {
        val h = hostWith(band("a", 0, 100), band("b", 100, 200))
        h.dispatch(SliderEvent.Drag(0.3f - h.slider.offset))
        h.dispatch(SliderEvent.DragEnd(0.1f))
        assertEquals(0, h.slider.snappedIndex)
    }

    @Test
    fun `snap to out of bounds index invalid and unchanged`() {
        val h = hostWith(band("a", 0, 100), band("b", 100, 200))
        val before = h.slider
        h.dispatch(SliderEvent.SnapTo(9))
        assertEquals(SliderMark.INVALID, h.lastMark)
        assertEquals(before.snappedIndex, h.slider.snappedIndex)
        assertEquals(before.offset, h.slider.offset, 1e-6f)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `snap to missing year band skipped and unchanged`() {
        val h = hostWith(band("a", 0, 100), band("b", null, null))
        val before = h.slider
        h.dispatch(SliderEvent.SnapTo(1))
        assertEquals(SliderMark.SKIPPED, h.lastMark)
        assertEquals(before.snappedIndex, h.slider.snappedIndex)
    }

    @Test
    fun `data ready empty is empty mixed missing degraded complete ready`() {
        val empty = DynastySliderHost()
        empty.dispatch(SliderEvent.DataReady(emptyList()))
        assertEquals(SliderStage.Empty, empty.stage)

        val degraded = hostWith(band("a", 0, 100), band("b", null, null))
        assertEquals(SliderStage.Degraded, degraded.stage)

        val ready = hostWith(band("a", 0, 100), band("b", 100, 200))
        assertEquals(SliderStage.Ready, ready.stage)
    }

    @Test
    fun `data missing with bands fails and carries reason`() {
        val h = hostWith(band("a", 0, 100))
        h.dispatch(SliderEvent.DataMissing("timeline source down"))
        assertEquals(SliderStage.Failed, h.stage)
        assertEquals("timeline source down", h.reason)
        assertFalse(h.slider.dragging)
    }

    @Test
    fun `accepted event increments success count and snapshot keys`() {
        val h = hostWith(band("a", 0, 100), band("b", 100, 200))
        h.dispatch(SliderEvent.DragEnd(0.1f))
        assertEquals(1, h.stats.successCount)
        val snap = h.stats.snapshot()
        assertEquals(
            setOf("eventTotal", "rejectedCount", "implicitOffCount", "clampedCount", "invalidCount", "successCount", "skippedCount"),
            snap.keys,
        )
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["implicitOffCount"])
    }

    @Test
    fun `data missing on empty host stays empty`() {
        val h = DynastySliderHost()
        h.dispatch(SliderEvent.DataMissing("source down"))
        assertEquals(SliderStage.Empty, h.stage)
        assertEquals("source down", h.reason)
        assertEquals(1, h.stats.eventTotal)
    }
}
