package io.legado.app.ui.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ReadMarkMachine] 与 [ReadMarkState] 纯状态机单测。
 *
 * 覆盖：单条标记、重复标记幂等、批量全成功、批量部分失败清单、批量超限拒绝、空集合无变更、
 * 全已读态、失败集重试、标记不改排序、非法 id 拒绝、单条不存在拒绝、连续两批、同输入幂等、
 * 成功 / 跳过计数、可见区只标传入集、批量空白 id 入失败清单、批量全失败、重试集超限。
 * 每个 sealed 分支与每条拒绝码至少一条断言；本件不跑编译，红绿只认云端 CI；断言均为可失败断言。
 */
class ReadMarkMachineTest {

    private fun entry(id: String, time: Long, read: Boolean) =
        ReadMarkEntry(id = id, publishTime = time, isRead = read)

    private fun snapshot(ids: List<String>, readIds: Set<String> = emptySet()): List<ReadMarkEntry> =
        ids.mapIndexed { index, id ->
            entry(id, time = 1000L + index * 1000L, read = id in readIds)
        }

    @Test
    fun `mark single unread entry turns it read and counts one`() {
        val entries = snapshot(listOf("a", "b"))
        val result = ReadMarkMachine.apply(entries, ReadMarkEvent.MarkSingle("a"))

        val marked = result.state as ReadMarkState.Marked
        assertEquals(1, marked.markedCount)
        assertEquals(0, marked.skippedCount)
        assertTrue(result.entries[0].isRead)
        assertFalse(result.entries[1].isRead)
    }

    @Test
    fun `remarking already read entry produces no change`() {
        val entries = snapshot(listOf("a"), readIds = setOf("a"))
        val result = ReadMarkMachine.apply(entries, ReadMarkEvent.MarkSingle("a"))

        assertTrue(result.state is ReadMarkState.NoChange)
        assertEquals(entries, result.entries)
    }

    @Test
    fun `batch marks all passed entries successfully`() {
        val entries = snapshot(listOf("a", "b", "c"))
        val result = ReadMarkMachine.apply(entries, ReadMarkEvent.MarkVisible(listOf("a", "b")))

        val marked = result.state as ReadMarkState.Marked
        assertEquals(2, marked.markedCount)
        assertEquals(0, marked.skippedCount)
        assertTrue(result.entries[0].isRead)
        assertTrue(result.entries[1].isRead)
        assertFalse(result.entries[2].isRead)
    }

    @Test
    fun `batch partial failure lists failed ids without blocking others`() {
        val entries = snapshot(listOf("a", "b", "c"))
        val result = ReadMarkMachine.apply(
            entries,
            ReadMarkEvent.MarkVisible(listOf("a", "ghost", "b")),
        )

        val partial = result.state as ReadMarkState.BatchPartialFailure
        assertEquals(listOf("ghost"), partial.failedIds)
        assertEquals(1, partial.failures.size)
        assertEquals(ReadMarkRejectReason.UNKNOWN_ENTRY, partial.failures.first().reason)
        assertEquals(2, partial.successCount)
        assertTrue(result.entries[0].isRead)
        assertTrue(result.entries[1].isRead)
        assertFalse(result.entries[2].isRead)
    }

    @Test
    fun `batch over limit rejected and snapshot untouched`() {
        val entries = snapshot(listOf("a", "b"))
        val oversized = (1..ReadMarkLimits.MAX_BATCH_SIZE + 1).map { "id-$it" }
        val result = ReadMarkMachine.apply(entries, ReadMarkEvent.MarkVisible(oversized))

        val rejected = result.state as ReadMarkState.Rejected
        assertEquals(ReadMarkRejectReason.BATCH_LIMIT, rejected.reason)
        assertFalse(result.entries[0].isRead)
        assertFalse(result.entries[1].isRead)
        assertEquals(entries, result.entries)
    }

    @Test
    fun `empty collection returns no change`() {
        val entries = snapshot(listOf("a", "b"))

        val byVisible = ReadMarkMachine.apply(entries, ReadMarkEvent.MarkVisible(emptyList()))
        assertTrue(byVisible.state is ReadMarkState.NoChange)
        assertEquals(entries, byVisible.entries)

        val byRetry = ReadMarkMachine.apply(entries, ReadMarkEvent.RetryFailed(emptyList()))
        assertTrue(byRetry.state is ReadMarkState.NoChange)
        assertEquals(entries, byRetry.entries)
    }

    @Test
    fun `mark all read marks every entry preserving order and time`() {
        val entries = snapshot(listOf("a", "b", "c"), readIds = setOf("b"))
        val result = ReadMarkMachine.apply(entries, ReadMarkEvent.MarkAllRead)

        assertTrue(result.state is ReadMarkState.AllRead)
        assertTrue(result.entries.all { it.isRead })
        assertEquals(listOf("a", "b", "c"), result.entries.map { it.id })
        assertEquals(entries.map { it.publishTime }, result.entries.map { it.publishTime })
    }

    @Test
    fun `retry only failed set succeeds after missing entry arrives`() {
        val first = snapshot(listOf("a", "b"))
        val firstResult = ReadMarkMachine.apply(
            first,
            ReadMarkEvent.MarkVisible(listOf("a", "ghost")),
        )
        val partial = firstResult.state as ReadMarkState.BatchPartialFailure
        assertEquals(listOf("ghost"), partial.failedIds)
        assertEquals(1, partial.successCount)

        val refreshed = snapshot(listOf("a", "b", "ghost"), readIds = setOf("a"))
        val retry = ReadMarkMachine.apply(
            refreshed,
            ReadMarkEvent.RetryFailed(partial.failedIds),
        )

        val marked = retry.state as ReadMarkState.Marked
        assertEquals(1, marked.markedCount)
        assertTrue(retry.entries.first { it.id == "ghost" }.isRead)
    }

    @Test
    fun `marking does not change entry order`() {
        val entries = snapshot(listOf("x", "y", "z"))
        val result = ReadMarkMachine.apply(entries, ReadMarkEvent.MarkVisible(listOf("z", "x")))

        assertEquals(listOf("x", "y", "z"), result.entries.map { it.id })
        assertEquals(entries.map { it.publishTime }, result.entries.map { it.publishTime })
    }

    @Test
    fun `blank single id rejected`() {
        val entries = snapshot(listOf("a"))
        val result = ReadMarkMachine.apply(entries, ReadMarkEvent.MarkSingle("   "))

        val rejected = result.state as ReadMarkState.Rejected
        assertEquals(ReadMarkRejectReason.BLANK_ID, rejected.reason)
        assertEquals(entries, result.entries)
    }

    @Test
    fun `unknown single entry rejected`() {
        val entries = snapshot(listOf("a"))
        val result = ReadMarkMachine.apply(entries, ReadMarkEvent.MarkSingle("nope"))

        val rejected = result.state as ReadMarkState.Rejected
        assertEquals(ReadMarkRejectReason.UNKNOWN_ENTRY, rejected.reason)
        assertEquals(entries, result.entries)
    }

    @Test
    fun `two consecutive batches accumulate marks without touching leftovers`() {
        var entries = snapshot(listOf("a", "b", "c"))
        val first = ReadMarkMachine.apply(entries, ReadMarkEvent.MarkVisible(listOf("a")))
        entries = first.entries
        val second = ReadMarkMachine.apply(entries, ReadMarkEvent.MarkVisible(listOf("b")))

        val marked = second.state as ReadMarkState.Marked
        assertEquals(1, marked.markedCount)
        assertTrue(second.entries[0].isRead)
        assertTrue(second.entries[1].isRead)
        assertFalse(second.entries[2].isRead)
    }

    @Test
    fun `same input applied twice is idempotent`() {
        val entries = snapshot(listOf("a", "b"))
        val first = ReadMarkMachine.apply(entries, ReadMarkEvent.MarkVisible(listOf("a", "b")))
        val second = ReadMarkMachine.apply(first.entries, ReadMarkEvent.MarkVisible(listOf("a", "b")))

        assertTrue(second.state is ReadMarkState.NoChange)
        assertEquals(first.entries, second.entries)
    }

    @Test
    fun `success and skipped counts are correct in mixed batch`() {
        val entries = snapshot(listOf("a", "b", "c"), readIds = setOf("a"))
        val result = ReadMarkMachine.apply(entries, ReadMarkEvent.MarkVisible(listOf("a", "b", "c")))

        val marked = result.state as ReadMarkState.Marked
        assertEquals(2, marked.markedCount)
        assertEquals(1, marked.skippedCount)
    }

    @Test
    fun `visible batch only marks passed collection`() {
        val entries = snapshot(listOf("a", "b", "c"))
        val result = ReadMarkMachine.apply(entries, ReadMarkEvent.MarkVisible(listOf("a")))

        assertTrue(result.entries[0].isRead)
        assertFalse(result.entries[1].isRead)
        assertFalse(result.entries[2].isRead)
    }

    @Test
    fun `mark all read when already all read returns no change`() {
        val entries = snapshot(listOf("a", "b"), readIds = setOf("a", "b"))
        val result = ReadMarkMachine.apply(entries, ReadMarkEvent.MarkAllRead)

        assertTrue(result.state is ReadMarkState.NoChange)
        assertEquals(entries, result.entries)
    }

    @Test
    fun `blank id in batch lands in failure list`() {
        val entries = snapshot(listOf("a"))
        val result = ReadMarkMachine.apply(
            entries,
            ReadMarkEvent.MarkVisible(listOf("", "a")),
        )

        val partial = result.state as ReadMarkState.BatchPartialFailure
        assertEquals(listOf(""), partial.failedIds)
        assertEquals(ReadMarkRejectReason.BLANK_ID, partial.failures.first().reason)
        assertEquals(1, partial.successCount)
        assertTrue(result.entries[0].isRead)
    }

    @Test
    fun `batch all failure reports zero success and lists every id`() {
        val entries = snapshot(listOf("a"))
        val result = ReadMarkMachine.apply(
            entries,
            ReadMarkEvent.MarkVisible(listOf("x", "y")),
        )

        val partial = result.state as ReadMarkState.BatchPartialFailure
        assertEquals(0, partial.successCount)
        assertEquals(listOf("x", "y"), partial.failedIds)
        assertFalse(result.entries[0].isRead)
    }

    @Test
    fun `retry failed set over limit rejected`() {
        val entries = snapshot(listOf("a"))
        val oversized = (1..ReadMarkLimits.MAX_BATCH_SIZE + 1).map { "retry-$it" }
        val result = ReadMarkMachine.apply(entries, ReadMarkEvent.RetryFailed(oversized))

        val rejected = result.state as ReadMarkState.Rejected
        assertEquals(ReadMarkRejectReason.BATCH_LIMIT, rejected.reason)
        assertEquals(entries, result.entries)
    }

    @Test
    fun `single mark success keeps other entry publish time`() {
        val entries = snapshot(listOf("a", "b"))
        val result = ReadMarkMachine.apply(entries, ReadMarkEvent.MarkSingle("b"))

        assertEquals(entries.map { it.publishTime }, result.entries.map { it.publishTime })
        assertEquals(listOf("a", "b"), result.entries.map { it.id })
    }
}
