package io.legado.app.core.host.readingcoenaculum

/**
 * 晚读厅（coenaculum）纯数据模型（为什么这样做：把席位层数、灯位数量与折算出的
 * 久读舒适度 / 是否眩目收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，
 * 本包与其他 host 子包互不 import）。
 */

/**
 * 晚读厅规格（不可变，外部只读）。
 *
 * @property tiers 席位层数，钳到 [1, 6]，越界计 clamped（判据①）。
 * @property lamps 灯位数量，钳到 [1, 48]，越界计 clamped（判据②）。
 */
data class CoenaculumSpec(
    val tiers: Int,
    val lamps: Int,
)

/**
 * 晚读厅状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property comfort 久读舒适度 = min(1f, tiers / 6f × 0.45f + lamps / 48f × 0.55f)，钳到 [0, 1]（判据③）。
 * @property glaring 是否眩目；灯位 > 层数 × 12 判眩目，计 glaring（判据④）。
 */
data class CoenaculumState(
    val spec: CoenaculumSpec,
    val comfort: Float,
    val glaring: Boolean,
)

/** 事件封闭集合：厅座侧发动作，钳制、眩目与幂等规则收口在 [ReadingcoenaculumHost]。 */
sealed interface ReadingcoenaculumEvent {

    /** 设席位层数；钳到 [1, 6]，越界计 clamped（判据①）。 */
    data class SetTiers(val n: Int) : ReadingcoenaculumEvent

    /** 设灯位数量；钳到 [1, 48]，越界计 clamped（判据②）。 */
    data class SetLamps(val k: Int) : ReadingcoenaculumEvent

    /** 复位到未设层数态；累计统计不清零。 */
    data object Reset : ReadingcoenaculumEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 灯位过密眩目 / 被拒 / 非法输入。 */
enum class ReadingcoenaculumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 层数或灯位越界被钳回区间。 */
    CLAMPED,

    /** 灯位 > 层数 × 12，厅内眩目。 */
    GLARING,

    /** 未设层数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入落 Failed（本包整数通道保留给后续扩展）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / glaring）/ Empty（未设层数）/ Failed。 */
enum class ReadingcoenaculumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
