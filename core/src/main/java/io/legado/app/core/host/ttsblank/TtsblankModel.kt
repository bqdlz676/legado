package io.legado.app.core.host.ttsblank

/**
 * 朗读跟随高亮 · 空态模型（纯 JVM 纯数据，不持有 UI / 平台类型）。
 * 本包独立声明空态成因、快照、事件与四态，不引用其他 host 包。
 *
 * 三种空态：文本为空 / 语速非法 / 无朗读引擎；各自配稳定文案键与一条操作建议。
 */

/** 空态成因：[None] 常规；[EmptyText] 文本为空或纯空白；[RateInvalid] 语速非法；[NoEngine] 无朗读引擎。 */
sealed interface BlankCause {

    data object None : BlankCause

    data object EmptyText : BlankCause

    data object RateInvalid : BlankCause

    data object NoEngine : BlankCause
}

/**
 * 一次评估的只读快照：成因、文案键、建议项与三项上下文标记。
 * copyKey 稳定，视觉层按键取文案；本层不拼展示文案。
 */
data class TtsblankState(
    val cause: BlankCause,
    val copyKey: String,
    val suggestion: String,
    val textNonEmpty: Boolean,
    val rateValid: Boolean,
    val enginePresent: Boolean,
    val lastEventMs: Long,
)

/** 事件封闭集合：壳层发动作，空态判定口径收口在 [TtsblankHost]。 */
sealed interface TtsblankEvent {

    /** 评估一次朗读前提；nowMs 由壳层传入，本包不读系统钟。 */
    data class Assess(
        val text: String,
        val charsPerMin: Int,
        val enginePresent: Boolean,
        val nowMs: Long,
    ) : TtsblankEvent

    /** 复位到初始快照（累计统计不清零）。 */
    data object Reset : TtsblankEvent
}

/**
 * 宿主显式四态：[Ready] 前提齐备；[Degraded] 语速超出舒适带宽但仍可试读；
 * [Empty] 命中三种空态之一；[Failed] 上下文超长等非法入参。
 */
sealed interface TtsblankStage {

    data object Ready : TtsblankStage

    data object Degraded : TtsblankStage

    data object Empty : TtsblankStage

    data object Failed : TtsblankStage
}
