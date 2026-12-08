package io.legado.app.core.host.foldsnap

/**
 * 折角拖动吸附 · 纯整数模型（为什么这样做：把拖动点到四角的吸附距离与整页翻折判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不碰触摸平台类型，本包与其他 host 子包互不 import）。
 */

/** 页面四角吸附位：左上 / 右上 / 左下 / 右下。 */
enum class SnapCorner {
    TL,
    TR,
    BL,
    BR,
}

/**
 * 吸附结果快照（不可变，外部只读）。
 *
 * @property dragX 拖动点 x px；@property dragY 拖动点 y px。
 * @property corner 最近吸附角；@property snapDist 到该角的曼哈顿距离 px。
 * @property progressPct 拖动进度百分比 0..100（宽高两向取大，除法先判零）。
 * @property flip 是否触发整页翻折（进度达到 60% 阈）。
 */
data class SnapResult(
    val dragX: Int,
    val dragY: Int,
    val corner: SnapCorner,
    val snapDist: Int,
    val progressPct: Int,
    val flip: Boolean,
)

/** 事件封闭集合：页面规格 / 拖动点 / 复位；nowMs 由接线侧入参，Host 不取系统钟。 */
sealed interface FoldsnapEvent {

    /** 携入页面宽高；nowMs 为接线侧时间戳，仅打点不参与吸附判定。 */
    data class SetPage(val w: Int, val h: Int, val nowMs: Long) : FoldsnapEvent

    /** 设拖动点坐标；越出页内被夹紧，再比对四角。 */
    data class SetDrag(val x: Int, val y: Int, val nowMs: Long) : FoldsnapEvent

    /** 复位到无页面态；累计统计不清零。 */
    data object Reset : FoldsnapEvent
}

/** 本包内收口标记：常规 / 越界夹紧 / 空态拒入 / 幂等 / 非法输入 / 复位。 */
enum class FoldsnapMark {

    /** 常规接受并改了吸附结果。 */
    PLAIN,

    /** 拖动坐标越出页内被夹紧。 */
    CLAMPED,

    /** 无页面，动作落空态。 */
    EMPTY,

    /** Failed 或空态下被挡回的动作。 */
    REJECTED,

    /** 连续相同拖动点，状态未改。 */
    IDEMPOTENT,

    /** 非法整数输入进 Failed。 */
    INVALID,

    /** 复位事件。 */
    RESET,
}

/** 宿主四态：Ready / Degraded（夹紧降级）/ Empty（无页面）/ Failed（非法输入）。 */
enum class FoldsnapStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
