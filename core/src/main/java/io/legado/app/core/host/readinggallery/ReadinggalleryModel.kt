package io.legado.app.core.host.readinggallery

/**
 * 阅读画廊纯数据模型（为什么这样做：把挂画间距与视距折算成观赏舒适度与是否局促的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 画廊规格（不可变，外部只读）。
 *
 * @property paintingGapDp 挂画间距（dp），钳到 [100, 800]（判据①）。
 * @property viewDistanceDp 视距（dp），钳到 [300, 1600]（判据②）。
 */
data class GallerySpec(
    val paintingGapDp: Float,
    val viewDistanceDp: Float,
)

/**
 * 画廊状态快照（不可变，外部只读）。
 *
 * @property spec 当前画廊规格；未设间距时间距恒 0、视距恒 0（判据⑥ Empty 口径）。
 * @property comfort 观赏舒适度，钳到 [0, 1]（判据③）。
 * @property cramped 舒适度 < 0.25 判为局促（判据④）。
 */
data class GalleryState(
    val spec: GallerySpec,
    val comfort: Float,
    val cramped: Boolean,
)

/** 事件封闭集合：画廊侧发动作，间距 / 视距规则收口在 [ReadinggalleryHost]。 */
sealed interface ReadinggalleryEvent {

    /** 设挂画间距；越界钳到 [100, 800]，连续同距同视幂等（判据①⑤）。 */
    data class SetGap(val g: Float) : ReadinggalleryEvent

    /** 设视距；越界钳到 [300, 1600]，连续同视同距幂等（判据②⑤）。 */
    data class SetDistance(val d: Float) : ReadinggalleryEvent

    /** 复位到未设间距态；累计统计不清零。 */
    data object Reset : ReadinggalleryEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 局促 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadinggalleryMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 间距或视距越界被钳回区间。 */
    CLAMPED,

    /** 舒适度 < 0.25，判为局促。 */
    CRAMPED,

    /** 连续同间距同视距，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / cramped）/ Empty（未设间距）/ Failed。 */
enum class ReadinggalleryStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
