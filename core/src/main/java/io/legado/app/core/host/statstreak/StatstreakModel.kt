package io.legado.app.core.host.statstreak

/** 连续天数模型：纯 JVM 纯数据，天序号为整数入参，不引系统钟、不引 java.time。 */

/** 单日阅读标记；active 表示当天有阅读。 */
data class StreakDay(
    val dayIndex: Int,
    val active: Boolean,
)

/** 连读快照：当前连读、历史最长连读、断档日序号列表、覆盖的不同天数。 */
data class StreakSnapshot(
    val currentStreak: Int,
    val longestStreak: Int,
    val breakDays: List<Int>,
    val coveredDays: Int,
)

/** 宿主四态：Ready 连读就绪；Degraded 含被跳过的重复记录；Empty 无源；Failed 全非法。 */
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

/** 状态机输入事件封闭集合；当前基准日由 nowDay 入参带入，宿主不自取时钟。 */
sealed interface StreakEvent {

    /** 源逐日标记就绪，替换内部全量。 */
    data class DataReady(
        val days: List<StreakDay>,
    ) : StreakEvent

    /** 以 nowDay 为基准日计算当前连读与历史最长连读。 */
    data class Compile(
        val nowDay: Int,
    ) : StreakEvent

    /** 复位：清空标记与快照；累计统计不清零。 */
    data object Reset : StreakEvent
}

/** 连读回执：当前快照 + 判定标记 + 可读原因；原因非空，无原因给空串。 */
data class StreakResult(
    val snapshot: StreakSnapshot,
    val mark: StreakMark,
    val reason: String,
)
