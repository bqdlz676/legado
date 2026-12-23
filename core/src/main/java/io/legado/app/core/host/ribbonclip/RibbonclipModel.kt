package io.legado.app.core.host.ribbonclip

/**
 * 绸夹规格纯数据模型（为什么这样做：把夹子开口、被夹书厚收口成不可变整数快照；
 * 适用条件：纯 JVM 力学估算层，只做整数力值与钳位，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/**
 * 绸夹规格（不可变，外部只读）。
 *
 * @property opening 夹子开口（px），钳到 [1, 400]（判据②）。
 * @property thickness 被夹书厚（px），必须 > 0，否则进 Failed（判据①）。
 */
data class RibbonclipSpec(
    val opening: Int,
    val thickness: Int,
)

/**
 * 夹持评估快照（不可变，外部只读）。
 *
 * @property spec 归一后的规格。
 * @property force 夹持力，钳到 [0, 1000]（判据③）。
 * @property injured 是否夹伤：force > 900（判据④）。
 * @property loose 是否夹不牢：force < 200。
 * @property safe 夹持区间：既不夹伤也不松脱。
 * @property suggestedOpening 建议开口：夹伤放宽、松脱收窄，安全区维持现值（判据⑤）。
 * @property clamped 本次是否发生过开口钳位。
 */
data class RibbonclipState(
    val spec: RibbonclipSpec,
    val force: Int,
    val injured: Boolean,
    val loose: Boolean,
    val safe: Boolean,
    val suggestedOpening: Int,
    val clamped: Boolean,
)

/** 事件封闭集合：试夹 / 调开口 / 复位；钳位、回落与幂等规则收口在 [RibbonclipHost]。 */
sealed interface RibbonclipEvent {

    /** 试夹：opening 夹子开口，thickness 被夹书厚，nowMs 为注入时间戳（不读系统钟）。 */
    data class Fit(val opening: Int, val thickness: Int, val nowMs: Long) : RibbonclipEvent

    /** 只调夹子开口；未试夹时被挡回。 */
    data class TuneOpening(val opening: Int, val nowMs: Long) : RibbonclipEvent

    /** 复位到未试夹态；累计统计不清零。 */
    data object Reset : RibbonclipEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 非法回落 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class RibbonclipMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 开口越过上界被钳回。 */
    CLAMPED,

    /** 开口非正，回落下限。 */
    INVALID,

    /** 归一后规格完全相同，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 书厚非正等非法输入，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / invalid）/ Empty（未试夹）/ Failed。 */
enum class RibbonclipStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
