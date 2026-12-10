package io.legado.app.core.host.mortarstonestep

/**
 * 压榨阶段宿主：压强读数 → 五阶落阶判定 → 相对上一阶的推进方向。
 * 归属口径固化在 classify 内：左闭右开，边界值归高阶（见 StepSpec 注释）。
 * 宿主只出不可变状态，同入参两次判定结果等值，保证幂等可核对。
 */
class MortarstonestepHost(private val spec: StepSpec = StepSpec.DEFAULT) {

    private var lastState: StepState = StepState.empty(0L)
    private var previousStage: PressStage? = null
    private var submissions: Int = 0
    private var invalidCount: Int = 0
    private var loadingCount: Int = 0
    private var preliminaryCount: Int = 0
    private var wedgingCount: Int = 0
    private var heavyPressCount: Int = 0
    private var drainingCount: Int = 0
    private var forwardCount: Int = 0
    private var backwardCount: Int = 0
    private var holdCount: Int = 0

    /** 判定压强所属工序阶，并与上一阶比较给出推进方向。
     *  先做合法性校验：非法读数直接返回错误状态，不进入边界比较，
     *  避免 NaN 比较静默落入某一阶。 */
    fun classify(pressureKpa: Double, nowMs: Long): StepState {
        submissions += 1
        if (!pressureValid(pressureKpa)) {
            invalidCount += 1
            val state = StepState(
                stage = null,
                pressureKpa = pressureKpa,
                transition = Transition.INVALID,
                error = StepError.InvalidPressure,
                snapshotAtMs = nowMs
            )
            lastState = state
            return state
        }

        // 五阶区间：[0,b1) 装料；[b1,b2) 初压；[b2,b3) 紧楔；[b3,b4) 重压；[b4,∞) 滴尽。
        // 边界值归入高阶：例如恰好等于 b1 即进入初压，理由见 StepSpec.DEFAULT 注释。
        val stage = when {
            pressureKpa < spec.boundaryOne -> PressStage.LOADING
            pressureKpa < spec.boundaryTwo -> PressStage.PRELIMINARY
            pressureKpa < spec.boundaryThree -> PressStage.WEDGING
            pressureKpa < spec.boundaryFour -> PressStage.HEAVY_PRESS
            else -> PressStage.DRAINING
        }
        val transition = transitionOf(previousStage, stage)
        recordStage(stage)
        recordTransition(transition)
        previousStage = stage

        val state = StepState(
            stage = stage,
            pressureKpa = pressureKpa,
            transition = transition,
            error = null,
            snapshotAtMs = nowMs
        )
        lastState = state
        return state
    }

    /** 查某一阶的压强区间注记：供界面展示边界口径，规则与落阶一致。 */
    fun describe(stage: PressStage): StageRange {
        return buildRanges(spec).first { it.stage == stage }
    }

    /** 取五阶工序注记表：顺序与枚举一致，供界面逐阶展示文案要点。 */
    fun notes(): List<StageNote> = buildNotes()

    /** 阶序是否单调推进：从装料到滴尽为正向，供工序合规注记使用。 */
    fun isForwardOrder(from: PressStage, to: PressStage): Boolean {
        return stageOrder(to) > stageOrder(from)
    }

    /** 阶间推进方向：序号升为推进、降为回退、相同为保持；缺起点记 INVALID。
     *  适用条件：作坊工序只沿阶序单向推进或泄压回退，不跨阶跳变的方向也按序号比较。 */
    fun transitionOf(from: PressStage?, to: PressStage?): Transition {
        if (from == null || to == null) return Transition.INVALID
        return when {
            stageOrder(to) > stageOrder(from) -> Transition.FORWARD
            stageOrder(to) < stageOrder(from) -> Transition.BACKWARD
            else -> Transition.HOLD
        }
    }

    /** 复位：清空各阶与方向计数、最近状态和上一阶记忆。 */
    fun reset(nowMs: Long): StepState {
        submissions = 0
        invalidCount = 0
        loadingCount = 0
        preliminaryCount = 0
        wedgingCount = 0
        heavyPressCount = 0
        drainingCount = 0
        forwardCount = 0
        backwardCount = 0
        holdCount = 0
        previousStage = null
        lastState = StepState.empty(nowMs)
        return lastState
    }

    /** 取最近一次判定状态。 */
    fun current(): StepState = lastState

    /** 汇总当前统计快照。 */
    fun stats(): MortarstonestepStats = MortarstonestepStats(
        submissions = submissions,
        invalidCount = invalidCount,
        loadingCount = loadingCount,
        preliminaryCount = preliminaryCount,
        wedgingCount = wedgingCount,
        heavyPressCount = heavyPressCount,
        drainingCount = drainingCount,
        forwardCount = forwardCount,
        backwardCount = backwardCount,
        holdCount = holdCount,
        lastStage = lastState.stage,
        snapshotAtMs = lastState.snapshotAtMs
    )

    private fun recordStage(stage: PressStage) {
        when (stage) {
            PressStage.LOADING -> loadingCount += 1
            PressStage.PRELIMINARY -> preliminaryCount += 1
            PressStage.WEDGING -> wedgingCount += 1
            PressStage.HEAVY_PRESS -> heavyPressCount += 1
            PressStage.DRAINING -> drainingCount += 1
        }
    }

    private fun recordTransition(transition: Transition) {
        when (transition) {
            Transition.FORWARD -> forwardCount += 1
            Transition.BACKWARD -> backwardCount += 1
            Transition.HOLD -> holdCount += 1
            Transition.INVALID -> Unit
        }
    }
}
