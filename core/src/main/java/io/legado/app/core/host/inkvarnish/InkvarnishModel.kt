package io.legado.app.core.host.inkvarnish

/**
 * 木器墨漆层纯数据模型（为什么这样做：把漆层数、磨损度与光泽 / 露底状态收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，三包互不 import，也不引用 core/host 其他子包）。
 */

/**
 * 墨漆规格（不可变，外部只读）。
 *
 * @property layers 漆层数；钳到 [1, 7]，越界计 clamped（判据①）；未设漆层落 Empty（判据⑥）。
 * @property wear 磨损度；钳到 [0, 1]，越界计 clamped（判据②）；> 0.75 磨穿见底计 exposed（判据④）。
 */
data class VarnishSpec(
    val layers: Int,
    val wear: Float,
)

/**
 * 墨漆状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨漆规格；未设漆层时为 Empty（判据⑥）。
 * @property gloss 光泽 = min(0.9, layers×0.16)×(1-wear)，钳到 [0, 0.9]（判据③）。
 * @property exposed 是否磨穿见底；wear > 0.75 为 true（判据④）。
 */
data class VarnishState(
    val spec: VarnishSpec,
    val gloss: Float,
    val exposed: Boolean,
)

/** 事件封闭集合：墨漆发动作，层数 / 磨损钳制与露底判定规则收口在 [InkvarnishHost]。 */
sealed interface InkvarnishEvent {

    /** 设漆层数；钳到 [1, 7]，越界计 clamped（判据①）。 */
    data class SetLayers(val n: Int) : InkvarnishEvent

    /** 设磨损度；钳到 [0, 1]，越界计 clamped（判据②）。 */
    data class SetWear(val v: Float) : InkvarnishEvent

    /** 复位到未设漆层态；累计统计不清零。 */
    data object Reset : InkvarnishEvent
}

/** 本包内收口标记：常规接受 / 钳制 / 磨穿露底 / 同值幂等 / 拒入。 */
enum class InkvarnishMark {
    PLAIN,
    CLAMPED,
    EXPOSED,
    IDEMPOTENT,
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 clamped / exposed）/ Empty（未设漆层）/ Failed。 */
enum class InkvarnishStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
