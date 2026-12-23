package io.legado.app.core.importer.model

/**
 * 导入任务状态机：`Pending → Running → Done / Failed / Skipped`。
 *
 * 为什么 sealed interface：状态互斥且封闭，上层 `when` 可穷尽分支；[Done] 携带落库
 * bookId，失败原因挂在任务的 `error` 字段而不是状态里，便于报告统一汇总。终态为
 * [Done] / [Failed] / [Skipped]，终态任务不再出队。
 */
sealed interface TaskState {

    /** 已入队待执行。 */
    object Pending : TaskState

    /** 执行器正在处理。 */
    object Running : TaskState

    /** 完成：携带落库后的书籍 id。 */
    data class Done(val bookId: String) : TaskState

    /** 失败：可重试或已超限，原因见任务 `error`。 */
    object Failed : TaskState

    /** 跳过：判重命中或上层主动跳过，不再执行。 */
    object Skipped : TaskState
}

/**
 * 一条导入任务的完整快照（不可变值对象；队列内部以副本落状态，不就地改写）。
 *
 * @param id 确定性任务标识（按序号生成，不依赖随机 / 时钟）。
 * @param source 来源元数据。
 * @param format 识别出的格式，识别不了为 [ImportFormat.Unknown]。
 * @param state 当前状态，见 [TaskState]。
 * @param attempts 已失败尝试次数；0 表示尚未失败过。
 * @param error 最近一次失败原因；无失败为 `null`。
 */
data class ImportTask(
    val id: String,
    val source: ImportSource,
    val format: ImportFormat,
    val state: TaskState,
    val attempts: Int,
    val error: String?,
)
