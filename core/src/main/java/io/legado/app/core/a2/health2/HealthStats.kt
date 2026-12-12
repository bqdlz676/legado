package io.legado.app.core.a2.health2

/**
 * 健康层统计快照。
 *
 * @param checks 裁决总次数
 * @param healthy 正常档次数
 * @param notice 提示档次数
 * @param degraded 降级档次数
 * @param critical 严重档次数
 * @param stuckWindows 判出的卡顿窗口次数
 * @param memorySamples 入账的内存样本数
 * @param invalidSamples 被拒收的非法内存样本数
 * @param avgMemoryRatio 平均内存占比；无样本记 0，不除零
 * @param levelDistribution 各分级次数，键为分级枚举名
 */
data class HealthStatsSnapshot(
    val checks: Int,
    val healthy: Int,
    val notice: Int,
    val degraded: Int,
    val critical: Int,
    val stuckWindows: Int,
    val memorySamples: Int,
    val invalidSamples: Int,
    val avgMemoryRatio: Double,
    val levelDistribution: Map<String, Int>,
) {
    /** 空基线：计数归零、均值 0，避免下游对空快照拆字段。 */
    companion object {
        val EMPTY = HealthStatsSnapshot(0, 0, 0, 0, 0, 0, 0, 0, 0.0, emptyMap())
    }
}

/**
 * 健康层统计记录仪；分级次数、卡顿窗口与内存样本分别留痕。
 *
 * 为什么计数放在记录仪而不是裁决件：裁决只回答单次分级，跨多次巡检的累计
 * 属于会话级状态，单列一件避免裁决件被统计职责污染。
 */
class HealthStatsRecorder {

    private var checks = 0
    private var healthy = 0
    private var notice = 0
    private var degraded = 0
    private var critical = 0
    private var stuckWindows = 0
    private var memorySamples = 0
    private var invalidSamples = 0
    private var ratioSum = 0.0
    private val levelCounts = mutableMapOf<String, Int>()

    /** 记一次裁决；按分级入账，连带累计卡顿窗口与内存占比。 */
    fun record(verdict: HealthVerdictResult, stuck: Boolean, memoryRatio: Double, memoryValid: Boolean) {
        checks++
        when (verdict.level) {
            HealthLevel.HEALTHY -> healthy++
            HealthLevel.NOTICE -> notice++
            HealthLevel.DEGRADED -> degraded++
            HealthLevel.CRITICAL -> critical++
        }
        levelCounts[verdict.level.name] = levelCounts.getOrDefault(verdict.level.name, 0) + 1
        if (stuck) stuckWindows++
        if (memoryValid) {
            memorySamples++
            ratioSum += HealthCheck.clampRatio(memoryRatio)
        } else {
            invalidSamples++
        }
    }

    /** 取当前快照；均值无样本记 0，不除零。 */
    fun snapshot(): HealthStatsSnapshot = HealthStatsSnapshot(
        checks = checks,
        healthy = healthy,
        notice = notice,
        degraded = degraded,
        critical = critical,
        stuckWindows = stuckWindows,
        memorySamples = memorySamples,
        invalidSamples = invalidSamples,
        avgMemoryRatio = if (memorySamples == 0) 0.0 else ratioSum / memorySamples,
        levelDistribution = levelCounts.toMap(),
    )
}
