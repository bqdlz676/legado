package io.legado.app.core.host.ribbonmark2

/**
 * 夹绸书签规格纯数据模型（为什么这样做：把夹入深度、丝带总长与单页厚收口成不可变整数快照；
 * 适用条件：纯 JVM 几何层，只做整数算与钳位，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/**
 * 夹绸书签规格（不可变，外部只读）。
 *
 * @property depth 夹入书内深度（px），钳到 [0, ribbonLen]（判据②）。
 * @property ribbonLen 丝带总长（px），必须 > 0，否则进 Failed（判据①）。
 * @property thickness 单页厚（px），必须 > 0，否则进 Failed（判据①）。
 */
data class Ribbonmark2Spec(
    val depth: Int,
    val ribbonLen: Int,
    val thickness: Int,
)

/**
 * 夹持评估快照（不可变，外部只读）。
 *
 * @property spec 归一后的规格。
 * @property exposed 露出长 = ribbonLen - depth（判据③）。
 * @property gripOk 是否够夹：depth >= 2 * thickness（判据④）。
 * @property suggestedDepth 建议夹入深度：欠夹时补到两页厚，封顶 ribbonLen（判据⑤）。
 * @property gripMargin 夹持余量 = depth - 2 * thickness，负值即欠夹量。
 * @property clamped 本次是否发生过深度钳位。
 */
data class Ribbonmark2State(
    val spec: Ribbonmark2Spec,
    val exposed: Int,
    val gripOk: Boolean,
    val suggestedDepth: Int,
    val gripMargin: Int,
    val clamped: Boolean,
)

/** 事件封闭集合：落位书签 / 调夹入深度 / 复位；钳位、回落与幂等规则收口在 [Ribbonmark2Host]。 */
sealed interface Ribbonmark2Event {

    /** 书签落位：depth 夹入深度，ribbonLen 丝带总长，thickness 单页厚，nowMs 为注入时间戳（不读系统钟）。 */
    data class Place(val depth: Int, val ribbonLen: Int, val thickness: Int, val nowMs: Long) : Ribbonmark2Event

    /** 只调夹入深度；未落位时被挡回。 */
    data class TuneDepth(val depth: Int, val nowMs: Long) : Ribbonmark2Event

    /** 复位到未落位态；累计统计不清零。 */
    data object Reset : Ribbonmark2Event
}

/** 本包内收口标记：常规接受 / 越界钳制 / 非法回落 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class Ribbonmark2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 深度越过上界被钳回。 */
    CLAMPED,

    /** 深度为负，回落下限。 */
    INVALID,

    /** 归一后规格完全相同，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 总长或页厚非正等非法输入，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / invalid）/ Empty（未落位）/ Failed。 */
enum class Ribbonmark2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
