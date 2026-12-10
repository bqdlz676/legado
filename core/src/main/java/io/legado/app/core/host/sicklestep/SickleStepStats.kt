package io.legado.app.core.host.sicklestep

/**
 * 耕作落阶汇总：阶别分布、平均强度、最强阶别。
 * 空清单返回零值确定对象；失实记录只计入失实数，不进强度均值。
 */
class SickleStepStats {

    /**
     * 汇总入口。阶别计数按枚举顺序写入，保证注记页陈列顺序稳定；
     * 某阶无人落阶也保留键位，值为 0，便于前端画满五档刻度。
     */
    fun summarize(results: List<SickleStepResult>): SickleStepSummary {
        val total = results.size
        var valid = 0
        var invalid = 0
        var intensitySum = 0.0
        val counts = mutableMapOf<SickleStepLevel, Int>()
        SickleStepLevel.values().forEach { counts[it] = 0 }

        for (item in results) {
            if (item.isOk() && item.level != null) {
                valid += 1
                intensitySum += item.intensity
                counts[item.level] = (counts[item.level] ?: 0) + 1
            } else {
                invalid += 1
            }
        }

        val mean = if (valid == 0) 0.0 else intensitySum / valid
        val strongest = counts.entries.filter { it.value > 0 }.maxByOrNull { it.key.stepIndex }?.key
        return SickleStepSummary(
            total = total,
            valid = valid,
            invalid = invalid,
            meanIntensity = mean,
            countsByLevel = counts.toMap(),
            strongestLevel = strongest
        )
    }

    /** 指定阶别的落阶条数；无记录返回 0。 */
    fun countOf(results: List<SickleStepResult>, level: SickleStepLevel): Int {
        return results.count { it.isOk() && it.level == level }
    }

    /** 落阶成功率：空清单返回 0，避免除零。 */
    fun validRate(results: List<SickleStepResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.count { it.isOk() }.toDouble() / results.size
    }

    /** 强度均值；无有效记录返回 0。 */
    fun meanIntensity(results: List<SickleStepResult>): Double {
        val valid = results.filter { it.isOk() }
        if (valid.isEmpty()) return 0.0
        return valid.map { it.intensity }.average()
    }

    /** 落阶最深（序号最大）的一条；空清单返回 null。 */
    fun deepest(results: List<SickleStepResult>): SickleStepResult? {
        return results.filter { it.isOk() }.maxByOrNull { it.level?.stepIndex ?: -1 }
    }

    /** 各阶占比表：键为阶别，值为 0–1 占比；空清单全为 0。 */
    fun shareByLevel(results: List<SickleStepResult>): Map<SickleStepLevel, Double> {
        val summary = summarize(results)
        if (summary.valid == 0) {
            return SickleStepLevel.values().associateWith { 0.0 }
        }
        return summary.countsByLevel.mapValues { it.value.toDouble() / summary.valid }
    }

    /** 平均劳力系数：按有效记录的阶别 effort 求均值；无有效记录返回 0。 */
    fun avgEffort(results: List<SickleStepResult>, host: SickleStepHost): Double {
        val valid = results.filter { it.isOk() && it.level != null }
        if (valid.isEmpty()) return 0.0
        return valid.mapNotNull { it.level }.map { host.effortOf(it) }.average()
    }

    /** 落阶条数最多的阶别；空清单返回 null。 */
    fun levelWithMaxCount(results: List<SickleStepResult>): SickleStepLevel? {
        val counts = summarize(results).countsByLevel
        return counts.entries.filter { it.value > 0 }.maxByOrNull { it.value }?.key
    }

    /** 按枚举顺序输出阶别计数对，便于陈列与逐档核对。 */
    fun orderedCounts(results: List<SickleStepResult>): List<Pair<SickleStepLevel, Int>> {
        val counts = summarize(results).countsByLevel
        return SickleStepLevel.values().map { it to (counts[it] ?: 0) }
    }

    /** 相邻记录阶别发生跳变的次数；失实记录不参与相邻比较。 */
    fun transitionCount(results: List<SickleStepResult>): Int {
        val levels = results.filter { it.isOk() }.map { it.level?.stepIndex }
        var transitions = 0
        for (i in 1 until levels.size) {
            if (levels[i] != levels[i - 1]) transitions += 1
        }
        return transitions
    }

    /** 落阶条数最少的已出现阶别；空清单返回 null。 */
    fun weakestLevel(results: List<SickleStepResult>): SickleStepLevel? {
        val counts = summarize(results).countsByLevel
        return counts.entries.filter { it.value > 0 }.minByOrNull { it.value }?.key
    }

    /** 失实记录条数；空清单为 0。 */
    fun invalidCount(results: List<SickleStepResult>): Int {
        return results.count { !it.isOk() }
    }

    /** 劳力总付出：有效记录 effort 累加，用于整批工序排工估算。 */
    fun totalEffort(results: List<SickleStepResult>, host: SickleStepHost): Double {
        return results.filter { it.isOk() && it.level != null }
            .mapNotNull { it.level }
            .sumOf { host.effortOf(it) }
    }

    /** 已出现阶别中劳力系数最高者；空清单返回 null。 */
    fun maxEffortLevel(results: List<SickleStepResult>, host: SickleStepHost): SickleStepLevel? {
        return results.filter { it.isOk() && it.level != null }
            .mapNotNull { it.level }
            .distinct()
            .maxByOrNull { host.effortOf(it) }
    }

    /** 按阶名注记计数；同名阶别唯一，未出现返回 0。 */
    fun countByLabel(results: List<SickleStepResult>, label: String): Int {
        return results.count { it.isOk() && it.label == label }
    }

    /** 是否出现破土档：出现即视为这批地含硬土开荒工序。 */
    fun hasBreakSoil(results: List<SickleStepResult>): Boolean {
        return results.any { it.level == SickleStepLevel.BREAK_SOIL }
    }

    /** 指定阶别的平均强度；该阶无记录返回 0。 */
    fun avgIntensityOfLevel(results: List<SickleStepResult>, level: SickleStepLevel): Double {
        val group = results.filter { it.isOk() && it.level == level }
        if (group.isEmpty()) return 0.0
        return group.map { it.intensity }.average()
    }
}
