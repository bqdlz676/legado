package io.legado.app.core.host.steamerbasketform

// 统计件：data class 承载累计口径，snapshot() 出快照；companion 给 Empty 初始值。

/** 形制统计快照：有效/非法件数、累计篾长与通量、峰值篾长与通量、平均通量、最近错误码。 */
data class FormStats(
    val readyCount: Int,
    val invalidCount: Int,
    val totalBamboo: Double,
    val totalFlux: Double,
    val avgFlux: Double,
    val maxBamboo: Double,
    val maxFlux: Double,
    val lastErrorCode: String?,
) {
    /** 出当前快照：字段即口径本身，不再做二次加工，保证统计可逐字回算。 */
    fun snapshot(): FormStats = this

    companion object {
        /** 空态统计：全零、错误码为空，作为累计起点。 */
        val Empty: FormStats = FormStats(
            readyCount = 0,
            invalidCount = 0,
            totalBamboo = 0.0,
            totalFlux = 0.0,
            avgFlux = 0.0,
            maxBamboo = 0.0,
            maxFlux = 0.0,
            lastErrorCode = null,
        )
    }
}

/** 统计累计器：逐条记录结果，更新计数与累计值；非法项不计入篾长与通量均值。 */
class FormStatsAccumulator(private var stats: FormStats = FormStats.Empty) {

    /** 记录一条形制结果；Ready 累加篾长与通量并刷新均值与峰值，Invalid 只记错误码。 */
    fun record(result: FormResult): FormStats {
        stats = when (result) {
            is FormResult.Ready -> {
                val newReady = stats.readyCount + 1
                val newBamboo = stats.totalBamboo + result.bambooTotal
                val newFlux = stats.totalFlux + result.steamFlux
                // 均值按当前有效件数重算，避免累计通量与件数不一致导致漂移。
                val newAvg = newFlux / newReady
                // 峰值取累计以来最大值；空态起点为 0，Ready 指标恒为正，可直接比较。
                val newMaxBamboo = maxOf(stats.maxBamboo, result.bambooTotal)
                val newMaxFlux = maxOf(stats.maxFlux, result.steamFlux)
                stats.copy(
                    readyCount = newReady,
                    invalidCount = stats.invalidCount,
                    totalBamboo = newBamboo,
                    totalFlux = newFlux,
                    avgFlux = newAvg,
                    maxBamboo = newMaxBamboo,
                    maxFlux = newMaxFlux,
                    lastErrorCode = null,
                )
            }
            is FormResult.Invalid -> stats.copy(
                readyCount = stats.readyCount,
                invalidCount = stats.invalidCount + 1,
                totalBamboo = stats.totalBamboo,
                totalFlux = stats.totalFlux,
                avgFlux = stats.avgFlux,
                maxBamboo = stats.maxBamboo,
                maxFlux = stats.maxFlux,
                lastErrorCode = result.errorCode.code,
            )
        }
        return stats
    }

    /** 批量记录：逐条复用 record，保持单条口径一致。 */
    fun recordAll(results: List<FormResult>): FormStats {
        results.forEach { record(it) }
        return stats
    }

    /** 取当前快照。 */
    fun snapshot(): FormStats = stats.snapshot()

    /** 复位到 Empty；便于一轮批次结束后重新累计。 */
    fun reset(): FormStats {
        stats = FormStats.Empty
        return stats
    }

    /** 有效率：Ready 件数占累计总数的比例；无记录时记 0，分母先判零避免除零。 */
    fun readyRatio(): Double {
        val total = stats.readyCount + stats.invalidCount
        return if (total == 0) 0.0 else stats.readyCount.toDouble() / total
    }
}
