package io.legado.app.core.host.handlebreakblank

/**
 * 兜底批次统计：正常与兜底分流计数，六类命中分布落表。
 * 占比分母为总条数；空批次返回零值对象，除零不外溢。
 */
data class HandlebreakblankStats(
    val totalCount: Int,
    val okCount: Int,
    val fallbackCount: Int,
    // 各类命中计数：键为 kindCode，值为条数
    val kindCount: Map<Int, Int>,
    // 兜底占比：0..1，触发回退的条数 / 总条数
    val recoveredRatio: Double,
    // 正常占比：0..1，原样采用的条数 / 总条数
    val okRatio: Double,
    // 累计被回退字段数：跨所有兜底条目求和，盘点改动面
    val revisedFieldTotal: Int,
    // 兜底后仍越界的条数：二次校验未过的留痕计数，理论恒为 0
    val stillDegradedCount: Int,
    // 兜底类别标签清单：按出现顺序保留，便于复盘退化形态
    val fallbackLabels: List<String>,
    // 每条兜底平均改动字段数：回退字段总数 / 兜底条数，无兜底时为 0
    val avgRevisedPerFallback: Double
) {
    companion object {

        /**
         * 空批次零值对象：占比 / 计数全部归零。
         * 为什么单独出空对象：空列表占比分母为零，提前返回避免除零，也不让空表兜底分支散落在各处。
         */
        fun empty(): HandlebreakblankStats = HandlebreakblankStats(
            totalCount = 0,
            okCount = 0,
            fallbackCount = 0,
            kindCount = emptyMap(),
            recoveredRatio = 0.0,
            okRatio = 0.0,
            revisedFieldTotal = 0,
            stillDegradedCount = 0,
            fallbackLabels = emptyList(),
            avgRevisedPerFallback = 0.0
        )

        /**
         * 从一批兜底结果汇总统计。
         * 为什么总数做分母并提前防空：空批次已在上方返回空对象，此处分母恒正；未命中类别不补零，保留真实分布。
         */
        fun from(results: List<BlankResult>): HandlebreakblankStats {
            if (results.isEmpty()) return empty()
            val ok = results.count { it.kindCode == BlankKind.OK.code }
            val fallback = results.size - ok
            // 六类计数：按 kindCode 累加，未命中的类别不补零
            val kindCount = mutableMapOf<Int, Int>()
            for (item in results) {
                kindCount[item.kindCode] = (kindCount[item.kindCode] ?: 0) + 1
            }
            // 占比：总条数做分母；空列表已在上方提前返回，此处分母恒正
            val recoveredRatio = fallback.toDouble() / results.size
            val okRatio = ok.toDouble() / results.size
            // 回退字段总数：逐条累加 revisedFields，反映本批兜底改动面
            val revisedTotal = results.sumOf { it.revisedFields }
            // 二次校验未过条数：兜底后仍越界的条目单独计数
            val stillDegraded = results.count { it.stillDegraded }
            // 兜底标签顺序清单：只收退化条目，正常样本不入表
            val fallbackLabels = results.filter { it.recovered }.map { it.kindLabel }
            return HandlebreakblankStats(
                totalCount = results.size,
                okCount = ok,
                fallbackCount = fallback,
                kindCount = kindCount,
                recoveredRatio = recoveredRatio,
                okRatio = okRatio,
                revisedFieldTotal = revisedTotal,
                stillDegradedCount = stillDegraded,
                fallbackLabels = fallbackLabels,
                avgRevisedPerFallback = if (fallback > 0) revisedTotal.toDouble() / fallback else 0.0
            )
        }
    }
}
