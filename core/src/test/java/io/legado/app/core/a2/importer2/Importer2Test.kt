package io.legado.app.core.a2.importer2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * importer2 对照实现纯 JVM 单测：分块续跑、失败回退点、重复书判定、画像分桶。
 *
 * 断言回源生产件口径：开跑游标在首块、回退点 -1；完成刷新连续回退点；失败游标留块重试；
 * 续跑跳过完成块计 assumed；签名精确命中判重复，题名作者归一化命中判疑似。
 */
class Importer2Test {

    private fun chunk(index: Int, size: Int = 10, content: String = "chunk-$index"): ImportChunk =
        ImportChunk(index, size, Importer.checksum(content.toByteArray()))

    /** 正常：新会话游标在首块，回退点 -1，状态全待跑。 */
    @Test
    fun startCursorZeroRollbackMinusOne() {
        val session = Importer.start("src-1", listOf(chunk(0), chunk(1)))
        assertEquals(0, session.cursor)
        assertEquals(-1, session.rollbackIndex)
        assertTrue(session.failedIndexes.isEmpty())
    }

    /** 正常：完成首块后游标推进到下一块。 */
    @Test
    fun markDoneAdvancesCursor() {
        val session = Importer.start("src-1", listOf(chunk(0), chunk(1)))
        val next = Importer.markDone(session, 0)
        assertEquals(1, next.cursor)
    }

    /** 正常：连续完成刷新回退点到最近连续完成块。 */
    @Test
    fun contiguousDoneUpdatesRollback() {
        val session = Importer.start("src-1", listOf(chunk(0), chunk(1), chunk(2)))
        val afterFirst = Importer.markDone(session, 0)
        val afterSecond = Importer.markDone(afterFirst, 1)
        assertEquals(1, afterSecond.rollbackIndex)
    }

    /** 非法：失败块入表，游标留在该块等待重试，回退点不前移。 */
    @Test
    fun failedRecordedCursorRetains() {
        val session = Importer.start("src-1", listOf(chunk(0), chunk(1)))
        val done = Importer.markDone(session, 0)
        val failed = Importer.markFailed(done, 1)
        assertEquals(1, failed.cursor)
        assertEquals(listOf(1), failed.failedIndexes)
        assertEquals(0, failed.rollbackIndex)
    }

    /** 边界：续跑把完成块转跳过，计 assumed，失败块不跳过。 */
    @Test
    fun resumeSkipsDoneAssumed() {
        val session = Importer.start("src-1", listOf(chunk(0), chunk(1)))
        val done = Importer.markDone(session, 0)
        val resumed = Importer.resume(done)
        assertEquals(ChunkState.SKIPPED, resumed.states[0])
        assertEquals(ChunkState.PENDING, resumed.states[1])
        assertEquals(1, resumed.cursor)
    }

    /** 正常：取下一个待跑块为首个 PENDING。 */
    @Test
    fun nextPendingReturnsFirstPending() {
        val session = Importer.start("src-1", listOf(chunk(0), chunk(1)))
        assertEquals(0, Importer.nextPending(session)?.index)
    }

    /** 正常：全部完成后 isComplete 成立，无待跑块。 */
    @Test
    fun completeWhenAllDone() {
        var session = Importer.start("src-1", listOf(chunk(0), chunk(1)))
        session = Importer.markDone(session, 0)
        session = Importer.markDone(session, 1)
        assertTrue(Importer.isComplete(session))
        assertNull(Importer.nextPending(session))
    }

    /** 边界：空源会话直接判完成，不抛越界。 */
    @Test
    fun emptySourceComplete() {
        val session = Importer.start("src-0", emptyList())
        assertTrue(Importer.isComplete(session))
        assertNull(Importer.nextPending(session))
    }

    /** 正常：同内容摘要确定，不同内容摘要不同。 */
    @Test
    fun checksumDeterministic() {
        assertEquals(Importer.checksum("abc".toByteArray()), Importer.checksum("abc".toByteArray()))
        assertFalse(Importer.checksum("abc".toByteArray()) == Importer.checksum("abd".toByteArray()))
    }

    /** 判定：签名精确命中判 DUPLICATE。 */
    @Test
    fun exactSignatureDuplicate() {
        val existing = listOf(BookIdentity("红楼", "雪芹", "sig-1"))
        val verdict = DuplicateChecker.check(BookIdentity("红楼梦", "曹雪芹", "sig-1"), existing)
        assertEquals(DuplicateVerdict.DUPLICATE, verdict)
    }

    /** 判定：题名作者归一化命中判 SIMILAR，签名不同不判重复。 */
    @Test
    fun normalizedTitleAuthorSimilar() {
        val existing = listOf(BookIdentity(" 三体 ", "刘慈欣", "sig-a"))
        val verdict = DuplicateChecker.check(BookIdentity("三体", " 刘慈欣 ", "sig-b"), existing)
        assertEquals(DuplicateVerdict.SIMILAR, verdict)
    }

    /** 正常：题名作者签名都不中判 NEW。 */
    @Test
    fun brandNewBook() {
        val existing = listOf(BookIdentity("旧书", "旧作者", "sig-x"))
        val verdict = DuplicateChecker.check(BookIdentity("新书", "新作者", "sig-y"), existing)
        assertEquals(DuplicateVerdict.NEW, verdict)
    }

    /** 边界：空题名不参与归一化疑似匹配，避免空对空误判。 */
    @Test
    fun blankIdentityNotSimilar() {
        val existing = listOf(BookIdentity("", "", "sig-z"))
        val verdict = DuplicateChecker.check(BookIdentity("", "", "sig-w"), existing)
        assertEquals(DuplicateVerdict.NEW, verdict)
    }

    /** 边界：块字节数超上限判 oversized（clamped 口径）。 */
    @Test
    fun oversizedChunkClamped() {
        assertTrue(Importer.isOversized(Importer.DEFAULT_CHUNK_BYTES_LIMIT + 1))
        assertFalse(Importer.isOversized(Importer.DEFAULT_CHUNK_BYTES_LIMIT))
    }

    /** 画像：会话与判重结论进记录器，完成/失败/跳过/重复分桶可快照对账，空记录器归零。 */
    @Test
    fun statsRecorderBuckets() {
        var session = Importer.start("src-1", listOf(chunk(0), chunk(1)))
        session = Importer.markDone(session, 0)
        session = Importer.markFailed(session, 1)
        val recorder = ImportStats.Recorder()
        recorder.recordSession(session)
        recorder.recordVerdict(DuplicateVerdict.DUPLICATE)
        val snap = recorder.snapshot()
        assertEquals(1, snap.chunksDone)
        assertEquals(1, snap.chunksFailed)
        assertEquals(1, snap.invalid)
        assertEquals(1, snap.duplicates)
        assertEquals(ImportStats.Snapshot.Empty, ImportStats.Recorder().snapshot())
    }
}
