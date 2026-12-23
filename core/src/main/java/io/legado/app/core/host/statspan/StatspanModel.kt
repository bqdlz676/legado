package io.legado.app.core.host.statspan

/** 时段聚合模型：纯 JVM 纯数据，天序号与窗口长度均为整数入参，不引系统钟、不引 java.time。 */

/** 单日阅读分钟记录；minutes 不得为负，负分钟由宿主剔除并降级。 */
data class SpanDay(
    val dayIndex: Int,
    val minutes: Int,
)

/** 窗口聚合结果：窗口内总分钟、活跃天数、日均分钟（整除）、峰值日序号；无源峰值为 -1。 */
data class SpanWindow(
    val windowDays: Int,
    val totalMinutes: Int,
    val activeDays: Int,
    val dailyAvg: Int,
    val peakDay: Int,
)

/** 宿主四态：Ready 窗口就绪；Degraded 含被跳过的非法记录；Empty 无源；Failed 全非法或窗口非法。 */
sealed interface SpanStage {

    data object Ready : SpanStage

    data object Degraded : SpanStage

    data object Empty : SpanStage

    data object Failed : SpanStage
}

/** 判定标记：Ok 干净聚合；Degraded 跳过非法；Invalid 全非法；EmptySource 无源；InvalidWindow 窗口长度非法。 */
enum class SpanMark {

    Ok,
    Degraded,
    Invalid,
    EmptySource,
    InvalidWindow,
}

/** 状态机输入事件封闭集合；时间基准由 nowDay 入参带入，宿主不自取时钟。 */
sealed interface SpanEvent {

    /** 源逐日分钟记录就绪，替换内部全量。 */
    data class DataReady(
        val days: List<SpanDay>,
    ) : SpanEvent

    /** 以 nowDay 为右端点，按 windowDays 天窗口聚合；窗口左闭右闭。 */
    data class Compile(
        val nowDay: Int,
        val windowDays: Int,
    ) : SpanEvent

    /** 复位：清空记录与窗口快照；累计统计不清零。 */
    data object Reset : SpanEvent
}

/** 聚合回执：当前窗口快照 + 判定标记 + 可读原因；原因非空，无原因给空串。 */
data class SpanResult(
    val window: SpanWindow,
    val mark: SpanMark,
    val reason: String,
)
