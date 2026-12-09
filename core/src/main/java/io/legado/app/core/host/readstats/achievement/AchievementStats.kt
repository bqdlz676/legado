package io.legado.app.core.host.readstats.achievement

/**
 * 成就批次统计：汇总一批判定结论的档位分布与解锁占比。
 * 为什么统计独立成类：Host 只做单条判档，批次口径（各档计数、解锁率、空/非法占比）在此集中约束。
 * 适用条件：空列表返回零值统计，禁止除零、禁止抛异常。
 */
class AchievementStats {

    /** 批次汇总记录：各档位计数与结论类型分布。 */
    data class AchievementSummary(
        val total: Int,
        val unlocked: Int,
        val notReached: Int,
        val empty: Int,
        val invalid: Int,
        val unlockedRate: Double,
        val tierDistribution: Map<String, Int>,
    )

    /**
     * 汇总一批判定结论。
     * 为什么解锁率分母为总条数：未解锁占比是整体阅读参与度的直接信号，不能只在已解锁内部算。
     */
    fun summarize(results: List<AchievementVerdict>): AchievementSummary {
        var unlocked = 0
        var notReached = 0
        var empty = 0
        var invalid = 0
        results.forEach { verdict ->
            when (verdict) {
                is AchievementVerdict.TierUnlocked -> unlocked += 1
                is AchievementVerdict.TierNotReached -> notReached += 1
                is AchievementVerdict.EmptyProgress -> empty += 1
                is AchievementVerdict.InvalidProgress -> invalid += 1
            }
        }
        val rate = if (results.isEmpty()) 0.0 else unlocked.toDouble() / results.size
        val tierDistribution = results.mapNotNull { (it as? AchievementVerdict.TierUnlocked)?.tier?.label }
            .groupingBy { it }.eachCount()
        return AchievementSummary(
            total = results.size,
            unlocked = unlocked,
            notReached = notReached,
            empty = empty,
            invalid = invalid,
            unlockedRate = rate,
            tierDistribution = tierDistribution,
        )
    }

    /** 统计指定档位的解锁条数：验收要核对四档是否都被触发过。 */
    fun countTier(results: List<AchievementVerdict>, tier: AchievementTier): Int =
        results.count { it is AchievementVerdict.TierUnlocked && it.tier == tier }

    /** 空进度条目数：尚未开始阅读的条目合计。 */
    fun emptyCount(results: List<AchievementVerdict>): Int =
        results.count { it is AchievementVerdict.EmptyProgress }

    /** 是否出现过任一非法进度：供质检判断批次要不要回看采集。 */
    fun hasAnyInvalid(results: List<AchievementVerdict>): Boolean =
        results.any { it is AchievementVerdict.InvalidProgress }

    /** 已解锁条目平均分钟数：仅统计已解锁结论，空列表返回 0.0。 */
    fun averageMinutesUnlocked(results: List<AchievementVerdict>): Double {
        val unlocked = results.filterIsInstance<AchievementVerdict.TierUnlocked>()
        if (unlocked.isEmpty()) return 0.0
        return unlocked.sumOf { it.minutes }.toDouble() / unlocked.size
    }

    /** 未达档条目的平均剩余缺口：供评估距下一档的普遍距离；空列表返回 0.0。 */
    fun averageRemaining(results: List<AchievementVerdict>): Double {
        val notReached = results.filterIsInstance<AchievementVerdict.TierNotReached>()
        if (notReached.isEmpty()) return 0.0
        return notReached.sumOf { it.remainingMinutes }.toDouble() / notReached.size
    }
}
