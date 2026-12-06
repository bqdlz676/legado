package io.legado.app.core.host.shelfannex

/**
 * 书架副册侧栏纯数据模型（为什么这样做：把副册数量、主列宽度与展开度 / 折叠态收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，三包互不 import，也不引用 core/host 其他子包）。
 */

/**
 * 副册规格（不可变，外部只读）。
 *
 * @property annexCount 副册（待读 / 想读）数量；≤ 0 视为无副册落 Empty（判据①⑥）。
 * @property mainWidthDp 书架主列宽度（dp），钳到 [240, 840]，越界计 clamped（判据②）。
 */
data class AnnexSpec(
    val annexCount: Int,
    val mainWidthDp: Float,
)

/**
 * 副册侧栏状态快照（不可变，外部只读）。
 *
 * @property spec 当前副册规格；未收到副册数量时为 Empty（判据⑥）。
 * @property expandRatio 侧栏展开度 = min(0.42, annexCount×0.06×mainWidth/480)，折叠态恒 0（判据③⑤）。
 * @property collapsed 是否折叠；主列宽度 < 300 自动折叠（判据④⑤）。
 */
data class AnnexState(
    val spec: AnnexSpec,
    val expandRatio: Float,
    val collapsed: Boolean,
)

/** 事件封闭集合：副册侧栏发动作，不可用拒入 / 宽度钳制 / 自动折叠规则收口在 [ShelfannexHost]。 */
sealed interface ShelfannexEvent {

    /** 副册数量就绪；≤ 0 视为无副册（判据①⑥）。 */
    data class DataReady(val count: Int) : ShelfannexEvent

    /** 设主列宽度（dp）；越界钳到 [240, 840]（判据②）。 */
    data class SetMainWidth(val w: Float) : ShelfannexEvent

    /** 切换折叠 / 展开；副册不可用时被拒计 rejected（判据①）。 */
    data object ToggleCollapse : ShelfannexEvent

    /** 复位到未设副册态；累计统计不清零。 */
    data object Reset : ShelfannexEvent
}

/** 本包内收口标记：常规接受 / 宽度钳制 / 不可用拒入 / 自动折叠 / 折叠归零。 */
enum class ShelfannexMark {
    PLAIN,
    CLAMPED,
    REJECTED,
    AUTO_COLLAPSED,
    FOLDED,
}

/** 宿主四态：Ready / Degraded（有 clamped / autoCollapsed）/ Empty（无副册）/ Failed。 */
enum class ShelfannexStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
