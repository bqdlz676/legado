package io.legado.app.core.host.weavestage

/**
 * 分阶批次统计：各阶计数与占比只在有效样本上算；非法样本与边界命中单独落表。
 * 空批次返回零值对象；占比分母为有效条数，全非法时占比表留空。
 */
data class WeavestageStats(
    val totalCount: Int,
    val validCount: Int,
    val invalidCount: Int,
    // 恰落在分界值上的样本条数，用于复核边界归属规则
    val boundaryHitCount: Int,
    // 各阶计数：键为 stageCode，值为命中条数
    val stageCount: Map<Int, Int>,
    // 各阶占比：键为 stageCode，值为 0..1 之间的有效样本占比
    val stageRatio: Map<Int, Double>,
    // 非法错误码分布：键为 errorCode，值为命中条数
    val invalidBreakdown: Map<Int, Int>,
    // 相邻有效样本阶次不同的次数：反映批次内工序切换频次
    val consecutiveJumps: Int,
    // 相邻有效样本阶次跨度均值：无样本对时为 0，避免除零
    val averageSpan: Double,
    // 有效样本工序名清单：按出现顺序保留，便于复盘排产走向
    val orderedLabels: List<String>
) {
    companion object {

        fun empty(): WeavestageStats = WeavestageStats(
            totalCount = 0,
            validCount = 0,
            invalidCount = 0,
            boundaryHitCount = 0,
            stageCount = emptyMap(),
            stageRatio = emptyMap(),
            invalidBreakdown = emptyMap(),
            consecutiveJumps = 0,
            averageSpan = 0.0,
            orderedLabels = emptyList()
        )

        fun from(results: List<WeaveStageResult>): WeavestageStats {
            if (results.isEmpty()) return empty()
            // 有效样本先分流：占比与阶次分布不混入非法条目
            val valid = results.filter { it.errorCode == StageErrorCode.OK }
            val invalid = results.filter { it.errorCode != StageErrorCode.OK }
            // 各阶计数：按 stageCode 累加，五阶缺省不补零，由调用方按枚举补全
            val stageCount = mutableMapOf<Int, Int>()
            for (item in valid) {
                stageCount[item.stageCode] = (stageCount[item.stageCode] ?: 0) + 1
            }
            // 占比：有效条数做分母；有效集为空时不生成占比，避免除零
            val stageRatio = mutableMapOf<Int, Double>()
            if (valid.isNotEmpty()) {
                for ((code, count) in stageCount) {
                    stageRatio[code] = count.toDouble() / valid.size
                }
            }
            // 边界命中数：只在有效样本里数，非法样本不存在归属问题
            val boundaryHits = valid.count { it.boundaryHit }
            // 非法分码：保留原始错误码便于定位是 NaN 还是非正数
            val invalidBreakdown = mutableMapOf<Int, Int>()
            for (item in invalid) {
                invalidBreakdown[item.errorCode] = (invalidBreakdown[item.errorCode] ?: 0) + 1
            }
            // 相邻跃迁：逐条与前一有效样本比对阶次，不同即记一次跳档，并累加跨度
            var jumps = 0
            var spanSum = 0
            for (index in 1 until valid.size) {
                val prev = valid[index - 1]
                val curr = valid[index]
                if (prev.stageCode != curr.stageCode) {
                    jumps += 1
                    spanSum += StageTransition.span(prev.stageCode, curr.stageCode)
                }
            }
            // 跨度均值：有样本对才除，无对置零
            val averageSpan = if (valid.size >= 2) spanSum.toDouble() / (valid.size - 1) else 0.0
            // 工序名顺序清单：只取标签，不夹带错误样本
            val orderedLabels = valid.map { it.stageLabel }
            return WeavestageStats(
                totalCount = results.size,
                validCount = valid.size,
                invalidCount = invalid.size,
                boundaryHitCount = boundaryHits,
                stageCount = stageCount,
                stageRatio = stageRatio,
                invalidBreakdown = invalidBreakdown,
                consecutiveJumps = jumps,
                averageSpan = averageSpan,
                orderedLabels = orderedLabels
            )
        }
    }
}
