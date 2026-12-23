package io.legado.app.core.host.shelfanthemion2

/**
 * 棕叶饰纯数据模型（为什么这样做：把叶幅与瓣数折算成绽放度与当前瓣数的不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 棕叶饰规格（不可变，外部只读）。
 *
 * @property leafSpan 叶幅归一值，钳到 [0, 1]（判据①）。
 * @property petalCount 瓣数（瓣位档），钳到 [1, 16]（判据②）。
 */
data class AnthemionSpec(
    val leafSpan: Float,
    val petalCount: Int,
)

/**
 * 棕叶饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；构造入参越界在 Host 入口钳回区间。
 * @property bloom 绽放度，按判据③折算并钳到 [0, 1]。
 * @property petals 当前瓣数；SetPetals 一次落定，Unfold 不增减瓣数。
 */
data class AnthemionState(
    val spec: AnthemionSpec,
    val bloom: Float,
    val petals: Int,
)

/** 事件封闭集合：棕叶饰发动作，叶幅 / 瓣数 / 展开规则收口在 [Shelfanthemion2Host]。 */
sealed interface Shelfanthemion2Event {

    /** 设叶幅；越界钳到 [0, 1]，连续同参幂等（判据①⑤）。 */
    data class SetSpan(val s: Float) : Shelfanthemion2Event

    /** 设瓣数；越界钳到 [1, 16]，连续同参幂等（判据②⑤）。 */
    data class SetPetals(val n: Int) : Shelfanthemion2Event

    /** 展开：按当前叶幅 / 瓣数回读绽放度，bloom > 0.75 即入 Bloomed（判据④）。 */
    data object Unfold : Shelfanthemion2Event

    /** 复位到构造初始规格；累计统计不清零。 */
    data object Reset : Shelfanthemion2Event
}

/** 本包内收口标记：常规接受 / 越界钳制 / 绽放达成 / 同参幂等 / 空态拒入 / 非有限输入进 INVALID。 */
enum class AnthemionMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 叶幅或瓣数越界被钳回区间。 */
    CLAMPED,

    /** 展开后 bloom > 0.75，判为绽放达成。 */
    BLOOMED,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 空态 / 非法下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 INVALID。 */
    INVALID,
}

/** 宿主四态：Bud（初蕾未展）/ Unfolding（已调参未达绽放）/ Bloomed（绽放达成）/ Reset（已复位）。 */
enum class AnthemionStage {
    Bud,
    Unfolding,
    Bloomed,
    Reset,
}
