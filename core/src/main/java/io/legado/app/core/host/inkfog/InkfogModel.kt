package io.legado.app.core.host.inkfog

/**
 * 墨雾纯数据模型（为什么这样做：把雾层数与墨淡折算的朦胧度、是否浑浊收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 墨雾规格（不可变，外部只读）。
 *
 * @property fogLayers 雾层数，钳到 [1, 8]，越界计 clamped（判据①）。
 * @property inkPale 墨淡（0 浓 → 1 淡），钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class FogSpec(
    val fogLayers: Int,
    val inkPale: Float,
)

/**
 * 墨雾状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨雾规格。
 * @property haze 朦胧度 = min(1, 雾层/8 × 0.6 + 墨淡 × 0.4)，钳到 [0, 1]（判据③）。
 * @property murky 朦胧度 < 0.25 时为 true，计 murky（判据④）。
 */
data class FogState(
    val spec: FogSpec,
    val haze: Float,
    val murky: Boolean,
)

/** 事件封闭集合：排版侧发动作，雾层 / 墨淡钳制与浑浊判定规则收口在 [InkfogHost]。 */
sealed interface InkfogEvent {

    /** 设雾层数；钳到 [1, 8]，越界计 clamped（判据①⑤）。 */
    data class SetLayers(val n: Int) : InkfogEvent

    /** 设墨淡（0 浓 → 1 淡）；钳到 [0, 1]，越界计 clamped（判据②⑤）。 */
    data class SetPale(val p: Float) : InkfogEvent

    /** 复位到未设雾层态；累计统计不清零。 */
    data object Reset : InkfogEvent
}

/** 本包内收口标记：常规接受 / 层级钳制 / 雾浓浑浊 / 空态或 Failed 拒入 / 重复幂等。 */
enum class InkfogMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 雾层或墨淡越界被钳回区间。 */
    CLAMPED,

    /** 朦胧度不足阈值，墨雾浑浊。 */
    MURKY,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 连续相同输入，重复事件幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（有 clamped / murky）/ Empty（未设雾层）/ Failed。 */
enum class InkfogStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
