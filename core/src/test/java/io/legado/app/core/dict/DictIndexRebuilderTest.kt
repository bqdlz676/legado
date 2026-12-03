package io.legado.app.core.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictIndexRebuilder] 索引重建批次状态机单测（纯 JVM，只用 org.junit，不引 Android /
 * androidx / ui 类型）。
 *
 * 覆盖：均分三批、余数末批不补齐、单批、全部成功完成、中途失败触发回滚、回滚回报已提交数、
 * 重复提交同批拒绝、批量非正拒绝、条目空拒绝、键空拒绝、键重复拒绝、超条目上限拒绝、
 * 超批次上限拒绝、仅变更条目参与、无变更条目零批完成、幂等、确定序、显式回滚、完成态回滚
 * 拒绝、下标越界拒绝、回滚后再提交拒绝、已回滚态幂等；每条用例标注「改坏哪条规则会红」。
 */
class DictIndexRebuilderTest {

    /** 取 InProgress 分支；非该态直接红，避免空断言。 */
    private fun inProgress(result: DictIndexRebuildState): DictIndexRebuildState.InProgress {
        assertTrue(result is DictIndexRebuildState.InProgress)
        return result as DictIndexRebuildState.InProgress
    }

    /** 取 Completed 分支；非该态直接红。 */
    private fun completed(result: DictIndexRebuildState): DictIndexRebuildState.Completed {
        assertTrue(result is DictIndexRebuildState.Completed)
        return result as DictIndexRebuildState.Completed
    }

    /** 取 RolledBack 分支；非该态直接红。 */
    private fun rolledBack(result: DictIndexRebuildState): DictIndexRebuildState.RolledBack {
        assertTrue(result is DictIndexRebuildState.RolledBack)
        return result as DictIndexRebuildState.RolledBack
    }

    /** 取 Rejected 分支；非该态直接红。 */
    private fun rejected(result: DictIndexRebuildState): DictIndexRebuildState.Rejected {
        assertTrue(result is DictIndexRebuildState.Rejected)
        return result as DictIndexRebuildState.Rejected
    }

    /** 构造一条条目；序号按传入次序，变更标记显式给定。 */
    private fun entry(seq: Int, key: String, changed: Boolean = true): DictIndexRebuildEntry =
        DictIndexRebuildEntry(seq = seq, key = key, changed = changed)

    // ---- 主路径：切批 ----

    /** 均分三批：9 条 / 批量 3 → 3 批各 3 条，区间连续；改坏均分（末批补齐或错切）会红。 */
    @Test
    fun evenSplitIntoThreeBatches() {
        val entries = (1..9).map { entry(it, "键$it") }
        val state = inProgress(
            DictIndexRebuilder.planBatches(entries = entries, batchSize = 3),
        )
        assertEquals(3, state.batches.size)
        assertEquals(listOf(3, 3, 3), state.batches.map { it.entryCount })
        assertEquals(0, state.batches[0].startIndex)
        assertEquals(2, state.batches[0].endIndex)
        assertEquals(3, state.batches[1].startIndex)
        assertEquals(5, state.batches[1].endIndex)
        assertEquals(6, state.batches[2].startIndex)
        assertEquals(8, state.batches[2].endIndex)
    }

    /** 余数末批：10 条 / 批量 3 → 4 批，末批仅 1 条且不补齐；改坏末批口径会红。 */
    @Test
    fun remainderLastBatchUnpadded() {
        val entries = (1..10).map { entry(it, "键$it") }
        val state = inProgress(
            DictIndexRebuilder.planBatches(entries = entries, batchSize = 3),
        )
        assertEquals(4, state.batches.size)
        assertEquals(listOf(3, 3, 3, 1), state.batches.map { it.entryCount })
        assertEquals(9, state.batches[3].startIndex)
        assertEquals(9, state.batches[3].endIndex)
    }

    /** 单批：条目数小于批量 → 整批落 1 批；改坏单片判定（强行拆多批）会红。 */
    @Test
    fun singleBatchWhenUnderSize() {
        val entries = listOf(entry(1, "甲"), entry(2, "乙"), entry(3, "丙"))
        val state = inProgress(
            DictIndexRebuilder.planBatches(entries = entries, batchSize = 10),
        )
        assertEquals(1, state.batches.size)
        assertEquals(3, state.batches.single().entryCount)
    }

    // ---- 主路径：回执与终态 ----

    /** 全部成功：逐批提交成功后落完成态，总批次数与成功数一致；改坏完成判定会红。 */
    @Test
    fun allSuccessCompletes() {
        val entries = (1..5).map { entry(it, "键$it") }
        var state: DictIndexRebuildState =
            DictIndexRebuilder.planBatches(entries = entries, batchSize = 2)
        assertEquals(3, inProgress(state).batches.size)
        state = DictIndexRebuilder.markBatch(state, 1, success = true)
        state = DictIndexRebuilder.markBatch(state, 2, success = true)
        state = DictIndexRebuilder.markBatch(state, 3, success = true)
        val done = completed(state)
        assertEquals(3, done.totalBatchCount)
        assertEquals(3, done.successCount)
    }

    /** 中途失败触发回滚：第 2 批失败整体落回滚态；改坏失败即回滚（继续进行中）会红。 */
    @Test
    fun midFailureTriggersRollback() {
        val entries = (1..6).map { entry(it, "键$it") }
        var state: DictIndexRebuildState =
            DictIndexRebuilder.planBatches(entries = entries, batchSize = 2)
        state = DictIndexRebuilder.markBatch(state, 1, success = true)
        state = DictIndexRebuilder.markBatch(state, 2, success = false)
        val rolled = rolledBack(state)
        assertEquals(2, rolled.failedBatchIndex)
        assertEquals(3, rolled.totalBatchCount)
    }

    /** 回滚回报已提交数：失败前已成功 1 批，committedBatchCount=1；改坏计数会红。 */
    @Test
    fun rollbackReportsCommittedCount() {
        val entries = (1..6).map { entry(it, "键$it") }
        var state: DictIndexRebuildState =
            DictIndexRebuilder.planBatches(entries = entries, batchSize = 2)
        state = DictIndexRebuilder.markBatch(state, 1, success = true)
        state = DictIndexRebuilder.markBatch(state, 2, success = false)
        val rolled = rolledBack(state)
        assertEquals(1, rolled.committedBatchCount)
        assertEquals(2, rolled.failedBatchIndex)
    }

    /** 显式回滚：进行中态主动回滚，失败批次下标为 `null`，已提交数按成功批计。 */
    @Test
    fun explicitRollbackReportsCommittedCount() {
        val entries = (1..4).map { entry(it, "键$it") }
        var state: DictIndexRebuildState =
            DictIndexRebuilder.planBatches(entries = entries, batchSize = 2)
        state = DictIndexRebuilder.markBatch(state, 1, success = true)
        val rolled = rolledBack(DictIndexRebuilder.rollback(state))
        assertNull(rolled.failedBatchIndex)
        assertEquals(1, rolled.committedBatchCount)
    }

    /** 已回滚态再次回滚幂等：原样返回，已提交数不重复记账。 */
    @Test
    fun rollbackAlreadyRolledBackIsIdempotent() {
        val entries = (1..4).map { entry(it, "键$it") }
        var state: DictIndexRebuildState =
            DictIndexRebuilder.planBatches(entries = entries, batchSize = 2)
        state = DictIndexRebuilder.markBatch(state, 1, success = false)
        val first = rolledBack(state)
        val second = rolledBack(DictIndexRebuilder.rollback(first))
        assertEquals(first.committedBatchCount, second.committedBatchCount)
        assertEquals(first.failedBatchIndex, second.failedBatchIndex)
    }

    /** 完成态请求回滚被挡回；改坏终态闸（已完成也回滚）会红。 */
    @Test
    fun rollbackCompletedRejected() {
        val entries = listOf(entry(1, "甲"), entry(2, "乙"))
        var state: DictIndexRebuildState =
            DictIndexRebuilder.planBatches(entries = entries, batchSize = 2)
        state = DictIndexRebuilder.markBatch(state, 1, success = true)
        val reject = rejected(DictIndexRebuilder.rollback(state))
        assertEquals(
            DictIndexRebuildOffense.Kind.TERMINAL_STATE_TRANSITION,
            reject.offenses.single().kind,
        )
    }

    // ---- 边界：非法迁移 ----

    /** 重复提交同一批被拒绝：首批成功后再交同一批落拒绝；改坏重复闸（幂等放行）会红。 */
    @Test
    fun duplicateBatchSubmissionRejected() {
        val entries = (1..4).map { entry(it, "键$it") }
        var state: DictIndexRebuildState =
            DictIndexRebuilder.planBatches(entries = entries, batchSize = 2)
        state = DictIndexRebuilder.markBatch(state, 1, success = true)
        val reject = rejected(DictIndexRebuilder.markBatch(state, 1, success = true))
        assertEquals(
            DictIndexRebuildOffense.Kind.DUPLICATE_BATCH_SUBMISSION,
            reject.offenses.single().kind,
        )
    }

    /** 回执下标越界：0 与超最大批次均被拒绝；改坏区间闸会红。 */
    @Test
    fun batchIndexOutOfRangeRejected() {
        val entries = (1..4).map { entry(it, "键$it") }
        val state = DictIndexRebuilder.planBatches(entries = entries, batchSize = 2)
        val low = rejected(DictIndexRebuilder.markBatch(state, 0, success = true))
        val high = rejected(DictIndexRebuilder.markBatch(state, 9, success = true))
        assertEquals(
            DictIndexRebuildOffense.Kind.BATCH_INDEX_OUT_OF_RANGE,
            low.offenses.single().kind,
        )
        assertEquals(
            DictIndexRebuildOffense.Kind.BATCH_INDEX_OUT_OF_RANGE,
            high.offenses.single().kind,
        )
    }

    /** 回滚后再提交批次回执被挡回：终态不受理；改坏终态闸会红。 */
    @Test
    fun resubmitAfterRollbackRejected() {
        val entries = (1..4).map { entry(it, "键$it") }
        var state: DictIndexRebuildState =
            DictIndexRebuilder.planBatches(entries = entries, batchSize = 2)
        state = DictIndexRebuilder.markBatch(state, 1, success = false)
        val reject = rejected(DictIndexRebuilder.markBatch(state, 2, success = true))
        assertEquals(
            DictIndexRebuildOffense.Kind.TERMINAL_STATE_TRANSITION,
            reject.offenses.single().kind,
        )
    }

    // ---- 边界：计划入口拒绝 ----

    /** 批量非正拒绝：0 与负数均落 BATCH_SIZE_NON_POSITIVE；改坏批量闸会红。 */
    @Test
    fun nonPositiveBatchSizeRejected() {
        val entries = listOf(entry(1, "甲"), entry(2, "乙"))
        val zero = rejected(DictIndexRebuilder.planBatches(entries = entries, batchSize = 0))
        val neg = rejected(DictIndexRebuilder.planBatches(entries = entries, batchSize = -3))
        assertEquals(
            DictIndexRebuildOffense.Kind.BATCH_SIZE_NON_POSITIVE,
            zero.offenses.single().kind,
        )
        assertEquals(
            DictIndexRebuildOffense.Kind.BATCH_SIZE_NON_POSITIVE,
            neg.offenses.single().kind,
        )
    }

    /** 条目清单为空拒绝；改坏空集闸（猜默认批次）会红。 */
    @Test
    fun emptyEntriesRejected() {
        val reject = rejected(DictIndexRebuilder.planBatches(entries = emptyList()))
        assertEquals(
            DictIndexRebuildOffense.Kind.EMPTY_ENTRIES,
            reject.offenses.single().kind,
        )
    }

    /** 空白键拒绝：空串与纯空格均逐条留痕；改坏键闸会红。 */
    @Test
    fun blankKeyRejected() {
        val entries = listOf(entry(1, "甲"), entry(2, " "), entry(3, ""))
        val reject = rejected(DictIndexRebuilder.planBatches(entries = entries))
        assertEquals(DictIndexRebuildOffense.Kind.BLANK_KEY, reject.offenses.first().kind)
        assertEquals(2, reject.offenses.size)
    }

    /** 重复键拒绝：同键第二次出现落 DUPLICATE_KEY 并定位序号；改坏判重会红。 */
    @Test
    fun duplicateKeyRejected() {
        val entries = listOf(entry(1, "甲"), entry(2, "乙"), entry(3, "甲"))
        val reject = rejected(DictIndexRebuilder.planBatches(entries = entries))
        val offense = reject.offenses.single()
        assertEquals(DictIndexRebuildOffense.Kind.DUPLICATE_KEY, offense.kind)
        assertEquals(3, offense.index)
        assertEquals("甲", offense.key)
    }

    /** 超条目上限拒绝：喂入条数超 maxEntries 落 ENTRY_COUNT_EXCEEDED；改坏条数闸会红。 */
    @Test
    fun entryCountExceededRejected() {
        val entries = (1..3).map { entry(it, "键$it") }
        val reject = rejected(
            DictIndexRebuilder.planBatches(entries = entries, maxEntries = 2),
        )
        assertEquals(
            DictIndexRebuildOffense.Kind.ENTRY_COUNT_EXCEEDED,
            reject.offenses.single().kind,
        )
    }

    /** 超批次上限拒绝：所需批次数超 maxBatches，回报所需批次数；改坏批次闸会红。 */
    @Test
    fun batchCountExceededRejected() {
        val entries = (1..5).map { entry(it, "键$it") }
        val reject = rejected(
            DictIndexRebuilder.planBatches(entries = entries, batchSize = 1, maxBatches = 3),
        )
        val offense = reject.offenses.single()
        assertEquals(DictIndexRebuildOffense.Kind.BATCH_COUNT_EXCEEDED, offense.kind)
        assertEquals(5, offense.requiredBatches)
    }

    // ---- 口径：变更参与 / 幂等 / 确定序 ----

    /** 仅变更条目参与：未变更条目计入总数但不进批次；改坏过滤口径会红。 */
    @Test
    fun onlyChangedEntriesParticipate() {
        val entries = listOf(
            entry(1, "甲", changed = true),
            entry(2, "乙", changed = false),
            entry(3, "丙", changed = true),
            entry(4, "丁", changed = false),
        )
        val state = inProgress(DictIndexRebuilder.planBatches(entries = entries, batchSize = 2))
        assertEquals(4, state.totalEntries)
        assertEquals(2, state.changedCount)
        assertEquals(1, state.batches.size)
        assertEquals(2, state.batches.single().entryCount)
    }

    /** 无变更条目：直接落零批完成态，不切批次；改坏空变更口径会红。 */
    @Test
    fun unchangedOnlyCompletesWithZeroBatches() {
        val entries = listOf(
            entry(1, "甲", changed = false),
            entry(2, "乙", changed = false),
        )
        val done = completed(DictIndexRebuilder.planBatches(entries = entries))
        assertEquals(0, done.totalBatchCount)
        assertEquals(0, done.successCount)
        assertEquals(2, done.totalEntries)
    }

    /** 幂等：同输入两次计划结论逐字段一致；同序列两次回执迁移结果一致。 */
    @Test
    fun planAndMarkAreIdempotent() {
        val entries = (1..6).map { entry(it, "键$it") }
        val first = DictIndexRebuilder.planBatches(entries = entries, batchSize = 2)
        val second = DictIndexRebuilder.planBatches(entries = entries, batchSize = 2)
        assertEquals(first, second)

        var a: DictIndexRebuildState = first
        var b: DictIndexRebuildState = second
        a = DictIndexRebuilder.markBatch(a, 1, success = true)
        b = DictIndexRebuilder.markBatch(b, 1, success = true)
        assertEquals(a, b)
    }

    /** 确定序：批次区间按输入次序连续排布，不依赖 hash 序；打乱键名不影响区间切分。 */
    @Test
    fun deterministicOrderFollowsInput() {
        val entries = listOf(
            entry(1, "zebra"),
            entry(2, "apple"),
            entry(3, "mid"),
            entry(4, "banana"),
            entry(5, "cream"),
        )
        val state = inProgress(
            DictIndexRebuilder.planBatches(entries = entries, batchSize = 2),
        )
        assertEquals(listOf(2, 2, 1), state.batches.map { it.entryCount })
        assertEquals(0, state.batches[0].startIndex)
        assertEquals(1, state.batches[0].endIndex)
        assertEquals(2, state.batches[1].startIndex)
        assertEquals(3, state.batches[1].endIndex)
        assertEquals(4, state.batches[2].startIndex)
        assertEquals(4, state.batches[2].endIndex)
    }
}
