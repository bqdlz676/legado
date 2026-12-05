package io.legado.app.core.host.shelfmeasure

/**
 * 书架侧板刻度量尺纯数据模型（为什么这样做：把层高与书数折算成刻度步距与拥挤度的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 量尺规格（不可变，外部只读）。
 *
 * @property tierHeightDp 单层侧板高度（dp），钳到 [60, 400]（判据①）。
 * @property bookCount 本层书数；< 0 钳到 0（判据②）。
 */
data class MeasureSpec(
    val tierHeightDp: Float,
    val bookCount: Int,
)

/**
 * 量尺状态快照（不可变，外部只读）。
 *
 * @property spec 当前量尺规格；未设层高时高度恒 0、书数 0（判据⑥ Empty 口径）。
 * @property tickStep 相邻刻度步距（dp），钳到 [8, tierHeightDp]（判据③）。
 * @property crowded 步距 < 14 判为拥挤（判据④）。
 */
data class MeasureState(
    val spec: MeasureSpec,
    val tickStep: Float,
    val crowded: Boolean,
)

/** 事件封闭集合：书架侧发动作，刻度规则收口在 [ShelfmeasureHost]。 */
sealed interface ShelfmeasureEvent {

    /** 设层高；越界钳到 [60, 400]，连续同层高同书数幂等（判据①⑤）。 */
    data class SetTier(val h: Float) : ShelfmeasureEvent

    /** 上报本层书数；< 0 钳到 0，连续同书数同层高幂等（判据②⑤）。 */
    data class DataReady(val n: Int) : ShelfmeasureEvent

    /** 复位到未设层高态；累计统计不清零。 */
    data object Reset : ShelfmeasureEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 拥挤 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfmeasureMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 层高或书数越界被钳回。 */
    CLAMPED,

    /** 步距过密，拥挤置位。 */
    CROWDED,

    /** 连续同层高同书数，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / crowded）/ Empty（未设层高）/ Failed。 */
enum class ShelfmeasureStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
