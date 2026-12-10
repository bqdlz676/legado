package io.legado.app.core.host.brineblank

/**
 * 兜底批次统计：分桶计数、兜底回收率、主导脏数据类型；
 * 空批次出零值对象，除法先判分母，不抛异常。
 */
class BrineBlankStats {

    /**
     * 批次汇总。
     * 回收率口径：兜底分支中被钳成可计算安全值的条数 ÷ 总条数；
     * 正常态不算兜底分子，否则回收率会被健康批次抬虚高。
     */
    fun summarize(results: List<BlankResult>): BlankSummary {
        val tally = LinkedHashMap<BlankKind, Int>()
        for (r in results) {
            tally[r.kind] = (tally[r.kind] ?: 0) + 1
        }
        val fallback = results.count { it.kind.isFallback() }
        val recovered = results.count { it.kind.isFallback() && it.recovered }
        val rate = if (results.isEmpty()) 0.0 else recovered.toDouble() / results.size
        return BlankSummary(
            total = results.size,
            fallbackCount = fallback,
            recoveredCount = recovered,
            recoveredRate = rate,
            tally = tally
        )
    }

    /** 单桶计数：指定类型出现几次；无记录返回 0。 */
    fun countOf(results: List<BlankResult>, kind: BlankKind): Int {
        return results.count { it.kind == kind }
    }

    /**
     * 主导兜底类型：兜底分支里计数最多的一类；
     * 并列按枚举 code 靠前胜出；全正常批次回退 VALID，不返回空值。
     */
    fun dominantFallbackKind(results: List<BlankResult>): BlankKind {
        val fallback = results.filter { it.kind.isFallback() }
        if (fallback.isEmpty()) return BlankKind.VALID
        return fallback.groupingBy { it.kind }
            .eachCount()
            .maxWithOrNull(compareByDescending<Map.Entry<BlankKind, Int>> { it.value }
                .thenBy { it.key.code })
            ?.key ?: BlankKind.VALID
    }

    /**
     * 兜底占比：兜底条数 ÷ 总条数；
     * 适用条件：排产前体检录入质量，占比过高应先补录再排产。
     */
    fun fallbackRate(results: List<BlankResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.count { r -> r.kind.isFallback() }.toDouble() / results.size
    }

    /** 分桶计数行：七类固定顺序出表，缺档补零；占比按总条数计。 */
    fun kindCountRows(results: List<BlankResult>): List<KindCountRow> {
        val total = results.size
        return BlankKind.values().map { kind ->
            val count = results.count { it.kind == kind }
            val ratio = if (total > 0) count.toDouble() / total else 0.0
            KindCountRow(kind, count, ratio)
        }
    }

    /** 兜底池平均安全面积 ㎡：只统计兜底分支；无兜底记 0。 */
    fun avgSafeArea(results: List<BlankResult>): Double {
        val pool = results.filter { it.kind.isFallback() }
        return if (pool.isEmpty()) 0.0 else pool.map { it.safeArea }.average()
    }

    /**
     * 批次健康度：有待补录类记 NEEDS_ENTRY；有其他兜底记 RECOVERED；全正常记 HEALTHY；
     * 优先级：待补录高于已修复，因为补录是源头动作，钳制只是临时兜底。
     */
    fun healthLabel(results: List<BlankResult>): HealthLabel {
        val host = BrineBlankHost()
        if (results.isEmpty()) return HealthLabel.HEALTHY
        if (results.any { host.needsEntry(it.kind) }) return HealthLabel.NEEDS_ENTRY
        if (results.any { it.kind.isFallback() }) return HealthLabel.RECOVERED
        return HealthLabel.HEALTHY
    }

    /** 兜底编号清单：需要回录入端核对的田块编号，按结果顺序列出。 */
    fun fallbackIds(results: List<BlankResult>): List<String> {
        return results.filter { it.kind.isFallback() }.map { it.normalizedId }
    }

    /** 出现过的兜底类型数：用于判断脏数据是单一问题还是多类并发。 */
    fun distinctFallbackKindCount(results: List<BlankResult>): Int {
        return results.filter { it.kind.isFallback() }.distinctBy { it.kind.code }.size
    }
}
