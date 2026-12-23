package io.legado.app.core.host.shelfcoverflow

/**
 * 书架封面流（Cover Flow）布局状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；
 * 本包独立声明事件与状态枚举，不引用其他 host 包。
 */

/** 列数档位：两列 / 三列。 */
enum class ColumnCount {
    TWO,
    THREE,
}

/**
 * 封面条目。
 *
 * @property id 条目稳定标识，切列数时据此锚定首个可见项。
 * @property title 条目标题。
 * @property coverPath 封面路径；null 表示封面缺失，用占位项但仍占格位。
 */
data class CoverItem(
    val id: String,
    val title: String,
    val coverPath: String?,
)

/**
 * 封面流布局快照（不可变，外部只读）。
 *
 * @property items 当前条目列表；占位条目仍保留在列表中占格位。
 * @property columns 当前列数档位。
 * @property visibleRange 当前可见条目下标区间；空表为 0..-1。
 */
data class CoverState(
    val items: List<CoverItem>,
    val columns: ColumnCount,
    val visibleRange: IntRange,
)

/** 事件封闭集合：视觉侧发动作，迁移规则收口在 [ShelfCoverFlowHost]。 */
sealed interface CoverFlowEvent {
    /** 数据就绪：载入一批封面条目。 */
    data class DataReady(val items: List<CoverItem>) : CoverFlowEvent

    /** 数据缺失：保留已有条目不清空，宿主落 Failed。 */
    data class DataMissing(val reason: String) : CoverFlowEvent

    /** 切换列数；只允许 2 / 3，其它值回落三列并计 invalid。 */
    data class SetColumns(val n: Int) : CoverFlowEvent

    /** 滚动到指定首个可见条目下标；越界钳制并计 clamped。 */
    data class ScrollTo(val firstVisible: Int) : CoverFlowEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class CoverMark {
    /** 常规接受并改态。 */
    PLAIN,

    /** 含封面缺失占位条目。 */
    PLACEHOLDER,

    /** 越界钳制。 */
    CLAMPED,

    /** 非法列数 / 非法参数。 */
    INVALID,

    /** 空表。 */
    EMPTY,

    /** 数据缺失落 Failed。 */
    FAILED,
}

/**
 * 宿主显式状态。
 *
 * - [Ready] 常规；
 * - [Degraded] 有封面缺失占位；
 * - [Empty] 未加载 / 空表；
 * - [Failed] 数据缺失（保留已有条目）。
 */
enum class CoverStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
