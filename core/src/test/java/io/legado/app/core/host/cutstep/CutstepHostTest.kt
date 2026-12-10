package io.legado.app.core.host.cutstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阶梯切档纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CutstepHostTest {

    private fun host() = CutstepHost()

    private fun layout(h: CutstepHost, pages: Int, tiers: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Layout(totalPages = pages, tierCount = tiers, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with no tiers`() {
        val h = host()
        assertEquals(0, h.state.totalPages)
        assertEquals(0, h.state.tierCount)
        assertEquals(0, h.state.tiers.size)
        assertEquals(0, h.state.shallowCount)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `equal split gives four pages per tier`() {
        val h = host()
        layout(h, 12, 3)
        assertEquals(3, h.state.tiers.size)
        assertEquals(0, h.state.shallowCount)
        val first = h.state.tiers[0]
        assertEquals(1, first.startPage)
        assertEquals(4, first.endPage)
        assertEquals(4, first.depth)
        assertTrue(!first.shallow)
        assertEquals(5, h.state.tiers[1].startPage)
        assertEquals(8, h.state.tiers[1].endPage)
        assertEquals(9, h.state.tiers[2].startPage)
        assertEquals(12, h.state.tiers[2].endPage)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `remainder adds one page to early tiers`() {
        val h = host()
        layout(h, 14, 3)
        assertEquals(5, h.state.tiers[0].depth)
        assertEquals(5, h.state.tiers[1].depth)
        assertEquals(4, h.state.tiers[2].depth)
        assertEquals(1, h.state.tiers[0].startPage)
        assertEquals(5, h.state.tiers[0].endPage)
        assertEquals(6, h.state.tiers[1].startPage)
        assertEquals(10, h.state.tiers[1].endPage)
        assertEquals(11, h.state.tiers[2].startPage)
        assertEquals(14, h.state.tiers[2].endPage)
    }

    @Test
    fun `shallow tiers are flagged and degraded`() {
        val h = host()
        layout(h, 5, 2)
        assertEquals(2, h.state.shallowCount)
        assertTrue(h.state.tiers[0].shallow)
        assertTrue(h.state.tiers[1].shallow)
        assertEquals(StepMark.SHALLOW, h.lastMark)
        assertEquals("step-shallow-tier", h.lastHint)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `zero pages lands empty with pages mark`() {
        val h = host()
        layout(h, 0, 3)
        assertEquals(0, h.state.tiers.size)
        assertEquals(StepMark.PAGES_ZERO, h.lastMark)
        assertEquals("step-no-pages", h.lastHint)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero tiers lands empty with tiers mark`() {
        val h = host()
        layout(h, 9, 0)
        assertEquals(0, h.state.tiers.size)
        assertEquals(StepMark.TIERS_ZERO, h.lastMark)
        assertEquals("step-no-tiers", h.lastHint)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative pages fails`() {
        val h = host()
        layout(h, -1, 2)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative tiers fails`() {
        val h = host()
        layout(h, 9, -2)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `single tier spans every page`() {
        val h = host()
        layout(h, 9, 1)
        assertEquals(1, h.state.tiers.size)
        val tier = h.state.tiers.first()
        assertEquals(1, tier.startPage)
        assertEquals(9, tier.endPage)
        assertEquals(9, tier.depth)
        assertTrue(!tier.shallow)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `depth exactly four is not shallow`() {
        val h = host()
        layout(h, 16, 4)
        assertEquals(0, h.state.shallowCount)
        for (tier in h.state.tiers) {
            assertEquals(4, tier.depth)
            assertTrue(!tier.shallow)
        }
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `segments stay contiguous and last ends at total`() {
        val h = host()
        layout(h, 20, 6)
        val sizes = h.state.tiers.map { it.depth }
        assertEquals(listOf(4, 4, 3, 3, 3, 3), sizes)
        assertEquals(1, h.state.tiers.first().startPage)
        assertEquals(20, h.state.tiers.last().endPage)
        for (i in 1 until h.state.tiers.size) {
            assertEquals(h.state.tiers[i - 1].endPage + 1, h.state.tiers[i].startPage)
        }
    }

    @Test
    fun `reset clears tiers and restores empty`() {
        val h = host()
        layout(h, 12, 3)
        h.dispatch(StepEvent.Reset)
        assertEquals(0, h.state.tiers.size)
        assertEquals(0, h.state.totalPages)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(StepMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        layout(h, 12, 3)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(3, snap["tierTotal"])
        assertEquals(12, snap["pageTotal"])
        assertEquals(0, snap["shallowCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `shallow counters accumulate across layouts`() {
        val h = host()
        layout(h, 5, 2)
        layout(h, 7, 2)
        // 5/2 分 3、2 两档（均 <MIN_DEPTH=4，2 个浅档）；7/2 分 4、3 两档（仅 3 浅，1 个），合计 3
        assertEquals(3, h.stats.shallowCount)
        // 依 KDoc（tierTotal=累计切出的档数）：两次布局 2+2=4，非当前档数。
        assertEquals(4, h.stats.tierTotal)
        assertEquals(12, h.stats.pageTotal)
    }

    @Test
    fun `one page in one tier is shallow`() {
        val h = host()
        layout(h, 1, 1)
        assertEquals(1, h.state.tiers.first().depth)
        assertTrue(h.state.tiers.first().shallow)
        assertEquals(1, h.state.shallowCount)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `failed layout keeps previous valid result`() {
        val h = host()
        layout(h, 12, 3)
        layout(h, -3, 1)
        assertEquals(12, h.state.totalPages)
        assertEquals(3, h.state.tierCount)
        assertEquals(StepStage.Failed, h.stage)
    }
}
