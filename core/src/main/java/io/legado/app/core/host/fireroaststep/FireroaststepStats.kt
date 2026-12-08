package io.legado.app.core.host.fireroaststep

/**
 * 火候分阶批次汇总宿主。
 * 失败记录单独计入 errorCount，不参与分阶计数与均温，避免非法温度拉偏各阶区间。
 */
class FireroaststepStats {

    /** 汇总一批落阶结果；空列表返回全零统计。
     *  失败记录先从分组与均温中剔出，避免非法温度把各阶区间和排产时长拉偏。 */
    fun summarize(results: List<FireroaststepResult>): FireroaststepStatsSummary {
        val total = results.size
        val valid = results.filter { it.errorCode == FireroaststepConst.OK }
        val errors = results.size - valid.size

        val stageCounts = valid.groupingBy { it.stageCode }.eachCount()

        // 各阶均温：按阶分组求平均；组内非空才入表，除零由分组天然规避。
        val stageAvgTemp = valid.groupBy { it.stageCode }
            .mapValues { (_, group) -> group.sumOf { it.temperatureC } / group.size }

        val boundaryHits = valid.count { isExactBoundary(it) }
        val minutes = valid.sumOf { it.suggestedMinutes }
        val cold = valid.count { it.temperatureC <= FireroaststepConst.COLD_LIMIT_C }
        val hot = valid.count { it.temperatureC > FireroaststepConst.HOT_LIMIT_C }

        return FireroaststepStatsSummary(
            total = total,
            errorCount = errors,
            stageCounts = stageCounts,
            stageAvgTemp = stageAvgTemp,
            boundaryHitCount = boundaryHits,
            totalSuggestedMinutes = minutes,
            coldCount = cold,
            hotCount = hot
        )
    }

    /** 某阶出现次数；无记录返回 0。 */
    fun countOfStage(results: List<FireroaststepResult>, stageCode: Int): Int =
        results.count { it.errorCode == FireroaststepConst.OK && it.stageCode == stageCode }

    /** 某阶均温；该阶无记录返回 0。 */
    fun avgTempOfStage(results: List<FireroaststepResult>, stageCode: Int): Double {
        val group = results.filter { it.errorCode == FireroaststepConst.OK && it.stageCode == stageCode }
        if (group.isEmpty()) return 0.0
        return group.sumOf { it.temperatureC } / group.size
    }

    /** 参考时长合计：仅统计有效记录，失败记录不摊入排产时长。 */
    fun totalMinutes(results: List<FireroaststepResult>): Int =
        results.filter { it.errorCode == FireroaststepConst.OK }.sumOf { it.suggestedMinutes }

    /** 冷段占比：有效记录中 ≤80℃ 的比例；空列表记 0，防除零。 */
    fun coldRatio(results: List<FireroaststepResult>): Double {
        val valid = results.filter { it.errorCode == FireroaststepConst.OK }
        if (valid.isEmpty()) return 0.0
        return valid.count { it.temperatureC <= FireroaststepConst.COLD_LIMIT_C }.toDouble() / valid.size
    }

    /** 热段占比：有效记录中 >120℃ 的比例；空列表记 0。 */
    fun hotRatio(results: List<FireroaststepResult>): Double {
        val valid = results.filter { it.errorCode == FireroaststepConst.OK }
        if (valid.isEmpty()) return 0.0
        return valid.count { it.temperatureC > FireroaststepConst.HOT_LIMIT_C }.toDouble() / valid.size
    }

    /** 平均距转阶温差；有效记录为空返回 0。 */
    fun avgGapToNext(results: List<FireroaststepResult>): Double {
        val valid = results.filter { it.errorCode == FireroaststepConst.OK }
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.gapToNextC } / valid.size
    }

    /** 本批覆盖到的阶码升序表，供图表判断工序是否断档。 */
    fun coveredStageCodes(results: List<FireroaststepResult>): List<Int> =
        results.filter { it.errorCode == FireroaststepConst.OK }
            .map { it.stageCode }
            .distinct()
            .sorted()

    /**
     * 工序是否连续：覆盖阶码从最低阶起不间断到最高阶。
     * 断档说明某道工序缺记录，排产复盘时需补采；空列表记 false。
     */
    fun sequenceContinuous(results: List<FireroaststepResult>): Boolean {
        val codes = coveredStageCodes(results)
        if (codes.isEmpty()) return false
        val expected = (codes.first()..codes.last()).toList()
        return codes == expected
    }

    /** 各阶出现次数按阶序排成表，供台账按工艺先后展示。 */
    fun stageCountOrdered(results: List<FireroaststepResult>): List<Pair<Int, Int>> =
        FireroaststepStage.values().map { stage ->
            stage.code to countOfStage(results, stage.code)
        }

    /** 有效记录条数；失败记录不计入。 */
    fun validCount(results: List<FireroaststepResult>): Int =
        results.count { it.errorCode == FireroaststepConst.OK }

    /** 失败占比：错误条数 / 总数；空列表记 0，防除零。 */
    fun errorRatio(results: List<FireroaststepResult>): Double {
        if (results.isEmpty()) return 0.0
        return (results.size - validCount(results)).toDouble() / results.size
    }

    /** 全部有效记录的平均炉温；空列表记 0。 */
    fun avgTemperature(results: List<FireroaststepResult>): Double {
        val valid = results.filter { it.errorCode == FireroaststepConst.OK }
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.temperatureC } / valid.size
    }

    /** 判定该条是否恰为边界命中：温度有限且等于四档边界之一。 */
    private fun isExactBoundary(result: FireroaststepResult): Boolean {
        val t = result.temperatureC
        if (!t.isFinite()) return false
        return t == FireroaststepConst.BOUNDARY_SPREAD_FIX ||
            t == FireroaststepConst.BOUNDARY_FIX_FIRST ||
            t == FireroaststepConst.BOUNDARY_FIRST_SECOND ||
            t == FireroaststepConst.BOUNDARY_SECOND_DRY
    }
}
