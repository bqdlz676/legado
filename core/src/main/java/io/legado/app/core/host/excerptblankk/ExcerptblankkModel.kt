package io.legado.app.core.host.excerptblankk

/**
 * 摘录空态模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立
 * 声明自己的空态场景、文案装配结果与事件，不引用其他 host 包）。
 */

/** 空态场景：摘录为空 / 全为空白 / 超长且无有效句。 */
enum class BlankCause {

    EmptyExcerpt,
    BlankOnly,
    OversizedNoSentence,
}

/**
 * 一次空态装配的只读结果：场景码、主文案键、修正建议键、是否可重试、回执时刻。
 *
 * @property causeCode 场景码（empty_excerpt / blank_only / oversized_no_sentence）；有效摘录为空串。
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
 * 视觉层只把摘录文本与长度上限翻译成这些事件；文案键与建议口径全部
 * 收口在 [ExcerptblankkHost]，渲染层不得自行拼空态文案。
 */
sealed interface BlankEvent {

    /** 上报一段摘录，按三种空态场景判定并装配文案。 */
    data class Report(
        val excerpt: String,
        val maxLen: Int,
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
