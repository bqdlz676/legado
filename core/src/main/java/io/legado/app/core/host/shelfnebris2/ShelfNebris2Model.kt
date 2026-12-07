package io.legado.app.core.host.shelfnebris2

/**
 * 兽皮饰（nebris）纯数据模型（为什么这样做：把皮片数、展幅与折算出的垂坠感 / 是否破碎收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 兽皮饰规格（不可变，外部只读）。
 *
 * @property patch 皮片数，钳到 [1, 15]，越界计 clamped（判据①）。
 * @property spanMm 展幅（mm），钳到 [100, 900]，越界计 clamped（判据②）。
 */
data class Nebris2Spec(
    val patch: Int,
    val spanMm: Int,
)

/**
 * 兽皮饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property drape 垂坠感 = 皮片数/15×0.6 + 展幅/900×0.4，取 min(1) 后钳到 [0,1]（判据③）。
 * @property ragged 是否破碎；展幅 < 300 时 ragged=true，计 ragged（判据④）。
 */
data class Nebris2State(
    val spec: Nebris2Spec,
    val drape: Float,
    val ragged: Boolean,
)

/** 事件封闭集合：兽皮饰侧发动作，钳制、破碎与幂等校验规则收口在 [ShelfNebris2Host]。 */
sealed interface ShelfNebris2Event {

    /** 设皮片数；钳到 [1, 15]，越界计 clamped（判据①）。 */
    data class SetPatch(val n: Int) : ShelfNebris2Event

    /** 设展幅（mm）；钳到 [100, 900]，越界计 clamped（判据②）。 */
    data class SetSpan(val mm: Int) : ShelfNebris2Event

    /** 复位到未设片数态；累计统计不清零。 */
    data object Reset : ShelfNebris2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 破碎 / 同值幂等 / 被拒 / 非法输入。 */
enum class ShelfNebris2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 皮片数或展幅越界被钳回区间。 */
    CLAMPED,

    /** 展幅 < 300，皮幅破碎。 */
    RAGGED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设片数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / ragged）/ Empty（未设片数）/ Failed。 */
enum class ShelfNebris2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
