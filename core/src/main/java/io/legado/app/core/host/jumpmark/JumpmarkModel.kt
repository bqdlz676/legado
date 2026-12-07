package io.legado.app.core.host.jumpmark

/**
 * 阅读进度书签层模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的状态、事件与处置标记，不引用其他 host 包）。
 *
 * 口径：章节号与章内百分比合成一个稳定书签——稳定键用于持久化与回查，
 * 可读位置文本用于界面展示；两条口径分开，稳定键不随文案改动而变。
 */

/**
 * 书签只读快照。
 *
 * @property chapter 章节号（1 起）。
 * @property percent 章内百分比，已钳位到 0..100。
 * @property stableKey 稳定标记键，纯整数派生，可回查、可落盘。
 * @property locationText 可读位置文本，供界面直接展示。
 * @property reason 拦截或降级原因；正常通过为空串。
 */
data class MarkState(
    val chapter: Int,
    val percent: Int,
    val stableKey: String,
    val locationText: String,
    val reason: String,
)

/** 处置标记：OK 直出；CLAMPED 百分比越界被钳位；INVALID 章节号非法。 */
enum class MarkMark {

    OK,
    CLAMPED,
    INVALID,
}

/**
 * 书签状态机输入事件封闭集合。
 *
 * 视觉层只把「生成书签 / 复位」翻译成这些事件；稳定键与可读文本规则全部
 * 收口在 [JumpmarkHost]，外部不得就地拼稳定键。
 */
sealed interface MarkEvent {

    /** 按章节号与章内百分比生成书签；nowMs 为注入的当前时间戳，不读系统钟。 */
    data class Generate(
        val chapter: Int,
        val percent: Int,
        val nowMs: Long,
    ) : MarkEvent

    /** 复位：回到无书签初始态；累计统计不清零。 */
    data object Reset : MarkEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class MarkStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
