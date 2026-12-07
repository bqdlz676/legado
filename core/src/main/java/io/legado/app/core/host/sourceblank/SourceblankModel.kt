package io.legado.app.core.host.sourceblank

/**
 * 书源空态模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明全部类型）。
 *
 * 空态口径：无书源 / 全停用 / 全失效三种场景各配固定文案键与内置建议；
 * 有健康可用书源时为正常态。文案键稳定，视觉层按键取文案，本层不拼展示文案。
 */

/** 空态类型：无书源 / 全停用 / 全失效 / 正常。 */
enum class BlankKind {

    NoSource,
    AllDisabled,
    AllFailed,
    Normal,
}

/**
 * 待判定书源摘要。
 *
 * @property id 书源唯一标识；空白串记为非法条目，剔除并计入 invalid。
 * @property enabled 是否处于启用状态
 * @property healthy 是否健康可用
 */
data class SourceBrief(
    val id: String,
    val enabled: Boolean,
    val healthy: Boolean,
)

/**
 * 一次空态判定的只读快照。
 *
 * @property kind 空态类型
 * @property copyKey 文案资源键；正常态为空串
 * @property suggestions 空态操作建议；内置或自定义，按上限截断
 * @property reason 拦截或降级原因；正常通过为空串
 */
data class BlankSnapshot(
    val kind: BlankKind,
    val copyKey: String,
    val suggestions: List<String>,
    val reason: String,
)

/** 空态结果显式四态：Ready / Degraded / Empty / Failed。 */
sealed interface BlankHostState {

    /** 存在健康可用书源，无需空态。 */
    data class Ready(
        val snapshot: BlankSnapshot,
    ) : BlankHostState

    /** 全部书源停用：列表可展示，但不可用。 */
    data class Degraded(
        val snapshot: BlankSnapshot,
    ) : BlankHostState

    /** 无书源条目。 */
    data class Empty(
        val snapshot: BlankSnapshot,
    ) : BlankHostState

    /** 启用书源全部失效。 */
    data class Failed(
        val snapshot: BlankSnapshot,
    ) : BlankHostState
}

/** 回执标记：OK 内置路径；CUSTOM 自定义建议；FALLBACK 自定义失效回退内置；INVALID 终端态驳回。 */
enum class BlankMark {

    OK,
    CUSTOM,
    FALLBACK,
    INVALID,
}

/** 空态状态机输入事件封闭集合。 */
sealed interface BlankEvent {

    /** 按书源摘要判定空态；可附带自定义建议列表。 */
    data class Evaluate(
        val briefs: List<SourceBrief>,
        val customSuggestions: List<String>,
    ) : BlankEvent

    /** 数据缺失：进入 Failed 态。 */
    data class DataMissing(
        val reason: String,
    ) : BlankEvent

    /** 复位：回到未初始化的空基线。 */
    data object Reset : BlankEvent
}
