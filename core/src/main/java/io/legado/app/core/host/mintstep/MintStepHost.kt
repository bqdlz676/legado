package io.legado.app.core.host.mintstep

/**
 * 成色判定宿主：纯 JVM 落阶，不依赖平台类型；非法成色转错误码，全程不抛。
 * 等值归属：下界含入本阶（f >= 下界即落本阶），上界不含；写死在 when 的比较方向上。
 */
class MintStepHost(private val spec: MintStepSpec? = null) {

    private var state: MintStepState = MintStepState.Idle
    private var lastResult: MintStepResult? = null

    /** 当前状态只读出口：上层按 State 分流，不摸内部可变字段。 */
    fun state(): MintStepState = state

    /**
     * 动作入口。
     * 为什么校验闸序与落阶收口在本入口：有限性、负值、超一的拦截顺序和五阶归属只随本入口推进，
     * 外部不就地改结果阶位与余量，保证同一成色重复判定阶位一致，Reset 只清最近结果而累计口径由统计层另起。
     */
    fun dispatch(action: MintStepAction): MintStepState {
        return when (action) {
            is MintStepAction.Classify -> classify(action.fineness)
            MintStepAction.Reset -> reset()
        }
    }

    /**
     * 校验闸序：先有限性，再负值，再超一。
     * NaN 必须最先拦，否则后续比较恒假会把非有限值漏成合法杂阶。
     */
    private fun classify(fineness: Double): MintStepState {
        if (!fineness.isFinite()) {
            return fail(MintStepError.E_NON_FINITE, fineness)
        }
        if (fineness < MintStepRules.MIN_FINENESS) {
            return fail(MintStepError.E_NEGATIVE, fineness)
        }
        if (fineness > MintStepRules.MAX_FINENESS) {
            return fail(MintStepError.E_OVER_ONE, fineness)
        }
        val result = resolve(fineness)
        lastResult = result
        state = MintStepState.Ready(result)
        return state
    }

    /** 取本包边界规格：未注入时用默认口径，保证单次判定与批次统计同源。 */
    private fun thresholds(): MintStepSpec = spec ?: MintStepSpec()

    /** 落阶：从高到低比，命中即定；等值落在先命中的高阶，归属不模糊。 */
    private fun resolve(f: Double): MintStepResult {
        val t = thresholds()
        val grade = when {
            f >= t.pureAt -> MintStepGrade.PURE
            f >= t.nineAt -> MintStepGrade.NINE
            f >= t.eightAt -> MintStepGrade.EIGHT
            f >= t.sevenAt -> MintStepGrade.SEVEN
            else -> MintStepGrade.MIXED
        }
        val lower = lowerBound(grade, t)
        val upper = upperBound(grade, t)
        val ordinal = gradeOrdinal(grade)
        val atBoundary = f == lower || f == upper
        return MintStepResult(
            fineness = f,
            grade = grade,
            bandLabel = grade.label,
            lowerBound = lower,
            upperBound = upper,
            marginToUpper = upper - f,
            marginToLower = f - lower,
            ordinal = ordinal,
            isAtBoundary = atBoundary,
            nextUpLabel = neighborLabel(ordinal - 1),
            nextDownLabel = neighborLabel(ordinal + 1),
            error = MintStepError.OK,
        )
    }

    /** 阶序编号：纯为 0 向下递增，便于相邻阶查找与排序展示。 */
    private fun gradeOrdinal(grade: MintStepGrade): Int = when (grade) {
        MintStepGrade.PURE -> 0
        MintStepGrade.NINE -> 1
        MintStepGrade.EIGHT -> 2
        MintStepGrade.SEVEN -> 3
        MintStepGrade.MIXED -> 4
    }

    /** 相邻阶名：越界返回空串，避免出现不存在的阶位标签。 */
    private fun neighborLabel(ordinal: Int): String = when (ordinal) {
        0 -> MintStepGrade.PURE.label
        1 -> MintStepGrade.NINE.label
        2 -> MintStepGrade.EIGHT.label
        3 -> MintStepGrade.SEVEN.label
        4 -> MintStepGrade.MIXED.label
        else -> ""
    }

    /** 纯校验出口：供统计件或上层批量预检，返回错误码；合法返回 null。 */
    fun validate(fineness: Double): MintStepError? {
        if (!fineness.isFinite()) return MintStepError.E_NON_FINITE
        if (fineness < MintStepRules.MIN_FINENESS) return MintStepError.E_NEGATIVE
        if (fineness > MintStepRules.MAX_FINENESS) return MintStepError.E_OVER_ONE
        return null
    }

    /** 批次汇总：遍历结果计数，主导阶取分项最高；并列时按阶序从高到低取先者。 */
    fun summarize(results: List<MintStepResult>): MintStepSummary {
        var pure = 0
        var nine = 0
        var eight = 0
        var seven = 0
        var mixed = 0
        var invalid = 0
        for (r in results) {
            if (r.error != MintStepError.OK) {
                invalid += 1
                continue
            }
            when (r.grade) {
                MintStepGrade.PURE -> pure += 1
                MintStepGrade.NINE -> nine += 1
                MintStepGrade.EIGHT -> eight += 1
                MintStepGrade.SEVEN -> seven += 1
                MintStepGrade.MIXED -> mixed += 1
            }
        }
        val valid = results.size - invalid
        val dominant = dominantOf(pure, nine, eight, seven, mixed)
        val ratio = if (results.isEmpty()) 0.0 else valid.toDouble() / results.size
        return MintStepSummary(
            total = results.size,
            valid = valid,
            invalid = invalid,
            pureCount = pure,
            nineCount = nine,
            eightCount = eight,
            sevenCount = seven,
            mixedCount = mixed,
            dominant = dominant,
            validRatio = ratio,
        )
    }

    /** 主导阶：五项依次比较，先遇最大值者胜，保证并列时结果确定可复现。 */
    private fun dominantOf(pure: Int, nine: Int, eight: Int, seven: Int, mixed: Int): MintStepGrade {
        var best = MintStepGrade.MIXED
        var bestCount = mixed
        if (seven >= bestCount) {
            best = MintStepGrade.SEVEN
            bestCount = seven
        }
        if (eight >= bestCount) {
            best = MintStepGrade.EIGHT
            bestCount = eight
        }
        if (nine >= bestCount) {
            best = MintStepGrade.NINE
            bestCount = nine
        }
        if (pure >= bestCount) {
            best = MintStepGrade.PURE
        }
        return best
    }

    /** 本阶下界：纯阶取 pureAt，依次下推；杂阶兜底 0。 */
    private fun lowerBound(grade: MintStepGrade, t: MintStepSpec): Double = when (grade) {
        MintStepGrade.PURE -> t.pureAt
        MintStepGrade.NINE -> t.nineAt
        MintStepGrade.EIGHT -> t.eightAt
        MintStepGrade.SEVEN -> t.sevenAt
        MintStepGrade.MIXED -> MintStepRules.MIN_FINENESS
    }

    /** 本阶上界：纯阶封顶 1.0，其余取上一阶下界；带宽半开，上界不含。 */
    private fun upperBound(grade: MintStepGrade, t: MintStepSpec): Double = when (grade) {
        MintStepGrade.PURE -> MintStepRules.MAX_FINENESS
        MintStepGrade.NINE -> t.pureAt
        MintStepGrade.EIGHT -> t.nineAt
        MintStepGrade.SEVEN -> t.eightAt
        MintStepGrade.MIXED -> t.sevenAt
    }

    private fun fail(error: MintStepError, fineness: Double): MintStepState {
        lastResult = null
        state = MintStepState.Failed(error, fineness)
        return state
    }

    private fun reset(): MintStepState {
        lastResult = null
        state = MintStepState.Idle
        return state
    }

    /** 最近一次成功落阶供统计件取用；无记录返回 null，由 Stats 兜底。 */
    fun lastResult(): MintStepResult? = lastResult

    /** 最近阶位直读；空态返回杂阶兜底，避免上层拆箱判空。 */
    fun lastGrade(): MintStepGrade = lastResult?.grade ?: MintStepGrade.MIXED
}
