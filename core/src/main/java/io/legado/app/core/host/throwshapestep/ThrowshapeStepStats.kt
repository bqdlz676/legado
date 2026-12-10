package io.legado.app.core.host.throwshapestep

/**
 * 成形分阶批量汇总（throwshapestep）。
 * 统计各工序段坯体条数分布、有效壁厚均值与最大值，便于看整批卡在哪个环节。
 */

/** 批量汇总结果。counts 与 stageOrder 一一对应：揉泥/拉坯/修足/开孔/素烧。 */
data class ThrowshapeStepStats(
    val total: Int,
    val invalid: Int,
    val counts: List<Int>,
    val avgValidThickness: Double,
    val maxValidThickness: Double
)

/** 汇总计算器：纯函数，同批输入重复汇总结果一致。 */
object ThrowshapeStepStatsKeeper {

    /** 汇总落阶出参；非法壁厚计入 invalid，不进壁厚均值。 */
    fun summarize(outcomes: List<ThrowshapeStepOutcome>): ThrowshapeStepStats {
        val total = outcomes.size
        val invalid = outcomes.count { !it.isValid }
        val stages = ThrowshapeStepHost.stageOrder()
        val counts = stages.map { stage ->
            outcomes.count { it.isValid && it.stage == stage }
        }

        val validThickness = outcomes.filter { it.isValid }.map { it.thickness }
        val avg = if (validThickness.isEmpty()) 0.0 else validThickness.average()
        val max = validThickness.maxOrNull() ?: 0.0

        return ThrowshapeStepStats(
            total = total,
            invalid = invalid,
            counts = counts,
            avgValidThickness = avg,
            maxValidThickness = max
        )
    }

    /** 直接对壁厚列表汇总。 */
    fun summarizeThicknesses(thicknesses: List<Double>): ThrowshapeStepStats =
        summarize(ThrowshapeStepHost.classifyAll(thicknesses))

    /** 某工序段条数；越界档位返回 0，不抛异常。 */
    fun countOf(stats: ThrowshapeStepStats, index: Int): Int =
        if (index in stats.counts.indices) stats.counts[index] else 0

    /** 非法壁厚按错误码分组计数，便于看废样集中在哪类原因。 */
    fun invalidReasonBreakdown(outcomes: List<ThrowshapeStepOutcome>): Map<StepErr, Int> =
        outcomes.filter { !it.isValid }.groupingBy { it.err }.eachCount()

    /** 非法样中某错误码条数；未出现返回 0。 */
    fun countInvalidReason(outcomes: List<ThrowshapeStepOutcome>, reason: StepErr): Int =
        invalidReasonBreakdown(outcomes)[reason] ?: 0

    /** 有效样最厚壁厚；空集返回 0。 */
    fun thickestValid(outcomes: List<ThrowshapeStepOutcome>): Double =
        outcomes.filter { it.isValid }.map { it.thickness }.maxOrNull() ?: 0.0

    /** 有效样最薄壁厚；空集返回 0。 */
    fun thinnestValid(outcomes: List<ThrowshapeStepOutcome>): Double =
        outcomes.filter { it.isValid }.map { it.thickness }.minOrNull() ?: 0.0

    /**
     * 逐对比较相邻壁厚，统计变薄（前进）的对数。
     * 序列第 i 与 i+1 比较；非有限壁厚跳过，不计入前进也不计回退。
     */
    fun progressedPairs(thicknesses: List<Double>): Int {
        if (thicknesses.size < 2) return 0
        var count = 0
        for (i in 0 until thicknesses.size - 1) {
            if (ThrowshapeStepHost.trend(thicknesses[i], thicknesses[i + 1]) == StepTrend.PROGRESSED) {
                count += 1
            }
        }
        return count
    }

    /** 各工序段说明拼成一行，供汇总报告展示。 */
    fun stageNotesJoined(): String =
        ThrowshapeStepHost.stageOrder().joinToString("；") { ThrowshapeStepHost.stageNote(it) }

    /** 有效壁厚分布跨度：最厚减最薄；空集返回 0。 */
    fun thicknessSpread(outcomes: List<ThrowshapeStepOutcome>): Double =
        thickestValid(outcomes) - thinnestValid(outcomes)

    /** 某工序段占有效样的比例；无有效样返回 0。 */
    fun stagePercent(stats: ThrowshapeStepStats, index: Int): Double {
        val valid = stats.counts.sum()
        if (valid == 0) return 0.0
        return countOf(stats, index).toDouble() / valid
    }

    /** 条数最多的工序段；全空返回 null。 */
    fun dominantStage(stats: ThrowshapeStepStats): StepStage? {
        if (stats.counts.all { it == 0 }) return null
        val maxIndex = stats.counts.indices.maxByOrNull { stats.counts[it] } ?: return null
        return ThrowshapeStepHost.stageOrder()[maxIndex]
    }

    /** 全部有效样的工序段列表，按原批次顺序保留。 */
    fun validStageList(outcomes: List<ThrowshapeStepOutcome>): List<StepStage> =
        outcomes.filter { it.isValid }.mapNotNull { it.stage }

    /** 非法样总数；与统计对象的 invalid 字段一致，便于单点取用。 */
    fun invalidTotal(stats: ThrowshapeStepStats): Int = stats.invalid

    /** 有效样壁厚均值与极值打包，供工艺摸底一次取全。 */
    fun thicknessSummary(outcomes: List<ThrowshapeStepOutcome>): Triple<Double, Double, Double> =
        Triple(
            outcomes.filter { it.isValid }.map { it.thickness }.average(),
            thickestValid(outcomes),
            thinnestValid(outcomes)
        )

    /** 落阶结果是否集中在后段（开孔、素烧合计过半）。 */
    fun mostlyLateStage(stats: ThrowshapeStepStats): Boolean {
        val valid = stats.counts.sum()
        if (valid == 0) return false
        val late = stats.counts.getOrElse(3) { 0 } + stats.counts.getOrElse(4) { 0 }
        return late.toDouble() / valid > 0.5
    }

    /** 非法原因标签拼成一行，便于看废样构成。 */
    fun invalidReasonsJoined(outcomes: List<ThrowshapeStepOutcome>): String =
        outcomes.filter { !it.isValid }
            .map { ThrowshapeStepHost.reasonLabel(it.err) }
            .distinct()
            .joinToString("、")

    /** 有效样条数；与 counts 之和一致。 */
    fun validTotal(stats: ThrowshapeStepStats): Int = stats.counts.sum()

    /** 指定工序段条数；按枚举名取，越界返回 0。 */
    fun countStage(stats: ThrowshapeStepStats, stage: StepStage): Int {
        val index = ThrowshapeStepHost.stageIndex(stage)
        return countOf(stats, index)
    }

    /** 壁厚跨度文字展示。 */
    fun spreadText(outcomes: List<ThrowshapeStepOutcome>): String =
        "厚度跨度 ${thicknessSpread(outcomes)} mm"

    /** 整批落阶是否齐整：无非法样且五档分布不全空。 */
    fun isBatchClean(stats: ThrowshapeStepStats): Boolean =
        stats.invalid == 0 && stats.counts.any { it > 0 }

    /** 各档条数拼成一行，供进度表展示。 */
    fun countsText(stats: ThrowshapeStepStats): String =
        stats.counts.zip(stageOrderLabels()).joinToString("；") { (count, label) -> "$label:$count" }

    /** 工序标签顺序表，与 counts 对齐。 */
    private fun stageOrderLabels(): List<String> =
        ThrowshapeStepHost.stageOrder().map { it.label }

    /** 有效壁厚是否都在工艺限内；空集视为通过。 */
    fun validThicknessesInRange(outcomes: List<ThrowshapeStepOutcome>): Boolean =
        outcomes.filter { it.isValid }.all { ThrowshapeStepHost.withinLimits(it.thickness) }

    /** 落阶批次规模：有效加非法总数。 */
    fun batchSize(stats: ThrowshapeStepStats): Int = stats.total

    /** 是否只有单一工序段落定；多档或空集返回 false。 */
    fun singleStageOnly(stats: ThrowshapeStepStats): Boolean =
        stats.counts.count { it > 0 } == 1

    /** 非法样里是否含非有限壁厚。 */
    fun hasInfiniteInvalid(outcomes: List<ThrowshapeStepOutcome>): Boolean =
        outcomes.any { !it.isValid && it.err == StepErr.INFINITE }

    /** 覆盖工序段是否达三段及以上；分布广说明批次跨环节。 */
    fun broadCoverage(stats: ThrowshapeStepStats): Boolean =
        stats.counts.count { it > 0 } >= 3

    /** 非法样原因种类数；全有效返回 0。 */
    fun invalidReasonKinds(outcomes: List<ThrowshapeStepOutcome>): Int =
        invalidReasonBreakdown(outcomes).size
}
