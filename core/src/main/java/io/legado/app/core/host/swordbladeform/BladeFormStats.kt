package io.legado.app.core.host.swordbladeform

/**
 * 形制结果汇总统计。
 * 为什么单独成包：宿主只负责单件计算，统计负责一批形制的横向对照，
 * 分层后排产、复核两条链路各取所需，避免宿主代码被聚合逻辑撑大。
 */
data class FormStats(
    val totalCount: Int,
    val successCount: Int,
    val errorCount: Int,
    val totalAreaSqMm: Double,
    val averageHits: Double,
    val totalGrindHours: Double,
    val maxAreaResult: BladeFormResult?
)

/** 汇总器：对一批形制结果做计数、求和、取均值、找最大面积件。 */
class BladeFormStats {

    /** 空批兜底：所有计数为零、求和为零，最大件为空；调用方判断 totalCount 即可。 */
    fun summarize(results: List<BladeFormResult>): FormStats {
        if (results.isEmpty()) {
            return FormStats(
                totalCount = 0,
                successCount = 0,
                errorCount = 0,
                totalAreaSqMm = 0.0,
                averageHits = 0.0,
                totalGrindHours = 0.0,
                maxAreaResult = null
            )
        }

        // 只对成功件累加几何量；错误件的面积/锤击/工时都是零值，混进均值会拉低参照系。
        val success = results.filter { it.errorCode == FormErrorCode.OK }
        val errors = results.size - success.size

        val totalArea = success.sumOf { it.faceAreaSqMm }
        val totalHits = success.sumOf { it.forgingHits.toDouble() }
        val totalHours = success.sumOf { it.grindHours }
        val avgHits = if (success.isEmpty()) 0.0 else totalHits / success.size

        val maxArea = success.maxByOrNull { it.faceAreaSqMm }

        return FormStats(
            totalCount = results.size,
            successCount = success.size,
            errorCount = errors,
            totalAreaSqMm = totalArea,
            averageHits = avgHits,
            totalGrindHours = totalHours,
            maxAreaResult = maxArea
        )
    }

    /** 错误码分布：按错误类型计数，便于在排产表上定位是哪一类尺寸录错。 */
    fun errorBreakdown(results: List<BladeFormResult>): Map<FormErrorCode, Int> {
        val counts = mutableMapOf<FormErrorCode, Int>()
        results.filter { it.errorCode != FormErrorCode.OK }
            .forEach { counts[it.errorCode] = (counts[it.errorCode] ?: 0) + 1 }
        return counts.toMap()
    }

    /** 成材率：成功件占比；空批记 0，避免除零。 */
    fun yieldRate(results: List<BladeFormResult>): Double {
        if (results.isEmpty()) return 0.0
        val success = results.count { it.errorCode == FormErrorCode.OK }
        return success.toDouble() / results.size
    }

    /** 平均研磨工时：只按成功件平均；空批返回零。 */
    fun averageGrindHours(results: List<BladeFormResult>): Double {
        val success = results.filter { it.errorCode == FormErrorCode.OK }
        if (success.isEmpty()) return 0.0
        return success.sumOf { it.grindHours } / success.size
    }

    /** 锤击总量：整批锻打次数合计，含错误件的零值，仅作台账口径。 */
    fun totalForgingHits(results: List<BladeFormResult>): Long =
        results.sumOf { it.forgingHits }

    /** 单件最少锤击：成功件中取最小；空批回零。 */
    fun minHits(results: List<BladeFormResult>): Long {
        val success = results.filter { it.errorCode == FormErrorCode.OK }
        return success.minOfOrNull { it.forgingHits } ?: 0L
    }

    /** 单件最多锤击：成功件中取最大；空批回零。 */
    fun maxHits(results: List<BladeFormResult>): Long {
        val success = results.filter { it.errorCode == FormErrorCode.OK }
        return success.maxOfOrNull { it.forgingHits } ?: 0L
    }

    /** 锤击中位数：偶数件取中间两锤均值，便于观察批次锻打强度是否居中。 */
    fun medianHits(results: List<BladeFormResult>): Double {
        val success = results.filter { it.errorCode == FormErrorCode.OK }
        if (success.isEmpty()) return 0.0
        val sorted = success.map { it.forgingHits }.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) {
            sorted[mid].toDouble()
        } else {
            (sorted[mid - 1] + sorted[mid]) / 2.0
        }
    }

    /** 最小刃面面积：成功件取最小；空批回零。 */
    fun minArea(results: List<BladeFormResult>): Double {
        val success = results.filter { it.errorCode == FormErrorCode.OK }
        return success.minOfOrNull { it.faceAreaSqMm } ?: 0.0
    }

    /** 最大刃面面积：成功件取最大；空批回零。 */
    fun maxArea(results: List<BladeFormResult>): Double {
        val success = results.filter { it.errorCode == FormErrorCode.OK }
        return success.maxOfOrNull { it.faceAreaSqMm } ?: 0.0
    }

    /** 形制等级分布：按面积归入轻量/常规/厚重三档；错误件不计入。 */
    fun gradeDistribution(
        results: List<BladeFormResult>,
        host: BladeFormHost
    ): Map<FormGrade, Int> {
        val counts = mutableMapOf<FormGrade, Int>()
        enumValues<FormGrade>().forEach { counts[it] = 0 }
        results.filter { it.errorCode == FormErrorCode.OK }.forEach {
            val grade = host.gradeFor(it.faceAreaSqMm)
            counts[grade] = (counts[grade] ?: 0) + 1
        }
        return counts.toMap()
    }

    /** 研磨工时极差：最大工时减最小工时；空批或单件回零。 */
    fun grindHoursSpread(results: List<BladeFormResult>): Double {
        val success = results.filter { it.errorCode == FormErrorCode.OK }
        if (success.size < 2) return 0.0
        return success.maxOf { it.grindHours } - success.minOf { it.grindHours }
    }

    /** 批量问题数：错误件总数，供排产表标注待复核件。 */
    fun issueCount(results: List<BladeFormResult>): Int =
        results.count { it.errorCode != FormErrorCode.OK }
}
