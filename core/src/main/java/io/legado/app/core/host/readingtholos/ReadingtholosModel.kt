package io.legado.app.core.host.readingtholos

/**
 * 圆堂（tholos）状态机模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；
 * 本包独立声明自己的规格、快照与状态枚举，不引用其他 host 包）。
 */

/**
 * 圆堂规格：环柱数与堂心直径。
 *
 * @property ringColumns 环柱数（原始入参，未钳制；落定前由宿主钳到 [6, 40]）。
 * @property cellaDiameterM 堂心直径（米，原始入参，未钳制；落定前由宿主钳到 [2, 16]）。
 */
data class TholosSpec(
    val ringColumns: Int,
    val cellaDiameterM: Float,
)

/**
 * 圆堂快照（不可变，外部只读）。
 *
 * @property spec 最近一次落定的规格；Empty / Failed 态下为哨兵 (0, 0f)，不做 null 兜底。
 * @property openness 环览通透度 ∈ [0, 1]。
 * @property confining 是否幽闭（堂心过窄，环览受困）。
 */
data class TholosState(
    val spec: TholosSpec,
    val openness: Float,
    val confining: Boolean,
)

/** 事件封闭集合：视觉侧发动作，圆堂规则收口在 [ReadingtholosHost]。 */
sealed interface TholosEvent {
    /** 设定环柱数。 */
    data class SetColumns(val n: Int) : TholosEvent

    /** 设定堂心直径（米）。 */
    data class SetDiameter(val v: Float) : TholosEvent

    /** 复位：清空规格，回到 Empty。 */
    data object Reset : TholosEvent
}

/** 本包内收口标记。[PLAIN] 直落；[CLAMPED] 越界已钳制；[CONFINE] 幽闭；[IDLE] 同参幂等；[INVALID] 非法输入。 */
enum class TholosVerdict { PLAIN, CLAMPED, CONFINE, IDLE, INVALID }

/** 宿主四态：[Ready] 规格完整且无降级；[Degraded] 有钳制或幽闭；[Empty] 未设柱数；[Failed] 输入非法。 */
enum class TholosStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
