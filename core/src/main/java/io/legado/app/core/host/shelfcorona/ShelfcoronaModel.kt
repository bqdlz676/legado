package io.legado.app.core.host.shelfcorona

/**
 * 檐冠线脚纯数据模型（为什么这样做：把冠高与齿饰个数折算成檐影轮廓度与已落齿饰的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 檐冠线脚规格（不可变，外部只读）。
 *
 * @property crownHeight 冠高归一值，钳到 [0, 1]（判据①）。
 * @property dentilCount 齿饰个数，钳到 [0, 20]（判据②）。
 */
data class CoronaSpec(
    val crownHeight: Float,
    val dentilCount: Int,
)

/**
 * 檐冠线脚状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；构造入参越界在 Host 入口钳回区间。
 * @property silhouette 檐影轮廓度，按判据③折算并钳到 [0, 1]。
 * @property dentils 当前已落齿饰个数，与 spec.dentilCount 回读一致（判据②口径）。
 */
data class CoronaState(
    val spec: CoronaSpec,
    val silhouette: Float,
    val dentils: Int,
)

/** 事件封闭集合：檐冠线脚发动作，冠高 / 齿饰 / 起线规则收口在 [ShelfcoronaHost]。 */
sealed interface ShelfcoronaEvent {

    /** 设冠高；越界钳到 [0, 1]，连续同参幂等（判据①⑤）。 */
    data class SetCrown(val h: Float) : ShelfcoronaEvent

    /** 设齿饰个数；越界钳到 [0, 20]，连续同参幂等（判据②⑤）。 */
    data class SetDentils(val n: Int) : ShelfcoronaEvent

    /** 起线：按当前轮廓度判冠峰，严格大于 0.7 入 Crowned（判据④）。 */
    data object Rise : ShelfcoronaEvent

    /** 复位到构造初始规格；累计统计不清零。 */
    data object Reset : ShelfcoronaEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 冠峰达成 / 同参幂等 / 空态拒入 / 非有限输入进 INVALID。 */
enum class CoronaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 冠高或齿饰越界被钳回区间。 */
    CLAMPED,

    /** Rise 后轮廓度严格大于 0.7，判为冠峰。 */
    CROWNED,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 空态 / 非法下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 INVALID。 */
    INVALID,
}

/** 宿主四态：Flat（初始）/ Rising（已调参未达冠峰）/ Crowned（起线成峰）/ Reset（已复位）。 */
enum class CoronaStage {
    Flat,
    Rising,
    Crowned,
    Reset,
}
