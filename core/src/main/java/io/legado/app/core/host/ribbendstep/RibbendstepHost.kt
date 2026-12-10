package io.legado.app.core.host.ribbendstep

/**
 * 分阶计算宿主：厚度越界只回错误码，不抛异常；
 * 边界等值归属在 [matchStage] 内写死，避免两阶重复计工。
 */
class RibbendstepHost {

    /** 入口：先校验有限性与区间，再落阶；非法输入返回阶号 0 的空结果。 */
    fun classify(input: RibbendstepInput): RibbendstepResult {
        return classifyThickness(input.thicknessMm)
    }

    /** 直传厚度的重载：便于台账逐条落阶，不必先包输入对象。 */
    fun classifyThickness(thicknessMm: Double): RibbendstepResult {
        val code = validate(thicknessMm)
        if (code != RIBB_OK) {
            return RibbendstepResult(0, "", thicknessMm, "", boundaryHit = false, errorCode = code)
        }
        val stage = matchStage(thicknessMm)
            ?: return RibbendstepResult(0, "", thicknessMm, "", boundaryHit = false, errorCode = RIBB_ERR_OVERSIZE)
        val hit = isBoundary(thicknessMm)
        return RibbendstepResult(
            stepIndex = stage.index,
            stepName = stage.name,
            thicknessMm = thicknessMm,
            bandLabel = stage.bandLabel,
            boundaryHit = hit,
            errorCode = RIBB_OK,
        )
    }

    /** 批量落阶：逐条独立判定，返回顺序与入参一致。 */
    fun classifyAll(thicknessList: List<Double>): List<RibbendstepResult> {
        val out = ArrayList<RibbendstepResult>(thicknessList.size)
        for (t in thicknessList) {
            out.add(classifyThickness(t))
        }
        return out
    }

    /**
     * 校验：有限性优先，再判非正与超上限；
     * 任一项不满足即返回对应错误码，全部通过返回 RIBB_OK。
     */
    private fun validate(thicknessMm: Double): Int {
        if (!thicknessMm.isFinite()) return RIBB_ERR_NON_FINITE
        if (thicknessMm <= RIBB_MIN_THICK_MM) return RIBB_ERR_NON_POSITIVE
        if (thicknessMm > RIBB_MAX_THICK_MM) return RIBB_ERR_OVERSIZE
        return RIBB_OK
    }

    /**
     * 落阶判定：边界值一律归薄侧一阶（高阶）。
     * 理由：骨料到达边界厚度时，上一阶的加工量已经做完，再把它记回厚侧阶
     * 会造成同一工步被两阶重复计工；归薄侧与“做到这个厚度才进下一阶”的
     * 工坊习惯一致。故 t == B1 落打磨，t == B2 落烫钉，t == B3 落穿面，
     * t == B4 收拢边。
     */
    private fun matchStage(thicknessMm: Double): RibbStageDef? {
        for (stage in RIBB_STAGES) {
            val inside = if (stage.lowerOpen) {
                thicknessMm > stage.lowerBound
            } else {
                thicknessMm > RIBB_MIN_THICK_MM
            }
            val underUpper = if (stage.upperBound.isInfinite()) {
                true
            } else {
                thicknessMm <= stage.upperBound
            }
            if (inside && underUpper) return stage
        }
        return null
    }

    /** 是否正落在四档边界值上：用于登记“临界转阶”的料。 */
    private fun isBoundary(thicknessMm: Double): Boolean {
        return thicknessMm == RIBB_BOUNDARY_1 ||
            thicknessMm == RIBB_BOUNDARY_2 ||
            thicknessMm == RIBB_BOUNDARY_3 ||
            thicknessMm == RIBB_BOUNDARY_4
    }

    /** 距下一转阶边界还差多少毫米：正数表示还要磨掉这么多才进下一阶。 */
    fun distanceToNextBoundary(thicknessMm: Double): Double {
        val result = classifyThickness(thicknessMm)
        if (!result.ok) return 0.0
        return when (result.stepIndex) {
            1 -> thicknessMm - RIBB_BOUNDARY_1
            2 -> thicknessMm - RIBB_BOUNDARY_2
            3 -> thicknessMm - RIBB_BOUNDARY_3
            4 -> thicknessMm - RIBB_BOUNDARY_4
            else -> 0.0
        }
    }

    /** 阶名按阶号直取：排程表补名时用；非法阶号回空串。 */
    fun stageNameOf(stepIndex: Int): String {
        return RIBB_STAGES.firstOrNull { it.index == stepIndex }?.name ?: ""
    }

    /** 按厚度估参考工时：先落阶再取该阶工时；非法料回 0 分钟。 */
    fun estimateWorkMinutes(thicknessMm: Double): Int {
        val result = classifyThickness(thicknessMm)
        if (!result.ok) return 0
        return ribbWorkMinutes(result.stepIndex)
    }

    /** 下一道阶号：末道之后回 0，表示工序走完；非法阶号回 0。 */
    fun nextStageOf(stepIndex: Int): Int {
        if (stepIndex < 1 || stepIndex >= RIBB_STEP_COUNT) return 0
        return stepIndex + 1
    }

    /** 上一道阶号：首道之前回 0，表示尚未开工；非法阶号回 0。 */
    fun previousStageOf(stepIndex: Int): Int {
        if (stepIndex <= 1 || stepIndex > RIBB_STEP_COUNT) return 0
        return stepIndex - 1
    }

    /**
     * 工序进度：阶号除以总阶数，落在 (0,1]；非法料回 0。
     * 为什么按阶号线性折算：五道工序顺序固定，进度只走到当前阶，不按厚度插值。
     */
    fun stageProgress(stepIndex: Int): Double {
        if (stepIndex < 1 || stepIndex > RIBB_STEP_COUNT) return 0.0
        return stepIndex.toDouble() / RIBB_STEP_COUNT.toDouble()
    }

    /** 工序工时视图：把阶定义与参考工时拼成一条，排程表直读。 */
    fun stageWorkOf(stepIndex: Int): StageWork? {
        val def = RIBB_STAGES.firstOrNull { it.index == stepIndex } ?: return null
        return StageWork(
            index = def.index,
            name = def.name,
            minutes = ribbWorkMinutes(stepIndex),
            bandLabel = def.bandLabel,
        )
    }

    /** 五阶顺序清单：排程表头按此顺序铺列，不打乱厚薄次序。 */
    fun stageSequence(): List<RibbStageDef> = RIBB_STAGES
}
