package io.legado.app.core.host.doublank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态装配契约：三类空态互斥、文案键固定、降级保文字。
 */
class DoublankHostTest {

    private val host = DoublankHost()

    @Test
    fun noTextGivesPasteAction() {
        val r = host.assemble(DoublankInput(0, 0, 10)) as DoublankResult.Ready
        assertEquals("dou.blank.notext_title", r.titleKey)
        assertEquals("dou.blank.action_paste", r.actionKey)
        assertEquals(DoublankKind.NO_TEXT, r.kind)
    }

    @Test
    fun textWithoutMarkGivesStartAction() {
        val r = host.assemble(DoublankInput(40, 0, 10)) as DoublankResult.Ready
        assertEquals("dou.blank.nomark_title", r.titleKey)
        assertEquals("dou.blank.action_start", r.actionKey)
        assertEquals(DoublankKind.NO_MARK, r.kind)
    }

    @Test
    fun overLimitGivesTrimAction() {
        val r = host.assemble(DoublankInput(40, 11, 10)) as DoublankResult.Ready
        assertEquals("dou.blank.over_title", r.titleKey)
        assertEquals("dou.blank.action_trim", r.actionKey)
        assertEquals(DoublankKind.OVER_LIMIT, r.kind)
    }

    @Test
    fun normalInputIsNotBlank() {
        val r = host.assemble(DoublankInput(40, 3, 10))
        assertTrue(r is DoublankResult.Empty)
        assertEquals("dou.blank.not_blank", (r as DoublankResult.Empty).reasonKey)
    }

    @Test
    fun negativeTextFails() {
        val r = host.assemble(DoublankInput(-1, 0, 10))
        assertTrue(r is DoublankResult.Failed)
        assertEquals(1, (r as DoublankResult.Failed).code)
    }

    @Test
    fun negativeMarkFails() {
        assertTrue(host.assemble(DoublankInput(10, -2, 10)) is DoublankResult.Failed)
    }

    @Test
    fun zeroLimitSkipsOverCheck() {
        val r = host.assemble(DoublankInput(40, 5, 0))
        assertTrue(r is DoublankResult.Empty)
    }

    @Test
    fun textOnlyKeepsCopyButDegrades() {
        val r = host.textOnly(DoublankInput(0, 0, 10)) as DoublankResult.Degraded
        assertEquals("dou.blank.notext_title", r.titleKey)
    }

    @Test
    fun textOnlyKeepsFailure() {
        assertTrue(host.textOnly(DoublankInput(-1, 0, 10)) is DoublankResult.Failed)
    }

    @Test
    fun kindOfNonReadyIsNone() {
        assertEquals(DoublankKind.NONE, host.kindOf(host.assemble(DoublankInput(4, 1, 10))))
        assertEquals(DoublankKind.NONE, host.kindOf(host.assemble(DoublankInput(-1, 0, 10))))
    }

    @Test
    fun statsCountBlankKinds() {
        val s = DoublankStats.merge(
            DoublankStats.of(host.assemble(DoublankInput(0, 0, 10))),
            DoublankStats.of(host.assemble(DoublankInput(20, 0, 10)))
        )
        assertEquals(1, s.noTextCount)
        assertEquals(1, s.noMarkCount)
        assertEquals(2, s.blankTotal)
    }

    @Test
    fun suggestionFollowsBlankKind() {
        assertEquals("dou.blank.action_paste", host.suggestion(DoublankInput(0, 0, 10)))
        assertEquals("dou.blank.action_trim", host.suggestion(DoublankInput(20, 11, 10)))
        assertEquals("dou.blank.action_start", host.suggestion(DoublankInput(20, 0, 10)))
        assertEquals("dou.blank.action_none", host.suggestion(DoublankInput(20, 3, 10)))
    }

    @Test
    fun remainingCountsHeadroom() {
        assertEquals(7, host.remaining(DoublankInput(20, 3, 10)))
        assertEquals(-2, host.remaining(DoublankInput(20, 12, 10)))
    }

    @Test
    fun stateNamesFixed() {
        assertEquals("Ready", DoublankStats.stateOf(host.assemble(DoublankInput(0, 0, 10))))
        assertEquals("Empty", DoublankStats.stateOf(host.assemble(DoublankInput(9, 1, 10))))
    }
}
