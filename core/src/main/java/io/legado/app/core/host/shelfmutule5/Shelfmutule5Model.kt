package io.legado.app.core.host.shelfmutule5

/**
 * 檐底托块（mutule）纯数据模型（为什么这样做：把托深、钉数与折算出的浮雕感 / 是否拥挤收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 托块规格（不可变，外部只读）。
 *
 * @property blockMm 托深（mm），钳到 [20, 140]，越界计 clamped（判据①）。
 * @property guttae 钉数，钳到 [3, 18]，越界计 clamped（判据②）。
 */
data class Mutule5Spec(
    val blockMm: Int,
    val guttae: Int,
)

/**
 * 托块状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property relief 浮雕感 = 托深/140×0.5 + 钉数/18×0.5，取 min(1) 后钳到 [0,1]（判据③）。
 * @property crowded 是否拥挤；钉数 > 15 时 crowded=true，计 crowded（判据④）。
 */
data class Mutule5State(
    val spec: Mutule5Spec,
    val relief: Float,
    val crowded: Boolean,
)

/** 事件封闭集合：托块侧发动作，钳制、拥挤与幂等校验规则收口在 [Shelfmutule5Host]。 */
sealed interface Shelfmutule5Event {

    /** 设托深（mm）；钳到 [20, 140]，越界计 clamped（判据①）。 */
    data class SetBlock(val mm: Int) : Shelfmutule5Event

    /** 设钉数；钳到 [3, 18]，越界计 clamped（判据②）。 */
    data class SetGuttae(val n: Int) : Shelfmutule5Event

    /** 复位到未设托深态；累计统计不清零。 */
    data object Reset : Shelfmutule5Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 拥挤 / 同值幂等 / 被拒 / 非法输入。 */
enum class Shelfmutule5Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 托深或钉数越界被钳回区间。 */
    CLAMPED,

    /** 钉数 > 15，檐底托块拥挤。 */
    CROWDED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设托深 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / crowded）/ Empty（未设托深）/ Failed。 */
enum class Shelfmutule5Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
