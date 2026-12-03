package io.legado.app.core.shelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ProgressArbiter] 回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把既有公开入口尚未被 [ProgressArbiterTest]
 * 钉死的分支逐条补钉：每条断言注释标注被 pin 的源码文件与行号；漂移容差 / 位置步长沿用既有兜底取值。
 *
 * 〔与既有测试分工〕时间新者胜、平局三级链、两类待裁决、越界 / 负位置 / 负下标 / 非正时间戳 /
 * 空白来源拒绝、空与单候选、全等重复、幂等、交换入参、事件迁移已由 [ProgressArbiterTest] 覆盖；
 * 本件只补：首候选为空、缺章长表负位置、章长末位 / 章末下标放行、步长与容差等值边界、
 * 校验优先级、待裁决入参原序、首帧态、事件坏快照。
 */
class ProgressArbiterPinContractTest {

    /** 各章字符长度表夹具：四章各 1000 码元（沿用既有测试口径，不新增口径）。 */
    private val lengths: List<Long> = listOf(1000L, 1000L, 1000L, 1000L)

    /** 夹具快捷构造快照；章下标 / 位置 / 时间戳 / 来源由调用方给出。 */
    private fun snap(
        chapter: Int,
        position: Long,
        timestamp: Long,
        source: String,
    ): ProgressSnapshot = ProgressSnapshot(
        chapterIndex = chapter,
        position = position,
        timestamp = timestamp,
        source = source,
    )

    /** 取已采纳分支；非该分支直接失败。 */
    private fun asAdopted(state: ProgressConflictState): ProgressConflictState.Adopted =
        when (state) {
            is ProgressConflictState.Adopted -> state
            else -> error("期望 Adopted，实际：${state::class.simpleName}")
        }

    /** 取待裁决分支；非该分支直接失败。 */
    private fun asPending(state: ProgressConflictState): ProgressConflictState.Pending =
        when (state) {
            is ProgressConflictState.Pending -> state
            else -> error("期望 Pending，实际：${state::class.simpleName}")
        }

    /** 取拒绝分支；非该分支直接失败。 */
    private fun asRejected(state: ProgressConflictState): ProgressConflictState.Rejected =
        when (state) {
            is ProgressConflictState.Rejected -> state
            else -> error("期望 Rejected，实际：${state::class.simpleName}")
        }

    // ---- 空候选单边分支 ----

    /** 第一份候选为空、第二份合法：采纳第二份，理由为单候选。 */
    @Test
    fun pin_nullFirstCandidate_adoptsSecond() {
        // ProgressArbiter.kt:66-68 a == null → adoptSingle(b, chapterLengths)
        val only = snap(chapter = 2, position = 400, timestamp = 1_000_000L, source = "device-a")
        val state = ProgressArbiter.arbitrate(null, only, lengths)
        val adopted = asAdopted(state)
        assertEquals(only, adopted.winner)
        assertEquals(AdoptReason.SINGLE_CANDIDATE, adopted.reason)
    }

    // ---- 校验分支边界 ----

    /** 缺章长表时仍拦负位置；位置负值拒绝不依赖章长表存在。 */
    @Test
    fun pin_negativePositionRejectedEvenWithoutLengthTable() {
        // ProgressArbiter.kt:122-128 position < 0L → POSITION_OUT_OF_BOUNDS（与 length 是否为空无关）
        val bad = snap(chapter = 7, position = -1L, timestamp = 1_000_000L, source = "device-a")
        val state = ProgressArbiter.arbitrate(bad, null, null)
        val rejected = asRejected(state)
        assertEquals(RejectReason.POSITION_OUT_OF_BOUNDS, rejected.reason)
    }

    /** 章内位置等于章长减一：落在合法闭区间内，采纳；上界判定为严格大于等于章长。 */
    @Test
    fun pin_positionOneBeforeChapterLengthAccepted() {
        // ProgressArbiter.kt:129 position >= length 才越界；length=1000，999 合法
        val loose = snap(chapter = 0, position = 999L, timestamp = 1_000_000L, source = "device-a")
        val state = ProgressArbiter.arbitrate(loose, null, lengths)
        assertEquals(loose, asAdopted(state).winner)
    }

    /** 章下标等于章表末下标：合法；上界判定为下标 >= 章表长度。 */
    @Test
    fun pin_lastChapterIndexAccepted() {
        // ProgressArbiter.kt:114 chapterIndex >= chapterLengths.size 才越界；size=4，下标 3 合法
        val loose = snap(chapter = 3, position = 100, timestamp = 1_000_000L, source = "device-a")
        val state = ProgressArbiter.arbitrate(loose, null, lengths)
        assertEquals(loose, asAdopted(state).winner)
    }

    /** 校验优先级：来源空白先于时间戳判定；同一条快照来源空白即拒 SOURCE_UNKNOWN。 */
    @Test
    fun pin_sourceBlankPrecedenceOverInvalidTimestamp() {
        // ProgressArbiter.kt:93-99 来源空白先返回；:100-106 时间戳判定在其后
        val bad = snap(chapter = 0, position = 100, timestamp = 0L, source = "   ")
        val state = ProgressArbiter.arbitrate(bad, null, lengths)
        val rejected = asRejected(state)
        assertEquals(RejectReason.SOURCE_UNKNOWN, rejected.reason)
    }

    // ---- 待裁决步长 / 容差等值边界 ----

    /** 同章位置差恰好等于 FAR_AHEAD_POSITION_DELTA：达到「明显更远」，转待裁决。 */
    @Test
    fun pin_sameChapterPositionDeltaExactlyFarThresholdPending() {
        // ProgressArbiter.kt:199-201 同章 position 差 >= FAR_AHEAD_POSITION_DELTA 即更远
        // ProgressConflictState.kt:186 FAR_AHEAD_POSITION_DELTA = 256（兜底，沿用既有实现）
        val newer = snap(chapter = 1, position = 100, timestamp = 500_000L, source = "device-a")
        val olderFarther = snap(chapter = 1, position = 356, timestamp = 100_000L, source = "device-b")
        val state = ProgressArbiter.arbitrate(newer, olderFarther, lengths)
        val pending = asPending(state)
        assertEquals(PendingReason.STALE_BUT_FARTHER, pending.reason)
    }

    /** 同章位置差小于步长一步：属翻页抖动，不触发待裁决，仍按时间戳采纳新者。 */
    @Test
    fun pin_sameChapterPositionDeltaBelowFarThresholdAdoptsNewer() {
        // ProgressArbiter.kt:200 差值 < FAR_AHEAD_POSITION_DELTA 不算更远；:169 采纳新者
        val newer = snap(chapter = 1, position = 100, timestamp = 500_000L, source = "device-a")
        val olderNear = snap(chapter = 1, position = 355, timestamp = 100_000L, source = "device-b")
        val state = ProgressArbiter.arbitrate(newer, olderNear, lengths)
        val adopted = asAdopted(state)
        assertEquals(newer, adopted.winner)
        assertEquals(AdoptReason.NEWER_TIMESTAMP, adopted.reason)
    }

    /** 时间戳落后恰好等于漂移容差：不满足「超过」，不转待裁决，采纳新者。 */
    @Test
    fun pin_lagExactlyDriftThresholdAdoptsNewer() {
        // ProgressArbiter.kt:165 lag > TIMESTAMP_DRIFT_THRESHOLD_MS（等值不触发）
        // ProgressConflictState.kt:177 TIMESTAMP_DRIFT_THRESHOLD_MS = 300_000L（兜底，沿用既有实现）
        val newer = snap(chapter = 1, position = 100, timestamp = 400_000L, source = "device-a")
        val olderFarther = snap(chapter = 1, position = 600, timestamp = 100_000L, source = "device-b")
        val state = ProgressArbiter.arbitrate(newer, olderFarther, lengths)
        val adopted = asAdopted(state)
        assertEquals(newer, adopted.winner)
        assertEquals(AdoptReason.NEWER_TIMESTAMP, adopted.reason)
    }

    /** 交换双候选入参，待裁决槽位保留原始入参顺序；终态理由一致。 */
    @Test
    fun pin_pendingKeepsOriginalArgumentOrderOnSwap() {
        // ProgressArbiter.kt:160 Pending(x, y, reason) 原样保留入参顺序，不按时间戳重排
        val newer = snap(chapter = 1, position = 100, timestamp = 500_000L, source = "device-a")
        val olderFarther = snap(chapter = 1, position = 600, timestamp = 100_000L, source = "device-b")

        val first = asPending(ProgressArbiter.arbitrate(newer, olderFarther, lengths))
        val swapped = asPending(ProgressArbiter.arbitrate(olderFarther, newer, lengths))

        assertEquals(newer, first.left)
        assertEquals(olderFarther, first.right)
        assertEquals(olderFarther, swapped.left)
        assertEquals(newer, swapped.right)
        assertEquals(first.reason, swapped.reason)
    }

    // ---- 首帧态 / 事件坏快照 ----

    /** 首帧状态为无冲突；无候选可裁，不猜默认位置。 */
    @Test
    fun pin_initialStateNoConflict() {
        // ProgressArbiter.kt:30 initial() = ProgressConflictState.NoConflict
        assertTrue(ProgressArbiter.initial() is ProgressConflictState.NoConflict)
    }

    /** 事件入口 Offer 坏快照：校验不通过落拒绝态，比较链不启动。 */
    @Test
    fun pin_offerBadSnapshotThroughReduceRejected() {
        // ProgressArbiter.kt:43 Offer → arbitrate(event.snapshot, null, chapterLengths)
        val bad = snap(chapter = 0, position = 100, timestamp = 0L, source = "device-a")
        val state = ProgressArbiter.reduce(
            ProgressArbiter.initial(),
            ProgressConflictEvent.Offer(bad),
            lengths,
        )
        val rejected = asRejected(state)
        assertEquals(RejectReason.TIMESTAMP_INVALID, rejected.reason)
    }
}
