package io.legado.app.core.host.inkazurite2

/**
 * 石青墨纯数据模型（为什么这样做：把研磨细度与胶料配比折算成青碧饱和度与是否落胶稳定的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 石青墨规格（不可变，外部只读）。
 *
 * @property grindRatio 研磨细度归一值，钳到 [0, 1]（判据①）。
 * @property glueRatio 胶料配比归一值，钳到 [0, 1]（判据②）。
 */
data class AzuriteSpec(
    val grindRatio: Float,
    val glueRatio: Float,
)

/**
 * 石青墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；构造入参越界在 Host 入口钳回区间。
 * @property saturation 青碧饱和度，按判据③折算并钳到 [0, 1]。
 * @property settled 胶料配比严格小于 0.2 判为未落胶稳定（判据④）。
 */
data class AzuriteState(
    val spec: AzuriteSpec,
    val saturation: Float,
    val settled: Boolean,
)

/** 事件封闭集合：石青墨发动作，细度 / 胶料 / 落胶规则收口在 [InkazuriteHost]。 */
sealed interface InkazuriteEvent {

    /** 设研磨细度；越界钳到 [0, 1]，连续同参幂等（判据①⑤）。 */
    data class SetGrind(val g: Float) : InkazuriteEvent

    /** 设胶料配比；越界钳到 [0, 1]，连续同参幂等（判据②⑤）。 */
    data class SetGlue(val l: Float) : InkazuriteEvent

    /** 落胶：按当前饱和度判鲜妍，严格大于 0.7 入 Vivid（判据④类比闸门）。 */
    data object Settle : InkazuriteEvent

    /** 复位到构造初始规格；累计统计不清零。 */
    data object Reset : InkazuriteEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 鲜妍达成 / 同参幂等 / 空态拒入 / 非有限输入进 INVALID。 */
enum class AzuriteMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 细度或胶料越界被钳回区间。 */
    CLAMPED,

    /** Settle 后饱和度严格大于 0.7，判为鲜妍。 */
    VIVID,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 空态 / 非法下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 INVALID。 */
    INVALID,
}

/** 宿主四态：Raw（初始）/ Ground（已入磨未臻鲜妍）/ Vivid（落胶成妍）/ Reset（已复位）。 */
enum class AzuriteStage {
    Raw,
    Ground,
    Vivid,
    Reset,
}
