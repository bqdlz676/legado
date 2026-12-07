package io.legado.app.core.host.timeblank

/**
 * 阅读时长空态模型（纯 JVM；本包独立声明空态类型、文案键与建议，
 * 不引用其他 host 包）。时间戳 nowMs 由调用方注入，不读系统钟。
 */

/** 空态类型：速度未知 / 字数未知 / 已读完。 */
enum class BlankKind {
    SPEED_UNKNOWN,
    WORDS_UNKNOWN,
    FINISHED,
}

/**
 * 空态结论（不可变，外部只读）。
 *
 * @property kind 空态类型。
 * @property copyKey 文案资源键，视觉层按键取文案。
 * @property suggestionKey 建议项资源键，视觉层按键取建议文案。
 * @property suggest 内置建议文本，供缺文案键时兜底展示。
 */
data class BlankOutcome(
    val kind: BlankKind,
    val copyKey: String,
    val suggestionKey: String,
    val suggest: String,
)

/**
 * 空态只读快照。
 *
 * @property outcome 最近一次结论；初始态为占位结论。
 * @property nowMs 注入的当前时间戳；不读系统钟。
 * @property reason 拦截或降级原因；正常通过为空串。
 */
data class BlankState(
    val outcome: BlankOutcome,
    val nowMs: Long,
    val reason: String,
)

/** 处置标记：PLAIN 直出；FALLBACK 附临时兜底提示；INVALID 上下文非法。 */
enum class BlankMark {
    PLAIN,
    FALLBACK,
    INVALID,
}

/** 空态状态机输入事件封闭集合。 */
sealed interface BlankEvent {

    /** 按空态类型展示；detail 为临时附注，空串表示无附注。 */
    data class Render(val kind: BlankKind, val detail: String, val nowMs: Long) : BlankEvent

    /** 复位：回到无空态初始态；累计统计不清零。 */
    data object Reset : BlankEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class BlankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 附注允许的最大字符数；超出按非法处理。 */
const val MAX_DETAIL_LENGTH: Int = 32
