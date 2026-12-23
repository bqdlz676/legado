package io.legado.app.core.host.backuppanel

/** 备份面板装配模型：纯 JVM 纯数据，体积估计为非负整数，时间基准由 nowMs 入参带入。 */

/** 备份条目四类来源：书库 / 阅读进度 / 书签 / 设置。 */
enum class BackupCategory {

    Library,
    Progress,
    Bookmark,
    Settings,
}

/** 单条备份装配项；estimatedBytes 为体积估计整数，skippable 表示该条可被跳过。 */
data class PanelEntry(
    val id: String,
    val category: BackupCategory,
    val label: String,
    val estimatedBytes: Int,
    val skippable: Boolean,
)

/** 面板装配快照：有效条目、总条数、可跳过条数、体积合计、被剔除的非法条数。 */
data class PanelSnapshot(
    val entries: List<PanelEntry>,
    val totalEntries: Int,
    val skippableEntries: Int,
    val estimatedBytes: Int,
    val invalidEntries: Int,
)

/** 宿主四态：Ready 装配干净；Degraded 含被跳过的非法条目；Empty 无源；Failed 全部非法。 */
sealed interface PanelStage {

    data object Ready : PanelStage

    data object Degraded : PanelStage

    data object Empty : PanelStage

    data object Failed : PanelStage
}

/** 判定标记：Ok 干净；Degraded 跳过非法；Invalid 全非法；EmptySource 无源。 */
enum class PanelMark {

    Ok,
    Degraded,
    Invalid,
    EmptySource,
}

/** 状态机输入事件封闭集合；nowMs 为装配时刻入参，宿主不自取系统钟。 */
sealed interface PanelEvent {

    /** 源条目就绪，替换内部全量。 */
    data class DataReady(
        val entries: List<PanelEntry>,
    ) : PanelEvent

    /** 按当前源条目装配快照；nowMs 仅作时刻留痕，不参与体积口径。 */
    data class Assemble(
        val nowMs: Long,
    ) : PanelEvent

    /** 复位：清空条目与快照；累计统计不清零。 */
    data object Reset : PanelEvent
}

/** 装配回执：当前快照 + 判定标记 + 可读原因；无原因给空串。 */
data class PanelResult(
    val snapshot: PanelSnapshot,
    val mark: PanelMark,
    val reason: String,
)
