package io.legado.app.core.host.rodcaseblank

/** 兜底批次台账：各兜底类别条数、正常条数、确定性达标率与类别标签清单。 */
data class BlankStats(
    val total: Int,
    val fallbackCount: Int,
    val normalCount: Int,
    val deterministicCount: Int,
    val kindCounts: Map<Int, Int>,
    val fallbackLabels: List<String>
)

/** 汇总主机：空批返回零值台账；不抛异常、不给 null。 */
class RodcaseblankStats {

    /** 汇总入口：按类别归并计数，正常与兜底分别累计。 */
    fun summarize(results: List<BlankResult>): BlankStats {
        if (results.isEmpty()) {
            return BlankStats(
                total = 0,
                fallbackCount = 0,
                normalCount = 0,
                deterministicCount = 0,
                kindCounts = emptyMap(),
                fallbackLabels = emptyList()
            )
        }
        val kindCounts = results.groupingBy { it.code }.eachCount()
        val normal = results.count { it.kind == BlankKind.NORMAL }
        val deterministic = results.count { it.deterministic }
        val labels = results.filter { it.kind != BlankKind.NORMAL }
            .map { it.kind.label }
            .distinct()
        return BlankStats(
            total = results.size,
            fallbackCount = results.size - normal,
            normalCount = normal,
            deterministicCount = deterministic,
            kindCounts = kindCounts,
            fallbackLabels = labels
        )
    }

    /** 某类别条数：未出现记零，避免调用方取空键。 */
    fun kindCount(stats: BlankStats, kind: BlankKind): Int =
        stats.kindCounts[kind.code] ?: 0

    /** 兜底占比：兜底条数占总条数之比，空批返回零。 */
    fun fallbackRate(stats: BlankStats): Double {
        if (stats.total == 0) return 0.0
        return stats.fallbackCount.toDouble() / stats.total.toDouble()
    }

    /** 正常占比：合法入参占总条数之比，空批返回零。 */
    fun normalRate(stats: BlankStats): Double {
        if (stats.total == 0) return 0.0
        return stats.normalCount.toDouble() / stats.total.toDouble()
    }

    /** 确定性达标：全部结果都可复现才算通过；空批按通过处理。 */
    fun allDeterministic(stats: BlankStats): Boolean =
        stats.deterministicCount == stats.total

    /** 确定性达标率：可复现条数占总条数之比，空批回一。 */
    fun deterministicRate(stats: BlankStats): Double {
        if (stats.total == 0) return 1.0
        return stats.deterministicCount.toDouble() / stats.total.toDouble()
    }

    /** 兜底类别清单：本批触发过的兜底类别标签，去重保序。 */
    fun triggeredKinds(stats: BlankStats): List<String> = stats.fallbackLabels

    /** 用筹条数合计：空批为零；供备料台账汇总。 */
    fun totalRodCount(results: List<BlankResult>): Int =
        results.sumOf { it.rodCount }

    /** 最小位数：空批回下限一位；供位数分布对照。 */
    fun minDigits(results: List<BlankResult>): Int =
        results.minOfOrNull { it.digits } ?: BlankLimits.MIN_DIGITS

    /** 最大位数：空批回下限一位；供位数分布对照。 */
    fun maxDigits(results: List<BlankResult>): Int =
        results.maxOfOrNull { it.digits } ?: BlankLimits.MIN_DIGITS

    /** 平均位数：空批回下限一位；供批次规模概览。 */
    fun averageDigits(results: List<BlankResult>): Double {
        if (results.isEmpty()) return BlankLimits.MIN_DIGITS.toDouble()
        return results.map { it.digits.toDouble() }.average()
    }

    /** 兜底用筹条数合计：只统计非正常记录，供兜底备料对照。 */
    fun fallbackRodCount(results: List<BlankResult>): Int =
        results.filter { it.kind != BlankKind.NORMAL }.sumOf { it.rodCount }

    /** 本批类别标签集合：去重后的中文类别名，供台账表头归类。 */
    fun kindLabelSet(results: List<BlankResult>): Set<String> =
        results.map { it.kind.label }.toSet()

    /** 平均筹径：空批回下限；供批次束形概览。 */
    fun averageDiameter(results: List<BlankResult>): Double {
        if (results.isEmpty()) return BlankLimits.MIN_DIAMETER_MM
        return results.map { it.diameterMm }.average()
    }

    /** 平均筹长：空批回下限；供批次用料概览。 */
    fun averageLength(results: List<BlankResult>): Double {
        if (results.isEmpty()) return BlankLimits.MIN_LENGTH_MM
        return results.map { it.lengthMm }.average()
    }
}
