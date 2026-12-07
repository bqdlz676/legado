package io.legado.app.core.host.wheelthrowstep

/**
 * 拉坯分阶累计统计：五阶各自计数、失败计数与最近落阶标签。
 * 不可变 data class：每次落阶返回新实例，界面持有的旧快照不被改写。
 */
data class WheelthrowstepStats(
    val kneadCount: Int,
    val throwCount: Int,
    val trimCount: Int,
    val glazeCount: Int,
    val loadCount: Int,
    val invalidCount: Int,
    val lastStageLabel: String,
    val lastBandLabel: String
) {
    /** 快照即自身。 */
    fun snapshot(): WheelthrowstepStats = this

    /** 已落阶条次：五阶计数之和。 */
    val assignedCount: Int
        get() = kneadCount + throwCount + trimCount + glazeCount + loadCount

    /** 累计条次：落阶与失败之和。 */
    val totalCount: Int
        get() = assignedCount + invalidCount

    /** 落阶成功率：无样本返回零，避免除零。 */
    val assignedRatio: Double
        get() = if (totalCount == 0) 0.0 else assignedCount.toDouble() / totalCount

    /** 是否已有落阶记录：界面据此决定是否展示最近工序。 */
    val hasAssigned: Boolean
        get() = assignedCount > 0

    /** 是否存在失败落阶：供异常提示角标点亮。 */
    val hasInvalid: Boolean
        get() = invalidCount > 0

    /** 揉泥阶占已落阶比例。 */
    val kneadRatio: Double
        get() = stageRatio(kneadCount)

    /** 拉坯阶占已落阶比例。 */
    val throwRatio: Double
        get() = stageRatio(throwCount)

    /** 修坯阶占已落阶比例。 */
    val trimRatio: Double
        get() = stageRatio(trimCount)

    /** 施釉阶占已落阶比例。 */
    val glazeRatio: Double
        get() = stageRatio(glazeCount)

    /** 装窑阶占已落阶比例。 */
    val loadRatio: Double
        get() = stageRatio(loadCount)

    /** 单阶占比公共算法：无落阶样本返回零，避免除零。 */
    private fun stageRatio(count: Int): Double =
        if (assignedCount == 0) 0.0 else count.toDouble() / assignedCount

    /** 按结果所属阶累加对应计数，并刷新最近标签。 */
    fun recordAssigned(result: WheelthrowstepResult): WheelthrowstepStats {
        val bandLabel = result.band?.label ?: "无档"
        return when (result.stage) {
            WheelthrowStage.KNEAD -> copy(
                kneadCount = kneadCount + 1,
                lastStageLabel = result.stage.label,
                lastBandLabel = bandLabel
            )
            WheelthrowStage.THROW -> copy(
                throwCount = throwCount + 1,
                lastStageLabel = result.stage.label,
                lastBandLabel = bandLabel
            )
            WheelthrowStage.TRIM -> copy(
                trimCount = trimCount + 1,
                lastStageLabel = result.stage.label,
                lastBandLabel = bandLabel
            )
            WheelthrowStage.GLAZE -> copy(
                glazeCount = glazeCount + 1,
                lastStageLabel = result.stage.label,
                lastBandLabel = bandLabel
            )
            WheelthrowStage.LOAD -> copy(
                loadCount = loadCount + 1,
                lastStageLabel = result.stage.label,
                lastBandLabel = bandLabel
            )
        }
    }

    /** 累加一次失败落阶：只计失败数，最近标签保留上一次成功值。 */
    fun recordInvalid(): WheelthrowstepStats = copy(invalidCount = invalidCount + 1)

    companion object {
        /** 空统计：计数为零，标签为空串。 */
        val Empty = WheelthrowstepStats(
            kneadCount = 0,
            throwCount = 0,
            trimCount = 0,
            glazeCount = 0,
            loadCount = 0,
            invalidCount = 0,
            lastStageLabel = "",
            lastBandLabel = ""
        )
    }
}
