package io.legado.app.core.host.hairpinblank

/**
 * 兜底体检画像统计：只汇总已落结果，不改写单条模型。
 * 适用条件：上层需要看一批妆器输入里各兜底档占比、健康比例、最高发档与最急严重度时调用。
 */
data class HairpinblankStats(
    val total: Int,
    val safeCount: Int,
    val unhealthyCount: Int,
    val safeRatio: Double,
    val guardCounts: Map<HairpinGuard, Int>,
    val mostFrequent: HairpinGuard?,
    val maxSeverity: Int,
    val healthy: Boolean
) {
    companion object {
        /** 空画像：无数据时直接持有，不出 null。 */
        val Empty = HairpinblankStats(
            total = 0,
            safeCount = 0,
            unhealthyCount = 0,
            safeRatio = 0.0,
            guardCounts = emptyMap(),
            mostFrequent = null,
            maxSeverity = 0,
            healthy = false
        )

        /**
         * 由一批体检结果汇总画像。
         * 档位列全量模型（含健康），便于看六类异常各占多少；
         * mostFrequent 取计数最高的兜底档，并列时按严重度高者在前，结果可复现；
         * healthy 仅当整批全安全时为真，有一条兜底即判整批待修。
         */
        fun snapshot(models: List<HairpinblankModel>): HairpinblankStats {
            if (models.isEmpty()) {
                return Empty
            }
            val safe = models.count { it.safe }
            val unhealthy = models.size - safe
            val safeRatio = safe.toDouble() / models.size
            val guardCounts = models.groupingBy { it.guard }.eachCount()
            val host = HairpinblankHost()
            val faultyCounts = guardCounts.filterKeys { it != HairpinGuard.Healthy }
            val mostFrequent = faultyCounts.entries
                .sortedWith(
                    compareByDescending<Map.Entry<HairpinGuard, Int>> { it.value }
                        .thenByDescending { host.severity(it.key) }
                )
                .firstOrNull()?.key
            val maxSeverity = models.filter { !it.safe }.maxOfOrNull { host.severity(it.guard) } ?: 0
            return HairpinblankStats(
                total = models.size,
                safeCount = safe,
                unhealthyCount = unhealthy,
                safeRatio = safeRatio,
                guardCounts = guardCounts,
                mostFrequent = mostFrequent,
                maxSeverity = maxSeverity,
                healthy = unhealthy == 0
            )
        }
    }
}
