package io.legado.app.core.host.readstats.achievement

/**
 * 成就判定器（纯 JVM，可单测）。
 * 判定口径：负进度最先拦截；全零归空进度；再按分钟数取最高达标档；未达第一档给剩余分钟数。
 * 为什么固定短路顺序：非法值无可比性必须最先挡；空进度与未达是两类提示，不能混在一档里。
 */
class AchievementHost {

    /**
     * 判定一次累计进度对应的成就结论。
     * 适用条件：分钟、章节、连续天数任意取值；nowMs 仅入参透传，不取系统时钟；结果恒非空、不抛异常。
     */
    fun evaluate(minutes: Long, chapters: Int, streakDays: Int, nowMs: Long): AchievementVerdict {
        if (minutes < 0 || chapters < 0 || streakDays < 0) {
            // 负进度：比较基准被破坏，无法判档，按非法进度兜底。
            return AchievementVerdict.InvalidProgress(
                "存在负进度（分钟 $minutes / 章节 $chapters / 连续 $streakDays 天），成就无法比较"
            )
        }
        if (minutes == 0L && chapters == 0 && streakDays == 0) {
            // 空进度：尚未开始阅读，不展示任何档位勋章。
            return AchievementVerdict.EmptyProgress("阅读进度为空，开始阅读后解锁成就")
        }
        val tier = unlockedTier(minutes)
        return if (tier == null) {
            // 未达第一档：给出距初读还差的分钟数，作为可继续的出口。
            val next = AchievementTier.NOVICE
            AchievementVerdict.TierNotReached(
                nextTier = next,
                minutes = minutes,
                remainingMinutes = next.thresholdMinutes - minutes,
                reason = "累计 ${minutes} 分钟未达「${next.label}」，还差 ${next.thresholdMinutes - minutes} 分钟"
            )
        } else {
            AchievementVerdict.TierUnlocked(
                tier = tier,
                minutes = minutes,
                chapters = chapters,
                streakDays = streakDays,
                reason = "已解锁「${tier.label}」，累计 ${minutes} 分钟"
            )
        }
    }

    /**
     * 取累计分钟数达到的最高档位；未达第一档返回 null。
     * 为什么从高到低不必：枚举阈值递增，遍历取最后一个达标档即最高档。
     */
    private fun unlockedTier(minutes: Long): AchievementTier? {
        var best: AchievementTier? = null
        for (tier in AchievementTier.entries) {
            if (minutes >= tier.thresholdMinutes) best = tier
        }
        return best
    }

    /** 是否已解锁任意档位：供列表快速筛出有勋章的条目。 */
    fun isUnlocked(verdict: AchievementVerdict): Boolean =
        verdict is AchievementVerdict.TierUnlocked

    /** 距下一档剩余分钟数：已解锁或边界态返回 0，未达档返回缺口。 */
    fun remainingMinutesToNext(verdict: AchievementVerdict): Long =
        (verdict as? AchievementVerdict.TierNotReached)?.remainingMinutes ?: 0L
}
