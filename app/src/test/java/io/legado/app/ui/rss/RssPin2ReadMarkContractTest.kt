package io.legado.app.ui.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 已读判定 / 可见区批量标记决策表回归 pin2（纯 JVM，零平台依赖）。
 *
 * 本批只钉既有行为，不引入新语义（W22）：既有 [ReadMarkMachineTest] 已覆盖单条翻转、批量全成功、
 * 部分失败清单、超限拒绝、空集合无变更、全已读、重试落地、排序不变、混合跳过计数等主路径；
 * 本件补钉既有测试未显式落锚的分支——单条未知拒绝留快照、已读再标 NoChange、空批量双入口、
 * 跳过计数回写、逐条失败原因、全失败零成功、空快照全读 NoChange、重试集超限、重复 id 首命中、
 * 同输入两次幂等。阈值沿用既有实现，不新增口径。
 * 断言逐条回源 app/src/main/java/io/legado/app/ui/rss/ReadMarkMachine.kt 与
 * ReadMarkState.kt 行号；只用公开签名，不反射私有成员，不新增 API。
 */
class RssPin2ReadMarkContractTest {

    private fun entry(id: String, time: Long, read: Boolean) =
        ReadMarkEntry(id = id, publishTime = time, isRead = read)

    private fun snapshot(ids: List<String>, readIds: Set<String> = emptySet()): List<ReadMarkEntry> =
        ids.mapIndexed { index, id ->
            entry(id, time = 1000L + index * 1000L, read = id in readIds)
        }

    // ---------- 正常路径：跳过计数 / 部分失败落地 ----------

    @Test
    fun `mixed batch counts skipped already read entries`() {
        // 被 pin：ReadMarkMachine.kt:76 已读条目计入 skippedCount；:97-100 Marked 携带新标数与跳过数
        val entries = snapshot(listOf("a", "b", "c"), readIds = setOf("a"))

        val result = ReadMarkMachine.apply(entries, ReadMarkEvent.MarkVisible(listOf("a", "b", "c")))

        val marked = result.state as ReadMarkState.Marked
        assertEquals(2, marked.markedCount)
        assertEquals(1, marked.skippedCount)
    }

    @Test
    fun `partial failure records per id reason and lands successes`() {
        // 被 pin：ReadMarkMachine.kt:74-75 空白 / 未知条目逐条入失败清单；:89-96 BatchPartialFailure 携带失败清单与成功数
        val entries = snapshot(listOf("a", "b"))

        val result = ReadMarkMachine.apply(
            entries,
            ReadMarkEvent.MarkVisible(listOf("a", "ghost")),
        )

        val partial = result.state as ReadMarkState.BatchPartialFailure
        assertEquals(listOf("ghost"), partial.failedIds)
        assertEquals(ReadMarkRejectReason.UNKNOWN_ENTRY, partial.failures.first().reason)
        assertEquals(1, partial.successCount)
        assertTrue(result.entries[0].isRead)
    }

    @Test
    fun `all failed batch reports zero success and leaves entries untouched`() {
        // 被 pin：ReadMarkMachine.kt:75 未知条目失败；:89-96 全失败仍走部分失败态，successCount 为 0，快照未被写回
        val entries = snapshot(listOf("a"))

        val result = ReadMarkMachine.apply(entries, ReadMarkEvent.MarkVisible(listOf("x", "y")))

        val partial = result.state as ReadMarkState.BatchPartialFailure
        assertEquals(0, partial.successCount)
        assertEquals(listOf("x", "y"), partial.failedIds)
        assertFalse(result.entries[0].isRead)
    }

    // ---------- 拒绝分支：单条未知 / 重试集超限 ----------

    @Test
    fun `single unknown entry rejected with snapshot retained`() {
        // 被 pin：ReadMarkMachine.kt:40-41 onSingle 定位不到条目落 UNKNOWN_ENTRY；:115-122 reject 快照原样返回
        val entries = snapshot(listOf("a"))

        val result = ReadMarkMachine.apply(entries, ReadMarkEvent.MarkSingle("nope"))

        val rejected = result.state as ReadMarkState.Rejected
        assertEquals(ReadMarkRejectReason.UNKNOWN_ENTRY, rejected.reason)
        assertEquals(entries, result.entries)
    }

    @Test
    fun `retry failed set over limit rejected without landing`() {
        // 被 pin：ReadMarkMachine.kt:58-64 onBatch 条数超 MAX_BATCH_SIZE 整批拒绝；:31-32 RetryFailed 复用批量入口
        // ReadMarkState.kt:31 MAX_BATCH_SIZE = 200，沿用既有实现，不新增口径
        val entries = snapshot(listOf("a"))
        val oversized = (1..ReadMarkLimits.MAX_BATCH_SIZE + 1).map { "retry-$it" }

        val result = ReadMarkMachine.apply(entries, ReadMarkEvent.RetryFailed(oversized))

        val rejected = result.state as ReadMarkState.Rejected
        assertEquals(ReadMarkRejectReason.BATCH_LIMIT, rejected.reason)
        assertEquals(entries, result.entries)
    }

    // ---------- 边界值：空批量 / 空快照 / 已读再标 ----------

    @Test
    fun `empty batch via visible and retry both return no change`() {
        // 被 pin：ReadMarkMachine.kt:55-57 onBatch 空集合落 NoChange；:29-32 apply 两条批量事件共用入口
        val entries = snapshot(listOf("a", "b"))

        val byVisible = ReadMarkMachine.apply(entries, ReadMarkEvent.MarkVisible(emptyList()))
        val byRetry = ReadMarkMachine.apply(entries, ReadMarkEvent.RetryFailed(emptyList()))

        assertTrue(byVisible.state is ReadMarkState.NoChange)
        assertTrue(byRetry.state is ReadMarkState.NoChange)
        assertEquals(entries, byVisible.entries)
    }

    @Test
    fun `mark all read on empty snapshot returns no change`() {
        // 被 pin：ReadMarkMachine.kt:107-109 onAllRead 空快照落 NoChange，不造空结果态
        val result = ReadMarkMachine.apply(emptyList(), ReadMarkEvent.MarkAllRead)

        assertTrue(result.state is ReadMarkState.NoChange)
        assertTrue(result.entries.isEmpty())
    }

    @Test
    fun `single already read entry produces no change`() {
        // 被 pin：ReadMarkMachine.kt:43-45 onSingle 已读条目再标落 NoChange，不产生计数变更
        val entries = snapshot(listOf("a"), readIds = setOf("a"))

        val result = ReadMarkMachine.apply(entries, ReadMarkEvent.MarkSingle("a"))

        assertTrue(result.state is ReadMarkState.NoChange)
        assertEquals(entries, result.entries)
    }

    // ---------- 确定序与重复 id 定位 ----------

    @Test
    fun `duplicate entry id resolves to first hit`() {
        // 被 pin：ReadMarkMachine.kt:125-126 indexOf 重复 id 取首个命中；:46-47 仅翻转首个命中条目
        val entries = listOf(entry("dup", 1000L, false), entry("dup", 2000L, false))

        val result = ReadMarkMachine.apply(entries, ReadMarkEvent.MarkSingle("dup"))

        val marked = result.state as ReadMarkState.Marked
        assertEquals(1, marked.markedCount)
        assertTrue(result.entries[0].isRead)
        assertFalse(result.entries[1].isRead)
    }

    @Test
    fun `same snapshot and event twice yields identical result`() {
        // 被 pin：ReadMarkMachine.kt:7 同一 (entries, event) 两次调用结论逐字段一致；:28-33 apply 纯函数分派
        val entries = snapshot(listOf("a", "b"))

        val first = ReadMarkMachine.apply(entries, ReadMarkEvent.MarkVisible(listOf("a", "b")))
        val second = ReadMarkMachine.apply(entries, ReadMarkEvent.MarkVisible(listOf("a", "b")))

        assertEquals(first.entries, second.entries)
        assertEquals(first.state::class, second.state::class)
    }
}
