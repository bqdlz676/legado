package io.legado.app.core.host.shelfrosette

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 圆花饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfrosetteHostTest {

    @Test
    fun `fresh host starts empty with zero fullness and no off round`() {
        val h = ShelfrosetteHost()
        assertEquals(ShelfrosetteStage.Empty, h.stage)
        assertEquals(0f, h.state.fullness, 1e-4f)
        assertFalse(h.state.offRound)
        assertEquals(4, h.state.spec.petalCount)
        assertEquals(0f, h.state.spec.bossHeightMm, 1e-4f)
    }

    @Test
    fun `set petals seeds condition and lands ready`() {
        val h = ShelfrosetteHost()
        h.dispatch(ShelfrosetteEvent.SetPetals(12))
        assertEquals(ShelfrosetteStage.Ready, h.stage)
        assertEquals(12, h.state.spec.petalCount)
    }

    @Test
    fun `standard petals and boss compute fullness without off round`() {
        val h = ShelfrosetteHost()
        h.dispatch(ShelfrosetteEvent.SetPetals(12))
        h.dispatch(ShelfrosetteEvent.SetBoss(15f))
        // 12/24×0.5 + 15/30×0.5 = 0.25 + 0.25 = 0.5，12 为偶数不判失圆。
        assertEquals(0.5f, h.state.fullness, 1e-3f)
        assertFalse(h.state.offRound)
        assertEquals(ShelfrosetteStage.Ready, h.stage)
    }

    @Test
    fun `petals below four clamps to four and above twenty four clamps to twenty four`() {
        val h = ShelfrosetteHost()
        h.dispatch(ShelfrosetteEvent.SetPetals(-1))
        assertEquals(4, h.state.spec.petalCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfrosetteEvent.SetPetals(30))
        assertEquals(24, h.state.spec.petalCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `boss below zero clamps to zero and above thirty clamps to thirty`() {
        val h = ShelfrosetteHost()
        h.dispatch(ShelfrosetteEvent.SetPetals(12))
        h.dispatch(ShelfrosetteEvent.SetBoss(-2f))
        assertEquals(0f, h.state.spec.bossHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfrosetteEvent.SetBoss(40f))
        assertEquals(30f, h.state.spec.bossHeightMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `odd petals marks off round and degrades`() {
        val h = ShelfrosetteHost()
        h.dispatch(ShelfrosetteEvent.SetPetals(5))
        h.dispatch(ShelfrosetteEvent.SetBoss(15f))
        assertTrue(h.state.offRound)
        assertEquals(1, h.stats.offRoundCount)
        assertEquals(ShelfrosetteMark.OFF_ROUND, h.lastMark)
        assertEquals(ShelfrosetteStage.Degraded, h.stage)
    }

    @Test
    fun `petals four even does not off round`() {
        val h = ShelfrosetteHost()
        h.dispatch(ShelfrosetteEvent.SetPetals(4))
        assertFalse(h.state.offRound)
    }

    @Test
    fun `boss event reads back off round without double counting`() {
        val h = ShelfrosetteHost()
        h.dispatch(ShelfrosetteEvent.SetPetals(5))
        h.dispatch(ShelfrosetteEvent.SetBoss(15f))
        h.dispatch(ShelfrosetteEvent.SetBoss(16f))
        assertTrue(h.state.offRound)
        assertEquals(1, h.stats.offRoundCount)
        assertEquals(ShelfrosetteMark.PLAIN, h.lastMark)
    }

    @Test
    fun `fullness reaches one at full petals and full boss`() {
        val h = ShelfrosetteHost()
        h.dispatch(ShelfrosetteEvent.SetPetals(24))
        h.dispatch(ShelfrosetteEvent.SetBoss(30f))
        assertEquals(1f, h.state.fullness, 1e-4f)
        assertTrue(h.state.fullness <= 1f)
    }

    @Test
    fun `fullness stays within zero to one at bare extremes`() {
        val h = ShelfrosetteHost()
        h.dispatch(ShelfrosetteEvent.SetPetals(4))
        h.dispatch(ShelfrosetteEvent.SetBoss(0f))
        assertTrue(h.state.fullness >= 0f)
        assertTrue(h.state.fullness <= 1f)
    }

    @Test
    fun `repeating same petals and boss is idempotent`() {
        val h = ShelfrosetteHost()
        h.dispatch(ShelfrosetteEvent.SetPetals(12))
        h.dispatch(ShelfrosetteEvent.SetBoss(15f))
        h.dispatch(ShelfrosetteEvent.SetPetals(12))
        h.dispatch(ShelfrosetteEvent.SetBoss(15f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfrosetteMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.fullness, 1e-3f)
    }

    @Test
    fun `set boss before petals is rejected and stays empty`() {
        val h = ShelfrosetteHost()
        h.dispatch(ShelfrosetteEvent.SetBoss(15f))
        assertEquals(ShelfrosetteStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfrosetteMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan boss enters failed and later events are rejected`() {
        val h = ShelfrosetteHost()
        h.dispatch(ShelfrosetteEvent.SetPetals(12))
        h.dispatch(ShelfrosetteEvent.SetBoss(Float.NaN))
        assertEquals(ShelfrosetteStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfrosetteEvent.SetPetals(10))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfrosetteMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite boss enters failed`() {
        val h = ShelfrosetteHost()
        h.dispatch(ShelfrosetteEvent.SetPetals(12))
        h.dispatch(ShelfrosetteEvent.SetBoss(Float.POSITIVE_INFINITY))
        assertEquals(ShelfrosetteStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfrosetteHost()
        h.dispatch(ShelfrosetteEvent.SetPetals(12))
        h.dispatch(ShelfrosetteEvent.SetBoss(15f))
        h.dispatch(ShelfrosetteEvent.Reset)
        assertEquals(ShelfrosetteStage.Empty, h.stage)
        assertEquals(0f, h.state.fullness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ShelfrosetteHost()
        h.dispatch(ShelfrosetteEvent.SetPetals(-1))
        h.dispatch(ShelfrosetteEvent.SetPetals(12))
        assertEquals(ShelfrosetteStage.Degraded, h.stage)
        assertEquals(12, h.state.spec.petalCount)
    }

    @Test
    fun `clamped odd raw value lands even after clamp`() {
        val h = ShelfrosetteHost()
        // 原始 3 夹回下限 4（偶数），钳制归钳制、失圆归失圆，互不豁免。
        h.dispatch(ShelfrosetteEvent.SetPetals(3))
        assertEquals(4, h.state.spec.petalCount)
        assertFalse(h.state.offRound)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfrosetteHost()
        h.dispatch(ShelfrosetteEvent.SetPetals(-1))
        h.dispatch(ShelfrosetteEvent.SetPetals(-1))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfrosetteStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：花瓣数等于下限 4 不钳制，回读瓣数，不计 clamped。
    @Test
    fun `petals equal lower bound clamps neither`() {
        val h = ShelfrosetteHost()
        h.dispatch(ShelfrosetteEvent.SetPetals(4))
        assertEquals(4, h.state.spec.petalCount)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：凸起高度等于上限 30mm 不钳制，回读凸起，不计 clamped。
    @Test
    fun `boss equal upper bound clamps neither`() {
        val h = ShelfrosetteHost()
        h.dispatch(ShelfrosetteEvent.SetPetals(12))
        h.dispatch(ShelfrosetteEvent.SetBoss(30f))
        assertEquals(30f, h.state.spec.bossHeightMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
