package io.legado.app.core.host.inkgamboge2

/**
 * 藤黄墨纯数据模型（为什么这样做：把树脂比与水比折算的明黄亮度、是否溶开收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有砚台 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 藤黄墨规格（不可变，外部只读）。
 *
 * @property resinRatio 树脂比，钳到 [0, 1]，越界计 clamped（判据①）。
 * @property waterRatio 水比，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class Gamboge2Spec(
    val resinRatio: Float,
    val waterRatio: Float,
)

/**
 * 藤黄墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property brightness 明黄亮度 = min(1, resin×0.55 + water×0.45)，钳到 [0, 1]（判据③）。
 * @property dissolved 水比严格大于 0.6 时判为溶开（判据④）。
 */
data class Gamboge2State(
    val spec: Gamboge2Spec,
    val brightness: Float,
    val dissolved: Boolean,
)

/** 事件封闭集合：调墨发动作，比例钳制与溶开 / 发亮判定规则收口在 [Inkgamboge2Host]。 */
sealed interface Inkgamboge2Event {

    /** 设树脂比；钳到 [0, 1]，越界计 clamped（判据①⑤）。 */
    data class SetResin(val r: Float) : Inkgamboge2Event

    /** 设水比；钳到 [0, 1]，越界计 clamped（判据②⑤）。 */
    data class SetWater(val w: Float) : Inkgamboge2Event

    /** 溶墨一次：按判据③重算亮度，按判据④落 Dry / Mixed / Bright。 */
    data object Dissolve : Inkgamboge2Event

    /** 复位到 Reset 态；累计统计不清零。 */
    data object Reset : Inkgamboge2Event
}

/** 本包内收口标记：常规接受 / 越界钳制 / 发亮 / 同参幂等 / 非有限输入拒入。 */
enum class Gamboge2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 树脂比或水比越界被钳回。 */
    CLAMPED,

    /** 溶开后亮度越过上亮闸门，藤黄发亮。 */
    BRIGHT,

    /** 连续同树脂同水比，状态未改。 */
    IDEMPOTENT,

    /** 非有限浮点输入被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Dry（未溶开）/ Mixed（溶开未发亮）/ Bright（发亮）/ Reset（复位后）。 */
enum class Gamboge2Stage {
    Dry,
    Mixed,
    Bright,
    Reset,
}
