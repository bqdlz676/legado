package io.legado.app.core.host.coverblank

/**
 * 封面空态模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的空态类型、文案键与建议项，不引用其他 host 包）。
 *
 * 解决什么：封面在加载中、已损坏、纯文本无封面三种场景下，分别给出稳定文案键、
 * 重试建议键与内置操作建议；视觉层按键取文案，本层不拼展示文本。
 *
 * 口径（对齐派单判据）：
 * - 三种类型各配固定文案键，键名跨版本稳定（判据①）；
 * - 每种类型各配重试建议键；纯文本无封面不提供重试，键为 none（判据②）；
 * - 建议项优先自定义：逐项去空白、剔空项；整体为空才回退内置（判据③）；
 * - 建议项数量夹到构造上限；自定义整体走通记 CUSTOM（判据④）；
 * - 上下文超长按非法处理，进 Failed 态，不兜底成普通空态（判据⑤）；
 * - 四态收口：Ready / Degraded(自定义建议) / Empty(未初始化) / Failed(判据⑥)。
 */

/** 空态类型：加载中 / 已损坏 / 纯文本无封面。 */
enum class BlankKind {
    Loading,
    Corrupted,
    PlainText,
}

/**
 * 一次空态的只读快照：类型、文案键、重试建议键、建议项列表与可读原因。
 *
 * @property kind 空态类型。
 * @property copyKey 文案资源键，视觉层按键取文案。
 * @property retryKey 重试建议键；纯文本无封面为 none。
 * @property suggestions 空态下给出的操作建议；内置或自定义，按上限截断。
 * @property reason 拦截或降级原因；常规态为空串。
 */
data class BlankState(
    val kind: BlankKind,
    val copyKey: String,
    val retryKey: String,
    val suggestions: List<String>,
    val reason: String,
)

/** 空态判定标记：OK 内置路径；CUSTOM 自定义建议；FALLBACK 自定义失效回退内置；INVALID 上下文非法。 */
enum class CoverblankMark {
    OK,
    CUSTOM,
    FALLBACK,
    INVALID,
}

/**
 * 空态状态机输入事件封闭集合。
 *
 * 视觉层只把空态场景翻译成这些事件；文案键与建议规则全部收口在
 * [CoverblankHost]，外部不得就地改建议项。
 */
sealed interface CoverblankEvent {

    /** 按空态类型与上下文展示空态；可附带自定义建议列表。 */
    data class Show(
        val kind: BlankKind,
        val context: String,
        val customSuggestions: List<String>,
    ) : CoverblankEvent

    /** 复位：回到无空态初始态；累计统计不清零。 */
    data object Reset : CoverblankEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class CoverblankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
