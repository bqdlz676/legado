package io.legado.app.core.text.layout.readpos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 读书位置记账 / 取回 / 对比 / 统计单测。
 * 纯 JVM 夹具，不读资产、不联网、不依赖既有包。每条用例标注「改坏哪条规则会让它红」。
 */
class ReadPosLedgerTest {

    private fun slot(
        book: String,
        chapter: Int = 0,
        page: Int = 0,
        offset: Int = 0,
        stamp: Long = 1000L,
    ): Slot = Slot.of(book, chapter, page, offset, stamp)

    /** ① bookKey 空白判 invalid：没书号无法归属，记账跳过、不入册。 */
    @Test
    fun `blank bookKey is invalid and skipped by ledger`() {
        val stats = ReadPosStats()
        val result = Ledger.record(Ledger.EMPTY, Slot.of("  ", 0, 0, 0, 1000L), stats = stats)

        assertTrue(result.invalid)
        assertEquals(0, result.ledger.size)
        assertEquals(1, stats.snapshot().invalidCount)
    }

    /** ② chapterIndex <0 判 invalid：负章序是占位，不能归属到真章。 */
    @Test
    fun `negative chapterIndex is invalid and skipped`() {
        val stats = ReadPosStats()
        val result = Ledger.record(Ledger.EMPTY, slot("book", chapter = -1), stats = stats)

        assertTrue(result.invalid)
        assertEquals(0, result.ledger.size)
        assertEquals(1, stats.snapshot().invalidCount)
    }

    /** ③ pageIndex <0 标 noPage：只知章不知页仍是有效位置，入册可取回。 */
    @Test
    fun `negative pageIndex marks noPage but stays valid`() {
        val stats = ReadPosStats()
        val position = slot("book", chapter = 2, page = -1)

        assertFalse(position.invalid)
        assertTrue(position.noPage)

        val result = Ledger.record(Ledger.EMPTY, position, stats = stats)
        assertFalse(result.invalid)
        assertEquals(1, result.ledger.size)
        assertEquals(position, result.ledger.slotFor("book"))
        assertEquals(1, stats.snapshot().noPageCount)
    }

    /** ④ stampMs ≤0 归 0 并标 assumed：时间不可信，位置仍可用。 */
    @Test
    fun `nonpositive stampMs collapses to zero and marks assumed`() {
        val negative = Slot.of("book", 0, 0, 0, -5L)
        assertTrue(negative.assumed)
        assertEquals(0L, negative.stampMs)

        val zero = Slot.of("book", 0, 0, 0, 0L)
        assertTrue(zero.assumed)
        assertEquals(0L, zero.stampMs)
    }

    /** ⑤ 同书只留最新一条：旧条目被顶替标 replaced，台账仍只有一条。 */
    @Test
    fun `same book keeps only latest slot marked replaced`() {
        val stats = ReadPosStats()
        val first = slot("book", chapter = 1, page = 2, stamp = 1000L)
        val afterFirst = Ledger.record(Ledger.EMPTY, first, stats = stats).ledger

        val second = slot("book", chapter = 4, page = 9, stamp = 2000L)
        val result = Ledger.record(afterFirst, second, stats = stats)

        assertTrue(result.replaced)
        assertFalse(result.appended)
        assertEquals(1, result.ledger.size)
        assertEquals(second, result.ledger.slotFor("book"))
        assertEquals(1, stats.snapshot().replacedCount)
    }

    /** ⑥ 新 bookKey 追加：标 appended，入册顺序保持首次出现。 */
    @Test
    fun `new bookKey appends marked appended`() {
        val stats = ReadPosStats()
        val result = Ledger.record(Ledger.EMPTY, slot("book"), stats = stats)

        assertTrue(result.appended)
        assertEquals(1, result.ledger.size)
        assertEquals(1, stats.snapshot().appendedCount)
    }

    /** ⑦ 超上限淘汰 stampMs 最小者：标 evicted，淘汰条目回带且可数。 */
    @Test
    fun `over cap evicts smallest stampMs marked evicted`() {
        val stats = ReadPosStats()
        var ledger: Ledger = Ledger.EMPTY
        ledger = Ledger.record(ledger, slot("a", stamp = 3000L), cap = 3, stats = stats).ledger
        ledger = Ledger.record(ledger, slot("b", stamp = 1000L), cap = 3, stats = stats).ledger
        ledger = Ledger.record(ledger, slot("c", stamp = 2000L), cap = 3, stats = stats).ledger

        val result = Ledger.record(ledger, slot("d", stamp = 4000L), cap = 3, stats = stats)

        assertEquals(3, result.ledger.size)
        assertEquals(1, result.evictedSlots.size)
        assertEquals("b", result.evictedSlots.first().bookKey)
        assertNull(result.ledger.slotFor("b"))
        assertEquals(1, stats.snapshot().evictedCount)
        assertEquals(1, stats.snapshot().evictedBookCount)
    }

    /** ⑧ ledger 为 null 判 invalid：返空台账，不伪造在册条目。 */
    @Test
    fun `null ledger is invalid and returns empty ledger`() {
        val stats = ReadPosStats()
        val result = Ledger.record(null, slot("book"), stats = stats)

        assertTrue(result.invalid)
        assertEquals(0, result.ledger.size)
        assertEquals(Ledger.EMPTY, result.ledger)
        assertEquals(1, stats.snapshot().invalidCount)
    }

    /** ⑨ restore 命中标 hit；不存在标 miss 返 null；负页标 chapterOnly；零时间戳标 staleStamp。 */
    @Test
    fun `restore hits and misses with chapterOnly and staleStamp flags`() {
        val stats = ReadPosStats()
        var ledger: Ledger = Ledger.EMPTY
        ledger = Ledger.record(ledger, slot("novel", chapter = 1, page = 3, stamp = 5000L), stats = stats).ledger
        ledger = Ledger.record(ledger, slot("chapter-only", chapter = 2, page = -1), stats = stats).ledger
        ledger = Ledger.record(ledger, Slot.of("stale", 3, 1, 0, 0L), stats = stats).ledger

        val hit = Restore.restore(ledger, "novel", stats)
        assertTrue(hit.hit)
        assertFalse(hit.miss)
        assertFalse(hit.chapterOnly)
        assertFalse(hit.staleStamp)

        val miss = Restore.restore(ledger, "absent", stats)
        assertFalse(miss.hit)
        assertTrue(miss.miss)
        assertNull(miss.slot)

        val chapterOnly = Restore.restore(ledger, "chapter-only", stats)
        assertTrue(chapterOnly.hit)
        assertTrue(chapterOnly.chapterOnly)

        val stale = Restore.restore(ledger, "stale", stats)
        assertTrue(stale.hit)
        assertTrue(stale.staleStamp)

        val nullMiss = Restore.restore(null, "ghost", stats)
        assertTrue(nullMiss.miss)
        assertNull(nullMiss.slot)

        val snap = stats.snapshot()
        assertEquals(3, snap.hitCount)
        assertEquals(2, snap.missCount)
        assertEquals(1, snap.chapterOnlyCount)
        assertEquals(1, snap.staleStampCount)
    }

    /** ⑩ diff 四态：otherBook 返 null；sameSpot；sameChapter 给页差；otherChapter 给章差。 */
    @Test
    fun `diff resolves four relations with page and chapter distances`() {
        val stats = ReadPosStats()
        val anchor = slot("book", chapter = 1, page = 2)
        val sameSpot = slot("book", chapter = 1, page = 2)
        val sameChapter = slot("book", chapter = 1, page = 5)
        val otherChapter = slot("book", chapter = 4, page = 0)
        val otherBook = slot("other", chapter = 1, page = 2)

        assertNull(Diff.diff(anchor, otherBook, stats))

        val spot = requireNotNull(Diff.diff(anchor, sameSpot, stats)) { "同点差值应在场" }
        assertEquals(DiffRelation.SAME_SPOT, spot.relation)
        assertEquals(0, spot.pageDiff)
        assertEquals(0, spot.chapterDiff)

        val chapter = requireNotNull(Diff.diff(anchor, sameChapter, stats)) { "同章差值应在场" }
        assertEquals(DiffRelation.SAME_CHAPTER, chapter.relation)
        assertEquals(3, chapter.pageDiff)
        assertEquals(0, chapter.chapterDiff)

        val distant = requireNotNull(Diff.diff(anchor, otherChapter, stats)) { "跨章差值应在场" }
        assertEquals(DiffRelation.OTHER_CHAPTER, distant.relation)
        assertEquals(0, distant.pageDiff)
        assertEquals(3, distant.chapterDiff)

        val snap = stats.snapshot()
        assertEquals(1, snap.otherBookCount)
        assertEquals(1, snap.sameSpotCount)
        assertEquals(1, snap.sameChapterCount)
        assertEquals(1, snap.otherChapterCount)
    }

    /** ⑪ 统计快照与驱动输入一致：各归宿计数、均值条目数、淘汰书数逐项对账。 */
    @Test
    fun `snapshot counters match driven operations`() {
        val stats = ReadPosStats()
        var ledger: Ledger = Ledger.EMPTY

        ledger = Ledger.record(ledger, slot("x", stamp = 10L), stats = stats).ledger
        ledger = Ledger.record(ledger, Slot.of("y", 0, -1, 0, 0L), stats = stats).ledger
        ledger = Ledger.record(ledger, slot("x", stamp = 20L), stats = stats).ledger
        Ledger.record(ledger, Slot.of("", 0, 0, 0, 1L), stats = stats)

        Restore.restore(ledger, "x", stats)
        Restore.restore(ledger, "nope", stats)
        Diff.diff(slot("x", chapter = 0, page = 0), slot("x", chapter = 0, page = 4), stats)

        val snap = stats.snapshot()
        assertEquals(2, snap.entryCount)
        assertEquals(2, snap.appendedCount)
        assertEquals(1, snap.replacedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(1, snap.noPageCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.hitCount)
        assertEquals(1, snap.missCount)
        assertEquals(1, snap.sameChapterCount)
        assertEquals(0, snap.evictedCount)
        assertEquals(0, snap.evictedBookCount)
        // 采样条目数 1、2、2，均值 5/3；非法记录不采样。
        assertEquals(5.0 / 3.0, snap.averageEntries, 1e-9)
    }
}
