package io.legado.app.core.host.kitestringblank

/**
 * 六种兜底结果的汇总统计。
 *
 * 口径：按兜底类别分组计数，给出是否全部被接住、正常条目数；
 * 空批返回确定零值，不抛异常、不返回 null。
 */
data class BlankStats(
    val total: Int,
    val byKind: Map<BlankKind, Int>,
    val fallbackCount: Int,
    val normalCount: Int,
    val allHandled: Boolean
) {
    companion object {
        /** 空批零值。 */
        fun empty(): BlankStats = BlankStats(
            total = 0,
            byKind = emptyMap(),
            fallbackCount = 0,
            normalCount = 0,
            allHandled = true
        )
    }
}

/**
 * 兜底汇总执行层。
 * 与 Host 拆开：Host 负责单条分流，Stats 负责跨条归类，单测口径互不牵连。
 */
class BlankStatsHost {

    /** 汇总一批兜底结果。 */
    fun summarize(results: List<BlankResult>): BlankStats {
        if (results.isEmpty()) return BlankStats.empty()

        val byKind = HashMap<BlankKind, Int>()
        var fallback = 0
        var normal = 0
        for (r in results) {
            byKind[r.kind] = (byKind[r.kind] ?: 0) + 1
            if (r.kind == BlankKind.NONE) normal += 1 else fallback += 1
        }

        val allHandled = results.all { it.handled }
        return BlankStats(
            total = results.size,
            byKind = byKind,
            fallbackCount = fallback,
            normalCount = normal,
            allHandled = allHandled
        )
    }

    /** 某一类兜底的条数；没有回 0。 */
    fun countOfKind(results: List<BlankResult>, kind: BlankKind): Int {
        return results.count { it.kind == kind }
    }

    /** 兜底条目总数。 */
    fun fallbackCount(results: List<BlankResult>): Int {
        return results.count { it.kind != BlankKind.NONE }
    }

    /** 正常条目总数。 */
    fun normalCount(results: List<BlankResult>): Int {
        return results.count { it.kind == BlankKind.NONE }
    }

    /** 是否全部被兜底链路接住；空批视为 true。 */
    fun allHandled(results: List<BlankResult>): Boolean {
        return results.all { it.handled }
    }

    /**
     * 六种兜底类别是否各命中至少一次。
     * 用于验收链路检查兜底覆盖面；正常类别不计入。
     */
    fun coversAllFallbacks(results: List<BlankResult>): Boolean {
        val present = results.map { it.kind }.toSet()
        return present.contains(BlankKind.EMPTY_SKELETON) &&
            present.contains(BlankKind.ZERO_WINGSPAN) &&
            present.contains(BlankKind.NEG_ANGLE) &&
            present.contains(BlankKind.ALL_NAN) &&
            present.contains(BlankKind.OVERSIZE) &&
            present.contains(BlankKind.UNDERSIZE)
    }

    /** 兜底面积合计，供备料对照；正常条目不进兜底口径。 */
    fun totalFallbackArea(results: List<BlankResult>): Double {
        return results.filter { it.kind != BlankKind.NONE }.sumOf { it.fallbackArea }
    }

    /** 兜底提线长度合计。 */
    fun totalFallbackLine(results: List<BlankResult>): Double {
        return results.filter { it.kind != BlankKind.NONE }.sumOf { it.fallbackLineM }
    }

    /** 兜底条目占比（0–1）；空批回 0。 */
    fun fallbackRate(results: List<BlankResult>): Double {
        if (results.isEmpty()) return 0.0
        return fallbackCount(results).toDouble() / results.size
    }

    /** 正常条目占比（0–1）；空批回 0。 */
    fun normalRate(results: List<BlankResult>): Double {
        if (results.isEmpty()) return 0.0
        return normalCount(results).toDouble() / results.size
    }

    /** 出现过的兜底类别清单，按枚举顺序；正常类别不计入。 */
    fun kindsPresent(results: List<BlankResult>): List<BlankKind> {
        return results.map { it.kind }.distinct().filter { it != BlankKind.NONE }
    }

    /** 兜底平均面积；无兜底条目回 0。 */
    fun avgFallbackArea(results: List<BlankResult>): Double {
        val fb = results.filter { it.kind != BlankKind.NONE }
        if (fb.isEmpty()) return 0.0
        return fb.sumOf { it.fallbackArea } / fb.size
    }

    /** 兜底平均提线长度；无兜底条目回 0。 */
    fun avgFallbackLine(results: List<BlankResult>): Double {
        val fb = results.filter { it.kind != BlankKind.NONE }
        if (fb.isEmpty()) return 0.0
        return fb.sumOf { it.fallbackLineM } / fb.size
    }
}
