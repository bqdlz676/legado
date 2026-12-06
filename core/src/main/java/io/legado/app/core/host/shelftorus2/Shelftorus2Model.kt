package io.legado.app.core.host.shelftorus2

/**
 * 圆环线脚第二版（torus2）纯数据模型（为什么这样做：把鼓出系数与珠串数折算成环线鼓度
 * 与是否成珠的不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型）。
 *
 * 同名消歧约定：本包目录与类名一律带 `2` 后缀，是既定的同名消歧约定；本包与任何
 * 无后缀 torus 包（如 `core/host/shelftorus`）互不 import，符号不交叉引用。
 *
 * 判据对照（规则收口在 [Shelftorus2Host]）：
 * - ① bulgeFactor ∈ [0, 1]，越界钳回并计 clamped。
 * - ② beadCount ∈ [1, 12]，越界钳回并计 clamped。
 * - ③ bulge = min(1, bulgeFactor×0.7 + beadCount×0.025)，钳到 [0, 1]。
 * - ④ beadCount 为奇数且 bulge > 0.6 判 Beaded（严格大于）。
 * - ⑤ 同 spec 同 stage 再入幂等，bulge 不变。
 * - ⑥ 四态 Flat / Bulged / Beaded / Reset 穷尽。
 */

/**
 * 环线规格（不可变，外部只读）。
 *
 * @property bulgeFactor 鼓出系数，归一到 [0, 1]（判据①）。
 * @property beadCount 珠串数，钳到 [1, 12]（判据②）。
 */
data class Torus2Spec(
    val bulgeFactor: Float,
    val beadCount: Int,
)

/**
 * 环线状态快照（不可变，外部只读）。
 *
 * @property spec 当前环线规格；未发事件时两维取构造入参钳制后的值（判据⑥ Flat 口径）。
 * @property bulge 鼓度归一值，钳到 [0, 1]（判据③）。
 * @property lastBead 最近一次设定的珠串数（钳制后），供接线侧回读节奏。
 */
data class Torus2State(
    val spec: Torus2Spec,
    val bulge: Float,
    val lastBead: Int,
)

/** 事件封闭集合：环线侧发动作，系数 / 珠串数钳制与成珠判定收口在 [Shelftorus2Host]。 */
sealed interface Torus2Event {

    /** 设鼓出系数；f 钳到 [0, 1]，同 spec 同 stage 幂等（判据①⑤）。 */
    data class SetBulge(val f: Float) : Torus2Event

    /** 设珠串数；n 钳到 [1, 12]，同 spec 同 stage 幂等（判据②⑤）。 */
    data class SetBeads(val n: Int) : Torus2Event

    /** 复位到 Reset 态；累计统计不清零。 */
    data object Reset : Torus2Event
}

/** 本包内收口标记：常规接受 / 越界钳制 / 成珠 / 同参幂等 / 拒入 / 非有限输入进 INVALID。 */
enum class Torus2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 系数或珠串数越界被钳回。 */
    CLAMPED,

    /** 奇数珠串且鼓度 > 0.6，判成珠。 */
    BEADED,

    /** 连续同 spec 同 stage，状态与 bulge 未改。 */
    IDEMPOTENT,

    /** 拒入路径上被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入未进入判定。 */
    INVALID,
}

/** 宿主四态：Flat（未发事件）/ Bulged（设过未成珠）/ Beaded（成珠）/ Reset（复位后）。 */
enum class Torus2Stage {
    Flat,
    Bulged,
    Beaded,
    Reset,
}
