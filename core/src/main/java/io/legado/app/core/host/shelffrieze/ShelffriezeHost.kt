package io.legado.app.core.host.shelffrieze

import kotlin.math.min

/**
 * 檐壁状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，壁高与浮雕块数
 * 钳制、叙事节奏折算与断裂判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① bandHeightMm 钳到 [40, 400]，越界计 clamped。
 * - ② reliefBlockCount 钳到 [1, 24]，越界计 clamped。
 * - ③ narrative = min(1, 壁高/400×0.5 + 块数/24×0.5)，钳到 [0, 1]。
 * - ④ 块数为偶数时 interrupted = true，计 interrupted。
 * - ⑤ 同高度同块数重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / interrupted）/ Empty（未设壁高）/ Failed。
 */
class ShelffriezeHost {

    private companion object {
        /** 壁带高度下限（毫米，判据①）。 */
        const val HEIGHT_MIN = 40f

        /** 壁带高度上限（毫米，判据①）。 */
        const val HEIGHT_MAX = 400f

        /** 浮雕块数下限（判据②）。 */
        const val BLOCKS_MIN = 1

        /** 浮雕块数上限（判据②）。 */
        const val BLOCKS_MAX = 24

        /** 壁高折算分母：满叙事对应壁高 400mm（判据③）。 */
        const val HEIGHT_BASE = 400f

        /** 壁高权重（判据③）。 */
        const val HEIGHT_WEIGHT = 0.5f

        /** 块数折算分母：满叙事对应 24 块（判据③）。 */
        const val BLOCKS_BASE = 24f

        /** 块数权重（判据③）。 */
        const val BLOCKS_WEIGHT = 0.5f

        /** 叙事节奏归一上限（判据③）。 */
        const val NARRATIVE_MAX = 1f
    }

    /** 当前檐壁快照（不可变，外部只读）。 */
    var state: FriezeState = FriezeState(
        spec = FriezeSpec(bandHeightMm = HEIGHT_MIN, reliefBlockCount = BLOCKS_MIN),
        narrative = 0f,
        interrupted = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelffriezeStage = ShelffriezeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelffriezeMark = ShelffriezeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelffriezeStats = ShelffriezeStats.Empty
        private set

    /** 当前壁高（已钳制）。 */
    private var height: Float = HEIGHT_MIN

    /** 当前浮雕块数（已钳制）。 */
    private var blocks: Int = BLOCKS_MIN

    /** 是否已设壁高（判据⑥ Empty 口径）。 */
    private var heightKnown: Boolean = false

    /** 当前断裂标记（快照回读）。 */
    private var interrupted: Boolean = false

    /** 当前叙事节奏（快照回读）。 */
    private var narrative: Float = 0f

    /** 上一条原始壁高；用于判据⑤幂等比对。 */
    private var rawHeight: Float? = null

    /** 上一条原始块数；用于判据⑤幂等比对。 */
    private var rawBlocks: Int? = null

    /** 降级置位：发生过 clamped / interrupted 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelffriezeEvent): FriezeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelffriezeEvent.SetHeight -> onSetHeight(event.v)
            is ShelffriezeEvent.SetBlocks -> onSetBlocks(event.n)
            ShelffriezeEvent.Reset -> onReset()
        }
    }

    private fun onSetHeight(v: Float): FriezeState {
        if (stage == ShelffriezeStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("壁带高度非有限值：$v")
            return state
        }

        val clamped = v < HEIGHT_MIN || v > HEIGHT_MAX
        val prevRaw = rawHeight
        height = v.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        rawHeight = v
        heightKnown = true

        recompute()
        interrupted = isInterrupted()
        // 判据⑤：仅非钳制的同参重复早退判幂等；钳制重复仍按判据①每次计 clamped，不记幂等。
        val idempotent = !clamped && prevRaw != null && prevRaw == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelffriezeMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelffriezeMark.CLAMPED
            }
            interrupted -> {
                // 断裂归属块数维度：壁高事件只回读标记，不重复累计 interruptedCount。
                degraded = true
                lastMark = ShelffriezeMark.INTERRUPTED
            }
            else -> lastMark = ShelffriezeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBlocks(n: Int): FriezeState {
        if (stage == ShelffriezeStage.Failed) {
            return reject()
        }
        // 判据⑥：未设壁高时块数上报被拒，快照保持 Empty。
        if (!heightKnown) {
            return reject()
        }

        val clamped = n < BLOCKS_MIN || n > BLOCKS_MAX
        val prevRaw = rawBlocks
        blocks = n.coerceIn(BLOCKS_MIN, BLOCKS_MAX)
        rawBlocks = n

        recompute()
        interrupted = isInterrupted()
        // 判据⑤：仅非钳制的同参重复早退判幂等；钳制重复仍按判据①每次计 clamped，不记幂等。
        val idempotent = !clamped && prevRaw != null && prevRaw == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelffriezeMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelffriezeMark.CLAMPED
            }
            interrupted -> {
                degraded = true
                stats = stats.copy(interruptedCount = stats.interruptedCount + 1)
                lastMark = ShelffriezeMark.INTERRUPTED
            }
            else -> lastMark = ShelffriezeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): FriezeState {
        height = HEIGHT_MIN
        blocks = BLOCKS_MIN
        heightKnown = false
        interrupted = false
        narrative = 0f
        rawHeight = null
        rawBlocks = null
        degraded = false
        stage = ShelffriezeStage.Empty
        reason = null
        lastMark = ShelffriezeMark.PLAIN
        return publish()
    }

    /** 判据③：叙事 = min(1, 壁高/400×0.5 + 块数/24×0.5)，再钳到 [0, 1]。 */
    private fun recompute() {
        val heightTerm = height / HEIGHT_BASE * HEIGHT_WEIGHT
        val blockTerm = blocks.toFloat() / BLOCKS_BASE * BLOCKS_WEIGHT
        narrative = min(NARRATIVE_MAX, (heightTerm + blockTerm).coerceIn(0f, NARRATIVE_MAX))
    }

    /** 判据④：块数为偶数判叙事断裂。 */
    private fun isInterrupted(): Boolean {
        return blocks % 2 == 0
    }

    private fun refreshStage() {
        if (stage == ShelffriezeStage.Failed) {
            return
        }
        stage = when {
            !heightKnown -> ShelffriezeStage.Empty
            degraded -> ShelffriezeStage.Degraded
            else -> ShelffriezeStage.Ready
        }
    }

    private fun reject(): FriezeState {
        lastMark = ShelffriezeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelffriezeStage.Failed
        lastMark = ShelffriezeMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): FriezeState {
        state = FriezeState(
            spec = FriezeSpec(bandHeightMm = height, reliefBlockCount = blocks),
            narrative = narrative,
            interrupted = interrupted,
        )
        return state
    }
}
