package io.legado.app.core.host.pagetheme

/** 主题快照：当前主题键、背景/正文/强调三组色值令牌键、过渡时长毫秒与上一主题键。 */
data class ThemeState(
    val configured: Boolean,
    val kind: String,
    val backgroundToken: String,
    val textToken: String,
    val accentToken: String,
    val transitionMs: Int,
    val fromKind: String,
)

/** 主题事件封闭集合：令牌查表与时长钳位收口在 [PagethemeHost]。 */
sealed interface ThemeEvent {

    /** 切换到给定主题；transitionMs 小于 0 时取主题默认时长；nowMs 口径入参。 */
    data class Switch(
        val kind: String,
        val transitionMs: Int,
        val nowMs: Long,
    ) : ThemeEvent

    /** 切换途中报错；已有令牌保留不回滚。 */
    data class Fail(val reason: String) : ThemeEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : ThemeEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class ThemeMark {
    PLAIN,
    CLAMPED,
    REJECTED,
    INVALID,
    EMPTY,
    FAILED,
    DEGRADED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class ThemeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
