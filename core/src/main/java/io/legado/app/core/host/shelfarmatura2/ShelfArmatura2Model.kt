package io.legado.app.core.host.shelfarmatura2

/**
 * 托臂（armatura）纯数据模型（为什么这样做：把托石数、柱头厚与折算出的支撑感 / 是否开裂收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 托臂规格（不可变，外部只读）。
 *
 * @property corbels 托石数，钳到 [2, 10]，越界计 clamped（判据①）。
 * @property capitalMm 柱头厚（毫米），钳到 [80, 420]，越界计 clamped（判据②）。
 */
data class Armatura2Spec(
    val corbels: Int,
    val capitalMm: Int,
)

/**
 * 托臂状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property brace 支撑感 = 托石/10×0.5 + 柱头厚/420×0.5，取 min(1) 后钳到 [0,1]（判据③）。
 * @property cracked 是否开裂；柱头厚严格小于 130mm 时 cracked=true，计 cracked（判据④）。
 */
data class Armatura2State(
    val spec: Armatura2Spec,
    val brace: Float,
    val cracked: Boolean,
)

/** 事件封闭集合：托臂侧发动作，钳制、开裂与幂等校验规则收口在 [ShelfArmatura2Host]。 */
sealed interface Shelfarmatura2Event {

    /** 设托石数；钳到 [2, 10]，越界计 clamped（判据①）。 */
    data class SetCorbels(val n: Int) : Shelfarmatura2Event

    /** 设柱头厚（毫米）；钳到 [80, 420]，未设托石数前被拒（判据②⑥）。 */
    data class SetCapital(val mm: Int) : Shelfarmatura2Event

    /** 复位到未设托石数态；累计统计不清零。 */
    data object Reset : Shelfarmatura2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 开裂 / 同值幂等 / 被拒 / 非法输入。 */
enum class ShelfArmatura2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 托石数或柱头厚越界被钳回区间。 */
    CLAMPED,

    /** 柱头厚 < 130mm，托臂开裂。 */
    CRACKED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设托石数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参全 Int，此标记仅为枚举收口保留，不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / cracked）/ Empty（未设托石数）/ Failed。 */
enum class ShelfArmatura2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
