package io.legado.app.core.host.bookcardgrid

/** 卡片尺寸档位：紧凑 / 常规 / 大卡。 */
enum class CardSize {
    COMPACT,
    NORMAL,
    LARGE,
}

/**
 * 书架卡片条目（不可变）。
 *
 * @property id 条目唯一标识。
 * @property title 书名；null 或空白由面板兜底为「未知书名」。
 * @property author 作者；null 或空白由面板兜底为「佚名」。
 * @property readPercent 阅读进度（%），钳到 [0, 100]。
 */
data class CardItem(
    val id: Long,
    val title: String?,
    val author: String?,
    val readPercent: Int,
)

/**
 * 网格快照（不可变，外部只读）。
 *
 * @property items 当前条目（原始值，兜底文案在展示侧解析）。
 * @property size 当前卡片档位。
 * @property spanCount 列数；按宽度与档位等比推导，最少 2 列。
 * @property layoutRows 行数 = ceil(items / spanCount)。
 */
data class GridState(
    val items: List<CardItem>,
    val size: CardSize,
    val spanCount: Int,
    val layoutRows: Int,
)

/** 事件封闭集合：视觉侧发动作，迁移规则收口在 [BookCardGridHost]。 */
sealed interface GridEvent {
    /** 上报一批条目；空表进 Empty。 */
    data class DataReady(val items: List<CardItem>) : GridEvent

    /** 数据缺失：保留已有项，进 Failed。 */
    data class DataMissing(val reason: String) : GridEvent

    /** 切换卡片档位，重排列数与行数。 */
    data class SetSize(val size: CardSize) : GridEvent

    /** 上报控件宽度（dp），等比重算列数；宽度 ≤0 拒收。 */
    data class Resize(val widthDp: Int) : GridEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : GridEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class GridMark {
    /** 常规接受并改态。 */
    PLAIN,

    /** 列数 / 行数由宽度与档位推导落位。 */
    DERIVED,

    /** 进度越界被钳制。 */
    CLAMPED,

    /** 标题或作者走兜底文案。 */
    FALLBACK,

    /** 非法参数。 */
    INVALID,

    /** 事件被拒收。 */
    REJECTED,

    /** 数据缺失，保留已有项。 */
    FAILED,
}

/**
 * 宿主显式状态：
 * - [Ready] 常规；
 * - [Degraded] 出现过兜底或钳制；
 * - [Empty] 空表；
 * - [Failed] 数据缺失。
 */
enum class GridStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
