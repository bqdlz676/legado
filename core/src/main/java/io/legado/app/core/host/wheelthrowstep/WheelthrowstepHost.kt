package io.legado.app.core.host.wheelthrowstep

/**
 * 拉坯分阶宿主：校验壁厚后按左闭右开边界落阶，并累计各阶计数。
 * 设计约束：非法壁厚返回 Invalid，不抛异常；未成形泥团直接归揉泥，不参与壁厚比较。
 */
class WheelthrowstepHost {

    private var currentState: WheelthrowstepState = WheelthrowstepState.Empty
    private var stats: WheelthrowstepStats = WheelthrowstepStats.Empty

    fun state(): WheelthrowstepState = currentState

    fun stats(): WheelthrowstepStats = stats.snapshot()

    /** 事件入口：分派落阶或复位。 */
    fun dispatch(event: WheelthrowstepEvent): WheelthrowstepState {
        return when (event) {
            is WheelthrowstepEvent.Classify -> classify(event.spec)
            is WheelthrowstepEvent.Reset -> reset()
        }
    }

    /** 落阶主入口：先校验，再分档，刷新状态与统计。 */
    fun classify(spec: WheelthrowstepSpec): WheelthrowstepState {
        val checked = validateAndAssign(spec)
        currentState = checked
        stats = when (checked) {
            is WheelthrowstepState.Assigned -> stats.recordAssigned(checked.result)
            is WheelthrowstepState.Invalid -> stats.recordInvalid()
            is WheelthrowstepState.Empty -> stats
        }
        return checked
    }

    /** 复位：状态回空，统计清零。 */
    fun reset(): WheelthrowstepState {
        currentState = WheelthrowstepState.Empty
        stats = WheelthrowstepStats.Empty
        return currentState
    }

    /**
     * 批量落阶：逐条走同一校验分档链，返回与入参等长的状态列表。
     * 为什么保留批量入口：一摞坯体需要统一过阶，单条循环在宿主外会重复累加统计；
     * 批量内每条都刷新统计，失败条目不中断整批。
     */
    fun classifyAll(specs: List<WheelthrowstepSpec>): List<WheelthrowstepState> =
        specs.map { classify(it) }

    /**
     * 状态中文摘要：Assigned 回工序阶与档级，Invalid 回错误说明，Empty 给占位。
     * 摘要只用于界面展示，不把枚举名直接抛给视图层。
     */
    fun summarize(state: WheelthrowstepState): String = when (state) {
        is WheelthrowstepState.Assigned -> {
            val band = state.result.band?.label ?: "无档"
            "${state.result.stage.label}（$band）"
        }
        is WheelthrowstepState.Invalid -> state.message
        is WheelthrowstepState.Empty -> "尚未录入坯体"
    }

    /** 比较两件坯体的工序先后：晚阶返回正，同阶返回零，早阶返回负。 */
    fun compareStage(first: WheelthrowStage, second: WheelthrowStage): Int =
        first.order.compareTo(second.order)

    /** 批量摘要：与 classifyAll 对应，逐条转中文短串，供列表渲染。 */
    fun summarizeAll(states: List<WheelthrowstepState>): List<String> =
        states.map { summarize(it) }

    /** 从状态提取工序阶：未落阶返回 null，供界面高亮当前工序。 */
    fun stageOf(state: WheelthrowstepState): WheelthrowStage? = when (state) {
        is WheelthrowstepState.Assigned -> state.result.stage
        is WheelthrowstepState.Invalid -> null
        is WheelthrowstepState.Empty -> null
    }

    /** 从状态提取壁厚档：揉泥阶与失败态返回 null。 */
    fun bandOf(state: WheelthrowstepState): WheelthrowBand? = when (state) {
        is WheelthrowstepState.Assigned -> state.result.band
        is WheelthrowstepState.Invalid -> null
        is WheelthrowstepState.Empty -> null
    }

    /** 当前阶的下一工序：已到装窑或未落阶时返回 null，供工序推进提示。 */
    fun nextStageOf(state: WheelthrowstepState): WheelthrowStage? =
        stageOf(state)?.next()

    /** 当前阶的上一工序：已在揉泥或未落阶时返回 null。 */
    fun previousStageOf(state: WheelthrowstepState): WheelthrowStage? =
        stageOf(state)?.previous()

    /** 是否为空态：界面据此决定展示占位还是落阶结果。 */
    fun isEmpty(state: WheelthrowstepState): Boolean = state is WheelthrowstepState.Empty

    /**
     * 校验与落阶。
     * 校验顺序：NaN → 非正 → 超上限；任一不过即返回对应错误码。
     * 落阶顺序：先看是否成形，未成形归揉泥；成形后壁厚从厚到薄逐级比较，`>=` 保证边界值归厚侧阶。
     */
    private fun validateAndAssign(spec: WheelthrowstepSpec): WheelthrowstepState {
        if (spec.hasNan()) {
            return WheelthrowstepState.Invalid(
                WheelthrowstepErrorCode.NAN_THICKNESS,
                "壁厚未填好（NaN）"
            )
        }
        if (spec.wallThicknessMm <= 0.0) {
            return WheelthrowstepState.Invalid(
                WheelthrowstepErrorCode.NON_POSITIVE_THICKNESS,
                "壁厚必须大于零"
            )
        }
        if (spec.wallThicknessMm > WheelthrowstepBounds.THICKNESS_MAX_MM) {
            return WheelthrowstepState.Invalid(
                WheelthrowstepErrorCode.THICKNESS_OUT_OF_RANGE,
                "壁厚超过可成形上限 ${WheelthrowstepBounds.THICKNESS_MAX_MM} 毫米"
            )
        }
        if (!spec.formed) {
            val result = WheelthrowstepResult(
                stage = WheelthrowStage.KNEAD,
                band = null,
                wallThicknessMm = spec.wallThicknessMm
            )
            return WheelthrowstepState.Assigned(spec, result)
        }
        val result = assignByThickness(spec.wallThicknessMm)
        return WheelthrowstepState.Assigned(spec, result)
    }

    /**
     * 按壁厚落档。
     * 边界 6.0/3.5/2.2 均归入较厚一侧：6.0 归拉坯，3.5 归修坯，2.2 归施釉；
     * 薄于 2.2 毫米才入装窑精坯档。逐级 `>=` 比较等价于左闭右开区间，避免边界双归。
     */
    private fun assignByThickness(wallMm: Double): WheelthrowstepResult {
        val (stage, band) = when {
            wallMm >= WheelthrowstepBounds.THROW_MIN_MM ->
                WheelthrowStage.THROW to WheelthrowBand.THICK
            wallMm >= WheelthrowstepBounds.TRIM_MIN_MM ->
                WheelthrowStage.TRIM to WheelthrowBand.MEDIUM
            wallMm >= WheelthrowstepBounds.GLAZE_MIN_MM ->
                WheelthrowStage.GLAZE to WheelthrowBand.THIN
            else ->
                WheelthrowStage.LOAD to WheelthrowBand.FINE
        }
        return WheelthrowstepResult(
            stage = stage,
            band = band,
            wallThicknessMm = wallMm
        )
    }
}
