package io.legado.app.core.host.errorretry

/** 策略适用的错误类别；与分类包各自封闭，不跨包引用。 */
enum class RetryKind {
    NETWORK,
    SOURCE_RULE,
    PARSE,
    FILE,
    UNKNOWN,
}

/** 一条重试策略记录（只读，供历史观测与对账）。 */
data class PolicyRecord(
    val kind: RetryKind,
    val retryable: Boolean,
    val backoffMs: List<Long>,
    val maxAttempts: Int,
    val fallbackAction: String,
    val atMs: Long,
)

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class ErrorretryHostState {
    /** 当前在途重试已被人工取消（Cancel），历史保留。 */
    Ready,

    /** 最近一条策略允许就地重试。 */
    Degraded,

    /** 尚未规划任何策略。 */
    Empty,

    /** 最近一条不可重试，只能走替代动作。 */
    Failed,
}

/** 事件封闭集合：调度侧只翻译事件，策略规则收口在 Host。 */
sealed interface ErrorretryEvent {

    /** 按类别规划重试策略；时间由 nowMs 携带。 */
    data class Plan(
        val kind: RetryKind,
        val nowMs: Long,
    ) : ErrorretryEvent

    /** 取消当前在途重试；仅对可重试策略生效。 */
    data object Cancel : ErrorretryEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : ErrorretryEvent
}

/**
 * 不可变状态快照（外部只读）。
 *
 * 尚无策略记录时 latest 取一条空动作占位记录，不做 null 兜底。
 */
data class ErrorretryState(
    val latest: PolicyRecord,
    val history: List<PolicyRecord>,
)
