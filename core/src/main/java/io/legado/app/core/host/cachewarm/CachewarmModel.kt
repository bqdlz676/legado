package io.legado.app.core.host.cachewarm

/** 阅读方向，决定预取序列的铺排先后。 */
enum class WarmDirection {
    FORWARD,
    BACKWARD,
    NEUTRAL,
}

/** 预取快照（不可变，外部只读）。 */
data class WarmState(
    val configured: Boolean,
    val totalChapters: Int,
    val currentChapter: Int,
    val direction: WarmDirection,
    val planned: List<Int>,
)

/** 预取事件封闭集合：窗口计算收口在 [CachewarmHost]。 */
sealed interface WarmEvent {

    /** 配置总章数与前后窗口；nowMs 口径入参。 */
    data class Configure(
        val totalChapters: Int,
        val beforeN: Int,
        val afterN: Int,
        val nowMs: Long,
    ) : WarmEvent

    /** 查询当前章应预取序列；越界章号走非法支路。 */
    data class Query(
        val currentChapter: Int,
        val direction: WarmDirection,
        val nowMs: Long,
    ) : WarmEvent

    /** 配置/查询途中报错；已铺序列保留不回滚。 */
    data class Fail(val reason: String) : WarmEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : WarmEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class WarmMark {
    PLAIN,
    CLAMPED,
    REJECTED,
    INVALID,
    EMPTY,
    FAILED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class WarmStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
