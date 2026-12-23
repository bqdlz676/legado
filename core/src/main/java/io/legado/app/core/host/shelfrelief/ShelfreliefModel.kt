package io.legado.app.core.host.shelfrelief

/**
 * 书架浮雕板纯数据模型（为什么这样做：把浮凸高与底纹密归一后的立体层次、磨平判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 浮雕板规格（不可变，外部只读）。
 *
 * @property reliefHeightMm 浮凸高（毫米），钳到 [0.5, 12]（判据①）。
 * @property groundDensity 底纹密，钳到 [0, 1]（判据②）。
 */
data class ReliefSpec(
    val reliefHeightMm: Float,
    val groundDensity: Float,
)

/**
 * 浮雕板状态快照（不可变，外部只读）。
 *
 * @property spec 当前浮雕板规格；未设浮凸高时高度取下限、密度取下限（判据⑥ Empty）。
 * @property depth 立体层次归一值，钳到 [0, 1]（判据③）。
 * @property worn 是否已磨平；钳制后高度 < 1.5 为 true（判据④）。
 */
data class ReliefState(
    val spec: ReliefSpec,
    val depth: Float,
    val worn: Boolean,
)

/** 事件封闭集合：排版侧发动作，浮雕板规则收口在 [ShelfreliefHost]。 */
sealed interface ShelfreliefEvent {

    /** 设浮凸高；越界钳到 [0.5, 12]，同高同密幂等（判据①⑤）。 */
    data class SetHeight(val h: Float) : ShelfreliefEvent

    /** 设底纹密；越界钳到 [0, 1]，同高同密幂等（判据②⑤）。 */
    data class SetGround(val d: Float) : ShelfreliefEvent

    /** 复位到无浮凸态；累计统计不清零。 */
    data object Reset : ShelfreliefEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 磨平 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class ShelfreliefMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 高度或密度越界被钳回。 */
    CLAMPED,

    /** 高度低于阈值，板面磨平。 */
    WORN,

    /** 连续同高同密，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / worn）/ Empty（未设浮凸高）/ Failed。 */
enum class ShelfreliefStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
