package io.legado.app.core.host.tabbar

/**
 * D25 底部导航栏几何纯数据模型（纯 JVM 纯整数，不持有 UI / 平台类型，不做浮点几何）。
 *
 * 收口口径：可视宽扣除左右安全区内边距后均布三 Tab；每 Tab 给出中心 x 与半开命中区间
 * [startX, endX)；底栏建议高度夹紧在 48–56 整数区间。本包不引用其他 host 包。
 */

/**
 * 单个 Tab 的几何槽位（不可变，外部只读）。
 *
 * @property index Tab 序号。
 * @property startX 命中区间左闭 x 坐标（整数像素）。
 * @property endX 命中区间右开 x 坐标（整数像素）。
 * @property centerX 槽位中心 x 坐标（整数像素）。
 */
data class TabSlot(
    val index: Int,
    val startX: Int,
    val endX: Int,
    val centerX: Int,
)

/**
 * 底栏几何结论（不可变，外部只读）。
 *
 * @property width 可视宽（入参原值）。
 * @property insetLeft 左侧安全区内边距（入参原值）。
 * @property insetRight 右侧安全区内边距（入参原值）。
 * @property count Tab 数；D25 固定为 3。
 * @property heightSuggest 夹紧后的底栏建议高度（48–56 整数）。
 * @property slots 各 Tab 槽位；Failed 态为空表。
 */
data class TabbarGeometry(
    val width: Int,
    val insetLeft: Int,
    val insetRight: Int,
    val count: Int,
    val heightSuggest: Int,
    val slots: List<TabSlot>,
)

/** 事件封闭集合：壳层发动作，几何规则收口在 [TabbarHost]。 */
sealed interface TabbarEvent {

    /**
     * 下发可视宽、安全区内边距、Tab 数与偏好高度；nowMs 由壳层传入，Host 不取系统时钟。
     */
    data class Inspect(
        val width: Int,
        val insetLeft: Int,
        val insetRight: Int,
        val count: Int,
        val preferredHeight: Int,
        val nowMs: Long,
    ) : TabbarEvent

    /** 复位：回 Empty 哨兵（累计统计不清零）。 */
    data object Reset : TabbarEvent
}

/** 本包内收口标记：常规几何 / 非法入参。 */
enum class TabbarMark {

    /** 几何可布。 */
    GEOMETRY_READY,

    /** 入参不可解释，进 Failed。 */
    INVALID,
}

/** 宿主显式四态：Ready 几何可布；Degraded 本包不使用；Empty 初始哨兵；Failed 入参非法。 */
sealed interface TabbarStage {

    data object Ready : TabbarStage

    data object Degraded : TabbarStage

    data object Empty : TabbarStage

    data object Failed : TabbarStage
}
