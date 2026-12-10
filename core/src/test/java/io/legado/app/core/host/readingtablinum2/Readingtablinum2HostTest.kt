package io.legado.app.core.host.readingtablinum2

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/**
 * 书斋状态机单测：逐条对照派单判据①–⑥，断言均为具体值——改坏行为即变红。
 */
class Readingtablinum2HostTest {

    private fun fresh(seed: TablinumSpec = TablinumSpec(shelfSlots = 5, lightLevel = 0.6f)) =
        Readingtablinum2Host(seed)

    @Test
    fun `fresh host starts bare with seed warmth`() {
        val h = fresh()
        assertEquals(TablinumStage.Bare, h.stage)
        assertEquals(0, h.state.volumes)
        assertEquals(0.6f, h.state.warmth, 1e-6f)
    }

    @Test
    fun `shelf slots outside one hundred twenty are clamped`() {
        val low = fresh(TablinumSpec(shelfSlots = 0, lightLevel = 0.5f))
        assertEquals(1, low.state.spec.shelfSlots)
        val high = fresh(TablinumSpec(shelfSlots = 121, lightLevel = 0.5f))
        assertEquals(120, high.state.spec.shelfSlots)
    }

    @Test
    fun `light outside zero one is clamped`() {
        val h = fresh()
        h.dispatch(TablinumEvent.SetLight(-0.2f))
        assertEquals(0f, h.state.spec.lightLevel, 1e-6f)
        h.dispatch(TablinumEvent.SetLight(1.3f))
        assertEquals(1f, h.state.spec.lightLevel, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(TablinumMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `place caps at slots and remove lands at zero`() {
        val h = fresh(TablinumSpec(shelfSlots = 3, lightLevel = 0.6f))
        h.dispatch(TablinumEvent.Place(5))
        // 判据③：+n 封顶到档数 3。
        assertEquals(3, h.state.volumes)
        assertEquals(TablinumMark.CLAMPED, h.lastMark)
        h.dispatch(TablinumEvent.Remove(5))
        // 判据③：-n 落地 0，不出负册数。
        assertEquals(0, h.state.volumes)
    }

    @Test
    fun `volumes reaching slots reaches full`() {
        val h = fresh(TablinumSpec(shelfSlots = 3, lightLevel = 0.6f))
        h.dispatch(TablinumEvent.Place(3))
        // 判据④：volumes >= shelfSlots 入 Full。
        assertEquals(3, h.state.volumes)
        assertEquals(TablinumStage.Full, h.stage)
        // lastMark 只记本次事件处置：Place 合规落地置 PLAIN；满架状态由 stage=Full 回读，fullCount 仍记一次。
        assertEquals(TablinumMark.PLAIN, h.lastMark)
        assertEquals(1, h.stats.fullCount)
    }

    @Test
    fun `repeated identical light is idempotent`() {
        val h = fresh()
        h.dispatch(TablinumEvent.SetLight(0.6f))
        h.dispatch(TablinumEvent.SetLight(0.6f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(TablinumMark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `four stages bare filling full shut are reachable`() {
        val h = fresh(TablinumSpec(shelfSlots = 5, lightLevel = 0.6f))
        assertEquals(TablinumStage.Bare, h.stage)
        h.dispatch(TablinumEvent.Place(1))
        assertEquals(TablinumStage.Filling, h.stage)
        h.dispatch(TablinumEvent.Place(4))
        assertEquals(TablinumStage.Full, h.stage)
        h.dispatch(TablinumEvent.Reset)
        assertEquals(TablinumStage.Shut, h.stage)
    }

    @Test
    fun `lower edge slot one light zero yields bare minimum`() {
        val h = fresh(TablinumSpec(shelfSlots = 1, lightLevel = 0f))
        assertEquals(1, h.state.spec.shelfSlots)
        assertEquals(0f, h.state.warmth, 1e-6f)
        assertEquals(0, h.state.volumes)
    }

    @Test
    fun `upper edge slot one hundred twenty light one stays within band`() {
        val h = fresh(TablinumSpec(shelfSlots = 120, lightLevel = 1f))
        assertEquals(120, h.state.spec.shelfSlots)
        assertEquals(1f, h.state.warmth, 1e-6f)
        h.dispatch(TablinumEvent.Place(120))
        assertEquals(TablinumStage.Full, h.stage)
    }

    @Test
    fun `non finite light enters invalid`() {
        val h = fresh()
        h.dispatch(TablinumEvent.SetLight(Float.NaN))
        assertEquals(TablinumMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `non positive place and remove are rejected`() {
        val h = fresh()
        h.dispatch(TablinumEvent.Place(0))
        h.dispatch(TablinumEvent.Place(-2))
        h.dispatch(TablinumEvent.Remove(0))
        h.dispatch(TablinumEvent.Remove(-1))
        assertEquals(4, h.stats.rejectedCount)
        assertEquals(TablinumMark.REJECTED, h.lastMark)
        assertEquals(0, h.state.volumes)
    }

    @Test
    fun `reset restores seed but keeps accumulated stats`() {
        val h = fresh()
        h.dispatch(TablinumEvent.Place(3))
        h.dispatch(TablinumEvent.SetLight(0.9f))
        h.dispatch(TablinumEvent.Reset)
        assertEquals(TablinumStage.Shut, h.stage)
        assertEquals(0, h.state.volumes)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `removing from full falls back to filling`() {
        val h = fresh(TablinumSpec(shelfSlots = 4, lightLevel = 0.6f))
        h.dispatch(TablinumEvent.Place(4))
        assertEquals(TablinumStage.Full, h.stage)
        h.dispatch(TablinumEvent.Remove(1))
        // 二阶影响：满架粘性随册数回落，下架后不再保持 Full。
        assertEquals(3, h.state.volumes)
        assertEquals(TablinumStage.Filling, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and merge is associative`() {
        val h = fresh()
        h.dispatch(TablinumEvent.SetLight(1.3f))
        h.dispatch(TablinumEvent.Place(6))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val a = Readingtablinum2Stats.Empty.bump("successCount").bump("clampedCount")
        val b = Readingtablinum2Stats.Empty.bump("successCount")
        val c = Readingtablinum2Stats.Empty.bump("idempotentCount")
        assertEquals(a.merge(b).merge(c), a.merge(b.merge(c)))
        assertEquals(a, Readingtablinum2Stats.Empty.merge(a))
        assertTrue(Readingtablinum2Stats.Empty.snapshot().values.all { it == 0 })
    }

    // 主路径：上架 + 调采光两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = fresh()
        h.dispatch(TablinumEvent.Place(2))
        h.dispatch(TablinumEvent.SetLight(0.8f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：档数 5 上架 2 册未触顶，册数 2、落 Filling，不计钳制。
    @Test
    fun `partial place stays filling without clamp`() {
        val h = fresh(TablinumSpec(shelfSlots = 5, lightLevel = 0.6f))
        h.dispatch(TablinumEvent.Place(2))
        assertEquals(2, h.state.volumes)
        assertEquals(TablinumStage.Filling, h.stage)
        assertEquals(0, h.stats.clampedCount)
    }
}
