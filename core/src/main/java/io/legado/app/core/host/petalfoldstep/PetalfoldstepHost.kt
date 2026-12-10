package io.legado.app.core.host.petalfoldstep

/**
 * 攒瓣分阶宿主（纯 JVM，不取系统钟、不做 IO、不抛异常）。
 *
 * 判定链：先拦非有限值 → 再比上下限 → 按五档下闭上开口径落阶；
 * 边界值（8/16/28/45）归高阶，理由：瓣径达到上一档下限即按该档工艺走，
 * 与车间“见线进档”惯例一致，临界件不致两档推诿。
 */
class PetalfoldstepHost {

    /** 主入口：瓣径 mm 落阶，失败返回零值占位结论，不抛异常。 */
    fun assign(diameterMm: Double): StepAssignment {
        // 第一关：NaN/±∞ 无法比档，直接落非有限错。
        if (!diameterMm.isFinite()) {
            return fail(StepCode.ERR_NON_FINITE, "瓣径为 NaN 或无穷大，无法分阶")
        }
        // 下限关：小于工艺下限退回备料。
        if (diameterMm < StepSpec.MIN_DIAMETER_MM) {
            return fail(StepCode.ERR_DIAMETER_LOW, "瓣径 $diameterMm mm 低于下限 ${StepSpec.MIN_DIAMETER_MM}")
        }
        // 上限关：高于工艺上限超出本注记口径。
        if (diameterMm > StepSpec.MAX_DIAMETER_MM) {
            return fail(StepCode.ERR_DIAMETER_HIGH, "瓣径 $diameterMm mm 超上限 ${StepSpec.MAX_DIAMETER_MM}")
        }

        // 逐档匹配：下闭上开，先匹配到的档即归属；枚举顺序与工序先后一致。
        val stage = FoldStage.values().first { it.contains(diameterMm) }
        val atBoundary = StepSpec.isBoundary(diameterMm)
        val reason = if (atBoundary) {
            "边界值 $diameterMm mm 归高阶（见线进档，下限含入本档）"
        } else {
            "瓣径落 ${stage.label} 档区间 [${stage.lowerMm}, ${stage.upperMm})"
        }

        return StepAssignment(
            ok = true,
            code = StepCode.OK,
            stage = stage,
            diameterMm = diameterMm,
            atBoundary = atBoundary,
            reason = reason,
        )
    }

    /** 批量落阶：顺序与入参一致，单件越界不拖累整批。 */
    fun assignAll(diameters: List<Double>): List<StepAssignment> =
        diameters.map { assign(it) }

    /**
     * 上一工序阶：已在首档返首档，不回绕。
     * 适用条件：工序按 SIZING → STEMMING 单向流转，返工才退回上一阶。
     */
    fun previousStage(stage: FoldStage): FoldStage {
        val index = FoldStage.values().indexOf(stage)
        return FoldStage.values().getOrElse(index - 1) { stage }
    }

    /** 下一工序阶：已在末档返末档，不越界。 */
    fun nextStage(stage: FoldStage): FoldStage {
        val index = FoldStage.values().indexOf(stage)
        return FoldStage.values().getOrElse(index + 1) { stage }
    }

    /** 档内瓣径中段参考值 mm：排样时取档中值估料，不含边界。 */
    fun midPoint(stage: FoldStage): Double {
        if (stage.upperMm.isInfinite()) return stage.lowerMm + StepSpec.BOUNDARY_STEMMING
        return (stage.lowerMm + stage.upperMm) / 2.0
    }

    /** 只校验不算阶：返回第一道不通过的结论码，全过返 OK，供分流预检用。 */
    fun inspectCode(diameterMm: Double): StepCode {
        if (!diameterMm.isFinite()) return StepCode.ERR_NON_FINITE
        if (diameterMm < StepSpec.MIN_DIAMETER_MM) return StepCode.ERR_DIAMETER_LOW
        if (diameterMm > StepSpec.MAX_DIAMETER_MM) return StepCode.ERR_DIAMETER_HIGH
        return StepCode.OK
    }

    /** 边界值表透传：统计与展示直接取，不在两处各写一份魔数。 */
    fun boundaries(): List<Double> = StepSpec.boundaries

    /**
     * 工序可否向前流转：后一档序号必须大于前一档；返工走另一入口，不在此放行。
     * 适用条件：正常流水线单向推进，跨档跳序需工艺单另批。
     */
    fun canFlow(from: FoldStage, to: FoldStage): Boolean =
        FoldStage.values().indexOf(to) > FoldStage.values().indexOf(from)

    /** 档内参考瓣数：与 [StepFlow.rules] 对应，供派工参考。 */
    fun countHint(stage: FoldStage): Int =
        StepFlow.rules().first { it.stage == stage }.countHint

    /** 工序检查单：随落阶结论带出，逐档核对。 */
    fun checklist(stage: FoldStage): List<String> = listOf(
        "核对瓣径落档",
        "核对瓣数参考",
        "瓣根处置到位",
        "流转下一阶"
    )

    /** 档位工单负荷：瓣数参考乘层数参考，估该档单件工时权重。 */
    fun workload(stage: FoldStage, layerCount: Int): Int {
        val safeLayer = layerCount.coerceAtLeast(1)
        return countHint(stage) * safeLayer
    }

    /** 边界归属表透传：统计与验收直接取，不在 Host 内另写一份。 */
    fun boundaryRecords(): List<BoundaryRecord> = BoundaryTable.records()

    /** 档间距离：相邻两档下限之差，档距过小提示临界件易扎堆。 */
    fun gapToNext(stage: FoldStage): Double {
        val index = FoldStage.values().indexOf(stage)
        val next = FoldStage.values().getOrNull(index + 1) ?: return 0.0
        return next.lowerMm - stage.lowerMm
    }

    /** 工序一句话描述：标签加工艺要点，供工单备注直接取。 */
    fun describe(stage: FoldStage): String = "${stage.label}：${stage.craftNote}"

    /** 档位可承接瓣数区间：参考瓣数上下浮动两成，下限不低于 1，供派工调节。 */
    fun countHintRange(stage: FoldStage): Pair<Int, Int> {
        val hint = countHint(stage)
        val low = (hint - 2).coerceAtLeast(1)
        val high = hint + 2
        return low to high
    }

    /** 工序阶号：首阶为 0，供流转进度条与排序对照取。 */
    fun ordinal(stage: FoldStage): Int = FoldStage.values().indexOf(stage)

    /** 统一构造失败对象：阶段占位 SIZING，字段非空，调用方按 code 分流。 */
    private fun fail(code: StepCode, message: String): StepAssignment = StepAssignment(
        ok = false,
        code = code,
        stage = FoldStage.SIZING,
        diameterMm = 0.0,
        atBoundary = false,
        reason = message,
    )
}
