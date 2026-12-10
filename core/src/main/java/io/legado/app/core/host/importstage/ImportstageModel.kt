package io.legado.app.core.host.importstage

/**
 * 导入流水线阶段：选文件 → 校验 → 解析 → 入库 → 完成。
 *
 * 阶段机只做纯 JVM 状态与整数换算，不触碰文件系统；时间一律由事件入参 [nowMs] 携带。
 */
enum class ImportstageStage {
    /** 尚未开始，等待进入选文件。 */
    IDLE,

    /** 已进入选文件，等待文件被接受。 */
    SELECT,

    /** 文件已接受，等待校验结论。 */
    VALIDATE,

    /** 校验通过，等待解析结果。 */
    PARSE,

    /** 解析通过，等待入库收口。 */
    PERSIST,

    /** 入库完成，流水线收口。 */
    DONE,
}

/** 阶段收口判定：通过 / 可重试失败 / 致命失败。 */
enum class ImportstageVerdict {
    /** 阶段推进正常。 */
    PASS,

    /** 失败可回到原阶段重试（如临时占用、网络抖动）。 */
    RETRYABLE,

    /** 失败不可重试，流水线落 Failed。 */
    FATAL,
}

/** 一条阶段跃迁记录（只读，供历史观测与回放对账）。 */
data class ImportstageRecord(
    val from: ImportstageStage,
    val to: ImportstageStage,
    val verdict: ImportstageVerdict,
    val reasonCode: String,
    val atMs: Long,
)

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class ImportstageHostState {
    /** 常规推进，无失败记录。 */
    Ready,

    /** 出现过可重试失败，已自愈或仍待重试。 */
    Degraded,

    /** 还没有任何有效跃迁，停在 IDLE。 */
    Empty,

    /** 出现致命失败，不变量收口。 */
    Failed,
}

/** 事件封闭集合：调度侧只负责把外部动作翻译成事件，迁移规则收口在 Host。 */
sealed interface ImportstageEvent {

    /** 进入选文件；仅 IDLE 可接受；时刻缺省记 0L，与空态占位口径一致。 */
    data class BeginSelect(val nowMs: Long = 0L) : ImportstageEvent

    /** 文件被接受，从 SELECT 推进到 VALIDATE。 */
    data class SelectAccepted(
        val fileName: String,
        val bytes: Long,
        val nowMs: Long,
    ) : ImportstageEvent

    /** 校验通过，从 VALIDATE 推进到 PARSE。 */
    data class ValidatePassed(val nowMs: Long) : ImportstageEvent

    /** 解析通过，携带章节数，从 PARSE 推进到 PERSIST。 */
    data class ParseAccepted(val chapterCount: Int, val nowMs: Long) : ImportstageEvent

    /** 入库通过，携带书标识，从 PERSIST 推进到 DONE。 */
    data class PersistAccepted(val bookKey: String, val nowMs: Long) : ImportstageEvent

    /** 当前阶段失败收口；retryable 决定可否回到失败阶段重试。 */
    data class StageFail(
        val stage: ImportstageStage,
        val retryable: Boolean,
        val reasonCode: String,
        val nowMs: Long,
    ) : ImportstageEvent

    /** 回到最近失败阶段重试；仅存在待重试的可重试失败时有效。 */
    data class Retry(val nowMs: Long) : ImportstageEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : ImportstageEvent
}

/**
 * 不可变状态快照（外部只读）。
 *
 * 空值不做 null 兜底：尚无文件时 fileName / bookKey 取空串，计数取 0。
 */
data class ImportstageState(
    val stage: ImportstageStage,
    val fileName: String,
    val bytes: Long,
    val chapterCount: Int,
    val bookKey: String,
    val lastVerdict: ImportstageVerdict,
    val failReasonCode: String,
    val failRetryable: Boolean,
    val history: List<ImportstageRecord>,
)
