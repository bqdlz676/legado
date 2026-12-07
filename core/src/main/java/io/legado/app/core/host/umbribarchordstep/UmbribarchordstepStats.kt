package io.legado.app.core.host.umbribarchordstep

/**
 * 分阶统计快照。
 * perStage 下标 0–4 对应第 1–5 阶；minSpacing/maxSpacing/totalSpacing 只在成功样本上累计。
 * data class 自带 copy/equals/hashCode，不手写。
 */
data class StepStats(
    val samples: Int,
    val failCount: Int,
    val perStage: List<Int>,
    val minSpacing: Double,
    val maxSpacing: Double,
    val totalSpacing: Double,
) {
    /** 快照：当前对象即不可变快照，原样返回。 */
    fun snapshot(): StepStats = this

    /** 成功样本数：总数减失败数。 */
    val okCount: Int
        get() = samples - failCount

    /** 指定阶（从 1 起）的落阶次数，越界返回 0。 */
    fun countOf(stage: Int): Int =
        if (stage in 1..perStage.size) perStage[stage - 1] else 0

    /** 成功样本的平均间距：无成功样本记 0，避免除零。 */
    val averageSpacing: Double
        get() = if (okCount == 0) 0.0 else totalSpacing / okCount

    /** 间距极差：无成功样本记 0。 */
    val spacingRange: Double
        get() = if (okCount == 0) 0.0 else maxSpacing - minSpacing

    /** 指定阶落阶占成功样本的比例，无成功样本记 0。 */
    fun shareOf(stage: Int): Double =
        if (okCount == 0) 0.0 else countOf(stage).toDouble() / okCount

    /** 有样本落入的不同阶数。 */
    val distinctStages: Int
        get() = perStage.count { it > 0 }

    /** 成功样本是否集中在单一阶。 */
    val singleStage: Boolean
        get() = distinctStages <= 1

    /** 五阶落阶次数合计，应等于成功样本数。 */
    val totalPerStage: Int
        get() = perStage.sum()

    /** 失败样本占比：无样本记 0。 */
    val failRate: Double
        get() = if (samples == 0) 0.0 else failCount.toDouble() / samples

    /** 成功样本占比：无样本记 0。 */
    val okRate: Double
        get() = if (samples == 0) 0.0 else okCount.toDouble() / samples

    companion object {
        /** 空态缺省：五阶全零，间距记 0.0，禁止 null。 */
        val Empty = StepStats(0, 0, listOf(0, 0, 0, 0, 0), 0.0, 0.0, 0.0)
    }
}
