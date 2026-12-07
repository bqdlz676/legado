package io.legado.app.core.host.rovingblank

/**
 * 兜底结果汇总（Stats 层）。
 *
 * 纯函数聚合，不缓存兜底对象；同一批输入重复统计结论一致。
 */
class RovingBlankStats {

    /** 兜底汇总结果：分类计数、正常条数与安全样例并列。 */
    data class BlankSummary(
        val totalCount: Int,
        val fallbackCount: Int,
        val normalCount: Int,
        val categoryCounts: Map<BlankCategory, Int>,
        val safeSampleLengthM: Double,
        val safeSampleDiameterMm: Double,
        val safeSampleRpm: Double
    )

    /**
     * 汇总一批兜底结果。
     *
     * 口径：兜底计数排除正常态；分类表覆盖全部条目；安全样例取首条兜底对象的
     * 中段值，空批时记 0，避免返回无穷或 null。
     */
    fun summarize(results: List<BlankFallback>): BlankSummary {
        var fallback = 0
        var normal = 0
        val categoryCounts = LinkedHashMap<BlankCategory, Int>()
        var sampleLength = 0.0
        var sampleDiameter = 0.0
        var sampleRpm = 0.0
        var sampleTaken = false

        for (result in results) {
            categoryCounts[result.category] =
                categoryCounts.getOrDefault(result.category, 0) + 1

            if (result.category == BlankCategory.NORMAL) {
                normal += 1
            } else {
                fallback += 1
                // 第一条兜底记录作为安全样例，供上游快速确认占位值。
                if (!sampleTaken) {
                    sampleLength = result.safeLengthM
                    sampleDiameter = result.safeDiameterMm
                    sampleRpm = result.safeRpm
                    sampleTaken = true
                }
            }
        }

        return BlankSummary(
            totalCount = results.size,
            fallbackCount = fallback,
            normalCount = normal,
            categoryCounts = categoryCounts,
            safeSampleLengthM = sampleLength,
            safeSampleDiameterMm = sampleDiameter,
            safeSampleRpm = sampleRpm
        )
    }

    /**
     * 统计指定成因的命中条数。
     * 传 null 返回 0：不做歧义归类，调用方需明确要查的类别。
     */
    fun countByCategory(results: List<BlankFallback>, category: BlankCategory?): Int {
        if (category == null) return 0
        return results.count { it.category == category }
    }

    /**
     * 提取全部兜底成因对应的中文标签表。
     * 标签取自枚举，统计层不另造译名，避免两处文案漂移。
     */
    fun labeledCategories(results: List<BlankFallback>): Map<String, Int> {
        val summary = summarize(results)
        val labeled = LinkedHashMap<String, Int>()
        for ((category, count) in summary.categoryCounts) {
            labeled[category.label] = count
        }
        return labeled
    }

    /**
     * 判断整批是否全部被兜底（无一条正常参数）。
     * 空批返回 false：空批不视为全兜底，避免误报大面积异常。
     */
    fun allFellBack(results: List<BlankFallback>): Boolean {
        if (results.isEmpty()) return false
        return results.all { it.category != BlankCategory.NORMAL }
    }

    /**
     * 兜底条目占比：非正常态条数除以总条数。
     * 空批记 0；占比用于判断一批录入需要回查的范围。
     */
    fun fallbackRatio(results: List<BlankFallback>): Double {
        if (results.isEmpty()) return 0.0
        val fallback = results.count { it.category != BlankCategory.NORMAL }
        return fallback.toDouble() / results.size
    }

    /**
     * 各成因占比表：按类别输出条数占总数的份额。
     * 顺序与首次出现一致；空批返回空表。
     */
    fun categoryRatio(results: List<BlankFallback>): Map<BlankCategory, Double> {
        val total = results.size
        if (total == 0) return emptyMap()
        val summary = summarize(results)
        val ratio = LinkedHashMap<BlankCategory, Double>()
        for ((category, count) in summary.categoryCounts) {
            ratio[category] = count.toDouble() / total
        }
        return ratio
    }

    /**
     * 挑出全部正常态记录。
     * 保持原顺序；供下游只在有效参数上做进一步工艺计算。
     */
    fun normalRecords(results: List<BlankFallback>): List<BlankFallback> =
        results.filter { it.category == BlankCategory.NORMAL }

    /**
     * 出现次数最多的兜底成因。
     * 无兜底条目返回 null：不伪造主要成因，调用方需判空。
     */
    fun dominantCategory(results: List<BlankFallback>): BlankCategory? {
        return results.filter { it.category != BlankCategory.NORMAL }
            .groupBy { it.category }
            .maxByOrNull { entry -> entry.value.size }
            ?.key
    }

    /**
     * 汇总指定成因对应的处置说明。
     * 同一成因取第一条记录的说明，避免重复文案；无记录返回空串。
     */
    fun noteOf(results: List<BlankFallback>, category: BlankCategory?): String {
        if (category == null) return ""
        return results.firstOrNull { it.category == category }?.note.orEmpty()
    }

    /**
     * 统计六类兜底各自是否命中。
     * 返回固定六类清单的布尔值，便于报告逐项打勾，不漏类。
     */
    fun coverage(results: List<BlankFallback>): Map<BlankCategory, Boolean> {
        val summary = summarize(results)
        val covered = LinkedHashMap<BlankCategory, Boolean>()
        BlankCategory.values().forEach { category ->
            covered[category] = summary.categoryCounts.getOrDefault(category, 0) > 0
        }
        return covered
    }

    /**
     * 兜底条目处置说明清单。
     * 按原顺序收集，供异常报告逐条附在对应记录之后。
     */
    fun fallbackNotes(results: List<BlankFallback>): List<String> =
        results.filter { it.category != BlankCategory.NORMAL }.map { it.note }

    /**
     * 状态码分布：code 到条数的计数表。
     * 与类别分布互补：类别看成因，状态码看落库标记，两处口径各自独立。
     */
    fun codeBreakdown(results: List<BlankFallback>): Map<String, Int> {
        val breakdown = LinkedHashMap<String, Int>()
        for (result in results) {
            breakdown[result.code] = breakdown.getOrDefault(result.code, 0) + 1
        }
        return breakdown
    }

    /**
     * 取前 N 条兜底记录作为样例。
     * N 小于等于 0 返回空表；超出兜底条数时返回全部兜底记录。
     */
    fun fallbackSamples(results: List<BlankFallback>, n: Int): List<BlankFallback> {
        if (n <= 0) return emptyList()
        return results.filter { it.category != BlankCategory.NORMAL }.take(n)
    }

    /**
     * 批内安全值是否全部落在工艺中段。
     * 用于校验兜底占位值没有滑向任一极端；空批返回 true。
     */
    fun safeValuesInMiddle(results: List<BlankFallback>): Boolean {
        return results.all { result ->
            result.safeLengthM in BlankConst.LENGTH_MIN_M..BlankConst.LENGTH_MAX_M &&
                result.safeDiameterMm in BlankConst.DIAMETER_MIN_MM..BlankConst.DIAMETER_MAX_MM &&
                result.safeRpm in BlankConst.SPEED_MIN_RPM..BlankConst.SPEED_MAX_RPM
        }
    }

    /** 正常条目占比：与兜底占比互补，空批记 0。 */
    fun normalRatio(results: List<BlankFallback>): Double {
        if (results.isEmpty()) return 0.0
        val normal = results.count { it.category == BlankCategory.NORMAL }
        return normal.toDouble() / results.size
    }

    /** 兜底状态码序列：按原顺序收集，供逐行对账落库标记。 */
    fun fallbackCodes(results: List<BlankFallback>): List<String> =
        results.filter { it.category != BlankCategory.NORMAL }.map { it.code }

    /**
     * 取占比最高的兜底成因标签。
     * 无兜底返回空串；标签取自枚举，统计层不另造译名。
     */
    fun dominantLabel(results: List<BlankFallback>): String {
        return dominantCategory(results)?.label.orEmpty()
    }

    /**
     * 兜底批次的安全锭长清单。
     * 便于批量核对占位锭长是否一致；正常条目不纳入该清单。
     */
    fun fallbackSafeLengths(results: List<BlankFallback>): List<Double> =
        fallbackSamples(results, results.size).map { it.safeLengthM }
}
