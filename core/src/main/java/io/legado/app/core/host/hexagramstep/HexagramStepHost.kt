package io.legado.app.core.host.hexagramstep

/**
 * 卦阶切分（step）执行层：按位序判定落阶，等值归属写死不随调用方波动。
 * 为什么边界归属写死：同一爻位在不同批次必须落到同一阶，统计结果才可复算；
 * 若把边界位做成可配置，跨批次的分布表会不可比。
 * 适用条件：位序约定一至六；越界位序返回无效标记对象，不抛异常。
 */
class HexagramStepHost {

    /**
     * 判定单爻位落在哪一阶。
     * 位序不在一至六时返回 INVALID 兜底与无效标记，调用方按 isValid 分流。
     * 落阶规则随枚举写死，保证同一爻位跨批次落到同一阶，分布表可横向复算。
     */
    fun classify(position: Int): StepPlacement {
        if (position < 1 || position > 6) {
            return StepPlacement(
                position = position,
                stage = HexagramStage.INVALID,
                boundaryNote = "位序越界，不属任何阶",
                isValid = false
            )
        }
        val stage = stageOf(position)
        val note = boundaryNote(position, stage)
        return StepPlacement(position = position, stage = stage, boundaryNote = note, isValid = true)
    }

    /**
     * 对一卦六位（或任意位序列）逐位落阶并汇总各阶计数。
     * 序列为空定格错误码一；含越界位序定格错误码二，但有效位仍给出落阶，便于定位坏位。
     */
    fun classifyHexagram(positions: List<Int>): StepOutcome {
        if (positions.isEmpty()) {
            return StepOutcome(errorCode = 1, placements = emptyList(), stageCounts = emptyMap())
        }

        val placements = positions.map { classify(it) }
        val invalidCount = placements.count { !it.isValid }
        val counts = placements.filter { it.isValid }
            .groupingBy { it.stage.index }
            .eachCount()

        val errorCode = if (invalidCount > 0) 2 else 0
        return StepOutcome(errorCode = errorCode, placements = placements, stageCounts = counts)
    }

    /** 按枚举区间匹配落阶；五爻并入四阶是写死口径，不在此分支做弹性判断。 */
    private fun stageOf(position: Int): HexagramStage = when (position) {
        1 -> HexagramStage.STAGE_CHU
        2 -> HexagramStage.STAGE_ER
        3 -> HexagramStage.STAGE_SAN
        4, 5 -> HexagramStage.STAGE_SI
        6 -> HexagramStage.STAGE_SHANG
        else -> HexagramStage.INVALID
    }

    /**
     * 边界说明：贴下界、贴上界、单爻位、阶内四档。
     * 为什么要标注贴边位：贴边位最容易在口径调整时被误挪，标注后报告可追溯归属依据。
     */
    private fun boundaryNote(position: Int, stage: HexagramStage): String = when {
        stage.low == stage.high -> "单爻位，贴本阶上下界"
        position == stage.low -> "贴本阶下界，归本阶"
        position == stage.high -> "贴本阶上界，归本阶"
        else -> "阶内位"
    }

    /** 按阶序号反查枚举；越界序号返回空，调用方按空兜底，不抛异常。 */
    fun stageByIndex(index: Int): HexagramStage? = HexagramStage.values().firstOrNull { it.index == index }

    /** 单条落阶的可读说明：合法位给阶名与边界注，越界位给越界说明。 */
    fun describePlacement(placement: StepPlacement): String = when {
        placement.isValid -> "${placement.stage.title}：${placement.boundaryNote}"
        else -> "位序 ${placement.position} 越界"
    }

    /** 合法位序全集：一至六，供报告与测试核对口径覆盖范围。 */
    fun validPositionSet(): List<Int> = (StepConvention.MIN_POSITION..StepConvention.MAX_POSITION).toList()

    /** 统计出参里的越界条数：定位坏位时先看这个数是否为零。 */
    fun invalidPlacementCount(outcome: StepOutcome): Int {
        return outcome.placements.count { !it.isValid }
    }

    /** 位序是否贴阶边界：贴边位在口径调整时最易被误挪，单独标出供复核。 */
    fun positionIsBoundary(position: Int): Boolean {
        if (position < StepConvention.MIN_POSITION || position > StepConvention.MAX_POSITION) return false
        val stage = stageOf(position)
        return position == stage.low || position == stage.high
    }

    /** 位序到阶名的直查入口：越界位返回“未知阶”，不抛异常。 */
    fun stageTitleOf(position: Int): String {
        val placement = classify(position)
        return if (placement.isValid) placement.stage.title else "未知阶"
    }

    /** 出参中贴边界的条数：报告可据此提示边界位归属已按写死口径锁定。 */
    fun boundaryPlacementCount(outcome: StepOutcome): Int {
        return outcome.placements.count { positionIsBoundary(it.position) }
    }

    /** 单阶命中条数：按阶号查落位爻数，缺阶返回零。 */
    fun countOfStage(outcome: StepOutcome, stageIndex: Int): Int {
        return outcome.stageCounts[stageIndex] ?: 0
    }

    /** 六位到阶名的对照清单：逐位列出所落阶，供整卦归属一览。 */
    fun positionStageTable(): List<Pair<Int, String>> {
        return standardPositions().map { it to stageTitleOf(it) }
    }

    /** 阶枚举到区间文本的直查：报告按阶号取区间，不必再碰枚举字段。 */
    fun stageRangeText(stage: HexagramStage): String = "${stage.low} 至 ${stage.high} 位"

    /** 阶枚举到归属口径说明：与边界表同源，避免两处文案漂移。 */
    fun stageAttribution(stage: HexagramStage): String = "边界位固定归入本阶，不跨相邻阶"

    /** 标准六爻位序：初到上，供整卦默认落阶时使用。 */
    fun standardPositions(): List<Int> = listOf(1, 2, 3, 4, 5, 6)

    /** 按阶号归集落阶明细：同阶爻位列在一起，便于逐阶核对归属。 */
    fun placementsByStage(outcome: StepOutcome): Map<Int, List<StepPlacement>> {
        return outcome.placements.filter { it.isValid }
            .groupBy { it.stage.index }
    }

    /** 出参一句话摘要：错误码加有效与越界条数，供日志与报告头使用。 */
    fun describeOutcome(outcome: StepOutcome): String {
        val invalid = invalidPlacementCount(outcome)
        val valid = outcome.placements.size - invalid
        return "位序 ${outcome.placements.size} 条，有效 $valid 条，越界 $invalid 条"
    }

    /** 五阶报告行：区间文本与归属口径一次性拼好，避免报告层重复格式化。 */
    fun reportRows(): List<StageReport> = boundaryRows().map { row ->
        StageReport(
            stageIndex = row.stageIndex,
            title = row.title,
            rangeText = "${row.lower} 至 ${row.upper} 位",
            attribution = row.equalAttribution
        )
    }

    /** 五阶边界表：供报告与统计层直接复用，保证口径与枚举一致。 */
    fun boundaryRows(): List<StageBoundary> = HexagramStage.values().map { stage ->
        StageBoundary(
            stageIndex = stage.index,
            title = stage.title,
            lower = stage.low,
            upper = stage.high,
            equalAttribution = "边界位固定归入本阶，不跨相邻阶"
        )
    }
}
