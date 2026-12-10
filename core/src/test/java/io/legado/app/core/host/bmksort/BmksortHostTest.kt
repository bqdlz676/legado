package io.legado.app.core.host.bmksort

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * BmksortHost 行为契约：只断言具体数值与具体分支，不用模糊断言。
 */
class BmksortHostTest {

    private val host = BmksortHost()

    @Test
    fun emptyListGivesEmptyState() {
        val r = host.sort(emptyList())
        assertTrue(r is BmksortResult.Empty)
        assertEquals("bmk.sort.empty", (r as BmksortResult.Empty).reasonKey)
    }

    @Test
    fun alreadySortedKeepsOrderAndReportsNoMove() {
        val r = host.sort(
            listOf(
                BmksortEntry(3, 1, 10),
                BmksortEntry(5, 1, 20),
                BmksortEntry(9, 2, 0)
            )
        )
        assertTrue(r is BmksortResult.Ready)
        val ready = r as BmksortResult.Ready
        assertEquals(listOf(3, 5, 9), ready.order)
        assertFalse(ready.wasUnsorted)
        assertEquals(0, ready.moved)
    }

    @Test
    fun unsortedIsReorderedByChapterThenOffset() {
        val r = host.sort(
            listOf(
                BmksortEntry(7, 2, 0),
                BmksortEntry(2, 1, 40),
                BmksortEntry(1, 1, 10)
            )
        ) as BmksortResult.Ready
        assertEquals(listOf(1, 2, 7), r.order)
        assertTrue(r.wasUnsorted)
        // moved 按原序与新序逐位不同计数：原 [7,2,1] → 新 [1,2,7]，中段 id2 同位未动，moved=2（Host:36-38）。
        assertEquals(2, r.moved)
    }

    @Test
    fun sameChapterOrdersByOffset() {
        val r = host.sort(
            listOf(
                BmksortEntry(10, 3, 99),
                BmksortEntry(11, 3, 1),
                BmksortEntry(12, 3, 50)
            )
        ) as BmksortResult.Ready
        assertEquals(listOf(11, 12, 10), r.order)
    }

    @Test
    fun duplicatePositionKeepsFirstAndListsRest() {
        val r = host.sort(
            listOf(
                BmksortEntry(4, 1, 5),
                BmksortEntry(6, 1, 5),
                BmksortEntry(8, 1, 6)
            )
        ) as BmksortResult.Ready
        assertEquals(listOf(4, 8), r.order)
        assertEquals(listOf(6), r.duplicates)
    }

    @Test
    fun threeDuplicatesAllReportedAscending() {
        val r = host.sort(
            listOf(
                BmksortEntry(30, 2, 2),
                BmksortEntry(10, 2, 2),
                BmksortEntry(20, 2, 2)
            )
        ) as BmksortResult.Ready
        assertEquals(listOf(30), r.order)
        assertEquals(listOf(10, 20), r.duplicates)
    }

    @Test
    fun negativeChapterIsRejected() {
        val r = host.sort(listOf(BmksortEntry(1, -1, 0)))
        assertTrue(r is BmksortResult.Failed)
        assertEquals(1, (r as BmksortResult.Failed).code)
    }

    @Test
    fun negativeOffsetIsRejected() {
        val r = host.sort(listOf(BmksortEntry(1, 0, -3)))
        assertTrue(r is BmksortResult.Failed)
        assertEquals("bmk.sort.illegal", (r as BmksortResult.Failed).reasonKey)
    }

    @Test
    fun negativeIdIsRejected() {
        val r = host.sort(listOf(BmksortEntry(-2, 0, 0)))
        assertTrue(r is BmksortResult.Failed)
    }

    @Test
    fun overLimitIsDegradedWithCulledCount() {
        val list = (0 until BmksortHost.MAX_ENTRIES + 5).map {
            BmksortEntry(it, it / 10, it % 10)
        }
        val r = host.sort(list)
        assertTrue(r is BmksortResult.Degraded)
        val d = r as BmksortResult.Degraded
        assertEquals(5, d.culled)
        assertEquals(BmksortHost.MAX_ENTRIES, d.order.size)
    }

    @Test
    fun exactLimitIsReady() {
        val list = (0 until BmksortHost.MAX_ENTRIES).map {
            BmksortEntry(it, it / 10, it % 10)
        }
        assertTrue(host.sort(list) is BmksortResult.Ready)
    }

    @Test
    fun sliceReturnsPageInSortedOrder() {
        val list = (0 until 5).map { BmksortEntry(it, 0, 5 - it) }
        assertEquals(listOf(4, 3), host.slice(list, 0, 2))
        assertEquals(listOf(0), host.slice(list, 2, 2))
        assertTrue(host.slice(list, 9, 2).isEmpty())
        assertEquals(3, host.pageCount(list, 2))
    }

    @Test
    fun singleEntryIsReadyWithoutMove() {
        val r = host.sort(listOf(BmksortEntry(1, 0, 0))) as BmksortResult.Ready
        assertEquals(listOf(1), r.order)
        assertEquals(0, r.moved)
        assertTrue(r.duplicates.isEmpty())
    }
}
