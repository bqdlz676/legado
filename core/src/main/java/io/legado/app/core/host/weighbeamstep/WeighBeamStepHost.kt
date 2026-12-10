package io.legado.app.core.host.weighbeamstep


/**
 * 权衡精度落阶主机（step 包执行层）。
 *
 * 五阶边界按最小分度（克）划档，归属规则写死为：**闭下界、开上界**。
 * 即恰在边界值的那件器具归入低一档（粗端）：
 *  - 分度 = 100.0 克 → 粗阶（不归略）
 *  - 分度 = 10.0 克 → 略阶（不归准）
 *  - 分度 = 1.0 克 → 准阶（不归精）
 *  - 分度 = 0.1 克 → 精阶（不归密）
 * 为什么这样定：衡器校准时边界分度本身代表该档标称值，归到标称所在档最贴合器物标注；
 * 密阶没有正下界，凡小于 0.1 克者皆入密阶。
 */
class WeighBeamStepHost {

    /**
     * 按最小分度落阶。
     * 非有限值或非正数直接回非法兜底，不抛异常。
     */
    fun classify(resolutionG: Double): WeighBeamStepModel {
        if (!isFinite(resolutionG)) {
            return WeighBeamStepModel.INVALID.copy(
                resolutionG = resolutionG,
                note = "分度含 NaN/无穷，无法落阶",
            )
        }
        if (resolutionG <= 0.0) {
            return WeighBeamStepModel.INVALID.copy(
                resolutionG = resolutionG,
                note = "分度须为正数",
            )
        }
        val level = levelOf(resolutionG)
        val bounds = boundsOf(level)
        return WeighBeamStepModel(
            resolutionG = resolutionG,
            level = level,
            levelName = WeighBeamStepModel.levelNameOf(level),
            lowerBoundG = bounds.first,
            upperBoundG = bounds.second,
            code = 0,
            note = "闭下界开上界；边界值归低一档",
        )
    }

    /**
     * 阶号判定：先比粗端大阈值，逐级向下；等于边界值时落入当前档。
     * 注意比较方向用 ≥ 下界，保证闭下界语义。
     */
    private fun levelOf(resolutionG: Double): Int = when {
        resolutionG >= STEP_BOUND_COARSE -> STEP_LEVEL_COARSE
        resolutionG >= STEP_BOUND_ROUGH -> STEP_LEVEL_ROUGH
        resolutionG >= STEP_BOUND_FAIR -> STEP_LEVEL_FAIR
        resolutionG >= STEP_BOUND_FINE -> STEP_LEVEL_FINE
        else -> STEP_LEVEL_PRECISE
    }

    /** 每阶的区间边界；粗阶上界取无穷大占位，密阶下界取 0。 */
    private fun boundsOf(level: Int): Pair<Double, Double> = when (level) {
        STEP_LEVEL_COARSE -> STEP_BOUND_COARSE to Double.POSITIVE_INFINITY
        STEP_LEVEL_ROUGH -> STEP_BOUND_ROUGH to STEP_BOUND_COARSE
        STEP_LEVEL_FAIR -> STEP_BOUND_FAIR to STEP_BOUND_ROUGH
        STEP_LEVEL_FINE -> STEP_BOUND_FINE to STEP_BOUND_FAIR
        STEP_LEVEL_PRECISE -> 0.0 to STEP_BOUND_FINE
        else -> 0.0 to 0.0
    }

    /**
     * 比较两件谁更精：分度小者更精。
     * @return 1 表示 a 更精，-1 表示 b 更精，0 为同精或同分；任一非法记 0。
     */
    fun finer(aG: Double, bG: Double): Int {
        if (!isFinite(aG) || !isFinite(bG) || aG <= 0.0 || bG <= 0.0) {
            return 0
        }
        return when {
            aG < bG -> 1
            aG > bG -> -1
            else -> 0
        }
    }

    /** 向上加一阶（向更粗）；已在粗阶则停在粗阶，不越界。 */
    fun stepUp(level: Int): Int {
        val next = level - 1
        return if (next < STEP_LEVEL_COARSE) STEP_LEVEL_COARSE else next
    }

    /** 向下加一阶（向更精）；已在密阶则停在密阶，不越界。 */
    fun stepDown(level: Int): Int {
        val next = level + 1
        return if (next > STEP_LEVEL_PRECISE) STEP_LEVEL_PRECISE else next
    }

    /** 批量落阶：逐条独立判定，供统计层直接收列表。 */
    fun classifyAll(resolutions: List<Double>): List<WeighBeamStepModel> {
        return resolutions.map { classify(it) }
    }

    /** 对外暴露某阶区间边界；阶号非法返回零区间，调用方按 isValid 分流。 */
    fun rangeOf(level: Int): Pair<Double, Double> = boundsOf(level)

    /**
     * 一批分度中最精者（分度最小）。
     * 全部非法时返回 null，由调用方兜底；不抛异常。
     */
    fun finestOf(resolutions: List<Double>): Double? {
        val valid = resolutions.filter { isFinite(it) && it > 0.0 }
        return valid.minOrNull()
    }

    /** 一批分度中最粗者（分度最大）；全部非法返回 null。 */
    fun coarsestOf(resolutions: List<Double>): Double? {
        val valid = resolutions.filter { isFinite(it) && it > 0.0 }
        return valid.maxOrNull()
    }

    /**
     * 阶位平移：delta 正为向密阶、负为向粗阶；两端封顶，不越出五阶链。
     * 适用条件：校准记录里需要推算相邻阶位时用，不直接用于落阶判定。
     */
    fun shift(level: Int, delta: Int): Int {
        val target = level + delta
        return when {
            target < STEP_LEVEL_COARSE -> STEP_LEVEL_COARSE
            target > STEP_LEVEL_PRECISE -> STEP_LEVEL_PRECISE
            else -> target
        }
    }

    /** 两件分度是否同阶；任一非法记 false，不并入同阶。 */
    fun sameLevel(aG: Double, bG: Double): Boolean {
        val a = classify(aG)
        val b = classify(bG)
        return a.isValid && b.isValid && a.level == b.level
    }

    /** 统计可落阶条数；非法分度单独计数，不混入阶分布。 */
    fun validCount(models: List<WeighBeamStepModel>): Int = models.count { it.isValid }

    /** 非法分度条数；与有效条数互补，报表两侧都要列。 */
    fun invalidCount(models: List<WeighBeamStepModel>): Int = models.count { !it.isValid }

    /** 五阶边界对照表：阶号配阶名与区间描述，供配置页与验收单逐项引用。 */
    fun boundaryTable(): List<Triple<Int, String, String>> {
        return STEP_ORDER_COARSE_TO_PRECISE.map { level ->
            Triple(level, WeighBeamStepModel.levelNameOf(level), describeBounds(level))
        }
    }

    /** 是否处在最粗阶；极端阶位判断时用，避免调用方直接比阶号字面量。 */
    fun isCoarsestLevel(level: Int): Boolean = level == STEP_LEVEL_COARSE

    /** 是否处在最密阶；与粗阶判断对称，两端封顶逻辑共用。 */
    fun isFinestLevel(level: Int): Boolean = level == STEP_LEVEL_PRECISE

    /** 有限性判断：NaN 与正负无穷都视为不可用。 */
    private fun isFinite(value: Double): Boolean = !value.isNaN() && !value.isInfinite()
}
