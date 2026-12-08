package io.legado.app.core.host.ribbendstep

/**
 * 分阶台账汇总：统计一批骨料落在各阶的数量、平均厚度与临界料占比。
 * 适用条件：只汇总本宿主产出的分阶结果；空台账回零值报告，不抛异常。
 */
class RibbendstepStats {

    /** 汇总报告：阶号计数按五阶顺序落位，缺阶补零。 */
    data class Report(
        val total: Int,
        val validCount: Int,
        val invalidCount: Int,
        val boundaryHitCount: Int,
        val validAverageThickness: Double,
        val stageTally: Map<Int, Int>,
        val errorTally: Map<Int, Int>,
    )

    /** 汇总分阶结果：有效料才计入厚度均摊与阶口分布。 */
    fun summarize(results: List<RibbendstepResult>): Report {
        val valid = results.filter { it.ok }
        val invalid = results.filter { !it.ok }
        val stageTally = tallyByStage(valid)
        val errorTally = tallyByError(invalid)
        val averageThickness = average(valid.map { it.thicknessMm })

        return Report(
            total = results.size,
            validCount = valid.size,
            invalidCount = invalid.size,
            boundaryHitCount = valid.count { it.boundaryHit },
            validAverageThickness = averageThickness,
            stageTally = stageTally,
            errorTally = errorTally,
        )
    }

    /** 各阶计数：五阶逐一落位，未出现的阶记 0，便于排程表对齐。 */
    private fun tallyByStage(valid: List<RibbendstepResult>): Map<Int, Int> {
        val tally = HashMap<Int, Int>()
        for (stage in RIBB_STAGES) tally[stage.index] = 0
        for (r in valid) {
            tally[r.stepIndex] = (tally[r.stepIndex] ?: 0) + 1
        }
        return tally
    }

    /** 错误码计数：返修时按原因分清单。 */
    private fun tallyByError(invalid: List<RibbendstepResult>): Map<Int, Int> {
        val tally = HashMap<Int, Int>()
        for (r in invalid) {
            tally[r.errorCode] = (tally[r.errorCode] ?: 0) + 1
        }
        return tally
    }

    /** 均摊：空列表回零，禁止除零。 */
    private fun average(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        return values.sumOf { it } / values.size.toDouble()
    }

    /** 指定阶的料数：排程时看哪一阶积压。 */
    fun countByStage(results: List<RibbendstepResult>, stepIndex: Int): Int {
        return results.count { it.ok && it.stepIndex == stepIndex }
    }

    /** 指定阶的平均厚度：判断该阶料的厚薄偏向；空阶回零。 */
    fun averageByStage(results: List<RibbendstepResult>, stepIndex: Int): Double {
        val inStage = results.filter { it.ok && it.stepIndex == stepIndex }
        if (inStage.isEmpty()) return 0.0
        return inStage.sumOf { it.thicknessMm } / inStage.size.toDouble()
    }

    /** 指定阶的料清单：返修与复查逐阶拉取。 */
    fun listByStage(results: List<RibbendstepResult>, stepIndex: Int): List<RibbendstepResult> {
        return results.filter { it.ok && it.stepIndex == stepIndex }
    }

    /** 临界转阶料清单：正落在四档边界上的料单独登记。 */
    fun boundaryList(results: List<RibbendstepResult>): List<RibbendstepResult> {
        return results.filter { it.ok && it.boundaryHit }
    }

    /** 最厚的有效料：看毛坯余量集中在哪一阶。 */
    fun thickest(results: List<RibbendstepResult>): RibbendstepResult? {
        val valid = results.filter { it.ok }
        if (valid.isEmpty()) return null
        return valid.maxByOrNull { it.thicknessMm }
    }

    /** 最薄的有效料：看已逼近收边的料。 */
    fun thinnest(results: List<RibbendstepResult>): RibbendstepResult? {
        val valid = results.filter { it.ok }
        if (valid.isEmpty()) return null
        return valid.minByOrNull { it.thicknessMm }
    }

    /** 有效料占比：分母为零回零。 */
    fun validRatio(results: List<RibbendstepResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.count { it.ok }.toDouble() / results.size.toDouble()
    }

    /** 积压最重的阶号：计数最大的一阶；空台账回 0。 */
    fun busiestStage(results: List<RibbendstepResult>): Int {
        val report = summarize(results)
        return report.stageTally.maxByOrNull { it.value }?.key ?: 0
    }

    /** 参考工时合计：各阶工时按落阶条数累加；非法料不计工时。 */
    fun totalWorkMinutes(results: List<RibbendstepResult>): Int {
        return results.filter { it.ok }.sumOf { ribbWorkMinutes(it.stepIndex) }
    }

    /** 单件平均工时：有效料均摊；空台账回 0，禁止除零。 */
    fun averageWorkMinutes(results: List<RibbendstepResult>): Double {
        val valid = results.filter { it.ok }
        if (valid.isEmpty()) return 0.0
        return totalWorkMinutes(results).toDouble() / valid.size.toDouble()
    }

    /** 各阶工时汇总：阶号对应该阶条数乘单阶工时。 */
    fun workloadByStage(results: List<RibbendstepResult>): Map<Int, Int> {
        val tally = HashMap<Int, Int>()
        for (stage in RIBB_STAGES) tally[stage.index] = 0
        for (r in results.filter { it.ok }) {
            val minutes = ribbWorkMinutes(r.stepIndex)
            tally[r.stepIndex] = (tally[r.stepIndex] ?: 0) + minutes
        }
        return tally
    }

    /** 最毛坯的一阶：阶号最小的有效料所在阶；空台账回 0。 */
    fun rawestStage(results: List<RibbendstepResult>): Int {
        val valid = results.filter { it.ok }
        if (valid.isEmpty()) return 0
        return valid.minByOrNull { it.stepIndex }?.stepIndex ?: 0
    }

    /** 最收口的一阶：阶号最大的有效料所在阶；空台账回 0。 */
    fun finishedStage(results: List<RibbendstepResult>): Int {
        val valid = results.filter { it.ok }
        if (valid.isEmpty()) return 0
        return valid.maxByOrNull { it.stepIndex }?.stepIndex ?: 0
    }

    /** 五阶名称顺序清单：排程表头直读，阶名不另拼。 */
    fun stageLabels(): List<String> = RIBB_STAGES.map { it.name }
}
