package io.legado.app.core.host.shelfbroach

import io.legado.app.core.host.shelfbroach.ShelfbroachEvent
import io.legado.app.core.host.shelfbroach.ShelfbroachHost
import io.legado.app.core.host.shelfbroach.ShelfbroachMark
import io.legado.app.core.host.shelfbroach.ShelfbroachStage
import io.legado.app.core.host.shelfbroach.ShelfbroachStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架尖锥顶饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfbroachHostTest {

    private fun host(): ShelfbroachHost = ShelfbroachHost()

    @Test
    fun `angle below minimum clamped to thirty degrees`() {
        val h = host()
        h.dispatch(ShelfbroachEvent.SetAngle(20f))
        assertEquals(30f, h.state.spec.coneAngleDeg, 0f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfbroachMark.CLAMPED, h.lastMark)
        // 钳制置粘性降级 degraded=true（主件 ShelfbroachHost.kt:155），stage 落 Degraded（L243），不因只设锥角回 Empty。
        assertEquals(ShelfbroachStage.Degraded, h.stage)
    }

    @Test
    fun `angle above maximum clamped to one hundred twenty degrees`() {
        val h = host()
        h.dispatch(ShelfbroachEvent.SetAngle(150f))
        assertEquals(120f, h.state.spec.coneAngleDeg, 0f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `overhang before angle rejected`() {
        val h = host()
        h.dispatch(ShelfbroachEvent.SetOverhang(40f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfbroachMark.REJECTED, h.lastMark)
        assertEquals(ShelfbroachStage.Empty, h.stage)
    }

    @Test
    fun `overhang above maximum clamped to eighty millimeters`() {
        val h = host()
        h.dispatch(ShelfbroachEvent.SetAngle(60f))
        h.dispatch(ShelfbroachEvent.SetOverhang(90f))
        assertEquals(80f, h.state.spec.overhangMm, 0f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `overhang below minimum clamped to zero`() {
        val h = host()
        h.dispatch(ShelfbroachEvent.SetAngle(60f))
        h.dispatch(ShelfbroachEvent.SetOverhang(-10f))
        assertEquals(0f, h.state.spec.overhangMm, 0f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `sharpness reaches one at center angle and full overhang`() {
        val h = host()
        h.dispatch(ShelfbroachEvent.SetAngle(60f))
        h.dispatch(ShelfbroachEvent.SetOverhang(80f))
        assertEquals(1f, h.state.sharpness, 0f)
    }

    @Test
    fun `sharpness keeps angle part at zero overhang`() {
        val h = host()
        h.dispatch(ShelfbroachEvent.SetAngle(60f))
        h.dispatch(ShelfbroachEvent.SetOverhang(0f))
        assertEquals(0.6f, h.state.sharpness, 1e-6f)
    }

    @Test
    fun `fragile true when long overhang and narrow angle`() {
        val h = host()
        h.dispatch(ShelfbroachEvent.SetAngle(30f))
        h.dispatch(ShelfbroachEvent.SetOverhang(70f))
        assertTrue(h.state.fragile)
        assertEquals(1, h.stats.fragileCount)
        assertEquals(ShelfbroachMark.FRAGILE, h.lastMark)
        assertEquals(ShelfbroachStage.Degraded, h.stage)
    }

    @Test
    fun `fragile false when angle above forty five`() {
        val h = host()
        h.dispatch(ShelfbroachEvent.SetAngle(50f))
        h.dispatch(ShelfbroachEvent.SetOverhang(70f))
        assertFalse(h.state.fragile)
        assertEquals(0, h.stats.fragileCount)
    }

    @Test
    fun `fragile boundary equal values do not trigger`() {
        val h = host()
        h.dispatch(ShelfbroachEvent.SetAngle(45f))
        h.dispatch(ShelfbroachEvent.SetOverhang(60f))
        assertFalse(h.state.fragile)
        assertEquals(0, h.stats.fragileCount)
    }

    @Test
    fun `repeated same angle and overhang counted idempotent`() {
        val h = host()
        h.dispatch(ShelfbroachEvent.SetAngle(60f))
        h.dispatch(ShelfbroachEvent.SetOverhang(40f))
        h.dispatch(ShelfbroachEvent.SetOverhang(40f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfbroachMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `reset clears broach and returns empty`() {
        val h = host()
        h.dispatch(ShelfbroachEvent.SetAngle(30f))
        h.dispatch(ShelfbroachEvent.SetOverhang(70f))
        h.dispatch(ShelfbroachEvent.Reset)
        assertEquals(ShelfbroachStage.Empty, h.stage)
        assertEquals(30f, h.state.spec.coneAngleDeg, 0f)
        assertEquals(0f, h.state.spec.overhangMm, 0f)
        assertFalse(h.state.fragile)
    }

    @Test
    fun `ready stage for compliant spec`() {
        val h = host()
        h.dispatch(ShelfbroachEvent.SetAngle(60f))
        h.dispatch(ShelfbroachEvent.SetOverhang(40f))
        assertEquals(ShelfbroachStage.Ready, h.stage)
    }

    @Test
    fun `degraded stage persists after clamped input`() {
        val h = host()
        h.dispatch(ShelfbroachEvent.SetAngle(20f))
        h.dispatch(ShelfbroachEvent.SetOverhang(40f))
        assertEquals(ShelfbroachStage.Degraded, h.stage)
    }

    @Test
    fun `non finite angle fails`() {
        val h = host()
        h.dispatch(ShelfbroachEvent.SetAngle(Float.NaN))
        assertEquals(ShelfbroachStage.Failed, h.stage)
        assertNotNull(h.reason)
        assertEquals(ShelfbroachMark.INVALID, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(ShelfbroachEvent.SetAngle(20f))
        h.dispatch(ShelfbroachEvent.SetOverhang(70f))
        h.dispatch(ShelfbroachEvent.SetOverhang(70f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["fragileCount"])
        assertEquals(1, snap["idempotentCount"])
        val empty = ShelfbroachStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    // 主路径：锥角等于下限 30 度不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `angle equal lower bound clamps neither`() {
        val h = host()
        h.dispatch(ShelfbroachEvent.SetAngle(30f))
        assertEquals(30f, h.state.spec.coneAngleDeg, 0f)
        assertEquals(ShelfbroachMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：出挑长等于上限 80mm 不钳制，不计 clamped。
    @Test
    fun `overhang equal upper bound clamps neither`() {
        val h = host()
        h.dispatch(ShelfbroachEvent.SetAngle(60f))
        h.dispatch(ShelfbroachEvent.SetOverhang(80f))
        assertEquals(80f, h.state.spec.overhangMm, 0f)
        assertEquals(0, h.stats.clampedCount)
    }
}
