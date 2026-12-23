package io.legado.app.core.host.shelfprothyrum2

import io.legado.app.core.host.shelfprothyrum2.Prothyrum2Spec
import io.legado.app.core.host.shelfprothyrum2.Shelfprothyrum2Event
import io.legado.app.core.host.shelfprothyrum2.ShelfProthyrum2Host
import io.legado.app.core.host.shelfprothyrum2.Shelfprothyrum2Mark
import io.legado.app.core.host.shelfprothyrum2.Shelfprothyrum2Stage
import io.legado.app.core.host.shelfprothyrum2.ShelfProthyrum2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 门廊状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 测试框架：org.junit 4（core 仅声明 junit:junit，未引入 kotlin-test）。
 */
class ShelfProthyrum2HostTest {

    @Test
    fun `fresh host starts empty with zero portal and not bare`() {
        val h = ShelfProthyrum2Host()
        assertEquals(Shelfprothyrum2Stage.Empty, h.stage)
        assertEquals(0f, h.state.portal, 1e-6f)
        assertFalse(h.state.bare)
    }

    @Test
    fun `set posts lands ready with configured posts`() {
        val h = ShelfProthyrum2Host()
        h.dispatch(Shelfprothyrum2Event.SetPosts(7))
        assertEquals(Shelfprothyrum2Stage.Ready, h.stage)
        assertEquals(7, h.state.spec.posts)
    }

    @Test
    fun `full ten posts and sixteen hundred canopy computes full portal`() {
        val h = ShelfProthyrum2Host()
        h.dispatch(Shelfprothyrum2Event.SetPosts(10))
        h.dispatch(Shelfprothyrum2Event.SetCanopy(1600))
        assertEquals(1f, h.state.portal, 1e-6f)
        assertEquals(Shelfprothyrum2Stage.Ready, h.stage)
    }

    @Test
    fun `low two posts and three hundred canopy computes minimal portal`() {
        val h = ShelfProthyrum2Host()
        h.dispatch(Shelfprothyrum2Event.SetPosts(2))
        h.dispatch(Shelfprothyrum2Event.SetCanopy(300))
        // 判据③下界：2/10×0.45 + 300/1600×0.55 ≈ 0.1931
        assertEquals(0.1931f, h.state.portal, 1e-3f)
    }

    @Test
    fun `mid six posts and nine hundred fifty canopy computes mid portal`() {
        val h = ShelfProthyrum2Host()
        h.dispatch(Shelfprothyrum2Event.SetPosts(6))
        h.dispatch(Shelfprothyrum2Event.SetCanopy(950))
        // 判据③中值：6/10×0.45 + 950/1600×0.55 ≈ 0.5966
        assertEquals(0.5966f, h.state.portal, 1e-3f)
    }

    @Test
    fun `posts below two and above ten both clamp`() {
        val h = ShelfProthyrum2Host()
        h.dispatch(Shelfprothyrum2Event.SetPosts(1))
        assertEquals(2, h.state.spec.posts)
        h.dispatch(Shelfprothyrum2Event.SetPosts(11))
        assertEquals(10, h.state.spec.posts)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Shelfprothyrum2Mark.CLAMPED, h.lastMark)
    }

    @Test
    fun `canopy below three hundred and above sixteen hundred both clamp`() {
        val h = ShelfProthyrum2Host()
        h.dispatch(Shelfprothyrum2Event.SetPosts(7))
        h.dispatch(Shelfprothyrum2Event.SetCanopy(200))
        assertEquals(300, h.state.spec.canopyMm)
        h.dispatch(Shelfprothyrum2Event.SetCanopy(2000))
        assertEquals(1600, h.state.spec.canopyMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `canopy below five hundred marks bare and counts`() {
        val h = ShelfProthyrum2Host()
        h.dispatch(Shelfprothyrum2Event.SetPosts(7))
        h.dispatch(Shelfprothyrum2Event.SetCanopy(450))
        assertTrue(h.state.bare)
        assertEquals(1, h.stats.bareCount)
        assertEquals(Shelfprothyrum2Stage.Degraded, h.stage)
        assertEquals(Shelfprothyrum2Mark.BARE, h.lastMark)
    }

    @Test
    fun `canopy at five hundred stays not bare`() {
        val h = ShelfProthyrum2Host()
        h.dispatch(Shelfprothyrum2Event.SetPosts(7))
        h.dispatch(Shelfprothyrum2Event.SetCanopy(500))
        assertFalse(h.state.bare)
        assertEquals(0, h.stats.bareCount)
    }

    @Test
    fun `canopy before posts is rejected and stays empty`() {
        val h = ShelfProthyrum2Host()
        h.dispatch(Shelfprothyrum2Event.SetCanopy(950))
        assertEquals(Shelfprothyrum2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Shelfprothyrum2Mark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.canopyMm)
    }

    @Test
    fun `posts alone does not mark bare`() {
        // 二阶守卫：首字段刚设、雨棚宽仍为默认值时，不得误判光秃。
        val h = ShelfProthyrum2Host()
        h.dispatch(Shelfprothyrum2Event.SetPosts(7))
        assertFalse(h.state.bare)
        assertEquals(0, h.stats.bareCount)
    }

    @Test
    fun `repeated same posts is idempotent and state unchanged`() {
        val h = ShelfProthyrum2Host()
        h.dispatch(Shelfprothyrum2Event.SetPosts(7))
        h.dispatch(Shelfprothyrum2Event.SetCanopy(950))
        val before = h.state.portal
        h.dispatch(Shelfprothyrum2Event.SetPosts(7))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfprothyrum2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.portal, 1e-6f)
        assertEquals(7, h.state.spec.posts)
    }

    @Test
    fun `repeated same canopy is idempotent`() {
        val h = ShelfProthyrum2Host()
        h.dispatch(Shelfprothyrum2Event.SetPosts(7))
        h.dispatch(Shelfprothyrum2Event.SetCanopy(950))
        h.dispatch(Shelfprothyrum2Event.SetCanopy(950))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(950, h.state.spec.canopyMm)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfProthyrum2Host()
        h.dispatch(Shelfprothyrum2Event.SetPosts(1))
        h.dispatch(Shelfprothyrum2Event.SetCanopy(2000))
        h.dispatch(Shelfprothyrum2Event.Reset)
        assertEquals(Shelfprothyrum2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.posts)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfProthyrum2Host()
        h.dispatch(Shelfprothyrum2Event.SetPosts(1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfProthyrum2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `clamped posts keeps degraded stage`() {
        val h = ShelfProthyrum2Host()
        h.dispatch(Shelfprothyrum2Event.SetPosts(11))
        assertEquals(Shelfprothyrum2Stage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `in range pair lands ready and counts success`() {
        val h = ShelfProthyrum2Host()
        h.dispatch(Shelfprothyrum2Event.SetPosts(7))
        h.dispatch(Shelfprothyrum2Event.SetCanopy(950))
        assertEquals(Shelfprothyrum2Stage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
        assertEquals(Shelfprothyrum2Mark.PLAIN, h.lastMark)
    }

    @Test
    fun `spec snapshot matches dispatched pair`() {
        val h = ShelfProthyrum2Host()
        h.dispatch(Shelfprothyrum2Event.SetPosts(9))
        h.dispatch(Shelfprothyrum2Event.SetCanopy(1200))
        assertEquals(Prothyrum2Spec(posts = 9, canopyMm = 1200), h.state.spec)
    }
}
