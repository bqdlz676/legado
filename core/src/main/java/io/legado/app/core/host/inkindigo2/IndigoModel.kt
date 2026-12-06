package io.legado.app.core.host.inkindigo2

/**
 * 靛青墨纯数据模型（为什么这样做：把发酵比与石灰比折算成墨缸浓度与是否开缸的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 靛青墨规格（不可变，外部只读）。
 *
 * @property fermentRatio 发酵比归一值，构造时校验 ∈ [0, 1]（判据①）。
 * @property limeRatio 石灰比归一值，构造时校验 ∈ [0, 1]（判据②）。
 */
data class IndigoSpec(
    val fermentRatio: Float,
    val limeRatio: Float,
) {
    init {
        require(fermentRatio in 0f..1f) { "fermentRatio 须在 [0,1]（判据①）" }
        require(limeRatio in 0f..1f) { "limeRatio 须在 [0,1]（判据②）" }
    }
}

/**
 * 靛青墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property depth 墨缸浓度，按判据③折算并钳到 [0, 1]。
 * @property vatOpen 经 Open 后浓度严格大于 0.5 判为已开缸（判据④）。
 * @property stage 宿主显式状态：Shallow / Steeping / Deep / Reset（判据⑥）。
 */
data class IndigoState(
    val spec: IndigoSpec,
    val depth: Float,
    val vatOpen: Boolean,
    val stage: IndigoStage,
)

/** 事件封闭集合：靛青墨发动作，发酵 / 石灰 / 开缸 / 复位规则收口在 [Inkindigo2Host]。 */
sealed class IndigoEvent {

    /** 设发酵比；越界钳到 [0, 1]，连续同参幂等（判据①⑤）。 */
    data class SetFerment(val f: Float) : IndigoEvent()

    /** 设石灰比；越界钳到 [0, 1]，连续同参幂等（判据②⑤）。 */
    data class SetLime(val l: Float) : IndigoEvent()

    /** 开缸一次；按当前浓度判是否入 Deep（判据④）。 */
    data object Open : IndigoEvent()

    /** 复位到构造初始规格；累计统计不清零。 */
    data object Reset : IndigoEvent()
}

/** 本包内收口标记：常规接受 / 越界钳制 / 开缸达成 / 同参幂等 / 非有限输入进 INVALID。 */
enum class IndigoMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 发酵比或石灰比越界被钳回区间。 */
    CLAMPED,

    /** Open 后浓度严格大于 0.5，判为已开缸。 */
    DEEP,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 非有限浮点输入进 INVALID。 */
    INVALID,
}

/** 宿主四态：Shallow（初始）/ Steeping（已开缸未成）/ Deep（开缸达成）/ Reset（已复位）。 */
enum class IndigoStage {
    Shallow,
    Steeping,
    Deep,
    Reset,
}
