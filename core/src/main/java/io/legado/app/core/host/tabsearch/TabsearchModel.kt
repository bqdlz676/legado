package io.legado.app.core.host.tabsearch

/**
 * D25 搜索降级为书架下拉浮层纯数据模型（纯 JVM 纯整数，不持有 UI / 平台类型）。
 *
 * 收口口径：搜索不再设独立页，仅书架 Tab（序号 0）可展开浮层；发现 / 设置 Tab 不挂搜索入口。
 * 浮层高度超过可视高 2/3 即判占满（整数比较：高 ×3 > 可视高 ×2，先判可视高非零）。
 * 本包不引用其他 host 包。
 */

/**
 * 浮层判定结论（不可变，外部只读；全部整数，无 null 兜底）。
 *
 * @property current 当前 Tab 序号（入参原值）。
 * @property expanded 浮层是否已展开（入参原值）。
 * @property boxHeight 搜索框高度（入参原值）。
 * @property visibleHeight 可视高（入参原值）。
 * @property canExpand 当前 Tab 是否允许展开浮层；仅书架为 true。
 * @property overlayHeight 浮层高度；不可展开或无视图时为 0。
 * @property full 浮层是否占满可视区。
 * @property copyKey 文案键；不可展开 / 空视图 / 常规态各自收口稳定键名。
 */
data class TabsearchDecision(
    val current: Int,
    val expanded: Boolean,
    val boxHeight: Int,
    val visibleHeight: Int,
    val canExpand: Boolean,
    val overlayHeight: Int,
    val full: Boolean,
    val copyKey: String,
)

/** 事件封闭集合：壳层发动作，浮层规则收口在 [TabsearchHost]。 */
sealed interface TabsearchEvent {

    /**
     * 下发当前 Tab、浮层展开态、搜索框高度与可视高；nowMs 由壳层传入，Host 不取系统时钟。
     */
    data class Inspect(
        val current: Int,
        val expanded: Boolean,
        val boxHeight: Int,
        val visibleHeight: Int,
        val nowMs: Long,
    ) : TabsearchEvent

    /** 复位：回 Empty 哨兵（累计统计不清零）。 */
    data object Reset : TabsearchEvent
}

/** 本包内收口标记：书架收起 / 书架展开 / 他 Tab / 空视图 / 框体过高 / 非法。 */
enum class TabsearchMark {

    /** 书架浮层收起。 */
    SHELF_COLLAPSED,

    /** 书架浮层展开。 */
    SHELF_EXPANDED,

    /** 发现 / 设置 Tab，不挂搜索入口。 */
    OTHER_TAB,

    /** 可视高为零，无视图可承载浮层。 */
    EMPTY_VIEWPORT,

    /** 搜索框高度超过可视高，按降级裁到可视高。 */
    BOX_TALL,

    /** 入参不可解释，进 Failed。 */
    INVALID,
}

/** 宿主显式四态：Ready 常规判定；Degraded 框体过高已裁剪；Empty 无视图哨兵；Failed 入参非法。 */
sealed interface TabsearchStage {

    data object Ready : TabsearchStage

    data object Degraded : TabsearchStage

    data object Empty : TabsearchStage

    data object Failed : TabsearchStage
}
