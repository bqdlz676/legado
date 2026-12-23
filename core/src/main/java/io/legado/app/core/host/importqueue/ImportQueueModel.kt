package io.legado.app.core.host.importqueue

/**
 * 导入任务状态：排队 / 运行中 / 完成 / 失败 / 重复。
 */
enum class ImportStatus {
    /** 排队等待调度。 */
    QUEUED,

    /** 运行中；同一时刻最多一条。 */
    RUNNING,

    /** 完成收口。 */
    DONE,

    /** 失败收口，保留在队列中可观测。 */
    FAILED,

    /** 重复收口：同路径任务不重复入队。 */
    DUPLICATE,
}

/**
 * 一条导入任务。
 *
 * @property id 任务唯一标识。
 * @property path 源文件路径；同路径判重键。
 * @property name 展示名。
 */
data class ImportTask(
    val id: String,
    val path: String,
    val name: String,
)

/**
 * 导入队列快照（不可变，外部只读）。
 *
 * @property tasks 队列任务清单（顺序与入队一致）。
 * @property runningId 当前运行中任务标识；无运行任务为 null。
 * @property doneCount 状态为 [ImportStatus.DONE] 的条数。
 * @property failCount 状态为 [ImportStatus.FAILED] 的条数。
 * @property dupCount 状态为 [ImportStatus.DUPLICATE] 的条数。
 */
data class ImportState(
    val tasks: List<ImportTask>,
    val runningId: String?,
    val doneCount: Int,
    val failCount: Int,
    val dupCount: Int,
)

/**
 * 导入队列事件封闭集合：调度侧只负责把入队 / 启动 / 收口翻译成事件，
 * 迁移规则收口在 [ImportQueueHost]。
 */
sealed interface ImportQueueEvent {

    /** 批量入队；同路径已存在的任务判 DUPLICATE，不新增。 */
    data class Enqueue(val tasks: List<ImportTask>) : ImportQueueEvent

    /** 启动指定任务；已有运行任务时先把它置回 QUEUED（抢占）。 */
    data class Start(val id: String) : ImportQueueEvent

    /** 收口当前运行任务为完成；只能作用于 runningId。 */
    data class Finish(val id: String) : ImportQueueEvent

    /** 收口当前运行任务为失败；只能作用于 runningId。 */
    data class Fail(val id: String, val reason: String) : ImportQueueEvent

    /** 收口当前运行任务为重复；只能作用于 runningId。 */
    data class MarkDuplicate(val id: String) : ImportQueueEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : ImportQueueEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class ImportMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 入队时命中同路径重复。 */
    DUPLICATE,

    /** 抢占：当前运行任务被置回排队。 */
    PREEMPTED,

    /** 事件被拒收（标识不存在 / 非运行任务收口）。 */
    REJECTED,

    /** 非法入参。 */
    INVALID,

    /** 任务收口完成。 */
    FINISHED,
}

/**
 * 宿主显式状态：
 * - [Ready] 常规；
 * - [Degraded] 出现过抢占；
 * - [Empty] 队列为空；
 * - [Failed] 不变量被破坏（预留收口）。
 */
enum class ImportStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
