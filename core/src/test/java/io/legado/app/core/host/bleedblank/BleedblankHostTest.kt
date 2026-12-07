package io.legado.app.core.host.bleedblank

import io.legado.app.core.host.bleedblank.BlankEvent
import io.legado.app.core.host.bleedblank.BlankKind
import io.legado.app.core.host.bleedblank.BlankMark
import io.legado.app.core.host.bleedblank.BlankStage
import io.legado.app.core.host.bleedblank.BleedblankHost
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 空态判定单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BleedblankHostTest {

    @Test
    fun `fresh host starts empty with blank outcome`() {
        val h = BleedblankHost()
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("", h.outcome.key)
        assertEquals("", h.outcome.suggestion)
    }

    @Test
    fun `zero ink resolves to ink zero empty state`() {
        val h = BleedblankHost()
        h.dispatch(BlankEvent.Classify(0, 500, 5))
        assertEquals(BlankKind.InkZero, h.outcome.kind)
        assertEquals("blank.ink.zero", h.outcome.key)
        assertEquals("蘸墨后再落纸", h.outcome.suggestion)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.EMPTY, h.lastMark)
        assertEquals(1, h.stats.inkZeroCount)
    }

    @Test
    fun `negative absorbency resolves to illegal degraded state`() {
        val h = BleedblankHost()
        h.dispatch(BlankEvent.Classify(100, -1, 5))
        assertEquals(BlankKind.AbsorbencyIllegal, h.outcome.kind)
        assertEquals("blank.absorbency.illegal", h.outcome.key)
        assertEquals("更换吸水性已知的纸张", h.outcome.suggestion)
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(BlankMark.ILLEGAL, h.lastMark)
        assertEquals(1, h.stats.absorbencyIllegalCount)
    }

    @Test
    fun `absorbency above one thousand resolves to illegal`() {
        val h = BleedblankHost()
        h.dispatch(BlankEvent.Classify(100, 1001, 5))
        assertEquals(BlankKind.AbsorbencyIllegal, h.outcome.kind)
        assertEquals("blank.absorbency.illegal", h.outcome.key)
        assertEquals(1, h.stats.absorbencyIllegalCount)
    }

    @Test
    fun `zero radius resolves to radius zero empty state`() {
        val h = BleedblankHost()
        h.dispatch(BlankEvent.Classify(100, 500, 0))
        assertEquals(BlankKind.RadiusZero, h.outcome.kind)
        assertEquals("blank.radius.zero", h.outcome.key)
        assertEquals("墨量不足，渗化半径为零", h.outcome.suggestion)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.radiusZeroCount)
    }

    @Test
    fun `valid inputs resolve to normal ready state`() {
        val h = BleedblankHost()
        h.dispatch(BlankEvent.Classify(100, 500, 5))
        assertEquals(BlankKind.Normal, h.outcome.kind)
        assertEquals("blank.none", h.outcome.key)
        assertEquals("落墨正常", h.outcome.suggestion)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(1, h.stats.normalCount)
    }

    @Test
    fun `ink zero wins over illegal absorbency and zero radius`() {
        val h = BleedblankHost()
        h.dispatch(BlankEvent.Classify(0, -1, 0))
        assertEquals(BlankKind.InkZero, h.outcome.kind)
        assertEquals("blank.ink.zero", h.outcome.key)
        assertEquals(1, h.stats.inkZeroCount)
        assertEquals(0, h.stats.absorbencyIllegalCount)
        assertEquals(0, h.stats.radiusZeroCount)
    }

    @Test
    fun `absorbency at upper bound one thousand is legal`() {
        val h = BleedblankHost()
        h.dispatch(BlankEvent.Classify(100, 1000, 5))
        assertEquals(BlankKind.Normal, h.outcome.kind)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `absorbency at lower bound zero is legal`() {
        val h = BleedblankHost()
        h.dispatch(BlankEvent.Classify(100, 0, 5))
        assertEquals(BlankKind.Normal, h.outcome.kind)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `classify after failed is rejected and outcome unchanged`() {
        val h = BleedblankHost()
        h.dispatch(BlankEvent.Invalidate("坏数据"))
        h.dispatch(BlankEvent.Classify(100, 500, 5))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.REJECTED, h.lastMark)
    }

    @Test
    fun `invalidate moves host to failed with reason`() {
        val h = BleedblankHost()
        h.dispatch(BlankEvent.Invalidate("空态输入无法收口"))
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals("空态输入无法收口", h.reason)
    }

    @Test
    fun `reset returns to empty while event totals persist`() {
        val h = BleedblankHost()
        h.dispatch(BlankEvent.Classify(100, 500, 5))
        h.dispatch(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("", h.outcome.key)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `two ink zero classifications count twice`() {
        val h = BleedblankHost()
        h.dispatch(BlankEvent.Classify(0, 500, 5))
        h.dispatch(BlankEvent.Classify(0, 600, 6))
        assertEquals(2, h.stats.inkZeroCount)
    }

    @Test
    fun `radius zero suggestion names missing ink`() {
        val h = BleedblankHost()
        h.dispatch(BlankEvent.Classify(100, 500, 0))
        assertEquals("墨量不足，渗化半径为零", h.outcome.suggestion)
    }

    @Test
    fun `normal suggestion reports ink laid properly`() {
        val h = BleedblankHost()
        h.dispatch(BlankEvent.Classify(100, 500, 5))
        assertEquals("落墨正常", h.outcome.suggestion)
    }

    @Test
    fun `negative radius resolves to radius zero`() {
        val h = BleedblankHost()
        h.dispatch(BlankEvent.Classify(100, 500, -1))
        assertEquals(BlankKind.RadiusZero, h.outcome.kind)
        assertEquals("blank.radius.zero", h.outcome.key)
        assertEquals(1, h.stats.radiusZeroCount)
    }
}
