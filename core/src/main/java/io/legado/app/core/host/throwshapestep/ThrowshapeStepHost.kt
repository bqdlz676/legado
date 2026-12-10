package io.legado.app.core.host.throwshapestep

/**
 * 成形分阶主机（throwshapestep）。
 * 按盆壁厚度（mm）把坯体判入五道工序之一；判定为纯函数，不依赖外部状态。
 */
object ThrowshapeStepHost {

    /** 档界 B4：壁厚 ≥ 8.0 mm 仍属揉泥粗泥团阶段。 */
    const val BOUND_B4 = 8.0

    /** 档界 B3：5.0 ≤ 壁厚 < 8.0 mm 属拉坯段。 */
    const val BOUND_B3 = 5.0

    /** 档界 B2：3.0 ≤ 壁厚 < 5.0 mm 属修足段。 */
    const val BOUND_B2 = 3.0

    /** 档界 B1：1.5 ≤ 壁厚 < 3.0 mm 属开孔段。 */
    const val BOUND_B1 = 1.5

    /** 工艺壁厚上限（mm）：超过视为超巨厚样。 */
    const val MAX_THICK = 30.0

    /** 工艺壁厚下限（mm）：薄于此值且为正，视为废薄样。 */
    const val MIN_THICK = 0.2

    /**
     * 边界归属写死：四档边界一律左闭右开，下界含入本档。
     * 理由：壁厚削到下界即达到该档标准，等于下界就应记本档而非上一档；
     * 上界不闭，保证同一厚度只被一档认领，不会出现双归属。
     * 落点：8.0 归揉泥，5.0 归拉坯，3.0 归修足，1.5 归开孔。
     */
    fun classify(thickness: Double): ThrowshapeStepOutcome {
        if (!thickness.isFinite()) {
            return ThrowshapeStepOutcome.fail(StepErr.INFINITE, thickness)
        }
        if (thickness < 0.0) {
            return ThrowshapeStepOutcome.fail(StepErr.NEGATIVE, thickness)
        }
        if (thickness > MAX_THICK) {
            return ThrowshapeStepOutcome.fail(StepErr.OVER_MAX, thickness)
        }
        if (thickness < MIN_THICK) {
            return ThrowshapeStepOutcome.fail(StepErr.UNDER_MIN, thickness)
        }
        return when {
            thickness >= BOUND_B4 -> ThrowshapeStepOutcome.ok(StepStage.KNEAD, 0, thickness)
            thickness >= BOUND_B3 -> ThrowshapeStepOutcome.ok(StepStage.THROW, 1, thickness)
            thickness >= BOUND_B2 -> ThrowshapeStepOutcome.ok(StepStage.TRIM, 2, thickness)
            thickness >= BOUND_B1 -> ThrowshapeStepOutcome.ok(StepStage.PIERCE, 3, thickness)
            else -> ThrowshapeStepOutcome.ok(StepStage.BISCUIT, 4, thickness)
        }
    }

    /** 批量落阶：逐条独立，坏壁厚不影响其余。 */
    fun classifyAll(thicknesses: List<Double>): List<ThrowshapeStepOutcome> =
        thicknesses.map { classify(it) }

    /** 档界顺序表，供展示与统计按工艺先后排列。 */
    fun stageOrder(): List<StepStage> =
        listOf(StepStage.KNEAD, StepStage.THROW, StepStage.TRIM, StepStage.PIERCE, StepStage.BISCUIT)

    /** 档位明细表：五段壁厚区间与工艺说明一一对应。 */
    fun bandTable(): List<StepBandInfo> = listOf(
        StepBandInfo(StepStage.KNEAD, BOUND_B4, Double.POSITIVE_INFINITY, "粗泥团压实，壁厚尚未拉制"),
        StepBandInfo(StepStage.THROW, BOUND_B3, BOUND_B4, "拉坯成型，壁身初步拉高"),
        StepBandInfo(StepStage.TRIM, BOUND_B2, BOUND_B3, "修足找平，底足与壁身收薄"),
        StepBandInfo(StepStage.PIERCE, BOUND_B1, BOUND_B2, "排水开孔，孔位周边壁厚复核"),
        StepBandInfo(StepStage.BISCUIT, 0.0, BOUND_B1, "素烧前薄胎，待入窑素烧")
    )

    /** 查单档信息；未在册档位返回 null，调用方需自保。 */
    fun bandInfo(stage: StepStage): StepBandInfo? =
        bandTable().firstOrNull { it.stage == stage }

    /** 工序序号：揉泥为 0，向后递增，便于跨档比较先后。 */
    fun stageIndex(stage: StepStage): Int = stageOrder().indexOf(stage)

    /**
     * 相邻两壁厚的走向判定。
     * 新值更薄判前进，更厚判回退，相等判停留；非有限值不参与走向比较。
     */
    fun trend(previous: Double, current: Double): StepTrend = when {
        !previous.isFinite() || !current.isFinite() -> StepTrend.STEADY
        current < previous -> StepTrend.PROGRESSED
        current > previous -> StepTrend.REGRESSED
        else -> StepTrend.STEADY
    }

    /** 把任意壁厚夹到工艺区间内，供下料参考；NaN 先归零再夹。 */
    fun clampThickness(thickness: Double): Double = when {
        !thickness.isFinite() -> MIN_THICK
        thickness < MIN_THICK -> MIN_THICK
        thickness > MAX_THICK -> MAX_THICK
        else -> thickness
    }

    /** 各工序段对应的成型要点备注，供交底记录取用。 */
    fun stageNote(stage: StepStage): String = bandInfo(stage)?.description ?: "未在册工序"

    /** 两档之间是否为相邻工序；不相邻也给出文字提示。 */
    fun adjacent(from: StepStage, to: StepStage): Boolean =
        Math.abs(stageIndex(from) - stageIndex(to)) == 1

    /** 壁厚落在档内的文字范围，展示用。 */
    fun bandRangeText(stage: StepStage): String {
        val info = bandInfo(stage) ?: return "未知区间"
        return if (info.high.isInfinite()) "≥ ${info.low} mm" else "[${info.low}, ${info.high}) mm"
    }

    /** 壁厚是否落在可落阶区间；非法值一律 false。 */
    fun isValidThickness(thickness: Double): Boolean = classify(thickness).isValid

    /** 两工序先后差：正为后段，负为前段，零为同段。 */
    fun stageDiff(from: StepStage, to: StepStage): Int =
        stageIndex(to) - stageIndex(from)

    /** 错误码人话标签，供废样记录直接引用。 */
    fun reasonLabel(err: StepErr): String = when (err) {
        StepErr.OK -> "落阶有效"
        StepErr.INFINITE -> "壁厚非有限"
        StepErr.NEGATIVE -> "壁厚为负"
        StepErr.OVER_MAX -> "超工艺上限"
        StepErr.UNDER_MIN -> "低于工艺下限"
    }

    /** 档位总数：固定五段。 */
    fun bandCount(): Int = bandTable().size

    /** 单条落阶结果的文字描述：有效给工序名，非法给原因。 */
    fun describe(outcome: ThrowshapeStepOutcome): String =
        if (outcome.isValid) {
            "${outcome.stage?.label}（${bandRangeText(outcome.stage!!)}）"
        } else {
            reasonLabel(outcome.err)
        }

    /** 工艺壁厚区间中段厚度，用作放样参照值。 */
    fun bandMidpoint(stage: StepStage): Double {
        val info = bandInfo(stage) ?: return 0.0
        return if (info.high.isInfinite()) info.low else (info.low + info.high) / 2.0
    }

    /** 壁厚是否达到开孔段及以后的薄度，供选配透气孔位参考。 */
    fun isThinEnoughForPierce(thickness: Double): Boolean =
        classify(thickness).stage == StepStage.PIERCE || classify(thickness).stage == StepStage.BISCUIT

    /** 工序链文字：按工艺先后连成一行，交底用。 */
    fun stageChainText(): String =
        stageOrder().joinToString(" → ") { it.label }

    /** 整批壁厚是否全部可落阶；任一非法即 false。 */
    fun allValid(thicknesses: List<Double>): Boolean =
        thicknesses.all { isValidThickness(it) }

    /** 落阶结果是否有效且属于指定工序段。 */
    fun matchesStage(outcome: ThrowshapeStepOutcome, stage: StepStage): Boolean =
        outcome.isValid && outcome.stage == stage

    /** 工艺壁厚上下限文字，供参数表展示。 */
    fun thicknessLimitText(): String = "$MIN_THICK ~ $MAX_THICK mm"

    /** 单档壁厚是否在合法区间内（不含边界归属判定）。 */
    fun withinLimits(thickness: Double): Boolean =
        thickness.isFinite() && thickness >= MIN_THICK && thickness <= MAX_THICK

    /** 工序段总数，固定五段。 */
    fun stageCount(): Int = stageOrder().size

    /** 取工序段中文标签，供记录直接展示。 */
    fun labelOf(stage: StepStage): String = stage.label

    /** 是否仍属粗泥厚胎：未进入拉坯及以后工序。 */
    fun isThickRaw(thickness: Double): Boolean =
        classify(thickness).stage == StepStage.KNEAD

    /** 工序段中文标签顺序表，与档位表对齐。 */
    fun labels(): List<String> = stageOrder().map { it.label }

    /** 壁厚是否初步可信：有限且非负；更细的档位判定另走 classify。 */
    fun plausible(thickness: Double): Boolean =
        thickness.isFinite() && thickness >= 0.0
}
