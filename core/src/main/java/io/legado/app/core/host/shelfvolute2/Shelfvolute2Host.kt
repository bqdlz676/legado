package io.legado.app.core.host.shelfvolute2

/**
 * 涡卷状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，松紧 / 圈数钳制、
 * 紧实度折算与成紧判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型、无协程 / IO / 日志 / 时间 / 随机）。
 *
 * 迁移要点（对应派单判据）：
 * - ① coilTightness ∈ [0, 1]，越界事件钳回区间并计 clamped。
 * - ② turnCount ∈ [1, 7]，越界事件钳回区间并计 clamped。
 * - ③ tightness = min(1, coil×0.72 + turns×0.035)，钳到 [0, 1]。
 * - ④ Wind 后 tightness 严格大于 0.78 入 Tight。
 * - ⑤ 连续同参幂等，计 idempotent。
 * - ⑥ Coiled / Winding / Tight / Reset 四态穷尽。
 */
class Shelfvolute2Host(initial: VoluteSpec) {

    private companion object {
        /** 松紧下限（判据①）。 */
        const val COIL_MIN = 0f

        /** 松紧上限（判据①）。 */
        const val COIL_MAX = 1f

        /** 圈数下限（判据②）。 */
        const val TURN_MIN = 1

        /** 圈数上限（判据②）。 */
        const val TURN_MAX = 7

        /** 松紧项权重（判据③）。 */
        const val COIL_WEIGHT = 0.72f

        /** 圈数项权重（判据③）。 */
        const val TURN_WEIGHT = 0.035f

        /** 紧实度上限（判据③）。 */
        const val TIGHTNESS_MAX = 1f

        /** 成紧闸门：紧实度严格大于 0.78 入 Tight（判据④）。 */
        const val TIGHT_GATE = 0.78f
    }

    /** 构造初始规格，Reset 回此口径。 */
    private val seed: VoluteSpec = initial

    /** 当前缠卷松紧（已钳制）。 */
    private var coil: Float = seed.coilTightness

    /** 当前绕圈数（已钳制）。 */
    private var turns: Int = seed.turnCount

    /** 当前紧实度（快照回读）。 */
    private var tightness: Float = derive(seed.coilTightness, seed.turnCount)

    /** 上一条原始松紧；判据⑤幂等比对。 */
    private var rawCoil: Float? = null

    /** 上一条原始圈数；判据⑤幂等比对。 */
    private var rawTurns: Int? = null

    /** 是否已完成过一次 Wind；判据⑤重复 Wind 幂等比对。 */
    private var woundOnce: Boolean = false

    /** 宿主显式状态：Coiled / Winding / Tight / Reset。 */
    var stage: VoluteStage = VoluteStage.Coiled
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: VoluteMark = VoluteMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Shelfvolute2Stats = Shelfvolute2Stats.Empty
        private set

    /** 当前涡卷快照（不可变，外部只读）。 */
    val state: VoluteState
        get() = snapshot()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: VoluteEvent): VoluteState {
        stats = stats.bump("eventTotal")
        return when (event) {
            is VoluteEvent.SetCoil -> onSetCoil(event.c)
            is VoluteEvent.SetTurns -> onSetTurns(event.n)
            VoluteEvent.Wind -> onWind()
            VoluteEvent.Reset -> onReset()
        }
    }

    /** 当前快照显式出口：与 [dispatch] 回读同一不可变实例口径。 */
    fun snapshot(): VoluteState = VoluteState(
        spec = VoluteSpec(coilTightness = coil, turnCount = turns),
        tightness = tightness,
        turns = turns,
    )

    private fun onSetCoil(c: Float): VoluteState {
        if (!c.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同松紧幂等，早退不改状态，避免重复累计钳制计数。
        val idempotent = rawCoil != null && rawCoil == c
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = VoluteMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = c < COIL_MIN || c > COIL_MAX
        coil = c.coerceIn(COIL_MIN, COIL_MAX)
        rawCoil = c
        recompute()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = VoluteMark.CLAMPED
        } else {
            lastMark = VoluteMark.PLAIN
        }
        stats = stats.bump("successCount")
        refreshStageAfterParam()
        return snapshot()
    }

    private fun onSetTurns(n: Int): VoluteState {
        // 判据⑤：连续同圈数幂等，早退不改状态。
        val idempotent = rawTurns != null && rawTurns == n
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = VoluteMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = n < TURN_MIN || n > TURN_MAX
        turns = n.coerceIn(TURN_MIN, TURN_MAX)
        rawTurns = n
        recompute()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = VoluteMark.CLAMPED
        } else {
            lastMark = VoluteMark.PLAIN
        }
        stats = stats.bump("successCount")
        refreshStageAfterParam()
        return snapshot()
    }

    private fun onWind(): VoluteState {
        // 判据⑤：已缠过一次再 Wind 幂等，状态未改。
        if (woundOnce) {
            stats = stats.bump("idempotentCount")
            lastMark = VoluteMark.IDEMPOTENT
            return snapshot()
        }
        woundOnce = true
        if (tightness > TIGHT_GATE) {
            stage = VoluteStage.Tight
            lastMark = VoluteMark.TIGHT
            stats = stats.bump("tightCount")
        } else {
            stage = VoluteStage.Winding
            lastMark = VoluteMark.PLAIN
        }
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onReset(): VoluteState {
        coil = seed.coilTightness
        turns = seed.turnCount
        tightness = derive(coil, turns)
        rawCoil = null
        rawTurns = null
        woundOnce = false
        stage = VoluteStage.Reset
        lastMark = VoluteMark.PLAIN
        return snapshot()
    }

    /** 判据③：tightness = min(1, coil×0.72 + turns×0.035)；派生量只走本处。 */
    private fun recompute() {
        tightness = derive(coil, turns)
    }

    /** 调参后回读状态：Tight 为粘性态，未缠过回落 Winding；初始 Coiled 只在首参前移出。 */
    private fun refreshStageAfterParam() {
        if (stage == VoluteStage.Tight || stage == VoluteStage.Reset) {
            return
        }
        stage = VoluteStage.Winding
    }

    private fun invalid(): VoluteState {
        // 非有限输入进 INVALID 收口，不计 rejectedCount；拒数只记空态 / 非法下被挡回的动作。
        lastMark = VoluteMark.INVALID
        stats = stats.bump("invalidCount")
        return snapshot()
    }

    private fun derive(coil: Float, turns: Int): Float =
        minOf(TIGHTNESS_MAX, coil * COIL_WEIGHT + turns * TURN_WEIGHT)
}
