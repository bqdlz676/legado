package io.legado.app.core.host.shelfnebris

/**
 * 鹿皮（nebris）纯数据模型（为什么这样做：把皮张厚度、鞣制轮次与折算出的柔韧贴附度 /
 * 是否硬化收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他
 * host 子包互不 import）。
 */

/**
 * 鹿皮规格（不可变，外部只读）。
 *
 * @property hideThicknessMm 皮张厚度 mm，钳到 [0.5, 8]，越界计 clamped（判据①）。
 * @property tanningRounds 鞣制轮次，钳到 [0, 10]，越界计 clamped（判据②）。
 */
data class NebrisSpec(
    val hideThicknessMm: Float,
    val tanningRounds: Int,
)

/**
 * 鹿皮状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property suppleness 柔韧贴附度 = min(1f, (8f - hideThicknessMm) / 7.5f × 0.4f
 *   + tanningRounds / 10f × 0.6f)，钳到 [0, 1]（判据③）。
 * @property hardened 是否硬化；鞣制轮次 < 2 判硬化，计 hardened（判据④）。
 */
data class NebrisState(
    val spec: NebrisSpec,
    val suppleness: Float,
    val hardened: Boolean,
)

/** 事件封闭集合：皮张侧发动作，钳制、硬化与幂等规则收口在 [ShelfnebrisHost]。 */
sealed interface ShelfnebrisEvent {

    /** 设皮张厚度 mm；钳到 [0.5, 8]，越界计 clamped（判据①）。 */
    data class SetHide(val v: Float) : ShelfnebrisEvent

    /** 设鞣制轮次；钳到 [0, 10]，越界计 clamped（判据②）。 */
    data class SetTan(val n: Int) : ShelfnebrisEvent

    /** 复位到未设皮张态；累计统计不清零。 */
    data object Reset : ShelfnebrisEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 鞣制不足硬化 / 被拒 / 非法输入。 */
enum class ShelfnebrisMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 皮张厚度或鞣制轮次越界被钳回区间。 */
    CLAMPED,

    /** 鞣制轮次 < 2，鹿皮硬化不贴附。 */
    HARDENED,

    /** 未设皮张 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / hardened）/ Empty（未设皮张）/ Failed。 */
enum class ShelfnebrisStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
