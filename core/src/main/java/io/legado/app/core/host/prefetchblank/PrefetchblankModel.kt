package io.legado.app.core.host.prefetchblank

/**
 * 预取空态模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的空态类型、文案键与建议项，不引用其他 host 包）。
 *
 * 三种空态：单章书、已到末章、内存不足；各配固定文案键与内置建议，
 * 视觉层按键取文案，本层不拼展示文案。
 */

/** 空态类型：单章书 / 已到末章 / 内存不足。 */
enum class PfbKind {
    SingleChapter,
    AtLastChapter,
    MemoryLow,
}

/**
 * 一次空态的只读快照。
 *
 * @property kind 空态类型。
 * @property copyKey 文案资源键，视觉层按键取文案。
 * @property suggestions 空态下给出的操作建议；内置或自定义，按上限截断。
 * @property reason 拦截或降级原因；正常通过为空串。
 */
data class PfbState(
    val kind: PfbKind,
    val copyKey: String,
    val suggestions: List<String>,
    val reason: String,
)

/** 空态判定标记：OK 内置路径；CUSTOM 自定义建议；FALLBACK 自定义失效回退内置；INVALID 上下文非法。 */
enum class PfbMark {
    OK,
    CUSTOM,
    FALLBACK,
    INVALID,
}

/** 空态状态机输入事件封闭集合。 */
sealed interface PfbEvent {

    /** 按空态类型与上下文展示空态；可附带自定义建议列表。 */
    data class Show(
        val kind: PfbKind,
        val context: String,
        val customSuggestions: List<String>,
    ) : PfbEvent

    /** 复位：回到无空态初始态；累计统计不清零。 */
    data object Reset : PfbEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class PfbStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
