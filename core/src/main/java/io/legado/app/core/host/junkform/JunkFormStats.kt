package io.legado.app.core.host.junkform

// 型线批次统计：把一次注记扫描里的多条船型结果汇总，供地图层画分区概览。
// 设计上只做只读聚合，不修改原始结果；空批次也返回确定对象，不抛空指针。
data class JunkFormStats(
    val total: Int,
    val successCount: Int,
    val failureCount: Int,
    val avgAspectRatio: Double,
    val avgBlockCoefficient: Double,
    val minStabilityIndex: Double,
    val maxAspectRatio: Double,
    val hullClassCounts: Map<HullClass, Int>,
    val errorCounts: Map<JunkFormError, Int>
)

class JunkFormStatsHost {

    // 汇总入口：逐条分辨成功/失败，成功样本再累加长宽比与方形系数。
    fun summarize(results: List<JunkFormResult>): JunkFormStats {
        if (results.isEmpty()) return emptyStats()

        var success = 0
        var failure = 0
        var aspectSum = 0.0
        var cbSum = 0.0
        var minStab = Double.POSITIVE_INFINITY
        var maxAspect = Double.NEGATIVE_INFINITY
        val classes = HashMap<HullClass, Int>()
        val errors = HashMap<JunkFormError, Int>()

        for (result in results) {
            when (result) {
                is JunkFormResult.Success -> {
                    success += 1
                    aspectSum += result.value.aspectRatio
                    cbSum += result.value.blockCoefficient
                    if (result.value.stabilityIndex < minStab) {
                        minStab = result.value.stabilityIndex
                    }
                    if (result.value.aspectRatio > maxAspect) {
                        maxAspect = result.value.aspectRatio
                    }
                    val hullClass = HullClass.of(result.value.aspectRatio)
                    classes[hullClass] = (classes[hullClass] ?: 0) + 1
                }
                is JunkFormResult.Failure -> {
                    failure += 1
                    errors[result.code] = (errors[result.code] ?: 0) + 1
                }
            }
        }

        return JunkFormStats(
            total = results.size,
            successCount = success,
            failureCount = failure,
            avgAspectRatio = if (success == 0) 0.0 else aspectSum / success,
            avgBlockCoefficient = if (success == 0) 0.0 else cbSum / success,
            minStabilityIndex = if (success == 0) 0.0 else minStab,
            maxAspectRatio = if (success == 0) 0.0 else maxAspect,
            hullClassCounts = classes.toMap(),
            errorCounts = errors.toMap()
        )
    }

    // 挑稳性最差的成功船型；失败样本不参与挑取，找不到返回 null 由调用方兜底。
    fun leastStable(results: List<JunkFormResult>): JunkFormSuccess? {
        var best: JunkFormSuccess? = null
        for (result in results) {
            if (result is JunkFormResult.Success) {
                if (best == null || result.value.stabilityIndex < best.stabilityIndex) {
                    best = result.value
                }
            }
        }
        return best
    }

    // 按错误码分组：便于注记层统计是脏值多还是失稳多，决定下一轮清洗方向。
    fun groupByError(results: List<JunkFormResult>): Map<JunkFormError, Int> {
        val groups = HashMap<JunkFormError, Int>()
        for (result in results) {
            if (result is JunkFormResult.Failure) {
                groups[result.code] = (groups[result.code] ?: 0) + 1
            }
        }
        return groups.toMap()
    }

    // 成功率：失败占比过高时地图层应提示数据质量差，而不是照常绘制。
    fun successRate(stats: JunkFormStats): Double {
        if (stats.total == 0) return 0.0
        return stats.successCount.toDouble() / stats.total
    }

    // 瘦长船型占比计数：长宽比达到阈值视为瘦长，供图例统计船型分布。
    fun slenderCount(results: List<JunkFormResult>, threshold: Double): Int {
        var count = 0
        for (result in results) {
            if (result is JunkFormResult.Success && result.value.aspectRatio >= threshold) {
                count += 1
            }
        }
        return count
    }

    // 稳性不足船型数：稳性指数低于充足阈值的成功样本，提示调度层减载压舱。
    fun unstableCount(results: List<JunkFormResult>, threshold: Double): Int {
        var count = 0
        for (result in results) {
            if (result is JunkFormResult.Success && result.value.stabilityIndex < threshold) {
                count += 1
            }
        }
        return count
    }

    // 最肥短船型：方形系数最高的成功样本，供型线风格抽样核对。
    fun fullestHull(results: List<JunkFormResult>): JunkFormSuccess? {
        var best: JunkFormSuccess? = null
        for (result in results) {
            if (result is JunkFormResult.Success) {
                if (best == null || result.value.blockCoefficient > best.blockCoefficient) {
                    best = result.value
                }
            }
        }
        return best
    }

    // 某肥瘦档是否有样本；注记层据此决定是否显示该档图例。
    fun hasClass(stats: JunkFormStats, hullClass: HullClass): Boolean {
        return (stats.hullClassCounts[hullClass] ?: 0) > 0
    }

    // 空批次确定对象：计数全零、错误码空表，下游遍历不会踩空。
    private fun emptyStats(): JunkFormStats {
        return JunkFormStats(
            total = 0,
            successCount = 0,
            failureCount = 0,
            avgAspectRatio = 0.0,
            avgBlockCoefficient = 0.0,
            minStabilityIndex = 0.0,
            maxAspectRatio = 0.0,
            hullClassCounts = emptyMap(),
            errorCounts = emptyMap()
        )
    }
}
