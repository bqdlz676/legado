package io.legado.app.core.host.goalday

/** 当日阅读目标模型：纯 JVM 整数计算，时间基准由 nowMs 入参带入，不引系统钟。 */

/**
 * 当日输入：已读字数、已读分钟数、字数目标、分钟目标。
 * 四个字段均约定为非负整数；负数由 Host 判非法，不进快照。
 */
data class DayInput(
    val readWords: Int,
    val readMinutes: Int,
    val goalWords: Int,
    val goalMinutes: Int,
)

/**
 * 当日只读快照。
 *
 * @param ratePerMille 完成率千分比，1000 即满目标，区间钳制在 0–2000
 * @param met 是否达标：对应口径读数达到目标
 * @param remainingWords 字数缺口；已读超目标归 0
 * @param remainingMinutes 分钟缺口；已读超目标归 0
 */
data class DayState(
    val readWords: Int,
    val readMinutes: Int,
    val goalWords: Int,
    val goalMinutes: Int,
    val ratePerMille: Int,
    val met: Boolean,
    val remainingWords: Int,
    val remainingMinutes: Int,
)

/** 宿主四态：Ready 口径就绪；Degraded 含被钳制的越界完成率；Empty 目标全零；Failed 全非法。 */
sealed interface DayStage {

    data object Ready : DayStage

    data object Degraded : DayStage

    data object Empty : DayStage

    data object Failed : DayStage
}

/** 判定标记：Ok 干净计算；Degraded 完成率越界被钳；Invalid 含负数；EmptySource 目标全零。 */
enum class DayMark {

    Ok,
    Degraded,
    Invalid,
    EmptySource,
}

/** 事件封闭集合；nowMs 为调用方给定的时间基准，宿主不自取时钟、不做日期换算。 */
sealed interface DayEvent {

    /** 写入当日读数与目标，替换内部全量。 */
    data class DataReady(
        val input: DayInput,
    ) : DayEvent

    /** 以 nowMs 为基准重算当日快照。 */
    data class Compile(
        val nowMs: Long,
    ) : DayEvent

    /** 复位：清空输入与快照；累计统计不清零。 */
    data object Reset : DayEvent
}

/** 回执：快照 + 标记 + 可读原因；正常通过原因给空串，无 null 兜底。 */
data class DayResult(
    val state: DayState,
    val mark: DayMark,
    val reason: String,
)
