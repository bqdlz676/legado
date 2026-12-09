package io.legado.app.core.host.readstats.snapshot

import io.legado.app.core.host.readstats.session.ReadingSegment

/**
 * 快照批次统计：汇总一批快照结果的类型分布与聚合均值。
 * 为什么统计独立成类：Host 只做单串聚合，批次口径（各型计数、平均速度、空/非法占比）在此集中约束。
 * 适用条件：空列表返回零值统计，禁止除零、禁止抛异常。
 */
class SnapshotStats {

    /** 批次汇总记录：各型快照计数与平均速度。 */
    data class SnapshotSummary(
        val total: Int,
        val ready: Int,
        val empty: Int,
        val zeroDuration: Int,
        val invalid: Int,
        val averageCharsPerMin: Double,
        val readyRate: Double,
    )

    /**
     * 汇总一批快照结果。
     * 为什么平均速度只取正常快照：零时长与非法记录没有可信速度，混入均值会拉偏口径。
     */
    fun summarize(results: List<SnapshotResult>): SnapshotSummary {
        val host = SnapshotHost()
        var ready = 0
        var empty = 0
        var zeroDuration = 0
        var invalid = 0
        var speedSum = 0.0
        results.forEach { result ->
            when (result) {
                is SnapshotResult.ReadySnapshot -> {
                    ready += 1
                    speedSum += result.charsPerMin
                }
                is SnapshotResult.EmptySnapshot -> empty += 1
                is SnapshotResult.ZeroDurationSnapshot -> zeroDuration += 1
                is SnapshotResult.InvalidSnapshot -> invalid += 1
            }
        }
        val averageSpeed = if (ready == 0) 0.0 else speedSum / ready
        val readyRate = if (results.isEmpty()) 0.0 else ready.toDouble() / results.size
        return SnapshotSummary(
            total = results.size,
            ready = ready,
            empty = empty,
            zeroDuration = zeroDuration,
            invalid = invalid,
            averageCharsPerMin = averageSpeed,
            readyRate = readyRate,
        )
    }

    /** 统计指定类型的快照条数：验收要核对三类边界是否都被触发过。 */
    fun countByType(results: List<SnapshotResult>, match: (SnapshotResult) -> Boolean): Int =
        results.count(match)

    /** 是否出现过任一非法记录：供质检判断批次要不要回看采集。 */
    fun hasAnyInvalid(results: List<SnapshotResult>): Boolean =
        results.any { it is SnapshotResult.InvalidSnapshot }

    /** 批次累计字数：仅统计正常快照，空列表为 0。 */
    fun totalChars(results: List<SnapshotResult>): Int =
        results.filterIsInstance<SnapshotResult.ReadySnapshot>().sumOf { it.totalChars }

    /** 把一串段直接聚合成快照并取分钟数：供卡片快速取数。 */
    fun minutesOfSegments(segments: List<ReadingSegment>, nowMs: Long): Double {
        val host = SnapshotHost()
        return host.minutesOf(host.snapshot(segments, nowMs))
    }
}
