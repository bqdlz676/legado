package io.legado.app.core.host.shelfacanthus

/**
 * 茛苕叶纯数据模型（为什么这样做：把叶裂数与卷曲度折算成雕饰繁密度与是否板滞的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 茛苕叶规格（不可变，外部只读）。
 *
 * @property lobeCount 叶裂数，钳到 [3, 18]（判据①）。
 * @property curlRatio 卷曲度，钳到 [0, 1]（判据②）。
 */
data class AcanthusSpec(
    val lobeCount: Int,
    val curlRatio: Float,
)

/**
 * 茛苕叶状态快照（不可变，外部只读）。
 *
 * @property spec 当前茛苕叶规格；未设叶裂时叶裂恒 3、卷曲恒 0（判据⑥ Empty 口径）。
 * @property richness 雕饰繁密归一值，钳到 [0, 1]（判据③）。
 * @property stiff 卷曲度严格小于 0.2 时判板滞（判据④）。
 */
data class AcanthusState(
    val spec: AcanthusSpec,
    val richness: Float,
    val stiff: Boolean,
)

/** 事件封闭集合：雕饰发动作，繁密与板滞规则收口在 [ShelfacanthusHost]。 */
sealed interface ShelfacanthusEvent {

    /** 设叶裂数；越界钳到 [3, 18]，连续同裂同卷幂等（判据①⑤）。 */
    data class SetLobes(val n: Int) : ShelfacanthusEvent

    /** 设卷曲度；越界钳到 [0, 1]，连续同卷同裂幂等（判据②⑤）。 */
    data class SetCurl(val v: Float) : ShelfacanthusEvent

    /** 复位到未设叶裂态；累计统计不清零。 */
    data object Reset : ShelfacanthusEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 板滞 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfacanthusMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 叶裂数或卷曲度越界被钳回。 */
    CLAMPED,

    /** 卷曲度落板滞闸门以内，叶判板滞。 */
    STIFF,

    /** 连续同裂同卷，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / stiff）/ Empty（未设叶裂）/ Failed。 */
enum class ShelfacanthusStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
