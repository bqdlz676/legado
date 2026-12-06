package io.legado.app.core.host.shelfplinth2

/**
 * 勒脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，基底高 / 步数钳制、
 * 托底度折算与落定达成判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型、不做 IO / 日志 / 随机）。
 *
 * 迁移要点（对应派单判据）：
 * - ① baseHeight 钳到 [0, 1]，越界计 clamped。
 * - ② stepCount 钳到 [1, 4]，越界计 clamped。
 * - ③ footing = min(1, 基底高×0.85 + 步数×0.02)，钳到 [0, 1]。
 * - ④ Set 后 footing > 0.7 入 Set（判据④）。
 * - ⑤ 连续同参幂等，计 idempotent。
 * - ⑥ Loose / Bedded / Set / Reset 四态穷尽。
 */
class Shelfplinth2Host(initial: PlinthSpec) {

    private companion object {
        /** 基底高下限（判据①）。 */
        const val BASE_MIN = 0f

        /** 基底高上限（判据①）。 */
        const val BASE_MAX = 1f

        /** 步数下限（判据②）。 */
        const val STEP_MIN = 1

        /** 步数上限（判据②）。 */
        const val STEP_MAX = 4

        /** 基底高项权重（判据③）。 */
        const val BASE_WEIGHT = 0.85f

        /** 步数项权重（判据③）。 */
        const val STEP_WEIGHT = 0.02f

        /** 托底度上限（判据③）。 */
        const val FOOTING_MAX = 1f

        /** 落定闸门：footing 严格大于此值入 Set（判据④）。 */
        const val SET_GATE = 0.7f
    }

    /** 构造初始规格，Reset 回此口径。 */
    private val seed: PlinthSpec = clampSpec(initial)

    /** 当前基底高（已钳制）。 */
    private var base: Float = seed.baseHeight

    /** 当前步数（已钳制）。 */
    private var steps: Int = seed.stepCount

    /** 当前托底度（快照回读）。 */
    private var footing: Float = computeFooting(seed.baseHeight, seed.stepCount)

    /** 上一条原始基底高；判据⑤幂等比对。 */
    private var rawBase: Float? = null

    /** 上一条原始步数；判据⑤幂等比对。 */
    private var rawSteps: Int? = null

    /** 宿主显式状态：Loose / Bedded / Set / Reset。 */
    var stage: PlinthStage = PlinthStage.Loose
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: PlinthMark = PlinthMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Shelfplinth2Stats = Shelfplinth2Stats.Empty
        private set

    /** 当前勒脚快照（不可变，外部只读）。 */
    val state: PlinthState
        get() = snapshot()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfplinth2Event): PlinthState {
        stats = stats.bump("eventTotal")
        return when (event) {
            is Shelfplinth2Event.SetBase -> onSetBase(event.b)
            is Shelfplinth2Event.SetSteps -> onSetSteps(event.n)
            Shelfplinth2Event.Set -> onSet()
            Shelfplinth2Event.Reset -> onReset()
        }
    }

    /** 当前快照显式出口：与 [dispatch] 回读同一不可变实例口径。 */
    fun snapshot(): PlinthState = PlinthState(
        spec = PlinthSpec(baseHeight = base, stepCount = steps),
        footing = footing,
        steps = steps,
    )

    private fun onSetBase(b: Float): PlinthState {
        if (!b.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同基底高幂等，早退不改状态，避免重复累计钳制计数。
        val idempotent = rawBase != null && rawBase == b
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = PlinthMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = b < BASE_MIN || b > BASE_MAX
        base = b.coerceIn(BASE_MIN, BASE_MAX)
        rawBase = b
        recomputeFooting()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = PlinthMark.CLAMPED
        } else {
            lastMark = PlinthMark.PLAIN
        }
        stats = stats.bump("successCount")
        refreshStageAfterParam()
        return snapshot()
    }

    private fun onSetSteps(n: Int): PlinthState {
        // 判据⑤：连续同步数幂等，早退不改状态。
        val idempotent = rawSteps != null && rawSteps == n
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = PlinthMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = n < STEP_MIN || n > STEP_MAX
        steps = n.coerceIn(STEP_MIN, STEP_MAX)
        rawSteps = n
        recomputeFooting()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = PlinthMark.CLAMPED
        } else {
            lastMark = PlinthMark.PLAIN
        }
        stats = stats.bump("successCount")
        refreshStageAfterParam()
        return snapshot()
    }

    private fun onSet(): PlinthState {
        // 判据④：落定一次回读托底度，严格大于闸门即落定达成。
        recomputeFooting()
        if (footing > SET_GATE) {
            stage = PlinthStage.Set
            lastMark = PlinthMark.SET
            stats = stats.bump("setCount")
        } else {
            stage = PlinthStage.Bedded
            lastMark = PlinthMark.PLAIN
        }
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onReset(): PlinthState {
        base = seed.baseHeight
        steps = seed.stepCount
        footing = computeFooting(base, steps)
        rawBase = null
        rawSteps = null
        stage = PlinthStage.Reset
        lastMark = PlinthMark.PLAIN
        return snapshot()
    }

    /** 判据③：footing = min(1, 基底高×0.85 + 步数×0.02)。 */
    private fun recomputeFooting() {
        footing = computeFooting(base, steps)
    }

    /** 调参后回读状态：Set 为粘性态，未落定回落 Bedded。 */
    private fun refreshStageAfterParam() {
        if (stage == PlinthStage.Set) {
            return
        }
        stage = PlinthStage.Bedded
    }

    private fun invalid(): PlinthState {
        // 非有限输入进 INVALID 收口，不改快照、不计 rejectedCount；拒数只记空态 / 非法下被挡回的动作。
        lastMark = PlinthMark.INVALID
        stats = stats.bump("invalidCount")
        return snapshot()
    }

    private fun clampSpec(spec: PlinthSpec): PlinthSpec = PlinthSpec(
        baseHeight = spec.baseHeight.coerceIn(BASE_MIN, BASE_MAX),
        stepCount = spec.stepCount.coerceIn(STEP_MIN, STEP_MAX),
    )

    private fun computeFooting(b: Float, s: Int): Float =
        minOf(FOOTING_MAX, b * BASE_WEIGHT + s * STEP_WEIGHT)
}
