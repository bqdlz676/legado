package io.legado.app.core.host.hitlist

/**
 * 命中清单归属聚合模型。纯 JVM 纯数据；本包自声明区间、段界、条目与四态枚举，
 * 不引用 hitspan / hitjump / hitblank 任何一包。
 *
 * 口径：每条命中按正文偏移归入所属分段；段内是否已读由已读段集合判定；
 * 再按分段聚合命中计数与已读计数。
 */

/** 待归属的命中区间（本包自声明，不依赖扫描包类型）。 */
data class ListSpan(
    val start: Int,
    val end: Int,
)

/** 分段边界：[segmentIndex] 段号，段覆盖正文 [start, end)。 */
data class SegmentBound(
    val segmentIndex: Int,
    val start: Int,
    val end: Int,
)

/** 归属后的一条命中：[hitIndex] 清单序号，[read] 所属段是否已读。 */
data class ListEntry(
    val hitIndex: Int,
    val segmentIndex: Int,
    val read: Boolean,
    val start: Int,
    val end: Int,
)

/** 单段聚合计数：[count] 段内命中条数，[readCount] 其中已读条数。 */
data class SegmentCount(
    val segmentIndex: Int,
    val count: Int,
    val readCount: Int,
)

/**
 * 清单聚合快照（不可变，外部只读）。
 *
 * @property entries 归属后的命中条目，顺序与入参命中清单一致
 * @property segmentCounts 按段聚合的计数，段号升序
 * @property currentSegment 当前所在段号；-1 表示未定位
 * @property totalHits 命中总条数
 * @property readHits 已读段内命中条数
 * @property unassigned 未能归入任何段的命中条数
 */
data class ListSnapshot(
    val entries: List<ListEntry>,
    val segmentCounts: List<SegmentCount>,
    val currentSegment: Int,
    val totalHits: Int,
    val readHits: Int,
    val unassigned: Int,
)

/** 清单链封闭事件集合：动作收口在 [HitlistHost]。 */
sealed interface ListEvent {

    /** 依据命中清单、段界、已读段集合与当前段号，重建归属与聚合。 */
    data class Build(
        val spans: List<ListSpan>,
        val segments: List<SegmentBound>,
        val readSegments: Set<Int>,
        val currentSegment: Int,
    ) : ListEvent

    /** 把指定序号命中标记为已读；序号越界被拦截。 */
    data class MarkRead(
        val hitIndex: Int,
    ) : ListEvent

    /** 清空清单，回到初始空态；累计统计不清零。 */
    data object Reset : ListEvent
}

/** 事件回执标记：OK 规则通过；INVALID 被规则拦截。 */
enum class ListMark {

    OK,
    INVALID,
}

/**
 * 宿主显式四态：
 * [Ready] 全部命中归属成功；[Degraded] 有命中未能归入任何段；
 * [Empty] 命中清单为空；[Failed] 段界或当前段号非法。
 */
sealed interface ListHostState {

    /** 归属齐备，聚合完成。 */
    data class Ready(
        val snapshot: ListSnapshot,
    ) : ListHostState

    /** 存在未归属命中；其余条目照常聚合。 */
    data class Degraded(
        val snapshot: ListSnapshot,
    ) : ListHostState

    /** 清单为空，无可归属条目。 */
    data class Empty(
        val snapshot: ListSnapshot,
    ) : ListHostState

    /** 入参非法：携带可读原因码，等待下一次合法回执恢复。 */
    data class Failed(
        val reasonCode: String,
        val snapshot: ListSnapshot,
    ) : ListHostState
}

/** 宿主显式状态枚举，供视觉层按态分流；与 [ListHostState] 一一对应。 */
enum class ListStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
