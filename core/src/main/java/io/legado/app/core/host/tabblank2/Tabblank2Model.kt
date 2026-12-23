package io.legado.app.core.host.tabblank2

/**
 * D25 导航三 Tab 空态与非法态纯数据模型（纯 JVM 纯整数，不持有 UI / 平台类型）。
 *
 * 收口口径：三 Tab 齐备判据为 count == 3；缺 Tab（1–2 个）与无 Tab（0 个）分别收口
 * 文案键与建议键；首次启动默认落书架（序号 0）。本包不引用其他 host 包。
 *
 * 命名说明：仓库既有 `tabblank` 包服务书页侧边页签空态，与本包 D25 底栏导航无关，
 * 按仓库撞名惯例加 `2` 后缀另起新包，不改既有代码。
 */

/**
 * 空态归因结论（不可变，外部只读；全部整数，无 null 兜底）。
 *
 * @property count Tab 数（入参原值）。
 * @property current 当前 Tab 序号（入参原值）。
 * @property firstLaunch 是否首次启动（入参原值）。
 * @property tabsReady 三 Tab 是否齐备。
 * @property defaultShelf 首次启动是否应默认落书架。
 * @property copyKey 文案键；Ready 常规态为空串。
 * @property adviceKey 建议键；Ready 常规态为空串。
 */
data class Tabblank2Resolution(
    val count: Int,
    val current: Int,
    val firstLaunch: Boolean,
    val tabsReady: Boolean,
    val defaultShelf: Boolean,
    val copyKey: String,
    val adviceKey: String,
)

/** 事件封闭集合：壳层发动作，空态规则收口在 [Tabblank2Host]。 */
sealed interface Tabblank2Event {

    /**
     * 下发 Tab 数、当前序号与首次启动标记；nowMs 由壳层传入，Host 不取系统时钟。
     */
    data class Inspect(
        val count: Int,
        val current: Int,
        val firstLaunch: Boolean,
        val nowMs: Long,
    ) : Tabblank2Event

    /** 复位：回 Empty 哨兵（累计统计不清零）。 */
    data object Reset : Tabblank2Event
}

/** 本包内收口标记：常规 / 缺 Tab / 无 Tab / 首启未落书架 / 非法。 */
enum class Tabblank2Mark {

    /** 三 Tab 齐备且落点正常。 */
    READY,

    /** 可见 Tab 不足三个。 */
    MISSING,

    /** 一个 Tab 都没有。 */
    NONE,

    /** 首次启动未落书架。 */
    FIRST_LAUNCH_MISMATCH,

    /** 入参不可解释，进 Failed。 */
    INVALID,
}

/** 宿主显式四态：Ready 齐备；Degraded 首启落点异常；Empty 缺 / 无 Tab；Failed 入参非法。 */
sealed interface Tabblank2Stage {

    data object Ready : Tabblank2Stage

    data object Degraded : Tabblank2Stage

    data object Empty : Tabblank2Stage

    data object Failed : Tabblank2Stage
}
