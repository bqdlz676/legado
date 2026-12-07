package io.legado.app.core.host.goalweek

/** 七日阅读汇总模型：纯 JVM 整数计算，dayIndex 与读取量均为入参。 */

/** 单日读取条目：dayIndex 为天序号，amount 为当日阅读量（字数或分钟，口径由外层约定）。 */
data class WeekEntry(
    val dayIndex: Int,
    val amount: Int,
)

/**
 * 周汇总只读快照。
 *
 * @param ratePerMille 周完成率千分比，1000 即满目标，钳制在 0–2000
 * @param bestDayIndex 最佳日序号；无记录为 -1
 * @param bestAmount 最佳日读取量；无记录为 0
 * @param gapDays 未达日均配额的天序号列表，按序号升序
 * @param dayCount 去重后的天数
 */
data class WeekState(
    val totalAmount: Int,
    val weeklyGoal: Int,
    val ratePerMille: Int,
    val bestDayIndex: Int,
    val bestAmount: Int,
    val gapDays: List<Int>,
    val dayCount: Int,
)

/** 宿主四态：Ready 汇总就绪；Degraded 含重复记录或完成率越界；Empty 无源或目标零；Failed 全非法。 */
sealed interface WeekStage {

    data object Ready : WeekStage

    data object Degraded : WeekStage

    data object Empty : WeekStage

    data object Failed : WeekStage
}

/** 判定标记：Ok 干净；Degraded 重复记录或越界钳制；Invalid 含负数；EmptySource 无源或目标零。 */
enum class WeekMark {

    Ok,
    Degraded,
    Invalid,
    EmptySource,
}

/** 事件封闭集合；nowMs 为调用方给定的时间基准，宿主不自取时钟。 */
sealed interface WeekEvent {

    /** 写入七日条目与周目标，替换内部全量。 */
    data class DataReady(
        val entries: List<WeekEntry>,
        val weeklyGoal: Int,
    ) : WeekEvent

    /** 以 nowMs 为基准重算周汇总。 */
    data class Compile(
        val nowMs: Long,
    ) : WeekEvent

    /** 复位：清空条目与快照；累计统计不清零。 */
    data object Reset : WeekEvent
}

/** 回执：快照 + 标记 + 可读原因；正常通过原因给空串，无 null 兜底。 */
data class WeekResult(
    val state: WeekState,
    val mark: WeekMark,
    val reason: String,
)
