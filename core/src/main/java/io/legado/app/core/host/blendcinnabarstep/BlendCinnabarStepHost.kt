package io.legado.app.core.host.blendcinnabarstep


/**
 * 捣硃分阶注记——判定层。
 * 职责：按稠度评分把一批泥料归入研硃/配油/捣揉/入盒/封盖五阶之一。
 * 边界纪律：越界返回错误码确定对象，不抛异常；边界值归属规则写死在下方注释。
 */
class BlendCinnabarStepHost {

    /**
     * 稠度落阶判定。
     *
     * 边界归属（写死，勿改）：恰等于边界值的样本归入高阶（右闭区间）。
     * 理由：稠度达标即视为上一阶工序已经完成，应跨入下一阶；若归低阶，临界料会被
     * 反复退回重捣，工序在两阶之间摇摆，台账也无法稳定统计各阶停留时长。
     * 因此区间划分为：
     * 研硃 [0, 20)、配油 [20, 40)、捣揉 [40, 60)、入盒 [60, 80)、封盖 [80, 100]。
     *
     * @param consistency 稠度评分，合法区间 [0, 100]
     * @return 落阶结果，code 为 [StepCode.OK] 时 stageIndex 有效
     */
    fun classify(consistency: Double): BlendCinnabarStepModel {
        // 非有限值最先拦：NaN 比较恒为 false，不拦会误落到末阶。
        if (!isFinite(consistency)) {
            return BlendCinnabarStepModel(
                consistency = consistency,
                stageIndex = 0,
                stageName = "未定阶",
                lowerBound = MIN_CONSISTENCY,
                upperBound = MAX_CONSISTENCY,
                code = StepCode.ERR_NAN,
                note = "稠度为 NaN 或无穷大，无法落阶",
            )
        }

        if (consistency < MIN_CONSISTENCY) {
            return BlendCinnabarStepModel(
                consistency = consistency,
                stageIndex = 0,
                stageName = "未定阶",
                lowerBound = MIN_CONSISTENCY,
                upperBound = BOUNDARY_1,
                code = StepCode.ERR_LOW,
                note = "稠度 ${fmt(consistency)} 低于下限 $MIN_CONSISTENCY，散度超出工艺记录",
            )
        }

        if (consistency > MAX_CONSISTENCY) {
            return BlendCinnabarStepModel(
                consistency = consistency,
                stageIndex = 0,
                stageName = "未定阶",
                lowerBound = BOUNDARY_4,
                upperBound = MAX_CONSISTENCY,
                code = StepCode.ERR_HIGH,
                note = "稠度 ${fmt(consistency)} 高于上限 $MAX_CONSISTENCY，膏体超出工艺记录",
            )
        }

        // 五阶判定：边界值走高阶分支，故每阶下界用 >=、上界用 <。
        val stage = when {
            consistency < BOUNDARY_1 -> stageOf(STAGE_GRIND, MIN_CONSISTENCY, BOUNDARY_1)
            consistency < BOUNDARY_2 -> stageOf(STAGE_OIL, BOUNDARY_1, BOUNDARY_2)
            consistency < BOUNDARY_3 -> stageOf(STAGE_POUND, BOUNDARY_2, BOUNDARY_3)
            consistency < BOUNDARY_4 -> stageOf(STAGE_FILL, BOUNDARY_3, BOUNDARY_4)
            else -> stageOf(STAGE_SEAL, BOUNDARY_4, MAX_CONSISTENCY)
        }

        return BlendCinnabarStepModel(
            consistency = consistency,
            stageIndex = stage.first,
            stageName = stage.second,
            lowerBound = stage.third,
            upperBound = stage.fourth,
            code = StepCode.OK,
            note = "稠度 ${fmt(consistency)} 落入${stage.second}阶（${fmt(stage.third)}–${fmt(stage.fourth)}）",
        )
    }

    /** 按序号取工序名与区间，集中一处便于改名不改判定分支。 */
    private fun stageOf(
        index: Int,
        lower: Double,
        upper: Double,
    ): Quadruple {
        val name = when (index) {
            STAGE_GRIND -> "研硃"
            STAGE_OIL -> "配油"
            STAGE_POUND -> "捣揉"
            STAGE_FILL -> "入盒"
            STAGE_SEAL -> "封盖"
            else -> "未定阶"
        }
        return Quadruple(index, name, lower, upper)
    }

    /** 内部小元组：避免判定分支里反复拼四个返回值。 */
    private data class Quadruple(
        val first: Int,
        val second: String,
        val third: Double,
        val fourth: Double,
    )

    /**
     * 距下一阶还差的稠度分。
     * 口径：合法样本返回当前阶上界与本值之差；已到末阶记 0；非法入参记 -1 作哨兵，
     * 调用方凭负数识别异常，不必另抛异常。
     */
    fun distanceToNext(consistency: Double): Double {
        if (!isFinite(consistency) || consistency < MIN_CONSISTENCY || consistency > MAX_CONSISTENCY) {
            return -1.0
        }
        return when {
            consistency < BOUNDARY_1 -> BOUNDARY_1 - consistency
            consistency < BOUNDARY_2 -> BOUNDARY_2 - consistency
            consistency < BOUNDARY_3 -> BOUNDARY_3 - consistency
            consistency < BOUNDARY_4 -> BOUNDARY_4 - consistency
            else -> 0.0
        }
    }

    /** 判断稠度是否恰落在任一档边界上；边界值归属规则见 classify 注释，单列判定便于台账圈出临界料复核。 */
    fun isBoundary(consistency: Double): Boolean {
        if (!isFinite(consistency)) return false
        return STEP_BOUNDARIES.any { it == consistency }
    }

    /** 取指定阶的工艺简述；阶号越界返回空串，不给调用方留异常分支。 */
    fun describeStage(stage: Int): String {
        return STAGE_DESCRIPTIONS[stage] ?: ""
    }

    /** 取指定阶的区间说明；阶号越界返回 null 之外的哨兵式空区间，调用方按 index 判。 */
    fun stageInterval(stage: Int): StageInterval {
        return STAGE_INTERVALS.firstOrNull { it.index == stage }
            ?: StageInterval(0, "未定阶", MIN_CONSISTENCY, MAX_CONSISTENCY)
    }

    /**
     * 取指定阶稠度中值，作为该阶的代表样本点。
     * 用途：台账画区间分布时，中值比边界值更能代表一阶的典型稠度；非法阶返回 -1 哨兵。
     */
    fun medianOf(stage: Int): Double {
        val interval = stageInterval(stage)
        if (interval.index == 0) return -1.0
        return (interval.lower + interval.upper) / 2.0
    }

    /**
     * 取指定阶的下一阶号。
     * 末阶返回 0 哨兵，表已无后续工序；阶号越界同样返回 0，供流程衔接处判断是否收官。
     */
    fun nextStageOf(stage: Int): Int {
        return when (stage) {
            STAGE_GRIND -> STAGE_OIL
            STAGE_OIL -> STAGE_POUND
            STAGE_POUND -> STAGE_FILL
            STAGE_FILL -> STAGE_SEAL
            else -> 0
        }
    }

    /** 是否末阶：封盖之后再无工序，流程衔接处据此判断是否收官。 */
    fun isLastStage(stage: Int): Boolean = stage == STAGE_SEAL

    /** 判语数字格式化：两位小数，非有限值给确定串。 */
    private fun fmt(v: Double): String {
        if (!isFinite(v)) return "非有限"
        return String.format("%.2f", v)
    }

    /** 有限性判断：NaN 与正负无穷都视为不可用。 */
    private fun isFinite(value: Double): Boolean = !value.isNaN() && !value.isInfinite()
}
