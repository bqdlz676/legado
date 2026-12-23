package io.legado.app.core.host.shelfprogressring

/**
 * 书架进度环纯数据契约：封面左下角细环按已读 / 总页数算弧长并吸附到 12 等分刻度；
 * 本包独立声明标记与状态，不引用 host 其他兄弟包，Host 之外不持有任何 UI / 平台类型。
 */

/**
 * 进度环规格：[read] 已读页数，[total] 总页数（>0 为已开卷）；[snapped] 是否吸附刻度。
 */
data class RingSpec(
    val read: Int,
    val total: Int,
    val snapped: Boolean,
)

/**
 * 进度环状态快照：[spec] 为页数与吸附开关，[arcTurns] 为弧长折算的十二分位格数，恒 ∈ [0,12]。
 * 不可变，外部只读。
 */
data class RingState(
    val spec: RingSpec,
    val arcTurns: Int,
)

/** 事件封闭集合：书架侧发动作，弧长折算收口在 [ShelfprogressringHost]。 */
sealed interface RingEvent {
    /** 上报已读 / 总页数；总页数非法拒绝、越界钳制、总量变化按比例重算的规则见 Host。 */
    data class SetRead(val read: Int, val total: Int) : RingEvent

    /** 切换刻度吸附开关；无记录时只存开关，不重算弧长。 */
    data class SetSnapped(val flag: Boolean) : RingEvent

    /** 回到初始未开卷状态；累计统计不清零。 */
    data object Reset : RingEvent
}

/**
 * 本包内收口标记。
 * [PLAIN] 常规接受；[REJECTED] 总页数 ≤0 环不可用；[CLAMPED] 已读页越界被钳；
 * [SNAPPED] 弧长吸附到最近十二分位；[REMAPPED] 总量变化后已读页按比例重算。
 */
enum class RingMark {
    PLAIN,
    REJECTED,
    CLAMPED,
    SNAPPED,
    REMAPPED,
}

/** 宿主四态：Ready / Degraded（有 clamped/remapped）/ Empty（未开卷）/ Failed（契约对称预留）。 */
enum class RingStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
