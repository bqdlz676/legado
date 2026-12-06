package io.legado.app.core.host.shelfvolute2

/**
 * 涡卷纯数据模型（为什么这样做：把缠卷松紧与绕圈数折算成紧实度快照与四态归属；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 涡卷规格（不可变，外部只读）。
 *
 * @property coilTightness 缠卷松紧归一值，构造时校验 ∈ [0, 1]（判据①）。
 * @property turnCount 绕圈数，构造时校验 ∈ [1, 7]（判据②）。
 */
data class VoluteSpec(
    val coilTightness: Float,
    val turnCount: Int,
) {
    init {
        require(coilTightness in 0f..1f) { "coilTightness 须在 [0,1]（判据①）" }
        require(turnCount in 1..7) { "turnCount 须在 [1,7]（判据②）" }
    }
}

/**
 * 涡卷状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property tightness 缠卷紧实度，按判据③折算并钳到 [0, 1]。
 * @property turns 当前绕圈数（快照回读）。
 */
data class VoluteState(
    val spec: VoluteSpec,
    val tightness: Float,
    val turns: Int,
)

/** 事件封闭集合：涡卷发动作，松紧 / 圈数 / 缠卷 / 复位规则收口在 [Shelfvolute2Host]。 */
sealed class VoluteEvent {

    /** 设缠卷松紧；越界钳到 [0, 1]，连续同参幂等（判据①⑤）。 */
    data class SetCoil(val c: Float) : VoluteEvent()

    /** 设绕圈数；越界钳到 [1, 7]，连续同参幂等（判据②⑤）。 */
    data class SetTurns(val n: Int) : VoluteEvent()

    /** 缠卷一次；按当前紧实度判是否入 Tight（判据④）。 */
    data object Wind : VoluteEvent()

    /** 复位到构造初始规格；累计统计不清零。 */
    data object Reset : VoluteEvent()
}

/** 本包内收口标记：常规接受 / 越界钳制 / 缠卷成紧 / 同参幂等 / 空态拒入 / 非有限输入进 INVALID。 */
enum class VoluteMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 松紧或圈数越界被钳回区间。 */
    CLAMPED,

    /** Wind 后紧实度严格大于 0.78，判为缠卷成紧。 */
    TIGHT,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 空态 / 非法下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 INVALID。 */
    INVALID,
}

/** 宿主四态：Coiled（初始）/ Winding（已调参或缠卷未成紧）/ Tight（缠卷成紧）/ Reset（已复位）。 */
enum class VoluteStage {
    Coiled,
    Winding,
    Tight,
    Reset,
}
