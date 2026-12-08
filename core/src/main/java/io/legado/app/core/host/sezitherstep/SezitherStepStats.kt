package io.legado.app.core.host.sezitherstep

/**
 * 瑟声五阶汇总统计：把一组落阶结果归并成阶名计数与平均音分。
 * 适用条件：结果对象已由 Host 产出；这里只做归并，不重新分阶。
 */
class SezitherStepStats {

    /**
     * 汇总整组结果。
     * 为什么均值只取 ok 样本：非法样本 cents 被压成 0.0，纳入会把均值拉偏；
     * 非法条数单独由 invalid 字段上报，两条口径分开。
     */
    fun summarize(results: List<StepResult>): StepStats {
        val valid = results.filter { it.ok }
        val invalid = results.size - valid.size
        val byDegree = valid.groupingBy { it.degree }.eachCount()
        val meanCents = if (valid.isEmpty()) 0.0 else valid.map { it.cents }.average()
        return StepStats(
            classified = valid.size,
            byDegree = byDegree,
            invalid = invalid,
            meanCents = meanCents
        )
    }

    /**
     * 便捷重载：直接从一组比值出发，逐根落阶后汇总。
     * 保留这个入口是为了让调用方不必先构造结果列表，减少一次中转。
     */
    fun summarizeRatios(host: SezitherStepHost, ratios: List<Double>, reference: Double = 1.0): StepStats {
        val results = ratios.map { host.classify(it, reference) }
        return summarize(results)
    }

    /** 统计某一阶落了多少个音；阶名不匹配时返回 0，不抛异常。 */
    fun countOfDegree(results: List<StepResult>, degree: String): Int {
        return results.count { it.ok && it.degree == degree }
    }

    /** 提取所有有效样本的原始比值，供上层做比值分布分析；非法样本不进列表。 */
    fun validRatios(results: List<StepResult>): List<Double> {
        return results.filter { it.ok }.map { it.ratio }
    }

    /** 单独提取非法原因分布：按错误码计数，供排查哪一类入参最多。 */
    fun invalidReasons(results: List<StepResult>): Map<Int, Int> {
        return results.filter { !it.ok }.groupingBy { it.errorCode }.eachCount()
    }

    /** 有效比值的极差：最高比减最低比；无有效样本返回 0.0。 */
    fun ratioRange(results: List<StepResult>): Double {
        val ratios = validRatios(results)
        if (ratios.isEmpty()) return 0.0
        val maxRatio = ratios.maxOrNull() ?: 0.0
        val minRatio = ratios.minOrNull() ?: 0.0
        return maxRatio - minRatio
    }

    /** 提取非法结果的错误码列表：逐条保留顺序，供排查入参分布。 */
    fun invalidCodes(results: List<StepResult>): List<Int> {
        return results.filter { !it.ok }.map { it.errorCode }
    }

    /** 已分阶条数的别名：供上层直接取数，不必再读 byDegree 求和。 */
    fun classifiedCount(results: List<StepResult>): Int = results.count { it.ok }

    /** 非法条数的别名：与 classifiedCount 互补，两项相加等于总条数。 */
    fun invalidCount(results: List<StepResult>): Int = results.count { !it.ok }

    /** 单一阶最多命中多少条；空结果返回 0，供判断音阶是否偏音。 */
    fun maxDegreeCount(results: List<StepResult>): Int {
        return summarize(results).byDegree.values.maxOrNull() ?: 0
    }

    /** 空结果的初始统计对象：批量归并前的零值，避免第一次合并时拿 null 起步。 */
    fun empty(): StepStats = StepStats(classified = 0, byDegree = emptyMap(), invalid = 0, meanCents = 0.0)

    /** 最密集的阶名；全非法返回 null，避免空表时硬取第一个阶名。 */
    fun dominantDegree(results: List<StepResult>): String? {
        val byDegree = summarize(results).byDegree
        return byDegree.maxByOrNull { it.value }?.key
    }

    /** 五声比例表（阶名→相对宫的比），供展示层直接取用，不必再算对数。 */
    fun degreeRatioTable(): Map<String, Double> = mapOf(
        SezitherStepHost.DEGREE_GONG to 1.0,
        SezitherStepHost.DEGREE_SHANG to 9.0 / 8.0,
        SezitherStepHost.DEGREE_JIAO to 5.0 / 4.0,
        SezitherStepHost.DEGREE_ZHI to 3.0 / 2.0,
        SezitherStepHost.DEGREE_YU to 5.0 / 3.0
    )

    /**
     * 合并两份分阶统计：阶名计数归并、无效数相加、平均音分按有效数重算。
     * 适用条件：两份来自同一 Host 的边界表；换基准律前需重新落阶再合并。
     */
    fun merge(first: StepStats, second: StepStats): StepStats {
        val classified = first.classified + second.classified
        val invalid = first.invalid + second.invalid
        val mergedDegrees = (first.byDegree.keys + second.byDegree.keys).associateWith { name ->
            first.byDegree.getOrDefault(name, 0) + second.byDegree.getOrDefault(name, 0)
        }
        val meanCents = if (classified == 0) 0.0 else {
            (first.meanCents * first.classified + second.meanCents * second.classified) / classified
        }
        return StepStats(
            classified = classified,
            byDegree = mergedDegrees,
            invalid = invalid,
            meanCents = meanCents
        )
    }

    /**
     * 错误码转中文短名，供上报与空态展示使用。
     * 未知码返回“其他”，不抛异常；新增错误码时先补这里的映射。
     */
    fun labelOf(code: Int): String = when (code) {
        SezitherStepHost.ERROR_OK -> "正常"
        SezitherStepHost.ERROR_RATIO_NONPOSITIVE -> "比值非正"
        SezitherStepHost.ERROR_NOT_FINITE -> "非有限数"
        SezitherStepHost.ERROR_REF_NONPOSITIVE -> "参考音非正"
        else -> "其他"
    }
}
