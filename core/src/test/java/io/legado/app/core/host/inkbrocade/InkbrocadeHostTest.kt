package io.legado.app.core.host.inkbrocade

import io.legado.app.core.host.inkbrocade.InkbrocadeEvent
import io.legado.app.core.host.inkbrocade.InkbrocadeHost
import io.legado.app.core.host.inkbrocade.InkbrocadeMark
import io.legado.app.core.host.inkbrocade.InkbrocadeStage
import io.legado.app.core.host.inkbrocade.InkbrocadeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨锦状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkbrocadeHostTest {

    @Test
    fun `fresh host starts empty with zero density`() {
        val h = InkbrocadeHost()
        assertEquals(InkbrocadeStage.Empty, h.stage)
        assertEquals(0f, h.state.repeatDensity, 1e-4f)
        assertEquals(0, h.state.spec.unitCount)
    }

    @Test
    fun `valid weave moves host to ready`() {
        val h = InkbrocadeHost()
        h.dispatch(InkbrocadeEvent.SetWeave("云锦"))
        assertEquals(InkbrocadeStage.Ready, h.stage)
        assertEquals("云锦", h.state.spec.weave)
    }

    @Test
    fun `unknown weave falls back to plain silk and degrades`() {
        val h = InkbrocadeHost()
        h.dispatch(InkbrocadeEvent.SetWeave("大红缎"))
        assertEquals("素织", h.state.spec.weave)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(InkbrocadeMark.INVALID, h.lastMark)
        assertEquals(InkbrocadeStage.Degraded, h.stage)
    }

    @Test
    fun `title length four yields one unit`() {
        val h = InkbrocadeHost()
        h.dispatch(InkbrocadeEvent.SetWeave("宋锦"))
        h.dispatch(InkbrocadeEvent.SetTitleLength(4))
        assertEquals(1, h.state.spec.unitCount)
        assertEquals(1f / 24f, h.state.repeatDensity, 1e-4f)
    }

    @Test
    fun `non positive title length rejects and keeps zero units`() {
        val h = InkbrocadeHost()
        h.dispatch(InkbrocadeEvent.SetWeave("蜀锦"))
        h.dispatch(InkbrocadeEvent.SetTitleLength(0))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkbrocadeMark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.unitCount)
        assertEquals(0f, h.state.repeatDensity, 1e-4f)
    }

    @Test
    fun `unit count above twenty four is clamped`() {
        val h = InkbrocadeHost()
        h.dispatch(InkbrocadeEvent.SetWeave("云锦"))
        h.dispatch(InkbrocadeEvent.SetTitleLength(100))
        assertEquals(24, h.state.spec.unitCount)
        assertEquals(1f, h.state.repeatDensity, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkbrocadeMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `switching weave keeps existing unit count and records kept`() {
        val h = InkbrocadeHost()
        h.dispatch(InkbrocadeEvent.SetWeave("云锦"))
        h.dispatch(InkbrocadeEvent.SetTitleLength(8))
        h.dispatch(InkbrocadeEvent.SetWeave("宋锦"))
        assertEquals(2, h.state.spec.unitCount)
        assertEquals(1, h.stats.keptCount)
        assertEquals(InkbrocadeMark.KEPT, h.lastMark)
    }

    @Test
    fun `single character title yields one unit`() {
        val h = InkbrocadeHost()
        h.dispatch(InkbrocadeEvent.SetWeave("素织"))
        h.dispatch(InkbrocadeEvent.SetTitleLength(1))
        assertEquals(1, h.state.spec.unitCount)
    }

    @Test
    fun `all four whitelist weaves resolve as themselves`() {
        val h = InkbrocadeHost()
        for (kind in listOf("云锦", "宋锦", "蜀锦", "素织")) {
            h.dispatch(InkbrocadeEvent.SetWeave(kind))
            assertEquals(kind, h.state.spec.weave)
            assertEquals(InkbrocadeStage.Ready, h.stage)
        }
    }

    @Test
    fun `reset returns to empty and clears degraded`() {
        val h = InkbrocadeHost()
        h.dispatch(InkbrocadeEvent.SetWeave("花罗"))
        h.dispatch(InkbrocadeEvent.SetTitleLength(100))
        h.dispatch(InkbrocadeEvent.Reset)
        assertEquals(InkbrocadeStage.Empty, h.stage)
        assertEquals(0, h.state.spec.unitCount)
    }

    @Test
    fun `rejected non positive length after weave set still records rejection`() {
        val h = InkbrocadeHost()
        h.dispatch(InkbrocadeEvent.SetWeave("云锦"))
        h.dispatch(InkbrocadeEvent.SetTitleLength(-3))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0f, h.state.repeatDensity, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline is all zero`() {
        val h = InkbrocadeHost()
        h.dispatch(InkbrocadeEvent.SetWeave("云锦"))
        h.dispatch(InkbrocadeEvent.SetTitleLength(8))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        // 两事件均成功收口，onSetWeave、onSetTitleLength 各 +1 → successCount=2
        assertEquals(2, snap["successCount"])
        val emptySnap = InkbrocadeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `title length five yields two units`() {
        val h = InkbrocadeHost()
        h.dispatch(InkbrocadeEvent.SetWeave("宋锦"))
        h.dispatch(InkbrocadeEvent.SetTitleLength(5))
        assertEquals(2, h.state.spec.unitCount)
        assertEquals(2f / 24f, h.state.repeatDensity, 1e-4f)
    }

    @Test
    fun `reset after invalid weave clears mark and fallback weave`() {
        val h = InkbrocadeHost()
        h.dispatch(InkbrocadeEvent.SetWeave("花罗"))
        h.dispatch(InkbrocadeEvent.Reset)
        assertEquals(InkbrocadeStage.Empty, h.stage)
        assertEquals(InkbrocadeMark.PLAIN, h.lastMark)
        assertEquals("素织", h.state.spec.weave)
        assertEquals(0f, h.state.repeatDensity, 1e-4f)
    }
}
