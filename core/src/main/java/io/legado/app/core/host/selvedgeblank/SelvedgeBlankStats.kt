package io.legado.app.core.host.selvedgeblank

/**
 * 兜底批次统计。
 *
 * Host 逐条兜底，Stats 汇总各类别命中数与恢复率；
 * 空批次返回零值外壳，不抛异常、不放 null。
 */

/** 兜底批次汇总量 */
data class BlankStats(
    val count: Int,
    val okCount: Int,
    val recoveredCount: Int,
    val recoveryRate: Double,
    val perCode: Map<Int, Int>
)

class SelvedgeBlankStats {

    /** 汇总一批兜底结果 */
    fun summarize(results: List<BlankResult>): BlankStats {
        if (results.isEmpty()) {
            return emptyStats()
        }
        val perCode = mutableMapOf<Int, Int>()
        var okCount = 0
        var recovered = 0
        for (result in results) {
            perCode[result.code] = (perCode[result.code] ?: 0) + 1
            if (result.code == BlankCode.OK) okCount += 1
            if (result.recovered) recovered += 1
        }
        return BlankStats(
            count = results.size,
            okCount = okCount,
            recoveredCount = recovered,
            recoveryRate = recovered.toDouble() / results.size,
            perCode = perCode.toMap()
        )
    }

    /** 某类别命中条数；未出现记 0 */
    fun countOf(stats: BlankStats, code: Int): Int =
        stats.perCode[code] ?: 0

    /** 六类主兜底是否全部命中过一遍 */
    fun allSixKindsHit(stats: BlankStats): Boolean =
        countOf(stats, BlankCode.EMPTY_CANVAS) > 0 &&
            countOf(stats, BlankCode.ZERO_DENSITY) > 0 &&
            countOf(stats, BlankCode.NEGATIVE_WARPS) > 0 &&
            countOf(stats, BlankCode.ALL_NAN) > 0 &&
            countOf(stats, BlankCode.OVERSIZE) > 0 &&
            countOf(stats, BlankCode.UNDERFLOW) > 0

    /** 兜底后安全值是否全部干净：逐条断言有限非负 */
    fun allSafeValuesClean(results: List<BlankResult>): Boolean =
        results.all { it.safeValuesFinite() }

    /** 批次中未被兜底的正常条目占比；空批次记 0 */
    fun cleanRate(stats: BlankStats): Double {
        if (stats.count == 0) return 0.0
        return stats.okCount.toDouble() / stats.count
    }

    /** 某类别命中占比（0–1）；空批次记 0 */
    fun ratioOf(stats: BlankStats, code: Int): Double {
        if (stats.count == 0) return 0.0
        return countOf(stats, code).toDouble() / stats.count
    }

    /** 批次出现过的不同兜底类别数；供判断兜底覆盖广度 */
    fun distinctKinds(stats: BlankStats): Int = stats.perCode.size

    /** 批次中被兜底条目的类别对照名列表，按命中顺序去重 */
    fun recoveredKindLabels(results: List<BlankResult>): List<String> =
        results.filter { it.recovered }.map { blankLabelOf(it.code) }.distinct()

    /** 极巨类别占比；空批次记 0 */
    fun oversizeRatio(stats: BlankStats): Double = ratioOf(stats, BlankCode.OVERSIZE)

    /** 兜底后安全经线数合计；供排料复核 */
    fun totalSafeWarps(results: List<BlankResult>): Long =
        results.sumOf { it.safeWarps }

    /** 批次安全门幅合计；空批次记 0 */
    fun totalSafeWidth(results: List<BlankResult>): Double =
        results.sumOf { it.safeWidth }

    /** 极微类别占比；空批次记 0 */
    fun underflowRatio(stats: BlankStats): Double = ratioOf(stats, BlankCode.UNDERFLOW)

    /** 零纬密类别命中条数 */
    fun zeroDensityCount(stats: BlankStats): Int =
        countOf(stats, BlankCode.ZERO_DENSITY)

    /** 空锦幅类别占比；空批次记 0 */
    fun emptyCanvasRatio(stats: BlankStats): Double = ratioOf(stats, BlankCode.EMPTY_CANVAS)

    private fun emptyStats(): BlankStats = BlankStats(
        count = 0,
        okCount = 0,
        recoveredCount = 0,
        recoveryRate = 0.0,
        perCode = emptyMap()
    )
}
