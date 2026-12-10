package io.legado.app.core.host.hollowsole

/**
 * 凿齿分阶宿主：把合法齿高映射到五道工序阶。
 * 宿主无内部可变状态，同齿高重复落阶结果一致（幂等）；非法入参返占位回执，不抛异常。
 */
class HollowSoleHost {

    /**
     * 落阶主入口。
     * 边界归属写死：四档边界值一律归高阶（区间左闭右开）。
     * 理由：齿高达到边界即视为已进入下一阶工序；若边界归低阶，同一边界会被相邻两阶
     * 在工序排程上反复认领，落阶判定出现歧义。故 10.0 落刨平、20.0 落凿齿、
     * 30.0 落装带、40.0 落打磨，边界值不留在低阶段尾。
     */
    fun classify(toothHeight: Double): StageResult {
        val code = HollowSoleValidator.validate(toothHeight)
        if (code != StageCode.OK) {
            // 非法支路：阶位取首阶占位，段号 -1，绝不返 null。
            return StageResult(
                stage = ToothStage.SELECT_BOARD,
                bandIndex = -1,
                code = code,
                reason = HollowSoleValidator.reasonOf(code)
            )
        }
        val stage = pickStage(toothHeight)
        val bandIndex = stage.ordinal
        return StageResult(
            stage = stage,
            bandIndex = bandIndex,
            code = StageCode.OK,
            reason = HollowSoleValidator.reasonOf(StageCode.OK)
        )
    }

    /**
     * 按边界自上而下比段；when 分支顺序即优先级，命中即止。
     * 每段上界不含在本段内（< 上界），保证边界值被推入下一高阶段。
     */
    private fun pickStage(toothHeight: Double): ToothStage = when {
        toothHeight < HollowSoleSpec.BOUNDARY_1 -> ToothStage.SELECT_BOARD
        toothHeight < HollowSoleSpec.BOUNDARY_2 -> ToothStage.PLANE_FLAT
        toothHeight < HollowSoleSpec.BOUNDARY_3 -> ToothStage.CHISEL_TOOTH
        toothHeight < HollowSoleSpec.BOUNDARY_4 -> ToothStage.STRAP_ON
        else -> ToothStage.POLISH
    }

    /** 取某阶的中文工序名，供上层注记直出。 */
    fun labelOf(stage: ToothStage): String = stage.label

    /** 五阶是否齐全：供自检确认边界表与枚举一一对应，防加阶漏改。 */
    fun stageCount(): Int = ToothStage.values().size

    /**
     * 取某阶段位区间。
     * 区间左闭右开：下界含在本段，上界推入下一高阶段；与落阶判定同口径。
     */
    fun bandOf(stage: ToothStage): StageBand = when (stage) {
        ToothStage.SELECT_BOARD -> StageBand(stage, Double.NEGATIVE_INFINITY, HollowSoleSpec.BOUNDARY_1)
        ToothStage.PLANE_FLAT -> StageBand(stage, HollowSoleSpec.BOUNDARY_1, HollowSoleSpec.BOUNDARY_2)
        ToothStage.CHISEL_TOOTH -> StageBand(stage, HollowSoleSpec.BOUNDARY_2, HollowSoleSpec.BOUNDARY_3)
        ToothStage.STRAP_ON -> StageBand(stage, HollowSoleSpec.BOUNDARY_3, HollowSoleSpec.BOUNDARY_4)
        ToothStage.POLISH -> StageBand(stage, HollowSoleSpec.BOUNDARY_4, Double.POSITIVE_INFINITY)
    }

    /** 五段区间成表：顺序即工艺先后，供上层画工序带对照。 */
    fun bandList(): List<StageBand> = ToothStage.values().map { bandOf(it) }

    /** 取下一阶；已是末阶返 null，不回绕到头阶。 */
    fun nextOf(stage: ToothStage): ToothStage? {
        val next = stage.ordinal + 1
        return ToothStage.values().getOrNull(next)
    }

    /** 取上一阶；已是首阶返 null，不回绕到末阶。 */
    fun previousOf(stage: ToothStage): ToothStage? {
        val prev = stage.ordinal - 1
        return ToothStage.values().getOrNull(prev)
    }

    /** 判断齿高是否正好落在四档边界上；边界值归属见 classify 注释。 */
    fun isBoundary(toothHeight: Double): Boolean {
        return HollowSoleSpec.boundaries().any { it == toothHeight }
    }

    /** 段位注记：工序名加区间上下界，直出工艺档。 */
    fun describe(stage: ToothStage): String {
        val band = bandOf(stage)
        return "${stage.label}〔${band.lowerInclusive}–${band.upperExclusive}）"
    }

    /** 工序顺序全表：按工艺先后排列，供上层画工序流。 */
    fun sequence(): List<ToothStage> = ToothStage.values().toList()

    /** 取阶位序号：首阶为 0，末阶为 4，与枚举下标一致。 */
    fun ordinalOf(stage: ToothStage): Int = stage.ordinal

    /** 是否首阶：选板之前无工序。 */
    fun isFirst(stage: ToothStage): Boolean = stage.ordinal == 0

    /** 是否末阶：打磨之后无工序。 */
    fun isLast(stage: ToothStage): Boolean = stage.ordinal == ToothStage.values().lastIndex

    /** 段位下界：首阶下界为负无穷，其余取前一档边界。 */
    fun lowerBoundOf(stage: ToothStage): Double = bandOf(stage).lowerInclusive

    /** 段位上界：末阶上界为正无穷，其余取本档边界。 */
    fun upperBoundOf(stage: ToothStage): Double = bandOf(stage).upperExclusive

    /** 落阶并带工艺说明：在 classify 回执之外补一句该阶做什么。 */
    fun classifyWithDescription(toothHeight: Double): Pair<StageResult, String> {
        val result = classify(toothHeight)
        return result to StageMeta.description(result.stage)
    }

    /** 只取回执码：不需要阶位时的轻量入口，口径与 classify 一致。 */
    fun classifyCode(toothHeight: Double): StageCode = HollowSoleValidator.validate(toothHeight)

    /** 取阶位序号：对外暴露枚举下标，供段位进度条定位。 */
    fun bandIndexOf(stage: ToothStage): Int = stage.ordinal

    /** 相邻阶位：前一阶与后一阶组成对，首尾端为 null，不回绕。 */
    fun neighbors(stage: ToothStage): Pair<ToothStage?, ToothStage?> {
        return previousOf(stage) to nextOf(stage)
    }

    /** 边界档数：四档边界切五阶，供自检边界表数量是否齐全。 */
    fun boundaryCount(): Int = HollowSoleSpec.boundaries().size

    /** 全工序注记成表：逐阶带区间与说明，直出工艺档清单。 */
    fun describeAll(): List<String> {
        return ToothStage.values().map { stage ->
            "${describe(stage)}：${StageMeta.description(stage)}"
        }
    }

    /**
     * 工序进度：序号除以阶数减一，首阶 0.0、末阶 1.0。
     * 适用条件：只描述工序位置，不代表齿高尺寸；总阶数为 1 时进度返 0.0 防除零。
     */
    fun progressOf(stage: ToothStage): StageProgress {
        val total = ToothStage.values().size
        val ratio = if (total <= 1) 0.0 else stage.ordinal.toDouble() / (total - 1)
        return StageProgress(stage = stage, index = stage.ordinal, total = total, ratio = ratio)
    }

    /** 工序链路：当前阶前后邻阶打包，首尾端邻阶为 null。 */
    fun chainOf(stage: ToothStage): ChainLink {
        return ChainLink(
            current = stage,
            previous = previousOf(stage),
            next = nextOf(stage)
        )
    }

    /** 按齿高取进度：非法齿高按首阶进度占位，不抛异常。 */
    fun progressByHeight(toothHeight: Double): StageProgress {
        val result = classify(toothHeight)
        return progressOf(result.stage)
    }

    /** 按序号取边界值：越界序号返 null，不抛越界。 */
    fun boundaryAt(index: Int): Double? {
        return HollowSoleSpec.boundaries().getOrNull(index)
    }

    /** 首阶：工序链起点，选板之前无活可做。 */
    fun firstStage(): ToothStage = ToothStage.values().first()

    /** 末阶：工序链终点，打磨之后出件。 */
    fun lastStage(): ToothStage = ToothStage.values().last()

    /** 边界值清单：四档边界按升序返回，供边界表与落阶判定对账。 */
    fun boundaryList(): List<Double> = HollowSoleSpec.boundaries()

    /** 工序名清单：五阶中文名按工艺先后排列，供下拉与注记直出。 */
    fun stageLabelList(): List<String> = ToothStage.values().map { it.label }

    /** 全链进度：逐阶出进度值，首阶 0.0、末阶 1.0，供进度条整链绘制。 */
    fun progressChain(): List<StageProgress> = ToothStage.values().map { progressOf(it) }

    /** 某阶边界注记：阶名加上下界，单阶备查用。 */
    fun boundaryNote(stage: ToothStage): String {
        val band = bandOf(stage)
        return "${stage.label} 下界 ${band.lowerInclusive} / 上界 ${band.upperExclusive}"
    }

    /** 是否中段阶：非首非末即中段，供工序进度分组着色。 */
    fun isMiddle(stage: ToothStage): Boolean = !isFirst(stage) && !isLast(stage)
}
