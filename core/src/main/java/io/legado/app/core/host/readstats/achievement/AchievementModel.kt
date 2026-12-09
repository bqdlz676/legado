package io.legado.app.core.host.readstats.achievement

/**
 * 成就判定契约（achievement）：按累计阅读分钟数分档，给出已达 / 未达结论，并收口空进度、非法进度两类边界。
 * 为什么单包定契约：档位门槛与判定口径在一处约束，壳层只按结论取勋章等级与进度提示。
 * 纯度约束：进度数值全部来自入参，本包不读系统钟、不碰 IO、不引协程/日志/随机；同一入参反复判定结论恒定。
 */

/**
 * 成就档位：按累计阅读分钟数递增，门槛即解锁所需分钟数。
 * 为什么阈值放进枚举：档位与门槛一一对应，新增档位只补枚举，判定逻辑不复制字面量。
 */
enum class AchievementTier(
    /** 解锁该档所需累计阅读分钟数。 */
    val thresholdMinutes: Long,
    /** 档位展示名。 */
    val label: String,
) {
    /** 初读：累计 60 分钟解锁。 */
    NOVICE(60L, "初读"),

    /** 熟读：累计 300 分钟解锁。 */
    FAMILIAR(300L, "熟读"),

    /** 通览：累计 1200 分钟解锁。 */
    READER(1200L, "通览"),

    /** 博览：累计 3600 分钟解锁。 */
    SCHOLAR(3600L, "博览"),
}

/**
 * 成就结论封闭集合：已达 [TierUnlocked] / 未达 [TierNotReached]；边界 [EmptyProgress] / [InvalidProgress]，各带 reason。
 * 为什么用 sealed：结论只有这几种合法取值，收口在编译期，上层不可能拼出第四个结论类型。
 */
sealed interface AchievementVerdict {
    /** 结论说明：边界态必须写明成因，供提示与留痕。 */
    val reason: String

    /** 已达档位：累计进度达到某档门槛。 */
    data class TierUnlocked(
        /** 已解锁的最高档位。 */
        val tier: AchievementTier,
        /** 累计阅读分钟数（原值透传）。 */
        val minutes: Long,
        /** 累计读完章节数。 */
        val chapters: Int,
        /** 连续阅读天数。 */
        val streakDays: Int,
        override val reason: String,
    ) : AchievementVerdict

    /** 未达下一档：尚未跨过第一档门槛，给出距下一档还差的分钟数。 */
    data class TierNotReached(
        /** 尚未达到的下一档。 */
        val nextTier: AchievementTier,
        /** 累计阅读分钟数（原值透传）。 */
        val minutes: Long,
        /** 距下一档还差的分钟数，恒为正。 */
        val remainingMinutes: Long,
        override val reason: String,
    ) : AchievementVerdict

    /** 空进度：分钟、章节、连续天数全为零，尚未开始阅读。 */
    data class EmptyProgress(
        override val reason: String,
    ) : AchievementVerdict

    /** 非法进度：出现负进度等无法比较的入参。 */
    data class InvalidProgress(
        override val reason: String,
    ) : AchievementVerdict
}
