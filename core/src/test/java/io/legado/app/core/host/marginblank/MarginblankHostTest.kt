package io.legado.app.core.host.marginblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 批注空态契约：无批注/页高为 0/锚点越界三类文案键、建议与非法入参逐条断言。
 */
class MarginblankHostTest {

    private val host = MarginblankHost()

    private fun input(
        noteCount: Int,
        pageHeight: Int,
        anchorY: Int = 0,
        anchorSeen: Boolean = false
    ) = MarginblankInput(
        noteCount = noteCount,
        pageHeight = pageHeight,
        anchorY = anchorY,
        anchorSeen = anchorSeen,
        nowMs = 4000L
    )

    @Test
    fun noNoteGivesNoNoteCopy() {
        val r = host.assemble(input(noteCount = 0, pageHeight = 400)) as MarginblankResult.Ready
        assertEquals(MarginblankKind.NO_NOTE, r.kind)
        assertEquals(MarginblankKey.KEY_NO_NOTE_TITLE, r.copyKey)
        assertEquals(MarginblankKey.KEY_NO_NOTE_SUGGEST, r.suggestionKey)
    }

    @Test
    fun zeroPageHeightGivesPageZeroCopy() {
        val r = host.assemble(input(noteCount = 3, pageHeight = 0)) as MarginblankResult.Ready
        assertEquals(MarginblankKind.PAGE_ZERO, r.kind)
        assertEquals(MarginblankKey.KEY_PAGE_ZERO_TITLE, r.copyKey)
        assertEquals(MarginblankKey.KEY_PAGE_ZERO_SUGGEST, r.suggestionKey)
    }

    @Test
    fun negativeAnchorYIsOutOfBounds() {
        val r = host.assemble(input(noteCount = 3, pageHeight = 400, anchorY = -1, anchorSeen = true)) as MarginblankResult.Ready
        assertEquals(MarginblankKind.ANCHOR_OOB, r.kind)
        assertEquals(MarginblankKey.KEY_ANCHOR_OOB_TITLE, r.copyKey)
        assertEquals(MarginblankKey.KEY_ANCHOR_OOB_SUGGEST, r.suggestionKey)
    }

    @Test
    fun anchorYAtPageHeightIsOutOfBounds() {
        val r = host.assemble(input(noteCount = 3, pageHeight = 400, anchorY = 400, anchorSeen = true))
        assertTrue(r is MarginblankResult.Ready)
        assertEquals(MarginblankKind.ANCHOR_OOB, (r as MarginblankResult.Ready).kind)
    }

    @Test
    fun healthyStateIsNotBlank() {
        val r = host.assemble(input(noteCount = 3, pageHeight = 400, anchorY = 100, anchorSeen = true))
        assertTrue(r is MarginblankResult.Empty)
        assertEquals(MarginblankKey.KEY_NOT_BLANK, (r as MarginblankResult.Empty).reasonKey)
    }

    @Test
    fun negativeNoteCountFails() {
        val r = host.assemble(input(noteCount = -1, pageHeight = 400))
        assertTrue(r is MarginblankResult.Failed)
        assertEquals(MarginblankKey.CODE_COUNT_NEGATIVE, (r as MarginblankResult.Failed).code)
    }

    @Test
    fun negativePageHeightFails() {
        val r = host.assemble(input(noteCount = 3, pageHeight = -6))
        assertTrue(r is MarginblankResult.Failed)
        assertEquals(MarginblankKey.CODE_PAGE_NEGATIVE, (r as MarginblankResult.Failed).code)
    }

    @Test
    fun bothZeroDegradesWithCollisionReason() {
        val r = host.assemble(input(noteCount = 0, pageHeight = 0))
        assertTrue(r is MarginblankResult.Degraded)
        assertEquals(MarginblankKey.KEY_BOTH_EMPTY, (r as MarginblankResult.Degraded).copyKey)
        assertEquals(MarginblankKey.KEY_COLLISION, r.reasonKey)
    }

    @Test
    fun kindOfReadyReturnsItsKind() {
        val ready = host.assemble(input(noteCount = 0, pageHeight = 400))
        assertEquals(MarginblankKind.NO_NOTE, host.kindOf(ready))
    }

    @Test
    fun kindOfNonReadyIsNone() {
        val degraded = host.assemble(input(noteCount = 0, pageHeight = 0))
        val empty = host.assemble(input(noteCount = 3, pageHeight = 400, anchorY = 100, anchorSeen = true))
        assertEquals(MarginblankKind.NONE, host.kindOf(degraded))
        assertEquals(MarginblankKind.NONE, host.kindOf(empty))
    }

    @Test
    fun unseenAnchorNegativeYIsNotOutOfBounds() {
        val r = host.assemble(input(noteCount = 3, pageHeight = 400, anchorY = -1, anchorSeen = false))
        assertTrue(r is MarginblankResult.Empty)
    }

    @Test
    fun suggestionOfDegradedIsNoneAction() {
        val degraded = host.assemble(input(noteCount = 0, pageHeight = 0))
        assertEquals(MarginblankKey.KEY_ACTION_NONE, host.suggestionOf(degraded))
    }

    @Test
    fun suggestionOfReadyKeepsAction() {
        val ready = host.assemble(input(noteCount = 3, pageHeight = 0))
        assertEquals(MarginblankKey.KEY_PAGE_ZERO_SUGGEST, host.suggestionOf(ready))
    }

    @Test
    fun anchorAtFirstRowIsHealthy() {
        val r = host.assemble(input(noteCount = 2, pageHeight = 400, anchorY = 0, anchorSeen = true))
        assertTrue(r is MarginblankResult.Empty)
    }

    @Test
    fun anchorAtLastRowIsHealthy() {
        val r = host.assemble(input(noteCount = 2, pageHeight = 400, anchorY = 399, anchorSeen = true))
        assertTrue(r is MarginblankResult.Empty)
    }

    @Test
    fun statsClassifyEachReadyKindAndMerge() {
        val noNote = host.assemble(input(noteCount = 0, pageHeight = 400))
        val pageZero = host.assemble(input(noteCount = 3, pageHeight = 0))
        val oob = host.assemble(input(noteCount = 3, pageHeight = 400, anchorY = -1, anchorSeen = true))
        val merged = MarginblankStats.merge(
            MarginblankStats.of(noNote),
            MarginblankStats.merge(MarginblankStats.of(pageZero), MarginblankStats.of(oob))
        )
        assertEquals(1, merged.noNoteCount)
        assertEquals(1, merged.pageZeroCount)
        assertEquals(1, merged.anchorOobCount)
        assertEquals(3, merged.total)
    }
}
