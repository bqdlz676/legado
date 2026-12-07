package io.legado.app.core.host.regexblank

/**
 * 调试空态层模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立
 * 声明自己的场景、文案装配结果与事件，不引用其他 host 包）。
 */

/** 空态场景：规则为空 / 样本为空 / 规则语法错误。 */
enum class BlankCause {

    RuleEmpty,
    SampleEmpty,
    SyntaxError,
}

/**
 * 一次空态装配的只读结果：场景码、主文案键、修正建议键、是否可重试、回执时刻。
 *
 * @property causeCode 场景码（rule_empty / sample_empty / syntax_error）；空闲态为空串。
 * @property copyKey 空态主文案键；由语言包按键取词。
 * @property fixKey 修正建议文案键；无可建议时为空串。
 * @property retryable 当前场景是否允许重试。
 * @property nowMs 回执时刻入参；本包不读系统钟，只原样留痕。
 */
data class BlankState(
    val causeCode: String,
    val copyKey: String,
    val fixKey: String,
    val retryable: Boolean,
    val nowMs: Long,
)

/**
 * 空态装配状态机输入事件封闭集合。
 *
 * 视觉层只把「规则 + 样本」或已知场景翻译成这些事件；文案键与建议口径
 * 全部收口在 [RegexblankHost]，渲染层不得自行拼空态文案。
 */
sealed interface BlankEvent {

    /** 用规则 [rule] 与样本 [sample] 判定空态场景并装配文案。 */
    data class Report(
        val rule: String,
        val sample: String,
        val nowMs: Long,
    ) : BlankEvent

    /** 直接上报一个已知场景，装配对应文案与建议。 */
    data class ReportCause(
        val cause: BlankCause,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：回到空闲初始态；累计统计不清零。 */
    data object Reset : BlankEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class BlankStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
