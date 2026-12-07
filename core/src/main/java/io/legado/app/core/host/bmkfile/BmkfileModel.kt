package io.legado.app.core.host.bmkfile

/** 目标文件名规则：前缀、扩展名、单批行数上限。 */
data class BmkfileRule(
    val prefix: String,
    val extension: String,
    val maxLinesPerBatch: Int,
)

/** 一次命名与分批规划结论：建议文件名、日期段、是否分批、分批边界。 */
data class BmkfilePlan(
    val fileName: String,
    val dateSegment: String,
    val needBatch: Boolean,
    val batchCount: Int,
    val batchSize: Int,
    val boundaries: List<Int>,
    val lineCount: Int,
    val invalid: Boolean,
    val invalidReason: String,
    val checkedAtMs: Long,
)

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class BmkfileHostState {
    /** 规则合规且单批即可装下。 */
    Ready,

    /** 规则合规但需要分批导出。 */
    Degraded,

    /** 导出文本为空，没有可命名内容。 */
    Empty,

    /** 文件名规则非法，无法产出建议名。 */
    Failed,
}

/** 事件封闭集合：调度侧只翻译事件，命名规则收口在 Host。 */
sealed interface BmkfileEvent {

    /** 发起一次规划：导出文本、命名规则；nowMs 与 dayIndex 由外部携带。 */
    data class Plan(
        val text: String,
        val rule: BmkfileRule,
        val nowMs: Long,
        val dayIndex: Int,
    ) : BmkfileEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : BmkfileEvent
}

/**
 * 不可变状态快照（外部只读）。
 *
 * 尚未规划时 latest 取一条全零占位结论，不做 null 兜底。
 */
data class BmkfileState(
    val latest: BmkfilePlan,
    val history: List<BmkfilePlan>,
)
