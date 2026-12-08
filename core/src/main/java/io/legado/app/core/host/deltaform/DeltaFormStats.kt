package io.legado.app.core.host.deltaform

// 轮廓批次统计：把一次注记扫描里的多条轮廓结果汇总，供地图层画分区概览。
// 设计上只做只读聚合，不修改原始结果；空批次也返回确定对象，不抛空指针。
data class DeltaFormStats(
    val total: Int,
    val successCount: Int,
    val failureCount: Int,
    val avgCompactness: Double,
    val maxAreaDeg2: Double,
    val bandCounts: Map<DeltaCompactBand, Int>
)

class DeltaFormStatsHost {

    // 汇总入口：逐条分辨成功/失败，成功样本再落紧凑度档位。
    fun summarize(results: List<DeltaFormResult>): DeltaFormStats {
        if (results.isEmpty()) {
            return emptyStats()
        }

        var success = 0
        var failure = 0
        var compactSum = 0.0
        var maxArea = 0.0
        val bands = HashMap<DeltaCompactBand, Int>()

        for (result in results) {
            when (result) {
                is DeltaFormResult.Success -> {
                    success += 1
                    compactSum += result.value.compactness
                    if (result.value.areaDeg2 > maxArea) {
                        maxArea = result.value.areaDeg2
                    }
                    val band = DeltaCompactBand.of(result.value.compactness)
                    bands[band] = (bands[band] ?: 0) + 1
                }
                is DeltaFormResult.Failure -> {
                    failure += 1
                }
            }
        }

        val avg = if (success == 0) 0.0 else compactSum / success
        return DeltaFormStats(
            total = results.size,
            successCount = success,
            failureCount = failure,
            avgCompactness = avg,
            maxAreaDeg2 = maxArea,
            bandCounts = bands.toMap()
        )
    }

    // 取最大面积轮廓的成功结果；失败样本不参与挑取，找不到返回 null 由调用方兜底。
    fun largestArea(results: List<DeltaFormResult>): DeltaFormSuccess? {
        var best: DeltaFormSuccess? = null
        for (result in results) {
            if (result is DeltaFormResult.Success) {
                if (best == null || result.value.areaDeg2 > best.areaDeg2) {
                    best = result.value
                }
            }
        }
        return best
    }

    // 按错误码分组：便于注记层统计是脏坐标多还是退化多，决定下一轮清洗方向。
    fun groupByError(results: List<DeltaFormResult>): Map<DeltaFormError, Int> {
        val groups = HashMap<DeltaFormError, Int>()
        for (result in results) {
            if (result is DeltaFormResult.Failure) {
                groups[result.code] = (groups[result.code] ?: 0) + 1
            }
        }
        return groups.toMap()
    }

    // 空批次确定对象：计数全零、档位空表，下游遍历不会踩空。
    private fun emptyStats(): DeltaFormStats {
        return DeltaFormStats(
            total = 0,
            successCount = 0,
            failureCount = 0,
            avgCompactness = 0.0,
            maxAreaDeg2 = 0.0,
            bandCounts = emptyMap()
        )
    }

    // 成功率：失败占比过高时地图层应提示数据质量差，而不是照常绘制。
    fun successRate(stats: DeltaFormStats): Double {
        if (stats.total == 0) return 0.0
        return stats.successCount.toDouble() / stats.total
    }

    // 某档位是否有样本；注记层据此决定是否显示该档图例。
    fun hasBand(stats: DeltaFormStats, band: DeltaCompactBand): Boolean {
        return (stats.bandCounts[band] ?: 0) > 0
    }

    // 成功样本中的最小紧凑度；全失败批次返回 0，不抛空指针。
    fun minCompactness(results: List<DeltaFormResult>): Double {
        var min = Double.POSITIVE_INFINITY
        var found = false
        for (result in results) {
            if (result is DeltaFormResult.Success) {
                found = true
                if (result.value.compactness < min) min = result.value.compactness
            }
        }
        return if (found) min else 0.0
    }

    // 成功样本面积合计；供图层算轮廓覆盖总量，失败样本不计入面积。
    fun totalArea(results: List<DeltaFormResult>): Double {
        var sum = 0.0
        for (result in results) {
            if (result is DeltaFormResult.Success) {
                sum += result.value.areaDeg2
            }
        }
        return sum
    }

    // 失败占比：高于阈值时提示先清洗轮廓再渲染；分母为零返回 0。
    fun failureRatio(results: List<DeltaFormResult>): Double {
        if (results.isEmpty()) return 0.0
        var fail = 0
        for (result in results) {
            if (result is DeltaFormResult.Failure) fail += 1
        }
        return fail.toDouble() / results.size
    }

    // 有样本的档位文案列表面向图例；按枚举顺序输出，空档跳过。
    // 为什么固定枚举顺序：图例排列稳定，不会因本次命中档位不同而左右抖动。
    fun activeBandLabels(stats: DeltaFormStats): List<String> {
        val out = ArrayList<String>()
        for (band in DeltaCompactBand.values()) {
            if ((stats.bandCounts[band] ?: 0) > 0) {
                out.add(band.label)
            }
        }
        return out
    }
}
