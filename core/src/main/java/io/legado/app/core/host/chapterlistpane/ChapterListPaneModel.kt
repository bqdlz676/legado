package io.legado.app.core.host.chapterlistpane

/**
 * 章节列表面板状态机模型（目录行的阅读标记、选中索引与正反序展示）。
 *
 * 边界：本包只产出状态快照与事件封闭集合，纯 JVM 纯数据，不持有任何平台 / Compose /
 * UI 类型；本包不读系统时钟，不引入 java.io / java.nio。三包互不 import，类型包内独立声明。
 */

/**
 * 单行章节标记：[NONE] 未标记；[READ] 已读；[CURRENT] 当前章节（优先于 READ）；
 * [BOOKMARKED] 书签。
 */
enum class ChapterMark {
    NONE,
    READ,
    CURRENT,
    BOOKMARKED,
}

/**
 * 目录行。
 *
 * @property index 源顺序下的章节索引（与展示顺序无关）。
 * @property title 章节标题。
 * @property mark 本行原始标记；当前章节在输出层恒显示 [ChapterMark.CURRENT]。
 */
data class ChapterRow(
    val index: Int,
    val title: String,
    val mark: ChapterMark,
)

/**
 * 面板快照。
 *
 * @property rows 源顺序目录行；[reversed] 只影响展示顺序，不改 index 语义。
 * @property current 当前选中章节索引；-1 表示未选中。
 * @property reversed 是否倒序展示。
 */
data class PaneState(
    val rows: List<ChapterRow>,
    val current: Int,
    val reversed: Boolean,
)

/**
 * 事件封闭集合：视觉侧只发动作，Host 只认这一集合，外部不得就地改状态。
 */
sealed interface PaneEvent {
    /** 目录数据就绪：完整行列表。 */
    data class DataReady(val rows: List<ChapterRow>) : PaneEvent

    /** 目录数据缺失：保留既有数据，进入 Failed。 */
    data class DataMissing(val reason: String) : PaneEvent

    /** 跳转到指定章节索引。 */
    data class Jump(val index: Int) : PaneEvent

    /** 切换正序 / 倒序展示。 */
    data class SetReversed(val on: Boolean) : PaneEvent

    /** 把指定行标记为已读。 */
    data class MarkRead(val index: Int) : PaneEvent

    /** 复位到空面板初始快照；累计统计不清零。 */
    data object Reset : PaneEvent
}

/**
 * 最近一次事件被 Host 如何处置。
 * [PLAIN] 常规通过；[REJECTED] 索引越界被驳回；[PRIORITY] 当前行 READ 让位于 CURRENT；
 * [IDENTICAL] 重复标记已读，幂等不重复计。
 */
enum class PaneMark {
    PLAIN,
    REJECTED,
    PRIORITY,
    IDENTICAL,
}

/**
 * 宿主四态：必须显式落态。
 * [Ready] 常规；[Degraded] 曾有越界驳回；[Empty] 无目录数据；[Failed] 数据缺失并保留既有。
 */
enum class PaneStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
