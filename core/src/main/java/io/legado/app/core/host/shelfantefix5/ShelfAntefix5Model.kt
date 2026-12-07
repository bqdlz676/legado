package io.legado.app.core.host.shelfantefix5

/**
 * 瓦檐饰（antefix）纯数据模型（为什么这样做：把叶片数、棕叶饰宽与折算出的装饰度 / 是否发脆
 * 收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 瓦檐饰规格（不可变，外部只读）。
 *
 * @property leaves 叶片数，钳到 [3, 14]，越界计 clamped（判据①）。
 * @property palmetteMm 棕叶饰宽（毫米），钳到 [40, 220]，越界计 clamped（判据②）。
 */
data class Antefix5Spec(
    val leaves: Int,
    val palmetteMm: Int,
)

/**
 * 瓦檐饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property ornament 装饰度 = 叶片/14×0.5 + 棕叶宽/220×0.5，取 min(1) 后钳到 [0,1]（判据③）。
 * @property brittle 是否发脆；棕叶宽严格小于 70 毫米时 brittle=true，计 brittle（判据④）。
 */
data class Antefix5State(
    val spec: Antefix5Spec,
    val ornament: Float,
    val brittle: Boolean,
)

/** 事件封闭集合：瓦檐饰侧发动作，钳制、发脆与幂等校验规则收口在 [ShelfAntefix5Host]。 */
sealed interface Shelfantefix5Event {

    /** 设叶片数；钳到 [3, 14]，越界计 clamped（判据①）。 */
    data class SetLeaves(val n: Int) : Shelfantefix5Event

    /** 设棕叶饰宽（毫米）；钳到 [40, 220]，越界计 clamped（判据②）。 */
    data class SetPalmette(val mm: Int) : Shelfantefix5Event

    /** 复位到未设叶片态；累计统计不清零。 */
    data object Reset : Shelfantefix5Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 发脆 / 同值幂等 / 被拒 / 非法输入。 */
enum class Shelfantefix5Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 叶片数或棕叶宽越界被钳回区间。 */
    CLAMPED,

    /** 棕叶宽 < 70 毫米，檐饰材质发脆。 */
    BRITTLE,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设叶片 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参为 Int，此分支不可达，仅为契约对称保留）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / brittle）/ Empty（未设叶片）/ Failed。 */
enum class Shelfantefix5Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
