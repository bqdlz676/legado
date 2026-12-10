package io.legado.app.core.host.sealblank

import io.legado.app.core.host.sealblank.BlankEvent
import io.legado.app.core.host.sealblank.BlankMark
import io.legado.app.core.host.sealblank.BlankStage
import io.legado.app.core.host.sealblank.BlankCase
import io.legado.app.core.host.sealblank.SealBlankHost
import io.legado.app.core.host.sealblank.SealBlankStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 无印章空态纯 JVM 单测：文案键与建议断言均为具体值——改坏行为即变红。
 */
class SealBlankHostTest {

    private val paper = 0xFFFFFFFF.toInt()

    private fun host() = SealBlankHost()

    private fun inspect(h: SealBlankHost, hasSeal: Boolean, side: Int, paper: Int, nowMs: Long = 1700000000000L) {
        h.dispatch(BlankEvent.Inspect(hasSeal = hasSeal, side = side, paper = paper, nowMs = nowMs))
    }

    @Test
    fun `fresh host starts empty with valid sentinel`() {
        val h = host()
        assertEquals(BlankCase.VALID, h.state.case)
        assertEquals("seal.present", h.state.key)
        assertFalse(h.state.recovered)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `no seal resolves to none blank`() {
        val h = host()
        inspect(h, hasSeal = false, side = 48, paper = paper)
        assertEquals(BlankCase.NONE, h.state.case)
        assertEquals("seal.blank.none", h.state.key)
        assertTrue(h.state.advice.isNotEmpty())
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.NONE, h.lastMark)
        assertEquals(1, h.stats.noneCount)
    }

    @Test
    fun `zero side resolves to zero size blank`() {
        val h = host()
        inspect(h, hasSeal = true, side = 0, paper = paper)
        assertEquals(BlankCase.ZERO_SIZE, h.state.case)
        assertEquals("seal.blank.zero_size", h.state.key)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.ZERO_SIZE, h.lastMark)
        assertEquals(1, h.stats.zeroSizeCount)
    }

    @Test
    fun `negative side resolves to zero size blank`() {
        val h = host()
        inspect(h, hasSeal = true, side = -3, paper = paper)
        assertEquals(BlankCase.ZERO_SIZE, h.state.case)
        // key 为文案键、advice 为中文建议；断言对象取 state.key。
        assertEquals("seal.blank.zero_size", h.state.key)
        assertEquals(1, h.stats.zeroSizeCount)
    }

    @Test
    fun `invalid paper resolves to invalid paper blank`() {
        val h = host()
        inspect(h, hasSeal = true, side = 48, paper = 0x00FFFFFF)
        assertEquals(BlankCase.INVALID_PAPER, h.state.case)
        assertEquals("seal.blank.invalid_paper", h.state.key)
        assertTrue(h.state.advice.isNotEmpty())
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.INVALID_PAPER, h.lastMark)
        assertEquals(1, h.stats.invalidPaperCount)
    }

    @Test
    fun `valid seal and paper resolve to ready`() {
        val h = host()
        inspect(h, hasSeal = true, side = 48, paper = paper)
        assertEquals(BlankCase.VALID, h.state.case)
        assertEquals("seal.present", h.state.key)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(BlankMark.PLAIN, h.lastMark)
        assertEquals(1, h.stats.validCount)
    }

    @Test
    fun `every blank advice carries non empty suggestion`() {
        val h1 = host()
        inspect(h1, hasSeal = false, side = 0, paper = paper)
        assertTrue(h1.state.advice.isNotEmpty())
        val h2 = host()
        inspect(h2, hasSeal = true, side = 0, paper = paper)
        assertTrue(h2.state.advice.isNotEmpty())
        val h3 = host()
        inspect(h3, hasSeal = true, side = 48, paper = 0x00FFFFFF)
        assertTrue(h3.state.advice.isNotEmpty())
    }

    @Test
    fun `oversized side is recovered and degrades`() {
        val h = host()
        inspect(h, hasSeal = true, side = 200, paper = paper)
        assertTrue(h.state.recovered)
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(BlankMark.RECOVERED, h.lastMark)
        assertEquals(1, h.stats.recoveredCount)
        assertEquals(1, h.stats.validCount)
    }

    @Test
    fun `none count accumulates across inspections`() {
        val h = host()
        inspect(h, hasSeal = false, side = 48, paper = paper)
        inspect(h, hasSeal = false, side = 48, paper = paper)
        assertEquals(2, h.stats.noneCount)
    }

    @Test
    fun `zero size count accumulates across inspections`() {
        val h = host()
        inspect(h, hasSeal = true, side = 0, paper = paper)
        inspect(h, hasSeal = true, side = -9, paper = paper)
        assertEquals(2, h.stats.zeroSizeCount)
    }

    @Test
    fun `invalid paper count accumulates across inspections`() {
        val h = host()
        inspect(h, hasSeal = true, side = 48, paper = 0x00FFFFFF)
        inspect(h, hasSeal = true, side = 12, paper = 0x00000000)
        assertEquals(2, h.stats.invalidPaperCount)
    }

    @Test
    fun `valid count accumulates across inspections`() {
        val h = host()
        inspect(h, hasSeal = true, side = 16, paper = paper)
        inspect(h, hasSeal = true, side = 96, paper = paper)
        assertEquals(2, h.stats.validCount)
    }

    @Test
    fun `reset restores empty sentinel`() {
        val h = host()
        inspect(h, hasSeal = false, side = 48, paper = paper)
        h.dispatch(BlankEvent.Reset)
        assertEquals(BlankCase.VALID, h.state.case)
        assertFalse(h.state.recovered)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        inspect(h, hasSeal = true, side = 48, paper = paper)
        inspect(h, hasSeal = false, side = 48, paper = paper)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["validCount"])
        assertEquals(1, snap["noneCount"])
        val emptySnap = SealBlankStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `event timestamp anchor is carried without system clock`() {
        val h = host()
        inspect(h, hasSeal = true, side = 48, paper = paper, nowMs = 1700111222333L)
        assertEquals(1700111222333L, h.lastEventMs)
    }

    @Test
    fun `valid case key matches whitelist entry verbatim`() {
        val h = host()
        inspect(h, hasSeal = true, side = 48, paper = paper)
        assertEquals(BlankCase.VALID.key, h.state.key)
        assertEquals(BlankCase.VALID.advice, h.state.advice)
    }
}
