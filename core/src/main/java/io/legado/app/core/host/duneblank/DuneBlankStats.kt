package io.legado.app.core.host.duneblank

// 退化批次统计：按六种情形计数、算有效率、找出主导退化类型。
// 空批次返回确定空批次对象，不抛空指针。
class DuneBlankStatsHost {

    /** 汇总一批归一化结果；七种情形预置零计数，空批次直接回确定空对象，不走空集合极值分支。 */
    fun summarize(outcomes: List<DuneBlankOutcome>): DuneBlankBatch {
        val counts = HashMap<DuneBlankCase, Int>()
        for (case in DuneBlankCase.values()) {
            counts[case] = 0
        }
        var valid = 0

        for (outcome in outcomes) {
            counts[outcome.case] = (counts[outcome.case] ?: 0) + 1
            if (outcome.case == DuneBlankCase.NORMAL) {
                valid += 1
            }
        }

        val ratio = if (outcomes.isEmpty()) 0.0 else valid.toDouble() / outcomes.size
        return DuneBlankBatch(
            total = outcomes.size,
            counts = counts.toMap(),
            validRatio = ratio
        )
    }

    // 某情形计数；未出现返回 0。
    fun countOf(batch: DuneBlankBatch, case: DuneBlankCase): Int {
        return batch.counts[case] ?: 0
    }

    // 主导退化类型：取 NORMAL 之外计数最高者；全为正常或空批次返回 null。
    fun dominantDegenerate(batch: DuneBlankBatch): DuneBlankCase? {
        var best: DuneBlankCase? = null
        var bestCount = 0
        for (case in DuneBlankCase.values()) {
            if (case == DuneBlankCase.NORMAL) continue
            val c = batch.counts[case] ?: 0
            if (c > bestCount) {
                bestCount = c
                best = case
            }
        }
        return best
    }

    // 是否存在任何退化样本；地图层据此决定是否提示数据清洗。
    fun hasDegenerate(batch: DuneBlankBatch): Boolean {
        for (case in DuneBlankCase.values()) {
            if (case == DuneBlankCase.NORMAL) continue
            if ((batch.counts[case] ?: 0) > 0) return true
        }
        return false
    }

    // 兜底中心列表：把所有结果的 fallback 抽出，供注记层在原位置打灰点；
    // 即使原轮廓退化，中心坐标也必然非空。
    fun fallbackCenters(outcomes: List<DuneBlankOutcome>): List<Pair<Double, Double>> {
        return outcomes.map { it.fallbackLat to it.fallbackLon }
    }

    /** 退化率：非正常样本占比；与 validRatio 互补，质量面板可直接用它标注需清洗的比例。 */
    fun degenerateRatio(batch: DuneBlankBatch): Double {
        return 1.0 - batch.validRatio
    }

    /** 正常轮廓条数；图层直接取可渲染样本数，不必再遍历结果逐条判 NORMAL。 */
    fun cleanCount(batch: DuneBlankBatch): Int {
        return countOf(batch, DuneBlankCase.NORMAL)
    }

    // 抽出全部退化结果，保持原顺序；清洗流程按这批回查原始采样。
    fun degenerateOutcomes(outcomes: List<DuneBlankOutcome>): List<DuneBlankOutcome> {
        return outcomes.filter { it.case != DuneBlankCase.NORMAL }
    }

    /** 出现过的退化类型标签去重列表；按枚举顺序导出，质量面板分类展示时顺序固定可复验。 */
    fun activeDegenerateLabels(batch: DuneBlankBatch): List<String> {
        val out = ArrayList<String>()
        for (case in DuneBlankCase.values()) {
            if (case == DuneBlankCase.NORMAL) continue
            if ((batch.counts[case] ?: 0) > 0) {
                out.add(case.label)
            }
        }
        return out
    }

    // 兜底中心平均纬度；无样本返回 0，避免空指针与除零。
    fun averageFallbackLat(outcomes: List<DuneBlankOutcome>): Double {
        if (outcomes.isEmpty()) return 0.0
        return outcomes.map { it.fallbackLat }.sumOf { it } / outcomes.size
    }

    /** 兜底中心平均经度；与平均纬度配套，定位退化样本集中区域，空样本记 0 防除零。 */
    fun averageFallbackLon(outcomes: List<DuneBlankOutcome>): Double {
        if (outcomes.isEmpty()) return 0.0
        return outcomes.map { it.fallbackLon }.sumOf { it } / outcomes.size
    }

    // 是否全部退化；整批不可渲染时地图层应切换到兜底标记模式。
    fun allDegenerate(batch: DuneBlankBatch): Boolean {
        return batch.total > 0 && batch.validRatio == 0.0
    }

    /** 情形计数行列表：按枚举顺序成对导出；质量面板逐行绑定类型与数量，行序不随计数大小漂移。 */
    fun caseRows(batch: DuneBlankBatch): List<DuneCaseRow> {
        return DuneBlankCase.values().map { case ->
            DuneCaseRow(case, countOf(batch, case))
        }
    }

    // 退化样本的兜底中心是否都落在合法球面范围内；越界中心需上游重新标定。
    fun centersInRange(outcomes: List<DuneBlankOutcome>): Boolean {
        return outcomes.all {
            it.fallbackLat in -90.0..90.0 && it.fallbackLon in -180.0..180.0
        }
    }

    // 直接按情形取批次计数；未出现返回 0，避免调用方反复解包空表。
    fun countByCase(batch: DuneBlankBatch, case: DuneBlankCase): Int {
        return batch.counts[case] ?: 0
    }
}
