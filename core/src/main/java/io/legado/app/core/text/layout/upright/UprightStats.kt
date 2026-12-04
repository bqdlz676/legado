package io.legado.app.core.text.layout.upright

/**
 * 竖排西文 / 数字直躺与占格统计：只汇总量级，不回写排版结果。
 *
 * 〔口径〕快照只读、与内部计数脱钩；平均占列按已核算片段取均，未核算片段不进分母。
 */
class UprightStats {

    private var totalRuns: Int = 0
    private var han: Int = 0
    private var latin: Int = 0
    private var digit: Int = 0
    private var punct: Int = 0

    private var invalid: Int = 0
    private var assumed: Int = 0
    private var overCap: Int = 0
    private var autoChosen: Int = 0
    private var oneColumn: Int = 0
    private var overColumn: Int = 0

    private var rotatedCount: Int = 0
    private var colsSum: Int = 0
    private var colsMax: Int = 0
    private var fitCount: Int = 0

    /** 喂入一个分类片段：计总数、类别分布与无效 / 兜底标记。 */
    fun recordRun(run: Run) {
        totalRuns += 1
        when (run.kind) {
            RunKind.HAN -> han += 1
            RunKind.LATIN -> latin += 1
            RunKind.DIGIT -> digit += 1
            RunKind.PUNCT -> punct += 1
        }
        if (run.invalid) invalid += 1
        if (run.assumed) assumed += 1
    }

    /** 记一次片段数超上限（整串只记一次）。 */
    fun recordOverCap() {
        overCap += 1
    }

    /** 喂入一个旋转裁决：计横躺数、自动取舍数与裁决拒绝数。 */
    fun recordRotate(rotated: RotatedRun) {
        if (rotated.rotated) rotatedCount += 1
        if (rotated.autoChosen) autoChosen += 1
        if (rotated.invalid) invalid += 1
    }

    /** 喂入一个占格结果：记单列 / 越界次数与占列极值、累计和。 */
    fun recordFit(fit: FitResult) {
        if (fit.oneColumn) oneColumn += 1
        if (fit.overColumn) overColumn += 1
        colsSum += fit.cols
        fitCount += 1
        if (fit.cols > colsMax) colsMax = fit.cols
    }

    /** 取当前计数快照；返回值与内部计数脱钩，后续累加不回改快照。 */
    fun snapshot(): Snapshot = Snapshot(
        totalRuns = totalRuns,
        hanRuns = han,
        latinRuns = latin,
        digitRuns = digit,
        punctRuns = punct,
        invalid = invalid,
        assumed = assumed,
        overCap = overCap,
        autoChosen = autoChosen,
        oneColumn = oneColumn,
        overColumn = overColumn,
        rotatedCount = rotatedCount,
        avgCols = if (fitCount == 0) 0.0 else colsSum.toDouble() / fitCount,
        maxCols = colsMax,
    )

    /** 只读统计快照。 */
    data class Snapshot(
        val totalRuns: Int,
        val hanRuns: Int,
        val latinRuns: Int,
        val digitRuns: Int,
        val punctRuns: Int,
        val invalid: Int,
        val assumed: Int,
        val overCap: Int,
        val autoChosen: Int,
        val oneColumn: Int,
        val overColumn: Int,
        val rotatedCount: Int,
        val avgCols: Double,
        val maxCols: Int,
    )
}
