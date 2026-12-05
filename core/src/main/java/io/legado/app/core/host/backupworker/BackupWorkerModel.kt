package io.legado.app.core.host.backupworker

/**
 * 备份分片工作状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的标记与状态枚举，不引用 backupsync / readrestore 等兄弟包（siblingFree）。
 */

/**
 * 工作相位五态。
 * [IDLE] 未开工或计划已复位；[RUNNING] 进行中；[PAUSED] 已暂停；
 * [DONE] 全部分片完成；[FAILED] 上游报败。
 */
enum class WorkPhase {
    IDLE,
    RUNNING,
    PAUSED,
    DONE,
    FAILED,
}

/**
 * 分片。
 *
 * @property id 分片标识；不存在 / 已完成的 id 在 [BackupWorkerHost] 接单时被拒。
 * @property bytes 分片字节数；负数按 0 计并计 invalid（判据①）。
 * @property done 是否已完成；Host 内部按事件迁移，外部只读。
 */
data class WorkChunk(
    val id: String,
    val bytes: Long,
    val done: Boolean,
)

/**
 * 工作状态快照（不可变，外部只读）。
 *
 * @property phase 当前相位。
 * @property chunks 分片清单，顺序与计划一致。
 * @property totalBytes 全部分片 bytes 之和，负数按 0 计入（判据①）。
 * @property doneBytes 已完成分片累计字节，恒 ≤ totalBytes，越界钳制（判据③）。
 */
data class WorkState(
    val phase: WorkPhase,
    val chunks: List<WorkChunk>,
    val totalBytes: Long,
    val doneBytes: Long,
)

/** 事件封闭集合：上层发动作，迁移规则收口在 [BackupWorkerHost]。 */
sealed interface BackupWorkerEvent {
    /** 给出分片计划；空清单表示未设计划。 */
    data class Plan(val chunks: List<WorkChunk>) : BackupWorkerEvent

    /** 开工：IDLE → RUNNING；未设计划开工被拒。 */
    data object Start : BackupWorkerEvent

    /** 报告某分片完成；id 不存在或已完成被拒（判据②）。 */
    data class ChunkDone(val id: String) : BackupWorkerEvent

    /** 暂停：RUNNING → PAUSED；其余相位被拒。 */
    data object Pause : BackupWorkerEvent

    /** 恢复：PAUSED → RUNNING；其余相位被拒（判据④）。 */
    data object Resume : BackupWorkerEvent

    /** 上游报败，携带原因。 */
    data class Fail(val reason: String) : BackupWorkerEvent

    /** 全清复位：相位回 IDLE，清单 / 累计字节清空。 */
    data object Reset : BackupWorkerEvent
}

/**
 * 本包内收口标记。
 * [PLAIN] 常规；[REJECTED] 不存在 / 已完成 / 暂停态丢弃；[INVALID] 非法分片输入；
 * [CLAMPED] doneBytes 越上限被钳；[FINISHED] 全部完成自动进 DONE（判据⑤）。
 */
enum class BackupWorkerMark {
    PLAIN,
    REJECTED,
    INVALID,
    CLAMPED,
    FINISHED,
}
