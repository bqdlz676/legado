package io.legado.app.core.syncquota.quota

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * 云端配额层单测（纯 JVM，只用 org.junit）。
 * 覆盖：0 配额禁用、限额内接受并回报余量、超限拒绝且台账不变、类型互不占用、非法入参拒绝。
 */
class QuotaLedgerTest {

    // —— 禁用与余量 ——

    @Test
    fun `empty ledger disables every kind with zero remaining`() {
        val ledger = QuotaLedger.empty()
        val verdict = ledger.grant(QuotaKind.Note, 1).second

        assertTrue(verdict is QuotaVerdict.RejectedDisabled)
        assertEquals(0, verdict.remaining)
        assertTrue((verdict as QuotaVerdict.RejectedDisabled).reason.isNotEmpty())
        assertEquals(QuotaKind.entries.size, ledger.remainingMap().size)
        assertTrue(ledger.remainingMap().values.all { it == 0 })
    }

    @Test
    fun `grant within limit accepted and tracks remaining`() {
        val ledger = QuotaLedger.configure(mapOf(QuotaKind.Bookmark to 10))

        val (afterFirst, first) = ledger.grant(QuotaKind.Bookmark, 4)
        assertTrue(first is QuotaVerdict.Accepted)
        assertEquals(4, (first as QuotaVerdict.Accepted).usedAfter)
        assertEquals(6, first.remaining)

        val (afterSecond, second) = afterFirst.grant(QuotaKind.Bookmark, 4)
        assertTrue(second is QuotaVerdict.Accepted)
        assertEquals(8, (second as QuotaVerdict.Accepted).usedAfter)
        assertEquals(2, second.remaining)
        assertEquals(8, afterSecond.budgetOf(QuotaKind.Bookmark).used)
    }

    @Test
    fun `over limit rejected and ledger unchanged`() {
        val ledger = QuotaLedger.configure(mapOf(QuotaKind.Bookmark to 10))
        val (afterFirst, _) = ledger.grant(QuotaKind.Bookmark, 6)

        val (afterReject, reject) = afterFirst.grant(QuotaKind.Bookmark, 5)
        assertTrue(reject is QuotaVerdict.RejectedOverLimit)
        assertEquals(4, reject.remaining)
        assertEquals(6, (reject as QuotaVerdict.RejectedOverLimit).used)
        assertTrue(reject.reason.isNotEmpty())
        assertEquals(6, afterReject.budgetOf(QuotaKind.Bookmark).used)
    }

    // —— 类型隔离 ——

    @Test
    fun `zero limit kind disabled while configured kind accepts`() {
        val ledger = QuotaLedger.configure(mapOf(QuotaKind.Bookmark to 5, QuotaKind.Note to 0))

        val note = ledger.grant(QuotaKind.Note, 1).second
        assertTrue(note is QuotaVerdict.RejectedDisabled)

        val book = ledger.grant(QuotaKind.Bookmark, 3).second
        assertTrue(book is QuotaVerdict.Accepted)
    }

    @Test
    fun `kinds do not share quota`() {
        val ledger = QuotaLedger.configure(
            mapOf(QuotaKind.Bookmark to 5, QuotaKind.Progress to 5),
        )
        val (afterBook, bookVerdict) = ledger.grant(QuotaKind.Bookmark, 5)
        assertTrue(bookVerdict is QuotaVerdict.Accepted)
        val (afterProgress, progressVerdict) = afterBook.grant(QuotaKind.Progress, 5)
        assertTrue(progressVerdict is QuotaVerdict.Accepted)

        assertEquals(0, afterProgress.remainingMap()[QuotaKind.Bookmark])
        assertEquals(0, afterProgress.remainingMap()[QuotaKind.Progress])
    }

    // —— 非法入参 ——

    @Test
    fun `non positive requested throws`() {
        val ledger = QuotaLedger.empty()
        assertThrows(IllegalArgumentException::class.java) {
            ledger.grant(QuotaKind.Bookmark, 0)
        }
    }

    @Test
    fun `negative limit throws at fresh`() {
        assertThrows(IllegalArgumentException::class.java) {
            QuotaBudget.fresh(QuotaKind.Note, -1)
        }
    }
}
