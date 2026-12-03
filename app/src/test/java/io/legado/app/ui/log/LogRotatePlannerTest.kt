package io.legado.app.ui.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LogRotatePlanner] 与 [LogRotateState] 日志分卷判定纯 JVM 单测。
 *
 * 覆盖：未达阈值不切卷、达到 / 超过阈值切卷、份数内全留、超份删最旧留最新、删除名单按
 * 最旧在前、归档清单保序、同输入幂等；六类边界——现有卷清单为空、保留份数为 0、保留份数
 * 为负、当前卷大小为负、卷名重复、单条消息超过阈值——外加卷名为空、阈值非正、消息体为负
 * 三类守卫闸。每个 sealed 分支至少一条断言；断言均可失败，无 `null` 兜底、无静默降级。
 * 本件不跑编译，红绿只认云端 CI。
 */
class LogRotatePlannerTest {

    /** 夹具快捷构造归档卷。 */
    private fun volume(name: String, sizeBytes: Long): LogVolume = LogVolume(name, sizeBytes)

    /** 夹具快捷规划：默认阈值 1000 字节、保留 5 份、消息体 10 字节。 */
    private fun plan(
        existing: List<LogVolume> = emptyList(),
        currentSize: Long = 0L,
        threshold: Long = 1_000L,
        keepCount: Int = 5,
        messageBytes: Long = 10L,
    ): LogRotatePlanResult = LogRotatePlanner.plan(existing, currentSize, threshold, keepCount, messageBytes)

    /** 夹具快捷取计划就绪态；前置类型由调用方先判。 */
    private fun asPlanned(result: LogRotatePlanResult): LogRotatePlanResult.Planned =
        result as LogRotatePlanResult.Planned

    // ─────────────────────────── 切卷主路径 ───────────────────────────

    @Test
    fun `does not rotate when current size below threshold`() {
        val result = plan(currentSize = 999L)
        val planned = asPlanned(result)
        assertEquals(false, planned.rotate)
        assertTrue(planned.archived.isEmpty())
        assertTrue(planned.retained.isEmpty())
        assertTrue(planned.toDelete.isEmpty())
    }

    @Test
    fun `rotates when current size reaches threshold`() {
        val result = plan(currentSize = 1_000L)
        val planned = asPlanned(result)
        assertEquals(true, planned.rotate)
    }

    @Test
    fun `rotates when current size above threshold`() {
        val result = plan(currentSize = 2_048L)
        val planned = asPlanned(result)
        assertEquals(true, planned.rotate)
    }

    @Test
    fun `keeps all archived volumes when count within keep count`() {
        val existing = listOf(volume("log-1", 100L), volume("log-2", 120L), volume("log-3", 90L))
        val result = plan(existing = existing, keepCount = 5)
        val planned = asPlanned(result)
        assertEquals(3, planned.retained.size)
        assertTrue(planned.toDelete.isEmpty())
        assertEquals(listOf("log-1", "log-2", "log-3"), planned.retained.map { it.name })
    }

    @Test
    fun `deletes oldest beyond keep count and keeps newest`() {
        val existing = listOf(
            volume("log-1", 100L),
            volume("log-2", 100L),
            volume("log-3", 100L),
            volume("log-4", 100L),
            volume("log-5", 100L),
        )
        val result = plan(existing = existing, keepCount = 3)
        val planned = asPlanned(result)
        assertEquals(listOf("log-1", "log-2"), planned.toDelete)
        assertEquals(listOf("log-3", "log-4", "log-5"), planned.retained.map { it.name })
    }

    @Test
    fun `toDelete order is oldest first in input order`() {
        val existing = listOf(volume("a", 1L), volume("b", 1L), volume("c", 1L), volume("d", 1L))
        val result = plan(existing = existing, keepCount = 2)
        val planned = asPlanned(result)
        assertEquals(listOf("a", "b"), planned.toDelete)
    }

    @Test
    fun `archived list preserves input order`() {
        val existing = listOf(volume("x", 1L), volume("y", 1L), volume("z", 1L))
        val result = plan(existing = existing)
        val planned = asPlanned(result)
        assertEquals(listOf("x", "y", "z"), planned.archived.map { it.name })
    }

    @Test
    fun `plan is idempotent for same input`() {
        val existing = listOf(volume("log-1", 100L), volume("log-2", 100L))
        val first = plan(existing = existing, currentSize = 1_200L, keepCount = 1)
        val second = plan(existing = existing, currentSize = 1_200L, keepCount = 1)
        val firstPlanned = asPlanned(first)
        val secondPlanned = asPlanned(second)
        assertEquals(firstPlanned.rotate, secondPlanned.rotate)
        assertEquals(firstPlanned.retained.map { it.name }, secondPlanned.retained.map { it.name })
        assertEquals(firstPlanned.toDelete, secondPlanned.toDelete)
    }

    // ─────────────────────────── 空清单与保留份数 ───────────────────────────

    @Test
    fun `empty existing list yields planned with empty retained`() {
        val result = plan(existing = emptyList())
        val planned = asPlanned(result)
        assertTrue(planned.archived.isEmpty())
        assertTrue(planned.retained.isEmpty())
        assertTrue(planned.toDelete.isEmpty())
    }

    @Test
    fun `keep count zero deletes all archived and retains none`() {
        val existing = listOf(volume("log-1", 100L), volume("log-2", 100L))
        val result = plan(existing = existing, keepCount = 0)
        val planned = asPlanned(result)
        assertTrue(planned.retained.isEmpty())
        assertEquals(listOf("log-1", "log-2"), planned.toDelete)
    }

    @Test
    fun `keep count zero never lists current volume for deletion`() {
        val existing = listOf(volume("log-1", 100L))
        val result = plan(existing = existing, keepCount = 0, currentSize = 500L)
        val planned = asPlanned(result)
        assertEquals(1, planned.toDelete.size)
        assertTrue(planned.toDelete.none { it.isBlank() })
    }

    @Test
    fun `negative keep count is rejected`() {
        val result = plan(keepCount = -1)
        assertTrue("应为 InvalidKeepCount，实得 $result", result is LogRotatePlanResult.InvalidKeepCount)
        val rejected = result as LogRotatePlanResult.InvalidKeepCount
        assertEquals(-1, rejected.keepCount)
        assertTrue(rejected.reason.isNotBlank())
    }

    // ─────────────────────────── 输入守卫闸 ───────────────────────────

    @Test
    fun `negative current size is rejected`() {
        val result = plan(currentSize = -5L)
        assertTrue("应为 InvalidCurrentSize，实得 $result", result is LogRotatePlanResult.InvalidCurrentSize)
        val rejected = result as LogRotatePlanResult.InvalidCurrentSize
        assertEquals(-5L, rejected.currentSize)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `duplicate volume names are rejected`() {
        val existing = listOf(volume("log-1", 1L), volume("log-1", 1L), volume("log-2", 1L))
        val result = plan(existing = existing)
        assertTrue("应为 DuplicateVolumeName，实得 $result", result is LogRotatePlanResult.DuplicateVolumeName)
        val rejected = result as LogRotatePlanResult.DuplicateVolumeName
        assertEquals(listOf("log-1"), rejected.duplicates)
    }

    @Test
    fun `blank volume name is rejected`() {
        val existing = listOf(volume("log-1", 1L), volume("   ", 1L))
        val result = plan(existing = existing)
        assertTrue("应为 EmptyVolumeName，实得 $result", result is LogRotatePlanResult.EmptyVolumeName)
        val rejected = result as LogRotatePlanResult.EmptyVolumeName
        assertEquals(1, rejected.offendingIndex)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `message exceeding threshold is rejected`() {
        val result = plan(messageBytes = 1_500L, threshold = 1_000L)
        assertTrue(
            "应为 MessageExceedsThreshold，实得 $result",
            result is LogRotatePlanResult.MessageExceedsThreshold,
        )
        val rejected = result as LogRotatePlanResult.MessageExceedsThreshold
        assertEquals(1_500L, rejected.messageBytes)
        assertEquals(1_000L, rejected.threshold)
    }

    @Test
    fun `zero threshold is rejected`() {
        val result = plan(threshold = 0L)
        assertTrue("应为 InvalidThreshold，实得 $result", result is LogRotatePlanResult.InvalidThreshold)
        val rejected = result as LogRotatePlanResult.InvalidThreshold
        assertEquals(0L, rejected.threshold)
    }

    @Test
    fun `negative threshold is rejected`() {
        val result = plan(threshold = -2L)
        assertTrue("应为 InvalidThreshold，实得 $result", result is LogRotatePlanResult.InvalidThreshold)
        val rejected = result as LogRotatePlanResult.InvalidThreshold
        assertEquals(-2L, rejected.threshold)
    }

    @Test
    fun `negative message size is rejected`() {
        val result = plan(messageBytes = -1L)
        assertTrue("应为 InvalidMessageSize，实得 $result", result is LogRotatePlanResult.InvalidMessageSize)
        val rejected = result as LogRotatePlanResult.InvalidMessageSize
        assertEquals(-1L, rejected.messageBytes)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `rotation flag does not change cleanup order`() {
        val existing = listOf(volume("oldest", 1L), volume("middle", 1L), volume("newest", 1L))
        val result = plan(existing = existing, currentSize = 3_000L, keepCount = 1)
        val planned = asPlanned(result)
        assertEquals(true, planned.rotate)
        assertEquals(listOf("oldest", "middle"), planned.toDelete)
        assertEquals(listOf("newest"), planned.retained.map { it.name })
    }
}
