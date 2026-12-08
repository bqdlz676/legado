package io.legado.app.core.host.glossstep


/**
 * 锈蚀判级 Host。
 * 职责：把归一化锈蚀分数（0..1）切到新/微/斑/重/蚀五阶。
 * 等值归属写死：分界值归属下一阶（下界含、上界不含），蚀阶上界含 1.0；
 * 非法分数挂错误码返回确定对象，不抛异常。
 */
class RustStepHost {

    /** 单样判级入口：先合法性分流，合法再走阶梯比较。
     * 为什么先拦非法再比较：NaN/越界值参与大小比较会静默落空，必须显式挂错误码，避免误落末阶。 */
    fun classify(degree: Double): RustStepModel {
        // NaN 最先兜底：NaN 与任何边界比较都为 false，不拦截会漏进蚀阶造成误判。
        if (degree.isNaN()) {
            return RustStepFactory.invalid(degree, StepCode.NAN_INPUT)
        }
        if (degree < RustStepBounds.MIN_DEGREE) {
            return RustStepFactory.invalid(degree, StepCode.NEGATIVE)
        }
        if (degree > RustStepBounds.MAX_DEGREE) {
            return RustStepFactory.invalid(degree, StepCode.OVERFLOW)
        }
        return classifyKnown(degree)
    }

    /** 批量判级：逐件走同一分流，返回与入参等长的结果表，非法件同样落表。 */
    fun classifyAll(degrees: List<Double>): List<RustStepModel> {
        if (degrees.isEmpty()) return emptyList()
        return degrees.map { classify(it) }
    }

    /**
     * 合法域内阶梯落阶。
     * 为什么用递增 cascade 而不是二分：五级边界固定且少，顺序比较即可读清等值归属；
     * 第一个命中的区间即所属阶，等于边界值时不满足“小于”，自然落到下一阶。
     */
    private fun classifyKnown(degree: Double): RustStepModel {
        val level = when {
            degree < RustStepBounds.B_NEW -> StepLevel.NEW
            degree < RustStepBounds.B_MILD -> StepLevel.MILD
            degree < RustStepBounds.B_SPOTTED -> StepLevel.SPOTTED
            degree < RustStepBounds.B_HEAVY -> StepLevel.HEAVY
            else -> StepLevel.ERODED
        }
        val interval = RustStepBounds.intervalOf(level)
        return RustStepModel(
            degree = degree,
            level = level,
            levelIndex = level.index,
            label = level.label,
            lowerBound = interval.first,
            upperBound = interval.second,
            boundaryNote = RustStepBounds.noteOf(level),
            code = StepCode.OK
        )
    }

    /** 两样本轻重比较：等级索引大者更重；非法样一律视为不比合法样重。 */
    fun compare(left: RustStepModel, right: RustStepModel): Int {
        if (!left.isValid || !right.isValid) return 0
        return left.levelIndex.compareTo(right.levelIndex)
    }

    /** 阶名反查：给标签返回等级，找不到给 UNKNOWN，供上层按名称回选。 */
    fun levelOfLabel(label: String): StepLevel {
        return StepLevel.values().firstOrNull { it.label == label } ?: StepLevel.UNKNOWN
    }

    /** 严重度权重回查：非法等级给 0，不参与批次严重度均值。 */
    fun severityOf(level: StepLevel): Double = level.severity

    /** 复核某分数是否确属给定阶：用区间上下界反查，供验收层回源等值归属。 */
    fun withinBound(degree: Double, level: StepLevel): Boolean {
        if (!level.isKnown() || degree.isNaN()) return false
        val interval = RustStepBounds.intervalOf(level)
        return degree >= interval.first && degree < interval.second ||
            (level == StepLevel.ERODED && degree <= interval.second)
    }

    /** 批次平均等级索引：合法样索引求均值，非法样不计入，空批次给 -1 兜底。 */
    fun averageLevelIndex(models: List<RustStepModel>): Double {
        val valid = models.filter { it.isValid }
        if (valid.isEmpty()) return StepLevel.UNKNOWN.index.toDouble()
        return valid.map { it.levelIndex }.average()
    }

    /** 批次平均严重度：按等级严重度权重求均值，比等级索引更贴近锈蚀程度。 */
    fun averageSeverity(models: List<RustStepModel>): Double {
        val valid = models.filter { it.isValid }
        if (valid.isEmpty()) return 0.0
        return valid.map { it.level.severity }.average()
    }
}
