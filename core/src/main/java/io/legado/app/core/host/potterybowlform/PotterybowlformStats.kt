package io.legado.app.core.host.potterybowlform

/**
 * 陶碗形制累计统计：成功/失败计数与最近一次换算指标。
 * 为什么用不可变 data class：宿主每来一条结果就返回新统计实例，避免界面持有的旧快照被后台改写。
 */
data class PotterybowlformStats(
    val readyCount: Int,
    val invalidCount: Int,
    val lastCircumferenceMm: Double,
    val lastVolumeMl: Double,
    val lastClayGram: Double
) {
    /** 快照即自身：调用方拿到的是当前不可变副本，后续累计不会回写本实例。 */
    fun snapshot(): PotterybowlformStats = this

    /** 累计条次：成功与失败之和，供进度展示与异常率推算。 */
    val totalCount: Int
        get() = readyCount + invalidCount

    /** 是否已有成功记录：界面据此决定是否展示最近指标。 */
    val hasReady: Boolean
        get() = readyCount > 0

    /** 成功率：无样本时返回零，避免除零；有样本时为成功条次占比。 */
    val successRatio: Double
        get() = if (totalCount == 0) 0.0 else readyCount.toDouble() / totalCount

    /** 最近一次备料的泥料占用比：与 Metrics.clayPerMl 同源，供统计曲线直接取数。 */
    val lastClayPerMl: Double
        get() = if (lastVolumeMl > 0.0) lastClayGram / lastVolumeMl else 0.0

    /** 累加一次成功换算：计数加一，最近指标刷新为本条结果。 */
    fun recordReady(metrics: PotterybowlformMetrics): PotterybowlformStats = copy(
        readyCount = readyCount + 1,
        lastCircumferenceMm = metrics.rimCircumferenceMm,
        lastVolumeMl = metrics.cavityVolumeMl,
        lastClayGram = metrics.clayNeededGram
    )

    /** 累加一次失败换算：只计失败数，最近指标保留上一次成功值，不被错误输入清零。 */
    fun recordInvalid(): PotterybowlformStats = copy(invalidCount = invalidCount + 1)

    companion object {
        /** 空统计：计数为零，指标为零值；宿主复位与初始状态共用这一份。 */
        val Empty = PotterybowlformStats(
            readyCount = 0,
            invalidCount = 0,
            lastCircumferenceMm = 0.0,
            lastVolumeMl = 0.0,
            lastClayGram = 0.0
        )
    }
}
