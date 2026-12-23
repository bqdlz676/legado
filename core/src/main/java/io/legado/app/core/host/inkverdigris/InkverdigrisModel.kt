package io.legado.app.core.host.inkverdigris

/**
 * 墨铜绿纯数据模型（为什么这样做：把铜尘量与碱湿度折算成绿锈厚与是否穿孔的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 铜绿规格（不可变，外部只读）。
 *
 * @property copperDustG 铜尘量（g），钳到 [0, 40]（判据①）。
 * @property alkaliHumidity 碱湿度，钳到 [0, 1]（判据②）。
 */
data class VerdigrisSpec(
    val copperDustG: Float,
    val alkaliHumidity: Float,
)

/**
 * 铜绿状态快照（不可变，外部只读）。
 *
 * @property spec 当前铜绿规格；未设铜尘时铜尘恒 0、湿度恒 0（判据⑥ Empty 口径）。
 * @property verdigrisDepth 绿锈厚，按判据③折算并钳到 [0, 1]。
 * @property pitted 绿锈厚 > 0.85 判为穿孔（判据④）。
 */
data class VerdigrisState(
    val spec: VerdigrisSpec,
    val verdigrisDepth: Float,
    val pitted: Boolean,
)

/** 事件封闭集合：铜绿发动作，铜尘 / 碱湿规则收口在 [InkverdigrisHost]。 */
sealed interface InkverdigrisEvent {

    /** 设铜尘量（g）；越界钳到 [0, 40]，连续同尘同湿幂等（判据①⑤）。 */
    data class SetDust(val g: Float) : InkverdigrisEvent

    /** 设碱湿度；越界钳到 [0, 1]，连续同湿同尘幂等（判据②⑤）。 */
    data class SetHumidity(val h: Float) : InkverdigrisEvent

    /** 复位到未设铜尘态；累计统计不清零。 */
    data object Reset : InkverdigrisEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 穿孔 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkverdigrisMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 铜尘量或碱湿度越界被钳回区间。 */
    CLAMPED,

    /** 绿锈厚 > 0.85，判为穿孔。 */
    PITTED,

    /** 连续同尘同湿，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / pitted）/ Empty（未设铜尘）/ Failed。 */
enum class InkverdigrisStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
