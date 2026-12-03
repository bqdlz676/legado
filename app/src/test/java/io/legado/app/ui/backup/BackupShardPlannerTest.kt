package io.legado.app.ui.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BackupShardPlanner] 纯 JVM 单测：分卷规划主路径 + 双阈值闭卷 + 六类边界 + 卷序三异常态 +
 * 单卷容量超限判定。断言回源生产件 KDoc 口径：区间首尾相接不重叠、卷序号 1 起始连续、负体积 /
 * 非正阈值 / 空序列落对应 sealed 拒绝态，禁 null 兜底、禁静默降级。每条用例标注「改坏哪条生产
 * 规则会让它红」。
 */
class BackupShardPlannerTest {

    /** 夹具快捷规划：默认字节阈值 1000、条数上限 10。 */
    private fun plan(sizes: List<Long>, bytesLimit: Long = 1_000L, maxEntries: Int = 10) =
        BackupShardPlanner.plan(sizes, bytesLimit, maxEntries)

    /** 夹具快捷取规划成功态；断言前置用，非成功态由调用方先判类型。 */
    private fun planned(result: BackupShardPlanResult): BackupShardPlanResult.Planned =
        result as BackupShardPlanResult.Planned

    /** 夹具快捷构造手造卷区间。 */
    private fun range(no: Int, start: Int, end: Int, count: Int, bytes: Long) =
        BackupShardRange(
            volumeNo = no,
            startIndex = start,
            endIndexExclusive = end,
            entryCount = count,
            byteTotal = bytes,
        )

    // ─────────────────────────── 规划主路径 ───────────────────────────

    @Test
    fun `plan single volume when all items fit`() {
        val result = plan(listOf(100L, 200L, 150L))
        val planned = planned(result)
        assertEquals(1, planned.ranges.size)
        val only = planned.ranges.single()
        assertEquals(1, only.volumeNo)
        assertEquals(0, only.startIndex)
        assertEquals(3, only.endIndexExclusive)
        assertEquals(3, only.entryCount)
        assertEquals(450L, only.byteTotal)
        assertEquals(3, planned.totalEntries)
        assertEquals(450L, planned.totalBytes)
    }

    @Test
    fun `plan opens new volume when bytes exceed limit`() {
        val result = plan(listOf(700L, 300L, 300L), bytesLimit = 1_000L)
        val planned = planned(result)
        assertEquals(2, planned.ranges.size)
        assertEquals(1_000L, planned.ranges[0].byteTotal)
        assertEquals(2, planned.ranges[0].entryCount)
        assertEquals(300L, planned.ranges[1].byteTotal)
        assertEquals(1, planned.ranges[1].entryCount)
    }

    @Test
    fun `plan opens new volume when entry count reaches per volume cap`() {
        val result = plan(listOf(10L, 10L, 10L, 10L, 10L), maxEntries = 2)
        val planned = planned(result)
        assertEquals(3, planned.ranges.size)
        assertEquals(2, planned.ranges[0].entryCount)
        assertEquals(2, planned.ranges[1].entryCount)
        assertEquals(1, planned.ranges[2].entryCount)
    }

    @Test
    fun `plan ranges cover all indices without gap or overlap`() {
        val result = plan(listOf(100L, 200L, 300L, 400L), bytesLimit = 500L)
        val planned = planned(result)
        assertEquals(0, planned.ranges.first().startIndex)
        assertEquals(4, planned.ranges.last().endIndexExclusive)
        planned.ranges.zipWithNext { a, b ->
            assertEquals(a.endIndexExclusive, b.startIndex)
        }
    }

    @Test
    fun `plan volume numbers are one based and continuous`() {
        val result = plan(listOf(1L, 1L, 1L, 1L, 1L), bytesLimit = 2L)
        val planned = planned(result)
        val nos = planned.ranges.map { it.volumeNo }
        assertEquals(listOf(1, 2, 3), nos)
    }

    @Test
    fun `plan oversized single item goes alone in own volume`() {
        val result = plan(listOf(50L, 5_000L, 50L), bytesLimit = 1_000L)
        val planned = planned(result)
        assertEquals(3, planned.ranges.size)
        assertEquals(50L, planned.ranges[0].byteTotal)
        assertEquals(5_000L, planned.ranges[1].byteTotal)
        assertEquals(50L, planned.ranges[2].byteTotal)
        assertEquals(1, planned.ranges[1].entryCount)
    }

    // ─────────────────────────── 规划拒绝态 ───────────────────────────

    @Test
    fun `plan empty input rejects with EmptyInput`() {
        val result = plan(emptyList())
        assertTrue("应为 EmptyInput，实得 $result", result is BackupShardPlanResult.EmptyInput)
    }

    @Test
    fun `plan zero bytes limit rejects InvalidBytesLimit`() {
        val result = plan(listOf(100L), bytesLimit = 0L)
        assertTrue("应为 InvalidBytesLimit，实得 $result", result is BackupShardPlanResult.InvalidBytesLimit)
        val rejected = result as BackupShardPlanResult.InvalidBytesLimit
        assertEquals(0L, rejected.limit)
    }

    @Test
    fun `plan negative bytes limit rejects InvalidBytesLimit`() {
        val result = plan(listOf(100L), bytesLimit = -1L)
        assertTrue("应为 InvalidBytesLimit，实得 $result", result is BackupShardPlanResult.InvalidBytesLimit)
        val rejected = result as BackupShardPlanResult.InvalidBytesLimit
        assertEquals(-1L, rejected.limit)
    }

    @Test
    fun `plan negative entry size rejects InvalidEntrySize with offending indices`() {
        val result = plan(listOf(100L, -50L, 200L, -10L))
        assertTrue("应为 InvalidEntrySize，实得 $result", result is BackupShardPlanResult.InvalidEntrySize)
        val rejected = result as BackupShardPlanResult.InvalidEntrySize
        assertEquals(listOf(1, 3), rejected.offendingIndices)
    }

    @Test
    fun `plan zero entry count limit rejects InvalidEntriesPerVolumeLimit`() {
        val result = plan(listOf(100L), maxEntries = 0)
        assertTrue(
            "应为 InvalidEntriesPerVolumeLimit，实得 $result",
            result is BackupShardPlanResult.InvalidEntriesPerVolumeLimit,
        )
        val rejected = result as BackupShardPlanResult.InvalidEntriesPerVolumeLimit
        assertEquals(0, rejected.limit)
    }

    @Test
    fun `plan negative entry count limit rejects InvalidEntriesPerVolumeLimit`() {
        val result = plan(listOf(100L), maxEntries = -3)
        assertTrue(
            "应为 InvalidEntriesPerVolumeLimit，实得 $result",
            result is BackupShardPlanResult.InvalidEntriesPerVolumeLimit,
        )
        val rejected = result as BackupShardPlanResult.InvalidEntriesPerVolumeLimit
        assertEquals(-3, rejected.limit)
    }

    @Test
    fun `plan invalid entry size offending indices point to negative positions`() {
        val result = plan(listOf(-1L, 5L, -2L))
        val rejected = result as BackupShardPlanResult.InvalidEntrySize
        assertEquals(listOf(0, 2), rejected.offendingIndices)
        assertTrue(rejected.reason.isNotBlank())
    }

    // ─────────────────────────── 卷序判定 ───────────────────────────

    @Test
    fun `checkOrder ordered when starts at one and continuous`() {
        val planned = planned(plan(listOf(600L, 600L, 600L), bytesLimit = 1_000L))
        val state = BackupShardPlanner.checkOrder(planned.ranges)
        assertTrue("应为 Ordered，实得 $state", state is BackupShardOrderState.Ordered)
        assertEquals(listOf(1, 2, 3), (state as BackupShardOrderState.Ordered).volumeNos)
    }

    @Test
    fun `checkOrder not starting at one when first number is two`() {
        val state = BackupShardPlanner.checkOrder(listOf(range(2, 0, 1, 1, 10L)))
        assertTrue("应为 NotStartingAtOne，实得 $state", state is BackupShardOrderState.NotStartingAtOne)
        assertEquals(2, (state as BackupShardOrderState.NotStartingAtOne).firstVolumeNo)
    }

    @Test
    fun `checkOrder not starting at one when first number is zero`() {
        val state = BackupShardPlanner.checkOrder(listOf(range(0, 0, 1, 1, 10L)))
        assertTrue("应为 NotStartingAtOne，实得 $state", state is BackupShardOrderState.NotStartingAtOne)
        assertEquals(0, (state as BackupShardOrderState.NotStartingAtOne).firstVolumeNo)
    }

    @Test
    fun `checkOrder not starting at one when first number is negative`() {
        val state = BackupShardPlanner.checkOrder(listOf(range(-1, 0, 1, 1, 10L)))
        assertTrue("应为 NotStartingAtOne，实得 $state", state is BackupShardOrderState.NotStartingAtOne)
        assertEquals(-1, (state as BackupShardOrderState.NotStartingAtOne).firstVolumeNo)
    }

    @Test
    fun `checkOrder has gap when sequence skips a number`() {
        val state = BackupShardPlanner.checkOrder(
            listOf(range(1, 0, 1, 1, 10L), range(3, 1, 2, 1, 10L)),
        )
        assertTrue("应为 HasGap，实得 $state", state is BackupShardOrderState.HasGap)
        val gap = state as BackupShardOrderState.HasGap
        assertEquals(2, gap.expectedVolumeNo)
        assertEquals(3, gap.actualVolumeNo)
    }

    @Test
    fun `checkOrder duplicate volume when same number repeats`() {
        val state = BackupShardPlanner.checkOrder(
            listOf(range(1, 0, 1, 1, 10L), range(1, 1, 2, 1, 10L), range(2, 2, 3, 1, 10L)),
        )
        assertTrue("应为 DuplicateVolume，实得 $state", state is BackupShardOrderState.DuplicateVolume)
        assertEquals(listOf(1), (state as BackupShardOrderState.DuplicateVolume).duplicates)
    }

    // ─────────────────────────── 单卷容量判定 ───────────────────────────

    @Test
    fun `verifyCapacity capacity ok when all volumes within cap`() {
        val planned = planned(plan(listOf(10L, 10L, 10L), maxEntries = 2))
        val result = BackupShardPlanner.verifyCapacity(planned.ranges, maxEntriesPerVolume = 2)
        assertTrue("应为 CapacityOk，实得 $result", result is BackupShardCapacityResult.CapacityOk)
        assertEquals(2, (result as BackupShardCapacityResult.CapacityOk).volumeCount)
    }

    @Test
    fun `verifyCapacity over limit when volume exceeds cap`() {
        val ranges = listOf(range(1, 0, 3, 3, 300L))
        val result = BackupShardPlanner.verifyCapacity(ranges, maxEntriesPerVolume = 2)
        assertTrue(
            "应为 OverEntriesPerVolumeLimit，实得 $result",
            result is BackupShardCapacityResult.OverEntriesPerVolumeLimit,
        )
        val over = result as BackupShardCapacityResult.OverEntriesPerVolumeLimit
        assertEquals(1, over.offending.size)
        assertEquals(1, over.offending.single().volumeNo)
        assertEquals(3, over.offending.single().entryCount)
        assertEquals(2, over.offending.single().limit)
    }

    @Test
    fun `verifyCapacity offending record carries volume no count and limit`() {
        val ranges = listOf(
            range(1, 0, 3, 3, 300L),
            range(2, 3, 7, 4, 400L),
        )
        val result = BackupShardPlanner.verifyCapacity(ranges, maxEntriesPerVolume = 2)
        val over = result as BackupShardCapacityResult.OverEntriesPerVolumeLimit
        assertEquals(2, over.offending.size)
        assertEquals(3, over.offending[0].entryCount)
        assertEquals(4, over.offending[1].entryCount)
        assertTrue(over.reason.isNotBlank())
    }
}
