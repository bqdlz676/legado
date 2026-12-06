package io.legado.app.core.host.readingdormitorium

/**
 * 寝阁纯数据模型（为什么这样做：把铺位数与熄灯时数折算成安睡度与是否辗转的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 寝阁规格（不可变，外部只读）。
 *
 * @property cotCount 铺位数，钳到 [1, 40]（判据①）。
 * @property darkHours 熄灯时数（小时），钳到 [0, 12]（判据②）。
 */
data class DormitoriumSpec(
    val cotCount: Int,
    val darkHours: Int,
)

/**
 * 寝阁状态快照（不可变，外部只读）。
 *
 * @property spec 当前寝阁规格；未设铺位时铺位恒 1、熄灯恒 0（判据⑥ Empty 口径）。
 * @property rest 安睡归一值，钳到 [0, 1]（判据③）。
 * @property restless 熄灯时数严格小于 5 小时判辗转（判据④）。
 */
data class DormitoriumState(
    val spec: DormitoriumSpec,
    val rest: Float,
    val restless: Boolean,
)

/** 事件封闭集合：寝阁发动作，安睡规则收口在 [ReadingdormitoriumHost]。 */
sealed interface ReadingdormitoriumEvent {

    /** 设铺位数；越界钳到 [1, 40]，连续同位同灭幂等（判据①⑤）。 */
    data class SetCots(val n: Int) : ReadingdormitoriumEvent

    /** 设熄灯时数；越界钳到 [0, 12]，连续同灭同位幂等（判据②⑤）。 */
    data class SetDark(val h: Int) : ReadingdormitoriumEvent

    /** 复位到未设铺位态；累计统计不清零。 */
    data object Reset : ReadingdormitoriumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 辗转 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingdormitoriumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 铺位数或熄灯时数越界被钳回。 */
    CLAMPED,

    /** 熄灯时数落辗转闸门以内，寝阁判辗转。 */
    RESTLESS,

    /** 连续同位同灭，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed（本包输入恒 Int，预留收口）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / restless）/ Empty（未设铺位）/ Failed。 */
enum class ReadingdormitoriumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
