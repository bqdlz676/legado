package io.legado.app.core.host.sampanstep

// 航速批次统计：把一段航路里的多条航速采样汇总，供航路层画速度分区概览。
// 设计上只做只读聚合，不修改原始结果；空批次也返回确定对象，不抛空指针。
data class SampanStepStats(
    val total: Int,
    val successCount: Int,
    val failureCount: Int,
    val bandCounts: Map<SampanStepBand, Int>,
    val fastestSpeed: Double,
    val slowestSpeed: Double,
    val avgSpeed: Double
)

class SampanStepStatsHost {

    // 汇总入口：逐条分辨成功/失败，成功样本再落档并累加速长。
    fun summarize(results: List<SampanStepResult>): SampanStepStats {
        if (results.isEmpty()) return emptyStats()

        var success = 0
        var failure = 0
        var speedSum = 0.0
        var fastest = Double.NEGATIVE_INFINITY
        var slowest = Double.POSITIVE_INFINITY
        val bands = HashMap<SampanStepBand, Int>()

        for (result in results) {
            when (result) {
                is SampanStepResult.Success -> {
                    success += 1
                    speedSum += result.value.speed
                    if (result.value.speed > fastest) fastest = result.value.speed
                    if (result.value.speed < slowest) slowest = result.value.speed
                    val band = result.value.band
                    bands[band] = (bands[band] ?: 0) + 1
                }
                is SampanStepResult.Failure -> {
                    failure += 1
                }
            }
        }

        return SampanStepStats(
            total = results.size,
            successCount = success,
            failureCount = failure,
            bandCounts = bands.toMap(),
            fastestSpeed = if (success == 0) 0.0 else fastest,
            slowestSpeed = if (success == 0) 0.0 else slowest,
            avgSpeed = if (success == 0) 0.0 else speedSum / success
        )
    }

    // 按档位分组计数：便于航路层看慢档多还是快档多，决定下一程的船型调度。
    fun groupBand(results: List<SampanStepResult>): Map<SampanStepBand, Int> {
        val groups = HashMap<SampanStepBand, Int>()
        for (result in results) {
            if (result is SampanStepResult.Success) {
                val band = result.value.band
                groups[band] = (groups[band] ?: 0) + 1
            }
        }
        return groups.toMap()
    }

    // 踩边界样本数：边界样本归属临界，单独计数供注记层复核等值归属是否符合预期。
    fun boundaryCount(results: List<SampanStepResult>): Int {
        var count = 0
        for (result in results) {
            if (result is SampanStepResult.Success) {
                for (band in SampanStepBand.values()) {
                    if (result.value.speed == band.lower) {
                        count += 1
                        break
                    }
                }
            }
        }
        return count
    }

    // 按错误码分组：区分 NaN、无穷、负速各占多少，定位上游里程采集问题。
    fun groupByError(results: List<SampanStepResult>): Map<SampanStepError, Int> {
        val groups = HashMap<SampanStepError, Int>()
        for (result in results) {
            if (result is SampanStepResult.Failure) {
                groups[result.code] = (groups[result.code] ?: 0) + 1
            }
        }
        return groups.toMap()
    }

    // 航速极差：最快与最慢之差，过大说明航程内船型或水流差异显著。
    fun speedSpread(stats: SampanStepStats): Double {
        if (stats.successCount == 0) return 0.0
        return stats.fastestSpeed - stats.slowestSpeed
    }

    // 有样本的档位文案列表面向图例；按枚举顺序输出，空档跳过。
    fun activeBandLabels(stats: SampanStepStats): List<String> {
        val out = ArrayList<String>()
        for (band in SampanStepBand.values()) {
            if ((stats.bandCounts[band] ?: 0) > 0) {
                out.add(band.label)
            }
        }
        return out
    }

    // 主导档位：样本数最多的一档；并列时按枚举顺序取靠前档，结果确定可复现。
    fun dominantBand(stats: SampanStepStats): SampanStepBand? {
        var best: SampanStepBand? = null
        var bestCount = 0
        for (band in SampanStepBand.values()) {
            val count = stats.bandCounts[band] ?: 0
            if (count > bestCount) {
                best = band
                bestCount = count
            }
        }
        return best
    }

    // 快档占比：驰与奔合计占成功样本比例，过高说明航程多在全速行进。
    fun fastRatio(stats: SampanStepStats): Double {
        if (stats.successCount == 0) return 0.0
        val fast = (stats.bandCounts[SampanStepBand.FLY] ?: 0) +
            (stats.bandCounts[SampanStepBand.RUN] ?: 0)
        return fast.toDouble() / stats.successCount
    }

    // 慢档占比：泊与摇合计占比，过高说明航道拥堵或船只多在停泊。
    fun slowRatio(stats: SampanStepStats): Double {
        if (stats.successCount == 0) return 0.0
        val slow = (stats.bandCounts[SampanStepBand.BERTH] ?: 0) +
            (stats.bandCounts[SampanStepBand.ROCK] ?: 0)
        return slow.toDouble() / stats.successCount
    }

    // 指定档位的平均航速：该档无样本返回 0，供分档速度对比图取数。
    fun averageSpeedForBand(results: List<SampanStepResult>, band: SampanStepBand): Double {
        var sum = 0.0
        var count = 0
        for (result in results) {
            if (result is SampanStepResult.Success && result.value.band == band) {
                sum += result.value.speed
                count += 1
            }
        }
        return if (count == 0) 0.0 else sum / count
    }

    // 相邻采样间的换档次数：次数多说明航速起伏大，航路图上需加密速度标注。
    fun transitionCount(results: List<SampanStepResult>): Int {
        var transitions = 0
        var previous: SampanStepBand? = null
        for (result in results) {
            if (result is SampanStepResult.Success) {
                val current = result.value.band
                if (previous != null && previous != current) transitions += 1
                previous = current
            }
        }
        return transitions
    }

    // 拥堵标记：慢档占比超过阈值即判拥堵，调度层应考虑分流或等候泊位。
    fun isCongested(stats: SampanStepStats, threshold: Double): Boolean {
        return slowRatio(stats) > threshold
    }

    // 空批次确定对象：计数全零、档位空表，下游遍历不会踩空。
    private fun emptyStats(): SampanStepStats {
        return SampanStepStats(
            total = 0,
            successCount = 0,
            failureCount = 0,
            bandCounts = emptyMap(),
            fastestSpeed = 0.0,
            slowestSpeed = 0.0,
            avgSpeed = 0.0
        )
    }
}
