package io.legado.app.core.host.bracingpoststep

/**
 * 分阶分布汇总：统计一批落阶结果在五阶的次数、抵界条数、工时合计与厚度极值。
 * 适用条件：只累加已产出的 [BracingpostStepResult]；空批返回全零快照，占比在总数为零时记零，避免除零。
 */
data class BracingpostStepStatsSnapshot(
    val totalCount: Int,
    val validCount: Int,
    val invalidCount: Int,
    val boundaryCount: Int,
    val selectCount: Int,
    val hollowCount: Int,
    val joinCount: Int,
    val lacquerCount: Int,
    val stringCount: Int,
    val totalManHours: Double,
    val minThickness: Double,
    val maxThickness: Double,
    val averageThickness: Double,
    val boundaryRatio: Double,
    val invalidRatio: Double,
    val dominantStepCode: String,
    val note: String
)

/** 累加器：按阶序编号计数，另记抵界与无效条数；字典 key 为阶码，便于持久化。 */
class BracingpostStepStats {

    private var total: Int = 0
    private var valid: Int = 0
    private var invalid: Int = 0
    private var boundary: Int = 0
    private val byOrder = HashMap<Int, Int>()
    private var hours: Double = 0.0
    private var minThick: Double = 0.0
    private var maxThick: Double = 0.0
    private var thickSum: Double = 0.0

    /** 喂入一条落阶结果：有效条目按阶计数并累加工时与厚度；无效只入总数。 */
    fun add(result: BracingpostStepResult) {
        total += 1
        if (!result.isOk) {
            invalid += 1
            return
        }
        valid += 1
        byOrder[result.step.order] = (byOrder[result.step.order] ?: 0) + 1
        hours += result.step.manHours
        thickSum += result.thicknessMm
        if (valid == 1) {
            minThick = result.thicknessMm
            maxThick = result.thicknessMm
        } else {
            if (result.thicknessMm < minThick) minThick = result.thicknessMm
            if (result.thicknessMm > maxThick) maxThick = result.thicknessMm
        }
        if (result.isBoundary) {
            boundary += 1
        }
    }

    /** 取快照：抵界率 = 抵界条数 / 有效条数；无效率 = 无效条数 / 总数；空批各比记零。 */
    fun snapshot(): BracingpostStepStatsSnapshot {
        val boundaryRatio = if (valid == 0) 0.0 else boundary.toDouble() / valid
        val invalidRatio = if (total == 0) 0.0 else invalid.toDouble() / total
        val average = if (valid == 0) 0.0 else thickSum / valid
        val dominant = dominantStep()
        val note = when {
            total == 0 -> "无落阶条目"
            invalid == 0 -> "全部条目落阶有效"
            else -> "含 ${invalid} 条无效条目"
        }
        return BracingpostStepStatsSnapshot(
            totalCount = total,
            validCount = valid,
            invalidCount = invalid,
            boundaryCount = boundary,
            selectCount = countOf(BracingStep.SELECT_MATERIAL),
            hollowCount = countOf(BracingStep.HOLLOW),
            joinCount = countOf(BracingStep.JOIN),
            lacquerCount = countOf(BracingStep.LACQUER),
            stringCount = countOf(BracingStep.STRING),
            totalManHours = hours,
            minThickness = minThick,
            maxThickness = maxThick,
            averageThickness = average,
            boundaryRatio = boundaryRatio,
            invalidRatio = invalidRatio,
            dominantStepCode = dominant.code,
            note = note
        )
    }

    /** 清空累加状态；复用实例前调用，保证幂等计数不串批。 */
    fun reset() {
        total = 0
        valid = 0
        invalid = 0
        boundary = 0
        byOrder.clear()
        hours = 0.0
        minThick = 0.0
        maxThick = 0.0
        thickSum = 0.0
    }

    /** 便捷批量入口：喂入整批结果并返回快照。 */
    fun collect(results: List<BracingpostStepResult>): BracingpostStepStatsSnapshot {
        results.forEach { add(it) }
        return snapshot()
    }

    /** 指定阶别条数：未出现返回零。 */
    fun countOf(step: BracingStep): Int = byOrder[step.order] ?: 0

    /** 指定阶别占比：空批返回零，防除零。 */
    fun ratioOf(step: BracingStep): Double {
        if (valid == 0) return 0.0
        return countOf(step).toDouble() / valid
    }

    /** 无效条目条数直取：供表单层统计需返工的工件数。 */
    fun invalidCount(): Int = invalid

    /** 众数阶别：空批回退择材阶；并列取阶序小者，结果确定。 */
    private fun dominantStep(): BracingStep {
        if (valid == 0) return BracingStep.SELECT_MATERIAL
        var dominant = BracingStep.SELECT_MATERIAL
        var best = 0
        BracingStep.values().forEach { step ->
            val count = countOf(step)
            if (count > best || (count == best && step.order < dominant.order)) {
                best = count
                dominant = step
            }
        }
        return dominant
    }

    /** 工时合计直取：供排期注记汇总工序投入。 */
    fun totalHours(): Double = hours

    companion object {
        /** 空统计：全零空表，与空批快照口径一致。 */
        val Empty: BracingpostStepStatsSnapshot = BracingpostStepStatsSnapshot(
            totalCount = 0,
            validCount = 0,
            invalidCount = 0,
            boundaryCount = 0,
            selectCount = 0,
            hollowCount = 0,
            joinCount = 0,
            lacquerCount = 0,
            stringCount = 0,
            totalManHours = 0.0,
            minThickness = 0.0,
            maxThickness = 0.0,
            averageThickness = 0.0,
            boundaryRatio = 0.0,
            invalidRatio = 0.0,
            dominantStepCode = BracingStep.SELECT_MATERIAL.code,
            note = "无落阶条目"
        )
    }
}
