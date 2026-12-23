package io.legado.app.core.host.shelffleuron

/**
 * 叶饰（fleuron）状态机模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；
 * 本包独立声明自己的规格、快照与状态枚举，不引用其他 host 包）。
 */

/**
 * 叶饰规格：叶瓣数与中脉弯度。
 *
 * @property lobes 叶瓣数（原始入参，未钳制；落定前由宿主钳到 [3, 24]）。
 * @property midribCurve 中脉弯度（原始入参，未钳制；落定前由宿主钳到 [0, 1]）。
 */
data class FleuronSpec(
    val lobes: Int,
    val midribCurve: Float,
)

/**
 * 叶饰快照（不可变，外部只读）。
 *
 * @property spec 最近一次落定的规格；Empty / Failed 态下为哨兵 (0, 0f)，不做 null 兜底。
 * @property liveliness 花饰生动度 ∈ [0, 1]。
 * @property rigid 是否僵直（中脉弯度过低，中脉近直）。
 */
data class FleuronState(
    val spec: FleuronSpec,
    val liveliness: Float,
    val rigid: Boolean,
)

/** 事件封闭集合：视觉侧发动作，叶饰规则收口在 [ShelffleuronHost]。 */
sealed interface FleuronEvent {
    /** 设定叶瓣数。 */
    data class SetLobes(val n: Int) : FleuronEvent

    /** 设定中脉弯度。 */
    data class SetCurve(val v: Float) : FleuronEvent

    /** 复位：清空规格，回到 Empty。 */
    data object Reset : FleuronEvent
}

/** 本包内收口标记。[PLAIN] 直落；[CLAMPED] 越界已钳制；[RIGID] 僵直；[IDLE] 同参幂等；[INVALID] 非法输入。 */
enum class FleuronVerdict { PLAIN, CLAMPED, RIGID, IDLE, INVALID }

/** 宿主四态：[Ready] 规格完整且无降级；[Degraded] 有钳制或僵直；[Empty] 未设叶瓣；[Failed] 输入非法。 */
enum class FleuronStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
