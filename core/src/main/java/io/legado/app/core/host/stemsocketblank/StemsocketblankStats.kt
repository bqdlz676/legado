package io.legado.app.core.host.stemsocketblank

/**
 * 兜底批次统计：把一整批 [BlankResult] 汇总成收口台账（纯 JVM，无 IO）。
 * 空批次各计数为 0，不返 null；六种场景分别归集，便于看哪类坏输入最多。
 */

/**
 * 批次汇总结果。
 * @param total 批次总条数
 * @param safeCount 可进下游工序的收口数
 * @param byKind 各兜底场景命中数
 * @param recoveredCount 给默认值收口数
 * @param clampedCount 夹边界收口数
 * @param rejectedCount 拒绝用料留默认数
 * @param kindsPresent 本批出现过的场景，按枚举顺序去重
 */
data class BlankStats(
    val total: Int,
    val safeCount: Int,
    val byKind: Map<BlankKind, Int>,
    val recoveredCount: Int,
    val clampedCount: Int,
    val rejectedCount: Int,
    val kindsPresent: List<BlankKind>,
)

/** 汇总器：只读结果列表，不持有可变状态，可重复调用。 */
class StemsocketblankStats {

    /** 汇总一批兜底结果；空表即得零值台账。 */
    fun summarize(results: List<BlankResult>): BlankStats {
        val safe = results.count { it.isSafe }
        val byKind = results.groupingBy { it.kind }.eachCount()
        val recovered = results.count { it.code == BlankCode.RECOVERED }
        val clamped = results.count { it.code == BlankCode.CLAMPED }
        val rejected = results.count { it.code == BlankCode.REJECTED_DEFAULT }
        val kinds = BlankKind.values().filter { byKind.containsKey(it) }

        return BlankStats(
            total = results.size,
            safeCount = safe,
            byKind = byKind,
            recoveredCount = recovered,
            clampedCount = clamped,
            rejectedCount = rejected,
            kindsPresent = kinds,
        )
    }

    /** 收口安全率：全批为空返 0，避免除零；供录入质量看板用。 */
    fun safeRate(stats: BlankStats): Double =
        if (stats.total > 0) stats.safeCount.toDouble() / stats.total else 0.0

    /** 命中最多的兜底场景；空批返 PASSTHROUGH 占位，不返 null。 */
    fun dominantKind(stats: BlankStats): BlankKind =
        stats.byKind.maxByOrNull { it.value }?.key ?: BlankKind.PASSTHROUGH

    /** 需人工复核的条数：拒绝用料与夹边界都算需复核，默认放行不算。 */
    fun reviewCount(stats: BlankStats): Int = stats.clampedCount + stats.rejectedCount

    /** 按处置码归集计数：供看收口手段分布，空表返空映射。 */
    fun byCode(results: List<BlankResult>): Map<BlankCode, Int> =
        results.groupingBy { it.code }.eachCount()

    /** 未安全条数：瓣数或层数收口后仍不满足下游条件的条目。 */
    fun unsafeCount(stats: BlankStats): Int = stats.total - stats.safeCount

    /** 各场景中文标签表：与枚举一一对应，供台账表头直接取。 */
    fun kindLabels(): List<Pair<BlankKind, String>> =
        BlankKind.values().map { it to it.label }

    /** 六种坏输入是否全部出现：缺哪种在台账上单独补样。 */
    fun allKindsCovered(stats: BlankStats): Boolean =
        BlankKind.values().filter { it != BlankKind.PASSTHROUGH }
            .all { stats.byKind.containsKey(it) }

    /** 需复核率：复核条数占全批比例，空批返 0。 */
    fun reviewRate(stats: BlankStats): Double =
        if (stats.total > 0) reviewCount(stats).toDouble() / stats.total else 0.0

    /** 本批出现过的场景名列表；空批返空表，不返 null。 */
    fun safeKinds(stats: BlankStats): List<BlankKind> =
        stats.byKind.filter { it.value > 0 }.keys.toList()
}
