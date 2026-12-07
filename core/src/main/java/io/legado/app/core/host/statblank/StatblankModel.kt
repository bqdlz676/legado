package io.legado.app.core.host.statblank

/** 统计空态模型：纯 JVM 纯数据，三种空态各配文案键与建议键，不引系统钟。 */

/** 空态类别：NoRecord 无记录；LessThanOneDay 不足一天；Corrupted 数据损坏。 */
enum class BlankKind {

    NoRecord,
    LessThanOneDay,
    Corrupted,
}

/** 空态视图：类别 + 文案键 + 建议键 + 可读详情；详情非空，无详情给空串。 */
data class BlankView(
    val kind: BlankKind,
    val textKey: String,
    val suggestionKey: String,
    val detail: String,
)

/** 单日记录；minutes 不得为负，负分钟与重复天序号记为损坏。 */
data class BlankDay(
    val dayIndex: Int,
    val minutes: Int,
)

/** 宿主四态：Ready 空态装配完成；Degraded 合法与损坏混杂；Empty 无源；Failed 全损坏。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}

/** 判定标记：Ok 干净判定；Degraded 混杂；Invalid 全损坏；EmptySource 无源。 */
enum class BlankMark {

    Ok,
    Degraded,
    Invalid,
    EmptySource,
}

/** 状态机输入事件封闭集合；不依赖外部时钟。 */
sealed interface BlankEvent {

    /** 按源逐日记录判定空态类别并装配视图。 */
    data class Evaluate(
        val days: List<BlankDay>,
    ) : BlankEvent

    /** 复位：回到无源基线；累计统计不清零。 */
    data object Reset : BlankEvent
}

/** 判定回执：当前空态视图 + 判定标记 + 可读原因；原因非空，无原因给空串。 */
data class BlankResult(
    val view: BlankView,
    val mark: BlankMark,
    val reason: String,
)
