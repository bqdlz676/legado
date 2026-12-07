package io.legado.app.core.host.torrentstep

import kotlin.math.isFinite
import kotlin.math.isNaN

/**
 * 水位五级分级 Host。
 *
 * 职责：把一段水位序列逐样本落到枯/低/常/高/汛五级，给出各级计数、
 * 等级跃迁次数与极值等级。纯函数，相同入参必得相同报告；非法配置走错误码，
 * 不抛异常，也不返回 null。
 */
object StepHost {

    /**
     * 单样本定级。
     *
     * 等值归属写死：判定链从低到高依次用严格小于，等于某道边界时不命中前面的
     * 分支，自然归入上一级。例如 level == dryCeiling 判 LOW，而不是 DRY。
     * 该口径被测试逐边界钉死，调整归属策略必须同步改测试。
     */
    fun classify(level: Double, boundaries: StepBoundaries): WaterLevelGrade {
        return when {
            level < boundaries.dryCeiling -> WaterLevelGrade.DRY
            level < boundaries.lowCeiling -> WaterLevelGrade.LOW
            level < boundaries.normalCeiling -> WaterLevelGrade.NORMAL
            level < boundaries.highCeiling -> WaterLevelGrade.HIGH
            else -> WaterLevelGrade.FLOOD
        }
    }

    /** 主入口：对整段水位序列分级，边界缺省用 DEFAULT */
    fun run(levels: List<Double>, boundaries: StepBoundaries = StepBoundaries.DEFAULT): StepReport {
        if (!boundaries.isValid()) {
            return StepReport(
                errorCode = StepReport.ERR_BAD_BOUNDARIES,
                errorMessage = "分级边界必须严格递增且全部有限：${boundaries.diagnose()}",
                totalCount = levels.size,
                validCount = 0,
                invalidCount = levels.size,
                samples = emptyList(),
                counts = emptyCounts(),
                invalidIndices = levels.indices.toList(),
                invalidEntries = levels.indices.map { InvalidStepEntry(it, InvalidReason.NON_FINITE_LEVEL) },
                transitions = emptyList(),
                runs = emptyList(),
                transitionCount = 0,
                dominant = WaterLevelGrade.NORMAL,
                dominantPresent = false,
                minGrade = WaterLevelGrade.NORMAL,
                maxGrade = WaterLevelGrade.NORMAL
            )
        }

        val samples = ArrayList<StepSample>()
        val counts = emptyCounts().toMutableMap()
        val invalidIndices = ArrayList<Int>()
        val invalidEntries = ArrayList<InvalidStepEntry>()
        val transitions = ArrayList<StepTransition>()
        val runs = ArrayList<StepRun>()
        var transitionCount = 0
        var prevGrade: WaterLevelGrade? = null
        var runStart = -1
        var runGrade: WaterLevelGrade? = null
        var lastValidIndex = -1
        var validCount = 0
        var minGrade = WaterLevelGrade.FLOOD
        var maxGrade = WaterLevelGrade.DRY

        levels.forEachIndexed { index, level ->
            val valid = level.isFinite() && !level.isNaN()
            if (!valid) {
                // 缺测样本占位为 NORMAL 但不计入任何一级；同时打断等级相邻关系，
                // 避免缺测两侧的有效样本被误算成一次跃迁。当前同级段在此闭合。
                invalidIndices.add(index)
                invalidEntries.add(InvalidStepEntry(index, InvalidReason.NON_FINITE_LEVEL))
                samples.add(StepSample(index, level, WaterLevelGrade.NORMAL, false))
                closeRun(runs, runGrade, runStart, lastValidIndex)
                runGrade = null
                prevGrade = null
                return@forEachIndexed
            }

            val grade = classify(level, boundaries)
            counts[grade] = (counts[grade] ?: 0) + 1
            validCount += 1
            lastValidIndex = index

            if (prevGrade != null && prevGrade != grade) {
                transitions.add(StepTransition(index, prevGrade!!, grade))
                transitionCount += 1
                closeRun(runs, runGrade, runStart, lastValidIndex - 1)
                runStart = index
            } else if (runGrade == null) {
                runStart = index
            }
            runGrade = grade
            prevGrade = grade

            if (grade.ordinal < minGrade.ordinal) {
                minGrade = grade
            }
            if (grade.ordinal > maxGrade.ordinal) {
                maxGrade = grade
            }
            samples.add(StepSample(index, level, grade, true))
        }
        closeRun(runs, runGrade, runStart, lastValidIndex)

        val dominant = counts.maxByOrNull { it.value }?.key ?: WaterLevelGrade.NORMAL
        val dominantPresent = validCount > 0

        return StepReport(
            errorCode = StepReport.OK,
            errorMessage = "分级完成",
            totalCount = levels.size,
            validCount = validCount,
            invalidCount = invalidIndices.size,
            samples = samples,
            counts = counts,
            invalidIndices = invalidIndices,
            invalidEntries = invalidEntries,
            transitions = transitions,
            runs = runs,
            transitionCount = transitionCount,
            dominant = dominant,
            dominantPresent = dominantPresent,
            minGrade = if (dominantPresent) minGrade else WaterLevelGrade.NORMAL,
            maxGrade = if (dominantPresent) maxGrade else WaterLevelGrade.NORMAL
        )
    }

    /** 闭合一段同级连续区间；grade 为空说明当前没有未闭合段，直接跳过 */
    private fun closeRun(
        runs: ArrayList<StepRun>,
        grade: WaterLevelGrade?,
        start: Int,
        end: Int
    ) {
        if (grade == null || start < 0 || end < start) {
            return
        }
        runs.add(StepRun(grade, start, end, end - start + 1))
    }

    /** 五级计数表恒有键，缺省全零，方便下游直接取值不用判空 */
    private fun emptyCounts(): Map<WaterLevelGrade, Int> {
        return WaterLevelGrade.values().associateWith { 0 }
    }
}
