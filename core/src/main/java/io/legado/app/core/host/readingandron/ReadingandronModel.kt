package io.legado.app.core.host.readingandron

/**
 * 男宾读厅（andron）状态机模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；
 * 本包独立声明自己的规格、快照与状态枚举，不引用其他 host 包）。
 */

/**
 * 读厅规格：席位与帘幕数。
 *
 * @property couches 席位（原始入参，未钳制；落定前由宿主钳到 [1, 12]）。
 * @property curtains 帘幕数（原始入参，未钳制；落定前由宿主钳到 [0, 12]）。
 */
data class AndronSpec(
    val couches: Int,
    val curtains: Int,
)

/**
 * 读厅快照（不可变，外部只读）。
 *
 * @property spec 最近一次落定的规格；Empty / Failed 态下为哨兵 (0, 0)，不做 null 兜底。
 * @property privacy 私密阅读度 ∈ [0, 1]。
 * @property disturbed 是否扰扰（帘幕少于席位半数，隔间失序）。
 */
data class AndronState(
    val spec: AndronSpec,
    val privacy: Float,
    val disturbed: Boolean,
)

/** 事件封闭集合：视觉侧发动作，读厅规则收口在 [ReadingandronHost]。 */
sealed interface AndronEvent {
    /** 设定席位。 */
    data class SetCouches(val n: Int) : AndronEvent

    /** 设定帘幕数。 */
    data class SetCurtains(val k: Int) : AndronEvent

    /** 复位：清空规格，回到 Empty。 */
    data object Reset : AndronEvent
}

/** 本包内收口标记。[PLAIN] 直落；[CLAMPED] 越界已钳制；[DISTURB] 扰扰；[IDLE] 同参幂等；[INVALID] 非法输入。 */
enum class AndronVerdict { PLAIN, CLAMPED, DISTURB, IDLE, INVALID }

/** 宿主四态：[Ready] 规格完整且无降级；[Degraded] 有钳制或扰扰；[Empty] 未设席位；[Failed] 输入非法。 */
enum class AndronStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
