package io.legado.app.core.host.goalstreak

/** 连续打卡模型：纯 JVM 整数计算，天序号为入参，不引系统钟、不引 java.time。 */

/** 单日打卡条目：active 表示当天有阅读记录。 */
data class StreakEntry(
    val dayIndex: Int,
    val active: Boolean,
)

/**
 * 连击只读快照。
 *
 * @param currentStreak 以 nowDay 向前数的连续活跃天数
 * @param longestStreak 历史最长连续活跃段长度
 * @param breakDays 活跃首末日之间的非活跃天序号，升序
 * @param coveredDays 去重后的不同天数
 */
data class StreakState(
    val currentStreak: Int,
    val longestStreak: Int,
    val breakDays: List<Int>,
    val coveredDays: Int,
)

/** 宿主四态：Ready 连击就绪；Degraded 含被跳过的重复记录；Empty 无源；Failed 全非法。 */
sealed interface StreakStage {

    data object Ready : StreakStage

    data object Degraded : StreakStage

    data object Empty : StreakStage

    data object Failed : StreakStage
}

/** 判定标记：Ok 干净计算；Degraded 跳过重复；Invalid 全非法；EmptySource 无源。 */
enum class StreakMark {

    Ok,
    Degraded,
    Invalid,
    EmptySource,
}

/** 事件封闭集合；nowDay 为基准天序号，nowMs 为调用方给定的时间基准。 */
sealed interface StreakEvent {

    /** 写入逐日打卡标记，替换内部全量。 */
    data class DataReady(
        val entries: List<StreakEntry>,
    ) : StreakEvent

    /** 以 nowDay 为基准日计算当前连击与历史最长连击。 */
    data class Compile(
        val nowDay: Int,
        val nowMs: Long,
    ) : StreakEvent

    /** 复位：清空标记与快照；累计统计不清零。 */
    data object Reset : StreakEvent
}

/** 回执：快照 + 标记 + 可读原因；正常通过原因给空串，无 null 兜底。 */
data class StreakResult(
    val state: StreakState,
    val mark: StreakMark,
    val reason: String,
)
