package io.legado.app.core.host.beacontowerform

/**
 * 墩台测算批量统计。
 * 适用条件：输入为 evaluate 产出的确定结果对象；空列表返回零值汇总，不抛异常。
 * 为什么单独成层：Host 保持单点测算纯粹，统计口径（均值、最长视距、错误分布）集中在此演进。
 */
object BeaconFormStats {

    /** 汇总整批结果：成功条目参与数值均值，失败条目只计入错误分布。 */
    fun summarize(results: List<BeaconFormResult>): BeaconFormSummary {
        val total = results.size
        val successes = results.filter { it.status == BeaconFormCode.OK }
        val failed = total - successes.size
        val codeCounts = countCodes(results)
        val meanView = averageView(successes)
        val longest = longestView(successes)
        val burnTotal = successes.sumOf { it.burnMinutes }
        val meanPlume = averagePlume(successes)
        return BeaconFormSummary(
            total = total,
            success = successes.size,
            failed = failed,
            meanViewKm = meanView,
            longestViewKm = longest,
            totalBurnMinutes = burnTotal,
            meanPlumeM = meanPlume,
            errorBreakdown = codeCounts
        )
    }

    /** 错误码分布：键为错误码，值为出现次数；成功条目不计入。 */
    fun countCodes(results: List<BeaconFormResult>): Map<Int, Int> {
        val bucket = LinkedHashMap<Int, Int>()
        for (r in results) {
            if (r.status == BeaconFormCode.OK) continue
            bucket[r.status] = (bucket[r.status] ?: 0) + 1
        }
        return bucket
    }

    /** 成功率：成功条数 / 总条数；空批返回 0.0，避免除零。 */
    fun successRate(results: List<BeaconFormResult>): Double {
        if (results.isEmpty()) return 0.0
        val ok = results.count { it.status == BeaconFormCode.OK }
        return ok.toDouble() / results.size
    }

    /** 成功条目的平均可视距离；空批返回 0.0。 */
    fun averageView(results: List<BeaconFormResult>): Double {
        val ok = results.filter { it.status == BeaconFormCode.OK }
        if (ok.isEmpty()) return 0.0
        return ok.sumOf { it.viewDistanceKm } / ok.size
    }

    /** 成功条目中的最长可视距离；空批返回 0.0。 */
    fun longestView(results: List<BeaconFormResult>): Double {
        val ok = results.filter { it.status == BeaconFormCode.OK }
        if (ok.isEmpty()) return 0.0
        return ok.maxOf { it.viewDistanceKm }
    }

    /** 成功条目的平均烟柱高度；空批返回 0.0。 */
    fun averagePlume(results: List<BeaconFormResult>): Double {
        val ok = results.filter { it.status == BeaconFormCode.OK }
        if (ok.isEmpty()) return 0.0
        return ok.sumOf { it.plumeHeightM } / ok.size
    }

    /** 失败条目原因清单：按出现顺序保留 message，供排查哪一类入参最常越界。 */
    fun failureReasons(results: List<BeaconFormResult>): List<String> {
        return results.filter { it.status != BeaconFormCode.OK }.map { it.message }
    }

    /** 总燃烧时长：仅累计成功条目，失败条目燃烧时长为兜底 0.0，重复累加不影响口径。 */
    fun totalBurn(results: List<BeaconFormResult>): Double {
        return results.filter { it.status == BeaconFormCode.OK }.sumOf { it.burnMinutes }
    }

    /** 按错误码取条数：码未出现时返回 0，调用方不必判空。 */
    fun countByCode(results: List<BeaconFormResult>, code: Int): Int {
        return results.count { it.status == code }
    }

    /** 成功条目中位数视距：偶数条取中间两值均值；空批返回 0.0。 */
    fun medianView(results: List<BeaconFormResult>): Double {
        val ok = results.filter { it.status == BeaconFormCode.OK }
            .map { it.viewDistanceKm }.sorted()
        if (ok.isEmpty()) return 0.0
        val mid = ok.size / 2
        return if (ok.size % 2 == 1) ok[mid] else (ok[mid - 1] + ok[mid]) / 2.0
    }

    /** 视距分档计数：键为等级标签，值为成功条目数；档内无条目不补零档。 */
    fun viewGradeCounts(results: List<BeaconFormResult>): Map<String, Int> {
        val bucket = LinkedHashMap<String, Int>()
        for (r in results.filter { it.status == BeaconFormCode.OK }) {
            val grade = BeaconFormHost.gradeOf(r.viewDistanceKm).label
            bucket[grade] = (bucket[grade] ?: 0) + 1
        }
        return bucket
    }

    /** 成功条目最大烟柱高度；空批返回 0.0。 */
    fun maxPlume(results: List<BeaconFormResult>): Double {
        val ok = results.filter { it.status == BeaconFormCode.OK }
        if (ok.isEmpty()) return 0.0
        return ok.maxOf { it.plumeHeightM }
    }

    /** 成功条目最短视距；空批返回 0.0。 */
    fun shortestView(results: List<BeaconFormResult>): Double {
        val ok = results.filter { it.status == BeaconFormCode.OK }
        if (ok.isEmpty()) return 0.0
        return ok.minOf { it.viewDistanceKm }
    }

    /** 失败率：失败条数 / 总条数；空批返回 0.0，与成功率互为补数。 */
    fun errorRate(results: List<BeaconFormResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.count { it.status != BeaconFormCode.OK }.toDouble() / results.size
    }

    /** 出现最多的视距等级；空批返回空串。 */
    fun dominantGrade(results: List<BeaconFormResult>): String {
        val counts = viewGradeCounts(results)
        return counts.maxByOrNull { it.value }?.key ?: ""
    }

    /** 成功条目的平均燃烧时长；与总时长对照可看批次燃速是否漂移。 */
    fun meanBurn(results: List<BeaconFormResult>): Double {
        val ok = results.filter { it.status == BeaconFormCode.OK }
        if (ok.isEmpty()) return 0.0
        return ok.sumOf { it.burnMinutes } / ok.size
    }

    /** 各等级烽次占比表；键为等级标签，分母为成功条目数；空批返回空表。 */
    fun gradeRatios(results: List<BeaconFormResult>): Map<String, Double> {
        val counts = viewGradeCounts(results)
        val total = counts.values.sum()
        if (total == 0) return emptyMap()
        return counts.mapValues { it.value.toDouble() / total }
    }

    /** 成功条目烟柱高度累计；空批返回 0.0。 */
    fun totalPlume(results: List<BeaconFormResult>): Double {
        return results.filter { it.status == BeaconFormCode.OK }.sumOf { it.plumeHeightM }
    }

    /** 成功条目视距跨度：最长减最短；空批返回 0.0，用于判断批次墩台分布是否悬殊。 */
    fun viewSpread(results: List<BeaconFormResult>): Double {
        val ok = results.filter { it.status == BeaconFormCode.OK }
        if (ok.isEmpty()) return 0.0
        return ok.maxOf { it.viewDistanceKm } - ok.minOf { it.viewDistanceKm }
    }
}
