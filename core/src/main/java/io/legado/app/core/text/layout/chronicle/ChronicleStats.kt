package io.legado.app.core.text.layout.chronicle

/**
 * 节气求解层只读统计快照。
 *
 * 为什么只读：统计服务于版式复盘（求解命中率、兜底占比、收敛质量），不回写求解结论；
 * 快照一旦产出不可变，避免复盘途中计数被后续流程改动。
 *
 * @property solveCount 求解次数。
 * @property invalidCount 黄经 / 候位越界判 invalid 次数。
 * @property assumedCount 区间外兜底（年份越界、非法黄经归 0）次数。
 * @property clampedCount 日序钳界次数。
 * @property normalizedCount 黄经回卷归一次数。
 * @property notConvergedCount 迭代超限未收敛次数。
 * @property yearCrossCount 结果落到年界外侧次数。
 * @property unnamedCount 候名缺失走占位次数。
 * @property avgIterations 平均迭代步数；无求解记 0。
 * @property maxResidual 最大黄经残差绝对值，单位度；无求解记 0。
 * @property coveredTermCount 覆盖到的不同节气数。
 */
data class ChronicleStats(
    val solveCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val normalizedCount: Int,
    val notConvergedCount: Int,
    val yearCrossCount: Int,
    val unnamedCount: Int,
    val avgIterations: Double,
    val maxResidual: Double,
    val coveredTermCount: Int,
) {

    companion object {

        /** 空统计：全零，避免 0 被误读成「求过一次」。 */
        val Empty: ChronicleStats = ChronicleStats(
            solveCount = 0,
            invalidCount = 0,
            assumedCount = 0,
            clampedCount = 0,
            normalizedCount = 0,
            notConvergedCount = 0,
            yearCrossCount = 0,
            unnamedCount = 0,
            avgIterations = 0.0,
            maxResidual = 0.0,
            coveredTermCount = 0,
        )
    }
}

/**
 * 统计累加器：求解与各类标记逐条入账，最后一次性出只读快照。
 *
 * 为什么单列累加器而不是在结果上拼字段：Solar / Term / Hou 的标记散在多个查询入口，
 * 集中入账才能保证快照口径一致，且不改各结果对象的形态。
 */
class ChronicleCollector {

    private var solves = 0
    private var invalid = 0
    private var assumed = 0
    private var clamped = 0
    private var normalized = 0
    private var notConverged = 0
    private var yearCross = 0
    private var unnamed = 0
    private var iterationsTotal = 0
    private var residualMax = 0.0
    private val covered = mutableSetOf<Int>()

    /** 入账一次定气求解：收敛质量、覆盖节气与结果自带标记一并统计。 */
    fun recordSolve(result: JieqiResult) {
        solves += 1
        iterationsTotal += result.iterations
        if (result.residual > residualMax) residualMax = result.residual
        covered += result.term.index
        if (result.notConverged) notConverged += 1
        if (result.yearCross) yearCross += 1
        if (result.assumed) assumed += 1
    }

    fun markInvalid() { invalid += 1 }

    fun markAssumed() { assumed += 1 }

    fun markClamped() { clamped += 1 }

    fun markNormalized() { normalized += 1 }

    fun markUnnamed() { unnamed += 1 }

    /** 出只读快照；无求解时平均迭代与最大残差记 0。 */
    fun snapshot(): ChronicleStats = ChronicleStats(
        solveCount = solves,
        invalidCount = invalid,
        assumedCount = assumed,
        clampedCount = clamped,
        normalizedCount = normalized,
        notConvergedCount = notConverged,
        yearCrossCount = yearCross,
        unnamedCount = unnamed,
        avgIterations = if (solves == 0) 0.0 else iterationsTotal.toDouble() / solves,
        maxResidual = residualMax,
        coveredTermCount = covered.size,
    )
}
