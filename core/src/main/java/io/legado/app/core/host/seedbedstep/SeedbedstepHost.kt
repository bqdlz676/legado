package io.legado.app.core.host.seedbedstep

/**
 * 采制阶段宿主：纯函数判定，不持状态、不读时钟、不打日志。
 * 校验顺序固定为：有限性 → 负值 → 超 100% → 落阶；先堵污染值再比较分界。
 */
class SeedbedstepHost {

    /** 主入口：按含水率落一个采制阶段；非法含水率返回错误态而不是抛异常。 */
    fun classify(input: StepInput): StepState = classify(input, StepSpec())

    /** 带规格入口：分界与上下界由 spec 注入，落阶规则不变。 */
    fun classify(input: StepInput, spec: StepSpec): StepState {
        val issues = validate(input, spec)
        if (issues.isNotEmpty()) {
            val first = issues.first()
            return fail(StepState.empty(input), first.code, first.detail)
        }

        // 标记临界值：恰好落在四条分界之一，供上层复核归属。
        val boundary = input.moisture == spec.boundHigh ||
            input.moisture == spec.boundMidHigh ||
            input.moisture == spec.boundMidLow ||
            input.moisture == spec.boundLow

        // 边界归属写死：恰在分界值上的批次归入含水率更低（更干燥）的下一阶。
        // 理由：临界偏干即视为已进阶，避免同一批次在两阶之间重复计数；
        // 与采收后逐步脱水、由湿到干的进程方向一致。
        val stage = when {
            input.moisture > spec.boundHigh -> BedStage.SEEDLING
            input.moisture > spec.boundMidHigh -> BedStage.TRANSPLANT
            input.moisture > spec.boundMidLow -> BedStage.HARVEST
            input.moisture > spec.boundLow -> BedStage.SUNDRY
            else -> BedStage.SEAL
        }

        return StepState(
            ok = true,
            errorCode = StepErr.OK,
            message = "阶段判定完成",
            moisture = input.moisture,
            stage = stage,
            boundary = boundary,
            batchId = input.batchId,
        )
    }

    /**
     * 全量校验：逐条收集问题；含水率只此一个维度，仍按固定顺序判定，便于扩展新规则。
     */
    fun validate(input: StepInput, spec: StepSpec = StepSpec()): List<StepIssue> {
        val issues = mutableListOf<StepIssue>()
        if (!input.moisture.isFinite()) {
            issues.add(StepIssue(StepErr.ERR_NAN, "含水率为非有限值（NaN 或无穷大）"))
            return issues
        }
        if (input.moisture < spec.moistureMin) {
            issues.add(StepIssue(StepErr.ERR_NEGATIVE, "含水率不允许为负"))
            return issues
        }
        if (input.moisture > spec.moistureMax) {
            issues.add(StepIssue(StepErr.ERR_OVER_100, "含水率超过 ${spec.moistureMax}%"))
        }
        return issues
    }

    /**
     * 取某阶覆盖的含水率区间：高阶上界闭、下界开；封藏阶下界闭、上界闭。
     * 适用条件：与落阶规则同口径，展示区间不得另写一套分界。
     */
    fun rangeOf(stage: BedStage, spec: StepSpec = StepSpec()): StageRange = when (stage) {
        BedStage.SEEDLING -> StageRange(stage, spec.boundHigh, spec.moistureMax, false, true)
        BedStage.TRANSPLANT -> StageRange(stage, spec.boundMidHigh, spec.boundHigh, false, true)
        BedStage.HARVEST -> StageRange(stage, spec.boundMidLow, spec.boundMidHigh, false, true)
        BedStage.SUNDRY -> StageRange(stage, spec.boundLow, spec.boundMidLow, false, true)
        BedStage.SEAL -> StageRange(stage, spec.moistureMin, spec.boundLow, true, true)
    }

    /** 阶段顺序直取：与目录同序，避免各处手抄五阶列表造成顺序漂移。 */
    fun orderedStages(): List<BedStage> = StageOrder.ordered

    /** 阶段总数：固定五阶，供上层校验目录是否完整。 */
    fun stageCount(): Int = StageOrder.ordered.size

    /** 取阶段排序名次：从 1 开始；未知阶段回落 0。 */
    fun stageOrdinal(stage: BedStage): Int = StageOrder.ordered.indexOf(stage) + 1

    /** 取下一阶：封藏为最终阶，再往后回落 null，由上层兜底。 */
    fun nextStage(stage: BedStage): BedStage? {
        val index = StageOrder.ordered.indexOf(stage)
        if (index < 0 || index >= StageOrder.ordered.size - 1) return null
        return StageOrder.ordered[index + 1]
    }

    /** 全部阶段区间一览：按由湿到干顺序返回，供上层绘制含水率分段刻度。 */
    fun allRanges(spec: StepSpec = StepSpec()): List<StageRange> =
        StageOrder.ordered.map { rangeOf(it, spec) }

    /** 边界点一览：四条分界按由高到低返回，供刻度绘制与复核。 */
    fun boundaryPoints(spec: StepSpec = StepSpec()): List<Double> =
        listOf(spec.boundHigh, spec.boundMidHigh, spec.boundMidLow, spec.boundLow)

    /** 含水率是否落在合法闭区间内，供上层在录入阶段预检。 */
    fun isValidMoisture(moisture: Double, spec: StepSpec = StepSpec()): Boolean =
        moisture.isFinite() && moisture >= spec.moistureMin && moisture <= spec.moistureMax

    /** 状态描述：成功回“阶段 含水率%”，失败回错误说明，不拼接 null 标签。 */
    fun describe(state: StepState): String =
        if (state.ok) "${labelOf(state.stage)} ${state.moisture}%" else state.message

    /**
     * 相邻分界：返回该含水率上方与下方最近的分界值，越界方向回落 null。
     * 适用条件：供上层判断某批次距离下一阶还有多少含水率余量。
     */
    fun neighborBounds(moisture: Double, spec: StepSpec = StepSpec()): Pair<Double?, Double?> {
        val points = boundaryPoints(spec).sorted()
        val lower = points.lastOrNull { it <= moisture }
        val upper = points.firstOrNull { it > moisture }
        return lower to upper
    }

    /** 批量判定：逐批调用主入口，保持入参顺序；单批失败不影响其余批。 */
    fun classifyAll(inputs: List<StepInput>): List<StepState> =
        inputs.map { classify(it) }

    /** 阶段中文名直取：stage 为 null 时回落空串，避免上层拼标签时空指针。 */
    fun labelOf(stage: BedStage?): String = stage?.label ?: ""

    /** 动作入口：消费 sealed 动作并回状态列表；Reset 回空态单元素列表。 */
    fun apply(action: StepAction): List<StepState> = when (action) {
        is StepAction.Classify -> listOf(classify(action.input))
        is StepAction.ClassifyAll -> classifyAll(action.inputs)
        StepAction.Reset -> listOf(StepState.empty(null))
    }

    /**
     * 错误态回填：沿用空态结构，只覆盖错误码与说明，保证兜底对象字段确定。
     * 适用条件：所有校验分支统一走这里，禁止在分支内临时拼一个字段不全的结果。
     */
    private fun fail(base: StepState, code: Int, message: String): StepState =
        base.copy(ok = false, errorCode = code, message = message)
}
