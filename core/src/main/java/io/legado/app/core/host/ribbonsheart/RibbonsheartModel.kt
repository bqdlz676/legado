package io.legado.app.core.host.ribbonsheart

/**
 * 护书皮规格纯数据模型（为什么这样做：把护皮宽、书厚收口成不可变整数快照；
 * 适用条件：纯 JVM 包覆估算层，只做整数余量与接缝条数，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/**
 * 护书皮规格（不可变，外部只读）。
 *
 * @property width 护皮宽（px），钳到 [0, 600]（判据②）。
 * @property thickness 书厚（px），必须 > 0，否则进 Failed（判据①）。
 */
data class RibbonsheartSpec(
    val width: Int,
    val thickness: Int,
)

/**
 * 包覆评估快照（不可变，外部只读）。
 *
 * @property spec 归一后的规格。
 * @property required 包覆所需宽 = 2 * 书厚（前后折面合计）。
 * @property margin 包覆余量 = 护皮宽 - 所需宽，负值即欠覆量（判据③）。
 * @property spare 正向余量，负余量记 0。
 * @property seamNeeded 是否需接缝：margin < 0（判据④）。
 * @property seamCount 接缝条数：欠覆量按单条接缝宽向上取整（判据⑤）。
 * @property suggestedWidth 建议护皮宽：需接缝时补到所需宽加一条接缝宽。
 * @property clamped 本次是否发生过宽度钳位。
 */
data class RibbonsheartState(
    val spec: RibbonsheartSpec,
    val required: Int,
    val margin: Int,
    val spare: Int,
    val seamNeeded: Boolean,
    val seamCount: Int,
    val suggestedWidth: Int,
    val clamped: Boolean,
)

/** 事件封闭集合：量皮 / 调护皮宽 / 复位；钳位、回落与幂等规则收口在 [RibbonsheartHost]。 */
sealed interface RibbonsheartEvent {

    /** 量皮：width 护皮宽，thickness 书厚，nowMs 为注入时间戳（不读系统钟）。 */
    data class Measure(val width: Int, val thickness: Int, val nowMs: Long) : RibbonsheartEvent

    /** 只调护皮宽；未量皮时被挡回。 */
    data class TuneWidth(val width: Int, val nowMs: Long) : RibbonsheartEvent

    /** 复位到未量皮态；累计统计不清零。 */
    data object Reset : RibbonsheartEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 非法回落 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class RibbonsheartMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 宽度越过上界被钳回。 */
    CLAMPED,

    /** 宽度为负，回落下限。 */
    INVALID,

    /** 归一后规格完全相同，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 书厚非正等非法输入，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / invalid）/ Empty（未量皮）/ Failed。 */
enum class RibbonsheartStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
