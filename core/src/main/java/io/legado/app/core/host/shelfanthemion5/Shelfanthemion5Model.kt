package io.legado.app.core.host.shelfanthemion5

/**
 * 花叶饰（anthemion）纯数据模型（为什么这样做：把瓣数、棱线毫米数与折算出的盛放度 /
 * 是否蜡亮收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他
 * host 子包互不 import）。
 */

/**
 * 花叶饰规格（不可变，外部只读）。
 *
 * @property petals 瓣数，钳到 [4, 18]，越界计 clamped（判据①）。
 * @property ridgeMm 棱线毫米数，钳到 [10, 90]，越界计 clamped（判据②）。
 */
data class Anthemion5Spec(
    val petals: Int,
    val ridgeMm: Int,
)

/**
 * 花叶饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property bloom 盛放度 = 瓣数/18×0.55 + 棱线/90×0.45，取 min(1) 后钳到 [0,1]（判据③）。
 * @property waxy 是否蜡亮；棱线严格大于 72mm 时 waxy=true，计 waxy（判据④）。
 */
data class Anthemion5State(
    val spec: Anthemion5Spec,
    val bloom: Float,
    val waxy: Boolean,
)

/** 事件封闭集合：花叶饰侧发动作，钳制、蜡亮与幂等校验规则收口在 [Shelfanthemion5Host]。 */
sealed interface Shelfanthemion5Event {

    /** 设瓣数；钳到 [4, 18]，越界计 clamped（判据①）。 */
    data class SetPetals(val n: Int) : Shelfanthemion5Event

    /** 设棱线毫米数；钳到 [10, 90]，越界计 clamped（判据②）。 */
    data class SetRidge(val mm: Int) : Shelfanthemion5Event

    /** 复位到未设瓣数态；累计统计不清零。 */
    data object Reset : Shelfanthemion5Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 蜡亮 / 同值幂等 / 被拒 / 非法输入。 */
enum class Shelfanthemion5Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 瓣数或棱线越界被钳回区间。 */
    CLAMPED,

    /** 棱线严格大于 72mm，瓣面呈蜡亮。 */
    WAXY,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设瓣数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参均为 Int，契约对齐保留，运行期不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / waxy）/ Empty（未设瓣数）/ Failed。 */
enum class Shelfanthemion5Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
