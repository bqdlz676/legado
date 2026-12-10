package io.legado.app.core.host.marginclash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 纵向冲突排布契约：重叠对数、外移距离、空态与非法入参逐条断言具体值。
 */
class MarginclashHostTest {

    private fun input(notes: List<MarginclashNote>, minGap: Int = 10) =
        MarginclashInput(notes = notes, minGap = minGap, nowMs = 3000L)

    @Test
    fun separatedNotesHaveNoPairAndNoShift() {
        val notes = listOf(
            MarginclashNote(id = 1, top = 0, height = 40),
            MarginclashNote(id = 2, top = 100, height = 40)
        )
        val r = host.arrange(input(notes)) as MarginclashResult.Ready
        assertEquals(0, r.overlapPairs)
        assertEquals(0, r.movedCount)
        assertEquals(0, r.maxShift)
    }

    @Test
    fun overlappingPairCountsOneAndPushesDownByGap() {
        val notes = listOf(
            MarginclashNote(id = 1, top = 0, height = 60),
            MarginclashNote(id = 2, top = 20, height = 40)
        )
        val r = host.arrange(input(notes)) as MarginclashResult.Ready
        assertEquals(1, r.overlapPairs)
        assertEquals(1, r.movedCount)
        assertEquals(50, r.maxShift)
        val moved = r.shifted.first()
        assertEquals(2, moved.id)
        assertEquals(20, moved.originalTop)
        assertEquals(70, moved.finalTop)
        assertEquals(50, moved.delta)
    }

    @Test
    fun touchingBoundaryIsNotOverlap() {
        val notes = listOf(
            MarginclashNote(id = 1, top = 0, height = 40),
            MarginclashNote(id = 2, top = 40, height = 40)
        )
        val r = host.arrange(input(notes)) as MarginclashResult.Ready
        assertEquals(0, r.overlapPairs)
    }

    @Test
    fun chainOfThreeProducesThreePairs() {
        val notes = listOf(
            MarginclashNote(id = 1, top = 0, height = 60),
            MarginclashNote(id = 2, top = 20, height = 40),
            MarginclashNote(id = 3, top = 50, height = 40)
        )
        val r = host.arrange(input(notes)) as MarginclashResult.Ready
        assertEquals(3, r.overlapPairs)
        // 贪心逐条下压（MarginclashHost.kt L104-105）：n2 delta=50，n3 先后撞 n1、n2 落到 120，delta=70，maxShift=70。
        assertEquals(70, r.maxShift)
    }

    @Test
    fun emptyNoteListIsEmpty() {
        val r = host.arrange(input(emptyList()))
        assertTrue(r is MarginclashResult.Empty)
        assertEquals(MarginclashKey.KEY_NOTE_EMPTY, (r as MarginclashResult.Empty).reasonKey)
    }

    @Test
    fun negativeMinGapFails() {
        val notes = listOf(MarginclashNote(id = 1, top = 0, height = 40))
        val r = host.arrange(input(notes, minGap = -1))
        assertTrue(r is MarginclashResult.Failed)
        assertEquals(MarginclashKey.CODE_GAP_NEGATIVE, (r as MarginclashResult.Failed).code)
    }

    @Test
    fun negativeTopFails() {
        val notes = listOf(MarginclashNote(id = 1, top = -4, height = 40))
        val r = host.arrange(input(notes))
        assertTrue(r is MarginclashResult.Failed)
        assertEquals(MarginclashKey.CODE_NOTE_NEGATIVE, (r as MarginclashResult.Failed).code)
    }

    @Test
    fun negativeHeightFails() {
        val notes = listOf(MarginclashNote(id = 1, top = 0, height = -8))
        val r = host.arrange(input(notes))
        assertTrue(r is MarginclashResult.Failed)
        assertEquals(MarginclashKey.CODE_NOTE_NEGATIVE, (r as MarginclashResult.Failed).code)
    }

    @Test
    fun duplicateIdFails() {
        val notes = listOf(
            MarginclashNote(id = 7, top = 0, height = 40),
            MarginclashNote(id = 7, top = 60, height = 40)
        )
        val r = host.arrange(input(notes))
        assertTrue(r is MarginclashResult.Failed)
        assertEquals(MarginclashKey.CODE_DUP_ID, (r as MarginclashResult.Failed).code)
    }

    @Test
    fun pairsOfReadyReportsOriginalPairCount() {
        val notes = listOf(
            MarginclashNote(id = 1, top = 0, height = 60),
            MarginclashNote(id = 2, top = 20, height = 40)
        )
        val ready = host.arrange(input(notes))
        assertEquals(1, host.pairsOf(ready))
        assertEquals(0, host.pairsOf(host.arrange(input(emptyList()))))
    }

    @Test
    fun statsRecordPairTotalAndShiftTotal() {
        val notes = listOf(
            MarginclashNote(id = 1, top = 0, height = 60),
            MarginclashNote(id = 2, top = 20, height = 40)
        )
        val ready = host.arrange(input(notes))
        val s = MarginclashStats.of(ready)
        assertEquals(1, s.pairTotal)
        assertEquals(1, s.shiftTotal)
        assertEquals(1, s.readyCount)
    }

    @Test
    fun overLimitNotesDegradeAndDropTail() {
        val notes = (0 until MarginclashKey.MAX_NOTES + 1).map {
            MarginclashNote(id = it, top = it * 200, height = 10)
        }
        val r = host.arrange(input(notes))
        assertTrue(r is MarginclashResult.Degraded)
        assertEquals(1, (r as MarginclashResult.Degraded).droppedCount)
        assertEquals(MarginclashKey.KEY_TOO_MANY, r.reasonKey)
    }

    @Test
    fun zeroMinGapStillStacksNotes() {
        val notes = listOf(
            MarginclashNote(id = 1, top = 0, height = 30),
            MarginclashNote(id = 2, top = 10, height = 30)
        )
        val r = host.arrange(input(notes, minGap = 0)) as MarginclashResult.Ready
        assertEquals(1, r.overlapPairs)
        assertEquals(20, r.maxShift)
    }

    @Test
    fun nonOverlapNoteKeepsOriginalTop() {
        val notes = listOf(
            MarginclashNote(id = 1, top = 0, height = 20),
            MarginclashNote(id = 2, top = 50, height = 20)
        )
        val r = host.arrange(input(notes)) as MarginclashResult.Ready
        assertEquals(0, r.shifted.size)
        assertEquals(0, r.maxShift)
    }

    @Test
    fun statsMergeAccumulatesCounters() {
        val one = host.arrange(
            listOf(
                MarginclashNote(id = 1, top = 0, height = 60),
                MarginclashNote(id = 2, top = 20, height = 40)
            ).let { input(it) }
        )
        val two = host.arrange(input(emptyList()))
        val merged = MarginclashStats.merge(MarginclashStats.of(one), MarginclashStats.of(two))
        assertEquals(1, merged.readyCount)
        assertEquals(1, merged.emptyCount)
        assertEquals(1, merged.pairTotal)
        assertEquals(2, merged.total)
    }

    private val host = MarginclashHost()
}
