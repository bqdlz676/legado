package io.legado.app.core.host.shelfechinus

import io.legado.app.core.host.shelfechinus.ShelfechinusEvent
import io.legado.app.core.host.shelfechinus.ShelfechinusHost
import io.legado.app.core.host.shelfechinus.ShelfechinusMark
import io.legado.app.core.host.shelfechinus.ShelfechinusStage
import io.legado.app.core.host.shelfechinus.ShelfechinusStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卵形垫托状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfechinusHostTest {

    @Test
    fun `fresh host starts empty with zero bearing and no crack`() {
        val h = ShelfechinusHost()
        assertEquals(ShelfechinusStage.Empty, h.stage)
        assertEquals(0f, h.state.bearing, 1e-4f)
        assertFalse(h.state.cracked)
    }

    @Test
    fun `set petals seeds condition and leaves host non empty`() {
        val h = ShelfechinusHost()
        h.dispatch(ShelfechinusEvent.SetPetals(24))
        assertTrue(h.stage != ShelfechinusStage.Empty)
        assertEquals(24, h.state.spec.petalCount)
    }

    @Test
    fun `half petals and shallow bulge land ready without crack`() {
        val h = ShelfechinusHost()
        h.dispatch(ShelfechinusEvent.SetPetals(24))
        h.dispatch(ShelfechinusEvent.SetBulge(0.05f))
        // 24/48×0.4 + (1.5-0.05)/1.45×0.6 = 0.2 + 0.6 = 0.8；瓣数 24 不判开裂。
        assertEquals(0.8f, h.state.bearing, 1e-4f)
        assertFalse(h.state.cracked)
        assertEquals(ShelfechinusStage.Ready, h.stage)
    }

    @Test
    fun `bearing blends petal and bulge parts`() {
        val h = ShelfechinusHost()
        h.dispatch(ShelfechinusEvent.SetPetals(24))
        h.dispatch(ShelfechinusEvent.SetBulge(0.775f))
        // 24/48×0.4 + (1.5-0.775)/1.45×0.6 = 0.2 + 0.3 = 0.5。
        assertEquals(0.5f, h.state.bearing, 1e-4f)
    }

    @Test
    fun `petals below four clamp to four and count clamped`() {
        val h = ShelfechinusHost()
        h.dispatch(ShelfechinusEvent.SetPetals(-1))
        assertEquals(4, h.state.spec.petalCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfechinusMark.CLAMPED, h.lastMark)
        assertEquals(ShelfechinusStage.Degraded, h.stage)
    }

    @Test
    fun `petals above forty eight clamp to forty eight`() {
        val h = ShelfechinusHost()
        h.dispatch(ShelfechinusEvent.SetPetals(60))
        assertEquals(48, h.state.spec.petalCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `bulge below zero oh five clamps to zero oh five`() {
        val h = ShelfechinusHost()
        h.dispatch(ShelfechinusEvent.SetPetals(24))
        h.dispatch(ShelfechinusEvent.SetBulge(-1f))
        assertEquals(0.05f, h.state.spec.bulgeRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfechinusMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `bulge above one point five clamps to one point five`() {
        val h = ShelfechinusHost()
        h.dispatch(ShelfechinusEvent.SetPetals(24))
        h.dispatch(ShelfechinusEvent.SetBulge(2f))
        assertEquals(1.5f, h.state.spec.bulgeRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `twenty five petals are flagged cracked`() {
        val h = ShelfechinusHost()
        h.dispatch(ShelfechinusEvent.SetPetals(25))
        // 瓣数 25 > 24，判开裂。
        assertTrue(h.state.cracked)
        assertEquals(1, h.stats.crackedCount)
        assertEquals(ShelfechinusMark.CRACKED, h.lastMark)
        assertEquals(ShelfechinusStage.Degraded, h.stage)
    }

    @Test
    fun `bulge event keeps cracked mark without double count`() {
        val h = ShelfechinusHost()
        h.dispatch(ShelfechinusEvent.SetPetals(25))
        assertTrue(h.state.cracked)
        h.dispatch(ShelfechinusEvent.SetBulge(0.775f))
        assertTrue(h.state.cracked)
        assertEquals(1, h.stats.crackedCount)
    }

    @Test
    fun `twenty four petals do not crack`() {
        val h = ShelfechinusHost()
        h.dispatch(ShelfechinusEvent.SetPetals(24))
        // 瓣数 24 不满足 > 24，不判开裂。
        assertFalse(h.state.cracked)
        assertEquals(0, h.stats.crackedCount)
    }

    @Test
    fun `repeating same petals and bulge is idempotent`() {
        val h = ShelfechinusHost()
        h.dispatch(ShelfechinusEvent.SetPetals(24))
        h.dispatch(ShelfechinusEvent.SetBulge(0.775f))
        h.dispatch(ShelfechinusEvent.SetPetals(24))
        h.dispatch(ShelfechinusEvent.SetBulge(0.775f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfechinusMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.bearing, 1e-4f)
    }

    @Test
    fun `bulge before petals is rejected and stays empty`() {
        val h = ShelfechinusHost()
        h.dispatch(ShelfechinusEvent.SetBulge(0.8f))
        assertEquals(ShelfechinusStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfechinusMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite bulge enters failed and later events are rejected`() {
        val h = ShelfechinusHost()
        h.dispatch(ShelfechinusEvent.SetPetals(24))
        h.dispatch(ShelfechinusEvent.SetBulge(Float.NaN))
        assertEquals(ShelfechinusStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfechinusEvent.SetPetals(40))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfechinusMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite bulge enters failed`() {
        val h = ShelfechinusHost()
        h.dispatch(ShelfechinusEvent.SetPetals(24))
        h.dispatch(ShelfechinusEvent.SetBulge(Float.POSITIVE_INFINITY))
        assertEquals(ShelfechinusStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfechinusHost()
        h.dispatch(ShelfechinusEvent.SetPetals(24))
        h.dispatch(ShelfechinusEvent.SetBulge(0.775f))
        h.dispatch(ShelfechinusEvent.Reset)
        assertEquals(ShelfechinusStage.Empty, h.stage)
        assertEquals(0f, h.state.bearing, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfechinusHost()
        h.dispatch(ShelfechinusEvent.SetPetals(60))
        h.dispatch(ShelfechinusEvent.SetPetals(24))
        assertEquals(ShelfechinusStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfechinusHost()
        h.dispatch(ShelfechinusEvent.SetPetals(25))
        h.dispatch(ShelfechinusEvent.SetBulge(0.775f))
        h.dispatch(ShelfechinusEvent.SetBulge(0.775f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        // 旧 was 为旧主件行为，当前实现已修正：鼓凸分支只回读 cracked 标记、不重复累计开裂计数（主件 ShelfechinusHost.kt:185-190），crackedCount=1。
        assertEquals(1, snap["crackedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfechinusStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：瓣数等于下限 4 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `petals equal lower bound clamps neither`() {
        val h = ShelfechinusHost()
        h.dispatch(ShelfechinusEvent.SetPetals(4))
        assertEquals(4, h.state.spec.petalCount)
        assertEquals(ShelfechinusMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：鼓凸比等于上限 1.5 不钳制，不计 clamped。
    @Test
    fun `bulge equal upper bound clamps neither`() {
        val h = ShelfechinusHost()
        h.dispatch(ShelfechinusEvent.SetPetals(24))
        h.dispatch(ShelfechinusEvent.SetBulge(1.5f))
        assertEquals(1.5f, h.state.spec.bulgeRatio, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
