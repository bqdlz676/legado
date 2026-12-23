package io.legado.app.core.host.shelfmutule

import kotlin.math.min

/**
 * 书架托块状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，托块钳制、
 * 悬挑承载折算与脱空判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① blockCount 钳到 [1, 20]，越界计 clamped。
 * - ② insetMm 钳到 [10, 120]，越界计 clamped。
 * - ③ bearing = min(1, 托块数/20×0.5 + 嵌墙深/120×0.5)，钳到 [0, 1]。
 * - ④ insetMm < 30 时 hollow=true，计 hollow。
 * - ⑤ 同托块同嵌墙深幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / hollow）/ Empty（未设托块）/ Failed。
 */
class ShelfmutuleHost {

    private companion object {
        /** 托块数下限（判据①）。 */
        const val BLOCK_MIN = 1

        /** 托块数上限（判据①）。 */
        const val BLOCK_MAX = 20

        /** 嵌墙深下限（判据②）。 */
        const val INSET_MIN = 10f

        /** 嵌墙深上限（判据②）。 */
        const val INSET_MAX = 120f

        /** 托块折算分母：满悬挑承载对应 20 托块（判据③）。 */
        const val BLOCK_BASE = 20f

        /** 嵌墙深折算分母：满悬挑承载对应 120mm 嵌墙深（判据③）。 */
        const val INSET_BASE = 120f

        /** 托块权重（判据③）。 */
        const val BLOCK_WEIGHT = 0.5f

        /** 嵌墙深权重（判据③）。 */
        const val INSET_WEIGHT = 0.5f

        /** 悬挑承载归一上限（判据③）。 */
        const val BEARING_MAX = 1f

        /** 脱空阈值：嵌墙深严格小于该值判脱空（判据④）。 */
        const val HOLLOW_THRESHOLD = 30f
    }

    /** 当前托块快照（不可变，外部只读）。 */
    var state: MutuleState = MutuleState(
        spec = MutuleSpec(blockCount = 0, insetMm = 0f),
        bearing = 0f,
        hollow = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfmutuleStage = ShelfmutuleStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfmutuleMark = ShelfmutuleMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfmutuleStats = ShelfmutuleStats.Empty
        private set

    /** 当前托块数（已钳制）。 */
    private var blockCount: Int = 0

    /** 当前嵌墙深（已钳制）。 */
    private var insetMm: Float = 0f

    /** 是否已设托块数（判据⑥ Empty 口径）。 */
    private var blocksKnown: Boolean = false

    /** 是否已设嵌墙深；未上报前脱空标记不触发，避免 0 嵌墙深误报。 */
    private var insetKnown: Boolean = false

    /** 当前脱空标记（快照回读）。 */
    private var hollow: Boolean = false

    /** 当前悬挑承载（快照回读）。 */
    private var bearing: Float = 0f

    /** 上一条原始托块数；用于判据⑤幂等比对。 */
    private var rawBlocks: Int? = null

    /** 上一条原始嵌墙深；用于判据⑤幂等比对。 */
    private var rawInset: Float? = null

    /** 降级置位：发生过 clamped / hollow 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfmutuleEvent): MutuleState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfmutuleEvent.SetBlocks -> onSetBlocks(event.n)
            is ShelfmutuleEvent.SetInset -> onSetInset(event.i)
            ShelfmutuleEvent.Reset -> onReset()
        }
    }

    private fun onSetBlocks(n: Int): MutuleState {
        if (stage == ShelfmutuleStage.Failed) {
            return reject()
        }
        blocksKnown = true

        // 判据⑤：连续同托块同嵌墙深幂等，早退不改状态，避免重复累加脱空 / 钳制计数。
        val idempotent = rawBlocks != null && rawBlocks == n && rawInset != null && rawInset == insetMm
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfmutuleMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < BLOCK_MIN || n > BLOCK_MAX
        blockCount = n.coerceIn(BLOCK_MIN, BLOCK_MAX)
        rawBlocks = n
        rawInset = insetMm

        recomputeBearing()
        hollow = insetKnown && insetMm < HOLLOW_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfmutuleMark.CLAMPED
            }
            hollow -> {
                degraded = true
                stats = stats.copy(hollowCount = stats.hollowCount + 1)
                lastMark = ShelfmutuleMark.HOLLOW
            }
            else -> lastMark = ShelfmutuleMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetInset(i: Float): MutuleState {
        if (stage == ShelfmutuleStage.Failed) {
            return reject()
        }
        // 判据⑥：未设托块数时嵌墙深上报被拒，快照保持 Empty。
        if (!blocksKnown) {
            return reject()
        }
        if (i.isNaN() || i.isInfinite()) {
            fail("嵌墙深非有限值：$i")
            return state
        }

        // 判据⑤：连续同嵌墙深同托块幂等，早退不改状态。
        val idempotent = rawBlocks != null && rawInset != null && rawInset == i
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfmutuleMark.IDEMPOTENT
            return publish()
        }

        val clamped = i < INSET_MIN || i > INSET_MAX
        insetMm = i.coerceIn(INSET_MIN, INSET_MAX)
        insetKnown = true
        rawInset = i

        recomputeBearing()
        hollow = insetMm < HOLLOW_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfmutuleMark.CLAMPED
            }
            hollow -> {
                degraded = true
                stats = stats.copy(hollowCount = stats.hollowCount + 1)
                lastMark = ShelfmutuleMark.HOLLOW
            }
            else -> lastMark = ShelfmutuleMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): MutuleState {
        blockCount = 0
        insetMm = 0f
        blocksKnown = false
        insetKnown = false
        hollow = false
        bearing = 0f
        rawBlocks = null
        rawInset = null
        degraded = false
        stage = ShelfmutuleStage.Empty
        reason = null
        lastMark = ShelfmutuleMark.PLAIN
        return publish()
    }

    /** 判据③：悬挑承载 = min(1, 托块数/20×0.5 + 嵌墙深/120×0.5)，再钳到 [0, 1]。 */
    private fun recomputeBearing() {
        val blockRatio = blockCount.toFloat() / BLOCK_BASE
        val insetRatio = insetMm / INSET_BASE
        val raw = blockRatio * BLOCK_WEIGHT + insetRatio * INSET_WEIGHT
        bearing = min(BEARING_MAX, raw.coerceIn(0f, BEARING_MAX))
    }

    private fun refreshStage() {
        if (stage == ShelfmutuleStage.Failed) {
            return
        }
        stage = when {
            !blocksKnown -> ShelfmutuleStage.Empty
            degraded -> ShelfmutuleStage.Degraded
            else -> ShelfmutuleStage.Ready
        }
    }

    private fun reject(): MutuleState {
        lastMark = ShelfmutuleMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // INVALID 收口独立于拒数：非有限输入进 Failed，不计 rejectedCount，待 Reset 或接线侧复位。
        reason = reasonText
        stage = ShelfmutuleStage.Failed
        lastMark = ShelfmutuleMark.INVALID
    }

    private fun publish(): MutuleState {
        state = MutuleState(
            spec = MutuleSpec(blockCount = blockCount, insetMm = insetMm),
            bearing = bearing,
            hollow = hollow,
        )
        return state
    }
}
