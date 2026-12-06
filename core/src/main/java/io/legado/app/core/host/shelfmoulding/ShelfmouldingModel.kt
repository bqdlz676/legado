package io.legado.app.core.host.shelfmoulding

/**
 * 线脚（shelf moulding）纯数据模型（为什么这样做：把起线深度、线脚道数归一后的起伏度
 * 收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host
 * 子包互不 import）。
 *
 * 判据对照（↔ Host 迁移要点）：
 * - ① profileDepth ∈ [0, 1]，越界钳回。
 * - ② courseCount ∈ [1, 8]，越界钳回。
 * - ③ relief = min(1, profileDepth×0.7 + courses×0.03)，钳到 [0, 1]。
 * - ④ Plane 后 relief > 0.6 判 Profiled（严格大于）。
 * - ⑤ 同参再入幂等，relief 不变。
 * - ⑥ 四态 Rough / Planed / Profiled / Reset 穷尽。
 */

/**
 * 线脚规格（不可变，外部只读）。
 *
 * @property profileDepth 起线深度，取值 [0, 1]：0 为平边不起线，1 为最深线脚（判据①）。
 * @property courseCount 线脚道数，取值 [1, 8]：道数越多线脚层次越密（判据②）。
 */
data class MouldingSpec(
    val profileDepth: Float,
    val courseCount: Int,
)

/**
 * 线脚状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格（钳后取值）；未发事件时为构造基线。
 * @property relief 起伏归一值，取值 [0, 1]，由判据③折算。
 * @property courses 当前落定道数，与规格 courseCount 对齐，参与判据③折算。
 */
data class MouldingState(
    val spec: MouldingSpec,
    val relief: Float,
    val courses: Int,
)

/** 事件封闭集合：排版侧发动作，线脚规则收口在 [ShelfmouldingHost]。 */
sealed interface MouldingEvent {

    /** 设起线深度；越界钳到 [0, 1]，同深度同道数同阶段再入幂等（判据①⑤）。 */
    data class SetProfile(val d: Float) : MouldingEvent

    /** 设线脚道数；越界钳到 [1, 8]，同深度同道数同阶段再入幂等（判据②⑤）。 */
    data class SetCourses(val n: Int) : MouldingEvent

    /** 刨平面：按当前 relief 判定 Planed / Profiled（判据④）。 */
    data object Plane : MouldingEvent

    /** 复位到构造基线；累计统计不清零。 */
    data object Reset : MouldingEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 成线脚 / 刨平 / 同参幂等 / 空态拒入 / 非法输入。 */
enum class MouldingMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 深度或道数越界被钳回。 */
    CLAMPED,

    /** Plane 后 relief 越过成线脚闸门。 */
    PROFILED,

    /** Plane 后 relief 未越过闸门，仅刨平。 */
    PLANED,

    /** 同深度同道数同阶段连入，状态未改。 */
    IDEMPOTENT,

    /** 复位态下被挡回的动作。 */
    REJECTED,

    /** 非法输入进 INVALID。 */
    INVALID,
}

/** 宿主四态：Rough（初坯）/ Planed（刨平未成线）/ Profiled（成线脚）/ Reset（已复位）。 */
enum class MouldingStage {
    Rough,
    Planed,
    Profiled,
    Reset,
}
