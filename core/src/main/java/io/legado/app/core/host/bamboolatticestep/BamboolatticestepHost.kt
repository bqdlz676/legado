package io.legado.app.core.host.bamboolatticestep

// 宿主件：校验笼径、按四档边界落阶、迁移状态；所有分支返回确定对象。

class BamboolatticestepHost {

    // 当前状态，初始为 Idle；重复驱动同一入参结果幂等。
    private var state: LatticeState = LatticeState.Idle

    /** 读取当前状态的只读视图；不向外暴露可变引用。 */
    fun state(): LatticeState = state

    /** 单项校验：先拦非数值，再拦负径，最后拦上下限；返回 null 表示通过。 */
    private fun validate(diameterCm: Double): LatticeErrorCode? {
        // NaN/无穷先判：否则后续比较恒假，会把非法值漏进落阶公式。
        if (diameterCm.isNaN() || diameterCm.isInfinite()) {
            return LatticeErrorCode.DIAMETER_NOT_A_NUMBER
        }
        // 负径单独记：负尺寸在匠作上无意义，与越界区分便于兜底分流。
        if (diameterCm < 0.0) {
            return LatticeErrorCode.DIAMETER_NEGATIVE
        }
        // 上下限：极微与极巨同归范围错。
        if (diameterCm < StepBounds.MIN_DIAMETER_CM ||
            diameterCm > StepBounds.MAX_DIAMETER_CM
        ) {
            return LatticeErrorCode.DIAMETER_OUT_OF_RANGE
        }
        return null
    }

    /**
     * 边界落阶判定。归属规则写死：闭下界，边界值归高阶（宁上一阶）。
     * 理由：匠作讲究"过线即升级"，临界直径已能承受上一阶工序的受力，
     * 归高阶可避免小材大用后返工；故 6/12/20/32 四个边界均计入右侧高阶，
     * 左侧区间为开区间。适用条件：笼径已通过校验，非数值与负值不进入本函数。
     */
    private fun resolveStage(diameterCm: Double): Pair<LatticeStage, String> {
        return when {
            diameterCm < StepBounds.BOUNDARY_1 -> LatticeStage.STRIP to
                "d < ${StepBounds.BOUNDARY_1} 劈篾段"
            diameterCm < StepBounds.BOUNDARY_2 -> LatticeStage.BOTTOM to
                "${StepBounds.BOUNDARY_1} ≤ d < ${StepBounds.BOUNDARY_2} 编底段"
            diameterCm < StepBounds.BOUNDARY_3 -> LatticeStage.RING to
                "${StepBounds.BOUNDARY_2} ≤ d < ${StepBounds.BOUNDARY_3} 围圈段"
            diameterCm < StepBounds.BOUNDARY_4 -> LatticeStage.TRAY to
                "${StepBounds.BOUNDARY_3} ≤ d < ${StepBounds.BOUNDARY_4} 装屉段"
            else -> LatticeStage.LID to
                "d ≥ ${StepBounds.BOUNDARY_4} 上盖段"
        }
    }

    /** 主入口：校验通过落阶并包成 Assigned；否则包成 Invalid，绝不抛异常。 */
    fun assign(input: LatticeInput): LatticeResult {
        val code = validate(input.diameterCm)
        if (code != null) {
            val reason = when (code) {
                LatticeErrorCode.DIAMETER_NOT_A_NUMBER -> "笼径为 NaN 或无穷，无法落阶"
                LatticeErrorCode.DIAMETER_NEGATIVE -> "笼径为负，不构成工序尺寸"
                LatticeErrorCode.DIAMETER_OUT_OF_RANGE ->
                    "笼径超出 ${StepBounds.MIN_DIAMETER_CM}–${StepBounds.MAX_DIAMETER_CM} cm"
            }
            return LatticeResult.Invalid(code, reason, input)
        }
        val (stage, note) = resolveStage(input.diameterCm)
        return LatticeResult.Assigned(
            diameterCm = input.diameterCm,
            stage = stage,
            stageIndex = stage.order,
            boundaryNote = note,
        )
    }

    /** 批量落阶：逐项独立调用 assign，单项非法不影响其他项结果。 */
    fun assignAll(inputs: List<LatticeInput>): List<LatticeResult> = inputs.map { assign(it) }

    /**
     * 批次汇总：按五阶分别计数，非法件单列；计数只来自 Assigned 结果，
     * 非法值不占任何工序名额。
     */
    fun summarizeAll(inputs: List<LatticeInput>): StepStageCount {
        var strip = 0
        var bottom = 0
        var ring = 0
        var tray = 0
        var lid = 0
        var invalid = 0
        for (r in assignAll(inputs)) {
            when (r) {
                is LatticeResult.Assigned -> when (r.stage) {
                    LatticeStage.STRIP -> strip += 1
                    LatticeStage.BOTTOM -> bottom += 1
                    LatticeStage.RING -> ring += 1
                    LatticeStage.TRAY -> tray += 1
                    LatticeStage.LID -> lid += 1
                }
                is LatticeResult.Invalid -> invalid += 1
            }
        }
        return StepStageCount(strip, bottom, ring, tray, lid, invalid)
    }

    /**
     * 按工序分组：把同阶入参归到一张表，便于作坊按阶排料；
     * 非法项不进入任何分组，避免越界尺寸混进工序清单。
     */
    fun assignGrouped(inputs: List<LatticeInput>): Map<LatticeStage, List<LatticeInput>> {
        val groups = mutableMapOf<LatticeStage, MutableList<LatticeInput>>()
        assignAll(inputs).zip(inputs).forEach { (result, input) ->
            if (result is LatticeResult.Assigned) {
                groups.getOrPut(result.stage) { mutableListOf() }.add(input)
            }
        }
        return groups
    }

    /** 事件驱动入口：分阶请求与复位统一在此迁移内部状态，外部不直接改 state，保证落阶结论与状态口径收口一处。 */
    fun handle(event: LatticeHostEvent): LatticeState {
        state = when (event) {
            is LatticeHostEvent.AssignRequested -> when (val r = assign(event.input)) {
                is LatticeResult.Assigned -> LatticeState.Assigned(r)
                is LatticeResult.Invalid -> LatticeState.Failed(r.errorCode, r.reason)
            }
            LatticeHostEvent.Reset -> LatticeState.Idle
        }
        return state
    }
}
