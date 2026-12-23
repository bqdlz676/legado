package io.legado.app.core.host.fontsizeplate

/**
 * 字号档位快照（不可变，外部只读）。
 *
 * @property sizeSp 当前字号（sp），恒钳在 [minSize, maxSize] 内。
 * @property lineSpacing 行距倍数，恒钳在 [1.0, 2.5] 内。
 * @property minSize 字号下限（sp）。
 * @property maxSize 字号上限（sp）。
 */
data class FontPlate(
    val sizeSp: Float,
    val lineSpacing: Float,
    val minSize: Float,
    val maxSize: Float,
)

/**
 * 字号面板快照（不可变，外部只读）。
 *
 * @property plate 当前档位。
 * @property presetIndex 命中的预设下标（0..4）；-1 表示预设之外的微调。
 * @property dirty 是否有未提交改动。
 */
data class PlateState(
    val plate: FontPlate,
    val presetIndex: Int,
    val dirty: Boolean,
)

/** 事件封闭集合：视觉侧发动作，迁移规则收口在 [FontSizePlateHost]。 */
sealed interface PlateEvent {
    /** 选中第 i 档预设；i ∉ 0..4 计 invalid 且不改状态。 */
    data class SetPreset(val index: Int) : PlateEvent

    /** 微调字号；步长 0.5sp × delta，钳后无变化不计接受事件。 */
    data class Nudge(val delta: Float) : PlateEvent

    /** 直设字号；落 dirty，越界计 clamped。 */
    data class SetSize(val valueSp: Float) : PlateEvent

    /** 直设行距；钳到 [1.0, 2.5]，越界计 clamped。 */
    data class SetLineSpacing(val value: Float) : PlateEvent

    /** 提交：清 dirty。 */
    data object Commit : PlateEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : PlateEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class PlateMark {
    /** 常规接受并改态。 */
    PLAIN,

    /** 数值越界被钳制。 */
    CLAMPED,

    /** 非法预设下标。 */
    INVALID,

    /** 落未提交改动。 */
    DIRTY,

    /** 已提交。 */
    COMMITTED,

    /** 钳后无变化 / 被拒收。 */
    REJECTED,
}

/**
 * 宿主显式状态：
 * - [Ready] 常规；
 * - [Degraded] 出现过钳制；
 * - [Empty] 未提交且非预设；
 * - [Failed] 不变量被破坏（如非数值字号）。
 */
enum class PlateStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
