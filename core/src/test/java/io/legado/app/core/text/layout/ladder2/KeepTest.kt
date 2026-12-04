package io.legado.app.core.text.layout.ladder2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 标题挂底判定单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖⑩pushNext / freshPage / noKeep 三种标记正确；剩余行数 <0 归 0 标 clamped。
 */
class KeepTest {

    @Test
    fun `余量不足连带行数标 pushNext`() {
        // 改坏：余量不足未判推下页，即红。
        val heading = Level.of(1, 1.5f, 3, keepWithNextLinesRaw = 2)
        val decision = KeepDecision.keep(heading, linesLeftOnPageRaw = 1)
        assertEquals(KeepTag.PUSH_NEXT, decision.tag)
        assertFalse(decision.clamped)
    }

    @Test
    fun `余量为 0 标 freshPage`() {
        // 改坏：本页满未判自新页起，即红。
        val heading = Level.of(1, 1.5f, 3, keepWithNextLinesRaw = 2)
        val decision = KeepDecision.keep(heading, linesLeftOnPageRaw = 0)
        assertEquals(KeepTag.FRESH_PAGE, decision.tag)
    }

    @Test
    fun `连带行数为 0 标 noKeep 允许挂底`() {
        // 改坏：明确允许挂底未标 noKeep，即红。
        val heading = Level.of(1, 1.5f, 3, keepWithNextLinesRaw = 0)
        val decision = KeepDecision.keep(heading, linesLeftOnPageRaw = 1)
        assertEquals(KeepTag.NO_KEEP, decision.tag)
    }

    @Test
    fun `剩余行数为负归 0 标 clamped`() {
        // 改坏：负余量未归 0，或未标 clamped，即红。
        val heading = Level.of(1, 1.5f, 3, keepWithNextLinesRaw = 2)
        val decision = KeepDecision.keep(heading, linesLeftOnPageRaw = -4)
        assertTrue(decision.clamped)
        assertEquals(0, decision.linesLeftOnPage)
        assertEquals(KeepTag.FRESH_PAGE, decision.tag)
    }
}
