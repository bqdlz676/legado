package io.legado.app.core.host.readingmews

import kotlin.math.min

/**
 * 阅读鹰舍改书库状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，格位钳制、
 * 藏书容量折算与逼仄判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① stallCount 钳到 [2, 24]，越界计 clamped。
 * - ② aisleWidthMm 钳到 [600, 2400]，越界计 clamped。
 * - ③ capacity = min(1, 格位/24×0.6 + 廊道/2400×0.4)，钳到 [0, 1]。
 * - ④ aisleWidthMm < 800 时 cramped=true，计 cramped。
 * - ⑤ 同格同廊幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / cramped）/ Empty（未设格位）/ Failed。
 */
class ReadingmewsHost {

    private companion object {
        /** 格位数下限（判据①）。 */
        const val STALL_MIN = 2

        /** 格位数上限（判据①）。 */
        const val STALL_MAX = 24

        /** 廊道宽下限（判据②）。 */
        const val AISLE_MIN = 600f

        /** 廊道宽上限（判据②）。 */
        const val AISLE_MAX = 2400f

        /** 格位折算分母：满藏书容量对应 24 格位（判据③）。 */
        const val STALL_BASE = 24f

        /** 廊道折算分母：满藏书容量对应廊道 2400mm（判据③）。 */
        const val AISLE_BASE = 2400f

        /** 格位权重（判据③）。 */
        const val STALL_WEIGHT = 0.6f

        /** 廊道权重（判据③）。 */
        const val AISLE_WEIGHT = 0.4f

        /** 藏书容量归一上限（判据③）。 */
        const val CAP_MAX = 1f

        /** 逼仄阈值：廊道宽严格小于该值判逼仄（判据④）。 */
        const val CRAMP_GATE = 800f
    }

    /** 当前鹰舍书库快照（不可变，外部只读）。 */
    var state: MewsState = MewsState(
        spec = MewsSpec(stallCount = 0, aisleWidthMm = 0f),
        capacity = 0f,
        cramped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingmewsStage = ReadingmewsStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingmewsMark = ReadingmewsMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingmewsStats = ReadingmewsStats.Empty
        private set

    /** 当前格位数（已钳制）。 */
    private var stallCount: Int = 0

    /** 当前廊道宽（已钳制）。 */
    private var aisleMm: Float = 0f

    /** 是否已设格位数（判据⑥ Empty 口径）。 */
    private var stallsKnown: Boolean = false

    /** 当前逼仄标记（快照回读）。 */
    private var cramped: Boolean = false

    /** 当前藏书容量（快照回读）。 */
    private var capacity: Float = 0f

    /** 上一条原始格位数；用于判据⑤幂等比对。 */
    private var rawStalls: Int? = null

    /** 上一条原始廊道宽；用于判据⑤幂等比对。 */
    private var rawAisle: Float? = null

    /** 降级置位：发生过 clamped / cramped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingmewsEvent): MewsState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingmewsEvent.SetStalls -> onSetStalls(event.n)
            is ReadingmewsEvent.SetAisle -> onSetAisle(event.w)
            ReadingmewsEvent.Reset -> onReset()
        }
    }

    private fun onSetStalls(n: Int): MewsState {
        if (stage == ReadingmewsStage.Failed) {
            return reject()
        }
        stallsKnown = true

        // 判据⑤：连续同格同廊幂等，早退不改状态，避免重复累加逼仄 / 钳制计数。
        val idempotent = rawStalls != null && rawStalls == n && rawAisle != null && rawAisle == aisleMm
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingmewsMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < STALL_MIN || n > STALL_MAX
        stallCount = n.coerceIn(STALL_MIN, STALL_MAX)
        rawStalls = n
        rawAisle = aisleMm

        recomputeCapacity()
        cramped = aisleMm < CRAMP_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingmewsMark.CLAMPED
            }
            cramped -> {
                degraded = true
                stats = stats.copy(crampedCount = stats.crampedCount + 1)
                lastMark = ReadingmewsMark.CRAMPED
            }
            else -> lastMark = ReadingmewsMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAisle(w: Float): MewsState {
        if (stage == ReadingmewsStage.Failed) {
            return reject()
        }
        // 判据⑥：未设格位时廊道上报被拒，快照保持 Empty。
        if (!stallsKnown) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("廊道宽非有限值：$w")
            return state
        }

        // 判据⑤：连续同廊同格幂等，早退不改状态。
        val idempotent = rawStalls != null && rawAisle != null && rawAisle == w
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingmewsMark.IDEMPOTENT
            return publish()
        }

        val clamped = w < AISLE_MIN || w > AISLE_MAX
        aisleMm = w.coerceIn(AISLE_MIN, AISLE_MAX)
        rawAisle = w

        recomputeCapacity()
        cramped = aisleMm < CRAMP_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingmewsMark.CLAMPED
            }
            cramped -> {
                degraded = true
                stats = stats.copy(crampedCount = stats.crampedCount + 1)
                lastMark = ReadingmewsMark.CRAMPED
            }
            else -> lastMark = ReadingmewsMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): MewsState {
        stallCount = 0
        aisleMm = 0f
        stallsKnown = false
        cramped = false
        capacity = 0f
        rawStalls = null
        rawAisle = null
        degraded = false
        stage = ReadingmewsStage.Empty
        reason = null
        lastMark = ReadingmewsMark.PLAIN
        return publish()
    }

    /** 判据③：藏书容量 = min(1, 格位/24×0.6 + 廊道/2400×0.4)，再钳到 [0, 1]。 */
    private fun recomputeCapacity() {
        val stallRatio = stallCount.toFloat() / STALL_BASE
        val aisleRatio = aisleMm / AISLE_BASE
        val raw = stallRatio * STALL_WEIGHT + aisleRatio * AISLE_WEIGHT
        capacity = min(CAP_MAX, raw.coerceIn(0f, CAP_MAX))
    }

    private fun refreshStage() {
        if (stage == ReadingmewsStage.Failed) {
            return
        }
        stage = when {
            !stallsKnown -> ReadingmewsStage.Empty
            degraded -> ReadingmewsStage.Degraded
            else -> ReadingmewsStage.Ready
        }
    }

    private fun reject(): MewsState {
        lastMark = ReadingmewsMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingmewsStage.Failed
        lastMark = ReadingmewsMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): MewsState {
        state = MewsState(
            spec = MewsSpec(stallCount = stallCount, aisleWidthMm = aisleMm),
            capacity = capacity,
            cramped = cramped,
        )
        return state
    }
}
