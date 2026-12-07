package io.legado.app.core.host.coilbindstep

/**
 * 分阶汇总：各阶样本数、占比、临界边界料数量与错误样本数。
 * 为什么按 stepIndex 聚合：五阶顺序即工艺先后，用序号比用中文名更稳，改名不影响统计口径。
 */
data class CoilBindStepSummary(
    val total: Int,
    val validCount: Int,
    val errorCount: Int,
    val countsByStep: Map<Int, Int>,
    val ratiosByStep: Map<Int, Double>,
    val boundaryHitCount: Int,
    val diametersByStep: Map<Int, List<Double>>
) {
    companion object {
        /** 空列表兜底：映射为空、计数为零，保证返回确定对象。 */
        val EMPTY = CoilBindStepSummary(
            total = 0,
            validCount = 0,
            errorCount = 0,
            countsByStep = emptyMap(),
            ratiosByStep = emptyMap(),
            boundaryHitCount = 0,
            diametersByStep = emptyMap()
        )
    }
}

/**
 * 分阶统计器：对一批 [CoilBindStepResult] 做档位分布聚合。
 * 适用条件：结果已由 Host 判定；本类只汇总，不重复做边界归属。
 */
class CoilBindStats {

    /**
     * 汇总入口。空列表返回 [CoilBindStepSummary.EMPTY]；
     * 占比分母用有效样本数，无有效样本时占比一律 0.0，避免除零。
     */
    fun summarize(results: List<CoilBindStepResult>): CoilBindStepSummary {
        if (results.isEmpty()) {
            return CoilBindStepSummary.EMPTY
        }

        val valid = results.filter { it.valid }
        val total = results.size
        val validCount = valid.size

        val countsByStep = valid.groupingBy { it.stepIndex }.eachCount()

        // 占比 = 该阶样本数 / 有效样本总数；分母为零时整表给 0.0。
        val ratiosByStep = if (validCount == 0) {
            emptyMap()
        } else {
            countsByStep.mapValues { (_, count) -> count.toDouble() / validCount }
        }

        val boundaryHitCount = valid.count { it.boundaryHit }

        // 各阶绳径清单：便于回溯某一档收了哪些临界料，键为 stepIndex。
        val diametersByStep = valid
            .groupBy { it.stepIndex }
            .mapValues { (_, list) -> list.map { it.ropeDiameterCm } }

        return CoilBindStepSummary(
            total = total,
            validCount = validCount,
            errorCount = total - validCount,
            countsByStep = countsByStep,
            ratiosByStep = ratiosByStep,
            boundaryHitCount = boundaryHitCount,
            diametersByStep = diametersByStep
        )
    }

    /** 取指定阶的样本数；该阶无样本返回 0，不抛异常。 */
    fun countOfStep(results: List<CoilBindStepResult>, stepIndex: Int): Int {
        return results.count { it.valid && it.stepIndex == stepIndex }
    }

    /** 各阶绳径最小/最大值：键为 stepIndex，值为 (min, max)；空阶不出现在映射中。 */
    fun diameterRangeByStep(results: List<CoilBindStepResult>): Map<Int, Pair<Double, Double>> {
        return results.filter { it.valid }
            .groupBy { it.stepIndex }
            .mapValues { (_, list) ->
                val mins = list.minOf { it.ropeDiameterCm }
                val maxs = list.maxOf { it.ropeDiameterCm }
                mins to maxs
            }
    }

    /** 临界料占比：边界命中数 / 有效样本数；无有效样本回 0.0，防除零。 */
    fun boundaryRatio(results: List<CoilBindStepResult>): Double {
        val valid = results.count { it.valid }
        if (valid == 0) {
            return 0.0
        }
        return results.count { it.boundaryHit }.toDouble() / valid
    }

    /** 错误样本数：与有效样本互补，便于排查看有多少料没进档。 */
    fun invalidCount(results: List<CoilBindStepResult>): Int {
        return results.count { !it.valid }
    }

    /** 各阶阶名清单（按出现顺序）：供报告逐行罗列，不去重以保留样本顺序。 */
    fun stepNameList(results: List<CoilBindStepResult>): List<String> {
        return results.filter { it.valid }.map { it.stepName }
    }

    /** 样本中最粗绳径：封顶档备料参考；无有效样本回 0.0。 */
    fun thickestRope(results: List<CoilBindStepResult>): Double {
        val valid = results.filter { it.valid }
        if (valid.isEmpty()) {
            return 0.0
        }
        return valid.maxOf { it.ropeDiameterCm }
    }

    /** 出现最多的阶号；平票取阶号小者，保证结果确定；无有效样本回 0。 */
    fun mostFrequentStep(results: List<CoilBindStepResult>): Int {
        val counts = results.filter { it.valid }.groupingBy { it.stepIndex }.eachCount()
        if (counts.isEmpty()) {
            return 0
        }
        return counts.toSortedMap().maxByOrNull { it.value }?.key ?: 0
    }

    /** 有效样本平均绳径：排工艺时核对整批料的粗细中位水平；空池回 0.0。 */
    fun averageDiameter(results: List<CoilBindStepResult>): Double {
        val valid = results.filter { it.valid }
        if (valid.isEmpty()) {
            return 0.0
        }
        return valid.sumOf { it.ropeDiameterCm } / valid.size
    }

    /** 细料占比：落在选草阶的样本 / 有效样本；空池回 0.0。 */
    fun fineRatio(results: List<CoilBindStepResult>): Double {
        val valid = results.count { it.valid }
        if (valid == 0) {
            return 0.0
        }
        return results.count { it.stepIndex == 1 }.toDouble() / valid
    }

    /** 末阶（封顶）样本数：成品端用料计数，便于核对收尾档是否备足。 */
    fun cappingCount(results: List<CoilBindStepResult>): Int {
        return results.count { it.valid && it.stepIndex == 5 }
    }

    /** 各阶临界料命中数：键为阶号，值为该阶打在分界上的样本数。 */
    fun boundaryHitsByStep(results: List<CoilBindStepResult>): Map<Int, Int> {
        return results.filter { it.valid && it.boundaryHit }
            .groupingBy { it.stepIndex }
            .eachCount()
    }

    /** 细料清单：选草阶的绳径列表，供单独拣草工序领料。 */
    fun fineRopes(results: List<CoilBindStepResult>): List<Double> {
        return results.filter { it.valid && it.stepIndex == 1 }.map { it.ropeDiameterCm }
    }
}
