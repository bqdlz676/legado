package io.legado.app.core.host.soysaucestep

/**
 * 发酵分阶宿主：按糖度定主阶，按酸度做后阶校正，给出四档糖度与酸度边界归属。
 * 为什么无状态：判定是纯函数，同一样本两次判定逐字相等；计数交给 Stats，保证幂等可复算。
 */
class SoySauceStepHost {

    /**
     * 判定主入口。校验顺序：非有限 → 糖度区间 → 酸度区间 → 落阶。
     * 为什么先拦非有限：NaN 比较恒为 false，不先拦截会把坏样本误落到最低阶。
     */
    fun decide(sample: StepSample): StepDecision {
        if (!isFinite(sample.sugarBrix) || !isFinite(sample.acidity)) {
            return fallback(StepErrorCode.NON_FINITE, "糖度或酸度为 NaN/无穷，无法落阶")
        }
        if (sample.sugarBrix < 0.0) {
            return fallback(StepErrorCode.SUGAR_INVALID, "糖度为负，超出可测区间")
        }
        if (sample.acidity < 0.0) {
            return fallback(StepErrorCode.ACID_INVALID, "酸度为负，超出可测区间")
        }
        val sugarTier = sugarTier(sample.sugarBrix)
        val acidTier = acidTier(sample.acidity)
        val baseStage = stageBySugar(sample.sugarBrix)
        val demoted = sample.acidity >= ACID_HIGH
        val finalStage = if (demoted) demoteOneNotch(baseStage) else baseStage
        val boundaryHit = isSugarBoundary(sample.sugarBrix) || isAcidBoundary(sample.acidity)
        val index = stageIndexOf(finalStage)
        return StepDecision(
            stage = finalStage,
            sugarTier = sugarTier,
            acidTier = acidTier,
            demotedByAcid = demoted,
            boundaryHit = boundaryHit,
            stageIndex = index,
            nextStage = nextStageOf(finalStage),
            stageLabel = labelOf(finalStage),
            errorCode = StepErrorCode.OK,
            message = "落阶判定完成"
        )
    }

    /**
     * 两样本演进比较：先各自落阶，再按阶梯序号定升降与阶差。
     * 为什么单独成方法：工艺跟进需要看批次间是升阶还是回退，只看单阶判断不出趋势。
     */
    fun transition(previous: StepSample, current: StepSample): StepTransition {
        val prevDecision = decide(previous)
        val currDecision = decide(current)
        if (prevDecision.errorCode != StepErrorCode.OK || currDecision.errorCode != StepErrorCode.OK) {
            return StepTransition(
                previous = prevDecision.stage,
                current = currDecision.stage,
                trend = StepTrend.UNKNOWN,
                stageGap = 0,
                note = "样本入参不成立，无法比较演进"
            )
        }
        val gap = currDecision.stageIndex - prevDecision.stageIndex
        val trend = when {
            gap > 0 -> StepTrend.ADVANCED
            gap < 0 -> StepTrend.RETREATED
            else -> StepTrend.HOLD
        }
        val note = when (trend) {
            StepTrend.ADVANCED -> "较上样本升阶 $gap 阶"
            StepTrend.RETREATED -> "较上样本回退 ${-gap} 阶，需复查酸败或取样偏差"
            StepTrend.HOLD -> "与上样本同阶，工艺处于平台期"
            StepTrend.UNKNOWN -> "样本入参不成立"
        }
        return StepTransition(
            previous = prevDecision.stage,
            current = currDecision.stage,
            trend = trend,
            stageGap = gap,
            note = note
        )
    }

    /**
     * 糖度主阶阶梯：下界闭、上界开，恰等于阈值归高阶。
     * 为什么归高阶：达到该阶工艺指标即视为跨入该阶，避免临界样本在两阶间反复横跳。
     */
    private fun stageBySugar(brix: Double): StepStage {
        return when {
            brix < SUGAR_B1 -> StepStage.MAKING_KOJI
            brix < SUGAR_B2 -> StepStage.SACCHARIFICATION
            brix < SUGAR_B3 -> StepStage.ALCOHOLIZATION
            brix < SUGAR_B4 -> StepStage.ESTERIFICATION
            else -> StepStage.AGING
        }
    }

    /** 糖度四档边界：8 / 16 / 24，同样下界闭、上界开，等值归高档。 */
    private fun sugarTier(brix: Double): SugarTier {
        return when {
            brix < SUGAR_B1 -> SugarTier.SUGAR_T1
            brix < SUGAR_B2 -> SugarTier.SUGAR_T2
            brix < SUGAR_T4_EDGE -> SugarTier.SUGAR_T3
            else -> SugarTier.SUGAR_T4
        }
    }

    /** 酸度四档边界：0.5 / 1.5 / 3.0，等值归高档。 */
    private fun acidTier(acid: Double): AcidTier {
        return when {
            acid < ACID_B1 -> AcidTier.ACID_T1
            acid < ACID_B2 -> AcidTier.ACID_T2
            acid < ACID_B3 -> AcidTier.ACID_T3
            else -> AcidTier.ACID_T4
        }
    }

    /**
     * 酸度降级：酸度达到酸败线时回退一阶。
     * 为什么回退而非直接判废：高酸可能是后阶未达成的滞后表现，回退一阶留观察余地，首阶不再下探。
     */
    private fun demoteOneNotch(stage: StepStage): StepStage {
        val index = STAGE_ORDER.indexOf(stage)
        if (index <= 0) {
            return StepStage.MAKING_KOJI
        }
        return STAGE_ORDER[index - 1]
    }

    /** 阶梯序号：主阶顺序表下标；占位阶返回 -1，供演进比较识别无效样本。 */
    private fun stageIndexOf(stage: StepStage): Int {
        val index = STAGE_ORDER.indexOf(stage)
        return if (index < 0) -1 else index
    }

    /** 下一阶：陈酿已是末阶，停留陈酿；占位阶不指向下一阶。 */
    private fun nextStageOf(stage: StepStage): StepStage {
        val index = STAGE_ORDER.indexOf(stage)
        if (index < 0) {
            return StepStage.UNSPECIFIED
        }
        if (index >= STAGE_ORDER.size - 1) {
            return StepStage.AGING
        }
        return STAGE_ORDER[index + 1]
    }

    /** 阶段中文名查表：展示层直接取用，不在界面代码里再写一份阶名映射。 */
    private fun labelOf(stage: StepStage): String {
        return STAGE_LABEL[stage] ?: "未判定"
    }

    /** 边界命中判定：糖度或酸度恰等于任一阶梯阈值时置真，供上层复核临界归属。 */
    private fun isSugarBoundary(brix: Double): Boolean {
        return brix == SUGAR_B1 || brix == SUGAR_B2 || brix == SUGAR_B3 || brix == SUGAR_B4
    }

    private fun isAcidBoundary(acid: Double): Boolean {
        return acid == ACID_B1 || acid == ACID_B2 || acid == ACID_B3
    }

    /** 出错兜底：落阶置 UNSPECIFIED，档位列最低档，不抛异常、不返 null。 */
    private fun fallback(code: StepErrorCode, message: String): StepDecision {
        return StepDecision(
            stage = StepStage.UNSPECIFIED,
            sugarTier = SugarTier.SUGAR_T1,
            acidTier = AcidTier.ACID_T1,
            demotedByAcid = false,
            boundaryHit = false,
            stageIndex = -1,
            nextStage = StepStage.UNSPECIFIED,
            stageLabel = "未判定",
            errorCode = code,
            message = message
        )
    }

    private fun isFinite(value: Double): Boolean {
        return !value.isNaN() && !value.isInfinite()
    }

    companion object {
        /** 糖度主阶边界一：制曲/糖化分界 Brix 8。 */
        const val SUGAR_B1: Double = 8.0
        /** 糖度主阶边界二：糖化/酒化分界 Brix 16。 */
        const val SUGAR_B2: Double = 16.0
        /** 糖度主阶边界三：酒化/酯化分界 Brix 22。 */
        const val SUGAR_B3: Double = 22.0
        /** 糖度主阶边界四：酯化/陈酿分界 Brix 28。 */
        const val SUGAR_B4: Double = 28.0
        /** 糖度三档/四档分界 Brix 24：档位划分独立于主阶阶梯。 */
        const val SUGAR_T4_EDGE: Double = 24.0
        /** 酸度边界一：T1/T2 分界 0.5 g/100mL。 */
        const val ACID_B1: Double = 0.5
        /** 酸度边界二：T2/T3 分界 1.5 g/100mL。 */
        const val ACID_B2: Double = 1.5
        /** 酸度边界三：T3/T4 分界 3.0 g/100mL，同时是降级触发线。 */
        const val ACID_B3: Double = 3.0
        /** 降级触发线：与酸度三档边界三同值，高酸即回退一阶。 */
        const val ACID_HIGH: Double = ACID_B3
        /** 主阶顺序表：回退降级、序号与下一阶都按此表定位。 */
        val STAGE_ORDER: List<StepStage> = listOf(
            StepStage.MAKING_KOJI,
            StepStage.SACCHARIFICATION,
            StepStage.ALCOHOLIZATION,
            StepStage.ESTERIFICATION,
            StepStage.AGING
        )
        /** 阶段中文名映射：与主阶顺序表一一对应，展示层不再另造译名。 */
        val STAGE_LABEL: Map<StepStage, String> = mapOf(
            StepStage.MAKING_KOJI to "制曲",
            StepStage.SACCHARIFICATION to "糖化",
            StepStage.ALCOHOLIZATION to "酒化",
            StepStage.ESTERIFICATION to "酯化",
            StepStage.AGING to "陈酿",
            StepStage.UNSPECIFIED to "未判定"
        )
    }
}
