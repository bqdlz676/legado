package io.legado.app.core.text.layout.autofit

/**
 * 字号自适应统计只读快照（不可变）。
 *
 * 〔记账口径〕十二类标记分别归桶，与预算 / 阶梯 / 试落 / 区段裁决一一对应；
 * 平均降档数按全部进入试落的行求均值，未降行记 0 步不删分母；降幅均值只取落定档；
 * 最小命中字号只在有落定档时记录，无落定档为 null，不补 0 掩盖空链路。
 */
data class AutoFitStatsSnapshot(
    val invalidCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val mergedCount: Int,
    val droppedCount: Int,
    val emptyCount: Int,
    val acceptedCount: Int,
    val exhaustedCount: Int,
    val noNeedCount: Int,
    val tooShortCount: Int,
    val wholeLineCount: Int,
    val cleanCount: Int,
    val averageStepDown: Double,
    val maxStepDown: Int,
    val averageDrop: Double,
    val minHitSize: Double?,
)

/**
 * 统计累加器：排版循环边裁决边记，[snapshot] 出不可变快照。
 *
 * 〔为什么累加与裁决分离〕四个裁决面各有入口，分散自报会让口径漂移；
 * 单一累加点按档位归桶，对外只暴露快照，调试回执不得就地改计数。
 */
class AutoFitStats {

    private var invalid = 0
    private var assumed = 0
    private var clamped = 0
    private var merged = 0
    private var dropped = 0
    private var empty = 0
    private var accepted = 0
    private var exhausted = 0
    private var noNeed = 0
    private var tooShort = 0
    private var wholeLine = 0
    private var clean = 0

    private var stepDownSum = 0
    private var fitRecorded = 0
    private var maxStepDown = 0
    private var dropSum = 0.0
    private var minHitSize: Double? = null

    /** 记一笔预算生效标记。 */
    fun recordBudget(status: BudgetStatus) {
        when (status) {
            BudgetStatus.ASSUMED -> assumed += 1
            BudgetStatus.CLAMPED -> clamped += 1
            BudgetStatus.VALID -> Unit
        }
    }

    /** 记一笔阶梯装配回执：合并标记、剔除档数、空阶梯。 */
    fun recordLadder(result: LadderResult) {
        if (result.merged) merged += 1
        dropped += result.droppedCount
        if (result.empty) empty += 1
    }

    /** 记一笔试落裁决：分桶并累计降档数、降幅与命中字号。 */
    fun recordFit(verdict: FitVerdict) {
        when (verdict) {
            is FitVerdict.Invalid -> invalid += 1
            is FitVerdict.NoNeed -> {
                noNeed += 1
                fitRecorded += 1
            }
            is FitVerdict.Accepted -> {
                accepted += 1
                fitRecorded += 1
                stepDownSum += verdict.stepDown
                maxStepDown = maxStepDown.coerceAtLeast(verdict.stepDown)
                dropSum += 1.0 - verdict.scale
                minHitSize = minHitSize?.coerceAtMost(verdict.size) ?: verdict.size
            }
            is FitVerdict.Exhausted -> {
                exhausted += 1
                fitRecorded += 1
            }
        }
    }

    /** 记一笔区段裁决。 */
    fun recordRuns(verdict: RunsVerdict) {
        when (verdict) {
            is RunsVerdict.Clean -> clean += 1
            is RunsVerdict.TooShort -> tooShort += 1
            is RunsVerdict.WholeLine -> wholeLine += 1
            is RunsVerdict.Eligible -> Unit
        }
    }

    /** 出只读快照；均值口径见类注释，无记录记 0.0，最小命中字号为 null。 */
    fun snapshot(): AutoFitStatsSnapshot =
        AutoFitStatsSnapshot(
            invalidCount = invalid,
            assumedCount = assumed,
            clampedCount = clamped,
            mergedCount = merged,
            droppedCount = dropped,
            emptyCount = empty,
            acceptedCount = accepted,
            exhaustedCount = exhausted,
            noNeedCount = noNeed,
            tooShortCount = tooShort,
            wholeLineCount = wholeLine,
            cleanCount = clean,
            averageStepDown = if (fitRecorded == 0) 0.0 else stepDownSum.toDouble() / fitRecorded,
            maxStepDown = maxStepDown,
            averageDrop = if (accepted == 0) 0.0 else dropSum / accepted,
            minHitSize = minHitSize,
        )

    companion object {
        /** 空统计：全部标记归零，均值 0.0，最小命中字号为 null。 */
        val Empty: AutoFitStatsSnapshot =
            AutoFitStatsSnapshot(
                invalidCount = 0,
                assumedCount = 0,
                clampedCount = 0,
                mergedCount = 0,
                droppedCount = 0,
                emptyCount = 0,
                acceptedCount = 0,
                exhaustedCount = 0,
                noNeedCount = 0,
                tooShortCount = 0,
                wholeLineCount = 0,
                cleanCount = 0,
                averageStepDown = 0.0,
                maxStepDown = 0,
                averageDrop = 0.0,
                minHitSize = null,
            )
    }
}
