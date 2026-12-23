package io.legado.app.core.host.statreport

/** 报告卡片模型：纯 JVM 纯数据，环比一律整数百分比，不引系统钟、不引 java.time。 */

/** 单项指标：metricId 限定 words / minutes / books；previous 为上期，current 为本期。 */
data class ReportMetric(
    val metricId: String,
    val previous: Int,
    val current: Int,
)

/** 趋势标记：Up 上升；Down 下降；Flat 持平；None 上期为零不可比。 */
enum class Trend {

    Up,
    Down,
    Flat,
    None,
}

/** 单项环比结果：整数百分比与趋势；上期为零时 percent 为 0、趋势为 None。 */
data class ReportDelta(
    val metricId: String,
    val previous: Int,
    val current: Int,
    val percent: Int,
    val trend: Trend,
)

/** 报告卡片：装配出的环比列表与有效指标数。 */
data class ReportCard(
    val deltas: List<ReportDelta>,
    val readyCount: Int,
)

/** 宿主四态：Ready 卡片就绪；Degraded 含被跳过的非法指标；Empty 无源；Failed 全非法。 */
sealed interface ReportStage {

    data object Ready : ReportStage

    data object Degraded : ReportStage

    data object Empty : ReportStage

    data object Failed : ReportStage
}

/** 判定标记：Ok 干净装配；Degraded 跳过非法；Invalid 全非法；EmptySource 无源。 */
enum class ReportMark {

    Ok,
    Degraded,
    Invalid,
    EmptySource,
}

/** 状态机输入事件封闭集合；不依赖外部时钟。 */
sealed interface ReportEvent {

    /** 源指标就绪，替换内部全量。 */
    data class DataReady(
        val metrics: List<ReportMetric>,
    ) : ReportEvent

    /** 按上期 vs 本期装配环比卡片。 */
    data object Assemble : ReportEvent

    /** 复位：清空指标与卡片；累计统计不清零。 */
    data object Reset : ReportEvent
}

/** 装配回执：当前卡片 + 判定标记 + 可读原因；原因非空，无原因给空串。 */
data class ReportResult(
    val card: ReportCard,
    val mark: ReportMark,
    val reason: String,
)
