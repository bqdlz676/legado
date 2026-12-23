package io.legado.app.core.host.shelfmensula

/**
 * 小几（mensula）状态机模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；
 * 本包独立声明自己的规格、快照与状态枚举，不引用其他 host 包）。
 */

/**
 * 小几规格：几面宽度与腿距。
 *
 * @property topWidthMm 几面宽度（原始入参，未钳制；落定前由宿主钳到 [80, 700]）。
 * @property legSpanMm 腿距（原始入参，未钳制；落定前由宿主钳到 [50, 600]）。
 */
data class MensulaSpec(
    val topWidthMm: Float,
    val legSpanMm: Float,
)

/**
 * 小几快照（不可变，外部只读）。
 *
 * @property spec 最近一次落定的规格；Empty / Failed 态下为哨兵 (0f, 0f)，不做 null 兜底。
 * @property stability 搁置平稳度 ∈ [0, 1]。
 * @property wobbling 是否摇晃（腿距相对几面宽度过窄，支撑不稳）。
 */
data class MensulaState(
    val spec: MensulaSpec,
    val stability: Float,
    val wobbling: Boolean,
)

/** 事件封闭集合：视觉侧发动作，小几规则收口在 [ShelfmensulaHost]。 */
sealed interface MensulaEvent {
    /** 设定几面宽度（毫米）。 */
    data class SetWidth(val v: Float) : MensulaEvent

    /** 设定腿距（毫米）。 */
    data class SetLegs(val v: Float) : MensulaEvent

    /** 复位：清空规格，回到 Empty。 */
    data object Reset : MensulaEvent
}

/** 本包内收口标记。[PLAIN] 直落；[CLAMPED] 越界已钳制；[WOBBLE] 摇晃；[IDLE] 同参幂等；[INVALID] 非法输入。 */
enum class MensulaVerdict { PLAIN, CLAMPED, WOBBLE, IDLE, INVALID }

/** 宿主四态：[Ready] 规格完整且无降级；[Degraded] 有钳制或摇晃；[Empty] 未设几面；[Failed] 输入非法。 */
enum class MensulaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
