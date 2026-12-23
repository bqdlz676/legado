package io.legado.app.core.host.tabroute

/**
 * D25 底部导航三 Tab 裁剪与路由切换纯数据模型（纯 JVM 纯整数，不持有 UI / 平台类型）。
 *
 * 收口口径：合法 Tab 序号域为 0（书架）/ 1（发现）/ 2（设置）；同一 Tab 重复点击不增栈，
 * 跨 Tab 记录一次栈顶；跨 Tab 进入时需复原该 Tab 上次留存的滚动位置。本包不引用其他 host 包。
 */

/** 最近一次切换的处置标记：同 Tab / 跨 Tab / 非法入参。 */
enum class TabrouteMark {

    /** 重复点当前 Tab，栈不变。 */
    SAME_TAB,

    /** 跨 Tab 切换，栈深记一次。 */
    CROSS_TAB,

    /** 入参不可解释，进 Failed。 */
    INVALID,
}

/**
 * 路由切换结论（不可变，外部只读；全部整数，无 null 兜底）。
 *
 * @property current 当前 Tab 序号（入参原值）。
 * @property requested 请求切换的 Tab 序号（入参原值）。
 * @property fromDepth 切换前栈深度（入参原值）。
 * @property toDepth 切换后栈深度；同 Tab 与入栈前一致，跨 Tab 加一。
 * @property allowed 是否允许切换；Failed 态一律 false。
 * @property restoreScroll 进入目标 Tab 后是否需复原滚动位置；仅跨 Tab 为 true。
 * @property mark 处置标记。
 */
data class TabrouteDecision(
    val current: Int,
    val requested: Int,
    val fromDepth: Int,
    val toDepth: Int,
    val allowed: Boolean,
    val restoreScroll: Boolean,
    val mark: TabrouteMark,
)

/** 事件封闭集合：壳层发动作，切换规则收口在 [TabrouteHost]。 */
sealed interface TabrouteEvent {

    /**
     * 发起一次切换判定。
     *
     * @param current 当前 Tab 序号。
     * @param requested 请求切换的 Tab 序号。
     * @param depth 当前导航栈深度。
     * @param nowMs 壳层下发的毫秒时刻；Host 不取系统时钟。
     */
    data class Inspect(
        val current: Int,
        val requested: Int,
        val depth: Int,
        val nowMs: Long,
    ) : TabrouteEvent

    /** 复位：回 Empty 哨兵（累计统计不清零）。 */
    data object Reset : TabrouteEvent
}

/** 宿主显式四态：Ready 常规切换；Degraded 栈深偏高需提示裁剪；Empty 初始哨兵；Failed 入参非法。 */
sealed interface TabrouteStage {

    data object Ready : TabrouteStage

    data object Degraded : TabrouteStage

    data object Empty : TabrouteStage

    data object Failed : TabrouteStage
}
