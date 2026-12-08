package io.legado.app.core.host.shelfcymatium2

import kotlin.math.min

/**
 * 反曲线状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，弧弯深 / 卷挑档钳制、
 * 浪形扫过度折算与扫过达成判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型、不做 IO / 日志 / 随机）。
 *
 * 迁移要点（对应派单判据）：
 * - ① curveDepth 钳到 [0, 1]，越界计 clamped。
 * - ② rollCount 钳到 [1, 6]，越界计 clamped。
 * - ③ sweep = min(1, 弧弯深×0.8 + 已卷次×0.04)，钳到 [0, 1]。
 * - ④ Roll 后 rolls += 1；sweep > 0.8 入 Swept（判据④）。
 * - ⑤ 连续同参幂等，计 idempotent。
 * - ⑥ Plain / Curved / Swept / Reset 四态穷尽。
 */
class Shelfcymatium2Host(initial: CymatiumSpec) {

    private companion object {
        /** 弧弯深下限（判据①）。 */
        const val DEPTH_MIN = 0f

        /** 弧弯深上限（判据①）。 */
        const val DEPTH_MAX = 1f

        /** 卷挑档下限（判据②）。 */
        const val ROLL_MIN = 1

        /** 卷挑档上限（判据②）。 */
        const val ROLL_MAX = 6

        /** 弧弯深项权重（判据③）。 */
        const val DEPTH_WEIGHT = 0.8f

        /** 已卷次项权重（判据③）。 */
        const val ROLL_WEIGHT = 0.04f

        /** 扫过度上限（判据③）。 */
        const val SWEEP_MAX = 1f

        /** 扫过达成闸门（判据④）：sweep 严格大于此值入 Swept。 */
        const val SWEPT_GATE = 0.8f
    }

    /** 构造初始规格，Reset 回此口径。 */
    private val seed: CymatiumSpec = clampSpec(initial)

    /** 当前弧弯深（已钳制）。 */
    private var curveDepth: Float = seed.curveDepth

    /** 当前卷挑档（已钳制）。 */
    private var rollCount: Int = seed.rollCount

    /** 当前已卷次数（判据④回读）。 */
    private var rolls: Int = 0

    /** 当前浪形扫过度（快照回读）。 */
    private var sweep: Float = computeSweep(seed.curveDepth, rolls)

    /** 上一条原始弧弯深；判据⑤幂等比对。 */
    private var rawCurve: Float? = null

    /** 上一条原始卷挑档；判据⑤幂等比对。 */
    private var rawRolls: Int? = null

    /** 宿主显式状态：Plain / Curved / Swept / Reset。 */
    var stage: CymatiumStage = CymatiumStage.Plain
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CymatiumMark = CymatiumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Shelfcymatium2Stats = Shelfcymatium2Stats.Empty
        private set

    /** 当前反曲线快照（不可变，外部只读）。 */
    val state: CymatiumState
        get() = snapshot()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: CymatiumEvent): CymatiumState {
        stats = stats.bump("eventTotal")
        return when (event) {
            is CymatiumEvent.SetCurve -> onSetCurve(event.c)
            is CymatiumEvent.SetRolls -> onSetRolls(event.n)
            CymatiumEvent.Roll -> onRoll()
            CymatiumEvent.Reset -> onReset()
        }
    }

    /** 当前快照显式出口：与 [dispatch] 回读同一不可变实例口径。 */
    fun snapshot(): CymatiumState = CymatiumState(
        spec = CymatiumSpec(curveDepth = curveDepth, rollCount = rollCount),
        sweep = sweep,
        rolls = rolls,
    )

    private fun onSetCurve(c: Float): CymatiumState {
        if (!c.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同弧弯深幂等，早退不改状态，避免重复累计钳制计数。
        val idempotent = rawCurve != null && rawCurve == c
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = CymatiumMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = c < DEPTH_MIN || c > DEPTH_MAX
        curveDepth = c.coerceIn(DEPTH_MIN, DEPTH_MAX)
        rawCurve = c
        recomputeSweep()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = CymatiumMark.CLAMPED
        } else {
            lastMark = CymatiumMark.PLAIN
        }
        stats = stats.bump("successCount")
        refreshStageAfterParam()
        return snapshot()
    }

    private fun onSetRolls(n: Int): CymatiumState {
        // 判据⑤：连续同卷挑档幂等，早退不改状态。
        val idempotent = rawRolls != null && rawRolls == n
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = CymatiumMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = n < ROLL_MIN || n > ROLL_MAX
        rollCount = n.coerceIn(ROLL_MIN, ROLL_MAX)
        rawRolls = n
        recomputeSweep()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = CymatiumMark.CLAMPED
        } else {
            lastMark = CymatiumMark.PLAIN
        }
        stats = stats.bump("successCount")
        refreshStageAfterParam()
        return snapshot()
    }

    private fun onRoll(): CymatiumState {
        // 判据④：卷挑一次落一卷，扫过度越过 0.8 闸门即扫过达成。
        rolls += 1
        recomputeSweep()
        if (sweep > SWEPT_GATE) {
            stage = CymatiumStage.Swept
            lastMark = CymatiumMark.SWEPT
            stats = stats.bump("sweptCount")
        } else {
            stage = CymatiumStage.Curved
            lastMark = CymatiumMark.PLAIN
        }
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onReset(): CymatiumState {
        curveDepth = seed.curveDepth
        rollCount = seed.rollCount
        rolls = 0
        sweep = computeSweep(curveDepth, rolls)
        rawCurve = null
        rawRolls = null
        stage = CymatiumStage.Reset
        lastMark = CymatiumMark.PLAIN
        return snapshot()
    }

    /** 判据③：sweep = min(1, 弧弯深×0.8 + 已卷次×0.04)。 */
    private fun recomputeSweep() {
        sweep = computeSweep(curveDepth, rolls)
    }

    /** 调参后回读状态：Swept 为粘性态，未达扫过回落 Curved。 */
    private fun refreshStageAfterParam() {
        if (stage == CymatiumStage.Swept) {
            return
        }
        stage = CymatiumStage.Curved
    }

    private fun invalid(): CymatiumState {
        // 非有限输入进 INVALID 收口，不计 rejectedCount；拒数只记空态 / 非法下被挡回的动作。
        lastMark = CymatiumMark.INVALID
        stats = stats.bump("invalidCount")
        return snapshot()
    }

    private fun clampSpec(spec: CymatiumSpec): CymatiumSpec = CymatiumSpec(
        curveDepth = spec.curveDepth.coerceIn(DEPTH_MIN, DEPTH_MAX),
        rollCount = spec.rollCount.coerceIn(ROLL_MIN, ROLL_MAX),
    )

    private fun computeSweep(depth: Float, rolled: Int): Float =
        min(SWEEP_MAX, depth * DEPTH_WEIGHT + rolled * ROLL_WEIGHT)
}
