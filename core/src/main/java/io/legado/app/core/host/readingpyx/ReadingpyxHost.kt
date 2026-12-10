package io.legado.app.core.host.readingpyx

import kotlin.math.min

/**
 * 阅读圣饼匣柜状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，匣格数与锁舌数
 * 钳制、启闭庄重折算与卡涩判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① compartmentCount 钳到 [1, 12]，越界计 clamped。
 * - ② latchCount 钳到 [1, 6]，越界计 clamped。
 * - ③ solemnity = min(1, 匣格/12×0.5 + 锁舌/6×0.5)，钳到 [0, 1]。
 * - ④ 锁舌 ≥ 5 且匣格 > 8 时 sticking=true，计 sticking。
 * - ⑤ 同匣格同锁舌重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / sticking）/ Empty（未设匣格）/ Failed。
 */
class ReadingpyxHost {

    private companion object {
        /** 匣格下限（判据①）。 */
        const val COMP_MIN = 1

        /** 匣格上限（判据①）。 */
        const val COMP_MAX = 12

        /** 锁舌下限（判据②）。 */
        const val LATCH_MIN = 1

        /** 锁舌上限（判据②）。 */
        const val LATCH_MAX = 6

        /** 匣格折算分母：满庄重对应匣格 12（判据③）。 */
        const val COMP_BASE = 12f

        /** 锁舌折算分母：满庄重对应锁舌 6（判据③）。 */
        const val LATCH_BASE = 6f

        /** 匣格权重（判据③）。 */
        const val COMP_WEIGHT = 0.5f

        /** 锁舌权重（判据③）。 */
        const val LATCH_WEIGHT = 0.5f

        /** 庄重归一上限（判据③）。 */
        const val SOLEMNITY_MAX = 1f

        /** 卡涩锁舌阈值：≥ 该值参与卡涩判定（判据④，含等号）。 */
        const val STICK_LATCH_GATE = 5

        /** 卡涩匣格阈值：严格大于该值参与卡涩判定（判据④）。 */
        const val STICK_COMP_GATE = 8
    }

    /** 当前匣柜快照（不可变，外部只读）。 */
    var state: PyxState = PyxState(
        spec = PyxSpec(compartmentCount = COMP_MIN, latchCount = LATCH_MIN),
        solemnity = 0f,
        sticking = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingpyxStage = ReadingpyxStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingpyxMark = ReadingpyxMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingpyxStats = ReadingpyxStats.Empty
        private set

    /** 当前匣格数（已钳制）。 */
    private var compartments: Int = COMP_MIN

    /** 当前锁舌数（已钳制）。 */
    private var latches: Int = LATCH_MIN

    /** 是否已设匣格数（判据⑥ Empty 口径）。 */
    private var compKnown: Boolean = false

    /** 是否已设锁舌数；未设前庄重折算锁舌项取 0，避免默认下限误计。 */
    private var latchKnown: Boolean = false

    /** 当前卡涩标记（快照回读）。 */
    private var sticking: Boolean = false

    /** 当前启闭庄重（快照回读）。 */
    private var solemnity: Float = 0f

    /** 上一条原始匣格数；用于判据⑤幂等比对。 */
    private var rawComp: Int? = null

    /** 上一条原始锁舌数；用于判据⑤幂等比对。 */
    private var rawLatch: Int? = null

    /** 降级置位：发生过 clamped / sticking 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingpyxEvent): PyxState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingpyxEvent.SetCompartments -> onSetCompartments(event.n)
            is ReadingpyxEvent.SetLatches -> onSetLatches(event.l)
            ReadingpyxEvent.Reset -> onReset()
        }
    }

    private fun onSetCompartments(n: Int): PyxState {
        if (stage == ReadingpyxStage.Failed) {
            return reject()
        }

        val clamped = n < COMP_MIN || n > COMP_MAX
        compartments = n.coerceIn(COMP_MIN, COMP_MAX)
        val idempotent = rawComp != null && rawLatch != null && rawComp == n && rawLatch == latches
        rawComp = n
        compKnown = true

        recomputeSolemnity()
        sticking = isSticking()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingpyxMark.CLAMPED
            }
            sticking -> {
                // 卡涩归属锁舌维度：匣格事件只回读标记，不重复累计 stickingCount。
                degraded = true
                lastMark = ReadingpyxMark.STICKING
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingpyxMark.IDEMPOTENT
            }
            else -> lastMark = ReadingpyxMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLatches(l: Int): PyxState {
        if (stage == ReadingpyxStage.Failed) {
            return reject()
        }
        // 判据⑥：未设匣格时锁舌上报被拒，快照保持 Empty。
        if (!compKnown) {
            return reject()
        }

        val clamped = l < LATCH_MIN || l > LATCH_MAX
        latches = l.coerceIn(LATCH_MIN, LATCH_MAX)
        latchKnown = true
        val idempotent = rawComp != null && rawLatch != null && rawLatch == l && rawComp == compartments
        rawLatch = l

        recomputeSolemnity()
        sticking = isSticking()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingpyxMark.CLAMPED
            }
            sticking -> {
                degraded = true
                stats = stats.copy(stickingCount = stats.stickingCount + 1)
                lastMark = ReadingpyxMark.STICKING
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingpyxMark.IDEMPOTENT
            }
            else -> lastMark = ReadingpyxMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): PyxState {
        compartments = COMP_MIN
        latches = LATCH_MIN
        compKnown = false
        latchKnown = false
        sticking = false
        solemnity = 0f
        rawComp = null
        rawLatch = null
        degraded = false
        stage = ReadingpyxStage.Empty
        reason = null
        lastMark = ReadingpyxMark.PLAIN
        return publish()
    }

    /** 判据③：庄重 = min(1, 匣格/12×0.5 + 锁舌/6×0.5)，再钳到 [0, 1]。 */
    private fun recomputeSolemnity() {
        val compRatio = compartments.toFloat() / COMP_BASE
        val latchRatio = (if (latchKnown) latches else LATCH_MIN).toFloat() / LATCH_BASE
        val raw = compRatio * COMP_WEIGHT + latchRatio * LATCH_WEIGHT
        solemnity = min(SOLEMNITY_MAX, raw.coerceIn(0f, SOLEMNITY_MAX))
    }

    /** 判据④：锁舌 ≥5 且匣格 > 8 判卡涩；两项均钳制后取值，不会越界。 */
    private fun isSticking(): Boolean {
        return latches >= STICK_LATCH_GATE && compartments > STICK_COMP_GATE
    }

    private fun refreshStage() {
        if (stage == ReadingpyxStage.Failed) {
            return
        }
        stage = when {
            !compKnown -> ReadingpyxStage.Empty
            degraded -> ReadingpyxStage.Degraded
            else -> ReadingpyxStage.Ready
        }
    }

    private fun reject(): PyxState {
        lastMark = ReadingpyxMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingpyxStage.Failed
        lastMark = ReadingpyxMark.INVALID
        // INVALID 收口不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
    }

    private fun publish(): PyxState {
        state = PyxState(
            spec = PyxSpec(compartmentCount = compartments, latchCount = latches),
            solemnity = solemnity,
            sticking = sticking,
        )
        return state
    }
}
