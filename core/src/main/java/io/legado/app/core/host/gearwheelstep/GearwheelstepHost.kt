package io.legado.app.core.host.gearwheelstep

import kotlin.math.abs

/**
 * 传动分阶宿主：纯函数落阶，无平台依赖、无随机、无系统钟。
 * 二阶影响：落阶结果只做注记展示，不反写齿数，也不跨包联动。
 */
class GearwheelstepHost(private val nowMs: Long) {

    private var state: StepState = StepState.Idle
    private var lastStats: StepStats = StepStats.Empty

    /** 当前状态只读出口；外部拿不到可变引用。 */
    fun state(): StepState = state

    /** 最近一次统计快照；空态返回 StepStats.Empty，不造 null。 */
    fun stats(): StepStats = lastStats.snapshot()

    /** 动作入口：Assign 落阶，Inspect 回看，Reset 回空态；两条语句以上必须带花括号。 */
    fun apply(action: StepAction): StepState {
        when (action) {
            is StepAction.Assign -> {
                evaluate(action.spec.ratio, action.spec.drivingTeeth, action.spec.drivenTeeth)
            }
            StepAction.Inspect -> {
                // 回看不改状态，保证动作幂等。
            }
            StepAction.Reset -> reset()
        }
        return state
    }

    /** 重置：状态回 Idle，统计回 Empty；幂等。 */
    fun reset() {
        state = StepState.Idle
        lastStats = StepStats.Empty
    }

    /**
     * 主入口：传动比 / 齿数 → 落阶。
     * 非数值、非正齿数、越界传动比一律 Rejected；齿数折算前先防除零。
     */
    fun evaluate(ratio: Double, drivingTeeth: Int, drivenTeeth: Int): StepResult {
        val spec = StepSpec(ratio, drivingTeeth, drivenTeeth)

        if (ratio.isNaN() || ratio.isInfinite()) {
            val reason = "传动比含 NaN 或无穷"
            state = StepState.Failed(StepCode.NaNDetected, reason)
            lastStats = StepStats.Empty
            return StepResult.Rejected(StepCode.NaNDetected, reason)
        }

        val teethCode = checkTeeth(drivingTeeth, drivenTeeth)
        if (teethCode != StepCode.Ok) {
            val reason = describe(teethCode)
            state = StepState.Failed(teethCode, reason)
            lastStats = StepStats.Empty
            return StepResult.Rejected(teethCode, reason)
        }

        if (ratio <= StepBound.RATIO_MIN) {
            val reason = "传动比必须大于 0"
            state = StepState.Failed(StepCode.RatioInvalid, reason)
            lastStats = StepStats.Empty
            return StepResult.Rejected(StepCode.RatioInvalid, reason)
        }
        if (ratio > StepBound.RATIO_MAX) {
            val reason = "传动比超出常规模型上限"
            state = StepState.Failed(StepCode.OutOfRange, reason)
            lastStats = StepStats.Empty
            return StepResult.Rejected(StepCode.OutOfRange, reason)
        }

        val teethRatio = drivenTeeth.toDouble() / drivingTeeth.toDouble()
        val stage = classify(ratio)
        val crossed = countCrossed(ratio)
        val assigned = StepAssigned(stage, ratio, teethRatio, crossed)
        lastStats = StepStats.fromAssigned(assigned)
        state = if (nearBoundary(ratio) || teethMismatch(ratio, teethRatio)) {
            StepState.Degraded(assigned)
        } else {
            StepState.Ready(assigned)
        }
        return StepResult.Assigned(assigned)
    }

    /** 批量落阶：逐条走同一校验；判废条目保留 Rejected，不拖累其余条目。 */
    fun evaluateAll(specs: List<StepSpec>): List<StepResult> {
        val results = ArrayList<StepResult>(specs.size)
        var merged = StepStats.Empty
        for (spec in specs) {
            val result = evaluate(spec.ratio, spec.drivingTeeth, spec.drivenTeeth)
            results.add(result)
            if (result is StepResult.Assigned) {
                merged = StepStats.merge(merged, StepStats.fromAssigned(result.assigned))
            }
        }
        lastStats = merged
        return results
    }

    /** 阶序对照：返回 1 左阶靠后 / -1 右阶靠后 / 0 同阶。
     * 为什么按序号比：五阶在链条上单调排列，序号即上下游次序，便于排序与对照注记。 */
    fun compareStage(left: Stage, right: Stage): Int {
        return when {
            left.index > right.index -> 1
            left.index < right.index -> -1
            else -> 0
        }
    }

    /** 边界对照表只读出口：供注记层画五阶链条，不改判定口径。 */
    fun boundaryTable(): List<Boundary> = StepBoundaryTable.entries

    /** 阶名到中文注记：只给展示用文字，不参与公式分支。 */
    fun describeStage(stage: Stage): String = stage.label

    /**
     * 齿数一致性校核：给定传动比与齿数折算比相差超过 5%，记 Degraded 提醒复核。
     * 为什么容忍 5%：旧式齿系有磨损与侧隙，折算不必严丝合缝；超出幅度才是真不匹配。
     */
    private fun teethMismatch(ratio: Double, teethRatio: Double): Boolean {
        if (teethRatio <= 0.0) return false
        val relative = abs(ratio - teethRatio) / teethRatio
        return relative > 0.05
    }

    /** 齿数排查：主/从动都必须为正整数；主动轮为零会让折算除零，先拦。 */
    private fun checkTeeth(driving: Int, driven: Int): StepCode {
        if (driving <= 0 || driven <= 0) return StepCode.TeethInvalid
        return StepCode.Ok
    }

    /**
     * 落阶判定（边界归属写死：边界值归高阶）。
     * 理由：传动比一旦达到阈值，即认为该级已进入啮合或承压状态；若归低阶，
     * 同一边界会在两阶之间产生重叠判读。四档边界同口径，不搞例外。
     */
    private fun classify(ratio: Double): Stage = when {
        ratio < StepBound.B1 -> Stage.Diversion
        ratio < StepBound.B2 -> Stage.Impulse
        ratio < StepBound.B3 -> Stage.Mesh
        ratio < StepBound.B4 -> Stage.UpperStone
        else -> Stage.LowerStone
    }

    /** 越过的边界数：下界不计入，等于边界也算越过该档，与“归高阶”口径一致。 */
    private fun countCrossed(ratio: Double): Int {
        var crossed = 0
        if (ratio >= StepBound.B1) crossed += 1
        if (ratio >= StepBound.B2) crossed += 1
        if (ratio >= StepBound.B3) crossed += 1
        if (ratio >= StepBound.B4) crossed += 1
        return crossed
    }

    /** 贴边判定：距任一边界不足两成档宽，落阶对小数扰动敏感，记 Degraded 提醒复核。 */
    private fun nearBoundary(ratio: Double): Boolean {
        val margins = listOf(
            StepBound.B1,
            StepBound.B2,
            StepBound.B3,
            StepBound.B4
        )
        for (boundary in margins) {
            if (kotlin.math.abs(ratio - boundary) <= boundary * 0.02) return true
        }
        return false
    }

    /** 错误码到人话：理由只用于注记展示，不参与分支判断。 */
    private fun describe(code: StepCode): String = when (code) {
        StepCode.RatioInvalid -> "传动比必须为正数"
        StepCode.TeethInvalid -> "主从动齿数必须为正整数"
        StepCode.OutOfRange -> "传动比超出常规模型区间"
        StepCode.NaNDetected -> "传动比非有限数值"
        StepCode.Ok -> "参数有效"
    }
}
