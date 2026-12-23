package io.legado.app.core.host.exportshelf

/**
 * 书架导出状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的标记与状态枚举，不引用 shelfgroup / bookshelfedit 等兄弟包（siblingFree）。
 */

/** 导出格式三态：纯文本 / 逗号分隔表 / JSON。 */
enum class ExportFormat {
    TXT,
    CSV,
    JSON,
}

/**
 * 待导出书目行。
 *
 * @property id 书号；选择与去重按此键。
 * @property title 书名；CSV 下含逗号或引号需转义（判据⑤）。
 * @property author 作者；null 导出时写「佚名」计 fallback（判据③）。
 */
data class ExportRow(
    val id: String,
    val title: String,
    val author: String?,
)

/**
 * 导出状态快照（不可变，外部只读）。
 *
 * @property rows 书架空清单；空清单落 Empty。
 * @property format 当前选定格式；空选择时切换格式被拒（判据①）。
 * @property selected 已选书号集合；Finish 后清空。
 * @property lastPath 最近一次导出落点路径；未导出为 null。
 */
data class ExportState(
    val rows: List<ExportRow>,
    val format: ExportFormat,
    val selected: Set<String>,
    val lastPath: String?,
)

/** 事件封闭集合：上层发动作，迁移规则收口在 [ExportShelfHost]。 */
sealed interface ExportShelfEvent {
    /** 书架数据就绪；替换既有清单，清空选择与落点。 */
    data class DataReady(val rows: List<ExportRow>) : ExportShelfEvent

    /** 单选一书；不存在的 id 被拒。 */
    data class Select(val id: String) : ExportShelfEvent

    /** 全选；上限 1000，超出不选并计 clamped（判据②）。 */
    data object SelectAll : ExportShelfEvent

    /** 清空选择。 */
    data object ClearSelect : ExportShelfEvent

    /** 切换格式；空选择时被拒计 rejected（判据①）。 */
    data class SetFormat(val format: ExportFormat) : ExportShelfEvent

    /** 完成导出：记录落点、清选择；空选择时被拒计 rejected（判据①）。 */
    data class Finish(val path: String) : ExportShelfEvent

    /** 全清复位。 */
    data object Reset : ExportShelfEvent
}

/**
 * 本包内收口标记。
 * [PLAIN] 常规；[REJECTED] 空选择切换 / 导出、未知书号被拒；[CLAMPED] 全选超上限截断；
 * [FALLBACK] 命中作者缺省兜底；[ESCAPED] CSV 字段完成转义。
 */
enum class ExportShelfMark {
    PLAIN,
    REJECTED,
    CLAMPED,
    FALLBACK,
    ESCAPED,
}

/** 宿主状态：Ready / Degraded(有 fallback 或 escaped) / Empty(无书) / Failed。 */
enum class ExportShelfStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
