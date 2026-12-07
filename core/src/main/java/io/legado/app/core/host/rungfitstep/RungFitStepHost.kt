package io.legado.app.core.host.rungfitstep

/**
 * 榫踏分阶宿主（RungFitStepHost）。
 *
 * 职责：校验梃径与工序索引，按写死的边界规则落档定阶，并带出档级工艺余量；
 * 不读时钟、不持随机。同一组入参反复调用结果相等（幂等）。
 */
class RungFitStepHost {

    /**
     * 主入口：由梃径与工序索引判定落档、落阶。
     *
     * @param diameterMm 边梃直径（毫米）
     * @param stageIndex 当前工序索引（0–4）
     * @param nowMs 调用时刻（毫秒），由调用方带入，宿主不读系统钟
     * @return StepState：已落阶或失败，绝不抛异常
     */
    fun assign(diameterMm: Double, stageIndex: Int, nowMs: Long): StepState {
        if (diameterMm.isNaN()) {
            return StepState.Failed(StepErrorCode.HAS_NAN, "梃径含非数（NaN），拒绝落阶")
        }
        if (diameterMm <= 0.0) {
            return StepState.Failed(StepErrorCode.DIAM_NOT_POSITIVE, "梃径必须为正")
        }
        if (diameterMm < StepCraft.DIAM_MIN_MM || diameterMm > StepCraft.DIAM_MAX_MM) {
            return StepState.Failed(StepErrorCode.DIAM_OUT_OF_RANGE, "梃径越界，不在 ${StepCraft.DIAM_MIN_MM}–${StepCraft.DIAM_MAX_MM} 毫米")
        }
        if (stageIndex < 0 || stageIndex >= StepCraft.STAGE_COUNT) {
            return StepState.Failed(StepErrorCode.STAGE_INDEX_OUT_OF_RANGE, "工序索引须在 0–4 之间")
        }

        val band = bandOf(diameterMm)
        val stage = stageOf(stageIndex)
        val bounds = boundsOf(band)
        val nextLabel = nextStageLabelOf(stage)
        val remaining = suffixMinutes(stage)
        val spec = StepSpec(
            diameterMm = diameterMm,
            band = band,
            bandRank = band.rank,
            stage = stage,
            bandLowerMm = bounds.first,
            bandUpperMm = bounds.second,
            mortiseDepthMm = band.mortiseDepthMm,
            lashingTurns = band.lashingTurns,
            maxLoadKg = band.maxLoadKg,
            materialGrade = band.materialGrade,
            stageDurationMin = stage.durationMin,
            remainingMinutes = remaining,
            stageTool = stage.tool,
            nextStageLabel = nextLabel,
            boundaryNote = noteOf(band, diameterMm, stage, nowMs),
            errorCode = StepErrorCode.OK,
        )
        return StepState.Assigned(spec)
    }

    /**
     * 落档判定（边界归属写死）：
     * d < 20.0 细梃；20.0 ≤ d < 30.0 中等；30.0 ≤ d < 40.0 粗壮；d ≥ 40.0 重梃。
     * 理由：边界值按"够用即升阶"归高阶——梃径达到下一档下限，即按该档的开孔与
     * 绑扎损耗留余量，避免细料档承担粗工序的切削，也防止临界料被低估强度。
     */
    private fun bandOf(diameterMm: Double): Band = when {
        diameterMm < StepCraft.EDGE_LOW_MM -> Band.Slim
        diameterMm < StepCraft.EDGE_MID_MM -> Band.Medium
        diameterMm < StepCraft.EDGE_HIGH_MM -> Band.Stout
        else -> Band.Heavy
    }

    /** 工序索引转枚举：索引已在 0–4 校验过，取值必然命中。 */
    private fun stageOf(index: Int): Stage {
        return Stage.values().first { it.index == index }
    }

    /** 各档直径上下界：下界含、上界为下一档界（不含），重梃上界含梃径上限。 */
    private fun boundsOf(band: Band): Pair<Double, Double> = when (band) {
        Band.Slim -> Pair(StepCraft.DIAM_MIN_MM, StepCraft.EDGE_LOW_MM)
        Band.Medium -> Pair(StepCraft.EDGE_LOW_MM, StepCraft.EDGE_MID_MM)
        Band.Stout -> Pair(StepCraft.EDGE_MID_MM, StepCraft.EDGE_HIGH_MM)
        Band.Heavy -> Pair(StepCraft.EDGE_HIGH_MM, StepCraft.DIAM_MAX_MM)
    }

    /** 下一阶工序名：末阶绑扎之后记完工，避免流转牌出现空引用。 */
    private fun nextStageLabelOf(stage: Stage): String {
        val next = stage.next()
        return next?.label ?: "完工"
    }

    /**
     * 剩余工时：从当前阶起（含当前阶）到完工的各阶工时之和。
     * 理由：排产要知道这根梃还要多久走完，只给当前阶工时不够，故按后缀累加。
     */
    private fun suffixMinutes(stage: Stage): Int {
        var total = 0
        for (item in Stage.values()) {
            if (item.index >= stage.index) {
                total += item.durationMin
            }
        }
        return total
    }

    /** 边界注记：恰在档界时写明归属；非边界值只标本档区间与工序提示。 */
    private fun noteOf(band: Band, diameterMm: Double, stage: Stage, nowMs: Long): String {
        val onLowEdge = diameterMm == StepCraft.EDGE_LOW_MM
        val onMidEdge = diameterMm == StepCraft.EDGE_MID_MM
        val onHighEdge = diameterMm == StepCraft.EDGE_HIGH_MM
        val edgeText = when {
            onLowEdge -> "20.0 毫米边界归中档（高阶）"
            onMidEdge -> "30.0 毫米边界归粗壮档（高阶）"
            onHighEdge -> "40.0 毫米边界归重梃档（高阶）"
            else -> "落 ${band.label} 档"
        }
        val craftText = "榫深 ${band.mortiseDepthMm} 毫米，绑扎 ${band.lashingTurns} 道，限载 ${band.maxLoadKg} 千克"
        return "$edgeText；${stage.label}→${nextStageLabelOf(stage)}；$craftText；留痕时刻 $nowMs"
    }
}
