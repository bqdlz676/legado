package io.legado.app.core.host.kitegluestep

/**
 * 扎糊分阶结果的汇总统计。
 *
 * 口径：按阶位 1–5 分组计数，给出主导阶位与各阶占比；非法条单列。
 * 空批与全非法批返回确定零值，不抛异常、不返回 null；占比分母为零时回 0。
 */
data class StepStats(
    val total: Int,
    val okCount: Int,
    val invalidCount: Int,
    val byStage: Map<Int, Int>,
    val dominantStage: Int,
    val dominantName: String,
    val boundaryHitCount: Int
) {
    companion object {
        /** 空批零值：主导阶位记 0，名称记“未定阶”。 */
        fun empty(): StepStats = StepStats(
            total = 0,
            okCount = 0,
            invalidCount = 0,
            byStage = emptyMap(),
            dominantStage = 0,
            dominantName = "未定阶",
            boundaryHitCount = 0
        )
    }
}

/**
 * 分阶汇总执行层。
 * 与 Host 拆开：Host 负责单条落阶，Stats 负责跨条分布，
 * 单测可分别覆盖边界归属与分布口径。
 */
class StepStatsHost {

    /** 汇总一批分阶结果。 */
    fun summarize(results: List<StepResult>): StepStats {
        if (results.isEmpty()) return StepStats.empty()

        val byStage = HashMap<Int, Int>()
        var ok = 0
        var boundary = 0
        for (r in results) {
            if (r.ok) {
                ok += 1
                byStage[r.stageIndex] = (byStage[r.stageIndex] ?: 0) + 1
                if (r.hitBoundary) boundary += 1
            }
        }

        val dominant = byStage.maxByOrNull { it.value }?.key ?: 0
        return StepStats(
            total = results.size,
            okCount = ok,
            invalidCount = results.size - ok,
            byStage = byStage,
            dominantStage = dominant,
            dominantName = if (dominant == 0) "未定阶" else STEP_NAMES[dominant],
            boundaryHitCount = boundary
        )
    }

    /** 某一阶位的条数；没有则回 0。 */
    fun countOfStage(results: List<StepResult>, stageIndex: Int): Int {
        return results.count { it.ok && it.stageIndex == stageIndex }
    }

    /** 各阶占比（0–1），键为阶位；分母为有效条数。 */
    fun ratioByStage(results: List<StepResult>): Map<Int, Double> {
        val ok = results.filter { it.ok }
        if (ok.isEmpty()) return emptyMap()
        val out = HashMap<Int, Double>()
        for (r in ok) {
            out[r.stageIndex] = (out[r.stageIndex] ?: 0.0) + 1.0
        }
        for ((k, v) in out) {
            out[k] = v / ok.size
        }
        return out
    }

    /** 命中边界值的条数。 */
    fun boundaryHits(results: List<StepResult>): Int {
        return results.count { it.hitBoundary }
    }

    /** 非法条数。 */
    fun invalidCount(results: List<StepResult>): Int {
        return results.count { !it.ok }
    }

    /** 主导阶位：条数最多的一阶；并列时取阶位较小者，保证结果确定。 */
    fun dominantStage(results: List<StepResult>): Int {
        val by = HashMap<Int, Int>()
        for (r in results) {
            if (r.ok) by[r.stageIndex] = (by[r.stageIndex] ?: 0) + 1
        }
        if (by.isEmpty()) return 0
        return by.entries.sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key }).first().key
    }

    /** 分阶段位是否齐全（1–5 各至少一条），供工艺卡检查工序覆盖。 */
    fun hasAllStages(results: List<StepResult>): Boolean {
        val present = results.filter { it.ok }.map { it.stageIndex }.toSet()
        return present.containsAll(listOf(STEP_INDEX_CUT, STEP_INDEX_BIND, STEP_INDEX_PASTE, STEP_INDEX_PAINT, STEP_INDEX_BALANCE))
    }

    /** 边界命中占比（0–1）；空批回 0。 */
    fun boundaryHitRate(results: List<StepResult>): Double {
        if (results.isEmpty()) return 0.0
        return boundaryHits(results).toDouble() / results.size
    }

    /** 削竹阶条数：最粗一档，备竹料时优先核对。 */
    fun cutStageCount(results: List<StepResult>): Int {
        return countOfStage(results, STEP_INDEX_CUT)
    }

    /** 调重阶条数：最细一档，成品前配重复核。 */
    fun balanceStageCount(results: List<StepResult>): Int {
        return countOfStage(results, STEP_INDEX_BALANCE)
    }

    /** 五阶条数按 1–5 顺序排成列表，便于画分布条形图；缺阶补 0。 */
    fun stageCountList(results: List<StepResult>): List<Int> {
        return (1..5).map { countOfStage(results, it) }
    }

    /** 五阶占比按 1–5 顺序排成列表；分母为有效条数，空批回全零。 */
    fun stageRatioList(results: List<StepResult>): List<Double> {
        val ratios = ratioByStage(results)
        return (1..5).map { ratios[it] ?: 0.0 }
    }

    /** 落阶种类数：实际出现过几个不同阶位。 */
    fun stageKindCount(results: List<StepResult>): Int {
        return results.filter { it.ok }.map { it.stageIndex }.toSet().size
    }

    /** 粗料占比：削竹加绑扎两档占有效条的比例；空批回 0。 */
    fun roughStageRate(results: List<StepResult>): Double {
        val ok = results.count { it.ok }
        if (ok == 0) return 0.0
        val rough = cutStageCount(results) + countOfStage(results, STEP_INDEX_BIND)
        return rough.toDouble() / ok
    }
}
