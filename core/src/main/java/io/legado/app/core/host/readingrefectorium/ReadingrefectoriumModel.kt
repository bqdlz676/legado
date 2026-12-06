package io.legado.app.core.host.readingrefectorium

/**
 * 阅读修习食堂纯数据模型（为什么这样做：把长桌数与取书口数折算成久坐补给与是否拥塞的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 修习食堂规格（不可变，外部只读）。
 *
 * @property longTableCount 长桌数，钳到 [1, 20]（判据①）。
 * @property pickupHatchCount 取书口数，钳到 [1, 10]（判据②）。
 */
data class RefectoriumSpec(
    val longTableCount: Int,
    val pickupHatchCount: Int,
)

/**
 * 修习食堂状态快照（不可变，外部只读）。
 *
 * @property spec 当前食堂规格；未设长桌时长桌恒 0、取书口恒 0（判据⑥ Empty 口径）。
 * @property supply 久坐补给归一值，钳到 [0, 1]（判据③）。
 * @property jammed 长桌数 / 取书口数严格大于 4 时判拥塞（判据④）。
 */
data class RefectoriumState(
    val spec: RefectoriumSpec,
    val supply: Float,
    val jammed: Boolean,
)

/** 事件封闭集合：阅读修习食堂发动作，补给折算与拥塞判定收口在 [ReadingrefectoriumHost]。 */
sealed interface ReadingrefectoriumEvent {

    /** 设长桌数；越界钳到 [1, 20]，连续同长桌同取书口幂等（判据①⑤）。 */
    data class SetTables(val n: Int) : ReadingrefectoriumEvent

    /** 设取书口数；越界钳到 [1, 10]，连续同取书口同长桌幂等（判据②⑤）。 */
    data class SetHatches(val h: Int) : ReadingrefectoriumEvent

    /** 复位到未设长桌态；累计统计不清零。 */
    data object Reset : ReadingrefectoriumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 拥塞 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingrefectoriumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 长桌数或取书口数越界被钳回。 */
    CLAMPED,

    /** 桌口比越过拥塞闸门，判拥塞。 */
    JAMMED,

    /** 连续同长桌同取书口，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / jammed）/ Empty（未设长桌）/ Failed。 */
enum class ReadingrefectoriumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
