package io.legado.app.core.host.bmkblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态装配契约：三类空态各自的文案键、动作键、插画种类，逐条断言。
 */
class BmkblankHostTest {

    private val host = BmkblankHost()

    @Test
    fun loadingWithZeroTotalGivesLoadingCopy() {
        val r = host.assemble(BmkblankInput(0, 0, true)) as BmkblankResult.Ready
        assertEquals("bmk.blank.loading_title", r.titleKey)
        assertEquals("bmk.blank.loading_body", r.bodyKey)
        assertEquals(BmkblankKind.LOADING, r.illustration)
    }

    @Test
    fun zeroTotalNotLoadingGivesEmptyCopy() {
        val r = host.assemble(BmkblankInput(0, 0, false)) as BmkblankResult.Ready
        assertEquals("bmk.blank.empty_title", r.titleKey)
        assertEquals("bmk.blank.action_add", r.actionKey)
        assertEquals(BmkblankKind.NO_BOOKMARK, r.illustration)
    }

    @Test
    fun totalPositiveButNoMatchGivesNomatchCopy() {
        val r = host.assemble(BmkblankInput(12, 0, false)) as BmkblankResult.Ready
        assertEquals("bmk.blank.nomatch_title", r.titleKey)
        assertEquals("bmk.blank.action_clear", r.actionKey)
        assertEquals(BmkblankKind.NO_MATCH, r.illustration)
    }

    @Test
    fun matchedPositiveIsNotBlank() {
        val r = host.assemble(BmkblankInput(5, 2, false))
        assertTrue(r is BmkblankResult.Empty)
        assertEquals("bmk.blank.not_blank", (r as BmkblankResult.Empty).reasonKey)
    }

    @Test
    fun negativeTotalFails() {
        val r = host.assemble(BmkblankInput(-1, 0, false))
        assertTrue(r is BmkblankResult.Failed)
        assertEquals(1, (r as BmkblankResult.Failed).code)
    }

    @Test
    fun negativeMatchedFails() {
        assertTrue(host.assemble(BmkblankInput(3, -2, false)) is BmkblankResult.Failed)
    }

    @Test
    fun matchedGreaterThanTotalFails() {
        val r = host.assemble(BmkblankInput(2, 9, false))
        assertTrue(r is BmkblankResult.Failed)
        assertEquals(2, (r as BmkblankResult.Failed).code)
    }

    @Test
    fun textOnlyDegradesReadyButKeepsCopy() {
        val r = host.assembleTextOnly(BmkblankInput(0, 0, false)) as BmkblankResult.Degraded
        assertEquals("bmk.blank.empty_title", r.titleKey)
        assertEquals("bmk.blank.no_illustration", r.reasonKey)
    }

    @Test
    fun textOnlyKeepsFailedAsIs() {
        assertTrue(host.assembleTextOnly(BmkblankInput(-1, 0, false)) is BmkblankResult.Failed)
    }

    @Test
    fun kindOfReadyReturnsIllustration() {
        // 依同件多数用例口径：matched>total 落 Failed；此处取总章数 3、匹配 0 的 Ready 无匹配夹具。
        val ready = host.assemble(BmkblankInput(3, 0, false)) as BmkblankResult.Ready
        assertEquals(BmkblankKind.NO_MATCH, host.kindOf(ready))
    }

    @Test
    fun kindOfNonReadyReturnsNone() {
        val r = host.assemble(BmkblankInput(4, 1, false))
        assertEquals(BmkblankKind.NONE, host.kindOf(r))
    }

    @Test
    fun statsClassifyEachKind() {
        val s = BmkblankStats.merge(
            BmkblankStats.of(host.assemble(BmkblankInput(0, 0, true))),
            BmkblankStats.of(host.assemble(BmkblankInput(3, 0, false)))
        )
        assertEquals(1, s.loadingCount)
        assertEquals(1, s.nomatchCount)
        assertEquals(2, s.total)
    }
}
