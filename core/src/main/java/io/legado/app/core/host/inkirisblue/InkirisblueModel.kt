package io.legado.app.core.host.inkirisblue

/**
 * 鸢尾蓝（iris blue）状态机模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；
 * 本包独立声明自己的规格、快照与状态枚举，不引用其他 host 包）。
 */

/**
 * 鸢尾蓝规格：鸢尾根浸提浓度与灰调比例。
 *
 * @property rootExtract 鸢尾根浸提浓度（原始入参，未钳制；落定前由宿主钳到 [0, 1]）。
 * @property greyShift 灰调比例（原始入参，未钳制；落定前由宿主钳到 [0, 1]）。
 */
data class IrisblueSpec(
    val rootExtract: Float,
    val greyShift: Float,
)

/**
 * 鸢尾蓝快照（不可变，外部只读）。
 *
 * @property spec 最近一次落定的规格；Empty / Failed 态下为哨兵 (0f, 0f)，不做 null 兜底。
 * @property elegance 清冷蓝雅致度 ∈ [0, 1]。
 * @property leadened 是否发铅（灰调过重，蓝味沉浊）。
 */
data class IrisblueState(
    val spec: IrisblueSpec,
    val elegance: Float,
    val leadened: Boolean,
)

/** 事件封闭集合：视觉侧发动作，鸢尾蓝规则收口在 [InkirisblueHost]。 */
sealed interface IrisblueEvent {
    /** 设定鸢尾根浸提浓度。 */
    data class SetRoot(val v: Float) : IrisblueEvent

    /** 设定灰调比例。 */
    data class SetGrey(val v: Float) : IrisblueEvent

    /** 复位：清空规格，回到 Empty。 */
    data object Reset : IrisblueEvent
}

/** 本包内收口标记。[PLAIN] 直落；[CLAMPED] 越界已钳制；[LEADEN] 发铅；[IDLE] 同参幂等；[INVALID] 非法输入。 */
enum class IrisblueVerdict { PLAIN, CLAMPED, LEADEN, IDLE, INVALID }

/** 宿主四态：[Ready] 规格完整且无降级；[Degraded] 有钳制或发铅；[Empty] 未设浸提；[Failed] 输入非法。 */
enum class IrisblueStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
