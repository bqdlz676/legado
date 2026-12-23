package io.legado.app.core.host.jumpblank

/**
 * 跳转空态层模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的空态类型、文案键与建议项，不引用其他 host 包）。
 *
 * 三种空态：无进度可续、新书首章、旧进度失效；各配固定文案键与内置建议，
 * 视觉层按键取文案，本层不拼展示文案。
 */

/** 空态类型：无进度 / 新书首章 / 进度失效。 */
enum class BlankKind {

    NoProgress,
    NewBook,
    ProgressInvalid,
}

/**
 * 一次空态的只读快照：类型、文案键、建议项列表与可读原因。
 *
 * @property kind 空态类型。
 * @property copyKey 文案资源键，视觉层按键取文案。
 * @property suggestions 空态下给出的操作建议；内置或自定义，按上限截断。
 * @property reason 拦截或降级原因；正常通过为空串。
 */
data class BlankState(
    val kind: BlankKind,
    val copyKey: String,
    val suggestions: List<String>,
    val reason: String,
)

/** 空态判定标记：OK 内置路径；CUSTOM 自定义建议；FALLBACK 自定义失效回退内置；INVALID 上下文非法。 */
enum class BlankMark {

    OK,
    CUSTOM,
    FALLBACK,
    INVALID,
}

/**
 * 空态状态机输入事件封闭集合。
 *
 * 视觉层只把空态场景翻译成这些事件；文案键与建议规则全部收口在
 * [JumpblankHost]，外部不得就地改建议项。
 */
sealed interface BlankEvent {

    /** 按空态类型与上下文展示空态；可附带自定义建议列表。 */
    data class Show(
        val kind: BlankKind,
        val context: String,
        val customSuggestions: List<String>,
    ) : BlankEvent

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
