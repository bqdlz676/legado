package io.legado.app.core.host.shelfovolo

import io.legado.app.core.host.shelfovolo.OvoloSpec
import io.legado.app.core.host.shelfovolo.ShelfovoloEvent
import io.legado.app.core.host.shelfovolo.ShelfovoloHost
import io.legado.app.core.host.shelfovolo.ShelfovoloMark
import io.legado.app.core.host.shelfovolo.ShelfovoloStage
import io.legado.app.core.host.shelfovolo.ShelfovoloStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架凸圆线状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfovoloHostTest {

    @Test
    fun `fresh host starts empty with zero tension and no flatten`() {
        val h = ShelfovoloHost()
        assertEquals(ShelfovoloStage.Empty, h.stage)
        assertEquals(0f, h.state.tension, 1e-4f)
        assertFalse(h.state.flattened)
        assertEquals(2f, h.state.spec.ovoloHeightMm, 1e-4f)
        assertEquals(2f, h.state.spec.gapMm, 1e-4f)
    }

    @Test
    fun `set height seeds condition and lands ready`() {
        val h = ShelfovoloHost()
        h.dispatch(ShelfovoloEvent.SetHeight(6f))
        assertEquals(ShelfovoloStage.Ready, h.stage)
        assertEquals(6f, h.state.spec.ovoloHeightMm, 1e-4f)
    }

    @Test
    fun `gap blends into tension`() {
        val h = ShelfovoloHost()
        h.dispatch(ShelfovoloEvent.SetHeight(6f))
        h.dispatch(ShelfovoloEvent.SetGap(20f))
        assertEquals(0.32f, h.state.tension, 1e-4f)
    }

    @Test
    fun `height out of range clamps to bounds`() {
        val h = ShelfovoloHost()
        h.dispatch(ShelfovoloEvent.SetHeight(0f))
        assertEquals(2f, h.state.spec.ovoloHeightMm, 1e-4f)
        h.dispatch(ShelfovoloEvent.SetHeight(40f))
        assertEquals(30f, h.state.spec.ovoloHeightMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfovoloMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `gap out of range clamps to bounds`() {
        val h = ShelfovoloHost()
        h.dispatch(ShelfovoloEvent.SetHeight(6f))
        h.dispatch(ShelfovoloEvent.SetGap(0f))
        assertEquals(2f, h.state.spec.gapMm, 1e-4f)
        h.dispatch(ShelfovoloEvent.SetGap(50f))
        assertEquals(40f, h.state.spec.gapMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low height flags flattened and degrades`() {
        val h = ShelfovoloHost()
        h.dispatch(ShelfovoloEvent.SetHeight(3f))
        h.dispatch(ShelfovoloEvent.SetGap(20f))
        assertTrue(h.state.flattened)
        assertEquals(1, h.stats.flattenedCount)
        assertEquals(ShelfovoloMark.FLATTENED, h.lastMark)
        assertEquals(ShelfovoloStage.Degraded, h.stage)
    }

    @Test
    fun `set gap before height is rejected and stays empty`() {
        val h = ShelfovoloHost()
        h.dispatch(ShelfovoloEvent.SetGap(20f))
        assertEquals(ShelfovoloStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfovoloMark.REJECTED, h.lastMark)
        assertEquals(2f, h.state.spec.gapMm, 1e-4f)
    }

    @Test
    fun `repeating same height and gap is idempotent`() {
        val h = ShelfovoloHost()
        h.dispatch(ShelfovoloEvent.SetHeight(6f))
        h.dispatch(ShelfovoloEvent.SetGap(20f))
        h.dispatch(ShelfovoloEvent.SetHeight(6f))
        h.dispatch(ShelfovoloEvent.SetGap(20f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfovoloMark.IDEMPOTENT, h.lastMark)
        assertEquals(20f, h.state.spec.gapMm, 1e-4f)
    }

    @Test
    fun `resubmitting a clamped height still counts clamped not idempotent`() {
        val h = ShelfovoloHost()
        h.dispatch(ShelfovoloEvent.SetHeight(0f))
        h.dispatch(ShelfovoloEvent.SetHeight(0f))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `height exactly five does not flatten`() {
        val h = ShelfovoloHost()
        h.dispatch(ShelfovoloEvent.SetHeight(5f))
        h.dispatch(ShelfovoloEvent.SetGap(20f))
        assertFalse(h.state.flattened)
        assertEquals(0, h.stats.flattenedCount)
    }

    @Test
    fun `height just below five flattens`() {
        val h = ShelfovoloHost()
        h.dispatch(ShelfovoloEvent.SetHeight(4.99f))
        h.dispatch(ShelfovoloEvent.SetGap(20f))
        assertTrue(h.state.flattened)
    }

    @Test
    fun `max terms reach high tension without flatten`() {
        val h = ShelfovoloHost()
        h.dispatch(ShelfovoloEvent.SetHeight(30f))
        h.dispatch(ShelfovoloEvent.SetGap(2f))
        assertEquals(0.98f, h.state.tension, 1e-4f)
        assertFalse(h.state.flattened)
    }

    @Test
    fun `min terms keep minimal tension`() {
        val h = ShelfovoloHost()
        h.dispatch(ShelfovoloEvent.SetHeight(2f))
        h.dispatch(ShelfovoloEvent.SetGap(40f))
        assertEquals(0.04f, h.state.tension, 1e-4f)
        assertTrue(h.state.flattened)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfovoloHost()
        h.dispatch(ShelfovoloEvent.SetHeight(3f))
        h.dispatch(ShelfovoloEvent.SetGap(20f))
        h.dispatch(ShelfovoloEvent.Reset)
        assertEquals(ShelfovoloStage.Empty, h.stage)
        assertFalse(h.state.flattened)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfovoloHost()
        h.dispatch(ShelfovoloEvent.SetHeight(0f))
        h.dispatch(ShelfovoloEvent.SetHeight(0f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = ShelfovoloStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
        assertEquals(OvoloSpec(2f, 2f), h.state.spec)
    }

    @Test
    fun `non-finite height lands failed and later events are rejected`() {
        val h = ShelfovoloHost()
        h.dispatch(ShelfovoloEvent.SetHeight(Float.NaN))
        assertEquals(ShelfovoloStage.Failed, h.stage)
        assertEquals(ShelfovoloMark.INVALID, h.lastMark)
        assertNotNull(h.reason)
        h.dispatch(ShelfovoloEvent.SetHeight(6f))
        assertEquals(1, h.stats.rejectedCount)
    }

    // 主路径：凸圆高等于下限 2mm 不钳制，回读规格值，不计 clamped（压扁标记按在册闸门方向，不与 PLAIN 绑定）。
    @Test
    fun `height equal lower bound clamps neither`() {
        val h = ShelfovoloHost()
        h.dispatch(ShelfovoloEvent.SetHeight(2f))
        assertEquals(2f, h.state.spec.ovoloHeightMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：间距等于上限 40mm 不钳制，回读间距，不计 clamped。
    @Test
    fun `gap equal upper bound clamps neither`() {
        val h = ShelfovoloHost()
        h.dispatch(ShelfovoloEvent.SetHeight(6f))
        h.dispatch(ShelfovoloEvent.SetGap(40f))
        assertEquals(40f, h.state.spec.gapMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
